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
 * and newer), so SBAS data (corrections, integrity, ionosphere) can be shown without any login on
 * phones that deliver them.
 *
 * Android delivers each message as its 250 bits in 32 bytes, MSB first, with the last 6 bits
 * unused (GnssNavigationMessage.getData()). All SBAS systems (EGNOS, WAAS, MSAS, ...) use the same
 * message format (RTCA DO-229), the same EDAS delivers for EGNOS as hex, so the same decoder
 * ([EgnosAccumulator]) is used for all.
 *
 * A phone can receive several GEOs at once, of one or more systems, and they don't all broadcast
 * the same: a GEO in test broadcasts Message Type 0 ("don't use"), e.g. EGNOS PRN 123 since 2025.
 * So each GEO gets its own accumulator, and the data shown comes from one GEO, chosen by
 * [chooseSource].
 *
 * Mask cache: a GEO sends its PRN mask and ionospheric grid masks only every minute or two, and
 * no correction can be decoded before them, so after an app start the SBAS card stays empty for
 * that long. The newest of these messages per GEO are offered for storing ([cacheEntries],
 * [cacheVersion]) and given back on the next start ([setCache]); when a GEO sends its first
 * message, its cached masks of the last [CACHE_MAX_AGE_SECONDS] are applied
 * (EgnosAccumulator.restore). The corrections themselves aren't cached: they expire in seconds.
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

    // Cached mask messages of an earlier app start, by PRN, until the GEO sends its first message
    private val pendingCache = HashMap<Int, List<CachedSbasMessage>>()

    /**
     * Goes up whenever a GEO sent a message worth caching, so the caller knows when to store
     * [cacheEntries] again
     */
    var cacheVersion = 0L
        private set

    /** The cached mask messages of an earlier app start (see the class comment) */
    fun setCache(entries: List<CachedSbasMessage>) {
        pendingCache.clear()
        pendingCache.putAll(entries.groupBy { it.prn })
    }

    /**
     * The mask messages worth caching: the newest per kind and GEO, from this session or still
     * from the cache of an earlier one
     */
    fun cacheEntries(): List<CachedSbasMessage> {
        val live = geos.flatMap { (prn, geo) ->
            geo.accumulator.cacheable().map { (message, time) ->
                CachedSbasMessage(prn, time, message.toHex())
            }
        }
        // Cache entries of GEOs that didn't send yet this session are kept
        return live + pendingCache.filterKeys { it !in geos }.values.flatten()
    }

    /**
     * Adds one message from the phone: [data] as GnssNavigationMessage.getData() gives it, from
     * the GEO with [prn] (GnssNavigationMessage.getSvid()), received at [gpsSeconds] (GPS time,
     * for the timeouts of the corrections) and [elapsedMillis] (SystemClock.elapsedRealtime(), for
     * the age shown).
     */
    fun add(prn: Int, data: ByteArray?, gpsSeconds: Long, elapsedMillis: Long) {
        val geo = geos.getOrPut(prn) {
            Geo().also { new ->
                // First message of this GEO: apply its cached masks, if they're recent enough
                pendingCache.remove(prn)?.forEach { cached ->
                    if (gpsSeconds - cached.gpsSeconds in 0..CACHE_MAX_AGE_SECONDS) {
                        cached.message()?.let { new.accumulator.restore(it, cached.gpsSeconds) }
                    }
                }
            }
        }
        geo.lastElapsedMillis = elapsedMillis
        val message = fromAndroid(data)
        if (message == null) {
            // Too short to be an SBAS message
            geo.crcErrors++
            geo.accumulator.addCorrupted()
            return
        }
        val payload = geo.accumulator.add(message, gpsSeconds)
        if (payload == null) {
            geo.crcErrors++
        } else {
            geo.messages++
            if (payload is SbasPayload.PrnMask || payload is SbasPayload.IgpMask ||
                payload is SbasPayload.GeoAlmanac
            ) {
                cacheVersion++
            }
        }
    }

    /**
     * What has been received: every GEO the phone delivered messages from, and the decoded data of
     * those that can be the source ([PhoneSbasData.snapshots]).
     */
    fun state(nowElapsedMillis: Long): PhoneSbasData {
        val summaries = geos.mapValues { (prn, geo) ->
            PhoneGeo(
                prn = prn,
                messages = geo.messages,
                crcErrors = geo.crcErrors,
                dontUse = geo.accumulator.snapshot().dontUse,
                lastElapsedMillis = geo.lastElapsedMillis
            )
        }
        val snapshots = summaries.values
            .filter { canBeSource(it, nowElapsedMillis) }
            .associate { it.prn to geos.getValue(it.prn).accumulator.snapshot() }
        return PhoneSbasData(geos = summaries, snapshots = snapshots)
    }

    companion object {
        /** No message from a GEO for this long: it no longer counts as a source */
        const val STALE_MILLIS = 30_000L

        /**
         * Cached masks older than this aren't used. They rarely change, and a changed one is
         * ignored by the corrections anyway (IODP/IODI), so this only keeps an outdated satellite
         * list from being shown for long after a longer break
         */
        const val CACHE_MAX_AGE_SECONDS = 30 * 60L

        /** [entries] as text for storing, one line each: "prn,gpsSeconds,hex" */
        fun encodeCache(entries: List<CachedSbasMessage>): String =
            entries.joinToString("\n") { "${it.prn},${it.gpsSeconds},${it.hex}" }

        /** The entries of [encodeCache]'s text; lines that don't parse are skipped */
        fun decodeCache(text: String?): List<CachedSbasMessage> =
            text.orEmpty().lines().mapNotNull { line ->
                val parts = line.split(",")
                if (parts.size != 3) return@mapNotNull null
                val prn = parts[0].toIntOrNull() ?: return@mapNotNull null
                val time = parts[1].toLongOrNull() ?: return@mapNotNull null
                CachedSbasMessage(prn, time, parts[2]).takeIf { it.message() != null }
            }

        /**
         * Whether a GEO's data can be shown: an SBAS PRN (120-158) with valid messages in the last
         * [STALE_MILLIS], so the data doesn't stick to a GEO that went out of view
         */
        private fun canBeSource(geo: PhoneGeo, nowElapsedMillis: Long): Boolean =
            geo.prn in 120..158 && geo.messages > 0 &&
                    nowElapsedMillis - geo.lastElapsedMillis <= STALE_MILLIS

        /**
         * The GEO whose data is shown, from [data] at [nowElapsedMillis]: one that isn't "don't
         * use" (Message Type 0 in the last minute) before one that is, then one the phone uses in
         * its fix ([usedInFix], PRNs), then the one that sent last. Null if no GEO can be the
         * source. Used by the SBAS card and the satellite details alike.
         */
        fun chooseSource(data: PhoneSbasData, nowElapsedMillis: Long, usedInFix: Set<Int>): PhoneGeo? =
            data.geos.values
                .filter { it.prn in data.snapshots && canBeSource(it, nowElapsedMillis) }
                .sortedWith(
                    compareBy<PhoneGeo> { it.dontUse }
                        .thenBy { it.prn !in usedInFix }
                        .thenByDescending { it.lastElapsedMillis }
                )
                .firstOrNull()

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

/**
 * A mask message kept for the next app start (see PhoneSbasDecoder): from the GEO with [prn],
 * received at [gpsSeconds] (GPS time), as [hex] (SbasMessage.toHex)
 */
data class CachedSbasMessage(val prn: Int, val gpsSeconds: Long, val hex: String) {
    /** The message, or null if [hex] isn't a valid SBAS message */
    fun message(): SbasMessage? =
        runCatching { SbasMessage.fromHex(hex) }.getOrNull()?.takeIf { it.valid }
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

/** SBAS as received by the phone itself, see [PhoneSbasDecoder.state] */
data class PhoneSbasData(
    /** Every SBAS GEO the phone delivered messages from, by PRN */
    val geos: Map<Int, PhoneGeo> = emptyMap(),
    /**
     * The decoded data of the GEOs that could be shown (valid messages in the last 30 s), by PRN;
     * [PhoneSbasDecoder.chooseSource] picks one
     */
    val snapshots: Map<Int, EgnosSnapshot> = emptyMap()
)
