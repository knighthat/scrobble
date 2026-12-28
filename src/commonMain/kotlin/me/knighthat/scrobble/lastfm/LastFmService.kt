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
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import me.knighthat.scrobble.ExperimentalScrobbleApi
import me.knighthat.scrobble.QueuedListen
import me.knighthat.scrobble.ScrobbleService
import me.knighthat.scrobble.SendResult
import me.knighthat.scrobble.Track

private val LOGGER = KtorSimpleLogger("LastFm")

/** Last.fm counts only songs longer than this. */
private val SHORTEST_SCROBBLE = 30.seconds

/**
 * Last.fm, where a song is counted for one artist, its first.
 *
 * @param primaryArtist the artist a song is counted for, [Track.firstArtist] by default,
 * else every artist as one text
 */
@OptIn(ExperimentalScrobbleApi::class)
internal class LastFmService(
    private val lastFm: LastFm,
    private val primaryArtist: suspend (Track) -> String = { track ->
        track.firstArtist?.takeIf { it.isNotBlank() } ?: track.artist
    },
) : ScrobbleService {

    override val batchSize: Int = LastFmTransport.MAX_SCROBBLES

    override suspend fun artistOf(track: Track): String = primaryArtist(track)

    override fun accepts(track: Track, startedAt: Instant): Boolean =
        track.duration?.let { it > SHORTEST_SCROBBLE } ?: true

    override suspend fun nowPlaying(token: String, track: Track): SendResult =
        lastFm.track
            .updateNowPlaying(token, track.artist, track.title, track.album, track.duration)
            .toSendResult {}

    override suspend fun submit(token: String, listens: List<QueuedListen>): SendResult =
        lastFm.track.scrobble(
            token,
            listens.map {
                LastFmScrobble(
                    artist = it.artist,
                    title = it.track,
                    startedAt = Instant.fromEpochSeconds(it.listenedAt),
                    album = it.album,
                    duration = it.durationMs?.milliseconds,
                )
            },
        ).toSendResult {
            // Last.fm takes a request and may still leave songs out, like ones too old
            val ignored = it.attributes?.ignored ?: 0
            if (ignored > 0) LOGGER.warn("Last.fm ignored $ignored songs")
        }

    private inline fun <T> LastFmAnswer<T>.toSendResult(onAccepted: (T) -> Unit): SendResult =
        when (this) {
            is LastFmAnswer.Success -> {
                onAccepted(body)
                SendResult.Accepted
            }

            LastFmAnswer.Unreachable -> SendResult.Unreachable
            is LastFmAnswer.Refused -> when (code) {
                9 -> SendResult.SignInRejected
                // Parameters or a resource it can't make sense of
                6, 7 -> SendResult.Rejected
                29, 429 -> SendResult.RateLimited
                else -> SendResult.Refused(code)
            }
        }
}
