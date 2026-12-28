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

package me.knighthat.scrobble.lastfm

/** What became of trading a sign in's token for a session. */
sealed interface SessionResult {

    /**
     * @property key signs the user's requests, it doesn't run out
     */
    class Signed(val userName: String, val key: String) : SessionResult {

        /** Without the key, it is a credential. */
        override fun toString() = "Signed"
    }

    /** No answer came. */
    data object Unreachable : SessionResult

    /** Last.fm answered with the error [code], or something that is neither. */
    data class Refused(val code: Int) : SessionResult
}
