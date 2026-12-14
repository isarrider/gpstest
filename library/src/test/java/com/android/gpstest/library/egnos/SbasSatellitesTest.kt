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

import com.android.gpstest.library.model.SbasType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The SBAS PRN list (gps.gov L1 C/A PRN Code Assignments, Jan 2026) */
class SbasSatellitesTest {

    @Test
    fun systemsByPrn() {
        assertEquals(setOf(121, 123, 136, 150), SbasSatellites.prnsOf(SbasType.EGNOS))
        assertEquals(setOf(131, 133, 135, 138), SbasSatellites.prnsOf(SbasType.WAAS))
        assertEquals(setOf(127, 128, 132), SbasSatellites.prnsOf(SbasType.GAGAN))
        assertEquals(setOf(129, 137, 139), SbasSatellites.prnsOf(SbasType.MSAS))
        assertEquals(setOf(125, 140, 141), SbasSatellites.prnsOf(SbasType.SDCM))
        assertEquals(setOf(130, 143, 144), SbasSatellites.prnsOf(SbasType.SNAS))
        assertEquals(setOf(122, 124), SbasSatellites.prnsOf(SbasType.SOUTHPAN))
        assertEquals(setOf(134, 142), SbasSatellites.prnsOf(SbasType.KASS))
        assertEquals(setOf(145), SbasSatellites.prnsOf(SbasType.PAK_SBAS))
        assertEquals(setOf(120, 147), SbasSatellites.prnsOf(SbasType.ANGA))
        assertEquals(setOf(148), SbasSatellites.prnsOf(SbasType.A_SBAS))
        assertEquals(setOf(158), SbasSatellites.prnsOf(SbasType.UK_SBAS))
    }

    @Test
    fun reassignedAndReservedPrns() {
        // Formerly EGNOS GEOs, now other systems or reserved
        assertEquals(SbasType.ANGA, SbasSatellites.system(120))
        assertEquals(SbasType.SOUTHPAN, SbasSatellites.system(124))
        assertEquals(SbasType.UNKNOWN, SbasSatellites.system(126))
        // Formerly listed as GAGAN in GPSTest, now QZS-7 of MSAS
        assertEquals(SbasType.MSAS, SbasSatellites.system(139))
        assertNull(SbasSatellites.geo(146))
        assertEquals(SbasType.UNKNOWN, SbasSatellites.system(1))
        assertFalse(EgnosSatellites.isEgnos(126))
        assertTrue(EgnosSatellites.isEgnos(150))
    }

    @Test
    fun namesAndPositions() {
        val geo = SbasSatellites.geo(121)!!
        assertEquals("Eutelsat 5WB", geo.name)
        assertEquals("5° W", geo.position)
        // ASECNA's satellite isn't named yet
        assertNull(SbasSatellites.geo(120)!!.name)
    }
}
