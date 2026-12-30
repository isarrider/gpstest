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

import com.android.gpstest.library.model.SbasType

/**
 * The SBAS system made for a place, to say where to look for its satellites while none is
 * received. These are only rough boxes around the service areas: the real ones have no sharp edge
 * and differ by service. Every satellite the phone does receive is shown anyway.
 */
object SbasRegions {

    private class Area(
        val system: SbasType,
        val latitudes: ClosedFloatingPointRange<Double>,
        val longitudes: ClosedFloatingPointRange<Double>
    )

    /** Small areas first, as they lie within bigger ones */
    private val areas = listOf(
        Area(SbasType.KASS, 32.0..39.0, 124.0..131.0),
        Area(SbasType.MSAS, 20.0..46.0, 122.0..154.0),
        Area(SbasType.EGNOS, 25.0..72.0, -32.0..42.0),
        Area(SbasType.WAAS, 14.0..75.0, -170.0..-50.0),
        Area(SbasType.GAGAN, 0.0..38.0, 60.0..98.0),
        Area(SbasType.SNAS, 15.0..55.0, 73.0..135.0),
        Area(SbasType.SOUTHPAN, -50.0..-9.0, 110.0..180.0)
    )

    /** Null where there's no system, or none that's known here */
    fun systemAt(latitude: Double, longitude: Double): SbasType? =
        areas.firstOrNull { latitude in it.latitudes && longitude in it.longitudes }?.system
}
