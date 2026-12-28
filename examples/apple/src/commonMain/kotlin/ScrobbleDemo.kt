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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.ExperimentalScrobbleApi
import me.knighthat.scrobble.ListenBrainz
import me.knighthat.scrobble.PlayTracker
import me.knighthat.scrobble.Track
import kotlin.time.Duration.Companion.seconds

/**
 * What Swift sees of the library. `suspend` functions and `Flow`s are awkward from Swift, so this
 * turns them into callbacks. It is shared by iOS, macOS, tvOS and watchOS apps.
 */
class ScrobbleDemo {

    private val scope = MainScope()
    private val info = ClientInfo("ScrobbleExample", "1.0", "https://example.com")
    private val listenBrainz = ListenBrainz(info)
    private val tracker = PlayTracker(
        onStarted = listenBrainz::nowPlaying,
        onListened = listenBrainz::scrobble,
    )
    private val track = Track("Aurora", "Neon Coast", album = "Tides", duration = 70.seconds)

    /** Call it on every start, the library keeps the token in memory only. */
    fun signIn(token: String, onResult: (String) -> Unit) {
        scope.launch { onResult(listenBrainz.signIn(token).toString()) }
    }

    fun play() {
        tracker.play(track)
        tracker.playbackChanged(playing = true, speed = 1f)
    }

    fun pause() = tracker.playbackChanged(playing = false, speed = 1f)

    fun sendNow(onResult: (String) -> Unit) {
        scope.launch {
            val waiting = listenBrainz.waiting.first()
            onResult("$waiting waiting: ${listenBrainz.sendNow()}")
        }
    }
}
