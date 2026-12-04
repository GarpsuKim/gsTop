package com.example.clock.auto

import android.app.Activity
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * NFC칩 ([🏷 NFC칩 ▾]) · USIM ([💳 USIM ▾]): 폰을 대면 시각을 기록하고 정해 둔 앱을 실행.
 *  - NFC칩: NFC 스티커·카드를 칩 고유 번호(UID)로 알아봄 (예: 현관 문틀에 붙인 스티커 → 귀가 시각 + 음악 앱).
 *  - USIM: 신용카드·체크카드·교통카드를 카드 칩의 카드 번호로 알아봄 ([CardReader]). 이런 카드의 UID 는 읽을 때마다 바뀌는
 *    임의 번호라 UID 로는 알아볼 수 없음. 카드 번호는 저장하지 않고 해시 ([cardScan]) 와 끝 4자리만 저장.
 *  종류마다 최대 [MAX_CHIPS] 개, 항목마다 이름 · 메모 · 대면 실행할 앱.
 *  - 도어락처럼 폰을 "읽는" 리더기는 등록할 수 없음 (폰의 카드 기능은 보안 칩이 바로 대답하고 앱에는 알려 주지 않음).
 *  - 받기: 앱이 꺼져 있어도 화면이 켜져 있고 잠금이 풀려 있으면 안드로이드가 태그를 [NfcChipTagActivity] 로 보냄.
 *    시계 화면이 앞에 있을 때는 [NfcChipDispatch.enable] 로 시계 화면이 직접 받음 (앱 고르기 창 없이).
 *    카드 에뮬레이션(교통카드·삼성페이·모바일 키)은 그대로 둠 (리더 전용 모드를 쓰지 않음).
 */

/** 등록하는 것의 종류: [prefKey] = 저장 키, [title] = 메뉴·창 이름, [emoji] = 댔을 때 안내 앞. */
enum class TagKind(val prefKey: String, val title: String, val emoji: String) {
    Chip("chips", "NFC칩", "🏷"),
    Card("cards", "USIM", "💳"),
}

/**
 * 등록한 NFC칩·카드 하나. [uid] = 알아보는 값 (NFC칩: 고유 번호, 카드: "C" + 카드 번호 해시 또는 "U" + 고정 UID),
 * [label] = 화면에 보일 번호 ("카드 끝자리 1234 · VISA", 빈 값이면 [uid]), [app] = 대면 실행할 앱 (ComponentName 문자열, 빈 값 = 없음).
 */
data class NfcChipEntry(
    val uid: String,
    val name: String,
    val app: String = "",
    val appLabel: String = "",
    val memo: String = "",
    val label: String = "",
)

/** 사용 내역 한 줄: [time] = 댄 시각, [uid]·[name] = 그때의 항목, [kind] = 종류. */
data class NfcChipUse(val time: Long, val uid: String, val name: String, val kind: TagKind)

/** 읽은 것 (등록 창으로 넘기는 값): [uid] = 알아보는 값, [label] = 화면에 보일 번호. */
data class NfcScan(val uid: String, val label: String)

object NfcChip {
    private const val PREFS = "nfc_chip"
    /** 사용 내역 (백업하지 않음, [com.example.clock.SettingsBackup]). */
    const val KEY_LOG = "log"
    /** 카드 번호 해시에 섞는 설치마다 다른 비밀값 (백업에 들어감: 복원한 폰에서도 같은 카드로 알아보게). */
    private const val KEY_SALT = "salt"
    /** 종류마다 등록할 수 있는 수. */
    const val MAX_CHIPS = 10
    /** 사용 내역은 최근 이만큼만 (오래된 것부터 지움). */
    private const val MAX_LOG = 1000

    /** 바뀔 때마다 +1 (화면이 다시 읽도록). */
    var version by mutableIntStateOf(0)
        private set

    private val main = Handler(Looper.getMainLooper())

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun chips(context: Context, kind: TagKind): List<NfcChipEntry> {
        val arr = runCatching { JSONArray(prefs(context).getString(kind.prefKey, "[]")) }.getOrDefault(JSONArray())
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val uid = o.optString("uid")
            if (uid.isBlank()) null
            // 예전 표시 "카드 번호 …" (결제 칩 없는 카드의 NFC 번호) → 카드 번호로 오해하지 않게 "카드 NFC 번호 …"
            else NfcChipEntry(
                uid, o.optString("name"), o.optString("app"), o.optString("appLabel"), o.optString("memo"),
                o.optString("label").let { if (it.startsWith("카드 번호 ")) "카드 NFC " + it.removePrefix("카드 ") else it },
            )
        }
    }

    private fun saveChips(context: Context, kind: TagKind, list: List<NfcChipEntry>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(
                JSONObject().put("uid", it.uid).put("name", it.name).put("app", it.app).put("appLabel", it.appLabel)
                    .put("memo", it.memo).put("label", it.label),
            )
        }
        prefs(context).edit().putString(kind.prefKey, arr.toString()).apply()
        version++
    }

    fun find(context: Context, kind: TagKind, uid: String): NfcChipEntry? = chips(context, kind).firstOrNull { it.uid == uid }

    /** 새로 등록하거나 (같은 [NfcChipEntry.uid] 가 있으면) 고침. 이미 [MAX_CHIPS] 개면 새로 등록하지 않음 (false). */
    fun put(context: Context, kind: TagKind, entry: NfcChipEntry): Boolean {
        val list = chips(context, kind).toMutableList()
        val i = list.indexOfFirst { it.uid == entry.uid }
        if (i >= 0) list[i] = entry
        else if (list.size >= MAX_CHIPS) return false
        else list += entry
        saveChips(context, kind, list)
        return true
    }

    fun remove(context: Context, kind: TagKind, uid: String) = saveChips(context, kind, chips(context, kind).filterNot { it.uid == uid })

    private fun allUses(context: Context): List<NfcChipUse> {
        val arr = runCatching { JSONArray(prefs(context).getString(KEY_LOG, "[]")) }.getOrDefault(JSONArray())
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val kind = TagKind.values().firstOrNull { it.name == o.optString("k") } ?: TagKind.Chip
            NfcChipUse(o.optLong("t"), o.optString("uid"), o.optString("name"), kind)
        }
    }

    private fun saveUses(context: Context, list: List<NfcChipUse>) {
        val arr = JSONArray()
        list.takeLast(MAX_LOG).forEach {
            arr.put(JSONObject().put("t", it.time).put("uid", it.uid).put("name", it.name).put("k", it.kind.name))
        }
        prefs(context).edit().putString(KEY_LOG, arr.toString()).apply()
        version++
    }

    /** 그 종류의 사용 내역, 오래된 것부터. */
    fun uses(context: Context, kind: TagKind): List<NfcChipUse> = allUses(context).filter { it.kind == kind }

    fun clearUses(context: Context, kind: TagKind) = saveUses(context, allUses(context).filterNot { it.kind == kind })

    /** 태그 고유 번호 → "04A1B2C3D4E5F6" (없으면 null). */
    fun uidOf(tag: Tag?): String? = tag?.id?.takeIf { it.isNotEmpty() }?.hex()

    /** 인텐트에 든 NFC 태그 (NFC 인텐트가 아니면 null). */
    fun tagOf(intent: Intent?): Tag? {
        if (intent == null) return null
        val action = intent.action
        if (action != NfcAdapter.ACTION_TECH_DISCOVERED && action != NfcAdapter.ACTION_TAG_DISCOVERED &&
            action != NfcAdapter.ACTION_NDEF_DISCOVERED
        ) return null
        return if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
    }

    /** 카드를 알아보는 값: 카드 번호는 "C" + (번호 + 비밀값) 해시, 결제 앱이 없으면 "U" + 고정 UID. */
    private fun cardScan(context: Context, read: CardRead): NfcScan? {
        val pan = read.pan
        if (pan != null) {
            val digest = MessageDigest.getInstance("SHA-256").digest((salt(context) + pan).toByteArray())
            val label = "카드 끝자리 ${read.last4}" + (read.brand?.let { " · $it" } ?: "")
            return NfcScan("C" + digest.copyOf(12).hex(), label)
        }
        return read.uid?.let { NfcScan("U$it", "카드 NFC 번호 $it") }
    }

    private fun salt(context: Context): String {
        val p = prefs(context)
        p.getString(KEY_SALT, null)?.let { return it }
        val s = ByteArray(16).also { SecureRandom().nextBytes(it) }.hex()
        p.edit().putString(KEY_SALT, s).apply()
        return s
    }

    fun timeText(time: Long, pattern: String = "M월 d일 (E) a h:mm:ss"): String =
        DateTimeFormatter.ofPattern(pattern, Locale.KOREAN).format(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()))

    /**
     * 태그를 읽었을 때 (시계 화면 또는 [NfcChipTagActivity]). 다 처리하면 [done] (화면 밖 스레드로 카드를 읽을 수 있어 나중에 불림).
     *  등록 창이 기다리는 중이면 그 창으로 넘김 (NFC칩 = 고유 번호, USIM = 카드 번호를 읽어서).
     *  등록한 NFC칩이면 바로, 아니면 카드로 읽어 등록한 USIM 이면: 사용 내역 기록 + 안내 + 정해 둔 앱 실행.
     */
    fun onTag(activity: Activity, tag: Tag, done: () -> Unit) {
        val uid = uidOf(tag)
        when (NfcChipUi.scanning) {
            TagKind.Chip -> {
                if (uid != null) NfcChipUi.scanned = NfcScan(uid, "NFC 번호 $uid")
                done()
                return
            }
            TagKind.Card -> {
                NfcChipUi.reading = true
                Thread {
                    val scan = CardReader.read(tag)?.let { cardScan(activity, it) }
                    main.post {
                        NfcChipUi.reading = false
                        if (scan != null) NfcChipUi.scanned = scan
                        else NfcChipUi.scanError = "카드를 읽지 못했습니다. 카드를 폰 뒷면에 붙인 채로 2~3초 기다려 보세요."
                        done()
                    }
                }.start()
                return
            }
            null -> Unit
        }
        uid?.let { find(activity, TagKind.Chip, it) }?.let {
            hit(activity, TagKind.Chip, it)
            done()
            return
        }
        // 결제 칩이 없는 카드 (출입카드 등) 를 고정 번호로 등록해 둔 경우
        uid?.let { find(activity, TagKind.Card, "U$it") }?.let {
            hit(activity, TagKind.Card, it)
            done()
            return
        }
        if (chips(activity, TagKind.Card).isEmpty()) {
            Toast.makeText(activity, "등록되지 않은 NFC 태그입니다", Toast.LENGTH_SHORT).show()
            done()
            return
        }
        Thread {
            val scan = CardReader.read(tag)?.let { cardScan(activity, it) }
            main.post {
                val card = scan?.let { find(activity, TagKind.Card, it.uid) }
                when {
                    card != null -> hit(activity, TagKind.Card, card)
                    scan != null -> Toast.makeText(activity, "등록되지 않은 카드입니다 (${scan.label})", Toast.LENGTH_SHORT).show()
                    else -> Toast.makeText(activity, "등록되지 않은 NFC 태그입니다", Toast.LENGTH_SHORT).show()
                }
                done()
            }
        }.start()
    }

    /** 등록한 것을 댐: 기록 + 안내 + 정해 둔 앱 실행. */
    private fun hit(activity: Activity, kind: TagKind, entry: NfcChipEntry) {
        val now = System.currentTimeMillis()
        saveUses(activity, allUses(activity) + NfcChipUse(now, entry.uid, entry.name, kind))
        Toast.makeText(activity, "${kind.emoji} ${entry.name.ifBlank { kind.title }}  ${timeText(now, "a h:mm:ss")}", Toast.LENGTH_SHORT).show()
        val cn = ComponentName.unflattenFromString(entry.app) ?: return
        val app = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        runCatching { activity.startActivity(app) }
            .onFailure { Toast.makeText(activity, "${entry.appLabel.ifBlank { "앱" }} 을(를) 열 수 없습니다", Toast.LENGTH_SHORT).show() }
    }
}

/** NFC칩·USIM 창 상태 ([🏷 NFC칩 ▾] · [💳 USIM ▾] 메뉴 → 시계 화면이 창을 띄움). */
object NfcChipUi {
    /** 등록 창 (그 종류). */
    var register by mutableStateOf<TagKind?>(null)
    /** 사용 내역 조회 창 (그 종류). */
    var history by mutableStateOf<TagKind?>(null)
    /** 등록 창이 기다리는 종류 (이때 읽은 것은 기록·앱 실행 없이 [scanned] 로). */
    var scanning by mutableStateOf<TagKind?>(null)
    /** 등록 창에서 읽은 것. */
    var scanned by mutableStateOf<NfcScan?>(null)
    /** 카드를 읽는 중 (등록 창에 "읽는 중…"). */
    var reading by mutableStateOf(false)
    /** 카드를 읽지 못함 (등록 창에 안내). */
    var scanError by mutableStateOf<String?>(null)
}

/** 시계 화면이 앞에 있는 동안 NFC 태그를 직접 받기 (앱 고르기 창 없이). 카드 에뮬레이션은 그대로. */
object NfcChipDispatch {
    fun enable(activity: Activity) {
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        val pi = PendingIntent.getActivity(
            activity, 0,
            Intent(activity, activity.javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            flags,
        )
        runCatching { adapter.enableForegroundDispatch(activity, pi, null, null) }
    }

    fun disable(activity: Activity) {
        val adapter = NfcAdapter.getDefaultAdapter(activity) ?: return
        runCatching { adapter.disableForegroundDispatch(activity) }
    }

    /** NFC 가 있고 켜져 있는지: null = NFC 없는 폰. */
    fun enabled(context: Context): Boolean? = NfcAdapter.getDefaultAdapter(context)?.isEnabled
}

/**
 * 앱이 앞에 없을 때 안드로이드가 NFC 태그를 보내는 투명한 화면: 처리가 끝나면 닫힘
 * (카드를 읽는 동안 열려 있어야 그 뒤에 앱을 열 수 있음).
 */
class NfcChipTagActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        val tag = NfcChip.tagOf(intent)
        if (tag == null) finish() else NfcChip.onTag(this, tag) { finish() }
    }
}
