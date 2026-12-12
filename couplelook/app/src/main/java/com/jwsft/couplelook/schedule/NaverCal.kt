package com.jwsft.couplelook.schedule

import android.content.Context
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/*
 * 네이버 일정표 ([시보·알람] → 네이버 일정표)
 *  - 다운로드 동기화: 네이버 CalDAV 서버에 ID·비밀번호로 접속해 모든 일정(.ics)을 받아 폰에 저장
 *    (C:\tools\Calendar\NaverCal.java 와 같은 방식: principal → 캘린더 홈 → 캘린더 목록 → 일정 파일 GET)
 *  - 저장·조회·알림·자동 동기화는 구글 일정표와 같음 ([CalSource])
 */
object NaverCal : CalSource(id = "naver", prefsName = "naver_cal", label = "네이버 일정", menuTitle = "네이버 일정표", alertPrefix = "n") {
    private const val HOST = "https://caldav.calendar.naver.com"

    override val loginWhat = "ID·앱 비밀번호"
    override val authFailShort = "ID 또는 비밀번호가 맞지 않음"
    override val authFailText = "ID 또는 비밀번호가 맞지 않습니다 (2단계 인증을 쓰면 앱 비밀번호)"
    override val workName = "naver_auto_sync"
    /** 예전부터 쓰던 작업 클래스 (이미 걸려 있는 주기 작업이 그대로 돌게). */
    override val workerClass: Class<out androidx.work.ListenableWorker> get() = NaverSyncWorker::class.java
    override val changedNoticeId get() = com.jwsft.couplelook.InfoNotice.ID_NAVER_CHANGED
    override val failedNoticeId get() = com.jwsft.couplelook.InfoNotice.ID_NAVER_FAILED

    // ── 로그인 정보 ──

    fun savedId(context: Context): String = prefs(context).getString("id", "") ?: ""
    fun savedPw(context: Context): String = com.jwsft.couplelook.Secrets.dec(prefs(context).getString("pw", ""))

    fun saveLogin(context: Context, id: String, pw: String) {
        prefs(context).edit().putString("id", id.trim()).putString("pw", com.jwsft.couplelook.Secrets.enc(pw)).apply()
        changed()
    }

    override fun hasSavedLogin(context: Context): Boolean = savedId(context).isNotBlank() && savedPw(context).isNotEmpty()

    override fun isAuthFailure(e: Throwable): Boolean = e.message?.contains("HTTP 401") == true

    // ── 동기화 ──

    /** [다운로드 동기화] 창의 [동기화]: 끝나면 ID·비밀번호·일정 저장. */
    fun sync(context: Context, id: String, pw: String) =
        runSync(context, { p -> download(context, id.trim(), pw, p) }) { saveLogin(it, id, pw) }

    override fun fetchSaved(context: Context, onProgress: (String) -> Unit): List<CalEvent> =
        download(context, savedId(context), savedPw(context), onProgress)

    private fun download(context: Context, id: String, pw: String, onProgress: (String) -> Unit): List<CalEvent> {
        val auth = "Basic " + Base64.encodeToString("$id:$pw".toByteArray(), Base64.NO_WRAP)
        val ns = "<d:propfind xmlns:d=\"DAV:\" xmlns:c=\"urn:ietf:params:xml:ns:caldav\"><d:prop>%s</d:prop></d:propfind>"

        // 1) principal → 2) 캘린더 홈 → 3) 캘린더 목록
        var x = req("PROPFIND", "$HOST/", "0", ns.format("<d:current-user-principal/>"), auth)
        val principal = first(x, "current-user-principal") ?: throw IOException("사용자 정보를 찾지 못했습니다 (로그인 실패 또는 서버 응답 이상)")
        x = req("PROPFIND", abs(principal), "0", ns.format("<c:calendar-home-set/>"), auth)
        val home = first(x, "calendar-home-set") ?: throw IOException("캘린더를 찾지 못했습니다 (서버 응답 이상)")
        x = req("PROPFIND", abs(home), "1", ns.format("<d:resourcetype/>"), auth)
        val cals = x.split(Regex("(?i)<(?:\\w+:)?response>"))
            .filter { Regex("<(?:\\w+:)?calendar[\\s/>]").containsMatchIn(it) }
            .mapNotNull { first(it, "href") }

        // 네이버 서버는 calendar-data 를 주지 않으므로 파일 목록만 받고 하나씩 GET
        val q = "<c:calendar-query xmlns:d=\"DAV:\" xmlns:c=\"urn:ietf:params:xml:ns:caldav\">" +
            "<d:prop><d:getetag/></d:prop><c:filter><c:comp-filter name=\"VCALENDAR\">" +
            "<c:comp-filter name=\"VEVENT\"/></c:comp-filter></c:filter></c:calendar-query>"
        val files = cals.flatMap { cal ->
            Regex("<(?:\\w+:)?href>([^<]+\\.ics)</(?:\\w+:)?href>").findAll(req("REPORT", abs(cal), "1", q, auth)).map { it.groupValues[1] }.toList()
        }.distinct()

        val out = mutableListOf<CalEvent>()
        val raw = StringBuilder() // 받은 일정 파일들을 그대로 ([rawFile])
        files.forEachIndexed { i, f ->
            onProgress("일정 받는 중… ${i + 1} / ${files.size}")
            val ics = runCatching { req("GET", abs(f), null, "", auth) }.getOrNull() ?: return@forEachIndexed
            raw.append("===== 파일 ${i + 1} / ${files.size}: ${f.substringAfterLast('/')} =====\n").append(ics)
            if (!ics.endsWith("\n")) raw.append('\n')
            out += runCatching { Ics.parse(ics) }.getOrElse { emptyList() } // 파일 하나가 이상해도 나머지는 받음
        }
        saveRaw(context, if (raw.isEmpty()) "(일정 파일 없음)\n" else raw)
        return out
    }

    /**
     * CalDAV 요청 한 건. PROPFIND / REPORT 는 HttpURLConnection 이 허용하지 않으므로 TLS 소켓으로 HTTP/1.1 을 직접 보냄.
     * 응답 코드 400 이상이면 IOException ("HTTP 401" 등).
     */
    private fun req(method: String, url: String, depth: String?, body: String, auth: String): String {
        val u = URI(url)
        val host = u.host
        val port = if (u.port > 0) u.port else 443
        val path = (u.rawPath?.ifEmpty { "/" } ?: "/") + (u.rawQuery?.let { "?$it" } ?: "")
        val bytes = body.toByteArray(Charsets.UTF_8)
        val socket = SSLSocketFactory.getDefault().createSocket(host, port) as SSLSocket
        socket.use { s ->
            s.soTimeout = 20_000
            s.startHandshake()
            if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(host, s.session)) throw IOException("인증서 확인 실패")
            val head = buildString {
                append("$method $path HTTP/1.1\r\n")
                append("Host: $host\r\n")
                append("Authorization: $auth\r\n")
                append("User-Agent: clock-app\r\n")
                append("Accept: */*\r\n")
                append("Connection: close\r\n")
                if (depth != null) append("Depth: $depth\r\n")
                if (method != "GET") {
                    append("Content-Type: application/xml; charset=utf-8\r\n")
                    append("Content-Length: ${bytes.size}\r\n")
                }
                append("\r\n")
            }
            val os = s.getOutputStream()
            os.write(head.toByteArray(Charsets.UTF_8))
            if (method != "GET") os.write(bytes)
            os.flush()

            val input = s.getInputStream().buffered()
            val status = readLine(input) ?: throw IOException("응답 없음")
            val code = status.split(' ').getOrNull(1)?.toIntOrNull() ?: throw IOException("잘못된 응답: $status")
            val headers = mutableMapOf<String, String>()
            while (true) {
                val l = readLine(input) ?: break
                if (l.isEmpty()) break
                val i = l.indexOf(':')
                if (i > 0) headers[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim()
            }
            val data = when {
                headers["transfer-encoding"]?.contains("chunked", true) == true -> readChunked(input)
                headers["content-length"] != null -> readN(input, headers["content-length"]!!.toInt())
                else -> input.readBytes()
            }
            if (code >= 400) throw IOException("$method -> HTTP $code")
            return String(data, Charsets.UTF_8)
        }
    }

    private fun readLine(input: InputStream): String? {
        val b = ByteArrayOutputStream()
        while (true) {
            val c = input.read()
            if (c < 0) return if (b.size() == 0) null else b.toString("UTF-8")
            if (c == '\n'.code) return b.toString("UTF-8").trimEnd('\r')
            b.write(c)
        }
    }

    private fun readN(input: InputStream, n: Int): ByteArray {
        val buf = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = input.read(buf, off, n - off)
            if (r < 0) break
            off += r
        }
        return if (off == n) buf else buf.copyOf(off)
    }

    private fun readChunked(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        while (true) {
            val size = readLine(input)?.substringBefore(';')?.trim()?.toIntOrNull(16) ?: break
            if (size == 0) break
            out.write(readN(input, size))
            readLine(input) // 조각 끝 CRLF
        }
        return out.toByteArray()
    }

    private fun first(xml: String, tag: String): String? =
        Regex("<(?:\\w+:)?$tag[^>]*>\\s*(?:<(?:\\w+:)?href[^>]*>)?([^<]+)", RegexOption.DOT_MATCHES_ALL).find(xml)?.groupValues?.get(1)?.trim()

    private fun abs(href: String) = if (href.startsWith("http")) href else HOST + href
}
