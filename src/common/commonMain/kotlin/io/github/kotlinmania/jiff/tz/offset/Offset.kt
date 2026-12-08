// port-lint: source tz/offset.rs
package io.github.kotlinmania.jiff.tz.offset

import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.duration.Duration
import io.github.kotlinmania.jiff.duration.SDuration
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.error.withContext
import io.github.kotlinmania.jiff.shared.posix.toDatetime
import io.github.kotlinmania.jiff.shared.util.arraystr.ArrayStr
import io.github.kotlinmania.jiff.shared.util.itime.IOffset
import io.github.kotlinmania.jiff.signedduration.SignedDuration
import io.github.kotlinmania.jiff.signedduration.SignedDurationRound
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.ambiguous.AmbiguousOffset
import io.github.kotlinmania.jiff.tz.ambiguous.AmbiguousTimestamp
import io.github.kotlinmania.jiff.tz.ambiguous.AmbiguousZoned
import io.github.kotlinmania.jiff.tz.offset
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.rangeint.Composite
import io.github.kotlinmania.jiff.util.rangeint.RInto
import io.github.kotlinmania.jiff.util.rangeint.composite
import io.github.kotlinmania.jiff.util.round.mode.RoundMode
import io.github.kotlinmania.jiff.util.t.MINUTES_PER_HOUR
import io.github.kotlinmania.jiff.util.t.NANOS_PER_SECOND
import io.github.kotlinmania.jiff.util.t.SECONDS_PER_HOUR
import io.github.kotlinmania.jiff.util.t.SECONDS_PER_MINUTE
import io.github.kotlinmania.jiff.util.t.SpanZoneOffset
import io.github.kotlinmania.jiff.util.t.SpanZoneOffsetHours
import io.github.kotlinmania.jiff.util.t.SpanZoneOffsetMinutes
import io.github.kotlinmania.jiff.util.t.SpanZoneOffsetSeconds
import io.github.kotlinmania.jiff.util.t.UnixSeconds
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.io.write.Write
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.num.checkedSub
import io.github.kotlinmania.rustlang.core.num.divCeil
import io.github.kotlinmania.rustlang.core.num.saturatingAdd
import io.github.kotlinmania.rustlang.core.num.saturatingSub
import io.github.kotlinmania.rustlang.core.ops.arith.Add
import io.github.kotlinmania.rustlang.core.ops.arith.AddAssign
import io.github.kotlinmania.rustlang.core.ops.arith.Neg
import io.github.kotlinmania.rustlang.core.ops.arith.Sub
import io.github.kotlinmania.rustlang.core.ops.arith.SubAssign
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.time.Duration as UnsignedDuration

/**
 * An enum indicating whether a particular datetime  is in DST or not.
 *
 * DST stands for "daylight saving time." It is a label used to apply to
 * points in time as a way to contrast it with "standard time." DST is
 * usually, but not always, one hour ahead of standard time. When DST takes
 * effect is usually determined by governments, and the rules can vary
 * depending on the location. DST is typically used as a means to maximize
 * "sunlight" time during typical working hours, and as a cost cutting measure
 * by reducing energy consumption. (The effectiveness of DST and whether it
 * is overall worth it is a separate question entirely.)
 *
 * In general, most users should never need to deal with this type. But it can
 * be occasionally useful in circumstances where callers need to know whether
 * DST is active or not for a particular point in time.
 *
 * This type has a `From<Boolean>` trait implementation, where the bool is
 * interpreted as being `true` when DST is active.
 */
public sealed class Dst {
    /**
     * DST is not in effect. In other words, standard time is in effect.
     */
    public data object No : Dst()
    /**
     * DST is in effect.
     */
    public data object Yes : Dst()

    public fun rustEquals(other: Dst): Boolean = this == other

    private fun kmDiscriminant(): Int =
        when (this) {
        No -> 0
        Yes -> 1
        }

    public fun toByte(): Byte = kmDiscriminant().toByte()

    public fun toUByte(): UByte = kmDiscriminant().toUByte()

    public fun toShort(): Short = kmDiscriminant().toShort()

    public fun toUShort(): UShort = kmDiscriminant().toUShort()

    public fun toInt(): Int = kmDiscriminant()

    public fun toUInt(): UInt = kmDiscriminant().toUInt()

    public fun toLong(): Long = kmDiscriminant().toLong()

    public fun toULong(): ULong = kmDiscriminant().toULong()

    /**
     * Returns true when this value is equal to `Dst.Yes`.
     */
    public open fun isDst(): Boolean =
        when (this) {
            Dst.Yes -> true
            else -> false
        }

    /**
     * Returns true when this value is equal to `Dst.No`.
     *
     * `std` in this context refers to "standard time." That is, it is the
     * offset from UTC used when DST is not in effect.
     */
    public open fun isStd(): Boolean =
        when (this) {
            Dst.No -> true
            else -> false
        }

    public companion object {
        public fun from(isDst: Boolean): Dst =
            if (isDst) {
                Dst.Yes
            } else {
                Dst.No
            }
    }
}

/**
 * Represents a fixed time zone offset.
 *
 * Negative offsets correspond to time zones west of the prime meridian, while
 * positive offsets correspond to time zones east of the prime meridian.
 * Equivalently, in all cases, `civil - time - offset = UTC`.
 *
 * # Display format
 *
 * This type implements the `std.fmt.Display` trait. It
 * will convert the offset to a string format in the form
 * `( sign ) ( hours )[: ( minutes )[: ( seconds )]]`, where `minutes` and `seconds` are
 * only present when non-zero. For example:
 *
 * ```kotlin
 * import jiff.tz
 * import jiff.tz.Offset
 * import jiff.tz.offset
 *
 * val o = offset(-5)
 * check(o.toString() == "-05")
 * val o1 = Offset.fromSeconds(-18000).unwrap()
 * check(o1.toString() == "-05")
 * val o2 = Offset.fromSeconds(-18060).unwrap()
 * check(o2.toString() == "-05:01")
 * val o3 = Offset.fromSeconds(-18062).unwrap()
 * check(o3.toString() == "-05:01:02")
 * // The min value.
 * val o4 = Offset.fromSeconds(-93599).unwrap()
 * check(o4.toString() == "-25:59:59")
 * // The max value.
 * val o5 = Offset.fromSeconds(93599).unwrap()
 * check(o5.toString() == "+25:59:59")
 * // No offset.
 * val o6 = offset(0)
 * check(o6.toString() == "+00")
 * ```
 *
 * # Example
 *
 * This shows how to create a zoned datetime with a time zone using a fixed
 * offset:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Zoned
 * import jiff.civil.date
 * import jiff.tz
 * import jiff.tz.offset
 *
 * val offset = offset(-4).toTimeZone()
 * val zdt = when (val tryResult = date(2024, 7, 8).at(15, 20, 0, 0).toZoned(offset)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(zdt.toString() == "2024-07-08T15:20:00-04:00[-04:00]")
 * return Result.Ok(Unit)
 * ```
 *
 * Notice that the zoned datetime still includes a time zone annotation. But
 * since there is no time zone identifier, the offset instead is repeated as
 * an additional assertion that a fixed offset datetime was intended.
 */
public open class Offset(
    public var span: SpanZoneOffset,
) : Add<Span, Offset>, AddAssign<Span>, Sub<Span, Offset>, SubAssign<Span>, Neg<Offset> {
    public open fun clone(): Offset = Offset(span)

    /**
     * Returns the total number of seconds in this offset.
     *
     * The value returned is guaranteed to represent an offset in the range
     * `- 25: 59: 59 ..= 25: 59: 59`. Or more precisely, the value will be in units
     * of seconds in the range `- 93, 599 ..= 93, 599`.
     *
     * Negative offsets correspond to time zones west of the prime meridian,
     * while positive offsets correspond to time zones east of the prime
     * meridian. Equivalently, in all cases, `civil - time - offset = UTC`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.tz
     * import jiff.tz.offset
     *
     * val o = offset(-5)
     * check(o.seconds() == -18000)
     * val o1 = offset(5)
     * check(o1.seconds() == 18000)
     * ```
     */
    public open fun seconds(): Int = this.secondsRanged().get()

    /**
     * Returns the negation of this offset.
     *
     * A negative offset will become positive and vice versa. This is a no-op
     * if the offset is zero.
     *
     * This never panics.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.tz
     * import jiff.tz.offset
     *
     * check(offset(-5).negate() == offset(5))
     * // It's also available via the `-` operator:
     * check(-offset(-5) == offset(5))
     * ```
     */
    public open fun negate(): Offset = Offset(span = -this.span)

    /**
     * Returns the "sign number" or "signum" of this offset.
     *
     * The number returned is `- 1` when this offset is negative,
     * `0` when this offset is zero and `1` when this span is positive.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.tz
     * import jiff.tz.offset
     *
     * check(offset(5).signum() == 1)
     * check(offset(0).signum() == 0)
     * check(offset(-5).signum() == -1)
     * ```
     */
    public open fun signum(): Byte = io.github.kotlinmania.jiff.util.t.Sign.rfrom(this.span.signum()).get()

    /**
     * Returns true if and only if this offset is positive.
     *
     * This returns false when the offset is zero or negative.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.tz
     * import jiff.tz.offset
     *
     * check(offset(5).isPositive())
     * check(!offset(0).isPositive())
     * check(!offset(-5).isPositive())
     * ```
     */
    public open fun isPositive(): Boolean = this.secondsRanged() > 0

    /**
     * Returns true if and only if this offset is less than zero.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.tz
     * import jiff.tz.offset
     *
     * check(!offset(5).isNegative())
     * check(!offset(0).isNegative())
     * check(offset(-5).isNegative())
     * ```
     */
    public open fun isNegative(): Boolean = this.secondsRanged() < 0

    /**
     * Returns true if and only if this offset is zero.
     *
     * Or equivalently, when this offset corresponds to [Offset.Utc].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.tz
     * import jiff.tz.offset
     *
     * check(!offset(5).isZero())
     * check(offset(0).isZero())
     * check(!offset(-5).isZero())
     * ```
     */
    public open fun isZero(): Boolean = this.secondsRanged() == 0

    /**
     * Converts this offset into a [TimeZone].
     *
     * This is a convenience function for calling [TimeZone.fixed] with
     * this offset.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.Timestamp
     * import jiff.tz.offset
     *
     * val tz = offset(-4).toTimeZone()
     * check(tz.toDatetime(Timestamp.UNIX_EPOCH).toString() == "1969-12-31T20:00:00")
     * ```
     */
    public open fun toTimeZone(): TimeZone = TimeZone.fixed(this)

    /**
     * Converts the given timestamp to a civil datetime using this offset.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.Timestamp
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.offset
     *
     * check(offset(-8).toDatetime(Timestamp.UNIX_EPOCH) == date(1969, 12, 31).at(16, 0, 0, 0))
     * ```
     */
    public open fun toDatetime(timestamp: Timestamp): DateTime {
        val idt =
            timestamp.toItimestamp().zip2(this.toIoffset()).map({ (its, ioff) ->
                // This is tricky, but if we have a minimal number of seconds,
                // then the minimum possible nanosecond value is actually 0.
                // So we clamp it in this case. (This encodes the invariant
                // enforced by `Timestamp.new`.)
                if (its.second == UnixSeconds.MIN_REPR) {
                    its.nanosecond = 0
                }
                its.toDatetime(ioff)
            })
        return DateTime.fromIdatetime(idt)
    }

    /**
     * Converts the given civil datetime to a timestamp using this offset.
     *
     * # Errors
     *
     * This returns an error if this would have returned a timestamp outside
     * of its minimum and maximum values.
     *
     * # Example
     *
     * This example shows how to find the timestamp corresponding to
     * `1969 - 12 - 31T16: 00: 00 - 08`.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.offset
     *
     * check(when (val tryResult = offset(-8).toTimestamp(date(1969, 12, 31).at(16, 0, 0, 0))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == Timestamp.UNIX_EPOCH)
     * return Result.Ok(Unit)
     * ```
     *
     * This example shows some maximum boundary conditions where this routine
     * will fail:
     *
     * ```kotlin
     * import jiff.Timestamp
     * import jiff.ToSpan
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.Offset
     * import jiff.tz.offset
     *
     * val dt = date(9999, 12, 31).at(23, 0, 0, 0)
     * check(offset(-8).toTimestamp(dt).isErr())
     * // If the offset is big enough, then converting it to a UTC
     * // timestamp will fit, even when using the maximum civil datetime.
     * val dt1 = date(9999, 12, 31).at(23, 59, 59, 999999999)
     * check(Offset.MAX.toTimestamp(dt1).unwrap() == Timestamp.MAX)
     * // But adjust the offset down 1 second is enough to go out-of-bounds.
     * check((Offset.MAX - 1.seconds()).toTimestamp(dt1).isErr())
     * ```
     *
     * Same as above, but for minimum values:
     *
     * ```kotlin
     * import jiff.Timestamp
     * import jiff.ToSpan
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.Offset
     * import jiff.tz.offset
     *
     * val dt = date(-9999, 1, 1).at(1, 0, 0, 0)
     * check(offset(8).toTimestamp(dt).isErr())
     * // If the offset is small enough, then converting it to a UTC
     * // timestamp will fit, even when using the minimum civil datetime.
     * val dt1 = date(-9999, 1, 1).at(0, 0, 0, 0)
     * check(Offset.MIN.toTimestamp(dt1).unwrap() == Timestamp.MIN)
     * // But adjust the offset up 1 second is enough to go out-of-bounds.
     * check((Offset.MIN + 1.seconds()).toTimestamp(dt1).isErr())
     * ```
     */
    public open fun toTimestamp(dt: DateTime): Result<Timestamp, Error> {
        val its = dt.toIdatetime().zip2(this.toIoffset()).map({ (idt, ioff) -> idt.toTimestamp(ioff) })
        return Timestamp.fromItimestamp(its).withContext({
            err("converting {dt} with offset {offset} to timestamp overflowed", offset = this)
        })
    }

    /**
     * Adds the given span of time to this offset.
     *
     * Since time zone offsets have second resolution, any fractional seconds
     * in the duration given are ignored.
     *
     * This operation accepts three different duration types: [Span],
     * [SignedDuration] or [std.time.Duration]. This is achieved via
     * `From` trait implementations for the [OffsetArithmetic] type.
     *
     * # Errors
     *
     * This returns an error if the result of adding the given span would
     * exceed the minimum or maximum allowed `Offset` value.
     *
     * This also returns an error if the span given contains any non-zero
     * units bigger than hours.
     *
     * # Example
     *
     * This example shows how to add one hour to an offset (if the offset
     * corresponds to standard time, then adding an hour will usually give
     * you DST time):
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.tz
     * import jiff.tz.offset
     *
     * val off = offset(-5)
     * check(off.checkedAdd(1.hours())!! == offset(-4))
     * ```
     *
     * And note that while fractional seconds are ignored, units less than
     * seconds aren't ignored if they sum up to a duration at least as big
     * as one second:
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.tz
     * import jiff.tz.Offset
     * import jiff.tz.offset
     *
     * val off = offset(5)
     * val span = 900.milliseconds().microseconds(50000).nanoseconds(50000000)
     * check(off.checkedAdd(span)!! == Offset.fromSeconds((5 * 60 * 60) + 1).unwrap())
     * // Any leftover fractional part is ignored.
     * val span1 = 901.milliseconds().microseconds(50001).nanoseconds(50000001)
     * check(off.checkedAdd(span1)!! == Offset.fromSeconds((5 * 60 * 60) + 1).unwrap())
     * ```
     *
     * This example shows some cases where checked addition will fail.
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.tz.Offset
     *
     * // Adding units above `hour` always results in an error.
     * check(Offset.UTC.checkedAdd(1.day()).isErr())
     * check(Offset.UTC.checkedAdd(1.week()).isErr())
     * check(Offset.UTC.checkedAdd(1.month()).isErr())
     * check(Offset.UTC.checkedAdd(1.year()).isErr())
     * // Adding even 1 second to the max, or subtracting 1 from the min,
     * // will result in overflow and thus an error will be returned.
     * check(Offset.MIN.checkedAdd(-1.seconds()).isErr())
     * check(Offset.MAX.checkedAdd(1.seconds()).isErr())
     * ```
     *
     * # Example: adding absolute durations
     *
     * This shows how to add signed and unsigned absolute durations to an
     * `Offset`. Like with `Span`s, any fractional seconds are ignored.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.tz.offset
     *
     * val off = offset(-10)
     * val dur = SignedDuration.fromHours(11)
     * check(when (val tryResult = off.checkedAdd(dur)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == offset(1))
     * check(when (val tryResult = off.checkedAdd(-dur)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == offset(-21))
     * // Any leftover time is truncated. That is, only
     * // whole seconds from the duration are considered.
     * val dur1 = Duration.new(3 * 60 * 60, 999999999)
     * check(when (val tryResult = off.checkedAdd(dur1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == offset(-7))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun checkedAdd(duration: OffsetArithmetic): Result<Offset, Error> {
        val duration1: OffsetArithmetic = duration
        return duration1.checkedAdd(this)
    }

    public open fun checkedAddSpan(span: Span): Result<Offset, Error> {
        when (val matchVal = span.smallestNonTimeNonZeroUnitError()) {
            null -> {}
            else -> {
                val err = matchVal
                return err(err)
            }
        }
        val spanSeconds = when (val tryResult = SpanZoneOffset.tryRfrom("span-seconds", span.toInvariantNanoseconds().divCeil(NANOS_PER_SECOND))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Offset, Error>(tryResult.errValue()) }
        val offsetSeconds = this.secondsRanged()
        val seconds = when (val tryResult = offsetSeconds.tryCheckedAdd("offset-seconds", spanSeconds)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Offset, Error>(tryResult.errValue()) }
        return Result.Ok<Offset, Error>(Offset.fromSecondsRanged(seconds))
    }

    public open fun checkedAddDuration(duration: SignedDuration): Result<Offset, Error> {
        val duration1 =
            when (val tryResult = SpanZoneOffset.tryNew("duration-seconds", duration.asSecs()).withContext({
                err("adding signed duration {duration:?} to offset {self} overflowed maximum offset seconds")
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Offset, Error>(tryResult.errValue()) }
        val offsetSeconds = this.secondsRanged()
        val seconds =
            when (val tryResult = offsetSeconds.tryCheckedAdd("offset-seconds", duration1).withContext({
                err("adding signed duration {duration:?} to offset {self} overflowed")
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Offset, Error>(tryResult.errValue()) }
        return Result.Ok<Offset, Error>(Offset.fromSecondsRanged(seconds))
    }

    /**
     * This routine is identical to [Offset.checkedAdd] with the duration
     * negated.
     *
     * # Errors
     *
     * This has the same error conditions as [Offset.checkedAdd].
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import jiff.tz
     * import jiff.tz.offset
     *
     * val off = offset(-4)
     * check(when (val tryResult = off.checkedSub(1.hours())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == offset(-5))
     * check(when (val tryResult = off.checkedSub(SignedDuration.fromHours(1))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == offset(-5))
     * check(when (val tryResult = off.checkedSub(Duration.fromSecs(60 * 60))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == offset(-5))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun checkedSub(duration: OffsetArithmetic): Result<Offset, Error> {
        val duration1: OffsetArithmetic = duration
        return duration1.checkedNeg()?.let({ oa -> oa.checkedAdd(this) })
    }

    /**
     * This routine is identical to [Offset.checkedAdd], except the
     * result saturates on overflow. That is, instead of overflow, either
     * [Offset.Min] or [Offset.Max] is returned.
     *
     * # Example
     *
     * This example shows some cases where saturation will occur.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import jiff.tz.Offset
     *
     * // Adding units above `day` always results in saturation.
     * check(Offset.UTC.saturatingAdd(1.weeks()) == Offset.MAX)
     * check(Offset.UTC.saturatingAdd(1.months()) == Offset.MAX)
     * check(Offset.UTC.saturatingAdd(1.years()) == Offset.MAX)
     * // Adding even 1 second to the max, or subtracting 1 from the min,
     * // will result in saturationg.
     * check(Offset.MIN.saturatingAdd(-1.seconds()) == Offset.MIN)
     * check(Offset.MAX.saturatingAdd(1.seconds()) == Offset.MAX)
     * // Adding absolute durations also saturates as expected.
     * check(Offset.UTC.saturatingAdd(SignedDuration.MAX) == Offset.MAX)
     * check(Offset.UTC.saturatingAdd(SignedDuration.MIN) == Offset.MIN)
     * check(Offset.UTC.saturatingAdd(Duration.MAX) == Offset.MAX)
     * ```
     */
    public open fun saturatingAdd(duration: OffsetArithmetic): Offset {
        val duration1: OffsetArithmetic = duration
        return (this.checkedAdd(duration1) ?: run {
            if (duration1.isNegative()) {
                Offset.MIN
            } else {
                Offset.MAX
            }
        })
    }

    /**
     * This routine is identical to [Offset.saturatingAdd] with the span
     * parameter negated.
     *
     * # Example
     *
     * This example shows some cases where saturation will occur.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import jiff.tz.Offset
     *
     * // Adding units above `day` always results in saturation.
     * check(Offset.UTC.saturatingSub(1.weeks()) == Offset.MIN)
     * check(Offset.UTC.saturatingSub(1.months()) == Offset.MIN)
     * check(Offset.UTC.saturatingSub(1.years()) == Offset.MIN)
     * // Adding even 1 second to the max, or subtracting 1 from the min,
     * // will result in saturationg.
     * check(Offset.MIN.saturatingSub(1.seconds()) == Offset.MIN)
     * check(Offset.MAX.saturatingSub(-1.seconds()) == Offset.MAX)
     * // Adding absolute durations also saturates as expected.
     * check(Offset.UTC.saturatingSub(SignedDuration.MAX) == Offset.MIN)
     * check(Offset.UTC.saturatingSub(SignedDuration.MIN) == Offset.MAX)
     * check(Offset.UTC.saturatingSub(Duration.MAX) == Offset.MIN)
     * ```
     */
    public open fun saturatingSub(duration: OffsetArithmetic): Offset {
        val duration1: OffsetArithmetic = duration
        val duration2 = when (val tryResult = duration1.checkedNeg()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Offset.MIN }
        return this.saturatingAdd(duration2)
    }

    /**
     * Returns the span of time from this offset until the other given.
     *
     * When the `other` offset is more west (i.e., more negative) of the prime
     * meridian than this offset, then the span returned will be negative.
     *
     * # Properties
     *
     * Adding the span returned to this offset will always equal the `other`
     * offset given.
     *
     * # Examples
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.tz
     * import jiff.tz.Offset
     * import jiff.tz.offset
     *
     * check(offset(-5).until(Offset.UTC) == (5 * 60 * 60).seconds().fieldwise())
     * // Flipping the operands in this case results in a negative span.
     * check(Offset.UTC.until(offset(-5)) == -(5 * 60 * 60).seconds().fieldwise())
     * ```
     */
    public open fun until(other: Offset): Span = Span.new().secondsRanged(other.secondsRanged() - this.secondsRanged())

    /**
     * Returns the span of time since the other offset given from this offset.
     *
     * When the `other` is more east (i.e., more positive) of the prime
     * meridian than this offset, then the span returned will be negative.
     *
     * # Properties
     *
     * Adding the span returned to the `other` offset will always equal this
     * offset.
     *
     * # Examples
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.tz
     * import jiff.tz.Offset
     * import jiff.tz.offset
     *
     * check(Offset.UTC.since(offset(-5)) == (5 * 60 * 60).seconds().fieldwise())
     * // Flipping the operands in this case results in a negative span.
     * check(offset(-5).since(Offset.UTC) == -(5 * 60 * 60).seconds().fieldwise())
     * ```
     */
    public open fun since(other: Offset): Span = this.until(other).negate()

    /**
     * Returns an absolute duration representing the difference in time from
     * this offset until the given `other` offset.
     *
     * When the `other` offset is more west (i.e., more negative) of the prime
     * meridian than this offset, then the duration returned will be negative.
     *
     * Unlike [Offset.until], this returns a duration corresponding to a
     * 96-bit integer of nanoseconds between two offsets.
     *
     * # When should I use this versus [Offset.until]?
     *
     * See the type documentation for [SignedDuration] for the section on
     * when one should use [Span] and when one should use `SignedDuration`.
     * In short, use `Span` (and therefore `Offset.until`) unless you have a
     * specific reason to do otherwise.
     *
     * # Examples
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.tz
     * import jiff.tz.Offset
     * import jiff.tz.offset
     *
     * check(offset(-5).durationUntil(Offset.UTC) == SignedDuration.fromHours(5))
     * // Flipping the operands in this case results in a negative span.
     * check(Offset.UTC.durationUntil(offset(-5)) == SignedDuration.fromHours(-5))
     * ```
     */
    public open fun durationUntil(other: Offset): SignedDuration = SignedDuration.offsetUntil(this, other)

    /**
     * This routine is identical to [Offset.durationUntil], but the order
     * of the parameters is flipped.
     *
     * # Examples
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.tz
     * import jiff.tz.Offset
     * import jiff.tz.offset
     *
     * check(Offset.UTC.durationSince(offset(-5)) == SignedDuration.fromHours(5))
     * check(offset(-5).durationSince(Offset.UTC) == SignedDuration.fromHours(-5))
     * ```
     */
    public open fun durationSince(other: Offset): SignedDuration = SignedDuration.offsetUntil(other, this)

    /**
     * Returns a new offset that is rounded according to the given
     * configuration.
     *
     * Rounding an offset has a number of parameters, all of which are
     * optional. When no parameters are given, then no rounding is done, and
     * the offset as given is returned. That is, it's a no-op.
     *
     * As is consistent with `Offset` itself, rounding only supports units of
     * hours, minutes or seconds. If any other unit is provided, then an error
     * is returned.
     *
     * The parameters are, in brief:
     *
     * * [OffsetRound.smallest] sets the smallest [Unit] that is allowed
     * to be non-zero in the offset returned. By default, it is set to
     * [Unit.Second], i.e., no rounding occurs. When the smallest unit is
     * set to something bigger than seconds, then the non-zero units in the
     * offset smaller than the smallest unit are used to determine how the
     * offset should be rounded. For example, rounding `+ 01: 59` to the nearest
     * hour using the default rounding mode would produce `+ 02: 00`.
     * * [OffsetRound.mode] determines how to handle the remainder
     * when rounding. The default is [RoundMode.HalfExpand], which
     * corresponds to how you were likely taught to round in school.
     * Alternative modes, like [RoundMode.Trunc], exist too. For example,
     * a truncating rounding of `+ 01: 59` to the nearest hour would
     * produce `+ 01: 00`.
     * * [OffsetRound.increment] sets the rounding granularity to
     * use for the configured smallest unit. For example, if the smallest unit
     * is minutes and the increment is `15`, then the offset returned will
     * always have its minute component set to a multiple of `15`.
     *
     * # Errors
     *
     * In general, there are two main ways for rounding to fail: an improper
     * configuration like trying to round an offset to the nearest unit other
     * than hours/minutes/seconds, or when overflow occurs. Overflow can occur
     * when the offset would exceed the minimum or maximum `Offset` values.
     * Typically, this can only realistically happen if the offset before
     * rounding is already close to its minimum or maximum value.
     *
     * # Example: rounding to the nearest multiple of 15 minutes
     *
     * Most time zone offsets fall on an hour boundary, but some fall on the
     * half-hour or even 15 minute boundary:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Unit
     * import jiff.tz.Offset
     *
     * val offset = Offset.fromSeconds(-(44 * 60 + 30)).unwrap()
     * val rounded = when (val tryResult = offset.round(Pair(Unit.Minute, 15))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(rounded == Offset.fromSeconds(-45 * 60).unwrap())
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: rounding can fail via overflow
     *
     * ```kotlin
     * import jiff.Unit
     * import jiff.tz.Offset
     *
     * check(Offset.MAX.toString() == "+25:59:59")
     * check(Offset.MAX.round(Unit.Minute).unwrapErr().toString() == "rounding offset `+25:59:59` resulted in a duration of 26h, which overflows `Offset`")
     * ```
     */
    public open fun round(options: OffsetRound): Result<Offset, Error> {
        val options1: OffsetRound = options
        return options1.round(this)
    }

    //
    // @inline
    // pub(crate) fn fromIoffset(ioff: Composite<IOffset>) -> Offset (
    // let span = rangeint.uncomposite(ioff, c => (c.second));
    // Offset ( span: span.toRint() )
    // )
    //
    public open fun toIoffset(): Composite<IOffset> = composite(second, this, span, IOffset, second)

    //
    // @inline
    // pub(crate) const fn toIoffsetConst(self) -> IOffset (
    // IOffset ( second: self.span.getUnchecked() )
    // )
    //
    public open fun secondsRanged(): SpanZoneOffset = this.span

    public open fun partHoursRanged(): SpanZoneOffsetHours = this.span.divCeil(SECONDS_PER_HOUR).rinto()

    public open fun partMinutesRanged(): SpanZoneOffsetMinutes = this.span.divCeil(SECONDS_PER_MINUTE).remCeil(MINUTES_PER_HOUR).rinto()

    public open fun partSecondsRanged(): SpanZoneOffsetSeconds = this.span.remCeil(SECONDS_PER_MINUTE).rinto()

    public open fun toArrayStr(): ArrayStr {
        val dst = ArrayStr.new("")!!
        // OK because the string representation of an offset
        // can never exceed 9 bytes. The longest possible, e.g.,
        // is `- 25: 59: 59`.
        dst.append("${this}")
        return dst
    }

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> {
        val sign =
            if (this.secondsRanged() < 0) {
                "-"
            } else {
                ""
            }
        return run { f.append("$sign${this.partHoursRanged().abs()}:${this.partMinutesRanged().abs()}:${this.partSecondsRanged().abs()}"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
    }

    public open fun fmtDisplay(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> {
        val sign =
            if (this.span < 0) {
                "-"
            } else {
                "+"
            }
        val hours = this.partHoursRanged().abs().get()
        val minutes = this.partMinutesRanged().abs().get()
        val seconds = this.partSecondsRanged().abs().get()
        return if (hours == 0.toByte() && minutes == 0.toByte() && seconds == 0.toByte()) {
            run { f.append("+00"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
        } else if (hours != 0.toByte() && minutes == 0.toByte() && seconds == 0.toByte()) {
            run { f.append("$sign$hours"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
        } else if (minutes != 0.toByte() && seconds == 0.toByte()) {
            run { f.append("$sign$hours:$minutes"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
        } else {
            run { f.append("$sign$hours:$minutes:$seconds"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
        }
    }

    /**
     * Adds a span of time to an offset. This panics on overflow.
     *
     * For checked arithmetic, see [Offset.checkedAdd].
     */
    public override fun add(rhs: Span): Offset = (this.checkedAdd(rhs) ?: error("adding span to offset should not overflow"))

    /**
     * Adds a span of time to an offset in place. This panics on overflow.
     *
     * For checked arithmetic, see [Offset.checkedAdd].
     */
    public override fun addAssign(rhs: Span) {
        var selfMut = this
        selfMut = selfMut.add(rhs)
    }

    /**
     * Subtracts a span of time from an offset. This panics on overflow.
     *
     * For checked arithmetic, see [Offset.checkedSub].
     */
    public override fun sub(rhs: Span): Offset = (this.checkedSub(rhs) ?: error("subtracting span from offsetsshould not overflow"))

    /**
     * Subtracts a span of time from an offset in place. This panics on overflow.
     *
     * For checked arithmetic, see [Offset.checkedSub].
     */
    public override fun subAssign(rhs: Span) {
        var selfMut = this
        selfMut = selfMut.sub(rhs)
    }

    /**
     * Computes the span of time between two offsets.
     *
     * This will return a negative span when the offset being subtracted is
     * greater (i.e., more east with respect to the prime meridian).
     */
    public override fun sub(rhs: Offset): Span = this.since(rhs)

    /**
     * Adds a signed duration of time to an offset. This panics on overflow.
     *
     * For checked arithmetic, see [Offset.checkedAdd].
     */
    public override fun add(rhs: SignedDuration): Offset = (this.checkedAdd(rhs) ?: error("adding signed duration to offset should not overflow"))

    /**
     * Adds a signed duration of time to an offset in place. This panics on
     * overflow.
     *
     * For checked arithmetic, see [Offset.checkedAdd].
     */
    public override fun addAssign(rhs: SignedDuration) {
        var selfMut = this
        selfMut = selfMut.add(rhs)
    }

    /**
     * Subtracts a signed duration of time from an offset. This panics on
     * overflow.
     *
     * For checked arithmetic, see [Offset.checkedSub].
     */
    public override fun sub(rhs: SignedDuration): Offset = (this.checkedSub(rhs) ?: error("subtracting signed duration from offsetsshould not overflow"))

    /**
     * Subtracts a signed duration of time from an offset in place. This panics on
     * overflow.
     *
     * For checked arithmetic, see [Offset.checkedSub].
     */
    public override fun subAssign(rhs: SignedDuration) {
        var selfMut = this
        selfMut = selfMut.sub(rhs)
    }

    /**
     * Adds an unsigned duration of time to an offset. This panics on overflow.
     *
     * For checked arithmetic, see [Offset.checkedAdd].
     */
    public override fun add(rhs: UnsignedDuration): Offset = (this.checkedAdd(rhs) ?: error("adding unsigned duration to offset should not overflow"))

    /**
     * Adds an unsigned duration of time to an offset in place. This panics on
     * overflow.
     *
     * For checked arithmetic, see [Offset.checkedAdd].
     */
    public override fun addAssign(rhs: UnsignedDuration) {
        var selfMut = this
        selfMut = selfMut.add(rhs)
    }

    /**
     * Subtracts an unsigned duration of time from an offset. This panics on
     * overflow.
     *
     * For checked arithmetic, see [Offset.checkedSub].
     */
    public override fun sub(rhs: UnsignedDuration): Offset = (this.checkedSub(rhs) ?: error("subtracting unsigned duration from offsetsshould not overflow"))

    /**
     * Subtracts an unsigned duration of time from an offset in place. This panics
     * on overflow.
     *
     * For checked arithmetic, see [Offset.checkedSub].
     */
    public override fun subAssign(rhs: UnsignedDuration) {
        var selfMut = this
        selfMut = selfMut.sub(rhs)
    }

    /**
     * Negate this offset.
     *
     * A positive offset becomes negative and vice versa. This is a no-op for the
     * zero offset.
     *
     * This never panics.
     */
    public override fun neg(): Offset = this.negate()

    public override operator fun plus(rhs: Span): Offset = this.add(rhs)

    public override operator fun minus(rhs: Span): Offset = this.sub(rhs)

    public override operator fun minus(rhs: Offset): Span = this.sub(rhs)

    public override operator fun plus(rhs: SignedDuration): Offset = this.add(rhs)

    public override operator fun minus(rhs: SignedDuration): Offset = this.sub(rhs)

    public override operator fun plus(rhs: UnsignedDuration): Offset = this.add(rhs)

    public override operator fun minus(rhs: UnsignedDuration): Offset = this.sub(rhs)

    public companion object {
        /**
         * The minimum possible time zone offset.
         *
         * This corresponds to the offset `- 25: 59: 59`.
         */
        public val MIN: Offset = Offset(span = SpanZoneOffset.MIN_SELF)

        /**
         * The maximum possible time zone offset.
         *
         * This corresponds to the offset `25: 59: 59`.
         */
        public val MAX: Offset = Offset(span = SpanZoneOffset.MAX_SELF)

        /**
         * The offset corresponding to UTC. That is, no offset at all.
         *
         * This is defined to always be equivalent to `Offset.ZERO`, but it is
         * semantically distinct. This ought to be used when UTC is desired
         * specifically, while `Offset.ZERO` ought to be used when one wants to
         * express "no offset." For example, when adding offsets, `Offset.ZERO`
         * corresponds to the identity.
         */
        public val UTC: Offset = Offset.ZERO

        /**
         * The offset corresponding to no offset at all.
         *
         * This is defined to always be equivalent to `Offset.UTC`, but it is
         * semantically distinct. This ought to be used when a zero offset is
         * desired specifically, while `Offset.UTC` ought to be used when one
         * wants to express UTC. For example, when adding offsets, `Offset.ZERO`
         * corresponds to the identity.
         */
        public val ZERO: Offset = Offset.constant(0)

        /**
         * Creates a new time zone offset in a `const` context from a given number
         * of hours.
         *
         * Negative offsets correspond to time zones west of the prime meridian,
         * while positive offsets correspond to time zones east of the prime
         * meridian. Equivalently, in all cases, `civil - time - offset = UTC`.
         *
         * The fallible non-const version of this constructor is
         * [Offset.fromHours].
         *
         * # Panics
         *
         * This routine panics when the given number of hours is out of range.
         * Namely, `hours` must be in the range `- 25 ..= 25`.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.tz.Offset
         *
         * val o = Offset.constant(-5)
         * check(o.seconds() == -18000)
         * val o1 = Offset.constant(5)
         * check(o1.seconds() == 18000)
         * ```
         *
         * Alternatively, one can use the terser `jiff.tz.offset` free function:
         *
         * ```kotlin
         * import jiff.tz
         * import jiff.tz.offset
         *
         * val o = offset(-5)
         * check(o.seconds() == -18000)
         * val o1 = offset(5)
         * check(o1.seconds() == 18000)
         * ```
         */
        public fun constant(hours: Byte): Offset {
            if (!SpanZoneOffsetHours.contains(hours)) {
                error("invalid time zone offset hours")
            }
            return Offset.constantSeconds((hours.toInt()) * 60 * 60)
        }

        // This is currently unexported because I find the name too long and
        // very off-putting. I don't think non-hour offsets are used enough to
        // warrant its existence. And I think I'd rather `Offset.hms` be const and
        // exported instead of this monstrosity.

        /**
         * Creates a new time zone offset in a `const` context from a given number
         * of seconds.
         *
         * Negative offsets correspond to time zones west of the prime meridian,
         * while positive offsets correspond to time zones east of the prime
         * meridian. Equivalently, in all cases, `civil - time - offset = UTC`.
         *
         * The fallible non-const version of this constructor is
         * [Offset.fromSeconds].
         *
         * # Panics
         *
         * This routine panics when the given number of seconds is out of range.
         * The range corresponds to the offsets `- 25: 59: 59 ..= 25: 59: 59`. In units
         * of seconds, that corresponds to `- 93, 599 ..= 93, 599`.
         *
         * # Example
         *
         * ```ignore
         * use jiff.tz.Offset;
         *
         * let o = Offset.constantSeconds(-18_000);
         * assertEq(o.seconds(), -18_000);
         * let o = Offset.constantSeconds(18_000);
         * assertEq(o.seconds(), 18_000);
         * ```
         */
        public fun constantSeconds(seconds: Int): Offset {
            if (!SpanZoneOffset.contains(seconds)) {
                error("invalid time zone offset seconds")
            }
            return Offset(span = SpanZoneOffset.newUnchecked(seconds))
        }

        /**
         * Creates a new time zone offset from a given number of hours.
         *
         * Negative offsets correspond to time zones west of the prime meridian,
         * while positive offsets correspond to time zones east of the prime
         * meridian. Equivalently, in all cases, `civil - time - offset = UTC`.
         *
         * # Errors
         *
         * This routine returns an error when the given number of hours is out of
         * range. Namely, `hours` must be in the range `- 25 ..= 25`.
         *
         * # Example
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.tz.Offset
         *
         * val o = when (val tryResult = Offset.fromHours(-5)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(o.seconds() == -18000)
         * val o1 = when (val tryResult = Offset.fromHours(5)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(o1.seconds() == 18000)
         * return Result.Ok(Unit)
         * ```
         */
        public fun fromHours(hours: Byte): Result<Offset, Error> {
            val hours1 = when (val tryResult = SpanZoneOffsetHours.tryNew("offset-hours", hours)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Offset, Error>(tryResult.errValue()) }
            return Result.Ok<Offset, Error>(Offset.fromHoursRanged(hours1))
        }

        /**
         * Creates a new time zone offset in a `const` context from a given number
         * of seconds.
         *
         * Negative offsets correspond to time zones west of the prime meridian,
         * while positive offsets correspond to time zones east of the prime
         * meridian. Equivalently, in all cases, `civil - time - offset = UTC`.
         *
         * # Errors
         *
         * This routine returns an error when the given number of seconds is out
         * of range. The range corresponds to the offsets `- 25: 59: 59 ..= 25: 59: 59`.
         * In units of seconds, that corresponds to `- 93, 599 ..= 93, 599`.
         *
         * # Example
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.tz.Offset
         *
         * val o = when (val tryResult = Offset.fromSeconds(-18000)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(o.seconds() == -18000)
         * val o1 = when (val tryResult = Offset.fromSeconds(18000)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(o1.seconds() == 18000)
         * return Result.Ok(Unit)
         * ```
         */
        public fun fromSeconds(seconds: Int): Result<Offset, Error> {
            val seconds1 = when (val tryResult = SpanZoneOffset.tryNew("offset-seconds", seconds)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Offset, Error>(tryResult.errValue()) }
            return Result.Ok<Offset, Error>(Offset.fromSecondsRanged(seconds1))
        }

        public fun fromHoursRanged(hours: RInto<SpanZoneOffsetHours>): Offset {
            val hours1: SpanZoneOffset = hours.rinto().rinto()
            return Offset.fromSecondsRanged(hours1 * SECONDS_PER_HOUR)
        }

        public fun fromSecondsRanged(seconds: RInto<SpanZoneOffset>): Offset = Offset(span = seconds.rinto())

        public fun fromIoffsetConst(ioff: IOffset): Offset = Offset.fromSecondsUnchecked(ioff.second)

        public fun fromSecondsUnchecked(second: Int): Offset = Offset(span = SpanZoneOffset.newUnchecked(second))

        /**
         * Converts a `SignedDuration` to a time zone offset.
         *
         * If the signed duration has fractional seconds, then it is automatically
         * rounded to the nearest second. (Because an `Offset` has only second
         * precision.)
         *
         * # Errors
         *
         * This returns an error if the duration overflows the limits of an `Offset`.
         *
         * # Example
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.SignedDuration
         * import jiff.tz
         * import jiff.tz.Offset
         * import jiff.tz.offset
         *
         * val sdur = SignedDuration.fromSecs(-5 * 60 * 60)
         * val offset = when (val tryResult = Offset.tryFrom(sdur)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(offset == offset(-5))
         * // Sub-seconds results in rounded.
         * val sdur1 = SignedDuration.new(-5 * 60 * 60, -500000000)
         * val offset1 = when (val tryResult = Offset.tryFrom(sdur1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(offset1 == Offset.fromSeconds(-(5 * 60 * 60 + 1)).unwrap())
         * return Result.Ok(Unit)
         * ```
         */
        public fun tryFrom(sdur: SignedDuration): Result<Offset, Error> {
            var seconds = sdur.asSecs()
            val subsec = sdur.subsecNanos()
            if (subsec >= 500000000) {
                seconds = seconds.saturatingAdd(1L)
            } else if (subsec <= -500000000) {
                seconds = seconds.saturatingSub(1L)
            }
            val seconds1 =
                when (val tryResult = Int.tryFrom(seconds).mapErr({
                    err("`SignedDuration` of {sdur} overflows `Offset`")
                })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Offset, Error>(tryResult.errValue()) }
            return Offset.fromSeconds(seconds1).mapErr({ err("`SignedDuration` of {sdur} overflows `Offset`") })
        }
    }
}

/**
 * Options for [Offset.checkedAdd] and [Offset.checkedSub].
 *
 * This type provides a way to ergonomically add one of a few different
 * duration types to a [Offset].
 *
 * The main way to construct values of this type is with its `From` trait
 * implementations:
 *
 * * `From<Span> for OffsetArithmetic` adds (or subtracts) the given span to
 * the receiver offset.
 * * `From<SignedDuration> for OffsetArithmetic` adds (or subtracts)
 * the given signed duration to the receiver offset.
 * * `From<std.time.Duration> for OffsetArithmetic` adds (or subtracts)
 * the given unsigned duration to the receiver offset.
 *
 * # Example
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.core.time.Duration
 * import jiff.SignedDuration
 * import jiff.ToSpan
 * import jiff.tz.offset
 *
 * val off = offset(-10)
 * check(when (val tryResult = off.checkedAdd(11.hours())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == offset(1))
 * check(when (val tryResult = off.checkedAdd(SignedDuration.fromHours(11))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == offset(1))
 * check(when (val tryResult = off.checkedAdd(Duration.fromSecs(11 * 60 * 60))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == offset(1))
 * return Result.Ok(Unit)
 * ```
 */
public open class OffsetArithmetic(
    public var duration: Duration,
) {
    public open fun clone(): OffsetArithmetic = OffsetArithmetic(duration)

    public open fun checkedAdd(offset: Offset): Result<Offset, Error> {
        return when (val matchVal = when (val tryResult = this.duration.toSigned()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Offset, Error>(tryResult.errValue()) }) {
            is SDuration.Span -> {
                val (span) = matchVal
                offset.checkedAddSpan(span)
            }
            is SDuration.Absolute -> {
                val (sdur) = matchVal
                offset.checkedAddDuration(sdur)
            }
        }
    }

    public open fun checkedNeg(): Result<OffsetArithmetic, Error> {
        val duration = when (val tryResult = this.duration.checkedNeg()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<OffsetArithmetic, Error>(tryResult.errValue()) }
        return Result.Ok<OffsetArithmetic, Error>(OffsetArithmetic(duration = duration))
    }

    public open fun isNegative(): Boolean = this.duration.isNegative()

    public companion object {
        public fun from(span: Span): OffsetArithmetic {
            val duration = Duration.from(span)
            return OffsetArithmetic(duration = duration)
        }

        public fun from(sdur: SignedDuration): OffsetArithmetic {
            val duration = Duration.from(sdur)
            return OffsetArithmetic(duration = duration)
        }

        public fun from(udur: UnsignedDuration): OffsetArithmetic {
            val duration = Duration.from(udur)
            return OffsetArithmetic(duration = duration)
        }

        public fun fromSpan(span: Span): OffsetArithmetic = OffsetArithmetic.from(span)

        public fun fromSignedDuration(sdur: SignedDuration): OffsetArithmetic = OffsetArithmetic.from(sdur)

        public fun fromUnsignedDuration(udur: UnsignedDuration): OffsetArithmetic = OffsetArithmetic.from(udur)
    }
}

/**
 * Options for [Offset.round].
 *
 * This type provides a way to configure the rounding of an offset. This
 * includes setting the smallest unit (i.e., the unit to round), the rounding
 * increment and the rounding mode (e.g., "ceil" or "truncate").
 *
 * [Offset.round] accepts anything that implements
 * `Into<OffsetRound>`. There are a few key trait implementations that
 * make this convenient:
 *
 * * `From<Unit> for OffsetRound` will construct a rounding
 * configuration where the smallest unit is set to the one given.
 * * `From<(Unit, Long)> for OffsetRound` will construct a rounding
 * configuration where the smallest unit and the rounding increment are set to
 * the ones given.
 *
 * In order to set other options (like the rounding mode), one must explicitly
 * create a `OffsetRound` and pass it to `Offset.round`.
 *
 * # Example
 *
 * This example shows how to always round up to the nearest half-hour:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.RoundMode
 * import jiff.Unit
 * import jiff.tz.Offset
 * import jiff.tz.OffsetRound
 *
 * val offset = Offset.fromSeconds(4 * 60 * 60 + 17 * 60).unwrap()
 * val rounded = when (val tryResult = offset.round(OffsetRound.new().smallest(Unit.Minute).increment(30).mode(RoundMode.Expand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(rounded == Offset.fromSeconds(4 * 60 * 60 + 30 * 60).unwrap())
 * return Result.Ok(Unit)
 * ```
 */
public open class OffsetRound(
    public var value: SignedDurationRound,
) {
    public var field0: SignedDurationRound
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): OffsetRound = OffsetRound(value)

    /**
     * Set the smallest units allowed in the offset returned. These are the
     * units that the offset is rounded to.
     *
     * # Errors
     *
     * The unit must be [Unit.Hour], [Unit.Minute] or [Unit.Second].
     *
     * # Example
     *
     * A basic example that rounds to the nearest minute:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Unit
     * import jiff.tz.Offset
     *
     * val offset = Offset.fromSeconds(-(5 * 60 * 60 + 30)).unwrap()
     * check(when (val tryResult = offset.round(Unit.Hour)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == Offset.fromHours(-5).unwrap())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun smallest(unit: Unit): OffsetRound = OffsetRound(this.value.smallest(unit))

    /**
     * Set the rounding mode.
     *
     * This defaults to [RoundMode.HalfExpand], which makes rounding work
     * like how you were taught in school.
     *
     * # Example
     *
     * A basic example that rounds to the nearest hour, but changing its
     * rounding mode to truncation:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.Unit
     * import jiff.tz.Offset
     * import jiff.tz.OffsetRound
     *
     * val offset = Offset.fromSeconds(-(5 * 60 * 60 + 30 * 60)).unwrap()
     * check(when (val tryResult = offset.round(OffsetRound.new().smallest(Unit.Hour).mode(RoundMode.Trunc))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == Offset.fromHours(-5).unwrap())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun mode(mode: RoundMode): OffsetRound = OffsetRound(this.value.mode(mode))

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
     * after the smallest unit configured (and must not be equivalent to
     * it). For example, if the smallest unit is [Unit.Second], then
     * *some* of the valid values for the rounding increment are `1`, `2`,
     * `4`, `5`, `15` and `30`. Namely, any integer that divides evenly into
     * `60` seconds since there are `60` seconds in the next highest unit
     * (minutes).
     *
     * # Example
     *
     * This shows how to round an offset to the nearest 30 minute increment:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Unit
     * import jiff.tz.Offset
     *
     * val offset = Offset.fromSeconds(4 * 60 * 60 + 15 * 60).unwrap()
     * check(when (val tryResult = offset.round(Pair(Unit.Minute, 30))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == Offset.fromSeconds(4 * 60 * 60 + 30 * 60).unwrap())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun increment(increment: Long): OffsetRound = OffsetRound(this.value.increment(increment))

    /**
     * Does the actual offset rounding.
     */
    public open fun round(offset: Offset): Result<Offset, Error> {
        val smallest = this.value.getSmallest()
        if (!(Unit.Second <= smallest && smallest <= Unit.Hour)) {
            return err(err("rounding `Offset` failed because a unit of {plural} was provided, but offset rounding can only use hours, minutes or seconds", plural = smallest.plural()))
        }
        val roundedSdur = when (val tryResult = SignedDuration.from(offset).round(this.value)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Offset, Error>(tryResult.errValue()) }
        return Offset.tryFrom(roundedSdur).mapErr({
            err("rounding offset `{offset}` resulted in a duration of {rounded_sdur:?}, which overflows `Offset`")
        })
    }

    public companion object {
        /**
         * Create a new default configuration for rounding a time zone offset via
         * [Offset.round].
         *
         * The default configuration does no rounding.
         */
        public fun new(): OffsetRound = OffsetRound(SignedDurationRound.new().smallest(Unit.Second))

        public fun default(): OffsetRound = OffsetRound.new()

        public fun from(unit: Unit): OffsetRound = OffsetRound.default().smallest(unit)

        public fun from(tupleArg0: Pair<Unit, Long>): OffsetRound {
            val (unit, increment) = tupleArg0
            return OffsetRound.default().smallest(unit).increment(increment)
        }
    }
}

/**
 * Configuration for resolving disparities between an offset and a time zone.
 *
 * A conflict between an offset and a time zone most commonly appears in a
 * datetime string. For example, `2024 - 06 - 14T17: 30 - 05[America / NewYork]`
 * has a definitive inconsistency between the reported offset (`- 05`) and
 * the time zone (`America / NewYork`), because at this time in New York,
 * daylight saving time (DST) was in effect. In New York in the year 2024,
 * DST corresponded to the UTC offset `- 04`.
 *
 * Other conflict variations exist. For example, in 2019, Brazil abolished
 * DST completely. But if one were to create a datetime for 2020 in 2018, that
 * datetime in 2020 would reflect the DST rules as they exist in 2018. That
 * could in turn result in a datetime with an offset that is incorrect with
 * respect to the rules in 2019.
 *
 * For this reason, this crate exposes a few ways of resolving these
 * conflicts. It is most commonly used as configuration for parsing
 * [`Zoned`](Zoned) values via
 * [`fmt.temporal.DateTimeParser.offsetConflict`](fmt.temporal.DateTimeParser.offsetConflict). But this configuration can also be used directly via
 * [OffsetConflict.resolve].
 *
 * The default value is `OffsetConflict.Reject`, which results in an
 * error being returned if the offset and a time zone are not in agreement.
 * This is the default so that Jiff does not automatically make silent choices
 * about whether to prefer the time zone or the offset. The
 * [`fmt.temporal.DateTimeParser.parseZonedWith`](fmt.temporal.DateTimeParser.parseZonedWith)
 * documentation shows an example demonstrating its utility in the face
 * of changes in the law, such as the abolition of daylight saving time.
 * By rejecting such things, one can ensure that the original timestamp is
 * preserved or else an error occurs.
 *
 * This enum is non-exhaustive so that other forms of offset conflicts may be
 * added in semver compatible releases.
 *
 * # Example
 *
 * This example shows how to always use the time zone even if the offset is
 * wrong.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 * import jiff.tz
 * import jiff.tz.OffsetConflict
 * import jiff.tz.db
 * import jiff.tz.offset
 *
 * val dt = date(2024, 6, 14).at(17, 30, 0, 0)
 * val offset = offset(-5)
 * // wrong! should be -4
 * val newyork = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * // The default conflict resolution, `Reject`, will error.
 * val result = OffsetConflict.Reject.resolve(dt, offset, newyork.clone())
 * check(result.isErr())
 * // But we can change it to always prefer the time zone.
 * val zdt = when (val tryResult = when (val tryResult = OffsetConflict.AlwaysTimeZone.resolve(dt, offset, newyork.clone())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.unambiguous()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(zdt.datetime() == date(2024, 6, 14).at(17, 30, 0, 0))
 * // The offset has been corrected automatically.
 * check(zdt.offset() == offset(-4))
 * return Result.Ok(Unit)
 * ```
 *
 * # Example: parsing
 *
 * This example shows how to set the offset conflict resolution configuration
 * while parsing a [`Zoned`](Zoned) datetime. In this example, we
 * always prefer the offset, even if it conflicts with the time zone.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 * import jiff.fmt.temporal.DateTimeParser
 * import jiff.tz
 * import jiff.tz.OffsetConflict
 * import jiff.tz.offset
 *
 * var PARSER: DateTimeParser = DateTimeParser.new().offsetConflict(OffsetConflict.AlwaysOffset)
 * val zdt = when (val tryResult = PARSER.parseZoned("2024-06-14T17:30-05[America/NewYork]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * // The time *and* offset have been corrected. The offset given was invalid,
 * // so it cannot be kept, but the timestamp returned is equivalent to
 * // `2024 - 06 - 14T17: 30 - 05`. It is just adjusted automatically to be correct
 * // in the `America / NewYork` time zone.
 * check(zdt.datetime() == date(2024, 6, 14).at(18, 30, 0, 0))
 * check(zdt.offset() == offset(-4))
 * return Result.Ok(Unit)
 * ```
 */
public sealed class OffsetConflict {
    /**
     * When the offset and time zone are in conflict, this will always use
     * the offset to interpret the date time.
     *
     * When resolving to a [AmbiguousZoned], the time zone attached
     * to the timestamp will still be the same as the time zone given. The
     * difference here is that the offset will be adjusted such that it is
     * correct for the given time zone. However, the timestamp itself will
     * always match the datetime and offset given (and which is always
     * unambiguous).
     *
     * Basically, you should use this option when you want to keep the exact
     * time unchanged (as indicated by the datetime and offset), even if it
     * means a change to civil time.
     */
    public data object AlwaysOffset : OffsetConflict()
    /**
     * When the offset and time zone are in conflict, this will always use
     * the time zone to interpret the date time.
     *
     * When resolving to an [AmbiguousZoned], the offset attached to the
     * timestamp will always be determined by only looking at the time zone.
     * This in turn implies that the timestamp returned could be ambiguous,
     * since this conflict resolution strategy specifically ignores the
     * offset. (And, we're only at this point because the offset is not
     * possible for the given time zone, so it can't be used in concert with
     * the time zone anyway.) This is unlike the `AlwaysOffset` strategy where
     * the timestamp returned is guaranteed to be unambiguous.
     *
     * You should use this option when you want to keep the civil time
     * unchanged even if it means a change to the exact time.
     */
    public data object AlwaysTimeZone : OffsetConflict()
    /**
     * Always attempt to use the offset to resolve a datetime to a timestamp,
     * unless the offset is invalid for the provided time zone. In that case,
     * use the time zone. When the time zone is used, it's possible for an
     * ambiguous datetime to be returned.
     *
     * See [`ZonedWith.offsetConflict`](ZonedWith.offsetConflict)
     * for an example of when this strategy is useful.
     */
    public data object PreferOffset : OffsetConflict()
    /**
     * When the offset and time zone are in conflict, this strategy always
     * results in conflict resolution returning an error.
     *
     * This is the default since a conflict between the offset and the time
     * zone usually implies an invalid datetime in some way.
     */
    public data object Reject : OffsetConflict()

    private fun kmDiscriminant(): Int =
        when (this) {
        AlwaysOffset -> 0
        AlwaysTimeZone -> 1
        PreferOffset -> 2
        Reject -> 3
        }

    public fun toByte(): Byte = kmDiscriminant().toByte()

    public fun toUByte(): UByte = kmDiscriminant().toUByte()

    public fun toShort(): Short = kmDiscriminant().toShort()

    public fun toUShort(): UShort = kmDiscriminant().toUShort()

    public fun toInt(): Int = kmDiscriminant()

    public fun toUInt(): UInt = kmDiscriminant().toUInt()

    public fun toLong(): Long = kmDiscriminant().toLong()

    public fun toULong(): ULong = kmDiscriminant().toULong()

    /**
     * Resolve a potential conflict between an [Offset] and a [TimeZone].
     *
     * # Errors
     *
     * This returns an error if this would have returned a timestamp outside
     * of its minimum and maximum values.
     *
     * This can also return an error when using the [OffsetConflict.Reject]
     * strategy. Namely, when using the `Reject` strategy, any offset that is
     * not compatible with the given datetime and time zone will always result
     * in an error.
     *
     * # Example
     *
     * This example shows how each of the different conflict resolution
     * strategies are applied.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.OffsetConflict
     * import jiff.tz.db
     * import jiff.tz.offset
     *
     * val dt = date(2024, 6, 14).at(17, 30, 0, 0)
     * val offset = offset(-5)
     * // wrong! should be -4
     * val newyork = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Here, we use the offset and ignore the time zone.
     * val zdt = when (val tryResult = when (val tryResult = OffsetConflict.AlwaysOffset.resolve(dt, offset, newyork.clone())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.unambiguous()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // The datetime (and offset) have been corrected automatically
     * // and the resulting Zoned instant corresponds precisely to
     * // `2024 - 06 - 14T17: 30 - 05[UTC]`.
     * check(zdt.toString() == "2024-06-14T18:30:00-04:00[America/NewYork]")
     * // Here, we use the time zone and ignore the offset.
     * val zdt1 = when (val tryResult = when (val tryResult = OffsetConflict.AlwaysTimeZone.resolve(dt, offset, newyork.clone())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.unambiguous()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // The offset has been corrected automatically and the resulting
     * // Zoned instant corresponds precisely to `2024 - 06 - 14T17: 30 - 04[UTC]`.
     * // Notice how the civil time remains the same, but the exact instant
     * // has changed!
     * check(zdt1.toString() == "2024-06-14T17:30:00-04:00[America/NewYork]")
     * // Here, we prefer the offset, but fall back to the time zone.
     * // In this example, it has the same behavior as `AlwaysTimeZone`.
     * val zdt2 = when (val tryResult = when (val tryResult = OffsetConflict.PreferOffset.resolve(dt, offset, newyork.clone())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.unambiguous()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.toString() == "2024-06-14T17:30:00-04:00[America/NewYork]")
     * // The default conflict resolution, `Reject`, will error.
     * val result = OffsetConflict.Reject.resolve(dt, offset, newyork.clone())
     * check(result.isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun resolve(dt: DateTime, offset: Offset, tz: TimeZone): Result<AmbiguousZoned, Error> = this.resolveWith(dt, offset, tz, { off1, off2 -> off1 == off2 })

    /**
     * Resolve a potential conflict between an [Offset] and a [TimeZone]
     * using the given definition of equality for an `Offset`.
     *
     * The equality predicate is always given a pair of offsets where the
     * first is the offset given to `resolveWith` and the second is the
     * offset found in the `TimeZone`.
     *
     * # Errors
     *
     * This returns an error if this would have returned a timestamp outside
     * of its minimum and maximum values.
     *
     * This can also return an error when using the [OffsetConflict.Reject]
     * strategy. Namely, when using the `Reject` strategy, any offset that is
     * not compatible with the given datetime and time zone will always result
     * in an error.
     *
     * # Example
     *
     * Unlike [OffsetConflict.resolve], this routine permits overriding
     * the definition of equality used for comparing offsets. In
     * `OffsetConflict.resolve`, exact equality is used. This can be
     * troublesome in some cases when a time zone has an offset with
     * fractional minutes, such as `Africa / Monrovia` before 1972.
     *
     * Because RFC 3339 and RFC 9557 do not support time zone offsets
     * with fractional minutes, Jiff will serialize offsets with
     * fractional minutes by rounding to the nearest minute. This
     * will result in a different offset than what is actually
     * used in the time zone. Parsing this _should_ succeed, but
     * if exact offset equality is used, it won't. This is why a
     * [`fmt.temporal.DateTimeParser`](fmt.temporal.DateTimeParser)
     * uses this routine with offset equality that rounds offsets to the
     * nearest minute before comparison.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Unit
     * import jiff.civil.date
     * import jiff.tz.Offset
     * import jiff.tz.OffsetConflict
     * import jiff.tz.TimeZone
     *
     * val dt = date(1968, 2, 1).at(23, 15, 0, 0)
     * val offset = Offset.fromSeconds(-(44 * 60 + 30)).unwrap()
     * val zdt = when (val tryResult = dt.inTz("Africa/Monrovia")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.offset() == offset)
     * // Notice that the offset has been rounded!
     * check(zdt.toString() == "1968-02-01T23:15:00-00:45[Africa/Monrovia]")
     * // Now imagine parsing extracts the civil datetime, the offset and
     * // the time zone, and then naively does exact offset comparison:
     * val tz = when (val tryResult = TimeZone.get("Africa/Monrovia")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // This is the parsed offset, which won't precisely match the actual
     * // offset used by `Africa / Monrovia` at this time.
     * val offset1 = Offset.fromSeconds(-45 * 60).unwrap()
     * val result = OffsetConflict.Reject.resolve(dt, offset1, tz.clone())
     * check(result.unwrapErr().toString() == "datetime 1968-02-01T23:15:00 could not resolve to a timestamp since `reject` conflict resolution was chosen, and because datetime has offset -00:45, but the time zone Africa/Monrovia for the given datetime unambiguously has offset -00:44:30")
     * val isEqual = { parsed: Offset, candidate: Offset ->
     *     parsed == candidate || candidate.round(Unit.Minute).mapOr(parsed == candidate, { candidate1 -> parsed == candidate1 })
     * }
     * val zdt1 = when (val tryResult = when (val tryResult = OffsetConflict.Reject.resolveWith(dt, offset1, tz.clone(), isEqual)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.unambiguous()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Notice that the offset is the actual offset from the time zone:
     * check(zdt1.offset() == Offset.fromSeconds(-(44 * 60 + 30)).unwrap())
     * // But when we serialize, the offset gets rounded. If we didn't
     * // do this, we'd risk the datetime not being parsable by other
     * // implementations since RFC 3339 and RFC 9557 don't support fractional
     * // minutes in the offset.
     * check(zdt1.toString() == "1968-02-01T23:15:00-00:45[Africa/Monrovia]")
     * return Result.Ok(Unit)
     * ```
     *
     * And indeed, notice that parsing uses this same kind of offset equality
     * to permit zoned datetimes whose offsets would be equivalent after
     * rounding:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Zoned
     * import jiff.tz.Offset
     *
     * val zdt: Zoned = when (val tryResult = "1968-02-01T23:15:00-00:45[Africa/Monrovia]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // As above, notice that even though we parsed `- 00: 45` as the
     * // offset, the actual offset of our zoned datetime is the correct
     * // one from the time zone.
     * check(zdt.offset() == Offset.fromSeconds(-(44 * 60 + 30)).unwrap())
     * // And similarly, re-serializing it results in rounding the offset
     * // again for compatibility with RFC 3339 and RFC 9557.
     * check(zdt.toString() == "1968-02-01T23:15:00-00:45[Africa/Monrovia]")
     * // And we also support parsing the actual fractional minute offset
     * // as well:
     * val zdt1: Zoned = when (val tryResult = "1968-02-01T23:15:00-00:44:30[Africa/Monrovia]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.offset() == Offset.fromSeconds(-(44 * 60 + 30)).unwrap())
     * check(zdt1.toString() == "1968-02-01T23:15:00-00:45[Africa/Monrovia]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun resolveWith(dt: DateTime, offset: Offset, tz: TimeZone, isEqual: (Offset, Offset) -> Boolean): Result<AmbiguousZoned, Error> =
        when (this) {
            // In this case, we ignore any TZ annotation (although still
            // require that it exists) and always use the provided offset.
            OffsetConflict.AlwaysOffset -> {
                val kind = AmbiguousOffset.Unambiguous(offset = offset)
                Result.Ok<AmbiguousZoned, Error>(AmbiguousTimestamp.new(dt, kind).intoAmbiguousZoned(tz))
            }
            // In this case, we ignore any provided offset and always use the
            // time zone annotation.
            OffsetConflict.AlwaysTimeZone -> Result.Ok<AmbiguousZoned, Error>(tz.intoAmbiguousZoned(dt))
            // In this case, we use the offset if it's correct, but otherwise
            // fall back to the time zone annotation if it's not.
            OffsetConflict.PreferOffset -> Result.Ok<AmbiguousZoned, Error>(OffsetConflict.resolveViaPrefer(dt, offset, tz, isEqual))
            // In this case, if the offset isn't possible for the provided time
            // zone annotation, then we return an error.
            OffsetConflict.Reject -> {
                OffsetConflict.resolveViaReject(dt, offset, tz, isEqual)
            }
        }

    public companion object {
        /**
         * Given a parsed datetime, a parsed offset and a parsed time zone, this
         * attempts to resolve the datetime to a particular instant based on the
         * `prefer` strategy.
         *
         * In the `prefer` strategy, we prefer to use the parsed offset to resolve
         * any ambiguity in the parsed datetime and time zone, but only if the
         * parsed offset is valid for the parsed datetime and time zone. If the
         * parsed offset isn't valid, then it is ignored. In the case where it is
         * ignored, it is possible for an ambiguous instant to be returned.
         */
        public fun resolveViaPrefer(dt: DateTime, given: Offset, tz: TimeZone, isEqual: (Offset, Offset) -> Boolean): AmbiguousZoned {
            val amb = tz.toAmbiguousTimestamp(dt)
            return run {
                val matchVal = amb.offset()
                when {
                    // We only look for folds because we consider all offsets for gaps
                    // to be invalid. Which is consistent with how they're treated as
                    // `OffsetConflict.Reject`. Thus, like any other invalid offset,
                    // we fallback to disambiguation (which is handled by the caller).
                    matchVal is AmbiguousOffset.Fold && (isEqual(given, matchVal.before) || isEqual(given, matchVal.after)) -> {
                        val kind = Unambiguous(offset = given)
                        AmbiguousTimestamp.new(dt, kind)
                    }
                    else -> amb
                }
            }.intoAmbiguousZoned(tz)
        }

        /**
         * Given a parsed datetime, a parsed offset and a parsed time zone, this
         * attempts to resolve the datetime to a particular instant based on the
         * `reject` strategy.
         *
         * That is, if the offset is not possibly valid for the given datetime and
         * time zone, then this returns an error.
         *
         * This guarantees that on success, an unambiguous timestamp is returned.
         * This occurs because if the datetime is ambiguous for the given time
         * zone, then the parsed offset either matches one of the possible offsets
         * (and thus provides an unambiguous choice), or it doesn't and an error
         * is returned.
         */
        public fun resolveViaReject(dt: DateTime, given: Offset, tz: TimeZone, isEqual: (Offset, Offset) -> Boolean): Result<AmbiguousZoned, Error> {
            val amb = tz.toAmbiguousTimestamp(dt)
            return run {
                val matchVal = amb.offset()
                when {
                    matchVal is AmbiguousOffset.Unambiguous && !isEqual(given, matchVal.offset) -> {
                        val offset = matchVal.offset
                        err(err("datetime {dt} could not resolve to a timestamp since 'reject' conflict resolution was chosen, and because datetime has offset {given}, but the time zone {tzname} for the given datetime unambiguously has offset {offset}", tzname = tz.diagnosticName()))
                    }
                    matchVal is AmbiguousOffset.Unambiguous -> Result.Ok<AmbiguousZoned, Error>(amb.intoAmbiguousZoned(tz))
                    matchVal is AmbiguousOffset.Gap -> {
                        val before = matchVal.before
                        val after = matchVal.after
                        // In `jiff 0.1`, we reported an error when we found a gap
                        // where neither offset matched what was given. But now we
                        // report an error whenever we find a gap, as we consider
                        // all offsets to be invalid for the gap. This now matches
                        // Temporal's behavior which I think is more consistent. And in
                        // particular, this makes it more consistent with the behavior
                        // of `PreferOffset` when a gap is found (which was also
                        // changed to treat all offsets in a gap as invalid).
                        //
                        // Ref: https://github.com/tc39/proposal-temporal/issues/2892
                        err(err("datetime {dt} could not resolve to timestamp since 'reject' conflict resolution was chosen, and because datetime has offset {given}, but the time zone {tzname} for the given datetime falls in a gap (between offsets {before} and {after}), and all offsets for a gap are regarded as invalid", tzname = tz.diagnosticName()))
                    }
                    matchVal is AmbiguousOffset.Fold && !isEqual(given, matchVal.before) && !isEqual(given, matchVal.after) -> {
                        val before1 = matchVal.before
                        val after1 = matchVal.after
                        err(err("datetime {dt} could not resolve to timestamp since 'reject' conflict resolution was chosen, and because datetime has offset {given}, but the time zone {tzname} for the given datetime falls in a fold between offsets {before} and {after}, neither of which match the offset", tzname = tz.diagnosticName()))
                    }
                    else -> {
                        val kind = Unambiguous(offset = given)
                        Result.Ok<AmbiguousZoned, Error>(AmbiguousTimestamp.new(dt, kind).intoAmbiguousZoned(tz))
                    }
                }
            }
        }
    }
}
