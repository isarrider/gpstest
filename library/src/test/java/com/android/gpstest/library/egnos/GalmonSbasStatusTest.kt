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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fork only: reading galmon's sbas.json */
class GalmonSbasStatusTest {

    /** In the format of galmon's navparse.cc (/sbas.json), shortened */
    private val json = """
        {
          "121": {"last-seen": 1765720000, "last-seen-s": 2, "last-type-0": 1700000000,
                  "last-type-0-s": 65720002, "health": "OK",
                  "perrecv": {"3": {"last-seen": 1765720000, "last-seen-s": 2},
                              "17": {"last-seen": 1765719999, "last-seen-s": 3}}},
          "123": {"last-seen": 1765720000, "last-seen-s": 1, "last-type-0": 1765720000,
                  "last-type-0-s": 1, "health": "DON'T USE",
                  "perrecv": {"3": {"last-seen": 1765720000, "last-seen-s": 1}}},
          "126": {"last-seen": 1700000000, "last-seen-s": 65720000, "health": "OK", "perrecv": {}},
          "5": {"last-seen-s": 1, "health": "OK"},
          "notaprn": {"last-seen-s": 1},
          "131": {"health": "OK"}
        }
    """.trimIndent()

    @Test
    fun parsesTheGeos() {
        val geos = GalmonSbasStatus.parse(json)
        // 5 isn't an SBAS PRN, "notaprn" isn't a number, 131 has no last-seen-s
        assertEquals(setOf(121, 123, 126), geos.keys)

        val g121 = geos.getValue(121)
        assertTrue(g121.ok)
        assertTrue(g121.heard)
        assertEquals(2, g121.receivers)

        // In test: Message Type 0
        assertFalse(geos.getValue(123).ok)

        // Not heard for a long time
        assertFalse(geos.getValue(126).heard)
        assertEquals(0, geos.getValue(126).receivers)
    }
}
