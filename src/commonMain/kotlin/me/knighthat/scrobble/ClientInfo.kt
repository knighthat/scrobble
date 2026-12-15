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

import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.util.PlatformUtils

/**
 * Who is calling, as the services are told. Every client needs one.
 *
 * All values are printable ASCII, a header can't carry anything else.
 *
 * @property name name of the app
 * @property version version of the app
 * @property contact a URL or email address the service can reach the developer at
 * @throws IllegalArgumentException when a value is blank or not printable ASCII
 */
data class ClientInfo(
    val name: String,
    val version: String,
    val contact: String,
) {

    internal val userAgent: String
        get() = "$name/$version ( $contact )"

    init {
        requireHeaderText("name", name)
        requireHeaderText("version", version)
        requireHeaderText("contact", contact)
    }

    private fun requireHeaderText(property: String, value: String) =
        require(value.isNotBlank() && value.all { it in ' '..'~' }) {
            "ClientInfo.$property must be printable ASCII and not blank"
        }
}

/**
 * Names the caller in the `User-Agent` header. Not in a browser, which names itself: a server
 * that doesn't allow the header from another origin would get no request at all.
 */
internal fun HttpRequestBuilder.identify(clientInfo: ClientInfo) {
    if (!PlatformUtils.IS_BROWSER)
        header(HttpHeaders.UserAgent, clientInfo.userAgent)
}
