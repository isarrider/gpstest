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

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.WindowInsets
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.PreviewActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.android.gpstest.library.util.ColorTheme
import com.android.gpstest.ui.theme.AppTheme

/** Draws screens in the light and dark theme and saves them as /sdcard/Download/... PNGs */
object Shots {
    private const val FOLDER = "/sdcard/Download/gpstest-screenshots"
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()

    /** @param swipes how often to scroll down by most of a screen before the picture */
    fun compose(name: String, swipes: Int = 0, content: @Composable () -> Unit) = themes { theme, dark ->
        ActivityScenario.launch(PreviewActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.actionBar?.hide()
                if (Build.VERSION.SDK_INT >= 30) {
                    activity.window.insetsController?.hide(WindowInsets.Type.systemBars())
                }
                activity.setContent {
                    AppTheme(if (dark) ColorTheme.DARK else ColorTheme.LIGHT) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colors.background)) {
                            content()
                        }
                    }
                }
            }
            save(name, theme, swipes)
        }
    }

    /** A real activity of the app, e.g. to show a dialog on it */
    fun <A : Activity> activity(
        name: String,
        type: Class<A>,
        swipes: Int = 0,
        onActivity: (A) -> Unit = {}
    ) = themes { theme, _ ->
        val intent = Intent(instrumentation.targetContext, type)
        ActivityScenario.launch<A>(intent).use { scenario ->
            scenario.onActivity { onActivity(it) }
            save(name, theme, swipes)
        }
    }

    private fun themes(block: (String, Boolean) -> Unit) {
        val prefs = Application.prefs
        val key = instrumentation.targetContext.getString(R.string.pref_key_dark_theme)
        val tracking = "tracking_foreground_location"
        for (dark in listOf(false, true)) {
            // The fix card shows the time only while tracking is on
            prefs.edit().putBoolean(key, dark).putBoolean(tracking, true).commit()
            block(if (dark) "dark" else "light", dark)
        }
        prefs.edit().putBoolean(tracking, false).commit()
    }

    private fun save(name: String, theme: String, swipes: Int) {
        instrumentation.waitForIdleSync()
        // The software-rendered emulator needs a moment for the first frame
        SystemClock.sleep(3_000)
        repeat(swipes) {
            shell("input swipe 700 1900 700 500 600")
            SystemClock.sleep(1_500)
        }
        shell("mkdir -p $FOLDER")
        shell("screencap -p $FOLDER/$name-$theme.png")
    }

    fun shell(command: String) {
        val output = instrumentation.uiAutomation.executeShellCommand(command)
        // Reading to the end waits until the command is done
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }
}
