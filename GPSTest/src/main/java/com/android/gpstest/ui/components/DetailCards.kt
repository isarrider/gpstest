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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.gpstest.R

/**
 * A card with a title and one line that says what it's about, always open
 *
 * @param step its number, if the cards of a screen build on each other
 */
@Composable
fun TitledCard(
    title: String,
    subtitle: String,
    step: Int? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(5.dp),
        elevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 4.dp)
            ) {
                if (step != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(ChipColors.Gray)
                    ) {
                        Text(
                            step.toString(),
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Column {
                    Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    LightText(subtitle)
                }
            }
            content()
        }
    }
}

/** A card that's open at first and folds to its title with a tap, e.g. for explanations */
@Composable
fun FoldingCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    // Kept when the phone is rotated and when the card was scrolled out of view
    var expanded by rememberSaveable { mutableStateOf(true) }
    val state = stringResource(if (expanded) R.string.card_expanded else R.string.card_collapsed)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(5.dp),
        elevation = 2.dp
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .semantics { stateDescription = state }
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = 12.dp)
            ) {
                Text(
                    title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = null, // The state is read aloud
                    tint = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.rotate(if (expanded) 180f else 0f)
                )
            }
            if (expanded) {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    content = content
                )
            }
        }
    }
}

/** A term and what it means, in the "What does this mean?" card */
@Composable
fun Explanation(term: String, meaning: String) {
    Column(modifier = Modifier.padding(bottom = 10.dp)) {
        Text(term, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(meaning, fontSize = 13.sp)
    }
}

/** A [CardRow] with a line below that says what the value means */
@Composable
fun ExplainedRow(
    label: String,
    value: String,
    meaning: String,
    color: Color = Color.Unspecified
) {
    Column(modifier = Modifier.padding(bottom = 4.dp)) {
        CardRow(label, value, color)
        LightText(meaning)
    }
}

/** Secondary text */
@Composable
fun LightText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        fontSize = 12.sp,
        color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f),
        modifier = modifier
    )
}
