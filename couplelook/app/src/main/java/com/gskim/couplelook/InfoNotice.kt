package com.gskim.couplelook

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

/**
 * 짧은 안내 알림 (시보 "N시를 알려드립니다", 수업 녹음 시작, 메인 화면 닫힘 등).
 * 소리는 각 기능이 따로 내므로 채널은 조용히 (화면 위쪽에 잠깐 뜨기만).
 */
object InfoNotice {
    private const val CHANNEL_ID = "info"

    const val ID_CHIME = 9401
    const val ID_RECORD = 9402
    const val ID_CLOSED = 9403
    const val ID_NAVER_CHANGED = 9404 // 네이버 일정 자동 동기화: 일정이 바뀜
    const val ID_NAVER_FAILED = 9405  // 네이버 일정 자동 동기화: 못 함 (ID·비밀번호)
    const val ID_GOOGLE_CHANGED = 9406 // 구글 일정 자동 동기화: 일정이 바뀜
    const val ID_GOOGLE_FAILED = 9407  // 구글 일정 자동 동기화: 못 함 (주소)
    const val ID_KAKAO_CHANGED = 9408  // 카카오 일정 자동 동기화: 일정이 바뀜
    const val ID_KAKAO_FAILED = 9409   // 카카오 일정 자동 동기화: 못 함 (주소)
    const val ID_PHONE_CHANGED = 9410  // 폰 캘린더 자동 동기화: 일정이 바뀜
    const val ID_PHONE_FAILED = 9411   // 폰 캘린더 자동 동기화: 못 함 (권한)
    const val ID_OUTLOOK_CHANGED = 9412 // 아웃룩 일정 자동 동기화: 일정이 바뀜
    const val ID_OUTLOOK_FAILED = 9413  // 아웃룩 일정 자동 동기화: 못 함 (주소)

    /** [timeoutMs] 가 지나면 저절로 사라짐 (null = 사용자가 지울 때까지). */
    fun post(context: Context, id: Int, title: String, text: String, timeoutMs: Long? = 10 * 60_000L) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "안내 알림", NotificationManager.IMPORTANCE_HIGH).apply {
                    setSound(null, null)
                },
            )
        }
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_FROM_ALERT, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .apply { if (timeoutMs != null) setTimeoutAfter(timeoutMs) }
            .build()
        runCatching { nm.notify(id, n) }
    }

    fun cancel(context: Context, id: Int) {
        context.getSystemService(NotificationManager::class.java)?.cancel(id)
    }
}
