package com.jwsft.couplelook.auto

import android.content.Context
import android.util.Log
import com.jwsft.couplelook.BuildConfig
import com.kakao.sdk.auth.AuthApiClient
import com.kakao.sdk.common.KakaoSdk
import com.kakao.sdk.common.model.ClientError
import com.kakao.sdk.common.model.ClientErrorCause
import com.kakao.sdk.talk.TalkApiClient
import com.kakao.sdk.template.model.Link
import com.kakao.sdk.template.model.TextTemplate
import com.kakao.sdk.user.UserApiClient
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 카카오톡 "나에게 보내기" ([커플] → 커플 등록 → 카카오톡). 카카오 공식 SDK 사용.
 *
 * 개발자가 카카오 개발자 사이트(developers.kakao.com)에 앱을 **하나** 등록해 두고 ([플랫폼 → Android] 에 패키지 이름·키 해시,
 * [동의항목] 에 "카카오톡 메시지 전송"), 앱에는 공개용 **네이티브 앱 키** 만 넣음 (gradle.properties 의 kakao.nativeKey).
 * 사용자는 [카카오톡으로 로그인] → 카카오톡 앱에서 동의 한 번 (카카오톡이 없으면 카카오 계정 로그인 화면).
 * 토큰 저장·자동 갱신은 SDK 가 함 (SDK 자체 저장소, 설정 백업에는 안 들어감 → 복원 뒤 다시 로그인).
 * 메시지는 로그인한 사용자 자신의 "나와의 채팅" 으로 감.
 */
object Kakao {
    private const val TAG = "Kakao"
    private const val SCOPE = "talk_message"

    /** 카카오톡 텍스트 메시지 한 건의 최대 글자 수 (넘으면 나눠 보냄). */
    private const val TEXT_MAX = 200

    @Volatile
    private var initialized = false

    /** 이 빌드에 네이티브 앱 키가 있는지 (없으면 카카오톡 기능 꺼짐). */
    val available: Boolean get() = BuildConfig.KAKAO_NATIVE_KEY.isNotBlank()

    private fun init(context: Context): Boolean {
        if (!available) return false
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    KakaoSdk.init(context.applicationContext, BuildConfig.KAKAO_NATIVE_KEY)
                    initialized = true
                }
            }
        }
        return true
    }

    /** 확인 번호 (6자리) 를 맞혀 로그인을 마쳤는지 (user_prefs, 설정 백업에는 안 들어감). */
    private const val KEY_VERIFIED = "kakao_verified"

    /** 로그인을 마쳤는지: 토큰이 있고 + 카카오톡으로 받은 확인 번호를 맞힘 (만료된 토큰은 보낼 때 SDK 가 갱신). */
    fun linked(context: Context): Boolean = hasToken(context) && prefs(context).getBoolean(KEY_VERIFIED, false)

    /** 토큰만 있는지 (카카오 로그인은 됐지만 확인 번호를 아직 안 맞힘). */
    fun hasToken(context: Context): Boolean = init(context) && AuthApiClient.instance.hasToken()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)

    /**
     * 확인 번호 6자리를 만들어 카카오톡 "나와의 채팅" 으로 보내고 그 번호를 돌려줌 (보내지 못하면 예외).
     * 화면에서 사용자가 같은 번호를 넣으면 [markVerified] → 로그인 끝. 백그라운드 스레드에서.
     */
    fun sendCode(context: Context): String {
        val code = "%06d".format(java.security.SecureRandom().nextInt(1_000_000))
        prefs(context).edit().putBoolean(KEY_VERIFIED, false).apply()
        sendMemo(context, "🔐 CoupleLook 카카오 연결 확인 번호: $code\nCoupleLook 앱의 확인 칸에 이 6자리를 넣으세요.", verified = false)
        return code
    }

    fun markVerified(context: Context) = prefs(context).edit().putBoolean(KEY_VERIFIED, true).apply()

    /** [앱 개발 디버깅 정보 전송] (카카오): 메인 화면이 나올 때 텔레그램과 같은 디버깅 정보를 나에게 보내기. 설정 백업에 들어감. */
    private const val KEY_DEBUG = "kk_debug"

    fun debugSwitch(context: Context): Boolean = prefs(context).getBoolean(KEY_DEBUG, false)

    fun setDebug(context: Context, on: Boolean) = prefs(context).edit().putBoolean(KEY_DEBUG, on).apply()

    /** 디버깅 정보를 실제로 보낼지: 스위치가 켜져 있고 로그인 (확인 번호까지) 이 끝남. */
    fun debugOn(context: Context): Boolean = debugSwitch(context) && linked(context)

    /**
     * [카카오톡으로 로그인]: 카카오톡 앱이 있으면 카카오톡으로, 없거나 실패하면 카카오 계정(웹) 으로.
     * 로그인 뒤 "카카오톡 메시지 전송" 동의가 없으면 추가 동의를 받음. [onResult] = null 이면 성공, 아니면 안내 문구 (메인 스레드).
     * [context] 는 Activity 여야 함 (로그인 화면을 띄움).
     */
    fun login(context: Context, onResult: (String?) -> Unit) {
        if (!init(context)) return onResult("이 빌드에는 카카오 앱 키가 없습니다")
        val users = UserApiClient.instance
        fun ensureScope() {
            users.scopes(listOf(SCOPE)) { info, err ->
                val agreed = info?.scopes?.firstOrNull { it.id == SCOPE }?.agreed == true
                if (err == null && agreed) return@scopes onResult(null)
                users.loginWithNewScopes(context, listOf(SCOPE)) { _, e2 ->
                    onResult(e2?.let { message(it) })
                }
            }
        }
        fun account() {
            users.loginWithKakaoAccount(context) { _, e ->
                if (e != null) onResult(message(e)) else ensureScope()
            }
        }
        if (users.isKakaoTalkLoginAvailable(context)) {
            users.loginWithKakaoTalk(context) { _, e ->
                when {
                    e == null -> ensureScope()
                    // 사용자가 카카오톡 화면에서 취소함 → 웹 로그인으로 넘기지 않음
                    e is ClientError && e.reason == ClientErrorCause.Cancelled -> onResult("로그인을 취소했습니다")
                    else -> account() // 카카오톡에 로그인 안 되어 있음 등
                }
            }
        } else {
            account()
        }
    }

    /** 로그아웃 (이 폰의 토큰 지움). */
    fun logout(context: Context, onDone: () -> Unit) {
        prefs(context).edit().remove(KEY_VERIFIED).apply()
        if (!init(context)) return onDone()
        UserApiClient.instance.logout { onDone() }
    }

    /**
     * 나에게 보내기. 200자가 넘으면 줄 단위로 나눠 여러 건. [link] = [지도 보기] 버튼 주소
     * (카카오 앱 설정 [플랫폼 → Web] 에 등록한 도메인만 열림. null 이면 버튼 없음).
     * **백그라운드 스레드에서** (SDK 응답을 기다림). 실패하면 읽을 수 있는 문구의 예외.
     */
    fun sendMemo(context: Context, text: String, link: String? = null, verified: Boolean = true) {
        require(init(context)) { "이 빌드에는 카카오 앱 키가 없습니다" }
        require(AuthApiClient.instance.hasToken()) { "카카오 로그인이 안 되어 있습니다 (커플 → 커플 등록 → 카카오톡으로 로그인)" }
        require(!verified || linked(context)) { "카카오 로그인 확인 번호를 아직 넣지 않았습니다 (커플 → 커플 등록 → 카카오톡)" }
        // 버튼 링크는 카카오 콘솔 [플랫폼 → Web] 에 등록한 도메인만 열리고, 아니면 등록된 도메인 (예: 공유기 주소) 이 열림
        // → 버튼 없이 보냄 (빈 링크). 지도 주소는 본문에 들어 있음. link 는 그 도메인이 콘솔에 등록된 경우에만 넘길 것.
        split(text).forEach { part ->
            val latch = CountDownLatch(1)
            var error: Throwable? = null
            val template = TextTemplate(
                text = part,
                link = if (link != null) Link(webUrl = link, mobileWebUrl = link) else Link(),
                buttonTitle = if (link != null) "지도 보기" else null,
            )
            TalkApiClient.instance.sendDefaultMemo(template) { e ->
                error = e
                latch.countDown()
            }
            if (!latch.await(20, TimeUnit.SECONDS)) throw IllegalStateException("카카오 응답이 없습니다 (인터넷 연결 확인)")
            error?.let { throw IllegalStateException(message(it)) }
        }
    }

    /** 시험 전송. 결과 문구. 백그라운드 스레드에서. */
    fun sendTest(context: Context): String = try {
        sendMemo(context, "✅ CoupleLook: 카카오톡 나에게 보내기 시험")
        "보냈습니다. 카카오톡의 '나와의 채팅' 을 확인하세요."
    } catch (e: Exception) {
        e.message ?: e.toString()
    }

    private fun message(e: Throwable): String {
        Log.w(TAG, "카카오 오류", e)
        val m = e.toString()
        return when {
            m.contains("insufficient scopes", true) || m.contains("InsufficientScope") ->
                "'카카오톡 메시지 전송' 동의가 필요합니다. 다시 로그인하세요"
            m.contains("keyhash", true) || m.contains("key hash", true) ->
                "카카오 콘솔에 이 앱의 키 해시가 등록되지 않았습니다 ($m)"
            m.contains("InvalidToken") -> "카카오 로그인이 만료되었습니다. 다시 로그인하세요"
            else -> "카카오 오류: " + (e.message ?: m)
        }
    }

    private fun split(text: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        text.lines().forEach { line ->
            var l = line
            while (l.length > TEXT_MAX) {
                if (cur.isNotEmpty()) { out += cur.toString(); cur.clear() }
                out += l.take(TEXT_MAX)
                l = l.drop(TEXT_MAX)
            }
            if (cur.length + l.length + 1 > TEXT_MAX && cur.isNotEmpty()) { out += cur.toString(); cur.clear() }
            if (cur.isNotEmpty()) cur.append('\n')
            cur.append(l)
        }
        if (cur.isNotBlank()) out += cur.toString()
        return out.take(5)
    }
}
