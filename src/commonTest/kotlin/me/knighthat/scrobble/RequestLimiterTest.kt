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

@file:OptIn(ExperimentalCoroutinesApi::class)

package me.knighthat.scrobble

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class RequestLimiterTest {

    private fun TestScope.limiter(requests: Int = 1, window: Duration = 1.seconds, attempts: Int = 3) =
        RequestLimiter(requests, window, attempts, testScheduler.timeSource)

    /** What was started, and after how many milliseconds. */
    private val starts = mutableListOf<Pair<String, Long>>()

    private fun TestScope.start(limiter: RequestLimiter, name: String, takes: Duration = Duration.ZERO) =
        launch {
            limiter.run<Unit>(refusedFor = { null }) {
                starts += name to testScheduler.currentTime
                delay(takes)
            }
        }

    @Test
    fun requestsStartNoFasterThanAllowedAndInOrder() = runTest {
        val limiter = limiter()

        listOf("a", "b", "c").forEach { start(limiter, it) }
        advanceUntilIdle()

        assertEquals(listOf("a" to 0L, "b" to 1000L, "c" to 2000L), starts)
    }

    @Test
    fun aWindowAllowsAsManyAtOnceAsItHolds() = runTest {
        val limiter = limiter(requests = 5)

        repeat(7) { start(limiter, "$it") }
        advanceUntilIdle()

        assertEquals(listOf(0L, 0L, 0L, 0L, 0L, 1000L, 1000L), starts.map { it.second })
    }

    @Test
    fun aSlowRequestDoesNotHoldUpTheNext() = runTest {
        val limiter = limiter()

        start(limiter, "slow", takes = 40.seconds)
        start(limiter, "next")
        advanceUntilIdle()

        assertEquals(listOf("slow" to 0L, "next" to 1000L), starts)
    }

    @Test
    fun aRefusedRequestGoesAgainBeforeThoseBehindIt() = runTest {
        val limiter = limiter()
        var refusals = 1

        launch {
            limiter.run<Boolean>(refusedFor = { if (it) 10.seconds else null }) {
                starts += "refused" to testScheduler.currentTime
                refusals-- > 0
            }
        }
        start(limiter, "behind")
        advanceUntilIdle()

        assertEquals(listOf("refused" to 0L, "refused" to 10_000L, "behind" to 11_000L), starts)
    }

    @Test
    fun theRefusalIsTheAnswerAfterTheLastAttempt() = runTest {
        var made = 0

        val answer = limiter().run<Int>(refusedFor = { 5.seconds }) { ++made }

        assertEquals(3, answer)
        assertEquals(10_000, testScheduler.currentTime)
    }

    @Test
    fun aCancelledRequestLeavesTheQueue() = runTest {
        val limiter = limiter()

        start(limiter, "first")
        val cancelled = start(limiter, "cancelled")
        start(limiter, "last")
        runCurrent()
        cancelled.cancel()
        advanceUntilIdle()

        assertEquals(listOf("first" to 0L, "last" to 1000L), starts)
    }

    @Test
    fun cancellingARequestBeingMadeDoesNotStopTheQueue() = runTest {
        val limiter = limiter()

        val stuck = launch { limiter.run<Unit>(refusedFor = { null }) { awaitCancellation() } }
        start(limiter, "next")
        advanceTimeBy(500)
        stuck.cancel()
        advanceUntilIdle()

        assertEquals(listOf("next" to 1000L), starts)
    }
}
