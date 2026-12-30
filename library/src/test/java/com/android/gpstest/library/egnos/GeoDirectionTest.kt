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
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoDirectionTest {

    @Test
    fun rightBelowTheSatelliteItIsOverhead() =
        assertEquals(90.0, GeoDirection.of(0.0, 5.0, 5.0).elevation, 0.01)

    @Test
    fun dueSouthInTheNorthAndDueNorthInTheSouth() {
        assertEquals(180.0, GeoDirection.of(45.0, 5.0, 5.0).azimuth, 0.01)
        assertEquals(8, GeoDirection.of(45.0, 5.0, 5.0).compassPoint)
        assertEquals(0, GeoDirection.of(-30.0, 140.0, 140.0).compassPoint)
        // A bit to either side of north, where the angle starts over
        assertEquals(0, GeoDirection.of(-30.0, 140.0, 137.0).compassPoint)
    }

    @Test
    fun eastAndWest() {
        assertTrue(GeoDirection.of(45.0, 5.0, 31.5).azimuth in 90.0..180.0)
        assertTrue(GeoDirection.of(45.0, 5.0, -5.0).azimuth in 180.0..270.0)
    }

    /** The other side of the Earth, and beyond 81 degrees of latitude */
    @Test
    fun belowTheHorizon() {
        assertFalse(GeoDirection.of(45.0, 5.0, -170.0).aboveHorizon)
        assertFalse(GeoDirection.of(83.0, 5.0, 5.0).aboveHorizon)
        assertTrue(GeoDirection.of(80.0, 5.0, 5.0).aboveHorizon)
    }

    /** Over the date line: 178 degrees east is close to 175 west */
    @Test
    fun acrossTheDateLine() =
        assertTrue(GeoDirection.of(-37.0, 178.0, -175.0).elevation > 40)

    /** The same angle from the positions of both in space */
    @Test
    fun elevationMatchesVectors() {
        for ((lat, lon, geo) in listOf(
            Triple(60.0, 25.0, 5.0), Triple(45.0, 10.0, 31.5), Triple(-33.0, 151.0, 143.5)
        )) {
            val la = Math.toRadians(lat)
            val lo = Math.toRadians(lon)
            val g = Math.toRadians(geo)
            val up = doubleArrayOf(cos(la) * cos(lo), cos(la) * sin(lo), sin(la))
            val d = doubleArrayOf(
                42164.17 * cos(g) - 6378.137 * up[0], 42164.17 * sin(g) - 6378.137 * up[1],
                -6378.137 * up[2]
            )
            val length = sqrt(d.sumOf { it * it })
            val zenith = Math.toDegrees(acos((0..2).sumOf { d[it] * up[it] } / length))
            assertEquals(90 - zenith, GeoDirection.of(lat, lon, geo).elevation, 0.001)
        }
    }

    /** Every satellite with a decided position has a longitude */
    @Test
    fun longitudes() {
        assertEquals(-5.0, SbasSatellites.geo(121)!!.longitude!!, 0.0)
        assertEquals(143.5, SbasSatellites.geo(122)!!.longitude!!, 0.0)
        assertNull(SbasSatellites.geo(120)!!.longitude)
        val without = (120..158).mapNotNull { SbasSatellites.geo(it) }.filter { it.longitude == null }
        assertEquals(listOf(120, 147), without.map { it.prn })
    }

    @Test
    fun regions() {
        assertEquals(SbasType.EGNOS, SbasRegions.systemAt(48.9, 2.3)) // Paris
        assertEquals(SbasType.WAAS, SbasRegions.systemAt(39.7, -105.0)) // Denver
        assertEquals(SbasType.KASS, SbasRegions.systemAt(37.5, 127.0)) // Seoul
        assertEquals(SbasType.MSAS, SbasRegions.systemAt(35.7, 139.7)) // Tokyo
        assertEquals(SbasType.GAGAN, SbasRegions.systemAt(28.6, 77.2)) // Delhi
        assertEquals(SbasType.SNAS, SbasRegions.systemAt(39.9, 116.4)) // Beijing
        assertEquals(SbasType.SOUTHPAN, SbasRegions.systemAt(-33.9, 151.2)) // Sydney
        assertNull(SbasRegions.systemAt(-15.8, -47.9)) // Brasilia
        // The satellites of a place's system stand above its horizon
        assertTrue(
            SbasSatellites.prnsOf(SbasType.EGNOS)
                .map { SbasSatellites.geo(it)!!.longitude!! }
                .all { GeoDirection.of(60.0, 25.0, it).aboveHorizon }
        )
    }
}
