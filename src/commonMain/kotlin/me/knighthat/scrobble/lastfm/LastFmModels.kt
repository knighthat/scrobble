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

import io.ktor.util.logging.KtorSimpleLogger
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer
import kotlinx.serialization.json.decodeFromJsonElement
import me.knighthat.scrobble.ExperimentalScrobbleApi

private val LOGGER = KtorSimpleLogger("LastFm")

// Last.fm gives numbers as text
private val JSON = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    isLenient = true
}

/**
 * Reads an answer, or what is at [field] of it, into [T]. Last.fm writes a blank text for what it
 * doesn't have, even where an object or a list belongs. One that can't be read is refused.
 */
@OptIn(ExperimentalScrobbleApi::class)
internal inline fun <reified T> LastFmAnswer<JsonObject>.read(field: String? = null): LastFmAnswer<T> =
    when (this) {
        is LastFmAnswer.Success -> try {
            val part = if (field == null) body else body.getValue(field)
            val given = if (part.isBlankText()) JsonObject(emptyMap()) else part.withoutBlanks()
            LastFmAnswer.Success(JSON.decodeFromJsonElement<T>(given))
        } catch (e: Exception) {
            LOGGER.warn("Couldn't read an answer", e)
            LastFmAnswer.Refused(200)
        }

        is LastFmAnswer.Refused -> this
        LastFmAnswer.Unreachable -> LastFmAnswer.Unreachable
    }

/** For what only says it was done. */
@OptIn(ExperimentalScrobbleApi::class)
internal fun LastFmAnswer<JsonObject>.done(): LastFmAnswer<Unit> =
    when (this) {
        is LastFmAnswer.Success -> LastFmAnswer.Success(Unit)
        is LastFmAnswer.Refused -> this
        LastFmAnswer.Unreachable -> LastFmAnswer.Unreachable
    }

internal fun JsonElement.isBlankText(): Boolean =
    this is JsonPrimitive && isString && content.isBlank()

internal fun JsonElement.withoutBlanks(): JsonElement =
    when (this) {
        is JsonObject -> JsonObject(
            filterValues { !it.isBlankText() }.mapValues { it.value.withoutBlanks() }
        )

        is JsonArray -> JsonArray(map { it.withoutBlanks() })
        else -> this
    }

/** Last.fm gives a list of one as the one. */
internal class OneOrMany<T>(element: KSerializer<T>) :
    JsonTransformingSerializer<List<T>>(ListSerializer(element)) {

    override fun transformDeserialize(element: JsonElement): JsonElement =
        element as? JsonArray ?: JsonArray(listOf(element))
}

/** Which part of a long list an answer is. */
@ExperimentalScrobbleApi
@Serializable
data class LastFmPage(
    val page: Int = 1,
    val perPage: Int = 0,
    val totalPages: Int = 0,
    val total: Int = 0,
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmImage(
    val size: String = "",
    @SerialName("#text") val url: String = "",
)

/** @property uts in seconds since 1970 */
@ExperimentalScrobbleApi
@Serializable
data class LastFmDate(val uts: Long)

/** @property mbid empty when Last.fm has none */
@OptIn(ExperimentalSerializationApi::class)
@ExperimentalScrobbleApi
@Serializable
data class LastFmArtistRef(
    // Which of the two it is depends on the method
    @JsonNames("#text") val name: String = "",
    val mbid: String = "",
    val url: String = "",
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmAlbumRef(
    @SerialName("#text") val name: String = "",
    val mbid: String = "",
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmRank(val rank: Int = 0)

@ExperimentalScrobbleApi
@Serializable
data class LastFmPlayState(val nowplaying: Boolean = false)

/**
 * @property date when it was played, `null` for the song playing now
 * @property loved "1" or "0", only given when asked for with `extended`
 */
@ExperimentalScrobbleApi
@Serializable
data class LastFmPlayedTrack(
    val name: String,
    val artist: LastFmArtistRef,
    val album: LastFmAlbumRef? = null,
    val mbid: String = "",
    val url: String = "",
    val date: LastFmDate? = null,
    val loved: String? = null,
    @Serializable(with = OneOrMany::class) val image: List<LastFmImage> = emptyList(),
    @SerialName("@attr") val state: LastFmPlayState? = null,
) {

    val isNowPlaying: Boolean get() = state?.nowplaying == true
}

@ExperimentalScrobbleApi
@Serializable
data class LastFmRecentTracks(
    @Serializable(with = OneOrMany::class)
    @SerialName("track") val tracks: List<LastFmPlayedTrack> = emptyList(),
    @SerialName("@attr") val page: LastFmPage = LastFmPage(),
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmLovedTrack(
    val name: String,
    val artist: LastFmArtistRef,
    val mbid: String = "",
    val url: String = "",
    val date: LastFmDate? = null,
    @Serializable(with = OneOrMany::class) val image: List<LastFmImage> = emptyList(),
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmLovedTracks(
    @Serializable(with = OneOrMany::class)
    @SerialName("track") val tracks: List<LastFmLovedTrack> = emptyList(),
    @SerialName("@attr") val page: LastFmPage = LastFmPage(),
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTopArtist(
    val name: String,
    val playcount: Long = 0,
    val mbid: String = "",
    val url: String = "",
    @Serializable(with = OneOrMany::class) val image: List<LastFmImage> = emptyList(),
    @SerialName("@attr") val position: LastFmRank = LastFmRank(),
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTopArtists(
    @Serializable(with = OneOrMany::class)
    @SerialName("artist") val artists: List<LastFmTopArtist> = emptyList(),
    @SerialName("@attr") val page: LastFmPage = LastFmPage(),
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTopAlbum(
    val name: String,
    val artist: LastFmArtistRef,
    val playcount: Long = 0,
    val mbid: String = "",
    val url: String = "",
    @Serializable(with = OneOrMany::class) val image: List<LastFmImage> = emptyList(),
    @SerialName("@attr") val position: LastFmRank = LastFmRank(),
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTopAlbums(
    @Serializable(with = OneOrMany::class)
    @SerialName("album") val albums: List<LastFmTopAlbum> = emptyList(),
    @SerialName("@attr") val page: LastFmPage = LastFmPage(),
)

/** @property duration in seconds, 0 when not known */
@ExperimentalScrobbleApi
@Serializable
data class LastFmTopTrack(
    val name: String,
    val artist: LastFmArtistRef,
    val playcount: Long = 0,
    val duration: Int = 0,
    val mbid: String = "",
    val url: String = "",
    @Serializable(with = OneOrMany::class) val image: List<LastFmImage> = emptyList(),
    @SerialName("@attr") val position: LastFmRank = LastFmRank(),
)

@ExperimentalScrobbleApi
@Serializable
data class LastFmTopTracks(
    @Serializable(with = OneOrMany::class)
    @SerialName("track") val tracks: List<LastFmTopTrack> = emptyList(),
    @SerialName("@attr") val page: LastFmPage = LastFmPage(),
)
