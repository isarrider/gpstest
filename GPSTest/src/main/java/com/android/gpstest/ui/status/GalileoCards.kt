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

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.gpstest.R
import com.android.gpstest.library.data.OsnmaUiState
import com.android.gpstest.library.galservices.GalileoServicesState
import com.android.gpstest.library.orbit.PositionCheckState
import com.android.gpstest.library.osnma.OsnmaMainState
import com.android.gpstest.library.osnma.OsnmaStatus
import com.android.gpstest.library.osnma.RepairComparisonState
import com.android.gpstest.ui.components.AnswerCard
import com.android.gpstest.ui.components.AnswerLevel
import com.android.gpstest.ui.components.CardNote
import com.android.gpstest.ui.components.CardRow
import com.android.gpstest.ui.components.CardSection
import com.android.gpstest.ui.components.CardTextColors
import com.android.gpstest.ui.components.ChipColors
import com.android.gpstest.ui.components.ExplainedRow
import com.android.gpstest.ui.components.Explanation
import com.android.gpstest.ui.components.FoldingCard

/*
 * The Galileo screen of the Signal check. The orbit data of a satellite goes through three steps,
 * and so do the cards: the pages that arrive, what the app makes up for, and what's verified with
 * OSNMA in the end. Step 4 uses the verified satellites to check the position and the time.
 */

/** Whether the satellites are genuine and position and time fit them, in one line */
@Composable
fun GalileoAnswer(state: OsnmaUiState, position: PositionCheckState) {
    val main = state.cardState.main
    val verified = state.status?.authenticatedSatellites?.size ?: 0
    val failed = state.status?.recentFailures()?.size ?: 0
    when {
        main == OsnmaMainState.ALERT || main == OsnmaMainState.DONT_USE -> AnswerCard(
            AnswerLevel.PROBLEM,
            stringResource(R.string.galileo_answer_not_possible),
            phaseDescription(state)
        )
        failed > 0 -> AnswerCard(
            AnswerLevel.PROBLEM,
            quantity(R.plurals.galileo_answer_failed, failed),
            stringResource(R.string.galileo_answer_failed_text)
        )
        position.result == PositionCheckState.Result.DIFFERS -> AnswerCard(
            AnswerLevel.PROBLEM,
            stringResource(R.string.galileo_answer_position),
            stringResource(R.string.poscheck_hint_differs)
        )
        main == OsnmaMainState.TIME_NOT_VERIFIED -> AnswerCard(
            AnswerLevel.ATTENTION,
            stringResource(R.string.signal_check_verdict_checking),
            stringResource(R.string.galileo_answer_time_text)
        )
        main == OsnmaMainState.AUTHENTICATED && !state.phoneClockOff &&
            state.phoneClockOffsetMillis != null &&
            position.result == PositionCheckState.Result.MATCHES -> AnswerCard(
            AnswerLevel.GOOD,
            stringResource(R.string.galileo_answer_checked),
            quantity(R.plurals.galileo_answer_checked_text, verified)
        )
        main == OsnmaMainState.AUTHENTICATED -> AnswerCard(
            AnswerLevel.GOOD,
            quantity(R.plurals.galileo_answer_genuine, verified),
            stringResource(R.string.galileo_answer_genuine_text)
        )
        else -> AnswerCard(
            AnswerLevel.NEUTRAL,
            stringResource(R.string.signal_check_verdict_checking),
            // The expected time, as soon as there's an estimate
            state.estimate?.takeIf { main == OsnmaMainState.IN_PROGRESS }?.let { estimateText(it) }
                ?: phaseDescription(state)
        )
    }
}

/** Step 1: how many of the Galileo pages arrive, now and over the last 30 minutes */
@Composable
fun GalileoReceivedCard(services: GalileoServicesState) {
    val percent = services.receptionPercent
    FoldingCard(
        id = "galileo_received",
        step = 1,
        title = stringResource(R.string.galileo_received_title),
        subtitle = stringResource(R.string.galileo_received_subtitle)
    ) {
        LabeledBar(
            label = stringResource(R.string.galserv_label_pages),
            value = percent?.let { stringResource(R.string.galserv_pages_value, it) }
                ?: stringResource(R.string.galserv_pages_early),
            fraction = (percent ?: 0) / 100f,
            color = when {
                percent == null -> ChipColors.Gray
                percent >= GOOD_RECEPTION_PERCENT -> ChipColors.Green
                percent >= POOR_RECEPTION_PERCENT -> ChipColors.Amber
                else -> ChipColors.Red
            }
        )
        if (percent != null) {
            CardRow(
                stringResource(R.string.galserv_label_per_satellite),
                services.reception.joinToString(" · ") { "E%02d %d%%".format(it.svn, it.percent) }
            )
        }
        ReceptionChart(services.receptionHistory, modifier = Modifier.padding(top = 8.dp))
        if (percent != null && percent < GOOD_RECEPTION_PERCENT) {
            CardNote(
                stringResource(
                    if (services.mostlyMoving) R.string.galserv_pages_moving_hint
                    else R.string.galserv_pages_missing_hint
                )
            )
        }
    }
}

/**
 * Step 2: what the app makes up for. The methods are those of Harvester57's upstream PRs 906 and
 * 907, see GALILEO-SERVICES.md.
 */
@Composable
fun GalileoRepairedCard(status: OsnmaStatus?, comparison: RepairComparisonState?) {
    val orbits = (comparison ?: RepairComparisonState()).orbits
    FoldingCard(
        id = "galileo_repaired",
        step = 2,
        title = stringResource(R.string.galileo_repaired_title),
        subtitle = stringResource(R.string.galileo_repaired_subtitle)
    ) {
        OrbitRepair(orbits)
        CardSection(stringResource(R.string.osnma_repairs_since_start))
        val repairs = status?.repairs
        ExplainedRow(
            stringResource(R.string.osnma_repairs_label_blocks),
            (repairs?.dsmHeadersInferred ?: 0).toString(),
            stringResource(R.string.osnma_repairs_meaning_blocks)
        )
        ExplainedRow(
            stringResource(R.string.osnma_repairs_label_padding),
            (repairs?.krootVerifiedWithoutPadding ?: 0).toString(),
            stringResource(R.string.osnma_repairs_meaning_padding)
        )
        ExplainedRow(
            stringResource(R.string.osnma_repairs_label_keys),
            (repairs?.teslaKeysSearched ?: 0).toString(),
            stringResource(R.string.osnma_repairs_meaning_keys)
        )
        ExplainedRow(
            stringResource(R.string.osnma_older_data_label),
            (status?.statistics?.tagsOkOlderData ?: 0).toString(),
            stringResource(R.string.osnma_older_data_meaning)
        )
        ExplainedRow(
            stringResource(R.string.osnma_partial_tags_label),
            (status?.statistics?.tagsOkPartial ?: 0).toString(),
            stringResource(R.string.osnma_partial_tags_meaning)
        )
        CardNote(stringResource(R.string.osnma_repairs_credit))
    }
}

/**
 * Step 3: the satellites verified with OSNMA, and how many there would be without step 2, on the
 * same signals (see RepairComparison)
 */
@Composable
fun GalileoVerifiedCard(state: OsnmaUiState) {
    val result = state.repairComparison ?: RepairComparisonState()
    FoldingCard(
        id = "galileo_verified",
        step = 3,
        title = stringResource(R.string.galileo_verified_title),
        subtitle = stringResource(R.string.galileo_verified_subtitle)
    ) {
        OsnmaState(state)
        // Both bars on the same scale
        val most = maxOf(result.withRepair.size, result.withoutRepair.size, 1).toFloat()
        LabeledBar(
            stringResource(R.string.repair_comparison_with),
            quantity(R.plurals.repair_comparison_verified, result.withRepair.size),
            result.withRepair.size / most,
            ChipColors.Green
        )
        if (result.withRepair.isNotEmpty()) {
            Text(satelliteNames(result.withRepair), fontSize = 13.sp, color = CardTextColors.Green)
        }
        LabeledBar(
            stringResource(R.string.repair_comparison_without),
            quantity(R.plurals.repair_comparison_verified, result.withoutRepair.size),
            result.withoutRepair.size / most,
            ChipColors.Gray
        )
        if (result.gained.isNotEmpty()) {
            CardRow(
                stringResource(R.string.repair_comparison_only),
                satelliteNames(result.gained),
                color = CardTextColors.Green
            )
        }
        val firstWith = result.firstWithSeconds
        val firstWithout = result.firstWithoutSeconds
        if (firstWith != null || firstWithout != null) {
            val never = stringResource(R.string.repair_comparison_never)
            CardRow(
                stringResource(R.string.repair_comparison_first),
                stringResource(
                    R.string.repair_comparison_first_value,
                    firstWith?.let { DateUtils.formatElapsedTime(it) } ?: never,
                    firstWithout?.let { DateUtils.formatElapsedTime(it) } ?: never
                )
            )
        }
        FailedSatellites(state)
    }
}

/** The terms of the three steps in plain words */
@Composable
fun GalileoExplanationCard() {
    FoldingCard("galileo_meaning", stringResource(R.string.signal_check_meaning)) {
        GalileoExplanation()
    }
}

@Composable
internal fun GalileoExplanation() {
    listOf(
        R.string.galileo_meaning_why to R.string.galileo_meaning_why_text,
        R.string.galileo_meaning_page to R.string.galileo_meaning_page_text,
        R.string.galileo_meaning_repair to R.string.galileo_meaning_repair_text,
        R.string.galileo_meaning_blocks to R.string.galileo_meaning_blocks_text,
        R.string.galileo_meaning_comparison to R.string.galileo_meaning_comparison_text,
        R.string.galileo_meaning_osnma to R.string.galileo_meaning_osnma_text,
        R.string.galileo_meaning_seals to R.string.galileo_meaning_seals_text,
        R.string.galileo_meaning_position to R.string.galileo_meaning_position_text,
        R.string.galileo_meaning_kroot to R.string.galileo_meaning_kroot_text,
        R.string.galileo_meaning_limits to R.string.galileo_meaning_limits_text
    ).forEach { (term, meaning) -> Explanation(stringResource(term), stringResource(meaning)) }
}

/** The diagnostic values of OSNMA: only few need them */
@Composable
fun GalileoTechnicalCard(state: OsnmaUiState) {
    FoldingCard("galileo_technical", stringResource(R.string.signal_check_technical)) {
        OsnmaTechnical(state)
    }
}

/** "With repair    4 satellites verified" and a bar below */
@Composable
internal fun LabeledBar(label: String, value: String, fraction: Float, color: Color) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(value, fontSize = 13.sp)
    }
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .padding(top = 2.dp, bottom = 2.dp)
            .fillMaxWidth()
            .height(10.dp)
            .clip(shape)
            .background(MaterialTheme.colors.onSurface.copy(alpha = 0.12f))
    ) {
        if (fraction > 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceAtMost(1f))
                    .height(10.dp)
                    .clip(shape)
                    .background(color)
            )
        }
    }
}

@Composable
internal fun quantity(id: Int, count: Int): String =
    LocalContext.current.resources.getQuantityString(id, count, count)
