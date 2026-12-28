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

import io.ktor.util.logging.KtorSimpleLogger
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

internal fun defaultScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/**
 * The listen queue of a service: the waiting listens in the app's [ScrobbleStorage], the token in
 * memory, and sending again what couldn't be sent.
 */
internal class AccountQueue(
    name: String,
    appName: String,
    service: ScrobbleService,
    config: ServiceConfig,
    /** Asks the service whose a token is. */
    private val check: suspend (token: String) -> SignInResult,
) {

    private val logger = KtorSimpleLogger(name)

    /** Apps may share a storage, so its keys say whose they are. */
    private val prefix = "$appName.${name.lowercase()}"
    private val retryRequests = Channel<Unit>(Channel.CONFLATED)
    private val storage = config.storage ?: DefaultScrobbleStorage()
    private val scope = config.scope ?: defaultScope()
    private val settings = MemorySettings(storage, prefix)

    private val sender = QueuedSender(
        name = name,
        service = service,
        queue = ListenQueue(StorageListenStore(storage, prefix)),
        settings = settings,
        scope = scope,
        rules = config.rules,
        retries = { retryRequests.trySend(Unit) },
        failures = config.failures,
        network = config.network,
    )

    init {
        scope.launch {
            for (request in retryRequests) {
                delay(config.retryDelay)
                sendLeftOver()
            }
        }
    }

    val user: Flow<String?> get() = sender.user

    val waiting: Flow<Int> get() = sender.waiting

    val sending: StateFlow<Boolean> get() = sender.sending

    val signInRejected: Flow<Boolean> get() = sender.signInRejected

    suspend fun signIn(token: String): SignInResult {
        val trimmed = token.trim()
        return when (val result = check(trimmed)) {
            is SignInResult.Success -> {
                sender.signIn(result.userName, trimmed)
                result
            }

            SignInResult.Invalid -> result
            // Offline, like at an app's start, the token is taken to be the last account's
            else -> {
                val user = settings.lastUser() ?: return result
                sender.signIn(user, trimmed)
                SignInResult.Success(user)
            }
        }
    }

    /** Signs in as [user], for when it is known whose the token is. */
    suspend fun signInAs(user: String, token: String) = sender.signIn(user, token.trim())

    suspend fun signOut() = sender.signOut()

    fun nowPlaying(track: Track) = sender.listening(track)

    fun submit(track: Track, startedAt: Instant) = sender.submit(track, startedAt)

    suspend fun sendNow(): FlushResult = sender.sendNow()

    private suspend fun sendLeftOver() {
        try {
            sender.flush()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warn("Couldn't send the waiting listens", e)
        }
    }
}
