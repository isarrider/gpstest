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
import android.location.LocationManager
import androidx.test.internal.runner.junit4.AndroidJUnit4ClassRunner
import androidx.test.platform.app.InstrumentationRegistry
import com.android.gpstest.io.GpxFixContext
import com.android.gpstest.io.GpxTrackRecorder
import com.android.gpstest.io.GpxTrackStatsAccumulator
import com.android.gpstest.library.model.DilutionOfPrecision
import com.android.gpstest.library.model.GnssType
import com.android.gpstest.library.model.SatelliteStatus
import com.android.gpstest.ui.HelpActivity
import com.android.gpstest.ui.MainActivity
import com.android.gpstest.ui.track.TrackCardsDialog
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

@RunWith(AndroidJUnit4ClassRunner::class)
class PrScreenshots {

    /** Kept, as 2,400 points with new lists each are too much for the emulator */
    private val satellites = HashMap<Int, List<SatelliteStatus>>()

    private fun satellites(count: Int) = satellites.getOrPut(count) { (1..count).flatMap { i ->
        val type = listOf(GnssType.NAVSTAR, GnssType.GALILEO, GnssType.BEIDOU)[i % 3]
        listOf(1575.42, 1176.45).map { mhz ->
            SatelliteStatus(i, type, 30f + i % 12, true, true, true, 20f + 2 * i, 14f * i).apply {
                hasCarrierFrequency = true
                carrierFrequencyHz = mhz * 1e6
            }
        }
    } }

    /** A made-up ride of 40 minutes, in the middle of the Atlantic */
    @Before
    fun track() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        for (p in listOf("ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "POST_NOTIFICATIONS")) {
            Shots.shell("pm grant ${app.packageName} android.permission.$p")
        }
        Application.prefs.edit().putInt("whatsNewVer", Int.MAX_VALUE).commit()
        if (File(app.filesDir, "gpx_last_track.json").exists()) return
        val start = 1_798_000_000_000
        val track = GpxTrackStatsAccumulator(
            "Download/GPSTest/gpstest_track_example.gpx", "gpstest_track_example.gpx", null, start
        )
        var lat = 30.0
        var lon = -40.0
        for (s in 0..2400) {
            val metersPerSecond = when {
                s in 900..1020 -> 0.0
                else -> 5.5 + 2.0 * sin(s / 140.0) + 0.6 * sin(s / 11.0)
            }
            val bearing = Math.toRadians(70 + 40 * sin(s / 300.0))
            lat += metersPerSecond * cos(bearing) / 111_320
            lon += metersPerSecond * sin(bearing) / (111_320 * cos(Math.toRadians(lat)))
            val location = Location(LocationManager.GPS_PROVIDER).apply {
                latitude = lat
                longitude = lon
                time = start + s * 1_000L
                altitude = 60 + 35 * sin(s / 420.0) + 8 * sin(s / 97.0)
                speed = metersPerSecond.toFloat()
                this.bearing = Math.toDegrees(bearing).toFloat()
                accuracy = 3.4f
                verticalAccuracyMeters = 4.0f
            }
            track.add(
                location,
                GpxFixContext.EMPTY.copy(
                    satellites = satellites(19 + (4 * sin(s / 75.0)).toInt()),
                    dop = DilutionOfPrecision(1.1, 0.6, 0.9),
                    batteryPercent = 84 - s / 480,
                    batteryCharging = false
                ),
                s == 0
            )
        }
        File(app.filesDir, "gpx_last_track.json").writeText(track.snapshot().toJson().toString())
        GpxTrackRecorder.loadLastTrack(app)
    }

    private fun screen(name: String, swipes: Int) =
        Shots.activity(name, MainActivity::class.java, swipes) { it.onNavigationDrawerItemSelected(11) }

    @Test
    fun overview() = screen("gpx-track-1-overview", 0)

    @Test
    fun charts() = screen("gpx-track-2-charts", 1)

    @Test
    fun moreCharts() = screen("gpx-track-3-more-charts", 3)

    @Test
    fun cards() = Shots.activity("gpx-track-4-arrange-cards", HelpActivity::class.java) {
        TrackCardsDialog().show(it.supportFragmentManager, "cards")
    }
}
