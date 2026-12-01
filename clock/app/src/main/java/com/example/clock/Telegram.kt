package com.example.clock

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
 * 텔레그램 연동 ([모드] → 사용자 등록): 봇 토큰을 넣고 [앱 개발 디버깅 정보 전송] 을 켜면,
 * 메인 화면이 나올 때마다 그 봇으로 디버깅 정보(앱 버전·기기·배터리·메모리·주요 설정)를 보냄.
 *
 * 받는 대화방(chat id): 봇에게 먼저 아무 말이나 보낸 뒤, 앱이 getUpdates 로 마지막 대화방을 찾아 저장.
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
            p.getString(KEY_TOKEN, "").orEmpty(),
            p.getString(KEY_CHAT, "").orEmpty(),
            p.getBoolean(KEY_DEBUG, false),
        )
    }

    /** 토큰이 바뀌면 찾아 둔 대화방은 지움 (다른 봇). */
    fun save(context: Context, token: String, debug: Boolean) {
        val old = load(context)
        prefs(context).edit {
            putString(KEY_TOKEN, token)
            putBoolean(KEY_DEBUG, debug)
            if (token != old.token) remove(KEY_CHAT)
        }
    }

    /** 메인 화면이 나옴 (MainActivity onStart): 켜져 있으면 백그라운드에서 디버깅 정보 전송. */
    fun onMainScreen(context: Context, reason: String) {
        val s = load(context)
        if (!s.debug || s.token.isBlank()) return
        val now = SystemClock.elapsedRealtime()
        if (lastSentAt != 0L && now - lastSentAt < MIN_GAP_MS) return
        lastSentAt = now
        val app = context.applicationContext
        val text = debugInfo(app, reason)
        Thread {
            runCatching { send(app, text) }.onFailure { Log.w(TAG, "전송 실패: ${it.message}") }
        }.start()
    }

    /** 시험 전송 (설정 창의 [시험 전송]). 결과 문구를 돌려줌. 백그라운드 스레드에서 부를 것. */
    fun sendTest(context: Context, token: String): String = try {
        send(context, "✅ 영원한 시계: 텔레그램 연동 시험\n" + debugInfo(context, "시험 전송"), token)
        "보냈습니다. 텔레그램을 확인하세요."
    } catch (e: Exception) {
        e.message ?: e.toString()
    }

    /** 보내기. 대화방을 모르면 getUpdates 로 찾아 저장. 실패하면 읽을 수 있는 문구의 예외. */
    private fun send(context: Context, text: String, token: String = load(context).token) {
        require(token.isNotBlank()) { "봇 토큰이 없습니다" }
        var chat = load(context).chatId.takeIf { token == load(context).token }.orEmpty()
        if (chat.isBlank()) {
            chat = findChat(token) ?: throw IllegalStateException("받을 대화방을 못 찾았습니다. 텔레그램에서 봇에게 먼저 아무 말이나 보낸 뒤 다시 하세요")
            if (token == load(context).token) prefs(context).edit { putString(KEY_CHAT, chat) }
        }
        val body = "chat_id=" + enc(chat) + "&text=" + enc(text.take(4000))
        call(token, "sendMessage", body)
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

    private fun call(token: String, method: String, form: String?): JSONObject {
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
            if (code == 401 || code == 404) throw IllegalStateException("봇 토큰이 틀렸습니다 (HTTP $code)")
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
    private fun debugInfo(context: Context, reason: String): String = buildString {
        val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
        appendLine("🕰 영원한 시계 · 메인 화면 ($reason)")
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
        val chime = com.example.clock.chime.ChimeStore.load(context)
        appendLine("시보: ${if (chime.enabled) "켜짐 매시 ${chime.minute}분" else "꺼짐"}")
        val cp = context.getSharedPreferences("clock_prefs", Context.MODE_PRIVATE).all
        val keys = listOf("display_mode", "power_mode", "dial_theme", "digital_scroll", "camera_bg", "black_transparency")
        val picked = keys.mapNotNull { k -> cp[k]?.let { "$k=$it" } }
        if (picked.isNotEmpty()) appendLine("설정: " + picked.joinToString(", "))
    }
}
