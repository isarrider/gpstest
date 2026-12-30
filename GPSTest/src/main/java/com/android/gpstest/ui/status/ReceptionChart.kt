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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.gpstest.R
import com.android.gpstest.library.galservices.ReceptionHistory
import com.android.gpstest.library.galservices.ReceptionMinute
import com.android.gpstest.library.signalcheck.SignalCheckSummary
import com.android.gpstest.ui.components.CardTextColors

internal const val GOOD_RECEPTION_PERCENT = SignalCheckSummary.GOOD_RECEPTION_PERCENT

/** Below this share, most messages are lost */
internal const val POOR_RECEPTION_PERCENT = 40

/** Color of a share of received pages */
@Composable
internal fun receptionColor(percent: Int): Color = when {
    percent >= GOOD_RECEPTION_PERCENT -> CardTextColors.Green
    percent >= POOR_RECEPTION_PERCENT -> CardTextColors.Amber
    else -> CardTextColors.Red
}

/**
 * The share of Galileo pages received in each of the last 30 minutes as bars, the newest on the
 * right. Below the bars, a line marks the minutes with the screen off and a dot those in which the
 * phone was moving: walking costs most of the pages.
 */
@Composable
internal fun ReceptionChart(minutes: List<ReceptionMinute>, modifier: Modifier = Modifier) {
    if (minutes.isEmpty()) return
    val onSurface = MaterialTheme.colors.onSurface
    val grid = onSurface.copy(alpha = 0.15f)
    val text = onSurface.copy(alpha = 0.6f)
    val colors = minutes.map { receptionColor(it.percent) }
    val description = stringResource(
        R.string.reception_chart_description,
        minutes.size,
        minutes.minOf { it.percent },
        minutes.maxOf { it.percent }
    ) + minutes.count { it.moving }.let {
        if (it == 0) "" else ", " + quantity(R.plurals.reception_chart_moving_description, it)
    }
    val anyMoving = minutes.any { it.moving }
    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (anyMoving) 71.dp else 64.dp)
                .semantics { contentDescription = description }
        ) {
            val screenRow = 6.dp.toPx()
            val below = screenRow + if (anyMoving) 7.dp.toPx() else 0f
            val chart = size.height - below
            // Lines at 100, 50 and 0 %
            for (share in listOf(0f, 0.5f, 1f)) {
                val y = chart * share
                drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            val slot = size.width / ReceptionHistory.MINUTES
            val gap = 2.dp.toPx().coerceAtMost(slot / 3)
            val start = ReceptionHistory.MINUTES - minutes.size
            minutes.forEachIndexed { i, minute ->
                val x = (start + i) * slot + gap / 2
                // At least a thin line, so 0 % looks different from no data
                val height = (chart * minute.percent / 100).coerceAtLeast(1.5.dp.toPx())
                drawRect(colors[i], Offset(x, chart - height), Size(slot - gap, height))
                if (minute.screenOff) {
                    drawRect(
                        text, Offset(x, chart + screenRow - 3.dp.toPx()),
                        Size(slot - gap, 3.dp.toPx())
                    )
                }
                if (minute.moving) {
                    val radius = 2.5.dp.toPx().coerceAtMost((slot - gap) / 2)
                    drawCircle(
                        text, radius, Offset(x + (slot - gap) / 2, size.height - 2.5.dp.toPx())
                    )
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp)
        ) {
            Text(stringResource(R.string.reception_chart_start), fontSize = 11.sp, color = text)
            if (minutes.any { it.screenOff }) {
                Text(
                    stringResource(R.string.reception_chart_screen_off),
                    fontSize = 11.sp,
                    color = text
                )
            }
            if (anyMoving) {
                Text(stringResource(R.string.reception_chart_moving), fontSize = 11.sp, color = text)
            }
            Text(stringResource(R.string.reception_chart_now), fontSize = 11.sp, color = text)
        }
    }
}
