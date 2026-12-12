package com.jwsft.couplelook.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwsft.couplelook.R
import kotlinx.coroutines.delay

/** 재생 속도 슬라이더 최소 (0.5배, 0.5 간격). 최대는 재생기마다 ([MediaPanelSource.maxSpeed]: 동영상 10배, 음악 8배). */
private const val SPEED_MIN = 0.5f

/** 전용 상세 메뉴가 다루는 재생기 (동영상 배경 · 음악 공용). */
interface MediaPanelSource {
    val panelTitles: List<String>
    val panelIndex: Int
    val isPlaying: Boolean
    fun togglePause()
    val repeatOne: Boolean
    fun toggleRepeatOne()
    val scan: Int
    fun toggleScan(dir: Int)
    fun positionMs(): Long
    fun durationMs(): Long
    fun seekTo(ms: Long)
    val tuner: PlaybackTuner
    val maxSpeed: Float
    val canCapture: Boolean
    fun capture(): String?
}

/**
 * 동영상 전용 상세 메뉴 (기존 메뉴와 따로 노는 임시 메뉴). 동영상 배경이 나오는 중에 화면을 한 번 누르면 나옴.
 * 위쪽: 파일 이름 · 재생 속도 슬라이더 · 현재 화면 캡쳐 · 현재 파일만 무한 반복.
 * 아래쪽: 위치 슬라이더 · 고속 후진 / 일시멈춤·play / 고속 전진 · 구간 시작 / 구간 종료 / 구간play.
 * 두 판 사이의 빈 화면을 누르면 (ClockScreen 에서) 이 메뉴를 닫고 기존 전체 메뉴로.
 */
@Composable
fun BoxScope.VideoControlPanel(vm: MediaPanelSource, onSend: (() -> Unit)? = null) {
    val SPEED_MAX = vm.maxSpeed
    val context = LocalContext.current
    val t = vm.tuner
    // 가로 화면: 위·아래 판을 한두 줄로 줄여 가운데 빈 화면을 남김 (눌러서 전체 메뉴로 넘어가게)
    val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    fun toast(res: Int) = toast(context.getString(res))
    // 판 위를 눌러도 아래 화면(메뉴 전환)으로 넘어가지 않게
    val panel = Modifier
        .padding(8.dp)
        .widthIn(max = if (landscape) 760.dp else 640.dp)
        .fillMaxWidth()
        .background(Color(0xF21E1E1E), RoundedCornerShape(16.dp))
        .pointerInput(Unit) { detectTapGestures { } }
        .padding(horizontal = 12.dp, vertical = 6.dp)

    // ───── 위쪽 ─────
    val names = vm.panelTitles
    val i = vm.panelIndex.coerceIn(0, (names.size - 1).coerceAtLeast(0))
    val title = if (names.isEmpty()) "" else (if (names.size > 1) "${i + 1}/${names.size}  " else "") + names[i]
    val titleText: @Composable (Modifier) -> Unit = { m ->
        Text(title, color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = m)
    }
    val tools: @Composable () -> Unit = {
        // 현재 화면 캡쳐 (동영상만)
        if (vm.canCapture) IconButton(onClick = {
            val name = vm.capture()
            toast(if (name != null) context.getString(R.string.vc_captured, name) else context.getString(R.string.vc_capture_failed))
        }) { Icon(Icons.Filled.PhotoCamera, contentDescription = stringResource(R.string.vc_capture), tint = Color.White) }
        // 현재 파일만 무한 반복
        FilledIconToggleButton(checked = vm.repeatOne, onCheckedChange = {
            vm.toggleRepeatOne()
            toast(if (vm.repeatOne) R.string.vc_repeat_one_on else R.string.vc_repeat_one_off)
        }) { Icon(Icons.Filled.RepeatOne, contentDescription = stringResource(R.string.vc_repeat_one)) }
        // 배경화면 전송: 지금 동영상 · 음악 파일들을 상대 폰으로 (창은 ClockScreen 이 띄움)
        if (onSend != null) IconButton(onClick = onSend) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "배경화면 전송", tint = Color.White)
        }
    }
    // 재생 속도 0.5 ~ 10배
    val speedRow: @Composable (Modifier) -> Unit = { m ->
        Row(m, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Speed, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Text(
                stringResource(R.string.vc_speed, speedText(t.speed)),
                color = Color.White, fontSize = 14.sp, maxLines = 1,
                modifier = Modifier.padding(start = 6.dp, end = 4.dp),
            )
            Slider(
                value = t.speed.coerceIn(SPEED_MIN, SPEED_MAX),
                onValueChange = { v -> t.changeSpeed((Math.round(v * 2f) / 2f).coerceIn(SPEED_MIN, SPEED_MAX)) },
                valueRange = SPEED_MIN..SPEED_MAX,
                steps = ((SPEED_MAX - SPEED_MIN) / 0.5f).toInt() - 1,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { t.changeSpeed(1f) }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                Text(stringResource(R.string.vc_speed_reset), fontSize = 13.sp)
            }
        }
    }
    if (landscape) {
        Row(Modifier.align(Alignment.TopCenter).statusBarsPadding().then(panel), verticalAlignment = Alignment.CenterVertically) {
            titleText(Modifier.weight(0.3f))
            speedRow(Modifier.weight(0.7f))
            tools()
        }
    } else {
        Column(Modifier.align(Alignment.TopCenter).statusBarsPadding().then(panel)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                titleText(Modifier.weight(1f))
                tools()
            }
            speedRow(Modifier)
        }
    }

    // ───── 아래쪽 ─────
    Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().then(panel)) {
        PositionBar(vm)
        val transport: @Composable (Modifier) -> Unit = { m -> Row(
            m,
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScanButton(vm.scan == -1, Icons.Filled.FastRewind, stringResource(R.string.vc_rewind), !landscape) { vm.toggleScan(-1) }
            FilledIconToggleButton(
                checked = vm.isPlaying,
                onCheckedChange = { vm.togglePause() },
                modifier = Modifier.size(56.dp),
            ) {
                Icon(
                    if (vm.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(if (vm.isPlaying) R.string.vc_pause else R.string.vc_play),
                    modifier = Modifier.size(32.dp),
                )
            }
            ScanButton(vm.scan == 1, Icons.Filled.FastForward, stringResource(R.string.vc_forward), !landscape) { vm.toggleScan(1) }
        } }
        // 구간 반복: 개시 등록 · 종료 등록 · 구간play (구간 5개, 동영상마다 저장 — [play → 동영상] 메뉴와 같은 구간)
        val seekable = t.canSeek()
        val pending = t.pending
        val segButtons: @Composable (Modifier) -> Unit = { m -> Row(m, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            val pad = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
            val mod = Modifier.weight(1f)
            OutlinedButton(
                onClick = { if (t.markStart()) toast(context.getString(R.string.vc_seg_started, (t.pending ?: 0) + 1)) else toast(R.string.seg_full) },
                enabled = seekable, contentPadding = pad, modifier = mod,
            ) { Text(stringResource(R.string.seg_start), fontSize = 13.sp, lineHeight = 15.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = Color.White) }
            OutlinedButton(
                onClick = {
                    when (t.markEnd()) {
                        PlaybackTuner.EndResult.NoStart -> toast(R.string.seg_need_start)
                        PlaybackTuner.EndResult.TooShort -> toast(R.string.loop_too_short)
                        PlaybackTuner.EndResult.Ok -> toast(R.string.vc_seg_saved)
                    }
                },
                enabled = seekable && pending != null, contentPadding = pad, modifier = mod,
            ) { Text(stringResource(R.string.seg_end), fontSize = 13.sp, lineHeight = 15.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            val onPlay = { if (!t.togglePlay()) toast(R.string.seg_none_on) }
            val label = stringResource(if (t.playing) R.string.seg_play_stop else R.string.seg_play)
            if (t.playing) {
                Button(onClick = onPlay, contentPadding = pad, modifier = mod) { Text(label, fontSize = 13.sp, lineHeight = 15.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            } else {
                OutlinedButton(onClick = onPlay, enabled = seekable, contentPadding = pad, modifier = mod) {
                    Text(label, fontSize = 13.sp, lineHeight = 15.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center, color = Color.White)
                }
            }
        } }
        if (landscape) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                transport(Modifier.weight(0.4f))
                segButtons(Modifier.weight(0.6f))
            }
        } else {
            transport(Modifier.fillMaxWidth())
            segButtons(Modifier.fillMaxWidth())
        }
        val saved = t.segments.count { it.complete }
        Text(
            when {
                !seekable -> stringResource(R.string.loop_unseekable)
                t.playing -> stringResource(R.string.seg_playing, (t.currentSegment ?: 0) + 1)
                pending != null -> stringResource(R.string.seg_pending, pending + 1)
                else -> stringResource(R.string.vc_seg_count, saved)
            },
            color = Color(0xFFBDBDBD),
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun ScanButton(active: Boolean, icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, showLabel: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledIconToggleButton(checked = active, onCheckedChange = { onClick() }) {
            Icon(icon, contentDescription = label)
        }
        if (showLabel) Text(label, color = if (active) Color(0xFF90CAF9) else Color.White, fontSize = 11.sp, maxLines = 1)
    }
}

/** 넓은 위치 슬라이더 + "1:23 / 3:45". 끌어서 놓으면 그 위치로. */
@Composable
private fun PositionBar(vm: MediaPanelSource) {
    var position by remember { mutableLongStateOf(vm.positionMs()) }
    var duration by remember { mutableLongStateOf(vm.durationMs()) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(vm) {
        while (true) {
            duration = vm.durationMs()
            if (dragging == null) position = vm.positionMs()
            delay(200L)
        }
    }
    val fraction = dragging ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val shown = dragging?.let { (it * duration).toLong() } ?: position
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(timeText(shown), color = Color.White, fontSize = 12.sp)
        Slider(
            value = fraction,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                val f = dragging
                if (f != null && duration > 0) {
                    val target = (f * duration).toLong()
                    vm.seekTo(target)
                    position = target
                }
                dragging = null
            },
            enabled = duration > 0,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        Text(timeText(duration), color = Color.White, fontSize = 12.sp)
    }
    Spacer(Modifier.size(2.dp))
}

private fun timeText(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
