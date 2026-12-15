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

package me.knighthat.scrobble

import kotlin.time.Duration
import kotlin.time.Instant

/**
 * A song as a service that keeps listening histories is told about it.
 *
 * @property title as the user sees it
 * @property artist everyone credited, as one text
 * @property album `null` when not known
 * @property duration `null` when not known
 * @property songId the caller's id of the song, empty when it has none
 * @property firstArtist the main artist alone, `null` when not known
 * @property source the caller's name for where the song comes from, `null` when it doesn't tell
 * them apart. Never sent, it is for [ScrobbleSettings.allows]
 */
data class ScrobbleTrack(
    val title: String,
    val artist: String,
    val album: String? = null,
    val duration: Duration? = null,
    val songId: String = "",
    val firstArtist: String? = null,
    val source: String? = null,
)

/**
 * A service that is told what the user listens to. Both calls return at once, whatever has to be
 * sent is sent on the service's own.
 */
interface Scrobbler {

    /** [track] started playing. */
    fun nowPlaying(track: ScrobbleTrack)

    /** [track] was played long enough to count as listened to, its playback began at [startedAt]. */
    fun listened(track: ScrobbleTrack, startedAt: Instant)
}
