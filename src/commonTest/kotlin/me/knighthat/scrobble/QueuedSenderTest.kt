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

package me.knighthat.scrobble

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.test.runTest
import me.knighthat.scrobble.listenbrainz.ListenBrainzService
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** [QueuedSender] as it sends to ListenBrainz. */
class QueuedSenderTest {

    private val settings = FakeSettings()
    private val sent = mutableListOf<String>()
    private var status = HttpStatusCode.OK
    private var answer = """{"status":"ok"}"""
    private var retries = 0
    private val failures = mutableListOf<FlushResult>()
    private val replies = mutableListOf<FlushResult>()
    private var isOnline = true
    private val job = Job()

    private val queue by lazy { ListenQueue(InMemoryListenStore()) }
    private val client by lazy {
        val engine = MockEngine { request ->
            sent += (request.body as? TextContent)?.text.orEmpty()
            respond(answer, status)
        }
        ListenBrainz(ClientInfo("Player", "1.0", "dev@example.com")) {
            httpClient = HttpClient(engine)
            limiter = RequestLimiter(window = Duration.ZERO, attempts = 1)
        }
    }
    private val sender by lazy {
        QueuedSender(
            name = "ListenBrainz",
            service = ListenBrainzService(client),
            queue = queue,
            settings = settings,
            retries = { retries++ },
            failures = { failure, isReply -> (if (isReply) replies else failures) += failure },
            network = { isOnline },
            scope = CoroutineScope(job + Dispatchers.Default),
        )
    }

    private val track = Track("Aurora", "Neon Coast", null, 200.seconds, source = "stream")
    private val startedAt = Instant.fromEpochSeconds(1_700_000_000)

    /** Waits for what the sender does on its own. */
    private suspend fun settle() = job.job.children.toList().joinAll()

    private suspend fun listen(at: Long = 0) {
        sender.submit(track, startedAt + at.seconds)
        settle()
    }

    @Test
    fun aListenIsSentAndLeavesTheQueue() = runTest {
        listen()

        assertTrue("\"single\"" in sent.single())
        assertEquals(emptyList<QueuedListen>(), queue.list(KEY))
        assertEquals(0, retries)
    }

    @Test
    fun listensWaitWhileTheServerFailsThenGoTogether() = runTest {
        status = HttpStatusCode.ServiceUnavailable
        listen(0)
        listen(300)

        assertEquals(2, queue.list(KEY).size)
        assertEquals(2, retries)

        status = HttpStatusCode.OK
        sent.clear()
        assertEquals(FlushResult.DONE, sender.flush())
        assertTrue("\"import\"" in sent.single())
        assertEquals(emptyList<QueuedListen>(), queue.list(KEY))
    }

    @Test
    fun aRejectedTokenKeepsTheListensAndIsNotTriedAgain() = runTest {
        status = HttpStatusCode.Unauthorized
        listen(0)
        listen(300)

        assertEquals(1, sent.size)
        assertEquals(2, queue.list(KEY).size)
        assertEquals("token", sender.rejectedToken.value)
        // Told once, not for each listen after
        assertEquals(listOf(FlushResult.SIGN_IN_REJECTED), failures)
        assertEquals(0, retries)
    }

    @Test
    fun anUnverifiedEmailKeepsTheListensAndTheNextOneTriesAgain() = runTest {
        status = HttpStatusCode.Unauthorized
        answer = """{"code":401,"error":"No verified email address"}"""
        listen(0)
        listen(300)

        assertEquals(2, sent.size)
        assertEquals(List(2) { FlushResult.EMAIL_NOT_VERIFIED }, failures)
        assertEquals(null, sender.rejectedToken.value)
        assertEquals(2, queue.list(KEY).size)

        // Verified meanwhile
        status = HttpStatusCode.OK
        answer = """{"status":"ok"}"""
        listen(600)

        assertEquals(emptyList<QueuedListen>(), queue.list(KEY))
    }

    @Test
    fun aSongPlayingNowOnlyReportsWhatIsWrongWithTheAccount() = runTest {
        status = HttpStatusCode.ServiceUnavailable
        sender.listening(track)
        settle()
        assertEquals(emptyList<FlushResult>(), failures)

        status = HttpStatusCode.Unauthorized
        sender.listening(track)
        settle()
        assertEquals(listOf(FlushResult.SIGN_IN_REJECTED), failures)
    }

    @Test
    fun nothingIsSentOfflineAndOnlyAUserAskingHearsOfIt() = runTest {
        isOnline = false
        sender.listening(track)
        listen()

        assertTrue(sent.isEmpty())
        assertEquals(1, queue.list(KEY).size)
        assertEquals(1, retries)
        assertEquals(emptyList<FlushResult>(), failures + replies)

        assertEquals(FlushResult.NO_NETWORK, sender.sendNow())
        assertEquals(listOf(FlushResult.NO_NETWORK), replies)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun aUserAskingIsAnsweredEveryTime() = runTest {
        status = HttpStatusCode.Unauthorized
        listen()
        repeat(2) { sender.sendNow() }

        assertEquals(List(2) { FlushResult.SIGN_IN_REJECTED }, replies)
    }

    @Test
    fun aRejectedListenIsDropped() = runTest {
        status = HttpStatusCode.BadRequest
        listen()

        assertEquals(emptyList<QueuedListen>(), queue.list(KEY))
    }

    @Test
    fun nothingIsKeptForASourceThatIsNotSent() = runTest {
        settings.sources = emptySet()
        listen()
        sender.listening(track)
        settle()

        assertTrue(sent.isEmpty())
        assertEquals(emptyList<QueuedListen>(), queue.list(KEY))
    }

    @Test
    fun nothingIsKeptWhileSignedOut() = runTest {
        settings.user.value = null
        listen()

        assertEquals(emptyList<QueuedListen>(), queue.list(KEY))
    }

    @Test
    fun signingInAsSomeoneElseDropsWhatWaited() = runTest {
        status = HttpStatusCode.ServiceUnavailable
        listen()
        status = HttpStatusCode.OK

        sender.signIn("other", "next")
        settle()

        assertEquals("other", settings.user.value)
        assertEquals(emptyList<QueuedListen>(), queue.list(KEY))
    }

    @Test
    fun signingOutDropsWhatWaited() = runTest {
        status = HttpStatusCode.ServiceUnavailable
        listen()

        sender.signOut()

        assertEquals(emptyList<QueuedListen>(), queue.list(KEY))
        assertEquals(null, settings.signedIn.first())
    }

    private class FakeSettings : ScrobbleSettings {

        val user = MutableStateFlow<String?>("coast")
        var token = "token"
        var sources = setOf("stream")

        override val signedIn
            get() = MutableStateFlow(user.value?.let { SignedIn(KEY, it) })

        override suspend fun isEnabled() = true

        override suspend fun allows(track: Track) = track.source in sources

        override suspend fun key() = KEY

        override suspend fun account() =
            user.value?.let { ScrobbleAccount(KEY, it, token) }

        override suspend fun signIn(user: String, token: String) {
            this.user.value = user.ifEmpty { null }
            this.token = token
        }

        override suspend fun signOut() = signIn("", "")
    }

    private companion object {

        const val KEY = "key"
    }
}
