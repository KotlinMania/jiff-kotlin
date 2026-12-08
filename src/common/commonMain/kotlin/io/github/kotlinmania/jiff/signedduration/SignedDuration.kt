// port-lint: source signed_duration.rs
package io.github.kotlinmania.jiff.signedduration

import io.github.kotlinmania.jiff.civil.date.Date
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.civil.time.Time
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.fmt.StdFmtWrite
import io.github.kotlinmania.jiff.fmt.friendly.DEFAULT_SPAN_PRINTER
import io.github.kotlinmania.jiff.fmt.temporal.DEFAULT_SPAN_PARSER
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.util.libm.Float
import io.github.kotlinmania.jiff.util.libm.abs
import io.github.kotlinmania.jiff.util.libm.fract
import io.github.kotlinmania.jiff.util.libm.round
import io.github.kotlinmania.jiff.util.libm.signum
import io.github.kotlinmania.jiff.util.round.mode.RoundMode
import io.github.kotlinmania.jiff.util.t.NANOS_PER_SECOND
import io.github.kotlinmania.jiff.util.t.NoUnits
import io.github.kotlinmania.jiff.util.t.NoUnits128
import io.github.kotlinmania.jiff.util.t.sign
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.intrinsics.kmRoundf32
import io.github.kotlinmania.rustlang.core.intrinsics.kmRoundf64
import io.github.kotlinmania.rustlang.core.intrinsics.kmTruncf32
import io.github.kotlinmania.rustlang.core.intrinsics.kmTruncf64
import io.github.kotlinmania.rustlang.core.iter.traits.accum.Sum
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.num.checkedDiv
import io.github.kotlinmania.rustlang.core.num.checkedMul
import io.github.kotlinmania.rustlang.core.num.checkedNeg
import io.github.kotlinmania.rustlang.core.num.checkedSub
import io.github.kotlinmania.rustlang.core.num.f32.fract
import io.github.kotlinmania.rustlang.core.num.f64.fract
import io.github.kotlinmania.rustlang.core.ops.arith.Add
import io.github.kotlinmania.rustlang.core.ops.arith.AddAssign
import io.github.kotlinmania.rustlang.core.ops.arith.Div
import io.github.kotlinmania.rustlang.core.ops.arith.DivAssign
import io.github.kotlinmania.rustlang.core.ops.arith.Mul
import io.github.kotlinmania.rustlang.core.ops.arith.MulAssign
import io.github.kotlinmania.rustlang.core.ops.arith.Neg
import io.github.kotlinmania.rustlang.core.ops.arith.Sub
import io.github.kotlinmania.rustlang.core.ops.arith.SubAssign
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.time.Duration

/**
 * A signed duration of time represented as a 96-bit integer of nanoseconds.
 *
 * Each duration is made up of a 64-bit integer of whole seconds and a
 * 32-bit integer of fractional nanoseconds less than 1 whole second. Unlike
 * [std.time.Duration], this duration is signed. The sign applies
 * to the entire duration. That is, either _both_ the seconds and the
 * fractional nanoseconds are negative or _neither_ are. Stated differently,
 * it is guaranteed that the signs of [SignedDuration.asSecs] and
 * [SignedDuration.subsecNanos] are always the same, or one component is
 * zero. (For example, `- 1 seconds` and `0 nanoseconds`, or `0 seconds` and
 * `- 1 nanoseconds`.)
 *
 * # Parsing and printing
 *
 * Like the [`Span`](Span) type, the `SignedDuration` type
 * provides convenient trait implementations of [std.str.FromStr] and
 * [std.fmt.Display]:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.SignedDuration
 *
 * val duration: SignedDuration = when (val tryResult = "PT2h30m".parse(SignedDuration.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(duration.toString() == "PT2H30M")
 * // Or use the "friendly" format by invoking the alternate:
 * check(RustAllocString.from("$duration") == "2h 30m")
 * // Parsing automatically supports both the ISO 8601 and "friendly" formats:
 * val duration1: SignedDuration = when (val tryResult = "2h 30m".parse(SignedDuration.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(duration1 == SignedDuration.new(2 * 60 * 60 + 30 * 60, 0))
 * val duration2: SignedDuration = when (val tryResult = "2 hours, 30 minutes".parse(SignedDuration.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(duration2 == SignedDuration.new(2 * 60 * 60 + 30 * 60, 0))
 * return Result.Ok(Unit)
 * ```
 *
 * Unlike the `Span` type, though, only uniform units are supported. This
 * means that ISO 8601 durations with non-zero units of days or greater cannot
 * be parsed directly into a `SignedDuration`:
 *
 * ```kotlin
 * import jiff.SignedDuration
 *
 * check("P1d".parse<SignedDuration>().unwrapErr().toString() == "failed to parse ISO 8601 duration string into `SignedDuration`: parsing ISO 8601 duration into SignedDuration requires that the duration contain a time component and no components of days or greater")
 * ```
 *
 * To parse such durations, one should first parse them into a `Span` and
 * then convert them to a `SignedDuration` by providing a relative date:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.SignedDuration
 * import jiff.Span
 * import jiff.civil.date
 *
 * val span: Span = when (val tryResult = "P1d".parse(Span.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val relative = when (val tryResult = date(2024, 11, 3).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val duration = when (val tryResult = span.toDuration(relative)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * // This example also motivates *why* a relative date
 * // is required. Not all days are the same length!
 * check(duration.toString() == "PT25H")
 * return Result.Ok(Unit)
 * ```
 *
 * The format supported is a variation (nearly a subset) of the duration
 * format specified in [ISO 8601] _and_ a Jiff-specific "friendly" format.
 * Here are more examples:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.SignedDuration
 *
 * val durations = listOf(Pair("PT2H30M", SignedDuration.fromSecs(2 * 60 * 60 + 30 * 60)), Pair("PT2.5h", SignedDuration.fromSecs(2 * 60 * 60 + 30 * 60)), Pair("PT1m", SignedDuration.fromMins(1)), Pair("PT1.5m", SignedDuration.fromSecs(90)), Pair("PT0.0021s", SignedDuration.new(0, 2100000)), Pair("PT0s", SignedDuration.ZERO), Pair("PT0.000000001s", SignedDuration.fromNanos(1)), Pair("2h30m", SignedDuration.fromSecs(2 * 60 * 60 + 30 * 60)), Pair("2 hrs 30 mins", SignedDuration.fromSecs(2 * 60 * 60 + 30 * 60)), Pair("2 hours 30 minutes", SignedDuration.fromSecs(2 * 60 * 60 + 30 * 60)), Pair("2.5h", SignedDuration.fromSecs(2 * 60 * 60 + 30 * 60)), Pair("1m", SignedDuration.fromMins(1)), Pair("1.5m", SignedDuration.fromSecs(90)), Pair("0.0021s", SignedDuration.new(0, 2100000)), Pair("0s", SignedDuration.ZERO), Pair("0.000000001s", SignedDuration.fromNanos(1)))
 * for ((string, duration) in durations) {
 *     val parsed: SignedDuration = when (val tryResult = string.parse(SignedDuration.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 *     check(duration == parsed)
 * }
 * return Result.Ok(Unit)
 * ```
 *
 * For more details, see the [`fmt.temporal`](temporal) and
 * [`fmt.friendly`](friendly) modules.
 *
 * [ISO 8601]: https://www.iso.org/iso-8601-date-and-time-format.html
 *
 * # API design
 *
 * A `SignedDuration` is, as much as is possible, a replica of the
 * `std.time.Duration` API. While there are probably some quirks in the API
 * of `std.time.Duration` that could have been fixed here, it is probably
 * more important that it behave "exactly like a `std.time.Duration` but
 * with a sign." That is, this type mirrors the parallels between signed and
 * unsigned integer types.
 *
 * While the goal was to match the `std.time.Duration` API as much as
 * possible, there are some differences worth highlighting:
 *
 * * As stated, a `SignedDuration` has a sign. Therefore, it uses `Long` and
 * `Int` instead of `ULong` and `UInt` to represent its 96-bit integer.
 * * Because it's signed, the range of possible values is different. For
 * example, a `SignedDuration.MAX` has a whole number of seconds equivalent
 * to `Long.MAX`, which is less than `ULong.MAX`.
 * * There are some additional APIs that don't make sense on an unsigned
 * duration, like [SignedDuration.abs] and [SignedDuration.checkedNeg].
 * * A [SignedDuration.systemUntil] routine is provided as a replacement
 * for [std.time.SystemTime.durationSince], but with signed durations.
 * * Constructors and getters for units of hours and minutes are provided,
 * where as these routines are unstable in the standard library.
 * * Unlike the standard library, this type implements the `std.fmt.Display`
 * and `std.String.FromStr` traits via the ISO 8601 duration format, just
 * like the [`Span`](Span) type does. Also like `Span`, the ISO
 * 8601 duration format is used to implement the serde `Serialize` and
 * `Deserialize` traits when the `serde` crate feature is enabled.
 * * The `std.fmt.Debug` trait implementation is a bit different. If you
 * have a problem with it, please file an issue.
 * * At present, there is no `SignedDuration.absDiff` since there are some
 * API design questions. If you want it, please file an issue.
 *
 * # When should I use `SignedDuration` versus [`Span`](Span)?
 *
 * Jiff's primary duration type is `Span`. The key differences between it and
 * `SignedDuration` are:
 *
 * * A `Span` keeps track of each individual unit separately. That is, even
 * though `1 hour 60 minutes` and `2 hours` are equivalent durations
 * of time, representing each as a `Span` corresponds to two distinct values
 * in memory. And serializing them to the ISO 8601 duration format will also
 * preserve the units, for example, `PT1h60m` and `PT2h`.
 * * A `Span` supports non-uniform units like days, weeks, months and years.
 * Since not all days, weeks, months and years have the same length, they
 * cannot be represented by a `SignedDuration`. In some cases, it may be
 * appropriate, for example, to assume that all days are 24 hours long. But
 * since Jiff sometimes assumes all days are 24 hours (for civil time) and
 * sometimes doesn't (like for `Zoned` when respecting time zones), it would
 * be inappropriate to bake one of those assumptions into a `SignedDuration`.
 * * A `SignedDuration` is a much smaller type than a `Span`. Specifically,
 * it's a 96-bit integer. In contrast, a `Span` is much larger since it needs
 * to track each individual unit separately.
 *
 * Those differences in turn motivate some approximate reasoning for when to
 * use `Span` and when to use `SignedDuration`:
 *
 * * If you don't care about keeping track of individual units separately or
 * don't need the sophisticated rounding options available on a `Span`, it
 * might be simpler and faster to use a `SignedDuration`.
 * * If you specifically need performance on arithmetic operations involving
 * datetimes and durations, even if it's not as convenient or correct, then it
 * might make sense to use a `SignedDuration`.
 * * If you need to perform arithmetic using a `std.time.Duration` and
 * otherwise don't need the functionality of a `Span`, it might make sense
 * to first convert the `std.time.Duration` to a `SignedDuration`, and then
 * use one of the corresponding operations defined for `SignedDuration` on
 * the datetime types. (They all support it.)
 *
 * In general, a `Span` provides more functionality and is overall more
 * flexible. A `Span` can also deserialize all forms of ISO 8601 durations
 * (as long as they're within Jiff's limits), including durations with units
 * of years, months, weeks and days. A `SignedDuration`, by contrast, only
 * supports units up to and including hours.
 *
 * # Integration with datetime types
 *
 * All datetime types that support arithmetic using [`Span`](Span) also
 * support arithmetic using `SignedDuration` (and [std.time.Duration]).
 * For example, here's how to add an absolute duration to a [Timestamp]:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.SignedDuration
 * import jiff.Timestamp
 *
 * val ts1 = when (val tryResult = Timestamp.fromSecond(1123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(ts1.toString() == "2005-08-07T23:19:49Z")
 * val duration = SignedDuration.new(59, 999999999)
 * // Timestamp.checkedAdd is polymorphic! It can accept a
 * // span or a duration.
 * val ts2 = when (val tryResult = ts1.checkedAdd(duration)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(ts2.toString() == "2005-08-07T23:20:48.999999999Z")
 * return Result.Ok(Unit)
 * ```
 *
 * The same API pattern works with [Zoned], [DateTime], [Date] and
 * [Time].
 *
 * # Interaction with daylight saving time and time zone transitions
 *
 * A `SignedDuration` always corresponds to a specific number of nanoseconds.
 * Since a [Zoned] is always a precise instant in time, adding a `SignedDuration`
 * to a `Zoned` always behaves by adding the nanoseconds from the duration to
 * the timestamp inside of `Zoned`. Consider `2024 - 03 - 10` in `US / Eastern`.
 * At `02: 00: 00`, daylight saving time came into effect, switching the UTC
 * offset for the region from `- 05` to `- 04`. This has the effect of skipping
 * an hour on the clocks:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.SignedDuration
 * import jiff.Span
 * import jiff.civil.date
 *
 * val zdt = when (val tryResult = date(2024, 3, 10).at(1, 59, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = zdt.checkedAdd(SignedDuration.fromHours(1))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 3, 10).at(3, 59, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * // The same would apply if you used a `Span`:
 * check(when (val tryResult = zdt.checkedAdd(Span.new().hours(1))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 3, 10).at(3, 59, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * return Result.Ok(Unit)
 * ```
 *
 * Where time zones might have a more interesting effect is in the definition
 * of the "day" itself. If, for example, you encode the notion that a day is
 * always 24 hours into your arithmetic, you might get unexpected results.
 * For example, let's say you want to find the datetime precisely one week
 * after `2024 - 03 - 08T17: 00` in the `US / Eastern` time zone. You might be
 * tempted to just ask for the time that is `7 * 24` hours later:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.SignedDuration
 * import jiff.civil.date
 *
 * val zdt = when (val tryResult = date(2024, 3, 8).at(17, 0, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = zdt.checkedAdd(SignedDuration.fromHours(7 * 24))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 3, 15).at(18, 0, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * return Result.Ok(Unit)
 * ```
 *
 * Notice that you get `18: 00` and not `17: 00`! That's because, as shown
 * in the previous example, `2024 - 03 - 10` was only 23 hours long. That in turn
 * implies that the week starting from `2024 - 03 - 08` is only `7 * 24 - 1` hours
 * long. This can be tricky to get correct with absolute durations like
 * `SignedDuration`, but a `Span` will handle this for you automatically:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.ToSpan
 * import jiff.civil.date
 *
 * val zdt = when (val tryResult = date(2024, 3, 8).at(17, 0, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = zdt.checkedAdd(1.week())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 3, 15).at(17, 0, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * return Result.Ok(Unit)
 * ```
 *
 * A `Span` achieves this by keeping track of individual units. Unlike a
 * `SignedDuration`, it is not just a simple count of nanoseconds. It is a
 * "bag" of individual units, and the arithmetic operations defined on a
 * `Span` for `Zoned` know how to interpret "day" in a particular time zone
 * at a particular instant in time.
 *
 * With that said, the above does not mean that using a `SignedDuration` is
 * always wrong. For example, if you're dealing with units of hours or lower,
 * then all such units are uniform and so you'll always get the same results
 * as with a `Span`. And using a `SignedDuration` can sometimes be simpler
 * or faster.
 */
public open class SignedDuration(
    public var secs: Long,
    public var nanos: Int,
) : Neg<SignedDuration>, Add<SignedDuration, SignedDuration>, AddAssign<SignedDuration>, Sub<SignedDuration, SignedDuration>, SubAssign<SignedDuration>, Mul<Int, SignedDuration>, Sum, MulAssign<Int>, Div<Int, SignedDuration>, DivAssign<Int> {
    public open fun clone(): SignedDuration = SignedDuration(secs, nanos)

    /**
     * Returns true if this duration spans no time.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * check(SignedDuration.ZERO.isZero())
     * check(!SignedDuration.MIN.isZero())
     * check(!SignedDuration.MAX.isZero())
     * ```
     */
    public open fun isZero(): Boolean = this.secs == 0L && this.nanos == 0

    /**
     * Returns the number of whole seconds in this duration.
     *
     * The value returned is negative when the duration is negative.
     *
     * This does not include any fractional component corresponding to units
     * less than a second. To access those, use one of the `subsec` methods
     * such as [SignedDuration.subsecNanos].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(12, 999999999)
     * check(duration.asSecs() == 12)
     * val duration1 = SignedDuration.new(-12, -999999999)
     * check(duration1.asSecs() == -12)
     * ```
     */
    public open fun asSecs(): Long = this.secs

    /**
     * Returns the fractional part of this duration in whole milliseconds.
     *
     * The value returned is negative when the duration is negative. It is
     * guaranteed that the range of the value returned is in the inclusive
     * range `- 999 ..= 999`.
     *
     * To get the length of the total duration represented in milliseconds,
     * use [SignedDuration.asMillis].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(12, 123456789)
     * check(duration.subsecMillis() == 123)
     * val duration1 = SignedDuration.new(-12, -123456789)
     * check(duration1.subsecMillis() == -123)
     * ```
     */
    public open fun subsecMillis(): Int {
        // OK because NANOS_PER_MILLI!=(-1,0).
        return this.nanos / NANOS_PER_MILLI
    }

    /**
     * Returns the fractional part of this duration in whole microseconds.
     *
     * The value returned is negative when the duration is negative. It is
     * guaranteed that the range of the value returned is in the inclusive
     * range `- 999_999 ..= 999_999`.
     *
     * To get the length of the total duration represented in microseconds,
     * use [SignedDuration.asMicros].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(12, 123456789)
     * check(duration.subsecMicros() == 123456)
     * val duration1 = SignedDuration.new(-12, -123456789)
     * check(duration1.subsecMicros() == -123456)
     * ```
     */
    public open fun subsecMicros(): Int {
        // OK because NANOS_PER_MICRO!=(-1,0).
        return this.nanos / NANOS_PER_MICRO
    }

    /**
     * Returns the fractional part of this duration in whole nanoseconds.
     *
     * The value returned is negative when the duration is negative. It is
     * guaranteed that the range of the value returned is in the inclusive
     * range `- 999_999_999 ..= 999_999_999`.
     *
     * To get the length of the total duration represented in nanoseconds,
     * use [SignedDuration.asNanos].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(12, 123456789)
     * check(duration.subsecNanos() == 123456789)
     * val duration1 = SignedDuration.new(-12, -123456789)
     * check(duration1.subsecNanos() == -123456789)
     * ```
     */
    public open fun subsecNanos(): Int = this.nanos

    /**
     * Returns the total duration in units of whole milliseconds.
     *
     * The value returned is negative when the duration is negative.
     *
     * To get only the fractional component of this duration in units of
     * whole milliseconds, use [SignedDuration.subsecMillis].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(12, 123456789)
     * check(duration.asMillis() == 12123)
     * val duration1 = SignedDuration.new(-12, -123456789)
     * check(duration1.asMillis() == -12123)
     * ```
     */
    public open fun asMillis(): I128 {
        // OK because 1_000 times any i64 will never overflow i128.
        val millis = (I128.fromLong(this.secs)) * (I128.fromLong(MILLIS_PER_SEC))
        // OK because NANOS_PER_MILLI!=(-1,0).
        val subsecMillis = I128.fromInt((this.nanos / NANOS_PER_MILLI))
        // OK because subsecMillis maxes out at 999, and adding that to
        // i64.Max*1_000 will never overflow a i128.
        return millis + subsecMillis
    }

    /**
     * Returns the total duration in units of whole microseconds.
     *
     * The value returned is negative when the duration is negative.
     *
     * To get only the fractional component of this duration in units of
     * whole microseconds, use [SignedDuration.subsecMicros].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(12, 123456789)
     * check(duration.asMicros() == 12123456)
     * val duration1 = SignedDuration.new(-12, -123456789)
     * check(duration1.asMicros() == -12123456)
     * ```
     */
    public open fun asMicros(): I128 {
        // OK because 1_000_000 times any i64 will never overflow i128.
        val micros = (I128.fromLong(this.secs)) * (I128.fromLong(MICROS_PER_SEC))
        // OK because NANOS_PER_MICRO!=(-1,0).
        val subsecMicros = I128.fromInt((this.nanos / NANOS_PER_MICRO))
        // OK because subsecMicros maxes out at 999_999, and adding that to
        // i64.Max*1_000_000 will never overflow a i128.
        return micros + subsecMicros
    }

    /**
     * Returns the total duration in units of whole nanoseconds.
     *
     * The value returned is negative when the duration is negative.
     *
     * To get only the fractional component of this duration in units of
     * whole nanoseconds, use [SignedDuration.subsecNanos].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(12, 123456789)
     * check(duration.asNanos() == 12123456789)
     * val duration1 = SignedDuration.new(-12, -123456789)
     * check(duration1.asNanos() == -12123456789)
     * ```
     */
    public open fun asNanos(): I128 {
        // OK because 1_000_000_000 times any i64 will never overflow i128.
        val nanos = (I128.fromLong(this.secs)) * (I128.fromInt(NANOS_PER_SEC))
        // OK because subsecNanos maxes out at 999_999_999, and adding that to
        // i64.Max*1_000_000_000 will never overflow a i128.
        return nanos + (I128.fromInt(this.nanos))
    }

    // NOTE: We don't provide `absDiff` here because we can't represent the
    // difference between all possible durations. For example,
    // `absDiff(SignedDuration.MAX, SignedDuration.MIN)`. It therefore seems
    // like we should actually return a `std.time.Duration` here, but I'm
    // trying to be conservative when divering from std.

    /**
     * Add two signed durations together. If overflow occurs, then `None` is
     * returned.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration1 = SignedDuration.new(12, 500000000)
     * val duration2 = SignedDuration.new(0, 500000000)
     * check(duration1.checkedAdd(duration2) == SignedDuration.new(13, 0))
     * val duration11 = SignedDuration.MAX
     * val duration21 = SignedDuration.new(0, 1)
     * check(duration11.checkedAdd(duration21) == null)
     * ```
     */
    public open fun checkedAdd(rhs: SignedDuration): SignedDuration? {
        var secs = this.secs.checkedAdd(rhs.secs) ?: return null
        // OK because `- 999_999_999 <= nanos <= 999_999_999`, and so adding
        // them together will never overflow an i32.
        var nanos = this.nanos + rhs.nanos
        // The below is effectively SignedDuration.new, but with checked
        // arithmetic. My suspicion is that there is probably a better way
        // to do this. The main complexity here is that 1) `| nanos |` might
        // now exceed 1 second and 2) the signs of `secs` and `nanos` might
        // not be the same. The other difference from SignedDuration.new is
        // that we know that `- 1_999_999_998 <= nanos <= 1_999_999_998` since
        // `| SignedDuration.nanos |` is guaranteed to be less than 1 second. So
        // we can skip the div and modulus operations.
        // When |nanos| exceeds 1 second, we balance the excess up to seconds.
        if (nanos != 0) {
            if (nanos >= NANOS_PER_SEC) {
                nanos -= NANOS_PER_SEC
                secs = when (val matchVal = secs.checkedAdd(1L)) {
                    null -> { return null }
                    else -> {
                        val secs1 = matchVal
                        secs1
                    }
                }
            } else if (nanos <= -NANOS_PER_SEC) {
                nanos += NANOS_PER_SEC
                secs = when (val matchVal1 = secs.checkedSub(1L)) {
                    null -> { return null }
                    else -> {
                        val secs2 = matchVal1
                        secs2
                    }
                }
            }
            if (secs != 0L && nanos != 0 && secs.signum() != (nanos.signum().toLong())) {
                if (secs < 0L) {
                    check(nanos > 0)
                    // OK because secs<0.
                    secs += 1L
                    // OK because nanos>0.
                    nanos -= NANOS_PER_SEC
                } else {
                    check(secs > 0L)
                    check(nanos < 0)
                    // OK because secs>0.
                    secs -= 1L
                    // OK because nanos<0.
                    nanos += NANOS_PER_SEC
                }
            }
        }
        return SignedDuration.newUnchecked(secs, nanos)
    }

    /**
     * Add two signed durations together. If overflow occurs, then arithmetic
     * saturates.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration1 = SignedDuration.MAX
     * val duration2 = SignedDuration.new(0, 1)
     * check(duration1.saturatingAdd(duration2) == SignedDuration.MAX)
     * val duration11 = SignedDuration.MIN
     * val duration21 = SignedDuration.new(0, -1)
     * check(duration11.saturatingAdd(duration21) == SignedDuration.MIN)
     * ```
     */
    public open fun saturatingAdd(rhs: SignedDuration): SignedDuration {
        val sum = this.checkedAdd(rhs) ?: return if (rhs.isNegative()) {
    SignedDuration.MIN
} else {
    SignedDuration.MAX
}
        return sum
    }

    /**
     * Subtract one signed duration from another. If overflow occurs, then
     * `None` is returned.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration1 = SignedDuration.new(12, 500000000)
     * val duration2 = SignedDuration.new(0, 500000000)
     * check(duration1.checkedSub(duration2) == SignedDuration.new(12, 0))
     * val duration11 = SignedDuration.MIN
     * val duration21 = SignedDuration.new(0, 1)
     * check(duration11.checkedSub(duration21) == null)
     * ```
     */
    public open fun checkedSub(rhs: SignedDuration): SignedDuration? {
        val rhs1 = rhs.checkedNeg() ?: return null
        return this.checkedAdd(rhs1)
    }

    /**
     * Add two signed durations together. If overflow occurs, then arithmetic
     * saturates.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration1 = SignedDuration.MAX
     * val duration2 = SignedDuration.new(0, -1)
     * check(duration1.saturatingSub(duration2) == SignedDuration.MAX)
     * val duration11 = SignedDuration.MIN
     * val duration21 = SignedDuration.new(0, 1)
     * check(duration11.saturatingSub(duration21) == SignedDuration.MIN)
     * ```
     */
    public open fun saturatingSub(rhs: SignedDuration): SignedDuration {
        val diff = this.checkedSub(rhs) ?: return if (rhs.isPositive()) {
    SignedDuration.MIN
} else {
    SignedDuration.MAX
}
        return diff
    }

    /**
     * Multiply this signed duration by an integer. If the multiplication
     * overflows, then `None` is returned.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(12, 500000000)
     * check(duration.checkedMul(2) == SignedDuration.new(25, 0))
     * ```
     */
    public open fun checkedMul(rhs: Int): SignedDuration? {
        val rhs1 = rhs.toLong()
        // Multiplying any two i32 values never overflows an i64.
        val nanos = (this.nanos.toLong()) * rhs1
        // OK since NANOS_PER_SEC!=(-1,0).
        val addsecs = nanos / (NANOS_PER_SEC.toLong())
        // OK since NANOS_PER_SEC!=(-1,0).
        val nanos1 = (nanos % (NANOS_PER_SEC.toLong())).toInt()
        val secs = this.secs.checkedMul(rhs1) ?: return null
        val secs1 = secs.checkedAdd(addsecs) ?: return null
        return SignedDuration.newUnchecked(secs1, nanos1)
    }

    /**
     * Multiply this signed duration by an integer. If the multiplication
     * overflows, then the result saturates to either the minimum or maximum
     * duration depending on the sign of the product.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(Long.MAX_VALUE, 0)
     * check(duration.saturatingMul(2) == SignedDuration.MAX)
     * check(duration.saturatingMul(-2) == SignedDuration.MIN)
     * val duration1 = SignedDuration.new(Long.MIN_VALUE, 0)
     * check(duration1.saturatingMul(2) == SignedDuration.MIN)
     * check(duration1.saturatingMul(-2) == SignedDuration.MAX)
     * ```
     */
    public open fun saturatingMul(rhs: Int): SignedDuration {
        val product = this.checkedMul(rhs) ?: run {
            val sign = (this.signum().toLong()) * (rhs.toLong()).signum()
            return if (sign.isNegative()) {
                SignedDuration.MIN
            } else {
                SignedDuration.MAX
            }
        }
        return product
    }

    /**
     * Divide this duration by an integer. If the division overflows, then
     * `None` is returned.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(12, 500000000)
     * check(duration.checkedDiv(2) == SignedDuration.new(6, 250000000))
     * check(duration.checkedDiv(-2) == SignedDuration.new(-6, -250000000))
     * val duration1 = SignedDuration.new(-12, -500000000)
     * check(duration1.checkedDiv(2) == SignedDuration.new(-6, -250000000))
     * check(duration1.checkedDiv(-2) == SignedDuration.new(6, 250000000))
     * ```
     */
    public open fun checkedDiv(rhs: Int): SignedDuration? {
        if (rhs == 0 || (this.secs == Long.MIN_VALUE && rhs == -1)) {
            return null
        }
        // OK since rhs!=(-1,0).
        val secs = this.secs / (rhs.toLong())
        // OK since rhs!=(-1,0).
        val addsecs = this.secs % (rhs.toLong())
        // OK since rhs!=0 and self.nanos>i32.Min.
        var nanos = this.nanos / rhs
        // OK since rhs!=0 and self.nanos>i32.Min.
        val addnanos = this.nanos % rhs
        val leftoverNanos = (addsecs * (NANOS_PER_SEC.toLong())) + (addnanos.toLong())
        nanos += (leftoverNanos / (rhs.toLong())).toInt()
        check(nanos < NANOS_PER_SEC)
        return SignedDuration.newUnchecked(secs, nanos)
    }

    /**
     * Returns the number of seconds, with a possible fractional nanosecond
     * component, represented by this signed duration as a 64-bit float.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(12, 123456789)
     * check(duration.asSecsF64() == 12.123456789)
     * val duration1 = SignedDuration.new(-12, -123456789)
     * check(duration1.asSecsF64() == -12.123456789)
     * ```
     */
    public open fun asSecsF64(): Double = (this.secs.toDouble()) + ((this.nanos.toDouble()) / (NANOS_PER_SEC.toDouble()))

    /**
     * Returns the number of seconds, with a possible fractional nanosecond
     * component, represented by this signed duration as a 32-bit float.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(12, 123456789)
     * check(duration.asSecsF32() == 12.123456789)
     * val duration1 = SignedDuration.new(-12, -123456789)
     * check(duration1.asSecsF32() == -12.123456789)
     * ```
     */
    public open fun asSecsF32(): kotlin.Float = (this.secs.toFloat()) + ((this.nanos.toFloat()) / (NANOS_PER_SEC.toFloat()))

    /**
     * Returns the number of milliseconds, with a possible fractional
     * nanosecond component, represented by this signed duration as a 64-bit
     * float.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(12, 123456789)
     * check(duration.asMillisF64() == 12123.456789)
     * val duration1 = SignedDuration.new(-12, -123456789)
     * check(duration1.asMillisF64() == -12123.456789)
     * ```
     */
    public open fun asMillisF64(): Double = ((this.secs.toDouble()) * (MILLIS_PER_SEC.toDouble())) + ((this.nanos.toDouble()) / (NANOS_PER_MILLI.toDouble()))

    /**
     * Returns the number of milliseconds, with a possible fractional
     * nanosecond component, represented by this signed duration as a 32-bit
     * float.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(12, 123456789)
     * check(duration.asMillisF32() == 12123.456789)
     * val duration1 = SignedDuration.new(-12, -123456789)
     * check(duration1.asMillisF32() == -12123.456789)
     * ```
     */
    public open fun asMillisF32(): kotlin.Float = ((this.secs.toFloat()) * (MILLIS_PER_SEC.toFloat())) + ((this.nanos.toFloat()) / (NANOS_PER_MILLI.toFloat()))

    /**
     * Returns the result of multiplying this duration by the given 64-bit
     * float.
     *
     * # Panics
     *
     * This panics if the result is not finite or overflows a
     * `SignedDuration`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(12, 300000000)
     * check(duration.mulF64(2.0) == SignedDuration.new(24, 600000000))
     * check(duration.mulF64(-2.0) == SignedDuration.new(-24, -600000000))
     * ```
     */
    public open fun mulF64(rhs: Double): SignedDuration = SignedDuration.fromSecsF64(rhs * this.asSecsF64())

    /**
     * Returns the result of multiplying this duration by the given 32-bit
     * float.
     *
     * # Panics
     *
     * This panics if the result is not finite or overflows a
     * `SignedDuration`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(12, 300000000)
     * check(duration.mulF32(2.0) == SignedDuration.new(24, 600000384))
     * check(duration.mulF32(-2.0) == SignedDuration.new(-24, -600000384))
     * ```
     */
    public open fun mulF32(rhs: kotlin.Float): SignedDuration = SignedDuration.fromSecsF32(rhs * this.asSecsF32())

    /**
     * Returns the result of dividing this duration by the given 64-bit
     * float.
     *
     * # Panics
     *
     * This panics if the result is not finite or overflows a
     * `SignedDuration`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(12, 300000000)
     * check(duration.divF64(2.0) == SignedDuration.new(6, 150000000))
     * check(duration.divF64(-2.0) == SignedDuration.new(-6, -150000000))
     * ```
     */
    public open fun divF64(rhs: Double): SignedDuration = SignedDuration.fromSecsF64(this.asSecsF64() / rhs)

    /**
     * Returns the result of dividing this duration by the given 32-bit
     * float.
     *
     * # Panics
     *
     * This panics if the result is not finite or overflows a
     * `SignedDuration`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(12, 300000000)
     * check(duration.divF32(2.0) == SignedDuration.new(6, 150000096))
     * check(duration.divF32(-2.0) == SignedDuration.new(-6, -150000096))
     * ```
     */
    public open fun divF32(rhs: kotlin.Float): SignedDuration = SignedDuration.fromSecsF32(this.asSecsF32() / rhs)

    /**
     * Divides this signed duration by another signed duration and returns the
     * corresponding 64-bit float result.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration1 = SignedDuration.new(12, 600000000)
     * val duration2 = SignedDuration.new(6, 300000000)
     * check(duration1.divDurationF64(duration2) == 2.0)
     * val duration11 = SignedDuration.new(-12, -600000000)
     * val duration21 = SignedDuration.new(6, 300000000)
     * check(duration11.divDurationF64(duration21) == -2.0)
     * val duration12 = SignedDuration.new(-12, -600000000)
     * val duration22 = SignedDuration.new(-6, -300000000)
     * check(duration12.divDurationF64(duration22) == 2.0)
     * ```
     */
    public open fun divDurationF64(rhs: SignedDuration): Double {
        val lhsNanos = (this.secs.toDouble()) * (NANOS_PER_SEC.toDouble()) + (this.nanos.toDouble())
        val rhsNanos = (rhs.secs.toDouble()) * (NANOS_PER_SEC.toDouble()) + (rhs.nanos.toDouble())
        return lhsNanos / rhsNanos
    }

    /**
     * Divides this signed duration by another signed duration and returns the
     * corresponding 32-bit float result.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration1 = SignedDuration.new(12, 600000000)
     * val duration2 = SignedDuration.new(6, 300000000)
     * check(duration1.divDurationF32(duration2) == 2.0)
     * val duration11 = SignedDuration.new(-12, -600000000)
     * val duration21 = SignedDuration.new(6, 300000000)
     * check(duration11.divDurationF32(duration21) == -2.0)
     * val duration12 = SignedDuration.new(-12, -600000000)
     * val duration22 = SignedDuration.new(-6, -300000000)
     * check(duration12.divDurationF32(duration22) == 2.0)
     * ```
     */
    public open fun divDurationF32(rhs: SignedDuration): kotlin.Float {
        val lhsNanos = (this.secs.toFloat()) * (NANOS_PER_SEC.toFloat()) + (this.nanos.toFloat())
        val rhsNanos = (rhs.secs.toFloat()) * (NANOS_PER_SEC.toFloat()) + (rhs.nanos.toFloat())
        return lhsNanos / rhsNanos
    }

    /**
     * Additional APIs not found in the standard library.
     *
     * In most cases, these APIs exist as a result of the fact that this duration
     * is signed.
     */
    /**
     * Returns the number of whole hours in this duration.
     *
     * The value returned is negative when the duration is negative.
     *
     * This does not include any fractional component corresponding to units
     * less than an hour.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(86400, 999999999)
     * check(duration.asHours() == 24)
     * val duration1 = SignedDuration.new(-86400, -999999999)
     * check(duration1.asHours() == -24)
     * ```
     */
    public open fun asHours(): Long = this.asSecs() / (MINS_PER_HOUR * SECS_PER_MINUTE)

    /**
     * Returns the number of whole minutes in this duration.
     *
     * The value returned is negative when the duration is negative.
     *
     * This does not include any fractional component corresponding to units
     * less than a minute.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(3600, 999999999)
     * check(duration.asMins() == 60)
     * val duration1 = SignedDuration.new(-3600, -999999999)
     * check(duration1.asMins() == -60)
     * ```
     */
    public open fun asMins(): Long = this.asSecs() / SECS_PER_MINUTE

    /**
     * Returns the absolute value of this signed duration.
     *
     * If this duration isn't negative, then this returns the original
     * duration unchanged.
     *
     * # Panics
     *
     * This panics when the seconds component of this signed duration is
     * equal to `Long.MIN`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(1, -1999999999)
     * check(duration.abs() == SignedDuration.new(0, 999999999))
     * ```
     */
    public open fun abs(): SignedDuration = SignedDuration.newUnchecked(this.secs.abs(), this.nanos.abs())

    /**
     * Returns the absolute value of this signed duration as a
     * [std.time.Duration]. More specifically, this routine cannot
     * panic because the absolute value of `SignedDuration.MIN` is
     * representable in a `std.time.Duration`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.MIN
     * check(duration.unsignedAbs() == Duration.new(Long.MIN_VALUE.unsignedAbs(), 999999999))
     * ```
     */
    public open fun unsignedAbs(): Duration = Duration.new(this.secs.unsignedAbs().toLong(), this.nanos.unsignedAbs().toInt())

    /**
     * Returns this duration with its sign flipped.
     *
     * If this duration is zero, then this returns the duration unchanged.
     *
     * This returns none if the negation does not exist. This occurs in
     * precisely the cases when [SignedDuration.asSecs] is equal to
     * `Long.MIN`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(12, 123456789)
     * check(duration.checkedNeg() == SignedDuration.new(-12, -123456789))
     * val duration1 = SignedDuration.new(-12, -123456789)
     * check(duration1.checkedNeg() == SignedDuration.new(12, 123456789))
     * // Negating the minimum seconds isn't possible.
     * check(SignedDuration.MIN.checkedNeg() == null)
     * ```
     */
    public open fun checkedNeg(): SignedDuration? {
        val secs = this.secs.checkedNeg() ?: return null
        return SignedDuration.newUnchecked(secs, -this.nanos)
    }

    /**
     * Returns a number that represents the sign of this duration.
     *
     * * When [SignedDuration.isZero] is true, this returns `0`.
     * * When [SignedDuration.isPositive] is true, this returns `1`.
     * * When [SignedDuration.isNegative] is true, this returns `- 1`.
     *
     * The above cases are mutually exclusive.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * check(0 == SignedDuration.ZERO.signum())
     * ```
     */
    public open fun signum(): Byte =
        if (this.isZero()) {
            0
        } else if (this.isPositive()) {
            1
        } else {
            check(this.isNegative())
            -1
        }

    /**
     * Returns true when this duration is positive. That is, greater than
     * [SignedDuration.Zero].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(0, 1)
     * check(duration.isPositive())
     * ```
     */
    public open fun isPositive(): Boolean = this.secs.isPositive() || this.nanos.isPositive()

    /**
     * Returns true when this duration is negative. That is, less than
     * [SignedDuration.Zero].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     *
     * val duration = SignedDuration.new(0, -1)
     * check(duration.isNegative())
     * ```
     */
    public open fun isNegative(): Boolean = this.secs.isNegative() || this.nanos.isNegative()

    /**
     * Jiff specific APIs.
     */
    /**
     * Returns a new signed duration that is rounded according to the given
     * configuration.
     *
     * Rounding a duration has a number of parameters, all of which are
     * optional. When no parameters are given, then no rounding is done, and
     * the duration as given is returned. That is, it's a no-op.
     *
     * As is consistent with `SignedDuration` itself, rounding only supports
     * time units, i.e., units of hours or smaller. If a calendar `Unit` is
     * provided, then an error is returned. In order to round a duration with
     * calendar units, you must use [`Span.round`](Span.round) and
     * provide a relative datetime.
     *
     * The parameters are, in brief:
     *
     * * [SignedDurationRound.smallest] sets the smallest [Unit] that
     * is allowed to be non-zero in the duration returned. By default, it
     * is set to [Unit.Nanosecond], i.e., no rounding occurs. When the
     * smallest unit is set to something bigger than nanoseconds, then the
     * non-zero units in the duration smaller than the smallest unit are used
     * to determine how the duration should be rounded. For example, rounding
     * `1 hour 59 minutes` to the nearest hour using the default rounding mode
     * would produce `2 hours`.
     * * [SignedDurationRound.mode] determines how to handle the remainder
     * when rounding. The default is [RoundMode.HalfExpand], which
     * corresponds to how you were likely taught to round in school.
     * Alternative modes, like [RoundMode.Trunc], exist too. For example,
     * a truncating rounding of `1 hour 59 minutes` to the nearest hour would
     * produce `1 hour`.
     * * [SignedDurationRound.increment] sets the rounding granularity to
     * use for the configured smallest unit. For example, if the smallest unit
     * is minutes and the increment is 5, then the duration returned will
     * always have its minute units set to a multiple of `5`.
     *
     * # Errors
     *
     * In general, there are two main ways for rounding to fail: an improper
     * configuration like trying to round a duration to the nearest calendar
     * unit, or when overflow occurs. Overflow can occur when the duration
     * would exceed the minimum or maximum `SignedDuration` values. Typically,
     * this can only realistically happen if the duration before rounding is
     * already close to its minimum or maximum value.
     *
     * # Example: round to the nearest second
     *
     * This shows how to round a duration to the nearest second. This might
     * be useful when you want to chop off any sub-second component in a way
     * that depends on how close it is (or not) to the next second.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.SignedDuration
     * import jiff.Unit
     *
     * // rounds up
     * val dur = SignedDuration.new(4 * 60 * 60 + 50 * 60 + 32, 500000000)
     * check(when (val tryResult = dur.round(Unit.Second)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == SignedDuration.new(4 * 60 * 60 + 50 * 60 + 33, 0))
     * // rounds down
     * val dur1 = SignedDuration.new(4 * 60 * 60 + 50 * 60 + 32, 499999999)
     * check(when (val tryResult = dur1.round(Unit.Second)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == SignedDuration.new(4 * 60 * 60 + 50 * 60 + 32, 0))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: round to the nearest half minute
     *
     * One can use [SignedDurationRound.increment] to set the rounding
     * increment:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.SignedDuration
     * import jiff.SignedDurationRound
     * import jiff.Unit
     *
     * val options = SignedDurationRound.new().smallest(Unit.Second).increment(30)
     * // rounds up
     * val dur = SignedDuration.fromSecs(4 * 60 * 60 + 50 * 60 + 15)
     * check(when (val tryResult = dur.round(options)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == SignedDuration.fromSecs(4 * 60 * 60 + 50 * 60 + 30))
     * // rounds down
     * val dur1 = SignedDuration.fromSecs(4 * 60 * 60 + 50 * 60 + 14)
     * check(when (val tryResult = dur1.round(options)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == SignedDuration.fromSecs(4 * 60 * 60 + 50 * 60))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: overflow results in an error
     *
     * If rounding would result in a value that exceeds a `SignedDuration`s
     * minimum or maximum values, then an error occurs:
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.Unit
     *
     * check(SignedDuration.MAX.round(Unit.Hour).unwrapErr().toString() == "rounding `2562047788015215h 30m 7s 999ms 999µs 999ns` to nearest hour in increments of 1 resulted in 9223372036854777600 seconds, which does not fit into an i64 and thus overflows `SignedDuration`")
     * check(SignedDuration.MIN.round(Unit.Hour).unwrapErr().toString() == "rounding `2562047788015215h 30m 8s 999ms 999µs 999ns ago` to nearest hour in increments of 1 resulted in -9223372036854777600 seconds, which does not fit into an i64 and thus overflows `SignedDuration`")
     * ```
     *
     * # Example: rounding with a calendar unit results in an error
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.Unit
     *
     * check(SignedDuration.ZERO.round(Unit.Day).unwrapErr().toString() == "rounding `SignedDuration` failed because a calendar unit of days was provided (to round by calendar units, you must use a `Span`)")
     * ```
     */
    public open fun round(options: SignedDurationRound): Result<SignedDuration, Error> {
        val options1: SignedDurationRound = options
        return options1.round(this)
    }

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> =
        if (f.alternate()) {
            DEFAULT_SPAN_PRINTER.printDuration(this, StdFmtWrite(f)).mapErr({ io.github.kotlinmania.rustlang.core.fmt.Error() })
        } else {
            io.github.kotlinmania.jiff.fmt.temporal.DEFAULT_SPAN_PRINTER.printDuration(this, StdFmtWrite(f)).mapErr({ io.github.kotlinmania.rustlang.core.fmt.Error() })
        }

    public open fun fmtDebug(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = DEFAULT_SPAN_PRINTER.printDuration(this, StdFmtWrite(f)).mapErr({ io.github.kotlinmania.rustlang.core.fmt.Error() })

    public override fun neg(): SignedDuration = (this.checkedNeg() ?: error("overflow when negating signed duration"))

    public override fun add(rhs: SignedDuration): SignedDuration = (this.checkedAdd(rhs) ?: error("overflow when adding signed durations"))

    public override fun addAssign(rhs: SignedDuration) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    public override fun sub(rhs: SignedDuration): SignedDuration = (this.checkedSub(rhs) ?: error("overflow when subtracting signed durations"))

    public override fun subAssign(rhs: SignedDuration) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    public override fun mul(rhs: Int): SignedDuration = (this.checkedMul(rhs) ?: error("overflow when multiplying signed duration by scalar"))

    public override fun mulAssign(rhs: Int) {
        var selfMut = this
        selfMut = selfMut * rhs
    }

    public override operator fun div(rhs: Int): SignedDuration = (this.checkedDiv(rhs) ?: error("overflow when dividing signed duration by scalar"))

    public override fun divAssign(rhs: Int) {
        var selfMut = this
        selfMut = selfMut / rhs
    }

    public override operator fun plus(rhs: SignedDuration): SignedDuration = this.add(rhs)

    public override operator fun minus(rhs: SignedDuration): SignedDuration = this.sub(rhs)

    public companion object {
        public fun default(): SignedDuration = SignedDuration(0L, 0)

        /**
         * A duration of zero time.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.SignedDuration
         *
         * val duration = SignedDuration.ZERO
         * check(duration.isZero())
         * check(duration.asSecs() == 0)
         * check(duration.subsecNanos() == 0)
         * ```
         */
        public val ZERO: SignedDuration = SignedDuration(secs = 0L, nanos = 0)

        /**
         * The minimum possible duration. Or the "most negative" duration.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.SignedDuration
         *
         * val duration = SignedDuration.MIN
         * check(duration.asSecs() == Long.MIN_VALUE)
         * check(duration.subsecNanos() == -999999999)
         * ```
         */
        public val MIN: SignedDuration = SignedDuration(secs = Long.MIN_VALUE, nanos = -(NANOS_PER_SEC - 1))

        /**
         * The maximum possible duration.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.SignedDuration
         *
         * val duration = SignedDuration.MAX
         * check(duration.asSecs() == Long.MAX_VALUE)
         * check(duration.subsecNanos() == 999999999)
         * ```
         */
        public val MAX: SignedDuration = SignedDuration(secs = Long.MAX_VALUE, nanos = NANOS_PER_SEC - 1)

        /**
         * Creates a new `SignedDuration` from the given number of whole seconds
         * and additional nanoseconds.
         *
         * If the absolute value of the nanoseconds is greater than or equal to
         * 1 second, then the excess balances into the number of whole seconds.
         *
         * # Panics
         *
         * When the absolute value of the nanoseconds is greater than or equal
         * to 1 second and the excess that carries over to the number of whole
         * seconds overflows `Long`.
         *
         * This never panics when `nanos` is less than `1_000_000_000`.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.SignedDuration
         *
         * val duration = SignedDuration.new(12, 0)
         * check(duration.asSecs() == 12)
         * check(duration.subsecNanos() == 0)
         * val duration1 = SignedDuration.new(12, -1)
         * check(duration1.asSecs() == 11)
         * check(duration1.subsecNanos() == 999999999)
         * val duration2 = SignedDuration.new(12, 1000000000)
         * check(duration2.asSecs() == 13)
         * check(duration2.subsecNanos() == 0)
         * ```
         */
        public fun new(secs: Long, nanos: Int): SignedDuration {
            var secs1 = secs
            var nanos1 = nanos
            // When |nanos| exceeds 1 second, we balance the excess up to seconds.
            if (!(-NANOS_PER_SEC < nanos1 && nanos1 < NANOS_PER_SEC)) {
                // Never wraps or panics because NANOS_PER_SEC!=(0,-1).
                val addsecs = nanos1 / NANOS_PER_SEC
                secs1 = when (val matchVal = secs1.checkedAdd(addsecs.toLong())) {
                    null -> error("nanoseconds overflowed seconds in SignedDuration::new")
                    else -> {
                        val secs2 = matchVal
                        secs2
                    }
                }
                // Never wraps or panics because NANOS_PER_SEC!=(0,-1).
                nanos1 = nanos1 % NANOS_PER_SEC
            }
            // At this point, we're done if either unit is zero or if they have the
            // same sign.
            if (nanos1 == 0 || secs1 == 0L || secs1.signum() == (nanos1.signum().toLong())) {
                return SignedDuration.newUnchecked(secs1, nanos1)
            }
            // Otherwise, the only work we have to do is to balance negative nanos
            // into positive seconds, or positive nanos into negative seconds.
            if (secs1 < 0L) {
                check(nanos1 > 0)
                // Never wraps because adding +1 to a negative i64 never overflows.
                //
                // MSRV(1.79): Consider using `uncheckedAdd` here.
                secs1 += 1L
                // Never wraps because subtracting +1_000_000_000 from a positive
                // i32 never overflows.
                //
                // MSRV(1.79): Consider using `uncheckedSub` here.
                nanos1 -= NANOS_PER_SEC
            } else {
                check(secs1 > 0L)
                check(nanos1 < 0)
                // Never wraps because subtracting +1 from a positive i64 never
                // overflows.
                //
                // MSRV(1.79): Consider using `uncheckedAdd` here.
                secs1 -= 1L
                // Never wraps because adding +1_000_000_000 to a negative i32
                // never overflows.
                //
                // MSRV(1.79): Consider using `uncheckedAdd` here.
                nanos1 += NANOS_PER_SEC
            }
            return SignedDuration.newUnchecked(secs1, nanos1)
        }

        /**
         * Creates a new signed duration without handling nanosecond overflow.
         *
         * This might produce tighter code in some cases.
         *
         * # Panics
         *
         * When `| nanos |` is greater than or equal to 1 second.
         */
        public fun newWithoutNanoOverflow(secs: Long, nanos: Int): SignedDuration {
            check(nanos <= 999999999)
            check(nanos >= -999999999)
            return SignedDuration.newUnchecked(secs, nanos)
        }

        /**
         * Creates a new signed duration without handling nanosecond overflow.
         *
         * This might produce tighter code in some cases.
         *
         * In debug mode only, when `| nanos |` is greater than or equal to 1
         * second.
         *
         * This is not exported so that code outside this module can rely on
         * `| nanos |` being less than a second for purposes of memory safety.
         */
        public fun newUnchecked(secs: Long, nanos: Int): SignedDuration {
            check(nanos <= 999999999)
            check(nanos >= -999999999)
            return SignedDuration(secs = secs, nanos = nanos)
        }

        /**
         * Creates a new `SignedDuration` from the given number of whole seconds.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.SignedDuration
         *
         * val duration = SignedDuration.fromSecs(12)
         * check(duration.asSecs() == 12)
         * check(duration.subsecNanos() == 0)
         * ```
         */
        public fun fromSecs(secs: Long): SignedDuration = SignedDuration.newUnchecked(secs, 0)

        /**
         * Creates a new `SignedDuration` from the given number of whole
         * milliseconds.
         *
         * Note that since this accepts an `Long`, this method cannot be used
         * to construct the full range of possible signed duration values. In
         * particular, [SignedDuration.asMillis] returns an `Long`, and this
         * may be a value that would otherwise overflow an `Long`.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.SignedDuration
         *
         * val duration = SignedDuration.fromMillis(12456)
         * check(duration.asSecs() == 12)
         * check(duration.subsecNanos() == 456000000)
         * val duration1 = SignedDuration.fromMillis(-12456)
         * check(duration1.asSecs() == -12)
         * check(duration1.subsecNanos() == -456000000)
         * ```
         */
        public fun fromMillis(millis: Long): SignedDuration {
            // OK because MILLIS_PER_SEC!=(-1,0).
            val secs = millis / MILLIS_PER_SEC
            // OK because MILLIS_PER_SEC!=(-1,0) and because
            // millis % MILLIS_PER_SEC can be at most 999, and 999 * 1_000_000
            // never overflows i32.
            val nanos = (millis % MILLIS_PER_SEC).toInt() * NANOS_PER_MILLI
            return SignedDuration.newUnchecked(secs, nanos)
        }

        /**
         * Creates a new `SignedDuration` from the given number of whole
         * microseconds.
         *
         * Note that since this accepts an `Long`, this method cannot be used
         * to construct the full range of possible signed duration values. In
         * particular, [SignedDuration.asMicros] returns an `Long`, and this
         * may be a value that would otherwise overflow an `Long`.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.SignedDuration
         *
         * val duration = SignedDuration.fromMicros(12000456)
         * check(duration.asSecs() == 12)
         * check(duration.subsecNanos() == 456000)
         * val duration1 = SignedDuration.fromMicros(-12000456)
         * check(duration1.asSecs() == -12)
         * check(duration1.subsecNanos() == -456000)
         * ```
         */
        public fun fromMicros(micros: Long): SignedDuration {
            // OK because MICROS_PER_SEC!=(-1,0).
            val secs = micros / MICROS_PER_SEC
            // OK because MICROS_PER_SEC!=(-1,0) and because
            // millis % MICROS_PER_SEC can be at most 999, and 999 * 1_000_000
            // never overflows i32.
            val nanos = (micros % MICROS_PER_SEC).toInt() * NANOS_PER_MICRO
            return SignedDuration.newUnchecked(secs, nanos)
        }

        /**
         * Creates a new `SignedDuration` from the given number of whole
         * nanoseconds.
         *
         * Note that since this accepts an `Long`, this method cannot be used
         * to construct the full range of possible signed duration values. In
         * particular, [SignedDuration.asNanos] returns an `Long`, which may
         * be a value that would otherwise overflow an `Long`.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.SignedDuration
         *
         * val duration = SignedDuration.fromNanos(12000000456)
         * check(duration.asSecs() == 12)
         * check(duration.subsecNanos() == 456)
         * val duration1 = SignedDuration.fromNanos(-12000000456)
         * check(duration1.asSecs() == -12)
         * check(duration1.subsecNanos() == -456)
         * ```
         */
        public fun fromNanos(nanos: Long): SignedDuration {
            // OK because NANOS_PER_SEC!=(-1,0).
            val secs = nanos / (NANOS_PER_SEC.toLong())
            // OK because NANOS_PER_SEC!=(-1,0).
            val nanos1 = (nanos % (NANOS_PER_SEC.toLong())).toInt()
            return SignedDuration.newUnchecked(secs, nanos1)
        }

        /**
         * Creates a new `SignedDuration` from the given number of hours. Every
         * hour is exactly `3, 600` seconds.
         *
         * # Panics
         *
         * Panics if the number of hours, after being converted to nanoseconds,
         * overflows the minimum or maximum `SignedDuration` values.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.SignedDuration
         *
         * val duration = SignedDuration.fromHours(24)
         * check(duration.asSecs() == 86400)
         * check(duration.subsecNanos() == 0)
         * val duration1 = SignedDuration.fromHours(-24)
         * check(duration1.asSecs() == -86400)
         * check(duration1.subsecNanos() == 0)
         * ```
         */
        public fun fromHours(hours: Long): SignedDuration {
            // OK because (SECS_PER_MINUTE*MINS_PER_HOUR)!=(-1,0).
            val MIN_HOUR: Long = Long.MIN_VALUE / (SECS_PER_MINUTE * MINS_PER_HOUR)
            // OK because (SECS_PER_MINUTE*MINS_PER_HOUR)!=(-1,0).
            val MAX_HOUR: Long = Long.MAX_VALUE / (SECS_PER_MINUTE * MINS_PER_HOUR)
            // OK because (SECS_PER_MINUTE*MINS_PER_HOUR)!=(-1,0).
            if (hours < MIN_HOUR) {
                error("hours overflowed minimum number of SignedDuration seconds")
            }
            // OK because (SECS_PER_MINUTE*MINS_PER_HOUR)!=(-1,0).
            if (hours > MAX_HOUR) {
                error("hours overflowed maximum number of SignedDuration seconds")
            }
            return SignedDuration.fromSecs(hours * MINS_PER_HOUR * SECS_PER_MINUTE)
        }

        /**
         * Creates a new `SignedDuration` from the given number of minutes. Every
         * minute is exactly `60` seconds.
         *
         * # Panics
         *
         * Panics if the number of minutes, after being converted to nanoseconds,
         * overflows the minimum or maximum `SignedDuration` values.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.SignedDuration
         *
         * val duration = SignedDuration.fromMins(1440)
         * check(duration.asSecs() == 86400)
         * check(duration.subsecNanos() == 0)
         * val duration1 = SignedDuration.fromMins(-1440)
         * check(duration1.asSecs() == -86400)
         * check(duration1.subsecNanos() == 0)
         * ```
         */
        public fun fromMins(minutes: Long): SignedDuration {
            // OK because SECS_PER_MINUTE!=(-1,0).
            val MIN_MINUTE: Long = Long.MIN_VALUE / SECS_PER_MINUTE
            // OK because SECS_PER_MINUTE!=(-1,0).
            val MAX_MINUTE: Long = Long.MAX_VALUE / SECS_PER_MINUTE
            // OK because SECS_PER_MINUTE!=(-1,0).
            if (minutes < MIN_MINUTE) {
                error("minutes overflowed minimum number of SignedDuration seconds")
            }
            // OK because SECS_PER_MINUTE!=(-1,0).
            if (minutes > MAX_MINUTE) {
                error("minutes overflowed maximum number of SignedDuration seconds")
            }
            return SignedDuration.fromSecs(minutes * SECS_PER_MINUTE)
        }

        /**
         * Converts the given timestamp into a signed duration.
         *
         * This isn't exported because it's not clear that it makes semantic
         * sense, since it somewhat encodes the assumption that the "desired"
         * duration is relative to the Unix epoch. Which is... probably fine?
         * But I'm not sure.
         *
         * But the point of this is to make the conversion a little cheaper.
         * Namely, since a `Timestamp` internally uses same representation as a
         * `SignedDuration` with the same guarantees (except with smaller limits),
         * we can avoid a fair bit of case analysis done in `SignedDuration.new`.
         */
        public fun fromTimestamp(timestamp: Timestamp): SignedDuration = SignedDuration.newUnchecked(timestamp.asSecond(), timestamp.subsecNanosecond())

        /**
         * Returns a signed duration corresponding to the number of seconds
         * represented as a 64-bit float. The number given may have a fractional
         * nanosecond component.
         *
         * # Panics
         *
         * If the given float overflows the minimum or maximum signed duration
         * values, then this panics.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.SignedDuration
         *
         * val duration = SignedDuration.fromSecsF64(12.123456789)
         * check(duration.asSecs() == 12)
         * check(duration.subsecNanos() == 123456789)
         * val duration1 = SignedDuration.fromSecsF64(-12.123456789)
         * check(duration1.asSecs() == -12)
         * check(duration1.subsecNanos() == -123456789)
         * ```
         */
        public fun fromSecsF64(secs: Double): SignedDuration = SignedDuration.tryFromSecsF64(secs).expect("finite and in-bounds f64")

        /**
         * Returns a signed duration corresponding to the number of seconds
         * represented as a 32-bit float. The number given may have a fractional
         * nanosecond component.
         *
         * # Panics
         *
         * If the given float overflows the minimum or maximum signed duration
         * values, then this panics.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.SignedDuration
         *
         * val duration = SignedDuration.fromSecsF32(12.123456789)
         * check(duration.asSecs() == 12)
         * // loss of precision!
         * check(duration.subsecNanos() == 123456952)
         * val duration1 = SignedDuration.fromSecsF32(-12.123456789)
         * check(duration1.asSecs() == -12)
         * // loss of precision!
         * check(duration1.subsecNanos() == -123456952)
         * ```
         */
        public fun fromSecsF32(secs: kotlin.Float): SignedDuration = SignedDuration.tryFromSecsF32(secs).expect("finite and in-bounds f32")

        /**
         * Returns a signed duration corresponding to the number of seconds
         * represented as a 64-bit float. The number given may have a fractional
         * nanosecond component.
         *
         * If the given float overflows the minimum or maximum signed duration
         * values, then an error is returned.
         *
         * # Example
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.SignedDuration
         *
         * val duration = when (val tryResult = SignedDuration.tryFromSecsF64(12.123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(duration.asSecs() == 12)
         * check(duration.subsecNanos() == 123456789)
         * val duration1 = when (val tryResult = SignedDuration.tryFromSecsF64(-12.123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(duration1.asSecs() == -12)
         * check(duration1.subsecNanos() == -123456789)
         * check(SignedDuration.tryFromSecsF64(Double.NaN).isErr())
         * check(SignedDuration.tryFromSecsF64(Double.POSITIVE_INFINITY).isErr())
         * check(SignedDuration.tryFromSecsF64(Double.NEGATIVE_INFINITY).isErr())
         * check(SignedDuration.tryFromSecsF64((-Double.MAX_VALUE)).isErr())
         * check(SignedDuration.tryFromSecsF64(Double.MAX_VALUE).isErr())
         * return Result.Ok(Unit)
         * ```
         */
        public fun tryFromSecsF64(secs: Double): Result<SignedDuration, Error> {
            if (!secs.isFinite()) {
                return err(err("could not convert non-finite seconds {secs} to signed duration"))
            }
            if (secs < (Long.MIN_VALUE.toDouble())) {
                return err(err("floating point seconds {secs} overflows signed duration minimum value of {:?}", SignedDuration.MIN))
            }
            if (secs > (Long.MAX_VALUE.toDouble())) {
                return err(err("floating point seconds {secs} overflows signed duration maximum value of {:?}", SignedDuration.MAX))
            }
            val nanos = kmRoundf64((fract(secs) * (NANOS_PER_SEC.toDouble()))).toInt()
            val secs1 = kmTruncf64(secs).toLong()
            return Result.Ok<SignedDuration, Error>(SignedDuration.newUnchecked(secs1, nanos))
        }

        /**
         * Returns a signed duration corresponding to the number of seconds
         * represented as a 32-bit float. The number given may have a fractional
         * nanosecond component.
         *
         * If the given float overflows the minimum or maximum signed duration
         * values, then an error is returned.
         *
         * # Example
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.SignedDuration
         *
         * val duration = when (val tryResult = SignedDuration.tryFromSecsF32(12.123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(duration.asSecs() == 12)
         * // loss of precision!
         * check(duration.subsecNanos() == 123456952)
         * val duration1 = when (val tryResult = SignedDuration.tryFromSecsF32(-12.123456789)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(duration1.asSecs() == -12)
         * // loss of precision!
         * check(duration1.subsecNanos() == -123456952)
         * check(SignedDuration.tryFromSecsF32(Float.NaN).isErr())
         * check(SignedDuration.tryFromSecsF32(Float.POSITIVE_INFINITY).isErr())
         * check(SignedDuration.tryFromSecsF32(Float.NEGATIVE_INFINITY).isErr())
         * check(SignedDuration.tryFromSecsF32((-Float.MAX_VALUE)).isErr())
         * check(SignedDuration.tryFromSecsF32(Float.MAX_VALUE).isErr())
         * return Result.Ok(Unit)
         * ```
         */
        public fun tryFromSecsF32(secs: kotlin.Float): Result<SignedDuration, Error> {
            if (!secs.isFinite()) {
                return err(err("could not convert non-finite seconds {secs} to signed duration"))
            }
            if (secs < (Long.MIN_VALUE.toFloat())) {
                return err(err("floating point seconds {secs} overflows signed duration minimum value of {:?}", SignedDuration.MIN))
            }
            if (secs > (Long.MAX_VALUE.toFloat())) {
                return err(err("floating point seconds {secs} overflows signed duration maximum value of {:?}", SignedDuration.MAX))
            }
            val nanos = kmRoundf32((fract(secs) * (NANOS_PER_SEC.toFloat()))).toInt()
            val secs1 = kmTruncf32(secs).toLong()
            return Result.Ok<SignedDuration, Error>(SignedDuration.newUnchecked(secs1, nanos))
        }

        /**
         * Additional APIs for computing the duration between date and time values.
         */
        public fun zonedUntil(zoned1: Zoned, zoned2: Zoned): SignedDuration = SignedDuration.timestampUntil(zoned1.timestamp(), zoned2.timestamp())

        public fun timestampUntil(timestamp1: Timestamp, timestamp2: Timestamp): SignedDuration {
            // OK because all the difference between any two timestamp values can
            // fit into a signed duration.
            return timestamp2.asDuration() - timestamp1.asDuration()
        }

        public fun datetimeUntil(datetime1: DateTime, datetime2: DateTime): SignedDuration {
            val dateUntil = SignedDuration.dateUntil(datetime1.date(), datetime2.date())
            val timeUntil = SignedDuration.timeUntil(datetime1.time(), datetime2.time())
            // OK because the difference between any two datetimes can bit into a
            // 96-bit integer of nanoseconds.
            return dateUntil + timeUntil
        }

        public fun dateUntil(date1: Date, date2: Date): SignedDuration {
            val days = date1.untilDaysRanged(date2)
            // OK because difference in days fits in an i32, and multiplying an
            // i32 by 24 will never overflow an i64.
            val hours = 24L * days.get().toLong()
            return SignedDuration.fromHours(hours)
        }

        public fun timeUntil(time1: Time, time2: Time): SignedDuration {
            val nanos = time1.untilNanoseconds(time2)
            return SignedDuration.fromNanos(nanos.get())
        }

        public fun offsetUntil(offset1: Offset, offset2: Offset): SignedDuration {
            val secs1 = offset1.seconds().toLong()
            val secs2 = offset2.seconds().toLong()
            // OK because subtracting any two i32 values will
            // never overflow an i64.
            val diff = secs2 - secs1
            return SignedDuration.fromSecs(diff)
        }

        public fun tryFrom(d: Duration): Result<SignedDuration, Error> {
            val secs =
                when (val tryResult = Long.tryFrom(d.asSecs()).mapErr({
                    err("seconds in unsigned duration {d:?} overflowed i64")
                })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<SignedDuration, Error>(tryResult.errValue()) }
            // Guaranteed to succeed since 0<=nanos<=999,999,999.
            val nanos = Int.tryFrom(d.subsecNanos()).unwrap()
            return Result.Ok<SignedDuration, Error>(SignedDuration.newUnchecked(secs, nanos))
        }

        public fun from(offset: Offset): SignedDuration = SignedDuration.fromSecs(offset.seconds().toLong())

        public fun fromStr(string: String): Result<SignedDuration, Error> = parseIsoOrFriendly(string.encodeToByteArray().map { it.toUByte() })

        public fun <I : Iterator<SignedDuration>> sum(iter: I): SignedDuration = iter.fold(SignedDuration.new(0L, 0), { acc, d -> acc + d })

        public fun <I : Iterator<SignedDuration>> sumSelf(iter: I): SignedDuration = iter.fold(SignedDuration.new(0L, 0), { acc, d -> acc + d })
    }
}

public val NANOS_PER_SEC: Int = 1000000000

public val NANOS_PER_MILLI: Int = 1000000

public val NANOS_PER_MICRO: Int = 1000

public val MILLIS_PER_SEC: Long = 1000L

public val MICROS_PER_SEC: Long = 1000000L

public val SECS_PER_MINUTE: Long = 60L

public val MINS_PER_HOUR: Long = 60L

public fun tryFromDuration(sd: SignedDuration): Result<Duration, Error> {
    // This isn't needed, but improves error messages.
    if (sd.isNegative()) {
        return err(err("cannot convert negative duration `{sd:?}` to unsigned `std::time::Duration`"))
    }
    val secs =
        when (val tryResult = ULong.tryFrom(sd.asSecs()).mapErr({
            err("seconds in signed duration {sd:?} overflowed u64")
        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Duration, Error>(tryResult.errValue()) }
    // Guaranteed to succeed because the above only succeeds
    // when `sd` is non-negative. And when `sd` is non-negative,
    // we are guaranteed that 0<=nanos<=999,999,999.
    val nanos = UInt.tryFrom(sd.subsecNanos()).unwrap()
    return Result.Ok<Duration, Error>(Duration.new(secs.toLong(), nanos.toInt()))
}

public fun Int.mul(rhs: SignedDuration): SignedDuration = rhs * this

/**
 * Options for [SignedDuration.round].
 *
 * This type provides a way to configure the rounding of a duration. This
 * includes setting the smallest unit (i.e., the unit to round), the rounding
 * increment and the rounding mode (e.g., "ceil" or "truncate").
 *
 * `SignedDuration.round` accepts anything that implements
 * `Into<SignedDurationRound>`. There are a few key trait implementations that
 * make this convenient:
 *
 * * `From<Unit> for SignedDurationRound` will construct a rounding
 * configuration where the smallest unit is set to the one given.
 * * `From<(Unit, Long)> for SignedDurationRound` will construct a rounding
 * configuration where the smallest unit and the rounding increment are set to
 * the ones given.
 *
 * In order to set other options (like the rounding mode), one must explicitly
 * create a `SignedDurationRound` and pass it to `SignedDuration.round`.
 *
 * # Example
 *
 * This example shows how to always round up to the nearest half-minute:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.RoundMode
 * import jiff.SignedDuration
 * import jiff.SignedDurationRound
 * import jiff.Unit
 *
 * val dur = SignedDuration.new(4 * 60 * 60 + 17 * 60 + 1, 123456789)
 * val rounded = when (val tryResult = dur.round(SignedDurationRound.new().smallest(Unit.Second).increment(30).mode(RoundMode.Expand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(rounded == SignedDuration.fromSecs(4 * 60 * 60 + 17 * 60 + 30))
 * return Result.Ok(Unit)
 * ```
 */
public open class SignedDurationRound(
    internal var smallest: Unit,
    internal var mode: RoundMode,
    internal var increment: Long,
) {
    public open fun clone(): SignedDurationRound = SignedDurationRound(smallest, mode, increment)

    /**
     * Set the smallest units allowed in the duration returned. These are the
     * units that the duration is rounded to.
     *
     * # Errors
     *
     * The unit must be [Unit.Hour] or smaller.
     *
     * # Example
     *
     * A basic example that rounds to the nearest minute:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.SignedDuration
     * import jiff.Unit
     *
     * val duration = SignedDuration.new(15 * 60 + 46, 0)
     * check(when (val tryResult = duration.round(Unit.Minute)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == SignedDuration.fromMins(16))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun smallest(unit: Unit): SignedDurationRound = this.let { structBase0 -> SignedDurationRound(smallest = unit, mode = structBase0.mode, increment = structBase0.increment) }

    /**
     * Set the rounding mode.
     *
     * This defaults to [RoundMode.HalfExpand], which makes rounding work
     * like how you were taught in school.
     *
     * # Example
     *
     * A basic example that rounds to the nearest minute, but changing its
     * rounding mode to truncation:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.SignedDuration
     * import jiff.SignedDurationRound
     * import jiff.Unit
     *
     * val duration = SignedDuration.new(15 * 60 + 46, 0)
     * check(when (val tryResult = duration.round(SignedDurationRound.new().smallest(Unit.Minute).mode(RoundMode.Trunc))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == SignedDuration.fromMins(15))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun mode(mode: RoundMode): SignedDurationRound = this.let { structBase1 -> SignedDurationRound(smallest = structBase1.smallest, mode = mode, increment = structBase1.increment) }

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
     * # Example
     *
     * This shows how to round a duration to the nearest 5 minute increment:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.SignedDuration
     * import jiff.Unit
     *
     * val duration = SignedDuration.new(4 * 60 * 60 + 2 * 60 + 30, 0)
     * check(when (val tryResult = duration.round(Pair(Unit.Minute, 5))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == SignedDuration.new(4 * 60 * 60 + 5 * 60, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun increment(increment: Long): SignedDurationRound = this.let { structBase2 -> SignedDurationRound(smallest = structBase2.smallest, mode = structBase2.mode, increment = increment) }

    /**
     * Returns the `smallest` unit configuration.
     */
    public open fun getSmallest() {
        this.smallest
    }

    /**
     * Does the actual duration rounding.
     */
    public open fun round(dur: SignedDuration): Result<SignedDuration, Error> {
        if (this.smallest > Unit.Hour) {
            return err(err("rounding `SignedDuration` failed because a calendar unit of {plural} was provided (to round by calendar units, you must use a `Span`)", plural = this.smallest.plural()))
        }
        val nanos = NoUnits128.newUnchecked(dur.asNanos())
        val increment = NoUnits.newUnchecked(this.increment)
        val rounded = this.mode.roundByUnitInNanoseconds(nanos, this.smallest, increment)
        val seconds = rounded / NANOS_PER_SECOND
        val seconds1 =
            when (val tryResult = NoUnits.tryRfrom("seconds", seconds).mapErr({
                err("rounding `{dur:#}` to nearest {singular} in increments of {increment} resulted in {seconds} seconds, which does not fit into an i64 and thus overflows `SignedDuration`", singular = this.smallest.singular())
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<SignedDuration, Error>(tryResult.errValue()) }
        val subsecNanos = rounded % NANOS_PER_SECOND
        // OK because % 1_000_000_000 above guarantees that the result fits
        // in a i32.
        val subsecNanos1 = Int.tryFrom(subsecNanos).unwrap()
        return Result.Ok<SignedDuration, Error>(SignedDuration.new(seconds1.get(), subsecNanos1))
    }

    public companion object {
        /**
         * Create a new default configuration for rounding a signed duration via
         * [SignedDuration.round].
         *
         * The default configuration does no rounding.
         */
        public fun new(): SignedDurationRound = SignedDurationRound(smallest = Unit.Nanosecond, mode = RoundMode.HalfExpand, increment = 1L)

        public fun default(): SignedDurationRound = SignedDurationRound.new()

        public fun from(unit: Unit): SignedDurationRound = SignedDurationRound.default().smallest(unit)

        public fun from(tupleArg0: Pair<Unit, Long>): SignedDurationRound {
            val (unit, increment) = tupleArg0
            return SignedDurationRound.default().smallest(unit).increment(increment)
        }
    }
}

/**
 * A common parsing function that works in bytes.
 *
 * Specifically, this parses either an ISO 8601 duration into a
 * `SignedDuration` or a "friendly" duration into a `SignedDuration`. It also
 * tries to give decent error messages.
 *
 * This works because the friendly and ISO 8601 formats have non-overlapping
 * prefixes. Both can start with a `+` or `-`, but aside from that, an ISO
 * 8601 duration _always_ has to start with a `P` or `p`. We can utilize this
 * property to very quickly determine how to parse the input. We just need to
 * handle the possibly ambiguous case with a leading sign a little carefully
 * in order to ensure good error messages.
 *
 * (We do the same thing for `Span`.)
 */
internal fun parseIsoOrFriendly(bytes: List<UByte>): Result<SignedDuration, Error> {
    if (bytes.isEmpty()) {
        return err(err("an empty string is not a valid `SignedDuration`, expected either a ISO 8601 or Jiff's 'friendly' format"))
    }
    var first = bytes[0]
    if (first == 43u.toUByte() || first == 45u.toUByte()) {
        if (bytes.size == 1) {
            return err(err("found nothing after sign `{sign}`, which is not a valid `SignedDuration`, expected either a ISO 8601 or Jiff's 'friendly' format", sign = io.github.kotlinmania.jiff.shared.util.escape.Byte(first)))
        }
        first = bytes[1]
    }
    return if (first == 80u.toUByte() || first == 112u.toUByte()) {
        DEFAULT_SPAN_PARSER.parseDuration(bytes)
    } else {
        io.github.kotlinmania.jiff.fmt.friendly.DEFAULT_SPAN_PARSER.parseDuration(bytes)
    }
}
