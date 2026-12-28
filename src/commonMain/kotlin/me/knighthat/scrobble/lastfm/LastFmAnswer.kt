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

package me.knighthat.scrobble.lastfm

import me.knighthat.scrobble.ExperimentalScrobbleApi

/** What Last.fm answered. */
@ExperimentalScrobbleApi
sealed interface LastFmAnswer<out T> {

    data class Success<out T>(val body: T) : LastFmAnswer<T>

    /** Last.fm answered with the error [code] (its own or the HTTP status), or something unreadable. */
    data class Refused(val code: Int) : LastFmAnswer<Nothing>

    /** No answer came. */
    data object Unreachable : LastFmAnswer<Nothing>
}

/** The time a user's top lists are counted over. */
@ExperimentalScrobbleApi
enum class LastFmPeriod(internal val value: String) {
    Overall("overall"),
    Week("7day"),
    Month("1month"),
    Quarter("3month"),
    HalfYear("6month"),
    Year("12month"),
}

/** What a user's personal tag was put on. */
@ExperimentalScrobbleApi
enum class LastFmTaggingType(internal val value: String) {
    Artist("artist"),
    Album("album"),
    Track("track"),
}
