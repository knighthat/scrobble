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

import kotlinx.coroutines.test.runTest
import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem
import kotlinx.io.files.SystemTemporaryDirectory
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class FileStorageTest {

    private val directory =
        Path(SystemTemporaryDirectory, "scrobble-${Random.nextLong().toULong()}")

    @AfterTest
    fun delete() {
        if (!SystemFileSystem.exists(directory)) return
        SystemFileSystem.list(directory).forEach { SystemFileSystem.delete(it) }
        SystemFileSystem.delete(directory)
    }

    @Test
    fun aValueOutlivesItsStorageUntilRemoved() = runTest {
        FileStorage(directory).set("Player.lastfm.user", "first")
        FileStorage(directory).set("Player.lastfm.user", "second")
        assertEquals("second", FileStorage(directory).get("Player.lastfm.user"))
        // Nothing is left beside it
        assertEquals(1, SystemFileSystem.list(directory).size)

        FileStorage(directory).set("Player.lastfm.user", null)
        assertEquals(null, FileStorage(directory).get("Player.lastfm.user"))
    }
}
