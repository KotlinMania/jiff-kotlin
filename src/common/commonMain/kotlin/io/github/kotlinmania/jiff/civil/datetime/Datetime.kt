// port-lint: source civil/datetime.rs
package io.github.kotlinmania.jiff.civil.datetime

import io.github.kotlinmania.jiff.civil.Era
import io.github.kotlinmania.jiff.civil.date.Date
import io.github.kotlinmania.jiff.civil.date.DateWith
import io.github.kotlinmania.jiff.civil.datetime
import io.github.kotlinmania.jiff.civil.isoweekdate.ISOWeekDate
import io.github.kotlinmania.jiff.civil.time.Time
import io.github.kotlinmania.jiff.civil.time.TimeWith
import io.github.kotlinmania.jiff.civil.weekday.Weekday
import io.github.kotlinmania.jiff.duration.Duration
import io.github.kotlinmania.jiff.duration.SDuration
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.error.withContext
import io.github.kotlinmania.jiff.fmt.StdFmtWrite
import io.github.kotlinmania.jiff.fmt.strtime.Display
import io.github.kotlinmania.jiff.fmt.strtime.parse
import io.github.kotlinmania.jiff.fmt.temporal.DEFAULT_DATETIME_PARSER
import io.github.kotlinmania.jiff.fmt.temporal.DateTimePrinter
import io.github.kotlinmania.jiff.shared.util.itime.IDateTime
import io.github.kotlinmania.jiff.signedduration.SignedDuration
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.SpanRound
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.tz.ambiguous.AmbiguousOffset
import io.github.kotlinmania.jiff.tz.db.db
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.rangeint.Composite
import io.github.kotlinmania.jiff.util.rangeint.RInto
import io.github.kotlinmania.jiff.util.rangeint.unzip2
import io.github.kotlinmania.jiff.util.round.increment.forDatetime
import io.github.kotlinmania.jiff.util.round.mode.RoundMode
import io.github.kotlinmania.jiff.util.t.NANOS_PER_CIVIL_DAY
import io.github.kotlinmania.jiff.util.t.NoUnits128
import io.github.kotlinmania.jiff.util.t.SpanDays
import io.github.kotlinmania.jiff.util.t.SpanNanoseconds
import io.github.kotlinmania.jiff.util.t.ZonedDayNanoseconds
import io.github.kotlinmania.jiff.util.t.c
import io.github.kotlinmania.jiff.util.t.sign
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.core.convert.AsRef
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.fmt.precision
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.num.checkedMul
import io.github.kotlinmania.rustlang.core.num.checkedSub
import io.github.kotlinmania.rustlang.core.num.divCeil
import io.github.kotlinmania.rustlang.core.num.overflowingAdd
import io.github.kotlinmania.rustlang.core.num.saturatingAdd
import io.github.kotlinmania.rustlang.core.ops.arith.Add
import io.github.kotlinmania.rustlang.core.ops.arith.AddAssign
import io.github.kotlinmania.rustlang.core.ops.arith.Sub
import io.github.kotlinmania.rustlang.core.ops.arith.SubAssign
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.time.Duration as UnsignedDuration

/**
 * A representation of a civil datetime in the Gregorian calendar.
 *
 * A `DateTime` value corresponds to a pair of a [Date] and a [Time].
 * That is, a datetime contains a year, month, day, hour, minute, second and
 * the fractional number of nanoseconds.
 *
 * A `DateTime` value is guaranteed to contain a valid date and time. For
 * example, neither `2023 - 02 - 29T00: 00: 00` nor `2015 - 06 - 30T23: 59: 60` are
 * valid `DateTime` values.
 *
 * # Civil datetimes
 *
 * A `DateTime` value behaves without regard to daylight saving time or time
 * zones in general. When doing arithmetic on datetimes with spans defined in
 * units of time (such as with [DateTime.checkedAdd]), days are considered
 * to always be precisely `86, 400` seconds long.
 *
 * # Parsing and printing
 *
 * The `DateTime` type provides convenient trait implementations of
 * [std.str.FromStr] and [std.fmt.Display]:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.DateTime
 *
 * val dt: DateTime = when (val tryResult = "2024-06-19 15:22:45".parse(DateTime.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(dt.toString() == "2024-06-19T15:22:45")
 * return Result.Ok(Unit)
 * ```
 *
 * A civil `DateTime` can also be parsed from something that _contains_ a
 * datetime, but with perhaps other data (such as an offset or time zone):
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.DateTime
 *
 * val dt: DateTime = when (val tryResult = "2024-06-19T15:22:45-04[America/NewYork]".parse(DateTime.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(dt.toString() == "2024-06-19T15:22:45")
 * return Result.Ok(Unit)
 * ```
 *
 * For more information on the specific format supported, see the
 * [`fmt.temporal`](fmt.temporal) module documentation.
 *
 * # Default value
 *
 * For convenience, this type implements the `Default` trait. Its default
 * value corresponds to `0000 - 01 - 01T00: 00: 00.000000000`. That is, it is
 * the datetime corresponding to `DateTime.fromParts(Date.default(),
 * Time.default())`.One can also access this value via the`DateTime.Zero`
 * constant.
 *
 * # Leap seconds
 *
 * Jiff does not support leap seconds. Jiff behaves as if they don't exist.
 * The only exception is that if one parses a datetime with a second component
 * of `60`, then it is automatically constrained to `59`:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.DateTime
 * import jiff.civil.date
 *
 * val dt: DateTime = when (val tryResult = "2016-12-31 23:59:60".parse(DateTime.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(dt == date(2016, 12, 31).at(23, 59, 59, 0))
 * return Result.Ok(Unit)
 * ```
 *
 * # Comparisons
 *
 * The `DateTime` type provides both `Eq` and `Ord` trait implementations to
 * facilitate easy comparisons. When a datetime `dt1` occurs before a datetime
 * `dt2`, then `dt1<dt2`. For example:
 *
 * ```kotlin
 * import jiff.civil.date
 *
 * val dt1 = date(2024, 3, 11).at(1, 25, 15, 0)
 * val dt2 = date(2025, 1, 31).at(0, 30, 0, 0)
 * check(dt1 < dt2)
 * ```
 *
 * # Arithmetic
 *
 * This type provides routines for adding and subtracting spans of time, as
 * well as computing the span of time between two `DateTime` values.
 *
 * For adding or subtracting spans of time, one can use any of the following
 * routines:
 *
 * * [DateTime.checkedAdd] or [DateTime.checkedSub] for checked
 * arithmetic.
 * * [DateTime.saturatingAdd] or [DateTime.saturatingSub] for
 * saturating arithmetic.
 *
 * Additionally, checked arithmetic is available via the `Add` and `Sub`
 * trait implementations. When the result overflows, a panic occurs.
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.civil.date
 *
 * val start = date(2024, 2, 25).at(15, 45, 0, 0)
 * val oneWeekLater = start + 1.weeks()
 * check(oneWeekLater == date(2024, 3, 3).at(15, 45, 0, 0))
 * ```
 *
 * One can compute the span of time between two datetimes using either
 * [DateTime.until] or [DateTime.since]. It's also possible to subtract
 * two `DateTime` values directly via a `Sub` trait implementation:
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.civil.date
 *
 * val datetime1 = date(2024, 5, 3).at(23, 30, 0, 0)
 * val datetime2 = date(2024, 2, 25).at(7, 0, 0, 0)
 * check(datetime1 - datetime2 == 68.days().hours(16).minutes(30).fieldwise())
 * ```
 *
 * The `until` and `since` APIs are polymorphic and allow re-balancing and
 * rounding the span returned. For example, the default largest unit is days
 * (as exemplified above), but we can ask for bigger units:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.ToSpan
 * import jiff.Unit
 * import jiff.civil.date
 *
 * val datetime1 = date(2024, 5, 3).at(23, 30, 0, 0)
 * val datetime2 = date(2024, 2, 25).at(7, 0, 0, 0)
 * check(when (val tryResult = datetime1.since(Pair(Unit.Year, datetime2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 2.months().days(7).hours(16).minutes(30).fieldwise())
 * return Result.Ok(Unit)
 * ```
 *
 * Or even round the span returned:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.RoundMode
 * import jiff.ToSpan
 * import jiff.Unit
 * import jiff.civil.DateTimeDifference
 * import jiff.civil.date
 *
 * val datetime1 = date(2024, 5, 3).at(23, 30, 0, 0)
 * val datetime2 = date(2024, 2, 25).at(7, 0, 0, 0)
 * check(when (val tryResult = datetime1.since(DateTimeDifference.new(datetime2).smallest(Unit.Day).largest(Unit.Year))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 2.months().days(7).fieldwise())
 * // `DateTimeDifference` uses truncation as a rounding mode by default,
 * // but you can set the rounding mode to break ties away from zero:
 * check(when (val tryResult = datetime1.since(DateTimeDifference.new(datetime2).smallest(Unit.Day).largest(Unit.Year).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 2.months().days(8).fieldwise())
 * return Result.Ok(Unit)
 * ```
 *
 * # Rounding
 *
 * A `DateTime` can be rounded based on a [DateTimeRound] configuration of
 * smallest units, rounding increment and rounding mode. Here's an example
 * showing how to round to the nearest third hour:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Unit
 * import jiff.civil.DateTimeRound
 * import jiff.civil.date
 *
 * val dt = date(2024, 6, 19).at(16, 27, 29, 999999999)
 * check(when (val tryResult = dt.round(DateTimeRound.new().smallest(Unit.Hour).increment(3))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 6, 19).at(15, 0, 0, 0))
 * // Or alternatively, make use of the `From<(Unit, Long)> for DateTimeRound`
 * // trait implementation:
 * check(when (val tryResult = dt.round(Pair(Unit.Hour, 3))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 6, 19).at(15, 0, 0, 0))
 * return Result.Ok(Unit)
 * ```
 *
 * See [DateTime.round] for more details.
 */
public open class DateTime(
    internal var date: Date,
    internal var time: Time,
) : Add<Span, DateTime>, AddAssign<Span>, Sub<Span, DateTime>, SubAssign<Span> {
    public open fun clone(): DateTime = DateTime(date, time)

    /**
     * Create a builder for constructing a new `DateTime` from the fields of
     * this datetime.
     *
     * See the methods on [DateTimeWith] for the different ways one can set
     * the fields of a new `DateTime`.
     *
     * # Example
     *
     * The builder ensures one can chain together the individual components of
     * a datetime without it failing at an intermediate step. For example, if
     * you had a date of `2024 - 10 - 31T00: 00: 00` and wanted to change both the
     * day and the month, and each setting was validated independent of the
     * other, you would need to be careful to set the day first and then the
     * month. In some cases, you would need to set the month first and then
     * the day!
     *
     * But with the builder, you can set values in any order:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val dt1 = date(2024, 10, 31).at(0, 0, 0, 0)
     * val dt2 = when (val tryResult = dt1.with().month(11).day(30).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt2 == date(2024, 11, 30).at(0, 0, 0, 0))
     * val dt11 = date(2024, 4, 30).at(0, 0, 0, 0)
     * val dt21 = when (val tryResult = dt11.with().day(31).month(7).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt21 == date(2024, 7, 31).at(0, 0, 0, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun with(): DateTimeWith = DateTimeWith.new(this)

    /**
     * Returns the year for this datetime.
     *
     * The value returned is guaranteed to be in the range `- 9999 ..= 9999`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt1 = date(2024, 3, 9).at(7, 30, 0, 0)
     * check(dt1.year() == 2024)
     * val dt2 = date(-2024, 3, 9).at(7, 30, 0, 0)
     * check(dt2.year() == -2024)
     * val dt3 = date(0, 3, 9).at(7, 30, 0, 0)
     * check(dt3.year() == 0)
     * ```
     */
    public open fun year(): Short = this.date().year()

    /**
     * Returns the year and its era.
     *
     * This crate specifically allows years to be negative or `0`, where as
     * years written for the Gregorian calendar are always positive and
     * greater than `0`. In the Gregorian calendar, the era labels `BCE` and
     * `CE` are used to disambiguate between years less than or equal to `0`
     * and years greater than `0`, respectively.
     *
     * The crate is designed this way so that years in the latest era (that
     * is, `CE`) are aligned with years in this crate.
     *
     * The year returned is guaranteed to be in the range `1 ..= 10000`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.Era
     * import jiff.civil.date
     *
     * val dt = date(2024, 10, 3).at(7, 30, 0, 0)
     * check(dt.eraYear() == Pair(2024, Era.CE))
     * val dt1 = date(1, 10, 3).at(7, 30, 0, 0)
     * check(dt1.eraYear() == Pair(1, Era.CE))
     * val dt2 = date(0, 10, 3).at(7, 30, 0, 0)
     * check(dt2.eraYear() == Pair(1, Era.BCE))
     * val dt3 = date(-1, 10, 3).at(7, 30, 0, 0)
     * check(dt3.eraYear() == Pair(2, Era.BCE))
     * val dt4 = date(-10, 10, 3).at(7, 30, 0, 0)
     * check(dt4.eraYear() == Pair(11, Era.BCE))
     * val dt5 = date(-9999, 10, 3).at(7, 30, 0, 0)
     * check(dt5.eraYear() == Pair(10000, Era.BCE))
     * ```
     */
    public open fun eraYear(): Pair<Short, Era> = this.date().eraYear()

    /**
     * Returns the month for this datetime.
     *
     * The value returned is guaranteed to be in the range `1 ..= 12`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt1 = date(2024, 3, 9).at(7, 30, 0, 0)
     * check(dt1.month() == 3)
     * ```
     */
    public open fun month(): Byte = this.date().month()

    /**
     * Returns the day for this datetime.
     *
     * The value returned is guaranteed to be in the range `1 ..= 31`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt1 = date(2024, 2, 29).at(7, 30, 0, 0)
     * check(dt1.day() == 29)
     * ```
     */
    public open fun day(): Byte = this.date().day()

    /**
     * Returns the "hour" component of this datetime.
     *
     * The value returned is guaranteed to be in the range `0 ..= 23`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2000, 1, 2).at(3, 4, 5, 123456789)
     * check(dt.hour() == 3)
     * ```
     */
    public open fun hour(): Byte = this.time().hour()

    /**
     * Returns the "minute" component of this datetime.
     *
     * The value returned is guaranteed to be in the range `0 ..= 59`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2000, 1, 2).at(3, 4, 5, 123456789)
     * check(dt.minute() == 4)
     * ```
     */
    public open fun minute(): Byte = this.time().minute()

    /**
     * Returns the "second" component of this datetime.
     *
     * The value returned is guaranteed to be in the range `0 ..= 59`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2000, 1, 2).at(3, 4, 5, 123456789)
     * check(dt.second() == 5)
     * ```
     */
    public open fun second(): Byte = this.time().second()

    /**
     * Returns the "millisecond" component of this datetime.
     *
     * The value returned is guaranteed to be in the range `0 ..= 999`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2000, 1, 2).at(3, 4, 5, 123456789)
     * check(dt.millisecond() == 123)
     * ```
     */
    public open fun millisecond(): Short = this.time().millisecond()

    /**
     * Returns the "microsecond" component of this datetime.
     *
     * The value returned is guaranteed to be in the range `0 ..= 999`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2000, 1, 2).at(3, 4, 5, 123456789)
     * check(dt.microsecond() == 456)
     * ```
     */
    public open fun microsecond(): Short = this.time().microsecond()

    /**
     * Returns the "nanosecond" component of this datetime.
     *
     * The value returned is guaranteed to be in the range `0 ..= 999`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2000, 1, 2).at(3, 4, 5, 123456789)
     * check(dt.nanosecond() == 789)
     * ```
     */
    public open fun nanosecond(): Short = this.time().nanosecond()

    /**
     * Returns the fractional nanosecond for this `DateTime` value.
     *
     * If you want to set this value on `DateTime`, then use
     * [DateTimeWith.subsecNanosecond] via [DateTime.with].
     *
     * The value returned is guaranteed to be in the range `0 ..= 999_999_999`.
     *
     * # Example
     *
     * This shows the relationship between constructing a `DateTime` value
     * with routines like `with().millisecond()` and accessing the entire
     * fractional part as a nanosecond:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val dt1 = date(2000, 1, 2).at(3, 4, 5, 123456789)
     * check(dt1.subsecNanosecond() == 123456789)
     * val dt2 = when (val tryResult = dt1.with().millisecond(333).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt2.subsecNanosecond() == 333456789)
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: nanoseconds from a timestamp
     *
     * This shows how the fractional nanosecond part of a `DateTime` value
     * manifests from a specific timestamp.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.civil
     *
     * // 1,234 nanoseconds after the Unix epoch.
     * val zdt = when (val tryResult = when (val tryResult = Timestamp.new(0, 1234)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.inTz("UTC")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val dt = zdt.datetime()
     * check(dt.subsecNanosecond() == 1234)
     * // 1,234 nanoseconds before the Unix epoch.
     * val zdt1 = when (val tryResult = when (val tryResult = Timestamp.new(0, -1234)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.inTz("UTC")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val dt1 = zdt1.datetime()
     * // The nanosecond is equal to `1_000_000_000 - 1_234`.
     * check(dt1.subsecNanosecond() == 999998766)
     * // Looking at the other components of the time value might help.
     * check(dt1.hour() == 23)
     * check(dt1.minute() == 59)
     * check(dt1.second() == 59)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun subsecNanosecond(): Int = this.time().subsecNanosecond()

    /**
     * Returns the weekday corresponding to this datetime.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * // The Unix epoch was on a Thursday.
     * val dt = date(1970, 1, 1).at(7, 30, 0, 0)
     * check(dt.weekday() == Weekday.Thursday)
     * // One can also get the weekday as an offset in a variety of schemes.
     * check(dt.weekday().toMondayZeroOffset() == 3)
     * check(dt.weekday().toMondayOneOffset() == 4)
     * check(dt.weekday().toSundayZeroOffset() == 4)
     * check(dt.weekday().toSundayOneOffset() == 5)
     * ```
     */
    public open fun weekday(): Weekday = this.date().weekday()

    /**
     * Returns the ordinal day of the year that this datetime resides in.
     *
     * For leap years, this always returns a value in the range `1 ..= 366`.
     * Otherwise, the value is in the range `1 ..= 365`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2006, 8, 24).at(7, 30, 0, 0)
     * check(dt.dayOfYear() == 236)
     * val dt1 = date(2023, 12, 31).at(7, 30, 0, 0)
     * check(dt1.dayOfYear() == 365)
     * val dt2 = date(2024, 12, 31).at(7, 30, 0, 0)
     * check(dt2.dayOfYear() == 366)
     * ```
     */
    public open fun dayOfYear(): Short = this.date().dayOfYear()

    /**
     * Returns the ordinal day of the year that this datetime resides in, but
     * ignores leap years.
     *
     * That is, the range of possible values returned by this routine is
     * `1 ..= 365`, even if this date resides in a leap year. If this date is
     * February 29, then this routine returns `None`.
     *
     * The value `365` always corresponds to the last day in the year,
     * December 31, even for leap years.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2006, 8, 24).at(7, 30, 0, 0)
     * check(dt.dayOfYearNoLeap() == 236)
     * val dt1 = date(2023, 12, 31).at(7, 30, 0, 0)
     * check(dt1.dayOfYearNoLeap() == 365)
     * val dt2 = date(2024, 12, 31).at(7, 30, 0, 0)
     * check(dt2.dayOfYearNoLeap() == 365)
     * val dt3 = date(2024, 2, 29).at(7, 30, 0, 0)
     * check(dt3.dayOfYearNoLeap() == null)
     * ```
     */
    public open fun dayOfYearNoLeap(): Short? = this.date().dayOfYearNoLeap()

    /**
     * Returns the beginning of the day that this datetime resides in.
     *
     * That is, the datetime returned always keeps the same date, but its
     * time is always `00: 00: 00` (midnight).
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2024, 7, 3).at(7, 30, 10, 123456789)
     * check(dt.startOfDay() == date(2024, 7, 3).at(0, 0, 0, 0))
     * ```
     */
    public open fun startOfDay(): DateTime = DateTime.fromParts(this.date(), Time.MIN)

    /**
     * Returns the end of the day that this datetime resides in.
     *
     * That is, the datetime returned always keeps the same date, but its
     * time is always `23: 59: 59.999999999`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2024, 7, 3).at(7, 30, 10, 123456789)
     * check(dt.endOfDay() == date(2024, 7, 3).at(23, 59, 59, 999999999))
     * ```
     */
    public open fun endOfDay(): DateTime = DateTime.fromParts(this.date(), Time.MAX)

    /**
     * Returns the first date of the month that this datetime resides in.
     *
     * The time in the datetime returned remains unchanged.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2024, 2, 29).at(7, 30, 0, 0)
     * check(dt.firstOfMonth() == date(2024, 2, 1).at(7, 30, 0, 0))
     * ```
     */
    public open fun firstOfMonth(): DateTime = DateTime.fromParts(this.date().firstOfMonth(), this.time())

    /**
     * Returns the last date of the month that this datetime resides in.
     *
     * The time in the datetime returned remains unchanged.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2024, 2, 5).at(7, 30, 0, 0)
     * check(dt.lastOfMonth() == date(2024, 2, 29).at(7, 30, 0, 0))
     * ```
     */
    public open fun lastOfMonth(): DateTime = DateTime.fromParts(this.date().lastOfMonth(), this.time())

    /**
     * Returns the total number of days in the the month in which this
     * datetime resides.
     *
     * This is guaranteed to always return one of the following values,
     * depending on the year and the month: 28, 29, 30 or 31.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2024, 2, 10).at(7, 30, 0, 0)
     * check(dt.daysInMonth() == 29)
     * val dt1 = date(2023, 2, 10).at(7, 30, 0, 0)
     * check(dt1.daysInMonth() == 28)
     * val dt2 = date(2024, 8, 15).at(7, 30, 0, 0)
     * check(dt2.daysInMonth() == 31)
     * ```
     */
    public open fun daysInMonth(): Byte = this.date().daysInMonth()

    /**
     * Returns the first date of the year that this datetime resides in.
     *
     * The time in the datetime returned remains unchanged.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2024, 2, 29).at(7, 30, 0, 0)
     * check(dt.firstOfYear() == date(2024, 1, 1).at(7, 30, 0, 0))
     * ```
     */
    public open fun firstOfYear(): DateTime = DateTime.fromParts(this.date().firstOfYear(), this.time())

    /**
     * Returns the last date of the year that this datetime resides in.
     *
     * The time in the datetime returned remains unchanged.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2024, 2, 5).at(7, 30, 0, 0)
     * check(dt.lastOfYear() == date(2024, 12, 31).at(7, 30, 0, 0))
     * ```
     */
    public open fun lastOfYear(): DateTime = DateTime.fromParts(this.date().lastOfYear(), this.time())

    /**
     * Returns the total number of days in the the year in which this datetime
     * resides.
     *
     * This is guaranteed to always return either `365` or `366`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2024, 7, 10).at(7, 30, 0, 0)
     * check(dt.daysInYear() == 366)
     * val dt1 = date(2023, 7, 10).at(7, 30, 0, 0)
     * check(dt1.daysInYear() == 365)
     * ```
     */
    public open fun daysInYear(): Short = this.date().daysInYear()

    /**
     * Returns true if and only if the year in which this datetime resides is
     * a leap year.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * check(date(2024, 1, 1).at(7, 30, 0, 0).inLeapYear())
     * check(!date(2023, 12, 31).at(7, 30, 0, 0).inLeapYear())
     * ```
     */
    public open fun inLeapYear(): Boolean = this.date().inLeapYear()

    /**
     * Returns the datetime with a date immediately following this one.
     *
     * The time in the datetime returned remains unchanged.
     *
     * # Errors
     *
     * This returns an error when this datetime's date is the maximum value.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.DateTime
     * import jiff.civil.date
     *
     * val dt = date(2024, 2, 28).at(7, 30, 0, 0)
     * check(when (val tryResult = dt.tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 2, 29).at(7, 30, 0, 0))
     * // The max doesn't have a tomorrow.
     * check(DateTime.MAX.tomorrow().isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun tomorrow(): Result<DateTime, Error> {
        return Result.Ok<DateTime, Error>(DateTime.fromParts(when (val tryResult = this.date().tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }, this.time()))
    }

    /**
     * Returns the datetime with a date immediately preceding this one.
     *
     * The time in the datetime returned remains unchanged.
     *
     * # Errors
     *
     * This returns an error when this datetime's date is the minimum value.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.DateTime
     * import jiff.civil.date
     *
     * val dt = date(2024, 3, 1).at(7, 30, 0, 0)
     * check(when (val tryResult = dt.yesterday()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 2, 29).at(7, 30, 0, 0))
     * // The min doesn't have a yesterday.
     * check(DateTime.MIN.yesterday().isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun yesterday(): Result<DateTime, Error> {
        return Result.Ok<DateTime, Error>(DateTime.fromParts(when (val tryResult = this.date().yesterday()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }, this.time()))
    }

    /**
     * Returns the "nth" weekday from the beginning or end of the month in
     * which this datetime resides.
     *
     * The `nth` parameter can be positive or negative. A positive value
     * computes the "nth" weekday from the beginning of the month. A negative
     * value computes the "nth" weekday from the end of the month. So for
     * example, use `- 1` to "find the last weekday" in this date's month.
     *
     * The time in the datetime returned remains unchanged.
     *
     * # Errors
     *
     * This returns an error when `nth` is `0`, or if it is `5` or `- 5` and
     * there is no 5th weekday from the beginning or end of the month.
     *
     * # Example
     *
     * This shows how to get the nth weekday in a month, starting from the
     * beginning of the month:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * val dt = date(2017, 3, 1).at(7, 30, 0, 0)
     * val secondFriday = when (val tryResult = dt.nthWeekdayOfMonth(2, Weekday.Friday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(secondFriday == date(2017, 3, 10).at(7, 30, 0, 0))
     * return Result.Ok(Unit)
     * ```
     *
     * This shows how to do the reverse of the above. That is, the nth _last_
     * weekday in a month:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * val dt = date(2024, 3, 1).at(7, 30, 0, 0)
     * val lastThursday = when (val tryResult = dt.nthWeekdayOfMonth(-1, Weekday.Thursday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(lastThursday == date(2024, 3, 28).at(7, 30, 0, 0))
     * val secondLastThursday = when (val tryResult = dt.nthWeekdayOfMonth(-2, Weekday.Thursday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(secondLastThursday == date(2024, 3, 21).at(7, 30, 0, 0))
     * return Result.Ok(Unit)
     * ```
     *
     * This routine can return an error if there isn't an `nth` weekday
     * for this month. For example, March 2024 only has 4 Mondays:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * val dt = date(2024, 3, 25).at(7, 30, 0, 0)
     * val fourthMonday = when (val tryResult = dt.nthWeekdayOfMonth(4, Weekday.Monday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(fourthMonday == date(2024, 3, 25).at(7, 30, 0, 0))
     * // There is no 5th Monday.
     * check(dt.nthWeekdayOfMonth(5, Weekday.Monday).isErr())
     * // Same goes for counting backwards.
     * check(dt.nthWeekdayOfMonth(-5, Weekday.Monday).isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun nthWeekdayOfMonth(nth: Byte, weekday: Weekday): Result<DateTime, Error> {
        val date = when (val tryResult = this.date().nthWeekdayOfMonth(nth, weekday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
        return Result.Ok<DateTime, Error>(DateTime.fromParts(date, this.time()))
    }

    /**
     * Returns the "nth" weekday from this datetime, not including itself.
     *
     * The `nth` parameter can be positive or negative. A positive value
     * computes the "nth" weekday starting at the day after this date and
     * going forwards in time. A negative value computes the "nth" weekday
     * starting at the day before this date and going backwards in time.
     *
     * For example, if this datetime's weekday is a Sunday and the first
     * Sunday is asked for (that is, `dt.nthWeekday(1, Weekday.Sunday)`),
     * then the result is a week from this datetime corresponding to the
     * following Sunday.
     *
     * The time in the datetime returned remains unchanged.
     *
     * # Errors
     *
     * This returns an error when `nth` is `0`, or if it would otherwise
     * result in a date that overflows the minimum/maximum values of
     * `DateTime`.
     *
     * # Example
     *
     * This example shows how to find the "nth" weekday going forwards in
     * time:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * // Use a Sunday in March as our start date.
     * val dt = date(2024, 3, 10).at(7, 30, 0, 0)
     * check(dt.weekday() == Weekday.Sunday)
     * // The first next Monday is tomorrow!
     * val nextMonday = when (val tryResult = dt.nthWeekday(1, Weekday.Monday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(nextMonday == date(2024, 3, 11).at(7, 30, 0, 0))
     * // But the next Sunday is a week away, because this doesn't
     * // include the current weekday.
     * val nextSunday = when (val tryResult = dt.nthWeekday(1, Weekday.Sunday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(nextSunday == date(2024, 3, 17).at(7, 30, 0, 0))
     * // "not this Thursday, but next Thursday"
     * val nextNextThursday = when (val tryResult = dt.nthWeekday(2, Weekday.Thursday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(nextNextThursday == date(2024, 3, 21).at(7, 30, 0, 0))
     * return Result.Ok(Unit)
     * ```
     *
     * This example shows how to find the "nth" weekday going backwards in
     * time:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * // Use a Sunday in March as our start date.
     * val dt = date(2024, 3, 10).at(7, 30, 0, 0)
     * check(dt.weekday() == Weekday.Sunday)
     * // "last Saturday" was yesterday!
     * val lastSaturday = when (val tryResult = dt.nthWeekday(-1, Weekday.Saturday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(lastSaturday == date(2024, 3, 9).at(7, 30, 0, 0))
     * // "last Sunday" was a week ago.
     * val lastSunday = when (val tryResult = dt.nthWeekday(-1, Weekday.Sunday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(lastSunday == date(2024, 3, 3).at(7, 30, 0, 0))
     * // "not last Thursday, but the one before"
     * val prevPrevThursday = when (val tryResult = dt.nthWeekday(-2, Weekday.Thursday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(prevPrevThursday == date(2024, 2, 29).at(7, 30, 0, 0))
     * return Result.Ok(Unit)
     * ```
     *
     * This example shows that overflow results in an error in either
     * direction:
     *
     * ```kotlin
     * import jiff.civil.DateTime
     * import jiff.civil.Weekday
     *
     * val dt = DateTime.MAX
     * check(dt.weekday() == Weekday.Friday)
     * check(dt.nthWeekday(1, Weekday.Saturday).isErr())
     * val dt1 = DateTime.MIN
     * check(dt1.weekday() == Weekday.Monday)
     * check(dt1.nthWeekday(-1, Weekday.Sunday).isErr())
     * ```
     *
     * # Example: the start of Israeli summer time
     *
     * Israeli law says (at present, as of 2024-03-11) that DST or
     * "summer time" starts on the Friday before the last Sunday in
     * March. We can find that date using both `nthWeekday` and
     * [DateTime.nthWeekdayOfMonth]:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * val march = date(2024, 3, 1).at(0, 0, 0, 0)
     * val lastSunday = when (val tryResult = march.nthWeekdayOfMonth(-1, Weekday.Sunday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val dstStartsOn = when (val tryResult = lastSunday.nthWeekday(-1, Weekday.Friday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dstStartsOn == date(2024, 3, 29).at(0, 0, 0, 0))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: getting the start of the week
     *
     * Given a date, one can use `nthWeekday` to determine the start of the
     * week in which the date resides in. This might vary based on whether
     * the weeks start on Sunday or Monday. This example shows how to handle
     * both.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * val dt = date(2024, 3, 15).at(7, 30, 0, 0)
     * // For weeks starting with Sunday.
     * val startOfWeek = when (val tryResult = when (val tryResult = dt.tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.nthWeekday(-1, Weekday.Sunday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(startOfWeek == date(2024, 3, 10).at(7, 30, 0, 0))
     * // For weeks starting with Monday.
     * val startOfWeek1 = when (val tryResult = when (val tryResult = dt.tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.nthWeekday(-1, Weekday.Monday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(startOfWeek1 == date(2024, 3, 11).at(7, 30, 0, 0))
     * return Result.Ok(Unit)
     * ```
     *
     * In the above example, we first get the date after the current one
     * because `nthWeekday` does not consider itself when counting. This
     * works as expected even at the boundaries of a week:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Time
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * // The start of the week.
     * val dt = date(2024, 3, 10).at(0, 0, 0, 0)
     * val startOfWeek = when (val tryResult = when (val tryResult = dt.tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.nthWeekday(-1, Weekday.Sunday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(startOfWeek == date(2024, 3, 10).at(0, 0, 0, 0))
     * // The end of the week.
     * val dt1 = date(2024, 3, 16).at(23, 59, 59, 999999999)
     * val startOfWeek1 = when (val tryResult = when (val tryResult = when (val tryResult = dt1.tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.nthWeekday(-1, Weekday.Sunday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.with().time(Time.midnight()).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(startOfWeek1 == date(2024, 3, 10).at(0, 0, 0, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun nthWeekday(nth: Int, weekday: Weekday): Result<DateTime, Error> {
        val date = when (val tryResult = this.date().nthWeekday(nth, weekday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
        return Result.Ok<DateTime, Error>(DateTime.fromParts(date, this.time()))
    }

    /**
     * Returns the date component of this datetime.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2024, 3, 14).at(18, 45, 0, 0)
     * check(dt.date() == date(2024, 3, 14))
     * ```
     */
    public open fun date(): Date = this.date

    /**
     * Returns the time component of this datetime.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     * import jiff.civil.time
     *
     * val dt = date(2024, 3, 14).at(18, 45, 0, 0)
     * check(dt.time() == time(18, 45, 0, 0))
     * ```
     */
    public open fun time(): Time = this.time

    /**
     * Construct an [ISO 8601 week date] from this datetime.
     *
     * The [ISOWeekDate] type describes itself in more detail, but in
     * brief, the ISO week date calendar system eschews months in favor of
     * weeks.
     *
     * This routine is equivalent to
     * [`ISOWeekDate.fromDate`](ISOWeekDate.fromDate).
     *
     * [ISO 8601 week date]: https://en.wikipedia.org/wiki/IsoWeekDate
     *
     * # Example
     *
     * This shows a number of examples demonstrating the conversion from a
     * Gregorian date to an ISO 8601 week date:
     *
     * ```kotlin
     * import jiff.civil.Date
     * import jiff.civil.Time
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * val dt = date(1995, 1, 1).at(18, 45, 0, 0)
     * val weekdate = dt.isoWeekDate()
     * check(weekdate.year() == 1994)
     * check(weekdate.week() == 52)
     * check(weekdate.weekday() == Weekday.Sunday)
     * val dt1 = date(1996, 12, 31).at(18, 45, 0, 0)
     * val weekdate1 = dt1.isoWeekDate()
     * check(weekdate1.year() == 1997)
     * check(weekdate1.week() == 1)
     * check(weekdate1.weekday() == Weekday.Tuesday)
     * val dt2 = date(2019, 12, 30).at(18, 45, 0, 0)
     * val weekdate2 = dt2.isoWeekDate()
     * check(weekdate2.year() == 2020)
     * check(weekdate2.week() == 1)
     * check(weekdate2.weekday() == Weekday.Monday)
     * val dt3 = date(2024, 3, 9).at(18, 45, 0, 0)
     * val weekdate3 = dt3.isoWeekDate()
     * check(weekdate3.year() == 2024)
     * check(weekdate3.week() == 10)
     * check(weekdate3.weekday() == Weekday.Saturday)
     * val dt4 = Date.MIN.toDatetime(Time.MIN)
     * val weekdate4 = dt4.isoWeekDate()
     * check(weekdate4.year() == -9999)
     * check(weekdate4.week() == 1)
     * check(weekdate4.weekday() == Weekday.Monday)
     * val dt5 = Date.MAX.toDatetime(Time.MAX)
     * val weekdate5 = dt5.isoWeekDate()
     * check(weekdate5.year() == 9999)
     * check(weekdate5.week() == 52)
     * check(weekdate5.weekday() == Weekday.Friday)
     * ```
     */
    public open fun isoWeekDate(): ISOWeekDate = this.date().isoWeekDate()

    /**
     * Converts a civil datetime to a [Zoned] datetime by adding the given
     * time zone.
     *
     * The name given is resolved to a [TimeZone] by using the default
     * [`TimeZoneDatabase`](tz.TimeZoneDatabase) created by
     * [`tz.db`](tz.db). Indeed, this is a convenience function for
     * [DateTime.toZoned] where the time zone database lookup is done
     * automatically.
     *
     * In some cases, a civil datetime may be ambiguous in a
     * particular time zone. This routine automatically utilizes the
     * [`Disambiguation.Compatible`](tz.Disambiguation) strategy
     * for resolving ambiguities. That is, if a civil datetime occurs in a
     * backward transition (called a fold), then the earlier time is selected.
     * Or if a civil datetime occurs in a forward transition (called a gap),
     * then the later time is selected.
     *
     * To convert a datetime to a `Zoned` using a different disambiguation
     * strategy, use [TimeZone.toAmbiguousZoned].
     *
     * # Errors
     *
     * This returns an error when the given time zone name could not be found
     * in the default time zone database.
     *
     * This also returns an error if this datetime could not be represented as
     * an instant. This can occur in some cases near the minimum and maximum
     * boundaries of a `DateTime`.
     *
     * # Example
     *
     * This is a simple example of converting a civil datetime (a "wall" or
     * "local" or "naive" datetime) to a datetime that is aware of its time
     * zone:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.DateTime
     *
     * val dt: DateTime = when (val tryResult = "2024-06-20 15:06".parse(DateTime.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt = when (val tryResult = dt.inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.toString() == "2024-06-20T15:06:00-04:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: dealing with ambiguity
     *
     * In the `America / NewYork` time zone, there was a forward transition
     * at `2024 - 03 - 10 02: 00: 00` civil time, and a backward transition at
     * `2024 - 11 - 03 01: 00: 00` civil time. In the former case, a gap was
     * created such that the 2 o'clock hour never appeared on clocks for folks
     * in the `America / NewYork` time zone. In the latter case, a fold was
     * created such that the 1 o'clock hour was repeated. Thus, March 10, 2024
     * in New York was 23 hours long, while November 3, 2024 in New York was
     * 25 hours long.
     *
     * This example shows how datetimes in these gaps and folds are resolved
     * by default:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.DateTime
     *
     * // This is the gap, where by default we select the later time.
     * val dt: DateTime = when (val tryResult = "2024-03-10 02:30".parse(DateTime.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt = when (val tryResult = dt.inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.toString() == "2024-03-10T03:30:00-04:00[America/NewYork]")
     * // This is the fold, where by default we select the earlier time.
     * val dt1: DateTime = when (val tryResult = "2024-11-03 01:30".parse(DateTime.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt1 = when (val tryResult = dt1.inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Since this is a fold, the wall clock time is repeated. It might be
     * // hard to see that this is the earlier time, but notice the offset:
     * // it is the offset for DST time in New York. The later time, or the
     * // repetition of the 1 o'clock hour, would occur in standard time,
     * // which is an offset of -05 for New York.
     * check(zdt1.toString() == "2024-11-03T01:30:00-04:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: errors
     *
     * This routine can return an error when the time zone is unrecognized:
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2024, 6, 20).at(15, 6, 0, 0)
     * check(dt.inTz("does not exist").isErr())
     * ```
     *
     * Note that even if a time zone exists in, say, the IANA database, there
     * may have been a problem reading it from your system's installation of
     * that database. To see what wrong, enable Jiff's `logging` crate feature
     * and install a logger. If there was a failure, then a `WARN` level log
     * message should be emitted.
     *
     * This routine can also fail if this datetime cannot be represented
     * within the allowable timestamp limits:
     *
     * ```kotlin
     * import jiff.civil.DateTime
     * import jiff.tz.Offset
     * import jiff.tz.TimeZone
     *
     * val dt = DateTime.MAX
     * // All errors because the combination of the offset and the datetime
     * // isn't enough to fit into timestamp limits.
     * check(dt.inTz("UTC").isErr())
     * check(dt.inTz("America/NewYork").isErr())
     * check(dt.inTz("Australia/Tasmania").isErr())
     * // In fact, the only valid offset one can use to turn the maximum civil
     * // datetime into a Zoned value is the maximum offset:
     * val tz = Offset.fromSeconds(93599).unwrap().toTimeZone()
     * check(dt.toZoned(tz).isOk())
     * // One second less than the maximum offset results in a failure at the
     * // maximum datetime boundary.
     * val tz1 = Offset.fromSeconds(93598).unwrap().toTimeZone()
     * check(dt.toZoned(tz1).isErr())
     * ```
     *
     * This behavior exists because it guarantees that every possible `Zoned`
     * value can be converted into a civil datetime, but not every possible
     * combination of civil datetime and offset can be converted into a
     * `Zoned` value. There isn't a way to make every possible roundtrip
     * lossless in both directions, so Jiff chooses to ensure that there is
     * always a way to convert a `Zoned` instant to a human readable wall
     * clock time.
     */
    public open fun inTz(timeZoneName: String): Result<Zoned, Error> {
        val tz = when (val tryResult = db().get(timeZoneName)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        return this.toZoned(tz)
    }

    /**
     * Converts a civil datetime to a [Zoned] datetime by adding the given
     * [TimeZone].
     *
     * In some cases, a civil datetime may be ambiguous in a
     * particular time zone. This routine automatically utilizes the
     * [`Disambiguation.Compatible`](tz.Disambiguation) strategy
     * for resolving ambiguities. That is, if a civil datetime occurs in a
     * backward transition (called a fold), then the earlier time is selected.
     * Or if a civil datetime occurs in a forward transition (called a gap),
     * then the later time is selected.
     *
     * To convert a datetime to a `Zoned` using a different disambiguation
     * strategy, use [TimeZone.toAmbiguousZoned].
     *
     * In the common case of a time zone being represented as a name string,
     * like `Australia / Tasmania`, consider using [DateTime.inTz]
     * instead.
     *
     * # Errors
     *
     * This returns an error if this datetime could not be represented as an
     * instant. This can occur in some cases near the minimum and maximum
     * boundaries of a `DateTime`.
     *
     * # Example
     *
     * This example shows how to create a zoned value with a fixed time zone
     * offset:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.TimeZone
     * import jiff.tz.offset
     *
     * val tz = TimeZone.fixed(offset(-4))
     * val zdt = when (val tryResult = date(2024, 6, 20).at(17, 3, 0, 0).toZoned(tz)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // A time zone annotation is still included in the printable version
     * // of the Zoned value, but it is fixed to a particular offset.
     * check(zdt.toString() == "2024-06-20T17:03:00-04:00[-04:00]")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: POSIX time zone strings
     *
     * And this example shows how to create a time zone from a POSIX time
     * zone string that describes the transition to and from daylight saving
     * time for `America / StJohns`. In particular, this rule uses non-zero
     * minutes, which is atypical.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz.TimeZone
     *
     * val tz = when (val tryResult = TimeZone.posix("NST3:30NDT,M3.2.0,M11.1.0")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt = when (val tryResult = date(2024, 6, 20).at(17, 3, 0, 0).toZoned(tz)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // There isn't any agreed upon mechanism for transmitting a POSIX time
     * // zone string within an RFC 9557 TZ annotation, so Jiff just emits the
     * // offset. In practice, POSIX TZ strings are rarely user facing anyway.
     * // (They are still in widespread use as an implementation detail of the
     * // IANA Time Zone Database however.)
     * check(zdt.toString() == "2024-06-20T17:03:00-02:30[-02:30]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun toZoned(tz: TimeZone): Result<Zoned, Error> {
        // It's pretty disappointing that we do this instead of the
        // simpler:
        //
        // tz.intoAmbiguousZoned(self).compatible()
        //
        // Below, in the common case of an unambiguous datetime,
        // we avoid doing the work to re-derive the datetime *and*
        // offset from the timestamp we find from tzdb. In particular,
        // `Zoned.new` does this work given a timestamp and a time
        // zone. But we circumvent `Zoned.new` and use a special
        // `Zoned.fromParts` crate-internal constructor to handle
        // this case.
        //
        // Ideally we could do this in `AmbiguousZoned.compatible`
        // itself, but it turns out that it doesn't always work.
        // Namely, that API supports providing an unambiguous
        // offset even when the civil datetime is within a
        // DST transition. In that case, once the timestamp
        // is resolved, the offset given might actually
        // change. See `2024 - 03 - 11T02: 02[America / NewYork]`
        // example for `AlwaysOffset` conflict resolution on
        // `ZonedWith.disambiguation`.
        //
        // But the optimization works here because if we get an
        // unambiguous offset from tzdb, then we know it isn't in a DST
        // transition and that it won't change with the timestamp.
        //
        // This ends up saving a fair bit of cycles re-computing
        // the offset (which requires another tzdb lookup) and
        // re-generating the civil datetime from the timestamp for the
        // re-computed offset. This helps the
        // `civilDatetimeToTimestampTzdbLookup / zoneinfo / jiff`
        // micro-benchmark quite a bit.
        val dt = this
        val ambTs = tz.toAmbiguousTimestamp(dt)
        val (offset3, ts3, dt3) =
            when (val matchVal = ambTs.offset()) {
                is AmbiguousOffset.Unambiguous -> {
                    val offset = matchVal.offset
                    val ts = when (val tryResult = offset.toTimestamp(dt)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
                    Triple(offset, ts, dt)
                }
                is AmbiguousOffset.Gap -> {
                    val before = matchVal.before
                    val ts1 = when (val tryResult = before.toTimestamp(dt)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
                    val offset1 = tz.toOffset(ts1)
                    val dt1 = offset1.toDatetime(ts1)
                    Triple(offset1, ts1, dt1)
                }
                is AmbiguousOffset.Fold -> {
                    val before1 = matchVal.before
                    val ts2 = when (val tryResult = before1.toTimestamp(dt)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
                    val offset2 = tz.toOffset(ts2)
                    val dt2 = offset2.toDatetime(ts2)
                    Triple(offset2, ts2, dt2)
                }
            }
        return Result.Ok<Zoned, Error>(Zoned.fromParts(ts3, tz, offset3, dt3))
    }

    /**
     * Add the given span of time to this datetime. If the sum would overflow
     * the minimum or maximum datetime values, then an error is returned.
     *
     * This operation accepts three different duration types: [Span],
     * [SignedDuration] or [std.time.Duration]. This is achieved via
     * `From` trait implementations for the [DateTimeArithmetic] type.
     *
     * # Properties
     *
     * This routine is _not_ reversible because some additions may
     * be ambiguous. For example, adding `1 month` to the datetime
     * `2024 - 03 - 31T00: 00: 00` will produce `2024 - 04 - 30T00: 00: 00` since April
     * has only 30 days in a month. Moreover, subtracting `1 month` from
     * `2024 - 04 - 30T00: 00: 00` will produce `2024 - 03 - 30T00: 00: 00`, which is not
     * the date we started with.
     *
     * If spans of time are limited to units of days (or less), then this
     * routine _is_ reversible. This also implies that all operations with a
     * [SignedDuration] or a [std.time.Duration] are reversible.
     *
     * # Errors
     *
     * If the span added to this datetime would result in a datetime that
     * exceeds the range of a `DateTime`, then this will return an error.
     *
     * # Example
     *
     * This shows a few examples of adding spans of time to various dates.
     * We make use of the [`ToSpan`](ToSpan) trait for convenient
     * creation of spans.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val dt = date(1995, 12, 7).at(3, 24, 30, 3500)
     * val got = when (val tryResult = dt.checkedAdd(20.years().months(4).nanoseconds(500))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(got == date(2016, 4, 7).at(3, 24, 30, 4000))
     * val dt1 = date(2019, 1, 31).at(15, 30, 0, 0)
     * val got1 = when (val tryResult = dt1.checkedAdd(1.months())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(got1 == date(2019, 2, 28).at(15, 30, 0, 0))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: available via addition operator
     *
     * This routine can be used via the `+` operator. Note though that if it
     * fails, it will result in a panic.
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val dt = date(1995, 12, 7).at(3, 24, 30, 3500)
     * val got = dt + 20.years().months(4).nanoseconds(500)
     * check(got == date(2016, 4, 7).at(3, 24, 30, 4000))
     * ```
     *
     * # Example: negative spans are supported
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val dt = date(2024, 3, 31).at(19, 5, 59, 999999999)
     * check(when (val tryResult = dt.checkedAdd(-1.months())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 2, 29).at(19, 5, 59, 999999999))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: error on overflow
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val dt = date(2024, 3, 31).at(13, 13, 13, 13)
     * check(dt.checkedAdd(9000.years()).isErr())
     * check(dt.checkedAdd(-19000.years()).isErr())
     * ```
     *
     * # Example: adding absolute durations
     *
     * This shows how to add signed and unsigned absolute durations to a
     * `DateTime`.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.civil.date
     *
     * val dt = date(2024, 2, 29).at(0, 0, 0, 0)
     * val dur = SignedDuration.fromHours(25)
     * check(when (val tryResult = dt.checkedAdd(dur)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 3, 1).at(1, 0, 0, 0))
     * check(when (val tryResult = dt.checkedAdd(-dur)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 2, 27).at(23, 0, 0, 0))
     * val dur1 = Duration.fromSecs(25 * 60 * 60)
     * check(when (val tryResult = dt.checkedAdd(dur1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 3, 1).at(1, 0, 0, 0))
     * // One cannot negate an unsigned duration,
     * // but you can subtract it!
     * check(when (val tryResult = dt.checkedSub(dur1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 2, 27).at(23, 0, 0, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun checkedAdd(duration: DateTimeArithmetic): Result<DateTime, Error> {
        val duration1: DateTimeArithmetic = duration
        return duration1.checkedAdd(this)
    }

    public open fun checkedAddSpan(span: Span): Result<DateTime, Error> {
        val (oldDate, oldTime) = Pair(this.date(), this.time())
        val units = span.units()
        return run {
            val matchVal = Pair(units.onlyCalendar().isEmpty(), units.onlyTime().isEmpty())
            when {
                matchVal.first == true && matchVal.second == true -> Result.Ok<DateTime, Error>(this)
                matchVal.first == false && matchVal.second == true -> {
                    val newDate =
                        when (val tryResult = oldDate.checkedAdd(span).withContext({
                            err("failed to add {span} to {old_date}")
                        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
                    Result.Ok<DateTime, Error>(DateTime.fromParts(newDate, oldTime))
                }
                matchVal.first == true && matchVal.second == false -> {
                    val (newTime, leftovers) =
                        when (val tryResult = oldTime.overflowingAdd(span).withContext({
                            err("failed to add {span} to {old_time}")
                        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
                    val newDate1 =
                        when (val tryResult = oldDate.checkedAdd(leftovers).withContext({
                            err("failed to add overflowing span, {leftovers}, from adding {span} to {old_time}, to {old_date}")
                        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
                    Result.Ok<DateTime, Error>(DateTime.fromParts(newDate1, newTime))
                }
                else -> this.checkedAddSpanGeneral(span)
            }
        }
    }

    public open fun checkedAddSpanGeneral(span: Span): Result<DateTime, Error> {
        val (oldDate, oldTime) = Pair(this.date(), this.time())
        val spanDate = span.withoutLower(Unit.Day)
        val spanTime = span.onlyLower(Unit.Day)
        val (newTime, leftovers) =
            when (val tryResult = oldTime.overflowingAdd(spanTime).withContext({
                err("failed to add {span_time} to {old_time}")
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
        val newDate =
            when (val tryResult = oldDate.checkedAdd(spanDate).withContext({
                err("failed to add {span_date} to {old_date}")
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
        val newDate1 =
            when (val tryResult = newDate.checkedAdd(leftovers).withContext({
                err("failed to add overflowing span, {leftovers}, from adding {span_time} to {old_time}, to {new_date}")
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
        return Result.Ok<DateTime, Error>(DateTime.fromParts(newDate1, newTime))
    }

    public open fun checkedAddDuration(duration: SignedDuration): Result<DateTime, Error> {
        val (date, time) = Pair(this.date(), this.time())
        val (newTime, leftovers) = when (val tryResult = time.overflowingAddDuration(duration)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
        val newDate =
            when (val tryResult = date.checkedAdd(leftovers).withContext({
                err("failed to add overflowing signed duration, {leftovers:?}, from adding {duration:?} to {time},\n                 to {date}")
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
        return Result.Ok<DateTime, Error>(DateTime.fromParts(newDate, newTime))
    }

    /**
     * This routine is identical to [DateTime.checkedAdd] with the
     * duration negated.
     *
     * # Errors
     *
     * This has the same error conditions as [DateTime.checkedAdd].
     *
     * # Example
     *
     * This routine can be used via the `-` operator. Note though that if it
     * fails, it will result in a panic.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val dt = date(1995, 12, 7).at(3, 24, 30, 3500)
     * check(dt - 20.years().months(4).nanoseconds(500) == date(1975, 8, 7).at(3, 24, 30, 3000))
     * val dur = SignedDuration.new(24 * 60 * 60, 3500)
     * check(dt - dur == date(1995, 12, 6).at(3, 24, 30, 0))
     * val dur1 = Duration.new(24 * 60 * 60, 3500)
     * check(dt - dur1 == date(1995, 12, 6).at(3, 24, 30, 0))
     * ```
     */
    public open fun checkedSub(duration: DateTimeArithmetic): Result<DateTime, Error> {
        val duration1: DateTimeArithmetic = duration
        return duration1.checkedNeg()?.let({ dta -> dta.checkedAdd(this) })
    }

    /**
     * This routine is identical to [DateTime.checkedAdd], except the
     * result saturates on overflow. That is, instead of overflow, either
     * [DateTime.Min] or [DateTime.Max] is returned.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import jiff.civil.DateTime
     * import jiff.civil.date
     *
     * val dt = date(2024, 3, 31).at(13, 13, 13, 13)
     * check(DateTime.MAX == dt.saturatingAdd(9000.years()))
     * check(DateTime.MIN == dt.saturatingAdd(-19000.years()))
     * check(DateTime.MAX == dt.saturatingAdd(SignedDuration.MAX))
     * check(DateTime.MIN == dt.saturatingAdd(SignedDuration.MIN))
     * check(DateTime.MAX == dt.saturatingAdd(Duration.MAX))
     * ```
     */
    public open fun saturatingAdd(duration: DateTimeArithmetic): DateTime {
        val duration1: DateTimeArithmetic = duration
        return (this.checkedAdd(duration1) ?: run {
            if (duration1.isNegative()) {
                DateTime.MIN
            } else {
                DateTime.MAX
            }
        })
    }

    /**
     * This routine is identical to [DateTime.saturatingAdd] with the span
     * parameter negated.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import jiff.civil.DateTime
     * import jiff.civil.date
     *
     * val dt = date(2024, 3, 31).at(13, 13, 13, 13)
     * check(DateTime.MIN == dt.saturatingSub(19000.years()))
     * check(DateTime.MAX == dt.saturatingSub(-9000.years()))
     * check(DateTime.MIN == dt.saturatingSub(SignedDuration.MAX))
     * check(DateTime.MAX == dt.saturatingSub(SignedDuration.MIN))
     * check(DateTime.MIN == dt.saturatingSub(Duration.MAX))
     * ```
     */
    public open fun saturatingSub(duration: DateTimeArithmetic): DateTime {
        val duration1: DateTimeArithmetic = duration
        val duration2 = when (val tryResult = duration1.checkedNeg()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return DateTime.MIN }
        return this.saturatingAdd(duration2)
    }

    /**
     * Returns a span representing the elapsed time from this datetime until
     * the given `other` datetime.
     *
     * When `other` occurs before this datetime, then the span returned will
     * be negative.
     *
     * Depending on the input provided, the span returned is rounded. It may
     * also be balanced up to bigger units than the default. By default, the
     * span returned is balanced such that the biggest possible unit is days.
     *
     * This operation is configured by providing a [DateTimeDifference]
     * value. Since this routine accepts anything that implements
     * `Into<DateTimeDifference>`, once can pass a `DateTime` directly.
     * One can also pass a `(Unit, DateTime)`, where `Unit` is treated as
     * [DateTimeDifference.largest].
     *
     * # Properties
     *
     * It is guaranteed that if the returned span is subtracted from `other`,
     * and if no rounding is requested, and if the largest unit requested is
     * at most `Unit.Day`, then the original datetime will be returned.
     *
     * This routine is equivalent to `self.since(other).map(| span | - span)`
     * if no rounding options are set. If rounding options are set, then
     * it's equivalent to
     * `self.since(otherWithoutRoundingOptions).map(| span | - span)`,
     * followed by a call to [Span.round] with the appropriate rounding
     * options set. This is because the negation of a span can result in
     * different rounding results depending on the rounding mode.
     *
     * # Errors
     *
     * An error can occur in some cases when the requested configuration would
     * result in a span that is beyond allowable limits. For example, the
     * nanosecond component of a span cannot the span of time between the
     * minimum and maximum datetime supported by Jiff. Therefore, if one
     * requests a span with its largest unit set to [Unit.Nanosecond], then
     * it's possible for this routine to fail.
     *
     * It is guaranteed that if one provides a datetime with the default
     * [DateTimeDifference] configuration, then this routine will never
     * fail.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val earlier = date(2006, 8, 24).at(22, 30, 0, 0)
     * val later = date(2019, 1, 31).at(21, 0, 0, 0)
     * check(when (val tryResult = earlier.until(later)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 4542.days().hours(22).minutes(30).fieldwise())
     * // Flipping the dates is fine, but you'll get a negative span.
     * check(when (val tryResult = later.until(earlier)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == -4542.days().hours(22).minutes(30).fieldwise())
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: using bigger units
     *
     * This example shows how to expand the span returned to bigger units.
     * This makes use of a `From<(Unit, DateTime)> for DateTimeDifference`
     * trait implementation.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.date
     *
     * val dt1 = date(1995, 12, 7).at(3, 24, 30, 3500)
     * val dt2 = date(2019, 1, 31).at(15, 30, 0, 0)
     * // The default limits durations to using "days" as the biggest unit.
     * val span = when (val tryResult = dt1.until(dt2)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span.toString() == "P8456DT12H5M29.9999965S")
     * // But we can ask for units all the way up to years.
     * val span1 = when (val tryResult = dt1.until(Pair(Unit.Year, dt2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1.toString() == "P23Y1M24DT12H5M29.9999965S")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: rounding the result
     *
     * This shows how one might find the difference between two datetimes and
     * have the result rounded such that sub-seconds are removed.
     *
     * In this case, we need to hand-construct a [DateTimeDifference]
     * in order to gain full configurability.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.DateTimeDifference
     * import jiff.civil.date
     *
     * val dt1 = date(1995, 12, 7).at(3, 24, 30, 3500)
     * val dt2 = date(2019, 1, 31).at(15, 30, 0, 0)
     * val span = when (val tryResult = dt1.until(DateTimeDifference.from(dt2).smallest(Unit.Second))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(RustAllocString.from("$span") == "8456d 12h 5m 29s")
     * // We can combine smallest and largest units too!
     * val span1 = when (val tryResult = dt1.until(DateTimeDifference.from(dt2).smallest(Unit.Second).largest(Unit.Year))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1.toString() == "P23Y1M24DT12H5M29S")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: units biggers than days inhibit reversibility
     *
     * If you ask for units bigger than days, then subtracting the span
     * returned from the `other` datetime is not guaranteed to result in the
     * original datetime. For example:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.date
     *
     * val dt1 = date(2024, 3, 2).at(0, 0, 0, 0)
     * val dt2 = date(2024, 5, 1).at(0, 0, 0, 0)
     * val span = when (val tryResult = dt1.until(Pair(Unit.Month, dt2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span == 1.month().days(29).fieldwise())
     * val maybeOriginal = when (val tryResult = dt2.checkedSub(span)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Not the same as the original datetime!
     * check(maybeOriginal == date(2024, 3, 3).at(0, 0, 0, 0))
     * // But in the default configuration, days are always the biggest unit
     * // and reversibility is guaranteed.
     * val span1 = when (val tryResult = dt1.until(dt2)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1 == 60.days().fieldwise())
     * val isOriginal = when (val tryResult = dt2.checkedSub(span1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(isOriginal == dt1)
     * return Result.Ok(Unit)
     * ```
     *
     * This occurs because span are added as if by adding the biggest units
     * first, and then the smaller units. Because months vary in length,
     * their meaning can change depending on how the span is added. In this
     * case, adding one month to `2024 - 03 - 02` corresponds to 31 days, but
     * subtracting one month from `2024 - 05 - 01` corresponds to 30 days.
     */
    public open fun until(other: DateTimeDifference): Result<Span, Error> {
        val args: DateTimeDifference = other
        val span = when (val tryResult = args.untilWithLargestUnit(this)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return if (args.roundingMayChangeSpan()) {
            span.round(args.round.relative(this))
        } else {
            Result.Ok<Span, Error>(span)
        }
    }

    /**
     * This routine is identical to [DateTime.until], but the order of the
     * parameters is flipped.
     *
     * # Errors
     *
     * This has the same error conditions as [DateTime.until].
     *
     * # Example
     *
     * This routine can be used via the `-` operator. Since the default
     * configuration is used and because a `Span` can represent the difference
     * between any two possible datetimes, it will never panic.
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val earlier = date(2006, 8, 24).at(22, 30, 0, 0)
     * val later = date(2019, 1, 31).at(21, 0, 0, 0)
     * check(later - earlier == 4542.days().hours(22).minutes(30).fieldwise())
     * ```
     */
    public open fun since(other: DateTimeDifference): Result<Span, Error> {
        val args: DateTimeDifference = other
        val span = -when (val tryResult = args.untilWithLargestUnit(this)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return if (args.roundingMayChangeSpan()) {
            span.round(args.round.relative(this))
        } else {
            Result.Ok<Span, Error>(span)
        }
    }

    /**
     * Returns an absolute duration representing the elapsed time from this
     * datetime until the given `other` datetime.
     *
     * When `other` occurs before this datetime, then the duration returned
     * will be negative.
     *
     * Unlike [DateTime.until], this returns a duration corresponding to a
     * 96-bit integer of nanoseconds between two datetimes.
     *
     * # Fallibility
     *
     * This routine never panics or returns an error. Since there are no
     * configuration options that can be incorrectly provided, no error is
     * possible when calling this routine. In contrast, [DateTime.until]
     * can return an error in some cases due to misconfiguration. But like
     * this routine, [DateTime.until] never panics or returns an error in
     * its default configuration.
     *
     * # When should I use this versus [DateTime.until]?
     *
     * See the type documentation for [SignedDuration] for the section on
     * when one should use [Span] and when one should use `SignedDuration`.
     * In short, use `Span` (and therefore `DateTime.until`) unless you have
     * a specific reason to do otherwise.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.civil.date
     *
     * val earlier = date(2006, 8, 24).at(22, 30, 0, 0)
     * val later = date(2019, 1, 31).at(21, 0, 0, 0)
     * check(earlier.durationUntil(later) == SignedDuration.fromHours(4542 * 24) + SignedDuration.fromHours(22) + SignedDuration.fromMins(30))
     * // Flipping the datetimes is fine, but you'll get a negative duration.
     * check(later.durationUntil(earlier) == -SignedDuration.fromHours(4542 * 24) - SignedDuration.fromHours(22) - SignedDuration.fromMins(30))
     * ```
     *
     * # Example: difference with [DateTime.until]
     *
     * The main difference between this routine and `DateTime.until` is that
     * the latter can return units other than a 96-bit integer of nanoseconds.
     * While a 96-bit integer of nanoseconds can be converted into other units
     * like hours, this can only be done for uniform units. (Uniform units are
     * units for which each individual unit always corresponds to the same
     * elapsed time regardless of the datetime it is relative to.) This can't
     * be done for units like years or months.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.SignedDuration
     * import jiff.Span
     * import jiff.SpanRound
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.date
     *
     * val dt1 = date(2024, 1, 1).at(0, 0, 0, 0)
     * val dt2 = date(2025, 4, 1).at(0, 0, 0, 0)
     * val span = when (val tryResult = dt1.until(Pair(Unit.Year, dt2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span == 1.year().months(3).fieldwise())
     * val duration = dt1.durationUntil(dt2)
     * check(duration == SignedDuration.fromHours(456 * 24))
     * // There's no way to extract years or months from the signed
     * // duration like one might extract hours (because every hour
     * // is the same length). Instead, you actually have to convert
     * // it to a span and then balance it by providing a relative date!
     * val options = SpanRound.new().largest(Unit.Year).relative(dt1)
     * val span1 = when (val tryResult = when (val tryResult = Span.tryFrom(duration)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.round(options)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1 == 1.year().months(3).fieldwise())
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: getting an unsigned duration
     *
     * If you're looking to find the duration between two datetimes as a
     * [std.time.Duration], you'll need to use this method to get a
     * [SignedDuration] and then convert it to a `std.time.Duration`:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.civil.date
     *
     * val dt1 = date(2024, 7, 1).at(0, 0, 0, 0)
     * val dt2 = date(2024, 8, 1).at(0, 0, 0, 0)
     * val duration = when (val tryResult = Duration.tryFrom(dt1.durationUntil(dt2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(duration == Duration.fromSecs(31 * 24 * 60 * 60))
     * // Note that unsigned durations cannot represent all
     * // possible differences! If the duration would be negative,
     * // then the conversion fails:
     * check(Duration.tryFrom(dt2.durationUntil(dt1)).isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun durationUntil(other: DateTime): SignedDuration = SignedDuration.datetimeUntil(this, other)

    /**
     * This routine is identical to [DateTime.durationUntil], but the
     * order of the parameters is flipped.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.civil.date
     *
     * val earlier = date(2006, 8, 24).at(22, 30, 0, 0)
     * val later = date(2019, 1, 31).at(21, 0, 0, 0)
     * check(later.durationSince(earlier) == SignedDuration.fromHours(4542 * 24) + SignedDuration.fromHours(22) + SignedDuration.fromMins(30))
     * ```
     */
    public open fun durationSince(other: DateTime): SignedDuration = SignedDuration.datetimeUntil(other, this)

    /**
     * Rounds this datetime according to the [DateTimeRound] configuration
     * given.
     *
     * The principal option is [DateTimeRound.smallest], which allows one
     * to configure the smallest units in the returned datetime. Rounding
     * is what determines whether that unit should keep its current value
     * or whether it should be incremented. Moreover, the amount it should
     * be incremented can be configured via [DateTimeRound.increment].
     * Finally, the rounding strategy itself can be configured via
     * [DateTimeRound.mode].
     *
     * Note that this routine is generic and accepts anything that
     * implements `Into<DateTimeRound>`. Some notable implementations are:
     *
     * * `From<Unit> for DateTimeRound`, which will automatically create a
     * `DateTimeRound.new().smallest(unit)` from the unit provided.
     * * `From<(Unit, Long)> for DateTimeRound`, which will automatically
     * create a `DateTimeRound.new().smallest(unit).increment(number)` from
     * the unit and increment provided.
     *
     * # Errors
     *
     * This returns an error if the smallest unit configured on the given
     * [DateTimeRound] is bigger than days. An error is also returned if
     * the rounding increment is greater than 1 when the units are days.
     * (Currently, rounding to the nearest week, month or year is not
     * supported.)
     *
     * When the smallest unit is less than days, the rounding increment must
     * divide evenly into the next highest unit after the smallest unit
     * configured (and must not be equivalent to it). For example, if the
     * smallest unit is [Unit.Nanosecond], then *some* of the valid values
     * for the rounding increment are `1`, `2`, `4`, `5`, `100` and `500`.
     * Namely, any integer that divides evenly into `1, 000` nanoseconds since
     * there are `1, 000` nanoseconds in the next highest unit (microseconds).
     *
     * This can also return an error in some cases where rounding would
     * require arithmetic that exceeds the maximum datetime value.
     *
     * # Example
     *
     * This is a basic example that demonstrates rounding a datetime to the
     * nearest day. This also demonstrates calling this method with the
     * smallest unit directly, instead of constructing a `DateTimeRound`
     * manually.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Unit
     * import jiff.civil.date
     *
     * val dt = date(2024, 6, 19).at(15, 0, 0, 0)
     * check(when (val tryResult = dt.round(Unit.Day)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 6, 20).at(0, 0, 0, 0))
     * val dt1 = date(2024, 6, 19).at(10, 0, 0, 0)
     * check(when (val tryResult = dt1.round(Unit.Day)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 6, 19).at(0, 0, 0, 0))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: changing the rounding mode
     *
     * The default rounding mode is [RoundMode.HalfExpand], which
     * breaks ties by rounding away from zero. But other modes like
     * [RoundMode.Trunc] can be used too:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.Unit
     * import jiff.civil.DateTimeRound
     * import jiff.civil.date
     *
     * val dt = date(2024, 6, 19).at(15, 0, 0, 0)
     * check(when (val tryResult = dt.round(Unit.Day)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 6, 20).at(0, 0, 0, 0))
     * // The default will round up to the next day for any time past noon,
     * // but using truncation rounding will always round down.
     * check(when (val tryResult = dt.round(DateTimeRound.new().smallest(Unit.Day).mode(RoundMode.Trunc))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 6, 19).at(0, 0, 0, 0))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: rounding to the nearest 5 minute increment
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Unit
     * import jiff.civil.date
     *
     * // rounds down
     * val dt = date(2024, 6, 19).at(15, 27, 29, 999999999)
     * check(when (val tryResult = dt.round(Pair(Unit.Minute, 5))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 6, 19).at(15, 25, 0, 0))
     * // rounds up
     * val dt1 = date(2024, 6, 19).at(15, 27, 30, 0)
     * check(when (val tryResult = dt1.round(Pair(Unit.Minute, 5))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 6, 19).at(15, 30, 0, 0))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: overflow error
     *
     * This example demonstrates that it's possible for this operation to
     * result in an error from datetime arithmetic overflow.
     *
     * ```kotlin
     * import jiff.Unit
     * import jiff.civil.DateTime
     *
     * val dt = DateTime.MAX
     * check(dt.round(Unit.Day).isErr())
     * ```
     *
     * This occurs because rounding to the nearest day for the maximum
     * datetime would result in rounding up to the next day. But the next day
     * is greater than the maximum, and so this returns an error.
     *
     * If one were to use a rounding mode like [RoundMode.Trunc] (which
     * will never round up), always set a correct increment and always used
     * units less than or equal to days, then this routine is guaranteed to
     * never fail:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.Unit
     * import jiff.civil.DateTime
     * import jiff.civil.DateTimeRound
     * import jiff.civil.date
     *
     * val round = DateTimeRound.new().smallest(Unit.Day).mode(RoundMode.Trunc)
     * check(when (val tryResult = DateTime.MAX.round(round)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(9999, 12, 31).at(0, 0, 0, 0))
     * check(when (val tryResult = DateTime.MIN.round(round)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(-9999, 1, 1).at(0, 0, 0, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun round(options: DateTimeRound): Result<DateTime, Error> {
        val options1: DateTimeRound = options
        return options1.round(NANOS_PER_CIVIL_DAY, this)
    }

    /**
     * Return an iterator of periodic datetimes determined by the given span.
     *
     * The given span may be negative, in which case, the iterator will move
     * backwards through time. The iterator won't stop until either the span
     * itself overflows, or it would otherwise exceed the minimum or maximum
     * `DateTime` value.
     *
     * # Example: when to check a glucose monitor
     *
     * When my cat had diabetes, my veterinarian installed a glucose monitor
     * and instructed me to scan it about every 5 hours. This example lists
     * all of the times I need to scan it for the 2 days following its
     * installation:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.datetime
     *
     * val start = datetime(2023, 7, 15, 16, 30, 0, 0)
     * val end = when (val tryResult = start.checkedAdd(2.days())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val scanTimes = Vec.new()
     * for (dt in start.series(5.hours()).takeWhile({ dt -> dt <= end })) {
     *     scanTimes.push(dt)
     * }
     * check(scanTimes == Vec.from(listOf(datetime(2023, 7, 15, 16, 30, 0, 0), datetime(2023, 7, 15, 21, 30, 0, 0), datetime(2023, 7, 16, 2, 30, 0, 0), datetime(2023, 7, 16, 7, 30, 0, 0), datetime(2023, 7, 16, 12, 30, 0, 0), datetime(2023, 7, 16, 17, 30, 0, 0), datetime(2023, 7, 16, 22, 30, 0, 0), datetime(2023, 7, 17, 3, 30, 0, 0), datetime(2023, 7, 17, 8, 30, 0, 0), datetime(2023, 7, 17, 13, 30, 0, 0))))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun series(period: Span): DateTimeSeries = DateTimeSeries(start = this, period = period, step = 0L)

    /**
     * Converts this datetime to a nanosecond timestamp assuming a Zulu time
     * zone offset and where all days are exactly 24 hours long.
     */
    public open fun toNanosecond(): NoUnits128 {
        val dayNano = this.date().toUnixEpochDay()
        val timeNano = this.time().toNanosecond()
        return (NoUnits128.rfrom(dayNano) * NANOS_PER_CIVIL_DAY) + timeNano
    }

    public open fun toIdatetime(): Composite<IDateTime> {
        val idate = this.date().toIdate()
        val itime = this.time().toItime()
        return idate.zip2(itime).map({ (date, time) -> IDateTime(date = date, time = time) })
    }

    public open fun toIdatetimeConst(): IDateTime = IDateTime(date = this.date.toIdateConst(), time = this.time.toItimeConst())

    /**
     * Parsing and formatting using a "printf"-style API.
     */
    /**
     * Formats this civil datetime according to the given `format`.
     *
     * The format string uses a "printf"-style API where conversion
     * specifiers can be used as place holders to format components of
     * a datetime. For details on the specifiers supported, see the
     * [fmt.strtime] module documentation.
     *
     * # Errors and panics
     *
     * While this routine itself does not error or panic, using the value
     * returned may result in a panic if formatting fails. See the
     * documentation on [fmt.strtime.Display] for more information.
     *
     * To format in a way that surfaces errors without panicking, use either
     * [fmt.strtime.format] or [fmt.strtime.BrokenDownTime.format].
     *
     * # Example
     *
     * This example shows how to format a civil datetime:
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2024, 7, 15).at(16, 24, 59, 0)
     * val string = dt.strftime("%A, %B %e, %Y at %H:%M:%S").toString()
     * check(string == "Monday, July 15, 2024 at 16:24:59")
     * ```
     */
    public open fun strftime(format: List<UByte>): Display = Display(fmt = format, tm = BrokenDownTime.from((this)))

    /**
     * Converts a `DateTime` into a human readable datetime string.
     *
     * (This `Debug` representation currently emits the same string as the
     * `Display` representation, but this is not a guarantee.)
     *
     * Options currently supported:
     *
     * * [std.fmt.Formatter.precision] can be set to control the precision
     * of the fractional second component.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import jiff.civil.date
     *
     * val dt = date(2024, 6, 15).at(7, 0, 0, 123000000)
     * check(RustAllocString.from("$dt") == "2024-06-15T07:00:00.123000")
     * // Precision values greater than 9 are clamped to 9.
     * check(RustAllocString.from("$dt") == "2024-06-15T07:00:00.123000000")
     * // A precision of 0 implies the entire fractional
     * // component is always truncated.
     * check(RustAllocString.from("$dt") == "2024-06-15T07:00:00")
     * ```
     */
    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = run { f.append((this).toString()); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }

    /**
     * Converts a `DateTime` into an ISO 8601 compliant string.
     *
     * Options currently supported:
     *
     * * [std.fmt.Formatter.precision] can be set to control the precision
     * of the fractional second component.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import jiff.civil.date
     *
     * val dt = date(2024, 6, 15).at(7, 0, 0, 123000000)
     * check(RustAllocString.from("$dt") == "2024-06-15T07:00:00.123000")
     * // Precision values greater than 9 are clamped to 9.
     * check(RustAllocString.from("$dt") == "2024-06-15T07:00:00.123000000")
     * // A precision of 0 implies the entire fractional
     * // component is always truncated.
     * check(RustAllocString.from("$dt") == "2024-06-15T07:00:00")
     * ```
     */
    public open fun fmtDisplay(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> {
        val precision = f.precision()?.let({ p -> UByte.tryFrom(p).unwrapOr(UByte.MAX_VALUE) })
        return DateTimePrinter.new().precision(precision).printDatetime(this, StdFmtWrite(f)).mapErr({ io.github.kotlinmania.rustlang.core.fmt.Error() })
    }

    /**
     * Adds a span of time to a datetime.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [DateTime.checkedAdd].
     */
    public override fun add(rhs: Span): DateTime = (this.checkedAdd(rhs) ?: error("adding span to datetime overflowed"))

    /**
     * Adds a span of time to a datetime in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [DateTime.checkedAdd].
     */
    public override fun addAssign(rhs: Span) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    /**
     * Subtracts a span of time from a datetime.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [DateTime.checkedSub].
     */
    public override fun sub(rhs: Span): DateTime = (this.checkedSub(rhs) ?: error("subtracting span from datetime overflowed"))

    /**
     * Subtracts a span of time from a datetime in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [DateTime.checkedSub].
     */
    public override fun subAssign(rhs: Span) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    /**
     * Computes the span of time between two datetimes.
     *
     * This will return a negative span when the datetime being subtracted is
     * greater.
     *
     * Since this uses the default configuration for calculating a span between
     * two datetimes (no rounding and largest units is days), this will never
     * panic or fail in any way.
     *
     * To configure the largest unit or enable rounding, use [DateTime.since].
     *
     * If you need a [SignedDuration] representing the span between two civil
     * datetimes, then use [DateTime.durationSince].
     */
    public override fun sub(rhs: DateTime): Span = this.since(rhs).expect("since never fails when given DateTime")

    /**
     * Adds a signed duration of time to a datetime.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [DateTime.checkedAdd].
     */
    public override fun add(rhs: SignedDuration): DateTime = (this.checkedAdd(rhs) ?: error("adding signed duration to datetime overflowed"))

    /**
     * Adds a signed duration of time to a datetime in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [DateTime.checkedAdd].
     */
    public override fun addAssign(rhs: SignedDuration) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    /**
     * Subtracts a signed duration of time from a datetime.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [DateTime.checkedSub].
     */
    public override fun sub(rhs: SignedDuration): DateTime = (this.checkedSub(rhs) ?: error("subtracting signed duration from datetime overflowed"))

    /**
     * Subtracts a signed duration of time from a datetime in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [DateTime.checkedSub].
     */
    public override fun subAssign(rhs: SignedDuration) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    /**
     * Adds an unsigned duration of time to a datetime.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [DateTime.checkedAdd].
     */
    public override fun add(rhs: UnsignedDuration): DateTime = (this.checkedAdd(rhs) ?: error("adding unsigned duration to datetime overflowed"))

    /**
     * Adds an unsigned duration of time to a datetime in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [DateTime.checkedAdd].
     */
    public override fun addAssign(rhs: UnsignedDuration) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    /**
     * Subtracts an unsigned duration of time from a datetime.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [DateTime.checkedSub].
     */
    public override fun sub(rhs: UnsignedDuration): DateTime = (this.checkedSub(rhs) ?: error("subtracting unsigned duration from datetime overflowed"))

    /**
     * Subtracts an unsigned duration of time from a datetime in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [DateTime.checkedSub].
     */
    public override fun subAssign(rhs: UnsignedDuration) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    public override operator fun plus(rhs: Span): DateTime = this.add(rhs)

    public override operator fun minus(rhs: Span): DateTime = this.sub(rhs)

    public override operator fun minus(rhs: DateTime): Span = this.sub(rhs)

    public override operator fun plus(rhs: SignedDuration): DateTime = this.add(rhs)

    public override operator fun minus(rhs: SignedDuration): DateTime = this.sub(rhs)

    public override operator fun plus(rhs: UnsignedDuration): DateTime = this.add(rhs)

    public override operator fun minus(rhs: UnsignedDuration): DateTime = this.sub(rhs)

    public companion object {
        /**
         * The minimum representable Gregorian datetime.
         *
         * The minimum is chosen such that any [`Timestamp`](Timestamp)
         * combined with any valid time zone offset can be infallibly converted to
         * this type.
         */
        public val MIN: DateTime = datetime((-9999).toShort(), 1, 1, 0, 0, 0, 0)

        /**
         * The maximum representable Gregorian datetime.
         *
         * The maximum is chosen such that any [`Timestamp`](Timestamp)
         * combined with any valid time zone offset can be infallibly converted to
         * this type.
         */
        public val MAX: DateTime = datetime(9999, 12, 31, 23, 59, 59, 999999999)

        /**
         * The first day of the zeroth year.
         *
         * This is guaranteed to be equivalent to `DateTime.default()`.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.civil.DateTime
         *
         * check(DateTime.ZERO == DateTime.default())
         * ```
         */
        public val ZERO: DateTime = DateTime.fromParts(Date.ZERO, Time.MIN)

        /**
         * Creates a new `DateTime` value from its component year, month, day,
         * hour, minute, second and fractional subsecond (up to nanosecond
         * precision) values.
         *
         * To create a new datetime from another with a particular component, use
         * the methods on [DateTimeWith] via [DateTime.with].
         *
         * # Errors
         *
         * This returns an error when the given components do not correspond to a
         * valid datetime. Namely, all of the following must be true:
         *
         * * The year must be in the range `- 9999 ..= 9999`.
         * * The month must be in the range `1 ..= 12`.
         * * The day must be at least `1` and must be at most the number of days
         * in the corresponding month. So for example, `2024 - 02 - 29` is valid but
         * `2023 - 02 - 29` is not.
         * * `0 <= hour <= 23`
         * * `0 <= minute <= 59`
         * * `0 <= second <= 59`
         * * `0 <= subsecNanosecond <= 999, 999, 999`
         *
         * # Example
         *
         * This shows an example of a valid datetime:
         *
         * ```kotlin
         * import jiff.civil.DateTime
         *
         * val d = DateTime.new(2024, 2, 29, 21, 30, 5, 123456789).unwrap()
         * check(d.year() == 2024)
         * check(d.month() == 2)
         * check(d.day() == 29)
         * check(d.hour() == 21)
         * check(d.minute() == 30)
         * check(d.second() == 5)
         * check(d.millisecond() == 123)
         * check(d.microsecond() == 456)
         * check(d.nanosecond() == 789)
         * ```
         *
         * This shows some examples of invalid datetimes:
         *
         * ```kotlin
         * import jiff.civil.DateTime
         *
         * check(DateTime.new(2023, 2, 29, 21, 30, 5, 0).isErr())
         * check(DateTime.new(2015, 6, 30, 23, 59, 60, 0).isErr())
         * check(DateTime.new(2024, 6, 20, 19, 58, 0, 1000000000).isErr())
         * ```
         */
        public fun new(year: Short, month: Byte, day: Byte, hour: Byte, minute: Byte, second: Byte, subsecNanosecond: Int): Result<DateTime, Error> {
            val date = when (val tryResult = Date.new(year, month, day)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
            val time = when (val tryResult = Time.new(hour, minute, second, subsecNanosecond)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
            return Result.Ok<DateTime, Error>(DateTime(date = date, time = time))
        }

        /**
         * Creates a new `DateTime` value in a `const` context.
         *
         * Note that an alternative syntax that is terser and perhaps easier to
         * read for the same operation is to combine
         * [`civil.date`](civil.date()) with [Date.at].
         *
         * # Panics
         *
         * This routine panics when [DateTime.new] would return an error. That
         * is, when the given components do not correspond to a valid datetime.
         * Namely, all of the following must be true:
         *
         * * The year must be in the range `- 9999 ..= 9999`.
         * * The month must be in the range `1 ..= 12`.
         * * The day must be at least `1` and must be at most the number of days
         * in the corresponding month. So for example, `2024 - 02 - 29` is valid but
         * `2023 - 02 - 29` is not.
         * * `0 <= hour <= 23`
         * * `0 <= minute <= 59`
         * * `0 <= second <= 59`
         * * `0 <= subsecNanosecond <= 999, 999, 999`
         *
         * Similarly, when used in a const context, invalid parameters will
         * prevent your Rust program from compiling.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.civil.DateTime
         *
         * val dt = DateTime.constant(2024, 2, 29, 21, 30, 5, 123456789)
         * check(dt.year() == 2024)
         * check(dt.month() == 2)
         * check(dt.day() == 29)
         * check(dt.hour() == 21)
         * check(dt.minute() == 30)
         * check(dt.second() == 5)
         * check(dt.millisecond() == 123)
         * check(dt.microsecond() == 456)
         * check(dt.nanosecond() == 789)
         * ```
         *
         * Or alternatively:
         *
         * ```kotlin
         * import jiff.civil.date
         *
         * val dt = date(2024, 2, 29).at(21, 30, 5, 123456789)
         * check(dt.year() == 2024)
         * check(dt.month() == 2)
         * check(dt.day() == 29)
         * check(dt.hour() == 21)
         * check(dt.minute() == 30)
         * check(dt.second() == 5)
         * check(dt.millisecond() == 123)
         * check(dt.microsecond() == 456)
         * check(dt.nanosecond() == 789)
         * ```
         */
        public fun constant(year: Short, month: Byte, day: Byte, hour: Byte, minute: Byte, second: Byte, subsecNanosecond: Int): DateTime {
            val date = Date.constant(year, month, day)
            val time = Time.constant(hour, minute, second, subsecNanosecond)
            return DateTime(date = date, time = time)
        }

        /**
         * Creates a `DateTime` from its constituent parts.
         *
         * Any combination of a valid `Date` and a valid `Time` results in a valid
         * `DateTime`.
         *
         * # Example
         *
         * This example shows how to build a datetime from its parts:
         *
         * ```kotlin
         * import jiff.civil.DateTime
         * import jiff.civil.date
         * import jiff.civil.time
         *
         * val dt = DateTime.fromParts(date(2024, 6, 6), time(6, 0, 0, 0))
         * check(dt == date(2024, 6, 6).at(6, 0, 0, 0))
         * ```
         */
        public fun fromParts(date: Date, time: Time): DateTime = DateTime(date = date, time = time)

        public fun fromIdatetime(idt: Composite<IDateTime>): DateTime {
            val (idate, itime) = idt.map({ idt1 -> Pair(idt1.date, idt1.time) }).unzip2()
            return DateTime.fromParts(Date.fromIdate(idate), Time.fromItime(itime))
        }

        /**
         * Parses a civil datetime in `input` matching the given `format`.
         *
         * The format string uses a "printf"-style API where conversion
         * specifiers can be used as place holders to match components of
         * a datetime. For details on the specifiers supported, see the
         * [fmt.strtime] module documentation.
         *
         * # Errors
         *
         * This returns an error when parsing failed. This might happen because
         * the format string itself was invalid, or because the input didn't match
         * the format string.
         *
         * This also returns an error if there wasn't sufficient information to
         * construct a civil datetime. For example, if an offset wasn't parsed.
         *
         * # Example
         *
         * This example shows how to parse a civil datetime:
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.civil.DateTime
         *
         * val dt = when (val tryResult = DateTime.strptime("%F %H:%M", "2024-07-14 21:14")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(dt.toString() == "2024-07-14T21:14:00")
         * return Result.Ok(Unit)
         * ```
         */
        public fun strptime(format: AsRef<List<UByte>>, input: AsRef<List<UByte>>): Result<DateTime, Error> = parse(format, input).andThen({ tm -> tm.toDatetime() })

        public fun default(): DateTime = DateTime.ZERO

        public fun fromStr(string: String): Result<DateTime, Error> = DEFAULT_DATETIME_PARSER.parseDatetime(string)

        /**
         * Converts a [Date] to a [DateTime] with the time set to midnight.
         */
        public fun from(date: Date): DateTime = date.toDatetime(Time.midnight())

        /**
         * Converts a [Zoned] to a [DateTime].
         */
        public fun from(zdt: Zoned): DateTime = zdt.datetime()

        /**
         * Converts a [`Zoned`](Zoned) to a [DateTime].
         */
        public fun fromZoned(zdt: Zoned): DateTime = zdt.datetime()
    }
}

/**
 * An iterator over periodic datetimes, created by [DateTime.series].
 *
 * It is exhausted when the next value would exceed a [Span] or [DateTime]
 * value.
 */
public open class DateTimeSeries(
    public var start: DateTime,
    public var period: Span,
    public var step: Long,
) : Iterable<DateTime> {
    override fun iterator(): Iterator<DateTime> = object : AbstractIterator<DateTime>() {
        override fun computeNext() {
            when (val v = this@DateTimeSeries.next()) {
                null -> done()
                else -> setNext(v)
            }
        }
    }

    public open fun clone(): DateTimeSeries = DateTimeSeries(start, period, step)

    public open fun next(): DateTime? {
        val span = (this.period.checkedMul(this.step).ok() ?: return null)
        this.step = (this.step.checkedAdd(1L) ?: return null)
        val date = (this.start.checkedAdd(span).ok() ?: return null)
        return date
    }

    public companion object
}

/**
 * Options for [DateTime.checkedAdd] and [DateTime.checkedSub].
 *
 * This type provides a way to ergonomically add one of a few different
 * duration types to a [DateTime].
 *
 * The main way to construct values of this type is with its `From` trait
 * implementations:
 *
 * * `From<Span> for DateTimeArithmetic` adds (or subtracts) the given span to
 * the receiver datetime.
 * * `From<SignedDuration> for DateTimeArithmetic` adds (or subtracts)
 * the given signed duration to the receiver datetime.
 * * `From<std.time.Duration> for DateTimeArithmetic` adds (or subtracts)
 * the given unsigned duration to the receiver datetime.
 *
 * # Example
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.core.time.Duration
 * import jiff.SignedDuration
 * import jiff.ToSpan
 * import jiff.civil.date
 *
 * val dt = date(2024, 2, 29).at(0, 0, 0, 0)
 * check(when (val tryResult = dt.checkedAdd(1.year())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2025, 2, 28).at(0, 0, 0, 0))
 * check(when (val tryResult = dt.checkedAdd(SignedDuration.fromHours(24))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 3, 1).at(0, 0, 0, 0))
 * check(when (val tryResult = dt.checkedAdd(Duration.fromSecs(24 * 60 * 60))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 3, 1).at(0, 0, 0, 0))
 * return Result.Ok(Unit)
 * ```
 */
public open class DateTimeArithmetic(
    public var duration: Duration,
) {
    public open fun clone(): DateTimeArithmetic = DateTimeArithmetic(duration)

    public open fun checkedAdd(dt: DateTime): Result<DateTime, Error> {
        return when (val matchVal = when (val tryResult = this.duration.toSigned()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }) {
            is SDuration.Span -> {
                val (span) = matchVal
                dt.checkedAddSpan(span)
            }
            is SDuration.Absolute -> {
                val (sdur) = matchVal
                dt.checkedAddDuration(sdur)
            }
        }
    }

    public open fun checkedNeg(): Result<DateTimeArithmetic, Error> {
        val duration = when (val tryResult = this.duration.checkedNeg()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTimeArithmetic, Error>(tryResult.errValue()) }
        return Result.Ok<DateTimeArithmetic, Error>(DateTimeArithmetic(duration = duration))
    }

    public open fun isNegative(): Boolean = this.duration.isNegative()

    public companion object {
        public fun from(span: Span): DateTimeArithmetic {
            val duration = Duration.from(span)
            return DateTimeArithmetic(duration = duration)
        }

        public fun from(sdur: SignedDuration): DateTimeArithmetic {
            val duration = Duration.from(sdur)
            return DateTimeArithmetic(duration = duration)
        }

        public fun from(udur: UnsignedDuration): DateTimeArithmetic {
            val duration = Duration.from(udur)
            return DateTimeArithmetic(duration = duration)
        }

        public fun fromSpan(span: Span): DateTimeArithmetic = DateTimeArithmetic.from(span)

        public fun fromSignedDuration(sdur: SignedDuration): DateTimeArithmetic = DateTimeArithmetic.from(sdur)

        public fun fromUnsignedDuration(udur: UnsignedDuration): DateTimeArithmetic = DateTimeArithmetic.from(udur)
    }
}

/**
 * Options for [DateTime.since] and [DateTime.until].
 *
 * This type provides a way to configure the calculation of
 * spans between two [DateTime] values. In particular, both
 * `DateTime.since` and `DateTime.until` accept anything that implements
 * `Into<DateTimeDifference>`. There are a few key trait implementations that
 * make this convenient:
 *
 * * `From<DateTime> for DateTimeDifference` will construct a configuration
 * consisting of just the datetime. So for example, `dt1.since(dt2)` returns
 * the span from `dt2` to `dt1`.
 * * `From<Date> for DateTimeDifference` will construct a configuration
 * consisting of just the datetime built from the date given at midnight on
 * that day.
 * * `From<(Unit, DateTime)>` is a convenient way to specify the largest units
 * that should be present on the span returned. By default, the largest units
 * are days. Using this trait implementation is equivalent to
 * `DateTimeDifference.new(datetime).largest(unit)`.
 * * `From<(Unit, Date)>` is like the one above, but with the time component
 * fixed to midnight.
 *
 * One can also provide a `DateTimeDifference` value directly. Doing so
 * is necessary to use the rounding features of calculating a span. For
 * example, setting the smallest unit (defaults to [Unit.Nanosecond]), the
 * rounding mode (defaults to [RoundMode.Trunc]) and the rounding increment
 * (defaults to `1`). The defaults are selected such that no rounding occurs.
 *
 * Rounding a span as part of calculating it is provided as a convenience.
 * Callers may choose to round the span as a distinct step via
 * [Span.round], but callers may need to provide a reference date
 * for rounding larger units. By coupling rounding with routines like
 * [DateTime.since], the reference date can be set automatically based on
 * the input to `DateTime.since`.
 *
 * # Example
 *
 * This example shows how to round a span between two datetimes to the nearest
 * half-hour, with ties breaking away from zero.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.RoundMode
 * import jiff.ToSpan
 * import jiff.Unit
 * import jiff.civil.DateTime
 * import jiff.civil.DateTimeDifference
 *
 * val dt1 = when (val tryResult = "2024-03-15 08:14:00.123456789".parse<DateTime>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val dt2 = when (val tryResult = "2030-03-22 15:00".parse<DateTime>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val span = when (val tryResult = dt1.until(DateTimeDifference.new(dt2).smallest(Unit.Minute).largest(Unit.Year).mode(RoundMode.HalfExpand).increment(30))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(span == 6.years().days(7).hours(7).fieldwise())
 * return Result.Ok(Unit)
 * ```
 */
public open class DateTimeDifference(
    public var datetime: DateTime,
    public var round: SpanRound,
) {
    public open fun clone(): DateTimeDifference = DateTimeDifference(datetime, round)

    /**
     * Set the smallest units allowed in the span returned.
     *
     * When a largest unit is not specified and the smallest unit is days
     * or greater, then the largest unit is automatically set to be equal to
     * the smallest unit.
     *
     * # Errors
     *
     * The smallest units must be no greater than the largest units. If this
     * is violated, then computing a span with this configuration will result
     * in an error.
     *
     * # Example
     *
     * This shows how to round a span between two datetimes to the nearest
     * number of weeks.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.DateTime
     * import jiff.civil.DateTimeDifference
     *
     * val dt1 = when (val tryResult = "2024-03-15 08:14".parse<DateTime>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val dt2 = when (val tryResult = "2030-11-22 08:30".parse<DateTime>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = dt1.until(DateTimeDifference.new(dt2).smallest(Unit.Week).largest(Unit.Week).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span == 349.weeks().fieldwise())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun smallest(unit: Unit): DateTimeDifference = this.let { structBase0 -> DateTimeDifference(datetime = structBase0.datetime, round = this.round.smallest(unit)) }

    /**
     * Set the largest units allowed in the span returned.
     *
     * When a largest unit is not specified and the smallest unit is days
     * or greater, then the largest unit is automatically set to be equal to
     * the smallest unit. Otherwise, when the largest unit is not specified,
     * it is set to days.
     *
     * Once a largest unit is set, there is no way to change this rounding
     * configuration back to using the "automatic" default. Instead, callers
     * must create a new configuration.
     *
     * # Errors
     *
     * The largest units, when set, must be at least as big as the smallest
     * units (which defaults to [Unit.Nanosecond]). If this is violated,
     * then computing a span with this configuration will result in an error.
     *
     * # Example
     *
     * This shows how to round a span between two datetimes to units no
     * bigger than seconds.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.DateTime
     * import jiff.civil.DateTimeDifference
     *
     * val dt1 = when (val tryResult = "2024-03-15 08:14".parse<DateTime>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val dt2 = when (val tryResult = "2030-11-22 08:30".parse<DateTime>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = dt1.until(DateTimeDifference.new(dt2).largest(Unit.Second))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span == 211076160.seconds().fieldwise())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun largest(unit: Unit): DateTimeDifference = this.let { structBase1 -> DateTimeDifference(datetime = structBase1.datetime, round = this.round.largest(unit)) }

    /**
     * Set the rounding mode.
     *
     * This defaults to [RoundMode.Trunc] since it's plausible that
     * rounding "up" in the context of computing the span between
     * two datetimes could be surprising in a number of cases. The
     * [RoundMode.HalfExpand] mode corresponds to typical rounding you
     * might have learned about in school. But a variety of other rounding
     * modes exist.
     *
     * # Example
     *
     * This shows how to always round "up" towards positive infinity.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.DateTime
     * import jiff.civil.DateTimeDifference
     *
     * val dt1 = when (val tryResult = "2024-03-15 08:10".parse<DateTime>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val dt2 = when (val tryResult = "2024-03-15 08:11".parse<DateTime>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = dt1.until(DateTimeDifference.new(dt2).smallest(Unit.Hour).mode(RoundMode.Ceil))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Only one minute elapsed, but we asked to always round up!
     * check(span == 1.hour().fieldwise())
     * // Since `Ceil` always rounds toward positive infinity, the behavior
     * // flips for a negative span.
     * val span1 = when (val tryResult = dt1.since(DateTimeDifference.new(dt2).smallest(Unit.Hour).mode(RoundMode.Ceil))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1 == 0.hour().fieldwise())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun mode(mode: RoundMode): DateTimeDifference = this.let { structBase2 -> DateTimeDifference(datetime = structBase2.datetime, round = this.round.mode(mode)) }

    /**
     * Set the rounding increment for the smallest unit.
     *
     * The default value is `1`. Other values permit rounding the smallest
     * unit to the nearest integer increment specified. For example, if the
     * smallest unit is set to [Unit.Minute], then a rounding increment of
     * `30` would result in rounding in increments of a half hour. That is,
     * the only minute value that could result would be `0` or `30`.
     *
     * # Errors
     *
     * When the smallest unit is less than days, the rounding increment must
     * divide evenly into the next highest unit after the smallest unit
     * configured (and must not be equivalent to it). For example, if the
     * smallest unit is [Unit.Nanosecond], then *some* of the valid values
     * for the rounding increment are `1`, `2`, `4`, `5`, `100` and `500`.
     * Namely, any integer that divides evenly into `1, 000` nanoseconds since
     * there are `1, 000` nanoseconds in the next highest unit (microseconds).
     *
     * The error will occur when computing the span, and not when setting
     * the increment here.
     *
     * # Example
     *
     * This shows how to round the span between two datetimes to the nearest
     * 5 minute increment.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.DateTime
     * import jiff.civil.DateTimeDifference
     *
     * val dt1 = when (val tryResult = "2024-03-15 08:19".parse<DateTime>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val dt2 = when (val tryResult = "2024-03-15 12:52".parse<DateTime>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = dt1.until(DateTimeDifference.new(dt2).smallest(Unit.Minute).increment(5).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span == 4.hour().minutes(35).fieldwise())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun increment(increment: Long): DateTimeDifference = this.let { structBase3 -> DateTimeDifference(datetime = structBase3.datetime, round = this.round.increment(increment)) }

    /**
     * Returns true if and only if this configuration could change the span
     * via rounding.
     */
    public open fun roundingMayChangeSpan(): Boolean = this.round.roundingMayChangeSpanIgnoreLargest()

    /**
     * Returns the span of time from `dt1` to the datetime in this
     * configuration. The biggest units allowed are determined by the
     * `smallest` and `largest` settings, but defaults to `Unit.Day`.
     */
    public open fun untilWithLargestUnit(dt1: DateTime): Result<Span, Error> {
        val dt2 = this.datetime
        val largest = (this.round.getLargest() ?: this.round.getSmallest().max(Unit.Day))
        if (largest <= Unit.Day) {
            val diff = dt2.toNanosecond() - dt1.toNanosecond()
            // Note that this can fail! If largest unit is nanoseconds and the
            // datetimes are far enough apart, a single i64 won't be able to
            // represent the time difference.
            //
            // This is only true for nanoseconds. A single i64 in units of
            // microseconds can represent the interval between all valid
            // datetimes. (At time of writing.)
            return Span.fromInvariantNanoseconds(largest, diff)
        }
        var (d1, d2) = Pair(dt1.date(), dt2.date())
        val (t1, t2) = Pair(dt1.time(), dt2.time())
        val sign = sign(d2, d1)
        var timeDiff = t1.untilNanoseconds(t2)
        if (timeDiff.signum() == -sign) {
            // These unwraps will always succeed, but the argument for why is
            // subtle. The key here is that the only way, e.g., d2.tomorrow()
            // can fail is when d2 is the max date. But, if d2 is the max date,
            // then it's impossible for `sign<0` since the max date is at
            // least as big as every other date. And thus, d2.tomorrow() is
            // never reached in cases where it would fail.
            if (sign > 0) {
                d2 = d2.yesterday().unwrap()
            } else if (sign < 0) {
                d2 = d2.tomorrow().unwrap()
            }
            timeDiff += SpanNanoseconds.rfrom(NANOS_PER_CIVIL_DAY) * sign
        }
        val dateSpan = when (val tryResult = d1.until(Pair(largest, d2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(Span.fromInvariantNanoseconds(largest, timeDiff).expect("difference between time always fits in span").yearsRanged(dateSpan.getYearsRanged()).monthsRanged(dateSpan.getMonthsRanged()).weeksRanged(dateSpan.getWeeksRanged()).daysRanged(dateSpan.getDaysRanged()))
    }

    public companion object {
        /**
         * Create a new default configuration for computing the span between the
         * given datetime and some other datetime (specified as the receiver in
         * [DateTime.since] or [DateTime.until]).
         */
        public fun new(datetime: DateTime): DateTimeDifference {
            // We use truncation rounding by default since it seems that's
            // what is generally expected when computing the difference between
            // datetimes.
            //
            // See: https://github.com/tc39/proposal-temporal/issues/1122
            val round = SpanRound.new().mode(RoundMode.Trunc)
            return DateTimeDifference(datetime = datetime, round = round)
        }

        public fun from(dt: DateTime): DateTimeDifference = DateTimeDifference.new(dt)

        public fun from(date: Date): DateTimeDifference = DateTimeDifference.from(DateTime.from(date))

        public fun from(zdt: Zoned): DateTimeDifference = DateTimeDifference.from(DateTime.from(zdt))

        public fun fromZoned(zdt: Zoned): DateTimeDifference = DateTimeDifference.from(zdt.datetime())

        public fun from(tupleArg0: Pair<Unit, DateTime>): DateTimeDifference {
            val (largest, dt) = tupleArg0
            return DateTimeDifference.from(dt).largest(largest)
        }

        public fun fromUnitDate(tupleArg0: Pair<Unit, Date>): DateTimeDifference {
            val (largest, date) = tupleArg0
            return DateTimeDifference.from(date).largest(largest)
        }

        public fun fromUnitZoned(tupleArg0: Pair<Unit, Zoned>): DateTimeDifference {
            val (largest, zdt) = tupleArg0
            return DateTimeDifference.from(Pair(largest, DateTime.from(zdt)))
        }

        public fun fromUnitZonedUnitZoned(tupleArg0: Pair<Unit, Zoned>): DateTimeDifference {
            val (largest, zdt) = tupleArg0
            return DateTimeDifference.from(Pair(largest, zdt.datetime()))
        }
    }
}

/**
 * Options for [DateTime.round].
 *
 * This type provides a way to configure the rounding of a civil datetime. In
 * particular, `DateTime.round` accepts anything that implements the
 * `Into<DateTimeRound>` trait. There are some trait implementations that
 * therefore make calling `DateTime.round` in some common cases more
 * ergonomic:
 *
 * * `From<Unit> for DateTimeRound` will construct a rounding
 * configuration that rounds to the unit given. Specifically,
 * `DateTimeRound.new().smallest(unit)`.
 * * `From<(Unit, Long)> for DateTimeRound` is like the one above, but also
 * specifies the rounding increment for [DateTimeRound.increment].
 *
 * Note that in the default configuration, no rounding occurs.
 *
 * # Example
 *
 * This example shows how to round a datetime to the nearest second:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Unit
 * import jiff.civil.DateTime
 * import jiff.civil.date
 *
 * val dt: DateTime = when (val tryResult = "2024-06-20 16:24:59.5".parse(DateTime.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = dt.round(Unit.Second)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 6, 20).at(16, 25, 0, 0))
 * return Result.Ok(Unit)
 * ```
 *
 * The above makes use of the fact that `Unit` implements
 * `Into<DateTimeRound>`. If you want to change the rounding mode to, say,
 * truncation, then you'll need to construct a `DateTimeRound` explicitly
 * since there are no convenience `Into` trait implementations for
 * [RoundMode].
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.RoundMode
 * import jiff.Unit
 * import jiff.civil.DateTime
 * import jiff.civil.DateTimeRound
 * import jiff.civil.date
 *
 * val dt: DateTime = when (val tryResult = "2024-06-20 16:24:59.5".parse(DateTime.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = dt.round(DateTimeRound.new().smallest(Unit.Second).mode(RoundMode.Trunc))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 6, 20).at(16, 24, 59, 0))
 * return Result.Ok(Unit)
 * ```
 */
public open class DateTimeRound(
    internal var smallest: Unit,
    internal var mode: RoundMode,
    internal var increment: Long,
) {
    public open fun clone(): DateTimeRound = DateTimeRound(smallest, mode, increment)

    /**
     * Set the smallest units allowed in the datetime returned after rounding.
     *
     * Any units below the smallest configured unit will be used, along with
     * the rounding increment and rounding mode, to determine the value of the
     * smallest unit. For example, when rounding `2024 - 06 - 20T03: 25: 30` to the
     * nearest minute, the `30` second unit will result in rounding the minute
     * unit of `25` up to `26` and zeroing out everything below minutes.
     *
     * This defaults to [Unit.Nanosecond].
     *
     * # Errors
     *
     * The smallest units must be no greater than [Unit.Day]. And when the
     * smallest unit is `Unit.Day`, the rounding increment must be equal to
     * `1`. Otherwise an error will be returned from [DateTime.round].
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Unit
     * import jiff.civil.DateTimeRound
     * import jiff.civil.date
     *
     * val dt = date(2024, 6, 20).at(3, 25, 30, 0)
     * check(when (val tryResult = dt.round(DateTimeRound.new().smallest(Unit.Minute))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 6, 20).at(3, 26, 0, 0))
     * // Or, utilize the `From<Unit> for DateTimeRound` impl:
     * check(when (val tryResult = dt.round(Unit.Minute)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 6, 20).at(3, 26, 0, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun smallest(unit: Unit): DateTimeRound = this.let { structBase4 -> DateTimeRound(smallest = unit, mode = structBase4.mode, increment = structBase4.increment) }

    /**
     * Set the rounding mode.
     *
     * This defaults to [RoundMode.HalfExpand], which rounds away from
     * zero. It matches the kind of rounding you might have been taught in
     * school.
     *
     * # Example
     *
     * This shows how to always round datetimes up towards positive infinity.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.Unit
     * import jiff.civil.DateTime
     * import jiff.civil.DateTimeRound
     * import jiff.civil.date
     *
     * val dt: DateTime = when (val tryResult = "2024-06-20 03:25:01".parse(DateTime.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = dt.round(DateTimeRound.new().smallest(Unit.Minute).mode(RoundMode.Ceil))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 6, 20).at(3, 26, 0, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun mode(mode: RoundMode): DateTimeRound = this.let { structBase5 -> DateTimeRound(smallest = structBase5.smallest, mode = mode, increment = structBase5.increment) }

    /**
     * Set the rounding increment for the smallest unit.
     *
     * The default value is `1`. Other values permit rounding the smallest
     * unit to the nearest integer increment specified. For example, if the
     * smallest unit is set to [Unit.Minute], then a rounding increment of
     * `30` would result in rounding in increments of a half hour. That is,
     * the only minute value that could result would be `0` or `30`.
     *
     * # Errors
     *
     * When the smallest unit is `Unit.Day`, then the rounding increment must
     * be `1` or else [DateTime.round] will return an error.
     *
     * For other units, the rounding increment must divide evenly into the
     * next highest unit above the smallest unit set. The rounding increment
     * must also not be equal to the next highest unit. For example, if the
     * smallest unit is [Unit.Nanosecond], then *some* of the valid values
     * for the rounding increment are `1`, `2`, `4`, `5`, `100` and `500`.
     * Namely, any integer that divides evenly into `1, 000` nanoseconds since
     * there are `1, 000` nanoseconds in the next highest unit (microseconds).
     *
     * # Example
     *
     * This example shows how to round a datetime to the nearest 10 minute
     * increment.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.Unit
     * import jiff.civil.DateTime
     * import jiff.civil.DateTimeRound
     * import jiff.civil.date
     *
     * val dt: DateTime = when (val tryResult = "2024-06-20 03:24:59".parse(DateTime.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = dt.round(Pair(Unit.Minute, 10))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 6, 20).at(3, 20, 0, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun increment(increment: Long): DateTimeRound = this.let { structBase6 -> DateTimeRound(smallest = structBase6.smallest, mode = structBase6.mode, increment = increment) }

    /**
     * Does the actual rounding.
     *
     * A non-public configuration here is the length of a day. For civil
     * datetimes, this should always be `NANOS_PER_CIVIL_DAY`. But this
     * rounding routine is also used for `Zoned` rounding, and in that
     * context, the length of a day can vary based on the time zone.
     */
    public open fun round(dayLength: RInto<ZonedDayNanoseconds>, dt: DateTime): Result<DateTime, Error> {
        // ref: https://tc39.es/proposal-temporal/#sec-temporal.plaindatetime.prototype.round
        val dayLength1 = NoUnits128.rfrom(dayLength.rinto())
        val increment = when (val tryResult = forDatetime(this.smallest, this.increment)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
        // We permit rounding to any time unit and days, but nothing else.
        // We should support this, but Temporal doesn't. So for now, we're
        // sticking to what Temporal does because they're probably not doing
        // it for good reasons.
        run {
            val matchVal = this.smallest
            when {
                matchVal == Unit.Year || matchVal == Unit.Month || matchVal == Unit.Week -> {
                    return err(err("rounding datetimes does not support {unit}", unit = this.smallest.plural()))
                }
                // We don't do any rounding in this case, so just bail now.
                matchVal == Unit.Nanosecond && increment == 1 -> {
                    return Result.Ok<DateTime, Error>(dt)
                }
                else -> {}
            }
        }
        val timeNanos = dt.time().toNanosecond()
        val sign = NoUnits128.rfrom(dt.date().yearRanged().signum())
        val timeRounded = this.mode.roundByUnitInNanoseconds(timeNanos, this.smallest, increment)
        val days = sign * timeRounded.divCeil(dayLength1)
        val timeNanos1 = timeRounded.remCeil(dayLength1)
        val time = Time.fromNanosecond(timeNanos1.rinto())
        val dateDays = SpanDays.rfrom(dt.date().dayRanged())
        // OK because days is limited by the fact that the length of a day
        // can't be any smaller than 1 second, and the number of nanoseconds in
        // a civil day is capped.
        val daysLen = (dateDays - c(1L)) + days
        // OK because the first day of any month is always valid.
        val start = dt.date().firstOfMonth()
        // `days` should basically always be <= 1, and so `daysLen` should
        // always be at most 1 greater (or less) than where we started. But
        // what if there is a time zone transition that makes 9999-12-31
        // shorter than 24 hours? And we are rounding 9999-12-31? Well, then
        // I guess this could overflow and fail. I suppose it could also fail
        // for really weird time zone data that made the length of a day really
        // short. But even then, you'd need to be close to the boundary of
        // supported datetimes.
        val end =
            when (val tryResult = start.checkedAdd(Span.new().daysRanged(daysLen)).withContext({
                err("adding {days_len} days to {start} failed")
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
        return Result.Ok<DateTime, Error>(DateTime.fromParts(end, time))
    }

    public companion object {
        /**
         * Create a new default configuration for rounding a [DateTime].
         */
        public fun new(): DateTimeRound = DateTimeRound(smallest = Unit.Nanosecond, mode = RoundMode.HalfExpand, increment = 1L)

        public fun default(): DateTimeRound = DateTimeRound.new()

        public fun from(unit: Unit): DateTimeRound = DateTimeRound.default().smallest(unit)

        public fun from(tupleArg0: Pair<Unit, Long>): DateTimeRound {
            val (unit, increment) = tupleArg0
            return DateTimeRound.from(unit).increment(increment)
        }
    }
}

/**
 * A builder for setting the fields on a [DateTime].
 *
 * This builder is constructed via [DateTime.with].
 *
 * # Example
 *
 * The builder ensures one can chain together the individual components of a
 * datetime without it failing at an intermediate step. For example, if you
 * had a date of `2024 - 10 - 31T00: 00: 00` and wanted to change both the day and
 * the month, and each setting was validated independent of the other, you
 * would need to be careful to set the day first and then the month. In some
 * cases, you would need to set the month first and then the day!
 *
 * But with the builder, you can set values in any order:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 *
 * val dt1 = date(2024, 10, 31).at(0, 0, 0, 0)
 * val dt2 = when (val tryResult = dt1.with().month(11).day(30).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(dt2 == date(2024, 11, 30).at(0, 0, 0, 0))
 * val dt11 = date(2024, 4, 30).at(0, 0, 0, 0)
 * val dt21 = when (val tryResult = dt11.with().day(31).month(7).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(dt21 == date(2024, 7, 31).at(0, 0, 0, 0))
 * return Result.Ok(Unit)
 * ```
 */
public open class DateTimeWith(
    public var dateWith: DateWith,
    public var timeWith: TimeWith,
) {
    public open fun clone(): DateTimeWith = DateTimeWith(dateWith, timeWith)

    /**
     * Create a new `DateTime` from the fields set on this configuration.
     *
     * An error occurs when the fields combine to an invalid datetime.
     *
     * For any fields not set on this configuration, the values are taken from
     * the [DateTime] that originally created this configuration. When no
     * values are set, this routine is guaranteed to succeed and will always
     * return the original datetime without modification.
     *
     * # Example
     *
     * This creates a datetime corresponding to the last day in the year at
     * noon:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val dt = date(2023, 1, 1).at(12, 0, 0, 0)
     * check(when (val tryResult = dt.with().dayOfYearNoLeap(365).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2023, 12, 31).at(12, 0, 0, 0))
     * // It also works with leap years for the same input:
     * val dt1 = date(2024, 1, 1).at(12, 0, 0, 0)
     * check(when (val tryResult = dt1.with().dayOfYearNoLeap(365).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 12, 31).at(12, 0, 0, 0))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: error for invalid datetime
     *
     * If the fields combine to form an invalid date, then an error is
     * returned:
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2024, 11, 30).at(15, 30, 0, 0)
     * check(dt.with().day(31).build().isErr())
     * val dt1 = date(2024, 2, 29).at(15, 30, 0, 0)
     * check(dt1.with().year(2023).build().isErr())
     * ```
     */
    public open fun build(): Result<DateTime, Error> {
        val date = when (val tryResult = this.dateWith.build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
        val time = when (val tryResult = this.timeWith.build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
        return Result.Ok<DateTime, Error>(DateTime.fromParts(date, time))
    }

    /**
     * Set the year, month and day fields via the `Date` given.
     *
     * This overrides any previous year, month or day settings.
     *
     * # Example
     *
     * This shows how to create a new datetime with a different date:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val dt1 = date(2005, 11, 5).at(15, 30, 0, 0)
     * val dt2 = when (val tryResult = dt1.with().date(date(2017, 10, 31)).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // The date changes but the time remains the same.
     * check(dt2 == date(2017, 10, 31).at(15, 30, 0, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun date(date: Date): DateTimeWith = this.let { structBase7 -> DateTimeWith(dateWith = date.with(), timeWith = structBase7.timeWith) }

    /**
     * Set the hour, minute, second, millisecond, microsecond and nanosecond
     * fields via the `Time` given.
     *
     * This overrides any previous hour, minute, second, millisecond,
     * microsecond, nanosecond or subsecond nanosecond settings.
     *
     * # Example
     *
     * This shows how to create a new datetime with a different time:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.civil.time
     *
     * val dt1 = date(2005, 11, 5).at(15, 30, 0, 0)
     * val dt2 = when (val tryResult = dt1.with().time(time(23, 59, 59, 123456789)).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // The time changes but the date remains the same.
     * check(dt2 == date(2005, 11, 5).at(23, 59, 59, 123456789))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun time(time: Time): DateTimeWith = this.let { structBase8 -> DateTimeWith(dateWith = structBase8.dateWith, timeWith = time.with()) }

    /**
     * Set the year field on a [DateTime].
     *
     * One can access this value via [DateTime.year].
     *
     * This overrides any previous year settings.
     *
     * # Errors
     *
     * This returns an error when [DateTimeWith.build] is called if the
     * given year is outside the range `- 9999 ..= 9999`. This can also return an
     * error if the resulting date is otherwise invalid.
     *
     * # Example
     *
     * This shows how to create a new datetime with a different year:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val dt1 = date(2005, 11, 5).at(15, 30, 0, 0)
     * check(dt1.year() == 2005)
     * val dt2 = when (val tryResult = dt1.with().year(2007).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt2.year() == 2007)
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: only changing the year can fail
     *
     * For example, while `2024 - 02 - 29T01: 30: 00` is valid,
     * `2023 - 02 - 29T01: 30: 00` is not:
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2024, 2, 29).at(1, 30, 0, 0)
     * check(dt.with().year(2023).build().isErr())
     * ```
     */
    public open fun year(year: Short): DateTimeWith = this.let { structBase9 -> DateTimeWith(dateWith = this.dateWith.year(year), timeWith = structBase9.timeWith) }

    /**
     * Set year of a datetime via its era and its non-negative numeric
     * component.
     *
     * One can access this value via [DateTime.eraYear].
     *
     * # Errors
     *
     * This returns an error when [DateTimeWith.build] is called if the
     * year is outside the range for the era specified. For [Era.Bce], the
     * range is `1 ..= 10000`. For [Era.CE], the range is `1 ..= 9999`.
     *
     * # Example
     *
     * This shows that `CE` years are equivalent to the years used by this
     * crate:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Era
     * import jiff.civil.date
     *
     * val dt1 = date(2005, 11, 5).at(8, 0, 0, 0)
     * check(dt1.year() == 2005)
     * val dt2 = when (val tryResult = dt1.with().eraYear(2007, Era.CE).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt2.year() == 2007)
     * // CE years are always positive and can be at most 9999:
     * check(dt1.with().eraYear(-5, Era.CE).build().isErr())
     * check(dt1.with().eraYear(10000, Era.CE).build().isErr())
     * return Result.Ok(Unit)
     * ```
     *
     * But `BCE` years always correspond to years less than or equal to `0`
     * in this crate:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Era
     * import jiff.civil.date
     *
     * val dt1 = date(-27, 7, 1).at(8, 22, 30, 0)
     * check(dt1.year() == -27)
     * check(dt1.eraYear() == Pair(28, Era.BCE))
     * val dt2 = when (val tryResult = dt1.with().eraYear(509, Era.BCE).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt2.year() == -508)
     * check(dt2.eraYear() == Pair(509, Era.BCE))
     * val dt21 = when (val tryResult = dt1.with().eraYear(10000, Era.BCE).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt21.year() == -9999)
     * check(dt21.eraYear() == Pair(10000, Era.BCE))
     * // BCE years are always positive and can be at most 10000:
     * check(dt1.with().eraYear(-5, Era.BCE).build().isErr())
     * check(dt1.with().eraYear(10001, Era.BCE).build().isErr())
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: overrides `DateTimeWith.year`
     *
     * Setting this option will override any previous `DateTimeWith.year`
     * option:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Era
     * import jiff.civil.date
     *
     * val dt1 = date(2024, 7, 2).at(10, 27, 10, 123)
     * val dt2 = when (val tryResult = dt1.with().year(2000).eraYear(1900, Era.CE).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt2 == date(1900, 7, 2).at(10, 27, 10, 123))
     * return Result.Ok(Unit)
     * ```
     *
     * Similarly, `DateTimeWith.year` will override any previous call to
     * `DateTimeWith.eraYear`:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Era
     * import jiff.civil.date
     *
     * val dt1 = date(2024, 7, 2).at(19, 0, 1, 1)
     * val dt2 = when (val tryResult = dt1.with().eraYear(1900, Era.CE).year(2000).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt2 == date(2000, 7, 2).at(19, 0, 1, 1))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun eraYear(year: Short, era: Era): DateTimeWith = this.let { structBase10 -> DateTimeWith(dateWith = this.dateWith.eraYear(year, era), timeWith = structBase10.timeWith) }

    /**
     * Set the month field on a [DateTime].
     *
     * One can access this value via [DateTime.month].
     *
     * This overrides any previous month settings.
     *
     * # Errors
     *
     * This returns an error when [DateTimeWith.build] is called if the
     * given month is outside the range `1 ..= 12`. This can also return an
     * error if the resulting date is otherwise invalid.
     *
     * # Example
     *
     * This shows how to create a new datetime with a different month:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val dt1 = date(2005, 11, 5).at(18, 3, 59, 123456789)
     * check(dt1.month() == 11)
     * val dt2 = when (val tryResult = dt1.with().month(6).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt2.month() == 6)
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: only changing the month can fail
     *
     * For example, while `2024 - 10 - 31T00: 00: 00` is valid,
     * `2024 - 11 - 31T00: 00: 00` is not:
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2024, 10, 31).at(0, 0, 0, 0)
     * check(dt.with().month(11).build().isErr())
     * ```
     */
    public open fun month(month: Byte): DateTimeWith = this.let { structBase11 -> DateTimeWith(dateWith = this.dateWith.month(month), timeWith = structBase11.timeWith) }

    /**
     * Set the day field on a [DateTime].
     *
     * One can access this value via [DateTime.day].
     *
     * This overrides any previous day settings.
     *
     * # Errors
     *
     * This returns an error when [DateTimeWith.build] is called if the
     * given given day is outside of allowable days for the corresponding year
     * and month fields.
     *
     * # Example
     *
     * This shows some examples of setting the day, including a leap day:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val dt1 = date(2024, 2, 5).at(21, 59, 1, 999)
     * check(dt1.day() == 5)
     * val dt2 = when (val tryResult = dt1.with().day(10).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt2.day() == 10)
     * val dt3 = when (val tryResult = dt1.with().day(29).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt3.day() == 29)
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: changing only the day can fail
     *
     * This shows some examples that will fail:
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt1 = date(2023, 2, 5).at(22, 58, 58, 9999)
     * // 2023 is not a leap year
     * check(dt1.with().day(29).build().isErr())
     * // September has 30 days, not 31.
     * val dt11 = date(2023, 9, 5).at(22, 58, 58, 9999)
     * check(dt11.with().day(31).build().isErr())
     * ```
     */
    public open fun day(day: Byte): DateTimeWith = this.let { structBase12 -> DateTimeWith(dateWith = this.dateWith.day(day), timeWith = structBase12.timeWith) }

    /**
     * Set the day field on a [DateTime] via the ordinal number of a day
     * within a year.
     *
     * When used, any settings for month are ignored since the month is
     * determined by the day of the year.
     *
     * The valid values for `day` are `1 ..= 366`. Note though that `366` is
     * only valid for leap years.
     *
     * This overrides any previous day settings.
     *
     * # Errors
     *
     * This returns an error when [DateTimeWith.build] is called if the
     * given day is outside the allowed range of `1 ..= 366`, or when a value of
     * `366` is given for a non-leap year.
     *
     * # Example
     *
     * This demonstrates that if a year is a leap year, then `60` corresponds
     * to February 29:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val dt = date(2024, 1, 1).at(23, 59, 59, 999999999)
     * check(when (val tryResult = dt.with().dayOfYear(60).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 2, 29).at(23, 59, 59, 999999999))
     * return Result.Ok(Unit)
     * ```
     *
     * But for non-leap years, day 60 is March 1:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val dt = date(2023, 1, 1).at(23, 59, 59, 999999999)
     * check(when (val tryResult = dt.with().dayOfYear(60).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2023, 3, 1).at(23, 59, 59, 999999999))
     * return Result.Ok(Unit)
     * ```
     *
     * And using `366` for a non-leap year will result in an error, since
     * non-leap years only have 365 days:
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2023, 1, 1).at(0, 0, 0, 0)
     * check(dt.with().dayOfYear(366).build().isErr())
     * // The maximal year is not a leap year, so it returns an error too.
     * val dt1 = date(9999, 1, 1).at(0, 0, 0, 0)
     * check(dt1.with().dayOfYear(366).build().isErr())
     * ```
     */
    public open fun dayOfYear(day: Short): DateTimeWith = this.let { structBase13 -> DateTimeWith(dateWith = this.dateWith.dayOfYear(day), timeWith = structBase13.timeWith) }

    /**
     * Set the day field on a [DateTime] via the ordinal number of a day
     * within a year, but ignoring leap years.
     *
     * When used, any settings for month are ignored since the month is
     * determined by the day of the year.
     *
     * The valid values for `day` are `1 ..= 365`. The value `365` always
     * corresponds to the last day of the year, even for leap years. It is
     * impossible for this routine to return a datetime corresponding to
     * February 29.
     *
     * This overrides any previous day settings.
     *
     * # Errors
     *
     * This returns an error when [DateTimeWith.build] is called if the
     * given day is outside the allowed range of `1 ..= 365`.
     *
     * # Example
     *
     * This demonstrates that `60` corresponds to March 1, regardless of
     * whether the year is a leap year or not:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val dt = date(2023, 1, 1).at(23, 59, 59, 999999999)
     * check(when (val tryResult = dt.with().dayOfYearNoLeap(60).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2023, 3, 1).at(23, 59, 59, 999999999))
     * val dt1 = date(2024, 1, 1).at(23, 59, 59, 999999999)
     * check(when (val tryResult = dt1.with().dayOfYearNoLeap(60).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 3, 1).at(23, 59, 59, 999999999))
     * return Result.Ok(Unit)
     * ```
     *
     * And using `365` for any year will always yield the last day of the
     * year:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val dt = date(2023, 1, 1).at(23, 59, 59, 999999999)
     * check(when (val tryResult = dt.with().dayOfYearNoLeap(365).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == dt.lastOfYear())
     * val dt1 = date(2024, 1, 1).at(23, 59, 59, 999999999)
     * check(when (val tryResult = dt1.with().dayOfYearNoLeap(365).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == dt1.lastOfYear())
     * val dt2 = date(9999, 1, 1).at(23, 59, 59, 999999999)
     * check(when (val tryResult = dt2.with().dayOfYearNoLeap(365).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == dt2.lastOfYear())
     * return Result.Ok(Unit)
     * ```
     *
     * A value of `366` is out of bounds, even for leap years:
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val dt = date(2024, 1, 1).at(5, 30, 0, 0)
     * check(dt.with().dayOfYearNoLeap(366).build().isErr())
     * ```
     */
    public open fun dayOfYearNoLeap(day: Short): DateTimeWith = this.let { structBase14 -> DateTimeWith(dateWith = this.dateWith.dayOfYearNoLeap(day), timeWith = structBase14.timeWith) }

    /**
     * Set the hour field on a [DateTime].
     *
     * One can access this value via [DateTime.hour].
     *
     * This overrides any previous hour settings.
     *
     * # Errors
     *
     * This returns an error when [DateTimeWith.build] is called if the
     * given hour is outside the range `0 ..= 23`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val dt1 = time(15, 21, 59, 0).on(2010, 6, 1)
     * check(dt1.hour() == 15)
     * val dt2 = when (val tryResult = dt1.with().hour(3).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt2.hour() == 3)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun hour(hour: Byte): DateTimeWith = this.let { structBase15 -> DateTimeWith(dateWith = structBase15.dateWith, timeWith = this.timeWith.hour(hour)) }

    /**
     * Set the minute field on a [DateTime].
     *
     * One can access this value via [DateTime.minute].
     *
     * This overrides any previous minute settings.
     *
     * # Errors
     *
     * This returns an error when [DateTimeWith.build] is called if the
     * given minute is outside the range `0 ..= 59`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val dt1 = time(15, 21, 59, 0).on(2010, 6, 1)
     * check(dt1.minute() == 21)
     * val dt2 = when (val tryResult = dt1.with().minute(3).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt2.minute() == 3)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun minute(minute: Byte): DateTimeWith = this.let { structBase16 -> DateTimeWith(dateWith = structBase16.dateWith, timeWith = this.timeWith.minute(minute)) }

    /**
     * Set the second field on a [DateTime].
     *
     * One can access this value via [DateTime.second].
     *
     * This overrides any previous second settings.
     *
     * # Errors
     *
     * This returns an error when [DateTimeWith.build] is called if the
     * given second is outside the range `0 ..= 59`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val dt1 = time(15, 21, 59, 0).on(2010, 6, 1)
     * check(dt1.second() == 59)
     * val dt2 = when (val tryResult = dt1.with().second(3).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt2.second() == 3)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun second(second: Byte): DateTimeWith = this.let { structBase17 -> DateTimeWith(dateWith = structBase17.dateWith, timeWith = this.timeWith.second(second)) }

    /**
     * Set the millisecond field on a [DateTime].
     *
     * One can access this value via [DateTime.millisecond].
     *
     * This overrides any previous millisecond settings.
     *
     * Note that this only sets the millisecond component. It does
     * not change the microsecond or nanosecond components. To set
     * the fractional second component to nanosecond precision, use
     * [DateTimeWith.subsecNanosecond].
     *
     * # Errors
     *
     * This returns an error when [DateTimeWith.build] is called if the
     * given millisecond is outside the range `0 ..= 999`, or if both this and
     * [DateTimeWith.subsecNanosecond] are set.
     *
     * # Example
     *
     * This shows the relationship between [DateTime.millisecond] and
     * [DateTime.subsecNanosecond]:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val dt1 = time(15, 21, 35, 0).on(2010, 6, 1)
     * val dt2 = when (val tryResult = dt1.with().millisecond(123).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt2.subsecNanosecond() == 123000000)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun millisecond(millisecond: Short): DateTimeWith = this.let { structBase18 -> DateTimeWith(dateWith = structBase18.dateWith, timeWith = this.timeWith.millisecond(millisecond)) }

    /**
     * Set the microsecond field on a [DateTime].
     *
     * One can access this value via [DateTime.microsecond].
     *
     * This overrides any previous microsecond settings.
     *
     * Note that this only sets the microsecond component. It does
     * not change the millisecond or nanosecond components. To set
     * the fractional second component to nanosecond precision, use
     * [DateTimeWith.subsecNanosecond].
     *
     * # Errors
     *
     * This returns an error when [DateTimeWith.build] is called if the
     * given microsecond is outside the range `0 ..= 999`, or if both this and
     * [DateTimeWith.subsecNanosecond] are set.
     *
     * # Example
     *
     * This shows the relationship between [DateTime.microsecond] and
     * [DateTime.subsecNanosecond]:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val dt1 = time(15, 21, 35, 0).on(2010, 6, 1)
     * val dt2 = when (val tryResult = dt1.with().microsecond(123).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt2.subsecNanosecond() == 123000)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun microsecond(microsecond: Short): DateTimeWith = this.let { structBase19 -> DateTimeWith(dateWith = structBase19.dateWith, timeWith = this.timeWith.microsecond(microsecond)) }

    /**
     * Set the nanosecond field on a [DateTime].
     *
     * One can access this value via [DateTime.nanosecond].
     *
     * This overrides any previous nanosecond settings.
     *
     * Note that this only sets the nanosecond component. It does
     * not change the millisecond or microsecond components. To set
     * the fractional second component to nanosecond precision, use
     * [DateTimeWith.subsecNanosecond].
     *
     * # Errors
     *
     * This returns an error when [DateTimeWith.build] is called if the
     * given nanosecond is outside the range `0 ..= 999`, or if both this and
     * [DateTimeWith.subsecNanosecond] are set.
     *
     * # Example
     *
     * This shows the relationship between [DateTime.nanosecond] and
     * [DateTime.subsecNanosecond]:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val dt1 = time(15, 21, 35, 0).on(2010, 6, 1)
     * val dt2 = when (val tryResult = dt1.with().nanosecond(123).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt2.subsecNanosecond() == 123)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun nanosecond(nanosecond: Short): DateTimeWith = this.let { structBase20 -> DateTimeWith(dateWith = structBase20.dateWith, timeWith = this.timeWith.nanosecond(nanosecond)) }

    /**
     * Set the subsecond nanosecond field on a [DateTime].
     *
     * If you want to access this value on `DateTime`, then use
     * [DateTime.subsecNanosecond].
     *
     * This overrides any previous subsecond nanosecond settings.
     *
     * Note that this sets the entire fractional second component to
     * nanosecond precision, and overrides any individual millisecond,
     * microsecond or nanosecond settings. To set individual components,
     * use [DateTimeWith.millisecond], [DateTimeWith.microsecond] or
     * [DateTimeWith.nanosecond].
     *
     * # Errors
     *
     * This returns an error when [DateTimeWith.build] is called if the
     * given subsecond nanosecond is outside the range `0 ..= 999, 999, 999`,
     * or if both this and one of [DateTimeWith.millisecond],
     * [DateTimeWith.microsecond] or [DateTimeWith.nanosecond] are set.
     *
     * # Example
     *
     * This shows the relationship between constructing a `DateTime` value
     * with subsecond nanoseconds and its individual subsecond fields:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val dt1 = time(15, 21, 35, 0).on(2010, 6, 1)
     * val dt2 = when (val tryResult = dt1.with().subsecNanosecond(123456789).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt2.millisecond() == 123)
     * check(dt2.microsecond() == 456)
     * check(dt2.nanosecond() == 789)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun subsecNanosecond(subsecNanosecond: Int): DateTimeWith = this.let { structBase21 -> DateTimeWith(dateWith = structBase21.dateWith, timeWith = this.timeWith.subsecNanosecond(subsecNanosecond)) }

    public companion object {
        public fun new(original: DateTime): DateTimeWith = DateTimeWith(dateWith = original.date().with(), timeWith = original.time().with())
    }
}
