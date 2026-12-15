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
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class FileStorageTest {

    private val root = Files.createTempDirectory("scrobble")
    private val directory = root.resolve("data")

    @AfterTest
    fun delete() {
        root.toFile().deleteRecursively()
    }

    @Test
    fun aValueOutlivesItsStorageUntilRemoved() = runTest {
        FileStorage(directory).set("Player.lastfm.account", "first")
        FileStorage(directory).set("Player.lastfm.account", "second")
        assertEquals("second", FileStorage(directory).get("Player.lastfm.account"))

        FileStorage(directory).set("Player.lastfm.account", null)
        assertEquals(null, FileStorage(directory).get("Player.lastfm.account"))
    }

    @Test
    fun aKeyCantLeaveTheDirectory() = runTest {
        FileStorage(directory).set("../My Player/x", "value")

        assertEquals("value", FileStorage(directory).get("../My Player/x"))
        assertEquals(listOf("..%2fMy%20Player%2fx"), directory.toFile().list()?.toList())
        assertEquals(listOf("data"), root.toFile().list()?.toList())
    }
}
