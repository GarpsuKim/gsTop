package com.gskim.couplelook.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.Alignment
import androidx.compose.material3.Checkbox
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.gskim.couplelook.Mail
import com.gskim.couplelook.UserInfo
import com.gskim.couplelook.UserStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * [커플] → [커플룩 보내기(이메일)]: 지금 배경 파일 (사진 · 슬라이드쇼 사진들 · 동영상 · 음악) 을
 * 사용자의 이메일에서 커플의 이메일로 첨부해 보냄 (제목 [SUBJECT]).
 * 잘 보내지면 폰의 기본 문자 앱을 커플 번호 + 알림 문구로 열어 줌 (보내기는 사용자가 누름).
 */
object CoupleMail {
    private const val TAG = "CoupleMail"
    const val SUBJECT = "[coupleLook 배경 파일]"

    var sending by mutableStateOf(false)
        private set

    private val work = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val main = Handler(Looper.getMainLooper())

    /** 보내기 전에 빠진 것 (커플 등록 창에서 채울 것). 비어 있으면 보낼 수 있음. */
    fun missing(u: UserInfo): List<String> = buildList {
        if (!Mail.isAddress(u.email)) add("사용자 이메일")
        if (u.emailServer == null) add("사용자 이메일 서버")
        if (u.emailPassword.isBlank()) add("사용자 이메일 앱 비밀번호")
        if (!Mail.isAddress(u.coupleEmail)) add("커플 이메일")
    }

    /** 제목에 꼭 든 글자 (받는 쪽이 이것으로 커플룩 메일을 알아봄). */
    const val TOKEN = "coupleLook"

    /** 커플 암호 확인용 머리 (보내는 쪽: 아무 글자 + 그 글자를 암호로 서명한 값). */
    const val H_NONCE = "X-CoupleLook-Nonce"
    const val H_AUTH = "X-CoupleLook-Auth"

    /** HMAC-SHA256(커플 암호, 아무 글자) 16진수. */
    fun sign(secret: String, nonce: String): String {
        val mac = javax.crypto.Mac.getInstance("HmacSHA256")
        mac.init(javax.crypto.spec.SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(nonce.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }

    private fun prefs(context: Context) = context.getSharedPreferences("bg_share", Context.MODE_PRIVATE)

    /** 잘 보낸 뒤 문자 앱을 열지 (확인 창의 체크, 기본 켬). */
    fun openSmsAfter(context: Context) = prefs(context).getBoolean("mail_sms", true)
    fun setOpenSmsAfter(context: Context, on: Boolean) = prefs(context).edit().putBoolean("mail_sms", on).apply()

    /** 커플에게 보낼 문자 내용. */
    fun smsText(u: UserInfo) =
        "커플 ${u.name.ifBlank { "사용자" }}님으로 부터 배경파일이 이메일 (${u.coupleEmail}) 첨부파일로 전송되었습니다"

    /** 보낼 파일들 (종류 순서대로). 크기를 모르는 파일은 앱 캐시에 복사해서 잼. */
    private suspend fun attachments(context: Context, jobs: List<BgShare.Job>, tmp: File): List<Mail.Attachment> {
        val list = mutableListOf<Mail.Attachment>()
        for (job in jobs) {
            val items = job.items(context)
            withContext(Dispatchers.IO) {
                items.forEachIndexed { i, item ->
                    var uri = item.uri
                    var size = BgShare.sizeOf(context, uri)
                    if (size < 0) {
                        val f = File(tmp, "${job.kind.wire}_$i").apply { parentFile?.mkdirs() }
                        BgShare.open(context, uri).use { input -> f.outputStream().use { input.copyTo(it) } }
                        uri = Uri.fromFile(f)
                        size = f.length()
                    }
                    val ext = item.name.substringAfterLast('.', "").lowercase()
                    val mime = (if (uri.scheme == "file") null else runCatching { context.contentResolver.getType(uri) }.getOrNull())
                        ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                        ?: when (job.kind) {
                            BgShare.Kind.Images -> "image/jpeg"
                            BgShare.Kind.Video -> "video/mp4"
                            BgShare.Kind.Music -> "audio/mpeg"
                            BgShare.Kind.Look -> "application/json"
                        }
                    val u = uri
                    list += Mail.Attachment(item.name, mime, size) { BgShare.open(context, u) }
                }
            }
        }
        return list
    }

    /** 첨부 크기 합 (확인 창 표시용, 모르는 파일은 0 으로). */
    suspend fun totalSize(context: Context, jobs: List<BgShare.Job>): Pair<Int, Long> {
        var count = 0
        var bytes = 0L
        for (job in jobs) {
            val items = job.items(context)
            count += items.size
            bytes += withContext(Dispatchers.IO) { items.sumOf { BgShare.sizeOf(context, it.uri).coerceAtLeast(0) } }
        }
        return count to bytes
    }

    /** 보냄 (화면과 따로 끝까지 돌고 결과는 토스트). 성공하면 문자 앱을 염. */
    fun send(context: Context, what: String, jobs: List<BgShare.Job>) {
        val app = context.applicationContext
        val u = UserStore.load(app)
        if (sending) return toast(app, "이미 이메일을 보내는 중입니다")
        if (missing(u).isNotEmpty()) return toast(app, "[커플 등록] 에서 먼저 넣으세요: ${missing(u).joinToString(", ")}")
        sending = true
        work.launch {
            val tmp = File(app.cacheDir, "mail_send").apply { deleteRecursively(); mkdirs() }
            val result = runCatching {
                val files = attachments(app, jobs, tmp)
                if (files.isEmpty()) error("보낼 배경 파일이 없습니다")
                toast(app, "이메일 보내는 중… ${files.size}개 · ${Mail.mb(files.sumOf { it.size })} → ${u.coupleEmail}")
                Mail.send(
                    server = u.emailServer!!,
                    user = u.email,
                    password = u.emailPassword,
                    to = listOf(u.coupleEmail),
                    subject = SUBJECT,
                    body = "${u.name.ifBlank { "커플" }}님이 CoupleLook 배경 파일을 보냈습니다: $what\n" +
                        "첨부: " + files.joinToString(", ") { it.name } + "\n",
                    fromName = u.name,
                    attachments = files,
                    // 커플 암호를 넣었으면 서명 (받는 폰이 같은 암호로 확인)
                    headers = if (u.coupleSecret.isBlank()) emptyList() else {
                        val nonce = java.util.UUID.randomUUID().toString()
                        listOf(H_NONCE to nonce, H_AUTH to sign(u.coupleSecret, nonce))
                    },
                )
                files.size
            }
            withContext(Dispatchers.IO) { tmp.deleteRecursively() }
            sending = false
            result.onSuccess { n ->
                toast(app, "이메일을 보냈습니다: 첨부 ${n}개 → ${u.coupleEmail}")
                if (openSmsAfter(app)) openSms(app, u)
            }.onFailure {
                Log.w(TAG, "이메일 보내기 실패", it)
                toast(app, "이메일을 보내지 못했습니다: ${it.message ?: it.javaClass.simpleName}")
            }
        }
    }

    /** 기본 문자 앱을 커플 번호 + 알림 문구로 엶 (보내기 버튼은 사용자가). */
    private fun openSms(context: Context, u: UserInfo) {
        val number = u.coupleNumber.filter { it.isDigit() || it == '+' }
        if (number.isEmpty()) return toast(context, "커플 전화번호가 없어 문자 앱은 열지 않습니다 ([커플 등록] 에서 넣을 수 있음)")
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$number"))
            .putExtra("sms_body", smsText(u))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            toast(context, "문자 앱을 찾을 수 없습니다")
        }
    }

    private fun toast(context: Context, text: String) {
        CoupleNotice.show(context, text) // 앱이 떠 있으면 가운데 큰 창, 아니면 토스트
    }
}

/** [커플룩 보내기(이메일)] 확인 창: 무엇을 · 누구에게서 누구에게 · 크기. [보내기] 를 눌러야 보냄. */
@Composable
fun CoupleMailSendDialog(what: String, jobs: List<BgShare.Job>, onDismiss: () -> Unit, onRegister: () -> Unit) {
    val context = LocalContext.current
    val u = remember { UserStore.load(context) }
    val missing = remember(u) { CoupleMail.missing(u) }
    val total by produceState<Pair<Int, Long>?>(null) {
        value = runCatching { CoupleMail.totalSize(context.applicationContext, jobs) }.getOrNull() ?: (0 to 0L)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        // 가로 화면에서도 주소가 한 줄에 보이게 넓게 (커플 등록 창과 같은 너비)
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 600.dp),
        title = { Text("커플룩 보내기 (이메일)") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (missing.isNotEmpty()) {
                    Text(
                        "[커플] → [커플 등록] 에서 먼저 넣어야 합니다: ${missing.joinToString(", ")}",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    return@Column
                }
                Text("보낼 것: $what", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                Text(
                    total?.let { (n, b) -> "첨부 ${n}개 · ${Mail.mb(b)}" } ?: "크기 확인 중…",
                    style = MaterialTheme.typography.bodySmall,
                )
                // 보내는 사람 · 받는 사람 · 제목
                Spacer(Modifier.height(8.dp))
                listOf("보내는 사람" to u.email, "받는 사람" to u.coupleEmail, "제목" to CoupleMail.SUBJECT).forEach { (k, v) ->
                    // 이름표 줄 + 값 줄 (큰 글씨 · 좁은 세로 화면에서도 주소가 중간에서 끊기지 않게)
                    Text(k, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                    Text(v.toList().joinToString("\u2060"), style = MaterialTheme.typography.bodyMedium)
                }
                if (u.coupleNumber.isNotBlank()) {
                    var sms by remember { mutableStateOf(CoupleMail.openSmsAfter(context)) }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        Checkbox(checked = sms, onCheckedChange = { sms = it; CoupleMail.setOpenSmsAfter(context, it) })
                        Text("보낸 뒤 문자 앱 열기 (커플 ${u.coupleNumber} 에게 알림 문구)", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text(
                    "한 통에 보낼 수 있는 첨부 크기는 메일 서비스마다 다릅니다 (대략 구글 25 MB · 네이버 · 야후 28 MB · 카카오 50 MB). 넘으면 보내지 않고 알려 줍니다." +
                        (if (u.coupleSecret.isNotBlank()) " 커플 암호로 서명해 보냅니다." else "") +
                        " 받는 폰은 [커플룩 자동 받기] → [이메일로 받기] 를 켜 두면 15분 안에 저절로 받아 배경으로 틉니다.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            if (missing.isNotEmpty()) {
                TextButton(onClick = { onDismiss(); onRegister() }) { Text("커플 등록") }
            } else {
                TextButton(enabled = !CoupleMail.sending && (total?.first ?: 0) > 0, onClick = {
                    onDismiss()
                    CoupleMail.send(context, what, jobs)
                }) { Text("보내기") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}
