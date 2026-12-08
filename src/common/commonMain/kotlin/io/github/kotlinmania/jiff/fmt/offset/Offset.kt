// port-lint: source fmt/offset.rs
package io.github.kotlinmania.jiff.fmt.offset

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.context
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.error.withContext
import io.github.kotlinmania.jiff.fmt.Parsed
import io.github.kotlinmania.jiff.fmt.temporal.pieces.PiecesNumericOffset
import io.github.kotlinmania.jiff.fmt.temporal.pieces.PiecesOffset
import io.github.kotlinmania.jiff.fmt.util.FractionalFormatter
import io.github.kotlinmania.jiff.fmt.util.parseTemporalFraction
import io.github.kotlinmania.jiff.shared.util.escape.Bytes
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.util.parse.i64
import io.github.kotlinmania.jiff.util.parse.split
import io.github.kotlinmania.jiff.util.rangeint.Ri8
import io.github.kotlinmania.jiff.util.t.Sign
import io.github.kotlinmania.jiff.util.t.SpanZoneOffset
import io.github.kotlinmania.jiff.util.t.SubsecNanosecond
import io.github.kotlinmania.jiff.util.t.c
import io.github.kotlinmania.jiff.util.t.sign
import io.github.kotlinmania.rustlang.core.convert.num.from
import io.github.kotlinmania.rustlang.core.result.Result

// This module provides facilities for parsing time zone offsets.
//
// The parsing here follows primarily from [RFC 3339] and [ISO 8601], but also
// from [Temporal's hybrid grammar].
//
// [RFC 3339]: https://www.rfc-editor.org/rfc/rfc3339
// [ISO 8601]: https://www.iso.org/iso-8601-date-and-time-format.html
// [Temporal's hybrid grammar]: https://tc39.es/proposal-temporal/#sec-temporal-iso8601grammar

// We define our own ranged types because we want them to only be positive. We
// represent the sign explicitly as a separate field. But the range supported
// is the same as the component fields of `Offset`.
public typealias ParsedOffsetHours = Ri8

public typealias ParsedOffsetMinutes = Ri8

public typealias ParsedOffsetSeconds = Ri8

/**
 * An offset that has been parsed from a datetime string.
 *
 * This represents either a Zulu offset (corresponding to UTC with an unknown
 * time zone offset), or a specific numeric offset given in hours, minutes,
 * seconds and nanoseconds (with everything except hours being optional).
 */
public open class ParsedOffset(
    /**
     * The kind of offset parsed.
     */
    public var kind: ParsedOffsetKind,
) {
    /**
     * Convert a parsed offset into a Jiff offset.
     *
     * If the offset was parsed from a Zulu designator, then the offset
     * returned is indistinguishable from `+ 00` or `- 00`.
     *
     * # Errors
     *
     * A variety of parsing errors are possible.
     *
     * Also, beyond normal range checks on the allowed components of a UTC
     * offset, this does rounding based on the fractional nanosecond part. As
     * a result, if the parsed value would be rounded to a value not in bounds
     * for a Jiff offset, this returns an error.
     */
    public open fun toOffset(): Result<Offset, Error> =
        when (val matchVal = this.kind) {
            ParsedOffsetKind.Zulu -> Result.Ok<Offset, Error>(Offset.UTC)
            is ParsedOffsetKind.Numeric -> {
                val (numeric) = matchVal
                numeric.toOffset()
            }
        }

    /**
     * Convert a parsed offset to a more structured representation.
     *
     * This is like `toOffset`, but preserves `Z` and `- 00: 00` versus
     * `+ 00: 00`. This does still attempt to create an `Offset`, and that
     * construction can fail.
     */
    public open fun toPiecesOffset(): Result<PiecesOffset, Error> {
        return when (val matchVal = this.kind) {
            ParsedOffsetKind.Zulu -> Result.Ok<PiecesOffset, Error>(PiecesOffset.Zulu)
            is ParsedOffsetKind.Numeric -> {
                val (numeric) = matchVal
                var off = PiecesNumericOffset.from(when (val tryResult = numeric.toOffset()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<PiecesOffset, Error>(tryResult.errValue()) })
                if (numeric.sign < 0) {
                    off = off.withNegativeZero()
                }
                Result.Ok<PiecesOffset, Error>(PiecesOffset.from(off))
            }
        }
    }

    /**
     * Whether this parsed offset corresponds to Zulu time or not.
     *
     * This is useful in error reporting for parsing civil times. Namely, we
     * report an error when parsing a civil time with a Zulu offset since it
     * is almost always the wrong thing to do.
     */
    public open fun isZulu(): Boolean =
        when (this.kind) {
            ParsedOffsetKind.Zulu -> true
            else -> false
        }

    public companion object
}

/**
 * The kind of a parsed offset.
 */
public sealed class ParsedOffsetKind {
    /**
     * The zulu offset, corresponding to UTC in a context where the offset for
     * civil time is unknown or unavailable.
     */
    public data object Zulu : ParsedOffsetKind()
    /**
     * The specific numeric offset.
     */
    public data class Numeric(public var value: io.github.kotlinmania.jiff.fmt.offset.Numeric) : ParsedOffsetKind()
}

/**
 * A numeric representation of a UTC offset.
 */
public open class Numeric(
    /**
     * The sign that was parsed from the numeric UTC offset. This is always
     * either `1` or `- 1`, never `0`.
     */
    public var sign: Sign,
    /**
     * The hours component. This is non-optional because every UTC offset must
     * have at least hours.
     */
    public var hours: ParsedOffsetHours,
    /**
     * The minutes component.
     */
    public var minutes: ParsedOffsetMinutes?,
    /**
     * The seconds component. This is only possible when subminute resolution
     * is enabled.
     */
    public var seconds: ParsedOffsetSeconds?,
    /**
     * The nanoseconds fractional component. This is only possible when
     * subminute resolution is enabled.
     */
    public var nanoseconds: SubsecNanosecond?,
) {
    /**
     * Convert a parsed numeric offset into a Jiff offset.
     *
     * This does rounding based on the fractional nanosecond part. As a
     * result, if the parsed value would be rounded to a value not in bounds
     * for a Jiff offset, this returns an error.
     */
    public open fun toOffset(): Result<Offset, Error> {
        var seconds = SpanZoneOffset.rfrom(c(3600L) * this.hours)
        when (val matchVal = this.minutes) {
            null -> {}
            else -> {
                val partMinutes = matchVal
                seconds += c(60L) * partMinutes
            }
        }
        when (val matchVal1 = this.seconds) {
            null -> {}
            else -> {
                val partSeconds = matchVal1
                seconds += partSeconds
            }
        }
        when (val matchVal2 = this.nanoseconds) {
            null -> {}
            else -> {
                val partNanoseconds = matchVal2
                if (partNanoseconds >= 500000000) {
                    seconds = when (val tryResult = seconds.tryCheckedAdd("offset-seconds", c(1L)).withContext({
                        err("due to precision loss, UTC offset '{}' is rounded to a value that is out of bounds", this)
                    })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Offset, Error>(tryResult.errValue()) }
                }
            }
        }
        return Result.Ok<Offset, Error>(Offset.fromSecondsRanged(seconds * this.sign))
    }

    // This impl is just used for error messages when converting a `Numeric` to an
    // `Offset` fails.
    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> {
        if (this.sign == -1) {
            f.append("-")
        } else {
            f.append("+")
        }
        f.append("${this.hours}")
        when (val matchVal = this.minutes) {
            null -> {}
            else -> {
                val minutes = matchVal
                f.append(":$minutes")
            }
        }
        when (val matchVal1 = this.seconds) {
            null -> {}
            else -> {
                val seconds = matchVal1
                f.append(":$seconds")
            }
        }
        when (val matchVal2 = this.nanoseconds) {
            null -> {}
            else -> {
                val nanos = matchVal2
                val FMT: FractionalFormatter = FractionalFormatter.new()
                f.append(".${FMT.format(Long.from(nanos)).asStr()}")
            }
        }
        return Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit)
    }

    // We give a succinct Debug impl (identical to Display) to make snapshot
    // testing a bit nicer.
    public open fun fmtDebug(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = run { f.append((this).toString()); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }

    public companion object
}

/**
 * A parser for UTC offsets.
 *
 * At time of writing, the typical configuration for offset parsing is to
 * enable Zulu support and subminute precision. But when parsing zoned
 * datetimes, and specifically, offsets within time zone annotations (the RFC
 * 9557 extension to RFC 3339), then neither zulu nor subminute support are
 * enabled.
 *
 * N.B. I'm not actually totally clear on why zulu/subminute aren't allowed in
 * time zone annotations, but that's what Temporal's grammar seems to dictate.
 * One might argue that this is what RFCs 3339 and 9557 require, but the
 * Temporal grammar is already recognizing a superset anyway.
 */
public open class Parser(
    internal var zulu: Boolean,
    internal var subminute: Boolean,
    internal var subsecond: Boolean,
) {
    /**
     * When enabled, the `z` and `Z` designators are recognized as a "zulu"
     * indicator for UTC when the civil time offset is unknown or unavailable.
     *
     * When disabled, neither `z` nor `Z` will be recognized and a parser
     * error will occur if one is found.
     *
     * This is enabled by default.
     */
    public open fun zulu(yes: Boolean): Parser = this.let { structBase0 -> Parser(zulu = yes, subminute = structBase0.subminute, subsecond = structBase0.subsecond) }

    /**
     * When enabled, offsets with precision greater than integral minutes
     * are supported. Specifically, when enabled, nanosecond precision is
     * supported.
     *
     * When disabled, offsets must be integral minutes. And the `subsecond`
     * option is ignored.
     */
    public open fun subminute(yes: Boolean): Parser = this.let { structBase1 -> Parser(zulu = structBase1.zulu, subminute = yes, subsecond = structBase1.subsecond) }

    /**
     * When enabled, offsets with precision greater than integral seconds
     * are supported. Specifically, when enabled, nanosecond precision is
     * supported. Note though that when a fractional second is found, it is
     * used to round to the nearest second. (Jiff's `Offset` type only has
     * second resolution.)
     *
     * When disabled, offsets must be integral seconds (or integrate minutes
     * if the `subminute` option is disabled as well).
     *
     * This is ignored if `subminute` is disabled.
     */
    public open fun subsecond(yes: Boolean): Parser = this.let { structBase2 -> Parser(zulu = structBase2.zulu, subminute = structBase2.subminute, subsecond = yes) }

    /**
     * Parse an offset from the beginning of `input`.
     *
     * If no offset could be found or it was otherwise invalid, then an error
     * is returned.
     *
     * In general, parsing stops when, after all required components are seen,
     * an optional component is not present (either because of the end of the
     * input or because of a character that cannot possibly begin said optional
     * component). This does mean that there are some corner cases where error
     * messages will not be as good as they possibly can be. But there are
     * two exceptions here:
     *
     * 1. When Zulu support is disabled and a `Z` or `z` are found, then an
     * error is returned indicating that `Z` was recognized but specifically
     * not allowed.
     * 2. When subminute precision is disabled and a `:` is found after the
     * minutes component, then an error is returned indicating that the
     * seconds component was recognized but specifically not allowed.
     *
     * Otherwise, for example, if `input` is `- 0512: 34`, then the `- 0512`
     * will be parsed as `- 5 hours, 12 minutes` with an offset of `5`.
     * Presumably, whatever higher level parser is invoking this routine will
     * then see an unexpected `:`. But it's likely that a better error message
     * would call out the fact that mixed basic and extended formats (from
     * ISO 8601) aren't allowed, and that the offset needs to be written as
     * either `- 05: 12: 34` or `- 051234`. But... these are odd corner cases, so
     * we abide them.
     */
    public open fun parse(input: List<UByte>): Result<Parsed<ParsedOffset>, Error> {
        var input1 = input
        if (input1.isEmpty()) {
            return err(err("expected UTC offset, but found end of input"))
        }
        if (input1[0] == 90u.toUByte() || input1[0] == 122u.toUByte()) {
            if (!this.zulu) {
                return err(err("found {z:?} in {original:?} where a numeric UTC offset was expected (this context does not permit the Zulu offset)", z = io.github.kotlinmania.jiff.shared.util.escape.Byte(input1[0]), original = Bytes(input1)))
            }
            input1 = ((input1).subList(1, (input1).size))
            val value = ParsedOffset(kind = ParsedOffsetKind.Zulu)
            return Result.Ok<Parsed<ParsedOffset>, Error>(Parsed(value = value, input = input1))
        }
        val structVal = when (val tryResult = this.parseNumeric(input1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<ParsedOffset>, Error>(tryResult.errValue()) }
        val numeric = structVal.value
        val input2 = structVal.input
        val value1 = ParsedOffset(kind = ParsedOffsetKind.Numeric(numeric))
        return Result.Ok<Parsed<ParsedOffset>, Error>(Parsed(value = value1, input = input2))
    }

    /**
     * Like `parse`, but will return `None` if `input` cannot possibly start
     * with an offset.
     *
     * Basically, if `input` is empty, or is not one of `z`, `Z`, `+` or `-`
     * then this returns `None`.
     */
    public open fun parseOptional(input: List<UByte>): Result<Parsed<ParsedOffset?>, Error> {
        val first = input.first() ?: return Result.Ok<Parsed<ParsedOffset?>, Error>(Parsed(value = null, input = input))
        if (!when (first) {
            122u.toUByte(), 90u.toUByte(), 43u.toUByte(), 45u.toUByte() -> true
            else -> false
        }) {
            return Result.Ok<Parsed<ParsedOffset?>, Error>(Parsed(value = null, input = input))
        }
        val structVal = when (val tryResult = this.parse(input)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<ParsedOffset?>, Error>(tryResult.errValue()) }
        val value = structVal.value
        val input1 = structVal.input
        return Result.Ok<Parsed<ParsedOffset?>, Error>(Parsed(value = value, input = input1))
    }

    /**
     * Parses a numeric offset from the beginning of `input`.
     *
     * The beginning of the input is expected to start with a `+` or a `-`.
     * Any other case (including an empty string) will result in an error.
     */
    public open fun parseNumeric(input: List<UByte>): Result<Parsed<Numeric>, Error> {
        Bytes(input)
        // Parse sign component.
        val structVal = when (val tryResult = this.parseSign(input).withContext({
            err("failed to parse sign in UTC numeric offset {original:?}")
        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<Numeric>, Error>(tryResult.errValue()) }
        val sign = structVal.value
        val input1 = structVal.input
        // Parse hours component.
        val structVal1 = when (val tryResult = this.parseHours(input1).withContext({
            err("failed to parse hours in UTC numeric offset {original:?}")
        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<Numeric>, Error>(tryResult.errValue()) }
        val hours = structVal1.value
        val input2 = structVal1.input
        val extended = input2.startsWith(":".encodeToByteArray())
        // Start building up our numeric offset value.
        val numeric = Numeric(sign = sign, hours = hours, minutes = null, seconds = null, nanoseconds = null)
        // Parse optional separator after hours.
        val structVal2 = when (val tryResult = this.parseSeparator(input2, extended).withContext({
            err("failed to parse separator after hours in UTC numeric offset {original:?}")
        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<Numeric>, Error>(tryResult.errValue()) }
        val hasMinutes = structVal2.value
        val input3 = structVal2.input
        if (!hasMinutes) {
            return Result.Ok<Parsed<Numeric>, Error>(Parsed(value = numeric, input = input3))
        }
        // Parse minutes component.
        val structVal3 = when (val tryResult = this.parseMinutes(input3).withContext({
            err("failed to parse minutes in UTC numeric offset {original:?}")
        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<Numeric>, Error>(tryResult.errValue()) }
        val minutes = structVal3.value
        val input4 = structVal3.input
        numeric.minutes = minutes
        // If subminute resolution is not supported, then we're done here.
        if (!this.subminute) {
            // While we generally try to "stop" parsing once we're done
            // seeing things we expect, in this case, if we see a colon, it
            // almost certainly indicates that someone has tried to provide
            // more precision than is supported. So we return an error here.
            // If this winds up being problematic, we can make this error
            // configuration or remove it altogether (unfortunate).
            if ((input4.getOrNull(0)?.let({ b -> b == 58u.toUByte() }) ?: false)) {
                return err(err("subminute precision for UTC numeric offset {original:?} is not enabled in this context (must provide only integral minutes)"))
            }
            return Result.Ok<Parsed<Numeric>, Error>(Parsed(value = numeric, input = input4))
        }
        // Parse optional separator after minutes.
        val structVal4 = when (val tryResult = this.parseSeparator(input4, extended).withContext({
            err("failed to parse separator after minutes in UTC numeric offset {original:?}")
        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<Numeric>, Error>(tryResult.errValue()) }
        val hasSeconds = structVal4.value
        val input5 = structVal4.input
        if (!hasSeconds) {
            return Result.Ok<Parsed<Numeric>, Error>(Parsed(value = numeric, input = input5))
        }
        // Parse seconds component.
        val structVal5 = when (val tryResult = this.parseSeconds(input5).withContext({
            err("failed to parse seconds in UTC numeric offset {original:?}")
        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<Numeric>, Error>(tryResult.errValue()) }
        val seconds = structVal5.value
        val input6 = structVal5.input
        numeric.seconds = seconds
        // If subsecond resolution is not supported, then we're done here.
        if (!this.subsecond) {
            if ((input6.getOrNull(0)?.let({ b -> b == 46u.toUByte() || b == 44u.toUByte() }) ?: false)) {
                return err(err("subsecond precision for UTC numeric offset {original:?} is not enabled in this context (must provide only integral minutes or seconds)"))
            }
            return Result.Ok<Parsed<Numeric>, Error>(Parsed(value = numeric, input = input6))
        }
        // Parse an optional fractional component.
        val structVal6 = when (val tryResult = parseTemporalFraction(input6).withContext({
            err("failed to parse fractional nanoseconds in UTC numeric offset {original:?}")
        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<Numeric>, Error>(tryResult.errValue()) }
        val nanoseconds = structVal6.value
        val input7 = structVal6.input
        numeric.nanoseconds = nanoseconds
        return Result.Ok<Parsed<Numeric>, Error>(Parsed(value = numeric, input = input7))
    }

    public open fun parseSign(input: List<UByte>): Result<Parsed<Sign>, Error> {
        val sign = when (val tryResult = (input.getOrNull(0)?.let { Result.Ok<UByte, Error>(it) } ?: Result.Err<UByte, Error>(err("expected UTC numeric offset, but found end of input")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<Sign>, Error>(tryResult.errValue()) }
        val sign1 =
            if (sign == 43u.toUByte()) {
                Sign.N(1)
            } else if (sign == 45u.toUByte()) {
                Sign.N(-1)
            } else {
                return err(err("expected '+' or '-' sign at start of UTC numeric offset, but found {found:?} instead", found = io.github.kotlinmania.jiff.shared.util.escape.Byte(sign)))
            }
        return Result.Ok<Parsed<Sign>, Error>(Parsed(value = sign1, input = ((input).subList(1, (input).size))))
    }

    public open fun parseHours(input: List<UByte>): Result<Parsed<ParsedOffsetHours>, Error> {
        val (hours, input1) = when (val tryResult = (split(input, 2)?.let { Result.Ok<Pair<List<UByte>, List<UByte>>, Error>(it) } ?: Result.Err<Pair<List<UByte>, List<UByte>>, Error>(err("expected two digit hour after sign, but found end of input")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<ParsedOffsetHours>, Error>(tryResult.errValue()) }
        val hours1 =
            when (val tryResult = i64(hours).withContext({
                err("failed to parse {hours:?} as hours (a two digit integer)", hours = Bytes(hours))
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<ParsedOffsetHours>, Error>(tryResult.errValue()) }
        // Note that we support a slightly bigger range of offsets than
        // Temporal. Temporal seems to support only up to 23 hours, but
        // we go up to 25 hours. This is done to support POSIX time zone
        // strings, which also require 25 hours (plus the maximal minute/second
        // components).
        val hours2 = when (val tryResult = Ri8.tryNew("hours", hours1).context("offset hours are not valid")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<ParsedOffsetHours>, Error>(tryResult.errValue()) }
        return Result.Ok<Parsed<ParsedOffsetHours>, Error>(Parsed(value = hours2, input = input1))
    }

    public open fun parseMinutes(input: List<UByte>): Result<Parsed<ParsedOffsetMinutes>, Error> {
        val (minutes, input1) = when (val tryResult = (split(input, 2)?.let { Result.Ok<Pair<List<UByte>, List<UByte>>, Error>(it) } ?: Result.Err<Pair<List<UByte>, List<UByte>>, Error>(err("expected two digit minute after hours, but found end of input")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<ParsedOffsetMinutes>, Error>(tryResult.errValue()) }
        val minutes1 =
            when (val tryResult = i64(minutes).withContext({
                err("failed to parse {minutes:?} as minutes (a two digit integer)", minutes = Bytes(minutes))
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<ParsedOffsetMinutes>, Error>(tryResult.errValue()) }
        val minutes2 = when (val tryResult = Ri8.tryNew("minutes", minutes1).context("minutes are not valid")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<ParsedOffsetMinutes>, Error>(tryResult.errValue()) }
        return Result.Ok<Parsed<ParsedOffsetMinutes>, Error>(Parsed(value = minutes2, input = input1))
    }

    public open fun parseSeconds(input: List<UByte>): Result<Parsed<ParsedOffsetSeconds>, Error> {
        val (seconds, input1) = when (val tryResult = (split(input, 2)?.let { Result.Ok<Pair<List<UByte>, List<UByte>>, Error>(it) } ?: Result.Err<Pair<List<UByte>, List<UByte>>, Error>(err("expected two digit second after hours, but found end of input")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<ParsedOffsetSeconds>, Error>(tryResult.errValue()) }
        val seconds1 =
            when (val tryResult = i64(seconds).withContext({
                err("failed to parse {seconds:?} as seconds (a two digit integer)", seconds = Bytes(seconds))
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<ParsedOffsetSeconds>, Error>(tryResult.errValue()) }
        val seconds2 = when (val tryResult = Ri8.tryNew("seconds", seconds1).context("time zone offset seconds are not valid")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<ParsedOffsetSeconds>, Error>(tryResult.errValue()) }
        return Result.Ok<Parsed<ParsedOffsetSeconds>, Error>(Parsed(value = seconds2, input = input1))
    }

    /**
     * Parses a separator between hours/minutes or minutes/seconds. When
     * `true` is returned, we expect to parse the next component. When `false`
     * is returned, then no separator was found and there is no expectation of
     * finding another component.
     *
     * When in extended mode, true is returned if and only if a separator is
     * found.
     *
     * When in basic mode (not extended), then a subsequent component is only
     * expected when `input` begins with two ASCII digits.
     */
    public open fun parseSeparator(input: List<UByte>, extended: Boolean): Result<Parsed<Boolean>, Error> {
        var input1 = input
        if (!extended) {
            val expected = input1.size >= 2 && ((input1).subList(0, 2)).all(UByte::isAsciiDigit)
            return Result.Ok<Parsed<Boolean>, Error>(Parsed(value = expected, input = input1))
        }
        val isSeparator = (input1.getOrNull(0)?.let({ b -> b == 58u.toUByte() }) ?: false)
        if (isSeparator) {
            input1 = ((input1).subList(1, (input1).size))
        }
        return Result.Ok<Parsed<Boolean>, Error>(Parsed(value = isSeparator, input = input1))
    }

    public companion object {
        /**
         * Create a new UTC offset parser with the default configuration.
         */
        public fun new(): Parser = Parser(zulu = true, subminute = true, subsecond = true)
    }
}
