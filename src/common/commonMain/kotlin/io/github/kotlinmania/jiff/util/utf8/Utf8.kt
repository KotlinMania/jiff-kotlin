// port-lint: source util/utf8.rs
package io.github.kotlinmania.jiff.util.utf8

import io.github.kotlinmania.rustlang.core.char.methods.toAsciiLowercase
import io.github.kotlinmania.rustlang.core.cmp.Ordering
import io.github.kotlinmania.rustlang.core.cmp.Ordering.Equal
import io.github.kotlinmania.rustlang.core.cmp.Ordering.Greater
import io.github.kotlinmania.rustlang.core.cmp.Ordering.Less
import io.github.kotlinmania.rustlang.core.mem.kmCompareValues
import io.github.kotlinmania.rustlang.core.result.Result

/**
 * Decodes the next UTF-8 encoded codepoint from the given byte slice.
 *
 * If no valid encoding of a codepoint exists at the beginning of the given
 * byte slice, then the first byte is returned instead.
 *
 * This returns `None` if and only if `bytes` is empty.
 *
 * This never panics.
 *
 * *WARNING*: This is not designed for performance. If you're looking for a
 * fast UTF-8 decoder, this is not it. If you feel like you need one in this
 * crate, then please file an issue and discuss your use case.
 */
public fun decode(bytes: List<UByte>): Result<Char, UByte>? = io.github.kotlinmania.jiff.shared.util.utf8.decode(bytes)

/**
 * Like std's `eqIgnoreAsciiCase`, but returns a full `Ordering`.
 */
public fun cmpIgnoreAsciiCase(s1: String, s2: String): Ordering = cmpIgnoreAsciiCaseBytes(s1.encodeToByteArray().map { it.toUByte() }, s2.encodeToByteArray().map { it.toUByte() })

/**
 * Like std's `eqIgnoreAsciiCase`, but returns a full `Ordering` on
 * `[UByte]`.
 */
public fun cmpIgnoreAsciiCaseBytes(s1: List<UByte>, s2: List<UByte>): Ordering {
    // This function used to look like this:
    //
    // let it1 = s1.iter().map(|&b| b.toAsciiLowercase());
    // let it2 = s2.iter().map(|&b| b.toAsciiLowercase());
    // it1.cmp(it2)
    //
    // But the code below seems to do better in microbenchmarks.
    var i = 0
    while (true) {
        val b1 = s1.getOrNull(i)?.let({ b -> b.toAsciiLowercase() })
        val b2 = s2.getOrNull(i)?.let({ b -> b.toAsciiLowercase() })
        run {
            val matchVal = Pair(b1, b2)
            when {
                matchVal.first == null && matchVal.second == null -> { return Ordering.Equal }
                matchVal.first != null && matchVal.second == null -> { return Ordering.Greater }
                matchVal.first == null && matchVal.second != null -> { return Ordering.Less }
                matchVal.first != null && matchVal.second != null && matchVal.first == matchVal.second -> i += 1
                else -> {
                    val b11 = matchVal.first!!
                    val b21 = matchVal.second!!
                    return kmCompareValues(b11, b21).let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }
                }
            }
        }
    }
}
