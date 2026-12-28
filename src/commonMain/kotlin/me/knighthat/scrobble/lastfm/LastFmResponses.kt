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

package me.knighthat.scrobble.lastfm

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import me.knighthat.scrobble.ExperimentalScrobbleApi

@ExperimentalScrobbleApi
@Serializable
data class LastFmAlbumInfo(
    val artist: String? = null,
    val mbid: String? = null,
    val tags: LastFmTags? = null,
    val playcount: Long? = null,
    @Serializable(with = OneOrMany::class) val image: List<LastFmImage> = emptyList(),
    val tracks: LastFmTracks? = null,
    val url: String? = null,
    val name: String? = null,
    val listeners: Long? = null,
    val wiki: LastFmWiki? = null,
    val userplaycount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmAlbumMatch(
    val name: String? = null,
    val artist: String? = null,
    val url: String? = null,
    @Serializable(with = OneOrMany::class) val image: List<LastFmImage> = emptyList(),
    val mbid: String? = null,
    val title: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmAlbumMatches(
    @Serializable(with = OneOrMany::class) val album: List<LastFmAlbumMatch> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmAlbumSearchResults(
    @SerialName("opensearch:totalResults") val totalResults: Long? = null,
    @SerialName("opensearch:startIndex") val startIndex: Long? = null,
    @SerialName("opensearch:itemsPerPage") val itemsPerPage: Long? = null,
    val albummatches: LastFmAlbumMatches? = null,
    @SerialName("@attr") val attributes: LastFmSearchQuery? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmAlbums(
    @Serializable(with = OneOrMany::class) val album: List<LastFmListedAlbum> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmArtist(
    val url: String? = null,
    val name: String? = null,
    val mbid: String? = null,
    @Serializable(with = OneOrMany::class) val image: List<LastFmImage> = emptyList(),
    val match: Double? = null,
    val listeners: Long? = null,
    val playcount: Long? = null,
    @SerialName("@attr") val attributes: LastFmRank? = null,
    val tagcount: Long? = null,
    @SerialName("#text") val text: String? = null,
    val corrected: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmArtistInfo(
    val name: String? = null,
    val mbid: String? = null,
    val url: String? = null,
    @Serializable(with = OneOrMany::class) val image: List<LastFmImage> = emptyList(),
    val ontour: String? = null,
    val stats: LastFmArtistStats? = null,
    val similar: LastFmArtists? = null,
    val tags: LastFmTags? = null,
    val bio: LastFmBio? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmArtistMatches(
    @Serializable(with = OneOrMany::class) val artist: List<LastFmArtist> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmArtistSearchResults(
    @SerialName("opensearch:totalResults") val totalResults: Long? = null,
    @SerialName("opensearch:startIndex") val startIndex: Long? = null,
    @SerialName("opensearch:itemsPerPage") val itemsPerPage: Long? = null,
    val artistmatches: LastFmArtistMatches? = null,
    @SerialName("@attr") val attributes: LastFmSearchQuery? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmArtistStats(
    val listeners: Long? = null,
    val playcount: Long? = null,
    val userplaycount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmArtistTopAlbums(
    @Serializable(with = OneOrMany::class) val album: List<LastFmListedAlbum> = emptyList(),
    @SerialName("@attr") val attributes: LastFmListPage? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmArtistTopTracks(
    @Serializable(with = OneOrMany::class) val track: List<LastFmListedTrack> = emptyList(),
    @SerialName("@attr") val attributes: LastFmListPage? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmArtists(
    @Serializable(with = OneOrMany::class) val artist: List<LastFmArtist> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmBio(
    val links: LastFmLinks? = null,
    val published: String? = null,
    val summary: String? = null,
    val content: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmChartPeriod(
    val from: Long? = null,
    val to: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmChartRange(
    val from: Long? = null,
    val user: String? = null,
    val to: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmChartedArtists(
    @Serializable(with = OneOrMany::class) val artist: List<LastFmArtist> = emptyList(),
    @SerialName("@attr") val attributes: LastFmListPage? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmCorrectedName(
    val corrected: Long? = null,
    @SerialName("#text") val text: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmCorrection(
    val artist: LastFmArtist? = null,
    @SerialName("@attr") val attributes: LastFmCorrectionFlags? = null,
    val track: LastFmCorrectionTrack? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmCorrectionFlags(
    val index: Long? = null,
    val artistcorrected: String? = null,
    val trackcorrected: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmCorrectionTrack(
    val name: String? = null,
    val mbid: String? = null,
    val url: String? = null,
    val artist: LastFmArtist? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmCorrections(
    val correction: LastFmCorrection? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmFriend(
    val name: String? = null,
    val url: String? = null,
    val country: String? = null,
    val playlists: Long? = null,
    val playcount: Long? = null,
    @Serializable(with = OneOrMany::class) val image: List<LastFmImage> = emptyList(),
    val registered: LastFmRegistered? = null,
    val realname: String? = null,
    val subscriber: Long? = null,
    val bootstrap: String? = null,
    val type: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmFriends(
    @SerialName("@attr") val attributes: LastFmListPage? = null,
    @Serializable(with = OneOrMany::class) val user: List<LastFmFriend> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmIgnoredMessage(
    val code: Long? = null,
    @SerialName("#text") val text: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmLink(
    val rel: String? = null,
    val href: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmLinks(
    val link: LastFmLink? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmListPage(
    val tag: String? = null,
    val page: Long? = null,
    val perPage: Long? = null,
    val totalPages: Long? = null,
    val total: Long? = null,
    val user: String? = null,
    val country: String? = null,
    val artist: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmListedAlbum(
    val name: String? = null,
    val mbid: String? = null,
    val url: String? = null,
    val artist: LastFmArtist? = null,
    @Serializable(with = OneOrMany::class) val image: List<LastFmImage> = emptyList(),
    @SerialName("@attr") val attributes: LastFmRank? = null,
    val playcount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmListedTrack(
    val name: String? = null,
    val playcount: Long? = null,
    val listeners: Long? = null,
    val mbid: String? = null,
    val url: String? = null,
    val artist: LastFmArtist? = null,
    @Serializable(with = OneOrMany::class) val image: List<LastFmImage> = emptyList(),
    @SerialName("@attr") val attributes: LastFmRank? = null,
    val match: Double? = null,
    val duration: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmNowPlaying(
    val artist: LastFmCorrectedName? = null,
    val track: LastFmCorrectedName? = null,
    val album: LastFmCorrectedName? = null,
    val albumArtist: LastFmCorrectedName? = null,
    val ignoredMessage: LastFmIgnoredMessage? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmRankedAlbums(
    @Serializable(with = OneOrMany::class) val album: List<LastFmListedAlbum> = emptyList(),
    @SerialName("@attr") val attributes: LastFmListPage? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmRankedArtists(
    @Serializable(with = OneOrMany::class) val artist: List<LastFmArtist> = emptyList(),
    @SerialName("@attr") val attributes: LastFmListPage? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmRankedTracks(
    @Serializable(with = OneOrMany::class) val track: List<LastFmListedTrack> = emptyList(),
    @SerialName("@attr") val attributes: LastFmListPage? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmRegistered(
    val unixtime: Long? = null,
    @SerialName("#text") val text: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmScrobbleCounts(
    val accepted: Long? = null,
    val ignored: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmScrobbledTrack(
    val artist: LastFmArtist? = null,
    val track: LastFmCorrectedName? = null,
    val album: LastFmCorrectedName? = null,
    val albumArtist: LastFmCorrectedName? = null,
    val ignoredMessage: LastFmIgnoredMessage? = null,
    val timestamp: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmScrobbles(
    @SerialName("@attr") val attributes: LastFmScrobbleCounts? = null,
    @Serializable(with = OneOrMany::class) val scrobble: List<LastFmScrobbledTrack> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmSearchQuery(
    @SerialName("for") val searchedFor: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmSimilarArtists(
    @Serializable(with = OneOrMany::class) val artist: List<LastFmArtist> = emptyList(),
    @SerialName("@attr") val attributes: LastFmSubject? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmSimilarTags(
    @Serializable(with = OneOrMany::class) val tag: List<LastFmTag> = emptyList(),
    @SerialName("@attr") val attributes: LastFmSubject? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmSimilarTracks(
    @Serializable(with = OneOrMany::class) val track: List<LastFmListedTrack> = emptyList(),
    @SerialName("@attr") val attributes: LastFmSubject? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmSubject(
    val artist: String? = null,
    val tag: String? = null,
    val track: String? = null,
    val album: String? = null,
    val user: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTag(
    val url: String? = null,
    val name: String? = null,
    val count: Long? = null,
    val reach: Long? = null,
    val taggings: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTagInfo(
    val name: String? = null,
    val total: Long? = null,
    val reach: Long? = null,
    val wiki: LastFmWiki? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTagList(
    @Serializable(with = OneOrMany::class) val tag: List<LastFmTag> = emptyList(),
    @SerialName("@attr") val attributes: LastFmSubject? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTaggedTrack(
    val name: String? = null,
    val duration: String? = null,
    val url: String? = null,
    val artist: LastFmArtist? = null,
    @Serializable(with = OneOrMany::class) val image: List<LastFmImage> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTaggedTracks(
    @Serializable(with = OneOrMany::class) val track: List<LastFmTaggedTrack> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTaggings(
    val albums: LastFmAlbums? = null,
    @SerialName("@attr") val attributes: LastFmListPage? = null,
    val artists: LastFmArtists? = null,
    val tracks: LastFmTaggedTracks? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTags(
    @Serializable(with = OneOrMany::class) val tag: List<LastFmTag> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTopTags(
    @Serializable(with = OneOrMany::class) val tag: List<LastFmTag> = emptyList(),
    @SerialName("@attr") val attributes: LastFmSubject? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTrackInfo(
    val name: String? = null,
    val mbid: String? = null,
    val url: String? = null,
    val duration: Long? = null,
    val listeners: Long? = null,
    val playcount: Long? = null,
    val artist: LastFmArtist? = null,
    val album: LastFmAlbumMatch? = null,
    val toptags: LastFmTags? = null,
    val wiki: LastFmWiki? = null,
    val userplaycount: Long? = null,
    val userloved: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTrackMatch(
    val name: String? = null,
    val artist: String? = null,
    val url: String? = null,
    val listeners: Long? = null,
    @Serializable(with = OneOrMany::class) val image: List<LastFmImage> = emptyList(),
    val mbid: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTrackMatches(
    @Serializable(with = OneOrMany::class) val track: List<LastFmTrackMatch> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTrackSearchResults(
    @SerialName("opensearch:totalResults") val totalResults: Long? = null,
    @SerialName("opensearch:startIndex") val startIndex: Long? = null,
    @SerialName("opensearch:itemsPerPage") val itemsPerPage: Long? = null,
    val trackmatches: LastFmTrackMatches? = null,
    @SerialName("@attr") val attributes: LastFmSearchQuery? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTracks(
    @Serializable(with = OneOrMany::class) val track: List<LastFmListedTrack> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmUserInfo(
    val playcount: Long? = null,
    val playlists: Long? = null,
    @SerialName("album_count") val albumCount: Long? = null,
    val bootstrap: String? = null,
    val url: String? = null,
    val age: Long? = null,
    val name: String? = null,
    @SerialName("artist_count") val artistCount: Long? = null,
    val subscriber: Long? = null,
    @SerialName("track_count") val trackCount: Long? = null,
    val realname: String? = null,
    @Serializable(with = OneOrMany::class) val image: List<LastFmImage> = emptyList(),
    val registered: LastFmRegistered? = null,
    val country: String? = null,
    val gender: String? = null,
    val corrections: String? = null,
    val type: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmWeeklyAlbumChart(
    @Serializable(with = OneOrMany::class) val album: List<LastFmListedAlbum> = emptyList(),
    @SerialName("@attr") val attributes: LastFmChartRange? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmWeeklyArtistChart(
    @Serializable(with = OneOrMany::class) val artist: List<LastFmArtist> = emptyList(),
    @SerialName("@attr") val attributes: LastFmChartRange? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmWeeklyChartList(
    @Serializable(with = OneOrMany::class) val chart: List<LastFmChartPeriod> = emptyList(),
    @SerialName("@attr") val attributes: LastFmSubject? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmWeeklyTrackChart(
    @Serializable(with = OneOrMany::class) val track: List<LastFmListedTrack> = emptyList(),
    @SerialName("@attr") val attributes: LastFmChartRange? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmWiki(
    val published: String? = null,
    val summary: String? = null,
    val content: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmRankedTags(
    @Serializable(with = OneOrMany::class) val tag: List<LastFmTag> = emptyList(),
    @SerialName("@attr") val attributes: LastFmListPage? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmGlobalTags(
    @Serializable(with = OneOrMany::class) val tag: List<LastFmTag> = emptyList(),
    @SerialName("@attr") val attributes: LastFmTagOffset? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTagOffset(
    val offset: Long? = null,
    @SerialName("num_res") val count: Long? = null,
    val total: Long? = null,
)
