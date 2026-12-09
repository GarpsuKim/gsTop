package com.gskim.couplelook.ui

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.gskim.couplelook.MainActivity
import com.gskim.couplelook.R

/**
 * 메인 화면을 나가도 음악·백색 소음이 계속 나오게 함.
 * 앱을 나갈 때 소리가 나고 있으면 [BackgroundSoundService] (미디어 재생 포그라운드 서비스 + 알림 [정지]) 를 켜서
 * 시스템이 앱을 멈추지 않게 하고, 앱으로 돌아오거나 소리가 모두 멈추면 끔.
 */
object BackgroundSound {
    /** 지금 화면의 음악 재생기 (MainActivity 가 넣고 뺌). */
    @Volatile
    var music: MusicViewModel? = null

    /** 음악이나 백색 소음이 나오는 중인지. */
    fun isPlaying(): Boolean = music?.isPlaying == true || WhiteNoise.type != null

    /** 알림에 보일 글: "음악: 곡 이름" / "백색 소음: 빗소리" (둘 다면 두 줄을 " · " 로). */
    fun describe(context: Context): String {
        val parts = mutableListOf<String>()
        music?.takeIf { it.isPlaying }?.let { m ->
            m.tracks.getOrNull(m.index)?.let { parts += "음악: ${it.name}" } ?: run { parts += "음악" }
        }
        WhiteNoise.type?.let { parts += "백색 소음: ${context.getString(it.label)}" }
        return parts.joinToString(" · ")
    }

    /** 모두 멈춤 (알림의 [정지]). 음악은 일시정지라서 앱에서 [재생] 으로 이어 들을 수 있음. */
    fun stopAll() {
        music?.pauseIfPlaying()
        WhiteNoise.stop()
    }

    /** 앱을 나갈 때: 소리가 나고 있으면 서비스 켜기. */
    fun onAppHidden(context: Context) {
        if (!isPlaying()) return
        runCatching {
            ContextCompat.startForegroundService(context, Intent(context, BackgroundSoundService::class.java))
        }
    }

    /** 앱으로 돌아올 때: 서비스·알림 끄기 (화면에서 직접 조절). */
    fun onAppShown(context: Context) {
        runCatching { context.stopService(Intent(context, BackgroundSoundService::class.java)) }
    }
}

/** 메인 화면 밖에서 음악·백색 소음을 계속 재생하는 동안 떠 있는 서비스 (알림: 무엇이 나오는지 + [정지]). */
class BackgroundSoundService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastText = ""

    /** 3초마다: 소리가 멈췄으면(잠들기 타이머 끝 등) 서비스 끝, 아니면 알림 글 갱신 (곡이 바뀐 경우). */
    private val check = object : Runnable {
        override fun run() {
            if (!BackgroundSound.isPlaying()) {
                stopSelf()
                return
            }
            val text = BackgroundSound.describe(this@BackgroundSoundService)
            if (text != lastText) {
                lastText = text
                getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification(text))
            }
            handler.postDelayed(this, 3_000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            BackgroundSound.stopAll()
            stopSelf()
            return START_NOT_STICKY
        }
        lastText = BackgroundSound.describe(this)
        val n = notification(lastText)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIFICATION_ID, n)
            }
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        // 화면이 꺼져도 소리를 만드는 스레드·재생기가 멈추지 않게 CPU 유지 (서비스가 끝나면 놓음)
        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "clock:background_sound")
                ?.apply { acquire(12 * 60 * 60_000L) }
        }
        handler.removeCallbacks(check)
        handler.postDelayed(check, 3_000L)
        // 시스템이 서비스를 죽이면 다시 살리지 않음 (재생기는 앱 화면과 함께 사라지므로)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(check)
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = null
        super.onDestroy()
    }

    private fun notification(text: String): android.app.Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "음악·백색 소음 재생", NotificationManager.IMPORTANCE_LOW)
                    .apply { setSound(null, null) },
            )
        }
        val open = PendingIntent.getActivity(
            this, 81,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 82, Intent(this, BackgroundSoundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("재생 중")
            .setContentText(text.ifBlank { "음악·백색 소음" })
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(open)
            .addAction(0, "정지", stop)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "background_sound"
        private const val NOTIFICATION_ID = 7100
        private const val ACTION_STOP = "com.gskim.couplelook.action.BACKGROUND_SOUND_STOP"
    }
}
