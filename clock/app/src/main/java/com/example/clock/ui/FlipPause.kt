package com.example.clock.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.clock.R

/** 화면이 바닥을 향한다고 보는 중력 값 (m/s², 아래로 9.8 중 이만큼 이상). */
private const val FACE_DOWN_Z = -8f

/** 이만큼 계속 엎어져 있어야 일시 정지 (집어 들다 잠깐 뒤집히는 것 무시). */
private const val FACE_DOWN_HOLD_MS = 800L

/**
 * 폰을 뒤집으면 (화면이 바닥을 향하게) 카메라 · 슬라이드쇼 · 동영상 · 음악을 일시 정지.
 * 일시 정지하는 동안 화면 가운데 [▶ 다시 재생] 임시 메뉴 → 누르면 멈췄던 것만 다시 재생.
 * 폰을 다시 바로 놓아도 저절로 재생하지 않음 (재생 버튼으로만).
 */
object FlipPause {
    /** 지금 화면이 바닥을 향함 (센서. 디버그 빌드는 adb 로도 바꿀 수 있음). */
    var faceDown by mutableStateOf(false)

    /** 뒤집어서 일시 정지한 상태 (재생 버튼이 보임). */
    var paused by mutableStateOf(false)
        private set

    private var wasVideo = false
    private var wasMusic = false
    private var wasSlides = false
    private var wasCamera = false

    /** 재생 중인 것만 멈추고 기억. 멈춘 것이 없으면 아무것도 안 함 (재생 버튼도 안 뜸). */
    fun pause(video: VideoBackgroundViewModel?, music: MusicViewModel?, slidesOn: Boolean, cameraOn: Boolean) {
        if (paused) return
        wasVideo = video?.shown == true && video.isPlaying
        if (wasVideo) video?.togglePause()
        wasMusic = music?.isPlaying == true
        if (wasMusic) music?.togglePause()
        wasSlides = slidesOn && !SlideshowUi.paused
        if (wasSlides) SlideshowUi.paused = true
        wasCamera = cameraOn && !CameraUi.paused
        if (wasCamera) CameraUi.paused = true
        paused = wasVideo || wasMusic || wasSlides || wasCamera
        Log.i(TAG, "뒤집힘 → 일시 정지: 동영상=$wasVideo 음악=$wasMusic 슬라이드쇼=$wasSlides 카메라=$wasCamera")
    }

    /** [▶ 다시 재생]: 멈췄던 것만 다시. */
    fun resume(video: VideoBackgroundViewModel?, music: MusicViewModel?) {
        if (!paused) return
        if (wasVideo && video?.isPlaying == false) video.togglePause()
        if (wasMusic && music?.isPlaying == false) music.togglePause()
        if (wasSlides) SlideshowUi.paused = false
        if (wasCamera) CameraUi.paused = false
        paused = false
        Log.i(TAG, "다시 재생")
    }

    /**
     * 뒤집어서 멈춘 것 중 하나라도 다른 버튼 (패널의 ▶ 등) 으로 다시 재생되면
     * → 나머지도 다시 재생하고 [다시 재생] 상자를 치움.
     */
    fun syncResumed(video: VideoBackgroundViewModel?, music: MusicViewModel?) {
        if (!paused) return
        val resumedElsewhere = (wasVideo && video?.isPlaying == true) ||
            (wasMusic && music?.isPlaying == true) ||
            (wasSlides && !SlideshowUi.paused) ||
            (wasCamera && !CameraUi.paused)
        if (resumedElsewhere) {
            Log.i(TAG, "다른 버튼으로 다시 재생됨 → 상자 치움")
            resume(video, music)
        }
    }

    const val TAG = "FlipPause"
}

/**
 * 앱이 화면에 보이는 동안만 중력 센서를 켜서 [FlipPause.faceDown] 을 갱신하고,
 * 엎어지면 일시 정지 (ClockScreen 에서 한 번 부름).
 */
@Composable
fun FlipPauseEffect(video: VideoBackgroundViewModel?, music: MusicViewModel?, slidesOn: Boolean, cameraOn: Boolean) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var downSince = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val down = e.values[2] < FACE_DOWN_Z
                val now = SystemClock.elapsedRealtime()
                if (down) {
                    if (downSince == 0L) downSince = now
                    if (!FlipPause.faceDown && now - downSince >= FACE_DOWN_HOLD_MS) FlipPause.faceDown = true
                } else {
                    downSince = 0L
                    if (FlipPause.faceDown) FlipPause.faceDown = false
                }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        val observer = LifecycleEventObserver { _, ev ->
            when (ev) {
                Lifecycle.Event.ON_START -> if (sensor != null) sm?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                Lifecycle.Event.ON_STOP -> sm?.unregisterListener(listener)
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            sm?.unregisterListener(listener)
        }
    }
    LaunchedEffect(FlipPause.faceDown) {
        if (FlipPause.faceDown) FlipPause.pause(video, music, slidesOn, cameraOn)
    }
    LaunchedEffect(FlipPause.paused, video?.isPlaying, music?.isPlaying, SlideshowUi.paused, CameraUi.paused) {
        FlipPause.syncResumed(video, music)
    }
}

/** 뒤집어서 일시 정지한 동안: 화면 가운데 [▶ 다시 재생]. */
@Composable
fun BoxScope.FlipPauseOverlay(onPlay: () -> Unit) {
    Column(
        Modifier
            .align(Alignment.Center)
            .background(Color(0xF21E1E1E), RoundedCornerShape(20.dp))
            .pointerInput(Unit) { detectTapGestures { } }
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        FilledIconButton(onClick = onPlay, modifier = Modifier.size(88.dp)) {
            Icon(Icons.Filled.PlayArrow, contentDescription = stringResource(R.string.flip_play), modifier = Modifier.size(56.dp))
        }
        Text(stringResource(R.string.flip_play), color = Color.White, fontSize = 18.sp)
        Text(stringResource(R.string.flip_hint), color = Color(0xFFBDBDBD), fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}
