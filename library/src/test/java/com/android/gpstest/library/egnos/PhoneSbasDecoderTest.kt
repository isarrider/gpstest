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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SBAS messages delivered by the phone (GnssNavigationMessage.TYPE_SBS) */
class PhoneSbasDecoderTest {

    private val t0 = 2443L * 604800 + 3600
    private val mask = listOf(1, 3, 5, 7, 9, 11, 13, 15, 17, 19, 21, 23, 25, 27, 29, 136)
    private fun fc13(start: Double) = List(13) { start + 0.125 * it }

    /**
     * A message as Android delivers it: the 250 bits in 32 bytes, with the 6 unused bits at the
     * end set to 1 here, to check that they don't matter
     */
    private fun android(message: SbasMessage): ByteArray =
        message.bits.copyOf(32).also { it[31] = (it[31].toInt() or 0x3F).toByte() }

    @Test
    fun decodesAndroidFormat() {
        val message = SbasTestMessage.prnMask(1, mask)
        val parsed = PhoneSbasDecoder.fromAndroid(android(message))!!
        assertTrue(parsed.valid)
        assertEquals(1, parsed.type)
        // Too short
        assertNull(PhoneSbasDecoder.fromAndroid(ByteArray(31)))
        assertNull(PhoneSbasDecoder.fromAndroid(null))
    }

    /** The GEO [PhoneSbasDecoder.chooseSource] picks at [now] */
    private fun source(d: PhoneSbasDecoder, now: Long, usedInFix: Set<Int> = emptySet()): Int? =
        PhoneSbasDecoder.chooseSource(d.state(now), now, usedInFix)?.prn

    @Test
    fun decodesCorrectionsFromThePhone() {
        val d = PhoneSbasDecoder()
        d.add(121, android(SbasTestMessage.prnMask(1, mask)), t0, 1_000)
        d.add(121, android(SbasTestMessage.fast(2, 0, 1, fc13(1.0), List(13) { 3 })), t0 + 1, 2_000)
        val state = d.state(2_500)
        assertEquals(121, source(d, 2_500))
        assertEquals(2_000L, state.geos[121]!!.lastElapsedMillis)
        val s = state.snapshots.getValue(121)
        assertEquals(1, s.iodp)
        assertEquals(13, s.usableSatellites.size)
        assertEquals(2L, state.geos[121]!!.messages)
        assertEquals(0L, state.geos[121]!!.crcErrors)
    }

    /** Mask cache: an app start after one where GEO 121 sent its PRN mask */
    private fun cacheFromEarlierStart(maskTime: Long): List<CachedSbasMessage> {
        val earlier = PhoneSbasDecoder()
        val version = earlier.cacheVersion
        earlier.add(121, android(SbasTestMessage.prnMask(1, mask)), maskTime, 1_000)
        // A mask is worth caching, a fast correction isn't
        assertTrue(earlier.cacheVersion > version)
        val afterMask = earlier.cacheVersion
        earlier.add(121, android(SbasTestMessage.fast(2, 0, 1, fc13(1.0), List(13) { 3 })), maskTime + 1, 2_000)
        assertEquals(afterMask, earlier.cacheVersion)
        // Stored as text and read back
        return PhoneSbasDecoder.decodeCache(PhoneSbasDecoder.encodeCache(earlier.cacheEntries()))
    }

    @Test
    fun cachedMaskDecodesCorrectionsRightAway() {
        val cache = cacheFromEarlierStart(t0)
        assertEquals(1, cache.size)
        val d = PhoneSbasDecoder()
        d.setCache(cache)
        // 5 minutes later the first message is a fast correction: decoded without waiting for MT1
        d.add(121, android(SbasTestMessage.fast(2, 0, 1, fc13(1.0), List(13) { 3 })), t0 + 300, 10_000)
        val s = d.state(10_000).snapshots.getValue(121)
        assertEquals(1, s.iodp)
        assertEquals(13, s.usableSatellites.size)
        assertEquals(300L, s.maskCacheAgeSeconds)
        // Not counted as received
        assertEquals(1L, s.messages)
        // The live mask replaces the cached one
        d.add(121, android(SbasTestMessage.prnMask(1, mask)), t0 + 301, 11_000)
        assertNull(d.state(11_000).snapshots.getValue(121).maskCacheAgeSeconds)
    }

    @Test
    fun oldOrOutdatedCacheIsNotUsed() {
        // Older than CACHE_MAX_AGE_SECONDS: not applied
        val old = PhoneSbasDecoder().apply { setCache(cacheFromEarlierStart(t0)) }
        old.add(121, android(SbasTestMessage.fast(2, 0, 1, fc13(1.0), List(13) { 3 })),
            t0 + PhoneSbasDecoder.CACHE_MAX_AGE_SECONDS + 1, 10_000)
        assertFalse(old.state(10_000).snapshots.getValue(121).hasMask)
        // The mask changed meanwhile (corrections name IODP 2): the cached IODP 1 doesn't apply
        val changed = PhoneSbasDecoder().apply { setCache(cacheFromEarlierStart(t0)) }
        changed.add(121, android(SbasTestMessage.fast(2, 0, 2, fc13(1.0), List(13) { 3 })), t0 + 60, 10_000)
        assertTrue(changed.state(10_000).snapshots.getValue(121).usableSatellites.isEmpty())
        // Another GEO's cache stays for later, and garbage lines are skipped
        val other = PhoneSbasDecoder().apply { setCache(cacheFromEarlierStart(t0)) }
        other.add(123, android(SbasTestMessage.prnMask(1, mask)), t0 + 60, 10_000)
        assertEquals(setOf(121, 123), other.cacheEntries().map { it.prn }.toSet())
        assertTrue(PhoneSbasDecoder.decodeCache("121,abc,00\nnot a line").isEmpty())
    }

    @Test
    fun aGeoInTestIsNotTheSource() {
        val d = PhoneSbasDecoder()
        d.add(121, android(SbasTestMessage.prnMask(1, mask)), t0, 1_000)
        // PRN 123 in test: Message Type 0, and it sent last
        d.add(123, android(SbasTestMessage(0).build()), t0 + 1, 2_000)
        assertEquals(121, source(d, 2_500))
        assertTrue(d.state(2_500).geos[123]!!.dontUse)
        assertFalse(d.state(2_500).geos[121]!!.dontUse)
        // Only the GEO in test: shown, as there is nothing else (the card warns "don't use")
        val onlyTest = PhoneSbasDecoder()
        onlyTest.add(123, android(SbasTestMessage(0).build()), t0, 1_000)
        assertEquals(123, source(onlyTest, 1_500))
    }

    @Test
    fun aGeoUsedInTheFixIsPreferred() {
        val d = PhoneSbasDecoder()
        // EGNOS 136, then SDCM 125 (another system), which sent last
        d.add(136, android(SbasTestMessage.prnMask(1, mask)), t0, 1_000)
        d.add(125, android(SbasTestMessage.prnMask(2, mask)), t0 + 1, 2_000)
        assertEquals(125, source(d, 2_500))
        // The phone uses 136 in its fix: its data is shown
        assertEquals(136, source(d, 2_500, usedInFix = setOf(136)))
    }

    @Test
    fun staleGeosAreNotTheSource() {
        val d = PhoneSbasDecoder()
        d.add(136, android(SbasTestMessage.prnMask(1, mask)), t0, 1_000)
        // WAAS PRN 131 is a source as well now (any SBAS system)
        d.add(131, android(SbasTestMessage.prnMask(2, mask)), t0 + 1, 2_000)
        assertEquals(131, source(d, 2_500))
        assertEquals(1L, d.state(2_500).geos[131]!!.messages)
        // Nothing for more than 30 s: no source
        val later = 2_000 + PhoneSbasDecoder.STALE_MILLIS + 1
        assertNull(source(d, later))
        assertTrue(d.state(later).snapshots.isEmpty())
    }

    @Test
    fun crcErrorsAndShortMessagesAreCounted() {
        val d = PhoneSbasDecoder()
        d.add(121, android(SbasTestMessage(1).build(corruptCrc = true)), t0, 1_000)
        d.add(121, ByteArray(10), t0 + 1, 2_000)
        val geo = d.state(2_500).geos[121]!!
        assertEquals(0L, geo.messages)
        assertEquals(2L, geo.crcErrors)
        // Nothing valid: not a source
        assertNull(source(d, 2_500))
    }
}
