package com.example.clock.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.core.content.ContextCompat
import com.example.clock.auto.CarLink
import com.example.clock.auto.WifiPlace
import com.example.clock.auto.PlaceType
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.clock.R
import com.example.clock.auto.WifiLog
import com.example.clock.auto.WifiLogUi
import com.example.clock.auto.WifiSession
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFmt = DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREAN)
private val timeFmt = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREAN)

private fun zoned(t: Long) = Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault())

/** "오전 9:02" (추정이면 "오전 9:02경"). */
private fun timeText(t: Long, approx: Boolean) = timeFmt.format(zoned(t)) + if (approx) "경" else ""

/** "3시간 13분" / "25분" / "1분 미만". */
private fun durationText(ms: Long): String {
    val m = ms / 60_000L
    return when {
        m < 1 -> "1분 미만"
        m < 60 -> "${m}분"
        m % 60 == 0L -> "${m / 60}시간"
        else -> "${m / 60}시간 ${m % 60}분"
    }
}

/**
 * Wi-Fi 기록 창 ([📶 Wi-Fi ▾] → Wi-Fi 기록 보기): 날짜별로 새것부터
 *   "오전 9:02 ~ 오후 12:15 (3시간 13분)" + 소재지 이름 (없으면 "이름 넣기") + Wi-Fi 이름·MAC.
 * 줄을 누르면 그 공유기의 소재지 이름 넣기. 맨 위 안내 (권한·추정 시각), 맨 아래 [기록 모두 지우기].
 */
@Composable
fun WifiLogDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val v = WifiLog.version
    val list = remember(v) { WifiLog.sessions(context).asReversed() }
    val names = remember(v) { list.map { it.bssid }.distinct().associateWith { WifiLog.labelOf(context, it) } }
    val canRecord = remember(v) { WifiLog.canRecord(context) }
    var confirmClear by remember { mutableStateOf(false) }
    // 창을 열 때 지금 상태로 기록을 맞춤 (앱이 꺼져 있던 사이의 변화)
    LaunchedEffect(Unit) { WifiLog.check(context, exact = false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = null) }
                    Icon(Icons.Filled.Wifi, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.wifi_log_title), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                }
                LazyColumn(
                    Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    item {
                        if (!canRecord) Text(stringResource(R.string.wifi_log_no_location), color = Color(0xFFFF8A80), fontSize = 14.sp)
                        Text(stringResource(R.string.wifi_log_hint), fontSize = 13.sp, color = Color.Gray)
                        Spacer(Modifier.padding(4.dp))
                        if (list.isEmpty()) Text(stringResource(R.string.wifi_log_empty), fontSize = 15.sp)
                    }
                    var lastDay: LocalDate? = null
                    list.forEach { s ->
                        val day = zoned(s.start).toLocalDate()
                        if (day != lastDay) {
                            lastDay = day
                            item(key = "d$day") {
                                Text(
                                    dayFmt.format(day), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                                )
                            }
                        }
                        item(key = "s${s.start}${s.bssid}") {
                            SessionRow(s, names[s.bssid].orEmpty())
                            HorizontalDivider()
                        }
                    }
                    item {
                        if (list.isNotEmpty()) {
                            TextButton(onClick = { confirmClear = true }, modifier = Modifier.padding(vertical = 12.dp)) {
                                Text(stringResource(R.string.wifi_log_clear), color = Color(0xFFFF8A80))
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            text = { Text(stringResource(R.string.wifi_log_clear_confirm)) },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; WifiLog.clear(context) }) { Text(stringResource(R.string.wifi_log_clear)) }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.wifi_cancel)) } },
        )
    }
}

@Composable
private fun SessionRow(s: WifiSession, name: String) {
    val end = if (s.ongoing) stringResource(R.string.wifi_log_now) else timeText(s.end, s.endApprox)
    val dur = durationText((if (s.ongoing) System.currentTimeMillis() else s.end) - s.start)
    Column(
        Modifier.fillMaxWidth().clickable { WifiLogUi.nameFor = s.bssid to s.ssid }.padding(vertical = 8.dp),
    ) {
        Text("${timeText(s.start, s.startApprox)} ~ $end  ($dur)", fontSize = 14.sp)
        Text(
            name.ifBlank { stringResource(R.string.wifi_name_add) },
            fontSize = 17.sp, fontWeight = FontWeight.Bold,
            color = if (name.isBlank()) Color.Gray else Color.Unspecified,
        )
        Text("${s.ssid.ifBlank { stringResource(R.string.car_parking_wifi_hidden) }}  ${s.bssid}", fontSize = 12.sp, color = Color.Gray)
    }
}

/**
 * 소재지 이름 넣기 창: 공유기 하나(MAC)에 "XX음식점" 같은 이름. 빈 칸으로 저장하면 이름 지움.
 * [GPS 좌표] = 지금 위치를 재서 소재지 이름과 함께 바로 등록·갱신, [지도 연결] = 저장한 좌표를 구글 지도 앱에서 보기.
 */
@Composable
fun WifiNameDialog(bssid: String, ssid: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var place by remember { mutableStateOf(WifiLog.placeOf(context, bssid)) }
    var locating by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var findingAddress by remember { mutableStateOf(false) }
    var type by remember { mutableStateOf(WifiLog.typeOf(context, bssid)) }
    // 이미 있는 이름을 고치기 쉽게 커서는 끝에
    var text by remember {
        val old = WifiLog.nameOf(context, bssid)
        mutableStateOf(TextFieldValue(old, TextRange(old.length)))
    }
    fun locate() {
        locating = true
        failed = false
        CarLink.currentLocation(context.applicationContext) { loc ->
            locating = false
            if (loc == null) {
                failed = true
                return@currentLocation
            }
            val p = WifiPlace(loc.latitude, loc.longitude, loc.takeIf { it.hasAccuracy() }?.let { Math.round(it.accuracy) }, System.currentTimeMillis())
            // 좌표를 먼저 저장 (주소를 못 찾아도 남게), 주소는 찾으면 덧붙여 다시 저장
            WifiLog.setPlace(context, bssid, p)
            WifiLog.setName(context, bssid, text.text) // 소재지 이름·유형과 함께 등록·갱신
            WifiLog.setType(context, bssid, type)
            place = p
            findingAddress = true
            WifiLog.lookupAddress(context, p.lat, p.lon) { addr ->
                findingAddress = false
                if (addr != null && place == p) {
                    val withAddr = p.copy(address = addr)
                    WifiLog.setPlace(context, bssid, withAddr)
                    place = withAddr
                }
            }
        }
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) locate() else failed = true
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.wifi_name_title)) },
        text = {
            // 내용이 길어 화면에 다 안 들어가면 위아래로 스크롤
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${ssid.ifBlank { stringResource(R.string.car_parking_wifi_hidden) }}  $bssid", fontSize = 13.sp, color = Color.Gray)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = if (it.text.length <= 40) it else it.copy(text = it.text.take(40), selection = TextRange(40)) },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.wifi_name_example)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                // 유형: [유형: 🍴 음식점 ▾] 를 누르면 목록에서 고름 (맨 위 "선택 안 함")
                Box {
                    var typeMenu by remember { mutableStateOf(false) }
                    OutlinedButton(onClick = { typeMenu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            stringResource(R.string.place_type_title) + ": " +
                                (type?.let { "${it.emoji} ${stringResource(it.label)}" } ?: stringResource(R.string.place_none)),
                            modifier = Modifier.weight(1f),
                        )
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.place_none)) },
                            trailingIcon = { if (type == null) Icon(Icons.Filled.Check, contentDescription = null) },
                            onClick = { type = null; typeMenu = false },
                        )
                        PlaceType.entries.forEach { t ->
                            DropdownMenuItem(
                                text = { Text("${t.emoji}  ${stringResource(t.label)}") },
                                trailingIcon = { if (type == t) Icon(Icons.Filled.Check, contentDescription = null) },
                                onClick = { type = t; typeMenu = false },
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                                PackageManager.PERMISSION_GRANTED ||
                                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                                PackageManager.PERMISSION_GRANTED
                            if (granted) locate()
                            else permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        },
                        enabled = !locating && !findingAddress,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        if (locating) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.wifi_gps), maxLines = 1, softWrap = false)
                    }
                    OutlinedButton(
                        onClick = { place?.let { WifiLog.openMap(context, it, text.text.ifBlank { ssid }) } },
                        enabled = place != null,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.wifi_map), maxLines = 1, softWrap = false)
                    }
                }
                val p = place
                when {
                    locating -> Text(stringResource(R.string.wifi_gps_searching), fontSize = 13.sp, color = Color.Gray)
                    failed -> Text(stringResource(R.string.wifi_gps_failed), fontSize = 13.sp, color = Color(0xFFFF8A80))
                    p != null -> Text(
                        stringResource(
                            R.string.wifi_gps_saved,
                            "%.5f, %.5f".format(Locale.US, p.lat, p.lon) + (p.accuracy?.let { " (±${it}m)" } ?: ""),
                            DateTimeFormatter.ofPattern("M월 d일 a h:mm", Locale.KOREAN).format(zoned(p.time)),
                        ),
                        fontSize = 13.sp, color = Color.Gray,
                    )
                    else -> Text(stringResource(R.string.wifi_gps_none), fontSize = 13.sp, color = Color.Gray)
                }
                // 주소 (좌표가 있을 때)
                if (!locating && !failed && p != null) {
                    when {
                        p.address != null -> Text(stringResource(R.string.wifi_addr, p.address), fontSize = 14.sp)
                        findingAddress -> Text(stringResource(R.string.wifi_addr_searching), fontSize = 13.sp, color = Color.Gray)
                        else -> Text(stringResource(R.string.wifi_addr_none), fontSize = 13.sp, color = Color.Gray)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                WifiLog.setName(context, bssid, text.text)
                WifiLog.setType(context, bssid, type)
                onDismiss()
            }) { Text(stringResource(R.string.wifi_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.wifi_cancel)) } },
    )
}
