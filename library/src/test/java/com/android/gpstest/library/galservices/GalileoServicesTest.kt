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

import com.android.gpstest.library.osnma.Bits
import com.android.gpstest.library.osnma.Gst
import com.android.gpstest.library.osnma.InavLayoutDetector
import com.android.gpstest.library.osnma.InavPage
import com.android.gpstest.library.osnma.InavPageAssembler
import com.android.gpstest.library.osnma.InavTimeTracker
import com.android.gpstest.library.osnma.NavLogReplay
import com.android.gpstest.library.galservices.RescueReply.Service
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GalileoServicesTest {

    /** Feeds a recorded log and returns the decoder with all complete messages */
    private fun replay(log: String): Pair<GalileoServicesDecoder, List<GalileoServiceMessage>> {
        val messages = NavLogReplay.messages(log)
        val arrival = NavLogReplay.arrivalTimes(messages)
        val detector = InavLayoutDetector()
        val assembler = InavPageAssembler()
        val tracker = InavTimeTracker()
        val decoder = GalileoServicesDecoder()
        val found = ArrayList<GalileoServiceMessage>()
        messages.forEachIndexed { i, m ->
            val page = detector.read(m.data, m.submessageId) ?: return@forEachIndexed
            val full = assembler.assemble(m.svid, page, arrival[i]) ?: return@forEachIndexed
            if (!full.page.crcOk) return@forEachIndexed
            val gst = tracker.gstFor(m.svid, full.page, full.arrivalMillis, m.messageId)
                ?: return@forEachIndexed
            decoder.feed(m.svid, gst, full.page)?.let { found.add(it) }
        }
        return decoder to found
    }

    private fun counts(messages: List<GalileoServiceMessage>) =
        messages.map { (it as RescueReply).service }.groupingBy { it }.eachCount()

    /** Real rescue replies: the check bit of every complete one is right */
    @Test
    fun recordedLogs_containRescueReplies() {
        val (pixel8, inPixel8) = replay("/osnma/pixel8pro_gal_inav.txt")
        assertEquals(0, pixel8.rejected)
        assertEquals(mapOf(Service.TEST to PIXEL8_TEST), counts(inPixel8))

        val (pixel10, inPixel10) = replay("/osnma/pixel10proxl_gal_inav.txt")
        assertEquals(0, pixel10.rejected)
        assertEquals(
            mapOf(Service.TEST to PIXEL10_TEST, Service.ACKNOWLEDGEMENT to PIXEL10_ACK),
            counts(inPixel10)
        )

        val (pixel11, inPixel11) = replay("/osnma/pixel11pro_gal_inav.txt")
        assertEquals(0, pixel11.rejected)
        assertEquals(mapOf(Service.TEST to PIXEL11_TEST), counts(inPixel11))
    }

    /** Page with the given 22-bit SAR/EWSS field */
    private fun page(field: Int, alertPage: Boolean = false): InavPage {
        val bits = ByteArray(InavPage.SIZE_BYTES)
        Bits.set(bits, 114, 1)
        if (alertPage) {
            Bits.set(bits, 1, 1)
            Bits.set(bits, 115, 1)
        }
        Bits.write(bits, 172, 22, field.toLong())
        return InavPage.fromAndroid(bits)!!
    }

    /** Sends 20-bit [parts] in consecutive pages and returns the messages */
    private fun send(
        decoder: GalileoServicesDecoder,
        parts: List<Int>,
        long: Boolean,
        svn: Int = 5,
        from: Gst = Gst(1400, 0),
        skip: Int = -1
    ): List<GalileoServiceMessage> = parts.mapIndexedNotNull { i, p ->
        if (i == skip) return@mapIndexedNotNull null
        val field = ((if (i == 0) 1 else 0) shl 21) or ((if (long) 1 else 0) shl 20) or p
        decoder.feed(svn, from.addSeconds(2 * i), page(field))
    }

    /** 20-bit parts of a warning, encapsulated as in the ICD */
    private fun warningParts(camf: ByteArray): List<Int> {
        val all = ByteArray(20)
        Bits.copy(camf, 0, all, 4, 56)
        Bits.write(all, 60, 4, 0b0101L)
        Bits.copy(camf, 56, all, 64, 56)
        Bits.copy(camf, 112, all, 140, 10)
        val parts = MutableList(8) { Bits.readInt(all, it * 20, 20) }
        parts[6] = parts.filterIndexed { i, _ -> i != 6 }.fold(0) { x, p -> x xor p }
        return parts
    }

    /** Fields of a warning as (value, bits), in the order of the specification */
    private fun camf(vararg fields: Pair<Int, Int>): ByteArray {
        val out = ByteArray(16)
        var at = 0
        for ((value, length) in fields) {
            Bits.write(out, at, length, value.toLong())
            at += length
        }
        assertEquals(Camf.SIZE_BITS, at)
        return out
    }

    private val example = camf(
        1 to 2, 300 to 9, 17 to 5, 65 to 7, 2 to 2, 1 to 1, 961 to 14, 2 to 2, 1 to 1, 2 to 3,
        21 to 5, 10 to 5, 65535 to 16, 0 to 17, 31 to 5, 0 to 5, 32 to 6, 3 to 2, 12345 to 15
    )

    @Test
    fun warning_isDecoded() {
        val decoder = GalileoServicesDecoder()
        val warning = send(decoder, warningParts(example), long = true).single() as EmergencyWarning
        assertEquals(5, warning.svn)
        assertEquals(Gst(1400, 14), warning.gst)
        val c = warning.camf
        assertEquals(Camf.Type.ALERT, c.type)
        assertEquals(300, c.countryCode)
        assertEquals(17, c.providerCode)
        assertEquals(65, c.hazardCode)
        assertEquals(Camf.Severity.SEVERE, c.severity)
        assertTrue(c.onsetNextWeek)
        // Monday 16:00
        assertEquals(16 * 60, c.onsetMinuteOfWeek)
        assertEquals(Camf.Duration.FROM_6_TO_12_HOURS, c.duration)
        assertTrue(c.nationalLibrary)
        assertEquals(3, c.libraryVersion)
        assertEquals(21, c.guidanceA)
        assertEquals(10, c.guidanceB)
        assertEquals(90.0, c.latitude, 1e-9)
        assertEquals(-180.0, c.longitude, 1e-9)
        assertEquals(2500.0, c.semiMajorAxisKm, 1e-6)
        assertEquals(0.2162, c.semiMinorAxisKm, 1e-6)
        assertEquals(0.0, c.azimuthDegrees, 1e-9)
        assertEquals(3, c.subjectCode)
        assertEquals(12345, c.detailBits)
        assertTrue(example.contentEquals(c.toByteArray()))
    }

    /** No warning may ever be shown from damaged bits: every single wrong bit is noticed */
    @Test
    fun warning_withAnyWrongBit_isRejected() {
        val parts = warningParts(example)
        for (part in 0 until 8) for (bit in 0 until 20) {
            val decoder = GalileoServicesDecoder()
            val damaged = parts.toMutableList().also { it[part] = it[part] xor (1 shl bit) }
            assertTrue(send(decoder, damaged, long = true).isEmpty())
            assertEquals(1, decoder.rejected)
        }
    }

    @Test
    fun messages_withLostPage_areDropped() {
        for (skip in 0 until 8) {
            val decoder = GalileoServicesDecoder()
            assertTrue(send(decoder, warningParts(example), long = true, skip = skip).isEmpty())
            assertEquals(0, decoder.rejected)
        }
    }

    /** A page delivered twice, or pages of other satellites in between, change nothing */
    @Test
    fun repeatedAndMixedPages() {
        val decoder = GalileoServicesDecoder()
        val parts = warningParts(example)
        val found = ArrayList<GalileoServiceMessage>()
        parts.forEachIndexed { i, p ->
            val field = ((if (i == 0) 1 else 0) shl 21) or (1 shl 20) or p
            for (svn in listOf(5, 7, 5)) {
                decoder.feed(svn, Gst(1400, 2 * i), page(field))?.let { found.add(it) }
            }
        }
        assertEquals(listOf(5, 7), found.map { it.svn })
    }

    @Test
    fun rescueReplies_servicesAndCheckBit() {
        // One bit set in the ID; the last bit of the last part is the check bit
        fun reply(code: Int, check: Int) = listOf(1, 0, 0, (code shl 16) or check)
        val decoder = GalileoServicesDecoder()
        fun service(code: Int, check: Int, at: Int) =
            (send(decoder, reply(code, check), false, from = Gst(1400, at)).singleOrNull()
                    as RescueReply?)?.service
        assertEquals(Service.ACKNOWLEDGEMENT, service(0b0001, 0, 0))
        assertEquals(Service.TEST, service(0b1111, 1, 30))
        assertEquals(Service.OTHER, service(0b0011, 1, 60))
        assertNull(service(0b0001, 1, 90))
        assertEquals(1, decoder.rejected)
    }

    /** The same reply has the same key in one session, but not in another one */
    @Test
    fun rescueReplies_keyIsForOneSessionOnly() {
        val parts = listOf(0x12345, 0x6789A, 0xBCDEF, 0xF0000)
        val even = parts.sumOf { Integer.bitCount(it) } % 2
        val reply = parts.dropLast(1) + (parts.last() or even)
        val decoder = GalileoServicesDecoder()
        fun key(d: GalileoServicesDecoder, svn: Int) =
            (send(d, reply, false, svn = svn).single() as RescueReply).key
        val key = key(decoder, 5)
        assertEquals(key, key(decoder, 7))
        // The salt is random: two of three sessions may agree by chance, but not all of them
        val others = List(3) { key(GalileoServicesDecoder(), 5) }
        assertNotEquals(setOf(key), others.toSet())
    }

    /** Pages without any message, as sent most of the time, and alert pages */
    @Test
    fun idleAndAlertPages_giveNothing() {
        val decoder = GalileoServicesDecoder()
        for (i in 0 until 20) assertNull(decoder.feed(5, Gst(1400, 2 * i), page(0x2AAAAA)))
        assertEquals(20, decoder.pagesRead)
        for (i in 20 until 40) {
            assertNull(decoder.feed(5, Gst(1400, 2 * i), page(0, alertPage = true)))
        }
        assertEquals(20, decoder.pagesRead)
        assertEquals(0, decoder.rejected)
    }

    /** Feeds one warning to [tracker] through complete pages */
    private fun warn(tracker: GalileoServicesTracker, camf: ByteArray, svn: Int, at: Int) =
        warningParts(camf).forEachIndexed { i, p ->
            val field = ((if (i == 0) 1 else 0) shl 21) or (1 shl 20) or p
            tracker.onPage(svn, Gst(1400, at + 2 * i), page(field), at * 1000L)
        }

    /** The example with another type (A1) */
    private fun ofType(type: Camf.Type) =
        example.copyOf().also { Bits.write(it, 0, 2, type.ordinal.toLong()) }

    @Test
    fun tracker_mergesUpdatesAndEndsWarnings() {
        val tracker = GalileoServicesTracker()
        warn(tracker, example, svn = 5, at = 0)
        warn(tracker, example, svn = 7, at = 30)
        val warning = tracker.state(60_000).warnings.single()
        assertEquals(setOf(5, 7), warning.satellites)
        assertEquals(30_000L, warning.lastElapsedMillis)
        assertEquals(1, tracker.state(60_000).activeWarnings.size)

        // The all-clear takes the place of the warning and isn't active itself
        warn(tracker, ofType(Camf.Type.ALL_CLEAR), svn = 5, at = 60)
        val state = tracker.state(90_000)
        assertEquals(Camf.Type.ALL_CLEAR, state.warnings.single().camf.type)
        assertTrue(state.activeWarnings.isEmpty())

        // A test never counts as a warning
        warn(tracker, ofType(Camf.Type.TEST), svn = 5, at = 90)
        assertTrue(tracker.state(120_000).activeWarnings.isEmpty())

        // Dropped a day after the last reception
        assertTrue(tracker.state(120_000 + 24 * 3600 * 1000L).warnings.isEmpty())
    }

    @Test
    fun camf_countriesAndInstructions() {
        fun withCountry(code: Int) =
            Camf(example.copyOf().also { Bits.write(it, 2, 9, code.toLong()) })
        assertEquals("AF", withCountry(0).countryIso)
        assertEquals("AT", withCountry(11).countryIso)
        assertEquals("FR", withCountry(74).countryIso)
        assertEquals("DE", withCountry(83).countryIso)
        assertEquals("IT", withCountry(108).countryIso)
        assertEquals("ZM", withCountry(248).countryIso)
        assertNull(withCountry(249).countryIso)
        assertNull(withCountry(500).countryIso)
        // National library in the example: the international texts don't apply
        assertEquals(false, Camf(example).knownInstructions)
        val international = example.copyOf().also { Bits.write(it, 42, 4, 0) }
        assertEquals(true, Camf(international).knownInstructions)
    }

    @Test
    fun pageReception_countsPerSatellite() {
        val reception = PageReception()
        // E05 sends every page for 10 minutes, E07 every fourth one for the last 4 minutes
        for (i in 0 until 300) {
            reception.add(5, Gst(1400, 2 * i))
            // Delivered twice: counted once
            reception.add(5, Gst(1400, 2 * i))
            if (i >= 180 && i % 4 == 0) reception.add(7, Gst(1400, 2 * i))
        }
        val (first, second) = reception.satellites()
        assertEquals(SatelliteReception(5, 150, 150), first)
        assertEquals(7, second.svn)
        assertEquals(25, second.percent)
        assertEquals(120, second.expected)
        // A satellite that's gone for 5 minutes is no longer listed
        for (i in 300 until 460) reception.add(5, Gst(1400, 2 * i))
        assertEquals(listOf(5), reception.satellites().map { it.svn })
    }

    @Test
    fun receptionHistory_minuteByMinute() {
        val history = ReceptionHistory()
        // Minute 0: E05 only in its second half; it isn't shown, as it's incomplete
        for (t in 30 until 60 step 2) history.add(5, Gst(1400, t), false)
        // Minute 1: all pages of E05. Minute 2: every second one, with the screen off
        for (t in 60 until 120 step 2) history.add(5, Gst(1400, t), false)
        for (t in 120 until 180 step 4) history.add(5, Gst(1400, t), true)
        // Nothing in minute 3; from minute 4 on E07 is received too
        for (t in 240 until 300 step 2) for (svn in listOf(5, 7)) {
            history.add(svn, Gst(1400, t), false)
            // Twice the same: counted once
            history.add(svn, Gst(1400, t), false)
        }
        history.add(5, Gst(1400, 300), false)
        val minutes = history.minutes()
        assertEquals(listOf(100, 50, 0, 100), minutes.map { it.percent })
        assertEquals(listOf(false, true, false, false), minutes.map { it.screenOff })
        assertEquals(3L, minutes.last().minute - minutes.first().minute)
        // After a long break it starts over
        history.add(5, Gst(1400, 3000), false)
        assertTrue(history.minutes().isEmpty())
    }

    /** Standing with the screen on, then walking with it off, then standing with it on again */
    @Test
    fun receptionHistory_minutesWithoutPages() {
        val history = ReceptionHistory()
        fun second(t: Int, page: Boolean, screenOff: Boolean, moving: Boolean) {
            if (page && t % 2 == 0) history.add(5, Gst(1400, t), screenOff)
            history.tick(Gst(1400, t).totalSeconds, screenOff, moving)
        }
        for (t in 0 until 180) second(t, page = true, screenOff = false, moving = false)
        for (t in 180 until 660) second(t, page = false, screenOff = true, moving = true)
        // The minutes without pages are there already, before the next page
        var minutes = history.minutes()
        assertEquals(listOf(100, 100) + List(7) { 0 }, minutes.map { it.percent })
        for (t in 660 until 780) second(t, page = true, screenOff = false, moving = false)
        second(785, page = false, screenOff = false, moving = false)
        minutes = history.minutes()
        assertEquals(listOf(100, 100) + List(8) { 0 } + listOf(100, 100), minutes.map { it.percent })
        // Not what the phone did when the next page arrived
        assertEquals((3L..10L).toList(), minutes.filter { it.screenOff }.map { it.minute % 1440 })
        assertEquals(minutes.filter { it.screenOff }, minutes.filter { it.moving })
        assertEquals((1L..12L).toList(), minutes.map { it.minute % 1440 })
    }

    @Test
    fun pageReception_goesDownWithoutPages() {
        val reception = PageReception()
        reception.advance(Gst(1400, 0).totalSeconds)
        assertTrue(reception.satellites().isEmpty())
        for (t in 0 until 300 step 2) reception.add(5, Gst(1400, t))
        // The page on its way isn't missing
        reception.advance(Gst(1400, 302).totalSeconds)
        assertEquals(100, reception.satellites().single().percent)
        for (t in 303..452) reception.advance(Gst(1400, t).totalSeconds)
        assertEquals(50, reception.satellites().single().percent)
        for (t in 453..900) reception.advance(Gst(1400, t).totalSeconds)
        assertEquals(SatelliteReception(5, 0, 150), reception.satellites().single())
        // With the next page of another satellite it's gone
        reception.add(7, Gst(1400, 900))
        assertEquals(listOf(7), reception.satellites().map { it.svn })
    }

    @Test
    fun mostlyMoving_isAboutTheLastMinutes() {
        fun state(vararg moving: Boolean) = GalileoServicesState(
            receptionHistory = moving.mapIndexed { i, m -> ReceptionMinute(i.toLong(), 0, false, m) }
        )
        assertTrue(!state().mostlyMoving)
        assertTrue(state(true).mostlyMoving)
        assertTrue(state(false, false, true, true, true).mostlyMoving)
        assertTrue(!state(true, true, true, true, false, false, false, true).mostlyMoving)
    }

    @Test
    fun receptionHistory_keepsThirtyMinutes() {
        val history = ReceptionHistory()
        for (t in 0 until 60 * 60 step 2) history.add(5, Gst(1400, t), false)
        assertEquals(ReceptionHistory.MINUTES, history.minutes().size)
        assertTrue(history.minutes().all { it.percent == 100 })
    }

    @Test
    fun receptionPercent_needsEnoughPages() {
        fun state(expected: Int) = GalileoServicesState(
            reception = listOf(SatelliteReception(5, expected / 2, expected))
        )
        assertNull(state(58).receptionPercent)
        assertEquals(50, state(60).receptionPercent)
    }

    private companion object {
        const val PIXEL8_TEST = 3
        const val PIXEL10_TEST = 22
        const val PIXEL10_ACK = 3
        const val PIXEL11_TEST = 13
    }
}
