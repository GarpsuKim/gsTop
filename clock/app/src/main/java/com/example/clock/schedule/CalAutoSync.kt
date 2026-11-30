package com.example.clock.schedule

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.clock.InfoNotice
import java.util.concurrent.TimeUnit

/**
 * 일정표 자동 동기화 (네이버 · 구글): 정한 간격(15분~24시간)마다, 인터넷이 연결돼 있을 때 저장된 로그인 정보로 받아서 저장.
 * 앱이 꺼져 있어도 시스템(WorkManager)이 깨워서 실행. 재부팅 뒤에도 유지 (강제 중지하면 앱을 열 때까지 멈춤).
 * 일시적인 실패(인터넷 끊김 등)는 10분부터 점점 늘려 가며 다시 시도, 로그인 정보가 틀리면 다음 주기까지 쉼.
 */
object CalAutoSync {
    /** 설정대로 주기 작업을 걸거나 지움. */
    fun update(context: Context, src: CalSource) {
        val wm = WorkManager.getInstance(context.applicationContext)
        val minutes = src.autoMinutes(context)
        if (minutes <= 0) {
            wm.cancelUniqueWork(src.workName)
            return
        }
        val request = PeriodicWorkRequest.Builder(src.workerClass, minutes.coerceAtLeast(15).toLong(), TimeUnit.MINUTES)
            .setInputData(workDataOf(CalSyncWorker.KEY_SOURCE to src.id))
            // Wi-Fi 연결일 때만: 요금 없는 연결(Wi-Fi)에서만 실행. 아니면 아무 인터넷 연결
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(
                        when {
                            !src.needsNetwork -> NetworkType.NOT_REQUIRED // 폰 캘린더: 인터넷 없이 폰 안에서 읽음
                            src.wifiOnly(context) -> NetworkType.UNMETERED
                            else -> NetworkType.CONNECTED
                        },
                    )
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
            .build()
        // UPDATE: 간격을 바꾸면 새 간격으로, 같으면 이어서
        wm.enqueueUniquePeriodicWork(src.workName, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}

/**
 * 자동 동기화 한 번 (어느 일정표인지는 입력 [KEY_SOURCE]). 알림은 두 경우만 (나머지는 조용히):
 *  - 일정이 바뀌었을 때: "네이버 일정 3건 바뀜 (추가 2, 삭제 1)" (처음 받을 때는 알리지 않음)
 *  - 저절로 낫지 않는 실패 (로그인 정보가 틀림 / 저장 안 됨): 한 번만, 성공하면 지움.
 *    인터넷 끊김 같은 일시적 실패는 알리지 않고 다시 시도.
 */
open class CalSyncWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val ctx = applicationContext
        // 입력이 없으면 네이버 (예전에 걸린 네이버 작업)
        val src = CalSources.byId(inputData.getString(KEY_SOURCE) ?: NaverCal.id) ?: return Result.success()
        if (src.autoMinutes(ctx) <= 0) return Result.success()
        if (!src.hasSavedLogin(ctx)) {
            fail(ctx, src, "자동 동기화 못 함: 저장된 ${src.loginWhat}가 없음", "${src.loginWhat}가 저장돼 있지 않아 자동 동기화를 못 했습니다")
            return Result.success()
        }
        return try {
            val r = src.syncBlocking(ctx)
            src.setLastAutoMessage(ctx, "자동 동기화 완료: 일정 ${r.total}건" + if (r.changed > 0) " (${changeText(r)})" else "")
            Log.i(TAG, "${src.id} 자동 동기화 완료: ${r.total}건, 추가 ${r.added}, 삭제 ${r.removed}")
            succeeded(ctx, src)
            if (r.changed > 0 && !r.firstSync) {
                InfoNotice.post(
                    ctx, src.changedNoticeId, "${src.label} ${r.changed}건 바뀜 (${changeText(r)})",
                    "자동 동기화로 받은 일정이 바뀌었습니다. 누르면 시계를 엽니다.", timeoutMs = null,
                )
            }
            Result.success()
        } catch (e: Exception) {
            if (src.isAuthFailure(e)) {
                fail(ctx, src, "자동 동기화 실패: ${src.authFailShort}", "자동 동기화를 못 했습니다 (${src.authFailShort})")
                Result.success() // 다시 해도 안 되므로 다음 주기까지 쉼
            } else {
                Log.w(TAG, "${src.id} 자동 동기화 실패 → 다시 시도", e)
                src.setLastAutoMessage(ctx, "자동 동기화 실패 (다시 시도함): ${src.explain(e)}")
                Result.retry()
            }
        }
    }

    private fun changeText(r: CalSource.SyncResult) = listOfNotNull(
        if (r.added > 0) "추가 ${r.added}" else null,
        if (r.removed > 0) "삭제 ${r.removed}" else null,
    ).joinToString(", ")

    private fun prefs(ctx: Context, src: CalSource) = ctx.getSharedPreferences("${src.id}_auto_sync", Context.MODE_PRIVATE)

    /** 저절로 낫지 않는 실패: 결과 기록 + 알림 (같은 실패가 이어지는 동안은 한 번만). */
    private fun fail(ctx: Context, src: CalSource, message: String, notice: String) {
        src.setLastAutoMessage(ctx, message)
        val p = prefs(ctx, src)
        if (p.getString(KEY_FAIL_NOTIFIED, null) == message) return
        p.edit().putString(KEY_FAIL_NOTIFIED, message).apply()
        InfoNotice.post(
            ctx, src.failedNoticeId, "${src.label} 자동 동기화 실패",
            "$notice. 시계 → ${src.menuTitle} → 다운로드 동기화 에서 확인하세요.", timeoutMs = null,
        )
    }

    /** 성공: 실패 알림을 지우고, 다음에 실패하면 다시 알리도록. */
    private fun succeeded(ctx: Context, src: CalSource) {
        val p = prefs(ctx, src)
        if (p.contains(KEY_FAIL_NOTIFIED)) {
            p.edit().remove(KEY_FAIL_NOTIFIED).apply()
            InfoNotice.cancel(ctx, src.failedNoticeId)
        }
    }

    companion object {
        const val KEY_SOURCE = "source"
        private const val KEY_FAIL_NOTIFIED = "fail_notified"
        private const val TAG = "CalAutoSync"
    }
}

/** 네이버 자동 동기화 작업 (예전 이름 그대로: 이미 걸려 있는 주기 작업이 이 클래스를 찾으므로). */
class NaverSyncWorker(context: Context, params: WorkerParameters) : CalSyncWorker(context, params)
