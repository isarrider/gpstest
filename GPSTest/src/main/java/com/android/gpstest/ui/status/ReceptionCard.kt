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

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.gpstest.R
import com.android.gpstest.library.galservices.GalileoServicesState
import com.android.gpstest.library.osnma.OsnmaStatus
import com.android.gpstest.ui.components.CardNote
import com.android.gpstest.ui.components.CardRow
import com.android.gpstest.ui.components.CardSection
import com.android.gpstest.ui.components.CardTextColors
import com.android.gpstest.ui.components.ChipColors
import com.android.gpstest.ui.components.FoldableCard

/** Remembers whether the card is expanded while the app runs */
private var receptionCardExpanded = true

/**
 * How many of the Galileo pages arrive, now and over the last 30 minutes, and what could be made
 * up for. Lost pages also mean lost warnings, rescue replies and OSNMA data.
 */
@Composable
fun ReceptionCard(state: GalileoServicesState, status: OsnmaStatus?) {
    var expanded by remember { mutableStateOf(receptionCardExpanded) }
    val percent = state.receptionPercent
    val (chip, color) = when {
        percent == null -> R.string.reception_chip_counting to ChipColors.Gray
        percent >= GOOD_RECEPTION_PERCENT -> R.string.reception_chip_good to ChipColors.Green
        percent >= POOR_RECEPTION_PERCENT -> R.string.reception_chip_fair to ChipColors.Amber
        else -> R.string.reception_chip_poor to ChipColors.Red
    }
    FoldableCard(
        title = stringResource(R.string.reception_title),
        chip = stringResource(chip),
        chipColor = color,
        summary = percent?.let { stringResource(R.string.galserv_summary_pages, it) }.orEmpty(),
        expanded = expanded,
        onToggle = {
            expanded = !expanded
            receptionCardExpanded = expanded
        }
    ) {
        CardRow(
            stringResource(R.string.galserv_label_pages),
            percent?.let { stringResource(R.string.galserv_pages_value, it) }
                ?: stringResource(R.string.galserv_pages_early),
            color = percent?.let { receptionColor(it) } ?: Color.Unspecified
        )
        if (percent != null) {
            CardRow(
                stringResource(R.string.galserv_label_per_satellite),
                state.reception.joinToString(" · ") { "E%02d %d%%".format(it.svn, it.percent) }
            )
        }
        ReceptionChart(state.receptionHistory, modifier = Modifier.padding(top = 8.dp))
        if (percent != null && percent < GOOD_RECEPTION_PERCENT) {
            CardNote(stringResource(R.string.galserv_pages_missing_hint))
        }
        Repairs(status)
    }
}

/** What could be made up for although pages were missing. Hidden until there's anything */
@Composable
private fun Repairs(status: OsnmaStatus?) {
    val repairs = status?.repairs ?: return
    val rows = listOf(
        R.string.osnma_repairs_label_words to repairs.rsWordsRecovered,
        R.string.osnma_repairs_label_blocks to repairs.dsmHeadersInferred,
        R.string.osnma_repairs_label_keys to repairs.teslaKeysSearched
    ).filter { it.second > 0 }
    if (rows.isEmpty()) return
    CardSection(stringResource(R.string.osnma_repairs_section))
    rows.forEach { (label, count) -> CardRow(stringResource(label), count.toString()) }
    val satellites = status.authenticatedSatellites.filter { it.cedRepaired }
    if (satellites.isNotEmpty()) {
        CardRow(
            stringResource(R.string.osnma_repairs_label_verified),
            satellites.joinToString(", ") { "E%02d".format(it.svn) },
            color = CardTextColors.Green
        )
    }
    CardNote(stringResource(R.string.osnma_repairs_explanation))
}
