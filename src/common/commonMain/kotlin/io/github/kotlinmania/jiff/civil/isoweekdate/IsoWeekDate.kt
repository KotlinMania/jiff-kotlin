// port-lint: source civil/iso_week_date.rs
package io.github.kotlinmania.jiff.civil.isoweekdate

import io.github.kotlinmania.jiff.civil.date.Date
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.civil.weekday.Weekday
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.util.rangeint.RInto
import io.github.kotlinmania.jiff.util.rangeint.Ri16
import io.github.kotlinmania.jiff.util.rangeint.Ri8
import io.github.kotlinmania.jiff.util.t.ISOWeek
import io.github.kotlinmania.jiff.util.t.ISOYear
import io.github.kotlinmania.jiff.util.t.Year
import io.github.kotlinmania.jiff.util.t.c
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.core.cmp.Ordering
import io.github.kotlinmania.rustlang.core.cmp.Ordering.Equal
import io.github.kotlinmania.rustlang.core.cmp.Ordering.Greater
import io.github.kotlinmania.rustlang.core.cmp.Ordering.Less
import io.github.kotlinmania.rustlang.core.cmp.cmp
import io.github.kotlinmania.rustlang.core.fmt.DebugStruct
import io.github.kotlinmania.rustlang.core.result.Result

/**
 * A type representing an [ISO 8601 week date].
 *
 * The ISO 8601 week date scheme devises a calendar where days are identified
 * by their year, week number and weekday. All years have either precisely
 * 52 or 53 weeks.
 *
 * The first week of an ISO 8601 year corresponds to the week containing the
 * first Thursday of the year. For this reason, an ISO 8601 week year can be
 * mismatched with the day's corresponding Gregorian year. For example, the
 * ISO 8601 week date for `1995 - 01 - 01` is `1994 - W52 - 7` (with `7` corresponding
 * to Sunday).
 *
 * ISO 8601 also considers Monday to be the start of the week, and uses
 * a 1-based numbering system. That is, Monday corresponds to `1` while
 * Sunday corresponds to `7` and is the last day of the week. Weekdays are
 * encapsulated by the [Weekday] type, which provides routines for easily
 * converting between different schemes (such as weeks where Sunday is the
 * beginning).
 *
 * [ISO 8601 week date]: https://en.wikipedia.org/wiki/IsoWeekDate
 *
 * # Use case
 *
 * Some domains use this method of timekeeping. Otherwise, unless you
 * specifically want a week oriented calendar, it's likely that you'll never
 * need to care about this type.
 *
 * # Default value
 *
 * For convenience, this type implements the `Default` trait. Its default
 * value is the first day of the zeroth year. i.e., `0000 - W1 - 1`.
 *
 * # Example: sample dates
 *
 * This example shows a couple ISO 8601 week dates and their corresponding
 * Gregorian equivalents:
 *
 * ```kotlin
 * import jiff.civil.ISOWeekDate
 * import jiff.civil.Weekday
 * import jiff.civil.date
 *
 * val d = date(2019, 12, 30)
 * val weekdate = ISOWeekDate.new(2020, 1, Weekday.Monday).unwrap()
 * check(d.isoWeekDate() == weekdate)
 * val d1 = date(2024, 3, 9)
 * val weekdate1 = ISOWeekDate.new(2024, 10, Weekday.Saturday).unwrap()
 * check(d1.isoWeekDate() == weekdate1)
 * ```
 *
 * # Example: overlapping leap and long years
 *
 * A "long" ISO 8601 week year is a year with 53 weeks. That is, it is a year
 * that includes a leap week. This example shows all years in the 20th
 * century that are both Gregorian leap years and long years.
 *
 * ```kotlin
 * import jiff.civil.date
 *
 * val overlapping = Vec.new()
 * for (year in 1900..1999) {
 *     val date = date(year, 1, 1)
 *     if (date.inLeapYear() && date.isoWeekDate().inLongYear()) {
 *         overlapping.push(year)
 *     }
 * }
 * check(overlapping == Vec.from(listOf(1904, 1908, 1920, 1932, 1936, 1948, 1960, 1964, 1976, 1988, 1992)))
 * ```
 *
 * # Example: printing all weeks in a year
 *
 * The ISO 8601 week calendar can be useful when you want to categorize
 * things into buckets of weeks where all weeks are exactly 7 days, _and_
 * you don't care as much about the precise Gregorian year. Here's an example
 * that prints all of the ISO 8601 weeks in one ISO 8601 week year:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.ToSpan
 * import jiff.civil.ISOWeekDate
 * import jiff.civil.Weekday
 *
 * val targetYear = 2024
 * val isoWeekDate = when (val tryResult = ISOWeekDate.new(targetYear, 1, Weekday.Monday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * // Create a series of dates via the Gregorian calendar. But since a
 * // Gregorian week and an ISO 8601 week calendar week are both 7 days,
 * // this works fine.
 * val weeks = isoWeekDate.date().series(1.week()).map({ d -> d.isoWeekDate() }).takeWhile({ wd -> wd.year() == targetYear })
 * for (startOfWeek in weeks) {
 *     val endOfWeek = when (val tryResult = startOfWeek.lastOfWeek()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 *     println("ISO week ${startOfWeek.week()}: ${startOfWeek.date()} - ${endOfWeek.date()}")
 * }
 * return Result.Ok(Unit)
 * ```
 */
public open class ISOWeekDate(
    internal var year: ISOYear,
    internal var week: ISOWeek,
    internal var weekday: Weekday,
) {
    public open fun clone(): ISOWeekDate = ISOWeekDate(year, week, weekday)

    // N.B. I tried defining a `ISOWeekDate.constant` for defining ISO week
    // dates as constants, but it was too annoying to do. We could do it if
    // there was a compelling reason for it though.

    /**
     * Returns the year component of this ISO 8601 week date.
     *
     * The value returned is guaranteed to be in the range `- 9999 ..= 9999`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val weekdate = date(2019, 12, 30).isoWeekDate()
     * check(weekdate.year() == 2020)
     * ```
     */
    public open fun year(): Short = this.yearRanged().get()

    /**
     * Returns the week component of this ISO 8601 week date.
     *
     * The value returned is guaranteed to be in the range `1 ..= 53`. A
     * value of `53` can only occur for "long" years. That is, years
     * with a leap week. This occurs precisely in cases for which
     * [ISOWeekDate.inLongYear] returns `true`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * val weekdate = date(2019, 12, 30).isoWeekDate()
     * check(weekdate.year() == 2020)
     * check(weekdate.week() == 1)
     * val weekdate1 = date(1948, 12, 31).isoWeekDate()
     * check(weekdate1.year() == 1948)
     * check(weekdate1.week() == 53)
     * ```
     */
    public open fun week(): Byte = this.weekRanged().get()

    /**
     * Returns the day component of this ISO 8601 week date.
     *
     * One can use methods on `Weekday` such as
     * [Weekday.toMondayOneOffset]
     * and
     * [Weekday.toSundayZeroOffset]
     * to convert the weekday to a number.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * val weekdate = date(1948, 12, 31).isoWeekDate()
     * check(weekdate.year() == 1948)
     * check(weekdate.week() == 53)
     * check(weekdate.weekday() == Weekday.Friday)
     * check(weekdate.weekday().toMondayZeroOffset() == 4)
     * check(weekdate.weekday().toMondayOneOffset() == 5)
     * check(weekdate.weekday().toSundayZeroOffset() == 5)
     * check(weekdate.weekday().toSundayOneOffset() == 6)
     * ```
     */
    public open fun weekday(): Weekday = this.weekday

    /**
     * Returns the ISO 8601 week date corresponding to the first day in the
     * week of this week date. The date returned is guaranteed to have a
     * weekday of [Weekday.Monday].
     *
     * # Errors
     *
     * Since `- 9999 - 01 - 01` falls on a Monday, it follows that the minimum
     * support Gregorian date is exactly equivalent to the minimum supported
     * ISO 8601 week date. This means that this routine can never actually
     * fail, but only insomuch as the minimums line up. For that reason, and
     * for consistency with [ISOWeekDate.lastOfWeek], the API is
     * fallible.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.ISOWeekDate
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * val wd = ISOWeekDate.new(2025, 5, Weekday.Wednesday).unwrap()
     * check(wd.date() == date(2025, 1, 29))
     * check(when (val tryResult = wd.firstOfWeek()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == ISOWeekDate.new(2025, 5, Weekday.Monday).unwrap())
     * // Works even for the minimum date.
     * check(when (val tryResult = ISOWeekDate.MIN.firstOfWeek()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == ISOWeekDate.new(-9999, 1, Weekday.Monday).unwrap())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun firstOfWeek(): Result<ISOWeekDate, Error> {
        // I believe this can never return an error because `Monday` is in
        // bounds for all possible year-and-week combinations. This is *only*
        // because -9999-01-01 corresponds to -9999-W01-Monday. Which is kinda
        // lucky. And I guess if we ever change the ranges, this could become
        // fallible.
        return ISOWeekDate.newRanged(this.yearRanged(), this.weekRanged(), Weekday.Monday)
    }

    /**
     * Returns the ISO 8601 week date corresponding to the last day in the
     * week of this week date. The date returned is guaranteed to have a
     * weekday of [Weekday.Sunday].
     *
     * # Errors
     *
     * This can return an error if the last day of the week exceeds Jiff's
     * maximum Gregorian date of `9999 - 12 - 31`. It turns out this can happen
     * since `9999 - 12 - 31` falls on a Friday.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.ISOWeekDate
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * val wd = ISOWeekDate.new(2025, 5, Weekday.Wednesday).unwrap()
     * check(wd.date() == date(2025, 1, 29))
     * check(when (val tryResult = wd.lastOfWeek()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == ISOWeekDate.new(2025, 5, Weekday.Sunday).unwrap())
     * // Unlike `firstOfWeek`, this routine can actually fail on real
     * // values, although, only when close to the maximum supported date.
     * check(ISOWeekDate.MAX.lastOfWeek().unwrapErr().toString() == "parameter `weekday` with value 7 is not in the required range of 1..=5")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun lastOfWeek(): Result<ISOWeekDate, Error> {
        // This can return an error when in the last week of the maximum year
        // supported by Jiff. That's because the Saturday and Sunday of that
        // week are actually in Gregorian year 10,000.
        return ISOWeekDate.newRanged(this.yearRanged(), this.weekRanged(), Weekday.Sunday)
    }

    /**
     * Returns the ISO 8601 week date corresponding to the first day in the
     * year of this week date. The date returned is guaranteed to have a
     * weekday of [Weekday.Monday].
     *
     * # Errors
     *
     * Since `- 9999 - 01 - 01` falls on a Monday, it follows that the minimum
     * support Gregorian date is exactly equivalent to the minimum supported
     * ISO 8601 week date. This means that this routine can never actually
     * fail, but only insomuch as the minimums line up. For that reason, and
     * for consistency with [ISOWeekDate.lastOfYear], the API is
     * fallible.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.ISOWeekDate
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * val wd = ISOWeekDate.new(2025, 5, Weekday.Wednesday).unwrap()
     * check(wd.date() == date(2025, 1, 29))
     * check(when (val tryResult = wd.firstOfYear()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == ISOWeekDate.new(2025, 1, Weekday.Monday).unwrap())
     * // Works even for the minimum date.
     * check(when (val tryResult = ISOWeekDate.MIN.firstOfYear()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == ISOWeekDate.new(-9999, 1, Weekday.Monday).unwrap())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun firstOfYear(): Result<ISOWeekDate, Error> {
        // I believe this can never return an error because `Monday` is in
        // bounds for all possible years. This is *only* because -9999-01-01
        // corresponds to -9999-W01-Monday. Which is kinda lucky. And I guess
        // if we ever change the ranges, this could become fallible.
        return ISOWeekDate.newRanged(this.yearRanged(), c(1L), Weekday.Monday)
    }

    /**
     * Returns the ISO 8601 week date corresponding to the last day in the
     * year of this week date. The date returned is guaranteed to have a
     * weekday of [Weekday.Sunday].
     *
     * # Errors
     *
     * This can return an error if the last day of the year exceeds Jiff's
     * maximum Gregorian date of `9999 - 12 - 31`. It turns out this can happen
     * since `9999 - 12 - 31` falls on a Friday.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.ISOWeekDate
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * val wd = ISOWeekDate.new(2025, 5, Weekday.Wednesday).unwrap()
     * check(wd.date() == date(2025, 1, 29))
     * check(when (val tryResult = wd.lastOfYear()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == ISOWeekDate.new(2025, 52, Weekday.Sunday).unwrap())
     * // Works correctly for "long" years.
     * val wd1 = ISOWeekDate.new(2026, 5, Weekday.Wednesday).unwrap()
     * check(wd1.date() == date(2026, 1, 28))
     * check(when (val tryResult = wd1.lastOfYear()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == ISOWeekDate.new(2026, 53, Weekday.Sunday).unwrap())
     * // Unlike `firstOfYear`, this routine can actually fail on real
     * // values, although, only when close to the maximum supported date.
     * check(ISOWeekDate.MAX.lastOfYear().unwrapErr().toString() == "parameter `weekday` with value 7 is not in the required range of 1..=5")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun lastOfYear(): Result<ISOWeekDate, Error> {
        // This can return an error when in the maximum year supported by
        // Jiff. That's because the last Saturday and Sunday of that year are
        // actually in Gregorian year 10,000.
        val week =
            if (this.inLongYear()) {
                Ri8.V(53, 52, 53)
            } else {
                Ri8.V(52, 52, 53)
            }
        return ISOWeekDate.newRanged(this.yearRanged(), week, Weekday.Sunday)
    }

    /**
     * Returns the total number of days in the year of this ISO 8601 week
     * date.
     *
     * It is guaranteed that the value returned is either 364 or 371. The
     * latter case occurs precisely when [ISOWeekDate.inLongYear]
     * returns `true`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.ISOWeekDate
     * import jiff.civil.Weekday
     *
     * val weekdate = ISOWeekDate.new(2025, 7, Weekday.Monday).unwrap()
     * check(weekdate.daysInYear() == 364)
     * val weekdate1 = ISOWeekDate.new(2026, 7, Weekday.Monday).unwrap()
     * check(weekdate1.daysInYear() == 371)
     * ```
     */
    public open fun daysInYear(): Short =
        if (this.inLongYear()) {
            371
        } else {
            364
        }

    /**
     * Returns the total number of weeks in the year of this ISO 8601 week
     * date.
     *
     * It is guaranteed that the value returned is either 52 or 53. The
     * latter case occurs precisely when [ISOWeekDate.inLongYear]
     * returns `true`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.ISOWeekDate
     * import jiff.civil.Weekday
     *
     * val weekdate = ISOWeekDate.new(2025, 7, Weekday.Monday).unwrap()
     * check(weekdate.weeksInYear() == 52)
     * val weekdate1 = ISOWeekDate.new(2026, 7, Weekday.Monday).unwrap()
     * check(weekdate1.weeksInYear() == 53)
     * ```
     */
    public open fun weeksInYear(): Byte =
        if (this.inLongYear()) {
            53
        } else {
            52
        }

    /**
     * Returns true if and only if the year of this week date is a "long"
     * year.
     *
     * A long year is one that contains precisely 53 weeks. All other years
     * contain precisely 52 weeks.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.ISOWeekDate
     * import jiff.civil.Weekday
     *
     * val weekdate = ISOWeekDate.new(1948, 7, Weekday.Monday).unwrap()
     * check(weekdate.inLongYear())
     * val weekdate1 = ISOWeekDate.new(1949, 7, Weekday.Monday).unwrap()
     * check(!weekdate1.inLongYear())
     * ```
     */
    public open fun inLongYear(): Boolean = isLongYear(this.yearRanged())

    /**
     * Returns the ISO 8601 date immediately following this one.
     *
     * # Errors
     *
     * This returns an error when this date is the maximum value.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.ISOWeekDate
     * import jiff.civil.Weekday
     *
     * val wd = ISOWeekDate.new(2025, 5, Weekday.Wednesday).unwrap()
     * check(when (val tryResult = wd.tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == ISOWeekDate.new(2025, 5, Weekday.Thursday).unwrap())
     * // The max doesn't have a tomorrow.
     * check(ISOWeekDate.MAX.tomorrow().isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun tomorrow(): Result<ISOWeekDate, Error> {
        // I suppose we could probably implement this in a more efficient
        // manner but avoiding the roundtrip through Gregorian dates.
        return this.date().tomorrow().map({ d -> d.isoWeekDate() })
    }

    /**
     * Returns the ISO 8601 week date immediately preceding this one.
     *
     * # Errors
     *
     * This returns an error when this date is the minimum value.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.ISOWeekDate
     * import jiff.civil.Weekday
     *
     * val wd = ISOWeekDate.new(2025, 5, Weekday.Wednesday).unwrap()
     * check(when (val tryResult = wd.yesterday()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == ISOWeekDate.new(2025, 5, Weekday.Tuesday).unwrap())
     * // The min doesn't have a yesterday.
     * check(ISOWeekDate.MIN.yesterday().isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun yesterday(): Result<ISOWeekDate, Error> {
        // I suppose we could probably implement this in a more efficient
        // manner but avoiding the roundtrip through Gregorian dates.
        return this.date().yesterday().map({ d -> d.isoWeekDate() })
    }

    /**
     * Converts this ISO week date to a Gregorian [Date].
     *
     * The minimum and maximum allowed values of an ISO week date are
     * set based on the minimum and maximum values of a `Date`. Therefore,
     * converting to and from `Date` values is non-lossy and infallible.
     *
     * This routine is equivalent to [Date.fromIsoWeekDate].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.ISOWeekDate
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * val weekdate = ISOWeekDate.new(1948, 7, Weekday.Tuesday).unwrap()
     * check(weekdate.date() == date(1948, 2, 10))
     * ```
     */
    public open fun date(): Date = Date.fromIsoWeekDate(this)

    public open fun yearRanged(): ISOYear = this.year

    public open fun weekRanged(): ISOWeek = this.week

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = run { DebugStruct(f, "ISOWeekDate").field("year", this.yearRanged().debug()).field("week", this.weekRanged().debug()).field("weekday", this.weekday).finish(); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }

    public open fun eq(other: ISOWeekDate): Boolean {
        // We roll our own so that we can call `get` on our ranged integers
        // in order to provoke panics for bugs in dealing with boundary
        // conditions.
        return this.weekday == other.weekday && this.week.get() == other.week.get() && this.year.get() == other.year.get()
    }

    public open fun cmp(other: ISOWeekDate): Ordering = Triple(this.year.get(), this.week.get(), this.weekday.toMondayOneOffset()).cmp(Triple(other.year.get(), other.week.get(), other.weekday.toMondayOneOffset()))

    public open fun partialCmp(other: ISOWeekDate): Ordering? = this.cmp(other)

    public open operator fun compareTo(other: ISOWeekDate): Int = when (this.cmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; Ordering.Equal -> 0 }

    public companion object {
        /**
         * The maximum representable ISO week date.
         *
         * The maximum corresponds to the ISO week date of the maximum [Date]
         * value. That is, `- 9999 - 01 - 01`.
         */
        public val MIN: ISOWeekDate = ISOWeekDate(year = Ri16.newUnchecked(-9999), week = Ri8.newUnchecked(1), weekday = Weekday.Monday)

        /**
         * The minimum representable ISO week date.
         *
         * The minimum corresponds to the ISO week date of the minimum [Date]
         * value. That is, `9999 - 12 - 31`.
         */
        public val MAX: ISOWeekDate = ISOWeekDate(year = Ri16.newUnchecked(9999), week = Ri8.newUnchecked(52), weekday = Weekday.Friday)

        /**
         * The first day of the zeroth year.
         *
         * This is guaranteed to be equivalent to `ISOWeekDate.default()`. Note
         * that this is not equivalent to `Date.default()`.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.civil.ISOWeekDate
         * import jiff.civil.date
         *
         * check(ISOWeekDate.ZERO == ISOWeekDate.default())
         * // The first day of the 0th year in the ISO week calendar is actually
         * // the third day of the 0th year in the proleptic Gregorian calendar!
         * check(ISOWeekDate.default().date() == date(0, 1, 3))
         * ```
         */
        public val ZERO: ISOWeekDate = ISOWeekDate(year = Ri16.newUnchecked(0), week = Ri8.newUnchecked(1), weekday = Weekday.Monday)

        /**
         * Create a new ISO week date from it constituent parts.
         *
         * If the given values are out of range (based on what is representable
         * as a [Date]), then this returns an error. This will also return an
         * error if a leap week is given (week number `53`) for a year that does
         * not contain a leap week.
         *
         * # Example
         *
         * This example shows some the boundary conditions involving minimum
         * and maximum dates:
         *
         * ```kotlin
         * import jiff.civil.ISOWeekDate
         * import jiff.civil.Weekday
         * import jiff.civil.date
         *
         * // The year 1949 does not contain a leap week.
         * check(ISOWeekDate.new(1949, 53, Weekday.Monday).isErr())
         * // Examples of dates at or exceeding the maximum.
         * val max = ISOWeekDate.new(9999, 52, Weekday.Friday).unwrap()
         * check(max == ISOWeekDate.MAX)
         * check(max.date() == date(9999, 12, 31))
         * check(ISOWeekDate.new(9999, 52, Weekday.Saturday).isErr())
         * check(ISOWeekDate.new(9999, 53, Weekday.Monday).isErr())
         * // Examples of dates at or exceeding the minimum.
         * val min = ISOWeekDate.new(-9999, 1, Weekday.Monday).unwrap()
         * check(min == ISOWeekDate.MIN)
         * check(min.date() == date(-9999, 1, 1))
         * check(ISOWeekDate.new(-10000, 52, Weekday.Sunday).isErr())
         * ```
         */
        public fun new(year: Short, week: Byte, weekday: Weekday): Result<ISOWeekDate, Error> {
            val year1 = when (val tryResult = Ri16.tryNew("year", year)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ISOWeekDate, Error>(tryResult.errValue()) }
            val week1 = when (val tryResult = Ri8.tryNew("week", week)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ISOWeekDate, Error>(tryResult.errValue()) }
            return ISOWeekDate.newRanged(year1, week1, weekday)
        }

        /**
         * Converts a Gregorian date to an ISO week date.
         *
         * The minimum and maximum allowed values of an ISO week date are
         * set based on the minimum and maximum values of a `Date`. Therefore,
         * converting to and from `Date` values is non-lossy and infallible.
         *
         * This routine is equivalent to [Date.isoWeekDate]. This routine
         * is also available via a `From<Date>` trait implementation for
         * `ISOWeekDate`.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.civil.ISOWeekDate
         * import jiff.civil.Weekday
         * import jiff.civil.date
         *
         * val weekdate = ISOWeekDate.fromDate(date(1948, 2, 10))
         * check(weekdate == ISOWeekDate.new(1948, 7, Weekday.Tuesday).unwrap())
         * ```
         */
        public fun fromDate(date: Date): ISOWeekDate = date.isoWeekDate()

        /**
         * Creates a new ISO week date from ranged values.
         *
         * While the ranged values given eliminate some error cases, not all
         * combinations of year/week/weekday values are valid ISO week dates
         * supported by this crate. For example, a week of `53` for short years,
         * or more niche, a week date that would be bigger than what is supported
         * by our `Date` type.
         */
        public fun newRanged(year: RInto<ISOYear>, week: RInto<ISOWeek>, weekday: Weekday): Result<ISOWeekDate, Error> {
            val year1 = year.rinto()
            val week1 = week.rinto()
            // All combinations of years, weeks and weekdays allowed by our
            // range types are valid ISO week dates with one exception: a week
            // number of 53 is only valid for "long" years. Or years with an ISO
            // leap week. It turns out this only happens when the last day of the
            // year is a Thursday.
            //
            // Note that if the ranges in this crate are changed, this could be
            // a little trickier if the range of ISOYear is different from Year.
            check(Year.MIN == Ri16.MIN)
            check(Year.MAX == Ri16.MAX)
            if (week1 == 53 && !isLongYear(year1)) {
                return err(err("ISO week number `{week}` is invalid for year `{year}`"))
            }
            // And also, the maximum Date constrains what we can utter with
            // ISOWeekDate so that we can preserve infallible conversions between
            // them. So since 9999-12-31 maps to 9999 W52 Friday, it follows that
            // Saturday and Sunday are not allowed. So reject them.
            //
            // We don't need to worry about the minimum because the minimum date
            // (-9999-01-01) corresponds also to the minimum possible combination
            // of an ISO week date's fields: -9999 W01 Monday. Nice.
            if (year1 == Ri16.MAX_SELF && week1 == 52 && weekday.toMondayZeroOffset() > Weekday.Friday.toMondayZeroOffset()) {
                return err(Error.range("weekday", weekday.toMondayOneOffset(), Weekday.Monday.toMondayOneOffset(), Weekday.Friday.toMondayOneOffset()))
            }
            return Result.Ok<ISOWeekDate, Error>(ISOWeekDate(year = year1, week = week1, weekday = weekday))
        }

        public fun default(): ISOWeekDate = ISOWeekDate.ZERO

        public fun from(date: Date): ISOWeekDate = ISOWeekDate.fromDate(date)

        public fun from(dt: DateTime): ISOWeekDate = ISOWeekDate.from(dt.date())

        public fun from(zdt: Zoned): ISOWeekDate = ISOWeekDate.from(zdt.date())

        public fun fromZoned(zdt: Zoned): ISOWeekDate = ISOWeekDate.from(zdt.date())
    }
}

/**
 * Returns true if the given ISO year is a "long" year or not.
 *
 * A "long" year is a year with 53 weeks. Otherwise, it's a "short" year
 * with 52 weeks.
 */
internal fun isLongYear(year: ISOYear): Boolean {
    // Inspired by: https://en.wikipedia.org/wiki/IsoWeekDate#WeeksPerYear
    val last = Date.newRanged(year, c(12L), c(31L)).expect("last day of year is always valid")
    val weekday = last.weekday()
    return weekday == Weekday.Thursday || (last.inLeapYear() && weekday == Weekday.Friday)
}
