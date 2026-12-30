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
import androidx.compose.runtime.remember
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
import com.android.gpstest.Application
import com.android.gpstest.R

/**
 * Which cards are folded, kept in the preferences: whoever folds a card isn't interested in it, so
 * it stays that way, also after the app was closed.
 */
private object CardFolds {
    private const val PREFIX = "card_folded_"

    fun isFolded(id: String) = Application.prefs.getBoolean(PREFIX + id, false)

    fun setFolded(id: String, folded: Boolean) =
        Application.prefs.edit().putBoolean(PREFIX + id, folded).apply()
}

/**
 * A card that's open at first and folds to its title with a tap on it
 *
 * @param id name under which it's remembered whether the card is folded; don't change it later
 * @param subtitle one line that says what it's about
 * @param step its number, if the cards of a screen build on each other
 */
@Composable
fun FoldingCard(
    id: String,
    title: String,
    subtitle: String? = null,
    step: Int? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var folded by remember(id) { mutableStateOf(CardFolds.isFolded(id)) }
    val state = stringResource(if (folded) R.string.card_collapsed else R.string.card_expanded)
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
                    .clickable(role = Role.Button) {
                        folded = !folded
                        CardFolds.setFolded(id, folded)
                    }
                    .semantics { stateDescription = state }
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    if (subtitle != null) LightText(subtitle)
                }
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = null, // The state is read aloud
                    tint = MaterialTheme.colors.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.rotate(if (folded) 0f else 180f)
                )
            }
            if (!folded) {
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
