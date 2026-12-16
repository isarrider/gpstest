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
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.Card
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.gpstest.Application
import com.android.gpstest.R
import com.android.gpstest.library.data.EgnosConnection
import com.android.gpstest.library.data.EgnosUiState
import com.android.gpstest.library.data.PhoneSbasStats
import com.android.gpstest.library.egnos.GalmonSbasStatus
import com.android.gpstest.library.egnos.PhoneSbasDecoder
import com.android.gpstest.library.egnos.SbasSatellites
import com.android.gpstest.library.egnos.EgnosSnapshot
import com.android.gpstest.library.model.SatelliteStatus
import com.android.gpstest.library.model.SbasType
import java.text.NumberFormat
import kotlinx.coroutines.delay

private val Green = Color(0xFF2E7D32)
private val Amber = Color(0xFFB26A00)
private val Gray = Color(0xFF757575)

private val greenText: Color
    @Composable get() = if (MaterialTheme.colors.isLight) Green else Color(0xFF81C784)

private val amberText: Color
    @Composable get() = if (MaterialTheme.colors.isLight) Amber else Color(0xFFFFB74D)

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
 * SBAS on the Status screen (EGNOS, WAAS, MSAS, ...), always shown and foldable like the OSNMA
 * card:
 * - the GEOs by system: for every system the phone receives a GEO of or got messages from, all
 *   its GEOs (SbasSatellites), with C/N0 and use in the fix, or "not in view"; systems the phone
 *   doesn't see aren't listed, so it isn't a list of 30 GEOs worldwide,
 * - whether the phone delivers SBAS messages itself, and which navigation messages it delivers,
 * - the SBAS data (corrections, integrity, ionosphere): decoded from the phone's own SBAS messages
 *   where the phone delivers them, so without any login, or for EGNOS received from EDAS over the
 *   internet if that's set up. EDAS wins while it's live; otherwise the phone's data, of the GEO
 *   PhoneSbasDecoder.chooseSource picks (one used in the fix first).
 */
@Composable
fun SbasCard(state: EgnosUiState, sbasStatuses: List<SatelliteStatus>, phoneSbas: PhoneSbasStats) {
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

    var expanded by remember { mutableStateOf(sbasCardExpanded) }
    // Ticks every second so the age of the last message stays current
    var now by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = SystemClock.elapsedRealtime()
        }
    }
    val ageMillis = state.lastMessageElapsedMillis?.let { now - it }

    // Fork only: worldwide status from galmon.eu, fetched once a minute while the card is open
    // and the setting is on (read on every recomposition, i.e. every second, so turning it on in
    // Settings takes effect when coming back)
    val galmonOn = Application.prefs.getBoolean(
        stringResource(R.string.pref_key_sbas_galmon), false
    )
    LaunchedEffect(expanded, galmonOn) {
        if (expanded && galmonOn) GalmonSbasStatus.refreshLoop()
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

    // The systems to list: those the phone receives a GEO of or got messages from. Each with all
    // its GEOs, the ones it uses in the fix first, then by how many it receives
    val phonePrns = phone.geos.keys.filter { it in 120..158 }
    val systems = (geos.map { it.system } + phonePrns.map { SbasSatellites.system(it) })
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

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(5.dp)
            .clickable {
                expanded = !expanded
                sbasCardExpanded = expanded
            },
        elevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.sbas_card_title),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Spacer(modifier = Modifier.width(8.dp))
                if (source == SbasSource.PHONE) {
                    PhoneChip(phoneSnapshot?.dontUse == true)
                } else {
                    ConnectionChip(state, ageMillis)
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = summary(geos, shownSnapshot) + if (expanded) "  ▴" else "  ▾",
                    fontSize = 13.sp,
                    maxLines = 1
                )
            }
            if (expanded) {
                if (groups.isEmpty()) {
                    DetailRow(null, stringResource(R.string.sbas_none_in_view))
                }
                groups.forEach { (system, rows) -> Geos(system, rows, galmon) }
                if (galmonOn) GalmonRow(galmonState, now)
                PhoneSbas(phoneSbas)
                when (state.connection) {
                    // No EDAS: a hint, unless the phone delivers the messages itself
                    EgnosConnection.OFF ->
                        if (phoneSnapshot == null) SmallText(stringResource(R.string.egnos_off_hint))
                    EgnosConnection.NOT_CONFIGURED -> SmallText(stringResource(R.string.egnos_setup_hint))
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
                SmallText(stringResource(R.string.egnos_explanation), FontStyle.Italic)
            }
        }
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
        Chip(MaterialTheme.colors.error, stringResource(R.string.egnos_chip_dont_use))
    } else {
        Chip(Green, stringResource(R.string.egnos_chip_live_phone))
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
            "${navMessageTypeName(type)} ${NumberFormat.getIntegerInstance().format(count)}"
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
                ?.let { stringResource(R.string.egnos_phone_sbas_also, it) }
        )
        stats.allMessages > 0 -> DetailRow(
            R.string.egnos_label_phone_sbas,
            stringResource(R.string.egnos_phone_sbas_none_other),
            secondLine = stringResource(R.string.egnos_phone_sbas_delivers, others)
        )
        else -> DetailRow(R.string.egnos_label_phone_sbas, stringResource(R.string.egnos_phone_sbas_none))
    }
}

/**
 * Short name of a GnssNavigationMessage type, as the signals are usually called (not translated,
 * like the band names elsewhere in the app). Unknown types as their number in hex.
 */
internal fun navMessageTypeName(type: Int): String = when (type) {
    GnssNavigationMessage.TYPE_GPS_L1CA -> "GPS L1 C/A"
    GnssNavigationMessage.TYPE_GPS_L2CNAV -> "GPS L2 CNAV"
    GnssNavigationMessage.TYPE_GPS_L5CNAV -> "GPS L5 CNAV"
    GnssNavigationMessage.TYPE_GPS_CNAV2 -> "GPS CNAV-2"
    GnssNavigationMessage.TYPE_SBS -> "SBAS"
    GnssNavigationMessage.TYPE_GLO_L1CA -> "GLONASS L1 C/A"
    GnssNavigationMessage.TYPE_QZS_L1CA -> "QZSS L1 C/A"
    GnssNavigationMessage.TYPE_BDS_D1 -> "BeiDou D1"
    GnssNavigationMessage.TYPE_BDS_D2 -> "BeiDou D2"
    GnssNavigationMessage.TYPE_BDS_CNAV1 -> "BeiDou CNAV1"
    GnssNavigationMessage.TYPE_BDS_CNAV2 -> "BeiDou CNAV2"
    GnssNavigationMessage.TYPE_GAL_I -> "Galileo I/NAV"
    GnssNavigationMessage.TYPE_GAL_F -> "Galileo F/NAV"
    GnssNavigationMessage.TYPE_IRN_L5CA -> "IRNSS L5 C/A"
    else -> "0x%04X".format(type)
}

/** Remembers whether the card is expanded while the app runs */
private var sbasCardExpanded = true

/**
 * The folded card's summary, e.g. "EGNOS 2, SDCM 1 in view · used in fix · 8 sats corrected":
 * the GEOs the phone receives by system, whether it uses any of them, and the corrected
 * satellites of the data shown
 */
@Composable
private fun summary(geos: List<TrackedGeo>, snapshot: EgnosSnapshot?): String {
    val parts = mutableListOf<String>()
    if (geos.isEmpty()) {
        parts.add(stringResource(R.string.egnos_summary_none_in_view))
    } else {
        // map is inline, so stringResource can be called in it (unlike joinToString)
        val bySystem = geos.groupBy { it.system }.entries
            .sortedByDescending { it.value.size }
            .map { (system, list) -> stringResource(sbasSystemName(system)) + " " + list.size }
        parts.add(stringResource(R.string.egnos_summary_in_view, bySystem.joinToString(", ")))
        parts.add(
            stringResource(
                if (geos.any { it.usedInFix }) R.string.egnos_summary_used else R.string.egnos_summary_not_used
            )
        )
    }
    if (snapshot != null && snapshot.hasMask) {
        parts.add(stringResource(R.string.egnos_summary_corrected, snapshot.usableSatellites.size))
    }
    return parts.joinToString(" · ")
}

@Composable
private fun ConnectionChip(state: EgnosUiState, ageMillis: Long?) {
    val (color, textId) = when (state.connection) {
        EgnosConnection.OFF -> Pair(Gray, R.string.egnos_chip_on_device)
        EgnosConnection.NOT_CONFIGURED -> Pair(Amber, R.string.egnos_chip_setup)
        EgnosConnection.IDLE -> Pair(Gray, R.string.egnos_chip_idle)
        EgnosConnection.CONNECTING -> Pair(Amber, R.string.egnos_chip_connecting)
        EgnosConnection.AUTH_FAILED -> Pair(MaterialTheme.colors.error, R.string.egnos_chip_login_failed)
        EgnosConnection.ERROR -> Pair(MaterialTheme.colors.error, R.string.egnos_chip_offline)
        EgnosConnection.LIVE -> when {
            state.snapshot.dontUse -> Pair(MaterialTheme.colors.error, R.string.egnos_chip_dont_use)
            ageMillis == null || ageMillis > STALE_MILLIS -> Pair(Amber, R.string.egnos_chip_stale)
            else -> Pair(Green, R.string.egnos_chip_live)
        }
    }
    Chip(color, stringResource(textId))
}

/** The small colored label next to the card's title */
@Composable
private fun Chip(color: Color, text: String) {
    Text(
        text = text,
        color = Color.White,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color)
            .padding(start = 6.dp, end = 6.dp, top = 1.dp, bottom = 1.dp)
    )
}

/**
 * The GEOs of one SBAS system, one line each: name, position, and C/N0 and use in the fix if the
 * phone receives it, else "not in view". "Test (MT 0)" if its messages from the phone say "don't
 * use". The system's name labels the first line.
 */
@Composable
private fun Geos(system: SbasType, rows: List<GeoRow>, galmon: Map<Int, GalmonSbasStatus.Geo>) {
    val test = stringResource(R.string.egnos_geo_test)
    val worldOk = stringResource(R.string.sbas_galmon_ok)
    val worldDontUse = stringResource(R.string.sbas_galmon_dont_use)
    val worldNotHeard = stringResource(R.string.sbas_galmon_not_heard)
    val systemName = sbasSystemName(system)
    rows.forEachIndexed { i, row ->
        val geo = SbasSatellites.geo(row.prn)
        val name = geo?.let {
            "${row.prn} ${it.name ?: stringResource(R.string.status_details_sbas_geo_unnamed)} (${it.position})"
        } ?: "${row.prn}"
        val tracked = row.tracked
        val value = if (tracked == null) {
            stringResource(R.string.egnos_geo_not_in_view_value, name)
        } else {
            val cn0 = tracked.cn0?.let { stringResource(R.string.egnos_geo_cn0, it) }
                ?: stringResource(R.string.egnos_geo_no_cn0)
            val used = stringResource(
                if (tracked.usedInFix) R.string.egnos_geo_used else R.string.egnos_geo_not_used
            )
            stringResource(R.string.egnos_geo_value, name, cn0, used)
        } + (if (row.testMode) ", $test" else "") +
            // Fork only: worldwide status from galmon.eu, if turned on (nothing if galmon
            // doesn't list the GEO)
            when (val world = galmon[row.prn]) {
                null -> ""
                else -> ", " + when {
                    !world.heard -> worldNotHeard
                    world.ok -> worldOk
                    else -> worldDontUse
                }
            }
        val worldDontUseNow = galmon[row.prn]?.let { it.heard && !it.ok } == true
        DetailRow(
            label = if (i == 0) systemName else null,
            value = value,
            color = when {
                row.testMode || worldDontUseNow -> amberText
                tracked?.usedInFix == true -> greenText
                tracked == null -> MaterialTheme.colors.onSurface.copy(alpha = 0.6f)
                else -> Color.Unspecified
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
            error != null -> stringResource(R.string.sbas_galmon_error, error)
            fetched == null -> stringResource(R.string.sbas_galmon_loading)
            else -> stringResource(R.string.sbas_galmon_updated, (now - fetched) / 1000)
        },
        color = if (error != null) MaterialTheme.colors.error else Color.Unspecified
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
        }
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
        }
    )
    if (s.typeCounts.isNotEmpty()) {
        DetailRow(
            R.string.egnos_label_types,
            s.typeCounts.entries.joinToString(" ") { "MT${it.key}×${it.value}" }
        )
    }
    Corrections(s)
}

@Composable
private fun Corrections(s: EgnosSnapshot) {
    val waiting = stringResource(R.string.egnos_value_waiting)
    val none = stringResource(R.string.egnos_value_none)
    if (!s.hasMask) {
        DetailRow(R.string.egnos_label_mask, waiting)
    } else {
        val mask = stringResource(R.string.egnos_mask_value, s.iodp ?: 0, s.satellites.size)
        DetailRow(
            R.string.egnos_label_mask,
            // From the cache of an earlier app start until the GEO sends it again (fork only,
            // see PhoneSbasDecoder): corrections can be decoded right away
            s.maskCacheAgeSeconds?.let {
                stringResource(R.string.egnos_mask_cached, mask, it / 60)
            } ?: mask
        )
        val usable = s.usableSatellites
        DetailRow(
            R.string.egnos_label_corrected,
            usable.joinToString(" ") { it.label }.ifEmpty { none },
            color = if (usable.isNotEmpty()) greenText else Color.Unspecified
        )
        val notMonitored = s.satellites.filter { it.notMonitored }
        if (notMonitored.isNotEmpty()) {
            DetailRow(
                R.string.egnos_label_not_monitored,
                notMonitored.joinToString(" ") { it.label },
                color = amberText
            )
        }
        val dontUse = s.satellites.filter { it.doNotUse }
        if (dontUse.isNotEmpty()) {
            DetailRow(
                R.string.egnos_label_dont_use,
                dontUse.joinToString(" ") { it.label },
                color = MaterialTheme.colors.error
            )
        }
        DetailRow(
            R.string.egnos_label_long_term,
            stringResource(
                R.string.egnos_long_term_value,
                s.satellites.count { it.hasCurrentLongTerm }
            )
        )
    }
    DetailRow(
        R.string.egnos_label_iono,
        if (s.igpsInMask == 0) {
            waiting
        } else {
            stringResource(R.string.egnos_iono_value, s.igpsMonitored, s.igpsInMask, s.igpBands)
        }
    )
    if (s.geoAlmanac.isNotEmpty()) {
        val ranging = stringResource(R.string.egnos_almanac_ranging)
        val noRanging = stringResource(R.string.egnos_almanac_no_ranging)
        DetailRow(
            R.string.egnos_label_almanac,
            // map is inline, so stringResource can be called in it (unlike joinToString)
            s.geoAlmanac.map {
                stringResource(R.string.egnos_almanac_entry, it.prn, if (it.ranging) ranging else noRanging)
            }.joinToString(", ")
        )
    }
}

@Composable
private fun DetailRow(
    @StringRes label: Int?,
    value: String,
    color: Color = Color.Unspecified,
    /** Optional second line below the value, in a lighter color */
    secondLine: String? = null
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
}

@Composable
private fun SmallText(text: String, fontStyle: FontStyle = FontStyle.Normal) {
    Text(
        text = text,
        fontSize = 11.sp,
        fontStyle = fontStyle,
        modifier = Modifier.padding(top = 6.dp)
    )
}
