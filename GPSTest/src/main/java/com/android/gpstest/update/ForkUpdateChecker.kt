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
 * Fork only (isarrider/gpstest): checks whether CI has published a newer build of this app and
 * offers it in a dialog. "Download" opens the APK's link in the browser, which downloads it;
 * tapping the finished download installs it over this app (all builds are signed with the same
 * debug key from the repository, so Android accepts it as an update).
 *
 * Checked on app start at most every 6 hours ([checkOnStart], called from MainActivity), and on
 * demand from Settings → Updates → Check now ([checkNow]). Failures (no network, GitHub not
 * reachable) are silent on app start and shown as a short message when checking from Settings.
 *
 * What a published build is, and the rules for offering one, are in [ForkReleases].
 */
object ForkUpdateChecker {

    private const val TAG = "ForkUpdateChecker"

    private const val TIMEOUT_MILLIS = 10_000

    /** This app's build number, set by CI; 0 for a local build */
    val installedBuild: Int get() = BuildConfig.FORK_BUILD

    /**
     * The check on app start. Does nothing if it's turned off in Settings or ran less than
     * [ForkReleases.AUTO_CHECK_INTERVAL_MILLIS] ago.
     */
    fun checkOnStart(activity: Activity, scope: CoroutineScope, prefs: SharedPreferences) {
        if (!prefs.getBoolean(activity.getString(R.string.pref_key_check_fork_updates), true)) return
        val lastCheck = prefs.getLong(activity.getString(R.string.pref_key_fork_update_last_check), 0)
        if (!ForkReleases.autoCheckDue(System.currentTimeMillis(), lastCheck)) return
        check(activity, scope, prefs, manual = false)
    }

    /** Settings → Updates → Check now: always checks, and always tells the result */
    fun checkNow(activity: Activity, scope: CoroutineScope, prefs: SharedPreferences) {
        Toast.makeText(activity, R.string.fork_update_checking, Toast.LENGTH_SHORT).show()
        check(activity, scope, prefs, manual = true)
    }

    private fun check(
        activity: Activity,
        scope: CoroutineScope,
        prefs: SharedPreferences,
        manual: Boolean,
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
            if (newest != null &&
                ForkReleases.shouldOffer(newest, installedBuild, skipped, manual)
            ) {
                showDialog(activity, prefs, newest)
            } else if (manual) {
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
    private fun showDialog(activity: Activity, prefs: SharedPreferences, build: ForkReleases.Build) {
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
                openInBrowser(activity, build.apkUrl)
            }
            .setNegativeButton(R.string.fork_update_later, null)
            .setNeutralButton(R.string.fork_update_skip) { _, _ ->
                // The check on app start stays quiet until a build newer than this one
                prefs.edit {
                    putInt(activity.getString(R.string.pref_key_fork_update_skipped), build.number)
                }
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

    /**
     * Summary of "Check now" in Settings, e.g. "This app: build 415 (3.11.0), last checked
     * 11/12/26, 14:31"
     */
    fun installedSummary(activity: Activity, prefs: SharedPreferences): String {
        val installed = if (installedBuild > 0) {
            activity.getString(R.string.fork_update_installed, installedBuild, BuildConfig.VERSION_NAME)
        } else {
            activity.getString(R.string.fork_update_installed_local, BuildConfig.VERSION_NAME)
        }
        val lastCheck = prefs.getLong(activity.getString(R.string.pref_key_fork_update_last_check), 0)
        if (lastCheck <= 0) return installed
        val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            .format(Date(lastCheck))
        return activity.getString(R.string.fork_update_last_checked, installed, time)
    }
}
