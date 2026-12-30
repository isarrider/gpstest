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
package com.android.gpstest.ui.signalcheck

import android.location.Location
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.Divider
import androidx.compose.material.Icon
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.gpstest.R
import com.android.gpstest.library.data.EgnosRepository
import com.android.gpstest.library.data.EgnosUiState
import com.android.gpstest.library.data.OsnmaRepository
import com.android.gpstest.library.data.OsnmaUiState
import com.android.gpstest.library.data.PhoneSbasStats
import com.android.gpstest.library.data.SignalCheckRepository
import com.android.gpstest.library.galservices.GalileoServicesState
import com.android.gpstest.library.model.SatelliteStatus
import com.android.gpstest.library.orbit.OrbitCheckState
import com.android.gpstest.library.orbit.PositionCheckState
import com.android.gpstest.library.osnma.totalRepairs
import com.android.gpstest.library.signalcheck.SignalCheckLine
import com.android.gpstest.library.signalcheck.SignalCheckLine.Level
import com.android.gpstest.library.signalcheck.SignalCheckLine.Topic
import com.android.gpstest.library.signalcheck.SignalCheckOverview
import com.android.gpstest.library.signalcheck.SignalCheckSection
import com.android.gpstest.library.signalcheck.SignalCheckSummary
import com.android.gpstest.library.signalcheck.SignalCheckVerdict
import com.android.gpstest.ui.components.Card
import com.android.gpstest.ui.components.ChipColors
import com.android.gpstest.ui.status.GalileoServicesCard
import com.android.gpstest.ui.status.OsnmaCard
import com.android.gpstest.ui.status.PositionCheckCard
import com.android.gpstest.ui.status.ReceptionCard
import com.android.gpstest.ui.status.RepairsCard
import com.android.gpstest.ui.status.SbasCard
import com.android.gpstest.ui.status.TimeAndOrbitsCard
import com.android.gpstest.ui.status.osnmaShown

/** The current results of all checks */
internal class SignalCheckStates(
    val osnma: OsnmaUiState,
    val services: GalileoServicesState,
    val orbits: OrbitCheckState,
    val position: PositionCheckState,
    val location: Location?,
    val sbas: List<SatelliteStatus>,
    val egnos: EgnosUiState,
    val phoneSbas: PhoneSbasStats
)

/**
 * Everything the app finds out about the signals beyond the position. First an overview: one
 * answer at the top and a row per topic. A tap on a row opens its details, back returns.
 *
 * @param onTitle called with the title of what's shown, for the toolbar
 * @param onOpenSettings opens Settings, from the notice that Galileo OSNMA is turned off
 */
@Composable
fun SignalCheckScreen(
    osnmaRepository: OsnmaRepository,
    signalCheckRepository: SignalCheckRepository,
    egnosRepository: EgnosRepository,
    onTitle: (Int) -> Unit,
    onOpenSettings: () -> Unit
) {
    val osnma by osnmaRepository.state.collectAsState()
    val services by osnmaRepository.galileoServices.collectAsState()
    val orbits by signalCheckRepository.orbits.collectAsState()
    val position by signalCheckRepository.position.collectAsState()
    val location by signalCheckRepository.location.collectAsState()
    val sbas by signalCheckRepository.sbasSatellites.collectAsState()
    val egnos by egnosRepository.state.collectAsState()
    val phoneSbas by egnosRepository.phoneSbas.collectAsState()

    // Kept when the phone is rotated
    var section by rememberSaveable { mutableStateOf<SignalCheckSection?>(null) }
    BackHandler(enabled = section != null) { section = null }
    val title = section?.let { title(it) } ?: R.string.signal_check_title
    LaunchedEffect(title) { onTitle(title) }

    val states = SignalCheckStates(
        osnma, services, orbits, position, location, sbas, egnos, phoneSbas
    )
    val open = section
    if (open == null) {
        SignalCheckOverviewContent(states, onOpenSettings) { section = it }
    } else {
        SignalCheckDetails(open, states, onOpenSettings)
    }
}

@StringRes
private fun title(section: SignalCheckSection): Int = when (section) {
    SignalCheckSection.GENUINE -> R.string.signal_check_row_genuine
    SignalCheckSection.POSITION_TIME -> R.string.signal_check_row_position_time
    SignalCheckSection.RECEPTION -> R.string.signal_check_row_reception
    SignalCheckSection.CORRECTION -> R.string.signal_check_row_correction
    SignalCheckSection.WARNINGS -> R.string.signal_check_row_warnings
}

/** One answer and a row per topic, also drawn by the screenshot test */
@Composable
internal fun SignalCheckOverviewContent(
    states: SignalCheckStates,
    onOpenSettings: () -> Unit,
    onOpen: (SignalCheckSection) -> Unit
) {
    val osnma = states.osnma
    // null: OSNMA is off, or this phone doesn't deliver Galileo pages
    val main = if (osnmaShown(osnma) && osnma.enabled) osnma.cardState.main else null
    val lines = SignalCheckSummary.lines(
        osnma = main,
        failedSatellites = osnma.status?.recentFailures()?.size ?: 0,
        phoneClockOffsetMillis = osnma.phoneClockOffsetMillis,
        services = states.services,
        position = states.position,
        orbits = states.orbits,
        repairs = osnma.status?.repairs?.totalRepairs ?: 0,
        sbasInView = states.sbas.isNotEmpty(),
        sbasUsed = states.sbas.any { it.usedInFix }
    )
    LazyColumn(modifier = Modifier.fillMaxWidth()) {
        item(key = "verdict") {
            VerdictCard(SignalCheckOverview.verdict(lines, main), lines, states)
        }
        if (!osnma.enabled) item(key = "osnma_off") { OsnmaOff(onOpenSettings) }
        item(key = "rows") {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(5.dp),
                elevation = 2.dp
            ) {
                Column {
                    SignalCheckSection.values().forEachIndexed { i, section ->
                        if (i > 0) Divider(modifier = Modifier.padding(start = 48.dp))
                        SectionRow(
                            title = stringResource(title(section)),
                            text = rowText(section, lines, states, available = main != null),
                            level = SignalCheckOverview.level(section, lines),
                            onClick = { onOpen(section) }
                        )
                    }
                }
            }
        }
    }
}

/** The one answer, in the color of its meaning */
@Composable
private fun VerdictCard(
    verdict: SignalCheckVerdict,
    lines: List<SignalCheckLine>,
    states: SignalCheckStates
) {
    val (title, color) = when (verdict) {
        SignalCheckVerdict.PROBLEM -> R.string.signal_check_verdict_problem to ChipColors.Red
        SignalCheckVerdict.EMERGENCY -> R.string.signal_check_verdict_emergency to ChipColors.Red
        SignalCheckVerdict.OK -> R.string.signal_check_verdict_ok to ChipColors.Green
        SignalCheckVerdict.CHECKING -> R.string.signal_check_verdict_checking to ChipColors.Gray
        SignalCheckVerdict.LIMITED -> R.string.signal_check_verdict_limited to ChipColors.Gray
    }
    Card(
        backgroundColor = color,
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
                when (verdict) {
                    SignalCheckVerdict.OK -> Icons.Filled.CheckCircle
                    SignalCheckVerdict.PROBLEM, SignalCheckVerdict.EMERGENCY -> Icons.Filled.Warning
                    else -> Icons.Filled.Info
                },
                contentDescription = null, // The title says the same
                modifier = Modifier.size(28.dp)
            )
            Column(modifier = Modifier.padding(start = 12.dp)) {
                // Set here, as the default makes text a bit transparent: too little contrast on red
                Text(
                    stringResource(title),
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(verdictText(verdict, lines, states), color = Color.White, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun verdictText(
    verdict: SignalCheckVerdict,
    lines: List<SignalCheckLine>,
    states: SignalCheckStates
): String = when (verdict) {
    // What's wrong, one per line
    SignalCheckVerdict.PROBLEM, SignalCheckVerdict.EMERGENCY ->
        lines.filter { it.level == Level.PROBLEM }.map {
            stringResource(
                R.string.signal_check_line, label(it.topic, states.sbas), lineValue(it, states)
            )
        }.joinToString("\n")
    SignalCheckVerdict.OK -> {
        val verified = verifiedText(states)
        if (states.position.result == PositionCheckState.Result.MATCHES) {
            stringResource(R.string.signal_check_verdict_position, verified)
        } else {
            verified
        }
    }
    SignalCheckVerdict.CHECKING -> stringResource(R.string.signal_check_verdict_checking_text)
    SignalCheckVerdict.LIMITED -> stringResource(
        if (states.osnma.enabled) {
            R.string.signal_check_verdict_limited_text
        } else {
            R.string.signal_check_verdict_off_text
        }
    )
}

@Composable
private fun verifiedText(states: SignalCheckStates): String {
    val count = states.osnma.status?.authenticatedSatellites?.size ?: 0
    return LocalContext.current.resources
        .getQuantityString(R.plurals.signal_check_verified, count, count)
}

@Composable
private fun lineValue(line: SignalCheckLine, states: SignalCheckStates): String =
    value(line, states.osnma, states.services, states.position, states.orbits, states.sbas)

/**
 * The result of a topic in a few words
 *
 * @param available whether the checks that need Galileo pages are possible
 */
@Composable
private fun rowText(
    section: SignalCheckSection,
    lines: List<SignalCheckLine>,
    states: SignalCheckStates,
    available: Boolean
): String {
    val needsPages = stringResource(R.string.signal_check_row_needs_pages)
    fun line(topic: Topic) = lines.firstOrNull { it.topic == topic }
    return when (section) {
        SignalCheckSection.GENUINE -> line(Topic.OSNMA)?.let {
            if (it.level == Level.GOOD) verifiedText(states) else lineValue(it, states)
        } ?: needsPages
        SignalCheckSection.POSITION_TIME -> {
            val position = line(Topic.POSITION)?.let { lineValue(it, states) }
            val clock = states.osnma.phoneClockOffsetMillis?.let {
                stringResource(
                    R.string.signal_check_row_clock,
                    stringResource(R.string.signal_check_time, it / 1000.0)
                )
            }
            val jumps = line(Topic.ORBITS)?.let { lineValue(it, states) }
            listOfNotNull(position, clock, jumps).joinToString(" · ").ifEmpty { needsPages }
        }
        SignalCheckSection.RECEPTION -> if (!available) needsPages else {
            val pages = states.services.receptionPercent
                ?.let { stringResource(R.string.signal_check_row_pages, it) }
                ?: stringResource(R.string.signal_check_row_pages_early)
            val gained = states.osnma.repairComparison?.gained.orEmpty().size
            if (gained == 0) pages else pages + " · " + LocalContext.current.resources
                .getQuantityString(R.plurals.signal_check_row_gained, gained, gained)
        }
        SignalCheckSection.CORRECTION -> line(Topic.SBAS)?.let {
            stringResource(
                R.string.signal_check_line, sbasName(states.sbas), lineValue(it, states)
            )
        } ?: stringResource(R.string.signal_check_row_no_sbas)
        SignalCheckSection.WARNINGS ->
            line(Topic.WARNINGS)?.let { lineValue(it, states) } ?: needsPages
    }
}

@Composable
private fun SectionRow(title: String, text: String, level: Level, onClick: () -> Unit) {
    val (icon, color, description) = when (level) {
        Level.PROBLEM ->
            Triple(Icons.Filled.Warning, ChipColors.Red, R.string.signal_check_level_problem)
        Level.ATTENTION ->
            Triple(Icons.Filled.Warning, ChipColors.Amber, R.string.signal_check_level_attention)
        Level.GOOD ->
            Triple(Icons.Filled.CheckCircle, ChipColors.Green, R.string.signal_check_level_good)
        Level.NEUTRAL ->
            Triple(Icons.Filled.Info, ChipColors.Gray, R.string.signal_check_level_neutral)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .defaultMinSize(minHeight = 60.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Icon(
            icon,
            contentDescription = stringResource(description),
            tint = color,
            modifier = Modifier.size(24.dp)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp, end = 8.dp)
        ) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(
                text,
                fontSize = 13.sp,
                color = MaterialTheme.colors.onSurface.copy(alpha = 0.7f)
            )
        }
        Icon(
            Icons.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colors.onSurface.copy(alpha = 0.6f)
        )
    }
}

/** The cards of one topic, also drawn by the screenshot test */
@Composable
internal fun SignalCheckDetails(
    section: SignalCheckSection,
    states: SignalCheckStates,
    onOpenSettings: () -> Unit
) {
    val osnma = states.osnma
    val shown = osnmaShown(osnma)
    // Which checks are possible at all; without them a card would be missing without a reason
    val needsPages = section != SignalCheckSection.CORRECTION
    LazyColumn(modifier = Modifier.fillMaxWidth()) {
        if (needsPages && !osnma.enabled) item(key = "osnma_off") { OsnmaOff(onOpenSettings) }
        if (needsPages && osnma.enabled && !shown) item(key = "no_pages") { NoPages() }
        when (section) {
            SignalCheckSection.GENUINE -> item(key = "osnma") { OsnmaCard(osnma) }
            SignalCheckSection.POSITION_TIME -> {
                if (shown) item(key = "position") { PositionCheckCard(states.position, osnma) }
                item(key = "time_orbits") { TimeAndOrbitsCard(osnma, states.orbits) }
            }
            SignalCheckSection.RECEPTION -> if (shown && osnma.enabled) {
                item(key = "reception") { ReceptionCard(states.services) }
                item(key = "repairs") { RepairsCard(osnma.status, osnma.repairComparison) }
            }
            SignalCheckSection.CORRECTION -> item(key = "sbas") {
                SbasCard(states.egnos, states.sbas, states.phoneSbas)
            }
            SignalCheckSection.WARNINGS -> if (shown) item(key = "services") {
                GalileoServicesCard(
                    states.services, osnma.enabled, states.location ?: Location("default")
                )
            }
        }
    }
}

@Composable
private fun NoPages() {
    Text(
        text = stringResource(R.string.signal_check_verdict_limited_text),
        fontSize = 13.sp,
        modifier = Modifier.padding(16.dp)
    )
}

@Composable
private fun OsnmaOff(onOpenSettings: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(5.dp)
            .clickable(role = Role.Button, onClick = onOpenSettings)
            .defaultMinSize(minHeight = 48.dp),
        elevation = 2.dp
    ) {
        Text(
            text = stringResource(R.string.signal_check_osnma_off),
            fontSize = 13.sp,
            modifier = Modifier.padding(12.dp)
        )
    }
}
