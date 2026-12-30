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
package com.android.gpstest.library.signalcheck

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Whether GNSS and another source fit together */
enum class CrossCheckResult {
    /** Not enough data yet, or a difference that hasn't lasted long enough to count */
    WAITING,

    /** The other source has nothing to say, e.g. without a network */
    UNAVAILABLE,
    MATCHES,
    DIFFERS
}

/** GNSS position and the one from Wi-Fi and cell towers */
data class CrossPosition(
    val result: CrossCheckResult = CrossCheckResult.WAITING,
    val distanceMeters: Double? = null,
    val gnssAccuracyMeters: Double? = null,
    val networkAccuracyMeters: Double? = null
)

/** How much the phone is shaken */
enum class Motion { STILL, SLIGHT, MOVING }

/** GNSS speed and the motion sensors */
data class CrossMovement(
    val result: CrossCheckResult = CrossCheckResult.WAITING,
    val speedMps: Double? = null,
    val motion: Motion? = null,
    /** How much the acceleration varies within a second in m/s² (standard deviation) */
    val shake: Double? = null
)

/** Change of the height according to GNSS and to the barometer */
data class CrossAltitude(
    val result: CrossCheckResult = CrossCheckResult.WAITING,
    val gnssChangeMeters: Double? = null,
    val barometerChangeMeters: Double? = null,
    /** Time between the two heights */
    val seconds: Int = 0
)

/** GNSS time and the time from the internet */
data class CrossTime(
    val result: CrossCheckResult = CrossCheckResult.WAITING,
    /** GNSS minus internet */
    val differenceMillis: Long? = null
)

/**
 * @property movement null if the phone has no motion sensor
 * @property altitude null if the phone has no barometer
 */
data class CrossCheckState(
    val position: CrossPosition = CrossPosition(),
    val movement: CrossMovement? = CrossMovement(),
    val altitude: CrossAltitude? = CrossAltitude(),
    val time: CrossTime = CrossTime()
) {
    private val results: List<CrossCheckResult>
        get() = listOfNotNull(position.result, movement?.result, altitude?.result, time.result)

    val fitting: Int get() = results.count { it == CrossCheckResult.MATCHES }
    val differing: Int get() = results.count { it == CrossCheckResult.DIFFERS }
    val unavailable: Int get() = results.count { it == CrossCheckResult.UNAVAILABLE }

    /** One difference can have a harmless reason. Two at the same time hardly do */
    val problem: Boolean get() = differing >= MIN_PROBLEM

    companion object {
        const val MIN_PROBLEM = 2
    }
}

/** A position from GNSS. [elapsedMillis] is the time since the phone started */
data class GnssFix(
    val elapsedMillis: Long,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double? = null,
    val speedMps: Double? = null,
    val speedAccuracyMps: Double? = null,
    val altitudeMeters: Double? = null,
    val verticalAccuracyMeters: Double? = null
)

/**
 * Compares GNSS with what the phone knows without satellites. Forged signals change what GNSS
 * says, but not the Wi-Fi networks around, the motion sensors, the air pressure or the time on
 * the internet.
 *
 * All limits are far beyond the usual errors, and a difference has to last, as this must not
 * raise false alarms:
 *
 * - **Position**: further away than three times both accuracies and at least 500 m, in three
 *   comparisons in a row over 40 s. Wi-Fi networks can be in the wrong place on the map, e.g.
 *   after moving house, or drive along in a train.
 * - **Movement**: only one direction can be a contradiction: GNSS clearly moves for 40 s while
 *   the phone lies perfectly still. The other way round (GNSS stands, the phone is shaken) is
 *   what happens when someone holds it.
 * - **Altitude**: only its change within 5 minutes, as the weather changes the air pressure. Not
 *   at the speed of a plane, whose cabin has a pressure of its own.
 * - **Time**: 5 s apart. Android asks the internet for the time only about once a day and
 *   counts on by itself in between.
 *
 * Not thread safe.
 */
class CrossCheck(private val hasMotionSensor: Boolean, private val hasBarometer: Boolean) {

    /** Counts a difference only once it has lasted */
    private class Lasting(
        private val millis: Long, private val maxGapMillis: Long, private val minCount: Int
    ) {
        private var since: Long? = null
        private var last = 0L
        private var count = 0

        /** @return whether it differs for long enough now */
        fun add(differs: Boolean, now: Long): Boolean {
            // After a break nothing is known about the time in between
            if (!differs || now - last > maxGapMillis) since = null
            last = now
            if (!differs) return false
            val start = since ?: now.also {
                since = it
                count = 0
            }
            count++
            return count >= minCount && now - start >= millis
        }
    }

    private class Timed(val elapsedMillis: Long, val value: Double)

    private var startedMillis: Long? = null

    /** The last [ALTITUDE_WINDOW_MILLIS] and a little more */
    private val fixes = ArrayDeque<GnssFix>()

    private val positionLasting = Lasting(40_000, 90_000, 3)
    private var position = CrossPosition()
    private var positionMillis: Long? = null
    private var lastNetworkMillis: Long? = null

    private val shakes = ArrayDeque<Timed>()
    private var second = -1L
    private var count = 0
    private var sum = 0.0
    private var sumOfSquares = 0.0

    private val barometer = ArrayDeque<Timed>()
    private val altitudeLasting = Lasting(30_000, 10_000, 5)

    private val timeLasting = Lasting(30_000, 30_000, 5)
    private var time = CrossTime()
    private var timeMillis: Long? = null

    /** @param minusInternetMillis time of the fix minus the time from the internet, if known */
    fun onFix(fix: GnssFix, minusInternetMillis: Long?) {
        val last = fixes.lastOrNull()
        if (last != null && fix.elapsedMillis <= last.elapsedMillis) return
        fixes += fix
        while (fix.elapsedMillis - fixes.first().elapsedMillis > ALTITUDE_WINDOW_MILLIS) {
            fixes.removeFirst()
        }
        timeMillis = fix.elapsedMillis
        time = if (minusInternetMillis == null) {
            CrossTime(CrossCheckResult.UNAVAILABLE)
        } else {
            val differs = abs(minusInternetMillis) > MAX_TIME_DIFFERENCE_MILLIS
            CrossTime(
                result(differs, timeLasting.add(differs, fix.elapsedMillis)), minusInternetMillis
            )
        }
    }

    /** A position from Wi-Fi and cell towers, compared with the fix from the same moment */
    fun onNetworkPosition(
        elapsedMillis: Long, latitude: Double, longitude: Double, accuracyMeters: Double
    ) {
        // Android repeats the last one if nothing changed
        if (elapsedMillis <= (lastNetworkMillis ?: Long.MIN_VALUE)) return
        val fix = fixes.minByOrNull { abs(it.elapsedMillis - elapsedMillis) } ?: return
        if (abs(fix.elapsedMillis - elapsedMillis) > MAX_FIX_DISTANCE_MILLIS) return
        val accuracy = fix.accuracyMeters ?: return
        lastNetworkMillis = elapsedMillis
        val distance = distanceMeters(fix.latitude, fix.longitude, latitude, longitude)
        // The scan for networks takes some seconds, so in a car the position is a bit behind
        val limit = max(MIN_DISTANCE_METERS, 3 * (accuracy + accuracyMeters)) +
            (fix.speedMps ?: 0.0) * NETWORK_DELAY_SECONDS
        val differs = distance > limit
        positionMillis = elapsedMillis
        position = CrossPosition(
            result(differs, positionLasting.add(differs, elapsedMillis)),
            distance, accuracy, accuracyMeters
        )
    }

    /** @param magnitude length of the acceleration vector in m/s², incl. gravity */
    fun onAcceleration(elapsedMillis: Long, magnitude: Double) {
        val s = elapsedMillis / 1000
        if (s != second) {
            if (count >= MIN_SAMPLES_PER_SECOND) {
                val mean = sum / count
                shakes += Timed(second * 1000, sqrt(max(0.0, sumOfSquares / count - mean * mean)))
            }
            second = s
            count = 0
            sum = 0.0
            sumOfSquares = 0.0
            while (shakes.isNotEmpty() &&
                elapsedMillis - shakes.first().elapsedMillis > MOVEMENT_WINDOW_MILLIS
            ) {
                shakes.removeFirst()
            }
        }
        count++
        sum += magnitude
        sumOfSquares += magnitude * magnitude
    }

    fun onPressure(elapsedMillis: Long, hectopascals: Double) {
        val last = barometer.lastOrNull()
        if (last != null && elapsedMillis - last.elapsedMillis < 900) return
        barometer += Timed(elapsedMillis, pressureAltitude(hectopascals))
        while (elapsedMillis - barometer.first().elapsedMillis > ALTITUDE_WINDOW_MILLIS) {
            barometer.removeFirst()
        }
    }

    /** To be called about once a second */
    fun state(elapsedMillis: Long): CrossCheckState {
        val started = startedMillis ?: elapsedMillis.also { startedMillis = it }
        val sinceNetwork = elapsedMillis - (positionMillis ?: started)
        return CrossCheckState(
            position = when {
                positionMillis != null && sinceNetwork <= POSITION_VALID_MILLIS -> position
                sinceNetwork > NO_NETWORK_MILLIS && hasFix(elapsedMillis) ->
                    CrossPosition(CrossCheckResult.UNAVAILABLE)
                else -> CrossPosition()
            },
            movement = if (hasMotionSensor) movement(elapsedMillis) else null,
            altitude = if (hasBarometer) altitude(elapsedMillis) else null,
            time = if (hasFix(elapsedMillis)) time else CrossTime()
        )
    }

    private fun hasFix(now: Long) =
        fixes.isNotEmpty() && now - fixes.last().elapsedMillis <= MAX_FIX_AGE_MILLIS

    private fun movement(now: Long): CrossMovement {
        val from = now - MOVEMENT_WINDOW_MILLIS
        val shaken = shakes.filter { it.elapsedMillis >= from }
        val moved = fixes.filter { it.elapsedMillis >= from && it.speedMps != null }
        val latest = shaken.filter { now - it.elapsedMillis <= 5_000 }.map { it.value }
        if (latest.isEmpty() || moved.isEmpty() || !hasFix(now)) return CrossMovement()
        val shake = median(latest)
        val state = CrossMovement(
            speedMps = moved.last().speedMps,
            motion = when {
                shake < STILL_SHAKE -> Motion.STILL
                shake < MOVING_SHAKE -> Motion.SLIGHT
                else -> Motion.MOVING
            },
            shake = shake
        )
        // All of the time has to be covered by both
        if (shaken.size < MIN_MOVEMENT_SECONDS ||
            moved.last().elapsedMillis - moved.first().elapsedMillis < MIN_MOVEMENT_SECONDS * 1000
        ) {
            return state
        }
        val fast = moved.count {
            it.speedMps!! - 2 * (it.speedAccuracyMps ?: 0.5) >= CLEARLY_MOVING_MPS
        }
        val differs = fast >= moved.size * 0.9 && shaken.all { it.value < STILL_SHAKE }
        return state.copy(
            result = if (differs) CrossCheckResult.DIFFERS else CrossCheckResult.MATCHES
        )
    }

    private fun altitude(now: Long): CrossAltitude {
        val measured = fixes.filter {
            it.altitudeMeters != null && it.verticalAccuracyMeters != null &&
                it.verticalAccuracyMeters <= MAX_VERTICAL_ACCURACY_METERS
        }
        if (!hasFix(now) || measured.isEmpty() || barometer.isEmpty()) return CrossAltitude()
        if (fixes.any { (it.speedMps ?: 0.0) > PLANE_MPS }) return CrossAltitude()
        // Both have to cover the time that's compared
        val start = max(measured.first().elapsedMillis, barometer.first().elapsedMillis)
        val end = min(measured.last().elapsedMillis, barometer.last().elapsedMillis)
        if (end - start < MIN_ALTITUDE_MILLIS || now - end > MAX_FIX_AGE_MILLIS) {
            return CrossAltitude()
        }
        // The median of 20 s at both ends: a single height from GNSS is noisy
        fun near(t: Long, early: Boolean) =
            if (early) t in start..start + AVERAGE_MILLIS else t in end - AVERAGE_MILLIS..end
        val first = measured.filter { near(it.elapsedMillis, true) }
        val last = measured.filter { near(it.elapsedMillis, false) }
        val airFirst = barometer.filter { near(it.elapsedMillis, true) }.map { it.value }
        val airLast = barometer.filter { near(it.elapsedMillis, false) }.map { it.value }
        if (first.isEmpty() || last.isEmpty() || airFirst.isEmpty() || airLast.isEmpty()) {
            return CrossAltitude()
        }
        val gnss = median(last.map { it.altitudeMeters!! }) - median(first.map { it.altitudeMeters!! })
        val air = median(airLast) - median(airFirst)
        val accuracy = max(
            median(first.map { it.verticalAccuracyMeters!! }),
            median(last.map { it.verticalAccuracyMeters!! })
        )
        // On warm or cold days a height from the pressure is up to a tenth off
        val limit = max(MIN_HEIGHT_METERS, 4 * accuracy) + 0.1 * abs(air)
        val differs = abs(gnss - air) > limit
        return CrossAltitude(
            result(differs, altitudeLasting.add(differs, now)),
            gnss, air, ((end - start) / 1000).toInt()
        )
    }

    private fun result(differs: Boolean, longEnough: Boolean) = when {
        !differs -> CrossCheckResult.MATCHES
        longEnough -> CrossCheckResult.DIFFERS
        else -> CrossCheckResult.WAITING
    }

    companion object {
        const val MIN_DISTANCE_METERS = 500.0
        const val MAX_TIME_DIFFERENCE_MILLIS = 5_000L
        const val MIN_HEIGHT_METERS = 50.0

        /** Lying on a table, a phone measures about 0.01 to 0.03 m/s²; in a hand it's more */
        const val STILL_SHAKE = 0.05
        private const val MOVING_SHAKE = 0.5

        /** GNSS noise doesn't reach that while standing: 11 km/h */
        const val CLEARLY_MOVING_MPS = 3.0

        private const val NETWORK_DELAY_SECONDS = 10.0
        private const val MAX_FIX_DISTANCE_MILLIS = 5_000L
        private const val MAX_FIX_AGE_MILLIS = 10_000L
        private const val POSITION_VALID_MILLIS = 120_000L
        private const val NO_NETWORK_MILLIS = 60_000L
        private const val MOVEMENT_WINDOW_MILLIS = 42_000L
        private const val MIN_MOVEMENT_SECONDS = 35
        private const val MIN_SAMPLES_PER_SECOND = 10
        private const val ALTITUDE_WINDOW_MILLIS = 300_000L
        private const val MIN_ALTITUDE_MILLIS = 120_000L
        private const val AVERAGE_MILLIS = 20_000L
        private const val MAX_VERTICAL_ACCURACY_METERS = 30.0

        /** 324 km/h: faster than most trains */
        private const val PLANE_MPS = 90.0
        private const val EARTH_RADIUS_METERS = 6_371_000.0

        /** Height in the standard atmosphere, as SensorManager.getAltitude() */
        internal fun pressureAltitude(hectopascals: Double): Double =
            44_330.0 * (1.0 - (hectopascals / 1013.25).pow(1.0 / 5.255))

        internal fun distanceMeters(
            lat1: Double, lon1: Double, lat2: Double, lon2: Double
        ): Double {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
            return 2 * EARTH_RADIUS_METERS * asin(sqrt(min(1.0, a)))
        }

        private fun median(values: List<Double>): Double = values.sorted()[values.size / 2]
    }
}
