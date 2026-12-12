package com.jwsft.couplelook

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * 주기 작업 (WorkManager, 앱이 꺼져 있어도 시스템이 깨움, 재부팅 뒤에도 유지. 강제 중지하면 앱을 열 때까지 멈춤)
 *  - 지킴이: 1시간마다 알람·감시를 다시 맞춤 → 삼성 절전 기능 등으로 끊겨도 1시간 안에 저절로 복구
 *  - 새 버전 확인: 하루 1번 GitHub 의 최신 릴리스를 보고, 새 버전이면 알림 (누르면 다운로드)
 */
object Periodic {
    private const val WATCHDOG = "watchdog"
    private const val UPDATE_CHECK = "update_check"

    /** 앱을 열 때마다 부름. 이미 걸려 있으면 그대로 (KEEP → 주기가 처음부터 다시 시작되지 않음). */
    fun schedule(context: Context) {
        val wm = WorkManager.getInstance(context.applicationContext)
        wm.enqueueUniquePeriodicWork(
            WATCHDOG, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WatchdogWorker>(1, TimeUnit.HOURS).build(),
        )
        // 새 버전 확인 (GitHub APK 알림) 은 2026-12-12 없앰: Play 정책상 Play 밖 업데이트 유도 금지.
        // 이미 설치된 폰에 걸려 있던 하루 1번 확인 작업도 지움.
        wm.cancelUniqueWork(UPDATE_CHECK)
    }

    /** 알람·감시를 모두 다시 맞춤 (이미 맞춰져 있으면 같은 것으로 바뀔 뿐). */
    fun refreshAll(context: Context) {
        runCatching { com.jwsft.couplelook.chime.ChimeScheduler.update(context) }           // 시보 정각 알람
        runCatching { com.jwsft.couplelook.chime.MedScheduler.update(context) }             // 약 먹을 시간 알람
        runCatching { com.jwsft.couplelook.schedule.ScheduleAlarm.update(context) }         // 시간표·네이버 일정 알림
        runCatching { com.jwsft.couplelook.auto.AutoRunScheduler.update(context) }          // 자동 실행
        runCatching { com.jwsft.couplelook.auto.ChargeWatch.update(context) }               // 충전 시작 감지
        runCatching { com.jwsft.couplelook.ui.BgShare.update(context) }                     // 커플룩 자동 받기
        runCatching { com.jwsft.couplelook.ui.CoupleMailReceive.schedule(context) }         // 커플룩 이메일로 받기 (15분마다)
        runCatching { com.jwsft.couplelook.widget.ClockWidgetProvider.updateAll(context) }  // 홈 화면 위젯
    }
}

/** 지킴이: 1시간마다 알람·감시 점검. */
class WatchdogWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        Periodic.refreshAll(applicationContext)
        Log.i("Watchdog", "알람·감시 점검 완료")
        return Result.success()
    }
}
