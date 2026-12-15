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

import android.content.Context
import android.util.AtomicFile
import androidx.startup.Initializer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException

private var appContext: Context? = null

/** Gets the app's context when the app starts, so [DefaultScrobbleStorage] needs none. */
internal class ScrobbleInitializer : Initializer<Unit> {

    override fun create(context: Context) {
        appContext = context.applicationContext
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
}

internal actual fun platformStorage(): ScrobbleStorage = NoBackupStorage()

/** A file for every key, among the app's files that aren't backed up. */
private class NoBackupStorage : ScrobbleStorage {

    private fun file(key: String): AtomicFile {
        val context = checkNotNull(appContext) {
            "DefaultScrobbleStorage has no context, is androidx.startup turned off?"
        }
        return AtomicFile(File(File(context.noBackupFilesDir, "scrobble"), fileName(key)))
    }

    override suspend fun get(key: String): String? = withContext(Dispatchers.IO) {
        try {
            file(key).readFully().decodeToString()
        } catch (e: FileNotFoundException) {
            null
        }
    }

    override suspend fun set(key: String, value: String?) = withContext(Dispatchers.IO) {
        val file = file(key)
        if (value == null) {
            file.delete()
        } else {
            file.baseFile.parentFile?.mkdirs()
            val stream = file.startWrite()
            try {
                stream.write(value.encodeToByteArray())
                file.finishWrite(stream)
            } catch (e: Exception) {
                file.failWrite(stream)
                throw e
            }
        }
    }
}
