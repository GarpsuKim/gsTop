package com.gskim.couplelook.ui

import android.content.Context
import android.net.Uri
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.text.SubtitleParser
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * 조각(fragmented) MP4 인데 색인(sidx)이 없는 동영상 (메신저로 받은 동영상에 흔함) 도 위치 이동이 되게 한다.
 * ExoPlayer 는 이런 파일을 "위치 이동 불가 · 길이 모름" 으로 재생 (슬라이더 0:00, 구간 반복 불가).
 * → 파일을 열 때 조각(moof) 머리만 한 번 훑어 "시각 → 파일 위치" 표를 만들어 ExoPlayer 에 넘김.
 * 다른 형식은 기본 그대로.
 */
class SeekableFragmentsExtractorsFactory(private val context: Context) : ExtractorsFactory {
    private val base = DefaultExtractorsFactory()

    override fun createExtractors(): Array<Extractor> = base.createExtractors()

    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        base.createExtractors(uri, responseHeaders).map { e ->
            if (e.underlyingImplementation is FragmentedMp4Extractor) IndexedExtractor(e) { FragmentIndex.build(context, uri) }
            else e
        }.toTypedArray()

    override fun experimentalSetTextTrackTranscodingEnabled(enabled: Boolean): ExtractorsFactory {
        base.experimentalSetTextTrackTranscodingEnabled(enabled)
        return this
    }

    override fun setSubtitleParserFactory(factory: SubtitleParser.Factory): ExtractorsFactory {
        base.setSubtitleParserFactory(factory)
        return this
    }
}

/** 원래 추출기가 "위치 이동 불가" 를 알리면 직접 만든 색인으로 바꿔 끼움. 나머지는 그대로 전달. */
private class IndexedExtractor(private val inner: Extractor, private val index: () -> SeekMap?) : Extractor {
    override fun sniff(input: ExtractorInput): Boolean = inner.sniff(input)
    override fun getSniffFailureDetails() = inner.sniffFailureDetails
    override fun init(output: ExtractorOutput) {
        inner.init(object : ExtractorOutput by output {
            override fun seekMap(seekMap: SeekMap) {
                output.seekMap(if (seekMap.isSeekable) seekMap else runCatching { index() }.getOrNull() ?: seekMap)
            }
        })
    }
    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int = inner.read(input, seekPosition)
    override fun seek(position: Long, timeUs: Long) = inner.seek(position, timeUs)
    override fun release() = inner.release()
    override fun getUnderlyingImplementation(): Extractor = inner.underlyingImplementation
}

/** 조각 시작 시각(마이크로초)과 파일 위치(moof 시작) 표. 시각 순. */
private class FragmentSeekMap(
    private val timesUs: LongArray,
    private val offsets: LongArray,
    private val durationUs: Long,
) : SeekMap {
    override fun isSeekable() = true
    override fun getDurationUs() = durationUs
    override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints {
        // timeUs 이하인 마지막 조각 (없으면 첫 조각)
        var lo = 0
        var hi = timesUs.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (timesUs[mid] <= timeUs) lo = mid else hi = mid - 1
        }
        val first = SeekPoint(timesUs[lo], offsets[lo])
        return if (timesUs[lo] >= timeUs || lo == timesUs.size - 1) SeekMap.SeekPoints(first)
        else SeekMap.SeekPoints(first, SeekPoint(timesUs[lo + 1], offsets[lo + 1]))
    }
}

/** MP4 상자(box) 머리만 읽어 조각 색인을 만든다. 실패하면 null (원래대로 위치 이동 불가). */
private object FragmentIndex {
    private class TrackInfo(var id: Int = 0, var timescale: Long = 0, var isVideo: Boolean = false)
    private class Trex(val duration: Long, val flags: Int)

    fun build(context: Context, uri: Uri): SeekMap? {
        val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return null
        pfd.use { fd ->
            FileInputStream(fd.fileDescriptor).channel.use { ch -> return scan(ch) }
        }
    }

    private fun read(ch: FileChannel, pos: Long, n: Int): ByteBuffer? {
        val b = ByteBuffer.allocate(n)
        var p = pos
        while (b.hasRemaining()) {
            val r = ch.read(b, p)
            if (r <= 0) return null
            p += r
        }
        b.flip()
        return b
    }

    /** buf 안의 [start, end) 범위의 자식 상자들: (종류, 내용 시작, 내용 끝). */
    private fun children(buf: ByteBuffer, start: Int, end: Int): List<Triple<String, Int, Int>> {
        val out = ArrayList<Triple<String, Int, Int>>()
        var p = start
        while (p + 8 <= end) {
            var size = buf.getInt(p).toLong() and 0xffffffffL
            val type = String(ByteArray(4) { buf.get(p + 4 + it) }, Charsets.ISO_8859_1)
            var hdr = 8
            if (size == 1L) { size = buf.getLong(p + 8); hdr = 16 }
            if (size == 0L) size = (end - p).toLong()
            if (size < hdr || p + size > end) break
            out += Triple(type, p + hdr, (p + size).toInt())
            p += size.toInt()
        }
        return out
    }

    private fun scan(ch: FileChannel): SeekMap? {
        val fileSize = ch.size()
        val tracks = ArrayList<TrackInfo>()
        val trex = HashMap<Int, Trex>()
        var target: TrackInfo? = null
        val times = ArrayList<Long>()
        val offsets = ArrayList<Long>()
        var endTime = 0L     // 마지막 조각 끝 (트랙 시간 단위)
        var runningTime = 0L // tfdt 가 없을 때 쓰는 누적 시각
        var pos = 0L
        while (pos + 8 <= fileSize) {
            val h = read(ch, pos, 16.coerceAtMost((fileSize - pos).toInt())) ?: break
            var size = h.getInt(0).toLong() and 0xffffffffL
            val type = String(ByteArray(4) { h.get(4 + it) }, Charsets.ISO_8859_1)
            if (size == 1L && h.limit() >= 16) size = h.getLong(8)
            if (size == 0L) size = fileSize - pos
            if (size < 8) break
            when (type) {
                "moov" -> {
                    if (size > 32L * 1024 * 1024) return null
                    val b = read(ch, pos, size.toInt()) ?: return null
                    parseMoov(b, tracks, trex)
                    target = tracks.firstOrNull { it.isVideo && it.timescale > 0 } ?: tracks.firstOrNull { it.timescale > 0 }
                }
                "moof" -> {
                    val t = target ?: return null
                    if (size > 16L * 1024 * 1024) return null
                    val b = read(ch, pos, size.toInt()) ?: return null
                    val frag = parseMoof(b, t.id, trex[t.id])
                    if (frag != null) {
                        val start = frag.first ?: runningTime
                        val sync = frag.third
                        if (sync && (times.isEmpty() || start > times.last())) {
                            times += start
                            offsets += pos
                        }
                        runningTime = start + frag.second
                        endTime = maxOf(endTime, runningTime)
                    }
                }
            }
            pos += size
        }
        val t = target ?: return null
        if (times.size < 2) return null
        val ts = t.timescale
        fun us(v: Long) = v * 1_000_000L / ts
        return FragmentSeekMap(
            LongArray(times.size) { us(times[it]) },
            offsets.toLongArray(),
            us(endTime),
        )
    }

    private fun parseMoov(b: ByteBuffer, tracks: MutableList<TrackInfo>, trex: MutableMap<Int, Trex>) {
        for ((type, s, e) in children(b, 8, b.limit())) {
            when (type) {
                "trak" -> {
                    val ti = TrackInfo()
                    for ((t2, s2, e2) in children(b, s, e)) {
                        if (t2 == "tkhd") {
                            val v = b.get(s2).toInt()
                            ti.id = b.getInt(s2 + if (v == 1) 20 else 12)
                        }
                        if (t2 == "mdia") for ((t3, s3, _) in children(b, s2, e2)) {
                            if (t3 == "mdhd") {
                                val v = b.get(s3).toInt()
                                ti.timescale = b.getInt(s3 + if (v == 1) 20 else 12).toLong() and 0xffffffffL
                            }
                            if (t3 == "hdlr") {
                                ti.isVideo = String(ByteArray(4) { b.get(s3 + 8 + it) }, Charsets.ISO_8859_1) == "vide"
                            }
                        }
                    }
                    tracks += ti
                }
                "mvex" -> for ((t2, s2, _) in children(b, s, e)) {
                    if (t2 == "trex") {
                        trex[b.getInt(s2 + 4)] = Trex(
                            duration = b.getInt(s2 + 12).toLong() and 0xffffffffL,
                            flags = b.getInt(s2 + 20),
                        )
                    }
                }
            }
        }
    }

    /**
     * 조각 하나에서 [trackId] 트랙의 (시작 시각 tfdt 또는 null, 길이, 첫 샘플이 키프레임인지).
     * 키프레임으로 시작하지 않는 조각은 색인에 넣지 않음 (그 위치에서는 화면을 바로 그릴 수 없으므로).
     */
    private fun parseMoof(b: ByteBuffer, trackId: Int, trex: Trex?): Triple<Long?, Long, Boolean>? {
        for ((type, s, e) in children(b, 8, b.limit())) {
            if (type != "traf") continue
            var id = -1
            var defDur = trex?.duration ?: 0L
            var defFlags = trex?.flags ?: 0
            var base: Long? = null
            var dur = 0L
            var firstFlags: Int? = null
            for ((t2, s2, _) in children(b, s, e)) {
                when (t2) {
                    "tfhd" -> {
                        val fl = b.getInt(s2) and 0xffffff
                        id = b.getInt(s2 + 4)
                        var p = s2 + 8
                        if (fl and 0x1 != 0) p += 8
                        if (fl and 0x2 != 0) p += 4
                        if (fl and 0x8 != 0) { defDur = b.getInt(p).toLong() and 0xffffffffL; p += 4 }
                        if (fl and 0x10 != 0) p += 4
                        if (fl and 0x20 != 0) defFlags = b.getInt(p)
                    }
                    "tfdt" -> {
                        val v = b.get(s2).toInt()
                        base = if (v == 1) b.getLong(s2 + 4) else b.getInt(s2 + 4).toLong() and 0xffffffffL
                    }
                    "trun" -> {
                        val fl = b.getInt(s2) and 0xffffff
                        val count = b.getInt(s2 + 4)
                        var p = s2 + 8
                        if (fl and 0x1 != 0) p += 4
                        var first: Int? = null
                        if (fl and 0x4 != 0) { first = b.getInt(p); p += 4 }
                        val per = listOf(0x100, 0x200, 0x400, 0x800).count { fl and it != 0 } * 4
                        for (i in 0 until count) {
                            var q = p + i * per
                            if (q + per > b.limit()) break
                            val d = if (fl and 0x100 != 0) (b.getInt(q).toLong() and 0xffffffffL).also { q += 4 } else defDur
                            if (fl and 0x200 != 0) q += 4
                            val sf = if (fl and 0x400 != 0) b.getInt(q) else null
                            if (i == 0 && firstFlags == null) firstFlags = first ?: sf ?: defFlags
                            dur += d
                        }
                    }
                }
            }
            if (id != trackId) continue
            // sample_is_non_sync_sample 비트 (0x10000) 가 꺼져 있으면 키프레임
            val sync = (firstFlags ?: defFlags) and 0x10000 == 0
            return Triple(base, dur, sync)
        }
        return null
    }
}
