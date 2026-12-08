// port-lint: source timestamp.rs
package io.github.kotlinmania.jiff.timestamp

import io.github.kotlinmania.jiff.duration.Duration
import io.github.kotlinmania.jiff.duration.SDuration
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.context
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.error.withContext
import io.github.kotlinmania.jiff.fmt.StdFmtWrite
import io.github.kotlinmania.jiff.fmt.strtime.Display
import io.github.kotlinmania.jiff.fmt.strtime.parse
import io.github.kotlinmania.jiff.fmt.temporal.DEFAULT_DATETIME_PARSER
import io.github.kotlinmania.jiff.fmt.temporal.DateTimePrinter
import io.github.kotlinmania.jiff.shared.util.itime.ITimestamp
import io.github.kotlinmania.jiff.signedduration.SignedDuration
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.SpanRound
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.tz.db.db
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.libm.signum
import io.github.kotlinmania.jiff.util.rangeint.Composite
import io.github.kotlinmania.jiff.util.rangeint.RInto
import io.github.kotlinmania.jiff.util.rangeint.Ri128
import io.github.kotlinmania.jiff.util.rangeint.Ri32
import io.github.kotlinmania.jiff.util.rangeint.Ri64
import io.github.kotlinmania.jiff.util.rangeint.composite
import io.github.kotlinmania.jiff.util.rangeint.toRint
import io.github.kotlinmania.jiff.util.rangeint.tryToRint
import io.github.kotlinmania.jiff.util.rangeint.uncomposite
import io.github.kotlinmania.jiff.util.round.increment.forTimestamp
import io.github.kotlinmania.jiff.util.round.mode.RoundMode
import io.github.kotlinmania.jiff.util.t.FractionalMicrosecond
import io.github.kotlinmania.jiff.util.t.FractionalMillisecond
import io.github.kotlinmania.jiff.util.t.FractionalNanosecond
import io.github.kotlinmania.jiff.util.t.MICROS_PER_SECOND
import io.github.kotlinmania.jiff.util.t.MILLIS_PER_SECOND
import io.github.kotlinmania.jiff.util.t.NANOS_PER_MICRO
import io.github.kotlinmania.jiff.util.t.NANOS_PER_MILLI
import io.github.kotlinmania.jiff.util.t.NANOS_PER_SECOND
import io.github.kotlinmania.jiff.util.t.NoUnits
import io.github.kotlinmania.jiff.util.t.UnixMicroseconds
import io.github.kotlinmania.jiff.util.t.UnixMilliseconds
import io.github.kotlinmania.jiff.util.t.UnixNanoseconds
import io.github.kotlinmania.jiff.util.t.UnixSeconds
import io.github.kotlinmania.jiff.util.t.c
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.cmp.Ordering
import io.github.kotlinmania.rustlang.core.cmp.Ordering.Equal
import io.github.kotlinmania.rustlang.core.cmp.Ordering.Greater
import io.github.kotlinmania.rustlang.core.cmp.Ordering.Less
import io.github.kotlinmania.rustlang.core.cmp.cmp
import io.github.kotlinmania.rustlang.core.convert.AsRef
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.fmt.precision
import io.github.kotlinmania.rustlang.core.num.checkedAdd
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
 * An instant in time represented as the number of nanoseconds since the Unix
 * epoch.
 *
 * A timestamp is always in the Unix timescale with a UTC offset of zero.
 *
 * To obtain civil or "local" datetime units like year, month, day or hour, a
 * timestamp needs to be combined with a [TimeZone] to create a [Zoned].
 * That can be done with [Timestamp.inTz] or [Timestamp.toZoned].
 *
 * The integer count of nanoseconds since the Unix epoch is signed, where
 * the Unix epoch is `1970 - 01 - 01 00: 00: 00Z`. A positive timestamp indicates
 * a point in time after the Unix epoch. A negative timestamp indicates a
 * point in time before the Unix epoch.
 *
 * # Parsing and printing
 *
 * The `Timestamp` type provides convenient trait implementations of
 * [std.str.FromStr] and [std.fmt.Display]:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Timestamp
 *
 * val ts: Timestamp = when (val tryResult = "2024-06-19 15:22:45-04".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(ts.toString() == "2024-06-19T19:22:45Z")
 * return Result.Ok(Unit)
 * ```
 *
 * A `Timestamp` can also be parsed from something that _contains_ a
 * timestamp, but with perhaps other data (such as a time zone):
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Timestamp
 *
 * val ts: Timestamp = when (val tryResult = "2024-06-19T15:22:45-04[America/NewYork]".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(ts.toString() == "2024-06-19T19:22:45Z")
 * return Result.Ok(Unit)
 * ```
 *
 * For more information on the specific format supported, see the
 * [`fmt.temporal`](fmt.temporal) module documentation.
 *
 * # Default value
 *
 * For convenience, this type implements the `Default` trait. Its default
 * value corresponds to `1970 - 01 - 01T00: 00: 00.000000000`. That is, it is the
 * Unix epoch. One can also access this value via the `Timestamp.UNIX_EPOCH`
 * constant.
 *
 * # Leap seconds
 *
 * Jiff does not support leap seconds. Jiff behaves as if they don't exist.
 * The only exception is that if one parses a timestamp with a second
 * component of `60`, then it is automatically constrained to `59`:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Timestamp
 *
 * val ts: Timestamp = when (val tryResult = "2016-12-31 23:59:60Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(ts.toString() == "2016-12-31T23:59:59Z")
 * return Result.Ok(Unit)
 * ```
 *
 * # Comparisons
 *
 * The `Timestamp` type provides both `Eq` and `Ord` trait implementations
 * to facilitate easy comparisons. When a timestamp `ts1` occurs before a
 * timestamp `ts2`, then `dt1<dt2`. For example:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Timestamp
 *
 * val ts1 = when (val tryResult = Timestamp.fromSecond(123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val ts2 = when (val tryResult = Timestamp.fromSecond(123456790)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(ts1 < ts2)
 * return Result.Ok(Unit)
 * ```
 *
 * # Arithmetic
 *
 * This type provides routines for adding and subtracting spans of time, as
 * well as computing the span of time between two `Timestamp` values.
 *
 * For adding or subtracting spans of time, one can use any of the following
 * routines:
 *
 * * [Timestamp.checkedAdd] or [Timestamp.checkedSub] for checked
 * arithmetic.
 * * [Timestamp.saturatingAdd] or [Timestamp.saturatingSub] for
 * saturating arithmetic.
 *
 * Additionally, checked arithmetic is available via the `Add` and `Sub`
 * trait implementations. When the result overflows, a panic occurs.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Timestamp
 * import jiff.ToSpan
 *
 * val ts1: Timestamp = when (val tryResult = "2024-02-25T15:45Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val ts2 = ts1 - 24.hours()
 * check(ts2.toString() == "2024-02-24T15:45:00Z")
 * return Result.Ok(Unit)
 * ```
 *
 * One can compute the span of time between two timestamps using either
 * [Timestamp.until] or [Timestamp.since]. It's also possible to
 * subtract two `Timestamp` values directly via a `Sub` trait implementation:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Timestamp
 * import jiff.ToSpan
 *
 * val ts1: Timestamp = when (val tryResult = "2024-05-03 23:30:00.123Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val ts2: Timestamp = when (val tryResult = "2024-02-25 07Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * // The default is to return spans with units no bigger than seconds.
 * check(ts1 - ts2 == 5934600.seconds().milliseconds(123).fieldwise())
 * return Result.Ok(Unit)
 * ```
 *
 * The `until` and `since` APIs are polymorphic and allow re-balancing and
 * rounding the span returned. For example, the default largest unit is
 * seconds (as exemplified above), but we can ask for bigger units (up to
 * hours):
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Timestamp
 * import jiff.ToSpan
 * import jiff.Unit
 *
 * val ts1: Timestamp = when (val tryResult = "2024-05-03 23:30:00.123Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val ts2: Timestamp = when (val tryResult = "2024-02-25 07Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = ts1.since(Pair(Unit.Hour, ts2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 1648.hours().minutes(30).milliseconds(123).fieldwise())
 * return Result.Ok(Unit)
 * ```
 *
 * You can also round the span returned:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.RoundMode
 * import jiff.Timestamp
 * import jiff.TimestampDifference
 * import jiff.ToSpan
 * import jiff.Unit
 *
 * val ts1: Timestamp = when (val tryResult = "2024-05-03 23:30:59.123Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val ts2: Timestamp = when (val tryResult = "2024-05-02 07Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = ts1.since(TimestampDifference.new(ts2).smallest(Unit.Minute).largest(Unit.Hour))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 40.hours().minutes(30).fieldwise())
 * // `TimestampDifference` uses truncation as a rounding mode by default,
 * // but you can set the rounding mode to break ties away from zero:
 * check(when (val tryResult = ts1.since(TimestampDifference.new(ts2).smallest(Unit.Minute).largest(Unit.Hour).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 40.hours().minutes(31).fieldwise())
 * return Result.Ok(Unit)
 * ```
 *
 * # Rounding timestamps
 *
 * A `Timestamp` can be rounded based on a [TimestampRound] configuration of
 * smallest units, rounding increment and rounding mode. Here's an example
 * showing how to round to the nearest third hour:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Timestamp
 * import jiff.TimestampRound
 * import jiff.Unit
 *
 * val ts: Timestamp = when (val tryResult = "2024-06-19 16:27:29.999999999Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = ts.round(TimestampRound.new().smallest(Unit.Hour).increment(3))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = "2024-06-19 15Z".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * // Or alternatively, make use of the `From<(Unit, Long)> for TimestampRound`
 * // trait implementation:
 * check(when (val tryResult = ts.round(Pair(Unit.Hour, 3))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-06-19T15:00:00Z")
 * return Result.Ok(Unit)
 * ```
 *
 * See [Timestamp.round] for more details.
 *
 * # An instant in time
 *
 * Unlike a [`civil.DateTime`](civil.DateTime), a `Timestamp`
 * _always_ corresponds, unambiguously, to a precise instant in time (to
 * nanosecond precision). This means that attaching a time zone to a timestamp
 * is always unambiguous because there's never any question as to which
 * instant it refers to. This is true even for gaps in civil time.
 *
 * For example, in `America / NewYork`, clocks were moved ahead one hour
 * at clock time `2024 - 03 - 10 02: 00: 00`. That is, the 2 o'clock hour never
 * appeared on clocks in the `America / NewYork` region. Since parsing a
 * timestamp always requires an offset, the time it refers to is unambiguous.
 * We can see this by writing a clock time, `02: 30`, that never existed but
 * with two different offsets:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Timestamp
 *
 * // All we're doing here is attaching an offset to a civil datetime.
 * // There is no time zone information here, and thus there is no
 * // accounting for ambiguity due to daylight saving time transitions.
 * val beforeHourJump: Timestamp = when (val tryResult = "2024-03-10 02:30-04".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val afterHourJump: Timestamp = when (val tryResult = "2024-03-10 02:30-05".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * // This shows the instant in time in UTC.
 * check(beforeHourJump.toString() == "2024-03-10T06:30:00Z")
 * check(afterHourJump.toString() == "2024-03-10T07:30:00Z")
 * // Now let's attach each instant to an `America / NewYork` time zone.
 * val zdtBefore = when (val tryResult = beforeHourJump.inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val zdtAfter = when (val tryResult = afterHourJump.inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * // And now we can see that even though the original instant refers to
 * // the 2 o'clock hour, since that hour never existed on the clocks in
 * // `America / NewYork`, an instant with a time zone correctly adjusts.
 * check(zdtBefore.toString() == "2024-03-10T01:30:00-05:00[America/NewYork]")
 * check(zdtAfter.toString() == "2024-03-10T03:30:00-04:00[America/NewYork]")
 * return Result.Ok(Unit)
 * ```
 *
 * In the example above, there is never a step that is incorrect or has an
 * alternative answer. Every step is unambiguous because we never involve
 * any [`civil`](civil) datetimes.
 *
 * But note that if the datetime string you're parsing from lacks an offset,
 * then it *could* be ambiguous even if a time zone is specified. In this
 * case, parsing will always fail:
 *
 * ```kotlin
 * import jiff.Timestamp
 *
 * val result = "2024-06-30 08:30[America/NewYork]".parse<Timestamp>()
 * check(result.unwrapErr().toString() == "failed to find offset component in \"2024-06-30 08:30[America/NewYork]\", which is required for parsing a timestamp")
 * ```
 *
 * # Converting a civil datetime to a timestamp
 *
 * Sometimes you want to convert the "time on the clock" to a precise instant
 * in time. One way to do this was demonstrated in the previous section, but
 * it only works if you know your current time zone offset:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Timestamp
 *
 * val ts: Timestamp = when (val tryResult = "2024-06-30 08:36-04".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(ts.toString() == "2024-06-30T12:36:00Z")
 * return Result.Ok(Unit)
 * ```
 *
 * The above happened to be the precise instant in time I wrote the example.
 * Since I happened to know the offset, this worked okay. But what if I
 * didn't? We could instead construct a civil datetime and attach a time zone
 * to it. This will create a [Zoned] value, from which we can access the
 * timestamp:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 *
 * val clock = when (val tryResult = date(2024, 6, 30).at(8, 36, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(clock.timestamp().toString() == "2024-06-30T12:36:00Z")
 * return Result.Ok(Unit)
 * ```
 */
public open class Timestamp(
    public var second: UnixSeconds,
    public var nanosecond: FractionalNanosecond,
) : Add<Span, Timestamp>, AddAssign<Span>, Sub<Span, Timestamp>, SubAssign<Span> {
    public open fun clone(): Timestamp = Timestamp(second, nanosecond)

    /**
     * Returns this timestamp as a number of seconds since the Unix epoch.
     *
     * This only returns the number of whole seconds. That is, if there are
     * any fractional seconds in this timestamp, then they are truncated.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     *
     * val ts = when (val tryResult = Timestamp.new(5, 123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts.asSecond() == 5)
     * val ts1 = when (val tryResult = Timestamp.new(5, 999999999)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts1.asSecond() == 5)
     * val ts2 = when (val tryResult = Timestamp.new(-5, -123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts2.asSecond() == -5)
     * val ts3 = when (val tryResult = Timestamp.new(-5, -999999999)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts3.asSecond() == -5)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun asSecond(): Long = this.asSecondRanged().get()

    /**
     * Returns this timestamp as a number of milliseconds since the Unix
     * epoch.
     *
     * This only returns the number of whole milliseconds. That is, if there
     * are any fractional milliseconds in this timestamp, then they are
     * truncated.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     *
     * val ts = when (val tryResult = Timestamp.new(5, 123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts.asMillisecond() == 5123)
     * val ts1 = when (val tryResult = Timestamp.new(5, 999999999)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts1.asMillisecond() == 5999)
     * val ts2 = when (val tryResult = Timestamp.new(-5, -123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts2.asMillisecond() == -5123)
     * val ts3 = when (val tryResult = Timestamp.new(-5, -999999999)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts3.asMillisecond() == -5999)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun asMillisecond(): Long = this.asMillisecondRanged().get()

    /**
     * Returns this timestamp as a number of microseconds since the Unix
     * epoch.
     *
     * This only returns the number of whole microseconds. That is, if there
     * are any fractional microseconds in this timestamp, then they are
     * truncated.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     *
     * val ts = when (val tryResult = Timestamp.new(5, 123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts.asMicrosecond() == 5123456)
     * val ts1 = when (val tryResult = Timestamp.new(5, 999999999)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts1.asMicrosecond() == 5999999)
     * val ts2 = when (val tryResult = Timestamp.new(-5, -123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts2.asMicrosecond() == -5123456)
     * val ts3 = when (val tryResult = Timestamp.new(-5, -999999999)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts3.asMicrosecond() == -5999999)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun asMicrosecond(): Long = this.asMicrosecondRanged().get()

    /**
     * Returns this timestamp as a number of nanoseconds since the Unix
     * epoch.
     *
     * Since a `Timestamp` has a nanosecond precision, the nanoseconds
     * returned here represent this timestamp losslessly. That is, the
     * nanoseconds returned can be used with [Timestamp.fromNanosecond] to
     * create an identical timestamp with no loss of precision.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     *
     * val ts = when (val tryResult = Timestamp.new(5, 123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts.asNanosecond() == 5123456789)
     * val ts1 = when (val tryResult = Timestamp.new(5, 999999999)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts1.asNanosecond() == 5999999999)
     * val ts2 = when (val tryResult = Timestamp.new(-5, -123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts2.asNanosecond() == -5123456789)
     * val ts3 = when (val tryResult = Timestamp.new(-5, -999999999)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts3.asNanosecond() == -5999999999)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun asNanosecond(): I128 = this.asNanosecondRanged().get()

    /**
     * Returns the fractional second component of this timestamp in units
     * of milliseconds.
     *
     * It is guaranteed that this will never return a value that is greater
     * than 1 second (or less than -1 second).
     *
     * This only returns the number of whole milliseconds. That is, if there
     * are any fractional milliseconds in this timestamp, then they are
     * truncated.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     *
     * val ts = when (val tryResult = Timestamp.new(5, 123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts.subsecMillisecond() == 123)
     * val ts1 = when (val tryResult = Timestamp.new(5, 999999999)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts1.subsecMillisecond() == 999)
     * val ts2 = when (val tryResult = Timestamp.new(-5, -123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts2.subsecMillisecond() == -123)
     * val ts3 = when (val tryResult = Timestamp.new(-5, -999999999)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts3.subsecMillisecond() == -999)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun subsecMillisecond(): Int = this.subsecMillisecondRanged().get()

    /**
     * Returns the fractional second component of this timestamp in units of
     * microseconds.
     *
     * It is guaranteed that this will never return a value that is greater
     * than 1 second (or less than -1 second).
     *
     * This only returns the number of whole microseconds. That is, if there
     * are any fractional microseconds in this timestamp, then they are
     * truncated.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     *
     * val ts = when (val tryResult = Timestamp.new(5, 123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts.subsecMicrosecond() == 123456)
     * val ts1 = when (val tryResult = Timestamp.new(5, 999999999)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts1.subsecMicrosecond() == 999999)
     * val ts2 = when (val tryResult = Timestamp.new(-5, -123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts2.subsecMicrosecond() == -123456)
     * val ts3 = when (val tryResult = Timestamp.new(-5, -999999999)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts3.subsecMicrosecond() == -999999)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun subsecMicrosecond(): Int = this.subsecMicrosecondRanged().get()

    /**
     * Returns the fractional second component of this timestamp in units of
     * nanoseconds.
     *
     * It is guaranteed that this will never return a value that is greater
     * than 1 second (or less than -1 second).
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     *
     * val ts = when (val tryResult = Timestamp.new(5, 123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts.subsecNanosecond() == 123456789)
     * val ts1 = when (val tryResult = Timestamp.new(5, 999999999)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts1.subsecNanosecond() == 999999999)
     * val ts2 = when (val tryResult = Timestamp.new(-5, -123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts2.subsecNanosecond() == -123456789)
     * val ts3 = when (val tryResult = Timestamp.new(-5, -999999999)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts3.subsecNanosecond() == -999999999)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun subsecNanosecond(): Int = this.subsecNanosecondRanged().get()

    /**
     * Returns this timestamp as a [SignedDuration] since the Unix epoch.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.SignedDuration
     * import jiff.Timestamp
     *
     * check(Timestamp.UNIX_EPOCH.asDuration() == SignedDuration.ZERO)
     * check(when (val tryResult = Timestamp.new(5, 123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.asDuration() == SignedDuration.new(5, 123456789))
     * check(when (val tryResult = Timestamp.new(-5, -123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.asDuration() == SignedDuration.new(-5, -123456789))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun asDuration(): SignedDuration = SignedDuration.fromTimestamp(this)

    /**
     * Returns the sign of this timestamp.
     *
     * This can return one of three possible values:
     *
     * * `0` when this timestamp is precisely equivalent to
     * [Timestamp.UnixEpoch].
     * * `1` when this timestamp occurs after the Unix epoch.
     * * `- 1` when this timestamp occurs before the Unix epoch.
     *
     * The sign returned is guaranteed to match the sign of all "getter"
     * methods on `Timestamp`. For example, [Timestamp.asSecond] and
     * [Timestamp.subsecNanosecond]. This is true even if the signs
     * of the `second` and `nanosecond` components were mixed when given to
     * the [Timestamp.new] constructor.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     *
     * val ts = when (val tryResult = Timestamp.new(5, -999999999)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts.signum() == 1)
     * // The mixed signs were normalized away!
     * check(ts.asSecond() == 4)
     * check(ts.subsecNanosecond() == 1)
     * // The same applies for negative timestamps.
     * val ts1 = when (val tryResult = Timestamp.new(-5, 999999999)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts1.signum() == -1)
     * check(ts1.asSecond() == -4)
     * check(ts1.subsecNanosecond() == -1)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun signum(): Byte =
        if (this.isZero()) {
            0
        } else if (this.asSecond() > 0L || this.subsecNanosecond() > 0) {
            1
        } else {
            -1
        }

    /**
     * Returns true if and only if this timestamp corresponds to the instant
     * in time known as the Unix epoch.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.Timestamp
     *
     * check(Timestamp.UNIX_EPOCH.isZero())
     * ```
     */
    public open fun isZero(): Boolean = this.asSecond() == 0L && this.subsecNanosecond() == 0

    /**
     * Creates a [Zoned] value by attaching a time zone for the given name
     * to this instant in time.
     *
     * The name given is resolved to a [TimeZone] by using the default
     * [`TimeZoneDatabase`](tz.TimeZoneDatabase) created by
     * [`tz.db`](tz.db). Indeed, this is a convenience function
     * for [Timestamp.toZoned] where the time zone database lookup
     * is done automatically.
     *
     * Assuming the time zone name could be resolved to a [TimeZone], this
     * routine is otherwise infallible and never results in any ambiguity
     * since both a [Timestamp] and a [Zoned] correspond to precise
     * instant in time. This is unlike
     * [`civil.DateTime.toZoned`](civil.DateTime.toZoned),
     * where a civil datetime might correspond to more than one instant in
     * time (i.e., a fold, typically DST ending) or no instants in time (i.e.,
     * a gap, typically DST starting).
     *
     * # Errors
     *
     * This returns an error when the given time zone name could not be found
     * in the default time zone database.
     *
     * # Example
     *
     * This is a simple example of converting the instant that is `123, 456, 789`
     * seconds after the Unix epoch to an instant that is aware of its time
     * zone:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     *
     * val ts = Timestamp.new(123456789, 0).unwrap()
     * val zdt = when (val tryResult = ts.inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.toString() == "1973-11-29T16:33:09-05:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     *
     * This can be used to answer questions like, "What time was it at the
     * Unix epoch in Tasmania?"
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     *
     * // Time zone database lookups are case insensitive!
     * val zdt = when (val tryResult = Timestamp.UNIX_EPOCH.inTz("australia/tasmania")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.toString() == "1970-01-01T11:00:00+11:00[Australia/Tasmania]")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: errors
     *
     * This routine can return an error when the time zone is unrecognized:
     *
     * ```kotlin
     * import jiff.Timestamp
     *
     * check(Timestamp.UNIX_EPOCH.inTz("does not exist").isErr())
     * ```
     */
    public open fun inTz(timeZoneName: String): Result<Zoned, Error> {
        val tz = when (val tryResult = db().get(timeZoneName)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        return Result.Ok<Zoned, Error>(this.toZoned(tz))
    }

    /**
     * Creates a [Zoned] value by attaching the given time zone to this
     * instant in time.
     *
     * This is infallible and never results in any ambiguity since both a
     * [Timestamp] and a [Zoned] correspond to precise instant in time.
     * This is unlike
     * [`civil.DateTime.toZoned`](civil.DateTime.toZoned),
     * where a civil datetime might correspond to more than one instant in
     * time (i.e., a fold, typically DST ending) or no instants in time (i.e.,
     * a gap, typically DST starting).
     *
     * In the common case of a time zone being represented as a name string,
     * like `Australia / Tasmania`, consider using [Timestamp.inTz]
     * instead.
     *
     * # Example
     *
     * This example shows how to create a zoned value with a fixed time zone
     * offset:
     *
     * ```kotlin
     * import jiff.Timestamp
     * import jiff.tz
     * import jiff.tz.TimeZone
     * import jiff.tz.offset
     *
     * val ts = Timestamp.new(123456789, 0).unwrap()
     * val tz = TimeZone.fixed(offset(-4))
     * val zdt = ts.toZoned(tz)
     * // A time zone annotation is still included in the printable version
     * // of the Zoned value, but it is fixed to a particular offset.
     * check(zdt.toString() == "1973-11-29T17:33:09-04:00[-04:00]")
     * ```
     *
     * # Example: POSIX time zone strings
     *
     * This example shows how to create a time zone from a POSIX time zone
     * string that describes the transition to and from daylight saving
     * time for `America / StJohns`. In particular, this rule uses non-zero
     * minutes, which is atypical.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.tz.TimeZone
     *
     * val ts = when (val tryResult = Timestamp.new(123456789, 0)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val tz = when (val tryResult = TimeZone.posix("NST3:30NDT,M3.2.0,M11.1.0")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt = ts.toZoned(tz)
     * // There isn't any agreed upon mechanism for transmitting a POSIX time
     * // zone string within an RFC 9557 TZ annotation, so Jiff just emits the
     * // offset. In practice, POSIX TZ strings are rarely user facing anyway.
     * // (They are still in widespread use as an implementation detail of the
     * // IANA Time Zone Database however.)
     * check(zdt.toString() == "1973-11-29T18:03:09-03:30[-03:30]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun toZoned(tz: TimeZone): Zoned = Zoned.new(this, tz)

    /**
     * Add the given span of time to this timestamp.
     *
     * This operation accepts three different duration types: [Span],
     * [SignedDuration] or [std.time.Duration]. This is achieved via
     * `From` trait implementations for the [TimestampArithmetic] type.
     *
     * # Properties
     *
     * Given a timestamp `ts1` and a span `s`, and assuming `ts2 = ts1 + s`
     * exists, it follows then that `ts1 = ts2 - s` for all values of `ts1`
     * and `s` that sum to a valid `ts2`.
     *
     * In short, subtracting the given span from the sum returned by this
     * function is guaranteed to result in precisely the original timestamp.
     *
     * # Errors
     *
     * If the sum would overflow the minimum or maximum timestamp values, then
     * an error is returned.
     *
     * This also returns an error if the given duration is a `Span` with any
     * non-zero units greater than hours. If you want to use bigger units,
     * convert this timestamp to a `Zoned` and use [Zoned.checkedAdd].
     * This error occurs because a `Timestamp` has no time zone attached to
     * it, and thus cannot unambiguously resolve the length of a single day.
     *
     * # Example
     *
     * This shows how to add `5` hours to the Unix epoch:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.ToSpan
     *
     * val ts = when (val tryResult = Timestamp.UNIX_EPOCH.checkedAdd(5.hours())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts.toString() == "1970-01-01T05:00:00Z")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: negative spans are supported
     *
     * This shows how to add `- 5` hours to the Unix epoch. This is the same
     * as subtracting `5` hours from the Unix epoch.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.ToSpan
     *
     * val ts = when (val tryResult = Timestamp.UNIX_EPOCH.checkedAdd(-5.hours())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts.toString() == "1969-12-31T19:00:00Z")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: available via addition operator
     *
     * This routine can be used via the `+` operator. Note though that if it
     * fails, it will result in a panic.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.ToSpan
     *
     * val ts1 = when (val tryResult = Timestamp.new(2999999999, 0)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts1.toString() == "2065-01-24T05:19:59Z")
     * val ts2 = ts1 + 1.hour().minutes(30).nanoseconds(123)
     * check(ts2.toString() == "2065-01-24T06:49:59.000000123Z")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: error on overflow
     *
     * ```kotlin
     * import jiff.Timestamp
     * import jiff.ToSpan
     *
     * val ts = Timestamp.MAX
     * check(ts.toString() == "9999-12-30T22:00:00.999999999Z")
     * check(ts.checkedAdd(1.nanosecond()).isErr())
     * val ts1 = Timestamp.MIN
     * check(ts1.toString() == "-009999-01-02T01:59:59Z")
     * check(ts1.checkedAdd(-1.nanosecond()).isErr())
     * ```
     *
     * # Example: adding absolute durations
     *
     * This shows how to add signed and unsigned absolute durations to a
     * `Timestamp`.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.Timestamp
     *
     * val ts1 = when (val tryResult = Timestamp.new(2999999999, 0)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts1.toString() == "2065-01-24T05:19:59Z")
     * val dur = SignedDuration.new(60 * 60 + 30 * 60, 123)
     * check(when (val tryResult = ts1.checkedAdd(dur)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2065-01-24T06:49:59.000000123Z")
     * val dur1 = Duration.new(60 * 60 + 30 * 60, 123)
     * check(when (val tryResult = ts1.checkedAdd(dur1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2065-01-24T06:49:59.000000123Z")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun checkedAdd(duration: TimestampArithmetic): Result<Timestamp, Error> {
        val duration1: TimestampArithmetic = duration
        return duration1.checkedAdd(this)
    }

    public open fun checkedAddSpan(span: Span): Result<Timestamp, Error> {
        when (val matchVal = span.smallestNonTimeNonZeroUnitError()) {
            null -> {}
            else -> {
                val err = matchVal
                return err(err)
            }
        }
        if (span.isZero()) {
            return Result.Ok<Timestamp, Error>(this)
        }
        // The common case is probably a span without fractional seconds, so
        // we specialize for that since it requires a fair bit less math.
        //
        // Note that this only works when *both* the span and timestamp lack
        // fractional seconds.
        if (this.subsecNanosecondRanged() == 0) {
            when (val matchVal1 = span.toInvariantSeconds()) {
                null -> {}
                else -> {
                    val spanSeconds = matchVal1
                    val timeSeconds = this.asSecondRanged()
                    val sum =
                        when (val tryResult = timeSeconds.tryCheckedAdd("span", spanSeconds).withContext({
                            err("adding {span} to {self} overflowed")
                        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
                    return Result.Ok<Timestamp, Error>(Timestamp.fromSecondRanged(sum))
                }
            }
        }
        val timeNanos = this.asNanosecondRanged()
        val spanNanos = span.toInvariantNanoseconds()
        val sum1 = when (val tryResult = timeNanos.tryCheckedAdd("span", spanNanos).withContext({ err("adding {span} to {self} overflowed") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
        return Result.Ok<Timestamp, Error>(Timestamp.fromNanosecondRanged(sum1))
    }

    public open fun checkedAddDuration(duration: SignedDuration): Result<Timestamp, Error> {
        val start = this.asDuration()
        val end = when (val tryResult = (start.checkedAdd(duration)?.let { Result.Ok<SignedDuration, Error>(it) } ?: Result.Err<SignedDuration, Error>(err("overflow when adding {duration:?} to {self}")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
        return Timestamp.fromDuration(end)
    }

    /**
     * This routine is identical to [Timestamp.checkedAdd] with the
     * duration negated.
     *
     * # Errors
     *
     * This has the same error conditions as [Timestamp.checkedAdd].
     *
     * # Example
     *
     * This routine can be used via the `-` operator. Note though that if it
     * fails, it will result in a panic.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.SignedDuration
     * import jiff.Timestamp
     * import jiff.ToSpan
     *
     * val ts1 = when (val tryResult = Timestamp.new(2999999999, 0)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts1.toString() == "2065-01-24T05:19:59Z")
     * val ts2 = ts1 - 1.hour().minutes(30).nanoseconds(123)
     * check(ts2.toString() == "2065-01-24T03:49:58.999999877Z")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: use with [SignedDuration] and [std.time.Duration]
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.Timestamp
     *
     * val ts1 = when (val tryResult = Timestamp.new(2999999999, 0)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts1.toString() == "2065-01-24T05:19:59Z")
     * val dur = SignedDuration.new(60 * 60 + 30 * 60, 123)
     * check(when (val tryResult = ts1.checkedSub(dur)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2065-01-24T03:49:58.999999877Z")
     * val dur1 = Duration.new(60 * 60 + 30 * 60, 123)
     * check(when (val tryResult = ts1.checkedSub(dur1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2065-01-24T03:49:58.999999877Z")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun checkedSub(duration: TimestampArithmetic): Result<Timestamp, Error> {
        val duration1: TimestampArithmetic = duration
        return duration1.checkedNeg()?.let({ ta -> ta.checkedAdd(this) })
    }

    /**
     * This routine is identical to [Timestamp.checkedAdd], except the
     * result saturates on overflow. That is, instead of overflow, either
     * [Timestamp.Min] or [Timestamp.Max] is returned.
     *
     * # Errors
     *
     * This returns an error if the given `Span` contains any non-zero units
     * greater than hours.
     *
     * # Example
     *
     * This example shows that arithmetic saturates on overflow.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.Timestamp
     * import jiff.ToSpan
     *
     * check(Timestamp.MAX == when (val tryResult = Timestamp.MAX.saturatingAdd(1.nanosecond())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * check(Timestamp.MIN == when (val tryResult = Timestamp.MIN.saturatingAdd(-1.nanosecond())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * check(Timestamp.MAX == when (val tryResult = Timestamp.UNIX_EPOCH.saturatingAdd(SignedDuration.MAX)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * check(Timestamp.MIN == when (val tryResult = Timestamp.UNIX_EPOCH.saturatingAdd(SignedDuration.MIN)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * check(Timestamp.MAX == when (val tryResult = Timestamp.UNIX_EPOCH.saturatingAdd(Duration.MAX)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun saturatingAdd(duration: TimestampArithmetic): Result<Timestamp, Error> {
        val duration1: TimestampArithmetic = duration
        return duration1.saturatingAdd(this).context("saturating `Timestamp` arithmetic requires only time units")
    }

    /**
     * This routine is identical to [Timestamp.saturatingAdd] with the
     * span parameter negated.
     *
     * # Errors
     *
     * This returns an error if the given `Span` contains any non-zero units
     * greater than hours.
     *
     * # Example
     *
     * This example shows that arithmetic saturates on overflow.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.Timestamp
     * import jiff.ToSpan
     *
     * check(Timestamp.MIN == when (val tryResult = Timestamp.MIN.saturatingSub(1.nanosecond())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * check(Timestamp.MAX == when (val tryResult = Timestamp.MAX.saturatingSub(-1.nanosecond())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * check(Timestamp.MIN == when (val tryResult = Timestamp.UNIX_EPOCH.saturatingSub(SignedDuration.MAX)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * check(Timestamp.MAX == when (val tryResult = Timestamp.UNIX_EPOCH.saturatingSub(SignedDuration.MIN)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * check(Timestamp.MIN == when (val tryResult = Timestamp.UNIX_EPOCH.saturatingSub(Duration.MAX)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun saturatingSub(duration: TimestampArithmetic): Result<Timestamp, Error> {
        val duration1: TimestampArithmetic = duration
        val duration2 = when (val tryResult = duration1.checkedNeg()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Ok<Timestamp, Error>(Timestamp.MIN) }
        return this.saturatingAdd(duration2)
    }

    /**
     * Returns a span representing the elapsed time from this timestamp until
     * the given `other` timestamp.
     *
     * When `other` occurs before this timestamp, then the span returned will
     * be negative.
     *
     * Depending on the input provided, the span returned is rounded. It may
     * also be balanced up to bigger units than the default. By default,
     * the span returned is balanced such that the biggest possible unit is
     * seconds.
     *
     * This operation is configured by providing a [TimestampDifference]
     * value. Since this routine accepts anything that implements
     * `Into<TimestampDifference>`, once can pass a `Timestamp` directly.
     * One can also pass a `(Unit, Timestamp)`, where `Unit` is treated as
     * [TimestampDifference.largest].
     *
     * # Properties
     *
     * It is guaranteed that if the returned span is subtracted from `other`,
     * and if no rounding is requested, then the original timestamp will be
     * returned.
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
     * An error can occur in some cases when the requested configuration
     * would result in a span that is beyond allowable limits. For example,
     * the nanosecond component of a span cannot represent the span of
     * time between the minimum and maximum timestamps supported by Jiff.
     * Therefore, if one requests a span with its largest unit set to
     * [Unit.Nanosecond], then it's possible for this routine to fail.
     *
     * An error can also occur if `TimestampDifference` is misconfigured. For
     * example, if the smallest unit provided is bigger than the largest unit,
     * or if the largest unit provided is bigger than hours. (To use bigger
     * units with an instant in time, use [Zoned.until] instead.)
     *
     * It is guaranteed that if one provides a timestamp with the default
     * [TimestampDifference] configuration, then this routine will never
     * fail.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.ToSpan
     *
     * val earlier: Timestamp = when (val tryResult = "2006-08-24T22:30:00Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val later: Timestamp = when (val tryResult = "2019-01-31 21:00:00Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = earlier.until(later)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 392509800.seconds().fieldwise())
     * // Flipping the timestamps is fine, but you'll get a negative span.
     * check(when (val tryResult = later.until(earlier)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == -392509800.seconds().fieldwise())
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: using bigger units
     *
     * This example shows how to expand the span returned to bigger units.
     * This makes use of a `From<(Unit, Timestamp)> for TimestampDifference`
     * trait implementation.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val ts1: Timestamp = when (val tryResult = "1995-12-07T03:24:30.000003500Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val ts2: Timestamp = when (val tryResult = "2019-01-31 15:30:00Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // The default limits durations to using "seconds" as the biggest unit.
     * val span = when (val tryResult = ts1.until(ts2)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span.toString() == "PT730641929.9999965S")
     * // But we can ask for units all the way up to hours.
     * val span1 = when (val tryResult = ts1.until(Pair(Unit.Hour, ts2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1.toString() == "PT202956H5M29.9999965S")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: rounding the result
     *
     * This shows how one might find the difference between two timestamps and
     * have the result rounded such that sub-seconds are removed.
     *
     * In this case, we need to hand-construct a [TimestampDifference]
     * in order to gain full configurability.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.TimestampDifference
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val ts1: Timestamp = when (val tryResult = "1995-12-07 03:24:30.000003500Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val ts2: Timestamp = when (val tryResult = "2019-01-31 15:30:00Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = ts1.until(TimestampDifference.from(ts2).smallest(Unit.Second))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span.toString() == "PT730641929S")
     * // We can combine smallest and largest units too!
     * val span1 = when (val tryResult = ts1.until(TimestampDifference.from(ts2).smallest(Unit.Second).largest(Unit.Hour))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1.toString() == "PT202956H5M29S")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun until(other: TimestampDifference): Result<Span, Error> {
        val args: TimestampDifference = other
        val span = when (val tryResult = args.untilWithLargestUnit(this)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return if (args.roundingMayChangeSpan()) {
            span.round(args.round)
        } else {
            Result.Ok<Span, Error>(span)
        }
    }

    /**
     * This routine is identical to [Timestamp.until], but the order of the
     * parameters is flipped.
     *
     * # Errors
     *
     * This has the same error conditions as [Timestamp.until].
     *
     * # Example
     *
     * This routine can be used via the `-` operator. Since the default
     * configuration is used and because a `Span` can represent the difference
     * between any two possible timestamps, it will never panic.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.ToSpan
     *
     * val earlier: Timestamp = when (val tryResult = "2006-08-24T22:30:00Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val later: Timestamp = when (val tryResult = "2019-01-31 21:00:00Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(later - earlier == 392509800.seconds().fieldwise())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun since(other: TimestampDifference): Result<Span, Error> {
        val args: TimestampDifference = other
        val span = -when (val tryResult = args.untilWithLargestUnit(this)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return if (args.roundingMayChangeSpan()) {
            span.round(args.round)
        } else {
            Result.Ok<Span, Error>(span)
        }
    }

    /**
     * Returns an absolute duration representing the elapsed time from this
     * timestamp until the given `other` timestamp.
     *
     * When `other` occurs before this timestamp, then the duration returned
     * will be negative.
     *
     * Unlike [Timestamp.until], this always returns a duration
     * corresponding to a 96-bit integer of nanoseconds between two
     * timestamps.
     *
     * # Fallibility
     *
     * This routine never panics or returns an error. Since there are no
     * configuration options that can be incorrectly provided, no error is
     * possible when calling this routine. In contrast, [Timestamp.until]
     * can return an error in some cases due to misconfiguration. But like
     * this routine, [Timestamp.until] never panics or returns an error in
     * its default configuration.
     *
     * # When should I use this versus [Timestamp.until]?
     *
     * See the type documentation for [SignedDuration] for the section on
     * when one should use [Span] and when one should use `SignedDuration`.
     * In short, use `Span` (and therefore `Timestamp.until`) unless you have
     * a specific reason to do otherwise.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.SignedDuration
     * import jiff.Timestamp
     *
     * val earlier: Timestamp = when (val tryResult = "2006-08-24T22:30:00Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val later: Timestamp = when (val tryResult = "2019-01-31 21:00:00Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(earlier.durationUntil(later) == SignedDuration.fromSecs(392509800))
     * // Flipping the timestamps is fine, but you'll get a negative span.
     * check(later.durationUntil(earlier) == SignedDuration.fromSecs(-392509800))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: difference with [Timestamp.until]
     *
     * The primary difference between this routine and
     * `Timestamp.until`, other than the return type, is that this
     * routine is likely to be faster. Namely, it does simple 96-bit
     * integer math, where as `Timestamp.until` has to do a bit more
     * work to deal with the different types of units on a `Span`.
     *
     * Additionally, since the difference between two timestamps is always
     * expressed in units of hours or smaller, and units of hours or smaller
     * are always uniform, there is no "expressive" difference between this
     * routine and `Timestamp.until`. Because of this, one can always
     * convert between `Span` and `SignedDuration` as returned by methods
     * on `Timestamp` without a relative datetime:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.SignedDuration
     * import jiff.Span
     * import jiff.Timestamp
     *
     * val ts1: Timestamp = when (val tryResult = "2024-02-28T00:00:00Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val ts2: Timestamp = when (val tryResult = "2024-03-01T00:00:00Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val dur = ts1.durationUntil(ts2)
     * // Guaranteed to never fail because the duration
     * // between two civil times never exceeds the limits
     * // of a `Span`.
     * val span = Span.tryFrom(dur).unwrap()
     * check(RustAllocString.from("$span") == "172800s")
     * // Guaranteed to succeed and always return the original
     * // duration because the units are always hours or smaller,
     * // and thus uniform. This means a relative datetime is
     * // never required to do this conversion.
     * val dur1 = SignedDuration.tryFrom(span).unwrap()
     * check(dur1 == SignedDuration.fromSecs(172800))
     * return Result.Ok(Unit)
     * ```
     *
     * This conversion guarantee also applies to [Timestamp.until] since it
     * always returns a balanced span. That is, it never returns spans like
     * `1 second 1000 milliseconds`. (Those cannot be losslessly converted to
     * a `SignedDuration` since a `SignedDuration` is only represented as a
     * single 96-bit integer of nanoseconds.)
     */
    public open fun durationUntil(other: Timestamp): SignedDuration = SignedDuration.timestampUntil(this, other)

    /**
     * This routine is identical to [Timestamp.durationUntil], but the
     * order of the parameters is flipped.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.SignedDuration
     * import jiff.Timestamp
     *
     * val earlier: Timestamp = when (val tryResult = "2006-08-24T22:30:00Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val later: Timestamp = when (val tryResult = "2019-01-31 21:00:00Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(later.durationSince(earlier) == SignedDuration.fromSecs(392509800))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun durationSince(other: Timestamp): SignedDuration = SignedDuration.timestampUntil(other, this)

    /**
     * Rounds this timestamp according to the [TimestampRound] configuration
     * given.
     *
     * The principal option is [TimestampRound.smallest], which allows
     * one to configure the smallest units in the returned timestamp.
     * Rounding is what determines whether the specified smallest unit
     * should keep its current value or whether it should be incremented.
     * Moreover, the amount it should be incremented can be configured via
     * [TimestampRound.increment]. Finally, the rounding strategy itself
     * can be configured via [TimestampRound.mode].
     *
     * Note that this routine is generic and accepts anything that
     * implements `Into<TimestampRound>`. Some notable implementations are:
     *
     * * `From<Unit> for TimestampRound`, which will automatically create a
     * `TimestampRound.new().smallest(unit)` from the unit provided.
     * * `From<(Unit, Long)> for TimestampRound`, which will automatically
     * create a `TimestampRound.new().smallest(unit).increment(number)` from
     * the unit and increment provided.
     *
     * # Errors
     *
     * This returns an error if the smallest unit configured on the given
     * [TimestampRound] is bigger than hours.
     *
     * The rounding increment, when combined with the smallest unit (which
     * defaults to [Unit.Nanosecond]), must divide evenly into `86, 400`
     * seconds (one 24-hour civil day). For example, increments of both
     * 45 seconds and 15 minutes are allowed, but 7 seconds and 25 minutes are
     * both not allowed.
     *
     * # Example
     *
     * This is a basic example that demonstrates rounding a timestamp to the
     * nearest hour. This also demonstrates calling this method with the
     * smallest unit directly, instead of constructing a `TimestampRound`
     * manually.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.Unit
     *
     * val ts: Timestamp = when (val tryResult = "2024-06-19 15:30:00Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = ts.round(Unit.Hour)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-06-19T16:00:00Z")
     * val ts1: Timestamp = when (val tryResult = "2024-06-19 15:29:59Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = ts1.round(Unit.Hour)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-06-19T15:00:00Z")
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
     * import jiff.Timestamp
     * import jiff.TimestampRound
     * import jiff.Unit
     *
     * // The default will round up to the next hour for any time past the
     * // 30 minute mark, but using truncation rounding will always round
     * // down.
     * val ts: Timestamp = when (val tryResult = "2024-06-19 15:30:00Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = ts.round(TimestampRound.new().smallest(Unit.Hour).mode(RoundMode.Trunc))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-06-19T15:00:00Z")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: rounding to the nearest 5 minute increment
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.Unit
     *
     * // rounds down
     * val ts: Timestamp = when (val tryResult = "2024-06-19T15:27:29.999999999Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = ts.round(Pair(Unit.Minute, 5))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-06-19T15:25:00Z")
     * // rounds up
     * val ts1: Timestamp = when (val tryResult = "2024-06-19T15:27:30Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = ts1.round(Pair(Unit.Minute, 5))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-06-19T15:30:00Z")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun round(options: TimestampRound): Result<Timestamp, Error> {
        val options1: TimestampRound = options
        return options1.round(this)
    }

    /**
     * Return an iterator of periodic timestamps determined by the given span.
     *
     * The given span may be negative, in which case, the iterator will move
     * backwards through time. The iterator won't stop until either the span
     * itself overflows, or it would otherwise exceed the minimum or maximum
     * `Timestamp` value.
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
     * import jiff.Timestamp
     * import jiff.ToSpan
     *
     * val start: Timestamp = when (val tryResult = "2023-07-15 16:30:00-04".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val end = when (val tryResult = start.checkedAdd(48.hours())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val scanTimes = Vec.new()
     * for (ts in start.series(5.hours()).takeWhile({ ts -> ts <= end })) {
     *     scanTimes.push(ts)
     * }
     * check(scanTimes == Vec.from(listOf(when (val tryResult = "2023-07-15 16:30:00-04:00".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }, when (val tryResult = "2023-07-15 21:30:00-04:00".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }, when (val tryResult = "2023-07-16 02:30:00-04:00".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }, when (val tryResult = "2023-07-16 07:30:00-04:00".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }, when (val tryResult = "2023-07-16 12:30:00-04:00".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }, when (val tryResult = "2023-07-16 17:30:00-04:00".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }, when (val tryResult = "2023-07-16 22:30:00-04:00".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }, when (val tryResult = "2023-07-17 03:30:00-04:00".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }, when (val tryResult = "2023-07-17 08:30:00-04:00".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }, when (val tryResult = "2023-07-17 13:30:00-04:00".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun series(period: Span): TimestampSeries = TimestampSeries.new(this, period)

    /**
     * Parsing and formatting APIs.
     */
    /**
     * Formats this timestamp according to the given `format`.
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
     * This shows how to format a timestamp into a human readable datetime
     * in UTC:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.civil.date
     *
     * val ts = when (val tryResult = Timestamp.fromSecond(86400)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val string = ts.strftime("%a %b %e %I:%M:%S %p UTC %Y").toString()
     * check(string == "Fri Jan  2 12:00:00 AM UTC 1970")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun strftime(format: List<UByte>): Display = Display(fmt = format, tm = BrokenDownTime.from((this)))

    /**
     * Format a `Timestamp` datetime into a string with the given offset.
     *
     * This will format to an RFC 3339 compatible string with an offset.
     *
     * This will never use either `Z` (for Zulu time) or `- 00: 00` as an
     * offset. This is because Zulu time (and `- 00: 00`) mean "the time in UTC
     * is known, but the offset to local time is unknown." Since this routine
     * accepts an explicit offset, the offset is known. For example,
     * `Offset.UTC` will be formatted as `+ 00: 00`.
     *
     * To format an RFC 3339 string in Zulu time, use the default
     * [std.fmt.Display] trait implementation on `Timestamp`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.tz
     * import jiff.tz.offset
     *
     * val ts = when (val tryResult = Timestamp.fromSecond(1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts.displayWithOffset(offset(-5)).toString() == "1969-12-31T19:00:01-05:00")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun displayWithOffset(offset: Offset): TimestampDisplayWithOffset = TimestampDisplayWithOffset(timestamp = this, offset = offset)

    /**
     * Internal APIs using Jiff ranged integers.
     */
    public open fun toItimestamp(): Composite<ITimestamp> = composite(second, this, second, nanosecond, this, nanosecond, ITimestamp, second, nanosecond)

    public open fun toItimestampConst(): ITimestamp = ITimestamp(second = this.second.getUnchecked(), nanosecond = this.nanosecond.getUnchecked())

    public open fun asSecondRanged(): UnixSeconds = this.second

    public open fun asMillisecondRanged(): UnixMilliseconds {
        val second = Ri64.rfrom(this.asSecondRanged())
        val nanosecond = Ri64.rfrom(this.subsecNanosecondRanged())
        // The minimum value of a timestamp has the fractional nanosecond set
        // to 0, but otherwise its minimum value is -999_999_999. So to avoid
        // a case where we return a ranged integer with a minimum value less
        // than the actual minimum, we clamp the fractional part to 0 when the
        // second value is the minimum.
        val (second1, nanosecond1) =
            Ri64.varyMany(listOf(second, nanosecond), { param0 ->
                if (second == Ri64.MIN_REPR && nanosecond < 0) {
                    listOf(second, c(0L).rinto())
                } else {
                    listOf(second, nanosecond)
                }
            })
        return Ri64.rfrom((second1 * MILLIS_PER_SECOND) + (nanosecond1.divCeil(NANOS_PER_MILLI)))
    }

    public open fun asMicrosecondRanged(): UnixMicroseconds {
        val second = Ri64.rfrom(this.asSecondRanged())
        val nanosecond = Ri64.rfrom(this.subsecNanosecondRanged())
        // The minimum value of a timestamp has the fractional nanosecond set
        // to 0, but otherwise its minimum value is -999_999_999. So to avoid
        // a case where we return a ranged integer with a minimum value less
        // than the actual minimum, we clamp the fractional part to 0 when the
        // second value is the minimum.
        val (second1, nanosecond1) =
            Ri64.varyMany(listOf(second, nanosecond), { param0 ->
                if (second == Ri64.MIN_REPR && nanosecond < 0) {
                    listOf(second, c(0L).rinto())
                } else {
                    listOf(second, nanosecond)
                }
            })
        return Ri64.rfrom((second1 * MICROS_PER_SECOND) + (nanosecond1.divCeil(NANOS_PER_MICRO)))
    }

    public open fun asNanosecondRanged(): UnixNanoseconds {
        val second = Ri128.rfrom(this.asSecondRanged())
        val nanosecond = Ri128.rfrom(this.subsecNanosecondRanged())
        // The minimum value of a timestamp has the fractional nanosecond set
        // to 0, but otherwise its minimum value is -999_999_999. So to avoid
        // a case where we return a ranged integer with a minimum value less
        // than the actual minimum, we clamp the fractional part to 0 when the
        // second value is the minimum.
        val (second1, nanosecond1) =
            Ri128.varyMany(listOf(second, nanosecond), { param0 ->
                if (second == Ri64.MIN_REPR && nanosecond < 0) {
                    listOf(second, c(0L).rinto())
                } else {
                    listOf(second, nanosecond)
                }
            })
        return Ri128.rfrom(second1 * NANOS_PER_SECOND + nanosecond1)
    }

    public open fun subsecMillisecondRanged(): FractionalMillisecond {
        val millis = this.subsecNanosecondRanged().divCeil(NANOS_PER_MILLI)
        return FractionalMillisecond.rfrom(millis)
    }

    public open fun subsecMicrosecondRanged(): FractionalMicrosecond {
        val micros = this.subsecNanosecondRanged().divCeil(NANOS_PER_MICRO)
        return FractionalMicrosecond.rfrom(micros)
    }

    public open fun subsecNanosecondRanged(): FractionalNanosecond = this.nanosecond

    /**
     * Converts a `Timestamp` datetime into a human readable datetime string.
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
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     *
     * val ts = when (val tryResult = Timestamp.new(1123456789, 123000000)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(RustAllocString.from("$ts") == "2005-08-07T23:19:49.123000Z")
     * // Precision values greater than 9 are clamped to 9.
     * check(RustAllocString.from("$ts") == "2005-08-07T23:19:49.123000000Z")
     * // A precision of 0 implies the entire fractional
     * // component is always truncated.
     * check(RustAllocString.from("$ts") == "2005-08-07T23:19:49Z")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = run { f.append((this).toString()); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }

    /**
     * Converts a `Timestamp` datetime into a RFC 3339 compliant string.
     *
     * Since a `Timestamp` never has an offset associated with it and is always
     * in UTC, the string emitted by this trait implementation uses `Z` for "Zulu"
     * time. The significance of Zulu time is prescribed by RFC 9557 and means
     * that "the time in UTC is known, but the offset to local time is unknown."
     * If you need to emit an RFC 3339 compliant string with a specific offset,
     * then use [Timestamp.displayWithOffset].
     *
     * # Forrmatting options supported
     *
     * * [std.fmt.Formatter.precision] can be set to control the precision
     * of the fractional second component.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     *
     * val ts = when (val tryResult = Timestamp.new(1123456789, 123000000)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(RustAllocString.from("$ts") == "2005-08-07T23:19:49.123000Z")
     * // Precision values greater than 9 are clamped to 9.
     * check(RustAllocString.from("$ts") == "2005-08-07T23:19:49.123000000Z")
     * // A precision of 0 implies the entire fractional
     * // component is always truncated.
     * check(RustAllocString.from("$ts") == "2005-08-07T23:19:49Z")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun fmtDisplay(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> {
        val precision = f.precision()?.let({ p -> UByte.tryFrom(p).unwrapOr(UByte.MAX_VALUE) })
        return DateTimePrinter.new().precision(precision).printTimestamp(this, StdFmtWrite(f)).mapErr({ io.github.kotlinmania.rustlang.core.fmt.Error() })
    }

    public open fun eq(rhs: Timestamp): Boolean = this.asSecondRanged().get() == rhs.asSecondRanged().get() && this.subsecNanosecondRanged().get() == rhs.subsecNanosecondRanged().get()

    public open fun cmp(rhs: Timestamp): Ordering = Pair(this.asSecondRanged().get(), this.subsecNanosecondRanged().get()).cmp(Pair(rhs.asSecondRanged().get(), rhs.subsecNanosecondRanged().get()))

    public open fun partialCmp(rhs: Timestamp): Ordering? = this.cmp(rhs)

    public override fun hashCode(): Int {
        var state = 0
        state = 31 * state + (this.asSecondRanged().get()).hashCode()
        state = 31 * state + (this.subsecNanosecondRanged().get()).hashCode()
        return state
    }

    /**
     * Adds a span of time to a timestamp.
     *
     * This uses checked arithmetic and panics when it fails. To handle arithmetic
     * without panics, use [Timestamp.checkedAdd]. Note that the failure
     * condition includes overflow and using a `Span` with non-zero units greater
     * than hours.
     */
    public override fun add(rhs: Span): Timestamp = this.checkedAddSpan(rhs).expect("adding span to timestamp failed")

    /**
     * Adds a span of time to a timestamp in place.
     *
     * This uses checked arithmetic and panics when it fails. To handle arithmetic
     * without panics, use [Timestamp.checkedAdd]. Note that the failure
     * condition includes overflow and using a `Span` with non-zero units greater
     * than hours.
     */
    public override fun addAssign(rhs: Span) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    /**
     * Subtracts a span of time from a timestamp.
     *
     * This uses checked arithmetic and panics when it fails. To handle arithmetic
     * without panics, use [Timestamp.checkedSub]. Note that the failure
     * condition includes overflow and using a `Span` with non-zero units greater
     * than hours.
     */
    public override fun sub(rhs: Span): Timestamp = this.checkedAddSpan(rhs.negate()).expect("subtracting span from timestamp failed")

    /**
     * Subtracts a span of time from a timestamp in place.
     *
     * This uses checked arithmetic and panics when it fails. To handle arithmetic
     * without panics, use [Timestamp.checkedSub]. Note that the failure
     * condition includes overflow and using a `Span` with non-zero units greater
     * than hours.
     */
    public override fun subAssign(rhs: Span) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    /**
     * Computes the span of time between two timestamps.
     *
     * This will return a negative span when the timestamp being subtracted is
     * greater.
     *
     * Since this uses the default configuration for calculating a span between
     * two timestamps (no rounding and largest units is seconds), this will never
     * panic or fail in any way.
     *
     * To configure the largest unit or enable rounding, use [Timestamp.since].
     */
    public override fun sub(rhs: Timestamp): Span = this.since(rhs).expect("since never fails when given Timestamp")

    /**
     * Adds a signed duration of time to a timestamp.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Timestamp.checkedAdd].
     */
    public override fun add(rhs: SignedDuration): Timestamp = this.checkedAddDuration(rhs).expect("adding signed duration to timestamp overflowed")

    /**
     * Adds a signed duration of time to a timestamp in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Timestamp.checkedAdd].
     */
    public override fun addAssign(rhs: SignedDuration) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    /**
     * Subtracts a signed duration of time from a timestamp.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Timestamp.checkedSub].
     */
    public override fun sub(rhs: SignedDuration): Timestamp {
        val rhs1 = (rhs.checkedNeg() ?: error("signed duration negation resulted in overflow"))
        return this.checkedAddDuration(rhs1).expect("subtracting signed duration from timestamp overflowed")
    }

    /**
     * Subtracts a signed duration of time from a timestamp in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Timestamp.checkedSub].
     */
    public override fun subAssign(rhs: SignedDuration) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    /**
     * Adds an unsigned duration of time to a timestamp.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Timestamp.checkedAdd].
     */
    public override fun add(rhs: UnsignedDuration): Timestamp = (this.checkedAdd(rhs) ?: error("adding unsigned duration to timestamp overflowed"))

    /**
     * Adds an unsigned duration of time to a timestamp in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Timestamp.checkedAdd].
     */
    public override fun addAssign(rhs: UnsignedDuration) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    /**
     * Subtracts an unsigned duration of time from a timestamp.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Timestamp.checkedSub].
     */
    public override fun sub(rhs: UnsignedDuration): Timestamp = (this.checkedSub(rhs) ?: error("subtracting unsigned duration from timestamp overflowed"))

    /**
     * Subtracts an unsigned duration of time from a timestamp in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Timestamp.checkedSub].
     */
    public override fun subAssign(rhs: UnsignedDuration) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    public open operator fun compareTo(other: Timestamp): Int = when (this.cmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; Ordering.Equal -> 0 }

    public override operator fun plus(rhs: Span): Timestamp = this.add(rhs)

    public override operator fun minus(rhs: Span): Timestamp = this.sub(rhs)

    public override operator fun minus(rhs: Timestamp): Span = this.sub(rhs)

    public override operator fun plus(rhs: SignedDuration): Timestamp = this.add(rhs)

    public override operator fun minus(rhs: SignedDuration): Timestamp = this.sub(rhs)

    public override operator fun plus(rhs: UnsignedDuration): Timestamp = this.add(rhs)

    public override operator fun minus(rhs: UnsignedDuration): Timestamp = this.sub(rhs)

    public companion object {
        /**
         * The minimum representable timestamp.
         *
         * The minimum is chosen such that it can be combined with
         * any legal [`Offset`](tz.Offset) and turned into a
         * [`civil.DateTime`](civil.DateTime).
         *
         * # Example
         *
         * ```kotlin
         * import jiff.Timestamp
         * import jiff.civil.date
         * import jiff.tz.Offset
         *
         * val dt = Offset.MIN.toDatetime(Timestamp.MIN)
         * check(dt == date(-9999, 1, 1).at(0, 0, 0, 0))
         * ```
         */
        public val MIN: Timestamp = Timestamp(second = Ri64.MIN_SELF, nanosecond = Ri32.N(0))

        /**
         * The maximum representable timestamp.
         *
         * The maximum is chosen such that it can be combined with
         * any legal [`Offset`](tz.Offset) and turned into a
         * [`civil.DateTime`](civil.DateTime).
         *
         * # Example
         *
         * ```kotlin
         * import jiff.Timestamp
         * import jiff.civil.date
         * import jiff.tz.Offset
         *
         * val dt = Offset.MAX.toDatetime(Timestamp.MAX)
         * check(dt == date(9999, 12, 31).at(23, 59, 59, 999999999))
         * ```
         */
        public val MAX: Timestamp = Timestamp(second = Ri64.MAX_SELF, nanosecond = Ri32.MAX_SELF)

        /**
         * The Unix epoch represented as a timestamp.
         *
         * The Unix epoch corresponds to the instant at `1970 - 01 - 01T00: 00: 00Z`.
         * As a timestamp, it corresponds to `0` nanoseconds.
         *
         * A timestamp is positive if and only if it is greater than the Unix
         * epoch. A timestamp is negative if and only if it is less than the Unix
         * epoch.
         */
        public val UNIX_EPOCH: Timestamp = Timestamp(second = Ri64.N(0), nanosecond = Ri32.N(0))

        /**
         * Creates a new instant in time represented as a timestamp.
         *
         * While a timestamp is logically a count of nanoseconds since the Unix
         * epoch, this constructor provides a convenience way of constructing
         * the timestamp from two components: seconds and fractional seconds
         * expressed as nanoseconds.
         *
         * The signs of `second` and `nanosecond` need not be the same.
         *
         * # Errors
         *
         * This returns an error if the given components would correspond to
         * an instant outside the supported range. Also, `nanosecond` is limited
         * to the range `- 999, 999, 999 ..= 999, 999, 999`.
         *
         * # Example
         *
         * This example shows the instant in time 123,456,789 seconds after the
         * Unix epoch:
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.Timestamp
         *
         * check(when (val tryResult = Timestamp.new(123456789, 0)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "1973-11-29T21:33:09Z")
         * return Result.Ok(Unit)
         * ```
         *
         * # Example: normalized sign
         *
         * This example shows how `second` and `nanosecond` are resolved when
         * their signs differ.
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.Timestamp
         *
         * val ts = when (val tryResult = Timestamp.new(2, -999999999)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(ts.asSecond() == 1)
         * check(ts.subsecNanosecond() == 1)
         * val ts1 = when (val tryResult = Timestamp.new(-2, 999999999)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(ts1.asSecond() == -1)
         * check(ts1.subsecNanosecond() == -1)
         * return Result.Ok(Unit)
         * ```
         *
         * # Example: limits
         *
         * The minimum timestamp has nanoseconds set to zero, while the maximum
         * timestamp has nanoseconds set to `999, 999, 999`:
         *
         * ```kotlin
         * import jiff.Timestamp
         *
         * check(Timestamp.MIN.subsecNanosecond() == 0)
         * check(Timestamp.MAX.subsecNanosecond() == 999999999)
         * ```
         *
         * As a consequence, nanoseconds cannot be negative when a timestamp has
         * minimal seconds:
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.Timestamp
         * import jiff.tz.Offset
         *
         * check(Timestamp.new(Timestamp.MIN.asSecond(), -1).isErr())
         * // But they can be positive!
         * val oneNsMore = when (val tryResult = Timestamp.new(Timestamp.MIN.asSecond(), 1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(oneNsMore.toString() == "-009999-01-02T01:59:59.000000001Z")
         * // Or, when combined with a minimal offset:
         * check(Offset.MIN.toDatetime(oneNsMore).toString() == "-009999-01-01T00:00:00.000000001")
         * return Result.Ok(Unit)
         * ```
         */
        public fun new(second: Long, nanosecond: Int): Result<Timestamp, Error> {
            return Timestamp.newRanged(when (val tryResult = Ri64.tryNew("second", second)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }, when (val tryResult = Ri32.tryNew("nanosecond", nanosecond)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, Error>(tryResult.errValue()) })
        }

        /**
         * Creates a new `Timestamp` value in a `const` context.
         *
         * # Panics
         *
         * This routine panics when [Timestamp.new] would return an error.
         * That is, when the given components would correspond to
         * an instant outside the supported range. Also, `nanosecond` is limited
         * to the range `- 999, 999, 999 ..= 999, 999, 999`.
         *
         * # Example
         *
         * This example shows the instant in time 123,456,789 seconds after the
         * Unix epoch:
         *
         * ```kotlin
         * import jiff.Timestamp
         *
         * check(Timestamp.constant(123456789, 0).toString() == "1973-11-29T21:33:09Z")
         * ```
         */
        public fun constant(second: Long, nanosecond: Int): Timestamp {
            var second1 = second
            var nanosecond1 = nanosecond
            if (second1 == Ri64.MIN_REPR && nanosecond1 < 0) {
                error("nanoseconds must be >=0 when seconds are minimal")
            }
            // We now normalize our seconds and nanoseconds such that they have
            // the same sign (or where one is zero). So for example, when given
            // `- 1s 1ns`, then we should turn that into `- 999, 999, 999ns`.
            //
            // But first, if we're already normalized, we're done!
            if (second1.signum().toByte() == nanosecond1.signum().toByte() || second1 == 0L || nanosecond1 == 0) {
                return Timestamp(second = Ri64.newUnchecked(second1), nanosecond = Ri32.newUnchecked(nanosecond1))
            }
            if (second1 < 0L && nanosecond1 > 0) {
                second1 += 1L
                nanosecond1 -= NANOS_PER_SECOND.value().toInt()
            } else if (second1 > 0L && nanosecond1 < 0) {
                second1 -= 1L
                nanosecond1 += NANOS_PER_SECOND.value().toInt()
            }
            return Timestamp(second = Ri64.newUnchecked(second1), nanosecond = Ri32.newUnchecked(nanosecond1))
        }

        /**
         * Creates a new instant in time from the number of seconds elapsed since
         * the Unix epoch.
         *
         * When `second` is negative, it corresponds to an instant in time before
         * the Unix epoch. A smaller number corresponds to an instant in time
         * further into the past.
         *
         * # Errors
         *
         * This returns an error if the given second corresponds to a timestamp
         * outside of the [Timestamp.Min] and [Timestamp.Max] boundaries.
         *
         * It is a semver guarantee that the only way for this to return an error
         * is if the given value is out of range. That is, when it is less than
         * `Timestamp.MIN` or greater than `Timestamp.MAX`.
         *
         * # Example
         *
         * This example shows the instants in time 1 second immediately after and
         * before the Unix epoch:
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.Timestamp
         *
         * check(when (val tryResult = Timestamp.fromSecond(1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "1970-01-01T00:00:01Z")
         * check(when (val tryResult = Timestamp.fromSecond(-1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "1969-12-31T23:59:59Z")
         * return Result.Ok(Unit)
         * ```
         *
         * # Example: saturating construction
         *
         * If you need a way to build a `Timestamp` value that saturates to
         * the minimum and maximum values supported by Jiff, then this is
         * guaranteed to work:
         *
         * ```kotlin
         * import jiff.Timestamp
         *
         * fun fromSecondSaturating(seconds: Long): Timestamp {
         *     return Timestamp.fromSecond(seconds).unwrapOrElse({
         *         if (seconds < 0L) {
         *             Timestamp.MIN
         *         } else {
         *             Timestamp.MAX
         *         }
         *     })
         * }
         * check(fromSecondSaturating(0L) == Timestamp.UNIX_EPOCH)
         * check(fromSecondSaturating(-999999999999999999L) == Timestamp.MIN)
         * check(fromSecondSaturating(999999999999999999L) == Timestamp.MAX)
         * ```
         */
        public fun fromSecond(second: Long): Result<Timestamp, Error> = Timestamp.new(second, 0)

        /**
         * Creates a new instant in time from the number of milliseconds elapsed
         * since the Unix epoch.
         *
         * When `millisecond` is negative, it corresponds to an instant in time
         * before the Unix epoch. A smaller number corresponds to an instant in
         * time further into the past.
         *
         * # Errors
         *
         * This returns an error if the given millisecond corresponds to a
         * timestamp outside of the [Timestamp.Min] and [Timestamp.Max]
         * boundaries.
         *
         * It is a semver guarantee that the only way for this to return an error
         * is if the given value is out of range. That is, when it is less than
         * `Timestamp.MIN` or greater than `Timestamp.MAX`.
         *
         * # Example
         *
         * This example shows the instants in time 1 millisecond immediately after
         * and before the Unix epoch:
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.Timestamp
         *
         * check(when (val tryResult = Timestamp.fromMillisecond(1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "1970-01-01T00:00:00.001Z")
         * check(when (val tryResult = Timestamp.fromMillisecond(-1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "1969-12-31T23:59:59.999Z")
         * return Result.Ok(Unit)
         * ```
         *
         * # Example: saturating construction
         *
         * If you need a way to build a `Timestamp` value that saturates to
         * the minimum and maximum values supported by Jiff, then this is
         * guaranteed to work:
         *
         * ```kotlin
         * import jiff.Timestamp
         *
         * fun fromMillisecondSaturating(millis: Long): Timestamp {
         *     return Timestamp.fromMillisecond(millis).unwrapOrElse({
         *         if (millis < 0L) {
         *             Timestamp.MIN
         *         } else {
         *             Timestamp.MAX
         *         }
         *     })
         * }
         * check(fromMillisecondSaturating(0L) == Timestamp.UNIX_EPOCH)
         * check(fromMillisecondSaturating(-999999999999999999L) == Timestamp.MIN)
         * check(fromMillisecondSaturating(999999999999999999L) == Timestamp.MAX)
         * ```
         */
        public fun fromMillisecond(millisecond: Long): Result<Timestamp, Error> {
            val millisecond1 = when (val tryResult = Ri64.tryNew128("millisecond timestamp", millisecond)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
            return Result.Ok<Timestamp, Error>(Timestamp.fromMillisecondRanged(millisecond1))
        }

        /**
         * Creates a new instant in time from the number of microseconds elapsed
         * since the Unix epoch.
         *
         * When `microsecond` is negative, it corresponds to an instant in time
         * before the Unix epoch. A smaller number corresponds to an instant in
         * time further into the past.
         *
         * # Errors
         *
         * This returns an error if the given microsecond corresponds to a
         * timestamp outside of the [Timestamp.Min] and [Timestamp.Max]
         * boundaries.
         *
         * It is a semver guarantee that the only way for this to return an error
         * is if the given value is out of range. That is, when it is less than
         * `Timestamp.MIN` or greater than `Timestamp.MAX`.
         *
         * # Example
         *
         * This example shows the instants in time 1 microsecond immediately after
         * and before the Unix epoch:
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.Timestamp
         *
         * check(when (val tryResult = Timestamp.fromMicrosecond(1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "1970-01-01T00:00:00.000001Z")
         * check(when (val tryResult = Timestamp.fromMicrosecond(-1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "1969-12-31T23:59:59.999999Z")
         * return Result.Ok(Unit)
         * ```
         *
         * # Example: saturating construction
         *
         * If you need a way to build a `Timestamp` value that saturates to
         * the minimum and maximum values supported by Jiff, then this is
         * guaranteed to work:
         *
         * ```kotlin
         * import jiff.Timestamp
         *
         * fun fromMicrosecondSaturating(micros: Long): Timestamp {
         *     return Timestamp.fromMicrosecond(micros).unwrapOrElse({
         *         if (micros < 0L) {
         *             Timestamp.MIN
         *         } else {
         *             Timestamp.MAX
         *         }
         *     })
         * }
         * check(fromMicrosecondSaturating(0L) == Timestamp.UNIX_EPOCH)
         * check(fromMicrosecondSaturating(-999999999999999999L) == Timestamp.MIN)
         * check(fromMicrosecondSaturating(999999999999999999L) == Timestamp.MAX)
         * ```
         */
        public fun fromMicrosecond(microsecond: Long): Result<Timestamp, Error> {
            val microsecond1 = when (val tryResult = Ri64.tryNew128("microsecond timestamp", microsecond)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
            return Result.Ok<Timestamp, Error>(Timestamp.fromMicrosecondRanged(microsecond1))
        }

        /**
         * Creates a new instant in time from the number of nanoseconds elapsed
         * since the Unix epoch.
         *
         * When `nanosecond` is negative, it corresponds to an instant in time
         * before the Unix epoch. A smaller number corresponds to an instant in
         * time further into the past.
         *
         * # Errors
         *
         * This returns an error if the given nanosecond corresponds to a
         * timestamp outside of the [Timestamp.Min] and [Timestamp.Max]
         * boundaries.
         *
         * It is a semver guarantee that the only way for this to return an error
         * is if the given value is out of range. That is, when it is less than
         * `Timestamp.MIN` or greater than `Timestamp.MAX`.
         *
         * # Example
         *
         * This example shows the instants in time 1 nanosecond immediately after
         * and before the Unix epoch:
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.Timestamp
         *
         * check(when (val tryResult = Timestamp.fromNanosecond(1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "1970-01-01T00:00:00.000000001Z")
         * check(when (val tryResult = Timestamp.fromNanosecond(-1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "1969-12-31T23:59:59.999999999Z")
         * return Result.Ok(Unit)
         * ```
         *
         * # Example: saturating construction
         *
         * If you need a way to build a `Timestamp` value that saturates to
         * the minimum and maximum values supported by Jiff, then this is
         * guaranteed to work:
         *
         * ```kotlin
         * import jiff.Timestamp
         *
         * fun fromNanosecondSaturating(nanos: I128): Timestamp {
         *     return Timestamp.fromNanosecond(nanos).unwrapOrElse({
         *         if (nanos < I128(0x0L, 0x0uL)) {
         *             Timestamp.MIN
         *         } else {
         *             Timestamp.MAX
         *         }
         *     })
         * }
         * check(fromNanosecondSaturating(I128(0x0L, 0x0uL)) == Timestamp.UNIX_EPOCH)
         * check(fromNanosecondSaturating(-I128(0x1ed09bead87c0L, 0x378d8e63ffffffffuL)) == Timestamp.MIN)
         * check(fromNanosecondSaturating(I128(0x1ed09bead87c0L, 0x378d8e63ffffffffuL)) == Timestamp.MAX)
         * ```
         */
        public fun fromNanosecond(nanosecond: I128): Result<Timestamp, Error> {
            val nanosecond1 = when (val tryResult = Ri128.tryNew128("nanosecond timestamp", nanosecond)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
            return Result.Ok<Timestamp, Error>(Timestamp.fromNanosecondRanged(nanosecond1))
        }

        /**
         * Creates a new timestamp from a `Duration` with the given sign since the
         * Unix epoch.
         *
         * Positive durations result in a timestamp after the Unix epoch. Negative
         * durations result in a timestamp before the Unix epoch.
         *
         * # Errors
         *
         * This returns an error if the given duration corresponds to a timestamp
         * outside of the [Timestamp.Min] and [Timestamp.Max] boundaries.
         *
         * It is a semver guarantee that the only way for this to return an error
         * is if the given value is out of range. That is, when it is less than
         * `Timestamp.MIN` or greater than `Timestamp.MAX`.
         *
         * # Example
         *
         * How one might construct a `Timestamp` from a `SystemTime`:
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import io.github.kotlinmania.rustlang.std.time.SystemTime
         * import jiff.SignedDuration
         * import jiff.Timestamp
         *
         * val unixEpoch = SystemTime.UNIX_EPOCH
         * val now = SystemTime.now()
         * val duration = when (val tryResult = SignedDuration.systemUntil(unixEpoch, now)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * val ts = when (val tryResult = Timestamp.fromDuration(duration)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(ts > Timestamp.UNIX_EPOCH)
         * return Result.Ok(Unit)
         * ```
         *
         * Of course, one should just use [Timestamp.tryFrom] for this
         * instead. Indeed, the above example is copied almost exactly from the
         * `TryFrom` implementation.
         *
         * # Example: out of bounds
         *
         * This example shows how some of the boundary conditions are dealt with.
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.SignedDuration
         * import jiff.Timestamp
         *
         * // OK, we get the minimum timestamp supported by Jiff:
         * val duration = SignedDuration.new(-377705023201, 0)
         * val ts = when (val tryResult = Timestamp.fromDuration(duration)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(ts == Timestamp.MIN)
         * // We use the minimum number of seconds, but even subtracting
         * // one more nanosecond after it will result in an error.
         * val duration1 = SignedDuration.new(-377705023201, -1)
         * check(Timestamp.fromDuration(duration1).unwrapErr().toString() == "parameter seconds and nanoseconds' with value -1 is not in the required range of 0..=1000000000")
         * return Result.Ok(Unit)
         * ```
         *
         * # Example: saturating construction
         *
         * If you need a way to build a `Timestamp` value that saturates to
         * the minimum and maximum values supported by Jiff, then this is
         * guaranteed to work:
         *
         * ```kotlin
         * import jiff.SignedDuration
         * import jiff.Timestamp
         *
         * fun fromDurationSaturating(dur: SignedDuration): Timestamp {
         *     return Timestamp.fromDuration(dur).unwrapOrElse({
         *         if (dur.isNegative()) {
         *             Timestamp.MIN
         *         } else {
         *             Timestamp.MAX
         *         }
         *     })
         * }
         * check(fromDurationSaturating(SignedDuration.ZERO) == Timestamp.UNIX_EPOCH)
         * check(fromDurationSaturating(SignedDuration.fromSecs(-999999999999)) == Timestamp.MIN)
         * check(fromDurationSaturating(SignedDuration.fromSecs(999999999999)) == Timestamp.MAX)
         * ```
         */
        public fun fromDuration(duration: SignedDuration): Result<Timestamp, Error> {
            // As an optimization, we don't need to go through `Timestamp.new`
            // (or `Timestamp.newRanged`) here. That's because a `SignedDuration`
            // already guarantees that its seconds and nanoseconds are "coherent."
            // That is, we know we can't have a negative second with a positive
            // nanosecond (or vice versa).
            val second = when (val tryResult = Ri64.tryNew("second", duration.asSecs())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
            val nanosecond = when (val tryResult = Ri32.tryNew("nanosecond", duration.subsecNanos())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
            // ... but we do have to check that the *combination* of seconds and
            // nanoseconds aren't out of bounds, which is possible even when both
            // are, on their own, legal values.
            if (second == Ri64.MIN_REPR && nanosecond < 0) {
                return err(Error.range("seconds and nanoseconds", nanosecond, 0, 1000000000))
            }
            return Result.Ok<Timestamp, Error>(Timestamp(second = second, nanosecond = nanosecond))
        }

        /**
         * Parses a timestamp (expressed as broken down time) in `input` matching
         * the given `format`.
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
         * construct a timestamp. For example, if an offset wasn't parsed. (The
         * offset is needed to turn the civil time parsed into a precise instant
         * in time.)
         *
         * # Example
         *
         * This example shows how to parse a datetime string into a timestamp:
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.Timestamp
         *
         * val ts = when (val tryResult = Timestamp.strptime("%F %H:%M %:z", "2024-07-14 21:14 -04:00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(ts.toString() == "2024-07-15T01:14:00Z")
         * return Result.Ok(Unit)
         * ```
         */
        public fun strptime(format: AsRef<List<UByte>>, input: AsRef<List<UByte>>): Result<Timestamp, Error> = parse(format, input).andThen({ tm -> tm.toTimestamp() })

        public fun newRanged(second: RInto<UnixSeconds>, nanosecond: RInto<FractionalNanosecond>): Result<Timestamp, Error> {
            val (second1, nanosecond1) = Pair(second.rinto(), nanosecond.rinto())
            if (second1 == Ri64.MIN_REPR && nanosecond1 < 0) {
                return err(Error.range("seconds and nanoseconds", nanosecond1, 0, 1000000000))
            }
            // We now normalize our seconds and nanoseconds such that they have
            // the same sign (or where one is zero). So for example, when given
            // `- 1s 1ns`, then we should turn that into `- 999, 999, 999ns`.
            //
            // But first, if we're already normalized, we're done!
            if (second1.signum() == nanosecond1.signum() || second1 == 0 || nanosecond1 == 0) {
                return Result.Ok<Timestamp, Error>(Timestamp(second = second1, nanosecond = nanosecond1))
            }
            val second2 = second1.withoutBounds()
            val nanosecond2 = nanosecond1.withoutBounds()
            val (deltaSecond, deltaNanosecond) =
                NoUnits.varyMany(listOf(second2, nanosecond2), { param0 ->
                    if (second2 < 0 && nanosecond2 > 0) {
                        listOf(c(1L), (-NANOS_PER_SECOND).rinto())
                    } else if (second2 > 0 && nanosecond2 < 0) {
                        listOf(c(-1L), NANOS_PER_SECOND.rinto())
                    } else {
                        listOf(c(0L), c(0L))
                    }
                })
            return Result.Ok<Timestamp, Error>(Timestamp(second = (second2 + deltaSecond).rinto(), nanosecond = (nanosecond2 + deltaNanosecond).rinto()))
        }

        public fun fromSecondRanged(second: UnixSeconds): Timestamp = Timestamp(second = second, nanosecond = Ri32.N(0))

        public fun fromMillisecondRanged(millisecond: UnixMilliseconds): Timestamp {
            val second = Ri64.rfrom(millisecond.divCeil(MILLIS_PER_SECOND))
            val nanosecond = Ri32.rfrom(millisecond.remCeil(MILLIS_PER_SECOND) * NANOS_PER_MILLI)
            return Timestamp(second = second, nanosecond = nanosecond)
        }

        public fun fromMicrosecondRanged(microsecond: UnixMicroseconds): Timestamp {
            val second = Ri64.rfrom(microsecond.divCeil(MICROS_PER_SECOND))
            val nanosecond = Ri32.rfrom(microsecond.remCeil(MICROS_PER_SECOND) * NANOS_PER_MICRO)
            return Timestamp(second = second, nanosecond = nanosecond)
        }

        public fun fromNanosecondRanged(nanosecond: UnixNanoseconds): Timestamp {
            val second = Ri64.rfrom(nanosecond.divCeil(NANOS_PER_SECOND))
            val nanosecond1 = nanosecond.remCeil(NANOS_PER_SECOND).rinto()
            return Timestamp(second = second, nanosecond = nanosecond1)
        }

        public fun fromItimestamp(its: Composite<ITimestamp>): Result<Timestamp, Error> {
            val (second, nanosecond) = uncomposite(its, c, c, second, c, nanosecond)
            return Result.Ok<Timestamp, Error>(Timestamp(second = when (val tryResult = second.tryToRint("unix-seconds")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }, nanosecond = nanosecond.toRint()))
        }

        public fun fromItimestampConst(its: ITimestamp): Timestamp = Timestamp(second = Ri64.newUnchecked(its.second), nanosecond = Ri32.newUnchecked(its.nanosecond))

        public fun default(): Timestamp = Timestamp.UNIX_EPOCH

        public fun fromStr(string: String): Result<Timestamp, Error> = DEFAULT_DATETIME_PARSER.parseTimestamp(string)

        public fun from(zdt: Zoned): Timestamp = zdt.timestamp()

        public fun fromZoned(zdt: Zoned): Timestamp = zdt.timestamp()
    }
}

/**
 * A type for formatting a [Timestamp] with a specific offset.
 *
 * This type is created by the [Timestamp.displayWithOffset] method.
 *
 * Like the [std.fmt.Display] trait implementation for `Timestamp`, this
 * always emits an RFC 3339 compliant string. Unlike `Timestamp`s `Display`
 * trait implementation, which always uses `Z` or "Zulu" time, this always
 * uses an offfset.
 *
 * # Forrmatting options supported
 *
 * * [std.fmt.Formatter.precision] can be set to control the precision
 * of the fractional second component.
 *
 * # Example
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Timestamp
 * import jiff.tz
 * import jiff.tz.Offset
 * import jiff.tz.offset
 *
 * val offset = offset(-5)
 * val ts = when (val tryResult = Timestamp.new(1123456789, 123000000)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(RustAllocString.from("${ts.displayWithOffset(offset)}") == "2005-08-07T18:19:49.123000-05:00")
 * // Precision values greater than 9 are clamped to 9.
 * check(RustAllocString.from("${ts.displayWithOffset(offset)}") == "2005-08-07T18:19:49.123000000-05:00")
 * // A precision of 0 implies the entire fractional
 * // component is always truncated.
 * check(RustAllocString.from("${ts.displayWithOffset(Offset.UTC)}") == "2005-08-07T23:19:49+00:00")
 * return Result.Ok(Unit)
 * ```
 */
public open class TimestampDisplayWithOffset(
    public var timestamp: Timestamp,
    public var offset: Offset,
) {
    public open fun clone(): TimestampDisplayWithOffset = TimestampDisplayWithOffset(timestamp, offset)

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> {
        val precision = f.precision()?.let({ p -> UByte.tryFrom(p).unwrapOr(UByte.MAX_VALUE) })
        return DateTimePrinter.new().precision(precision).printTimestampWithOffset(this.timestamp, this.offset, StdFmtWrite(f)).mapErr({ io.github.kotlinmania.rustlang.core.fmt.Error() })
    }

    public companion object
}

/**
 * An iterator over periodic timestamps, created by [Timestamp.series].
 *
 * It is exhausted when the next value would exceed a [Span] or
 * [Timestamp] value.
 */
public open class TimestampSeries(
    public var ts: Timestamp,
    public var duration: SignedDuration?,
) : Iterable<Timestamp> {
    override fun iterator(): Iterator<Timestamp> = object : AbstractIterator<Timestamp>() {
        override fun computeNext() {
            when (val v = this@TimestampSeries.next()) {
                null -> done()
                else -> setNext(v)
            }
        }
    }

    public open fun clone(): TimestampSeries = TimestampSeries(ts, duration)

    public open fun next(): Timestamp? {
        val duration = (this.duration ?: return null)
        val thisRef = this.ts
        this.ts = (this.ts.checkedAddDuration(duration).ok() ?: return null)
        return thisRef
    }

    public companion object {
        public fun new(ts: Timestamp, period: Span): TimestampSeries {
            val duration = SignedDuration.tryFrom(period).ok()
            return TimestampSeries(ts = ts, duration = duration)
        }
    }
}

/**
 * Options for [Timestamp.checkedAdd] and [Timestamp.checkedSub].
 *
 * This type provides a way to ergonomically add one of a few different
 * duration types to a [Timestamp].
 *
 * The main way to construct values of this type is with its `From` trait
 * implementations:
 *
 * * `From<Span> for TimestampArithmetic` adds (or subtracts) the given span
 * to the receiver timestamp.
 * * `From<SignedDuration> for TimestampArithmetic` adds (or subtracts)
 * the given signed duration to the receiver timestamp.
 * * `From<std.time.Duration> for TimestampArithmetic` adds (or subtracts)
 * the given unsigned duration to the receiver timestamp.
 *
 * # Example
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.core.time.Duration
 * import jiff.SignedDuration
 * import jiff.Timestamp
 * import jiff.ToSpan
 *
 * val ts: Timestamp = when (val tryResult = "2024-02-28T00:00:00Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = ts.checkedAdd(48.hours())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = "2024-03-01T00:00:00Z".parse()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * check(when (val tryResult = ts.checkedAdd(SignedDuration.fromHours(48))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = "2024-03-01T00:00:00Z".parse()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * check(when (val tryResult = ts.checkedAdd(Duration.fromSecs(48 * 60 * 60))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = "2024-03-01T00:00:00Z".parse()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * return Result.Ok(Unit)
 * ```
 */
public open class TimestampArithmetic(
    public var duration: Duration,
) {
    public open fun clone(): TimestampArithmetic = TimestampArithmetic(duration)

    public open fun checkedAdd(ts: Timestamp): Result<Timestamp, Error> {
        return when (val matchVal = when (val tryResult = this.duration.toSigned()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }) {
            is SDuration.Span -> {
                val (span) = matchVal
                ts.checkedAddSpan(span)
            }
            is SDuration.Absolute -> {
                val (sdur) = matchVal
                ts.checkedAddDuration(sdur)
            }
        }
    }

    public open fun saturatingAdd(ts: Timestamp): Result<Timestamp, Error> {
        val signed = when (val tryResult = this.duration.toSigned()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Ok<Timestamp, Error>(Timestamp.MAX) }
        val result =
            when (signed) {
                is SDuration.Span -> {
                    val (span) = signed
                    when (val matchVal = span.smallestNonTimeNonZeroUnitError()) {
                        null -> {}
                        else -> {
                            val err = matchVal
                            return err(err)
                        }
                    }
                    ts.checkedAddSpan(span)
                }
                is SDuration.Absolute -> {
                    val (sdur) = signed
                    ts.checkedAddDuration(sdur)
                }
            }
        return Result.Ok<Timestamp, Error>(result.unwrapOrElse({
            if (this.isNegative()) {
                Timestamp.MIN
            } else {
                Timestamp.MAX
            }
        }))
    }

    public open fun checkedNeg(): Result<TimestampArithmetic, Error> {
        val duration = when (val tryResult = this.duration.checkedNeg()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<TimestampArithmetic, Error>(tryResult.errValue()) }
        return Result.Ok<TimestampArithmetic, Error>(TimestampArithmetic(duration = duration))
    }

    public open fun isNegative(): Boolean = this.duration.isNegative()

    public companion object {
        public fun from(span: Span): TimestampArithmetic {
            val duration = Duration.from(span)
            return TimestampArithmetic(duration = duration)
        }

        public fun from(sdur: SignedDuration): TimestampArithmetic {
            val duration = Duration.from(sdur)
            return TimestampArithmetic(duration = duration)
        }

        public fun from(udur: UnsignedDuration): TimestampArithmetic {
            val duration = Duration.from(udur)
            return TimestampArithmetic(duration = duration)
        }

        public fun fromSpan(span: Span): TimestampArithmetic = TimestampArithmetic.from(span)

        public fun fromSignedDuration(sdur: SignedDuration): TimestampArithmetic = TimestampArithmetic.from(sdur)

        public fun fromUnsignedDuration(udur: UnsignedDuration): TimestampArithmetic = TimestampArithmetic.from(udur)
    }
}

/**
 * Options for [Timestamp.since] and [Timestamp.until].
 *
 * This type provides a way to configure the calculation of
 * spans between two [Timestamp] values. In particular, both
 * `Timestamp.since` and `Timestamp.until` accept anything that implements
 * `Into<TimestampDifference>`. There are a few key trait implementations that
 * make this convenient:
 *
 * * `From<Timestamp> for TimestampDifference` will construct a
 * configuration consisting of just the timestamp. So for example,
 * `timestamp1.until(timestamp2)` will return the span from `timestamp1` to
 * `timestamp2`.
 * * `From<Zoned> for TimestampDifference` will construct a configuration
 * consisting of the timestamp from the given zoned datetime. So for example,
 * `timestamp.since(zoned)` returns the span from `zoned.toTimestamp()` to
 * `timestamp`.
 * * `From<(Unit, Timestamp)>` is a convenient way to specify the largest
 * units that should be present on the span returned. By default, the largest
 * units are seconds. Using this trait implementation is equivalent to
 * `TimestampDifference.new(timestamp).largest(unit)`.
 * * `From<(Unit, Zoned)>` is like the one above, but with the time from
 * the given zoned datetime.
 *
 * One can also provide a `TimestampDifference` value directly. Doing so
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
 * This example shows how to round a span between two timestamps to the
 * nearest half-hour, with ties breaking away from zero.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.RoundMode
 * import jiff.Timestamp
 * import jiff.TimestampDifference
 * import jiff.ToSpan
 * import jiff.Unit
 *
 * val ts1 = when (val tryResult = "2024-03-15 08:14:00.123456789Z".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val ts2 = when (val tryResult = "2024-03-22 15:00Z".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val span = when (val tryResult = ts1.until(TimestampDifference.new(ts2).smallest(Unit.Minute).largest(Unit.Hour).mode(RoundMode.HalfExpand).increment(30))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(RustAllocString.from("$span") == "175h")
 * // One less minute, and because of the HalfExpand mode, the span would
 * // get rounded down.
 * val ts21 = when (val tryResult = "2024-03-22 14:59Z".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val span1 = when (val tryResult = ts1.until(TimestampDifference.new(ts21).smallest(Unit.Minute).largest(Unit.Hour).mode(RoundMode.HalfExpand).increment(30))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(span1 == 174.hours().minutes(30).fieldwise())
 * return Result.Ok(Unit)
 * ```
 */
public open class TimestampDifference(
    public var timestamp: Timestamp,
    public var round: SpanRound,
) {
    public open fun clone(): TimestampDifference = TimestampDifference(timestamp, round)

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
     * This shows how to round a span between two timestamps to units no less
     * than seconds.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.Timestamp
     * import jiff.TimestampDifference
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val ts1 = when (val tryResult = "2024-03-15 08:14:02.5001Z".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val ts2 = when (val tryResult = "2024-03-15T08:16:03.0001Z".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = ts1.until(TimestampDifference.new(ts2).smallest(Unit.Second).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span == 121.seconds().fieldwise())
     * // Because of the rounding mode, a small less-than-1-second increase in
     * // the first timestamp can change the result of rounding.
     * val ts11 = when (val tryResult = "2024-03-15 08:14:02.5002Z".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span1 = when (val tryResult = ts11.until(TimestampDifference.new(ts2).smallest(Unit.Second).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1 == 120.seconds().fieldwise())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun smallest(unit: Unit): TimestampDifference = this.let { structBase0 -> TimestampDifference(timestamp = structBase0.timestamp, round = this.round.smallest(unit)) }

    /**
     * Set the largest units allowed in the span returned.
     *
     * When a largest unit is not specified, computing a span between
     * timestamps behaves as if it were set to [Unit.Second]. Unless
     * [TimestampDifference.smallest] is bigger than `Unit.Second`, then
     * the largest unit is set to the smallest unit.
     *
     * # Errors
     *
     * The largest units, when set, must be at least as big as the smallest
     * units (which defaults to [Unit.Nanosecond]). If this is violated,
     * then computing a span with this configuration will result in an error.
     *
     * # Example
     *
     * This shows how to round a span between two timestamps to units no
     * bigger than seconds.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.TimestampDifference
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val ts1 = when (val tryResult = "2024-03-15 08:14Z".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val ts2 = when (val tryResult = "2030-11-22 08:30Z".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = ts1.until(TimestampDifference.new(ts2).largest(Unit.Second))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(RustAllocString.from("$span") == "211076160s")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun largest(unit: Unit): TimestampDifference = this.let { structBase1 -> TimestampDifference(timestamp = structBase1.timestamp, round = this.round.largest(unit)) }

    /**
     * Set the rounding mode.
     *
     * This defaults to [RoundMode.Trunc] since it's plausible that
     * rounding "up" in the context of computing the span between
     * two timestamps could be surprising in a number of cases. The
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
     * import jiff.Timestamp
     * import jiff.TimestampDifference
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val ts1 = when (val tryResult = "2024-03-15 08:10Z".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val ts2 = when (val tryResult = "2024-03-15 08:11Z".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = ts1.until(TimestampDifference.new(ts2).smallest(Unit.Hour).mode(RoundMode.Ceil))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Only one minute elapsed, but we asked to always round up!
     * check(span == 1.hour().fieldwise())
     * // Since `Ceil` always rounds toward positive infinity, the behavior
     * // flips for a negative span.
     * val span1 = when (val tryResult = ts1.since(TimestampDifference.new(ts2).smallest(Unit.Hour).mode(RoundMode.Ceil))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1 == 0.hour().fieldwise())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun mode(mode: RoundMode): TimestampDifference = this.let { structBase2 -> TimestampDifference(timestamp = structBase2.timestamp, round = this.round.mode(mode)) }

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
     * This shows how to round the span between two timestamps to the nearest
     * 5 minute increment.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.Timestamp
     * import jiff.TimestampDifference
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val ts1 = when (val tryResult = "2024-03-15 08:19Z".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val ts2 = when (val tryResult = "2024-03-15 12:52Z".parse<Timestamp>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = ts1.until(TimestampDifference.new(ts2).smallest(Unit.Minute).increment(5).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span.toString() == "PT275M")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun increment(increment: Long): TimestampDifference = this.let { structBase3 -> TimestampDifference(timestamp = structBase3.timestamp, round = this.round.increment(increment)) }

    /**
     * Returns true if and only if this configuration could change the span
     * via rounding.
     */
    public open fun roundingMayChangeSpan(): Boolean = this.round.roundingMayChangeSpanIgnoreLargest()

    /**
     * Returns the span of time from `ts1` to the timestamp in this
     * configuration. The biggest units allowed are determined by the
     * `smallest` and `largest` settings, but defaults to `Unit.Second`.
     */
    public open fun untilWithLargestUnit(t1: Timestamp): Result<Span, Error> {
        val t2 = this.timestamp
        val largest = (this.round.getLargest() ?: this.round.getSmallest().max(Unit.Second))
        if (largest >= Unit.Day) {
            return err(err("unit {largest} is not supported when computing the difference between timestamps (must use units smaller than 'day')", largest = largest.singular()))
        }
        val nano1 = t1.asNanosecondRanged().withoutBounds()
        val nano2 = t2.asNanosecondRanged().withoutBounds()
        val diff = nano2 - nano1
        // This can fail when `largest` is nanoseconds since not all intervals
        // can be represented by a single i64 in units of nanoseconds.
        return Span.fromInvariantNanoseconds(largest, diff)
    }

    public companion object {
        /**
         * Create a new default configuration for computing the span between
         * the given timestamp and some other time (specified as the receiver in
         * [Timestamp.since] or [Timestamp.until]).
         */
        public fun new(timestamp: Timestamp): TimestampDifference {
            // We use truncation rounding by default since it seems that's
            // what is generally expected when computing the difference between
            // datetimes.
            //
            // See: https://github.com/tc39/proposal-temporal/issues/1122
            val round = SpanRound.new().mode(RoundMode.Trunc)
            return TimestampDifference(timestamp = timestamp, round = round)
        }

        public fun from(ts: Timestamp): TimestampDifference = TimestampDifference.new(ts)

        public fun from(zdt: Zoned): TimestampDifference = TimestampDifference.new(Timestamp.from(zdt))

        public fun fromZoned(zdt: Zoned): TimestampDifference = TimestampDifference.from(Timestamp.from(zdt))

        public fun from(tupleArg0: Pair<Unit, Timestamp>): TimestampDifference {
            val (largest, ts) = tupleArg0
            return TimestampDifference.from(ts).largest(largest)
        }

        public fun fromUnitZoned(tupleArg0: Pair<Unit, Zoned>): TimestampDifference {
            val (largest, zdt) = tupleArg0
            return TimestampDifference.from(Pair(largest, Timestamp.from(zdt)))
        }

        public fun fromUnitZonedUnitZoned(tupleArg0: Pair<Unit, Zoned>): TimestampDifference {
            val (largest, zdt) = tupleArg0
            return TimestampDifference.from(Pair(largest, Timestamp.from(zdt)))
        }
    }
}

/**
 * Options for [Timestamp.round].
 *
 * This type provides a way to configure the rounding of a timestamp. In
 * particular, `Timestamp.round` accepts anything that implements the
 * `Into<TimestampRound>` trait. There are some trait implementations that
 * therefore make calling `Timestamp.round` in some common cases more
 * ergonomic:
 *
 * * `From<Unit> for TimestampRound` will construct a rounding
 * configuration that rounds to the unit given. Specifically,
 * `TimestampRound.new().smallest(unit)`.
 * * `From<(Unit, Long)> for TimestampRound` is like the one above, but also
 * specifies the rounding increment for [TimestampRound.increment].
 *
 * Note that in the default configuration, no rounding occurs.
 *
 * # Example
 *
 * This example shows how to round a timestamp to the nearest second:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Timestamp
 * import jiff.Unit
 *
 * val ts: Timestamp = when (val tryResult = "2024-06-20 16:24:59.5Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = ts.round(Unit.Second)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-06-20T16:25:00Z")
 * return Result.Ok(Unit)
 * ```
 *
 * The above makes use of the fact that `Unit` implements
 * `Into<TimestampRound>`. If you want to change the rounding mode to, say,
 * truncation, then you'll need to construct a `TimestampRound` explicitly
 * since there are no convenience `Into` trait implementations for
 * [RoundMode].
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.RoundMode
 * import jiff.Timestamp
 * import jiff.TimestampRound
 * import jiff.Unit
 *
 * val ts: Timestamp = when (val tryResult = "2024-06-20 16:24:59.5Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = ts.round(TimestampRound.new().smallest(Unit.Second).mode(RoundMode.Trunc))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-06-20T16:24:59Z")
 * return Result.Ok(Unit)
 * ```
 */
public open class TimestampRound(
    internal var smallest: Unit,
    internal var mode: RoundMode,
    internal var increment: Long,
) {
    public open fun clone(): TimestampRound = TimestampRound(smallest, mode, increment)

    /**
     * Set the smallest units allowed in the timestamp returned after
     * rounding.
     *
     * Any units below the smallest configured unit will be used, along with
     * the rounding increment and rounding mode, to determine the value of the
     * smallest unit. For example, when rounding `2024 - 06 - 20T03: 25: 30Z` to the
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
     * import jiff.Timestamp
     * import jiff.TimestampRound
     * import jiff.Unit
     *
     * val ts: Timestamp = when (val tryResult = "2024-06-20T03:25:30Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = ts.round(TimestampRound.new().smallest(Unit.Minute))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-06-20T03:26:00Z")
     * // Or, utilize the `From<Unit> for TimestampRound` impl:
     * check(when (val tryResult = ts.round(Unit.Minute)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-06-20T03:26:00Z")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun smallest(unit: Unit): TimestampRound = this.let { structBase4 -> TimestampRound(smallest = unit, mode = structBase4.mode, increment = structBase4.increment) }

    /**
     * Set the rounding mode.
     *
     * This defaults to [RoundMode.HalfExpand], which rounds away from
     * zero. It matches the kind of rounding you might have been taught in
     * school.
     *
     * # Example
     *
     * This shows how to always round timestamps up towards positive infinity.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.Timestamp
     * import jiff.TimestampRound
     * import jiff.Unit
     *
     * val ts: Timestamp = when (val tryResult = "2024-06-20 03:25:01Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = ts.round(TimestampRound.new().smallest(Unit.Minute).mode(RoundMode.Ceil))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-06-20T03:26:00Z")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun mode(mode: RoundMode): TimestampRound = this.let { structBase5 -> TimestampRound(smallest = structBase5.smallest, mode = mode, increment = structBase5.increment) }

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
     * The rounding increment, when combined with the smallest unit (which
     * defaults to [Unit.Nanosecond]), must divide evenly into `86, 400`
     * seconds (one 24-hour civil day). For example, increments of both
     * 45 seconds and 15 minutes are allowed, but 7 seconds and 25 minutes are
     * both not allowed.
     *
     * # Example
     *
     * This example shows how to round a timestamp to the nearest 10 minute
     * increment.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.Timestamp
     * import jiff.TimestampRound
     * import jiff.Unit
     *
     * val ts: Timestamp = when (val tryResult = "2024-06-20 03:24:59Z".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = ts.round(Pair(Unit.Minute, 10))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-06-20T03:20:00Z")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun increment(increment: Long): TimestampRound = this.let { structBase6 -> TimestampRound(smallest = structBase6.smallest, mode = structBase6.mode, increment = increment) }

    /**
     * Does the actual rounding.
     */
    public open fun round(timestamp: Timestamp): Result<Timestamp, Error> {
        val increment = when (val tryResult = forTimestamp(this.smallest, this.increment)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
        val nanosecond = timestamp.asNanosecondRanged().withoutBounds()
        val rounded = this.mode.roundByUnitInNanoseconds(nanosecond, this.smallest, increment)
        val nanosecond1 = Ri128.rfrom(rounded)
        return Result.Ok<Timestamp, Error>(Timestamp.fromNanosecondRanged(nanosecond1))
    }

    public companion object {
        /**
         * Create a new default configuration for rounding a [Timestamp].
         */
        public fun new(): TimestampRound = TimestampRound(smallest = Unit.Nanosecond, mode = RoundMode.HalfExpand, increment = 1L)

        public fun default(): TimestampRound = TimestampRound.new()

        public fun from(unit: Unit): TimestampRound = TimestampRound.default().smallest(unit)

        public fun from(tupleArg0: Pair<Unit, Long>): TimestampRound {
            val (unit, increment) = tupleArg0
            return TimestampRound.from(unit).increment(increment)
        }
    }
}
