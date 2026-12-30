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
package com.android.gpstest.library.galservices

import com.android.gpstest.library.osnma.Gst
import com.android.gpstest.library.osnma.InavPage

/** How many of the I/NAV pages sent by a satellite arrive, over the last few minutes */
data class SatelliteReception(val svn: Int, val received: Int, val expected: Int) {
    val percent: Int get() = if (expected == 0) 0 else (received * 100 / expected).coerceAtMost(100)
}

/**
 * Counts how many navigation pages arrive. Every Galileo satellite sends one page every
 * 2 seconds, so the number to expect is known. Phones lose pages when their owner walks, when they
 * save power or follow the signal without data (the E1-C pilot).
 */
class PageReception {

    private class Track(val first: Long) {
        // Start times of the pages received within the window, oldest first
        val times = ArrayDeque<Long>()
    }

    private val tracks = HashMap<Int, Track>()
    private var newest = 0L

    /** Notes the page of satellite [svn] starting at [gst]; a repeated page counts once */
    fun add(svn: Int, gst: Gst) {
        val t = gst.totalSeconds
        // The odd page placed far ahead or behind would spoil the count of all satellites
        if (newest != 0L && t > newest + MAX_JUMP_SECONDS) {
            tracks.clear()
        } else if (t < newest - WINDOW_SECONDS) {
            return
        }
        newest = maxOf(newest, t)
        val track = tracks.getOrPut(svn) { Track(t) }
        if (t !in track.times) track.times.addLast(t)
        val oldest = newest - WINDOW_SECONDS
        tracks.values.forEach { other -> other.times.removeAll { it <= oldest } }
        // A satellite without a single page in the window has probably set
        tracks.entries.removeAll { it.value.times.isEmpty() }
    }

    /**
     * It's now [gstSeconds]. Without this, the share would stand still as long as no page arrives.
     * The satellites stay listed (with 0 % in the end): that they sent pages is known.
     */
    fun advance(gstSeconds: Long) {
        val sent = gstSeconds - PAGE_DELAY_SECONDS
        // Nothing received yet, or listening was interrupted for long
        if (newest == 0L || sent <= newest || sent > newest + MAX_JUMP_SECONDS) return
        newest = sent
        val oldest = newest - WINDOW_SECONDS
        tracks.values.forEach { track -> track.times.removeAll { it <= oldest } }
    }

    /** Best received satellite first */
    fun satellites(): List<SatelliteReception> = tracks.map { (svn, track) ->
        val from = maxOf(track.first, newest - WINDOW_SECONDS + PAGE_SECONDS)
        SatelliteReception(
            svn = svn,
            received = track.times.size,
            expected = maxOf(((newest - from) / PAGE_SECONDS + 1).toInt(), track.times.size)
        )
    }.sortedWith(compareByDescending<SatelliteReception> { it.percent }.thenBy { it.svn })

    fun reset() {
        tracks.clear()
        newest = 0
    }

    companion object {
        const val WINDOW_SECONDS = 300L
        private const val PAGE_SECONDS = 2L
        private const val MAX_JUMP_SECONDS = 600L

        /** A page takes 2 s to send and up to about 2 s more until the app has it */
        private const val PAGE_DELAY_SECONDS = 4L
    }
}

/**
 * Pages received in one minute
 *
 * @param minute Galileo time in minutes since its start
 * @param percent share of the pages sent by the satellites received around that time
 * @param screenOff the phone's screen was off for most of the minute
 * @param moving the phone was moving at walking speed or faster for most of the minute
 */
data class ReceptionMinute(
    val minute: Long,
    val percent: Int,
    val screenOff: Boolean,
    val moving: Boolean = false
)

/**
 * The reception minute by minute, to see what changes it: the screen going off, a setting, or
 * walking indoors. Minutes without any page while the app is listening count as 0 %.
 */
class ReceptionHistory {

    private val minutes = ArrayDeque<ReceptionMinute>()
    private var current: Long? = null
    private val pages = HashSet<Pair<Int, Long>>()
    private var pagesScreenOff = 0

    // Minute in which each satellite was last received
    private val lastSeen = HashMap<Int, Long>()

    /** How often [tick] was called in a minute, and with what */
    private class Conditions {
        var seconds = 0
        var screenOff = 0
        var moving = 0
    }

    private val conditions = HashMap<Long, Conditions>()

    // The first minute isn't complete: listening started somewhere in it
    private var first = true

    /**
     * Called about every second while the app is listening, also when no page arrives: the time in
     * [gstSeconds] and what the phone does. That's the only way to know it for minutes without
     * any page, and to finish them before the next page arrives.
     */
    fun tick(gstSeconds: Long, screenOff: Boolean, moving: Boolean) {
        val minute = gstSeconds / 60
        conditions.getOrPut(minute) { Conditions() }.let {
            it.seconds++
            if (screenOff) it.screenOff++
            if (moving) it.moving++
        }
        conditions.keys.removeAll { it < minute - MAX_GAP_MINUTES || it > minute }
        // The last pages of a minute arrive a little later
        val ended = (gstSeconds - LATE_PAGE_SECONDS) / 60
        val now = current ?: return
        // A longer interruption is a matter of the next page
        if (ended - now in 1..MAX_GAP_MINUTES) finishUntil(ended)
    }

    /**
     * Notes the page of satellite [svn] starting at [gst]
     *
     * @param screenOff only used for minutes without a [tick]
     */
    fun add(svn: Int, gst: Gst, screenOff: Boolean) {
        val minute = gst.totalSeconds / 60
        val now = current
        if (now == null || minute - now > MAX_GAP_MINUTES || now - minute > MAX_GAP_MINUTES) {
            // Start, or the time jumped: nothing to connect to
            reset()
            current = minute
        } else if (minute < now) {
            // A late page of a finished minute
            return
        } else if (minute > now) {
            finishUntil(minute)
        }
        lastSeen[svn] = minute
        if (pages.add(svn to gst.totalSeconds) && screenOff) pagesScreenOff++
    }

    private fun finishUntil(minute: Long) {
        for (m in current!! until minute) finish(m)
        current = minute
    }

    private fun finish(minute: Long) {
        // The satellites to expect: received in this minute or the few before
        lastSeen.values.removeAll { minute - it >= SATELLITE_MINUTES }
        val expected = lastSeen.size * PAGES_PER_MINUTE
        val during = conditions[minute]
        if (!first) {
            push(
                ReceptionMinute(
                    minute,
                    // Without a satellite to expect, nothing has arrived for minutes
                    if (expected == 0) 0 else (pages.size * 100 / expected).coerceAtMost(100),
                    screenOff = if (during != null) {
                        during.screenOff * 2 > during.seconds
                    } else {
                        pagesScreenOff * 2 > pages.size
                    },
                    moving = during != null && during.moving * 2 > during.seconds
                )
            )
        }
        first = false
        pages.clear()
        pagesScreenOff = 0
    }

    private fun push(minute: ReceptionMinute) {
        minutes.addLast(minute)
        while (minutes.size > MINUTES) minutes.removeFirst()
    }

    /** The finished minutes, oldest first */
    fun minutes(): List<ReceptionMinute> = minutes.toList()

    fun reset() {
        minutes.clear()
        pages.clear()
        lastSeen.clear()
        conditions.clear()
        pagesScreenOff = 0
        current = null
        first = true
    }

    companion object {
        const val MINUTES = 30
        private const val PAGES_PER_MINUTE = 30

        /** As long as the window of [PageReception] */
        private const val SATELLITE_MINUTES = 5
        private const val MAX_GAP_MINUTES = 10
        private const val LATE_PAGE_SECONDS = 5L
    }
}

/** A warning as shown in the app, received from one or more satellites */
data class ReceivedWarning(
    val camf: Camf,
    val satellites: Set<Int>,
    /** SystemClock.elapsedRealtime() of the last reception */
    val lastElapsedMillis: Long
)

data class GalileoServicesState(
    /** Pages searched for messages since the start */
    val pagesRead: Long = 0,
    val reception: List<SatelliteReception> = emptyList(),
    /** The last 30 minutes, oldest first */
    val receptionHistory: List<ReceptionMinute> = emptyList(),
    /** Complete rescue replies, by kind; each one is repeated and sent by two satellites */
    val replies: Map<RescueReply.Service, Int> = emptyMap(),
    /** Different beacons whose distress call was acknowledged */
    val beaconsAnswered: Int = 0,
    val lastReplySvn: Int? = null,
    val lastReplyElapsedMillis: Long? = null,
    /** Newest first */
    val warnings: List<ReceivedWarning> = emptyList()
) {
    /** Share of the pages that arrived from all satellites together, or null if it's too early */
    val receptionPercent: Int?
        get() {
            val expected = reception.sumOf { it.expected }
            if (expected < MIN_EXPECTED_PAGES) return null
            return (reception.sumOf { it.received } * 100 / expected).coerceAtMost(100)
        }

    /** The phone was moving in most of the last minutes that [receptionPercent] is about */
    val mostlyMoving: Boolean
        get() = receptionHistory.takeLast(RECEPTION_MINUTES).let { last ->
            last.isNotEmpty() && last.count { it.moving } * 2 >= last.size
        }

    /** Warnings that are neither a test nor an all-clear */
    val activeWarnings: List<ReceivedWarning>
        get() = warnings.filter {
            !it.camf.isTest && it.camf.type != Camf.Type.ALL_CLEAR
        }

    private companion object {
        /** Two satellites for a minute, or one for two */
        const val MIN_EXPECTED_PAGES = 60
        const val RECEPTION_MINUTES = 5
    }
}

/**
 * Collects what the Galileo services card shows. Not thread safe: called from the OSNMA thread,
 * which has the pages with their Galileo time.
 */
class GalileoServicesTracker {

    private var decoder = GalileoServicesDecoder()
    private val reception = PageReception()
    private val history = ReceptionHistory()
    private val replies = HashMap<RescueReply.Service, Int>()
    private val answered = HashSet<Int>()
    private var lastReplySvn: Int? = null
    private var lastReplyElapsedMillis: Long? = null
    private val warnings = ArrayList<ReceivedWarning>()

    /** Reads a valid page of satellite [svn] that started at [gst] and arrived [elapsedMillis] */
    fun onPage(
        svn: Int,
        gst: Gst,
        page: InavPage,
        elapsedMillis: Long,
        screenOff: Boolean = false
    ) {
        reception.add(svn, gst)
        history.add(svn, gst, screenOff)
        when (val message = decoder.feed(svn, gst, page)) {
            null -> return
            is RescueReply -> {
                replies.merge(message.service, 1, Int::plus)
                if (message.service == RescueReply.Service.ACKNOWLEDGEMENT) answered += message.key
                lastReplySvn = svn
                lastReplyElapsedMillis = elapsedMillis
            }
            is EmergencyWarning -> onWarning(svn, message.camf, elapsedMillis)
        }
    }

    /** Called about every second while the app is listening, see [ReceptionHistory.tick] */
    fun onTime(gstSeconds: Long, screenOff: Boolean, moving: Boolean) {
        reception.advance(gstSeconds)
        history.tick(gstSeconds, screenOff, moving)
    }

    private fun onWarning(svn: Int, camf: Camf, elapsedMillis: Long) {
        val same = warnings.indexOfFirst { it.camf == camf }
        val satellites = if (same >= 0) warnings.removeAt(same).satellites + svn else setOf(svn)
        // An update or all-clear replaces the earlier warning of the same authority and hazard
        if (camf.type == Camf.Type.UPDATE || camf.type == Camf.Type.ALL_CLEAR) {
            warnings.removeAll { it.camf.concernsSameAs(camf) }
        }
        warnings.add(0, ReceivedWarning(camf, satellites, elapsedMillis))
        while (warnings.size > MAX_WARNINGS) warnings.removeAt(warnings.lastIndex)
    }

    /** The state to show; warnings not repeated for a day are dropped */
    fun state(elapsedMillis: Long): GalileoServicesState {
        warnings.removeAll { elapsedMillis - it.lastElapsedMillis > WARNING_MAX_AGE_MILLIS }
        return GalileoServicesState(
            pagesRead = decoder.pagesRead,
            reception = reception.satellites(),
            receptionHistory = history.minutes(),
            replies = replies.toMap(),
            beaconsAnswered = answered.size,
            lastReplySvn = lastReplySvn,
            lastReplyElapsedMillis = lastReplyElapsedMillis,
            warnings = warnings.toList()
        )
    }

    /**
     * After a long gap without pages: the reception starts over. Messages received earlier stay,
     * a warning doesn't end because the phone was off for a while.
     */
    fun onGap() {
        reception.reset()
        history.reset()
    }

    private companion object {
        const val MAX_WARNINGS = 10

        /** The longest duration a warning can give (12 to 24 hours) */
        const val WARNING_MAX_AGE_MILLIS = 24 * 3600 * 1000L
    }
}
