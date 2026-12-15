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

@file:OptIn(ExperimentalWasmJsInterop::class)

package me.knighthat.scrobble

import kotlin.js.ExperimentalWasmJsInterop

private fun getItem(key: String): String? = js("localStorage.getItem(key)")

private fun setItem(key: String, value: String): Unit = js("localStorage.setItem(key, value)")

private fun removeItem(key: String): Unit = js("localStorage.removeItem(key)")

internal actual fun platformStorage(): ScrobbleStorage = object : ScrobbleStorage {

    override suspend fun get(key: String): String? = getItem("scrobble.$key")

    override suspend fun set(key: String, value: String?) =
        if (value == null) removeItem("scrobble.$key") else setItem("scrobble.$key", value)
}
