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
package com.android.gpstest.library.egnos

/**
 * Decodes the SBAS messages the phone itself delivers (GnssNavigationMessage.TYPE_SBS, Android 11
 * and newer), so EGNOS can be shown without an EDAS login on phones that deliver them.
 *
 * Android delivers each message as its 250 bits in 32 bytes, MSB first, with the last 6 bits
 * unused (GnssNavigationMessage.getData()): the same message EDAS delivers as hex, so the same
 * decoder ([EgnosAccumulator]) is used.
 *
 * A phone can receive several EGNOS GEOs at once, and they don't all broadcast the same: a GEO in
 * test broadcasts Message Type 0 ("don't use"), e.g. PRN 123 since 2025. So each GEO gets its own
 * accumulator, and the data shown comes from one operational GEO ([state]). Messages of other
 * SBAS systems (e.g. WAAS) are counted per PRN as well, but never chosen as the EGNOS source.
 *
 * Not thread safe: called from one thread (the main thread, where Android delivers the messages).
 * Pure Kotlin apart from the times passed in, so it's covered by unit tests (PhoneSbasDecoderTest).
 */
class PhoneSbasDecoder {

    private class Geo {
        val accumulator = EgnosAccumulator()
        var messages = 0L
        var crcErrors = 0L

        /** SystemClock.elapsedRealtime() of the newest message */
        var lastElapsedMillis = 0L
    }

    private val geos = HashMap<Int, Geo>()

    /**
     * Adds one message from the phone: [data] as GnssNavigationMessage.getData() gives it, from
     * the GEO with [prn] (GnssNavigationMessage.getSvid()), received at [gpsSeconds] (GPS time,
     * for the timeouts of the corrections) and [elapsedMillis] (SystemClock.elapsedRealtime(), for
     * the age shown).
     */
    fun add(prn: Int, data: ByteArray?, gpsSeconds: Long, elapsedMillis: Long) {
        val geo = geos.getOrPut(prn) { Geo() }
        geo.lastElapsedMillis = elapsedMillis
        val message = fromAndroid(data)
        if (message == null) {
            // Too short to be an SBAS message
            geo.crcErrors++
            geo.accumulator.addCorrupted()
            return
        }
        if (geo.accumulator.add(message, gpsSeconds) == null) {
            geo.crcErrors++
        } else {
            geo.messages++
        }
    }

    /**
     * What has been received, with the EGNOS data of one GEO: the operational one (no Message
     * Type 0 in the last minute) that sent last, or else the one that sent last. Only GEOs heard
     * from in the last [STALE_MILLIS] count for that choice, so the data doesn't stick to a GEO
     * that went out of view.
     */
    fun state(nowElapsedMillis: Long): PhoneEgnos {
        val summaries = geos.mapValues { (prn, geo) ->
            PhoneGeo(
                prn = prn,
                messages = geo.messages,
                crcErrors = geo.crcErrors,
                dontUse = geo.accumulator.snapshot().dontUse,
                lastElapsedMillis = geo.lastElapsedMillis
            )
        }
        val candidates = summaries.values.filter {
            EgnosSatellites.isEgnos(it.prn) && it.messages > 0 &&
                    nowElapsedMillis - it.lastElapsedMillis <= STALE_MILLIS
        }
        val source = candidates
            .sortedWith(compareBy<PhoneGeo> { it.dontUse }.thenByDescending { it.lastElapsedMillis })
            .firstOrNull()
        return PhoneEgnos(
            geos = summaries,
            sourcePrn = source?.prn,
            snapshot = source?.let { geos[it.prn]?.accumulator?.snapshot() },
            lastElapsedMillis = source?.lastElapsedMillis
        )
    }

    companion object {
        /** No message from a GEO for this long: it no longer counts as a source */
        const val STALE_MILLIS = 30_000L

        /**
         * A message as Android delivers it: 250 bits in at least 32 bytes, MSB first. The 6
         * unused bits at the end are cleared, as Android doesn't say what they contain. Null if
         * there are fewer than 32 bytes.
         */
        fun fromAndroid(data: ByteArray?): SbasMessage? {
            if (data == null || data.size < 32) return null
            val bits = data.copyOf(32)
            // Keep bits 0-249, clear 250-255: the top 2 bits of byte 31 stay
            bits[31] = (bits[31].toInt() and 0xC0).toByte()
            return SbasMessage.fromBits(bits)
        }
    }
}

/** One SBAS GEO the phone delivered messages from */
data class PhoneGeo(
    val prn: Int,
    /** Messages with a correct CRC */
    val messages: Long,
    /** Messages with a wrong CRC or too short */
    val crcErrors: Long,
    /** It broadcast Message Type 0 in the last minute, e.g. a GEO in test */
    val dontUse: Boolean,
    /** SystemClock.elapsedRealtime() of its newest message */
    val lastElapsedMillis: Long
)

/** EGNOS as received by the phone itself, see [PhoneSbasDecoder.state] */
data class PhoneEgnos(
    /** Every SBAS GEO the phone delivered messages from, by PRN */
    val geos: Map<Int, PhoneGeo> = emptyMap(),
    /** The EGNOS GEO whose data [snapshot] holds, or null if there is none */
    val sourcePrn: Int? = null,
    /** The decoded EGNOS data of [sourcePrn] */
    val snapshot: EgnosSnapshot? = null,
    /** SystemClock.elapsedRealtime() of the newest message of [sourcePrn] */
    val lastElapsedMillis: Long? = null
)
