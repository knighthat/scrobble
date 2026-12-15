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

package me.knighthat.scrobble.example

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.DefaultScrobbleStorage
import me.knighthat.scrobble.Scrobbler
import me.knighthat.scrobble.Track
import me.knighthat.scrobble.lastfm.LastFmScrobbler
import me.knighthat.scrobble.lastfm.SessionResult
import me.knighthat.scrobble.listenbrainz.ListenBrainzScrobbler
import java.awt.Desktop
import java.net.InetSocketAddress
import java.net.URI
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private val clientInfo = ClientInfo("ScrobbleExample", "1.0", "https://example.com")

// Half of it has to be played before it counts, and Last.fm takes no song under 30 seconds
private val track = Track("Aurora", "Neon Coast", album = "Tides", duration = 70.seconds)

/**
 * A desktop or server app. Accounts come from the environment here, an app of yours keeps them
 * where it keeps secrets:
 *
 *     LISTENBRAINZ_TOKEN=...                                       ListenBrainz
 *     LASTFM_API_KEY=... LASTFM_API_SECRET=... LASTFM_SESSION_KEY=...    Last.fm
 *
 * `run --args=lastfm-login` signs in to Last.fm in a browser and prints the session key.
 */
fun main(args: Array<String>) = runBlocking {
    if (args.firstOrNull() == "lastfm-login") return@runBlocking lastFmLogin()

    val storage = DefaultScrobbleStorage()
    val scrobblers = mutableListOf<Scrobbler>()

    System.getenv("LISTENBRAINZ_TOKEN")?.let { token ->
        val listenBrainz = ListenBrainzScrobbler(clientInfo, storage)
        println("ListenBrainz: ${listenBrainz.signIn(token)}")
        scrobblers += listenBrainz
    }

    val lastFmKeys = listOf("LASTFM_API_KEY", "LASTFM_API_SECRET", "LASTFM_SESSION_KEY")
        .map { System.getenv(it) }
    if (lastFmKeys.none { it == null }) {
        val [apiKey, secret, sessionKey] = lastFmKeys.filterNotNull()
        val lastFm = LastFmScrobbler(apiKey, secret, clientInfo, storage)
        println("Last.fm: ${lastFm.signIn(sessionKey)}")
        scrobblers += lastFm
    }

    if (scrobblers.isEmpty()) {
        println("Set LISTENBRAINZ_TOKEN, or LASTFM_API_KEY, LASTFM_API_SECRET and LASTFM_SESSION_KEY.")
        return@runBlocking
    }

    // The same calls for every service
    println("Playing ${track.title}, it counts after 35 seconds")
    scrobblers.forEach {
        it.play(track)
        it.playbackChanged(playing = true)
    }
    delay(40.seconds)

    scrobblers.forEach { println("${it::class.simpleName}: ${it.waiting.first()} listens waiting") }
    scrobblers.forEach { println("${it::class.simpleName}: ${it.sendNow()}") }
}

/** Last.fm sends the browser back to a page of this program, with the token for a session. */
private suspend fun lastFmLogin() {
    val apiKey = System.getenv("LASTFM_API_KEY")
    val secret = System.getenv("LASTFM_API_SECRET")
    if (apiKey == null || secret == null) {
        println("Set LASTFM_API_KEY and LASTFM_API_SECRET.")
        return
    }
    val lastFm = LastFmScrobbler(apiKey, secret, clientInfo, DefaultScrobbleStorage())

    val token = CompletableDeferred<String>()
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/lastfm") { exchange ->
        exchange.requestURI.query?.split('&')
            ?.firstOrNull { it.startsWith("token=") }
            ?.let { token.complete(it.removePrefix("token=")) }
        val page = "You can close this page.".toByteArray()
        exchange.sendResponseHeaders(200, page.size.toLong())
        exchange.responseBody.use { it.write(page) }
    }
    server.start()

    try {
        val url = lastFm.authorizeUrl("http://127.0.0.1:${server.address.port}/lastfm")
        println("Open this page and let the app in:\n$url")
        if (Desktop.isDesktopSupported()) runCatching { Desktop.getDesktop().browse(URI(url)) }

        val session = lastFm.createSession(withTimeout(5.minutes) { token.await() })
        if (session is SessionResult.Signed) {
            println("Signed in as ${session.userName}. Keep this key secret, it doesn't run out:")
            println("LASTFM_SESSION_KEY=${session.key}")
        } else {
            println("Last.fm answered: $session")
        }
    } finally {
        server.stop(0)
    }
}
