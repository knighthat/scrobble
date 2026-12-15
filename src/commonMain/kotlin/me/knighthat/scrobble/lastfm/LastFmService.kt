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

import me.knighthat.scrobble.QueuedListen
import me.knighthat.scrobble.ScrobbleService
import me.knighthat.scrobble.ScrobbleTrack
import me.knighthat.scrobble.SendResult
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Last.fm counts only songs longer than this. */
private val SHORTEST_SCROBBLE = 30.seconds

/**
 * Last.fm, where a song is counted for one artist, its first.
 *
 * @param primaryArtist the artist a song is counted for, [ScrobbleTrack.firstArtist] by default,
 * else every artist as one text
 */
class LastFmService(
    private val client: LastFmClient,
    private val primaryArtist: suspend (ScrobbleTrack) -> String = { track ->
        track.firstArtist?.takeIf { it.isNotBlank() } ?: track.artist
    },
) : ScrobbleService {

    override val batchSize: Int = LastFmClient.MAX_SCROBBLES

    override suspend fun artistOf(track: ScrobbleTrack): String = primaryArtist(track)

    override fun accepts(track: ScrobbleTrack, startedAt: Instant): Boolean =
        track.duration?.let { it > SHORTEST_SCROBBLE } ?: true

    override suspend fun nowPlaying(token: String, track: ScrobbleTrack): SendResult {
        val playing = LastFmTrack(track.artist, track.title, track.album, track.duration)
        return client.updateNowPlaying(token, playing).toSendResult()
    }

    override suspend fun submit(token: String, listens: List<QueuedListen>): SendResult =
        client.scrobble(
            token,
            listens.map {
                LastFmTrack(
                    artist = it.artist,
                    title = it.track,
                    album = it.album,
                    duration = it.durationMs?.milliseconds,
                    startedAt = Instant.fromEpochSeconds(it.listenedAt),
                )
            }
        ).toSendResult()

    private fun LastFmResult.toSendResult(): SendResult = when (this) {
        LastFmResult.Accepted -> SendResult.Accepted
        LastFmResult.SessionRejected -> SendResult.SignInRejected
        LastFmResult.Rejected -> SendResult.Rejected
        LastFmResult.RateLimited -> SendResult.RateLimited
        LastFmResult.Unreachable -> SendResult.Unreachable
        is LastFmResult.Refused -> SendResult.Refused
    }
}
