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
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.Card
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import com.android.gpstest.ui.knownissues.accentText
import com.android.gpstest.ui.status.GalileoServicesCard
import com.android.gpstest.ui.status.OsnmaCard
import com.android.gpstest.ui.status.PositionCheckCard
import com.android.gpstest.ui.status.ReceptionCard
import com.android.gpstest.ui.status.RepairsCard
import com.android.gpstest.ui.status.SbasCard
import com.android.gpstest.ui.status.TimeAndOrbitsCard
import com.android.gpstest.ui.status.osnmaShown

/**
 * Everything the app finds out about the signals beyond the position, ordered by question: are
 * they genuine, are they corrected, what else do they carry, and how well are they received.
 *
 * @param onOpenSettings opens Settings, from the notice that Galileo OSNMA is turned off
 */
@Composable
fun SignalCheckScreen(
    osnmaRepository: OsnmaRepository,
    signalCheckRepository: SignalCheckRepository,
    egnosRepository: EgnosRepository,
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
    SignalCheckContent(
        osnma, services, orbits, position, location, sbas, egnos, phoneSbas, onOpenSettings
    )
}

/** The screen with the given states, also drawn by the screenshot test */
@Composable
internal fun SignalCheckContent(
    osnma: OsnmaUiState,
    services: GalileoServicesState,
    orbits: OrbitCheckState,
    position: PositionCheckState,
    location: Location?,
    sbas: List<SatelliteStatus>,
    egnos: EgnosUiState,
    phoneSbas: PhoneSbasStats,
    onOpenSettings: () -> Unit,
    listState: LazyListState = rememberLazyListState()
) {
    val shown = osnmaShown(osnma)
    LazyColumn(state = listState, modifier = Modifier.fillMaxWidth()) {
        section(R.string.signal_check_section_genuine)
        if (!osnma.enabled) item(key = "osnma_off") { OsnmaOff(onOpenSettings) }
        if (shown) {
            item(key = "osnma") { OsnmaCard(osnma) }
            item(key = "position") { PositionCheckCard(position, osnma) }
        }
        item(key = "time_orbits") { TimeAndOrbitsCard(osnma, orbits) }
        section(R.string.signal_check_section_corrected)
        item(key = "sbas") { SbasCard(egnos, sbas, phoneSbas) }
        if (shown) {
            section(R.string.signal_check_section_services)
            item(key = "services") {
                GalileoServicesCard(services, osnma.enabled, location ?: Location("default"))
            }
            section(R.string.signal_check_section_reception)
            item(key = "reception") { ReceptionCard(services) }
            item(key = "repairs") { RepairsCard(osnma.status) }
        }
    }
}

private fun LazyListScope.section(@StringRes title: Int) = item(key = "section_$title") {
    Text(
        text = stringResource(title),
        fontSize = 15.sp,
        color = accentText,
        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 2.dp)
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
