package com.gskim.couplelook.ui

import android.app.Application
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import com.gskim.couplelook.R

/**
 * 시계 앱 안에서 음악을 재생한다.
 * 화면 회전에도 끊기지 않도록 ViewModel 에 둔다 (화면이 다시 만들어져도 재생기는 그대로).
 * 여러 곡이면 차례로 재생하고 끝나면 처음부터 반복, 한 곡이면 그 곡을 반복.
 */
class MusicViewModel(app: Application) : AndroidViewModel(app), MediaPanelSource {
    data class Track(val uri: Uri, val name: String)

    var tracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var index by mutableIntStateOf(0)
        private set
    override var isPlaying by mutableStateOf(false)
        private set

    // ───── 전용 상세 메뉴 (VideoControls.kt 의 MediaPanelSource) ─────
    override val panelTitles: List<String> get() = tracks.map { it.name }
    override val panelIndex: Int get() = index
    override val canCapture: Boolean get() = false // 음악은 화면이 없음
    override fun capture(): String? = null
    /** 소리 속도 한계: 처음엔 8배, 폰이 거절하면 실제로 되는 속도로 낮춤 (곡의 샘플레이트에 따라 다름). */
    private var speedLimit by androidx.compose.runtime.mutableFloatStateOf(8f)
    override val maxSpeed: Float get() = speedLimit

    /** 현재 곡만 무한 반복 (앱을 다시 켜면 꺼짐). */
    override var repeatOne by mutableStateOf(false)
        private set

    override fun toggleRepeatOne() {
        repeatOne = !repeatOne
        if (prepared) player?.isLooping = tracks.size == 1 || repeatOne
    }

    /** 고속 전진(1) · 후진(-1) · 꺼짐(0). 0.2초마다 2초씩 (약 10배). */
    override var scan by mutableIntStateOf(0)
        private set
    private var scanResume = false
    private var scanPos = 0L
    private val scanHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val scanTick = object : Runnable {
        override fun run() {
            val mp = player
            if (mp == null || !prepared) return stopScan(resume = false)
            val d = durationMs()
            var target = scanPos + scan * 2_000L
            var end = false
            if (target <= 0L) { target = 0L; end = true }
            if (d > 0 && target >= d - 500L) { target = d - 500L; end = true }
            scanPos = target
            mp.seekTo(target, MediaPlayer.SEEK_CLOSEST_SYNC)
            if (end) stopScan(resume = scan < 0 || scanResume) else scanHandler.postDelayed(this, 200L)
        }
    }

    override fun toggleScan(dir: Int) {
        val mp = player ?: return
        if (!prepared) return
        if (scan == dir) return stopScan(resume = scanResume)
        if (scan == 0) {
            scanResume = mp.isPlaying
            scanPos = positionMs()
        }
        if (tuner.playing) tuner.togglePlay()
        scan = dir
        if (mp.isPlaying) {
            mp.pause()
            isPlaying = false
        }
        scanHandler.removeCallbacks(scanTick)
        scanHandler.post(scanTick)
    }

    private fun stopScan(resume: Boolean) {
        scanHandler.removeCallbacks(scanTick)
        scan = 0
        if (resume && prepared) {
            player?.start()
            isPlaying = true
        }
    }

    private var player: MediaPlayer? = null
    private var prepared = false
    private var pausedByApp = false // 앱을 나가서 멈춘 경우 → 돌아오면 이어서 재생
    private var volumeFactor = 1f   // 잠들기 타이머가 끝나기 전 서서히 줄임 (1 = 그대로)

    /** 소리 크기 배율 (0~1). 잠들기 타이머가 끝나기 30초 전부터 줄임. 다음 곡에도 그대로 적용. */
    fun setVolumeFactor(f: Float) {
        volumeFactor = f.coerceIn(0f, 1f)
        if (prepared) player?.setVolume(volumeFactor, volumeFactor)
    }

    /** 잠들기 타이머가 끝났을 때: 나오고 있으면 일시정지 ([재생] 으로 다시 들을 수 있음). */
    fun pauseIfPlaying() {
        val mp = player ?: return
        if (prepared && mp.isPlaying) {
            mp.pause()
            isPlaying = false
        }
        pausedByApp = false
    }

    private val context: Context get() = getApplication()

    /** 재생 속도 · 구간 반복. 속도는 다음 곡에도 그대로, 구간은 곡이 바뀌면 지움. */
    override val tuner = PlaybackTuner(
        position = ::positionMs,
        duration = ::durationMs,
        seek = ::seekTo,
        applySpeed = { player?.let { mp -> if (prepared) applySpeed(mp) } },
    )

    /**
     * 재생기에 [PlaybackTuner.speed] 적용. MediaPlayer 는 속도를 바꾸면 일시정지 중이어도 재생을 시작하므로
     * 멈춰 있던 경우엔 다시 멈춤. 높낮이(음정)는 그대로.
     */
    private fun applySpeed(mp: MediaPlayer) {
        val wasPlaying = mp.isPlaying
        // 폰이 거절하면 (오류 또는 적용 안 됨) 0.5배씩 낮춰 다시 → 되는 속도를 한계로 기억
        var s = tuner.speed.coerceAtMost(speedLimit)
        while (true) {
            val ok = runCatching {
                mp.playbackParams = mp.playbackParams.setSpeed(s).setPitch(1f)
                kotlin.math.abs(mp.playbackParams.speed - s) < 0.01f
            }.getOrDefault(false)
            if (ok || s <= 1f) break
            s -= 0.5f
        }
        if (s < tuner.speed) {
            android.util.Log.i("Music", "재생 속도 ${tuner.speed}배 안 됨 → ${s}배 (한계)")
            if (s > 1f) speedLimit = s
            tuner.settleSpeed(s)
        }
        if (!wasPlaying && mp.isPlaying) mp.pause()
    }

    /** 새 곡 목록으로 바꾸고 첫 곡부터 재생. */
    fun play(uris: List<Uri>) {
        if (uris.isEmpty()) return
        SleepTimer.releaseSoundOff()
        tracks = uris.map { Track(it, displayName(it)) }
        tuner.clearLoop() // 새 곡 목록: 구간 반복 지움 (속도는 그대로)
        startAt(0, failures = 0)
    }

    override fun togglePause() {
        val mp = player ?: return
        if (!prepared) return
        if (scan != 0) stopScan(resume = false)
        if (mp.isPlaying) {
            mp.pause()
            isPlaying = false
        } else {
            SleepTimer.releaseSoundOff() // 잠들기 타이머로 꺼진 뒤 다시 듣는 것
            mp.start()
            isPlaying = true
        }
        pausedByApp = false
    }

    fun next() {
        if (tracks.isNotEmpty()) startAt((index + 1) % tracks.size, failures = 0)
    }

    /** 현재 곡의 재생 위치 (밀리초, 준비 전이면 0). */
    override fun positionMs(): Long = if (prepared) player?.currentPosition?.toLong() ?: 0L else 0L

    /** 현재 곡의 길이 (밀리초, 모르면 0). */
    override fun durationMs(): Long = if (prepared) player?.duration?.toLong()?.coerceAtLeast(0L) ?: 0L else 0L

    /** 현재 곡의 [ms] 위치로 이동. */
    override fun seekTo(ms: Long) {
        if (prepared) player?.seekTo(ms.toInt())
    }

    /** 재생을 멈추고 곡 목록을 비운다. */
    fun stop() {
        tuner.clearLoop()
        release()
        tracks = emptyList()
        isPlaying = false
        pausedByApp = false
    }

    /** 앱이 화면에서 사라질 때 (홈 버튼 등). */
    fun onAppHidden() {
        if (player?.isPlaying == true) {
            player?.pause()
            isPlaying = false
            pausedByApp = true
        }
    }

    /** 앱으로 돌아왔을 때. */
    fun onAppShown() {
        if (pausedByApp && prepared) {
            player?.start()
            isPlaying = true
        }
        pausedByApp = false
    }

    private fun startAt(i: Int, failures: Int) {
        release()
        if (tracks.isEmpty()) return
        if (failures >= tracks.size) { // 모든 곡이 재생 실패 → 목록을 비워 메뉴에 남지 않게
            isPlaying = false
            tuner.clearLoop()
            tracks = emptyList()
            pausedByApp = false
            Toast.makeText(context, R.string.music_failed, Toast.LENGTH_SHORT).show()
            return
        }
        if (i != index || failures > 0) tuner.clearLoop()
        index = i
        val mp = MediaPlayer()
        player = mp
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            mp.setDataSource(context, tracks[i].uri)
            mp.isLooping = tracks.size == 1 || repeatOne
            mp.setOnPreparedListener {
                prepared = true
                it.setVolume(volumeFactor, volumeFactor)
                it.start()
                if (tuner.speed != 1f) applySpeed(it)
                isPlaying = true
            }
            mp.setOnCompletionListener { startAt((index + 1) % tracks.size, failures = 0) }
            mp.setOnErrorListener { _, _, _ ->
                startAt((index + 1) % tracks.size, failures + 1)
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            startAt((i + 1) % tracks.size, failures + 1)
        }
    }

    private fun release() {
        if (scan != 0) stopScan(resume = false)
        player?.release()
        player = null
        prepared = false
    }

    private fun displayName(uri: Uri): String = queryDisplayName(context, uri)

    override fun onCleared() {
        tuner.release()
        release()
        isPlaying = false
    }
}

/**
 * 음악 고르기 창 (여러 곡 가능). 메뉴가 닫혀도 결과를 받을 수 있도록 메뉴 바깥(버튼 쪽)에서 만들어 둔다.
 * 돌려주는 함수를 부르면 창이 열림.
 */
@Composable
fun rememberMusicPicker(music: MusicViewModel): () -> Unit {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) music.play(uris)
    }
    return remember(picker) { { picker.launch("audio/*") } }
}

/**
 * [배경 ▾] 메뉴의 "음악" 구역.
 * 곡이 없으면 [음악 선택] 만, 있으면 현재 곡 + 재생 위치 슬라이더 / 재생·일시정지 / 다음 곡 / 다른 음악 선택 / 끄기.
 * [onPick]: 고르기 창 열기. [close]: 메뉴 닫기.
 */
@Composable
fun MusicItems(music: MusicViewModel, onPick: () -> Unit, close: () -> Unit) {
    if (music.tracks.isEmpty()) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.music_pick)) },
            leadingIcon = { Icon(Icons.Filled.LibraryMusic, contentDescription = null) },
            onClick = {
                close()
                onPick()
            },
        )
        return
    }
    run {
            music.tracks.getOrNull(music.index)?.let { track ->
                CurrentFileItem(music.index, music.tracks.size, track.name)
                // 재생 위치 슬라이더 (곡이 바뀌면 새로 읽도록 곡 번호를 키로)
                androidx.compose.runtime.key(music.index) {
                    PlaybackSlider(
                        positionMs = music::positionMs,
                        durationMs = music::durationMs,
                        onSeek = music::seekTo,
                    )
                }
                PlaybackTuningItems(music.tuner)
            }
            DropdownMenuItem(
                text = { Text(stringResource(if (music.isPlaying) R.string.music_pause else R.string.music_play)) },
                leadingIcon = {
                    Icon(if (music.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null)
                },
                onClick = { music.togglePause() },
            )
            if (music.tracks.size > 1) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.music_next)) },
                    leadingIcon = { Icon(Icons.Filled.SkipNext, contentDescription = null) },
                    onClick = { music.next() },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.music_pick_other)) },
                leadingIcon = { Icon(Icons.Filled.LibraryMusic, contentDescription = null) },
                onClick = {
                    close()
                    onPick()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.music_stop)) },
                leadingIcon = { Icon(Icons.Filled.MusicOff, contentDescription = null) },
                onClick = {
                    close()
                    music.stop()
                },
            )
    }
}
