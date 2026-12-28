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

import kotlin.time.Duration
import kotlin.time.Instant
import me.knighthat.scrobble.ExperimentalScrobbleApi

@OptIn(ExperimentalScrobbleApi::class)
internal class LastFmImpl(private val requests: LastFmClient) : LastFm {

    override val auth = object : LastFm.Auth {
        override suspend fun getSession(token: String): SessionResult =
            requests.session(token)
        override suspend fun getMobileSession(userName: String, password: String): SessionResult =
            requests.mobileSession(userName, password)
        override suspend fun getToken(): LastFmAnswer<String> =
            requests.token().read("token")
    }

    override val album = object : LastFm.Album {
        override suspend fun getInfo(
            artist: String?,
            album: String?,
            mbid: String?,
            autocorrect: Boolean?,
            username: String?,
            lang: String?,
        ): LastFmAnswer<LastFmAlbumInfo> =
            requests.albumInfo(artist, album, mbid, autocorrect, username, lang).read("album")
        override suspend fun getTags(
            artist: String?,
            album: String?,
            mbid: String?,
            user: String?,
            sessionKey: String?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmTagList> =
            requests.albumTags(artist, album, mbid, user, sessionKey, autocorrect).read("tags")
        override suspend fun getTopTags(
            artist: String?,
            album: String?,
            mbid: String?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmTopTags> =
            requests.albumTopTags(artist, album, mbid, autocorrect).read("toptags")
        override suspend fun search(
            album: String,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmAlbumSearchResults> =
            requests.searchAlbums(album, limit, page).read("results")
        override suspend fun addTags(
            sessionKey: String,
            artist: String,
            album: String,
            tags: List<String>,
        ): LastFmAnswer<Unit> =
            requests.albumAddTags(sessionKey, artist, album, tags).done()
        override suspend fun removeTag(
            sessionKey: String,
            artist: String,
            album: String,
            tag: String,
        ): LastFmAnswer<Unit> =
            requests.albumRemoveTag(sessionKey, artist, album, tag).done()
    }

    override val artist = object : LastFm.Artist {
        override suspend fun getInfo(
            artist: String?,
            mbid: String?,
            autocorrect: Boolean?,
            username: String?,
            lang: String?,
        ): LastFmAnswer<LastFmArtistInfo> =
            requests.artistInfo(artist, mbid, autocorrect, username, lang).read("artist")
        override suspend fun getCorrection(artist: String): LastFmAnswer<LastFmCorrections> =
            requests.artistCorrection(artist).read("corrections")
        override suspend fun getSimilar(
            artist: String?,
            mbid: String?,
            limit: Int?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmSimilarArtists> =
            requests.similarArtists(artist, mbid, limit, autocorrect).read("similarartists")
        override suspend fun getTags(
            artist: String?,
            mbid: String?,
            user: String?,
            sessionKey: String?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmTagList> =
            requests.artistTags(artist, mbid, user, sessionKey, autocorrect).read("tags")
        override suspend fun getTopTags(
            artist: String?,
            mbid: String?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmTopTags> =
            requests.artistTopTags(artist, mbid, autocorrect).read("toptags")
        override suspend fun getTopAlbums(
            artist: String?,
            mbid: String?,
            limit: Int?,
            page: Int?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmArtistTopAlbums> =
            requests.artistTopAlbums(artist, mbid, limit, page, autocorrect).read("topalbums")
        override suspend fun getTopTracks(
            artist: String?,
            mbid: String?,
            limit: Int?,
            page: Int?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmArtistTopTracks> =
            requests.artistTopTracks(artist, mbid, limit, page, autocorrect).read("toptracks")
        override suspend fun search(
            artist: String,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmArtistSearchResults> =
            requests.searchArtists(artist, limit, page).read("results")
        override suspend fun addTags(
            sessionKey: String,
            artist: String,
            tags: List<String>,
        ): LastFmAnswer<Unit> =
            requests.artistAddTags(sessionKey, artist, tags).done()
        override suspend fun removeTag(
            sessionKey: String,
            artist: String,
            tag: String,
        ): LastFmAnswer<Unit> =
            requests.artistRemoveTag(sessionKey, artist, tag).done()
    }

    override val chart = object : LastFm.Chart {
        override suspend fun getTopArtists(limit: Int?, page: Int?): LastFmAnswer<LastFmChartedArtists> =
            requests.chartTopArtists(limit, page).read("artists")
        override suspend fun getTopTracks(limit: Int?, page: Int?): LastFmAnswer<LastFmRankedTracks> =
            requests.chartTopTracks(limit, page).read("tracks")
        override suspend fun getTopTags(limit: Int?, page: Int?): LastFmAnswer<LastFmRankedTags> =
            requests.chartTopTags(limit, page).read("tags")
    }

    override val geo = object : LastFm.Geo {
        override suspend fun getTopArtists(
            country: String,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmRankedArtists> =
            requests.countryTopArtists(country, limit, page).read("topartists")
        override suspend fun getTopTracks(
            country: String,
            location: String?,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmRankedTracks> =
            requests.countryTopTracks(country, location, limit, page).read("tracks")
    }

    override val library = object : LastFm.Library {
        override suspend fun getArtists(
            user: String,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmChartedArtists> =
            requests.libraryArtists(user, limit, page).read("artists")
    }

    override val tag = object : LastFm.Tag {
        override suspend fun getInfo(tag: String, lang: String?): LastFmAnswer<LastFmTagInfo> =
            requests.tagInfo(tag, lang).read("tag")
        override suspend fun getSimilar(tag: String): LastFmAnswer<LastFmSimilarTags> =
            requests.similarTags(tag).read("similartags")
        override suspend fun getTopAlbums(
            tag: String,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmRankedAlbums> =
            requests.tagTopAlbums(tag, limit, page).read("albums")
        override suspend fun getTopArtists(
            tag: String,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmRankedArtists> =
            requests.tagTopArtists(tag, limit, page).read("topartists")
        override suspend fun getTopTracks(
            tag: String,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmRankedTracks> =
            requests.tagTopTracks(tag, limit, page).read("tracks")
        override suspend fun getTopTags(): LastFmAnswer<LastFmGlobalTags> =
            requests.topTags().read("toptags")
        override suspend fun getWeeklyChartList(tag: String): LastFmAnswer<LastFmWeeklyChartList> =
            requests.tagWeeklyChartList(tag).read("weeklychartlist")
    }

    override val track = object : LastFm.Track {

        override suspend fun scrobble(
            sessionKey: String,
            scrobbles: List<LastFmScrobble>,
        ): LastFmAnswer<LastFmScrobbles> =
            requests.scrobbleAll(
                sessionKey,
                scrobbles.map {
                    LastFmTrack(it.artist, it.title, it.album, it.duration, it.startedAt)
                },
            ).read("scrobbles")
        override suspend fun updateNowPlaying(
            sessionKey: String,
            artist: String,
            track: String,
            album: String?,
            duration: Duration?,
        ): LastFmAnswer<LastFmNowPlaying> =
            requests.nowPlaying(sessionKey, artist, track, album, duration).read("nowplaying")
        override suspend fun getInfo(
            artist: String?,
            track: String?,
            mbid: String?,
            autocorrect: Boolean?,
            username: String?,
        ): LastFmAnswer<LastFmTrackInfo> =
            requests.trackInfo(artist, track, mbid, autocorrect, username).read("track")
        override suspend fun getCorrection(
            artist: String,
            track: String,
        ): LastFmAnswer<LastFmCorrections> =
            requests.trackCorrection(artist, track).read("corrections")
        override suspend fun getSimilar(
            artist: String?,
            track: String?,
            mbid: String?,
            limit: Int?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmSimilarTracks> =
            requests.similarTracks(artist, track, mbid, limit, autocorrect).read("similartracks")
        override suspend fun getTags(
            artist: String?,
            track: String?,
            mbid: String?,
            user: String?,
            sessionKey: String?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmTagList> =
            requests.trackTags(artist, track, mbid, user, sessionKey, autocorrect).read("tags")
        override suspend fun getTopTags(
            artist: String?,
            track: String?,
            mbid: String?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmTopTags> =
            requests.trackTopTags(artist, track, mbid, autocorrect).read("toptags")
        override suspend fun search(
            track: String,
            artist: String?,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmTrackSearchResults> =
            requests.searchTracks(track, artist, limit, page).read("results")
        override suspend fun love(
            sessionKey: String,
            artist: String,
            track: String,
        ): LastFmAnswer<Unit> =
            requests.love(sessionKey, artist, track).done()
        override suspend fun unlove(
            sessionKey: String,
            artist: String,
            track: String,
        ): LastFmAnswer<Unit> =
            requests.unlove(sessionKey, artist, track).done()
        override suspend fun addTags(
            sessionKey: String,
            artist: String,
            track: String,
            tags: List<String>,
        ): LastFmAnswer<Unit> =
            requests.trackAddTags(sessionKey, artist, track, tags).done()
        override suspend fun removeTag(
            sessionKey: String,
            artist: String,
            track: String,
            tag: String,
        ): LastFmAnswer<Unit> =
            requests.trackRemoveTag(sessionKey, artist, track, tag).done()
    }

    override val user = object : LastFm.User {
        override suspend fun getInfo(user: String): LastFmAnswer<LastFmUserInfo> =
            requests.userInfo(user).read("user")
        override suspend fun getFriends(
            user: String,
            recentTracks: Boolean?,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmFriends> =
            requests.friends(user, recentTracks, limit, page).read("friends")
        override suspend fun getLovedTracks(
            user: String,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmLovedTracks> =
            requests.lovedTracks(user, limit, page).read("lovedtracks")
        override suspend fun getPersonalTags(
            user: String,
            tag: String,
            type: LastFmTaggingType,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmTaggings> =
            requests.personalTags(user, tag, type, limit, page).read("taggings")
        override suspend fun getRecentTracks(
            user: String,
            from: Instant?,
            to: Instant?,
            extended: Boolean?,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmRecentTracks> =
            requests.recentTracks(user, from, to, extended, limit, page).read("recenttracks")
        override suspend fun getTopArtists(
            user: String,
            period: LastFmPeriod?,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmTopArtists> =
            requests.userTopArtists(user, period, limit, page).read("topartists")
        override suspend fun getTopAlbums(
            user: String,
            period: LastFmPeriod?,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmTopAlbums> =
            requests.userTopAlbums(user, period, limit, page).read("topalbums")
        override suspend fun getTopTracks(
            user: String,
            period: LastFmPeriod?,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmTopTracks> =
            requests.userTopTracks(user, period, limit, page).read("toptracks")
        override suspend fun getTopTags(user: String, limit: Int?): LastFmAnswer<LastFmTopTags> =
            requests.userTopTags(user, limit).read("toptags")
        override suspend fun getWeeklyChartList(user: String): LastFmAnswer<LastFmWeeklyChartList> =
            requests.weeklyChartList(user).read("weeklychartlist")
        override suspend fun getWeeklyArtistChart(
            user: String,
            from: Instant?,
            to: Instant?,
        ): LastFmAnswer<LastFmWeeklyArtistChart> =
            requests.weeklyArtistChart(user, from, to).read("weeklyartistchart")
        override suspend fun getWeeklyAlbumChart(
            user: String,
            from: Instant?,
            to: Instant?,
        ): LastFmAnswer<LastFmWeeklyAlbumChart> =
            requests.weeklyAlbumChart(user, from, to).read("weeklyalbumchart")
        override suspend fun getWeeklyTrackChart(
            user: String,
            from: Instant?,
            to: Instant?,
        ): LastFmAnswer<LastFmWeeklyTrackChart> =
            requests.weeklyTrackChart(user, from, to).read("weeklytrackchart")
    }
}
