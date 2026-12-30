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
import com.android.gpstest.library.orbit.OrbitData
import com.android.gpstest.library.orbit.OrbitMonitor
import com.android.gpstest.library.orbit.OrbitSystem
import com.android.gpstest.library.orbit.PhonePosition
import com.android.gpstest.library.orbit.PositionCheck
import com.android.gpstest.library.orbit.PositionCheckState
import com.android.gpstest.library.orbit.Range
import com.android.gpstest.library.orbit.ReceivedOrbit
import com.android.gpstest.library.orbit.SystemPositions
import com.android.gpstest.library.orbit.SystemPositionsState
import com.android.gpstest.library.signalcheck.SignalStrengthCheck
import com.android.gpstest.library.signalcheck.SignalStrengthState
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
 *   data (see [PositionCheck]),
 * - whether positions from GPS alone and BeiDou alone match that one (see [SystemPositions]),
 * - whether the strength of the signals is plausible (see [SignalStrengthCheck]).
 */
@Singleton
class SignalCheckRepository @Inject constructor(private val osnmaRepository: OsnmaRepository) {

    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "SignalCheck") }

    private val _orbits = MutableStateFlow(OrbitCheckState())
    val orbits: StateFlow<OrbitCheckState> = _orbits

    private val _position = MutableStateFlow(PositionCheckState())
    val position: StateFlow<PositionCheckState> = _position

    private val _systems = MutableStateFlow(SystemPositionsState())

    /** Positions from GPS alone and BeiDou alone */
    val systems: StateFlow<SystemPositionsState> = _systems

    private val _strength = MutableStateFlow(SignalStrengthState())
    val strength: StateFlow<SignalStrengthState> = _strength

    // Only used from the thread that delivers the measurements
    private val strengthCheck = SignalStrengthCheck()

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
    private val systemPositions = SystemPositions()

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
        // Read here: Android may reuse the event's objects after the callback
        _strength.value = strengthCheck.add(gain(event), strengths(event), now)
        val receivedNanos = receivedNanos(event) ?: return
        val tow = receivedNanos / 1e9
        val authenticated = osnmaRepository.authenticatedCed
        val measured = SIGNALS.mapValues { (_, signal) -> measured(event, receivedNanos, signal) }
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
        executor.execute {
            fun ranges(system: OrbitSystem, orbit: (Int) -> OrbitData?) =
                measured[system].orEmpty().mapNotNull { m ->
                    orbit(m.svid)?.let { Range(it, m.sentTow, m.meters) }
                }
            // Galileo only with the data OSNMA verified, not with what was received last
            val galileo = ranges(OrbitSystem.GALILEO) { svid ->
                authenticated[svid]
                    ?.let { GalileoOrbitReader.fromCed(svid, it) }
                    ?.takeIf { abs(it.age(tow)) < OrbitMonitor.MAX_AGE_SECONDS }
            }
            _position.value = if (authenticated.isEmpty()) {
                PositionCheckState()
            } else {
                PositionCheck.check(galileo, phone)
            }
            _systems.value = systemPositions.check(
                galileo,
                SystemPositions.SYSTEMS.associateWith { system ->
                    ranges(system) { svid -> monitor.orbit(system, svid, tow) }
                },
                phone,
                now
            )
        }
    }

    /** The receiver's gain on the frequency of GPS L1 and Galileo E1, or null if not given */
    @Suppress("DEPRECATION") // Some phones only fill the older field in the measurements
    private fun gain(event: GnssMeasurementsEvent): Double? =
        event.gnssAutomaticGainControls
            .firstOrNull { abs(it.carrierFrequencyHz - L1_HZ) < 1e6 }?.levelDb
            ?: event.measurements.firstOrNull {
                it.hasAutomaticGainControlLevelDb() && isOnL1(it)
            }?.automaticGainControlLevelDb

    /** C/N0 of every GPS and Galileo satellite on the L1 and E1 frequency */
    private fun strengths(event: GnssMeasurementsEvent): Collection<Double> =
        event.measurements.filter { isOnL1(it) }
            .associate { (it.constellationType to it.svid) to it.cn0DbHz }
            .values

    private fun isOnL1(m: GnssMeasurement): Boolean =
        (m.constellationType == GnssStatus.CONSTELLATION_GPS ||
            m.constellationType == GnssStatus.CONSTELLATION_GALILEO) &&
            (!m.hasCarrierFrequencyHz() || abs(m.carrierFrequencyHz - L1_HZ) < 1e6)

    /**
     * Time of the week of the measurement on the receiver's clock, or null. GPS and Galileo weeks
     * start at the same moment (up to some nanoseconds, which end up in the clock error that's
     * calculated as well)
     */
    private fun receivedNanos(event: GnssMeasurementsEvent): Long? {
        val clock = event.clock
        if (!clock.hasFullBiasNanos()) return null
        return Math.floorMod(clock.timeNanos - clock.fullBiasNanos, WEEK_NANOS)
    }

    /** What's needed to measure distances with the signals of a system */
    private class Signal(
        val constellation: Int,
        val frequencyHz: Double,
        /** How far the system's time is behind GPS time */
        val behindGpsNanos: Long = 0L,
        val maxTravelNanos: Double? = null
    )

    /** Distance to a satellite, without its orbit */
    private class Measured(val svid: Int, val sentTow: Double, val meters: Double)

    private fun measured(
        event: GnssMeasurementsEvent,
        receivedNanos: Long,
        signal: Signal
    ): List<Measured> {
        val clock = event.clock
        val bias = if (clock.hasBiasNanos()) clock.biasNanos else 0.0
        val received = Math.floorMod(receivedNanos - signal.behindGpsNanos, WEEK_NANOS)
        return event.measurements.mapNotNull { m ->
            if (m.constellationType != signal.constellation) return@mapNotNull null
            if (m.hasCarrierFrequencyHz() && abs(m.carrierFrequencyHz - signal.frequencyHz) > 1e6) {
                return@mapNotNull null
            }
            if (m.cn0DbHz < MIN_CN0 || m.receivedSvTimeUncertaintyNanos > MAX_UNCERTAINTY_NANOS) {
                return@mapNotNull null
            }
            // How much of the time of sending the receiver has read from the signal so far
            val period = when {
                m.state and GnssMeasurement.STATE_TOW_DECODED != 0 ||
                    m.state and GnssMeasurement.STATE_TOW_KNOWN != 0 -> WEEK_NANOS
                signal.constellation != GnssStatus.CONSTELLATION_GALILEO -> return@mapNotNull null
                m.state and GnssMeasurement.STATE_GAL_E1B_PAGE_SYNC != 0 -> 2_000_000_000L
                m.state and GnssMeasurement.STATE_GAL_E1C_2ND_CODE_LOCK != 0 -> 100_000_000L
                else -> return@mapNotNull null
            }
            val fraction = m.timeOffsetNanos - bias
            val sentNanos = Math.floorMod(m.receivedSvTimeNanos, period)
            val (sent, meters) = if (signal.maxTravelNanos == null) {
                PositionCheck.range(received, fraction, sentNanos, period)
            } else {
                PositionCheck.range(received, fraction, sentNanos, period, signal.maxTravelNanos)
            } ?: return@mapNotNull null
            Measured(m.svid, sent, meters)
        }.distinctBy { it.svid }
    }

    private fun onOrbit(received: ReceivedOrbit?) {
        monitor.add(received ?: return)
        _orbits.value = monitor.state()
    }

    private companion object {
        const val POSITION_INTERVAL_MILLIS = 2_000L
        const val MAX_LOCATION_AGE_MILLIS = 3_000L
        const val WEEK_NANOS = 604_800_000_000_000L

        /** GPS L1 and Galileo E1 */
        const val L1_HZ = 1_575_420_000.0

        // BeiDou B1I: the only signal its orbit data gives the delay for
        val SIGNALS = mapOf(
            OrbitSystem.GALILEO to Signal(GnssStatus.CONSTELLATION_GALILEO, L1_HZ),
            OrbitSystem.GPS to Signal(GnssStatus.CONSTELLATION_GPS, L1_HZ),
            OrbitSystem.BEIDOU to Signal(
                GnssStatus.CONSTELLATION_BEIDOU,
                1_561_098_000.0,
                behindGpsNanos = 14_000_000_000L,
                maxTravelNanos = PositionCheck.MAX_TRAVEL_BEIDOU_NANOS
            )
        )

        /** Weaker signals are measured too inaccurately */
        const val MIN_CN0 = 20.0

        /** 150 m */
        const val MAX_UNCERTAINTY_NANOS = 500L
    }
}
