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

import android.location.Location
import android.os.SystemClock
import android.text.format.DateUtils
import androidx.compose.foundation.layout.padding
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.gpstest.R
import com.android.gpstest.library.galservices.Camf
import com.android.gpstest.library.galservices.GalileoServicesState
import com.android.gpstest.library.galservices.ReceivedWarning
import com.android.gpstest.library.galservices.RescueReply
import com.android.gpstest.ui.components.CardNote
import com.android.gpstest.ui.components.CardRow
import com.android.gpstest.ui.components.CardSection
import com.android.gpstest.ui.components.CardTextColors
import com.android.gpstest.ui.components.ChipColors
import com.android.gpstest.ui.components.FoldableCard
import java.text.DateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Remembers whether the card is expanded while the app runs */
private var servicesCardExpanded = false

/** At least this share of the pages: messages of several pages usually arrive complete */
private const val GOOD_RECEPTION_PERCENT = 80

/** Below this share, most messages are lost */
private const val POOR_RECEPTION_PERCENT = 40

/**
 * Two services Galileo sends besides navigation, in every page of the E1-B signal, and how many
 * of these pages the phone receives:
 * - public emergency warnings (EWSS),
 * - replies to emergency beacons (SAR return link). The beacon IDs are never shown.
 *
 * Hidden while OSNMA is turned off in Settings, as both use the same pages.
 */
@Composable
fun GalileoServicesCard(state: GalileoServicesState, enabled: Boolean, location: Location) {
    if (!enabled) return
    var expanded by remember { mutableStateOf(servicesCardExpanded) }
    // Ticks so the ages shown stay current without new pages
    var now by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(expanded) {
        while (expanded) {
            now = SystemClock.elapsedRealtime()
            delay(5_000)
        }
    }
    val active = state.activeWarnings
    val percent = state.receptionPercent
    val (chip, chipColor) = when {
        active.isNotEmpty() -> stringResource(R.string.galserv_chip_warning) to ChipColors.Red
        state.pagesRead == 0L -> stringResource(R.string.galserv_chip_no_data) to ChipColors.Gray
        else -> stringResource(R.string.galserv_chip_no_warning) to ChipColors.Green
    }
    FoldableCard(
        title = stringResource(R.string.galserv_title),
        chip = chip,
        chipColor = chipColor,
        summary = when {
            active.isNotEmpty() -> hazardName(active.first().camf)
            percent != null -> stringResource(R.string.galserv_summary_pages, percent)
            else -> ""
        },
        expanded = expanded,
        onToggle = {
            expanded = !expanded
            servicesCardExpanded = expanded
        }
    ) {
        Warnings(state, location, now)
        RescueReplies(state, now)
        Reception(state)
        CardNote(stringResource(R.string.galserv_explanation))
    }
}

@Composable
private fun Warnings(state: GalileoServicesState, location: Location, now: Long) {
    CardSection(stringResource(R.string.galserv_section_warnings))
    if (state.warnings.isEmpty()) {
        CardRow(
            stringResource(R.string.galserv_label_now),
            stringResource(
                if (state.pagesRead == 0L) R.string.galserv_no_pages else R.string.galserv_no_warning
            )
        )
    }
    state.warnings.forEach { Warning(it, location, now) }
}

@Composable
private fun Warning(warning: ReceivedWarning, location: Location, now: Long) {
    val camf = warning.camf
    val severity = stringResource(
        when (camf.severity) {
            Camf.Severity.UNKNOWN -> R.string.galserv_severity_unknown
            Camf.Severity.MODERATE -> R.string.galserv_severity_moderate
            Camf.Severity.SEVERE -> R.string.galserv_severity_severe
            Camf.Severity.EXTREME -> R.string.galserv_severity_extreme
        }
    )
    val quiet = camf.isTest || camf.type == Camf.Type.ALL_CLEAR
    Text(
        text = hazardName(camf) + " · " + severity,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        color = if (quiet) Color.Unspecified else CardTextColors.Red,
        modifier = Modifier.padding(top = 4.dp)
    )
    val type = stringResource(
        when {
            camf.isTest -> R.string.galserv_type_test
            camf.type == Camf.Type.UPDATE -> R.string.galserv_type_update
            camf.type == Camf.Type.ALL_CLEAR -> R.string.galserv_type_all_clear
            else -> R.string.galserv_type_alert
        }
    )
    CardRow(
        stringResource(R.string.galserv_label_type),
        type + " · " + stringResource(R.string.galserv_not_verified)
    )
    CardRow(
        stringResource(R.string.galserv_label_from),
        stringResource(
            R.string.galserv_from_value,
            camf.countryIso?.let { Locale("", it).displayCountry }
                ?: stringResource(R.string.galserv_country_code, camf.countryCode),
            camf.providerCode
        )
    )
    onsetText(camf)?.let { CardRow(stringResource(R.string.galserv_label_starts), it) }
    CardRow(
        stringResource(R.string.galserv_label_lasts),
        stringResource(
            when (camf.duration) {
                Camf.Duration.UNKNOWN -> R.string.galserv_duration_unknown
                Camf.Duration.UP_TO_6_HOURS -> R.string.galserv_duration_6
                Camf.Duration.FROM_6_TO_12_HOURS -> R.string.galserv_duration_12
                Camf.Duration.FROM_12_TO_24_HOURS -> R.string.galserv_duration_24
            }
        )
    )
    CardRow(stringResource(R.string.galserv_label_area), areaText(camf, location))
    CardRow(stringResource(R.string.galserv_label_what_to_do), instructions(camf))
    CardRow(
        stringResource(R.string.galserv_label_received),
        stringResource(
            R.string.galserv_received_from,
            ago(warning.lastElapsedMillis, now),
            warning.satellites.sorted().joinToString(", ") { "E%02d".format(it) }
        )
    )
}

@Composable
private fun RescueReplies(state: GalileoServicesState, now: Long) {
    CardSection(stringResource(R.string.galserv_section_rescue))
    val total = state.replies.values.sum()
    if (total == 0) {
        CardRow(
            stringResource(R.string.galserv_label_received),
            stringResource(R.string.galserv_rescue_none)
        )
        return
    }
    CardRow(
        stringResource(R.string.galserv_label_received),
        stringResource(
            R.string.galserv_rescue_value,
            total,
            state.replies[RescueReply.Service.TEST] ?: 0
        )
    )
    CardRow(
        stringResource(R.string.galserv_label_answered),
        state.beaconsAnswered.toString()
    )
    val svn = state.lastReplySvn
    val last = state.lastReplyElapsedMillis
    if (svn != null && last != null) {
        CardRow(
            stringResource(R.string.galserv_label_last),
            stringResource(R.string.galserv_received_from, ago(last, now), "E%02d".format(svn))
        )
    }
}

/** How many pages arrive: lost pages also mean lost warnings, rescue replies and OSNMA data */
@Composable
private fun Reception(state: GalileoServicesState) {
    CardSection(stringResource(R.string.galserv_section_reception))
    val percent = state.receptionPercent
    CardRow(
        stringResource(R.string.galserv_label_pages),
        percent?.let { stringResource(R.string.galserv_pages_value, it) }
            ?: stringResource(R.string.galserv_pages_early),
        color = when {
            percent == null -> Color.Unspecified
            percent >= GOOD_RECEPTION_PERCENT -> CardTextColors.Green
            percent >= POOR_RECEPTION_PERCENT -> CardTextColors.Amber
            else -> CardTextColors.Red
        }
    )
    if (percent == null) return
    CardRow(
        stringResource(R.string.galserv_label_per_satellite),
        state.reception.joinToString(" · ") { "E%02d %d%%".format(it.svn, it.percent) }
    )
    if (percent < GOOD_RECEPTION_PERCENT) {
        CardNote(stringResource(R.string.galserv_pages_missing_hint))
    }
}

@Composable
private fun hazardName(camf: Camf): String =
    stringArrayResource(R.array.ewss_hazards).getOrNull(camf.hazardCode - 1)
        ?: stringResource(R.string.galserv_hazard_unknown, camf.hazardCode)

/** What to do, if the codes are of the list this app knows; always with the official sources */
@Composable
private fun instructions(camf: Camf): String {
    val official = stringResource(R.string.galserv_follow_official)
    if (!camf.knownInstructions) {
        return stringResource(R.string.galserv_instruction_codes, camf.guidanceA, camf.guidanceB) +
            " " + official
    }
    val texts = listOf(
        stringArrayResource(R.array.ewss_instructions_a).getOrNull(camf.guidanceA),
        stringArrayResource(R.array.ewss_instructions_b).getOrNull(camf.guidanceB)
    )
    return (texts.filterNot { it.isNullOrEmpty() } + official).joinToString(" ")
}

/**
 * Size of the area, and whether the user may be in it. Only certain answers are given: inside the
 * shorter half-axis or outside the longer one; anything between may be affected.
 */
@Composable
private fun areaText(camf: Camf, location: Location): String {
    val size = stringResource(
        R.string.galserv_area_size,
        kilometers(2 * camf.semiMajorAxisKm),
        kilometers(2 * camf.semiMinorAxisKm)
    )
    // The default location before the first fix has the time 0
    if (location.time == 0L) return size
    val result = FloatArray(1)
    Location.distanceBetween(
        location.latitude, location.longitude, camf.latitude, camf.longitude, result
    )
    val distanceKm = result[0] / 1000.0
    return size + "\n" + when {
        distanceKm <= camf.semiMinorAxisKm -> stringResource(R.string.galserv_area_inside)
        distanceKm > camf.semiMajorAxisKm ->
            stringResource(R.string.galserv_area_outside, kilometers(distanceKm))
        else -> stringResource(R.string.galserv_area_maybe)
    }
}

private fun kilometers(km: Double): String =
    if (km < 10) "%.1f".format(km) else km.roundToInt().toString()

/** Start in local time, or null if the warning doesn't give one */
@Composable
private fun onsetText(camf: Camf): String? {
    val minutes = camf.onsetMinuteOfWeek ?: return null
    return remember(camf) {
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            // Back to Monday 00:00 UTC of this week
            val daysSinceMonday = (get(Calendar.DAY_OF_WEEK) + 5) % 7
            add(Calendar.DAY_OF_MONTH, -daysSinceMonday + if (camf.onsetNextWeek) 7 else 0)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MINUTE, minutes)
        }
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(calendar.time)
    }
}

/** "2 min. ago" */
private fun ago(elapsedMillis: Long, now: Long): String = DateUtils.getRelativeTimeSpanString(
    elapsedMillis, maxOf(now, elapsedMillis), DateUtils.MINUTE_IN_MILLIS,
    DateUtils.FORMAT_ABBREV_RELATIVE
).toString()
