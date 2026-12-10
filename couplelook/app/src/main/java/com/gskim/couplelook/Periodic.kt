package com.gskim.couplelook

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
        wm.enqueueUniquePeriodicWork(
            UPDATE_CHECK, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<UpdateCheckWorker>(24, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build(),
        )
    }

    /** 알람·감시를 모두 다시 맞춤 (이미 맞춰져 있으면 같은 것으로 바뀔 뿐). */
    fun refreshAll(context: Context) {
        runCatching { com.gskim.couplelook.chime.ChimeScheduler.update(context) }           // 시보 정각 알람
        runCatching { com.gskim.couplelook.chime.MedScheduler.update(context) }             // 약 먹을 시간 알람
        runCatching { com.gskim.couplelook.schedule.ScheduleAlarm.update(context) }         // 시간표·네이버 일정 알림
        runCatching { com.gskim.couplelook.auto.AutoRunScheduler.update(context) }          // 자동 실행
        runCatching { com.gskim.couplelook.auto.ChargeWatch.update(context) }               // 충전 시작 감지
        runCatching { com.gskim.couplelook.ui.BgShare.update(context) }                     // 커플룩 자동 받기
        runCatching { com.gskim.couplelook.ui.CoupleMailReceive.schedule(context) }         // 커플룩 이메일로 받기 (15분마다)
        runCatching { com.gskim.couplelook.widget.ClockWidgetProvider.updateAll(context) }  // 홈 화면 위젯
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

/**
 * 새 버전 확인: GitHub 릴리스 "couplelook-latest" 의 설명에 적힌 "버전 번호 26112920" 을 이 앱의 버전 번호와 비교.
 * 더 새로우면 알림 한 번 (같은 버전은 다시 알리지 않음). 누르면 고정 다운로드 링크.
 * (직접 빌드한 디버그 앱은 버전 번호가 빌드 시각이라 보통 더 새로워서 알림이 뜨지 않음)
 */
class UpdateCheckWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val ctx = applicationContext
        return try {
            val latest = fetchLatestVersion() ?: return Result.success()
            val (code, name) = latest
            val mine = BuildConfig.VERSION_CODE
            Log.i(TAG, "최신 $name ($code), 이 앱 ${BuildConfig.VERSION_NAME} ($mine)")
            val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (code > mine && p.getInt(KEY_NOTIFIED, 0) != code) {
                notifyUpdate(ctx, name)
                p.edit().putInt(KEY_NOTIFIED, code).apply()
            }
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "새 버전 확인 실패", e)
            Result.retry()
        }
    }

    /** (버전 번호, 버전 이름) 또는 null (형식을 못 찾음). */
    private fun fetchLatestVersion(): Pair<Int, String>? {
        val c = URL(API).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 15_000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", "clock-app")
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            val body = JSONObject(c.inputStream.bufferedReader().readText()).optString("body")
            // "지금 들어 있는 버전: **2026.11.29** (버전 번호 26112920, ..."
            val code = Regex("버전 번호 (\\d{6,})").find(body)?.groupValues?.get(1)?.toIntOrNull() ?: return null
            val name = Regex("\\*\\*(\\d{4}\\.\\d{2}\\.\\d{2}[a-z]?)\\*\\*").find(body)?.groupValues?.get(1) ?: code.toString()
            return code to name
        } finally {
            c.disconnect()
        }
    }

    private fun notifyUpdate(ctx: Context, name: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "새 버전 안내", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(
            ctx, 91, Intent(Intent.ACTION_VIEW, Uri.parse(DOWNLOAD)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = "새 버전 $name 이 나왔습니다. 누르면 내려받습니다 (설치하면 설정은 그대로)."
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("CoupleLook 새 버전")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(NOTIFICATION_ID, n) }
    }

    private companion object {
        const val TAG = "UpdateCheck"
        const val API = "https://api.github.com/repos/GarpsuKim/gsTop/releases/tags/couplelook-latest"
        const val DOWNLOAD = "https://github.com/GarpsuKim/gsTop/releases/download/couplelook-latest/couplelook.apk"
        const val PREFS = "update_check"
        const val KEY_NOTIFIED = "notified_code"
        const val CHANNEL = "app_update"
        const val NOTIFICATION_ID = 9501
    }
}
