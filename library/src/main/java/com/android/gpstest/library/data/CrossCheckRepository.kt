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
package com.android.gpstest.library.data

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresApi
import com.android.gpstest.library.signalcheck.CrossCheck
import com.android.gpstest.library.signalcheck.CrossCheckState
import com.android.gpstest.library.signalcheck.GnssFix
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.DateTimeException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Feeds [CrossCheck] with what the phone knows without satellites, while GNSS is running:
 *
 * - positions from Wi-Fi and cell towers, every 20 s,
 * - the acceleration sensor and the barometer; both work without a permission,
 * - the time Android got from the internet. The app doesn't ask a server by itself.
 *
 * Everything runs on a thread of its own, so nothing here needs a lock.
 */
@Singleton
class CrossCheckRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private val _state = MutableStateFlow(CrossCheckState())
    val state: StateFlow<CrossCheckState> = _state

    /** Everything that belongs to one run, so callbacks of an earlier run can't disturb */
    private var run: Run? = null

    /** Called from the main thread when GNSS starts; more than once is fine */
    fun start() {
        if (run != null) return
        run = Run().also { it.start() }
    }

    /** Called from the main thread when GNSS stops */
    fun stop() {
        run?.stop()
        run = null
    }

    /** Called for every position from GNSS */
    fun onLocation(location: Location) {
        run?.onGnss(location)
    }

    private inner class Run : SensorEventListener {
        private val sensors = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        private val locations =
            context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        private val accelerometer = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        private val barometer = sensors.getDefaultSensor(Sensor.TYPE_PRESSURE)
        private val check = CrossCheck(accelerometer != null, barometer != null)
        private val thread = HandlerThread("CrossCheck")
        private lateinit var handler: Handler

        @Volatile
        private var stopped = false

        private val networkListener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (stopped || !location.hasAccuracy()) return
                check.onNetworkPosition(
                    location.elapsedRealtimeNanos / NANOS_PER_MILLI,
                    location.latitude, location.longitude, location.accuracy.toDouble()
                )
            }

            // Android 10 and older call these, and crash without them
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}

            @Deprecated("Only called by Android 9 and older")
            override fun onStatusChanged(p: String?, s: Int, e: android.os.Bundle?) {}
        }

        private val update = object : Runnable {
            override fun run() {
                if (stopped) return
                _state.value = check.state(SystemClock.elapsedRealtime())
                handler.postDelayed(this, UPDATE_MILLIS)
            }
        }

        fun start() {
            thread.start()
            handler = Handler(thread.looper)
            accelerometer?.let {
                // Delivered in batches, so the processor can sleep in between
                sensors.registerListener(this, it, ACCELERATION_PERIOD_US, BATCH_US, handler)
            }
            barometer?.let {
                sensors.registerListener(this, it, PRESSURE_PERIOD_US, BATCH_US, handler)
            }
            requestNetworkPositions()
            handler.post(update)
        }

        @SuppressLint("MissingPermission") // Without it, there's no GNSS and so no start
        private fun requestNetworkPositions() {
            try {
                if (LocationManager.NETWORK_PROVIDER !in locations.allProviders) return
                locations.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER, NETWORK_INTERVAL_MILLIS, 0f,
                    networkListener, thread.looper
                )
            } catch (e: SecurityException) {
                Log.w(TAG, "No permission for positions from the network", e)
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "No positions from the network", e)
            }
        }

        fun stop() {
            stopped = true
            sensors.unregisterListener(this)
            locations.removeUpdates(networkListener)
            // The thread may be publishing a state right now: the reset has to come after it
            handler.post { _state.value = CrossCheckState() }
            thread.quitSafely()
        }

        fun onGnss(location: Location) {
            val fix = GnssFix(
                elapsedMillis = location.elapsedRealtimeNanos / NANOS_PER_MILLI,
                latitude = location.latitude,
                longitude = location.longitude,
                accuracyMeters = location.accuracy.toDouble().takeIf { location.hasAccuracy() },
                speedMps = location.speed.toDouble().takeIf { location.hasSpeed() },
                speedAccuracyMps = location.speedAccuracyMetersPerSecond.toDouble()
                    .takeIf { location.hasSpeedAccuracy() },
                altitudeMeters = location.altitude.takeIf { location.hasAltitude() },
                verticalAccuracyMeters = location.verticalAccuracyMeters.toDouble()
                    .takeIf { location.hasVerticalAccuracy() }
            )
            val gnssMillis = location.time
            handler.post {
                if (!stopped) check.onFix(fix, minusInternet(gnssMillis, fix.elapsedMillis))
            }
        }

        override fun onSensorChanged(event: SensorEvent) {
            if (stopped) return
            val millis = event.timestamp / NANOS_PER_MILLI
            val v = event.values
            if (event.sensor.type == Sensor.TYPE_PRESSURE) {
                check.onPressure(millis, v[0].toDouble())
            } else {
                check.onAcceleration(
                    millis, sqrt((v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).toDouble())
                )
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    }

    /**
     * GNSS time minus the time Android got from the internet, or null if it has none, e.g. after
     * a restart without a network
     */
    private fun minusInternet(gnssMillis: Long, elapsedMillis: Long): Long? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val internetNow = internetMillis() ?: return null
        val internetThen = internetNow - (SystemClock.elapsedRealtime() - elapsedMillis)
        return gnssMillis - internetThen
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun internetMillis(): Long? = try {
        SystemClock.currentNetworkTimeClock().millis()
    } catch (e: DateTimeException) {
        null
    }

    private companion object {
        const val TAG = "CrossCheckRepository"
        const val NANOS_PER_MILLI = 1_000_000L
        const val UPDATE_MILLIS = 1_000L
        const val NETWORK_INTERVAL_MILLIS = 20_000L

        /** 50 times a second: enough to notice an engine or a hand */
        const val ACCELERATION_PERIOD_US = 20_000
        const val PRESSURE_PERIOD_US = 1_000_000
        const val BATCH_US = 1_000_000
    }
}
