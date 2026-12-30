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
package com.android.gpstest.library.egnos

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Where a geostationary satellite stands in the sky. It turns with the Earth, so this only depends
 * on the place and never changes: a house or tree in the way now will always be in the way.
 *
 * @property azimuth degrees clockwise from true north
 * @property elevation degrees above the horizon, negative if it can't be seen from there
 */
data class GeoDirection(val azimuth: Double, val elevation: Double) {

    val aboveHorizon: Boolean get() = elevation > 0

    /** Index of the compass point: 0 is north, 1 north-northeast, ... 15 north-northwest */
    val compassPoint: Int get() = (azimuth / 22.5).roundToInt() % 16

    companion object {
        /** Radius of the Earth and of the geostationary orbit in km */
        private const val EARTH = 6378.137
        private const val ORBIT = 42164.17

        /**
         * The Earth is taken as a sphere, which is good for a few tenths of a degree. Older
         * satellites also swing by some degrees a day around their place.
         *
         * @param satelliteLongitude degrees east
         */
        fun of(latitude: Double, longitude: Double, satelliteLongitude: Double): GeoDirection {
            val lat = Math.toRadians(latitude)
            val east = Math.toRadians(satelliteLongitude - longitude)
            // Angle at the Earth's center between the place and the point below the satellite
            val cos = cos(lat) * cos(east)
            val sin = hypot(sin(east), sin(lat) * cos(east))
            val elevation = Math.toDegrees(atan2(cos - EARTH / ORBIT, sin))
            val azimuth = Math.toDegrees(atan2(sin(east), -sin(lat) * cos(east)))
            return GeoDirection((azimuth + 360) % 360, elevation)
        }
    }
}
