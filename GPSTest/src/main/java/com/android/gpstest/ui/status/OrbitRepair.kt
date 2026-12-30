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

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.gpstest.R
import com.android.gpstest.library.osnma.OrbitBlock
import com.android.gpstest.library.osnma.OrbitRepairState
import com.android.gpstest.library.osnma.SatelliteOrbitBlocks
import com.android.gpstest.ui.components.CardNote
import com.android.gpstest.ui.components.CardSection
import com.android.gpstest.ui.components.ExplainedRow
import com.android.gpstest.ui.components.ChipColors

private val BLOCK = 18.dp
private val BLOCK_GAP = 3.dp
private val GROUP_GAP = 10.dp
private val NAME_WIDTH = 40.dp

/**
 * What the error correction does for the orbit data: its results since the start, and for each
 * satellite which of the 8 blocks arrived, were rebuilt or are missing
 */
@Composable
internal fun OrbitRepair(state: OrbitRepairState) {
    CardSection(stringResource(R.string.orbit_repair_section))
    if (state.sets == 0 && state.satellites.isEmpty()) {
        Text(stringResource(R.string.orbit_repair_waiting), fontSize = 13.sp)
    } else {
        val seconds = state.typicalSecondsEarlier
        ExplainedRow(
            stringResource(R.string.orbit_repair_earlier),
            if (seconds == null) {
                stringResource(R.string.orbit_repair_of_sets, state.earlier, state.sets)
            } else {
                stringResource(
                    R.string.orbit_repair_of_sets_by, state.earlier, state.sets, seconds
                )
            },
            stringResource(R.string.orbit_repair_meaning_earlier)
        )
        ExplainedRow(
            stringResource(R.string.orbit_repair_only),
            stringResource(R.string.orbit_repair_of_sets, state.onlyByRepair, state.sets),
            stringResource(R.string.orbit_repair_meaning_only)
        )
        ExplainedRow(
            stringResource(R.string.orbit_repair_lost),
            if (state.notReceived == 0) {
                stringResource(R.string.orbit_repair_lost_none)
            } else {
                stringResource(
                    R.string.orbit_repair_lost_value, state.rebuilt, state.notReceived,
                    state.rebuilt * 100 / state.notReceived
                )
            },
            stringResource(R.string.orbit_repair_meaning_lost)
        )
        if (state.satellites.isNotEmpty()) {
            Header()
            state.satellites.forEach { SatelliteBlocks(it) }
            Legend()
        }
    }
    CardNote(stringResource(R.string.orbit_repair_explanation))
}

@Composable
private fun Header() {
    val group = BLOCK * 4 + BLOCK_GAP * 4
    Row(modifier = Modifier.padding(top = 8.dp)) {
        Spacer(Modifier.width(NAME_WIDTH))
        Small(stringResource(R.string.orbit_repair_data), Modifier.width(group + GROUP_GAP))
        Small(stringResource(R.string.orbit_repair_blocks), Modifier.width(group + GROUP_GAP))
    }
}

@Composable
private fun SatelliteBlocks(satellite: SatelliteOrbitBlocks) {
    val result = when {
        !satellite.complete -> LocalContext.current.resources.getQuantityString(
            R.plurals.orbit_repair_needed, satellite.needed, satellite.needed
        )
        OrbitBlock.REBUILT in satellite.data -> stringResource(R.string.orbit_repair_by_repair)
        else -> stringResource(R.string.orbit_repair_complete)
    }
    val name = "E%02d".format(satellite.svn)
    // The blocks mean nothing one by one when read aloud
    val description = stringResource(R.string.signal_check_line, name, result)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .clearAndSetSemantics { contentDescription = description }
    ) {
        Text(
            name,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(NAME_WIDTH)
        )
        satellite.data.forEach { Block(it) }
        Spacer(Modifier.width(GROUP_GAP))
        satellite.repair.forEach { Block(it) }
        Spacer(Modifier.width(GROUP_GAP))
        Text(result, fontSize = 13.sp)
    }
}

@Composable
private fun Block(block: OrbitBlock) {
    val shape = RoundedCornerShape(3.dp)
    val modifier = Modifier
        .padding(end = BLOCK_GAP)
        .size(BLOCK)
    when (block) {
        OrbitBlock.RECEIVED -> Box(modifier.background(ChipColors.Green, shape))
        // The sign as well as the color, for those who can't tell green and blue apart
        OrbitBlock.REBUILT -> Box(
            contentAlignment = Alignment.Center,
            modifier = modifier.background(ChipColors.Blue, shape)
        ) {
            Text("+", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        OrbitBlock.MISSING -> Box(
            modifier.border(1.dp, MaterialTheme.colors.onSurface.copy(alpha = 0.5f), shape)
        )
    }
}

@Composable
private fun Legend() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 8.dp)
    ) {
        listOf(
            OrbitBlock.RECEIVED to R.string.orbit_repair_legend_received,
            OrbitBlock.REBUILT to R.string.orbit_repair_legend_rebuilt,
            OrbitBlock.MISSING to R.string.orbit_repair_legend_missing
        ).forEach { (block, text) ->
            Block(block)
            Small(stringResource(text), Modifier.padding(end = 12.dp))
        }
    }
}

@Composable
private fun Small(text: String, modifier: Modifier) {
    Text(
        text,
        fontSize = 12.sp,
        color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f),
        modifier = modifier
    )
}
