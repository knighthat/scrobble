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
import me.knighthat.scrobble.lastfm.LastFm
import me.knighthat.scrobble.lastfm.LastFmClient
import me.knighthat.scrobble.lastfm.LastFmImpl
import me.knighthat.scrobble.listenbrainz.ListenBrainz
import me.knighthat.scrobble.listenbrainz.ListenBrainzClient
import me.knighthat.scrobble.listenbrainz.ListenBrainzImpl

/**
 * Last.fm's API on its own, without a scrobbler. It paces its requests apart from any
 * scrobbler's, so with one at hand, take its `api` instead.
 *
 * @param apiKey the app's API account, with [secret]
 * @param clientInfo the app, named in every request
 */
@ExperimentalScrobbleApi
fun LastFm(
    apiKey: String,
    secret: String,
    clientInfo: ClientInfo,
    httpClient: HttpClient = defaultHttpClient,
): LastFm = LastFmImpl(LastFmClient(httpClient, apiKey, secret, clientInfo))

/**
 * ListenBrainz's API on its own, without a scrobbler. It paces its requests apart from any
 * scrobbler's, so with one at hand, take its `api` instead.
 *
 * @param clientInfo the app, named in every request
 */
@ExperimentalScrobbleApi
fun ListenBrainz(
    clientInfo: ClientInfo,
    httpClient: HttpClient = defaultHttpClient,
): ListenBrainz = ListenBrainzImpl(ListenBrainzClient(httpClient, clientInfo))
