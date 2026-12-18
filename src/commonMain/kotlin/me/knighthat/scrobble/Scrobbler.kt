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

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Instant

/**
 * A service that is told what the user listens to.
 *
 * Tell it what the player does with [play] and [playbackChanged], it sends the song playing now and
 * counts the listens on its own. A player that counts them itself calls [listening] and [submit]
 * instead, never both ways for the same play.
 */
interface Scrobbler {

    /** Who is signed in, `null` while signed out. */
    val user: Flow<String?>

    /** How many listens of the signed in account are waiting to be sent. */
    val waiting: Flow<Int>

    /** Whether the waiting listens are being sent now, for a retry button to show it. */
    val sending: StateFlow<Boolean>

    /**
     * Whether the service refused the token signed in with. Nothing is sent until the user signs in
     * again or asks to send ([sendNow]), so a failure notification can tell which of the two to offer.
     */
    val signInRejected: Flow<Boolean>

    /**
     * Signs in with [token], which the app keeps: it is held in memory only, so call this on every
     * start. It is a ListenBrainz user token or a Last.fm session key. Listens waiting for another
     * account are dropped.
     *
     * When the service can't be asked, the account signed in last is assumed.
     */
    suspend fun signIn(token: String): SignInResult

    /** Signs out, the waiting listens are dropped. */
    suspend fun signOut()

    /**
     * A new play of [track] begins, playing or paused as the last [playbackChanged] said. Call it
     * again when the same song starts over.
     */
    fun play(track: Track)

    /** Playback started or stopped, or its speed changed. */
    fun playbackChanged(playing: Boolean, speed: Float = 1f)

    /** [track] started playing. Returns at once, it is sent on the service's own. */
    fun listening(track: Track)

    /**
     * [track] was played long enough to count as listened to, its playback began at [startedAt].
     * Returns at once, it is sent on the service's own.
     */
    fun submit(track: Track, startedAt: Instant)

    /** Sends the waiting listens now, for the user asking. */
    suspend fun sendNow(): FlushResult
}
