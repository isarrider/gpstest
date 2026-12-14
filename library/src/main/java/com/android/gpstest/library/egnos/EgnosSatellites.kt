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
 * The EGNOS GEOs: the PRNs [SbasSatellites] assigns to EGNOS (121, 123, 136 and 150 in the January
 * 2026 list). Used where EGNOS matters in particular, e.g. EDAS, which only delivers EGNOS.
 */
object EgnosSatellites {

    /** The PRNs of the EGNOS GEOs */
    val prns: Set<Int> = SbasSatellites.prnsOf(SbasType.EGNOS)

    fun isEgnos(prn: Int): Boolean = prn in prns
}
