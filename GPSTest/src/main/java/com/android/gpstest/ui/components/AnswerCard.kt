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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.Icon
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** What an [AnswerCard] says, which decides its color and icon */
enum class AnswerLevel { GOOD, PROBLEM, ATTENTION, NEUTRAL }

/** The answer to a screen's question in one line, with a short reason, in the color of its meaning */
@Composable
fun AnswerCard(level: AnswerLevel, title: String, text: String) {
    Card(
        backgroundColor = when (level) {
            AnswerLevel.GOOD -> ChipColors.Green
            AnswerLevel.PROBLEM -> ChipColors.Red
            AnswerLevel.ATTENTION -> ChipColors.Amber
            AnswerLevel.NEUTRAL -> ChipColors.Gray
        },
        contentColor = Color.White,
        modifier = Modifier
            .fillMaxWidth()
            .padding(5.dp),
        elevation = 2.dp
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp)
        ) {
            Icon(
                when (level) {
                    AnswerLevel.GOOD -> Icons.Filled.CheckCircle
                    AnswerLevel.PROBLEM, AnswerLevel.ATTENTION -> Icons.Filled.Warning
                    AnswerLevel.NEUTRAL -> Icons.Filled.Info
                },
                contentDescription = null, // The title says the same
                modifier = Modifier.size(28.dp)
            )
            Column(modifier = Modifier.padding(start = 12.dp)) {
                // Set here, as the default makes text a bit transparent: too little contrast on red
                Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(text, color = Color.White, fontSize = 14.sp)
            }
        }
    }
}
