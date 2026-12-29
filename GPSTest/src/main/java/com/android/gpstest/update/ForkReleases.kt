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

import org.json.JSONArray

/**
 * Fork only (isarrider/gpstest): the builds that CI publishes as GitHub pre-releases, and the
 * rules for when the app offers one.
 *
 * Every push to all-features builds the app with the GitHub Actions run number as its build number
 * ([com.android.gpstest.BuildConfig.FORK_BUILD]) and publishes it as a pre-release tagged
 * `build-<number>`, with the APK attached (`gpstest-<flavor>-build-<number>.apk`,
 * after build 278 only for the osmdroid flavor) and the commit titles since the previous build as its description (one `- title` line each).
 * See the "Publish the build as a pre-release" step in .github/workflows/android.yml.
 *
 * This file has no Android dependencies apart from org.json, so it's covered by unit tests
 * (ForkReleasesTest); the network request and the dialog are in [ForkUpdateChecker].
 */
object ForkReleases {

    /** The repository whose releases are checked */
    const val REPO = "isarrider/gpstest"

    /**
     * GitHub's REST endpoint for the newest releases. Not `releases/latest`: that one leaves out
     * pre-releases, and every build is published as one. Needs no sign-in; without one GitHub
     * allows 60 requests per hour per IP address, far more than the check uses (see
     * [AUTO_CHECK_INTERVAL_MILLIS]).
     */
    const val RELEASES_URL = "https://api.github.com/repos/$REPO/releases?per_page=10"

    /** Tag of a published build: `build-` followed by the build number */
    private const val TAG_PREFIX = "build-"

    /** How often the check on app start runs at most: every 6 hours */
    const val AUTO_CHECK_INTERVAL_MILLIS = 6 * 60 * 60 * 1000L

    /** At most this many "What's new" lines are shown in the dialog */
    const val MAX_NOTES = 6

    /** One published build */
    data class Build(
        /** Build number (the GitHub Actions run number of the build) */
        val number: Int,
        /** When it was published, as GitHub gives it (ISO 8601, UTC), e.g. 2026-12-11T13:42:07Z */
        val publishedAt: String,
        /** Direct download link of the APK for this app's map flavor */
        val apkUrl: String,
        /** The release page on GitHub, used if the build has no APK for this flavor */
        val pageUrl: String,
        /** The commit titles since the previous build, at most [MAX_NOTES] */
        val notes: List<String>,
        /** True if the description had more lines than [notes] holds */
        val moreNotes: Boolean,
    )

    /**
     * Reads GitHub's list of releases ([RELEASES_URL]) and returns the newest published build
     * that has an APK for [flavor] ("osmdroid" or "google"), or null if there is none.
     * Drafts, releases with other tags and releases without that APK are skipped.
     */
    fun newestBuild(releasesJson: String, flavor: String): Build? {
        val releases = JSONArray(releasesJson)
        var newest: Build? = null
        for (i in 0 until releases.length()) {
            val release = releases.getJSONObject(i)
            if (release.optBoolean("draft", false)) continue
            val number = buildNumber(release.optString("tag_name")) ?: continue
            if (newest != null && number <= newest.number) continue

            // The APK for this flavor, e.g. gpstest-osmdroid-build-418.apk
            val assets = release.optJSONArray("assets") ?: JSONArray()
            var apkUrl: String? = null
            for (j in 0 until assets.length()) {
                val asset = assets.getJSONObject(j)
                val name = asset.optString("name")
                if (name == apkName(flavor, number)) {
                    apkUrl = asset.optString("browser_download_url").takeIf { it.isNotEmpty() }
                }
            }
            if (apkUrl == null) continue

            val allNotes = notes(release.optString("body"))
            newest = Build(
                number = number,
                publishedAt = release.optString("published_at"),
                apkUrl = apkUrl,
                pageUrl = release.optString("html_url"),
                notes = allNotes.take(MAX_NOTES),
                moreNotes = allNotes.size > MAX_NOTES,
            )
        }
        return newest
    }

    /** The build number in a tag like `build-418`, or null for any other tag */
    fun buildNumber(tag: String): Int? =
        if (tag.startsWith(TAG_PREFIX)) tag.removePrefix(TAG_PREFIX).toIntOrNull() else null

    /** File name CI gives the APK of [flavor] for build [number] */
    fun apkName(flavor: String, number: Int) = "gpstest-$flavor-build-$number.apk"

    /**
     * The "What's new" lines of a release description: every line starting with "- " (the
     * commit titles CI writes), without the dash.
     */
    fun notes(body: String): List<String> =
        body.lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("- ") }
            .map { it.removePrefix("- ").trim() }
            .filter { it.isNotEmpty() }
            .toList()

    /**
     * Whether build [newest] (0: none) should be offered to an app that is build [installed]:
     * as the green dot and in the dialog. The dot stays away for builds up to [skipped] ("Skip
     * this build"); a check started from the side menu ([manual]) offers them in the dialog
     * anyway. A local build has number 0, so every published build is newer than it.
     */
    fun shouldOffer(newest: Int, installed: Int, skipped: Int, manual: Boolean): Boolean {
        if (newest <= 0 || newest <= installed) return false
        return manual || newest > skipped
    }

    /** Whether the check on app start is due, [lastCheckMillis] being the last check (0: never) */
    fun autoCheckDue(nowMillis: Long, lastCheckMillis: Long): Boolean =
        // Also due if the clock was set back to before the last check
        lastCheckMillis <= 0 || nowMillis < lastCheckMillis ||
                nowMillis - lastCheckMillis >= AUTO_CHECK_INTERVAL_MILLIS
}
