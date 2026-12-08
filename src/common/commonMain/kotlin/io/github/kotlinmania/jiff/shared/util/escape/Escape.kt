// port-lint: source shared/util/escape.rs
@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.kotlinmania.jiff.shared.util.escape

import io.github.kotlinmania.jiff.shared.util.utf8.decode
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.ToSpan
import io.github.kotlinmania.jiff.span.kmToSpanDay
import io.github.kotlinmania.jiff.span.kmToSpanDays
import io.github.kotlinmania.jiff.span.kmToSpanHour
import io.github.kotlinmania.jiff.span.kmToSpanHours
import io.github.kotlinmania.jiff.span.kmToSpanMicrosecond
import io.github.kotlinmania.jiff.span.kmToSpanMicroseconds
import io.github.kotlinmania.jiff.span.kmToSpanMillisecond
import io.github.kotlinmania.jiff.span.kmToSpanMilliseconds
import io.github.kotlinmania.jiff.span.kmToSpanMinute
import io.github.kotlinmania.jiff.span.kmToSpanMinutes
import io.github.kotlinmania.jiff.span.kmToSpanMonth
import io.github.kotlinmania.jiff.span.kmToSpanMonths
import io.github.kotlinmania.jiff.span.kmToSpanNanosecond
import io.github.kotlinmania.jiff.span.kmToSpanNanoseconds
import io.github.kotlinmania.jiff.span.kmToSpanSecond
import io.github.kotlinmania.jiff.span.kmToSpanSeconds
import io.github.kotlinmania.jiff.span.kmToSpanWeek
import io.github.kotlinmania.jiff.span.kmToSpanWeeks
import io.github.kotlinmania.jiff.span.kmToSpanYear
import io.github.kotlinmania.jiff.span.kmToSpanYears
import io.github.kotlinmania.rustlang.core.ascii.escapeDefault
import io.github.kotlinmania.rustlang.core.fmt.Error
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.str.fromUtf8

// Provides convenience routines for escaping raw bytes.
//
// This was copied from `regex - automata` with a few light edits.

/**
 * Provides a convenient `Debug` implementation for a `UByte`.
 *
 * The `Debug` impl treats the byte as an ASCII, and emits a human
 * readable representation of it. If the byte isn't ASCII, then it's
 * emitted as a hex escape sequence.
 */
public open class Byte(
    public var value: UByte,
) : ToSpan {
    public var field0: UByte
        get() = value
        set(v) {
            value = v
        }

    public override fun years(): Span = this.kmToSpanYears()

    public override fun months(): Span = this.kmToSpanMonths()

    public override fun weeks(): Span = this.kmToSpanWeeks()

    public override fun days(): Span = this.kmToSpanDays()

    public override fun hours(): Span = this.kmToSpanHours()

    public override fun minutes(): Span = this.kmToSpanMinutes()

    public override fun seconds(): Span = this.kmToSpanSeconds()

    public override fun milliseconds(): Span = this.kmToSpanMilliseconds()

    public override fun microseconds(): Span = this.kmToSpanMicroseconds()

    public override fun nanoseconds(): Span = this.kmToSpanNanoseconds()

    public override fun year(): Span = this.kmToSpanYear()

    public override fun month(): Span = this.kmToSpanMonth()

    public override fun week(): Span = this.kmToSpanWeek()

    public override fun day(): Span = this.kmToSpanDay()

    public override fun hour(): Span = this.kmToSpanHour()

    public override fun minute(): Span = this.kmToSpanMinute()

    public override fun second(): Span = this.kmToSpanSecond()

    public override fun millisecond(): Span = this.kmToSpanMillisecond()

    public override fun microsecond(): Span = this.kmToSpanMicrosecond()

    public override fun nanosecond(): Span = this.kmToSpanNanosecond()

    public open fun clone(): Byte = Byte(value)

    public open fun fmt(f: StringBuilder): Result<Unit, Error> {
        if (this.value == 32u.toUByte()) {
            return run { f.append(" "); Result.Ok<Unit, Error>(Unit) }
        }
        // 10 bytes is enough for any output from ascii.escapeDefault.
        val bytes = UByteArray(10) { 0u.toUByte() }
        var len = 0
        for ((i, b) in escapeDefault(this.value).mapIndexed { index, item -> Pair(index, item) }) {
            // capitalize \xab to \xAB
            if (i >= 2 && 97u.toUByte() <= b && b <= 102u.toUByte()) {
                b -= 32
            }
            bytes[len] = b
            len += 1
        }
        return run { f.append("${fromUtf8(((bytes).sliceArray(0 until len)).asList()).unwrap()}"); Result.Ok<Unit, Error>(Unit) }
    }

    public open fun fmtDebug(f: StringBuilder): Result<Unit, Error> {
        f.append("\"")
        f.append((this).toString())
        f.append("\"")
        return Result.Ok<Unit, Error>(Unit)
    }

    public companion object
}

/**
 * Provides a convenient `Debug` implementation for `[UByte]`.
 *
 * This generally works best when the bytes are presumed to be mostly
 * UTF-8, but will work for anything. For any bytes that aren't UTF-8,
 * they are emitted as hex escape sequences.
 */
public open class Bytes(
    public var value: List<UByte>,
) {
    public var field0: List<UByte>
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): Bytes = Bytes(value)

    public open fun fmt(f: StringBuilder): Result<Unit, Error> {
        // This is a sad re-implementation of a similar impl found in bstr.
        var bytes = this.value
        while (true) {
            val matchVal = decode(bytes)
            if (matchVal == null) break
            val result = matchVal
            val ch1 =
                when (result) { is Result.Ok -> {
                    val ch = result.okValue()
                    ch
                }; is Result.Err -> {
                    val byte = result.errValue()
                    f.append("\\x$byte")
                    bytes = ((bytes).subList(1, (bytes).size))
                    continue
                } }
            bytes = ((bytes).subList(ch1.lenUtf8(), (bytes).size))
            when (ch1) {
                '\u0000' -> { f.append("\\0") }
                in '\u0001'..'\u007f' -> {
                    f.append("${(ch1.code.toUByte()).escapeAscii()}")
                }
                else -> f.append("${ch1.escapeDebug()}")
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    public open fun fmtDebug(f: StringBuilder): Result<Unit, Error> {
        f.append("\"")
        f.append((this).toString())
        f.append("\"")
        return Result.Ok<Unit, Error>(Unit)
    }

    public companion object
}
