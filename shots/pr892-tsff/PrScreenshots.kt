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
import androidx.compose.runtime.Composable
import androidx.test.internal.runner.junit4.AndroidJUnit4ClassRunner
import com.android.gpstest.library.data.FixState
import com.android.gpstest.library.model.DilutionOfPrecision
import com.android.gpstest.library.model.GnssType
import com.android.gpstest.library.model.SatelliteMetadata
import com.android.gpstest.library.model.SatelliteStatus
import com.android.gpstest.ui.status.LocationCard
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4ClassRunner::class)
class PrScreenshots {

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

    @Test
    fun after() = Shots.compose("pr892-2-after-ttff-and-tsff") {
        LocationCard(
            location, "2s", 14.3, DilutionOfPrecision(0.9, 0.5, 0.7), metadata, FixState.Acquired,
            firstFixElapsedMillis = SystemClock.elapsedRealtime() - 822_000
        )
    }

    /** The longest usual text has to fit without scrolling */
    @Test
    fun afterLong() = Shots.compose("pr892-3-after-more-than-an-hour") {
        LocationCard(
            location, "12s", 14.3, DilutionOfPrecision(0.9, 0.5, 0.7), metadata, FixState.Acquired,
            firstFixElapsedMillis = SystemClock.elapsedRealtime() - 5_025_000
        )
    }
}
