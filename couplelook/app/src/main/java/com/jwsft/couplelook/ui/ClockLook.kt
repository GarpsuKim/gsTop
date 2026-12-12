package com.jwsft.couplelook.ui

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.io.File

/**
 * 커플룩으로 함께 주고받는 **시계 화면 설정** ([BgShare.Kind.Look]).
 * 사진 · 슬라이드 · 동영상 · 음악을 커플에게 보낼 때 (ip주소 · 이메일 모두) 지금 시계 화면의 설정 (아날로그 · 디지털 · 테마 ·
 * 애니메이션 · 글자 · 슬라이드 효과 · Hide · 배터리 · 수면등 …) 을 파일 하나 ([FILE_NAME], JSON) 로 함께 보내고,
 * 받는 폰은 그 값으로 시계 화면 설정을 바꿈 (화면이 떠 있으면 바로).
 *
 * 넣지 않는 것 (받는 폰의 배경은 함께 받은 사진 · 동영상이 정함): 배경 사진 번호 · 동영상 주소 · 인터넷 배경 주소 · 카메라 배경,
 * 디지털 스크롤 (켤 때 늘 경고 창을 거치므로 앱을 열 때마다 꺼진 채로 시작).
 */
object ClockLook {
    private const val TAG = "ClockLook"
    private const val PREFS = "clock_prefs"
    const val FILE_NAME = "couplelook_clock_settings.json"
    private const val FORMAT = 1

    /** 보내지 · 받지 않는 시계 설정 (배경 출처, 스크롤, 앱 안의 기록). */
    private val SKIP = setOf(
        "background_version", "web_url", "camera_bg", "video_uris",
        "digital_scroll", "show_digital", "home_shortcut_requested", "web_last_url",
    )

    /** 받아서 바꾼 횟수: 화면 (MainActivity) 이 이것을 보고 설정을 다시 읽음. */
    var applied by mutableIntStateOf(0)
        private set

    private val main = Handler(Looper.getMainLooper())

    /** 받아 바꾼 횟수 (바로 늘어남): [CoupleMailReceive.checkNow] 가 결과 창에 "시계 화면 설정도 바꿈" 을 붙이는 데 씀. */
    val count = java.util.concurrent.atomic.AtomicInteger()

    /** 지금 시계 설정 → 보낼 파일 (앱 캐시). */
    fun exportFile(context: Context): File {
        val clock = JSONObject()
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).all.forEach { (k, v) ->
            if (k in SKIP) return@forEach
            val (t, value) = when (v) {
                is Boolean -> "b" to v
                is Int -> "i" to v
                is Long -> "l" to v
                is Float -> "f" to v.toDouble()
                is String -> "s" to v
                else -> return@forEach // 글자 묶음 (Set) 은 시계 설정에 없음
            }
            clock.put(k, JSONObject().put("t", t).put("v", value))
        }
        val json = JSONObject().put("format", FORMAT).put("clock", clock)
        val f = File(context.cacheDir, "look/$FILE_NAME").apply { parentFile?.mkdirs() }
        f.writeText(json.toString(1))
        return f
    }

    /** 보낼 것 ([BgShare.Kind.Look] 한 개). */
    fun item(context: Context): BgShare.Item = BgShare.Item(Uri.fromFile(exportFile(context)), FILE_NAME)

    /** 받은 파일 → 이 폰의 시계 설정에 씀 (배경 출처 등 [SKIP] 은 그대로). 바꾼 설정 수. 형식이 틀리면 예외. */
    fun applyFile(context: Context, file: File): Int {
        require(file.length() in 1..256 * 1024) { "시계 설정 파일 크기가 이상합니다" }
        val json = JSONObject(file.readText())
        val clock = json.getJSONObject("clock")
        var n = 0
        val e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        clock.keys().forEach { k ->
            if (k in SKIP) return@forEach
            val o = clock.optJSONObject(k) ?: return@forEach
            when (o.optString("t")) {
                "b" -> e.putBoolean(k, o.getBoolean("v"))
                "i" -> e.putInt(k, o.getInt("v"))
                "l" -> e.putLong(k, o.getLong("v"))
                "f" -> e.putFloat(k, o.getDouble("v").toFloat())
                "s" -> e.putString(k, o.getString("v"))
                else -> return@forEach
            }
            n++
        }
        e.commit()
        count.incrementAndGet()
        Log.i(TAG, "시계 설정 $n 개를 받아 바꿈")
        main.post { applied++ }
        return n
    }
}
