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
import android.os.SystemClock
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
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
import com.android.gpstest.library.util.SatelliteUtil.toSbasType
import com.android.gpstest.ui.status.GroupedListState
import com.android.gpstest.ui.status.LocationCard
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
            if (type == GnssType.SBAS) sbasType = svid.toSbasType()
        }
    }

    private val l1 = 1575.42
    private val l5 = 1176.45
        private val statuses = listOf(
        sat(121, GnssType.SBAS, true, 33f, 201f, l1 to 38.4f, l5 to 35.1f),
        sat(123, GnssType.SBAS, true, 31f, 156f, l1 to 39.0f),
        sat(134, GnssType.SBAS, false, 38f, 214f, l1 to 36.2f, l5 to 33.4f),
        sat(139, GnssType.SBAS, false, 24f, 122f, l1 to 34.8f, l5 to 32.0f),
        sat(145, GnssType.SBAS, false, 27f, 148f, l1 to 33.5f)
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
            groupedStatusItems(
                groupSatellites(statuses, false), false, marks, history, state,
                version, width
            )
        }
    }

    @Composable
    private fun Fix() = LocationCard(
        location, "4s", 14.3, DilutionOfPrecision(0.9, 0.5, 0.7), metadata, FixState.Acquired,
        SystemClock.elapsedRealtime() - 825_000L
    )

    @Test
    fun list() = Shots.compose("sbas-prn-1-before") {
        BySatellite(GroupedListState(satellitesWithDetails = listOf("SBAS_134")))
    }
}
