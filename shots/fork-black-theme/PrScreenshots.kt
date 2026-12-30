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
import androidx.drawerlayout.widget.DrawerLayout
import androidx.core.view.GravityCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.internal.runner.junit4.AndroidJUnit4ClassRunner
import androidx.test.platform.app.InstrumentationRegistry
import com.android.gpstest.ui.HelpActivity
import com.android.gpstest.ui.MainActivity
import com.android.gpstest.ui.NavigationDrawerFragment
import com.android.gpstest.ui.Preferences
import com.android.gpstest.ui.status.StatusSortDialog
import org.junit.Test
import org.junit.runner.RunWith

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

    @Test
    fun main() = inThemes("light", "dark", "black", "night") { theme ->
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            SystemClock.sleep(8_000)
            save("1-status", theme)
            for ((name, item) in listOf(
                "2-sky" to NavigationDrawerFragment.NAVDRAWER_ITEM_SKY,
                "3-map" to NavigationDrawerFragment.NAVDRAWER_ITEM_MAP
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
    fun settings() = inThemes("light", "dark", "black", "night") { theme ->
        val intent = Intent(instrumentation.targetContext, Preferences::class.java)
        ActivityScenario.launch<Preferences>(intent).use {
            SystemClock.sleep(3_000)
            save("5-settings", theme)
        }
    }

    @Test
    fun dialog() = inThemes("dark", "black", "night") { theme ->
        ActivityScenario.launch(HelpActivity::class.java).use { scenario ->
            scenario.onActivity { StatusSortDialog().show(it.supportFragmentManager, "sort") }
            SystemClock.sleep(3_000)
            save("6-dialog", theme)
        }
    }

    private fun save(name: String, theme: String) {
        shell("mkdir -p $FOLDER")
        shell("screencap -p $FOLDER/black-theme-$name-$theme.png")
    }

    private fun shell(command: String) {
        val output = instrumentation.uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }

    private companion object {
        const val FOLDER = "/sdcard/Download/gpstest-screenshots"
    }
}
