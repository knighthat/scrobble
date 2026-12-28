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

package me.knighthat.scrobble.listenbrainz

import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import me.knighthat.scrobble.BaseScrobbler
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.ExperimentalScrobbleApi
import me.knighthat.scrobble.ListenFailureReporter
import me.knighthat.scrobble.NetworkStatus
import me.knighthat.scrobble.ScrobbleStorage
import me.knighthat.scrobble.SignInResult
import me.knighthat.scrobble.defaultHttpClient
import me.knighthat.scrobble.defaultScope
import kotlin.time.TimeSource

/** ListenBrainz, signed in to with the user token from the user's settings page there. */
@OptIn(ExperimentalScrobbleApi::class)
class ListenBrainzScrobbler internal constructor(
    private val client: ListenBrainzClient,
    storage: ScrobbleStorage,
    failures: ListenFailureReporter,
    scope: CoroutineScope,
    timeSource: TimeSource,
    network: NetworkStatus = NetworkStatus { true },
) : BaseScrobbler(
    "ListenBrainz",
    client.clientInfo.name,
    ListenBrainzService(client),
    storage,
    failures,
    scope,
    timeSource,
    network,
) {

    /**
     * @param clientInfo the app, named in every request
     * @param storage keeps the waiting listens and the account's name
     * @param failures hears of the sends that failed
     * @param network says whether anything can be sent, like the device being online
     * @param scope should live as long as the app
     */
    constructor(
        clientInfo: ClientInfo,
        storage: ScrobbleStorage,
        httpClient: HttpClient = defaultHttpClient,
        failures: ListenFailureReporter = ListenFailureReporter { _, _ -> },
        network: NetworkStatus = NetworkStatus { true },
        scope: CoroutineScope = defaultScope(),
    ) : this(
        ListenBrainzClient(httpClient, clientInfo),
        storage,
        failures,
        scope,
        TimeSource.Monotonic,
        network,
    )

    /** The rest of ListenBrainz's API. It shares the scrobbler's pace and rate limit. */
    @ExperimentalScrobbleApi
    val api: ListenBrainz = ListenBrainzImpl(client)

    override suspend fun check(token: String): SignInResult =
        when (val check = client.validateToken(token)) {
            is TokenCheck.Valid -> SignInResult.Success(check.userName)
            TokenCheck.Invalid -> SignInResult.Invalid
            TokenCheck.Unreachable -> SignInResult.Unreachable
            is TokenCheck.Refused -> SignInResult.Refused(check.status)
        }
}
