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

import com.android.gpstest.library.osnma.OsnmaMainState
import com.android.gpstest.library.signalcheck.SignalCheckLine.Level
import com.android.gpstest.library.signalcheck.SignalCheckLine.Topic

/** The rows of the Signal check screen, always all of them and in this order */
enum class SignalCheckSection(vararg val topics: Topic) {
    /** The checks that OSNMA makes trustworthy, so position and time belong to them */
    GALILEO(Topic.OSNMA, Topic.PAGES, Topic.REPAIRS, Topic.POSITION, Topic.TIME),

    /** GPS and BeiDou don't protect their open signals: here only plausibility can be checked */
    OTHER_SYSTEMS(Topic.SYSTEMS, Topic.ORBITS, Topic.STRENGTH),

    /** Whether GNSS fits what the phone knows without satellites, see [CrossCheck] */
    CROSS_CHECK(Topic.CROSS_CHECK),
    CORRECTION(Topic.SBAS),
    WARNINGS(Topic.WARNINGS)
}

/** The one answer at the top of the Signal check screen */
enum class SignalCheckVerdict {
    /** At least one check found a problem with the signals */
    PROBLEM,

    /** The signals are fine as far as known, but there's a public emergency warning */
    EMERGENCY,

    /** No problem, and OSNMA verified at least one satellite */
    OK,

    /** No problem so far, but nothing is verified yet */
    CHECKING,

    /** Without Galileo pages (or with OSNMA turned off) most checks aren't possible */
    LIMITED
}

/** Sums up the lines of [SignalCheckSummary] for the Signal check screen */
object SignalCheckOverview {

    /** @param osnma as in [SignalCheckSummary.lines] */
    fun verdict(lines: List<SignalCheckLine>, osnma: OsnmaMainState?): SignalCheckVerdict {
        val problems = lines.filter { it.level == Level.PROBLEM }.map { it.topic }
        return when {
            problems.any { it != Topic.WARNINGS } -> SignalCheckVerdict.PROBLEM
            problems.isNotEmpty() -> SignalCheckVerdict.EMERGENCY
            osnma == null -> SignalCheckVerdict.LIMITED
            lines.any { it.topic == Topic.OSNMA && it.level == Level.GOOD } -> SignalCheckVerdict.OK
            else -> SignalCheckVerdict.CHECKING
        }
    }

    /**
     * The most serious level of a section's lines. Neutral lines ("nothing to judge") only count
     * if there's no other one, so a check that isn't ready doesn't hide one that passed.
     *
     * For Galileo, what counts is what's verified: satellites, position and time. Many pages or repairs are only
     * the way there, so without a verified satellite they aren't good news. Missing pages are worth
     * a look in any case: they delay the check, and warnings can get lost.
     */
    fun level(section: SignalCheckSection, lines: List<SignalCheckLine>): Level {
        val own = lines.filter {
            it.topic in section.topics && when (it.topic) {
                Topic.REPAIRS -> false
                Topic.PAGES -> it.level == Level.ATTENTION
                else -> true
            }
        }
        return own.minByOrNull { it.level.ordinal }?.level ?: Level.NEUTRAL
    }
}
