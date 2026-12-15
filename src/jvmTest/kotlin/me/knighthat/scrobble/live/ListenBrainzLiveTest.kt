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

package me.knighthat.scrobble.live

import io.ktor.client.HttpClient
import kotlinx.coroutines.runBlocking
import me.knighthat.scrobble.FakeStorage
import me.knighthat.scrobble.QueuedListen
import me.knighthat.scrobble.SendResult
import me.knighthat.scrobble.SignInResult
import me.knighthat.scrobble.listenbrainz.Listen
import me.knighthat.scrobble.listenbrainz.ListenBrainzClient
import me.knighthat.scrobble.listenbrainz.ListenBrainzScrobbler
import me.knighthat.scrobble.listenbrainz.ListenBrainzService
import me.knighthat.scrobble.listenbrainz.ListenType
import me.knighthat.scrobble.listenbrainz.SubmitResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.fail
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Needs `LISTENBRAINZ_TOKEN`, a test account's user token. */
class ListenBrainzLiveTest {

    private val http = HttpClient()
    private val client = ListenBrainzClient(http, LIVE_CLIENT_INFO)

    private fun scrobbler(scope: kotlinx.coroutines.CoroutineScope) =
        ListenBrainzScrobbler(client, FakeStorage(), { _, _ -> }, scope, kotlin.time.TimeSource.Monotonic)

    @Test
    fun aRealTokenSignsIn() = runBlocking<Unit> {
        val [token] = require("LISTENBRAINZ_TOKEN")
        val scope = newScope()

        val result = scrobbler(scope).signIn(token)

        scope.close()
        if (result !is SignInResult.Success)
            fail("Got $result. ${http.probe("https://api.listenbrainz.org/1/validate-token")}")
        env("LISTENBRAINZ_USER")?.let { assertEquals(it, result.userName) }
    }

    @Test
    fun aMadeUpTokenIsInvalid() = runBlocking<Unit> {
        // Needs no token, but it only runs for someone who set up the live tests
        require("LISTENBRAINZ_TOKEN")
        val scope = newScope()

        val result = scrobbler(scope).signIn("00000000-0000-0000-0000-000000000000")

        scope.close()
        assertEquals(SignInResult.Invalid, result)
    }

    @Test
    fun theSongPlayingNowIsAccepted() = runBlocking<Unit> {
        val [token] = require("LISTENBRAINZ_TOKEN")

        val result = client.submit(
            token,
            ListenType.PLAYING_NOW,
            listOf(Listen("Scrobble library", "Live test", duration = 200.seconds)),
        )

        assertEquals(SubmitResult.Accepted, result)
    }

    @Test
    fun aListenIsAccepted() = runBlocking<Unit> {
        val [token] = require("LISTENBRAINZ_TOKEN")
        requireSubmitting()
        val user = env("LISTENBRAINZ_USER").orEmpty()

        val result = ListenBrainzService(client).submit(
            token,
            listOf(
                QueuedListen(
                    user = user,
                    listenedAt = (Clock.System.now() - 5.minutes).epochSeconds,
                    track = "Live test",
                    artist = "Scrobble library",
                    album = "Tests",
                    durationMs = 200_000,
                )
            ),
        )

        assertEquals(SendResult.Accepted, result)
    }
}
