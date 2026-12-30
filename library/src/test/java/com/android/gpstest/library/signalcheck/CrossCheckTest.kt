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

import com.android.gpstest.library.signalcheck.CrossCheckResult.DIFFERS
import com.android.gpstest.library.signalcheck.CrossCheckResult.MATCHES
import com.android.gpstest.library.signalcheck.CrossCheckResult.UNAVAILABLE
import com.android.gpstest.library.signalcheck.CrossCheckResult.WAITING
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossCheckTest {

    /** What GNSS and the other sources say in a second */
    private class Now(
        val latitude: Double = 45.0,
        val speed: Double = 0.0,
        val altitude: Double = 500.0,
        val verticalAccuracy: Double = 4.0,
        val internet: Long? = 100,
        val networkLatitude: Double? = 45.0,
        val networkAccuracy: Double = 25.0,
        val shake: Double = 0.01,
        val airAltitude: Double = 500.0
    )

    private val check = CrossCheck(hasMotionSensor = true, hasBarometer = true)
    private var seconds = 1_000

    /** @return the state after [count] more seconds */
    private fun run(count: Int, now: (Int) -> Now): CrossCheckState {
        var state = CrossCheckState()
        repeat(count) { i ->
            val t = seconds++ * 1000L
            val n = now(i)
            check.onFix(
                GnssFix(t, n.latitude, 10.0, 4.0, n.speed, 0.3, n.altitude, n.verticalAccuracy),
                n.internet
            )
            if (n.networkLatitude != null && i % 20 == 0) {
                check.onNetworkPosition(t, n.networkLatitude, 10.0, n.networkAccuracy)
            }
            for (k in 0 until 50) {
                check.onAcceleration(t + k * 20, 9.81 + if (k % 2 == 0) n.shake else -n.shake)
            }
            check.onPressure(t, 1013.25 * Math.pow(1 - n.airAltitude / 44_330.0, 5.255))
            state = check.state(t + 999)
        }
        return state
    }

    private fun CrossCheckState.all() =
        listOf(position.result, movement?.result, altitude?.result, time.result)

    @Test
    fun lyingStill_allFit() {
        assertEquals(listOf(MATCHES, WAITING, WAITING, MATCHES), run(10) { Now() }.all())
        val state = run(300) { Now() }
        assertEquals(List(4) { MATCHES }, state.all())
        assertEquals(4, state.fitting)
        assertEquals(Motion.STILL, state.movement?.motion)
        assertFalse(state.problem)
    }

    @Test
    fun position_farAwayOnlyIfItLasts() {
        // 0.01 degrees are 1.1 km
        run(20) { Now() }
        val soon = run(30) { Now(latitude = 45.01) }
        assertEquals(WAITING, soon.position.result)
        assertEquals(1_112.0, soon.position.distanceMeters!!, 1.0)
        assertEquals(DIFFERS, run(40) { Now(latitude = 45.01) }.position.result)
        assertEquals(MATCHES, run(20) { Now() }.position.result)
        // Only cell towers: 1.1 km are nothing unusual with an accuracy of 800 m
        assertEquals(
            MATCHES,
            run(100) { Now(latitude = 45.01, networkAccuracy = 800.0) }.position.result
        )
    }

    /** At 100 km/h a position that's 10 s old is almost 300 m behind */
    @Test
    fun position_allowsForTheSpeed() = assertEquals(
        MATCHES,
        run(100) { Now(latitude = 45.0065, speed = 28.0, shake = 0.3) }.position.result
    )

    @Test
    fun position_withoutNetwork() {
        assertEquals(WAITING, run(50) { Now(networkLatitude = null) }.position.result)
        val state = run(30) { Now(networkLatitude = null) }
        assertEquals(UNAVAILABLE, state.position.result)
        assertEquals(1, state.unavailable)
        // The last comparison counts for two minutes
        run(10) { Now() }
        assertEquals(MATCHES, run(100) { Now(networkLatitude = null) }.position.result)
        assertEquals(UNAVAILABLE, run(40) { Now(networkLatitude = null) }.position.result)
    }

    @Test
    fun movement_onlyDrivingWithoutAnyShakeDiffers() {
        run(60) { Now() }
        assertEquals(MATCHES, run(20) { Now(speed = 14.0) }.movement?.result)
        assertEquals(DIFFERS, run(30) { Now(speed = 14.0) }.movement?.result)
        // A bump every 30 seconds is enough for a real drive
        assertEquals(
            MATCHES,
            run(90) { Now(speed = 14.0, shake = if (it % 30 == 0) 0.2 else 0.02) }.movement?.result
        )
        // GNSS noise while the phone lies still, and a phone that's shaken while GNSS stands
        assertEquals(MATCHES, run(60) { Now(speed = 1.5) }.movement?.result)
        val held = run(60) { Now(speed = 0.0, shake = 1.0) }.movement
        assertEquals(MATCHES, held?.result)
        assertEquals(Motion.MOVING, held?.motion)
    }

    @Test
    fun altitude_comparesOnlyTheChange() {
        // The weather makes the absolute height wrong
        assertEquals(MATCHES, run(200) { Now(airAltitude = 420.0) }.altitude?.result)
        // Up a hill: both climb
        val hill = run(300) { Now(altitude = 500.0 + it, airAltitude = 420.0 + it) }.altitude!!
        assertEquals(MATCHES, hill.result)
        assertEquals(280.0, hill.gnssChangeMeters!!, 2.0)
        assertEquals(280.0, hill.barometerChangeMeters!!, 2.0)
        assertEquals(300, hill.seconds)
        // Only GNSS climbs
        assertEquals(DIFFERS, run(200) { Now(altitude = 800.0 + it) }.altitude?.result)
    }

    @Test
    fun altitude_toleratesPoorAccuracyAndPlanes() {
        run(150) { Now(verticalAccuracy = 20.0) }
        val noisy = run(150) { Now(altitude = 570.0, verticalAccuracy = 20.0) }
        assertEquals(MATCHES, noisy.altitude?.result)
        // The cabin's pressure says nothing about the height
        assertEquals(
            WAITING,
            run(250) { Now(altitude = 500.0 + 10 * it, speed = 200.0, shake = 0.1) }.altitude?.result
        )
    }

    @Test
    fun time_differsAndUnavailable() {
        assertEquals(WAITING, run(20) { Now(internet = 60_000) }.time.result)
        val state = run(20) { Now(internet = 60_000) }.time
        assertEquals(CrossTime(DIFFERS, 60_000), state)
        assertEquals(MATCHES, run(1) { Now(internet = -3_000) }.time.result)
        assertEquals(UNAVAILABLE, run(1) { Now(internet = null) }.time.result)
    }

    /** A position that moves away while the phone lies on the table */
    @Test
    fun forgedDrive_isAProblem() {
        run(200) { Now() }
        val state = run(120) { Now(latitude = 45.0 + it * 0.00025, speed = 28.0) }
        assertEquals(listOf(DIFFERS, DIFFERS, MATCHES, MATCHES), state.all())
        assertTrue(state.problem)
    }

    @Test
    fun missingSensorsAndNoFix() {
        val bare = CrossCheck(hasMotionSensor = false, hasBarometer = false).state(0)
        assertNull(bare.movement)
        assertNull(bare.altitude)
        assertEquals(0, bare.fitting + bare.differing + bare.unavailable)
        // Without a fix there's nothing to compare, whatever the network knows
        run(100) { Now() }
        val later = check.state(seconds * 1000L + 200_000)
        assertEquals(listOf(WAITING, WAITING, WAITING, WAITING), later.all())
    }
}
