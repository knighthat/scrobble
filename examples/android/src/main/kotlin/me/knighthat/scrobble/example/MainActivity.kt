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

@file:OptIn(ExperimentalScrobbleApi::class)

package me.knighthat.scrobble.example

import android.app.Activity
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.knighthat.scrobble.ExperimentalScrobbleApi
import me.knighthat.scrobble.SignInResult
import me.knighthat.scrobble.Track
import kotlin.time.Duration.Companion.seconds

/** Signs in to ListenBrainz and plays a made up song, which counts after 35 seconds. */
class MainActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val listenBrainz get() = (application as ExampleApp).listenBrainz
    private val tracker get() = (application as ExampleApp).tracker
    private val track = Track("Aurora", "Neon Coast", album = "Tides", duration = 70.seconds)

    // The library keeps tokens in memory only, so the app keeps this one. Use encrypted storage
    // for it in an app of yours, this is a plain file
    private val preferences by lazy { getSharedPreferences("example", MODE_PRIVATE) }

    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val token = EditText(this).apply {
            hint = "ListenBrainz user token"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        status = TextView(this).apply { text = "Signed out" }

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
            addView(token)
            addView(button("Sign in") { signIn(token.text.toString()) })
            addView(button("Play") {
                tracker.play(track)
                tracker.playbackChanged(playing = true)
                show("Playing, it counts after 35 seconds")
            })
            addView(button("Pause") {
                tracker.playbackChanged(playing = false)
                show("Paused")
            })
            addView(button("Send now") {
                scope.launch {
                    val waiting = listenBrainz.waiting.first()
                    show("$waiting waiting: ${listenBrainz.sendNow()}")
                }
            })
            addView(status)
        })

        // Tokens are kept by the app and given again on every start
        preferences.getString("token", null)?.let(::signIn)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun button(label: String, onClick: () -> Unit) =
        Button(this).apply {
            text = label
            setOnClickListener { onClick() }
        }

    private fun signIn(token: String) {
        scope.launch {
            val result = listenBrainz.signIn(token)
            if (result is SignInResult.Success) preferences.edit().putString("token", token).apply()
            show("Sign in: $result")
        }
    }

    private fun show(text: String) = runOnUiThread { status.text = text }
}
