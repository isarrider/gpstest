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
package com.android.gpstest.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.Card
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Text colors by meaning, readable on light and dark cards */
object CardTextColors {
    val Green: Color
        @Composable get() = if (MaterialTheme.colors.isLight) ChipColors.Green else Color(0xFF81C784)
    val Amber: Color
        @Composable get() = if (MaterialTheme.colors.isLight) ChipColors.Amber else Color(0xFFFFB74D)
    val Red: Color
        @Composable get() = MaterialTheme.colors.error
}

/**
 * A card of the Status screen that shows one line with a title, a chip and a summary, and all
 * its details after a tap
 */
@Composable
fun FoldableCard(
    title: String,
    chip: String,
    chipColor: Color,
    summary: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    details: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(5.dp)
            .clickable(onClick = onToggle),
        elevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Spacer(modifier = Modifier.width(8.dp))
                StatusChip(chip, chipColor)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = summary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
                Text(text = if (expanded) "  ▴" else "  ▾", fontSize = 13.sp)
            }
            if (expanded) details()
        }
    }
}

/** Heading of a group of rows in a card */
@Composable
fun CardSection(text: String) {
    Text(
        text = text,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f),
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
fun CardRow(label: String, value: String, color: Color = Color.Unspecified) {
    Row(modifier = Modifier.padding(top = 2.dp)) {
        Text(
            text = label,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            modifier = Modifier
                .defaultMinSize(minWidth = 120.dp)
                .padding(end = 8.dp)
        )
        Text(text = value, fontSize = 13.sp, color = color)
    }
}

/** Explanation at the end of a card */
@Composable
fun CardNote(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontStyle = FontStyle.Italic,
        modifier = Modifier.padding(top = 6.dp)
    )
}
