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

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.knighthat.scrobble.listenbrainz.ListenBrainzClient
import me.knighthat.scrobble.listenbrainz.ListenBrainzScrobbler
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** What [BaseScrobbler] does on its own, as ListenBrainz. */
@OptIn(ExperimentalCoroutinesApi::class)
class BaseScrobblerTest {

    private val storage = FakeStorage()
    private val sent = mutableListOf<String>()
    private var status = HttpStatusCode.OK
    private var checkStatus = HttpStatusCode.OK

    private val track = Track("Aurora", "Neon Coast", duration = 200.seconds)
    private val next = Track("Tides", "Neon Coast", duration = 200.seconds)

    private fun TestScope.scrobbler(): ListenBrainzScrobbler {
        val engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = StandardTestDispatcher(testScheduler)
                addHandler { request ->
                    val body = (request.body as? TextContent)?.text
                    if (body == null)
                        respond("""{"valid":true,"user_name":"coast"}""", checkStatus)
                    else {
                        sent += body
                        respond("""{"status":"ok"}""", status)
                    }
                }
            }
        )
        val client = ListenBrainzClient(
            HttpClient(engine),
            ClientInfo("Player", "1.0", "dev@example.com"),
            minInterval = Duration.ZERO,
        )
        return ListenBrainzScrobbler(client, storage, { _, _ -> }, backgroundScope, testScheduler.timeSource)
    }

    private suspend fun TestScope.signedIn(): ListenBrainzScrobbler =
        scrobbler().also {
            it.signIn(" token ")
            runCurrent()
        }

    private fun TestScope.wait(duration: Duration) {
        advanceTimeBy(duration)
        runCurrent()
    }

    private fun listens() = sent.filter { "\"single\"" in it }

    @Test
    fun aPlayIsAnnouncedThenCountedOnceHalfWasPlayed() = runTest {
        val scrobbler = signedIn()

        scrobbler.play(track)
        scrobbler.playbackChanged(playing = true)
        wait(99.seconds)
        assertEquals(1, sent.count { "playing_now" in it })
        assertEquals(0, listens().size)

        wait(2.seconds)
        assertEquals(1, listens().size)

        wait(200.seconds)
        assertEquals(1, listens().size)
    }

    @Test
    fun aPauseAddsNothing() = runTest {
        val scrobbler = signedIn()

        scrobbler.play(track)
        scrobbler.playbackChanged(playing = true)
        wait(60.seconds)
        scrobbler.playbackChanged(playing = false)
        wait(10.minutes)
        assertEquals(0, listens().size)

        scrobbler.playbackChanged(playing = true)
        wait(41.seconds)
        assertEquals(1, listens().size)
    }

    @Test
    fun theNextSongCountsWithoutAnotherPlaybackChange() = runTest {
        val scrobbler = signedIn()

        scrobbler.play(track)
        scrobbler.playbackChanged(playing = true)
        wait(30.seconds)
        scrobbler.play(next)
        wait(101.seconds)

        assertEquals(1, listens().size)
        assertEquals(true, "Tides" in listens().single())
    }

    @Test
    fun aFailedSendIsTriedAgainLater() = runTest {
        val scrobbler = signedIn()
        status = HttpStatusCode.ServiceUnavailable
        scrobbler.play(track)
        scrobbler.playbackChanged(playing = true)
        wait(101.seconds)
        assertEquals(1, scrobbler.waiting.first())

        wait(5.minutes)
        assertEquals(2, listens().size)
    }

    @Test
    fun afterARestartWaitingListensAreSentOnceSignedInEvenWhenTheTokenCantBeChecked() = runTest {
        val scrobbler = signedIn()
        status = HttpStatusCode.ServiceUnavailable
        scrobbler.play(track)
        scrobbler.playbackChanged(playing = true)
        wait(101.seconds)

        status = HttpStatusCode.OK
        checkStatus = HttpStatusCode.ServiceUnavailable
        val restarted = scrobbler()
        wait(1.seconds)
        assertEquals(null, restarted.user.first())

        assertEquals(SignInResult.Success("coast"), restarted.signIn("token"))
        wait(1.seconds)
        assertEquals(0, restarted.waiting.first())
        assertEquals(2, listens().size)
    }

    @Test
    fun aFirstSignInNeedsTheServer() = runTest {
        checkStatus = HttpStatusCode.ServiceUnavailable

        assertEquals(SignInResult.Refused(503), scrobbler().signIn("token"))
        assertEquals(emptyMap<String, String>(), storage.values)
    }
}
