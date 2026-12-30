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

import kotlin.math.sqrt

data class SignalStrengthState(
    /** Change of the receiver's gain from its usual value in dB, or null while that's learned */
    val gainChangeDb: Double? = null,
    /** How much the satellites' signals differ in strength in dB, or null with too few of them */
    val spreadDb: Double? = null,
    /** Satellites the spread was calculated from */
    val satellites: Int = 0,
    /** The gain has dropped far below its usual value: something strong is on the frequency */
    val strongSignal: Boolean = false,
    /** All satellites are equally strong, as if they came from the same transmitter */
    val tooEven: Boolean = false
) {
    val known: Boolean get() = gainChangeDb != null || spreadDb != null
    val conspicuous: Boolean get() = strongSignal || tooEven
}

/**
 * Two hints that a transmitter on the ground is at work, from the signals of GPS and Galileo on
 * 1575.42 MHz:
 *
 * - The receiver turns its gain (AGC) down when something strong is on the frequency. Satellites
 *   are far below the noise and don't change it.
 * - Genuine satellites are high and low, behind trees and in the open, so their strengths differ.
 *   A simple transmitter sends all of them equally strong from one place.
 *
 * Both are only hints. In 11 logs of a Pixel 8 Pro, day and night, the gain stayed within 4 dB of
 * its median, and the strengths of 8 or more satellites never differed by less than 3 dB (standard
 * deviation). The limits are far outside of that, and have to be exceeded for [HOLD_MILLIS].
 *
 * Not thread safe.
 */
class SignalStrengthCheck {

    /** The first gain values, sorted out into [usualGain] once there are enough */
    private val firstGains = ArrayList<Double>()
    private var usualGain: Double? = null

    private var strongSince: Long? = null
    private var evenSince: Long? = null
    private var lastMillis: Long? = null

    /**
     * @param gainDb the receiver's gain on this frequency, or null if the phone doesn't tell
     * @param strengths C/N0 of every satellite with a signal on this frequency, in dB-Hz
     */
    fun add(gainDb: Double?, strengths: Collection<Double>, elapsedMillis: Long): SignalStrengthState {
        // After a break (tracking stopped, no signals) a condition starts anew
        val last = lastMillis
        if (last != null && elapsedMillis - last > MAX_GAP_MILLIS) {
            strongSince = null
            evenSince = null
        }
        lastMillis = elapsedMillis

        val change = gainDb?.let { gain ->
            val usual = usualGain
            if (usual == null) {
                firstGains += gain
                if (firstGains.size >= LEARN_COUNT) {
                    usualGain = firstGains.sorted()[firstGains.size / 2]
                    firstGains.clear()
                }
                null
            } else {
                gain - usual
            }
        }
        val spread = if (strengths.size >= MIN_SATELLITES) {
            val mean = strengths.average()
            sqrt(strengths.sumOf { (it - mean) * (it - mean) } / strengths.size)
        } else {
            null
        }
        // Weak signals are all close to the lowest strength a phone can receive
        val even = spread != null && spread < MIN_SPREAD_DB && strengths.average() >= MIN_MEAN_DBHZ
        val strong = change != null && change < -MAX_GAIN_DROP_DB
        strongSince = if (strong) strongSince ?: elapsedMillis else null
        evenSince = if (even) evenSince ?: elapsedMillis else null
        fun held(since: Long?) = since != null && elapsedMillis - since >= HOLD_MILLIS
        return SignalStrengthState(
            gainChangeDb = change,
            spreadDb = spread,
            satellites = strengths.size,
            strongSignal = held(strongSince),
            tooEven = held(evenSince)
        )
    }

    companion object {
        /** Values until the usual gain is known: about a minute */
        const val LEARN_COUNT = 30
        const val MAX_GAIN_DROP_DB = 10.0
        const val MIN_SPREAD_DB = 1.5
        const val MIN_MEAN_DBHZ = 30.0
        const val MIN_SATELLITES = 8
        const val HOLD_MILLIS = 20_000L
        const val MAX_GAP_MILLIS = 10_000L
    }
}
