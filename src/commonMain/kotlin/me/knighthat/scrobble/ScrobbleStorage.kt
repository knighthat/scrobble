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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Where the app keeps what must survive a restart: the listens not yet sent, and the name of the
 * account they are for. Tokens are never put in it. Keys start with the app's and the service's name, so
 * every service can share one. [DefaultScrobbleStorage] is one ready made.
 */
interface ScrobbleStorage {

    /** @return the value kept under [key], `null` when there is none */
    suspend fun get(key: String): String?

    /**
     * Replaces the value under [key] in one step: a process killed meanwhile must leave the old one.
     * `null` removes it.
     */
    suspend fun set(key: String, value: String?)
}

private val JSON = Json { ignoreUnknownKeys = true }

/** A [ListenStore] on a [ScrobbleStorage], under keys starting with [prefix]. */
internal class StorageListenStore(
    private val storage: ScrobbleStorage,
    private val prefix: String,
) : ListenStore {

    private val serializer = ListSerializer(QueuedListen.serializer())

    override suspend fun read(key: String): List<QueuedListen> {
        val text = storage.get("$prefix.listens.$key") ?: return emptyList()
        return runCatching { JSON.decodeFromString(serializer, text) }.getOrDefault(emptyList())
    }

    override suspend fun write(key: String, listens: List<QueuedListen>) =
        storage.set(
            "$prefix.listens.$key",
            if (listens.isEmpty()) null else JSON.encodeToString(serializer, listens),
        )
}

/**
 * A [ScrobbleSettings] of one user. The token is kept in memory only, the account's name goes to
 * a [ScrobbleStorage], under a key starting with [prefix].
 */
internal class MemorySettings(
    private val storage: ScrobbleStorage,
    private val prefix: String,
) : ScrobbleSettings {

    private class Account(val user: String, val token: String)

    private val current = MutableStateFlow<Account?>(null)

    override val signedIn: Flow<SignedIn?> =
        current.map { account -> account?.let { SignedIn(KEY, it.user) } }

    override suspend fun key(): String = KEY

    override suspend fun account(): ScrobbleAccount? =
        current.value?.let { ScrobbleAccount(KEY, it.user, it.token) }

    /** The account signed in last, unless it signed out. */
    suspend fun lastUser(): String? = storage.get("$prefix.user")

    override suspend fun signIn(user: String, token: String) {
        storage.set("$prefix.user", user)
        current.value = Account(user, token)
    }

    override suspend fun signOut() {
        current.value = null
        storage.set("$prefix.user", null)
    }

    private companion object {

        const val KEY = "default"
    }
}
