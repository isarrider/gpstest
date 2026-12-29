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
package com.android.gpstest.library.osnma

/**
 * Difference between Galileo System Time and UTC as broadcast in word type 6 (Galileo OS SIS ICD
 * section 5.1.7). OSNMA authenticates it with ADKD 4.
 */
class UtcParameters private constructor(
    /** Leap seconds now, or before the change at [changeWeek]/[changeDay] */
    val leapSeconds: Int,
    /** Leap seconds from the change on; the same as [leapSeconds] if none is planned */
    val leapSecondsAfter: Int,
    /** Week of the change, modulo 256 */
    private val changeWeek: Int,
    /** Day of that week at the end of which the change takes place (1 is Sunday) */
    private val changeDay: Int
) {
    /** Unix time in milliseconds at [gst] */
    fun unixMillis(gst: Gst): Long {
        // Only the last 8 bits of the week are sent: the change is the nearest such week
        var weeks = (changeWeek - gst.wn) % 256
        if (weeks > 127) weeks -= 256
        if (weeks < -128) weeks += 256
        val change = (gst.wn + weeks).toLong() * Gst.SECS_IN_WEEK +
            changeDay * 86_400L + leapSeconds
        val leap = if (gst.totalSeconds >= change) leapSecondsAfter else leapSeconds
        return (UNIX_SECONDS_AT_GST_ZERO + gst.totalSeconds - leap) * 1000
    }

    companion object {
        /** Week 0 of GST starts with week 1024 of GPS (6 January 1980) */
        private const val UNIX_SECONDS_AT_GST_ZERO = 315_964_800L + 1024L * 7 * 86_400

        /** From the 141 bits ADKD 4 covers: word type 6 without its type number, then 42 bits */
        internal fun fromTiming(timing: ByteArray): UtcParameters {
            fun signed(at: Int) = Bits.readInt(timing, at, 8).toByte().toInt()
            return UtcParameters(
                leapSeconds = signed(56),
                leapSecondsAfter = signed(91),
                changeWeek = Bits.readInt(timing, 80, 8),
                changeDay = Bits.readInt(timing, 88, 3)
            )
        }
    }
}
