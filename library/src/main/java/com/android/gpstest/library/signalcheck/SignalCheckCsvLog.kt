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
import com.android.gpstest.library.galservices.RescueReply
import com.android.gpstest.library.orbit.OrbitCheckState
import com.android.gpstest.library.orbit.OrbitSystem
import com.android.gpstest.library.orbit.PositionCheckState
import com.android.gpstest.library.orbit.SystemPositions
import com.android.gpstest.library.orbit.SystemPositionsState
import com.android.gpstest.library.osnma.IssueResult
import com.android.gpstest.library.osnma.KnownIssue
import com.android.gpstest.library.osnma.OsnmaOptimizationStats
import com.android.gpstest.library.osnma.RepairComparisonState
import java.util.Locale

/** Everything the log records contain */
class SignalCheckData(
    val services: GalileoServicesState,
    val position: PositionCheckState,
    val orbits: OrbitCheckState,
    val repairs: OsnmaOptimizationStats?,
    /** Satellites verified thanks to repaired words */
    val repairedSatellites: List<Int>,
    /** Results with and without the repair, or null if there are none yet */
    val comparison: RepairComparisonState?,
    val verifiedUtcMillis: Long?,
    val phoneClockOffsetMillis: Long?,
    val issues: Map<KnownIssue, IssueResult>,
    val systems: SystemPositionsState = SystemPositionsState(),
    val strength: SignalStrengthState = SignalStrengthState(),
    val cross: CrossCheckState = CrossCheckState()
)

/**
 * Writes the results of the Signal check screen to the CSV log, so a log alone shows what the
 * app showed. The format is described in GALILEO-SERVICES.md. Neither positions nor beacon IDs
 * are written, only differences and counts.
 */
class SignalCheckCsvLog {
    private var lastMillis: Long? = null
    private val warnings = HashSet<String>()
    private var issues = emptyMap<KnownIssue, IssueResult>()

    /**
     * @param elapsedMillis a monotonic clock reading, for the interval
     * @param utcMillis time written to the records
     * @return the records to log now: most of them every 30 s, new warnings right away, and the
     * known issues when one of their states changes
     */
    fun records(data: SignalCheckData, elapsedMillis: Long, utcMillis: Long): List<String> {
        val records = ArrayList<String>()
        for (w in data.services.warnings) {
            val hex = w.camf.toByteArray().joinToString("") { "%02x".format(it) }
            if (warnings.add(hex)) {
                val from = w.satellites.sorted().joinToString(";") { "E%02d".format(it) }
                records += row("EWSS_WARNING", utcMillis, from, hex)
            }
        }
        val states = data.issues.mapValues { it.value.state }
        if (states != issues.mapValues { it.value.state }) {
            data.issues.forEach { (issue, r) ->
                if (issues[issue]?.state != r.state) {
                    records += row(
                        "KNOWN_ISSUE", utcMillis, issue.name, r.state, r.checked, r.found
                    )
                }
            }
            issues = data.issues
        }
        val last = lastMillis
        if (last != null && elapsedMillis - last < INTERVAL_MILLIS) return records
        lastMillis = elapsedMillis

        val s = data.services
        records += row(
            "GALILEO_PAGES", utcMillis, s.receptionPercent,
            s.reception.joinToString(";") { "E%02d:%d/%d".format(it.svn, it.received, it.expected) },
            // The last finished minute
            s.receptionHistory.lastOrNull()?.percent,
            s.receptionHistory.lastOrNull()?.let { if (it.screenOff) 1 else 0 },
            s.receptionHistory.lastOrNull()?.let { if (it.moving) 1 else 0 }
        )
        records += row(
            "RESCUE_REPLIES", utcMillis,
            s.replies[RescueReply.Service.TEST] ?: 0,
            s.replies[RescueReply.Service.ACKNOWLEDGEMENT] ?: 0,
            s.replies[RescueReply.Service.OTHER] ?: 0,
            s.beaconsAnswered
        )
        val p = data.position
        records += row(
            "POSITION_CHECK", utcMillis, p.result, names(p.satellites), meters(p.distanceMeters),
            meters(p.heightDifferenceMeters), meters(p.accuracyMeters)
        )
        if (data.systems.systems.isNotEmpty()) {
            records += row(
                "SYSTEM_POSITIONS", utcMillis, data.systems.reference,
                *SystemPositions.SYSTEMS.flatMap { system ->
                    val state = data.systems.systems[system]
                    listOf<Any?>(state?.result, state?.satellites?.size, meters(state?.distanceMeters))
                }.toTypedArray()
            )
        }
        if (data.strength.known) {
            records += row(
                "SIGNAL_STRENGTH", utcMillis, meters(data.strength.gainChangeDb),
                meters(data.strength.spreadDb), data.strength.satellites,
                if (data.strength.strongSignal) 1 else 0, if (data.strength.tooEven) 1 else 0
            )
        }
        val c = data.cross
        records += row(
            "CROSS_CHECK", utcMillis,
            c.position.result, meters(c.position.distanceMeters),
            meters(c.position.gnssAccuracyMeters), meters(c.position.networkAccuracyMeters),
            c.movement?.result, meters(c.movement?.speedMps),
            c.movement?.shake?.let { String.format(Locale.ROOT, "%.3f", it) },
            c.altitude?.result, meters(c.altitude?.gnssChangeMeters),
            meters(c.altitude?.barometerChangeMeters), c.altitude?.seconds,
            c.time.result, c.time.differenceMillis
        )
        val o = data.orbits
        records += row(
            "ORBIT_CHECK", utcMillis,
            o.satellites[OrbitSystem.GALILEO] ?: 0,
            o.satellites[OrbitSystem.GPS] ?: 0,
            o.satellites[OrbitSystem.BEIDOU] ?: 0,
            o.comparisons, meters(o.largestMeters),
            o.jumps.joinToString(";") {
                it.system.letter + "%02d:%s:%s".format(
                    it.svid, meters(it.orbitMeters), meters(it.clockMeters)
                )
            }
        )
        data.repairs?.let {
            records += row(
                "OSNMA_REPAIRS", utcMillis, it.rsWordsRepaired, it.dsmHeadersInferred,
                it.teslaKeysSearched, it.krootVerifiedWithoutPadding, it.dsmBytesEvicted,
                names(data.repairedSatellites)
            )
        }
        data.comparison?.let {
            records += row(
                "REPAIR_COMPARISON", utcMillis, names(it.withRepair), names(it.withoutRepair),
                it.firstWithSeconds, it.firstWithoutSeconds
            )
            records += row(
                "ORBIT_REPAIR", utcMillis, it.orbits.sets, it.orbits.earlier,
                it.orbits.typicalSecondsEarlier, it.orbits.onlyByRepair, it.orbits.notReceived,
                it.orbits.rebuilt
            )
        }
        if (data.verifiedUtcMillis != null) {
            records += row(
                "VERIFIED_TIME", utcMillis, data.verifiedUtcMillis, data.phoneClockOffsetMillis
            )
        }
        return records
    }

    /** After tracking stopped, everything is written again */
    fun reset() {
        lastMillis = null
        warnings.clear()
        issues = emptyMap()
    }

    private fun names(svns: List<Int>) = svns.sorted().joinToString(";") { "E%02d".format(it) }

    private fun meters(value: Double?): String? =
        value?.let { String.format(Locale.ROOT, "%.2f", it) }

    private fun row(vararg fields: Any?): String = fields.joinToString(",") { it?.toString() ?: "" }

    companion object {
        const val INTERVAL_MILLIS = 30_000L

        /** Description of the records for the head of the log file */
        @JvmField
        val FORMAT = listOf(
            "GALILEO_PAGES,UnixTimeMillis,Percent5Min,ReceivedOfExpectedPerSatellite," +
                "PercentLastMinute,ScreenOffLastMinute,MovingLastMinute",
            "RESCUE_REPLIES,UnixTimeMillis,Tests,Acknowledgements,Other,BeaconsAnswered",
            "EWSS_WARNING,UnixTimeMillis,Satellites,CamfHex",
            "POSITION_CHECK,UnixTimeMillis,Result,Satellites,DistanceMeters," +
                "HeightDifferenceMeters,ExpectedErrorMeters",
            "SYSTEM_POSITIONS,UnixTimeMillis,ComparedWith,GpsResult,GpsSatellites," +
                "GpsDistanceMeters,BeiDouResult,BeiDouSatellites,BeiDouDistanceMeters",
            "SIGNAL_STRENGTH,UnixTimeMillis,GainChangeDb,SpreadDb,Satellites,StrongSignal,TooEven",
            "CROSS_CHECK,UnixTimeMillis,PositionResult,PositionDistanceMeters," +
                "GnssAccuracyMeters,NetworkAccuracyMeters,MovementResult,GnssSpeedMps," +
                "ShakeMps2,AltitudeResult,GnssChangeMeters,BarometerChangeMeters," +
                "AltitudeSeconds,TimeResult,GnssMinusInternetMillis",
            "ORBIT_CHECK,UnixTimeMillis,Galileo,Gps,BeiDou,Comparisons,LargestMeters," +
                "JumpsOrbitAndClockMeters",
            "OSNMA_REPAIRS,UnixTimeMillis,Words,RootKeyParts,TeslaKeys,RootKeysWithoutPadding," +
                "BytesDropped,VerifiedThanksTo",
            "REPAIR_COMPARISON,UnixTimeMillis,VerifiedWithRepair,VerifiedWithoutRepair," +
                "FirstWithRepairSeconds,FirstWithoutRepairSeconds",
            "ORBIT_REPAIR,UnixTimeMillis,DataSets,CompleteEarlier,TypicalSecondsEarlier," +
                "OnlyByRepair,BlocksNotReceived,BlocksRebuilt",
            "VERIFIED_TIME,UnixTimeMillis,UtcMillis,PhoneClockAheadMillis",
            "KNOWN_ISSUE,UnixTimeMillis,Issue,State,Checked,Found"
        )
    }
}
