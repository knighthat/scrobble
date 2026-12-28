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
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope

/** What can be changed of a service, in the block of [LastFm] or [ListenBrainz]. */
class ServiceConfig internal constructor(
    /** The queue of requests, give every instance of a service the same one. */
    var limiter: RequestLimiter,
) {

    /** Sends the requests, used as it is set up, the library changes nothing of it. */
    var httpClient: HttpClient = defaultHttpClient

    /** Keeps the waiting listens and the account's name, `null` for [DefaultScrobbleStorage]. */
    var storage: ScrobbleStorage? = null

    /** What becomes of listens that couldn't be sent. */
    var rules: RetryRules = DefaultRetryRules

    /** Hears of the sends that failed. */
    var failures: ListenFailureReporter = ListenFailureReporter { _, _ -> }

    /** Says whether anything can be sent, like the device being online. */
    var network: NetworkStatus = NetworkStatus { true }

    /** How long after a failed send the next try is made. */
    var retryDelay: Duration = 5.minutes

    /** Where listens are sent from, `null` for one of the library's. Should live as long as the app. */
    var scope: CoroutineScope? = null
}
