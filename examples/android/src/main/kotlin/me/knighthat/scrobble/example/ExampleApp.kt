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

import android.app.Application
import me.knighthat.scrobble.ClientInfo
import me.knighthat.scrobble.DefaultScrobbleStorage
import me.knighthat.scrobble.Scrobbler
import me.knighthat.scrobble.listenbrainz.ListenBrainzScrobbler

/**
 * One scrobbler for the whole app. Here it is a property, with a dependency injection library it
 * is a `single { ListenBrainzScrobbler(get(), get()) } bind Scrobbler::class`.
 */
class ExampleApp : Application() {

    val scrobbler: Scrobbler by lazy {
        ListenBrainzScrobbler(
            ClientInfo("ScrobbleExample", "1.0", "https://example.com"),
            // No context needed, the library gets it when the app starts
            DefaultScrobbleStorage(),
        )
    }
}
