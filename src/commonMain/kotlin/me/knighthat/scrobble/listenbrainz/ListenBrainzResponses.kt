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

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzActivityAlbum(
    @SerialName("listen_count") val listenCount: Long? = null,
    val name: String? = null,
    @SerialName("release_group_mbid") val releaseGroupMbid: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzArtist(
    @SerialName("artist_credit_name") val artistCreditName: String? = null,
    @SerialName("artist_mbid") val artistMbid: String? = null,
    @SerialName("join_phrase") val joinPhrase: String? = null,
    val name: String? = null,
    val area: String? = null,
    @SerialName("begin_year") val beginYear: Long? = null,
    val rels: ListenBrainzArtistLinks? = null,
    val type: String? = null,
    val gender: String? = null,
    @SerialName("end_year") val endYear: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzArtistActivity(
    val albums: List<ListenBrainzActivityAlbum> = emptyList(),
    @SerialName("artist_mbid") val artistMbid: String? = null,
    @SerialName("artist_name") val artistName: String? = null,
    @SerialName("listen_count") val listenCount: Long? = null,
    val name: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzArtistCredit(
    @SerialName("artist_credit_id") val artistCreditId: Long? = null,
    val artists: List<ListenBrainzArtist> = emptyList(),
    val name: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzArtistLinks(
    @SerialName("free streaming") val freeStreaming: String? = null,
    val lyrics: String? = null,
    @SerialName("official homepage") val officialHomepage: String? = null,
    @SerialName("purchase for download") val purchaseForDownload: String? = null,
    @SerialName("social network") val socialNetwork: String? = null,
    val streaming: String? = null,
    val wikidata: String? = null,
    val youtube: String? = null,
    @SerialName("purchase for mail-order") val purchaseForMailOrder: String? = null,
    val patronage: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzArtistListenCount(
    @SerialName("artist_mbid") val artistMbid: String? = null,
    @SerialName("artist_name") val artistName: String? = null,
    @SerialName("listen_count") val listenCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzArtistListeners(
    @SerialName("artist_mbid") val artistMbid: String? = null,
    @SerialName("artist_name") val artistName: String? = null,
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
    val listeners: List<ListenBrainzListener> = emptyList(),
    val range: String? = null,
    @SerialName("to_ts") val toTs: Long? = null,
    @SerialName("total_listen_count") val totalListenCount: Long? = null,
    @SerialName("total_user_count") val totalUserCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzArtistMetadata(
    val area: String? = null,
    @SerialName("artist_mbid") val artistMbid: String? = null,
    @SerialName("begin_year") val beginYear: Long? = null,
    val mbid: String? = null,
    val name: String? = null,
    val rels: ListenBrainzArtistLinks? = null,
    val tag: ListenBrainzMetadataTags? = null,
    val type: String? = null,
    @SerialName("release_group") val releaseGroups: List<ListenBrainzArtistReleaseGroup> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzArtistPopularity(
    @SerialName("artist_mbid") val artistMbid: String? = null,
    @SerialName("total_listen_count") val totalListenCount: Long? = null,
    @SerialName("total_user_count") val totalUserCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzArtistRadioRecording(
    @SerialName("recording_mbid") val recordingMbid: String? = null,
    @SerialName("similar_artist_mbid") val similarArtistMbid: String? = null,
    @SerialName("similar_artist_name") val similarArtistName: String? = null,
    @SerialName("total_listen_count") val totalListenCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzCountryArtists(
    @SerialName("artist_count") val artistCount: Long? = null,
    val artists: List<ListenBrainzArtistListenCount> = emptyList(),
    val country: String? = null,
    @SerialName("listen_count") val listenCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzCreatedPlaylist(
    val status: String? = null,
    @SerialName("playlist_mbid") val playlistMbid: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzDeletedExport(
    val success: Boolean? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzDonor(
    val currency: String? = null,
    @SerialName("donated_at") val donatedAt: String? = null,
    val donation: Double? = null,
    val flair: String? = null,
    @SerialName("is_listenbrainz_user") val isListenbrainzUser: Boolean? = null,
    @SerialName("musicbrainz_id") val musicbrainzId: String? = null,
    @SerialName("show_flair") val showFlair: Boolean? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzDumpInfo(
    @SerialName("dump_type") val dumpType: String? = null,
    val id: Long? = null,
    val timestamp: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzEraActivity(
    @SerialName("listen_count") val listenCount: Long? = null,
    val year: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzEvolutionEntry(
    @SerialName("artist_mbid") val artistMbid: String? = null,
    @SerialName("artist_name") val artistName: String? = null,
    @SerialName("listen_count") val listenCount: Long? = null,
    @SerialName("time_unit") val timeUnit: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzExport(
    @SerialName("export_id") val id: Long? = null,
    val type: String? = null,
    @SerialName("available_until") val availableUntil: String? = null,
    val created: String? = null,
    val progress: String? = null,
    val status: String? = null,
    val filename: String? = null,
    @SerialName("start_time") val startTime: String? = null,
    @SerialName("end_time") val endTime: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzExportedPlaylist(
    @SerialName("external_url") val externalUrl: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzFeedbackImport(
    val inserted: Long? = null,
    val total: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzFollowers(
    val followers: List<String> = emptyList(),
    val user: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzFollowing(
    val following: List<String> = emptyList(),
    val user: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzFreshReleases(
    val releases: List<ListenBrainzRelease> = emptyList(),
    @SerialName("total_count") val totalCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzGenreActivity(
    val genre: String? = null,
    val hour: Long? = null,
    @SerialName("listen_count") val listenCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzImportStatus(
    val count: Long? = null,
    val state: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzLatestImport(
    @SerialName("latest_import") val latestImport: Long? = null,
    @SerialName("musicbrainz_id") val musicbrainzId: String? = null,
    val status: ListenBrainzImportStatus? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzListenCount(
    val count: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzListener(
    @SerialName("listen_count") val listenCount: Long? = null,
    @SerialName("user_name") val userName: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzListeningPeriod(
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("listen_count") val listenCount: Long? = null,
    @SerialName("time_range") val timeRange: String? = null,
    @SerialName("to_ts") val toTs: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzLookupMetadata(
    val artist: ListenBrainzArtist? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzLookupResult(
    @SerialName("artist_credit_name") val artistCreditName: String? = null,
    @SerialName("artist_mbids") val artistMbids: List<String> = emptyList(),
    @SerialName("recording_mbid") val recordingMbid: String? = null,
    @SerialName("recording_name") val recordingName: String? = null,
    @SerialName("release_mbid") val releaseMbid: String? = null,
    @SerialName("release_name") val releaseName: String? = null,
    val index: Long? = null,
    @SerialName("artist_name_arg") val artistNameArg: String? = null,
    @SerialName("recording_name_arg") val recordingNameArg: String? = null,
    @SerialName("release_name_arg") val releaseNameArg: String? = null,
    val metadata: ListenBrainzLookupMetadata? = null,
    @SerialName("artist_credit_id") val artistCreditId: Long? = null,
    @SerialName("recording_arg") val recordingArg: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzManualMapping(
    val status: String? = null,
    val mapping: ListenBrainzMappedRecording? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzMappedRecording(
    @SerialName("recording_mbid") val recordingMbid: String? = null,
    @SerialName("recording_msid") val recordingMsid: String? = null,
    @SerialName("user_id") val userId: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzMbidMapping(
    @SerialName("artist_mbids") val artistMbids: List<String> = emptyList(),
    val artists: List<ListenBrainzArtist> = emptyList(),
    @SerialName("caa_id") val caaId: Long? = null,
    @SerialName("caa_release_mbid") val caaReleaseMbid: String? = null,
    @SerialName("recording_mbid") val recordingMbid: String? = null,
    @SerialName("release_mbid") val releaseMbid: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzMetadataTags(
    val artist: List<ListenBrainzTagCount> = emptyList(),
    val recording: List<ListenBrainzTagCount> = emptyList(),
    @SerialName("release_group") val releaseGroup: List<ListenBrainzTagCount> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzMusicBrainzCollection(
    val mbid: String? = null,
    val name: String? = null,
    val public: Boolean? = null,
    @SerialName("entity_type") val entityType: String? = null,
    @SerialName("item_count") val itemCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzNewReleasesOfTopArtist(
    @SerialName("artist_credit_mbids") val artistCreditMbids: List<String> = emptyList(),
    @SerialName("artist_credit_name") val artistCreditName: String? = null,
    val artists: List<ListenBrainzArtist> = emptyList(),
    @SerialName("caa_id") val caaId: Long? = null,
    @SerialName("caa_release_mbid") val caaReleaseMbid: String? = null,
    @SerialName("release_group_mbid") val releaseGroupMbid: String? = null,
    val title: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPin(
    @SerialName("user_name") val userName: String? = null,
    @SerialName("pinned_recording") val pinnedRecording: ListenBrainzPinnedRecording? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPinnedRecording(
    @SerialName("blurb_content") val blurbContent: String? = null,
    val created: Long? = null,
    @SerialName("row_id") val rowId: Long? = null,
    @SerialName("pinned_until") val pinnedUntil: Long? = null,
    @SerialName("recording_mbid") val recordingMbid: String? = null,
    @SerialName("recording_msid") val recordingMsid: String? = null,
    @SerialName("track_metadata") val trackMetadata: ListenBrainzPinnedRecordingTrackMetadata? = null,
    @SerialName("user_name") val userName: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPinnedRecordingTrackMetadata(
    @SerialName("artist_name") val artistName: String? = null,
    @SerialName("track_name") val trackName: String? = null,
    @SerialName("release_name") val releaseName: String? = null,
    @SerialName("mbid_mapping") val mbidMapping: ListenBrainzMbidMapping? = null,
    @SerialName("additional_info") val additionalInfo: ListenBrainzAdditionalInfo? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPins(
    val count: Long? = null,
    val offset: Long? = null,
    @SerialName("user_name") val userName: String? = null,
    @SerialName("pinned_recordings") val pinnedRecordings: List<ListenBrainzPinnedRecording> = emptyList(),
    @SerialName("total_count") val totalCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPlaylistStatus(
    val playlists: List<ListenBrainzPlaylistStatusPlaylist> = emptyList(),
    val time: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPlaylistStatusPlaylist(
    val age: Long? = null,
    val name: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPopularRecording(
    @SerialName("artist_mbids") val artistMbids: List<String> = emptyList(),
    @SerialName("artist_name") val artistName: String? = null,
    val artists: List<ListenBrainzArtist> = emptyList(),
    @SerialName("caa_id") val caaId: Long? = null,
    @SerialName("caa_release_mbid") val caaReleaseMbid: String? = null,
    val length: Long? = null,
    @SerialName("recording_mbid") val recordingMbid: String? = null,
    @SerialName("recording_name") val recordingName: String? = null,
    @SerialName("release_color") val releaseColor: ListenBrainzReleaseColor? = null,
    @SerialName("release_mbid") val releaseMbid: String? = null,
    @SerialName("release_name") val releaseName: String? = null,
    val tags: List<ListenBrainzTagCount> = emptyList(),
    @SerialName("total_listen_count") val totalListenCount: Long? = null,
    @SerialName("total_user_count") val totalUserCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPopularReleaseGroup(
    val artist: ListenBrainzArtistCredit? = null,
    val release: ListenBrainzReleaseGroupDetails? = null,
    @SerialName("release_group") val releaseGroup: ListenBrainzReleaseGroupDetails? = null,
    @SerialName("release_group_mbid") val releaseGroupMbid: String? = null,
    @SerialName("total_listen_count") val totalListenCount: Long? = null,
    @SerialName("total_user_count") val totalUserCount: Long? = null,
    val tag: ListenBrainzMetadataTags? = null,
    @SerialName("release_color") val releaseColor: ListenBrainzReleaseColor? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzRadioPlaylist(
    val jspf: ListenBrainzPlaylistEntry? = null,
    val feedback: List<String> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzRankedRecording(
    @SerialName("artist_mbids") val artistMbids: List<String> = emptyList(),
    @SerialName("artist_name") val artistName: String? = null,
    val artists: List<ListenBrainzArtist> = emptyList(),
    @SerialName("caa_id") val caaId: Long? = null,
    @SerialName("caa_release_mbid") val caaReleaseMbid: String? = null,
    @SerialName("listen_count") val listenCount: Long? = null,
    @SerialName("recording_mbid") val recordingMbid: String? = null,
    @SerialName("release_mbid") val releaseMbid: String? = null,
    @SerialName("release_name") val releaseName: String? = null,
    @SerialName("track_name") val trackName: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzRankedReleaseGroup(
    @SerialName("artist_mbids") val artistMbids: List<String> = emptyList(),
    @SerialName("artist_name") val artistName: String? = null,
    val artists: List<ListenBrainzArtist> = emptyList(),
    @SerialName("caa_id") val caaId: Long? = null,
    @SerialName("caa_release_mbid") val caaReleaseMbid: String? = null,
    @SerialName("listen_count") val listenCount: Long? = null,
    @SerialName("release_group_mbid") val releaseGroupMbid: String? = null,
    @SerialName("release_group_name") val releaseGroupName: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzRecommendationFeedback(
    val count: Long? = null,
    val feedback: List<ListenBrainzRecommendationRating> = emptyList(),
    val offset: Long? = null,
    @SerialName("total_count") val totalCount: Long? = null,
    @SerialName("user_name") val userName: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzRecommendationRating(
    val created: Long? = null,
    val rating: String? = null,
    @SerialName("recording_mbid") val recordingMbid: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzRecommendedRecording(
    @SerialName("latest_listened_at") val latestListenedAt: String? = null,
    @SerialName("recording_mbid") val recordingMbid: String? = null,
    val score: Double? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzRecommendedRecordings(
    val count: Long? = null,
    val entity: String? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
    val mbids: List<ListenBrainzRecommendedRecording> = emptyList(),
    @SerialName("model_id") val modelId: String? = null,
    @SerialName("model_url") val modelUrl: String? = null,
    val offset: Long? = null,
    @SerialName("total_mbid_count") val totalMbidCount: Long? = null,
    @SerialName("user_name") val userName: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzRecordingDetails(
    val name: String? = null,
    val rels: List<ListenBrainzRelationship> = emptyList(),
    @SerialName("first_release_date") val firstReleaseDate: String? = null,
    val isrcs: List<String> = emptyList(),
    val length: Long? = null,
    @SerialName("url_rels") val urlRels: List<ListenBrainzUrlRel> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzRecordingFeedback(
    val created: Long? = null,
    val score: Double? = null,
    @SerialName("recording_mbid") val recordingMbid: String? = null,
    @SerialName("recording_msid") val recordingMsid: String? = null,
    @SerialName("user_id") val userId: String? = null,
    @SerialName("track_metadata") val trackMetadata: ListenBrainzTrackNames? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzRecordingFeedbackList(
    val feedback: List<ListenBrainzRecordingFeedback> = emptyList(),
    val count: Long? = null,
    val offset: Long? = null,
    @SerialName("total_count") val totalCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzRecordingMetadata(
    val recording: ListenBrainzRecordingDetails? = null,
    val artist: ListenBrainzArtistCredit? = null,
    val release: ListenBrainzReleaseDetails? = null,
    val tag: ListenBrainzMetadataTags? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzRecordingPopularity(
    @SerialName("recording_mbid") val recordingMbid: String? = null,
    @SerialName("total_listen_count") val totalListenCount: Long? = null,
    @SerialName("total_user_count") val totalUserCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzRelationship(
    @SerialName("artist_mbid") val artistMbid: String? = null,
    @SerialName("artist_name") val artistName: String? = null,
    val instrument: String? = null,
    val type: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzRelease(
    @SerialName("artist_mbids") val artistMbids: List<String> = emptyList(),
    @SerialName("artist_name") val artistName: String? = null,
    @SerialName("caa_id") val caaId: Long? = null,
    @SerialName("caa_release_mbid") val caaReleaseMbid: String? = null,
    @SerialName("listen_count") val listenCount: Long? = null,
    @SerialName("release_mbid") val releaseMbid: String? = null,
    @SerialName("release_name") val releaseName: String? = null,
    @SerialName("artist_credit_name") val artistCreditName: String? = null,
    val confidence: Double? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("release_group_mbid") val releaseGroupMbid: String? = null,
    @SerialName("release_group_primary_type") val releaseGroupPrimaryType: String? = null,
    @SerialName("release_group_secondary_type") val releaseGroupSecondaryType: String? = null,
    @SerialName("release_tags") val releaseTags: List<String> = emptyList(),
    val color: List<Long> = emptyList(),
    val dist: Double? = null,
    val recordings: List<ListenBrainzReleaseRecording> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzReleaseColor(
    val blue: Long? = null,
    val green: Long? = null,
    val red: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzReleaseDetails(
    @SerialName("album_artist_name") val albumArtistName: String? = null,
    @SerialName("caa_id") val caaId: Long? = null,
    @SerialName("caa_release_mbid") val caaReleaseMbid: String? = null,
    val mbid: String? = null,
    val name: String? = null,
    @SerialName("release_group_mbid") val releaseGroupMbid: String? = null,
    val year: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzReleaseGroupDetails(
    @SerialName("caa_id") val caaId: Long? = null,
    @SerialName("caa_release_mbid") val caaReleaseMbid: String? = null,
    val date: String? = null,
    val name: String? = null,
    val rels: List<ListenBrainzRelationship> = emptyList(),
    val type: String? = null,
    val mbid: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzReleaseGroupListeners(
    @SerialName("artist_mbids") val artistMbids: List<String> = emptyList(),
    @SerialName("artist_name") val artistName: String? = null,
    @SerialName("caa_id") val caaId: Long? = null,
    @SerialName("caa_release_mbid") val caaReleaseMbid: String? = null,
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
    val listeners: List<ListenBrainzListener> = emptyList(),
    val range: String? = null,
    @SerialName("release_group_mbid") val releaseGroupMbid: String? = null,
    @SerialName("release_group_name") val releaseGroupName: String? = null,
    @SerialName("to_ts") val toTs: Long? = null,
    @SerialName("total_listen_count") val totalListenCount: Long? = null,
    @SerialName("total_user_count") val totalUserCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzReleaseGroupMetadata(
    val artist: ListenBrainzArtistCredit? = null,
    val release: ListenBrainzReleaseGroupDetails? = null,
    @SerialName("release_group") val releaseGroup: ListenBrainzReleaseGroupDetails? = null,
    val tag: ListenBrainzMetadataTags? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzReleaseGroupPopularity(
    @SerialName("release_group_mbid") val releaseGroupMbid: String? = null,
    @SerialName("total_listen_count") val totalListenCount: Long? = null,
    @SerialName("total_user_count") val totalUserCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzReleasePopularity(
    @SerialName("release_mbid") val releaseMbid: String? = null,
    @SerialName("total_listen_count") val totalListenCount: Long? = null,
    @SerialName("total_user_count") val totalUserCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzReleaseRecording(
    @SerialName("track_metadata") val trackMetadata: ListenBrainzReleaseRecordingMetadata? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzReleaseRecordingMetadata(
    @SerialName("additional_info") val additionalInfo: ListenBrainzAdditionalInfo? = null,
    @SerialName("artist_name") val artistName: String? = null,
    @SerialName("release_name") val releaseName: String? = null,
    @SerialName("track_name") val trackName: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzReleasesByColor(
    val releases: List<ListenBrainzRelease> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzServicePlaylist(
    val id: String? = null,
    val name: String? = null,
    val description: String? = null,
    val uri: String? = null,
    val title: String? = null,
    @SerialName("permalink_url") val permalinkUrl: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzServiceStatus(
    @SerialName("dump_age") val dumpAge: Long? = null,
    @SerialName("incoming_listen_count") val incomingListenCount: Long? = null,
    @SerialName("sitewide_stats_age") val sitewideStatsAge: Long? = null,
    val stats: List<ListenBrainzStatsAge> = emptyList(),
    @SerialName("stats_age") val statsAge: Long? = null,
    val time: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzSimilarUser(
    val similarity: Double? = null,
    @SerialName("user_name") val userName: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzSitewideArtistActivity(
    @SerialName("artist_activity") val artistActivity: List<ListenBrainzArtistActivity> = emptyList(),
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
    val range: String? = null,
    @SerialName("to_ts") val toTs: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzSitewideArtistEvolution(
    @SerialName("artist_evolution_activity") val artistEvolutionActivity: List<ListenBrainzEvolutionEntry> = emptyList(),
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
    val range: String? = null,
    @SerialName("to_ts") val toTs: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzSitewideArtistMap(
    @SerialName("artist_map") val artistMap: List<ListenBrainzCountryArtists> = emptyList(),
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
    val range: String? = null,
    @SerialName("to_ts") val toTs: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzSitewideEraActivity(
    @SerialName("era_activity") val eraActivity: List<ListenBrainzEraActivity> = emptyList(),
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
    val range: String? = null,
    @SerialName("to_ts") val toTs: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzSitewideListeningActivity(
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("to_ts") val toTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
    @SerialName("listening_activity") val listeningActivity: List<ListenBrainzListeningPeriod> = emptyList(),
    val range: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzSitewideTopArtists(
    val artists: List<ListenBrainzArtistListenCount> = emptyList(),
    val count: Long? = null,
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("to_ts") val toTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
    val offset: Long? = null,
    val range: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzSitewideTopRecordings(
    val count: Long? = null,
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
    val offset: Long? = null,
    val range: String? = null,
    val recordings: List<ListenBrainzRankedRecording> = emptyList(),
    @SerialName("to_ts") val toTs: Long? = null,
    @SerialName("total_recording_count") val totalRecordingCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzSitewideTopReleaseGroups(
    val count: Long? = null,
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
    val offset: Long? = null,
    val range: String? = null,
    @SerialName("release_groups") val releaseGroups: List<ListenBrainzRankedReleaseGroup> = emptyList(),
    @SerialName("to_ts") val toTs: Long? = null,
    @SerialName("total_release_group_count") val totalReleaseGroupCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzSitewideTopReleases(
    val count: Long? = null,
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
    val offset: Long? = null,
    val range: String? = null,
    val releases: List<ListenBrainzRelease> = emptyList(),
    @SerialName("to_ts") val toTs: Long? = null,
    @SerialName("total_release_count") val totalReleaseCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzStatsAge(
    val age: Long? = null,
    val name: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzTagCount(
    val tag: String? = null,
    val count: Long? = null,
    @SerialName("genre_mbid") val genreMbid: String? = null,
    @SerialName("artist_mbid") val artistMbid: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzTagRadioRecording(
    val percent: Double? = null,
    @SerialName("recording_mbid") val recordingMbid: String? = null,
    val source: String? = null,
    @SerialName("tag_count") val tagCount: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzTokenInfo(
    val code: Long? = null,
    val message: String? = null,
    val valid: Boolean? = null,
    @SerialName("user_name") val userName: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzTopGenre(
    val genre: String? = null,
    @SerialName("genre_count") val genreCount: Long? = null,
    @SerialName("genre_count_percent") val genreCountPercent: Double? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzTrackNames(
    @SerialName("artist_name") val artistName: String? = null,
    @SerialName("track_name") val trackName: String? = null,
    @SerialName("release_name") val releaseName: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzUrlRel(
    val type: String? = null,
    val url: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzUserArtistActivity(
    @SerialName("artist_activity") val artistActivity: List<ListenBrainzArtistActivity> = emptyList(),
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
    val range: String? = null,
    @SerialName("to_ts") val toTs: Long? = null,
    @SerialName("user_id") val userId: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzUserArtistEvolution(
    @SerialName("artist_evolution_activity") val artistEvolutionActivity: List<ListenBrainzEvolutionEntry> = emptyList(),
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
    val range: String? = null,
    @SerialName("to_ts") val toTs: Long? = null,
    @SerialName("user_id") val userId: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzUserArtistMap(
    @SerialName("artist_map") val artistMap: List<ListenBrainzCountryArtists> = emptyList(),
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
    val range: String? = null,
    @SerialName("to_ts") val toTs: Long? = null,
    @SerialName("user_id") val userId: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzUserDailyActivity(
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("to_ts") val toTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
    val range: String? = null,
    @SerialName("user_id") val userId: String? = null,
    @SerialName("daily_activity") val dailyActivity: Map<String, List<Map<String, Long>>> = emptyMap(),
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzUserEraActivity(
    @SerialName("era_activity") val eraActivity: List<ListenBrainzEraActivity> = emptyList(),
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
    val range: String? = null,
    @SerialName("to_ts") val toTs: Long? = null,
    @SerialName("user_id") val userId: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzUserFreshReleases(
    val releases: List<ListenBrainzRelease> = emptyList(),
    @SerialName("user_id") val userId: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzUserGenreActivity(
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("genre_activity") val genreActivity: List<ListenBrainzGenreActivity> = emptyList(),
    @SerialName("last_updated") val lastUpdated: Long? = null,
    val range: String? = null,
    @SerialName("to_ts") val toTs: Long? = null,
    @SerialName("user_id") val userId: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzUserListeningActivity(
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
    @SerialName("listening_activity") val listeningActivity: List<ListenBrainzListeningPeriod> = emptyList(),
    val range: String? = null,
    val source: String? = null,
    @SerialName("to_ts") val toTs: Long? = null,
    @SerialName("user_id") val userId: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzUserName(
    @SerialName("user_name") val userName: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzUserPlaylistTags(
    val tags: List<ListenBrainzTagCount> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzUserSearchResults(
    val users: List<ListenBrainzUserName> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzUserServices(
    @SerialName("user_name") val userName: String? = null,
    val services: List<String> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzYearInMusic(
    val data: ListenBrainzYearInMusicData? = null,
    @SerialName("user_name") val userName: String? = null,
    val year: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzYearInMusicData(
    @SerialName("artist_evolution_activity") val artistEvolutionActivity: List<ListenBrainzEvolutionEntry> = emptyList(),
    @SerialName("artist_map") val artistMap: List<ListenBrainzCountryArtists> = emptyList(),
    @SerialName("day_of_week") val dayOfWeek: String? = null,
    @SerialName("genre_activity") val genreActivity: List<ListenBrainzGenreActivity> = emptyList(),
    @SerialName("listens_per_day") val listensPerDay: List<ListenBrainzListeningPeriod> = emptyList(),
    @SerialName("most_listened_year") val mostListenedYear: Map<String, Long> = emptyMap(),
    @SerialName("new_releases_of_top_artists") val newReleasesOfTopArtists: List<ListenBrainzNewReleasesOfTopArtist> = emptyList(),
    @SerialName("playlist-top-discoveries-for-year") val playlistTopDiscoveriesForYear: ListenBrainzPlaylist? = null,
    @SerialName("playlist-top-missed-recordings-for-year") val playlistTopMissedRecordingsForYear: ListenBrainzPlaylist? = null,
    @SerialName("similar_users") val similarUsers: Map<String, Double> = emptyMap(),
    @SerialName("top_artists") val topArtists: List<ListenBrainzArtistListenCount> = emptyList(),
    @SerialName("top_genres") val topGenres: List<ListenBrainzTopGenre> = emptyList(),
    @SerialName("top_recordings") val topRecordings: List<ListenBrainzRankedRecording> = emptyList(),
    @SerialName("top_release_groups") val topReleaseGroups: List<ListenBrainzRankedReleaseGroup> = emptyList(),
    @SerialName("total_artists_count") val totalArtistsCount: Long? = null,
    @SerialName("total_listen_count") val totalListenCount: Long? = null,
    @SerialName("total_listening_time") val totalListeningTime: Double? = null,
    @SerialName("total_new_artists_discovered") val totalNewArtistsDiscovered: Long? = null,
    @SerialName("total_recordings_count") val totalRecordingsCount: Long? = null,
    @SerialName("total_release_groups_count") val totalReleaseGroupsCount: Long? = null,
    @SerialName("playlist-top-discoveries-for-year-coverart") val playlistTopDiscoveriesForYearCoverart: Map<String, String> = emptyMap(),
    @SerialName("playlist-top-missed-recordings-for-year-coverart") val playlistTopMissedRecordingsForYearCoverart: Map<String, String> = emptyMap(),
    @SerialName("top_releases") val topReleases: List<ListenBrainzRelease> = emptyList(),
    @SerialName("total_releases_count") val totalReleasesCount: Long? = null,
    @SerialName("yim_artist_map") val yimArtistMap: List<ListenBrainzCountryArtists> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzArtistReleaseGroup(
    @SerialName("artist_credit_name") val artistCreditName: String? = null,
    val artists: List<ListenBrainzArtist> = emptyList(),
    @SerialName("caa_id") val caaId: Long? = null,
    @SerialName("caa_release_mbid") val caaReleaseMbid: String? = null,
    val date: String? = null,
    val mbid: String? = null,
    val name: String? = null,
    val type: String? = null,
    @SerialName("secondary_types") val secondaryTypes: List<String> = emptyList(),
)
