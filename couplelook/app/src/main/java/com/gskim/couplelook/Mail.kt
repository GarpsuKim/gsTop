package com.gskim.couplelook

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import java.util.UUID
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * 이메일 서버 (커플 등록 창에서 목록으로 고름).
 * 모두 보내기 = SMTP 465 (처음부터 TLS) + AUTH PLAIN, 받기 = IMAP 993 (TLS) + AUTHENTICATE PLAIN (서버가 안 받으면 LOGIN).
 * 로그인은 계정 비밀번호가 아니라 각 메일 서비스에서 만든 "앱 비밀번호" 로 (구글 · 야후는 꼭, 네이버 · 카카오는 2단계 인증이면 꼭).
 * 네이트는 계정 비밀번호 + 아이디는 @ 앞만 (네이트 메일 환경설정 → IMAP/SMTP 설정정보).
 * 네이버 · 카카오 · 네이트는 메일 환경설정에서 IMAP/SMTP 사용을 켜야 함.
 */
enum class MailServer(val label: String, val domain: String, val smtp: String, val imap: String) {
    Naver("naver", "naver.com", "smtp.naver.com", "imap.naver.com"),
    Kakao("kakao", "kakao.com", "smtp.kakao.com", "imap.kakao.com"),
    Google("google", "gmail.com", "smtp.gmail.com", "imap.gmail.com"),
    Yahoo("yahoo", "yahoo.com", "smtp.mail.yahoo.com", "imap.mail.yahoo.com"),
    Nate("nate", "nate.com", "smtp.mail.nate.com", "imap.nate.com"),
    ;

    /** 로그인 아이디: 네이트는 @ 앞만 (예: garpsu), 다른 곳은 주소 전체. */
    fun loginFor(email: String) = if (this == Nate) email.substringBefore('@') else email

    /** 앱 비밀번호가 아니라 계정 비밀번호로 로그인하는 곳 (네이트). */
    val accountPassword get() = this == Nate

    /** 다음 · 한메일 주소는 카카오 메일이지만 서버 이름이 다름 (smtp.daum.net · imap.daum.net). */
    fun smtpFor(email: String) = if (isDaum(email)) "smtp.daum.net" else smtp
    fun imapFor(email: String) = if (isDaum(email)) "imap.daum.net" else imap

    companion object {
        fun of(name: String?): MailServer? = entries.firstOrNull { it.name == name }

        /** 주소의 @ 뒤로 서버 짐작 (모르는 곳이면 null). */
        fun guess(email: String): MailServer? {
            val d = email.substringAfterLast('@', "").trim().lowercase(Locale.ROOT)
            return when {
                d == "naver.com" -> Naver
                d == "kakao.com" || d == "daum.net" || d == "hanmail.net" -> Kakao
                d == "gmail.com" || d == "googlemail.com" -> Google
                d.startsWith("yahoo.") || d == "ymail.com" -> Yahoo
                d == "nate.com" -> Nate
                else -> null
            }
        }

        private fun isDaum(email: String) =
            email.substringAfterLast('@', "").lowercase(Locale.ROOT).let { it == "daum.net" || it == "hanmail.net" }
    }
}

/** 메일 보내기 · 받기 (외부 라이브러리 없이 SMTP · IMAP 을 직접). 모두 IO 스레드에서, 실패하면 [MailException]. */
object Mail {
    private const val SMTP_PORT = 465
    private const val IMAP_PORT = 993
    private const val TIMEOUT_MS = 20_000

    class MailException(message: String) : Exception(message)

    /** 이메일 주소 형식 (아주 느슨하게: 무엇@무엇.무엇). */
    fun isAddress(s: String) = Regex("""^[^@\s]+@[^@\s]+\.[^@\s]+$""").matches(s.trim())

    // ─────────────────────────────── 보내기 (SMTP) ───────────────────────────────

    /** 첨부 파일 하나: 받는 쪽에 보일 이름 · 종류 · 크기 (바이트) · 내용을 여는 함수 (보낼 때 한 번 열어 조금씩 읽음). */
    class Attachment(val name: String, val mime: String, val size: Long, val open: () -> InputStream)

    /** base64 로 보낼 때의 대략 크기 (4/3 배 + 줄바꿈 + 머리). 서버의 SIZE 한도와 견줌. */
    fun encodedSize(attachments: List<Attachment>): Long =
        attachments.sumOf { it.size * 4 / 3 * 78 / 76 + 600 } + 8 * 1024

    /**
     * [user] 계정으로 [to] 에게 메일 한 통 ([attachments] 가 있으면 첨부, 파일은 조금씩 읽어 바로 보냄).
     * 서버가 EHLO 에 SIZE 한도를 알려 주면 먼저 견주어, 넘으면 보내지 않고 [MailException].
     */
    suspend fun send(
        server: MailServer,
        user: String,
        password: String,
        to: List<String>,
        subject: String,
        body: String,
        fromName: String = "",
        attachments: List<Attachment> = emptyList(),
        headers: List<Pair<String, String>> = emptyList(),
    ) = withContext(Dispatchers.IO) {
        require(to.isNotEmpty())
        open(server.smtpFor(user), SMTP_PORT).use { s ->
            val io = Line(s)
            io.smtp(220, null)
            val ehlo = io.smtp(250, "EHLO couplelook")
            // 예: "250-SIZE 36700160" → 그 서버가 받는 메일 한 통의 최대 크기
            val limit = Regex("""(?:^|\s)SIZE\s+(\d+)""").find(ehlo)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            val size = encodedSize(attachments)
            if (attachments.isNotEmpty() && limit > 0 && size > limit) {
                throw MailException("첨부 파일이 너무 큽니다: 약 ${mb(size)} (${server.label} 메일 한 통 한도 ${mb(limit)})")
            }
            val plain = b64("\u0000${server.loginFor(user)}\u0000$password".toByteArray(Charsets.UTF_8))
            io.smtp(235, "AUTH PLAIN $plain", hide = true) { code, text ->
                if (code == 535 || code == 534 || code == 530 || code == 553) "로그인 실패 (주소 · 비밀번호 · ${server.label} 메일의 SMTP 사용 설정 확인): $text"
                else null
            }
            io.smtp(250, "MAIL FROM:<$user>")
            to.forEach { io.smtp(250, "RCPT TO:<$it>", alsoOk = 251) }
            io.smtp(354, "DATA")
            if (attachments.isEmpty()) {
                io.raw(message(user, fromName, to, subject, body))
            } else {
                writeMessage(io.out, user, fromName, to, subject, body, attachments, headers)
                io.out.flush()
                s.soTimeout = 180_000 // 큰 첨부는 서버가 검사하느라 "250" 이 늦게 옴
            }
            io.smtp(250, ".")
            runCatching { io.send("QUIT") }
        }
    }

    /** 보낼 메일 원문 (머리 + 본문을 UTF-8 base64 로, 줄 끝 CRLF). */
    private fun message(from: String, fromName: String, to: List<String>, subject: String, body: String) = buildString {
        append(head(from, fromName, to, subject))
        append("Content-Type: text/plain; charset=UTF-8\r\n")
        append("Content-Transfer-Encoding: base64\r\n\r\n")
        append(bodyLines(body))
    }

    private fun head(from: String, fromName: String, to: List<String>, subject: String, extra: List<Pair<String, String>> = emptyList()) = buildString {
        val date = ZonedDateTime.now().format(DateTimeFormatter.RFC_1123_DATE_TIME)
        append("From: ").append(if (fromName.isBlank()) from else "${word(fromName)} <$from>").append("\r\n")
        append("To: ").append(to.joinToString(", ")).append("\r\n")
        append("Subject: ").append(word(subject)).append("\r\n")
        append("Date: ").append(date).append("\r\n")
        // @ 뒤는 보내는 사람의 실제 도메인 (예: naver.com). 없는 도메인 (예전 "@couplelook") 은 받는 쪽 메일 분류에서 의심 점수가 붙음
        val idDomain = from.substringAfterLast('@', "").ifBlank { "localhost" }
        append("Message-ID: <").append(UUID.randomUUID()).append('@').append(idDomain).append(">\r\n")
        extra.forEach { (k, v) -> append(k).append(": ").append(v).append("\r\n") }
        append("MIME-Version: 1.0\r\n")
    }

    private fun bodyLines(body: String) = buildString {
        b64(body.replace("\n", "\r\n").toByteArray(Charsets.UTF_8)).chunked(76).forEach { append(it).append("\r\n") }
    }

    /**
     * 첨부가 있는 메일 원문 (multipart/mixed) 을 [out] 에 바로 씀: 본문 + 파일마다 base64 (76자 줄).
     * 파일은 57 KB 씩 읽어 바꾸므로 큰 동영상도 메모리에 다 올리지 않음. base64 줄은 '.' 으로 시작하지 않아 SMTP 점 처리가 필요 없음.
     */
    internal fun writeMessage(
        out: OutputStream,
        from: String,
        fromName: String,
        to: List<String>,
        subject: String,
        body: String,
        attachments: List<Attachment>,
        headers: List<Pair<String, String>> = emptyList(),
    ) {
        val boundary = "=_couplelook_" + UUID.randomUUID().toString().replace("-", "")
        fun w(text: String) = out.write(text.toByteArray(Charsets.UTF_8))
        w(head(from, fromName, to, subject, headers))
        w("Content-Type: multipart/mixed; boundary=\"$boundary\"\r\n\r\n")
        w("--$boundary\r\n")
        w("Content-Type: text/plain; charset=UTF-8\r\n")
        w("Content-Transfer-Encoding: base64\r\n\r\n")
        w(bodyLines(body))
        val enc = Base64.getEncoder()
        val buf = ByteArray(57 * 1024) // 57 바이트 = base64 76자 한 줄
        for (a in attachments) {
            val name = word(a.name.replace("\"", "'"))
            w("--$boundary\r\n")
            w("Content-Type: ${a.mime.ifBlank { "application/octet-stream" }}; name=\"$name\"\r\n")
            w("Content-Disposition: attachment; filename=\"$name\"\r\n")
            w("Content-Transfer-Encoding: base64\r\n\r\n")
            a.open().use { input ->
                while (true) {
                    // 끝이 아니면 57 의 배수만큼 꽉 채워 읽어야 줄이 딱 맞음
                    var n = 0
                    while (n < buf.size) {
                        val r = input.read(buf, n, buf.size - n)
                        if (r < 0) break
                        n += r
                    }
                    if (n == 0) break
                    val text = enc.encodeToString(if (n == buf.size) buf else buf.copyOf(n))
                    var i = 0
                    while (i < text.length) {
                        val end = minOf(i + 76, text.length)
                        out.write(text.substring(i, end).toByteArray(Charsets.US_ASCII))
                        out.write(CRLF)
                        i = end
                    }
                    if (n < buf.size) break
                }
            }
        }
        w("--$boundary--\r\n")
    }

    private val CRLF = "\r\n".toByteArray(Charsets.US_ASCII)

    /** "12.3 MB" (1 MB 아래는 "85 KB") */
    fun mb(bytes: Long): String =
        if (bytes < 1024L * 1024) "${(bytes + 1023) / 1024} KB"
        else String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)

    /** 머리 글자 (한글 등): =?UTF-8?B?…?= */
    private fun word(s: String) =
        if (s.all { it.code in 32..126 }) s else "=?UTF-8?B?${b64(s.toByteArray(Charsets.UTF_8))}?="

    // ─────────────────────────────── 받기 (IMAP) ───────────────────────────────

    /** [countAll] 결과: 찾은 메일 수 + 처음 찾은 폴더 이름 (사람이 읽는 글자, 예: "INBOX" · "내게쓴메일함"). */
    data class Found(val count: Int, val folder: String?)

    /**
     * 메일함의 **모든 폴더** (받은편지함 먼저) 에서 제목에 [token] (영문 · 숫자) 이 들어간 메일이 몇 통인지
     * (읽기 전용 EXAMINE 으로 열어 봄, 읽음 표시 안 바뀜). 네이버는 나에게 보낸 메일이 받은메일함이 아니라 내게쓴메일함에 들어감.
     * 로그인 · 연결이 안 되면 [MailException].
     */
    suspend fun countAll(server: MailServer, user: String, password: String, token: String): Found =
        countAllAt(server.imapFor(user), IMAP_PORT, server.label, server.loginFor(user), password, token)

    internal suspend fun countAllAt(host: String, port: Int, label: String, user: String, password: String, token: String): Found =
        withContext(Dispatchers.IO) {
        open(host, port).use { s ->
            val io = Line(s)
            imapLogin(io, label, user, password)
            var tag = 2
            var total = 0
            var first: String? = null
            // 보낸메일함 · 임시보관함은 빼고 (나에게 보낸 메일의 '보낸 사본' 을 받은 것으로 치지 않게)
            for (folder in folders(io, "a${tag++}", skipSent = true)) {
                if (io.imapOrNull("a${tag++}", "EXAMINE ${quote(folder)}") == null) continue
                val n = (io.imapOrNull("a${tag++}", "SEARCH SUBJECT \"$token\"") ?: continue)
                    .filter { it.startsWith("* SEARCH") }
                    .sumOf { it.removePrefix("* SEARCH").trim().split(' ').count { x -> x.isNotBlank() } }
                if (n > 0 && first == null) first = decodeFolder(folder)
                total += n
            }
            runCatching { io.send("a$tag LOGOUT") }
            Found(total, first)
        }
        }

    /** IMAP 폴더 이름 (modified UTF-7, 예: "&vMTUXNVo-") → 사람이 읽는 글자. "&-" 는 "&". */
    internal fun decodeFolder(name: String): String = Regex("&([^-]*)-").replace(name) { m ->
        val b = m.groupValues[1]
        if (b.isEmpty()) "&" else runCatching {
            val std = b.replace(',', '/').let { it + "=".repeat((4 - it.length % 4) % 4) }
            String(Base64.getDecoder().decode(std), Charsets.UTF_16BE)
        }.getOrDefault(m.value)
    }

    /**
     * **모든 폴더** (받은편지함 먼저, 그다음 스팸함 · 메일 분류 규칙으로 옮겨진 폴더 등 열 수 있는 모든 폴더) 에서 [from] 이 보낸, 제목에 [token] 이 든 **안 읽은** 메일을 하나씩 [dir] 에 원문 파일로 받아 [handle] 에 줌.
     * [handle] 이 true 를 돌려주면 그 메일을 읽음으로 표시 (다음에 다시 받지 않음). [maxBytes] 보다 큰 메일은 받지 않고 [tooBig] 에 알림.
     * 받은 (handle 한) 메일 수. 로그인 · 연결이 안 되면 [MailException].
     */
    suspend fun fetchNew(
        server: MailServer,
        user: String,
        password: String,
        from: String,
        token: String,
        dir: File,
        maxBytes: Long,
        tooBig: (Long) -> Unit = {},
        handle: (File) -> Boolean,
    ): Int = fetchNewAt(server.imapFor(user), IMAP_PORT, server.label, server.loginFor(user), password, from, token, dir, maxBytes, tooBig, handle)

    internal suspend fun fetchNewAt(
        host: String,
        port: Int,
        label: String,
        user: String,
        password: String,
        from: String,
        token: String,
        dir: File,
        maxBytes: Long,
        tooBig: (Long) -> Unit = {},
        handle: (File) -> Boolean,
    ): Int = withContext(Dispatchers.IO) {
        open(host, port).use { s ->
            val io = Line(s)
            imapLogin(io, label, user, password)
            var tag = 2
            val folders = folders(io, "a${tag++}")
            var n = 0
            // 같은 메일이 여러 폴더에 보이는 곳 (구글: 받은편지함 + 전체보관함 등) 에서 두 번 받지 않게
            val done = HashSet<String>()
            for ((fi, folder) in folders.withIndex()) {
                // 읽음 표시를 하려면 EXAMINE 이 아니라 SELECT. 못 여는 폴더는 건너뛰고 다음 폴더
                if (io.imapOrNull("a${tag++}", "SELECT ${quote(folder)}") == null) continue
                // 제목은 한글이라 =?UTF-8?B?…?= 로 오므로 서버 검색은 보낸 사람 + 안 읽음만, 제목은 머리만 받아 여기서 확인
                val uids = (io.imapOrNull("a${tag++}", "UID SEARCH UNSEEN FROM ${quote(from)}") ?: continue)
                    .filter { it.startsWith("* SEARCH") }
                    .flatMap { it.removePrefix("* SEARCH").trim().split(' ') }
                    .mapNotNull { it.toLongOrNull() }
                    .sorted()
                for (uid in uids) {
                    // 크기 + 제목 · Message-ID 머리만 먼저 (커플룩 메일이 아니면 건드리지 않음, 너무 크면 받지 않고 읽음 표시만)
                    val head = java.io.ByteArrayOutputStream()
                    val size = io.imap(
                        "a${tag++}",
                        "UID FETCH $uid (RFC822.SIZE BODY.PEEK[HEADER.FIELDS (SUBJECT MESSAGE-ID)])",
                        literal = { head },
                    ).firstNotNullOfOrNull { Regex("""RFC822\.SIZE (\d+)""").find(it)?.groupValues?.get(1)?.toLongOrNull() } ?: 0L
                    val fields = head.toString(Charsets.UTF_8).replace(Regex("""\r?\n[ \t]+"""), " ").lines()
                    fun field(name: String) =
                        fields.firstOrNull { it.startsWith("$name:", ignoreCase = true) }?.substringAfter(':')?.trim().orEmpty()
                    val subject = Mime.decodeWords(field("Subject"))
                    if (!subject.contains(token, ignoreCase = true)) continue
                    val id = field("Message-ID").ifBlank { "$folder/$uid" }
                    if (!done.add(id)) {
                        // 다른 폴더에서 이미 처리한 같은 메일 → 여기서도 읽음 표시만
                        io.imapOrNull("a${tag++}", "UID STORE $uid +FLAGS.SILENT (\\Seen)")
                        continue
                    }
                    if (size > maxBytes) {
                        tooBig(size)
                        io.imap("a${tag++}", "UID STORE $uid +FLAGS.SILENT (\\Seen)")
                        continue
                    }
                    dir.mkdirs()
                    val file = File(dir, "mail_${fi}_$uid.eml")
                    // BODY.PEEK: 받는 것만으로는 읽음 표시가 안 되게 (다 처리한 뒤에 표시)
                    io.imap("a${tag++}", "UID FETCH $uid (BODY.PEEK[])", literal = { file.outputStream().buffered(64 * 1024) })
                    val ok = try { handle(file) } finally { file.delete() }
                    if (ok) {
                        io.imap("a${tag++}", "UID STORE $uid +FLAGS.SILENT (\\Seen)")
                        n++
                    }
                }
            }
            runCatching { io.send("a${tag} LOGOUT") }
            n
        }
    }

    /**
     * 열 수 있는 모든 폴더 이름 (LIST "" "*"): 받은편지함 (INBOX) 먼저, 나머지는 서버가 준 차례.
     * \Noselect (묶음일 뿐인 폴더) · \NonExistent 는 뺌. 한글 폴더 이름은 서버가 준 그대로 (modified UTF-7) 다시 씀.
     */
    private fun folders(io: Line, tag: String, skipSent: Boolean = false): List<String> {
        val literals = mutableListOf<java.io.ByteArrayOutputStream>()
        val lines = io.imapOrNull(tag, "LIST \"\" \"*\"", literal = { java.io.ByteArrayOutputStream().also { literals += it } })
            ?: return listOf("INBOX")
        var li = 0
        val names = mutableListOf<String>()
        for (line in lines) {
            val lit = Regex("""\{(\d+)\}$""").find(line)
            val nameFromLiteral = if (lit != null) literals.getOrNull(li++)?.toString(Charsets.UTF_8) else null
            if (!line.startsWith("* LIST ", ignoreCase = true)) continue
            val flags = line.substringAfter('(', "").substringBefore(')', "")
            if (flags.contains("\\Noselect", ignoreCase = true) || flags.contains("\\NonExistent", ignoreCase = true)) continue
            if (skipSent && (flags.contains("\\Sent", ignoreCase = true) || flags.contains("\\Drafts", ignoreCase = true))) continue
            // (flags) 구분자 이름  ← 구분자는 "/" 같은 따옴표 글자 또는 NIL
            val rest = line.substringAfter(')').trim()
            val afterDelim = when {
                rest.startsWith("\"") -> rest.drop(1).let { r -> if (r.startsWith("\\")) r.drop(2) else r.drop(1) }.drop(1)
                else -> rest.substringAfter(' ', "")
            }.trim()
            val name = nameFromLiteral ?: unquote(afterDelim)
            // 표시 (\Sent) 를 안 주는 서버 (네이버: "Sent Messages") 는 이름으로
            if (skipSent && SENT_NAMES.any { decodeFolder(name).contains(it, ignoreCase = true) }) continue
            if (name.isNotEmpty()) names += name
        }
        val inbox = names.filter { it.equals("INBOX", ignoreCase = true) }
        return (inbox.ifEmpty { listOf("INBOX") }) + names.filterNot { it.equals("INBOX", ignoreCase = true) }.distinct()
    }

    private val SENT_NAMES = listOf("Sent", "Drafts", "보낸", "임시")

    /** IMAP 따옴표 글자 풀기 ("a \"b\"" → a "b"), 따옴표가 없으면 그대로. */
    private fun unquote(s: String): String {
        if (!s.startsWith("\"")) return s
        val out = StringBuilder()
        var i = 1
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) { out.append(s[i + 1]); i += 2; continue }
            if (c == '"') break
            out.append(c); i++
        }
        return out.toString()
    }

    /** IMAP 따옴표 글자. */
    /**
     * IMAP 로그인: 인사말에 [CAPABILITY …] 가 있고 AUTH=PLAIN 이 없으면 (네이트) LOGIN "아이디" "비밀번호",
     * 아니면 AUTHENTICATE PLAIN. 실패하면 [MailException].
     */
    private fun imapLogin(io: Line, label: String, user: String, password: String) {
        val hello = io.read()
        if (!hello.startsWith("* OK")) throw MailException("받기 서버 응답이 이상합니다: $hello")
        val fail: (String) -> String = { "로그인 실패 (주소 · 비밀번호 · $label 메일의 IMAP 사용 설정 확인): $it" }
        val caps = Regex("""\[CAPABILITY ([^\]]*)]""", RegexOption.IGNORE_CASE).find(hello)?.groupValues?.get(1)?.uppercase(Locale.ROOT)
        if (caps != null && "AUTH=PLAIN" !in caps) {
            io.imap("a1", "LOGIN ${quote(user)} ${quote(password)}", hide = true, explain = fail)
        } else {
            val plain = b64("\u0000$user\u0000$password".toByteArray(Charsets.UTF_8))
            io.imap("a1", "AUTHENTICATE PLAIN $plain", hide = true, explain = fail)
        }
    }

    private fun quote(s: String) = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    // ─────────────────────────────── 연결 ───────────────────────────────

    private fun open(host: String, port: Int): SSLSocket = try {
        (SSLSocketFactory.getDefault().createSocket() as SSLSocket).apply {
            connect(InetSocketAddress(host, port), TIMEOUT_MS)
            soTimeout = TIMEOUT_MS
            startHandshake()
        }
    } catch (e: UnknownHostException) {
        throw MailException("서버를 찾을 수 없습니다 ($host) - 인터넷 연결 확인")
    } catch (e: SocketTimeoutException) {
        throw MailException("서버가 답하지 않습니다 ($host:$port)")
    } catch (e: java.io.IOException) {
        throw MailException("서버에 연결할 수 없습니다 ($host:$port): ${e.message}")
    }

    /** 한 줄씩 읽고 쓰기 (응답은 ASCII, 보내는 것은 UTF-8). */
    private class Line(s: SSLSocket) {
        // 바이트로 읽음: IMAP 은 메일 원문을 {바이트 수} 뒤에 그대로 보내므로 (글자로 읽으면 수가 어긋남)
        private val input = java.io.BufferedInputStream(s.inputStream, 64 * 1024)
        val out: OutputStream = java.io.BufferedOutputStream(s.outputStream, 64 * 1024)

        fun read(): String = try {
            readLineBytes(input)?.toString(Charsets.UTF_8) ?: throw MailException("서버가 연결을 끊었습니다")
        } catch (e: SocketTimeoutException) {
            throw MailException("서버가 답하지 않습니다")
        }

        /** {n} 다음의 n 바이트를 [sink] 로 (null 이면 버림). */
        fun literal(n: Long, sink: OutputStream?) {
            val buf = ByteArray(64 * 1024)
            var left = n
            try {
                while (left > 0) {
                    val r = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                    if (r < 0) throw MailException("서버가 연결을 끊었습니다")
                    sink?.write(buf, 0, r)
                    left -= r
                }
            } catch (e: SocketTimeoutException) {
                throw MailException("서버가 답하지 않습니다")
            }
        }

        fun send(line: String) = raw("$line\r\n")

        fun raw(text: String) {
            out.write(text.toByteArray(Charsets.UTF_8))
            out.flush()
        }

        /**
         * SMTP 명령 (null 이면 보내지 않고 응답만) → 여러 줄 응답 (250-… 250 …) 을 다 읽고 코드가 [expect] (또는 [alsoOk]) 인지.
         * [explain] 이 글을 주면 그 글로 실패.
         */
        fun smtp(
            expect: Int,
            cmd: String?,
            hide: Boolean = false,
            alsoOk: Int = -1,
            explain: ((Int, String) -> String?)? = null,
        ): String {
            if (cmd != null) send(cmd)
            var line: String
            val all = StringBuilder()
            do {
                line = read()
                all.append(line.drop(4)).append(' ')
            } while (line.length > 3 && line[3] == '-')
            val code = line.take(3).toIntOrNull() ?: -1
            if (code != expect && code != alsoOk) {
                val text = all.toString().trim()
                throw MailException(explain?.invoke(code, text) ?: "보내기 실패 (${if (hide) cmd?.substringBefore(' ') else cmd ?: "연결"} → $code $text)")
            }
            return all.toString()
        }

        /**
         * IMAP 명령 → [tag] 로 시작하는 끝 줄까지 읽음. OK 가 아니면 실패 ([explain] 이 있으면 그 글로).
         * 줄 끝이 {n} 이면 다음 n 바이트는 [literal] 이 받을 곳으로 (없으면 버림).
         */
        /** [imap] 과 같지만 서버가 NO · BAD 로 답하면 실패 대신 null (폴더 하나를 못 열어도 다음 폴더로). 연결이 끊기면 실패. */
        fun imapOrNull(tag: String, cmd: String, literal: ((Long) -> OutputStream?)? = null): List<String>? = try {
            imap(tag, cmd, literal = literal, explain = { throw Refused() })
        } catch (e: Refused) {
            null
        }

        private class Refused : RuntimeException()

        fun imap(
            tag: String,
            cmd: String,
            hide: Boolean = false,
            literal: ((Long) -> OutputStream?)? = null,
            explain: ((String) -> String)? = null,
        ): List<String> {
            send("$tag $cmd")
            val lines = mutableListOf<String>()
            while (true) {
                val line = read()
                Regex("""\{(\d+)\}$""").find(line)?.let { m ->
                    val n = m.groupValues[1].toLong()
                    val sink = literal?.invoke(n)
                    try { literal(n, sink) } finally { sink?.close() }
                }
                if (line.startsWith("$tag ")) {
                    val rest = line.removePrefix("$tag ")
                    if (!rest.startsWith("OK")) {
                        throw MailException(explain?.invoke(rest) ?: "받기 실패 (${if (hide) cmd.substringBefore(' ') else cmd} → $rest)")
                    }
                    return lines
                }
                lines += line
            }
        }
    }

    private fun b64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
}

/** 바이트로 한 줄 (끝의 CR LF 빼고). 끝이면 null. */
internal fun readLineBytes(input: InputStream): ByteArray? {
    val buf = java.io.ByteArrayOutputStream(128)
    while (true) {
        val b = input.read()
        if (b < 0) return if (buf.size() == 0) null else buf.toByteArray()
        if (b == '\n'.code) break
        buf.write(b)
    }
    val bytes = buf.toByteArray()
    return if (bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) bytes.copyOf(bytes.size - 1) else bytes
}

/**
 * 받은 메일 원문 (.eml) 풀기: 머리 (From · Subject · X-… 등) + 첨부 파일들을 [outDir] 의 "번호/파일 이름" 으로.
 * multipart/mixed 의 base64 첨부만 (이 앱이 보낸 [Mail.writeMessage] 형식, 일반 메일 앱의 첨부도 대개 같음). 조금씩 읽어 바로 풂.
 */
object Mime {
    class Part(val name: String, val mime: String, val file: File)
    class Parsed(val headers: Map<String, String>, val parts: List<Part>) {
        fun header(name: String) = headers[name.lowercase()].orEmpty()
        /** From 의 주소만 (소문자). */
        val fromAddress: String
            get() = header("from").let { f -> Regex("""<([^>]+)>""").find(f)?.groupValues?.get(1) ?: f }.trim().lowercase()
        /** From 의 이름 (없으면 주소). */
        val fromName: String
            get() = header("from").substringBefore('<').trim().trim('"').ifBlank { fromAddress }
    }

    fun parse(eml: File, outDir: File): Parsed = eml.inputStream().buffered(64 * 1024).use { input ->
        val top = headers(input)
        val type = top["content-type"].orEmpty()
        val parts = mutableListOf<Part>()
        val boundary = param(type, "boundary")
        if (type.lowercase().startsWith("multipart/") && boundary != null) {
            val open = "--$boundary"
            val close = "--$boundary--"
            // 첫 경계까지 건너뜀
            var line = readLineBytes(input)?.toString(Charsets.ISO_8859_1)
            while (line != null && line.trimEnd() != open) line = readLineBytes(input)?.toString(Charsets.ISO_8859_1)
            var index = 0
            while (line != null && line.trimEnd() != close) {
                val h = headers(input)
                val ctype = h["content-type"].orEmpty()
                val disp = h["content-disposition"].orEmpty()
                val enc = h["content-transfer-encoding"].orEmpty().trim().lowercase()
                val name = (param(disp, "filename") ?: param(ctype, "name"))?.let(::safeName)
                val sink = if (name != null && enc == "base64") {
                    File(outDir, "${index++}/$name").apply { parentFile?.mkdirs() }
                } else null
                val out = sink?.outputStream()?.buffered(64 * 1024)
                val pending = StringBuilder()
                val dec = Base64.getDecoder()
                try {
                    while (true) {
                        line = readLineBytes(input)?.toString(Charsets.ISO_8859_1) ?: break
                        val t = line.trimEnd()
                        if (t == open || t == close) break
                        if (out != null) {
                            t.forEach { c -> if (!c.isWhitespace()) pending.append(c) }
                            val whole = pending.length / 4 * 4
                            if (whole > 0) {
                                out.write(dec.decode(pending.substring(0, whole)))
                                pending.delete(0, whole)
                            }
                        }
                    }
                } finally {
                    out?.close()
                }
                if (sink != null && name != null) parts += Part(name, ctype.substringBefore(';').trim().lowercase(), sink)
            }
        }
        Parsed(top, parts)
    }

    /** 머리 줄들 (빈 줄까지, 이어지는 줄은 붙임). 이름은 소문자, 값은 =?UTF-8?B?…?= 를 푼 글자. */
    private fun headers(input: InputStream): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        var last: String? = null
        while (true) {
            val raw = readLineBytes(input) ?: break
            val line = raw.toString(Charsets.UTF_8)
            if (line.isEmpty()) break
            if ((line[0] == ' ' || line[0] == '\t') && last != null) {
                map[last] = map[last] + " " + line.trim()
                continue
            }
            val k = line.substringBefore(':', "").trim().lowercase()
            if (k.isEmpty()) continue
            if (k !in map) map[k] = line.substringAfter(':').trim()
            last = k
        }
        return map.mapValues { decodeWords(it.value) }
    }

    /** 머리 값의 매개변수 (name="…" / filename*=UTF-8''%EC…). */
    private fun param(value: String, key: String): String? {
        Regex("""(?i)(?:^|;)\s*$key\*=([^;]+)""").find(value)?.let { m ->
            val v = m.groupValues[1].trim().trim('"')
            val charset = v.substringBefore("'", "UTF-8").ifBlank { "UTF-8" }
            val text = v.substringAfterLast("'")
            return runCatching { java.net.URLDecoder.decode(text.replace("+", "%2B"), charset) }.getOrDefault(text)
        }
        Regex("""(?i)(?:^|;)\s*$key=("([^"]*)"|[^;\s]+)""").find(value)?.let { m ->
            return decodeWords(m.groupValues[2].ifEmpty { m.groupValues[1] })
        }
        return null
    }

    /** =?UTF-8?B?…?= / =?UTF-8?Q?…?= 를 글자로 (붙어 있는 것들 사이 빈칸은 뺌). */
    fun decodeWords(s: String): String {
        val word = Regex("""=\?([^?]+)\?([BbQq])\?([^?]*)\?=""")
        if (!word.containsMatchIn(s)) return s
        val joined = s.replace(Regex("""\?=\s+=\?"""), "?==?")
        return word.replace(joined) { m ->
            val cs = runCatching { charset(m.groupValues[1]) }.getOrDefault(Charsets.UTF_8)
            val text = m.groupValues[3]
            runCatching {
                if (m.groupValues[2].equals("B", true)) String(Base64.getDecoder().decode(text), cs)
                else {
                    val bytes = java.io.ByteArrayOutputStream()
                    var i = 0
                    while (i < text.length) {
                        val c = text[i]
                        when {
                            c == '_' -> bytes.write(' '.code)
                            c == '=' && i + 2 < text.length -> {
                                bytes.write(text.substring(i + 1, i + 3).toInt(16)); i += 2
                            }
                            else -> bytes.write(c.code)
                        }
                        i++
                    }
                    String(bytes.toByteArray(), cs)
                }
            }.getOrDefault(m.value)
        }
    }

    /** 폰에 저장할 수 있는 파일 이름. */
    private fun safeName(name: String) =
        name.replace(Regex("[\\\\/:*?\"<>|\n\r\t]"), "_").trim().take(120).ifBlank { "file" }
}
