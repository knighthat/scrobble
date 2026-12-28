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

/** What a queue does with listens the service didn't take. */
enum class RetryAction {

    /** Keeps them, and tries again after a while and with the next listen. */
    Resend,

    /** Keeps them, and tries nothing until the user signs in again or asks to send. */
    Hold,

    /** Forgets them, they are lost. */
    Drop,
}

/**
 * A send the service didn't take.
 *
 * @property code the service's own error code, or the HTTP status, `null` when there is none
 * @property listens how many were sent, 0 for the song playing now
 * @property attempts how many sends in a row failed, this one included
 */
data class SendFailure(
    val reason: Reason,
    val code: Int?,
    val listens: Int,
    val attempts: Int,
) {

    enum class Reason {
        /** No answer came. */
        Unreachable,

        /** Too many requests, still after waiting as long as asked. */
        RateLimited,

        /** An error that is none of the others, like the server being down. */
        ServerError,

        /** The token or session key is no good. */
        SignInRejected,

        /** The account has no verified email address, so nothing is taken from it. */
        EmailNotVerified,

        /** The service can't read a listen, sending it again won't help. */
        Invalid,
    }
}

/** Decides, for the app, what becomes of listens that couldn't be sent. */
fun interface RetryRules {

    fun decide(failure: SendFailure): RetryAction
}

/**
 * Drops what the service can't read, holds everything while the sign in is rejected, and sends
 * again in every other case. An app can change some and leave the rest to it:
 *
 * ```
 * RetryRules { if (it.attempts > 20) RetryAction.Drop else DefaultRetryRules.decide(it) }
 * ```
 */
val DefaultRetryRules: RetryRules = RetryRules {
    when (it.reason) {
        SendFailure.Reason.Invalid -> RetryAction.Drop
        SendFailure.Reason.SignInRejected -> RetryAction.Hold
        else -> RetryAction.Resend
    }
}
