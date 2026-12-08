package io.github.kotlinmania.jiff.fmt.strtime

import io.github.kotlinmania.jiff.civil.weekday.Weekday
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.util.t.Month
import io.github.kotlinmania.rustlang.core.convert.AsRef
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
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 * import jiff.fmt.strtime
 * import jiff.tz
 * import jiff.tz.offset
 *
 * val zdt = when (val tryResult = when (val tryResult = jiff.fmt.strtime.parse("%a, %d %b %Y %T %z", "Mon, 15 Jul 2024 16:24:59 -0400")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toZoned()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val tz = offset(-4).toTimeZone()
 * check(zdt == when (val tryResult = date(2024, 7, 15).at(16, 24, 59, 0).toZoned(tz)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * return Result.Ok(Unit)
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
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 * import jiff.fmt.strtime
 *
 * val zdt = when (val tryResult = when (val tryResult = jiff.fmt.strtime.parse("%Y-%m-%dT%H:%M:%S%.f%:z", "2024-07-15T16:24:59.123456789-04:00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toZoned()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(zdt == when (val tryResult = date(2024, 7, 15).at(16, 24, 59, 123456789).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * return Result.Ok(Unit)
 * ```
 */
public fun parse(format: AsRef<List<UByte>>, input: AsRef<List<UByte>>): Result<BrokenDownTime, Error> = BrokenDownTime.parse(format, input)

/**
 * Returns the "full" weekday name.
 */
internal fun weekdayNameFull(wd: Weekday): String =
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
internal fun weekdayNameAbbrev(wd: Weekday): String =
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
internal fun monthNameFull(month: Month): String =
    when (val matchVal = month.get()) {
        1.toByte() -> "January"
        2.toByte() -> "February"
        3.toByte() -> "March"
        4.toByte() -> "April"
        5.toByte() -> "May"
        6.toByte() -> "June"
        7.toByte() -> "July"
        8.toByte() -> "August"
        9.toByte() -> "September"
        10.toByte() -> "October"
        11.toByte() -> "November"
        12.toByte() -> "December"
        else -> {
            val unk = matchVal
            error("invalid month $unk")
        }
    }

/**
 * Returns the abbreviated month name.
 */
internal fun monthNameAbbrev(month: Month): String =
    when (val matchVal = month.get()) {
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
        else -> {
            val unk = matchVal
            error("invalid month $unk")
        }
    }
