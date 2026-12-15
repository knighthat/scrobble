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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ClientInfoTest {

    @Test
    fun theUserAgentNamesTheApp() = assertEquals(
        "Player/1.0 ( https://example.com )",
        ClientInfo("Player", "1.0", "https://example.com").userAgent,
    )

    @Test
    fun blankOrUnsendableValuesAreRefused() {
        assertFailsWith<IllegalArgumentException> { ClientInfo(" ", "1.0", "dev@example.com") }
        assertFailsWith<IllegalArgumentException> { ClientInfo("Player", "", "dev@example.com") }
        assertFailsWith<IllegalArgumentException> { ClientInfo("Player", "1.0", "a\nb") }
    }
}
