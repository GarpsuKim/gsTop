package com.jwsft.couplelook.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ─────────────────────────── 슬라이드 목록 (저장 · 선택 · 탐색) ───────────────────────────
// [이미지] 메뉴의 "사진 선택" 바로 밑 버튼 3개.
//  - 현재 슬라이드 목록 저장: 지금 슬라이드쇼 사진들을 이름을 붙여 따로 보관
//  - 슬라이드 목록 선택: 보관한 목록 하나를 골라 바로 슬라이드쇼로
//  - 슬라이드 목록 탐색: 보관한 목록들을 미리보기로 둘러보고, 재생 · 이름 바꾸기 · 삭제

/** 보관한 슬라이드 목록 하나. */
data class SlideList(val dir: File, val name: String, val createdAt: Long, val count: Int)

/**
 * 슬라이드 목록 보관소: 앱 안 폴더 files/slide_lists/<만든 시각>/ 에
 * 사진 복사본 (000.jpg …) · 원본 이름 기록 (names.txt) · 목록 정보 (info.txt: 1줄 이름, 2줄 만든 시각).
 * 사진을 복사해 두므로 원본 사진을 지워도 목록은 남음 (대신 저장 공간을 씀).
 */
object SlideListStore {
    private const val INFO_FILE = "info.txt"
    private const val NAMES_FILE = "names.txt"

    private fun root(context: Context) = File(context.filesDir, "slide_lists")

    /**
     * 저장 · 불러오기 작업용 (화면과 따로 삶). 창을 닫는 순간 창 쪽 코루틴은 취소되므로,
     * 그 범위에서 돌리면 사진 복사가 중간에 멈춰 목록을 골라도 슬라이드쇼가 안 바뀌었음.
     */
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun launch(block: suspend CoroutineScope.() -> Unit) {
        work.launch(block = block)
    }

    /** 보관한 목록들 (최근 것 먼저). */
    suspend fun lists(context: Context): List<SlideList> = withContext(Dispatchers.IO) {
        root(context).listFiles { f -> f.isDirectory }.orEmpty().mapNotNull { dir ->
            val info = runCatching { File(dir, INFO_FILE).readLines() }.getOrDefault(emptyList())
            val count = dir.listFiles { f -> f.extension == "jpg" }?.size ?: 0
            if (count == 0) return@mapNotNull null
            SlideList(
                dir = dir,
                name = info.getOrNull(0)?.ifBlank { null } ?: dir.name,
                createdAt = info.getOrNull(1)?.toLongOrNull() ?: dir.lastModified(),
                count = count,
            )
        }.sortedByDescending { it.createdAt }
    }

    /** 지금 슬라이드쇼 사진들을 [name] 으로 보관. 보관한 장수 (0 = 실패 또는 사진 없음). */
    suspend fun saveCurrent(context: Context, name: String): Int = withContext(Dispatchers.IO) {
        val files = BackgroundStore.files(context)
        if (files.isEmpty()) return@withContext 0
        val now = System.currentTimeMillis()
        val dir = File(root(context), now.toString())
        val ok = runCatching {
            dir.mkdirs()
            files.forEachIndexed { i, f -> f.copyTo(File(dir, "%03d.jpg".format(i)), overwrite = true) }
            val names = BackgroundStore.names(context)
            if (names.isNotEmpty()) File(dir, NAMES_FILE).writeText(names.joinToString("\n"))
            File(dir, INFO_FILE).writeText("${name.replace('\n', ' ').trim()}\n$now")
        }.isSuccess
        if (!ok) {
            dir.deleteRecursively()
            0
        } else files.size
    }

    /** 보관한 목록을 지금 배경 (슬라이드쇼) 으로. 복사한 장수. */
    suspend fun apply(context: Context, list: SlideList): Int = BackgroundStore.restoreFrom(context, list.dir)

    suspend fun rename(list: SlideList, name: String) = withContext(Dispatchers.IO) {
        runCatching { File(list.dir, INFO_FILE).writeText("${name.replace('\n', ' ').trim()}\n${list.createdAt}") }
    }

    suspend fun delete(list: SlideList) = withContext(Dispatchers.IO) {
        list.dir.deleteRecursively()
    }

    /** 미리보기용 사진 파일들 (앞에서부터 [max] 장). */
    fun previewFiles(list: SlideList, max: Int = 12): List<File> =
        list.dir.listFiles { f -> f.extension == "jpg" }?.sortedBy { it.name }.orEmpty().take(max)

    /** 작은 미리보기 그림 (긴 변이 약 [px] 이 되게 줄여서 읽음). */
    suspend fun thumbnail(file: File, px: Int = 160): ImageBitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
        }.getOrNull()
    }
}

/** 슬라이드 목록 창 상태: 메뉴 ([SlideListItems]) 에서 열고, 창은 [SlideListDialogHost] 가 그림. */
class SlideListDialogState {
    enum class Mode { Save, Select, Browse }

    var mode by mutableStateOf<Mode?>(null)
}

/** [이미지] 메뉴의 "사진 선택" 바로 밑 버튼 3개. [hasImage]: 지금 사진이 있는지 (없으면 "저장" 흐리게). */
@Composable
fun SlideListItems(hasImage: Boolean, dialog: SlideListDialogState, close: () -> Unit) {
    @Composable
    fun item(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean = true, mode: SlideListDialogState.Mode) {
        DropdownMenuItem(
            text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
            enabled = enabled,
            onClick = {
                close()
                dialog.mode = mode
            },
        )
    }
    item("현재 슬라이드 목록 저장", Icons.AutoMirrored.Filled.PlaylistAdd, hasImage, SlideListDialogState.Mode.Save)
    item("슬라이드 목록 선택", Icons.AutoMirrored.Filled.PlaylistPlay, mode = SlideListDialogState.Mode.Select)
    item("슬라이드 목록 탐색", Icons.Filled.Collections, mode = SlideListDialogState.Mode.Browse)
}

/**
 * 슬라이드 목록 창 (저장 · 선택 · 탐색). 메뉴 바깥 (배경 버튼 쪽) 에 둠: 메뉴가 닫혀도 창은 남음.
 * [onApplied]: 목록을 골라 배경으로 복사한 뒤 (장수) → 설정의 배경 버전을 바꿔 다시 읽게 함.
 */
@Composable
fun SlideListDialogHost(dialog: SlideListDialogState, onApplied: (count: Int) -> Unit) {
    val mode = dialog.mode ?: return
    val context = LocalContext.current
    val dismiss = { dialog.mode = null }
    var version by remember { mutableIntStateOf(0) } // 이름 바꾸기 · 삭제 뒤 목록을 다시 읽음
    val lists by produceState<List<SlideList>?>(null, mode, version) { value = SlideListStore.lists(context) }

    fun applyList(list: SlideList) {
        dismiss()
        SlideListStore.launch {
            val n = SlideListStore.apply(context, list)
            if (n == 0) {
                Toast.makeText(context, "목록을 불러오지 못했습니다", Toast.LENGTH_SHORT).show()
            } else {
                BackgroundStore.shownIndex = 0
                onApplied(n)
                Toast.makeText(context, "슬라이드 목록 \"${list.name}\" (${n}장)", Toast.LENGTH_SHORT).show()
            }
        }
    }

    when (mode) {
        // ── 저장: 이름 입력 (기본값 = 지금 날짜·시각) ──
        SlideListDialogState.Mode.Save -> {
            var name by remember { mutableStateOf(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA).format(Date())) }
            AlertDialog(
                onDismissRequest = dismiss,
                title = { Text("현재 슬라이드 목록 저장") },
                text = {
                    Column {
                        Text("지금 슬라이드쇼 사진들을 이 이름으로 보관합니다", style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("목록 이름") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        )
                    }
                },
                confirmButton = {
                    TextButton(enabled = name.isNotBlank(), onClick = {
                        dismiss()
                        val n = name.trim()
                        SlideListStore.launch {
                            val saved = SlideListStore.saveCurrent(context, n)
                            val msg = if (saved > 0) "저장: \"$n\" (${saved}장)" else "저장하지 못했습니다"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }) { Text("저장") }
                },
                dismissButton = { TextButton(onClick = dismiss) { Text("취소") } },
            )
        }

        // ── 선택: 목록 이름을 누르면 바로 그 슬라이드쇼로 ──
        SlideListDialogState.Mode.Select -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("슬라이드 목록 선택") },
            text = {
                val l = lists
                when {
                    l == null -> Text("불러오는 중…")
                    l.isEmpty() -> Text("저장한 목록이 없습니다. [현재 슬라이드 목록 저장] 으로 먼저 보관하세요.")
                    else -> LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(l, key = { it.dir.name }) { list ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable { applyList(list) }
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null)
                                Column(Modifier.weight(1f)) {
                                    Text(list.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${list.count}장 · ${dateText(list.createdAt)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = dismiss) { Text("닫기") } },
        )

        // ── 탐색: 목록마다 사진 미리보기 + [재생] [이름 바꾸기] [삭제] ──
        SlideListDialogState.Mode.Browse -> {
            var renaming by remember { mutableStateOf<SlideList?>(null) }
            var deleting by remember { mutableStateOf<SlideList?>(null) }
            AlertDialog(
                onDismissRequest = dismiss,
                title = { Text("슬라이드 목록 탐색") },
                text = {
                    val l = lists
                    when {
                        l == null -> Text("불러오는 중…")
                        l.isEmpty() -> Text("저장한 목록이 없습니다. [현재 슬라이드 목록 저장] 으로 먼저 보관하세요.")
                        else -> LazyColumn(Modifier.heightIn(max = 480.dp)) {
                            items(l, key = { it.dir.name }) { list ->
                                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                                    Text(list.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${list.count}장 · ${dateText(list.createdAt)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    LazyRow(
                                        Modifier.padding(vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        items(SlideListStore.previewFiles(list), key = { it.name }) { f -> Thumbnail(f) }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(onClick = { applyList(list) }) { Text("재생") }
                                        TextButton(onClick = { renaming = list }) { Text("이름 바꾸기") }
                                        TextButton(onClick = { deleting = list }) { Text("삭제", color = Color(0xFFFF6E6E)) }
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = dismiss) { Text("닫기") } },
            )

            renaming?.let { target ->
                var name by remember(target) { mutableStateOf(target.name) }
                AlertDialog(
                    onDismissRequest = { renaming = null },
                    title = { Text("이름 바꾸기") },
                    text = {
                        OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    },
                    confirmButton = {
                        TextButton(enabled = name.isNotBlank(), onClick = {
                            renaming = null
                            SlideListStore.launch {
                                SlideListStore.rename(target, name)
                                version++
                            }
                        }) { Text("바꾸기") }
                    },
                    dismissButton = { TextButton(onClick = { renaming = null }) { Text("취소") } },
                )
            }

            deleting?.let { target ->
                AlertDialog(
                    onDismissRequest = { deleting = null },
                    title = { Text("목록 삭제") },
                    text = { Text("\"${target.name}\" (${target.count}장) 목록을 지울까요? 보관한 사진 복사본도 함께 지워지며 되돌릴 수 없습니다. 지금 보이는 배경은 그대로입니다.") },
                    confirmButton = {
                        TextButton(onClick = {
                            deleting = null
                            SlideListStore.launch {
                                SlideListStore.delete(target)
                                version++
                            }
                        }) { Text("삭제", color = Color(0xFFFF6E6E)) }
                    },
                    dismissButton = { TextButton(onClick = { deleting = null }) { Text("취소") } },
                )
            }
        }
    }
}

@Composable
private fun Thumbnail(file: File) {
    val bmp by produceState<ImageBitmap?>(null, file) { value = SlideListStore.thumbnail(file) }
    Box(
        Modifier
            .size(56.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF333333)),
    ) {
        bmp?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(56.dp)) }
    }
}

private fun dateText(millis: Long): String = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA).format(Date(millis))
