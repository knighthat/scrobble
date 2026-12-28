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

@file:OptIn(ExperimentalForeignApi::class, ExperimentalScrobbleApi::class)

package me.knighthat.scrobble.example

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.ExperimentalScrobbleApi
import me.knighthat.scrobble.LastFm
import me.knighthat.scrobble.ListenBrainz
import me.knighthat.scrobble.ListenFailureReporter
import me.knighthat.scrobble.PlayTracker
import me.knighthat.scrobble.Scrobbler
import me.knighthat.scrobble.Track
import platform.posix.getenv
import kotlin.time.Duration.Companion.seconds

private fun env(name: String): String? = getenv(name)?.toKString()

/**
 * Linux, Windows and macOS programs without a JVM:
 * `./gradlew :native:runDebugExecutableLinuxX64` (or `MingwX64`, `MacosArm64`), with
 * LISTENBRAINZ_TOKEN or LASTFM_API_KEY, LASTFM_API_SECRET and LASTFM_SESSION_KEY set.
 */
fun main() = runBlocking {
    val info = ClientInfo("ScrobbleExample", "1.0", "https://example.com")
    val track = Track("Aurora", "Neon Coast", album = "Tides", duration = 70.seconds)
    // What can be changed of a service goes in its block, here to hear of the sends that failed
    val report = ListenFailureReporter { result, _ -> println("Couldn't send: $result") }
    val listenBrainz = env("LISTENBRAINZ_TOKEN")?.let { token ->
        ListenBrainz(info) { failures = report }
            .also { println("ListenBrainz: ${it.signIn(token)}") }
    }
    val apiKey = env("LASTFM_API_KEY")
    val secret = env("LASTFM_API_SECRET")
    val sessionKey = env("LASTFM_SESSION_KEY")
    val lastFm = if (apiKey == null || secret == null || sessionKey == null) null else
        LastFm(apiKey, secret, info) { failures = report }
            .also { println("Last.fm: ${it.signIn(sessionKey)}") }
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
}
