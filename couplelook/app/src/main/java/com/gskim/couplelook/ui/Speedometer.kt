package com.gskim.couplelook.ui

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.gskim.couplelook.R
import kotlinx.coroutines.delay

/*
 * 속도 표시 ([🚗 차량 ▾] → ☑ 속도 표시): 휴대폰의 이동 속도를 GPS 로 재서 시계 화면 위쪽 가운데에 "42 km/h".
 * 시계가 화면에 보이는 동안만 GPS 를 씀 (앱을 나가면 끔 → 배터리 아낌).
 */

/** GPS 측정 상태. */
private sealed interface SpeedState {
    /** 위치 권한 없음. */
    data object NoPermission : SpeedState
    /** GPS(위치) 꺼짐. */
    data object GpsOff : SpeedState
    /** GPS 신호를 찾는 중 (또는 최근 [STALE_MS] 동안 위치가 안 옴: 실내·지하). */
    data object Searching : SpeedState
    data class Speed(val kmh: Int) : SpeedState
}

/** 이 시간 동안 새 위치가 안 오면 "찾는 중" 으로. */
private const val STALE_MS = 5_000L
/** 이보다 느리면 0 으로 (멈춰 있을 때 GPS 흔들림으로 몇 km/h 씩 나오는 것 막기). */
private const val STILL_KMH = 2f

/** 휴대폰 이동 속도를 1초마다 재는 상태 ([enabled] 이고 화면에 보이는 동안만 GPS). */
@Composable
private fun rememberSpeed(enabled: Boolean): SpeedState {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var kmh by remember { mutableStateOf<Int?>(null) }
    var lastFix by remember { mutableLongStateOf(0L) }
    var tick by remember { mutableIntStateOf(0) }
    var gpsOn by remember { mutableStateOf(true) }

    // 권한 창·설정에서 돌아올 때마다 권한을 다시 확인 (허용하면 곧바로 GPS 시작)
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) resumeTick++ }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    val hasPermission = remember(resumeTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    DisposableEffect(enabled, hasPermission, lifecycle) {
        if (!enabled || !hasPermission) return@DisposableEffect onDispose { }
        val lm = context.getSystemService(LocationManager::class.java) ?: return@DisposableEffect onDispose { }
        var prev: Location? = null
        val listener = object : LocationListener {
            override fun onLocationChanged(loc: Location) {
                val speedMs = when {
                    loc.hasSpeed() -> loc.speed
                    // 속도를 안 주는 기기: 바로 앞 위치와의 거리 ÷ 시간
                    prev != null -> {
                        val p = prev!!
                        val dt = (loc.elapsedRealtimeNanos - p.elapsedRealtimeNanos) / 1e9f
                        if (dt > 0.5f) loc.distanceTo(p) / dt else null
                    }
                    else -> null
                }
                prev = loc
                if (speedMs != null) {
                    val v = speedMs * 3.6f
                    kmh = if (v < STILL_KMH) 0 else Math.round(v)
                    lastFix = SystemClock.elapsedRealtime()
                }
            }
            // 안드로이드 10 이하는 이 메서드가 기본 구현 없이 불리므로 꼭 둠 (없으면 앱이 죽음)
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) {}
            override fun onProviderEnabled(provider: String) { gpsOn = true }
            override fun onProviderDisabled(provider: String) { gpsOn = false; kmh = null }
        }
        var registered = false
        @Suppress("MissingPermission")
        fun start() {
            if (registered) return
            gpsOn = runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
            registered = runCatching {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener, Looper.getMainLooper())
            }.isSuccess
        }
        fun stop() {
            if (!registered) return
            runCatching { lm.removeUpdates(listener) }
            registered = false
            prev = null
            kmh = null
        }
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> start()
                Lifecycle.Event.ON_STOP -> stop()
                else -> {}
            }
        }
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) start()
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            stop()
        }
    }
    // 1초마다 다시 봄: 위치가 끊기면 "찾는 중"
    LaunchedEffect(enabled) {
        while (enabled) {
            delay(1000L)
            tick++
        }
    }
    val now = remember(tick, lastFix) { SystemClock.elapsedRealtime() }
    val v = kmh
    return when {
        !hasPermission -> SpeedState.NoPermission
        !gpsOn -> SpeedState.GpsOff
        v == null || now - lastFix > STALE_MS -> SpeedState.Searching
        else -> SpeedState.Speed(v)
    }
}

/** 시계 화면 위쪽 가운데: 큰 숫자 + "km/h". 측정 전·권한 없음은 작은 안내. */
@Composable
fun SpeedIndicator(modifier: Modifier = Modifier) {
    val state = rememberSpeed(enabled = true)
    val color = Color.White.copy(alpha = 0.85f)
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        when (state) {
            is SpeedState.Speed -> {
                Text("${state.kmh}", fontSize = 44.sp, fontWeight = FontWeight.Bold, color = color)
                Spacer(Modifier.width(4.dp))
                Text("km/h", fontSize = 16.sp, color = color, modifier = Modifier.padding(bottom = 9.dp))
            }
            SpeedState.Searching -> {
                Text("--", fontSize = 44.sp, fontWeight = FontWeight.Bold, color = color.copy(alpha = 0.5f))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.speed_searching), fontSize = 14.sp, color = color.copy(alpha = 0.6f), modifier = Modifier.padding(bottom = 10.dp))
            }
            SpeedState.GpsOff -> Text(stringResource(R.string.speed_gps_off), fontSize = 14.sp, color = color.copy(alpha = 0.7f))
            SpeedState.NoPermission -> Text(stringResource(R.string.speed_no_permission), fontSize = 14.sp, color = color.copy(alpha = 0.7f))
        }
    }
}
