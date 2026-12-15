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

/** How signing in ended. */
sealed interface SignInResult {

    data class Success(val userName: String) : SignInResult

    /** The service doesn't take the token, the user has to get a new one. */
    data object Invalid : SignInResult

    /** No answer came. */
    data object Unreachable : SignInResult

    /** An answer came that says neither, like a server error. [code] is the service's own. */
    data class Refused(val code: Int) : SignInResult
}
