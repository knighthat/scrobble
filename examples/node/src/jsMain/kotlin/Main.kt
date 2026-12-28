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

import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.ExperimentalScrobbleApi
import me.knighthat.scrobble.LastFm
import me.knighthat.scrobble.ListenBrainz
import me.knighthat.scrobble.ListenFailureReporter
import me.knighthat.scrobble.PlayTracker
import me.knighthat.scrobble.ScrobbleStorage
import me.knighthat.scrobble.Scrobbler
import me.knighthat.scrobble.Track
import kotlin.time.Duration.Companion.seconds

@JsModule("fs")
private external object Fs {
    fun readFileSync(path: String, encoding: String): String
    fun writeFileSync(path: String, data: String)
    fun renameSync(from: String, to: String)
    fun existsSync(path: String): Boolean
    fun mkdirSync(path: String, options: dynamic)
    fun unlinkSync(path: String)
}

@JsModule("os")
private external object Os {
    fun homedir(): String
}

private external val process: dynamic

private fun env(name: String): String? = process.env[name] as? String

/**
 * Node.js has no default storage, so this keeps the listens waiting in files. It is the whole of
 * what an app has to write to keep them anywhere: two functions, and `set` has to replace the old
 * value in one step, which a rename does.
 */
private class FileStorage(private val directory: String) : ScrobbleStorage {

    private fun path(key: String) =
        "$directory/" + key.replace(Regex("[^A-Za-z0-9._-]")) { "%" + it.value[0].code.toString(16) }

    override suspend fun get(key: String): String? =
        path(key).takeIf(Fs::existsSync)?.let { Fs.readFileSync(it, "utf8") }

    override suspend fun set(key: String, value: String?) {
        val file = path(key)
        if (value == null) {
            if (Fs.existsSync(file)) Fs.unlinkSync(file)
            return
        }
        Fs.mkdirSync(directory, js("({ recursive: true })"))
        Fs.writeFileSync("$file.tmp", value)
        Fs.renameSync("$file.tmp", file)
    }
}

private val track = Track("Aurora", "Neon Coast", album = "Tides", duration = 70.seconds)

/**
 * LISTENBRAINZ_TOKEN=... or LASTFM_API_KEY=... LASTFM_API_SECRET=... LASTFM_SESSION_KEY=...
 * `./gradlew :node:jsNodeProductionRun`
 */
fun main() {
    MainScope().launch {
        val info = ClientInfo("ScrobbleExample", "1.0", "https://example.com")
        val files = FileStorage(Os.homedir() + "/.scrobble-example")
        // What can be changed of a service goes in its block, here to hear of the sends that failed
        val report = ListenFailureReporter { result, _ -> println("Couldn't send: $result") }
        val listenBrainz = env("LISTENBRAINZ_TOKEN")?.let { token ->
            ListenBrainz(info) {
                storage = files
                failures = report
            }.also { println("ListenBrainz: ${it.signIn(token)}") }
        }
        val apiKey = env("LASTFM_API_KEY")
        val secret = env("LASTFM_API_SECRET")
        val sessionKey = env("LASTFM_SESSION_KEY")
        val lastFm = if (apiKey == null || secret == null || sessionKey == null) null else
            LastFm(apiKey, secret, info) {
                storage = files
                failures = report
            }.also { println("Last.fm: ${it.signIn(sessionKey)}") }
        val scrobblers = listOfNotNull<Scrobbler>(listenBrainz, lastFm)
        if (scrobblers.isEmpty()) {
            println("Set LISTENBRAINZ_TOKEN, or LASTFM_API_KEY, LASTFM_API_SECRET and LASTFM_SESSION_KEY.")
            return@launch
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
}
