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

package me.knighthat.scrobble

import kotlin.time.Instant

/** What became of listens sent to a service. */
internal sealed interface SendResult {

    data object Accepted : SendResult

    /** The sign in no longer works. */
    data object SignInRejected : SendResult

    /** The account has no verified email address, so the service takes nothing from it. */
    data object EmailNotVerified : SendResult

    /** The service can't read what was sent, sending it again won't help. */
    data object Rejected : SendResult

    data object RateLimited : SendResult

    /** No answer came. */
    data object Unreachable : SendResult

    /** An answer came that isn't one of the above, like a server error. */
    data class Refused(val code: Int? = null) : SendResult
}

/** One listening history service, as [QueuedSender] sends to it. */
internal interface ScrobbleService {

    /** Most listens one [submit] takes. */
    val batchSize: Int

    /** The artist [track] is sent with. */
    suspend fun artistOf(track: Track): String = track.artist

    /** Whether the service counts a listen of [track] that began at [startedAt]. */
    fun accepts(track: Track, startedAt: Instant): Boolean = true

    /** Says [track] started playing, [token] signs it. */
    suspend fun nowPlaying(token: String, track: Track): SendResult

    /** Sends [listens], [batchSize] at most, [token] signs them. */
    suspend fun submit(token: String, listens: List<QueuedListen>): SendResult
}
