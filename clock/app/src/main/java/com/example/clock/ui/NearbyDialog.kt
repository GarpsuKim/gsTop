package com.example.clock.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.clock.R
import com.example.clock.auto.CarLink
import com.example.clock.auto.CellScan
import com.example.clock.auto.ParkingCell
import com.example.clock.auto.ParkingWifi
import com.example.clock.auto.WifiLog
import com.example.clock.auto.WifiLogUi
import com.example.clock.auto.WifiMonitor

/**
 * 주변 Wi-Fi · 기지국 보기 ([📶 Wi-Fi ▾]): 지금 주변을 검색해서
 *  - Wi-Fi 공유기: 신호 센 순, 소재지 이름 (없으면 "이름 넣기") · Wi-Fi 이름 · 신호 · MAC, 연결된 것은 "(연결됨)".
 *    줄을 누르면 소재지 이름 넣기·바꾸기 ([WifiNameDialog], Wi-Fi 기록과 같은 이름).
 *  - 기지국: 연결된 것 먼저, 종류·통신사·셀 번호·구역·채널·PCI·신호.
 * 위쪽 [⟳] = 다시 검색 (안드로이드는 Wi-Fi 새 검색을 2분에 4번 정도로 제한 → 막히면 최근 결과라고 알림).
 */
@Composable
fun NearbyDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var round by remember { mutableIntStateOf(0) }
    var wifiBusy by remember { mutableStateOf(true) }
    var cellBusy by remember { mutableStateOf(true) }
    var wifi by remember { mutableStateOf<List<ParkingWifi>>(emptyList()) }
    var wifiFresh by remember { mutableStateOf(true) }
    var cells by remember { mutableStateOf<List<ParkingCell>>(emptyList()) }
    var connected by remember { mutableStateOf<String?>(null) }
    val v = WifiLog.version // 이름을 바꾸면 다시 그림
    val canScan = remember(round) { WifiLog.canRecord(context) }

    LaunchedEffect(round) {
        wifiBusy = true
        cellBusy = true
        connected = WifiMonitor.currentBssid(context)
        CarLink.scanWifi(context.applicationContext, 0) { list, fresh -> wifi = list; wifiFresh = fresh; wifiBusy = false }
        CellScan.scan(context.applicationContext, 0) { list, _ -> cells = list; cellBusy = false }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = null) }
                    Icon(Icons.Filled.WifiFind, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.nearby_title), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { round++ }, enabled = !wifiBusy && !cellBusy) {
                        Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.nearby_rescan))
                    }
                }
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    item {
                        if (!canScan) Text(stringResource(R.string.wifi_log_no_location), color = Color(0xFFFF8A80), fontSize = 14.sp)
                        Text(stringResource(R.string.nearby_hint), fontSize = 13.sp, color = Color.Gray)
                    }
                    // ── Wi-Fi ──
                    item {
                        SectionTitle(
                            if (wifiBusy) stringResource(R.string.nearby_wifi_searching)
                            else stringResource(R.string.nearby_wifi_title, wifi.size),
                            wifiBusy,
                        )
                        if (!wifiBusy && !wifiFresh) Text(stringResource(R.string.nearby_not_fresh), fontSize = 13.sp, color = Color.Gray)
                        if (!wifiBusy && wifi.isEmpty()) Text(stringResource(R.string.nearby_none), fontSize = 14.sp)
                    }
                    if (!wifiBusy) {
                        wifi.forEach { w ->
                            item(key = "w${w.bssid}") {
                                WifiRow(w, remember(v, w.bssid) { WifiLog.labelOf(context, w.bssid) }, w.bssid.equals(connected, ignoreCase = true))
                                HorizontalDivider()
                            }
                        }
                    }
                    // ── 기지국 ──
                    item {
                        Spacer(Modifier.size(8.dp))
                        SectionTitle(
                            if (cellBusy) stringResource(R.string.nearby_cell_searching)
                            else stringResource(R.string.nearby_cell_title, cells.size),
                            cellBusy,
                        )
                        if (!cellBusy && cells.isEmpty()) Text(stringResource(R.string.nearby_none), fontSize = 14.sp)
                    }
                    if (!cellBusy) {
                        cells.forEach { c ->
                            item(key = "c${c.key}") {
                                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                    Text(
                                        c.describe() + if (c.serving) "  " + stringResource(R.string.car_cell_serving) else "",
                                        fontSize = 15.sp, fontWeight = if (c.serving) FontWeight.Bold else FontWeight.Normal,
                                    )
                                    Text("${c.dbm}dBm", fontSize = 12.sp, color = Color.Gray)
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                    item { Spacer(Modifier.size(24.dp)) }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, busy: Boolean) {
    Row(Modifier.padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    }
}

/** Wi-Fi 한 줄: 소재지 이름 (굵게, 없으면 "이름 넣기") / Wi-Fi 이름 · 신호 · MAC. 누르면 이름 넣기·바꾸기. */
@Composable
private fun WifiRow(w: ParkingWifi, name: String, isConnected: Boolean) {
    Column(Modifier.fillMaxWidth().clickable { WifiLogUi.nameFor = w.bssid to w.ssid }.padding(vertical = 8.dp)) {
        Text(
            name.ifBlank { stringResource(R.string.wifi_name_add) } +
                if (isConnected) "  " + stringResource(R.string.nearby_connected) else "",
            fontSize = 16.sp, fontWeight = FontWeight.Bold,
            color = if (name.isBlank()) Color.Gray else Color.Unspecified,
        )
        Text(
            "${w.ssid.ifBlank { stringResource(R.string.car_parking_wifi_hidden) }}  ${w.level}dBm  ${w.bssid}",
            fontSize = 12.sp, color = Color.Gray,
        )
    }
}
