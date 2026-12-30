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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.gpstest.R
import com.android.gpstest.library.data.CrossCheckRepository
import com.android.gpstest.library.data.EgnosRepository
import com.android.gpstest.library.data.EgnosUiState
import com.android.gpstest.library.data.OsnmaRepository
import com.android.gpstest.library.data.OsnmaUiState
import com.android.gpstest.library.data.PhoneSbasStats
import com.android.gpstest.library.data.SignalCheckRepository
import com.android.gpstest.library.egnos.SbasUsageState
import com.android.gpstest.library.galservices.GalileoServicesState
import com.android.gpstest.library.model.SatelliteStatus
import com.android.gpstest.library.orbit.OrbitCheckState
import com.android.gpstest.library.orbit.PositionCheckState
import com.android.gpstest.library.orbit.SystemPositionsState
import com.android.gpstest.library.osnma.totalRepairs
import com.android.gpstest.library.signalcheck.CrossCheckState
import com.android.gpstest.library.signalcheck.SignalCheckLine
import com.android.gpstest.library.signalcheck.SignalCheckLine.Level
import com.android.gpstest.library.signalcheck.SignalCheckLine.Topic
import com.android.gpstest.library.signalcheck.SignalCheckOverview
import com.android.gpstest.library.signalcheck.SignalCheckSection
import com.android.gpstest.library.signalcheck.SignalCheckSummary
import com.android.gpstest.library.signalcheck.SignalCheckVerdict
import com.android.gpstest.library.signalcheck.SignalStrengthState
import com.android.gpstest.ui.components.AnswerCard
import com.android.gpstest.ui.components.AnswerLevel
import com.android.gpstest.ui.components.Card
import com.android.gpstest.ui.components.ChipColors
import com.android.gpstest.ui.status.CrossAltitudeCard
import com.android.gpstest.ui.status.CrossCheckAnswer
import com.android.gpstest.ui.status.CrossCheckExplanationCard
import com.android.gpstest.ui.status.CrossMovementCard
import com.android.gpstest.ui.status.CrossPositionCard
import com.android.gpstest.ui.status.CrossTimeCard
import com.android.gpstest.ui.status.GalileoServicesCard
import com.android.gpstest.ui.status.GalileoAnswer
import com.android.gpstest.ui.status.GalileoExplanationCard
import com.android.gpstest.ui.status.GalileoReceivedCard
import com.android.gpstest.ui.status.GalileoRepairedCard
import com.android.gpstest.ui.status.GalileoTechnicalCard
import com.android.gpstest.ui.status.GalileoVerifiedCard
import com.android.gpstest.ui.status.OrbitCheckCard
import com.android.gpstest.ui.status.OtherSystemsAnswer
import com.android.gpstest.ui.status.OtherSystemsExplanationCard
import com.android.gpstest.ui.status.PositionAndTimeCard
import com.android.gpstest.ui.status.SbasScreen
import com.android.gpstest.ui.status.SignalStrengthCard
import com.android.gpstest.ui.status.SystemPositionsCard
import com.android.gpstest.ui.status.osnmaShown
import com.android.gpstest.ui.status.positionResult
import com.android.gpstest.ui.status.quantity
import com.android.gpstest.ui.status.systemName

/** The current results of all checks */
internal class SignalCheckStates(
    val osnma: OsnmaUiState,
    val services: GalileoServicesState,
    val orbits: OrbitCheckState,
    val position: PositionCheckState,
    val location: Location?,
    val sbas: List<SatelliteStatus>,
    val egnos: EgnosUiState,
    val phoneSbas: PhoneSbasStats,
    val sbasUsage: SbasUsageState,
    val systems: SystemPositionsState = SystemPositionsState(),
    val strength: SignalStrengthState = SignalStrengthState(),
    val cross: CrossCheckState = CrossCheckState()
)

/**
 * Everything the app finds out about the signals beyond the position. First an overview: one
 * answer at the top and a row per topic. A tap on a row opens its details, back returns.
 *
 * @param start topic whose details are shown first; back then leaves the screen instead of going
 * to the overview
 * @param onTitle called with the title of what's shown, for the toolbar
 * @param onOpenSettings opens Settings, from the notice that Galileo OSNMA is turned off
 */
@Composable
fun SignalCheckScreen(
    osnmaRepository: OsnmaRepository,
    signalCheckRepository: SignalCheckRepository,
    crossCheckRepository: CrossCheckRepository,
    egnosRepository: EgnosRepository,
    start: SignalCheckSection? = null,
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
    val sbasUsage by signalCheckRepository.sbasUsage.collectAsState()
    val systems by signalCheckRepository.systems.collectAsState()
    val strength by signalCheckRepository.strength.collectAsState()
    val cross by crossCheckRepository.state.collectAsState()

    // Kept when the phone is rotated
    var section by rememberSaveable { mutableStateOf(start) }
    BackHandler(enabled = section != null && section != start) { section = null }
    val title = section?.let { title(it) } ?: R.string.signal_check_title
    LaunchedEffect(title) { onTitle(title) }

    val states = SignalCheckStates(
        osnma, services, orbits, position, location, sbas, egnos, phoneSbas,
        sbasUsage, systems, strength, cross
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
    SignalCheckSection.GALILEO -> R.string.signal_check_row_galileo
    SignalCheckSection.OTHER_SYSTEMS -> R.string.signal_check_row_other_systems
    SignalCheckSection.CROSS_CHECK -> R.string.cross_check_title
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
        sbasUsed = states.sbas.any { it.usedInFix },
        systems = states.systems,
        strength = states.strength,
        cross = states.cross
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
    val (title, level) = when (verdict) {
        SignalCheckVerdict.PROBLEM -> R.string.signal_check_verdict_problem to AnswerLevel.PROBLEM
        SignalCheckVerdict.EMERGENCY -> R.string.signal_check_verdict_emergency to AnswerLevel.PROBLEM
        SignalCheckVerdict.OK -> R.string.signal_check_verdict_ok to AnswerLevel.GOOD
        SignalCheckVerdict.CHECKING -> R.string.signal_check_verdict_checking to AnswerLevel.NEUTRAL
        SignalCheckVerdict.LIMITED -> R.string.signal_check_verdict_limited to AnswerLevel.NEUTRAL
    }
    AnswerCard(level, stringResource(title), verdictText(verdict, lines, states))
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
    return quantity(R.plurals.signal_check_verified, count)
}

@Composable
private fun lineValue(line: SignalCheckLine, states: SignalCheckStates): String =
    value(
        line, states.osnma, states.services, states.position, states.orbits, states.sbas,
        states.systems, states.strength, states.cross
    )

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
        SignalCheckSection.GALILEO -> if (!available) needsPages else {
            // What's verified, and only what's worth a look on the way there
            val osnma = line(Topic.OSNMA)?.let {
                if (it.level == Level.GOOD) verifiedText(states) else lineValue(it, states)
            }
            val position = line(Topic.POSITION)?.let {
                when (it.level) {
                    Level.GOOD -> stringResource(R.string.signal_check_row_position_matches)
                    Level.PROBLEM -> stringResource(
                        R.string.signal_check_line, label(it.topic, states.sbas), lineValue(it, states)
                    )
                    else -> null
                }
            }
            val clock = line(Topic.TIME)?.let {
                stringResource(R.string.signal_check_row_clock, lineValue(it, states))
            }
            val gained = states.osnma.repairComparison?.gained.orEmpty().size
            val repair = if (gained == 0) null else {
                quantity(R.plurals.signal_check_row_gained, gained)
            }
            val pages = line(Topic.PAGES)?.takeIf { it.level == Level.ATTENTION }?.let {
                stringResource(
                    R.string.signal_check_row_pages, states.services.receptionPercent ?: 0
                )
            }
            listOfNotNull(osnma, position, clock, repair, pages).joinToString(" · ")
        }
        SignalCheckSection.OTHER_SYSTEMS -> listOfNotNull(
            // A system without enough satellites isn't worth mentioning if the other one has them
            states.systems.systems
                .filterValues {
                    it.result == PositionCheckState.Result.MATCHES ||
                        it.result == PositionCheckState.Result.DIFFERS
                }
                .map { (system, state) ->
                    stringResource(systemName(system)) + " " + positionResult(state).lowercase()
                }
                .joinToString(" · ").ifEmpty { null },
            line(Topic.ORBITS)?.takeIf { it.level == Level.PROBLEM }?.let { lineValue(it, states) },
            line(Topic.STRENGTH)?.takeIf { it.level == Level.ATTENTION }
                ?.let { lineValue(it, states) }
        ).joinToString(" · ").ifEmpty { stringResource(R.string.signal_check_row_collecting) }
        SignalCheckSection.CROSS_CHECK -> line(Topic.CROSS_CHECK)?.let { lineValue(it, states) }
            ?: stringResource(R.string.signal_check_row_collecting)
        SignalCheckSection.CORRECTION -> line(Topic.SBAS)?.let {
            val percent = states.sbasUsage.usedPercent
            if (it.level == Level.GOOD && percent != null) {
                stringResource(R.string.signal_check_row_sbas_share, sbasName(states.sbas), percent)
            } else {
                stringResource(
                    R.string.signal_check_line, sbasName(states.sbas), lineValue(it, states)
                )
            }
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
    val needsPages =
        section == SignalCheckSection.GALILEO || section == SignalCheckSection.WARNINGS
    LazyColumn(modifier = Modifier.fillMaxWidth()) {
        if (needsPages && !osnma.enabled) item(key = "osnma_off") { OsnmaOff(onOpenSettings) }
        if (needsPages && osnma.enabled && !shown) item(key = "no_pages") { NoPages() }
        when (section) {
            SignalCheckSection.GALILEO -> if (shown && osnma.enabled) {
                item(key = "answer") { GalileoAnswer(osnma, states.position) }
                item(key = "received") { GalileoReceivedCard(states.services) }
                item(key = "repaired") { GalileoRepairedCard(osnma.status, osnma.repairComparison) }
                item(key = "verified") { GalileoVerifiedCard(osnma) }
                item(key = "position_time") { PositionAndTimeCard(osnma, states.position) }
                item(key = "technical") { GalileoTechnicalCard(osnma) }
                item(key = "meaning") { GalileoExplanationCard() }
            }
            SignalCheckSection.OTHER_SYSTEMS -> {
                item(key = "answer") {
                    OtherSystemsAnswer(states.systems, states.orbits, states.strength)
                }
                item(key = "positions") { SystemPositionsCard(states.systems) }
                item(key = "orbits") { OrbitCheckCard(states.orbits) }
                item(key = "strength") { SignalStrengthCard(states.strength) }
                item(key = "meaning") { OtherSystemsExplanationCard() }
            }
            SignalCheckSection.CROSS_CHECK -> {
                item(key = "answer") { CrossCheckAnswer(states.cross) }
                item(key = "position") { CrossPositionCard(states.cross.position) }
                states.cross.movement?.let { item(key = "movement") { CrossMovementCard(it) } }
                states.cross.altitude?.let { item(key = "altitude") { CrossAltitudeCard(it) } }
                item(key = "time") { CrossTimeCard(states.cross.time) }
                item(key = "meaning") { CrossCheckExplanationCard(states.cross) }
            }
            SignalCheckSection.CORRECTION -> item(key = "sbas") {
                SbasScreen(
                    states.egnos, states.sbas, states.phoneSbas, states.sbasUsage, states.location
                )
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
