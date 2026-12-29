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

import com.android.gpstest.library.osnma.OrbitBlock.MISSING
import com.android.gpstest.library.osnma.OrbitBlock.REBUILT
import com.android.gpstest.library.osnma.OrbitBlock.RECEIVED
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbitRepairTrackerTest {

    /** All 8 blocks of one real data set (Pixel 10 Pro XL), in the order 1 to 4, 17 to 20 */
    private val words: List<ByteArray> by lazy {
        val sets = LinkedHashMap<Pair<Int, Int>, Array<ByteArray?>>()
        NavLogReplay.replay("/osnma/pixel10proxl_gal_inav.txt", pageFilter = { svn, _, page ->
            val type = page.wordType
            if (type in 1..4 || type in 17..20) {
                val lsb = if (type <= 4) {
                    Bits.readInt(page.word, 6, 10) and 3
                } else {
                    Bits.readInt(page.word, 14, 2)
                }
                val set = sets.getOrPut(svn to lsb) { arrayOfNulls(8) }
                set[if (type <= 4) type - 1 else type - 13] = page.word.copyOf()
            }
            true
        })
        sets.values.filter { set -> set.all { it != null } }.map { set -> set.map { it!! } }
            .first { set ->
                // Blocks of two sets with the same last 2 bits don't fit together
                val store = ReedSolomonCedStore()
                (1..4).flatMap { store.feed(1, Gst(1400, 0), set[it]) }.isNotEmpty()
            }
    }

    /** Any 4 of the 8 blocks are enough, 3 never are: all 256 combinations */
    @Test
    fun any4Of8Blocks_restoreTheOrbitData() {
        for (mask in 0..255) {
            val store = ReedSolomonCedStore()
            val data = HashMap<Int, ByteArray>()
            for (i in 0 until 8) {
                if (mask shr i and 1 == 0) continue
                if (i < 4) data[i] = words[i]
                store.feed(1, Gst(1400, 0), words[i]).forEach { (type, w) -> data[type - 1] = w }
            }
            val complete = data.size == 4
            assertEquals("mask $mask", Integer.bitCount(mask) >= 4, complete)
            data.forEach { (i, word) -> assertArrayEquals("mask $mask", words[i], word) }
        }
    }

    @Test
    fun rebuiltBlocks_thenReceivedLater() {
        val tracker = OrbitRepairTracker()
        listOf(0, 4, 5).forEachIndexed { i, w -> tracker.feed(7, Gst(1400, i * 2), words[w]) }
        var satellite = tracker.state().satellites.single()
        assertEquals(listOf(RECEIVED, MISSING, MISSING, MISSING), satellite.data)
        assertEquals(listOf(RECEIVED, RECEIVED, MISSING, MISSING), satellite.repair)
        assertFalse(satellite.complete)
        assertEquals(1, satellite.needed)

        tracker.feed(7, Gst(1400, 6), words[6])
        satellite = tracker.state().satellites.single()
        assertEquals(listOf(RECEIVED, REBUILT, REBUILT, REBUILT), satellite.data)
        assertTrue(satellite.complete)
        assertEquals(0, satellite.needed)
        tracker.state().let {
            assertEquals(1, it.onlyByRepair)
            assertEquals(3, it.notReceived)
            assertEquals(3, it.rebuilt)
            assertEquals(0, it.earlier)
        }

        // The lost ones arrive after all: the repair was just faster
        (1..3).forEach { tracker.feed(7, Gst(1400, 20 + it * 2), words[it]) }
        tracker.state().let {
            assertEquals(1, it.sets)
            assertEquals(1, it.earlier)
            assertEquals(20L, it.typicalSecondsEarlier)
            assertEquals(0, it.onlyByRepair)
            assertEquals(0, it.notReceived)
            assertEquals(0, it.rebuilt)
        }
    }

    /** Repair blocks alone don't make a set, but 4 of them restore everything */
    @Test
    fun onlyRepairBlocks() {
        val tracker = OrbitRepairTracker()
        (4..6).forEach { tracker.feed(7, Gst(1400, it * 2), words[it]) }
        assertEquals(0, tracker.state().sets)
        tracker.feed(7, Gst(1400, 14), words[7])
        assertEquals(1, tracker.state().sets)
        assertEquals(4, tracker.state().rebuilt)
    }

    @Test
    fun satellitesNotReceivedLately_areLeftOut() {
        val tracker = OrbitRepairTracker()
        tracker.feed(7, Gst(1400, 0), words[0])
        tracker.feed(9, Gst(1400, 600), words[0])
        assertEquals(listOf(9), tracker.state().satellites.map { it.svn })
        assertEquals(2, tracker.state().sets)
    }

    private fun replay(log: String): OrbitRepairState {
        val tracker = OrbitRepairTracker()
        NavLogReplay.replay(log, pageFilter = { svn, gst, page ->
            tracker.feed(svn, gst, page.word)
            true
        })
        return tracker.state()
    }

    /** The numbers in GALILEO-SERVICES.md */
    @Test
    fun recordedLogs() {
        fun check(log: String, sets: Int, earlier: Int, seconds: Long, lost: Int, rebuilt: Int) {
            val s = replay("/osnma/${log}_gal_inav.txt")
            assertEquals(
                log, listOf(sets, earlier, seconds, lost, rebuilt),
                listOf(s.sets, s.earlier, s.typicalSecondsEarlier, s.notReceived, s.rebuilt)
            )
        }
        check("pixel8pro", 12, 7, 50, 5, 1)
        check("pixel10proxl", 28, 21, 12, 13, 1)
        check("pixel11pro", 11, 7, 12, 3, 0)
        check("pocom4pro5g", 6, 3, 20, 5, 2)
    }
}
