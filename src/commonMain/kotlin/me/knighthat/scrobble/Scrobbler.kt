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

import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * A service that keeps what the user listens to. Sign in, then hand it the song playing now and
 * the listens: they are saved in the [ScrobbleStorage], and sent again when that fails. A
 * [PlayTracker] says when to, from what the player does.
 *
 * Make one of each service: two sharing a storage could send a listen twice.
 */
interface Scrobbler {

    /** Who is signed in, `null` while signed out. */
    val userName: Flow<String?>

    /** How many listens of the signed in account are waiting to be sent. */
    val waiting: Flow<Int>

    /** Whether the waiting listens are being sent now, for a retry button to show it. */
    val sending: StateFlow<Boolean>

    /**
     * Whether the service refused the token signed in with, so a failure notification can tell
     * whether to offer signing in again or [sendNow].
     */
    val signInRejected: Flow<Boolean>

    /**
     * Signs in with [token], a ListenBrainz user token or a Last.fm session key, which the app
     * keeps: it is held in memory only, so call this on every start. Listens waiting for another
     * account are dropped. When the service can't be asked, the account signed in last is assumed.
     *
     * Only the functions here use it, the rest of a service's API takes the token given to it.
     */
    suspend fun signIn(token: String): SignInResult

    /** Signs out, the waiting listens are dropped. */
    suspend fun signOut()

    /** [track] started playing. Returns at once, and is never sent later. */
    fun nowPlaying(track: Track)

    /**
     * [track] was played long enough to count as listened to, its playback began at [startedAt].
     * Returns at once, it is saved and then sent.
     */
    fun scrobble(track: Track, startedAt: Instant)

    /** Sends the waiting listens now, for the user asking, also those held back. */
    suspend fun sendNow(): FlushResult
}
