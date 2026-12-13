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

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.edit
import androidx.core.net.toUri
import com.android.gpstest.BuildConfig
import com.android.gpstest.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.text.DateFormat
import java.time.Instant
import java.util.Date

/**
 * Fork only (isarrider/gpstest): checks whether CI has published a newer build of this app.
 *
 * - On app start, at most every 6 hours ([checkOnStart], called from MainActivity), the check
 *   runs silently. A newer build is remembered (also across app restarts, see
 *   [availableBuild]) and shown as a green dot on the menu button and on "Check for updates" in
 *   the side menu, which then names the build.
 * - Tapping "Check for updates" ([openFromMenu]) shows the remembered build in a dialog right
 *   away, or else checks now and shows the dialog or a short "newest build" message.
 *
 * The dialog: "Download" opens the APK's link in the browser, which downloads it; tapping the
 * finished download installs it over this app (all builds are signed with the same debug key from
 * the repository, so Android accepts it as an update). "Later" keeps the dot. "Skip this build"
 * removes it until a newer build is published. The dot also goes once the build is installed.
 *
 * Failures (no network, GitHub not reachable) are silent on app start and shown as a short
 * message when checking from the side menu. What a published build is, and the rules for
 * offering one, are in [ForkReleases].
 */
object ForkUpdateChecker {

    private const val TAG = "ForkUpdateChecker"

    private const val TIMEOUT_MILLIS = 10_000

    // The remembered newer build (see availableBuild); not settings, so not in
    // do_not_translate.xml
    private const val KEY_AVAILABLE_NUMBER = "fork_update_available_number"
    private const val KEY_AVAILABLE_DATE = "fork_update_available_date"
    private const val KEY_AVAILABLE_APK = "fork_update_available_apk"
    private const val KEY_AVAILABLE_PAGE = "fork_update_available_page"
    private const val KEY_AVAILABLE_NOTES = "fork_update_available_notes"
    private const val KEY_AVAILABLE_MORE = "fork_update_available_more"

    /** This app's build number, set by CI; 0 for a local build */
    val installedBuild: Int get() = BuildConfig.FORK_BUILD

    /**
     * The newer build found by an earlier check, or null. Null again once it is installed (this
     * app's build number has reached it) or skipped. Decides whether the green dot shows.
     */
    fun availableBuild(activity: Activity, prefs: SharedPreferences): ForkReleases.Build? {
        val number = prefs.getInt(KEY_AVAILABLE_NUMBER, 0)
        val skipped = prefs.getInt(activity.getString(R.string.pref_key_fork_update_skipped), 0)
        if (!ForkReleases.shouldOffer(number, installedBuild, skipped, manual = false)) return null
        return ForkReleases.Build(
            number = number,
            publishedAt = prefs.getString(KEY_AVAILABLE_DATE, "") ?: "",
            apkUrl = prefs.getString(KEY_AVAILABLE_APK, "") ?: "",
            pageUrl = prefs.getString(KEY_AVAILABLE_PAGE, "") ?: "",
            notes = (prefs.getString(KEY_AVAILABLE_NOTES, "") ?: "")
                .split('\n').filter { it.isNotEmpty() },
            moreNotes = prefs.getBoolean(KEY_AVAILABLE_MORE, false),
        )
    }

    private fun remember(prefs: SharedPreferences, build: ForkReleases.Build) {
        prefs.edit {
            putInt(KEY_AVAILABLE_NUMBER, build.number)
            putString(KEY_AVAILABLE_DATE, build.publishedAt)
            putString(KEY_AVAILABLE_APK, build.apkUrl)
            putString(KEY_AVAILABLE_PAGE, build.pageUrl)
            putString(KEY_AVAILABLE_NOTES, build.notes.joinToString("\n"))
            putBoolean(KEY_AVAILABLE_MORE, build.moreNotes)
        }
    }

    /**
     * The silent check on app start, at most every [ForkReleases.AUTO_CHECK_INTERVAL_MILLIS].
     * Calls [onChanged] when it's done, so the dot can be updated.
     */
    fun checkOnStart(
        activity: Activity,
        scope: CoroutineScope,
        prefs: SharedPreferences,
        onChanged: () -> Unit,
    ) {
        val lastCheck = prefs.getLong(activity.getString(R.string.pref_key_fork_update_last_check), 0)
        if (!ForkReleases.autoCheckDue(System.currentTimeMillis(), lastCheck)) return
        check(activity, scope, prefs, manual = false, onChanged)
    }

    /**
     * "Check for updates" in the side menu: the dialog for a newer build that is already known
     * (the dot), or else a check right away, with the dialog or a short message as result.
     */
    fun openFromMenu(
        activity: Activity,
        scope: CoroutineScope,
        prefs: SharedPreferences,
        onChanged: () -> Unit,
    ) {
        val known = availableBuild(activity, prefs)
        if (known != null) {
            showDialog(activity, prefs, known, onChanged)
            return
        }
        Toast.makeText(activity, R.string.fork_update_checking, Toast.LENGTH_SHORT).show()
        check(activity, scope, prefs, manual = true, onChanged)
    }

    private fun check(
        activity: Activity,
        scope: CoroutineScope,
        prefs: SharedPreferences,
        manual: Boolean,
        onChanged: () -> Unit,
    ) {
        // Remember the attempt right away, so a failing network doesn't cause a request on every
        // app start
        prefs.edit {
            putLong(
                activity.getString(R.string.pref_key_fork_update_last_check),
                System.currentTimeMillis()
            )
        }
        scope.launch {
            val newest = try {
                withContext(Dispatchers.IO) {
                    ForkReleases.newestBuild(download(ForkReleases.RELEASES_URL), BuildConfig.FLAVOR)
                }
            } catch (e: Exception) {
                // No network, GitHub unreachable or rate limited, or an unexpected answer
                Log.w(TAG, "Update check failed: $e")
                if (manual && !activity.isFinishing) {
                    Toast.makeText(activity, R.string.fork_update_failed, Toast.LENGTH_LONG).show()
                }
                return@launch
            }
            // The user may have left the screen while the request ran
            if (activity.isFinishing || activity.isDestroyed) return@launch

            val skipped = prefs.getInt(activity.getString(R.string.pref_key_fork_update_skipped), 0)
            val number = newest?.number ?: 0
            // A newer build that wasn't skipped gets the dot (also when checking from the menu)
            if (newest != null &&
                ForkReleases.shouldOffer(number, installedBuild, skipped, manual = false)
            ) {
                remember(prefs, newest)
            }
            onChanged()
            if (!manual) return@launch

            // From the menu: also a skipped build is offered
            if (newest != null && ForkReleases.shouldOffer(number, installedBuild, skipped, manual = true)) {
                showDialog(activity, prefs, newest, onChanged)
            } else {
                Toast.makeText(
                    activity,
                    activity.getString(R.string.fork_update_newest, installedBuild),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    /** GET request to the GitHub API, returns the response body */
    private fun download(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            // As GitHub recommends for its REST API; requests without a User-Agent are refused
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "GPSTest-fork/${BuildConfig.VERSION_NAME}")
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IllegalStateException("HTTP $code")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    /** The "New build available" dialog: build number, date, "What's new" and three buttons */
    private fun showDialog(
        activity: Activity,
        prefs: SharedPreferences,
        build: ForkReleases.Build,
        onChanged: () -> Unit,
    ) {
        val message = StringBuilder(
            activity.getString(
                R.string.fork_update_message,
                build.number,
                formatDate(build.publishedAt),
                installedBuild
            )
        )
        if (build.notes.isNotEmpty()) {
            message.append("\n\n").append(activity.getString(R.string.fork_update_whats_new))
            build.notes.forEach { message.append("\n• ").append(it) }
            if (build.moreNotes) message.append("\n• ").append(activity.getString(R.string.fork_update_more))
        }

        AlertDialog.Builder(activity)
            .setTitle(R.string.fork_update_title)
            .setMessage(message)
            .setPositiveButton(R.string.fork_update_download) { _, _ ->
                // The dot stays until the build is installed
                openInBrowser(activity, build.apkUrl)
            }
            .setNegativeButton(R.string.fork_update_later, null)
            .setNeutralButton(R.string.fork_update_skip) { _, _ ->
                // No dot until a build newer than this one is published
                prefs.edit {
                    putInt(activity.getString(R.string.pref_key_fork_update_skipped), build.number)
                }
                onChanged()
            }
            .show()
    }

    private fun openInBrowser(activity: Activity, url: String) {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.fork_update_no_browser, Toast.LENGTH_LONG).show()
        }
    }

    /** GitHub's ISO 8601 time as a local date, e.g. "11 Dec 2026"; the input itself if unreadable */
    private fun formatDate(iso: String): String =
        try {
            DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date.from(Instant.parse(iso)))
        } catch (e: Exception) {
            iso
        }
}
