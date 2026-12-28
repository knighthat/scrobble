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

@file:OptIn(ExperimentalCoroutinesApi::class, ExperimentalScrobbleApi::class)

package me.knighthat.scrobble

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** The queues of the services against a server that is made up, on the clock of the test. */
class ListenQueueTest {

    private val info = ClientInfo("Player", "1.0", "dev@example.com")
    private val storage = FakeStorage()
    private val failures = mutableListOf<SendFailure>()

    /** What ListenBrainz was sent to store. */
    private val submissions = mutableListOf<String>()
    private var isOnline = true
    private var status = HttpStatusCode.OK
    private var answer = """{"status":"ok"}"""

    /** A title that makes ListenBrainz refuse whatever it is sent with. */
    private var unreadable: String? = null

    /** Answers on the test's own thread, so that the clock of the test is the only one. */
    private fun TestScope.engine(handler: MockRequestHandler) = MockEngine(
        MockEngineConfig().apply {
            dispatcher = StandardTestDispatcher(testScheduler)
            addHandler(handler)
        }
    )

    private val listenBrainz: MockRequestHandler = handler@{ request ->
        if (request.url.encodedPath.endsWith("validate-token"))
            return@handler respond("""{"valid":true,"user_name":"coast"}""")

        val body = (request.body as TextContent).text
        val bad = unreadable?.let { it in body } == true
        submissions += body
        respond(answer, if (bad) HttpStatusCode.BadRequest else status)
    }

    private fun TestScope.queue(rules: RetryRules = DefaultRetryRules) = ListenBrainz(info) {
        httpClient = HttpClient(engine(listenBrainz))
        limiter = RequestLimiter(1, Duration.ZERO, 1, testScheduler.timeSource)
        storage = this@ListenQueueTest.storage
        this.rules = RetryRules { this@ListenQueueTest.failures += it; rules.decide(it) }
        network = NetworkStatus { isOnline }
        scope = backgroundScope
    }

    private fun track(title: String) = Track(title, "Neon Coast", duration = 200.seconds)

    private fun at(seconds: Int) = Instant.fromEpochSeconds(1_700_000_000L + seconds)

    /** Lets the queue do what it does on its own, without waiting for a retry. */
    private fun TestScope.settle() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    private suspend fun TestScope.signedIn(rules: RetryRules = DefaultRetryRules) =
        queue(rules).also {
            assertEquals(SignInResult.Success("coast"), it.signIn("token"))
            settle()
        }

    @Test
    fun aListenIsSentAndLeavesTheQueue() = runTest {
        val queue = signedIn()

        queue.scrobble(track("Aurora"), at(0))
        settle()

        assertTrue("Aurora" in submissions.single())
        assertEquals(0, queue.waiting.first())
    }

    @Test
    fun listensMadeOfflineSurviveARestartAndAreSentTogether() = runTest {
        isOnline = false
        val first = signedIn()
        first.scrobble(track("Aurora"), at(0))
        first.scrobble(track("Tides"), at(300))
        settle()
        assertEquals(2, first.waiting.first())
        assertEquals(emptyList<String>(), submissions)

        isOnline = true
        signedIn()

        assertTrue("\"import\"" in submissions.single())
    }

    @Test
    fun whatWasWaitingUnderTheOldScrobblersKeysIsStillSent() = runTest {
        storage.set("Player.listenbrainz.user", "coast")
        storage.set(
            "Player.listenbrainz.listens.default",
            """[{"user":"coast","listenedAt":1700000000,"track":"Old","artist":"Neon Coast"}]""",
        )

        signedIn()

        assertTrue("Old" in submissions.single())
    }

    @Test
    fun aFailedSendIsTriedAgainLater() = runTest {
        val queue = signedIn()
        status = HttpStatusCode.ServiceUnavailable
        queue.scrobble(track("Aurora"), at(0))
        settle()
        assertEquals(1, queue.waiting.first())
        assertEquals(SendFailure(SendFailure.Reason.ServerError, 503, 1, 1), failures.single())

        status = HttpStatusCode.OK
        advanceTimeBy(6.minutes)
        runCurrent()

        assertEquals(2, submissions.size)
        assertEquals(0, queue.waiting.first())
    }

    @Test
    fun theAppCanGiveUpOnAListen() = runTest {
        status = HttpStatusCode.ServiceUnavailable
        val queue = signedIn {
            if (it.attempts >= 3) RetryAction.Drop else DefaultRetryRules.decide(it)
        }
        queue.scrobble(track("Aurora"), at(0))
        settle()

        advanceTimeBy(11.minutes)
        runCurrent()

        assertEquals(listOf(1, 2, 3), failures.map { it.attempts })
        assertEquals(0, queue.waiting.first())
    }

    @Test
    fun whatIsHeldWaitsForTheUserToAsk() = runTest {
        status = HttpStatusCode.ServiceUnavailable
        val queue = signedIn { RetryAction.Hold }
        queue.scrobble(track("Aurora"), at(0))
        settle()

        status = HttpStatusCode.OK
        queue.scrobble(track("Tides"), at(300))
        advanceTimeBy(30.minutes)
        runCurrent()
        assertEquals(1, submissions.size)
        assertEquals(2, queue.waiting.first())

        assertEquals(FlushResult.DONE, queue.sendNow())
        assertEquals(0, queue.waiting.first())
    }

    @Test
    fun onlyTheListenThatCantBeReadIsDropped() = runTest {
        isOnline = false
        val queue = signedIn()
        listOf("Aurora", "Broken", "Tides").forEachIndexed { index, title ->
            queue.scrobble(track(title), at(index * 300))
        }
        settle()

        isOnline = true
        unreadable = "Broken"
        assertEquals(FlushResult.DONE, queue.sendNow())

        // Together, then each on its own
        assertEquals(4, submissions.size)
        assertEquals(1, failures.single().listens)
        assertEquals(SendFailure.Reason.Invalid, failures.single().reason)
    }

    @Test
    fun aPageInTheServersPlaceKeepsTheListen() = runTest {
        val queue = signedIn()
        answer = "<html>Sign in to the Wi-Fi</html>"

        queue.scrobble(track("Aurora"), at(0))
        settle()

        assertEquals(1, queue.waiting.first())
    }

    @Test
    fun lastFmsListensGoThroughItsOwnMethods() = runTest {
        val sent = mutableListOf<String?>()
        val engine = engine { request ->
            val method = (request.body as FormDataContent).formData["method"]
            sent += method
            respond(
                if (method == "user.getInfo") """{"user":{"name":"coast"}}"""
                else """{"scrobbles":{"@attr":{"accepted":1,"ignored":0}}}"""
            )
        }
        val queue = lastFm(engine)

        assertEquals(SignInResult.Success("coast"), queue.signIn("key"))
        queue.scrobble(track("Aurora"), at(0))
        settle()

        assertEquals(listOf<String?>("user.getInfo", "track.scrobble"), sent)
        assertEquals(0, queue.waiting.first())
    }

    private fun TestScope.lastFm(engine: MockEngine) = LastFm("key", "secret", info) {
        httpClient = HttpClient(engine)
        limiter = RequestLimiter(5, Duration.ZERO, 1, testScheduler.timeSource)
        storage = this@ListenQueueTest.storage
        scope = backgroundScope
    }

    private fun TestScope.lastFmQueue(answer: String, status: HttpStatusCode = HttpStatusCode.OK) =
        lastFm(engine { respond(answer, status) })

    @Test
    fun signingInKeepsTheNameAndNotTheKey() = runTest {
        val queue = lastFmQueue("""{"user":{"name":"coast"}}""")

        assertEquals(SignInResult.Success("coast"), queue.signIn("abc"))
        assertEquals("coast", queue.userName.first())
        assertEquals(listOf("coast"), storage.values.values.toList())
    }

    @Test
    fun aBadKeyKeepsNothing() = runTest {
        val queue = lastFmQueue("""{"error":9,"message":""}""", HttpStatusCode.Forbidden)

        assertEquals(SignInResult.Invalid, queue.signIn("abc"))
        assertEquals(emptyMap<String, String>(), storage.values)
    }

    @Test
    fun anotherErrorSaysNothingAboutTheKey() = runTest {
        val queue = lastFmQueue("""{"error":26,"message":""}""", HttpStatusCode.Forbidden)

        assertEquals(SignInResult.Refused(26), queue.signIn("abc"))
    }

    @Test
    fun aKeyWithItsNameSignsInWithoutAsking() = runTest {
        // Nothing to answer with, so it would be refused if asked
        val queue = lastFmQueue("", HttpStatusCode.ServiceUnavailable)

        assertEquals(SignInResult.Success("coast"), queue.signIn("coast", "abc"))
        assertEquals("coast", queue.userName.first())
        assertEquals(SignInResult.Invalid, queue.signIn("", "abc"))
    }

    @Test
    fun aFirstSignInNeedsTheServer() = runTest {
        val queue = lastFmQueue("", HttpStatusCode.ServiceUnavailable)

        assertEquals(SignInResult.Refused(503), queue.signIn("abc"))
    }

    @Test
    fun aKeyThatCantBeCheckedIsTakenToBeTheLastAccounts() = runTest {
        storage.set("Player.lastfm.user", "coast")
        val queue = lastFmQueue("", HttpStatusCode.ServiceUnavailable)

        assertEquals(SignInResult.Success("coast"), queue.signIn("abc"))
    }

    @Test
    fun whatOnlyReadsNeedsNoStorage() = runTest {
        val lastFm = LastFm("key", "secret", info) {
            httpClient = HttpClient(engine { respond("""{"token":"t"}""") })
            storage = object : ScrobbleStorage {
                override suspend fun get(key: String): String? = error("Asked for $key")
                override suspend fun set(key: String, value: String?) = error("Given $key")
            }
        }

        assertIs<me.knighthat.scrobble.lastfm.LastFmAnswer.Success<String>>(lastFm.auth.getToken())
    }
}
