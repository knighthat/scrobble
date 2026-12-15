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

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Where [ListenQueue] keeps the waiting listens. [QueuedListen] is `@Serializable`, so they can be
 * written as JSON.
 *
 * Calls are made one at a time, on the caller's thread: a store that blocks moves off it itself.
 * Every service needs a store of its own.
 */
internal interface ListenStore {

    /** @return the listens kept under [key], empty when there are none or they can't be read */
    suspend fun read(key: String): List<QueuedListen>

    /**
     * Replaces the listens kept under [key], in one step: a process killed meanwhile must leave the
     * old ones. An empty list removes them.
     */
    suspend fun write(key: String, listens: List<QueuedListen>)
}

/** Keeps the listens in memory only, they are lost with the process. */
internal class InMemoryListenStore : ListenStore {

    private val lock = Mutex()
    private val listensByKey = mutableMapOf<String, List<QueuedListen>>()

    override suspend fun read(key: String): List<QueuedListen> =
        lock.withLock { listensByKey[key].orEmpty() }

    override suspend fun write(key: String, listens: List<QueuedListen>) {
        lock.withLock {
            if (listens.isEmpty())
                listensByKey.remove(key)
            else
                listensByKey[key] = listens.toList()
        }
    }
}
