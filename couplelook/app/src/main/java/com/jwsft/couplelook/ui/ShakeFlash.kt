package com.jwsft.couplelook.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.math.sqrt

/** "세게" 흔든 것으로 보는 가속도 (중력의 몇 배). 걷기·집어 들기는 보통 2배 아래. */
private const val SHAKE_G = 2.7f

/** 한 번 흔든 것으로 센 뒤 다음 흔들기를 세기 전 쉬는 시간 (한 번 휘두를 때 여러 번 세지 않게). */
private const val SHAKE_GAP_MS = 250L

/** 이 시간 안에 [SHAKE_COUNT] 번 흔들어야 켜짐 (실수로 한 번 부딪힌 것 무시). */
private const val SHAKE_WINDOW_MS = 1_500L
private const val SHAKE_COUNT = 3

/**
 * 폰을 세게 흔들면 손전등 (뒤 카메라 플래시) 켜기. 메뉴에는 없는 숨은 기능.
 * 켜기만 함: 끄기는 메뉴의 손전등 버튼이나 앱을 나갈 때 (MainActivity.onStop) 꺼짐.
 * 앱이 화면에 보이는 동안만 가속도 센서를 켬 (ClockScreen 에서 한 번 부름).
 */
@Composable
fun ShakeFlashEffect() {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val acc = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val shakes = ArrayDeque<Long>()
        var lastShake = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val (x, y, z) = Triple(e.values[0], e.values[1], e.values[2])
                val g = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
                if (g < SHAKE_G) return
                val now = SystemClock.elapsedRealtime()
                if (now - lastShake < SHAKE_GAP_MS) return
                lastShake = now
                shakes.addLast(now)
                while (shakes.isNotEmpty() && now - shakes.first() > SHAKE_WINDOW_MS) shakes.removeFirst()
                if (shakes.size >= SHAKE_COUNT) {
                    shakes.clear()
                    if (!Flashlight.on) {
                        Log.i(TAG, "세게 흔듦 → 손전등 켜기")
                        Flashlight.turnOn(context)
                    }
                }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        val observer = LifecycleEventObserver { _, ev ->
            when (ev) {
                Lifecycle.Event.ON_START -> if (acc != null) sm?.registerListener(listener, acc, SensorManager.SENSOR_DELAY_GAME)
                Lifecycle.Event.ON_STOP -> {
                    sm?.unregisterListener(listener)
                    shakes.clear()
                }
                else -> {}
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            sm?.unregisterListener(listener)
        }
    }
}

private const val TAG = "ShakeFlash"
