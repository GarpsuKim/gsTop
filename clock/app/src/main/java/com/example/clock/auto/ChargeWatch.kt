package com.example.clock.auto

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.clock.MainActivity
import com.example.clock.R

/**
 * [충전 시작 때 시계 켜기].
 * 기본: 상시 알림("충전기를 꽂으면 시계가 켜집니다")을 단 대기 서비스 [ChargeWatchService] 가
 * "충전기 꽂힘" 방송을 직접 받음 → **꽂는 즉시** 시계 화면. (안드로이드 8 이후로는 이 방송으로 꺼져 있는 앱을
 * 깨울 수 없어서, 앱이 살아 있도록 포그라운드 서비스로 둠. 배터리는 거의 안 씀: 방송을 기다리기만 함)
 *
 * 예비: 서비스를 띄울 수 없을 때 (앱이 화면에 없을 때 지킴이가 다시 띄우려는 경우 등, 안드로이드 12+ 제한)
 * 시스템 예약 작업(JobScheduler)으로 → 꽂으면 보통 수 초 ~ 1~2분 뒤.
 *   ① 충전 대기 작업 → 꽂으면 실행 → 시계 화면 ② 충전 중에는 15분마다 뽑혔는지만 확인 → 뽑혔으면 다시 ①.
 * 앱을 열면(또는 재부팅하면) 다시 서비스로 바꿈.
 */
object ChargeWatch {
    internal const val TAG = "ChargeWatch"
    internal const val JOB_CHARGE = 9201   // 충전 시작 기다림
    internal const val JOB_UNPLUG = 9202   // 충전 중: 뽑혔는지 확인
    private const val UNPLUG_CHECK_MS = 15 * 60_000L
    private const val UNPLUG_SLACK_MS = 5 * 60_000L

    private fun scheduler(context: Context) = context.getSystemService(JobScheduler::class.java)

    /**
     * 설정대로 대기 서비스를 띄우거나 끔 (앱 시작·설정 저장·재부팅·지킴이 때).
     * 대기 서비스는 [충전 시작 때 시계 켜기] 또는 [Wi-Fi 기록] 이 켜져 있으면 돔 (Wi-Fi 기록: 앱이 살아 있어야 끊긴 순간을 앎).
     * 충전 감지는 서비스를 못 띄우면 예약 작업으로.
     */
    fun update(context: Context) {
        val js = scheduler(context) ?: return
        val charge = AutoStore.load(context).wakeOnCharge
        val wifi = WifiLog.enabled(context)
        if (!charge && !wifi) {
            js.cancel(JOB_CHARGE)
            js.cancel(JOB_UNPLUG)
            ChargeWatchService.stop(context)
            return
        }
        // 이미 돌고 있으면 설정만 다시 읽게 (알림 문구·충전 감지 켜고 끄기), 아니면 새로 띄움
        val ok = if (ChargeWatchService.running) ChargeWatchService.refresh(context) else ChargeWatchService.start(context)
        // 서비스가 충전을 맡으면 예약 작업은 필요 없음 (둘 다 있으면 시계가 두 번 켜질 수 있음)
        if (!charge || ok) {
            js.cancel(JOB_CHARGE)
            js.cancel(JOB_UNPLUG)
            return
        }
        // 예비: 이미 걸려 있으면 그대로 (충전 중 확인 단계면 그것을 이어 감)
        if (js.getPendingJob(JOB_CHARGE) != null || js.getPendingJob(JOB_UNPLUG) != null) return
        scheduleCharge(context)
    }

    /** ① 충전 대기: 충전기를 꽂으면 실행. */
    internal fun scheduleCharge(context: Context) = schedule(context, JOB_CHARGE, "충전 대기") {
        setRequiresCharging(true)
    }

    /** ② 충전 중: 15분 뒤 뽑혔는지 확인. */
    internal fun scheduleUnplugCheck(context: Context) = schedule(context, JOB_UNPLUG, "뽑힘 확인") {
        setMinimumLatency(UNPLUG_CHECK_MS)
        setOverrideDeadline(UNPLUG_CHECK_MS + UNPLUG_SLACK_MS)
    }

    private inline fun schedule(context: Context, jobId: Int, what: String, conditions: JobInfo.Builder.() -> Unit) {
        val info = JobInfo.Builder(jobId, ComponentName(context, ChargeJobService::class.java))
            .apply(conditions)
            .setPersisted(true) // 재부팅 뒤에도 유지
            .build()
        runCatching { scheduler(context)?.schedule(info) }.onFailure { Log.w(TAG, "$what 예약 실패", it) }
    }

    /** 지금 충전기(전원)가 꽂혀 있는지. */
    internal fun plugged(context: Context): Boolean {
        val b = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
        return b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    }
}

/** 예약 작업 실행: 충전 시작 → 시계 화면 (이미 보이면 그대로) / 충전 중 → 뽑혔는지 확인. */
class ChargeJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val ctx = applicationContext
        if (!AutoStore.load(ctx).wakeOnCharge) return false
        // 그사이 대기 서비스가 충전 감지를 맡았으면 그쪽이
        if (ChargeWatchService.chargeActive) return false
        val plugged = ChargeWatch.plugged(ctx)
        Log.i(ChargeWatch.TAG, "작업 ${params.jobId} 실행: 전원 연결=$plugged")
        if (plugged && params.jobId == ChargeWatch.JOB_CHARGE) {
            Log.i(ChargeWatch.TAG, "충전 시작 → 시계 화면 (보이는 중=${AutoUi.appVisible})")
            if (!AutoUi.appVisible) ClockWaker.bring(ctx, AutoEvent.CHARGE)
        }
        // 꽂혀 있으면 뽑힐 때까지 확인, 뽑혀 있으면 다시 충전 대기
        if (plugged) ChargeWatch.scheduleUnplugCheck(ctx) else ChargeWatch.scheduleCharge(ctx)
        return false // 할 일 끝
    }

    override fun onStopJob(params: JobParameters): Boolean = false
}

/**
 * 대기 서비스 (상시 알림): 이 앱 프로세스를 살려 두고
 *  - [충전 시작 때 시계 켜기]: "충전기 꽂힘" 방송을 받아 곧바로 시계 화면.
 *    시계가 이미 화면에 보이면 아무것도 안 함 (그때는 시계 화면이 배터리 화면을 10초 보여 주고 돌아옴, [Battery]).
 *  - [Wi-Fi 기록]: Wi-Fi 연결·끊김을 그 순간에 받아 접속 시작·종료 시각을 정확히 ([WifiLog.watchLive]).
 * 둘 다 꺼지면 멈춤. 시스템이 정리해도 다시 띄움 (START_STICKY).
 */
class ChargeWatchService : Service() {
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != Intent.ACTION_POWER_CONNECTED) return
            Log.i(ChargeWatch.TAG, "충전기 꽂힘 → 시계 화면 (보이는 중=${AutoUi.appVisible})")
            if (!AutoUi.appVisible) ClockWaker.bring(applicationContext, AutoEvent.CHARGE)
        }
    }
    private var registered = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val charge = AutoStore.load(this).wakeOnCharge
        val wifi = WifiLog.enabled(this)
        if (!charge && !wifi) {
            stopSelf()
            return START_NOT_STICKY
        }
        val ok = runCatching {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification(this, charge, wifi),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
            )
        }.onFailure { Log.w(ChargeWatch.TAG, "대기 서비스 시작 실패 → 예약 작업으로", it) }.isSuccess
        if (!ok) {
            stopSelf()
            if (charge) ChargeWatch.scheduleCharge(applicationContext)
            return START_NOT_STICKY
        }
        if (charge && !registered) {
            // 시스템 방송 (다른 앱이 보낼 수 없음). 앱 안에서만 받음
            ContextCompat.registerReceiver(
                this, receiver, IntentFilter(Intent.ACTION_POWER_CONNECTED), ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            registered = true
        } else if (!charge && registered) {
            runCatching { unregisterReceiver(receiver) }
            registered = false
        }
        chargeActive = charge
        // Wi-Fi 기록: 프로세스가 살아 있으므로 끊김 콜백이 늘 받힘
        if (wifi) WifiLog.watchLive(applicationContext)
        running = true
        return START_STICKY
    }

    override fun onDestroy() {
        if (registered) runCatching { unregisterReceiver(receiver) }
        registered = false
        running = false
        chargeActive = false
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "charge_watch"
        private const val NOTIFICATION_ID = 9203

        /** 서비스가 떠 있는지 (같은 앱 프로세스 안에서만 의미 있음). */
        @Volatile
        var running = false
            private set

        /** 서비스가 충전 감지를 맡고 있는지. */
        @Volatile
        var chargeActive = false
            private set

        /** 대기 서비스 띄우기. 지금 띄울 수 없으면 (백그라운드 시작 제한 등) false. */
        fun start(context: Context): Boolean = runCatching {
            ContextCompat.startForegroundService(context, Intent(context, ChargeWatchService::class.java))
        }.onFailure { Log.w(ChargeWatch.TAG, "대기 서비스를 띄울 수 없음", it) }.isSuccess

        /** 돌고 있는 서비스가 설정을 다시 읽게 (포그라운드 서비스가 있는 앱은 백그라운드에서도 시작 가능). */
        fun refresh(context: Context): Boolean = runCatching {
            context.startService(Intent(context, ChargeWatchService::class.java))
        }.onFailure { Log.w(ChargeWatch.TAG, "대기 서비스 갱신 실패", it) }.isSuccess

        fun stop(context: Context) {
            if (running) context.stopService(Intent(context, ChargeWatchService::class.java))
        }

        /** 상시 알림: 조용히 (소리·진동 없음, 상태 표시줄 아이콘만). 누르면 시계 화면. 문구는 켜진 기능대로. */
        private fun notification(context: Context, charge: Boolean, wifi: Boolean): android.app.Notification {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm != null) {
                // 이미 있어도 다시 만들면 이름만 바뀜 (사용자가 바꾼 중요도 등은 그대로)
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, context.getString(R.string.charge_watch_channel), NotificationManager.IMPORTANCE_MIN)
                        .apply { setShowBadge(false) },
                )
            }
            val open = PendingIntent.getActivity(
                context, 53,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(context.getString(R.string.charge_watch_title))
                .setContentText(
                    when {
                        charge && wifi -> context.getString(R.string.charge_watch_text_both)
                        charge -> context.getString(R.string.charge_watch_text)
                        else -> context.getString(R.string.charge_watch_text_wifi)
                    },
                )
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .setOngoing(true)
                .setSilent(true)
                .setShowWhen(false)
                .setContentIntent(open)
                .build()
        }
    }
}
