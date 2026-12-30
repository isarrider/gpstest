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

import android.location.GnssNavigationMessage
import android.location.Location
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.MaterialTheme
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.gpstest.Application
import com.android.gpstest.R
import com.android.gpstest.library.capabilities.SeenCapabilities
import com.android.gpstest.library.data.EgnosConnection
import com.android.gpstest.library.data.EgnosUiState
import com.android.gpstest.library.data.PhoneSbasStats
import com.android.gpstest.library.egnos.EgnosSnapshot
import com.android.gpstest.library.egnos.GalmonSbasStatus
import com.android.gpstest.library.egnos.GeoDirection
import com.android.gpstest.library.egnos.PhoneSbasDecoder
import com.android.gpstest.library.egnos.SbasMinute
import com.android.gpstest.library.egnos.SbasRegions
import com.android.gpstest.library.egnos.SbasSatellites
import com.android.gpstest.library.egnos.SbasUsageState
import com.android.gpstest.library.model.SatelliteStatus
import com.android.gpstest.library.model.SbasType
import com.android.gpstest.ui.components.AnswerCard
import com.android.gpstest.ui.components.AnswerLevel
import com.android.gpstest.ui.components.CardNote
import com.android.gpstest.ui.components.CardSection
import com.android.gpstest.ui.components.ChipColors
import com.android.gpstest.ui.components.ChipFlow
import com.android.gpstest.ui.components.Explanation
import com.android.gpstest.ui.components.FoldingCard
import com.android.gpstest.ui.components.LightText
import com.android.gpstest.ui.components.StatusChip
import java.text.NumberFormat
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private val greenText: Color
    @Composable get() = if (MaterialTheme.colors.isLight) ChipColors.Green else Color(0xFF81C784)

private val amberText: Color
    @Composable get() = if (MaterialTheme.colors.isLight) ChipColors.Amber else Color(0xFFFFB74D)

/** No new message for this long: the data is shown as stale */
private const val STALE_MILLIS = 30_000L

/** An SBAS GEO tracked by the phone, with all its signals */
private data class TrackedGeo(
    val prn: Int,
    val system: SbasType,
    val cn0: Float?,
    val usedInFix: Boolean
)

/** Where the SBAS data shown on the card comes from */
private enum class SbasSource { EDAS, PHONE }

/**
 * The SBAS screen of the Signal check (EGNOS, WAAS, MSAS, ...):
 * - one answer: whether the phone uses SBAS for the position,
 * - where the satellites stand in the sky, and how well they're received: for every system the
 *   phone receives a GEO of or got messages from, and for the one made for this place
 *   (SbasRegions), all its GEOs (SbasSatellites),
 * - how much of the last 30 minutes SBAS was used,
 * - technical details: whether the phone delivers SBAS messages itself, and the SBAS data
 *   (corrections, integrity, ionosphere): decoded from the phone's own SBAS messages where the
 *   phone delivers them, so without any login, or for EGNOS received from EDAS over the internet
 *   if that's set up. EDAS wins while it's live; otherwise the phone's data, of the GEO
 *   PhoneSbasDecoder.chooseSource picks (one used in the fix first),
 * - what all of that means.
 */
@Composable
fun SbasScreen(
    state: EgnosUiState,
    sbasStatuses: List<SatelliteStatus>,
    phoneSbas: PhoneSbasStats,
    usage: SbasUsageState,
    location: Location?
) {
    val geos = sbasStatuses
        .groupBy { it.svid }
        .map { (prn, signals) ->
            TrackedGeo(
                prn = prn,
                system = signals.first().sbasType,
                cn0 = signals.map { it.cn0DbHz }.filter { it != SatelliteStatus.NO_DATA }.maxOrNull(),
                usedInFix = signals.any { it.usedInFix }
            )
        }
        .sortedBy { it.prn }

    // Ticks every second so the age of the last message stays current
    var now by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = SystemClock.elapsedRealtime()
        }
    }
    val ageMillis = state.lastMessageElapsedMillis?.let { now - it }

    // Fork only: worldwide status from galmon.eu, fetched once a minute while the screen is
    // open and the setting is on (read on every recomposition, i.e. every second, so turning it on in
    // Settings takes effect when coming back)
    val galmonOn = Application.prefs.getBoolean(
        stringResource(R.string.pref_key_sbas_galmon), false
    )
    LaunchedEffect(galmonOn) {
        if (galmonOn) GalmonSbasStatus.refreshLoop()
    }
    val galmonState by GalmonSbasStatus.state.collectAsState()
    val galmon = if (galmonOn) galmonState.geos else emptyMap()

    // The phone's own SBAS data, see PhoneSbasDecoder
    val phone = phoneSbas.decoded
    val phoneSource = PhoneSbasDecoder.chooseSource(
        phone, now, geos.filter { it.usedInFix }.map { it.prn }.toSet()
    )
    val phoneSnapshot = phoneSource?.let { phone.snapshots[it.prn] }
    val phoneAgeMillis = phoneSource?.let { now - it.lastElapsedMillis }
    val edasShown = state.enabled && state.connection != EgnosConnection.NOT_CONFIGURED
    val source = when {
        state.connection == EgnosConnection.LIVE -> SbasSource.EDAS
        phoneSnapshot != null -> SbasSource.PHONE
        edasShown -> SbasSource.EDAS
        else -> null
    }
    val shownSnapshot = when (source) {
        SbasSource.EDAS -> state.snapshot
        SbasSource.PHONE -> phoneSnapshot
        null -> null
    }

    // The systems to list: those the phone receives a GEO of or got messages from, and the one made
    // for this place, so there's something to look for while none is received. Each with all its
    // GEOs, the ones it uses in the fix first, then by how many it receives
    val local = location?.let { SbasRegions.systemAt(it.latitude, it.longitude) }
    val phonePrns = phone.geos.keys.filter { it in 120..158 }
    val systems = (geos.map { it.system } + phonePrns.map { SbasSatellites.system(it) } +
            listOfNotNull(local))
        .distinct()
        .sortedWith(
            compareBy<SbasType> { system -> geos.none { it.system == system && it.usedInFix } }
                .thenByDescending { system -> geos.count { it.system == system } }
                .thenBy { it.name }
        )
    val groups = systems.map { system ->
        val prns = (if (system == SbasType.UNKNOWN) emptySet() else SbasSatellites.prnsOf(system)) +
                geos.filter { it.system == system }.map { it.prn } +
                phonePrns.filter { SbasSatellites.system(it) == system }
        system to prns.sorted().map { prn ->
            GeoRow(
                prn = prn,
                tracked = geos.firstOrNull { it.prn == prn },
                testMode = phone.geos[prn]?.dontUse == true
            )
        }
    }

    Column {
        SbasAnswer(geos, usage, shownSnapshot, local)
        FoldingCard(
            id = "sbas_where",
            title = stringResource(R.string.sbas_where_title),
            subtitle = stringResource(R.string.sbas_where_subtitle)
        ) {
            if (groups.isEmpty()) {
                Text(stringResource(R.string.sbas_where_none), fontSize = 13.sp)
            }
            groups.forEach { (system, rows) -> Geos(system, rows, galmon, location) }
            if (location == null && groups.isNotEmpty()) {
                CardNote(stringResource(R.string.sbas_where_no_position))
            }
        }
        SbasUsageCard(usage)
        FoldingCard("sbas_technical", stringResource(R.string.signal_check_technical)) {
            if (source == SbasSource.PHONE) {
                PhoneChip(phoneSnapshot?.dontUse == true)
            } else if (edasShown) {
                ConnectionChip(state, ageMillis)
            }
            if (galmonOn) GalmonRow(galmonState, now)
            PhoneSbas(phoneSbas)
            when (state.connection) {
                // No EDAS: a hint, unless the phone delivers the messages itself
                EgnosConnection.OFF ->
                    if (phoneSnapshot == null) SmallText(stringResource(R.string.egnos_off_hint))
                EgnosConnection.NOT_CONFIGURED -> {
                    // Right above its hint: it's only about EDAS, not about the rows before
                    if (state.enabled) ConnectionChip(state, ageMillis)
                    SmallText(stringResource(R.string.egnos_setup_hint))
                }
                else -> EdasConnection(state)
            }
            when (source) {
                SbasSource.EDAS -> Data(
                    state.snapshot,
                    ageMillis,
                    // Only named if the phone has data too, so it's clear which is shown
                    if (phoneSnapshot != null) stringResource(R.string.egnos_source_edas) else null
                )
                SbasSource.PHONE -> Data(
                    phoneSnapshot!!,
                    phoneAgeMillis,
                    stringResource(
                        R.string.egnos_source_phone,
                        stringResource(sbasSystemName(SbasSatellites.system(phoneSource.prn))),
                        phoneSource.prn
                    )
                )
                null -> Unit
            }
        }
        FoldingCard("sbas_meaning", stringResource(R.string.signal_check_meaning)) {
            listOf(
                R.string.sbas_meaning_what to R.string.sbas_meaning_what_text,
                R.string.sbas_meaning_where to R.string.sbas_meaning_where_text,
                R.string.sbas_meaning_used to R.string.sbas_meaning_used_text,
                R.string.sbas_meaning_corrections to R.string.sbas_meaning_corrections_text,
                R.string.sbas_meaning_messages to R.string.sbas_meaning_messages_text
            ).forEach { (term, text) -> Explanation(stringResource(term), stringResource(text)) }
        }
    }
}

/**
 * Whether the phone uses SBAS, in one line. Android only says whether a satellite is used, not how
 * much it helps, so neither does this.
 *
 * @param local the system made for this place, or null if there's none or it isn't known
 */
@Composable
private fun SbasAnswer(
    geos: List<TrackedGeo>,
    usage: SbasUsageState,
    snapshot: EgnosSnapshot?,
    local: SbasType?
) {
    val used = geos.firstOrNull { it.usedInFix }
    val percent = usage.usedPercent ?: 0
    val share = usage.usedPercent?.let { stringResource(R.string.sbas_answer_share, it) }
    // Known as soon as there are messages, whether or not the phone itself uses SBAS
    val corrected = snapshot?.takeIf { it.hasMask }?.usableSatellites?.size
        ?.let { quantity(R.plurals.sbas_answer_corrected, it) }
    val (title, reason) = when {
        used != null -> Pair(
            stringResource(R.string.sbas_answer_used, stringResource(sbasSystemName(used.system))),
            share ?: stringResource(R.string.sbas_answer_used_text)
        )
        geos.isNotEmpty() -> Pair(
            stringResource(
                R.string.sbas_answer_not_used, stringResource(sbasSystemName(geos.first().system))
            ),
            share?.takeIf { percent > 0 } ?: stringResource(R.string.sbas_answer_not_used_text)
        )
        else -> Pair(
            stringResource(R.string.sbas_none_in_view),
            if (usage.maybeNotReported) {
                stringResource(R.string.sbas_answer_not_reported)
            } else if (local != null) {
                stringResource(
                    R.string.sbas_answer_none_local, stringResource(sbasSystemName(local))
                )
            } else {
                stringResource(R.string.sbas_answer_none_text)
            }
        )
    }
    AnswerCard(
        if (used != null) AnswerLevel.GOOD else AnswerLevel.NEUTRAL,
        title,
        listOfNotNull(reason, corrected).joinToString("\n")
    )
}

/** How much of the last 30 minutes the position used SBAS, minute by minute */
@Composable
private fun SbasUsageCard(usage: SbasUsageState) {
    val percent = usage.usedPercent
    FoldingCard(
        id = "sbas_usage",
        title = stringResource(R.string.sbas_usage_title),
        subtitle = stringResource(R.string.sbas_usage_subtitle)
    ) {
        val text = percent?.let { stringResource(R.string.sbas_answer_share, it) }
            ?: stringResource(R.string.sbas_usage_early)
        Text(text, fontSize = 13.sp)
        // Right-aligned: minutes in which the app didn't listen have no state
        val slots = usage.slots.ifEmpty { List(SbasUsageState.MINUTES) { null } }
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .clearAndSetSemantics { contentDescription = text }
        ) {
            slots.forEach { UsageBlock(it?.state, Modifier.weight(1f).height(20.dp)) }
        }
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 4.dp)
        ) {
            LightText(stringResource(R.string.reception_chart_start))
            LightText(stringResource(R.string.reception_chart_now))
        }
        ChipFlow {
            UsageLegend(SbasMinute.State.USED, R.string.sbas_usage_used)
            UsageLegend(SbasMinute.State.RECEIVED, R.string.sbas_usage_received)
            UsageLegend(SbasMinute.State.NONE, R.string.sbas_usage_none)
            if (slots.any { it == null }) UsageLegend(null, R.string.sbas_usage_no_data)
        }
    }
}

/** One minute; the states differ in shape too, not only in color. Null: no data */
@Composable
private fun UsageBlock(state: SbasMinute.State?, modifier: Modifier) {
    val shape = RoundedCornerShape(2.dp)
    val line = MaterialTheme.colors.onSurface
    when (state) {
        SbasMinute.State.USED -> Box(modifier.clip(shape).background(ChipColors.Green))
        SbasMinute.State.RECEIVED -> Box(modifier.clip(shape).background(line.copy(alpha = 0.35f)))
        SbasMinute.State.NONE -> Box(modifier.border(1.dp, line.copy(alpha = 0.5f), shape))
        null -> Box(modifier.clip(shape).background(line.copy(alpha = 0.1f)))
    }
}

@Composable
private fun UsageLegend(state: SbasMinute.State?, @StringRes label: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        UsageBlock(state, Modifier.size(12.dp))
        LightText(stringResource(label), modifier = Modifier.padding(start = 4.dp))
    }
}

/** One line of the GEO list: a GEO of a listed system, received by the phone or not */
private data class GeoRow(
    val prn: Int,
    /** Null if the phone doesn't receive it */
    val tracked: TrackedGeo?,
    /** Its messages from the phone are Message Type 0 ("don't use"), e.g. a GEO in test */
    val testMode: Boolean
)

/**
 * Chip for SBAS data from the phone: live, or "don't use" (Message Type 0). Only shown while the
 * data is fresh: PhoneSbasDecoder.chooseSource drops a GEO without messages for 30 s.
 */
@Composable
private fun PhoneChip(dontUse: Boolean) {
    if (dontUse) {
        StatusChip(stringResource(R.string.egnos_chip_dont_use), ChipColors.Red)
    } else {
        StatusChip(stringResource(R.string.egnos_chip_live_phone), ChipColors.Green)
    }
}

/**
 * Whether the phone itself delivers SBAS messages (GnssNavigationMessage.TYPE_SBS): if it does,
 * they're decoded, so SBAS data shows without EDAS. Counts since the app started; the other navigation messages
 * show whether the phone delivers navigation messages at all.
 */
@Composable
private fun PhoneSbas(stats: PhoneSbasStats) {
    // The other types, most messages first, e.g. "Galileo I/NAV 3,377 · GPS L1 C/A 1,204"
    val others = stats.typeCounts
        .filterKeys { it != GnssNavigationMessage.TYPE_SBS }
        .entries
        .sortedByDescending { it.value }
        .joinToString(" · ") { (type, count) ->
            "${SeenCapabilities.navTypeName(type)} ${NumberFormat.getIntegerInstance().format(count)}"
        }
    when {
        stats.sbasMessages > 0 -> DetailRow(
            R.string.egnos_label_phone_sbas,
            stringResource(
                R.string.egnos_phone_sbas_value,
                NumberFormat.getIntegerInstance().format(stats.sbasMessages),
                stats.sbasPrns.sorted().joinToString(", "),
                stats.sbasDataSizes.sorted().joinToString("/")
            ),
            color = colorResource(R.color.update_dot),
            secondLine = others.takeIf { it.isNotEmpty() }
                ?.let { stringResource(R.string.egnos_phone_sbas_also, it) },
            meaning = R.string.sbas_meaning_row_phone_sbas
        )
        stats.allMessages > 0 -> DetailRow(
            R.string.egnos_label_phone_sbas,
            stringResource(R.string.egnos_phone_sbas_none_other),
            secondLine = stringResource(R.string.egnos_phone_sbas_delivers, others),
            meaning = R.string.sbas_meaning_row_phone_sbas
        )
        else -> DetailRow(
            R.string.egnos_label_phone_sbas,
            stringResource(R.string.egnos_phone_sbas_none),
            meaning = R.string.sbas_meaning_row_phone_sbas
        )
    }
}

@Composable
private fun ConnectionChip(state: EgnosUiState, ageMillis: Long?) {
    val (color, textId) = when (state.connection) {
        EgnosConnection.OFF -> return
        EgnosConnection.NOT_CONFIGURED -> Pair(ChipColors.Amber, R.string.egnos_chip_setup)
        EgnosConnection.IDLE -> Pair(ChipColors.Gray, R.string.egnos_chip_idle)
        EgnosConnection.CONNECTING -> Pair(ChipColors.Amber, R.string.egnos_chip_connecting)
        EgnosConnection.AUTH_FAILED -> Pair(ChipColors.Red, R.string.egnos_chip_login_failed)
        EgnosConnection.ERROR -> Pair(ChipColors.Red, R.string.egnos_chip_offline)
        EgnosConnection.LIVE -> when {
            state.snapshot.dontUse -> Pair(ChipColors.Red, R.string.egnos_chip_dont_use)
            ageMillis == null || ageMillis > STALE_MILLIS -> Pair(ChipColors.Amber, R.string.egnos_chip_stale)
            else -> Pair(ChipColors.Green, R.string.egnos_chip_live)
        }
    }
    StatusChip(stringResource(textId), color)
}

/**
 * The GEOs of one SBAS system: name and position, where it stands in the sky, and below C/N0 and
 * use in the fix if the phone receives it, else "not received". "Test (MT 0)" if its messages from
 * the phone say "don't use".
 */
@Composable
private fun Geos(
    system: SbasType,
    rows: List<GeoRow>,
    galmon: Map<Int, GalmonSbasStatus.Geo>,
    location: Location?
) {
    CardSection(stringResource(sbasSystemName(system)))
    rows.forEach { row ->
        val geo = SbasSatellites.geo(row.prn)
        val name = geo?.let {
            "${row.prn} ${it.name ?: stringResource(R.string.status_details_sbas_geo_unnamed)} (${it.position})"
        } ?: "${row.prn}"
        // Calculated, so it's also known for the ones that aren't received
        val longitude = geo?.longitude
        val direction = if (location == null || longitude == null) null else {
            GeoDirection.of(location.latitude, location.longitude, longitude)
        }
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
        ) {
            Text(
                name,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            if (direction != null) {
                Text(
                    if (direction.aboveHorizon) {
                        stringResource(
                            R.string.sbas_direction,
                            stringArrayResource(R.array.compass_points)[direction.compassPoint],
                            direction.elevation.roundToInt()
                        )
                    } else {
                        stringResource(R.string.sbas_direction_below)
                    },
                    fontSize = 13.sp
                )
            }
        }
        val tracked = row.tracked
        val reception = if (tracked == null) {
            stringResource(R.string.sbas_not_received)
        } else {
            val cn0 = tracked.cn0?.let { stringResource(R.string.egnos_geo_cn0, it) }
                ?: stringResource(R.string.egnos_geo_no_cn0)
            val used = stringResource(
                if (tracked.usedInFix) R.string.egnos_geo_used else R.string.egnos_geo_not_used
            )
            "$cn0, $used"
        }
        // Fork only: worldwide status from galmon.eu, if turned on (nothing if galmon doesn't list
        // the GEO)
        val world = galmon[row.prn]?.let {
            when {
                !it.heard -> R.string.sbas_galmon_not_heard
                it.ok -> R.string.sbas_galmon_ok
                else -> R.string.sbas_galmon_dont_use
            }
        }
        val test = if (row.testMode) R.string.egnos_geo_test else null
        Text(
            (listOf(reception) + listOfNotNull(test, world).map { stringResource(it) })
                .joinToString(", "),
            fontSize = 12.sp,
            color = when {
                row.testMode || world == R.string.sbas_galmon_dont_use -> amberText
                tracked?.usedInFix == true -> greenText
                else -> MaterialTheme.colors.onSurface.copy(alpha = 0.7f)
            }
        )
    }
}

/**
 * Fork only: where the worldwide status comes from (galmon.eu) and how old it is, or why it
 * couldn't be loaded
 */
@Composable
private fun GalmonRow(state: GalmonSbasStatus.State, now: Long) {
    // Local copies: properties of another module can't be smart-cast
    val fetched = state.fetchedElapsedMillis
    val error = state.error
    DetailRow(
        R.string.sbas_label_galmon,
        when {
            state.offline -> stringResource(R.string.sbas_galmon_offline)
            error != null -> stringResource(R.string.sbas_galmon_error, error)
            fetched == null -> stringResource(R.string.sbas_galmon_loading)
            else -> stringResource(R.string.sbas_galmon_updated, (now - fetched) / 1000)
        },
        // Being offline is no fault, e.g. in airplane mode
        color = if (error != null && !state.offline) MaterialTheme.colors.error else Color.Unspecified,
        meaning = R.string.sbas_meaning_row_galmon
    )
}

/** The EDAS connection: server and state */
@Composable
private fun EdasConnection(state: EgnosUiState) {
    val connectionText = stringResource(
        when (state.connection) {
            EgnosConnection.OFF -> R.string.egnos_state_off
            EgnosConnection.NOT_CONFIGURED -> R.string.egnos_state_not_configured
            EgnosConnection.IDLE -> R.string.egnos_state_idle
            EgnosConnection.CONNECTING -> R.string.egnos_state_connecting
            EgnosConnection.LIVE -> R.string.egnos_state_live
            EgnosConnection.AUTH_FAILED -> R.string.egnos_state_auth_failed
            EgnosConnection.ERROR -> R.string.egnos_state_error
        }
    ) + (state.detail?.let { " ($it)" } ?: "")
    DetailRow(
        R.string.egnos_label_connection,
        stringResource(R.string.egnos_connection_value, state.server, connectionText),
        color = when (state.connection) {
            EgnosConnection.AUTH_FAILED, EgnosConnection.ERROR -> MaterialTheme.colors.error
            else -> Color.Unspecified
        },
        meaning = R.string.sbas_meaning_row_connection
    )
}

/**
 * The EGNOS data received, from EDAS or from the phone: messages, types and the corrections.
 * [sourceText] names the source ("Data from"), or null to leave the row out.
 */
@Composable
private fun Data(s: EgnosSnapshot, ageMillis: Long?, sourceText: String?) {
    if (sourceText != null) {
        DetailRow(R.string.egnos_label_source, sourceText)
    }
    if (s.dontUse) {
        Text(
            text = stringResource(R.string.egnos_dont_use_warning),
            fontSize = 13.sp,
            color = MaterialTheme.colors.error,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
    DetailRow(
        R.string.egnos_label_messages,
        if (s.messages == 0L && s.crcErrors == 0L) {
            stringResource(R.string.egnos_messages_none)
        } else {
            stringResource(
                R.string.egnos_messages_value,
                s.messages,
                (ageMillis ?: 0L) / 1000,
                s.crcErrors
            )
        },
        meaning = R.string.sbas_meaning_row_messages
    )
    if (s.typeCounts.isNotEmpty()) {
        DetailRow(
            R.string.egnos_label_types,
            s.typeCounts.entries.joinToString(" ") { "MT${it.key}×${it.value}" },
            meaning = R.string.sbas_meaning_row_types
        )
    }
    Corrections(s)
}

@Composable
private fun Corrections(s: EgnosSnapshot) {
    val waiting = stringResource(R.string.egnos_value_waiting)
    val none = stringResource(R.string.egnos_value_none)
    if (!s.hasMask) {
        DetailRow(R.string.egnos_label_mask, waiting, meaning = R.string.sbas_meaning_row_mask)
    } else {
        val mask = stringResource(R.string.egnos_mask_value, s.iodp ?: 0, s.satellites.size)
        DetailRow(
            R.string.egnos_label_mask,
            // From the cache of an earlier app start until the GEO sends it again (fork only,
            // see PhoneSbasDecoder): corrections can be decoded right away
            s.maskCacheAgeSeconds?.let {
                stringResource(R.string.egnos_mask_cached, mask, it / 60)
            } ?: mask,
            meaning = R.string.sbas_meaning_row_mask
        )
        val usable = s.usableSatellites
        DetailRow(
            R.string.egnos_label_corrected,
            usable.joinToString(" ") { it.label }.ifEmpty { none },
            color = if (usable.isNotEmpty()) greenText else Color.Unspecified,
            meaning = R.string.sbas_meaning_row_corrected
        )
        val notMonitored = s.satellites.filter { it.notMonitored }
        if (notMonitored.isNotEmpty()) {
            DetailRow(
                R.string.egnos_label_not_monitored,
                notMonitored.joinToString(" ") { it.label },
                color = amberText,
                meaning = R.string.sbas_meaning_row_not_monitored
            )
        }
        val dontUse = s.satellites.filter { it.doNotUse }
        if (dontUse.isNotEmpty()) {
            DetailRow(
                R.string.egnos_label_dont_use,
                dontUse.joinToString(" ") { it.label },
                color = MaterialTheme.colors.error,
                meaning = R.string.sbas_meaning_row_dont_use
            )
        }
        DetailRow(
            R.string.egnos_label_long_term,
            stringResource(
                R.string.egnos_long_term_value,
                s.satellites.count { it.hasCurrentLongTerm }
            ),
            meaning = R.string.sbas_meaning_row_long_term
        )
    }
    DetailRow(
        R.string.egnos_label_iono,
        if (s.igpsInMask == 0) {
            waiting
        } else {
            stringResource(R.string.egnos_iono_value, s.igpsMonitored, s.igpsInMask, s.igpBands)
        },
        meaning = R.string.sbas_meaning_row_iono
    )
    if (s.geoAlmanac.isNotEmpty()) {
        val ranging = stringResource(R.string.egnos_almanac_ranging)
        val noRanging = stringResource(R.string.egnos_almanac_no_ranging)
        DetailRow(
            R.string.egnos_label_almanac,
            // map is inline, so stringResource can be called in it (unlike joinToString)
            s.geoAlmanac.map {
                stringResource(R.string.egnos_almanac_entry, it.prn, if (it.ranging) ranging else noRanging)
            }.joinToString(", "),
            meaning = R.string.sbas_meaning_row_almanac
        )
    }
}

@Composable
private fun DetailRow(
    @StringRes label: Int?,
    value: String,
    color: Color = Color.Unspecified,
    /** Optional second line below the value, in a lighter color */
    secondLine: String? = null,
    /** What the value means, below the row */
    @StringRes meaning: Int? = null
) {
    Row(modifier = Modifier.padding(top = 2.dp)) {
        Text(
            text = label?.let { stringResource(it) } ?: "",
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            modifier = Modifier.defaultMinSize(minWidth = 110.dp)
        )
        Column {
            Text(text = value, fontSize = 13.sp, color = color)
            if (secondLine != null) {
                Text(
                    text = secondLine,
                    fontSize = 13.sp,
                    color = MaterialTheme.colors.onSurface.copy(alpha = 0.6f)
                )
            }
        }
    }
    if (meaning != null) {
        LightText(stringResource(meaning), modifier = Modifier.padding(bottom = 4.dp))
    }
}

@Composable
private fun SmallText(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        modifier = Modifier.padding(top = 6.dp)
    )
}
