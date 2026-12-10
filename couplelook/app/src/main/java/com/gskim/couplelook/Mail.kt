package com.gskim.couplelook

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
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
 * 4곳 모두 보내기 = SMTP 465 (처음부터 TLS) + AUTH PLAIN, 받기 = IMAP 993 (TLS) + AUTHENTICATE PLAIN.
 * 로그인은 계정 비밀번호가 아니라 각 메일 서비스에서 만든 "앱 비밀번호" 로 (구글 · 야후는 꼭, 네이버 · 카카오는 2단계 인증이면 꼭).
 * 네이버 · 카카오는 메일 환경설정에서 IMAP/SMTP 사용을 켜야 함.
 */
enum class MailServer(val label: String, val domain: String, val smtp: String, val imap: String) {
    Naver("naver", "naver.com", "smtp.naver.com", "imap.naver.com"),
    Kakao("kakao", "kakao.com", "smtp.kakao.com", "imap.kakao.com"),
    Google("google", "gmail.com", "smtp.gmail.com", "imap.gmail.com"),
    Yahoo("yahoo", "yahoo.com", "smtp.mail.yahoo.com", "imap.mail.yahoo.com"),
    ;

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

    /** [user] 계정으로 [to] 에게 글 메일 한 통. */
    suspend fun send(
        server: MailServer,
        user: String,
        password: String,
        to: List<String>,
        subject: String,
        body: String,
        fromName: String = "",
    ) = withContext(Dispatchers.IO) {
        require(to.isNotEmpty())
        open(server.smtpFor(user), SMTP_PORT).use { s ->
            val io = Line(s)
            io.smtp(220, null)
            io.smtp(250, "EHLO couplelook")
            val plain = b64("\u0000$user\u0000$password".toByteArray(Charsets.UTF_8))
            io.smtp(235, "AUTH PLAIN $plain", hide = true) { code, text ->
                if (code == 535 || code == 534 || code == 530) "로그인 실패 (주소 · 앱 비밀번호 · ${server.label} 메일의 SMTP 사용 설정 확인): $text"
                else null
            }
            io.smtp(250, "MAIL FROM:<$user>")
            to.forEach { io.smtp(250, "RCPT TO:<$it>", alsoOk = 251) }
            io.smtp(354, "DATA")
            io.raw(message(user, fromName, to, subject, body))
            io.smtp(250, ".")
            runCatching { io.send("QUIT") }
        }
    }

    /** 보낼 메일 원문 (머리 + 본문을 UTF-8 base64 로, 줄 끝 CRLF). */
    private fun message(from: String, fromName: String, to: List<String>, subject: String, body: String) = buildString {
        val date = ZonedDateTime.now().format(DateTimeFormatter.RFC_1123_DATE_TIME)
        append("From: ").append(if (fromName.isBlank()) from else "${word(fromName)} <$from>").append("\r\n")
        append("To: ").append(to.joinToString(", ")).append("\r\n")
        append("Subject: ").append(word(subject)).append("\r\n")
        append("Date: ").append(date).append("\r\n")
        append("Message-ID: <").append(UUID.randomUUID()).append("@couplelook>\r\n")
        append("MIME-Version: 1.0\r\n")
        append("Content-Type: text/plain; charset=UTF-8\r\n")
        append("Content-Transfer-Encoding: base64\r\n\r\n")
        b64(body.replace("\n", "\r\n").toByteArray(Charsets.UTF_8)).chunked(76).forEach { append(it).append("\r\n") }
    }

    /** 머리 글자 (한글 등): =?UTF-8?B?…?= */
    private fun word(s: String) =
        if (s.all { it.code in 32..126 }) s else "=?UTF-8?B?${b64(s.toByteArray(Charsets.UTF_8))}?="

    // ─────────────────────────────── 받기 (IMAP) ───────────────────────────────

    /**
     * 받은편지함에서 제목에 [token] (영문 · 숫자) 이 들어간 메일이 몇 통인지 (읽기 전용으로 열어 봄, 읽음 표시 안 바뀜).
     * 로그인 · 연결이 안 되면 [MailException].
     */
    suspend fun countInbox(server: MailServer, user: String, password: String, token: String): Int = withContext(Dispatchers.IO) {
        open(server.imapFor(user), IMAP_PORT).use { s ->
            val io = Line(s)
            val hello = io.read()
            if (!hello.startsWith("* OK")) throw MailException("받기 서버 응답이 이상합니다: $hello")
            val plain = b64("\u0000$user\u0000$password".toByteArray(Charsets.UTF_8))
            io.imap("a1", "AUTHENTICATE PLAIN $plain", hide = true) {
                "로그인 실패 (주소 · 앱 비밀번호 · ${server.label} 메일의 IMAP 사용 설정 확인): $it"
            }
            io.imap("a2", "EXAMINE INBOX")
            val found = io.imap("a3", "SEARCH SUBJECT \"$token\"")
                .filter { it.startsWith("* SEARCH") }
                .sumOf { it.removePrefix("* SEARCH").trim().split(' ').count { n -> n.isNotBlank() } }
            runCatching { io.send("a4 LOGOUT") }
            found
        }
    }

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
        private val input = BufferedReader(InputStreamReader(s.inputStream, Charsets.UTF_8))
        private val out: OutputStream = s.outputStream

        fun read(): String = try {
            input.readLine() ?: throw MailException("서버가 연결을 끊었습니다")
        } catch (e: SocketTimeoutException) {
            throw MailException("서버가 답하지 않습니다")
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

        /** IMAP 명령 → [tag] 로 시작하는 끝 줄까지 읽음. OK 가 아니면 실패 ([explain] 이 있으면 그 글로). */
        fun imap(tag: String, cmd: String, hide: Boolean = false, explain: ((String) -> String)? = null): List<String> {
            send("$tag $cmd")
            val lines = mutableListOf<String>()
            while (true) {
                val line = read()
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
