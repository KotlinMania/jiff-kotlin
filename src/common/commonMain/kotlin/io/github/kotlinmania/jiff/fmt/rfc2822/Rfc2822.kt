// port-lint: source fmt/rfc2822.rs
package io.github.kotlinmania.jiff.fmt.rfc2822

import io.github.kotlinmania.jiff.civil.date.Date
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.civil.time.Time
import io.github.kotlinmania.jiff.civil.weekday.Weekday
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.fmt.Parsed
import io.github.kotlinmania.jiff.fmt.Write
import io.github.kotlinmania.jiff.fmt.util.DecimalFormatter
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.escape.Bytes
import io.github.kotlinmania.jiff.util.rangeint.Ri8
import io.github.kotlinmania.jiff.util.t.C
import io.github.kotlinmania.jiff.util.t.Day
import io.github.kotlinmania.jiff.util.t.Hour
import io.github.kotlinmania.jiff.util.t.Minute
import io.github.kotlinmania.jiff.util.t.Month
import io.github.kotlinmania.jiff.util.t.Second
import io.github.kotlinmania.jiff.util.t.Sign
import io.github.kotlinmania.jiff.util.t.SpanZoneOffset
import io.github.kotlinmania.jiff.util.t.SubsecNanosecond
import io.github.kotlinmania.jiff.util.t.Year
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.core.char.methods.isAsciiWhitespace
import io.github.kotlinmania.rustlang.core.char.methods.toAsciiLowercase
import io.github.kotlinmania.rustlang.core.mem.get
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.num.checkedSub
import io.github.kotlinmania.rustlang.core.num.saturatingAdd
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.slice.splitAt
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.core.str.splitAt

// Support for printing and parsing instants using the [RFC 2822] datetime format.
//
// RFC 2822 is most commonly found when dealing with email messages.
//
// Since RFC 2822 only supports specifying a complete instant in time, the parser
// and printer in this module only use [Zoned] and [Timestamp]. If you need
// inexact time, you can get it from [Zoned] via [Zoned.datetime].
//
// [RFC 2822]: https://datatracker.ietf.org/doc/html/rfc2822
//
// # Incomplete support
//
// The RFC 2822 support in this crate is technically incomplete. Specifically,
// it does not support parsing comments within folding whitespace. It will parse
// comments after the datetime itself (including nested comments). See [Issue
// #39][issue39] for an example. If you find a real world use case for parsing
// comments within whitespace at any point in the datetime string, please file
// an issue. That is, the main reason it isn't currently supported is because
// it didn't seem worth the implementation complexity to account for it. But if
// there are real world use cases that need it, then that would be sufficient
// justification for adding it.
//
// RFC 2822 support should otherwise be complete, including support for parsing
// obselete offsets.
//
// [issue39]: https://github.com/BurntSushi/jiff/issues/39
//
// # Warning
//
// The RFC 2822 format only supports writing a precise instant in time
// expressed via a time zone offset. It does *not* support serializing
// the time zone itself. This means that if you format a zoned datetime
// in a time zone like `America / NewYork` and then deserialize it, the
// zoned datetime you get back will be a "fixed offset" zoned datetime.
// This in turn means it will not perform daylight saving time safe
// arithmetic.
//
// Basically, you should use the RFC 2822 format if it's required (for
// example, when dealing with email). But you should not choose it as a
// general interchange format for new applications.

public typealias ParsedOffsetHours = Ri8

public typealias ParsedOffsetMinutes = Ri8

/**
 * The default date time parser that we use throughout Jiff.
 */
public var DEFAULT_DATETIME_PARSER: DateTimeParser = DateTimeParser.new()

/**
 * The default date time printer that we use throughout Jiff.
 */
public var DEFAULT_DATETIME_PRINTER: DateTimePrinter = DateTimePrinter.new()

/**
 * Convert a [Zoned] to an [RFC 2822] datetime string.
 *
 * This is a convenience function for using [DateTimePrinter]. In
 * particular, this always creates and allocates a new `String`. For writing
 * to an existing string, or converting a [Timestamp] to an RFC 2822
 * datetime string, you'll need to use `DateTimePrinter`.
 *
 * [RFC 2822]: https://datatracker.ietf.org/doc/html/rfc2822
 *
 * # Warning
 *
 * The RFC 2822 format only supports writing a precise instant in time
 * expressed via a time zone offset. It does *not* support serializing
 * the time zone itself. This means that if you format a zoned datetime
 * in a time zone like `America / NewYork` and then deserialize it, the
 * zoned datetime you get back will be a "fixed offset" zoned datetime.
 * This in turn means it will not perform daylight saving time safe
 * arithmetic.
 *
 * Basically, you should use the RFC 2822 format if it's required (for
 * example, when dealing with email). But you should not choose it as a
 * general interchange format for new applications.
 *
 * # Errors
 *
 * This returns an error if the year corresponding to this timestamp cannot be
 * represented in the RFC 2822 format. For example, a negative year.
 *
 * # Example
 *
 * This example shows how to convert a zoned datetime to the RFC 2822 format:
 *
 * ```kotlin
 * import jiff.civil.date
 * import jiff.fmt.rfc2822
 *
 * val zdt = date(2024, 6, 15).at(7, 0, 0, 0).inTz("Australia/Tasmania").getOrElse { return Result.failure(it) }
 * check(rfc2822.toString(zdt).getOrElse { return Result.failure(it) } == "Sat, 15 Jun 2024 07:00:00 +1000")
 * ```
 */
public fun toString(zdt: Zoned): Result<String, Error> {
    val buf = ""
    when (val tryResult = DEFAULT_DATETIME_PRINTER.printZoned(zdt, buf)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<String, Error>(tryResult.errValue()) }
    return Result.Ok<String, Error>(buf)
}

/**
 * Parse an [RFC 2822] datetime string into a [Zoned].
 *
 * This is a convenience function for using [DateTimeParser]. In particular,
 * this takes a `String` while the `DateTimeParser` accepts a `[UByte]`.
 * Moreover, if any configuration options are added to RFC 2822 parsing (none
 * currently exist at time of writing), then it will be necessary to use a
 * `DateTimeParser` to toggle them. Additionally, a `DateTimeParser` is needed
 * for parsing into a [Timestamp].
 *
 * [RFC 2822]: https://datatracker.ietf.org/doc/html/rfc2822
 *
 * # Warning
 *
 * The RFC 2822 format only supports writing a precise instant in time
 * expressed via a time zone offset. It does *not* support serializing
 * the time zone itself. This means that if you format a zoned datetime
 * in a time zone like `America / NewYork` and then deserialize it, the
 * zoned datetime you get back will be a "fixed offset" zoned datetime.
 * This in turn means it will not perform daylight saving time safe
 * arithmetic.
 *
 * Basically, you should use the RFC 2822 format if it's required (for
 * example, when dealing with email). But you should not choose it as a
 * general interchange format for new applications.
 *
 * # Errors
 *
 * This returns an error if the datetime string given is invalid or if it
 * is valid but doesn't fit in the datetime range supported by Jiff. For
 * example, RFC 2822 supports offsets up to 99 hours and 59 minutes,
 * but Jiff's maximum offset is 25 hours, 59 minutes and 59 seconds.
 *
 * # Example
 *
 * This example shows how serializing a zoned datetime to RFC 2822 format
 * and then deserializing will drop information:
 *
 * ```kotlin
 * import jiff.civil.date
 * import jiff.fmt.rfc2822
 *
 * val zdt = date(2024, 7, 13).at(15, 9, 59, 789000000).inTz("America/NewYork").getOrElse { return Result.failure(it) }
 * // The default format (i.e., Temporal) guarantees lossless
 * // serialization.
 * check(zdt.toString() == "2024-07-13T15:09:59.789-04:00[America/NewYork]")
 * val rfc2822 = rfc2822.toString(zdt).getOrElse { return Result.failure(it) }
 * // Notice that the time zone name and fractional seconds have been dropped!
 * check(rfc2822 == "Sat, 13 Jul 2024 15:09:59 -0400")
 * // And of course, if we parse it back, all that info is still lost.
 * // Which means this `zdt` cannot do DST safe arithmetic!
 * val zdt1 = rfc2822.parse(rfc2822).getOrElse { return Result.failure(it) }
 * check(zdt1.toString() == "2024-07-13T15:09:59-04:00[-04:00]")
 * ```
 */
public fun parse(string: String): Result<Zoned, Error> = DEFAULT_DATETIME_PARSER.parseZoned(string)

/**
 * A parser for [RFC 2822] datetimes.
 *
 * [RFC 2822]: https://datatracker.ietf.org/doc/html/rfc2822
 *
 * # Warning
 *
 * The RFC 2822 format only supports writing a precise instant in time
 * expressed via a time zone offset. It does *not* support serializing
 * the time zone itself. This means that if you format a zoned datetime
 * in a time zone like `America / NewYork` and then deserialize it, the
 * zoned datetime you get back will be a "fixed offset" zoned datetime.
 * This in turn means it will not perform daylight saving time safe
 * arithmetic.
 *
 * Basically, you should use the RFC 2822 format if it's required (for
 * example, when dealing with email). But you should not choose it as a
 * general interchange format for new applications.
 *
 * # Example
 *
 * This example shows how serializing a zoned datetime to RFC 2822 format
 * and then deserializing will drop information:
 *
 * ```kotlin
 * import jiff.civil.date
 * import jiff.fmt.rfc2822
 *
 * val zdt = date(2024, 7, 13).at(15, 9, 59, 789000000).inTz("America/NewYork").getOrElse { return Result.failure(it) }
 * // The default format (i.e., Temporal) guarantees lossless
 * // serialization.
 * check(zdt.toString() == "2024-07-13T15:09:59.789-04:00[America/NewYork]")
 * val rfc2822 = rfc2822.toString(zdt).getOrElse { return Result.failure(it) }
 * // Notice that the time zone name and fractional seconds have been dropped!
 * check(rfc2822 == "Sat, 13 Jul 2024 15:09:59 -0400")
 * // And of course, if we parse it back, all that info is still lost.
 * // Which means this `zdt` cannot do DST safe arithmetic!
 * val zdt1 = rfc2822.parse(rfc2822).getOrElse { return Result.failure(it) }
 * check(zdt1.toString() == "2024-07-13T15:09:59-04:00[-04:00]")
 * ```
 */
public open class DateTimeParser(
    public var relaxedWeekday: Boolean,
) {
    /**
     * When enabled, parsing will permit the weekday to be inconsistent with
     * the date. When enabled, the weekday is still parsed and can result in
     * an error if it isn't _a_ valid weekday. Only the error checking for
     * whether it is _the_ correct weekday for the parsed date is disabled.
     *
     * This is sometimes useful for interaction with systems that don't do
     * strict error checking.
     *
     * This is disabled by default. And note that RFC 2822 compliance requires
     * that the weekday is consistent with the date.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     * import jiff.fmt.rfc2822
     *
     * // But we can relax the error checking:
     * var P: rfc2822.DateTimeParser = rfc2822.DateTimeParser.new().relaxedWeekday(true)
     * val string = "Sun, 13 Jul 2024 15:09:59 -0400"
     * // The above normally results in an error, since 2024-07-13 is a
     * // Saturday:
     * check(rfc2822.parse(string).isErr())
     * check(P.parseZoned(string).getOrElse { return Result.failure(it) } == date(2024, 7, 13).at(15, 9, 59, 0).inTz("America/NewYork").getOrElse { return Result.failure(it) })
     * // But note that something that isn't recognized as a valid weekday
     * // will still result in an error:
     * check(P.parseZoned("Wat, 13 Jul 2024 15:09:59 -0400").isErr())
     * ```
     */
    public open fun relaxedWeekday(yes: Boolean): DateTimeParser = this.copy(relaxedWeekday = yes)

    /**
     * Parse a datetime string into a [Zoned] value.
     *
     * Note that RFC 2822 does not support time zone annotations. The zoned
     * datetime returned will therefore always have a fixed offset time zone.
     *
     * # Warning
     *
     * The RFC 2822 format only supports writing a precise instant in time
     * expressed via a time zone offset. It does *not* support serializing
     * the time zone itself. This means that if you format a zoned datetime
     * in a time zone like `America / NewYork` and then deserialize it, the
     * zoned datetime you get back will be a "fixed offset" zoned datetime.
     * This in turn means it will not perform daylight saving time safe
     * arithmetic.
     *
     * Basically, you should use the RFC 2822 format if it's required (for
     * example, when dealing with email). But you should not choose it as a
     * general interchange format for new applications.
     *
     * # Errors
     *
     * This returns an error if the datetime string given is invalid or if it
     * is valid but doesn't fit in the datetime range supported by Jiff. For
     * example, RFC 2822 supports offsets up to 99 hours and 59 minutes,
     * but Jiff's maximum offset is 25 hours, 59 minutes and 59 seconds.
     *
     * # Example
     *
     * This shows a basic example of parsing a `Timestamp` from an RFC 2822
     * datetime string.
     *
     * ```kotlin
     * import jiff.fmt.rfc2822.DateTimeParser
     *
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * val zdt = PARSER.parseZoned("Thu, 29 Feb 2024 05:34 -0500").getOrElse { return Result.failure(it) }
     * check(zdt.toString() == "2024-02-29T05:34:00-05:00[-05:00]")
     * ```
     */
    public open fun parseZoned(input: List<UByte>): Result<Zoned, Error> {
        val input1 = input
        val zdt = when (val tryResult = when (val tryResult = this.parseZonedInternal(input1).context("failed to parse RFC 2822 datetime into Jiff zoned datetime")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Zoned, Error>(tryResult.errValue()) }.intoFull()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        return Result.Ok<Zoned, Error>(zdt)
    }

    /**
     * Parse an RFC 2822 datetime string into a [Timestamp].
     *
     * # Errors
     *
     * This returns an error if the datetime string given is invalid or if it
     * is valid but doesn't fit in the datetime range supported by Jiff. For
     * example, RFC 2822 supports offsets up to 99 hours and 59 minutes,
     * but Jiff's maximum offset is 25 hours, 59 minutes and 59 seconds.
     *
     * # Example
     *
     * This shows a basic example of parsing a `Timestamp` from an RFC 2822
     * datetime string.
     *
     * ```kotlin
     * import jiff.fmt.rfc2822.DateTimeParser
     *
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * val timestamp = PARSER.parseTimestamp("Thu, 29 Feb 2024 05:34 -0500").getOrElse { return Result.failure(it) }
     * check(timestamp.toString() == "2024-02-29T10:34:00Z")
     * ```
     */
    public open fun parseTimestamp(input: List<UByte>): Result<Timestamp, Error> {
        val input1 = input
        val ts = when (val tryResult = when (val tryResult = this.parseTimestampInternal(input1).context("failed to parse RFC 2822 datetime into Jiff timestamp")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }.intoFull()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
        return Result.Ok<Timestamp, Error>(ts)
    }

    /**
     * Parses an RFC 2822 datetime as a zoned datetime.
     *
     * Note that this doesn't check that the input has been completely
     * consumed.
     */
    public open fun parseZonedInternal(input: List<UByte>): Result<Parsed<Zoned>, Error> {
        val structVal = when (val tryResult = this.parseDatetimeOffset(input)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Zoned>, Error>(tryResult.errValue()) }
        val dt = structVal.value.first
        val offset = structVal.value.second
        val input1 = structVal.input
        val ts = when (val tryResult = offset.toTimestamp(dt).context("RFC 2822 datetime out of Jiff's range")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Zoned>, Error>(tryResult.errValue()) }
        val zdt = ts.toZoned(TimeZone.fixed(offset))
        return Result.Ok<Parsed<Zoned>, Error>(Parsed(value = zdt, input = input1))
    }

    /**
     * Parses an RFC 2822 datetime as a timestamp.
     *
     * Note that this doesn't check that the input has been completely
     * consumed.
     */
    public open fun parseTimestampInternal(input: List<UByte>): Result<Parsed<Timestamp>, Error> {
        val structVal = when (val tryResult = this.parseDatetimeOffset(input)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Timestamp>, Error>(tryResult.errValue()) }
        val dt = structVal.value.first
        val offset = structVal.value.second
        val input1 = structVal.input
        val ts = when (val tryResult = offset.toTimestamp(dt).context("RFC 2822 datetime out of Jiff's range")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Timestamp>, Error>(tryResult.errValue()) }
        return Result.Ok<Parsed<Timestamp>, Error>(Parsed(value = ts, input = input1))
    }

    /**
     * Parse the entirety of the given input into RFC 2822 components: a civil
     * datetime and its offset.
     *
     * This also consumes any trailing (superfluous) whitespace.
     */
    public open fun parseDatetimeOffset(input: List<UByte>): Result<Parsed<Pair<DateTime, Offset>>, Error> {
        val input1 = input
        val structVal = when (val tryResult = this.parseDatetime(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Pair<DateTime, Offset>>, Error>(tryResult.errValue()) }
        val dt = structVal.value
        val input2 = structVal.input
        val structVal1 = when (val tryResult = this.parseOffset(input2)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Pair<DateTime, Offset>>, Error>(tryResult.errValue()) }
        val offset = structVal1.value
        val input3 = structVal1.input
        val structVal2 = this.skipWhitespace(input3)
        val input4 = structVal2.input
        val input5 =
            if (input4.isEmpty()) {
                input4
            } else {
                when (val tryResult = this.skipComment(input4)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Pair<DateTime, Offset>>, Error>(tryResult.errValue()) }.input
            }
        return Result.Ok<Parsed<Pair<DateTime, Offset>>, Error>(Parsed(value = Pair(dt, offset), input = input5))
    }

    /**
     * Parses a civil datetime from an RFC 2822 string. The input may have
     * leading whitespace.
     *
     * This also parses and trailing whitespace, including requiring at least
     * one whitespace character.
     *
     * This basically parses everything except for the zone.
     */
    public open fun parseDatetime(input: List<UByte>): Result<Parsed<DateTime>, Error> {
        if (input.isEmpty()) {
            return Result.Err<Parsed<DateTime>, Error>(err("expected RFC 2822 datetime, but got empty string"))
        }
        val structVal = this.skipWhitespace(input)
        val input1 = structVal.input
        if (input1.isEmpty()) {
            return Result.Err<Parsed<DateTime>, Error>(err("expected RFC 2822 datetime, but got empty string after trimming whitespace"))
        }
        val structVal1 = when (val tryResult = this.parseWeekday(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<DateTime>, Error>(tryResult.errValue()) }
        val wd = structVal1.value
        val input2 = structVal1.input
        val structVal2 = when (val tryResult = this.parseDay(input2)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<DateTime>, Error>(tryResult.errValue()) }
        val day = structVal2.value
        val input3 = structVal2.input
        val structVal3 = when (val tryResult = this.parseMonth(input3)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<DateTime>, Error>(tryResult.errValue()) }
        val month = structVal3.value
        val input4 = structVal3.input
        val structVal4 = when (val tryResult = this.parseYear(input4)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<DateTime>, Error>(tryResult.errValue()) }
        val year = structVal4.value
        val input5 = structVal4.input
        val structVal5 = when (val tryResult = this.parseHour(input5)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<DateTime>, Error>(tryResult.errValue()) }
        val hour = structVal5.value
        val input6 = structVal5.input
        val structVal6 = when (val tryResult = this.parseTimeSeparator(input6)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<DateTime>, Error>(tryResult.errValue()) }
        val input7 = structVal6.input
        val structVal7 = when (val tryResult = this.parseMinute(input7)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<DateTime>, Error>(tryResult.errValue()) }
        val minute = structVal7.value
        val input8 = structVal7.input
        val (second1, input11) =
            if (!input8.startsWith(":".encodeToByteArray())) {
                Pair(Second.N(0), input8)
            } else {
                val structVal8 = when (val tryResult = this.parseTimeSeparator(input8)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<DateTime>, Error>(tryResult.errValue()) }
                val input9 = structVal8.input
                val structVal9 = when (val tryResult = this.parseSecond(input9)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<DateTime>, Error>(tryResult.errValue()) }
                val second = structVal9.value
                val input10 = structVal9.input
                Pair(second, input10)
            }
        val structVal10 = when (val tryResult = this.parseWhitespace(input11).withContext({ err("expected whitespace after parsing time") })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<DateTime>, Error>(tryResult.errValue()) }
        val input12 = structVal10.input
        val date = when (val tryResult = Date.newRanged(year, month, day).context("invalid date")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<DateTime>, Error>(tryResult.errValue()) }
        val time = Time.newRanged(hour, minute, second1, SubsecNanosecond.N(0))
        val dt = DateTime.fromParts(date, time)
        if (wd != null) {
            val wd1 = wd
            if (!this.relaxedWeekday && wd1 != dt.weekday()) {
                return Result.Err<Parsed<DateTime>, Error>(err("found parsed weekday of {parsed}, but parsed datetime of {dt} has weekday {has}", parsed = weekdayAbbrev(wd1), has = weekdayAbbrev(dt.weekday())))
            }
        }
        return Result.Ok<Parsed<DateTime>, Error>(Parsed(value = dt, input = input12))
    }

    /**
     * Parses an optional weekday at the beginning of an RFC 2822 datetime.
     *
     * This expects that any optional whitespace preceding the start of an
     * optional day has been stripped and that the input has at least one
     * byte.
     *
     * When the first byte of the given input is a digit (or is empty), then
     * this returns `None`, as it implies a day is not present. But if it
     * isn't a digit, then we assume that it must be a weekday and return an
     * error based on that assumption if we couldn't recognize a weekday.
     *
     * If a weekday is parsed, then this also skips any trailing whitespace
     * (and requires at least one whitespace character).
     */
    public open fun parseWeekday(input: List<UByte>): Result<Parsed<Weekday?>, Error> {
        // An empty input is invalid, but we let that case be
        // handled by the caller. Otherwise, we know there MUST
        // be a present day if the first character isn't an ASCII
        // digit.
        if (when (input[0]) {
            in 48u.toUByte()..57u.toUByte() -> true
            else -> false
        }) {
            return Result.Ok<Parsed<Weekday?>, Error>(Parsed(value = null, input = input))
        }
        if (input.size < 4) {
            return Result.Err<Parsed<Weekday?>, Error>(err("expected day at beginning of RFC 2822 datetime since first non-whitespace byte, {first:?}, is not a digit, but given string is too short (length is {length})", first = io.github.kotlinmania.jiff.util.escape.Byte(input[0]), length = input.size))
        }
        val b1 = input[0].toAsciiLowercase()
        val b2 = input[1].toAsciiLowercase()
        val b3 = input[2].toAsciiLowercase()
        val wd =
            when (listOf(b1, b2, b3)) {
                "sun".encodeToByteArray() -> Weekday.Sunday
                "mon".encodeToByteArray() -> Weekday.Monday
                "tue".encodeToByteArray() -> Weekday.Tuesday
                "wed".encodeToByteArray() -> Weekday.Wednesday
                "thu".encodeToByteArray() -> Weekday.Thursday
                "fri".encodeToByteArray() -> Weekday.Friday
                "sat".encodeToByteArray() -> Weekday.Saturday
                else -> {
                    return Result.Err<Parsed<Weekday?>, Error>(err("expected day at beginning of RFC 2822 datetime since first non-whitespace byte, {first:?}, is not a digit, but did not recognize {got:?} as a valid weekday abbreviation", first = io.github.kotlinmania.jiff.util.escape.Byte(input[0]), got = Bytes(((input).subList(0, 3)))))
                }
            }
        if (input[3] != 44u.toUByte()) {
            return Result.Err<Parsed<Weekday?>, Error>(err("expected day at beginning of RFC 2822 datetime since first non-whitespace byte, {first:?}, is not a digit, but found {got:?} after parsed weekday {wd:?} and expected a comma", first = io.github.kotlinmania.jiff.util.escape.Byte(input[0]), got = io.github.kotlinmania.jiff.util.escape.Byte(input[3]), wd = Bytes(((input).subList(0, 3)))))
        }
        val structVal = when (val tryResult = this.parseWhitespace(((input).subList(4, (input).size))).withContext({
            err("expected whitespace after parsing {got:?}", got = Bytes(((input).subList(0, 4))))
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Weekday?>, Error>(tryResult.errValue()) }
        val input1 = structVal.input
        return Result.Ok<Parsed<Weekday?>, Error>(Parsed(value = wd, input = input1))
    }

    /**
     * Parses a 1 or 2 digit day.
     *
     * This assumes the input starts with what must be an ASCII digit (or it
     * may be empty).
     *
     * This also parses at least one mandatory whitespace character after the
     * day.
     */
    public open fun parseDay(input: List<UByte>): Result<Parsed<Day>, Error> {
        if (input.isEmpty()) {
            return Result.Err<Parsed<Day>, Error>(err("expected day, but found end of input"))
        }
        var digits = 1
        if (input.size >= 2 &&
            when (input[1]) {
                in 48u.toUByte()..57u.toUByte() -> true
                else -> false
            }) {
            digits = 2
        }
        val (day, input1) = input.splitAt(digits)
        val day1 =
            when (val tryResult = i64(day).withContext({
                err("failed to parse {day:?} as day", day = Bytes(day))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Day>, Error>(tryResult.errValue()) }
        val day2 = when (val tryResult = Day.tryNew("day", day1).context("day is not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Day>, Error>(tryResult.errValue()) }
        val structVal = when (val tryResult = this.parseWhitespace(input1).withContext({
            err("expected whitespace after parsing day {day}")
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Day>, Error>(tryResult.errValue()) }
        val input2 = structVal.input
        return Result.Ok<Parsed<Day>, Error>(Parsed(value = day2, input = input2))
    }

    /**
     * Parses an abbreviated month name.
     *
     * This assumes the input starts with what must be the beginning of a
     * month name (or the input may be empty).
     *
     * This also parses at least one mandatory whitespace character after the
     * month name.
     */
    public open fun parseMonth(input: List<UByte>): Result<Parsed<Month>, Error> {
        if (input.isEmpty()) {
            return Result.Err<Parsed<Month>, Error>(err("expected abbreviated month name, but found end of input"))
        }
        if (input.size < 3) {
            return Result.Err<Parsed<Month>, Error>(err("expected abbreviated month name, but remaining input is too short (remaining bytes is {length})", length = input.size))
        }
        val b1 = input[0].toAsciiLowercase()
        val b2 = input[1].toAsciiLowercase()
        val b3 = input[2].toAsciiLowercase()
        val month =
            when (listOf(b1, b2, b3)) {
                "jan".encodeToByteArray() -> 1
                "feb".encodeToByteArray() -> 2
                "mar".encodeToByteArray() -> 3
                "apr".encodeToByteArray() -> 4
                "may".encodeToByteArray() -> 5
                "jun".encodeToByteArray() -> 6
                "jul".encodeToByteArray() -> 7
                "aug".encodeToByteArray() -> 8
                "sep".encodeToByteArray() -> 9
                "oct".encodeToByteArray() -> 10
                "nov".encodeToByteArray() -> 11
                "dec".encodeToByteArray() -> 12
                else -> {
                    return Result.Err<Parsed<Month>, Error>(err("expected abbreviated month name, but did not recognize {got:?} as a valid month", got = Bytes(((input).subList(0, 3)))))
                }
            }
        // OK because we just assigned a numeric value ourselves
        // above, and all values are valid months.
        val month1 = Month.new(month).unwrap()
        val structVal = when (val tryResult = this.parseWhitespace(((input).subList(3, (input).size))).withContext({
            err("expected whitespace after parsing month name")
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Month>, Error>(tryResult.errValue()) }
        val input1 = structVal.input
        return Result.Ok<Parsed<Month>, Error>(Parsed(value = month1, input = input1))
    }

    /**
     * Parses a 2, 3 or 4 digit year.
     *
     * This assumes the input starts with what must be an ASCII digit (or it
     * may be empty).
     *
     * This also parses at least one mandatory whitespace character after the
     * day.
     *
     * The 2 or 3 digit years are "obsolete," which we support by following
     * the rules in RFC 2822:
     *
     * > Where a two or three digit year occurs in a date, the year is to be
     * > interpreted as follows: If a two digit year is encountered whose
     * > value is between 00 and 49, the year is interpreted by adding 2000,
     * > ending up with a value between 2000 and 2049. If a two digit year is
     * > encountered with a value between 50 and 99, or any three digit year
     * > is encountered, the year is interpreted by adding 1900.
     */
    public open fun parseYear(input: List<UByte>): Result<Parsed<Year>, Error> {
        var digits = 0
        while (digits <= 3 && !((input).subList(digits, (input).size)).isEmpty() &&
            when (input[digits]) {
                in 48u.toUByte()..57u.toUByte() -> true
                else -> false
            }) {
            digits += 1
        }
        if (digits <= 1) {
            return Result.Err<Parsed<Year>, Error>(err("expected at least two ASCII digits for parsing a year, but only found {digits}"))
        }
        val (year, input1) = input.splitAt(digits)
        val year1 =
            when (val tryResult = i64(year).withContext({
                err("failed to parse {year:?} as year (a two, three or four digit integer)", year = Bytes(year))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Year>, Error>(tryResult.errValue()) }
        val year2 =
            when {
                digits == 2 && year1 <= 49 -> year1 + 2000
                digits == 2 || digits == 3 -> year1 + 1900
                digits == 4 -> year1
                else -> error("digits=$digits must be 2, 3 or 4")
            }
        val year3 = when (val tryResult = Year.tryNew("year", year2).context("year is not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Year>, Error>(tryResult.errValue()) }
        val structVal = when (val tryResult = this.parseWhitespace(input1).withContext({ err("expected whitespace after parsing year") })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Year>, Error>(tryResult.errValue()) }
        val input2 = structVal.input
        return Result.Ok<Parsed<Year>, Error>(Parsed(value = year3, input = input2))
    }

    /**
     * Parses a 2-digit hour. This assumes the input begins with what should
     * be an ASCII digit. (i.e., It doesn't trim leading whitespace.)
     *
     * This parses a mandatory trailing `:`, advancing the input to
     * immediately after it.
     */
    public open fun parseHour(input: List<UByte>): Result<Parsed<Hour>, Error> {
        val (hour, input1) =
            when (val tryResult = split(input, 2).okOrElse({
                err("expected two digit hour, but found end of input")
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Hour>, Error>(tryResult.errValue()) }
        val hour1 =
            when (val tryResult = i64(hour).withContext({
                err("failed to parse {hour:?} as hour (a two digit integer)", hour = Bytes(hour))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Hour>, Error>(tryResult.errValue()) }
        val hour2 = when (val tryResult = Hour.tryNew("hour", hour1).context("hour is not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Hour>, Error>(tryResult.errValue()) }
        return Result.Ok<Parsed<Hour>, Error>(Parsed(value = hour2, input = input1))
    }

    /**
     * Parses a 2-digit minute. This assumes the input begins with what should
     * be an ASCII digit. (i.e., It doesn't trim leading whitespace.)
     */
    public open fun parseMinute(input: List<UByte>): Result<Parsed<Minute>, Error> {
        val (minute, input1) =
            when (val tryResult = split(input, 2).okOrElse({
                err("expected two digit minute, but found end of input")
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Minute>, Error>(tryResult.errValue()) }
        val minute1 =
            when (val tryResult = i64(minute).withContext({
                err("failed to parse {minute:?} as minute (a two digit integer)", minute = Bytes(minute))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Minute>, Error>(tryResult.errValue()) }
        val minute2 = when (val tryResult = Minute.tryNew("minute", minute1).context("minute is not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Minute>, Error>(tryResult.errValue()) }
        return Result.Ok<Parsed<Minute>, Error>(Parsed(value = minute2, input = input1))
    }

    /**
     * Parses a 2-digit second. This assumes the input begins with what should
     * be an ASCII digit. (i.e., It doesn't trim leading whitespace.)
     */
    public open fun parseSecond(input: List<UByte>): Result<Parsed<Second>, Error> {
        val (second, input1) =
            when (val tryResult = split(input, 2).okOrElse({
                err("expected two digit second, but found end of input")
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Second>, Error>(tryResult.errValue()) }
        var second1 =
            when (val tryResult = i64(second).withContext({
                err("failed to parse {second:?} as second (a two digit integer)", second = Bytes(second))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Second>, Error>(tryResult.errValue()) }
        if (second1 == 60) {
            second1 = 59
        }
        val second2 = when (val tryResult = Second.tryNew("second", second1).context("second is not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Second>, Error>(tryResult.errValue()) }
        return Result.Ok<Parsed<Second>, Error>(Parsed(value = second2, input = input1))
    }

    /**
     * Parses a time zone offset (including obsolete offsets like EDT).
     *
     * This assumes the offset must begin at the beginning of `input`. That
     * is, any leading whitespace should already have been trimmed.
     */
    public open fun parseOffset(input: List<UByte>): Result<Parsed<Offset>, Error> {
        val sign = when (val tryResult = (input.getOrNull(0)?.let { Result.Ok<Any, Error>(it) } ?: Result.Err<Any, Error>(err("expected sign for time zone offset, (or a legacy time zone name abbreviation), but found end of input")))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Offset>, Error>(tryResult.errValue()) }
        val sign1 =
            if (sign == 43u.toUByte()) {
                Sign.N(1)
            } else if (sign == 45u.toUByte()) {
                Sign.N(-1)
            } else {
                return this.parseOffsetObsolete(input)
            }
        val input1 = ((input).subList(1, (input).size))
        val (hhmm, input2) =
            when (val tryResult = split(input1, 4).okOrElse({
                err("expected at least 4 digits for time zone offset after sign, but found only {len} bytes remaining", len = input1.len())
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Offset>, Error>(tryResult.errValue()) }
        val hh =
            when (val tryResult = i64(hhmm[0 until 2]).withContext({
                err("failed to parse hours from time zone offset {hhmm}", hhmm = Bytes(hhmm))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Offset>, Error>(tryResult.errValue()) }
        val hh1 = when (val tryResult = Ri8.tryNew("zone-offset-hours", hh).context("time zone offset hours are not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Offset>, Error>(tryResult.errValue()) }
        val hh2 = SpanZoneOffset.rfrom(hh1)
        val mm =
            when (val tryResult = i64(hhmm[2 until 4]).withContext({
                err("failed to parse minutes from time zone offset {hhmm}", hhmm = Bytes(hhmm))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Offset>, Error>(tryResult.errValue()) }
        val mm1 = when (val tryResult = Ri8.tryNew("zone-offset-minutes", mm).context("time zone offset minutes are not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Offset>, Error>(tryResult.errValue()) }
        val mm2 = SpanZoneOffset.rfrom(mm1)
        val seconds = hh2 * C(3600) + mm2 * C(60)
        val offset = Offset.fromSecondsRanged(seconds * sign1)
        return Result.Ok<Parsed<Offset>, Error>(Parsed(value = offset, input = input2))
    }

    /**
     * Parses an obsolete time zone offset.
     */
    public open fun parseOffsetObsolete(input: List<UByte>): Result<Parsed<Offset>, Error> {
        val letters = MutableList(5) { 0 }
        var len = 0
        while (len <= 4 && !((input).subList(len, (input).size)).isEmpty() && !isWhitespace(input[len])) {
            letters[len] = input[len].toAsciiLowercase()
            len += 1
        }
        if (len == 0) {
            return Result.Err<Parsed<Offset>, Error>(err("expected obsolete RFC 2822 time zone abbreviation, but found no remaining non-whitespace characters after time"))
        }
        val offset =
            when (val matchVal = letters[0 until len]) {
                "ut".encodeToByteArray(), "gmt".encodeToByteArray(), "z".encodeToByteArray() -> Offset.UTC
                "est".encodeToByteArray() -> Offset.constant((-5).toByte())
                "edt".encodeToByteArray() -> Offset.constant((-4).toByte())
                "cst".encodeToByteArray() -> Offset.constant((-6).toByte())
                "cdt".encodeToByteArray() -> Offset.constant((-5).toByte())
                "mst".encodeToByteArray() -> Offset.constant((-7).toByte())
                "mdt".encodeToByteArray() -> Offset.constant((-6).toByte())
                "pst".encodeToByteArray() -> Offset.constant((-8).toByte())
                "pdt".encodeToByteArray() -> Offset.constant((-7).toByte())
                else -> {
                    val name = matchVal
                    if (name.len() == 1 &&
                        when (name[0]) {
                            in 97u.toUByte()..105u.toUByte(), in 107u.toUByte()..122u.toUByte() -> true
                            else -> false
                        }) {
                        // Section 4.3 indicates these as military time:
                        //
                        // > The 1 character military time zones were defined in
                        // > a non-standard way in [RFC822] and are therefore
                        // > unpredictable in their meaning. The original
                        // > definitions of the military zones "A" through "I" are
                        // > equivalent to "+0100" through "+0900" respectively;
                        // > "K", "L", and "M" are equivalent to "+1000", "+1100",
                        // > and "+1200" respectively; "N" through "Y" are
                        // > equivalent to "-0100" through "-1200" respectively;
                        // > and "Z" is equivalent to "+0000". However, because of
                        // > the error in [RFC822], they SHOULD all be considered
                        // > equivalent to "-0000" unless there is out-of-band
                        // > information confirming their meaning.
                        //
                        // So just treat them as UTC.
                        Offset.UTC
                    } else if (name.len() >= 3 &&
                        name.iter().all({ b -> when (b) {
                            in 97u.toUByte()..122u.toUByte() -> true
                            else -> false
                        } })) {
                        // Section 4.3 also says that anything that _looks_ like a
                        // zone name should just be -0000 too:
                        //
                        // > Other multi-character (usually between 3 and 5)
                        // > alphabetic time zones have been used in Internet
                        // > messages. Any such time zone whose meaning is not
                        // > known SHOULD be considered equivalent to "-0000"
                        // > unless there is out-of-band information confirming
                        // > their meaning.
                        Offset.UTC
                    } else {
                        // But anything else we throw our hands up I guess.
                        return Result.Err<Parsed<Offset>, Error>(err("expected obsolete RFC 2822 time zone abbreviation, but found {found:?}", found = Bytes(((input).subList(0, len)))))
                    }
                }
            }
        return Result.Ok<Parsed<Offset>, Error>(Parsed(value = offset, input = ((input).subList(len, (input).size))))
    }

    /**
     * Parses a time separator. This returns an error if one couldn't be
     * found.
     */
    public open fun parseTimeSeparator(input: List<UByte>): Result<Parsed<Unit>, Error> {
        if (input.isEmpty()) {
            return Result.Err<Parsed<Unit>, Error>(err("expected time separator of ':', but found end of input"))
        }
        if (input[0] != 58u.toUByte()) {
            return Result.Err<Parsed<Unit>, Error>(err("expected time separator of ':', but found {got}", got = io.github.kotlinmania.jiff.util.escape.Byte(input[0])))
        }
        return Result.Ok<Parsed<Unit>, Error>(Parsed(value = Unit, input = ((input).subList(1, (input).size))))
    }

    /**
     * Parses at least one whitespace character. If no whitespace was found,
     * then this returns an error.
     */
    public open fun parseWhitespace(input: List<UByte>): Result<Parsed<Unit>, Error> {
        val oldlen = input.size
        val parsed = this.skipWhitespace(input)
        val newlen = parsed.input.len()
        if (oldlen == newlen) {
            return Result.Err<Parsed<Unit>, Error>(err("expected at least one whitespace character (space or tab), but found none"))
        }
        return Result.Ok<Parsed<Unit>, Error>(parsed)
    }

    /**
     * Skips over any ASCII whitespace at the beginning of `input`.
     *
     * This returns the input unchanged if it does not begin with whitespace.
     */
    public open fun skipWhitespace(input: List<UByte>): Parsed<Unit> {
        var input1 = input
        while ((input1.first()?.let({ b -> isWhitespace(b) }) ?: false)) {
            input1 = ((input1).subList(1, (input1).size))
        }
        return Parsed(value = Unit, input = input1)
    }

    /**
     * This attempts to parse and skip any trailing "comment" in an RFC 2822
     * datetime.
     *
     * This is a bit more relaxed than what RFC 2822 specifies. We basically
     * just try to balance parenthesis and skip over escapes.
     *
     * This assumes that if a comment exists, its opening parenthesis is at
     * the beginning of `input`. That is, any leading whitespace has been
     * stripped.
     */
    public open fun skipComment(input: List<UByte>): Result<Parsed<Unit>, Error> {
        var input1 = input
        if (!input1.startsWith("(".encodeToByteArray())) {
            return Result.Ok<Parsed<Unit>, Error>(Parsed(value = Unit, input = input1))
        }
        input1 = ((input1).subList(1, (input1).size))
        var depth: UByte = 1u.toUByte()
        var escape = false
        for (byte in input1.iter().copied()) {
            input1 = ((input1).subList(1, (input1).size))
            if (escape) {
                escape = false
            } else if (byte == 92u.toUByte()) {
                escape = true
            } else if (byte == 41u.toUByte()) {
                // I believe this error case is actually impossible, since as
                // soon as we hit 0, we break out. If there is more "comment,"
                // then it will flag an error as unparsed input.
                depth = when (val tryResult = (depth.checkedSub(1u.toUByte())?.let { Result.Ok(it) } ?: Result.Err(err("found closing parenthesis in comment with no matching opening parenthesis")))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Unit>, Error>(tryResult.errValue()) }
                if (depth == 0u.toUByte()) {
                    break
                }
            } else if (byte == 40u.toUByte()) {
                depth = when (val tryResult = (depth.checkedAdd(1u.toUByte())?.let { Result.Ok(it) } ?: Result.Err(err("found too many nested parenthesis in comment")))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Unit>, Error>(tryResult.errValue()) }
            }
        }
        if (depth > 0u.toUByte()) {
            return Result.Err<Parsed<Unit>, Error>(err("found opening parenthesis in comment with no matching closing parenthesis"))
        }
        return Result.Ok<Parsed<Unit>, Error>(this.skipWhitespace(input1))
    }

    public companion object {
        /**
         * Create a new RFC 2822 datetime parser with the default configuration.
         */
        public fun new(): DateTimeParser = DateTimeParser(relaxedWeekday = false)
    }
}

/**
 * A printer for [RFC 2822] datetimes.
 *
 * This printer converts an in memory representation of a precise instant in
 * time to an RFC 2822 formatted string. That is, [Zoned] or [Timestamp],
 * since all other datetime types in Jiff are inexact.
 *
 * [RFC 2822]: https://datatracker.ietf.org/doc/html/rfc2822
 *
 * # Warning
 *
 * The RFC 2822 format only supports writing a precise instant in time
 * expressed via a time zone offset. It does *not* support serializing
 * the time zone itself. This means that if you format a zoned datetime
 * in a time zone like `America / NewYork` and then deserialize it, the
 * zoned datetime you get back will be a "fixed offset" zoned datetime.
 * This in turn means it will not perform daylight saving time safe
 * arithmetic.
 *
 * Basically, you should use the RFC 2822 format if it's required (for
 * example, when dealing with email). But you should not choose it as a
 * general interchange format for new applications.
 *
 * # Example
 *
 * This example shows how to convert a zoned datetime to the RFC 2822 format:
 *
 * ```kotlin
 * import jiff.civil.date
 * import jiff.fmt.rfc2822.DateTimePrinter
 *
 * val PRINTER: DateTimePrinter = DateTimePrinter.new()
 * val zdt = date(2024, 6, 15).at(7, 0, 0, 0).inTz("Australia/Tasmania").getOrElse { return Result.failure(it) }
 * var buf = ""
 * PRINTER.printZoned(zdt, buf).getOrElse { return Result.failure(it) }
 * check(buf == "Sat, 15 Jun 2024 07:00:00 +1000")
 * ```
 *
 * # Example: using adapters with `std.io.Write` and `std.fmt.Write`
 *
 * By using the [`StdIoWrite`](StdIoWrite) and
 * [`StdFmtWrite`](StdFmtWrite) adapters, one can print datetimes
 * directly to implementations of `std.io.Write` and `std.fmt.Write`,
 * respectively. The example below demonstrates writing to anything
 * that implements `std.io.Write`. Similar code can be written for
 * `std.fmt.Write`.
 *
 * ```kotlin
 * import jiff.civil.date
 * import jiff.fmt.StdIoWrite
 * import jiff.fmt.rfc2822.DateTimePrinter
 * import std.fs.File
 * import std.io.BufWriter
 * import std.io.Write
 * import std.path.Path
 *
 * val zdt = date(2024, 6, 15).at(7, 0, 0, 0).inTz("Asia/Kolkata").getOrElse { return Result.failure(it) }
 * val path = Path.new("/tmp/output")
 * var file = BufWriter.new(File.create(path).getOrElse { return Result.failure(it) })
 * DateTimePrinter.new().printZoned(zdt, StdIoWrite(file)).unwrap()
 * file.flush().getOrElse { return Result.failure(it) }
 * check(readToString(path).getOrElse { return Result.failure(it) } == "Sat, 15 Jun 2024 07:00:00 +0530")
 * ```
 */
public open class DateTimePrinter(
    // The RFC 2822 printer has no configuration at present.
    public var private: Unit,
) {
    /**
     * Format a `Zoned` datetime into a string.
     *
     * This never emits `- 0000` as the offset in the RFC 2822 format. If you
     * desire a `- 0000` offset, use [DateTimePrinter.printTimestamp] via
     * [Zoned.timestamp].
     *
     * Moreover, since RFC 2822 does not support fractional seconds, this
     * routine prints the zoned datetime as if truncating any fractional
     * seconds.
     *
     * This is a convenience routine for [DateTimePrinter.printZoned]
     * with a `String`.
     *
     * # Warning
     *
     * The RFC 2822 format only supports writing a precise instant in time
     * expressed via a time zone offset. It does *not* support serializing
     * the time zone itself. This means that if you format a zoned datetime
     * in a time zone like `America / NewYork` and then deserialize it, the
     * zoned datetime you get back will be a "fixed offset" zoned datetime.
     * This in turn means it will not perform daylight saving time safe
     * arithmetic.
     *
     * Basically, you should use the RFC 2822 format if it's required (for
     * example, when dealing with email). But you should not choose it as a
     * general interchange format for new applications.
     *
     * # Errors
     *
     * This can return an error if the year corresponding to this timestamp
     * cannot be represented in the RFC 2822 format. For example, a negative
     * year.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     * import jiff.fmt.rfc2822.DateTimePrinter
     *
     * val PRINTER: DateTimePrinter = DateTimePrinter.new()
     * val zdt = date(2024, 6, 15).at(7, 0, 0, 0).inTz("America/NewYork").getOrElse { return Result.failure(it) }
     * check(PRINTER.zonedToString(zdt).getOrElse { return Result.failure(it) } == "Sat, 15 Jun 2024 07:00:00 -0400")
     * ```
     */
    public open fun zonedToString(zdt: Zoned): Result<String, Error> {
        val buf = ""
        when (val tryResult = this.printZoned(zdt, buf)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<String, Error>(tryResult.errValue()) }
        return Result.Ok<String, Error>(buf)
    }

    /**
     * Format a `Timestamp` datetime into a string.
     *
     * This always emits `- 0000` as the offset in the RFC 2822 format. If you
     * desire a `+ 0000` offset, use [DateTimePrinter.printZoned] with a
     * zoned datetime with [TimeZone.Utc].
     *
     * Moreover, since RFC 2822 does not support fractional seconds, this
     * routine prints the timestamp as if truncating any fractional seconds.
     *
     * This is a convenience routine for [DateTimePrinter.printTimestamp]
     * with a `String`.
     *
     * # Errors
     *
     * This returns an error if the year corresponding to this
     * timestamp cannot be represented in the RFC 2822 format. For example, a
     * negative year.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.Timestamp
     * import jiff.fmt.rfc2822.DateTimePrinter
     *
     * val timestamp = Timestamp.fromSecond(1).expect("one second after Unix epoch is always valid")
     * check(DateTimePrinter.new().timestampToString(timestamp).getOrElse { return Result.failure(it) } == "Thu, 1 Jan 1970 00:00:01 -0000")
     * ```
     */
    public open fun timestampToString(timestamp: Timestamp): Result<String, Error> {
        val buf = ""
        when (val tryResult = this.printTimestamp(timestamp, buf)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<String, Error>(tryResult.errValue()) }
        return Result.Ok<String, Error>(buf)
    }

    /**
     * Format a `Timestamp` datetime into a string in a way that is explicitly
     * compatible with [RFC 9110]. This is typically useful in contexts where
     * strict compatibility with HTTP is desired.
     *
     * This always emits `GMT` as the offset and always uses two digits for
     * the day. This results in a fixed length format that always uses 29
     * characters.
     *
     * Since neither RFC 2822 nor RFC 9110 supports fractional seconds, this
     * routine prints the timestamp as if truncating any fractional seconds.
     *
     * This is a convenience routine for
     * [DateTimePrinter.printTimestampRfc9110] with a `String`.
     *
     * # Errors
     *
     * This returns an error if the year corresponding to this timestamp
     * cannot be represented in the RFC 2822 or RFC 9110 format. For example,
     * a negative year.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.Timestamp
     * import jiff.fmt.rfc2822.DateTimePrinter
     *
     * val timestamp = Timestamp.fromSecond(1).expect("one second after Unix epoch is always valid")
     * check(DateTimePrinter.new().timestampToRfc9110String(timestamp).getOrElse { return Result.failure(it) } == "Thu, 01 Jan 1970 00:00:01 GMT")
     * ```
     *
     * [RFC 9110]: https://datatracker.ietf.org/doc/html/rfc9110#section-5.6.7-15
     */
    public open fun timestampToRfc9110String(timestamp: Timestamp): Result<String, Error> {
        val buf = ""
        when (val tryResult = this.printTimestampRfc9110(timestamp, buf)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<String, Error>(tryResult.errValue()) }
        return Result.Ok<String, Error>(buf)
    }

    /**
     * Print a `Zoned` datetime to the given writer.
     *
     * This never emits `- 0000` as the offset in the RFC 2822 format. If you
     * desire a `- 0000` offset, use [DateTimePrinter.printTimestamp] via
     * [Zoned.timestamp].
     *
     * Moreover, since RFC 2822 does not support fractional seconds, this
     * routine prints the zoned datetime as if truncating any fractional
     * seconds.
     *
     * # Warning
     *
     * The RFC 2822 format only supports writing a precise instant in time
     * expressed via a time zone offset. It does *not* support serializing
     * the time zone itself. This means that if you format a zoned datetime
     * in a time zone like `America / NewYork` and then deserialize it, the
     * zoned datetime you get back will be a "fixed offset" zoned datetime.
     * This in turn means it will not perform daylight saving time safe
     * arithmetic.
     *
     * Basically, you should use the RFC 2822 format if it's required (for
     * example, when dealing with email). But you should not choose it as a
     * general interchange format for new applications.
     *
     * # Errors
     *
     * This returns an error when writing to the given [Write]
     * implementation would fail. Some such implementations, like for `String`
     * and `List<UByte>`, never fail (unless memory allocation fails).
     *
     * This can also return an error if the year corresponding to this
     * timestamp cannot be represented in the RFC 2822 format. For example, a
     * negative year.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     * import jiff.fmt.rfc2822.DateTimePrinter
     *
     * val PRINTER: DateTimePrinter = DateTimePrinter.new()
     * val zdt = date(2024, 6, 15).at(7, 0, 0, 0).inTz("America/NewYork").getOrElse { return Result.failure(it) }
     * var buf = ""
     * PRINTER.printZoned(zdt, buf).getOrElse { return Result.failure(it) }
     * check(buf == "Sat, 15 Jun 2024 07:00:00 -0400")
     * ```
     */
    public open fun <W : Write<W>> printZoned(zdt: Zoned, wtr: W): Result<Unit, Error> = this.printCivilWithOffset(zdt.datetime(), zdt.offset(), wtr)

    /**
     * Print a `Timestamp` datetime to the given writer.
     *
     * This always emits `- 0000` as the offset in the RFC 2822 format. If you
     * desire a `+ 0000` offset, use [DateTimePrinter.printZoned] with a
     * zoned datetime with [TimeZone.Utc].
     *
     * Moreover, since RFC 2822 does not support fractional seconds, this
     * routine prints the timestamp as if truncating any fractional seconds.
     *
     * # Errors
     *
     * This returns an error when writing to the given [Write]
     * implementation would fail. Some such implementations, like for `String`
     * and `List<UByte>`, never fail (unless memory allocation fails).
     *
     * This can also return an error if the year corresponding to this
     * timestamp cannot be represented in the RFC 2822 format. For example, a
     * negative year.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.Timestamp
     * import jiff.fmt.rfc2822.DateTimePrinter
     *
     * val timestamp = Timestamp.fromSecond(1).expect("one second after Unix epoch is always valid")
     * var buf = ""
     * DateTimePrinter.new().printTimestamp(timestamp, buf).getOrElse { return Result.failure(it) }
     * check(buf == "Thu, 1 Jan 1970 00:00:01 -0000")
     * ```
     */
    public open fun <W : Write<W>> printTimestamp(timestamp: Timestamp, wtr: W): Result<Unit, Error> {
        val dt = TimeZone.UTC.toDatetime(timestamp)
        return this.printCivilWithOffset(dt, null, wtr)
    }

    /**
     * Print a `Timestamp` datetime to the given writer in a way that is
     * explicitly compatible with [RFC 9110]. This is typically useful in
     * contexts where strict compatibility with HTTP is desired.
     *
     * This always emits `GMT` as the offset and always uses two digits for
     * the day. This results in a fixed length format that always uses 29
     * characters.
     *
     * Since neither RFC 2822 nor RFC 9110 supports fractional seconds, this
     * routine prints the timestamp as if truncating any fractional seconds.
     *
     * # Errors
     *
     * This returns an error when writing to the given [Write]
     * implementation would fail. Some such implementations, like for `String`
     * and `List<UByte>`, never fail (unless memory allocation fails).
     *
     * This can also return an error if the year corresponding to this
     * timestamp cannot be represented in the RFC 2822 or RFC 9110 format. For
     * example, a negative year.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.Timestamp
     * import jiff.fmt.rfc2822.DateTimePrinter
     *
     * val timestamp = Timestamp.fromSecond(1).expect("one second after Unix epoch is always valid")
     * var buf = ""
     * DateTimePrinter.new().printTimestampRfc9110(timestamp, buf).getOrElse { return Result.failure(it) }
     * check(buf == "Thu, 01 Jan 1970 00:00:01 GMT")
     * ```
     *
     * [RFC 9110]: https://datatracker.ietf.org/doc/html/rfc9110#section-5.6.7-15
     */
    public open fun <W : Write<W>> printTimestampRfc9110(timestamp: Timestamp, wtr: W): Result<Unit, Error> = this.printCivilAlwaysUtc(timestamp, wtr)

    public open fun <W : Write<W>> printCivilWithOffset(dt: DateTime, offset: Offset?, wtr: W): Result<Unit, Error> {
        val FMT_DAY: DecimalFormatter = DecimalFormatter.new()
        val FMT_YEAR: DecimalFormatter = DecimalFormatter.new().padding(4)
        val FMT_TIME_UNIT: DecimalFormatter = DecimalFormatter.new().padding(2)
        if (dt.year() < 0.toShort()) {
            // RFC 2822 actually says the year must be at least 1900, but
            // other implementations (like Chrono) allow any positive 4-digit
            // year.
            return Result.Err<Unit, Error>(err("datetime {dt} has negative year, which cannot be formatted with RFC 2822"))
        }
        wtr.writeStr(weekdayAbbrev(dt.weekday()))
        wtr.writeStr(", ")
        when (val tryResult = wtr.writeInt(FMT_DAY, dt.day())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr.writeStr(" ")
        wtr.writeStr(monthName(dt.month()))
        wtr.writeStr(" ")
        when (val tryResult = wtr.writeInt(FMT_YEAR, dt.year())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr.writeStr(" ")
        when (val tryResult = wtr.writeInt(FMT_TIME_UNIT, dt.hour())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr.writeStr(":")
        when (val tryResult = wtr.writeInt(FMT_TIME_UNIT, dt.minute())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr.writeStr(":")
        when (val tryResult = wtr.writeInt(FMT_TIME_UNIT, dt.second())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr.writeStr(" ")
        val offset1 = offset ?: run {
            wtr.writeStr("-0000")
            return Result.Ok<Unit, Error>(Unit)
        }
        wtr.writeStr(if (offset1.isNegative()) {
            "-"
        } else {
            "+"
        })
        var hours = offset1.partHoursRanged().abs().get()
        var minutes = offset1.partMinutesRanged().abs().get()
        // RFC 2822, like RFC 3339, requires that time zone offsets are an
        // integral number of minutes. While rounding based on seconds doesn't
        // seem clearly indicated, we choose to do that here. An alternative
        // would be to return an error. It isn't clear how important this is in
        // practice though.
        if (offset1.partSecondsRanged().abs() >= 30) {
            if (minutes == 59) {
                hours = hours.saturatingAdd(1)
                minutes = 0
            } else {
                minutes = minutes.saturatingAdd(1)
            }
        }
        when (val tryResult = wtr.writeInt(FMT_TIME_UNIT, hours)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        when (val tryResult = wtr.writeInt(FMT_TIME_UNIT, minutes)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        return Result.Ok<Unit, Error>(Unit)
    }

    public open fun <W : Write<W>> printCivilAlwaysUtc(timestamp: Timestamp, wtr: W): Result<Unit, Error> {
        val FMT_DAY: DecimalFormatter = DecimalFormatter.new().padding(2)
        val FMT_YEAR: DecimalFormatter = DecimalFormatter.new().padding(4)
        val FMT_TIME_UNIT: DecimalFormatter = DecimalFormatter.new().padding(2)
        val dt = TimeZone.UTC.toDatetime(timestamp)
        if (dt.year() < 0) {
            // RFC 2822 actually says the year must be at least 1900, but
            // other implementations (like Chrono) allow any positive 4-digit
            // year.
            return Result.Err<Unit, Error>(err("datetime {dt} has negative year, which cannot be formatted with RFC 2822"))
        }
        wtr.writeStr(weekdayAbbrev(dt.weekday()))
        wtr.writeStr(", ")
        when (val tryResult = wtr.writeInt(FMT_DAY, dt.day())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr.writeStr(" ")
        wtr.writeStr(monthName(dt.month()))
        wtr.writeStr(" ")
        when (val tryResult = wtr.writeInt(FMT_YEAR, dt.year())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr.writeStr(" ")
        when (val tryResult = wtr.writeInt(FMT_TIME_UNIT, dt.hour())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr.writeStr(":")
        when (val tryResult = wtr.writeInt(FMT_TIME_UNIT, dt.minute())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr.writeStr(":")
        when (val tryResult = wtr.writeInt(FMT_TIME_UNIT, dt.second())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr.writeStr(" ")
        wtr.writeStr("GMT")
        return Result.Ok<Unit, Error>(Unit)
    }

    public companion object {
        /**
         * Create a new RFC 2822 datetime printer with the default configuration.
         */
        public fun new(): DateTimePrinter = DateTimePrinter(private = Unit)
    }
}

public fun weekdayAbbrev(wd: Weekday): String =
    when (wd) {
        Weekday.Sunday -> "Sun"
        Weekday.Monday -> "Mon"
        Weekday.Tuesday -> "Tue"
        Weekday.Wednesday -> "Wed"
        Weekday.Thursday -> "Thu"
        Weekday.Friday -> "Fri"
        Weekday.Saturday -> "Sat"
    }

public fun monthName(month: Byte): String =
    when (month) {
        1.toByte() -> "Jan"
        2.toByte() -> "Feb"
        3.toByte() -> "Mar"
        4.toByte() -> "Apr"
        5.toByte() -> "May"
        6.toByte() -> "Jun"
        7.toByte() -> "Jul"
        8.toByte() -> "Aug"
        9.toByte() -> "Sep"
        10.toByte() -> "Oct"
        11.toByte() -> "Nov"
        12.toByte() -> "Dec"
        else -> error("invalid month value $month")
    }

/**
 * Returns true if the given byte is "whitespace" as defined by RFC 2822.
 *
 * From S2.2.2:
 *
 * > Many of these tokens are allowed (according to their syntax) to be
 * > introduced or end with comments (as described in section 3.2.3) as well
 * > as the space (SP, ASCII value 32) and horizontal tab (HTAB, ASCII value
 * > 9) characters (together known as the white space characters, WSP), and
 * > those WSP characters are subject to header "folding" and "unfolding" as
 * > described in section 2.2.3.
 *
 * In other words, ASCII space or tab.
 *
 * With all that said, it seems odd to limit this to just spaces or tabs, so
 * we relax this and let it absorb any kind of ASCII whitespace. This also
 * handles, I believe, most cases of "folding" whitespace. (By treating `\r`
 * and `\n` as whitespace.)
 */
public fun isWhitespace(byte: UByte): Boolean = byte.isAsciiWhitespace()
