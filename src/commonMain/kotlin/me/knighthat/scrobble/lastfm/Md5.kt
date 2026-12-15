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

import kotlin.math.abs
import kotlin.math.sin

// MD5 (RFC 1321), which Last.fm signs requests with. Neither Kotlin nor Ktor has it on every
// target. Not for anything that needs to be secure

private const val BLOCK_BYTES = 64

/** How far each step rotates, four per round. */
private val SHIFTS = intArrayOf(
    7, 12, 17, 22,
    5, 9, 14, 20,
    4, 11, 16, 23,
    6, 10, 15, 21,
)

/** `floor(abs(sin(i + 1)) * 2^32)` of each of the 64 steps. */
private val SINES = IntArray(BLOCK_BYTES) { (abs(sin(it + 1.0)) * 4294967296.0).toLong().toInt() }

/** The MD5 of these bytes, in lowercase hex. */
internal fun ByteArray.md5Hex(): String {
    // A one bit, zeros, then the length in bits, up to a whole number of blocks
    val padded = copyOf((size + 8) / BLOCK_BYTES * BLOCK_BYTES + BLOCK_BYTES)
    padded[size] = 0x80.toByte()
    val bits = size * 8L
    for (i in 0 until 8)
        padded[padded.size - 8 + i] = (bits ushr (8 * i)).toByte()

    val state = intArrayOf(0x67452301, 0xefcdab89.toInt(), 0x98badcfe.toInt(), 0x10325476)
    val words = IntArray(16)
    for (block in 0 until padded.size step BLOCK_BYTES) {
        for (i in words.indices) {
            words[i] = (0 until 4).fold(0) { word, byte ->
                word or ((padded[block + i * 4 + byte].toInt() and 0xff) shl (8 * byte))
            }
        }

        var (a, b, c, d) = state
        for (step in 0 until BLOCK_BYTES) {
            val round = step / 16
            val mixed: Int
            val index: Int
            when (round) {
                0 -> {
                    mixed = (b and c) or (b.inv() and d)
                    index = step
                }

                1 -> {
                    mixed = (d and b) or (d.inv() and c)
                    index = (5 * step + 1) % 16
                }

                2 -> {
                    mixed = b xor c xor d
                    index = (3 * step + 5) % 16
                }

                else -> {
                    mixed = c xor (b or d.inv())
                    index = 7 * step % 16
                }
            }

            val sum = a + mixed + SINES[step] + words[index]
            a = d
            d = c
            c = b
            b += sum.rotateLeft(SHIFTS[round * 4 + step % 4])
        }

        state[0] += a
        state[1] += b
        state[2] += c
        state[3] += d
    }

    return buildString {
        for (word in state)
            for (i in 0 until 4)
                append(((word ushr (8 * i)) and 0xff).toString(16).padStart(2, '0'))
    }
}
