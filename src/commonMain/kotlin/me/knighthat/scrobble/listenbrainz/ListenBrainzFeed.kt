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

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonContentPolymorphicSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import me.knighthat.scrobble.ExperimentalScrobbleApi

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzFeed(
    val count: Long? = null,
    @SerialName("user_id") val userId: String? = null,
    val events: List<ListenBrainzFeedEvent> = emptyList(),
)

/**
 * Something on a user's timeline. A `when` over it covers every kind ListenBrainz has, and
 * [Unknown] for those it adds later.
 *
 * [id] is what hides, deletes and thanks take. Listens and follows have none.
 * [created] is in seconds since 1970.
 */
@ExperimentalScrobbleApi
@Serializable(with = FeedEventSerializer::class)
sealed interface ListenBrainzFeedEvent {
    val eventType: String
    val id: Long?
    val userName: String?
    val created: Long?
    val hidden: Boolean

    @Serializable
    data class Listen(
        @SerialName("event_type") override val eventType: String = "listen",
        override val id: Long? = null,
        @SerialName("user_name") override val userName: String? = null,
        override val created: Long? = null,
        override val hidden: Boolean = false,
        /** Only given for the listens of similar users. */
        val similarity: Double? = null,
        val metadata: ListenBrainzFeedTrack? = null,
    ) : ListenBrainzFeedEvent

    /** A song recommended to all followers. */
    @Serializable
    data class Recommendation(
        @SerialName("event_type") override val eventType: String = "recording_recommendation",
        override val id: Long? = null,
        @SerialName("user_name") override val userName: String? = null,
        override val created: Long? = null,
        override val hidden: Boolean = false,
        val metadata: ListenBrainzFeedTrack? = null,
    ) : ListenBrainzFeedEvent

    /** A song recommended to chosen followers. */
    @Serializable
    data class PersonalRecommendation(
        @SerialName("event_type") override val eventType: String = "personal_recording_recommendation",
        override val id: Long? = null,
        @SerialName("user_name") override val userName: String? = null,
        override val created: Long? = null,
        override val hidden: Boolean = false,
        val metadata: ListenBrainzFeedPersonalTrack? = null,
    ) : ListenBrainzFeedEvent

    @Serializable
    data class Pin(
        @SerialName("event_type") override val eventType: String = "recording_pin",
        override val id: Long? = null,
        @SerialName("user_name") override val userName: String? = null,
        override val created: Long? = null,
        override val hidden: Boolean = false,
        val metadata: ListenBrainzFeedPin? = null,
    ) : ListenBrainzFeedEvent

    @Serializable
    data class Follow(
        @SerialName("event_type") override val eventType: String = "follow",
        override val id: Long? = null,
        @SerialName("user_name") override val userName: String? = null,
        override val created: Long? = null,
        override val hidden: Boolean = false,
        val metadata: ListenBrainzFeedFollow? = null,
    ) : ListenBrainzFeedEvent

    @Serializable
    data class Review(
        @SerialName("event_type") override val eventType: String = "critiquebrainz_review",
        override val id: Long? = null,
        @SerialName("user_name") override val userName: String? = null,
        override val created: Long? = null,
        override val hidden: Boolean = false,
        val metadata: ListenBrainzFeedReview? = null,
    ) : ListenBrainzFeedEvent

    @Serializable
    data class Notification(
        @SerialName("event_type") override val eventType: String = "notification",
        override val id: Long? = null,
        @SerialName("user_name") override val userName: String? = null,
        override val created: Long? = null,
        override val hidden: Boolean = false,
        val metadata: ListenBrainzFeedNotification? = null,
    ) : ListenBrainzFeedEvent

    @Serializable
    data class Thanks(
        @SerialName("event_type") override val eventType: String = "thanks",
        override val id: Long? = null,
        @SerialName("user_name") override val userName: String? = null,
        override val created: Long? = null,
        override val hidden: Boolean = false,
        val metadata: ListenBrainzFeedThanks? = null,
    ) : ListenBrainzFeedEvent

    /** A kind this library doesn't know yet, what it holds is left out. */
    @Serializable
    data class Unknown(
        @SerialName("event_type") override val eventType: String = "",
        override val id: Long? = null,
        @SerialName("user_name") override val userName: String? = null,
        override val created: Long? = null,
        override val hidden: Boolean = false,
    ) : ListenBrainzFeedEvent
}

@OptIn(ExperimentalScrobbleApi::class)
internal object FeedEventSerializer :
    JsonContentPolymorphicSerializer<ListenBrainzFeedEvent>(ListenBrainzFeedEvent::class) {

    override fun selectDeserializer(element: JsonElement): DeserializationStrategy<ListenBrainzFeedEvent> =
        when (((element as? JsonObject)?.get("event_type") as? JsonPrimitive)?.content) {
            "listen" -> ListenBrainzFeedEvent.Listen.serializer()
            "recording_recommendation" -> ListenBrainzFeedEvent.Recommendation.serializer()
            "personal_recording_recommendation" -> ListenBrainzFeedEvent.PersonalRecommendation.serializer()
            "recording_pin" -> ListenBrainzFeedEvent.Pin.serializer()
            "follow" -> ListenBrainzFeedEvent.Follow.serializer()
            "critiquebrainz_review" -> ListenBrainzFeedEvent.Review.serializer()
            "notification" -> ListenBrainzFeedEvent.Notification.serializer()
            "thanks" -> ListenBrainzFeedEvent.Thanks.serializer()
            else -> ListenBrainzFeedEvent.Unknown.serializer()
        }
}

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzFeedTrack(
    @SerialName("track_metadata") val track: ListenBrainzTrackMetadata? = null,
    @SerialName("user_name") val userName: String? = null,
    @SerialName("listened_at") val listenedAt: Long? = null,
    @SerialName("inserted_at") val insertedAt: Long? = null,
    @SerialName("playing_now") val playingNow: Boolean? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzFeedPersonalTrack(
    @SerialName("track_metadata") val track: ListenBrainzTrackMetadata? = null,
    val users: List<String> = emptyList(),
    @SerialName("blurb_content") val blurbContent: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzFeedPin(
    @SerialName("track_metadata") val track: ListenBrainzTrackMetadata? = null,
    @SerialName("user_name") val userName: String? = null,
    @SerialName("blurb_content") val blurbContent: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzFeedFollow(
    /** The one who follows. */
    @SerialName("user_name_0") val follower: String? = null,
    /** The one followed. */
    @SerialName("user_name_1") val followed: String? = null,
    @SerialName("relationship_type") val relationshipType: String? = null,
    val created: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzFeedReview(
    @SerialName("user_name") val userName: String? = null,
    @SerialName("entity_id") val entityId: String? = null,
    @SerialName("entity_type") val entityType: String? = null,
    @SerialName("entity_name") val entityName: String? = null,
    val rating: Long? = null,
    val text: String? = null,
    @SerialName("review_mbid") val reviewMbid: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzFeedNotification(
    val message: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzFeedThanks(
    @SerialName("original_event_id") val originalEventId: Long? = null,
    @SerialName("original_event_type") val originalEventType: String? = null,
    @SerialName("blurb_content") val blurbContent: String? = null,
    @SerialName("thanker_username") val thankerUsername: String? = null,
    @SerialName("thankee_username") val thankeeUsername: String? = null,
    val created: Long? = null,
)

/**
 * An event as answered to the one who just posted it. It holds what was posted, not what
 * the feed shows of it.
 */
@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPostedEvent<M>(
    val id: Long? = null,
    @SerialName("event_type") val eventType: String? = null,
    @SerialName("user_name") val userName: String? = null,
    val created: Long? = null,
    val metadata: M? = null,
    @SerialName("user_id") val userId: Long? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPostedRecommendation(
    @SerialName("recording_mbid") val recordingMbid: String? = null,
    @SerialName("recording_msid") val recordingMsid: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPostedPersonalRecommendation(
    @SerialName("recording_mbid") val recordingMbid: String? = null,
    @SerialName("recording_msid") val recordingMsid: String? = null,
    val users: List<String> = emptyList(),
    @SerialName("blurb_content") val blurbContent: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPostedNotification(
    val creator: String? = null,
    val message: String? = null,
)

@ExperimentalScrobbleApi
@Serializable
data class ListenBrainzPostedReview(
    @SerialName("review_id") val reviewId: String? = null,
    @SerialName("entity_id") val entityId: String? = null,
    @SerialName("entity_name") val entityName: String? = null,
)
