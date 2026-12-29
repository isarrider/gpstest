/*
 * Copyright (C) 2026 The GPSTest contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.gpstest.library.orbit

import com.android.gpstest.library.osnma.Bits
import com.android.gpstest.library.osnma.Gst
import kotlin.math.PI
import kotlin.math.pow

/** A complete orbit data set, and the time of the week at which its last part was received */
class ReceivedOrbit(val orbit: OrbitData, val tow: Double)

/** Reads scaled numbers from navigation messages */
private class Fields(private val data: ByteArray) {

    fun unsigned(at: Int, length: Int): Long = Bits.read(data, at, length)

    fun signed(at: Int, length: Int): Long = signExtend(unsigned(at, length), length)

    /** Unsigned value times 2^[exp] */
    fun u(at: Int, length: Int, exp: Int): Double = unsigned(at, length) * 2.0.pow(exp)

    /** Signed value times 2^[exp] */
    fun s(at: Int, length: Int, exp: Int): Double = signed(at, length) * 2.0.pow(exp)

    /** Two's complement value in half circles times 2^[exp], as radians */
    fun angle(at: Int, length: Int, exp: Int): Double = s(at, length, exp) * PI
}

private fun signExtend(value: Long, length: Int): Long = value shl (64 - length) shr (64 - length)

/**
 * Galileo I/NAV: the orbit data is spread over word types 1 to 4, which belong together if they
 * have the same issue of data (OS SIS ICD section 4.3.5).
 */
class GalileoOrbitReader {

    private val words = HashMap<Int, Array<ByteArray?>>()

    /**
     * Reads one 128-bit I/NAV [word] of satellite [svid] in the page starting at [gst].
     *
     * @return the data set if this word completes it or confirms a complete one, or null
     */
    fun feed(svid: Int, gst: Gst, word: ByteArray): ReceivedOrbit? {
        val type = Bits.readInt(word, 0, 6)
        if (type !in 1..4) return null
        val issue = Bits.readInt(word, 6, 10)
        val set = words.getOrPut(svid) { arrayOfNulls(4) }
        // Words of another data set can't be combined with this one
        for (k in 0 until 4) {
            val w = set[k]
            if (w != null && Bits.readInt(w, 6, 10) != issue) set[k] = null
        }
        set[type - 1] = word.copyOf()
        if (set.any { it == null }) return null
        val ced = ByteArray((CED_BITS + 7) / 8)
        Bits.copy(set[0]!!, 6, ced, 0, 120)
        Bits.copy(set[1]!!, 6, ced, 120, 120)
        Bits.copy(set[2]!!, 6, ced, 240, 122)
        Bits.copy(set[3]!!, 6, ced, 362, 120)
        return ReceivedOrbit(fromCed(svid, ced) ?: return null, gst.tow.toDouble())
    }

    companion object {
        private const val CED_BITS = 549

        /**
         * Decodes the 549 bits OSNMA authenticates (ADKD 0): word types 1 to 5 without their
         * type numbers (OSNMA SIS ICD, Table 14). Null if they don't belong together.
         */
        fun fromCed(svid: Int, ced: ByteArray): OrbitData? {
            val f = Fields(ced)
            val issue = f.unsigned(0, 10).toInt()
            if (listOf(120, 240, 362).any { f.unsigned(it, 10).toInt() != issue }) return null
            // Word type 4 carries the satellite's own number
            if (f.unsigned(372, 6).toInt() != svid) return null
            return OrbitData(
                system = OrbitSystem.GALILEO,
                svid = svid,
                issue = issue,
                // Word type 5: E1-B signal health and data validity
                healthy = f.unsigned(545, 2) == 0L && f.unsigned(548, 1) == 0L,
                toe = f.unsigned(10, 14) * 60.0,
                m0 = f.angle(24, 32, -31),
                e = f.u(56, 32, -33),
                sqrtA = f.u(88, 32, -19),
                omega0 = f.angle(130, 32, -31),
                i0 = f.angle(162, 32, -31),
                omega = f.angle(194, 32, -31),
                iDot = f.angle(226, 14, -43),
                omegaDot = f.angle(250, 24, -43),
                deltaN = f.angle(274, 16, -43),
                cuc = f.s(290, 16, -29),
                cus = f.s(306, 16, -29),
                crc = f.s(322, 16, -5),
                crs = f.s(338, 16, -5),
                cic = f.s(378, 16, -29),
                cis = f.s(394, 16, -29),
                toc = f.unsigned(410, 14) * 60.0,
                af0 = f.s(424, 31, -34),
                af1 = f.s(455, 21, -46),
                af2 = f.s(476, 6, -59),
                // I/NAV clocks refer to E1 and E5b together: BGD(E1,E5b) corrects E1 alone
                groupDelay = f.s(533, 10, -32)
            )
        }
    }
}

/**
 * GPS L1 C/A (LNAV): subframes 1 to 3 (IS-GPS-200 section 20.3). Android delivers a subframe as
 * 10 words of 30 bits, each in the last 30 bits of 4 bytes.
 */
class GpsOrbitReader {

    private class Parts {
        val data = arrayOfNulls<ByteArray>(3)
    }

    private val satellites = HashMap<Int, Parts>()

    fun feed(svid: Int, message: ByteArray): ReceivedOrbit? {
        val bits = checkedData(message) ?: return null
        if (Bits.readInt(bits, 0, 8) != PREAMBLE) return null
        val subframe = Bits.readInt(bits, 43, 3)
        if (subframe !in 1..3) return null
        // The time in a subframe is that of the start of the next one, in units of 6 s
        val tow = Bits.readInt(bits, 24, 17) * 6.0
        val parts = satellites.getOrPut(svid) { Parts() }
        parts.data[subframe - 1] = bits
        val f1 = Fields(parts.data[0] ?: return null)
        val f2 = Fields(parts.data[1] ?: return null)
        val f3 = Fields(parts.data[2] ?: return null)
        val issue = f2.unsigned(48, 8).toInt()
        if (f3.unsigned(216, 8).toInt() != issue || f1.unsigned(168, 8).toInt() != issue) return null
        return ReceivedOrbit(
            OrbitData(
                system = OrbitSystem.GPS,
                svid = svid,
                issue = issue,
                healthy = f1.unsigned(64, 6) == 0L,
                groupDelay = f1.s(160, 8, -31),
                toc = f1.unsigned(176, 16) * 16.0,
                af2 = f1.s(192, 8, -55),
                af1 = f1.s(200, 16, -43),
                af0 = f1.s(216, 22, -31),
                crs = f2.s(56, 16, -5),
                deltaN = f2.angle(72, 16, -43),
                m0 = f2.angle(88, 32, -31),
                cuc = f2.s(120, 16, -29),
                e = f2.u(136, 32, -33),
                cus = f2.s(168, 16, -29),
                sqrtA = f2.u(184, 32, -19),
                toe = f2.unsigned(216, 16) * 16.0,
                cic = f3.s(48, 16, -29),
                omega0 = f3.angle(64, 32, -31),
                cis = f3.s(96, 16, -29),
                i0 = f3.angle(112, 32, -31),
                crc = f3.s(144, 16, -5),
                omega = f3.angle(160, 32, -31),
                omegaDot = f3.angle(192, 24, -43),
                iDot = f3.angle(224, 14, -43)
            ),
            tow
        )
    }

    /**
     * The satellite inverts the 24 data bits of a word if the previous word ended with a 1.
     * Phones differ in what they make of that; seen in recorded logs:
     */
    internal enum class WordFormat {
        /** As sent (Pixel 10 Pro XL) */
        AS_SENT,
        /** Data bits turned back, parity bits as sent (Pixel 11 Pro) */
        DATA_RESTORED,
        /** The whole word turned over together with its parity bits (Pixel 8 Pro) */
        WORD_INVERTED
    }

    companion object {
        private const val PREAMBLE = 0x8B

        // Data bits each parity bit covers, incl. the last two bits of the previous word
        private val PARITY_MASKS = intArrayOf(
            0xBB1F3480.toInt(), 0x5D8F9A40, 0xAEC7CD00.toInt(), 0x5763E680, 0x6BB1F340,
            0x8B7A89C0.toInt()
        )

        /** The 240 data bits without the parity, or null if the parity is wrong in any format */
        internal fun checkedData(message: ByteArray): ByteArray? {
            if (message.size < 40) return null
            return WordFormat.entries.firstNotNullOfOrNull { checkedData(message, it) }
        }

        internal fun checkedData(message: ByteArray, format: WordFormat): ByteArray? {
            val out = ByteArray(30)
            // Last two bits of the previous word, which the parity of a word includes
            var previous = 0
            for (w in 0 until 10) {
                val raw = Bits.readInt(message, w * 32 + 2, 30)
                var word = (previous shl 30) or raw
                if (format == WordFormat.AS_SENT && previous and 1 == 1) word = word xor 0x3FFFFFC0
                var parity = 0
                for (mask in PARITY_MASKS) {
                    parity = (parity shl 1) or (Integer.bitCount(word and mask) and 1)
                }
                // Some phones deliver the first word of some satellites with a wrong parity. It
                // carries no orbit data, and its fixed preamble is checked by the caller
                if (w > 0 && parity != raw and 0x3F) return null
                Bits.write(out, w * 24, 24, ((word ushr 6) and 0xFFFFFF).toLong())
                previous = if (format == WordFormat.WORD_INVERTED) {
                    // What the next word needs is only whether the last two bits differ, which stays
                    // the same when a word is inverted
                    ((raw ushr 1) xor raw and 1) shl 1
                } else {
                    raw and 3
                }
            }
            return out
        }
    }
}

/**
 * BeiDou D1 message (MEO and IGSO satellites): subframes 1 to 3 (BDS-SIS-ICD-B1I section 5.2).
 * Android delivers it like GPS, as 10 words of 30 bits. Each word ends with 8 parity bits (the
 * first one with 4), so the fields are split where a word ends.
 */
class BeidouOrbitReader {

    private val satellites = HashMap<Int, Array<ByteArray?>>()

    fun feed(svid: Int, message: ByteArray): ReceivedOrbit? {
        val bits = checkedData(message) ?: return null
        if (Bits.readInt(bits, 0, 11) != PREAMBLE) return null
        val subframe = Bits.readInt(bits, 15, 3)
        if (subframe !in 1..3) return null
        val tow = joined(bits, 18, 8, 30, 12)
        val parts = satellites.getOrPut(svid) { arrayOfNulls(3) }
        parts[subframe - 1] = bits
        // The three subframes are sent one after the other, 6 s apart. Only those of the same
        // frame are combined: D1 data has no common issue number in all three
        for (k in 0 until 3) {
            val other = parts[k] ?: return null
            if (joined(other, 18, 8, 30, 12) - tow != (k + 1 - subframe) * 6L) return null
        }
        val a = parts[0]!!
        val b = parts[1]!!
        val c = parts[2]!!
        fun s(d: ByteArray, p1: Int, l1: Int, p2: Int, l2: Int, exp: Int) =
            signExtend(joined(d, p1, l1, p2, l2), l1 + l2) * 2.0.pow(exp)
        return ReceivedOrbit(
            OrbitData(
                system = OrbitSystem.BEIDOU,
                svid = svid,
                issue = Bits.readInt(a, 287, 5),
                healthy = Bits.readInt(a, 42, 1) == 0,
                toc = joined(a, 73, 9, 90, 8) * 8.0,
                groupDelay = signExtend(Bits.read(a, 98, 10), 10) * 1e-10,
                af2 = signExtend(Bits.read(a, 214, 11), 11) * 2.0.pow(-66),
                af0 = s(a, 225, 7, 240, 17, -33),
                af1 = s(a, 257, 5, 270, 17, -50),
                deltaN = s(b, 42, 10, 60, 6, -43) * PI,
                cuc = s(b, 66, 16, 90, 2, -31),
                m0 = s(b, 92, 20, 120, 12, -31) * PI,
                e = joined(b, 132, 10, 150, 22) * 2.0.pow(-33),
                cus = signExtend(Bits.read(b, 180, 18), 18) * 2.0.pow(-31),
                crc = s(b, 198, 4, 210, 14, -6),
                crs = s(b, 224, 8, 240, 10, -6),
                sqrtA = joined(b, 250, 12, 270, 20) * 2.0.pow(-19),
                toe = ((Bits.read(b, 290, 2) shl 15) or joined(c, 42, 10, 60, 5)) * 8.0,
                i0 = s(c, 65, 17, 90, 15, -31) * PI,
                cic = s(c, 105, 7, 120, 11, -31),
                omegaDot = s(c, 131, 11, 150, 13, -43) * PI,
                cis = s(c, 163, 9, 180, 9, -31),
                iDot = s(c, 189, 13, 210, 1, -43) * PI,
                omega0 = s(c, 211, 21, 240, 11, -31) * PI,
                omega = s(c, 251, 11, 270, 21, -31) * PI
            ),
            tow.toDouble()
        )
    }

    companion object {
        private const val PREAMBLE = 0b11100010010

        /** Two pieces of a field as one number */
        private fun joined(data: ByteArray, p1: Int, l1: Int, p2: Int, l2: Int): Long =
            (Bits.read(data, p1, l1) shl l2) or Bits.read(data, p2, l2)

        /** The 300 bits of the subframe, or null if a word fails its BCH(15,11) check */
        internal fun checkedData(message: ByteArray): ByteArray? {
            if (message.size < 40) return null
            val out = ByteArray(38)
            for (w in 0 until 10) {
                val word = Bits.readInt(message, w * 32 + 2, 30)
                val ok = if (w == 0) {
                    // Only the second half of the first word is protected
                    bchOk(word and 0x7FFF)
                } else {
                    // Two codes: 11 + 11 data bits, then 4 + 4 parity bits
                    bchOk(((word ushr 19) shl 4) or ((word ushr 4) and 0xF)) &&
                        bchOk((((word ushr 8) and 0x7FF) shl 4) or (word and 0xF))
                }
                if (!ok) return null
                Bits.write(out, w * 30, 30, word.toLong())
            }
            return out
        }

        /** Whether the 15 bits are divisible by x^4 + x + 1 */
        private fun bchOk(code: Int): Boolean {
            var rest = code
            for (bit in 14 downTo 4) {
                if (rest and (1 shl bit) != 0) rest = rest xor (0b10011 shl (bit - 4))
            }
            return rest == 0
        }
    }
}
