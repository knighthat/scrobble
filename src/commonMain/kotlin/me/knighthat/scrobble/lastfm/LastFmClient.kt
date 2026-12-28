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

import io.ktor.client.HttpClient
import io.ktor.client.plugins.retry
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.URLBuilder
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import io.ktor.util.logging.KtorSimpleLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.ExperimentalScrobbleApi
import me.knighthat.scrobble.identify
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TimeSource

private val LOGGER = KtorSimpleLogger("LastFm")

private const val API_URL = "https://ws.audioscrobbler.com/2.0/"

/** Last.fm's page where the user lets the app in. */
private const val AUTHORIZE_URL = "https://www.last.fm/api/auth/"

// Error codes of the API, https://www.last.fm/api/errorcodes
private const val INVALID_PARAMETERS = 6
private const val INVALID_RESOURCE = 7
private const val INVALID_SESSION = 9
private const val RATE_LIMIT_EXCEEDED = 29

/**
 * One song someone listens or listened to.
 *
 * @property artist the one artist it is counted for
 * @property album `null` when not known
 * @property duration length of the song, `null` when not known
 * @property startedAt when playback of it started, `null` for the song playing now
 */
internal data class LastFmTrack(
    val artist: String,
    val title: String,
    val album: String? = null,
    val duration: Duration? = null,
    val startedAt: Instant? = null,
)

/** What became of trading a sign in's token for a session. */
sealed interface SessionResult {

    /**
     * @property key signs the user's requests, it doesn't run out
     */
    class Signed(val userName: String, val key: String) : SessionResult {

        /** Without the key, it is a credential. */
        override fun toString() = "Signed"
    }

    /** No answer came. */
    data object Unreachable : SessionResult

    /** Last.fm answered with the error [code], or something that is neither. */
    data class Refused(val code: Int) : SessionResult
}

/** What became of a song sent. */
internal sealed interface LastFmResult {

    data object Accepted : LastFmResult

    /** The session no longer works, the user has to sign in again. */
    data object SessionRejected : LastFmResult

    /** Last.fm can't read what was sent, sending it again won't help. */
    data object Rejected : LastFmResult

    data object RateLimited : LastFmResult

    /** No answer came. */
    data object Unreachable : LastFmResult

    /** Last.fm answered with the error [code] (its own or the HTTP status), like when it is down. */
    data class Refused(val code: Int) : LastFmResult
}

/**
 * Last.fm's API. What anyone may read is asked with an unsigned `GET`, as Last.fm answers some of
 * it wrongly to a `POST`. The rest is a signed `POST`, so no session key, password or token is in
 * an address. Requests go one at a time, at least [minInterval] apart.
 *
 * @param client sends the requests, the client doesn't retry them
 * @param apiKey the app's API account, with [secret]
 * @param clientInfo the app, named in every request
 */
@OptIn(ExperimentalScrobbleApi::class)
internal class LastFmClient(
    private val client: HttpClient,
    private val apiKey: String,
    private val secret: String,
    internal val clientInfo: ClientInfo,
    private val minInterval: Duration = 1.seconds,
    private val timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
) {

    private val lock = Mutex()

    /** When the next request may go, `null` before the first one. */
    private var nextRequest: ComparableTimeMark? = null

    /**
     * The page where the user lets the app in, which then sends the browser to [callback] with a
     * `token` for [session].
     */
    fun authorizeUrl(callback: String): String =
        URLBuilder(AUTHORIZE_URL).apply {
            parameters.append("api_key", apiKey)
            parameters.append("cb", callback)
        }.buildString()

    /** Trades [token], from the page of [authorizeUrl], for the user's session. */
    suspend fun session(token: String): SessionResult =
        newSession("auth.getSession", mapOf("token" to token))

    /**
     * Signs in with the user's name and password, for apps that can't open a browser. Neither is
     * kept.
     */
    suspend fun mobileSession(userName: String, password: String): SessionResult =
        newSession("auth.getMobileSession", mapOf("username" to userName, "password" to password))

    private suspend fun newSession(method: String, values: Map<String, String>): SessionResult =
        try {
            val answer = call(method, values)
            val session = answer.body?.get("session")?.jsonObject
            val name = session?.get("name")?.jsonPrimitive?.contentOrNull
            val key = session?.get("key")?.jsonPrimitive?.contentOrNull
            if (!name.isNullOrEmpty() && !key.isNullOrEmpty())
                SessionResult.Signed(name, key)
            else
                SessionResult.Refused(answer.errorCode ?: answer.status)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LOGGER.warn("Couldn't get a session", e)
            SessionResult.Unreachable
        }

    /** Whose [sessionKey] is. */
    suspend fun user(sessionKey: String): SessionResult =
        try {
            val answer = call("user.getInfo", mapOf("sk" to sessionKey))
            val name = answer.body?.get("user")?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
            if (!name.isNullOrEmpty())
                SessionResult.Signed(name, sessionKey)
            else
                SessionResult.Refused(answer.errorCode ?: answer.status)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LOGGER.warn("Couldn't get the user", e)
            SessionResult.Unreachable
        }

    /** Says [track] started playing for the user of [sessionKey]. */
    suspend fun updateNowPlaying(sessionKey: String, track: LastFmTrack): LastFmResult =
        send(
            "track.updateNowPlaying",
            buildMap {
                put("sk", sessionKey)
                putTrack(track, suffix = "")
            },
            expected = "nowplaying",
        )

    /** Adds [tracks], [MAX_SCROBBLES] at most, to the history of the user of [sessionKey]. */
    suspend fun scrobble(sessionKey: String, tracks: List<LastFmTrack>): LastFmResult {
        require(tracks.size in 1..MAX_SCROBBLES) { "${tracks.size} songs can't be scrobbled at once" }

        return send(
            "track.scrobble",
            buildMap {
                put("sk", sessionKey)
                tracks.forEachIndexed { index, track ->
                    val startedAt = requireNotNull(track.startedAt) { "A scrobble needs its time" }
                    putTrack(track, suffix = "[$index]")
                    put("timestamp[$index]", startedAt.epochSeconds.toString())
                }
            },
            expected = "scrobbles",
        )
    }

    // region Auth

    /** A token the user has yet to let in, for [session]. */
    suspend fun token(): LastFmAnswer<JsonObject> =
        ask("auth.getToken")

    // endregion

    // region Album

    suspend fun albumInfo(
        artist: String? = null,
        album: String? = null,
        mbid: String? = null,
        autocorrect: Boolean? = null,
        username: String? = null,
        lang: String? = null,
    ): LastFmAnswer<JsonObject> {
        requireNamed(artist != null && album != null, mbid)

        return ask(
            "album.getInfo",
            "artist" to artist,
            "album" to album,
            "mbid" to mbid,
            "autocorrect" to autocorrect,
            "username" to username,
            "lang" to lang,
        )
    }

    /** The tags one user put on the album, either [user] or the one of [sessionKey]. */
    suspend fun albumTags(
        artist: String? = null,
        album: String? = null,
        mbid: String? = null,
        user: String? = null,
        sessionKey: String? = null,
        autocorrect: Boolean? = null,
    ): LastFmAnswer<JsonObject> {
        requireNamed(artist != null && album != null, mbid)
        require(user != null || sessionKey != null) { "Whose tags?" }

        return ask(
            "album.getTags",
            "artist" to artist,
            "album" to album,
            "mbid" to mbid,
            "user" to user,
            "sk" to sessionKey,
            "autocorrect" to autocorrect,
        )
    }

    /** The most used tags of the album. */
    suspend fun albumTopTags(
        artist: String? = null,
        album: String? = null,
        mbid: String? = null,
        autocorrect: Boolean? = null,
    ): LastFmAnswer<JsonObject> {
        requireNamed(artist != null && album != null, mbid)

        return ask(
            "album.getTopTags",
            "artist" to artist,
            "album" to album,
            "mbid" to mbid,
            "autocorrect" to autocorrect,
        )
    }

    suspend fun searchAlbums(
        album: String,
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "album.search",
            "album" to album,
            "limit" to limit,
            "page" to page,
        )

    /** Puts [tags], 10 at most, on the album for the user of [sessionKey]. */
    suspend fun albumAddTags(
        sessionKey: String,
        artist: String,
        album: String,
        tags: List<String>,
    ): LastFmAnswer<JsonObject> =
        ask(
            "album.addTags",
            "sk" to sessionKey,
            "artist" to artist,
            "album" to album,
            "tags" to joinTags(tags),
        )

    /** Takes the user's [tag] off the album. */
    suspend fun albumRemoveTag(
        sessionKey: String,
        artist: String,
        album: String,
        tag: String,
    ): LastFmAnswer<JsonObject> =
        ask(
            "album.removeTag",
            "sk" to sessionKey,
            "artist" to artist,
            "album" to album,
            "tag" to tag,
        )

    // endregion

    // region Artist

    suspend fun artistInfo(
        artist: String? = null,
        mbid: String? = null,
        autocorrect: Boolean? = null,
        username: String? = null,
        lang: String? = null,
    ): LastFmAnswer<JsonObject> {
        requireNamed(artist != null, mbid)

        return ask(
            "artist.getInfo",
            "artist" to artist,
            "mbid" to mbid,
            "autocorrect" to autocorrect,
            "username" to username,
            "lang" to lang,
        )
    }

    suspend fun artistCorrection(
        artist: String,
    ): LastFmAnswer<JsonObject> =
        ask(
            "artist.getCorrection",
            "artist" to artist,
        )

    suspend fun similarArtists(
        artist: String? = null,
        mbid: String? = null,
        limit: Int? = null,
        autocorrect: Boolean? = null,
    ): LastFmAnswer<JsonObject> {
        requireNamed(artist != null, mbid)

        return ask(
            "artist.getSimilar",
            "artist" to artist,
            "mbid" to mbid,
            "limit" to limit,
            "autocorrect" to autocorrect,
        )
    }

    /** The tags one user put on the artist, either [user] or the one of [sessionKey]. */
    suspend fun artistTags(
        artist: String? = null,
        mbid: String? = null,
        user: String? = null,
        sessionKey: String? = null,
        autocorrect: Boolean? = null,
    ): LastFmAnswer<JsonObject> {
        requireNamed(artist != null, mbid)
        require(user != null || sessionKey != null) { "Whose tags?" }

        return ask(
            "artist.getTags",
            "artist" to artist,
            "mbid" to mbid,
            "user" to user,
            "sk" to sessionKey,
            "autocorrect" to autocorrect,
        )
    }

    /** The most used tags of the artist. */
    suspend fun artistTopTags(
        artist: String? = null,
        mbid: String? = null,
        autocorrect: Boolean? = null,
    ): LastFmAnswer<JsonObject> {
        requireNamed(artist != null, mbid)

        return ask(
            "artist.getTopTags",
            "artist" to artist,
            "mbid" to mbid,
            "autocorrect" to autocorrect,
        )
    }

    suspend fun artistTopAlbums(
        artist: String? = null,
        mbid: String? = null,
        limit: Int? = null,
        page: Int? = null,
        autocorrect: Boolean? = null,
    ): LastFmAnswer<JsonObject> {
        requireNamed(artist != null, mbid)

        return ask(
            "artist.getTopAlbums",
            "artist" to artist,
            "mbid" to mbid,
            "limit" to limit,
            "page" to page,
            "autocorrect" to autocorrect,
        )
    }

    suspend fun artistTopTracks(
        artist: String? = null,
        mbid: String? = null,
        limit: Int? = null,
        page: Int? = null,
        autocorrect: Boolean? = null,
    ): LastFmAnswer<JsonObject> {
        requireNamed(artist != null, mbid)

        return ask(
            "artist.getTopTracks",
            "artist" to artist,
            "mbid" to mbid,
            "limit" to limit,
            "page" to page,
            "autocorrect" to autocorrect,
        )
    }

    suspend fun searchArtists(
        artist: String,
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "artist.search",
            "artist" to artist,
            "limit" to limit,
            "page" to page,
        )

    /** Puts [tags], 10 at most, on the artist for the user of [sessionKey]. */
    suspend fun artistAddTags(
        sessionKey: String,
        artist: String,
        tags: List<String>,
    ): LastFmAnswer<JsonObject> =
        ask(
            "artist.addTags",
            "sk" to sessionKey,
            "artist" to artist,
            "tags" to joinTags(tags),
        )

    /** Takes the user's [tag] off the artist. */
    suspend fun artistRemoveTag(
        sessionKey: String,
        artist: String,
        tag: String,
    ): LastFmAnswer<JsonObject> =
        ask(
            "artist.removeTag",
            "sk" to sessionKey,
            "artist" to artist,
            "tag" to tag,
        )

    // endregion

    // region Chart

    suspend fun chartTopArtists(
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "chart.getTopArtists",
            "limit" to limit,
            "page" to page,
        )

    suspend fun chartTopTracks(
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "chart.getTopTracks",
            "limit" to limit,
            "page" to page,
        )

    suspend fun chartTopTags(
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "chart.getTopTags",
            "limit" to limit,
            "page" to page,
        )

    // endregion

    // region Geo

    /** @param country its name in ISO 3166-1, like "Spain" */
    suspend fun countryTopArtists(
        country: String,
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "geo.getTopArtists",
            "country" to country,
            "limit" to limit,
            "page" to page,
        )

    /** @param location a metro in [country] */
    suspend fun countryTopTracks(
        country: String,
        location: String? = null,
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "geo.getTopTracks",
            "country" to country,
            "location" to location,
            "limit" to limit,
            "page" to page,
        )

    // endregion

    // region Library

    suspend fun libraryArtists(
        user: String,
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "library.getArtists",
            "user" to user,
            "limit" to limit,
            "page" to page,
        )

    // endregion

    // region Tag

    suspend fun tagInfo(
        tag: String,
        lang: String? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "tag.getInfo",
            "tag" to tag,
            "lang" to lang,
        )

    suspend fun similarTags(
        tag: String,
    ): LastFmAnswer<JsonObject> =
        ask(
            "tag.getSimilar",
            "tag" to tag,
        )

    suspend fun tagTopAlbums(
        tag: String,
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "tag.getTopAlbums",
            "tag" to tag,
            "limit" to limit,
            "page" to page,
        )

    suspend fun tagTopArtists(
        tag: String,
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "tag.getTopArtists",
            "tag" to tag,
            "limit" to limit,
            "page" to page,
        )

    suspend fun tagTopTracks(
        tag: String,
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "tag.getTopTracks",
            "tag" to tag,
            "limit" to limit,
            "page" to page,
        )

    /** The most used tags of all. */
    suspend fun topTags(): LastFmAnswer<JsonObject> =
        ask("tag.getTopTags")

    suspend fun tagWeeklyChartList(
        tag: String,
    ): LastFmAnswer<JsonObject> =
        ask(
            "tag.getWeeklyChartList",
            "tag" to tag,
        )

    // endregion

    // region Track
    /** [scrobble] for the API, answering like the other methods. */
    suspend fun scrobbleAll(sessionKey: String, tracks: List<LastFmTrack>): LastFmAnswer<JsonObject> {
        require(tracks.size in 1..MAX_SCROBBLES) { "${tracks.size} songs can't be scrobbled at once" }

        val values = buildMap {
            put("sk", sessionKey)
            tracks.forEachIndexed { index, track ->
                val startedAt = requireNotNull(track.startedAt) { "A scrobble needs its time" }
                putTrack(track, suffix = "[$index]")
                put("timestamp[$index]", startedAt.epochSeconds.toString())
            }
        }
        return ask("track.scrobble", *values.toList().toTypedArray())
    }
    /** [updateNowPlaying] for the API, answering like the other methods. */
    suspend fun nowPlaying(
        sessionKey: String,
        artist: String,
        track: String,
        album: String? = null,
        duration: Duration? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "track.updateNowPlaying",
            "sk" to sessionKey,
            "artist" to artist,
            "track" to track,
            "album" to album,
            "duration" to duration?.inWholeSeconds,
        )

    suspend fun trackInfo(
        artist: String? = null,
        track: String? = null,
        mbid: String? = null,
        autocorrect: Boolean? = null,
        username: String? = null,
    ): LastFmAnswer<JsonObject> {
        requireNamed(artist != null && track != null, mbid)

        return ask(
            "track.getInfo",
            "artist" to artist,
            "track" to track,
            "mbid" to mbid,
            "autocorrect" to autocorrect,
            "username" to username,
        )
    }

    suspend fun trackCorrection(
        artist: String,
        track: String,
    ): LastFmAnswer<JsonObject> =
        ask(
            "track.getCorrection",
            "artist" to artist,
            "track" to track,
        )

    suspend fun similarTracks(
        artist: String? = null,
        track: String? = null,
        mbid: String? = null,
        limit: Int? = null,
        autocorrect: Boolean? = null,
    ): LastFmAnswer<JsonObject> {
        requireNamed(artist != null && track != null, mbid)

        return ask(
            "track.getSimilar",
            "artist" to artist,
            "track" to track,
            "mbid" to mbid,
            "limit" to limit,
            "autocorrect" to autocorrect,
        )
    }

    /** The tags one user put on the track, either [user] or the one of [sessionKey]. */
    suspend fun trackTags(
        artist: String? = null,
        track: String? = null,
        mbid: String? = null,
        user: String? = null,
        sessionKey: String? = null,
        autocorrect: Boolean? = null,
    ): LastFmAnswer<JsonObject> {
        requireNamed(artist != null && track != null, mbid)
        require(user != null || sessionKey != null) { "Whose tags?" }

        return ask(
            "track.getTags",
            "artist" to artist,
            "track" to track,
            "mbid" to mbid,
            "user" to user,
            "sk" to sessionKey,
            "autocorrect" to autocorrect,
        )
    }

    /** The most used tags of the track. */
    suspend fun trackTopTags(
        artist: String? = null,
        track: String? = null,
        mbid: String? = null,
        autocorrect: Boolean? = null,
    ): LastFmAnswer<JsonObject> {
        requireNamed(artist != null && track != null, mbid)

        return ask(
            "track.getTopTags",
            "artist" to artist,
            "track" to track,
            "mbid" to mbid,
            "autocorrect" to autocorrect,
        )
    }

    suspend fun searchTracks(
        track: String,
        artist: String? = null,
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "track.search",
            "track" to track,
            "artist" to artist,
            "limit" to limit,
            "page" to page,
        )

    suspend fun love(
        sessionKey: String,
        artist: String,
        track: String,
    ): LastFmAnswer<JsonObject> =
        ask(
            "track.love",
            "sk" to sessionKey,
            "artist" to artist,
            "track" to track,
        )

    suspend fun unlove(
        sessionKey: String,
        artist: String,
        track: String,
    ): LastFmAnswer<JsonObject> =
        ask(
            "track.unlove",
            "sk" to sessionKey,
            "artist" to artist,
            "track" to track,
        )

    /** Puts [tags], 10 at most, on the track for the user of [sessionKey]. */
    suspend fun trackAddTags(
        sessionKey: String,
        artist: String,
        track: String,
        tags: List<String>,
    ): LastFmAnswer<JsonObject> =
        ask(
            "track.addTags",
            "sk" to sessionKey,
            "artist" to artist,
            "track" to track,
            "tags" to joinTags(tags),
        )

    /** Takes the user's [tag] off the track. */
    suspend fun trackRemoveTag(
        sessionKey: String,
        artist: String,
        track: String,
        tag: String,
    ): LastFmAnswer<JsonObject> =
        ask(
            "track.removeTag",
            "sk" to sessionKey,
            "artist" to artist,
            "track" to track,
            "tag" to tag,
        )

    // endregion

    // region User

    suspend fun userInfo(
        user: String,
    ): LastFmAnswer<JsonObject> =
        ask(
            "user.getInfo",
            "user" to user,
        )

    suspend fun friends(
        user: String,
        recentTracks: Boolean? = null,
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "user.getFriends",
            "user" to user,
            "recenttracks" to recentTracks,
            "limit" to limit,
            "page" to page,
        )

    suspend fun lovedTracks(
        user: String,
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "user.getLovedTracks",
            "user" to user,
            "limit" to limit,
            "page" to page,
        )

    /** What [user] put [tag] on. */
    suspend fun personalTags(
        user: String,
        tag: String,
        type: LastFmTaggingType,
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "user.getPersonalTags",
            "user" to user,
            "tag" to tag,
            "taggingtype" to type.value,
            "limit" to limit,
            "page" to page,
        )

    suspend fun recentTracks(
        user: String,
        from: Instant? = null,
        to: Instant? = null,
        extended: Boolean? = null,
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "user.getRecentTracks",
            "user" to user,
            "from" to from,
            "to" to to,
            "extended" to extended,
            "limit" to limit,
            "page" to page,
        )

    suspend fun userTopArtists(
        user: String,
        period: LastFmPeriod? = null,
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "user.getTopArtists",
            "user" to user,
            "period" to period?.value,
            "limit" to limit,
            "page" to page,
        )

    suspend fun userTopAlbums(
        user: String,
        period: LastFmPeriod? = null,
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "user.getTopAlbums",
            "user" to user,
            "period" to period?.value,
            "limit" to limit,
            "page" to page,
        )

    suspend fun userTopTracks(
        user: String,
        period: LastFmPeriod? = null,
        limit: Int? = null,
        page: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "user.getTopTracks",
            "user" to user,
            "period" to period?.value,
            "limit" to limit,
            "page" to page,
        )

    suspend fun userTopTags(
        user: String,
        limit: Int? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "user.getTopTags",
            "user" to user,
            "limit" to limit,
        )

    suspend fun weeklyChartList(
        user: String,
    ): LastFmAnswer<JsonObject> =
        ask(
            "user.getWeeklyChartList",
            "user" to user,
        )

    /** A range of [weeklyChartList], the latest without [from] and [to]. */
    suspend fun weeklyArtistChart(
        user: String,
        from: Instant? = null,
        to: Instant? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "user.getWeeklyArtistChart",
            "user" to user,
            "from" to from,
            "to" to to,
        )

    /** A range of [weeklyChartList], the latest without [from] and [to]. */
    suspend fun weeklyAlbumChart(
        user: String,
        from: Instant? = null,
        to: Instant? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "user.getWeeklyAlbumChart",
            "user" to user,
            "from" to from,
            "to" to to,
        )

    /** A range of [weeklyChartList], the latest without [from] and [to]. */
    suspend fun weeklyTrackChart(
        user: String,
        from: Instant? = null,
        to: Instant? = null,
    ): LastFmAnswer<JsonObject> =
        ask(
            "user.getWeeklyTrackChart",
            "user" to user,
            "from" to from,
            "to" to to,
        )

    // endregion

    private fun requireNamed(named: Boolean, mbid: String?) =
        require(named || mbid != null) { "Neither a name nor an MBID" }

    private fun joinTags(tags: List<String>): String {
        require(tags.size in 1..MAX_TAGS) { "${tags.size} tags can't be added at once" }
        return tags.joinToString(",")
    }

    /**
     * Calls [method] with those of [values] that aren't `null`, written the way Last.fm reads
     * them.
     */
    private suspend fun ask(method: String, vararg values: Pair<String, Any?>): LastFmAnswer<JsonObject> =
        try {
            val given = buildMap {
                values.forEach { [name, value] ->
                    when (value) {
                        null -> {}
                        is Boolean -> put(name, if (value) "1" else "0")
                        is Instant -> put(name, value.epochSeconds.toString())
                        else -> put(name, value.toString())
                    }
                }
            }
            val isPublic = !method.startsWith("auth.") && "sk" !in given &&
                    (".get" in method || method.endsWith(".search"))
            val answer = call(method, given, isPublic)
            val body = answer.body
            if (answer.errorCode == null && answer.isSuccess && body != null)
                LastFmAnswer.Success(body)
            else
                LastFmAnswer.Refused(answer.errorCode ?: answer.status)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LOGGER.warn("Couldn't call $method", e)
            LastFmAnswer.Unreachable
        }

    private fun MutableMap<String, String>.putTrack(track: LastFmTrack, suffix: String) {
        put("artist$suffix", track.artist)
        put("track$suffix", track.title)
        track.album?.takeIf { it.isNotBlank() }?.let { put("album$suffix", it) }
        track.duration?.takeIf { it.isPositive() }
            ?.let { put("duration$suffix", it.inWholeSeconds.toString()) }
    }

    /** @param expected the field an answer to what was asked has */
    private suspend fun send(
        method: String,
        values: Map<String, String>,
        expected: String,
    ): LastFmResult =
        try {
            val answer = call(method, values)
            val body = answer.body
            when {
                answer.errorCode == INVALID_SESSION -> LastFmResult.SessionRejected
                answer.errorCode == INVALID_PARAMETERS
                        || answer.errorCode == INVALID_RESOURCE -> LastFmResult.Rejected

                answer.errorCode == RATE_LIMIT_EXCEEDED -> LastFmResult.RateLimited
                answer.errorCode != null -> LastFmResult.Refused(answer.errorCode)
                // A page answering in Last.fm's place, like a Wi-Fi sign in, says 200 too
                answer.isSuccess && body != null && expected in body -> {
                    logIgnored(body)
                    LastFmResult.Accepted
                }

                else -> LastFmResult.Refused(answer.status)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LOGGER.warn("Couldn't call $method", e)
            LastFmResult.Unreachable
        }

    /** Last.fm takes a request and may still leave songs out, like ones too old. */
    private fun logIgnored(body: JsonObject) {
        val ignored = runCatching {
            body["scrobbles"]?.jsonObject?.get("@attr")?.jsonObject
                ?.get("ignored")?.jsonPrimitive?.intOrNull
        }.getOrNull() ?: return
        if (ignored > 0) LOGGER.warn("Last.fm ignored $ignored songs")
    }

    private class Answer(val status: Int, val isSuccess: Boolean, val body: JsonObject?) {

        val errorCode: Int? =
            body?.get("error")?.let { runCatching { it.jsonPrimitive.intOrNull }.getOrNull() }
    }

    private suspend fun call(
        method: String,
        values: Map<String, String>,
        isPublic: Boolean = false,
    ): Answer = lock.withLock {
        nextRequest?.let { delay(-it.elapsedNow()) }
        nextRequest = timeSource.markNow() + minInterval

        val signed = values + mapOf("method" to method, "api_key" to apiKey)
        val response =
            if (isPublic)
                client.get(API_URL) {
                    prepare()
                    signed.forEach { [name, value] -> parameter(name, value) }
                    parameter("format", "json")
                }
            else
                client.post(API_URL) {
                    prepare()
                    setBody(
                        FormDataContent(
                            parameters {
                                signed.forEach { [name, value] -> append(name, value) }
                                append("api_sig", signature(signed))
                                // Not part of the signature
                                append("format", "json")
                            }
                        )
                    )
                }
        val text = response.bodyAsText()
        Answer(
            status = response.status.value,
            isSuccess = response.status.isSuccess(),
            body = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull(),
        )
    }

    private fun HttpRequestBuilder.prepare() {
        identify(clientInfo)
        // The caller tries again later on its own
        retry { noRetry() }
    }

    /** Every value after its name, the names in order, then the secret, hashed. */
    private fun signature(values: Map<String, String>): String =
        values.keys.sorted()
            .joinToString(separator = "", postfix = secret) { it + values.getValue(it) }
            .encodeToByteArray()
            .md5Hex()

    companion object {

        /** Most songs one request scrobbles. */
        const val MAX_SCROBBLES = 50

        /** Most tags one request adds. */
        const val MAX_TAGS = 10
    }
}
