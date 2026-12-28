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
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ResponseException
import io.ktor.client.statement.HttpResponse

/** How long the client of the library waits for an answer, some of the services' are slow. */
private const val TIMEOUT_MILLIS = 60_000L

/**
 * Used when the app gives no client. Its engine is the one the library brings for the platform,
 * like OkHttp on Android and CIO on a JVM.
 */
internal val defaultHttpClient: HttpClient by lazy {
    HttpClient {
        install(HttpTimeout) {
            requestTimeoutMillis = TIMEOUT_MILLIS
            socketTimeoutMillis = TIMEOUT_MILLIS
        }
    }
}

/** The response of [request], also from a client the app set up to throw on an error status. */
internal suspend fun answered(request: suspend () -> HttpResponse): HttpResponse =
    try {
        request()
    } catch (e: ResponseException) {
        e.response
    }
