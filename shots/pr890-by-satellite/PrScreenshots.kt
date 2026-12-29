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
package com.android.gpstest

import android.location.Location
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.test.internal.runner.junit4.AndroidJUnit4ClassRunner
import com.android.gpstest.library.data.FixState
import com.android.gpstest.library.model.Cn0History
import com.android.gpstest.library.model.DilutionOfPrecision
import com.android.gpstest.library.model.GnssType
import com.android.gpstest.library.model.SatelliteMetadata
import com.android.gpstest.library.model.SatelliteStatus
import com.android.gpstest.library.osnma.OsnmaMark
import com.android.gpstest.ui.HelpActivity
import com.android.gpstest.ui.status.GnssStatusCard
import com.android.gpstest.ui.status.GroupedListState
import com.android.gpstest.ui.status.LocationCard
import com.android.gpstest.ui.status.StatusSortDialog
import com.android.gpstest.ui.status.groupSatellites
import com.android.gpstest.ui.status.groupedStatusItems
import kotlin.math.sin
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4ClassRunner::class)
class PrScreenshots {

    /** Satellite, system, signals as (MHz, C/N0), used in fix, elevation, azimuth */
    private fun sat(
        svid: Int, type: GnssType, used: Boolean, elevation: Float, azimuth: Float,
        vararg signals: Pair<Double, Float>
    ) = signals.map { (mhz, cn0) ->
        SatelliteStatus(svid, type, cn0, true, true, used && cn0 > 0, elevation, azimuth).apply {
            hasCarrierFrequency = true
            carrierFrequencyHz = mhz * 1e6
            hasBasebandCn0DbHz = true
            basebandCn0DbHz = (cn0 - 4).coerceAtLeast(0f)
        }
    }

    private val l1 = 1575.42
    private val l5 = 1176.45
    private val b1 = 1561.098
    private val statuses = listOf(
        sat(5, GnssType.NAVSTAR, true, 13f, 150f, l1 to 32.4f),
        sat(16, GnssType.NAVSTAR, true, 67f, 253f, l1 to 41.2f),
        sat(18, GnssType.NAVSTAR, true, 74f, 142f, l1 to 38.2f, l5 to 30.1f),
        sat(23, GnssType.NAVSTAR, true, 52f, 115f, l1 to 39.6f, l5 to 34.8f),
        sat(27, GnssType.NAVSTAR, false, 9f, 295f, l1 to 21.3f, l5 to 0f),
        sat(7, GnssType.GALILEO, true, 41f, 56f, l1 to 36.9f, l5 to 33.0f),
        sat(26, GnssType.GALILEO, true, 23f, 50f, l1 to 33.1f, l5 to 28.4f),
        sat(31, GnssType.GALILEO, true, 71f, 63f, l1 to 42.8f, l5 to 37.5f),
        sat(33, GnssType.GALILEO, false, 12f, 221f, l1 to 24.6f, l5 to 0f),
        sat(74, GnssType.GLONASS, true, 56f, 289f, 1602.5625 to 35.7f),
        sat(83, GnssType.GLONASS, true, 61f, 33f, 1605.375 to 37.3f),
        sat(9, GnssType.BEIDOU, true, 43f, 65f, b1 to 34.2f),
        sat(25, GnssType.BEIDOU, true, 41f, 235f, b1 to 36.0f, l1 to 35.4f, l5 to 31.2f),
        sat(34, GnssType.BEIDOU, true, 83f, 16f, b1 to 40.5f, l1 to 39.9f, l5 to 36.6f)
    ).flatten()

    private val metadata = SatelliteMetadata(
        numSignalsInView = 23, numSignalsUsed = 20, numSignalsTotal = 25,
        numSatsInView = 14, numSatsUsed = 12, numSatsTotal = 14
    )

    /** Made up, in the middle of the Atlantic */
    private val location = Location("sample").apply {
        latitude = 30.0
        longitude = -40.0
        time = System.currentTimeMillis()
        altitude = 61.2
        speed = 0.1f
        accuracy = 3.2f
        verticalAccuracyMeters = 4.1f
        speedAccuracyMetersPerSecond = 0.2f
    }

    private val marks = mapOf(7 to OsnmaMark.AUTHENTICATED, 31 to OsnmaMark.AUTHENTICATED)

    /** Ten minutes of slowly changing signals */
    private val history: Cn0History by lazy {
        var now = 0L
        Cn0History(clockMillis = { now }).also { history ->
            for (s in 0..600 step 2) {
                now = s * 1000L
                history.add(statuses.filter { it.cn0DbHz > 0 }.map {
                    it.copy(cn0DbHz = it.cn0DbHz - 3 + 3 * sin((s + 40 * it.svid) / 60.0).toFloat())
                })
            }
        }
    }

    @Composable
    private fun BySatellite(state: GroupedListState) = BoxWithConstraints {
        val width = maxWidth
        val version = remember { mutableStateOf(0L) }
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item { Fix() }
            groupedStatusItems(
                groupSatellites(statuses, true), true, marks, history, state,
                version, width
            )
        }
    }

    @Composable
    private fun Fix() = LocationCard(
        location, "4 sec", 14.3, DilutionOfPrecision(0.9, 0.5, 0.7), metadata, FixState.Acquired
    )

    @Test
    fun bySatellite() = Shots.compose("pr890-1-by-satellite-layout") { BySatellite(GroupedListState()) }

    @Test
    fun details() = Shots.compose("pr890-2-signal-details-with-chart") {
        BySatellite(GroupedListState(satellitesWithDetails = listOf("NAVSTAR_18")))
    }

    @Test
    fun sortDialog() = Shots.activity("pr890-3-sort-dialog", HelpActivity::class.java) {
        StatusSortDialog().show(it.supportFragmentManager, "sort")
    }

    @Test
    fun bySignal() = Shots.compose("pr890-4-by-signal-layout-unchanged") {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            Fix()
            GnssStatusCard(statuses, marks)
        }
    }
}
