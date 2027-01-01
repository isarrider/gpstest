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

import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.internal.runner.junit4.AndroidJUnit4ClassRunner
import androidx.test.platform.app.InstrumentationRegistry
import com.android.gpstest.ui.MainActivity
import org.junit.Test
import org.junit.runner.RunWith
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.LatLng

/** The real screens in every theme */
@RunWith(AndroidJUnit4ClassRunner::class)
class PrScreenshots {

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    private fun inThemes(vararg themes: String, block: (String) -> Unit) {
        val prefs = Application.prefs
        val app = instrumentation.targetContext
        for (p in listOf("ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION", "POST_NOTIFICATIONS")) {
            shell("pm grant ${app.packageName} android.permission.$p")
        }
        prefs.edit().putInt("whatsNewVer", Int.MAX_VALUE).commit()
        // No fix, tilt or rotation, so the map stays where it's put below
        prefs.edit().putBoolean(app.getString(R.string.pref_key_auto_start_gps), false)
            .putBoolean(app.getString(R.string.pref_key_tilt_map_with_sensors), false)
            .putBoolean(app.getString(R.string.pref_key_rotate_map_with_compass), false)
            .putBoolean("gps_started", false).commit()
        for (theme in themes) {
            prefs.edit().putString(app.getString(R.string.pref_key_theme), theme).commit()
            block(theme)
        }
    }

    /** The center of Amsterdam: water, parks, streets and rails, and nobody's position */
    private fun screen(name: String, item: Int, themes: Array<String>) = inThemes(*themes) { theme ->
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            SystemClock.sleep(5_000)
            scenario.onActivity { it.onNavigationDrawerItemSelected(item) }
            // Waits for the first fix, which moves the map
            SystemClock.sleep(6_000)
            repeat(2) {
                scenario.onActivity {
                    val map = it.supportFragmentManager.fragments
                        .filterIsInstance<SupportMapFragment>().first { f -> !f.isHidden }
                    map.getMapAsync { google ->
                        google.moveCamera(
                            CameraUpdateFactory.newLatLngZoom(LatLng(52.3702, 4.8952), 14.5f)
                        )
                    }
                }
                SystemClock.sleep(12_000)
            }
            save(name, theme)
        }
    }

    @Test
    fun streets() = screen("1-map", 1, arrayOf("light", "dark", "black", "night"))

    private fun save(name: String, theme: String) {
        shell("mkdir -p $FOLDER")
        shell("screencap -p $FOLDER/google-map-$name-$theme.png")
    }

    private fun shell(command: String) {
        val output = instrumentation.uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }

    private companion object {
        const val FOLDER = "/sdcard/Download/gpstest-screenshots"
    }
}
