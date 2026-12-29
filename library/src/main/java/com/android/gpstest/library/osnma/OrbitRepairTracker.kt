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

/** The state of one of the 8 blocks (I/NAV words) with a satellite's orbit and clock data */
enum class OrbitBlock {
    RECEIVED,

    /** Calculated from the other blocks by the error correction, and not received since */
    REBUILT,
    MISSING
}

/**
 * The current orbit and clock data set of a satellite: 4 blocks with the data (word types 1 to 4)
 * and 4 for the repair (word types 17 to 20). Any 4 of the 8 are enough.
 */
data class SatelliteOrbitBlocks(
    val svn: Int,
    val data: List<OrbitBlock>,
    val repair: List<OrbitBlock>
) {
    val complete: Boolean get() = OrbitBlock.MISSING !in data

    /** How many more blocks have to arrive, 0 if complete */
    val needed: Int
        get() = if (complete) 0 else {
            (BLOCKS_NEEDED - (data + repair).count { it == OrbitBlock.RECEIVED }).coerceAtLeast(1)
        }

    companion object {
        const val BLOCKS_NEEDED = 4
    }
}

/** What the error correction did for the orbit data since the start, see [OrbitRepairTracker] */
data class OrbitRepairState(
    /** Data sets seen: a satellite sends a new one at least every few hours, usually more often */
    val sets: Int = 0,
    /** Sets that were complete earlier than without repair, as the lost blocks came later */
    val earlier: Int = 0,
    /** By how much: the median of [earlier] */
    val typicalSecondsEarlier: Long? = null,
    /** Sets that are only complete because of the repair */
    val onlyByRepair: Int = 0,
    /** Data blocks of all sets that haven't been received */
    val notReceived: Int = 0,
    /** Of [notReceived], the ones that were rebuilt */
    val rebuilt: Int = 0,
    /** The satellites received lately, by number */
    val satellites: List<SatelliteOrbitBlocks> = emptyList()
)

/**
 * Follows which blocks of the orbit data arrive, and which are rebuilt by the Reed-Solomon error
 * correction. Satellites repeat their data all the time, so just counting rebuilt blocks says
 * little: most of them arrive a bit later anyway. What counts is how much earlier a set was
 * complete, and which blocks never arrived.
 *
 * A set counts from its first data block on, received or rebuilt. Not thread safe.
 */
class OrbitRepairTracker {

    /** @param iod its number (IODnav), or [UNKNOWN] plus the last 2 bits */
    private class DataSet(var iod: Int) {
        var received = 0
        var rebuilt = 0
        var repairReceived = 0
        var completeWithout: Long? = null
        var completeWith: Long? = null

        fun update(seconds: Long) {
            if (completeWithout == null && received == ALL) completeWithout = seconds
            if (completeWith == null && (received or rebuilt) == ALL) completeWith = seconds
        }
    }

    // Its own decoder, so nothing here can change what the app verifies
    private val decoder = ReedSolomonCedStore()
    private val current = HashMap<Int, DataSet>()
    private val finished = ArrayList<DataSet>()
    private val lastSeen = HashMap<Int, Long>()
    private var latest = 0L

    fun feed(svn: Int, gst: Gst, word: ByteArray) {
        if (word.size != 16) return
        val seconds = gst.totalSeconds
        lastSeen[svn] = seconds
        latest = maxOf(latest, seconds)
        when (val type = Bits.readInt(word, 0, 6)) {
            in 1..4 -> {
                val set = dataSet(svn, Bits.readInt(word, 6, 10))
                set.received = set.received or (1 shl (type - 1))
            }
            // The repair blocks only have the last 2 bits of the number of the set
            in 17..20 -> {
                val lsb = Bits.readInt(word, 14, 2)
                val set = current[svn]?.takeIf { it.iod and 3 == lsb }
                    ?: startSet(svn, UNKNOWN + lsb)
                set.repairReceived = set.repairReceived or (1 shl (type - 17))
            }
            else -> return
        }
        for ((type, rebuilt) in decoder.feed(svn, gst, word)) {
            val set = dataSet(svn, Bits.readInt(rebuilt, 6, 10))
            set.rebuilt = set.rebuilt or (1 shl (type - 1))
        }
        current[svn]?.update(seconds)
    }

    /** The set with this number, continuing one that so far only had repair blocks */
    private fun dataSet(svn: Int, iod: Int): DataSet {
        val set = current[svn]
        if (set != null) {
            if (set.iod == iod) return set
            if (set.iod >= UNKNOWN && set.iod and 3 == iod and 3) return set.also { it.iod = iod }
        }
        return startSet(svn, iod)
    }

    private fun startSet(svn: Int, iod: Int): DataSet {
        current[svn]?.let { if (it.counts) finished += it }
        return DataSet(iod).also { current[svn] = it }
    }

    /** Sets of which only repair blocks arrived, too few to rebuild anything, aren't counted */
    private val DataSet.counts: Boolean get() = (received or rebuilt) != 0

    fun state(): OrbitRepairState {
        val sets = finished + current.values.filter { it.counts }
        val gains = sets.mapNotNull { set ->
            val without = set.completeWithout ?: return@mapNotNull null
            val with = set.completeWith ?: return@mapNotNull null
            (without - with).takeIf { it > 0 }
        }.sorted()
        return OrbitRepairState(
            sets = sets.size,
            earlier = gains.size,
            typicalSecondsEarlier = gains.getOrNull(gains.size / 2),
            onlyByRepair = sets.count { it.completeWithout == null && it.completeWith != null },
            notReceived = sets.sumOf { 4 - Integer.bitCount(it.received) },
            rebuilt = sets.sumOf { Integer.bitCount(it.rebuilt and it.received.inv()) },
            satellites = current.filterKeys { latest - (lastSeen[it] ?: 0L) <= RECENT_SECONDS }
                .toSortedMap()
                .map { (svn, set) ->
                    SatelliteOrbitBlocks(
                        svn,
                        data = blocks(set.received, set.rebuilt),
                        repair = blocks(set.repairReceived, 0)
                    )
                }
        )
    }

    private fun blocks(received: Int, rebuilt: Int) = (0 until 4).map {
        when {
            received shr it and 1 == 1 -> OrbitBlock.RECEIVED
            rebuilt shr it and 1 == 1 -> OrbitBlock.REBUILT
            else -> OrbitBlock.MISSING
        }
    }

    private companion object {
        /** All 4 data blocks */
        const val ALL = 0b1111

        /** Added to the 2 known bits while the number (10 bits) of a set isn't known */
        const val UNKNOWN = 1 shl 10

        const val RECENT_SECONDS = 300L
    }
}
