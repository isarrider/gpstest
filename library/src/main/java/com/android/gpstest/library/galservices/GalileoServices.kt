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
import com.android.gpstest.library.osnma.InavPage
import kotlin.math.pow

/**
 * Reads the two Galileo services that share the 22-bit "SAR/EWSS" field of every I/NAV page on
 * E1-B (Galileo OS SIS ICD issue 2.3, sections 4.3.8, 5.3 and 5.4):
 *
 * - Search and Rescue (SAR): the Return Link Message (RLM) tells a 406 MHz emergency beacon that
 *   its distress call was received. A short RLM takes 4 pages (8 seconds).
 * - Emergency Warning Satellite Service (EWSS): public warnings of civil protection authorities
 *   in the Common Alert Message Format (CAMF). A warning takes 8 pages (16 seconds).
 *
 * The field of each page is one part of a message:
 *
 *     | start bit (1) | short 0 / long 1 (1) | data (20) |
 *
 * The first part of a message has start bit 1, all others 0. Pages without any message have
 * start bit 1 too, so a message is only recognized by the 0 in the page after its first part.
 *
 * Neither service is covered by the OSNMA tags this app verifies, so the content is as received.
 *
 * This class is not thread safe: call it from a single thread.
 */
class GalileoServicesDecoder {

    /** Parts received so far of the message a satellite is sending */
    private class Assembly(val long: Boolean, first: Int, var lastGst: Gst) {
        val parts = arrayListOf(first)
    }

    private val assemblies = HashMap<Int, Assembly>()

    // Makes the keys of the messages meaningless outside of this session (see RescueReply.key)
    private val salt = java.security.SecureRandom().nextInt()

    /** Pages whose field was read, to show that the app is listening */
    var pagesRead = 0L
        private set

    /** Complete messages dropped because of a wrong check bit or an unknown format */
    var rejected = 0
        private set

    /**
     * Reads the field of [page], sent by satellite [svn] at [gst] (start of the page). The page
     * must have passed the CRC, which covers the field.
     *
     * @return the message completed by this page, or null
     */
    fun feed(svn: Int, gst: Gst, page: InavPage): GalileoServiceMessage? {
        val bits = page.toByteArray()
        // Alert pages carry no SAR/EWSS data (page type bit of the even or the odd part is 1)
        if (Bits.readInt(bits, EVEN_PAGE_TYPE_BIT, 1) != 0 ||
            Bits.readInt(bits, ODD_PAGE_TYPE_BIT, 1) != 0
        ) {
            assemblies.remove(svn)
            return null
        }
        pagesRead++
        val start = Bits.readInt(bits, FIELD_BIT, 1) == 1
        val long = Bits.readInt(bits, FIELD_BIT + 1, 1) == 1
        val data = Bits.readInt(bits, FIELD_BIT + 2, PART_BITS)

        if (start) {
            // First part of a message, or a page without any: the next page tells which
            assemblies[svn] = Assembly(long, data, gst)
            return null
        }
        val assembly = assemblies[svn] ?: return null
        val gap = gst.totalSeconds - assembly.lastGst.totalSeconds
        // The same page again (some phones deliver pages twice): nothing new
        if (gap == 0L) return null
        // The parts follow each other in consecutive pages: after a lost page the rest is useless
        if (gap != PAGE_SECONDS || long != assembly.long) {
            assemblies.remove(svn)
            return null
        }
        assembly.parts.add(data)
        assembly.lastGst = gst
        if (assembly.parts.size < (if (assembly.long) LONG_PARTS else SHORT_PARTS)) return null
        assemblies.remove(svn)
        val message = if (assembly.long) {
            decodeLong(svn, gst, assembly.parts)
        } else {
            decodeShort(svn, gst, assembly.parts)
        }
        if (message == null) rejected++
        return message
    }

    /**
     * Short RLM: beacon ID (60 bits), message code (4), parameters (16). The last parameter bit
     * makes the number of ones of all 80 bits even.
     */
    private fun decodeShort(svn: Int, gst: Gst, parts: List<Int>): GalileoServiceMessage? {
        if (parts.sumOf { Integer.bitCount(it) } % 2 != 0) return null
        val service = when (parts[3] ushr 16) {
            CODE_ACKNOWLEDGEMENT -> RescueReply.Service.ACKNOWLEDGEMENT
            CODE_TEST -> RescueReply.Service.TEST
            else -> RescueReply.Service.OTHER
        }
        return RescueReply(svn, gst, service, key = parts.fold(salt) { h, p -> h * 31 + p })
    }

    /**
     * Long message. Only EWSS uses it so far. The 160 bits are:
     *
     *     1-4 spare | 5-60 CAMF 1-56 | 61-64 message code | 65-120 CAMF 57-112 |
     *     121-140 check bits | 141-150 CAMF 113-122 | 151-160 spare
     *
     * Each check bit makes the number of ones in its column even over all 8 parts.
     */
    private fun decodeLong(svn: Int, gst: Gst, parts: List<Int>): GalileoServiceMessage? {
        if (parts[3] ushr 16 != CODE_EWSS) return null
        if (parts.fold(0) { x, p -> x xor p } != 0) return null
        val all = ByteArray(LONG_PARTS * PART_BITS / 8)
        parts.forEachIndexed { i, p -> Bits.write(all, i * PART_BITS, PART_BITS, p.toLong()) }
        val camf = ByteArray((Camf.SIZE_BITS + 7) / 8)
        Bits.copy(all, 4, camf, 0, 56)
        Bits.copy(all, 64, camf, 56, 56)
        Bits.copy(all, 140, camf, 112, 10)
        return EmergencyWarning(svn, gst, Camf(camf))
    }

    companion object {
        // Position in the 228-bit page (even part first, as in InavPage)
        private const val EVEN_PAGE_TYPE_BIT = 1
        private const val ODD_PAGE_TYPE_BIT = 115
        private const val FIELD_BIT = 172
        private const val PART_BITS = 20
        private const val SHORT_PARTS = 4
        private const val LONG_PARTS = 8
        private const val PAGE_SECONDS = 2L

        private const val CODE_ACKNOWLEDGEMENT = 0b0001
        private const val CODE_TEST = 0b1111
        private const val CODE_EWSS = 0b0101
    }
}

/** A complete message, received from satellite [svn]; [gst] is the time of its last page */
sealed class GalileoServiceMessage {
    abstract val svn: Int
    abstract val gst: Gst
}

/**
 * Galileo's answer to an emergency beacon.
 *
 * The beacon ID is left out on purpose: it can identify the owner of the beacon, who may be in
 * distress. [key] only serves to recognize the same message again, as each one is repeated and
 * sent by two satellites. It's different in every session and can't be turned back into the ID.
 */
class RescueReply internal constructor(
    override val svn: Int,
    override val gst: Gst,
    val service: Service,
    val key: Int
) : GalileoServiceMessage() {

    enum class Service {
        /** The distress call of a beacon was received */
        ACKNOWLEDGEMENT,
        /** Sent to check the service itself */
        TEST,
        /** Message code without a meaning so far */
        OTHER
    }
}

/** A public warning, not authenticated */
class EmergencyWarning internal constructor(
    override val svn: Int,
    override val gst: Gst,
    val camf: Camf
) : GalileoServiceMessage()

/**
 * Common Alert Message Format (EWSS CAMF specification), 122 bits. The numbers A1 to A18 are
 * those of the specification.
 */
class Camf internal constructor(private val bits: ByteArray) {

    /** A1 */
    enum class Type { TEST, ALERT, UPDATE, ALL_CLEAR }

    /** A5 */
    enum class Severity { UNKNOWN, MODERATE, SEVERE, EXTREME }

    /** A8, up to so many hours */
    enum class Duration { UNKNOWN, UP_TO_6_HOURS, FROM_6_TO_12_HOURS, FROM_12_TO_24_HOURS }

    val type: Type = Type.entries[read(0, 2)]
    /** A2 */
    val countryCode: Int = read(2, 9)
    /** A3: issuing authority within the country */
    val providerCode: Int = read(11, 5)
    /** A4: hazard category and type */
    val hazardCode: Int = read(16, 7)
    val severity: Severity = Severity.entries[read(23, 2)]
    /** A6: the onset is in the week after the current one */
    val onsetNextWeek: Boolean = read(25, 1) == 1
    /** A7: minutes since Monday 00:00 UTC, or null if not given (1 stands for 00:00) */
    val onsetMinuteOfWeek: Int? = read(26, 14).takeIf { it in 1..MINUTES_PER_WEEK }?.minus(1)
    val duration: Duration = Duration.entries[read(40, 2)]
    /** A9: the instructions are those of the country instead of the international ones */
    val nationalLibrary: Boolean = read(42, 1) == 1
    /** A10: 1 to 8 */
    val libraryVersion: Int = read(43, 3) + 1
    /** A11: one instruction from each of the two lists */
    val guidanceA: Int = read(46, 5)
    val guidanceB: Int = read(51, 5)
    /** A12, A13: center of the area in degrees */
    val latitude: Double = -90 + read(56, 16) * 180.0 / 65535
    val longitude: Double = -180 + read(72, 17) * 360.0 / 131071
    /** A14, A15: half the length and half the width of the area in km */
    val semiMajorAxisKm: Double = axisKm(read(89, 5))
    val semiMinorAxisKm: Double = axisKm(read(94, 5))
    /** A16: direction of the longer axis in degrees */
    val azimuthDegrees: Double = -90 + read(99, 6) * 180.0 / 64
    /** A17, A18: optional details, not decoded yet */
    val subjectCode: Int = read(105, 2)
    val detailBits: Int = read(107, 15)

    /** Test messages have their own type and their own hazard type */
    val isTest: Boolean get() = type == Type.TEST || hazardCode == HAZARD_TEST_ALERT

    /**
     * The instructions belong to the international library in the version this app knows (issue
     * 1.1 of the specification). Otherwise the codes may mean something else.
     */
    val knownInstructions: Boolean get() = !nationalLibrary && libraryVersion == 1

    /** Country as in ISO 3166-1 ("DE"), or null for an organization or an unknown code */
    val countryIso: String? get() = COUNTRIES.getOrNull(countryCode)

    /** From the same authority about the same hazard: an update or the all-clear of the other */
    fun concernsSameAs(other: Camf): Boolean = countryCode == other.countryCode &&
        providerCode == other.providerCode && hazardCode == other.hazardCode

    fun toByteArray(): ByteArray = bits.copyOf()

    /** The same warning, e.g. from another satellite */
    override fun equals(other: Any?): Boolean = other is Camf && bits.contentEquals(other.bits)

    override fun hashCode(): Int = bits.contentHashCode()

    private fun read(from: Int, length: Int) = Bits.readInt(bits, from, length)

    companion object {
        const val SIZE_BITS = 122

        /** "Other - test alert" */
        const val HAZARD_TEST_ALERT = 113

        /** Values of [countryCode] from 0 on (A2) */
        private val COUNTRIES = (
            "AF AL AQ DZ AS AD AO AG AZ AR AU AT BS BH BD AM BB BE BM BT BO BA BW BV BR BZ IO SB " +
            "VG BN BG MM BI BY KH CM CA CV KY CF LK TD CL CN TW CX CC CO KM YT CG CD CK CR HR CU " +
            "CY CZ BJ DK DM DO EC SV GQ ET ER EE FO FK GS FJ FI AX FR GF PF TF DJ GA GE GM PS DE " +
            "GH GI KI GR GL GD GP GU GT GN GY HT HM VA HN HK HU IS IN ID IR IQ IE IL IT CI JM JP " +
            "KZ JO KE KP KR KW KG LA LB LS LV LR LY LI LT LU MO MG MW MY MV ML MT MQ MR MU MX MC " +
            "MN MD ME MS MA MZ OM NA NR NP NL CW AW SX BQ NC VU NZ NI NE NG NU NF NO MP UM FM MH " +
            "PW PK PA PG PY PE PH PN PL PT GW TL PR QA RE RO RU RW BL SH KN AI LC MF PM VC SM ST " +
            "SA SN RS SC SL SG SK VN SI SO ZA ZW ES SS SD EH SR SJ SZ SE CH SY TJ TH TG TK TO TT " +
            "AE TN TR TM TC TV UG UA MK EG GB GG JE IM TZ US VI BF UY UZ VE WF WS YE ZM"
        ).split(' ')

        private const val MINUTES_PER_WEEK = 7 * 24 * 60
        private const val MIN_AXIS_KM = 0.2162
        private const val MAX_AXIS_KM = 2500.0

        /** The 32 lengths are spaced logarithmically from 216.2 m to 2500 km */
        private fun axisKm(code: Int) = MIN_AXIS_KM * (MAX_AXIS_KM / MIN_AXIS_KM).pow(code / 31.0)
    }
}
