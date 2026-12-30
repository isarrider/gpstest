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

import com.android.gpstest.library.galservices.GalileoServicesState
import com.android.gpstest.library.galservices.SatelliteReception
import com.android.gpstest.library.orbit.OrbitCheckState
import com.android.gpstest.library.orbit.OrbitJump
import com.android.gpstest.library.orbit.OrbitSystem
import com.android.gpstest.library.orbit.PositionCheckState
import com.android.gpstest.library.orbit.PositionReference
import com.android.gpstest.library.orbit.SystemPositionsState
import com.android.gpstest.library.osnma.OsnmaMainState
import com.android.gpstest.library.signalcheck.SignalCheckLine.Level
import com.android.gpstest.library.signalcheck.SignalCheckLine.Topic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalCheckSummaryTest {

    private fun lines(
        osnma: OsnmaMainState? = OsnmaMainState.AUTHENTICATED,
        failed: Int = 0,
        clock: Long? = 200,
        percent: Int = 23,
        position: PositionCheckState.Result = PositionCheckState.Result.MATCHES,
        jumps: List<OrbitJump> = emptyList(),
        sbasInView: Boolean = true,
        sbasUsed: Boolean = false,
        repairs: Int = 0
    ) = SignalCheckSummary.lines(
        osnma, failed, clock,
        GalileoServicesState(reception = listOf(SatelliteReception(7, percent, 100))),
        PositionCheckState(position), OrbitCheckState(jumps = jumps), repairs,
        sbasInView, sbasUsed
    )

    @Test
    fun normalDay() {
        assertEquals(
            listOf(
                SignalCheckLine(Topic.OSNMA, Level.GOOD),
                SignalCheckLine(Topic.PAGES, Level.ATTENTION),
                // Also without any repair, so one sees that the app looks after it
                SignalCheckLine(Topic.REPAIRS, Level.NEUTRAL),
                SignalCheckLine(Topic.POSITION, Level.GOOD),
                SignalCheckLine(Topic.SBAS, Level.NEUTRAL),
                SignalCheckLine(Topic.WARNINGS, Level.NEUTRAL)
            ),
            lines()
        )
    }

    @Test
    fun repairsAreShown() {
        assertTrue(SignalCheckLine(Topic.REPAIRS, Level.GOOD) in lines(repairs = 2))
    }

    @Test
    fun problemsComeFirst() {
        val jump = OrbitJump(OrbitSystem.GPS, 5, 0.0, 900.0, 0.0)
        val all = lines(position = PositionCheckState.Result.DIFFERS, jumps = listOf(jump))
        assertEquals(listOf(Topic.POSITION, Topic.ORBITS), all.take(2).map { it.topic })
        assertTrue(all.drop(2).none { it.level == Level.PROBLEM })
        // Failed checks count even while other satellites are authenticated
        assertEquals(SignalCheckLine(Topic.OSNMA, Level.PROBLEM), lines(failed = 1).first())
        assertEquals(Level.PROBLEM, lines(osnma = OsnmaMainState.ALERT).first().level)
    }

    @Test
    fun onlyWhatApplies() {
        assertTrue(lines(sbasInView = false).none { it.topic == Topic.SBAS })
        assertTrue(lines().none { it.topic == Topic.TIME || it.topic == Topic.ORBITS })
        assertTrue(lines(clock = -5_000).any { it.topic == Topic.TIME })
        // OSNMA off, or no Galileo pages from this phone: only SBAS is left
        assertEquals(listOf(Topic.SBAS), lines(osnma = null, sbasUsed = true).map { it.topic })
        assertTrue(lines(osnma = null, sbasInView = false).isEmpty())
    }

    private fun others(
        gps: PositionCheckState.Result,
        beidou: PositionCheckState.Result = PositionCheckState.Result.MATCHES,
        strength: SignalStrengthState = SignalStrengthState(gainChangeDb = 1.0)
    ) = SignalCheckSummary.lines(
        null, 0, null, GalileoServicesState(), PositionCheckState(),
        OrbitCheckState(comparisons = 3, largestMeters = 2.0), 0, false, false,
        SystemPositionsState(
            PositionReference.PHONE,
            mapOf(
                OrbitSystem.GPS to PositionCheckState(gps),
                OrbitSystem.BEIDOU to PositionCheckState(beidou)
            )
        ),
        strength
    )

    @Test
    fun otherSystems() {
        val fine = others(PositionCheckState.Result.MATCHES)
        assertEquals(
            listOf(Topic.SYSTEMS, Topic.ORBITS, Topic.STRENGTH), fine.map { it.topic }
        )
        assertTrue(fine.all { it.level == Level.GOOD })
        // Good news stays on the Signal check screen
        assertTrue(SignalCheckSummary.short(fine).isEmpty())

        val forged = others(PositionCheckState.Result.DIFFERS)
        assertEquals(
            listOf(SignalCheckLine(Topic.SYSTEMS, Level.PROBLEM)), SignalCheckSummary.short(forged)
        )
        // The strength alone never makes a problem
        val even = others(
            PositionCheckState.Result.TOO_FEW_SATELLITES, PositionCheckState.Result.INCONCLUSIVE,
            SignalStrengthState(spreadDb = 0.5, satellites = 9, tooEven = true)
        )
        assertEquals(SignalCheckLine(Topic.SYSTEMS, Level.NEUTRAL), even.first())
        assertEquals(
            listOf(SignalCheckLine(Topic.STRENGTH, Level.ATTENTION)), SignalCheckSummary.short(even)
        )
    }

    /** One difference is a hint that stays on the Signal check screen, two are a problem */
    @Test
    fun crossCheck_oneIsAHintTwoAreAProblem() {
        fun of(position: CrossCheckResult, movement: CrossCheckResult) = SignalCheckSummary.lines(
            null, 0, null, GalileoServicesState(), PositionCheckState(), OrbitCheckState(), 0,
            sbasInView = false, sbasUsed = false,
            cross = CrossCheckState(CrossPosition(position), CrossMovement(movement))
        )
        assertTrue(of(CrossCheckResult.WAITING, CrossCheckResult.UNAVAILABLE).isEmpty())
        for ((position, level) in listOf(
            CrossCheckResult.UNAVAILABLE to Level.GOOD, CrossCheckResult.DIFFERS to Level.ATTENTION
        )) {
            val lines = of(position, CrossCheckResult.MATCHES)
            assertEquals(listOf(SignalCheckLine(Topic.CROSS_CHECK, level)), lines)
            assertTrue(SignalCheckSummary.short(lines).isEmpty())
        }
        val forged = of(CrossCheckResult.DIFFERS, CrossCheckResult.DIFFERS)
        assertEquals(listOf(SignalCheckLine(Topic.CROSS_CHECK, Level.PROBLEM)), forged)
        assertEquals(forged, SignalCheckSummary.short(forged))
        assertEquals(SignalCheckVerdict.PROBLEM, SignalCheckOverview.verdict(forged, null))
    }
}
