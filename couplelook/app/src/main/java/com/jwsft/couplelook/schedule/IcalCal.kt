package com.jwsft.couplelook.schedule

import android.content.Context
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/*
 * iCal 주소로 받는 일정표: 구글 일정표 · 카카오 일정표 ([시보·알람] → 구글 일정표 / 카카오 일정표)
 *  - 다운로드 동기화: 캘린더 서비스가 만들어 주는 "iCal 형식 주소" 로 모든 일정(.ics 한 파일)을 받아 폰에 저장.
 *    로그인 없이 주소만으로 받음 (구글은 ID·비밀번호로 캘린더 서버(CalDAV)에 들어가는 것을 막아 두었고,
 *    카카오 톡캘린더는 CalDAV 가 없음). 캘린더가 여러 개면 주소를 한 줄에 하나씩.
 *    주소를 아는 사람은 누구나 일정을 볼 수 있으므로 비밀번호처럼 다룸.
 *  - 저장·조회·알림·자동 동기화는 네이버 일정표와 같음 ([CalSource])
 */
abstract class IcalUrlCal(
    id: String, prefsName: String, label: String, menuTitle: String, alertPrefix: String,
) : CalSource(id, prefsName, label, menuTitle, alertPrefix) {
    override val loginWhat = "주소"
    override val authFailShort = "주소가 맞지 않음"

    // ── 주소 (iCal 주소, 한 줄에 하나) ──

    fun savedUrls(context: Context): String = com.jwsft.couplelook.Secrets.dec(prefs(context).getString("urls", ""))

    fun saveUrls(context: Context, urls: String) {
        prefs(context).edit().putString("urls", com.jwsft.couplelook.Secrets.enc(urls.trim())).apply()
        changed()
    }

    override fun hasSavedLogin(context: Context): Boolean = parseUrls(savedUrls(context)).isNotEmpty()

    /** 주소가 틀렸거나 (404) 주소를 새로 만들어 옛 주소가 막혔거나 (401·403), 캘린더 파일이 아닌 것을 받음. */
    override fun isAuthFailure(e: Throwable): Boolean =
        Regex("HTTP (401|403|404|410)").containsMatchIn(e.message ?: "") || e is NotCalendarException ||
            e is java.net.MalformedURLException || e is IllegalArgumentException

    // ── 동기화 ──

    /** [다운로드 동기화] 창의 [동기화]: 끝나면 주소·일정 저장. */
    fun sync(context: Context, urls: String) =
        runSync(context, { p -> download(context, parseUrls(urls), p) }) { saveUrls(it, urls) }

    override fun fetchSaved(context: Context, onProgress: (String) -> Unit): List<CalEvent> =
        download(context, parseUrls(savedUrls(context)), onProgress)

    /**
     * 주소마다 .ics 를 받아 일정으로. 하나라도 실패하면 전체 실패 (일부만 저장하면 일정이 사라진 것처럼 보이므로).
     * 받은 글은 실패해도 그대로 저장 ([rawFile], 주소는 비밀이라 넣지 않음).
     */
    private fun download(context: Context, urls: List<String>, onProgress: (String) -> Unit): List<CalEvent> {
        require(urls.isNotEmpty()) { "주소가 없습니다" }
        val out = mutableListOf<CalEvent>()
        val raw = StringBuilder()
        try {
            urls.forEachIndexed { i, u ->
                onProgress(if (urls.size == 1) "일정 받는 중…" else "캘린더 받는 중… ${i + 1} / ${urls.size}")
                val ics = get(u)
                if (urls.size > 1) raw.append("===== 캘린더 ${i + 1} / ${urls.size} =====\n")
                raw.append(ics)
                if (!ics.endsWith("\n")) raw.append('\n')
                if (!ics.contains("BEGIN:VCALENDAR")) throw NotCalendarException()
                out += Ics.parse(ics)
            }
        } finally {
            if (raw.isNotEmpty()) saveRaw(context, raw)
        }
        return out
    }

    /** HTTPS GET (다른 주소로 넘겨주면 따라감). 응답 코드 400 이상이면 IOException ("HTTP 404" 등). */
    private fun get(url: String): String {
        var u = URL(url)
        repeat(5) {
            val c = u.openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 20_000
                c.readTimeout = 60_000
                c.instanceFollowRedirects = true
                c.setRequestProperty("User-Agent", "clock-app")
                c.setRequestProperty("Accept", "text/calendar, */*")
                val code = c.responseCode
                if (code in 300..399) {
                    // http ↔ https 처럼 프로토콜이 바뀌는 이동은 저절로 따라가지 않으므로 직접
                    u = URL(u, c.getHeaderField("Location") ?: throw IOException("HTTP $code"))
                    return@repeat
                }
                if (code >= 400) throw IOException("HTTP $code")
                return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                c.disconnect()
            }
        }
        throw IOException("너무 많이 넘겨짐")
    }

    /** 받은 것이 캘린더 파일이 아님 (로그인 화면 등 → 주소가 틀림). */
    private class NotCalendarException : IOException("캘린더 파일이 아님")

    companion object {
        /** 입력 글자 → 주소 목록 (빈 줄 무시, webcal:// → https://, 같은 주소는 한 번만). */
        fun parseUrls(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            .map { if (it.startsWith("webcal://", ignoreCase = true)) "https://" + it.substring(9) else it }
            .distinct()

        /** 주소처럼 보이는지 (http(s):// 로 시작). [동기화] 버튼을 켤지 정할 때. */
        fun looksValid(text: String): Boolean {
            val urls = parseUrls(text)
            return urls.isNotEmpty() && urls.all { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }
        }
    }
}

/**
 * 구글 일정표: 구글 캘린더의 "iCal 형식의 비공개 주소".
 * 주소 얻는 곳: 컴퓨터에서 calendar.google.com → 설정 → [내 캘린더의 설정] 에서 캘린더 → [캘린더 통합]
 * → [iCal 형식의 비공개 주소].
 */
object GoogleCal : IcalUrlCal(id = "google", prefsName = "google_cal", label = "구글 일정", menuTitle = "구글 일정표", alertPrefix = "g") {
    override val authFailText = "주소가 맞지 않습니다 (구글 캘린더 설정에서 [iCal 형식의 비공개 주소] 를 다시 복사하세요)"
    override val workName = "google_auto_sync"
    override val changedNoticeId get() = com.jwsft.couplelook.InfoNotice.ID_GOOGLE_CHANGED
    override val failedNoticeId get() = com.jwsft.couplelook.InfoNotice.ID_GOOGLE_FAILED
}

/**
 * 카카오 일정표: 카카오톡 톡캘린더의 "iCal 형식 주소".
 * 주소 얻는 곳: 카카오톡 → 톡캘린더 → 오른쪽 위 ≡ → ⚙ 설정 → [캘린더 관리] → 캘린더 → [iCal 형식 주소 만들기] → 링크 복사.
 */
object KakaoCal : IcalUrlCal(id = "kakao", prefsName = "kakao_cal", label = "카카오 일정", menuTitle = "카카오 일정표", alertPrefix = "k") {
    override val authFailText = "주소가 맞지 않습니다 (톡캘린더 설정 → 캘린더 관리 에서 [iCal 형식 주소] 를 다시 복사하세요)"
    override val workName = "kakao_auto_sync"
    override val changedNoticeId get() = com.jwsft.couplelook.InfoNotice.ID_KAKAO_CHANGED
    override val failedNoticeId get() = com.jwsft.couplelook.InfoNotice.ID_KAKAO_FAILED
}

/**
 * MS 아웃룩 일정표: Outlook 일정의 "게시한 일정" ICS 링크 (Outlook.com · Microsoft 365 공통).
 * 주소 얻는 곳: 컴퓨터 브라우저에서 outlook.live.com (회사·학교 계정은 outlook.office.com) → ⚙ 설정 → 일정 → [공유 일정]
 * → [일정 게시] 에서 캘린더와 "모든 세부 정보 보기" 선택 → [게시] → ICS 링크 복사.
 */
object OutlookCal : IcalUrlCal(id = "outlook", prefsName = "outlook_cal", label = "아웃룩 일정", menuTitle = "MS 아웃룩 일정표", alertPrefix = "o") {
    override val authFailText = "주소가 맞지 않습니다 (Outlook 설정 → 일정 → 공유 일정 → [일정 게시] 에서 ICS 링크를 다시 복사하세요)"
    override val workName = "outlook_auto_sync"
    override val changedNoticeId get() = com.jwsft.couplelook.InfoNotice.ID_OUTLOOK_CHANGED
    override val failedNoticeId get() = com.jwsft.couplelook.InfoNotice.ID_OUTLOOK_FAILED
}
