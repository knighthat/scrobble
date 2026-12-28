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

import io.ktor.client.HttpClient
import io.ktor.client.plugins.retry
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import io.ktor.http.isSuccess
import io.ktor.util.logging.KtorSimpleLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.ExperimentalScrobbleApi
import me.knighthat.scrobble.identify
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.TimeSource

private val LOGGER = KtorSimpleLogger("ListenBrainz")

private const val API_URL = "https://api.listenbrainz.org"

/** How long to stay away after being told there were too many requests, with no time given. */
private val DEFAULT_BLOCK = 60.seconds

/** What ListenBrainz says about a user token. */
internal sealed interface TokenCheck {

    data class Valid(val userName: String) : TokenCheck

    data object Invalid : TokenCheck

    /** No answer came. */
    data object Unreachable : TokenCheck

    /** An answer came that says neither, like a server error. */
    data class Refused(val status: Int) : TokenCheck
}

/** What became of a submission. */
internal sealed interface SubmitResult {

    data object Accepted : SubmitResult

    data object InvalidToken : SubmitResult

    /**
     * The token is good, but its account has no verified email address, so the server takes no
     * listens from it.
     */
    data object EmailNotVerified : SubmitResult

    /** ListenBrainz can't read what was sent, sending it again won't help. */
    data object Rejected : SubmitResult

    /** Too many requests, none should be made for [retryAfter]. */
    data class RateLimited(val retryAfter: Duration) : SubmitResult

    /** No answer came. */
    data object Unreachable : SubmitResult

    /** An answer came that isn't one of the above, like a server error. */
    data class Refused(val status: Int) : SubmitResult
}

/**
 * ListenBrainz's API. A `token` that may be left out only changes what can be seen. Requests go one at a time, at least
 * [minInterval] apart, and none are made while the server asked to be left alone.
 *
 * @param client sends the requests, the client doesn't retry them
 * @param clientInfo the app, named in every request
 */
@OptIn(ExperimentalScrobbleApi::class)
internal class ListenBrainzClient(
    private val client: HttpClient,
    internal val clientInfo: ClientInfo,
    private val minInterval: Duration = 1.seconds,
    private val timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
) {

    private val lock = Mutex()

    /** When the next request may go, `null` before the first one. */
    private var nextRequest: ComparableTimeMark? = null

    /** Until when the server asked for no requests. */
    private var blockedUntil: ComparableTimeMark? = null

    /** Whether [token] is a user's, and whose. */
    suspend fun validateToken(token: String): TokenCheck {
        if (!token.isToken()) return TokenCheck.Invalid
        return try {
            lock.withLock {
                val response = send(HttpMethod.Get, "validate-token", token)
                val body = response.json()
                val valid = body?.get("valid")?.jsonPrimitive?.booleanOrNull
                val name = body?.get("user_name")?.jsonPrimitive?.contentOrNull
                when {
                    response.status == HttpStatusCode.Unauthorized -> TokenCheck.Invalid
                    !response.status.isSuccess() -> TokenCheck.Refused(response.status.value)
                    valid == false -> TokenCheck.Invalid
                    valid == true && !name.isNullOrEmpty() -> TokenCheck.Valid(name)
                    else -> TokenCheck.Refused(response.status.value)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LOGGER.warn("Couldn't check the token", e)
            TokenCheck.Unreachable
        }
    }

    /**
     * Sends [listens] for the user of [token]: exactly one unless [type] is [ListenType.IMPORT],
     * which takes up to [MAX_LISTENS].
     */
    suspend fun submit(token: String, type: ListenType, listens: List<Listen>): SubmitResult {
        require(listens.size == 1 || type == ListenType.IMPORT && listens.size in 1..MAX_LISTENS) {
            "${listens.size} listens can't be sent as $type"
        }
        if (!token.isToken()) return SubmitResult.InvalidToken

        val body = buildJsonObject {
            put("listen_type", type.value)
            putJsonArray("payload") { listens.forEach { add(it.toJson(type, clientInfo)) } }
        }.toString()

        return try {
            lock.withLock {
                blockedFor()?.let { return@withLock SubmitResult.RateLimited(it) }

                val response = send(HttpMethod.Post, "submit-listens", token) {
                    setBody(TextContent(body, ContentType.Application.Json))
                }
                when {
                    // The same status for both, only the text tells them apart
                    response.status == HttpStatusCode.Unauthorized ->
                        if (response.saysEmailIsMissing())
                            SubmitResult.EmailNotVerified
                        else
                            SubmitResult.InvalidToken

                    response.status == HttpStatusCode.BadRequest -> SubmitResult.Rejected
                    response.status == HttpStatusCode.TooManyRequests ->
                        SubmitResult.RateLimited(blockedFor() ?: Duration.ZERO)

                    // A page answering in the server's place, like a Wi-Fi sign in, says 200 too
                    response.status.isSuccess()
                            && response.json()
                        ?.get("status")?.jsonPrimitive?.contentOrNull == "ok" ->
                        SubmitResult.Accepted

                    else -> SubmitResult.Refused(response.status.value)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LOGGER.warn("Couldn't send ${listens.size} listens as $type", e)
            SubmitResult.Unreachable
        }
    }

    // region Users and listens
    /** [submit] for the API, answering like the other methods. */
    suspend fun submitListens(
        token: String,
        type: ListenType,
        listens: List<Listen>,
    ): ListenBrainzAnswer<ListenBrainzBody> {
        require(listens.size == 1 || type == ListenType.IMPORT && listens.size in 1..MAX_LISTENS) {
            "${listens.size} listens can't be sent as $type"
        }
        return ask(
            HttpMethod.Post,
            "submit-listens",
            token,
            body = buildJsonObject {
                put("listen_type", type.value)
                putJsonArray("payload") { listens.forEach { add(it.toJson(type, clientInfo)) } }
            },
        )
    }
    /** Whose [token] is, for the API. */
    suspend fun tokenInfo(token: String): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "validate-token", token)

    suspend fun searchUsers(term: String, token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "search/users/", token, query = listOf("search_term" to term))

    suspend fun listens(
        user: String,
        maxTs: Instant? = null,
        minTs: Instant? = null,
        count: Int? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "user/${segment(user)}/listens",
            token,
            query = listOf("max_ts" to maxTs, "min_ts" to minTs, "count" to count),
        )

    suspend fun listenCount(user: String, token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "user/${segment(user)}/listen-count", token)

    suspend fun playingNow(user: String, token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "user/${segment(user)}/playing-now", token)

    suspend fun clearPlayingNow(token: String, client: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Post, "playing-now/delete", token, body = json("client" to client))

    suspend fun similarUsers(user: String, token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "user/${segment(user)}/similar-users", token)

    suspend fun similarity(
        user: String,
        other: String,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "user/${segment(user)}/similar-to/${segment(other)}", token)

    /** It happens later, usually after the hour. */
    suspend fun deleteListen(
        token: String,
        listenedAt: Instant,
        recordingMsid: String,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "delete-listen",
            token,
            body = json("listened_at" to listenedAt, "recording_msid" to recordingMsid),
        )

    suspend fun userPlaylistRecommendations(
        user: String,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "user/${segment(user)}/playlists/recommendations", token)

    /**
     * @param query 3 characters at least
     * @param type "owned" or "collaborative", both without it
     */
    suspend fun searchUserPlaylists(
        user: String,
        query: String,
        count: Int? = null,
        offset: Int? = null,
        tags: List<String>? = null,
        includeGlobal: Boolean? = null,
        type: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "user/${segment(user)}/playlists/search",
            token,
            query = listOf("query" to query, "count" to count, "offset" to offset, "tag" to tags, "include_global" to includeGlobal, "type" to type),
        )

    suspend fun userPlaylistTags(
        user: String,
        collaborator: Boolean? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "user/${segment(user)}/playlists/tags",
            token,
            query = listOf("collaborator" to collaborator),
        )

    suspend fun userServices(user: String, token: String): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "user/${segment(user)}/services", token)

    /** @param operator "AND" or "OR", needed with more than one tag */
    suspend fun radioByTags(
        tags: List<String>,
        operator: String? = null,
        popBegin: Int? = null,
        popEnd: Int? = null,
        count: Int? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "lb-radio/tags",
            token,
            query = listOf("tag" to tags, "operator" to operator, "pop_begin" to popBegin, "pop_end" to popEnd, "count" to count),
        )

    /** @param mode "easy", "medium" or "hard" */
    suspend fun radioByArtist(
        artistMbid: String,
        mode: String,
        maxSimilarArtists: Int,
        maxRecordingsPerArtist: Int,
        popBegin: Int,
        popEnd: Int,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "lb-radio/artist/${segment(artistMbid)}",
            token,
            query = listOf("mode" to mode, "max_similar_artists" to maxSimilarArtists, "max_recordings_per_artist" to maxRecordingsPerArtist, "pop_begin" to popBegin, "pop_end" to popEnd),
        )

    suspend fun latestImport(user: String, token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "latest-import", token, query = listOf("user_name" to user))

    suspend fun setLatestImport(token: String, newest: Instant): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Post, "latest-import", token, body = json("ts" to newest))

    // endregion

    // region Export

    suspend fun createExport(
        token: String,
        startTime: Instant? = null,
        endTime: Instant? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "export/",
            token,
            body = json("start_time" to startTime, "end_time" to endTime),
        )

    suspend fun exports(token: String): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "export/list", token)

    suspend fun export(token: String, exportId: Long): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "export/${segment(exportId)}", token)

    /** A ZIP archive. */
    suspend fun downloadExport(token: String, exportId: Long): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "export/${segment(exportId)}/download", token)

    suspend fun deleteExport(token: String, exportId: Long): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Post, "export/${segment(exportId)}/delete", token)

    // endregion

    // region Player
    // ListenBrainz answered 410 Gone to these on 2026-12-28

    suspend fun instantPlaylist(
        recordingMbids: List<String>,
        name: String? = null,
        description: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "/player/",
            token,
            query = listOf("recording_mbids" to recordingMbids, "name" to name, "desc" to description),
        )

    suspend fun releasePlaylist(releaseMbid: String, token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Post, "/player/release/${segment(releaseMbid)}/", token)

    /** The website's player, a page rather than data. */
    suspend fun playerPage(token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "/player/", token, isPage = true)

    /** A page under [playerPage]. */
    suspend fun playerSubPage(path: String, token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "/player/${segment(path)}/", token, isPage = true)

    // endregion

    // region Playlists

    /** With the [token] of [user], their private ones too. */
    suspend fun userPlaylists(
        user: String,
        count: Int? = null,
        offset: Int? = null,
        tags: List<String>? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "user/${segment(user)}/playlists",
            token,
            query = listOf("count" to count, "offset" to offset, "tag" to tags),
        )

    suspend fun playlistsCreatedFor(
        user: String,
        count: Int? = null,
        offset: Int? = null,
        tags: List<String>? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "user/${segment(user)}/playlists/createdfor",
            token,
            query = listOf("count" to count, "offset" to offset, "tag" to tags),
        )

    suspend fun collaboratorPlaylists(
        user: String,
        count: Int? = null,
        offset: Int? = null,
        tags: List<String>? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "user/${segment(user)}/playlists/collaborator",
            token,
            query = listOf("count" to count, "offset" to offset, "tag" to tags),
        )

    suspend fun createPlaylist(token: String, jspf: JsonObject): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Post, "playlist/create", token, body = jspf)

    /** @param query 3 characters at least */
    suspend fun searchPlaylists(
        query: String,
        count: Int? = null,
        offset: Int? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "playlist/search",
            token,
            query = listOf("query" to query, "count" to count, "offset" to offset),
        )

    /** Every field is overwritten. */
    suspend fun editPlaylist(
        token: String,
        playlistMbid: String,
        jspf: JsonObject,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Post, "playlist/edit/${segment(playlistMbid)}", token, body = jspf)

    suspend fun playlist(
        playlistMbid: String,
        fetchMetadata: Boolean? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "playlist/${segment(playlistMbid)}",
            token,
            query = listOf("fetch_metadata" to fetchMetadata),
        )

    suspend fun playlistXspf(
        playlistMbid: String,
        fetchMetadata: Boolean? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "playlist/${segment(playlistMbid)}/xspf",
            token,
            query = listOf("fetch_metadata" to fetchMetadata),
        )

    suspend fun addPlaylistItems(
        token: String,
        playlistMbid: String,
        jspf: JsonObject,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "playlist/${segment(playlistMbid)}/item/add",
            token,
            body = jspf,
        )

    suspend fun insertPlaylistItems(
        token: String,
        playlistMbid: String,
        offset: Int,
        jspf: JsonObject,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "playlist/${segment(playlistMbid)}/item/add/${segment(offset)}",
            token,
            body = jspf,
        )

    suspend fun movePlaylistItems(
        token: String,
        playlistMbid: String,
        recordingMbid: String,
        from: Int,
        to: Int,
        count: Int,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "playlist/${segment(playlistMbid)}/item/move",
            token,
            body = json("mbid" to recordingMbid, "from" to from, "to" to to, "count" to count),
        )

    suspend fun deletePlaylistItems(
        token: String,
        playlistMbid: String,
        index: Int,
        count: Int,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "playlist/${segment(playlistMbid)}/item/delete",
            token,
            body = json("index" to index, "count" to count),
        )

    suspend fun deletePlaylist(token: String, playlistMbid: String): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Post, "playlist/${segment(playlistMbid)}/delete", token)

    suspend fun copyPlaylist(token: String, playlistMbid: String): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Post, "playlist/${segment(playlistMbid)}/copy", token)

    suspend fun addPlaylistTags(
        token: String,
        playlistMbid: String,
        tags: List<String>,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "playlist/${segment(playlistMbid)}/tags",
            token,
            body = json("tags" to tags),
        )

    suspend fun removePlaylistTag(
        token: String,
        playlistMbid: String,
        tag: String,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Delete,
            "playlist/${segment(playlistMbid)}/tags/${segment(tag)}",
            token,
        )

    /** @param service "spotify", "apple_music" or "soundcloud" */
    suspend fun exportPlaylist(
        token: String,
        playlistMbid: String,
        service: String,
        isPublic: Boolean? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "playlist/${segment(playlistMbid)}/export/${segment(service)}",
            token,
            query = listOf("is_public" to isPublic),
        )

    suspend fun servicePlaylists(token: String, service: String): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "playlist/import/${segment(service)}", token)

    suspend fun musicBrainzCollections(token: String): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "playlist/import/musicbrainz/collections", token)

    suspend fun spotifyTracks(token: String, playlistId: String): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "playlist/spotify/${segment(playlistId)}/tracks", token)

    suspend fun appleMusicTracks(token: String, playlistId: String): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "playlist/apple_music/${segment(playlistId)}/tracks", token)

    suspend fun soundCloudTracks(token: String, playlistId: String): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "playlist/soundcloud/${segment(playlistId)}/tracks", token)

    suspend fun exportJspf(
        token: String,
        service: String,
        jspf: JsonObject,
        isPublic: Boolean? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "playlist/export-jspf/${segment(service)}",
            token,
            query = listOf("is_public" to isPublic),
            body = jspf,
        )

    // endregion

    // region Feedback and pins

    /** @param score 1 loves, -1 hates, 0 takes it back */
    suspend fun submitFeedback(
        token: String,
        score: Int,
        recordingMbid: String? = null,
        recordingMsid: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> {
        requireRecording(recordingMbid, recordingMsid)
        return ask(
            HttpMethod.Post,
            "feedback/recording-feedback",
            token,
            body = json("score" to score, "recording_mbid" to recordingMbid, "recording_msid" to recordingMsid),
        )
    }

    suspend fun userFeedback(
        user: String,
        score: Int? = null,
        count: Int? = null,
        offset: Int? = null,
        metadata: Boolean? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "feedback/user/${segment(user)}/get-feedback",
            token,
            query = listOf("score" to score, "count" to count, "offset" to offset, "metadata" to metadata),
        )

    suspend fun recordingFeedbackByMbid(
        recordingMbid: String,
        score: Int? = null,
        count: Int? = null,
        offset: Int? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "feedback/recording/${segment(recordingMbid)}/get-feedback-mbid",
            token,
            query = listOf("score" to score, "count" to count, "offset" to offset),
        )

    suspend fun recordingFeedbackByMsid(
        recordingMsid: String,
        score: Int? = null,
        count: Int? = null,
        offset: Int? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "feedback/recording/${segment(recordingMsid)}/get-feedback",
            token,
            query = listOf("score" to score, "count" to count, "offset" to offset),
        )

    /** For more than fit in [feedbackForFewRecordings]'s address. */
    suspend fun feedbackForRecordings(
        user: String,
        recordingMbids: List<String>? = null,
        recordingMsids: List<String>? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "feedback/user/${segment(user)}/get-feedback-for-recordings",
            token,
            body = json("recording_mbids" to recordingMbids, "recording_msids" to recordingMsids),
        )

    suspend fun feedbackForFewRecordings(
        user: String,
        recordingMbids: List<String>? = null,
        recordingMsids: List<String>? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "feedback/user/${segment(user)}/get-feedback-for-recordings",
            token,
            query = listOf("recording_mbids" to recordingMbids, "recording_msids" to recordingMsids),
        )

    /** @param service "lastfm" or "librefm" with [userName], or "navidrome" */
    suspend fun importFeedback(
        token: String,
        service: String,
        userName: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "feedback/import",
            token,
            body = json("service" to service, "user_name" to userName),
        )

    suspend fun pin(
        token: String,
        recordingMbid: String? = null,
        recordingMsid: String? = null,
        blurb: String? = null,
        pinnedUntil: Instant? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> {
        requireRecording(recordingMbid, recordingMsid)
        return ask(
            HttpMethod.Post,
            "pin",
            token,
            body = json("recording_mbid" to recordingMbid, "recording_msid" to recordingMsid, "blurb_content" to blurb, "pinned_until" to pinnedUntil),
        )
    }

    suspend fun unpin(token: String): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Post, "pin/unpin", token)

    suspend fun deletePin(token: String, rowId: Long): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Post, "pin/delete/${segment(rowId)}", token)

    suspend fun pinById(rowId: Long, token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "pin/${segment(rowId)}", token)

    suspend fun userPins(
        user: String,
        count: Int? = null,
        offset: Int? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "${segment(user)}/pins",
            token,
            query = listOf("count" to count, "offset" to offset),
        )

    suspend fun followingPins(
        user: String,
        count: Int? = null,
        offset: Int? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "${segment(user)}/pins/following",
            token,
            query = listOf("count" to count, "offset" to offset),
        )

    suspend fun currentPin(user: String, token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "${segment(user)}/pins/current", token)

    suspend fun updatePin(token: String, rowId: Long, blurb: String): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "pin/update/${segment(rowId)}",
            token,
            body = json("blurb_content" to blurb),
        )

    // endregion

    // region Statistics

    suspend fun userTopArtists(
        user: String,
        count: Int? = null,
        offset: Int? = null,
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/user/${segment(user)}/artists",
            token,
            query = listOf("count" to count, "offset" to offset, "range" to range),
        )

    suspend fun userTopReleases(
        user: String,
        count: Int? = null,
        offset: Int? = null,
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/user/${segment(user)}/releases",
            token,
            query = listOf("count" to count, "offset" to offset, "range" to range),
        )

    suspend fun userTopReleaseGroups(
        user: String,
        count: Int? = null,
        offset: Int? = null,
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/user/${segment(user)}/release-groups",
            token,
            query = listOf("count" to count, "offset" to offset, "range" to range),
        )

    suspend fun userTopRecordings(
        user: String,
        count: Int? = null,
        offset: Int? = null,
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/user/${segment(user)}/recordings",
            token,
            query = listOf("count" to count, "offset" to offset, "range" to range),
        )

    suspend fun userListeningActivity(
        user: String,
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/user/${segment(user)}/listening-activity",
            token,
            query = listOf("range" to range),
        )

    suspend fun userArtistActivity(
        user: String,
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/user/${segment(user)}/artist-activity",
            token,
            query = listOf("range" to range),
        )

    suspend fun userEraActivity(
        user: String,
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/user/${segment(user)}/era-activity",
            token,
            query = listOf("range" to range),
        )

    suspend fun userGenreActivity(
        user: String,
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/user/${segment(user)}/genre-activity",
            token,
            query = listOf("range" to range),
        )

    suspend fun userArtistEvolution(
        user: String,
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/user/${segment(user)}/artist-evolution-activity",
            token,
            query = listOf("range" to range),
        )

    suspend fun userDailyActivity(
        user: String,
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/user/${segment(user)}/daily-activity",
            token,
            query = listOf("range" to range),
        )

    suspend fun userArtistMap(
        user: String,
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/user/${segment(user)}/artist-map",
            token,
            query = listOf("range" to range),
        )

    suspend fun artistListeners(
        artistMbid: String,
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/artist/${segment(artistMbid)}/listeners",
            token,
            query = listOf("range" to range),
        )

    suspend fun releaseGroupListeners(
        releaseGroupMbid: String,
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/release-group/${segment(releaseGroupMbid)}/listeners",
            token,
            query = listOf("range" to range),
        )

    suspend fun topArtists(
        count: Int? = null,
        offset: Int? = null,
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/sitewide/artists",
            token,
            query = listOf("count" to count, "offset" to offset, "range" to range),
        )

    suspend fun topReleases(
        count: Int? = null,
        offset: Int? = null,
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/sitewide/releases",
            token,
            query = listOf("count" to count, "offset" to offset, "range" to range),
        )

    suspend fun topReleaseGroups(
        count: Int? = null,
        offset: Int? = null,
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/sitewide/release-groups",
            token,
            query = listOf("count" to count, "offset" to offset, "range" to range),
        )

    suspend fun topRecordings(
        count: Int? = null,
        offset: Int? = null,
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/sitewide/recordings",
            token,
            query = listOf("count" to count, "offset" to offset, "range" to range),
        )

    suspend fun listeningActivity(
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/sitewide/listening-activity",
            token,
            query = listOf("range" to range),
        )

    suspend fun artistActivity(range: String? = null, token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/sitewide/artist-activity",
            token,
            query = listOf("range" to range),
        )

    suspend fun eraActivity(range: String? = null, token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/sitewide/era-activity",
            token,
            query = listOf("range" to range),
        )

    suspend fun artistEvolution(
        range: String? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/sitewide/artist-evolution-activity",
            token,
            query = listOf("range" to range),
        )

    suspend fun artistMap(range: String? = null, token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/sitewide/artist-map",
            token,
            query = listOf("range" to range),
        )

    suspend fun yearInMusicOf(
        user: String,
        year: Int,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/user/${segment(user)}/year-in-music/${segment(year)}",
            token,
        )

    suspend fun yearInMusic(user: String, token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "stats/user/${segment(user)}/year-in-music", token)

    suspend fun legacyYearInMusic(
        user: String,
        year: Int,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "stats/user/${segment(user)}/year-in-music/legacy/${segment(year)}",
            token,
        )

    // endregion

    // region Popularity and metadata

    suspend fun topRecordingsOfArtist(
        artistMbid: String,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "popularity/top-recordings-for-artist/${segment(artistMbid)}",
            token,
        )

    suspend fun topReleaseGroupsOfArtist(
        artistMbid: String,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "popularity/top-release-groups-for-artist/${segment(artistMbid)}",
            token,
        )

    suspend fun recordingPopularity(
        recordingMbids: List<String>,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "popularity/recording",
            token,
            body = json("recording_mbids" to recordingMbids),
        )

    suspend fun artistPopularity(
        artistMbids: List<String>,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "popularity/artist",
            token,
            body = json("artist_mbids" to artistMbids),
        )

    suspend fun releasePopularity(
        releaseMbids: List<String>,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "popularity/release",
            token,
            body = json("release_mbids" to releaseMbids),
        )

    suspend fun releaseGroupPopularity(
        releaseGroupMbids: List<String>,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "popularity/release-group",
            token,
            body = json("release_group_mbids" to releaseGroupMbids),
        )

    /** @param inc any of "artist", "tag" and "release" */
    suspend fun recordingMetadata(
        recordingMbids: List<String>,
        inc: List<String>? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "metadata/recording/",
            token,
            query = listOf("recording_mbids" to recordingMbids, "inc" to inc?.joinToString(" ")),
        )

    /** For more than fit in [recordingMetadata]'s address. */
    suspend fun manyRecordingMetadata(
        recordingMbids: List<String>,
        inc: List<String>? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "metadata/recording/",
            token,
            body = json("recording_mbids" to recordingMbids, "inc" to inc?.joinToString(" ")),
        )

    suspend fun releaseGroupMetadata(
        releaseGroupMbids: List<String>,
        inc: List<String>? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "metadata/release_group/",
            token,
            query = listOf("release_group_mbids" to releaseGroupMbids, "inc" to inc?.joinToString(" ")),
        )

    suspend fun lookup(
        token: String,
        artist: String,
        recording: String,
        release: String? = null,
        metadata: Boolean? = null,
        inc: List<String>? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "metadata/lookup/",
            token,
            query = listOf("artist_name" to artist, "recording_name" to recording, "release_name" to release, "metadata" to metadata, "inc" to inc?.joinToString(" ")),
        )

    suspend fun lookupMany(
        token: String,
        recordings: List<ListenBrainzLookup>,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "metadata/lookup/",
            token,
            body = json("recordings" to recordings),
        )

    suspend fun submitManualMapping(
        token: String,
        recordingMsid: String,
        recordingMbid: String,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "metadata/submit_manual_mapping/",
            token,
            body = json("recording_msid" to recordingMsid, "recording_mbid" to recordingMbid),
        )

    suspend fun manualMapping(token: String, recordingMsid: String): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "metadata/get_manual_mapping/",
            token,
            query = listOf("recording_msid" to recordingMsid),
        )

    suspend fun artistMetadata(
        artistMbids: List<String>,
        inc: List<String>? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "metadata/artist/",
            token,
            query = listOf("artist_mbids" to artistMbids, "inc" to inc?.joinToString(" ")),
        )

    // endregion

    // region Social

    suspend fun recommendRecording(
        token: String,
        user: String,
        recordingMbid: String? = null,
        recordingMsid: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> {
        requireRecording(recordingMbid, recordingMsid)
        return ask(
            HttpMethod.Post,
            "user/${segment(user)}/timeline-event/create/recording",
            token,
            body = json("metadata" to json("recording_mbid" to recordingMbid, "recording_msid" to recordingMsid)),
        )
    }

    /** Only for approved users. */
    suspend fun postNotification(
        token: String,
        user: String,
        message: String,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "user/${segment(user)}/timeline-event/create/notification",
            token,
            body = json("metadata" to json("message" to message)),
        )

    /** Needs a linked CritiqueBrainz account. */
    suspend fun postReview(
        token: String,
        user: String,
        entityName: String,
        entityId: String,
        entityType: String,
        text: String,
        language: String,
        rating: Int? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "user/${segment(user)}/timeline-event/create/review",
            token,
            body = json("metadata" to json("entity_name" to entityName, "entity_id" to entityId, "entity_type" to entityType, "text" to text, "language" to language, "rating" to rating)),
        )

    suspend fun feed(
        token: String,
        user: String,
        maxTs: Instant? = null,
        minTs: Instant? = null,
        count: Int? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "user/${segment(user)}/feed/events",
            token,
            query = listOf("max_ts" to maxTs, "min_ts" to minTs, "count" to count),
        )

    suspend fun feedEvent(token: String, user: String, eventId: Long): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "user/${segment(user)}/feed/events/${segment(eventId)}", token)

    suspend fun followingListens(
        token: String,
        user: String,
        maxTs: Instant? = null,
        minTs: Instant? = null,
        count: Int? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "user/${segment(user)}/feed/events/listens/following",
            token,
            query = listOf("max_ts" to maxTs, "min_ts" to minTs, "count" to count),
        )

    suspend fun similarListens(
        token: String,
        user: String,
        maxTs: Instant? = null,
        minTs: Instant? = null,
        count: Int? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "user/${segment(user)}/feed/events/listens/similar",
            token,
            query = listOf("max_ts" to maxTs, "min_ts" to minTs, "count" to count),
        )

    suspend fun deleteFeedEvent(
        token: String,
        user: String,
        eventType: String,
        eventId: Long,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "user/${segment(user)}/feed/events/delete",
            token,
            body = json("event_type" to eventType, "id" to eventId),
        )

    suspend fun hideFeedEvent(
        token: String,
        user: String,
        eventType: String,
        eventId: Long,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "user/${segment(user)}/feed/events/hide",
            token,
            body = json("event_type" to eventType, "event_id" to eventId),
        )

    suspend fun unhideFeedEvent(
        token: String,
        user: String,
        eventType: String,
        eventId: Long,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "user/${segment(user)}/feed/events/unhide",
            token,
            body = json("event_type" to eventType, "event_id" to eventId),
        )

    suspend fun recommendTo(
        token: String,
        user: String,
        users: List<String>,
        recordingMbid: String? = null,
        recordingMsid: String? = null,
        blurb: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> {
        requireRecording(recordingMbid, recordingMsid)
        return ask(
            HttpMethod.Post,
            "user/${segment(user)}/timeline-event/create/recommend-personal",
            token,
            body = json("metadata" to json("recording_mbid" to recordingMbid, "recording_msid" to recordingMsid, "users" to users, "blurb_content" to blurb)),
        )
    }

    suspend fun thank(
        token: String,
        user: String,
        eventType: String,
        eventId: Long,
        blurb: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "user/${segment(user)}/timeline-event/create/thanks",
            token,
            body = json("metadata" to json("original_event_type" to eventType, "original_event_id" to eventId, "blurb_content" to blurb)),
        )

    suspend fun followers(user: String, token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "user/${segment(user)}/followers", token)

    suspend fun following(user: String, token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "user/${segment(user)}/following", token)

    suspend fun follow(token: String, user: String): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Post, "user/${segment(user)}/follow", token)

    suspend fun unfollow(token: String, user: String): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Post, "user/${segment(user)}/unfollow", token)

    // endregion

    // region Recommendations

    suspend fun recommendedRecordings(
        user: String,
        count: Int? = null,
        offset: Int? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "cf/recommendation/user/${segment(user)}/recording",
            token,
            query = listOf("count" to count, "offset" to offset),
        )

    suspend fun submitRecommendationFeedback(
        token: String,
        recordingMbid: String,
        rating: String,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "recommendation/feedback/submit",
            token,
            body = json("recording_mbid" to recordingMbid, "rating" to rating),
        )

    suspend fun deleteRecommendationFeedback(
        token: String,
        recordingMbid: String,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "recommendation/feedback/delete",
            token,
            body = json("recording_mbid" to recordingMbid),
        )

    suspend fun recommendationFeedback(
        user: String,
        rating: String? = null,
        count: Int? = null,
        offset: Int? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "recommendation/feedback/user/${segment(user)}",
            token,
            query = listOf("rating" to rating, "count" to count, "offset" to offset),
        )

    suspend fun recommendationFeedbackFor(
        user: String,
        recordingMbids: List<String>,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "recommendation/feedback/user/${segment(user)}/recordings",
            token,
            query = listOf("mbids" to recordingMbids),
        )

    // endregion

    // region Art

    /** An SVG. */
    suspend fun coverGrid(grid: JsonObject, token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Post, "art/grid/", token, body = grid)

    suspend fun statsCoverGrid(
        user: String,
        timeRange: String,
        dimension: Int,
        layout: Int,
        imageSize: Int,
        caption: Boolean? = null,
        skipMissing: Boolean? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "art/grid-stats/${segment(user)}/${segment(timeRange)}/${segment(dimension)}/${segment(layout)}/${segment(imageSize)}",
            token,
            query = listOf("caption" to caption, "skip-missing" to skipMissing),
        )

    suspend fun artistCoverGrid(
        artistMbid: String,
        dimension: Int,
        layout: Int,
        imageSize: Int,
        caption: Boolean? = null,
        skipMissing: Boolean? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "art/artist-grid/${segment(artistMbid)}/${segment(dimension)}/${segment(layout)}/${segment(imageSize)}",
            token,
            query = listOf("caption" to caption, "skip-missing" to skipMissing),
        )

    suspend fun customCover(
        customName: String,
        user: String,
        timeRange: String,
        imageSize: Int,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "art/${segment(customName)}/${segment(user)}/${segment(timeRange)}/${segment(imageSize)}",
            token,
        )

    /**
     * An SVG.
     *
     * @param image "overview", "stats", "artists", "albums", "tracks", "discovery-playlist" or
     * "missed-playlist"
     */
    suspend fun yearInMusicCover(
        year: Int,
        user: String,
        image: String,
        branding: Boolean? = null,
        showCaption: Boolean? = null,
        anonymous: Boolean? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "art/year-in-music/${segment(year)}/${segment(user)}",
            token,
            query = listOf("image" to image, "branding" to branding, "show-caption" to showCaption, "anonymous" to anonymous),
        )

    suspend fun playlistCoverGrid(
        playlistMbid: String,
        dimension: Int,
        layout: Int,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "art/playlist/${segment(playlistMbid)}/${segment(dimension)}/${segment(layout)}",
            token,
        )

    suspend fun playlistOpenGraphImage(
        playlistMbid: String,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "art/playlist/${segment(playlistMbid)}/opengraph/", token)

    // endregion

    // region Settings

    /** `null` takes it off. */
    suspend fun setFlair(token: String, flair: String?): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "settings/flair",
            token,
            body = buildJsonObject { put("flair", JsonPrimitive(flair)) },
        )

    suspend fun setTimezone(token: String, zoneName: String): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "settings/timezone",
            token,
            body = json("zonename" to zoneName),
        )

    suspend fun setTroiPreferences(token: String, exportToSpotify: Boolean): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Post,
            "settings/troi",
            token,
            body = json("export_to_spotify" to exportToSpotify),
        )

    suspend fun setPlayerPreferences(token: String, preferences: JsonObject): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Post, "settings/brainzplayer", token, body = preferences)

    // endregion

    // region Explore, donors and status

    suspend fun userFreshReleases(
        user: String,
        sort: String? = null,
        past: Boolean? = null,
        future: Boolean? = null,
        days: Int? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "user/${segment(user)}/fresh_releases",
            token,
            query = listOf("sort" to sort, "past" to past, "future" to future, "days" to days),
        )

    /** @param releaseDate as YYYY-MM-DD */
    suspend fun freshReleases(
        releaseDate: String? = null,
        sort: String? = null,
        past: Boolean? = null,
        future: Boolean? = null,
        days: Int? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "explore/fresh-releases/",
            token,
            query = listOf("release_date" to releaseDate, "sort" to sort, "past" to past, "future" to future, "days" to days),
        )

    /** @param color as RRGGBB */
    suspend fun releasesByColor(
        color: String,
        count: Int? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "explore/color/${segment(color)}",
            token,
            query = listOf("count" to count),
        )

    suspend fun radioPlaylist(
        prompt: String,
        mode: String,
        token: String,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "explore/lb-radio",
            token,
            query = listOf("prompt" to prompt, "mode" to mode),
        )

    suspend fun recentDonors(
        count: Int? = null,
        offset: Int? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "donors/recent",
            token,
            query = listOf("count" to count, "offset" to offset),
        )

    suspend fun biggestDonors(
        count: Int? = null,
        offset: Int? = null,
        token: String? = null,
    ): ListenBrainzAnswer<ListenBrainzBody> =
        ask(
            HttpMethod.Get,
            "donors/biggest",
            token,
            query = listOf("count" to count, "offset" to offset),
        )

    suspend fun donorFlairs(token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "donors/all-flairs", token)

    suspend fun dumpInfo(id: Int? = null, token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "status/get-dump-info", token, query = listOf("id" to id))

    suspend fun serviceStatus(token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "status/service-status", token)

    suspend fun playlistStatus(token: String? = null): ListenBrainzAnswer<ListenBrainzBody> =
        ask(HttpMethod.Get, "status/playlist-status", token)

    // endregion

    private fun requireRecording(mbid: String?, msid: String?) =
        require(mbid != null || msid != null) { "Neither an MBID nor an MSID" }

    /** A value as one part of a path, a `/` in it included. */
    private fun segment(value: Any) = value.toString().encodeURLPathPart()

    /** A JSON object of those of [values] that aren't `null`. */
    private fun json(vararg values: Pair<String, Any?>): JsonObject = buildJsonObject {
        values.forEach { [name, value] ->
            if (value != null) put(name, element(value))
        }
    }

    private fun element(value: Any): JsonElement = when (value) {
        is JsonElement -> value
        is Number -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is Instant -> JsonPrimitive(value.epochSeconds)
        is List<*> -> JsonArray(value.map { element(requireNotNull(it)) })
        is ListenBrainzLookup -> json(
            "artist_name" to value.artist,
            "recording_name" to value.recording,
            "release_name" to value.release,
        )

        else -> JsonPrimitive(value.toString())
    }

    /**
     * Sends one request. Of [query], what is `null` is left out, and a list is joined with commas,
     * except for `tag`, which is repeated.
     *
     * @param isPage whether a web page is what was asked for, else one is taken for a page
     * answering in the server's place, like a Wi-Fi sign in
     */
    private suspend fun ask(
        method: HttpMethod,
        path: String,
        token: String?,
        query: List<Pair<String, Any?>> = emptyList(),
        body: JsonObject? = null,
        isPage: Boolean = false,
    ): ListenBrainzAnswer<ListenBrainzBody> {
        if (token != null && !token.isToken())
            return ListenBrainzAnswer.Refused(HttpStatusCode.Unauthorized.value)

        return try {
            lock.withLock {
                blockedFor()?.let { return@withLock ListenBrainzAnswer.RateLimited(it) }

                val response = send(method, path, token) {
                    query.forEach { [name, value] ->
                        when {
                            value == null -> {}
                            value is Instant -> parameter(name, value.epochSeconds)
                            value is List<*> && name == "tag" -> value.forEach { parameter(name, it) }
                            value is List<*> -> parameter(name, value.joinToString(","))
                            else -> parameter(name, value)
                        }
                    }
                    if (body != null)
                        setBody(TextContent(body.toString(), ContentType.Application.Json))
                }
                when {
                    response.status == HttpStatusCode.TooManyRequests ->
                        ListenBrainzAnswer.RateLimited(blockedFor() ?: Duration.ZERO)

                    !response.status.isSuccess() -> ListenBrainzAnswer.Refused(
                        response.status.value,
                        response.json()?.get("error")
                            ?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() },
                    )

                    !isPage && response.contentType()?.match(ContentType.Text.Html) == true ->
                        ListenBrainzAnswer.Refused(response.status.value)

                    else ->
                        ListenBrainzAnswer.Success(
                            response.status.value,
                            ListenBrainzBody(response.bodyAsBytes()),
                        )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LOGGER.warn("Couldn't call $path", e)
            ListenBrainzAnswer.Unreachable
        }
    }

    /** One request, in its turn. Call it with [lock] held. */
    private suspend fun send(
        method: HttpMethod,
        path: String,
        token: String?,
        block: HttpRequestBuilder.() -> Unit = {},
    ): HttpResponse {
        nextRequest?.let { delay(-it.elapsedNow()) }
        nextRequest = timeSource.markNow() + minInterval

        // A path from the root is outside the versioned API
        val url = if (path.startsWith("/")) "$API_URL$path" else "$API_URL/1/$path"
        val response = client.request(url) {
            this.method = method
            token?.let { header(HttpHeaders.Authorization, "Token $it") }
            // ListenBrainz may block clients that don't name themselves
            identify(clientInfo)
            // The caller tries again later on its own
            retry { noRetry() }
            block()
        }
        readLimit(response)
        return response
    }

    /** Remembers how long to stay away when [response] says no more requests are left. */
    private fun readLimit(response: HttpResponse) {
        val limited = response.status == HttpStatusCode.TooManyRequests
        if (!limited && response.headers["X-RateLimit-Remaining"]?.toIntOrNull() != 0) return

        val wait = response.headers["X-RateLimit-Reset-In"]?.toLongOrNull()?.seconds
            ?: if (limited) DEFAULT_BLOCK else return
        blockedUntil = timeSource.markNow() + wait
    }

    /** How long no request should be made, `null` when one may. */
    private fun blockedFor(): Duration? =
        blockedUntil?.let { -it.elapsedNow() }?.takeIf { it.isPositive() }

    private suspend fun HttpResponse.json(): JsonObject? {
        val text = bodyAsText()
        return runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
    }

    private suspend fun HttpResponse.saysEmailIsMissing(): Boolean =
        json()?.get("error")?.jsonPrimitive?.contentOrNull
            ?.contains("verified email", ignoreCase = true) == true

    /** Whether it can be a token at all: printable text a header can carry. */
    private fun String.isToken() = isNotEmpty() && all { it in '!'..'~' }

    companion object {

        /** Most listens one submission takes. */
        const val MAX_LISTENS = 1000
    }
}
