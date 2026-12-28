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

import kotlinx.browser.document
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.ExperimentalScrobbleApi
import me.knighthat.scrobble.ListenBrainz
import me.knighthat.scrobble.ListenFailureReporter
import me.knighthat.scrobble.PlayTracker
import me.knighthat.scrobble.Track
import org.w3c.dom.HTMLInputElement
import kotlin.time.Duration.Companion.seconds

/**
 * Runs in a browser, as JavaScript and as Wasm. The page gives ListenBrainz the token each time,
 * a page of yours keeps it as it keeps other secrets. ListenBrainz has to allow requests from the
 * page's origin (CORS), which hasn't been tried.
 */
fun main() {
    val scope = MainScope()
    val info = ClientInfo("ScrobbleExample", "1.0", "https://example.com")
    val status = document.getElementById("status")!!
    // Keeps what couldn't be sent in the browser's localStorage
    val listenBrainz = ListenBrainz(info) {
        failures = ListenFailureReporter { result, _ -> status.textContent = "Couldn't send: $result" }
    }
    val tracker = PlayTracker(
        onStarted = listenBrainz::nowPlaying,
        onListened = listenBrainz::scrobble,
    )
    val track = Track("Aurora", "Neon Coast", album = "Tides", duration = 70.seconds)

    fun on(id: String, action: suspend () -> Unit) =
        document.getElementById(id)!!.addEventListener("click", { scope.launch { action() } })

    on("sign-in") {
        val token = (document.getElementById("token") as HTMLInputElement).value
        status.textContent = "Sign in: ${listenBrainz.signIn(token)}"
    }
    on("play") {
        tracker.play(track)
        tracker.playbackChanged(playing = true)
        status.textContent = "Playing, it counts after 35 seconds"
    }
    on("pause") {
        tracker.playbackChanged(playing = false)
        status.textContent = "Paused"
    }
    on("send") {
        val waiting = listenBrainz.waiting.first()
        status.textContent = "$waiting waiting: ${listenBrainz.sendNow()}"
    }
}
