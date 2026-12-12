package com.jwsft.couplelook

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 비밀번호 · 토큰 암호화 저장 (2026-12-12, 개인정보처리방침 "안전성 확보 조치").
 *
 * 안드로이드 키스토어 (기기 밖으로 꺼낼 수 없는 키) 의 AES-256-GCM 키로 암호화해서
 * SharedPreferences 에는 "enc1:" + Base64(IV 12바이트 + 암호문) 으로 저장.
 * - 대상: [SECRETS] (설정 백업의 "비밀" 항목과 같음) — 이메일 앱 비밀번호, 커플 암호, 텔레그램 봇 토큰,
 *   네이버 캘린더 비밀번호, 구글·카카오·아웃룩 비공개 iCal 주소, CCTV 비밀번호.
 * - 예전 (암호화 전) 값은 그대로 읽히고, 앱을 열 때 [migrate] 가 암호화해서 다시 저장.
 * - 키는 이 폰에만 있으므로, 설정 백업은 풀어서 (평문) 쓰고 복원할 때 다시 암호화 ([SettingsBackup]).
 * - 앱을 지우면 키도 지워짐. 키를 잃으면 (드묾) 값은 빈 칸으로 읽힘 → 다시 넣으면 됨.
 */
object Secrets {
    private const val TAG = "Secrets"
    private const val ALIAS = "couplelook_secrets"
    private const val PREFIX = "enc1:"
    private const val IV_LEN = 12

    /** (설정 묶음, 이름) — 암호화해서 저장하는 값. */
    val SECRETS: List<Pair<String, String>> = listOf(
        "user_prefs" to UserStore.KEY_EMAIL_PASSWORD,
        "user_prefs" to UserStore.KEY_COUPLE_SECRET,
        "user_prefs" to Telegram.KEY_TOKEN,
        "naver_cal" to "pw",
        "google_cal" to "urls",
        "kakao_cal" to "urls",
        "outlook_cal" to "urls",
        "cctv" to com.jwsft.couplelook.auto.Cctv.KEY_PASSWORD,
    )

    fun isSecret(section: String, key: String) = (section to key) in SECRETS

    /** 평문 → 저장할 글자. 빈 글자는 그대로. 키스토어가 안 되면 (아주 드묾) 평문 그대로 (기능이 멈추지 않게). */
    fun enc(plain: String): String {
        if (plain.isEmpty()) return ""
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, key())
            PREFIX + Base64.encodeToString(c.iv + c.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        } catch (e: Exception) {
            Log.w(TAG, "암호화 실패 → 평문으로 저장", e)
            plain
        }
    }

    /** 저장된 글자 → 평문. 예전 평문 값은 그대로, 풀 수 없으면 빈 글자. */
    fun dec(stored: String?): String {
        if (stored.isNullOrEmpty()) return ""
        if (!stored.startsWith(PREFIX)) return stored // 암호화 전 값
        return try {
            val all = Base64.decode(stored.substring(PREFIX.length), Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all, 0, IV_LEN))
            String(c.doFinal(all, IV_LEN, all.size - IV_LEN), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.w(TAG, "풀기 실패 (키가 바뀜?) → 빈 값", e)
            ""
        }
    }

    /** 앱을 열 때: 아직 평문인 비밀 값을 암호화해서 다시 저장. */
    fun migrate(context: Context) {
        for ((section, key) in SECRETS) {
            val p = context.getSharedPreferences(section, Context.MODE_PRIVATE)
            val v = runCatching { p.getString(key, null) }.getOrNull() ?: continue
            if (v.isEmpty() || v.startsWith(PREFIX)) continue
            val e = enc(v)
            if (e.startsWith(PREFIX)) p.edit().putString(key, e).apply()
        }
    }

    @Synchronized
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return g.generateKey()
    }
}
