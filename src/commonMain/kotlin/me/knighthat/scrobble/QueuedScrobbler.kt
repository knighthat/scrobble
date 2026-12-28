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
 * [Scrobbler] on an [AccountQueue], made when it is first used, so an app that only reads from a
 * service has no queue and no storage.
 */
internal abstract class QueuedScrobbler : Scrobbler {

    protected val queue: AccountQueue by lazy { createQueue() }

    protected abstract fun createQueue(): AccountQueue

    override val userName: Flow<String?> get() = queue.user

    override val waiting: Flow<Int> get() = queue.waiting

    override val sending: StateFlow<Boolean> get() = queue.sending

    override val signInRejected: Flow<Boolean> get() = queue.signInRejected

    override suspend fun signIn(token: String): SignInResult = queue.signIn(token)

    override suspend fun signOut() = queue.signOut()

    override fun nowPlaying(track: Track) = queue.nowPlaying(track)

    override fun scrobble(track: Track, startedAt: Instant) = queue.submit(track, startedAt)

    override suspend fun sendNow(): FlushResult = queue.sendNow()
}
