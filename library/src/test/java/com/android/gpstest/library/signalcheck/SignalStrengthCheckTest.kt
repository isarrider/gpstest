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
package com.android.gpstest.library.signalcheck

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalStrengthCheckTest {

    // High and low satellites
    private val genuine = listOf(47.0, 44.0, 41.0, 38.0, 36.0, 33.0, 29.0, 27.0, 25.0)
    private val even = List(9) { 44.0 + it % 2 }

    private fun learned() = SignalStrengthCheck().also { check ->
        for (i in 0 until SignalStrengthCheck.LEARN_COUNT) {
            check.add(33.0 + i % 5 - 2, genuine, i * 2_000L)
        }
    }

    private val start = SignalStrengthCheck.LEARN_COUNT * 2_000L

    @Test
    fun usualSignals() {
        assertNull(SignalStrengthCheck().add(33.0, genuine, 0).gainChangeDb)
        val state = learned().add(29.0, genuine, start)
        assertEquals(-4.0, state.gainChangeDb!!, 0.01)
        assertEquals(7.24, state.spreadDb!!, 0.01)
        assertFalse(state.conspicuous)
        // Too few satellites, and a phone that doesn't tell its gain: nothing is known
        assertFalse(SignalStrengthCheck().add(null, genuine.take(7), 0).known)
    }

    @Test
    fun strongSignal_onlyIfItLasts() {
        val check = learned()
        assertFalse(check.add(15.0, genuine, start).strongSignal)
        for (t in 2_000L until SignalStrengthCheck.HOLD_MILLIS step 2_000L) {
            assertFalse(check.add(15.0, genuine, start + t).strongSignal)
        }
        val now = start + SignalStrengthCheck.HOLD_MILLIS
        assertTrue(check.add(15.0, genuine, now).strongSignal)
        assertFalse(check.add(32.0, genuine, now + 2_000).strongSignal)
        assertFalse(check.add(15.0, genuine, now + 4_000).strongSignal)
        // After a break nothing is known about the time in between
        assertFalse(check.add(15.0, genuine, now + 90_000).strongSignal)
    }

    @Test
    fun evenlyStrong() {
        val check = SignalStrengthCheck()
        var state = check.add(null, even, 0)
        assertFalse(state.tooEven)
        for (t in 2_000L..SignalStrengthCheck.HOLD_MILLIS step 2_000L) {
            state = check.add(null, even, t)
        }
        assertTrue(state.tooEven)
        // Indoors all of them are weak, and close to each other for that reason
        val weak = SignalStrengthCheck()
        for (t in 0L..60_000L step 2_000L) state = weak.add(null, even.map { it - 25 }, t)
        assertFalse(state.tooEven)
    }
}
