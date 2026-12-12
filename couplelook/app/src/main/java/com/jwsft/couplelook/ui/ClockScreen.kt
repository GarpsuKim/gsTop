package com.jwsft.couplelook.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import android.provider.AlarmClock
import android.widget.Toast
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.ui.graphics.vector.ImageVector
import android.net.Uri
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.CameraFront
import androidx.compose.material.icons.filled.NoPhotography
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.VpnLock
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Nfc
import androidx.core.content.ContextCompat
import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.HorizontalSplit
import androidx.compose.material.icons.filled.VerticalSplit
import com.jwsft.couplelook.split.SplitSide
import com.jwsft.couplelook.split.SplitApp
import com.jwsft.couplelook.split.launchSplitApp
import kotlin.math.abs
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.filled.Wallpaper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import androidx.annotation.StringRes
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.filled.MusicNote
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Nightlight
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Language
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowDropUp
import androidx.compose.material.icons.filled.Animation
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import android.os.SystemClock
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.jwsft.couplelook.R
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.cos
import kotlin.math.sin

private val dateFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG) // 2026년 11월 24일
private val dayOfWeekFormatter = DateTimeFormatter.ofPattern("EEEE") // 화요일

private const val PREFS = "clock_prefs"
private const val KEY_DIAL_THEME = "dial_theme"
private const val KEY_DIAL_ANIMATION = "dial_animation"
private const val KEY_DIGITAL_ANIMATION = "digital_animation"
private const val KEY_SHOW_DIGITAL = "show_digital"
private const val KEY_SHOW_SECONDS = "show_seconds"
private const val KEY_DISPLAY_MODE = "display_mode"
private const val KEY_DIGITAL_COLOR = "digital_color"
private const val KEY_DIGITAL_BOLD = "digital_bold"
private const val KEY_DIGITAL_NEON = "digital_neon"
private const val KEY_BACKGROUND_VERSION = "background_version"
private const val KEY_DIGITAL_SCROLL = "digital_scroll"
private const val KEY_WEB_URL = "web_url"
private const val KEY_CAMERA_BG = "camera_bg"
private const val KEY_VIDEO_URIS = "video_uris"
private const val KEY_VIDEO_SOUND = "video_sound"
private const val KEY_VIDEO_REPEAT = "video_repeat"
private const val KEY_SLIDE_EFFECT = "slide_effect"
private const val KEY_IMAGE_REPEAT = "image_repeat"
private const val KEY_SLIDE_SECONDS = "slide_seconds"
private const val KEY_CAMERA_SOUND = "camera_sound"
private const val KEY_POWER_MODE = "power_mode"
private const val KEY_BLACK_TRANSPARENCY = "black_transparency"
private const val KEY_AUTO_CLOSE = "auto_close"
private const val KEY_DIAL_NUMBERS = "dial_numbers"
private const val KEY_DIGITAL_DATE = "digital_date"
private const val KEY_DIGITAL_DATE_COLOR = "digital_date_color"
private const val KEY_SPLIT_SIDE = "split_side"
private const val KEY_SPLIT_RATIO = "split_ratio"
private const val KEY_RIM_WIDTH = "rim_width"
private const val KEY_TICK_STYLE = "tick_style"
private const val KEY_DIAL_NUMBER_SIZE = "dial_number_size"
private const val KEY_DIGITAL_TEXT_SIZE = "digital_text_size"
private const val KEY_TILT_DEPTH = "tilt_depth"
private const val KEY_HIDE_CLOCK = "hide_clock"
private const val KEY_HIDE_TRANSPARENCY = "hide_transparency"
private const val KEY_HIDE_SCHEDULE = "hide_schedule"
private const val KEY_SCHEDULE_HIDE_TRANSPARENCY = "schedule_hide_transparency"
private const val KEY_TICK_LENGTH = "tick_length"
private const val KEY_BATTERY_DISPLAY = "battery_display"
private const val KEY_BATTERY_FULL = "battery_full_alert"
private const val KEY_BATTERY_UNPLUG = "battery_unplug_alert"
private const val KEY_BATTERY_LOW = "battery_low_alert"
private const val KEY_NIGHT_COLOR = "night_color"
private const val KEY_NIGHT_BRIGHTNESS = "night_brightness"
private const val KEY_NIGHT_TIMER = "night_timer"

/**
 * 아날로그·하이브리드 시계판 테두리 원 굵기 ([디자인] → 테두리 원 굵기). 순서 = 저장값(ordinal).
 * [ratio]: 시계판 반지름 대비 굵기 (0 = 그리지 않음). 눈금·숫자 자리는 굵기와 상관없이 그대로.
 */
enum class RimWidth(@StringRes val label: Int, val ratio: Float) {
    Thick(R.string.rim_thick, 0.055f),
    Medium(R.string.rim_medium, 0.035f), // 예전 그대로
    Thin(R.string.rim_thin, 0.018f),
    Off(R.string.rim_off, 0f),
}

/**
 * 시계판 눈금 ([디자인] → 눈금 굵기). 순서 = 저장값(ordinal).
 *  - 굵게: 예전 그대로 (시 눈금 굵게, 분 눈금 가늘게)
 *  - 가늘게: 모든 눈금을 그 절반 정도로
 *  - 시간 off: 시 눈금(5분마다)을 그리지 않고 분 눈금만
 *  - 分 off: 분 눈금을 그리지 않고 시 눈금만
 */
enum class TickStyle(@StringRes val label: Int) {
    Thick(R.string.tick_thick),
    Thin(R.string.tick_thin),
    HourOff(R.string.tick_hour_off),
    MinuteOff(R.string.tick_minute_off),
}

/**
 * 시계판 눈금 길이 ([디자인] → 눈금 길이). 순서 = 저장값(ordinal).
 * [scale]: 길게(예전 그대로) 대비 비율. 0 = 눈금을 그리지 않음 (눈금 굵기 설정과 상관없이).
 * 눈금은 테두리 쪽 끝을 그대로 두고 안쪽 끝만 짧아짐. 숫자 자리는 길이와 상관없이 그대로.
 */
enum class TickLength(@StringRes val label: Int, val scale: Float) {
    Long(R.string.tick_length_long, 1f),
    Medium(R.string.tick_length_medium, 0.7f),
    Short(R.string.tick_length_short, 0.45f),
    Off(R.string.tick_length_off, 0f),
}

/** 시계판 숫자 크기 ([디자인] → 숫자). [scale]: 작은 글씨(예전 그대로) 대비 비율. 순서 = 저장값(ordinal). */
enum class DialNumberSize(@StringRes val label: Int, val scale: Float) {
    Small(R.string.number_size_small, 1f),
    Medium(R.string.number_size_medium, 1.25f),
    Large(R.string.number_size_large, 1.5f),
}

/** 아날로그·하이브리드 시계판 숫자. 순서 = 저장값(ordinal) → 새 항목은 끝에 추가할 것. */
enum class DialNumbers(@StringRes val label: Int) {
    Off(R.string.numbers_off),
    Quarters(R.string.numbers_quarters), // 3, 6, 9, 12
    All(R.string.numbers_all),           // 1 ~ 12
}

/**
 * [시계 닫히는 시간]: 마지막으로 화면을 만진 뒤(또는 앱이 화면에 나타난 뒤) 이 시간이 지나면 앱을 닫음.
 * Off(0) = 닫지 않음 (무한). 순서 = 저장값(ordinal) → 새 항목은 끝에 추가할 것.
 */
enum class AutoClose(val seconds: Long, @StringRes val unit: Int, val amount: Int) {
    Off(0L, 0, 0),
    S30(30L, R.string.unit_seconds, 30),
    M1(60L, R.string.unit_minutes, 1),
    M2(2 * 60L, R.string.unit_minutes, 2),
    M3(3 * 60L, R.string.unit_minutes, 3),
    M5(5 * 60L, R.string.unit_minutes, 5),
    M10(10 * 60L, R.string.unit_minutes, 10),
    M15(15 * 60L, R.string.unit_minutes, 15),
    M30(30 * 60L, R.string.unit_minutes, 30),
    M60(60 * 60L, R.string.unit_minutes, 60),
    M90(90 * 60L, R.string.unit_minutes, 90),
    M120(120 * 60L, R.string.unit_minutes, 120),
    M180(180 * 60L, R.string.unit_minutes, 180),
    M360(360 * 60L, R.string.unit_minutes, 360),
    H12(12 * 3600L, R.string.unit_hours, 12),
    D1(86_400L, R.string.unit_days, 1),
    D2(2 * 86_400L, R.string.unit_days, 2),
    D3(3 * 86_400L, R.string.unit_days, 3),
    D5(5 * 86_400L, R.string.unit_days, 5),
}

/** OLED 번인 방지: 이 간격마다 시계 화면 전체를 조금씩 옮김. */
private const val BURN_IN_SHIFT_MS = 3 * 60_000L

/** 메뉴 설정 버튼이 보이는 채로 이만큼 화면을 만지지 않으면 버튼을 숨김. */
private const val CONTROLS_IDLE_HIDE_MS = 5 * 60_000L
/** 번인 방지로 옮기는 거리 (가운데 기준 상하좌우·대각선). */
private val BurnInShift = 4.dp
/** 번인 방지 위치 순서: 가운데 → 8방향을 한 바퀴 (3분 × 9 = 27분 주기). */
private val burnInSteps = listOf(
    0 to 0, 1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1, 0 to -1, 1 to -1,
)

enum class DialTheme(@StringRes val label: Int) {
    // 순서 = 저장값(ordinal). 새 테마는 끝에 추가할 것.
    Default(R.string.theme_default),
    Rainbow(R.string.theme_rainbow),
    Neon(R.string.theme_neon),
    Ocean(R.string.theme_ocean),
    Sunset(R.string.theme_sunset),
    Forest(R.string.theme_forest),
    Blossom(R.string.theme_blossom),
    Gold(R.string.theme_gold),
    Silver(R.string.theme_silver),
    Red(R.string.theme_red),
}

/** 화면 설정 묶음 (모두 SharedPreferences 에 저장). */
// 기본값 = 처음 설치했을 때의 설정이자 [초기화] 했을 때의 설정.
// (2026-11-25 사용 중이던 휴대폰 설정을 그대로 옮겨 옴: 디지털 · 오션 · 눈 내리는 밤 · 무지개 굵게 · 스크롤 ← · 투명 100%)
data class ClockSettings(
    val theme: DialTheme = DialTheme.Ocean,
    val animation: DialAnimation = DialAnimation.Snow,
    /** 디지털 시계 뒤 애니메이션 ([🔢 디지탈 시계 ▾] → 애니메이션 ›). */
    val digitalAnimation: DigitalAnimation = DigitalAnimation.Off,
    val mode: DisplayMode = DisplayMode.Analog, // [아나로그 시계 ▾] 아나로그 on · 하이브리드 off, [디지탈 시계 ▾] 디지탈 off
    val showSeconds: Boolean = true,
    val digitalColor: DigitalColor = DigitalColor.Rainbow,
    val digitalBold: Boolean = true,
    val digitalNeon: Boolean = false,
    val digitalScroll: DigitalScroll = DigitalScroll.Off, // 켤 때는 경고 창에서 [스크롤] 을 눌러야 함
    /**
     * 디지털 흔들기 ([스크롤 ▾] 맨 아래 항목으로 켜고 끔). 스크롤 방향과 따로라 함께 켤 수 있음.
     * 스크롤처럼 저장하지 않음 (앱을 열 때마다 꺼진 채로 시작).
     */
    val digitalTilt: Boolean = false,
    /** 디지털·아날로그 흔들기(좌우) ([스크롤 ▾] 항목으로 켜고 끔). 흔들기(상하)·스크롤 방향과 함께 켤 수 있음. 저장하지 않음. */
    val digitalTiltH: Boolean = false,
    /** [스크롤 ▾] → 3차원 높이 (눕힐 때 두께: 높음 / 중간 / 낮음). 저장됨. 기본 = 높음 (처음 만든 두께). */
    val tiltDepth: TiltDepth = TiltDepth.High,
    /** 0 = 검은 바탕, 그 외 = 배경 사진 있음 (바뀔 때마다 새 값 → 다시 불러옴). */
    val backgroundVersion: Long = 0L,
    /** 카메라 배경 (꺼짐 / 후면 / 전면). 켜져 있으면 다른 배경보다 우선. */
    val cameraBg: CameraBg = CameraBg.Off,
    /** 인터넷 배경 주소 ("" = 꺼짐). 켜져 있으면 동영상·사진 배경보다 우선. */
    val webUrl: String = "",
    /** 배경(동영상) 목록 (비어 있으면 꺼짐). 우선순위: 인터넷 > 동영상 > 이미지. */
    val videoUris: List<String> = emptyList(),
    val videoSound: Boolean = true,
    /** true = 목록 전체 무한 반복, false = 한 번씩만 재생하고 마지막 화면에서 멈춤. */
    val videoRepeat: Boolean = true,
    /** 이미지 슬라이드쇼: 사진이 바뀔 때의 화면 전환 효과. */
    val slideEffect: SlideEffect = SlideEffect.Fade,
    /** 이미지 슬라이드쇼: true = 무한 반복, false = 한 번씩만 보여주고 마지막 사진에서 멈춤. */
    val imageRepeat: Boolean = true,
    /** 이미지 슬라이드쇼: 사진 한 장이 보이는 시간 (초). [SLIDE_SECONDS] 중 하나. */
    val slideSeconds: Int = 3,
    /** 카메라 배경 전용 메뉴 [화면 녹화]: 소리 포함 (시스템 녹화 설정 창에서 고를 소리를 안내). */
    val cameraSound: Boolean = true,
    /** 고급 모드(기본) / 전원 절약 모드. */
    val powerMode: PowerMode = PowerMode.Saving, // 기본 = 1초 간격 (발열·배터리)
    /** 배경 투명도 (0 = 배경 그대로, 1 = 완전 투명 → 폰 배경화면이 보임). 모든 배경에 적용. 기본값 0 (헷갈리지 않게). */
    val blackTransparency: Float = 0f,
    /** 시계 닫히는 시간 (Off = 무한). */
    val autoClose: AutoClose = AutoClose.Off,
    /** 아날로그·하이브리드 시계판 숫자 (끔 / 3·6·9·12 / 전부). */
    val dialNumbers: DialNumbers = DialNumbers.Off,
    /** 디지털 날짜·요일 줄 (끔 / 위 / 아래). */
    val digitalDate: DigitalDate = DigitalDate.Off,
    /** 디지털 날짜·요일 줄 글자색 (날짜를 켰을 때만 [날짜색] 버튼이 보임). */
    val digitalDateColor: DigitalColor = DigitalColor.White,
    /** 자체 화면 분할: 시계 자리 (null = 분할 안 함). 앱을 다시 열어도 유지. */
    val splitSide: SplitSide? = null,
    /** 자체 화면 분할: 시계가 차지하는 비율 (구분선을 끌어 조절, 두 번 누르면 반반). */
    val splitRatio: Float = SplitSide.DEFAULT_RATIO,
    /** 아날로그·하이브리드 테두리 원 굵기 (굵게 / 중간 / 가늘게 / off). */
    val rimWidth: RimWidth = RimWidth.Medium,
    /** 아날로그·하이브리드 눈금 (굵게 / 가늘게 / 시간 off / 分 off). */
    val tickStyle: TickStyle = TickStyle.Thick,
    /** 아날로그·하이브리드 눈금 길이 (길게 / 중간 / 짧게 / off). */
    val tickLength: TickLength = TickLength.Long,
    /** 아날로그·하이브리드 숫자 크기 (작은 / 보통 / 큰 글씨). */
    val dialNumberSize: DialNumberSize = DialNumberSize.Small,
    /** 디지털 글자 크기 (큰 글자 / 작은 글자). */
    val digitalTextSize: DigitalTextSize = DigitalTextSize.Large,
    /** 시계 화면 오른쪽 위 배터리 표시 (끔 / 충전 중일 때만 / 항상). 버튼이 숨겨졌을 때만 보임. */
    val batteryDisplay: BatteryDisplay = BatteryDisplay.Charging,
    /**
     * 충전 완료 알림 (끔 / 80% / 90% / 100%). 기본 80%: 삼성 배터리 보호(80%에서 충전 멈춤)를 켠 폰은
     * 100% 에 닿지 않아 100% 알림이 울리지 않으므로 (2026-11-27 사용자 폰에서 확인).
     */
    val batteryFullAlert: BatteryFullAlert = BatteryFullAlert.P80,
    /** 충전기가 빠지면 알림. */
    val batteryUnplugAlert: Boolean = true,
    /** 배터리 부족 알림 (끔 / 15% / 20% / 30% 이하). */
    val batteryLowAlert: BatteryLowAlert = BatteryLowAlert.P20,
    /** 수면등 색·밝기·자동 꺼짐 ([화면] → 수면등, 조절 막대에서 바꿈). */
    val nightColor: NightColor = NightColor.Pink,
    val nightBrightness: NightBrightness = NightBrightness.Normal,
    val nightOffTimer: NightOffTimer = NightOffTimer.Never,
    /**
     * Hide ([모드] → 4번째 항목, 켜기·끄기): 시계를 반투명 ~ 안 보이게 ([hideTransparency]).
     * 디지털 = 날짜·시분초 글자, 아날로그·하이브리드 = 시계 본체(시계판·숫자·바늘). 배경·애니메이션은 그대로.
     */
    val hideClock: Boolean = false,
    /** Hide 켰을 때 시계의 투명도 0 ~ 1 (0 = 그대로, 0.5 = 반투명, 1 = 시계가 안 보임). [모드] → Hide 아래 슬라이더. */
    val hideTransparency: Float = HIDE_DEFAULT_TRANSPARENCY,
    /**
     * 스케쥴Hide ([🔔 스케쥴 ▾] → [스케쥴Hide], 켜기·끄기): 메인 화면의 스케쥴 글자를 반투명 ~ 안 보이게 ([scheduleHideTransparency]).
     * 대상: 왼쪽 위 시간표 상황 ([ScheduleStatusText]), 왼쪽 아래 생일·기념일 ([AnniversaryLines]). 시계Hide 와 따로.
     */
    val hideSchedule: Boolean = false,
    /** 스케쥴Hide 켰을 때 스케쥴 글자의 투명도 0 ~ 1 (0 = 그대로, 1 = 안 보임, 누를 수도 없음). [스케쥴Hide] 아래 슬라이더. */
    val scheduleHideTransparency: Float = HIDE_DEFAULT_TRANSPARENCY,
) {
    /** 이미지·동영상·인터넷 배경이 모두 꺼진 검은 배경인지. */
    val isBlackBackground: Boolean
        get() = backgroundVersion == 0L && videoUris.isEmpty() && normalizeWebUrl(webUrl) == null && cameraBg == CameraBg.Off
}

/**
 * 전원 모드. 순서 = 저장값(ordinal). 고른 설정(테마·애니메이션·스크롤·네온 등)은 바꾸지 않는다.
 * - 고급 모드 ("부드럽게"): 시각 1초에 20번 갱신(부드러운 초침), 애니메이션·스크롤 초당 30장,
 *   네온사인 흐림(블러) 빛 번짐. (화면 최대 속도 120장으로 그리면 폰이 뜨거워져서 30장으로 제한)
 * - 전원 절약 모드 ("1초 간격", 기본값): 시각 1초에 1번(초침 똑딱), 애니메이션·스크롤 초당 15장, 네온사인 흐림 없음.
 */
enum class PowerMode(@StringRes val label: Int) {
    Advanced(R.string.power_advanced),
    Saving(R.string.power_saving),
}

/** 애니메이션·스크롤 한 장면 간격 (밀리초). */
val PowerMode.frameMs: Long
    get() = if (this == PowerMode.Saving) POWER_SAVING_FRAME_MS else ADVANCED_FRAME_MS

/** 고급 모드의 장면 간격: 33 = 초당 약 30번 (눈으로는 부드럽고, 120번보다 일이 1/4). */
private const val ADVANCED_FRAME_MS = 33L

/** 전원 절약 모드의 장면 간격: 66 = 초당 약 15번. */
private const val POWER_SAVING_FRAME_MS = 66L

/** 다음 장면까지 기다림: frameMs 가 0 이면 화면의 다음 프레임까지, 아니면 그만큼. */
internal suspend fun awaitNextFrame(frameMs: Long) {
    if (frameMs <= 0L) withFrameNanos { } else delay(frameMs)
}

/**
 * 앱을 설치하고 처음 실행했을 때 (시계 설정이 하나도 저장돼 있지 않을 때) 쓰는 설정.
 * 하이브리드 · 초침 1초 · 무지개 · 떠오르는 방울 · 숫자 3·6·9·12 보통 글씨 · 테두리 중간 · 눈금 굵게(시간·분 모두) · 눈금 짧게
 * · 스크롤 상하 핑퐁 + 흔들기 · 3차원 높이 중간.
 * ([초기화] 는 이것이 아니라 ClockSettings() 기본값을 씀.)
 */
private val FIRST_RUN_SETTINGS = ClockSettings(
    mode = DisplayMode.Analog, // 아나로그 on · 하이브리드 off · 디지탈 off
    showSeconds = true,
    powerMode = PowerMode.Saving, // 초침 "1초 간격"
    theme = DialTheme.Rainbow,
    animation = DialAnimation.Bubbles,
    dialNumbers = DialNumbers.Quarters,
    dialNumberSize = DialNumberSize.Medium,
    rimWidth = RimWidth.Medium,
    tickStyle = TickStyle.Thick,
    tickLength = TickLength.Short,
    digitalScroll = DigitalScroll.VBoth,
    digitalTilt = true,
    tiltDepth = TiltDepth.Medium,
)

fun loadClockSettings(context: Context): ClockSettings {
    val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    // 처음 실행 (모드가 한 번도 저장된 적 없음): 처음 설정을 쓰고 바로 저장 (다음부터는 저장된 값).
    // 스크롤·흔들기는 저장해도 다음 실행 때는 꺼진 채로 시작 (아래 digitalScroll 참고) → 처음 실행 때만 바로 움직임
    if (!p.contains(KEY_DISPLAY_MODE) && !p.contains(KEY_SHOW_DIGITAL)) {
        saveClockSettings(context, FIRST_RUN_SETTINGS)
        return FIRST_RUN_SETTINGS
    }
    // 저장된 값이 없는 항목은 ClockSettings 의 기본값 (기본값은 그곳 한 군데에서만 정함)
    val d = ClockSettings()
    // 예전 "디지털 체크박스" 값이 저장돼 있으면 그걸로 모드를 정함 (켜짐=하이브리드, 꺼짐=아날로그)
    val fallbackMode = if (p.contains(KEY_SHOW_DIGITAL)) {
        if (p.getBoolean(KEY_SHOW_DIGITAL, true)) DisplayMode.Hybrid else DisplayMode.Analog
    } else {
        d.mode
    }
    return ClockSettings(
        theme = DialTheme.entries.getOrElse(p.getInt(KEY_DIAL_THEME, d.theme.ordinal)) { d.theme },
        animation = DialAnimation.entries.getOrElse(p.getInt(KEY_DIAL_ANIMATION, d.animation.ordinal)) { d.animation },
        digitalAnimation = DigitalAnimation.entries.getOrElse(p.getInt(KEY_DIGITAL_ANIMATION, d.digitalAnimation.ordinal)) { d.digitalAnimation },
        mode = DisplayMode.entries.getOrElse(p.getInt(KEY_DISPLAY_MODE, fallbackMode.ordinal)) { fallbackMode },
        showSeconds = p.getBoolean(KEY_SHOW_SECONDS, d.showSeconds),
        digitalColor = DigitalColor.entries.getOrElse(p.getInt(KEY_DIGITAL_COLOR, d.digitalColor.ordinal)) { d.digitalColor },
        digitalBold = p.getBoolean(KEY_DIGITAL_BOLD, d.digitalBold),
        digitalNeon = p.getBoolean(KEY_DIGITAL_NEON, d.digitalNeon),
        // 스크롤은 앱을 열 때마다 꺼진 채로 시작 (저장된 값으로 저절로 시작하지 않게: 켤 때는 늘 경고 창)
        digitalScroll = DigitalScroll.Off,
        backgroundVersion = p.getLong(KEY_BACKGROUND_VERSION, d.backgroundVersion),
        webUrl = p.getString(KEY_WEB_URL, d.webUrl).orEmpty(),
        cameraBg = CameraBg.entries.getOrElse(p.getInt(KEY_CAMERA_BG, d.cameraBg.ordinal)) { d.cameraBg },
        videoUris = p.getString(KEY_VIDEO_URIS, "").orEmpty().lines().filter { it.isNotBlank() },
        videoSound = p.getBoolean(KEY_VIDEO_SOUND, d.videoSound),
        videoRepeat = p.getBoolean(KEY_VIDEO_REPEAT, d.videoRepeat),
        slideEffect = SlideEffect.entries.firstOrNull { it.name == p.getString(KEY_SLIDE_EFFECT, null) } ?: d.slideEffect,
        imageRepeat = p.getBoolean(KEY_IMAGE_REPEAT, d.imageRepeat),
        slideSeconds = p.getInt(KEY_SLIDE_SECONDS, d.slideSeconds).takeIf { it in SLIDE_SECONDS } ?: d.slideSeconds,
        cameraSound = p.getBoolean(KEY_CAMERA_SOUND, d.cameraSound),
        powerMode = PowerMode.entries.getOrElse(p.getInt(KEY_POWER_MODE, d.powerMode.ordinal)) { d.powerMode },
        blackTransparency = p.getFloat(KEY_BLACK_TRANSPARENCY, d.blackTransparency).coerceIn(0f, 1f),
        autoClose = AutoClose.entries.getOrElse(p.getInt(KEY_AUTO_CLOSE, d.autoClose.ordinal)) { d.autoClose },
        dialNumbers = DialNumbers.entries.getOrElse(p.getInt(KEY_DIAL_NUMBERS, d.dialNumbers.ordinal)) { d.dialNumbers },
        digitalDate = DigitalDate.entries.getOrElse(p.getInt(KEY_DIGITAL_DATE, d.digitalDate.ordinal)) { d.digitalDate },
        digitalDateColor = DigitalColor.entries.getOrElse(p.getInt(KEY_DIGITAL_DATE_COLOR, d.digitalDateColor.ordinal)) { d.digitalDateColor },
        splitSide = SplitSide.entries.getOrNull(p.getInt(KEY_SPLIT_SIDE, -1)), // -1 = 분할 안 함
        splitRatio = p.getFloat(KEY_SPLIT_RATIO, d.splitRatio).coerceIn(SplitSide.MIN_RATIO, SplitSide.MAX_RATIO),
        rimWidth = RimWidth.entries.getOrElse(p.getInt(KEY_RIM_WIDTH, d.rimWidth.ordinal)) { d.rimWidth },
        tickStyle = TickStyle.entries.getOrElse(p.getInt(KEY_TICK_STYLE, d.tickStyle.ordinal)) { d.tickStyle },
        tickLength = TickLength.entries.getOrElse(p.getInt(KEY_TICK_LENGTH, d.tickLength.ordinal)) { d.tickLength },
        dialNumberSize = DialNumberSize.entries.getOrElse(p.getInt(KEY_DIAL_NUMBER_SIZE, d.dialNumberSize.ordinal)) { d.dialNumberSize },
        digitalTextSize = DigitalTextSize.entries.getOrElse(p.getInt(KEY_DIGITAL_TEXT_SIZE, d.digitalTextSize.ordinal)) { d.digitalTextSize },
        tiltDepth = TiltDepth.entries.getOrElse(p.getInt(KEY_TILT_DEPTH, d.tiltDepth.ordinal)) { d.tiltDepth },
        hideClock = p.getBoolean(KEY_HIDE_CLOCK, d.hideClock),
        hideTransparency = p.getFloat(KEY_HIDE_TRANSPARENCY, d.hideTransparency).coerceIn(0f, HIDE_MAX_TRANSPARENCY),
        hideSchedule = p.getBoolean(KEY_HIDE_SCHEDULE, d.hideSchedule),
        scheduleHideTransparency = p.getFloat(KEY_SCHEDULE_HIDE_TRANSPARENCY, d.scheduleHideTransparency).coerceIn(0f, HIDE_MAX_TRANSPARENCY),
        batteryDisplay = BatteryDisplay.entries.getOrElse(p.getInt(KEY_BATTERY_DISPLAY, d.batteryDisplay.ordinal)) { d.batteryDisplay },
        batteryFullAlert = BatteryFullAlert.entries.getOrElse(p.getInt(KEY_BATTERY_FULL, d.batteryFullAlert.ordinal)) { d.batteryFullAlert },
        batteryUnplugAlert = p.getBoolean(KEY_BATTERY_UNPLUG, d.batteryUnplugAlert),
        batteryLowAlert = BatteryLowAlert.entries.getOrElse(p.getInt(KEY_BATTERY_LOW, d.batteryLowAlert.ordinal)) { d.batteryLowAlert },
        nightColor = NightColor.entries.getOrElse(p.getInt(KEY_NIGHT_COLOR, d.nightColor.ordinal)) { d.nightColor },
        nightBrightness = NightBrightness.entries.getOrElse(p.getInt(KEY_NIGHT_BRIGHTNESS, d.nightBrightness.ordinal)) { d.nightBrightness },
        nightOffTimer = NightOffTimer.entries.getOrElse(p.getInt(KEY_NIGHT_TIMER, d.nightOffTimer.ordinal)) { d.nightOffTimer },
    )
}

fun saveClockSettings(context: Context, s: ClockSettings) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
        putInt(KEY_DIAL_THEME, s.theme.ordinal)
        putInt(KEY_DIAL_ANIMATION, s.animation.ordinal)
        putInt(KEY_DIGITAL_ANIMATION, s.digitalAnimation.ordinal)
        putInt(KEY_DISPLAY_MODE, s.mode.ordinal)
        putBoolean(KEY_SHOW_SECONDS, s.showSeconds)
        putInt(KEY_DIGITAL_COLOR, s.digitalColor.ordinal)
        putBoolean(KEY_DIGITAL_BOLD, s.digitalBold)
        putBoolean(KEY_DIGITAL_NEON, s.digitalNeon)
        putInt(KEY_DIGITAL_SCROLL, s.digitalScroll.ordinal)
        putLong(KEY_BACKGROUND_VERSION, s.backgroundVersion)
        putString(KEY_WEB_URL, s.webUrl)
        putInt(KEY_CAMERA_BG, s.cameraBg.ordinal)
        putString(KEY_VIDEO_URIS, s.videoUris.joinToString("\n"))
        putBoolean(KEY_VIDEO_SOUND, s.videoSound)
        putBoolean(KEY_VIDEO_REPEAT, s.videoRepeat)
        putString(KEY_SLIDE_EFFECT, s.slideEffect.name)
        putBoolean(KEY_IMAGE_REPEAT, s.imageRepeat)
        putInt(KEY_SLIDE_SECONDS, s.slideSeconds)
        putBoolean(KEY_CAMERA_SOUND, s.cameraSound)
        putInt(KEY_POWER_MODE, s.powerMode.ordinal)
        putFloat(KEY_BLACK_TRANSPARENCY, s.blackTransparency)
        putInt(KEY_AUTO_CLOSE, s.autoClose.ordinal)
        putInt(KEY_DIAL_NUMBERS, s.dialNumbers.ordinal)
        putInt(KEY_DIGITAL_DATE, s.digitalDate.ordinal)
        putInt(KEY_DIGITAL_DATE_COLOR, s.digitalDateColor.ordinal)
        putInt(KEY_SPLIT_SIDE, s.splitSide?.ordinal ?: -1)
        putFloat(KEY_SPLIT_RATIO, s.splitRatio)
        putInt(KEY_RIM_WIDTH, s.rimWidth.ordinal)
        putInt(KEY_TICK_STYLE, s.tickStyle.ordinal)
        putInt(KEY_TICK_LENGTH, s.tickLength.ordinal)
        putInt(KEY_DIAL_NUMBER_SIZE, s.dialNumberSize.ordinal)
        putInt(KEY_DIGITAL_TEXT_SIZE, s.digitalTextSize.ordinal)
        putInt(KEY_TILT_DEPTH, s.tiltDepth.ordinal)
        putBoolean(KEY_HIDE_CLOCK, s.hideClock)
        putFloat(KEY_HIDE_TRANSPARENCY, s.hideTransparency)
        putBoolean(KEY_HIDE_SCHEDULE, s.hideSchedule)
        putFloat(KEY_SCHEDULE_HIDE_TRANSPARENCY, s.scheduleHideTransparency)
        putInt(KEY_BATTERY_DISPLAY, s.batteryDisplay.ordinal)
        putInt(KEY_BATTERY_FULL, s.batteryFullAlert.ordinal)
        putBoolean(KEY_BATTERY_UNPLUG, s.batteryUnplugAlert)
        putInt(KEY_BATTERY_LOW, s.batteryLowAlert.ordinal)
        putInt(KEY_NIGHT_COLOR, s.nightColor.ordinal)
        putInt(KEY_NIGHT_BRIGHTNESS, s.nightBrightness.ordinal)
        putInt(KEY_NIGHT_TIMER, s.nightOffTimer.ordinal)
    }
}

private val DialPadding = 16.dp

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun ClockScreen(
    settings: ClockSettings,
    onSettingsChange: (ClockSettings) -> Unit,
    modifier: Modifier = Modifier,
    /** 다른 앱에서 "공유 → 시계" 로 받은 유튜브 주소 (없으면 null). */
    incomingWeb: String? = null,
    onIncomingWebConsumed: () -> Unit = {},
    /** 음악 재생기 (화면 회전에도 유지되도록 액티비티의 ViewModel). */
    music: MusicViewModel? = null,
    /** 배경(동영상) 재생기 (재생 위치 슬라이더용). */
    video: VideoBackgroundViewModel? = null,
    /** 축소 화면(PIP) 중이면 true: 버튼을 모두 숨기고 시계만. */
    inPip: Boolean = false,
    /** [⧉ 축소] 버튼: 축소 화면으로 전환 (인자 = 디지털 모드인지). null 이면 버튼 없음. */
    onEnterPip: ((digital: Boolean) -> Unit)? = null,
    /** 위젯을 눌러 들어올 때마다 1씩 커짐: 버튼을 숨기고 상태바·내비게이션바까지 감춘 전체화면으로. */
    fullscreenRequest: Int = 0,
    /** 자체 화면 분할: 시계가 있는 자리 (null = 전체 화면). */
    split: SplitSide? = null,
    /** [화면분할] 버튼·한 손가락 스와이프로 분할 자리를 바꿈 (null = 분할 해제). null 이면 기능 없음. */
    onSplitChange: ((SplitSide?) -> Unit)? = null,
    /** 시스템 화면 분할로 다른 앱과 나란히 떠 있는지 ([화면분할] 메뉴에 [분할 해제] 만). */
    inSystemSplit: Boolean = false,
    /** 시스템 화면 분할 중 시계 창이 놓인 자리 (스와이프 방향 판단용, 모르면 null). */
    systemSplitSide: () -> SplitSide? = { null },
) {
    val theme = settings.theme
    var now by remember { mutableStateOf(LocalTime.now()) }
    var today by remember { mutableStateOf(LocalDate.now()) }

    // 고급 모드: 0.05초마다(1초에 20번) 갱신 → 초침이 부드럽게 흐름.
    // 전원 절약 모드: 1초에 한 번, 초가 바뀌는 순간에 맞춰 갱신 → 초침 "똑딱", CPU 크게 절약.
    // 초침이 없을 때 (아날로그/하이브리드 + 초침 끔): 분이 바뀌는 순간에만 1분에 한 번 갱신 → 전력 절약.
    // (디지털은 초까지 표시하므로 해당 없음)
    val minuteOnly = settings.mode != DisplayMode.Digital && !settings.showSeconds
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(settings.powerMode, minuteOnly, lifecycle) {
        val saving = settings.powerMode == PowerMode.Saving
        // 앱이 보일 때만 갱신. 다시 보이면 즉시 현재 시각으로 (화면이 꺼졌다 켜져도 1분 늦게 보이지 않게)
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
        while (true) {
            now = when {
                minuteOnly -> LocalTime.now().withSecond(0).withNano(0) // 분침이 분 눈금에 정확히
                saving -> LocalTime.now().withNano(0)
                else -> LocalTime.now()
            }
            today = LocalDate.now()
            delay(
                when {
                    minuteOnly -> 60_000L - System.currentTimeMillis() % 60_000L
                    saving -> 1_000L - System.currentTimeMillis() % 1_000L
                    else -> 50L
                },
            )
        }
        }
    }

    // 스크롤: 켤 때(꺼짐 → 방향)는 경고 창에서 [스크롤] 을 눌러야만 시작. 켠 뒤 30분이 지나면 저절로 끔.
    // (전체 화면을 계속 다시 그리므로 오래 켜 두면 폰이 뜨거워짐) 이미 스크롤 중에 방향만 바꾸면 창 없이, 30분은 이어서 셈.
    // 흔들기는 스크롤 방향과 따로 켜고 끔 (함께 쓸 수 있음). 경고 창·30분 자동 끔은 둘을 하나로 봄.
    var scrollAsk by remember { mutableStateOf<DigitalScroll?>(null) }
    val scrollSettings by rememberUpdatedState(settings)
    val scrollOnChange by rememberUpdatedState(onSettingsChange)
    fun ClockSettings.moving() = digitalScroll != DigitalScroll.Off || digitalTilt || digitalTiltH
    // 메뉴·끌기에서 고른 항목을 설정에 반영: OFF = 둘 다 끔, 흔들기 = 켜기/끄기, 방향 = 방향만 바꿈 (눕히기는 그대로)
    fun withScroll(s: ClockSettings, dir: DigitalScroll) = when (dir) {
        DigitalScroll.Off -> s.copy(digitalScroll = DigitalScroll.Off, digitalTilt = false, digitalTiltH = false)
        DigitalScroll.Tilt -> s.copy(digitalTilt = !s.digitalTilt)
        DigitalScroll.TiltH -> s.copy(digitalTiltH = !s.digitalTiltH)
        else -> s.copy(digitalScroll = dir)
    }
    fun requestScroll(dir: DigitalScroll) {
        val s = scrollSettings
        val next = withScroll(s, dir)
        if (s.moving() || !next.moving()) {
            scrollOnChange(next)
        } else {
            scrollAsk = dir
        }
    }
    val scrolling = settings.moving()
    val scrollContext = LocalContext.current
    LaunchedEffect(scrolling) {
        if (!scrolling) return@LaunchedEffect
        delay(SCROLL_MAX_MS)
        scrollOnChange(scrollSettings.copy(digitalScroll = DigitalScroll.Off, digitalTilt = false, digitalTiltH = false))
        Toast.makeText(scrollContext, "스크롤을 30분 동안 해서 껐습니다 (폰 온도 보호)", Toast.LENGTH_LONG).show()
    }
    scrollAsk?.let { dir ->
        ScrollWarningDialog(
            onScroll = {
                scrollAsk = null
                scrollOnChange(withScroll(scrollSettings, dir))
            },
            onCancel = { scrollAsk = null },
        )
    }

    val style = dialStyle(theme)

    val digitalOnly = settings.mode == DisplayMode.Digital

    // 화면을 누를 때마다 버튼 보이기/숨기기 (회전해도 유지)
    // 앱은 항상 버튼 없이 시작 (화면을 누르면 버튼이 나타남)
    var controlsVisible by rememberSaveable { mutableStateOf(false) }
    // 동영상 배경이 나오는 중이면 누를 때마다: 메뉴 없음 → 동영상 전용 메뉴 → 기존 전체 메뉴 → 메뉴 없음
    var videoPanel by rememberSaveable { mutableStateOf(false) }
    // 전체화면: 상태바/내비게이션바 숨김. 앱은 항상 전체화면으로 시작하고,
    // 화면을 눌러 버튼을 다시 보이면 바도 돌아옴. 앱이 떠 있을 때 위젯을 누르면 다시 전체화면으로.
    // 유튜브 주소를 공유받으면 버튼이 숨겨져 있어도 유튜브 창이 보이도록 다시 표시
    var widgetFullscreen by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(fullscreenRequest) {
        if (fullscreenRequest > 0) {
            controlsVisible = false
            widgetFullscreen = true
        }
    }
    LaunchedEffect(incomingWeb) {
        if (incomingWeb != null) {
            controlsVisible = true
            widgetFullscreen = false
        }
    }
    val window = (LocalContext.current as? Activity)?.window
    LaunchedEffect(widgetFullscreen, window) {
        val w = window ?: return@LaunchedEffect
        val bars = WindowCompat.getInsetsController(w, w.decorView)
        if (widgetFullscreen) {
            // 가장자리에서 밀면 잠깐 나타났다가 다시 숨음
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            bars.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // 커플 등록 창: [커플] → 커플 등록 을 직접 고를 때만 엶 (앱을 시작할 때 저절로 띄우지 않음)
    val appContext = LocalContext.current
    var userDialog by rememberSaveable { mutableStateOf(false) }
    // [보내기] (배경화면 전송) 로 보낼 종류: 전용 메뉴의 종이비행기 · [play] → 이미지 → [커플에게 보내기] (사진 1장은 전용 메뉴가 없음)
    var sendKind by remember { mutableStateOf<BgShare.Kind?>(null) }
    // [모드] → 도움말 / 정보 창 (화면을 돌려도 유지)
    var helpOpen by rememberSaveable { mutableStateOf(false) }
    var aboutOpen by rememberSaveable { mutableStateOf(false) }
    // [모드] → 설정 백업 · 복원 창
    var backupOpen by rememberSaveable { mutableStateOf(false) }

    // 배터리: 지금 상태 + 충전 완료·충전기 빠짐·배터리 부족 안내 (화면 위쪽 가운데에 잠깐, 알림음 한 번)
    val battery by rememberBatteryState()
    var batteryAlert by remember { mutableStateOf<BatteryAlert?>(null) }
    BatteryAlertWatcher(
        state = battery,
        full = settings.batteryFullAlert,
        unplug = settings.batteryUnplugAlert,
        low = settings.batteryLowAlert,
    ) { alert ->
        batteryAlert = alert
        playBatteryAlertSound(appContext)
    }
    // 안내는 저절로 사라지지 않음: 누르거나, 충전기 상태가 바뀌어 더는 필요 없을 때만 지움
    // (충전 완료 → 충전기를 빼면, 충전기 빠짐·배터리 부족 → 충전기를 꽂으면)
    LaunchedEffect(battery) {
        val b = battery
        val a = batteryAlert
        if (b != null && a != null && a.isResolvedBy(b)) batteryAlert = null
    }

    // 축소 화면(PIP) 중에는 작은 창에 시계만 보이도록 버튼을 모두 숨김
    val showControls = controlsVisible && !inPip

    // 우하단 버튼 줄의 높이 (px): 세로 화면 투명도 슬라이더를 그 위 빈 칸에 놓기 위해
    var bottomControlsPx by remember { mutableIntStateOf(0) }
    // 좌상단 버튼 줄의 높이 (px): 가로 화면 투명도 슬라이더를 그 아래에 놓기 위해
    var topControlsPx by remember { mutableIntStateOf(0) }

    val menuHost = remember { InlineMenuHost() }
    // 버튼을 숨기면 열려 있던 메뉴도 함께 사라지도록 (숨겨진 버튼의 메뉴가 남지 않게)
    LaunchedEffect(showControls) { if (!showControls) menuHost.current = null }

    val haptic = LocalHapticFeedback.current

    // [시계 닫히는 시간]: 화면을 만질 때마다, 그리고 앱이 다시 화면에 나타날 때마다 처음부터 다시 셈.
    // 시간이 다 되면 앱을 닫음 → 화면 켜짐 유지가 풀려 폰이 평소대로 화면을 끔. Off = 무한.
    var touchCount by remember { mutableIntStateOf(0) }
    val activity = LocalContext.current as? Activity
    LaunchedEffect(settings.autoClose, touchCount, lifecycle) {
        val limitMs = settings.autoClose.seconds * 1_000L
        if (limitMs <= 0L || activity == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // 실제 경과 시간(elapsedRealtime)으로 판단: 폰이 잠들어 delay 가 늦어져도 정확히 닫힘
            val deadline = SystemClock.elapsedRealtime() + limitMs
            while (true) {
                val remain = deadline - SystemClock.elapsedRealtime()
                if (remain <= 0L) {
                    // 닫히는 순간 알림 + 팝업(토스트): 시보·약·시간표 등은 앱이 닫혀도 계속 동작
                    val msg = "메인화면만 닫고, 백그라운드에서 계속 동작합니다"
                    com.jwsft.couplelook.InfoNotice.post(activity, com.jwsft.couplelook.InfoNotice.ID_CLOSED, "시계 화면 닫힘", msg)
                    android.widget.Toast.makeText(activity.applicationContext, msg, android.widget.Toast.LENGTH_LONG).show()
                    activity.finish()
                    break
                }
                delay(remain.coerceAtMost(60_000L))
            }
        }
    }

    // 전용 상세 메뉴: 동영상 배경 → 동영상 메뉴, 사진 여러 장 배경 → 슬라이드쇼 메뉴, 아니면 음악 (곡 목록이 있을 때)
    // 카메라 배경은 다른 배경보다 우선 (MainActivity 와 같은 순서)
    val cameraOn = !inPip && settings.cameraBg != CameraBg.Off && hasCameraPermission(appContext)
    val slidesOn = !cameraOn && !inPip && video?.shown != true && settings.backgroundVersion != 0L &&
        settings.cameraBg == CameraBg.Off && normalizeWebUrl(settings.webUrl) == null && SlideshowUi.count > 1
    val panelSource: MediaPanelSource? = when {
        inPip || slidesOn || cameraOn -> null
        video?.shown == true -> video
        music != null && music.tracks.isNotEmpty() -> music
        else -> null
    }
    val anyPanel = panelSource != null || slidesOn || cameraOn
    // 폰을 뒤집으면 음악·백색 소음을 끄고 앱을 백그라운드로 보냄 (동영상·카메라는 앱을 나갈 때처럼 멈춤)
    FlipPauseEffect()
    // 폰을 세게 흔들면 손전등 켜기 (메뉴에 없는 숨은 기능, 끄기는 메뉴의 손전등으로)
    ShakeFlashEffect()
    // 재생기가 사라지면 닫고, 5분 동안 만지지 않으면 저절로 닫음
    LaunchedEffect(anyPanel) { if (!anyPanel) videoPanel = false }
    // 전체 메뉴에서 카메라 · 슬라이드쇼 · 동영상 · 음악을 새로 켜면 바로 그 전용 메뉴
    // (전체 메뉴 → 메뉴 없음 → 전용 메뉴 로 한 번 더 누르지 않게). 전체 메뉴가 열려 있을 때만:
    // 앱 시작·회전으로 다시 그리거나 재생기가 늦게 준비될 때는 메뉴를 바꾸지 않음
    val panelKind = when {
        cameraOn -> "camera"
        slidesOn -> "slides"
        panelSource != null && panelSource === video -> "video"
        panelSource != null -> "music"
        else -> null
    }
    var prevPanelKind by remember { mutableStateOf(panelKind) }
    LaunchedEffect(panelKind) {
        if (panelKind != null && panelKind != prevPanelKind && controlsVisible) {
            controlsVisible = false
            videoPanel = true
        }
        prevPanelKind = panelKind
    }
    LaunchedEffect(videoPanel, touchCount) {
        if (!videoPanel) return@LaunchedEffect
        delay(CONTROLS_IDLE_HIDE_MS)
        videoPanel = false
    }

    // 메뉴 설정 버튼: 보이는 상태에서 5분 동안 화면을 만지지 않으면 저절로 숨김 (만질 때마다 처음부터 다시 셈)
    LaunchedEffect(showControls, touchCount) {
        if (!showControls) return@LaunchedEffect
        delay(CONTROLS_IDLE_HIDE_MS)
        controlsVisible = false
    }

    // 한 손가락 스와이프에서 최신 값을 쓰도록
    val latestOnSplitChange by rememberUpdatedState(onSplitChange)
    val screenLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val latestLandscape by rememberUpdatedState(screenLandscape)
    val latestSplit by rememberUpdatedState(split)
    val latestSystemSplit by rememberUpdatedState(inSystemSplit)
    val latestSystemSide by rememberUpdatedState(systemSplitSide)

    // OLED 번인 방지: 3분마다 시계 화면 전체를 4dp 씩 옮김 (가운데 → 8방향, 27분에 한 바퀴. 눈에 거의 안 띔)
    var burnInStep by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(BURN_IN_SHIFT_MS)
            burnInStep = (burnInStep + 1) % burnInSteps.size
        }
    }
    val burnInPx = with(LocalDensity.current) { BurnInShift.toPx() }

    CompositionLocalProvider(LocalInlineMenuHost provides menuHost) {
    Box(
        modifier
            .graphicsLayer {
                // 축소 화면(PIP)은 창이 작아서 옮기지 않음
                if (!inPip) {
                    val (dx, dy) = burnInSteps[burnInStep]
                    translationX = dx * burnInPx
                    translationY = dy * burnInPx
                }
            }
            // 화면을 만지면 [시계 닫히는 시간] 을 처음부터 다시 셈 (누르기·끌기 동작은 그대로 전달)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        if (e.type == PointerEventType.Press) touchCount++
                    }
                }
            }
            // 한 손가락 스와이프 → 화면 분할 / 분할 해제 / 앱 종료 (모든 모드 공통, 규칙은 [swipeAction]).
            // 버튼·슬라이더·메뉴 등 화면 위 다른 것이 먼저 받은 끌기는 무시 (Main 단계에서 그 뒤에 봄).
            // 손가락이 조금이라도 끌리면 그 움직임을 소비 → 손을 뗄 때 "화면 누르기"(버튼 보이기/숨기기) 로 처리되지 않음.
            .pointerInput(inPip) {
                if (inPip) return@pointerInput
                val minPx = SwipeMin.toPx()
                val slop = viewConfiguration.touchSlop
                awaitPointerEventScope {
                    while (true) {
                        var e = awaitPointerEvent()
                        if (e.type != PointerEventType.Press || e.changes.count { it.pressed } != 1) continue
                        val id = e.changes.first { it.pressed }.id
                        var dx = 0f
                        var dy = 0f
                        var valid = true
                        while (true) {
                            e = awaitPointerEvent()
                            if (e.changes.count { it.pressed } > 1) valid = false // 두 손가락이 됨 → 무시
                            val c = e.changes.firstOrNull { it.id == id } ?: break
                            if (c.pressed && c.previousPressed) {
                                if (c.isConsumed) valid = false // 슬라이더·메뉴 스크롤 등이 먼저 가져감
                                dx += c.position.x - c.previousPosition.x
                                dy += c.position.y - c.previousPosition.y
                                if (valid && (abs(dx) > slop || abs(dy) > slop)) c.consume()
                            }
                            if (!c.pressed) break
                        }
                        if (!valid) continue
                        val dir = when {
                            abs(dx) > abs(dy) && dx >= minPx -> SwipeDir.Right
                            abs(dx) > abs(dy) && dx <= -minPx -> SwipeDir.Left
                            abs(dy) > abs(dx) && dy <= -minPx -> SwipeDir.Up
                            abs(dy) > abs(dx) && dy >= minPx -> SwipeDir.Down
                            else -> null
                        } ?: continue
                        // 시스템 분할 중에는 시계 창이 놓인 자리를 자체 분할 자리처럼 봄 (시계 쪽 = 앱 종료, 상대 앱 쪽 = 분할 해제)
                        val splitNow = latestSplit ?: if (latestSystemSplit) latestSystemSide() else null
                        when (val action = swipeAction(dir, splitNow, latestSystemSplit, latestLandscape)) {
                            SwipeAction.None -> {}
                            SwipeAction.Exit -> {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                activity?.finish()
                            }
                            SwipeAction.Unsplit -> {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                latestOnSplitChange?.invoke(null)
                            }
                            is SwipeAction.Split -> {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                latestOnSplitChange?.invoke(action.side)
                            }
                        }
                    }
                }
            }
            .combinedClickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null, // 누를 때 물결 효과 없이
            // 화면을 꾹 누르고 있으면 스크롤·흔들기 종료 (모든 모드)
            onLongClick = if (settings.moving()) {
                {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onSettingsChange(settings.copy(digitalScroll = DigitalScroll.Off, digitalTilt = false, digitalTiltH = false))
                }
            } else {
                null
            },
        ) {
            when {
                // 메뉴 없음 → 동영상·음악 전용 메뉴
                anyPanel && !controlsVisible && !videoPanel -> videoPanel = true
                // 동영상 전용 메뉴 → 기존 전체 메뉴
                videoPanel -> {
                    videoPanel = false
                    controlsVisible = true
                    widgetFullscreen = false
                }
                else -> {
                    controlsVisible = !controlsVisible
                    if (controlsVisible) widgetFullscreen = false // 버튼을 다시 보이면 전체화면 해제
                }
            }
        },
    ) {
        if (digitalOnly) {
            // 디지털 시계 뒤 애니메이션 (글자 색으로 칠함). 애니메이션은 제자리, 글자만 스크롤·흔들기
            DigitalAnimationLayer(
                animation = settings.digitalAnimation,
                palette = digitalPalette(settings.digitalColor),
                frameMs = settings.powerMode.frameMs,
                modifier = Modifier.fillMaxSize(),
            )
            // 디지털: 글자(시각·날짜)를 끌면 손가락을 따라 움직이고, 놓으면 그 방향으로 스크롤 (설정에 저장됨).
            // 글자 밖 빈 공간에서 밀면 한 손가락 스와이프 (화면 분할·앱 종료)
            BigDigitalClock(
                time = now,
                textSize = settings.digitalTextSize,
                onScrollChange = { requestScroll(it) }, // 꺼진 상태에서 켜면 경고 창
                color = settings.digitalColor,
                bold = settings.digitalBold,
                neon = settings.digitalNeon,
                scroll = settings.digitalScroll,
                tilt = settings.digitalTilt,
                tiltH = settings.digitalTiltH,
                tiltDepth = settings.tiltDepth,
                powerMode = settings.powerMode,
                date = today,
                datePosition = settings.digitalDate,
                dateColor = settings.digitalDateColor,
                modifier = Modifier
                    .fillMaxSize()
                    // Hide: 날짜·시분초 글자를 반투명으로
                    .then(if (settings.hideClock) Modifier.graphicsLayer { alpha = 1f - settings.hideTransparency } else Modifier)
                    .padding(DialPadding),
            )
        } else {
            // 아날로그·하이브리드도 스크롤·흔들기 (시계판을 끌면 그 방향으로 스크롤)
            AnalogClockArea(settings, style, now, today, onScrollChange = { requestScroll(it) })
        }

        // 버튼 묶음 A (좌상단): [모드 ▾](화면·시계Hide·자동 기능·닫힘·초기화·백업·배터리) + [💑 커플 ▾](커플 등록·커플룩 자동 받기·보내기·TailScale)
        //                      + [아나로그 시계 ▾](on/off·하이브리드·초침·디자인·스크롤)
        //                      + [디지탈 시계 ▾](on/off·글자·초침·스크롤) + [🔔 스케쥴 ▾](약·시간표·일정표·기념일·시보·알람) + [📅 달력...]
        //                      ([⧉ 화면] 은 [모드 ▾] 의 1번째 항목 [화면 ›] 으로 옮김)
        // 버튼 줄은 모드와 상관없이 늘 같음 (모드를 바꿔도 버튼 자리가 움직이지 않음)
        val modeControls: @Composable () -> Unit = {
            ControlsGroup(alignEnd = false) { // 가로 화면: 왼쪽부터 옆으로, 세로 화면: 위에서 아래로
                ModeMenu(
                    settings = settings,
                    onSettingsChange = onSettingsChange,
                    battery = battery,
                    onReset = { onSettingsChange(ClockSettings()) },
                    onBackup = { backupOpen = true },
                    onHelp = { helpOpen = true },
                    onAbout = { aboutOpen = true },
                    // 1번째 항목 [화면 ›] → 축소 / 上 분할 / 下 분할 (가로: 左/右, 분할 중이면 분할 해제) / 수면등 / 손전등
                    screen = ScreenArgs(
                        onEnterPip = onEnterPip?.let { pip -> { pip(digitalOnly) } },
                        current = split,
                        systemSplit = inSystemSplit,
                        onSplitChange = if (inPip) null else onSplitChange,
                    ),
                )
                // [💑 커플 ▾] → 커플 등록 · 커플룩 자동 받기 · 커플룩 보내기 · TailScale 설치 (묶음 A 2번째)
                CoupleMenu(settings, music, onCoupleRegister = { userDialog = true })
                AnalogClockMenu(settings, onSettingsChange, requestScroll = { requestScroll(it) })
                DigitalClockMenu(settings, onSettingsChange, requestScroll = { requestScroll(it) })
                // [🔔 스케쥴 ▾] → 약 · 시간표 · 일정표 · 기념일 · 시보 · 알람 · 스케쥴Hide (모든 모드 공통)
                ChimeAlarmButton(extraSections = listOf(scheduleHideSection(settings, onSettingsChange)))
            }
        }

        // 버튼 묶음 B (우하단): [🔄 일정관리 연동 ▾] [▶ play ▾](이미지·동영상·음악·인터넷·투명도) [🚗 차량 ▾] [📹 CCTV ▾] [📅 달력...]
        val styleControls: @Composable () -> Unit = {
            ControlsGroup(alignEnd = true) { // 가로 화면: 오른쪽 끝에 옆으로, 세로 화면: 아래쪽에 위에서 아래로
                // [🔄 일정관리 연동 ▾] → 구글 · 네이버 · 카카오 · 아웃룩 일정표 (묶음 B 맨 앞, 예전 묶음 A 맨 끝)
                CalLinkButton()
                // [▶ play ▾] → 이미지 / 동영상 / 음악 / 인터넷 를 구분선으로 나눈 한 메뉴 (모든 모드 공통)
                BackgroundButton(
                    settings, onSettingsChange, video, music,
                    incomingWeb = incomingWeb,
                    onIncomingWebConsumed = onIncomingWebConsumed,
                    onSendImages = { sendKind = BgShare.Kind.Images },
                )
                // [🚗 차량 ▾] → 내 차 설정 / 주차 위치 보기
                if (!inPip) CarMenu()
                // [📹 CCTV ▾] → 설정 / 침입탐지 개시 / 침입탐지 종료
                if (!inPip) CctvMenu()
                // [📅 달력...] → 달력 · 날씨 · 일출일몰 · 세계시 (모든 모드 공통, 묶음 B 맨 끝)
                CalendarButton()
            }
        }

        // 버튼 배치: A 는 좌상단, B 는 우하단.
        // 가로 화면 = 버튼을 옆으로 나란히 (좁으면 다음 줄로), 세로 화면 = 버튼을 위에서 아래로 한 줄씩 ([ControlsGroup]).
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart),
        ) {
            Box(
                Modifier
                    .onSizeChanged { topControlsPx = it.height } // 투명도 슬라이더 자리 계산용
                    .padding(top = 4.dp, start = 8.dp, end = 8.dp),
            ) { modeControls() }
        }
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd),
        ) {
            Box(
                Modifier
                    .onSizeChanged { bottomControlsPx = it.height } // 투명도 슬라이더 자리 계산용
                    .padding(bottom = 4.dp, start = 8.dp, end = 8.dp),
            ) { styleControls() }
        }

        // 투명도 슬라이더는 [배경 ▾] → 투명도 로 옮김 (화면 위에는 두지 않음)

        // 열린 목록 메뉴는 별도 창이 아니라 이 화면 맨 위에 그림 (터치가 뒤로 새지 않도록)
        // 배터리 표시 (오른쪽 위): 버튼이 숨겨진 깨끗한 시계 화면에서만. 버튼을 보이면 상태바가 돌아오므로 감춤
        val batteryNow = battery
        val showBattery = batteryNow != null && !showControls && !inPip && !(videoPanel && anyPanel) && when (settings.batteryDisplay) {
            BatteryDisplay.Off -> false
            BatteryDisplay.Charging -> batteryNow.plugged
            BatteryDisplay.Always -> true
        }
        if (showBattery && batteryNow != null) {
            BatteryIndicator(batteryNow, Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 12.dp))
        }
        // 위쪽 가운데: 휴대폰 이동 속도 "42 km/h" ([🚗 차량 ▾] → ☑ 속도 표시, 버튼을 숨긴 시계 화면에서)
        val speedCtx = LocalContext.current
        val showSpeed = remember(com.jwsft.couplelook.auto.CarStore.version) {
            com.jwsft.couplelook.auto.CarStore.speedVisible(speedCtx)
        }
        if (showSpeed && !showControls && !inPip) {
            SpeedIndicator(Modifier.align(Alignment.TopCenter).padding(top = 4.dp))
        }
        // 그 밑에 시간표 상황: "근무 중 · 본사 (~18:00)" / "다음: 3교시 영어 11:00 (25분 후)"
        // (카메라·슬라이드쇼·동영상·음악 전용 메뉴가 떠 있는 동안은 메뉴와 겹치지 않게 숨김)
        // 스케쥴Hide ([🔔 스케쥴 ▾] → [스케쥴Hide]): 이 스케쥴 글자들을 반투명으로, 100% 면 아예 그리지 않음 ([더보기...] 도 못 누름)
        val scheduleAlpha = if (settings.hideSchedule) 1f - settings.scheduleHideTransparency else 1f
        if (!showControls && !inPip && !(videoPanel && anyPanel) && scheduleAlpha > 0f) {
            val scheduleHide = if (scheduleAlpha < 1f) Modifier.graphicsLayer { alpha = scheduleAlpha } else Modifier
            Column(
                Modifier.align(Alignment.TopStart).then(scheduleHide).padding(top = 8.dp, start = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ScheduleStatusText()
            }
            // 왼쪽 아래: 기념일 (오늘인 것 · D-day · 경과 일수, 1시간마다 다시 계산)
            AnniversaryLines(Modifier.align(Alignment.BottomStart).then(scheduleHide).padding(start = 12.dp, bottom = 12.dp).navigationBarsPadding())
        }
        // 자동 기능 안내 (시계 찾기·출근·귀가·relax): 위쪽 가운데, 누르면 닫힘 (알람음도 멈춤)
        com.jwsft.couplelook.auto.AutoUi.banner?.let { text ->
            if (!inPip) {
                AutoBanner(
                    text,
                    onDismiss = {
                        com.jwsft.couplelook.auto.AutoUi.banner = null
                        // CCTV 침입탐지 중의 경보음은 안내를 눌러도 멈추지 않음 ([침입탐지 종료] + 종료 암호로만)
                        if (com.jwsft.couplelook.auto.CctvUi.phase == com.jwsft.couplelook.auto.CctvPhase.Idle) {
                            com.jwsft.couplelook.auto.AlarmTone.stop()
                        }
                    },
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 110.dp),
                )
            }
        }

        // CCTV 침입 탐지: 대기·작동 중 표시 (위쪽 가운데), 탐지 발견 → 화면 가득 큰 글씨 + [침입탐지 종료]
        // [보내기] (배경화면 전송): 지금 동영상 · 음악 · 슬라이드쇼 파일들을 상대 폰으로 (BgShare.kt)
        panelSource?.let { src ->
            if (videoPanel) VideoControlPanel(src, onSend = { sendKind = if (src === video) BgShare.Kind.Video else BgShare.Kind.Music })
        }
        if (videoPanel && slidesOn) SlideshowControlPanel(
            settings, onSettingsChange, onClose = { videoPanel = false },
            onSend = { sendKind = BgShare.Kind.Images },
        )
        // 종이비행기 [보내기]: 먼저 ip주소 · 이메일 중 고르고, [커플] → [커플룩 보내기(ip주소)] · [커플룩 보내기(이메일)] 와 같은 창으로
        var sendWay by remember { mutableStateOf<String?>(null) } // null = 고르는 중, "ip" · "mail"
        // 동영상 · 슬라이드쇼 배경일 때는 음악 패널이 안 나오므로, 듣고 있는 음악도 함께 보낼 수 있게 (고르는 창의 체크)
        var withMusic by remember { mutableStateOf(false) }
        sendKind?.let { kind ->
            val context = LocalContext.current
            val tracks = music?.tracks.orEmpty().size
            val canAddMusic = kind != BgShare.Kind.Music && tracks > 0
            val kinds = listOf(kind) + (if (canAddMusic && withMusic) listOf(BgShare.Kind.Music) else emptyList()) + BgShare.Kind.Look
            val what = kinds.joinToString(" + ") { bgShareWhat(context, it, settings, music) }
            val jobs = kinds.map { bgShareJob(it, settings, music) } // + 시계 화면 설정
            val done = { sendKind = null; sendWay = null; withMusic = false }
            when (sendWay) {
                "ip" -> BgShareSendDialog(what = what, jobs = jobs, onDismiss = done)
                "mail" -> CoupleMailSendDialog(what = what, jobs = jobs, onDismiss = done, onRegister = { done(); userDialog = true })
                else -> AlertDialog(
                    onDismissRequest = done,
                    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
                    modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 560.dp),
                    title = { Text("커플에게 보내기") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            Text("$what 을(를) 어떻게 보낼까요?", style = MaterialTheme.typography.bodyMedium)
                            if (canAddMusic) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = withMusic, onCheckedChange = { withMusic = it })
                                    Text("듣고 있는 음악 ${tracks}곡도 함께 보내기", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            val ipButton: @Composable (Modifier) -> Unit = { m ->
                                Button(onClick = { sendWay = "ip" }, modifier = m) {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("ip주소로 보내기", maxLines = 1)
                                }
                            }
                            val mailButton: @Composable (Modifier) -> Unit = { m ->
                                Button(onClick = { sendWay = "mail" }, modifier = m) {
                                    Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("이메일로 보내기", maxLines = 1)
                                }
                            }
                            // 넓으면 한 줄에 둘, 좁은 세로 화면이면 위아래로 (예전엔 "ip주소 / 로 / 보내기" 3줄로 깨짐)
                            BoxWithConstraints {
                                if (maxWidth >= 400.dp) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ipButton(Modifier.weight(1f))
                                        mailButton(Modifier.weight(1f))
                                    }
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ipButton(Modifier.fillMaxWidth())
                                        mailButton(Modifier.fillMaxWidth())
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = { TextButton(onClick = done) { Text("취소") } },
                )
            }
        }
        if (videoPanel && cameraOn) CameraControlPanel(settings, onSettingsChange, onClose = { videoPanel = false })
        if (!inPip) CctvOverlay()
        // CCTV 화면 고정 (설정에서 켠 경우): 감시 중에는 시계 앱을 나가지 못하게
        CctvScreenPin()

        // 배터리 안내 (충전 완료·충전기 빠짐·배터리 부족): 화면 위쪽 가운데, 누르거나 충전기 상태가 바뀌면 닫힘
        batteryAlert?.let { alert ->
            if (!inPip) {
                BatteryAlertBanner(
                    alert = alert,
                    onDismiss = { batteryAlert = null },
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 56.dp),
                )
            }
        }
        // 충전기를 꽂으면 삼성 배터리 화면을 열고 10초 뒤 시계로 복귀 (축소 화면에서는 안 함)
        if (!inPip) ChargerConnectedEffect(battery)

        // 메뉴 항목이 연 창을 닫으면 그 메뉴로 돌아감 ([MenuReturn])
        val windowFocused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
        LaunchedEffect(windowFocused) { MenuReturn.onFocus(windowFocused, controlsVisible && !videoPanel) }
        // [뒤로] 버튼: 전용 메뉴 → 숨김, 전체 메뉴 버튼 → 숨김 (메뉴 팝업이 열려 있으면 팝업이 먼저 받음)
        BackHandler(enabled = !inPip && (videoPanel || controlsVisible)) {
            if (videoPanel) videoPanel = false else controlsVisible = false
        }
        InlineMenuLayer(menuHost)

        // 커플 등록 창 (축소 화면에서는 띄우지 않음)
        if (userDialog && !inPip) UserRegisterDialog(onDismiss = { userDialog = false })
        // 약 미리 알림 소리가 반복되는 동안: [확인] 창 (누르면 소리 멈춤, 최대 5분)
        if (!inPip) MedRemindDialog()
        // 도움말 / 정보 창 (축소 화면에서는 띄우지 않음)
        if (helpOpen && !inPip) HelpDialog(onDismiss = { helpOpen = false })
        if (aboutOpen && !inPip) AboutDialog(onDismiss = { aboutOpen = false })
        // 설정 백업 · 복원 창 ([모드] → 설정 백업 · 복원)
        if (backupOpen && !inPip) BackupDialog(onDismiss = { backupOpen = false })
        // 약 먹는 시간 관리 창 ([시보·알람] → 약 먹을 시간, 또는 30분 지남 알림을 눌러서)
        // 업데이트 전부터 약 먹을 시간을 쓰던 사람: 민감정보 동의가 없으면 알람이 멈추므로, 앱을 열 때 동의 창을 한 번 띄움
        val ctxForMed = LocalContext.current
        LaunchedEffect(Unit) {
            val c = ctxForMed.applicationContext
            val need = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.jwsft.couplelook.chime.MedStore.load(c).active && !com.jwsft.couplelook.chime.MedStore.consented(c)
            }
            if (need) MedicineUi.open = true
        }
        if (MedicineUi.open && !inPip) MedicineDialog(onDismiss = { MedicineUi.open = false })
        // 약 먹을 시간 30분 지남 팝업: [확인] 을 눌러야만 닫힘 (축소 화면에서는 기다렸다가 돌아오면 띄움)
        if (!inPip) MedicineLatePopup()
        if (!inPip) ChimeHourPopup()
        // 자동 기능 설정 창 ([시보·알람] → 자동 기능)
        if (AutoDialogUi.open && !inPip) AutoDialog(onDismiss = { AutoDialogUi.open = false })
        // 차량 연결 설정 창 ([🚗 차량 ▾] → 내 차 설정)
        if (com.jwsft.couplelook.auto.CarUi.open && !inPip) CarDialog(onDismiss = { com.jwsft.couplelook.auto.CarUi.open = false })
        if (com.jwsft.couplelook.auto.CarUi.share && !inPip) ParkingShareDialog(onDismiss = { com.jwsft.couplelook.auto.CarUi.share = false })
        if (!inPip && com.jwsft.couplelook.auto.CctvUi.settingsOpen) {
            CctvSettingsDialog(onDismiss = { com.jwsft.couplelook.auto.CctvUi.settingsOpen = false })
        }
        if (com.jwsft.couplelook.auto.CctvUi.askStop) {
            CctvStopDialog(onDismiss = { com.jwsft.couplelook.auto.CctvUi.askStop = false })
        }
        // 시간표 창 ([시보·알람] → 시간표: 근무 · 학교 · 학원)
        if (TimetableUi.open && !inPip) TimetableDialog(onDismiss = { TimetableUi.open = false })
        // 네이버 · 구글 · 카카오 일정표 창 ([시보·알람] → 각 일정표)
        if (!inPip) CalendarDialogs()
        // 기념일 창 ([시보·알람] → 기념일)
        if (AnniversaryUi.open && !inPip) AnniversaryDialog(onDismiss = { AnniversaryUi.open = false })

        // 수면등: 빛은 시계 밑(MainActivity 배경 자리)에 깔고, 여기서는 조절 막대와 [뒤로] 키만.
        // 조절 막대는 버튼이 보일 때만 화면 가운데에 (화면을 누르면 나오고, 버튼이 숨으면 같이 숨음)
        if (NightLight.on && !inPip) {
            BackHandler { NightLight.on = false }
            if (showControls) {
                NightLightPanel(
                    color = settings.nightColor,
                    brightness = settings.nightBrightness,
                    offTimer = settings.nightOffTimer,
                    onChange = { c, b, t -> onSettingsChange(settings.copy(nightColor = c, nightBrightness = b, nightOffTimer = t)) },
                    onExit = { NightLight.on = false },
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
    }
    }
}

/** Hide 투명도 슬라이더의 최대값 (100% = 시계 본체가 완전히 안 보임). */
internal const val HIDE_MAX_TRANSPARENCY = 1f

/** Hide 투명도 기본값 (50% = 반투명). */
internal const val HIDE_DEFAULT_TRANSPARENCY = 0.5f

/** 한 손가락 스와이프로 볼 최소 이동 거리 (이보다 짧으면 아무 일 없음). */
private val SwipeMin = 100.dp

private enum class SwipeDir { Left, Right, Up, Down }

private sealed interface SwipeAction {
    data object None : SwipeAction
    data object Exit : SwipeAction
    data object Unsplit : SwipeAction
    data class Split(val side: SplitSide) : SwipeAction
}

/**
 * 한 손가락 스와이프 규칙 (모든 모드 공통).
 *
 * 분할 안 됨 — 스와이프한 쪽에 시계, 반대쪽에 다른 앱:
 *  - 가로 화면: → 右 분할 (오른쪽 시계), ← 左 분할 (왼쪽 시계), ↑·↓ 앱 종료
 *  - 세로 화면: ↑ 上 분할 (위 시계),     ↓ 下 분할 (아래 시계),  ←·→ 앱 종료
 *
 * 자체 분할 중 — 시계 쪽으로 밀면 앱 종료, 다른 앱 쪽으로 밀면 분할 해제:
 *  - 左 시계: ← 앱 종료, → 분할 해제      - 右 시계: → 앱 종료, ← 분할 해제
 *  - 上 시계: ↑ 앱 종료, ↓ 분할 해제      - 下 시계: ↓ 앱 종료, ↑ 분할 해제
 *  - 분할 방향과 직각인 스와이프 (예: 左 시계에서 ↑): 아무 일 없음
 *
 * 시스템 분할 중 (다른 앱과 나란히): 시계 창이 놓인 자리를 [split] 으로 받아 자체 분할과 같은 규칙
 *  (시계 쪽 = 앱 종료, 상대 앱 쪽 = 분할 해제 → 시계만 전체 화면). 자리를 모르면 "앱 종료" 방향만 동작.
 */
private fun swipeAction(dir: SwipeDir, split: SplitSide?, systemSplit: Boolean, landscape: Boolean): SwipeAction {
    if (split != null) {
        val (towardClock, towardOther) = when (split) {
            SplitSide.Left -> SwipeDir.Left to SwipeDir.Right
            SplitSide.Right -> SwipeDir.Right to SwipeDir.Left
            SplitSide.Top -> SwipeDir.Up to SwipeDir.Down
            SplitSide.Bottom -> SwipeDir.Down to SwipeDir.Up
        }
        return when (dir) {
            towardClock -> SwipeAction.Exit
            towardOther -> SwipeAction.Unsplit
            else -> SwipeAction.None
        }
    }
    val splitTo: SplitSide? = when {
        landscape && dir == SwipeDir.Left -> SplitSide.Left
        landscape && dir == SwipeDir.Right -> SplitSide.Right
        !landscape && dir == SwipeDir.Up -> SplitSide.Top
        !landscape && dir == SwipeDir.Down -> SplitSide.Bottom
        else -> null
    }
    return when {
        splitTo == null -> SwipeAction.Exit
        systemSplit -> SwipeAction.None
        else -> SwipeAction.Split(splitTo)
    }
}

/**
 * [모드 ▾] → [화면 ›] 하위 목록 (맨 위 [← 화면] = [모드 ▾] 목록으로):
 *  축소 (다른 앱 위에 작은 창, 화면 속 화면 PIP)
 *  분할 안 됨: 세로 화면 上 분할 / 下 분할, 가로 화면 左 분할 / 右 분할
 *  이미 분할됨 (자체 분할 또는 시스템 분할): 분할 해제 만
 *  ── 수면등 / 손전등
 * [ScreenArgs.onEnterPip] / [ScreenArgs.onSplitChange] 가 null 이면 그 항목은 없음. 둘 다 없으면 [화면 ›] 도 없음.
 */
class ScreenArgs(
    val onEnterPip: (() -> Unit)?,
    val current: SplitSide?,
    val systemSplit: Boolean,
    val onSplitChange: ((SplitSide?) -> Unit)?,
)

@Composable
private fun BoxScope.ScreenPopup(open: MutableState<Boolean>, back: MenuBack, args: ScreenArgs) {
    val onEnterPip = args.onEnterPip
    val current = args.current
    val systemSplit = args.systemSplit
    val onSplitChange = args.onSplitChange
    val context = LocalContext.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val splitIcon = if (landscape) Icons.Filled.VerticalSplit else Icons.Filled.HorizontalSplit

    FlatMenuPopup(open, back) { close ->
        // false = 처음 목록, true = [상하 분할 ›] (가로: [좌우 분할 ›]) 의 세부 목록. 목록을 닫으면 처음으로
        var picking by remember { mutableStateOf(false) }
        if (picking && onSplitChange != null) {
            val axisLabel = if (landscape) R.string.split_axis_lr else R.string.split_axis_tb
            // 맨 위: [← 상하 분할] → 처음 목록으로
            DropdownMenuItem(
                text = { Text(stringResource(axisLabel), style = MaterialTheme.typography.titleSmall) },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = { picking = false },
            )
            HorizontalDivider(Modifier.padding(bottom = 4.dp))
            // 계산기·메모장·녹음기·갤러리: 폰이 새로 연 앱을 늘 아래(가로: 오른쪽)에 놓으므로 시계 자리는 고를 수 없음
            // → 시계를 위(왼쪽)로 자체 분할한 뒤 그 앱을 시스템 화면 분할로 시계 옆에 엶 (앱 목록에서 앱을 고를 때와 같음)
            val clockFirst = SplitSide.sides(landscape).first()
            SplitApp.entries.forEach { app ->
                MenuItem(app.label) {
                    close()
                    onSplitChange(clockFirst)
                    launchSplitApp(context, app, clockFirst)
                }
            }
            // 앱 목록: 우리 앱이 직접 나누므로 시계 자리를 고를 수 있음 (위/아래, 가로: 왼쪽/오른쪽)
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            SplitSide.sides(landscape).forEach { side ->
                MenuItem(side.appListLabel) {
                    close()
                    onSplitChange(side)
                }
            }
            return@FlatMenuPopup
        }
        if (onEnterPip != null) {
            MenuItem(R.string.pip, Icons.Filled.PictureInPictureAlt) {
                close()
                onEnterPip()
            }
        }
        if (onSplitChange != null) {
            if (current != null || systemSplit) {
                // 이미 분할됨 → [분할 해제] 만
                MenuItem(R.string.split_exit, splitIcon) {
                    close()
                    // 자체 분할·시스템 분할 모두: 분할을 풀고 시계만 전체 화면으로 (시스템 분할은 MainActivity 가 처리)
                    onSplitChange(null)
                }
            } else {
                // [상하 분할 ›] (가로: [좌우 분할 ›]) → 세부 목록: 계산기 · 메모장 · 녹음기 · 갤러리 · 앱 목록 (시계 위/아래)
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(if (landscape) R.string.split_axis_lr else R.string.split_axis_tb),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    leadingIcon = { Icon(splitIcon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = { picking = true },
                )
            }
        }
        // ── 수면등 / 손전등 ──
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        MenuItem(R.string.night_light, Icons.Filled.Nightlight) {
            close()
            NightLight.on = true
        }
        MenuItem(
            if (Flashlight.on) R.string.flashlight_off else R.string.flashlight_on,
            if (Flashlight.on) Icons.Filled.FlashlightOff else Icons.Filled.FlashlightOn,
            checked = Flashlight.on,
        ) {
            Flashlight.toggle(context)
        }
    }
}

/**
 * 버튼 묶음 배치. 시계 화면이 세로로 길면 (세로 화면) 버튼을 위에서 아래로 한 줄씩 쌓고,
 * 가로로 길면 (가로 화면) 옆으로 나란히 (좁으면 다음 줄로).
 * 폰의 방향이 아니라 시계 화면의 실제 크기로 판단 (화면 분할로 시계가 반쪽일 때도 맞게).
 * [alignEnd] = 오른쪽 끝에 맞춤 (우하단 묶음), false = 왼쪽에 맞춤 (좌상단 묶음).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ControlsGroup(alignEnd: Boolean, content: @Composable () -> Unit) {
    BoxWithConstraints {
        val vertical = constraints.hasBoundedHeight && constraints.maxHeight > constraints.maxWidth
        if (vertical) {
            Column(horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) { content() }
        } else {
            FlowRow(horizontalArrangement = if (alignEnd) Arrangement.End else Arrangement.Start) { content() }
        }
    }
}

/**
 * 한 단계짜리 메뉴 버튼: 누르면 항목 목록이 바로 나옴 ([모드], [초침], [화면]).
 * [button]: 버튼 안 내용 (끝에 ▾ 는 자동). [items]: 목록 항목 ([close] 를 부르면 닫힘).
 */
@Composable
private fun FlatMenuButton(
    button: @Composable RowScope.() -> Unit,
    items: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    val open = remember { mutableStateOf(false) }
    Box {
        MenuTextButton(onClick = { open.value = true }, content = button)
        FlatMenuPopup(open, items = items)
    }
}

/** 메뉴 버튼 모양 (끝에 ▾). */
@Composable
private fun MenuTextButton(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
    ) {
        content()
        Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
    }
}

/**
 * 한 단계짜리 목록 팝업 (버튼 없이 [open] 으로 엶). 같은 Box 의 버튼 자리에 펼쳐짐.
 * [back] 이 있으면 맨 위에 [← 이름] 줄: 누르면 이 팝업을 닫고 윗 메뉴로 돌아감 ([아나로그 시계 ▾] → [초침 ›] 등).
 */
@Composable
private fun BoxScope.FlatMenuPopup(
    open: MutableState<Boolean>,
    back: MenuBack? = null,
    items: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    // [뒤로]: 윗 메뉴가 있으면 윗 메뉴로, 없으면 닫기
    InlineDropdown(
        expanded = open.value,
        onDismissRequest = { open.value = false },
        onBack = back?.let { b -> { open.value = false; b.onBack() } },
    ) {
        if (back != null) {
            MenuBackHeader(back.title) {
                open.value = false
                back.onBack()
            }
        }
        items {
            open.value = false
            MenuReturn.mark { open.value = true } // 이 항목이 창을 열었으면, 창을 닫을 때 이 목록으로
        }
    }
}

/** 하위 팝업의 맨 위 [← 이름] 줄: [title] 이름, [onBack] 윗 메뉴 다시 열기. */
class MenuBack(@StringRes val title: Int, val onBack: () -> Unit)

/** 하위 목록 맨 위 [← 이름] 줄 (누르면 윗 목록으로) + 구분선. */
@Composable
internal fun MenuBackHeader(@StringRes title: Int, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(title), style = MaterialTheme.typography.titleSmall) },
        leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp)) },
        onClick = onClick,
    )
    HorizontalDivider(Modifier.padding(bottom = 4.dp))
}

/** 한 단계 아래 메뉴로 가는 항목: 아이콘 + 이름 + (오른쪽) 지금 값 ›. */
@Composable
private fun SubMenuEntry(
    @StringRes label: Int,
    icon: ImageVector?,
    value: String?,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        // 이름이 먼저, 값은 남은 폭에서 … ([MenuLabelValue])
        text = { MenuLabelValue(stringResource(label), value) },
        leadingIcon = icon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp)) } },
        trailingIcon = {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(18.dp))
        },
        onClick = onClick,
    )
}

/**
 * 메뉴 항목 오른쪽의 지금 값 (작은 파란 글자). 한 줄, 너무 길면 … 로 줄임
 * (메뉴 한 줄 폭은 최대 280dp 라, 값이 길면 왼쪽 이름이 눌려 접힘).
 */
@Composable
internal fun MenuValueText(value: String, color: Color = MaterialTheme.colorScheme.primary, bold: Boolean = false) {
    Text(
        value,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        fontWeight = if (bold) FontWeight.Bold else null,
        maxLines = 1,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        modifier = Modifier.widthIn(max = 130.dp),
    )
}

/**
 * 메뉴 한 줄의 이름 + (오른쪽) 지금 값. **이름이 먼저** 자리를 차지하고 (길면 두 줄까지), 값은 남은 폭에서
 * 오른쪽 맞춤 · 한 줄 · 넘치면 … (메뉴 폭은 최대 280dp 라, 값이 길 때 이름이 잘리던 것을 막음).
 */
@Composable
internal fun MenuLabelValue(
    label: String,
    value: String?,
    color: Color = MaterialTheme.colorScheme.primary,
    bold: Boolean = false,
    labelWeight: FontWeight? = null,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = labelWeight, maxLines = 2)
        if (value != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                value,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = if (bold) FontWeight.Bold else null,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** on/off 항목: 이름 + (오른쪽) 스위치. 누를 때마다 켜기·끄기, 목록은 열린 채로. */
@Composable
private fun SwitchMenuItem(@StringRes label: Int, on: Boolean, onToggle: (Boolean) -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(label), style = MaterialTheme.typography.bodyMedium) },
        trailingIcon = {
            androidx.compose.material3.Switch(
                checked = on,
                onCheckedChange = null,
                modifier = Modifier.scale(0.75f),
            )
        },
        onClick = { onToggle(!on) },
    )
}

/** 메뉴 항목 하나: 아이콘 + 이름 (+ 고른 것이면 오른쪽 ✓). */
@Composable
private fun MenuItem(
    @StringRes label: Int,
    icon: ImageVector? = null,
    checked: Boolean = false,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(label), style = MaterialTheme.typography.bodyMedium) },
        leadingIcon = icon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp)) } },
        trailingIcon = if (checked) {
            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
        } else null,
        onClick = onClick,
    )
}

/** 배경화면 전송: [kind] 의 파일 목록 (지금 슬라이드쇼 사진 · 동영상 · 음악). 전용 메뉴의 [보내기] 와 [커플룩 보내기] 공용. */
private fun bgShareJob(kind: BgShare.Kind, settings: ClockSettings, music: MusicViewModel?): BgShare.Job {
    val videoUris = settings.videoUris
    val tracks = music?.tracks.orEmpty()
    return BgShare.Job(kind) { ctx ->
        when (kind) {
            BgShare.Kind.Images -> {
                val files = BackgroundStore.files(ctx)
                val names = BackgroundStore.names(ctx)
                files.mapIndexed { i, f ->
                    BgShare.Item(android.net.Uri.fromFile(f), BgShare.nameFor(ctx, android.net.Uri.fromFile(f), names.getOrNull(i)?.ifBlank { null } ?: f.nameWithoutExtension, "jpg"))
                }
            }
            BgShare.Kind.Video -> videoUris.map { u ->
                val uri = android.net.Uri.parse(u)
                BgShare.Item(uri, BgShare.nameFor(ctx, uri, queryDisplayName(ctx, uri), "mp4"))
            }
            BgShare.Kind.Music -> tracks.map { t -> BgShare.Item(t.uri, BgShare.nameFor(ctx, t.uri, t.name, "mp3")) }
            BgShare.Kind.Look -> listOf(ClockLook.item(ctx))
        }
    }
}

/** 보낼 것 글자: "사진 12장 (슬라이드쇼)" / "동영상 2개" / "음악 3곡". */
private fun bgShareWhat(context: Context, kind: BgShare.Kind, settings: ClockSettings, music: MusicViewModel?): String = when (kind) {
    BgShare.Kind.Images -> SlideshowUi.count.let { if (it > 1) "사진 ${it}장 (슬라이드쇼)" else "사진 1장" }
    BgShare.Kind.Video -> "동영상 ${settings.videoUris.size}개"
    BgShare.Kind.Music -> "음악 ${music?.tracks.orEmpty().size}곡"
    BgShare.Kind.Look -> "시계 화면 설정"
}

/**
 * [커플룩 보내기] 로 보낼 것: 지금 배경 (동영상 또는 사진·슬라이드쇼, 화면에 보이는 쪽 하나) + 고른 음악.
 * 카메라 · 인터넷 배경은 파일이 아니라 보낼 수 없음 (음악만 보냄).
 */
private fun coupleLookKinds(context: Context, settings: ClockSettings, music: MusicViewModel?): List<BgShare.Kind> = buildList {
    when {
        settings.cameraBg != CameraBg.Off || normalizeWebUrl(settings.webUrl) != null -> Unit
        settings.videoUris.isNotEmpty() -> add(BgShare.Kind.Video)
        settings.backgroundVersion != 0L -> add(BgShare.Kind.Images)
    }
    if (music?.tracks.orEmpty().isNotEmpty()) add(BgShare.Kind.Music)
}

/**
 * [🚗 차량 ▾] 버튼: 내 차 (이름, 누르면 설정 창) / 주차 위치 보기 (마지막 주차 시각, 위치가 있을 때).
 * 내 차를 등록하지 않았으면 버튼 이름 옆에 아무것도 없고, 등록하면 차 이름.
 */
@Composable
private fun CarMenu() {
    val context = LocalContext.current
    val car = remember(com.jwsft.couplelook.auto.CarStore.version) { com.jwsft.couplelook.auto.CarStore.load(context) }
    val parking = remember(com.jwsft.couplelook.auto.CarStore.version) { com.jwsft.couplelook.auto.CarStore.parking(context) }
    // 속도 표시를 켤 때 위치 권한 (허용하면 속도 표시가 다시 그려지며 GPS 시작)
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        com.jwsft.couplelook.auto.CarStore.save(context, com.jwsft.couplelook.auto.CarStore.load(context))
    }
    FlatMenuButton(
        button = {
            Icon(Icons.Filled.DirectionsCar, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.car_menu), style = MaterialTheme.typography.labelMedium)
        },
    ) { close ->
        DropdownMenuItem(
            text = {
                Text(
                    if (car.registered) stringResource(R.string.car_menu_settings_named, car.btName)
                    else stringResource(R.string.car_menu_register),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            leadingIcon = { Icon(Icons.Filled.Bluetooth, contentDescription = null, modifier = Modifier.size(18.dp)) },
            onClick = {
                close()
                com.jwsft.couplelook.auto.CarUi.open = true
            },
        )
        DropdownMenuItem(
            text = {
                Text(
                    if (parking == null) stringResource(R.string.car_parking_none)
                    else stringResource(R.string.car_menu_parking, com.jwsft.couplelook.auto.CarLink.recordText(parking)),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            leadingIcon = { Icon(Icons.Filled.LocalParking, contentDescription = null, modifier = Modifier.size(18.dp)) },
            enabled = parking?.hasLocation == true,
            onClick = {
                close()
                parking?.let { com.jwsft.couplelook.auto.CarLink.mapIntent(it) }?.let { i ->
                    runCatching { context.startActivity(i) }
                        .onFailure { Toast.makeText(context, R.string.app_open_failed, Toast.LENGTH_SHORT).show() }
                }
            },
        )
        // 주차 위치 공유: 주소·GPS 좌표를 보여 주고 [텍스트 공유] (위치가 있을 때만)
        DropdownMenuItem(
            text = { Text(stringResource(R.string.car_share_menu), style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp)) },
            enabled = parking?.hasLocation == true,
            onClick = {
                close()
                com.jwsft.couplelook.auto.CarUi.share = true
            },
        )
        HorizontalDivider()
        fun askLocationIfNeeded() {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                locationPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }
        // ☑ 속도 표시 (수동): 지금 보이는지에 ✓. 누르면 끄기 / 켜기 (차 연결로 켜진 것을 끄면 이번 운행 동안만 꺼짐)
        val speedOn = remember(com.jwsft.couplelook.auto.CarStore.version) { com.jwsft.couplelook.auto.CarStore.speedVisible(context, car) }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.speed_menu), style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = { Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(18.dp)) },
            trailingIcon = { if (speedOn) Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) },
            onClick = {
                close()
                if (com.jwsft.couplelook.auto.CarStore.toggleSpeed(context)) askLocationIfNeeded()
            },
        )
        // ☑ 차에 연결되면 자동 표시 (기본 켜짐): 연결되면 켜지고 끊기면 꺼짐
        DropdownMenuItem(
            text = { Text(stringResource(R.string.speed_menu_auto), style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = { Icon(Icons.Filled.DirectionsCar, contentDescription = null, modifier = Modifier.size(18.dp)) },
            trailingIcon = { if (car.speedInCar) Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) },
            onClick = {
                close()
                val on = !car.speedInCar
                com.jwsft.couplelook.auto.CarStore.save(context, car.copy(speedInCar = on))
                if (on) askLocationIfNeeded()
            },
        )
    }
}

/** [📹 CCTV ▾] → 설정 / 침입탐지 개시 / 침입탐지 종료 ([com.jwsft.couplelook.auto.Cctv]). */
@Composable
private fun CctvMenu() {
    val context = LocalContext.current
    val phase = com.jwsft.couplelook.auto.CctvUi.phase
    // [침입탐지 개시]: 카메라 권한이 없으면 먼저 묻고, 허용하면 바로 개시
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) com.jwsft.couplelook.auto.Cctv.start(context)
        else Toast.makeText(context, R.string.cctv_no_camera, Toast.LENGTH_LONG).show()
    }
    FlatMenuButton(
        button = {
            Icon(Icons.Filled.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.cctv_menu), style = MaterialTheme.typography.labelMedium)
        },
    ) { close ->
        val s = remember { com.jwsft.couplelook.auto.Cctv.load(context) }
        ValueMenuItem(R.string.cctv_settings, Icons.Filled.Tune, stringResource(R.string.cctv_settings_value, s.startDelay, s.alertDelay)) {
            close()
            // 감시 중에는 설정(종료 암호 포함)을 열 수 없음
            if (phase != com.jwsft.couplelook.auto.CctvPhase.Idle) {
                Toast.makeText(context, R.string.cctv_settings_locked, Toast.LENGTH_LONG).show()
            } else {
                com.jwsft.couplelook.auto.CctvUi.settingsOpen = true
            }
        }
        ValueMenuItem(
            R.string.cctv_start,
            Icons.Filled.Videocam,
            stringResource(
                when (phase) {
                    com.jwsft.couplelook.auto.CctvPhase.Idle -> R.string.cctv_state_idle
                    com.jwsft.couplelook.auto.CctvPhase.Arming -> R.string.cctv_state_arming
                    com.jwsft.couplelook.auto.CctvPhase.Detected -> R.string.cctv_state_detected
                    else -> R.string.cctv_state_watching
                },
            ),
        ) {
            close()
            when {
                phase != com.jwsft.couplelook.auto.CctvPhase.Idle ->
                    Toast.makeText(context, R.string.cctv_already, Toast.LENGTH_SHORT).show()
                // 종료 암호가 없으면 개시할 수 없음 → 설정 창으로
                !com.jwsft.couplelook.auto.Cctv.hasPassword(context) -> {
                    Toast.makeText(context, R.string.cctv_need_password, Toast.LENGTH_LONG).show()
                    com.jwsft.couplelook.auto.CctvUi.settingsOpen = true
                }
                hasCameraPermission(context) -> com.jwsft.couplelook.auto.Cctv.start(context)
                else -> cameraPermission.launch(android.Manifest.permission.CAMERA)
            }
        }
        ValueMenuItem(R.string.cctv_stop, Icons.Filled.VideocamOff, "") {
            close()
            if (phase == com.jwsft.couplelook.auto.CctvPhase.Idle) {
                Toast.makeText(context, R.string.cctv_not_running, Toast.LENGTH_SHORT).show()
            } else {
                com.jwsft.couplelook.auto.CctvUi.askStop = true // 종료 암호를 물음
            }
        }
    }
}
/** 시계Hide · 스케쥴Hide 아래의 투명도 슬라이더 0 ~ 100% (끄는 동안 바로 반영, 목록은 열린 채로). */
@Composable
private fun HideSlider(value: Float, onChange: (Float) -> Unit) {
    Row(
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        androidx.compose.material3.Slider(
            value = value,
            onValueChange = { onChange(it.coerceIn(0f, HIDE_MAX_TRANSPARENCY)) },
            valueRange = 0f..HIDE_MAX_TRANSPARENCY,
            // 1% 단위로 딱 맞춤 (끝까지 끌면 정확히 100% = 완전히 안 보임)
            steps = (HIDE_MAX_TRANSPARENCY * 100).roundToInt() - 1,
            modifier = Modifier.width(160.dp),
        )
        Text(
            "${(value * 100).roundToInt()}%",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * [🔔 스케쥴 ▾] 의 맨 끝 영역 [스케쥴Hide] (구분선 아래). 영역 목록 오른쪽 값 = "꺼짐" / 투명도 "50%".
 * 누르면 하위 목록: [스케쥴Hide] 켜기·끄기 (켜면 ✓) + 켜져 있으면 바로 아래 투명도 슬라이더 ([모드] → 시계Hide 와 같은 방식).
 * 눌러도 목록은 열린 채로 (슬라이더를 끌며 메인 화면의 스케쥴 글자가 바뀌는 것을 봄).
 */
private fun scheduleHideSection(settings: ClockSettings, onSettingsChange: (ClockSettings) -> Unit) = MenuSection(
    title = R.string.hide_schedule,
    icon = Icons.Filled.VisibilityOff,
    value = {
        if (settings.hideSchedule) "${(settings.scheduleHideTransparency * 100).roundToInt()}%"
        else stringResource(R.string.chime_state_off)
    },
    active = { settings.hideSchedule },
    dividerBefore = true,
) { _ ->
    MenuItem(R.string.hide_schedule, Icons.Filled.VisibilityOff, checked = settings.hideSchedule) {
        onSettingsChange(settings.copy(hideSchedule = !settings.hideSchedule))
    }
    if (settings.hideSchedule) {
        HideSlider(settings.scheduleHideTransparency) { onSettingsChange(settings.copy(scheduleHideTransparency = it)) }
    }
}

/**
 * [💑 커플 ▾] 버튼 (왼쪽 위 묶음 2번째, [모드] 다음). 예전 오른쪽 아래 [💑 커플룩 ▾] 를 합침:
 *  커플 등록 → 사용자 (성명 · 전화번호 · 이메일 · 앱 비밀번호 · Tailscale) + 커플 (커플 연락처 · 이메일 · Tailscale) 창
 *  커플룩 자동 받기 (켜짐/꺼짐) → 상대가 보낸 슬라이드쇼 · 동영상 · 음악을 받아 바로 트는 설정 창 (BgShare.kt),
 *    창 맨 끝에 [갤러리 저장] On/Off (받을 때마다 사진 · 동영상을 갤러리에. 예전 [커플] → [갤러리 저장] 메뉴 대신)
 *  이메일 확인 → 지금 바로 메일함에서 커플이 [커플룩 보내기(이메일)] 로 보낸 메일을 찾아, 있으면 받아서 바로 배경으로 (CoupleMailReceive)
 *  커플룩 보내기(ip주소) → 지금 배경 설정 (사진·슬라이드쇼 또는 동영상 + 음악) 을 그대로 상대 폰으로 (전용 메뉴의 [보내기] 와 같은 전송)
 *  커플룩 보내기(이메일) → 같은 파일들을 사용자 이메일에서 커플 이메일로 첨부해 보냄 → 잘 보내지면 문자 앱 (CoupleMail.kt)
 *  ── 구분선 ──
 *  TailScale 설치 → 안내 창 → [설치] 면 구글 플레이 스토어
 */
@Composable
private fun CoupleMenu(settings: ClockSettings, music: MusicViewModel?, onCoupleRegister: () -> Unit) {
    val context = LocalContext.current
    val list = remember { mutableStateOf(false) }
    var receiveOpen by remember { mutableStateOf(false) }
    var sendJobs by remember { mutableStateOf<List<BgShare.Kind>?>(null) }
    var mailJobs by remember { mutableStateOf<List<BgShare.Kind>?>(null) }
    var tailscaleOpen by remember { mutableStateOf(false) }
    Box {
        MenuTextButton(onClick = { list.value = true }) {
            Icon(Icons.Filled.Favorite, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.couple_group_menu), style = MaterialTheme.typography.labelMedium)
        }
        FlatMenuPopup(list) { close ->
            MenuItem(R.string.user_register, Icons.Filled.Person) {
                close()
                onCoupleRegister()
            }
            ValueMenuItem(
                R.string.couple_receive,
                Icons.Filled.Download,
                stringResource(if (BgShare.isEnabled(context)) R.string.chime_state_on else R.string.chime_state_off),
            ) {
                close()
                receiveOpen = true
            }
            // 이메일 확인: 바로 메일함을 보고, 커플룩 메일이 와 있으면 받아서 바로 배경으로 (결과는 토스트)
            ValueMenuItem(
                R.string.couple_mail_check,
                Icons.Filled.MarkEmailUnread,
                if (CoupleMailReceive.checking) stringResource(R.string.couple_mail_checking) else "",
                oneLine = true, // 메뉴가 이 이름 길이만큼 넓어지게 (예전엔 "커플룩 이메일 즉시 / 받기" 2줄)
            ) {
                close()
                CoupleMailReceive.checkNow(context)
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.couple_send), style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp)) },
                enabled = !BgShare.sending,
                onClick = {
                    close()
                    val kinds = coupleLookKinds(context, settings, music)
                    if (kinds.isEmpty()) {
                        CoupleNotice.show(context, R.string.couple_send_nothing)
                    } else {
                        sendJobs = kinds
                    }
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.couple_send_mail), style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null, modifier = Modifier.size(18.dp)) },
                enabled = !CoupleMail.sending,
                onClick = {
                    close()
                    val kinds = coupleLookKinds(context, settings, music)
                    if (kinds.isEmpty()) {
                        CoupleNotice.show(context, R.string.couple_send_nothing)
                    } else {
                        mailJobs = kinds
                    }
                },
            )
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            DropdownMenuItem(
                text = { Text(stringResource(R.string.couple_tailscale), style = MaterialTheme.typography.bodyMedium) },
                leadingIcon = { Icon(Icons.Filled.VpnLock, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = {
                    close()
                    tailscaleOpen = true
                },
            )
        }
    }
    if (receiveOpen) BgShareReceiveDialog(onDismiss = { receiveOpen = false })
    sendJobs?.let { kinds ->
        BgShareSendDialog(
            what = (kinds + BgShare.Kind.Look).joinToString(" + ") { bgShareWhat(context, it, settings, music) },
            jobs = (kinds + BgShare.Kind.Look).map { bgShareJob(it, settings, music) }, // + 시계 화면 설정 (맨 나중)
            onDismiss = { sendJobs = null },
        )
    }
    mailJobs?.let { kinds ->
        CoupleMailSendDialog(
            what = (kinds + BgShare.Kind.Look).joinToString(" + ") { bgShareWhat(context, it, settings, music) },
            jobs = (kinds + BgShare.Kind.Look).map { bgShareJob(it, settings, music) }, // + 시계 화면 설정 (첨부 하나)
            onDismiss = { mailJobs = null },
            onRegister = onCoupleRegister,
        )
    }
    if (tailscaleOpen) TailscaleInstallDialog(onDismiss = { tailscaleOpen = false })
}
/**
 * [🕐 모드 ▾] 버튼 (한 단계 목록):
 *  화면 › (축소·분할·수면등·손전등, [ScreenPopup])   (예전 [⧉ 화면 ▾] 버튼에서 옮겨 옴)
 *  ── 구분선 ──
 *  시계Hide (2번째)
 *  ── 구분선 ──
 *  자동 기능 (지금 켜진 개수) → 자동 기능 창,  닫힘 (무한/30분 …) → 닫힘 설정 창   ([스케쥴 ▾] 에서 옮겨 옴)
 *  (커플룩 자동 받기 · 사용자 등록 은 [💑 커플 ▾] 의 커플룩 자동 받기 · 커플 등록 으로 옮김)
 *  ── 구분선 ──
 *  시계Hide (켜면 ✓): 디지털 = 날짜·시분초, 아날로그·하이브리드 = 시계 본체를 반투명으로 (아래 투명도 슬라이더 0~100%).
 *    이것만 눌러도 목록이 닫히지 않음
 *  ── 구분선 ──
 *  초기화 → 확인 창 → [초기화] 를 누르면 모든 설정(표시 방식, 테마, 애니메이션, 초침, 글자색,
 *    굵게, 네온사인, 스크롤, 배경 사진 …)을 처음 상태로. 배경 사진 파일도 지운다.
 *  설정 백업 · 복원 → 모든 설정을 텍스트 파일로 저장 / 그 파일로 되돌림 ([BackupDialog])
 *  ── 구분선 ──
 *  도움말 → README 의 사용자용 부분 ([HelpDialog]),  정보 → 버전·빌드·기기 ([AboutDialog])
 *  ── 구분선 ──
 *  배터리 (지금 %) → 배터리 창 (화면 표시·충전 완료·충전기 빠짐·배터리 부족 알림)   ([초침 ▾] 에서 옮겨 옴)
 * 아날로그 / 하이브리드 / 디지털 전환은 [아나로그 시계 ▾] · [디지탈 시계 ▾] 의 on/off 로 옮김.
 */
@Composable
private fun ModeMenu(
    settings: ClockSettings,
    onSettingsChange: (ClockSettings) -> Unit,
    battery: BatteryState?,
    onReset: () -> Unit,
    onBackup: () -> Unit,
    onHelp: () -> Unit,
    onAbout: () -> Unit,
    screen: ScreenArgs,
) {
    val context = LocalContext.current
    val list = remember { mutableStateOf(false) }
    val screenOpen = remember { mutableStateOf(false) }
    // [화면 ›] 은 축소도 분할도 못 할 때(둘 다 null)는 없음 (예전 [화면 ▾] 버튼과 같음)
    val hasScreen = screen.onEnterPip != null || screen.onSplitChange != null
    var confirming by remember { mutableStateOf(false) }
    var autoCloseOpen by remember { mutableStateOf(false) }
    var batteryOpen by remember { mutableStateOf(false) }
    val hide = settings.hideClock
    val hideTransparency = settings.hideTransparency

    Box {
    MenuTextButton(onClick = { list.value = true }) {
        Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(stringResource(R.string.mode_menu), style = MaterialTheme.typography.labelMedium)
    }
    FlatMenuPopup(list) { close ->
        // 1번째: 화면 › (축소·분할·수면등·손전등, [← 화면] 으로 이 목록에 돌아옴)
        if (hasScreen) {
            val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
            SubMenuEntry(
                R.string.screen_menu,
                if (landscape) Icons.Filled.VerticalSplit else Icons.Filled.HorizontalSplit,
                null,
            ) {
                close(); screenOpen.value = true
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
        }
        // 2번째: 시계Hide (+ 투명도 슬라이더)
        // 시계Hide 켜기·끄기 (시계를 반투명으로). 켜면 ✓, 누른 뒤에도 목록은 열린 채로
        MenuItem(R.string.hide_clock, Icons.Filled.VisibilityOff, checked = hide) {
            onSettingsChange(settings.copy(hideClock = !hide))
        }
        // Hide 켜져 있으면 바로 아래에 투명도 슬라이더 0 ~ 100% (0 = 그대로, 100 = 시계가 안 보임. 끄는 동안 시계에 바로 반영, 목록은 열린 채로)
        if (hide) {
            HideSlider(hideTransparency) { onSettingsChange(settings.copy(hideTransparency = it)) }
        }
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        // 3번째: 자동 기능 (창은 시계 화면이 띄움),  4번째: 닫힘
        ValueMenuItem(R.string.auto_title, Icons.Filled.AutoMode, autoValue()) {
            close()
            AutoDialogUi.open = true
        }
        ValueMenuItem(R.string.auto_close_section, Icons.Filled.Timer, autoCloseValue(settings.autoClose)) {
            close()
            autoCloseOpen = true
        }
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        MenuItem(R.string.reset, Icons.Filled.RestartAlt) {
            close()
            confirming = true
        }
        MenuItem(R.string.backup_restore, Icons.Filled.SettingsBackupRestore) {
            close()
            onBackup()
        }
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        MenuItem(R.string.help_title, Icons.AutoMirrored.Filled.HelpOutline) {
            close()
            onHelp()
        }
        MenuItem(R.string.about_title, Icons.Filled.Info) {
            close()
            onAbout()
        }
        // 맨 마지막: 배터리 (화면 표시, 충전 완료·충전기 빠짐·배터리 부족 알림)
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        ValueMenuItem(
            R.string.battery_section,
            if (battery?.plugged == true) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd,
            batteryValueText(battery),
        ) {
            close()
            batteryOpen = true
        }
    }
    if (hasScreen) ScreenPopup(screenOpen, MenuBack(R.string.screen_menu) { list.value = true }, screen)
    }

    if (autoCloseOpen) {
        AutoCloseDialog(
            current = settings.autoClose,
            onChange = { onSettingsChange(settings.copy(autoClose = it)) },
            onDismiss = { autoCloseOpen = false },
        )
    }
    if (batteryOpen) {
        BatteryDialog(
            state = battery,
            display = settings.batteryDisplay,
            full = settings.batteryFullAlert,
            unplug = settings.batteryUnplugAlert,
            low = settings.batteryLowAlert,
            onChange = { d, f, u, l ->
                onSettingsChange(settings.copy(batteryDisplay = d, batteryFullAlert = f, batteryUnplugAlert = u, batteryLowAlert = l))
            },
            onDismiss = { batteryOpen = false },
        )
    }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.reset_title)) },
            text = { Text(stringResource(R.string.reset_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = false
                    BackgroundStore.clear(context)
                    onReset()
                }) { Text(stringResource(R.string.reset)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}


/** 창을 여는 항목: 아이콘 + 이름 + (오른쪽) 지금 값. */
@Composable
private fun ValueMenuItem(@StringRes label: Int, icon: ImageVector, value: String, oneLine: Boolean = false, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            if (oneLine && value.isBlank()) {
                // 줄바꿈 없이 한 줄: 메뉴 너비 (가장 넓은 항목에 맞춤) 가 이 이름 전체 길이로 정해짐
                // (메뉴 최대 너비 280dp 에 꼭 맞게 글자를 조금 작게: 14 → 13sp)
                Text(stringResource(label), style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp), maxLines = 1, softWrap = false)
            } else {
                MenuLabelValue(stringResource(label), value.ifBlank { null })
            }
        },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
        onClick = onClick,
    )
}

/**
 * [🕐 아나로그 시계 ▾] 버튼:
 *  아나로그 on/off  (on = 아날로그로 전환, off = 디지털로)
 *  하이브리드 on/off (on = 하이브리드로 전환, off = 아날로그로)
 *  ── 구분선 ──
 *  초침 ›  (off / 1초 간격 / 부드럽게)
 *  디자인 › (테마·숫자·테두리·눈금, 2단계)
 *  애니메이션 › (끄기 · 별빛 반짝임 · 초 단위 펄스 …, 골라도 목록이 열린 채로)
 *  스크롤 › (방향·흔들기·3차원 높이)
 * 하위 팝업 맨 위 [← 이름] = 이 목록으로 돌아옴. on/off 는 눌러도 목록이 열린 채로.
 */
@Composable
private fun AnalogClockMenu(
    settings: ClockSettings,
    onSettingsChange: (ClockSettings) -> Unit,
    requestScroll: (DigitalScroll) -> Unit,
) {
    val list = remember { mutableStateOf(false) }
    val seconds = remember { mutableStateOf(false) }
    val design = remember { mutableStateOf(false) }
    val anim = remember { mutableStateOf(false) }
    val scroll = remember { mutableStateOf(false) }
    val backToList = { list.value = true }
    Box {
        MenuTextButton(onClick = { list.value = true }) {
            Icon(Icons.Filled.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.analog_clock_menu), style = MaterialTheme.typography.labelMedium)
        }
        FlatMenuPopup(list) { close ->
            SwitchMenuItem(R.string.analog_switch, settings.mode != DisplayMode.Digital) { on ->
                onSettingsChange(settings.copy(mode = if (on) DisplayMode.Analog else DisplayMode.Digital))
            }
            SwitchMenuItem(R.string.hybrid_switch, settings.mode == DisplayMode.Hybrid) { on ->
                onSettingsChange(settings.copy(mode = if (on) DisplayMode.Hybrid else DisplayMode.Analog))
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            SubMenuEntry(R.string.second_hand_title, Icons.Filled.Timer, stringResource(currentSecondHand(settings, true).label)) {
                close(); seconds.value = true
            }
            SubMenuEntry(R.string.design_menu, Icons.Filled.Palette, stringResource(settings.theme.label)) {
                close(); design.value = true
            }
            SubMenuEntry(R.string.design_section_animation, Icons.Filled.AutoAwesome, stringResource(settings.animation.label)) {
                close(); anim.value = true
            }
            SubMenuEntry(R.string.scroll_title, Icons.Filled.SwapVert, scrollValueText(settings)) {
                close(); scroll.value = true
            }
        }
        SecondHandPopup(seconds, MenuBack(R.string.second_hand_title, backToList), settings, onSettingsChange, allowOff = true)
        DesignPopup(design, MenuBack(R.string.design_menu, backToList), settings, onSettingsChange)
        FlatMenuPopup(anim, MenuBack(R.string.design_section_animation, backToList)) {
            // 골라도 목록은 열린 채로 (여러 개를 바로 바꿔 볼 수 있게)
            DialAnimation.entries.forEach { a ->
                MenuItem(a.label, checked = a == settings.animation) { onSettingsChange(settings.copy(animation = a)) }
            }
        }
        ClockScrollPopup(scroll, MenuBack(R.string.scroll_title, backToList), settings, onSettingsChange, requestScroll)
    }
}

/**
 * [🔢 디지탈 시계 ▾] 버튼:
 *  디지탈 on/off (on = 디지털로 전환, off = 아날로그로)
 *  ── 구분선 ──
 *  글자 ›  (굵게·네온사인·크기·시분초 색·날짜)
 *  초침 ›  (1초 간격 / 부드럽게, 디지털은 초가 늘 보여 off 없음)
 *  애니메이션 › (끄기 · 별빛 반짝임 · 눈 내리는 밤 · 떠오르는 방울 · 반딧불이 … 10가지, 골라도 목록이 열린 채로)
 *  스크롤 › (방향·흔들기·3차원 높이)
 */
@Composable
private fun DigitalClockMenu(
    settings: ClockSettings,
    onSettingsChange: (ClockSettings) -> Unit,
    requestScroll: (DigitalScroll) -> Unit,
) {
    val list = remember { mutableStateOf(false) }
    val text = remember { mutableStateOf(false) }
    val seconds = remember { mutableStateOf(false) }
    val anim = remember { mutableStateOf(false) }
    val scroll = remember { mutableStateOf(false) }
    val backToList = { list.value = true }
    Box {
        MenuTextButton(onClick = { list.value = true }) {
            Icon(Icons.Filled.Numbers, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.digital_clock_menu), style = MaterialTheme.typography.labelMedium)
        }
        FlatMenuPopup(list) { close ->
            SwitchMenuItem(R.string.digital_switch, settings.mode == DisplayMode.Digital) { on ->
                onSettingsChange(settings.copy(mode = if (on) DisplayMode.Digital else DisplayMode.Analog))
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            SubMenuEntry(R.string.digital_text_menu, Icons.Filled.TextFields, stringResource(settings.digitalColor.label)) {
                close(); text.value = true
            }
            SubMenuEntry(R.string.second_hand_title, Icons.Filled.Timer, stringResource(currentSecondHand(settings, false).label)) {
                close(); seconds.value = true
            }
            SubMenuEntry(R.string.design_section_animation, Icons.Filled.AutoAwesome, stringResource(settings.digitalAnimation.label)) {
                close(); anim.value = true
            }
            SubMenuEntry(R.string.scroll_title, Icons.Filled.SwapVert, scrollValueText(settings)) {
                close(); scroll.value = true
            }
        }
        DigitalTextPopup(text, MenuBack(R.string.digital_text_menu, backToList), settings, onSettingsChange)
        SecondHandPopup(seconds, MenuBack(R.string.second_hand_title, backToList), settings, onSettingsChange, allowOff = false)
        FlatMenuPopup(anim, MenuBack(R.string.design_section_animation, backToList)) {
            DigitalAnimation.entries.forEach { a ->
                MenuItem(a.label, checked = a == settings.digitalAnimation) { onSettingsChange(settings.copy(digitalAnimation = a)) }
            }
        }
        ClockScrollPopup(scroll, MenuBack(R.string.scroll_title, backToList), settings, onSettingsChange, requestScroll)
    }
}

/** [스크롤 ›] 오른쪽에 보일 지금 값 (예: "스크롤 OFF", "스크롤 ← + 흔들기"). */
@Composable
private fun scrollValueText(settings: ClockSettings): String {
    val tiltOn = settings.digitalTilt
    val tiltHOn = settings.digitalTiltH
    val swing = tiltOn || tiltHOn
    val scrollDir = settings.digitalScroll
    return when {
        swing && scrollDir != DigitalScroll.Off ->
            stringResource(R.string.scroll_with_tilt, stringResource(scrollDir.label))
        tiltOn && tiltHOn -> stringResource(R.string.scroll_tilt_both)
        tiltOn -> stringResource(R.string.scroll_tilt)
        tiltHOn -> stringResource(R.string.scroll_tilt_h)
        else -> stringResource(scrollDir.label)
    }
}

/**
 * [스크롤 ›] 팝업 (모든 모드 공통 설정): 디지털은 글자, 아날로그·하이브리드는 시계판이 움직임.
 * 흔들기(상하)·(좌우)는 방향과 따로 체크 (함께 켜면 모두 체크). 맨 아래 "3차원 높이 ›" → 높음 / 중간 / 낮음.
 */
@Composable
private fun BoxScope.ClockScrollPopup(
    open: MutableState<Boolean>,
    back: MenuBack,
    settings: ClockSettings,
    onSettingsChange: (ClockSettings) -> Unit,
    requestScroll: (DigitalScroll) -> Unit,
) {
    val tiltOn = settings.digitalTilt
    val tiltHOn = settings.digitalTiltH
    val swing = tiltOn || tiltHOn
    val scrollDir = settings.digitalScroll
    ScrollPopup(
        open = open,
        back = back,
        checked = {
            when (it) {
                DigitalScroll.Tilt -> tiltOn
                DigitalScroll.TiltH -> tiltHOn
                DigitalScroll.Off -> scrollDir == DigitalScroll.Off && !swing
                else -> it == scrollDir
            }
        },
        onScroll = requestScroll, // 꺼진 상태에서 켜면 경고 창
        depth = settings.tiltDepth,
        onDepth = { onSettingsChange(settings.copy(tiltDepth = it)) },
    )
}

/**
 * [🖼 배경 ▾] 버튼 (2단계 메뉴, [SectionedMenuButton]). 영역 목록 (오른쪽에 켜짐/꺼짐·재생 중) → 영역 팝업:
 *  - 이미지: 지금 사진 / 사진 선택(여러 장 = 슬라이드쇼) / 무한 반복 / 검은색 / 끄기
 *  - 동영상: 지금 파일 / 재생 위치 / 동영상 선택 / 무한 반복 / 소리 / 끄기   ([VideoBackgroundItems])
 *  - 음악:   현재 곡 / 재생 위치 / 재생·일시정지 / 다음 곡 / 다른 음악 / 끄기 ([MusicItems])
 *  - 인터넷: 인터넷 주소 입력… / 끄기 ([WebItems])
 *  - 백색 소음: 빗소리 / 파도 / 선풍기 / 백색 / 핑크 / 갈색 / ── 크기 / ── 끄기 ([WhiteNoiseItems])
 *  - 잠들기 타이머 (23분 남음): 15 ~ 120분 / 끄기 ([SleepTimerItems]) → 끝나면 모든 소리 끔
 * 고르기 창(사진·동영상·음악)과 인터넷 주소 입력 창은 메뉴가 닫혀도 동작하도록 메뉴 바깥(이 버튼)에 둔다.
 * [incomingWeb]: 다른 앱에서 "공유 → 시계" 로 받은 인터넷 주소 → 주소 입력 창을 바로 엶.
 */
@Composable
private fun BackgroundButton(
    settings: ClockSettings,
    onSettingsChangeRaw: (ClockSettings) -> Unit,
    video: VideoBackgroundViewModel?,
    music: MusicViewModel?,
    incomingWeb: String? = null,
    onIncomingWebConsumed: () -> Unit = {},
    onSendImages: () -> Unit = {},
) {
    val context = LocalContext.current
    // 배경(카메라·동영상·이미지·인터넷)은 하나만: 하나를 켜면 나머지 셋은 저절로 끔.
    // 이 메뉴에서 바꾸는 설정은 모두 이것을 거침 (사진·동영상 고르기, 카메라 권한 뒤, 공유 받은 인터넷 주소 포함)
    val latestRawSettings by rememberUpdatedState(settings)
    val latestRawOnChange by rememberUpdatedState(onSettingsChangeRaw)
    val onSettingsChange: (ClockSettings) -> Unit = { new ->
        latestRawOnChange(exclusiveBackground(latestRawSettings, new, context))
    }
    val webDialog = remember { WebDialogState() }
    // 슬라이드 목록 (저장 · 선택 · 탐색) 창: [이미지] 메뉴에서 열고, 메뉴가 닫혀도 남도록 여기서 그림
    val slideListDialog = remember { SlideListDialogState() }
    val onWebChange: (String) -> Unit = { url ->
        onSettingsChange(settings.copy(webUrl = url))
    }
    WebDialogHost(
        url = settings.webUrl,
        onChange = onWebChange,
        dialog = webDialog,
        incoming = incomingWeb,
        onIncomingConsumed = onIncomingWebConsumed,
    )
    val scope = rememberCoroutineScope()
    // 사진을 복사하는 동안 설정이 바뀌어도 최신 값에 반영되도록
    val latestSettings by rememberUpdatedState(settings)
    val latestOnChange by rememberUpdatedState(onSettingsChange)
    // 보관한 슬라이드 목록을 고르면: 사진을 지금 배경으로 복사한 뒤, 사진을 새로 고른 것처럼 다시 읽게 함
    SlideListDialogHost(slideListDialog) {
        latestOnChange(
            latestSettings.copy(
                backgroundVersion = System.currentTimeMillis(),
                videoUris = emptyList(),
                webUrl = "",
            ),
        )
    }

    // 1장 이상 선택: 1장 = 고정 배경, 여러 장 = 슬라이드쇼
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult // 선택 취소
        scope.launch {
            val saved = BackgroundStore.saveAll(context, uris)
            when {
                saved == 0 ->
                    Toast.makeText(context, R.string.background_failed, Toast.LENGTH_SHORT).show()
                else -> {
                    // 이미지를 고르면 그보다 위에 있는 동영상·인터넷 배경은 끔 (고른 사진이 바로 보이게)
                    latestOnChange(
                        latestSettings.copy(
                            backgroundVersion = System.currentTimeMillis(),
                            videoUris = emptyList(),
                            webUrl = "",
                        ),
                    )
                    if (saved > 1) {
                        val msg = context.getString(R.string.background_slideshow, saved)
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val pickVideo = rememberVideoPicker(settings, onSettingsChange)

    // 카메라 배경: 고를 때 카메라 권한이 없으면 먼저 묻고, 허용하면 그 카메라로
    var pendingCamera by remember { mutableStateOf<CameraBg?>(null) }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val want = pendingCamera
        pendingCamera = null
        if (granted && want != null) {
            latestOnChange(latestSettings.copy(cameraBg = want))
        } else if (!granted) {
            Toast.makeText(context, "카메라 권한이 없어서 카메라 배경을 켤 수 없습니다", Toast.LENGTH_LONG).show()
        }
    }
    fun chooseCamera(c: CameraBg) {
        if (c == CameraBg.Off || hasCameraPermission(context)) {
            onSettingsChange(settings.copy(cameraBg = c))
        } else {
            pendingCamera = c
            cameraPermission.launch(android.Manifest.permission.CAMERA)
        }
    }
    val pickMusic = if (music != null) rememberMusicPicker(music) else null
    val checkIcon: @Composable () -> Unit = {
        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
    }
    @Composable
    fun onOff(on: Boolean) = stringResource(if (on) R.string.chime_state_on else R.string.chime_state_off)

    // 순서: 카메라 · 동영상 · 이미지 · 인터넷 | 투명도 | 음악 · 백색 소음 | 잠들기 타이머
    val sections = buildList {
        // ── 카메라 ── (폰 카메라의 실시간 영상을 배경으로, 다른 배경보다 우선. 화면을 나가면 카메라 꺼짐)
        add(
            MenuSection(
                title = R.string.camera_bg,
                active = { settings.cameraBg != CameraBg.Off },
                icon = Icons.Filled.PhotoCamera,
                value = { if (settings.cameraBg == CameraBg.Off) onOff(false) else settings.cameraBg.label },
            ) { close ->
                listOf(
                    Triple(CameraBg.Back, "후면 카메라 (기본)", Icons.Filled.PhotoCamera),
                    Triple(CameraBg.Front, "전면 카메라 (셀카)", Icons.Filled.CameraFront),
                ).forEach { (c, label, icon) ->
                    DropdownMenuItem(
                        text = { Text(label, style = MaterialTheme.typography.bodyMedium) },
                        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = if (settings.cameraBg == c) checkIcon else null,
                        onClick = {
                            close()
                            chooseCamera(c)
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.image_off), style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = { Icon(Icons.Filled.NoPhotography, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    enabled = settings.cameraBg != CameraBg.Off,
                    onClick = {
                        close()
                        chooseCamera(CameraBg.Off)
                    },
                )
            },
        )
        // ── 동영상 ──
        add(
            MenuSection(
                title = R.string.video_background,
                active = { settings.videoUris.isNotEmpty() },
                icon = Icons.Filled.VideoLibrary,
                value = { onOff(settings.videoUris.isNotEmpty()) },
            ) { close ->
                VideoBackgroundItems(settings, onSettingsChange, video, onPick = pickVideo, close = close)
            },
        )
        // ── 이미지 ──
        add(
            MenuSection(
                title = R.string.background,
                active = { settings.backgroundVersion != 0L },
                icon = Icons.Filled.Image,
                value = { onOff(settings.backgroundVersion != 0L) },
            ) { close ->
                val hasImage = settings.backgroundVersion != 0L
                // 지금(가장 최근) 사진 파일 이름 (이름 기록이 없는 예전 사진이면 표시 안 함)
                val names by produceState(emptyList<String>(), settings.backgroundVersion) {
                    value = if (hasImage) BackgroundStore.names(context) else emptyList()
                }
                if (hasImage && names.isNotEmpty()) {
                    val i = BackgroundStore.shownIndex.coerceIn(0, names.lastIndex)
                    CurrentFileItem(i, names.size, names[i])
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.background_pick), style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = { Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = if (hasImage) checkIcon else null,
                    onClick = {
                        close()
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                )
                // 지금 사진 (1장 · 슬라이드쇼) 을 커플에게: 사진 1장은 전용 메뉴 (종이비행기) 가 없어서 여기서도
                if (hasImage) {
                    DropdownMenuItem(
                        text = { Text("커플에게 보내기", style = MaterialTheme.typography.bodyMedium) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        enabled = !BgShare.sending,
                        onClick = {
                            close()
                            onSendImages()
                        },
                    )
                }
                // 사진 선택 바로 밑: 슬라이드 목록 저장 · 선택 · 탐색 (창은 SlideListDialogHost)
                SlideListItems(hasImage = hasImage, dialog = slideListDialog, close = close)
                // 슬라이드쇼 무한 반복 On/Off (사진을 고르기 전에도 정할 수 있게 항상 표시)
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.image_repeat), style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = {
                        Icon(
                            if (settings.imageRepeat) Icons.Filled.Repeat else Icons.Filled.RepeatOne,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    trailingIcon = {
                        Checkbox(checked = settings.imageRepeat, onCheckedChange = null, modifier = Modifier.size(18.dp))
                    },
                    onClick = { onSettingsChange(settings.copy(imageRepeat = !settings.imageRepeat)) },
                )
                // 슬라이드쇼 화면 전환 효과 (누르면 효과 버튼들이 펼쳐짐, 고르면 다음 사진부터 적용)
                SlideEffectItems(settings.slideEffect) { onSettingsChange(settings.copy(slideEffect = it)) }
                // 바로 아래: 전환 간격 (사진 한 장이 보이는 시간, 초) - 누르면 목록이 펼쳐짐, 고르면 바로 적용
                SlideIntervalItems(settings.slideSeconds) { onSettingsChange(settings.copy(slideSeconds = it)) }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.background_black), style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = { ColorDot(Color.Black) },
                    trailingIcon = if (!hasImage) checkIcon else null,
                    onClick = {
                        close()
                        BackgroundStore.clear(context)
                        onSettingsChange(settings.copy(backgroundVersion = 0L))
                    },
                )
                // 끄기: 고른 사진을 지우고 검은 배경으로 (사진이 없으면 흐리게)
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.image_off), style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = { Icon(Icons.Filled.HideImage, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    enabled = hasImage,
                    onClick = {
                        close()
                        BackgroundStore.clear(context)
                        onSettingsChange(settings.copy(backgroundVersion = 0L))
                    },
                )
            },
        )
        // ── 인터넷 ──
        add(
            MenuSection(
                title = R.string.web,
                active = { settings.webUrl.isNotBlank() },
                icon = Icons.Filled.Language,
                value = { onOff(settings.webUrl.isNotBlank()) },
            ) { close ->
                WebItems(
                    url = settings.webUrl,
                    onChange = onWebChange,
                    dialog = webDialog,
                    close = close,
                )
            },
        )
        // ── 투명도 ── (모든 배경: 검정·카메라·이미지·동영상·인터넷. 투명할수록 폰 배경화면이 비침). 끌어도 메뉴는 열려 있음
        add(
            MenuSection(
                dividerBefore = true,
                title = R.string.transparency,
                active = { settings.blackTransparency > 0f }, // 0% = 투명 효과 없음
                icon = Icons.Filled.Wallpaper,
                value = { "${(settings.blackTransparency * 100).roundToInt()}%" },
            ) { _ ->
                TransparencySlider(
                    value = settings.blackTransparency,
                    onValueChange = { onSettingsChange(settings.copy(blackTransparency = it)) },
                    modifier = Modifier.padding(vertical = 8.dp),
                    horizontal = true,
                    length = SliderDefaultLength,
                )
                Text(
                    "오른쪽으로 갈수록 투명: 배경(검정·카메라·사진·동영상·인터넷)이 옅어지고 폰 배경화면이 비침. 시계는 그대로",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp).widthIn(max = 300.dp),
                )
            },
        )
        // ── 음악 ──
        if (music != null && pickMusic != null) add(
            MenuSection(
                dividerBefore = true,
                title = R.string.music,
                active = { music.isPlaying || music.tracks.isNotEmpty() },
                icon = Icons.Filled.MusicNote,
                value = {
                    when {
                        music.isPlaying -> stringResource(R.string.music_state_playing)
                        music.tracks.isNotEmpty() -> stringResource(R.string.music_state_paused)
                        else -> onOff(false)
                    }
                },
            ) { close ->
                MusicItems(music, onPick = pickMusic, close = close)
            },
        )
        // ── 백색 소음 ── (빗소리·파도·선풍기·백색·핑크·갈색, 앱이 직접 만든 소리)
        add(
            MenuSection(
                dividerBefore = music == null || pickMusic == null,
                title = R.string.white_noise,
                active = { WhiteNoise.type != null },
                icon = Icons.Filled.GraphicEq,
                value = { WhiteNoise.type?.let { stringResource(it.label) } ?: onOff(false) },
            ) { close ->
                WhiteNoiseItems(close)
            },
        )
        // ── 잠들기 타이머 ── (정한 시간 뒤 모든 소리 끔)
        add(
            MenuSection(
                dividerBefore = true,
                title = R.string.sleep_timer,
                active = { SleepTimer.endAt != null },
                icon = Icons.Filled.Bedtime,
                value = { sleepTimerValue() },
            ) { close ->
                SleepTimerItems(close)
            },
        )
    }

    SectionedMenuButton(sections) {
        Icon(Icons.Filled.Wallpaper, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(stringResource(R.string.background_menu), style = MaterialTheme.typography.labelMedium)
        // 음악·백색 소음이 나오는 중이거나 잠들기 타이머가 켜져 있으면 버튼에도 표시
        if (music?.isPlaying == true) {
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(14.dp))
        }
        if (WhiteNoise.type != null) {
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(14.dp))
        }
        if (SleepTimer.endAt != null) {
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Filled.Bedtime, contentDescription = null, modifier = Modifier.size(14.dp))
        }
    }
}

/**
 * [⏱ 초침 ▾] 목록 항목 = 초침 표시 + 전원 모드 묶음.
 *  - off (강한 절전): 초침 없음 → 1분에 한 번만 갱신, 애니메이션 초당 15장
 *  - 1초 간격 (보통 절전): 초침 똑딱 (1초에 한 번), 애니메이션 초당 15장
 *  - 부드럽게 (절전 없음): 초침이 부드럽게 흐름 (1초에 20번), 애니메이션 화면 최대 속도
 */
private enum class SecondHand(@StringRes val label: Int, val showSeconds: Boolean, val power: PowerMode) {
    Off(R.string.second_hand_off, false, PowerMode.Saving),
    Tick(R.string.second_hand_tick, true, PowerMode.Saving),
    Smooth(R.string.second_hand_smooth, true, PowerMode.Advanced),
}

/** 지금 초침 항목 ([allowOff] = false 인 디지털은 off 없음). */
private fun currentSecondHand(settings: ClockSettings, allowOff: Boolean): SecondHand = when {
    allowOff && !settings.showSeconds -> SecondHand.Off
    settings.powerMode == PowerMode.Saving -> SecondHand.Tick
    else -> SecondHand.Smooth
}

/**
 * [초침 ›] 팝업 ([아나로그 시계 ▾] · [디지탈 시계 ▾] 안): off(강한 절전) / 1초 간격(보통 절전) / 부드럽게(절전 없음).
 * 디지털 ([allowOff] = false) 은 초가 늘 보이므로 off 없이 두 항목만, 고르면 전원 모드만 바꿈
 * (아날로그·하이브리드의 초침 끔 설정은 그대로 둠). 배터리는 [모드 ▾] 맨 아래로 옮김.
 */
@Composable
private fun BoxScope.SecondHandPopup(
    open: MutableState<Boolean>,
    back: MenuBack,
    settings: ClockSettings,
    onSettingsChange: (ClockSettings) -> Unit,
    allowOff: Boolean,
) {
    val current = currentSecondHand(settings, allowOff)
    FlatMenuPopup(open, back) { close ->
        SecondHand.entries.filter { allowOff || it != SecondHand.Off }.forEach { h ->
            MenuItem(
                label = h.label,
                icon = if (h.power == PowerMode.Saving) Icons.Filled.BatterySaver else Icons.Filled.Bolt,
                checked = h == current,
            ) {
                close()
                onSettingsChange(
                    if (allowOff) settings.copy(showSeconds = h.showSeconds, powerMode = h.power)
                    else settings.copy(powerMode = h.power),
                )
            }
        }
    }
}

/**
 * 아날로그·하이브리드 [🎨 디자인 ▾] 버튼 (2단계 메뉴, [SectionedMenuButton]):
 *  1. 영역 목록: [테마 › 오션] [숫자 › 숫자 끔] [테두리 원 굵기 › 중간] [눈금 굵기 › 굵게]
 *     [눈금 길이 › 길게]   ← 이름 + 지금 값만
 *  2. 영역 팝업: 테마 → 기본 / 무지개 / 네온 / 오션 …,  (애니메이션은 [아나로그 시계 ▾] → 애니메이션 › 로 옮김)
 *               숫자 → 숫자 끔 / 숫자 3·6·9·12 / 숫자 전부 / ── / 작은 글씨 / 보통 글씨 / 큰 글씨,
 *               테두리 원 굵기 → 굵게 / 중간 / 가늘게 / off,  눈금 굵기 → 굵게 / 가늘게 / 시간 off / 分 off,
 *               눈금 길이 → 길게 / 중간 / 짧게 / off
 * 영역 팝업에서 골라도 팝업은 열려 있어서 여러 개를 바로 바꿔 볼 수 있음.
 */
@Composable
private fun BoxScope.DesignPopup(
    open: MutableState<Boolean>,
    back: MenuBack,
    settings: ClockSettings,
    onSettingsChange: (ClockSettings) -> Unit,
) {
    val checkIcon: @Composable () -> Unit = {
        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
    }
    SectionedMenuPopup(
        listOpen = open,
        back = back,
        sections = listOf(
            MenuSection(
                title = R.string.design_section_theme,
                icon = Icons.Filled.Palette,
                value = { stringResource(settings.theme.label) },
            ) {
                DialTheme.entries.forEach { t ->
                    DropdownMenuItem(
                        text = { Text(stringResource(t.label), style = MaterialTheme.typography.bodyMedium) },
                        trailingIcon = if (t == settings.theme) checkIcon else null,
                        onClick = { onSettingsChange(settings.copy(theme = t)) },
                    )
                }
            },
            MenuSection(
                title = R.string.design_section_numbers,
                icon = Icons.Filled.Pin,
                value = {
                    // 숫자를 켰으면 크기도 함께 (예: "숫자 전부 · 작은 글씨")
                    val shown = stringResource(settings.dialNumbers.label)
                    if (settings.dialNumbers == DialNumbers.Off) shown
                    else "$shown · ${stringResource(settings.dialNumberSize.label)}"
                },
            ) {
                // 1그룹: 보일 숫자
                DialNumbers.entries.forEach { n ->
                    DropdownMenuItem(
                        text = { Text(stringResource(n.label), style = MaterialTheme.typography.bodyMedium) },
                        trailingIcon = if (n == settings.dialNumbers) checkIcon else null,
                        onClick = { onSettingsChange(settings.copy(dialNumbers = n)) },
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                // 2그룹: 숫자 크기 (숫자를 껐을 때도 미리 골라 둘 수 있음)
                DialNumberSize.entries.forEach { s ->
                    DropdownMenuItem(
                        text = { Text(stringResource(s.label), style = MaterialTheme.typography.bodyMedium) },
                        trailingIcon = if (s == settings.dialNumberSize) checkIcon else null,
                        onClick = { onSettingsChange(settings.copy(dialNumberSize = s)) },
                    )
                }
            },
            MenuSection(
                title = R.string.design_section_rim,
                icon = Icons.Filled.RadioButtonUnchecked,
                value = { stringResource(settings.rimWidth.label) },
            ) {
                RimWidth.entries.forEach { r ->
                    DropdownMenuItem(
                        text = { Text(stringResource(r.label), style = MaterialTheme.typography.bodyMedium) },
                        trailingIcon = if (r == settings.rimWidth) checkIcon else null,
                        onClick = { onSettingsChange(settings.copy(rimWidth = r)) },
                    )
                }
            },
            MenuSection(
                title = R.string.design_section_ticks,
                icon = Icons.Filled.Straighten,
                value = { stringResource(settings.tickStyle.label) },
            ) {
                TickStyle.entries.forEach { t ->
                    DropdownMenuItem(
                        text = { Text(stringResource(t.label), style = MaterialTheme.typography.bodyMedium) },
                        trailingIcon = if (t == settings.tickStyle) checkIcon else null,
                        onClick = { onSettingsChange(settings.copy(tickStyle = t)) },
                    )
                }
            },
            MenuSection(
                title = R.string.design_section_tick_length,
                icon = Icons.Filled.Height,
                value = { stringResource(settings.tickLength.label) },
            ) {
                TickLength.entries.forEach { l ->
                    DropdownMenuItem(
                        text = { Text(stringResource(l.label), style = MaterialTheme.typography.bodyMedium) },
                        trailingIcon = if (l == settings.tickLength) checkIcon else null,
                        onClick = { onSettingsChange(settings.copy(tickLength = l)) },
                    )
                }
            },
        ),
    )
}

/** 메뉴 안 구역 제목 (작은 흐린 글자). [배경], [날짜], [화면], [시보·알람] 메뉴가 함께 씀. */
@Composable
internal fun MenuSectionTitle(@StringRes title: Int) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 2.dp),
    )
}

/** 검은 바탕 항목 표시용: 테두리 있는 검은 동그라미. */
@Composable
private fun ColorDot(color: Color) {
    Box(
        Modifier
            .size(18.dp)
            .background(color, CircleShape)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
    )
}

/** [달력...] 목록에 나오는 웹 페이지들 (이름, 아이콘, 주소). */
private enum class WebLink(@StringRes val label: Int, val icon: ImageVector, val url: String) {
    Calendar(R.string.calendar, Icons.Filled.CalendarMonth, "https://garpsukim.github.io/Calendar_Lunar_-_HTML/m_calendar.html"),
    Weather(R.string.weather, Icons.Filled.Cloud, "https://www.weather.go.kr/w/index.do"),
    Sunrise(R.string.sunrise_sunset, Icons.Filled.WbTwilight, "https://astro.kasi.re.kr"),
    WorldTime(R.string.world_time, Icons.Filled.Public, "https://vclock.kr/time"),
}

/**
 * [달력...] 버튼: 누르면 달력 / 날씨 / 일출일몰 / 세계시 목록을 보여 주고,
 * 고른 페이지를 기본 브라우저로 연다. 브라우저가 없으면 안내 메시지만 띄운다.
 */
/**
 * [📅 달력...] 목록이 열려 있는지. 브라우저를 다녀오는 동안 시계 화면이 다시 그려져도 (작은 창 등) 잊지 않도록
 * 화면 밖에 둠 → 브라우저에서 [뒤로] 로 돌아오면 목록이 그대로 열림.
 */
private var calendarMenuOpen by mutableStateOf(false)

@Composable
private fun CalendarButton() {
    val context = LocalContext.current
    var expanded by ::calendarMenuOpen
    Box {
        TextButton(
            onClick = { expanded = true },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        ) {
            Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.calendar_menu), style = MaterialTheme.typography.labelMedium)
        }
        InlineDropdown(expanded = expanded, onDismissRequest = { expanded = false }) {
            WebLink.entries.forEach { link ->
                DropdownMenuItem(
                    text = { Text(stringResource(link.label), style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = { Icon(link.icon, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        // 브라우저에서 [뒤로] 로 돌아오면 이 목록 (달력·날씨·일출일몰·세계시) 을 다시 엶 ([MenuReturn])
                        MenuReturn.mark { expanded = true }
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link.url))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        try {
                            context.startActivity(intent)
                        } catch (e: ActivityNotFoundException) {
                            Toast.makeText(context, R.string.calendar_not_found, Toast.LENGTH_SHORT).show()
                        }
                    },
                )
            }
        }
    }
}

/** 아날로그 / 하이브리드 모드: 애니메이션 + 큰 아날로그 시계 (+ 시계판 안 요일/날짜). */
@Composable
private fun AnalogClockArea(
    settings: ClockSettings,
    style: DialStyle,
    now: LocalTime,
    today: LocalDate,
    /** 시계판을 끌었다 놓았을 때 새 스크롤 방향. */
    onScrollChange: (DigitalScroll) -> Unit = {},
) {
    Box(Modifier.fillMaxSize()) {
        // 시계 뒤 검은 바탕에 깔리는 애니메이션 (테마 색 사용). 애니메이션은 제자리, 시계판만 스크롤·눕히기
        AnimationLayer(
            animation = settings.animation,
            palette = style.palette,
            dialPadding = DialPadding,
            frameMs = settings.powerMode.frameMs,
            modifier = Modifier.fillMaxSize(),
        )

        // 가로/세로 공통: 화면 짧은 쪽에 꽉 차는 시계를 중앙에
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(DialPadding),
            contentAlignment = Alignment.Center,
        ) {
            val fullSize = minOf(maxWidth, maxHeight)
            // [숫자 전부]: 숫자를 시계판 바깥 테두리에 붙여 놓으므로, 숫자 자리만큼 시계판을 줄임
            val outsideNumbers = settings.dialNumbers == DialNumbers.All
            val numberScale = settings.dialNumberSize.scale
            val dialSize = if (outsideNumbers) fullSize / outsideNumbersScale(numberScale) else fullSize
            // 스크롤·흔들기: 디지털 글자와 같은 방식 (시계판 상자의 그리는 자리만 옮기고 기울임)
            ScrollingContent(
                scroll = settings.digitalScroll,
                tilt = settings.digitalTilt,
                tiltH = settings.digitalTiltH,
                powerMode = settings.powerMode,
                onScrollChange = onScrollChange,
                tiltDepth = settings.tiltDepth,
                wallBounce = true, // 시계판: 가로 화면 좌우·세로 화면 상하는 벽에 닿는 순간 핑퐁
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    Modifier
                        .size(fullSize)
                        // Hide: 시계 본체(시계판·숫자·바늘·글자)를 반투명으로. 뒤의 애니메이션은 그대로
                        .then(if (settings.hideClock) Modifier.graphicsLayer { alpha = 1f - settings.hideTransparency } else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    if (outsideNumbers) {
                        DialNumberLayer(style, settings.dialNumbers, outside = true, sizeScale = numberScale, modifier = Modifier.size(fullSize))
                    }
                    Box(modifier = Modifier.size(dialSize), contentAlignment = Alignment.Center) {
                        DialFace(style, settings.rimWidth, settings.tickStyle, settings.tickLength, Modifier.fillMaxSize())
                        if (!outsideNumbers) {
                            DialNumberLayer(style, settings.dialNumbers, outside = false, sizeScale = numberScale, modifier = Modifier.fillMaxSize())
                        }
                        if (settings.mode == DisplayMode.Hybrid) {
                            // 시계판 안쪽: 위에 요일(AM/PM), 아래에 년월일
                            val amPm = if (now.hour < 12) "AM" else "PM"
                            DialText(
                                text = "${today.format(dayOfWeekFormatter)} ($amPm)",
                                style = style,
                                dialSize = dialSize,
                                sizeRatio = 0.085f,
                                modifier = Modifier.offset(y = -dialSize * 0.22f),
                            )
                            DialText(
                                text = today.format(dateFormatter),
                                style = style,
                                dialSize = dialSize,
                                sizeRatio = 0.055f,
                                modifier = Modifier.offset(y = dialSize * 0.22f),
                            )
                        }
                        ClockHands(now, style, settings.showSeconds, Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

/**
 * 디지털 [🔤 글자 ▾] 버튼 (버튼에는 지금 시분초 색 견본, 날짜를 켰으면 날짜 색 견본도):
 *  ☑ 굵게 / ☑ 네온사인                    ← 누를 때마다 켜기·끄기
 *  ── 구분선 ──
 *  크기: 큰 글자 / 작은 글자 (지금 값에 ✓)
 *  ── 구분선 ──
 *  시분초 색 ›  (지금 색)                   ← 누르면 같은 목록 안에서 한 단계 아래: 흰색 ~ 무지개
 *  ── 구분선 ──
 *  날짜
 *  날짜 위치 ›  (날짜 끔 / 날짜(상) / 날짜(하))
 *  날짜 색 ›    (지금 색, 날짜를 껐으면 꺼짐)
 * 한 단계 아래 목록 맨 위 [← 이름] = 처음 목록으로. 무엇을 골라도 목록은 열려 있어서 바뀐 모습을 바로 봄.
 */
@Composable
private fun BoxScope.DigitalTextPopup(
    open: MutableState<Boolean>,
    back: MenuBack,
    settings: ClockSettings,
    onSettingsChange: (ClockSettings) -> Unit,
) {
    val dateOn = settings.digitalDate != DigitalDate.Off
    val checkIcon: @Composable () -> Unit = {
        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
    }

    @Composable
    fun CheckItem(@StringRes label: Int, checked: Boolean, onToggle: (Boolean) -> Unit) {
        DropdownMenuItem(
            text = { Text(stringResource(label), style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = { Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.size(20.dp)) },
            onClick = { onToggle(!checked) },
        )
    }

    /** 한 단계 아래로 가는 항목: 이름 + (오른쪽) 지금 값 › */
    @Composable
    fun SubItem(@StringRes label: Int, value: String, leading: @Composable () -> Unit, onClick: () -> Unit) {
        DropdownMenuItem(
            text = { Text(stringResource(label), style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = leading,
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(value, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            },
            onClick = onClick,
        )
    }

    // 지금 보이는 목록: null = 처음 목록, 아니면 그 한 단계 아래 목록 (목록을 닫으면 처음으로)
    var sub by remember { mutableStateOf<TextSub?>(null) }
    LaunchedEffect(open.value) { if (!open.value) sub = null }
    // [뒤로]: 아래 목록 → 처음 목록 → 윗 메뉴 ([디지탈 시계 ▾])
    InlineDropdown(
        expanded = open.value,
        onDismissRequest = { open.value = false },
        onBack = { if (sub != null) sub = null else { open.value = false; back.onBack() } },
    ) {
        when (val opened = sub) {
            null -> {
                // 맨 위: [← 글자] → [디지탈 시계 ▾] 목록으로
                MenuBackHeader(back.title) {
                    open.value = false
                    back.onBack()
                }
                CheckItem(R.string.digital_bold, settings.digitalBold) { onSettingsChange(settings.copy(digitalBold = it)) }
                CheckItem(R.string.digital_neon, settings.digitalNeon) { onSettingsChange(settings.copy(digitalNeon = it)) }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                // 크기: 큰 글자 (화면에 꽉 차게) / 작은 글자
                MenuSectionTitle(R.string.digital_text_size)
                DigitalTextSize.entries.forEach { size ->
                    DropdownMenuItem(
                        text = { Text(stringResource(size.label), style = MaterialTheme.typography.bodyMedium) },
                        trailingIcon = if (size == settings.digitalTextSize) checkIcon else null,
                        onClick = { onSettingsChange(settings.copy(digitalTextSize = size)) },
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                SubItem(R.string.digital_text_color, stringResource(settings.digitalColor.label), { ColorSwatch(settings.digitalColor) }) {
                    sub = TextSub.TimeColor
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                MenuSectionTitle(R.string.date_title)
                SubItem(
                    R.string.date_section_position, stringResource(settings.digitalDate.label),
                    { Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp)) },
                ) { sub = TextSub.DatePosition }
                SubItem(
                    R.string.date_section_color,
                    if (dateOn) stringResource(settings.digitalDateColor.label) else stringResource(R.string.chime_state_off),
                    { if (dateOn) ColorSwatch(settings.digitalDateColor) else Icon(Icons.Filled.Palette, contentDescription = null, modifier = Modifier.size(18.dp)) },
                ) { sub = TextSub.DateColor }
            }
            else -> {
                // 맨 위: [← 이름] → 처음 목록으로
                MenuBackHeader(opened.title) { sub = null }
                when (opened) {
                    TextSub.TimeColor -> DigitalColor.entries.forEach { c ->
                        DropdownMenuItem(
                            text = { Text(stringResource(c.label), style = MaterialTheme.typography.bodyMedium) },
                            leadingIcon = { ColorSwatch(c) },
                            trailingIcon = if (c == settings.digitalColor) checkIcon else null,
                            onClick = { onSettingsChange(settings.copy(digitalColor = c)) },
                        )
                    }
                    TextSub.DatePosition -> DigitalDate.entries.forEach { d ->
                        DropdownMenuItem(
                            text = { Text(stringResource(d.label), style = MaterialTheme.typography.bodyMedium) },
                            trailingIcon = if (d == settings.digitalDate) checkIcon else null,
                            onClick = { onSettingsChange(settings.copy(digitalDate = d)) },
                        )
                    }
                    TextSub.DateColor -> DigitalColor.entries.forEach { c ->
                        // 날짜를 껐을 때는 흐리게 (고를 수 없음)
                        DropdownMenuItem(
                            text = { Text(stringResource(c.label), style = MaterialTheme.typography.bodyMedium) },
                            leadingIcon = { ColorSwatch(c) },
                            trailingIcon = if (dateOn && c == settings.digitalDateColor) checkIcon else null,
                            enabled = dateOn,
                            onClick = { onSettingsChange(settings.copy(digitalDateColor = c)) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * [스크롤 ›] 팝업 ([아나로그 시계 ▾] · [디지탈 시계 ▾] 안):
 *  스크롤 OFF / ← / → / ↔ / ↑ / ↓ / ↕     ← 골라도 열려 있음
 *  ── 구분선 ──
 *  흔들기(상하) / 흔들기(좌우)          ← 각각 켜기·끄기 (방향·서로 함께 쓸 수 있음), 골라도 열려 있음
 *  ── 구분선 ──
 *  3차원 높이 ›  (지금 값)                 ← 한 단계 아래: 높음 / 중간 / 낮음 (골라도 열려 있음)
 */
@Composable
private fun BoxScope.ScrollPopup(
    open: MutableState<Boolean>,
    back: MenuBack,
    checked: (DigitalScroll) -> Boolean,
    onScroll: (DigitalScroll) -> Unit,
    depth: TiltDepth,
    onDepth: (TiltDepth) -> Unit,
) {
    val checkIcon: @Composable () -> Unit = {
        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
    }
    // false = 처음 목록, true = 3차원 높이 목록 (목록을 닫으면 처음으로)
    var depthOpen by remember { mutableStateOf(false) }
    LaunchedEffect(open.value) { if (!open.value) depthOpen = false }
    // [뒤로]: 3차원 높이 목록 → 처음 목록 → 윗 메뉴
    InlineDropdown(
        expanded = open.value,
        onDismissRequest = { open.value = false },
        onBack = { if (depthOpen) depthOpen = false else { open.value = false; back.onBack() } },
    ) {
        val close = { open.value = false }
        if (!depthOpen) {
            // 맨 위: [← 스크롤] → 윗 메뉴 ([아나로그 시계 ▾] / [디지탈 시계 ▾]) 로
            MenuBackHeader(back.title) {
                close()
                back.onBack()
            }
            DigitalScroll.entries.forEach { d ->
                if (d == DigitalScroll.Tilt) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                DropdownMenuItem(
                    text = { Text(stringResource(d.label), style = MaterialTheme.typography.bodyMedium) },
                    trailingIcon = if (checked(d)) checkIcon else null,
                    // 골라도 목록은 열린 채로 (방향·흔들기를 바로 바꿔 보며 비교, 닫기는 바깥을 누르거나 [뒤로])
                    onClick = { onScroll(d) },
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            DropdownMenuItem(
                text = { Text(stringResource(R.string.tilt_depth_title), style = MaterialTheme.typography.bodyMedium) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(depth.label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                },
                onClick = { depthOpen = true },
            )
        } else {
            // 맨 위: [← 3차원 높이] → 처음 목록으로
            MenuBackHeader(R.string.tilt_depth_title) { depthOpen = false }
            TiltDepth.entries.forEach { t ->
                DropdownMenuItem(
                    text = { Text(stringResource(t.label), style = MaterialTheme.typography.bodyMedium) },
                    trailingIcon = if (t == depth) checkIcon else null,
                    onClick = { onDepth(t) },
                )
            }
        }
    }
}

/** [글자 ▾] 의 한 단계 아래 목록: 시분초 색 / 날짜 위치 / 날짜 색. */
private enum class TextSub(@StringRes val title: Int) {
    TimeColor(R.string.digital_text_color),
    DatePosition(R.string.date_section_position),
    DateColor(R.string.date_section_color),
}

/** [숫자 전부] 의 바깥 숫자 크기 (시계판 반지름 대비). */
private const val OutsideNumberFont = 0.13f
/** [숫자 전부] 의 시계판 테두리와 숫자 사이 틈 (시계판 반지름 대비). */
private const val OutsideNumberGap = 0.02f
/**
 * [숫자 전부]: (시계판 + 바깥 숫자) 전체 크기 ÷ 시계판 크기. 숫자 한 줄 높이(글자 크기의 약 1.2배)까지 들어가게.
 * [sizeScale] = 숫자 크기 비율 ([DialNumberSize]) → 숫자가 클수록 시계판을 더 줄임.
 */
private fun outsideNumbersScale(sizeScale: Float) = 1f + OutsideNumberGap + OutsideNumberFont * sizeScale * 1.25f

/**
 * 시계판 숫자. 색은 테마 글자색, 크기는 시계판에 비례.
 *  - [outside] = false ([숫자 3·6·9·12]): 긴 눈금(3·6·9·12) 바로 안쪽 원 위에.
 *    하이브리드의 요일·날짜 글자(중심에서 위아래 0.44r)와 겹치지 않는 위치·크기.
 *  - [outside] = true ([숫자 전부]): 시계판 바깥 테두리에 딱 붙여서 (이 층은 [outsideNumbersScale] 만큼 큰 상자).
 *    숫자마다 글자 상자의 시계판 쪽 끝이 테두리에서 [OutsideNumberGap] 만큼만 떨어지도록.
 * [sizeScale]: 숫자 크기 비율 (작은 글씨 1 / 보통 1.25 / 큰 글씨 1.5).
 */
@Composable
private fun DialNumberLayer(
    style: DialStyle,
    numbers: DialNumbers,
    outside: Boolean,
    sizeScale: Float,
    modifier: Modifier = Modifier,
) {
    if (numbers == DialNumbers.Off) return
    val measurer = rememberTextMeasurer()
    val hours = if (numbers == DialNumbers.Quarters) listOf(12, 3, 6, 9) else (1..12).toList()
    Canvas(modifier) {
        val radius = if (outside) size.minDimension / 2f / outsideNumbersScale(sizeScale) else size.minDimension / 2f
        val fontPx = radius * sizeScale * if (outside) OutsideNumberFont else 0.15f
        val textStyle = TextStyle(fontSize = fontPx.toSp(), fontWeight = FontWeight.Bold)
        // 안쪽: 눈금 바깥 끝(DialFace 와 같은 계산) → 긴 눈금 길이 → 조금 띄우고 → 글자 반 높이만큼 안쪽
        val tickOuter = radius - radius * 0.035f - radius * 0.025f
        val insideR = tickOuter - radius * 0.18f - radius * 0.04f - fontPx * 0.55f
        for (h in hours) {
            val layout = measurer.measure(h.toString(), textStyle)
            val angle = Math.toRadians(h * 30.0 - 90.0)
            val r = if (outside) {
                // 그 방향으로 본 글자 상자의 반 폭 (상자 가운데 → 시계판 쪽 끝까지의 거리)
                val half = abs(cos(angle)).toFloat() * layout.size.width / 2f +
                    abs(sin(angle)).toFloat() * layout.size.height / 2f
                radius + radius * OutsideNumberGap + half
            } else {
                insideR
            }
            val c = center + polar(angle, r)
            drawText(
                textLayoutResult = layout,
                brush = style.textBrush,
                topLeft = Offset(c.x - layout.size.width / 2f, c.y - layout.size.height / 2f),
                alpha = 0.9f,
            )
        }
    }
}

/** 시계판 크기에 비례하는 글자 크기 (시스템 글꼴 크기 설정과 무관하게 판 안에 맞춤). */
@Composable
private fun DialText(
    text: String,
    style: DialStyle,
    dialSize: Dp,
    sizeRatio: Float,
    modifier: Modifier = Modifier,
) {
    val fontSize = with(LocalDensity.current) { (dialSize * sizeRatio).toSp() }
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(
            brush = style.textBrush,
            alpha = 0.75f,
            fontSize = fontSize,
            lineHeight = fontSize,
        ),
        maxLines = 1,
        modifier = modifier,
    )
}

/** 닫히는 시간 ("무한", "30초", "5분" …). [시보·알람] 메뉴의 "닫힘" 구역 항목에 씀. */
@Composable
internal fun autoCloseValue(a: AutoClose): String =
    if (a == AutoClose.Off) stringResource(R.string.auto_close_infinite) else stringResource(a.unit, a.amount)

/** 시계판 하나를 그리는 데 필요한 색 묶음. */
class DialStyle(
    val rim: Brush?,
    /** 애니메이션이 쓰는 테마 색 (0..1 위치 → 색). */
    val palette: (Float) -> Color,
    val tickColor: (index: Int) -> Color,
    // 바늘 색: 인자는 바늘이 가리키는 위치 (0..1, 12시 = 0, 시계방향)
    val hourHand: (position: Float) -> Color,
    val minuteHand: (position: Float) -> Color,
    val secondHand: (position: Float) -> Color,
    val pin: Color,
    val textBrush: Brush,
)

/** 0..1 위치를 무지개 색으로 (0 = 빨강, 12시 방향부터 시계방향). */
private fun rainbow(fraction: Float): Color =
    Color.hsv(((fraction % 1f) + 1f) % 1f * 360f, 0.85f, 0.95f)

@Composable
private fun dialStyle(theme: DialTheme): DialStyle {
    val cs = MaterialTheme.colorScheme
    return when (theme) {
        DialTheme.Default -> DialStyle(
            rim = null,
            palette = cyclic(listOf(cs.primary, cs.secondary, cs.tertiary)),
            tickColor = { cs.onSurfaceVariant },
            hourHand = { cs.primary },
            minuteHand = { cs.onSurface },
            secondHand = { cs.secondary },
            pin = cs.secondary,
            textBrush = SolidColor(cs.onSurface),
        )

        DialTheme.Rainbow -> {
            val spectrum = List(7) { rainbow(it / 6f) }
            DialStyle(
                rim = Brush.sweepGradient(spectrum),
                palette = ::rainbow,
                tickColor = { rainbow(it / 60f) },
                // 각 바늘은 가리키는 눈금과 같은 무지개 색
                hourHand = ::rainbow,
                minuteHand = ::rainbow,
                secondHand = ::rainbow,
                pin = Color.White,
                textBrush = Brush.horizontalGradient(spectrum),
            )
        }

        DialTheme.Neon -> {
            val cyan = Color(0xFF00E5FF)
            val magenta = Color(0xFFFF2BD6)
            val colors = listOf(cyan, magenta)
            DialStyle(
                rim = sweep(colors),
                palette = cyclic(colors),
                tickColor = { cyclic(colors)(it / 60f) },
                hourHand = { cyan },
                minuteHand = { magenta },
                secondHand = { Color(0xFFFFEA00) },
                pin = Color(0xFFFFEA00),
                textBrush = Brush.horizontalGradient(colors),
            )
        }

        DialTheme.Ocean -> gradientStyle(
            listOf(Color(0xFF00E5FF), Color(0xFF2979FF), Color(0xFF1DE9B6)),
        )

        DialTheme.Sunset -> gradientStyle(
            listOf(Color(0xFFFFAB40), Color(0xFFFF4081), Color(0xFF7C4DFF)),
        )

        DialTheme.Forest -> gradientStyle(
            listOf(Color(0xFFB2FF59), Color(0xFF00E676), Color(0xFFFFEE58)),
        )

        DialTheme.Blossom -> gradientStyle(
            listOf(Color(0xFFFFC1E3), Color(0xFFFF80AB), Color(0xFFFFFFFF)),
        )

        DialTheme.Gold -> monoStyle(
            main = Color(0xFFFFD54F),
            dim = Color(0xFF8D6E2A),
            accent = Color(0xFFFF7043),
            rimColors = listOf(Color(0xFFFFE082), Color(0xFFB8860B)),
        )

        DialTheme.Silver -> monoStyle(
            main = Color(0xFFF5F5F5),
            dim = Color(0xFF757575),
            accent = Color(0xFFFF5252),
            rimColors = listOf(Color(0xFFFFFFFF), Color(0xFF9E9E9E), Color(0xFFFFFFFF), Color(0xFF616161)),
        )

        DialTheme.Red -> monoStyle(
            main = Color(0xFFFF1744),
            dim = Color(0xFF7A0F22),
            accent = Color(0xFFFF8A80),
            rimColors = null,
        )
    }
}

/** 색 목록을 시계 한 바퀴에 고르게 펼쳐, 0..1 위치의 색을 돌려준다 (끝과 처음이 이어짐). */
private fun cyclic(colors: List<Color>): (Float) -> Color = { f ->
    val n = colors.size
    val x = (((f % 1f) + 1f) % 1f) * n
    val i = x.toInt() % n
    lerp(colors[i], colors[(i + 1) % n], x - x.toInt())
}

/** cyclic 과 같은 배치의 테두리 그라데이션 (12시 기준, DialFace 에서 -90도 회전). */
private fun sweep(colors: List<Color>): Brush = Brush.sweepGradient(colors + colors.first())

/** 그라데이션형: 눈금·바늘이 가리키는 위치의 색을 따른다. */
private fun gradientStyle(colors: List<Color>): DialStyle {
    val at = cyclic(colors)
    return DialStyle(
        rim = sweep(colors),
        palette = at,
        tickColor = { at(it / 60f) },
        hourHand = at,
        minuteHand = at,
        secondHand = at,
        pin = Color.White,
        textBrush = Brush.horizontalGradient(colors),
    )
}

/** 단색형: 시 눈금·바늘은 main, 분 눈금은 dim, 초침은 accent. */
private fun monoStyle(main: Color, dim: Color, accent: Color, rimColors: List<Color>?): DialStyle =
    DialStyle(
        rim = rimColors?.let(::sweep),
        palette = cyclic(listOf(main, accent)),
        tickColor = { if (it % 5 == 0) main else dim },
        hourHand = { main },
        minuteHand = { main },
        secondHand = { accent },
        pin = accent,
        textBrush = SolidColor(main),
    )

/**
 * 시계판: 바탕, 테두리, 눈금. 크기에 비례해서 굵기를 정한다.
 * [rimWidth]: 테두리 원 굵기 (off = 그리지 않음). [ticks]: 눈금 굵기 / 시 눈금 off / 분 눈금 off.
 * [tickLength]: 눈금 길이 (테두리 쪽 끝은 그대로, 안쪽 끝만 짧아짐. off = 눈금을 그리지 않음).
 * 눈금 자리는 테두리가 중간 이하이면 예전 그대로, 굵게일 때만 테두리에 닿지 않게 조금 안쪽으로.
 */
@Composable
private fun DialFace(
    style: DialStyle,
    rimWidth: RimWidth,
    ticks: TickStyle,
    tickLength: TickLength,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val radius = size.minDimension / 2f
        val rimPx = radius * rimWidth.ratio
        // 시계판 바탕은 칠하지 않음: 앱 바탕(검정)과 뒤의 애니메이션이 그대로 보이게

        // 테두리 (무지개는 12시가 빨강이 되도록 -90도 회전)
        val rim = style.rim
        if (rim != null && rimPx > 0f) {
            rotate(-90f) {
                drawCircle(
                    brush = rim,
                    radius = radius - rimPx / 2f,
                    style = Stroke(width = rimPx),
                )
            }
        }

        // 눈금: 3·6·9·12시는 길게, 나머지 시 눈금은 조금 짧게, 분 눈금은 가장 짧게
        val layoutRim = radius * maxOf(rimWidth.ratio, RimWidth.Medium.ratio)
        val outer = radius - layoutRim - radius * 0.025f
        // 가늘게 = 굵게(예전)의 약 절반
        val thin = ticks == TickStyle.Thin
        val hourStroke = radius * if (thin) 0.02f else 0.04f
        val minuteStroke = radius * if (thin) 0.009f else 0.016f
        val lengthScale = tickLength.scale
        // 눈금 길이 off: 눈금을 하나도 그리지 않음
        if (lengthScale > 0f) for (i in 0 until 60) {
            val isHour = i % 5 == 0
            if (isHour && ticks == TickStyle.HourOff) continue     // 시간 off: 시 눈금 없이 분 눈금만
            if (!isHour && ticks == TickStyle.MinuteOff) continue  // 分 off: 분 눈금 없이 시 눈금만
            val isQuarter = i % 15 == 0
            val angle = Math.toRadians(i * 6.0 - 90.0)
            val length = lengthScale * when {
                isQuarter -> radius * 0.18f
                isHour -> radius * 0.11f
                else -> radius * 0.06f
            }
            val inner = outer - length
            drawLine(
                color = style.tickColor(i),
                start = center + polar(angle, inner),
                end = center + polar(angle, outer),
                strokeWidth = if (isHour) hourStroke else minuteStroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

/** 바늘: 디지털 글자 위에 그려지도록 별도 레이어. */
@Composable
private fun ClockHands(
    time: LocalTime,
    style: DialStyle,
    showSeconds: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val radius = size.minDimension / 2f
        val seconds = time.second + time.nano / 1_000_000_000.0
        val minutes = time.minute + seconds / 60.0
        val hours = (time.hour % 12) + minutes / 60.0

        drawHand(hours * 30.0, radius * 0.48f, radius * 0.04f, style.hourHand((hours / 12.0).toFloat()))
        drawHand(minutes * 6.0, radius * 0.68f, radius * 0.028f, style.minuteHand((minutes / 60.0).toFloat()))
        if (showSeconds) {
            drawHand(seconds * 6.0, radius * 0.76f, radius * 0.014f, style.secondHand((seconds / 60.0).toFloat()))
        }
        drawCircle(style.pin, radius * 0.035f)
    }
}

private fun polar(angleRad: Double, length: Float) =
    Offset((cos(angleRad) * length).toFloat(), (sin(angleRad) * length).toFloat())

private fun DrawScope.drawHand(degrees: Double, length: Float, width: Float, color: Color) {
    val angle = Math.toRadians(degrees - 90.0)
    drawLine(
        color = color,
        start = center,
        end = center + polar(angle, length),
        strokeWidth = width,
        cap = StrokeCap.Round,
    )
}

/** 스크롤 작동 최대 시간: 30분 (1800초). 넘으면 스크롤을 저절로 끔. */
private const val SCROLL_MAX_MS = 1_800_000L

/**
 * 스크롤 시작 전 경고 창. 기본은 [취소] (눈에 띄는 버튼, 바깥 누르기·뒤로 가기도 취소).
 * [스크롤] 을 직접 눌러야만 스크롤 시작.
 */
@Composable
private fun ScrollWarningDialog(onScroll: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("스크롤 경고") },
        text = {
            Text("전체화면 장시간 스크롤은 폰의 온도를 과다하게 상승시킵니다. 스크롤 작동 최대 시간을 30분으로 제한합니다.")
        },
        confirmButton = { Button(onClick = onCancel) { Text("취소") } },
        dismissButton = { TextButton(onClick = onScroll) { Text("스크롤") } },
    )
}

/**
 * 배경은 카메라 · 동영상 · 이미지 · 인터넷 중 하나만: [new] 에서 새로 켠(또는 새로 고른) 것을 남기고 나머지 셋은 끔.
 * 이미지를 끄면 복사해 둔 사진 파일도 지움 (이미지 [끄기] 와 같게).
 */
internal fun exclusiveBackground(old: ClockSettings, new: ClockSettings, context: android.content.Context): ClockSettings {
    val cameraOn = new.cameraBg != CameraBg.Off && new.cameraBg != old.cameraBg
    val videoOn = new.videoUris.isNotEmpty() && new.videoUris != old.videoUris
    val imageOn = new.backgroundVersion != 0L && new.backgroundVersion != old.backgroundVersion
    val webOn = new.webUrl.isNotBlank() && new.webUrl != old.webUrl
    val r = when {
        cameraOn -> new.copy(videoUris = emptyList(), backgroundVersion = 0L, webUrl = "")
        videoOn -> new.copy(cameraBg = CameraBg.Off, backgroundVersion = 0L, webUrl = "")
        imageOn -> new.copy(cameraBg = CameraBg.Off, videoUris = emptyList(), webUrl = "")
        webOn -> new.copy(cameraBg = CameraBg.Off, videoUris = emptyList(), backgroundVersion = 0L)
        else -> return new.also { clearDroppedSharedVideo(old, it, context) }
    }
    if (old.backgroundVersion != 0L && r.backgroundVersion == 0L) BackgroundStore.clear(context)
    clearDroppedSharedVideo(old, r, context)
    return r
}

/** 다른 앱에서 받아 복사해 둔 동영상을 더는 쓰지 않으면 (끄기·다른 배경·다른 동영상) 복사본을 지움. */
private fun clearDroppedSharedVideo(old: ClockSettings, new: ClockSettings, context: android.content.Context) {
    if (old.videoUris.any(SharedVideoStore::isShared) && new.videoUris.none(SharedVideoStore::isShared)) {
        SharedVideoStore.clear(context)
    }
}

/**
 * [play ▾] → 이미지: "전환 간격: 3초 ▾" 를 누르면 [SLIDE_SECONDS] 목록 (1초 ~ 30분, 지금 값은 색칠 + ✓).
 * 고르면 목록이 접히고 슬라이드쇼에 바로 적용 (전용 메뉴의 간격 ▾ 과 같은 설정).
 */
@Composable
private fun SlideIntervalItems(current: Int, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    DropdownMenuItem(
        text = { Text(stringResource(R.string.slide_interval, slideSecondsText(current)), style = MaterialTheme.typography.bodyMedium) },
        leadingIcon = { Icon(Icons.Filled.Timer, contentDescription = null, modifier = Modifier.size(18.dp)) },
        trailingIcon = {
            Icon(if (open) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown, contentDescription = null)
        },
        onClick = { open = !open },
    )
    if (!open) return
    val scroll = rememberScrollState()
    // 지금 값이 보이게 처음에 그 자리로 (한 줄 약 40dp)
    val density = androidx.compose.ui.platform.LocalDensity.current
    LaunchedEffect(Unit) {
        val i = SLIDE_SECONDS.indexOf(current).coerceAtLeast(0)
        scroll.scrollTo(with(density) { (40.dp * (i - 2).coerceAtLeast(0)).roundToPx() })
    }
    androidx.compose.material3.Surface(
        shape = MaterialTheme.shapes.small,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.padding(start = 48.dp, end = 12.dp, top = 2.dp, bottom = 4.dp).width(180.dp),
    ) {
        Column(Modifier.heightIn(max = 240.dp).verticalScroll(scroll)) {
            SLIDE_SECONDS.forEach { sec ->
                val selected = sec == current
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                        .clickable { onChange(sec); open = false }
                        .padding(horizontal = 12.dp),
                ) {
                    // 고른 줄: 바탕색에 맞는 글자색 (그냥 두면 밝은 바탕에 흐린 글자라 안 읽힘)
                    val ink = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else Color.Unspecified
                    Text(
                        slideSecondsText(sec),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = ink,
                        modifier = Modifier.weight(1f),
                    )
                    if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

/** [배경 ▾] → 이미지: "전환 효과: 페이드 ▾" 를 누르면 효과 버튼 12개 (2줄씩, 지금 효과는 색칠). */
@Composable
private fun SlideEffectItems(current: SlideEffect, onChange: (SlideEffect) -> Unit) {
    var open by remember { mutableStateOf(false) }
    DropdownMenuItem(
        text = {
            Text(
                stringResource(R.string.slide_effect, stringResource(current.label)),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        leadingIcon = { Icon(Icons.Filled.Animation, contentDescription = null, modifier = Modifier.size(18.dp)) },
        trailingIcon = {
            Icon(if (open) Icons.Filled.ArrowDropUp else Icons.Filled.ArrowDropDown, contentDescription = null)
        },
        onClick = { open = !open },
    )
    if (!open) return
    Column(Modifier.padding(horizontal = 12.dp, vertical = 2.dp).width(240.dp)) {
        SlideEffect.entries.chunked(2).forEach { row ->
            Row(
                Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                row.forEach { e ->
                    val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                    val label: @Composable () -> Unit = {
                        Text(
                            stringResource(e.label), fontSize = 13.sp, lineHeight = 15.sp, maxLines = 2,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                    if (e == current) {
                        Button(onClick = { onChange(e) }, contentPadding = pad, modifier = Modifier.weight(1f).fillMaxHeight()) { label() }
                    } else {
                        androidx.compose.material3.OutlinedButton(
                            onClick = { onChange(e) }, contentPadding = pad, modifier = Modifier.weight(1f).fillMaxHeight(),
                        ) { label() }
                    }
                }
            }
        }
    }
}
