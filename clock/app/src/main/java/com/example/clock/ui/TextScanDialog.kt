package com.example.clock.ui

import android.Manifest
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Log
import android.view.MotionEvent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.clock.auto.CctvPhase
import com.example.clock.auto.CctvUi
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

private const val TAG = "TextScan"

/** 네모 (글자를 맞추는 칸): 카메라 화면 가운데, 폭 90% · 높이 35%. 찍은 사진도 이 부분만 잘라서 읽음. */
private const val GUIDE_W = 0.90f
private const val GUIDE_H = 0.35f

/**
 * 글자 읽기 (카메라 전용 임시 화면): PC 모니터 화면을 찍어 비밀번호·주소 글자를 뽑아냄.
 *  1) 카메라 화면의 네모 안에 글자를 맞추고 [촬영] (화면을 누르면 그 자리에 초점, 1배·2배·3배 확대)
 *  2) 카메라 최대 화질로 찍고 네모 부분만 잘라 읽은 글자를 아래 칸에 표시 (고칠 수 있음). 읽은 줄을 누르면 그 줄만
 *  3) [복사] → 원래 칸에 붙여넣기, 또는 [넣기] 로 바로 원래 칸에
 * 글자 인식은 폰 안에서 (구글 ML Kit, 한글·영어), 사진은 저장하지도 보내지도 않음.
 *
 * @param fieldName 원래 칸 이름 ("비밀번호", "iCal 주소")
 * @param plain true 면 띄어쓰기와 키보드 밖 글자 (한글 등) 를 지움 (비밀번호·주소는 영문·숫자·기호뿐)
 */
@Composable
fun TextScanDialog(fieldName: String, plain: Boolean, onDismiss: () -> Unit, onUse: (String) -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    // 침입탐지 (CCTV) 가 카메라를 쓰는 중이면 열지 않음
    if (CctvUi.phase != CctvPhase.Idle) {
        LaunchedEffect(Unit) {
            Toast.makeText(context, "침입탐지 중에는 카메라로 글자를 읽을 수 없습니다", Toast.LENGTH_LONG).show()
            onDismiss()
        }
        return
    }
    var permitted by remember { mutableStateOf(hasCameraPermission(context)) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        permitted = ok
        if (!ok) Toast.makeText(context, "카메라 권한이 있어야 글자를 읽을 수 있습니다", Toast.LENGTH_LONG).show()
    }
    LaunchedEffect(Unit) { if (!permitted) askPermission.launch(Manifest.permission.CAMERA) }

    val recognizer = remember { TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build()) }
    // 이 창이 열려 있는 동안 배경 카메라는 잠시 끔 (카메라는 한 번에 하나만 쓸 수 있음)
    DisposableEffect(Unit) {
        CameraUi.scanning = true
        onDispose {
            CameraUi.scanning = false
            recognizer.close()
        }
    }

    val cam = remember { ScanCameraState() }
    var shot by remember { mutableStateOf<Bitmap?>(null) } // 찍은 네모 부분 (null = 카메라 화면)
    var busy by remember { mutableStateOf(false) } // 찍는 중 · 읽는 중
    var lines by remember { mutableStateOf(emptyList<String>()) }
    var text by remember { mutableStateOf("") }
    fun clean(s: String) = if (plain) s.filter { it.code in 0x21..0x7E } else s.trim()

    fun capture() {
        if (busy) return
        busy = true
        scope.launch {
            val bmp = cam.takeGuidePicture(context)
            if (bmp == null) {
                busy = false
                Toast.makeText(context, "사진을 찍지 못했습니다. 다시 눌러 보세요", Toast.LENGTH_SHORT).show()
                return@launch
            }
            shot = bmp
            val found = recognizeBest(recognizer, bmp)
            lines = found.map(::clean).filter { it.isNotBlank() }.distinct()
            text = lines.joinToString("\n")
            busy = false
            Log.i(TAG, "읽음 ${lines.size}줄 (${bmp.width}×${bmp.height})")
            if (lines.isEmpty()) Toast.makeText(context, "글자를 찾지 못했습니다. 2배로 확대하고 흔들리지 않게 다시 찍어 보세요", Toast.LENGTH_LONG).show()
        }
    }

    // 사진(카메라) 칸
    @Composable
    fun Preview(modifier: Modifier) {
        // clip: 카메라 화면이 칸 밖으로 넘치지 않게
        Box(modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
            val b = shot
            when {
                b != null -> Image(b.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                permitted -> {
                    ScanCamera(cam, Modifier.fillMaxSize())
                    // 네모: 이 안의 글자만 읽음
                    Box(
                        Modifier.fillMaxWidth(GUIDE_W).fillMaxHeight(GUIDE_H)
                            .border(3.dp, Color(0xFFFFEB3B), RoundedCornerShape(8.dp)),
                    )
                    Text(
                        "글자를 노란 네모 안에 맞추세요 · 화면을 누르면 초점",
                        color = Color.White, fontSize = 13.sp,
                        modifier = Modifier.align(Alignment.TopCenter).padding(8.dp)
                            .background(Color(0x99000000), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                    // 확대: 모니터에 너무 가까이 대면 초점이 안 맞고 물결무늬가 생김 → 20~30cm 떨어져 2배
                    Row(
                        Modifier.align(Alignment.BottomCenter).padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(1f, 2f, 3f).filter { it <= cam.maxZoom + 0.01f }.forEach { z ->
                            FilterChip(
                                selected = kotlin.math.abs(cam.zoom - z) < 0.05f,
                                onClick = { cam.zoomTo(z) },
                                label = { Text("${z.toInt()}배", color = if (kotlin.math.abs(cam.zoom - z) < 0.05f) Color.Black else Color.White) },
                                modifier = Modifier.background(Color(0x99000000), RoundedCornerShape(8.dp)),
                            )
                        }
                    }
                }
                else -> Text("카메라 권한이 필요합니다", color = Color.White)
            }
            if (busy) CircularProgressIndicator(Modifier.size(56.dp))
        }
    }

    // 읽은 줄 · 고치는 칸 · 버튼
    @Composable
    fun ColumnScope.Controls() {
        if (shot == null) {
            Text("PC 화면에서 20~30cm 떨어져 [2배] 로 찍으면 잘 읽힙니다", color = Color(0xFFBDBDBD), fontSize = 12.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("취소") }
                Button(onClick = { capture() }, enabled = permitted && !busy, modifier = Modifier.weight(2f)) {
                    Icon(Icons.Filled.PhotoCamera, contentDescription = null)
                    Text("  촬영", fontSize = 16.sp)
                }
            }
            return
        }
        if (lines.size > 1) {
            Text("읽은 줄 (누르면 그 줄만 넣음)", color = Color(0xFFBDBDBD), fontSize = 12.sp)
            lines.forEach { line ->
                Text(
                    line, color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 14.sp,
                    modifier = Modifier.fillMaxWidth()
                        .border(1.dp, if (line == text) Color(0xFF64B5F6) else Color(0xFF424242), RoundedCornerShape(6.dp))
                        .clickable { text = line }.padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }
        OutlinedTextField(
            value = text, onValueChange = { text = it },
            label = { Text("읽은 글자 (틀린 곳은 고치세요: 0/O, 1/l/I, 5/S)") },
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 18.sp, color = Color.White),
            modifier = Modifier.fillMaxWidth(), maxLines = 4,
        )
        // 버튼: 이름이 잘리지 않게 긴 것은 한 줄 전체 ([넣기] · [공백 지우기]), 짧은 것은 둘씩
        Button(enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth(), onClick = { onUse(text.trim()); onDismiss() }) {
            Text("$fieldName 칸에 넣기", maxLines = 1)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                enabled = text.isNotBlank(), modifier = Modifier.weight(1f),
                onClick = {
                    clipboard.setText(AnnotatedString(text.trim()))
                    Toast.makeText(context, "복사했습니다. $fieldName 칸에 붙여넣으세요", Toast.LENGTH_SHORT).show()
                },
            ) { Text("복사", maxLines = 1) }
            OutlinedButton(onClick = { shot = null; lines = emptyList(); text = "" }, modifier = Modifier.weight(1f)) { Text("다시 촬영", maxLines = 1) }
        }
        OutlinedButton(onClick = { text = text.replace(Regex("\\s+"), "") }, enabled = text.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
            Text("공백 지우기", maxLines = 1)
        }
    }

    // 전체 화면 (상태 막대 · 내비게이션 막대는 피함). 가로 화면: 왼쪽 사진, 오른쪽 버튼 / 세로 화면: 위 사진, 아래 버튼
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF111111)).safeDrawingPadding().padding(12.dp)) {
            val title = "글자 읽기 · $fieldName"
            val boxHeight = maxHeight
            if (maxWidth > maxHeight) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Preview(Modifier.weight(1.4f).fillMaxHeight())
                    Column(
                        Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Controls()
                    }
                }
            } else {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Preview(Modifier.fillMaxWidth().weight(1f))
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = boxHeight * 0.55f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) { Controls() }
                }
            }
        }
    }
}

/** 글자 읽기 카메라 (CameraX): 미리보기 + 최대 화질 사진. 확대 · 누른 곳 초점. */
private class ScanCameraState {
    var camera: Camera? = null
    var capture: ImageCapture? = null
    var zoom by mutableFloatStateOf(1f)
    var maxZoom by mutableFloatStateOf(1f)

    fun zoomTo(z: Float) {
        val c = camera ?: return
        val v = z.coerceIn(1f, maxZoom)
        c.cameraControl.setZoomRatio(v)
        zoom = v
    }

    /**
     * 사진을 찍어 (최대 화질) 바로 세우고 미리보기에 보이던 부분 → 노란 네모 부분만 잘라 돌려줌. 실패 → null.
     * (ViewPort 로 묶어서 사진의 cropRect = 미리보기에 보이던 부분)
     */
    suspend fun takeGuidePicture(context: android.content.Context): Bitmap? {
        val c = capture ?: return null
        val image = suspendCancellableCoroutine<ImageProxy?> { cont ->
            c.takePicture(
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) { cont.resume(image) }
                    override fun onError(e: ImageCaptureException) {
                        Log.w(TAG, "촬영 실패", e)
                        cont.resume(null)
                    }
                },
            )
        } ?: return null
        return withContext(Dispatchers.Default) {
            runCatching { image.use { it.toGuideBitmap() } }.onFailure { Log.w(TAG, "사진 변환 실패", it) }.getOrNull()
        }
    }
}

/** JPEG ImageProxy → cropRect 로 자르고 rotationDegrees 만큼 세운 뒤 가운데 네모 (GUIDE_W × GUIDE_H) 만. */
private fun ImageProxy.toGuideBitmap(): Bitmap {
    val buf = planes[0].buffer
    val bytes = ByteArray(buf.remaining()).also { buf.get(it) }
    val full = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    val r = cropRect.takeIf { it.width() > 0 && it.height() > 0 && it.right <= full.width && it.bottom <= full.height }
        ?: android.graphics.Rect(0, 0, full.width, full.height)
    val m = Matrix().apply { postRotate(imageInfo.rotationDegrees.toFloat()) }
    val upright = Bitmap.createBitmap(full, r.left, r.top, r.width(), r.height(), m, true)
    if (upright !== full) full.recycle()
    val gw = (upright.width * GUIDE_W).toInt()
    val gh = (upright.height * GUIDE_H).toInt()
    val guide = Bitmap.createBitmap(upright, (upright.width - gw) / 2, (upright.height - gh) / 2, gw, gh)
    if (guide !== upright) upright.recycle()
    return guide
}

/** CameraX 미리보기 (후면). 이 칸이 사라지면 카메라를 놓음. */
@SuppressLint("ClickableViewAccessibility")
@Composable
private fun ScanCamera(state: ScanCameraState, modifier: Modifier) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    DisposableEffect(owner) {
        var provider: ProcessCameraProvider? = null
        var preview: Preview? = null
        var capture: ImageCapture? = null
        var disposed = false
        val future = ProcessCameraProvider.getInstance(context)
        // 크기가 정해진 뒤 (ViewPort 가 생긴 뒤) 묶음
        previewView.post {
            future.addListener({
                if (disposed) return@addListener
                val p = runCatching { future.get() }.getOrNull() ?: return@addListener
                provider = p
                val pv = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val ic = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .apply { previewView.display?.rotation?.let { setTargetRotation(it) } }
                    .build()
                val group = UseCaseGroup.Builder().addUseCase(pv).addUseCase(ic)
                    .apply { previewView.viewPort?.let { setViewPort(it) } }
                    .build()
                runCatching {
                    // unbindAll 은 쓰지 않음 (다른 곳의 카메라 사용을 끊지 않게): 우리 것만 묶고 푼다
                    val camera = p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, group)
                    preview = pv
                    capture = ic
                    state.camera = camera
                    state.capture = ic
                    state.maxZoom = camera.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f
                    state.zoomTo(minOf(2f, state.maxZoom)) // 처음은 2배 (모니터에서 떨어져 찍기 좋게)
                }.onFailure { Log.w(TAG, "카메라 열기 실패", it) }
            }, ContextCompat.getMainExecutor(context))
        }
        // 누른 곳에 초점·밝기 맞춤
        previewView.setOnTouchListener { v, e ->
            if (e.action == MotionEvent.ACTION_UP) {
                val point = previewView.meteringPointFactory.createPoint(e.x, e.y)
                state.camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
                v.performClick()
            }
            true
        }
        onDispose {
            disposed = true
            val p = provider
            val list = listOfNotNull(preview, capture)
            if (p != null && list.isNotEmpty()) runCatching { p.unbind(*list.toTypedArray()) }
            state.camera = null
            state.capture = null
        }
    }
    AndroidView(factory = { previewView }, modifier = modifier)
}

/**
 * 찍은 화면에서 글자 줄들을 읽음. 폰을 화면 방향과 다르게 들고 찍으면 글자가 누워 있을 수 있으므로
 * 바로 읽은 글자가 적으면 90° · 270° 로도 읽어 보고 가장 많이 나온 것을 고름.
 */
private suspend fun recognizeBest(recognizer: TextRecognizer, bmp: Bitmap): List<String> {
    var best = emptyList<String>()
    for (rotation in listOf(0, 90, 270)) {
        val found = suspendCancellableCoroutine { cont ->
            recognizer.process(InputImage.fromBitmap(bmp, rotation))
                .addOnSuccessListener { r -> cont.resume(r.textBlocks.flatMap { b -> b.lines.map { it.text } }) }
                .addOnFailureListener { e -> Log.w(TAG, "글자 읽기 실패 ($rotation°)", e); cont.resume(emptyList()) }
        }
        if (found.sumOf { it.length } > best.sumOf { it.length }) best = found
        if (rotation == 0 && best.sumOf { it.length } >= 4) break // 바로 읽혔으면 더 돌리지 않음
    }
    return best
}
