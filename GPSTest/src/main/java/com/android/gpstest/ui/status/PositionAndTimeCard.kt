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
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.android.gpstest.R
import com.android.gpstest.library.data.OsnmaUiState
import com.android.gpstest.library.orbit.PositionCheckState
import com.android.gpstest.library.orbit.PositionCheckState.Result
import com.android.gpstest.library.orbit.PositionSolver
import com.android.gpstest.library.signalcheck.SignalCheckSummary
import com.android.gpstest.ui.components.CardNote
import com.android.gpstest.ui.components.CardRow
import com.android.gpstest.ui.components.CardSection
import com.android.gpstest.ui.components.CardTextColors
import com.android.gpstest.ui.components.FoldingCard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/** Whether the phone's clock is further off than the delay of the pages explains */
internal val OsnmaUiState.phoneClockOff: Boolean
    get() = phoneClockOffsetMillis?.let { abs(it) > SignalCheckSummary.PHONE_CLOCK_OK_MILLIS } == true

/**
 * Step 4 of the Galileo screen: the position and the time, checked with nothing but the verified
 * satellites of step 3 (see PositionCheck). Only differences are shown, never the position itself.
 */
@Composable
fun PositionAndTimeCard(state: OsnmaUiState, position: PositionCheckState) {
    FoldingCard(
        id = "galileo_position_time",
        step = 4,
        title = stringResource(R.string.position_time_title),
        subtitle = stringResource(R.string.position_time_subtitle)
    ) {
        CardSection(stringResource(R.string.signal_check_line_position))
        CardRow(
            stringResource(R.string.position_time_label_result),
            positionResult(position),
            color = resultColor(position.result)
        )
        if (position.satellites.isNotEmpty()) {
            CardRow(
                stringResource(R.string.poscheck_label_used),
                satelliteNames(position.satellites)
            )
        }
        position.heightDifferenceMeters?.let {
            CardRow(
                stringResource(R.string.poscheck_label_height),
                stringResource(R.string.poscheck_meters_signed, it)
            )
        }
        position.accuracyMeters?.let {
            CardRow(
                stringResource(R.string.poscheck_label_accuracy),
                stringResource(R.string.poscheck_accuracy_value, it)
            )
        }
        when (position.result) {
            Result.TOO_FEW_SATELLITES -> R.string.poscheck_hint_satellites
            Result.NO_PHONE_POSITION -> R.string.poscheck_hint_no_fix
            Result.INCONCLUSIVE -> R.string.poscheck_hint_inconclusive
            Result.DIFFERS -> R.string.poscheck_hint_differs
            Result.MATCHES -> null
        }?.let { CardNote(stringResource(it)) }
        VerifiedTime(state)
    }
}

/** The time from Galileo and how the phone's clock compares */
@Composable
private fun VerifiedTime(state: OsnmaUiState) {
    CardSection(stringResource(R.string.position_time_section_time))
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
        color = if (state.phoneClockOff) CardTextColors.Amber else CardTextColors.Green
    )
}

/** The result of comparing two positions in a few words, e.g. "Matches, 12 m" */
@Composable
internal fun positionResult(state: PositionCheckState): String {
    val meters = state.distanceMeters ?: 0.0
    return when (state.result) {
        Result.MATCHES -> stringResource(R.string.signal_check_position_matches, meters)
        Result.DIFFERS -> stringResource(R.string.signal_check_position_differs, meters)
        Result.TOO_FEW_SATELLITES -> stringResource(
            R.string.poscheck_summary_satellites,
            state.satellites.size,
            PositionSolver.MIN_SATELLITES
        )
        Result.NO_PHONE_POSITION -> stringResource(R.string.poscheck_chip_waiting)
        Result.INCONCLUSIVE -> stringResource(R.string.poscheck_chip_inconclusive)
    }
}

@Composable
internal fun resultColor(result: Result): Color = when (result) {
    Result.MATCHES -> CardTextColors.Green
    Result.DIFFERS -> CardTextColors.Red
    else -> Color.Unspecified
}

/** "E07 E27 E29" */
internal fun satelliteNames(svns: List<Int>): String =
    svns.sorted().joinToString(" ") { "E%02d".format(it) }
