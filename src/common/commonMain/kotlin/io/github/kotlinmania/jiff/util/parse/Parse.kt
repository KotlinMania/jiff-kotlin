// port-lint: source util/parse.rs
package io.github.kotlinmania.jiff.util.parse

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.shared.util.escape.Byte
import io.github.kotlinmania.jiff.shared.util.escape.Bytes
import io.github.kotlinmania.rustlang.core.convert.num.from
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.num.checkedMul
import io.github.kotlinmania.rustlang.core.num.checkedSub
import io.github.kotlinmania.rustlang.core.ptr.constptr.asRef
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.asPtr
import io.github.kotlinmania.rustlang.core.slice.splitAt
import io.github.kotlinmania.rustlang.core.str.splitAt

/**
 * Parses an `Long` number from the beginning to the end of the given slice of
 * ASCII digit characters.
 *
 * If any byte in the given slice is not `[0 - 9]`, then this returns an error.
 * Similarly, if the number parsed does not fit into a `Long`, then this
 * returns an error. Notably, this routine does not permit parsing a negative
 * integer. (We use `Long` because everything in this crate uses signed
 * integers, and because a higher level routine might want to parse the sign
 * and then apply it to the result of this routine.)
 */
public fun i64(bytes: List<UByte>): Result<Long, Error> {
    if (bytes.isEmpty()) {
        return Result.Err<Long, Error>(err("invalid number, no digits found"))
    }
    var n: Long = 0L
    for (byte in bytes) {
        val digit2 =
            run {
                val matchVal = byte.checkedSub(48u.toUByte())
                when {
                    matchVal == null -> {
                        return Result.Err<Long, Error>(err("invalid digit, expected 0-9 but got {}", Byte(byte)))
                    }
                    matchVal != null && matchVal > 9 -> {
                        val digit = matchVal
                        return Result.Err<Long, Error>(err("invalid digit, expected 0-9 but got {}", Byte(byte)))
                    }
                    else -> {
                        val digit1 = matchVal
                        check((0..9).contains(digit1))
                        Long.from(digit1)
                    }
                }
            }
        n = when (val tryResult = (n.checkedMul(10L)?.let({ n1 -> n1.checkedAdd(digit2) })?.let { Result.Ok(it) } ?: Result.Err(err("number '{}' too big to parse into 64-bit integer", Bytes(bytes))))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Long, Error>(tryResult.errValue()) }
    }
    return Result.Ok<Long, Error>(n)
}

/**
 * Parses an `Long` fractional number from the beginning to the end of the
 * given slice of ASCII digit characters.
 *
 * The fraction's maximum precision must be provided. The returned integer
 * will always be in units of `10 ^ ( maxPrecision )`. For example, to parse a
 * fractional amount of seconds with a maximum precision of nanoseconds, then
 * use `maxPrecision = 9`.
 *
 * If any byte in the given slice is not `[0 - 9]`, then this returns an error.
 * Similarly, if the fraction parsed does not fit into a `Long`, then this
 * returns an error. Notably, this routine does not permit parsing a negative
 * integer. (We use `Long` because everything in this crate uses signed
 * integers, and because a higher level routine might want to parse the sign
 * and then apply it to the result of this routine.)
 */
public fun fraction(bytes: List<UByte>, maxPrecision: Int): Result<Long, Error> {
    if (bytes.isEmpty()) {
        return Result.Err<Long, Error>(err("invalid fraction, no digits found"))
    } else if (bytes.size > maxPrecision) {
        return Result.Err<Long, Error>(err("invalid fraction, too many digits (at most {max_precision} are allowed"))
    }
    var n: Long = 0L
    for (byte in bytes) {
        val digit2 =
            run {
                val matchVal = byte.checkedSub(48u.toUByte())
                when {
                    matchVal == null -> {
                        return Result.Err<Long, Error>(err("invalid fractional digit, expected 0-9 but got {}", Byte(byte)))
                    }
                    matchVal != null && matchVal > 9 -> {
                        val digit = matchVal
                        return Result.Err<Long, Error>(err("invalid fractional digit, expected 0-9 but got {}", Byte(byte)))
                    }
                    else -> {
                        val digit1 = matchVal
                        check((0..9).contains(digit1))
                        Long.from(digit1)
                    }
                }
            }
        n = when (val tryResult = (n.checkedMul(10L)?.let({ n1 -> n1.checkedAdd(digit2) })?.let { Result.Ok(it) } ?: Result.Err(err("fractional '{}' too big to parse into 64-bit integer", Bytes(bytes))))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Long, Error>(tryResult.errValue()) }
    }
    for (unused in bytes.size until maxPrecision) {
        n = when (val tryResult = (n.checkedMul(10L)?.let { Result.Ok(it) } ?: Result.Err(err("fractional '{}' too big to parse into 64-bit integer (too much precision supported)", Bytes(bytes))))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Long, Error>(tryResult.errValue()) }
    }
    return Result.Ok<Long, Error>(n)
}

/**
 * Parses an `OsStr` into a `String` when `[UByte]` isn't easily available.
 *
 * This is effectively `OsStr.toStr`, but with a slightly better error
 * message.
 */
public fun osStrUtf8(osStr: OsStr): Result<String, Error> {
    val osStr1 = osStr.asRef()
    return osStr1.toStr().okOrElse({ err("environment value {os_str:?} is not valid UTF-8") })
}

/**
 * Parses an `OsStr` into a `String` when `[UByte]` isn't easily available.
 *
 * The main difference between this and `OsStr.toStr` is that this will
 * be a zero-cost conversion on Unix platforms to `[UByte]`. On Windows, this
 * will do UTF-8 validation and return an error if it's invalid UTF-8.
 */
public fun osStrBytes(osStr: OsStr): Result<List<UByte>, Error> {
    val osStr1 = osStr.asRef()
    return run {
        Result.Ok<List<UByte>, Error>(osStr1.encodeToByteArray().map { it.toUByte() })
    }
}

/**
 * Splits the given input into two slices at the given position.
 *
 * If the position is greater than the length of the slice given, then this
 * returns `None`.
 */
public fun split(input: List<UByte>, at: Int): Pair<List<UByte>, List<UByte>>? =
    if (at > input.size) {
        null
    } else {
        input.splitAt(at)
    }

/**
 * Returns a function that converts two slices to an offset.
 *
 * It takes the starting point as input and returns a function that, when
 * given an ending point (greater than or equal to the starting point), then
 * the corresponding pointers are subtracted and an offset relative to the
 * starting point is returned.
 *
 * This is useful as a helper function in parsing routines that use slices
 * but want to report offsets.
 *
 * # Panics
 *
 * This may panic if the ending point is not a suffix slice of `start`.
 */
public fun offseter(start: List<UByte>): (List<UByte>) -> Int = { end -> (end.asPtr().toInt()) - (start.asPtr().rawAddress.toInt()) }

/**
 * Returns a function that converts two slices to the slice between them.
 *
 * This takes a starting point as input and returns a function that, when
 * given an ending point (greater than or equal to the starting point), it
 * returns a slice beginning at the starting point and ending just at the
 * ending point.
 *
 * This is useful as a helper function in parsing routines.
 *
 * # Panics
 *
 * This may panic if the ending point is not a suffix slice of `start`.
 */
public fun slicer(start: List<UByte>): (List<UByte>) -> List<UByte> {
    val mkoffset = offseter(start)
    return { end ->
        val offset = mkoffset(end)
        ((start).subList(0, offset))
    }
}
