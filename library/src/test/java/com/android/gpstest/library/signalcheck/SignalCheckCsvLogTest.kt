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
import com.android.gpstest.library.galservices.ReceptionMinute
import com.android.gpstest.library.galservices.RescueReply
import com.android.gpstest.library.galservices.SatelliteReception
import com.android.gpstest.library.orbit.OrbitCheckState
import com.android.gpstest.library.orbit.OrbitSystem
import com.android.gpstest.library.orbit.PositionCheckState
import com.android.gpstest.library.osnma.IssueResult
import com.android.gpstest.library.osnma.IssueState
import com.android.gpstest.library.osnma.KnownIssue
import com.android.gpstest.library.osnma.OrbitRepairState
import com.android.gpstest.library.osnma.OsnmaOptimizationStats
import com.android.gpstest.library.osnma.RepairComparisonState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalCheckCsvLogTest {

    private fun data(issue: IssueState = IssueState.NOT_CHECKED) = SignalCheckData(
        services = GalileoServicesState(
            reception = listOf(
                SatelliteReception(7, 60, 150), SatelliteReception(29, 15, 150)
            ),
            receptionHistory = listOf(ReceptionMinute(5, 31, true, moving = true)),
            replies = mapOf(RescueReply.Service.TEST to 3)
        ),
        position = PositionCheckState(
            PositionCheckState.Result.MATCHES, listOf(7, 27, 29, 36), 14.236, -3.0, 20.5
        ),
        orbits = OrbitCheckState(mapOf(OrbitSystem.GALILEO to 6), 4, 0.081),
        repairs = OsnmaOptimizationStats(rsWordsRecovered = 12, dsmHeadersInferred = 7),
        repairedSatellites = listOf(34),
        comparison = RepairComparisonState(
            listOf(7, 34), listOf(7), 95, 340, OrbitRepairState(12, 7, 50, 1, 5, 1)
        ),
        verifiedUtcMillis = 1_000_000L,
        phoneClockOffsetMillis = 230L,
        issues = mapOf(KnownIssue.FILLER_WORDS to IssueResult(issue, 40, 5)),
        cross = CrossCheckState(
            CrossPosition(CrossCheckResult.MATCHES, 18.2, 4.0, 25.0),
            CrossMovement(CrossCheckResult.DIFFERS, 14.0, Motion.STILL, 0.0123),
            altitude = null,
            time = CrossTime(CrossCheckResult.UNAVAILABLE)
        )
    )

    @Test
    fun records_haveTheFieldsOfTheFormat() {
        val records = SignalCheckCsvLog().records(data(), 0, 99)
        assertEquals("GALILEO_PAGES,99,25,E07:60/150;E29:15/150,31,1,1", records.of("GALILEO_PAGES"))
        assertEquals("RESCUE_REPLIES,99,3,0,0,0", records.of("RESCUE_REPLIES"))
        assertEquals(
            "POSITION_CHECK,99,MATCHES,E07;E27;E29;E36,14.24,-3.00,20.50",
            records.of("POSITION_CHECK")
        )
        assertEquals(
            "CROSS_CHECK,99,MATCHES,18.20,4.00,25.00,DIFFERS,14.00,0.012,,,,,UNAVAILABLE,",
            records.of("CROSS_CHECK")
        )
        assertEquals("ORBIT_CHECK,99,6,0,0,4,0.08,", records.of("ORBIT_CHECK"))
        assertEquals("OSNMA_REPAIRS,99,12,7,0,0,0,E34", records.of("OSNMA_REPAIRS"))
        assertEquals("REPAIR_COMPARISON,99,E07;E34,E07,95,340", records.of("REPAIR_COMPARISON"))
        assertEquals("ORBIT_REPAIR,99,12,7,50,1,5,1", records.of("ORBIT_REPAIR"))
        assertEquals("VERIFIED_TIME,99,1000000,230", records.of("VERIFIED_TIME"))
        assertEquals("KNOWN_ISSUE,99,FILLER_WORDS,NOT_CHECKED,40,5", records.of("KNOWN_ISSUE"))
        // As many fields as the description in the head of the file says
        for (record in records) {
            val format = SignalCheckCsvLog.FORMAT.first {
                it.substringBefore(',') == record.substringBefore(',')
            }
            assertEquals(record, format.count { it == ',' }, record.count { it == ',' })
        }
    }

    private fun List<String>.of(name: String) = single { it.startsWith("$name,") }

    @Test
    fun records_every30SecondsAndIssuesOnChange() {
        val log = SignalCheckCsvLog()
        assertTrue(log.records(data(), 0, 0).isNotEmpty())
        assertTrue(log.records(data(), 29_000, 0).isEmpty())
        // An issue that shows up is written right away, but only once
        assertEquals(
            listOf("KNOWN_ISSUE,0,FILLER_WORDS,DETECTED,40,5"),
            log.records(data(IssueState.DETECTED), 29_500, 0)
        )
        val next = log.records(data(IssueState.DETECTED), 30_000, 0)
        assertTrue(next.isNotEmpty() && next.none { it.startsWith("KNOWN_ISSUE") })
        log.reset()
        assertTrue(log.records(data(), 31_000, 0).isNotEmpty())
    }
}
