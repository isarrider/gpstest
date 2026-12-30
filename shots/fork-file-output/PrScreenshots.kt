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

import android.preference.PreferenceGroup
import android.preference.PreferenceScreen
import androidx.test.internal.runner.junit4.AndroidJUnit4ClassRunner
import com.android.gpstest.ui.Preferences
import org.junit.Test
import org.junit.runner.RunWith

/** Settings, "Logging and Output", which is a screen within the settings */
@Suppress("DEPRECATION")
@RunWith(AndroidJUnit4ClassRunner::class)
class PrScreenshots {

    @Test
    fun fileOutput() {
        for (swipes in 0..3) show("fo-off-${swipes + 1}", swipes, false)
        show("fo-on-1", 1, true)
    }

    private fun show(name: String, swipes: Int, on: Boolean) {
        val keys = listOf("file_osnma_output", "file_measurement_output", "file_nmea_output")
        Application.prefs.edit().apply { keys.forEach { putBoolean(it, on) } }.commit()
        Shots.activity(name, Preferences::class.java, swipes) { activity ->
            activity.preferenceScreen = nested(activity.preferenceScreen)!!
        }
    }

    private fun nested(group: PreferenceGroup): PreferenceScreen? {
        for (i in 0 until group.preferenceCount) {
            val item = group.getPreference(i)
            if (item is PreferenceScreen && item.preferenceCount > 0) return item
            if (item is PreferenceGroup) nested(item)?.let { return it }
        }
        return null
    }
}
