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

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable

/**
 * A listen waiting to be sent.
 *
 * @property user the account it is for, it is never sent to another one
 * @property listenedAt when playback began, in seconds since the epoch
 * @property songId the caller's id of the song, for a service that knows it by that
 */
@Serializable
internal data class QueuedListen(
    val user: String,
    val listenedAt: Long,
    val track: String,
    val artist: String,
    val album: String? = null,
    val durationMs: Long? = null,
    val songId: String? = null,
)

/**
 * The listens not yet sent to one service, oldest first, kept in [store] under the key of their
 * account.
 *
 * @param capacity most listens kept under one key, the oldest make room
 */
internal class ListenQueue(
    private val store: ListenStore,
    private val capacity: Int = 10_000,
) {

    private val lock = Mutex()
    private val _changes = MutableStateFlow(0)

    /** Goes up whenever the listens of any key change. */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    /** The listens of [key], oldest first. */
    suspend fun list(key: String): List<QueuedListen> = lock.withLock { store.read(key) }

    suspend fun add(key: String, listen: QueuedListen) = change(key) {
        (it + listen).sortedBy(QueuedListen::listenedAt).takeLast(capacity)
    }

    suspend fun remove(key: String, listens: Collection<QueuedListen>) {
        val removed = listens.toSet()
        change(key) { all -> all.filterNot { it in removed } }
    }

    /** Drops the listens of every account but [user]'s. */
    suspend fun retain(key: String, user: String) =
        change(key) { all -> all.filter { it.user == user } }

    suspend fun clear(key: String) = change(key) { emptyList() }

    private suspend fun change(
        key: String,
        transform: (List<QueuedListen>) -> List<QueuedListen>,
    ) = lock.withLock {
        val old = store.read(key)
        val new = transform(old)
        if (new != old) {
            store.write(key, new)
            _changes.update { it + 1 }
        }
    }
}
