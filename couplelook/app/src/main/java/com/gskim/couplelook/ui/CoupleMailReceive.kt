package com.gskim.couplelook.ui

import android.content.Context
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.gskim.couplelook.Mail
import com.gskim.couplelook.Mime
import com.gskim.couplelook.UserStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * [커플] → [커플룩 자동 받기] → [이메일로 받기]: 15분마다 (WorkManager, 앱이 꺼져 있어도) 이 폰 사용자의 메일함 (모든 폴더: 받은편지함 · 스팸함 · 분류 폴더 등) 에서
 * 커플 이메일이 보낸 안 읽은 [CoupleMail] 메일 (제목에 [CoupleMail.TOKEN]) 을 찾아 첨부를 받아 배경으로 틂 (IP 로 받은 것과 똑같이).
 *  - 보낸 사람이 [커플 등록] 의 커플 이메일인 것만
 *  - 이 폰에 커플 암호가 있으면 그 암호로 서명된 것만 (없거나 틀리면 받지 않고 읽음 표시만)
 *  - [와이파이에서만] 이면 와이파이 (요금 안 나가는 연결) 일 때만
 *  - 처리한 메일은 읽음 표시 (다시 받지 않음), 받은 것은 [BgShare.acceptFiles] → 화면에 바로 / 앱이 꺼져 있으면 알림
 */
object CoupleMailReceive {
    private const val TAG = "CoupleMailRecv"
    private const val WORK = "couple_mail_receive"
    private const val MAX_BYTES = 80L * 1024 * 1024 // 메일 한 통 (base64 포함) 이보다 크면 받지 않음

    private fun prefs(context: Context) = context.getSharedPreferences("bg_share", Context.MODE_PRIVATE)

    // 창 표시용 (null = 아직 안 읽음)
    var onState by mutableStateOf<Boolean?>(null)
        private set
    var wifiState by mutableStateOf<Boolean?>(null)
        private set
    var lastState by mutableStateOf<String?>(null)
        private set
    var checking by mutableStateOf(false)
        private set

    fun isOn(context: Context) = onState ?: prefs(context).getBoolean("mail_auto", false).also { onState = it }
    fun wifiOnly(context: Context) = wifiState ?: prefs(context).getBoolean("mail_wifi", true).also { wifiState = it }
    fun last(context: Context) = lastState ?: prefs(context).getString("mail_last", "").orEmpty().also { lastState = it }

    fun setOn(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("mail_auto", on).apply()
        onState = on
        schedule(context, replace = true)
    }

    fun setWifiOnly(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("mail_wifi", on).apply()
        wifiState = on
        schedule(context, replace = true)
    }

    /** 설정대로 15분 주기 작업을 걸거나 지움. [replace] = 조건이 바뀌었을 때 (아니면 이미 걸린 것을 그대로). */
    fun schedule(context: Context, replace: Boolean = false) {
        val wm = WorkManager.getInstance(context.applicationContext)
        if (!prefs(context).getBoolean("mail_auto", false)) {
            wm.cancelUniqueWork(WORK)
            return
        }
        val wifi = prefs(context).getBoolean("mail_wifi", true)
        val request = PeriodicWorkRequestBuilder<CoupleMailWorker>(15, TimeUnit.MINUTES)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(if (wifi) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork(WORK, if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** 받기 전에 빠진 것 ([커플 등록] 에서 채울 것). */
    fun missing(context: Context): List<String> {
        val u = UserStore.load(context)
        return buildList {
            if (!Mail.isAddress(u.email)) add("사용자 이메일")
            if (u.emailServer == null) add("사용자 이메일 서버")
            if (u.emailPassword.isBlank()) add("사용자 이메일 앱 비밀번호")
            if (!Mail.isAddress(u.coupleEmail)) add("커플 이메일 (보내는 사람)")
        }
    }

    /** 한 번 확인 결과. [retry] = 일시적인 실패 (인터넷 등) 라 다시 해 볼 만함. */
    class Outcome(val text: String, val received: Int, val retry: Boolean)

    /** 한 번 확인하고 받기 (작업 스레드에서). 결과 글은 [last] 로도 남김. */
    fun runOnce(context: Context): Outcome {
        val app = context.applicationContext
        val outcome = try {
            check(app)
        } catch (e: Mail.MailException) {
            val auth = e.message.orEmpty().startsWith("로그인 실패")
            Outcome(e.message ?: "실패", 0, retry = !auth)
        } catch (e: Exception) {
            Log.w(TAG, "이메일 받기 실패", e)
            Outcome("실패: ${e.message ?: e.javaClass.simpleName}", 0, retry = true)
        }
        val time = SimpleDateFormat("MM-dd HH:mm", Locale.KOREA).format(Date())
        val text = "$time · ${outcome.text}"
        prefs(app).edit().putString("mail_last", text).apply()
        Handler(Looper.getMainLooper()).post { lastState = text }
        Log.i(TAG, text)
        return outcome
    }

    private fun check(context: Context): Outcome {
        val miss = missing(context)
        if (miss.isNotEmpty()) return Outcome("[커플 등록] 에 필요: ${miss.joinToString(", ")}", 0, retry = false)
        val u = UserStore.load(context)
        val coupleEmail = u.coupleEmail.trim().lowercase()
        val tmp = File(context.cacheDir, "mail_recv").apply { deleteRecursively(); mkdirs() }
        var received = 0
        val notes = mutableListOf<String>()
        try {
            runBlocking {
                Mail.fetchNew(
                    server = u.emailServer!!,
                    user = u.email,
                    password = u.emailPassword,
                    from = coupleEmail,
                    token = CoupleMail.TOKEN,
                    dir = tmp,
                    maxBytes = MAX_BYTES,
                    tooBig = { notes += "너무 큰 메일 (${Mail.mb(it)}) 은 받지 않음" },
                ) { eml ->
                    val parse = File(context.filesDir, "bg_mail_parse").apply { deleteRecursively(); mkdirs() }
                    try {
                        val m = Mime.parse(eml, parse)
                        when {
                            m.fromAddress != coupleEmail -> {
                                notes += "보낸 사람이 커플이 아님 (${m.fromAddress})"
                            }
                            u.coupleSecret.isNotBlank() &&
                                m.header(CoupleMail.H_AUTH) != CoupleMail.sign(u.coupleSecret, m.header(CoupleMail.H_NONCE)) -> {
                                notes += "커플 암호가 맞지 않아 받지 않음"
                            }
                            else -> {
                                val n = accept(context, m, m.fromName.ifBlank { u.coupleName.ifBlank { coupleEmail } })
                                if (n > 0) received++ else notes += "첨부 파일이 없는 메일"
                            }
                        }
                    } finally {
                        parse.deleteRecursively()
                    }
                    true // 받았든 거절했든 읽음 표시 (다시 보지 않게)
                }
            }
        } finally {
            tmp.deleteRecursively()
        }
        val text = when {
            received > 0 -> "이메일 ${received}통을 받아 배경으로 틂"
            else -> "새 커플룩 메일 없음"
        } + if (notes.isEmpty()) "" else " (${notes.distinct().joinToString(", ")})"
        return Outcome(text, received, retry = false)
    }

    /** 메일 첨부를 종류별로 나눠 [BgShare.acceptFiles] 로 (배경 먼저, 음악, 시계 설정 맨 나중). 넘긴 파일 수. */
    private fun accept(context: Context, m: Mime.Parsed, sender: String): Int {
        val byKind = m.parts.groupBy { kindOf(it) }
        var n = 0
        for (kind in listOf(BgShare.Kind.Video, BgShare.Kind.Images, BgShare.Kind.Music, BgShare.Kind.Look)) {
            val parts = byKind[kind].orEmpty()
            if (parts.isEmpty()) continue
            val stage = File(context.filesDir, "bg_mail_stage").apply { deleteRecursively(); mkdirs() }
            val files = parts.mapIndexed { i, p ->
                File(stage, "$i/${p.name}").also { f -> f.parentFile?.mkdirs(); if (!p.file.renameTo(f)) p.file.copyTo(f, true) }
            }
            BgShare.acceptFiles(context, kind, sender, stage, files)
            n += files.size
        }
        return n
    }

    private fun kindOf(p: Mime.Part): BgShare.Kind? {
        val ext = p.name.substringAfterLast('.', "").lowercase()
        return when {
            p.name == ClockLook.FILE_NAME -> BgShare.Kind.Look // 시계 화면 설정 (함께 보낸 것)
            p.mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "bmp") -> BgShare.Kind.Images
            p.mime.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "webm", "3gp", "avi") -> BgShare.Kind.Video
            p.mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "aac", "ogg", "flac", "wav", "opus") -> BgShare.Kind.Music
            else -> null
        }
    }

    private val work = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /**
     * [커플] → [커플룩 이메일 즉시 받기] · 창의 [지금 확인]: 바로 한 번 확인하고, 커플룩 메일이 있으면 받아서 바로 배경으로. 결과는 토스트.
     * 사용자가 직접 누른 것이므로 [와이파이에서만] 과 상관없이 받음 ([와이파이에서만] 은 15분 자동 확인에만).
     */
    fun checkNow(context: Context) {
        val app = context.applicationContext
        if (checking) return
        val miss = missing(app)
        if (miss.isNotEmpty()) {
            CoupleNotice.show(app, "[커플] → [커플 등록] 에 먼저 넣으세요: ${miss.joinToString(", ")}")
            return
        }
        val cm = app.getSystemService(ConnectivityManager::class.java)
        if (cm?.activeNetwork == null) {
            CoupleNotice.show(app, "인터넷에 연결되어 있지 않습니다")
            return
        }
        // 안내 창 위쪽에 어느 메일함에서 누가 보낸 것을 찾는지 (나의 이메일 · 커플 이메일)
        val u = com.gskim.couplelook.UserStore.load(app)
        // 주소는 줄바꿈 금지 문자로 이어서 "garpsu@nate / .com" 처럼 중간에서 끊기지 않게 (이름표와 주소는 따로 줄)
        val who = "나의 이메일\n${u.email}\n커플 이메일\n${u.coupleEmail}\n\n" // 주소 줄바꿈 방지는 NoticeDialog 가 함
        CoupleNotice.show(app, who + "이메일 확인 중…")
        checking = true
        work.launch {
            val looks = ClockLook.count.get()
            val r = withContext(Dispatchers.IO) { runOnce(app) }
            checking = false
            // 시계 설정도 받아 바꿨으면 함께 (따로 뜨던 "시계 화면 설정을 받아 바꿨습니다" 창이 이 결과 창에 바로 덮여 안 보였음)
            val look = if (ClockLook.count.get() > looks) "\n시계 화면 설정도 함께 바꿨습니다" else ""
            CoupleNotice.show(app, who + r.text + look) // "확인 중…" 창의 내용이 결과로 바뀜
        }
    }
}

/** 15분마다 이메일 확인 ([CoupleMailReceive]). 인터넷 같은 일시적 실패는 다시 시도, 로그인 정보가 틀리면 다음 주기까지 쉼. */
class CoupleMailWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val r = CoupleMailReceive.runOnce(applicationContext)
        return if (r.retry && runAttemptCount < 3) Result.retry() else Result.success()
    }
}
