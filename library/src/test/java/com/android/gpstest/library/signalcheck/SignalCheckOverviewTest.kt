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

import com.android.gpstest.library.osnma.OsnmaMainState
import com.android.gpstest.library.signalcheck.SignalCheckLine.Level
import com.android.gpstest.library.signalcheck.SignalCheckLine.Topic
import org.junit.Assert.assertEquals
import org.junit.Test

class SignalCheckOverviewTest {

    private val good = listOf(
        SignalCheckLine(Topic.OSNMA, Level.GOOD),
        SignalCheckLine(Topic.POSITION, Level.NEUTRAL),
        SignalCheckLine(Topic.PAGES, Level.ATTENTION),
        SignalCheckLine(Topic.WARNINGS, Level.NEUTRAL)
    )

    private fun verdict(
        lines: List<SignalCheckLine>, osnma: OsnmaMainState? = OsnmaMainState.AUTHENTICATED
    ) = SignalCheckOverview.verdict(lines, osnma)

    @Test
    fun verdict_poorReceptionIsNoProblem() = assertEquals(SignalCheckVerdict.OK, verdict(good))

    @Test
    fun verdict_nothingVerifiedYet() = assertEquals(
        SignalCheckVerdict.CHECKING,
        verdict(good.drop(1) + SignalCheckLine(Topic.OSNMA, Level.NEUTRAL), OsnmaMainState.IN_PROGRESS)
    )

    /** An emergency warning says nothing against the signals; a problem with them is more urgent */
    @Test
    fun verdict_emergencyAndProblem() {
        val warning = good + SignalCheckLine(Topic.WARNINGS, Level.PROBLEM)
        assertEquals(SignalCheckVerdict.EMERGENCY, verdict(warning))
        assertEquals(
            SignalCheckVerdict.PROBLEM,
            verdict(warning + SignalCheckLine(Topic.POSITION, Level.PROBLEM))
        )
    }

    @Test
    fun verdict_withoutGalileoPages() {
        assertEquals(SignalCheckVerdict.LIMITED, verdict(emptyList(), null))
        // An orbit jump of a GPS satellite is found without them, too
        assertEquals(
            SignalCheckVerdict.PROBLEM,
            verdict(listOf(SignalCheckLine(Topic.ORBITS, Level.PROBLEM)), null)
        )
    }

    @Test
    fun level_isTheMostSeriousOfTheSection() {
        val lines = good + SignalCheckLine(Topic.TIME, Level.ATTENTION)
        val systems = lines + SignalCheckLine(Topic.SYSTEMS, Level.GOOD) +
            SignalCheckLine(Topic.STRENGTH, Level.ATTENTION)
        assertEquals(
            Level.ATTENTION, SignalCheckOverview.level(SignalCheckSection.OTHER_SYSTEMS, systems)
        )
        assertEquals(Level.ATTENTION, SignalCheckOverview.level(SignalCheckSection.GALILEO, lines))
        assertEquals(Level.NEUTRAL, SignalCheckOverview.level(SignalCheckSection.CORRECTION, lines))
    }

    /** Pages and repairs are only the way to a verified satellite */
    @Test
    fun level_galileoIsAboutVerifiedSatellites() {
        fun level(osnma: Level, pages: Level) = SignalCheckOverview.level(
            SignalCheckSection.GALILEO,
            listOf(
                SignalCheckLine(Topic.OSNMA, osnma), SignalCheckLine(Topic.PAGES, pages),
                SignalCheckLine(Topic.REPAIRS, Level.GOOD)
            )
        )
        assertEquals(Level.GOOD, level(Level.GOOD, Level.GOOD))
        // Missing pages are worth a look, also while satellites are verified
        assertEquals(Level.ATTENTION, level(Level.GOOD, Level.ATTENTION))
        assertEquals(Level.PROBLEM, level(Level.PROBLEM, Level.ATTENTION))
        assertEquals(Level.NEUTRAL, level(Level.NEUTRAL, Level.GOOD))
        // A position or time that differs is a matter of this row as well
        for ((topic, serious) in listOf(
            Topic.POSITION to Level.PROBLEM, Topic.TIME to Level.ATTENTION
        )) {
            assertEquals(
                serious,
                SignalCheckOverview.level(
                    SignalCheckSection.GALILEO,
                    listOf(
                        SignalCheckLine(Topic.OSNMA, Level.GOOD), SignalCheckLine(topic, serious)
                    )
                )
            )
        }
        assertEquals(Level.ATTENTION, level(Level.NEUTRAL, Level.ATTENTION))
        assertEquals(Level.PROBLEM, level(Level.PROBLEM, Level.GOOD))
        assertEquals(
            Level.NEUTRAL, SignalCheckOverview.level(SignalCheckSection.GALILEO, emptyList())
        )
    }

    /** Every topic has a place on the screen, and only one */
    @Test
    fun sections_coverAllTopics() = assertEquals(
        Topic.values().toList().sorted(),
        SignalCheckSection.values().flatMap { it.topics.toList() }.sorted()
    )
}
