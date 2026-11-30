package com.example.clock.schedule

import android.content.Context
import android.util.Log
import com.example.clock.InfoNotice
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * 네이버 일정 자동 동기화: 정한 간격(15분~24시간)마다, 인터넷이 연결돼 있을 때 저장된 ID·비밀번호로 받아서 저장.
 * 앱이 꺼져 있어도 시스템(WorkManager)이 깨워서 실행. 재부팅 뒤에도 유지 (강제 중지하면 앱을 열 때까지 멈춤).
 * 일시적인 실패(인터넷 끊김 등)는 10분부터 점점 늘려 가며 다시 시도, ID·비밀번호가 틀리면 다음 주기까지 쉼.
 */
object NaverAutoSync {
    private const val WORK = "naver_auto_sync"

    /** 설정대로 주기 작업을 걸거나 지움. */
    fun update(context: Context) {
        val wm = WorkManager.getInstance(context.applicationContext)
        val minutes = NaverCal.autoMinutes(context)
        if (minutes <= 0) {
            wm.cancelUniqueWork(WORK)
            return
        }
        val request = PeriodicWorkRequestBuilder<NaverSyncWorker>(minutes.coerceAtLeast(15).toLong(), TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
            .build()
        // UPDATE: 간격을 바꾸면 새 간격으로, 같으면 이어서
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}

/**
 * 자동 동기화 한 번. 알림은 두 경우만 (나머지는 조용히):
 *  - 일정이 바뀌었을 때: "네이버 일정 3건 바뀜 (추가 2, 삭제 1)" (처음 받을 때는 알리지 않음)
 *  - 저절로 낫지 않는 실패 (ID·비밀번호가 틀림 / 저장 안 됨): 한 번만, 성공하면 지움.
 *    인터넷 끊김 같은 일시적 실패는 알리지 않고 다시 시도.
 */
class NaverSyncWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val ctx = applicationContext
        if (NaverCal.autoMinutes(ctx) <= 0) return Result.success()
        if (!NaverCal.hasSavedLogin(ctx)) {
            fail(ctx, "자동 동기화 못 함: 저장된 ID·비밀번호가 없음", "ID·비밀번호가 저장돼 있지 않아 자동 동기화를 못 했습니다")
            return Result.success()
        }
        return try {
            val r = NaverCal.syncBlocking(ctx)
            NaverCal.setLastAutoMessage(ctx, "자동 동기화 완료: 일정 ${r.total}건" + if (r.changed > 0) " (${changeText(r)})" else "")
            Log.i(TAG, "자동 동기화 완료: ${r.total}건, 추가 ${r.added}, 삭제 ${r.removed}")
            succeeded(ctx)
            if (r.changed > 0 && !r.firstSync) {
                InfoNotice.post(
                    ctx, InfoNotice.ID_NAVER_CHANGED, "네이버 일정 ${r.changed}건 바뀜 (${changeText(r)})",
                    "자동 동기화로 받은 일정이 바뀌었습니다. 누르면 시계를 엽니다.", timeoutMs = null,
                )
            }
            Result.success()
        } catch (e: IOException) {
            if (e.message?.contains("HTTP 401") == true) {
                fail(ctx, "자동 동기화 실패: ID 또는 비밀번호가 맞지 않음", "ID 또는 비밀번호가 맞지 않아 자동 동기화를 못 했습니다")
                Result.success() // 다시 해도 안 되므로 다음 주기까지 쉼
            } else {
                Log.w(TAG, "자동 동기화 실패 → 다시 시도", e)
                NaverCal.setLastAutoMessage(ctx, "자동 동기화 실패 (다시 시도함): ${e.message ?: e.javaClass.simpleName}")
                Result.retry()
            }
        } catch (e: Exception) {
            Log.w(TAG, "자동 동기화 실패 → 다시 시도", e)
            Result.retry()
        }
    }

    private fun changeText(r: NaverCal.SyncResult) = listOfNotNull(
        if (r.added > 0) "추가 ${r.added}" else null,
        if (r.removed > 0) "삭제 ${r.removed}" else null,
    ).joinToString(", ")

    /** 저절로 낫지 않는 실패: 결과 기록 + 알림 (같은 실패가 이어지는 동안은 한 번만). */
    private fun fail(ctx: Context, message: String, notice: String) {
        NaverCal.setLastAutoMessage(ctx, message)
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (p.getString(KEY_FAIL_NOTIFIED, null) == message) return
        p.edit().putString(KEY_FAIL_NOTIFIED, message).apply()
        InfoNotice.post(
            ctx, InfoNotice.ID_NAVER_FAILED, "네이버 일정 자동 동기화 실패",
            "$notice. 시계 → 네이버 일정표 → 동기화 에서 확인하세요.", timeoutMs = null,
        )
    }

    /** 성공: 실패 알림을 지우고, 다음에 실패하면 다시 알리도록. */
    private fun succeeded(ctx: Context) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (p.contains(KEY_FAIL_NOTIFIED)) {
            p.edit().remove(KEY_FAIL_NOTIFIED).apply()
            InfoNotice.cancel(ctx, InfoNotice.ID_NAVER_FAILED)
        }
    }

    private companion object {
        const val TAG = "NaverAutoSync"
        const val PREFS = "naver_auto_sync"
        const val KEY_FAIL_NOTIFIED = "fail_notified"
    }
}
