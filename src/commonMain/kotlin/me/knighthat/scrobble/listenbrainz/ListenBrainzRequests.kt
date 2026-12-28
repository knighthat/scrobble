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

import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import me.knighthat.scrobble.ExperimentalScrobbleApi

/** What a submission of listens is. */
@ExperimentalScrobbleApi
enum class ListenBrainzListenType {
    /** The one song that just started. */
    PlayingNow,

    /** One song listened to. */
    Single,

    /** Songs listened to earlier. */
    Import,
}

/** @property listenedAt when playback started, `null` for the song playing now */
@ExperimentalScrobbleApi
data class ListenBrainzSubmission(
    val artist: String,
    val track: String,
    val listenedAt: Instant? = null,
    val release: String? = null,
    val duration: Duration? = null,
)

/**
 * A cover art grid to draw.
 *
 * @property background "transparent", "white" or "black"
 * @property tiles the cells each cover takes, like "0,1,4,5"
 */
@OptIn(ExperimentalSerializationApi::class)
@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzCoverGrid(
    val background: String,
    @SerialName("image_size") val imageSize: Int,
    val dimension: Int,
    @SerialName("release_mbids") val releaseMbids: List<String>,
    // The server wants both, also when they are left as they are
    @EncodeDefault @SerialName("skip-missing") val skipMissing: Boolean = true,
    @EncodeDefault @SerialName("show-caa") val showCaa: Boolean = true,
    val caption: Boolean? = null,
    val tiles: List<String>? = null,
)

/** Settings of the website's player, what is `null` isn't sent. */
@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPlayerPreferences(
    val brainzplayerEnabled: Boolean? = null,
    val youtubeEnabled: Boolean? = null,
    val spotifyEnabled: Boolean? = null,
    val soundcloudEnabled: Boolean? = null,
    val appleMusicEnabled: Boolean? = null,
    val funkwhaleEnabled: Boolean? = null,
    val navidromeEnabled: Boolean? = null,
    val internetArchiveEnabled: Boolean? = null,
    val notificationsEnabled: Boolean? = null,
    val dataSourcesPriority: List<String>? = null,
)
