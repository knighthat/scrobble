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

import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select

/**
 * Follows the player and says when a song starts and when a play of it counts as listened to:
 * after half of it, or 4 minutes when that is less or the length isn't known. Pauses, loading and
 * seeking add nothing, and a faster speed adds more.
 *
 * One tracker can feed every service:
 *
 * ```
 * PlayTracker(
 *     onStarted = { lastFm.nowPlaying(it) },
 *     onListened = { track, startedAt -> lastFm.scrobble(track, startedAt) },
 * )
 * ```
 */
class PlayTracker internal constructor(
    private val onStarted: (Track) -> Unit,
    private val onListened: (Track, Instant) -> Unit,
    scope: CoroutineScope,
    private val timeSource: TimeSource,
) {

    /**
     * @param onStarted a play began
     * @param onListened a play counts, its playback began at the given time
     * @param scope should live as long as the app
     */
    constructor(
        onStarted: (Track) -> Unit = {},
        onListened: (Track, Instant) -> Unit,
        scope: CoroutineScope = defaultScope(),
    ) : this(onStarted, onListened, scope, TimeSource.Monotonic)

    private sealed interface Event {

        class Play(val track: Track) : Event

        class Playback(val playing: Boolean, val speed: Float) : Event
    }

    private val events = Channel<Event>(Channel.UNLIMITED)

    init {
        scope.launch { follow() }
    }

    /**
     * A new play of [track] begins, playing or paused as the last [playbackChanged] said. Call it
     * again when the same song starts over.
     */
    fun play(track: Track) {
        events.trySend(Event.Play(track))
    }

    /** Playback started or stopped, or its speed changed. */
    fun playbackChanged(playing: Boolean, speed: Float = 1f) {
        events.trySend(Event.Playback(playing, speed))
    }

    /** Handles one event at a time, and wakes when the song playing is due to count. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun follow() {
        val time = PlayTime(timeSource)
        var track: Track? = null
        var startedAt: Instant? = null
        var playing = false
        var speed = 1f

        while (true) {
            val timeLeft = track?.let { time.timeLeft(it.duration) }
            val event = select<Event?> {
                events.onReceive { it }
                if (timeLeft != null) onTimeout(timeLeft + 1.milliseconds) { null }
            }

            // Before the event, which may replace the song that just became due
            val song = track
            val began = startedAt
            if (song != null && began != null && time.countIfDue(song.duration))
                onListened(song, began)

            when (event) {
                is Event.Play -> {
                    track = event.track
                    startedAt = null
                    time.reset()
                    time.update(playing, speed)
                }

                is Event.Playback -> {
                    playing = event.playing
                    speed = event.speed
                    time.update(playing, speed)
                }

                null -> Unit
            }

            val current = track
            if (playing && startedAt == null && current != null) {
                startedAt = Clock.System.now()
                onStarted(current)
            }
        }
    }
}
