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

import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.DefaultScrobbleStorage
import me.knighthat.scrobble.Track
import me.knighthat.scrobble.listenbrainz.ListenBrainzScrobbler
import kotlin.time.Duration.Companion.seconds

/**
 * What Swift sees of the library. `suspend` functions and `Flow`s are awkward from Swift, so this
 * turns them into callbacks. It is shared by iOS, macOS, tvOS and watchOS apps.
 */
class ScrobbleDemo {

    private val scope = MainScope()
    private val scrobbler = ListenBrainzScrobbler(
        ClientInfo("ScrobbleExample", "1.0", "https://example.com"),
        DefaultScrobbleStorage(),
    )
    private val track = Track("Aurora", "Neon Coast", album = "Tides", duration = 70.seconds)

    /** Call it on every start, the library keeps the token in memory only. */
    fun signIn(token: String, onResult: (String) -> Unit) {
        scope.launch { onResult(scrobbler.signIn(token).toString()) }
    }

    fun play() {
        scrobbler.play(track)
        scrobbler.playbackChanged(playing = true, speed = 1f)
    }

    fun pause() = scrobbler.playbackChanged(playing = false, speed = 1f)

    fun sendNow(onResult: (String) -> Unit) {
        scope.launch {
            val waiting = scrobbler.waiting.first()
            onResult("$waiting waiting: ${scrobbler.sendNow()}")
        }
    }
}
