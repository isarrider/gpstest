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

import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException

/**
 * Fork only (isarrider/gpstest): the worldwide status of the SBAS GEOs from galmon
 * (https://galmon.eu/sbas.html), an open GNSS monitoring network run by volunteers, whose
 * receivers around the world decode the SBAS messages. Shown on the SBAS card, so every phone sees
 * which GEOs are operational and which are in test, also when the phone doesn't deliver SBAS
 * messages itself, and without a login.
 *
 * galmon publishes this as https://galmon.eu/sbas.json (see navparse.cc in
 * https://github.com/berthubert/galmon): per SBAS PRN, when it was last heard ("last-seen-s"),
 * when it last sent Message Type 0 ("last-type-0-s"), "health" ("OK", or "DON'T USE" if it sent
 * Message Type 0 within 59 s of its last message) and the receivers that heard it ("perrecv").
 * It holds no corrections.
 *
 * Off by default (Settings → SBAS): when on, the phone contacts galmon.eu, which sees its IP
 * address. Fetched at most once a minute, and only while the SBAS card is open ([refreshLoop] is
 * run by the card). galmon states no terms for this data; it's a volunteer project, so keep the
 * load low.
 */
object GalmonSbasStatus {

    private const val TAG = "GalmonSbasStatus"

    const val URL = "https://galmon.eu/sbas.json"

    /** How often the status is fetched while the card is open */
    const val INTERVAL_MILLIS = 60_000L

    /** A GEO not heard by any galmon receiver for this long counts as not heard */
    const val NOT_HEARD_SECONDS = 300L

    private const val TIMEOUT_MILLIS = 10_000

    /** One SBAS GEO as galmon sees it */
    data class Geo(
        val prn: Int,
        /** galmon's "health": false if it said "DON'T USE" (Message Type 0, e.g. in test) */
        val ok: Boolean,
        /** Seconds since a galmon receiver last heard it */
        val lastSeenSeconds: Long,
        /** Number of galmon receivers that heard it */
        val receivers: Int
    ) {
        /** Heard by galmon recently (see [NOT_HEARD_SECONDS]) */
        val heard: Boolean get() = lastSeenSeconds <= NOT_HEARD_SECONDS
    }

    /** What the card shows */
    data class State(
        /** The GEOs by PRN from the last successful fetch, empty before the first */
        val geos: Map<Int, Geo> = emptyMap(),
        /** SystemClock.elapsedRealtime() of the last successful fetch, null before the first */
        val fetchedElapsedMillis: Long? = null,
        /** Why the last fetch failed, null if it worked */
        val error: String? = null,
        /** It failed because the server's address couldn't be looked up: most likely offline */
        val offline: Boolean = false
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    /**
     * Reads galmon's sbas.json: the GEOs by PRN (only SBAS PRNs 120-158; entries that can't be
     * read are skipped, so a change in galmon's format doesn't break the rest)
     */
    fun parse(json: String): Map<Int, Geo> {
        val root = JSONObject(json)
        val geos = HashMap<Int, Geo>()
        for (key in root.keys()) {
            val prn = key.toIntOrNull() ?: continue
            if (prn !in 120..158) continue
            val item = root.optJSONObject(key) ?: continue
            if (!item.has("last-seen-s")) continue
            geos[prn] = Geo(
                prn = prn,
                ok = item.optString("health") == "OK",
                lastSeenSeconds = item.optLong("last-seen-s"),
                receivers = item.optJSONObject("perrecv")?.length() ?: 0
            )
        }
        return geos
    }

    /**
     * Fetches the status now and keeps it in [state]; a failure keeps the previous GEOs and sets
     * [State.error]
     */
    suspend fun refresh() {
        try {
            val json = withContext(Dispatchers.IO) { download() }
            _state.value = State(parse(json), SystemClock.elapsedRealtime(), null)
        } catch (e: Exception) {
            Log.w(TAG, "galmon SBAS status failed: $e")
            _state.value = _state.value.copy(
                error = e.message ?: e.javaClass.simpleName,
                offline = e is UnknownHostException
            )
        }
    }

    /**
     * Fetches the status every [INTERVAL_MILLIS] until the calling coroutine is cancelled (the
     * card runs this while it's open and the setting is on). The first fetch waits if the last
     * one was less than [INTERVAL_MILLIS] ago, e.g. after reopening the card.
     */
    suspend fun refreshLoop() {
        while (true) {
            val last = _state.value.fetchedElapsedMillis
            val wait = if (last == null) 0 else INTERVAL_MILLIS - (SystemClock.elapsedRealtime() - last)
            if (wait > 0) delay(wait)
            refresh()
            delay(INTERVAL_MILLIS)
        }
    }

    private fun download(): String {
        val connection = URL(URL).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            connection.setRequestProperty("User-Agent", "GPSTest-fork (github.com/isarrider/gpstest)")
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IllegalStateException("HTTP $code")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
