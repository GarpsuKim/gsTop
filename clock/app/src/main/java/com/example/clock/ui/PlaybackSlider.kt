package com.example.clock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * 재생 위치 슬라이더 (메뉴 안에 넣는 용도). 0.25초마다 현재 위치를 읽어 움직이고,
 * 끌어서 놓으면 그 위치로 이동한다. 아래에 "1:23 / 3:45" 표시.
 * 길이를 아직 모르면(불러오는 중) 슬라이더는 비활성.
 */
@Composable
fun PlaybackSlider(
    positionMs: () -> Long,
    durationMs: () -> Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val readPosition by rememberUpdatedState(positionMs)
    val readDuration by rememberUpdatedState(durationMs)
    var position by remember { mutableLongStateOf(positionMs()) }
    var duration by remember { mutableLongStateOf(durationMs()) }
    var dragging by remember { mutableStateOf<Float?>(null) } // 끄는 중인 위치 (0..1)

    LaunchedEffect(Unit) {
        while (true) {
            duration = readDuration()
            if (dragging == null) position = readPosition()
            delay(250L)
        }
    }

    val fraction = dragging ?: if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val shown = dragging?.let { (it * duration).toLong() } ?: position

    Column(modifier.padding(horizontal = 12.dp)) {
        Slider(
            value = fraction,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                val f = dragging
                if (f != null && duration > 0) {
                    val target = (f * duration).toLong()
                    onSeek(target)
                    position = target
                }
                dragging = null
            },
            enabled = duration > 0,
            modifier = Modifier.width(240.dp),
        )
        Text(
            "${formatTime(shown)} / ${formatTime(duration)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.End),
        )
    }
}

/** 밀리초 → "m:ss" (1시간 이상이면 "h:mm:ss"). */
private fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** 고를 수 있는 재생 속도 (정상 속도 대비 배율). */
val PLAYBACK_SPEEDS = listOf(0.5f, 0.6f, 0.7f, 0.8f, 0.9f, 1.0f, 1.5f, 2.0f)

/** 속도 글자: 1.0 → "1.0", 0.5 → "0.5". */
fun speedText(s: Float): String = "%.1f".format(java.util.Locale.US, s)

/**
 * 음악·동영상 재생기 공용: 재생 속도와 구간 반복 (A-B 반복).
 * [position] 지금 위치, [duration] 길이, [seek] 위치 이동 (재생/일시정지 상태는 그대로), [applySpeed] 재생기에 속도 적용.
 * 구간 반복 중에는 0.05초마다 위치를 보고, 종료 위치에 닿으면 시작 위치로 되돌림 (반복 종료를 누를 때까지 무한).
 * 곡·동영상이 바뀌면 [clearLoop] (구간은 그 파일에만 해당), 속도는 그대로 이어짐.
 */
class PlaybackTuner(
    private val position: () -> Long,
    private val duration: () -> Long,
    private val seek: (Long) -> Unit,
    private val applySpeed: (Float) -> Unit,
    /** 위치 이동이 되는 파일인지 (안 되면 구간 반복을 쓸 수 없음). */
    val canSeek: () -> Boolean = { true },
) {
    var speed by androidx.compose.runtime.mutableFloatStateOf(1f)
        private set
    var loopStart by mutableStateOf<Long?>(null)
        private set
    var loopEnd by mutableStateOf<Long?>(null)
        private set
    val looping: Boolean get() = loopStart != null && loopEnd != null

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            val a = loopStart ?: return
            val b = loopEnd ?: return
            if (position() >= b) seek(a)
            handler.postDelayed(this, 50L)
        }
    }

    fun changeSpeed(s: Float) {
        speed = s
        applySpeed(s)
    }

    /** 지금 위치를 시작 위치로. 이미 지정한 종료 위치가 그보다 앞이면 종료 위치는 지움. */
    fun markStart() {
        val p = position()
        loopStart = p
        loopEnd?.let { if (it <= p + MIN_LOOP_MS) loopEnd = null }
        restart()
    }

    /**
     * 지금 위치를 종료 위치로 (시작을 안 정했으면 처음부터). 시작과 너무 가까우면 (0.5초 미만) false.
     * 시작·종료가 모두 정해지면 바로 시작 위치로 가서 반복 시작.
     */
    fun markEnd(): Boolean {
        val d = duration()
        var p = position()
        // 파일 끝에 딱 맞추면 끝나서 다음 곡으로 넘어갈 수 있어 조금 앞으로
        if (d > 0) p = p.coerceAtMost(d - 250L)
        val a = loopStart ?: 0L
        if (p < a + MIN_LOOP_MS) return false
        loopStart = a
        loopEnd = p
        seek(a)
        restart()
        return true
    }

    /** 구간 반복 끝 (그 자리에서 계속 재생). */
    fun clearLoop() {
        loopStart = null
        loopEnd = null
        handler.removeCallbacks(tick)
    }

    private fun restart() {
        handler.removeCallbacks(tick)
        if (looping) handler.post(tick)
    }

    fun release() = clearLoop()

    companion object {
        const val MIN_LOOP_MS = 500L
    }
}

/**
 * 메뉴 안의 "재생 속도 · 구간 반복" 부분 (음악·동영상 공용, 재생 위치 슬라이더 바로 아래).
 *  - [재생 속도: 1.0배 ▾] 를 누르면 0.5 ~ 2.0 버튼 8개 (지금 속도는 색칠).
 *  - [시작 지정] [종료 지정] [반복 종료] + 상태 줄 ("🔁 1:23 ~ 2:34 구간 반복 중").
 */
@Composable
fun PlaybackTuningItems(t: PlaybackTuner) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var open by remember { mutableStateOf(false) }
    androidx.compose.material3.DropdownMenuItem(
        text = {
            Text(
                androidx.compose.ui.res.stringResource(com.example.clock.R.string.play_speed, speedText(t.speed)),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        leadingIcon = {
            androidx.compose.material3.Icon(
                androidx.compose.material.icons.Icons.Filled.Speed, contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        },
        trailingIcon = {
            androidx.compose.material3.Icon(
                if (open) androidx.compose.material.icons.Icons.Filled.ArrowDropUp
                else androidx.compose.material.icons.Icons.Filled.ArrowDropDown,
                contentDescription = null,
            )
        },
        onClick = { open = !open },
    )
    if (open) {
        Column(Modifier.padding(horizontal = 12.dp).width(240.dp)) {
            PLAYBACK_SPEEDS.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { s ->
                        val selected = kotlin.math.abs(t.speed - s) < 0.01f
                        val pad = PaddingValues(horizontal = 2.dp, vertical = 4.dp)
                        val label: @Composable () -> Unit = { Text(speedText(s), fontSize = 14.sp, maxLines = 1) }
                        if (selected) {
                            androidx.compose.material3.Button(onClick = { t.changeSpeed(s) }, contentPadding = pad, modifier = Modifier.weight(1f)) { label() }
                        } else {
                            androidx.compose.material3.OutlinedButton(onClick = { t.changeSpeed(s) }, contentPadding = pad, modifier = Modifier.weight(1f)) { label() }
                        }
                    }
                }
            }
        }
    }
    // 구간 반복 (위치 이동이 안 되는 파일이면 버튼 끔. 불러오는 중에 바뀌므로 0.5초마다 확인)
    val a = t.loopStart
    val b = t.loopEnd
    var seekable by remember { mutableStateOf(t.canSeek()) }
    LaunchedEffect(t) {
        while (true) {
            seekable = t.canSeek()
            if (!seekable && (t.loopStart != null || t.loopEnd != null)) t.clearLoop()
            delay(500L)
        }
    }
    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp).width(240.dp)) {
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val pad = PaddingValues(horizontal = 2.dp, vertical = 6.dp)
            @Composable fun label(s: String) =
                Text(s, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 2, textAlign = TextAlign.Center)
            androidx.compose.material3.OutlinedButton(
                onClick = { t.markStart() }, enabled = seekable, contentPadding = pad, modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                label(
                    if (a == null) androidx.compose.ui.res.stringResource(com.example.clock.R.string.loop_start)
                    else androidx.compose.ui.res.stringResource(com.example.clock.R.string.loop_start_at, formatTime(a)),
                )
            }
            androidx.compose.material3.OutlinedButton(
                onClick = {
                    if (!t.markEnd()) {
                        android.widget.Toast.makeText(context, com.example.clock.R.string.loop_too_short, android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                enabled = seekable, contentPadding = pad, modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                label(
                    if (b == null) androidx.compose.ui.res.stringResource(com.example.clock.R.string.loop_end)
                    else androidx.compose.ui.res.stringResource(com.example.clock.R.string.loop_end_at, formatTime(b)),
                )
            }
            androidx.compose.material3.OutlinedButton(
                onClick = { t.clearLoop() }, enabled = a != null || b != null,
                contentPadding = pad, modifier = Modifier.weight(1f).fillMaxHeight(),
            ) { label(androidx.compose.ui.res.stringResource(com.example.clock.R.string.loop_stop)) }
        }
        Text(
            when {
                !seekable -> androidx.compose.ui.res.stringResource(com.example.clock.R.string.loop_unseekable)
                a != null && b != null ->
                    androidx.compose.ui.res.stringResource(com.example.clock.R.string.loop_on, formatTime(a), formatTime(b))
                a != null -> androidx.compose.ui.res.stringResource(com.example.clock.R.string.loop_need_end)
                else -> androidx.compose.ui.res.stringResource(com.example.clock.R.string.loop_hint)
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (a != null && b != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
