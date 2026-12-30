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
package com.android.gpstest.ui.signalcheck

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.gpstest.R
import com.android.gpstest.library.data.OsnmaUiState
import com.android.gpstest.library.galservices.GalileoServicesState
import com.android.gpstest.library.model.SatelliteStatus
import com.android.gpstest.library.orbit.OrbitCheckState
import com.android.gpstest.library.orbit.PositionCheckState
import com.android.gpstest.library.orbit.SystemPositionsState
import com.android.gpstest.library.osnma.OsnmaMainState
import com.android.gpstest.library.osnma.totalRepairs
import com.android.gpstest.library.signalcheck.CrossCheckState
import com.android.gpstest.library.signalcheck.SignalCheckLine
import com.android.gpstest.library.signalcheck.SignalCheckLine.Level
import com.android.gpstest.library.signalcheck.SignalCheckLine.Topic
import com.android.gpstest.library.signalcheck.SignalCheckSummary
import com.android.gpstest.library.signalcheck.SignalStrengthState
import com.android.gpstest.ui.components.Card
import com.android.gpstest.ui.components.ChipColors
import com.android.gpstest.ui.components.StatusChip
import com.android.gpstest.ui.status.crossCheckSummary
import com.android.gpstest.ui.status.hazardName
import com.android.gpstest.ui.status.osnmaShown
import com.android.gpstest.ui.status.positionResult
import com.android.gpstest.ui.status.sbasSystemName
import com.android.gpstest.ui.status.systemName

/**
 * The results of all signal checks in a few lines, on the Status screen. Problems come first.
 * A tap opens the Signal check screen with the details.
 *
 * @param sbas the SBAS satellites the phone receives
 */
@Composable
fun SignalCheckCard(
    osnma: OsnmaUiState,
    services: GalileoServicesState,
    position: PositionCheckState,
    orbits: OrbitCheckState,
    sbas: List<SatelliteStatus>,
    systems: SystemPositionsState = SystemPositionsState(),
    strength: SignalStrengthState = SignalStrengthState(),
    cross: CrossCheckState = CrossCheckState(),
    onOpen: () -> Unit
) {
    val shown = osnmaShown(osnma)
    val all = SignalCheckSummary.lines(
        osnma = if (shown) osnma.cardState.main else null,
        failedSatellites = osnma.status?.recentFailures()?.size ?: 0,
        phoneClockOffsetMillis = osnma.phoneClockOffsetMillis,
        services = services,
        position = position,
        orbits = orbits,
        repairs = osnma.status?.repairs?.totalRepairs ?: 0,
        sbasInView = sbas.isNotEmpty(),
        sbasUsed = sbas.any { it.usedInFix },
        systems = systems,
        strength = strength,
        cross = cross
    )
    val lines = SignalCheckSummary.short(all)
    if (lines.isEmpty()) return
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(5.dp)
            .clickable(role = Role.Button, onClick = onOpen),
        elevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.signal_check_title),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Text(
                    text = stringResource(R.string.signal_check_details),
                    fontSize = 13.sp,
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f)
                )
            }
            lines.forEach { line ->
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    Text(text = label(line.topic, sbas), fontSize = 13.sp)
                    StatusChip(
                        value(
                            line, osnma, services, position, orbits, sbas, systems, strength, cross
                        ),
                        when (line.level) {
                            Level.PROBLEM -> ChipColors.Red
                            Level.ATTENTION -> ChipColors.Amber
                            Level.GOOD -> ChipColors.Green
                            Level.NEUTRAL -> ChipColors.Gray
                        }
                    )
                }
            }
        }
    }
}

/** The system the phone uses or receives, e.g. "EGNOS" */
@Composable
internal fun sbasName(sbas: List<SatelliteStatus>): String =
    stringResource(sbasSystemName((sbas.firstOrNull { it.usedInFix } ?: sbas.first()).sbasType))

@Composable
internal fun label(topic: Topic, sbas: List<SatelliteStatus>): String = when (topic) {
    Topic.OSNMA -> stringResource(R.string.signal_check_line_osnma)
    Topic.POSITION -> stringResource(R.string.signal_check_line_position)
    Topic.TIME -> stringResource(R.string.verified_time_label_phone)
    Topic.ORBITS -> stringResource(R.string.orbit_check_section)
    Topic.SYSTEMS -> stringResource(R.string.signal_check_line_systems)
    Topic.STRENGTH -> stringResource(R.string.signal_strength_title)
    Topic.CROSS_CHECK -> stringResource(R.string.cross_check_title)
    // The system the phone receives: EGNOS, WAAS, ...
    Topic.SBAS -> stringResource(
        R.string.signal_check_line_sbas,
        sbasName(sbas)
    )
    Topic.WARNINGS -> stringResource(R.string.signal_check_line_warnings)
    Topic.PAGES -> stringResource(R.string.signal_check_line_pages)
    Topic.REPAIRS -> stringResource(R.string.signal_check_line_repairs)
}

@Composable
internal fun value(
    line: SignalCheckLine,
    osnma: OsnmaUiState,
    services: GalileoServicesState,
    position: PositionCheckState,
    orbits: OrbitCheckState,
    sbas: List<SatelliteStatus>,
    systems: SystemPositionsState,
    strength: SignalStrengthState,
    cross: CrossCheckState
): String = when (line.topic) {
    Topic.OSNMA -> {
        val failed = osnma.status?.recentFailures()?.size ?: 0
        when {
            osnma.cardState.main == OsnmaMainState.ALERT -> stringResource(R.string.osnma_chip_alert)
            osnma.cardState.main == OsnmaMainState.DONT_USE ->
                stringResource(R.string.osnma_chip_dont_use)
            failed > 0 -> stringResource(R.string.signal_check_osnma_failed, failed)
            osnma.cardState.main == OsnmaMainState.TIME_NOT_VERIFIED ->
                stringResource(R.string.osnma_chip_time)
            osnma.cardState.main == OsnmaMainState.AUTHENTICATED -> stringResource(
                R.string.signal_check_satellites, osnma.status?.authenticatedSatellites?.size ?: 0
            )
            osnma.cardState.main == OsnmaMainState.IN_PROGRESS ->
                stringResource(R.string.osnma_chip_waiting)
            else -> stringResource(R.string.osnma_chip_no_data)
        }
    }
    Topic.POSITION -> positionResult(position)
    // Those that differ, or what there is
    Topic.SYSTEMS -> {
        val differing = systems.systems.filterValues {
            it.result == PositionCheckState.Result.DIFFERS
        }
        differing.ifEmpty { systems.systems }.map { (system, state) ->
            stringResource(systemName(system)) + " " + positionResult(state).lowercase()
        }.joinToString(" · ")
    }
    Topic.STRENGTH -> stringResource(
        when {
            strength.strongSignal -> R.string.signal_check_strength_strong
            strength.tooEven -> R.string.signal_check_strength_even
            else -> R.string.signal_check_row_strength_usual
        }
    )
    Topic.CROSS_CHECK -> crossCheckSummary(cross)
    Topic.TIME -> stringResource(
        R.string.signal_check_time, (osnma.phoneClockOffsetMillis ?: 0) / 1000.0
    )
    Topic.ORBITS -> stringResource(R.string.signal_check_orbit_jumps, orbits.jumps.size)
    Topic.SBAS -> stringResource(
        if (sbas.any { it.usedInFix }) R.string.signal_check_sbas_used
        else R.string.signal_check_sbas_in_view
    )
    Topic.WARNINGS -> services.activeWarnings.firstOrNull()?.let { hazardName(it.camf) }
        ?: stringResource(R.string.signal_check_no_warnings)
    Topic.PAGES -> stringResource(R.string.signal_check_percent, services.receptionPercent ?: 0)
    Topic.REPAIRS -> {
        val gained = osnma.repairComparison?.gained.orEmpty().size
        val repairs = osnma.status?.repairs?.totalRepairs ?: 0
        when {
            gained > 0 -> stringResource(R.string.signal_check_repairs_verified, gained)
            repairs > 0 -> stringResource(R.string.osnma_repairs_chip, repairs)
            else -> stringResource(R.string.osnma_repairs_chip_none)
        }
    }
}
