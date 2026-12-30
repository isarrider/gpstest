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
package com.android.gpstest.library.egnos

/** One minute of [SbasUsageState], in seconds (or satellite updates, which usually come once a second) */
data class SbasMinute(
    /** Minutes since the phone started */
    val minute: Long,
    /** With a position */
    val withFix: Int = 0,
    /** With a position that used an SBAS satellite */
    val used: Int = 0,
    /** With an SBAS satellite received */
    val received: Int = 0
) {
    enum class State { USED, RECEIVED, NONE }

    /** What was true for most of the time with a position, else whether anything was received */
    val state: State
        get() = when {
            withFix > 0 && used * 2 >= withFix -> State.USED
            received > 0 -> State.RECEIVED
            else -> State.NONE
        }
}

/** How much of the last 30 minutes SBAS was used for the position */
data class SbasUsageState(val minutes: List<SbasMinute> = emptyList()) {

    /**
     * Share of the time with a position in which it used an SBAS satellite. Null until there's
     * enough to judge: without a position, SBAS can't be used either.
     */
    val usedPercent: Int?
        get() {
            val withFix = minutes.sumOf { it.withFix }
            return if (withFix < MIN_SAMPLES) null else minutes.sumOf { it.used } * 100 / withFix
        }

    /**
     * No SBAS satellite in all the minutes with a position, long enough that reception alone
     * hardly explains it: some phones never report them to apps, e.g. the Pixel 8 Pro
     */
    val maybeNotReported: Boolean
        get() = minutes.none { it.received > 0 } &&
            minutes.sumOf { it.withFix } >= NOT_REPORTED_SAMPLES

    /** One entry per minute, the newest last; null for a minute without data */
    val slots: List<SbasMinute?>
        get() {
            val newest = minutes.lastOrNull()?.minute ?: return emptyList()
            val byMinute = minutes.associateBy { it.minute }
            return (newest - MINUTES + 1..newest).map { byMinute[it] }
        }

    companion object {
        const val MINUTES = 30

        /** About half a minute */
        const val MIN_SAMPLES = 30

        /** About 3 minutes */
        const val NOT_REPORTED_SAMPLES = 180
    }
}

/** Collects [SbasUsageState] from the satellites. Works on every phone, as it needs no messages */
class SbasUsageTracker {

    var state = SbasUsageState()
        private set

    /** Called for every update of the satellites */
    fun add(elapsedMillis: Long, hasFix: Boolean, received: Boolean, used: Boolean) {
        val minute = elapsedMillis / 60_000
        val current = state.minutes.lastOrNull()?.takeIf { it.minute == minute }
        val updated = (current ?: SbasMinute(minute)).let {
            it.copy(
                withFix = it.withFix + if (hasFix) 1 else 0,
                used = it.used + if (hasFix && used) 1 else 0,
                received = it.received + if (received) 1 else 0
            )
        }
        val older = if (current == null) state.minutes else state.minutes.dropLast(1)
        state = SbasUsageState(
            older.filter { it.minute > minute - SbasUsageState.MINUTES } + updated
        )
    }
}
