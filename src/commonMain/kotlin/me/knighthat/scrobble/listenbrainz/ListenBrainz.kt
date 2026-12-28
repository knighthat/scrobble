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

import me.knighthat.scrobble.Scrobbler
import kotlin.time.Instant
import me.knighthat.scrobble.ExperimentalScrobbleApi

/**
 * ListenBrainz's API, grouped as its documentation groups it. A `token` that may be left out
 * only changes what can be seen. Sending
 * listens is better left to [Scrobbler.scrobble], which keeps what couldn't be sent.
 */
@ExperimentalScrobbleApi
interface ListenBrainz : Scrobbler {

    val users: Users
    val exports: Exports
    val playlists: Playlists
    val feedback: Feedback
    val statistics: Statistics
    val metadata: Metadata
    val social: Social
    val recommendations: Recommendations
    val art: Art
    val settings: Settings
    val explore: Explore

    interface Users {

        /**
         * Sends [listens]: one unless [type] is [ListenBrainzListenType.Import], which takes up
         * to 1000. Unlike [Scrobbler.scrobble], nothing is kept.
         */
        suspend fun submitListens(
            token: String,
            type: ListenBrainzListenType,
            listens: List<ListenBrainzSubmission>,
        ): ListenBrainzAnswer<Unit>

        /** Whether [token] is a user's, and whose. */
        suspend fun validateToken(token: String): ListenBrainzAnswer<ListenBrainzTokenInfo>

        suspend fun searchUsers(
            term: String,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzUserSearchResults>

        suspend fun listens(
            user: String,
            maxTs: Instant? = null,
            minTs: Instant? = null,
            count: Int? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzListens>

        suspend fun listenCount(
            user: String,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzListenCount>

        suspend fun playingNow(
            user: String,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzListens>

        suspend fun clearPlayingNow(
            token: String,
            client: String? = null,
        ): ListenBrainzAnswer<Unit>

        suspend fun similarUsers(
            user: String,
            token: String? = null,
        ): ListenBrainzAnswer<List<ListenBrainzSimilarUser>>

        suspend fun similarity(
            user: String,
            other: String,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzSimilarUser>

        /** It happens later, usually after the hour. */
        suspend fun deleteListen(
            token: String,
            listenedAt: Instant,
            recordingMsid: String,
        ): ListenBrainzAnswer<Unit>

        suspend fun userPlaylistRecommendations(
            user: String,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzPlaylists>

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
        ): ListenBrainzAnswer<ListenBrainzPlaylists>

        suspend fun userPlaylistTags(
            user: String,
            collaborator: Boolean? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzUserPlaylistTags>

        suspend fun userServices(user: String, token: String): ListenBrainzAnswer<ListenBrainzUserServices>

        /** @param operator "AND" or "OR", needed with more than one tag */
        suspend fun radioByTags(
            tags: List<String>,
            operator: String? = null,
            popBegin: Int = 0,
            popEnd: Int = 100,
            count: Int? = null,
            token: String? = null,
        ): ListenBrainzAnswer<List<ListenBrainzTagRadioRecording>>

        /** @param mode "easy", "medium" or "hard" */
        suspend fun radioByArtist(
            artistMbid: String,
            mode: String,
            maxSimilarArtists: Int,
            maxRecordingsPerArtist: Int,
            popBegin: Int,
            popEnd: Int,
            token: String? = null,
        ): ListenBrainzAnswer<Map<String, List<ListenBrainzArtistRadioRecording>>>

        suspend fun latestImport(
            user: String,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzLatestImport>

        suspend fun setLatestImport(
            token: String,
            newest: Instant,
        ): ListenBrainzAnswer<Unit>
    }

    interface Exports {

        suspend fun createExport(
            token: String,
            startTime: Instant? = null,
            endTime: Instant? = null,
        ): ListenBrainzAnswer<ListenBrainzExport>

        suspend fun exports(token: String): ListenBrainzAnswer<List<ListenBrainzExport>>

        suspend fun export(token: String, exportId: Long): ListenBrainzAnswer<ListenBrainzExport>

        /** A ZIP archive. */
        suspend fun downloadExport(
            token: String,
            exportId: Long,
        ): ListenBrainzAnswer<ByteArray>

        suspend fun deleteExport(
            token: String,
            exportId: Long,
        ): ListenBrainzAnswer<ListenBrainzDeletedExport>
    }

    interface Playlists {

        /** With the [token] of [user], their private ones too. */
        suspend fun userPlaylists(
            user: String,
            count: Int? = null,
            offset: Int? = null,
            tags: List<String>? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzPlaylists>

        suspend fun playlistsCreatedFor(
            user: String,
            count: Int? = null,
            offset: Int? = null,
            tags: List<String>? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzPlaylists>

        suspend fun collaboratorPlaylists(
            user: String,
            count: Int? = null,
            offset: Int? = null,
            tags: List<String>? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzPlaylists>

        suspend fun createPlaylist(
            token: String,
            playlist: ListenBrainzPlaylist,
        ): ListenBrainzAnswer<ListenBrainzCreatedPlaylist>

        /** @param query 3 characters at least */
        suspend fun searchPlaylists(
            query: String,
            count: Int? = null,
            offset: Int? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzPlaylists>

        /** Every field is overwritten. */
        suspend fun editPlaylist(
            token: String,
            playlistMbid: String,
            playlist: ListenBrainzPlaylist,
        ): ListenBrainzAnswer<Unit>

        suspend fun playlist(
            playlistMbid: String,
            fetchMetadata: Boolean? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzPlaylistEntry>

        suspend fun playlistXspf(
            playlistMbid: String,
            fetchMetadata: Boolean? = null,
            token: String? = null,
        ): ListenBrainzAnswer<String>

        suspend fun addPlaylistItems(
            token: String,
            playlistMbid: String,
            playlist: ListenBrainzPlaylist,
        ): ListenBrainzAnswer<Unit>

        suspend fun insertPlaylistItems(
            token: String,
            playlistMbid: String,
            offset: Int,
            playlist: ListenBrainzPlaylist,
        ): ListenBrainzAnswer<Unit>

        suspend fun movePlaylistItems(
            token: String,
            playlistMbid: String,
            recordingMbid: String,
            from: Int,
            to: Int,
            count: Int,
        ): ListenBrainzAnswer<Unit>

        suspend fun deletePlaylistItems(
            token: String,
            playlistMbid: String,
            index: Int,
            count: Int,
        ): ListenBrainzAnswer<Unit>

        suspend fun deletePlaylist(
            token: String,
            playlistMbid: String,
        ): ListenBrainzAnswer<Unit>

        suspend fun copyPlaylist(
            token: String,
            playlistMbid: String,
        ): ListenBrainzAnswer<ListenBrainzCreatedPlaylist>

        suspend fun addPlaylistTags(
            token: String,
            playlistMbid: String,
            tags: List<String>,
        ): ListenBrainzAnswer<Unit>

        suspend fun removePlaylistTag(
            token: String,
            playlistMbid: String,
            tag: String,
        ): ListenBrainzAnswer<Unit>

        /** @param service "spotify", "apple_music" or "soundcloud" */
        suspend fun exportPlaylist(
            token: String,
            playlistMbid: String,
            service: String,
            isPublic: Boolean? = null,
        ): ListenBrainzAnswer<ListenBrainzExportedPlaylist>

        suspend fun servicePlaylists(
            token: String,
            service: String,
        ): ListenBrainzAnswer<List<ListenBrainzServicePlaylist>>

        suspend fun musicBrainzCollections(token: String): ListenBrainzAnswer<List<ListenBrainzMusicBrainzCollection>>

        suspend fun spotifyTracks(
            token: String,
            playlistId: String,
        ): ListenBrainzAnswer<ListenBrainzPlaylistEntry>

        suspend fun appleMusicTracks(
            token: String,
            playlistId: String,
        ): ListenBrainzAnswer<ListenBrainzPlaylistEntry>

        suspend fun soundCloudTracks(
            token: String,
            playlistId: String,
        ): ListenBrainzAnswer<ListenBrainzPlaylistEntry>

        suspend fun exportJspf(
            token: String,
            service: String,
            playlist: ListenBrainzPlaylist,
            isPublic: Boolean? = null,
        ): ListenBrainzAnswer<ListenBrainzExportedPlaylist>
    }

    interface Feedback {

        /** @param score 1 loves, -1 hates, 0 takes it back */
        suspend fun submitFeedback(
            token: String,
            score: Int,
            recordingMbid: String? = null,
            recordingMsid: String? = null,
        ): ListenBrainzAnswer<Unit>

        suspend fun userFeedback(
            user: String,
            score: Int? = null,
            count: Int? = null,
            offset: Int? = null,
            metadata: Boolean? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzFeedbackList>

        suspend fun recordingFeedbackByMbid(
            recordingMbid: String,
            score: Int? = null,
            count: Int? = null,
            offset: Int? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzRecordingFeedbackList>

        suspend fun recordingFeedbackByMsid(
            recordingMsid: String,
            score: Int? = null,
            count: Int? = null,
            offset: Int? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzRecordingFeedbackList>

        /** For more than fit in [feedbackForFewRecordings]'s address. */
        suspend fun feedbackForRecordings(
            user: String,
            recordingMbids: List<String>? = null,
            recordingMsids: List<String>? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzRecordingFeedbackList>

        suspend fun feedbackForFewRecordings(
            user: String,
            recordingMbids: List<String>? = null,
            recordingMsids: List<String>? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzRecordingFeedbackList>

        /** @param service "lastfm" or "librefm" with [userName], or "navidrome" */
        suspend fun importFeedback(
            token: String,
            service: String,
            userName: String? = null,
        ): ListenBrainzAnswer<ListenBrainzFeedbackImport>

        suspend fun pin(
            token: String,
            recordingMbid: String? = null,
            recordingMsid: String? = null,
            blurb: String? = null,
            pinnedUntil: Instant? = null,
        ): ListenBrainzAnswer<ListenBrainzPin>

        suspend fun unpin(token: String): ListenBrainzAnswer<Unit>

        suspend fun deletePin(token: String, rowId: Long): ListenBrainzAnswer<Unit>

        suspend fun pinById(
            rowId: Long,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzPin>

        suspend fun userPins(
            user: String,
            count: Int? = null,
            offset: Int? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzPins>

        suspend fun followingPins(
            user: String,
            count: Int? = null,
            offset: Int? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzPins>

        suspend fun currentPin(
            user: String,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzPin>

        suspend fun updatePin(
            token: String,
            rowId: Long,
            blurb: String,
        ): ListenBrainzAnswer<Unit>
    }

    interface Statistics {

        suspend fun userTopArtists(
            user: String,
            count: Int? = null,
            offset: Int? = null,
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzTopArtists>

        suspend fun userTopReleases(
            user: String,
            count: Int? = null,
            offset: Int? = null,
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzTopReleases>

        suspend fun userTopReleaseGroups(
            user: String,
            count: Int? = null,
            offset: Int? = null,
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzTopReleaseGroups>

        suspend fun userTopRecordings(
            user: String,
            count: Int? = null,
            offset: Int? = null,
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzTopRecordings>

        suspend fun userListeningActivity(
            user: String,
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzUserListeningActivity>

        suspend fun userArtistActivity(
            user: String,
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzUserArtistActivity>

        suspend fun userEraActivity(
            user: String,
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzUserEraActivity>

        suspend fun userGenreActivity(
            user: String,
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzUserGenreActivity>

        suspend fun userArtistEvolution(
            user: String,
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzUserArtistEvolution>

        suspend fun userDailyActivity(
            user: String,
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzUserDailyActivity>

        suspend fun userArtistMap(
            user: String,
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzUserArtistMap>

        suspend fun artistListeners(
            artistMbid: String,
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzArtistListeners>

        suspend fun releaseGroupListeners(
            releaseGroupMbid: String,
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzReleaseGroupListeners>

        suspend fun topArtists(
            count: Int? = null,
            offset: Int? = null,
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzSitewideTopArtists>

        suspend fun topReleases(
            count: Int? = null,
            offset: Int? = null,
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzSitewideTopReleases>

        suspend fun topReleaseGroups(
            count: Int? = null,
            offset: Int? = null,
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzSitewideTopReleaseGroups>

        suspend fun topRecordings(
            count: Int? = null,
            offset: Int? = null,
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzSitewideTopRecordings>

        suspend fun listeningActivity(
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzSitewideListeningActivity>

        suspend fun artistActivity(
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzSitewideArtistActivity>

        suspend fun eraActivity(
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzSitewideEraActivity>

        suspend fun artistEvolution(
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzSitewideArtistEvolution>

        suspend fun artistMap(
            range: String? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzSitewideArtistMap>

        suspend fun yearInMusicOf(
            user: String,
            year: Int,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzYearInMusic>

        suspend fun yearInMusic(
            user: String,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzYearInMusic>

        suspend fun legacyYearInMusic(
            user: String,
            year: Int,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzYearInMusic>
    }

    interface Metadata {

        suspend fun topRecordingsOfArtist(
            artistMbid: String,
            token: String? = null,
        ): ListenBrainzAnswer<List<ListenBrainzPopularRecording>>

        suspend fun topReleaseGroupsOfArtist(
            artistMbid: String,
            token: String? = null,
        ): ListenBrainzAnswer<List<ListenBrainzPopularReleaseGroup>>

        suspend fun recordingPopularity(
            recordingMbids: List<String>,
            token: String? = null,
        ): ListenBrainzAnswer<List<ListenBrainzRecordingPopularity>>

        suspend fun artistPopularity(
            artistMbids: List<String>,
            token: String? = null,
        ): ListenBrainzAnswer<List<ListenBrainzArtistPopularity>>

        suspend fun releasePopularity(
            releaseMbids: List<String>,
            token: String? = null,
        ): ListenBrainzAnswer<List<ListenBrainzReleasePopularity>>

        suspend fun releaseGroupPopularity(
            releaseGroupMbids: List<String>,
            token: String? = null,
        ): ListenBrainzAnswer<List<ListenBrainzReleaseGroupPopularity>>

        /** @param inc any of "artist", "tag" and "release" */
        suspend fun recordingMetadata(
            recordingMbids: List<String>,
            inc: List<String>? = null,
            token: String? = null,
        ): ListenBrainzAnswer<Map<String, ListenBrainzRecordingMetadata>>

        /** For more than fit in [recordingMetadata]'s address. */
        suspend fun manyRecordingMetadata(
            recordingMbids: List<String>,
            inc: List<String>? = null,
            token: String? = null,
        ): ListenBrainzAnswer<Map<String, ListenBrainzRecordingMetadata>>

        suspend fun releaseGroupMetadata(
            releaseGroupMbids: List<String>,
            inc: List<String>? = null,
            token: String? = null,
        ): ListenBrainzAnswer<Map<String, ListenBrainzReleaseGroupMetadata>>

        suspend fun lookup(
            token: String,
            artist: String,
            recording: String,
            release: String? = null,
            metadata: Boolean? = null,
            inc: List<String>? = null,
        ): ListenBrainzAnswer<ListenBrainzLookupResult>

        suspend fun lookupMany(
            token: String,
            recordings: List<ListenBrainzLookup>,
        ): ListenBrainzAnswer<List<ListenBrainzLookupResult>>

        suspend fun submitManualMapping(
            token: String,
            recordingMsid: String,
            recordingMbid: String,
        ): ListenBrainzAnswer<Unit>

        suspend fun manualMapping(
            token: String,
            recordingMsid: String,
        ): ListenBrainzAnswer<ListenBrainzManualMapping>

        suspend fun artistMetadata(
            artistMbids: List<String>,
            inc: List<String>? = null,
            token: String? = null,
        ): ListenBrainzAnswer<List<ListenBrainzArtistMetadata>>
    }

    interface Social {

        suspend fun recommendRecording(
            token: String,
            user: String,
            recordingMbid: String? = null,
            recordingMsid: String? = null,
        ): ListenBrainzAnswer<ListenBrainzPostedEvent<ListenBrainzPostedRecommendation>>

        /** Only for approved users. */
        suspend fun postNotification(
            token: String,
            user: String,
            message: String,
        ): ListenBrainzAnswer<ListenBrainzPostedEvent<ListenBrainzPostedNotification>>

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
        ): ListenBrainzAnswer<ListenBrainzPostedEvent<ListenBrainzPostedReview>>

        suspend fun feed(
            token: String,
            user: String,
            maxTs: Instant? = null,
            minTs: Instant? = null,
            count: Int? = null,
        ): ListenBrainzAnswer<ListenBrainzFeed>

        suspend fun feedEvent(
            token: String,
            user: String,
            eventId: Long,
        ): ListenBrainzAnswer<ListenBrainzFeed>

        suspend fun followingListens(
            token: String,
            user: String,
            maxTs: Instant? = null,
            minTs: Instant? = null,
            count: Int? = null,
        ): ListenBrainzAnswer<ListenBrainzFeed>

        suspend fun similarListens(
            token: String,
            user: String,
            maxTs: Instant? = null,
            minTs: Instant? = null,
            count: Int? = null,
        ): ListenBrainzAnswer<ListenBrainzFeed>

        suspend fun deleteFeedEvent(
            token: String,
            user: String,
            eventType: String,
            eventId: Long,
        ): ListenBrainzAnswer<Unit>

        suspend fun hideFeedEvent(
            token: String,
            user: String,
            eventType: String,
            eventId: Long,
        ): ListenBrainzAnswer<Unit>

        suspend fun unhideFeedEvent(
            token: String,
            user: String,
            eventType: String,
            eventId: Long,
        ): ListenBrainzAnswer<Unit>

        suspend fun recommendTo(
            token: String,
            user: String,
            users: List<String>,
            recordingMbid: String? = null,
            recordingMsid: String? = null,
            blurb: String? = null,
        ): ListenBrainzAnswer<ListenBrainzPostedEvent<ListenBrainzPostedPersonalRecommendation>>

        suspend fun thank(
            token: String,
            user: String,
            eventType: String,
            eventId: Long,
            blurb: String? = null,
        ): ListenBrainzAnswer<Unit>

        suspend fun followers(
            user: String,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzFollowers>

        suspend fun following(
            user: String,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzFollowing>

        suspend fun follow(token: String, user: String): ListenBrainzAnswer<Unit>

        suspend fun unfollow(token: String, user: String): ListenBrainzAnswer<Unit>
    }

    interface Recommendations {

        suspend fun recommendedRecordings(
            user: String,
            count: Int? = null,
            offset: Int? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzRecommendedRecordings>

        suspend fun submitRecommendationFeedback(
            token: String,
            recordingMbid: String,
            rating: String,
        ): ListenBrainzAnswer<Unit>

        suspend fun deleteRecommendationFeedback(
            token: String,
            recordingMbid: String,
        ): ListenBrainzAnswer<Unit>

        suspend fun recommendationFeedback(
            user: String,
            rating: String? = null,
            count: Int? = null,
            offset: Int? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzRecommendationFeedback>

        suspend fun recommendationFeedbackFor(
            user: String,
            recordingMbids: List<String>,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzRecommendationFeedback>
    }

    interface Art {

        /** An SVG. */
        suspend fun coverGrid(
            grid: ListenBrainzCoverGrid,
            token: String? = null,
        ): ListenBrainzAnswer<String>

        suspend fun statsCoverGrid(
            user: String,
            timeRange: String,
            dimension: Int,
            layout: Int,
            imageSize: Int,
            caption: Boolean? = null,
            skipMissing: Boolean? = null,
            token: String? = null,
        ): ListenBrainzAnswer<String>

        suspend fun artistCoverGrid(
            artistMbid: String,
            dimension: Int,
            layout: Int,
            imageSize: Int,
            caption: Boolean? = null,
            skipMissing: Boolean? = null,
            token: String? = null,
        ): ListenBrainzAnswer<String>

        suspend fun customCover(
            customName: String,
            user: String,
            timeRange: String,
            imageSize: Int,
            token: String? = null,
        ): ListenBrainzAnswer<String>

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
        ): ListenBrainzAnswer<String>

        suspend fun playlistCoverGrid(
            playlistMbid: String,
            dimension: Int,
            layout: Int,
            token: String? = null,
        ): ListenBrainzAnswer<String>

        suspend fun playlistOpenGraphImage(
            playlistMbid: String,
            token: String? = null,
        ): ListenBrainzAnswer<ByteArray>
    }

    interface Settings {

        /** `null` takes it off. */
        suspend fun setFlair(
            token: String,
            flair: String?,
        ): ListenBrainzAnswer<Unit>

        suspend fun setTimezone(
            token: String,
            zoneName: String,
        ): ListenBrainzAnswer<Unit>

        suspend fun setTroiPreferences(
            token: String,
            exportToSpotify: Boolean,
        ): ListenBrainzAnswer<Unit>

        suspend fun setPlayerPreferences(
            token: String,
            preferences: ListenBrainzPlayerPreferences,
        ): ListenBrainzAnswer<Unit>
    }

    interface Explore {

        suspend fun userFreshReleases(
            user: String,
            sort: String? = null,
            past: Boolean? = null,
            future: Boolean? = null,
            days: Int? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzUserFreshReleases>

        /** @param releaseDate as YYYY-MM-DD */
        suspend fun freshReleases(
            releaseDate: String? = null,
            sort: String? = null,
            past: Boolean? = null,
            future: Boolean? = null,
            days: Int? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzFreshReleases>

        /** @param color as RRGGBB */
        suspend fun releasesByColor(
            color: String,
            count: Int? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzReleasesByColor>

        suspend fun radioPlaylist(
            prompt: String,
            mode: String,
            token: String,
        ): ListenBrainzAnswer<ListenBrainzRadioPlaylist>

        suspend fun recentDonors(
            count: Int? = null,
            offset: Int? = null,
            token: String? = null,
        ): ListenBrainzAnswer<List<ListenBrainzDonor>>

        suspend fun biggestDonors(
            count: Int? = null,
            offset: Int? = null,
            token: String? = null,
        ): ListenBrainzAnswer<List<ListenBrainzDonor>>

        suspend fun donorFlairs(token: String? = null): ListenBrainzAnswer<Map<String, String?>>

        suspend fun dumpInfo(
            id: Int? = null,
            token: String? = null,
        ): ListenBrainzAnswer<ListenBrainzDumpInfo>

        suspend fun serviceStatus(token: String? = null): ListenBrainzAnswer<ListenBrainzServiceStatus>

        suspend fun playlistStatus(token: String? = null): ListenBrainzAnswer<ListenBrainzPlaylistStatus>
    }
}
