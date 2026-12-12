package com.jwsft.couplelook

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.jwsft.couplelook.widget.ClockWidgetProvider

/**
 * 커플 등록 정보 ([커플] → 커플 등록).
 *  - 사용자: 성명 · 전화번호 (READ_PHONE_NUMBERS 로 폰에서 읽음) · 이메일 주소 · 이메일 서버 · 이메일 앱 비밀번호 · Tailscale 주소
 *  - 커플: 커플 연락처 (이름, 전화번호) · 이메일 주소 · 이메일 서버 · Tailscale 주소
 * Tailscale 주소는 넣지 않아도 됨 (빈 글자), 넣으면 "100.101.102.103".
 */
data class UserInfo(
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val emailServer: MailServer? = null,
    val emailPassword: String = "",
    val tailscale: String = "",
    val coupleName: String = "",
    val coupleNumber: String = "",
    val coupleEmail: String = "",
    val coupleEmailServer: MailServer? = null,
    val coupleTailscale: String = "",
    /** 커플 암호: 두 폰에 똑같이 넣으면, 이메일로 받을 때 정말 커플 폰이 보낸 메일인지 확인 (안 넣어도 됨). */
    val coupleSecret: String = "",
    /** [이메일 인증] 을 마친 사용자 이메일 주소 (지금 주소와 같아야 인증됨, 주소를 바꾸면 다시 인증). */
    val emailVerified: String = "",
    /** [커플 이메일 인증] 을 마친 커플 이메일 주소 (지금 커플 주소와 같아야 인증됨). */
    val coupleEmailVerified: String = "",
    /** [ip주소 테스트] 의 핑이 된 두 주소 "내 주소|커플 주소" (지금 두 주소와 같아야 등록됨). */
    val tailscaleVerified: String = "",
) {
    val isTailscaleVerified get() = tailscale.isNotBlank() && coupleTailscale.isNotBlank() && tailscaleVerified == "$tailscale|$coupleTailscale"
    val isEmailVerified get() = email.isNotBlank() && emailVerified.equals(email, ignoreCase = true)
    val isCoupleEmailVerified get() = coupleEmail.isNotBlank() && coupleEmailVerified.equals(coupleEmail, ignoreCase = true)
}

/** 커플 등록 정보 저장소. 앱과 위젯이 함께 읽음. */
object UserStore {
    private const val PREFS = "user_prefs"
    private const val KEY_NAME = "name"
    private const val KEY_PHONE = "phone"
    private const val KEY_EMAIL = "email"
    private const val KEY_EMAIL_SERVER = "email_server"
    const val KEY_EMAIL_PASSWORD = "email_password" // 설정 백업에는 고를 때만 (SettingsBackup.isSecret)
    private const val KEY_TAILSCALE = "tailscale"
    // 커플 연락처: 예전 "긴급 연락처" 와 같은 값 (이미 등록한 번호가 그대로 이어지게 저장 이름은 그대로)
    private const val KEY_COUPLE_NAME = "emergency_name"
    private const val KEY_COUPLE_NUMBER = "emergency_number"
    private const val KEY_COUPLE_EMAIL = "couple_email"
    private const val KEY_COUPLE_EMAIL_SERVER = "couple_email_server"
    private const val KEY_COUPLE_TAILSCALE = "couple_tailscale"
    const val KEY_COUPLE_SECRET = "couple_secret" // 설정 백업에는 고를 때만 (SettingsBackup.isSecret)
    private const val KEY_EMAIL_VERIFIED = "email_verified"
    private const val KEY_COUPLE_EMAIL_VERIFIED = "couple_email_verified"
    private const val KEY_TAILSCALE_VERIFIED = "tailscale_verified"

    fun load(context: Context): UserInfo {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        fun str(k: String) = p.getString(k, "").orEmpty()
        return UserInfo(
            name = str(KEY_NAME),
            phone = str(KEY_PHONE),
            email = str(KEY_EMAIL),
            emailServer = MailServer.of(p.getString(KEY_EMAIL_SERVER, null)),
            emailPassword = Secrets.dec(str(KEY_EMAIL_PASSWORD)),
            tailscale = str(KEY_TAILSCALE),
            coupleName = str(KEY_COUPLE_NAME),
            coupleNumber = str(KEY_COUPLE_NUMBER),
            coupleEmail = str(KEY_COUPLE_EMAIL),
            coupleEmailServer = MailServer.of(p.getString(KEY_COUPLE_EMAIL_SERVER, null)),
            coupleTailscale = str(KEY_COUPLE_TAILSCALE),
            coupleSecret = Secrets.dec(str(KEY_COUPLE_SECRET)),
            emailVerified = str(KEY_EMAIL_VERIFIED),
            coupleEmailVerified = str(KEY_COUPLE_EMAIL_VERIFIED),
            tailscaleVerified = str(KEY_TAILSCALE_VERIFIED),
        )
    }

    /** 저장하고 홈 화면 위젯의 성명 줄도 바로 갱신. */
    fun save(context: Context, info: UserInfo) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY_NAME, info.name)
            putString(KEY_PHONE, info.phone)
            putString(KEY_EMAIL, info.email)
            putString(KEY_EMAIL_SERVER, info.emailServer?.name.orEmpty())
            putString(KEY_EMAIL_PASSWORD, Secrets.enc(info.emailPassword))
            putString(KEY_TAILSCALE, info.tailscale)
            putString(KEY_COUPLE_NAME, info.coupleName)
            putString(KEY_COUPLE_NUMBER, info.coupleNumber)
            putString(KEY_COUPLE_EMAIL, info.coupleEmail)
            putString(KEY_COUPLE_EMAIL_SERVER, info.coupleEmailServer?.name.orEmpty())
            putString(KEY_COUPLE_TAILSCALE, info.coupleTailscale)
            putString(KEY_COUPLE_SECRET, Secrets.enc(info.coupleSecret))
            putString(KEY_EMAIL_VERIFIED, info.emailVerified)
            putString(KEY_COUPLE_EMAIL_VERIFIED, info.coupleEmailVerified)
            putString(KEY_TAILSCALE_VERIFIED, info.tailscaleVerified)
        }
        ClockWidgetProvider.updateAll(context)
    }

    /**
     * [커플 해제]: 이 폰에 저장된 커플 정보 (이름 · 전화번호 · 이메일 · 이메일 서버 · Tailscale 주소 · 커플 암호 · 인증 기록) 를 지움.
     * 커플룩 자동 받기 · 이메일로 받기도 끄고, 받을 주소 목록 · 마지막 보낸 곳도 지움.
     * 상대방 폰 (· 메일함 · 갤러리) 에 이미 보낸 파일은 지울 수 없음 (상대방이 지워야 함).
     */
    fun clearCouple(context: Context) {
        save(
            context,
            load(context).copy(
                coupleName = "", coupleNumber = "", coupleEmail = "", coupleEmailServer = null,
                coupleTailscale = "", coupleSecret = "", coupleEmailVerified = "", tailscaleVerified = "",
            ),
        )
        com.jwsft.couplelook.ui.BgShare.forgetCouple(context)
        com.jwsft.couplelook.ui.CoupleMailReceive.setOn(context, false)
    }
}

/**
 * 이 폰의 전화번호 (READ_PHONE_NUMBERS 권한이 있을 때). 국내 번호는 "010-1234-5678" 처럼.
 * 유심이 없거나 통신사가 번호를 넣어 두지 않았으면 빈 글자.
 */
fun readOwnPhoneNumber(context: Context): String {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_NUMBERS) != PackageManager.PERMISSION_GRANTED) {
        return ""
    }
    val raw = try {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val sm = context.getSystemService(android.telephony.SubscriptionManager::class.java)
            val id = android.telephony.SubscriptionManager.getDefaultSubscriptionId()
            val ids = listOf(id) + (sm?.activeSubscriptionInfoList?.map { it.subscriptionId } ?: emptyList())
            ids.filter { it != android.telephony.SubscriptionManager.INVALID_SUBSCRIPTION_ID }
                .firstNotNullOfOrNull { sm?.getPhoneNumber(it)?.takeIf { n -> n.isNotBlank() } }
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(android.telephony.TelephonyManager::class.java)?.line1Number
        }
    } catch (e: SecurityException) {
        null
    } catch (e: UnsupportedOperationException) {
        null // 전화 기능이 없는 기기 (태블릿 등)
    }.orEmpty().trim()
    if (raw.isEmpty()) return ""
    // +82 10-1234-5678 → 010-1234-5678
    val local = if (raw.startsWith("+82")) "0" + raw.removePrefix("+82").trimStart(' ', '-', '0') else raw
    return android.telephony.PhoneNumberUtils.formatNumber(local, "KR") ?: local
}

/** "100.101.102.103" 처럼 IPv4 형식이면 true (Tailscale 주소 칸 확인용). */
fun isIpv4(s: String): Boolean {
    val parts = s.split('.')
    return parts.size == 4 && parts.all { p -> p.length in 1..3 && p.all(Char::isDigit) && p.toInt() in 0..255 }
}

/** 연락처 앱에서 고른 전화번호 한 건 (Phone.CONTENT_URI 의 항목) 에서 이름·번호를 읽음. */
fun readPickedPhone(context: Context, uri: Uri): Pair<String, String>? = try {
    context.contentResolver.query(
        uri,
        arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        ),
        null, null, null,
    )?.use { c ->
        if (c.moveToFirst()) {
            val name = c.getString(0).orEmpty()
            val number = c.getString(1).orEmpty()
            if (number.isBlank()) null else name to number
        } else {
            null
        }
    }
} catch (e: SecurityException) {
    null
} catch (e: IllegalArgumentException) {
    null
}

/**
 * 커플 연락처로 전화 (홈 화면 위젯 두 번 누르기).
 * 전화 권한이 있으면 바로 걸고 (ACTION_CALL), 없으면 번호가 입력된 전화 앱을 엶 (ACTION_DIAL).
 */
fun callCouple(context: Context) {
    val number = UserStore.load(context).coupleNumber
    if (number.isBlank()) {
        Toast.makeText(context, R.string.user_couple_missing, Toast.LENGTH_LONG).show()
        return
    }
    val canCall = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
        PackageManager.PERMISSION_GRANTED
    val intent = Intent(
        if (canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL,
        Uri.parse("tel:" + Uri.encode(number)),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, R.string.user_call_failed, Toast.LENGTH_SHORT).show()
    } catch (e: SecurityException) {
        Toast.makeText(context, R.string.user_call_failed, Toast.LENGTH_SHORT).show()
    }
}
