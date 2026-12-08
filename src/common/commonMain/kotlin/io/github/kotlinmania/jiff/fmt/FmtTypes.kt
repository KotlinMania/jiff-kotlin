package io.github.kotlinmania.jiff.fmt

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.fmt.util.Decimal
import io.github.kotlinmania.jiff.fmt.util.DecimalFormatter
import io.github.kotlinmania.jiff.fmt.util.Fractional
import io.github.kotlinmania.jiff.fmt.util.FractionalFormatter
import io.github.kotlinmania.rustlang.core.result.Result

/**
 * A trait for printing datetimes or spans into Unicode-accepting buffers or
 * streams.
 *
 * The most useful implementations of this trait are for the `String` and
 * `Vec<UByte>` types. But any implementation of [std.fmt.Write] and
 * [std.io.Write] can be used via the [StdFmtWrite] and [StdIoWrite]
 * adapters, respectively.
 *
 * Most users of Jiff should not need to interact with this trait directly.
 * Instead, printing is handled via the [`Display`](std.fmt.Display)
 * implementation of the relevant type.
 *
 * # Design
 *
 * This trait is a near-clone of the `std.fmt.Write` trait. It's also very
 * similar to the `std.io.Write` trait, but like `std.fmt.Write`, this
 * trait is limited to writing valid UTF-8. The UTF-8 restriction was adopted
 * because we really want to support printing datetimes and spans to `String`
 * buffers. If we permitted writing `[UByte]` data, then writing to a `String`
 * buffer would always require a costly UTF-8 validation check.
 *
 * The `std.fmt.Write` trait wasn't used itself because:
 *
 * 1. Using a custom trait allows us to require using Jiff's error type.
 * (Although this extra flexibility isn't currently used, since printing only
 * fails when writing to the underlying buffer or stream fails.)
 * 2. Using a custom trait allows us more control over the implementations of
 * the trait. For example, a custom trait means we can format directly into
 * a `Vec<UByte>` buffer, which isn't possible with `std.fmt.Write` because
 * there is no `std.fmt.Write` trait implementation for `Vec<UByte>`.
 */
public interface Write {
    /**
     * Write the given string to this writer, returning whether the write
     * succeeded or not.
     */
    public fun writeStr(string: String): Result<Unit, Error>

    /**
     * Write the given character to this writer, returning whether the write
     * succeeded or not.
     */
    public fun writeChar(char: Char): Result<Unit, Error> = run { this.writeStr(char.encodeUtf8(MutableList(4) { 0 })); Result.Ok<Unit, Error>(Unit) }
}

/**
 * An extension trait to `Write` that provides crate internal routines.
 *
 * These routines aren't exposed because they make use of crate internal
 * types. Those types could perhaps be exposed if there was strong demand,
 * but I'm skeptical.
 */
public interface WriteExt<T> : Write {
    /**
     * Write the given number as a decimal using ASCII digits to this buffer.
     * The given formatter controls how the decimal is formatted.
     */
    public fun writeInt(formatter: DecimalFormatter, n: Any): Result<Unit, Error> = this.writeDecimal(Decimal.new(formatter, n.into()))

    /**
     * Write the given fractional number using ASCII digits to this buffer.
     * The given formatter controls how the fractional number is formatted.
     */
    public fun writeFraction(formatter: FractionalFormatter, n: Any): Result<Unit, Error> = this.writeFractional(Fractional.new(formatter, n.into()))

    /**
     * Write the given decimal number to this buffer.
     */
    public fun writeDecimal(decimal: Decimal): Result<Unit, Error> = run { this.writeStr(decimal.asStr()); Result.Ok<Unit, Error>(Unit) }

    /**
     * Write the given fractional number to this buffer.
     */
    public fun writeFractional(fractional: Fractional): Result<Unit, Error> = run { this.writeStr(fractional.asStr()); Result.Ok<Unit, Error>(Unit) }
}
