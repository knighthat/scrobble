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

package me.knighthat.scrobble

/**
 * The library's own [ScrobbleStorage]. It holds no tokens. Only the app, or on a desktop the user,
 * can read it:
 *
 * - Android: files of the app that aren't backed up
 * - Apple: the app's user defaults, which device backups include. tvOS allows them little room
 * - Desktop, with or without a JVM: files in the user's data directory
 * - Browser: `localStorage`, which every script of the page can read
 *
 * Node.js has no such storage, implement [ScrobbleStorage] there.
 */
class DefaultScrobbleStorage : ScrobbleStorage by platformStorage()

internal expect fun platformStorage(): ScrobbleStorage

/** [key] as a file name, one that can't leave its directory. */
internal fun fileName(key: String): String =
    key.encodeToByteArray().joinToString("") { byte ->
        val char = byte.toInt().toChar()
        if (char in 'a'..'z' || char in 'A'..'Z' || char in '0'..'9' || char in "._-")
            char.toString()
        else
            "%" + (byte.toInt() and 0xff).toString(16).padStart(2, '0')
    }
