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

/** Error codes saying a session key is no good: it failed, isn't valid or isn't authorized. */
private val BAD_TOKEN_CODES = setOf(4, 9, 14)

/**
 * Last.fm, signed in to with a session key. To get one, open [authorizeUrl], give the token sent
 * to the callback to [createSession], keep the key and [signIn] with it.
 *
 * [signIn] asks Last.fm whose the key is. For a key that can't be asked, there is [signIn] with
 * the name too.
 */
@OptIn(ExperimentalScrobbleApi::class)
class LastFmScrobbler internal constructor(
    private val client: LastFmClient,
    storage: ScrobbleStorage,
    failures: ListenFailureReporter,
    scope: CoroutineScope,
    timeSource: TimeSource,
    network: NetworkStatus = NetworkStatus { true },
) : BaseScrobbler(
    "LastFm",
    client.clientInfo.name,
    LastFmService(client),
    storage,
    failures,
    scope,
    timeSource,
    network,
) {

    /**
     * @param apiKey the app's API account, with [secret]
     * @param clientInfo the app, named in every request
     * @param storage keeps the waiting listens and the account's name
     * @param failures hears of the sends that failed
     * @param network says whether anything can be sent, like the device being online
     * @param scope should live as long as the app
     */
    constructor(
        apiKey: String,
        secret: String,
        clientInfo: ClientInfo,
        storage: ScrobbleStorage,
        httpClient: HttpClient = defaultHttpClient,
        failures: ListenFailureReporter = ListenFailureReporter { _, _ -> },
        network: NetworkStatus = NetworkStatus { true },
        scope: CoroutineScope = defaultScope(),
    ) : this(
        LastFmClient(httpClient, apiKey, secret, clientInfo),
        storage,
        failures,
        scope,
        TimeSource.Monotonic,
        network,
    )

    /** The rest of Last.fm's API. It shares the scrobbler's pace of one request at a time. */
    @ExperimentalScrobbleApi
    val api: LastFm = LastFmImpl(client)

    /** The page to open for signing in, which then sends the browser to [callback] with a token. */
    fun authorizeUrl(callback: String): String = client.authorizeUrl(callback)

    /**
     * Trades [callbackToken], from the page of [authorizeUrl], for the user's session. The app
     * keeps its [SessionResult.Signed.key], which doesn't run out, and signs in with it.
     */
    suspend fun createSession(callbackToken: String): SessionResult =
        client.session(callbackToken.trim())

    /** Signs in as [userName] with [sessionKey], without asking Last.fm. */
    suspend fun signIn(userName: String, sessionKey: String): SignInResult {
        if (userName.isBlank() || sessionKey.isBlank()) return SignInResult.Invalid
        signInAs(userName, sessionKey)
        return SignInResult.Success(userName)
    }

    override suspend fun check(token: String): SignInResult =
        when (val result = client.user(token)) {
            is SessionResult.Signed -> SignInResult.Success(result.userName)
            SessionResult.Unreachable -> SignInResult.Unreachable
            is SessionResult.Refused ->
                if (result.code in BAD_TOKEN_CODES)
                    SignInResult.Invalid
                else
                    SignInResult.Refused(result.code)
        }
}
