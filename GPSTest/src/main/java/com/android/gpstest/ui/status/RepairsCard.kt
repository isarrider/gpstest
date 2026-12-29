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
import com.android.gpstest.library.osnma.OsnmaStatus
import com.android.gpstest.library.osnma.totalRepairs
import com.android.gpstest.ui.components.CardNote
import com.android.gpstest.ui.components.CardRow
import com.android.gpstest.ui.components.CardSection
import com.android.gpstest.ui.components.CardTextColors
import com.android.gpstest.ui.components.ChipColors
import com.android.gpstest.ui.components.FoldableCard

/** Remembers whether the card is expanded while the app runs */
private var repairsCardExpanded = true

/**
 * What OSNMA could make up for although Galileo pages were missing, and which satellites are only
 * verified because of that. Shown with zeros as well: that nothing had to be repaired is an answer
 * too. The methods are those of Harvester57's upstream PRs 906 and 907, see OSNMA.md.
 */
@Composable
fun RepairsCard(status: OsnmaStatus?) {
    var expanded by remember { mutableStateOf(repairsCardExpanded) }
    val repairs = status?.repairs
    val total = repairs?.totalRepairs ?: 0
    val satellites = status?.authenticatedSatellites.orEmpty().filter { it.cedRepaired }
    FoldableCard(
        title = stringResource(R.string.osnma_repairs_section),
        chip = if (total > 0) {
            stringResource(R.string.osnma_repairs_chip, total)
        } else {
            stringResource(R.string.osnma_repairs_chip_none)
        },
        chipColor = if (total > 0) ChipColors.Green else ChipColors.Gray,
        summary = "",
        expanded = expanded,
        onToggle = {
            expanded = !expanded
            repairsCardExpanded = expanded
        }
    ) {
        CardRow(
            stringResource(R.string.osnma_repairs_label_verified),
            if (satellites.isEmpty()) {
                stringResource(R.string.osnma_repairs_verified_none)
            } else {
                satellites.joinToString(", ") { "E%02d".format(it.svn) }
            },
            color = if (satellites.isEmpty()) Color.Unspecified else CardTextColors.Green
        )
        CardSection(stringResource(R.string.osnma_repairs_since_start))
        listOf(
            R.string.osnma_repairs_label_words to (repairs?.rsWordsRecovered ?: 0),
            R.string.osnma_repairs_label_blocks to (repairs?.dsmHeadersInferred ?: 0),
            R.string.osnma_repairs_label_padding to (repairs?.krootVerifiedWithoutPadding ?: 0),
            R.string.osnma_repairs_label_keys to (repairs?.teslaKeysSearched ?: 0)
        ).forEach { (label, count) -> CardRow(stringResource(label), count.toString()) }
        CardNote(stringResource(R.string.osnma_repairs_explanation))
        CardNote(stringResource(R.string.osnma_repairs_credit))
    }
}
