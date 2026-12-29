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
import androidx.compose.ui.res.stringResource
import com.android.gpstest.R
import com.android.gpstest.library.data.OsnmaUiState
import com.android.gpstest.library.orbit.PositionCheckState
import com.android.gpstest.library.orbit.PositionCheckState.Result
import com.android.gpstest.library.orbit.PositionSolver
import com.android.gpstest.ui.components.CardNote
import com.android.gpstest.ui.components.CardRow
import com.android.gpstest.ui.components.ChipColors
import com.android.gpstest.ui.components.FoldableCard

/** Remembers whether the card is expanded while the app runs */
private var positionCheckExpanded = false

/**
 * Whether the phone's position matches one calculated only from Galileo satellites whose data
 * OSNMA authenticated (see PositionCheck). Shows differences only, never the position itself.
 */
@Composable
fun PositionCheckCard(state: PositionCheckState, osnma: OsnmaUiState) {
    if (!osnma.enabled) return
    var expanded by remember { mutableStateOf(positionCheckExpanded) }
    val (chip, color) = when (state.result) {
        Result.MATCHES -> R.string.poscheck_chip_matches to ChipColors.Green
        Result.DIFFERS -> R.string.poscheck_chip_differs to ChipColors.Red
        Result.INCONCLUSIVE -> R.string.poscheck_chip_inconclusive to ChipColors.Gray
        else -> R.string.poscheck_chip_waiting to ChipColors.Gray
    }
    val distance = state.distanceMeters
    FoldableCard(
        title = stringResource(R.string.poscheck_title),
        chip = stringResource(chip),
        chipColor = color,
        summary = if (distance != null) {
            stringResource(R.string.poscheck_summary_distance, distance)
        } else {
            stringResource(
                R.string.poscheck_summary_satellites,
                state.satellites.size,
                PositionSolver.MIN_SATELLITES
            )
        },
        expanded = expanded,
        onToggle = {
            expanded = !expanded
            positionCheckExpanded = expanded
        }
    ) {
        val verified = osnma.status?.authenticatedSatellites.orEmpty().map { it.svn }
        CardRow(stringResource(R.string.poscheck_label_verified), names(verified))
        CardRow(stringResource(R.string.poscheck_label_used), names(state.satellites))
        if (distance != null) {
            CardRow(
                stringResource(R.string.poscheck_label_distance),
                stringResource(R.string.poscheck_meters, distance)
            )
        }
        state.heightDifferenceMeters?.let {
            CardRow(
                stringResource(R.string.poscheck_label_height),
                stringResource(R.string.poscheck_meters_signed, it)
            )
        }
        state.accuracyMeters?.let {
            CardRow(
                stringResource(R.string.poscheck_label_accuracy),
                stringResource(R.string.poscheck_accuracy_value, it)
            )
        }
        when (state.result) {
            Result.TOO_FEW_SATELLITES -> R.string.poscheck_hint_satellites
            Result.NO_PHONE_POSITION -> R.string.poscheck_hint_no_fix
            Result.INCONCLUSIVE -> R.string.poscheck_hint_inconclusive
            Result.DIFFERS -> R.string.poscheck_hint_differs
            Result.MATCHES -> null
        }?.let { CardRow(stringResource(R.string.poscheck_label_note), stringResource(it)) }
        CardNote(stringResource(R.string.poscheck_explanation))
    }
}

@Composable
private fun names(svids: List<Int>): String =
    if (svids.isEmpty()) {
        stringResource(R.string.poscheck_none)
    } else {
        svids.sorted().joinToString(" ") { "E%02d".format(it) }
    }
