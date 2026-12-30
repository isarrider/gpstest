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

import com.android.gpstest.library.orbit.PositionCheckState
import com.android.gpstest.library.orbit.PositionSolver
import com.android.gpstest.library.osnma.TimeSync
import kotlin.math.abs

/** A seal next to the position or the time on the Status screen */
enum class VerifiedSeal {
    /** Checked against Galileo satellites whose data OSNMA verified, and it fits */
    CHECKED,

    /** Not enough to check it with, or not yet */
    NOT_CHECKED,

    /** Checked, and it doesn't fit */
    DIFFERS
}

/**
 * When the position and the time get a seal. It means "checked with verified Galileo satellites",
 * never "proven": OSNMA verifies what the satellites send, but not how far away they are. Someone
 * who records all genuine signals and sends them again a little later passes all of these checks.
 * That's why both seals need a trusted time close to that of the satellites ([TimeSync.FULL]),
 * which limits the delay.
 */
object VerifiedSeals {

    /** The time of the fix may differ this much. The Galileo time arrives about 1 s late */
    const val MAX_TIME_DIFFERENCE_MILLIS = 3_000L

    /** @param failedSatellites satellites whose data recently failed the OSNMA check */
    fun position(
        check: PositionCheckState,
        failedSatellites: Int,
        timeSync: TimeSync
    ): VerifiedSeal = when {
        check.result == PositionCheckState.Result.DIFFERS -> VerifiedSeal.DIFFERS
        check.result == PositionCheckState.Result.MATCHES &&
            check.satellites.size >= PositionSolver.MIN_SATELLITES &&
            failedSatellites == 0 && timeSync == TimeSync.FULL -> VerifiedSeal.CHECKED
        else -> VerifiedSeal.NOT_CHECKED
    }

    /**
     * @param differenceMillis time of the fix minus the time from verified Galileo data (see
     * [fixTimeDifference]), or null if one of them isn't known
     */
    fun time(
        differenceMillis: Long?,
        failedSatellites: Int,
        timeSync: TimeSync
    ): VerifiedSeal = when {
        differenceMillis == null -> VerifiedSeal.NOT_CHECKED
        abs(differenceMillis) > MAX_TIME_DIFFERENCE_MILLIS -> VerifiedSeal.DIFFERS
        failedSatellites == 0 && timeSync == TimeSync.FULL -> VerifiedSeal.CHECKED
        else -> VerifiedSeal.NOT_CHECKED
    }

    /**
     * Both times are compared through the phone's clock, which may be wrong itself.
     *
     * @param fixMillis UTC of the fix
     * @param phoneMillis what the phone's clock showed at the moment of the fix
     * @param phoneClockOffsetMillis phone's clock minus the time from verified Galileo data
     */
    fun fixTimeDifference(
        fixMillis: Long,
        phoneMillis: Long,
        phoneClockOffsetMillis: Long?
    ): Long? = phoneClockOffsetMillis?.let { fixMillis - (phoneMillis - it) }
}
