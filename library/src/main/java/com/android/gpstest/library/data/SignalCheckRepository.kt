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

import android.location.GnssMeasurement
import android.location.GnssMeasurementsEvent
import android.location.GnssNavigationMessage
import android.location.GnssStatus
import android.location.Location
import android.os.SystemClock
import com.android.gpstest.library.egnos.SbasUsageState
import com.android.gpstest.library.egnos.SbasUsageTracker
import com.android.gpstest.library.model.GnssType
import com.android.gpstest.library.model.SatelliteStatus
import com.android.gpstest.library.orbit.BeidouOrbitReader
import com.android.gpstest.library.orbit.GalileoOrbitReader
import com.android.gpstest.library.orbit.GpsOrbitReader
import com.android.gpstest.library.orbit.OrbitCheckState
import com.android.gpstest.library.orbit.OrbitMonitor
import com.android.gpstest.library.orbit.PhonePosition
import com.android.gpstest.library.orbit.PositionCheck
import com.android.gpstest.library.orbit.PositionCheckState
import com.android.gpstest.library.orbit.Range
import com.android.gpstest.library.orbit.ReceivedOrbit
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Checks what the satellites send beyond OSNMA. Calculations run on a thread of their own:
 *
 * - whether the orbit data of Galileo, GPS and BeiDou satellites continues smoothly (see
 *   [OrbitMonitor]),
 * - whether the phone's position matches one calculated only from satellites with authenticated
 *   data (see [PositionCheck]).
 */
@Singleton
class SignalCheckRepository @Inject constructor(private val osnmaRepository: OsnmaRepository) {

    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "SignalCheck") }

    private val _orbits = MutableStateFlow(OrbitCheckState())
    val orbits: StateFlow<OrbitCheckState> = _orbits

    private val _position = MutableStateFlow(PositionCheckState())
    val position: StateFlow<PositionCheckState> = _position

    private val _location = MutableStateFlow<Location?>(null)

    /** The phone's latest position */
    val location: StateFlow<Location?> = _location

    private val _sbasSatellites = MutableStateFlow<List<SatelliteStatus>>(emptyList())

    /** The signals of all SBAS satellites the phone receives */
    val sbasSatellites: StateFlow<List<SatelliteStatus>> = _sbasSatellites

    // Only used from the thread that delivers the satellites
    private val sbasUsageTracker = SbasUsageTracker()
    private val _sbasUsage = MutableStateFlow(SbasUsageState())

    /** How much of the last 30 minutes the position used SBAS */
    val sbasUsage: StateFlow<SbasUsageState> = _sbasUsage

    private var lastPositionCheckMillis = 0L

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

    fun onLocation(location: Location) {
        _location.value = location
    }

    fun onSatellites(satellites: List<SatelliteStatus>) {
        val sbas = satellites.filter { it.gnssType == GnssType.SBAS }
        _sbasSatellites.value = sbas
        sbasUsageTracker.add(
            SystemClock.elapsedRealtime(),
            hasFix = satellites.any { it.usedInFix },
            received = sbas.isNotEmpty(),
            used = sbas.any { it.usedInFix }
        )
        _sbasUsage.value = sbasUsageTracker.state
    }

    /** Called for every set of raw measurements, usually once a second */
    fun onMeasurements(event: GnssMeasurementsEvent) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastPositionCheckMillis < POSITION_INTERVAL_MILLIS) return
        lastPositionCheckMillis = now
        val authenticated = osnmaRepository.authenticatedCed
        if (authenticated.isEmpty()) {
            _position.value = PositionCheckState()
            return
        }
        // Read here: Android may reuse the event's objects after the callback
        val ranges = ranges(event, authenticated)
        // Only a position from the same moment can be compared
        val phone = _location.value?.takeIf {
            abs(it.elapsedRealtimeNanos / 1_000_000 - now) < MAX_LOCATION_AGE_MILLIS &&
                it.hasAccuracy()
        }?.let {
            PhonePosition(
                latitude = it.latitude,
                longitude = it.longitude,
                height = if (it.hasAltitude()) it.altitude else null,
                accuracy = it.accuracy.toDouble()
            )
        }
        executor.execute { _position.value = PositionCheck.check(ranges, phone) }
    }

    /** Distances to the Galileo satellites in [authenticated], from their E1 signals */
    private fun ranges(
        event: GnssMeasurementsEvent,
        authenticated: Map<Int, ByteArray>
    ): List<Range> {
        val clock = event.clock
        if (!clock.hasFullBiasNanos()) return emptyList()
        val bias = if (clock.hasBiasNanos()) clock.biasNanos else 0.0
        // GPS and Galileo weeks start at the same moment (up to some nanoseconds, which end up in
        // the clock error that's calculated as well)
        val receivedNanos = Math.floorMod(clock.timeNanos - clock.fullBiasNanos, WEEK_NANOS)
        val tow = receivedNanos / 1e9
        return event.measurements.mapNotNull { m ->
            if (m.constellationType != GnssStatus.CONSTELLATION_GALILEO) return@mapNotNull null
            if (m.hasCarrierFrequencyHz() && abs(m.carrierFrequencyHz - E1_HZ) > 1e6) {
                return@mapNotNull null
            }
            if (m.cn0DbHz < MIN_CN0 || m.receivedSvTimeUncertaintyNanos > MAX_UNCERTAINTY_NANOS) {
                return@mapNotNull null
            }
            val orbit = authenticated[m.svid]
                ?.let { GalileoOrbitReader.fromCed(m.svid, it) }
                ?.takeIf { abs(it.age(tow)) < OrbitMonitor.MAX_AGE_SECONDS }
                ?: return@mapNotNull null
            // How much of the time of sending the receiver has read from the signal so far
            val period = when {
                m.state and GnssMeasurement.STATE_TOW_DECODED != 0 ||
                    m.state and GnssMeasurement.STATE_TOW_KNOWN != 0 -> WEEK_NANOS
                m.state and GnssMeasurement.STATE_GAL_E1B_PAGE_SYNC != 0 -> 2_000_000_000L
                m.state and GnssMeasurement.STATE_GAL_E1C_2ND_CODE_LOCK != 0 -> 100_000_000L
                else -> return@mapNotNull null
            }
            val (sent, meters) = PositionCheck.range(
                receivedNanos,
                m.timeOffsetNanos - bias,
                Math.floorMod(m.receivedSvTimeNanos, period),
                period
            ) ?: return@mapNotNull null
            Range(orbit, sent, meters)
        }.distinctBy { it.orbit.svid }
    }

    private fun onOrbit(received: ReceivedOrbit?) {
        monitor.add(received ?: return)
        _orbits.value = monitor.state()
    }

    private companion object {
        const val POSITION_INTERVAL_MILLIS = 2_000L
        const val MAX_LOCATION_AGE_MILLIS = 3_000L
        const val WEEK_NANOS = 604_800_000_000_000L
        const val E1_HZ = 1_575_420_000.0

        /** Weaker signals are measured too inaccurately */
        const val MIN_CN0 = 20.0

        /** 150 m */
        const val MAX_UNCERTAINTY_NANOS = 500L
    }
}
