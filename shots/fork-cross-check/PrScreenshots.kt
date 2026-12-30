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

import android.location.Location
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.PreviewActivity
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.internal.runner.junit4.AndroidJUnit4ClassRunner
import androidx.test.platform.app.InstrumentationRegistry
import com.android.gpstest.library.data.EgnosUiState
import com.android.gpstest.library.data.OsnmaUiState
import com.android.gpstest.library.data.PhoneSbasStats
import com.android.gpstest.library.egnos.SbasUsageState
import com.android.gpstest.library.egnos.SbasUsageTracker
import com.android.gpstest.library.galservices.Camf
import com.android.gpstest.library.galservices.GalileoServicesState
import com.android.gpstest.library.galservices.ReceivedWarning
import com.android.gpstest.library.galservices.ReceptionMinute
import com.android.gpstest.library.galservices.RescueReply
import com.android.gpstest.library.galservices.SatelliteReception
import com.android.gpstest.library.data.FixState
import com.android.gpstest.library.model.DilutionOfPrecision
import com.android.gpstest.library.model.GnssType
import com.android.gpstest.library.model.SatelliteMetadata
import com.android.gpstest.library.model.SatelliteStatus
import com.android.gpstest.library.model.SbasType
import com.android.gpstest.library.orbit.OrbitCheckState
import com.android.gpstest.library.orbit.OrbitSystem
import com.android.gpstest.library.orbit.PositionCheckState
import com.android.gpstest.library.orbit.PositionReference
import com.android.gpstest.library.orbit.SystemPositionsState
import com.android.gpstest.library.osnma.Gst
import com.android.gpstest.library.osnma.HashFunction
import com.android.gpstest.library.osnma.MacFunction
import com.android.gpstest.library.osnma.OrbitBlock
import com.android.gpstest.library.osnma.OrbitRepairState
import com.android.gpstest.library.osnma.OsnmaEngine
import com.android.gpstest.library.osnma.OsnmaOptimizationStats
import com.android.gpstest.library.osnma.OsnmaStatistics
import com.android.gpstest.library.osnma.RepairComparisonState
import com.android.gpstest.library.osnma.SatelliteAuthStatus
import com.android.gpstest.library.osnma.SatelliteOrbitBlocks
import com.android.gpstest.library.osnma.TeslaChain
import com.android.gpstest.library.osnma.TeslaKeyInfo
import com.android.gpstest.library.signalcheck.CrossAltitude
import com.android.gpstest.library.signalcheck.CrossCheckResult
import com.android.gpstest.library.signalcheck.CrossCheckState
import com.android.gpstest.library.signalcheck.CrossMovement
import com.android.gpstest.library.signalcheck.CrossPosition
import com.android.gpstest.library.signalcheck.CrossTime
import com.android.gpstest.library.signalcheck.Motion
import com.android.gpstest.library.signalcheck.SignalCheckSection
import com.android.gpstest.library.signalcheck.SignalStrengthState
import com.android.gpstest.library.signalcheck.VerifiedSeal
import com.android.gpstest.library.util.ColorTheme
import com.android.gpstest.ui.signalcheck.SignalCheckCard
import com.android.gpstest.ui.signalcheck.SignalCheckDetails
import com.android.gpstest.ui.signalcheck.SignalCheckOverviewContent
import com.android.gpstest.ui.signalcheck.SignalCheckStates
import com.android.gpstest.ui.status.CrossCheckAnswer
import com.android.gpstest.ui.status.CrossCheckExplanationCard
import com.android.gpstest.ui.status.CrossPositionCard
import com.android.gpstest.ui.status.FixSeals
import com.android.gpstest.ui.status.GalileoAnswer
import com.android.gpstest.ui.status.GalileoExplanationCard
import com.android.gpstest.ui.status.GalileoRepairedCard
import com.android.gpstest.ui.status.GalileoTechnicalCard
import com.android.gpstest.ui.status.GalileoVerifiedCard
import com.android.gpstest.ui.status.LocationCard
import com.android.gpstest.ui.status.OtherSystemsAnswer
import com.android.gpstest.ui.status.PositionAndTimeCard
import com.android.gpstest.ui.status.SbasScreen
import com.android.gpstest.ui.status.SignalStrengthCard
import com.android.gpstest.ui.status.SystemPositionsCard
import com.android.gpstest.ui.status.previewLocation
import com.android.gpstest.ui.theme.AppTheme
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Draws the Signal check card and screen with made-up data in both themes, so it's noticed if they
 * crash, and saves screenshots to /sdcard/Download/gpstest-screenshots. CI keeps them as the
 * artifact "screenshots".
 */
@RunWith(AndroidJUnit4ClassRunner::class)
class PrScreenshots {

    private val now = SystemClock.elapsedRealtime()

    @Test
    fun realSensors() = CrossCheckRepositoryTest().readsTheSensorsAndStartsAnew()

    private val services = GalileoServicesState(
        pagesRead = 589,
        reception = listOf(
            SatelliteReception(7, 62, 150), SatelliteReception(29, 53, 150),
            SatelliteReception(27, 18, 150), SatelliteReception(36, 6, 150)
        ),
        receptionHistory = (0L until 24L).map { i ->
            val percent = if (i in 9..15) (i % 3).toInt() * 7 else 35 + (i * 37 % 60).toInt()
            ReceptionMinute(i, percent, screenOff = i in 9..15, moving = i in 10..17)
        },
        replies = mapOf(RescueReply.Service.TEST to 3),
        lastReplySvn = 27,
        lastReplyElapsedMillis = now
    )

    /** A severe flood from Austria for 6 to 12 hours, as a real warning would be encoded */
    private val warning = ReceivedWarning(
        Camf(
            encode(
                1 to 2, 11 to 9, 1 to 5, 68 to 7, 2 to 2, 0 to 1, 2_400 to 14, 2 to 2, 0 to 1,
                0 to 3, 1 to 5, 14 to 5, 50_244 to 16, 71_500 to 17, 18 to 5, 14 to 5, 32 to 6,
                0 to 2, 0 to 15
            )
        ),
        setOf(7, 29), now
    )

    private fun encode(vararg fields: Pair<Int, Int>): ByteArray {
        val bits = fields.joinToString("") { (value, length) ->
            value.toString(2).padStart(length, '0')
        }.padEnd(128, '0')
        return ByteArray(16) { bits.substring(it * 8, it * 8 + 8).toInt(2).toByte() }
    }

    private val osnma = OsnmaUiState(
        inavPagesReceived = 589, inavSeenBefore = true, clockOffsetSeconds = 0,
        verifiedUtcMillis = 1_798_553_556_000, phoneClockOffsetMillis = 230
    )
    private val matching = PositionCheckState(
        PositionCheckState.Result.MATCHES, listOf(7, 27, 29, 36), 14.0, 22.0, 25.0
    )
    private val orbits = OrbitCheckState(
        mapOf(OrbitSystem.GALILEO to 6, OrbitSystem.GPS to 9, OrbitSystem.BEIDOU to 8), 12, 0.09
    )
    private val sbas = listOf(
        SatelliteStatus(136, GnssType.SBAS, 34f, true, true, false, 160f, 33f)
            .apply { sbasType = SbasType.EGNOS }
    )

    private val somewhere = Location("test").apply {
        latitude = 45.0
        longitude = 10.0
        time = 1
    }

    fun shortCard() = inAllThemes("card") {
        Column(modifier = Modifier.padding(vertical = 40.dp)) {
            SignalCheckCard(osnma, services, matching, orbits, sbas) {}
            // Problems first
            SignalCheckCard(
                osnma,
                services.copy(warnings = listOf(warning)),
                PositionCheckState(PositionCheckState.Result.DIFFERS, listOf(7, 27, 29, 36), 2_986.0),
                orbits, sbas
            ) {}
        }
    }

    /** The overview on a normal day, and with everything that can go wrong */
    @Test
    fun overview() = inAllThemes("overview") {
        SignalCheckOverviewContent(states(verified, services, matching), {}) {}
    }

    fun overviewProblem() = inAllThemes("overview-problem") {
        SignalCheckOverviewContent(
            states(verified, services.copy(warnings = listOf(warning)), differing), {}
        ) {}
    }

    fun detailsGalileo() = inAllThemes("galileo") {
        SignalCheckDetails(
            SignalCheckSection.GALILEO, states(verified, services, matching)
        ) {}
    }

    /** What's further down on the Galileo screen: a screenshot only shows its beginning */
    fun detailsGalileoVerified() = inAllThemes("galileo-verified") {
        LazyColumn(modifier = Modifier.padding(vertical = 40.dp)) {
            item { GalileoVerifiedCard(verified) }
        }
    }

    fun detailsGalileoTechnical() = inAllThemes("galileo-technical") {
        LazyColumn { item { GalileoTechnicalCard(verified) } }
    }

    fun detailsGalileoMeaning() = inAllThemes("galileo-meaning") {
        LazyColumn(modifier = Modifier.padding(vertical = 40.dp)) {
            item { GalileoExplanationCard() }
        }
    }

    /** Nothing verified yet */
    fun galileoAnswers() = inAllThemes("galileo-answers") {
        LazyColumn(modifier = Modifier.padding(vertical = 40.dp)) {
            item { GalileoAnswer(osnma, PositionCheckState()) }
            item { GalileoVerifiedCard(osnma) }
            item { GalileoRepairedCard(null, null) }
        }
    }

    fun detailsPositionAndTime() = inAllThemes("galileo-position-time") {
        LazyColumn(modifier = Modifier.padding(vertical = 40.dp)) {
            item { PositionAndTimeCard(verified, matching) }
            item { PositionAndTimeCard(osnma.copy(phoneClockOffsetMillis = 4_200), differing) }
        }
    }

    /** The seals in the fix card: checked, not checked yet, and doesn't fit */
    fun fixCard() = inAllThemes("fix-card") {
        Column(modifier = Modifier.padding(vertical = 40.dp)) {
            VerifiedSeal.values().forEach {
                LocationCard(
                    previewLocation(), "5s", 1.4, DilutionOfPrecision(1.0, 2.0, 3.0),
                    SatelliteMetadata(), FixState.Acquired, seals = FixSeals(it, it)
                )
            }
        }
    }

    fun detailsOtherSystems() = inAllThemes("other-systems") {
        SignalCheckDetails(
            SignalCheckSection.OTHER_SYSTEMS, states(verified, services, matching)
        ) {}
    }

    /** GPS forged, and everything about its signals unusual */
    fun detailsOtherSystemsForged() = inAllThemes("other-systems-forged") {
        LazyColumn {
            item { OtherSystemsAnswer(forged, orbits, unusual) }
            item { SystemPositionsCard(forged) }
            item { SignalStrengthCard(unusual) }
        }
    }

    private val fitting = SystemPositionsState(
        PositionReference.GALILEO,
        mapOf(
            OrbitSystem.GPS to
                PositionCheckState(PositionCheckState.Result.MATCHES, (1..9).toList(), 8.0),
            OrbitSystem.BEIDOU to
                PositionCheckState(PositionCheckState.Result.MATCHES, (20..26).toList(), 7.0)
        )
    )
    private val forged = SystemPositionsState(
        PositionReference.GALILEO,
        fitting.systems + (
            OrbitSystem.GPS to
                PositionCheckState(PositionCheckState.Result.DIFFERS, (1..9).toList(), 2_986.0)
            )
    )
    private val usual = SignalStrengthState(gainChangeDb = 0.6, spreadDb = 6.9, satellites = 15)
    private val unusual = SignalStrengthState(-18.0, 0.7, 15, strongSignal = true, tooEven = true)

    private val crossFits = CrossCheckState(
        CrossPosition(CrossCheckResult.MATCHES, 18.0, 4.0, 25.0),
        CrossMovement(CrossCheckResult.MATCHES, 1.3, Motion.MOVING, 2.1),
        CrossAltitude(CrossCheckResult.MATCHES, 14.0, 12.0, 299),
        CrossTime(CrossCheckResult.MATCHES, 120)
    )
    private val crossDiffers = CrossCheckState(
        CrossPosition(CrossCheckResult.DIFFERS, 4_230.0, 5.0, 30.0),
        CrossMovement(CrossCheckResult.DIFFERS, 14.4, Motion.STILL, 0.01),
        CrossAltitude(CrossCheckResult.MATCHES, 1.0, -2.0, 299),
        CrossTime(CrossCheckResult.UNAVAILABLE)
    )

    @Test
    fun detailsCrossCheck() = inAllThemes("cross-check") {
        SignalCheckDetails(
            SignalCheckSection.CROSS_CHECK, states(verified, services, matching)
        ) {}
    }

    /** A forged drive while the phone lies on the table, without a network for the time */
    @Test
    fun detailsCrossCheckForged() = inAllThemes("cross-check-forged") {
        SignalCheckDetails(
            SignalCheckSection.CROSS_CHECK, states(osnma, services, PositionCheckState(), crossDiffers)
        ) {}
    }

    @Test
    fun overviewCrossCheckForged() = inAllThemes("overview-cross-check") {
        SignalCheckOverviewContent(
            states(osnma, services, PositionCheckState(), crossDiffers), {}
        ) {}
    }

    /** One hint, a phone without a barometer, nothing yet, and the explanations */
    @Test
    fun crossCheckAnswers() = inAllThemes("cross-check-answers") {
        val hint = crossFits.copy(movement = crossDiffers.movement, altitude = null)
        LazyColumn(modifier = Modifier.padding(vertical = 40.dp)) {
            item { CrossCheckAnswer(hint) }
            item { CrossCheckAnswer(CrossCheckState()) }
            item { CrossPositionCard(CrossPosition(CrossCheckResult.UNAVAILABLE)) }
            item { CrossCheckExplanationCard(crossFits) }
        }
    }

    fun detailsWarnings() = inAllThemes("details-warnings") {
        SignalCheckDetails(
            SignalCheckSection.WARNINGS,
            states(verified, services.copy(warnings = listOf(warning)), matching)
        ) {}
    }

    /** 30 minutes: first nothing, then received, then used with a gap */
    private val sbasUsage = SbasUsageTracker().run {
        for (second in 0L until 1_800L) {
            val received = second > 300
            val used = second > 600 && second !in 1_200..1_380
            add(second * 1_000, hasFix = true, received = received, used = used)
        }
        state
    }

    fun detailsSbas() = inAllThemes("sbas") {
        SignalCheckDetails(
            SignalCheckSection.CORRECTION, states(verified, services, matching)
        ) {}
    }

    /** Nothing received: what's for this place, further down the details and explanations */
    fun detailsSbasNone() = inAllThemes("sbas-none") {
        LazyColumn(state = LazyListState(0, 900)) {
            item {
                SbasScreen(
                    EgnosUiState(), emptyList(), PhoneSbasStats(), SbasUsageState(), somewhere
                )
            }
        }
    }

    private fun satellite(svn: Int) = SatelliteAuthStatus(
        svn = svn, transmitsOsnma = true, cedAuthBits = 40, cedAuthGst = null, cedCurrent = true,
        cedRepaired = true, timingAuthBits = 0, timingAuthGst = null, tagsOk = 1, tagsFailed = 0,
        lastFailureGst = null, lastPageGst = null
    )

    private val differing =
        PositionCheckState(PositionCheckState.Result.DIFFERS, listOf(7, 27, 29, 36), 2_986.0)

    /** The results of the October log of a Pixel 8 Pro, with made-up satellites */
    private val orbitRepair = OrbitRepairState(
        12, 7, 50, 1, 5, 1,
        listOf(
            blocks(7, "RRRR", "RRMR"), blocks(27, "RBRB", "RMRM"),
            blocks(29, "BRBB", "MRRR"), blocks(36, "MRMM", "RMMM")
        )
    )

    private fun blocks(svn: Int, data: String, repair: String): SatelliteOrbitBlocks {
        fun read(s: String) = s.map {
            when (it) {
                'R' -> OrbitBlock.RECEIVED
                'B' -> OrbitBlock.REBUILT
                else -> OrbitBlock.MISSING
            }
        }
        return SatelliteOrbitBlocks(svn, read(data), read(repair))
    }

    /** OSNMA with four verified satellites, two of them only thanks to the repair */
    private val verified: OsnmaUiState by lazy {
        val gst = Gst(1426, 226_000)
        val status = OsnmaEngine(null).status()
        osnma.copy(
            status = status.copy(
                gst = gst,
                teslaKey = TeslaKeyInfo(
                    TeslaChain(1, HashFunction.SHA_256, MacFunction.HMAC_SHA_256, 16, 40, 27, 0L),
                    gst
                ),
                statistics = OsnmaStatistics(osnmaPages = 589),
                satellites = listOf(7, 27, 29, 36).map { satellite(it) },
                repairs = OsnmaOptimizationStats(rsWordsRecovered = 12, dsmHeadersInferred = 5)
            ),
            repairComparison = RepairComparisonState(
                listOf(7, 27, 29, 36), listOf(7, 27), 102, 318, orbitRepair
            )
        )
    }

    private fun states(
        osnma: OsnmaUiState, services: GalileoServicesState, position: PositionCheckState,
        cross: CrossCheckState = crossFits
    ) = SignalCheckStates(
        osnma, services, orbits, position, somewhere, sbas, EgnosUiState(), PhoneSbasStats(),
        sbasUsage, fitting, usual, cross
    )

    private fun inAllThemes(name: String, content: @Composable () -> Unit) {
        for (theme in listOf(ColorTheme.LIGHT, ColorTheme.DARK)) {
            ActivityScenario.launch(PreviewActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        AppTheme(theme) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colors.background)
                            ) { content() }
                        }
                    }
                }
                InstrumentationRegistry.getInstrumentation().waitForIdleSync()
                // The software-rendered emulator needs a moment for the first frame
                SystemClock.sleep(2_000)
                shell("mkdir -p $FOLDER")
                shell("screencap -p $FOLDER/gs-$name-1-${theme.name.lowercase()}.png")
                if (name == "cross-check") {
                    for (i in 2..3) {
                        shell("input swipe 500 1500 500 500 600")
                        SystemClock.sleep(1_500)
                        shell("screencap -p $FOLDER/gs-$name-$i-${theme.name.lowercase()}.png")
                    }
                }
            }
        }
    }

    private fun shell(command: String) {
        val output = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand(command)
        // Reading to the end waits until the command is done
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }

    private companion object {
        const val FOLDER = "/sdcard/Download/gpstest-screenshots"
    }
}
