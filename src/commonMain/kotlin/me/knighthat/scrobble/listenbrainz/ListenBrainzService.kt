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

import me.knighthat.scrobble.QueuedListen
import me.knighthat.scrobble.ScrobbleService
import me.knighthat.scrobble.SendResult
import me.knighthat.scrobble.Track
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/** Most waiting listens sent in one request, well under what ListenBrainz takes. */
private const val BATCH_SIZE = 100

/** ListenBrainz, where a song is sent with everyone credited as one text. */
internal class ListenBrainzService(private val client: ListenBrainzClient) : ScrobbleService {

    override val batchSize: Int = BATCH_SIZE

    /** A clock this far off, the server would refuse the listen. */
    override fun accepts(track: Track, startedAt: Instant): Boolean =
        startedAt >= Listen.EARLIEST

    override suspend fun nowPlaying(token: String, track: Track): SendResult {
        val listen = Listen(track.artist, track.title, track.album, track.duration)
        return client.submit(token, ListenType.PLAYING_NOW, listOf(listen)).toSendResult()
    }

    override suspend fun submit(token: String, listens: List<QueuedListen>): SendResult {
        val type = if (listens.size == 1) ListenType.SINGLE else ListenType.IMPORT
        return client.submit(
            token,
            type,
            listens.map {
                Listen(
                    artist = it.artist,
                    track = it.track,
                    release = it.album,
                    duration = it.durationMs?.milliseconds,
                    listenedAt = Instant.fromEpochSeconds(it.listenedAt),
                )
            }
        ).toSendResult()
    }

    private fun SubmitResult.toSendResult(): SendResult = when (this) {
        SubmitResult.Accepted -> SendResult.Accepted
        SubmitResult.InvalidToken -> SendResult.SignInRejected
        SubmitResult.EmailNotVerified -> SendResult.EmailNotVerified
        SubmitResult.Rejected -> SendResult.Rejected
        is SubmitResult.RateLimited -> SendResult.RateLimited
        SubmitResult.Unreachable -> SendResult.Unreachable
        is SubmitResult.Refused -> SendResult.Refused
    }
}
