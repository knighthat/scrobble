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

@file:OptIn(ExperimentalForeignApi::class)

package me.knighthat.scrobble

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import kotlinx.io.buffered
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.readString
import kotlinx.io.writeString
import platform.posix.getenv
import kotlin.random.Random

internal actual fun platformStorage(): ScrobbleStorage = FileStorage(dataDirectory())

private fun environment(name: String): String? = getenv(name)?.toKString()?.takeIf { it.isNotEmpty() }

/** Where the system has apps keep a user's data. */
private fun dataDirectory(): Path {
    // Windows names the directory, elsewhere the XDG rules apply
    val base = environment("APPDATA")
        ?: environment("XDG_DATA_HOME")?.takeIf { it.startsWith("/") }
        ?: (checkNotNull(environment("HOME")) { "There is no home directory to keep files in" }
                + "/.local/share")
    return Path(base, "scrobble")
}

/** A file for every key. */
internal class FileStorage(private val directory: Path) : ScrobbleStorage {

    override suspend fun get(key: String): String? {
        val file = Path(directory, fileName(key))
        if (!SystemFileSystem.exists(file)) return null
        return SystemFileSystem.source(file).buffered().use { it.readString() }
    }

    override suspend fun set(key: String, value: String?) {
        val file = Path(directory, fileName(key))
        if (value == null) {
            SystemFileSystem.delete(file, mustExist = false)
            return
        }

        SystemFileSystem.createDirectories(directory)
        // Written beside it and moved over it, so the old value stays until the new one is whole
        val written = Path(directory, "write-${Random.nextLong().toULong()}.tmp")
        try {
            SystemFileSystem.sink(written).buffered().use { it.writeString(value) }
            SystemFileSystem.atomicMove(written, file)
        } finally {
            SystemFileSystem.delete(written, mustExist = false)
        }
    }
}
