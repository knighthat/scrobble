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

package me.knighthat.scrobble.lastfm

import kotlin.test.Test
import kotlin.test.assertEquals

class Md5Test {

    private fun md5(text: String) = text.encodeToByteArray().md5Hex()

    /** The test suite of RFC 1321. */
    @Test
    fun theReferenceValuesComeOut() {
        val expected = mapOf(
            "" to "d41d8cd98f00b204e9800998ecf8427e",
            "a" to "0cc175b9c0f1b6a831c399e269772661",
            "abc" to "900150983cd24fb0d6963f7d28e17f72",
            "message digest" to "f96b697d7cb7938d525a2f31aaf161d0",
            "abcdefghijklmnopqrstuvwxyz" to "c3fcd3d76192e4007dfb496cca67e13b",
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789" to
                    "d174ab98d277d9f5a5611c2c9f419d9f",
            "1234567890".repeat(8) to "57edf4a22be3c955ac49da2e2107b67a",
        )
        for ([text, hash] in expected)
            assertEquals(hash, md5(text), text)
    }

    /** Where the padding moves into a second block. */
    @Test
    fun lengthsAroundABlockComeOut() {
        assertEquals("ef1772b6dff9a122358552954ad0df65", md5("a".repeat(55)))
        assertEquals("3b0c8ac703f828b04c6c197006d17218", md5("a".repeat(56)))
        assertEquals("014842d480b571495a4a0363793f7367", md5("a".repeat(64)))
    }
}
