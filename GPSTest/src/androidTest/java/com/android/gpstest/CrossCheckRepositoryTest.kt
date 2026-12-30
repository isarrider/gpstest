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

import android.location.Location
import android.os.SystemClock
import androidx.test.internal.runner.junit4.AndroidJUnit4ClassRunner
import androidx.test.platform.app.InstrumentationRegistry
import com.android.gpstest.library.data.CrossCheckRepository
import com.android.gpstest.library.signalcheck.CrossCheckState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

/** Runs the cross-check with the real sensors of the device */
@RunWith(AndroidJUnit4ClassRunner::class)
class CrossCheckRepositoryTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test
    fun readsTheSensorsAndStartsAnew() {
        val repository = CrossCheckRepository(instrumentation.targetContext)
        // A position before the start and stopping twice do no harm
        repository.onLocation(fix())
        repeat(2) {
            instrumentation.runOnMainSync { repository.start() }
            val end = SystemClock.elapsedRealtime() + 20_000
            while (repository.state.value.movement?.motion == null &&
                SystemClock.elapsedRealtime() < end
            ) {
                repository.onLocation(fix())
                SystemClock.sleep(500)
            }
            val state = repository.state.value
            assertNotNull("No acceleration within 20 s: $state", state.movement?.motion)
            assertEquals(1.5, state.movement?.speedMps!!, 0.01)
            instrumentation.runOnMainSync {
                repository.stop()
                repository.stop()
            }
            SystemClock.sleep(1_500)
            // Nothing of the finished run is left, and nothing is added to it
            assertEquals(CrossCheckState(), repository.state.value)
        }
    }

    private fun fix() = Location("gps").apply {
        latitude = 45.0
        longitude = 10.0
        accuracy = 5f
        speed = 1.5f
        time = System.currentTimeMillis()
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
    }
}
