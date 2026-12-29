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
package com.android.gpstest

import android.location.GnssNavigationMessage
import android.os.Build
import androidx.test.internal.runner.junit4.AndroidJUnit4ClassRunner
import com.android.gpstest.library.capabilities.SeenCapabilities
import com.android.gpstest.library.capabilities.SeenCapabilities.Companion.signalKey
import com.android.gpstest.library.model.GnssType
import com.android.gpstest.ui.HelpActivity
import com.android.gpstest.ui.knownissues.CapabilitiesScreen
import com.android.gpstest.util.UIUtils
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4ClassRunner::class)
class PrScreenshots {

    private val seen = SeenCapabilities(
        build = Build.FINGERPRINT, sinceMillis = 1_798_000_000_000, measurements = true,
        navTypes = setOf(
            GnssNavigationMessage.TYPE_GPS_L1CA, GnssNavigationMessage.TYPE_GAL_I,
            GnssNavigationMessage.TYPE_GLO_L1CA, GnssNavigationMessage.TYPE_BDS_D1
        ),
        adr = true, agc = true, nmea = true,
        signals = setOf(
            signalKey(GnssType.NAVSTAR, "L1"), signalKey(GnssType.NAVSTAR, "L5"),
            signalKey(GnssType.GALILEO, "E1"), signalKey(GnssType.GALILEO, "E5a"),
            signalKey(GnssType.GLONASS, "L1"), signalKey(GnssType.BEIDOU, "B1"),
            signalKey(GnssType.BEIDOU, "B1C"), signalKey(GnssType.BEIDOU, "B2a")
        ),
        signalsInFix = setOf(
            signalKey(GnssType.NAVSTAR, "L1"), signalKey(GnssType.NAVSTAR, "L5"),
            signalKey(GnssType.GALILEO, "E1"), signalKey(GnssType.GLONASS, "L1"),
            signalKey(GnssType.BEIDOU, "B1")
        )
    )

    @Test
    fun top() = shot("pr899-1-capabilities-top", 0)

    @Test
    fun middle() = shot("pr899-2-capabilities-signals-and-messages", 1)

    @Test
    fun bottom() = shot("pr899-3-capabilities-bottom", 6)

    private fun shot(name: String, swipes: Int) = Shots.compose(name, swipes) {
        CapabilitiesScreen(MutableStateFlow(seen), {}, {})
    }

    @Test
    fun help() = Shots.activity("pr899-4-help-list", HelpActivity::class.java) {
        UIUtils.createHelpDialog(it, {}, {}).show()
    }
}
