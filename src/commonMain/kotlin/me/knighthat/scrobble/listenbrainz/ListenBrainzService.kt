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

import io.ktor.http.HttpStatusCode
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import me.knighthat.scrobble.ExperimentalScrobbleApi
import me.knighthat.scrobble.QueuedListen
import me.knighthat.scrobble.ScrobbleService
import me.knighthat.scrobble.SendResult
import me.knighthat.scrobble.Track

private const val BATCH_SIZE = 100

/** ListenBrainz, where a song is sent with everyone credited as one text. */
@OptIn(ExperimentalScrobbleApi::class)
internal class ListenBrainzService(private val listenBrainz: ListenBrainz) : ScrobbleService {

    override val batchSize: Int = BATCH_SIZE

    /** A clock this far off, the server would refuse the listen. */
    override fun accepts(track: Track, startedAt: Instant): Boolean =
        startedAt >= Listen.EARLIEST

    override suspend fun nowPlaying(token: String, track: Track): SendResult {
        val listen = ListenBrainzSubmission(
            track.artist,
            track.title,
            release = track.album,
            duration = track.duration,
        )
        return send(token, ListenBrainzListenType.PlayingNow, listOf(listen))
    }

    override suspend fun submit(token: String, listens: List<QueuedListen>): SendResult =
        send(
            token,
            if (listens.size == 1) ListenBrainzListenType.Single else ListenBrainzListenType.Import,
            listens.map {
                ListenBrainzSubmission(
                    artist = it.artist,
                    track = it.track,
                    listenedAt = Instant.fromEpochSeconds(it.listenedAt),
                    release = it.album,
                    duration = it.durationMs?.milliseconds,
                )
            },
        )

    private suspend fun send(
        token: String,
        type: ListenBrainzListenType,
        listens: List<ListenBrainzSubmission>,
    ): SendResult =
        when (val answer = listenBrainz.users.submitListens(token, type, listens)) {
            is ListenBrainzAnswer.Success -> SendResult.Accepted
            is ListenBrainzAnswer.RateLimited -> SendResult.RateLimited
            ListenBrainzAnswer.Unreachable -> SendResult.Unreachable
            is ListenBrainzAnswer.Refused -> when (answer.status) {
                // The same status for both, only the text tells them apart
                HttpStatusCode.Unauthorized.value ->
                    if (answer.error?.contains("verified email", ignoreCase = true) == true)
                        SendResult.EmailNotVerified
                    else
                        SendResult.SignInRejected

                HttpStatusCode.BadRequest.value -> SendResult.Rejected
                else -> SendResult.Refused(answer.status)
            }
        }
}
