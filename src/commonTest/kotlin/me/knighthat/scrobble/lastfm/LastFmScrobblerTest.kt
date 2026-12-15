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

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.FakeStorage
import me.knighthat.scrobble.SignInResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.TimeSource

class LastFmScrobblerTest {

    private val storage = FakeStorage()

    private fun TestScope.scrobbler(
        answer: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ): LastFmScrobbler {
        val client = LastFmClient(
            HttpClient(MockEngine { respond(answer, status) }),
            "key",
            "secret",
            ClientInfo("Player", "1.0", "dev@example.com"),
            Duration.ZERO,
        )
        return LastFmScrobbler(client, storage, { _, _ -> }, backgroundScope, TimeSource.Monotonic)
    }

    @Test
    fun aCallbackTokenIsTradedForAKeyThatIsNotKept() = runTest {
        val scrobbler = scrobbler("""{"session":{"name":"coast","key":"abc"}}""")

        val session = scrobbler.createSession("token") as SessionResult.Signed

        assertEquals("abc", session.key)
        assertEquals(emptyMap<String, String>(), storage.values)
    }

    @Test
    fun signingInKeepsTheNameAndNotTheKey() = runTest {
        val scrobbler = scrobbler("""{"user":{"name":"coast"}}""")

        assertEquals(SignInResult.Success("coast"), scrobbler.signIn("abc"))
        assertEquals("coast", scrobbler.user.first())
        assertEquals(listOf("coast"), storage.values.values.toList())
    }

    @Test
    fun aBadKeyKeepsNothing() = runTest {
        val scrobbler = scrobbler("""{"error":9,"message":""}""", HttpStatusCode.Forbidden)

        assertEquals(SignInResult.Invalid, scrobbler.signIn("abc"))
        assertEquals(emptyMap<String, String>(), storage.values)
    }

    @Test
    fun anotherErrorSaysNothingAboutTheKey() = runTest {
        val scrobbler = scrobbler("""{"error":26,"message":""}""", HttpStatusCode.Forbidden)

        assertEquals(SignInResult.Refused(26), scrobbler.signIn("abc"))
    }

    @Test
    fun aKeyWithItsNameSignsInWithoutAsking() = runTest {
        // Nothing to answer with, so it would be refused if asked
        val scrobbler = scrobbler("", HttpStatusCode.ServiceUnavailable)

        assertEquals(SignInResult.Success("coast"), scrobbler.signIn("coast", "abc"))
        assertEquals("coast", scrobbler.user.first())
        assertEquals(SignInResult.Invalid, scrobbler.signIn("", "abc"))
    }
}
