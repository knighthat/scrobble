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

import me.knighthat.scrobble.lastfm.LastFm
import me.knighthat.scrobble.lastfm.LastFmTransport
import me.knighthat.scrobble.lastfm.LastFmImpl
import me.knighthat.scrobble.listenbrainz.ListenBrainz
import me.knighthat.scrobble.listenbrainz.ListenBrainzTransport
import me.knighthat.scrobble.listenbrainz.ListenBrainzImpl

/**
 * Last.fm, its API and its queue of listens.
 *
 * ```
 * val lastFm = LastFm(apiKey, secret, clientInfo) {
 *     storage = DefaultScrobbleStorage()
 * }
 * ```
 *
 * @param apiKey the app's API account, with [secret]
 * @param clientInfo the app, named in every request, its name is part of the storage's keys
 * @param config changes what is otherwise used, see [ServiceConfig]
 */
@ExperimentalScrobbleApi
fun LastFm(
    apiKey: String,
    secret: String,
    clientInfo: ClientInfo,
    config: ServiceConfig.() -> Unit = {},
): LastFm {
    val settings = ServiceConfig(RequestLimiter(requests = 5)).apply(config)
    val transport =
        LastFmTransport(settings.httpClient, apiKey, secret, clientInfo, settings.limiter)
    return LastFmImpl(transport, settings)
}

/**
 * ListenBrainz, its API and its queue of listens.
 *
 * @param clientInfo the app, named in every request, its name is part of the storage's keys
 * @param config changes what is otherwise used, see [ServiceConfig]
 */
@ExperimentalScrobbleApi
fun ListenBrainz(
    clientInfo: ClientInfo,
    config: ServiceConfig.() -> Unit = {},
): ListenBrainz {
    val settings = ServiceConfig(RequestLimiter()).apply(config)
    val transport = ListenBrainzTransport(settings.httpClient, clientInfo, settings.limiter)
    return ListenBrainzImpl(transport, settings)
}
