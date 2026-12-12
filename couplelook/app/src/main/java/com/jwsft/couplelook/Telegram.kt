package com.jwsft.couplelook

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.edit
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 텔레그램 연동 ([커플] → 커플 등록): 봇 토큰을 넣고 [앱 개발 디버깅 정보 전송] 을 켜면,
 * 메인 화면이 나올 때마다 그 봇으로 디버깅 정보(앱 버전·기기·배터리·메모리·주요 설정)를 보냄.
 *
 * 받는 대화방(chat id): 커플 등록 창에 직접 넣음. 비워 두면 봇에게 먼저 아무 말이나 보낸 뒤
 * 앱이 getUpdates 로 마지막 대화방을 찾아 저장 (텔레그램은 받은 메시지를 24시간만 보관).
 * 토큰은 비밀 (설정 백업에는 고를 때만 들어감).
 */
object Telegram {
    private const val TAG = "Telegram"
    private const val PREFS = "user_prefs"
    const val KEY_TOKEN = "tg_token"
    private const val KEY_CHAT = "tg_chat"
    private const val KEY_DEBUG = "tg_debug"
    /** 회전 등으로 메인 화면이 연달아 다시 나올 때 여러 번 보내지 않게 (최소 간격). */
    private const val MIN_GAP_MS = 10_000L
    @Volatile private var lastSentAt = 0L

    data class Settings(val token: String = "", val chatId: String = "", val debug: Boolean = false)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context): Settings {
        val p = prefs(context)
        return Settings(
            Secrets.dec(p.getString(KEY_TOKEN, "")),
            p.getString(KEY_CHAT, "").orEmpty(),
            p.getBoolean(KEY_DEBUG, false),
        )
    }

    /** 봇 토큰 + 대화방 번호(chat_id) 저장. 대화방을 비워 두면 보낼 때 getUpdates 로 찾아 채움. */
    fun save(context: Context, token: String, chatId: String, debug: Boolean) {
        prefs(context).edit {
            putString(KEY_TOKEN, Secrets.enc(token.trim()))
            putString(KEY_CHAT, chatId.trim())
            putBoolean(KEY_DEBUG, debug)
        }
    }

    /**
     * 메인 화면이 나옴 (MainActivity onStart): 디버깅 정보 전송이 켜진 곳으로 백그라운드에서 같은 내용을 보냄
     * (텔레그램 · 카카오톡 나에게 보내기, 각자 커플 등록 창의 [앱 개발 디버깅 정보 전송]).
     */
    fun onMainScreen(context: Context, reason: String) {
        val s = load(context)
        val app = context.applicationContext
        val toTelegram = s.debug && s.token.isNotBlank()
        val toKakao = com.jwsft.couplelook.auto.Kakao.debugOn(app)
        if (!toTelegram && !toKakao) return
        val now = SystemClock.elapsedRealtime()
        if (lastSentAt != 0L && now - lastSentAt < MIN_GAP_MS) return
        lastSentAt = now
        val text = debugInfo(app, reason)
        Thread {
            if (toTelegram) runCatching { send(app, text) }.onFailure { Log.w(TAG, "전송 실패: ${it.message}") }
            if (toKakao) runCatching { com.jwsft.couplelook.auto.Kakao.sendMemo(app, text) }
                .onFailure { Log.w(TAG, "카카오 전송 실패: ${it.message}") }
        }.start()
    }

    /** 시험 전송 (설정 창의 [시험 전송], 저장된 토큰·대화방으로). 결과 문구를 돌려줌. 백그라운드 스레드에서 부를 것. */
    fun sendTest(context: Context): String = try {
        send(context, "✅ CoupleLook: 텔레그램 연동 시험\n" + debugInfo(context, "시험 전송"))
        "보냈습니다. 텔레그램을 확인하세요."
    } catch (e: Exception) {
        e.message ?: e.toString()
    }

    /** 글 보내기 (CCTV 알림 등). 실패하면 읽을 수 있는 문구의 예외. 백그라운드 스레드에서 부를 것. */
    fun sendText(context: Context, text: String) = send(context, text)

    /** 보내기. 대화방 번호가 비어 있으면 getUpdates 로 찾아 저장. 실패하면 읽을 수 있는 문구의 예외. */
    private fun send(context: Context, text: String) {
        val (token, chat) = target(context)
        val body = "chat_id=" + enc(chat) + "&text=" + enc(text.take(4000))
        call(token, "sendMessage", body)
    }

    /** (봇 토큰, 대화방 번호). 대화방 번호가 비어 있으면 getUpdates 로 찾아 저장. */
    private fun target(context: Context): Pair<String, String> {
        val s = load(context)
        val token = s.token
        require(token.isNotBlank()) { "봇 토큰이 없습니다" }
        var chat = s.chatId
        if (chat.isBlank()) {
            chat = findChat(token) ?: throw IllegalStateException(
                "대화방 번호(Chat ID)가 없고 찾지도 못했습니다. 번호를 넣거나, 텔레그램에서 봇에게 먼저 아무 말이나 보낸 뒤 다시 하세요",
            )
            prefs(context).edit { putString(KEY_CHAT, chat) }
        }
        return token to chat
    }

    /**
     * 파일 보내기 (CCTV 침입 탐지의 사진·동영상): [method] = sendPhoto / sendVideo, [field] = photo / video.
     * multipart 로 올림 (봇 API 한도: 사진 10MB, 동영상 50MB). 실패하면 읽을 수 있는 문구의 예외. 백그라운드에서.
     */
    fun sendFile(context: Context, method: String, field: String, file: java.io.File, mime: String, caption: String) {
        val (token, chat) = target(context)
        val boundary = "----clock" + System.currentTimeMillis()
        val c = URL("https://api.telegram.org/bot$token/$method").openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 20_000
            c.readTimeout = 120_000
            c.requestMethod = "POST"
            c.doOutput = true
            c.setChunkedStreamingMode(64 * 1024)
            c.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            val crlf = "\r\n"
            c.outputStream.use { out ->
                fun text(name: String, value: String) {
                    out.write("--$boundary${crlf}Content-Disposition: form-data; name=\"$name\"$crlf$crlf".toByteArray())
                    out.write(value.toByteArray(Charsets.UTF_8))
                    out.write(crlf.toByteArray())
                }
                text("chat_id", chat)
                if (caption.isNotBlank()) text("caption", caption.take(1000))
                out.write(
                    ("--$boundary${crlf}Content-Disposition: form-data; name=\"$field\"; filename=\"${file.name}\"$crlf" +
                        "Content-Type: $mime$crlf$crlf").toByteArray(),
                )
                file.inputStream().use { it.copyTo(out) }
                out.write("$crlf--$boundary--$crlf".toByteArray())
            }
            val code = c.responseCode
            val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
            val json = runCatching { JSONObject(body) }.getOrNull()
            if (code == 401 || code == 404) throw BadTokenException("봇 토큰이 틀렸습니다 (HTTP $code)")
            if (json == null || !json.optBoolean("ok")) {
                throw IllegalStateException("텔레그램 오류 (HTTP $code): " + (json?.optString("description") ?: body.take(200)))
            }
        } catch (e: java.io.IOException) {
            throw IllegalStateException("인터넷 연결을 확인하세요 (${e.javaClass.simpleName})")
        } finally {
            c.disconnect()
        }
    }

    // ─────────────── 설정 도우미 (커플 등록 창): 토큰 확인 · 연결 링크 · 대화방 자동 등록 ───────────────

    private const val KEY_INVITE = "tg_invite"
    private const val KEY_LAST_UPDATE = "tg_last_update"
    private const val KEY_LAST_UPDATE_BOT = "tg_last_update_bot"

    /** BotFather 메시지 등 아무 글자에서 봇 토큰만 골라냄 (없으면 null). */
    fun extractToken(text: CharSequence?): String? =
        text?.let { Regex("\\d{6,}:[A-Za-z0-9_-]{30,}").find(it)?.value }

    /** 토큰 확인 (getMe): 봇 아이디(@ 뒤)를 돌려줌. 틀리면 읽을 수 있는 문구의 예외. 백그라운드에서. */
    fun getMe(token: String): String =
        call(token, "getMe", null).optJSONObject("result")?.optString("username").orEmpty()
            .ifBlank { throw IllegalStateException("봇 정보를 읽지 못했습니다") }

    /** 연결 링크의 초대 코드 (이 코드로 [시작] 한 대화방만 등록). 없으면 새로 만듦. */
    fun inviteCode(context: Context): String =
        prefs(context).getString(KEY_INVITE, null) ?: newInviteCode(context)

    /** 새 초대 코드 (예전 링크로는 더 이상 등록되지 않음). */
    fun newInviteCode(context: Context): String {
        val abc = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
        val rnd = java.security.SecureRandom()
        val code = "c" + (1..11).map { abc[rnd.nextInt(abc.length)] }.joinToString("")
        prefs(context).edit { putString(KEY_INVITE, code) }
        return code
    }

    /** 연결 링크: 누르면 텔레그램에서 봇이 열리고 [시작] 을 누르면 봇에게 "/start 코드" 가 감. */
    fun link(bot: String, code: String) = "https://t.me/$bot?start=$code"

    /**
     * 봇이 받은 새 메시지 중 "/start 코드" 를 찾음 → (대화방 번호, 이름) 또는 null. 백그라운드에서.
     * 처리한 메시지는 다음에 다시 보지 않음 (offset). 찾으면 그 대화방에 "연결되었습니다" 를 보내고, 토큰·대화방을 저장.
     */
    fun checkStart(context: Context, token: String, code: String): Pair<String, String>? {
        // 처리한 메시지 번호는 봇마다 따로 (토큰을 바꾸면 처음부터)
        val botId = token.substringBefore(':')
        val last = if (prefs(context).getString(KEY_LAST_UPDATE_BOT, null) == botId) prefs(context).getLong(KEY_LAST_UPDATE, 0L) else 0L
        val list = call(token, "getUpdates?offset=${last + 1}&timeout=0", null).optJSONArray("result") ?: return null
        var max = last
        var found: Pair<String, String>? = null
        val start = Regex("^/start(@\\S+)?(\\s+(\\S+))?\\s*$")
        for (i in 0 until list.length()) {
            val u = list.optJSONObject(i) ?: continue
            max = maxOf(max, u.optLong("update_id"))
            val msg = u.optJSONObject("message") ?: continue
            val chat = msg.optJSONObject("chat") ?: continue
            val m = start.find(msg.optString("text")) ?: continue
            if (m.groupValues[3] != code) continue // 링크 없이 [시작] 한 사람은 등록 안 함
            val name = listOf(chat.optString("first_name"), chat.optString("last_name"), chat.optString("title"))
                .filter { it.isNotBlank() }.joinToString(" ").ifBlank { chat.optString("username") }
            val kind = if (chat.optString("type") == "private") "개인" else "단체방"
            found = chat.get("id").toString() to "$name · $kind"
        }
        prefs(context).edit {
            putLong(KEY_LAST_UPDATE, max)
            putString(KEY_LAST_UPDATE_BOT, botId)
        }
        found?.let { (id, _) ->
            prefs(context).edit {
                putString(KEY_TOKEN, Secrets.enc(token))
                putString(KEY_CHAT, id)
            }
            runCatching {
                call(token, "sendMessage", "chat_id=" + enc(id) + "&text=" + enc("✅ 연결되었습니다!\n이제 이 대화방으로 CoupleLook의 디버깅 정보가 옵니다."))
            }
        }
        return found
    }

    /** 봇이 받은 마지막 메시지의 대화방. */
    private fun findChat(token: String): String? {
        val r = call(token, "getUpdates", null)
        val list = r.optJSONArray("result") ?: return null
        for (i in list.length() - 1 downTo 0) {
            val u = list.getJSONObject(i)
            val msg = u.optJSONObject("message") ?: u.optJSONObject("channel_post") ?: u.optJSONObject("my_chat_member") ?: continue
            val chat = msg.optJSONObject("chat") ?: continue
            if (chat.has("id")) return chat.get("id").toString()
        }
        return null
    }

    /** 토큰이 틀림 (401·404): 화면에서 "토큰을 다시 복사" 안내. 나머지는 서버·인터넷 문제. */
    class BadTokenException(message: String) : IllegalStateException(message)

    /** 텔레그램 서버 일시 오류(5xx)·연결 실패면 2초 뒤 한 번 더. */
    private fun call(token: String, method: String, form: String?): JSONObject = try {
        callOnce(token, method, form)
    } catch (e: BadTokenException) {
        throw e
    } catch (e: Exception) {
        if (e !is java.io.IOException && e !is ServerError) throw e
        Thread.sleep(2_000L)
        try {
            callOnce(token, method, form)
        } catch (e2: ServerError) {
            throw IllegalStateException("텔레그램 서버 일시 오류 (${e2.message}). 잠시 뒤 다시 해 보세요")
        } catch (e2: java.io.IOException) {
            throw IllegalStateException("인터넷 연결을 확인하세요 (${e2.javaClass.simpleName})")
        }
    }

    private class ServerError(message: String) : Exception(message)

    private fun callOnce(token: String, method: String, form: String?): JSONObject {
        val c = URL("https://api.telegram.org/bot$token/$method").openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 15_000
            if (form != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                c.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull()
            if (code == 401 || code == 404) throw BadTokenException("봇 토큰이 틀렸습니다 (HTTP $code)")
            if (code >= 500) throw ServerError("HTTP $code")
            if (json == null || !json.optBoolean("ok")) {
                throw IllegalStateException("텔레그램 오류 (HTTP $code): " + (json?.optString("description") ?: text.take(200)))
            }
            return json
        } finally {
            c.disconnect()
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** 디버깅 정보 글자. */
    internal fun debugInfo(context: Context, reason: String): String = buildString {
        val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
        appendLine("🕰 CoupleLook · 메인 화면 ($reason)")
        appendLine("시각: $now")
        appendLine("앱: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${BuildConfig.BUILD_TYPE} · ${context.packageName}")
        appendLine("기기: ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { b ->
            val level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val plugged = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            val temp = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            append("배터리: ${level * 100 / scale}%")
            if (plugged) append(" 충전 중")
            if (temp != Int.MIN_VALUE) append(" · ${temp / 10.0}°C")
            appendLine()
        }
        context.getSystemService(ActivityManager::class.java)?.let { am ->
            val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            val rt = Runtime.getRuntime()
            appendLine("메모리: 폰 여유 ${mi.availMem / 1_048_576}MB / ${mi.totalMem / 1_048_576}MB · 앱 ${(rt.totalMemory() - rt.freeMemory()) / 1_048_576}MB")
        }
        appendLine("켜진 지: ${SystemClock.elapsedRealtime() / 60_000}분")
        val chime = com.jwsft.couplelook.chime.ChimeStore.load(context)
        appendLine("시보: ${if (chime.enabled) "켜짐 매시 ${chime.minute}분" else "꺼짐"}")
        val cp = context.getSharedPreferences("clock_prefs", Context.MODE_PRIVATE).all
        val keys = listOf("display_mode", "power_mode", "dial_theme", "digital_scroll", "camera_bg", "black_transparency")
        val picked = keys.mapNotNull { k -> cp[k]?.let { "$k=$it" } }
        if (picked.isNotEmpty()) appendLine("설정: " + picked.joinToString(", "))
    }
}
