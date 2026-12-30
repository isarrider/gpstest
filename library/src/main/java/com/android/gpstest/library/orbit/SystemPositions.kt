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

/** What the positions of the single systems are compared with */
enum class PositionReference {
    /** Nothing to compare with yet */
    NONE,

    /** The phone's own position: Galileo has no verified one (yet) */
    PHONE,

    /** The position from Galileo satellites whose data OSNMA verified */
    GALILEO
}

/** Positions calculated from one system alone */
data class SystemPositionsState(
    val reference: PositionReference = PositionReference.NONE,
    /** GPS and BeiDou, in this order. Empty before the first comparison */
    val systems: Map<OrbitSystem, PositionCheckState> = emptyMap()
)

/**
 * Calculates a position from GPS alone and one from BeiDou alone and compares both with the one
 * from verified Galileo satellites. Someone who forges only GPS, the usual case, moves the GPS
 * position away from the others.
 *
 * Neither system protects its open signals, so a match doesn't prove that they're genuine: it
 * only says that they agree with Galileo.
 *
 * A single bad measurement (e.g. a reflection between houses) can move a position. So a
 * difference is only reported if it was there in every comparison for [DIFFERS_MILLIS]; until
 * then the result is inconclusive.
 *
 * Not thread safe.
 */
class SystemPositions {

    private class Difference(val since: Long, var last: Long, var count: Int)

    private val differences = HashMap<OrbitSystem, Difference>()

    /**
     * @param galileo distances to satellites with verified data
     * @param others distances to the satellites of the other systems, whose data nobody verified
     * @param phone the phone's position from the same moment, or null
     */
    fun check(
        galileo: List<Range>,
        others: Map<OrbitSystem, List<Range>>,
        phone: PhonePosition?,
        elapsedMillis: Long
    ): SystemPositionsState {
        val verified = PositionCheck.position(galileo)
        val reference = verified ?: phone
        return SystemPositionsState(
            reference = when {
                verified != null -> PositionReference.GALILEO
                phone != null -> PositionReference.PHONE
                else -> PositionReference.NONE
            },
            systems = SYSTEMS.associateWith { system ->
                val state = PositionCheck.check(others[system].orEmpty(), reference)
                confirmed(system, state, elapsedMillis)
            }
        )
    }

    /** After tracking stopped */
    fun reset() = differences.clear()

    private fun confirmed(
        system: OrbitSystem,
        state: PositionCheckState,
        now: Long
    ): PositionCheckState {
        when (state.result) {
            PositionCheckState.Result.DIFFERS -> {
                val difference = differences[system]
                    // After a longer break nothing is known about the time in between
                    ?.takeIf { now - it.last <= MAX_GAP_MILLIS }
                    ?: Difference(now, now, 0).also { differences[system] = it }
                difference.last = now
                difference.count++
                if (difference.count < MIN_COMPARISONS || now - difference.since < DIFFERS_MILLIS) {
                    return PositionCheckState(
                        PositionCheckState.Result.INCONCLUSIVE, state.satellites
                    )
                }
            }
            PositionCheckState.Result.MATCHES -> differences.remove(system)
            // No comparison: neither confirms nor clears a difference
            else -> Unit
        }
        return state
    }

    companion object {
        val SYSTEMS = listOf(OrbitSystem.GPS, OrbitSystem.BEIDOU)
        const val DIFFERS_MILLIS = 30_000L
        const val MAX_GAP_MILLIS = 20_000L
        const val MIN_COMPARISONS = 5
    }
}
