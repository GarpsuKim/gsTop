package com.gskim.couplelook.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.os.SystemClock
import kotlinx.coroutines.delay
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import com.gskim.couplelook.R
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/** 순서 = 저장값(ordinal). 새 애니메이션은 끝에 추가할 것. */
enum class DialAnimation(@StringRes val label: Int) {
    Off(R.string.anim_off),
    Stars(R.string.anim_stars),     // 화면 전체에 반짝이는 별
    Pulse(R.string.anim_pulse),     // 매초 테두리에서 퍼지는 링
    Comet(R.string.anim_comet),     // 테두리를 도는 혜성
    Sweep(R.string.anim_sweep),     // 초침 뒤 부채꼴 잔상
    Snow(R.string.anim_snow),       // 흔들리며 내리는 눈
    Glow(R.string.anim_glow),       // 숨쉬는 테두리 빛
    Rays(R.string.anim_rays),       // 회전하는 햇살
    Bubbles(R.string.anim_bubbles), // 떠오르는 방울
    Orbits(R.string.anim_orbits),   // 공전하는 행성
    Ripple(R.string.anim_ripple),   // 가운데서 퍼지는 물결
}

/**
 * 디지털 시계 뒤 애니메이션 ([🔢 디지탈 시계 ▾] → 애니메이션 ›). 화면 전체에 깔림 (시계판이 없으므로 화면 전체 입자 위주).
 * 순서 = 저장값(ordinal). 새 애니메이션은 끝에 추가할 것.
 */
enum class DigitalAnimation(@StringRes val label: Int) {
    Off(R.string.anim_off),
    Stars(R.string.anim_stars),             // 별빛 반짝임 (아날로그와 같음)
    Snow(R.string.anim_snow),               // 눈 내리는 밤 (아날로그와 같음)
    Bubbles(R.string.anim_bubbles),         // 떠오르는 방울 (아날로그와 같음)
    Fireflies(R.string.anim_fireflies),     // 떠다니며 깜빡이는 반딧불이
    Meteors(R.string.anim_meteors),         // 비스듬히 떨어지는 별똥별
    Rain(R.string.anim_rain),               // 내리는 빗줄기
    Petals(R.string.anim_petals),           // 빙글빙글 날리는 꽃잎
    Aurora(R.string.anim_aurora),           // 위쪽에서 일렁이는 오로라
    Fireworks(R.string.anim_fireworks),     // 여기저기 터지는 불꽃놀이
    DigitalRain(R.string.anim_digital_rain), // 줄지어 떨어지는 디지털 비
}

private const val TAU = (2 * PI).toFloat()


/** 위치가 고정된 난수 묶음 (매 프레임 같은 입자 배치). */
private class Seeds(val n: Int, seed: Int) {
    private val r = Random(seed)
    val x = FloatArray(n) { r.nextFloat() }
    val y = FloatArray(n) { r.nextFloat() }
    val speed = FloatArray(n) { r.nextFloat() }
    val phase = FloatArray(n) { r.nextFloat() }
    val size = FloatArray(n) { r.nextFloat() }
}

/**
 * 시계 뒤에 깔리는 애니메이션 레이어. 시계와 같은 Box 를 채우고,
 * 시계판은 이 영역 중앙에 (짧은 변 - 2*dialPadding) 지름으로 놓여 있다고 가정한다.
 */
@Composable
fun AnimationLayer(
    animation: DialAnimation,
    palette: (Float) -> Color,
    dialPadding: Dp,
    /** 한 장면 간격 (밀리초): 고급 모드 0 (화면 최대 속도), 전원 절약 모드 66 (초당 15번). */
    frameMs: Long = 0L,
    modifier: Modifier = Modifier,
) {
    if (animation == DialAnimation.Off) return

    // 지난 시간 (밀리초, Long). Float 초로 계속 쌓으면 며칠 뒤 정밀도가 떨어져 애니메이션이 뚝뚝 끊기므로
    // Long 으로 보관하고, 그리는 쪽은 Double 로 받아 각 주기 안의 값(frac/ang)만 Float 로 바꿔 씀.
    var elapsedMs by remember { mutableLongStateOf(0L) }
    // 정해진 간격으로만 다시 그림 (화면 최대 속도 120번으로 그리면 폰이 뜨거워짐)
    LaunchedEffect(frameMs) {
        val start = SystemClock.elapsedRealtime() - elapsedMs // 모드를 바꿔도 이어서
        while (true) {
            elapsedMs = SystemClock.elapsedRealtime() - start
            awaitNextFrame(frameMs)
        }
    }
    val seeds = remember { Seeds(80, 7) }

    Canvas(modifier) {
        val radius = (size.minDimension - 2 * dialPadding.toPx()) / 2f
        val now = LocalTime.now()
        val sec = now.second + now.nano / 1_000_000_000f
        val time = elapsedMs / 1_000.0 // 이 값을 읽어서 매 프레임 다시 그림 (초, Double)

        when (animation) {
            DialAnimation.Off -> Unit
            DialAnimation.Stars -> stars(time, seeds, palette)
            DialAnimation.Pulse -> pulse(sec, radius, palette)
            DialAnimation.Comet -> comet(time, radius, palette)
            DialAnimation.Sweep -> sweep(sec, radius, palette)
            DialAnimation.Snow -> snow(time, seeds, palette)
            DialAnimation.Glow -> glow(time, radius, palette)
            DialAnimation.Rays -> rays(time, radius, palette)
            DialAnimation.Bubbles -> bubbles(time, seeds, palette)
            DialAnimation.Orbits -> orbits(time, radius, palette)
            DialAnimation.Ripple -> ripple(time, radius, palette)
        }
    }
}

/** x 의 소수 부분 (0..1). 큰 시간 값도 Double 로 계산한 뒤 Float 로 바꿔 정밀도 유지. */
private fun frac(x: Double): Float = (x - floor(x)).toFloat()

/** sin(t × rate) 에 넣을 각도. t × rate 를 한 바퀴(2π) 안으로 줄여서 Float 로. */
private fun ang(t: Double, rate: Float): Float = frac(t * rate / (2 * PI)) * TAU

private fun at(angleRad: Float, length: Float) =
    Offset(cos(angleRad) * length, sin(angleRad) * length)

/** 12시 = 0, 시계방향 0..1 을 라디안으로. */
private fun clockAngle(fraction: Float) = fraction * TAU - TAU / 4f

// 1. 화면 전체에 반짝이는 별
private fun DrawScope.stars(t: Double, s: Seeds, palette: (Float) -> Color) {
    for (i in 0 until s.n) {
        val twinkle = 0.5f + 0.5f * sin(ang(t, 0.8f + s.speed[i] * 2.2f) + s.phase[i] * TAU)
        drawCircle(
            color = palette(s.phase[i]).copy(alpha = 0.1f + 0.9f * twinkle),
            radius = (1f + s.size[i] * 2f) * density,
            center = Offset(s.x[i] * size.width, s.y[i] * size.height),
        )
    }
}

// 2. 매초 시계 테두리에서 바깥으로 퍼지는 링
private fun DrawScope.pulse(sec: Float, radius: Float, palette: (Float) -> Color) {
    val frac = sec % 1f
    for (k in 0..1) {
        val p = (frac + k * 0.5f) % 1f
        drawCircle(
            color = palette(sec / 60f).copy(alpha = (1f - p) * 0.6f),
            radius = radius * (1f + 0.6f * p),
            center = center,
            style = Stroke(width = radius * 0.015f * (1f - p) + density),
        )
    }
}

// 3. 테두리 바로 바깥을 도는 혜성 두 개
private fun DrawScope.comet(t: Double, radius: Float, palette: (Float) -> Color) {
    val trail = 40
    for (c in 0..1) {
        val head = frac(t / 6.0) + c * 0.5f
        for (k in 0 until trail) {
            val f = head - k * 0.004f
            val fade = 1f - k / trail.toFloat()
            drawCircle(
                color = palette(((f % 1f) + 1f) % 1f).copy(alpha = fade),
                radius = radius * 0.018f * fade + density,
                center = center + at(clockAngle(f), radius * 1.03f),
            )
        }
    }
}

// 4. 초침 뒤로 남는 부채꼴 잔상
private fun DrawScope.sweep(sec: Float, radius: Float, palette: (Float) -> Color) {
    val r = radius * 0.92f
    val head = sec * 6f - 90f
    val slices = 15
    val color = palette(sec / 60f)
    for (k in 0 until slices) {
        drawArc(
            color = color.copy(alpha = 0.35f * (1f - k / slices.toFloat())),
            startAngle = head - (k + 1) * 4f,
            sweepAngle = 4.2f,
            useCenter = true,
            topLeft = center - Offset(r, r),
            size = Size(r * 2, r * 2),
        )
    }
}

// 5. 흔들리며 내리는 눈
private fun DrawScope.snow(t: Double, s: Seeds, palette: (Float) -> Color) {
    for (i in 0 until s.n) {
        val speed = 0.03f + s.speed[i] * 0.08f
        val y = ((s.y[i] + frac(t * speed)) % 1f) * size.height
        val x = s.x[i] * size.width + sin(ang(t, 0.5f + s.phase[i]) + i) * 12f * density
        drawCircle(
            color = palette(s.phase[i]).copy(alpha = 0.4f + 0.4f * s.size[i]),
            radius = (1.5f + s.size[i] * 2.5f) * density,
            center = Offset(x, y),
        )
    }
}

// 6. 테두리 둘레가 숨쉬듯 밝아졌다 어두워짐 (색도 천천히 바뀜)
private fun DrawScope.glow(t: Double, radius: Float, palette: (Float) -> Color) {
    val alpha = 0.3f + 0.3f * sin(frac(t / 4.0) * TAU)
    val color = palette(frac(t / 20.0)).copy(alpha = alpha)
    val outer = radius * 1.3f
    drawCircle(
        brush = Brush.radialGradient(
            0f to Color.Transparent,
            0.70f to Color.Transparent,
            0.77f to color,
            1f to Color.Transparent,
            center = center,
            radius = outer,
        ),
        radius = outer,
        center = center,
    )
}

// 7. 시계 바깥으로 뻗어 천천히 도는 햇살
private fun DrawScope.rays(t: Double, radius: Float, palette: (Float) -> Color) {
    val n = 24
    for (i in 0 until n) {
        val f = i / n.toFloat() + frac(t / 45.0)
        val angle = clockAngle(f)
        val alpha = 0.15f + 0.35f * (0.5f + 0.5f * sin(ang(t, 2f) + i))
        drawLine(
            color = palette(i / n.toFloat()).copy(alpha = alpha),
            start = center + at(angle, radius * 1.04f),
            end = center + at(angle, radius * 1.8f),
            strokeWidth = radius * 0.02f,
            cap = StrokeCap.Round,
        )
    }
}

// 8. 아래에서 떠오르는 방울
private fun DrawScope.bubbles(t: Double, s: Seeds, palette: (Float) -> Color) {
    for (i in 0 until s.n / 2) {
        val p = (s.y[i] + frac(t * (0.04f + s.speed[i] * 0.08f))) % 1f
        val x = s.x[i] * size.width + sin(ang(t, 1.3f) + s.phase[i] * TAU) * 10f * density
        drawCircle(
            color = palette(s.phase[i]).copy(alpha = 0.1f + 0.5f * (1f - p)),
            radius = (4f + s.size[i] * 10f) * density,
            center = Offset(x, size.height * (1f - p)),
            style = Stroke(width = 1.5f * density),
        )
    }
}

// 9. 시계 둘레 궤도를 도는 행성 세 개 (번갈아 반대 방향)
private fun DrawScope.orbits(t: Double, radius: Float, palette: (Float) -> Color) {
    val orbits = listOf(1.06f to 7f, 1.16f to 11f, 1.26f to 17f)
    orbits.forEachIndexed { idx, (rf, period) ->
        val color = palette(idx / 3f)
        val r = radius * rf
        drawCircle(color.copy(alpha = 0.15f), r, center, style = Stroke(width = density))
        val dir = if (idx % 2 == 0) 1f else -1f
        val f = dir * frac(t / period) + idx * 0.3f
        for (k in 12 downTo 1) {
            drawCircle(
                color = color.copy(alpha = (1f - k / 12f) * 0.5f),
                radius = radius * 0.025f * (1f - k / 14f),
                center = center + at(clockAngle(f - dir * k * 0.006f), r),
            )
        }
        drawCircle(color, radius * 0.035f, center + at(clockAngle(f), r))
    }
}

// 10. 시계 가운데서 퍼져 나가는 물결
private fun DrawScope.ripple(t: Double, radius: Float, palette: (Float) -> Color) {
    val period = 3.0
    for (k in 0 until 3) {
        val p = (frac(t / period) + k / 3f) % 1f
        drawCircle(
            color = palette(p).copy(alpha = 0.4f * (1f - p)),
            radius = radius * 0.92f * p,
            center = center,
            style = Stroke(width = radius * 0.012f),
        )
    }
}

/** 디지털 글자 색으로 애니메이션 색 고르기: 무지개면 색이 돌고, 한 가지 색이면 그 색의 밝기만 조금씩 다르게. */
fun digitalPalette(color: DigitalColor): (Float) -> Color {
    val solid = (color.brush as? androidx.compose.ui.graphics.SolidColor)?.value
        ?: return { f -> Color.hsv(((f % 1f) + 1f) % 1f * 300f, 0.8f, 1f) }
    return { f ->
        val k = 0.75f + 0.25f * sin(f * TAU)
        Color(solid.red * k + (1f - k) * 0.4f, solid.green * k + (1f - k) * 0.4f, solid.blue * k + (1f - k) * 0.4f)
    }
}

/** 디지털 시계 뒤에 깔리는 애니메이션 레이어 (화면 전체). [frameMs] 는 [AnimationLayer] 와 같음. */
@Composable
fun DigitalAnimationLayer(
    animation: DigitalAnimation,
    palette: (Float) -> Color,
    frameMs: Long = 0L,
    modifier: Modifier = Modifier,
) {
    if (animation == DigitalAnimation.Off) return
    var elapsedMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(frameMs) {
        val start = SystemClock.elapsedRealtime() - elapsedMs
        while (true) {
            elapsedMs = SystemClock.elapsedRealtime() - start
            awaitNextFrame(frameMs)
        }
    }
    val seeds = remember { Seeds(80, 11) }
    Canvas(modifier) {
        val time = elapsedMs / 1_000.0
        when (animation) {
            DigitalAnimation.Off -> Unit
            DigitalAnimation.Stars -> stars(time, seeds, palette)
            DigitalAnimation.Snow -> snow(time, seeds, palette)
            DigitalAnimation.Bubbles -> bubbles(time, seeds, palette)
            DigitalAnimation.Fireflies -> fireflies(time, seeds, palette)
            DigitalAnimation.Meteors -> meteors(time, seeds, palette)
            DigitalAnimation.Rain -> rain(time, seeds, palette)
            DigitalAnimation.Petals -> petals(time, seeds, palette)
            DigitalAnimation.Aurora -> aurora(time, palette)
            DigitalAnimation.Fireworks -> fireworks(time, seeds, palette)
            DigitalAnimation.DigitalRain -> digitalRain(time, seeds, palette)
        }
    }
}

// D1. 천천히 떠다니며 깜빡이는 반딧불이 (빛 번짐)
private fun DrawScope.fireflies(t: Double, s: Seeds, palette: (Float) -> Color) {
    for (i in 0 until 30) {
        val x = (s.x[i] + 0.06f * sin(ang(t, 0.15f + s.speed[i] * 0.2f) + i)) * size.width
        val y = (s.y[i] + 0.05f * sin(ang(t, 0.11f + s.phase[i] * 0.2f) + i * 2)) * size.height
        val glow = (0.5f + 0.5f * sin(ang(t, 0.6f + s.speed[i]) + s.phase[i] * TAU)).let { it * it }
        val r = (6f + s.size[i] * 8f) * density
        val c = palette(s.phase[i])
        drawCircle(
            brush = Brush.radialGradient(
                0f to c.copy(alpha = 0.9f * glow),
                0.3f to c.copy(alpha = 0.35f * glow),
                1f to Color.Transparent,
                center = Offset(x, y),
                radius = r,
            ),
            radius = r,
            center = Offset(x, y),
        )
    }
}

// D2. 오른쪽 위에서 왼쪽 아래로 비스듬히 떨어지는 별똥별 (+ 배경 별 몇 개)
private fun DrawScope.meteors(t: Double, s: Seeds, palette: (Float) -> Color) {
    for (i in 40 until 70) {
        drawCircle(
            palette(s.phase[i]).copy(alpha = 0.25f + 0.25f * sin(ang(t, 1f + s.speed[i]) + i)),
            (0.8f + s.size[i]) * density,
            Offset(s.x[i] * size.width, s.y[i] * size.height),
        )
    }
    val span = size.width + size.height
    for (i in 0 until 6) {
        val period = 2.5 + s.speed[i] * 3.0
        val cycle = floor((t + s.phase[i] * period) / period).toInt()
        val p = frac((t + s.phase[i] * period) / period)
        if (p > 0.45f) continue // 지나간 뒤 잠시 쉼
        val q = p / 0.45f
        val rnd = Random(i * 1000 + cycle)
        val startX = size.width * (0.3f + rnd.nextFloat() * 0.9f)
        val startY = -size.height * 0.1f + rnd.nextFloat() * size.height * 0.4f
        val dist = span * 0.55f * q
        val head = Offset(startX - dist * 0.8f, startY + dist * 0.6f)
        val len = span * 0.12f
        val tail = Offset(head.x + len * 0.8f, head.y - len * 0.6f)
        val c = palette(rnd.nextFloat())
        drawLine(
            brush = Brush.linearGradient(listOf(c.copy(alpha = 0.9f * (1f - q)), Color.Transparent), start = head, end = tail),
            start = head,
            end = tail,
            strokeWidth = 2.5f * density,
            cap = StrokeCap.Round,
        )
        drawCircle(Color.White.copy(alpha = 1f - q), 2f * density, head)
    }
}

// D3. 비스듬히 내리는 빗줄기
private fun DrawScope.rain(t: Double, s: Seeds, palette: (Float) -> Color) {
    val slant = 0.15f
    for (i in 0 until s.n) {
        val speed = 0.5f + s.speed[i] * 0.6f
        val p = (s.y[i] + frac(t * speed)) % 1f
        val len = (14f + s.size[i] * 22f) * density
        val y = p * (size.height + len) - len
        val x = s.x[i] * size.width * 1.2f - y * slant
        drawLine(
            color = palette(s.phase[i]).copy(alpha = 0.25f + 0.35f * s.size[i]),
            start = Offset(x, y),
            end = Offset(x + len * slant, y + len),
            strokeWidth = (1f + s.size[i]) * density,
            cap = StrokeCap.Round,
        )
    }
}

// D4. 흔들리고 빙글 돌며 날리는 꽃잎
private fun DrawScope.petals(t: Double, s: Seeds, palette: (Float) -> Color) {
    for (i in 0 until 36) {
        val speed = 0.04f + s.speed[i] * 0.06f
        val p = (s.y[i] + frac(t * speed)) % 1f
        val y = p * size.height * 1.1f - size.height * 0.05f
        val x = (s.x[i] + 0.08f * sin(ang(t, 0.4f + s.phase[i] * 0.5f) + i)) * size.width + p * size.width * 0.15f
        val w = (7f + s.size[i] * 7f) * density
        val spin = frac(t * (0.1f + s.speed[i] * 0.3f) + s.phase[i]) * 360f
        rotate(spin, Offset(x, y)) {
            drawOval(
                color = palette(s.phase[i]).copy(alpha = 0.55f + 0.3f * s.size[i]),
                topLeft = Offset(x - w / 2, y - w / 4),
                size = Size(w, w / 2),
            )
        }
    }
}

// D5. 화면 위쪽에서 천천히 일렁이는 오로라 띠 세 개
private fun DrawScope.aurora(t: Double, palette: (Float) -> Color) {
    val steps = 48
    val colW = size.width / steps
    for (band in 0 until 3) {
        val c = palette(band / 3f + frac(t / 30.0))
        for (k in 0..steps) {
            val fx = k / steps.toFloat()
            val wave = sin(fx * TAU * 1.3f + ang(t, 0.35f + band * 0.12f) + band * 2f) * 0.5f + 0.5f
            val top = size.height * (0.05f + band * 0.08f + 0.12f * wave)
            val h = size.height * (0.18f + 0.12f * (0.5f + 0.5f * sin(fx * TAU * 2f + ang(t, 0.5f) + band)))
            val a = 0.18f + 0.17f * sin(ang(t, 0.7f) + fx * 6f + band)
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color.Transparent, c.copy(alpha = a), Color.Transparent),
                    startY = top,
                    endY = top + h,
                ),
                topLeft = Offset(k * colW, top),
                size = Size(colW + 1f, h),
            )
        }
    }
}

// D6. 여기저기 터지는 불꽃놀이 (불꽃 네 개가 번갈아)
private fun DrawScope.fireworks(t: Double, s: Seeds, palette: (Float) -> Color) {
    for (b in 0 until 4) {
        val period = 2.8
        val shifted = t + b * period / 4
        val cycle = floor(shifted / period).toInt()
        val p = frac(shifted / period)
        val rnd = Random(b * 7919 + cycle)
        val cx = size.width * (0.15f + rnd.nextFloat() * 0.7f)
        val cy = size.height * (0.15f + rnd.nextFloat() * 0.5f)
        val maxR = size.minDimension * (0.18f + rnd.nextFloat() * 0.12f)
        val hue = rnd.nextFloat()
        val n = 28
        val q = 1f - (1f - p) * (1f - p) // 처음엔 빠르게 퍼지고 끝에 느려짐
        val fade = (1f - p).let { it * it }
        for (k in 0 until n) {
            val a = k / n.toFloat() * TAU
            val r = maxR * q
            val drop = p * p * maxR * 0.35f // 아래로 처짐
            val pos = Offset(cx + cos(a) * r, cy + sin(a) * r + drop)
            val c = palette(hue + (k % 3) * 0.08f)
            drawCircle(c.copy(alpha = fade), (2.2f * (1f - p * 0.5f)) * density, pos)
            drawLine(
                c.copy(alpha = fade * 0.4f),
                start = Offset(cx + cos(a) * r * 0.75f, cy + sin(a) * r * 0.75f + drop * 0.6f),
                end = pos,
                strokeWidth = 1.2f * density,
            )
        }
    }
}

// D7. 세로 줄로 떨어지는 디지털 비 (맨 앞 칸이 밝고 뒤로 갈수록 흐려짐)
private fun DrawScope.digitalRain(t: Double, s: Seeds, palette: (Float) -> Color) {
    val cell = 12f * density
    val cols = (size.width / cell).toInt().coerceAtLeast(1)
    val rows = (size.height / cell).toInt() + 1
    val trail = 14
    for (c in 0 until cols) {
        val i = c % s.n
        val speed = 6f + s.speed[i] * 10f // 초당 칸 수
        val total = rows + trail + (s.phase[i] * rows).toInt()
        val head = ((t * speed + s.y[i] * total) % total).toFloat()
        val color = palette(c / cols.toFloat())
        for (k in 0 until trail) {
            val row = (head - k).toInt()
            if (row < 0 || row >= rows) continue
            val on = ((row * 31 + c * 17 + (t * 3).toInt()) % 5) != 0 // 칸이 가끔 깜빡이게
            if (!on && k > 0) continue
            val alpha = if (k == 0) 0.9f else 0.55f * (1f - k / trail.toFloat())
            drawRect(
                color = if (k == 0) Color.White.copy(alpha = alpha) else color.copy(alpha = alpha),
                topLeft = Offset(c * cell + cell * 0.2f, row * cell + cell * 0.15f),
                size = Size(cell * 0.6f, cell * 0.7f),
            )
        }
    }
}
