// port-lint: source civil/time.rs
package io.github.kotlinmania.jiff.civil.time

import io.github.kotlinmania.jiff.civil.date.Date
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.civil.time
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
import io.github.kotlinmania.jiff.shared.util.itime.ITime
import io.github.kotlinmania.jiff.shared.util.itime.ITimeNanosecond
import io.github.kotlinmania.jiff.shared.util.itime.ITimeSecond
import io.github.kotlinmania.jiff.signedduration.SignedDuration
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.SpanRound
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.util.rangeint.Composite
import io.github.kotlinmania.jiff.util.rangeint.RInto
import io.github.kotlinmania.jiff.util.rangeint.Ri16
import io.github.kotlinmania.jiff.util.rangeint.Ri32
import io.github.kotlinmania.jiff.util.rangeint.Ri64
import io.github.kotlinmania.jiff.util.rangeint.Ri8
import io.github.kotlinmania.jiff.util.rangeint.composite
import io.github.kotlinmania.jiff.util.rangeint.toRint
import io.github.kotlinmania.jiff.util.rangeint.uncomposite
import io.github.kotlinmania.jiff.util.round.increment.forTime
import io.github.kotlinmania.jiff.util.round.mode.RoundMode
import io.github.kotlinmania.jiff.util.t.CivilDayNanosecond
import io.github.kotlinmania.jiff.util.t.CivilDaySecond
import io.github.kotlinmania.jiff.util.t.Hour
import io.github.kotlinmania.jiff.util.t.MICROS_PER_MILLI
import io.github.kotlinmania.jiff.util.t.Microsecond
import io.github.kotlinmania.jiff.util.t.Millisecond
import io.github.kotlinmania.jiff.util.t.Minute
import io.github.kotlinmania.jiff.util.t.NANOS_PER_CIVIL_DAY
import io.github.kotlinmania.jiff.util.t.NANOS_PER_HOUR
import io.github.kotlinmania.jiff.util.t.NANOS_PER_MICRO
import io.github.kotlinmania.jiff.util.t.NANOS_PER_MILLI
import io.github.kotlinmania.jiff.util.t.NANOS_PER_MINUTE
import io.github.kotlinmania.jiff.util.t.NANOS_PER_SECOND
import io.github.kotlinmania.jiff.util.t.Nanosecond
import io.github.kotlinmania.jiff.util.t.NoUnits
import io.github.kotlinmania.jiff.util.t.NoUnits128
import io.github.kotlinmania.jiff.util.t.NoUnits96
import io.github.kotlinmania.jiff.util.t.SECONDS_PER_CIVIL_DAY
import io.github.kotlinmania.jiff.util.t.Second
import io.github.kotlinmania.jiff.util.t.SpanDays
import io.github.kotlinmania.jiff.util.t.SpanNanoseconds
import io.github.kotlinmania.jiff.util.t.SubsecNanosecond
import io.github.kotlinmania.jiff.util.t.c
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.convert.AsRef
import io.github.kotlinmania.rustlang.core.convert.num.from
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.fmt.precision
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.num.checkedMul
import io.github.kotlinmania.rustlang.core.num.overflowingAdd
import io.github.kotlinmania.rustlang.core.num.saturatingAdd
import io.github.kotlinmania.rustlang.core.num.wrappingAdd
import io.github.kotlinmania.rustlang.core.num.wrappingMul
import io.github.kotlinmania.rustlang.core.num.wrappingSub
import io.github.kotlinmania.rustlang.core.ops.arith.Add
import io.github.kotlinmania.rustlang.core.ops.arith.AddAssign
import io.github.kotlinmania.rustlang.core.ops.arith.Sub
import io.github.kotlinmania.rustlang.core.ops.arith.SubAssign
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.getUnchecked
import io.github.kotlinmania.rustlang.core.time.Duration as UnsignedDuration

/**
 * A representation of civil "wall clock" time.
 *
 * Conceptually, a `Time` value corresponds to the typical hours and minutes
 * that you might see on a clock. This type also contains the second and
 * fractional subsecond (to nanosecond precision) associated with a time.
 *
 * # Civil time
 *
 * A `Time` value behaves as if it corresponds precisely to a single
 * nanosecond within a day, where all days have `86, 400` seconds. That is,
 * any given `Time` value corresponds to a nanosecond in the inclusive range
 * `[0, 86399999999999]`, where `0` corresponds to `00: 00: 00.000000000`
 * ([Time.Min]) and `86399999999999` corresponds to `23: 59: 59.999999999`
 * ([Time.Max]). Moreover, in civil time, all hours have the same number of
 * minutes, all minutes have the same number of seconds and all seconds have
 * the same number of nanoseconds.
 *
 * # Parsing and printing
 *
 * The `Time` type provides convenient trait implementations of
 * [std.str.FromStr] and [std.fmt.Display]:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.Time
 *
 * val t: Time = when (val tryResult = "15:22:45".parse(Time.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(t.toString() == "15:22:45")
 * return Result.Ok(Unit)
 * ```
 *
 * A civil `Time` can also be parsed from something that _contains_ a
 * time, but with perhaps other data (such as an offset or time zone):
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.Time
 *
 * val t: Time = when (val tryResult = "2024-06-19T15:22:45-04[America/NewYork]".parse(Time.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(t.toString() == "15:22:45")
 * return Result.Ok(Unit)
 * ```
 *
 * For more information on the specific format supported, see the
 * [`fmt.temporal`](fmt.temporal) module documentation.
 *
 * # Default value
 *
 * For convenience, this type implements the `Default` trait. Its default
 * value is midnight. i.e., `00: 00: 00.000000000`.
 *
 * # Leap seconds
 *
 * Jiff does not support leap seconds. Jiff behaves as if they don't exist.
 * The only exception is that if one parses a time with a second component
 * of `60`, then it is automatically constrained to `59`:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.Time
 * import jiff.civil.time
 *
 * val t: Time = when (val tryResult = "23:59:60".parse(Time.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(t == time(23, 59, 59, 0))
 * return Result.Ok(Unit)
 * ```
 *
 * # Comparisons
 *
 * The `Time` type provides both `Eq` and `Ord` trait implementations to
 * facilitate easy comparisons. When a time `t1` occurs before a time `t2`,
 * then `t1<t2`. For example:
 *
 * ```kotlin
 * import jiff.civil.time
 *
 * val t1 = time(7, 30, 1, 0)
 * val t2 = time(8, 10, 0, 0)
 * check(t1 < t2)
 * ```
 *
 * As mentioned above, `Time` values are not associated with timezones, and
 * thus transitions such as DST are not taken into account when comparing
 * `Time` values.
 *
 * # Arithmetic
 *
 * This type provides routines for adding and subtracting spans of time, as
 * well as computing the span of time between two `Time` values.
 *
 * For adding or subtracting spans of time, one can use any of the following
 * routines:
 *
 * * [Time.wrappingAdd] or [Time.wrappingSub] for wrapping arithmetic.
 * * [Time.checkedAdd] or [Time.checkedSub] for checked arithmetic.
 * * [Time.saturatingAdd] or [Time.saturatingSub] for saturating
 * arithmetic.
 *
 * Additionally, wrapping arithmetic is available via the `Add` and `Sub`
 * trait implementations:
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.civil.time
 *
 * val t = time(20, 10, 1, 0)
 * val span = 1.hours().minutes(49).seconds(59)
 * check(t + span == time(22, 0, 0, 0))
 * // Overflow will result in wrap-around unless using checked
 * // arithmetic explicitly.
 * val t1 = time(23, 59, 59, 999999999)
 * check(time(0, 0, 0, 0) == t1 + 1.nanoseconds())
 * ```
 *
 * Wrapping arithmetic is used by default because it corresponds to how clocks
 * showing the time of day behave in practice.
 *
 * One can compute the span of time between two times using either
 * [Time.until] or [Time.since]. It's also possible to subtract two
 * `Time` values directly via a `Sub` trait implementation:
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.civil.time
 *
 * val time1 = time(22, 0, 0, 0)
 * val time2 = time(20, 10, 1, 0)
 * check(time1 - time2 == 1.hours().minutes(49).seconds(59).fieldwise())
 * ```
 *
 * The `until` and `since` APIs are polymorphic and allow re-balancing and
 * rounding the span returned. For example, the default largest unit is hours
 * (as exemplified above), but we can ask for smaller units:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.ToSpan
 * import jiff.Unit
 * import jiff.civil.time
 *
 * val time1 = time(23, 30, 0, 0)
 * val time2 = time(7, 0, 0, 0)
 * check(when (val tryResult = time1.since(Pair(Unit.Minute, time2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 990.minutes().fieldwise())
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
 * import jiff.civil.TimeDifference
 * import jiff.civil.time
 *
 * val time1 = time(23, 30, 0, 0)
 * val time2 = time(23, 35, 59, 0)
 * check(when (val tryResult = time1.until(TimeDifference.new(time2).smallest(Unit.Minute))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 5.minutes().fieldwise())
 * // `TimeDifference` uses truncation as a rounding mode by default,
 * // but you can set the rounding mode to break ties away from zero:
 * check(when (val tryResult = time1.until(TimeDifference.new(time2).smallest(Unit.Minute).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 6.minutes().fieldwise())
 * return Result.Ok(Unit)
 * ```
 *
 * # Rounding
 *
 * A `Time` can be rounded based on a [TimeRound] configuration of smallest
 * units, rounding increment and rounding mode. Here's an example showing how
 * to round to the nearest third hour:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Unit
 * import jiff.civil.TimeRound
 * import jiff.civil.time
 *
 * val t = time(16, 27, 29, 999999999)
 * check(when (val tryResult = t.round(TimeRound.new().smallest(Unit.Hour).increment(3))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(15, 0, 0, 0))
 * // Or alternatively, make use of the `From<(Unit, Long)> for TimeRound`
 * // trait implementation:
 * check(when (val tryResult = t.round(Pair(Unit.Hour, 3))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(15, 0, 0, 0))
 * return Result.Ok(Unit)
 * ```
 *
 * See [Time.round] for more details.
 */
public open class Time(
    internal var hour: Hour,
    internal var minute: Minute,
    internal var second: Second,
    internal var subsecNanosecond: SubsecNanosecond,
) : Add<Span, Time>, AddAssign<Span>, Sub<Span, Time>, SubAssign<Span> {
    public open fun clone(): Time = Time(hour, minute, second, subsecNanosecond)

    /**
     * Create a builder for constructing a `Time` from the fields of this
     * time.
     *
     * See the methods on [TimeWith] for the different ways one can set the
     * fields of a new `Time`.
     *
     * # Example
     *
     * Unlike [Date], a [Time] is valid for all possible valid values
     * of its fields. That is, there is no way for two valid field values
     * to combine into an invalid `Time`. So, for `Time`, this builder does
     * have as much of a benefit versus an API design with methods like
     * `Time.withHour` and `Time.withMinute`. Nevertheless, this builder
     * permits settings multiple fields at the same time and performing only
     * one validity check. Moreover, this provides a consistent API with other
     * date and time types in this crate.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val t1 = time(0, 0, 24, 0)
     * val t2 = when (val tryResult = t1.with().hour(15).minute(30).millisecond(10).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(t2 == time(15, 30, 24, 10000000))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun with(): TimeWith = TimeWith.new(this)

    /**
     * Returns the "hour" component of this time.
     *
     * The value returned is guaranteed to be in the range `0 ..= 23`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.time
     *
     * val t = time(13, 35, 56, 123456789)
     * check(t.hour() == 13)
     * ```
     */
    public open fun hour(): Byte = this.hourRanged().get()

    /**
     * Returns the "minute" component of this time.
     *
     * The value returned is guaranteed to be in the range `0 ..= 59`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.time
     *
     * val t = time(13, 35, 56, 123456789)
     * check(t.minute() == 35)
     * ```
     */
    public open fun minute(): Byte = this.minuteRanged().get()

    /**
     * Returns the "second" component of this time.
     *
     * The value returned is guaranteed to be in the range `0 ..= 59`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.time
     *
     * val t = time(13, 35, 56, 123456789)
     * check(t.second() == 56)
     * ```
     */
    public open fun second(): Byte = this.secondRanged().get()

    /**
     * Returns the "millisecond" component of this time.
     *
     * The value returned is guaranteed to be in the range `0 ..= 999`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.time
     *
     * val t = time(13, 35, 56, 123456789)
     * check(t.millisecond() == 123)
     * ```
     */
    public open fun millisecond(): Short = this.millisecondRanged().get()

    /**
     * Returns the "microsecond" component of this time.
     *
     * The value returned is guaranteed to be in the range `0 ..= 999`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.time
     *
     * val t = time(13, 35, 56, 123456789)
     * check(t.microsecond() == 456)
     * ```
     */
    public open fun microsecond(): Short = this.microsecondRanged().get()

    /**
     * Returns the "nanosecond" component of this time.
     *
     * The value returned is guaranteed to be in the range `0 ..= 999`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.time
     *
     * val t = time(13, 35, 56, 123456789)
     * check(t.nanosecond() == 789)
     * ```
     */
    public open fun nanosecond(): Short = this.nanosecondRanged().get()

    /**
     * Returns the fractional nanosecond for this `Time` value.
     *
     * If you want to set this value on `Time`, then use
     * [TimeWith.subsecNanosecond] via [Time.with].
     *
     * The value returned is guaranteed to be in the range `0 ..= 999_999_999`.
     *
     * # Example
     *
     * This shows the relationship between constructing a `Time` value
     * with routines like `with().millisecond()` and accessing the entire
     * fractional part as a nanosecond:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val t = when (val tryResult = time(15, 21, 35, 0).with().millisecond(987).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(t.subsecNanosecond() == 987000000)
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: nanoseconds from a timestamp
     *
     * This shows how the fractional nanosecond part of a `Time` value
     * manifests from a specific timestamp.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.civil
     *
     * // 1,234 nanoseconds after the Unix epoch.
     * val zdt = when (val tryResult = when (val tryResult = Timestamp.new(0, 1234)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.inTz("UTC")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val time = zdt.datetime().time()
     * check(time.subsecNanosecond() == 1234)
     * // 1,234 nanoseconds before the Unix epoch.
     * val zdt1 = when (val tryResult = when (val tryResult = Timestamp.new(0, -1234)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.inTz("UTC")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val time1 = zdt1.datetime().time()
     * // The nanosecond is equal to `1_000_000_000 - 1_234`.
     * check(time1.subsecNanosecond() == 999998766)
     * // Looking at the other components of the time value might help.
     * check(time1.hour() == 23)
     * check(time1.minute() == 59)
     * check(time1.second() == 59)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun subsecNanosecond(): Int = this.subsecNanosecondRanged().get()

    /**
     * Given a [Date], this constructs a [DateTime] value with its time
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
     * val d = date(2010, 3, 14)
     * val t = time(2, 30, 0, 0)
     * check(DateTime.fromParts(d, t) == t.toDatetime(d))
     * ```
     */
    public open fun toDatetime(date: Date): DateTime = DateTime.fromParts(date, this)

    /**
     * A convenience function for constructing a [DateTime] from this time
     * on the date given by its components.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.time
     *
     * check(time(2, 30, 0, 0).on(2010, 3, 14).toString() == "2010-03-14T02:30:00")
     * ```
     *
     * One can also flip the order by making use of [Date.at]:
     *
     * ```kotlin
     * import jiff.civil.date
     *
     * check(date(2010, 3, 14).at(2, 30, 0, 0).toString() == "2010-03-14T02:30:00")
     * ```
     */
    public open fun on(year: Short, month: Byte, day: Byte): DateTime = DateTime.fromParts(Date.constant(year, month, day), this)

    /**
     * Add the given span to this time and wrap around on overflow.
     *
     * This operation accepts three different duration types: [Span],
     * [SignedDuration] or [std.time.Duration]. This is achieved via
     * `From` trait implementations for the [TimeArithmetic] type.
     *
     * # Properties
     *
     * Given times `t1` and `t2`, and a span `s`, with `t2 = t1 + s`, it
     * follows then that `t1 = t2 - s` for all values of `t1` and `s` that sum
     * to `t2`.
     *
     * In short, subtracting the given span from the sum returned by this
     * function is guaranteed to result in precisely the original time.
     *
     * # Example: available via addition operator
     *
     * This routine can be used via the `+` operator.
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.time
     *
     * val t = time(20, 10, 1, 0)
     * check(t + 1.hours().minutes(49).seconds(59) == time(22, 0, 0, 0))
     * ```
     *
     * # Example: add nanoseconds to a `Time`
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.time
     *
     * val t = time(22, 35, 1, 0)
     * check(time(22, 35, 3, 500000000) == t.wrappingAdd(2500000000L.nanoseconds()))
     * ```
     *
     * # Example: add span with multiple units
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.time
     *
     * val t = time(20, 10, 1, 0)
     * check(time(22, 0, 0, 0) == t.wrappingAdd(1.hours().minutes(49).seconds(59)))
     * ```
     *
     * # Example: adding an empty span is a no-op
     *
     * ```kotlin
     * import jiff.Span
     * import jiff.civil.time
     *
     * val t = time(20, 10, 1, 0)
     * check(t == t.wrappingAdd(Span.new()))
     * ```
     *
     * # Example: addition wraps on overflow
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import jiff.civil.time
     *
     * val t = time(23, 59, 59, 999999999)
     * check(t.wrappingAdd(1.nanoseconds()) == time(0, 0, 0, 0))
     * check(t.wrappingAdd(SignedDuration.fromNanos(1)) == time(0, 0, 0, 0))
     * check(t.wrappingAdd(Duration.fromNanos(1)) == time(0, 0, 0, 0))
     * ```
     *
     * Similarly, if there are any non-zero units greater than hours in the
     * given span, then they also result in wrapping behavior (i.e., they are
     * ignored):
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.time
     *
     * // doesn't matter what our time value is in this example
     * val t = time(0, 0, 0, 0)
     * check(t == t.wrappingAdd(1.days()))
     * ```
     */
    public open fun wrappingAdd(duration: TimeArithmetic): Time {
        val duration1: TimeArithmetic = duration
        return duration1.wrappingAdd(this)
    }

    public open fun wrappingAddSpan(span: Span): Time {
        var sum = this.toNanosecond().withoutBounds()
        sum = sum.wrappingAdd(span.getHoursRanged().withoutBounds().wrappingMul(NANOS_PER_HOUR))
        sum = sum.wrappingAdd(span.getMinutesRanged().withoutBounds().wrappingMul(NANOS_PER_MINUTE))
        sum = sum.wrappingAdd(span.getSecondsRanged().withoutBounds().wrappingMul(NANOS_PER_SECOND))
        sum = sum.wrappingAdd(span.getMillisecondsRanged().withoutBounds().wrappingMul(NANOS_PER_MILLI))
        sum = sum.wrappingAdd(span.getMicrosecondsRanged().withoutBounds().wrappingMul(NANOS_PER_MICRO))
        sum = sum.wrappingAdd(span.getNanosecondsRanged().withoutBounds())
        val civilDayNanosecond = sum % NANOS_PER_CIVIL_DAY
        return Time.fromNanosecond(civilDayNanosecond.rinto())
    }

    public open fun wrappingAddSignedDuration(duration: SignedDuration): Time {
        val start = NoUnits128.rfrom(this.toNanosecond())
        val duration1 = NoUnits128.newUnchecked(duration.asNanos())
        val end = start.wrappingAdd(duration1) % NANOS_PER_CIVIL_DAY
        return Time.fromNanosecond(end.rinto())
    }

    public open fun wrappingAddUnsignedDuration(duration: UnsignedDuration): Time {
        val start = NoUnits128.rfrom(this.toNanosecond())
        // OK because 96-bit unsigned integer can't overflow i128.
        val duration1 = I128.tryFrom(duration.asNanos()).unwrap()
        val duration2 = NoUnits128.newUnchecked(duration1)
        val duration3 = duration2 % NANOS_PER_CIVIL_DAY
        val end = start.wrappingAdd(duration3) % NANOS_PER_CIVIL_DAY
        return Time.fromNanosecond(end.rinto())
    }

    /**
     * This routine is identical to [Time.wrappingAdd] with the duration
     * negated.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import jiff.civil.time
     *
     * val t = time(0, 0, 0, 0)
     * check(t.wrappingSub(1.nanoseconds()) == time(23, 59, 59, 999999999))
     * check(t.wrappingSub(SignedDuration.fromNanos(1)) == time(23, 59, 59, 999999999))
     * check(t.wrappingSub(Duration.fromNanos(1)) == time(23, 59, 59, 999999999))
     * check(t.wrappingSub(SignedDuration.MIN) == time(15, 30, 8, 999999999))
     * check(t.wrappingSub(SignedDuration.MAX) == time(8, 29, 52, 1))
     * check(t.wrappingSub(Duration.MAX) == time(16, 59, 44, 1))
     * ```
     */
    public open fun wrappingSub(duration: TimeArithmetic): Time {
        val duration1: TimeArithmetic = duration
        return duration1.wrappingSub(this)
    }

    public open fun wrappingSubUnsignedDuration(duration: UnsignedDuration): Time {
        val start = NoUnits128.rfrom(this.toNanosecond())
        // OK because 96-bit unsigned integer can't overflow i128.
        val duration1 = I128.tryFrom(duration.asNanos()).unwrap()
        val duration2 = NoUnits128.newUnchecked(duration1)
        val end = start.wrappingSub(duration2) % NANOS_PER_CIVIL_DAY
        return Time.fromNanosecond(end.rinto())
    }

    /**
     * Add the given span to this time and return an error if the result would
     * otherwise overflow.
     *
     * This operation accepts three different duration types: [Span],
     * [SignedDuration] or [std.time.Duration]. This is achieved via
     * `From` trait implementations for the [TimeArithmetic] type.
     *
     * # Properties
     *
     * Given a time `t1` and a span `s`, and assuming `t2 = t1 + s` exists, it
     * follows then that `t1 = t2 - s` for all values of `t1` and `s` that sum
     * to a valid `t2`.
     *
     * In short, subtracting the given span from the sum returned by this
     * function is guaranteed to result in precisely the original time.
     *
     * # Errors
     *
     * If the sum would overflow the minimum or maximum timestamp values, then
     * an error is returned.
     *
     * If the given span has any non-zero units greater than hours, then an
     * error is returned.
     *
     * # Example: add nanoseconds to a `Time`
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.time
     *
     * val t = time(22, 35, 1, 0)
     * check(time(22, 35, 3, 500000000) == when (val tryResult = t.checkedAdd(2500000000L.nanoseconds())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: add span with multiple units
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.time
     *
     * val t = time(20, 10, 1, 0)
     * check(time(22, 0, 0, 0) == when (val tryResult = t.checkedAdd(1.hours().minutes(49).seconds(59))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: adding an empty span is a no-op
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Span
     * import jiff.civil.time
     *
     * val t = time(20, 10, 1, 0)
     * check(t == when (val tryResult = t.checkedAdd(Span.new())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: error on overflow
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.time
     *
     * // okay
     * val t = time(23, 59, 59, 999999998)
     * check(when (val tryResult = t.with().nanosecond(999).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = t.checkedAdd(1.nanoseconds())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // not okay
     * val t1 = time(23, 59, 59, 999999999)
     * check(t1.checkedAdd(1.nanoseconds()).isErr())
     * return Result.Ok(Unit)
     * ```
     *
     * Similarly, if there are any non-zero units greater than hours in the
     * given span, then they also result in overflow (and thus an error):
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.time
     *
     * // doesn't matter what our time value is in this example
     * val t = time(0, 0, 0, 0)
     * check(t.checkedAdd(1.days()).isErr())
     * ```
     *
     * # Example: adding absolute durations
     *
     * This shows how to add signed and unsigned absolute durations to a
     * `Time`. As with adding a `Span`, any overflow that occurs results in
     * an error.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.civil.time
     *
     * val t = time(23, 0, 0, 0)
     * val dur = SignedDuration.fromMins(30)
     * check(when (val tryResult = t.checkedAdd(dur)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(23, 30, 0, 0))
     * check(when (val tryResult = t.checkedAdd(-dur)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(22, 30, 0, 0))
     * val dur1 = Duration.new(0, 1)
     * check(when (val tryResult = t.checkedAdd(dur1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(23, 0, 0, 1))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun checkedAdd(duration: TimeArithmetic): Result<Time, Error> {
        val duration1: TimeArithmetic = duration
        return duration1.checkedAdd(this)
    }

    public open fun checkedAddSpan(span: Span): Result<Time, Error> {
        val (time, span1) = when (val tryResult = this.overflowingAdd(span)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Time, Error>(tryResult.errValue()) }
        when (val matchVal = span1.smallestNonTimeNonZeroUnitError()) {
            null -> {}
            else -> {
                val err = matchVal
                return err(err)
            }
        }
        return Result.Ok<Time, Error>(time)
    }

    public open fun checkedAddDuration(duration: SignedDuration): Result<Time, Error> {
        val original = duration
        val start = NoUnits128.rfrom(this.toNanosecond())
        val duration1 = NoUnits128.newUnchecked(duration.asNanos())
        // This can never fail because the maximum duration fits into a
        // 96-bit integer, and adding any 96-bit integer to any 64-bit
        // integer can never overflow a 128-bit integer.
        val end = start.tryCheckedAdd("nanoseconds", duration1).unwrap()
        val end1 =
            when (val tryResult = Ri64.tryRfrom("nanoseconds", end).withContext({
                err("adding signed duration {duration:?}, equal to\n                     {nanos} nanoseconds, to {time} overflowed", duration1 = original, nanos = original.asNanos(), time = this)
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Time, Error>(tryResult.errValue()) }
        return Result.Ok<Time, Error>(Time.fromNanosecond(end1))
    }

    /**
     * This routine is identical to [Time.checkedAdd] with the duration
     * negated.
     *
     * # Errors
     *
     * This has the same error conditions as [Time.checkedAdd].
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import jiff.civil.time
     *
     * val t = time(22, 0, 0, 0)
     * check(when (val tryResult = t.checkedSub(1.hours().minutes(49).seconds(59))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(20, 10, 1, 0))
     * check(when (val tryResult = t.checkedSub(SignedDuration.fromHours(1))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(21, 0, 0, 0))
     * check(when (val tryResult = t.checkedSub(Duration.fromSecs(60 * 60))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(21, 0, 0, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun checkedSub(duration: TimeArithmetic): Result<Time, Error> {
        val duration1: TimeArithmetic = duration
        return duration1.checkedNeg()?.let({ ta -> ta.checkedAdd(this) })
    }

    /**
     * This routine is identical to [Time.checkedAdd], except the
     * result saturates on overflow. That is, instead of overflow, either
     * [Time.Min] or [Time.Max] is returned.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import jiff.civil.Time
     * import jiff.civil.time
     *
     * // no saturation
     * val t = time(23, 59, 59, 999999998)
     * check(when (val tryResult = t.with().nanosecond(999).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == t.saturatingAdd(1.nanoseconds()))
     * // saturates
     * val t1 = time(23, 59, 59, 999999999)
     * check(Time.MAX == t1.saturatingAdd(1.nanoseconds()))
     * check(Time.MAX == t1.saturatingAdd(SignedDuration.MAX))
     * check(Time.MIN == t1.saturatingAdd(SignedDuration.MIN))
     * check(Time.MAX == t1.saturatingAdd(Duration.MAX))
     * return Result.Ok(Unit)
     * ```
     *
     * Similarly, if there are any non-zero units greater than hours in the
     * given span, then they also result in overflow (and thus saturation):
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.Time
     * import jiff.civil.time
     *
     * // doesn't matter what our time value is in this example
     * val t = time(0, 0, 0, 0)
     * check(Time.MAX == t.saturatingAdd(1.days()))
     * ```
     */
    public open fun saturatingAdd(duration: TimeArithmetic): Time {
        val duration1: TimeArithmetic = duration
        return (this.checkedAdd(duration1) ?: run {
            if (duration1.isNegative()) {
                Time.MIN
            } else {
                Time.MAX
            }
        })
    }

    /**
     * This routine is identical to [Time.saturatingAdd] with the duration
     * negated.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import jiff.civil.Time
     * import jiff.civil.time
     *
     * // no saturation
     * val t = time(0, 0, 0, 1)
     * check(when (val tryResult = t.with().nanosecond(0).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == t.saturatingSub(1.nanoseconds()))
     * // saturates
     * val t1 = time(0, 0, 0, 0)
     * check(Time.MIN == t1.saturatingSub(1.nanoseconds()))
     * check(Time.MIN == t1.saturatingSub(SignedDuration.MAX))
     * check(Time.MAX == t1.saturatingSub(SignedDuration.MIN))
     * check(Time.MIN == t1.saturatingSub(Duration.MAX))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun saturatingSub(duration: TimeArithmetic): Time {
        val duration1: TimeArithmetic = duration
        val duration2 = when (val tryResult = duration1.checkedNeg()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Time.MIN }
        return this.saturatingAdd(duration2)
    }

    /**
     * Adds the given span to the this time value, and returns the resulting
     * time with any overflowing amount in the span returned.
     *
     * This isn't part of the public API because it seems a little odd, and
     * I'm unsure of its use case. Overall this routine is a bit specialized
     * and I'm not sure how generally useful it is. But it is used in crucial
     * points in other parts of this crate.
     *
     * If you want this public, please file an issue and discuss your use
     * case: https://github.com/BurntSushi/jiff/issues/new
     */
    public open fun overflowingAdd(span: Span): Result<Pair<Time, Span>, Error> {
        when (val matchVal = span.smallestNonTimeNonZeroUnitError()) {
            null -> {}
            else -> {
                val err = matchVal
                return err(err)
            }
        }
        val spanNanos = span.toInvariantNanoseconds()
        val timeNanos = this.toNanosecond()
        val sum = spanNanos + timeNanos
        val days = when (val tryResult = SpanDays.tryNew("overflowing-days", sum.divFloor(NANOS_PER_CIVIL_DAY))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Pair<Time, Span>, Error>(tryResult.errValue()) }
        val timeNanos1 = sum.remFloor(NANOS_PER_CIVIL_DAY)
        val time = Time.fromNanosecond(timeNanos1.rinto())
        return Result.Ok<Pair<Time, Span>, Error>(Pair(time, Span.new().daysRanged(days)))
    }

    /**
     * Like `overflowingAdd`, but with `SignedDuration`.
     *
     * This is used for datetime arithmetic, when adding to the time
     * component overflows into days (always 24 hours).
     */
    public open fun overflowingAddDuration(duration: SignedDuration): Result<Pair<Time, SignedDuration>, Error> {
        if (this.subsecNanosecond() != 0 || duration.subsecNanos() != 0) {
            return this.overflowingAddDurationGeneral(duration)
        }
        val start = NoUnits.rfrom(this.toSecond())
        val durationSecs = NoUnits.newUnchecked(duration.asSecs())
        // This can fail if the duration is near its min or max values, and
        // thus we fall back to the more general (but slower) implementation
        // that uses 128-bit integers.
        val sum = start.checkedAdd(durationSecs) ?: return this.overflowingAddDurationGeneral(duration)
        val days = when (val tryResult = SpanDays.tryNew("overflowing-days", sum.divFloor(SECONDS_PER_CIVIL_DAY))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Pair<Time, SignedDuration>, Error>(tryResult.errValue()) }
        val timeSecs = sum.remFloor(SECONDS_PER_CIVIL_DAY)
        val time = Time.fromSecond(timeSecs.rinto())
        // OK because of the constraint imposed by t.SpanDays.
        val hours = Long.from(days).checkedMul(24L)!!
        return Result.Ok<Pair<Time, SignedDuration>, Error>(Pair(time, SignedDuration.fromHours(hours)))
    }

    /**
     * Like `overflowingAdd`, but with `SignedDuration`.
     *
     * This is used for datetime arithmetic, when adding to the time
     * component overflows into days (always 24 hours).
     */
    public open fun overflowingAddDurationGeneral(duration: SignedDuration): Result<Pair<Time, SignedDuration>, Error> {
        val start = NoUnits128.rfrom(this.toNanosecond())
        val duration1 = NoUnits96.newUnchecked(duration.asNanos())
        // This can never fail because the maximum duration fits into a
        // 96-bit integer, and adding any 96-bit integer to any 64-bit
        // integer can never overflow a 128-bit integer.
        val sum = start.tryCheckedAdd("nanoseconds", duration1).unwrap()
        val days = when (val tryResult = SpanDays.tryNew("overflowing-days", sum.divFloor(NANOS_PER_CIVIL_DAY))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Pair<Time, SignedDuration>, Error>(tryResult.errValue()) }
        val timeNanos = sum.remFloor(NANOS_PER_CIVIL_DAY)
        val time = Time.fromNanosecond(timeNanos.rinto())
        // OK because of the constraint imposed by t.SpanDays.
        val hours = Long.from(days).checkedMul(24L)!!
        return Result.Ok<Pair<Time, SignedDuration>, Error>(Pair(time, SignedDuration.fromHours(hours)))
    }

    /**
     * Returns a span representing the elapsed time from this time until
     * the given `other` time.
     *
     * When `other` is earlier than this time, the span returned will be
     * negative.
     *
     * Depending on the input provided, the span returned is rounded. It may
     * also be balanced down to smaller units than the default. By default,
     * the span returned is balanced such that the biggest possible unit is
     * hours.
     *
     * This operation is configured by providing a [TimeDifference]
     * value. Since this routine accepts anything that implements
     * `Into<TimeDifference>`, once can pass a `Time` directly. One
     * can also pass a `(Unit, Time)`, where `Unit` is treated as
     * [TimeDifference.largest].
     *
     * # Properties
     *
     * As long as no rounding is requested, it is guaranteed that adding the
     * span returned to the `other` time will always equal this time.
     *
     * # Errors
     *
     * An error can occur if `TimeDifference` is misconfigured. For example,
     * if the smallest unit provided is bigger than the largest unit, or if
     * the largest unit is bigger than [Unit.Hour].
     *
     * It is guaranteed that if one provides a time with the default
     * [TimeDifference] configuration, then this routine will never fail.
     *
     * # Examples
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.time
     *
     * val t1 = time(22, 35, 1, 0)
     * val t2 = time(22, 35, 3, 500000000)
     * check(when (val tryResult = t1.until(t2)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 2.seconds().milliseconds(500).fieldwise())
     * // Flipping the dates is fine, but you'll get a negative span.
     * check(when (val tryResult = t2.until(t1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == -2.seconds().milliseconds(500).fieldwise())
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: using smaller units
     *
     * This example shows how to contract the span returned to smaller units.
     * This makes use of a `From<(Unit, Time)> for TimeDifference`
     * trait implementation.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.time
     *
     * val t1 = time(3, 24, 30, 3500)
     * val t2 = time(15, 30, 0, 0)
     * // The default limits spans to using "hours" as the biggest unit.
     * val span = when (val tryResult = t1.until(t2)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span.toString() == "PT12H5M29.9999965S")
     * // But we can ask for smaller units, like capping the biggest unit
     * // to minutes instead of hours.
     * val span1 = when (val tryResult = t1.until(Pair(Unit.Minute, t2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1.toString() == "PT725M29.9999965S")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun until(other: TimeDifference): Result<Span, Error> {
        val args: TimeDifference = other
        val span = when (val tryResult = args.untilWithLargestUnit(this)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return if (args.roundingMayChangeSpan()) {
            span.round(args.round)
        } else {
            Result.Ok<Span, Error>(span)
        }
    }

    /**
     * This routine is identical to [Time.until], but the order of the
     * parameters is flipped.
     *
     * # Errors
     *
     * This has the same error conditions as [Time.until].
     *
     * # Example
     *
     * This routine can be used via the `-` operator. Since the default
     * configuration is used and because a `Span` can represent the difference
     * between any two possible times, it will never panic.
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.time
     *
     * val earlier = time(1, 0, 0, 0)
     * val later = time(22, 30, 0, 0)
     * check(later - earlier == 21.hours().minutes(30).fieldwise())
     * ```
     */
    public open fun since(other: TimeDifference): Result<Span, Error> {
        val args: TimeDifference = other
        val span = -when (val tryResult = args.untilWithLargestUnit(this)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return if (args.roundingMayChangeSpan()) {
            span.round(args.round)
        } else {
            Result.Ok<Span, Error>(span)
        }
    }

    /**
     * Returns an absolute duration representing the elapsed time from this
     * time until the given `other` time.
     *
     * When `other` occurs before this time, then the duration returned will
     * be negative.
     *
     * Unlike [Time.until], this returns a duration corresponding to a
     * 96-bit integer of nanoseconds between two times. In this case of
     * computing durations between civil times where all days are assumed to
     * be 24 hours long, the duration returned will always be less than 24
     * hours.
     *
     * # Fallibility
     *
     * This routine never panics or returns an error. Since there are no
     * configuration options that can be incorrectly provided, no error is
     * possible when calling this routine. In contrast, [Time.until] can
     * return an error in some cases due to misconfiguration. But like this
     * routine, [Time.until] never panics or returns an error in its
     * default configuration.
     *
     * # When should I use this versus [Time.until]?
     *
     * See the type documentation for [SignedDuration] for the section on
     * when one should use [Span] and when one should use `SignedDuration`.
     * In short, use `Span` (and therefore `Time.until`) unless you have a
     * specific reason to do otherwise.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.civil.time
     *
     * val t1 = time(22, 35, 1, 0)
     * val t2 = time(22, 35, 3, 500000000)
     * check(t1.durationUntil(t2) == SignedDuration.new(2, 500000000))
     * // Flipping the time is fine, but you'll get a negative duration.
     * check(t2.durationUntil(t1) == -SignedDuration.new(2, 500000000))
     * ```
     *
     * # Example: difference with [Time.until]
     *
     * Since the difference between two civil times is always expressed in
     * units of hours or smaller, and units of hours or smaller are always
     * uniform, there is no "expressive" difference between this routine and
     * `Time.until`. The only difference is that this routine returns a
     * `SignedDuration` and `Time.until` returns a [Span]. Moreover, since
     * the difference is always less than 24 hours, the return values can
     * always be infallibly and losslessly converted between each other:
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.Span
     * import jiff.civil.time
     *
     * val t1 = time(22, 35, 1, 0)
     * val t2 = time(22, 35, 3, 500000000)
     * val dur = t1.durationUntil(t2)
     * // Guaranteed to never fail because the duration
     * // between two civil times never exceeds the limits
     * // of a `Span`.
     * val span = Span.tryFrom(dur).unwrap()
     * check(span == Span.new().seconds(2).milliseconds(500).fieldwise())
     * // Guaranteed to succeed and always return the original
     * // duration because the units are always hours or smaller,
     * // and thus uniform. This means a relative datetime is
     * // never required to do this conversion.
     * val dur1 = SignedDuration.tryFrom(span).unwrap()
     * check(dur1 == SignedDuration.new(2, 500000000))
     * ```
     *
     * This conversion guarantee also applies to [Time.until] since it
     * always returns a balanced span. That is, it never returns spans like
     * `1 second 1000 milliseconds`. (Those cannot be losslessly converted to
     * a `SignedDuration` since a `SignedDuration` is only represented as a
     * single 96-bit integer of nanoseconds.)
     *
     * # Example: getting an unsigned duration
     *
     * If you're looking to find the duration between two times as a
     * [std.time.Duration], you'll need to use this method to get a
     * [SignedDuration] and then convert it to a `std.time.Duration`:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.Span
     * import jiff.civil.time
     *
     * val t1 = time(22, 35, 1, 0)
     * val t2 = time(22, 35, 3, 500000000)
     * val dur = when (val tryResult = Duration.tryFrom(t1.durationUntil(t2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dur == Duration.new(2, 500000000))
     * // Note that unsigned durations cannot represent all
     * // possible differences! If the duration would be negative,
     * // then the conversion fails:
     * check(Duration.tryFrom(t2.durationUntil(t1)).isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun durationUntil(other: Time): SignedDuration = SignedDuration.timeUntil(this, other)

    /**
     * This routine is identical to [Time.durationUntil], but the order of
     * the parameters is flipped.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.civil.time
     *
     * val earlier = time(1, 0, 0, 0)
     * val later = time(22, 30, 0, 0)
     * check(later.durationSince(earlier) == SignedDuration.fromSecs((21 * 60 * 60) + (30 * 60)))
     * ```
     */
    public open fun durationSince(other: Time): SignedDuration = SignedDuration.timeUntil(other, this)

    /**
     * Rounds this time according to the [TimeRound] configuration given.
     *
     * The principal option is [TimeRound.smallest], which allows one
     * to configure the smallest units in the returned time. Rounding
     * is what determines whether that unit should keep its current value
     * or whether it should be incremented. Moreover, the amount it should
     * be incremented can be configured via [TimeRound.increment].
     * Finally, the rounding strategy itself can be configured via
     * [TimeRound.mode].
     *
     * Note that this routine is generic and accepts anything that
     * implements `Into<TimeRound>`. Some notable implementations are:
     *
     * * `From<Unit> for Round`, which will automatically create a
     * `TimeRound.new().smallest(unit)` from the unit provided.
     * * `From<(Unit, Long)> for Round`, which will automatically create a
     * `TimeRound.new().smallest(unit).increment(number)` from the unit
     * and increment provided.
     *
     * # Errors
     *
     * This returns an error if the smallest unit configured on the given
     * [TimeRound] is bigger than hours.
     *
     * The rounding increment must divide evenly into the next highest unit
     * after the smallest unit configured (and must not be equivalent to it).
     * For example, if the smallest unit is [Unit.Nanosecond], then *some*
     * of the valid values for the rounding increment are `1`, `2`, `4`, `5`,
     * `100` and `500`. Namely, any integer that divides evenly into `1, 000`
     * nanoseconds since there are `1, 000` nanoseconds in the next highest
     * unit (microseconds).
     *
     * This can never fail because of overflow for any input. The only
     * possible errors are "configuration" errors.
     *
     * # Example
     *
     * This is a basic example that demonstrates rounding a datetime to the
     * nearest second. This also demonstrates calling this method with the
     * smallest unit directly, instead of constructing a `TimeRound` manually.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Unit
     * import jiff.civil.time
     *
     * val t = time(15, 45, 10, 123456789)
     * check(when (val tryResult = t.round(Unit.Second)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(15, 45, 10, 0))
     * val t1 = time(15, 45, 10, 500000001)
     * check(when (val tryResult = t1.round(Unit.Second)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(15, 45, 11, 0))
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
     * import jiff.civil.TimeRound
     * import jiff.civil.time
     *
     * val t = time(15, 45, 10, 999999999)
     * check(when (val tryResult = t.round(Unit.Second)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(15, 45, 11, 0))
     * // The default will round up to the next second for any fraction
     * // greater than or equal to 0.5. But truncation will always round
     * // toward zero.
     * check(when (val tryResult = t.round(TimeRound.new().smallest(Unit.Second).mode(RoundMode.Trunc))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(15, 45, 10, 0))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: rounding to the nearest 5 minute increment
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Unit
     * import jiff.civil.time
     *
     * // rounds down
     * val t = time(15, 27, 29, 999999999)
     * check(when (val tryResult = t.round(Pair(Unit.Minute, 5))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(15, 25, 0, 0))
     * // rounds up
     * val t1 = time(15, 27, 30, 0)
     * check(when (val tryResult = t1.round(Pair(Unit.Minute, 5))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(15, 30, 0, 0))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: rounding wraps around on overflow
     *
     * This example demonstrates that it's possible for this operation to
     * overflow, and as a result, have the time wrap around.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Unit
     * import jiff.civil.Time
     *
     * val t = Time.MAX
     * check(when (val tryResult = t.round(Unit.Hour)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == Time.MIN)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun round(options: TimeRound): Result<Time, Error> {
        val options1: TimeRound = options
        return options1.round(this)
    }

    /**
     * Return an iterator of periodic times determined by the given span.
     *
     * The given span may be negative, in which case, the iterator will move
     * backwards through time. The iterator won't stop until either the span
     * itself overflows, or it would otherwise exceed the minimum or maximum
     * `Time` value.
     *
     * # Example: visiting every third hour
     *
     * This shows how to visit each third hour of a 24 hour time interval:
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.Time
     * import jiff.civil.time
     *
     * val start = Time.MIN
     * val everyThirdHour = Vec.new()
     * for (t in start.series(3.hours())) {
     *     everyThirdHour.push(t)
     * }
     * check(everyThirdHour == Vec.from(listOf(time(0, 0, 0, 0), time(3, 0, 0, 0), time(6, 0, 0, 0), time(9, 0, 0, 0), time(12, 0, 0, 0), time(15, 0, 0, 0), time(18, 0, 0, 0), time(21, 0, 0, 0))))
     * ```
     *
     * Or go backwards every 6.5 hours:
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.Time
     * import jiff.civil.time
     *
     * val start = time(23, 0, 0, 0)
     * val times: Vec<Time, Global> = Vec.from(start.series(-6.hours().minutes(30)).toList())
     * check(times == Vec.from(listOf(time(23, 0, 0, 0), time(16, 30, 0, 0), time(10, 0, 0, 0), time(3, 30, 0, 0))))
     * ```
     */
    public open fun series(period: Span): TimeSeries = TimeSeries(start = this, period = period, step = 0L)

    /**
     * Parsing and formatting using a "printf"-style API.
     */
    /**
     * Formats this civil time according to the given `format`.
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
     * This example shows how to format a civil time in a 12 hour clock with
     * no padding for the hour:
     *
     * ```kotlin
     * import jiff.civil.time
     *
     * val t = time(16, 30, 59, 0)
     * val string = t.strftime("%-I:%M%P").toString()
     * check(string == "4:30pm")
     * ```
     *
     * Note that one can round a `Time` before formatting. For example, to
     * round to the nearest minute:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Unit
     * import jiff.civil.time
     *
     * val t = time(16, 30, 59, 0)
     * val string = when (val tryResult = t.round(Unit.Minute)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.strftime("%-I:%M%P").toString()
     * check(string == "4:31pm")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun strftime(format: List<UByte>): Display = Display(fmt = format, tm = BrokenDownTime.from((this)))

    /**
     * Crate internal APIs.
     *
     * Many of these are mirrors of the public API, but on ranged types. These
     * are often much more convenient to use in composition with other parts of
     * the crate that also use ranged integer types. And this often permits the
     * routines to be infallible and (possibly) zero-cost.
     */
    /**
     * Set the fractional parts of this time to the given units via ranged
     * types.
     */
    public open fun withSubsecPartsRanged(millisecond: RInto<Millisecond>, microsecond: RInto<Microsecond>, nanosecond: RInto<Nanosecond>): Time {
        val millisecond1 = Ri32.rfrom(millisecond.rinto())
        val microsecond1 = Ri32.rfrom(microsecond.rinto())
        val nanosecond1 = Ri32.rfrom(nanosecond.rinto())
        var subsecNanosecond = millisecond1 * MICROS_PER_MILLI * NANOS_PER_MICRO
        subsecNanosecond += microsecond1 * NANOS_PER_MICRO
        subsecNanosecond += nanosecond1
        return this.let { structBase0 -> Time(hour = structBase0.hour, minute = structBase0.minute, second = structBase0.second, subsecNanosecond = subsecNanosecond.rinto()) }
    }

    public open fun hourRanged(): Hour = this.hour

    public open fun minuteRanged(): Minute = this.minute

    public open fun secondRanged(): Second = this.second

    public open fun millisecondRanged(): Millisecond {
        val micros = this.subsecNanosecondRanged() / NANOS_PER_MICRO
        val millis = micros / MICROS_PER_MILLI
        return millis.rinto()
    }

    public open fun microsecondRanged(): Microsecond {
        val micros = this.subsecNanosecondRanged() / NANOS_PER_MICRO
        val onlyMicros = micros % MICROS_PER_MILLI
        return onlyMicros.rinto()
    }

    public open fun nanosecondRanged(): Nanosecond {
        val onlyNanos = this.subsecNanosecondRanged() % NANOS_PER_MICRO
        return onlyNanos.rinto()
    }

    public open fun subsecNanosecondRanged(): SubsecNanosecond = this.subsecNanosecond

    public open fun untilNanoseconds(other: Time): SpanNanoseconds {
        val t1 = SpanNanoseconds.rfrom(this.toNanosecond())
        val t2 = SpanNanoseconds.rfrom(other.toNanosecond())
        return t2 - t1
    }

    /**
     * Converts this time value to the number of seconds that has elapsed
     * since `00: 00: 00`. This completely ignores seconds. Callers should
     * likely ensure that the fractional second component is zero.
     *
     * The maximum possible value that can be returned represents the time
     * `23: 59: 59`.
     */
    public open fun toSecond(): CivilDaySecond = this.toItime().map({ x -> x.toSecond().second }).toRint()

    /**
     * Converts this time value to the number of nanoseconds that has elapsed
     * since `00: 00: 00.000000000`.
     *
     * The maximum possible value that can be returned represents the time
     * `23: 59: 59.999999999`.
     */
    public open fun toNanosecond(): CivilDayNanosecond = this.toItime().map({ x -> x.toNanosecond().nanosecond }).toRint()

    public open fun toItime(): Composite<ITime> = composite(hour, this, hour, minute, this, minute, second, this, second, subsecNanosecond, this, subsecNanosecond, ITime, hour, minute, second, subsecNanosecond)

    public open fun toItimeConst(): ITime = ITime(hour = this.hour.getUnchecked(), minute = this.minute.getUnchecked(), second = this.second.getUnchecked(), subsecNanosecond = this.subsecNanosecond.getUnchecked())

    /**
     * Converts a `Time` into a human readable time string.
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
     * import jiff.civil.time
     *
     * val t = time(7, 0, 0, 123000000)
     * check(RustAllocString.from("$t") == "07:00:00.123000")
     * // Precision values greater than 9 are clamped to 9.
     * check(RustAllocString.from("$t") == "07:00:00.123000000")
     * // A precision of 0 implies the entire fractional
     * // component is always truncated.
     * check(RustAllocString.from("$t") == "07:00:00")
     * ```
     */
    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = run { f.append((this).toString()); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }

    /**
     * Converts a `Time` into an ISO 8601 compliant string.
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
     * import jiff.civil.time
     *
     * val t = time(7, 0, 0, 123000000)
     * check(RustAllocString.from("$t") == "07:00:00.123000")
     * // Precision values greater than 9 are clamped to 9.
     * check(RustAllocString.from("$t") == "07:00:00.123000000")
     * // A precision of 0 implies the entire fractional
     * // component is always truncated.
     * check(RustAllocString.from("$t") == "07:00:00")
     * ```
     */
    public open fun fmtDisplay(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> {
        val precision = f.precision()?.let({ p -> UByte.tryFrom(p).unwrapOr(UByte.MAX_VALUE) })
        return DateTimePrinter.new().precision(precision).printTime(this, StdFmtWrite(f)).mapErr({ io.github.kotlinmania.rustlang.core.fmt.Error() })
    }

    /**
     * Adds a span of time. This uses wrapping arithmetic.
     *
     * For checked arithmetic, see [Time.checkedAdd].
     */
    public override fun add(rhs: Span): Time = this.wrappingAdd(rhs)

    /**
     * Adds a span of time in place. This uses wrapping arithmetic.
     *
     * For checked arithmetic, see [Time.checkedAdd].
     */
    public override fun addAssign(rhs: Span) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    /**
     * Subtracts a span of time. This uses wrapping arithmetic.
     *
     * For checked arithmetic, see [Time.checkedSub].
     */
    public override fun sub(rhs: Span): Time = this.wrappingSub(rhs)

    /**
     * Subtracts a span of time in place. This uses wrapping arithmetic.
     *
     * For checked arithmetic, see [Time.checkedSub].
     */
    public override fun subAssign(rhs: Span) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    /**
     * Computes the span of time between two times.
     *
     * This will return a negative span when the time being subtracted is greater.
     *
     * Since this uses the default configuration for calculating a span between
     * two times (no rounding and largest units is hours), this will never panic
     * or fail in any way.
     *
     * To configure the largest unit or enable rounding, use [Time.since].
     */
    public override fun sub(rhs: Time): Span = this.since(rhs).expect("since never fails when given Time")

    /**
     * Adds a signed duration of time. This uses wrapping arithmetic.
     *
     * For checked arithmetic, see [Time.checkedAdd].
     */
    public override fun add(rhs: SignedDuration): Time = this.wrappingAdd(rhs)

    /**
     * Adds a signed duration of time in place. This uses wrapping arithmetic.
     *
     * For checked arithmetic, see [Time.checkedAdd].
     */
    public override fun addAssign(rhs: SignedDuration) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    /**
     * Subtracts a signed duration of time. This uses wrapping arithmetic.
     *
     * For checked arithmetic, see [Time.checkedSub].
     */
    public override fun sub(rhs: SignedDuration): Time = this.wrappingSub(rhs)

    /**
     * Subtracts a signed duration of time in place. This uses wrapping arithmetic.
     *
     * For checked arithmetic, see [Time.checkedSub].
     */
    public override fun subAssign(rhs: SignedDuration) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    /**
     * Adds an unsigned duration of time. This uses wrapping arithmetic.
     *
     * For checked arithmetic, see [Time.checkedAdd].
     */
    public override fun add(rhs: UnsignedDuration): Time = this.wrappingAdd(rhs)

    /**
     * Adds an unsigned duration of time in place. This uses wrapping arithmetic.
     *
     * For checked arithmetic, see [Time.checkedAdd].
     */
    public override fun addAssign(rhs: UnsignedDuration) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    /**
     * Subtracts an unsigned duration of time. This uses wrapping arithmetic.
     *
     * For checked arithmetic, see [Time.checkedSub].
     */
    public override fun sub(rhs: UnsignedDuration): Time = this.wrappingSub(rhs)

    /**
     * Subtracts an unsigned duration of time in place. This uses wrapping
     * arithmetic.
     *
     * For checked arithmetic, see [Time.checkedSub].
     */
    public override fun subAssign(rhs: UnsignedDuration) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    public override operator fun plus(rhs: Span): Time = this.add(rhs)

    public override operator fun minus(rhs: Span): Time = this.sub(rhs)

    public override operator fun minus(rhs: Time): Span = this.sub(rhs)

    public override operator fun plus(rhs: SignedDuration): Time = this.add(rhs)

    public override operator fun minus(rhs: SignedDuration): Time = this.sub(rhs)

    public override operator fun plus(rhs: UnsignedDuration): Time = this.add(rhs)

    public override operator fun minus(rhs: UnsignedDuration): Time = this.sub(rhs)

    public companion object {
        /**
         * The minimum representable time value.
         *
         * This corresponds to `00: 00: 00.000000000`.
         */
        public val MIN: Time = Time.midnight()

        /**
         * The maximum representable time value.
         *
         * This corresponds to `23: 59: 59.999999999`.
         */
        public val MAX: Time = Time.constant(23, 59, 59, 999999999)

        /**
         * Creates a new `Time` value from its component hour, minute, second and
         * fractional subsecond (up to nanosecond precision) values.
         *
         * To set the component values of a time after creating it, use
         * [TimeWith] via [Time.with] to build a new [Time] from the fields
         * of an existing time.
         *
         * # Errors
         *
         * This returns an error unless *all* of the following conditions are
         * true:
         *
         * * `0 <= hour <= 23`
         * * `0 <= minute <= 59`
         * * `0 <= second <= 59`
         * * `0 <= subsecNanosecond <= 999, 999, 999`
         *
         * # Example
         *
         * This shows an example of a valid time:
         *
         * ```kotlin
         * import jiff.civil.Time
         *
         * val t = Time.new(21, 30, 5, 123456789).unwrap()
         * check(t.hour() == 21)
         * check(t.minute() == 30)
         * check(t.second() == 5)
         * check(t.millisecond() == 123)
         * check(t.microsecond() == 456)
         * check(t.nanosecond() == 789)
         * ```
         *
         * This shows an example of an invalid time:
         *
         * ```kotlin
         * import jiff.civil.Time
         *
         * check(Time.new(21, 30, 60, 0).isErr())
         * ```
         */
        public fun new(hour: Byte, minute: Byte, second: Byte, subsecNanosecond: Int): Result<Time, Error> {
            val hour1 = when (val tryResult = Ri8.tryNew("hour", hour)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Time, Error>(tryResult.errValue()) }
            val minute1 = when (val tryResult = Ri8.tryNew("minute", minute)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Time, Error>(tryResult.errValue()) }
            val second1 = when (val tryResult = Ri8.tryNew("second", second)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Time, Error>(tryResult.errValue()) }
            val subsecNanosecond1 = when (val tryResult = Ri32.tryNew("subsec_nanosecond", subsecNanosecond)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Time, Error>(tryResult.errValue()) }
            return Result.Ok<Time, Error>(Time.newRanged(hour1, minute1, second1, subsecNanosecond1))
        }

        /**
         * Creates a new `Time` value in a `const` context.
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
        public fun constant(hour: Byte, minute: Byte, second: Byte, subsecNanosecond: Int): Time {
            if (!Ri8.contains(hour)) {
                error("invalid hour")
            }
            if (!Ri8.contains(minute)) {
                error("invalid minute")
            }
            if (!Ri8.contains(second)) {
                error("invalid second")
            }
            if (!Ri32.contains(subsecNanosecond)) {
                error("invalid nanosecond")
            }
            val hour1 = Ri8.newUnchecked(hour)
            val minute1 = Ri8.newUnchecked(minute)
            val second1 = Ri8.newUnchecked(second)
            val subsecNanosecond1 = Ri32.newUnchecked(subsecNanosecond)
            return Time(hour = hour1, minute = minute1, second = second1, subsecNanosecond = subsecNanosecond1)
        }

        /**
         * Returns the first moment of time in a day.
         *
         * Specifically, this has the `hour`, `minute`, `second`, `millisecond`,
         * `microsecond` and `nanosecond` fields all set to `0`.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.civil.Time
         *
         * val t = Time.midnight()
         * check(t.hour() == 0)
         * check(t.minute() == 0)
         * check(t.second() == 0)
         * check(t.millisecond() == 0)
         * check(t.microsecond() == 0)
         * check(t.nanosecond() == 0)
         * ```
         */
        public fun midnight(): Time = Time.constant(0, 0, 0, 0)

        /**
         * Parses a civil time in `input` matching the given `format`.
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
         * construct a civil time. For example, if an offset wasn't parsed.
         *
         * # Example
         *
         * This example shows how to parse a civil time:
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.civil.Time
         *
         * // Parse with a 12-hour clock.
         * val time = when (val tryResult = Time.strptime("%I:%M%P", "4:30pm")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(time.toString() == "16:30:00")
         * return Result.Ok(Unit)
         * ```
         */
        public fun strptime(format: AsRef<List<UByte>>, input: AsRef<List<UByte>>): Result<Time, Error> = parse(format, input).andThen({ tm -> tm.toTime() })

        public fun newRanged(hour: RInto<Hour>, minute: RInto<Minute>, second: RInto<Second>, subsecNanosecond: RInto<SubsecNanosecond>): Time = Time(hour = hour.rinto(), minute = minute.rinto(), second = second.rinto(), subsecNanosecond = subsecNanosecond.rinto())

        /**
         * Converts the given second to a time value. The second should correspond
         * to the number of seconds that have elapsed since `00: 00: 00`. The
         * fractional second component of the `Time` returned is always `0`.
         */
        public fun fromSecond(second: CivilDaySecond): Time {
            val second1 = composite(second, ITimeSecond, second)
            return Time.fromItime(second1.map({ x -> x.toTime() }))
        }

        /**
         * Converts the given nanosecond to a time value. The nanosecond should
         * correspond to the number of nanoseconds that have elapsed since
         * `00: 00: 00.000000000`.
         */
        public fun fromNanosecond(nanosecond: CivilDayNanosecond): Time {
            val nano = composite(nanosecond, ITimeNanosecond, nanosecond)
            return Time.fromItime(nano.map({ x -> x.toTime() }))
        }

        public fun fromItime(itime: Composite<ITime>): Time {
            val tupleVal = uncomposite(itime, c, c, hour, c, minute, c, second, c, subsecNanosecond)
            val hour = tupleVal[0]
            val minute = tupleVal[1]
            val second = tupleVal[2]
            val subsecNanosecond = tupleVal[3]
            return Time(hour = hour.toRint(), minute = minute.toRint(), second = second.toRint(), subsecNanosecond = subsecNanosecond.toRint())
        }

        public fun default(): Time = Time.midnight()

        public fun fromStr(string: String): Result<Time, Error> = DEFAULT_DATETIME_PARSER.parseTime(string)

        public fun from(dt: DateTime): Time = dt.time()

        public fun from(zdt: Zoned): Time = zdt.datetime().time()

        public fun fromZoned(zdt: Zoned): Time = zdt.datetime().time()
    }
}

/**
 * An iterator over periodic times, created by [Time.series].
 *
 * It is exhausted when the next value would exceed a [Span] or [Time]
 * value.
 */
public open class TimeSeries(
    public var start: Time,
    public var period: Span,
    public var step: Long,
) : Iterable<Time> {
    override fun iterator(): Iterator<Time> = object : AbstractIterator<Time>() {
        override fun computeNext() {
            when (val v = this@TimeSeries.next()) {
                null -> done()
                else -> setNext(v)
            }
        }
    }

    public open fun clone(): TimeSeries = TimeSeries(start, period, step)

    public open fun next(): Time? {
        val span = (this.period.checkedMul(this.step).ok() ?: return null)
        this.step = (this.step.checkedAdd(1L) ?: return null)
        val time = (this.start.checkedAdd(span).ok() ?: return null)
        return time
    }

    public companion object
}

/**
 * Options for [Time.checkedAdd] and [Time.checkedSub].
 *
 * This type provides a way to ergonomically add one of a few different
 * duration types to a [Time].
 *
 * The main way to construct values of this type is with its `From` trait
 * implementations:
 *
 * * `From<Span> for TimeArithmetic` adds (or subtracts) the given span to the
 * receiver time.
 * * `From<SignedDuration> for TimeArithmetic` adds (or subtracts)
 * the given signed duration to the receiver time.
 * * `From<std.time.Duration> for TimeArithmetic` adds (or subtracts)
 * the given unsigned duration to the receiver time.
 *
 * # Example
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.core.time.Duration
 * import jiff.SignedDuration
 * import jiff.ToSpan
 * import jiff.civil.time
 *
 * val t = time(0, 0, 0, 0)
 * check(when (val tryResult = t.checkedAdd(2.hours())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(2, 0, 0, 0))
 * check(when (val tryResult = t.checkedAdd(SignedDuration.fromHours(2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(2, 0, 0, 0))
 * check(when (val tryResult = t.checkedAdd(Duration.fromSecs(2 * 60 * 60))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(2, 0, 0, 0))
 * return Result.Ok(Unit)
 * ```
 */
public open class TimeArithmetic(
    public var duration: Duration,
) {
    public open fun clone(): TimeArithmetic = TimeArithmetic(duration)

    public open fun wrappingAdd(time: Time): Time =
        when (val matchVal = this.duration) {
            is Duration.Span -> {
                val (span) = matchVal
                time.wrappingAddSpan(span)
            }
            is Duration.Signed -> {
                val (sdur) = matchVal
                time.wrappingAddSignedDuration(sdur)
            }
            is Duration.Unsigned -> {
                val (udur) = matchVal
                time.wrappingAddUnsignedDuration(udur)
            }
        }

    public open fun wrappingSub(time: Time): Time =
        when (val matchVal = this.duration) {
            is Duration.Span -> {
                val (span) = matchVal
                time.wrappingAddSpan(span.negate())
            }
            is Duration.Signed -> {
                val (sdur) = matchVal
                when (val matchVal1 = sdur.checkedNeg()) {
                    null -> {
                        val udur = UnsignedDuration.new(Long.MIN_VALUE.unsignedAbs(), sdur.subsecNanos().unsignedAbs())
                        time.wrappingAddUnsignedDuration(udur)
                    }
                    else -> {
                        val sdur1 = matchVal1
                        time.wrappingAddSignedDuration(sdur1)
                    }
                }
            }
            is Duration.Unsigned -> {
                val (udur1) = matchVal
                time.wrappingSubUnsignedDuration(udur1)
            }
        }

    public open fun checkedAdd(time: Time): Result<Time, Error> {
        return when (val matchVal = when (val tryResult = this.duration.toSigned()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Time, Error>(tryResult.errValue()) }) {
            is SDuration.Span -> {
                val (span) = matchVal
                time.checkedAddSpan(span)
            }
            is SDuration.Absolute -> {
                val (sdur) = matchVal
                time.checkedAddDuration(sdur)
            }
        }
    }

    public open fun checkedNeg(): Result<TimeArithmetic, Error> {
        val duration = when (val tryResult = this.duration.checkedNeg()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<TimeArithmetic, Error>(tryResult.errValue()) }
        return Result.Ok<TimeArithmetic, Error>(TimeArithmetic(duration = duration))
    }

    public open fun isNegative(): Boolean = this.duration.isNegative()

    public companion object {
        public fun from(span: Span): TimeArithmetic {
            val duration = Duration.from(span)
            return TimeArithmetic(duration = duration)
        }

        public fun from(sdur: SignedDuration): TimeArithmetic {
            val duration = Duration.from(sdur)
            return TimeArithmetic(duration = duration)
        }

        public fun from(udur: UnsignedDuration): TimeArithmetic {
            val duration = Duration.from(udur)
            return TimeArithmetic(duration = duration)
        }

        public fun fromSpan(span: Span): TimeArithmetic = TimeArithmetic.from(span)

        public fun fromSignedDuration(sdur: SignedDuration): TimeArithmetic = TimeArithmetic.from(sdur)

        public fun fromUnsignedDuration(udur: UnsignedDuration): TimeArithmetic = TimeArithmetic.from(udur)
    }
}

/**
 * Options for [Time.since] and [Time.until].
 *
 * This type provides a way to configure the calculation of spans between two
 * [Time] values. In particular, both `Time.since` and `Time.until` accept
 * anything that implements `Into<TimeDifference>`. There are a few key trait
 * implementations that make this convenient:
 *
 * * `From<Time> for TimeDifference` will construct a configuration consisting
 * of just the time. So for example, `time1.until(time2)` will return the span
 * from `time1` to `time2`.
 * * `From<DateTime> for TimeDifference` will construct a configuration
 * consisting of just the time from the given datetime. So for example,
 * `time.since(datetime)` returns the span from `datetime.time()` to `time`.
 * * `From<(Unit, Time)>` is a convenient way to specify the largest units
 * that should be present on the span returned. By default, the largest units
 * are hours. Using this trait implementation is equivalent to
 * `TimeDifference.new(time).largest(unit)`.
 * * `From<(Unit, DateTime)>` is like the one above, but with the time from
 * the given datetime.
 *
 * One can also provide a `TimeDifference` value directly. Doing so
 * is necessary to use the rounding features of calculating a span. For
 * example, setting the smallest unit (defaults to [Unit.Nanosecond]), the
 * rounding mode (defaults to [RoundMode.Trunc]) and the rounding increment
 * (defaults to `1`). The defaults are selected such that no rounding occurs.
 *
 * Rounding a span as part of calculating it is provided as a convenience.
 * Callers may choose to round the span as a distinct step via
 * [Span.round].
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
 * import jiff.civil.Time
 * import jiff.civil.TimeDifference
 *
 * val t1 = when (val tryResult = "08:14:00.123456789".parse<Time>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val t2 = when (val tryResult = "15:00".parse<Time>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val span = when (val tryResult = t1.until(TimeDifference.new(t2).smallest(Unit.Minute).mode(RoundMode.HalfExpand).increment(30))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(span == 7.hours().fieldwise())
 * // One less minute, and because of the HalfExpand mode, the span would
 * // get rounded down.
 * val t21 = when (val tryResult = "14:59".parse<Time>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val span1 = when (val tryResult = t1.until(TimeDifference.new(t21).smallest(Unit.Minute).mode(RoundMode.HalfExpand).increment(30))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(span1 == 6.hours().minutes(30).fieldwise())
 * return Result.Ok(Unit)
 * ```
 */
public open class TimeDifference(
    public var time: Time,
    public var round: SpanRound,
) {
    public open fun clone(): TimeDifference = TimeDifference(time, round)

    /**
     * Set the smallest units allowed in the span returned.
     *
     * # Errors
     *
     * The smallest units must be no greater than the largest units. If this
     * is violated, then computing a span with this configuration will result
     * in an error.
     *
     * # Example
     *
     * This shows how to round a span between two times to units no less than
     * seconds.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.Time
     * import jiff.civil.TimeDifference
     *
     * val t1 = when (val tryResult = "08:14:02.5001".parse<Time>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val t2 = when (val tryResult = "08:30:03.0001".parse<Time>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = t1.until(TimeDifference.new(t2).smallest(Unit.Second).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span == 16.minutes().seconds(1).fieldwise())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun smallest(unit: Unit): TimeDifference = this.let { structBase1 -> TimeDifference(time = structBase1.time, round = this.round.smallest(unit)) }

    /**
     * Set the largest units allowed in the span returned.
     *
     * When a largest unit is not specified, computing a span between times
     * behaves as if it were set to [Unit.Hour].
     *
     * # Errors
     *
     * The largest units, when set, must be at least as big as the smallest
     * units (which defaults to [Unit.Nanosecond]). If this is violated,
     * then computing a span with this configuration will result in an error.
     *
     * # Example
     *
     * This shows how to round a span between two times to units no
     * bigger than seconds.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.Time
     * import jiff.civil.TimeDifference
     *
     * val t1 = when (val tryResult = "08:14".parse<Time>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val t2 = when (val tryResult = "08:30".parse<Time>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = t1.until(TimeDifference.new(t2).largest(Unit.Second))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span == 960.seconds().fieldwise())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun largest(unit: Unit): TimeDifference = this.let { structBase2 -> TimeDifference(time = structBase2.time, round = this.round.largest(unit)) }

    /**
     * Set the rounding mode.
     *
     * This defaults to [RoundMode.Trunc] since it's plausible that
     * rounding "up" in the context of computing the span between two times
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
     * import jiff.civil.Time
     * import jiff.civil.TimeDifference
     *
     * val t1 = when (val tryResult = "08:10".parse<Time>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val t2 = when (val tryResult = "08:11".parse<Time>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = t1.until(TimeDifference.new(t2).smallest(Unit.Hour).mode(RoundMode.Ceil))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Only one minute elapsed, but we asked to always round up!
     * check(span == 1.hour().fieldwise())
     * // Since `Ceil` always rounds toward positive infinity, the behavior
     * // flips for a negative span.
     * val span1 = when (val tryResult = t1.since(TimeDifference.new(t2).smallest(Unit.Hour).mode(RoundMode.Ceil))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1 == 0.hour().fieldwise())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun mode(mode: RoundMode): TimeDifference = this.let { structBase3 -> TimeDifference(time = structBase3.time, round = this.round.mode(mode)) }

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
     * The rounding increment must divide evenly into the next highest unit
     * after the smallest unit configured (and must not be equivalent to it).
     * For example, if the smallest unit is [Unit.Nanosecond], then *some*
     * of the valid values for the rounding increment are `1`, `2`, `4`, `5`,
     * `100` and `500`. Namely, any integer that divides evenly into `1, 000`
     * nanoseconds since there are `1, 000` nanoseconds in the next highest
     * unit (microseconds).
     *
     * The error will occur when computing the span, and not when setting
     * the increment here.
     *
     * # Example
     *
     * This shows how to round the span between two times to the nearest 5
     * minute increment.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.Time
     * import jiff.civil.TimeDifference
     *
     * val t1 = when (val tryResult = "08:19".parse<Time>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val t2 = when (val tryResult = "12:52".parse<Time>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = t1.until(TimeDifference.new(t2).smallest(Unit.Minute).increment(5).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span == 4.hour().minutes(35).fieldwise())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun increment(increment: Long): TimeDifference = this.let { structBase4 -> TimeDifference(time = structBase4.time, round = this.round.increment(increment)) }

    /**
     * Returns true if and only if this configuration could change the span
     * via rounding.
     */
    public open fun roundingMayChangeSpan(): Boolean = this.round.roundingMayChangeSpanIgnoreLargest()

    /**
     * Returns the span of time from `t1` to the time in this configuration.
     * The biggest units allowed are determined by the `smallest` and
     * `largest` settings, but defaults to `Unit.Hour`.
     */
    public open fun untilWithLargestUnit(t1: Time): Result<Span, Error> {
        val t2 = this.time
        if (t1 == t2) {
            return Result.Ok<Span, Error>(Span.new())
        }
        val largest = (this.round.getLargest() ?: Unit.Hour)
        if (largest > Unit.Hour) {
            return err(err("rounding the span between two times must use hours or smaller for its units, but found {units}", units = largest.plural()))
        }
        val start = t1.toNanosecond()
        val end = t2.toNanosecond()
        val span = Span.fromInvariantNanoseconds(largest, end - start).expect("difference in civil times is always in bounds")
        return Result.Ok<Span, Error>(span)
    }

    public companion object {
        /**
         * Create a new default configuration for computing the span between
         * the given time and some other time (specified as the receiver in
         * [Time.since] or [Time.until]).
         */
        public fun new(time: Time): TimeDifference {
            // We use truncation rounding by default since it seems that's
            // what is generally expected when computing the difference between
            // datetimes.
            //
            // See: https://github.com/tc39/proposal-temporal/issues/1122
            val round = SpanRound.new().mode(RoundMode.Trunc)
            return TimeDifference(time = time, round = round)
        }

        public fun from(time: Time): TimeDifference = TimeDifference.new(time)

        public fun from(dt: DateTime): TimeDifference = TimeDifference.from(Time.from(dt))

        public fun from(zdt: Zoned): TimeDifference = TimeDifference.from(Time.from(zdt))

        public fun fromZoned(zdt: Zoned): TimeDifference = TimeDifference.from(zdt.datetime())

        public fun from(tupleArg0: Pair<Unit, Time>): TimeDifference {
            val (largest, time) = tupleArg0
            return TimeDifference.from(time).largest(largest)
        }

        public fun fromUnitDateTime(tupleArg0: Pair<Unit, DateTime>): TimeDifference {
            val (largest, dt) = tupleArg0
            return TimeDifference.from(Pair(largest, Time.from(dt)))
        }

        public fun fromUnitZoned(tupleArg0: Pair<Unit, Zoned>): TimeDifference {
            val (largest, zdt) = tupleArg0
            return TimeDifference.from(Pair(largest, Time.from(zdt)))
        }

        public fun fromUnitZonedUnitZoned(tupleArg0: Pair<Unit, Zoned>): TimeDifference {
            val (largest, zdt) = tupleArg0
            return TimeDifference.from(Pair(largest, zdt.datetime()))
        }
    }
}

/**
 * Options for [Time.round].
 *
 * This type provides a way to configure the rounding of a civil time.
 * In particular, `Time.round` accepts anything that implements the
 * `Into<TimeRound>` trait. There are some trait implementations that
 * therefore make calling `Time.round` in some common cases more ergonomic:
 *
 * * `From<Unit> for TimeRound` will construct a rounding configuration that
 * rounds to the unit given. Specifically, `TimeRound.new().smallest(unit)`.
 * * `From<(Unit, Long)> for TimeRound` is like the one above, but also
 * specifies the rounding increment for [TimeRound.increment].
 *
 * Note that in the default configuration, no rounding occurs.
 *
 * # Example
 *
 * This example shows how to round a time to the nearest second:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Unit
 * import jiff.civil.Time
 * import jiff.civil.time
 *
 * val t: Time = when (val tryResult = "16:24:59.5".parse(Time.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = t.round(Unit.Second)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(16, 25, 0, 0))
 * return Result.Ok(Unit)
 * ```
 *
 * The above makes use of the fact that `Unit` implements
 * `Into<TimeRound>`. If you want to change the rounding mode to, say,
 * truncation, then you'll need to construct a `TimeRound` explicitly
 * since there are no convenience `Into` trait implementations for
 * [RoundMode].
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.RoundMode
 * import jiff.Unit
 * import jiff.civil.Time
 * import jiff.civil.TimeRound
 * import jiff.civil.time
 *
 * val t: Time = when (val tryResult = "2024-06-20 16:24:59.5".parse(Time.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = t.round(TimeRound.new().smallest(Unit.Second).mode(RoundMode.Trunc))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(16, 24, 59, 0))
 * return Result.Ok(Unit)
 * ```
 */
public open class TimeRound(
    internal var smallest: Unit,
    internal var mode: RoundMode,
    internal var increment: Long,
) {
    public open fun clone(): TimeRound = TimeRound(smallest, mode, increment)

    /**
     * Set the smallest units allowed in the time returned after rounding.
     *
     * Any units below the smallest configured unit will be used, along with
     * the rounding increment and rounding mode, to determine the value of the
     * smallest unit. For example, when rounding `03: 25: 30` to the
     * nearest minute, the `30` second unit will result in rounding the minute
     * unit of `25` up to `26` and zeroing out everything below minutes.
     *
     * This defaults to [Unit.Nanosecond].
     *
     * # Errors
     *
     * The smallest units must be no greater than [Unit.Hour].
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Unit
     * import jiff.civil.TimeRound
     * import jiff.civil.time
     *
     * val t = time(3, 25, 30, 0)
     * check(when (val tryResult = t.round(TimeRound.new().smallest(Unit.Minute))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(3, 26, 0, 0))
     * // Or, utilize the `From<Unit> for TimeRound` impl:
     * check(when (val tryResult = t.round(Unit.Minute)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(3, 26, 0, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun smallest(unit: Unit): TimeRound = this.let { structBase5 -> TimeRound(smallest = unit, mode = structBase5.mode, increment = structBase5.increment) }

    /**
     * Set the rounding mode.
     *
     * This defaults to [RoundMode.HalfExpand], which rounds away from
     * zero. It matches the kind of rounding you might have been taught in
     * school.
     *
     * # Example
     *
     * This shows how to always round times up towards positive infinity.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.Unit
     * import jiff.civil.Time
     * import jiff.civil.TimeRound
     * import jiff.civil.time
     *
     * val t: Time = when (val tryResult = "03:25:01".parse(Time.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = t.round(TimeRound.new().smallest(Unit.Minute).mode(RoundMode.Ceil))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(3, 26, 0, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun mode(mode: RoundMode): TimeRound = this.let { structBase6 -> TimeRound(smallest = structBase6.smallest, mode = mode, increment = structBase6.increment) }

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
     * The rounding increment must divide evenly into the
     * next highest unit above the smallest unit set. The rounding increment
     * must also not be equal to the next highest unit. For example, if the
     * smallest unit is [Unit.Nanosecond], then *some* of the valid values
     * for the rounding increment are `1`, `2`, `4`, `5`, `100` and `500`.
     * Namely, any integer that divides evenly into `1, 000` nanoseconds since
     * there are `1, 000` nanoseconds in the next highest unit (microseconds).
     *
     * # Example
     *
     * This example shows how to round a time to the nearest 10 minute
     * increment.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.Unit
     * import jiff.civil.Time
     * import jiff.civil.TimeRound
     * import jiff.civil.time
     *
     * val t: Time = when (val tryResult = "03:24:59".parse(Time.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = t.round(Pair(Unit.Minute, 10))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(3, 20, 0, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun increment(increment: Long): TimeRound = this.let { structBase7 -> TimeRound(smallest = structBase7.smallest, mode = structBase7.mode, increment = increment) }

    /**
     * Does the actual rounding.
     */
    public open fun round(t: Time): Result<Time, Error> {
        val increment = when (val tryResult = forTime(this.smallest, this.increment)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Time, Error>(tryResult.errValue()) }
        val nanos = t.toNanosecond()
        val rounded = this.mode.roundByUnitInNanoseconds(nanos, this.smallest, increment)
        val limit = NoUnits128.rfrom(CivilDayNanosecond.MAX_SELF) + c(1L)
        return Result.Ok<Time, Error>(Time.fromNanosecond((rounded % limit).rinto()))
    }

    public companion object {
        /**
         * Create a new default configuration for rounding a [Time].
         */
        public fun new(): TimeRound = TimeRound(smallest = Unit.Nanosecond, mode = RoundMode.HalfExpand, increment = 1L)

        public fun default(): TimeRound = TimeRound.new()

        public fun from(unit: Unit): TimeRound = TimeRound.default().smallest(unit)

        public fun from(tupleArg0: Pair<Unit, Long>): TimeRound {
            val (unit, increment) = tupleArg0
            return TimeRound.from(unit).increment(increment)
        }
    }
}

/**
 * A builder for setting the fields on a [Time].
 *
 * This builder is constructed via [Time.with].
 *
 * # Example
 *
 * Unlike [Date], a [Time] is valid for all possible valid values of its
 * fields. That is, there is no way for two valid field values to combine
 * into an invalid `Time`. So, for `Time`, this builder does have as much of
 * a benefit versus an API design with methods like `Time.withHour` and
 * `Time.withMinute`. Nevertheless, this builder permits settings multiple
 * fields at the same time and performing only one validity check. Moreover,
 * this provides a consistent API with other date and time types in this
 * crate.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.time
 *
 * val t1 = time(0, 0, 24, 0)
 * val t2 = when (val tryResult = t1.with().hour(15).minute(30).millisecond(10).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(t2 == time(15, 30, 24, 10000000))
 * return Result.Ok(Unit)
 * ```
 */
public open class TimeWith(
    public var original: Time,
    internal var hour: Byte?,
    internal var minute: Byte?,
    internal var second: Byte?,
    internal var millisecond: Short?,
    internal var microsecond: Short?,
    internal var nanosecond: Short?,
    internal var subsecNanosecond: Int?,
) {
    public open fun clone(): TimeWith = TimeWith(original, hour, minute, second, millisecond, microsecond, nanosecond, subsecNanosecond)

    /**
     * Create a new `Time` from the fields set on this configuration.
     *
     * An error occurs when the fields combine to an invalid time. This only
     * occurs when at least one field has an invalid value, or if at least
     * one of `millisecond`, `microsecond` or `nanosecond` is set _and_
     * `subsecNanosecond` is set. Otherwise, if all fields are valid, then
     * the entire `Time` is guaranteed to be valid.
     *
     * For any fields not set on this configuration, the values are taken from
     * the [Time] that originally created this configuration. When no values
     * are set, this routine is guaranteed to succeed and will always return
     * the original time without modification.
     *
     * # Example
     *
     * This creates a time but with its fractional nanosecond component
     * stripped:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val t = time(14, 27, 30, 123456789)
     * check(when (val tryResult = t.with().subsecNanosecond(0).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == time(14, 27, 30, 0))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: error for invalid time
     *
     * ```kotlin
     * import jiff.civil.time
     *
     * val t = time(14, 27, 30, 0)
     * check(t.with().hour(24).build().isErr())
     * ```
     *
     * # Example: error for ambiguous sub-second value
     *
     * ```kotlin
     * import jiff.civil.time
     *
     * val t = time(14, 27, 30, 123456789)
     * // Setting both the individual sub-second fields and the entire
     * // fractional component could lead to a misleading configuration. So
     * // if it's done, it results in an error in all cases. Callers must
     * // choose one or the other.
     * check(t.with().microsecond(1).subsecNanosecond(0).build().isErr())
     * ```
     */
    public open fun build(): Result<Time, Error> {
        val hour1 =
            when (val matchVal = this.hour) {
                null -> this.original.hourRanged()
                else -> {
                    val hour = matchVal
                    when (val tryResult = Ri8.tryNew("hour", hour)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Time, Error>(tryResult.errValue()) }
                }
            }
        val minute1 =
            when (val matchVal1 = this.minute) {
                null -> this.original.minuteRanged()
                else -> {
                    val minute = matchVal1
                    when (val tryResult = Ri8.tryNew("minute", minute)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Time, Error>(tryResult.errValue()) }
                }
            }
        val second1 =
            when (val matchVal2 = this.second) {
                null -> this.original.secondRanged()
                else -> {
                    val second = matchVal2
                    when (val tryResult = Ri8.tryNew("second", second)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Time, Error>(tryResult.errValue()) }
                }
            }
        val millisecond1 =
            when (val matchVal3 = this.millisecond) {
                null -> this.original.millisecondRanged()
                else -> {
                    val millisecond = matchVal3
                    when (val tryResult = Ri16.tryNew("millisecond", millisecond)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Time, Error>(tryResult.errValue()) }
                }
            }
        val microsecond1 =
            when (val matchVal4 = this.microsecond) {
                null -> this.original.microsecondRanged()
                else -> {
                    val microsecond = matchVal4
                    when (val tryResult = Ri16.tryNew("microsecond", microsecond)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Time, Error>(tryResult.errValue()) }
                }
            }
        val nanosecond1 =
            when (val matchVal5 = this.nanosecond) {
                null -> this.original.nanosecondRanged()
                else -> {
                    val nanosecond = matchVal5
                    when (val tryResult = Ri16.tryNew("nanosecond", nanosecond)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Time, Error>(tryResult.errValue()) }
                }
            }
        val subsecNanosecond1 =
            when (val matchVal6 = this.subsecNanosecond) {
                null -> this.original.subsecNanosecondRanged()
                else -> {
                    val subsecNanosecond = matchVal6
                    if (this.millisecond != null) {
                        return err(err("cannot set both TimeWith::millisecond and TimeWith::subsec_nanosecond"))
                    }
                    if (this.microsecond != null) {
                        return err(err("cannot set both TimeWith::microsecond and TimeWith::subsec_nanosecond"))
                    }
                    if (this.nanosecond != null) {
                        return err(err("cannot set both TimeWith::nanosecond and TimeWith::subsec_nanosecond"))
                    }
                    when (val tryResult = Ri32.tryNew("subsec_nanosecond", subsecNanosecond)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Time, Error>(tryResult.errValue()) }
                }
            }
        return if (this.subsecNanosecond != null) {
            Result.Ok<Time, Error>(Time.newRanged(hour1, minute1, second1, subsecNanosecond1))
        } else {
            Result.Ok<Time, Error>(Time.newRanged(hour1, minute1, second1, c(0L)).withSubsecPartsRanged(millisecond1, microsecond1, nanosecond1))
        }
    }

    /**
     * Set the hour field on a [Time].
     *
     * One can access this value via [Time.hour].
     *
     * This overrides any previous hour settings.
     *
     * # Errors
     *
     * This returns an error when [TimeWith.build] is called if the given
     * hour is outside the range `0 ..= 23`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val t1 = time(15, 21, 59, 0)
     * check(t1.hour() == 15)
     * val t2 = when (val tryResult = t1.with().hour(3).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(t2.hour() == 3)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun hour(hour: Byte): TimeWith = this.let { structBase8 -> TimeWith(original = structBase8.original, hour = hour, minute = structBase8.minute, second = structBase8.second, millisecond = structBase8.millisecond, microsecond = structBase8.microsecond, nanosecond = structBase8.nanosecond, subsecNanosecond = structBase8.subsecNanosecond) }

    /**
     * Set the minute field on a [Time].
     *
     * One can access this value via [Time.minute].
     *
     * This overrides any previous minute settings.
     *
     * # Errors
     *
     * This returns an error when [TimeWith.build] is called if the given
     * minute is outside the range `0 ..= 59`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val t1 = time(15, 21, 59, 0)
     * check(t1.minute() == 21)
     * val t2 = when (val tryResult = t1.with().minute(3).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(t2.minute() == 3)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun minute(minute: Byte): TimeWith = this.let { structBase9 -> TimeWith(original = structBase9.original, hour = structBase9.hour, minute = minute, second = structBase9.second, millisecond = structBase9.millisecond, microsecond = structBase9.microsecond, nanosecond = structBase9.nanosecond, subsecNanosecond = structBase9.subsecNanosecond) }

    /**
     * Set the second field on a [Time].
     *
     * One can access this value via [Time.second].
     *
     * This overrides any previous second settings.
     *
     * # Errors
     *
     * This returns an error when [TimeWith.build] is called if the given
     * second is outside the range `0 ..= 59`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val t1 = time(15, 21, 59, 0)
     * check(t1.second() == 59)
     * val t2 = when (val tryResult = t1.with().second(3).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(t2.second() == 3)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun second(second: Byte): TimeWith = this.let { structBase10 -> TimeWith(original = structBase10.original, hour = structBase10.hour, minute = structBase10.minute, second = second, millisecond = structBase10.millisecond, microsecond = structBase10.microsecond, nanosecond = structBase10.nanosecond, subsecNanosecond = structBase10.subsecNanosecond) }

    /**
     * Set the millisecond field on a [Time].
     *
     * One can access this value via [Time.millisecond].
     *
     * This overrides any previous millisecond settings.
     *
     * Note that this only sets the millisecond component. It does
     * not change the microsecond or nanosecond components. To set
     * the fractional second component to nanosecond precision, use
     * [TimeWith.subsecNanosecond].
     *
     * # Errors
     *
     * This returns an error when [TimeWith.build] is called if the given
     * millisecond is outside the range `0 ..= 999`, or if both this and
     * [TimeWith.subsecNanosecond] are set.
     *
     * # Example
     *
     * This shows the relationship between [Time.millisecond] and
     * [Time.subsecNanosecond]:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val t = when (val tryResult = time(15, 21, 35, 0).with().millisecond(123).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(t.subsecNanosecond() == 123000000)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun millisecond(millisecond: Short): TimeWith = this.let { structBase11 -> TimeWith(original = structBase11.original, hour = structBase11.hour, minute = structBase11.minute, second = structBase11.second, millisecond = millisecond, microsecond = structBase11.microsecond, nanosecond = structBase11.nanosecond, subsecNanosecond = structBase11.subsecNanosecond) }

    /**
     * Set the microsecond field on a [Time].
     *
     * One can access this value via [Time.microsecond].
     *
     * This overrides any previous microsecond settings.
     *
     * Note that this only sets the microsecond component. It does
     * not change the millisecond or nanosecond components. To set
     * the fractional second component to nanosecond precision, use
     * [TimeWith.subsecNanosecond].
     *
     * # Errors
     *
     * This returns an error when [TimeWith.build] is called if the given
     * microsecond is outside the range `0 ..= 999`, or if both this and
     * [TimeWith.subsecNanosecond] are set.
     *
     * # Example
     *
     * This shows the relationship between [Time.microsecond] and
     * [Time.subsecNanosecond]:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val t = when (val tryResult = time(15, 21, 35, 0).with().microsecond(123).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(t.subsecNanosecond() == 123000)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun microsecond(microsecond: Short): TimeWith = this.let { structBase12 -> TimeWith(original = structBase12.original, hour = structBase12.hour, minute = structBase12.minute, second = structBase12.second, millisecond = structBase12.millisecond, microsecond = microsecond, nanosecond = structBase12.nanosecond, subsecNanosecond = structBase12.subsecNanosecond) }

    /**
     * Set the nanosecond field on a [Time].
     *
     * One can access this value via [Time.nanosecond].
     *
     * This overrides any previous nanosecond settings.
     *
     * Note that this only sets the nanosecond component. It does
     * not change the millisecond or microsecond components. To set
     * the fractional second component to nanosecond precision, use
     * [TimeWith.subsecNanosecond].
     *
     * # Errors
     *
     * This returns an error when [TimeWith.build] is called if the given
     * nanosecond is outside the range `0 ..= 999`, or if both this and
     * [TimeWith.subsecNanosecond] are set.
     *
     * # Example
     *
     * This shows the relationship between [Time.nanosecond] and
     * [Time.subsecNanosecond]:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val t = when (val tryResult = time(15, 21, 35, 0).with().nanosecond(123).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(t.subsecNanosecond() == 123)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun nanosecond(nanosecond: Short): TimeWith = this.let { structBase13 -> TimeWith(original = structBase13.original, hour = structBase13.hour, minute = structBase13.minute, second = structBase13.second, millisecond = structBase13.millisecond, microsecond = structBase13.microsecond, nanosecond = nanosecond, subsecNanosecond = structBase13.subsecNanosecond) }

    /**
     * Set the subsecond nanosecond field on a [Time].
     *
     * If you want to access this value on `Time`, then use
     * [Time.subsecNanosecond].
     *
     * This overrides any previous subsecond nanosecond settings.
     *
     * Note that this sets the entire fractional second component to
     * nanosecond precision, and overrides any individual millisecond,
     * microsecond or nanosecond settings. To set individual components,
     * use [TimeWith.millisecond], [TimeWith.microsecond] or
     * [TimeWith.nanosecond].
     *
     * # Errors
     *
     * This returns an error when [TimeWith.build] is called if the given
     * subsecond nanosecond is outside the range `0 ..= 999, 999, 999`, or if both
     * this and one of [TimeWith.millisecond], [TimeWith.microsecond] or
     * [TimeWith.nanosecond] are set.
     *
     * # Example
     *
     * This shows the relationship between constructing a `Time` value with
     * subsecond nanoseconds and its individual subsecond fields:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val t1 = time(15, 21, 35, 0)
     * val t2 = when (val tryResult = t1.with().subsecNanosecond(123456789).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(t2.millisecond() == 123)
     * check(t2.microsecond() == 456)
     * check(t2.nanosecond() == 789)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun subsecNanosecond(subsecNanosecond: Int): TimeWith = this.let { structBase14 -> TimeWith(original = structBase14.original, hour = structBase14.hour, minute = structBase14.minute, second = structBase14.second, millisecond = structBase14.millisecond, microsecond = structBase14.microsecond, nanosecond = structBase14.nanosecond, subsecNanosecond = subsecNanosecond) }

    public companion object {
        public fun new(original: Time): TimeWith = TimeWith(original = original, hour = null, minute = null, second = null, millisecond = null, microsecond = null, nanosecond = null, subsecNanosecond = null)
    }
}
