package com.gskim.couplelook

import android.content.Context

/**
 * 개발자 전용 메일 시험 계정 (디버그 앱에서만).
 * [커플 등록] → [메일 시험] 의 받기: 이 계정이 사용자에게 시험 메일을 보내고, 사용자 메일함에서 받았는지 확인.
 *  - 넣는 곳: [모드] → [정보] (앱 ID 가 ".debug" 로 끝날 때만 보임, 릴리스 앱에는 없음)
 *  - 저장: 따로 된 설정 파일 "dev_test" (설정 백업에 들어가지 않음), 소스 · APK 에는 들어가지 않음
 *  - 릴리스 앱이거나 비어 있으면 [메일 시험] 은 나에게 보낸 메일로 받기를 확인
 */
object DevTestAccount {
    private const val PREFS = "dev_test"
    private const val KEY_EMAIL = "email"
    private const val KEY_PASSWORD = "password"

    /** 앱 ID 가 xxxx.debug (디버그 빌드) 인지. */
    fun isDebugApp(context: Context) = context.packageName.endsWith(".debug")

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun email(context: Context): String = prefs(context).getString(KEY_EMAIL, "").orEmpty()
    fun password(context: Context): String = prefs(context).getString(KEY_PASSWORD, "").orEmpty()

    fun save(context: Context, email: String, password: String) {
        prefs(context).edit()
            .putString(KEY_EMAIL, email.trim())
            .putString(KEY_PASSWORD, password.replace(" ", "").trim()) // 구글 앱 비밀번호는 4글자씩 띄어 보여 줌
            .apply()
    }

    /** 메일 시험에 쓸 계정 (디버그 앱 + 주소 · 비밀번호 · 서버를 아는 경우만, 아니면 null). */
    fun active(context: Context): Triple<String, String, MailServer>? {
        if (!isDebugApp(context)) return null
        val e = email(context)
        val p = password(context)
        val server = MailServer.guess(e) ?: return null
        return if (Mail.isAddress(e) && p.isNotEmpty()) Triple(e, p, server) else null
    }
}
