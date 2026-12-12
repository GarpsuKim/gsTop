package com.jwsft.couplelook.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.jwsft.couplelook.R

/*
 * [배경 ▾] → 인터넷: 인터넷 주소(웹 페이지)를 시계 뒤 배경으로 내장 WebView 에 띄움.
 * 브라우저 등 다른 앱에서 "공유 → 시계" 로 주소를 보내면 주소 입력 창이 열리고 주소가 채워짐.
 * (예전의 유튜브 배경은 없앰: 유튜브 앱 자체의 팝업 화면이 더 쓰기 좋음)
 */

/**
 * 인터넷 주소로 쓸 수 있으면 "https://…" 꼴로 고쳐서 돌려줌, 아니면 null.
 * "naver.com" 처럼 앞부분 없이 적어도 https:// 를 붙여 받아 줌.
 */
fun normalizeWebUrl(input: String): String? {
    val s = input.trim()
    if (s.isEmpty() || s.any { it.isWhitespace() }) return null
    val withScheme = if (Regex("^[A-Za-z][A-Za-z0-9+.-]*://").containsMatchIn(s)) s else "https://$s"
    val uri = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return null
    if (uri.scheme?.lowercase() !in listOf("http", "https")) return null
    val host = uri.host ?: return null
    if (!host.contains('.') && host != "localhost") return null
    return withScheme
}

/**
 * 공유받은 글에서 인터넷 주소를 찾는다.
 * (브라우저는 주소만, 다른 앱은 "제목 + 주소" 같은 글을 보내기도 함)
 */
fun extractWebUrl(text: String?): String? {
    if (text.isNullOrBlank()) return null
    return Regex("""https?://\S+""").find(text)?.value?.let { normalizeWebUrl(it) }
        ?: normalizeWebUrl(text)
}

/**
 * 인터넷 배경: 주소가 바뀌면 WebView 를 새로 만든다. 페이지 안의 링크 이동도 이 안에서 (다른 앱으로 넘기지 않음).
 * 앱이 화면에서 사라지면 일시정지, 돌아오면 다시 (축소 화면 중에는 계속).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebBackground(url: String, modifier: Modifier = Modifier) {
    val page = remember(url) { normalizeWebUrl(url) } ?: return
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    key(page) {
        var webView by remember { mutableStateOf<WebView?>(null) }

        DisposableEffect(lifecycle, webView) {
            val observer = LifecycleEventObserver { _, event ->
                // ON_STOP/ON_START 기준: 축소 화면(PIP)은 ON_PAUSE 만 오고 화면에는 보이므로 계속
                when (event) {
                    Lifecycle.Event.ON_STOP -> webView?.onPause()
                    Lifecycle.Event.ON_START -> webView?.onResume()
                    else -> Unit
                }
            }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer) }
        }

        AndroidView(
            modifier = modifier,
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(AndroidColor.BLACK)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    isFocusable = false
                    webViewClient = object : WebViewClient() {
                        // http(s) 링크는 이 안에서 열고, 그 밖(intent:, market: 등)은 무시
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                            request.url.scheme?.lowercase() !in listOf("http", "https")
                    }
                    loadUrl(page)
                    webView = this
                }
            },
            onRelease = { it.destroy() },
        )
    }
}

/** 기본 브라우저를 연다. 페이지에서 "공유 → 시계" 를 누르면 주소가 돌아온다. */
private fun openBrowserForPick(context: Context) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
        .addCategory(Intent.CATEGORY_BROWSABLE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
        Toast.makeText(context, R.string.web_pick_hint, Toast.LENGTH_LONG).show()
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, R.string.calendar_not_found, Toast.LENGTH_SHORT).show()
    }
}

/** 클립보드에 인터넷 주소가 있으면 돌려준다 (입력 창 미리 채우기용). */
private fun clipboardWebUrl(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
    return text?.let { t -> Regex("""https?://\S+""").find(t)?.value }?.let { normalizeWebUrl(it) }
}

/**
 * [인터넷 배경] 창에서 마지막으로 [열기] 한 주소. 배경을 끄거나 다른 배경으로 바꿔도 남아서,
 * 다음에 창을 열면 이 주소가 미리 채워짐 (설정 백업에도 들어감: clock_prefs).
 */
object WebUrlMemory {
    private const val KEY = "web_last_url"
    private fun prefs(context: Context) = context.getSharedPreferences("clock_prefs", Context.MODE_PRIVATE)
    fun load(context: Context): String = prefs(context).getString(KEY, "").orEmpty()
    fun save(context: Context, url: String) = prefs(context).edit().putString(KEY, url).apply()
}

/** 인터넷 주소 입력 창 상태: 열림 여부 + 공유받은 주소. [WebItems] (메뉴) 와 [WebDialogHost] (창) 가 함께 씀. */
class WebDialogState {
    var open by mutableStateOf(false)
    var shared by mutableStateOf<String?>(null)
}

/**
 * [배경 ▾] 메뉴의 "인터넷" 구역: [인터넷 주소 입력…] / [끄기] (켜져 있을 때만).
 * [close]: 메뉴 닫기. 주소 입력 창은 [WebDialogHost] 가 그림.
 */
@Composable
fun WebItems(
    url: String,
    onChange: (url: String) -> Unit,
    dialog: WebDialogState,
    close: () -> Unit,
) {
    val active = url.isNotBlank()
    DropdownMenuItem(
        text = { Text(stringResource(R.string.web_change), style = MaterialTheme.typography.bodyMedium) },
        leadingIcon = { Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(18.dp)) },
        trailingIcon = if (active) {
            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
        } else null,
        onClick = {
            close()
            dialog.open = true
        },
    )
    // 끄기 (항상 표시, 꺼져 있으면 흐리게)
    DropdownMenuItem(
        text = { Text(stringResource(R.string.web_off), style = MaterialTheme.typography.bodyMedium) },
        leadingIcon = { Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp)) },
        enabled = active,
        onClick = {
            close()
            onChange("")
        },
    )
}

/**
 * 인터넷 주소 입력 창: 웹 페이지를 배경으로 띄우거나 끈다. 메뉴 바깥(버튼 쪽)에 두어,
 * 메뉴가 닫혀 있어도 [incoming] (다른 앱에서 "공유 → 시계" 로 받은 주소) 이 들어오면 창을 열고 주소를 채움.
 */
@Composable
fun WebDialogHost(
    url: String,
    onChange: (url: String) -> Unit,
    dialog: WebDialogState,
    incoming: String? = null,
    onIncomingConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    var open by dialog::open
    var shared by dialog::shared

    LaunchedEffect(incoming) {
        if (incoming != null) {
            shared = incoming
            open = true
            onIncomingConsumed()
        }
    }

    if (open) {
        // 미리 채울 주소: 공유받은 주소 → 마지막으로 [열기] 한 주소 → 지금 주소 → 클립보드 순
        // url 도 키: 창이 열린 채 [브라우저에서 주소 가져오기] → 공유로 주소가 오면 (배경 주소가 바뀜) 칸도 새 주소로
        var input by remember(shared, url) {
            mutableStateOf(
                shared ?: WebUrlMemory.load(context).ifBlank { url }.ifBlank { clipboardWebUrl(context).orEmpty() },
            )
        }
        val valid = normalizeWebUrl(input) != null

        // 가로 모드는 화면 높이가 낮아 내용이 잘리므로 팝업 전체(글자·버튼·여백)를 함께 축소
        val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
        val baseDensity = LocalDensity.current
        val dialogDensity = if (landscape) {
            Density(baseDensity.density * LANDSCAPE_DIALOG_SCALE, baseDensity.fontScale)
        } else {
            baseDensity
        }
        val gap = if (landscape) 4.dp else 8.dp

        val close = {
            open = false
            shared = null
        }

        // Dialog 는 별도 창이라 화면 배율을 자체적으로 다시 정하므로, 축소는 창 "안쪽"에서 적용
        Dialog(
            onDismissRequest = close,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            CompositionLocalProvider(LocalDensity provides dialogDensity) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .padding(24.dp)
                        .widthIn(min = 280.dp, max = 560.dp),
                ) {
                    Column(Modifier.padding(24.dp)) {
                        Text(
                            stringResource(R.string.web_title),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Spacer(Modifier.height(16.dp))
                        // 그래도 넘치면 잘리지 않고 스크롤 (버튼 줄은 항상 보이게 남김)
                        Column(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(gap),
                        ) {
                            // 브라우저를 열어 페이지에서 "공유 → 시계" 를 누르면 주소가 여기로 들어옴
                            OutlinedButton(
                                onClick = { openBrowserForPick(context) },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.web_pick))
                            }
                            Text(
                                stringResource(R.string.web_pick_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedTextField(
                                value = input,
                                onValueChange = { input = it },
                                singleLine = true,
                                label = { Text(stringResource(R.string.web_hint)) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                                isError = input.isNotBlank() && !valid,
                                supportingText = if (input.isNotBlank() && !valid) {
                                    { Text(stringResource(R.string.web_invalid)) }
                                } else null,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        // 버튼 줄: [끄기] [취소] [열기]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            if (url.isNotBlank()) {
                                TextButton(onClick = {
                                    close()
                                    onChange("")
                                }) { Text(stringResource(R.string.web_off)) }
                            }
                            TextButton(onClick = close) { Text(stringResource(R.string.cancel)) }
                            TextButton(
                                enabled = valid,
                                onClick = {
                                    val u = normalizeWebUrl(input).orEmpty()
                                    // 이 주소를 저장해 두고 (다음에 창을 열면 기본값), 그다음 페이지 열기
                                    WebUrlMemory.save(context, u)
                                    close()
                                    onChange(u)
                                },
                            ) { Text(stringResource(R.string.web_open)) }
                        }
                    }
                }
            }
        }
    }
}

/** 가로 모드에서 인터넷 주소 팝업 전체 축소 비율 (글자·버튼·여백 모두). */
private const val LANDSCAPE_DIALOG_SCALE = 0.75f
