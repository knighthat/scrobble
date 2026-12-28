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

import me.knighthat.scrobble.Scrobbler
import me.knighthat.scrobble.SignInResult
import kotlin.time.Duration
import kotlin.time.Instant
import me.knighthat.scrobble.ExperimentalScrobbleApi

/**
 * Last.fm's API, grouped as Last.fm groups it. A `sessionKey` comes from signing in. Sending
 * scrobbles is better left to [Scrobbler.scrobble], which keeps what couldn't be sent.
 */
@ExperimentalScrobbleApi
interface LastFm : Scrobbler {

    /** Signs in as [userName] with [sessionKey], without asking Last.fm. */
    suspend fun signIn(userName: String, sessionKey: String): SignInResult

    val auth: Auth
    val album: Album
    val artist: Artist
    val chart: Chart
    val geo: Geo
    val library: Library
    val tag: Tag
    val track: Track
    val user: User

    interface Auth {

        /**
         * The page where the user lets the app in, which then sends the browser to [callback] with
         * a token for [getSession].
         */
        fun authorizeUrl(callback: String): String

        /** Whose [sessionKey] is. */
        suspend fun getSessionUser(sessionKey: String): LastFmAnswer<LastFmUserInfo>

        /** Trades [token], which the user let the app in with, for their session. */
        suspend fun getSession(token: String): SessionResult

        /** Signs in with the user's name and password, neither is kept. */
        suspend fun getMobileSession(userName: String, password: String): SessionResult

        /** A token the user has yet to let in, for [getSession]. */
        suspend fun getToken(): LastFmAnswer<String>
    }

    interface Album {

        suspend fun getInfo(
            artist: String? = null,
            album: String? = null,
            mbid: String? = null,
            autocorrect: Boolean? = null,
            username: String? = null,
            lang: String? = null,
        ): LastFmAnswer<LastFmAlbumInfo>

        /** The tags one user put on the album, either [user] or the one of [sessionKey]. */
        suspend fun getTags(
            artist: String? = null,
            album: String? = null,
            mbid: String? = null,
            user: String? = null,
            sessionKey: String? = null,
            autocorrect: Boolean? = null,
        ): LastFmAnswer<LastFmTagList>

        /** The most used tags of the album. */
        suspend fun getTopTags(
            artist: String? = null,
            album: String? = null,
            mbid: String? = null,
            autocorrect: Boolean? = null,
        ): LastFmAnswer<LastFmTopTags>

        suspend fun search(
            album: String,
            limit: Int? = null,
            page: Int? = null,
        ): LastFmAnswer<LastFmAlbumSearchResults>

        /** Puts [tags], 10 at most, on the album for the user of [sessionKey]. */
        suspend fun addTags(
            sessionKey: String,
            artist: String,
            album: String,
            tags: List<String>,
        ): LastFmAnswer<Unit>

        /** Takes the user's [tag] off the album. */
        suspend fun removeTag(
            sessionKey: String,
            artist: String,
            album: String,
            tag: String,
        ): LastFmAnswer<Unit>
    }

    interface Artist {

        suspend fun getInfo(
            artist: String? = null,
            mbid: String? = null,
            autocorrect: Boolean? = null,
            username: String? = null,
            lang: String? = null,
        ): LastFmAnswer<LastFmArtistInfo>

        suspend fun getCorrection(artist: String): LastFmAnswer<LastFmCorrections>

        suspend fun getSimilar(
            artist: String? = null,
            mbid: String? = null,
            limit: Int? = null,
            autocorrect: Boolean? = null,
        ): LastFmAnswer<LastFmSimilarArtists>

        /** The tags one user put on the artist, either [user] or the one of [sessionKey]. */
        suspend fun getTags(
            artist: String? = null,
            mbid: String? = null,
            user: String? = null,
            sessionKey: String? = null,
            autocorrect: Boolean? = null,
        ): LastFmAnswer<LastFmTagList>

        /** The most used tags of the artist. */
        suspend fun getTopTags(
            artist: String? = null,
            mbid: String? = null,
            autocorrect: Boolean? = null,
        ): LastFmAnswer<LastFmTopTags>

        suspend fun getTopAlbums(
            artist: String? = null,
            mbid: String? = null,
            limit: Int? = null,
            page: Int? = null,
            autocorrect: Boolean? = null,
        ): LastFmAnswer<LastFmArtistTopAlbums>

        suspend fun getTopTracks(
            artist: String? = null,
            mbid: String? = null,
            limit: Int? = null,
            page: Int? = null,
            autocorrect: Boolean? = null,
        ): LastFmAnswer<LastFmArtistTopTracks>

        suspend fun search(
            artist: String,
            limit: Int? = null,
            page: Int? = null,
        ): LastFmAnswer<LastFmArtistSearchResults>

        /** Puts [tags], 10 at most, on the artist for the user of [sessionKey]. */
        suspend fun addTags(
            sessionKey: String,
            artist: String,
            tags: List<String>,
        ): LastFmAnswer<Unit>

        /** Takes the user's [tag] off the artist. */
        suspend fun removeTag(
            sessionKey: String,
            artist: String,
            tag: String,
        ): LastFmAnswer<Unit>
    }

    interface Chart {

        suspend fun getTopArtists(limit: Int? = null, page: Int? = null): LastFmAnswer<LastFmChartedArtists>

        suspend fun getTopTracks(limit: Int? = null, page: Int? = null): LastFmAnswer<LastFmRankedTracks>

        suspend fun getTopTags(limit: Int? = null, page: Int? = null): LastFmAnswer<LastFmRankedTags>
    }

    interface Geo {

        /** @param country its name in ISO 3166-1, like "Spain" */
        suspend fun getTopArtists(
            country: String,
            limit: Int? = null,
            page: Int? = null,
        ): LastFmAnswer<LastFmRankedArtists>

        /** @param location a metro in [country] */
        suspend fun getTopTracks(
            country: String,
            location: String? = null,
            limit: Int? = null,
            page: Int? = null,
        ): LastFmAnswer<LastFmRankedTracks>
    }

    interface Library {

        suspend fun getArtists(
            user: String,
            limit: Int? = null,
            page: Int? = null,
        ): LastFmAnswer<LastFmChartedArtists>
    }

    interface Tag {

        suspend fun getInfo(tag: String, lang: String? = null): LastFmAnswer<LastFmTagInfo>

        suspend fun getSimilar(tag: String): LastFmAnswer<LastFmSimilarTags>

        suspend fun getTopAlbums(
            tag: String,
            limit: Int? = null,
            page: Int? = null,
        ): LastFmAnswer<LastFmRankedAlbums>

        suspend fun getTopArtists(
            tag: String,
            limit: Int? = null,
            page: Int? = null,
        ): LastFmAnswer<LastFmRankedArtists>

        suspend fun getTopTracks(
            tag: String,
            limit: Int? = null,
            page: Int? = null,
        ): LastFmAnswer<LastFmRankedTracks>

        /** The most used tags of all. */
        suspend fun getTopTags(): LastFmAnswer<LastFmGlobalTags>

        suspend fun getWeeklyChartList(tag: String): LastFmAnswer<LastFmWeeklyChartList>
    }

    interface Track {

        /** Adds [scrobbles], 50 at most, to the history. Unlike [Scrobbler.scrobble], nothing is kept. */
        suspend fun scrobble(
            sessionKey: String,
            scrobbles: List<LastFmScrobble>,
        ): LastFmAnswer<LastFmScrobbles>

        /** Says [track] started playing for the user of [sessionKey]. */
        suspend fun updateNowPlaying(
            sessionKey: String,
            artist: String,
            track: String,
            album: String? = null,
            duration: Duration? = null,
        ): LastFmAnswer<LastFmNowPlaying>

        suspend fun getInfo(
            artist: String? = null,
            track: String? = null,
            mbid: String? = null,
            autocorrect: Boolean? = null,
            username: String? = null,
        ): LastFmAnswer<LastFmTrackInfo>

        suspend fun getCorrection(artist: String, track: String): LastFmAnswer<LastFmCorrections>

        suspend fun getSimilar(
            artist: String? = null,
            track: String? = null,
            mbid: String? = null,
            limit: Int? = null,
            autocorrect: Boolean? = null,
        ): LastFmAnswer<LastFmSimilarTracks>

        /** The tags one user put on the track, either [user] or the one of [sessionKey]. */
        suspend fun getTags(
            artist: String? = null,
            track: String? = null,
            mbid: String? = null,
            user: String? = null,
            sessionKey: String? = null,
            autocorrect: Boolean? = null,
        ): LastFmAnswer<LastFmTagList>

        /** The most used tags of the track. */
        suspend fun getTopTags(
            artist: String? = null,
            track: String? = null,
            mbid: String? = null,
            autocorrect: Boolean? = null,
        ): LastFmAnswer<LastFmTopTags>

        suspend fun search(
            track: String,
            artist: String? = null,
            limit: Int? = null,
            page: Int? = null,
        ): LastFmAnswer<LastFmTrackSearchResults>

        suspend fun love(
            sessionKey: String,
            artist: String,
            track: String,
        ): LastFmAnswer<Unit>

        suspend fun unlove(
            sessionKey: String,
            artist: String,
            track: String,
        ): LastFmAnswer<Unit>

        /** Puts [tags], 10 at most, on the track for the user of [sessionKey]. */
        suspend fun addTags(
            sessionKey: String,
            artist: String,
            track: String,
            tags: List<String>,
        ): LastFmAnswer<Unit>

        /** Takes the user's [tag] off the track. */
        suspend fun removeTag(
            sessionKey: String,
            artist: String,
            track: String,
            tag: String,
        ): LastFmAnswer<Unit>
    }

    interface User {

        suspend fun getInfo(user: String): LastFmAnswer<LastFmUserInfo>

        suspend fun getFriends(
            user: String,
            recentTracks: Boolean? = null,
            limit: Int? = null,
            page: Int? = null,
        ): LastFmAnswer<LastFmFriends>

        suspend fun getLovedTracks(
            user: String,
            limit: Int? = null,
            page: Int? = null,
        ): LastFmAnswer<LastFmLovedTracks>

        /** What [user] put [tag] on. */
        suspend fun getPersonalTags(
            user: String,
            tag: String,
            type: LastFmTaggingType,
            limit: Int? = null,
            page: Int? = null,
        ): LastFmAnswer<LastFmTaggings>

        suspend fun getRecentTracks(
            user: String,
            from: Instant? = null,
            to: Instant? = null,
            extended: Boolean? = null,
            limit: Int? = null,
            page: Int? = null,
        ): LastFmAnswer<LastFmRecentTracks>

        suspend fun getTopArtists(
            user: String,
            period: LastFmPeriod? = null,
            limit: Int? = null,
            page: Int? = null,
        ): LastFmAnswer<LastFmTopArtists>

        suspend fun getTopAlbums(
            user: String,
            period: LastFmPeriod? = null,
            limit: Int? = null,
            page: Int? = null,
        ): LastFmAnswer<LastFmTopAlbums>

        suspend fun getTopTracks(
            user: String,
            period: LastFmPeriod? = null,
            limit: Int? = null,
            page: Int? = null,
        ): LastFmAnswer<LastFmTopTracks>

        suspend fun getTopTags(user: String, limit: Int? = null): LastFmAnswer<LastFmTopTags>

        suspend fun getWeeklyChartList(user: String): LastFmAnswer<LastFmWeeklyChartList>

        /** A range of [getWeeklyChartList], the latest without [from] and [to]. */
        suspend fun getWeeklyArtistChart(
            user: String,
            from: Instant? = null,
            to: Instant? = null,
        ): LastFmAnswer<LastFmWeeklyArtistChart>

        /** A range of [getWeeklyChartList], the latest without [from] and [to]. */
        suspend fun getWeeklyAlbumChart(
            user: String,
            from: Instant? = null,
            to: Instant? = null,
        ): LastFmAnswer<LastFmWeeklyAlbumChart>

        /** A range of [getWeeklyChartList], the latest without [from] and [to]. */
        suspend fun getWeeklyTrackChart(
            user: String,
            from: Instant? = null,
            to: Instant? = null,
        ): LastFmAnswer<LastFmWeeklyTrackChart>
    }
}
