// port-lint: source fmt/friendly/parser.rs
package io.github.kotlinmania.jiff.fmt.friendly.parser

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.fmt.Parsed
import io.github.kotlinmania.jiff.fmt.friendly.parserlabel.find
import io.github.kotlinmania.jiff.fmt.util.fractionalTimeToDuration
import io.github.kotlinmania.jiff.fmt.util.fractionalTimeToSpan
import io.github.kotlinmania.jiff.fmt.util.parseTemporalFraction
import io.github.kotlinmania.jiff.signedduration.SignedDuration
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.util.escape.Bytes
import io.github.kotlinmania.jiff.util.t.NoUnits
import io.github.kotlinmania.jiff.util.t.SECONDS_PER_HOUR
import io.github.kotlinmania.jiff.util.t.SECONDS_PER_MINUTE
import io.github.kotlinmania.jiff.util.t.Sign
import io.github.kotlinmania.jiff.util.t.SubsecNanosecond
import io.github.kotlinmania.rustlang.core.char.methods.isAsciiDigit
import io.github.kotlinmania.rustlang.core.cmp.min
import io.github.kotlinmania.rustlang.core.convert.num.from
import io.github.kotlinmania.rustlang.core.mem.get
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.num.checkedMul
import io.github.kotlinmania.rustlang.core.num.checkedSub
import io.github.kotlinmania.rustlang.core.result.Result

/**
 * A parser for Jiff's "friendly" duration format.
 *
 * See the [module documentation](super) for more details on the precise
 * format supported by this parser.
 *
 * Unlike [`SpanPrinter`](SpanPrinter), this parser doesn't have any
 * configuration knobs. While it may grow some in the future, the approach
 * taken here is for the parser to support the entire grammar. That is, the
 * parser can parse anything emitted by `SpanPrinter`. (And indeed, the
 * parser can even handle things that the printer can't emit due to lack of
 * configurability. For example, `1hour1m` is a valid friendly duration,
 * but `SpanPrinter` cannot emit it due to a mixing of verbose and compact
 * designator labels.)
 *
 * # Advice
 *
 * Since this parser has no configuration, there are generally only two reasons
 * why you might want to use this type specifically:
 *
 * 1. You need to parse from `[UByte]`.
 * 2. You need to parse _only_ the "friendly" format.
 *
 * Otherwise, you can use the `FromStr` implementations on both `Span` and
 * `SignedDuration`, which automatically support the friendly format in
 * addition to the ISO 8601 format simultaneously:
 *
 * ```kotlin
 * import jiff.SignedDuration
 * import jiff.Span
 * import jiff.ToSpan
 *
 * val span: Span = "5 years, 2 months".parse(Span.parse).getOrElse { return Result.failure(it) }
 * check(span == 5.years().months(2).fieldwise())
 * val sdur: SignedDuration = "5 hours, 2 minutes".parse(SignedDuration.parse).getOrElse { return Result.failure(it) }
 * check(sdur == SignedDuration.new(5 * 60 * 60 + 2 * 60, 0))
 * ```
 *
 * # Example
 *
 * This example shows how to parse a `Span` directly from `String`:
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.fmt.friendly.SpanParser
 *
 * var PARSER: SpanParser = SpanParser.new()
 * val string = "1 year, 3 months, 15:00:01.3"
 * val span = PARSER.parseSpan(string).getOrElse { return Result.failure(it) }
 * check(span == 1.year().months(3).hours(15).seconds(1).milliseconds(300).fieldwise())
 * // Negative durations are supported too!
 * val string1 = "1 year, 3 months, 15:00:01.3 ago"
 * val span1 = PARSER.parseSpan(string1).getOrElse { return Result.failure(it) }
 * check(span1 == -1.year().months(3).hours(15).seconds(1).milliseconds(300).fieldwise())
 * ```
 */
public open class SpanParser(
    public var private: Unit,
) {
    public open fun clone(): SpanParser = SpanParser(private)

    /**
     * Run the parser on the given string (which may be plain bytes) and,
     * if successful, return the parsed `Span`.
     *
     * See the [module documentation](super) for more details on the specific
     * grammar supported by this parser.
     *
     * # Example
     *
     * This shows a number of different duration formats that can be parsed
     * into a `Span`:
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.fmt.friendly.SpanParser
     *
     * var PARSER: SpanParser = SpanParser.new()
     * val spans = listOf(Pair("40d", 40.days()), Pair("40 days", 40.days()), Pair("1y1d", 1.year().days(1)), Pair("1yr 1d", 1.year().days(1)), Pair("3d4h59m", 3.days().hours(4).minutes(59)), Pair("3 days, 4 hours, 59 minutes", 3.days().hours(4).minutes(59)), Pair("3d 4h 59m", 3.days().hours(4).minutes(59)), Pair("2h30m", 2.hours().minutes(30)), Pair("2h 30m", 2.hours().minutes(30)), Pair("1mo", 1.month()), Pair("1w", 1.week()), Pair("1 week", 1.week()), Pair("1w4d", 1.week().days(4)), Pair("1 wk 4 days", 1.week().days(4)), Pair("1m", 1.minute()), Pair("0.0021s", 2.milliseconds().microseconds(100)), Pair("0s", 0.seconds()), Pair("0d", 0.seconds()), Pair("0 days", 0.seconds()), Pair("1y1mo1d1h1m1.1s", 1.year().months(1).days(1).hours(1).minutes(1).seconds(1).milliseconds(100)), Pair("1yr 1mo 1day 1hr 1min 1.1sec", 1.year().months(1).days(1).hours(1).minutes(1).seconds(1).milliseconds(100)), Pair("1 year, 1 month, 1 day, 1 hour, 1 minute 1.1 seconds", 1.year().months(1).days(1).hours(1).minutes(1).seconds(1).milliseconds(100)), Pair("1 year, 1 month, 1 day, 01:01:01.1", 1.year().months(1).days(1).hours(1).minutes(1).seconds(1).milliseconds(100)), Pair("1 yr, 1 month, 1 d, 1 h, 1 min 1.1 second", 1.year().months(1).days(1).hours(1).minutes(1).seconds(1).milliseconds(100)))
     * for ((string, span) in spans) {
     *     val parsed = PARSER.parseSpan(string).getOrElse { return Result.failure(it) }
     *     check(span.fieldwise() == parsed.fieldwise())
     * }
     * ```
     */
    public open fun parseSpan(input: List<UByte>): Result<Span, Error> {
        val input1 = input
        val parsed =
            when (val tryResult = this.parseToSpan(input1).withContext({
                err("failed to parse {input:?} in the \"friendly\" format", input1 = Bytes(input1))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        val span =
            when (val tryResult = parsed.intoFull().withContext({
                err("failed to parse {input:?} in the \"friendly\" format", input1 = Bytes(input1))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(span)
    }

    /**
     * Run the parser on the given string (which may be plain bytes) and,
     * if successful, return the parsed `SignedDuration`.
     *
     * See the [module documentation](super) for more details on the specific
     * grammar supported by this parser.
     *
     * # Example
     *
     * This shows a number of different duration formats that can be parsed
     * into a `SignedDuration`:
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.fmt.friendly.SpanParser
     *
     * var PARSER: SpanParser = SpanParser.new()
     * val durations = listOf(Pair("2h30m", SignedDuration.fromSecs(2 * 60 * 60 + 30 * 60)), Pair("2 hrs 30 mins", SignedDuration.fromSecs(2 * 60 * 60 + 30 * 60)), Pair("2 hours 30 minutes", SignedDuration.fromSecs(2 * 60 * 60 + 30 * 60)), Pair("2 hrs 30 minutes", SignedDuration.fromSecs(2 * 60 * 60 + 30 * 60)), Pair("2.5h", SignedDuration.fromSecs(2 * 60 * 60 + 30 * 60)), Pair("1m", SignedDuration.fromMins(1)), Pair("1.5m", SignedDuration.fromSecs(90)), Pair("0.0021s", SignedDuration.new(0, 2100000)), Pair("0s", SignedDuration.ZERO), Pair("0.000000001s", SignedDuration.fromNanos(1)))
     * for ((string, duration) in durations) {
     *     val parsed = PARSER.parseDuration(string).getOrElse { return Result.failure(it) }
     *     check(duration == parsed)
     * }
     * ```
     */
    public open fun parseDuration(input: List<UByte>): Result<SignedDuration, Error> {
        val input1 = input
        val parsed =
            when (val tryResult = this.parseToDuration(input1).withContext({
                err("failed to parse {input:?} in the \"friendly\" format", input1 = Bytes(input1))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<SignedDuration, Error>(tryResult.errValue()) }
        val sdur =
            when (val tryResult = parsed.intoFull().withContext({
                err("failed to parse {input:?} in the \"friendly\" format", input1 = Bytes(input1))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<SignedDuration, Error>(tryResult.errValue()) }
        return Result.Ok<SignedDuration, Error>(sdur)
    }

    public open fun parseToSpan(input: List<UByte>): Result<Parsed<Span>, Error> {
        if (input.isEmpty()) {
            return Result.Err<Parsed<Span>, Error>(err("an empty string is not a valid duration"))
        }
        // Guard prefix sign parsing to avoid the function call, which is
        // marked unlineable to keep the fast path tighter.
        val (sign1, input2) =
            if (!(input.first()?.let({ b -> when (b) {
                43u.toUByte(), 45u.toUByte() -> true
                else -> false
            } }) ?: false)) {
                Pair(null, input)
            } else {
                val structVal = this.parsePrefixSign(input)
                val sign = structVal.value
                val input1 = structVal.input
                Pair(sign, input1)
            }
        val structVal1 = when (val tryResult = this.parseUnitValue(input2)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Span>, Error>(tryResult.errValue()) }
        val value = structVal1.value
        val input3 = structVal1.input
        val firstUnitValue = value ?: return Result.Err<Parsed<Span>, Error>(err("parsing a friendly duration requires it to start with a unit value (a decimal integer) after an optional sign, but no integer was found"))
        val structVal2 = when (val tryResult = this.parseUnitsToSpan(input3, firstUnitValue)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Span>, Error>(tryResult.errValue()) }
        val span = structVal2.value
        val input4 = structVal2.input
        // As with the prefix sign parsing, guard it to avoid calling the
        // function.
        val (sign2, input5) =
            if (!(input4.first()?.let(::isWhitespace) ?: false)) {
                Pair(sign1.unwrapOr(Sign.N(1)), input4)
            } else {
                val parsed = when (val tryResult = this.parseSuffixSign(sign1, input4)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Span>, Error>(tryResult.errValue()) }
                Pair(parsed.value, parsed.input)
            }
        return Result.Ok<Parsed<Span>, Error>(Parsed(value = span * Long.from(sign2.get()), input = input5))
    }

    public open fun parseToDuration(input: List<UByte>): Result<Parsed<SignedDuration>, Error> {
        if (input.isEmpty()) {
            return Result.Err<Parsed<SignedDuration>, Error>(err("an empty string is not a valid duration"))
        }
        // Guard prefix sign parsing to avoid the function call, which is
        // marked unlineable to keep the fast path tighter.
        val (sign1, input2) =
            if (!(input.first()?.let({ b -> when (b) {
                43u.toUByte(), 45u.toUByte() -> true
                else -> false
            } }) ?: false)) {
                Pair(null, input)
            } else {
                val structVal = this.parsePrefixSign(input)
                val sign = structVal.value
                val input1 = structVal.input
                Pair(sign, input1)
            }
        val structVal1 = when (val tryResult = this.parseUnitValue(input2)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
        val value = structVal1.value
        val input3 = structVal1.input
        val firstUnitValue = value ?: return Result.Err<Parsed<SignedDuration>, Error>(err("parsing a friendly duration requires it to start with a unit value (a decimal integer) after an optional sign, but no integer was found"))
        val structVal2 = when (val tryResult = this.parseUnitsToDuration(input3, firstUnitValue)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
        var sdur = structVal2.value
        val input4 = structVal2.input
        // As with the prefix sign parsing, guard it to avoid calling the
        // function.
        val (sign2, input5) =
            if (!(input4.first()?.let(::isWhitespace) ?: false)) {
                Pair(sign1.unwrapOr(Sign.N(1)), input4)
            } else {
                val parsed = when (val tryResult = this.parseSuffixSign(sign1, input4)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
                Pair(parsed.value, parsed.input)
            }
        if (sign2 < 0) {
            sdur = -sdur
        }
        return Result.Ok<Parsed<SignedDuration>, Error>(Parsed(value = sdur, input = input5))
    }

    public open fun parseUnitsToSpan(input: List<UByte>, firstUnitValue: NoUnits): Result<Parsed<Span>, Error> {
        var input1 = input
        var parsedAnyAfterComma = true
        var prevUnit: Unit? = null
        var value = firstUnitValue
        var span = Span.new()
        while (true) {
            val parsed = when (val tryResult = this.parseHmsMaybe(input1, value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Span>, Error>(tryResult.errValue()) }
            input1 = parsed.input
            when (val matchVal = parsed.value) {
                null -> {}
                else -> {
                    val hms = matchVal
                    if (prevUnit != null) {
                        val prevUnit1 = prevUnit
                        if (prevUnit1 <= Unit.Hour) {
                            return Result.Err<Parsed<Span>, Error>(err("found 'HH:MM:SS' after unit {prev_unit}, but 'HH:MM:SS' can only appear after years, months, weeks or days", prevUnit1 = prevUnit1.singular()))
                        }
                    }
                    span = when (val tryResult = setSpanUnitValue(Unit.Hour, hms.hour, span)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Span>, Error>(tryResult.errValue()) }
                    span = when (val tryResult = setSpanUnitValue(Unit.Minute, hms.minute, span)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Span>, Error>(tryResult.errValue()) }
                    span = when (val matchVal1 = hms.fraction) {
                        null -> {
                            when (val tryResult = setSpanUnitValue(Unit.Second, hms.second, span)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Span>, Error>(tryResult.errValue()) }
                        }
                        else -> {
                            val fraction = matchVal1
                            when (val tryResult = fractionalTimeToSpan(Unit.Second, hms.second, fraction, span)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Span>, Error>(tryResult.errValue()) }
                        }
                    }
                    break
                }
            }
            val fraction1 =
                if ((input1.first()?.let({ b -> b == 46u.toUByte() || b == 44u.toUByte() }) ?: false)) {
                    val parsed1 = when (val tryResult = parseTemporalFraction(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Span>, Error>(tryResult.errValue()) }
                    input1 = parsed1.input
                    parsed1.value
                } else {
                    null
                }
            // Eat any optional whitespace between the unit value and label.
            input1 = this.parseOptionalWhitespace(input1).input
            // Parse the actual unit label/designator.
            val parsed2 = when (val tryResult = this.parseUnitDesignator(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Span>, Error>(tryResult.errValue()) }
            input1 = parsed2.input
            val unit = parsed2.value
            // A comma is allowed to immediately follow the designator.
            // Since this is a rarer case, we guard it with a check to see
            // if the comma is there and only then call the function (which is
            // marked unlineable to try and keep the hot path tighter).
            if ((input1.first()?.let({ b -> b == 44u.toUByte() }) ?: false)) {
                input1 = when (val tryResult = this.parseOptionalComma(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Span>, Error>(tryResult.errValue()) }.input
                parsedAnyAfterComma = false
            }
            if (prevUnit != null) {
                val prevUnit2 = prevUnit
                if (prevUnit2 <= unit) {
                    return Result.Err<Parsed<Span>, Error>(err("found value {value:?} with unit {unit} after unit {prev_unit}, but units must be written from largest to smallest (and they can't be repeated)", unit = unit.singular(), prevUnit2 = prevUnit2.singular()))
                }
            }
            prevUnit = unit
            if (fraction1 != null) {
                val fraction2 = fraction1
                span = when (val tryResult = fractionalTimeToSpan(unit, value, fraction2, span)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Span>, Error>(tryResult.errValue()) }
                // Once we see a fraction, we are done. We don't permit parsing
                // any more units. That is, a fraction can only occur on the
                // lowest unit of time.
                break
            } else {
                span = when (val tryResult = setSpanUnitValue(unit, value, span)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Span>, Error>(tryResult.errValue()) }
            }
            // Eat any optional whitespace after the designator (or comma) and
            // before the next unit value. But if we don't see a unit value,
            // we don't eat the whitespace.
            val afterWhitespace = this.parseOptionalWhitespace(input1).input
            val parsed3 = when (val tryResult = this.parseUnitValue(afterWhitespace)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Span>, Error>(tryResult.errValue()) }
            value = when (val matchVal2 = parsed3.value) {
                null -> { break }
                else -> {
                    val value1 = matchVal2
                    value1
                }
            }
            input1 = parsed3.input
            parsedAnyAfterComma = true
        }
        if (!parsedAnyAfterComma) {
            return Result.Err<Parsed<Span>, Error>(err("found comma at the end of duration, but a comma indicates at least one more unit follows and none were found after {prev_unit}", prevUnit = prevUnit!!.plural()))
        }
        return Result.Ok<Parsed<Span>, Error>(Parsed(value = span, input = input1))
    }

    public open fun parseUnitsToDuration(input: List<UByte>, firstUnitValue: NoUnits): Result<Parsed<SignedDuration>, Error> {
        var input1 = input
        var parsedAnyAfterComma = true
        var prevUnit: Unit? = null
        var value = firstUnitValue
        var sdur = SignedDuration.ZERO
        while (true) {
            val parsed = when (val tryResult = this.parseHmsMaybe(input1, value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
            input1 = parsed.input
            when (val matchVal = parsed.value) {
                null -> {}
                else -> {
                    val hms = matchVal
                    if (prevUnit != null) {
                        val prevUnit1 = prevUnit
                        if (prevUnit1 <= Unit.Hour) {
                            return Result.Err<Parsed<SignedDuration>, Error>(err("found 'HH:MM:SS' after unit {prev_unit}, but 'HH:MM:SS' can only appear after years, months, weeks or days", prevUnit1 = prevUnit1.singular()))
                        }
                    }
                    sdur = when (val tryResult = (sdur.checkedAdd(when (val tryResult = durationUnitValue(Unit.Hour, hms.hour)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) })?.let { Result.Ok<Parsed<SignedDuration>, Error>(it) } ?: Result.Err<Parsed<SignedDuration>, Error>(err("accumulated `SignedDuration` overflowed when adding {value} of unit hour")))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
                    sdur = when (val tryResult = (sdur.checkedAdd(when (val tryResult = durationUnitValue(Unit.Minute, hms.minute)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) })?.let { Result.Ok<Parsed<SignedDuration>, Error>(it) } ?: Result.Err<Parsed<SignedDuration>, Error>(err("accumulated `SignedDuration` overflowed when adding {value} of unit minute")))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
                    sdur = when (val tryResult = (sdur.checkedAdd(when (val tryResult = durationUnitValue(Unit.Second, hms.second)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) })?.let { Result.Ok<Parsed<SignedDuration>, Error>(it) } ?: Result.Err<Parsed<SignedDuration>, Error>(err("accumulated `SignedDuration` overflowed when adding {value} of unit second")))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
                    when (val matchVal1 = hms.fraction) {
                        null -> {}
                        else -> {
                            val f = matchVal1
                            // nanos += fractionalTimeToNanos(Unit.Second, fraction)?;
                            val f1 = when (val tryResult = fractionalTimeToDuration(Unit.Second, f)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
                            sdur = when (val tryResult = (sdur.checkedAdd(f1)?.let { Result.Ok<Parsed<SignedDuration>, Error>(it) } ?: Result.Err<Parsed<SignedDuration>, Error>(err("")))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
                        }
                    }
                    break
                }
            }
            val fraction =
                if ((input1.first()?.let({ b -> b == 46u.toUByte() || b == 44u.toUByte() }) ?: false)) {
                    val parsed1 = when (val tryResult = parseTemporalFraction(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
                    input1 = parsed1.input
                    parsed1.value
                } else {
                    null
                }
            // Eat any optional whitespace between the unit value and label.
            input1 = this.parseOptionalWhitespace(input1).input
            // Parse the actual unit label/designator.
            val parsed2 = when (val tryResult = this.parseUnitDesignator(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
            input1 = parsed2.input
            val unit = parsed2.value
            // A comma is allowed to immediately follow the designator.
            // Since this is a rarer case, we guard it with a check to see
            // if the comma is there and only then call the function (which is
            // marked unlineable to try and keep the hot path tighter).
            if ((input1.first()?.let({ b -> b == 44u.toUByte() }) ?: false)) {
                input1 = when (val tryResult = this.parseOptionalComma(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }.input
                parsedAnyAfterComma = false
            }
            if (prevUnit != null) {
                val prevUnit2 = prevUnit
                if (prevUnit2 <= unit) {
                    return Result.Err<Parsed<SignedDuration>, Error>(err("found value {value:?} with unit {unit} after unit {prev_unit}, but units must be written from largest to smallest (and they can't be repeated)", unit = unit.singular(), prevUnit2 = prevUnit2.singular()))
                }
            }
            prevUnit = unit
            sdur = when (val tryResult = (sdur.checkedAdd(when (val tryResult = durationUnitValue(unit, value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) })?.let { Result.Ok<Parsed<SignedDuration>, Error>(it) } ?: Result.Err<Parsed<SignedDuration>, Error>(err("accumulated `SignedDuration` overflowed when adding {value} of unit {unit}", unit = unit.singular())))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
            if (fraction != null) {
                val f2 = fraction
                val f3 = when (val tryResult = fractionalTimeToDuration(unit, f2)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
                sdur = when (val tryResult = (sdur.checkedAdd(f3)?.let { Result.Ok<Parsed<SignedDuration>, Error>(it) } ?: Result.Err<Parsed<SignedDuration>, Error>(err("")))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
                // Once we see a fraction, we are done. We don't permit parsing
                // any more units. That is, a fraction can only occur on the
                // lowest unit of time.
                break
            }
            // Eat any optional whitespace after the designator (or comma) and
            // before the next unit value. But if we don't see a unit value,
            // we don't eat the whitespace.
            val afterWhitespace = this.parseOptionalWhitespace(input1).input
            val parsed3 = when (val tryResult = this.parseUnitValue(afterWhitespace)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
            value = when (val matchVal2 = parsed3.value) {
                null -> { break }
                else -> {
                    val value1 = matchVal2
                    value1
                }
            }
            input1 = parsed3.input
            parsedAnyAfterComma = true
        }
        if (!parsedAnyAfterComma) {
            return Result.Err<Parsed<SignedDuration>, Error>(err("found comma at the end of duration, but a comma indicates at least one more unit follows and none were found after {prev_unit}", prevUnit = prevUnit!!.plural()))
        }
        return Result.Ok<Parsed<SignedDuration>, Error>(Parsed(value = sdur, input = input1))
    }

    /**
     * This possibly parses a `HH: MM: SS[.fraction]`.
     *
     * This expects that a unit value has been parsed and looks for a `:`
     * at `input[0]`. If `:` is found, then this proceeds to parse HMS.
     * Otherwise, a `None` value is returned.
     */
    public open fun parseHmsMaybe(input: List<UByte>, hour: NoUnits): Result<Parsed<Hms?>, Error> {
        if (!(input.first()?.let({ b -> b == 58u.toUByte() }) ?: false)) {
            return Result.Ok<Parsed<Hms?>, Error>(Parsed(input = input, value = null))
        }
        val structVal = when (val tryResult = this.parseHms(((input).subList(1, (input).size)), hour)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Hms?>, Error>(tryResult.errValue()) }
        val input1 = structVal.input
        val value = structVal.value
        return Result.Ok<Parsed<Hms?>, Error>(Parsed(input = input1, value = value))
    }

    /**
     * This parses a `HH: MM: SS[.fraction]` when it is known/expected to be
     * present.
     *
     * This is also marked as non-inlined since we expect this to be a
     * less common case. Where as `parseHmsMaybe` is called unconditionally
     * to check to see if the HMS should be parsed.
     *
     * This assumes that the beginning of `input` immediately follows the
     * first `:` in `HH: MM: SS[.fraction]`.
     */
    public open fun parseHms(input: List<UByte>, hour: NoUnits): Result<Parsed<Hms>, Error> {
        val structVal = when (val tryResult = this.parseUnitValue(input)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Hms>, Error>(tryResult.errValue()) }
        val input1 = structVal.input
        val value = structVal.value
        val minute = value ?: return Result.Err<Parsed<Hms>, Error>(err("expected to parse minute in 'HH:MM:SS' format following parsed hour of {hour}"))
        if (!(input1.first()?.let({ b -> b == 58u.toUByte() }) ?: false)) {
            return Result.Err<Parsed<Hms>, Error>(err("when parsing 'HH:MM:SS' format, expected to see a ':' after the parsed minute of {minute}"))
        }
        val input2 = input1[1 until input1.size]
        val structVal1 = when (val tryResult = this.parseUnitValue(input2)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Hms>, Error>(tryResult.errValue()) }
        val input3 = structVal1.input
        val value1 = structVal1.value
        val second = value1 ?: return Result.Err<Parsed<Hms>, Error>(err("expected to parse second in 'HH:MM:SS' format following parsed minute of {minute}"))
        val (fraction, input4) =
            if ((input3.first()?.let({ b -> b == 46u.toUByte() || b == 44u.toUByte() }) ?: false)) {
                val parsed = when (val tryResult = parseTemporalFraction(input3)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Hms>, Error>(tryResult.errValue()) }
                Pair(parsed.value, parsed.input)
            } else {
                Pair(null, input3)
            }
        val hms = Hms(hour = hour, minute = minute, second = second, fraction = fraction)
        return Result.Ok<Parsed<Hms>, Error>(Parsed(input = input4, value = hms))
    }

    /**
     * Parsed a unit value, i.e., an integer.
     *
     * If no digits (`[0 - 9]`) were found at the current position of the parser
     * then `None` is returned. This means, for example, that parsing a
     * duration should stop.
     *
     * Note that this is safe to call on untrusted input. It will not attempt
     * to consume more input than could possibly fit into a parsed integer.
     */
    public open fun parseUnitValue(input: List<UByte>): Result<Parsed<NoUnits?>, Error> {
        var input1 = input
        // Discovered via `Long.MAX.toString().len()`.
        val MAX_I64_DIGITS: Int = 19
        var digitCount = 0
        var n: Long = 0L
        while (digitCount <= MAX_I64_DIGITS && (input1.getOrNull(digitCount)?.let(UByte::isAsciiDigit) ?: false)) {
            val byte = input1[digitCount]
            digitCount += 1
            // This part is manually inlined from `util.parse.i64`.
            // Namely, `parse.i64` requires knowing all of the
            // digits up front. But we don't really know that here.
            // So as we parse the digits, we also accumulate them
            // into an integer. This avoids a second pass. (I guess
            // `util.parse.i64` could be better designed? Meh.)
            val digit2 =
                run {
                    val matchVal = byte.checkedSub(48u.toUByte())
                    when {
                        matchVal == null -> {
                            return Result.Err<Parsed<NoUnits?>, Error>(err("invalid digit, expected 0-9 but got {}", io.github.kotlinmania.jiff.util.escape.Byte(byte)))
                        }
                        matchVal != null && matchVal > 9 -> {
                            val digit = matchVal
                            return Result.Err<Parsed<NoUnits?>, Error>(err("invalid digit, expected 0-9 but got {}", io.github.kotlinmania.jiff.util.escape.Byte(byte)))
                        }
                        else -> {
                            val digit1 = matchVal
                            check((0..9).contains(digit1))
                            Long.from(digit1)
                        }
                    }
                }
            n = when (val tryResult = (n.checkedMul(10L)?.let({ n1 -> n1.checkedAdd(digit2) })?.let { Result.Ok(it) } ?: Result.Err(err("number '{}' too big to parse into 64-bit integer", Bytes(((input1).subList(0, digitCount))))))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<NoUnits?>, Error>(tryResult.errValue()) }
        }
        if (digitCount == 0) {
            return Result.Ok<Parsed<NoUnits?>, Error>(Parsed(value = null, input = input1))
        }
        input1 = ((input1).subList(digitCount, (input1).size))
        // OK because t.NoUnits permits all possible i64 values.
        val value = NoUnits.new(n).unwrap()
        return Result.Ok<Parsed<NoUnits?>, Error>(Parsed(value = value, input = input1))
    }

    /**
     * Parse a unit designator, e.g., `years` or `nano`.
     *
     * If no designator could be found, including if the given `input` is
     * empty, then this return an error.
     *
     * This does not attempt to handle leading or trailing whitespace.
     */
    public open fun parseUnitDesignator(input: List<UByte>): Result<Parsed<Unit>, Error> {
        val (unit, len) = find(input) ?: if (input.isEmpty()) {
    return Result.Err<Parsed<Unit>, Error>(err("expected to find unit designator suffix (e.g., 'years' or 'secs'), but found end of input"))
} else {
    return Result.Err<Parsed<Unit>, Error>(err("expected to find unit designator suffix (e.g., 'years' or 'secs'), but found input beginning with {found:?} instead", found = Bytes(((input).subList(0, input.size.min(20))))))
}
        return Result.Ok<Parsed<Unit>, Error>(Parsed(value = unit, input = ((input).subList(len, (input).size))))
    }

    /**
     * Parses an optional prefix sign from the given input.
     *
     * A prefix sign is either a `+` or a `-`. If neither are found, then
     * `None` is returned.
     */
    public open fun parsePrefixSign(input: List<UByte>): Parsed<Sign?> {
        val sign = input.first() ?: return Parsed(value = null, input = input)
        val sign1 =
            if (sign == 43u.toUByte()) {
                Sign.N(1)
            } else if (sign == 45u.toUByte()) {
                Sign.N(-1)
            } else {
                return Parsed(value = null, input = input)
            }
        return Parsed(value = sign1, input = ((input).subList(1, (input).size)))
    }

    /**
     * Parses an optional suffix sign from the given input.
     *
     * This requires, as input, the result of parsing a prefix sign since this
     * will return an error if both a prefix and a suffix sign were found.
     *
     * A suffix sign is the string `ago`. Any other string means that there is
     * no suffix sign. This will also look for mandatory whitespace and eat
     * any additional optional whitespace. i.e., This should be called
     * immediately after parsing the last unit designator/label.
     *
     * Regardless of whether a prefix or suffix sign was found, a definitive
     * sign is returned. (When there's no prefix or suffix sign, then the sign
     * returned is positive.)
     */
    public open fun parseSuffixSign(prefixSign: Sign?, input: List<UByte>): Result<Parsed<Sign>, Error> {
        var input1 = input
        if (!(input1.first()?.let(::isWhitespace) ?: false)) {
            val sign = run { val optRecv0 = prefixSign; val optDefault0 = Sign.N(1); optRecv0 ?: optDefault0 }
            return Result.Ok<Parsed<Sign>, Error>(Parsed(value = sign, input = input1))
        }
        // Eat any additional whitespace we find before looking for `ago`.
        input1 = this.parseOptionalWhitespace(((input1).subList(1, (input1).size))).input
        val (suffixSign, input2) =
            if (input1.startsWith("ago".encodeToByteArray())) {
                Pair(Sign.N(-1), ((input1).subList(3, (input1).size)))
            } else {
                Pair(null, input1)
            }
        val sign3 =
            run {
                val matchVal = Pair(prefixSign, suffixSign)
                when {
                    matchVal.first != null && matchVal.second != null -> {
                        return Result.Err<Parsed<Sign>, Error>(err("expected to find either a prefix sign (+/-) or a suffix sign (ago), but found both"))
                    }
                    matchVal.first != null && matchVal.second == null -> {
                        val sign1 = matchVal.first
                        sign1
                    }
                    matchVal.first == null && matchVal.second != null -> {
                        val sign2 = matchVal.second
                        sign2
                    }
                    else -> Sign.N(1)
                }
            }
        return Result.Ok<Parsed<Sign>, Error>(Parsed(value = sign3, input = input2))
    }

    /**
     * Parses an optional comma following a unit designator.
     *
     * If a comma is seen, then it is mandatory that it be followed by
     * whitespace.
     *
     * This also takes care to provide a custom error message if the end of
     * input is seen after a comma.
     *
     * If `input` doesn't start with a comma, then this is a no-op.
     */
    public open fun parseOptionalComma(input: List<UByte>): Result<Parsed<Unit>, Error> {
        var input1 = input
        if (!(input1.first()?.let({ b -> b == 44u.toUByte() }) ?: false)) {
            return Result.Ok<Parsed<Unit>, Error>(Parsed(value = Unit, input = input1))
        }
        input1 = ((input1).subList(1, (input1).size))
        if (input1.isEmpty()) {
            return Result.Err<Parsed<Unit>, Error>(err("expected whitespace after comma, but found end of input"))
        }
        if (!isWhitespace(input1[0])) {
            return Result.Err<Parsed<Unit>, Error>(err("expected whitespace after comma, but found {found:?}", found = io.github.kotlinmania.jiff.util.escape.Byte(input1[0])))
        }
        return Result.Ok<Parsed<Unit>, Error>(Parsed(value = Unit, input = ((input1).subList(1, (input1).size))))
    }

    /**
     * Parses zero or more bytes of ASCII whitespace.
     */
    public open fun parseOptionalWhitespace(input: List<UByte>): Parsed<Unit> {
        var input1 = input
        while ((input1.first()?.let(::isWhitespace) ?: false)) {
            input1 = ((input1).subList(1, (input1).size))
        }
        return Parsed(value = Unit, input = input1)
    }

    public companion object {
        /**
         * Creates a new parser for the "friendly" duration format.
         *
         * The parser returned uses the default configuration. (Although, at time
         * of writing, there are no available configuration options for this
         * parser.) This is identical to `SpanParser.default`, but it can be used
         * in a `const` context.
         *
         * # Example
         *
         * This example shows how to parse a `Span` directly from `[UByte]`:
         *
         * ```kotlin
         * import jiff.ToSpan
         * import jiff.fmt.friendly.SpanParser
         *
         * var PARSER: SpanParser = SpanParser.new()
         * val bytes = "1 year 3 months 15 hours 1300ms".encodeToByteArray()
         * val span = PARSER.parseSpan(bytes).getOrElse { return Result.failure(it) }
         * check(span == 1.year().months(3).hours(15).milliseconds(1300).fieldwise())
         * ```
         */
        public fun new(): SpanParser = SpanParser(private = Unit)
    }
}

/**
 * A type that represents the parsed components of `HH: MM: SS[.fraction]`.
 */
public open class Hms(
    public var hour: NoUnits,
    public var minute: NoUnits,
    public var second: NoUnits,
    public var fraction: SubsecNanosecond?,
) {
    public companion object
}

/**
 * Set the given unit to the given value on the given span.
 *
 * If the value outside the legal boundaries for the given unit, then an error
 * is returned.
 */
public fun setSpanUnitValue(unit: Unit, value: NoUnits, span: Span): Result<Span, Error> {
    var span1 = span
    if (unit <= Unit.Hour) {
        val result =
            span1.tryUnitsRanged(unit, value).withContext({
                err("failed to set value {value:?} as {unit} unit on span", unit = Unit.from(unit).singular())
            })
        // This is annoying, but because we can write out a larger
        // number of hours/minutes/seconds than what we actually
        // support, we need to be prepared to parse an unbalanced span
        // if our time units are too big here.
        span1 = when (result) { is Result.Ok<*, *> -> {
            val span2 = result.okValue()
            span2
        }; is Result.Err<*, *> -> {
            when (val tryResult = fractionalTimeToSpan(unit, value, SubsecNanosecond.N(0), span1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        } }
    } else {
        span1 = when (val tryResult = span1.tryUnitsRanged(unit, value).withContext({
            err("failed to set value {value:?} as {unit} unit on span", unit = Unit.from(unit).singular())
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
    }
    return Result.Ok<Span, Error>(span1)
}

/**
 * Returns the given parsed value, interpreted as the given unit, as a
 * `SignedDuration`.
 *
 * If the given unit is not supported for signed durations (i.e., calendar
 * units), or if converting the given value to a `SignedDuration` for the
 * given units overflows, then an error is returned.
 */
public fun durationUnitValue(unit: Unit, value: NoUnits): Result<SignedDuration, Error> {
    // let value = t.NoUnits128.rfrom(value);
    // Convert our parsed unit into a number of nanoseconds.
    //
    // Note also that overflow isn't possible here, since all of our parsed
    // values are guaranteed to fit into i64, but we accrue into an i128.
    // Of course, the final i128 might overflow a SignedDuration, but this
    // is checked once at the end of parsing when a SignedDuration is
    // materialized.
    val sdur =
        when (unit) {
            Unit.Hour -> {
                val seconds = when (val tryResult = (value.checkedMul(SECONDS_PER_HOUR)?.let { Result.Ok<SignedDuration, Error>(it) } ?: Result.Err<SignedDuration, Error>(err("converting {value} hours to seconds overflows i64")))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<SignedDuration, Error>(tryResult.errValue()) }
                SignedDuration.fromSecs(seconds.get())
            }
            Unit.Minute -> {
                val seconds1 = when (val tryResult = value.tryCheckedMul("minutes-to-seconds", SECONDS_PER_MINUTE)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<SignedDuration, Error>(tryResult.errValue()) }
                SignedDuration.fromSecs(seconds1.get())
            }
            Unit.Second -> SignedDuration.fromSecs(value.get())
            Unit.Millisecond -> SignedDuration.fromMillis(value.get())
            Unit.Microsecond -> SignedDuration.fromMicros(value.get())
            Unit.Nanosecond -> SignedDuration.fromNanos(value.get())
            else -> {
                val unsupported = unit
                return Result.Err<SignedDuration, Error>(err("parsing {unit} units into a `SignedDuration` is not supported (perhaps try parsing into a `Span` instead)", unit = unsupported.singular()))
            }
        }
    return Result.Ok<SignedDuration, Error>(sdur)
}

/**
 * Returns true if the byte is ASCII whitespace.
 */
public fun isWhitespace(byte: UByte): Boolean =
    when (byte) {
        32u.toUByte(), 9u.toUByte(), 10u.toUByte(), 13u.toUByte(), 12u.toUByte() -> true
        else -> false
    }
