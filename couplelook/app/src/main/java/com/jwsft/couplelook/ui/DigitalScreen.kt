package com.jwsft.couplelook.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import android.os.SystemClock
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.wrapContentSize
import com.jwsft.couplelook.R
import java.time.LocalDate
import java.time.LocalTime
import androidx.compose.foundation.layout.Column
import java.time.format.DateTimeFormatter

/** 화면 표시 방식. 순서 = 저장값(ordinal). */
enum class DisplayMode(@StringRes val label: Int) {
    Analog(R.string.mode_analog),     // 아날로그만
    Hybrid(R.string.mode_hybrid),     // 하이브리드: 아날로그 + 시계판 안 요일/날짜
    Digital(R.string.mode_digital),   // 디지털: 화면 전체에 큰 HH:MM:SS
}

/** 디지털 글자색. 순서 = 저장값(ordinal). */
enum class DigitalColor(@StringRes val label: Int, val brush: Brush) {
    White(R.string.color_white, SolidColor(Color(0xFFFFFFFF))),
    Red(R.string.color_red, SolidColor(Color(0xFFFF1744))),
    Orange(R.string.color_orange, SolidColor(Color(0xFFFF9100))),
    Yellow(R.string.color_yellow, SolidColor(Color(0xFFFFEA00))),
    Green(R.string.color_green, SolidColor(Color(0xFF00E676))),
    Cyan(R.string.color_cyan, SolidColor(Color(0xFF00E5FF))),
    Blue(R.string.color_blue, SolidColor(Color(0xFF448AFF))),
    Purple(R.string.color_purple, SolidColor(Color(0xFFB388FF))),
    Pink(R.string.color_pink, SolidColor(Color(0xFFFF80AB))),
    Rainbow(
        R.string.color_rainbow,
        Brush.horizontalGradient(List(7) { Color.hsv(it / 6f * 300f, 0.85f, 0.95f) }),
    ),
}

/** 디지털 글자 스크롤 방향. 순서 = 저장값(ordinal). */
enum class DigitalScroll(@StringRes val label: Int) {
    Off(R.string.scroll_off),
    // 모든 방향이 핑퐁 (디지털: 화면 밖으로 사라졌다가 / 시계판: 가로 화면 좌우·세로 화면 상하는 벽에 닿는 순간). ← → ↑ ↓ 는 그 방향으로 먼저 출발
    Left(R.string.scroll_left),   // ← 왼쪽으로 출발, 왼쪽 밖까지 가면 되돌아 오른쪽 밖까지, 반복
    Right(R.string.scroll_right), // → 오른쪽으로 출발, 핑퐁
    Both(R.string.scroll_both),   // ↔ 왼쪽으로 빠져나갔다가 같은 길로 되돌아옴, 반복
    Up(R.string.scroll_up),       // ↑ 위로 출발, 핑퐁
    Down(R.string.scroll_down),   // ↓ 아래로 출발, 핑퐁
    VBoth(R.string.scroll_vboth), // ↕ 상하 핑퐁, 가던 방향 그대로 (↔ 의 상하판)
    // 흔들기 (메뉴에서는 구분선 아래). 메뉴 항목으로만 씀 → 누르면 켜고 끔 (스크롤 방향·서로 함께 쓸 수 있음).
    // digitalScroll 값으로는 저장하지 않음.
    Tilt(R.string.scroll_tilt),     // 흔들기(상하): 가로 중간선을 축으로 앞뒤로 흔듦 (위·아래가 서로 반대로) → ClockSettings.digitalTilt
    TiltH(R.string.scroll_tilt_h),  // 흔들기(좌우): 세로 중간선을 축으로 흔듦 (왼쪽·오른쪽이 서로 반대로) → ClockSettings.digitalTiltH
}

/** 디지털 날짜·요일 줄 위치. 순서 = 저장값(ordinal). */
enum class DigitalDate(@StringRes val label: Int) {
    Off(R.string.date_off),
    Top(R.string.date_top),       // 날짜(상): 시각 위
    Bottom(R.string.date_bottom), // 날짜(하): 시각 아래
}

/**
 * 디지털 글자 크기 ([글자 ▾] → 크기). 순서 = 저장값(ordinal) → 새 항목은 끝에 추가할 것.
 * [scale]: 화면에 꽉 차는 크기 대비 비율.
 */
enum class DigitalTextSize(@StringRes val label: Int, val scale: Float) {
    Large(R.string.digital_size_large, 1f),   // 큰 글자: 화면에 꽉 차게 (예전 그대로)
    Small(R.string.digital_size_small, 0.6f), // 작은 글자
}

/** 날짜 줄 글자 크기 = 시분초 글자의 이 비율. */
private const val DATE_RATIO = 0.5f

private val dateFormatter = DateTimeFormatter.ofPattern("M월 d일 EEEE")

/** 날짜 줄이 가장 넓은 경우 (크기 계산용). */
private const val DATE_PROBE = "12월 30일 수요일"

/** 화면을 한 번 가로지르는 데 걸리는 시간 (밀리초). 작을수록 빠름. */
private const val SCROLL_PASS_MS = 12_000

/** 흔들기: 한 번 (앞으로 인사 → 바로 섬 → 뒤로 눕기 → 바로 섬) 에 걸리는 시간. */
private const val TILT_CYCLE_MS = 6_000L

/** 흔들기: 가장 많이 기울어지는 각도 (도). 90 이면 완전히 누움. */
private const val TILT_MAX_DEG = 65f

/**
 * [스크롤 ▾] → 3차원 높이: 앞뒤로 눕힐 때 3차원 글자(시계판) 두께. 순서 = 저장값(ordinal) → 새 항목은 끝에 추가할 것.
 * [ratio]: 두께 = 글자(시계판) 높이의 이 비율. 높음 = 처음 만든 두께 그대로 (기본값).
 */
enum class TiltDepth(@StringRes val label: Int, val ratio: Float) {
    High(R.string.tilt_depth_high, 0.18f),
    Medium(R.string.tilt_depth_medium, 0.11f),
    Low(R.string.tilt_depth_low, 0.05f),
}

/** 두께를 만드는 겹 수 (많을수록 옆면이 매끈, 대신 그리는 양이 늘어남). */
private const val TILT_LAYERS = 12

/** 옆면(두께) 색: 글자색을 검정 쪽으로 60% 어둡게 (투명한 곳은 그대로). */
private val TILT_SIDE_TINT = androidx.compose.ui.graphics.ColorFilter.tint(
    Color.Black.copy(alpha = 0.6f), androidx.compose.ui.graphics.BlendMode.SrcAtop,
)

private val hmsFormatter = DateTimeFormatter.ofPattern("HH:mm:ss") // 24시간제

/**
 * 디지털: 화면 가운데에 큰 "AM 13:05:09".
 * AM/PM 은 24시간제여도 항상 앞에 약간 작게 표시.
 * 글자 크기는 화면 너비(가로 모드에서는 높이도)에 맞춰 자동 결정.
 */
@Composable
fun BigDigitalClock(
    time: LocalTime,
    color: DigitalColor,
    /** 날짜·요일 줄 글자색 (날짜를 켰을 때). */
    dateColor: DigitalColor = color,
    bold: Boolean,
    neon: Boolean,
    scroll: DigitalScroll,
    /** 흔들기(상하) (스크롤 방향과 함께 쓸 수 있음: 움직이면서 인사). */
    tilt: Boolean = false,
    /** 흔들기(좌우). */
    tiltH: Boolean = false,
    /** 3차원 높이 (눕힐 때 글자 두께). */
    tiltDepth: TiltDepth = TiltDepth.High,
    powerMode: PowerMode = PowerMode.Advanced,
    modifier: Modifier = Modifier,
    /** 오늘 날짜 (날짜 줄에 표시). */
    date: LocalDate = LocalDate.now(),
    /** 날짜·요일 줄: 끔 / 시각 위 / 시각 아래. */
    datePosition: DigitalDate = DigitalDate.Off,
    /** 글자 크기: 큰 글자 = 화면에 꽉 차게, 작은 글자 = 그보다 작게. */
    textSize: DigitalTextSize = DigitalTextSize.Large,
    /** 글자(시각·날짜)를 끌었다 놓았을 때 새 스크롤 방향. */
    onScrollChange: (DigitalScroll) -> Unit = {},
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val baseStyle = MaterialTheme.typography.displayLarge.copy(
        brush = color.brush,
        // 굵게 켜면 Bold. 글자 폭이 넓어지므로 크기는 아래에서 다시 재서 맞춤
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        fontFeatureSettings = "tnum", // 숫자 폭 고정: 초가 바뀌어도 글자가 흔들리지 않음
    )
    fun text(amPm: String, hms: String, timeSize: TextUnit) = buildAnnotatedString {
        withStyle(SpanStyle(fontSize = timeSize * AM_PM_RATIO)) { append("$amPm ") }
        append(hms)
    }

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // 가장 넓은 경우("AM 00:00:00")를 기준 크기로 한 번 재서, 화면 너비에 꽉 차게 확대
        val maxW = constraints.maxWidth.toFloat()
        val maxH = constraints.maxHeight.toFloat()
        // 날짜 줄을 켜면 그 높이(시분초의 절반)까지 합쳐서 화면에 들어가게
        val showDate = datePosition != DigitalDate.Off
        val timeSize = remember(maxW, maxH, baseStyle, showDate, textSize) {
            val base = 100.sp
            val probe = measurer.measure(
                text("AM", "00:00:00", base),
                style = baseStyle.copy(fontSize = base, lineHeight = base),
                softWrap = false,
            )
            var width = probe.size.width
            var height = probe.size.height
            if (showDate) {
                val dateBase = base * DATE_RATIO
                val dateProbe = measurer.measure(
                    DATE_PROBE,
                    style = baseStyle.copy(fontSize = dateBase, lineHeight = dateBase),
                    softWrap = false,
                )
                width = maxOf(width, dateProbe.size.width)
                height += dateProbe.size.height
            }
            val scale = minOf(
                maxW * 0.97f / width,
                maxH * 0.9f / height,
            ) * textSize.scale
            with(density) { (base.toPx() * scale).toSp() }
        }
        val amPm = if (time.hour < 12) "AM" else "PM"
        val content = text(amPm, time.format(hmsFormatter), timeSize)
        val style = baseStyle.copy(fontSize = timeSize, lineHeight = timeSize)

        @Composable
        fun line(text: AnnotatedString, lineStyle: TextStyle, brush: Brush) {
            if (neon) {
                // 전원 절약 모드: 흐림(블러) 없는 가벼운 네온
                NeonText(text, lineStyle, brush, bold, glow = powerMode == PowerMode.Advanced)
            } else {
                Text(text = text, style = lineStyle, maxLines = 1, softWrap = false)
            }
        }

        // 날짜·요일 줄: 시분초의 절반 크기, 날짜색으로. 굵기·네온은 시각과 같게
        val dateSize = timeSize * DATE_RATIO
        val dateStyle = baseStyle.copy(brush = dateColor.brush, fontSize = dateSize, lineHeight = dateSize)
        val dateLine = AnnotatedString(date.format(dateFormatter))

        val clockText: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (datePosition == DigitalDate.Top) line(dateLine, dateStyle, dateColor.brush)
                line(content, style, color.brush)
                if (datePosition == DigitalDate.Bottom) line(dateLine, dateStyle, dateColor.brush)
            }
        }

        ScrollingContent(
            scroll = scroll,
            tilt = tilt,
            tiltH = tiltH,
            powerMode = powerMode,
            onScrollChange = onScrollChange,
            tiltDepth = tiltDepth,
            description = content.text + if (showDate) " " + dateLine.text else "",
            modifier = Modifier.fillMaxSize(),
        ) {
            clockText()
        }
    }
}

/**
 * 네온사인: 글자를 유리관처럼 외곽선으로 그리고
 * [넓은 빛 번짐] + [좁은 빛 번짐] + [색 유리관] + [관 가운데 흰 심지] 를 겹친다.
 * (빛 번짐 blur 는 Android 12 이상에서 보임. 그 아래 버전은 번짐 없이 관만 보임)
 */
@Composable
private fun NeonText(
    content: AnnotatedString,
    style: TextStyle,
    brush: Brush,
    bold: Boolean,
    /** false = 전원 절약: 흐림(블러) 대신 옅은 굵은 테두리 1겹으로 빛 표현. */
    glow: Boolean = true,
) {
    val density = LocalDensity.current
    val sizePx = with(density) { style.fontSize.toPx() }
    val tube = sizePx * if (bold) 0.055f else 0.035f // 관 굵기
    val wideGlow = with(density) { (sizePx * 0.12f).toDp() }
    val nearGlow = with(density) { (sizePx * 0.04f).toDp() }

    @Composable
    fun layer(width: Float, layerBrush: Brush, alpha: Float, blur: Dp?) {
        Text(
            text = content,
            style = style.copy(
                brush = layerBrush,
                alpha = alpha,
                drawStyle = Stroke(width = width, join = StrokeJoin.Round, cap = StrokeCap.Round),
            ),
            maxLines = 1,
            softWrap = false,
            modifier = if (blur != null) {
                Modifier.blur(blur, BlurredEdgeTreatment.Unbounded)
            } else {
                Modifier
            },
        )
    }

    Box(contentAlignment = Alignment.Center) {
        if (glow) {
            layer(tube * 3f, brush, 0.9f, wideGlow)                 // 넓은 빛 번짐
            layer(tube * 1.8f, brush, 1f, nearGlow)                 // 관 주위 빛
        } else {
            layer(tube * 2.6f, brush, 0.35f, null)                  // 가벼운 빛 (흐림 없음)
        }
        layer(tube, brush, 1f, null)                                // 색 유리관
        layer(tube * 0.35f, SolidColor(Color.White), 0.85f, null)  // 가운데 흰 심지
    }
}

/** AM/PM 글자 크기 = 시분초 글자의 이 비율. */
private const val AM_PM_RATIO = 0.4f

/** 목록에서 색을 보여주는 작은 동그라미. */
@Composable
fun ColorSwatch(color: DigitalColor, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(14.dp)
            .background(color.brush, CircleShape),
    )
}

/**
 * 스크롤 (상하좌우 이동) + 흔들기를 [content] 에 입힘. 디지털 글자와 아날로그·하이브리드 시계판이 함께 씀.
 * - [content] 는 자기 크기대로 그려지고 (가운데가 기본 자리), 그리는 자리만 옮김 (접근성 정보 재계산 없음).
 * - [content] 위에서 시작한 끌기: 손가락을 따라 움직이고, 놓으면 끈 방향을 [onScrollChange] 로 알림.
 * - [description] 이 있으면 화면 전체에 그 글만 접근성 설명으로 붙임 (움직이는 내용은 접근성 트리에서 뺌).
 */
@Composable
internal fun ScrollingContent(
    scroll: DigitalScroll,
    tilt: Boolean,
    powerMode: PowerMode,
    /** 흔들기(좌우): 세로 중간선을 축으로. [tilt] (상하) 와 함께 켤 수 있음. */
    tiltH: Boolean = false,
    onScrollChange: (DigitalScroll) -> Unit,
    modifier: Modifier = Modifier,
    /** 3차원 높이 (눕힐 때 두께). */
    tiltDepth: TiltDepth = TiltDepth.High,
    description: String? = null,
    /** true (아날로그·하이브리드 시계판): 가로 화면 좌우·세로 화면 상하는 벽에 닿는 순간 핑퐁.
     *  false (디지털 글자): 늘 화면 밖으로 완전히 사라졌다가 핑퐁. */
    wallBounce: Boolean = false,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val maxW = constraints.maxWidth.toFloat()
        val maxH = constraints.maxHeight.toFloat()
        val margin = with(density) { 32.dp.toPx() } // 화면 밖 여유 (네온 번짐까지 완전히 사라지게)
        var contentWidth by remember { mutableIntStateOf(0) }
        var contentHeight by remember { mutableIntStateOf(0) }
        val centerX = (maxW - contentWidth) / 2f
        val centerY = (maxH - contentHeight) / 2f
        val latestMaxW by rememberUpdatedState(maxW)
        val latestMaxH by rememberUpdatedState(maxH)

        // 글자 왼쪽 위 모서리의 위치 (x, y). NaN = 가운데.
        // 스크롤·드래그 모두 이 값을 움직이므로, 방향을 바꾸거나 손을 떼도 글자가 튀지 않고 그 자리에서 이어짐.
        var x by remember { mutableFloatStateOf(Float.NaN) }
        var y by remember { mutableFloatStateOf(Float.NaN) }
        var dragging by remember { mutableStateOf(false) }
        var bounceDir by remember { mutableFloatStateOf(-1f) } // ↔ 에서 지금 가는 방향 (-1 = 왼쪽)
        var vBounceDir by remember { mutableFloatStateOf(-1f) } // ↕ 에서 지금 가는 방향 (-1 = 위)
        // 흔들기: 지금 기울어진 각도 (+ 앞으로 인사, - 뒤로 눕기). 그리기 단계에서만 읽음
        var tiltDeg by remember { mutableFloatStateOf(0f) }
        // 흔들기(좌우): 지금 기울어진 각도 (세로 중간선 축). 그리기 단계에서만 읽음
        var tiltHDeg by remember { mutableFloatStateOf(0f) }
        val latestOnScrollChange by rememberUpdatedState(onScrollChange)
        val latestScroll by rememberUpdatedState(scroll)
        val swipeMinPx = with(density) { 48.dp.toPx() }
        // 흔들기 계산용 (매 장면 새로 만들지 않게)
        val tiltCamera = remember { android.graphics.Camera() }
        val tiltMatrix = remember { android.graphics.Matrix() }
        // 3차원 글자: 앞면(원래 글자)과 옆면(어둡게) 기록용
        val frontLayer = rememberGraphicsLayer()
        val sideLayer = rememberGraphicsLayer()

        // 스크롤을 끄면 가운데로. 스크롤이 꺼진 채로 끌었다 놓았을 때도 (경고 창에서 [취소] 등) 가운데로 돌아옴
        LaunchedEffect(scroll, dragging) {
            if (scroll == DigitalScroll.Off && !dragging) {
                x = Float.NaN
                y = Float.NaN
            }
        }

        // 흔들기: 스크롤(이동)과 따로 돌아가므로 함께 켜면 움직이면서 인사함.
        // 가로 중간선을 축으로 기울어짐 (윗부분과 아랫부분이 서로 반대로 움직임).
        // 사인 곡선: 0 → 앞으로 최대 → 0 → 뒤로 최대 → 0 (끝에서 천천히, 가운데서 빠르게). 끄면 바로 세움.
        LaunchedEffect(tilt, powerMode.frameMs) {
            if (!tilt) {
                tiltDeg = 0f
                return@LaunchedEffect
            }
            val start = SystemClock.elapsedRealtime()
            while (true) {
                awaitNextFrame(powerMode.frameMs)
                val phase = ((SystemClock.elapsedRealtime() - start) % TILT_CYCLE_MS) / TILT_CYCLE_MS.toFloat()
                tiltDeg = TILT_MAX_DEG * sin(2.0 * PI * phase).toFloat()
            }
        }

        // 흔들기(좌우): 상하와 같은 요령, 세로 중간선을 축으로 (왼쪽이 앞으로 오면 오른쪽은 뒤로). 끄면 바로 세움.
        LaunchedEffect(tiltH, powerMode.frameMs) {
            if (!tiltH) {
                tiltHDeg = 0f
                return@LaunchedEffect
            }
            val start = SystemClock.elapsedRealtime()
            while (true) {
                awaitNextFrame(powerMode.frameMs)
                val phase = ((SystemClock.elapsedRealtime() - start) % TILT_CYCLE_MS) / TILT_CYCLE_MS.toFloat()
                tiltHDeg = TILT_MAX_DEG * sin(2.0 * PI * phase).toFloat()
            }
        }

        // 일정한 속도로 이동 (고급 모드는 매 프레임, 전원 절약 모드는 frameMs 간격). 드래그 중에는 멈춤.
        // (Tilt·TiltH 는 메뉴 항목일 뿐 이동 방향이 아님 → 이동 없음)
        LaunchedEffect(scroll, powerMode.frameMs) {
            if (scroll == DigitalScroll.Off || scroll == DigitalScroll.Tilt || scroll == DigitalScroll.TiltH) return@LaunchedEffect
            val vertical = scroll == DigitalScroll.Up || scroll == DigitalScroll.Down || scroll == DigitalScroll.VBoth
            // 모든 방향이 핑퐁 (되돌아오는 자리는 아래 설명: 디지털은 화면 밖, 시계판은 가로 화면 좌우·세로 화면 상하가 벽).
            // ← → ↑ ↓ (메뉴에서 고르거나 글자를 끌어 놓은 방향) 은 그 방향으로 먼저 출발, ↔ ↕ 는 지금 가던 방향 그대로
            when (scroll) {
                DigitalScroll.Left -> bounceDir = -1f
                DigitalScroll.Right -> bounceDir = 1f
                DigitalScroll.Up -> vBounceDir = -1f
                DigitalScroll.Down -> vBounceDir = 1f
                else -> {}
            }
            var last = SystemClock.elapsedRealtime()
            while (true) {
                awaitNextFrame(powerMode.frameMs)
                val now = SystemClock.elapsedRealtime()
                val dt = (now - last).coerceAtMost(200L) // 잠깐 멈췄다 돌아와도 크게 튀지 않게
                last = now
                if (dragging || contentWidth == 0 || contentHeight == 0) continue
                // 글자 크기·화면 크기는 실행 중에 바뀔 수 있으므로 (첫 측정, 회전) 매번 최신 값으로 계산
                val w = latestMaxW
                val h = latestMaxH
                val cx = (w - contentWidth) / 2f
                val cy = (h - contentHeight) / 2f
                // 스크롤 방향(축)이 아닌 쪽은 가운데로 부드럽게 돌아감 (드래그로 비껴 놓아도 제자리로)
                val ease = (dt / 250f).coerceAtMost(1f)
                fun toward(cur: Float, center: Float) =
                    if (cur.isNaN()) center else cur + (center - cur) * ease

                // 핑퐁 되돌아오는 자리
                //  · 디지털 글자 (wallBounce = false): 늘 화면 밖으로 완전히 사라졌다가 되돌아옴
                //  · 아날로그·하이브리드 시계판 (wallBounce = true):
                //  · 가로 화면의 좌우 스크롤 / 세로 화면의 상하 스크롤: 벽(화면 가장자리)에 닿는 순간 되돌아옴
                //    (글자가 화면보다 크면 반대로 양쪽 끝이 화면 가장자리에 닿을 때까지 움직임)
                //  · 그 밖 (세로 화면의 좌우, 가로 화면의 상하): 화면 밖까지 갔다가 되돌아옴
                //  · 벽 사이 여유가 거의 없으면 (글자가 화면에 꽉 참) 화면 밖까지 감
                // 속도는 어느 쪽이든 같음 (화면 밖까지 한 번 가로지르는 시간 SCROLL_PASS_MS 기준)
                fun bounce(cur0: Float, dir: Float, lo: Float, hi: Float, speed: Float): Pair<Float, Float> {
                    var cur = cur0 + dir * speed * dt
                    var d = dir
                    // 드래그로 범위 밖에 놓였으면 순간 이동하지 않고 안쪽으로 미끄러져 들어옴
                    if (cur < lo && d < 0f) { if (cur0 >= lo) cur = lo; d = 1f }
                    if (cur > hi && d > 0f) { if (cur0 <= hi) cur = hi; d = -1f }
                    return cur to d
                }
                val landscape = w > h
                val minRoom = margin // 벽 핑퐁에 필요한 최소 여유
                if (vertical) {
                    val offTop = -contentHeight - margin
                    val offBottom = h + margin
                    val speed = (offBottom - offTop) / SCROLL_PASS_MS
                    val wallA = 0f
                    val wallB = h - contentHeight
                    val wall = wallBounce && !landscape && kotlin.math.abs(wallB - wallA) >= minRoom
                    val lo = if (wall) minOf(wallA, wallB) else offTop
                    val hi = if (wall) maxOf(wallA, wallB) else offBottom
                    // ↑ ↓ ↕ 모두 핑퐁
                    val (cur, d) = bounce(if (y.isNaN()) cy else y, vBounceDir, lo, hi, speed)
                    y = cur
                    vBounceDir = d
                    x = toward(x, cx)
                } else {
                    val offLeft = -contentWidth - margin
                    val offRight = w + margin
                    val speed = (offRight - offLeft) / SCROLL_PASS_MS
                    val wallA = 0f
                    val wallB = w - contentWidth
                    val wall = wallBounce && landscape && kotlin.math.abs(wallB - wallA) >= minRoom
                    val lo = if (wall) minOf(wallA, wallB) else offLeft
                    val hi = if (wall) maxOf(wallA, wallB) else offRight
                    // ← → ↔ 모두 핑퐁
                    val (cur, d) = bounce(if (x.isNaN()) cx else x, bounceDir, lo, hi, speed)
                    x = cur
                    bounceDir = d
                    y = toward(y, cy)
                }
            }
        }

        // 글자가 지금 그려지는 왼쪽 위 (가운데면 NaN 대신 가운데 값)
        fun drawX() = if (x.isNaN()) (latestMaxW - contentWidth) / 2f else x
        fun drawY() = if (y.isNaN()) (latestMaxH - contentHeight) / 2f else y

        Box(
            Modifier
                .fillMaxSize()
                // 접근성: 움직이는 글자는 접근성 트리에서 빼고, 움직이지 않는 이 화면 전체에 시각 글자만 붙임.
                .then(if (description != null) Modifier.clearAndSetSemantics { contentDescription = description } else Modifier)
                // 글자(시각·날짜) 위에서 시작한 끌기만: 손가락을 따라 이동, 손을 떼면 끈 방향
                // (상하좌우 중 많이 움직인 쪽)으로 스크롤 (설정에 저장).
                // 글자는 그리는 자리만 옮기므로(아래) 누른 곳이 지금 글자 위인지 직접 확인.
                // 빈 공간에서 민 것은 건드리지 않음(consume 안 함) → 화면 분할·앱 종료 스와이프·버튼 보이기가 그대로 받음.
                .pointerInput(Unit) {
                    fun backToCenterIfOff() {
                        if (latestScroll == DigitalScroll.Off) {
                            x = Float.NaN
                            y = Float.NaN
                        }
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val left = drawX()
                        val top = drawY()
                        val onText = down.position.x in left..(left + contentWidth) && down.position.y in top..(top + contentHeight)
                        if (!onText) return@awaitEachGesture
                        var dragX = 0f
                        var dragY = 0f
                        // 손가락이 조금(터치 슬롭) 움직여야 끌기로 봄 → 그냥 누르기(버튼 보이기)는 그대로 통과
                        val slop = awaitTouchSlopOrCancellation(down.id) { change, over ->
                            change.consume()
                            dragX += over.x
                            dragY += over.y
                        } ?: return@awaitEachGesture
                        if (x.isNaN()) x = (latestMaxW - contentWidth) / 2f
                        if (y.isNaN()) y = (latestMaxH - contentHeight) / 2f
                        x += dragX
                        y += dragY
                        dragging = true
                        val finished = drag(slop.id) { change ->
                            val d = change.positionChange()
                            change.consume()
                            dragX += d.x
                            dragY += d.y
                            x += d.x
                            y += d.y
                        }
                        dragging = false
                        if (!finished) {
                            backToCenterIfOff()
                            return@awaitEachGesture
                        }
                        val horizontal = abs(dragX) >= abs(dragY)
                        val dir = when {
                            horizontal && dragX <= -swipeMinPx -> DigitalScroll.Left
                            horizontal && dragX >= swipeMinPx -> DigitalScroll.Right
                            !horizontal && dragY <= -swipeMinPx -> DigitalScroll.Up
                            !horizontal && dragY >= swipeMinPx -> DigitalScroll.Down
                            else -> null
                        }
                        // 조금만 끌었고 스크롤도 꺼져 있으면 가운데로 돌아감
                        if (dir == null) {
                            backToCenterIfOff()
                        } else {
                            // 핑퐁 중이라도 끈 방향으로 바로 출발 (같은 방향을 다시 끌어도: 되돌아오던 중이면 방향을 바꿈)
                            when (dir) {
                                DigitalScroll.Left -> bounceDir = -1f
                                DigitalScroll.Right -> bounceDir = 1f
                                DigitalScroll.Up -> vBounceDir = -1f
                                else -> vBounceDir = 1f
                            }
                            if (dir != latestScroll) latestOnScrollChange(dir)
                        }
                    }
                },
            contentAlignment = Alignment.TopStart,
        ) {
            Box(
                Modifier
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .onSizeChanged {
                        contentWidth = it.width
                        contentHeight = it.height
                    }
                    // 스크롤·끌기: 글자 상자는 그대로 두고 "그리는 자리"만 옮김 (그리기 단계에서만 x·y 를 읽음).
                    // graphicsLayer 로 상자를 옮기면 Compose 가 위치가 바뀐 것으로 보고, 접근성 서비스
                    // (삼성 보조 메뉴 등)가 켜져 있을 때 매 장면 화면 전체의 접근성 정보를 다시 계산함
                    // → 초당 15장만 움직여도 CPU 를 크게 써서 폰이 뜨거워졌음.
                    .drawWithContent {
                        translate(left = drawX(), top = drawY()) {
                            val deg = tiltDeg
                            val degH = tiltHDeg
                            if (deg == 0f && degH == 0f) {
                                this@drawWithContent.drawContent()
                            } else {
                                // 흔들기: 가로 중간선(높이의 절반)을 축으로 X 축 회전 — 윗절반이 앞으로 오면 아랫절반은 뒤로 (원근 있게). 이것도 그리기 단계에서만
                                // → 상자 위치·크기는 그대로라 접근성 정보를 다시 계산하지 않음 (Modifier.graphicsLayer 를 안 쓰는 이유)
                                // 3차원 글자: 글자를 한 번 기록해 두고, 뒤쪽으로 조금씩 물린 어두운 복사본을 겹쳐 두께(옆면)를 만든 뒤
                                // 맨 앞에 원래 글자. 기록한 것을 다시 쓰므로(GPU 재사용) 겹쳐 그려도 가벼움.
                                val pivotX = size.width / 2f
                                val pivotY = size.height / 2f
                                frontLayer.record { this@drawWithContent.drawContent() }
                                sideLayer.record { drawLayer(frontLayer) }
                                sideLayer.colorFilter = TILT_SIDE_TINT
                                val depth = size.height * tiltDepth.ratio
                                fun drawAt(layer: GraphicsLayer, dz: Float) {
                                    tiltCamera.save()
                                    // 카메라를 글자 폭의 약 3배 거리에 두어 원근이 지나치지 않게 (단위: 1인치 = 72px)
                                    tiltCamera.setLocation(0f, 0f, -(size.width * 3f) / 72f)
                                    tiltCamera.rotateX(deg)   // 흔들기(상하): 가로 중간선 축
                                    tiltCamera.rotateY(degH)  // 흔들기(좌우): 세로 중간선 축
                                    tiltCamera.translate(0f, 0f, dz) // 글자 면에서 뒤쪽(두께 방향)으로 물림, 함께 회전
                                    tiltCamera.getMatrix(tiltMatrix)
                                    tiltCamera.restore()
                                    tiltMatrix.preTranslate(-pivotX, -pivotY)
                                    tiltMatrix.postTranslate(pivotX, pivotY)
                                    drawIntoCanvas { canvas ->
                                        canvas.nativeCanvas.save()
                                        canvas.nativeCanvas.concat(tiltMatrix)
                                        this@drawWithContent.drawLayer(layer)
                                        canvas.nativeCanvas.restore()
                                    }
                                }
                                // 뒤에서부터 앞으로: 두께 → 앞면
                                for (i in TILT_LAYERS downTo 1) drawAt(sideLayer, depth * i / TILT_LAYERS)
                                drawAt(frontLayer, 0f)
                            }
                        }
                    },
            ) {
                content()
            }
        }
    }
}
