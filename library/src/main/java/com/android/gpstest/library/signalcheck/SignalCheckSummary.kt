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

import com.android.gpstest.library.galservices.GalileoServicesState
import com.android.gpstest.library.orbit.OrbitCheckState
import com.android.gpstest.library.orbit.PositionCheckState
import com.android.gpstest.library.orbit.SystemPositionsState
import com.android.gpstest.library.osnma.OsnmaMainState
import kotlin.math.abs

/** A line of the short Signal check card on the Status screen */
data class SignalCheckLine(val topic: Topic, val level: Level) {

    enum class Topic {
        OSNMA, POSITION, TIME,

        /** The positions from GPS alone and BeiDou alone */
        SYSTEMS, ORBITS,

        /** The receiver's gain, and how evenly strong the signals are */
        STRENGTH,

        /** GNSS compared with the network, motion sensors, barometer and internet time */
        CROSS_CHECK, SBAS, WARNINGS, PAGES, REPAIRS
    }

    enum class Level {
        /** Needs the user's attention now; shown first */
        PROBLEM,

        /** Worth a look, but nothing is wrong with the signals */
        ATTENTION,
        GOOD,

        /** Nothing to judge (yet) */
        NEUTRAL
    }
}

/** Decides which lines the short card shows, and in which order */
object SignalCheckSummary {

    /**
     * The delay of a page is part of the difference: about 1 s on a Pixel 8 Pro (measured against
     * the time in the NMEA sentences). So this warns from about 2 s on
     */
    const val PHONE_CLOCK_OK_MILLIS = 3_000L

    /** At least this share of the pages: messages of several pages usually arrive complete */
    const val GOOD_RECEPTION_PERCENT = 80

    /**
     * Only what applies: no SBAS line without an SBAS satellite, and the time only if there's
     * something to say about it. Problems come first, the rest keeps its place.
     *
     * @param osnma state of OSNMA, or null if it's turned off or the phone doesn't deliver
     * Galileo pages
     * @param failedSatellites satellites whose data recently failed the OSNMA check
     * @param repairs how often OSNMA made up for missing pages
     * @param sbasInView whether the phone receives an SBAS satellite
     * @param sbasUsed whether it's used in the fix
     */
    fun lines(
        osnma: OsnmaMainState?,
        failedSatellites: Int,
        phoneClockOffsetMillis: Long?,
        services: GalileoServicesState,
        position: PositionCheckState,
        orbits: OrbitCheckState,
        repairs: Int,
        sbasInView: Boolean,
        sbasUsed: Boolean,
        systems: SystemPositionsState = SystemPositionsState(),
        strength: SignalStrengthState = SignalStrengthState(),
        cross: CrossCheckState = CrossCheckState()
    ): List<SignalCheckLine> {
        val lines = ArrayList<SignalCheckLine>()
        fun add(topic: SignalCheckLine.Topic, level: SignalCheckLine.Level) {
            lines += SignalCheckLine(topic, level)
        }
        if (osnma != null) {
            add(
                SignalCheckLine.Topic.OSNMA,
                when {
                    failedSatellites > 0 || osnma == OsnmaMainState.ALERT ||
                        osnma == OsnmaMainState.DONT_USE -> SignalCheckLine.Level.PROBLEM
                    osnma == OsnmaMainState.TIME_NOT_VERIFIED -> SignalCheckLine.Level.ATTENTION
                    osnma == OsnmaMainState.AUTHENTICATED -> SignalCheckLine.Level.GOOD
                    else -> SignalCheckLine.Level.NEUTRAL
                }
            )
            // The way there: pages received and repaired
            services.receptionPercent?.let {
                add(
                    SignalCheckLine.Topic.PAGES,
                    if (it >= GOOD_RECEPTION_PERCENT) {
                        SignalCheckLine.Level.GOOD
                    } else {
                        SignalCheckLine.Level.ATTENTION
                    }
                )
            }
            add(
                SignalCheckLine.Topic.REPAIRS,
                if (repairs > 0) SignalCheckLine.Level.GOOD else SignalCheckLine.Level.NEUTRAL
            )
            add(
                SignalCheckLine.Topic.POSITION,
                when (position.result) {
                    PositionCheckState.Result.DIFFERS -> SignalCheckLine.Level.PROBLEM
                    PositionCheckState.Result.MATCHES -> SignalCheckLine.Level.GOOD
                    else -> SignalCheckLine.Level.NEUTRAL
                }
            )
            if (phoneClockOffsetMillis != null &&
                abs(phoneClockOffsetMillis) > PHONE_CLOCK_OK_MILLIS
            ) {
                add(SignalCheckLine.Topic.TIME, SignalCheckLine.Level.ATTENTION)
            }
        }
        // The other systems, also without Galileo pages
        val results = systems.systems.values.map { it.result }
        if (results.isNotEmpty()) {
            add(
                SignalCheckLine.Topic.SYSTEMS,
                when {
                    PositionCheckState.Result.DIFFERS in results -> SignalCheckLine.Level.PROBLEM
                    PositionCheckState.Result.MATCHES in results -> SignalCheckLine.Level.GOOD
                    else -> SignalCheckLine.Level.NEUTRAL
                }
            )
        }
        if (orbits.jumps.isNotEmpty()) {
            add(SignalCheckLine.Topic.ORBITS, SignalCheckLine.Level.PROBLEM)
        } else if (orbits.largestMeters != null) {
            add(SignalCheckLine.Topic.ORBITS, SignalCheckLine.Level.GOOD)
        }
        // Only a hint, so never a problem by itself
        if (strength.known) {
            add(
                SignalCheckLine.Topic.STRENGTH,
                if (strength.conspicuous) {
                    SignalCheckLine.Level.ATTENTION
                } else {
                    SignalCheckLine.Level.GOOD
                }
            )
        }
        // One difference is a hint, two are a problem
        if (cross.fitting + cross.differing > 0) {
            add(
                SignalCheckLine.Topic.CROSS_CHECK,
                when {
                    cross.problem -> SignalCheckLine.Level.PROBLEM
                    cross.differing > 0 -> SignalCheckLine.Level.ATTENTION
                    else -> SignalCheckLine.Level.GOOD
                }
            )
        }
        if (sbasInView) {
            add(
                SignalCheckLine.Topic.SBAS,
                if (sbasUsed) SignalCheckLine.Level.GOOD else SignalCheckLine.Level.NEUTRAL
            )
        }
        if (osnma != null) {
            add(
                SignalCheckLine.Topic.WARNINGS,
                if (services.activeWarnings.isNotEmpty()) {
                    SignalCheckLine.Level.PROBLEM
                } else {
                    SignalCheckLine.Level.NEUTRAL
                }
            )
        }
        return lines.sortedBy { it.level != SignalCheckLine.Level.PROBLEM }
    }

    /**
     * The lines for the short card: the other systems only if something is wrong with them, and
     * the cross-check only if it's a problem, as a single difference often has a harmless reason
     */
    fun short(lines: List<SignalCheckLine>): List<SignalCheckLine> = lines.filter {
        when (it.topic) {
            SignalCheckLine.Topic.CROSS_CHECK -> it.level == SignalCheckLine.Level.PROBLEM
            in SignalCheckSection.OTHER_SYSTEMS.topics -> it.level < SignalCheckLine.Level.GOOD
            else -> true
        }
    }
}
