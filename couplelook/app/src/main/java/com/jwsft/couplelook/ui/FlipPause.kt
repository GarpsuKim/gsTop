package com.jwsft.couplelook.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.jwsft.couplelook.auto.CctvPhase
import com.jwsft.couplelook.auto.CctvUi

/** 화면이 바닥을 향한다고 보는 중력 값 (m/s², 아래로 9.8 중 이만큼 이상). */
private const val FACE_DOWN_Z = -8f

/** 이만큼 계속 엎어져 + 깜깜해야 앱을 내림 (집어 들다 잠깐 뒤집히는 것 무시). */
private const val FACE_DOWN_HOLD_MS = 800L

/** 주변이 "완전히 깜깜" 하다고 보는 조도 (럭스, 이하): 시보 · 알림 소리의 뒤집기 감지와 같은 값. */
private const val DARK_LUX = com.jwsft.couplelook.auto.FaceDownDetector.DARK_LUX

/**
 * 폰을 뒤집고 (화면이 바닥을 향하게) 주변이 완전히 깜깜하면 ([DARK_LUX] 이하, 조도 센서)
 * 앱 화면을 닫고 백그라운드로 보냄 (홈 버튼과 같음). 조도 센서가 없는 폰은 엎어지기만 보고 판단.
 * 음악 · 백색 소음은 끄고 (알림 [정지] 와 같음), 동영상 배경 · 슬라이드쇼 · 카메라는 앱을 나갈 때처럼 멈춤
 * (다시 앱을 열면 이어짐).
 * 다시 앱을 열어도 음악 · 백색 소음은 저절로 나오지 않음 (재생 버튼으로).
 * CCTV 감시 중이거나 PIP (작은 창) 일 때는 내리지 않음.
 */
object FlipPause {
    /** 지금 화면이 바닥을 향함 (센서. 디버그 빌드는 adb 로도 바꿀 수 있음). */
    var faceDown by mutableStateOf(false)

    /** 앱을 백그라운드로 보냄 (작업은 그대로 살아 있음). */
    fun sendToBackground(activity: Activity) {
        if (activity.isInPictureInPictureMode) return
        if (CctvUi.phase != CctvPhase.Idle) return
        // 음악 · 백색 소음도 끔 (알림 [정지] 와 같음: 음악은 일시정지라 앱에서 [재생] 으로 이어 들을 수 있음)
        BackgroundSound.stopAll()
        Log.i(TAG, "뒤집힘 → 음악·백색 소음 끄고 앱을 백그라운드로")
        activity.moveTaskToBack(true)
    }

    const val TAG = "FlipPause"
}

/**
 * 앱이 화면에 보이는 동안만 중력 · 조도 센서를 켜서 [FlipPause.faceDown] 을 갱신하고,
 * 엎어지고 깜깜하면 앱을 백그라운드로 보냄 (ClockScreen 에서 한 번 부름).
 */
@Composable
fun FlipPauseEffect() {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        // 조도 센서 (화면 쪽 위). 없는 폰이면 예전처럼 엎어지기만 보고 판단
        val light = sm?.getDefaultSensor(Sensor.TYPE_LIGHT)
        var lux = Float.NaN // 아직 값을 못 받음 = 어둡지 않은 것으로 봄
        var down = false
        var downSince = 0L

        /** 엎어짐 + 주변이 깜깜함 이 [FACE_DOWN_HOLD_MS] 동안 이어지면 faceDown. */
        fun evaluate() {
            val dark = light == null || lux <= DARK_LUX
            val now = SystemClock.elapsedRealtime()
            if (down && dark) {
                if (downSince == 0L) downSince = now
                if (!FlipPause.faceDown && now - downSince >= FACE_DOWN_HOLD_MS) {
                    Log.i(FlipPause.TAG, "엎어짐 + 깜깜함 (조도 $lux lx)")
                    FlipPause.faceDown = true
                }
            } else {
                downSince = 0L
                if (FlipPause.faceDown) FlipPause.faceDown = false
            }
        }

        val gravityListener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                down = e.values[2] < FACE_DOWN_Z
                evaluate()
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        val lightListener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                lux = e.values[0]
                evaluate()
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        val observer = LifecycleEventObserver { _, ev ->
            when (ev) {
                Lifecycle.Event.ON_START -> {
                    if (sensor != null) sm?.registerListener(gravityListener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
                    if (light != null) sm?.registerListener(lightListener, light, SensorManager.SENSOR_DELAY_NORMAL)
                }
                Lifecycle.Event.ON_STOP -> {
                    sm?.unregisterListener(gravityListener)
                    sm?.unregisterListener(lightListener)
                    // 내려간 뒤 다시 열었을 때 다음 뒤집기를 새로 감지하도록 초기화
                    down = false
                    lux = Float.NaN
                    downSince = 0L
                    FlipPause.faceDown = false
                }
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            sm?.unregisterListener(gravityListener)
            sm?.unregisterListener(lightListener)
        }
    }
    LaunchedEffect(FlipPause.faceDown) {
        if (FlipPause.faceDown) context.findFlipActivity()?.let { FlipPause.sendToBackground(it) }
    }
}

private tailrec fun Context.findFlipActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findFlipActivity()
    else -> null
}
