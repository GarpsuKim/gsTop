package com.jwsft.couplelook.ui

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.jwsft.couplelook.MainActivity
import com.jwsft.couplelook.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket

// ─────────────────────────── 배경화면 주고받기 ───────────────────────────
// 이 앱을 쓰는 두 사람이 지금 틀어 둔 배경 (사진 슬라이드쇼 · 동영상 · 음악) 을 파일째 서로 보냄.
//  - 받는 쪽: [커플] → [커플룩 자동 받기] 을 켜면 상시 알림 서비스 ([BgShareService]) 가 포트 [BgShare.PORT] 에서 기다림
//    (앱을 닫아도). 받으면 바로 배경으로 틈 (앱이 떠 있지 않으면 다음에 앱을 열 때, 알림을 누르면 바로).
//  - 보내는 쪽: 슬라이드쇼 · 동영상 · 음악 전용 메뉴의 [보내기] → 상대 IP 주소 (Tailscale 100.x.x.x 또는 같은 와이파이 192.168.x.x)
//  - 암호 없음. 받는 쪽이 미리 등록한 보내는 쪽 IP 주소에서 온 것만 받음 (등록 안 된 주소 · 인터넷 주소는 끊음).
// 주고받는 형식 (TCP, DataOutputStream): "CLOCKBG1", 종류, 보낸 기기, 파일 수, [이름, 크기, 내용] × 파일 수 → 답 "OK" / "ERR …"

object BgShare {
    const val PORT = 47321
    private const val MAGIC = "CLOCKBG1"
    private const val TAG = "BgShare"
    private const val MAX_FILES = 1000
    private const val INBOX = "bg_inbox" // 받은 사진 · 동영상 (배경으로 복사한 뒤엔 다음에 받을 때 지움)
    private const val MUSIC = "bg_music" // 받은 음악 (그 파일을 바로 재생하므로 다음 음악을 받을 때까지 둠)

    enum class Kind(val wire: String, val label: String) {
        Images("images", "사진"), Video("video", "동영상"), Music("music", "음악"),
        /** 시계 화면 설정 ([ClockLook], 파일 하나): 사진 · 동영상 · 음악과 함께 보내 받는 폰의 시계 화면도 같게. */
        Look("look", "시계 설정");

        companion object {
            fun of(wire: String) = entries.firstOrNull { it.wire == wire }
        }
    }

    /** 보낼 파일 하나: 읽을 주소 + 상대에게 보일 이름 (확장자 포함). */
    data class Item(val uri: Uri, val name: String)

    /** 받은 것: 종류 · 보낸 기기 · 파일들 (순서대로). */
    data class Received(val kind: Kind, val from: String, val files: List<File>)

    // ───── 설정 (자동 수신 켬/끔, 마지막에 보낸 주소) ─────
    private fun prefs(context: Context) = context.getSharedPreferences("bg_share", Context.MODE_PRIVATE)

    var enabledState by mutableStateOf<Boolean?>(null) // 메뉴 표시용 (null = 아직 안 읽음)
        private set

    fun isEnabled(context: Context): Boolean =
        enabledState ?: prefs(context).getBoolean("auto", false).also { enabledState = it }

    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("auto", on).apply()
        enabledState = on
        update(context)
    }

    /** [커플룩 자동 받기] 창의 [시계 설정 값 동반 업데이트] 스위치 (기본 켬): 켜 두면 커플이 함께 보낸 시계 디자인 설정 ([ClockLook]) 으로 이 폰의 시계 화면도 바꿈. */
    var lookState by mutableStateOf<Boolean?>(null) // 창 표시용
        private set

    fun isLookUpdate(context: Context): Boolean =
        lookState ?: prefs(context).getBoolean("look_update", true).also { lookState = it }

    fun setLookUpdate(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("look_update", on).apply()
        lookState = on
    }

    /** [커플룩 자동 받기] 창 맨 끝 [갤러리 저장] 스위치 (켜 두면 받을 때마다 사진 · 동영상을 갤러리에 저장, 음악은 빼고). */
    var galleryState by mutableStateOf<Boolean?>(null) // 창 표시용 (null = 아직 안 읽음)
        private set

    fun isAutoGallery(context: Context): Boolean =
        galleryState ?: prefs(context).getBoolean("gallery_auto", false).also { galleryState = it }

    /** 켜는 순간: 이미 받아 두었지만 아직 저장하지 않은 사진 · 동영상이 있으면 그것도 저장. */
    fun setAutoGallery(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("gallery_auto", on).apply()
        galleryState = on
        if (!on || !canSaveToGallery) return
        val app = context.applicationContext
        work.launch {
            val kinds = withContext(Dispatchers.IO) {
                val box = inbox(app)
                listOf(Kind.Images, Kind.Video).filter { k -> box.of(k).isNotEmpty() && !isSaved(app, k, box.of(k)) }
            }
            saveToGallery(app, kinds)
        }
    }

    /** 받는 쪽: 미리 등록한 보내는 쪽 주소들 (여기서 온 것만 받음). 비어 있으면 아무것도 받지 않음. */
    var allowedState by mutableStateOf<List<String>?>(null) // 창 표시용
        private set

    fun allowed(context: Context): List<String> =
        allowedState ?: prefs(context).getString("allowed", "").orEmpty().lines().filter { it.isNotBlank() }.also { allowedState = it }

    private fun saveAllowed(context: Context, list: List<String>) {
        prefs(context).edit().putString("allowed", list.joinToString("\n")).apply()
        allowedState = list
    }

    /** 주소 등록 (같은 주소는 한 번만). 잘못된 형식이면 false. */
    fun addAllowed(context: Context, ip: String): Boolean {
        val a = normalize(ip) ?: return false
        val now = allowed(context)
        if (a !in now) saveAllowed(context, now + a)
        return true
    }

    fun removeAllowed(context: Context, ip: String) = saveAllowed(context, allowed(context) - ip)

    /** 비교용 주소 글자: IPv4 "100.64.1.2", IPv6 는 표준 표기 (구역 표시 % 뒤는 버림). 형식이 틀리면 null. */
    private fun normalize(ip: String): String? {
        val t = ip.trim().substringBefore('%').removePrefix("[").removeSuffix("]")
        if (t.isEmpty()) return null
        val v4 = t.split('.')
        if (v4.size == 4) return if (v4.all { p -> p.toIntOrNull()?.let { it in 0..255 } == true }) v4.joinToString(".") { it.toInt().toString() } else null
        if (!t.contains(':') || !t.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' || it == ':' }) return null
        // 숫자 · 콜론만 있는 IPv6 글자는 이름 조회 없이 그대로 주소로 바뀜
        return runCatching { InetAddress.getByName(t).hostAddress?.substringBefore('%') }.getOrNull()
    }

    private fun normalize(a: InetAddress): String {
        // IPv6 안에 넣은 IPv4 (::ffff:1.2.3.4) 는 IPv4 로
        val b = a.address
        if (a is Inet6Address && b.size == 16 && b.take(10).all { it.toInt() == 0 } && b[10].toInt() == -1 && b[11].toInt() == -1) {
            return b.takeLast(4).joinToString(".") { (it.toInt() and 0xFF).toString() }
        }
        return a.hostAddress.orEmpty().substringBefore('%')
    }

    /** [커플 해제]: 자동 받기 끔 · 받을 주소 목록 · 마지막 보낸 곳 지움. */
    fun forgetCouple(context: Context) {
        saveAllowed(context, emptyList())
        prefs(context).edit().remove("last_ip").remove("last_name").apply()
        setEnabled(context, false)
    }

    fun lastAddress(context: Context): String = prefs(context).getString("last_ip", "").orEmpty()
    private fun saveLastAddress(context: Context, ip: String) = prefs(context).edit().putString("last_ip", ip).apply()

    /** 마지막으로 보낸 주소의 명칭 ([커플룩 보내기(ip주소)] 창의 [명칭] 칸, 예: 커플 이름). */
    fun lastName(context: Context): String = prefs(context).getString("last_name", "").orEmpty()
    fun saveLastName(context: Context, name: String) = prefs(context).edit().putString("last_name", name).apply()

    /** 켜져 있으면 수신 서비스를 띄우고, 꺼져 있으면 내림 (앱 시작 · 부팅 · 지킴이에서 부름). */
    fun update(context: Context) {
        if (isEnabled(context)) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, BgShareService::class.java)) }
                .onFailure { Log.w(TAG, "수신 서비스를 띄울 수 없음", it) }
        } else {
            runCatching { context.stopService(Intent(context, BgShareService::class.java)) }
        }
    }

    /** 이 폰의 주소들 (상대에게 알려 줄 것). Tailscale 주소 먼저. */
    fun myAddresses(): List<String> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { ni -> ni.inetAddresses.toList().filterIsInstance<Inet4Address>().map { ni.name to it.hostAddress.orEmpty() } }
            .filter { (_, ip) -> ip.isNotBlank() }
            .sortedBy { (_, ip) -> if (isTailscale(ip)) 0 else 1 }
            .map { (name, ip) -> if (isTailscale(ip)) "$ip  (Tailscale)" else "$ip  ($name)" }
    }.getOrDefault(emptyList())

    /** 이 폰의 Tailscale 주소 (100.64.0.0/10, Tailscale 이 켜져 로그인되어 있을 때), 없으면 null. */
    fun tailscaleAddress(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { ni -> ni.inetAddresses.toList().filterIsInstance<Inet4Address>() }
            .map { it.hostAddress.orEmpty() }
            .firstOrNull { isTailscale(it) }
    }.getOrNull()

    /**
     * [ip] 가 이 폰의 Tailscale 연결 (VPN) 이 아는 기기인지: Tailscale 은 같은 tailnet 기기 주소만 /32 경로로 VPN 에 넣음.
     * true = tailnet 기기, false = 아님 (그 주소로 핑하면 Tailscale 이 아니라 통신사 · 와이파이로 나가 엉뚱한 곳이 답할 수 있음),
     * null = Tailscale (VPN) 이 꺼져 있음.
     */
    fun inTailnet(context: Context, ip: String): Boolean? {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return null
        val target = runCatching { InetAddress.getByName(ip) }.getOrNull() ?: return false
        @Suppress("DEPRECATION")
        val vpns = cm.allNetworks.filter { n ->
            cm.getNetworkCapabilities(n)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) == true
        }
        if (vpns.isEmpty()) return null
        return vpns.any { n ->
            cm.getLinkProperties(n)?.routes.orEmpty().any { r -> r.destination.prefixLength > 0 && r.matches(target) }
        }
    }

    private fun isTailscale(ip: String): Boolean {
        val p = ip.split('.').mapNotNull { it.toIntOrNull() }
        return p.size == 4 && p[0] == 100 && p[1] in 64..127
    }

    /** 같은 와이파이 · Tailscale 같은 사설 주소인지 (여기서 온 연결만 받음). */
    private fun isPrivate(a: InetAddress): Boolean {
        if (a.isLoopbackAddress || a.isSiteLocalAddress || a.isLinkLocalAddress) return true
        if (a is Inet4Address) {
            val b = a.address
            val b0 = b[0].toInt() and 0xFF
            val b1 = b[1].toInt() and 0xFF
            return b0 == 100 && b1 in 64..127 // Tailscale (CGNAT 대역)
        }
        if (a is Inet6Address) return (a.address[0].toInt() and 0xFE) == 0xFC // fc00::/7 (Tailscale fd7a:…)
        return false
    }

    // ───── 보내기 ─────
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** 보내기 중이면 true (같은 때 두 번 보내지 않게). */
    var sending by mutableStateOf(false)
        private set

    /**
     * [kind] 의 파일들 ([items] 가 만들어 줌) 을 [address] 로 보냄. 화면과 따로 끝까지 돌고 결과는 토스트로.
     * [address]: "100.64.1.2" 또는 "100.64.1.2:47321".
     */
    fun send(context: Context, address: String, kind: Kind, items: suspend (Context) -> List<Item>) =
        sendAll(context, address, listOf(Job(kind, items)))

    /** 보낼 것 하나: 종류 + 파일 목록을 만들어 주는 함수. */
    data class Job(val kind: Kind, val items: suspend (Context) -> List<Item>)

    /**
     * 여러 종류를 차례로 보냄 ([커플룩 보내기]: 지금 배경 (사진 또는 동영상) + 음악). 하나가 실패하면 거기서 멈춤.
     * 종류마다 따로 연결하므로 받는 폰은 하나씩 받아 바로 틂 (사진·동영상 = 배경, 음악 = 재생).
     */
    fun sendAll(context: Context, address: String, jobs: List<Job>) {
        val app = context.applicationContext
        val target = address.trim()
        saveLastAddress(app, target)
        if (sending) {
            toast(app, "이미 보내는 중입니다")
            return
        }
        if (jobs.isEmpty()) return
        sending = true
        work.launch {
            val sent = mutableListOf<String>()
            val result = runCatching {
                for (job in jobs) {
                    val list = job.items(app)
                    if (list.isEmpty()) error("보낼 ${job.kind.label} 파일이 없습니다")
                    toast(app, "${job.kind.label} ${list.size}개를 $target 로 보내는 중…")
                    withContext(Dispatchers.IO) { sendBlocking(app, target, job.kind, list) }
                    sent += "${job.kind.label} ${list.size}${unit(job.kind)}"
                }
            }
            sending = false
            result.onSuccess { toast(app, "보냄: ${sent.joinToString(" · ")} → $target") }
                .onFailure {
                    Log.w(TAG, "보내기 실패", it)
                    val done = if (sent.isEmpty()) "" else " (보낸 것: ${sent.joinToString(" · ")})"
                    toast(app, "보내지 못했습니다: ${friendly(it)}$done")
                }
        }
    }

    private fun friendly(e: Throwable): String = when (e) {
        is java.net.ConnectException -> "상대 폰에 연결할 수 없음 (주소 · 자동 수신 켜짐 · Tailscale/와이파이 확인)"
        is java.net.SocketTimeoutException -> "응답 없음 (상대 폰 주소 · 네트워크 확인)"
        is java.net.UnknownHostException -> "주소가 잘못됨"
        else -> e.message ?: e.javaClass.simpleName
    }

    private fun sendBlocking(context: Context, address: String, kind: Kind, items: List<Item>) {
        // "주소" 또는 "주소:포트" (IPv6 주소처럼 ':' 가 여럿이면 포트 없이 주소 전체)
        val oneColon = address.count { it == ':' } == 1
        val host = if (oneColon) address.substringBefore(':') else address
        val port = (if (oneColon) address.substringAfter(':').toIntOrNull() else null) ?: PORT
        // 크기를 먼저 알아야 함: 모르면 앱 캐시에 복사해서 잼
        val tmp = File(context.cacheDir, "bg_send").apply { deleteRecursively(); mkdirs() }
        try {
            val sized = items.mapIndexed { i, item ->
                val size = sizeOf(context, item.uri)
                if (size >= 0) {
                    Triple(item, item.uri, size)
                } else {
                    val f = File(tmp, i.toString())
                    open(context, item.uri).use { input -> f.outputStream().use { o -> input.copyTo(o) } }
                    Triple(item, Uri.fromFile(f), f.length())
                }
            }
            Socket().use { s ->
                s.connect(InetSocketAddress(host, port), 10_000)
                s.soTimeout = 120_000
                val out = DataOutputStream(BufferedOutputStream(s.getOutputStream(), 64 * 1024))
                out.writeUTF(MAGIC)
                out.writeUTF(kind.wire)
                out.writeUTF(Build.MODEL.orEmpty())
                out.writeInt(sized.size)
                for ((item, uri, size) in sized) {
                    out.writeUTF(item.name)
                    out.writeLong(size)
                    open(context, uri).use { input -> copyExactly(input, out, size) }
                }
                out.flush()
                val reply = DataInputStream(s.getInputStream()).readUTF()
                if (reply != "OK") error(reply.removePrefix("ERR ").ifBlank { "상대 폰이 받지 않았습니다" })
            }
        } finally {
            tmp.deleteRecursively()
        }
    }

    internal fun open(context: Context, uri: Uri): InputStream =
        if (uri.scheme == "file") File(uri.path!!).inputStream() else context.contentResolver.openInputStream(uri)!!

    /** 파일 크기 (모르면 -1). */
    internal fun sizeOf(context: Context, uri: Uri): Long {
        if (uri.scheme == "file") return File(uri.path!!).takeIf { it.exists() }?.length() ?: -1
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
                if (it.moveToFirst() && !it.isNull(0)) return it.getLong(0)
            }
        }
        return runCatching { context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } }.getOrNull() ?: -1
    }

    /** 내용 그대로 [size] 바이트 (중간에 파일이 바뀌어 짧으면 오류). */
    private fun copyExactly(input: InputStream, out: java.io.OutputStream, size: Long) {
        val buf = ByteArray(64 * 1024)
        var left = size
        while (left > 0) {
            val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
            if (n < 0) error("파일을 끝까지 읽지 못했습니다")
            out.write(buf, 0, n)
            left -= n
        }
    }

    /** 보낼 때 쓸 이름: 표시 이름 + 확장자 (파일 종류로). */
    fun nameFor(context: Context, uri: Uri, display: String, fallbackExt: String): String {
        val ext = if (uri.scheme == "file") {
            uri.lastPathSegment?.substringAfterLast('.', "")?.ifBlank { null }
        } else {
            runCatching { MimeTypeMap.getSingleton().getExtensionFromMimeType(context.contentResolver.getType(uri)) }.getOrNull()
        } ?: fallbackExt
        // 이름에 확장자가 이미 (여러 번) 붙어 있어도 하나만: "빨강.jpg.jpg" → "빨강.jpg"
        var base = display.ifBlank { "file" }
        while (base.endsWith(".$ext", ignoreCase = true) && base.length > ext.length + 1) base = base.dropLast(ext.length + 1)
        return "$base.$ext"
    }

    // ───── 받은 배경을 갤러리에 저장 ([커플] → [커플룩 자동 받기] → [갤러리 저장] 스위치) ─────

    /** 갤러리(사진 앱)·음악 앱에 보일 폴더 이름: Pictures/…, Movies/…, Music/… */
    const val GALLERY_DIR = "CoupleLook"

    /** 마지막으로 받아 둔 것 (종류마다 다음에 같은 종류를 받으면 바뀜). [received] = 받은 때 (가장 늦은 파일 시각). */
    data class Inbox(val images: List<File>, val videos: List<File>, val music: List<File>, val received: Long) {
        fun of(kind: Kind) = when (kind) {
            Kind.Images -> images
            Kind.Video -> videos
            Kind.Music -> music
            Kind.Look -> emptyList()
        }
        val isEmpty get() = images.isEmpty() && videos.isEmpty() && music.isEmpty()
    }

    private fun mimeOf(f: File): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()).orEmpty()

    /** 받은 파일들 (보낸 순서대로). 사진·동영상 폴더는 한 종류만 들어 있음 (받을 때 기록, 기록이 없으면 확장자로). */
    fun inbox(context: Context): Inbox {
        fun files(dir: String) = File(context.filesDir, dir).walkTopDown().filter { it.isFile }
            .sortedBy { it.parentFile?.name?.toIntOrNull() ?: Int.MAX_VALUE }.toList()
        val media = files(INBOX)
        val music = files(MUSIC)
        val (images, videos) = when (Kind.of(prefs(context).getString("inbox_kind", "").orEmpty())) {
            Kind.Images -> media to emptyList()
            Kind.Video -> emptyList<File>() to media
            else -> media.filter { mimeOf(it).startsWith("image/") } to media.filter { mimeOf(it).startsWith("video/") }
        }
        val all = images + videos + music
        return Inbox(images, videos, music, all.maxOfOrNull { it.lastModified() } ?: 0L)
    }

    /** 같은 파일들인지 알아보는 표시 (개수 + 가장 늦은 파일 시각). */
    private fun signature(files: List<File>) = "${files.size}:${files.maxOfOrNull { it.lastModified() } ?: 0}"

    /** [files] 를 이미 갤러리에 저장했으면 true (같은 것을 두 번 저장하지 않게 창에서 표시). */
    fun isSaved(context: Context, kind: Kind, files: List<File>) =
        files.isNotEmpty() && prefs(context).getString("gallery_saved_${kind.wire}", null) == signature(files)

    /** 갤러리 저장은 Android 10 이상만 (저장소 권한 없이 공용 폴더에 쓸 수 있는 버전). */
    val canSaveToGallery get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    /** 저장하는 중이면 true (같은 때 두 번 저장하지 않게). */
    var saving by mutableStateOf(false)
        private set

    /**
     * 받은 [kinds] 를 폰의 공용 폴더로 복사 (원본 그대로): 사진 → Pictures/CoupleLook, 동영상 → Movies/CoupleLook,
     * 음악 → Music/CoupleLook. 갤러리·음악 앱에 바로 보임. 화면과 따로 끝까지 돌고 결과는 토스트로.
     * 같은 이름이 이미 있으면 시스템이 이름 뒤에 (1) 을 붙임.
     */
    fun saveToGallery(context: Context, kinds: List<Kind>) {
        val app = context.applicationContext
        if (saving || kinds.isEmpty() || !canSaveToGallery) return
        saving = true
        work.launch {
            val result = runCatching { withContext(Dispatchers.IO) { saveBlocking(app, kinds) } }
            saving = false
            result.onSuccess { done ->
                val ok = done.filter { it.second > 0 }.joinToString(" · ") { (k, n) -> "${k.label} $n" + unit(k) }
                val failed = done.sumOf { it.third }
                toast(
                    app,
                    (if (ok.isEmpty()) "저장하지 못했습니다" else "갤러리에 저장했습니다: $ok (폴더 $GALLERY_DIR)") +
                        (if (failed > 0) " · 실패 ${failed}개" else ""),
                )
            }.onFailure {
                Log.w(TAG, "갤러리 저장 실패", it)
                toast(app, "저장하지 못했습니다: ${it.message ?: it.javaClass.simpleName}")
            }
        }
    }

    private fun unit(kind: Kind) = when (kind) {
        Kind.Images -> "장"
        Kind.Video -> "개"
        Kind.Music -> "곡"
        Kind.Look -> "개"
    }

    /** (종류, 저장한 수, 실패한 수) 목록. 받기와 같은 자물쇠 → 저장하는 동안 새로 받아 파일이 바뀌지 않음. */
    @Synchronized
    private fun saveBlocking(context: Context, kinds: List<Kind>): List<Triple<Kind, Int, Int>> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
        val box = inbox(context)
        val cr = context.contentResolver
        return kinds.map { kind ->
            val files = box.of(kind)
            val (collection, dir, fallbackMime) = when (kind) {
                Kind.Images -> Triple(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), Environment.DIRECTORY_PICTURES, "image/jpeg")
                Kind.Video -> Triple(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), Environment.DIRECTORY_MOVIES, "video/mp4")
                Kind.Music -> Triple(MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), Environment.DIRECTORY_MUSIC, "audio/mpeg")
                Kind.Look -> return@map Triple(kind, 0, 0) // 시계 설정은 갤러리에 넣지 않음
            }
            var ok = 0
            files.forEach { f ->
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, f.name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(f).ifBlank { fallbackMime })
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "$dir/$GALLERY_DIR")
                    put(MediaStore.MediaColumns.IS_PENDING, 1) // 다 쓰기 전에는 갤러리에 안 보이게
                }
                val uri = runCatching { cr.insert(collection, values) }.getOrNull() ?: return@forEach
                val written = runCatching {
                    cr.openOutputStream(uri)!!.use { out -> f.inputStream().use { it.copyTo(out, 64 * 1024) } }
                    cr.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                }
                if (written.isSuccess) ok++ else {
                    Log.w(TAG, "갤러리 저장 실패: ${f.name}", written.exceptionOrNull())
                    runCatching { cr.delete(uri, null, null) }
                }
            }
            if (ok > 0 && ok == files.size) prefs(context).edit().putString("gallery_saved_${kind.wire}", signature(files)).apply()
            Log.i(TAG, "갤러리 저장: ${kind.label} $ok/${files.size} → $dir/$GALLERY_DIR")
            Triple(kind, ok, files.size - ok)
        }
    }

    // ───── 받기 (BgShareService 의 스레드에서) ─────

    /** 받은 것을 바로 틀 곳 (MainActivity 가 떠 있는 동안 등록). 없으면 [pending] 으로 두고 알림. */
    @Volatile
    var listener: ((Received) -> Unit)? = null

    private val main = Handler(Looper.getMainLooper())

    internal fun serve(context: Context, server: ServerSocket) {
        while (!server.isClosed) {
            val s = runCatching { server.accept() }.getOrNull() ?: continue
            Thread({ handle(context, s) }, "bg-share-recv").start()
        }
    }

    @Synchronized // 한 번에 하나씩 받음 (받는 폴더를 같이 씀)
    private fun handle(context: Context, s: Socket) {
        s.use { sock ->
            val remote = sock.inetAddress
            if (!isPrivate(remote)) {
                Log.w(TAG, "사설 주소가 아님 → 끊음: $remote")
                return
            }
            sock.soTimeout = 120_000
            val out = DataOutputStream(sock.getOutputStream())
            // 미리 등록한 보내는 쪽 주소에서 온 것만 받음
            val from = normalize(remote)
            // (수신 스레드라 화면 상태 대신 저장된 값을 바로 읽음)
            val registered = prefs(context).getString("allowed", "").orEmpty().lines().filter { it.isNotBlank() }
            if (from !in registered) {
                Log.w(TAG, "등록되지 않은 주소 → 거절: $from")
                runCatching { out.writeUTF("ERR 받는 폰에 이 폰의 주소($from)가 등록되어 있지 않습니다"); out.flush() }
                return
            }
            val stage = File(context.filesDir, "bg_recv_tmp").apply { deleteRecursively(); mkdirs() }
            try {
                val input = DataInputStream(BufferedInputStream(sock.getInputStream(), 64 * 1024))
                if (input.readUTF() != MAGIC) error("형식이 다름")
                val kind = Kind.of(input.readUTF()) ?: error("모르는 종류")
                val sender = input.readUTF().take(60).ifBlank { from }
                val n = input.readInt()
                if (n !in 1..MAX_FILES) error("파일 수가 잘못됨")
                val files = mutableListOf<File>()
                repeat(n) { i ->
                    val name = input.readUTF().replace(Regex("[\\\\/:*?\"<>|\n\r]"), "_").take(120).ifBlank { "file" }
                    val size = input.readLong()
                    if (size < 0 || size > stage.usableSpace - 200L * 1024 * 1024) error("저장 공간 부족")
                    val f = File(stage, "$i/$name").apply { parentFile?.mkdirs() }
                    f.outputStream().buffered(64 * 1024).use { o -> copyExactly(input, o, size) }
                    files += f
                }
                if (kind == Kind.Look) {
                    // 시계 설정: 받은 폴더에 두지 않고 바로 이 폰의 시계 설정에 씀
                    applyLook(context, sender, stage, files)
                    out.writeUTF("OK")
                    out.flush()
                    return
                }
                val placed = place(context, kind, stage, files)
                out.writeUTF("OK")
                out.flush()
                Log.i(TAG, "받음: ${kind.label} ${placed.size}개 ← $sender ($from)")
                afterReceived(context, kind, sender, placed)
            } catch (e: Exception) {
                Log.w(TAG, "받기 실패 ($remote)", e)
                stage.deleteRecursively()
                runCatching { out.writeUTF("ERR ${e.message ?: "받기 실패"}"); out.flush() }
            }
        }
    }

    /** 다 받은 파일 ([stage] 폴더 안의 [files]) 을 제자리로 옮김 (음악은 따로 둠: 그 파일을 바로 재생). 옮긴 파일들. */
    @Synchronized
    private fun place(context: Context, kind: Kind, stage: File, files: List<File>): List<File> {
        val dest = File(context.filesDir, if (kind == Kind.Music) MUSIC else INBOX)
        dest.deleteRecursively()
        if (!stage.renameTo(dest)) error("저장하지 못함")
        // 받은 사진·동영상 폴더에 지금 든 것이 사진인지 동영상인지 ([갤러리 저장] 이 씀)
        if (kind != Kind.Music) prefs(context).edit().putString("inbox_kind", kind.wire).apply()
        return files.map { File(dest, it.relativeTo(stage).path) }
    }

    /** 받은 뒤: 바로 틀기 (앱이 꺼져 있으면 알림) + [갤러리 저장] 이 켜져 있으면 사진 · 동영상을 갤러리에. */
    private fun afterReceived(context: Context, kind: Kind, sender: String, placed: List<File>) {
        deliver(context, Received(kind, sender, placed))
        // (받기와 같은 자물쇠 안이라 다음 것을 받기 전에 끝남)
        if (kind != Kind.Music && canSaveToGallery && prefs(context).getBoolean("gallery_auto", false)) {
            val r = runCatching { saveBlocking(context, listOf(kind)) }
            val saved = r.getOrNull()?.sumOf { it.second } ?: 0
            toast(
                context,
                if (saved > 0) "갤러리에 저장했습니다: ${kind.label} $saved${unit(kind)} (폴더 $GALLERY_DIR)"
                else "갤러리에 저장하지 못했습니다" + (r.exceptionOrNull()?.message?.let { ": $it" } ?: ""),
            )
        }
    }

    /**
     * 이메일로 받은 것 ([CoupleMailReceive]): [stage] 폴더 안의 [files] 를 IP 로 받은 것과 똑같이 처리.
     * IP 받기와 같은 자물쇠라 둘이 겹치지 않음.
     */
    @Synchronized
    fun acceptFiles(context: Context, kind: Kind, sender: String, stage: File, files: List<File>) {
        if (kind == Kind.Look) return applyLook(context, sender, stage, files)
        val placed = place(context, kind, stage, files)
        Log.i(TAG, "이메일로 받음: ${kind.label} ${placed.size}개 ← $sender")
        afterReceived(context, kind, sender, placed)
    }

    /** 받은 시계 설정 파일 → 이 폰의 시계 설정 ([ClockLook]). 화면이 떠 있으면 바로 바뀜, 아니면 다음에 앱을 열 때. */
    private fun applyLook(context: Context, sender: String, stage: File, files: List<File>) {
        try {
            if (!isLookUpdate(context)) {
                Log.i(TAG, "시계 설정 받음 ← $sender: [시계 설정 값 동반 업데이트] 꺼짐 → 바꾸지 않음")
                return
            }
            val n = ClockLook.applyFile(context, files.first())
            Log.i(TAG, "시계 설정 받음: ${n}개 ← $sender")
            toast(context, "$sender 에게서 시계 화면 설정을 받아 바꿨습니다")
        } finally {
            stage.deleteRecursively()
        }
    }

    // 앱이 떠 있지 않을 때 받은 것 (다음에 앱을 열면 틈). 프로세스가 살아 있는 동안만 기억하면 부족하므로 파일로도 남김.
    // 종류마다 따로 (이메일 한 통에 사진 + 음악이 함께 오면 둘 다 틀어야 함)
    private fun pendingFile(context: Context, kind: Kind) = File(context.filesDir, "bg_pending_${kind.wire}.txt")
    private fun legacyPendingFile(context: Context) = File(context.filesDir, "bg_pending.txt")

    private fun deliver(context: Context, r: Received) {
        main.post {
            val l = listener
            if (l != null) {
                l(r)
                toast(context, "${r.from} 에게서 ${r.kind.label} ${r.files.size}개를 받았습니다")
            } else {
                runCatching {
                    pendingFile(context, r.kind).writeText(
                        (listOf(r.kind.wire, r.from) + r.files.map { it.path }).joinToString("\n"),
                    )
                }
                notifyReceived(context, r)
            }
        }
    }

    /** 앱을 열 때: 앱이 꺼져 있는 동안 받은 것이 있으면 꺼내 줌 (한 번만). */
    fun takePending(context: Context): List<Received> {
        // 배경 (사진 · 동영상) 을 먼저, 음악을 나중에
        val all = listOf(legacyPendingFile(context)) + listOf(Kind.Images, Kind.Video, Kind.Music).map { pendingFile(context, it) }
        val list = all.mapNotNull { f ->
            if (!f.exists()) return@mapNotNull null
            val lines = runCatching { f.readLines() }.getOrDefault(emptyList())
            f.delete()
            val kind = Kind.of(lines.getOrNull(0).orEmpty()) ?: return@mapNotNull null
            val files = lines.drop(2).map(::File).filter { it.exists() }
            if (files.isEmpty()) null else Received(kind, lines.getOrNull(1).orEmpty(), files)
        }
        if (list.isNotEmpty()) context.getSystemService(NotificationManager::class.java)?.cancel(RECEIVED_ID)
        return list
    }

    private const val RECEIVED_CHANNEL = "bg_share_received"
    private const val RECEIVED_ID = 9312

    private fun notifyReceived(context: Context, r: Received) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(RECEIVED_CHANNEL, "받은 배경화면", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 61,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, RECEIVED_CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("배경화면을 받았습니다")
            .setContentText("${r.from} 에게서 ${r.kind.label} ${r.files.size}${unit(r.kind)} · 누르면 바로 틀기")
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        runCatching { nm.notify(RECEIVED_ID, n) }
    }

    private fun toast(context: Context, text: String) {
        CoupleNotice.show(context, text) // 앱이 떠 있으면 가운데 큰 창, 아니면 토스트
    }
}

/** 커플룩 자동 받기: 상시 알림을 띄운 채 [BgShare.PORT] 에서 기다림 (앱을 닫아도). */
class BgShareService : Service() {
    private var server: ServerSocket? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!BgShare.isEnabled(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val ok = runCatching {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
            )
        }.onFailure { Log.w("BgShare", "수신 서비스 시작 실패", it) }.isSuccess
        if (!ok) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (server == null) {
            runCatching {
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(BgShare.PORT))
                }
            }.onSuccess { ss ->
                server = ss
                Thread({ BgShare.serve(applicationContext, ss) }, "bg-share-server").start()
                Log.i("BgShare", "수신 대기: 포트 ${BgShare.PORT}")
            }.onFailure { Log.w("BgShare", "포트 ${BgShare.PORT} 를 열 수 없음", it) }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        runCatching { server?.close() }
        server = null
        super.onDestroy()
    }

    private fun notification(): android.app.Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "커플룩 자동 받기", NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) },
        )
        val open = PendingIntent.getActivity(
            this, 62,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("커플룩 자동 받기 대기 중")
            .setContentText("포트 ${BgShare.PORT} · 끄기: [커플] → [커플룩 자동 받기]")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setContentIntent(open)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "bg_share"
        private const val NOTIFICATION_ID = 9311
    }
}

// ───── 화면 ─────

/** [커플] → [커플룩 자동 받기] 창: 켜기/끄기 + 받을 (보내는 쪽) 주소 등록 + 상대에게 알려 줄 이 폰의 주소. */
@Composable
fun BgShareReceiveDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var on by remember { mutableStateOf(BgShare.isEnabled(context)) }
    // 받을 주소 기본값 = 커플의 ip주소 ([커플 등록] → [사용자와 커플의 ip주소 테스트] 의 커플 Tailscale 주소):
    // 받을 주소가 하나도 없으면 창을 열 때 바로 등록 (사용자가 [수정] · [삭제] 로 바꿀 수 있음)
    val coupleTailscale = remember { com.jwsft.couplelook.UserStore.load(context).coupleTailscale }
    remember {
        if (BgShare.allowed(context).isEmpty() && com.jwsft.couplelook.isIpv4(coupleTailscale)) BgShare.addAllowed(context, coupleTailscale)
    }
    val allowed = BgShare.allowedState ?: BgShare.allowed(context)
    var input by remember { mutableStateOf(if (coupleTailscale.isNotBlank() && coupleTailscale !in allowed) coupleTailscale else "") }
    var bad by remember { mutableStateOf(false) }
    val addresses by produceState(emptyList<String>()) { value = withContext(Dispatchers.IO) { BgShare.myAddresses() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        // 항목이 많아 가로 화면에서도 덜 스크롤하게 넓게 (커플 등록 창과 같은 너비)
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 600.dp),
        title = { Text("커플룩 자동 받기") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("자동 수신", modifier = Modifier.weight(1f))
                    Switch(checked = on, onCheckedChange = {
                        on = it
                        BgShare.setEnabled(context, it)
                    })
                }
                Text(
                    "켜 두면 앱을 닫아도, 아래에 등록한 주소에서 보낸 사진 슬라이드쇼 · 동영상 · 음악만 받아 바로 배경으로 틉니다 " +
                        "(상시 알림이 떠 있음). 등록하지 않은 주소에서 온 것은 받지 않습니다.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(vertical = 8.dp),
                )

                Text("받을 주소 (보내는 폰의 IP)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                if (allowed.isEmpty()) {
                    Text(
                        "등록된 주소가 없어 지금은 아무것도 받지 않습니다",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                allowed.forEach { ip ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            ip + if (ip == coupleTailscale) "  (커플의 ip주소)" else "",
                            modifier = Modifier.weight(1f),
                        )
                        // 수정: 아래 칸으로 옮겨 고친 뒤 [등록]
                        TextButton(onClick = {
                            BgShare.removeAllowed(context, ip)
                            input = ip
                            bad = false
                        }) { Text("수정") }
                        TextButton(onClick = { BgShare.removeAllowed(context, ip) }) { Text("삭제") }
                    }
                }
                // [커플 등록] 의 Tailscale 주소와 같은 칸: [___].[___].[___].[___] + [등록]
                val complete = com.jwsft.couplelook.isIpv4(input)
                IpBoxesField(
                    label = null,
                    value = input,
                    bad = bad || (input.isNotEmpty() && !complete && input.count { it == '.' } == 3 && input.split('.').all { it.isNotEmpty() }),
                    badText = "IP 주소 형식이 아닙니다: 네 칸 모두 0~255 (예: 100.101.102.103)",
                ) { input = it; bad = false }
                // [등록] 은 칸 아래 줄에 넓게 (칸 옆에 두면 세로 화면에서 네 칸이 좁아짐)
                OutlinedButton(
                    enabled = complete,
                    onClick = { if (BgShare.addAllowed(context, input)) input = "" else bad = true },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                ) { Text("등록") }
                Text(
                    if (coupleTailscale.isNotBlank()) {
                        "기본값: 커플의 ip주소 $coupleTailscale ([커플 등록] → [사용자와 커플의 ip주소 테스트]). [수정] 으로 고치거나 다른 주소를 더 등록할 수 있습니다."
                    } else {
                        "[커플 등록] → [사용자와 커플의 ip주소 테스트] 에 커플의 ip주소를 넣으면 여기에 기본값으로 등록됩니다."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Text(
                    "Tailscale 주소 (100.x.x.x) 는 바뀌지 않습니다. 같은 와이파이 주소 (192.168.x.x) 는 공유기가 바꿀 수 있습니다.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                )

                Text("상대에게 알려 줄 이 폰의 주소", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                if (addresses.isEmpty()) Text("네트워크 연결 없음", style = MaterialTheme.typography.bodySmall)
                addresses.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Text("포트 ${BgShare.PORT} (보낼 때 따로 넣지 않아도 됨)", style = MaterialTheme.typography.bodySmall)

                // 이메일로 받기 ([커플룩 보내기(이메일)] 로 온 메일을 15분마다 확인해 받음)
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                val mailOn = CoupleMailReceive.isOn(context)
                val mailMissing = remember { CoupleMailReceive.missing(context) }
                val me = remember { com.jwsft.couplelook.UserStore.load(context) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("이메일로 받기", modifier = Modifier.weight(1f))
                    Switch(checked = mailOn, onCheckedChange = { CoupleMailReceive.setOn(context, it) })
                }
                Text(
                    // 주소가 아직 없으면 괄호째 빼서 "메일함에서 · 커플이" 로 자연스럽게
                    "켜 두면 15분마다 (앱을 닫아도) 이 폰의 메일함" + (if (me.email.isNotBlank()) "(${me.email})" else "") +
                        "의 모든 폴더 (받은편지함 · 스팸함 등) 에서 커플" + (if (me.coupleEmail.isNotBlank()) "(${me.coupleEmail})" else "") +
                        "이 [커플룩 보내기(이메일)] 로 보낸 메일을 찾아, 첨부 사진 · 동영상 · 음악을 받아 바로 배경으로 틉니다. " +
                        "받은 메일은 읽음으로 표시합니다. 다른 주소에서 온 메일은 받지 않습니다." +
                        if (me.coupleSecret.isNotBlank()) " 커플 암호가 맞는 메일만 받습니다." else " ([커플 등록] 에 커플 암호를 두 폰에 똑같이 넣으면 더 안전)",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
                if (mailMissing.isNotEmpty()) {
                    Text(
                        "[커플] → [커플 등록] 에 필요: ${mailMissing.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("와이파이에서만 받기", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        // 늘 누를 수 있게 (꺼진 채 흐리게 두면 켜짐/꺼짐이 잘 안 보임). [이메일로 받기] 를 켜기 전에 미리 정해 둘 수 있음
                        checked = CoupleMailReceive.wifiOnly(context),
                        onCheckedChange = { CoupleMailReceive.setWifiOnly(context, it) },
                    )
                }
                Text(
                    "동영상 첨부는 수십 MB 일 수 있어, 켜 두면 15분 자동 확인은 모바일 데이터로는 받지 않습니다 " +
                        "([지금 확인] · [커플] → [커플룩 이메일 즉시 받기] 은 바로 받음).",
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    Text(
                        CoupleMailReceive.last(context).ifBlank { "아직 확인하지 않음" }.let { "마지막 확인: $it" },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(enabled = !CoupleMailReceive.checking && mailMissing.isEmpty(), onClick = { CoupleMailReceive.checkNow(context) }) {
                        Text(if (CoupleMailReceive.checking) "확인 중…" else "지금 확인")
                    }
                }

                // 시계 설정 값 동반 업데이트 On/Off (갤러리 저장 앞)
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("시계 설정 값 동반 업데이트", modifier = Modifier.weight(1f))
                    Switch(checked = BgShare.isLookUpdate(context), onCheckedChange = { BgShare.setLookUpdate(context, it) })
                }
                Text(
                    "켜 두면 커플이 사진 · 동영상 · 음악과 함께 보내온 시계 디자인 설정 값 (아나로그 · 디지탈 모드, 테마 · 애니메이션 · 글자 등) 으로 " +
                        "이 폰의 시계 화면도 함께 바꿉니다 (ip주소 · 이메일 모두). 끄면 배경 · 음악만 받고 시계 화면은 그대로 둡니다.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 2.dp),
                )

                // 맨 끝: 갤러리 저장 On/Off (예전 [커플] → [갤러리 저장] 창 대신)
                HorizontalDivider(Modifier.padding(vertical = 12.dp))
                val gallery = BgShare.isAutoGallery(context)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("갤러리 저장", modifier = Modifier.weight(1f))
                    Switch(
                        checked = gallery && BgShare.canSaveToGallery,
                        enabled = BgShare.canSaveToGallery,
                        onCheckedChange = { BgShare.setAutoGallery(context, it) },
                    )
                }
                Text(
                    if (BgShare.canSaveToGallery) {
                        "켜 두면 받은 사진은 Pictures/${BgShare.GALLERY_DIR}, 동영상은 Movies/${BgShare.GALLERY_DIR} 에 원본 그대로 저장합니다 " +
                            "(받을 때마다, 갤러리에 바로 보임). 켤 때 이미 받아 둔 것 중 저장하지 않은 사진 · 동영상도 저장. 음악은 저장하지 않습니다."
                    } else {
                        "Android 10 이상에서만 저장할 수 있습니다."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
    )
}

/** 전용 메뉴의 [보내기] 창: 상대 IP 주소를 넣고 보냄. [what]: "사진 12장" 처럼 보낼 것. */
@Composable
fun BgShareSendDialog(kind: BgShare.Kind, what: String, items: suspend (Context) -> List<BgShare.Item>, onDismiss: () -> Unit) =
    BgShareSendDialog(what, listOf(BgShare.Job(kind, items)), onDismiss)

/** [보내기] 창 (여러 종류): 전용 메뉴의 [보내기] 와 [커플] → [커플룩 보내기] 가 함께 씀. */
@Composable
fun BgShareSendDialog(what: String, jobs: List<BgShare.Job>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    // 기본값: 직전에 마지막으로 보낸 (명칭, 주소). 없으면 커플 이름과 커플의 ip주소 ([커플 등록])
    val user = remember { com.jwsft.couplelook.UserStore.load(context) }
    val lastAddress = remember { BgShare.lastAddress(context) }
    var address by remember { mutableStateOf(lastAddress.ifBlank { user.coupleTailscale }) }
    var name by remember {
        mutableStateOf(
            when {
                lastAddress.isBlank() -> user.coupleName
                BgShare.lastName(context).isNotBlank() -> BgShare.lastName(context)
                lastAddress == user.coupleTailscale -> user.coupleName // 명칭을 저장하기 전에 보낸 것
                else -> ""
            },
        )
    }
    val valid = address.trim().let { it.isNotEmpty() && !it.contains(' ') }
    AlertDialog(
        onDismissRequest = onDismiss,
        // 가로 화면에서도 명칭 · 주소가 한눈에 보이게 넓게 (커플 등록 창과 같은 너비)
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 600.dp),
        title = { Text("배경화면 전송") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    if (lastAddress.isNotBlank()) "기본값: 직전에 보낸 곳" else "기본값: 커플 (직전에 보낸 곳 없음)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("명칭") },
                    placeholder = { Text("예: 커플 이름") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("상대 IP 주소") },
                    placeholder = { Text("100.x.x.x 또는 192.168.x.x") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                Text("$what 을(를) 파일째 상대 폰으로 보냅니다. 상대 폰은 [커플] → [커플룩 자동 받기] 가 켜져 있고, 받을 주소에 이 폰의 주소가 등록되어 있어야 합니다.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = valid && !BgShare.sending, onClick = {
                BgShare.saveLastName(context, name.trim())
                onDismiss()
                BgShare.sendAll(context, address, jobs)
            }) { Text("보내기") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

/** 구글 플레이 스토어의 TailScale (VPN 앱) 설치 주소. */
const val TAILSCALE_PLAY_URL = "https://play.google.com/store/apps/details?id=com.tailscale.ipn"

/**
 * [커플] → [TailScale 설치] 안내 창. [설치] = 구글 플레이 스토어의 TailScale 로, [취소] = 닫고 그 직전 상태로.
 */
@Composable
fun TailscaleInstallDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        // 가로 화면에서 좁아 몇 줄밖에 안 보이던 것 → 넓게
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 640.dp),
        title = { Text("TailScale 설치") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "[TailScale]은, 같은 Wifi 공유기에 연결되어 있는 사용자들끼리는 필요하지 않습니다. " +
                        "그렇지 않은 경우에만 필요한 VPN전문 앱입니다. 이 커플룩 앱은, 부득이 한 경우 이메일 또는 TailScale을 경유하여 " +
                        "바탕화면 파일들을 송수신합니다.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(10.dp))
                listOf(
                    "필요한 경우1 : 송신자와 수신자가 각각 다른 공유기에 연결",
                    "필요한 경우2 : 한 사람은 공유기, 다른 사람은 데이타 네트워크",
                    "필요한 경우3 : 둘 다 데이타 네트워크 (통신사 무관)",
                    "필요 없는 경우 : 송신자와 수신자가 둘 다 동시에 같은 공유기에 연결",
                ).forEach { Text("· $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) }
                Spacer(Modifier.height(10.dp))
                Text(
                    "만약 TailScale을 설치하였으면, 송신자와 수신자가 모두 같은 ID를 사용하여 TailScale에 로그인하여야 합니다.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "'설치'버튼을 누르면,[구글 플레이 스토어 / TailScale] 으로 연결됩니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(TAILSCALE_PLAY_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent) }
                    .onFailure { CoupleNotice.show(context, "구글 플레이 스토어를 열 수 없습니다") }
            }) { Text("설치") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}
