package com.gskim.couplelook.ui

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gskim.couplelook.R
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

// ─────────────────────────────── 백색 소음 ───────────────────────────────

/** 백색 소음 종류. 소리 파일 없이 앱이 직접 만들어 냄. */
enum class NoiseType(@StringRes val label: Int) {
    Rain(R.string.noise_rain),   // 빗소리: 부드러운 쏴~ 소리 + 가끔 떨어지는 빗방울
    Waves(R.string.noise_waves), // 파도: 낮은 쏴~ 소리가 8~11초마다 밀려왔다 빠짐
    Fan(R.string.noise_fan),     // 선풍기: 낮고 고른 바람 소리
    White(R.string.noise_white), // 백색 소음: 고르게 "쉬~"
    Pink(R.string.noise_pink),   // 핑크 소음: 백색보다 부드러움
    Brown(R.string.noise_brown), // 갈색 소음: 가장 낮고 묵직함
    // 크리스마스 분위기
    Fireplace(R.string.noise_fireplace), // 벽난로: 낮게 웅웅 타는 소리 + 장작이 탁탁 튀는 소리
    Sleigh(R.string.noise_sleigh),       // 썰매 방울: 눈바람 + 말발굽 박자로 딸랑딸랑 (가까워졌다 멀어짐)
    MusicBox(R.string.noise_music_box),  // 오르골 캐럴: 고요한 밤 → 징글벨을 오르골 소리로 천천히 되풀이
}

/** 백색 소음 크기. [volume]: 재생기 볼륨 (0~1, 폰의 미디어 음량 안에서). */
enum class NoiseLevel(@StringRes val label: Int, val volume: Float) {
    Low(R.string.noise_level_low, 0.25f),
    Medium(R.string.noise_level_medium, 0.5f),
    High(R.string.noise_level_high, 1f),
}

/**
 * 백색 소음 재생기 (앱 전체에 하나, 화면 회전에도 끊기지 않음).
 * 따로 스레드에서 소리를 조금씩 만들어 AudioTrack 에 흘려 넣음 (22kHz 모노).
 * 메인 화면을 나가도 계속 나옴 ([BackgroundSound] 서비스, 알림 [정지] 로 멈춤).
 */
object WhiteNoise {
    /** 지금 나오는 종류 (null = 꺼짐). */
    var type by mutableStateOf<NoiseType?>(null)
        private set
    var level by mutableStateOf(NoiseLevel.Medium)
        private set

    /** 잠들기 타이머가 끝나기 전 서서히 줄이는 배율 (1 = 그대로). 스레드가 매번 읽음. */
    @Volatile
    private var fade = 1f

    @Volatile
    private var thread: Thread? = null
    private var pausedByApp = false

    fun play(t: NoiseType) {
        type = t
        restart()
    }

    /** 크기 바꾸기 (재생 중이면 다음 조각부터 바로 반영). setLevel 이름은 level 속성의 setter 와 겹쳐서 다른 이름. */
    fun changeLevel(l: NoiseLevel) {
        level = l
    }

    fun stop() {
        type = null
        pausedByApp = false
        stopThread()
    }

    internal fun setFade(f: Float) {
        fade = f.coerceIn(0f, 1f)
    }

    fun onAppHidden() {
        if (thread != null) {
            pausedByApp = true
            stopThread()
        }
    }

    fun onAppShown() {
        if (pausedByApp && type != null) restart()
        pausedByApp = false
    }

    private fun restart() {
        stopThread()
        val t = type ?: return
        val th = Thread({ runLoop(t) }, "WhiteNoise").apply { isDaemon = true }
        thread = th
        th.start()
    }

    private fun stopThread() {
        val th = thread ?: return
        thread = null
        th.interrupt()
    }

    private fun runLoop(t: NoiseType) {
        val me = Thread.currentThread()
        val minBuf = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(maxOf(minBuf, CHUNK * 4))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) {
            return
        }
        val gen = NoiseGenerator(t)
        val buf = ShortArray(CHUNK)
        // 처음 0.8초 동안 서서히 커짐 (뚝 시작하지 않게)
        var startRamp = 0f
        try {
            track.play()
            while (thread === me && !me.isInterrupted) {
                gen.fill(buf)
                startRamp = (startRamp + CHUNK / (RATE * 0.8f)).coerceAtMost(1f)
                track.setVolume(level.volume * fade * startRamp)
                if (track.write(buf, 0, buf.size) < 0) break
            }
        } catch (_: Exception) {
        } finally {
            runCatching { track.pause(); track.flush(); track.release() }
        }
    }

    private const val RATE = 22_050
    private const val CHUNK = 2_048
}

/** 종류별 소리 만들기 (한 번에 [CHUNK] 개씩, -1~1 을 16비트로). */
private class NoiseGenerator(private val type: NoiseType) {
    private val rnd = Random(SystemClock.uptimeMillis())
    private val rate = 22_050f

    // 핑크 소음 필터 (Paul Kellet)
    private var p0 = 0f; private var p1 = 0f; private var p2 = 0f; private var p3 = 0f
    private var p4 = 0f; private var p5 = 0f; private var p6 = 0f

    // 갈색 소음 (적분)
    private var brown = 0f

    // 선풍기: 한 번 더 부드럽게
    private var smooth = 0f

    // 파도: 이번 파도가 시작된 뒤 지난 시간(초)과 한 파도의 길이.
    // 파도마다 0부터 다시 세므로 밤새 틀어도 float 정밀도가 모자라지 않음
    private var waveT = 0f
    private var wavePeriod = 9f

    // 빗방울: 남은 세기
    private var drop = 0f

    // ── 크리스마스 소리 ──
    // 울리는 음(방울·오르골)들: 사인파를 회전으로 만들어 (매 샘플 sin 계산 없이) 저절로 줄어듦
    private val vSin = FloatArray(VOICES)
    private val vCos = FloatArray(VOICES)
    private val vRotS = FloatArray(VOICES)
    private val vRotC = FloatArray(VOICES)
    private val vAmp = FloatArray(VOICES)
    private val vDecay = FloatArray(VOICES)

    /** 음 하나 울리기: [freq] Hz, 세기 [amp], [decaySec] 초 만에 약 1/1000 로 줄어듦. 가장 작은 자리를 씀. */
    private fun strike(freq: Float, amp: Float, decaySec: Float) {
        if (freq <= 0f || freq >= rate / 2f) return
        var k = 0
        for (i in 1 until VOICES) if (vAmp[i] < vAmp[k]) k = i
        val w = 2.0 * PI * freq / rate
        vSin[k] = 0f
        vCos[k] = 1f
        vRotS[k] = sin(w).toFloat()
        vRotC[k] = cos(w).toFloat()
        vAmp[k] = amp
        vDecay[k] = exp(-6.9 / (rate * decaySec)).toFloat()
    }

    /** 울리는 음들을 한 샘플 진행하고 합을 돌려줌. */
    private fun voices(): Float {
        var sum = 0f
        for (i in 0 until VOICES) {
            val a = vAmp[i]
            if (a < 1e-4f) continue
            val s0 = vSin[i]
            val c0 = vCos[i]
            vSin[i] = s0 * vRotC[i] + c0 * vRotS[i]
            vCos[i] = c0 * vRotC[i] - s0 * vRotS[i]
            sum += vSin[i] * a
            vAmp[i] = a * vDecay[i]
        }
        return sum
    }

    // 벽난로: 탁 소리의 남은 세기·줄어드는 빠르기, 큰 튐 뒤 잔불꽃 수, 고역만 남기기용 이전 값, 불길 넘실거림
    private var crackle = 0f
    private var crackleDecay = 0f
    private var sparks = 0
    private var prevW = 0f
    private var flame = 0f

    // 썰매: 다음 방울까지 남은 샘플, 박자 번호, 가까워졌다 멀어지는 시간(초), 방울 흔들림, 바람 시간(초)
    private var bellWait = 0
    private var beat = 0
    private var rideT = 0f
    private var shake = 0f
    private var windT = 0f

    // 오르골: 지금 곡·음 번호, 다음 음까지 남은 샘플
    private var song = 0
    private var note = 0
    private var noteWait = (rate * 1.0f).toInt()

    private fun fireplace(): Float {
        // 낮게 웅웅 타는 불 (갈색 소음이 천천히 넘실거림)
        flame = ((flame + (rnd.nextFloat() - 0.5f) * 0.0004f).coerceIn(-0.25f, 0.25f)) * 0.9999f
        val roar = brownNext() * (0.55f + flame)
        // 탁탁: 작은 튐은 자주, 큰 튐은 드물게 + 뒤따르는 잔불꽃
        if (crackle < 0.01f) {
            val r = rnd.nextFloat()
            when {
                r < 0.00002f -> {
                    crackle = 0.8f + rnd.nextFloat() * 0.2f
                    crackleDecay = POP_SLOW
                    sparks = 3 + rnd.nextInt(6)
                }
                sparks > 0 && r < 0.0015f -> {
                    crackle = 0.15f + rnd.nextFloat() * 0.3f
                    crackleDecay = POP_FAST
                    sparks--
                }
                r < 0.00035f -> {
                    crackle = 0.1f + rnd.nextFloat() * 0.35f
                    crackleDecay = POP_FAST
                }
            }
        }
        val w = white()
        val hi = w - prevW // 고역만 (탁 하고 마른 소리)
        prevW = w
        val pop = hi * crackle
        crackle *= crackleDecay
        return roar + pop * 0.5f + pink() * 0.04f
    }

    private fun sleigh(): Float {
        // 눈바람: 핑크 소음이 천천히 세졌다 약해짐
        windT += 1f / rate
        if (windT > 1000f) windT -= 1000f
        val gust = 0.55f + 0.45f * (sin(2.0 * PI * windT / 17.0) * sin(2.0 * PI * windT / 7.3)).toFloat()
        val wind = pink() * 0.35f * gust
        // 썰매가 50초에 한 번 가까워졌다 멀어짐 (멀 때도 조금 들림)
        rideT += 1f / rate
        if (rideT > 50f) rideT = 0f
        val near = 0.2f + 0.8f * (0.5f - 0.5f * cos(2.0 * PI * rideT / 50f).toFloat())
        // 말발굽 박자 (짧게-길게 흔들리는 박자)로 방울 한 묶음
        if (--bellWait <= 0) {
            beat++
            bellWait = (rate * (if (beat % 2 == 0) 0.22f else 0.30f) * (0.92f + rnd.nextFloat() * 0.16f)).toInt()
            repeat(3 + rnd.nextInt(3)) {
                val f = 2_600f + rnd.nextFloat() * 3_800f
                strike(f, (0.05f + rnd.nextFloat() * 0.05f) * near, 0.12f + rnd.nextFloat() * 0.15f)
            }
            shake = 0.25f * near
        }
        val w = white()
        val hi = w - prevW
        prevW = w
        val sh = hi * shake
        shake *= SHAKE_DECAY
        return wind + voices() + sh * 0.5f
    }

    private fun musicBox(): Float {
        if (--noteWait <= 0) {
            val tune = SONGS[song]
            val (midi, beats) = tune.notes[note]
            // 한 옥타브 위 (오르골 음역)
            val f = (440.0 * 2.0.pow((midi + 12 - 69) / 12.0)).toFloat()
            // 오르골 쇳조각 소리: 기본음 + 배음 (높은 배음일수록 빨리 사라짐)
            strike(f, 0.22f, 1.6f)
            strike(f * 2f, 0.07f, 0.6f)
            strike(f * 3.01f, 0.035f, 0.25f)
            strike(f * 5.4f, 0.02f, 0.08f) // 딩 하고 부딪히는 소리
            noteWait = (rate * beats * tune.beatSec).toInt()
            note++
            if (note >= tune.notes.size) {
                note = 0
                song = (song + 1) % SONGS.size
                noteWait += (rate * 3f).toInt() // 곡 사이 3초 쉼
            }
        }
        // 아주 작은 방 소리 (완전히 조용하지 않게)
        return voices() + pink() * 0.03f
    }

    private fun white() = rnd.nextFloat() * 2f - 1f

    private fun pink(): Float {
        val w = white()
        p0 = 0.99886f * p0 + w * 0.0555179f
        p1 = 0.99332f * p1 + w * 0.0750759f
        p2 = 0.96900f * p2 + w * 0.1538520f
        p3 = 0.86650f * p3 + w * 0.3104856f
        p4 = 0.55000f * p4 + w * 0.5329522f
        p5 = -0.7616f * p5 - w * 0.0168980f
        val out = p0 + p1 + p2 + p3 + p4 + p5 + p6 + w * 0.5362f
        p6 = w * 0.115926f
        return out * 0.11f
    }

    private fun brownNext(): Float {
        brown = (brown + 0.02f * white()) / 1.02f
        return brown * 3.5f
    }

    fun fill(out: ShortArray) {
        for (i in out.indices) {
            val s = when (type) {
                NoiseType.White -> white() * 0.5f
                NoiseType.Pink -> pink()
                NoiseType.Brown -> brownNext()
                NoiseType.Fan -> {
                    smooth += (brownNext() - smooth) * 0.35f
                    smooth * 1.3f
                }
                NoiseType.Waves -> {
                    waveT += 1f / rate
                    if (waveT > wavePeriod) {
                        waveT = 0f
                        wavePeriod = 8f + rnd.nextFloat() * 3f
                    }
                    val phase = waveT / wavePeriod
                    // 0 → 1 → 0 로 밀려왔다 빠짐 (밀려올 때 조금 빠르게)
                    val env = (0.5f - 0.5f * cos(2.0 * PI * phase).toFloat())
                    val shaped = env * env * (3f - 2f * env)
                    brownNext() * (0.25f + 0.75f * shaped) + pink() * 0.35f * shaped
                }
                NoiseType.Fireplace -> fireplace()
                NoiseType.Sleigh -> sleigh()
                NoiseType.MusicBox -> musicBox()
                NoiseType.Rain -> {
                    if (drop < 0.02f && rnd.nextFloat() < 0.0009f) drop = 0.3f + rnd.nextFloat() * 0.5f
                    val d = drop * white()
                    drop *= DROP_DECAY
                    pink() * 0.7f + d * 0.6f
                }
            }
            out[i] = (s.coerceIn(-1f, 1f) * 30_000f).toInt().toShort()
        }
    }

    companion object {
        /** 빗방울 소리가 약 4ms 만에 사라지게. */
        private val DROP_DECAY = exp(-1.0 / (22_050 * 0.004)).toFloat()

        /** 동시에 울릴 수 있는 음 수. */
        private const val VOICES = 24

        /** 장작 탁 소리: 작은 것 약 2ms, 큰 것 약 8ms. 방울 흔들림 약 25ms. */
        private val POP_FAST = exp(-1.0 / (22_050 * 0.002)).toFloat()
        private val POP_SLOW = exp(-1.0 / (22_050 * 0.008)).toFloat()
        private val SHAKE_DECAY = exp(-1.0 / (22_050 * 0.025)).toFloat()

        /** 곡: (MIDI 음 번호, 박 수) 목록 + 한 박 길이(초). 둘 다 저작권이 끝난 옛 캐럴. */
        private class Tune(val beatSec: Float, val notes: List<Pair<Int, Float>>)

        private val SILENT_NIGHT = Tune(
            0.62f,
            listOf(
                67 to 1.5f, 69 to 0.5f, 67 to 1f, 64 to 3f,
                67 to 1.5f, 69 to 0.5f, 67 to 1f, 64 to 3f,
                74 to 2f, 74 to 1f, 71 to 3f,
                72 to 2f, 72 to 1f, 67 to 3f,
                69 to 2f, 69 to 1f, 72 to 1.5f, 71 to 0.5f, 69 to 1f,
                67 to 1.5f, 69 to 0.5f, 67 to 1f, 64 to 3f,
                69 to 2f, 69 to 1f, 72 to 1.5f, 71 to 0.5f, 69 to 1f,
                67 to 1.5f, 69 to 0.5f, 67 to 1f, 64 to 3f,
                74 to 2f, 74 to 1f, 77 to 1.5f, 74 to 0.5f, 71 to 1f,
                72 to 3f, 76 to 3f,
                72 to 1.5f, 67 to 0.5f, 64 to 1f, 67 to 1.5f, 65 to 0.5f, 62 to 1f,
                60 to 6f,
            ),
        )

        private val JINGLE_BELLS = Tune(
            0.42f,
            listOf(
                64 to 1f, 64 to 1f, 64 to 2f, 64 to 1f, 64 to 1f, 64 to 2f,
                64 to 1f, 67 to 1f, 60 to 1.5f, 62 to 0.5f, 64 to 4f,
                65 to 1f, 65 to 1f, 65 to 1.5f, 65 to 0.5f, 65 to 1f, 64 to 1f, 64 to 1f, 64 to 0.5f, 64 to 0.5f,
                64 to 1f, 62 to 1f, 62 to 1f, 64 to 1f, 62 to 2f, 67 to 2f,
                64 to 1f, 64 to 1f, 64 to 2f, 64 to 1f, 64 to 1f, 64 to 2f,
                64 to 1f, 67 to 1f, 60 to 1.5f, 62 to 0.5f, 64 to 4f,
                65 to 1f, 65 to 1f, 65 to 1f, 65 to 1f, 65 to 1f, 64 to 1f, 64 to 1f, 64 to 0.5f, 64 to 0.5f,
                67 to 1f, 67 to 1f, 65 to 1f, 62 to 1f, 60 to 4f,
            ),
        )

        private val SONGS = listOf(SILENT_NIGHT, JINGLE_BELLS)
    }
}

// ─────────────────────────────── 잠들기 타이머 ───────────────────────────────

/** 잠들기 타이머 길이 (분). */
val SleepTimerMinutes = listOf(15, 30, 45, 60, 90, 120)

/** 끝나기 이만큼 전부터 소리를 서서히 줄임. */
private const val SLEEP_FADE_MS = 30_000L

/**
 * 잠들기 타이머 (앱 전체에 하나, 화면 회전에도 이어짐).
 * 정한 시간이 지나면 모든 소리를 끔: 백색 소음 정지, 음악 일시정지, 동영상·유튜브 소리 끔.
 * 끝나기 30초 전부터 백색 소음·음악·동영상 소리를 서서히 줄임 ([fade]).
 * 소리를 끈 상태([soundOff])는 새 타이머를 켜거나, 소리를 다시 켜거나, 앱을 다시 열면 풀림.
 */
object SleepTimer {
    /** 끝나는 시각 (SystemClock.elapsedRealtime 기준, null = 꺼짐). */
    var endAt by mutableStateOf<Long?>(null)
        private set

    /** 1 = 그대로, 0 = 소리 없음. 끝나기 30초 전부터 1 → 0. */
    var fade by mutableFloatStateOf(1f)
        private set

    /** 타이머가 끝나 소리를 모두 끈 상태 (동영상·유튜브 소리도 끔). */
    var soundOff by mutableStateOf(false)
        private set

    fun start(minutes: Int) {
        endAt = SystemClock.elapsedRealtime() + minutes * 60_000L
        fade = 1f
        soundOff = false
        WhiteNoise.setFade(1f)
    }

    fun cancel() {
        endAt = null
        fade = 1f
        WhiteNoise.setFade(1f)
    }

    /**
     * 지금 바로 모든 소리 끔 (뒤집으면 무음): 백색 소음 정지, 음악 일시정지·동영상·유튜브 소리 끔 ([SleepTimerEffect] 가 처리).
     * 켜져 있던 잠들기 타이머는 끝난 것으로.
     */
    fun muteNow() {
        endAt = null
        fade = 1f
        WhiteNoise.stop()
        WhiteNoise.setFade(1f)
        soundOff = true
    }

    /** 소리를 다시 켤 때 (새로 재생, 앱을 다시 열 때). */
    fun releaseSoundOff() {
        if (soundOff) soundOff = false
    }

    /** 남은 시간 (밀리초, 꺼져 있으면 null). */
    fun remainingMs(): Long? = endAt?.let { (it - SystemClock.elapsedRealtime()).coerceAtLeast(0L) }

    internal fun tick(): Boolean {
        val left = remainingMs() ?: return false
        fade = (left.toFloat() / SLEEP_FADE_MS).coerceIn(0f, 1f)
        WhiteNoise.setFade(fade)
        if (left <= 0L) {
            endAt = null
            soundOff = true
            fade = 1f
            WhiteNoise.stop()
            WhiteNoise.setFade(1f)
            return true
        }
        return false
    }
}

/**
 * 잠들기 타이머 진행 (화면 맨 바깥에 하나만 둠, 앱이 떠 있는 동안 1초마다).
 * 음악·동영상 소리를 [SleepTimer.fade] 에 맞춰 줄이고, 끝나면 음악을 멈추고 동영상 소리를 끔.
 */
@Composable
fun SleepTimerEffect(music: MusicViewModel?, video: VideoBackgroundViewModel?) {
    val endAt = SleepTimer.endAt
    LaunchedEffect(endAt) {
        if (endAt == null) return@LaunchedEffect
        while (true) {
            val ended = SleepTimer.tick()
            music?.setVolumeFactor(SleepTimer.fade)
            video?.setVolumeFactor(SleepTimer.fade)
            if (ended) {
                music?.pauseIfPlaying()
                music?.setVolumeFactor(1f)
                video?.setVolumeFactor(0f) // 다시 소리를 켜기 전까지 동영상 소리 없음
                break
            }
            delay(if ((SleepTimer.remainingMs() ?: 0L) <= SLEEP_FADE_MS) 250L else 1_000L)
        }
    }
    // 소리 끔 (타이머 끝 또는 뒤집으면 무음): 음악 일시정지, 동영상 소리 끔
    LaunchedEffect(SleepTimer.soundOff) {
        if (SleepTimer.soundOff) {
            music?.pauseIfPlaying()
            video?.setVolumeFactor(0f)
        }
    }
    // 타이머가 꺼지거나 소리 끔이 풀리면 동영상 소리를 원래대로
    LaunchedEffect(endAt, SleepTimer.soundOff) {
        if (endAt == null && !SleepTimer.soundOff) {
            music?.setVolumeFactor(1f)
            video?.setVolumeFactor(1f)
        }
    }
}

/** "23분 남음" / "끔". 1분 미만이면 "1분 미만". */
@Composable
fun sleepTimerValue(): String {
    val left = SleepTimer.remainingMs() ?: return stringResource(R.string.chime_state_off)
    val min = ((left + 59_999L) / 60_000L).toInt()
    return if (left < 60_000L) stringResource(R.string.sleep_less_than_minute) else stringResource(R.string.sleep_remaining, min)
}

/** [배경 ▾] 메뉴의 "백색 소음" 영역: 종류 9가지 (크리스마스 3가지 포함) (누르면 재생, 지금 것에 ✓) / ── / 크기 / ── / 끄기. */
@Composable
fun WhiteNoiseItems(close: () -> Unit) {
    val check: @Composable () -> Unit = { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
    NoiseType.entries.forEach { n ->
        DropdownMenuItem(
            text = { Text(stringResource(n.label), style = MaterialTheme.typography.bodyMedium) },
            trailingIcon = if (WhiteNoise.type == n) check else null,
            onClick = {
                SleepTimer.releaseSoundOff()
                WhiteNoise.play(n)
            },
        )
    }
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    MenuSectionTitle(R.string.noise_level)
    NoiseLevel.entries.forEach { l ->
        DropdownMenuItem(
            text = { Text(stringResource(l.label), style = MaterialTheme.typography.bodyMedium) },
            trailingIcon = if (WhiteNoise.level == l) check else null,
            onClick = { WhiteNoise.changeLevel(l) },
        )
    }
    if (WhiteNoise.type != null) {
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        DropdownMenuItem(
            text = { Text(stringResource(R.string.noise_stop), style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = { Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp)) },
            onClick = {
                WhiteNoise.stop()
                close()
            },
        )
    }
}

/** [배경 ▾] 메뉴의 "잠들기 타이머" 영역: 15 / 30 / 45 / 60 / 90 / 120분 / ── / 끄기 (켜져 있을 때). 고르면 메뉴 닫힘. */
@Composable
fun SleepTimerItems(close: () -> Unit) {
    MenuSectionTitle(R.string.sleep_timer_desc)
    SleepTimerMinutes.forEach { m ->
        DropdownMenuItem(
            text = { Text(stringResource(R.string.sleep_minutes, m), style = MaterialTheme.typography.bodyMedium) },
            onClick = {
                SleepTimer.start(m)
                close()
            },
        )
    }
    if (SleepTimer.endAt != null) {
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        DropdownMenuItem(
            text = { Text(stringResource(R.string.sleep_cancel), style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = { Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(18.dp)) },
            onClick = {
                SleepTimer.cancel()
                close()
            },
        )
    }
}
