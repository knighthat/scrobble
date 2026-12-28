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

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import me.knighthat.scrobble.ExperimentalScrobbleApi
import me.knighthat.scrobble.lastfm.OneOrMany

// JSPF, the playlist format ListenBrainz takes and gives, https://musicbrainz.org/doc/jspf

/**
 * @property identifier its address on ListenBrainz, not set when creating one
 * @property annotation its description
 */
@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPlaylist(
    val title: String? = null,
    val annotation: String? = null,
    val creator: String? = null,
    val date: String? = null,
    val identifier: String? = null,
    @SerialName("track") val tracks: List<ListenBrainzPlaylistTrack> = emptyList(),
    val extension: ListenBrainzPlaylistExtension? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPlaylistExtension(
    @SerialName("https://musicbrainz.org/doc/jspf#playlist")
    val details: ListenBrainzPlaylistDetails? = null,
)

/** @property isPublic has to be given when creating a playlist */
@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPlaylistDetails(
    @SerialName("public") val isPublic: Boolean? = null,
    val creator: String? = null,
    val collaborators: List<String> = emptyList(),
    @SerialName("created_for") val createdFor: String? = null,
    @SerialName("copied_from_mbid") val copiedFrom: String? = null,
    @SerialName("copied_from_deleted") val copiedFromDeleted: Boolean? = null,
    @SerialName("last_modified_at") val lastModifiedAt: String? = null,
    @SerialName("additional_metadata") val additional: ListenBrainzPlaylistMetadata? = null,
)

/** @property identifier the recording's address on MusicBrainz */
@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPlaylistTrack(
    @Serializable(with = OneOrMany::class) val identifier: List<String> = emptyList(),
    val title: String? = null,
    val creator: String? = null,
    val album: String? = null,
    val duration: Long? = null,
    val extension: ListenBrainzPlaylistTrackExtension? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPlaylistEntry(val playlist: ListenBrainzPlaylist? = null)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPlaylists(
    val playlists: List<ListenBrainzPlaylistEntry> = emptyList(),
    val count: Int = 0,
    val offset: Int = 0,
    @SerialName("playlist_count") val totalCount: Int = 0,
)

/** What ListenBrainz notes about a playlist. */
@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPlaylistMetadata(
    val tags: List<String> = emptyList(),
    @SerialName("algorithm_metadata") val algorithm: ListenBrainzPlaylistAlgorithm? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    /** Where it was exported to, by the name of the service. */
    @SerialName("external_urls") val externalUrls: Map<String, String?> = emptyMap(),
    @SerialName("cover_art") val coverArt: ListenBrainzPlaylistCoverArt? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPlaylistAlgorithm(@SerialName("source_patch") val sourcePatch: String? = null)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPlaylistCoverArt(val dimension: Int? = null, val layout: Int? = null)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPlaylistTrackExtension(
    @SerialName("https://musicbrainz.org/doc/jspf#track")
    val details: ListenBrainzPlaylistTrackDetails? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPlaylistTrackDetails(
    @SerialName("added_at") val addedAt: String? = null,
    @SerialName("added_by") val addedBy: String? = null,
    @SerialName("artist_identifiers") val artistIdentifiers: List<String> = emptyList(),
    @SerialName("release_identifier") val releaseIdentifier: String? = null,
    @SerialName("additional_metadata") val additional: ListenBrainzPlaylistTrackMetadata? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPlaylistTrackMetadata(
    val artists: List<ListenBrainzArtist> = emptyList(),
    @SerialName("caa_id") val caaId: Long? = null,
    @SerialName("caa_release_mbid") val caaReleaseMbid: String? = null,
)
