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
package com.android.gpstest.library.osnma

/** What the repair of missing pages changes for the user, see [RepairComparison] */
data class RepairComparisonState(
    /** Satellites verified now with the repair, i.e. as the app shows them everywhere */
    val withRepair: List<Int> = emptyList(),
    /** Satellites that would be verified now without it */
    val withoutRepair: List<Int> = emptyList(),
    /** Seconds from the first page until the first satellite was verified, or null if none was */
    val firstWithSeconds: Long? = null,
    val firstWithoutSeconds: Long? = null,
    /** Which orbit data was received and which was rebuilt */
    val orbits: OrbitRepairState = OrbitRepairState()
) {
    /** Verified only thanks to the repair */
    val gained: List<Int> get() = withRepair - withoutRepair.toSet()
}

/**
 * Shows what the repair of missing pages (upstream PRs 906 and 907 by Harvester57) really brings
 * on this phone: a second engine without any repair ([OsnmaConfig.BASELINE]) gets the same pages
 * as the app's own one, from the first page on and with the same stored and built-in keys.
 *
 * Its results are only compared, never used or saved. A stored key may itself come from an earlier
 * session with repair, so the difference is rather shown too small than too large.
 *
 * Not thread safe: called from the OSNMA thread.
 */
class RepairComparison internal constructor(private val without: OsnmaEngine) {

    /**
     * The parameters are those of the app's own engine
     *
     * @param initialKeys must not be the engine's own list, but the same keys
     */
    constructor(
        merkleRoot: ByteArray?,
        initialKeys: List<OsnmaPublicKey>,
        timeSync: TimeSync,
        storedKey: StoredTeslaKey?,
        storedDsm: String?,
        builtInKroots: List<BuiltInKroot>
    ) : this(
        // No listener: it would store keys or revoke them a second time
        OsnmaEngine(
            merkleRoot = merkleRoot,
            initialKeys = initialKeys,
            timeSync = timeSync,
            storedKey = storedKey,
            storedDsm = storedDsm,
            builtInKroots = builtInKroots,
            config = OsnmaConfig.BASELINE
        )
    )

    private val orbits = OrbitRepairTracker()
    private var start: Gst? = null
    private var firstWith: Long? = null
    private var firstWithout: Long? = null

    /** Same as [OsnmaEngine.feedPage] */
    fun feedPage(
        svn: Int,
        gst: Gst,
        page: InavPage,
        checkCrc: Boolean,
        timeCertain: Boolean,
        timeSync: TimeSync
    ) {
        if (start == null) start = gst
        without.timeSync = timeSync
        without.feedPage(svn, gst, page, checkCrc = checkCrc, timeCertain = timeCertain)
        if (page.crcOk || !checkCrc) orbits.feed(svn, gst, page.word)
    }

    fun setMerkleRoot(root: ByteArray) = without.setMerkleRoot(root)

    fun addPublicKey(key: OsnmaPublicKey) = without.addPublicKey(key)

    /** @param status the status of the app's own engine after the same pages */
    fun state(status: OsnmaStatus): RepairComparisonState {
        val with = status.authenticatedSatellites.map { it.svn }
        val without = without.status().authenticatedSatellites.map { it.svn }
        val seconds = start?.let { s -> status.gst?.let { it.totalSeconds - s.totalSeconds } }
        if (firstWith == null && with.isNotEmpty()) firstWith = seconds
        if (firstWithout == null && without.isNotEmpty()) firstWithout = seconds
        return RepairComparisonState(with, without, firstWith, firstWithout, orbits.state())
    }
}
