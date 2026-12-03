package com.example.clock.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.clock.R
import com.example.clock.auto.CarLink
import com.example.clock.auto.CarStore
import com.example.clock.auto.ParkingFindResult

/**
 * [주차 위치 찾기] 창 ([🚗 차량 ▾] / 차량 연결 창): 지금 주변 Wi-Fi 를 검색해서, 주차할 때 저장한 공유기들 중
 * 몇 개가 보이는지 알려 줌 ("저장한 공유기 5개 중 3개 발견"). 공유기마다 지금 신호 / 주차 때 신호.
 * 지하 주차장처럼 GPS 가 안 되는 곳에서 "이 근처가 맞는지" 확인용. [다시 찾기] 로 걸으면서 다시 검색.
 */
@Composable
fun ParkingFindDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    // 저장한 단서 (공유기·기지국) 가 하나라도 있으면 찾기
    val saved = remember { CarStore.parking(context)?.let { it.wifi.size + it.cells.size } ?: 0 }
    var round by remember { mutableIntStateOf(0) }
    var searching by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ParkingFindResult?>(null) }

    LaunchedEffect(round) {
        if (saved == 0) return@LaunchedEffect
        searching = true
        CarLink.findParking(context) {
            result = it
            searching = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.car_find_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val r = result
                when {
                    saved == 0 -> Text(stringResource(R.string.car_find_no_saved))
                    r != null && !r.permission -> Text(stringResource(R.string.car_find_no_permission))
                    else -> {
                        if (searching) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.car_find_searching))
                            }
                        }
                        if (r != null) FindResult(r)
                    }
                }
            }
        },
        confirmButton = {
            if (saved > 0) {
                TextButton(onClick = { round++ }, enabled = !searching) { Text(stringResource(R.string.car_find_again)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.car_find_close)) } },
    )
}

@Composable
private fun FindResult(r: ParkingFindResult) {
    if (r.matches.isNotEmpty()) WifiResult(r)
    if (r.cellMatches.isNotEmpty()) CellResult(r, big = r.matches.isEmpty())
}

/** 기지국 비교: "기지국: 저장한 6개 중 4개 보임" + 연결된 기지국이 같은지 + 기지국마다 지금 신호 / 주차 때 신호. */
@Composable
private fun CellResult(r: ParkingFindResult, big: Boolean) {
    if (!big) Spacer(Modifier.size(4.dp))
    Text(
        stringResource(R.string.car_find_cells_count, r.cellMatches.size, r.cellFoundCount),
        fontSize = if (big) 22.sp else 17.sp, fontWeight = FontWeight.ExtraBold,
    )
    when (r.servingSame) {
        true -> Text(stringResource(R.string.car_find_cell_same), color = Color(0xFFB9F6CA), fontWeight = FontWeight.Bold)
        false -> Text(stringResource(R.string.car_find_cell_diff), color = Color(0xFFFFD180), fontWeight = FontWeight.Bold)
        null -> {}
    }
    r.cellMatches.forEach { m ->
        val name = m.saved.describe() + if (m.saved.serving) " " + stringResource(R.string.car_cell_serving) else ""
        Text(
            if (m.now != null) stringResource(R.string.car_find_row_found, name, m.now.dbm, m.saved.dbm)
            else stringResource(R.string.car_find_row_missing, name, m.saved.dbm),
            fontSize = 13.sp,
            color = if (m.found) Color.Unspecified else Color.Gray,
        )
    }
    Text(stringResource(R.string.car_find_cells_scanned, r.cellsScanned), fontSize = 13.sp, color = Color.Gray)
}

@Composable
private fun WifiResult(r: ParkingFindResult) {
    val total = r.matches.size
    val found = r.foundCount
    // 몇 개 중 몇 개 (크게)
    Text(stringResource(R.string.car_find_count, total, found), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
    // 판단: 하나도 없음 / 절반 미만 / 절반 이상
    val (verdict, color) = when {
        found == 0 -> R.string.car_find_far to Color(0xFFFF8A80)
        found * 2 < total -> R.string.car_find_maybe to Color(0xFFFFD180)
        else -> R.string.car_find_near to Color(0xFFB9F6CA)
    }
    Text(stringResource(verdict), color = color, fontWeight = FontWeight.Bold)
    // 공유기마다: ✅ 이름  지금 -55dBm (주차 때 -53dBm) / ✗ 이름  안 보임
    r.matches.forEach { m ->
        val name = m.saved.ssid.ifBlank { stringResource(R.string.car_parking_wifi_hidden) }
        Text(
            if (m.now != null) stringResource(R.string.car_find_row_found, name, m.now.level, m.saved.level)
            else stringResource(R.string.car_find_row_missing, name, m.saved.level),
            fontSize = 14.sp,
            color = if (m.found) Color.Unspecified else Color.Gray,
        )
    }
    Text(stringResource(R.string.car_find_scanned, r.scanned), fontSize = 13.sp, color = Color.Gray)
    if (!r.fresh) Text(stringResource(R.string.car_find_not_fresh), fontSize = 13.sp, color = Color.Gray)
}
