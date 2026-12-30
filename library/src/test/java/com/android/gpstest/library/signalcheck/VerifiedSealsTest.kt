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

import com.android.gpstest.library.orbit.PositionCheckState
import com.android.gpstest.library.orbit.PositionCheckState.Result
import com.android.gpstest.library.osnma.TimeSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VerifiedSealsTest {

    private fun position(
        result: Result = Result.MATCHES,
        satellites: Int = 5,
        failed: Int = 0,
        sync: TimeSync = TimeSync.FULL
    ) = VerifiedSeals.position(
        PositionCheckState(result, List(satellites) { it + 1 }), failed, sync
    )

    @Test
    fun position_needsEverything() {
        assertEquals(VerifiedSeal.CHECKED, position())
        assertEquals(VerifiedSeal.NOT_CHECKED, position(satellites = 3))
        assertEquals(VerifiedSeal.NOT_CHECKED, position(failed = 1))
        assertEquals(VerifiedSeal.NOT_CHECKED, position(sync = TimeSync.SLOW_MAC_ONLY))
        assertEquals(VerifiedSeal.NOT_CHECKED, position(sync = TimeSync.NONE))
        for (result in listOf(
            Result.TOO_FEW_SATELLITES, Result.NO_PHONE_POSITION, Result.INCONCLUSIVE
        )) {
            assertEquals(VerifiedSeal.NOT_CHECKED, position(result))
        }
        assertEquals(VerifiedSeal.DIFFERS, position(Result.DIFFERS, sync = TimeSync.NONE))
    }

    @Test
    fun time_comparesTheFixAndNotThePhone() {
        // The phone's clock is 4 s fast, but the time of the fix is right
        val difference = VerifiedSeals.fixTimeDifference(
            fixMillis = 1_000_000, phoneMillis = 1_004_000, phoneClockOffsetMillis = 3_000
        )
        assertEquals(-1_000L, difference)
        fun seal(ms: Long?, failed: Int = 0, sync: TimeSync = TimeSync.FULL) =
            VerifiedSeals.time(ms, failed, sync)
        assertEquals(VerifiedSeal.CHECKED, seal(difference))
        assertEquals(VerifiedSeal.DIFFERS, seal(-3_600_000))
        assertEquals(VerifiedSeal.NOT_CHECKED, seal(null))
        assertEquals(VerifiedSeal.NOT_CHECKED, seal(0, failed = 1))
        assertEquals(VerifiedSeal.NOT_CHECKED, seal(0, sync = TimeSync.SLOW_MAC_ONLY))
        assertNull(VerifiedSeals.fixTimeDifference(0, 0, null))
    }
}
