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
package com.android.gpstest.library.data

import android.location.GnssNavigationMessage
import com.android.gpstest.library.orbit.BeidouOrbitReader
import com.android.gpstest.library.orbit.GalileoOrbitReader
import com.android.gpstest.library.orbit.GpsOrbitReader
import com.android.gpstest.library.orbit.OrbitCheckState
import com.android.gpstest.library.orbit.OrbitMonitor
import com.android.gpstest.library.orbit.ReceivedOrbit
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Checks what the satellites send beyond OSNMA: whether the orbit data of Galileo, GPS and BeiDou
 * satellites continues smoothly (see [OrbitMonitor]). Calculations run on a thread of their own.
 */
@Singleton
class SignalCheckRepository @Inject constructor(osnmaRepository: OsnmaRepository) {

    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "SignalCheck") }

    private val _orbits = MutableStateFlow(OrbitCheckState())
    val orbits: StateFlow<OrbitCheckState> = _orbits

    // Only accessed from the executor thread
    private val galileo = GalileoOrbitReader()
    private val gps = GpsOrbitReader()
    private val beidou = BeidouOrbitReader()
    private val monitor = OrbitMonitor()

    init {
        // Galileo pages come from OSNMA, which joins their halves, checks them and knows their time
        osnmaRepository.pageListener = OsnmaRepository.PageListener { svid, gst, page ->
            executor.execute { onOrbit(galileo.feed(svid, gst, page.word)) }
        }
    }

    /** Called for every navigation message received from the platform */
    fun onNavigationMessage(message: GnssNavigationMessage) {
        val type = message.type
        if (type != GnssNavigationMessage.TYPE_GPS_L1CA && type != GnssNavigationMessage.TYPE_BDS_D1) {
            return
        }
        val svid = message.svid
        val data = message.data ?: return
        executor.execute {
            onOrbit(
                if (type == GnssNavigationMessage.TYPE_GPS_L1CA) {
                    gps.feed(svid, data)
                } else {
                    beidou.feed(svid, data)
                }
            )
        }
    }

    private fun onOrbit(received: ReceivedOrbit?) {
        monitor.add(received ?: return)
        _orbits.value = monitor.state()
    }
}
