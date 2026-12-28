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

import kotlin.time.Duration
import me.knighthat.scrobble.ExperimentalScrobbleApi

/** What ListenBrainz answered. */
@ExperimentalScrobbleApi
sealed interface ListenBrainzAnswer<out T> {

    data class Success<out T>(val status: Int, val body: T) : ListenBrainzAnswer<T>

    /** An answer came that isn't a success. @property error what it says is wrong */
    data class Refused(val status: Int, val error: String? = null) : ListenBrainzAnswer<Nothing>

    /** Too many requests, none should be made for [retryAfter]. */
    data class RateLimited(val retryAfter: Duration) : ListenBrainzAnswer<Nothing>

    /** No answer came. */
    data object Unreachable : ListenBrainzAnswer<Nothing>
}

/** An answer as it came, before it is read into a type. */
internal class ListenBrainzBody(val bytes: ByteArray) {

    val text: String get() = bytes.decodeToString()
}

/** A song to find the MusicBrainz IDs of. */
@ExperimentalScrobbleApi
data class ListenBrainzLookup(
    val artist: String,
    val recording: String,
    val release: String? = null,
)
