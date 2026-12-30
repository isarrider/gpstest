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
package com.android.gpstest.library.orbit

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** Conversions between Earth-fixed coordinates in meters and WGS84 latitude, longitude, height */
object Wgs84 {
    private const val A = 6_378_137.0
    private const val F = 1 / 298.257223563
    private const val E2 = F * (2 - F)

    fun toEcef(latitude: Double, longitude: Double, height: Double): DoubleArray {
        val lat = Math.toRadians(latitude)
        val lon = Math.toRadians(longitude)
        val n = A / sqrt(1 - E2 * sin(lat) * sin(lat))
        return doubleArrayOf(
            (n + height) * cos(lat) * cos(lon),
            (n + height) * cos(lat) * sin(lon),
            (n * (1 - E2) + height) * sin(lat)
        )
    }

    /** Latitude and longitude in degrees, height above the ellipsoid in meters */
    fun fromEcef(p: DoubleArray): DoubleArray {
        val r = sqrt(p[0] * p[0] + p[1] * p[1])
        var lat = atan2(p[2], r * (1 - E2))
        var height = 0.0
        for (k in 0 until 8) {
            val n = A / sqrt(1 - E2 * sin(lat) * sin(lat))
            height = r / cos(lat) - n
            lat = atan2(p[2], r * (1 - E2 * n / (n + height)))
        }
        return doubleArrayOf(Math.toDegrees(lat), Math.toDegrees(atan2(p[1], p[0])), height)
    }

    /** The vector [d] as east, north and up parts at the given place */
    fun toEnu(d: DoubleArray, latitude: Double, longitude: Double): DoubleArray {
        val lat = Math.toRadians(latitude)
        val lon = Math.toRadians(longitude)
        return doubleArrayOf(
            -sin(lon) * d[0] + cos(lon) * d[1],
            -sin(lat) * cos(lon) * d[0] - sin(lat) * sin(lon) * d[1] + cos(lat) * d[2],
            cos(lat) * cos(lon) * d[0] + cos(lat) * sin(lon) * d[1] + sin(lat) * d[2]
        )
    }
}

/**
 * Measured distance to a satellite
 *
 * @param sentTow time of the week at which the signal left, on the satellite's own clock
 * @param meters distance incl. the error of the receiver's clock, the same for all satellites
 */
class Range(val orbit: OrbitData, val sentTow: Double, val meters: Double)

class PositionSolution(
    /** Earth-fixed coordinates in meters */
    val ecef: DoubleArray,
    /** How much the arrangement of the satellites worsens the horizontal position */
    val hdop: Double,
    /** Typical disagreement of the ranges in meters; 0 with only four satellites */
    val residual: Double,
    val svids: List<Int>
)

/**
 * Calculates a position from measured distances, as a GNSS receiver does: the position and the
 * receiver's clock error are the four unknowns, so at least four satellites are needed.
 */
object PositionSolver {
    const val MIN_SATELLITES = 4

    private const val MAX_ITERATIONS = 20
    private const val MIN_ELEVATION = 5.0

    /** A range this far off all others is wrong, e.g. reflected or misread */
    private const val MAX_RESIDUAL_METERS = 150.0

    /** Null with too few satellites, or if they don't agree on a position */
    fun solve(ranges: List<Range>): PositionSolution? {
        var used = ranges.filter { it.orbit.healthy }
        while (used.size >= MIN_SATELLITES) {
            val (solution, residuals, elevations) = iterate(used) ?: return null
            val low = used.indices.filter { elevations[it] < MIN_ELEVATION }
            if (low.isNotEmpty()) {
                // Signals close to the horizon take a long, uncertain way through the air
                used = used.filterIndexed { i, _ -> i !in low }
                continue
            }
            val worst = residuals.indices.maxByOrNull { residuals[it] }!!
            if (residuals[worst] > MAX_RESIDUAL_METERS) {
                used = used.filterIndexed { i, _ -> i != worst }
                continue
            }
            return solution
        }
        return null
    }

    private class Iteration(
        val solution: PositionSolution,
        val residuals: List<Double>,
        val elevations: List<Double>
    ) {
        operator fun component1() = solution
        operator fun component2() = residuals
        operator fun component3() = elevations
    }

    private fun iterate(ranges: List<Range>): Iteration? {
        // Starts in the center of the Earth with an exact clock
        val x = DoubleArray(4)
        val residuals = DoubleArray(ranges.size)
        val elevations = DoubleArray(ranges.size) { 90.0 }
        var directions = emptyList<DoubleArray>()
        for (k in 0 until MAX_ITERATIONS) {
            val onEarth = k >= 4
            val place = if (onEarth) Wgs84.fromEcef(x) else null
            directions = ranges.mapIndexed { i, r ->
                // Time of sending in the system's time: the satellite's clock error taken off
                val clock = r.orbit.stateAt(r.sentTow).clockSeconds - r.orbit.groupDelay
                val sat = r.orbit.stateAt(r.sentTow - clock)
                // The Earth turns while the signal travels
                val travel = if (onEarth) {
                    distance(sat.x, sat.y, sat.z, x) / OrbitData.LIGHT_SPEED
                } else {
                    0.075
                }
                val angle = r.orbit.system.earthRate * travel
                val sx = sat.x * cos(angle) + sat.y * sin(angle)
                val sy = -sat.x * sin(angle) + sat.y * cos(angle)
                val d = distance(sx, sy, sat.z, x)
                val line = doubleArrayOf((x[0] - sx) / d, (x[1] - sy) / d, (x[2] - sat.z) / d, 1.0)
                var delay = 0.0
                if (place != null) {
                    val enu = Wgs84.toEnu(
                        doubleArrayOf(-line[0], -line[1], -line[2]), place[0], place[1]
                    )
                    elevations[i] = Math.toDegrees(asin(enu[2].coerceIn(-1.0, 1.0)))
                    delay = airDelay(elevations[i], place[2])
                }
                residuals[i] = r.meters + clock * OrbitData.LIGHT_SPEED - d - x[3] - delay
                line
            }
            val step = leastSquares(directions, residuals, elevations) ?: return null
            for (j in 0 until 4) x[j] += step[j]
            val moved = sqrt(step[0] * step[0] + step[1] * step[1] + step[2] * step[2])
            if (onEarth && moved < 0.01) break
            if (k == MAX_ITERATIONS - 1) return null
        }
        val place = Wgs84.fromEcef(x)
        val h = hdop(directions, place) ?: return null
        val redundant = ranges.size - 4
        val sum = residuals.sumOf { it * it }
        return Iteration(
            PositionSolution(
                ecef = x.copyOf(3),
                hdop = h,
                residual = if (redundant > 0) sqrt(sum / redundant) else 0.0,
                svids = ranges.map { it.orbit.svid }.sorted()
            ),
            residuals.map { kotlin.math.abs(it) },
            elevations.toList()
        )
    }

    private fun distance(x: Double, y: Double, z: Double, p: DoubleArray): Double {
        val dx = x - p[0]
        val dy = y - p[1]
        val dz = z - p[2]
        return sqrt(dx * dx + dy * dy + dz * dz)
    }

    /**
     * Extra way through the troposphere in meters (2.4 m straight up at sea level). The
     * ionosphere, 1 to 10 m, isn't modelled; it's part of the accuracy given.
     */
    private fun airDelay(elevation: Double, height: Double): Double {
        val s = sin(Math.toRadians(elevation.coerceAtLeast(MIN_ELEVATION)))
        return 2.47 * exp(-height.coerceIn(-500.0, 20_000.0) / 7_500) / (s + 0.0121)
    }

    private fun normal(lines: List<DoubleArray>, weight: (Int) -> Double): Array<DoubleArray> {
        val n = Array(4) { DoubleArray(4) }
        lines.forEachIndexed { i, a ->
            val w = weight(i)
            for (r in 0 until 4) for (c in 0 until 4) n[r][c] += w * a[r] * a[c]
        }
        return n
    }

    /** High satellites count more: their signals are less disturbed */
    private fun weight(elevation: Double): Double {
        val s = sin(Math.toRadians(elevation.coerceIn(MIN_ELEVATION, 90.0)))
        return s * s
    }

    private fun leastSquares(
        lines: List<DoubleArray>,
        residuals: DoubleArray,
        elevations: DoubleArray
    ): DoubleArray? {
        val inverse = invert(normal(lines) { weight(elevations[it]) }) ?: return null
        val b = DoubleArray(4)
        lines.forEachIndexed { i, a ->
            for (r in 0 until 4) b[r] += weight(elevations[i]) * a[r] * residuals[i]
        }
        return DoubleArray(4) { r -> (0 until 4).sumOf { inverse[r][it] * b[it] } }
    }

    private fun hdop(lines: List<DoubleArray>, place: DoubleArray): Double? {
        val local = lines.map {
            Wgs84.toEnu(doubleArrayOf(it[0], it[1], it[2]), place[0], place[1]) + 1.0
        }
        val q = invert(normal(local) { 1.0 }) ?: return null
        return sqrt(q[0][0] + q[1][1])
    }

    /** Inverse of a 4x4 matrix, or null if it has none (satellites in a bad arrangement) */
    private fun invert(m: Array<DoubleArray>): Array<DoubleArray>? {
        val a = Array(4) { r -> DoubleArray(8) { c -> if (c < 4) m[r][c] else if (c - 4 == r) 1.0 else 0.0 } }
        for (col in 0 until 4) {
            val pivot = (col until 4).maxByOrNull { kotlin.math.abs(a[it][col]) }!!
            if (kotlin.math.abs(a[pivot][col]) < 1e-9) return null
            val swap = a[col]
            a[col] = a[pivot]
            a[pivot] = swap
            val p = a[col][col]
            for (c in 0 until 8) a[col][c] /= p
            for (r in 0 until 4) if (r != col) {
                val f = a[r][col]
                for (c in 0 until 8) a[r][c] -= f * a[col][c]
            }
        }
        return Array(4) { r -> a[r].copyOfRange(4, 8) }
    }
}

/** A position to compare with, usually the one the phone reports */
class PhonePosition(
    val latitude: Double,
    val longitude: Double,
    /** Above the WGS84 ellipsoid, or null if not given */
    val height: Double?,
    /** Horizontal accuracy (68 %) in meters */
    val accuracy: Double
)

data class PositionCheckState(
    val result: Result = Result.TOO_FEW_SATELLITES,
    /** Satellites with verified data the phone measures right now, by number */
    val satellites: List<Int> = emptyList(),
    /** Horizontal distance between both positions */
    val distanceMeters: Double? = null,
    /** Calculated height minus the phone's */
    val heightDifferenceMeters: Double? = null,
    /** Typical horizontal error of the calculated position */
    val accuracyMeters: Double? = null
) {
    enum class Result {
        /** Fewer than four satellites with verified data and a usable measurement */
        TOO_FEW_SATELLITES,
        /** The phone itself has no position to compare with */
        NO_PHONE_POSITION,
        /** The satellites stand too close together in the sky, or don't agree */
        INCONCLUSIVE,
        MATCHES,
        DIFFERS
    }
}

/**
 * Compares the phone's position with one calculated only from satellites whose orbit data OSNMA
 * verified. A forged GPS signal, for example, moves the phone's position but not this one.
 *
 * It isn't a proof: OSNMA verifies the data, not the measured distances, so genuine signals
 * repeated with a delay would pass.
 */
object PositionCheck {
    /**
     * Error of a single distance measured by a phone, with the ionosphere: from experience with
     * phone antennas, 5 to 15 m
     */
    private const val RANGE_ERROR_METERS = 12.0
    private const val MAX_HDOP = 10.0

    fun check(ranges: List<Range>, phone: PhonePosition?): PositionCheckState {
        val svids = ranges.map { it.orbit.svid }.sorted()
        if (ranges.size < PositionSolver.MIN_SATELLITES) {
            return PositionCheckState(PositionCheckState.Result.TOO_FEW_SATELLITES, svids)
        }
        phone ?: return PositionCheckState(PositionCheckState.Result.NO_PHONE_POSITION, svids)
        val solution = PositionSolver.solve(ranges)
        if (solution == null || solution.hdop > MAX_HDOP) {
            return PositionCheckState(PositionCheckState.Result.INCONCLUSIVE, svids)
        }
        val reference = Wgs84.toEcef(phone.latitude, phone.longitude, phone.height ?: 0.0)
        val enu = Wgs84.toEnu(
            DoubleArray(3) { solution.ecef[it] - reference[it] }, phone.latitude, phone.longitude
        )
        val distance = sqrt(enu[0] * enu[0] + enu[1] * enu[1])
        val accuracy = accuracy(solution)
        // Five times the usual error and some reserve: a false alarm would be worse than a miss
        val limit = 5 * sqrt(accuracy * accuracy + phone.accuracy * phone.accuracy) + 50
        return PositionCheckState(
            result = if (distance <= limit) {
                PositionCheckState.Result.MATCHES
            } else {
                PositionCheckState.Result.DIFFERS
            },
            satellites = solution.svids,
            distanceMeters = distance,
            heightDifferenceMeters = if (phone.height == null) null else enu[2],
            accuracyMeters = accuracy
        )
    }

    /** The position from [ranges] with its typical error, or null if it isn't good enough */
    fun position(ranges: List<Range>): PhonePosition? {
        if (ranges.size < PositionSolver.MIN_SATELLITES) return null
        val solution = PositionSolver.solve(ranges)?.takeIf { it.hdop <= MAX_HDOP } ?: return null
        val place = Wgs84.fromEcef(solution.ecef)
        return PhonePosition(place[0], place[1], place[2], accuracy(solution))
    }

    // If the ranges disagree more than usual, the position is worse as well
    private fun accuracy(solution: PositionSolution): Double =
        solution.hdop * maxOf(RANGE_ERROR_METERS, solution.residual)

    /**
     * Distance from the times of sending and receiving. Until a receiver has read the full time
     * from the signal, it knows the time of sending only within a repeating period.
     *
     * @param receivedNanos time of the week of the measurement on the receiver's clock
     * @param sentNanos time of sending on the satellite's clock, within [periodNanos]
     * @param maxTravelNanos longest travel time to accept
     * @return time of sending in seconds of the week and the distance in meters, or null if
     *   that's no distance to a satellite
     */
    fun range(
        receivedNanos: Long,
        fraction: Double,
        sentNanos: Long,
        periodNanos: Long,
        maxTravelNanos: Double = MAX_TRAVEL_NANOS
    ): Pair<Double, Double>? {
        if (periodNanos < MIN_PERIOD_NANOS || periodNanos < maxTravelNanos) return null
        val travel = Math.floorMod(receivedNanos - sentNanos, periodNanos) + fraction
        if (travel < MIN_TRAVEL_NANOS || travel > maxTravelNanos) return null
        val sent = (receivedNanos + fraction - travel) / 1e9
        return sent to travel * 1e-9 * OrbitData.LIGHT_SPEED
    }

    /** The code period must be longer than any travel time */
    private const val MIN_PERIOD_NANOS = 100_000_000L

    // Galileo signals travel 77 to 97 ms; some reserve for the receiver's clock error
    private const val MIN_TRAVEL_NANOS = 60_000_000.0
    private const val MAX_TRAVEL_NANOS = 100_000_000.0

    /** BeiDou has satellites in much higher orbits (IGSO), up to 137 ms away */
    const val MAX_TRAVEL_BEIDOU_NANOS = 145_000_000.0
}
