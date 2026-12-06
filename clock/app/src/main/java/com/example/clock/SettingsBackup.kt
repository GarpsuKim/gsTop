package com.example.clock

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.clock.schedule.CalAutoSync
import com.example.clock.schedule.CalSources
import org.json.JSONArray
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 설정 백업 · 복원 ([모드] → 설정 백업 · 복원). 모든 설정을 **일반 텍스트 파일 하나**(UTF-8)로.
 *
 * 파일 모양 (메모장으로 열어 보고 고칠 수 있음):
 * ```
 * # 영원한 시계 설정 백업 …            ← # 로 시작하는 줄은 설명 (복원 때 무시)
 * format = 1
 * secrets = no                          ← 네이버 비밀번호·구글/카카오 일정 주소를 넣었는지
 *
 * [clock_prefs]                         ← 설정 묶음 (앱 안의 저장소 이름)
 * dial_theme = i:3                      ← 이름 = 종류:값
 * web_url = s:https://naver.com
 * ```
 * 종류: s 글자 · i 정수 · l 긴 정수 · f 소수 · b 참/거짓(true/false) · set 글자 묶음(["가","나"]).
 * 글자 속의 줄바꿈은 \n, 역슬래시는 \\ 로 적음 (한 줄에 설정 하나).
 *
 * 넣지 않는 것: 받아 둔 일정(다시 동기화하면 됨)·마지막 동기화 기록, 배경 사진 파일(사진은 텍스트가 아님),
 * 앱 안의 기록(알림 보낸 기록 등). 비밀번호·일정 주소는 고를 때만 (파일을 열면 그대로 보이므로).
 *
 * 복원: 파일에 있는 설정 묶음마다, 그 묶음의 설정을 파일의 값으로 바꿈 (파일에 없는 묶음은 그대로).
 * 넣지 않은 것(받은 일정, 비밀번호·주소를 안 넣은 파일이면 지금 비밀번호·주소)은 지금 것을 그대로 둠.
 * 끝나면 알람·감시를 다시 맞추고 앱을 다시 시작 (화면이 새 설정을 읽도록).
 */
object SettingsBackup {
    private const val TAG = "SettingsBackup"
    private const val FORMAT = 1

    /** 백업할 설정 묶음 (SharedPreferences 이름 → 사람이 읽을 설명). 순서대로 파일에 적음. */
    private val SECTIONS = linkedMapOf(
        "clock_prefs" to "시계 화면 (모드·글자·배경·배터리·수면등 …)",
        "chime_prefs" to "시보",
        "user_prefs" to "사용자 등록 (성명·긴급 연락처·텔레그램·카카오톡)",
        "bt_guard" to "블루투스 기기·도난 방지 (기기 10개, 도난 기준 시간, 후속 처리)",
        "app_list" to "고정한 앱 목록",
        "widget_colors" to "홈 화면 위젯 색",
        "medicine" to "약 먹을 시간",
        "schedule" to "시간표 (근무·학교·학원)",
        "anniversary" to "기념일",
        "auto" to "자동 기능",
        "car" to "차량 연결 (내 차·연결되면·주차)",
        "wifi_log" to "Wi-Fi 기록 (켜기·공유기 소재지 이름)",
        "nfc_chip" to "NFC칩·USIM (등록한 칩·카드, 메모, 대면 실행할 앱)",
        "cctv" to "CCTV 침입 탐지 (대기 시간·알람 통보 방법·카메라)",
        "naver_cal" to "네이버 일정표 (알림 방식·자동 동기화 …)",
        "google_cal" to "구글 일정표",
        "kakao_cal" to "카카오 일정표",
        "outlook_cal" to "MS 아웃룩 일정표",
        "phone_cal" to "폰 캘린더 (읽을 캘린더·알림·자동 동기화)",
    )

    /** 백업하지 않는 값: 다시 받으면 되는 것·기록. 복원할 때도 지금 값을 그대로 둠. */
    private fun isCache(section: String, key: String): Boolean =
        (section.endsWith("_cal") && key in setOf("events", "syncedAt", "fmt", "autoMsg")) ||
        (section == "nfc_chip" && key == com.example.clock.auto.NfcChip.KEY_LOG) ||
            (section == "cctv" && key == "active") || // 감시 중 기록 (복원하면 안 됨)
            (section == "car" && (key.startsWith("park_") || key.startsWith("state_"))) || // 마지막 주차 기록, 연결 상태
            (section == "wifi_log" && (key == "log" || key.startsWith("state_"))) || // Wi-Fi 접속 기록
            (section == "bt_guard" && key != "settings") || // 블루투스 연결 상태·도난 판정 기록
            (section == "user_prefs" && key.startsWith("kakao_")) // 예전 카카오 키 입력 방식의 값 (지금은 SDK 로그인, 넣지 않음)

    /** 비밀 (고를 때만 넣음): 네이버 비밀번호, 구글·카카오·아웃룩 iCal 주소 (주소를 알면 누구나 일정을 봄), 텔레그램 봇 토큰. */
    private fun isSecret(section: String, key: String): Boolean =
        (section == "naver_cal" && key == "pw") || (section in setOf("google_cal", "kakao_cal", "outlook_cal") && key == "urls") ||
            (section == "user_prefs" && key == Telegram.KEY_TOKEN) ||
            (section == "cctv" && key == com.example.clock.auto.Cctv.KEY_PASSWORD)

    // ─────────────────────────────── 백업 ───────────────────────────────

    /** 지금 설정 → 백업 파일 글자. */
    fun export(context: Context, includeSecrets: Boolean): String = buildString {
        val now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
        appendLine("# 영원한 시계 설정 백업 (일반 텍스트, UTF-8)")
        appendLine("# 만든 때: $now · 앱 ${BuildConfig.VERSION_NAME} · 기기 ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("# 복원: 시계 앱 [모드] → 설정 백업 · 복원 → [백업 파일에서 복원]")
        appendLine("# 한 줄에 설정 하나: 이름 = 종류:값  (s 글자, i 정수, l 긴 정수, f 소수, b 참/거짓, set 글자 묶음)")
        appendLine("# 글자 속 줄바꿈은 \\n, 역슬래시는 \\\\ 로 적습니다. # 로 시작하는 줄은 설명입니다.")
        if (includeSecrets) appendLine("# ⚠ 네이버 비밀번호와 구글·카카오·아웃룩 일정 주소가 들어 있습니다. 남에게 보내지 마세요.")
        appendLine("format = $FORMAT")
        appendLine("secrets = ${if (includeSecrets) "yes" else "no"}")
        for ((name, title) in SECTIONS) {
            val all = context.getSharedPreferences(name, Context.MODE_PRIVATE).all
            val entries = all.filterKeys { !isCache(name, it) && (includeSecrets || !isSecret(name, it)) }
                .toSortedMap()
            appendLine()
            appendLine("# $title")
            appendLine("[$name]")
            for ((k, v) in entries) {
                val typed = when (v) {
                    is String -> "s:" + esc(v)
                    is Int -> "i:$v"
                    is Long -> "l:$v"
                    is Float -> "f:$v"
                    is Boolean -> "b:$v"
                    is Set<*> -> "set:" + JSONArray(v.map { it.toString() }.sorted()).toString()
                    else -> continue
                }
                appendLine("${escKey(k)} = $typed")
            }
        }
    }

    /** 파일 이름 보기: 시계설정_20261130_2215.txt */
    fun suggestedFileName(): String =
        "시계설정_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")) + ".txt"

    // ─────────────────────────────── 복원 ───────────────────────────────

    /** 읽은 백업 파일. [sections] = 묶음 이름 → (설정 이름 → 값). */
    class Backup(val sections: Map<String, Map<String, Any>>, val hasSecrets: Boolean, val created: String?) {
        val count get() = sections.values.sumOf { it.size }
    }

    /** 백업 파일 글자 → [Backup]. 백업 파일이 아니면 IllegalArgumentException (읽을 문구). */
    fun parse(text: String): Backup {
        val sections = linkedMapOf<String, MutableMap<String, Any>>()
        var current: MutableMap<String, Any>? = null
        var secrets = false
        var created: String? = null
        var bad = 0
        text.removePrefix("\uFEFF").lines().forEachIndexed { i, raw ->
            val line = raw.trimEnd('\r')
            val t = line.trim()
            when {
                t.isEmpty() -> Unit
                t.startsWith("#") -> if (created == null && t.contains("만든 때:")) {
                    created = t.substringAfter("만든 때:").substringBefore("·").trim()
                }
                t.startsWith("[") && t.endsWith("]") -> {
                    val name = t.substring(1, t.length - 1).trim()
                    // 모르는 묶음(다른 앱의 파일, 오타)은 건너뜀
                    current = if (name in SECTIONS) sections.getOrPut(name) { linkedMapOf() } else null
                }
                current == null -> {
                    // 묶음 앞의 머리 줄 (format, secrets)
                    val k = t.substringBefore("=").trim()
                    val v = t.substringAfter("=", "").trim()
                    if (k == "secrets") secrets = v.equals("yes", ignoreCase = true)
                    if (k == "format" && (v.toIntOrNull() ?: 0) > FORMAT) {
                        throw IllegalArgumentException("더 새 버전의 앱에서 만든 백업 파일입니다. 앱을 업데이트한 뒤 복원하세요.")
                    }
                }
                else -> {
                    val sep = separator(line)
                    if (sep < 0) { bad++; return@forEachIndexed }
                    val key = unesc(line.substring(0, sep).trim())
                    val typed = line.substring(sep + 1).trimStart()
                    val value = runCatching { typedValue(typed) }.getOrNull()
                    if (key.isEmpty() || value == null) {
                        Log.w(TAG, "${i + 1}번째 줄을 읽지 못함: $line")
                        bad++
                    } else {
                        current!![key] = value
                    }
                }
            }
            Unit
        }
        require(sections.isNotEmpty()) { "시계 설정 백업 파일이 아닙니다 ([clock_prefs] 같은 묶음이 없음)" }
        if (bad > 0) Log.w(TAG, "읽지 못한 줄 ${bad}개는 건너뜀")
        return Backup(sections, secrets, created)
    }

    /**
     * 백업을 설정에 씀 (묶음마다 지금 값을 지우고 파일의 값으로). 받은 일정 같은 기록은 그대로 두고,
     * 비밀번호·주소는 파일에 들어 있을 때만 바꿈. 바로 디스크에 씀 (곧 앱을 다시 시작하므로).
     */
    fun apply(context: Context, b: Backup) {
        for ((name, values) in b.sections) {
            val p = context.getSharedPreferences(name, Context.MODE_PRIVATE)
            val e = p.edit()
            fun keep(key: String) = isCache(name, key) || (!b.hasSecrets && isSecret(name, key))
            p.all.keys.filter { !keep(it) }.forEach { e.remove(it) }
            for ((k, v) in values) {
                if (keep(k)) continue
                when (v) {
                    is String -> e.putString(k, v)
                    is Int -> e.putInt(k, v)
                    is Long -> e.putLong(k, v)
                    is Float -> e.putFloat(k, v)
                    is Boolean -> e.putBoolean(k, v)
                    is Set<*> -> e.putStringSet(k, v.map { it.toString() }.toSet())
                }
            }
            e.commit()
        }
        // 새 설정대로 알람·감시·자동 동기화를 다시 맞춤
        Periodic.refreshAll(context)
        CalSources.all.forEach { runCatching { CalAutoSync.update(context, it) } }
    }

    /** 앱을 다시 시작 (화면·메모리의 설정을 새로 읽도록). */
    fun restartApp(activity: Activity) {
        val i = activity.packageManager.getLaunchIntentForPackage(activity.packageName)
            ?: Intent(activity, MainActivity::class.java)
        activity.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        Runtime.getRuntime().exit(0)
    }

    // ─────────────────────────────── 글자 처리 ───────────────────────────────

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r")

    /** 설정 이름: 값과 같은 처리 + "=" 도 \= 로 (나누는 자리와 헷갈리지 않게). */
    private fun escKey(s: String) = esc(s).replace("=", "\\=")

    private fun unesc(s: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) {
                    'n' -> out.append('\n')
                    'r' -> out.append('\r')
                    else -> out.append(n) // \\ → \, \= → =
                }
                i += 2
            } else {
                out.append(c)
                i++
            }
        }
        return out.toString()
    }

    /** 이름과 값을 나누는 "=" 의 자리 (앞에 \ 가 붙은 = 는 이름의 일부). 없으면 -1. */
    private fun separator(line: String): Int {
        var i = 0
        while (i < line.length) {
            when (line[i]) {
                '\\' -> i += 2
                '=' -> return i
                else -> i++
            }
        }
        return -1
    }

    private fun typedValue(t: String): Any? {
        val type = t.substringBefore(":").trim()
        val v = t.substringAfter(":", "")
        return when (type) {
            "s" -> unesc(v)
            "i" -> v.trim().toInt()
            "l" -> v.trim().toLong()
            "f" -> v.trim().toFloat()
            "b" -> when (v.trim().lowercase()) { "true" -> true; "false" -> false; else -> null }
            "set" -> JSONArray(v.trim()).let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
            else -> null
        }
    }
}
