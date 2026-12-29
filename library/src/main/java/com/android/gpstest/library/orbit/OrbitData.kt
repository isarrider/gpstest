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

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Constants of a satellite system for calculating orbits, from its interface document */
enum class OrbitSystem(
    /** Letter of the system in satellite names like "E07" */
    val letter: String,
    /** Earth's gravitational constant (m³/s²) */
    val mu: Double,
    /** Earth's rotation rate (rad/s) */
    val earthRate: Double
) {
    GPS("G", 3.986005e14, 7.2921151467e-5),
    GALILEO("E", 3.986004418e14, 7.2921151467e-5),
    BEIDOU("C", 3.986004418e14, 7.292115e-5)
}

/** Earth-fixed position in meters, and the satellite clock's offset in seconds */
class SatelliteState(val x: Double, val y: Double, val z: Double, val clockSeconds: Double) {
    /** Distance from the center of the Earth in meters */
    val radius: Double get() = sqrt(x * x + y * y + z * z)
}

/**
 * One set of orbit and clock data ("ephemeris") as broadcast by a satellite. GPS, Galileo and
 * BeiDou use the same model with the same parameters. Angles are in radians; times are in seconds
 * of the week in the system's own time.
 */
data class OrbitData(
    val system: OrbitSystem,
    val svid: Int,
    /** Number of the data set (IODE, IODnav or AODE) */
    val issue: Int,
    val healthy: Boolean,
    val toe: Double,
    val sqrtA: Double,
    val e: Double,
    val i0: Double,
    val omega0: Double,
    val omega: Double,
    val m0: Double,
    val deltaN: Double,
    val iDot: Double,
    val omegaDot: Double,
    val cuc: Double,
    val cus: Double,
    val crc: Double,
    val crs: Double,
    val cic: Double,
    val cis: Double,
    val toc: Double,
    val af0: Double,
    val af1: Double,
    val af2: Double,
    /** Group delay to subtract from the clock for the L1/E1/B1 signal, in seconds */
    val groupDelay: Double = 0.0
) {
    /** Seconds from the reference time of the orbit to [tow], across the end of the week */
    fun age(tow: Double): Double = wrapWeek(tow - toe)

    /** Position and clock at [tow], in the Earth-fixed frame of that moment */
    fun stateAt(tow: Double): SatelliteState {
        val a = sqrtA * sqrtA
        val tk = age(tow)
        val n = sqrt(system.mu / (a * a * a)) + deltaN
        val m = m0 + n * tk
        // Kepler's equation; converges in a few steps for the nearly circular orbits
        var ek = m
        for (k in 0 until 30) {
            val next = ek - (ek - e * sin(ek) - m) / (1 - e * cos(ek))
            val done = abs(next - ek) < 1e-13
            ek = next
            if (done) break
        }
        val v = atan2(sqrt(1 - e * e) * sin(ek), cos(ek) - e)
        val phi = v + omega
        val s2 = sin(2 * phi)
        val c2 = cos(2 * phi)
        val u = phi + cus * s2 + cuc * c2
        val r = a * (1 - e * cos(ek)) + crs * s2 + crc * c2
        val i = i0 + iDot * tk + cis * s2 + cic * c2
        val xp = r * cos(u)
        val yp = r * sin(u)
        val om = omega0 + (omegaDot - system.earthRate) * tk - system.earthRate * toe
        val dt = wrapWeek(tow - toc)
        // The last term is the relativistic effect of the slightly elliptical orbit
        val clock = af0 + af1 * dt + af2 * dt * dt -
            2 * sqrt(system.mu) * e * sqrtA * sin(ek) / (LIGHT_SPEED * LIGHT_SPEED)
        return SatelliteState(
            x = xp * cos(om) - yp * cos(i) * sin(om),
            y = xp * sin(om) + yp * cos(i) * cos(om),
            z = yp * sin(i),
            clockSeconds = clock
        )
    }

    companion object {
        const val LIGHT_SPEED = 299_792_458.0
        const val WEEK_SECONDS = 604_800.0

        /** Brings a time difference into the range of half a week before to half a week after */
        fun wrapWeek(seconds: Double): Double {
            var t = seconds % WEEK_SECONDS
            if (t > WEEK_SECONDS / 2) t -= WEEK_SECONDS
            if (t < -WEEK_SECONDS / 2) t += WEEK_SECONDS
            return t
        }
    }
}
