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

import android.content.Intent
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.test.core.app.ActivityScenario
import androidx.test.internal.runner.junit4.AndroidJUnit4ClassRunner
import androidx.test.platform.app.InstrumentationRegistry
import com.android.gpstest.ui.MainActivity
import com.android.gpstest.ui.Preferences
import org.junit.Test
import org.junit.runner.RunWith
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView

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
        for (theme in themes) {
            prefs.edit().putString(app.getString(R.string.pref_key_theme), theme).commit()
            block(theme)
        }
    }

    private fun map(view: View): MapView? = when (view) {
        is MapView -> view.takeIf { it.isShown }
        is ViewGroup -> (0 until view.childCount).asSequence()
            .mapNotNull { map(view.getChildAt(it)) }.firstOrNull()
        else -> null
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
                    map(it.window.decorView)!!.controller.apply {
                        setZoom(15.5)
                        setCenter(GeoPoint(52.3702, 4.8952))
                    }
                }
                SystemClock.sleep(20_000)
            }
            save(name, theme)
        }
    }

    @Test
    fun main() = inThemes("dark", "black", "night") { theme ->
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            SystemClock.sleep(8_000)
            save("1-status", theme)
            for ((name, item) in listOf(
                "2-sky" to 2
            )) {
                scenario.onActivity { it.onNavigationDrawerItemSelected(item) }
                SystemClock.sleep(4_000)
                save(name, theme)
            }
            scenario.onActivity {
                it.findViewById<DrawerLayout>(R.id.nav_drawer_left_pane).openDrawer(GravityCompat.START)
            }
            SystemClock.sleep(2_000)
            save("4-side-menu", theme)
        }
    }

    @Test
    fun streets() = screen("3-map", 1, arrayOf("dark", "black", "night"))

    @Test
    fun settingsDialog() = inThemes("dark", "black", "night") { theme ->
        ActivityScenario.launch<Preferences>(
            Intent(instrumentation.targetContext, Preferences::class.java)
        ).use { scenario ->
            SystemClock.sleep(3_000)
            scenario.onActivity {
                @Suppress("DEPRECATION")
                val screen = it.preferenceScreen
                // Opens it as a tap does
                @Suppress("DEPRECATION")
                val position = (0 until screen.rootAdapter.count).first { i ->
                    (screen.rootAdapter.getItem(i) as? android.preference.Preference)?.key ==
                            it.getString(R.string.pref_key_theme)
                }
                screen.onItemClick(null, null, position, 0)
            }
            SystemClock.sleep(3_000)
            save("5-settings", theme)
        }
    }

    @Test
    fun accuracy() = inThemes("dark", "black", "night") { theme ->
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            SystemClock.sleep(5_000)
            scenario.onActivity { it.onNavigationDrawerItemSelected(10) }
            SystemClock.sleep(5_000)
            save("6-accuracy", theme)
        }
    }

    private fun save(name: String, theme: String) {
        shell("mkdir -p $FOLDER")
        shell("screencap -p $FOLDER/themes-2-after-$name-$theme.png")
    }

    private fun shell(command: String) {
        val output = instrumentation.uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }

    private companion object {
        const val FOLDER = "/sdcard/Download/gpstest-screenshots"
    }
}
