package io.github.kotlinmania.jiff.civil

import io.github.kotlinmania.jiff.civil.date.Date
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.civil.time.Time

/**
 * Creates a new `DateTime` value in a `const` context.
 *
 * This is a convenience free function for [DateTime.constant]. It is
 * intended to provide a terse syntax for constructing `DateTime` values from
 * parameters that are known to be valid.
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
 * Similarly, when used in a const context, invalid parameters will prevent
 * your Rust program from compiling.
 *
 * # Example
 *
 * ```kotlin
 * import jiff.civil.DateTime
 *
 * val d = DateTime.constant(2024, 2, 29, 21, 30, 5, 123456789)
 * check(d.date().year() == 2024)
 * check(d.date().month() == 2)
 * check(d.date().day() == 29)
 * check(d.time().hour() == 21)
 * check(d.time().minute() == 30)
 * check(d.time().second() == 5)
 * check(d.time().millisecond() == 123)
 * check(d.time().microsecond() == 456)
 * check(d.time().nanosecond() == 789)
 * ```
 */
public fun datetime(year: Short, month: Byte, day: Byte, hour: Byte, minute: Byte, second: Byte, subsecNanosecond: Int): DateTime = DateTime.constant(year, month, day, hour, minute, second, subsecNanosecond)

/**
 * Creates a new `Date` value in a `const` context.
 *
 * This is a convenience free function for [Date.constant]. It is intended
 * to provide a terse syntax for constructing `Date` values from parameters
 * that are known to be valid.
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
 * Similarly, when used in a const context, invalid parameters will prevent
 * your Rust program from compiling.
 *
 * # Example
 *
 * ```kotlin
 * val d = date(2024, 2, 29)
 * check(d.year() == 2024)
 * check(d.month() == 2)
 * check(d.day() == 29)
 * ```
 */
public fun date(year: Short, month: Byte, day: Byte): Date = Date.constant(year, month, day)

/**
 * Creates a new `Time` value in a `const` context.
 *
 * This is a convenience free function for [Time.constant]. It is intended
 * to provide a terse syntax for constructing `Time` values from parameters
 * that are known to be valid.
 *
 * # Panics
 *
 * This panics if the given values do not correspond to a valid `Time`.
 * All of the following conditions must be true:
 *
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
 * This shows an example of a valid time in a `const` context:
 *
 * ```kotlin
 * import jiff.civil.Time
 *
 * val BEDTIME: Time = Time.constant(21, 30, 5, 123456789)
 * check(BEDTIME.hour() == 21)
 * check(BEDTIME.minute() == 30)
 * check(BEDTIME.second() == 5)
 * check(BEDTIME.millisecond() == 123)
 * check(BEDTIME.microsecond() == 456)
 * check(BEDTIME.nanosecond() == 789)
 * check(BEDTIME.subsecNanosecond() == 123456789)
 * ```
 */
public fun time(hour: Byte, minute: Byte, second: Byte, subsecNanosecond: Int): Time = Time.constant(hour, minute, second, subsecNanosecond)
