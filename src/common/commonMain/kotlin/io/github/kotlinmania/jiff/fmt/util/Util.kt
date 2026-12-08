// port-lint: source fmt/util.rs
@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.kotlinmania.jiff.fmt.util

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.withContext
import io.github.kotlinmania.jiff.fmt.Parsed
import io.github.kotlinmania.jiff.shared.util.error.err
import io.github.kotlinmania.jiff.shared.util.escape.Bytes
import io.github.kotlinmania.jiff.signedduration.SignedDuration
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.util.libm.signum
import io.github.kotlinmania.jiff.util.parse.fraction
import io.github.kotlinmania.jiff.util.parse.slicer
import io.github.kotlinmania.jiff.util.t.NANOS_PER_HOUR
import io.github.kotlinmania.jiff.util.t.NANOS_PER_MICRO
import io.github.kotlinmania.jiff.util.t.NANOS_PER_MILLI
import io.github.kotlinmania.jiff.util.t.NANOS_PER_MINUTE
import io.github.kotlinmania.jiff.util.t.NANOS_PER_SECOND
import io.github.kotlinmania.jiff.util.t.NoUnits
import io.github.kotlinmania.jiff.util.t.NoUnits128
import io.github.kotlinmania.jiff.util.t.SECONDS_PER_HOUR
import io.github.kotlinmania.jiff.util.t.SECONDS_PER_MINUTE
import io.github.kotlinmania.jiff.util.t.SpanHours
import io.github.kotlinmania.jiff.util.t.SpanMicroseconds
import io.github.kotlinmania.jiff.util.t.SpanMilliseconds
import io.github.kotlinmania.jiff.util.t.SpanMinutes
import io.github.kotlinmania.jiff.util.t.SpanSeconds
import io.github.kotlinmania.jiff.util.t.SubsecNanosecond
import io.github.kotlinmania.rustlang.core.num.checkedAbs
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.fromUtf8Unchecked
import io.github.kotlinmania.rustlang.core.str.len

/**
 * A simple formatter for converting `Long` values to ASCII byte strings.
 *
 * This avoids going through the formatting machinery which seems to
 * substantially slow things down.
 *
 * The `itoa` crate does the same thing as this formatter, but is a bit
 * faster. We roll our own which is a bit slower, but gets us enough of a win
 * to be satisfied with and with (almost) pure safe code.
 *
 * By default, this only includes the sign if it's negative. To always include
 * the sign, set `forceSign` to `true`.
 */
public open class DecimalFormatter(
    public var forceSign: Boolean?,
    public var minimumDigits: UByte,
    internal var paddingByte: UByte,
) {
    public open fun clone(): DecimalFormatter = DecimalFormatter(forceSign, minimumDigits, paddingByte)

    /**
     * The minimum number of digits/padding that this number should be
     * formatted with. If the number would have fewer digits than this, then
     * it is padded out with the padding byte (which is zero by default) until
     * the minimum is reached.
     *
     * The minimum number of digits is capped at the maximum number of digits
     * for an i64 value (which is 19).
     */
    public open fun padding(digits: UByte): DecimalFormatter {
        var digits1 = digits
        if (digits1 > Decimal.MAX_I64_DIGITS) {
            digits1 = Decimal.MAX_I64_DIGITS
        }
        return this.let { structBase0 -> DecimalFormatter(forceSign = structBase0.forceSign, minimumDigits = digits1, paddingByte = structBase0.paddingByte) }
    }

    /**
     * The padding byte to use when `padding` is set.
     *
     * The default is `0`.
     */
    public open fun paddingByte(byte: UByte): DecimalFormatter = this.let { structBase1 -> DecimalFormatter(forceSign = structBase1.forceSign, minimumDigits = structBase1.minimumDigits, paddingByte = byte) }

    public companion object {
        /**
         * Creates a new decimal formatter using the default configuration.
         */
        public fun new(): DecimalFormatter = DecimalFormatter(forceSign = null, minimumDigits = 0u.toUByte(), paddingByte = 48u.toUByte())

        public fun default(): DecimalFormatter = DecimalFormatter.new()
    }
}

/**
 * A formatted decimal number that can be converted to a sequence of bytes.
 */
public open class Decimal(
    public var buf: UByteArray,
    public var start: UByte,
    public var end: UByte,
) {
    /**
     * Returns the total number of ASCII bytes (including the sign) that are
     * used to represent this decimal number.
     */
    public open fun len(): UByte = (this.end - this.start).toUByte()

    /**
     * Returns the ASCII representation of this decimal as a byte slice.
     *
     * The slice returned is guaranteed to be valid ASCII.
     */
    public open fun asBytes(): List<UByte> = ((this.buf).sliceArray(this.start.toInt() until this.end.toInt())).asList()

    /**
     * Returns the ASCII representation of this decimal as a string slice.
     */
    public open fun asStr(): String {
        // SAFETY: This is safe because all bytes written to `self.buf` are
        // guaranteed to be ASCII (including in its initial state), and thus,
        // any subsequence is guaranteed to be valid UTF-8.
        return fromUtf8Unchecked(this.asBytes())
    }

    public companion object {
        /**
         * Discovered via `Long.MIN.toString().len()`.
         */
        public val MAX_I64_LEN: UByte = 20u.toUByte()

        /**
         * Discovered via `Long.MAX.toString().len()`.
         */
        public val MAX_I64_DIGITS: UByte = 19u.toUByte()

        /**
         * Using the given formatter, turn the value given into a decimal
         * representation using ASCII bytes.
         */
        public fun new(formatter: DecimalFormatter, value: Long): Decimal {
            val value1 = value
            val sign = value1.signum()
            var value2 = value1.checkedAbs() ?: run {
                val buf = ubyteArrayOf(45u.toUByte(), 57u.toUByte(), 50u.toUByte(), 50u.toUByte(), 51u.toUByte(), 51u.toUByte(), 55u.toUByte(), 50u.toUByte(), 48u.toUByte(), 51u.toUByte(), 54u.toUByte(), 56u.toUByte(), 53u.toUByte(), 52u.toUByte(), 55u.toUByte(), 55u.toUByte(), 53u.toUByte(), 56u.toUByte(), 48u.toUByte(), 56u.toUByte())
                return Decimal(buf = buf, start = 0u.toUByte(), end = Decimal.MAX_I64_LEN)
            }
            val decimal = Decimal(buf = UByteArray(Decimal.MAX_I64_LEN.toInt()) { 0u.toUByte() }, start = Decimal.MAX_I64_LEN, end = Decimal.MAX_I64_LEN)
            while (true) {
                decimal.start -= 1u.toUByte()
                val digit = (value2 % 10).toUByte()
                value2 /= 10
                decimal.buf[decimal.start.toInt()] = (48u.toUByte() + digit).toUByte()
                if (value2 == 0) {
                    break
                }
            }
            while (decimal.len() < formatter.minimumDigits.toInt()) {
                decimal.start -= 1u.toUByte()
                decimal.buf[decimal.start.toInt()] = formatter.paddingByte
            }
            if (sign < 0L) {
                decimal.start -= 1u.toUByte()
                decimal.buf[decimal.start.toInt()] = 45u.toUByte()
            } else when (val matchVal = formatter.forceSign) {
                null -> {}
                else -> {
                    val zeroIsPositive = matchVal
                    val asciiSign =
                        if (sign > 0L || zeroIsPositive) {
                            43u.toUByte()
                        } else {
                            45u.toUByte()
                        }
                    decimal.start -= 1u.toUByte()
                    decimal.buf[decimal.start.toInt()] = asciiSign
                }
            }
            return decimal
        }
    }
}

/**
 * A simple formatter for converting fractional components to ASCII byte
 * strings.
 *
 * We only support precision to 9 decimal places, which corresponds to
 * nanosecond precision as a fractional second component.
 */
public open class FractionalFormatter(
    internal var precision: UByte?,
) {
    public open fun clone(): FractionalFormatter = FractionalFormatter(precision)

    /**
     * Format the given value using this configuration as a decimal ASCII
     * fractional number.
     */
    public open fun format(value: Long): Fractional = Fractional.new(this, value)

    /**
     * Set the precision.
     *
     * If the `precision` is greater than `9`, then it is clamped to `9`.
     *
     * When the precision is not set, then it is automatically determined
     * based on the value.
     */
    public open fun precision(precision: UByte?): FractionalFormatter {
        val precision1 =
            when {
                precision == null -> null
                precision != null && precision > 9u.toUByte() -> 9
                else -> {
                    val p = precision
                    p
                }
            }
        return this.let { structBase2 -> FractionalFormatter(precision = precision1) }
    }

    /**
     * Returns true if and only if at least one digit will be written for the
     * given value.
     *
     * This is useful for callers that need to know whether to write
     * a decimal separator, e.g., `.`, before the digits.
     */
    public open fun willWriteDigits(value: Long): Boolean = (this.precision?.let({ p -> p > 0u.toUByte() }) ?: value != 0L)

    /**
     * Returns true if and only if this formatter has an explicit non-zero
     * precision setting.
     *
     * This is useful for determining whether something like `0.000` needs to
     * be written in the case of a `precision = Some(3)` setting and a zero
     * value.
     */
    public open fun hasNonZeroFixedPrecision(): Boolean = (this.precision?.let({ p -> p > 0u.toUByte() }) ?: false)

    /**
     * Returns true if and only if this formatter has fixed zero precision.
     * That is, no matter what is given as input, a fraction is never written.
     */
    public open fun hasZeroFixedPrecision(): Boolean = (this.precision?.let({ p -> p == 0u.toUByte() }) ?: false)

    public companion object {
        /**
         * Creates a new fractional formatter using the given precision settings.
         */
        public fun new(): FractionalFormatter = FractionalFormatter(precision = null)
    }
}

/**
 * A formatted fractional number that can be converted to a sequence of bytes.
 */
public open class Fractional(
    public var buf: UByteArray,
    public var end: UByte,
) {
    /**
     * Returns the ASCII representation of this fractional number as a byte
     * slice. The slice returned may be empty.
     *
     * The slice returned is guaranteed to be valid ASCII.
     */
    public open fun asBytes(): List<UByte> = ((this.buf).sliceArray(0 until this.end.toInt())).asList()

    /**
     * Returns the ASCII representation of this fractional number as a string
     * slice. The slice returned may be empty.
     */
    public open fun asStr(): String {
        // SAFETY: This is safe because all bytes written to `self.buf` are
        // guaranteed to be ASCII (including in its initial state), and thus,
        // any subsequence is guaranteed to be valid UTF-8.
        return fromUtf8Unchecked(this.asBytes())
    }

    public companion object {
        /**
         * Since we don't support precision bigger than this.
         */
        public val MAX_LEN: UByte = 9u.toUByte()

        /**
         * Using the given formatter, turn the value given into a fractional
         * decimal representation using ASCII bytes.
         *
         * Note that the fractional number returned *may* expand to an empty
         * slice of bytes. This occurs whenever the precision is set to `0`, or
         * when the precision is not set and the value is `0`. Any non-zero
         * explicitly set precision guarantees that the slice returned is not
         * empty.
         *
         * This panics if the value given isn't in the range `0 ..= 999_999_999`.
         */
        public fun new(formatter: FractionalFormatter, value: Long): Fractional {
            var value1 = value
            check(0L <= value1 && value1 <= 999999999L)
            val fractional = Fractional(buf = UByteArray(Fractional.MAX_LEN.toInt()) { 48u.toUByte() }, end = Fractional.MAX_LEN)
            var i = 9
            while (true) {
                i -= 1
                val digit = (value1 % 10L).toUByte()
                value1 /= 10L
                fractional.buf[i] += digit
                if (value1 == 0L) {
                    break
                }
            }
            when (val matchVal = formatter.precision) {
                null -> {
                    while (fractional.end > 0u.toUByte() && fractional.buf[fractional.end.toInt() - 1] == 48u.toUByte()) {
                        fractional.end -= 1u.toUByte()
                    }
                }
                else -> {
                    val precision = matchVal
                    fractional.end = precision
                }
            }
            return fractional
        }
    }
}

/**
 * Parses an optional fractional number from the start of `input`.
 *
 * If `input` does not begin with a `.` (or a `,`), then this returns `None`
 * and no input is consumed. Otherwise, up to 9 ASCII digits are parsed after
 * the decimal separator.
 *
 * While this is most typically used to parse the fractional component of
 * second units, it is also used to parse the fractional component of hours or
 * minutes in ISO 8601 duration parsing, and milliseconds and microseconds in
 * the "friendly" duration format. The return type in that case is obviously a
 * misnomer, but the range of possible values is still correct. (That is, the
 * fractional component of an hour is still limited to 9 decimal places per
 * the Temporal spec.)
 */
public fun parseTemporalFraction(input: List<UByte>): Result<Parsed<SubsecNanosecond?>, Error> {
    // TimeFraction :::
    // TemporalDecimalFraction
    //
    // TemporalDecimalFraction :::
    // TemporalDecimalSeparator DecimalDigit
    // TemporalDecimalSeparator DecimalDigit DecimalDigit
    // TemporalDecimalSeparator DecimalDigit DecimalDigit DecimalDigit
    // TemporalDecimalSeparator DecimalDigit DecimalDigit DecimalDigit
    // DecimalDigit
    // TemporalDecimalSeparator DecimalDigit DecimalDigit DecimalDigit
    // DecimalDigit DecimalDigit
    // TemporalDecimalSeparator DecimalDigit DecimalDigit DecimalDigit
    // DecimalDigit DecimalDigit DecimalDigit
    // TemporalDecimalSeparator DecimalDigit DecimalDigit DecimalDigit
    // DecimalDigit DecimalDigit DecimalDigit
    // DecimalDigit
    // TemporalDecimalSeparator DecimalDigit DecimalDigit DecimalDigit
    // DecimalDigit DecimalDigit DecimalDigit
    // DecimalDigit DecimalDigit
    // TemporalDecimalSeparator DecimalDigit DecimalDigit DecimalDigit
    // DecimalDigit DecimalDigit DecimalDigit
    // DecimalDigit DecimalDigit DecimalDigit
    //
    // TemporalDecimalSeparator ::: one of
    // . ,
    //
    // DecimalDigit :: one of
    // 0 1 2 3 4 5 6 7 8 9
    fun imp(input1: List<UByte>): Result<Parsed<SubsecNanosecond?>, Error> {
        var input12 = input1
        val mkdigits = slicer(input12)
        while (mkdigits(input12).len() <= 8 && (input12.first()?.let(UByte::isAsciiDigit) ?: false)) {
            input12 = ((input12).subList(1, (input12).size))
        }
        val digits = mkdigits(input12)
        if (digits.isEmpty()) {
            return err(err("found decimal after seconds component, but did not find any decimal digits after decimal"))
        }
        // I believe this error can never happen, since we know we have no more
        // than 9 ASCII digits. Any sequence of 9 ASCII digits can be parsed
        // into an `Long`.
        val nanoseconds =
            when (val tryResult = fraction(digits, 9).mapErr({ err ->
                err("failed to parse {digits:?} as fractional component (up to 9 digits, nanosecond precision): {err}", digits = Bytes(digits))
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<SubsecNanosecond?>, Error>(tryResult.errValue()) }
        // I believe this is also impossible to fail, since the maximal
        // fractional nanosecond is 999_999_999, and which also corresponds
        // to the maximal expressible number with 9 ASCII digits. So every
        // possible expressible value here is in range.
        val nanoseconds1 = when (val tryResult = SubsecNanosecond.tryNew("nanoseconds", nanoseconds).mapErr({ err -> err("fractional nanoseconds are not valid: {err}") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Parsed<SubsecNanosecond?>, Error>(tryResult.errValue()) }
        return Result.Ok<Parsed<SubsecNanosecond?>, Error>(Parsed(value = nanoseconds1, input = input12))
    }
    if (input.isEmpty() || (input[0] != 46u.toUByte() && input[0] != 44u.toUByte())) {
        return Result.Ok<Parsed<SubsecNanosecond?>, Error>(Parsed(value = null, input = input))
    }
    return imp(((input).subList(1, (input).size)))
}

/**
 * This routine returns a span based on the given with fractional time applied
 * to it.
 *
 * For example, given a span like `P1dT1.5h`, the `unit` would be
 * `Unit.Hour`, the `value` would be `1` and the `fraction` would be
 * `500_000_000`. The span given would just be `1d`. The span returned would
 * be `P1dT1h30m`.
 *
 * Note that `fraction` can be a fractional hour, minute, second, millisecond
 * or microsecond (even though its type suggests its only a fraction of a
 * second). When milliseconds or microseconds, the given fraction has any
 * sub-nanosecond precision truncated.
 *
 * # Errors
 *
 * This can error if the resulting units would be too large for the limits on
 * a `span`. This also errors if `unit` is not `Hour`, `Minute`, `Second`,
 * `Millisecond` or `Microsecond`.
 */
public fun fractionalTimeToSpan(unit: Unit, value: NoUnits, fraction: SubsecNanosecond, span: Span): Result<Span, Error> {
    var span1 = span
    val allowed =
        when (unit) {
            Unit.Hour, Unit.Minute, Unit.Second, Unit.Millisecond, Unit.Microsecond -> true
            else -> false
        }
    if (!allowed) {
        return err(err("fractional {unit} units are not allowed", unit = unit.singular()))
    }
    // We switch everything over to nanoseconds and then divy that up as
    // appropriate. In general, we always create a balanced span, but there
    // are some cases where we can't. For example, if one serializes a span
    // with both the maximum number of seconds and the maximum number of
    // milliseconds, then this just can't be balanced due to the limits on
    // each of the units. When this kind of span is serialized to a string,
    // it results in a second value that is actually bigger than the maximum
    // allowed number of seconds in a span. So here, we have to reverse that
    // operation and spread the seconds over smaller units. This in turn
    // creates an unbalanced span. Annoying.
    //
    // The above is why we have `if unitValue> MAX ( <do adjustments> )` in
    // the balancing code below. Basically, if we overshoot our limit, we back
    // out anything over the limit and carry it over to the lesser units. If
    // our value is truly too big, then the final call to set nanoseconds will
    // fail.
    val value1 = NoUnits128.rfrom(value)
    val fraction1 = NoUnits128.rfrom(fraction)
    var nanos =
        when (unit) {
            Unit.Hour -> {
                (value1 * NANOS_PER_HOUR) + (fraction1 * SECONDS_PER_HOUR)
            }
            Unit.Minute -> {
                (value1 * NANOS_PER_MINUTE) + (fraction1 * SECONDS_PER_MINUTE)
            }
            Unit.Second -> (value1 * NANOS_PER_SECOND) + fraction1
            Unit.Millisecond -> {
                (value1 * NANOS_PER_MILLI) + (fraction1 / NANOS_PER_MICRO)
            }
            Unit.Microsecond -> {
                (value1 * NANOS_PER_MICRO) + (fraction1 / NANOS_PER_MILLI)
            }
            // We return an error above if we hit this case.
            else -> error("unsupported unit: $unit")
        }
    if (unit >= Unit.Hour && nanos > 0) {
        var hours = nanos / NANOS_PER_HOUR
        nanos %= NANOS_PER_HOUR
        if (hours > SpanHours.MAX_SELF) {
            nanos += (hours - SpanHours.MAX_SELF) * NANOS_PER_HOUR
            hours = NoUnits128.rfrom(SpanHours.MAX_SELF)
        }
        // OK because we just checked that our units are in range.
        span1 = span1.tryHoursRanged(hours).unwrap()
    }
    if (unit >= Unit.Minute && nanos > 0) {
        var minutes = nanos / NANOS_PER_MINUTE
        nanos %= NANOS_PER_MINUTE
        if (minutes > SpanMinutes.MAX_SELF) {
            nanos += (minutes - SpanMinutes.MAX_SELF) * NANOS_PER_MINUTE
            minutes = NoUnits128.rfrom(SpanMinutes.MAX_SELF)
        }
        // OK because we just checked that our units are in range.
        span1 = span1.tryMinutesRanged(minutes).unwrap()
    }
    if (unit >= Unit.Second && nanos > 0) {
        var seconds = nanos / NANOS_PER_SECOND
        nanos %= NANOS_PER_SECOND
        if (seconds > SpanSeconds.MAX_SELF) {
            nanos += (seconds - SpanSeconds.MAX_SELF) * NANOS_PER_SECOND
            seconds = NoUnits128.rfrom(SpanSeconds.MAX_SELF)
        }
        // OK because we just checked that our units are in range.
        span1 = span1.trySecondsRanged(seconds).unwrap()
    }
    if (unit >= Unit.Millisecond && nanos > 0) {
        var millis = nanos / NANOS_PER_MILLI
        nanos %= NANOS_PER_MILLI
        if (millis > SpanMilliseconds.MAX_SELF) {
            nanos += (millis - SpanMilliseconds.MAX_SELF) * NANOS_PER_MILLI
            millis = NoUnits128.rfrom(SpanMilliseconds.MAX_SELF)
        }
        // OK because we just checked that our units are in range.
        span1 = span1.tryMillisecondsRanged(millis).unwrap()
    }
    if (unit >= Unit.Microsecond && nanos > 0) {
        var micros = nanos / NANOS_PER_MICRO
        nanos %= NANOS_PER_MICRO
        if (micros > SpanMicroseconds.MAX_SELF) {
            nanos += (micros - SpanMicroseconds.MAX_SELF) * NANOS_PER_MICRO
            micros = NoUnits128.rfrom(SpanMicroseconds.MAX_SELF)
        }
        // OK because we just checked that our units are in range.
        span1 = span1.tryMicrosecondsRanged(micros).unwrap()
    }
    if (nanos > 0) {
        span1 = when (val tryResult = span1.tryNanosecondsRanged(nanos).withContext({
            err("failed to set nanosecond value {nanos} on span determined from {value}.{fraction}")
        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
    }
    return Result.Ok<Span, Error>(span1)
}

/**
 * Like `fractionalTimeToSpan`, but just converts the fraction of the given
 * unit to a signed duration.
 *
 * Since a signed duration doesn't keep track of individual units, there is
 * no loss of fidelity between it and ISO 8601 durations like there is for
 * `Span`.
 *
 * Note that `fraction` can be a fractional hour, minute, second, millisecond
 * or microsecond (even though its type suggests its only a fraction of a
 * second). When milliseconds or microseconds, the given fraction has any
 * sub-nanosecond precision truncated.
 *
 * # Errors
 *
 * This returns an error if `unit` is not `Hour`, `Minute`, `Second`,
 * `Millisecond` or `Microsecond`.
 */
public fun fractionalTimeToDuration(unit: Unit, fraction: SubsecNanosecond): Result<SignedDuration, Error> {
    val fraction1 = NoUnits.rfrom(fraction)
    val nanos =
        when (unit) {
            Unit.Hour -> fraction1 * SECONDS_PER_HOUR
            Unit.Minute -> fraction1 * SECONDS_PER_MINUTE
            Unit.Second -> fraction1
            Unit.Millisecond -> fraction1 / NANOS_PER_MICRO
            Unit.Microsecond -> fraction1 / NANOS_PER_MILLI
            else -> {
                val unit1 = unit
                return err(err("fractional {unit} units are not allowed", unit1 = unit1.singular()))
            }
        }
    return Result.Ok<SignedDuration, Error>(SignedDuration.fromNanos(nanos.get()))
}
