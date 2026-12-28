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

import kotlin.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import me.knighthat.scrobble.ExperimentalScrobbleApi

@OptIn(ExperimentalScrobbleApi::class)
internal class ListenBrainzImpl(private val requests: ListenBrainzClient) : ListenBrainz {

    override val users = object : ListenBrainz.Users {

        override suspend fun submitListens(
            token: String,
            type: ListenBrainzListenType,
            listens: List<ListenBrainzSubmission>,
        ): ListenBrainzAnswer<Unit> =
            requests.submitListens(
                token,
                when (type) {
                    ListenBrainzListenType.PlayingNow -> ListenType.PLAYING_NOW
                    ListenBrainzListenType.Single -> ListenType.SINGLE
                    ListenBrainzListenType.Import -> ListenType.IMPORT
                },
                listens.map {
                    Listen(it.artist, it.track, it.release, it.duration, it.listenedAt)
                },
            ).done()
        override suspend fun validateToken(token: String): ListenBrainzAnswer<ListenBrainzTokenInfo> =
            requests.tokenInfo(token).read()
        override suspend fun searchUsers(
            term: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserSearchResults> =
            requests.searchUsers(term, token).read()
        override suspend fun listens(
            user: String,
            maxTs: Instant?,
            minTs: Instant?,
            count: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzListens> =
            requests.listens(user, maxTs, minTs, count, token).read("payload")
        override suspend fun listenCount(
            user: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzListenCount> =
            requests.listenCount(user, token).read("payload")
        override suspend fun playingNow(
            user: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzListens> =
            requests.playingNow(user, token).read("payload")
        override suspend fun clearPlayingNow(
            token: String,
            client: String?,
        ): ListenBrainzAnswer<Unit> =
            requests.clearPlayingNow(token, client).done()
        override suspend fun similarUsers(
            user: String,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzSimilarUser>> =
            requests.similarUsers(user, token).read("payload")
        override suspend fun similarity(
            user: String,
            other: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSimilarUser> =
            requests.similarity(user, other, token).read("payload")
        override suspend fun deleteListen(
            token: String,
            listenedAt: Instant,
            recordingMsid: String,
        ): ListenBrainzAnswer<Unit> =
            requests.deleteListen(token, listenedAt, recordingMsid).done()
        override suspend fun userPlaylistRecommendations(
            user: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPlaylists> =
            requests.userPlaylistRecommendations(user, token).read()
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
            requests.searchUserPlaylists(user, query, count, offset, tags, includeGlobal, type, token).read()
        override suspend fun userPlaylistTags(
            user: String,
            collaborator: Boolean?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserPlaylistTags> =
            requests.userPlaylistTags(user, collaborator, token).read()
        override suspend fun userServices(
            user: String,
            token: String,
        ): ListenBrainzAnswer<ListenBrainzUserServices> =
            requests.userServices(user, token).read()
        override suspend fun radioByTags(
            tags: List<String>,
            operator: String?,
            popBegin: Int,
            popEnd: Int,
            count: Int?,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzTagRadioRecording>> =
            requests.radioByTags(tags, operator, popBegin, popEnd, count, token).read()
        override suspend fun radioByArtist(
            artistMbid: String,
            mode: String,
            maxSimilarArtists: Int,
            maxRecordingsPerArtist: Int,
            popBegin: Int,
            popEnd: Int,
            token: String?,
        ): ListenBrainzAnswer<Map<String, List<ListenBrainzArtistRadioRecording>>> =
            requests.radioByArtist(artistMbid, mode, maxSimilarArtists, maxRecordingsPerArtist, popBegin, popEnd, token).read()
        override suspend fun latestImport(
            user: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzLatestImport> =
            requests.latestImport(user, token).read()
        override suspend fun setLatestImport(
            token: String,
            newest: Instant,
        ): ListenBrainzAnswer<Unit> =
            requests.setLatestImport(token, newest).done()
    }

    override val exports = object : ListenBrainz.Exports {
        override suspend fun createExport(
            token: String,
            startTime: Instant?,
            endTime: Instant?,
        ): ListenBrainzAnswer<ListenBrainzExport> =
            requests.createExport(token, startTime, endTime).read()
        override suspend fun exports(token: String): ListenBrainzAnswer<List<ListenBrainzExport>> =
            requests.exports(token).read()
        override suspend fun export(
            token: String,
            exportId: Long,
        ): ListenBrainzAnswer<ListenBrainzExport> =
            requests.export(token, exportId).read()
        override suspend fun downloadExport(
            token: String,
            exportId: Long,
        ): ListenBrainzAnswer<ByteArray> =
            requests.downloadExport(token, exportId).bytes()
        override suspend fun deleteExport(
            token: String,
            exportId: Long,
        ): ListenBrainzAnswer<ListenBrainzDeletedExport> =
            requests.deleteExport(token, exportId).read()
    }

    override val playlists = object : ListenBrainz.Playlists {
        override suspend fun userPlaylists(
            user: String,
            count: Int?,
            offset: Int?,
            tags: List<String>?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPlaylists> =
            requests.userPlaylists(user, count, offset, tags, token).read()
        override suspend fun playlistsCreatedFor(
            user: String,
            count: Int?,
            offset: Int?,
            tags: List<String>?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPlaylists> =
            requests.playlistsCreatedFor(user, count, offset, tags, token).read()
        override suspend fun collaboratorPlaylists(
            user: String,
            count: Int?,
            offset: Int?,
            tags: List<String>?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPlaylists> =
            requests.collaboratorPlaylists(user, count, offset, tags, token).read()
        override suspend fun createPlaylist(
            token: String,
            playlist: ListenBrainzPlaylist,
        ): ListenBrainzAnswer<ListenBrainzCreatedPlaylist> =
            requests.createPlaylist(token, wrapped(playlist)).read()
        override suspend fun searchPlaylists(
            query: String,
            count: Int?,
            offset: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPlaylists> =
            requests.searchPlaylists(query, count, offset, token).read()
        override suspend fun editPlaylist(
            token: String,
            playlistMbid: String,
            playlist: ListenBrainzPlaylist,
        ): ListenBrainzAnswer<Unit> =
            requests.editPlaylist(token, playlistMbid, wrapped(playlist)).done()
        override suspend fun playlist(
            playlistMbid: String,
            fetchMetadata: Boolean?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPlaylistEntry> =
            requests.playlist(playlistMbid, fetchMetadata, token).read()
        override suspend fun playlistXspf(
            playlistMbid: String,
            fetchMetadata: Boolean?,
            token: String?,
        ): ListenBrainzAnswer<String> =
            requests.playlistXspf(playlistMbid, fetchMetadata, token).text()
        override suspend fun addPlaylistItems(
            token: String,
            playlistMbid: String,
            playlist: ListenBrainzPlaylist,
        ): ListenBrainzAnswer<Unit> =
            requests.addPlaylistItems(token, playlistMbid, wrapped(playlist)).done()
        override suspend fun insertPlaylistItems(
            token: String,
            playlistMbid: String,
            offset: Int,
            playlist: ListenBrainzPlaylist,
        ): ListenBrainzAnswer<Unit> =
            requests.insertPlaylistItems(token, playlistMbid, offset, wrapped(playlist)).done()
        override suspend fun movePlaylistItems(
            token: String,
            playlistMbid: String,
            recordingMbid: String,
            from: Int,
            to: Int,
            count: Int,
        ): ListenBrainzAnswer<Unit> =
            requests.movePlaylistItems(token, playlistMbid, recordingMbid, from, to, count).done()
        override suspend fun deletePlaylistItems(
            token: String,
            playlistMbid: String,
            index: Int,
            count: Int,
        ): ListenBrainzAnswer<Unit> =
            requests.deletePlaylistItems(token, playlistMbid, index, count).done()
        override suspend fun deletePlaylist(
            token: String,
            playlistMbid: String,
        ): ListenBrainzAnswer<Unit> =
            requests.deletePlaylist(token, playlistMbid).done()
        override suspend fun copyPlaylist(
            token: String,
            playlistMbid: String,
        ): ListenBrainzAnswer<ListenBrainzCreatedPlaylist> =
            requests.copyPlaylist(token, playlistMbid).read()
        override suspend fun addPlaylistTags(
            token: String,
            playlistMbid: String,
            tags: List<String>,
        ): ListenBrainzAnswer<Unit> =
            requests.addPlaylistTags(token, playlistMbid, tags).done()
        override suspend fun removePlaylistTag(
            token: String,
            playlistMbid: String,
            tag: String,
        ): ListenBrainzAnswer<Unit> =
            requests.removePlaylistTag(token, playlistMbid, tag).done()
        override suspend fun exportPlaylist(
            token: String,
            playlistMbid: String,
            service: String,
            isPublic: Boolean?,
        ): ListenBrainzAnswer<ListenBrainzExportedPlaylist> =
            requests.exportPlaylist(token, playlistMbid, service, isPublic).read()
        override suspend fun servicePlaylists(
            token: String,
            service: String,
        ): ListenBrainzAnswer<List<ListenBrainzServicePlaylist>> =
            requests.servicePlaylists(token, service).read()
        override suspend fun musicBrainzCollections(
            token: String,
        ): ListenBrainzAnswer<List<ListenBrainzMusicBrainzCollection>> =
            requests.musicBrainzCollections(token).read()
        override suspend fun spotifyTracks(
            token: String,
            playlistId: String,
        ): ListenBrainzAnswer<ListenBrainzPlaylistEntry> =
            requests.spotifyTracks(token, playlistId).read()
        override suspend fun appleMusicTracks(
            token: String,
            playlistId: String,
        ): ListenBrainzAnswer<ListenBrainzPlaylistEntry> =
            requests.appleMusicTracks(token, playlistId).read()
        override suspend fun soundCloudTracks(
            token: String,
            playlistId: String,
        ): ListenBrainzAnswer<ListenBrainzPlaylistEntry> =
            requests.soundCloudTracks(token, playlistId).read()
        override suspend fun exportJspf(
            token: String,
            service: String,
            playlist: ListenBrainzPlaylist,
            isPublic: Boolean?,
        ): ListenBrainzAnswer<ListenBrainzExportedPlaylist> =
            requests.exportJspf(token, service, encoded(playlist), isPublic).read()
    }

    override val feedback = object : ListenBrainz.Feedback {
        override suspend fun submitFeedback(
            token: String,
            score: Int,
            recordingMbid: String?,
            recordingMsid: String?,
        ): ListenBrainzAnswer<Unit> =
            requests.submitFeedback(token, score, recordingMbid, recordingMsid).done()
        override suspend fun userFeedback(
            user: String,
            score: Int?,
            count: Int?,
            offset: Int?,
            metadata: Boolean?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzFeedbackList> =
            requests.userFeedback(user, score, count, offset, metadata, token).read()
        override suspend fun recordingFeedbackByMbid(
            recordingMbid: String,
            score: Int?,
            count: Int?,
            offset: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzRecordingFeedbackList> =
            requests.recordingFeedbackByMbid(recordingMbid, score, count, offset, token).read()
        override suspend fun recordingFeedbackByMsid(
            recordingMsid: String,
            score: Int?,
            count: Int?,
            offset: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzRecordingFeedbackList> =
            requests.recordingFeedbackByMsid(recordingMsid, score, count, offset, token).read()
        override suspend fun feedbackForRecordings(
            user: String,
            recordingMbids: List<String>?,
            recordingMsids: List<String>?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzRecordingFeedbackList> =
            requests.feedbackForRecordings(user, recordingMbids, recordingMsids, token).read()
        override suspend fun feedbackForFewRecordings(
            user: String,
            recordingMbids: List<String>?,
            recordingMsids: List<String>?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzRecordingFeedbackList> =
            requests.feedbackForFewRecordings(user, recordingMbids, recordingMsids, token).read()
        override suspend fun importFeedback(
            token: String,
            service: String,
            userName: String?,
        ): ListenBrainzAnswer<ListenBrainzFeedbackImport> =
            requests.importFeedback(token, service, userName).read()
        override suspend fun pin(
            token: String,
            recordingMbid: String?,
            recordingMsid: String?,
            blurb: String?,
            pinnedUntil: Instant?,
        ): ListenBrainzAnswer<ListenBrainzPin> =
            requests.pin(token, recordingMbid, recordingMsid, blurb, pinnedUntil).read()
        override suspend fun unpin(token: String): ListenBrainzAnswer<Unit> =
            requests.unpin(token).done()
        override suspend fun deletePin(
            token: String,
            rowId: Long,
        ): ListenBrainzAnswer<Unit> =
            requests.deletePin(token, rowId).done()
        override suspend fun pinById(
            rowId: Long,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPin> =
            requests.pinById(rowId, token).read()
        override suspend fun userPins(
            user: String,
            count: Int?,
            offset: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPins> =
            requests.userPins(user, count, offset, token).read()
        override suspend fun followingPins(
            user: String,
            count: Int?,
            offset: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPins> =
            requests.followingPins(user, count, offset, token).read()
        override suspend fun currentPin(
            user: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzPin> =
            requests.currentPin(user, token).read()
        override suspend fun updatePin(
            token: String,
            rowId: Long,
            blurb: String,
        ): ListenBrainzAnswer<Unit> =
            requests.updatePin(token, rowId, blurb).done()
    }

    override val statistics = object : ListenBrainz.Statistics {
        override suspend fun userTopArtists(
            user: String,
            count: Int?,
            offset: Int?,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzTopArtists> =
            requests.userTopArtists(user, count, offset, range, token).read("payload")
        override suspend fun userTopReleases(
            user: String,
            count: Int?,
            offset: Int?,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzTopReleases> =
            requests.userTopReleases(user, count, offset, range, token).read("payload")
        override suspend fun userTopReleaseGroups(
            user: String,
            count: Int?,
            offset: Int?,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzTopReleaseGroups> =
            requests.userTopReleaseGroups(user, count, offset, range, token).read("payload")
        override suspend fun userTopRecordings(
            user: String,
            count: Int?,
            offset: Int?,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzTopRecordings> =
            requests.userTopRecordings(user, count, offset, range, token).read("payload")
        override suspend fun userListeningActivity(
            user: String,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserListeningActivity> =
            requests.userListeningActivity(user, range, token).read("payload")
        override suspend fun userArtistActivity(
            user: String,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserArtistActivity> =
            requests.userArtistActivity(user, range, token).read("payload")
        override suspend fun userEraActivity(
            user: String,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserEraActivity> =
            requests.userEraActivity(user, range, token).read("payload")
        override suspend fun userGenreActivity(
            user: String,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserGenreActivity> =
            requests.userGenreActivity(user, range, token).read("payload")
        override suspend fun userArtistEvolution(
            user: String,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserArtistEvolution> =
            requests.userArtistEvolution(user, range, token).read("payload")
        override suspend fun userDailyActivity(
            user: String,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserDailyActivity> =
            requests.userDailyActivity(user, range, token).read("payload")
        override suspend fun userArtistMap(
            user: String,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzUserArtistMap> =
            requests.userArtistMap(user, range, token).read("payload")
        override suspend fun artistListeners(
            artistMbid: String,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzArtistListeners> =
            requests.artistListeners(artistMbid, range, token).read("payload")
        override suspend fun releaseGroupListeners(
            releaseGroupMbid: String,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzReleaseGroupListeners> =
            requests.releaseGroupListeners(releaseGroupMbid, range, token).read("payload")
        override suspend fun topArtists(
            count: Int?,
            offset: Int?,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSitewideTopArtists> =
            requests.topArtists(count, offset, range, token).read("payload")
        override suspend fun topReleases(
            count: Int?,
            offset: Int?,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSitewideTopReleases> =
            requests.topReleases(count, offset, range, token).read("payload")
        override suspend fun topReleaseGroups(
            count: Int?,
            offset: Int?,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSitewideTopReleaseGroups> =
            requests.topReleaseGroups(count, offset, range, token).read("payload")
        override suspend fun topRecordings(
            count: Int?,
            offset: Int?,
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSitewideTopRecordings> =
            requests.topRecordings(count, offset, range, token).read("payload")
        override suspend fun listeningActivity(
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSitewideListeningActivity> =
            requests.listeningActivity(range, token).read("payload")
        override suspend fun artistActivity(
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSitewideArtistActivity> =
            requests.artistActivity(range, token).read("payload")
        override suspend fun eraActivity(
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSitewideEraActivity> =
            requests.eraActivity(range, token).read("payload")
        override suspend fun artistEvolution(
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSitewideArtistEvolution> =
            requests.artistEvolution(range, token).read("payload")
        override suspend fun artistMap(
            range: String?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzSitewideArtistMap> =
            requests.artistMap(range, token).read("payload")
        override suspend fun yearInMusicOf(
            user: String,
            year: Int,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzYearInMusic> =
            requests.yearInMusicOf(user, year, token).read("payload")
        override suspend fun yearInMusic(
            user: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzYearInMusic> =
            requests.yearInMusic(user, token).read("payload")
        override suspend fun legacyYearInMusic(
            user: String,
            year: Int,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzYearInMusic> =
            requests.legacyYearInMusic(user, year, token).read("payload")
    }

    override val metadata = object : ListenBrainz.Metadata {
        override suspend fun topRecordingsOfArtist(
            artistMbid: String,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzPopularRecording>> =
            requests.topRecordingsOfArtist(artistMbid, token).read()
        override suspend fun topReleaseGroupsOfArtist(
            artistMbid: String,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzPopularReleaseGroup>> =
            requests.topReleaseGroupsOfArtist(artistMbid, token).read()
        override suspend fun recordingPopularity(
            recordingMbids: List<String>,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzRecordingPopularity>> =
            requests.recordingPopularity(recordingMbids, token).read()
        override suspend fun artistPopularity(
            artistMbids: List<String>,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzArtistPopularity>> =
            requests.artistPopularity(artistMbids, token).read()
        override suspend fun releasePopularity(
            releaseMbids: List<String>,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzReleasePopularity>> =
            requests.releasePopularity(releaseMbids, token).read()
        override suspend fun releaseGroupPopularity(
            releaseGroupMbids: List<String>,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzReleaseGroupPopularity>> =
            requests.releaseGroupPopularity(releaseGroupMbids, token).read()
        override suspend fun recordingMetadata(
            recordingMbids: List<String>,
            inc: List<String>?,
            token: String?,
        ): ListenBrainzAnswer<Map<String, ListenBrainzRecordingMetadata>> =
            requests.recordingMetadata(recordingMbids, inc, token).read()
        override suspend fun manyRecordingMetadata(
            recordingMbids: List<String>,
            inc: List<String>?,
            token: String?,
        ): ListenBrainzAnswer<Map<String, ListenBrainzRecordingMetadata>> =
            requests.manyRecordingMetadata(recordingMbids, inc, token).read()
        override suspend fun releaseGroupMetadata(
            releaseGroupMbids: List<String>,
            inc: List<String>?,
            token: String?,
        ): ListenBrainzAnswer<Map<String, ListenBrainzReleaseGroupMetadata>> =
            requests.releaseGroupMetadata(releaseGroupMbids, inc, token).read()
        override suspend fun lookup(
            token: String,
            artist: String,
            recording: String,
            release: String?,
            metadata: Boolean?,
            inc: List<String>?,
        ): ListenBrainzAnswer<ListenBrainzLookupResult> =
            requests.lookup(token, artist, recording, release, metadata, inc).read()
        override suspend fun lookupMany(
            token: String,
            recordings: List<ListenBrainzLookup>,
        ): ListenBrainzAnswer<List<ListenBrainzLookupResult>> =
            requests.lookupMany(token, recordings).read()
        override suspend fun submitManualMapping(
            token: String,
            recordingMsid: String,
            recordingMbid: String,
        ): ListenBrainzAnswer<Unit> =
            requests.submitManualMapping(token, recordingMsid, recordingMbid).done()
        override suspend fun manualMapping(
            token: String,
            recordingMsid: String,
        ): ListenBrainzAnswer<ListenBrainzManualMapping> =
            requests.manualMapping(token, recordingMsid).read()
        override suspend fun artistMetadata(
            artistMbids: List<String>,
            inc: List<String>?,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzArtistMetadata>> =
            requests.artistMetadata(artistMbids, inc, token).read()
    }

    override val social = object : ListenBrainz.Social {
        override suspend fun recommendRecording(
            token: String,
            user: String,
            recordingMbid: String?,
            recordingMsid: String?,
        ): ListenBrainzAnswer<ListenBrainzPostedEvent<ListenBrainzPostedRecommendation>> =
            requests.recommendRecording(token, user, recordingMbid, recordingMsid).read()
        override suspend fun postNotification(
            token: String,
            user: String,
            message: String,
        ): ListenBrainzAnswer<ListenBrainzPostedEvent<ListenBrainzPostedNotification>> =
            requests.postNotification(token, user, message).read()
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
            requests.postReview(token, user, entityName, entityId, entityType, text, language, rating).read()
        override suspend fun feed(
            token: String,
            user: String,
            maxTs: Instant?,
            minTs: Instant?,
            count: Int?,
        ): ListenBrainzAnswer<ListenBrainzFeed> =
            requests.feed(token, user, maxTs, minTs, count).read("payload")
        override suspend fun feedEvent(
            token: String,
            user: String,
            eventId: Long,
        ): ListenBrainzAnswer<ListenBrainzFeed> =
            requests.feedEvent(token, user, eventId).read("payload")
        override suspend fun followingListens(
            token: String,
            user: String,
            maxTs: Instant?,
            minTs: Instant?,
            count: Int?,
        ): ListenBrainzAnswer<ListenBrainzFeed> =
            requests.followingListens(token, user, maxTs, minTs, count).read("payload")
        override suspend fun similarListens(
            token: String,
            user: String,
            maxTs: Instant?,
            minTs: Instant?,
            count: Int?,
        ): ListenBrainzAnswer<ListenBrainzFeed> =
            requests.similarListens(token, user, maxTs, minTs, count).read("payload")
        override suspend fun deleteFeedEvent(
            token: String,
            user: String,
            eventType: String,
            eventId: Long,
        ): ListenBrainzAnswer<Unit> =
            requests.deleteFeedEvent(token, user, eventType, eventId).done()
        override suspend fun hideFeedEvent(
            token: String,
            user: String,
            eventType: String,
            eventId: Long,
        ): ListenBrainzAnswer<Unit> =
            requests.hideFeedEvent(token, user, eventType, eventId).done()
        override suspend fun unhideFeedEvent(
            token: String,
            user: String,
            eventType: String,
            eventId: Long,
        ): ListenBrainzAnswer<Unit> =
            requests.unhideFeedEvent(token, user, eventType, eventId).done()
        override suspend fun recommendTo(
            token: String,
            user: String,
            users: List<String>,
            recordingMbid: String?,
            recordingMsid: String?,
            blurb: String?,
        ): ListenBrainzAnswer<ListenBrainzPostedEvent<ListenBrainzPostedPersonalRecommendation>> =
            requests.recommendTo(token, user, users, recordingMbid, recordingMsid, blurb).read()
        override suspend fun thank(
            token: String,
            user: String,
            eventType: String,
            eventId: Long,
            blurb: String?,
        ): ListenBrainzAnswer<Unit> =
            requests.thank(token, user, eventType, eventId, blurb).done()
        override suspend fun followers(
            user: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzFollowers> =
            requests.followers(user, token).read()
        override suspend fun following(
            user: String,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzFollowing> =
            requests.following(user, token).read()
        override suspend fun follow(
            token: String,
            user: String,
        ): ListenBrainzAnswer<Unit> =
            requests.follow(token, user).done()
        override suspend fun unfollow(
            token: String,
            user: String,
        ): ListenBrainzAnswer<Unit> =
            requests.unfollow(token, user).done()
    }

    override val recommendations = object : ListenBrainz.Recommendations {
        override suspend fun recommendedRecordings(
            user: String,
            count: Int?,
            offset: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzRecommendedRecordings> =
            requests.recommendedRecordings(user, count, offset, token).read("payload")
        override suspend fun submitRecommendationFeedback(
            token: String,
            recordingMbid: String,
            rating: String,
        ): ListenBrainzAnswer<Unit> =
            requests.submitRecommendationFeedback(token, recordingMbid, rating).done()
        override suspend fun deleteRecommendationFeedback(
            token: String,
            recordingMbid: String,
        ): ListenBrainzAnswer<Unit> =
            requests.deleteRecommendationFeedback(token, recordingMbid).done()
        override suspend fun recommendationFeedback(
            user: String,
            rating: String?,
            count: Int?,
            offset: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzRecommendationFeedback> =
            requests.recommendationFeedback(user, rating, count, offset, token).read()
        override suspend fun recommendationFeedbackFor(
            user: String,
            recordingMbids: List<String>,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzRecommendationFeedback> =
            requests.recommendationFeedbackFor(user, recordingMbids, token).read()
    }

    override val art = object : ListenBrainz.Art {
        override suspend fun coverGrid(
            grid: ListenBrainzCoverGrid,
            token: String?,
        ): ListenBrainzAnswer<String> =
            requests.coverGrid(encoded(grid), token).text()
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
            requests.statsCoverGrid(user, timeRange, dimension, layout, imageSize, caption, skipMissing, token).text()
        override suspend fun artistCoverGrid(
            artistMbid: String,
            dimension: Int,
            layout: Int,
            imageSize: Int,
            caption: Boolean?,
            skipMissing: Boolean?,
            token: String?,
        ): ListenBrainzAnswer<String> =
            requests.artistCoverGrid(artistMbid, dimension, layout, imageSize, caption, skipMissing, token).text()
        override suspend fun customCover(
            customName: String,
            user: String,
            timeRange: String,
            imageSize: Int,
            token: String?,
        ): ListenBrainzAnswer<String> =
            requests.customCover(customName, user, timeRange, imageSize, token).text()
        override suspend fun yearInMusicCover(
            year: Int,
            user: String,
            image: String,
            branding: Boolean?,
            showCaption: Boolean?,
            anonymous: Boolean?,
            token: String?,
        ): ListenBrainzAnswer<String> =
            requests.yearInMusicCover(year, user, image, branding, showCaption, anonymous, token).text()
        override suspend fun playlistCoverGrid(
            playlistMbid: String,
            dimension: Int,
            layout: Int,
            token: String?,
        ): ListenBrainzAnswer<String> =
            requests.playlistCoverGrid(playlistMbid, dimension, layout, token).text()
        override suspend fun playlistOpenGraphImage(
            playlistMbid: String,
            token: String?,
        ): ListenBrainzAnswer<ByteArray> =
            requests.playlistOpenGraphImage(playlistMbid, token).bytes()
    }

    override val settings = object : ListenBrainz.Settings {
        override suspend fun setFlair(
            token: String,
            flair: String?,
        ): ListenBrainzAnswer<Unit> =
            requests.setFlair(token, flair).done()
        override suspend fun setTimezone(
            token: String,
            zoneName: String,
        ): ListenBrainzAnswer<Unit> =
            requests.setTimezone(token, zoneName).done()
        override suspend fun setTroiPreferences(
            token: String,
            exportToSpotify: Boolean,
        ): ListenBrainzAnswer<Unit> =
            requests.setTroiPreferences(token, exportToSpotify).done()
        override suspend fun setPlayerPreferences(
            token: String,
            preferences: ListenBrainzPlayerPreferences,
        ): ListenBrainzAnswer<Unit> =
            requests.setPlayerPreferences(token, encoded(preferences)).done()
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
            requests.userFreshReleases(user, sort, past, future, days, token).read("payload")
        override suspend fun freshReleases(
            releaseDate: String?,
            sort: String?,
            past: Boolean?,
            future: Boolean?,
            days: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzFreshReleases> =
            requests.freshReleases(releaseDate, sort, past, future, days, token).read("payload")
        override suspend fun releasesByColor(
            color: String,
            count: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzReleasesByColor> =
            requests.releasesByColor(color, count, token).read("payload")
        override suspend fun radioPlaylist(
            prompt: String,
            mode: String,
            token: String,
        ): ListenBrainzAnswer<ListenBrainzRadioPlaylist> =
            requests.radioPlaylist(prompt, mode, token).read("payload")
        override suspend fun recentDonors(
            count: Int?,
            offset: Int?,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzDonor>> =
            requests.recentDonors(count, offset, token).read()
        override suspend fun biggestDonors(
            count: Int?,
            offset: Int?,
            token: String?,
        ): ListenBrainzAnswer<List<ListenBrainzDonor>> =
            requests.biggestDonors(count, offset, token).read()
        override suspend fun donorFlairs(token: String?): ListenBrainzAnswer<Map<String, String?>> =
            requests.donorFlairs(token).read()
        override suspend fun dumpInfo(
            id: Int?,
            token: String?,
        ): ListenBrainzAnswer<ListenBrainzDumpInfo> =
            requests.dumpInfo(id, token).read()
        override suspend fun serviceStatus(token: String?): ListenBrainzAnswer<ListenBrainzServiceStatus> =
            requests.serviceStatus(token).read()
        override suspend fun playlistStatus(token: String?): ListenBrainzAnswer<ListenBrainzPlaylistStatus> =
            requests.playlistStatus(token).read()
    }
}

private val REQUEST = Json { explicitNulls = false }

private inline fun <reified T> encoded(value: T): JsonObject =
    REQUEST.encodeToJsonElement(value).jsonObject

@OptIn(ExperimentalScrobbleApi::class)
private fun wrapped(playlist: ListenBrainzPlaylist): JsonObject =
    buildJsonObject { put("playlist", encoded(playlist)) }
