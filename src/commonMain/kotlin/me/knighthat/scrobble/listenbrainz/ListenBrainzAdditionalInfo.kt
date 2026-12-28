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

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import me.knighthat.scrobble.ExperimentalScrobbleApi

/** Every app fills these its own way, what doesn't fit is left out instead of failing. */
internal open class Tolerant<T : Any>(private val serializer: KSerializer<T>) : KSerializer<T?> {

    override val descriptor: SerialDescriptor = serializer.descriptor

    override fun deserialize(decoder: Decoder): T? {
        val json = decoder as JsonDecoder
        val element = json.decodeJsonElement()
        return runCatching { json.json.decodeFromJsonElement(serializer, element) }.getOrNull()
    }

    override fun serialize(encoder: Encoder, value: T?) {
        if (value != null) encoder.encodeSerializableValue(serializer, value)
    }
}

internal object TolerantText : Tolerant<String>(String.serializer())

internal object TolerantNumber : Tolerant<Long>(Long.serializer())

internal object TolerantTexts : Tolerant<List<String>>(ListSerializer(String.serializer()))

/** What the app that sent a listen added to it, the best known of it. */
@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzAdditionalInfo(
    @Serializable(with = TolerantNumber::class)
    @SerialName("duration_ms") val durationMs: Long? = null,
    @Serializable(with = TolerantNumber::class) val duration: Long? = null,
    @Serializable(with = TolerantText::class)
    @SerialName("tracknumber") val trackNumber: String? = null,
    @Serializable(with = TolerantText::class)
    @SerialName("recording_mbid") val recordingMbid: String? = null,
    @Serializable(with = TolerantText::class)
    @SerialName("release_mbid") val releaseMbid: String? = null,
    @Serializable(with = TolerantText::class)
    @SerialName("release_group_mbid") val releaseGroupMbid: String? = null,
    @Serializable(with = TolerantTexts::class)
    @SerialName("artist_mbids") val artistMbids: List<String>? = null,
    @Serializable(with = TolerantText::class) val isrc: String? = null,
    @Serializable(with = TolerantText::class)
    @SerialName("media_player") val mediaPlayer: String? = null,
    @Serializable(with = TolerantText::class)
    @SerialName("submission_client") val submissionClient: String? = null,
    @Serializable(with = TolerantText::class)
    @SerialName("music_service") val musicService: String? = null,
    @Serializable(with = TolerantText::class)
    @SerialName("origin_url") val originUrl: String? = null,
    @Serializable(with = TolerantText::class)
    @SerialName("recording_msid") val recordingMsid: String? = null,
    @Serializable(with = TolerantTexts::class)
    @SerialName("artist_names") val artistNames: List<String>? = null,
    @Serializable(with = TolerantText::class)
    @SerialName("submission_client_version") val submissionClientVersion: String? = null,
)
