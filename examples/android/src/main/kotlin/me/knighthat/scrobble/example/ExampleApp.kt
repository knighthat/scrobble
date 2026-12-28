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

import android.app.Application
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.ExperimentalScrobbleApi
import me.knighthat.scrobble.ListenBrainz
import me.knighthat.scrobble.PlayTracker

/**
 * One service and one tracker for the whole app. Here they are properties, with a dependency
 * injection library each is a `single`.
 */
class ExampleApp : Application() {

    private val info = ClientInfo("ScrobbleExample", "1.0", "https://example.com")

    val listenBrainz by lazy {
        // The default storage needs no context, the library gets it when the app starts
        ListenBrainz(info)
    }

    val tracker by lazy {
        PlayTracker(
            onStarted = listenBrainz::nowPlaying,
            onListened = listenBrainz::scrobble,
        )
    }
}
