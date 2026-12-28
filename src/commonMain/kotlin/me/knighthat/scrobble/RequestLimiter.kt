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

import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The queue every request to a service waits in. At most [requests] start in any [window], in the
 * order they came; a slow one doesn't hold up those behind it.
 *
 * When the service says there were too many, every request waits as long as it asks, and the one
 * it refused goes again first, [attempts] times in all. Then the refusal is the answer.
 *
 * It counts only what goes through it, so an app should give a service one and share it.
 */
class RequestLimiter internal constructor(
    val requests: Int,
    val window: Duration,
    val attempts: Int,
    private val timeSource: TimeSource.WithComparableMarks,
) {

    constructor(
        requests: Int = 1,
        window: Duration = 1.seconds,
        attempts: Int = 3,
    ) : this(requests, window, attempts, TimeSource.Monotonic)

    init {
        require(requests > 0) { "No request could be made" }
        require(!window.isNegative()) { "A window can't be negative" }
        require(attempts > 0) { "A request needs an attempt" }
    }

    private val lock = Mutex()

    /** Goes up whenever who is next, or when, may have changed. */
    private val changes = MutableStateFlow(0)

    /** The requests waiting to start, by the order they came. */
    private val waiting = mutableSetOf<Long>()
    private var arrivals = 0L

    /** When the latest requests started, [requests] at most. */
    private val started = ArrayDeque<ComparableTimeMark>()

    /** Until when the service asked for no requests. */
    private var heldUntil: ComparableTimeMark? = null

    /**
     * Makes [request] when it is its turn.
     *
     * @param refusedFor how long the service asked to wait, when the answer says there were too
     * many requests, else `null`
     */
    internal suspend fun <T> run(refusedFor: (T) -> Duration?, request: suspend () -> T): T {
        val arrival = lock.withLock { arrivals++ }
        var left = attempts
        while (true) {
            awaitTurn(arrival)
            val answer = request()
            val wait = refusedFor(answer) ?: return answer
            hold(wait)
            if (--left == 0) return answer
        }
    }

    /** Starts nothing for [duration]. */
    internal suspend fun hold(duration: Duration) {
        lock.withLock {
            val until = timeSource.markNow() + duration
            if (heldUntil?.let { it < until } != false) heldUntil = until
        }
        changes.update { it + 1 }
    }

    private suspend fun awaitTurn(arrival: Long) {
        lock.withLock { waiting.add(arrival) }
        changes.update { it + 1 }
        try {
            while (true) {
                val seen = changes.value
                var delay: Duration? = null
                val isTurn = lock.withLock {
                    // Only the one next in line watches the clock
                    if (arrival != waiting.min()) return@withLock false

                    val left = timeLeft()
                    if (left.isPositive()) {
                        delay = left
                        false
                    } else {
                        started.addLast(timeSource.markNow())
                        while (started.size > requests) started.removeFirst()
                        true
                    }
                }
                if (isTurn) return

                val wait = delay
                if (wait == null)
                    changes.first { it != seen }
                else
                    withTimeoutOrNull(wait) { changes.first { it != seen } }
            }
        } finally {
            // Also when cancelled, the next one must not wait for it
            withContext(NonCancellable) { lock.withLock { waiting.remove(arrival) } }
            changes.update { it + 1 }
        }
    }

    /** How long until a request may start. */
    private fun timeLeft(): Duration {
        val held = heldUntil?.let { -it.elapsedNow() } ?: Duration.ZERO
        val full =
            if (started.size < requests) Duration.ZERO
            else window - started.first().elapsedNow()
        return maxOf(held, full)
    }
}
