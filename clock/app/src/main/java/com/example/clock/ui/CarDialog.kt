package com.example.clock.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.clock.R
import com.example.clock.auto.CarLink
import com.example.clock.auto.CarSettings
import com.example.clock.auto.CarStore
import com.example.clock.auto.GreetingPlayer
import com.example.clock.auto.hasBluetoothPermission

/**
 * 차량 연결 설정 창 ([🚗 차량 ▾] → 내 차 설정).
 *  내 차 (페어링된 블루투스 기기에서 고르기) / 연결되면: 시계 화면 · 음악 재생 · 앱 열기 / 끊기면: 주차 위치 기억.
 */
@Composable
fun CarDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var s by remember { mutableStateOf(CarStore.load(context)) }
    fun update(new: CarSettings) {
        s = new
        CarStore.save(context, new)
    }

    // 권한 상태 (설정 화면에서 돌아올 때마다 다시 읽음)
    var permTick by remember { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) permTick++ }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    DisposableEffect(Unit) { onDispose { GreetingPlayer.stop() } }

    var btPick by remember { mutableStateOf(false) }
    var appPick by remember { mutableStateOf(false) }

    val btPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        permTick++
        if (!ok) btPick = false
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permTick++ }
    val pickMusic = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        uris.forEach { runCatching { context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
        val first = queryDisplayName(context, uris.first())
        val name = if (uris.size > 1) context.getString(R.string.auto_music_many, first, uris.size - 1) else first
        update(s.copy(music = uris.map { it.toString() }, musicName = name, playMusic = true))
    }

    fun hasFineLocation() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    fun hasBgLocation() = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
    /** 위치 권한: 먼저 "앱 사용 중", 그다음 "항상 허용" (앱이 꺼져 있을 때 차에서 내려도 위치를 얻으려면). */
    fun askLocation() {
        if (!hasFineLocation()) locationPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        else if (!hasBgLocation() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            locationPermission.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
    }
    fun openBtPicker() {
        if (!hasBluetoothPermission(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            btPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }
        btPick = true
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = null) }
                    Icon(Icons.Filled.DirectionsCar, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.car_title), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                }
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // ── 권한 ──
                    key(permTick) {
                        AutoSection(Icons.Filled.Security, R.string.auto_perm_title) {
                            AutoPermRow(R.string.car_perm_bluetooth, hasBluetoothPermission(context)) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) btPermission.launch(Manifest.permission.BLUETOOTH_CONNECT)
                            }
                            AutoPermRow(R.string.car_perm_overlay, Settings.canDrawOverlays(context)) {
                                PermissionGuide.openSettings(context, AppPerm.Overlay)
                            }
                            if (s.parking) AutoPermRow(R.string.car_perm_location, hasFineLocation() && hasBgLocation()) { askLocation() }
                            AutoHint(R.string.car_perm_hint)
                        }
                    }

                    // ── 내 차 ──
                    AutoSection(Icons.Filled.Bluetooth, R.string.car_my_car) {
                        AutoHint(R.string.car_my_car_desc)
                        AutoValueRow(
                            R.string.car_bt_device, s.btName.ifBlank { stringResource(R.string.auto_none) },
                            onPick = { openBtPicker() },
                            onClear = if (s.registered) ({ update(s.copy(bt = "", btName = "")) }) else null,
                        )
                    }

                    // ── 연결되면 ──
                    AutoSection(Icons.Filled.PlayCircle, R.string.car_on_connect) {
                        AutoSwitchRow(R.string.car_show_clock, R.string.car_show_clock_desc, s.showClock) {
                            update(s.copy(showClock = it))
                        }
                        AutoSwitchRow(R.string.car_play_music, R.string.car_play_music_desc, s.playMusic) {
                            update(s.copy(playMusic = it))
                            if (it && s.music.isEmpty()) pickMusic.launch(arrayOf("audio/*"))
                        }
                        if (s.playMusic) {
                            AutoValueRow(
                                R.string.auto_music, s.musicName.ifBlank { stringResource(R.string.auto_none) },
                                onPick = { pickMusic.launch(arrayOf("audio/*")) },
                                onClear = if (s.music.isNotEmpty()) ({ update(s.copy(music = emptyList(), musicName = "")) }) else null,
                            )
                            AutoMusicTestButton(s.music.firstOrNull().orEmpty())
                        }
                        AutoValueRow(
                            R.string.car_open_app, s.appLabel.ifBlank { stringResource(R.string.auto_none) },
                            onPick = { appPick = true },
                            onClear = if (s.app.isNotBlank()) ({ update(s.copy(app = "", appLabel = "")) }) else null,
                            icon = rememberAutoAppIcon(s.app),
                        )
                        AutoHint(R.string.car_open_app_desc)
                        AutoSwitchRow(R.string.car_speed, R.string.car_speed_desc, s.speedInCar) {
                            update(s.copy(speedInCar = it))
                            if (it && !hasFineLocation()) locationPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                        }
                    }

                    // ── 끊기면 (주차) ──
                    AutoSection(Icons.Filled.LocalParking, R.string.car_on_disconnect) {
                        AutoSwitchRow(R.string.car_parking, R.string.car_parking_desc, s.parking) {
                            update(s.copy(parking = it))
                            if (it && !(hasFineLocation() && hasBgLocation())) askLocation()
                        }
                        // 마지막 주차 기록
                        key(CarStore.version) {
                            val r = CarStore.parking(context)
                            LaunchedEffect(r?.time) { r?.let { CarLink.fillAddress(context, it) } } // 예전 기록: 주소 찾아 덧붙임
                            Text(
                                if (r == null) stringResource(R.string.car_parking_none)
                                else stringResource(
                                    if (r.hasLocation) R.string.car_parking_last else R.string.car_parking_last_no_location,
                                    CarLink.dateTimeText(r.time),
                                ),
                                fontSize = 15.sp, fontWeight = FontWeight.Bold,
                            )
                            if (r != null && r.hasLocation) {
                                Text(
                                    stringResource(R.string.car_share_addr, r.address ?: stringResource(R.string.car_share_addr_unknown)),
                                    fontSize = 14.sp,
                                )
                                Text(stringResource(R.string.car_share_gps, CarLink.coordText(r).orEmpty()), fontSize = 14.sp)
                            }
                            if (r != null) {
                                // 주차할 때 주변 Wi-Fi (신호 센 순)
                                Text(
                                    if (r.wifi.isEmpty()) stringResource(R.string.car_parking_wifi_none)
                                    else stringResource(R.string.car_parking_wifi_title, r.wifi.size),
                                    fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                )
                                r.wifi.forEach { w ->
                                    Text(
                                        "· ${w.ssid.ifBlank { stringResource(R.string.car_parking_wifi_hidden) }}  ${w.level}dBm  ${w.bssid}",
                                        fontSize = 13.sp,
                                    )
                                }
                                // 주차할 때 주변 기지국 (연결된 것 먼저)
                                Text(
                                    if (r.cells.isEmpty()) stringResource(R.string.car_parking_cells_none)
                                    else stringResource(R.string.car_parking_cells_title, r.cells.size),
                                    fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                )
                                r.cells.forEach { c ->
                                    Text(
                                        "· ${c.describe()}  ${c.dbm}dBm" + if (c.serving) "  " + stringResource(R.string.car_cell_serving) else "",
                                        fontSize = 13.sp,
                                    )
                                }
                                if (r.wifi.isNotEmpty() || r.cells.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = { com.example.clock.auto.CarUi.find = true },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) { Text(stringResource(R.string.car_find_menu)) }
                                }
                            }
                            if (r != null && r.hasLocation) {
                                OutlinedButton(
                                    onClick = {
                                        CarLink.mapIntent(r)?.let { i ->
                                            runCatching { context.startActivity(i) }
                                                .onFailure { Toast.makeText(context, R.string.app_open_failed, Toast.LENGTH_SHORT).show() }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text(stringResource(R.string.car_parking_show)) }
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

    if (btPick) {
        key(permTick) {
            AutoBluetoothPicker(
                onPick = { address, name ->
                    update(s.copy(bt = address, btName = name))
                    btPick = false
                },
                onDismiss = { btPick = false },
            )
        }
    }
    if (appPick) {
        AutoAppPicker(
            onPick = { component, label ->
                update(s.copy(app = component, appLabel = label))
                appPick = false
            },
            onDismiss = { appPick = false },
        )
    }
}
