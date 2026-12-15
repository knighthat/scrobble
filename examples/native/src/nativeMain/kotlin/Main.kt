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

@file:OptIn(ExperimentalForeignApi::class)

package me.knighthat.scrobble.example

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.DefaultScrobbleStorage
import me.knighthat.scrobble.Scrobbler
import me.knighthat.scrobble.Track
import me.knighthat.scrobble.lastfm.LastFmScrobbler
import me.knighthat.scrobble.listenbrainz.ListenBrainzScrobbler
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
    val storage = DefaultScrobbleStorage()
    val track = Track("Aurora", "Neon Coast", album = "Tides", duration = 70.seconds)
    val scrobblers = mutableListOf<Scrobbler>()

    env("LISTENBRAINZ_TOKEN")?.let {
        val listenBrainz = ListenBrainzScrobbler(info, storage)
        println("ListenBrainz: ${listenBrainz.signIn(it)}")
        scrobblers += listenBrainz
    }
    val apiKey = env("LASTFM_API_KEY")
    val secret = env("LASTFM_API_SECRET")
    val sessionKey = env("LASTFM_SESSION_KEY")
    if (apiKey != null && secret != null && sessionKey != null) {
        val lastFm = LastFmScrobbler(apiKey, secret, info, storage)
        println("Last.fm: ${lastFm.signIn(sessionKey)}")
        scrobblers += lastFm
    }
    if (scrobblers.isEmpty()) {
        println("Set LISTENBRAINZ_TOKEN, or LASTFM_API_KEY, LASTFM_API_SECRET and LASTFM_SESSION_KEY.")
        return@runBlocking
    }

    println("Playing ${track.title}, it counts after 35 seconds")
    scrobblers.forEach {
        it.play(track)
        it.playbackChanged(playing = true)
    }
    delay(40.seconds)
    scrobblers.forEach { println("Waiting: ${it.waiting.first()}, ${it.sendNow()}") }
}
