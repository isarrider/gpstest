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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The comparison on recorded phone logs, fed exactly as in the app */
class RepairComparisonTest {

    private val root = Bits.fromHex(GalileoKeys.MERKLE_ROOT)

    private fun compare(log: String, kroots: List<BuiltInKroot>): RepairComparisonState {
        val comparison = RepairComparison(
            root, GalileoKeys.builtInKeys(root), TimeSync.FULL, null, null, kroots
        )
        var state = RepairComparisonState()
        NavLogReplay.replay(log, kroots, comparison = comparison) {
            state = comparison.state(it.status())
        }
        return state
    }

    /** From the signal alone, this phone only gets the root key thanks to the repair */
    @Test
    fun pixel11Pro_withoutStoredKey_gainsAllSatellites() {
        val state = compare("/osnma/pixel11pro_gal_inav.txt", emptyList())
        assertTrue("$state", state.withRepair.isNotEmpty())
        assertEquals(emptyList<Int>(), state.withoutRepair)
        assertEquals(state.withRepair, state.gained)
        assertNotNull(state.firstWithSeconds)
        assertNull(state.firstWithoutSeconds)
    }

    /** With the built-in key both work: the repair must not make it worse or slower */
    @Test
    fun pixel11Pro_withBuiltInKey_isNotWorse() {
        val state = compare("/osnma/pixel11pro_gal_inav.txt", GalileoKeys.builtInKroots())
        println("COMPARE $state")
        assertTrue("$state", state.withoutRepair.isNotEmpty())
        assertTrue("$state", state.withRepair.containsAll(state.withoutRepair))
        assertTrue("$state", state.firstWithSeconds!! <= state.firstWithoutSeconds!!)
    }

    @Test
    fun gained_isOnlyWhatTheRepairAdds() {
        assertEquals(listOf(34), RepairComparisonState(listOf(7, 34), listOf(7)).gained)
        assertEquals(emptyList<Int>(), RepairComparisonState().gained)
    }
}
