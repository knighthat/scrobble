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

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions

internal actual fun platformStorage(): ScrobbleStorage = FileStorage(dataDirectory())

/** Where the system has apps keep a user's data. */
private fun dataDirectory(): Path {
    val os = System.getProperty("os.name").lowercase()
    val home = System.getProperty("user.home")
    val base = when {
        os.startsWith("windows") -> System.getenv("APPDATA")?.let { Paths.get(it) }
            ?: Paths.get(home, "AppData", "Roaming")

        os.startsWith("mac") -> Paths.get(home, "Library", "Application Support")
        else -> System.getenv("XDG_DATA_HOME")?.takeIf { it.startsWith("/") }?.let { Paths.get(it) }
            ?: Paths.get(home, ".local", "share")
    }
    return base.resolve("scrobble")
}

/** A file for every key, readable by the user alone. */
internal class FileStorage(private val directory: Path) : ScrobbleStorage {

    override suspend fun get(key: String): String? = withContext(Dispatchers.IO) {
        val file = directory.resolve(fileName(key))
        if (Files.exists(file)) Files.readAllBytes(file).decodeToString() else null
    }

    override suspend fun set(key: String, value: String?) = withContext(Dispatchers.IO) {
        val file = directory.resolve(fileName(key))
        if (value == null) {
            Files.deleteIfExists(file)
        } else {
            createDirectory()
            // Only its owner can read a temporary file
            val written = Files.createTempFile(directory, "write", ".tmp")
            try {
                Files.write(written, value.encodeToByteArray())
                Files.move(
                    written,
                    file,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } finally {
                Files.deleteIfExists(written)
            }
        }
        Unit
    }

    private fun createDirectory() {
        if (Files.isDirectory(directory)) return
        Files.createDirectories(directory)
        // Windows has no such permissions, its user directories are private already
        if ("posix" in directory.fileSystem.supportedFileAttributeViews())
            Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("rwx------"))
    }
}
