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

import com.android.gpstest.library.model.SbasType

/**
 * The SBAS GEOs by PRN: which SBAS system each PRN belongs to, and the satellite's name and
 * orbital position.
 *
 * Source: "L1 C/A PRN Code Assignments", January 2026 edition, published by the US government at
 * https://www.gps.gov/technical/prn-codes (direct link:
 * https://www.gps.gov/sites/default/files/2026-02/L1CA-PRN-code-assignments-2026-Jan_2.pdf).
 * The list changes about once a year; to update, replace [geos] with the PRNs 120-158 of the
 * newest edition and adjust [SOURCE].
 *
 * Only assigned PRNs are listed; reserved and unallocated ones (126, 146, 149, 151-157 in this
 * edition) are unknown. Which GEO of a system is operational or in test isn't in the list, and
 * changes more often, so it isn't kept here: a GEO in test broadcasts Message Type 0 ("don't
 * use"), which [EgnosAccumulator] reports.
 */
object SbasSatellites {

    /** The edition of the PRN list [geos] is taken from, shown nowhere, for reference */
    const val SOURCE = "gps.gov L1 C/A PRN Code Assignments, Jan 2026"

    data class Geo(
        val prn: Int,
        val system: SbasType,
        /** Satellite name, or null if the list doesn't name one yet */
        val name: String?,
        /** Orbital position, e.g. "5° W", or a range if the slot isn't decided yet */
        val position: String
    ) {
        /** [position] in degrees east (west is negative), or null if it isn't decided yet */
        val longitude: Double?
            get() = LONGITUDE.matchEntire(position)?.destructured?.let { (degrees, side) ->
                degrees.toDouble() * if (side == "W") -1 else 1
            }
    }

    private val LONGITUDE = Regex("""([0-9.]+)° ([EW])""")

    private val geos = listOf(
        // ASECNA's SBAS for Africa and the Indian Ocean (ANGA): satellite and slot not decided yet
        Geo(120, SbasType.ANGA, null, "20° W–55° E"),
        Geo(121, SbasType.EGNOS, "Eutelsat 5WB", "5° W"),
        Geo(122, SbasType.SOUTHPAN, "Inmarsat 4F2", "143.5° E"),
        Geo(123, SbasType.EGNOS, "Astra 5B", "31.5° E"),
        Geo(124, SbasType.SOUTHPAN, "Inmarsat 4F1", "178° E"),
        Geo(125, SbasType.SDCM, "Luch-5B", "16° W"),
        Geo(127, SbasType.GAGAN, "GSAT-8", "55° E"),
        Geo(128, SbasType.GAGAN, "GSAT-10", "83° E"),
        Geo(129, SbasType.MSAS, "QZS-6", "90.5° E"),
        // BDSBAS (BeiDou SBAS), called SNAS in GPSTest
        Geo(130, SbasType.SNAS, "BDSBAS G1", "140° E"),
        Geo(131, SbasType.WAAS, "Eutelsat 117 West B", "117° W"),
        Geo(132, SbasType.GAGAN, "GSAT-15", "93.5° E"),
        Geo(133, SbasType.WAAS, "SES-15", "129° W"),
        Geo(134, SbasType.KASS, "MEASAT-3D", "91.5° E"),
        Geo(135, SbasType.WAAS, "Galaxy 30", "125° W"),
        Geo(136, SbasType.EGNOS, "SES-5", "5° E"),
        Geo(137, SbasType.MSAS, "QZS-3", "127° E"),
        Geo(138, SbasType.WAAS, "GEO 8", "117° W"),
        Geo(139, SbasType.MSAS, "QZS-7", "175° W"),
        Geo(140, SbasType.SDCM, "Luch-5V", "95° E"),
        Geo(141, SbasType.SDCM, "Luch-5A", "167° E"),
        Geo(142, SbasType.KASS, "Koreasat 116N", "116° E"),
        Geo(143, SbasType.SNAS, "BDSBAS G3", "110.5° E"),
        Geo(144, SbasType.SNAS, "BDSBAS G2", "80° E"),
        Geo(145, SbasType.PAK_SBAS, "PakSat-MM1", "38.2° E"),
        Geo(147, SbasType.ANGA, null, "20° W–55° E"),
        Geo(148, SbasType.A_SBAS, "Alcomsat-1", "24.8° W"),
        Geo(150, SbasType.EGNOS, "Hot Bird 13G", "13° E"),
        Geo(158, SbasType.UK_SBAS, "Inmarsat 3F5", "53.9° W")
    ).associateBy { it.prn }

    /** The GEO with this PRN, or null if the PRN isn't assigned */
    fun geo(prn: Int): Geo? = geos[prn]

    /** The SBAS system of this PRN, [SbasType.UNKNOWN] if it isn't assigned */
    fun system(prn: Int): SbasType = geos[prn]?.system ?: SbasType.UNKNOWN

    /** The PRNs of all GEOs of [system] */
    fun prnsOf(system: SbasType): Set<Int> =
        geos.values.filter { it.system == system }.map { it.prn }.toSet()
}
