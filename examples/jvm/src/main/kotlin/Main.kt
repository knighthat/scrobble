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

@file:OptIn(ExperimentalScrobbleApi::class)

package me.knighthat.scrobble.example

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.ExperimentalScrobbleApi
import me.knighthat.scrobble.LastFm
import me.knighthat.scrobble.ListenBrainz
import me.knighthat.scrobble.ListenFailureReporter
import me.knighthat.scrobble.PlayTracker
import me.knighthat.scrobble.Scrobbler
import me.knighthat.scrobble.Track
import me.knighthat.scrobble.lastfm.LastFm
import me.knighthat.scrobble.lastfm.LastFmAnswer
import me.knighthat.scrobble.lastfm.SessionResult
import me.knighthat.scrobble.listenbrainz.ListenBrainz
import me.knighthat.scrobble.listenbrainz.ListenBrainzAnswer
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

    // What can be changed of a service goes in its block, here to hear of the sends that failed
    val report = ListenFailureReporter { result, _ -> println("Couldn't send: $result") }
    val listenBrainz = System.getenv("LISTENBRAINZ_TOKEN")?.let { token ->
        ListenBrainz(clientInfo) { failures = report }
            .also { println("ListenBrainz: ${it.signIn(token)}") }
    }
    val lastFmKeys = listOf("LASTFM_API_KEY", "LASTFM_API_SECRET", "LASTFM_SESSION_KEY")
        .map { System.getenv(it) }
    val lastFm = if (lastFmKeys.any { it == null }) null else {
        val [apiKey, secret, sessionKey] = lastFmKeys.filterNotNull()
        LastFm(apiKey, secret, clientInfo) { failures = report }
            .also { println("Last.fm: ${it.signIn(sessionKey)}") }
    }
    val scrobblers = listOfNotNull<Scrobbler>(listenBrainz, lastFm)
    if (scrobblers.isEmpty()) {
        println("Set LISTENBRAINZ_TOKEN, or LASTFM_API_KEY, LASTFM_API_SECRET and LASTFM_SESSION_KEY.")
        return@runBlocking
    }

    // One tracker for every service, and the same calls for each
    val tracker = PlayTracker(
        onStarted = { track -> scrobblers.forEach { it.nowPlaying(track) } },
        onListened = { track, startedAt -> scrobblers.forEach { it.scrobble(track, startedAt) } },
    )

    println("Playing ${track.title}, it counts after 35 seconds")
    tracker.play(track)
    tracker.playbackChanged(playing = true)
    delay(40.seconds)

    scrobblers.forEach { println("Waiting: ${it.waiting.first()}, ${it.sendNow()}") }

    // The same objects offer the rest of each service's API, one call is one request
    listenBrainz?.let { printRecentListens(it) }
    lastFm?.let { printRecentTracks(it) }
}

private suspend fun printRecentListens(listenBrainz: ListenBrainz) {
    val userName = listenBrainz.userName.first() ?: return
    when (val answer = listenBrainz.users.listens(userName, count = 3)) {
        is ListenBrainzAnswer.Success -> answer.body.listens.forEach {
            println("ListenBrainz has ${it.track.artistName} - ${it.track.trackName}")
        }

        else -> println("ListenBrainz: $answer")
    }
}

private suspend fun printRecentTracks(lastFm: LastFm) {
    val userName = lastFm.userName.first() ?: return
    when (val answer = lastFm.user.getRecentTracks(userName, limit = 3)) {
        is LastFmAnswer.Success -> answer.body.tracks.forEach {
            println("Last.fm has ${it.artist.name} - ${it.name}")
        }

        else -> println("Last.fm: $answer")
    }
}

/** Last.fm sends the browser back to a page of this program, with the token for a session. */
private suspend fun lastFmLogin() {
    val apiKey = System.getenv("LASTFM_API_KEY")
    val secret = System.getenv("LASTFM_API_SECRET")
    if (apiKey == null || secret == null) {
        println("Set LASTFM_API_KEY and LASTFM_API_SECRET.")
        return
    }
    val lastFm = LastFm(apiKey, secret, clientInfo)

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
        val url = lastFm.auth.authorizeUrl("http://127.0.0.1:${server.address.port}/lastfm")
        println("Open this page and let the app in:\n$url")
        if (Desktop.isDesktopSupported()) runCatching { Desktop.getDesktop().browse(URI(url)) }

        val session = lastFm.auth.getSession(withTimeout(5.minutes) { token.await() })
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
