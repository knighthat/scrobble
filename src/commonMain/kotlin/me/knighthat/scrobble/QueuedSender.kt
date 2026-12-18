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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Instant

/** Sends the waiting listens later, like once the network is back. */
internal fun interface ListenRetryScheduler {

    fun schedule()
}

/** How a try to send the waiting listens ended. */
enum class FlushResult(
    /** Whether trying again later may send them. */
    val isRetryable: Boolean = false,
) {
    /** Nothing is waiting. */
    DONE,

    /** Sending is turned off. */
    OFF,
    SIGNED_OUT,
    SIGN_IN_REJECTED,
    EMAIL_NOT_VERIFIED,

    /** The device is offline, nothing was tried. */
    NO_NETWORK(true),
    UNREACHABLE(true),
    REFUSED(true),
    RATE_LIMITED(true),
}

/**
 * Hears of every send that failed and the user should know about, see [FlushResult]: never
 * [FlushResult.DONE], [FlushResult.OFF] or [FlushResult.SIGNED_OUT].
 */
fun interface ListenFailureReporter {

    /** @param isReply whether it answers the user asking to send */
    fun report(failure: FlushResult, isReply: Boolean)
}

/**
 * Whether anything can be sent now. Without one, every send is tried; with one, a send made while
 * it says no isn't tried and ends as [FlushResult.NO_NETWORK], which the user is told of only when
 * they asked to send.
 */
fun interface NetworkStatus {

    fun isAvailable(): Boolean
}

/**
 * Tells one [service] what the user listens to. A listen is saved to [queue] first and leaves it
 * once the service takes it, so none is lost while offline. A sign in the service rejects isn't
 * tried again until the user signs in again, asks to try again ([sendNow]) or the app restarts.
 * Nothing is sent without a network. Failures go to [failures]; the song playing now only reports
 * what is wrong with the account, nothing is lost otherwise, and being offline is only said to a
 * user asking to send.
 *
 * @param name what the logs call the service
 * @param scope sends on it, should live as long as the app
 * @param retries asked to call [send] again after a send that may succeed later
 * @param network by default every send is tried
 */
internal class QueuedSender(
    private val name: String,
    private val service: ScrobbleService,
    private val queue: ListenQueue,
    private val settings: ScrobbleSettings,
    private val scope: CoroutineScope,
    private val retries: ListenRetryScheduler = ListenRetryScheduler {},
    private val failures: ListenFailureReporter = ListenFailureReporter { _, _ -> },
    private val network: NetworkStatus = NetworkStatus { true },
) {

    private val logger = KtorSimpleLogger(name)
    private val flushing = Mutex()
    private val _rejectedToken = MutableStateFlow<String?>(null)
    private val _sending = MutableStateFlow(false)

    /** The token the service last refused, `null` when none was. */
    val rejectedToken: StateFlow<String?> = _rejectedToken.asStateFlow()

    /** Whether the service refused the token last used. */
    val signInRejected: Flow<Boolean> get() = rejectedToken.map { it != null }

    /** Whether the waiting listens are being sent. */
    val sending: StateFlow<Boolean> = _sending.asStateFlow()

    /** Who is signed in, `null` while signed out. */
    val user: Flow<String?> get() = settings.signedIn.map { it?.user }

    /** How many listens of the signed in account are waiting. */
    val waiting: Flow<Int>
        get() = combine(settings.signedIn, queue.changes) { signedIn, _ ->
            if (signedIn == null)
                0
            else
                queue.list(signedIn.key).count { it.user == signedIn.user }
        }.distinctUntilChanged()

    fun listening(track: Track) = launch {
        if (!settings.allows(track)) return@launch
        val account = settings.account() ?: return@launch
        if (account.token == _rejectedToken.value || !network.isAvailable()) return@launch

        // Never sent later, it is only true now
        val playing = track.copy(artist = service.artistOf(track))
        when (service.nowPlaying(account.token, playing)) {
            SendResult.SignInRejected -> reject(account.token, isReply = false)
            SendResult.EmailNotVerified ->
                fail(FlushResult.EMAIL_NOT_VERIFIED, isReply = false)

            else -> Unit
        }
    }

    fun submit(track: Track, startedAt: Instant) = launch {
        if (!settings.allows(track) || !service.accepts(track, startedAt)) return@launch
        val account = settings.account() ?: return@launch

        queue.add(
            account.key,
            QueuedListen(
                user = account.user,
                listenedAt = startedAt.epochSeconds,
                track = track.title,
                artist = service.artistOf(track),
                album = track.album,
                durationMs = track.duration?.inWholeMilliseconds,
                songId = track.songId.ifEmpty { null },
            )
        )
        send()
    }

    /**
     * Signs in as [user], whose requests [token] signs; the service has said it takes it. Listens
     * waiting for another account are dropped.
     */
    suspend fun signIn(user: String, token: String) {
        queue.retain(settings.key(), user)
        settings.signIn(user, token)
        _rejectedToken.value = null
        logger.info("Signed in")
        launch { send() }
    }

    /** Signs out, the waiting listens are dropped. */
    suspend fun signOut() {
        queue.clear(settings.key())
        settings.signOut()
        _rejectedToken.value = null
        logger.info("Signed out")
    }

    /**
     * Like [send], for the user asking: a token the server refused is tried once more, and every
     * failure is reported as the answer.
     */
    suspend fun sendNow(): FlushResult {
        _rejectedToken.value = null
        return send(isReply = true)
    }

    /** Sends the waiting listens, and plans another try when this one may succeed later. */
    suspend fun send(): FlushResult = send(isReply = false)

    /** Sends the waiting listens of the signed in account, oldest first. */
    suspend fun flush(): FlushResult = flush(isReply = false)

    private suspend fun send(isReply: Boolean): FlushResult =
        flush(isReply).also { if (it.isRetryable) retries.schedule() }

    private suspend fun flush(isReply: Boolean): FlushResult = flushing.withLock {
        _sending.value = true
        try {
            sendWaiting(isReply)
        } finally {
            _sending.value = false
        }
    }

    private suspend fun sendWaiting(isReply: Boolean): FlushResult {
        while (true) {
            if (!settings.isEnabled()) return FlushResult.OFF
            val account = settings.account() ?: return FlushResult.SIGNED_OUT
            val batch = queue.list(account.key)
                .filter { it.user == account.user }
                .take(service.batchSize)
            if (batch.isEmpty()) return FlushResult.DONE
            // Reported when the server refused it, not again for every listen after
            if (account.token == _rejectedToken.value) return FlushResult.SIGN_IN_REJECTED
            if (!network.isAvailable())
                return if (isReply)
                    fail(FlushResult.NO_NETWORK, isReply = true)
                else
                    FlushResult.NO_NETWORK

            when (service.submit(account.token, batch)) {
                SendResult.Accepted -> {
                    queue.remove(account.key, batch)
                    logger.info("Sent ${batch.size} listens")
                }

                SendResult.Rejected -> {
                    // Kept, they would hold back every listen after them for good
                    queue.remove(account.key, batch)
                    logger.warn("The service rejected ${batch.size} listens, dropped")
                }

                SendResult.SignInRejected -> return reject(account.token, isReply)
                SendResult.EmailNotVerified ->
                    return fail(FlushResult.EMAIL_NOT_VERIFIED, isReply)

                SendResult.RateLimited -> return fail(FlushResult.RATE_LIMITED, isReply)
                SendResult.Unreachable -> return fail(FlushResult.UNREACHABLE, isReply)
                SendResult.Refused -> return fail(FlushResult.REFUSED, isReply)
            }
        }
    }

    private fun reject(token: String, isReply: Boolean): FlushResult {
        _rejectedToken.value = token
        return fail(FlushResult.SIGN_IN_REJECTED, isReply)
    }

    private fun fail(failure: FlushResult, isReply: Boolean): FlushResult {
        logger.warn("Couldn't send: ${failure.name}")
        failures.report(failure, isReply)
        return failure
    }

    /** Runs [block] on [scope], a failure like a full disk only ends in the log. */
    private fun launch(block: suspend CoroutineScope.() -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.warn("Couldn't handle a listen", e)
            }
        }
    }
}
