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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.gpstest.R
import com.android.gpstest.library.osnma.OsnmaStatus
import com.android.gpstest.library.osnma.RepairComparisonState
import com.android.gpstest.ui.components.CardNote
import com.android.gpstest.ui.components.CardRow
import com.android.gpstest.ui.components.CardSection
import com.android.gpstest.ui.components.CardTextColors
import com.android.gpstest.ui.components.ChipColors
import com.android.gpstest.ui.components.FoldableCard

/** Remembers whether the card is expanded while the app runs */
private var repairsCardExpanded = true

/**
 * What the repair of missing Galileo pages brings: the satellites verified with and without it, on
 * the same signals (see RepairComparison), and how much was repaired. The methods are those of
 * Harvester57's upstream PRs 906 and 907, see GALILEO-SERVICES.md.
 */
@Composable
fun RepairsCard(status: OsnmaStatus?, comparison: RepairComparisonState?) {
    var expanded by remember { mutableStateOf(repairsCardExpanded) }
    val result = comparison ?: RepairComparisonState()
    val gained = result.gained
    val firstWith = result.firstWithSeconds
    val firstWithout = result.firstWithoutSeconds
    val faster = if (firstWith != null && firstWithout != null) firstWithout - firstWith else 0L
    val (chip, color) = when {
        gained.isNotEmpty() ->
            quantity(R.plurals.repair_comparison_gained, gained.size) to ChipColors.Green
        faster > 0 -> stringResource(
            R.string.repair_comparison_faster, DateUtils.formatElapsedTime(faster)
        ) to ChipColors.Green
        firstWith == null && firstWithout == null ->
            stringResource(R.string.repair_comparison_waiting) to ChipColors.Gray
        else -> stringResource(R.string.repair_comparison_same) to ChipColors.Gray
    }
    FoldableCard(
        title = stringResource(R.string.osnma_repairs_section),
        chip = chip,
        chipColor = color,
        summary = "",
        expanded = expanded,
        onToggle = {
            expanded = !expanded
            repairsCardExpanded = expanded
        }
    ) {
        // Both bars on the same scale
        val most = maxOf(result.withRepair.size, result.withoutRepair.size, 1)
        VerifiedBar(R.string.repair_comparison_without, result.withoutRepair.size, most, ChipColors.Gray)
        VerifiedBar(R.string.repair_comparison_with, result.withRepair.size, most, ChipColors.Green)
        if (gained.isNotEmpty()) {
            CardRow(
                stringResource(R.string.repair_comparison_only),
                gained.joinToString(", ") { "E%02d".format(it) },
                color = CardTextColors.Green
            )
        }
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
        CardNote(stringResource(R.string.repair_comparison_explanation))
        CardSection(stringResource(R.string.osnma_repairs_since_start))
        val repairs = status?.repairs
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

/** "With repair    4 satellites verified" and a bar below */
@Composable
private fun VerifiedBar(label: Int, count: Int, most: Int, color: Color) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    ) {
        Text(stringResource(label), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(quantity(R.plurals.repair_comparison_verified, count), fontSize = 13.sp)
    }
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .padding(top = 2.dp)
            .fillMaxWidth()
            .height(10.dp)
            .clip(shape)
            .background(MaterialTheme.colors.onSurface.copy(alpha = 0.12f))
    ) {
        if (count > 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(count / most.toFloat())
                    .height(10.dp)
                    .clip(shape)
                    .background(color)
            )
        }
    }
}

@Composable
private fun quantity(id: Int, count: Int): String =
    LocalContext.current.resources.getQuantityString(id, count, count)
