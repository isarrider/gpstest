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
package com.android.gpstest.library.osnma

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tags with lost bits: only the received ones are compared, and only those count */
class OsnmaPartialTagsTest {

    private fun run(resource: String, partial: Boolean, lossPercent: Int = 0): Pair<OsnmaStatistics, Int> {
        // The same pages are lost in every run
        val random = java.util.Random(1)
        var sum = 0
        val result = NavLogReplay.replay(
            resource,
            config = OsnmaConfig(partialTags = partial),
            pageFilter = { _, _, _ -> random.nextInt(100) >= lossPercent },
            onPage = { sum += it.status().authenticatedSatellites.size }
        )
        return result.engine.status().statistics to sum
    }

    /** Every received part of a tag matches in the recordings, and it never makes things worse */
    @Test
    fun partsMatchInRecordings() {
        for ((resource, loss) in listOf(
            "/osnma/pixel10proxl_gal_inav.txt" to 0,
            "/osnma/pixel11pro_gal_inav.txt" to 0,
            "/osnma/pixel10proxl_gal_inav.txt" to 20
        )) {
            val (without, sumWithout) = run(resource, false, loss)
            val (with, sumWith) = run(resource, true, loss)
            assertEquals(0, without.tagsOkPartial)
            assertTrue("$resource ${with.tagsOkPartial}", with.tagsOkPartial > 0)
            assertEquals(0, with.tagsFailed)
            assertTrue("$resource $sumWith $sumWithout", sumWith >= sumWithout)
            assertTrue(with.tagsOk > without.tagsOk)
        }
    }

    @Test
    fun onlyReceivedBitsAreCompared() {
        val chain = TeslaChain(1, HashFunction.SHA_256, MacFunction.HMAC_SHA_256, 16, 40, 27, 0L)
        val key = TeslaKey(ByteArray(16) { it.toByte() }, chain, Gst(1400, 60))
        val nav = ByteArray(NavDataStore.CED_BITS / 8 + 1) { (it * 7).toByte() }
        fun verify(mack: ByteArray, received: Long) = key.verifyTag(
            mack, 0, 40, Gst(1400, 30), null, 7, 1, NmaStatus.OPERATIONAL, nav,
            NavDataStore.CED_BITS, received
        )

        // Finds the right tag bit by bit: each bit is judged on its own
        val mack = ByteArray(60)
        for (bit in 0 until 40) {
            val mask = 1L shl (39 - bit)
            if (!verify(mack, mask)) {
                mack[bit / 8] = (mack[bit / 8].toInt() xor (0x80 ushr (bit % 8))).toByte()
            }
            assertTrue(verify(mack, mask))
        }
        val all = (1L shl 40) - 1
        assertTrue(verify(mack, all))

        // The last page was lost: 24 bits are left
        val lost = mack.copyOf().also { for (i in 3 until 5) it[i] = 0x55 }
        assertFalse(verify(lost, all))
        assertTrue(verify(lost, all shl 16 and all))
        // A single wrong bit among the received ones is enough
        lost[0] = (lost[0].toInt() xor 1).toByte()
        assertFalse(verify(lost, all shl 16 and all))
    }

    @Test
    fun receivedBitsFollowThePages() {
        val pages = PageStore.SubframePages(7, Gst(1400, 30))
        // Tag 1 is at bits 56 to 95: 8 bits in page 1, 32 bits in page 2
        pages.mask = 1 shl 2
        assertEquals((1L shl 32) - 1, pages.receivedMackBits(56, 40))
        pages.mask = 1 shl 1
        assertEquals(0xFFL shl 32, pages.receivedMackBits(56, 40))
        pages.mask = 0b110
        assertEquals((1L shl 40) - 1, pages.receivedMackBits(56, 40))
        pages.mask = 1
        assertEquals(0L, pages.receivedMackBits(56, 40))
    }
}
