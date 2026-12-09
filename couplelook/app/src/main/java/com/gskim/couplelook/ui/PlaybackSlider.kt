package com.gskim.couplelook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.ui.graphics.graphicsLayer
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

/** 구간 하나: [start]·[end] 밀리초 (정하지 않았으면 null), [on] = [구간play] 때 재생할지. */
data class PlaySegment(val start: Long? = null, val end: Long? = null, val on: Boolean = true) {
    val complete: Boolean get() = start != null && end != null
}

/** 구간 저장소 (동영상 파일마다 구간 5개를 기억). */
class SegmentStore(context: android.content.Context) {
    private val prefs = context.getSharedPreferences("play_segments", android.content.Context.MODE_PRIVATE)

    fun load(key: String): List<PlaySegment> {
        val arr = runCatching { org.json.JSONArray(prefs.getString(key.hashCode().toString(), "[]")) }.getOrDefault(org.json.JSONArray())
        return List(PlaybackTuner.SEGMENTS) { i ->
            arr.optJSONObject(i)?.let { o ->
                PlaySegment(
                    o.optLong("s", -1L).takeIf { it >= 0 },
                    o.optLong("e", -1L).takeIf { it >= 0 },
                    o.optBoolean("on", true),
                )
            } ?: PlaySegment()
        }
    }

    fun save(key: String, list: List<PlaySegment>) {
        val arr = org.json.JSONArray()
        list.forEach { arr.put(org.json.JSONObject().put("s", it.start ?: -1L).put("e", it.end ?: -1L).put("on", it.on)) }
        val k = key.hashCode().toString()
        prefs.edit().apply { if (list.all { it == PlaySegment() }) remove(k) else putString(k, arr.toString()) }.apply()
    }
}

/**
 * 음악·동영상 재생기 공용: 재생 속도와 구간 반복 (구간 5개).
 * [position] 지금 위치, [duration] 길이, [seek] 위치 이동 (재생/일시정지 상태는 그대로), [applySpeed] 재생기에 속도 적용.
 *  - 재생 중에 [구간 시작] → 빈 구간(1→5 순서)의 시작, [구간 종료] → 그 구간의 끝을 지금 위치로 저장.
 *  - 구간마다 On/Off. [구간play] 를 켜면 On 인 구간들을 1→5 순서로 이어서 재생하고, 끝나면 처음 구간부터 다시 (무한),
 *    [구간play] 를 다시 누를 때까지. 0.05초마다 위치를 보고 구간 끝에 닿으면 다음 구간 시작으로 이동.
 *  - [store] 와 [setKey] 를 쓰면 파일마다 구간을 저장 (동영상). 없으면 파일이 바뀔 때 [clearLoop] 로 지움 (음악).
 */
class PlaybackTuner(
    private val position: () -> Long,
    private val duration: () -> Long,
    private val seek: (Long) -> Unit,
    private val applySpeed: (Float) -> Unit,
    /** 위치 이동이 되는 파일인지 (안 되면 구간 반복을 쓸 수 없음). */
    val canSeek: () -> Boolean = { true },
    private val store: SegmentStore? = null,
) {
    var speed by androidx.compose.runtime.mutableFloatStateOf(1f)
        private set
    var segments by mutableStateOf(List(SEGMENTS) { PlaySegment() })
        private set
    /** [구간play] 켜짐. */
    var playing by mutableStateOf(false)
        private set
    /** [구간play] 중 지금 재생 중인 구간 번호 (0..4). */
    var currentSegment by mutableStateOf<Int?>(null)
        private set

    private var key: String? = null
    private var guardUntil = 0L

    /** 시작만 정하고 끝을 아직 안 정한 구간 번호. */
    val pending: Int? get() = segments.indexOfFirst { it.start != null && it.end == null }.takeIf { it >= 0 }

    private val playable: List<Int> get() = segments.indices.filter { segments[it].complete && segments[it].on }

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            if (!playing) return
            val list = playable
            if (list.isEmpty()) {
                stopPlay()
                return
            }
            val now = android.os.SystemClock.uptimeMillis()
            if (now >= guardUntil) {
                val cur = currentSegment?.takeIf { it in list } ?: list.first().also { jumpTo(it) }
                val seg = segments[cur]
                val pos = position()
                // 구간 끝에 닿았거나 (사용자가 옮겨서) 구간 밖이면 다음 구간으로
                if (pos >= seg.end!! || pos < seg.start!! - 1_500L) {
                    jumpTo(list[(list.indexOf(cur) + 1) % list.size])
                }
            }
            handler.postDelayed(this, 50L)
        }
    }

    private fun jumpTo(index: Int) {
        currentSegment = index
        segments[index].start?.let(seek)
        guardUntil = android.os.SystemClock.uptimeMillis() + 300L // 이동한 위치가 반영될 때까지 잠깐 기다림
    }

    fun changeSpeed(s: Float) {
        speed = s
        applySpeed(s)
    }

    /** 재생기가 실제로 받아들인 속도로 표시만 맞춤 (재생기에 다시 적용하지 않음). */
    fun settleSpeed(s: Float) {
        speed = s
    }

    private fun update(list: List<PlaySegment>) {
        segments = list
        key?.let { store?.save(it, list) }
        if (playing && playable.isEmpty()) stopPlay()
    }

    /** 지금 위치를 구간 시작으로: 시작만 정한 구간이 있으면 그 시작을 고치고, 없으면 빈 구간에. 다 찼으면 false. */
    fun markStart(): Boolean {
        val p = position()
        val i = pending ?: segments.indexOfFirst { it.start == null && it.end == null }.takeIf { it >= 0 } ?: return false
        update(segments.toMutableList().also { it[i] = PlaySegment(start = p, end = null, on = true) })
        return true
    }

    enum class EndResult { Ok, NoStart, TooShort }

    /** 지금 위치를 (시작만 정한) 구간의 끝으로. */
    fun markEnd(): EndResult {
        val i = pending ?: return EndResult.NoStart
        val d = duration()
        var p = position()
        // 파일 끝에 딱 맞추면 끝나서 다음 파일로 넘어갈 수 있어 조금 앞으로
        if (d > 0) p = p.coerceAtMost(d - 250L)
        val a = segments[i].start!!
        if (p < a + MIN_LOOP_MS) return EndResult.TooShort
        update(segments.toMutableList().also { it[i] = it[i].copy(end = p, on = true) })
        return EndResult.Ok
    }

    fun setOn(i: Int, on: Boolean) = update(segments.toMutableList().also { it[i] = it[i].copy(on = on) })

    fun clearSegment(i: Int) = update(segments.toMutableList().also { it[i] = PlaySegment() })

    /** [구간play] 켜기·끄기. 켤 구간이 없으면 false. */
    fun togglePlay(): Boolean {
        if (playing) {
            stopPlay()
            return true
        }
        val list = playable
        if (list.isEmpty()) return false
        playing = true
        jumpTo(list.first())
        handler.removeCallbacks(tick)
        handler.post(tick)
        return true
    }

    private fun stopPlay() {
        playing = false
        currentSegment = null
        handler.removeCallbacks(tick)
    }

    /** 파일이 바뀜 (동영상): 구간play 를 끄고 그 파일의 구간을 불러옴. */
    fun setKey(k: String?) {
        if (k == key) return
        stopPlay()
        key = k
        segments = k?.let { store?.load(it) } ?: List(SEGMENTS) { PlaySegment() }
    }

    /** 구간을 모두 지움 (음악: 곡이 바뀔 때). */
    fun clearLoop() {
        stopPlay()
        segments = List(SEGMENTS) { PlaySegment() }
    }

    fun release() = stopPlay()

    companion object {
        const val MIN_LOOP_MS = 500L
        const val SEGMENTS = 5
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
                androidx.compose.ui.res.stringResource(com.gskim.couplelook.R.string.play_speed, speedText(t.speed)),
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
    var seekable by remember { mutableStateOf(t.canSeek()) }
    LaunchedEffect(t) {
        while (true) {
            seekable = t.canSeek()
            if (!seekable && t.playing) t.togglePlay()
            delay(500L)
        }
    }
    val segs = t.segments
    val pending = t.pending
    fun toast(res: Int) = android.widget.Toast.makeText(context, res, android.widget.Toast.LENGTH_SHORT).show()
    Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp).width(240.dp)) {
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val pad = PaddingValues(horizontal = 2.dp, vertical = 6.dp)
            @Composable fun label(s: String) =
                Text(s, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 2, textAlign = TextAlign.Center)
            val mod = Modifier.weight(1f).fillMaxHeight()
            androidx.compose.material3.OutlinedButton(
                onClick = { if (!t.markStart()) toast(com.gskim.couplelook.R.string.seg_full) },
                enabled = seekable, contentPadding = pad, modifier = mod,
            ) { label(androidx.compose.ui.res.stringResource(com.gskim.couplelook.R.string.seg_start)) }
            androidx.compose.material3.OutlinedButton(
                onClick = {
                    when (t.markEnd()) {
                        PlaybackTuner.EndResult.NoStart -> toast(com.gskim.couplelook.R.string.seg_need_start)
                        PlaybackTuner.EndResult.TooShort -> toast(com.gskim.couplelook.R.string.loop_too_short)
                        PlaybackTuner.EndResult.Ok -> Unit
                    }
                },
                enabled = seekable && pending != null, contentPadding = pad, modifier = mod,
            ) { label(androidx.compose.ui.res.stringResource(com.gskim.couplelook.R.string.seg_end)) }
            val playLabel = androidx.compose.ui.res.stringResource(
                if (t.playing) com.gskim.couplelook.R.string.seg_play_stop else com.gskim.couplelook.R.string.seg_play,
            )
            val onPlay = { if (!t.togglePlay()) toast(com.gskim.couplelook.R.string.seg_none_on) }
            if (t.playing) {
                androidx.compose.material3.Button(onClick = onPlay, contentPadding = pad, modifier = mod) { label(playLabel) }
            } else {
                androidx.compose.material3.OutlinedButton(onClick = onPlay, enabled = seekable, contentPadding = pad, modifier = mod) { label(playLabel) }
            }
        }
        Text(
            when {
                !seekable -> androidx.compose.ui.res.stringResource(com.gskim.couplelook.R.string.loop_unseekable)
                t.playing -> androidx.compose.ui.res.stringResource(com.gskim.couplelook.R.string.seg_playing, (t.currentSegment ?: 0) + 1)
                pending != null -> androidx.compose.ui.res.stringResource(com.gskim.couplelook.R.string.seg_pending, pending + 1)
                else -> androidx.compose.ui.res.stringResource(com.gskim.couplelook.R.string.seg_hint)
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (t.playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 2.dp),
        )
        segs.forEachIndexed { i, seg ->
            val now = t.playing && t.currentSegment == i
            Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
                // 폭을 고정하지 않음: 글자 크기를 키운 폰에서도 "구간1" 의 숫자가 잘리지 않게
                Text(
                    androidx.compose.ui.res.stringResource(com.gskim.couplelook.R.string.seg_name, i + 1),
                    fontSize = 13.sp,
                    maxLines = 1,
                    softWrap = false,
                    color = if (now) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Unspecified,
                    modifier = Modifier.padding(end = 10.dp),
                )
                Text(
                    when {
                        seg.complete -> "${formatTime(seg.start!!)} ~ ${formatTime(seg.end!!)}"
                        seg.start != null -> "${formatTime(seg.start)} ~ …"
                        else -> "—"
                    },
                    fontSize = 13.sp,
                    maxLines = 2, // 글자를 키운 폰에서는 종료 시각이 둘째 줄로 (잘리지 않게)
                    color = if (now) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Unspecified,
                    modifier = Modifier.weight(1f),
                )
                if (seg.start != null) {
                    androidx.compose.material3.IconButton(onClick = { t.clearSegment(i) }, modifier = Modifier.size(32.dp)) {
                        androidx.compose.material3.Icon(
                            androidx.compose.material.icons.Icons.Filled.Close,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                androidx.compose.material3.Switch(
                    checked = seg.complete && seg.on,
                    onCheckedChange = { t.setOn(i, it) },
                    enabled = seg.complete,
                    modifier = Modifier.graphicsLayer { scaleX = 0.75f; scaleY = 0.75f },
                )
            }
        }
    }
}
