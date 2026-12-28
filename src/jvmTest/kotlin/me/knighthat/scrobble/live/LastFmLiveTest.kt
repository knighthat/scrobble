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

@file:OptIn(me.knighthat.scrobble.ExperimentalScrobbleApi::class)

package me.knighthat.scrobble.live

import me.knighthat.scrobble.LastFm
import me.knighthat.scrobble.lastfm.LastFmAnswer
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import me.knighthat.scrobble.FakeStorage
import me.knighthat.scrobble.QueuedListen
import me.knighthat.scrobble.SendResult
import me.knighthat.scrobble.SignInResult
import me.knighthat.scrobble.lastfm.LastFmService
import me.knighthat.scrobble.lastfm.SessionResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Needs `LASTFM_API_KEY` and `LASTFM_API_SECRET`, and for most tests `LASTFM_SESSION_KEY`, the
 * key of a test account that let the app in. `LASTFM_USER` is that account's name, for the tests
 * that sign in with it.
 */
class LastFmLiveTest {

    private val http = HttpClient()

    private fun lastFm(key: String, secret: String, scope: CoroutineScope? = null) =
        LastFm(key, secret, LIVE_CLIENT_INFO) {
            httpClient = http
            storage = FakeStorage()
            this.scope = scope
        }

    @Test
    fun aRealSessionKeySignsIn() = runBlocking<Unit> {
        val [key, secret, session] = require("LASTFM_API_KEY", "LASTFM_API_SECRET", "LASTFM_SESSION_KEY")
        val scope = newScope()

        val result = lastFm(key, secret, scope).signIn(session)

        scope.close()
        if (result !is SignInResult.Success)
            fail("Got $result. ${http.probe("https://ws.audioscrobbler.com/2.0/")}")
        env("LASTFM_USER")?.let { assertEquals(it, result.userName) }
    }

    @Test
    fun aMadeUpSessionKeyIsInvalid() = runBlocking<Unit> {
        val [key, secret] = require("LASTFM_API_KEY", "LASTFM_API_SECRET")
        val scope = newScope()

        val result = lastFm(key, secret, scope).signIn("0".repeat(32))

        scope.close()
        assertEquals(SignInResult.Invalid, result)
    }

    @Test
    fun aRealSessionKeySignsInWithItsName() = runBlocking<Unit> {
        val [key, secret, session, user] =
            require("LASTFM_API_KEY", "LASTFM_API_SECRET", "LASTFM_SESSION_KEY", "LASTFM_USER")
        val scope = newScope()

        val result = lastFm(key, secret, scope).signIn(user, session)

        scope.close()
        assertEquals(SignInResult.Success(user), result)
    }

    @Test
    fun aMadeUpSessionKeyIsRejectedWhenSendingASong() = runBlocking<Unit> {
        val [key, secret] = require("LASTFM_API_KEY", "LASTFM_API_SECRET")

        val result = lastFm(key, secret).track.updateNowPlaying(
            "0".repeat(32),
            "Scrobble library",
            "Live test",
        )

        assertEquals(LastFmAnswer.Refused(9), result)
    }

    @Test
    fun aMadeUpTokenIsRefusedForItself() = runBlocking<Unit> {
        val [key, secret] = require("LASTFM_API_KEY", "LASTFM_API_SECRET")

        val result = lastFm(key, secret).auth.getSession("0".repeat(32))

        // Not for the app's key (10) or the signature (13), which would be a bug here
        assertTrue(result is SessionResult.Refused, "Got $result")
        assertTrue(result.code !in setOf(10, 13), "Last.fm answered with error ${result.code}")
    }

    @Test
    fun theSongPlayingNowIsAccepted() = runBlocking<Unit> {
        val [key, secret, session] = require("LASTFM_API_KEY", "LASTFM_API_SECRET", "LASTFM_SESSION_KEY")

        val result = lastFm(key, secret).track.updateNowPlaying(
            session,
            "Scrobble library",
            "Live test",
            "Tests",
            200.seconds,
        )

        assertTrue(result is LastFmAnswer.Success, "Got $result")
    }

    @Test
    fun aSongIsAccepted() = runBlocking<Unit> {
        val [key, secret, session] = require("LASTFM_API_KEY", "LASTFM_API_SECRET", "LASTFM_SESSION_KEY")
        requireSubmitting()

        val result = LastFmService(lastFm(key, secret)).submit(
            session,
            listOf(
                QueuedListen(
                    user = env("LASTFM_USER").orEmpty(),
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
