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
package com.android.gpstest.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fork only: reading the builds CI publishes and deciding when to offer one */
class ForkReleasesTest {

    /** A release as GitHub's REST API returns it (only the fields that are read) */
    private fun release(
        tag: String,
        flavors: List<String> = listOf("google", "osmdroid"),
        body: String = "",
        draft: Boolean = false,
    ): String {
        val number = ForkReleases.buildNumber(tag)
        val assets = flavors.joinToString(",") { flavor ->
            val name = if (number != null) ForkReleases.apkName(flavor, number) else "$flavor.apk"
            """{"name":"$name","browser_download_url":"https://github.com/isarrider/gpstest/releases/download/$tag/$name"}"""
        }
        val escapedBody = body.replace("\n", "\\n")
        return """{"tag_name":"$tag","draft":$draft,"published_at":"2026-12-11T13:42:07Z",
            "html_url":"https://github.com/isarrider/gpstest/releases/tag/$tag",
            "body":"$escapedBody","assets":[$assets]}"""
    }

    private fun list(vararg releases: String) = releases.joinToString(",", "[", "]")

    @Test
    fun newestBuildPicksTheHighestNumberWithThisFlavorsApk() {
        val json = list(
            // Newest, but without an osmdroid APK (e.g. that build failed half way)
            release("build-420", flavors = listOf("google")),
            release("build-418", body = "Changes since build 415:\n\n- Fix A\n- Add B\n"),
            release("build-415"),
            // Not a build: ignored
            release("v3.11.0"),
            // Drafts are ignored
            release("build-999", draft = true),
        )
        val build = ForkReleases.newestBuild(json, "osmdroid")!!
        assertEquals(418, build.number)
        assertEquals(
            "https://github.com/isarrider/gpstest/releases/download/build-418/gpstest-osmdroid-build-418.apk",
            build.apkUrl
        )
        assertEquals(listOf("Fix A", "Add B"), build.notes)
        assertFalse(build.moreNotes)
        assertEquals("2026-12-11T13:42:07Z", build.publishedAt)

        // The Google flavor gets build 420
        assertEquals(420, ForkReleases.newestBuild(json, "google")!!.number)
    }

    @Test
    fun newestBuildIsIndependentOfTheOrder() {
        val json = list(release("build-415"), release("build-418"), release("build-416"))
        assertEquals(418, ForkReleases.newestBuild(json, "osmdroid")!!.number)
    }

    @Test
    fun noBuildsGivesNull() {
        assertNull(ForkReleases.newestBuild("[]", "osmdroid"))
        assertNull(ForkReleases.newestBuild(list(release("v3.11.0")), "osmdroid"))
    }

    @Test
    fun notesAreLimited() {
        val body = (1..9).joinToString("\n") { "- Commit $it" }
        val build = ForkReleases.newestBuild(list(release("build-7", body = body)), "osmdroid")!!
        assertEquals(ForkReleases.MAX_NOTES, build.notes.size)
        assertEquals("Commit 1", build.notes.first())
        assertTrue(build.moreNotes)
    }

    @Test
    fun buildNumberOnlyForBuildTags() {
        assertEquals(418, ForkReleases.buildNumber("build-418"))
        assertNull(ForkReleases.buildNumber("v3.11.0"))
        assertNull(ForkReleases.buildNumber("build-"))
        assertNull(ForkReleases.buildNumber("build-abc"))
    }

    @Test
    fun shouldOffer() {
        val b418 = ForkReleases.Build(418, "", "url", "page", emptyList(), false)
        // Newer than the installed build
        assertTrue(ForkReleases.shouldOffer(b418, installed = 415, skipped = 0, manual = false))
        // Same or older
        assertFalse(ForkReleases.shouldOffer(b418, installed = 418, skipped = 0, manual = false))
        assertFalse(ForkReleases.shouldOffer(b418, installed = 420, skipped = 0, manual = true))
        // Skipped: quiet on app start, offered when checking from Settings
        assertFalse(ForkReleases.shouldOffer(b418, installed = 415, skipped = 418, manual = false))
        assertTrue(ForkReleases.shouldOffer(b418, installed = 415, skipped = 418, manual = true))
        // A build newer than the skipped one is offered again
        assertTrue(ForkReleases.shouldOffer(b418, installed = 415, skipped = 417, manual = false))
        // Local build (0): any published build is newer
        assertTrue(ForkReleases.shouldOffer(b418, installed = 0, skipped = 0, manual = false))
        assertFalse(ForkReleases.shouldOffer(null, installed = 0, skipped = 0, manual = true))
    }

    @Test
    fun autoCheckDue() {
        val hour = 60 * 60 * 1000L
        val now = 100 * hour
        assertTrue(ForkReleases.autoCheckDue(now, lastCheckMillis = 0))
        assertFalse(ForkReleases.autoCheckDue(now, lastCheckMillis = now - 5 * hour))
        assertTrue(ForkReleases.autoCheckDue(now, lastCheckMillis = now - 6 * hour))
        // Clock set back to before the last check
        assertTrue(ForkReleases.autoCheckDue(now, lastCheckMillis = now + hour))
    }
}
