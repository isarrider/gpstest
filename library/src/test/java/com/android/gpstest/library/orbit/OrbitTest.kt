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

import com.android.gpstest.library.osnma.Gst
import com.android.gpstest.library.osnma.InavLayoutDetector
import com.android.gpstest.library.osnma.InavPageAssembler
import com.android.gpstest.library.osnma.InavTimeTracker
import com.android.gpstest.library.osnma.NavLogReplay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrbitTest {

    private fun galileoOrbits(log: String): List<ReceivedOrbit> {
        val messages = NavLogReplay.messages(log)
        val arrival = NavLogReplay.arrivalTimes(messages)
        val detector = InavLayoutDetector()
        val assembler = InavPageAssembler()
        val tracker = InavTimeTracker()
        val reader = GalileoOrbitReader()
        return messages.mapIndexedNotNull { i, m ->
            val page = detector.read(m.data, m.submessageId) ?: return@mapIndexedNotNull null
            val full = assembler.assemble(m.svid, page, arrival[i])
                ?: return@mapIndexedNotNull null
            if (!full.page.crcOk) return@mapIndexedNotNull null
            val gst: Gst = tracker.gstFor(m.svid, full.page, full.arrivalMillis, m.messageId)
                ?: return@mapIndexedNotNull null
            reader.feed(m.svid, gst, full.page.word)
        }
    }

    /**
     * Real data of three phones: all Galileo satellites are at the height of the constellation,
     * and each new data set continues the orbit and clock of the one before.
     */
    @Test
    fun galileo_recordedOrbitsFitTogether() {
        for (log in LOGS) {
            val monitor = OrbitMonitor()
            for (r in galileoOrbits(log)) {
                val radius = r.orbit.stateAt(r.tow).radius
                assertTrue("$log E${r.orbit.svid} $radius", radius in 29_500e3..29_700e3)
                assertNull(monitor.add(r))
            }
            val state = monitor.state()
            assertTrue("$log ${state.comparisons}", state.comparisons >= 3)
            assertTrue("$log ${state.largestMeters}", state.largestMeters!! < 0.5)
        }
    }

    @Test
    fun monitor_findsJumps() {
        val real = galileoOrbits(LOGS[1])
        val first = real.first()
        fun after(change: OrbitData.() -> OrbitData): Pair<OrbitJump?, OrbitCheckState> {
            val monitor = OrbitMonitor()
            monitor.add(first)
            val jump = monitor.add(ReceivedOrbit(first.orbit.change(), first.tow + 30))
            return jump to monitor.state()
        }
        // 1 km along the orbit
        val (moved, state) = after { copy(m0 = m0 + 1000.0 / 29_600e3) }
        assertNotNull(moved)
        assertEquals(1000.0, moved!!.orbitMeters, 5.0)
        assertEquals(0.0, moved.clockMeters, 1.0)
        assertEquals(listOf(moved), state.jumps)
        // One microsecond is 300 m
        val (clock, _) = after { copy(af0 = af0 + 1e-6) }
        assertEquals(299.8, clock!!.clockMeters, 0.1)
        // A normal correction
        assertNull(after { copy(m0 = m0 + 5.0 / 29_600e3) }.first)
        // The satellite says itself that something is wrong
        assertNull(after { copy(m0 = m0 + 0.01, healthy = false) }.first)
        // Too old to compare
        assertNull(after { copy(m0 = m0 + 0.01, toe = toe - 20_000) }.first)
    }

    private fun words(hex: String): ByteArray {
        val out = ByteArray(40)
        hex.split(' ').forEachIndexed { i, w ->
            val v = w.toLong(16)
            for (k in 0 until 4) out[i * 4 + k] = (v shr (24 - 8 * k)).toByte()
        }
        return out
    }

    /** One GPS subframe from each phone: all three ways the words are delivered are read */
    @Test
    fun gps_wordFormats() {
        for ((format, message) in GPS_MESSAGES) {
            val data = words(message)
            assertNotNull("$format", GpsOrbitReader.checkedData(data, format))
            assertNotNull(GpsOrbitReader.checkedData(data))
            // Any single wrong bit from the second word on is noticed
            for (bit in 32 until 320) {
                if (bit % 32 < 2) continue
                val damaged = data.copyOf()
                damaged[bit / 8] = (damaged[bit / 8].toInt() xor (0x80 shr (bit % 8))).toByte()
                assertNull("$format bit $bit", GpsOrbitReader.checkedData(damaged, format))
            }
        }
        assertNull(GpsOrbitReader.checkedData(ByteArray(39)))
    }

    @Test
    fun beidou_checksWords() {
        assertNotNull(BeidouOrbitReader.checkedData(words(BEIDOU_MESSAGE)))
        // The Pixel 8 Pro fills words it didn't receive with 0x0BADC0DE
        val filled = BEIDOU_MESSAGE.split(' ').dropLast(1).joinToString(" ") + " 0badc0de"
        assertNull(BeidouOrbitReader.checkedData(words(filled)))
    }

    @Test
    fun wrapWeek_acrossTheEndOfTheWeek() {
        assertEquals(20.0, OrbitData.wrapWeek(10.0 - 604_790.0), 1e-9)
        assertEquals(-20.0, OrbitData.wrapWeek(604_790.0 - 10.0), 1e-9)
        assertEquals(100.0, OrbitData.wrapWeek(100.0), 1e-9)
    }

    private companion object {
        val LOGS = listOf(
            "/osnma/pixel8pro_gal_inav.txt",
            "/osnma/pixel10proxl_gal_inav.txt",
            "/osnma/pixel11pro_gal_inav.txt"
        )
        val GPS_MESSAGES = mapOf(
            GpsOrbitReader.WordFormat.AS_SENT to 
                "22c18b37 ddfd7584 0c41d82e 8c4d115e 99a366eb " +
                "fe68be39 446d925c 0606285a 838bdcf9 661260cc",
            GpsOrbitReader.WordFormat.DATA_RESTORED to 
                "22c18b37 229baa54 127e80bc 0e3cf33d 11a639fd " +
                "3ebb4109 0d1570cf 03e2a879 033d5b25 1a5e1fc0",
            GpsOrbitReader.WordFormat.WORD_INVERTED to 
                "22c18a3c 2f048a98 17833877 0a73dbef 0919c4b8 " +
                "02cd00aa 01ebad9e 0357a857 0393e1e8 23989f3f"
        )
        const val BEIDOU_MESSAGE = 
            "38902679 34a0c832 3afbfab9 1e16dad5 2bac0019 " +
            "3e4eccaa 00d6218d 0ef5fd24 2c2a517c 1526bd51"
    }
}
