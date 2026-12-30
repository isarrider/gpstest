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
import kotlin.math.sqrt

/** The orbit or clock of a satellite changed more with new data than it ever should */
data class OrbitJump(
    val system: OrbitSystem,
    val svid: Int,
    /** Time of the week in the system's own time */
    val tow: Double,
    val orbitMeters: Double,
    val clockMeters: Double
)

data class OrbitCheckState(
    /** Satellites whose data is complete, by system */
    val satellites: Map<OrbitSystem, Int> = emptyMap(),
    /** New data sets compared with the previous one of the same satellite */
    val comparisons: Int = 0,
    /** Largest difference found so far in meters, or null without a comparison */
    val largestMeters: Double? = null,
    /** Newest first */
    val jumps: List<OrbitJump> = emptyList()
)

/**
 * Compares every new orbit data set of a satellite with the one before. Both describe the same
 * orbit, so at the moment of the change they must give nearly the same position and clock: in
 * recorded logs they agree within a meter. Forged data, or a fault of the satellite, would show
 * up as a jump. Unlike OSNMA this proves nothing, but it works for GPS and BeiDou as well.
 *
 * Not thread safe: call it from a single thread.
 */
class OrbitMonitor {

    private val latest = HashMap<Pair<OrbitSystem, Int>, OrbitData>()
    private var comparisons = 0
    private var largest: Double? = null
    private val jumps = ArrayList<OrbitJump>()

    /** @return the jump this data set causes, or null */
    fun add(received: ReceivedOrbit): OrbitJump? {
        val orbit = received.orbit
        val previous = latest.put(orbit.system to orbit.svid, orbit) ?: return null
        if (previous == orbit) return null
        // Data that's too old describes the orbit badly by itself; a satellite marked unhealthy
        // may be moving to another orbit
        if (abs(previous.age(received.tow)) > MAX_AGE_SECONDS ||
            abs(orbit.age(received.tow)) > MAX_AGE_SECONDS ||
            !previous.healthy || !orbit.healthy
        ) {
            return null
        }
        val a = previous.stateAt(received.tow)
        val b = orbit.stateAt(received.tow)
        val dx = a.x - b.x
        val dy = a.y - b.y
        val dz = a.z - b.z
        val meters = sqrt(dx * dx + dy * dy + dz * dz)
        val clockMeters = abs(a.clockSeconds - b.clockSeconds) * OrbitData.LIGHT_SPEED
        comparisons++
        largest = maxOf(largest ?: 0.0, meters, clockMeters)
        if (meters <= MAX_JUMP_METERS && clockMeters <= MAX_JUMP_METERS) return null
        val jump = OrbitJump(orbit.system, orbit.svid, received.tow, meters, clockMeters)
        jumps.add(0, jump)
        while (jumps.size > MAX_JUMPS) jumps.removeAt(jumps.lastIndex)
        return jump
    }

    /** The latest data of a satellite if it's fresh enough for calculating with it, or null */
    fun orbit(system: OrbitSystem, svid: Int, tow: Double): OrbitData? =
        latest[system to svid]?.takeIf { abs(it.age(tow)) < MAX_AGE_SECONDS }

    fun state() = OrbitCheckState(
        satellites = latest.keys.groupingBy { it.first }.eachCount(),
        comparisons = comparisons,
        largestMeters = largest,
        jumps = jumps.toList()
    )

    companion object {
        /** Well above the largest normal change, and well below anything worth forging */
        const val MAX_JUMP_METERS = 50.0
        const val MAX_AGE_SECONDS = 4 * 3600.0
        private const val MAX_JUMPS = 10
    }
}
