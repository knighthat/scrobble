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
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class PlayTrackerTest {

    private val started = mutableListOf<String>()
    private val listened = mutableListOf<String>()

    private val track = Track("Aurora", "Neon Coast", duration = 200.seconds)
    private val next = Track("Tides", "Neon Coast", duration = 200.seconds)

    private fun TestScope.tracker() = PlayTracker(
        onStarted = { started += it.title },
        onListened = { track, _ -> listened += track.title },
        scope = backgroundScope,
        timeSource = testScheduler.timeSource,
    )

    private fun TestScope.pass(seconds: Int) {
        advanceTimeBy(seconds.seconds)
        runCurrent()
    }

    @Test
    fun aPlayStartsOnceAndCountsAfterHalfTheSong() = runTest {
        val tracker = tracker()
        tracker.play(track)
        tracker.playbackChanged(true)
        pass(99)
        assertEquals(emptyList<String>(), listened)

        pass(2)
        pass(10.minutes.inWholeSeconds.toInt())

        assertEquals(listOf("Aurora"), started)
        assertEquals(listOf("Aurora"), listened)
    }

    @Test
    fun aPauseAddsNothingAndSpeedAddsMore() = runTest {
        val tracker = tracker()
        tracker.play(track)
        tracker.playbackChanged(true)
        pass(40)
        tracker.playbackChanged(false)
        pass(500)
        assertEquals(emptyList<String>(), listened)

        tracker.playbackChanged(true, speed = 2f)
        pass(31)

        assertEquals(listOf("Aurora"), listened)
    }

    @Test
    fun aSongSkippedEarlyDoesNotCount() = runTest {
        val tracker = tracker()
        tracker.play(track)
        tracker.playbackChanged(true)
        pass(30)
        tracker.play(next)
        pass(101)

        assertEquals(listOf("Aurora", "Tides"), started)
        assertEquals(listOf("Tides"), listened)
    }
}
