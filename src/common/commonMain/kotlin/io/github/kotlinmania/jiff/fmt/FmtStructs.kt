package io.github.kotlinmania.jiff.fmt

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.util.escape.Bytes
import io.github.kotlinmania.rustlang.core.fmt.DebugStruct
import io.github.kotlinmania.rustlang.core.result.Result

/**
 * The result of parsing a value out of a slice of bytes.
 *
 * This contains both the parsed value and the offset at which the value
 * ended in the input given. This makes it possible to parse, for example, a
 * datetime value as a prefix of some larger string without knowing ahead of
 * time where it ends.
 */
public open class Parsed<V>(
    /**
     * The value parsed.
     */
    public var value: V,
    /**
     * The remaining unparsed input.
     */
    public var input: List<UByte>,
) {
    public open fun clone(): Parsed<V> = Parsed(value, input)

    /**
     * Ensures that the parsed value represents the entire input. This occurs
     * precisely when the `input` on this parsed value is empty.
     *
     * This is useful when one expects a parsed value to consume the entire
     * input, and to consider it an error if it doesn't.
     */
    public open fun intoFull(): Result<V, Error> {
        if (this.input.isEmpty()) {
            return Result.Ok<V, Error>(this.value)
        }
        return Result.Err<V, Error>(err("parsed value '{value}', but unparsed input {unparsed:?} remains (expected no unparsed input)", value = this.value, unparsed = Bytes(this.input)))
    }

    public open fun fmt(f: StringBuilder) {
        DebugStruct(f, "Parsed").field("value", this.value).field("input", Bytes(this.input)).finish()
    }

    public companion object
}

/**
 * An adapter for using `std.io.Write` implementations with `fmt.Write`.
 *
 * This is useful when one wants to format a datetime or span directly
 * to something with a `std.io.Write` trait implementation but not a
 * `fmt.Write` implementation.
 *
 * # Example
 *
 * ```kotlin
 * import jiff.civil.date
 * import jiff.fmt.temporal.DateTimePrinter
 * import std.fs.File
 * import std.io.BufWriter
 * import std.path.Path
 *
 * val zdt = date(2024, 6, 15).at(7, 0, 0, 0).inTz("America/NewYork").getOrElse { return Result.failure(it) }
 * val path = Path.new("/tmp/output")
 * var file = BufWriter.new(File.create(path).getOrElse { return Result.failure(it) })
 * DateTimePrinter.new().printZoned(zdt, StdIoWrite(file)).unwrap()
 * file.flush().getOrElse { return Result.failure(it) }
 * check(readToString(path).getOrElse { return Result.failure(it) } == "2024-06-15T07:00:00-04:00[America/NewYork]")
 * ```
 */
public open class StdIoWrite<W>(
    public var value: W,
) {
    public var field0: W
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): StdIoWrite<W> = StdIoWrite(value)

    public companion object
}

public fun <W : Write> StdIoWrite<W>.writeStr(string: String): Result<Unit, Error> = this.value.writeAll(string.encodeToByteArray().map { it.toUByte() }).mapErr(Error::adhoc)

/**
 * An adapter for using `std.fmt.Write` implementations with `fmt.Write`.
 *
 * This is useful when one wants to format a datetime or span directly
 * to something with a `std.fmt.Write` trait implementation but not a
 * `fmt.Write` implementation.
 *
 * (Despite using `Std` in this name, this type is available in `core`-only
 * configurations.)
 *
 * # Example
 *
 * This example shows the `std.fmt.Display` trait implementation for
 * [`civil.DateTime`](civil.DateTime) (but using a wrapper type).
 *
 * ```kotlin
 * import error.Error
 * import jiff.civil.DateTime
 * import jiff.fmt.temporal.DateTimePrinter
 *
 * open class MyDateTime(public var value: DateTime) {
 *     public var field0: DateTime
 *         get() = value
 *         set(v) {
 *             value = v
 *         }
 *
 *     public open fun fmt(f: StringBuilder) {
 *         var P: DateTimePrinter = DateTimePrinter.new()
 *         P.printDatetime(this.value, StdFmtWrite(f)).mapErr({ Error })
 *     }
 * }
 * val dt = MyDateTime(DateTime.constant(2024, 6, 15, 17, 30, 0, 0))
 * check(dt.toString() == "2024-06-15T17:30:00")
 * ```
 */
public open class StdFmtWrite<W>(
    public var value: W,
) {
    public var field0: W
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): StdFmtWrite<W> = StdFmtWrite(value)

    public companion object
}

public fun <W : Appendable> StdFmtWrite<W>.writeStr(string: String): Result<Unit, Error> = this.value.writeStr(string).mapErr({ err("an error occurred when formatting an argument") })
