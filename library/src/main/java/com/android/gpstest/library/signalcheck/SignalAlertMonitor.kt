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

import com.android.gpstest.library.galservices.Camf
import com.android.gpstest.library.galservices.ReceivedWarning
import com.android.gpstest.library.orbit.PositionCheckState

/** Something serious enough for a notification */
sealed class SignalAlert {
    /** A public warning (alert or update, never a test) */
    data class Emergency(val camf: Camf) : SignalAlert()

    /** The phone's position differs from the one of the authenticated satellites */
    data class PositionDiffers(val distanceMeters: Double) : SignalAlert()
}

/**
 * Decides when the user gets a notification, which also works while the app is in the background.
 * It has to be rare to be taken seriously:
 *
 * - Each emergency warning once, although it's repeated all the time and by several satellites.
 *   Tests of the service and an all-clear never, and neither do warnings for an area that's
 *   certainly somewhere else: Galileo sends them over a large part of the Earth.
 * - A position that differs only if it differs in every comparison for [DIFFERS_MILLIS], so a
 *   single bad measurement (e.g. a reflection between houses) doesn't count. Then once, and again
 *   only after it matched for [MATCHES_MILLIS].
 *
 * Not thread safe.
 */
class SignalAlertMonitor {

    private val announced = HashSet<Camf>()

    /** Since when the position has differed without a break, or null */
    private var differsSince: Long? = null
    private var comparisons = 0
    private var matchesSince: Long? = null
    private var positionAnnounced = false
    private var lastComparisonMillis: Long? = null

    /**
     * @param distanceKm the user's distance from the center of a warning's area, or null if the
     * phone has no position yet; then the warning counts, as it may concern the user
     * @return the warnings not announced yet, newest first. One for another area is checked again
     * on the next call: the user may come closer
     */
    fun onWarnings(
        active: List<ReceivedWarning>,
        distanceKm: (Camf) -> Double?
    ): List<SignalAlert.Emergency> = active
        .map { it.camf }
        .filter { !it.isTest && it.type != Camf.Type.ALL_CLEAR && it !in announced }
        .filter { camf -> distanceKm(camf).let { it == null || it <= camf.semiMajorAxisKm } }
        .map {
            announced += it
            SignalAlert.Emergency(it)
        }

    /**
     * Called with the result of every comparison
     *
     * @return the alert to show now, or null
     */
    fun onPosition(state: PositionCheckState, elapsedMillis: Long): SignalAlert.PositionDiffers? {
        // After a longer break nothing is known about the time in between
        val last = lastComparisonMillis
        if (last != null && elapsedMillis - last > MAX_GAP_MILLIS) {
            differsSince = null
            matchesSince = null
        }
        when (state.result) {
            PositionCheckState.Result.DIFFERS -> {
                lastComparisonMillis = elapsedMillis
                matchesSince = null
                if (differsSince == null) comparisons = 0
                comparisons++
                val since = differsSince ?: elapsedMillis.also { differsSince = it }
                val distance = state.distanceMeters ?: return null
                if (positionAnnounced || comparisons < MIN_COMPARISONS ||
                    elapsedMillis - since < DIFFERS_MILLIS
                ) {
                    return null
                }
                positionAnnounced = true
                return SignalAlert.PositionDiffers(distance)
            }
            PositionCheckState.Result.MATCHES -> {
                lastComparisonMillis = elapsedMillis
                differsSince = null
                val since = matchesSince ?: elapsedMillis.also { matchesSince = it }
                if (elapsedMillis - since >= MATCHES_MILLIS) positionAnnounced = false
            }
            // No comparison: neither confirms nor clears a difference
            else -> Unit
        }
        return null
    }

    companion object {
        const val DIFFERS_MILLIS = 30_000L
        const val MATCHES_MILLIS = 60_000L
        const val MAX_GAP_MILLIS = 20_000L
        private const val MIN_COMPARISONS = 5
    }
}
