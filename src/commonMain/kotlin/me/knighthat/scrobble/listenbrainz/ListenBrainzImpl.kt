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

import me.knighthat.scrobble.AccountQueue
import me.knighthat.scrobble.QueuedScrobbler
import me.knighthat.scrobble.ServiceConfig
import me.knighthat.scrobble.SignInResult
import io.ktor.http.HttpStatusCode
import io.ktor.http.HttpMethod
import kotlin.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import me.knighthat.scrobble.ExperimentalScrobbleApi

@OptIn(ExperimentalScrobbleApi::class)
internal class ListenBrainzImpl(
    private val transport: ListenBrainzTransport,
    private val config: ServiceConfig,
) : QueuedScrobbler(), ListenBrainz {

    override fun createQueue() = AccountQueue(
        name = "ListenBrainz",
        appName = transport.clientInfo.name,
        service = ListenBrainzService(this),
        config = config,
        check = ::whose,
    )

    private suspend fun whose(token: String): SignInResult =
        when (val answer = users.validateToken(token)) {
            is ListenBrainzAnswer.Success -> {
                val name = answer.body.userName
                when {
                    answer.body.valid == false -> SignInResult.Invalid
                    answer.body.valid == true && !name.isNullOrEmpty() -> SignInResult.Success(name)
                    else -> SignInResult.Refused(answer.status)
                }
            }

            is ListenBrainzAnswer.Refused ->
                if (answer.status == HttpStatusCode.Unauthorized.value)
                    SignInResult.Invalid
                else
                    SignInResult.Refused(answer.status)

            is ListenBrainzAnswer.RateLimited ->
                SignInResult.Refused(HttpStatusCode.TooManyRequests.value)

            ListenBrainzAnswer.Unreachable -> SignInResult.Unreachable
        }


    override val users = object : ListenBrainz.Users {

        override suspend fun submitListens(
            token: String,
            type: ListenBrainzListenType,
            listens: List<ListenBrainzSubmission>,
        ): ListenBrainzAnswer<Unit> {
            require(listens.size == 1 || type == ListenBrainzListenType.Import && listens.size in 1..ListenBrainzTransport.MAX_LISTENS) {
                "${listens.size} listens can't be sent as $type"
            }
            val sentAs = when (type) {
                ListenBrainzListenType.PlayingNow -> ListenType.PLAYING_NOW
                ListenBrainzListenType.Single -> ListenType.SINGLE
                ListenBrainzListenType.Import -> ListenType.IMPORT
            }
            return transport.ask(
                HttpMethod.Post,
                "submit-listens",
                token,
                body = buildJsonObject {
                    put("listen_type", sentAs.value)
                    putJsonArray("payload") {
                        listens.forEach {
                            val listen = Listen(it.artist, it.track, it.release, it.duration, it.listenedAt)
                            add(listen.toJson(sentAs, transport.clientInfo))
                        }
                    }
                },
            ).confirmed()
        }
        override suspend fun validateToken(token: String): ListenBrainzAnswer<ListenBrainzTokenInfo> =
            transport.ask(HttpMethod.Get, "validate-token", token).read()
        override suspend fun searchUsers(
            term: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserSearchResults> =
            transport.ask(HttpMethod.Get, "search/users/", token, query = listOf("search_term" to term)).read()
        override suspend fun listens(
            user: String,
            maxTs: Instant?,
            minTs: Instant?,
            count: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzListens> =
            transport.ask(
                HttpMethod.Get,
                "user/${transport.segment(user)}/listens",
                token,
                query = listOf("max_ts" to maxTs, "min_ts" to minTs, "count" to count),
            ).read("payload")
        override suspend fun listenCount(
            user: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzListenCount> =
            transport.ask(HttpMethod.Get, "user/${transport.segment(user)}/listen-count", token).read("payload")
        override suspend fun playingNow(
            user: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzListens> =
            transport.ask(HttpMethod.Get, "user/${transport.segment(user)}/playing-now", token).read("payload")
        override suspend fun clearPlayingNow(
            token: String,
            client: String?,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(HttpMethod.Post, "playing-now/delete", token, body = transport.json("client" to client)).done()
        override suspend fun similarUsers(
            user: String,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzSimilarUser>> =
            transport.ask(HttpMethod.Get, "user/${transport.segment(user)}/similar-users", token).read("payload")
        override suspend fun similarity(
            user: String,
            other: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSimilarUser> =
            transport.ask(HttpMethod.Get, "user/${transport.segment(user)}/similar-to/${transport.segment(other)}", token).read("payload")
        override suspend fun deleteListen(
            token: String,
            listenedAt: Instant,
            recordingMsid: String,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(
                HttpMethod.Post,
                "delete-listen",
                token,
                body = transport.json("listened_at" to listenedAt, "recording_msid" to recordingMsid),
            ).done()
        override suspend fun userPlaylistRecommendations(
            user: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPlaylists> =
            transport.ask(HttpMethod.Get, "user/${transport.segment(user)}/playlists/recommendations", token).read()
        override suspend fun searchUserPlaylists(
            user: String,
            query: String,
            count: Int?,
            offset: Int?,
            tags: List<String>?,
            includeGlobal: Boolean?,
            type: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPlaylists> =
            transport.ask(
                HttpMethod.Get,
                "user/${transport.segment(user)}/playlists/search",
                token,
                query = listOf("query" to query, "count" to count, "offset" to offset, "tag" to tags, "include_global" to includeGlobal, "type" to type),
            ).read()
        override suspend fun userPlaylistTags(
            user: String,
            collaborator: Boolean?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserPlaylistTags> =
            transport.ask(
                HttpMethod.Get,
                "user/${transport.segment(user)}/playlists/tags",
                token,
                query = listOf("collaborator" to collaborator),
            ).read()
        override suspend fun userServices(
            user: String,
            token: String,
        ): ListenBrainzAnswer<ListenBrainzUserServices> =
            transport.ask(HttpMethod.Get, "user/${transport.segment(user)}/services", token).read()
        override suspend fun radioByTags(
            tags: List<String>,
            operator: String?,
            popBegin: Int,
            popEnd: Int,
            count: Int?,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzTagRadioRecording>> =
            transport.ask(
                HttpMethod.Get,
                "lb-radio/tags",
                token,
                query = listOf("tag" to tags, "operator" to operator, "pop_begin" to popBegin, "pop_end" to popEnd, "count" to count),
            ).read()
        override suspend fun radioByArtist(
            artistMbid: String,
            mode: String,
            maxSimilarArtists: Int,
            maxRecordingsPerArtist: Int,
            popBegin: Int,
            popEnd: Int,
            token: String?,
        ): ListenBrainzAnswer<Map<String, List<ListenBrainzArtistRadioRecording>>> =
            transport.ask(
                HttpMethod.Get,
                "lb-radio/artist/${transport.segment(artistMbid)}",
                token,
                query = listOf("mode" to mode, "max_similar_artists" to maxSimilarArtists, "max_recordings_per_artist" to maxRecordingsPerArtist, "pop_begin" to popBegin, "pop_end" to popEnd),
            ).read()
        override suspend fun latestImport(
            user: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzLatestImport> =
            transport.ask(HttpMethod.Get, "latest-import", token, query = listOf("user_name" to user)).read()
        override suspend fun setLatestImport(
            token: String,
            newest: Instant,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(HttpMethod.Post, "latest-import", token, body = transport.json("ts" to newest)).done()
    }

    override val exports = object : ListenBrainz.Exports {
        override suspend fun createExport(
            token: String,
            startTime: Instant?,
            endTime: Instant?,
        ): ListenBrainzAnswer<ListenBrainzExport> =
            transport.ask(
                HttpMethod.Post,
                "export/",
                token,
                body = transport.json("start_time" to startTime, "end_time" to endTime),
            ).read()
        override suspend fun exports(token: String): ListenBrainzAnswer<List<ListenBrainzExport>> =
            transport.ask(HttpMethod.Get, "export/list", token).read()
        override suspend fun export(
            token: String,
            exportId: Long,
        ): ListenBrainzAnswer<ListenBrainzExport> =
            transport.ask(HttpMethod.Get, "export/${transport.segment(exportId)}", token).read()
        override suspend fun downloadExport(
            token: String,
            exportId: Long,
        ): ListenBrainzAnswer<ByteArray> =
            transport.ask(HttpMethod.Get, "export/${transport.segment(exportId)}/download", token).bytes()
        override suspend fun deleteExport(
            token: String,
            exportId: Long,
        ): ListenBrainzAnswer<ListenBrainzDeletedExport> =
            transport.ask(HttpMethod.Post, "export/${transport.segment(exportId)}/delete", token).read()
    }

    override val playlists = object : ListenBrainz.Playlists {
        override suspend fun userPlaylists(
            user: String,
            count: Int?,
            offset: Int?,
            tags: List<String>?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPlaylists> =
            transport.ask(
                HttpMethod.Get,
                "user/${transport.segment(user)}/playlists",
                token,
                query = listOf("count" to count, "offset" to offset, "tag" to tags),
            ).read()
        override suspend fun playlistsCreatedFor(
            user: String,
            count: Int?,
            offset: Int?,
            tags: List<String>?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPlaylists> =
            transport.ask(
                HttpMethod.Get,
                "user/${transport.segment(user)}/playlists/createdfor",
                token,
                query = listOf("count" to count, "offset" to offset, "tag" to tags),
            ).read()
        override suspend fun collaboratorPlaylists(
            user: String,
            count: Int?,
            offset: Int?,
            tags: List<String>?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPlaylists> =
            transport.ask(
                HttpMethod.Get,
                "user/${transport.segment(user)}/playlists/collaborator",
                token,
                query = listOf("count" to count, "offset" to offset, "tag" to tags),
            ).read()
        override suspend fun createPlaylist(
            token: String,
            playlist: ListenBrainzPlaylist,
        ): ListenBrainzAnswer<ListenBrainzCreatedPlaylist> =
            transport.ask(HttpMethod.Post, "playlist/create", token, body = wrapped(playlist)).read()
        override suspend fun searchPlaylists(
            query: String,
            count: Int?,
            offset: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPlaylists> =
            transport.ask(
                HttpMethod.Get,
                "playlist/search",
                token,
                query = listOf("query" to query, "count" to count, "offset" to offset),
            ).read()
        override suspend fun editPlaylist(
            token: String,
            playlistMbid: String,
            playlist: ListenBrainzPlaylist,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(HttpMethod.Post, "playlist/edit/${transport.segment(playlistMbid)}", token, body = wrapped(playlist)).done()
        override suspend fun playlist(
            playlistMbid: String,
            fetchMetadata: Boolean?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPlaylistEntry> =
            transport.ask(
                HttpMethod.Get,
                "playlist/${transport.segment(playlistMbid)}",
                token,
                query = listOf("fetch_metadata" to fetchMetadata),
            ).read()
        override suspend fun playlistXspf(
            playlistMbid: String,
            fetchMetadata: Boolean?,
            token: String?,
        ): ListenBrainzAnswer<String> =
            transport.ask(
                HttpMethod.Get,
                "playlist/${transport.segment(playlistMbid)}/xspf",
                token,
                query = listOf("fetch_metadata" to fetchMetadata),
            ).text()
        override suspend fun addPlaylistItems(
            token: String,
            playlistMbid: String,
            playlist: ListenBrainzPlaylist,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(
                HttpMethod.Post,
                "playlist/${transport.segment(playlistMbid)}/item/add",
                token,
                body = wrapped(playlist),
            ).done()
        override suspend fun insertPlaylistItems(
            token: String,
            playlistMbid: String,
            offset: Int,
            playlist: ListenBrainzPlaylist,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(
                HttpMethod.Post,
                "playlist/${transport.segment(playlistMbid)}/item/add/${transport.segment(offset)}",
                token,
                body = wrapped(playlist),
            ).done()
        override suspend fun movePlaylistItems(
            token: String,
            playlistMbid: String,
            recordingMbid: String,
            from: Int,
            to: Int,
            count: Int,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(
                HttpMethod.Post,
                "playlist/${transport.segment(playlistMbid)}/item/move",
                token,
                body = transport.json("mbid" to recordingMbid, "from" to from, "to" to to, "count" to count),
            ).done()
        override suspend fun deletePlaylistItems(
            token: String,
            playlistMbid: String,
            index: Int,
            count: Int,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(
                HttpMethod.Post,
                "playlist/${transport.segment(playlistMbid)}/item/delete",
                token,
                body = transport.json("index" to index, "count" to count),
            ).done()
        override suspend fun deletePlaylist(
            token: String,
            playlistMbid: String,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(HttpMethod.Post, "playlist/${transport.segment(playlistMbid)}/delete", token).done()
        override suspend fun copyPlaylist(
            token: String,
            playlistMbid: String,
        ): ListenBrainzAnswer<ListenBrainzCreatedPlaylist> =
            transport.ask(HttpMethod.Post, "playlist/${transport.segment(playlistMbid)}/copy", token).read()
        override suspend fun addPlaylistTags(
            token: String,
            playlistMbid: String,
            tags: List<String>,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(
                HttpMethod.Post,
                "playlist/${transport.segment(playlistMbid)}/tags",
                token,
                body = transport.json("tags" to tags),
            ).done()
        override suspend fun removePlaylistTag(
            token: String,
            playlistMbid: String,
            tag: String,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(
                HttpMethod.Delete,
                "playlist/${transport.segment(playlistMbid)}/tags/${transport.segment(tag)}",
                token,
            ).done()
        override suspend fun exportPlaylist(
            token: String,
            playlistMbid: String,
            service: String,
            isPublic: Boolean?,
        ): ListenBrainzAnswer<ListenBrainzExportedPlaylist> =
            transport.ask(
                HttpMethod.Post,
                "playlist/${transport.segment(playlistMbid)}/export/${transport.segment(service)}",
                token,
                query = listOf("is_public" to isPublic),
            ).read()
        override suspend fun servicePlaylists(
            token: String,
            service: String,
        ): ListenBrainzAnswer<List<ListenBrainzServicePlaylist>> =
            transport.ask(HttpMethod.Get, "playlist/import/${transport.segment(service)}", token).read()
        override suspend fun musicBrainzCollections(
            token: String,
        ): ListenBrainzAnswer<List<ListenBrainzMusicBrainzCollection>> =
            transport.ask(HttpMethod.Get, "playlist/import/musicbrainz/collections", token).read()
        override suspend fun spotifyTracks(
            token: String,
            playlistId: String,
        ): ListenBrainzAnswer<ListenBrainzPlaylistEntry> =
            transport.ask(HttpMethod.Get, "playlist/spotify/${transport.segment(playlistId)}/tracks", token).read()
        override suspend fun appleMusicTracks(
            token: String,
            playlistId: String,
        ): ListenBrainzAnswer<ListenBrainzPlaylistEntry> =
            transport.ask(HttpMethod.Get, "playlist/apple_music/${transport.segment(playlistId)}/tracks", token).read()
        override suspend fun soundCloudTracks(
            token: String,
            playlistId: String,
        ): ListenBrainzAnswer<ListenBrainzPlaylistEntry> =
            transport.ask(HttpMethod.Get, "playlist/soundcloud/${transport.segment(playlistId)}/tracks", token).read()
        override suspend fun exportJspf(
            token: String,
            service: String,
            playlist: ListenBrainzPlaylist,
            isPublic: Boolean?,
        ): ListenBrainzAnswer<ListenBrainzExportedPlaylist> =
            transport.ask(
                HttpMethod.Post,
                "playlist/export-jspf/${transport.segment(service)}",
                token,
                query = listOf("is_public" to isPublic),
                body = encoded(playlist),
            ).read()
    }

    override val feedback = object : ListenBrainz.Feedback {
        override suspend fun submitFeedback(
            token: String,
            score: Int,
            recordingMbid: String?,
            recordingMsid: String?,
        ): ListenBrainzAnswer<Unit> {
            transport.requireRecording(recordingMbid, recordingMsid)
            return transport.ask(
                HttpMethod.Post,
                "feedback/recording-feedback",
                token,
                body = transport.json("score" to score, "recording_mbid" to recordingMbid, "recording_msid" to recordingMsid),
            ).done()
        }
        override suspend fun userFeedback(
            user: String,
            score: Int?,
            count: Int?,
            offset: Int?,
            metadata: Boolean?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzFeedbackList> =
            transport.ask(
                HttpMethod.Get,
                "feedback/user/${transport.segment(user)}/get-feedback",
                token,
                query = listOf("score" to score, "count" to count, "offset" to offset, "metadata" to metadata),
            ).read()
        override suspend fun recordingFeedbackByMbid(
            recordingMbid: String,
            score: Int?,
            count: Int?,
            offset: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzRecordingFeedbackList> =
            transport.ask(
                HttpMethod.Get,
                "feedback/recording/${transport.segment(recordingMbid)}/get-feedback-mbid",
                token,
                query = listOf("score" to score, "count" to count, "offset" to offset),
            ).read()
        override suspend fun recordingFeedbackByMsid(
            recordingMsid: String,
            score: Int?,
            count: Int?,
            offset: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzRecordingFeedbackList> =
            transport.ask(
                HttpMethod.Get,
                "feedback/recording/${transport.segment(recordingMsid)}/get-feedback",
                token,
                query = listOf("score" to score, "count" to count, "offset" to offset),
            ).read()
        override suspend fun feedbackForRecordings(
            user: String,
            recordingMbids: List<String>?,
            recordingMsids: List<String>?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzRecordingFeedbackList> =
            transport.ask(
                HttpMethod.Post,
                "feedback/user/${transport.segment(user)}/get-feedback-for-recordings",
                token,
                body = transport.json("recording_mbids" to recordingMbids, "recording_msids" to recordingMsids),
            ).read()
        override suspend fun feedbackForFewRecordings(
            user: String,
            recordingMbids: List<String>?,
            recordingMsids: List<String>?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzRecordingFeedbackList> =
            transport.ask(
                HttpMethod.Get,
                "feedback/user/${transport.segment(user)}/get-feedback-for-recordings",
                token,
                query = listOf("recording_mbids" to recordingMbids, "recording_msids" to recordingMsids),
            ).read()
        override suspend fun importFeedback(
            token: String,
            service: String,
            userName: String?,
        ): ListenBrainzAnswer<ListenBrainzFeedbackImport> =
            transport.ask(
                HttpMethod.Post,
                "feedback/import",
                token,
                body = transport.json("service" to service, "user_name" to userName),
            ).read()
        override suspend fun pin(
            token: String,
            recordingMbid: String?,
            recordingMsid: String?,
            blurb: String?,
            pinnedUntil: Instant?,
        ): ListenBrainzAnswer<ListenBrainzPin> {
            transport.requireRecording(recordingMbid, recordingMsid)
            return transport.ask(
                HttpMethod.Post,
                "pin",
                token,
                body = transport.json("recording_mbid" to recordingMbid, "recording_msid" to recordingMsid, "blurb_content" to blurb, "pinned_until" to pinnedUntil),
            ).read()
        }
        override suspend fun unpin(token: String): ListenBrainzAnswer<Unit> =
            transport.ask(HttpMethod.Post, "pin/unpin", token).done()
        override suspend fun deletePin(
            token: String,
            rowId: Long,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(HttpMethod.Post, "pin/delete/${transport.segment(rowId)}", token).done()
        override suspend fun pinById(
            rowId: Long,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPin> =
            transport.ask(HttpMethod.Get, "pin/${transport.segment(rowId)}", token).read()
        override suspend fun userPins(
            user: String,
            count: Int?,
            offset: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPins> =
            transport.ask(
                HttpMethod.Get,
                "${transport.segment(user)}/pins",
                token,
                query = listOf("count" to count, "offset" to offset),
            ).read()
        override suspend fun followingPins(
            user: String,
            count: Int?,
            offset: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPins> =
            transport.ask(
                HttpMethod.Get,
                "${transport.segment(user)}/pins/following",
                token,
                query = listOf("count" to count, "offset" to offset),
            ).read()
        override suspend fun currentPin(
            user: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPin> =
            transport.ask(HttpMethod.Get, "${transport.segment(user)}/pins/current", token).read()
        override suspend fun updatePin(
            token: String,
            rowId: Long,
            blurb: String,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(
                HttpMethod.Post,
                "pin/update/${transport.segment(rowId)}",
                token,
                body = transport.json("blurb_content" to blurb),
            ).done()
    }

    override val statistics = object : ListenBrainz.Statistics {
        override suspend fun userTopArtists(
            user: String,
            count: Int?,
            offset: Int?,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzTopArtists> =
            transport.ask(
                HttpMethod.Get,
                "stats/user/${transport.segment(user)}/artists",
                token,
                query = listOf("count" to count, "offset" to offset, "range" to range),
            ).read("payload")
        override suspend fun userTopReleases(
            user: String,
            count: Int?,
            offset: Int?,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzTopReleases> =
            transport.ask(
                HttpMethod.Get,
                "stats/user/${transport.segment(user)}/releases",
                token,
                query = listOf("count" to count, "offset" to offset, "range" to range),
            ).read("payload")
        override suspend fun userTopReleaseGroups(
            user: String,
            count: Int?,
            offset: Int?,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzTopReleaseGroups> =
            transport.ask(
                HttpMethod.Get,
                "stats/user/${transport.segment(user)}/release-groups",
                token,
                query = listOf("count" to count, "offset" to offset, "range" to range),
            ).read("payload")
        override suspend fun userTopRecordings(
            user: String,
            count: Int?,
            offset: Int?,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzTopRecordings> =
            transport.ask(
                HttpMethod.Get,
                "stats/user/${transport.segment(user)}/recordings",
                token,
                query = listOf("count" to count, "offset" to offset, "range" to range),
            ).read("payload")
        override suspend fun userListeningActivity(
            user: String,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserListeningActivity> =
            transport.ask(
                HttpMethod.Get,
                "stats/user/${transport.segment(user)}/listening-activity",
                token,
                query = listOf("range" to range),
            ).read("payload")
        override suspend fun userArtistActivity(
            user: String,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserArtistActivity> =
            transport.ask(
                HttpMethod.Get,
                "stats/user/${transport.segment(user)}/artist-activity",
                token,
                query = listOf("range" to range),
            ).read("payload")
        override suspend fun userEraActivity(
            user: String,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserEraActivity> =
            transport.ask(
                HttpMethod.Get,
                "stats/user/${transport.segment(user)}/era-activity",
                token,
                query = listOf("range" to range),
            ).read("payload")
        override suspend fun userGenreActivity(
            user: String,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserGenreActivity> =
            transport.ask(
                HttpMethod.Get,
                "stats/user/${transport.segment(user)}/genre-activity",
                token,
                query = listOf("range" to range),
            ).read("payload")
        override suspend fun userArtistEvolution(
            user: String,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserArtistEvolution> =
            transport.ask(
                HttpMethod.Get,
                "stats/user/${transport.segment(user)}/artist-evolution-activity",
                token,
                query = listOf("range" to range),
            ).read("payload")
        override suspend fun userDailyActivity(
            user: String,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserDailyActivity> =
            transport.ask(
                HttpMethod.Get,
                "stats/user/${transport.segment(user)}/daily-activity",
                token,
                query = listOf("range" to range),
            ).read("payload")
        override suspend fun userArtistMap(
            user: String,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserArtistMap> =
            transport.ask(
                HttpMethod.Get,
                "stats/user/${transport.segment(user)}/artist-map",
                token,
                query = listOf("range" to range),
            ).read("payload")
        override suspend fun artistListeners(
            artistMbid: String,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzArtistListeners> =
            transport.ask(
                HttpMethod.Get,
                "stats/artist/${transport.segment(artistMbid)}/listeners",
                token,
                query = listOf("range" to range),
            ).read("payload")
        override suspend fun releaseGroupListeners(
            releaseGroupMbid: String,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzReleaseGroupListeners> =
            transport.ask(
                HttpMethod.Get,
                "stats/release-group/${transport.segment(releaseGroupMbid)}/listeners",
                token,
                query = listOf("range" to range),
            ).read("payload")
        override suspend fun topArtists(
            count: Int?,
            offset: Int?,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSitewideTopArtists> =
            transport.ask(
                HttpMethod.Get,
                "stats/sitewide/artists",
                token,
                query = listOf("count" to count, "offset" to offset, "range" to range),
            ).read("payload")
        override suspend fun topReleases(
            count: Int?,
            offset: Int?,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSitewideTopReleases> =
            transport.ask(
                HttpMethod.Get,
                "stats/sitewide/releases",
                token,
                query = listOf("count" to count, "offset" to offset, "range" to range),
            ).read("payload")
        override suspend fun topReleaseGroups(
            count: Int?,
            offset: Int?,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSitewideTopReleaseGroups> =
            transport.ask(
                HttpMethod.Get,
                "stats/sitewide/release-groups",
                token,
                query = listOf("count" to count, "offset" to offset, "range" to range),
            ).read("payload")
        override suspend fun topRecordings(
            count: Int?,
            offset: Int?,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSitewideTopRecordings> =
            transport.ask(
                HttpMethod.Get,
                "stats/sitewide/recordings",
                token,
                query = listOf("count" to count, "offset" to offset, "range" to range),
            ).read("payload")
        override suspend fun listeningActivity(
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSitewideListeningActivity> =
            transport.ask(
                HttpMethod.Get,
                "stats/sitewide/listening-activity",
                token,
                query = listOf("range" to range),
            ).read("payload")
        override suspend fun artistActivity(
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSitewideArtistActivity> =
            transport.ask(
                HttpMethod.Get,
                "stats/sitewide/artist-activity",
                token,
                query = listOf("range" to range),
            ).read("payload")
        override suspend fun eraActivity(
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSitewideEraActivity> =
            transport.ask(
                HttpMethod.Get,
                "stats/sitewide/era-activity",
                token,
                query = listOf("range" to range),
            ).read("payload")
        override suspend fun artistEvolution(
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSitewideArtistEvolution> =
            transport.ask(
                HttpMethod.Get,
                "stats/sitewide/artist-evolution-activity",
                token,
                query = listOf("range" to range),
            ).read("payload")
        override suspend fun artistMap(
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSitewideArtistMap> =
            transport.ask(
                HttpMethod.Get,
                "stats/sitewide/artist-map",
                token,
                query = listOf("range" to range),
            ).read("payload")
        override suspend fun yearInMusicOf(
            user: String,
            year: Int,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzYearInMusic> =
            transport.ask(
                HttpMethod.Get,
                "stats/user/${transport.segment(user)}/year-in-music/${transport.segment(year)}",
                token,
            ).read("payload")
        override suspend fun yearInMusic(
            user: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzYearInMusic> =
            transport.ask(HttpMethod.Get, "stats/user/${transport.segment(user)}/year-in-music", token).read("payload")
        override suspend fun legacyYearInMusic(
            user: String,
            year: Int,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzYearInMusic> =
            transport.ask(
                HttpMethod.Get,
                "stats/user/${transport.segment(user)}/year-in-music/legacy/${transport.segment(year)}",
                token,
            ).read("payload")
    }

    override val metadata = object : ListenBrainz.Metadata {
        override suspend fun topRecordingsOfArtist(
            artistMbid: String,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzPopularRecording>> =
            transport.ask(
                HttpMethod.Get,
                "popularity/top-recordings-for-artist/${transport.segment(artistMbid)}",
                token,
            ).read()
        override suspend fun topReleaseGroupsOfArtist(
            artistMbid: String,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzPopularReleaseGroup>> =
            transport.ask(
                HttpMethod.Get,
                "popularity/top-release-groups-for-artist/${transport.segment(artistMbid)}",
                token,
            ).read()
        override suspend fun recordingPopularity(
            recordingMbids: List<String>,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzRecordingPopularity>> =
            transport.ask(
                HttpMethod.Post,
                "popularity/recording",
                token,
                body = transport.json("recording_mbids" to recordingMbids),
            ).read()
        override suspend fun artistPopularity(
            artistMbids: List<String>,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzArtistPopularity>> =
            transport.ask(
                HttpMethod.Post,
                "popularity/artist",
                token,
                body = transport.json("artist_mbids" to artistMbids),
            ).read()
        override suspend fun releasePopularity(
            releaseMbids: List<String>,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzReleasePopularity>> =
            transport.ask(
                HttpMethod.Post,
                "popularity/release",
                token,
                body = transport.json("release_mbids" to releaseMbids),
            ).read()
        override suspend fun releaseGroupPopularity(
            releaseGroupMbids: List<String>,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzReleaseGroupPopularity>> =
            transport.ask(
                HttpMethod.Post,
                "popularity/release-group",
                token,
                body = transport.json("release_group_mbids" to releaseGroupMbids),
            ).read()
        override suspend fun recordingMetadata(
            recordingMbids: List<String>,
            inc: List<String>?,
            token: String?,
        ): ListenBrainzAnswer<Map<String, ListenBrainzRecordingMetadata>> =
            transport.ask(
                HttpMethod.Get,
                "metadata/recording/",
                token,
                query = listOf("recording_mbids" to recordingMbids, "inc" to inc?.joinToString(" ")),
            ).read()
        override suspend fun manyRecordingMetadata(
            recordingMbids: List<String>,
            inc: List<String>?,
            token: String?,
        ): ListenBrainzAnswer<Map<String, ListenBrainzRecordingMetadata>> =
            transport.ask(
                HttpMethod.Post,
                "metadata/recording/",
                token,
                body = transport.json("recording_mbids" to recordingMbids, "inc" to inc?.joinToString(" ")),
            ).read()
        override suspend fun releaseGroupMetadata(
            releaseGroupMbids: List<String>,
            inc: List<String>?,
            token: String?,
        ): ListenBrainzAnswer<Map<String, ListenBrainzReleaseGroupMetadata>> =
            transport.ask(
                HttpMethod.Get,
                "metadata/release_group/",
                token,
                query = listOf("release_group_mbids" to releaseGroupMbids, "inc" to inc?.joinToString(" ")),
            ).read()
        override suspend fun lookup(
            token: String,
            artist: String,
            recording: String,
            release: String?,
            metadata: Boolean?,
            inc: List<String>?,
        ): ListenBrainzAnswer<ListenBrainzLookupResult> =
            transport.ask(
                HttpMethod.Get,
                "metadata/lookup/",
                token,
                query = listOf("artist_name" to artist, "recording_name" to recording, "release_name" to release, "metadata" to metadata, "inc" to inc?.joinToString(" ")),
            ).read()
        override suspend fun lookupMany(
            token: String,
            recordings: List<ListenBrainzLookup>,
        ): ListenBrainzAnswer<List<ListenBrainzLookupResult>> =
            transport.ask(
                HttpMethod.Post,
                "metadata/lookup/",
                token,
                body = transport.json("recordings" to recordings),
            ).read()
        override suspend fun submitManualMapping(
            token: String,
            recordingMsid: String,
            recordingMbid: String,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(
                HttpMethod.Post,
                "metadata/submit_manual_mapping/",
                token,
                body = transport.json("recording_msid" to recordingMsid, "recording_mbid" to recordingMbid),
            ).done()
        override suspend fun manualMapping(
            token: String,
            recordingMsid: String,
        ): ListenBrainzAnswer<ListenBrainzManualMapping> =
            transport.ask(
                HttpMethod.Get,
                "metadata/get_manual_mapping/",
                token,
                query = listOf("recording_msid" to recordingMsid),
            ).read()
        override suspend fun artistMetadata(
            artistMbids: List<String>,
            inc: List<String>?,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzArtistMetadata>> =
            transport.ask(
                HttpMethod.Get,
                "metadata/artist/",
                token,
                query = listOf("artist_mbids" to artistMbids, "inc" to inc?.joinToString(" ")),
            ).read()
    }

    override val social = object : ListenBrainz.Social {
        override suspend fun recommendRecording(
            token: String,
            user: String,
            recordingMbid: String?,
            recordingMsid: String?,
        ): ListenBrainzAnswer<ListenBrainzPostedEvent<ListenBrainzPostedRecommendation>> {
            transport.requireRecording(recordingMbid, recordingMsid)
            return transport.ask(
                HttpMethod.Post,
                "user/${transport.segment(user)}/timeline-event/create/recording",
                token,
                body = transport.json("metadata" to transport.json("recording_mbid" to recordingMbid, "recording_msid" to recordingMsid)),
            ).read()
        }
        override suspend fun postNotification(
            token: String,
            user: String,
            message: String,
        ): ListenBrainzAnswer<ListenBrainzPostedEvent<ListenBrainzPostedNotification>> =
            transport.ask(
                HttpMethod.Post,
                "user/${transport.segment(user)}/timeline-event/create/notification",
                token,
                body = transport.json("metadata" to transport.json("message" to message)),
            ).read()
        override suspend fun postReview(
            token: String,
            user: String,
            entityName: String,
            entityId: String,
            entityType: String,
            text: String,
            language: String,
            rating: Int?,
        ): ListenBrainzAnswer<ListenBrainzPostedEvent<ListenBrainzPostedReview>> =
            transport.ask(
                HttpMethod.Post,
                "user/${transport.segment(user)}/timeline-event/create/review",
                token,
                body = transport.json("metadata" to transport.json("entity_name" to entityName, "entity_id" to entityId, "entity_type" to entityType, "text" to text, "language" to language, "rating" to rating)),
            ).read()
        override suspend fun feed(
            token: String,
            user: String,
            maxTs: Instant?,
            minTs: Instant?,
            count: Int?,
        ): ListenBrainzAnswer<ListenBrainzFeed> =
            transport.ask(
                HttpMethod.Get,
                "user/${transport.segment(user)}/feed/events",
                token,
                query = listOf("max_ts" to maxTs, "min_ts" to minTs, "count" to count),
            ).read("payload")
        override suspend fun feedEvent(
            token: String,
            user: String,
            eventId: Long,
        ): ListenBrainzAnswer<ListenBrainzFeed> =
            transport.ask(HttpMethod.Get, "user/${transport.segment(user)}/feed/events/${transport.segment(eventId)}", token).read("payload")
        override suspend fun followingListens(
            token: String,
            user: String,
            maxTs: Instant?,
            minTs: Instant?,
            count: Int?,
        ): ListenBrainzAnswer<ListenBrainzFeed> =
            transport.ask(
                HttpMethod.Get,
                "user/${transport.segment(user)}/feed/events/listens/following",
                token,
                query = listOf("max_ts" to maxTs, "min_ts" to minTs, "count" to count),
            ).read("payload")
        override suspend fun similarListens(
            token: String,
            user: String,
            maxTs: Instant?,
            minTs: Instant?,
            count: Int?,
        ): ListenBrainzAnswer<ListenBrainzFeed> =
            transport.ask(
                HttpMethod.Get,
                "user/${transport.segment(user)}/feed/events/listens/similar",
                token,
                query = listOf("max_ts" to maxTs, "min_ts" to minTs, "count" to count),
            ).read("payload")
        override suspend fun deleteFeedEvent(
            token: String,
            user: String,
            eventType: String,
            eventId: Long,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(
                HttpMethod.Post,
                "user/${transport.segment(user)}/feed/events/delete",
                token,
                body = transport.json("event_type" to eventType, "id" to eventId),
            ).done()
        override suspend fun hideFeedEvent(
            token: String,
            user: String,
            eventType: String,
            eventId: Long,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(
                HttpMethod.Post,
                "user/${transport.segment(user)}/feed/events/hide",
                token,
                body = transport.json("event_type" to eventType, "event_id" to eventId),
            ).done()
        override suspend fun unhideFeedEvent(
            token: String,
            user: String,
            eventType: String,
            eventId: Long,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(
                HttpMethod.Post,
                "user/${transport.segment(user)}/feed/events/unhide",
                token,
                body = transport.json("event_type" to eventType, "event_id" to eventId),
            ).done()
        override suspend fun recommendTo(
            token: String,
            user: String,
            users: List<String>,
            recordingMbid: String?,
            recordingMsid: String?,
            blurb: String?,
        ): ListenBrainzAnswer<ListenBrainzPostedEvent<ListenBrainzPostedPersonalRecommendation>> {
            transport.requireRecording(recordingMbid, recordingMsid)
            return transport.ask(
                HttpMethod.Post,
                "user/${transport.segment(user)}/timeline-event/create/recommend-personal",
                token,
                body = transport.json("metadata" to transport.json("recording_mbid" to recordingMbid, "recording_msid" to recordingMsid, "users" to users, "blurb_content" to blurb)),
            ).read()
        }
        override suspend fun thank(
            token: String,
            user: String,
            eventType: String,
            eventId: Long,
            blurb: String?,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(
                HttpMethod.Post,
                "user/${transport.segment(user)}/timeline-event/create/thanks",
                token,
                body = transport.json("metadata" to transport.json("original_event_type" to eventType, "original_event_id" to eventId, "blurb_content" to blurb)),
            ).done()
        override suspend fun followers(
            user: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzFollowers> =
            transport.ask(HttpMethod.Get, "user/${transport.segment(user)}/followers", token).read()
        override suspend fun following(
            user: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzFollowing> =
            transport.ask(HttpMethod.Get, "user/${transport.segment(user)}/following", token).read()
        override suspend fun follow(
            token: String,
            user: String,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(HttpMethod.Post, "user/${transport.segment(user)}/follow", token).done()
        override suspend fun unfollow(
            token: String,
            user: String,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(HttpMethod.Post, "user/${transport.segment(user)}/unfollow", token).done()
    }

    override val recommendations = object : ListenBrainz.Recommendations {
        override suspend fun recommendedRecordings(
            user: String,
            count: Int?,
            offset: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzRecommendedRecordings> =
            transport.ask(
                HttpMethod.Get,
                "cf/recommendation/user/${transport.segment(user)}/recording",
                token,
                query = listOf("count" to count, "offset" to offset),
            ).read("payload")
        override suspend fun submitRecommendationFeedback(
            token: String,
            recordingMbid: String,
            rating: String,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(
                HttpMethod.Post,
                "recommendation/feedback/submit",
                token,
                body = transport.json("recording_mbid" to recordingMbid, "rating" to rating),
            ).done()
        override suspend fun deleteRecommendationFeedback(
            token: String,
            recordingMbid: String,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(
                HttpMethod.Post,
                "recommendation/feedback/delete",
                token,
                body = transport.json("recording_mbid" to recordingMbid),
            ).done()
        override suspend fun recommendationFeedback(
            user: String,
            rating: String?,
            count: Int?,
            offset: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzRecommendationFeedback> =
            transport.ask(
                HttpMethod.Get,
                "recommendation/feedback/user/${transport.segment(user)}",
                token,
                query = listOf("rating" to rating, "count" to count, "offset" to offset),
            ).read()
        override suspend fun recommendationFeedbackFor(
            user: String,
            recordingMbids: List<String>,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzRecommendationFeedback> =
            transport.ask(
                HttpMethod.Get,
                "recommendation/feedback/user/${transport.segment(user)}/recordings",
                token,
                query = listOf("mbids" to recordingMbids),
            ).read()
    }

    override val art = object : ListenBrainz.Art {
        override suspend fun coverGrid(
            grid: ListenBrainzCoverGrid,
            token: String?,
        ): ListenBrainzAnswer<String> =
            transport.ask(HttpMethod.Post, "art/grid/", token, body = encoded(grid)).text()
        override suspend fun statsCoverGrid(
            user: String,
            timeRange: String,
            dimension: Int,
            layout: Int,
            imageSize: Int,
            caption: Boolean?,
            skipMissing: Boolean?,
            token: String?,
        ): ListenBrainzAnswer<String> =
            transport.ask(
                HttpMethod.Get,
                "art/grid-stats/${transport.segment(user)}/${transport.segment(timeRange)}/${transport.segment(dimension)}/${transport.segment(layout)}/${transport.segment(imageSize)}",
                token,
                query = listOf("caption" to caption, "skip-missing" to skipMissing),
            ).text()
        override suspend fun artistCoverGrid(
            artistMbid: String,
            dimension: Int,
            layout: Int,
            imageSize: Int,
            caption: Boolean?,
            skipMissing: Boolean?,
            token: String?,
        ): ListenBrainzAnswer<String> =
            transport.ask(
                HttpMethod.Get,
                "art/artist-grid/${transport.segment(artistMbid)}/${transport.segment(dimension)}/${transport.segment(layout)}/${transport.segment(imageSize)}",
                token,
                query = listOf("caption" to caption, "skip-missing" to skipMissing),
            ).text()
        override suspend fun customCover(
            customName: String,
            user: String,
            timeRange: String,
            imageSize: Int,
            token: String?,
        ): ListenBrainzAnswer<String> =
            transport.ask(
                HttpMethod.Get,
                "art/${transport.segment(customName)}/${transport.segment(user)}/${transport.segment(timeRange)}/${transport.segment(imageSize)}",
                token,
            ).text()
        override suspend fun yearInMusicCover(
            year: Int,
            user: String,
            image: String,
            branding: Boolean?,
            showCaption: Boolean?,
            anonymous: Boolean?,
            token: String?,
        ): ListenBrainzAnswer<String> =
            transport.ask(
                HttpMethod.Get,
                "art/year-in-music/${transport.segment(year)}/${transport.segment(user)}",
                token,
                query = listOf("image" to image, "branding" to branding, "show-caption" to showCaption, "anonymous" to anonymous),
            ).text()
        override suspend fun playlistCoverGrid(
            playlistMbid: String,
            dimension: Int,
            layout: Int,
            token: String?,
        ): ListenBrainzAnswer<String> =
            transport.ask(
                HttpMethod.Post,
                "art/playlist/${transport.segment(playlistMbid)}/${transport.segment(dimension)}/${transport.segment(layout)}",
                token,
            ).text()
        override suspend fun playlistOpenGraphImage(
            playlistMbid: String,
            token: String?,
        ): ListenBrainzAnswer<ByteArray> =
            transport.ask(HttpMethod.Get, "art/playlist/${transport.segment(playlistMbid)}/opengraph/", token).bytes()
    }

    override val settings = object : ListenBrainz.Settings {
        override suspend fun setFlair(
            token: String,
            flair: String?,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(
                HttpMethod.Post,
                "settings/flair",
                token,
                body = buildJsonObject { put("flair", JsonPrimitive(flair)) },
            ).done()
        override suspend fun setTimezone(
            token: String,
            zoneName: String,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(
                HttpMethod.Post,
                "settings/timezone",
                token,
                body = transport.json("zonename" to zoneName),
            ).done()
        override suspend fun setTroiPreferences(
            token: String,
            exportToSpotify: Boolean,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(
                HttpMethod.Post,
                "settings/troi",
                token,
                body = transport.json("export_to_spotify" to exportToSpotify),
            ).done()
        override suspend fun setPlayerPreferences(
            token: String,
            preferences: ListenBrainzPlayerPreferences,
        ): ListenBrainzAnswer<Unit> =
            transport.ask(HttpMethod.Post, "settings/brainzplayer", token, body = encoded(preferences)).done()
    }

    override val explore = object : ListenBrainz.Explore {
        override suspend fun userFreshReleases(
            user: String,
            sort: String?,
            past: Boolean?,
            future: Boolean?,
            days: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserFreshReleases> =
            transport.ask(
                HttpMethod.Get,
                "user/${transport.segment(user)}/fresh_releases",
                token,
                query = listOf("sort" to sort, "past" to past, "future" to future, "days" to days),
            ).read("payload")
        override suspend fun freshReleases(
            releaseDate: String?,
            sort: String?,
            past: Boolean?,
            future: Boolean?,
            days: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzFreshReleases> =
            transport.ask(
                HttpMethod.Get,
                "explore/fresh-releases/",
                token,
                query = listOf("release_date" to releaseDate, "sort" to sort, "past" to past, "future" to future, "days" to days),
            ).read("payload")
        override suspend fun releasesByColor(
            color: String,
            count: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzReleasesByColor> =
            transport.ask(
                HttpMethod.Get,
                "explore/color/${transport.segment(color)}",
                token,
                query = listOf("count" to count),
            ).read("payload")
        override suspend fun radioPlaylist(
            prompt: String,
            mode: String,
            token: String,
        ): ListenBrainzAnswer<ListenBrainzRadioPlaylist> =
            transport.ask(
                HttpMethod.Get,
                "explore/lb-radio",
                token,
                query = listOf("prompt" to prompt, "mode" to mode),
            ).read("payload")
        override suspend fun recentDonors(
            count: Int?,
            offset: Int?,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzDonor>> =
            transport.ask(
                HttpMethod.Get,
                "donors/recent",
                token,
                query = listOf("count" to count, "offset" to offset),
            ).read()
        override suspend fun biggestDonors(
            count: Int?,
            offset: Int?,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzDonor>> =
            transport.ask(
                HttpMethod.Get,
                "donors/biggest",
                token,
                query = listOf("count" to count, "offset" to offset),
            ).read()
        override suspend fun donorFlairs(token: String?): ListenBrainzAnswer<Map<String, String?>> =
            transport.ask(HttpMethod.Get, "donors/all-flairs", token).read()
        override suspend fun dumpInfo(
            id: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzDumpInfo> =
            transport.ask(HttpMethod.Get, "status/get-dump-info", token, query = listOf("id" to id)).read()
        override suspend fun serviceStatus(token: String?): ListenBrainzAnswer<ListenBrainzServiceStatus> =
            transport.ask(HttpMethod.Get, "status/service-status", token).read()
        override suspend fun playlistStatus(token: String?): ListenBrainzAnswer<ListenBrainzPlaylistStatus> =
            transport.ask(HttpMethod.Get, "status/playlist-status", token).read()
    }
}

private val REQUEST = Json { explicitNulls = false }

private inline fun <reified T> encoded(value: T): JsonObject =
    REQUEST.encodeToJsonElement(value).jsonObject

@OptIn(ExperimentalScrobbleApi::class)
private fun wrapped(playlist: ListenBrainzPlaylist): JsonObject =
    buildJsonObject { put("playlist", encoded(playlist)) }
