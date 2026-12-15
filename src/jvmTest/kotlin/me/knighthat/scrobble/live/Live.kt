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
import io.ktor.client.request.get
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assume.assumeNotNull
import org.junit.Assume.assumeTrue
import me.knighthat.scrobble.ClientInfo

// Tests on the real services. They read what they need from the environment and are skipped
// without it, run them with `./gradlew liveTest`. Use accounts made for testing: what is sent
// stays in their history.

internal val LIVE_CLIENT_INFO = ClientInfo("scrobble-library-tests", "0", "https://example.com")

internal fun env(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }

/** Skips the test unless [names] are all in the environment. */
internal fun require(vararg names: String): List<String> {
    val values = names.map(::env)
    assumeNotNull(*values.toTypedArray())
    return values.filterNotNull()
}

/** Skips the test unless it may leave listens in an account's history. */
internal fun requireSubmitting() =
    assumeTrue("SCROBBLE_LIVE_SUBMIT isn't true", env("SCROBBLE_LIVE_SUBMIT") == "true")

internal fun newScope() = CoroutineScope(SupervisorJob() + Dispatchers.Default)

internal fun CoroutineScope.close() = cancel()

/**
 * What a plain request to [url] comes to, for a test that got "unreachable", which the library only
 * logs. Its logs are lost without a logging backend.
 */
internal suspend fun HttpClient.probe(url: String): String =
    try {
        "A plain GET of $url answered ${get(url).status}"
    } catch (e: Exception) {
        "A plain GET of $url failed with $e (cause: ${e.cause})"
    }
