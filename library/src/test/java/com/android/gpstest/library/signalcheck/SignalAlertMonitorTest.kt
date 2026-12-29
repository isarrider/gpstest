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

import com.android.gpstest.library.galservices.Camf
import com.android.gpstest.library.galservices.ReceivedWarning
import com.android.gpstest.library.orbit.PositionCheckState
import com.android.gpstest.library.orbit.PositionCheckState.Result
import com.android.gpstest.library.osnma.Bits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalAlertMonitorTest {

    private val monitor = SignalAlertMonitor()

    private fun warning(type: Camf.Type, hazard: Int = 65, detail: Int = 0, svn: Int = 5) =
        ReceivedWarning(
            Camf(ByteArray(16).also {
                Bits.write(it, 0, 2, type.ordinal.toLong())
                Bits.write(it, 16, 7, hazard.toLong())
                // Longest half-axis about 100 km: code 21
                Bits.write(it, 89, 5, 21)
                Bits.write(it, 107, 15, detail.toLong())
            }),
            setOf(svn), 0
        )

    private fun warnings(vararg active: ReceivedWarning, distanceKm: Double? = 0.0) =
        monitor.onWarnings(active.toList()) { distanceKm }

    private fun position(seconds: Int, result: Result) =
        monitor.onPosition(PositionCheckState(result, distanceMeters = 5_000.0), seconds * 1000L)

    /** One comparison every 2 s, as in the app */
    private fun positions(seconds: IntRange, result: Result) =
        (seconds step 2).mapNotNull { position(it, result) }

    @Test
    fun warning_isAnnouncedOnce() {
        assertEquals(1, warnings(warning(Camf.Type.ALERT)).size)
        assertTrue(warnings(warning(Camf.Type.ALERT)).isEmpty())
        // The same one from another satellite
        assertTrue(warnings(warning(Camf.Type.ALERT, svn = 9)).isEmpty())
        // An update is a new message
        assertEquals(1, warnings(warning(Camf.Type.UPDATE, detail = 1)).size)
    }

    @Test
    fun testsAndAllClear_areNeverAnnounced() {
        assertTrue(
            warnings(
                warning(Camf.Type.TEST),
                warning(Camf.Type.ALERT, hazard = Camf.HAZARD_TEST_ALERT),
                warning(Camf.Type.ALL_CLEAR)
            ).isEmpty()
        )
    }

    @Test
    fun warning_forAnotherArea_waitsUntilTheUserIsThere() {
        assertTrue(warnings(warning(Camf.Type.ALERT), distanceKm = 900.0).isEmpty())
        assertEquals(1, warnings(warning(Camf.Type.ALERT), distanceKm = 50.0).size)
        // Without a position it may concern the user
        assertEquals(1, warnings(warning(Camf.Type.ALERT, detail = 2), distanceKm = null).size)
    }

    @Test
    fun position_isAnnouncedOnceAfterHalfAMinute() {
        assertTrue(positions(0..28, Result.DIFFERS).isEmpty())
        assertNotNull(position(30, Result.DIFFERS))
        assertTrue(positions(32..300, Result.DIFFERS).isEmpty())
    }

    @Test
    fun position_singleOutliers_dontCount() {
        assertTrue(positions(0..20, Result.DIFFERS).isEmpty())
        assertNull(position(22, Result.MATCHES))
        assertTrue(positions(24..50, Result.DIFFERS).isEmpty())
    }

    @Test
    fun position_withoutComparison_isNeitherGoodNorBad() {
        positions(0..20, Result.DIFFERS)
        positions(22..28, Result.TOO_FEW_SATELLITES)
        assertNotNull(position(32, Result.DIFFERS))
    }

    @Test
    fun position_afterALongBreak_startsOver() {
        positions(0..28, Result.DIFFERS)
        assertNull(position(60, Result.DIFFERS))
        assertTrue(positions(62..88, Result.DIFFERS).isEmpty())
        assertNotNull(position(90, Result.DIFFERS))
    }

    @Test
    fun position_isAnnouncedAgainAfterItMatchedForAMinute() {
        assertEquals(1, positions(0..40, Result.DIFFERS).size)
        positions(42..60, Result.MATCHES)
        assertTrue(positions(62..100, Result.DIFFERS).isEmpty())
        positions(102..164, Result.MATCHES)
        assertEquals(1, positions(166..200, Result.DIFFERS).size)
    }
}
