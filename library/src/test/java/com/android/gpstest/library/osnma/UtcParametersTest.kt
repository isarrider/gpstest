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
import org.junit.Assert.assertNull
import org.junit.Test

class UtcParametersTest {

    /** Real authenticated data: 18 leap seconds, and the time the log was recorded */
    @Test
    fun recordedLog_givesUtc() {
        val engine = NavLogReplay.replay(
            "/osnma/pixel10proxl_gal_inav.txt", GalileoKeys.builtInKroots()
        ).engine
        val utc = engine.authenticatedUtc()!!
        assertEquals(18, utc.leapSeconds)
        assertEquals(18, utc.leapSecondsAfter)
        val gst = engine.status().gst!!
        // Same calculation with the constants the time check uses
        assertEquals(
            (315_964_800L + 1024L * 7 * 86_400 + gst.totalSeconds - 18) * 1000,
            utc.unixMillis(gst)
        )
    }

    @Test
    fun withoutAuthentication_isNull() {
        assertNull(NavLogReplay.replay("/osnma/pixel8pro_gal_inav.txt").engine.authenticatedUtc())
    }

    /** A leap second at the end of day 7 (Saturday) of week 1400 */
    @Test
    fun plannedLeapSecond_takesEffectInTime() {
        val timing = ByteArray(18)
        Bits.write(timing, 56, 8, 18)
        Bits.write(timing, 80, 8, (1400 % 256).toLong())
        Bits.write(timing, 88, 3, 7)
        Bits.write(timing, 91, 8, 19)
        val utc = UtcParameters.fromTiming(timing)
        // The day ends 18 s into the next week of GST
        val before = utc.unixMillis(Gst(1401, 17))
        val after = utc.unixMillis(Gst(1401, 19))
        assertEquals(1000L, after - before)
        assertEquals(0L, (after - 0) % 86_400_000L)
        // Weeks later and long before
        assertEquals(19L, offset(utc, Gst(1450, 0)))
        assertEquals(18L, offset(utc, Gst(1390, 0)))
    }

    private fun offset(utc: UtcParameters, gst: Gst): Long =
        315_964_800L + 1024L * 7 * 86_400 + gst.totalSeconds - utc.unixMillis(gst) / 1000
}
