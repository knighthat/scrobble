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

import io.ktor.client.HttpClient
import io.ktor.util.logging.KtorSimpleLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlin.time.TimeSource

/** How long after a failed send the next try is made. */
private val RETRY_DELAY = 5.minutes

/** Shared by every scrobbler that isn't given a client. */
internal val defaultHttpClient: HttpClient by lazy { HttpClient() }

internal fun defaultScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/**
 * What every [Scrobbler] of this library does: keeps the waiting listens in the app's
 * [ScrobbleStorage] and the token in memory, follows the player, and sends again what couldn't be
 * sent.
 */
abstract class BaseScrobbler internal constructor(
    name: String,
    appName: String,
    service: ScrobbleService,
    storage: ScrobbleStorage,
    failures: ListenFailureReporter,
    scope: CoroutineScope,
    private val timeSource: TimeSource,
    network: NetworkStatus = NetworkStatus { true },
) : Scrobbler {

    private sealed interface Event {

        class Play(val track: Track) : Event

        class Playback(val playing: Boolean, val speed: Float) : Event
    }

    private val logger = KtorSimpleLogger(name)

    /** Apps may share a storage, so its keys say whose they are. */
    private val prefix = "$appName.${name.lowercase()}"
    private val events = Channel<Event>(Channel.UNLIMITED)
    private val retryRequests = Channel<Unit>(Channel.CONFLATED)

    private val settings = MemorySettings(storage, prefix)

    private val sender = QueuedSender(
        name = name,
        service = service,
        queue = ListenQueue(StorageListenStore(storage, prefix)),
        settings = settings,
        scope = scope,
        retries = { retryRequests.trySend(Unit) },
        failures = failures,
        network = network,
    )

    init {
        scope.launch { followPlayer() }
        scope.launch {
            for (request in retryRequests) {
                delay(RETRY_DELAY)
                sendLeftOver()
            }
        }
    }

    final override val user: Flow<String?> get() = sender.user

    final override val waiting: Flow<Int> get() = sender.waiting

    final override val sending: StateFlow<Boolean> get() = sender.sending

    final override val signInRejected: Flow<Boolean> get() = sender.signInRejected

    final override suspend fun signIn(token: String): SignInResult {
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

    /** Signs in as [user], for a service that can't tell whose a token is. */
    internal suspend fun signInAs(user: String, token: String) = sender.signIn(user, token.trim())

    /** Asks the service whose [token] is. */
    internal abstract suspend fun check(token: String): SignInResult

    final override suspend fun signOut() = sender.signOut()

    final override fun play(track: Track) {
        events.trySend(Event.Play(track))
    }

    final override fun playbackChanged(playing: Boolean, speed: Float) {
        events.trySend(Event.Playback(playing, speed))
    }

    final override fun listening(track: Track) = sender.listening(track)

    final override fun submit(track: Track, startedAt: Instant) = sender.submit(track, startedAt)

    final override suspend fun sendNow(): FlushResult = sender.sendNow()

    private suspend fun sendLeftOver() {
        try {
            sender.send()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warn("Couldn't send the waiting listens", e)
        }
    }

    /** Handles one event at a time, and wakes when the song playing is due to count. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun followPlayer() {
        val tracker = PlayTracker(timeSource)
        var track: Track? = null
        var startedAt: Instant? = null
        var playing = false
        var speed = 1f

        while (true) {
            val timeLeft = track?.let { tracker.timeLeft(it.duration) }
            val event = select<Event?> {
                events.onReceive { it }
                if (timeLeft != null) onTimeout(timeLeft + 1.milliseconds) { null }
            }

            // Before the event, which may replace the song that just became due
            val song = track
            val began = startedAt
            if (song != null && began != null && tracker.countIfDue(song.duration))
                submit(song, began)

            when (event) {
                is Event.Play -> {
                    track = event.track
                    startedAt = null
                    tracker.reset()
                    tracker.update(playing, speed)
                }

                is Event.Playback -> {
                    playing = event.playing
                    speed = event.speed
                    tracker.update(playing, speed)
                }

                null -> Unit
            }

            val current = track
            if (playing && startedAt == null && current != null) {
                startedAt = Clock.System.now()
                listening(current)
            }
        }
    }
}
