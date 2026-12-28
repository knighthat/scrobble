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

import io.ktor.util.logging.KtorSimpleLogger
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.knighthat.scrobble.ExperimentalScrobbleApi

private val LOGGER = KtorSimpleLogger("ListenBrainz")

private val JSON = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    // A number where a text is expected is taken as text
    isLenient = true
}

/**
 * Reads an answer, or what is at [field] of it, into [T]. ListenBrainz says 204 when it has
 * nothing yet, which reads as an empty [T]. An answer that can't be read is refused.
 */
@OptIn(ExperimentalScrobbleApi::class)
internal inline fun <reified T> ListenBrainzAnswer<ListenBrainzBody>.read(
    field: String? = null,
): ListenBrainzAnswer<T> =
    convert { status, body ->
        if (status == 204)
            runCatching { JSON.decodeFromString<T>("{}") }
                .getOrElse { JSON.decodeFromString<T>("[]") }
        else {
            val json = JSON.parseToJsonElement(body.text)
            JSON.decodeFromJsonElement<T>(
                if (field == null) json else json.jsonObject.getValue(field)
            )
        }
    }

/** For what only says it was done. */
@OptIn(ExperimentalScrobbleApi::class)
internal fun ListenBrainzAnswer<ListenBrainzBody>.done(): ListenBrainzAnswer<Unit> =
    convert { _, _ -> }

/**
 * For a submission. A page answering in the server's place, like a Wi-Fi sign in, says 200 too, so
 * only an answer saying `ok` counts.
 */
@OptIn(ExperimentalScrobbleApi::class)
internal fun ListenBrainzAnswer<ListenBrainzBody>.confirmed(): ListenBrainzAnswer<Unit> =
    convert { _, body ->
        val status = JSON.parseToJsonElement(body.text).jsonObject["status"]?.jsonPrimitive?.content
        require(status == "ok") { "Not an answer of ListenBrainz" }
    }

@OptIn(ExperimentalScrobbleApi::class)
internal fun ListenBrainzAnswer<ListenBrainzBody>.text(): ListenBrainzAnswer<String> =
    convert { _, body -> body.text }

@OptIn(ExperimentalScrobbleApi::class)
internal fun ListenBrainzAnswer<ListenBrainzBody>.bytes(): ListenBrainzAnswer<ByteArray> =
    convert { _, body -> body.bytes }

@OptIn(ExperimentalScrobbleApi::class)
internal inline fun <T> ListenBrainzAnswer<ListenBrainzBody>.convert(
    to: (status: Int, body: ListenBrainzBody) -> T,
): ListenBrainzAnswer<T> =
    when (this) {
        is ListenBrainzAnswer.Success -> try {
            ListenBrainzAnswer.Success(status, to(status, body))
        } catch (e: Exception) {
            LOGGER.warn("Couldn't read an answer", e)
            ListenBrainzAnswer.Refused(status)
        }

        is ListenBrainzAnswer.Refused -> this
        is ListenBrainzAnswer.RateLimited -> this
        ListenBrainzAnswer.Unreachable -> ListenBrainzAnswer.Unreachable
    }

/** The MusicBrainz IDs ListenBrainz matched a song with. */
@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzMapping(
    @SerialName("recording_mbid") val recordingMbid: String? = null,
    @SerialName("release_mbid") val releaseMbid: String? = null,
    @SerialName("artist_mbids") val artistMbids: List<String>? = null,
    val artists: List<ListenBrainzArtist> = emptyList(),
    @SerialName("recording_name") val recordingName: String? = null,
    @SerialName("release_group_mbid") val releaseGroupMbid: String? = null,
    @SerialName("caa_id") val caaId: Long? = null,
    @SerialName("caa_release_mbid") val caaReleaseMbid: String? = null,
    @SerialName("url_rels") val urlRels: List<ListenBrainzUrlRel> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzTrackMetadata(
    @SerialName("artist_name") val artistName: String,
    @SerialName("track_name") val trackName: String,
    @SerialName("release_name") val releaseName: String? = null,
    @SerialName("additional_info") val additionalInfo: ListenBrainzAdditionalInfo? = null,
    @SerialName("mbid_mapping") val mapping: ListenBrainzMapping? = null,
)

/** @property listenedAt in seconds since 1970, `null` for the song playing now */
@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzListen(
    @SerialName("track_metadata") val track: ListenBrainzTrackMetadata,
    @SerialName("listened_at") val listenedAt: Long? = null,
    @SerialName("recording_msid") val recordingMsid: String? = null,
    @SerialName("inserted_at") val insertedAt: Long? = null,
    @SerialName("user_name") val userName: String? = null,
    @SerialName("playing_now") val playingNow: Boolean? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzListens(
    val count: Int = 0,
    val listens: List<ListenBrainzListen> = emptyList(),
    @SerialName("user_id") val userName: String? = null,
    @SerialName("latest_listen_ts") val latestListenedAt: Long? = null,
    @SerialName("oldest_listen_ts") val oldestListenedAt: Long? = null,
    @SerialName("playing_now") val playingNow: Boolean? = null,
)

/**
 * @property score 1 loved, -1 hated
 * @property created in seconds since 1970
 */
@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzFeedback(
    val score: Int,
    val created: Long? = null,
    @SerialName("recording_mbid") val recordingMbid: String? = null,
    @SerialName("recording_msid") val recordingMsid: String? = null,
    /** Only given when asked for with `metadata`. */
    @SerialName("track_metadata") val track: ListenBrainzTrackMetadata? = null,
    @SerialName("user_id") val userName: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzFeedbackList(
    val count: Int = 0,
    val offset: Int = 0,
    @SerialName("total_count") val totalCount: Int = 0,
    val feedback: List<ListenBrainzFeedback> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzTopArtist(
    @SerialName("artist_name") val artistName: String,
    @SerialName("listen_count") val listenCount: Long,
    @SerialName("artist_mbid") val artistMbid: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzTopArtists(
    val artists: List<ListenBrainzTopArtist> = emptyList(),
    val count: Int = 0,
    val offset: Int = 0,
    val range: String = "",
    @SerialName("total_artist_count") val totalCount: Int = 0,
    @SerialName("user_id") val userName: String? = null,
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("to_ts") val toTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzTopRelease(
    @SerialName("release_name") val releaseName: String,
    @SerialName("artist_name") val artistName: String,
    @SerialName("listen_count") val listenCount: Long,
    @SerialName("release_mbid") val releaseMbid: String? = null,
    @SerialName("artist_mbids") val artistMbids: List<String>? = null,
    val artists: List<ListenBrainzArtist> = emptyList(),
    @SerialName("caa_id") val caaId: Long? = null,
    @SerialName("caa_release_mbid") val caaReleaseMbid: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzTopReleases(
    val releases: List<ListenBrainzTopRelease> = emptyList(),
    val count: Int = 0,
    val offset: Int = 0,
    val range: String = "",
    @SerialName("total_release_count") val totalCount: Int = 0,
    @SerialName("user_id") val userName: String? = null,
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("to_ts") val toTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzTopReleaseGroup(
    @SerialName("release_group_name") val releaseGroupName: String,
    @SerialName("artist_name") val artistName: String,
    @SerialName("listen_count") val listenCount: Long,
    @SerialName("release_group_mbid") val releaseGroupMbid: String? = null,
    @SerialName("artist_mbids") val artistMbids: List<String>? = null,
    val artists: List<ListenBrainzArtist> = emptyList(),
    @SerialName("caa_id") val caaId: Long? = null,
    @SerialName("caa_release_mbid") val caaReleaseMbid: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzTopReleaseGroups(
    @SerialName("release_groups") val releaseGroups: List<ListenBrainzTopReleaseGroup> = emptyList(),
    val count: Int = 0,
    val offset: Int = 0,
    val range: String = "",
    @SerialName("total_release_group_count") val totalCount: Int = 0,
    @SerialName("user_id") val userName: String? = null,
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("to_ts") val toTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzTopRecording(
    @SerialName("track_name") val trackName: String,
    @SerialName("artist_name") val artistName: String,
    @SerialName("listen_count") val listenCount: Long,
    @SerialName("release_name") val releaseName: String? = null,
    @SerialName("recording_mbid") val recordingMbid: String? = null,
    @SerialName("artist_mbids") val artistMbids: List<String>? = null,
    val artists: List<ListenBrainzArtist> = emptyList(),
    @SerialName("caa_id") val caaId: Long? = null,
    @SerialName("caa_release_mbid") val caaReleaseMbid: String? = null,
    @SerialName("release_mbid") val releaseMbid: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzTopRecordings(
    val recordings: List<ListenBrainzTopRecording> = emptyList(),
    val count: Int = 0,
    val offset: Int = 0,
    val range: String = "",
    @SerialName("total_recording_count") val totalCount: Int = 0,
    @SerialName("user_id") val userName: String? = null,
    @SerialName("from_ts") val fromTs: Long? = null,
    @SerialName("to_ts") val toTs: Long? = null,
    @SerialName("last_updated") val lastUpdated: Long? = null,
)
