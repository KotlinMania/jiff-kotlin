package io.github.kotlinmania.jiff.fmt.strtime

import io.github.kotlinmania.jiff.civil.weekday.Weekday
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.util.t.Month
import io.github.kotlinmania.rustlang.core.result.Result

/**
 * Parse the given `input` according to the given `format` string.
 *
 * See the [module documentation](self) for details on what's supported.
 *
 * This routine is the same as [BrokenDownTime.parse], but may be more
 * convenient to call.
 *
 * # Errors
 *
 * This returns an error when parsing failed. This might happen because
 * the format string itself was invalid, or because the input didn't match
 * the format string.
 *
 * # Example
 *
 * This example shows how to parse something resembling a RFC 2822 datetime:
 *
 * ```kotlin
 * import jiff.civil.date
 * import jiff.fmt.strtime
 * import jiff.tz
 *
 * val zdt = strtime.parse("%a, %d %b %Y %T %z", "Mon, 15 Jul 2024 16:24:59 -0400").getOrElse { return Result.failure(it) }.toZoned().getOrElse { return Result.failure(it) }
 * val tz = tz.offset(-4).toTimeZone()
 * check(zdt == date(2024, 7, 15).at(16, 24, 59, 0).toZoned(tz).getOrElse { return Result.failure(it) })
 * ```
 *
 * Of course, one should prefer using the [`fmt.rfc2822`](rfc2822)
 * module, which contains a dedicated RFC 2822 parser. For example, the above
 * format string does not part all valid RFC 2822 datetimes, since, e.g.,
 * the leading weekday is optional and so are the seconds in the time, but
 * `strptime`-like APIs have no way of expressing such requirements.
 *
 * [RFC 2822]: https://datatracker.ietf.org/doc/html/rfc2822
 *
 * # Example: parse RFC 3339 timestamp with fractional seconds
 *
 * ```kotlin
 * import jiff.civil.date
 * import jiff.fmt.strtime
 *
 * val zdt = strtime.parse("%Y-%m-%dT%H:%M:%S%.f%:z", "2024-07-15T16:24:59.123456789-04:00").getOrElse { return Result.failure(it) }.toZoned().getOrElse { return Result.failure(it) }
 * check(zdt == date(2024, 7, 15).at(16, 24, 59, 123456789).inTz("America/NewYork").getOrElse { return Result.failure(it) })
 * ```
 */
public fun parse(format: AsRef<List<UByte>>, input: AsRef<List<UByte>>): Result<BrokenDownTime, Error> = BrokenDownTime.parse(format, input)

/**
 * Returns the "full" weekday name.
 */
public fun weekdayNameFull(wd: Weekday): String =
    when (wd) {
        Weekday.Sunday -> "Sunday"
        Weekday.Monday -> "Monday"
        Weekday.Tuesday -> "Tuesday"
        Weekday.Wednesday -> "Wednesday"
        Weekday.Thursday -> "Thursday"
        Weekday.Friday -> "Friday"
        Weekday.Saturday -> "Saturday"
    }

/**
 * Returns an abbreviated weekday name.
 */
public fun weekdayNameAbbrev(wd: Weekday): String =
    when (wd) {
        Weekday.Sunday -> "Sun"
        Weekday.Monday -> "Mon"
        Weekday.Tuesday -> "Tue"
        Weekday.Wednesday -> "Wed"
        Weekday.Thursday -> "Thu"
        Weekday.Friday -> "Fri"
        Weekday.Saturday -> "Sat"
    }

/**
 * Returns the "full" month name.
 */
public fun monthNameFull(month: Month): String =
    when (val matchVal = month.get()) {
        1 -> "January"
        2 -> "February"
        3 -> "March"
        4 -> "April"
        5 -> "May"
        6 -> "June"
        7 -> "July"
        8 -> "August"
        9 -> "September"
        10 -> "October"
        11 -> "November"
        12 -> "December"
        else -> {
            val unk = matchVal
            error("invalid month $unk")
        }
    }

/**
 * Returns the abbreviated month name.
 */
public fun monthNameAbbrev(month: Month): String =
    when (val matchVal = month.get()) {
        1 -> "Jan"
        2 -> "Feb"
        3 -> "Mar"
        4 -> "Apr"
        5 -> "May"
        6 -> "Jun"
        7 -> "Jul"
        8 -> "Aug"
        9 -> "Sep"
        10 -> "Oct"
        11 -> "Nov"
        12 -> "Dec"
        else -> {
            val unk = matchVal
            error("invalid month $unk")
        }
    }

public class InlineTests {
    /**
     * Format the given broken down time using the format string given.
     *
     * See the [module documentation](self) for details on what's supported.
     *
     * This routine is like [BrokenDownTime.format], but may be more
     * convenient to call. Also, it returns a `String` instead of accepting a
     * [`fmt.Write`](Write) trait implementation to write to.
     *
     * Note that `brokenDownTime` can be _anything_ that can be converted into
     * it. This includes, for example, [Zoned], [Timestamp], [DateTime],
     * [Date] and [Time].
     *
     * # Errors
     *
     * This returns an error when formatting failed. Formatting can fail either
     * because of an invalid format string, or if formatting requires a field in
     * `BrokenDownTime` to be set that isn't. For example, trying to format a
     * [DateTime] with the `% z` specifier will fail because a `DateTime` has no
     * time zone or offset information associated with it.
     *
     * # Example
     *
     * This example shows how to format a `Zoned` into something resembling a RFC
     * 2822 datetime:
     *
     * ```kotlin
     * import jiff.civil.date
     * import jiff.fmt.strtime
     *
     * val zdt = date(2024, 7, 15).at(16, 24, 59, 0).inTz("America/NewYork").getOrElse { return Result.failure(it) }
     * val string = strtime.format("%a, %-d %b %Y %T %z", zdt).getOrElse { return Result.failure(it) }
     * check(string == "Mon, 15 Jul 2024 16:24:59 -0400")
     * ```
     *
     * Of course, one should prefer using the [`fmt.rfc2822`](rfc2822)
     * module, which contains a dedicated RFC 2822 printer.
     *
     * [RFC 2822]: https://datatracker.ietf.org/doc/html/rfc2822
     *
     * # Example: `date`-like output
     *
     * While the output of the Unix `date` command is likely locale specific,
     * this is what it looks like on my system:
     *
     * ```kotlin
     * import jiff.civil.date
     * import jiff.fmt.strtime
     *
     * val zdt = date(2024, 7, 15).at(16, 24, 59, 0).inTz("America/NewYork").getOrElse { return Result.failure(it) }
     * val string = strtime.format("%a %b %e %I:%M:%S %p %Z %Y", zdt).getOrElse { return Result.failure(it) }
     * check(string == "Mon Jul 15 04:24:59 PM EDT 2024")
     * ```
     *
     * # Example: RFC 3339 compatible output with fractional seconds
     *
     * ```kotlin
     * import jiff.civil.date
     * import jiff.fmt.strtime
     *
     * val zdt = date(2024, 7, 15).at(16, 24, 59, 123456789).inTz("America/NewYork").getOrElse { return Result.failure(it) }
     * val string = strtime.format("%Y-%m-%dT%H:%M:%S%.f%:z", zdt).getOrElse { return Result.failure(it) }
     * check(string == "2024-07-15T16:24:59.123456789-04:00")
     * ```
     */
    @kotlin.test.Test
    public fun format(format: AsRef<List<UByte>>, brokenDownTime: Any): Result<String, Error> {
        val brokenDownTime1: BrokenDownTime = brokenDownTime.into()
        val buf = ""
        when (val tryResult = brokenDownTime1.format(format, buf)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<String, Error>(tryResult.errValue()) }
        return Result.Ok<String, Error>(buf)
    }
}
