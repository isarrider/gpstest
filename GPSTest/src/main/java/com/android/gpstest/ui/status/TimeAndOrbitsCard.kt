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
package com.android.gpstest.ui.status

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.android.gpstest.R
import com.android.gpstest.library.data.OsnmaUiState
import com.android.gpstest.library.orbit.OrbitCheckState
import com.android.gpstest.library.orbit.OrbitSystem
import com.android.gpstest.library.signalcheck.SignalCheckSummary
import com.android.gpstest.ui.components.CardRow
import com.android.gpstest.ui.components.CardSection
import com.android.gpstest.ui.components.CardTextColors
import com.android.gpstest.ui.components.ChipColors
import com.android.gpstest.ui.components.FoldableCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

/** Remembers whether the card is expanded while the app runs */
private var timeAndOrbitsExpanded = true

/** The time from authenticated Galileo data, and whether new orbit data fits the earlier one */
@Composable
fun TimeAndOrbitsCard(osnma: OsnmaUiState, orbits: OrbitCheckState) {
    var expanded by remember { mutableStateOf(timeAndOrbitsExpanded) }
    val clockOff = osnma.phoneClockOffsetMillis
        ?.let { abs(it) > SignalCheckSummary.PHONE_CLOCK_OK_MILLIS } == true
    val (chip, color) = when {
        orbits.jumps.isNotEmpty() -> R.string.time_orbits_chip_jump to ChipColors.Red
        clockOff -> R.string.time_orbits_chip_clock to ChipColors.Amber
        osnma.verifiedUtcMillis == null && orbits.largestMeters == null ->
            R.string.poscheck_chip_waiting to ChipColors.Gray
        else -> R.string.time_orbits_chip_ok to ChipColors.Green
    }
    FoldableCard(
        title = stringResource(R.string.time_orbits_title),
        chip = stringResource(chip),
        chipColor = color,
        summary = "",
        expanded = expanded,
        onToggle = {
            expanded = !expanded
            timeAndOrbitsExpanded = expanded
        }
    ) {
        VerifiedTime(osnma, clockOff)
        OrbitCheck(orbits)
    }
}

/** The time from Galileo and how the phone's clock compares */
@Composable
private fun VerifiedTime(state: OsnmaUiState, clockOff: Boolean) {
    CardSection(stringResource(R.string.verified_time_section))
    val utc = state.verifiedUtcMillis
    if (utc == null) {
        CardRow(
            stringResource(R.string.verified_time_label_utc),
            stringResource(R.string.verified_time_waiting)
        )
        return
    }
    val format = remember {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
    }
    CardRow(
        stringResource(R.string.verified_time_label_utc),
        format.format(Date(utc)),
        color = CardTextColors.Green
    )
    val offset = state.phoneClockOffsetMillis ?: return
    CardRow(
        stringResource(R.string.verified_time_label_phone),
        stringResource(R.string.verified_time_phone_value, offset / 1000.0),
        color = if (clockOff) CardTextColors.Amber else CardTextColors.Green
    )
}

/** Whether new orbit data continues the earlier one, for all systems (see OrbitMonitor) */
@Composable
private fun OrbitCheck(orbits: OrbitCheckState) {
    CardSection(stringResource(R.string.orbit_check_section))
    if (orbits.satellites.isNotEmpty()) {
        CardRow(
            stringResource(R.string.orbit_check_label_satellites),
            listOf(
                OrbitSystem.GALILEO to R.string.orbit_check_galileo,
                OrbitSystem.GPS to R.string.orbit_check_gps,
                OrbitSystem.BEIDOU to R.string.orbit_check_beidou
            ).mapNotNull { (system, text) ->
                orbits.satellites[system]?.let { stringResource(text, it) }
            }.joinToString(" · ")
        )
    }
    val largest = orbits.largestMeters
    val jump = orbits.jumps.firstOrNull()
    CardRow(
        stringResource(R.string.orbit_check_label_jumps),
        when {
            jump != null -> stringResource(
                R.string.orbit_check_jump,
                orbits.jumps.size,
                jump.system.letter + "%02d".format(jump.svid),
                maxOf(jump.orbitMeters, jump.clockMeters).roundToInt()
            )
            largest == null -> stringResource(R.string.orbit_check_waiting)
            else -> stringResource(R.string.orbit_check_none, orbits.comparisons, largest)
        },
        color = when {
            jump != null -> CardTextColors.Red
            largest == null -> Color.Unspecified
            else -> CardTextColors.Green
        }
    )
}
