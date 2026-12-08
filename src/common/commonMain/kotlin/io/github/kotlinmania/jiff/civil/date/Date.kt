// port-lint: source civil/date.rs
package io.github.kotlinmania.jiff.civil.date

import io.github.kotlinmania.jiff.civil.Era
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.civil.isoweekdate.ISOWeekDate
import io.github.kotlinmania.jiff.civil.time.Time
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
import io.github.kotlinmania.jiff.fmt.temporal.DEFAULT_DATETIME_PRINTER
import io.github.kotlinmania.jiff.shared.posix.toDate
import io.github.kotlinmania.jiff.shared.util.itime.IDate
import io.github.kotlinmania.jiff.shared.util.itime.IEpochDay
import io.github.kotlinmania.jiff.shared.util.itime.isLeapYear
import io.github.kotlinmania.jiff.signedduration.SignedDuration
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.SpanRound
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.tz.db.db
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.libm.signum
import io.github.kotlinmania.jiff.util.rangeint.Composite
import io.github.kotlinmania.jiff.util.rangeint.RInto
import io.github.kotlinmania.jiff.util.rangeint.Ri16
import io.github.kotlinmania.jiff.util.rangeint.Ri32
import io.github.kotlinmania.jiff.util.rangeint.Ri8
import io.github.kotlinmania.jiff.util.rangeint.composite
import io.github.kotlinmania.jiff.util.rangeint.toRint
import io.github.kotlinmania.jiff.util.rangeint.transpose
import io.github.kotlinmania.jiff.util.rangeint.uncomposite
import io.github.kotlinmania.jiff.util.round.mode.RoundMode
import io.github.kotlinmania.jiff.util.t.Day
import io.github.kotlinmania.jiff.util.t.ISOYear
import io.github.kotlinmania.jiff.util.t.MONTHS_PER_YEAR
import io.github.kotlinmania.jiff.util.t.Month
import io.github.kotlinmania.jiff.util.t.NANOS_PER_CIVIL_DAY
import io.github.kotlinmania.jiff.util.t.NoUnits16
import io.github.kotlinmania.jiff.util.t.NoUnits32
import io.github.kotlinmania.jiff.util.t.Sign
import io.github.kotlinmania.jiff.util.t.SpanDays
import io.github.kotlinmania.jiff.util.t.SpanMonths
import io.github.kotlinmania.jiff.util.t.SpanWeeks
import io.github.kotlinmania.jiff.util.t.SpanYears
import io.github.kotlinmania.jiff.util.t.UnixEpochDay
import io.github.kotlinmania.jiff.util.t.Year
import io.github.kotlinmania.jiff.util.t.YearBCE
import io.github.kotlinmania.jiff.util.t.YearCE
import io.github.kotlinmania.jiff.util.t.c
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.core.cmp.Ordering
import io.github.kotlinmania.rustlang.core.cmp.Ordering.Equal
import io.github.kotlinmania.rustlang.core.cmp.Ordering.Greater
import io.github.kotlinmania.rustlang.core.cmp.Ordering.Less
import io.github.kotlinmania.rustlang.core.cmp.cmp
import io.github.kotlinmania.rustlang.core.convert.AsRef
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.num.checkedMul
import io.github.kotlinmania.rustlang.core.num.checkedSub
import io.github.kotlinmania.rustlang.core.num.divCeil
import io.github.kotlinmania.rustlang.core.num.saturatingAdd
import io.github.kotlinmania.rustlang.core.ops.arith.Add
import io.github.kotlinmania.rustlang.core.ops.arith.AddAssign
import io.github.kotlinmania.rustlang.core.ops.arith.Sub
import io.github.kotlinmania.rustlang.core.ops.arith.SubAssign
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.getUnchecked
import io.github.kotlinmania.rustlang.core.time.Duration as UnsignedDuration

/**
 * A representation of a civil date in the Gregorian calendar.
 *
 * A `Date` value corresponds to a triple of year, month and day. Every `Date`
 * value is guaranteed to be a valid Gregorian calendar date. For example,
 * both `2023 - 02 - 29` and `2023 - 11 - 31` are invalid and cannot be represented by
 * a `Date`.
 *
 * # Civil dates
 *
 * A `Date` value behaves without regard to daylight saving time or time
 * zones in general. When doing arithmetic on dates with spans defined in
 * units of time (such as with [Date.checkedAdd]), days are considered to
 * always be precisely `86, 400` seconds long.
 *
 * # Parsing and printing
 *
 * The `Date` type provides convenient trait implementations of
 * [std.str.FromStr] and [std.fmt.Display]:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.Date
 *
 * val date: Date = when (val tryResult = "2024-06-19".parse(Date.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(date.toString() == "2024-06-19")
 * return Result.Ok(Unit)
 * ```
 *
 * A civil `Date` can also be parsed from something that _contains_ a date,
 * but with perhaps other data (such as an offset or time zone):
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.Date
 *
 * val date: Date = when (val tryResult = "2024-06-19T15:22:45-04[America/NewYork]".parse(Date.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(date.toString() == "2024-06-19")
 * return Result.Ok(Unit)
 * ```
 *
 * For more information on the specific format supported, see the
 * [`fmt.temporal`](fmt.temporal) module documentation.
 *
 * # Default value
 *
 * For convenience, this type implements the `Default` trait. Its default
 * value corresponds to `0000 - 01 - 01`. One can also access this value via the
 * `Date.ZERO` constant.
 *
 * # Comparisons
 *
 * The `Date` type provides both `Eq` and `Ord` trait implementations to
 * facilitate easy comparisons. When a date `d1` occurs before a date `d2`,
 * then `d1<d2`. For example:
 *
 * ```kotlin
 * import jiff.civil.date
 *
 * val d1 = date(2024, 3, 11)
 * val d2 = date(2025, 1, 31)
 * check(d1 < d2)
 * ```
 *
 * # Arithmetic
 *
 * This type provides routines for adding and subtracting spans of time, as
 * well as computing the span of time between two `Date` values.
 *
 * For adding or subtracting spans of time, one can use any of the following
 * routines:
 *
 * * [Date.checkedAdd] or [Date.checkedSub] for checked arithmetic.
 * * [Date.saturatingAdd] or [Date.saturatingSub] for saturating
 * arithmetic.
 *
 * Additionally, checked arithmetic is available via the `Add` and `Sub`
 * trait implementations. When the result overflows, a panic occurs.
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.civil.date
 *
 * val start = date(2024, 2, 25)
 * val oneWeekLater = start + 1.weeks()
 * check(oneWeekLater == date(2024, 3, 3))
 * ```
 *
 * One can compute the span of time between two dates using either
 * [Date.until] or [Date.since]. It's also possible to subtract two
 * `Date` values directly via a `Sub` trait implementation:
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.civil.date
 *
 * val date1 = date(2024, 3, 3)
 * val date2 = date(2024, 2, 25)
 * check(date1 - date2 == 7.days().fieldwise())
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
 * val date1 = date(2024, 5, 3)
 * val date2 = date(2024, 2, 25)
 * check(when (val tryResult = date1.since(Pair(Unit.Year, date2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 2.months().days(7).fieldwise())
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
 * import jiff.civil.DateDifference
 * import jiff.civil.date
 *
 * val date1 = date(2024, 5, 15)
 * val date2 = date(2024, 2, 25)
 * check(when (val tryResult = date1.since(DateDifference.new(date2).smallest(Unit.Month).largest(Unit.Year))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 2.months().fieldwise())
 * // `DateDifference` uses truncation as a rounding mode by default,
 * // but you can set the rounding mode to break ties away from zero:
 * check(when (val tryResult = date1.since(DateDifference.new(date2).smallest(Unit.Month).largest(Unit.Year).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 3.months().fieldwise())
 * return Result.Ok(Unit)
 * ```
 *
 * # Rounding
 *
 * Rounding dates is currently not supported. If you want this functionality,
 * please participate in the [issue tracking its support][add-date-rounding].
 *
 * [add-date-rounding]: https://github.com/BurntSushi/jiff/issues/1
 */
public open class Date(
    internal var year: Year,
    internal var month: Month,
    internal var day: Day,
) : Add<Span, Date>, AddAssign<Span>, Sub<Span, Date>, SubAssign<Span> {
    public open fun clone(): Date = Date(year, month, day)

    /**
     * Create a builder for constructing a `Date` from the fields of this
     * date.
     *
     * See the methods on [DateWith] for the different ways one can set the
     * fields of a new `Date`.
     *
     * # Example
     *
     * The builder ensures one can chain together the individual components
     * of a date without it failing at an intermediate step. For example,
     * if you had a date of `2024 - 10 - 31` and wanted to change both the day
     * and the month, and each setting was validated independent of the other,
     * you would need to be careful to set the day first and then the month.
     * In some cases, you would need to set the month first and then the day!
     *
     * But with the builder, you can set values in any order:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val d1 = date(2024, 10, 31)
     * val d2 = when (val tryResult = d1.with().month(11).day(30).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(d2 == date(2024, 11, 30))
     * val d11 = date(2024, 4, 30)
     * val d21 = when (val tryResult = d11.with().day(31).month(7).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(d21 == date(2024, 7, 31))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun with(): DateWith = DateWith.new(this)

    /**
     * Returns the year for this date.
     *
     * The value returned is guaranteed to be in the range `- 9999 ..= 9999`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val d1 = date(2024, 3, 9)
     * check(d1.year() == 2024)
     * val d2 = date(-2024, 3, 9)
     * check(d2.year() == -2024)
     * val d3 = date(0, 3, 9)
     * check(d3.year() == 0)
     * ```
     */
    public open fun year(): Short = this.yearRanged().get()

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
     * val d = date(2024, 10, 3)
     * check(d.eraYear() == Pair(2024, Era.CE))
     * val d1 = date(1, 10, 3)
     * check(d1.eraYear() == Pair(1, Era.CE))
     * val d2 = date(0, 10, 3)
     * check(d2.eraYear() == Pair(1, Era.BCE))
     * val d3 = date(-1, 10, 3)
     * check(d3.eraYear() == Pair(2, Era.BCE))
     * val d4 = date(-10, 10, 3)
     * check(d4.eraYear() == Pair(11, Era.BCE))
     * val d5 = date(-9999, 10, 3)
     * check(d5.eraYear() == Pair(10000, Era.BCE))
     * ```
     */
    public open fun eraYear(): Pair<Short, Era> {
        val year = this.yearRanged()
        return if (year >= 1) {
            Pair(year.get(), Era.CE)
        } else {
            // We specifically ensure our min/max bounds on `Year` always leave
            // room in its representation to add or subtract 1, so this will
            // never fail.
            val year1 = -YearBCE.rfrom(year.min(c(0L)))
            val eraYear = year1 + c(1L)
            Pair(eraYear.get(), Era.Bce)
        }
    }

    /**
     * Returns the month for this date.
     *
     * The value returned is guaranteed to be in the range `1 ..= 12`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val d1 = date(2024, 3, 9)
     * check(d1.month() == 3)
     * ```
     */
    public open fun month(): Byte = this.monthRanged().get()

    /**
     * Returns the day for this date.
     *
     * The value returned is guaranteed to be in the range `1 ..= 31`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val d1 = date(2024, 2, 29)
     * check(d1.day() == 29)
     * ```
     */
    public open fun day(): Byte = this.dayRanged().get()

    /**
     * Returns the weekday corresponding to this date.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * // The Unix epoch was on a Thursday.
     * val d1 = date(1970, 1, 1)
     * check(d1.weekday() == Weekday.Thursday)
     * // One can also get the weekday as an offset in a variety of schemes.
     * check(d1.weekday().toMondayZeroOffset() == 3)
     * check(d1.weekday().toMondayOneOffset() == 4)
     * check(d1.weekday().toSundayZeroOffset() == 4)
     * check(d1.weekday().toSundayOneOffset() == 5)
     * ```
     */
    public open fun weekday(): Weekday = Weekday.fromIweekday(this.toIdateConst().weekday())

    /**
     * Returns the ordinal day of the year that this date resides in.
     *
     * For leap years, this always returns a value in the range `1 ..= 366`.
     * Otherwise, the value is in the range `1 ..= 365`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val d = date(2006, 8, 24)
     * check(d.dayOfYear() == 236)
     * val d1 = date(2023, 12, 31)
     * check(d1.dayOfYear() == 365)
     * val d2 = date(2024, 12, 31)
     * check(d2.dayOfYear() == 366)
     * ```
     */
    public open fun dayOfYear(): Short {
        val DAYS_BY_MONTH_NO_LEAP: ShortArray = shortArrayOf(0, 0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334, 365)
        val DAYS_BY_MONTH_LEAP: ShortArray = shortArrayOf(0, 0, 31, 60, 91, 121, 152, 182, 213, 244, 274, 305, 335, 366)
        val TABLES: List<ShortArray> = listOf(DAYS_BY_MONTH_NO_LEAP, DAYS_BY_MONTH_LEAP)
        return (TABLES[(if (this.inLeapYear()) 1 else 0)][this.month().toInt()] + this.day().toShort()).toShort()
    }

    /**
     * Returns the ordinal day of the year that this date resides in, but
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
     * val d = date(2006, 8, 24)
     * check(d.dayOfYearNoLeap() == 236)
     * val d1 = date(2023, 12, 31)
     * check(d1.dayOfYearNoLeap() == 365)
     * val d2 = date(2024, 12, 31)
     * check(d2.dayOfYearNoLeap() == 365)
     * val d3 = date(2024, 2, 29)
     * check(d3.dayOfYearNoLeap() == null)
     * ```
     */
    public open fun dayOfYearNoLeap(): Short? {
        var days = this.dayOfYear()
        if (this.inLeapYear()) {
            // day=60 is Feb 29
            if (days == 60.toShort()) {
                return null
            } else if (days > 60.toShort()) {
                days -= 1
            }
        }
        return days
    }

    /**
     * Returns the first date of the month that this date resides in.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val d = date(2024, 2, 29)
     * check(d.firstOfMonth() == date(2024, 2, 1))
     * ```
     */
    public open fun firstOfMonth(): Date = Date.newRangedUnchecked(this.yearRanged(), this.monthRanged(), c(1L).rinto())

    /**
     * Returns the last date of the month that this date resides in.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val d = date(2024, 2, 5)
     * check(d.lastOfMonth() == date(2024, 2, 29))
     * ```
     */
    public open fun lastOfMonth(): Date {
        val maxDay = this.daysInMonthRanged()
        return Date.newRangedUnchecked(this.yearRanged(), this.monthRanged(), maxDay)
    }

    /**
     * Returns the total number of days in the the month in which this date
     * resides.
     *
     * This is guaranteed to always return one of the following values,
     * depending on the year and the month: 28, 29, 30 or 31.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val d = date(2024, 2, 10)
     * check(d.daysInMonth() == 29)
     * val d1 = date(2023, 2, 10)
     * check(d1.daysInMonth() == 28)
     * val d2 = date(2024, 8, 15)
     * check(d2.daysInMonth() == 31)
     * ```
     */
    public open fun daysInMonth(): Byte = this.daysInMonthRanged().get()

    /**
     * Returns the first date of the year that this date resides in.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val d = date(2024, 2, 29)
     * check(d.firstOfYear() == date(2024, 1, 1))
     * ```
     */
    public open fun firstOfYear(): Date = Date.newRangedUnchecked(this.yearRanged(), c(1L).rinto(), c(1L).rinto())

    /**
     * Returns the last date of the year that this date resides in.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val d = date(2024, 2, 5)
     * check(d.lastOfYear() == date(2024, 12, 31))
     * ```
     */
    public open fun lastOfYear(): Date = Date.newRangedUnchecked(this.yearRanged(), c(12L).rinto(), c(31L).rinto())

    /**
     * Returns the total number of days in the the year in which this date
     * resides.
     *
     * This is guaranteed to always return either `365` or `366`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val d = date(2024, 7, 10)
     * check(d.daysInYear() == 366)
     * val d1 = date(2023, 7, 10)
     * check(d1.daysInYear() == 365)
     * ```
     */
    public open fun daysInYear(): Short =
        if (this.inLeapYear()) {
            366
        } else {
            365
        }

    /**
     * Returns true if and only if the year in which this date resides is a
     * leap year.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * check(date(2024, 1, 1).inLeapYear())
     * check(!date(2023, 12, 31).inLeapYear())
     * ```
     */
    public open fun inLeapYear(): Boolean = isLeapYear(this.yearRanged().get())

    /**
     * Returns the date immediately following this one.
     *
     * # Errors
     *
     * This returns an error when this date is the maximum value.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Date
     * import jiff.civil.date
     *
     * val d = date(2024, 2, 28)
     * check(when (val tryResult = d.tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 2, 29))
     * // The max doesn't have a tomorrow.
     * check(Date.MAX.tomorrow().isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun tomorrow(): Result<Date, Error> {
        if (this.day() >= 28.toByte() && this.day() == this.daysInMonth()) {
            if (this.month() == 12.toByte()) {
                val year = when (val tryResult = this.yearRanged().tryCheckedAdd("year", c(1L))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
                val month = Ri8.newUnchecked(1)
                val day = Ri8.newUnchecked(1)
                return Result.Ok<Date, Error>(Date.newRangedUnchecked(year, month, day))
            }
            val year1 = this.yearRanged()
            val month1 = Ri8.newUnchecked(this.month() + 1.toByte())
            val day1 = Ri8.newUnchecked(1)
            return Result.Ok<Date, Error>(Date.newRangedUnchecked(year1, month1, day1))
        }
        val year2 = this.yearRanged()
        val month2 = this.monthRanged()
        val day2 = Ri8.newUnchecked(this.day() + 1.toByte())
        return Result.Ok<Date, Error>(Date.newRangedUnchecked(year2, month2, day2))
    }

    /**
     * Returns the date immediately preceding this one.
     *
     * # Errors
     *
     * This returns an error when this date is the minimum value.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Date
     * import jiff.civil.date
     *
     * val d = date(2024, 3, 1)
     * check(when (val tryResult = d.yesterday()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 2, 29))
     * // The min doesn't have a yesterday.
     * check(Date.MIN.yesterday().isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun yesterday(): Result<Date, Error> {
        if (this.day() == 1.toByte()) {
            if (this.month() == 1.toByte()) {
                val year = when (val tryResult = this.yearRanged().tryCheckedSub("year", c(1L))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
                val month = Ri8.newUnchecked(12)
                val day = Ri8.newUnchecked(31)
                return Result.Ok<Date, Error>(Date.newRangedUnchecked(year, month, day))
            }
            val year1 = this.yearRanged()
            val month1 = Ri8.newUnchecked(this.month() - 1.toByte())
            val day1 = daysInMonth(year1, month1)
            return Result.Ok<Date, Error>(Date.newRangedUnchecked(year1, month1, day1))
        }
        val year2 = this.yearRanged()
        val month2 = this.monthRanged()
        val day2 = Ri8.newUnchecked(this.day() - 1.toByte())
        return Result.Ok<Date, Error>(Date.newRangedUnchecked(year2, month2, day2))
    }

    /**
     * Returns the "nth" weekday from the beginning or end of the month in
     * which this date resides.
     *
     * The `nth` parameter can be positive or negative. A positive value
     * computes the "nth" weekday from the beginning of the month. A negative
     * value computes the "nth" weekday from the end of the month. So for
     * example, use `- 1` to "find the last weekday" in this date's month.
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
     * val month = date(2017, 3, 1)
     * val secondFriday = when (val tryResult = month.nthWeekdayOfMonth(2, Weekday.Friday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(secondFriday == date(2017, 3, 10))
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
     * val month = date(2024, 3, 1)
     * val lastThursday = when (val tryResult = month.nthWeekdayOfMonth(-1, Weekday.Thursday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(lastThursday == date(2024, 3, 28))
     * val secondLastThursday = when (val tryResult = month.nthWeekdayOfMonth(-2, Weekday.Thursday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(secondLastThursday == date(2024, 3, 21))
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
     * val month = date(2024, 3, 25)
     * val fourthMonday = when (val tryResult = month.nthWeekdayOfMonth(4, Weekday.Monday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(fourthMonday == date(2024, 3, 25))
     * // There is no 5th Monday.
     * check(month.nthWeekdayOfMonth(5, Weekday.Monday).isErr())
     * // Same goes for counting backwards.
     * check(month.nthWeekdayOfMonth(-5, Weekday.Monday).isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun nthWeekdayOfMonth(nth: Byte, weekday: Weekday): Result<Date, Error> {
        val weekday1 = weekday.toIweekday()
        val idate = when (val tryResult = this.toIdate().map({ x -> x.nthWeekdayOfMonth(nth, weekday1) }).transpose().mapErr({ Error.shared(it) })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
        return Result.Ok<Date, Error>(Date.fromIdate(idate))
    }

    /**
     * Returns the "nth" weekday from this date, not including itself.
     *
     * The `nth` parameter can be positive or negative. A positive value
     * computes the "nth" weekday starting at the day after this date and
     * going forwards in time. A negative value computes the "nth" weekday
     * starting at the day before this date and going backwards in time.
     *
     * For example, if this date's weekday is a Sunday and the first Sunday is
     * asked for (that is, `date.nthWeekday(1, Weekday.Sunday)`), then the
     * result is a week from this date corresponding to the following Sunday.
     *
     * # Errors
     *
     * This returns an error when `nth` is `0`, or if it would otherwise
     * result in a date that overflows the minimum/maximum values of `Date`.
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
     * val d = date(2024, 3, 10)
     * check(d.weekday() == Weekday.Sunday)
     * // The first next Monday is tomorrow!
     * val nextMonday = when (val tryResult = d.nthWeekday(1, Weekday.Monday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(nextMonday == date(2024, 3, 11))
     * // But the next Sunday is a week away, because this doesn't
     * // include the current weekday.
     * val nextSunday = when (val tryResult = d.nthWeekday(1, Weekday.Sunday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(nextSunday == date(2024, 3, 17))
     * // "not this Thursday, but next Thursday"
     * val nextNextThursday = when (val tryResult = d.nthWeekday(2, Weekday.Thursday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(nextNextThursday == date(2024, 3, 21))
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
     * val d = date(2024, 3, 10)
     * check(d.weekday() == Weekday.Sunday)
     * // "last Saturday" was yesterday!
     * val lastSaturday = when (val tryResult = d.nthWeekday(-1, Weekday.Saturday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(lastSaturday == date(2024, 3, 9))
     * // "last Sunday" was a week ago.
     * val lastSunday = when (val tryResult = d.nthWeekday(-1, Weekday.Sunday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(lastSunday == date(2024, 3, 3))
     * // "not last Thursday, but the one before"
     * val prevPrevThursday = when (val tryResult = d.nthWeekday(-2, Weekday.Thursday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(prevPrevThursday == date(2024, 2, 29))
     * return Result.Ok(Unit)
     * ```
     *
     * This example shows that overflow results in an error in either
     * direction:
     *
     * ```kotlin
     * import jiff.civil.Date
     * import jiff.civil.Weekday
     *
     * val d = Date.MAX
     * check(d.weekday() == Weekday.Friday)
     * check(d.nthWeekday(1, Weekday.Saturday).isErr())
     * val d1 = Date.MIN
     * check(d1.weekday() == Weekday.Monday)
     * check(d1.nthWeekday(-1, Weekday.Sunday).isErr())
     * ```
     *
     * # Example: the start of Israeli summer time
     *
     * Israeli law says (at present, as of 2024-03-11) that DST or "summer
     * time" starts on the Friday before the last Sunday in March. We can find
     * that date using both `nthWeekday` and [Date.nthWeekdayOfMonth]:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * val march = date(2024, 3, 1)
     * val lastSunday = when (val tryResult = march.nthWeekdayOfMonth(-1, Weekday.Sunday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val dstStartsOn = when (val tryResult = lastSunday.nthWeekday(-1, Weekday.Friday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dstStartsOn == date(2024, 3, 29))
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
     * val d = date(2024, 3, 15)
     * // For weeks starting with Sunday.
     * val startOfWeek = when (val tryResult = when (val tryResult = d.tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.nthWeekday(-1, Weekday.Sunday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(startOfWeek == date(2024, 3, 10))
     * // For weeks starting with Monday.
     * val startOfWeek1 = when (val tryResult = when (val tryResult = d.tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.nthWeekday(-1, Weekday.Monday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(startOfWeek1 == date(2024, 3, 11))
     * return Result.Ok(Unit)
     * ```
     *
     * In the above example, we first get the date after the current one
     * because `nthWeekday` does not consider itself when counting. This
     * works as expected even at the boundaries of a week:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * // The start of the week.
     * val d = date(2024, 3, 10)
     * val startOfWeek = when (val tryResult = when (val tryResult = d.tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.nthWeekday(-1, Weekday.Sunday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(startOfWeek == date(2024, 3, 10))
     * // The end of the week.
     * val d1 = date(2024, 3, 16)
     * val startOfWeek1 = when (val tryResult = when (val tryResult = d1.tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.nthWeekday(-1, Weekday.Sunday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(startOfWeek1 == date(2024, 3, 10))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun nthWeekday(nth: Int, weekday: Weekday): Result<Date, Error> {
        // ref: http://howardhinnant.github.io/dateAlgorithms.html#nextWeekday
        val nth1 = when (val tryResult = SpanWeeks.tryNew("nth weekday", nth)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
        return if (nth1 == 0) {
            err(err("nth weekday cannot be `0`"))
        } else if (nth1 > 0) {
            val nth2 = nth1.max(c(1L))
            val weekdayDiff = weekday.sinceRanged(this.weekday().next())
            val diff = (nth2 - c(1L)) * c(7L) + weekdayDiff
            val start = when (val tryResult = this.tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }.toUnixEpochDay()
            val end = when (val tryResult = start.tryCheckedAdd("days", diff)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
            Result.Ok<Date, Error>(Date.fromUnixEpochDay(end))
        } else {
            val nth3: SpanWeeks = nth1.min(c(-1L)).abs()
            val weekdayDiff1 = this.weekday().previous().sinceRanged(weekday)
            val diff1 = (nth3 - c(1L)) * c(7L) + weekdayDiff1
            val start1 = when (val tryResult = this.yesterday()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }.toUnixEpochDay()
            val end1 = when (val tryResult = start1.tryCheckedSub("days", diff1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
            Result.Ok<Date, Error>(Date.fromUnixEpochDay(end1))
        }
    }

    /**
     * Construct an [ISO 8601 week date] from this Gregorian date.
     *
     * The [ISOWeekDate] type describes itself in more detail, but in
     * brief, the ISO week date calendar system eschews months in favor of
     * weeks.
     *
     * The minimum and maximum values of an `ISOWeekDate` correspond
     * precisely to the minimum and maximum values of a `Date`. Therefore,
     * converting between them is lossless and infallible.
     *
     * This routine is equivalent to [ISOWeekDate.fromDate].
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
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * val weekdate = date(1995, 1, 1).isoWeekDate()
     * check(weekdate.year() == 1994)
     * check(weekdate.week() == 52)
     * check(weekdate.weekday() == Weekday.Sunday)
     * val weekdate1 = date(1996, 12, 31).isoWeekDate()
     * check(weekdate1.year() == 1997)
     * check(weekdate1.week() == 1)
     * check(weekdate1.weekday() == Weekday.Tuesday)
     * val weekdate2 = date(2019, 12, 30).isoWeekDate()
     * check(weekdate2.year() == 2020)
     * check(weekdate2.week() == 1)
     * check(weekdate2.weekday() == Weekday.Monday)
     * val weekdate3 = date(2024, 3, 9).isoWeekDate()
     * check(weekdate3.year() == 2024)
     * check(weekdate3.week() == 10)
     * check(weekdate3.weekday() == Weekday.Saturday)
     * val weekdate4 = Date.MIN.isoWeekDate()
     * check(weekdate4.year() == -9999)
     * check(weekdate4.week() == 1)
     * check(weekdate4.weekday() == Weekday.Monday)
     * val weekdate5 = Date.MAX.isoWeekDate()
     * check(weekdate5.year() == 9999)
     * check(weekdate5.week() == 52)
     * check(weekdate5.weekday() == Weekday.Friday)
     * ```
     */
    public open fun isoWeekDate(): ISOWeekDate {
        val days = NoUnits32.rfrom(this.toUnixEpochDay())
        val year = NoUnits32.rfrom(this.yearRanged())
        val weekStart =
            NoUnits32.vary(listOf(days, year), { param0 ->
                var weekStart = NoUnits32.rfrom(isoWeekStartFromYear(year))
                if (days < weekStart) {
                    weekStart = NoUnits32.rfrom(isoWeekStartFromYear(year - c(1L)))
                } else {
                    val nextYearWeekStart = NoUnits32.rfrom(isoWeekStartFromYear(year + c(1L)))
                    if (days >= nextYearWeekStart) {
                        weekStart = nextYearWeekStart
                    }
                }
                weekStart
            })
        val weekday = Weekday.fromIweekday(IEpochDay(epochDay = days.get()).weekday())
        val week = ((days - weekStart) / c(7L)) + c(1L)
        val unixEpochDay = weekStart + NoUnits32.rfrom(Weekday.Thursday.sinceRanged(Weekday.Monday))
        val year1 = Date.fromUnixEpochDay(unixEpochDay.rinto()).yearRanged()
        return ISOWeekDate.newRanged(year1, week, weekday).expect("all Dates infallibly convert to ISOWeekDates")
    }

    /**
     * Converts a civil date to a [Zoned] datetime by adding the given
     * time zone and setting the clock time to midnight.
     *
     * This is a convenience function for
     * `date.toDatetime(midnight).inTz(name)`. See [DateTime.toZoned]
     * for more details. Note that ambiguous datetimes are handled in the
     * same way as `DateTime.toZoned`.
     *
     * # Errors
     *
     * This returns an error when the given time zone name could not be found
     * in the default time zone database.
     *
     * This also returns an error if this date could not be represented as
     * a timestamp. This can occur in some cases near the minimum and maximum
     * boundaries of a `Date`.
     *
     * # Example
     *
     * This is a simple example of converting a civil date (a "wall" or
     * "local" or "naive" date) to a precise instant in time that is aware of
     * its time zone:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 6, 20).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.toString() == "2024-06-20T00:00:00-04:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: dealing with ambiguity
     *
     * Since a [Zoned] corresponds to a precise instant in time (to
     * nanosecond precision) and a `Date` can be many possible such instants,
     * this routine chooses one for this date: the first one, or midnight.
     *
     * Interestingly, some regions implement their daylight saving time
     * transitions at midnight. This means there are some places in the world
     * where, once a year, midnight does not exist on their clocks. As a
     * result, it's possible for the datetime string representing a [Zoned]
     * to be something other than midnight. For example:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 3, 10).inTz("Cuba")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.toString() == "2024-03-10T01:00:00-04:00[Cuba]")
     * return Result.Ok(Unit)
     * ```
     *
     * Since this uses
     * [`Disambiguation.Compatible`](tz.Disambiguation.Compatible),
     * and since that also chooses the "later" time in a forward transition,
     * it follows that the date of the returned `Zoned` will always match
     * this civil date. (Unless there is a pathological time zone with a 24+
     * hour transition forward.)
     *
     * But if a different disambiguation strategy is used, even when only
     * dealing with standard one hour transitions, the date returned can be
     * different:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz.TimeZone
     *
     * val tz = when (val tryResult = TimeZone.get("Cuba")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val dt = date(2024, 3, 10).at(0, 0, 0, 0)
     * val zdt = when (val tryResult = tz.toAmbiguousZoned(dt).earlier()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.toString() == "2024-03-09T23:00:00-05:00[Cuba]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun inTz(timeZoneName: String): Result<Zoned, Error> {
        val tz = when (val tryResult = db().get(timeZoneName)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        return this.toZoned(tz)
    }

    /**
     * Converts a civil datetime to a [Zoned] datetime by adding the given
     * [TimeZone] and setting the clock time to midnight.
     *
     * This is a convenience function for
     * `date.toDatetime(midnight).toZoned(tz)`. See [DateTime.toZoned]
     * for more details. Note that ambiguous datetimes are handled in the same
     * way as `DateTime.toZoned`.
     *
     * In the common case of a time zone being represented as a name string,
     * like `Australia / Tasmania`, consider using [Date.inTz]
     * instead.
     *
     * # Errors
     *
     * This returns an error if this date could not be represented as a
     * timestamp. This can occur in some cases near the minimum and maximum
     * boundaries of a `Date`.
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
     * import jiff.tz.offset
     *
     * val tz = offset(-4).toTimeZone()
     * val zdt = when (val tryResult = date(2024, 6, 20).toZoned(tz)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // A time zone annotation is still included in the printable version
     * // of the Zoned value, but it is fixed to a particular offset.
     * check(zdt.toString() == "2024-06-20T00:00:00-04:00[-04:00]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun toZoned(tz: TimeZone): Result<Zoned, Error> = DateTime.from(this).toZoned(tz)

    /**
     * Given a [Time], this constructs a [DateTime] value with its time
     * component equal to this time.
     *
     * This is a convenience function for [DateTime.fromParts].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.DateTime
     * import jiff.civil.date
     * import jiff.civil.time
     *
     * val date = date(2010, 3, 14)
     * val time = time(2, 30, 0, 0)
     * check(DateTime.fromParts(date, time) == date.toDatetime(time))
     * ```
     */
    public open fun toDatetime(time: Time): DateTime = DateTime.fromParts(this, time)

    /**
     * A convenience function for constructing a [DateTime] from this date
     * at the time given by its components.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * check(date(2010, 3, 14).at(2, 30, 0, 0).toString() == "2010-03-14T02:30:00")
     * ```
     *
     * One can also flip the order by making use of [Time.on]:
     *
     * ```kotlin
     * import jiff.civil.time
     *
     * check(time(2, 30, 0, 0).on(2010, 3, 14).toString() == "2010-03-14T02:30:00")
     * ```
     */
    public open fun at(hour: Byte, minute: Byte, second: Byte, subsecNanosecond: Int): DateTime = DateTime.fromParts(this, Time.constant(hour, minute, second, subsecNanosecond))

    /**
     * Add the given span of time to this date. If the sum would overflow the
     * minimum or maximum date values, then an error is returned.
     *
     * This operation accepts three different duration types: [Span],
     * [SignedDuration] or [std.time.Duration]. This is achieved via
     * `From` trait implementations for the [DateArithmetic] type.
     *
     * # Properties
     *
     * When adding a [Span] duration, this routine is _not_ reversible
     * because some additions may be ambiguous. For example, adding `1 month`
     * to the date `2024 - 03 - 31` will produce `2024 - 04 - 30` since April has only
     * 30 days in a month. Conversely, subtracting `1 month` from `2024 - 04 - 30`
     * will produce `2024 - 03 - 30`, which is not the date we started with.
     *
     * If spans of time are limited to units of days (or less), then this
     * routine _is_ reversible. This also implies that all operations with
     * a [SignedDuration] or a [std.time.Duration] are reversible.
     *
     * # Errors
     *
     * If the span added to this date would result in a date that exceeds the
     * range of a `Date`, then this will return an error.
     *
     * # Examples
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
     * val d = date(2024, 3, 31)
     * check(when (val tryResult = d.checkedAdd(1.months())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 4, 30))
     * // Adding two months gives us May 31, not May 30.
     * val d1 = date(2024, 3, 31)
     * check(when (val tryResult = d1.checkedAdd(2.months())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 5, 31))
     * // Any time in the span that does not exceed a day is ignored.
     * val d2 = date(2024, 3, 31)
     * check(when (val tryResult = d2.checkedAdd(23.hours())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 3, 31))
     * // But if the time exceeds a day, that is accounted for!
     * val d3 = date(2024, 3, 31)
     * check(when (val tryResult = d3.checkedAdd(28.hours())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 4, 1))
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
     * val d = date(2024, 3, 31)
     * check(d + 1.months() == date(2024, 4, 30))
     * ```
     *
     * # Example: negative spans are supported
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val d = date(2024, 3, 31)
     * check(when (val tryResult = d.checkedAdd(-1.months())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 2, 29))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: error on overflow
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val d = date(2024, 3, 31)
     * check(d.checkedAdd(9000.years()).isErr())
     * check(d.checkedAdd(-19000.years()).isErr())
     * ```
     *
     * # Example: adding absolute durations
     *
     * This shows how to add signed and unsigned absolute durations to a
     * `Date`. Only whole numbers of days are considered. Since this is a
     * civil date unaware of time zones, days are always 24 hours.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.civil.date
     *
     * val d = date(2024, 2, 29)
     * val dur = SignedDuration.fromHours(24)
     * check(when (val tryResult = d.checkedAdd(dur)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 3, 1))
     * check(when (val tryResult = d.checkedAdd(-dur)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 2, 28))
     * // Any leftover time is truncated. That is, only
     * // whole days from the duration are considered.
     * val dur1 = Duration.fromSecs((24 * 60 * 60) + (23 * 60 * 60))
     * check(when (val tryResult = d.checkedAdd(dur1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 3, 1))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun checkedAdd(duration: DateArithmetic): Result<Date, Error> {
        val duration1: DateArithmetic = duration
        return duration1.checkedAdd(this)
    }

    public open fun checkedAddSpan(span: Span): Result<Date, Error> {
        if (span.isZero()) {
            return Result.Ok<Date, Error>(this)
        }
        if (span.units().containsOnly(Unit.Day)) {
            val spanDays = span.getDaysRanged()
            return if (spanDays == -1) {
                this.yesterday()
            } else if (spanDays == 1) {
                this.tomorrow()
            } else {
                val epochDays = this.toUnixEpochDay()
                val days = when (val tryResult = epochDays.tryCheckedAdd("days", Ri32.rfrom(span.getDaysRanged()))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
                Result.Ok<Date, Error>(Date.fromUnixEpochDay(days))
            }
        }
        val (month, years) = monthAddOverflowing(this.month, span.getMonthsRanged())
        val year = when (val tryResult = when (val tryResult = this.year.tryCheckedAdd("years", years)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }.tryCheckedAdd("years", span.getYearsRanged())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
        val date = Date.constrainRanged(year, month, this.day)
        val epochDays1 = date.toUnixEpochDay()
        var days1 = when (val tryResult = when (val tryResult = epochDays1.tryCheckedAdd("days", c(7L) * Ri32.rfrom(span.getWeeksRanged()))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }.tryCheckedAdd("days", Ri32.rfrom(span.getDaysRanged()))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
        if (!span.units().onlyTime().isEmpty()) {
            val timeDays = span.onlyLower(Unit.Day).toInvariantNanoseconds().divCeil(NANOS_PER_CIVIL_DAY)
            days1 = when (val tryResult = days1.tryCheckedAdd("time", timeDays)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
        }
        return Result.Ok<Date, Error>(Date.fromUnixEpochDay(days1))
    }

    public open fun checkedAddDuration(duration: SignedDuration): Result<Date, Error> {
        // OK because 24!=(-1,0).
        return when (val matchVal = duration.asHours() / 24L) {
            0L -> Result.Ok<Date, Error>(this)
            -1L -> this.yesterday()
            1L -> this.tomorrow()
            else -> {
                val days = matchVal
                val days1 =
                    when (val tryResult = Ri32.tryNew("days", days).withContext({
                        err("{days} computed from duration {duration:?} overflows Jiff's datetime limits")
                    })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
                val days2 = when (val tryResult = this.toUnixEpochDay().tryCheckedAdd("days", days1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
                Result.Ok<Date, Error>(Date.fromUnixEpochDay(days2))
            }
        }
    }

    /**
     * This routine is identical to [Date.checkedAdd] with the duration
     * negated.
     *
     * # Errors
     *
     * This has the same error conditions as [Date.checkedAdd].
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
     * val d = date(2024, 2, 29)
     * check(when (val tryResult = d.checkedSub(1.year())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2023, 2, 28))
     * val dur = SignedDuration.fromHours(24)
     * check(when (val tryResult = d.checkedSub(dur)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 2, 28))
     * val dur1 = Duration.fromSecs(24 * 60 * 60)
     * check(when (val tryResult = d.checkedSub(dur1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 2, 28))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun checkedSub(duration: DateArithmetic): Result<Date, Error> {
        val duration1: DateArithmetic = duration
        return duration1.checkedNeg()?.let({ da -> da.checkedAdd(this) })
    }

    /**
     * This routine is identical to [Date.checkedAdd], except the
     * result saturates on overflow. That is, instead of overflow, either
     * [Date.Min] or [Date.Max] is returned.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import jiff.civil.Date
     * import jiff.civil.date
     *
     * val d = date(2024, 3, 31)
     * check(Date.MAX == d.saturatingAdd(9000.years()))
     * check(Date.MIN == d.saturatingAdd(-19000.years()))
     * check(Date.MAX == d.saturatingAdd(SignedDuration.MAX))
     * check(Date.MIN == d.saturatingAdd(SignedDuration.MIN))
     * check(Date.MAX == d.saturatingAdd(Duration.MAX))
     * ```
     */
    public open fun saturatingAdd(duration: DateArithmetic): Date {
        val duration1: DateArithmetic = duration
        return (this.checkedAdd(duration1) ?: run {
            if (duration1.isNegative()) {
                Date.MIN
            } else {
                Date.MAX
            }
        })
    }

    /**
     * This routine is identical to [Date.saturatingAdd] with the span
     * parameter negated.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import jiff.civil.Date
     * import jiff.civil.date
     *
     * val d = date(2024, 3, 31)
     * check(Date.MIN == d.saturatingSub(19000.years()))
     * check(Date.MAX == d.saturatingSub(-9000.years()))
     * check(Date.MIN == d.saturatingSub(SignedDuration.MAX))
     * check(Date.MAX == d.saturatingSub(SignedDuration.MIN))
     * check(Date.MIN == d.saturatingSub(Duration.MAX))
     * ```
     */
    public open fun saturatingSub(duration: DateArithmetic): Date {
        val duration1: DateArithmetic = duration
        val duration2 = when (val tryResult = duration1.checkedNeg()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Date.MIN }
        return this.saturatingAdd(duration2)
    }

    /**
     * Returns a span representing the elapsed time from this date until
     * the given `other` date.
     *
     * When `other` occurs before this date, then the span returned will be
     * negative.
     *
     * Depending on the input provided, the span returned is rounded. It may
     * also be balanced up to bigger units than the default. By default, the
     * span returned is balanced such that the biggest and smallest possible
     * unit is days.
     *
     * This operation is configured by providing a [DateDifference]
     * value. Since this routine accepts anything that implements
     * `Into<DateDifference>`, once can pass a `Date` directly. One
     * can also pass a `(Unit, Date)`, where `Unit` is treated as
     * [DateDifference.largest].
     *
     * # Properties
     *
     * It is guaranteed that if the returned span is subtracted from `other`,
     * and if no rounding is requested, and if the largest unit request is at
     * most `Unit.Day`, then the original date will be returned.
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
     * An error can occur if `DateDifference` is misconfigured. For example,
     * if the smallest unit provided is bigger than the largest unit.
     *
     * It is guaranteed that if one provides a date with the default
     * [DateDifference] configuration, then this routine will never fail.
     *
     * # Examples
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val earlier = date(2006, 8, 24)
     * val later = date(2019, 1, 31)
     * check(when (val tryResult = earlier.until(later)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 4543.days().fieldwise())
     * // Flipping the dates is fine, but you'll get a negative span.
     * val earlier1 = date(2006, 8, 24)
     * val later1 = date(2019, 1, 31)
     * check(when (val tryResult = later1.until(earlier1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == -4543.days().fieldwise())
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: using bigger units
     *
     * This example shows how to expand the span returned to bigger units.
     * This makes use of a `From<(Unit, Date)> for DateDifference` trait
     * implementation.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.date
     *
     * val d1 = date(1995, 12, 7)
     * val d2 = date(2019, 1, 31)
     * // The default limits durations to using "days" as the biggest unit.
     * val span = when (val tryResult = d1.until(d2)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span.toString() == "P8456D")
     * // But we can ask for units all the way up to years.
     * val span1 = when (val tryResult = d1.until(Pair(Unit.Year, d2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1.toString() == "P23Y1M24D")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: rounding the result
     *
     * This shows how one might find the difference between two dates and
     * have the result rounded to the nearest month.
     *
     * In this case, we need to hand-construct a [DateDifference]
     * in order to gain full configurability.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.DateDifference
     * import jiff.civil.date
     *
     * val d1 = date(1995, 12, 7)
     * val d2 = date(2019, 2, 6)
     * val span = when (val tryResult = d1.until(DateDifference.from(d2).smallest(Unit.Month))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span == 277.months().fieldwise())
     * // Or even include years to make the span a bit more comprehensible.
     * val span1 = when (val tryResult = d1.until(DateDifference.from(d2).smallest(Unit.Month).largest(Unit.Year))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Notice that we are one day shy of 23y2m. Rounding spans computed
     * // between dates uses truncation by default.
     * check(span1 == 23.years().months(1).fieldwise())
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: units biggers than days inhibit reversibility
     *
     * If you ask for units bigger than days, then adding the span
     * returned to the `other` date is not guaranteed to result in the
     * original date. For example:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.date
     *
     * val d1 = date(2024, 3, 2)
     * val d2 = date(2024, 5, 1)
     * val span = when (val tryResult = d1.until(Pair(Unit.Month, d2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span == 1.month().days(29).fieldwise())
     * val maybeOriginal = when (val tryResult = d2.checkedSub(span)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Not the same as the original datetime!
     * check(maybeOriginal == date(2024, 3, 3))
     * // But in the default configuration, days are always the biggest unit
     * // and reversibility is guaranteed.
     * val span1 = when (val tryResult = d1.until(d2)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1 == 60.days().fieldwise())
     * val isOriginal = when (val tryResult = d2.checkedSub(span1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(isOriginal == d1)
     * return Result.Ok(Unit)
     * ```
     *
     * This occurs because spans are added as if by adding the biggest units
     * first, and then the smaller units. Because months vary in length,
     * their meaning can change depending on how the span is added. In this
     * case, adding one month to `2024 - 03 - 02` corresponds to 31 days, but
     * subtracting one month from `2024 - 05 - 01` corresponds to 30 days.
     */
    public open fun until(other: DateDifference): Result<Span, Error> {
        val args: DateDifference = other
        val span = when (val tryResult = args.untilWithLargestUnit(this)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return if (args.roundingMayChangeSpan()) {
            span.round(args.round.relative(this))
        } else {
            Result.Ok<Span, Error>(span)
        }
    }

    /**
     * This routine is identical to [Date.until], but the order of the
     * parameters is flipped.
     *
     * # Errors
     *
     * This has the same error conditions as [Date.until].
     *
     * # Example
     *
     * This routine can be used via the `-` operator. Since the default
     * configuration is used and because a `Span` can represent the difference
     * between any two possible dates, it will never panic.
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val earlier = date(2006, 8, 24)
     * val later = date(2019, 1, 31)
     * check(later - earlier == 4543.days().fieldwise())
     * // Equivalent to:
     * check(later.since(earlier).unwrap() == 4543.days().fieldwise())
     * ```
     */
    public open fun since(other: DateDifference): Result<Span, Error> {
        val args: DateDifference = other
        val span = -when (val tryResult = args.untilWithLargestUnit(this)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return if (args.roundingMayChangeSpan()) {
            span.round(args.round.relative(this))
        } else {
            Result.Ok<Span, Error>(span)
        }
    }

    /**
     * Returns an absolute duration representing the elapsed time from this
     * date until the given `other` date.
     *
     * When `other` occurs before this date, then the duration returned will
     * be negative.
     *
     * Unlike [Date.until], this returns a duration corresponding to a
     * 96-bit integer of nanoseconds between two dates. In this case of
     * computing durations between civil dates where all days are assumed to
     * be 24 hours long, the duration returned will always be divisible by
     * 24 hours. (That is, `24 * 60 * 60 * 1_000_000_000` nanoseconds.)
     *
     * # Fallibility
     *
     * This routine never panics or returns an error. Since there are no
     * configuration options that can be incorrectly provided, no error is
     * possible when calling this routine. In contrast, [Date.until] can
     * return an error in some cases due to misconfiguration. But like this
     * routine, [Date.until] never panics or returns an error in its
     * default configuration.
     *
     * # When should I use this versus [Date.until]?
     *
     * See the type documentation for [SignedDuration] for the section on
     * when one should use [Span] and when one should use `SignedDuration`.
     * In short, use `Span` (and therefore `Date.until`) unless you have a
     * specific reason to do otherwise.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.civil.date
     *
     * val earlier = date(2006, 8, 24)
     * val later = date(2019, 1, 31)
     * check(earlier.durationUntil(later) == SignedDuration.fromHours(4543 * 24))
     * ```
     *
     * # Example: difference with [Date.until]
     *
     * The main difference between this routine and `Date.until` is that the
     * latter can return units other than a 96-bit integer of nanoseconds.
     * While a 96-bit integer of nanoseconds can be converted into other
     * units like hours, this can only be done for uniform units. (Uniform
     * units are units for which each individual unit always corresponds to
     * the same elapsed time regardless of the datetime it is relative to.)
     * This can't be done for units like years, months or days without a
     * relative date.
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
     * val d1 = date(2024, 1, 1)
     * val d2 = date(2025, 4, 1)
     * val span = when (val tryResult = d1.until(Pair(Unit.Year, d2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span == 1.year().months(3).fieldwise())
     * val duration = d1.durationUntil(d2)
     * check(duration == SignedDuration.fromHours(456 * 24))
     * // There's no way to extract years or months from the signed
     * // duration like one might extract hours (because every hour
     * // is the same length). Instead, you actually have to convert
     * // it to a span and then balance it by providing a relative date!
     * val options = SpanRound.new().largest(Unit.Year).relative(d1)
     * val span1 = when (val tryResult = when (val tryResult = Span.tryFrom(duration)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.round(options)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1 == 1.year().months(3).fieldwise())
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: getting an unsigned duration
     *
     * If you're looking to find the duration between two dates as a
     * [std.time.Duration], you'll need to use this method to get a
     * [SignedDuration] and then convert it to a `std.time.Duration`:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.civil.date
     *
     * val d1 = date(2024, 7, 1)
     * val d2 = date(2024, 8, 1)
     * val duration = when (val tryResult = Duration.tryFrom(d1.durationUntil(d2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(duration == Duration.fromSecs(31 * 24 * 60 * 60))
     * // Note that unsigned durations cannot represent all
     * // possible differences! If the duration would be negative,
     * // then the conversion fails:
     * check(Duration.tryFrom(d2.durationUntil(d1)).isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun durationUntil(other: Date): SignedDuration = SignedDuration.dateUntil(this, other)

    /**
     * This routine is identical to [Date.durationUntil], but the order of
     * the parameters is flipped.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.civil.date
     *
     * val earlier = date(2006, 8, 24)
     * val later = date(2019, 1, 31)
     * check(later.durationSince(earlier) == SignedDuration.fromHours(4543 * 24))
     * ```
     */
    public open fun durationSince(other: Date): SignedDuration = SignedDuration.dateUntil(other, this)

    /**
     * Return an iterator of periodic dates determined by the given span.
     *
     * The given span may be negative, in which case, the iterator will move
     * backwards through time. The iterator won't stop until either the span
     * itself overflows, or it would otherwise exceed the minimum or maximum
     * `Date` value.
     *
     * # Example: Halloween day of the week
     *
     * As a kid, I always hoped for Halloween to fall on a weekend. With this
     * program, we can print the day of the week for all Halloweens in the
     * 2020s.
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * val start = date(2020, 10, 31)
     * val halloweenDaysOfWeek = Vec.new()
     * for (halloween in start.series(1.years()).take(10)) {
     *     halloweenDaysOfWeek.push(Pair(halloween.year(), halloween.weekday()))
     * }
     * check(halloweenDaysOfWeek == Vec.from(listOf(Pair(2020, Weekday.Saturday), Pair(2021, Weekday.Sunday), Pair(2022, Weekday.Monday), Pair(2023, Weekday.Tuesday), Pair(2024, Weekday.Thursday), Pair(2025, Weekday.Friday), Pair(2026, Weekday.Saturday), Pair(2027, Weekday.Sunday), Pair(2028, Weekday.Tuesday), Pair(2029, Weekday.Wednesday))))
     * ```
     *
     * # Example: how many times do I mow the lawn in a year?
     *
     * I mow the lawn about every week and a half from the beginning of May
     * to the end of October. About how many times will I mow the lawn in
     * 2024?
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val start = date(2024, 5, 1)
     * val end = date(2024, 10, 31)
     * val mows = start.series(1.weeks().days(3).hours(12)).takeWhile({ d -> d <= end }).count()
     * check(mows == 18)
     * ```
     *
     * # Example: a period less than a day
     *
     * Using a period less than a day works, but since this type exists at the
     * granularity of a day, some dates may be repeated.
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.Date
     * import jiff.civil.date
     *
     * val start = date(2024, 3, 11)
     * val everyFiveHours: Vec<Date, Global> = Vec.from(start.series(15.hours()).take(7).toList())
     * check(everyFiveHours == Vec.from(listOf(date(2024, 3, 11), date(2024, 3, 11), date(2024, 3, 12), date(2024, 3, 12), date(2024, 3, 13), date(2024, 3, 14), date(2024, 3, 14))))
     * ```
     *
     * # Example: finding the most recent Friday the 13th
     *
     * When did the most recent Friday the 13th occur?
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * val start = date(2024, 3, 13)
     * var found = null
     * for (date in start.series(-1.months())) {
     *     if (date.weekday() == Weekday.Friday) {
     *         found = date
     *         break
     *     }
     * }
     * check(found == date(2023, 10, 13))
     * ```
     */
    public open fun series(period: Span): DateSeries = DateSeries(start = this, period = period, step = 0L)

    /**
     * Parsing and formatting using a "printf"-style API.
     */
    /**
     * Formats this civil date according to the given `format`.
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
     * This example shows how to format a civil date:
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val date = date(2024, 7, 15)
     * val string = date.strftime("%Y-%m-%d is a %A").toString()
     * check(string == "2024-07-15 is a Monday")
     * ```
     */
    public open fun strftime(format: List<UByte>): Display = Display(fmt = format, tm = BrokenDownTime.from((this)))

    /**
     * Internal APIs using ranged integers.
     */
    public open fun yearRanged(): Year = this.year

    public open fun monthRanged(): Month = this.month

    public open fun dayRanged(): Day = this.day

    public open fun daysInMonthRanged(): Day = daysInMonth(this.yearRanged(), this.monthRanged())

    public open fun untilDaysRanged(other: Date): SpanDays {
        if (this == other) {
            return c(0L).rinto()
        }
        val start = this.toUnixEpochDay()
        val end = other.toUnixEpochDay()
        return (end - start).rinto()
    }

    public open fun toUnixEpochDay(): UnixEpochDay = this.toIdate().map({ x -> x.toEpochDay().epochDay }).toRint()

    public open fun toIdate(): Composite<IDate> = composite(year, this, year, month, this, month, day, this, day, IDate, year, month, day)

    public open fun toIdateConst(): IDate = IDate(year = this.year.getUnchecked(), month = this.month.getUnchecked(), day = this.day.getUnchecked())

    public open fun eq(other: Date): Boolean {
        // We roll our own PartialEq impl so that we call `get` on the
        // underlying ranged integer. This forces bugs in boundary conditions
        // to result in panics when `debugAssertions` is enabled.
        return this.day.get() == other.day.get() && this.month.get() == other.month.get() && this.year.get() == other.year.get()
    }

    public open fun cmp(other: Date): Ordering = Triple(this.year.get(), this.month.get(), this.day.get()).cmp(Triple(other.year.get(), other.month.get(), other.day.get()))

    public open fun partialCmp(other: Date): Ordering? = this.cmp(other)

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = run { f.append((this).toString()); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }

    public open fun fmtDisplay(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = DEFAULT_DATETIME_PRINTER.printDate(this, StdFmtWrite(f)).mapErr({ io.github.kotlinmania.rustlang.core.fmt.Error() })

    /**
     * Adds a span of time to a date.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Date.checkedAdd].
     */
    public override fun add(rhs: Span): Date = (this.checkedAdd(rhs) ?: error("adding span to date overflowed"))

    /**
     * Adds a span of time to a date in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Date.checkedAdd].
     */
    public override fun addAssign(rhs: Span) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    /**
     * Subtracts a span of time from a date.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Date.checkedSub].
     */
    public override fun sub(rhs: Span): Date = (this.checkedSub(rhs) ?: error("subing span to date overflowed"))

    /**
     * Subtracts a span of time from a date in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Date.checkedSub].
     */
    public override fun subAssign(rhs: Span) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    /**
     * Computes the span of time between two dates.
     *
     * This will return a negative span when the date being subtracted is greater.
     *
     * Since this uses the default configuration for calculating a span between
     * two date (no rounding and largest units is days), this will never panic or
     * fail in any way.
     *
     * To configure the largest unit or enable rounding, use [Date.since].
     */
    public override fun sub(rhs: Date): Span = this.since(rhs).expect("since never fails when given Date")

    /**
     * Adds a signed duration of time to a date.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Date.checkedAdd].
     */
    public override fun add(rhs: SignedDuration): Date = (this.checkedAdd(rhs) ?: error("adding signed duration to date overflowed"))

    /**
     * Adds a signed duration of time to a date in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Date.checkedAdd].
     */
    public override fun addAssign(rhs: SignedDuration) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    /**
     * Subtracts a signed duration of time from a date.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Date.checkedSub].
     */
    public override fun sub(rhs: SignedDuration): Date = (this.checkedSub(rhs) ?: error("subing signed duration to date overflowed"))

    /**
     * Subtracts a signed duration of time from a date in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Date.checkedSub].
     */
    public override fun subAssign(rhs: SignedDuration) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    /**
     * Adds an unsigned duration of time to a date.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Date.checkedAdd].
     */
    public override fun add(rhs: UnsignedDuration): Date = (this.checkedAdd(rhs) ?: error("adding unsigned duration to date overflowed"))

    /**
     * Adds an unsigned duration of time to a date in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Date.checkedAdd].
     */
    public override fun addAssign(rhs: UnsignedDuration) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    /**
     * Subtracts an unsigned duration of time from a date.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Date.checkedSub].
     */
    public override fun sub(rhs: UnsignedDuration): Date = (this.checkedSub(rhs) ?: error("subing unsigned duration to date overflowed"))

    /**
     * Subtracts an unsigned duration of time from a date in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Date.checkedSub].
     */
    public override fun subAssign(rhs: UnsignedDuration) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    public open operator fun compareTo(other: Date): Int = when (this.cmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; Ordering.Equal -> 0 }

    public override operator fun plus(rhs: Span): Date = this.add(rhs)

    public override operator fun minus(rhs: Span): Date = this.sub(rhs)

    public override operator fun minus(rhs: Date): Span = this.sub(rhs)

    public override operator fun plus(rhs: SignedDuration): Date = this.add(rhs)

    public override operator fun minus(rhs: SignedDuration): Date = this.sub(rhs)

    public override operator fun plus(rhs: UnsignedDuration): Date = this.add(rhs)

    public override operator fun minus(rhs: UnsignedDuration): Date = this.sub(rhs)

    public companion object {
        /**
         * The minimum representable Gregorian date.
         *
         * The minimum is chosen such that any [`Timestamp`](Timestamp)
         * combined with any valid time zone offset can be infallibly converted to
         * this type. This means that the minimum `Timestamp` is guaranteed to be
         * bigger than the minimum `Date`.
         */
        public val MIN: Date = Date.constant((-9999).toShort(), 1, 1)

        /**
         * The maximum representable Gregorian date.
         *
         * The maximum is chosen such that any [`Timestamp`](Timestamp)
         * combined with any valid time zone offset can be infallibly converted to
         * this type. This means that the maximum `Timestamp` is guaranteed to be
         * smaller than the maximum `Date`.
         */
        public val MAX: Date = Date.constant(9999, 12, 31)

        /**
         * The first day of the zeroth year.
         *
         * This is guaranteed to be equivalent to `Date.default()`.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.civil.Date
         *
         * check(Date.ZERO == Date.default())
         * ```
         */
        public val ZERO: Date = Date.constant(0, 1, 1)

        /**
         * Creates a new `Date` value from its component year, month and day
         * values.
         *
         * To set the component values of a date after creating it, use
         * [DateWith] via [Date.with] to build a new [Date] from the fields
         * of an existing date.
         *
         * # Errors
         *
         * This returns an error when the given year-month-day does not
         * correspond to a valid date. Namely, all of the following must be
         * true:
         *
         * * The year must be in the range `- 9999 ..= 9999`.
         * * The month must be in the range `1 ..= 12`.
         * * The day must be at least `1` and must be at most the number of days
         * in the corresponding month. So for example, `2024 - 02 - 29` is valid but
         * `2023 - 02 - 29` is not.
         *
         * # Example
         *
         * This shows an example of a valid date:
         *
         * ```kotlin
         * import jiff.civil.Date
         *
         * val d = Date.new(2024, 2, 29).unwrap()
         * check(d.year() == 2024)
         * check(d.month() == 2)
         * check(d.day() == 29)
         * ```
         *
         * This shows an example of an invalid date:
         *
         * ```kotlin
         * import jiff.civil.Date
         *
         * check(Date.new(2023, 2, 29).isErr())
         * ```
         */
        public fun new(year: Short, month: Byte, day: Byte): Result<Date, Error> {
            val year1 = when (val tryResult = Ri16.tryNew("year", year)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
            val month1 = when (val tryResult = Ri8.tryNew("month", month)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
            val day1 = when (val tryResult = Ri8.tryNew("day", day)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
            return Date.newRanged(year1, month1, day1)
        }

        /**
         * Creates a new `Date` value in a `const` context.
         *
         * # Panics
         *
         * This routine panics when [Date.new] would return an error. That is,
         * when the given year-month-day does not correspond to a valid date.
         * Namely, all of the following must be true:
         *
         * * The year must be in the range `- 9999 ..= 9999`.
         * * The month must be in the range `1 ..= 12`.
         * * The day must be at least `1` and must be at most the number of days
         * in the corresponding month. So for example, `2024 - 02 - 29` is valid but
         * `2023 - 02 - 29` is not.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.civil.Date
         *
         * val d = Date.constant(2024, 2, 29)
         * check(d.year() == 2024)
         * check(d.month() == 2)
         * check(d.day() == 29)
         * ```
         */
        public fun constant(year: Short, month: Byte, day: Byte): Date {
            if (!Ri16.contains(year)) {
                error("invalid year")
            }
            if (!Ri8.contains(month)) {
                error("invalid month")
            }
            if (day > io.github.kotlinmania.jiff.shared.util.itime.daysInMonth(year, month)) {
                error("invalid day")
            }
            val year1 = Ri16.newUnchecked(year)
            val month1 = Ri8.newUnchecked(month)
            val day1 = Ri8.newUnchecked(day)
            return Date(year = year1, month = month1, day = day1)
        }

        /**
         * Construct a Gregorian date from an [ISO 8601 week date].
         *
         * The [ISOWeekDate] type describes itself in more detail, but in
         * breif, the ISO week date calendar system eschews months in favor of
         * weeks.
         *
         * The minimum and maximum values of an `ISOWeekDate` correspond
         * precisely to the minimum and maximum values of a `Date`. Therefore,
         * converting between them is lossless and infallible.
         *
         * This routine is equivalent to [ISOWeekDate.date]. It is also
         * available via a `From<ISOWeekDate>` trait implementation for `Date`.
         *
         * [ISO 8601 week date]: https://en.wikipedia.org/wiki/IsoWeekDate
         *
         * # Example
         *
         * This shows a number of examples demonstrating the conversion from an
         * ISO 8601 week date to a Gregorian date.
         *
         * ```kotlin
         * import jiff.civil.Date
         * import jiff.civil.ISOWeekDate
         * import jiff.civil.Weekday
         * import jiff.civil.date
         *
         * val weekdate = ISOWeekDate.new(1994, 52, Weekday.Sunday).unwrap()
         * val d = Date.fromIsoWeekDate(weekdate)
         * check(d == date(1995, 1, 1))
         * val weekdate1 = ISOWeekDate.new(1997, 1, Weekday.Tuesday).unwrap()
         * val d1 = Date.fromIsoWeekDate(weekdate1)
         * check(d1 == date(1996, 12, 31))
         * val weekdate2 = ISOWeekDate.new(2020, 1, Weekday.Monday).unwrap()
         * val d2 = Date.fromIsoWeekDate(weekdate2)
         * check(d2 == date(2019, 12, 30))
         * val weekdate3 = ISOWeekDate.new(2024, 10, Weekday.Saturday).unwrap()
         * val d3 = Date.fromIsoWeekDate(weekdate3)
         * check(d3 == date(2024, 3, 9))
         * val weekdate4 = ISOWeekDate.new(9999, 52, Weekday.Friday).unwrap()
         * val d4 = Date.fromIsoWeekDate(weekdate4)
         * check(d4 == date(9999, 12, 31))
         * ```
         */
        public fun fromIsoWeekDate(weekdate: ISOWeekDate): Date {
            var days = isoWeekStartFromYear(weekdate.yearRanged())
            val year = NoUnits16.rfrom(weekdate.yearRanged())
            val week = NoUnits16.rfrom(weekdate.weekRanged())
            val weekday = NoUnits16.rfrom(weekdate.weekday().toMondayZeroOffsetRanged())
            val (week1, weekday1) =
                NoUnits16.varyMany(listOf(year, week, weekday), { param0 ->
                    // This is weird, but because the max ISO week date is actually
                    // 9999-W52-4, we need to explicitly cap our maximum computed
                    // values here. This is only required because the maximums of
                    // each component of an ISO week date combine to represent an
                    // out-of-bounds Gregorian date.
                    //
                    // Note that this is purely done at the service of ranged
                    // integers. Otherwise, our ranged integers will compute a
                    // max value bigger than what can really occur, and then panic.
                    // So we use these caps to say, "no range integer, it truly
                    // won't exceed 9999-W52-4."
                    if (year == 9999) {
                        if (week >= 52) {
                            listOf(week.min(c(52L)), weekday.min(c(4L)))
                        } else {
                            listOf(week, weekday)
                        }
                    } else {
                        listOf(week, weekday)
                    }
                })
            days += (Ri32.rfrom(week1) - c(1L)) * c(7L)
            days += weekday1
            return Date.fromUnixEpochDay(days)
        }

        /**
         * Parses a civil date in `input` matching the given `format`.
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
         * construct a civil date. For example, if an offset wasn't parsed.
         *
         * # Example
         *
         * This example shows how to parse a civil date:
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.civil.Date
         *
         * // Parse an American date with a two-digit year.
         * val date = when (val tryResult = Date.strptime("%m/%d/%y", "7/14/24")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(date.toString() == "2024-07-14")
         * return Result.Ok(Unit)
         * ```
         */
        public fun strptime(format: AsRef<List<UByte>>, input: AsRef<List<UByte>>): Result<Date, Error> = parse(format, input).andThen({ tm -> tm.toDate() })

        public fun newRanged(year: RInto<Year>, month: RInto<Month>, day: RInto<Day>): Result<Date, Error> {
            val (year1, month1, day1) = Triple(year.rinto(), month.rinto(), day.rinto())
            if (day1 > 28) {
                val maxDay = daysInMonth(year1, month1)
                if (day1 > maxDay) {
                    return err(day1.toErrorWithBounds("day", 1, maxDay))
                }
            }
            return Result.Ok<Date, Error>(Date.newRangedUnchecked(year1, month1, day1))
        }

        public fun newRangedUnchecked(year: Year, month: Month, day: Day): Date = Date(year = year, month = month, day = day)

        public fun constrainRanged(year: RInto<Year>, month: RInto<Month>, day: RInto<Day>): Date {
            val day1 = day
            var (year1, month1, day2) = Triple(year.rinto(), month.rinto(), day1.rinto())
            day2 = saturateDayInMonth(year1, month1, day2)
            return Date(year = year1, month = month1, day = day2)
        }

        public fun fromUnixEpochDay(epochDay: UnixEpochDay): Date {
            val epochDay1 = composite(epochDay, IEpochDay, epochDay)
            return Date.fromIdate(epochDay1.map({ x -> x.toDate() }))
        }

        public fun fromIdate(idate: Composite<IDate>): Date {
            val (year, month, day) = uncomposite(idate, c, c, year, c, month, c, day)
            return Date(year = year.toRint(), month = month.toRint(), day = day.toRint())
        }

        public fun fromIdateConst(idate: IDate): Date = Date(year = Ri16.newUnchecked(idate.year), month = Ri8.newUnchecked(idate.month), day = Ri8.newUnchecked(idate.day))

        public fun default(): Date = Date.ZERO

        public fun fromStr(string: String): Result<Date, Error> = DEFAULT_DATETIME_PARSER.parseDate(string)

        public fun from(weekdate: ISOWeekDate): Date = Date.fromIsoWeekDate(weekdate)

        public fun from(dt: DateTime): Date = dt.date()

        public fun from(zdt: Zoned): Date = zdt.datetime().date()

        public fun fromZoned(zdt: Zoned): Date = zdt.datetime().date()
    }
}

/**
 * An iterator over periodic dates, created by [Date.series].
 *
 * It is exhausted when the next value would exceed a [Span] or [Date]
 * value.
 */
public open class DateSeries(
    public var start: Date,
    public var period: Span,
    public var step: Long,
) : Iterable<Date> {
    override fun iterator(): Iterator<Date> = object : AbstractIterator<Date>() {
        override fun computeNext() {
            when (val v = this@DateSeries.next()) {
                null -> done()
                else -> setNext(v)
            }
        }
    }

    public open fun clone(): DateSeries = DateSeries(start, period, step)

    public open fun next(): Date? {
        val span = (this.period.checkedMul(this.step).ok() ?: return null)
        this.step = (this.step.checkedAdd(1L) ?: return null)
        val date = (this.start.checkedAdd(span).ok() ?: return null)
        return date
    }

    public companion object
}

/**
 * Options for [Date.checkedAdd] and [Date.checkedSub].
 *
 * This type provides a way to ergonomically add one of a few different
 * duration types to a [Date].
 *
 * The main way to construct values of this type is with its `From` trait
 * implementations:
 *
 * * `From<Span> for DateArithmetic` adds (or subtracts) the given span to the
 * receiver date.
 * * `From<SignedDuration> for DateArithmetic` adds (or subtracts)
 * the given signed duration to the receiver date.
 * * `From<std.time.Duration> for DateArithmetic` adds (or subtracts)
 * the given unsigned duration to the receiver date.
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
 * val d = date(2024, 2, 29)
 * check(when (val tryResult = d.checkedAdd(1.year())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2025, 2, 28))
 * check(when (val tryResult = d.checkedAdd(SignedDuration.fromHours(24))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 3, 1))
 * check(when (val tryResult = d.checkedAdd(Duration.fromSecs(24 * 60 * 60))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 3, 1))
 * return Result.Ok(Unit)
 * ```
 */
public open class DateArithmetic(
    public var duration: Duration,
) {
    public open fun clone(): DateArithmetic = DateArithmetic(duration)

    public open fun checkedAdd(date: Date): Result<Date, Error> {
        return when (val matchVal = when (val tryResult = this.duration.toSigned()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }) {
            is SDuration.Span -> {
                val (span) = matchVal
                date.checkedAddSpan(span)
            }
            is SDuration.Absolute -> {
                val (sdur) = matchVal
                date.checkedAddDuration(sdur)
            }
        }
    }

    public open fun checkedNeg(): Result<DateArithmetic, Error> {
        val duration = when (val tryResult = this.duration.checkedNeg()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateArithmetic, Error>(tryResult.errValue()) }
        return Result.Ok<DateArithmetic, Error>(DateArithmetic(duration = duration))
    }

    public open fun isNegative(): Boolean = this.duration.isNegative()

    public companion object {
        public fun from(span: Span): DateArithmetic {
            val duration = Duration.from(span)
            return DateArithmetic(duration = duration)
        }

        public fun from(sdur: SignedDuration): DateArithmetic {
            val duration = Duration.from(sdur)
            return DateArithmetic(duration = duration)
        }

        public fun from(udur: UnsignedDuration): DateArithmetic {
            val duration = Duration.from(udur)
            return DateArithmetic(duration = duration)
        }

        public fun fromSpan(span: Span): DateArithmetic = DateArithmetic.from(span)

        public fun fromSignedDuration(sdur: SignedDuration): DateArithmetic = DateArithmetic.from(sdur)

        public fun fromUnsignedDuration(udur: UnsignedDuration): DateArithmetic = DateArithmetic.from(udur)
    }
}

/**
 * Options for [Date.since] and [Date.until].
 *
 * This type provides a way to configure the calculation of spans between two
 * [Date] values. In particular, both `Date.since` and `Date.until` accept
 * anything that implements `Into<DateDifference>`. There are a few key trait
 * implementations that make this convenient:
 *
 * * `From<Date> for DateDifference` will construct a configuration consisting
 * of just the date. So for example, `date1.until(date2)` will return the span
 * from `date1` to `date2`.
 * * `From<DateTime> for DateDifference` will construct a configuration
 * consisting of just the date from the given datetime. So for example,
 * `date.since(datetime)` returns the span from `datetime.date()` to `date`.
 * * `From<(Unit, Date)>` is a convenient way to specify the largest units
 * that should be present on the span returned. By default, the largest units
 * are days. Using this trait implementation is equivalent to
 * `DateDifference.new(date).largest(unit)`.
 * * `From<(Unit, DateTime)>` is like the one above, but with the date from
 * the given datetime.
 *
 * One can also provide a `DateDifference` value directly. Doing so is
 * necessary to use the rounding features of calculating a span. For example,
 * setting the smallest unit (defaults to [Unit.Day]), the rounding mode
 * (defaults to [RoundMode.Trunc]) and the rounding increment (defaults to
 * `1`). The defaults are selected such that no rounding occurs.
 *
 * Rounding a span as part of calculating it is provided as a convenience.
 * Callers may choose to round the span as a distinct step via
 * [Span.round], but callers may need to provide a reference date
 * for rounding larger units. By coupling rounding with routines like
 * [Date.since], the reference date can be set automatically based on
 * the input to `Date.since`.
 *
 * # Example
 *
 * This example shows how to round a span between two date to the nearest
 * year, with ties breaking away from zero.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.RoundMode
 * import jiff.ToSpan
 * import jiff.Unit
 * import jiff.civil.Date
 * import jiff.civil.DateDifference
 *
 * val d1 = when (val tryResult = "2024-03-15".parse<Date>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val d2 = when (val tryResult = "2030-09-13".parse<Date>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val span = when (val tryResult = d1.until(DateDifference.new(d2).smallest(Unit.Year).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(span == 6.years().fieldwise())
 * // If the span were one day longer, it would round up to 7 years.
 * val d21 = when (val tryResult = "2030-09-14".parse<Date>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val span1 = when (val tryResult = d1.until(DateDifference.new(d21).smallest(Unit.Year).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(span1 == 7.years().fieldwise())
 * return Result.Ok(Unit)
 * ```
 */
public open class DateDifference(
    public var date: Date,
    public var round: SpanRound,
) {
    public open fun clone(): DateDifference = DateDifference(date, round)

    /**
     * Set the smallest units allowed in the span returned.
     *
     * When a largest unit is not specified, then the largest unit is
     * automatically set to be equal to the smallest unit.
     *
     * # Errors
     *
     * The smallest units must be no greater than the largest units. If this
     * is violated, then computing a span with this configuration will result
     * in an error.
     *
     * # Example
     *
     * This shows how to round a span between two date to the nearest
     * number of weeks.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.Date
     * import jiff.civil.DateDifference
     *
     * val d1 = when (val tryResult = "2024-03-15".parse<Date>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val d2 = when (val tryResult = "2030-11-22".parse<Date>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = d1.until(DateDifference.new(d2).smallest(Unit.Week).largest(Unit.Week).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span == 349.weeks().fieldwise())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun smallest(unit: Unit): DateDifference = this.let { structBase0 -> DateDifference(date = structBase0.date, round = this.round.smallest(unit)) }

    /**
     * Set the largest units allowed in the span returned.
     *
     * When a largest unit is not specified, then the largest unit is
     * automatically set to be equal to the smallest unit. Otherwise, when the
     * largest unit is not specified, it is set to days.
     *
     * Once a largest unit is set, there is no way to change this rounding
     * configuration back to using the "automatic" default. Instead, callers
     * must create a new configuration.
     *
     * # Errors
     *
     * The largest units, when set, must be at least as big as the smallest
     * units (which defaults to [Unit.Day]). If this is violated, then
     * computing a span with this configuration will result in an error.
     *
     * # Example
     *
     * This shows how to round a span between two date to units no
     * bigger than months.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.Date
     * import jiff.civil.DateDifference
     *
     * val d1 = when (val tryResult = "2024-03-15".parse<Date>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val d2 = when (val tryResult = "2030-11-22".parse<Date>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = d1.until(DateDifference.new(d2).largest(Unit.Month))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span == 80.months().days(7).fieldwise())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun largest(unit: Unit): DateDifference = this.let { structBase1 -> DateDifference(date = structBase1.date, round = this.round.largest(unit)) }

    /**
     * Set the rounding mode.
     *
     * This defaults to [RoundMode.Trunc] since it's plausible that
     * rounding "up" in the context of computing the span between two date
     * could be surprising in a number of cases. The [RoundMode.HalfExpand]
     * mode corresponds to typical rounding you might have learned about in
     * school. But a variety of other rounding modes exist.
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
     * import jiff.civil.Date
     * import jiff.civil.DateDifference
     *
     * val d1 = when (val tryResult = "2024-01-15".parse<Date>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val d2 = when (val tryResult = "2024-08-16".parse<Date>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = d1.until(DateDifference.new(d2).smallest(Unit.Month).mode(RoundMode.Ceil))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Only 7 months and 1 day elapsed, but we asked to always round up!
     * check(span == 8.months().fieldwise())
     * // Since `Ceil` always rounds toward positive infinity, the behavior
     * // flips for a negative span.
     * val span1 = when (val tryResult = d1.since(DateDifference.new(d2).smallest(Unit.Month).mode(RoundMode.Ceil))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1 == -7.months().fieldwise())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun mode(mode: RoundMode): DateDifference = this.let { structBase2 -> DateDifference(date = structBase2.date, round = this.round.mode(mode)) }

    /**
     * Set the rounding increment for the smallest unit.
     *
     * The default value is `1`. Other values permit rounding the smallest
     * unit to the nearest integer increment specified. For example, if the
     * smallest unit is set to [Unit.Month], then a rounding increment of
     * `2` would result in rounding in increments of every other month.
     *
     * # Example
     *
     * This shows how to round the span between two date to the nearest even
     * month.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.Date
     * import jiff.civil.DateDifference
     *
     * val d1 = when (val tryResult = "2024-01-15".parse<Date>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val d2 = when (val tryResult = "2024-08-15".parse<Date>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = d1.until(DateDifference.new(d2).smallest(Unit.Month).increment(2).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span == 8.months().fieldwise())
     * // If our second date was just one day less, rounding would truncate
     * // down to 6 months!
     * val d21 = when (val tryResult = "2024-08-14".parse<Date>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span1 = when (val tryResult = d1.until(DateDifference.new(d21).smallest(Unit.Month).increment(2).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1 == 6.months().fieldwise())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun increment(increment: Long): DateDifference = this.let { structBase3 -> DateDifference(date = structBase3.date, round = this.round.increment(increment)) }

    /**
     * Returns true if and only if this configuration could change the span
     * via rounding.
     */
    public open fun roundingMayChangeSpan(): Boolean = this.round.roundingMayChangeSpanIgnoreLargest()

    /**
     * Returns the span of time from `d1` to the date in this configuration.
     * The biggest units allowed are determined by the `smallest` and
     * `largest` settings, but defaults to `Unit.Day`.
     */
    public open fun untilWithLargestUnit(d1: Date): Result<Span, Error> {
        val d2 = this.date
        val largest = (this.round.getLargest() ?: this.round.getSmallest().max(Unit.Day))
        if (largest < Unit.Day) {
            // This is the only error case when not rounding! Somewhat
            // unfortunate. I did consider making this a panic instead, because
            // we're so close to it being infallible (I think), but I decided
            // that would be too inconsistent with how we handle invalid units
            // in other places. (It's just that, in other places, invalid units
            // are one of a few different kinds of possible errors.)
            //
            // Another option would be to just assume `largest` is `Unit.Day`
            // when it's a smaller unit.
            //
            // Yet another option is to split `Unit` into `DateUnit` and
            // `TimeUnit`, but I found that to be quite awkward (it was the
            // design I started with).
            //
            // NOTE: I take the above back. It's actually possible for the
            // months component to overflow when largest=month.
            return err(err("rounding the span between two dates must use days or bigger for its units, but found {units}", units = largest.plural()))
        }
        if (largest <= Unit.Week) {
            var weeks = SpanWeeks.rfrom(c(0L))
            var days = d1.untilDaysRanged(d2)
            if (largest == Unit.Week) {
                weeks = days.divCeil(c(7L)).rinto()
                days = days.remCeil(c(7L))
            }
            return Result.Ok<Span, Error>(Span.new().weeksRanged(weeks).daysRanged(days))
        }
        val year1 = d1.yearRanged()
        val month1 = d1.monthRanged()
        val day1 = d1.dayRanged()
        var year2 = d2.yearRanged()
        var month2 = d2.monthRanged()
        val day2 = d2.dayRanged()
        var years = SpanYears.rfrom(year2) - SpanYears.rfrom(year1)
        var months = SpanMonths.rfrom(month2) - SpanMonths.rfrom(month1)
        var days1 = SpanDays.rfrom(day2) - SpanMonths.rfrom(day1)
        if (years != 0 || months != 0) {
            val sign =
                if (years != 0) {
                    Ri8.rfrom(years.signum())
                } else {
                    Ri8.rfrom(months.signum())
                }
            var daysInMonth1 = SpanDays.rfrom(daysInMonth(year2, month2))
            var dayCorrect = SpanDays.N(0)
            if (days1.signum() == -sign) {
                val originalDaysInMonth1 = daysInMonth1
                val (y, m) = monthAddOne(year2, month2, -sign).unwrap()
                year2 = y
                month2 = m
                years = SpanYears.rfrom(year2) - SpanYears.rfrom(year1)
                months = SpanMonths.rfrom(month2) - SpanMonths.rfrom(month1)
                daysInMonth1 = daysInMonth(year2, month2).rinto()
                dayCorrect = if (sign < 0) {
                    -originalDaysInMonth1
                } else {
                    daysInMonth1
                }
            }
            val day0Trunc = SpanDays.rfrom(day1.min(daysInMonth1))
            days1 = SpanDays.rfrom(day2) - day0Trunc + dayCorrect
            if (years != 0) {
                months = SpanMonths.rfrom(month2) - SpanMonths.rfrom(month1)
                if (months.signum() == -sign) {
                    val monthCorrect =
                        if (sign < 0) {
                            -MONTHS_PER_YEAR
                        } else {
                            MONTHS_PER_YEAR
                        }
                    year2 -= sign
                    years = SpanYears.rfrom(year2) - SpanYears.rfrom(year1)
                    months = SpanMonths.rfrom(month2) - SpanMonths.rfrom(month1) + monthCorrect
                }
            }
        }
        if (largest == Unit.Month && years != 0) {
            months = when (val tryResult = months.tryCheckedAdd("months", SpanMonths.rfrom(years) * MONTHS_PER_YEAR)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
            years = c(0L).rinto()
        }
        return Result.Ok<Span, Error>(Span.new().yearsRanged(years).monthsRanged(months).daysRanged(days1))
    }

    public companion object {
        /**
         * Create a new default configuration for computing the span between
         * the given date and some other date (specified as the receiver in
         * [Date.since] or [Date.until]).
         */
        public fun new(date: Date): DateDifference {
            // We use truncation rounding by default since it seems that's
            // what is generally expected when computing the difference between
            // datetimes.
            //
            // See: https://github.com/tc39/proposal-temporal/issues/1122
            val round = SpanRound.new().mode(RoundMode.Trunc)
            return DateDifference(date = date, round = round)
        }

        public fun from(date: Date): DateDifference = DateDifference.new(date)

        public fun from(dt: DateTime): DateDifference = DateDifference.from(Date.from(dt))

        public fun from(zdt: Zoned): DateDifference = DateDifference.from(Date.from(zdt))

        public fun fromZoned(zdt: Zoned): DateDifference = DateDifference.from(zdt.datetime())

        public fun from(tupleArg0: Pair<Unit, Date>): DateDifference {
            val (largest, date) = tupleArg0
            return DateDifference.from(date).largest(largest)
        }

        public fun fromUnitDateTime(tupleArg0: Pair<Unit, DateTime>): DateDifference {
            val (largest, dt) = tupleArg0
            return DateDifference.from(Pair(largest, Date.from(dt)))
        }

        public fun fromUnitZoned(tupleArg0: Pair<Unit, Zoned>): DateDifference {
            val (largest, zdt) = tupleArg0
            return DateDifference.from(Pair(largest, Date.from(zdt)))
        }

        public fun fromUnitZonedUnitZoned(tupleArg0: Pair<Unit, Zoned>): DateDifference {
            val (largest, zdt) = tupleArg0
            return DateDifference.from(Pair(largest, zdt.datetime()))
        }
    }
}

/**
 * A builder for setting the fields on a [Date].
 *
 * This builder is constructed via [Date.with].
 *
 * # Example
 *
 * The builder ensures one can chain together the individual components
 * of a date without it failing at an intermediate step. For example,
 * if you had a date of `2024 - 10 - 31` and wanted to change both the day
 * and the month, and each setting was validated independent of the other,
 * you would need to be careful to set the day first and then the month.
 * In some cases, you would need to set the month first and then the day!
 *
 * But with the builder, you can set values in any order:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 *
 * val d1 = date(2024, 10, 31)
 * val d2 = when (val tryResult = d1.with().month(11).day(30).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(d2 == date(2024, 11, 30))
 * val d11 = date(2024, 4, 30)
 * val d21 = when (val tryResult = d11.with().day(31).month(7).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(d21 == date(2024, 7, 31))
 * return Result.Ok(Unit)
 * ```
 */
public open class DateWith(
    public var original: Date,
    internal var year: DateWithYear?,
    internal var month: Byte?,
    internal var day: DateWithDay?,
) {
    public open fun clone(): DateWith = DateWith(original, year, month, day)

    /**
     * Create a new `Date` from the fields set on this configuration.
     *
     * An error occurs when the fields combine to an invalid date.
     *
     * For any fields not set on this configuration, the values are taken from
     * the [Date] that originally created this configuration. When no values
     * are set, this routine is guaranteed to succeed and will always return
     * the original date without modification.
     *
     * # Example
     *
     * This creates a date corresponding to the last day in the year:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * check(when (val tryResult = date(2023, 1, 1).with().dayOfYearNoLeap(365).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2023, 12, 31))
     * // It also works with leap years for the same input:
     * check(when (val tryResult = date(2024, 1, 1).with().dayOfYearNoLeap(365).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 12, 31))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: error for invalid date
     *
     * If the fields combine to form an invalid date, then an error is
     * returned:
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val d = date(2024, 11, 30)
     * check(d.with().day(31).build().isErr())
     * val d1 = date(2024, 2, 29)
     * check(d1.with().year(2023).build().isErr())
     * ```
     */
    public open fun build(): Result<Date, Error> {
        val year3 =
            run {
                val matchVal = this.year
                when {
                    matchVal == null -> this.original.yearRanged()
                    matchVal != null && matchVal is DateWithYear.Jiff -> {
                        val (year) = matchVal as DateWithYear.Jiff
                        when (val tryResult = Ri16.tryNew("year", year)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
                    }
                    matchVal != null && matchVal is DateWithYear.EraYear && matchVal.field1 == Era.CE -> {
                        val (year1, _) = matchVal as DateWithYear.EraYear
                        val yearCe = when (val tryResult = YearCE.tryNew("CE year", year1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
                        when (val tryResult = Year.tryRfrom("CE year", yearCe)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
                    }
                    else -> {
                        val (year2, _) = matchVal as DateWithYear.EraYear
                        val yearBce = when (val tryResult = YearBCE.tryNew("BCE year", year2)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
                        when (val tryResult = Year.tryRfrom("BCE year", -yearBce + c(1L))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
                    }
                }
            }
        val month1 =
            when (val matchVal1 = this.month) {
                null -> this.original.monthRanged()
                else -> {
                    val month = matchVal1
                    when (val tryResult = Ri8.tryNew("month", month)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
                }
            }
        val day3 =
            when (val matchVal2 = this.day) {
                null -> this.original.dayRanged()
                is DateWithDay.OfMonth -> {
                    val (day) = matchVal2 as DateWithDay.OfMonth
                    when (val tryResult = Ri8.tryNew("day", day)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
                }
                is DateWithDay.OfYear -> {
                    val (day1) = matchVal2 as DateWithDay.OfYear
                    val year4 = year3.getUnchecked()
                    val idate = when (val tryResult = IDate.fromDayOfYear(year4, day1).mapErr({ Error.shared(it) })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
                    return Result.Ok<Date, Error>(Date.fromIdateConst(idate))
                }
                is DateWithDay.OfYearNoLeap -> {
                    val (day2) = matchVal2 as DateWithDay.OfYearNoLeap
                    val year5 = year3.getUnchecked()
                    val idate1 = when (val tryResult = IDate.fromDayOfYearNoLeap(year5, day2).mapErr({ Error.shared(it) })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
                    return Result.Ok<Date, Error>(Date.fromIdateConst(idate1))
                }
            }
        return Date.newRanged(year3, month1, day3)
    }

    /**
     * Set the year field on a [Date].
     *
     * One can access this value via [Date.year].
     *
     * This overrides any previous year settings.
     *
     * # Errors
     *
     * This returns an error when [DateWith.build] is called if the given
     * year is outside the range `- 9999 ..= 9999`. This can also return an error
     * if the resulting date is otherwise invalid.
     *
     * # Example
     *
     * This shows how to create a new date with a different year:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val d1 = date(2005, 11, 5)
     * check(d1.year() == 2005)
     * val d2 = when (val tryResult = d1.with().year(2007).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(d2.year() == 2007)
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: only changing the year can fail
     *
     * For example, while `2024 - 02 - 29` is valid, `2023 - 02 - 29` is not:
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val d1 = date(2024, 2, 29)
     * check(d1.with().year(2023).build().isErr())
     * ```
     */
    public open fun year(year: Short): DateWith = this.let { structBase4 -> DateWith(original = structBase4.original, year = DateWithYear.Jiff(year), month = structBase4.month, day = structBase4.day) }

    /**
     * Set year of a date via its era and its non-negative numeric component.
     *
     * One can access this value via [Date.eraYear].
     *
     * # Errors
     *
     * This returns an error when [DateWith.build] is called if the year is
     * outside the range for the era specified. For [Era.Bce], the range is
     * `1 ..= 10000`. For [Era.CE], the range is `1 ..= 9999`.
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
     * val d1 = date(2005, 11, 5)
     * check(d1.year() == 2005)
     * val d2 = when (val tryResult = d1.with().eraYear(2007, Era.CE).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(d2.year() == 2007)
     * // CE years are always positive and can be at most 9999:
     * check(d1.with().eraYear(-5, Era.CE).build().isErr())
     * check(d1.with().eraYear(10000, Era.CE).build().isErr())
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
     * val d1 = date(-27, 7, 1)
     * check(d1.year() == -27)
     * check(d1.eraYear() == Pair(28, Era.BCE))
     * val d2 = when (val tryResult = d1.with().eraYear(509, Era.BCE).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(d2.year() == -508)
     * check(d2.eraYear() == Pair(509, Era.BCE))
     * val d21 = when (val tryResult = d1.with().eraYear(10000, Era.BCE).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(d21.year() == -9999)
     * check(d21.eraYear() == Pair(10000, Era.BCE))
     * // BCE years are always positive and can be at most 10000:
     * check(d1.with().eraYear(-5, Era.BCE).build().isErr())
     * check(d1.with().eraYear(10001, Era.BCE).build().isErr())
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: overrides `DateWith.year`
     *
     * Setting this option will override any previous `DateWith.year`
     * option:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Era
     * import jiff.civil.date
     *
     * val d1 = date(2024, 7, 2)
     * val d2 = when (val tryResult = d1.with().year(2000).eraYear(1900, Era.CE).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(d2 == date(1900, 7, 2))
     * return Result.Ok(Unit)
     * ```
     *
     * Similarly, `DateWith.year` will override any previous call to
     * `DateWith.eraYear`:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Era
     * import jiff.civil.date
     *
     * val d1 = date(2024, 7, 2)
     * val d2 = when (val tryResult = d1.with().eraYear(1900, Era.CE).year(2000).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(d2 == date(2000, 7, 2))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun eraYear(year: Short, era: Era): DateWith = this.let { structBase5 -> DateWith(original = structBase5.original, year = DateWithYear.EraYear(year, era), month = structBase5.month, day = structBase5.day) }

    /**
     * Set the month field on a [Date].
     *
     * One can access this value via [Date.month].
     *
     * This overrides any previous month settings.
     *
     * # Errors
     *
     * This returns an error when [DateWith.build] is called if the given
     * month is outside the range `1 ..= 12`. This can also return an error if
     * the resulting date is otherwise invalid.
     *
     * # Example
     *
     * This shows how to create a new date with a different month:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val d1 = date(2005, 11, 5)
     * check(d1.month() == 11)
     * val d2 = when (val tryResult = d1.with().month(6).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(d2.month() == 6)
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: only changing the month can fail
     *
     * For example, while `2024 - 10 - 31` is valid, `2024 - 11 - 31` is not:
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val d = date(2024, 10, 31)
     * check(d.with().month(11).build().isErr())
     * ```
     */
    public open fun month(month: Byte): DateWith = this.let { structBase6 -> DateWith(original = structBase6.original, year = structBase6.year, month = month, day = structBase6.day) }

    /**
     * Set the day field on a [Date].
     *
     * One can access this value via [Date.day].
     *
     * This overrides any previous day settings.
     *
     * # Errors
     *
     * This returns an error when [DateWith.build] is called if the given
     * given day is outside of allowable days for the corresponding year and
     * month fields.
     *
     * # Example
     *
     * This shows some examples of setting the day, including a leap day:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val d1 = date(2024, 2, 5)
     * check(d1.day() == 5)
     * val d2 = when (val tryResult = d1.with().day(10).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(d2.day() == 10)
     * val d3 = when (val tryResult = d1.with().day(29).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(d3.day() == 29)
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
     * val d1 = date(2023, 2, 5)
     * // 2023 is not a leap year
     * check(d1.with().day(29).build().isErr())
     * // September has 30 days, not 31.
     * val d11 = date(2023, 9, 5)
     * check(d11.with().day(31).build().isErr())
     * ```
     */
    public open fun day(day: Byte): DateWith = this.let { structBase7 -> DateWith(original = structBase7.original, year = structBase7.year, month = structBase7.month, day = DateWithDay.OfMonth(day)) }

    /**
     * Set the day field on a [Date] via the ordinal number of a day within
     * a year.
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
     * This returns an error when [DateWith.build] is called if the given
     * day is outside the allowed range of `1 ..= 366`, or when a value of `366`
     * is given for a non-leap year.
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
     * val d = date(2024, 1, 1)
     * check(when (val tryResult = d.with().dayOfYear(60).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 2, 29))
     * return Result.Ok(Unit)
     * ```
     *
     * But for non-leap years, day 60 is March 1:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val d = date(2023, 1, 1)
     * check(when (val tryResult = d.with().dayOfYear(60).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2023, 3, 1))
     * return Result.Ok(Unit)
     * ```
     *
     * And using `366` for a non-leap year will result in an error, since
     * non-leap years only have 365 days:
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val d = date(2023, 1, 1)
     * check(d.with().dayOfYear(366).build().isErr())
     * // The maximal year is not a leap year, so it returns an error too.
     * val d1 = date(9999, 1, 1)
     * check(d1.with().dayOfYear(366).build().isErr())
     * ```
     */
    public open fun dayOfYear(day: Short): DateWith = this.let { structBase8 -> DateWith(original = structBase8.original, year = structBase8.year, month = structBase8.month, day = DateWithDay.OfYear(day)) }

    /**
     * Set the day field on a [Date] via the ordinal number of a day within
     * a year, but ignoring leap years.
     *
     * When used, any settings for month are ignored since the month is
     * determined by the day of the year.
     *
     * The valid values for `day` are `1 ..= 365`. The value `365` always
     * corresponds to the last day of the year, even for leap years. It is
     * impossible for this routine to return a date corresponding to February
     * 29.
     *
     * This overrides any previous day settings.
     *
     * # Errors
     *
     * This returns an error when [DateWith.build] is called if the given
     * day is outside the allowed range of `1 ..= 365`.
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
     * check(when (val tryResult = date(2023, 1, 1).with().dayOfYearNoLeap(60).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2023, 3, 1))
     * check(when (val tryResult = date(2024, 1, 1).with().dayOfYearNoLeap(60).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 3, 1))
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
     * val d = date(2023, 1, 1)
     * check(when (val tryResult = d.with().dayOfYearNoLeap(365).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == d.lastOfYear())
     * val d1 = date(2024, 1, 1)
     * check(when (val tryResult = d1.with().dayOfYearNoLeap(365).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == d1.lastOfYear())
     * val d2 = date(9999, 1, 1)
     * check(when (val tryResult = d2.with().dayOfYearNoLeap(365).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == d2.lastOfYear())
     * return Result.Ok(Unit)
     * ```
     *
     * A value of `366` is out of bounds, even for leap years:
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val d = date(2024, 1, 1)
     * check(d.with().dayOfYearNoLeap(366).build().isErr())
     * ```
     */
    public open fun dayOfYearNoLeap(day: Short): DateWith = this.let { structBase9 -> DateWith(original = structBase9.original, year = structBase9.year, month = structBase9.month, day = DateWithDay.OfYearNoLeap(day)) }

    public companion object {
        public fun new(original: Date): DateWith = DateWith(original = original, year = null, month = null, day = null)
    }
}

/**
 * Encodes the "with year" option of [DateWith].
 *
 * This encodes the invariant that `DateWith.year` and `DateWith.eraYear`
 * are mutually exclusive and override each other.
 */
public sealed class DateWithYear {
    public data class Jiff(public var value: Short) : DateWithYear()
    public data class EraYear(public var field0: Short, public var field1: Era) : DateWithYear()
}

/**
 * Encodes the "with day" option of [DateWith].
 *
 * This encodes the invariant that `DateWith.day`, `DateWith.dayOfYear`
 * and `DateWith.dayOfYearNoLeap` are all mutually exclusive and override
 * each other.
 *
 * Note that when "day of year" or "day of year no leap" are used, then if a
 * day of month is set, it is ignored.
 */
public sealed class DateWithDay {
    public data class OfMonth(public var value: Byte) : DateWithDay()
    public data class OfYear(public var value: Short) : DateWithDay()
    public data class OfYearNoLeap(public var value: Short) : DateWithDay()
}

/**
 * Returns the Unix epoch day corresponding to the first day in the ISO 8601
 * week year given.
 *
 * Ref: http://howardhinnant.github.io/dateAlgorithms.html
 */
internal fun isoWeekStartFromYear(year: RInto<ISOYear>): UnixEpochDay {
    val year1 = year.rinto()
    // A week's year always corresponds to the Gregorian year in which the
    // Thursday of that week falls. Therefore, Jan 4 is *always* in the first
    // week of any ISO week year.
    val dateInFirstWeek = Date.newRanged(year1, c(1L), c(4L)).expect("Jan 4 is valid for all valid years")
    // The start of the first week is a Monday, so find the number of days
    // since Monday from a date that we know is in the first ISO week of
    // `year`.
    val diffFromMonday = dateInFirstWeek.weekday().sinceRanged(Weekday.Monday)
    return dateInFirstWeek.toUnixEpochDay() - diffFromMonday
}

/**
 * Adds or subtracts `sign` from the given `year`/`month`.
 *
 * If month overflows in either direction, then the `year` returned is
 * adjusted as appropriate.
 */
internal fun monthAddOne(year: RInto<Year>, month: RInto<Month>, sign: RInto<Sign>): Result<Pair<Year, Month>, Error> {
    val year1 = year
    val month1 = month
    var year2 = year1.rinto()
    var month2 = month1.rinto()
    val delta = sign.rinto()
    month2 += delta
    if (month2 < 1) {
        year2 -= c(1L)
        month2 += MONTHS_PER_YEAR
    } else if (month2 > MONTHS_PER_YEAR) {
        year2 += c(1L)
        month2 -= MONTHS_PER_YEAR
    }
    val year3 = when (val tryResult = Ri16.tryRfrom("year", year2)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Pair<Year, Month>, Error>(tryResult.errValue()) }
    val month3 = when (val tryResult = Ri8.tryRfrom("year", month2)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Pair<Year, Month>, Error>(tryResult.errValue()) }
    return Result.Ok<Pair<Year, Month>, Error>(Pair(year3, month3))
}

/**
 * Adds the given span of months to the `month` given.
 *
 * If adding (or subtracting) would result in overflowing the `month` value,
 * then the amount by which it overflowed, in units of years, is returned. For
 * example, adding 14 months to the month `3` (March) will result in returning
 * the month `5` (May) with `1` year of overflow.
 */
internal fun monthAddOverflowing(month: RInto<Month>, span: RInto<SpanMonths>): Pair<Month, SpanYears> {
    val month1 = SpanMonths.rfrom(month.rinto())
    val span1 = span.rinto()
    val total = month1 - c(1L) + span1
    val years = total / c(12L)
    val month2 = (total % c(12L)) + c(1L)
    return Pair(month2.rinto(), years.rinto())
}

/**
 * Saturates the given day in the month.
 *
 * That is, if the day exceeds the maximum number of days in the given year
 * and month, then this returns the maximum. Otherwise, it returns the day
 * given.
 */
internal fun saturateDayInMonth(year: Year, month: Month, day: Day): Day = day.min(daysInMonth(year, month))

/**
 * Returns the number of days in the given year and month.
 *
 * This correctly returns `29` when the year is a leap year and the month is
 * February.
 */
internal fun daysInMonth(year: Year, month: Month): Day {
    val c = composite(year, month, itime, daysInMonth, year, month)
    return c.toRint()
}
