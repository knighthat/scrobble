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

import kotlinx.coroutines.flow.Flow

/**
 * Who is signed in.
 *
 * @property key what the waiting listens are kept under, see [ListenStore]. An app with one user
 * can always give the same one, an app with several user profiles gives the profile's id
 * @property user the account's name
 */
internal data class SignedIn(val key: String, val user: String)

/**
 * The account signed in to at a service.
 *
 * @property key see [SignedIn.key]
 * @property user the account's name
 * @property token signs what is sent for it
 */
internal class ScrobbleAccount(val key: String, val user: String, val token: String)

/** What the user chose for one service, and who is signed in to it. The caller keeps both. */
internal interface ScrobbleSettings {

    /** Who is signed in, `null` while signed out. */
    val signedIn: Flow<SignedIn?>

    /** Whether listens are sent at all. */
    suspend fun isEnabled(): Boolean = true

    /** Whether [track] is sent, `false` while nothing is. */
    suspend fun allows(track: Track): Boolean = isEnabled()

    /** The key in use now, signed in or not. */
    suspend fun key(): String

    /** The account signed in now, `null` while signed out. */
    suspend fun account(): ScrobbleAccount?

    /** Keeps the account, returns once it is saved. */
    suspend fun signIn(user: String, token: String)

    /** Forgets the account. */
    suspend fun signOut()
}
