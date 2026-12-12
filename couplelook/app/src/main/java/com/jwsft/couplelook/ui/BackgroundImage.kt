package com.jwsft.couplelook.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.jwsft.couplelook.R
import java.io.File
import kotlin.math.max

/** 슬라이드쇼: 사진 한 장이 보이는 시간 (초) 고르는 목록. */
val SLIDE_SECONDS = listOf(1, 3, 5, 10, 15, 20, 30, 60, 90, 120, 180, 300, 600, 900, 1800)

/** 전환 간격 글자: 1초 · 30초 · 1분 · 1분 30초 · 30분. */
@Composable
fun slideSecondsText(s: Int): String = when {
    s < 60 -> stringResource(R.string.ss_seconds, s)
    s % 60 == 0 -> stringResource(R.string.ss_minutes, s / 60)
    else -> stringResource(R.string.ss_minutes, s / 60) + " " + stringResource(R.string.ss_seconds, s % 60)
}

/** 슬라이드쇼: 사진이 바뀔 때 전환 효과가 이어지는 시간 (밀리초). 1초 간격이면 그 절반. */
private const val SLIDE_TRANSITION_MS = 1_000

/** 슬라이드쇼 전용 상세 메뉴 ↔ 슬라이드쇼 사이의 상태 (멈춤 · 이동 요청 · 장수). */
object SlideshowUi {
    /** 슬라이드쇼 사진 장수 (2장 이상이면 전용 메뉴). */
    var count by mutableIntStateOf(0)
    /** 일시멈춤 (앱을 다시 켜면 재생). */
    var paused by mutableStateOf(false)
    internal var jumpTarget = -1
    internal var jumpSeq by mutableIntStateOf(0)
    /** 앱을 나가면서 (뒤집기 · 홈 버튼 등) 멈춘 경우: 앱으로 돌아오면 다시 재생. */
    private var pausedByApp = false

    /** 앱이 화면에서 사라질 때: 동영상 배경처럼 슬라이드쇼도 멈춤 (넘어가던 사진이 그대로). */
    fun onAppHidden() {
        if (count > 1 && !paused) {
            paused = true
            pausedByApp = true
        }
    }

    /** 앱으로 돌아왔을 때: 앱을 나가면서 멈춘 것만 다시 재생 (직접 멈춘 것은 그대로). */
    fun onAppShown() {
        if (pausedByApp) paused = false
        pausedByApp = false
    }

    /** [i] 번째 사진으로 바로 이동 (그 사진부터 다시 시간을 셈). */
    fun jump(i: Int) {
        jumpTarget = i
        jumpSeq++
    }
}

/** 블라인드 효과의 띠 개수, 모자이크 효과의 가로·세로 칸 수. */
private const val BLIND_STRIPS = 10
private const val MOSAIC_GRID = 10

/** 슬라이드쇼 화면 전환 효과 ([배경 ▾] → 이미지 → 전환 효과). */
enum class SlideEffect(@StringRes val label: Int) {
    SlideH(R.string.effect_slide_h),     // 좌우 스크롤: 지금 사진이 왼쪽으로 밀려나고 새 사진이 오른쪽에서
    SlideV(R.string.effect_slide_v),     // 상하 스크롤: 위로 밀려나고 아래에서
    Fade(R.string.effect_fade),          // 페이드: 새 사진이 서서히 나타남
    Wipe(R.string.effect_wipe),          // 와이프: 왼쪽부터 새 사진으로 닦아 냄
    Cover(R.string.effect_cover),        // 덮기: 지금 사진은 그대로, 새 사진이 오른쪽에서 미끄러져 덮음
    Split(R.string.effect_split),        // 가운데서 열기: 가운데 세로줄부터 좌우로 열림
    Box(R.string.effect_box),            // 박스: 가운데 작은 상자가 화면 전체로 커짐
    Zoom(R.string.effect_zoom),          // 확대: 새 사진이 작게 나타나 커지며 선명해짐
    BlindsH(R.string.effect_blinds_h),   // 가로 블라인드: 가로 띠들이 위에서 아래로 동시에 열림
    BlindsV(R.string.effect_blinds_v),   // 세로 블라인드: 세로 띠들이 왼쪽에서 오른쪽으로 동시에 열림
    Mosaic(R.string.effect_mosaic),      // 모자이크: 작은 칸들이 무작위 순서로 바뀜
    Random(R.string.effect_random),      // 무작위: 바뀔 때마다 위 효과 중 하나
}

/**
 * 배경 사진 저장소.
 * 고른 사진들을 화면에 충분한 크기(긴 변 2560px)로 줄여 앱 내부 저장소에 복사해 둔다.
 * 그래서 원본 사진을 지우거나 옮겨도 배경은 그대로 유지된다.
 */
object BackgroundStore {
    private const val MAX_SIDE = 2560
    private const val NAMES_FILE = "names.txt"

    private fun dir(context: Context) = File(context.filesDir, "backgrounds")
    private fun legacyFile(context: Context) = File(context.filesDir, "background.jpg") // 예전 1장짜리

    /**
     * 사진들을 복사해 저장하고 저장된 장수를 돌려준다.
     * 새 사진을 다른 폴더에 다 저장한 뒤에 바꿔치기하므로, 실패해도 기존 배경은 남는다.
     */
    suspend fun saveAll(context: Context, uris: List<Uri>): Int = withContext(Dispatchers.IO) {
        val tmp = File(context.filesDir, "backgrounds_new").apply {
            deleteRecursively()
            mkdirs()
        }
        var saved = 0
        val names = mutableListOf<String>()
        uris.forEach { uri ->
            runCatching {
                val bitmap = decodeScaled(context, uri) ?: return@runCatching
                File(tmp, "%03d.jpg".format(saved)).outputStream().use {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)
                }
                bitmap.recycle()
                names += queryDisplayName(context, uri).replace('\n', ' ')
                saved++
            }
        }
        if (saved > 0) {
            // 복사본 이름은 000.jpg… 이므로 원본 파일 이름을 따로 기록 (메뉴에 표시)
            runCatching { File(tmp, NAMES_FILE).writeText(names.joinToString("\n")) }
            clear(context)
            tmp.renameTo(dir(context))
        } else {
            tmp.deleteRecursively()
        }
        saved
    }

    fun clear(context: Context) {
        dir(context).deleteRecursively()
        legacyFile(context).delete()
    }

    /**
     * 저장해 둔 슬라이드 목록 폴더 [src] 의 사진(jpg) · 이름 기록을 지금 배경으로 복사 ([SlideListStore.apply]).
     * [saveAll] 처럼 다른 폴더에 다 복사한 뒤 바꿔치기하므로, 실패해도 기존 배경은 남는다. 복사한 장수를 돌려줌.
     */
    suspend fun restoreFrom(context: Context, src: File): Int = withContext(Dispatchers.IO) {
        val jpgs = src.listFiles { f -> f.extension == "jpg" }?.sortedBy { it.name }.orEmpty()
        if (jpgs.isEmpty()) return@withContext 0
        val tmp = File(context.filesDir, "backgrounds_new").apply {
            deleteRecursively()
            mkdirs()
        }
        val ok = runCatching {
            jpgs.forEachIndexed { i, f -> f.copyTo(File(tmp, "%03d.jpg".format(i)), overwrite = true) }
            File(src, NAMES_FILE).takeIf { it.exists() }?.copyTo(File(tmp, NAMES_FILE), overwrite = true)
        }.isSuccess
        if (!ok) {
            tmp.deleteRecursively()
            return@withContext 0
        }
        clear(context)
        tmp.renameTo(dir(context))
        jpgs.size
    }

    /** 저장된 사진 파일들 (이름순). */
    suspend fun files(context: Context): List<File> = withContext(Dispatchers.IO) {
        val list = dir(context).listFiles { f -> f.extension == "jpg" }?.sortedBy { it.name }.orEmpty()
        list.ifEmpty { listOfNotNull(legacyFile(context).takeIf { it.exists() }) }
    }

    /** 저장된 사진들의 원본 파일 이름 (사진 순서대로). 기록이 없으면 빈 목록. */
    suspend fun names(context: Context): List<String> = withContext(Dispatchers.IO) {
        runCatching { File(dir(context), NAMES_FILE).readLines() }.getOrDefault(emptyList())
    }

    /** 슬라이드쇼에서 지금 보이는 사진 번호 (메뉴에 파일 이름 표시용). */
    var shownIndex by mutableIntStateOf(0)

    suspend fun load(file: File): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }.getOrNull()
    }

    private fun decodeScaled(context: Context, uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // ImageDecoder 는 사진의 회전 정보(EXIF)를 자동 반영
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE // JPEG 저장을 위해 소프트웨어 비트맵
                val longest = max(info.size.width, info.size.height)
                if (longest > MAX_SIDE) {
                    val scale = MAX_SIDE.toFloat() / longest
                    decoder.setTargetSize(
                        (info.size.width * scale).toInt(),
                        (info.size.height * scale).toInt(),
                    )
                }
            }
        }
        // Android 8.x: 크기만 줄여서 디코드
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }
}

/**
 * 배경: 사진 1장이면 고정, 여러 장이면 3초 간격 슬라이드쇼 (1초 동안 [effect] 로 전환).
 * 사진은 화면 밖으로 잘리지 않게 전체를 보여줌 (비율 유지, 남는 위아래·좌우는 검은색).
 * 메모리를 아끼려고 지금 사진과 다음 사진만 불러 둔다.
 * [version] 이 바뀌면 (새 사진을 고르면) 처음부터 다시 불러온다.
 */
@Composable
fun BackgroundSlideshow(
    version: Long,
    repeat: Boolean,
    effect: SlideEffect = SlideEffect.Fade,
    seconds: Int = 3,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val files by produceState(emptyList<File>(), version) {
        value = if (version == 0L) emptyList() else BackgroundStore.files(context)
    }
    var current by remember(files) { mutableStateOf<ImageBitmap?>(null) }
    // 지금 보이는 사진 번호: 반복 설정을 바꿔도 처음으로 돌아가지 않고 이어서 진행
    var index by remember(files) { mutableIntStateOf(0) }
    LaunchedEffect(files, index) { BackgroundStore.shownIndex = index }
    var handledJump by remember(files) { mutableIntStateOf(SlideshowUi.jumpSeq) }
    DisposableEffect(files) {
        SlideshowUi.count = files.size
        SlideshowUi.paused = false
        onDispose { SlideshowUi.count = 0 }
    }
    val intervalMs = seconds * 1000L

    LaunchedEffect(files, repeat, intervalMs, SlideshowUi.paused, SlideshowUi.jumpSeq) {
        if (files.isEmpty()) return@LaunchedEffect
        // 전용 메뉴의 전진·후진·순서 슬라이더: 그 사진으로 바로 (전환 효과와 함께)
        if (SlideshowUi.jumpSeq != handledJump) {
            handledJump = SlideshowUi.jumpSeq
            val target = SlideshowUi.jumpTarget
            if (target in files.indices && target != index) {
                BackgroundStore.load(files[target])?.let { current = it }
                index = target
            }
        }
        if (current == null) current = BackgroundStore.load(files[index])
        if (files.size == 1 || SlideshowUi.paused) return@LaunchedEffect
        while (true) {
            val last = index == files.lastIndex
            if (last && !repeat) return@LaunchedEffect // 반복 끔: 마지막 사진에서 멈춤
            val shownAt = SystemClock.elapsedRealtime()
            val nextIndex = (index + 1) % files.size
            val next = BackgroundStore.load(files[nextIndex]) // 보여주는 동안 다음 사진 미리 불러오기
            delay((intervalMs - (SystemClock.elapsedRealtime() - shownAt)).coerceAtLeast(0))
            if (next != null) current = next
            index = nextIndex
            Log.d("ClockSlideshow", "slide ${index + 1}/${files.size} repeat=$repeat")
        }
    }

    SlideTransition(current, effect, modifier, transitionMs = minOf(SLIDE_TRANSITION_MS.toLong(), intervalMs / 2).toInt())
}

/**
 * [image] 가 바뀌면 이전 사진에서 새 사진으로 [effect] 효과로 넘어간다.
 * 두 사진 모두 검은 바탕 위에 비율 유지로 전체를 그림 (새 사진의 빈 곳으로 이전 사진이 비치지 않게).
 */
@Composable
private fun SlideTransition(image: ImageBitmap?, effect: SlideEffect, modifier: Modifier, transitionMs: Int = SLIDE_TRANSITION_MS) {
    val latestEffect by rememberUpdatedState(effect)
    var shown by remember { mutableStateOf<ImageBitmap?>(null) }
    var previous by remember { mutableStateOf<ImageBitmap?>(null) }
    var active by remember { mutableStateOf(SlideEffect.Fade) }
    var mosaicOrder by remember { mutableStateOf(IntArray(0)) } // 칸 번호 → 바뀌는 순서
    val progress = remember { Animatable(1f) }

    LaunchedEffect(image) {
        if (image === shown) return@LaunchedEffect
        val old = shown
        shown = image
        if (old == null || image == null) { // 처음 사진 (또는 사진 없음): 효과 없이
            previous = null
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        active = latestEffect.let { e ->
            if (e == SlideEffect.Random) SlideEffect.entries.filter { it != SlideEffect.Random }.random() else e
        }
        if (active == SlideEffect.Mosaic) {
            val ranks = (0 until MOSAIC_GRID * MOSAIC_GRID).shuffled()
            mosaicOrder = IntArray(ranks.size).also { arr -> ranks.forEachIndexed { rank, cell -> arr[cell] = rank } }
        }
        previous = old
        progress.snapTo(0f)
        progress.animateTo(1f, tween(transitionMs, easing = FastOutSlowInEasing))
        previous = null
    }

    Box(modifier.clipToBounds()) {
        val prev = previous
        val transitioning = prev != null
        val e = active
        if (prev != null) {
            SlideImage(
                prev,
                Modifier.fillMaxSize().graphicsLayer {
                    val p = progress.value
                    when (e) {
                        SlideEffect.SlideH -> translationX = -size.width * p
                        SlideEffect.SlideV -> translationY = -size.height * p
                        else -> Unit // 나머지는 이전 사진은 그대로 두고 새 사진이 덮음
                    }
                },
            )
        }
        shown?.let { img ->
            SlideImage(
                img,
                if (!transitioning) Modifier.fillMaxSize() else Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = progress.value
                        when (e) {
                            SlideEffect.SlideH, SlideEffect.Cover -> translationX = size.width * (1f - p)
                            SlideEffect.SlideV -> translationY = size.height * (1f - p)
                            SlideEffect.Fade -> alpha = p
                            SlideEffect.Zoom -> {
                                val sc = 0.3f + 0.7f * p
                                scaleX = sc
                                scaleY = sc
                                alpha = p
                            }
                            else -> Unit
                        }
                    }
                    .drawWithContent {
                        val p = progress.value
                        val w = size.width
                        val h = size.height
                        val path = Path()
                        when (e) {
                            SlideEffect.Wipe -> path.addRect(Rect(0f, 0f, w * p, h))
                            SlideEffect.Split -> path.addRect(Rect(w / 2 * (1 - p), 0f, w / 2 * (1 + p), h))
                            SlideEffect.Box -> path.addRect(Rect(w / 2 * (1 - p), h / 2 * (1 - p), w / 2 * (1 + p), h / 2 * (1 + p)))
                            SlideEffect.BlindsH -> {
                                val sh = h / BLIND_STRIPS
                                for (i in 0 until BLIND_STRIPS) path.addRect(Rect(0f, i * sh, w, i * sh + sh * p))
                            }
                            SlideEffect.BlindsV -> {
                                val sw = w / BLIND_STRIPS
                                for (i in 0 until BLIND_STRIPS) path.addRect(Rect(i * sw, 0f, i * sw + sw * p, h))
                            }
                            SlideEffect.Mosaic -> {
                                val cw = w / MOSAIC_GRID
                                val ch = h / MOSAIC_GRID
                                val shownCells = (p * MOSAIC_GRID * MOSAIC_GRID).toInt()
                                for (cell in mosaicOrder.indices) {
                                    if (mosaicOrder[cell] < shownCells) {
                                        val cx = (cell % MOSAIC_GRID) * cw
                                        val cy = (cell / MOSAIC_GRID) * ch
                                        path.addRect(Rect(cx, cy, cx + cw + 0.5f, cy + ch + 0.5f))
                                    }
                                }
                            }
                            else -> { // 자르지 않는 효과 (이동·페이드·확대)
                                drawContent()
                                return@drawWithContent
                            }
                        }
                        clipPath(path) { this@drawWithContent.drawContent() }
                    },
            )
        }
    }
}

/** 사진 한 장: 검은 바탕 위에 비율 유지로 전체가 보이게 (화면 밖으로 잘리지 않음). */
@Composable
private fun SlideImage(image: ImageBitmap, modifier: Modifier) {
    Box(modifier.background(Color.Black)) {
        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
