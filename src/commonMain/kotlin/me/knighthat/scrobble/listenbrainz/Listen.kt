/*
 * Copyright (C) 2026 KnightHat
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package me.knighthat.scrobble.listenbrainz

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import me.knighthat.scrobble.ClientInfo
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * One song someone listens or listened to.
 *
 * @property artist everyone credited, as one text
 * @property track title of the song
 * @property release title of its album, `null` when not known
 * @property duration length of the song, `null` when not known
 * @property listenedAt when playback of it started, `null` for the song playing now
 */
internal data class Listen(
    val artist: String,
    val track: String,
    val release: String? = null,
    val duration: Duration? = null,
    val listenedAt: Instant? = null,
) {

    companion object {

        /** ListenBrainz refuses listens from before this time, 2002-10-01. */
        val EARLIEST: Instant = Instant.fromEpochSeconds(1_033_430_400)
    }
}

/** What a submission is, [value] as the API names it. */
internal enum class ListenType(internal val value: String) {
    /** The song that just started, ListenBrainz keeps it only while it plays. */
    PLAYING_NOW("playing_now"),

    /** One song listened to. */
    SINGLE("single"),

    /** Songs listened to earlier, saved until they could be sent. */
    IMPORT("import"),
}

/** The listen as an entry of a submission's payload. */
internal fun Listen.toJson(type: ListenType, clientInfo: ClientInfo): JsonObject = buildJsonObject {
    // The song playing now must not carry a time
    if (type != ListenType.PLAYING_NOW)
        put("listened_at", requireNotNull(listenedAt) { "A listen needs its time" }.epochSeconds)
    putJsonObject("track_metadata") {
        put("artist_name", artist)
        put("track_name", track)
        release?.takeIf { it.isNotBlank() }?.let { put("release_name", it) }
        putJsonObject("additional_info") {
            put("media_player", clientInfo.name)
            put("submission_client", clientInfo.name)
            put("submission_client_version", clientInfo.version)
            duration?.takeIf { it.isPositive() }?.let { put("duration_ms", it.inWholeMilliseconds) }
        }
    }
}
