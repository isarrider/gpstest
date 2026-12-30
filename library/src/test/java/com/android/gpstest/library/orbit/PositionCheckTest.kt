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

import com.android.gpstest.library.orbit.PositionCheckState.Result
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PositionCheckTest {

    /** A Galileo constellation: three planes of eight satellites */
    private val constellation = (0 until 24).map { i ->
        OrbitData(
            system = OrbitSystem.GALILEO, svid = i + 1, issue = 1, healthy = true, toe = 100_200.0,
            sqrtA = sqrt(29_600_000.0), e = 0.0002, i0 = Math.toRadians(56.0),
            omega0 = i / 8 * 2 * PI / 3, omega = 0.3, m0 = i % 8 * PI / 4 + i / 8 * 0.26,
            deltaN = 0.0, iDot = 0.0, omegaDot = -5e-9, cuc = 1e-6, cus = 2e-6, crc = 100.0,
            crs = -50.0, cic = 1e-8, cis = -1e-8, toc = 100_200.0, af0 = (i - 12) * 1e-5,
            af1 = 1e-12, af2 = 0.0, groupDelay = 2e-9
        )
    }

    private val latitude = 10.0
    private val longitude = 20.0
    private val height = 300.0
    private val tow = 100_800.0

    /**
     * Ranges to all satellites above 15 degrees as a receiver at the place would measure them,
     * worked out independently of the solver: the time of sending is searched for each one.
     */
    private fun ranges(
        receiverClock: Double = 1e-4,
        latitude: Double = this.latitude,
        error: (Int) -> Double = { 0.0 }
    ): List<Range> {
        val here = Wgs84.toEcef(latitude, longitude, height)
        return constellation.mapNotNull { orbit ->
            var travel = 0.08
            var state = orbit.stateAt(tow - travel)
            var direction = DoubleArray(3)
            for (k in 0 until 10) {
                state = orbit.stateAt(tow - travel)
                val angle = orbit.system.earthRate * travel
                direction = doubleArrayOf(
                    state.x * cos(angle) + state.y * sin(angle) - here[0],
                    -state.x * sin(angle) + state.y * cos(angle) - here[1],
                    state.z - here[2]
                )
                travel = sqrt(direction.sumOf { it * it }) / OrbitData.LIGHT_SPEED
            }
            val enu = Wgs84.toEnu(direction, latitude, longitude)
            val elevation = asin(enu[2] / sqrt(enu.sumOf { it * it }))
            if (elevation < Math.toRadians(15.0)) return@mapNotNull null
            val air = 2.47 * Math.exp(-height / 7_500) / (sin(elevation) + 0.0121)
            // On the satellite's clock, with the delay of the E1 signal
            val sent = tow - travel + state.clockSeconds - orbit.groupDelay
            val meters = (tow + receiverClock - sent) * OrbitData.LIGHT_SPEED + air
            Range(orbit, sent, meters + error(orbit.svid))
        }
    }

    private fun phone(lat: Double = latitude, lon: Double = longitude, h: Double? = height) =
        PhonePosition(lat, lon, h, accuracy = 5.0)

    @Test
    fun solver_findsThePlace() {
        val all = ranges()
        assertTrue("${all.size}", all.size >= 6)
        for (some in listOf(all, all.take(5))) {
            val solution = PositionSolver.solve(some)!!
            val (lat, lon, h) = Wgs84.fromEcef(solution.ecef)
            assertEquals(latitude, lat, 1e-6)
            assertEquals(longitude, lon, 1e-6)
            assertEquals(height, h, 0.5)
            assertTrue(solution.residual < 0.5)
        }
        assertNull(PositionSolver.solve(all.take(3)))
    }

    @Test
    fun solver_leavesOutAWrongRange() {
        val bad = ranges().first().orbit.svid
        val solution = PositionSolver.solve(ranges { if (it == bad) 5_000.0 else 0.0 })!!
        assertTrue(bad !in solution.svids)
        assertEquals(latitude, Wgs84.fromEcef(solution.ecef)[0], 1e-5)
    }

    @Test
    fun check_matchesAndDiffers() {
        // Errors of up to 15 m, as usual for a phone
        val noisy = ranges { (it * 7 % 11 - 5) * 3.0 }
        val same = PositionCheck.check(noisy, phone())
        assertEquals(Result.MATCHES, same.result)
        assertTrue("${same.distanceMeters}", same.distanceMeters!! < 60)
        assertNotNull(same.heightDifferenceMeters)

        // The phone claims to be 3 km further north, as if its GPS signals were forged
        val moved = PositionCheck.check(noisy, phone(lat = latitude + 0.027))
        assertEquals(Result.DIFFERS, moved.result)
        assertEquals(2_986.0, moved.distanceMeters!!, 60.0)

        assertNull(PositionCheck.check(noisy, phone(h = null)).heightDifferenceMeters)
    }

    @Test
    fun check_saysWhatIsMissing() {
        val all = ranges()
        assertEquals(
            Result.TOO_FEW_SATELLITES, PositionCheck.check(all.take(3), phone()).result
        )
        assertEquals(Result.NO_PHONE_POSITION, PositionCheck.check(all, null).result)
        // Four times the same direction gives no position
        val one = all.first()
        assertEquals(
            Result.INCONCLUSIVE, PositionCheck.check(List(4) { one }, phone()).result
        )
    }

    /** The time of sending may be known in full, or only within 100 ms or 2 s */
    @Test
    fun range_fromTimes() {
        val received = 100_800_000_000_000L
        val travel = 85_123_456L
        val sent = received - travel
        val week = 604_800_000_000_000L
        for (period in listOf(week, 2_000_000_000L, 100_000_000L)) {
            val (at, meters) = PositionCheck.range(received, 0.0, sent % period, period)!!
            assertEquals(sent / 1e9, at, 1e-9)
            assertEquals(travel * 1e-9 * OrbitData.LIGHT_SPEED, meters, 1e-3)
        }
        // Only the 4 ms code: ambiguous
        assertNull(PositionCheck.range(received, 0.0, sent % 4_000_000, 4_000_000))
        // No satellite is that close
        assertNull(PositionCheck.range(received, 0.0, received - 20_000_000, week))
        // Just after the week has started, the signal was sent in the week before
        val (at, _) = PositionCheck.range(10_000_000, 0.0, week - 75_000_000, week)!!
        assertTrue(abs(at + 0.075) < 1e-9)
    }

    @Test
    fun wgs84_thereAndBack() {
        for (lat in listOf(-60.0, 0.0, 45.0)) {
            val back = Wgs84.fromEcef(Wgs84.toEcef(lat, -70.0, 1_234.0))
            assertEquals(lat, back[0], 1e-9)
            assertEquals(-70.0, back[1], 1e-9)
            assertEquals(1_234.0, back[2], 1e-3)
        }
    }

    /** GPS signals that pretend to be 3 km away, next to genuine Galileo and BeiDou signals */
    @Test
    fun systems_findTheForgedOne() {
        val genuine = ranges { (it * 7 % 11 - 5) * 3.0 }
        val check = SystemPositions()
        fun check(gps: List<Range>, galileo: List<Range>, phone: PhonePosition?, seconds: Int) =
            check.check(
                galileo, mapOf(OrbitSystem.GPS to gps, OrbitSystem.BEIDOU to genuine), phone,
                seconds * 1_000L
            )

        val fine = check(genuine, genuine, null, 0)
        assertEquals(PositionReference.GALILEO, fine.reference)
        assertEquals(
            listOf(Result.MATCHES, Result.MATCHES),
            SystemPositions.SYSTEMS.map { fine.systems[it]!!.result }
        )

        // The phone follows the forged signals, Galileo doesn't
        val forged = ranges(latitude = latitude + 0.027)
        var state = fine
        for (t in 2..40 step 2) {
            state = check(forged, genuine, phone(lat = latitude + 0.027), t)
            // A short difference may be a reflection
            val expected = if (t < 32) Result.INCONCLUSIVE else Result.DIFFERS
            assertEquals("$t s", expected, state.systems[OrbitSystem.GPS]!!.result)
        }
        assertEquals(2_986.0, state.systems[OrbitSystem.GPS]!!.distanceMeters!!, 80.0)
        assertEquals(Result.MATCHES, state.systems[OrbitSystem.BEIDOU]!!.result)

        // One match, and the waiting starts anew. So it does after a break
        check(genuine, genuine, null, 42)
        assertEquals(
            Result.INCONCLUSIVE,
            check(forged, genuine, null, 44).systems[OrbitSystem.GPS]!!.result
        )
        assertEquals(
            Result.INCONCLUSIVE,
            check(forged, genuine, null, 100).systems[OrbitSystem.GPS]!!.result
        )
    }

    @Test
    fun systems_withoutGalileo() {
        val check = SystemPositions()
        val others = mapOf(OrbitSystem.GPS to ranges())
        val state = check.check(ranges().take(3), others, phone(), 0)
        assertEquals(PositionReference.PHONE, state.reference)
        assertEquals(Result.MATCHES, state.systems[OrbitSystem.GPS]!!.result)
        assertEquals(Result.TOO_FEW_SATELLITES, state.systems[OrbitSystem.BEIDOU]!!.result)
        assertEquals(PositionReference.NONE, check.check(emptyList(), others, null, 2).reference)
    }

    @Test
    fun range_beidouTravelsLonger() {
        val week = 604_800_000_000_000L
        val received = 50_000_000_000_000L
        val sent = received - 130_000_000L
        assertNull(PositionCheck.range(received, 0.0, sent, week))
        val far = PositionCheck.range(
            received, 0.0, sent, week, PositionCheck.MAX_TRAVEL_BEIDOU_NANOS
        )!!
        assertEquals(0.13 * OrbitData.LIGHT_SPEED, far.second, 1e-3)
        // A period shorter than the travel time gives no distance
        assertNull(
            PositionCheck.range(
                received, 0.0, 0, 100_000_000L, PositionCheck.MAX_TRAVEL_BEIDOU_NANOS
            )
        )
    }
}
