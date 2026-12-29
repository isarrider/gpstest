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

import android.os.Build
import androidx.test.internal.runner.junit4.AndroidJUnit4ClassRunner
import com.android.gpstest.library.data.OsnmaUiState
import com.android.gpstest.library.osnma.InavLayout
import com.android.gpstest.library.osnma.IssueResult
import com.android.gpstest.library.osnma.IssueState
import com.android.gpstest.library.osnma.KnownIssue
import com.android.gpstest.library.osnma.KnownIssuesHistory
import com.android.gpstest.ui.HelpActivity
import com.android.gpstest.ui.knownissues.KnownIssuesScreen
import com.android.gpstest.util.UIUtils
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4ClassRunner::class)
class PrScreenshots {

    /** As a Pixel 8 Pro shows them, with the results of an earlier build for one */
    private val issues = OsnmaUiState(
        inavPagesReceived = 2_318, inavSeenBefore = true, dataLayout = InavLayout.SHIFTED_4,
        knownIssueResults = mapOf(
            KnownIssue.SHIFTED_LAYOUT to IssueResult(IssueState.DETECTED, 2_318, 2_318),
            KnownIssue.REPACKED_LAYOUT to IssueResult(IssueState.NOT_SEEN, 2_318),
            KnownIssue.MISSING_PAGES to IssueResult(IssueState.DETECTED, 164, 37),
            KnownIssue.REPEATED_PAGES to IssueResult(IssueState.NOT_SEEN, 2_318),
            KnownIssue.LAST_PAGE_NEXT_SUBFRAME to IssueResult(IssueState.NOT_SEEN, 97),
            KnownIssue.MESSAGE_IDS_NOT_SUBFRAMES to IssueResult(IssueState.NOT_CHECKED, 4)
        ),
        knownIssuesHistory = KnownIssuesHistory(
            build = Build.FINGERPRINT, buildSinceMillis = 1_798_000_000_000,
            detected = setOf(KnownIssue.SHIFTED_LAYOUT, KnownIssue.MISSING_PAGES),
            detectedBefore = setOf(KnownIssue.MESSAGE_IDS_NOT_SUBFRAMES)
        )
    )

    @Test
    fun top() = Shots.compose("pr894-1-known-issues-top") {
        KnownIssuesScreen(MutableStateFlow(issues)) {}
    }

    @Test
    fun bottom() = Shots.compose("pr894-2-known-issues-scrolled", swipes = 2) {
        KnownIssuesScreen(MutableStateFlow(issues)) {}
    }

    @Test
    fun osnmaOff() = Shots.compose("pr894-3-notice-osnma-turned-off") {
        KnownIssuesScreen(MutableStateFlow(issues.copy(enabled = false))) {}
    }

    @Test
    fun help() = Shots.activity("pr894-4-help-list", HelpActivity::class.java) {
        UIUtils.createHelpDialog(it) {}.show()
    }
}
