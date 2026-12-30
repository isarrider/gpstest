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

class SbasUsageTest {

    private val tracker = SbasUsageTracker()

    private fun seconds(
        range: LongRange, hasFix: Boolean = true, received: Boolean = true, used: Boolean = true
    ) = range.forEach { tracker.add(it * 1_000, hasFix, received, used) }

    @Test
    fun nothingToJudgeAtFirst() {
        assertNull(tracker.state.usedPercent)
        assertTrue(tracker.state.slots.isEmpty())
        seconds(0L..10L)
        assertNull(tracker.state.usedPercent)
    }

    @Test
    fun shareOfTheTimeWithAPosition() {
        // Without a position SBAS can't be used, so that time doesn't count
        seconds(0L until 60L, hasFix = false, used = false)
        seconds(60L until 120L)
        assertEquals(100, tracker.state.usedPercent)
        seconds(120L until 180L, used = false)
        assertEquals(50, tracker.state.usedPercent)
        assertEquals(
            listOf(SbasMinute.State.RECEIVED, SbasMinute.State.USED, SbasMinute.State.RECEIVED),
            tracker.state.minutes.map { it.state }
        )
        seconds(180L until 240L, received = false, used = false)
        assertEquals(SbasMinute.State.NONE, tracker.state.minutes.last().state)
    }

    @Test
    fun neverReportedAlthoughThereIsAPosition() {
        seconds(0L until 170L, received = false, used = false)
        assertFalse(tracker.state.maybeNotReported)
        seconds(170L until 200L, received = false, used = false)
        assertTrue(tracker.state.maybeNotReported)
        seconds(200L until 201L, used = false)
        assertFalse(tracker.state.maybeNotReported)
    }

    @Test
    fun onlyTheLast30MinutesAndGapsStayEmpty() {
        seconds(0L until 60L, used = false)
        seconds(40L * 60 until 41L * 60)
        assertEquals(1, tracker.state.minutes.size)
        assertEquals(100, tracker.state.usedPercent)
        seconds(43L * 60 until 44L * 60)
        val slots = tracker.state.slots
        assertEquals(30, slots.size)
        assertEquals(listOf(40L, null, null, 43L), slots.takeLast(4).map { it?.minute })
    }
}
