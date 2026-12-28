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

import me.knighthat.scrobble.AccountQueue
import me.knighthat.scrobble.QueuedScrobbler
import me.knighthat.scrobble.ServiceConfig
import me.knighthat.scrobble.SignInResult
import kotlin.time.Duration
import kotlin.time.Instant
import me.knighthat.scrobble.ExperimentalScrobbleApi
/** Error codes saying a session key is no good: it failed, isn't valid or isn't authorized. */
private val BAD_TOKEN_CODES = setOf(4, 9, 14)

@OptIn(ExperimentalScrobbleApi::class)
internal class LastFmImpl(
    private val transport: LastFmTransport,
    private val config: ServiceConfig,
) : QueuedScrobbler(), LastFm {

    override fun createQueue() = AccountQueue(
        name = "LastFm",
        appName = transport.clientInfo.name,
        service = LastFmService(this),
        config = config,
        check = ::whose,
    )

    override suspend fun signIn(userName: String, sessionKey: String): SignInResult {
        if (userName.isBlank() || sessionKey.isBlank()) return SignInResult.Invalid
        queue.signInAs(userName, sessionKey)
        return SignInResult.Success(userName)
    }

    private suspend fun whose(sessionKey: String): SignInResult =
        when (val answer = auth.getSessionUser(sessionKey)) {
            is LastFmAnswer.Success ->
                answer.body.name?.takeIf { it.isNotEmpty() }
                    ?.let(SignInResult::Success)
                    ?: SignInResult.Refused(200)

            LastFmAnswer.Unreachable -> SignInResult.Unreachable
            is LastFmAnswer.Refused ->
                if (answer.code in BAD_TOKEN_CODES)
                    SignInResult.Invalid
                else
                    SignInResult.Refused(answer.code)
        }


    override val auth = object : LastFm.Auth {
        override fun authorizeUrl(callback: String): String =
            transport.authorizeUrl(callback)
        override suspend fun getSessionUser(sessionKey: String): LastFmAnswer<LastFmUserInfo> =
            transport.ask("user.getInfo", "sk" to sessionKey).read("user")
        override suspend fun getSession(token: String): SessionResult =
            transport.newSession("auth.getSession", mapOf("token" to token))
        override suspend fun getMobileSession(userName: String, password: String): SessionResult =
            transport.newSession("auth.getMobileSession", mapOf("username" to userName, "password" to password))
        override suspend fun getToken(): LastFmAnswer<String> =
            transport.ask("auth.getToken").read("token")
    }

    override val album = object : LastFm.Album {
        override suspend fun getInfo(
            artist: String?,
            album: String?,
            mbid: String?,
            autocorrect: Boolean?,
            username: String?,
            lang: String?,
        ): LastFmAnswer<LastFmAlbumInfo> {
            transport.requireNamed(artist != null && album != null, mbid)

            return transport.ask(
                "album.getInfo",
                "artist" to artist,
                "album" to album,
                "mbid" to mbid,
                "autocorrect" to autocorrect,
                "username" to username,
                "lang" to lang,
            ).read("album")
        }
        override suspend fun getTags(
            artist: String?,
            album: String?,
            mbid: String?,
            user: String?,
            sessionKey: String?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmTagList> {
            transport.requireNamed(artist != null && album != null, mbid)
            require(user != null || sessionKey != null) { "Whose tags?" }

            return transport.ask(
                "album.getTags",
                "artist" to artist,
                "album" to album,
                "mbid" to mbid,
                "user" to user,
                "sk" to sessionKey,
                "autocorrect" to autocorrect,
            ).read("tags")
        }
        override suspend fun getTopTags(
            artist: String?,
            album: String?,
            mbid: String?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmTopTags> {
            transport.requireNamed(artist != null && album != null, mbid)

            return transport.ask(
                "album.getTopTags",
                "artist" to artist,
                "album" to album,
                "mbid" to mbid,
                "autocorrect" to autocorrect,
            ).read("toptags")
        }
        override suspend fun search(
            album: String,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmAlbumSearchResults> =
            transport.ask(
                "album.search",
                "album" to album,
                "limit" to limit,
                "page" to page,
            ).read("results")
        override suspend fun addTags(
            sessionKey: String,
            artist: String,
            album: String,
            tags: List<String>,
        ): LastFmAnswer<Unit> =
            transport.ask(
                "album.addTags",
                "sk" to sessionKey,
                "artist" to artist,
                "album" to album,
                "tags" to transport.joinTags(tags),
            ).done()
        override suspend fun removeTag(
            sessionKey: String,
            artist: String,
            album: String,
            tag: String,
        ): LastFmAnswer<Unit> =
            transport.ask(
                "album.removeTag",
                "sk" to sessionKey,
                "artist" to artist,
                "album" to album,
                "tag" to tag,
            ).done()
    }

    override val artist = object : LastFm.Artist {
        override suspend fun getInfo(
            artist: String?,
            mbid: String?,
            autocorrect: Boolean?,
            username: String?,
            lang: String?,
        ): LastFmAnswer<LastFmArtistInfo> {
            transport.requireNamed(artist != null, mbid)

            return transport.ask(
                "artist.getInfo",
                "artist" to artist,
                "mbid" to mbid,
                "autocorrect" to autocorrect,
                "username" to username,
                "lang" to lang,
            ).read("artist")
        }
        override suspend fun getCorrection(artist: String): LastFmAnswer<LastFmCorrections> =
            transport.ask(
                "artist.getCorrection",
                "artist" to artist,
            ).read("corrections")
        override suspend fun getSimilar(
            artist: String?,
            mbid: String?,
            limit: Int?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmSimilarArtists> {
            transport.requireNamed(artist != null, mbid)

            return transport.ask(
                "artist.getSimilar",
                "artist" to artist,
                "mbid" to mbid,
                "limit" to limit,
                "autocorrect" to autocorrect,
            ).read("similarartists")
        }
        override suspend fun getTags(
            artist: String?,
            mbid: String?,
            user: String?,
            sessionKey: String?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmTagList> {
            transport.requireNamed(artist != null, mbid)
            require(user != null || sessionKey != null) { "Whose tags?" }

            return transport.ask(
                "artist.getTags",
                "artist" to artist,
                "mbid" to mbid,
                "user" to user,
                "sk" to sessionKey,
                "autocorrect" to autocorrect,
            ).read("tags")
        }
        override suspend fun getTopTags(
            artist: String?,
            mbid: String?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmTopTags> {
            transport.requireNamed(artist != null, mbid)

            return transport.ask(
                "artist.getTopTags",
                "artist" to artist,
                "mbid" to mbid,
                "autocorrect" to autocorrect,
            ).read("toptags")
        }
        override suspend fun getTopAlbums(
            artist: String?,
            mbid: String?,
            limit: Int?,
            page: Int?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmArtistTopAlbums> {
            transport.requireNamed(artist != null, mbid)

            return transport.ask(
                "artist.getTopAlbums",
                "artist" to artist,
                "mbid" to mbid,
                "limit" to limit,
                "page" to page,
                "autocorrect" to autocorrect,
            ).read("topalbums")
        }
        override suspend fun getTopTracks(
            artist: String?,
            mbid: String?,
            limit: Int?,
            page: Int?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmArtistTopTracks> {
            transport.requireNamed(artist != null, mbid)

            return transport.ask(
                "artist.getTopTracks",
                "artist" to artist,
                "mbid" to mbid,
                "limit" to limit,
                "page" to page,
                "autocorrect" to autocorrect,
            ).read("toptracks")
        }
        override suspend fun search(
            artist: String,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmArtistSearchResults> =
            transport.ask(
                "artist.search",
                "artist" to artist,
                "limit" to limit,
                "page" to page,
            ).read("results")
        override suspend fun addTags(
            sessionKey: String,
            artist: String,
            tags: List<String>,
        ): LastFmAnswer<Unit> =
            transport.ask(
                "artist.addTags",
                "sk" to sessionKey,
                "artist" to artist,
                "tags" to transport.joinTags(tags),
            ).done()
        override suspend fun removeTag(
            sessionKey: String,
            artist: String,
            tag: String,
        ): LastFmAnswer<Unit> =
            transport.ask(
                "artist.removeTag",
                "sk" to sessionKey,
                "artist" to artist,
                "tag" to tag,
            ).done()
    }

    override val chart = object : LastFm.Chart {
        override suspend fun getTopArtists(limit: Int?, page: Int?): LastFmAnswer<LastFmChartedArtists> =
            transport.ask(
                "chart.getTopArtists",
                "limit" to limit,
                "page" to page,
            ).read("artists")
        override suspend fun getTopTracks(limit: Int?, page: Int?): LastFmAnswer<LastFmRankedTracks> =
            transport.ask(
                "chart.getTopTracks",
                "limit" to limit,
                "page" to page,
            ).read("tracks")
        override suspend fun getTopTags(limit: Int?, page: Int?): LastFmAnswer<LastFmRankedTags> =
            transport.ask(
                "chart.getTopTags",
                "limit" to limit,
                "page" to page,
            ).read("tags")
    }

    override val geo = object : LastFm.Geo {
        override suspend fun getTopArtists(
            country: String,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmRankedArtists> =
            transport.ask(
                "geo.getTopArtists",
                "country" to country,
                "limit" to limit,
                "page" to page,
            ).read("topartists")
        override suspend fun getTopTracks(
            country: String,
            location: String?,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmRankedTracks> =
            transport.ask(
                "geo.getTopTracks",
                "country" to country,
                "location" to location,
                "limit" to limit,
                "page" to page,
            ).read("tracks")
    }

    override val library = object : LastFm.Library {
        override suspend fun getArtists(
            user: String,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmChartedArtists> =
            transport.ask(
                "library.getArtists",
                "user" to user,
                "limit" to limit,
                "page" to page,
            ).read("artists")
    }

    override val tag = object : LastFm.Tag {
        override suspend fun getInfo(tag: String, lang: String?): LastFmAnswer<LastFmTagInfo> =
            transport.ask(
                "tag.getInfo",
                "tag" to tag,
                "lang" to lang,
            ).read("tag")
        override suspend fun getSimilar(tag: String): LastFmAnswer<LastFmSimilarTags> =
            transport.ask(
                "tag.getSimilar",
                "tag" to tag,
            ).read("similartags")
        override suspend fun getTopAlbums(
            tag: String,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmRankedAlbums> =
            transport.ask(
                "tag.getTopAlbums",
                "tag" to tag,
                "limit" to limit,
                "page" to page,
            ).read("albums")
        override suspend fun getTopArtists(
            tag: String,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmRankedArtists> =
            transport.ask(
                "tag.getTopArtists",
                "tag" to tag,
                "limit" to limit,
                "page" to page,
            ).read("topartists")
        override suspend fun getTopTracks(
            tag: String,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmRankedTracks> =
            transport.ask(
                "tag.getTopTracks",
                "tag" to tag,
                "limit" to limit,
                "page" to page,
            ).read("tracks")
        override suspend fun getTopTags(): LastFmAnswer<LastFmGlobalTags> =
            transport.ask("tag.getTopTags").read("toptags")
        override suspend fun getWeeklyChartList(tag: String): LastFmAnswer<LastFmWeeklyChartList> =
            transport.ask(
                "tag.getWeeklyChartList",
                "tag" to tag,
            ).read("weeklychartlist")
    }

    override val track = object : LastFm.Track {

        override suspend fun scrobble(
            sessionKey: String,
            scrobbles: List<LastFmScrobble>,
        ): LastFmAnswer<LastFmScrobbles> {
            require(scrobbles.size in 1..LastFmTransport.MAX_SCROBBLES) {
                "${scrobbles.size} songs can't be scrobbled at once"
            }

            val values = buildMap {
                put("sk", sessionKey)
                scrobbles.forEachIndexed { index, it ->
                    with(transport) { putTrack(it, suffix = "[$index]") }
                    put("timestamp[$index]", it.startedAt.epochSeconds.toString())
                }
            }
            return transport.ask("track.scrobble", *values.toList().toTypedArray()).read("scrobbles")
        }
        override suspend fun updateNowPlaying(
            sessionKey: String,
            artist: String,
            track: String,
            album: String?,
            duration: Duration?,
        ): LastFmAnswer<LastFmNowPlaying> =
            transport.ask(
                "track.updateNowPlaying",
                "sk" to sessionKey,
                "artist" to artist,
                "track" to track,
                "album" to album,
                "duration" to duration?.inWholeSeconds,
            ).read("nowplaying")
        override suspend fun getInfo(
            artist: String?,
            track: String?,
            mbid: String?,
            autocorrect: Boolean?,
            username: String?,
        ): LastFmAnswer<LastFmTrackInfo> {
            transport.requireNamed(artist != null && track != null, mbid)

            return transport.ask(
                "track.getInfo",
                "artist" to artist,
                "track" to track,
                "mbid" to mbid,
                "autocorrect" to autocorrect,
                "username" to username,
            ).read("track")
        }
        override suspend fun getCorrection(
            artist: String,
            track: String,
        ): LastFmAnswer<LastFmCorrections> =
            transport.ask(
                "track.getCorrection",
                "artist" to artist,
                "track" to track,
            ).read("corrections")
        override suspend fun getSimilar(
            artist: String?,
            track: String?,
            mbid: String?,
            limit: Int?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmSimilarTracks> {
            transport.requireNamed(artist != null && track != null, mbid)

            return transport.ask(
                "track.getSimilar",
                "artist" to artist,
                "track" to track,
                "mbid" to mbid,
                "limit" to limit,
                "autocorrect" to autocorrect,
            ).read("similartracks")
        }
        override suspend fun getTags(
            artist: String?,
            track: String?,
            mbid: String?,
            user: String?,
            sessionKey: String?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmTagList> {
            transport.requireNamed(artist != null && track != null, mbid)
            require(user != null || sessionKey != null) { "Whose tags?" }

            return transport.ask(
                "track.getTags",
                "artist" to artist,
                "track" to track,
                "mbid" to mbid,
                "user" to user,
                "sk" to sessionKey,
                "autocorrect" to autocorrect,
            ).read("tags")
        }
        override suspend fun getTopTags(
            artist: String?,
            track: String?,
            mbid: String?,
            autocorrect: Boolean?,
        ): LastFmAnswer<LastFmTopTags> {
            transport.requireNamed(artist != null && track != null, mbid)

            return transport.ask(
                "track.getTopTags",
                "artist" to artist,
                "track" to track,
                "mbid" to mbid,
                "autocorrect" to autocorrect,
            ).read("toptags")
        }
        override suspend fun search(
            track: String,
            artist: String?,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmTrackSearchResults> =
            transport.ask(
                "track.search",
                "track" to track,
                "artist" to artist,
                "limit" to limit,
                "page" to page,
            ).read("results")
        override suspend fun love(
            sessionKey: String,
            artist: String,
            track: String,
        ): LastFmAnswer<Unit> =
            transport.ask(
                "track.love",
                "sk" to sessionKey,
                "artist" to artist,
                "track" to track,
            ).done()
        override suspend fun unlove(
            sessionKey: String,
            artist: String,
            track: String,
        ): LastFmAnswer<Unit> =
            transport.ask(
                "track.unlove",
                "sk" to sessionKey,
                "artist" to artist,
                "track" to track,
            ).done()
        override suspend fun addTags(
            sessionKey: String,
            artist: String,
            track: String,
            tags: List<String>,
        ): LastFmAnswer<Unit> =
            transport.ask(
                "track.addTags",
                "sk" to sessionKey,
                "artist" to artist,
                "track" to track,
                "tags" to transport.joinTags(tags),
            ).done()
        override suspend fun removeTag(
            sessionKey: String,
            artist: String,
            track: String,
            tag: String,
        ): LastFmAnswer<Unit> =
            transport.ask(
                "track.removeTag",
                "sk" to sessionKey,
                "artist" to artist,
                "track" to track,
                "tag" to tag,
            ).done()
    }

    override val user = object : LastFm.User {
        override suspend fun getInfo(user: String): LastFmAnswer<LastFmUserInfo> =
            transport.ask(
                "user.getInfo",
                "user" to user,
            ).read("user")
        override suspend fun getFriends(
            user: String,
            recentTracks: Boolean?,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmFriends> =
            transport.ask(
                "user.getFriends",
                "user" to user,
                "recenttracks" to recentTracks,
                "limit" to limit,
                "page" to page,
            ).read("friends")
        override suspend fun getLovedTracks(
            user: String,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmLovedTracks> =
            transport.ask(
                "user.getLovedTracks",
                "user" to user,
                "limit" to limit,
                "page" to page,
            ).read("lovedtracks")
        override suspend fun getPersonalTags(
            user: String,
            tag: String,
            type: LastFmTaggingType,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmTaggings> =
            transport.ask(
                "user.getPersonalTags",
                "user" to user,
                "tag" to tag,
                "taggingtype" to type.value,
                "limit" to limit,
                "page" to page,
            ).read("taggings")
        override suspend fun getRecentTracks(
            user: String,
            from: Instant?,
            to: Instant?,
            extended: Boolean?,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmRecentTracks> =
            transport.ask(
                "user.getRecentTracks",
                "user" to user,
                "from" to from,
                "to" to to,
                "extended" to extended,
                "limit" to limit,
                "page" to page,
            ).read("recenttracks")
        override suspend fun getTopArtists(
            user: String,
            period: LastFmPeriod?,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmTopArtists> =
            transport.ask(
                "user.getTopArtists",
                "user" to user,
                "period" to period?.value,
                "limit" to limit,
                "page" to page,
            ).read("topartists")
        override suspend fun getTopAlbums(
            user: String,
            period: LastFmPeriod?,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmTopAlbums> =
            transport.ask(
                "user.getTopAlbums",
                "user" to user,
                "period" to period?.value,
                "limit" to limit,
                "page" to page,
            ).read("topalbums")
        override suspend fun getTopTracks(
            user: String,
            period: LastFmPeriod?,
            limit: Int?,
            page: Int?,
        ): LastFmAnswer<LastFmTopTracks> =
            transport.ask(
                "user.getTopTracks",
                "user" to user,
                "period" to period?.value,
                "limit" to limit,
                "page" to page,
            ).read("toptracks")
        override suspend fun getTopTags(user: String, limit: Int?): LastFmAnswer<LastFmTopTags> =
            transport.ask(
                "user.getTopTags",
                "user" to user,
                "limit" to limit,
            ).read("toptags")
        override suspend fun getWeeklyChartList(user: String): LastFmAnswer<LastFmWeeklyChartList> =
            transport.ask(
                "user.getWeeklyChartList",
                "user" to user,
            ).read("weeklychartlist")
        override suspend fun getWeeklyArtistChart(
            user: String,
            from: Instant?,
            to: Instant?,
        ): LastFmAnswer<LastFmWeeklyArtistChart> =
            transport.ask(
                "user.getWeeklyArtistChart",
                "user" to user,
                "from" to from,
                "to" to to,
            ).read("weeklyartistchart")
        override suspend fun getWeeklyAlbumChart(
            user: String,
            from: Instant?,
            to: Instant?,
        ): LastFmAnswer<LastFmWeeklyAlbumChart> =
            transport.ask(
                "user.getWeeklyAlbumChart",
                "user" to user,
                "from" to from,
                "to" to to,
            ).read("weeklyalbumchart")
        override suspend fun getWeeklyTrackChart(
            user: String,
            from: Instant?,
            to: Instant?,
        ): LastFmAnswer<LastFmWeeklyTrackChart> =
            transport.ask(
                "user.getWeeklyTrackChart",
                "user" to user,
                "from" to from,
                "to" to to,
            ).read("weeklytrackchart")
    }
}
