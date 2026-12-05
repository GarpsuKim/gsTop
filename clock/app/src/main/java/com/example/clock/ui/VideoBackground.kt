package com.example.clock.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material3.Checkbox
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.AndroidViewModel
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.clock.R

/**
 * 배경(동영상) 재생기. 화면 회전에도 끊기지 않도록 ViewModel 에 둔다.
 * 여러 동영상을 차례로 이어서 재생하고, 끝나면 처음부터 반복.
 */
class VideoBackgroundViewModel(app: Application) : AndroidViewModel(app) {
    private var exo: ExoPlayer? = null
    private var current: List<String> = emptyList()

    /** 지금 나오는 동영상 번호 (메뉴에 파일 이름 표시용). */
    var currentIndex by mutableIntStateOf(0)
        private set

    /** 재생기 (처음 쓸 때 만든다). */
    val player: ExoPlayer
        get() = exo ?: ExoPlayer.Builder(getApplication())
            // 색인 없는 조각 MP4 도 위치 이동·길이 표시가 되게 (FragmentIndex.kt)
            .setMediaSourceFactory(
                androidx.media3.exoplayer.source.DefaultMediaSourceFactory(
                    getApplication<Application>(), SeekableFragmentsExtractorsFactory(getApplication<Application>()),
                ),
            )
            .build().also { p ->
            exo = p
            p.addListener(object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    // 다른 동영상으로 넘어가면 그 동영상의 구간을 불러옴 (구간play 는 꺼짐, 같은 동영상 반복은 그대로)
                    currentIndex = p.currentMediaItemIndex
                    tuner.setKey(current.getOrNull(currentIndex))
                }
            })
        }

    /**
     * 목록이 바뀌었을 때만 처음부터 다시 재생 (회전 등으로 다시 불려도 이어서 재생).
     * [repeat]: true = 목록 전체 무한 반복, false = 한 번씩만 재생하고 마지막 화면에서 멈춤.
     */
    fun setPlaylist(uris: List<String>, sound: Boolean, repeat: Boolean) {
        val p = player
        p.repeatMode = if (repeat) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
        if (uris != current) {
            current = uris
            currentIndex = 0
            tuner.setKey(uris.firstOrNull())
            p.setMediaItems(uris.map { MediaItem.fromUri(it) })
            p.prepare()
            p.playWhenReady = true
        } else if (repeat && p.playbackState == Player.STATE_ENDED) {
            // 반복을 끈 채로 끝까지 재생된 뒤 다시 켜면 처음부터 다시 시작
            p.seekTo(0, 0L)
            p.play()
        }
        this.sound = sound
        applyVolume()
    }

    /** 설정의 [소리] 켜짐 여부 (마지막으로 받은 값). */
    private var sound = true

    /** 잠들기 타이머 배율 (1 = 그대로, 0 = 소리 없음). */
    private var volumeFactor = 1f

    /** 잠들기 타이머가 끝나기 전 서서히 줄이고, 끝나면 0 (다시 소리를 켜기 전까지). */
    fun setVolumeFactor(f: Float) {
        volumeFactor = f.coerceIn(0f, 1f)
        applyVolume()
    }

    private fun applyVolume() {
        exo?.volume = (if (sound) 1f else 0f) * volumeFactor
    }

    /** 지금 재생 중인 동영상의 위치 (밀리초). */
    fun positionMs(): Long = exo?.currentPosition ?: 0L

    /** 지금 재생 중인 동영상의 길이 (밀리초, 모르면 0). */
    fun durationMs(): Long = exo?.duration?.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L

    /** 지금 동영상의 [ms] 위치로 이동 (끝까지 재생돼 멈춘 상태였으면 다시 재생). */
    fun seekTo(ms: Long) {
        val p = exo ?: return
        p.seekTo(ms)
        p.play()
    }

    /** 재생 속도 · 구간 반복 (구간 5개, 동영상마다 저장). 속도는 다음 동영상에도 그대로 (재생기가 기억). */
    val tuner = PlaybackTuner(
        position = ::positionMs,
        duration = ::durationMs,
        seek = { ms -> exo?.seekTo(ms) },
        applySpeed = { s -> player.setPlaybackSpeed(s) },
        // 길이 정보가 없는 파일 등은 위치 이동이 안 됨 (이동하면 처음으로 감) → 구간 반복 끔
        canSeek = { exo?.isCurrentMediaItemSeekable == true },
        store = SegmentStore(app), // 동영상 파일마다 구간 5개를 저장
    )

    /** 배경(동영상)이 화면에 없을 때: 멈추고 목록 비우기. */
    fun clear() {
        if (current.isEmpty()) return
        current = emptyList()
        tuner.setKey(null)
        exo?.run {
            stop()
            clearMediaItems()
        }
    }

    fun onAppShown() {
        if (current.isNotEmpty()) exo?.play()
    }

    fun onAppHidden() {
        exo?.pause()
    }

    override fun onCleared() {
        tuner.release()
        exo?.release()
        exo = null
    }
}

/**
 * 동영상 배경 (컨트롤 없음). [fit] = true 면 동영상 전체가 보이게 (위아래·좌우가 잘리지 않음, 남는 곳은 검은 띠),
 * false 면 비율 유지하며 화면을 꽉 채움 (넘치는 부분은 잘림).
 */
@Composable
fun VideoBackground(
    vm: VideoBackgroundViewModel,
    uris: List<String>,
    sound: Boolean,
    repeat: Boolean,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(uris, sound, repeat) { vm.setPlaylist(uris, sound, repeat) }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            (LayoutInflater.from(ctx).inflate(R.layout.background_player_view, null) as PlayerView).apply {
                player = vm.player
            }
        },
        // 화면 밖으로 잘리지 않게 동영상 전체를 보여줌 (비율 유지, 남는 위아래·좌우는 검은 띠)
        update = { it.resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT },
        onRelease = { it.player = null },
    )
}

/**
 * 배경 동영상 고르기 창 (여러 개 = 연속 재생). 고른 동영상은 복사하지 않고 원본 읽기 권한만 저장 (앱을 다시 켜도 유지).
 * 메뉴가 닫혀도 결과를 받을 수 있도록, 메뉴 바깥(버튼 쪽)에서 만들어 둔다. 돌려주는 함수를 부르면 창이 열림.
 */
@Composable
fun rememberVideoPicker(settings: ClockSettings, onSettingsChange: (ClockSettings) -> Unit): () -> Unit {
    val context = LocalContext.current
    val latestSettings by rememberUpdatedState(settings)
    val latestOnChange by rememberUpdatedState(onSettingsChange)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult // 선택 취소
        val resolver = context.contentResolver
        // 앱을 다시 켜도 읽을 수 있도록 권한 유지 요청, 이전 목록의 권한은 반납
        val kept = uris.filter { uri ->
            runCatching {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }.isSuccess
        }
        latestSettings.videoUris.map(Uri::parse).filter { it !in kept }.forEach { old ->
            runCatching { resolver.releasePersistableUriPermission(old, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        if (kept.isEmpty()) {
            Toast.makeText(context, R.string.video_failed, Toast.LENGTH_SHORT).show()
        } else {
            // 동영상을 고르면 그보다 위에 있는 인터넷 배경은 끔 (고른 동영상이 바로 보이게)
            latestOnChange(latestSettings.copy(videoUris = kept.map(Uri::toString), webUrl = ""))
        }
    }
    return remember(picker) { { picker.launch(arrayOf("video/*")) } }
}

/**
 * [배경 ▾] 메뉴의 "동영상" 구역: 지금 파일 / 재생 위치 슬라이더 / 동영상 선택 / 무한 반복 / 소리 / 끄기.
 * [vm]: 재생 위치 슬라이더용 재생기 (null 이면 슬라이더 없음). [onPick]: 고르기 창 열기. [close]: 메뉴 닫기.
 */
@Composable
fun VideoBackgroundItems(
    settings: ClockSettings,
    onSettingsChange: (ClockSettings) -> Unit,
    vm: VideoBackgroundViewModel?,
    onPick: () -> Unit,
    close: () -> Unit,
) {
    val context = LocalContext.current
    val active = settings.videoUris.isNotEmpty()
    // 인터넷 배경이 켜져 있으면 동영상은 화면에 없고 재생도 멈춰 있음
    val playing = active && normalizeWebUrl(settings.webUrl) == null
    run {
            // 지금(가장 최근) 동영상 파일 이름
            if (active) {
                val names = remember(settings.videoUris) {
                    settings.videoUris.map { queryDisplayName(context, Uri.parse(it)) }
                }
                val i = (vm?.currentIndex ?: 0).coerceIn(0, names.lastIndex)
                CurrentFileItem(i, names.size, names[i])
            }
            // 재생 위치 슬라이더 (여러 동영상이면 지금 나오는 동영상 기준)
            if (playing && vm != null) {
                PlaybackSlider(
                    positionMs = vm::positionMs,
                    durationMs = vm::durationMs,
                    onSeek = vm::seekTo,
                )
                PlaybackTuningItems(vm.tuner)
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.video_pick), style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = { Icon(Icons.Filled.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = if (active) {
                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                } else null,
                onClick = {
                    close()
                    onPick()
                },
            )
            // 무한 반복 On/Off (동영상을 고르기 전에도 정할 수 있게 항상 표시)
            DropdownMenuItem(
                text = { Text(stringResource(R.string.video_repeat), style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = {
                    Icon(
                        if (settings.videoRepeat) Icons.Filled.Repeat else Icons.Filled.RepeatOne,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                trailingIcon = {
                    Checkbox(
                        checked = settings.videoRepeat,
                        onCheckedChange = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = { onSettingsChange(settings.copy(videoRepeat = !settings.videoRepeat)) },
            )
            if (active) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.video_sound), style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = {
                        Icon(
                            if (settings.videoSound) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    trailingIcon = if (settings.videoSound) {
                        { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    } else null,
                    onClick = { onSettingsChange(settings.copy(videoSound = !settings.videoSound)) },
                )
            }
            // 끄기 (항상 표시, 동영상이 없으면 흐리게)
            DropdownMenuItem(
                text = { Text(stringResource(R.string.video_off), style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = { Icon(Icons.Filled.VideocamOff, contentDescription = null, modifier = Modifier.size(18.dp)) },
                enabled = active,
                onClick = {
                    close()
                    settings.videoUris.forEach {
                        runCatching {
                            context.contentResolver.releasePersistableUriPermission(
                                Uri.parse(it), Intent.FLAG_GRANT_READ_URI_PERMISSION,
                            )
                        }
                    }
                    onSettingsChange(settings.copy(videoUris = emptyList()))
                },
            )
    }
}

/**
 * 다른 앱에서 곧바로 받은 동영상의 복사본 (앱 안 저장소 files/shared_videos/번호/원래이름).
 * "사진 및 동영상" 권한이 없거나 갤러리 밖(다른 앱 전용) 주소일 때만 씀: 공유받은 주소의 임시 권한은
 * 앱을 다시 켜면 사라져서 복사해 둠. 새로 받으면 이전 복사본은 지움.
 * 동영상 배경을 끄거나 다른 동영상·배경으로 바꾸면 [exclusiveBackground] 가 지움.
 */
object SharedVideoStore {
    private const val DIR = "shared_videos"

    private fun dir(context: android.content.Context) = java.io.File(context.filesDir, DIR)

    /** 이 동영상 주소가 복사본인지. */
    fun isShared(uri: String): Boolean = uri.startsWith("file:") && uri.contains("/$DIR/")

    fun clear(context: android.content.Context) {
        runCatching { dir(context).deleteRecursively() }
    }

    /** [uris] 를 복사하고 복사본 파일 목록을 돌려줌 (하나도 못 하면 빈 목록, 이전 복사본은 그대로). */
    suspend fun copy(context: android.content.Context, uris: List<Uri>): List<java.io.File> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val tmp = java.io.File(context.filesDir, DIR + "_new").apply {
                deleteRecursively()
                mkdirs()
            }
            val resolver = context.contentResolver
            val names = mutableListOf<String>() // "번호/이름.확장자"
            uris.forEachIndexed { i, uri ->
                runCatching {
                    val ext = android.webkit.MimeTypeMap.getSingleton()
                        .getExtensionFromMimeType(resolver.getType(uri)) ?: "mp4"
                    val base = queryDisplayName(context, uri).ifBlank { "video" }
                        .replace(Regex("[\\/:*?\"<>|\n]"), "_")
                    val rel = "$i/$base.$ext"
                    val f = java.io.File(tmp, rel).apply { parentFile?.mkdirs() }
                    resolver.openInputStream(uri)!!.use { input -> f.outputStream().use { input.copyTo(it) } }
                    names += rel
                }.onFailure { java.io.File(tmp, i.toString()).deleteRecursively() }
            }
            if (names.isEmpty()) {
                tmp.deleteRecursively()
                return@withContext emptyList()
            }
            clear(context)
            tmp.renameTo(dir(context))
            names.map { java.io.File(dir(context), it) }
        }
}
