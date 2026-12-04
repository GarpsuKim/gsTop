package com.example.clock.auto

import android.nfc.Tag
import android.nfc.tech.IsoDep
import android.nfc.tech.NfcA
import android.util.Log

/*
 * 신용카드·체크카드·교통카드 칩 읽기 ([💳 USIM ▾]).
 *
 * 카드의 NFC 고유 번호는 대개 읽을 때마다 바뀌는 임의 번호라 (같은 카드인지 알 수 없음),
 * 카드 결제 표준(EMV)대로 카드 안의 결제 앱을 골라 카드 번호(PAN)를 읽는다.
 *  1) 결제 앱 목록 고르기 (PPSE "2PAY.SYS.DDF01") → 결제 앱 ID (AID). 없으면 잘 알려진 AID 를 차례로 시도.
 *  2) 결제 앱 고르기 → (카드가 원하면) 처리 시작 (GPO) → 기록 읽기 (READ RECORD) 에서 카드 번호 (태그 5A 또는 57).
 * 결제는 하지 않는다 (금액·서명·PIN 없이 공개된 기록만 읽음).
 * 카드 번호 자체는 저장하지 않고, 같은 카드인지 알아볼 값 (번호 + 설치마다 다른 비밀값의 해시, NfcChip.cardScan) 과 끝 4자리만 쓴다.
 * 결제 앱이 없는 카드 (출입카드·학생증·일부 교통카드, MIFARE Classic 등) 는 NFC 고유 번호가 고정이면 그 번호로 알아본다.
 */

/** 읽은 카드: [pan] = 카드 번호 (저장하지 않음, 해시용), [uid] = 고정 NFC 번호 (결제 앱이 없을 때), [brand] = "VISA" 등. */
class CardRead(val pan: String?, val uid: String?, val brand: String?) {
    val last4: String? get() = pan?.takeLast(4)
}

object CardReader {
    private const val TAG = "CardReader"

    /** 잘 알려진 결제 앱 ID → 이름 (PPSE 가 없는 카드용 + 이름 표시). */
    private val KNOWN_AIDS = linkedMapOf(
        "A0000000031010" to "VISA",
        "A0000000032010" to "VISA",
        "A0000000041010" to "Mastercard",
        "A0000000043060" to "Maestro",
        "A00000002501" to "AMEX",
        "A0000000651010" to "JCB",
        "A000000333010101" to "UnionPay",
        "A000000333010102" to "UnionPay",
        "A000000333010103" to "UnionPay",
        "D4100000011010" to "국내 카드",
        "D4100000012010" to "국내 카드",
        "A0000001523010" to "Discover",
    )

    /** 카드에 명령(APDU)을 보내고 응답(상태 바이트 포함)을 받는 통로. */
    private fun interface Link {
        fun send(apdu: ByteArray): ByteArray
    }

    /** 카드를 읽음 (시간이 걸리므로 화면 밖 스레드에서). 카드가 아니거나 못 읽으면 null. */
    fun read(tag: Tag): CardRead? {
        val uid = tag.id?.takeIf { it.isNotEmpty() }
        // 4바이트 NFC 번호가 08 로 시작하면 읽을 때마다 바뀌는 임의 번호 (카드를 알아보는 데 못 씀)
        val fixedUid = uid?.takeUnless { it.size == 4 && it[0] == 0x08.toByte() }?.hex()
        val viaIso = IsoDep.get(tag)?.let { iso ->
            runCatching {
                iso.connect()
                iso.timeout = 3000
                try { readCard(Link { iso.transceive(it) }) } finally { runCatching { iso.close() } }
            }.onFailure { Log.w(TAG, "IsoDep read failed: ${it.message}") }.getOrNull()
        }
        if (viaIso != null) return viaIso
        // 국내 카드는 교통용 MIFARE Classic 방식이 함께 들어 있어, 폰 (NXP NFC 칩) 이 그 방식으로만 알려 주고
        // IsoDep 을 주지 않는 일이 있음 → NfcA 로 직접 결제 칩 통신 (ISO-DEP: RATS + I-블록) 을 열어 봄
        val viaNfcA = NfcA.get(tag)?.let { a ->
            runCatching {
                a.connect()
                a.timeout = 3000
                try { IsoDepOverNfcA(a).open()?.let { readCard(Link(it::send)) } } finally { runCatching { a.close() } }
            }.onFailure { Log.w(TAG, "NfcA read failed: ${it.message}") }.getOrNull()
        }
        if (viaNfcA != null) return viaNfcA
        // 결제 칩이 없는 카드 (출입카드·학생증 같은 MIFARE Classic 등): 고정 NFC 번호로 알아봄
        return fixedUid?.let { CardRead(null, it, null) }
    }

    /** 결제 앱을 골라 카드 번호를 읽음 (못 읽으면 null). */
    private fun readCard(link: Link): CardRead? {
        val aids = ppseAids(link).ifEmpty { KNOWN_AIDS.keys.toList() }
        for (aid in aids) {
            val fci = transceive(link, selectApdu(aid.unhex())) ?: continue
            val brand = KNOWN_AIDS[aid] ?: findTag(fci, 0x50)?.let { String(it, Charsets.US_ASCII).trim() }
            val pan = panFrom(fci) ?: readPan(link, fci)
            if (pan != null) return CardRead(pan, null, brand)
        }
        Log.i(TAG, "no PAN (aids=${aids.size})")
        return null
    }

    /**
     * NfcA 원시 통신 위에 ISO 14443-4 (ISO-DEP) 를 직접 얹음: RATS 로 결제 칩을 깨우고, I-블록 (번호 0/1 번갈아) 으로
     * 명령을 보내고, 카드의 시간 연장 요청 (S(WTX)) · 응답 나눠 보내기 (체이닝) 를 처리. CRC 는 NfcA 가 붙여 줌.
     */
    private class IsoDepOverNfcA(private val a: NfcA) {
        private var block = 0

        /** RATS 에 응답(ATS)하면 this, 결제 칩이 없으면 null. */
        fun open(): IsoDepOverNfcA? {
            val ats = runCatching { a.transceive(byteArrayOf(0xE0.toByte(), 0x80.toByte())) }.getOrNull()
            Log.i(TAG, "RATS → ${ats?.hex() ?: "응답 없음"} (sak=${"%02X".format(a.sak)})")
            return if (ats != null && ats.isNotEmpty()) this else null
        }

        fun send(apdu: ByteArray): ByteArray {
            var r = a.transceive(byteArrayOf((0x02 or block).toByte()) + apdu)
            block = block xor 1
            var out = ByteArray(0)
            repeat(64) {
                if (r.isEmpty()) throw java.io.IOException("빈 응답")
                val pcb = r[0].toInt() and 0xFF
                when {
                    pcb and 0xF7 == 0xF2 -> // S(WTX): 같은 값으로 응답
                        r = a.transceive(byteArrayOf(pcb.toByte(), r[1]))
                    pcb and 0xE2 == 0x02 -> { // I-블록
                        out += r.copyOfRange(1, r.size)
                        if (pcb and 0x10 == 0) return out
                        // 카드가 나눠 보내는 중 → R(ACK) 로 다음 조각 요청
                        r = a.transceive(byteArrayOf((0xA2 or block).toByte()))
                        block = block xor 1
                    }
                    else -> throw java.io.IOException("알 수 없는 블록 ${"%02X".format(pcb)}")
                }
            }
            throw java.io.IOException("응답이 너무 김")
        }
    }

    /** PPSE 로 결제 앱 ID 목록 (우선순위 순서). */
    private fun ppseAids(iso: Link): List<String> {
        val r = transceive(iso, selectApdu("2PAY.SYS.DDF01".toByteArray())) ?: return emptyList()
        return findAll(r, 0x4F).map { it.hex() }.distinct()
    }

    /** 처리 시작 (GPO) → 기록 읽기에서 카드 번호. */
    private fun readPan(iso: Link, fci: ByteArray): String? {
        // PDOL: 카드가 달라는 값들의 길이만큼 0 으로 채워 보냄 (공개 기록을 읽는 데는 충분)
        val pdolLen = findTag(fci, 0x9F38)?.let { dolLength(it) } ?: 0
        val gpoData = byteArrayOf(0x83.toByte(), pdolLen.toByte()) + ByteArray(pdolLen)
        val gpo = transceive(iso, byteArrayOf(0x80.toByte(), 0xA8.toByte(), 0, 0, gpoData.size.toByte()) + gpoData + byteArrayOf(0))
        if (gpo != null) {
            panFrom(gpo)?.let { return it }
            val afl = findTag(gpo, 0x94) ?: findTag(gpo, 0x80)?.takeIf { it.size > 2 }?.copyOfRange(2, findTag(gpo, 0x80)!!.size)
            if (afl != null && afl.size % 4 == 0) {
                for (i in afl.indices step 4) {
                    val sfi = (afl[i].toInt() and 0xFF) shr 3
                    val first = afl[i + 1].toInt() and 0xFF
                    val last = afl[i + 2].toInt() and 0xFF
                    for (rec in first..last) readRecord(iso, sfi, rec)?.let { r -> panFrom(r)?.let { return it } }
                }
            }
        }
        // 기록 위치를 모르면 흔한 자리를 직접 찾아봄
        for (sfi in 1..4) for (rec in 1..4) readRecord(iso, sfi, rec)?.let { r -> panFrom(r)?.let { return it } }
        return null
    }

    private fun readRecord(iso: Link, sfi: Int, rec: Int): ByteArray? =
        transceive(iso, byteArrayOf(0, 0xB2.toByte(), rec.toByte(), ((sfi shl 3) or 4).toByte(), 0))

    /** 응답에서 카드 번호: 5A (번호) 또는 57 (자기띠 2트랙과 같은 값, D 앞까지). */
    private fun panFrom(data: ByteArray): String? {
        findTag(data, 0x5A)?.hex()?.trimEnd('F')?.takeIf { it.length in 12..19 }?.let { return it }
        findTag(data, 0x57)?.hex()?.substringBefore('D')?.takeIf { it.length in 12..19 }?.let { return it }
        return null
    }

    private fun selectApdu(aid: ByteArray) =
        byteArrayOf(0, 0xA4.toByte(), 4, 0, aid.size.toByte()) + aid + byteArrayOf(0)

    /** 명령을 보내고, 성공(90 00)이면 응답 본문. 61 xx 면 나머지를 받아 옴. */
    private fun transceive(iso: Link, apdu: ByteArray): ByteArray? {
        var r = runCatching { iso.send(apdu) }.getOrNull() ?: return null
        if (r.size >= 2 && r[r.size - 2] == 0x6C.toByte()) {
            // 길이가 틀렸음 → 카드가 알려 준 길이로 다시
            r = runCatching { iso.send(apdu.copyOf().also { it[it.size - 1] = r[r.size - 1] }) }.getOrNull() ?: return null
        }
        var body = r.copyOfRange(0, (r.size - 2).coerceAtLeast(0))
        while (r.size >= 2 && r[r.size - 2] == 0x61.toByte()) {
            r = runCatching { iso.send(byteArrayOf(0, 0xC0.toByte(), 0, 0, r[r.size - 1])) }.getOrNull() ?: return null
            body += r.copyOfRange(0, (r.size - 2).coerceAtLeast(0))
        }
        val ok = r.size >= 2 && r[r.size - 2] == 0x90.toByte() && r[r.size - 1] == 0.toByte()
        return if (ok) body else null
    }

    // ── BER-TLV (카드 응답 형식) ──
    private class Tlv(val tag: Int, val value: ByteArray, val constructed: Boolean)

    private fun parse(data: ByteArray): List<Tlv> {
        val out = ArrayList<Tlv>()
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            if (b0 == 0x00 || b0 == 0xFF) { i++; continue } // 채움 바이트
            var tag = b0
            i++
            if (b0 and 0x1F == 0x1F) {
                while (i < data.size) {
                    val b = data[i].toInt() and 0xFF
                    tag = (tag shl 8) or b
                    i++
                    if (b and 0x80 == 0) break
                }
            }
            if (i >= data.size) break
            var len = data[i].toInt() and 0xFF
            i++
            if (len and 0x80 != 0) {
                val n = len and 0x7F
                if (n == 0 || n > 3 || i + n > data.size) break
                len = 0
                repeat(n) { len = (len shl 8) or (data[i].toInt() and 0xFF); i++ }
            }
            if (i + len > data.size) break
            out += Tlv(tag, data.copyOfRange(i, i + len), b0 and 0x20 != 0)
            i += len
        }
        return out
    }

    private fun findAll(data: ByteArray, tag: Int): List<ByteArray> {
        val out = ArrayList<ByteArray>()
        fun walk(d: ByteArray, depth: Int) {
            if (depth > 8) return
            for (t in parse(d)) {
                if (t.tag == tag) out += t.value
                if (t.constructed) walk(t.value, depth + 1)
            }
        }
        walk(data, 0)
        return out
    }

    private fun findTag(data: ByteArray, tag: Int): ByteArray? = findAll(data, tag).firstOrNull()

    /** DOL (태그·길이 목록) 의 길이 합. */
    private fun dolLength(dol: ByteArray): Int {
        var i = 0
        var total = 0
        while (i < dol.size) {
            val b0 = dol[i].toInt() and 0xFF
            i++
            if (b0 and 0x1F == 0x1F) {
                while (i < dol.size && dol[i].toInt() and 0x80 != 0) i++
                i++
            }
            if (i >= dol.size) break
            total += dol[i].toInt() and 0xFF
            i++
        }
        return total.coerceAtMost(250)
    }
}

internal fun ByteArray.hex(): String = joinToString("") { "%02X".format(it) }

private fun String.unhex(): ByteArray = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
