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
import com.android.gpstest.library.signalcheck.CrossAltitude
import com.android.gpstest.library.signalcheck.CrossCheckResult
import com.android.gpstest.library.signalcheck.CrossCheckState
import com.android.gpstest.library.signalcheck.CrossMovement
import com.android.gpstest.library.signalcheck.CrossPosition
import com.android.gpstest.library.signalcheck.CrossTime
import com.android.gpstest.library.signalcheck.Motion
import com.android.gpstest.ui.components.AnswerCard
import com.android.gpstest.ui.components.AnswerLevel
import com.android.gpstest.ui.components.CardRow
import com.android.gpstest.ui.components.CardTextColors
import com.android.gpstest.ui.components.Explanation
import com.android.gpstest.ui.components.FoldingCard
import com.android.gpstest.ui.track.TrackUnits
import java.util.Locale
import kotlin.math.abs

/*
 * The "Cross-check" screen of the Signal check: does GNSS fit what the phone knows without
 * satellites? Every card is built the same way: the result, then what GNSS says and what the
 * other source says.
 */

/** Below this, GNSS says that the phone stands; above the second one, that it moves */
private const val STANDING_MPS = 0.5
private const val MOVING_MPS = 1.0

/** All results in one line, for the row on the overview and the short card */
@Composable
internal fun crossCheckSummary(state: CrossCheckState): String {
    val compared = state.fitting + state.differing
    val different = differing(state)
    return listOfNotNull(
        stringResource(R.string.cross_check_fitting, state.fitting, compared),
        if (different.isEmpty()) null else {
            stringResource(R.string.cross_check_differing, different.joinToString(", "))
        },
        if (state.unavailable == 0) null else {
            quantity(R.plurals.cross_check_need_network, state.unavailable)
        }
    ).joinToString(" · ")
}

/** The names of what doesn't fit */
@Composable
private fun differing(state: CrossCheckState): List<String> = listOf(
    state.position.result to R.string.cross_position_title,
    state.movement?.result to R.string.cross_movement_title,
    state.altitude?.result to R.string.cross_altitude_title,
    state.time.result to R.string.cross_time_title
).filter { it.first == CrossCheckResult.DIFFERS }.map { stringResource(it.second) }

/** Whether anything doesn't fit, in one line */
@Composable
fun CrossCheckAnswer(state: CrossCheckState) = when {
    state.problem -> AnswerCard(
        AnswerLevel.PROBLEM,
        stringResource(R.string.cross_check_answer_problem),
        stringResource(
            R.string.cross_check_answer_problem_text, differing(state).joinToString(", ")
        )
    )
    state.differing > 0 -> AnswerCard(
        AnswerLevel.ATTENTION,
        stringResource(R.string.cross_check_answer_hint, differing(state).first()),
        stringResource(R.string.cross_check_answer_hint_text)
    )
    state.fitting > 0 -> AnswerCard(
        AnswerLevel.GOOD,
        stringResource(R.string.cross_check_answer_ok),
        crossCheckSummary(state)
    )
    else -> AnswerCard(
        AnswerLevel.NEUTRAL,
        stringResource(R.string.other_systems_answer_waiting),
        stringResource(R.string.cross_check_answer_waiting_text)
    )
}

@Composable
fun CrossPositionCard(state: CrossPosition) {
    val units = remember { TrackUnits.fromPrefs() }
    FoldingCard(
        id = "cross_position",
        title = stringResource(R.string.cross_position_title),
        subtitle = stringResource(R.string.cross_position_subtitle)
    ) {
        val distance = state.distanceMeters
        Result(
            state.result,
            distance?.let { units.distance(it) },
            stringResource(R.string.cross_position_unavailable)
        )
        state.gnssAccuracyMeters?.let {
            CardRow(stringResource(R.string.cross_label_gnss), "± " + units.distance(it))
        }
        state.networkAccuracyMeters?.let {
            CardRow(stringResource(R.string.cross_label_network), "± " + units.distance(it))
        }
    }
}

@Composable
fun CrossMovementCard(state: CrossMovement) {
    val units = remember { TrackUnits.fromPrefs() }
    FoldingCard(
        id = "cross_movement",
        title = stringResource(R.string.cross_movement_title),
        subtitle = stringResource(R.string.cross_movement_subtitle)
    ) {
        val speed = state.speedMps
        val motion = state.motion
        val text = when {
            state.result == CrossCheckResult.DIFFERS -> R.string.cross_movement_differs
            state.result != CrossCheckResult.MATCHES || speed == null || motion == null -> null
            speed >= MOVING_MPS && motion != Motion.STILL -> R.string.cross_movement_both_moving
            speed < STANDING_MPS && motion == Motion.STILL -> R.string.cross_movement_both_still
            else -> R.string.cross_movement_ok
        }
        ResultRow(text?.let { stringResource(it) } ?: stringResource(R.string.cross_waiting), state.result)
        if (speed != null) {
            CardRow(
                stringResource(R.string.cross_label_gnss),
                units.speedValueText(units.speedValue(speed.toFloat()))
            )
        }
        if (motion != null) {
            CardRow(
                stringResource(R.string.cross_label_sensors),
                stringResource(
                    when (motion) {
                        Motion.STILL -> R.string.cross_motion_still
                        Motion.SLIGHT -> R.string.cross_motion_slight
                        Motion.MOVING -> R.string.cross_motion_moving
                    }
                )
            )
        }
    }
}

@Composable
fun CrossAltitudeCard(state: CrossAltitude) {
    val units = remember { TrackUnits.fromPrefs() }
    FoldingCard(
        id = "cross_altitude",
        title = stringResource(R.string.cross_altitude_title),
        subtitle = stringResource(R.string.cross_altitude_subtitle)
    ) {
        val gnss = state.gnssChangeMeters
        val air = state.barometerChangeMeters
        Result(state.result, if (gnss == null || air == null) null else units.height(abs(gnss - air)))
        if (gnss != null && air != null) {
            CardRow(stringResource(R.string.cross_label_gnss), change(units, gnss))
            CardRow(stringResource(R.string.cross_label_barometer), change(units, air))
        }
    }
}

@Composable
fun CrossTimeCard(state: CrossTime) {
    FoldingCard(
        id = "cross_time",
        title = stringResource(R.string.cross_time_title),
        subtitle = stringResource(R.string.cross_time_subtitle)
    ) {
        val seconds = state.differenceMillis?.let { abs(it) / 1000.0 }
        Result(
            state.result,
            seconds?.let { stringResource(R.string.cross_seconds, it) },
            stringResource(R.string.cross_time_unavailable)
        )
    }
}

/** "+12 m" or "-3 m" */
private fun change(units: TrackUnits, meters: Double): String =
    String.format(
        Locale.getDefault(), "%+.0f %s", units.heightValue(meters.toFloat()), units.heightUnit
    )

/** @param difference how far both are apart, with its unit */
@Composable
private fun Result(result: CrossCheckResult, difference: String?, unavailable: String = "") =
    ResultRow(
        when {
            result == CrossCheckResult.UNAVAILABLE -> unavailable
            result == CrossCheckResult.WAITING && difference != null ->
                stringResource(R.string.cross_checking, difference)
            result == CrossCheckResult.WAITING || difference == null ->
                stringResource(R.string.cross_waiting)
            result == CrossCheckResult.MATCHES -> stringResource(R.string.cross_matches, difference)
            else -> stringResource(R.string.cross_differs, difference)
        },
        result
    )

@Composable
private fun ResultRow(text: String, result: CrossCheckResult) = CardRow(
    stringResource(R.string.cross_label_result), text,
    when (result) {
        CrossCheckResult.MATCHES -> CardTextColors.Green
        CrossCheckResult.DIFFERS -> CardTextColors.Amber
        else -> Color.Unspecified
    }
)

@Composable
fun CrossCheckExplanationCard(state: CrossCheckState) {
    FoldingCard("cross_meaning", stringResource(R.string.signal_check_meaning)) {
        listOfNotNull(
            R.string.cross_meaning_why to R.string.cross_meaning_why_text,
            R.string.cross_position_title to R.string.cross_meaning_position_text,
            if (state.movement == null) null else {
                R.string.cross_movement_title to R.string.cross_meaning_movement_text
            },
            if (state.altitude == null) null else {
                R.string.cross_altitude_title to R.string.cross_meaning_altitude_text
            },
            R.string.cross_time_title to R.string.cross_meaning_time_text
        ).forEach { (term, meaning) -> Explanation(stringResource(term), stringResource(meaning)) }
    }
}
