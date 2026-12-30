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

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.android.gpstest.R
import com.android.gpstest.library.orbit.OrbitCheckState
import com.android.gpstest.library.orbit.OrbitSystem
import com.android.gpstest.library.orbit.PositionCheckState.Result
import com.android.gpstest.library.orbit.PositionReference
import com.android.gpstest.library.orbit.SystemPositions
import com.android.gpstest.library.orbit.SystemPositionsState
import com.android.gpstest.library.signalcheck.SignalStrengthCheck
import com.android.gpstest.library.signalcheck.SignalStrengthState
import com.android.gpstest.ui.components.AnswerCard
import com.android.gpstest.ui.components.AnswerLevel
import com.android.gpstest.ui.components.CardRow
import com.android.gpstest.ui.components.CardTextColors
import com.android.gpstest.ui.components.ExplainedRow
import com.android.gpstest.ui.components.Explanation
import com.android.gpstest.ui.components.FoldingCard
import kotlin.math.roundToInt

/*
 * The "Other systems" screen of the Signal check. GPS and BeiDou don't sign the data of their open
 * signals, so nothing here can be verified: these checks only look for contradictions.
 */

/** Whether anything contradicts, in one line */
@Composable
fun OtherSystemsAnswer(
    systems: SystemPositionsState,
    orbits: OrbitCheckState,
    strength: SignalStrengthState
) {
    val different = systems.systems.filterValues { it.result == Result.DIFFERS }.keys
    when {
        different.isNotEmpty() -> AnswerCard(
            AnswerLevel.PROBLEM,
            stringResource(
                R.string.other_systems_answer_position,
                different.map { stringResource(systemName(it)) }.joinToString(", ")
            ),
            stringResource(R.string.other_systems_answer_position_text)
        )
        orbits.jumps.isNotEmpty() -> AnswerCard(
            AnswerLevel.PROBLEM,
            stringResource(R.string.other_systems_answer_jump),
            stringResource(R.string.other_systems_answer_jump_text)
        )
        strength.conspicuous -> AnswerCard(
            AnswerLevel.ATTENTION,
            stringResource(R.string.other_systems_answer_strength),
            stringResource(R.string.other_systems_answer_strength_text)
        )
        systems.systems.values.any { it.result == Result.MATCHES } -> AnswerCard(
            AnswerLevel.GOOD,
            stringResource(R.string.other_systems_answer_ok),
            stringResource(R.string.other_systems_answer_ok_text)
        )
        else -> AnswerCard(
            AnswerLevel.NEUTRAL,
            stringResource(R.string.other_systems_answer_waiting),
            stringResource(R.string.other_systems_answer_waiting_text)
        )
    }
}

/** A position from GPS alone and one from BeiDou alone */
@Composable
fun SystemPositionsCard(state: SystemPositionsState) {
    FoldingCard(
        id = "systems_positions",
        title = stringResource(R.string.system_positions_title),
        subtitle = stringResource(
            when (state.reference) {
                PositionReference.GALILEO -> R.string.system_positions_with_galileo
                PositionReference.PHONE -> R.string.system_positions_with_phone
                PositionReference.NONE -> R.string.poscheck_hint_no_fix
            }
        )
    ) {
        SystemPositions.SYSTEMS.forEach { system ->
            val result = state.systems[system]
            CardRow(
                stringResource(
                    if (system == OrbitSystem.GPS) R.string.system_positions_gps
                    else R.string.system_positions_beidou
                ),
                when {
                    result == null -> stringResource(R.string.poscheck_chip_waiting)
                    // How many there are is part of the text already
                    result.result == Result.TOO_FEW_SATELLITES -> positionResult(result)
                    else -> stringResource(
                        R.string.system_positions_value,
                        positionResult(result),
                        result.satellites.size
                    )
                },
                color = result?.let { resultColor(it.result) } ?: Color.Unspecified
            )
        }
    }
}

/** Whether new orbit data continues the earlier one, for all systems (see OrbitMonitor) */
@Composable
fun OrbitCheckCard(orbits: OrbitCheckState) {
    FoldingCard(
        id = "systems_orbits",
        title = stringResource(R.string.orbit_check_section),
        subtitle = stringResource(R.string.orbit_check_subtitle)
    ) {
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
}

/** The receiver's gain, and how much the satellites' signals differ (see SignalStrengthCheck) */
@Composable
fun SignalStrengthCard(state: SignalStrengthState) {
    FoldingCard(
        id = "systems_strength",
        title = stringResource(R.string.signal_strength_title),
        subtitle = stringResource(R.string.signal_strength_subtitle)
    ) {
        val gain = state.gainChangeDb
        ExplainedRow(
            stringResource(R.string.signal_strength_label_gain),
            when {
                gain == null -> stringResource(R.string.signal_strength_gain_waiting)
                state.strongSignal -> stringResource(R.string.signal_strength_gain_low, gain)
                else -> stringResource(R.string.signal_strength_gain_usual, gain)
            },
            stringResource(R.string.signal_strength_gain_meaning),
            color = levelColor(gain != null, state.strongSignal)
        )
        val spread = state.spreadDb
        ExplainedRow(
            stringResource(R.string.signal_strength_label_spread),
            when {
                spread == null -> stringResource(
                    R.string.poscheck_summary_satellites,
                    state.satellites,
                    SignalStrengthCheck.MIN_SATELLITES
                )
                state.tooEven -> stringResource(R.string.signal_strength_spread_even, spread)
                else -> stringResource(R.string.signal_strength_spread_usual, spread)
            },
            stringResource(R.string.signal_strength_spread_meaning),
            color = levelColor(spread != null, state.tooEven)
        )
    }
}

@Composable
private fun levelColor(known: Boolean, conspicuous: Boolean): Color = when {
    !known -> Color.Unspecified
    conspicuous -> CardTextColors.Amber
    else -> CardTextColors.Green
}

@Composable
fun OtherSystemsExplanationCard() {
    FoldingCard("systems_meaning", stringResource(R.string.signal_check_meaning)) {
        listOf(
            R.string.other_systems_meaning_why to R.string.other_systems_meaning_why_text,
            R.string.system_positions_title to R.string.other_systems_meaning_positions_text,
            R.string.orbit_check_section to R.string.other_systems_meaning_orbits_text,
            R.string.signal_strength_title to R.string.other_systems_meaning_strength_text
        ).forEach { (term, meaning) -> Explanation(stringResource(term), stringResource(meaning)) }
    }
}

@StringRes
internal fun systemName(system: OrbitSystem): Int = when (system) {
    OrbitSystem.GPS -> R.string.system_gps
    OrbitSystem.GALILEO -> R.string.signal_check_row_galileo
    OrbitSystem.BEIDOU -> R.string.system_beidou
}
