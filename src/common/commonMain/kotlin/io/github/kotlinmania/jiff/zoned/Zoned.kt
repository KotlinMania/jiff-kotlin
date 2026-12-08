// port-lint: source zoned.rs
package io.github.kotlinmania.jiff.zoned

import io.github.kotlinmania.jiff.civil.Era
import io.github.kotlinmania.jiff.civil.date.Date
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.civil.datetime.DateTimeRound
import io.github.kotlinmania.jiff.civil.datetime.DateTimeWith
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
import io.github.kotlinmania.jiff.fmt.temporal.DateTimePrinter
import io.github.kotlinmania.jiff.signedduration.SignedDuration
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.SpanRound
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.ambiguous.AmbiguousOffset
import io.github.kotlinmania.jiff.tz.ambiguous.Disambiguation
import io.github.kotlinmania.jiff.tz.db.db
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.tz.offset.OffsetConflict
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.rangeint.Ri64
import io.github.kotlinmania.jiff.util.round.mode.RoundMode
import io.github.kotlinmania.jiff.util.t.SpanDays
import io.github.kotlinmania.jiff.util.t.ZonedDayNanoseconds
import io.github.kotlinmania.jiff.util.t.c
import io.github.kotlinmania.jiff.util.t.sign
import io.github.kotlinmania.rustlang.core.clone.clone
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
import io.github.kotlinmania.rustlang.core.num.saturatingAdd
import io.github.kotlinmania.rustlang.core.ops.arith.Add
import io.github.kotlinmania.rustlang.core.ops.arith.AddAssign
import io.github.kotlinmania.rustlang.core.ops.arith.Sub
import io.github.kotlinmania.rustlang.core.ops.arith.SubAssign
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.time.Duration as UnsignedDuration

/**
 * A time zone aware instant in time.
 *
 * A `Zoned` value can be thought of as the combination of following types,
 * all rolled into one:
 *
 * * A [Timestamp] for indicating the precise instant in time.
 * * A [DateTime] for indicating the "civil" calendar date and clock time.
 * * A [TimeZone] for indicating how to apply time zone transitions while
 * performing arithmetic.
 *
 * In particular, a `Zoned` is specifically designed for dealing with
 * datetimes in a time zone aware manner. Here are some highlights:
 *
 * * Arithmetic automatically adjusts for daylight saving time (DST), using
 * the rules defined by [RFC 5545].
 * * Creating new `Zoned` values from other `Zoned` values via [Zoned.with]
 * by changing clock time (e.g., `02: 30`) can do so without worrying that the
 * time will be invalid due to DST transitions.
 * * An approximate superset of the [DateTime] API is offered on `Zoned`,
 * but where each of its operations take time zone into account when
 * appropriate. For example, [DateTime.startOfDay] always returns a
 * datetime set to midnight, but [Zoned.startOfDay] returns the first
 * instant of a day, which might not be midnight if there is a time zone
 * transition at midnight.
 * * When using a `Zoned`, it is easy to switch between civil datetime (the
 * day you see on the calendar and the time you see on the clock) and Unix
 * time (a precise instant in time). Indeed, a `Zoned` can be losslessy
 * converted to any other datetime type in this crate: [Timestamp],
 * [DateTime], [Date] and [Time].
 * * A `Zoned` value can be losslessly serialized and deserialized, via
 * [serde], by adhering to [RFC 8536]. An example of a serialized zoned
 * datetime is `2024 - 07 - 04T08: 39: 00 - 04: 00[America / NewYork]`.
 * * Since a `Zoned` stores a [TimeZone] itself, multiple time zone aware
 * operations can be chained together without repeatedly specifying the time
 * zone.
 *
 * [RFC 5545]: https://datatracker.ietf.org/doc/html/rfc5545
 * [RFC 8536]: https://datatracker.ietf.org/doc/html/rfc8536
 * [serde]: https://serde.rs/
 *
 * # Parsing and printing
 *
 * The `Zoned` type provides convenient trait implementations of
 * [std.str.FromStr] and [std.fmt.Display]:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Zoned
 * import jiff.tz.offset
 *
 * val zdt: Zoned = when (val tryResult = "2024-06-19 15:22[America/NewYork]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * // Notice that the second component and the offset have both been added.
 * check(zdt.toString() == "2024-06-19T15:22:00-04:00[America/NewYork]")
 * // While in the above case the datetime is unambiguous, in some cases, it
 * // can be ambiguous. In these cases, an offset is required to correctly
 * // roundtrip a zoned datetime. For example, on 2024-11-03 in New York, the
 * // 1 o'clock hour was repeated twice, corresponding to the end of daylight
 * // saving time.
 * //
 * // So because of the ambiguity, this time could be in offset -04 (the first
 * // time 1 o'clock is on the clock) or it could be -05 (the second time
 * // 1 o'clock is on the clock, corresponding to the end of DST).
 * //
 * // By default, parsing uses a "compatible" strategy for resolving all cases
 * // of ambiguity: in forward transitions (gaps), the later time is selected.
 * // And in backward transitions (folds), the earlier time is selected.
 * val zdt1: Zoned = when (val tryResult = "2024-11-03 01:30[America/NewYork]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * // As we can see, since this was a fold, the earlier time was selected
 * // because the -04 offset is the first time 1 o'clock appears on the clock.
 * check(zdt1.toString() == "2024-11-03T01:30:00-04:00[America/NewYork]")
 * // But if we changed the offset and re-serialized, the only thing that
 * // changes is, indeed, the offset. This demonstrates that the offset is
 * // key to ensuring lossless serialization.
 * val zdt2 = when (val tryResult = zdt1.with().offset(offset(-5)).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(zdt2.toString() == "2024-11-03T01:30:00-05:00[America/NewYork]")
 * return Result.Ok(Unit)
 * ```
 *
 * A `Zoned` can also be parsed from just a time zone aware date (but the
 * time zone annotation is still required). In this case, the time is set to
 * midnight:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Zoned
 *
 * val zdt: Zoned = when (val tryResult = "2024-06-19[America/NewYork]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(zdt.toString() == "2024-06-19T00:00:00-04:00[America/NewYork]")
 * // ... although it isn't always midnight, in the case of a time zone
 * // transition at midnight!
 * val zdt1: Zoned = when (val tryResult = "2015-10-18[America/SaoPaulo]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(zdt1.toString() == "2015-10-18T01:00:00-02:00[America/SaoPaulo]")
 * return Result.Ok(Unit)
 * ```
 *
 * For more information on the specific format supported, see the
 * [`fmt.temporal`](fmt.temporal) module documentation.
 *
 * # Leap seconds
 *
 * Jiff does not support leap seconds. Jiff behaves as if they don't exist.
 * The only exception is that if one parses a datetime with a second component
 * of `60`, then it is automatically constrained to `59`:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Zoned
 * import jiff.civil.date
 *
 * val zdt: Zoned = when (val tryResult = "2016-12-31 23:59:60[Australia/Tasmania]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(zdt.datetime() == date(2016, 12, 31).at(23, 59, 59, 0))
 * return Result.Ok(Unit)
 * ```
 *
 * # Comparisons
 *
 * The `Zoned` type provides both `Eq` and `Ord` trait implementations to
 * facilitate easy comparisons. When a zoned datetime `zdt1` occurs before a
 * zoned datetime `zdt2`, then `zdt1<zdt2`. For example:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 *
 * val zdt1 = when (val tryResult = date(2024, 3, 11).at(1, 25, 15, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val zdt2 = when (val tryResult = date(2025, 1, 31).at(0, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(zdt1 < zdt2)
 * return Result.Ok(Unit)
 * ```
 *
 * Note that `Zoned` comparisons only consider the precise instant in time.
 * The civil datetime or even the time zone are completely ignored. So it's
 * possible for a zoned datetime to be less than another even if it's civil
 * datetime is bigger:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 *
 * val zdt1 = when (val tryResult = date(2024, 7, 4).at(12, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val zdt2 = when (val tryResult = date(2024, 7, 4).at(11, 0, 0, 0).inTz("America/LosAngeles")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(zdt1 < zdt2)
 * // But if we only compare civil datetime, the result is flipped:
 * check(zdt1.datetime() > zdt2.datetime())
 * return Result.Ok(Unit)
 * ```
 *
 * The same applies for equality as well. Two `Zoned` values are equal, even
 * if they have different time zones, when the instant in time is identical:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 *
 * val zdt1 = when (val tryResult = date(2024, 7, 4).at(12, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val zdt2 = when (val tryResult = date(2024, 7, 4).at(9, 0, 0, 0).inTz("America/LosAngeles")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(zdt1 == zdt2)
 * return Result.Ok(Unit)
 * ```
 *
 * (Note that this is diifferent from
 * [Temporal's `ZonedDateTime.equals`][temporal-equals] comparison, which will
 * take time zone into account for equality. This is because `Eq` and `Ord`
 * trait implementations must be consistent in Rust. If you need Temporal's
 * behavior, then use `zdt1 == zdt2 && zdt1.timeZone() == zdt2.timeZone()`.)
 *
 * [temporal-equals]: https://tc39.es/proposal-temporal/docs/zoneddatetime.html#equals
 *
 * # Arithmetic
 *
 * This type provides routines for adding and subtracting spans of time, as
 * well as computing the span of time between two `Zoned` values. These
 * operations take time zones into account.
 *
 * For adding or subtracting spans of time, one can use any of the following
 * routines:
 *
 * * [Zoned.checkedAdd] or [Zoned.checkedSub] for checked
 * arithmetic.
 * * [Zoned.saturatingAdd] or [Zoned.saturatingSub] for
 * saturating arithmetic.
 *
 * Additionally, checked arithmetic is available via the `Add` and `Sub`
 * trait implementations. When the result overflows, a panic occurs.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.ToSpan
 * import jiff.civil.date
 *
 * val start = when (val tryResult = date(2024, 2, 25).at(15, 45, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * // `Zoned` doesn't implement `Copy`, so we use `start` instead of `start`.
 * val oneWeekLater = start + 1.weeks()
 * check(oneWeekLater.datetime() == date(2024, 3, 3).at(15, 45, 0, 0))
 * return Result.Ok(Unit)
 * ```
 *
 * One can compute the span of time between two zoned datetimes using either
 * [Zoned.until] or [Zoned.since]. It's also possible to subtract
 * two `Zoned` values directly via a `Sub` trait implementation:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.ToSpan
 * import jiff.civil.date
 *
 * val zdt1 = when (val tryResult = date(2024, 5, 3).at(23, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val zdt2 = when (val tryResult = date(2024, 2, 25).at(7, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(zdt1 - zdt2 == 1647.hours().minutes(30).fieldwise())
 * return Result.Ok(Unit)
 * ```
 *
 * The `until` and `since` APIs are polymorphic and allow re-balancing and
 * rounding the span returned. For example, the default largest unit is hours
 * (as exemplified above), but we can ask for bigger units:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.ToSpan
 * import jiff.Unit
 * import jiff.civil.date
 *
 * val zdt1 = when (val tryResult = date(2024, 5, 3).at(23, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val zdt2 = when (val tryResult = date(2024, 2, 25).at(7, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = zdt1.since(Pair(Unit.Year, zdt2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 2.months().days(7).hours(16).minutes(30).fieldwise())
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
 * import jiff.ZonedDifference
 * import jiff.civil.date
 *
 * val zdt1 = when (val tryResult = date(2024, 5, 3).at(23, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val zdt2 = when (val tryResult = date(2024, 2, 25).at(7, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = zdt1.since(ZonedDifference.new(zdt2).smallest(Unit.Day).largest(Unit.Year))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 2.months().days(7).fieldwise())
 * // `ZonedDifference` uses truncation as a rounding mode by default,
 * // but you can set the rounding mode to break ties away from zero:
 * check(when (val tryResult = zdt1.since(ZonedDifference.new(zdt2).smallest(Unit.Day).largest(Unit.Year).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 2.months().days(8).fieldwise())
 * return Result.Ok(Unit)
 * ```
 *
 * # Rounding
 *
 * A `Zoned` can be rounded based on a [ZonedRound] configuration of
 * smallest units, rounding increment and rounding mode. Here's an example
 * showing how to round to the nearest third hour:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Unit
 * import jiff.ZonedRound
 * import jiff.civil.date
 *
 * val zdt = when (val tryResult = date(2024, 6, 19).at(16, 27, 29, 999999999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = zdt.round(ZonedRound.new().smallest(Unit.Hour).increment(3))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 6, 19).at(15, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * // Or alternatively, make use of the `From<(Unit, Long)> for ZonedRound`
 * // trait implementation:
 * check(when (val tryResult = zdt.round(Pair(Unit.Hour, 3))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 6, 19).at(15, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * return Result.Ok(Unit)
 * ```
 *
 * See [Zoned.round] for more details.
 */
public open class Zoned(
    public var inner: ZonedInner,
) : Add<Span, Zoned>, AddAssign<Span>, Sub<Span, Zoned>, SubAssign<Span> {
    public open fun clone(): Zoned = Zoned(inner)

    /**
     * Create a builder for constructing a new `DateTime` from the fields of
     * this datetime.
     *
     * See the methods on [ZonedWith] for the different ways one can set
     * the fields of a new `Zoned`.
     *
     * Note that this doesn't support changing the time zone. If you want a
     * `Zoned` value of the same instant but in a different time zone, use
     * [Zoned.inTz] or [Zoned.withTimeZone]. If you want a `Zoned`
     * value of the same civil datetime (assuming it isn't ambiguous) but in
     * a different time zone, then use [Zoned.datetime] followed by
     * [DateTime.inTz] or [DateTime.toZoned].
     *
     * # Example
     *
     * The builder ensures one can chain together the individual components
     * of a zoned datetime without it failing at an intermediate step. For
     * example, if you had a date of `2024 - 10 - 31T00: 00: 00[America / NewYork]`
     * and wanted to change both the day and the month, and each setting was
     * validated independent of the other, you would need to be careful to set
     * the day first and then the month. In some cases, you would need to set
     * the month first and then the day!
     *
     * But with the builder, you can set values in any order:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt1 = when (val tryResult = date(2024, 10, 31).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = zdt1.with().month(11).day(30).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2 == when (val tryResult = date(2024, 11, 30).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * val zdt11 = when (val tryResult = date(2024, 4, 30).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt21 = when (val tryResult = zdt11.with().day(31).month(7).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt21 == when (val tryResult = date(2024, 7, 31).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun with(): ZonedWith = ZonedWith.new(this.clone())

    /**
     * Return a new zoned datetime with precisely the same instant in a
     * different time zone.
     *
     * The zoned datetime returned is guaranteed to have an equivalent
     * [Timestamp]. However, its civil [DateTime] may be different.
     *
     * # Example: What was the civil time in New York when World War 1 ended?
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz.TimeZone
     *
     * val from = when (val tryResult = TimeZone.get("Europe/Paris")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val to = when (val tryResult = TimeZone.get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt1 = when (val tryResult = date(1918, 11, 11).at(11, 0, 0, 0).toZoned(from)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Switch zdt1 to a different time zone, but keeping the same instant
     * // in time. The civil time changes, but not the instant!
     * val zdt2 = zdt1.withTimeZone(to)
     * check(zdt2.toString() == "1918-11-11T06:00:00-05:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun withTimeZone(timeZone: TimeZone): Zoned = Zoned.new(this.timestamp(), timeZone)

    /**
     * Return a new zoned datetime with precisely the same instant in a
     * different time zone.
     *
     * The zoned datetime returned is guaranteed to have an equivalent
     * [Timestamp]. However, its civil [DateTime] may be different.
     *
     * The name given is resolved to a [TimeZone] by using the default
     * [`TimeZoneDatabase`](tz.TimeZoneDatabase) created by
     * [`tz.db`](tz.db). Indeed, this is a convenience function for
     * [DateTime.toZoned] where the time zone database lookup is done
     * automatically.
     *
     * # Errors
     *
     * This returns an error when the given time zone name could not be found
     * in the default time zone database.
     *
     * # Example: What was the civil time in New York when World War 1 ended?
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt1 = when (val tryResult = date(1918, 11, 11).at(11, 0, 0, 0).inTz("Europe/Paris")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Switch zdt1 to a different time zone, but keeping the same instant
     * // in time. The civil time changes, but not the instant!
     * val zdt2 = when (val tryResult = zdt1.inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.toString() == "1918-11-11T06:00:00-05:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun inTz(name: String): Result<Zoned, Error> {
        val tz = when (val tryResult = db().get(name)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        return Result.Ok<Zoned, Error>(this.withTimeZone(tz))
    }

    /**
     * Returns the time zone attached to this [Zoned] value.
     *
     * A time zone is more than just an offset. A time zone is a series of
     * rules for determining the civil time for a corresponding instant.
     * Indeed, a zoned datetime uses its time zone to perform zone-aware
     * arithmetic, rounding and serialization.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Zoned
     *
     * val zdt: Zoned = when (val tryResult = "2024-07-03 14:31[america/newYork]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.timeZone().ianaName() == "America/NewYork")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun timeZone(): TimeZone = this.inner.timeZone

    /**
     * Returns the year for this zoned datetime.
     *
     * The value returned is guaranteed to be in the range `- 9999 ..= 9999`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt1 = when (val tryResult = date(2024, 3, 9).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.year() == 2024)
     * val zdt2 = when (val tryResult = date(-2024, 3, 9).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.year() == -2024)
     * val zdt3 = when (val tryResult = date(0, 3, 9).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt3.year() == 0)
     * return Result.Ok(Unit)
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
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Era
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 10, 3).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.eraYear() == Pair(2024, Era.CE))
     * val zdt1 = when (val tryResult = date(1, 10, 3).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.eraYear() == Pair(1, Era.CE))
     * val zdt2 = when (val tryResult = date(0, 10, 3).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.eraYear() == Pair(1, Era.BCE))
     * val zdt3 = when (val tryResult = date(-1, 10, 3).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt3.eraYear() == Pair(2, Era.BCE))
     * val zdt4 = when (val tryResult = date(-10, 10, 3).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt4.eraYear() == Pair(11, Era.BCE))
     * val zdt5 = when (val tryResult = date(-9999, 10, 3).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt5.eraYear() == Pair(10000, Era.BCE))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun eraYear(): Pair<Short, Era> = this.date().eraYear()

    /**
     * Returns the month for this zoned datetime.
     *
     * The value returned is guaranteed to be in the range `1 ..= 12`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 3, 9).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.month() == 3)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun month(): Byte = this.date().month()

    /**
     * Returns the day for this zoned datetime.
     *
     * The value returned is guaranteed to be in the range `1 ..= 31`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 2, 29).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.day() == 29)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun day(): Byte = this.date().day()

    /**
     * Returns the "hour" component of this zoned datetime.
     *
     * The value returned is guaranteed to be in the range `0 ..= 23`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2000, 1, 2).at(3, 4, 5, 123456789).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.hour() == 3)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun hour(): Byte = this.time().hour()

    /**
     * Returns the "minute" component of this zoned datetime.
     *
     * The value returned is guaranteed to be in the range `0 ..= 59`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2000, 1, 2).at(3, 4, 5, 123456789).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.minute() == 4)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun minute(): Byte = this.time().minute()

    /**
     * Returns the "second" component of this zoned datetime.
     *
     * The value returned is guaranteed to be in the range `0 ..= 59`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2000, 1, 2).at(3, 4, 5, 123456789).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.second() == 5)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun second(): Byte = this.time().second()

    /**
     * Returns the "millisecond" component of this zoned datetime.
     *
     * The value returned is guaranteed to be in the range `0 ..= 999`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2000, 1, 2).at(3, 4, 5, 123456789).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.millisecond() == 123)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun millisecond(): Short = this.time().millisecond()

    /**
     * Returns the "microsecond" component of this zoned datetime.
     *
     * The value returned is guaranteed to be in the range `0 ..= 999`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2000, 1, 2).at(3, 4, 5, 123456789).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.microsecond() == 456)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun microsecond(): Short = this.time().microsecond()

    /**
     * Returns the "nanosecond" component of this zoned datetime.
     *
     * The value returned is guaranteed to be in the range `0 ..= 999`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2000, 1, 2).at(3, 4, 5, 123456789).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.nanosecond() == 789)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun nanosecond(): Short = this.time().nanosecond()

    /**
     * Returns the fractional nanosecond for this `Zoned` value.
     *
     * If you want to set this value on `Zoned`, then use
     * [ZonedWith.subsecNanosecond] via [Zoned.with].
     *
     * The value returned is guaranteed to be in the range `0 ..= 999_999_999`.
     *
     * Note that this returns the fractional second associated with the civil
     * time on this `Zoned` value. This is distinct from the fractional
     * second on the underlying timestamp. A timestamp, for example, may be
     * negative to indicate time before the Unix epoch. But a civil datetime
     * can only have a negative year, while the remaining values are all
     * semantically positive. See the examples below for how this can manifest
     * in practice.
     *
     * # Example
     *
     * This shows the relationship between constructing a `Zoned` value
     * with routines like `with().millisecond()` and accessing the entire
     * fractional part as a nanosecond:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt1 = when (val tryResult = date(2000, 1, 2).at(3, 4, 5, 123456789).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.subsecNanosecond() == 123456789)
     * val zdt2 = when (val tryResult = zdt1.with().millisecond(333).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.subsecNanosecond() == 333456789)
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: nanoseconds from a timestamp
     *
     * This shows how the fractional nanosecond part of a `Zoned` value
     * manifests from a specific timestamp.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     *
     * // 1,234 nanoseconds after the Unix epoch.
     * val zdt = when (val tryResult = when (val tryResult = Timestamp.new(0, 1234)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.inTz("UTC")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.subsecNanosecond() == 1234)
     * // N.B. The timestamp's fractional second and the civil datetime's
     * // fractional second happen to be equal here:
     * check(zdt.timestamp().subsecNanosecond() == 1234)
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: fractional seconds can differ between timestamps and civil time
     *
     * This shows how a timestamp can have a different fractional second
     * value than its corresponding `Zoned` value because of how the sign
     * is handled:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.civil
     *
     * // 1,234 nanoseconds before the Unix epoch.
     * val zdt = when (val tryResult = when (val tryResult = Timestamp.new(0, -1234)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.inTz("UTC")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // The timestamp's fractional second is what was given:
     * check(zdt.timestamp().subsecNanosecond() == -1234)
     * // But the civil datetime's fractional second is equal to
     * // `1_000_000_000 - 1_234`. This is because civil datetimes
     * // represent times in strictly positive values, like it
     * // would read on a clock.
     * check(zdt.subsecNanosecond() == 999998766)
     * // Looking at the other components of the time value might help.
     * check(zdt.hour() == 23)
     * check(zdt.minute() == 59)
     * check(zdt.second() == 59)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun subsecNanosecond(): Int = this.time().subsecNanosecond()

    /**
     * Returns the weekday corresponding to this zoned datetime.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * // The Unix epoch was on a Thursday.
     * val zdt = when (val tryResult = date(1970, 1, 1).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.weekday() == Weekday.Thursday)
     * // One can also get the weekday as an offset in a variety of schemes.
     * check(zdt.weekday().toMondayZeroOffset() == 3)
     * check(zdt.weekday().toMondayOneOffset() == 4)
     * check(zdt.weekday().toSundayZeroOffset() == 4)
     * check(zdt.weekday().toSundayOneOffset() == 5)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun weekday(): Weekday = this.date().weekday()

    /**
     * Returns the ordinal day of the year that this zoned datetime resides
     * in.
     *
     * For leap years, this always returns a value in the range `1 ..= 366`.
     * Otherwise, the value is in the range `1 ..= 365`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2006, 8, 24).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.dayOfYear() == 236)
     * val zdt1 = when (val tryResult = date(2023, 12, 31).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.dayOfYear() == 365)
     * val zdt2 = when (val tryResult = date(2024, 12, 31).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.dayOfYear() == 366)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun dayOfYear(): Short = this.date().dayOfYear()

    /**
     * Returns the ordinal day of the year that this zoned datetime resides
     * in, but ignores leap years.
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
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2006, 8, 24).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.dayOfYearNoLeap() == 236)
     * val zdt1 = when (val tryResult = date(2023, 12, 31).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.dayOfYearNoLeap() == 365)
     * val zdt2 = when (val tryResult = date(2024, 12, 31).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.dayOfYearNoLeap() == 365)
     * val zdt3 = when (val tryResult = date(2024, 2, 29).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt3.dayOfYearNoLeap() == null)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun dayOfYearNoLeap(): Short? = this.date().dayOfYearNoLeap()

    /**
     * Returns the beginning of the day, corresponding to `00: 00: 00` civil
     * time, that this datetime resides in.
     *
     * While in nearly all cases the time returned will be `00: 00: 00`, it is
     * possible for the time to be different from midnight if there is a time
     * zone transition at midnight.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Zoned
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2015, 10, 18).at(12, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.startOfDay()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2015-10-18T00:00:00-04:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: start of day may not be midnight
     *
     * In some time zones, gap transitions may begin at midnight. This implies
     * that `00: xx: yy` does not exist on a clock in that time zone for that
     * day.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Zoned
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2015, 10, 18).at(12, 0, 0, 0).inTz("America/SaoPaulo")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.startOfDay()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2015-10-18T01:00:00-02:00[America/SaoPaulo]")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: error because of overflow
     *
     * In some cases, it's possible for `Zoned` value to be able to represent
     * an instant in time later in the day for a particular time zone, but not
     * earlier in the day. This can only occur near the minimum datetime value
     * supported by Jiff.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Zoned
     * import jiff.civil.date
     * import jiff.tz.Offset
     * import jiff.tz.TimeZone
     *
     * // While -9999-01-03T04:00:00+25:59:59 is representable as a Zoned
     * // value, the start of the corresponding day is not!
     * val tz = TimeZone.fixed(Offset.MAX)
     * val zdt = when (val tryResult = date(-9999, 1, 3).at(4, 0, 0, 0).toZoned(tz.clone())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.startOfDay().isErr())
     * // The next day works fine since -9999-01-04T00:00:00+25:59:59 is
     * // representable.
     * val zdt1 = when (val tryResult = date(-9999, 1, 4).at(15, 0, 0, 0).toZoned(tz)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt1.startOfDay()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.datetime() == date(-9999, 1, 4).at(0, 0, 0, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun startOfDay(): Result<Zoned, Error> = this.datetime().startOfDay().toZoned(this.timeZone().clone())

    /**
     * Returns the end of the day, corresponding to `23: 59: 59.999999999` civil
     * time, that this datetime resides in.
     *
     * While in nearly all cases the time returned will be
     * `23: 59: 59.999999999`, it is possible for the time to be different if
     * there is a time zone transition covering that time.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 7, 3).at(7, 30, 10, 123456789).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.endOfDay()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 7, 3).at(23, 59, 59, 999999999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: error because of overflow
     *
     * In some cases, it's possible for `Zoned` value to be able to represent
     * an instant in time earlier in the day for a particular time zone, but
     * not later in the day. This can only occur near the maximum datetime
     * value supported by Jiff.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Zoned
     * import jiff.civil.date
     * import jiff.tz.Offset
     * import jiff.tz.TimeZone
     *
     * // While 9999-12-30T01:30-04 is representable as a Zoned
     * // value, the start of the corresponding day is not!
     * val tz = when (val tryResult = TimeZone.get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt = when (val tryResult = date(9999, 12, 30).at(1, 30, 0, 0).toZoned(tz.clone())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.endOfDay().isErr())
     * // The previous day works fine since 9999-12-29T23:59:59.999999999-04
     * // is representable.
     * val zdt1 = when (val tryResult = date(9999, 12, 29).at(1, 30, 0, 0).toZoned(tz.clone())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt1.endOfDay()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(9999, 12, 29).at(23, 59, 59, 999999999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun endOfDay(): Result<Zoned, Error> {
        val endOfCivilDay = this.datetime().endOfDay()
        val ambts = this.timeZone().toAmbiguousTimestamp(endOfCivilDay)
        // I'm not sure if there are any real world cases where this matters,
        // but this is basically the reverse of `compatible`, so we write
        // it out ourselves. Basically, if the last civil datetime is in a
        // gap, then we want the earlier instant since the later instant must
        // necessarily be in the next day. And if the last civil datetime is
        // in a fold, then we want the later instant since both the earlier
        // and later instants are in the same calendar day and the later one
        // must be, well, later. In contrast, compatible mode takes the later
        // instant in a gap and the earlier instant in a fold. So we flip that
        // here.
        val offset1 =
            when (val matchVal = ambts.offset()) {
                is AmbiguousOffset.Unambiguous -> {
                    val offset = matchVal.offset
                    offset
                }
                is AmbiguousOffset.Gap -> {
                    val after = matchVal.after
                    after
                }
                is AmbiguousOffset.Fold -> {
                    val after1 = matchVal.after
                    after1
                }
            }
        return offset1.toTimestamp(endOfCivilDay).map({ ts -> ts.toZoned(this.timeZone().clone()) })
    }

    /**
     * Returns the first date of the month that this zoned datetime resides
     * in.
     *
     * In most cases, the time in the zoned datetime returned remains
     * unchanged. In some cases, the time may change if the time
     * on the previous date was unambiguous (always true, since a
     * `Zoned` is a precise instant in time) and the same clock time
     * on the returned zoned datetime is ambiguous. In this case, the
     * [Disambiguation.Compatible]
     * strategy will be used to turn it into a precise instant. If you want to
     * use a different disambiguation strategy, then use [Zoned.datetime]
     * to get the civil datetime, then use [DateTime.firstOfMonth],
     * then use [TimeZone.toAmbiguousZoned] and apply your preferred
     * disambiguation strategy.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 2, 29).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.firstOfMonth()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 2, 1).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun firstOfMonth(): Result<Zoned, Error> = this.datetime().firstOfMonth().toZoned(this.timeZone().clone())

    /**
     * Returns the last date of the month that this zoned datetime resides in.
     *
     * In most cases, the time in the zoned datetime returned remains
     * unchanged. In some cases, the time may change if the time
     * on the previous date was unambiguous (always true, since a
     * `Zoned` is a precise instant in time) and the same clock time
     * on the returned zoned datetime is ambiguous. In this case, the
     * [Disambiguation.Compatible]
     * strategy will be used to turn it into a precise instant. If you want to
     * use a different disambiguation strategy, then use [Zoned.datetime]
     * to get the civil datetime, then use [DateTime.lastOfMonth],
     * then use [TimeZone.toAmbiguousZoned] and apply your preferred
     * disambiguation strategy.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 2, 5).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.lastOfMonth()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 2, 29).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun lastOfMonth(): Result<Zoned, Error> = this.datetime().lastOfMonth().toZoned(this.timeZone().clone())

    /**
     * Returns the ordinal number of the last day in the month in which this
     * zoned datetime resides.
     *
     * This is phrased as "the ordinal number of the last day" instead of "the
     * number of days" because some months may be missing days due to time
     * zone transitions. However, this is extraordinarily rare.
     *
     * This is guaranteed to always return one of the following values,
     * depending on the year and the month: 28, 29, 30 or 31.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 2, 10).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.daysInMonth() == 29)
     * val zdt1 = when (val tryResult = date(2023, 2, 10).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.daysInMonth() == 28)
     * val zdt2 = when (val tryResult = date(2024, 8, 15).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.daysInMonth() == 31)
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: count of days in month
     *
     * In `Pacific / Apia`, December 2011 did not have a December 30. Instead,
     * the calendar [skipped from December 29 right to December 31][samoa].
     *
     * If you really do need the count of days in a month in a time zone
     * aware fashion, then it's possible to achieve through arithmetic:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.ZonedDifference
     * import jiff.civil.date
     *
     * val firstOfMonth = when (val tryResult = date(2011, 12, 1).inTz("Pacific/Apia")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(firstOfMonth.daysInMonth() == 31)
     * val oneMonthLater = when (val tryResult = firstOfMonth.checkedAdd(1.month())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val options = ZonedDifference.new(oneMonthLater).largest(Unit.Hour).smallest(Unit.Hour).mode(RoundMode.HalfExpand)
     * val span = when (val tryResult = firstOfMonth.until(options)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val days = kmRoundf64(((span.getHours().toDouble()) / 24.0)).toLong()
     * // Try the above in a different time zone, like America/NewYork, and
     * // you'll get 31 here.
     * check(days == 30L)
     * return Result.Ok(Unit)
     * ```
     *
     * [samoa]: https://en.wikipedia.org/wiki/TimeInSamoa#2011_time_zone_change
     */
    public open fun daysInMonth(): Byte = this.date().daysInMonth()

    /**
     * Returns the first date of the year that this zoned datetime resides in.
     *
     * In most cases, the time in the zoned datetime returned remains
     * unchanged. In some cases, the time may change if the time
     * on the previous date was unambiguous (always true, since a
     * `Zoned` is a precise instant in time) and the same clock time
     * on the returned zoned datetime is ambiguous. In this case, the
     * [Disambiguation.Compatible]
     * strategy will be used to turn it into a precise instant. If you want to
     * use a different disambiguation strategy, then use [Zoned.datetime]
     * to get the civil datetime, then use [DateTime.firstOfYear],
     * then use [TimeZone.toAmbiguousZoned] and apply your preferred
     * disambiguation strategy.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 2, 29).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.firstOfYear()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 1, 1).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun firstOfYear(): Result<Zoned, Error> = this.datetime().firstOfYear().toZoned(this.timeZone().clone())

    /**
     * Returns the last date of the year that this zoned datetime resides in.
     *
     * In most cases, the time in the zoned datetime returned remains
     * unchanged. In some cases, the time may change if the time
     * on the previous date was unambiguous (always true, since a
     * `Zoned` is a precise instant in time) and the same clock time
     * on the returned zoned datetime is ambiguous. In this case, the
     * [Disambiguation.Compatible]
     * strategy will be used to turn it into a precise instant. If you want to
     * use a different disambiguation strategy, then use [Zoned.datetime]
     * to get the civil datetime, then use [DateTime.lastOfYear],
     * then use [TimeZone.toAmbiguousZoned] and apply your preferred
     * disambiguation strategy.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 2, 5).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.lastOfYear()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 12, 31).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun lastOfYear(): Result<Zoned, Error> = this.datetime().lastOfYear().toZoned(this.timeZone().clone())

    /**
     * Returns the ordinal number of the last day in the year in which this
     * zoned datetime resides.
     *
     * This is phrased as "the ordinal number of the last day" instead of "the
     * number of days" because some years may be missing days due to time
     * zone transitions. However, this is extraordinarily rare.
     *
     * This is guaranteed to always return either `365` or `366`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 7, 10).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.daysInYear() == 366)
     * val zdt1 = when (val tryResult = date(2023, 7, 10).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.daysInYear() == 365)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun daysInYear(): Short = this.date().daysInYear()

    /**
     * Returns true if and only if the year in which this zoned datetime
     * resides is a leap year.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 1, 1).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.inLeapYear())
     * val zdt1 = when (val tryResult = date(2023, 12, 31).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(!zdt1.inLeapYear())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun inLeapYear(): Boolean = this.date().inLeapYear()

    /**
     * Returns the zoned datetime with a date immediately following this one.
     *
     * In most cases, the time in the zoned datetime returned remains
     * unchanged. In some cases, the time may change if the time
     * on the previous date was unambiguous (always true, since a
     * `Zoned` is a precise instant in time) and the same clock time
     * on the returned zoned datetime is ambiguous. In this case, the
     * [Disambiguation.Compatible]
     * strategy will be used to turn it into a precise instant. If you want to
     * use a different disambiguation strategy, then use [Zoned.datetime]
     * to get the civil datetime, then use [DateTime.tomorrow],
     * then use [TimeZone.toAmbiguousZoned] and apply your preferred
     * disambiguation strategy.
     *
     * # Errors
     *
     * This returns an error when one day following this zoned datetime would
     * exceed the maximum `Zoned` value.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 2, 28).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 2, 29).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // The max doesn't have a tomorrow.
     * check(when (val tryResult = Timestamp.MAX.inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.tomorrow().isErr())
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: ambiguous datetimes are automatically resolved
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 3, 9).at(2, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 3, 10).at(3, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun tomorrow(): Result<Zoned, Error> {
        return when (val tryResult = this.datetime().tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }.toZoned(this.timeZone().clone())
    }

    /**
     * Returns the zoned datetime with a date immediately preceding this one.
     *
     * In most cases, the time in the zoned datetime returned remains
     * unchanged. In some cases, the time may change if the time
     * on the previous date was unambiguous (always true, since a
     * `Zoned` is a precise instant in time) and the same clock time
     * on the returned zoned datetime is ambiguous. In this case, the
     * [Disambiguation.Compatible]
     * strategy will be used to turn it into a precise instant. If you want to
     * use a different disambiguation strategy, then use [Zoned.datetime]
     * to get the civil datetime, then use [DateTime.yesterday],
     * then use [TimeZone.toAmbiguousZoned] and apply your preferred
     * disambiguation strategy.
     *
     * # Errors
     *
     * This returns an error when one day preceding this zoned datetime would
     * be less than the minimum `Zoned` value.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 3, 1).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.yesterday()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 2, 29).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // The min doesn't have a yesterday.
     * check(when (val tryResult = Timestamp.MIN.inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.yesterday().isErr())
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: ambiguous datetimes are automatically resolved
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 11, 4).at(1, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.yesterday()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-11-03T01:30:00-04:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun yesterday(): Result<Zoned, Error> {
        return when (val tryResult = this.datetime().yesterday()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }.toZoned(this.timeZone().clone())
    }

    /**
     * Returns the "nth" weekday from the beginning or end of the month in
     * which this zoned datetime resides.
     *
     * The `nth` parameter can be positive or negative. A positive value
     * computes the "nth" weekday from the beginning of the month. A negative
     * value computes the "nth" weekday from the end of the month. So for
     * example, use `- 1` to "find the last weekday" in this date's month.
     *
     * In most cases, the time in the zoned datetime returned remains
     * unchanged. In some cases, the time may change if the time
     * on the previous date was unambiguous (always true, since a
     * `Zoned` is a precise instant in time) and the same clock time
     * on the returned zoned datetime is ambiguous. In this case, the
     * [Disambiguation.Compatible]
     * strategy will be used to turn it into a precise instant. If you want to
     * use a different disambiguation strategy, then use [Zoned.datetime]
     * to get the civil datetime, then use [DateTime.nthWeekdayOfMonth],
     * then use [TimeZone.toAmbiguousZoned] and apply your preferred
     * disambiguation strategy.
     *
     * # Errors
     *
     * This returns an error when `nth` is `0`, or if it is `5` or `- 5` and
     * there is no 5th weekday from the beginning or end of the month. This
     * could also return an error if the corresponding datetime could not be
     * represented as an instant for this `Zoned`s time zone. (This can only
     * happen close the boundaries of an [Timestamp].)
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
     * val zdt = when (val tryResult = date(2017, 3, 1).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val secondFriday = when (val tryResult = zdt.nthWeekdayOfMonth(2, Weekday.Friday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(secondFriday == when (val tryResult = date(2017, 3, 10).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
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
     * val zdt = when (val tryResult = date(2024, 3, 1).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val lastThursday = when (val tryResult = zdt.nthWeekdayOfMonth(-1, Weekday.Thursday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(lastThursday == when (val tryResult = date(2024, 3, 28).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * val secondLastThursday = when (val tryResult = zdt.nthWeekdayOfMonth(-2, Weekday.Thursday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(secondLastThursday == when (val tryResult = date(2024, 3, 21).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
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
     * val zdt = when (val tryResult = date(2024, 3, 25).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val fourthMonday = when (val tryResult = zdt.nthWeekdayOfMonth(4, Weekday.Monday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(fourthMonday == when (val tryResult = date(2024, 3, 25).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // There is no 5th Monday.
     * check(zdt.nthWeekdayOfMonth(5, Weekday.Monday).isErr())
     * // Same goes for counting backwards.
     * check(zdt.nthWeekdayOfMonth(-5, Weekday.Monday).isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun nthWeekdayOfMonth(nth: Byte, weekday: Weekday): Result<Zoned, Error> {
        return when (val tryResult = this.datetime().nthWeekdayOfMonth(nth, weekday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }.toZoned(this.timeZone().clone())
    }

    /**
     * Returns the "nth" weekday from this zoned datetime, not including
     * itself.
     *
     * The `nth` parameter can be positive or negative. A positive value
     * computes the "nth" weekday starting at the day after this date and
     * going forwards in time. A negative value computes the "nth" weekday
     * starting at the day before this date and going backwards in time.
     *
     * For example, if this zoned datetime's weekday is a Sunday and the first
     * Sunday is asked for (that is, `zdt.nthWeekday(1, Weekday.Sunday)`),
     * then the result is a week from this zoned datetime corresponding to the
     * following Sunday.
     *
     * In most cases, the time in the zoned datetime returned remains
     * unchanged. In some cases, the time may change if the time
     * on the previous date was unambiguous (always true, since a
     * `Zoned` is a precise instant in time) and the same clock time
     * on the returned zoned datetime is ambiguous. In this case, the
     * [Disambiguation.Compatible]
     * strategy will be used to turn it into a precise instant. If you want to
     * use a different disambiguation strategy, then use [Zoned.datetime]
     * to get the civil datetime, then use [DateTime.nthWeekday],
     * then use [TimeZone.toAmbiguousZoned] and apply your preferred
     * disambiguation strategy.
     *
     * # Errors
     *
     * This returns an error when `nth` is `0`, or if it would otherwise
     * result in a date that overflows the minimum/maximum values of
     * `Zoned`.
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
     * val zdt = when (val tryResult = date(2024, 3, 10).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.weekday() == Weekday.Sunday)
     * // The first next Monday is tomorrow!
     * val nextMonday = when (val tryResult = zdt.nthWeekday(1, Weekday.Monday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(nextMonday == when (val tryResult = date(2024, 3, 11).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // But the next Sunday is a week away, because this doesn't
     * // include the current weekday.
     * val nextSunday = when (val tryResult = zdt.nthWeekday(1, Weekday.Sunday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(nextSunday == when (val tryResult = date(2024, 3, 17).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // "not this Thursday, but next Thursday"
     * val nextNextThursday = when (val tryResult = zdt.nthWeekday(2, Weekday.Thursday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(nextNextThursday == when (val tryResult = date(2024, 3, 21).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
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
     * val zdt = when (val tryResult = date(2024, 3, 10).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.weekday() == Weekday.Sunday)
     * // "last Saturday" was yesterday!
     * val lastSaturday = when (val tryResult = zdt.nthWeekday(-1, Weekday.Saturday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(lastSaturday == when (val tryResult = date(2024, 3, 9).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // "last Sunday" was a week ago.
     * val lastSunday = when (val tryResult = zdt.nthWeekday(-1, Weekday.Sunday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(lastSunday == when (val tryResult = date(2024, 3, 3).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // "not last Thursday, but the one before"
     * val prevPrevThursday = when (val tryResult = zdt.nthWeekday(-2, Weekday.Thursday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(prevPrevThursday == when (val tryResult = date(2024, 2, 29).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     *
     * This example shows that overflow results in an error in either
     * direction:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.civil.Weekday
     *
     * val zdt = when (val tryResult = Timestamp.MAX.inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.weekday() == Weekday.Thursday)
     * check(zdt.nthWeekday(1, Weekday.Saturday).isErr())
     * val zdt1 = when (val tryResult = Timestamp.MIN.inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.weekday() == Weekday.Monday)
     * check(zdt1.nthWeekday(-1, Weekday.Sunday).isErr())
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
     * val zdt = when (val tryResult = date(2024, 3, 15).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // For weeks starting with Sunday.
     * val startOfWeek = when (val tryResult = when (val tryResult = zdt.tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.nthWeekday(-1, Weekday.Sunday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(startOfWeek == when (val tryResult = date(2024, 3, 10).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // For weeks starting with Monday.
     * val startOfWeek1 = when (val tryResult = when (val tryResult = zdt.tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.nthWeekday(-1, Weekday.Monday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(startOfWeek1 == when (val tryResult = date(2024, 3, 11).at(7, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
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
     * val zdt = when (val tryResult = date(2024, 3, 10).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val startOfWeek = when (val tryResult = when (val tryResult = zdt.tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.nthWeekday(-1, Weekday.Sunday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(startOfWeek == when (val tryResult = date(2024, 3, 10).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // The end of the week.
     * val zdt1 = when (val tryResult = date(2024, 3, 16).at(23, 59, 59, 999999999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val startOfWeek1 = when (val tryResult = when (val tryResult = when (val tryResult = zdt1.tomorrow()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.nthWeekday(-1, Weekday.Sunday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.with().time(Time.midnight()).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(startOfWeek1 == when (val tryResult = date(2024, 3, 10).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun nthWeekday(nth: Int, weekday: Weekday): Result<Zoned, Error> {
        return when (val tryResult = this.datetime().nthWeekday(nth, weekday)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }.toZoned(this.timeZone().clone())
    }

    /**
     * Returns the precise instant in time referred to by this zoned datetime.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 3, 14).at(18, 45, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.timestamp().asSecond() == 1710456300)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun timestamp(): Timestamp = this.inner.timestamp

    /**
     * Returns the civil datetime component of this zoned datetime.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 3, 14).at(18, 45, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.datetime() == date(2024, 3, 14).at(18, 45, 0, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun datetime(): DateTime = this.inner.datetime

    /**
     * Returns the civil date component of this zoned datetime.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 3, 14).at(18, 45, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.date() == date(2024, 3, 14))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun date(): Date = this.datetime().date()

    /**
     * Returns the civil time component of this zoned datetime.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.civil.time
     *
     * val zdt = when (val tryResult = date(2024, 3, 14).at(18, 45, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.time() == time(18, 45, 0, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun time(): Time = this.datetime().time()

    /**
     * Construct a civil [ISO 8601 week date] from this zoned datetime.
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
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Date
     * import jiff.civil.Time
     * import jiff.civil.Weekday
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(1995, 1, 1).at(18, 45, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val weekdate = zdt.isoWeekDate()
     * check(weekdate.year() == 1994)
     * check(weekdate.week() == 52)
     * check(weekdate.weekday() == Weekday.Sunday)
     * val zdt1 = when (val tryResult = date(1996, 12, 31).at(18, 45, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val weekdate1 = zdt1.isoWeekDate()
     * check(weekdate1.year() == 1997)
     * check(weekdate1.week() == 1)
     * check(weekdate1.weekday() == Weekday.Tuesday)
     * val zdt2 = when (val tryResult = date(2019, 12, 30).at(18, 45, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val weekdate2 = zdt2.isoWeekDate()
     * check(weekdate2.year() == 2020)
     * check(weekdate2.week() == 1)
     * check(weekdate2.weekday() == Weekday.Monday)
     * val zdt3 = when (val tryResult = date(2024, 3, 9).at(18, 45, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val weekdate3 = zdt3.isoWeekDate()
     * check(weekdate3.year() == 2024)
     * check(weekdate3.week() == 10)
     * check(weekdate3.weekday() == Weekday.Saturday)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun isoWeekDate(): ISOWeekDate = this.date().isoWeekDate()

    /**
     * Returns the time zone offset of this zoned datetime.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz.offset
     *
     * val zdt = when (val tryResult = date(2024, 2, 14).at(18, 45, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // -05 because New York is in "standard" time at this point.
     * check(zdt.offset() == offset(-5))
     * val zdt1 = when (val tryResult = date(2024, 7, 14).at(18, 45, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // But we get -04 once "summer" or "daylight saving time" starts.
     * check(zdt1.offset() == offset(-4))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun offset(): Offset = this.inner.offset

    /**
     * Add the given span of time to this zoned datetime. If the sum would
     * overflow the minimum or maximum zoned datetime values, then an error is
     * returned.
     *
     * This operation accepts three different duration types: [Span],
     * [SignedDuration] or [std.time.Duration]. This is achieved via
     * `From` trait implementations for the [ZonedArithmetic] type.
     *
     * # Properties
     *
     * This routine is _not_ reversible because some additions may
     * be ambiguous. For example, adding `1 month` to the zoned
     * datetime `2024 - 03 - 31T00: 00: 00[America / NewYork]` will produce
     * `2024 - 04 - 30T00: 00: 00[America / NewYork]` since April has
     * only 30 days in a month. Moreover, subtracting `1 month`
     * from `2024 - 04 - 30T00: 00: 00[America / NewYork]` will produce
     * `2024 - 03 - 30T00: 00: 00[America / NewYork]`, which is not the date we
     * started with.
     *
     * A similar argument applies for days, since with zoned datetimes,
     * different days can be different lengths.
     *
     * If spans of time are limited to units of hours (or less), then this
     * routine _is_ reversible. This also implies that all operations with a
     * [SignedDuration] or a [std.time.Duration] are reversible.
     *
     * # Errors
     *
     * If the span added to this zoned datetime would result in a zoned
     * datetime that exceeds the range of a `Zoned`, then this will return an
     * error.
     *
     * # Example
     *
     * This shows a few examples of adding spans of time to various zoned
     * datetimes. We make use of the [`ToSpan`](ToSpan) trait for
     * convenient creation of spans.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(1995, 12, 7).at(3, 24, 30, 3500).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val got = when (val tryResult = zdt.checkedAdd(20.years().months(4).nanoseconds(500))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(got == when (val tryResult = date(2016, 4, 7).at(3, 24, 30, 4000).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * val zdt1 = when (val tryResult = date(2019, 1, 31).at(15, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val got1 = when (val tryResult = zdt1.checkedAdd(1.months())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(got1 == when (val tryResult = date(2019, 2, 28).at(15, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: available via addition operator
     *
     * This routine can be used via the `+` operator. Note though that if it
     * fails, it will result in a panic. Note that we use `zdt + ...` instead
     * of `zdt + ...` since `Add` is implemented for `Zoned` and not `Zoned`.
     * This is because `Zoned` is not `Copy`.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(1995, 12, 7).at(3, 24, 30, 3500).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val got = zdt + 20.years().months(4).nanoseconds(500)
     * check(got == when (val tryResult = date(2016, 4, 7).at(3, 24, 30, 4000).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: zone aware arithmetic
     *
     * This example demonstrates the difference between "add 1 day" and
     * "add 24 hours." In the former case, 1 day might not correspond to 24
     * hours if there is a time zone transition in the intervening period.
     * However, adding 24 hours always means adding exactly 24 hours.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 3, 10).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val oneDayLater = when (val tryResult = zdt.checkedAdd(1.day())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(oneDayLater.toString() == "2024-03-11T00:00:00-04:00[America/NewYork]")
     * val twentyFourHoursLater = when (val tryResult = zdt.checkedAdd(24.hours())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(twentyFourHoursLater.toString() == "2024-03-11T01:00:00-04:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: automatic disambiguation
     *
     * This example demonstrates what happens when adding a span
     * of time results in an ambiguous zoned datetime. Zone aware
     * arithmetic uses automatic disambiguation corresponding to the
     * [Disambiguation.Compatible]
     * strategy for resolving an ambiguous datetime to a precise instant.
     * For example, in the case below, there is a gap in the clocks for 1
     * hour starting at `2024 - 03 - 10 02: 00: 00` in `America / NewYork`. The
     * "compatible" strategy chooses the later time in a gap:.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 3, 9).at(2, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val oneDayLater = when (val tryResult = zdt.checkedAdd(1.day())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(oneDayLater.toString() == "2024-03-10T03:30:00-04:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     *
     * And this example demonstrates the "compatible" strategy when arithmetic
     * results in an ambiguous datetime in a fold. In this case, we make use
     * of the fact that the 1 o'clock hour was repeated on `2024 - 11 - 03`.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 11, 2).at(1, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val oneDayLater = when (val tryResult = zdt.checkedAdd(1.day())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(oneDayLater.toString() == "2024-11-03T01:30:00-04:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: negative spans are supported
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 3, 31).at(19, 5, 59, 999999999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.checkedAdd(-1.months())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 2, 29).at(19, 5, 59, 999999999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: error on overflow
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 3, 31).at(13, 13, 13, 13).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.checkedAdd(9000.years()).isErr())
     * check(zdt.checkedAdd(-19000.years()).isErr())
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: adding absolute durations
     *
     * This shows how to add signed and unsigned absolute durations to a
     * `Zoned`.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 2, 29).at(0, 0, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val dur = SignedDuration.fromHours(25)
     * check(when (val tryResult = zdt.checkedAdd(dur)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 3, 1).at(1, 0, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * check(when (val tryResult = zdt.checkedAdd(-dur)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 2, 27).at(23, 0, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * val dur1 = Duration.fromSecs(25 * 60 * 60)
     * check(when (val tryResult = zdt.checkedAdd(dur1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 3, 1).at(1, 0, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // One cannot negate an unsigned duration,
     * // but you can subtract it!
     * check(when (val tryResult = zdt.checkedSub(dur1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 2, 27).at(23, 0, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun checkedAdd(duration: ZonedArithmetic): Result<Zoned, Error> {
        val duration1: ZonedArithmetic = duration
        return duration1.checkedAdd(this)
    }

    public open fun checkedAddSpan(span: Span): Result<Zoned, Error> {
        val spanCalendar = span.onlyCalendar()
        // If our duration only consists of "time" (hours, minutes, etc), then
        // we can short-circuit and do timestamp math. This also avoids dealing
        // with ambiguity and time zone bullshit.
        if (spanCalendar.isZero()) {
            return this.timestamp().checkedAdd(span)?.let({ ts -> ts.toZoned(this.timeZone().clone()) }).withContext({
                err("failed to add span {span} to timestamp {timestamp} from zoned datetime {zoned}", timestamp = this.timestamp(), zoned = this)
            })
        }
        val spanTime = span.onlyTime()
        val dt =
            when (val tryResult = this.datetime().checkedAdd(spanCalendar).withContext({
                err("failed to add span {span_calendar} to datetime {dt} from zoned datetime {zoned}", dt = this.datetime(), zoned = this)
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        val tz = this.timeZone()
        var ts =
            when (val tryResult = tz.toAmbiguousTimestamp(dt).compatible().withContext({
                err("failed to convert civil datetime {dt} to timestamp with time zone {tz}", tz = this.timeZone().diagnosticName())
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        ts = when (val tryResult = ts.checkedAdd(spanTime).withContext({
            err("failed to add span {span_time} to timestamp {ts} (which was created from {dt})")
        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        return Result.Ok<Zoned, Error>(ts.toZoned(tz.clone()))
    }

    public open fun checkedAddDuration(duration: SignedDuration): Result<Zoned, Error> = this.timestamp().checkedAdd(duration)?.let({ ts -> ts.toZoned(this.timeZone().clone()) })

    /**
     * This routine is identical to [Zoned.checkedAdd] with the
     * duration negated.
     *
     * # Errors
     *
     * This has the same error conditions as [Zoned.checkedAdd].
     *
     * # Example
     *
     * This routine can be used via the `-` operator. Note though that if it
     * fails, it will result in a panic. Note that we use `zdt - ...` instead
     * of `zdt - ...` since `Sub` is implemented for `Zoned` and not `Zoned`.
     * This is because `Zoned` is not `Copy`.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(1995, 12, 7).at(3, 24, 30, 3500).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val got = zdt - 20.years().months(4).nanoseconds(500)
     * check(got == when (val tryResult = date(1975, 8, 7).at(3, 24, 30, 3000).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * val dur = SignedDuration.new(24 * 60 * 60, 500)
     * check(zdt - dur == when (val tryResult = date(1995, 12, 6).at(3, 24, 30, 3000).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * val dur1 = Duration.new(24 * 60 * 60, 500)
     * check(zdt - dur1 == when (val tryResult = date(1995, 12, 6).at(3, 24, 30, 3000).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun checkedSub(duration: ZonedArithmetic): Result<Zoned, Error> {
        val duration1: ZonedArithmetic = duration
        return duration1.checkedNeg()?.let({ za -> za.checkedAdd(this) })
    }

    /**
     * This routine is identical to [Zoned.checkedAdd], except the
     * result saturates on overflow. That is, instead of overflow, either
     * [Timestamp.Min] or [Timestamp.Max] (in this `Zoned` value's time
     * zone) is returned.
     *
     * # Properties
     *
     * The properties of this routine are identical to [Zoned.checkedAdd],
     * except that if saturation occurs, then the result is not reversible.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.Timestamp
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 3, 31).at(13, 13, 13, 13).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(Timestamp.MAX == zdt.saturatingAdd(9000.years()).timestamp())
     * check(Timestamp.MIN == zdt.saturatingAdd(-19000.years()).timestamp())
     * check(Timestamp.MAX == zdt.saturatingAdd(SignedDuration.MAX).timestamp())
     * check(Timestamp.MIN == zdt.saturatingAdd(SignedDuration.MIN).timestamp())
     * check(Timestamp.MAX == zdt.saturatingAdd(Duration.MAX).timestamp())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun saturatingAdd(duration: ZonedArithmetic): Zoned {
        val duration1: ZonedArithmetic = duration
        return (this.checkedAdd(duration1) ?: run {
            val ts =
                if (duration1.isNegative()) {
                    Timestamp.MIN
                } else {
                    Timestamp.MAX
                }
            ts.toZoned(this.timeZone().clone())
        })
    }

    /**
     * This routine is identical to [Zoned.saturatingAdd] with the span
     * parameter negated.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.SignedDuration
     * import jiff.Timestamp
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 3, 31).at(13, 13, 13, 13).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(Timestamp.MIN == zdt.saturatingSub(19000.years()).timestamp())
     * check(Timestamp.MAX == zdt.saturatingSub(-9000.years()).timestamp())
     * check(Timestamp.MIN == zdt.saturatingSub(SignedDuration.MAX).timestamp())
     * check(Timestamp.MAX == zdt.saturatingSub(SignedDuration.MIN).timestamp())
     * check(Timestamp.MIN == zdt.saturatingSub(Duration.MAX).timestamp())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun saturatingSub(duration: ZonedArithmetic): Zoned {
        val duration1: ZonedArithmetic = duration
        val duration2 = when (val tryResult = duration1.checkedNeg()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Timestamp.MIN.toZoned(this.timeZone().clone()) }
        return this.saturatingAdd(duration2)
    }

    /**
     * Returns a span representing the elapsed time from this zoned datetime
     * until the given `other` zoned datetime.
     *
     * When `other` occurs before this datetime, then the span returned will
     * be negative.
     *
     * Depending on the input provided, the span returned is rounded. It may
     * also be balanced up to bigger units than the default. By default, the
     * span returned is balanced such that the biggest possible unit is hours.
     *
     * This operation is configured by providing a [ZonedDifference]
     * value. Since this routine accepts anything that implements
     * `Into<ZonedDifference>`, once can pass a `Zoned` directly.
     * One can also pass a `(Unit, Zoned)`, where `Unit` is treated as
     * [ZonedDifference.largest].
     *
     * # Properties
     *
     * It is guaranteed that if the returned span is subtracted from `other`,
     * and if no rounding is requested, and if the largest unit requested
     * is at most `Unit.Hour`, then the original zoned datetime will be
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
     * time between the minimum and maximum zoned datetime supported by Jiff.
     * Therefore, if one requests a span with its largest unit set to
     * [Unit.Nanosecond], then it's possible for this routine to fail.
     *
     * An error can also occur if `ZonedDifference` is misconfigured. For
     * example, if the smallest unit provided is bigger than the largest unit.
     *
     * An error can also occur if units greater than `Unit.Hour` are
     * requested _and_ if the time zones in the provided zoned datetimes
     * are distinct. (See [TimeZone]s section on equality for details on
     * how equality is determined.) This error occurs because the length of
     * a day may vary depending on the time zone. To work around this
     * restriction, convert one or both of the zoned datetimes into the same
     * time zone.
     *
     * It is guaranteed that if one provides a datetime with the default
     * [ZonedDifference] configuration, then this routine will never
     * fail.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val earlier = when (val tryResult = date(2006, 8, 24).at(22, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val later = when (val tryResult = date(2019, 1, 31).at(21, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = earlier.until(later)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 109031.hours().minutes(30).fieldwise())
     * // Flipping the dates is fine, but you'll get a negative span.
     * check(when (val tryResult = later.until(earlier)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == -109031.hours().minutes(30).fieldwise())
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: using bigger units
     *
     * This example shows how to expand the span returned to bigger units.
     * This makes use of a `From<(Unit, Zoned)> for ZonedDifference`
     * trait implementation.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.date
     *
     * val zdt1 = when (val tryResult = date(1995, 12, 7).at(3, 24, 30, 3500).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = date(2019, 1, 31).at(15, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // The default limits durations to using "hours" as the biggest unit.
     * val span = when (val tryResult = zdt1.until(zdt2)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span.toString() == "PT202956H5M29.9999965S")
     * // But we can ask for units all the way up to years.
     * val span1 = when (val tryResult = zdt1.until(Pair(Unit.Year, zdt2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(RustAllocString.from("$span1") == "23y 1mo 24d 12h 5m 29s 999ms 996µs 500ns")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: rounding the result
     *
     * This shows how one might find the difference between two zoned
     * datetimes and have the result rounded such that sub-seconds are
     * removed.
     *
     * In this case, we need to hand-construct a [ZonedDifference]
     * in order to gain full configurability.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.ZonedDifference
     * import jiff.civil.date
     *
     * val zdt1 = when (val tryResult = date(1995, 12, 7).at(3, 24, 30, 3500).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = date(2019, 1, 31).at(15, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = zdt1.until(ZonedDifference.from(zdt2).smallest(Unit.Second))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(RustAllocString.from("$span") == "202956h 5m 29s")
     * // We can combine smallest and largest units too!
     * val span1 = when (val tryResult = zdt1.until(ZonedDifference.from(zdt2).smallest(Unit.Second).largest(Unit.Year))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1.toString() == "P23Y1M24DT12H5M29S")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: units biggers than days inhibit reversibility
     *
     * If you ask for units bigger than hours, then adding the span returned
     * to the `other` zoned datetime is not guaranteed to result in the
     * original zoned datetime. For example:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.date
     *
     * val zdt1 = when (val tryResult = date(2024, 3, 2).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = date(2024, 5, 1).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = zdt1.until(Pair(Unit.Month, zdt2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span == 1.month().days(29).fieldwise())
     * val maybeOriginal = when (val tryResult = zdt2.checkedSub(span)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Not the same as the original datetime!
     * check(maybeOriginal == when (val tryResult = date(2024, 3, 3).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // But in the default configuration, hours are always the biggest unit
     * // and reversibility is guaranteed.
     * val span1 = when (val tryResult = zdt1.until(zdt2)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1.toString() == "PT1439H")
     * val isOriginal = when (val tryResult = zdt2.checkedSub(span1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(isOriginal == zdt1)
     * return Result.Ok(Unit)
     * ```
     *
     * This occurs because spans are added as if by adding the biggest units
     * first, and then the smaller units. Because months vary in length,
     * their meaning can change depending on how the span is added. In this
     * case, adding one month to `2024 - 03 - 02` corresponds to 31 days, but
     * subtracting one month from `2024 - 05 - 01` corresponds to 30 days.
     */
    public open fun until(other: ZonedDifference): Result<Span, Error> {
        val args: ZonedDifference = other
        val span = when (val tryResult = args.untilWithLargestUnit(this)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return if (args.roundingMayChangeSpan()) {
            span.round(args.round.relative(this))
        } else {
            Result.Ok<Span, Error>(span)
        }
    }

    /**
     * This routine is identical to [Zoned.until], but the order of the
     * parameters is flipped.
     *
     * # Errors
     *
     * This has the same error conditions as [Zoned.until].
     *
     * # Example
     *
     * This routine can be used via the `-` operator. Since the default
     * configuration is used and because a `Span` can represent the difference
     * between any two possible zoned datetimes, it will never panic. Note
     * that we use `zdt1 - & zdt2` instead of `zdt1 - zdt2` since `Sub` is
     * implemented for `Zoned` and not `Zoned`. This is because `Zoned` is
     * not `Copy`.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val earlier = when (val tryResult = date(2006, 8, 24).at(22, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val later = when (val tryResult = date(2019, 1, 31).at(21, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(later - earlier == 109031.hours().minutes(30).fieldwise())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun since(other: ZonedDifference): Result<Span, Error> {
        val args: ZonedDifference = other
        val span = -when (val tryResult = args.untilWithLargestUnit(this)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return if (args.roundingMayChangeSpan()) {
            span.round(args.round.relative(this))
        } else {
            Result.Ok<Span, Error>(span)
        }
    }

    /**
     * Returns an absolute duration representing the elapsed time from this
     * zoned datetime until the given `other` zoned datetime.
     *
     * When `other` occurs before this zoned datetime, then the duration
     * returned will be negative.
     *
     * Unlike [Zoned.until], this always returns a duration
     * corresponding to a 96-bit integer of nanoseconds between two
     * zoned datetimes.
     *
     * # Fallibility
     *
     * This routine never panics or returns an error. Since there are no
     * configuration options that can be incorrectly provided, no error is
     * possible when calling this routine. In contrast, [Zoned.until]
     * can return an error in some cases due to misconfiguration. But like
     * this routine, [Zoned.until] never panics or returns an error in
     * its default configuration.
     *
     * # When should I use this versus [Zoned.until]?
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
     * import jiff.civil.date
     *
     * val earlier = when (val tryResult = date(2006, 8, 24).at(22, 30, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val later = when (val tryResult = date(2019, 1, 31).at(21, 0, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(earlier.durationUntil(later) == SignedDuration.fromHours(109031) + SignedDuration.fromMins(30))
     * // Flipping the dates is fine, but you'll get a negative span.
     * check(later.durationUntil(earlier) == -SignedDuration.fromHours(109031) + -SignedDuration.fromMins(30))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: difference with [Zoned.until]
     *
     * The main difference between this routine and `Zoned.until` is that
     * the latter can return units other than a 96-bit integer of nanoseconds.
     * While a 96-bit integer of nanoseconds can be converted into other units
     * like hours, this can only be done for uniform units. (Uniform units are
     * units for which each individual unit always corresponds to the same
     * elapsed time regardless of the datetime it is relative to.) This can't
     * be done for units like years, months or days.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.SignedDuration
     * import jiff.Span
     * import jiff.SpanRound
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.date
     *
     * val zdt1 = when (val tryResult = date(2024, 3, 10).at(0, 0, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = date(2024, 3, 11).at(0, 0, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = zdt1.until(Pair(Unit.Day, zdt2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(RustAllocString.from("$span") == "1d")
     * val duration = zdt1.durationUntil(zdt2)
     * // This day was only 23 hours long!
     * check(duration == SignedDuration.fromHours(23))
     * // There's no way to extract years, months or days from the signed
     * // duration like one might extract hours (because every hour
     * // is the same length). Instead, you actually have to convert
     * // it to a span and then balance it by providing a relative date!
     * val options = SpanRound.new().largest(Unit.Day).relative(zdt1)
     * val span1 = when (val tryResult = when (val tryResult = Span.tryFrom(duration)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.round(options)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(RustAllocString.from("$span1") == "1d")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: getting an unsigned duration
     *
     * If you're looking to find the duration between two zoned datetimes as
     * a [std.time.Duration], you'll need to use this method to get a
     * [SignedDuration] and then convert it to a `std.time.Duration`:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import io.github.kotlinmania.rustlang.core.time.Duration
     * import jiff.civil.date
     *
     * val zdt1 = when (val tryResult = date(2024, 7, 1).at(0, 0, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = date(2024, 8, 1).at(0, 0, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val duration = when (val tryResult = Duration.tryFrom(zdt1.durationUntil(zdt2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(duration == Duration.fromSecs(31 * 24 * 60 * 60))
     * // Note that unsigned durations cannot represent all
     * // possible differences! If the duration would be negative,
     * // then the conversion fails:
     * check(Duration.tryFrom(zdt2.durationUntil(zdt1)).isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun durationUntil(other: Zoned): SignedDuration = SignedDuration.zonedUntil(this, other)

    /**
     * This routine is identical to [Zoned.durationUntil], but the
     * order of the parameters is flipped.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.SignedDuration
     * import jiff.civil.date
     *
     * val earlier = when (val tryResult = date(2006, 8, 24).at(22, 30, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val later = when (val tryResult = date(2019, 1, 31).at(21, 0, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(later.durationSince(earlier) == SignedDuration.fromHours(109031) + SignedDuration.fromMins(30))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun durationSince(other: Zoned): SignedDuration = SignedDuration.zonedUntil(other, this)

    /**
     * Rounds this zoned datetime according to the [ZonedRound]
     * configuration given.
     *
     * The principal option is [ZonedRound.smallest], which allows one to
     * configure the smallest units in the returned zoned datetime. Rounding
     * is what determines whether that unit should keep its current value
     * or whether it should be incremented. Moreover, the amount it should
     * be incremented can be configured via [ZonedRound.increment].
     * Finally, the rounding strategy itself can be configured via
     * [ZonedRound.mode].
     *
     * Note that this routine is generic and accepts anything that
     * implements `Into<ZonedRound>`. Some notable implementations are:
     *
     * * `From<Unit> for ZonedRound`, which will automatically create a
     * `ZonedRound.new().smallest(unit)` from the unit provided.
     * * `From<(Unit, Long)> for ZonedRound`, which will automatically
     * create a `ZonedRound.new().smallest(unit).increment(number)` from
     * the unit and increment provided.
     *
     * # Errors
     *
     * This returns an error if the smallest unit configured on the given
     * [ZonedRound] is bigger than days. An error is also returned if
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
     * require arithmetic that exceeds the maximum zoned datetime value.
     *
     * # Example
     *
     * This is a basic example that demonstrates rounding a zoned datetime
     * to the nearest day. This also demonstrates calling this method with
     * the smallest unit directly, instead of constructing a `ZonedRound`
     * manually.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Unit
     * import jiff.civil.date
     *
     * // rounds up
     * val zdt = when (val tryResult = date(2024, 6, 19).at(15, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.round(Unit.Day)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 6, 20).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // rounds down
     * val zdt1 = when (val tryResult = date(2024, 6, 19).at(10, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt1.round(Unit.Day)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 6, 19).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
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
     * import jiff.Zoned
     * import jiff.ZonedRound
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 6, 19).at(15, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.round(Unit.Day)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 6, 20).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // The default will round up to the next day for any time past noon (as
     * // shown above), but using truncation rounding will always round down.
     * check(when (val tryResult = zdt.round(ZonedRound.new().smallest(Unit.Day).mode(RoundMode.Trunc))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 6, 19).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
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
     * val zdt = when (val tryResult = date(2024, 6, 19).at(15, 27, 29, 999999999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.round(Pair(Unit.Minute, 5))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 6, 19).at(15, 25, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // rounds up
     * val zdt1 = when (val tryResult = date(2024, 6, 19).at(15, 27, 30, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt1.round(Pair(Unit.Minute, 5))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 6, 19).at(15, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: behavior near time zone transitions
     *
     * When rounding this zoned datetime near time zone transitions (such as
     * DST), the "sensible" thing is done by default. Namely, rounding will
     * jump to the closest instant, even if the change in civil clock time is
     * large. For example, when rounding up into a gap, the civil clock time
     * will jump over the gap, but the corresponding change in the instant is
     * as one might expect:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Unit
     * import jiff.Zoned
     *
     * val zdt1: Zoned = when (val tryResult = "2024-03-10T01:59:00-05[America/NewYork]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = zdt1.round(Unit.Hour)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.toString() == "2024-03-10T03:00:00-04:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     *
     * Similarly, when rounding inside a fold, rounding will respect whether
     * it's the first or second time the clock has repeated the hour. For the
     * DST transition in New York on `2024 - 11 - 03` from offset `- 04` to `- 05`,
     * here is an example that rounds the first 1 o'clock hour:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Unit
     * import jiff.Zoned
     *
     * val zdt1: Zoned = when (val tryResult = "2024-11-03T01:59:01-04[America/NewYork]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = zdt1.round(Unit.Minute)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.toString() == "2024-11-03T01:59:00-04:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     *
     * And now the second 1 o'clock hour. Notice how the rounded result stays
     * in the second 1 o'clock hour.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Unit
     * import jiff.Zoned
     *
     * val zdt1: Zoned = when (val tryResult = "2024-11-03T01:59:01-05[America/NewYork]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = zdt1.round(Unit.Minute)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.toString() == "2024-11-03T01:59:00-05:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: overflow error
     *
     * This example demonstrates that it's possible for this operation to
     * result in an error from zoned datetime arithmetic overflow.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.Unit
     *
     * val zdt = when (val tryResult = Timestamp.MAX.inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.round(Unit.Day).isErr())
     * return Result.Ok(Unit)
     * ```
     *
     * This occurs because rounding to the nearest day for the maximum
     * timestamp would result in rounding up to the next day. But the next day
     * is greater than the maximum, and so this returns an error.
     */
    public open fun round(options: ZonedRound): Result<Zoned, Error> {
        val options1: ZonedRound = options
        return options1.round(this)
    }

    //
    // /// Return an iterator of periodic zoned datetimes determined by the given
    // /// span.
    // ///
    // /// The given span may be negative, in which case, the iterator will move
    // /// backwards through time. The iterator won't stop until either the span
    // /// itself overflows, or it would otherwise exceed the minimum or maximum
    // /// `Zoned` value.
    // ///
    // /// # Example: when to check a glucose monitor
    // ///
    // /// When my cat had diabetes, my veterinarian installed a glucose monitor
    // /// and instructed me to scan it about every 5 hours. This example lists
    // /// all of the times I need to scan it for the 2 days following its
    // /// installation:
    // ///
    // /// `
    // /// use jiff::(civil.datetime, ToSpan);
    // ///
    // /// let start = datetime(2023, 7, 15, 16, 30, 0, 0).inTz("America/NewYork")?;
    // /// let end = start.checkedAdd(2.days())?;
    // /// let mut scanTimes = vec[];
    // /// for zdt in start.series(5.hours()).takeWhile(|zdt| zdt <= end) (
    // ///     scanTimes.push(zdt.datetime());
    // /// )
    // /// assertEq(scanTimes, vec[
    // ///     datetime(2023, 7, 15, 16, 30, 0, 0),
    // ///     datetime(2023, 7, 15, 21, 30, 0, 0),
    // ///     datetime(2023, 7, 16, 2, 30, 0, 0),
    // ///     datetime(2023, 7, 16, 7, 30, 0, 0),
    // ///     datetime(2023, 7, 16, 12, 30, 0, 0),
    // ///     datetime(2023, 7, 16, 17, 30, 0, 0),
    // ///     datetime(2023, 7, 16, 22, 30, 0, 0),
    // ///     datetime(2023, 7, 17, 3, 30, 0, 0),
    // ///     datetime(2023, 7, 17, 8, 30, 0, 0),
    // ///     datetime(2023, 7, 17, 13, 30, 0, 0),
    // /// ]);
    // ///
    // /// # Ok::<(), Holder<dynamic std.error.Error>>(())
    // /// `
    // ///
    // /// # Example
    // ///
    // /// BREADCRUMBS: Maybe just remove ZonedSeries for now..?
    // ///
    // /// `
    // /// use jiff::(civil.date, ToSpan);
    // ///
    // /// let zdt = date(2011, 12, 28).inTz("Pacific/Apia")?;
    // /// let mut it = zdt.series(1.day());
    // /// assertEq(it.next(), Some(date(2011, 12, 28).inTz("Pacific/Apia")?));
    // /// assertEq(it.next(), Some(date(2011, 12, 29).inTz("Pacific/Apia")?));
    // /// assertEq(it.next(), Some(date(2011, 12, 30).inTz("Pacific/Apia")?));
    // /// assertEq(it.next(), Some(date(2011, 12, 31).inTz("Pacific/Apia")?));
    // /// assertEq(it.next(), Some(date(2012, 01, 01).inTz("Pacific/Apia")?));
    // ///
    // /// # Ok::<(), Holder<dynamic std.error.Error>>(())
    // /// `
    // @inline
    // pub fn series(self, period: Span) -> ZonedSeries (
    // ZonedSeries ( start: self, period, step: 0 )
    // )
    //
    public open fun intoParts(): List<Any?> {
        val inner = this.inner
        val timestamp = inner.timestamp
        val datetime = inner.datetime
        val offset = inner.offset
        val timeZone = inner.timeZone
        return listOf(timestamp, datetime, offset, timeZone)
    }

    /**
     * Parsing and formatting using a "printf"-style API.
     */
    /**
     * Formats this zoned datetime according to the given `format`.
     *
     * The format string uses a "printf"-style API where conversion
     * specifiers can be used as place holders to format components of
     * a datetime. For details on the specifiers supported, see the
     * [fmt.strtime] module documentation.
     *
     * # Warning
     *
     * The `strtime` module APIs do not support parsing or formatting with
     * IANA time zone identifiers. This means that if you format a zoned
     * datetime in a time zone like `America / NewYork` and then parse it back
     * again, the zoned datetime you get back will be a "fixed offset" zoned
     * datetime. This in turn means it will not perform daylight saving time
     * safe arithmetic.
     *
     * The `strtime` modules APIs are useful for ad hoc formatting and
     * parsing, but they shouldn't be used as an interchange format. For
     * an interchange format, the default `std.fmt.Display` and
     * `std.String.FromStr` trait implementations on `Zoned` are appropriate.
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
     * While the output of the Unix `date` command is likely locale specific,
     * this is what it looks like on my system:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 7, 15).at(16, 24, 59, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val string = zdt.strftime("%a %b %e %I:%M:%S %p %Z %Y").toString()
     * check(string == "Mon Jul 15 04:24:59 PM EDT 2024")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun strftime(format: List<UByte>): Display = Display(fmt = format, tm = this.into())

    /**
     * Converts a `Zoned` datetime into a human readable datetime string.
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
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 6, 15).at(7, 0, 0, 123000000).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(RustAllocString.from("$zdt") == "2024-06-15T07:00:00.123000-04:00[US/Eastern]")
     * // Precision values greater than 9 are clamped to 9.
     * check(RustAllocString.from("$zdt") == "2024-06-15T07:00:00.123000000-04:00[US/Eastern]")
     * // A precision of 0 implies the entire fractional
     * // component is always truncated.
     * check(RustAllocString.from("$zdt") == "2024-06-15T07:00:00-04:00[US/Eastern]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = run { f.append((this).toString()); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }

    /**
     * Converts a `Zoned` datetime into a RFC 9557 compliant string.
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
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 6, 15).at(7, 0, 0, 123000000).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(RustAllocString.from("$zdt") == "2024-06-15T07:00:00.123000-04:00[US/Eastern]")
     * // Precision values greater than 9 are clamped to 9.
     * check(RustAllocString.from("$zdt") == "2024-06-15T07:00:00.123000000-04:00[US/Eastern]")
     * // A precision of 0 implies the entire fractional
     * // component is always truncated.
     * check(RustAllocString.from("$zdt") == "2024-06-15T07:00:00-04:00[US/Eastern]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun fmtDisplay(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> {
        val precision = f.precision()?.let({ p -> UByte.tryFrom(p).unwrapOr(UByte.MAX_VALUE) })
        return DateTimePrinter.new().precision(precision).printZoned(this, StdFmtWrite(f)).mapErr({ io.github.kotlinmania.rustlang.core.fmt.Error() })
    }

    public open fun eq(rhs: Zoned): Boolean = this.timestamp().eq(rhs.timestamp())

    public open fun cmp(rhs: Zoned): Ordering = this.timestamp().cmp(rhs.timestamp())

    public open fun partialCmp(rhs: Zoned): Ordering? = this.cmp(rhs)

    public override fun hashCode(): Int {
        var state = 0
        state = 31 * state + (this.timestamp()).hashCode()
        return state
    }

    /**
     * Adds a span of time to a zoned datetime.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Zoned.checkedAdd].
     */
    public override fun add(rhs: Span): Zoned = (this.checkedAdd(rhs) ?: error("adding span to zoned datetime overflowed"))

    /**
     * Adds a span of time to a zoned datetime in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Zoned.checkedAdd].
     */
    public override fun addAssign(rhs: Span) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    /**
     * Subtracts a span of time from a zoned datetime.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Zoned.checkedSub].
     */
    public override fun sub(rhs: Span): Zoned = (this.checkedSub(rhs) ?: error("subtracting span from zoned datetime overflowed"))

    /**
     * Subtracts a span of time from a zoned datetime in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Zoned.checkedSub].
     */
    public override fun subAssign(rhs: Span) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    /**
     * Computes the span of time between two zoned datetimes.
     *
     * This will return a negative span when the zoned datetime being subtracted
     * is greater.
     *
     * Since this uses the default configuration for calculating a span between
     * two zoned datetimes (no rounding and largest units is days), this will
     * never panic or fail in any way.
     *
     * To configure the largest unit or enable rounding, use [Zoned.since].
     */
    public override fun sub(rhs: Zoned): Span = this.since(rhs).expect("since never fails when given Zoned")

    /**
     * Adds a signed duration of time to a zoned datetime.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Zoned.checkedAdd].
     */
    public override fun add(rhs: SignedDuration): Zoned = (this.checkedAdd(rhs) ?: error("adding signed duration to zoned datetime overflowed"))

    /**
     * Adds a signed duration of time to a zoned datetime in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Zoned.checkedAdd].
     */
    public override fun addAssign(rhs: SignedDuration) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    /**
     * Subtracts a signed duration of time from a zoned datetime.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Zoned.checkedSub].
     */
    public override fun sub(rhs: SignedDuration): Zoned = (this.checkedSub(rhs) ?: error("subtracting signed duration from zoned datetime overflowed"))

    /**
     * Subtracts a signed duration of time from a zoned datetime in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Zoned.checkedSub].
     */
    public override fun subAssign(rhs: SignedDuration) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    /**
     * Adds an unsigned duration of time to a zoned datetime.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Zoned.checkedAdd].
     */
    public override fun add(rhs: UnsignedDuration): Zoned = (this.checkedAdd(rhs) ?: error("adding unsigned duration to zoned datetime overflowed"))

    /**
     * Adds an unsigned duration of time to a zoned datetime in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Zoned.checkedAdd].
     */
    public override fun addAssign(rhs: UnsignedDuration) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    /**
     * Subtracts an unsigned duration of time from a zoned datetime.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Zoned.checkedSub].
     */
    public override fun sub(rhs: UnsignedDuration): Zoned = (this.checkedSub(rhs) ?: error("subtracting unsigned duration from zoned datetime overflowed"))

    /**
     * Subtracts an unsigned duration of time from a zoned datetime in place.
     *
     * This uses checked arithmetic and panics on overflow. To handle overflow
     * without panics, use [Zoned.checkedSub].
     */
    public override fun subAssign(rhs: UnsignedDuration) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    public open operator fun compareTo(other: Zoned): Int = when (this.cmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; Ordering.Equal -> 0 }

    public companion object {
        /**
         * Creates a new `Zoned` value from a specific instant in a particular
         * time zone. The time zone determines how to render the instant in time
         * into civil time. (Also known as "clock," "wall," "local" or "naive"
         * time.)
         *
         * To create a new zoned datetime from another with a particular field
         * value, use the methods on [ZonedWith] via [Zoned.with].
         *
         * # Construction from civil time
         *
         * A `Zoned` value can also be created from a civil time via the following
         * methods:
         *
         * * [DateTime.inTz] does a Time Zone Database lookup given a time
         * zone name string.
         * * [DateTime.toZoned] accepts a `TimeZone`.
         * * [Date.inTz] does a Time Zone Database lookup given a time zone
         * name string and attempts to use midnight as the clock time.
         * * [Date.toZoned] accepts a `TimeZone` and attempts to use midnight
         * as the clock time.
         *
         * Whenever one is converting from civil time to a zoned
         * datetime, it is possible for the civil time to be ambiguous.
         * That is, it might be a clock reading that could refer to
         * multiple possible instants in time, or it might be a clock
         * reading that never exists. The above routines will use a
         * [Disambiguation.Compatible]
         * strategy to automatically resolve these corner cases.
         *
         * If one wants to control how ambiguity is resolved (including
         * by returning an error), use [TimeZone.toAmbiguousZoned]
         * and select the desired strategy via a method on
         * [`AmbiguousZoned`](tz.AmbiguousZoned).
         *
         * # Example: What was the civil time in Tasmania at the Unix epoch?
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.Timestamp
         * import jiff.Zoned
         * import jiff.tz.TimeZone
         *
         * val tz = when (val tryResult = TimeZone.get("Australia/Tasmania")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * val zdt = Zoned.new(Timestamp.UNIX_EPOCH, tz)
         * check(zdt.toString() == "1970-01-01T11:00:00+11:00[Australia/Tasmania]")
         * return Result.Ok(Unit)
         * ```
         *
         * # Example: What was the civil time in New York when World War 1 ended?
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.civil.date
         *
         * val zdt1 = when (val tryResult = date(1918, 11, 11).at(11, 0, 0, 0).inTz("Europe/Paris")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * val zdt2 = when (val tryResult = zdt1.inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(zdt2.toString() == "1918-11-11T06:00:00-05:00[America/NewYork]")
         * return Result.Ok(Unit)
         * ```
         */
        public fun new(timestamp: Timestamp, timeZone: TimeZone): Zoned {
            val offset = timeZone.toOffset(timestamp)
            val datetime = offset.toDatetime(timestamp)
            val inner = ZonedInner(timestamp = timestamp, datetime = datetime, offset = offset, timeZone = timeZone)
            return Zoned(inner = inner)
        }

        /**
         * A crate internal constructor for building a `Zoned` from its
         * constituent parts.
         *
         * This should basically never be exposed, because it can be quite tricky
         * to get the parts correct.
         *
         * See `civil.DateTime.toZoned` for a use case for this routine. (Why
         * do you think? Perf!)
         */
        public fun fromParts(timestamp: Timestamp, timeZone: TimeZone, offset: Offset, datetime: DateTime): Zoned {
            val inner = ZonedInner(timestamp = timestamp, datetime = datetime, offset = offset, timeZone = timeZone)
            return Zoned(inner = inner)
        }

        /**
         * Parses a zoned datetime in `input` matching the given `format`.
         *
         * The format string uses a "printf"-style API where conversion
         * specifiers can be used as place holders to match components of
         * a datetime. For details on the specifiers supported, see the
         * [fmt.strtime] module documentation.
         *
         * # Warning
         *
         * The `strtime` module APIs do not require an IANA time zone identifier
         * to parse a `Zoned`. If one is not used, then if you format a zoned
         * datetime in a time zone like `America / NewYork` and then parse it back
         * again, the zoned datetime you get back will be a "fixed offset" zoned
         * datetime. This in turn means it will not perform daylight saving time
         * safe arithmetic.
         *
         * However, the `% Q` directive may be used to both format and parse an
         * IANA time zone identifier. It is strongly recommended to use this
         * directive whenever one is formatting or parsing `Zoned` values.
         *
         * # Errors
         *
         * This returns an error when parsing failed. This might happen because
         * the format string itself was invalid, or because the input didn't match
         * the format string.
         *
         * This also returns an error if there wasn't sufficient information to
         * construct a zoned datetime. For example, if an offset wasn't parsed.
         *
         * # Example
         *
         * This example shows how to parse a zoned datetime:
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.Zoned
         *
         * val zdt = when (val tryResult = Zoned.strptime("%F %H:%M %:Q", "2024-07-14 21:14 US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(zdt.toString() == "2024-07-14T21:14:00-04:00[US/Eastern]")
         * return Result.Ok(Unit)
         * ```
         */
        public fun strptime(format: AsRef<List<UByte>>, input: AsRef<List<UByte>>): Result<Zoned, Error> = parse(format, input).andThen({ tm -> tm.toZoned() })

        public fun default(): Zoned = Zoned.new(Timestamp.default(), TimeZone.UTC)

        /**
         * Parses a zoned timestamp from the Temporal datetime format.
         *
         * See the [`fmt.temporal`](fmt.temporal) for more information on
         * the precise format.
         *
         * Note that this is only enabled when the `std` feature
         * is enabled because it requires access to a global
         * [`TimeZoneDatabase`](tz.TimeZoneDatabase).
         */
        public fun fromStr(string: String): Result<Zoned, Error> = DEFAULT_DATETIME_PARSER.parseZoned(string)
    }
}

/**
 * The representation of a `Zoned`.
 *
 * This uses 4 different things: a timestamp, a datetime, an offset and a
 * time zone. This in turn makes `Zoned` a bit beefy (40 bytes on x86-64),
 * but I think this is probably the right trade off. (At time of writing,
 * 2024-07-04.)
 *
 * Technically speaking, the only essential fields here are timestamp and time
 * zone. The datetime and offset can both be unambiguously _computed_ from the
 * combination of a timestamp and a time zone. Indeed, just the timestamp and
 * the time zone was my initial representation. But as I developed the API of
 * this type, it became clearer that we should probably store the datetime and
 * offset as well.
 *
 * The main issue here is that in order to compute the datetime from a
 * timestamp and a time zone, you need to do two things:
 *
 * 1. First, compute the offset. This means doing a binary search on the TZif
 * data for the transition (or closest transition) matching the timestamp.
 * 2. Second, use the offset (from UTC) to convert the timestamp into a civil
 * datetime. This involves a "Unix time to Unix epoch days" conversion that
 * requires some heavy arithmetic.
 *
 * So if we don't store the datetime or offset, then we need to compute them
 * any time we need them. And the Temporal design really pushes heavily in
 * favor of treating the "instant in time" and "civil datetime" as two sides
 * to the same coin. That means users are very encouraged to just use whatever
 * they need. So if we are always computing the offset and datetime whenever
 * we need them, we're potentially punishing users for working with civil
 * datetimes. It just doesn't feel like the right trade-off.
 *
 * Instead, my idea here is that, ultimately, `Zoned` is meant to provide
 * a one-stop shop for "doing the right thing." Presenting that unified
 * abstraction comes with costs. And that if we want to expose cheaper ways
 * of performing at least some of the operations on `Zoned` by making fewer
 * assumptions, then we should probably endeavor to do that by exposing a
 * lower level API. I'm not sure what that would look like, so I think it
 * should be driven by use cases.
 *
 * Some other things I considered:
 *
 * * Use `Zoned(Arc<ZonedInner>)` to make `Zoned` pointer-sized. But I didn't
 * like this because it implies creating any new `Zoned` value requires an
 * allocation. Since a `TimeZone` internally uses an `Arc`, all it requires
 * today is a chunky memcpy and an atomic ref count increment.
 * * Use `OnceLock` shenanigans for the datetime and offset fields. This would
 * make `Zoned` even beefier and I wasn't totally clear how much this would
 * save us. And it would impose some (probably small) cost on every datetime
 * or offset access.
 * * Use a radically different design that permits a `Zoned` to be `Copy`.
 * I personally find it deeply annoying that `Zoned` is both the "main"
 * datetime type in Jiff and also the only one that doesn't implement `Copy`.
 * I explored some designs, but I couldn't figure out how to make it work in
 * a satisfying way. The main issue here is `TimeZone`. A `TimeZone` is a huge
 * chunk of data and the ergonomics of the `Zoned` API require being able to
 * access a `TimeZone` without the caller providing it explicitly. So to me,
 * the only real alternative here is to use some kind of integer handle into
 * a global time zone database. But now you all of a sudden need to worry
 * about synchronization for every time zone access and plausibly also garbage
 * collection. And this also complicates matters for using custom time zone
 * databases. So I ultimately came down on "Zoned is not Copy" as the least
 * awful choice. *heavy sigh*
 */
public open class ZonedInner(
    public var timestamp: Timestamp,
    public var datetime: DateTime,
    public var offset: Offset,
    public var timeZone: TimeZone,
) {
    public open fun clone(): ZonedInner = ZonedInner(timestamp, datetime, offset, timeZone)

    public companion object
}

//
// /// An iterator over periodic zoned datetimes, created by [Zoned.series].
// ///
// /// It is exhausted when the next value would exceed a [Span] or [Zoned]
// /// value.
// @derive(Clone, Debug)
// pub struct ZonedSeries (
// start: Zoned,
// period: Span,
// step: i64,
// )
//
// impl Iterator for ZonedSeries (
// type Item = Zoned;
//
// @inline
// fn next(self) -> Option<Zoned> (
// // let this = self.start.clone();
// // self.start = self.start.checkedAdd(self.period).ok()?;
// // Some(this)
// // This is how civil.DateTime series works. But this has a problem
// // for Zoned when there are time zone transitions that skip an entire
// // day. For example, Pacific/Api doesn't have a December 30, 2011.
// // For that case, the code above works better. But if you do it that
// // way, then you get the `jan31 + 1 month = feb28` and
// // `feb28 + 1 month = march28` problem. Where you would instead
// // expect jan31, feb28, mar31... I think.
// //
// // So I'm not quite sure how to resolve this particular conundrum.
// // And this is why ZonedSeries is currently not available.
// let span = self.period.checkedMul(self.step).ok()?;
// self.step = self.step.checkedAdd(1)?;
// let zdt = self.start.checkedAdd(span).ok()?;
// Some(zdt)
// )
// )
//

/**
 * Options for [Timestamp.checkedAdd] and [Timestamp.checkedSub].
 *
 * This type provides a way to ergonomically add one of a few different
 * duration types to a [Timestamp].
 *
 * The main way to construct values of this type is with its `From` trait
 * implementations:
 *
 * * `From<Span> for ZonedArithmetic` adds (or subtracts) the given span
 * to the receiver timestamp.
 * * `From<SignedDuration> for ZonedArithmetic` adds (or subtracts)
 * the given signed duration to the receiver timestamp.
 * * `From<std.time.Duration> for ZonedArithmetic` adds (or subtracts)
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
public open class ZonedArithmetic(
    public var duration: Duration,
) {
    public open fun clone(): ZonedArithmetic = ZonedArithmetic(duration)

    public open fun checkedAdd(zdt: Zoned): Result<Zoned, Error> {
        return when (val matchVal = when (val tryResult = this.duration.toSigned()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }) {
            is SDuration.Span -> {
                val (span) = matchVal
                zdt.checkedAddSpan(span)
            }
            is SDuration.Absolute -> {
                val (sdur) = matchVal
                zdt.checkedAddDuration(sdur)
            }
        }
    }

    public open fun checkedNeg(): Result<ZonedArithmetic, Error> {
        val duration = when (val tryResult = this.duration.checkedNeg()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZonedArithmetic, Error>(tryResult.errValue()) }
        return Result.Ok<ZonedArithmetic, Error>(ZonedArithmetic(duration = duration))
    }

    public open fun isNegative(): Boolean = this.duration.isNegative()

    public companion object {
        public fun from(span: Span): ZonedArithmetic {
            val duration = Duration.from(span)
            return ZonedArithmetic(duration = duration)
        }

        public fun from(sdur: SignedDuration): ZonedArithmetic {
            val duration = Duration.from(sdur)
            return ZonedArithmetic(duration = duration)
        }

        public fun from(udur: UnsignedDuration): ZonedArithmetic {
            val duration = Duration.from(udur)
            return ZonedArithmetic(duration = duration)
        }

        public fun fromSpan(span: Span): ZonedArithmetic = ZonedArithmetic.from(span)

        public fun fromSignedDuration(sdur: SignedDuration): ZonedArithmetic = ZonedArithmetic.from(sdur)

        public fun fromUnsignedDuration(udur: UnsignedDuration): ZonedArithmetic = ZonedArithmetic.from(udur)
    }
}

/**
 * Options for [Zoned.since] and [Zoned.until].
 *
 * This type provides a way to configure the calculation of spans between two
 * [Zoned] values. In particular, both `Zoned.since` and `Zoned.until`
 * accept anything that implements `Into<ZonedDifference>`. There are a few
 * key trait implementations that make this convenient:
 *
 * * `From<Zoned> for ZonedDifference` will construct a configuration
 * consisting of just the zoned datetime. So for example, `zdt1.since(zdt2)`
 * returns the span from `zdt2` to `zdt1`.
 * * `From<(Unit, Zoned)>` is a convenient way to specify the largest units
 * that should be present on the span returned. By default, the largest units
 * are days. Using this trait implementation is equivalent to
 * `ZonedDifference.new(zdt).largest(unit)`.
 *
 * One can also provide a `ZonedDifference` value directly. Doing so
 * is necessary to use the rounding features of calculating a span. For
 * example, setting the smallest unit (defaults to [Unit.Nanosecond]), the
 * rounding mode (defaults to [RoundMode.Trunc]) and the rounding increment
 * (defaults to `1`). The defaults are selected such that no rounding occurs.
 *
 * Rounding a span as part of calculating it is provided as a convenience.
 * Callers may choose to round the span as a distinct step via
 * [Span.round], but callers may need to provide a reference date
 * for rounding larger units. By coupling rounding with routines like
 * [Zoned.since], the reference date can be set automatically based on
 * the input to `Zoned.since`.
 *
 * # Example
 *
 * This example shows how to round a span between two zoned datetimes to the
 * nearest half-hour, with ties breaking away from zero.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.RoundMode
 * import jiff.ToSpan
 * import jiff.Unit
 * import jiff.Zoned
 * import jiff.ZonedDifference
 *
 * val zdt1 = when (val tryResult = "2024-03-15 08:14:00.123456789[America/NewYork]".parse<Zoned>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val zdt2 = when (val tryResult = "2030-03-22 15:00[America/NewYork]".parse<Zoned>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val span = when (val tryResult = zdt1.until(ZonedDifference.new(zdt2).smallest(Unit.Minute).largest(Unit.Year).mode(RoundMode.HalfExpand).increment(30))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(span == 6.years().days(7).hours(7).fieldwise())
 * return Result.Ok(Unit)
 * ```
 */
public open class ZonedDifference(
    public var zoned: Zoned,
    public var round: SpanRound,
) {
    public open fun clone(): ZonedDifference = ZonedDifference(zoned, round)

    /**
     * Set the smallest units allowed in the span returned.
     *
     * When a largest unit is not specified and the smallest unit is hours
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
     * This shows how to round a span between two zoned datetimes to the
     * nearest number of weeks.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.Zoned
     * import jiff.ZonedDifference
     *
     * val zdt1 = when (val tryResult = "2024-03-15 08:14[America/NewYork]".parse<Zoned>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = "2030-11-22 08:30[America/NewYork]".parse<Zoned>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = zdt1.until(ZonedDifference.new(zdt2).smallest(Unit.Week).largest(Unit.Week).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(RustAllocString.from("$span") == "349w")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun smallest(unit: Unit): ZonedDifference = this.let { structBase0 -> ZonedDifference(zoned = structBase0.zoned, round = this.round.smallest(unit)) }

    /**
     * Set the largest units allowed in the span returned.
     *
     * When a largest unit is not specified and the smallest unit is hours
     * or greater, then the largest unit is automatically set to be equal to
     * the smallest unit. Otherwise, when the largest unit is not specified,
     * it is set to hours.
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
     * This shows how to round a span between two zoned datetimes to units no
     * bigger than seconds.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.Zoned
     * import jiff.ZonedDifference
     *
     * val zdt1 = when (val tryResult = "2024-03-15 08:14[America/NewYork]".parse<Zoned>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = "2030-11-22 08:30[America/NewYork]".parse<Zoned>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = zdt1.until(ZonedDifference.new(zdt2).largest(Unit.Second))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span.toString() == "PT211079760S")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun largest(unit: Unit): ZonedDifference = this.let { structBase1 -> ZonedDifference(zoned = structBase1.zoned, round = this.round.largest(unit)) }

    /**
     * Set the rounding mode.
     *
     * This defaults to [RoundMode.Trunc] since it's plausible that
     * rounding "up" in the context of computing the span between
     * two zoned datetimes could be surprising in a number of cases. The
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
     * import jiff.Zoned
     * import jiff.ZonedDifference
     *
     * val zdt1 = when (val tryResult = "2024-03-15 08:10[America/NewYork]".parse<Zoned>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = "2024-03-15 08:11[America/NewYork]".parse<Zoned>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = zdt1.until(ZonedDifference.new(zdt2).smallest(Unit.Hour).mode(RoundMode.Ceil))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Only one minute elapsed, but we asked to always round up!
     * check(span == 1.hour().fieldwise())
     * // Since `Ceil` always rounds toward positive infinity, the behavior
     * // flips for a negative span.
     * val span1 = when (val tryResult = zdt1.since(ZonedDifference.new(zdt2).smallest(Unit.Hour).mode(RoundMode.Ceil))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span1 == 0.hour().fieldwise())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun mode(mode: RoundMode): ZonedDifference = this.let { structBase2 -> ZonedDifference(zoned = structBase2.zoned, round = this.round.mode(mode)) }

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
     * This shows how to round the span between two zoned datetimes to the
     * nearest 5 minute increment.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.Zoned
     * import jiff.ZonedDifference
     *
     * val zdt1 = when (val tryResult = "2024-03-15 08:19[America/NewYork]".parse<Zoned>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = "2024-03-15 12:52[America/NewYork]".parse<Zoned>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val span = when (val tryResult = zdt1.until(ZonedDifference.new(zdt2).smallest(Unit.Minute).increment(5).mode(RoundMode.HalfExpand))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(RustAllocString.from("$span") == "4h 35m")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun increment(increment: Long): ZonedDifference = this.let { structBase3 -> ZonedDifference(zoned = structBase3.zoned, round = this.round.increment(increment)) }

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
    public open fun untilWithLargestUnit(zdt1: Zoned): Result<Span, Error> {
        val zdt2 = this.zoned
        val sign = sign(zdt2, zdt1)
        if (sign == 0) {
            return Result.Ok<Span, Error>(Span.new())
        }
        val largest = (this.round.getLargest() ?: this.round.getSmallest().max(Unit.Hour))
        if (largest < Unit.Day) {
            return zdt1.timestamp().until(Pair(largest, zdt2.timestamp()))
        }
        if (zdt1.timeZone() != zdt2.timeZone()) {
            return err(err("computing the span between zoned datetimes, with {largest} units, requires that the time zones are equivalent, but {zdt1} and {zdt2} have distinct time zones", largest = largest.singular()))
        }
        val tz = zdt1.timeZone()
        var (dt1, dt2) = Pair(zdt1.datetime(), zdt2.datetime())
        var dayCorrect: SpanDays = c(0L).rinto()
        if (-sign == dt1.time().untilNanoseconds(dt2.time()).signum()) {
            dayCorrect += c(1L)
        }
        var mid =
            when (val tryResult = dt2.date().checkedAdd(Span.new().daysRanged(dayCorrect * -sign)).withContext({
                err("failed to add {days} days to date in {dt2}", days = dayCorrect * -sign)
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }.toDatetime(dt1.time())
        var zmid: Zoned =
            when (val tryResult = mid.toZoned(tz.clone()).withContext({
                err("failed to convert intermediate datetime {mid} to zoned timestamp in time zone {tz}", tz = tz.diagnosticName())
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
        if (sign(zdt2, zmid) == -sign) {
            if (sign == -1) {
                error("this should be an error")
            }
            dayCorrect += c(1L)
            mid = when (val tryResult = dt2.date().checkedAdd(Span.new().daysRanged(dayCorrect * -sign)).withContext({
                err("failed to add {days} days to date in {dt2}", days = dayCorrect * -sign)
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }.toDatetime(dt1.time())
            zmid = when (val tryResult = mid.toZoned(tz.clone()).withContext({
                err("failed to convert intermediate datetime {mid} to zoned timestamp in time zone {tz}", tz = tz.diagnosticName())
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
            if (sign(zdt2, zmid) == -sign) {
                error("this should be an error too")
            }
        }
        val remainderNano = zdt2.timestamp().asNanosecondRanged() - zmid.timestamp().asNanosecondRanged()
        dt2 = mid
        val dateSpan = when (val tryResult = dt1.date().until(Pair(largest, dt2.date()))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(Span.fromInvariantNanoseconds(Unit.Hour, remainderNano).expect("difference between time always fits in span").yearsRanged(dateSpan.getYearsRanged()).monthsRanged(dateSpan.getMonthsRanged()).weeksRanged(dateSpan.getWeeksRanged()).daysRanged(dateSpan.getDaysRanged()))
    }

    public companion object {
        /**
         * Create a new default configuration for computing the span between the
         * given zoned datetime and some other zoned datetime (specified as the
         * receiver in [Zoned.since] or [Zoned.until]).
         */
        public fun new(zoned: Zoned): ZonedDifference {
            // We use truncation rounding by default since it seems that's
            // what is generally expected when computing the difference between
            // datetimes.
            //
            // See: https://github.com/tc39/proposal-temporal/issues/1122
            val round = SpanRound.new().mode(RoundMode.Trunc)
            return ZonedDifference(zoned = zoned, round = round)
        }

        public fun from(zdt: Zoned): ZonedDifference = ZonedDifference.new(zdt)

        public fun from(tupleArg0: Pair<Unit, Zoned>): ZonedDifference {
            val (largest, zdt) = tupleArg0
            return ZonedDifference.new(zdt).largest(largest)
        }
    }
}

/**
 * Options for [Zoned.round].
 *
 * This type provides a way to configure the rounding of a zoned datetime. In
 * particular, `Zoned.round` accepts anything that implements the
 * `Into<ZonedRound>` trait. There are some trait implementations that
 * therefore make calling `Zoned.round` in some common cases more
 * ergonomic:
 *
 * * `From<Unit> for ZonedRound` will construct a rounding
 * configuration that rounds to the unit given. Specifically,
 * `ZonedRound.new().smallest(unit)`.
 * * `From<(Unit, Long)> for ZonedRound` is like the one above, but also
 * specifies the rounding increment for [ZonedRound.increment].
 *
 * Note that in the default configuration, no rounding occurs.
 *
 * # Example
 *
 * This example shows how to round a zoned datetime to the nearest second:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Unit
 * import jiff.Zoned
 * import jiff.civil.date
 *
 * val zdt: Zoned = when (val tryResult = "2024-06-20 16:24:59.5[America/NewYork]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = zdt.round(Unit.Second)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 6, 20).at(16, 25, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * return Result.Ok(Unit)
 * ```
 *
 * The above makes use of the fact that `Unit` implements
 * `Into<ZonedRound>`. If you want to change the rounding mode to, say,
 * truncation, then you'll need to construct a `ZonedRound` explicitly
 * since there are no convenience `Into` trait implementations for
 * [RoundMode].
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.RoundMode
 * import jiff.Unit
 * import jiff.Zoned
 * import jiff.ZonedRound
 * import jiff.civil.date
 *
 * val zdt: Zoned = when (val tryResult = "2024-06-20 16:24:59.5[America/NewYork]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = zdt.round(ZonedRound.new().smallest(Unit.Second).mode(RoundMode.Trunc))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 6, 20).at(16, 24, 59, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * return Result.Ok(Unit)
 * ```
 */
public open class ZonedRound(
    internal var round: DateTimeRound,
) {
    public open fun clone(): ZonedRound = ZonedRound(round)

    /**
     * Set the smallest units allowed in the zoned datetime returned after
     * rounding.
     *
     * Any units below the smallest configured unit will be used, along
     * with the rounding increment and rounding mode, to determine
     * the value of the smallest unit. For example, when rounding
     * `2024 - 06 - 20T03: 25: 30[America / NewYork]` to the nearest minute, the `30`
     * second unit will result in rounding the minute unit of `25` up to `26`
     * and zeroing out everything below minutes.
     *
     * This defaults to [Unit.Nanosecond].
     *
     * # Errors
     *
     * The smallest units must be no greater than [Unit.Day]. And when the
     * smallest unit is `Unit.Day`, the rounding increment must be equal to
     * `1`. Otherwise an error will be returned from [Zoned.round].
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Unit
     * import jiff.ZonedRound
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 6, 20).at(3, 25, 30, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.round(ZonedRound.new().smallest(Unit.Minute))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 6, 20).at(3, 26, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // Or, utilize the `From<Unit> for ZonedRound` impl:
     * check(when (val tryResult = zdt.round(Unit.Minute)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 6, 20).at(3, 26, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun smallest(unit: Unit): ZonedRound = ZonedRound(round = this.round.smallest(unit))

    /**
     * Set the rounding mode.
     *
     * This defaults to [RoundMode.HalfExpand], which rounds away from
     * zero. It matches the kind of rounding you might have been taught in
     * school.
     *
     * # Example
     *
     * This shows how to always round zoned datetimes up towards positive
     * infinity.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.Unit
     * import jiff.Zoned
     * import jiff.ZonedRound
     * import jiff.civil.date
     *
     * val zdt: Zoned = when (val tryResult = "2024-06-20 03:25:01[America/NewYork]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.round(ZonedRound.new().smallest(Unit.Minute).mode(RoundMode.Ceil))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 6, 20).at(3, 26, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun mode(mode: RoundMode): ZonedRound = ZonedRound(round = this.round.mode(mode))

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
     * be `1` or else [Zoned.round] will return an error.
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
     * This example shows how to round a zoned datetime to the nearest 10
     * minute increment.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.RoundMode
     * import jiff.Unit
     * import jiff.Zoned
     * import jiff.ZonedRound
     * import jiff.civil.date
     *
     * val zdt: Zoned = when (val tryResult = "2024-06-20 03:24:59[America/NewYork]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.round(Pair(Unit.Minute, 10))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 6, 20).at(3, 20, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun increment(increment: Long): ZonedRound = ZonedRound(round = this.round.increment(increment))

    /**
     * Does the actual rounding.
     *
     * Most of the work is farmed out to civil datetime rounding.
     */
    public open fun round(zdt: Zoned): Result<Zoned, Error> {
        val start = zdt.datetime()
        val dayLength = when (val tryResult = dayLength(start, zdt.timeZone().clone()).withContext({ err("failed to find length of day for {zdt}") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        val end = when (val tryResult = this.round.round(dayLength, start)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        // Like in the ZonedWith API, in order to avoid small changes to clock
        // time hitting a 1 hour disambiguation shift, we use offset conflict
        // resolution to do our best to "prefer" the offset we already have.
        val amb = when (val tryResult = OffsetConflict.PreferOffset.resolve(end, zdt.offset(), zdt.timeZone().clone())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        return amb.compatible()
    }

    public companion object {
        /**
         * Create a new default configuration for rounding a [Zoned].
         */
        public fun new(): ZonedRound = ZonedRound(round = DateTimeRound.new())

        public fun default(): ZonedRound = ZonedRound.new()

        public fun from(unit: Unit): ZonedRound = ZonedRound.default().smallest(unit)

        public fun from(tupleArg0: Pair<Unit, Long>): ZonedRound {
            val (unit, increment) = tupleArg0
            return ZonedRound.from(unit).increment(increment)
        }
    }
}

/**
 * A builder for setting the fields on a [Zoned].
 *
 * This builder is constructed via [Zoned.with].
 *
 * # Example
 *
 * The builder ensures one can chain together the individual components of a
 * zoned datetime without it failing at an intermediate step. For example,
 * if you had a date of `2024 - 10 - 31T00: 00: 00[America / NewYork]` and wanted
 * to change both the day and the month, and each setting was validated
 * independent of the other, you would need to be careful to set the day first
 * and then the month. In some cases, you would need to set the month first
 * and then the day!
 *
 * But with the builder, you can set values in any order:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 *
 * val zdt1 = when (val tryResult = date(2024, 10, 31).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val zdt2 = when (val tryResult = zdt1.with().month(11).day(30).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(zdt2 == when (val tryResult = date(2024, 11, 30).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * val zdt11 = when (val tryResult = date(2024, 4, 30).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val zdt21 = when (val tryResult = zdt11.with().day(31).month(7).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(zdt21 == when (val tryResult = date(2024, 7, 31).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * return Result.Ok(Unit)
 * ```
 */
public open class ZonedWith(
    public var original: Zoned,
    public var datetimeWith: DateTimeWith,
    internal var offset: Offset?,
    internal var disambiguation: Disambiguation,
    internal var offsetConflict: OffsetConflict,
) {
    public open fun clone(): ZonedWith = ZonedWith(original, datetimeWith, offset, disambiguation, offsetConflict)

    /**
     * Create a new `Zoned` from the fields set on this configuration.
     *
     * An error occurs when the fields combine to an invalid zoned datetime.
     *
     * For any fields not set on this configuration, the values are taken from
     * the [Zoned] that originally created this configuration. When no
     * values are set, this routine is guaranteed to succeed and will always
     * return the original zoned datetime without modification.
     *
     * # Example
     *
     * This creates a zoned datetime corresponding to the last day in the year
     * at noon:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2023, 1, 1).at(12, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.with().dayOfYearNoLeap(365).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2023, 12, 31).at(12, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // It also works with leap years for the same input:
     * val zdt1 = when (val tryResult = date(2024, 1, 1).at(12, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt1.with().dayOfYearNoLeap(365).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 12, 31).at(12, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: error for invalid zoned datetime
     *
     * If the fields combine to form an invalid datetime, then an error is
     * returned:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 11, 30).at(15, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.with().day(31).build().isErr())
     * val zdt1 = when (val tryResult = date(2024, 2, 29).at(15, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.with().year(2023).build().isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun build(): Result<Zoned, Error> {
        val dt = when (val tryResult = this.datetimeWith.build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        val tupleVal = this.original.intoParts()
        val offset = tupleVal[2] as Offset
        val timeZone = tupleVal[3] as TimeZone
        val offset1 = (this.offset ?: offset)
        val ambiguous = when (val tryResult = this.offsetConflict.resolve(dt, offset1, timeZone)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        return ambiguous.disambiguate(this.disambiguation)
    }

    /**
     * Set the year, month and day fields via the `Date` given.
     *
     * This overrides any previous year, month or day settings.
     *
     * # Example
     *
     * This shows how to create a new zoned datetime with a different date:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt1 = when (val tryResult = date(2005, 11, 5).at(15, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = zdt1.with().date(date(2017, 10, 31)).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // The date changes but the time remains the same.
     * check(zdt2 == when (val tryResult = date(2017, 10, 31).at(15, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun date(date: Date): ZonedWith = this.let { structBase4 -> ZonedWith(original = structBase4.original, datetimeWith = this.datetimeWith.date(date), offset = structBase4.offset, disambiguation = structBase4.disambiguation, offsetConflict = structBase4.offsetConflict) }

    /**
     * Set the hour, minute, second, millisecond, microsecond and nanosecond
     * fields via the `Time` given.
     *
     * This overrides any previous hour, minute, second, millisecond,
     * microsecond, nanosecond or subsecond nanosecond settings.
     *
     * # Example
     *
     * This shows how to create a new zoned datetime with a different time:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.civil.time
     *
     * val zdt1 = when (val tryResult = date(2005, 11, 5).at(15, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = zdt1.with().time(time(23, 59, 59, 123456789)).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // The time changes but the date remains the same.
     * check(zdt2 == when (val tryResult = date(2005, 11, 5).at(23, 59, 59, 123456789).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun time(time: Time): ZonedWith = this.let { structBase5 -> ZonedWith(original = structBase5.original, datetimeWith = this.datetimeWith.time(time), offset = structBase5.offset, disambiguation = structBase5.disambiguation, offsetConflict = structBase5.offsetConflict) }

    /**
     * Set the year field on a [Zoned].
     *
     * One can access this value via [Zoned.year].
     *
     * This overrides any previous year settings.
     *
     * # Errors
     *
     * This returns an error when [ZonedWith.build] is called if the
     * given year is outside the range `- 9999 ..= 9999`. This can also return an
     * error if the resulting date is otherwise invalid.
     *
     * # Example
     *
     * This shows how to create a new zoned datetime with a different year:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt1 = when (val tryResult = date(2005, 11, 5).at(15, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.year() == 2005)
     * val zdt2 = when (val tryResult = zdt1.with().year(2007).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.year() == 2007)
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: only changing the year can fail
     *
     * For example, while `2024 - 02 - 29T01: 30: 00[America / NewYork]` is valid,
     * `2023 - 02 - 29T01: 30: 00[America / NewYork]` is not:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 2, 29).at(1, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.with().year(2023).build().isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun year(year: Short): ZonedWith = this.let { structBase6 -> ZonedWith(original = structBase6.original, datetimeWith = this.datetimeWith.year(year), offset = structBase6.offset, disambiguation = structBase6.disambiguation, offsetConflict = structBase6.offsetConflict) }

    /**
     * Set the year of a zoned datetime via its era and its non-negative
     * numeric component.
     *
     * One can access this value via [Zoned.eraYear].
     *
     * # Errors
     *
     * This returns an error when [ZonedWith.build] is called if the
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
     * val zdt1 = when (val tryResult = date(2005, 11, 5).at(8, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.year() == 2005)
     * val zdt2 = when (val tryResult = zdt1.with().eraYear(2007, Era.CE).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.year() == 2007)
     * // CE years are always positive and can be at most 9999:
     * check(zdt1.with().eraYear(-5, Era.CE).build().isErr())
     * check(zdt1.with().eraYear(10000, Era.CE).build().isErr())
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
     * val zdt1 = when (val tryResult = date(-27, 7, 1).at(8, 22, 30, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.year() == -27)
     * check(zdt1.eraYear() == Pair(28, Era.BCE))
     * val zdt2 = when (val tryResult = zdt1.with().eraYear(509, Era.BCE).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.year() == -508)
     * check(zdt2.eraYear() == Pair(509, Era.BCE))
     * val zdt21 = when (val tryResult = zdt1.with().eraYear(10000, Era.BCE).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt21.year() == -9999)
     * check(zdt21.eraYear() == Pair(10000, Era.BCE))
     * // BCE years are always positive and can be at most 10000:
     * check(zdt1.with().eraYear(-5, Era.BCE).build().isErr())
     * check(zdt1.with().eraYear(10001, Era.BCE).build().isErr())
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: overrides `ZonedWith.year`
     *
     * Setting this option will override any previous `ZonedWith.year`
     * option:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Era
     * import jiff.civil.date
     *
     * val zdt1 = when (val tryResult = date(2024, 7, 2).at(10, 27, 10, 123).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = zdt1.with().year(2000).eraYear(1900, Era.CE).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2 == when (val tryResult = date(1900, 7, 2).at(10, 27, 10, 123).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     *
     * Similarly, `ZonedWith.year` will override any previous call to
     * `ZonedWith.eraYear`:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Era
     * import jiff.civil.date
     *
     * val zdt1 = when (val tryResult = date(2024, 7, 2).at(19, 0, 1, 1).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = zdt1.with().eraYear(1900, Era.CE).year(2000).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2 == when (val tryResult = date(2000, 7, 2).at(19, 0, 1, 1).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun eraYear(year: Short, era: Era): ZonedWith = this.let { structBase7 -> ZonedWith(original = structBase7.original, datetimeWith = this.datetimeWith.eraYear(year, era), offset = structBase7.offset, disambiguation = structBase7.disambiguation, offsetConflict = structBase7.offsetConflict) }

    /**
     * Set the month field on a [Zoned].
     *
     * One can access this value via [Zoned.month].
     *
     * This overrides any previous month settings.
     *
     * # Errors
     *
     * This returns an error when [ZonedWith.build] is called if the
     * given month is outside the range `1 ..= 12`. This can also return an
     * error if the resulting date is otherwise invalid.
     *
     * # Example
     *
     * This shows how to create a new zoned datetime with a different month:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt1 = when (val tryResult = date(2005, 11, 5).at(18, 3, 59, 123456789).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.month() == 11)
     * val zdt2 = when (val tryResult = zdt1.with().month(6).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.month() == 6)
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: only changing the month can fail
     *
     * For example, while `2024 - 10 - 31T00: 00: 00[America / NewYork]` is valid,
     * `2024 - 11 - 31T00: 00: 00[America / NewYork]` is not:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 10, 31).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.with().month(11).build().isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun month(month: Byte): ZonedWith = this.let { structBase8 -> ZonedWith(original = structBase8.original, datetimeWith = this.datetimeWith.month(month), offset = structBase8.offset, disambiguation = structBase8.disambiguation, offsetConflict = structBase8.offsetConflict) }

    /**
     * Set the day field on a [Zoned].
     *
     * One can access this value via [Zoned.day].
     *
     * This overrides any previous day settings.
     *
     * # Errors
     *
     * This returns an error when [ZonedWith.build] is called if the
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
     * val zdt1 = when (val tryResult = date(2024, 2, 5).at(21, 59, 1, 999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.day() == 5)
     * val zdt2 = when (val tryResult = zdt1.with().day(10).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.day() == 10)
     * val zdt3 = when (val tryResult = zdt1.with().day(29).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt3.day() == 29)
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: changing only the day can fail
     *
     * This shows some examples that will fail:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt1 = when (val tryResult = date(2023, 2, 5).at(22, 58, 58, 9999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // 2023 is not a leap year
     * check(zdt1.with().day(29).build().isErr())
     * // September has 30 days, not 31.
     * val zdt11 = when (val tryResult = date(2023, 9, 5).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt11.with().day(31).build().isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun day(day: Byte): ZonedWith = this.let { structBase9 -> ZonedWith(original = structBase9.original, datetimeWith = this.datetimeWith.day(day), offset = structBase9.offset, disambiguation = structBase9.disambiguation, offsetConflict = structBase9.offsetConflict) }

    /**
     * Set the day field on a [Zoned] via the ordinal number of a day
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
     * This returns an error when [ZonedWith.build] is called if the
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
     * val zdt = when (val tryResult = date(2024, 1, 1).at(23, 59, 59, 999999999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.with().dayOfYear(60).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 2, 29).at(23, 59, 59, 999999999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     *
     * But for non-leap years, day 60 is March 1:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2023, 1, 1).at(23, 59, 59, 999999999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.with().dayOfYear(60).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2023, 3, 1).at(23, 59, 59, 999999999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     *
     * And using `366` for a non-leap year will result in an error, since
     * non-leap years only have 365 days:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2023, 1, 1).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.with().dayOfYear(366).build().isErr())
     * // The maximal year is not a leap year, so it returns an error too.
     * val zdt1 = when (val tryResult = date(9999, 1, 1).at(0, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.with().dayOfYear(366).build().isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun dayOfYear(day: Short): ZonedWith = this.let { structBase10 -> ZonedWith(original = structBase10.original, datetimeWith = this.datetimeWith.dayOfYear(day), offset = structBase10.offset, disambiguation = structBase10.disambiguation, offsetConflict = structBase10.offsetConflict) }

    /**
     * Set the day field on a [Zoned] via the ordinal number of a day
     * within a year, but ignoring leap years.
     *
     * When used, any settings for month are ignored since the month is
     * determined by the day of the year.
     *
     * The valid values for `day` are `1 ..= 365`. The value `365` always
     * corresponds to the last day of the year, even for leap years. It is
     * impossible for this routine to return a zoned datetime corresponding to
     * February 29. (Unless there is a relevant time zone transition that
     * provokes disambiguation that shifts the datetime into February 29.)
     *
     * This overrides any previous day settings.
     *
     * # Errors
     *
     * This returns an error when [ZonedWith.build] is called if the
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
     * val zdt = when (val tryResult = date(2023, 1, 1).at(23, 59, 59, 999999999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.with().dayOfYearNoLeap(60).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2023, 3, 1).at(23, 59, 59, 999999999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * val zdt1 = when (val tryResult = date(2024, 1, 1).at(23, 59, 59, 999999999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt1.with().dayOfYearNoLeap(60).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = date(2024, 3, 1).at(23, 59, 59, 999999999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     *
     * And using `365` for any year will always yield the last day of the
     * year:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz.Offset
     * import jiff.tz.TimeZone
     *
     * val zdt = when (val tryResult = date(2023, 1, 1).at(23, 59, 59, 999999999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt.with().dayOfYearNoLeap(365).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = zdt.lastOfYear()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * val zdt1 = when (val tryResult = date(2024, 1, 1).at(23, 59, 59, 999999999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt1.with().dayOfYearNoLeap(365).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = zdt1.lastOfYear()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // Careful at the boundaries. The last day of the year isn't
     * // representable with all time zones. For example:
     * val zdt2 = when (val tryResult = date(9999, 1, 1).at(23, 59, 59, 999999999).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.with().dayOfYearNoLeap(365).build().isErr())
     * // But with other time zones, it works okay:
     * val zdt3 = when (val tryResult = date(9999, 1, 1).at(23, 59, 59, 999999999).toZoned(TimeZone.fixed(Offset.MAX))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = zdt3.with().dayOfYearNoLeap(365).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = zdt3.lastOfYear()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     *
     * A value of `366` is out of bounds, even for leap years:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 1, 1).at(5, 30, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.with().dayOfYearNoLeap(366).build().isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun dayOfYearNoLeap(day: Short): ZonedWith = this.let { structBase11 -> ZonedWith(original = structBase11.original, datetimeWith = this.datetimeWith.dayOfYearNoLeap(day), offset = structBase11.offset, disambiguation = structBase11.disambiguation, offsetConflict = structBase11.offsetConflict) }

    /**
     * Set the hour field on a [Zoned].
     *
     * One can access this value via [Zoned.hour].
     *
     * This overrides any previous hour settings.
     *
     * # Errors
     *
     * This returns an error when [ZonedWith.build] is called if the
     * given hour is outside the range `0 ..= 23`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val zdt1 = when (val tryResult = time(15, 21, 59, 0).on(2010, 6, 1).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.hour() == 15)
     * val zdt2 = when (val tryResult = zdt1.with().hour(3).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.hour() == 3)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun hour(hour: Byte): ZonedWith = this.let { structBase12 -> ZonedWith(original = structBase12.original, datetimeWith = this.datetimeWith.hour(hour), offset = structBase12.offset, disambiguation = structBase12.disambiguation, offsetConflict = structBase12.offsetConflict) }

    /**
     * Set the minute field on a [Zoned].
     *
     * One can access this value via [Zoned.minute].
     *
     * This overrides any previous minute settings.
     *
     * # Errors
     *
     * This returns an error when [ZonedWith.build] is called if the
     * given minute is outside the range `0 ..= 59`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val zdt1 = when (val tryResult = time(15, 21, 59, 0).on(2010, 6, 1).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.minute() == 21)
     * val zdt2 = when (val tryResult = zdt1.with().minute(3).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.minute() == 3)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun minute(minute: Byte): ZonedWith = this.let { structBase13 -> ZonedWith(original = structBase13.original, datetimeWith = this.datetimeWith.minute(minute), offset = structBase13.offset, disambiguation = structBase13.disambiguation, offsetConflict = structBase13.offsetConflict) }

    /**
     * Set the second field on a [Zoned].
     *
     * One can access this value via [Zoned.second].
     *
     * This overrides any previous second settings.
     *
     * # Errors
     *
     * This returns an error when [ZonedWith.build] is called if the
     * given second is outside the range `0 ..= 59`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val zdt1 = when (val tryResult = time(15, 21, 59, 0).on(2010, 6, 1).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.second() == 59)
     * val zdt2 = when (val tryResult = zdt1.with().second(3).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.second() == 3)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun second(second: Byte): ZonedWith = this.let { structBase14 -> ZonedWith(original = structBase14.original, datetimeWith = this.datetimeWith.second(second), offset = structBase14.offset, disambiguation = structBase14.disambiguation, offsetConflict = structBase14.offsetConflict) }

    /**
     * Set the millisecond field on a [Zoned].
     *
     * One can access this value via [Zoned.millisecond].
     *
     * This overrides any previous millisecond settings.
     *
     * Note that this only sets the millisecond component. It does
     * not change the microsecond or nanosecond components. To set
     * the fractional second component to nanosecond precision, use
     * [ZonedWith.subsecNanosecond].
     *
     * # Errors
     *
     * This returns an error when [ZonedWith.build] is called if the
     * given millisecond is outside the range `0 ..= 999`, or if both this and
     * [ZonedWith.subsecNanosecond] are set.
     *
     * # Example
     *
     * This shows the relationship between [Zoned.millisecond] and
     * [Zoned.subsecNanosecond]:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val zdt1 = when (val tryResult = time(15, 21, 35, 0).on(2010, 6, 1).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = zdt1.with().millisecond(123).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.subsecNanosecond() == 123000000)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun millisecond(millisecond: Short): ZonedWith = this.let { structBase15 -> ZonedWith(original = structBase15.original, datetimeWith = this.datetimeWith.millisecond(millisecond), offset = structBase15.offset, disambiguation = structBase15.disambiguation, offsetConflict = structBase15.offsetConflict) }

    /**
     * Set the microsecond field on a [Zoned].
     *
     * One can access this value via [Zoned.microsecond].
     *
     * This overrides any previous microsecond settings.
     *
     * Note that this only sets the microsecond component. It does
     * not change the millisecond or nanosecond components. To set
     * the fractional second component to nanosecond precision, use
     * [ZonedWith.subsecNanosecond].
     *
     * # Errors
     *
     * This returns an error when [ZonedWith.build] is called if the
     * given microsecond is outside the range `0 ..= 999`, or if both this and
     * [ZonedWith.subsecNanosecond] are set.
     *
     * # Example
     *
     * This shows the relationship between [Zoned.microsecond] and
     * [Zoned.subsecNanosecond]:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val zdt1 = when (val tryResult = time(15, 21, 35, 0).on(2010, 6, 1).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = zdt1.with().microsecond(123).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.subsecNanosecond() == 123000)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun microsecond(microsecond: Short): ZonedWith = this.let { structBase16 -> ZonedWith(original = structBase16.original, datetimeWith = this.datetimeWith.microsecond(microsecond), offset = structBase16.offset, disambiguation = structBase16.disambiguation, offsetConflict = structBase16.offsetConflict) }

    /**
     * Set the nanosecond field on a [Zoned].
     *
     * One can access this value via [Zoned.nanosecond].
     *
     * This overrides any previous nanosecond settings.
     *
     * Note that this only sets the nanosecond component. It does
     * not change the millisecond or microsecond components. To set
     * the fractional second component to nanosecond precision, use
     * [ZonedWith.subsecNanosecond].
     *
     * # Errors
     *
     * This returns an error when [ZonedWith.build] is called if the
     * given nanosecond is outside the range `0 ..= 999`, or if both this and
     * [ZonedWith.subsecNanosecond] are set.
     *
     * # Example
     *
     * This shows the relationship between [Zoned.nanosecond] and
     * [Zoned.subsecNanosecond]:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val zdt1 = when (val tryResult = time(15, 21, 35, 0).on(2010, 6, 1).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = zdt1.with().nanosecond(123).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.subsecNanosecond() == 123)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun nanosecond(nanosecond: Short): ZonedWith = this.let { structBase17 -> ZonedWith(original = structBase17.original, datetimeWith = this.datetimeWith.nanosecond(nanosecond), offset = structBase17.offset, disambiguation = structBase17.disambiguation, offsetConflict = structBase17.offsetConflict) }

    /**
     * Set the subsecond nanosecond field on a [Zoned].
     *
     * If you want to access this value on `Zoned`, then use
     * [Zoned.subsecNanosecond].
     *
     * This overrides any previous subsecond nanosecond settings.
     *
     * Note that this sets the entire fractional second component to
     * nanosecond precision, and overrides any individual millisecond,
     * microsecond or nanosecond settings. To set individual components,
     * use [ZonedWith.millisecond], [ZonedWith.microsecond] or
     * [ZonedWith.nanosecond].
     *
     * # Errors
     *
     * This returns an error when [ZonedWith.build] is called if the
     * given subsecond nanosecond is outside the range `0 ..= 999, 999, 999`,
     * or if both this and one of [ZonedWith.millisecond],
     * [ZonedWith.microsecond] or [ZonedWith.nanosecond] are set.
     *
     * # Example
     *
     * This shows the relationship between constructing a `Zoned` value
     * with subsecond nanoseconds and its individual subsecond fields:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * val zdt1 = when (val tryResult = time(15, 21, 35, 0).on(2010, 6, 1).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = zdt1.with().subsecNanosecond(123456789).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.millisecond() == 123)
     * check(zdt2.microsecond() == 456)
     * check(zdt2.nanosecond() == 789)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun subsecNanosecond(subsecNanosecond: Int): ZonedWith = this.let { structBase18 -> ZonedWith(original = structBase18.original, datetimeWith = this.datetimeWith.subsecNanosecond(subsecNanosecond), offset = structBase18.offset, disambiguation = structBase18.disambiguation, offsetConflict = structBase18.offsetConflict) }

    /**
     * Set the offset to use in the new zoned datetime.
     *
     * This can be used in some cases to explicitly disambiguate a datetime
     * that could correspond to multiple instants in time.
     *
     * How the offset is used to construct a new zoned datetime
     * depends on the offset conflict resolution strategy
     * set via [ZonedWith.offsetConflict]. The default is
     * [OffsetConflict.PreferOffset], which will always try to use the
     * offset to resolve a datetime to an instant, unless the offset is
     * incorrect for this zoned datetime's time zone. In which case, only the
     * time zone is used to select the correct offset (which may involve using
     * the disambiguation strategy set via [ZonedWith.disambiguation]).
     *
     * # Example
     *
     * This example shows parsing the first time the 1 o'clock hour appeared
     * on a clock in New York on 2024-11-03, and then changing only the
     * offset to flip it to the second time 1 o'clock appeared on the clock:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Zoned
     * import jiff.tz
     * import jiff.tz.Disambiguation
     * import jiff.tz.offset
     *
     * val zdt1: Zoned = when (val tryResult = "2024-11-03 01:30-04[America/NewYork]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt2 = when (val tryResult = zdt1.with().offset(offset(-5)).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.toString() == "2024-11-03T01:30:00-05:00[America/NewYork]")
     * // If we use an invalid offset for the America/NewYork time zone,
     * // then it will be ignored and the disambiguation strategy set will
     * // be used.
     * val zdt3 = when (val tryResult = zdt1.with().offset(offset(-12)).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt3.toString() == "2024-11-03T01:30:00-04:00[America/NewYork]")
     * // But we could change the disambiguation strategy to reject such
     * // cases!
     * val result = zdt1.with().offset(offset(-12)).disambiguation(Disambiguation.Reject).build()
     * check(result.isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun offset(offset: Offset): ZonedWith = this.let { structBase19 -> ZonedWith(original = structBase19.original, datetimeWith = structBase19.datetimeWith, offset = offset, disambiguation = structBase19.disambiguation, offsetConflict = structBase19.offsetConflict) }

    /**
     * Set the conflict resolution strategy for when an offset is inconsistent
     * with the time zone.
     *
     * See the documentation on [OffsetConflict] for more details about the
     * different strategies one can choose.
     *
     * Unlike parsing (where the default is `OffsetConflict.Reject`), the
     * default for `ZonedWith` is [OffsetConflict.PreferOffset], which
     * avoids daylight saving time disambiguation causing unexpected 1-hour
     * shifts after small changes to clock time.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Zoned
     *
     * // Set to the "second" time 1:30 is on the clocks in New York on
     * // 2024-11-03. The offset in the datetime string makes this
     * // unambiguous.
     * val zdt1 = when (val tryResult = "2024-11-03T01:30-05[America/NewYork]".parse<Zoned>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Now we change the minute field:
     * val zdt2 = when (val tryResult = zdt1.with().minute(34).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.toString() == "2024-11-03T01:34:00-05:00[America/NewYork]")
     * // But note that if we change the clock time such that the previous
     * // offset is no longer valid (by moving back before DST ended), then
     * // the default strategy will automatically adapt and change the offset.
     * val zdt21 = when (val tryResult = zdt1.with().hour(0).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt21.toString() == "2024-11-03T00:30:00-04:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun offsetConflict(strategy: OffsetConflict): ZonedWith = this.let { structBase20 -> ZonedWith(original = structBase20.original, datetimeWith = structBase20.datetimeWith, offset = structBase20.offset, disambiguation = structBase20.disambiguation, offsetConflict = strategy) }

    /**
     * Set the disambiguation strategy for when a zoned datetime falls into a
     * time zone transition "fold" or "gap."
     *
     * The most common manifestation of such time zone transitions is daylight
     * saving time. In most cases, the transition into daylight saving time
     * moves the civil time ("the time you see on the clock") ahead one hour.
     * This is called a "gap" because an hour on the clock is skipped. While
     * the transition out of daylight saving time moves the civil time back
     * one hour. This is called a "fold" because an hour on the clock is
     * repeated.
     *
     * In the case of a gap, an ambiguous datetime manifests as a time that
     * never appears on a clock. (For example, `02: 30` on `2024 - 03 - 10` in New
     * York.) In the case of a fold, an ambiguous datetime manifests as a
     * time that repeats itself. (For example, `01: 30` on `2024 - 11 - 03` in New
     * York.) So when a fold occurs, you don't know whether it's the "first"
     * occurrence of that time or the "second."
     *
     * Time zone transitions are not just limited to daylight saving time,
     * although those are the most common. In other cases, a transition occurs
     * because of a change in the offset of the time zone itself. (See the
     * examples below.)
     *
     * # Example: time zone offset change
     *
     * In this example, we explore a time zone offset change in Hawaii that
     * occurred on `1947 - 06 - 08`. Namely, Hawaii went from a `- 10: 30` offset
     * to a `- 10: 00` offset at `02: 00`. This results in a 30 minute gap in
     * civil time.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.Zoned
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.Disambiguation
     * import jiff.tz.offset
     *
     * // This datetime is unambiguous...
     * val zdt1 = when (val tryResult = "1943-06-02T02:05[Pacific/Honolulu]".parse<Zoned>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // but... 02:05 didn't exist on clocks on 1947-06-08.
     * val zdt2 = when (val tryResult = zdt1.with().disambiguation(Disambiguation.Later).year(1947).day(8).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Our parser is configured to select the later time, so we jump to
     * // 02:35. But if we used `Disambiguation.Earlier`, then we'd get
     * // 01:35.
     * check(zdt2.datetime() == date(1947, 6, 8).at(2, 35, 0, 0))
     * check(zdt2.offset() == offset(-10))
     * // If we subtract 10 minutes from 02:35, notice that we (correctly)
     * // jump to 01:55 *and* our offset is corrected to -10:30.
     * val zdt3 = when (val tryResult = zdt2.checkedSub(10.minutes())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt3.datetime() == date(1947, 6, 8).at(1, 55, 0, 0))
     * check(zdt3.offset() == offset(-10).saturatingSub(30.minutes()))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: offset conflict resolution and disambiguation
     *
     * This example shows how the disambiguation configuration can
     * interact with the default offset conflict resolution strategy of
     * [OffsetConflict.PreferOffset]:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Zoned
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.Disambiguation
     * import jiff.tz.offset
     *
     * // This datetime is unambiguous.
     * val zdt1 = when (val tryResult = "2024-03-11T02:05[America/NewYork]".parse<Zoned>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.offset() == offset(-4))
     * // But the same time on March 10 is ambiguous because there is a gap!
     * val zdt2 = when (val tryResult = zdt1.with().disambiguation(Disambiguation.Earlier).day(10).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.datetime() == date(2024, 3, 10).at(1, 5, 0, 0))
     * check(zdt2.offset() == offset(-5))
     * return Result.Ok(Unit)
     * ```
     *
     * Namely, while we started with an offset of `- 04`, it (along with all
     * other offsets) are considered invalid during civil time gaps due to
     * time zone transitions (such as the beginning of daylight saving time in
     * most locations).
     *
     * The default disambiguation strategy is
     * [Disambiguation.Compatible], which in the case of gaps, chooses the
     * time after the gap:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Zoned
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.offset
     *
     * // This datetime is unambiguous.
     * val zdt1 = when (val tryResult = "2024-03-11T02:05[America/NewYork]".parse<Zoned>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.offset() == offset(-4))
     * // But the same time on March 10 is ambiguous because there is a gap!
     * val zdt2 = when (val tryResult = zdt1.with().day(10).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.datetime() == date(2024, 3, 10).at(3, 5, 0, 0))
     * check(zdt2.offset() == offset(-4))
     * return Result.Ok(Unit)
     * ```
     *
     * Alternatively, one can choose to always respect the offset, and thus
     * civil time for the provided time zone will be adjusted to match the
     * instant prescribed by the offset. In this case, no disambiguation is
     * performed:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Zoned
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.OffsetConflict
     * import jiff.tz.offset
     *
     * // This datetime is unambiguous. But `2024 - 03 - 10T02: 05` is!
     * val zdt1 = when (val tryResult = "2024-03-11T02:05[America/NewYork]".parse<Zoned>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.offset() == offset(-4))
     * // But the same time on March 10 is ambiguous because there is a gap!
     * val zdt2 = when (val tryResult = zdt1.with().offsetConflict(OffsetConflict.AlwaysOffset).day(10).build()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Why do we get this result? Because `2024 - 03 - 10T02: 05 - 04` is
     * // `2024 - 03 - 10T06: 05Z`. And in `America / NewYork`, the civil time
     * // for that timestamp is `2024 - 03 - 10T01: 05 - 05`.
     * check(zdt2.datetime() == date(2024, 3, 10).at(1, 5, 0, 0))
     * check(zdt2.offset() == offset(-5))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun disambiguation(strategy: Disambiguation): ZonedWith = this.let { structBase21 -> ZonedWith(original = structBase21.original, datetimeWith = structBase21.datetimeWith, offset = structBase21.offset, disambiguation = strategy, offsetConflict = structBase21.offsetConflict) }

    public companion object {
        public fun new(original: Zoned): ZonedWith {
            val datetimeWith = original.datetime().with()
            return ZonedWith(original = original, datetimeWith = datetimeWith, offset = null, disambiguation = Disambiguation.default(), offsetConflict = OffsetConflict.PreferOffset)
        }
    }
}

internal fun dayLength(dt: DateTime, tz: TimeZone): Result<ZonedDayNanoseconds, Error> {
    // Note: We should be doing this with a &TimeZone, but will need a
    // refactor so that we do zone-aware arithmetic using just a Timestamp and
    // a &TimeZone.
    val tz2 = tz.clone()
    val start =
        when (val tryResult = dt.startOfDay().toZoned(tz).withContext({
            val tzname = tz2.diagnosticName()
            err("failed to find start of day for {dt} in time zone {tzname}")
        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZonedDayNanoseconds, Error>(tryResult.errValue()) }
    val end = when (val tryResult = start.checkedAdd(Span.new().daysRanged(c(1L))).withContext({ err("failed to add 1 day to {start} to find length of day") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZonedDayNanoseconds, Error>(tryResult.errValue()) }
    val span =
        when (val tryResult = start.timestamp().until(Pair(Unit.Nanosecond, end.timestamp())).withContext({
            err("failed to compute span in nanoseconds from {start} until {end}")
        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZonedDayNanoseconds, Error>(tryResult.errValue()) }
    val nanos = span.getNanosecondsRanged()
    return Ri64.tryRfrom("nanoseconds-per-zoned-day", nanos).withContext({
        err("failed to convert span between {start} until {end} to nanoseconds")
    })
}
