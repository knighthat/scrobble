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

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class PlayTrackerTest {

    private val time = TestTimeSource()
    private val tracker = PlayTracker(time)

    @Test
    fun halfOfAShortSongCounts() = assertEquals(100.seconds, listenThreshold(200.seconds))

    @Test
    fun fourMinutesCountForALongSongAndAnUnknownLength() {
        assertEquals(4.minutes, listenThreshold(20.minutes))
        assertEquals(4.minutes, listenThreshold(null))
    }

    @Test
    fun aPlayCountsOnce() {
        tracker.update(true, 1f)
        time += 99.seconds
        assertFalse(tracker.countIfDue(200.seconds))
        time += 1.seconds
        assertTrue(tracker.countIfDue(200.seconds))
        assertFalse(tracker.countIfDue(200.seconds))
        assertNull(tracker.timeLeft(200.seconds))
    }

    @Test
    fun pausesAddNothing() {
        tracker.update(true, 1f)
        time += 60.seconds
        tracker.update(false, 1f)
        time += 10.minutes
        assertNull(tracker.timeLeft(200.seconds))
        tracker.update(true, 1f)
        assertEquals(40.seconds, tracker.timeLeft(200.seconds))
    }

    @Test
    fun aFasterSpeedPlaysMoreOfTheSong() {
        tracker.update(true, 2f)
        assertEquals(50.seconds, tracker.timeLeft(200.seconds))
        time += 50.seconds
        assertTrue(tracker.countIfDue(200.seconds))
    }

    @Test
    fun aResetStartsOver() {
        tracker.update(true, 1f)
        time += 100.seconds
        assertTrue(tracker.countIfDue(200.seconds))
        tracker.reset()
        assertFalse(tracker.isCounted)
        assertFalse(tracker.countIfDue(200.seconds))
    }
}
