// port-lint: source span.rs
package io.github.kotlinmania.jiff.span

import io.github.kotlinmania.jiff.civil.date.Date
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.civil.time.Time
import io.github.kotlinmania.jiff.duration.Duration
import io.github.kotlinmania.jiff.duration.SDuration
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.fmt.StdFmtWrite
import io.github.kotlinmania.jiff.fmt.friendly.DEFAULT_SPAN_PRINTER
import io.github.kotlinmania.jiff.fmt.temporal.DEFAULT_SPAN_PARSER
import io.github.kotlinmania.jiff.serde.Deserialize
import io.github.kotlinmania.jiff.serde.Deserializer
import io.github.kotlinmania.jiff.serde.Serialize
import io.github.kotlinmania.jiff.serde.Serializer
import io.github.kotlinmania.jiff.serde.de
import io.github.kotlinmania.jiff.signedduration.SignedDuration
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.borrow.DumbCow
import io.github.kotlinmania.jiff.util.rangeint.RInto
import io.github.kotlinmania.jiff.util.rangeint.Ri64
import io.github.kotlinmania.jiff.util.rangeint.Ri8
import io.github.kotlinmania.jiff.util.rangeint.TryRInto
import io.github.kotlinmania.jiff.util.round.increment.forSpan
import io.github.kotlinmania.jiff.util.round.mode.RoundMode
import io.github.kotlinmania.jiff.util.t.C
import io.github.kotlinmania.jiff.util.t.Constant
import io.github.kotlinmania.jiff.util.t.DAYS_PER_CIVIL_WEEK
import io.github.kotlinmania.jiff.util.t.HOURS_PER_CIVIL_DAY
import io.github.kotlinmania.jiff.util.t.MICROS_PER_MILLI
import io.github.kotlinmania.jiff.util.t.MICROS_PER_SECOND
import io.github.kotlinmania.jiff.util.t.MILLIS_PER_SECOND
import io.github.kotlinmania.jiff.util.t.MINUTES_PER_HOUR
import io.github.kotlinmania.jiff.util.t.NANOS_PER_CIVIL_DAY
import io.github.kotlinmania.jiff.util.t.NANOS_PER_CIVIL_WEEK
import io.github.kotlinmania.jiff.util.t.NANOS_PER_HOUR
import io.github.kotlinmania.jiff.util.t.NANOS_PER_MICRO
import io.github.kotlinmania.jiff.util.t.NANOS_PER_MILLI
import io.github.kotlinmania.jiff.util.t.NANOS_PER_MINUTE
import io.github.kotlinmania.jiff.util.t.NANOS_PER_SECOND
import io.github.kotlinmania.jiff.util.t.NoUnits
import io.github.kotlinmania.jiff.util.t.NoUnits128
import io.github.kotlinmania.jiff.util.t.NoUnits96
import io.github.kotlinmania.jiff.util.t.SECONDS_PER_CIVIL_DAY
import io.github.kotlinmania.jiff.util.t.SECONDS_PER_CIVIL_WEEK
import io.github.kotlinmania.jiff.util.t.SECONDS_PER_HOUR
import io.github.kotlinmania.jiff.util.t.SECONDS_PER_MINUTE
import io.github.kotlinmania.jiff.util.t.Sign
import io.github.kotlinmania.jiff.util.t.SpanDays
import io.github.kotlinmania.jiff.util.t.SpanHours
import io.github.kotlinmania.jiff.util.t.SpanMicroseconds
import io.github.kotlinmania.jiff.util.t.SpanMilliseconds
import io.github.kotlinmania.jiff.util.t.SpanMinutes
import io.github.kotlinmania.jiff.util.t.SpanMonths
import io.github.kotlinmania.jiff.util.t.SpanNanoseconds
import io.github.kotlinmania.jiff.util.t.SpanSeconds
import io.github.kotlinmania.jiff.util.t.SpanWeeks
import io.github.kotlinmania.jiff.util.t.SpanYears
import io.github.kotlinmania.jiff.util.t.sign
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.clone.clone
import io.github.kotlinmania.rustlang.core.cmp.Ordering
import io.github.kotlinmania.rustlang.core.cmp.max
import io.github.kotlinmania.rustlang.core.convert.num.from
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.num.checkedMul
import io.github.kotlinmania.rustlang.core.num.checkedSub
import io.github.kotlinmania.rustlang.core.num.divCeil
import io.github.kotlinmania.rustlang.core.num.f64.signum
import io.github.kotlinmania.rustlang.core.num.leadingZeros
import io.github.kotlinmania.rustlang.core.ops.arith.Mul
import io.github.kotlinmania.rustlang.core.ops.arith.Neg
import io.github.kotlinmania.rustlang.core.result.Result
import kotlin.experimental.and
import kotlin.experimental.inv
import kotlin.experimental.or
import io.github.kotlinmania.rustlang.core.time.Duration as UnsignedDuration

public typealias Range = Ri64

public typealias Value = Span

/**
 * A span of time represented via a mixture of calendar and clock units.
 *
 * A span represents a duration of time in units of years, months, weeks,
 * days, hours, minutes, seconds, milliseconds, microseconds and nanoseconds.
 * Spans are used to as inputs to routines like
 * [Zoned.checkedAdd] and [Date.saturatingSub],
 * and are also outputs from routines like
 * [Timestamp.since] and [DateTime.until].
 *
 * # Range of spans
 *
 * Except for nanoseconds, each unit can represent the full span of time
 * expressible via any combination of datetime supported by Jiff. For example:
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.Unit
 * import jiff.civil.DateTime
 * import jiff.civil.DateTimeDifference
 *
 * val options = DateTimeDifference.new(DateTime.MAX).largest(Unit.Year)
 * check(DateTime.MIN.until(options).getOrElse { return Result.failure(it) }.getYears() == 19998)
 * val options1 = options.largest(Unit.Day)
 * check(DateTime.MIN.until(options1).getOrElse { return Result.failure(it) }.getDays() == 7304483)
 * val options2 = options1.largest(Unit.Microsecond)
 * check(DateTime.MIN.until(options2).getOrElse { return Result.failure(it) }.getMicroseconds() == 631107417599999999L)
 * val options3 = options2.largest(Unit.Nanosecond)
 * // Span is too big, overflow!
 * check(DateTime.MIN.until(options3).isErr())
 * ```
 *
 * # Building spans
 *
 * A default or empty span corresponds to a duration of zero time:
 *
 * ```kotlin
 * import jiff.Span
 *
 * check(Span.new().isZero())
 * check(Span.default().isZero())
 * ```
 *
 * Spans are `Copy` types that have mutator methods on them for creating new
 * spans:
 *
 * ```kotlin
 * import jiff.Span
 *
 * val span = Span.new().days(5).hours(8).minutes(1)
 * check(span.toString() == "P5DT8H1M")
 * ```
 *
 * But Jiff provides a [ToSpan] trait that defines extension methods on
 * primitive signed integers to make span creation terser:
 *
 * ```kotlin
 * import jiff.ToSpan
 *
 * val span = 5.days().hours(8).minutes(1)
 * check(span.toString() == "P5DT8H1M")
 * // singular units on integers can be used too:
 * val span1 = 1.day().hours(8).minutes(1)
 * check(span1.toString() == "P1DT8H1M")
 * ```
 *
 * # Negative spans
 *
 * A span may be negative. All of these are equivalent:
 *
 * ```kotlin
 * import jiff.Span
 * import jiff.ToSpan
 *
 * val span = -Span.new().days(5)
 * check(span.toString() == "-P5D")
 * val span1 = Span.new().days(5).negate()
 * check(span1.toString() == "-P5D")
 * val span2 = Span.new().days(-5)
 * check(span2.toString() == "-P5D")
 * val span3 = -Span.new().days(-5).negate()
 * check(span3.toString() == "-P5D")
 * val span4 = -5.days()
 * check(span4.toString() == "-P5D")
 * val span5 = (-5).days()
 * check(span5.toString() == "-P5D")
 * val span6 = -(5.days())
 * check(span6.toString() == "-P5D")
 * ```
 *
 * The sign of a span applies to the entire span. When a span is negative,
 * then all of its units are negative:
 *
 * ```kotlin
 * import jiff.ToSpan
 *
 * val span = -5.days().hours(10).minutes(1)
 * check(span.getDays() == -5)
 * check(span.getHours() == -10)
 * check(span.getMinutes() == -1)
 * ```
 *
 * And if any of a span's units are negative, then the entire span is regarded
 * as negative:
 *
 * ```kotlin
 * import jiff.ToSpan
 *
 * // It's the same thing.
 * val span = (-5).days().hours(-10).minutes(-1)
 * check(span.getDays() == -5)
 * check(span.getHours() == -10)
 * check(span.getMinutes() == -1)
 * // Still the same. All negative.
 * val span1 = 5.days().hours(-10).minutes(1)
 * check(span1.getDays() == -5)
 * check(span1.getHours() == -10)
 * check(span1.getMinutes() == -1)
 * // But this is not! The negation in front applies
 * // to the entire span, which was already negative
 * // by virtue of at least one of its units being
 * // negative. So the negation operator in front turns
 * // the span positive.
 * val span2 = -5.days().hours(-10).minutes(-1)
 * check(span2.getDays() == 5)
 * check(span2.getHours() == 10)
 * check(span2.getMinutes() == 1)
 * ```
 *
 * You can also ask for the absolute value of a span:
 *
 * ```kotlin
 * import jiff.Span
 *
 * val span = Span.new().days(5).hours(10).minutes(1).negate().abs()
 * check(span.getDays() == 5)
 * check(span.getHours() == 10)
 * check(span.getMinutes() == 1)
 * ```
 *
 * # Parsing and printing
 *
 * The `Span` type provides convenient trait implementations of
 * [std.str.FromStr] and [std.fmt.Display]:
 *
 * ```kotlin
 * import jiff.Span
 * import jiff.ToSpan
 *
 * val span: Span = "P2m10dT2h30m".parse(Span.parse).getOrElse { return Result.failure(it) }
 * // By default, capital unit designator labels are used.
 * // This can be changed with `jiff.fmt.temporal.SpanPrinter.lowercase`.
 * check(span.toString() == "P2M10DT2H30M")
 * // Or use the "friendly" format by invoking the `Display` alternate:
 * check("$span" == "2mo 10d 2h 30m")
 * // Parsing automatically supports both the ISO 8601 and "friendly"
 * // formats. Note that we use `Span.fieldwise` to create a `Span` that
 * // compares based on each field. To compare based on total duration, use
 * // `Span.compare` or `Span.total`.
 * val span1: Span = "2mo 10d 2h 30m".parse(Span.parse).getOrElse { return Result.failure(it) }
 * check(span1 == 2.months().days(10).hours(2).minutes(30).fieldwise())
 * val span2: Span = "2 months, 10 days, 2 hours, 30 minutes".parse(Span.parse).getOrElse { return Result.failure(it) }
 * check(span2 == 2.months().days(10).hours(2).minutes(30).fieldwise())
 * ```
 *
 * The format supported is a variation (nearly a subset) of the duration
 * format specified in [ISO 8601] _and_ a Jiff-specific "friendly" format.
 * Here are more examples:
 *
 * ```kotlin
 * import jiff.Span
 * import jiff.ToSpan
 *
 * val spans = listOf(Pair("P40D", 40.days()), Pair("P1y1d", 1.year().days(1)), Pair("P3dT4h59m", 3.days().hours(4).minutes(59)), Pair("PT2H30M", 2.hours().minutes(30)), Pair("P1m", 1.month()), Pair("P1w", 1.week()), Pair("P1w4d", 1.week().days(4)), Pair("PT1m", 1.minute()), Pair("PT0.0021s", 2.milliseconds().microseconds(100)), Pair("PT0s", 0.seconds()), Pair("P0d", 0.seconds()), Pair("P1y1m1dT1h1m1.1s", 1.year().months(1).days(1).hours(1).minutes(1).seconds(1).milliseconds(100)), Pair("40d", 40.days()), Pair("40 days", 40.days()), Pair("1y1d", 1.year().days(1)), Pair("1yr 1d", 1.year().days(1)), Pair("3d4h59m", 3.days().hours(4).minutes(59)), Pair("3 days, 4 hours, 59 minutes", 3.days().hours(4).minutes(59)), Pair("3d 4h 59m", 3.days().hours(4).minutes(59)), Pair("2h30m", 2.hours().minutes(30)), Pair("2h 30m", 2.hours().minutes(30)), Pair("1mo", 1.month()), Pair("1w", 1.week()), Pair("1 week", 1.week()), Pair("1w4d", 1.week().days(4)), Pair("1 wk 4 days", 1.week().days(4)), Pair("1m", 1.minute()), Pair("0.0021s", 2.milliseconds().microseconds(100)), Pair("0s", 0.seconds()), Pair("0d", 0.seconds()), Pair("0 days", 0.seconds()), Pair("1y1mo1d1h1m1.1s", 1.year().months(1).days(1).hours(1).minutes(1).seconds(1).milliseconds(100)), Pair("1yr 1mo 1day 1hr 1min 1.1sec", 1.year().months(1).days(1).hours(1).minutes(1).seconds(1).milliseconds(100)), Pair("1 year, 1 month, 1 day, 1 hour, 1 minute 1.1 seconds", 1.year().months(1).days(1).hours(1).minutes(1).seconds(1).milliseconds(100)), Pair("1 year, 1 month, 1 day, 01:01:01.1", 1.year().months(1).days(1).hours(1).minutes(1).seconds(1).milliseconds(100)))
 * for ((string, span) in spans) {
 *     val parsed: Span = string.parse(Span.parse).getOrElse { return Result.failure(it) }
 *     check(span.fieldwise() == parsed.fieldwise())
 * }
 * ```
 *
 * For more details, see the [`fmt.temporal`](temporal) and
 * [`fmt.friendly`](friendly) modules.
 *
 * [ISO 8601]: https://www.iso.org/iso-8601-date-and-time-format.html
 *
 * # Comparisons
 *
 * A `Span` does not implement the `PartialEq` or `Eq` traits. These traits
 * were implemented in an earlier version of Jiff, but they made it too
 * easy to introduce bugs. For example, `120.minutes()` and `2.hours()`
 * always correspond to the same total duration, but they have different
 * representations in memory and so didn't compare equivalent.
 *
 * The reason why the `PartialEq` and `Eq` trait implementations do not do
 * comparisons with total duration is because it is fundamentally impossible
 * to do such comparisons without a reference date in all cases.
 *
 * However, it is undeniably occasionally useful to do comparisons based
 * on the component fields, so long as such use cases can tolerate two
 * different spans comparing unequal even when their total durations are
 * equivalent. For example, many of the tests in Jiff (including the tests in
 * the documentation) work by comparing a `Span` to an expected result. This
 * is a good demonstration of when fieldwise comparisons are appropriate.
 *
 * To do fieldwise comparisons with a span, use the [Span.fieldwise]
 * method. This method creates a [SpanFieldwise], which is just a `Span`
 * that implements `PartialEq` and `Eq` in a fieldwise manner. In other words,
 * it's a speed bump to ensure this is the kind of comparison you actually
 * want. For example:
 *
 * ```kotlin
 * import jiff.ToSpan
 *
 * check(1.hour().fieldwise() != 60.minutes().fieldwise())
 * // These also work since you only need one fieldwise span to do a compare:
 * check(1.hour() != 60.minutes().fieldwise())
 * check(1.hour().fieldwise() != 60.minutes())
 * ```
 *
 * This is because doing true comparisons requires arithmetic and a relative
 * datetime in the general case, and which can fail due to overflow. This
 * operation is provided via [Span.compare]:
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.civil.date
 *
 * // This doesn't need a reference date since it's only using time units.
 * check(1.hour().compare(60.minutes()).getOrElse { return Result.failure(it) } == Ordering.Equal)
 * // But if you have calendar units, then you need a
 * // reference date at minimum:
 * check(1.month().compare(30.days()).isErr())
 * check(1.month().compare(Pair(30.days(), date(2025, 6, 1))).getOrElse { return Result.failure(it) } == Ordering.Equal)
 * // A month can be a differing number of days!
 * check(1.month().compare(Pair(30.days(), date(2025, 7, 1))).getOrElse { return Result.failure(it) } == Ordering.Greater)
 * ```
 *
 * # Arithmetic
 *
 * Spans can be added or subtracted via [Span.checkedAdd] and
 * [Span.checkedSub]:
 *
 * ```kotlin
 * import jiff.Span
 * import jiff.ToSpan
 *
 * val span1 = 2.hours().minutes(20)
 * val span2: Span = "PT89400s".parse(Span.parse).getOrElse { return Result.failure(it) }
 * check(span1.checkedAdd(span2).getOrElse { return Result.failure(it) } == 27.hours().minutes(10).fieldwise())
 * ```
 *
 * When your spans involve calendar units, a relative datetime must be
 * provided. (Because, for example, 1 month from March 1 is 31 days, but
 * 1 month from April 1 is 30 days.)
 *
 * ```kotlin
 * import jiff.Span
 * import jiff.ToSpan
 * import jiff.civil.date
 *
 * val span1 = 2.years().months(6).days(20)
 * val span2 = 400.days()
 * check(span1.checkedAdd(Pair(span2, date(2023, 1, 1))).getOrElse { return Result.failure(it) } == 3.years().months(7).days(24).fieldwise())
 * // The span changes when a leap year isn't included!
 * check(span1.checkedAdd(Pair(span2, date(2025, 1, 1))).getOrElse { return Result.failure(it) } == 3.years().months(7).days(23).fieldwise())
 * ```
 *
 * # Rounding and balancing
 *
 * Unlike datetimes, multiple distinct `Span` values can actually correspond
 * to the same duration of time. For example, all of the following correspond
 * to the same duration:
 *
 * * 2 hours, 30 minutes
 * * 150 minutes
 * * 1 hour, 90 minutes
 *
 * The first is said to be balanced. That is, its biggest non-zero unit cannot
 * be expressed in an integer number of units bigger than hours. But the
 * second is unbalanced because 150 minutes can be split up into hours and
 * minutes. We call this sort of span a "top-heavy" unbalanced span. The third
 * span is also unbalanced, but it's "bottom-heavy" and rarely used. Jiff
 * will generally only produce spans of the first two types. In particular,
 * most `Span` producing APIs accept a "largest" [Unit] parameter, and the
 * result can be said to be a span "balanced up to the largest unit provided."
 *
 * Balanced and unbalanced spans can be switched between as needed via
 * the [Span.round] API by providing a rounding configuration with
 * [SpanRound.largest]` set:
 *
 * ```kotlin
 * import jiff.SpanRound
 * import jiff.ToSpan
 * import jiff.Unit
 *
 * val span = 2.hours().minutes(30)
 * val unbalanced = span.round(SpanRound.new().largest(Unit.Minute)).getOrElse { return Result.failure(it) }
 * check(unbalanced == 150.minutes().fieldwise())
 * val balanced = unbalanced.round(SpanRound.new().largest(Unit.Hour)).getOrElse { return Result.failure(it) }
 * check(balanced == 2.hours().minutes(30).fieldwise())
 * ```
 *
 * Balancing can also be done as part of computing spans from two datetimes:
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.Unit
 * import jiff.civil.date
 *
 * val zdt1 = date(2024, 7, 7).at(15, 23, 0, 0).inTz("America/NewYork").getOrElse { return Result.failure(it) }
 * val zdt2 = date(2024, 11, 5).at(8, 0, 0, 0).inTz("America/NewYork").getOrElse { return Result.failure(it) }
 * // To make arithmetic reversible, the default largest unit for spans of
 * // time computed from zoned datetimes is hours:
 * check(zdt1.until(zdt2).getOrElse { return Result.failure(it) } == 2897.hour().minutes(37).fieldwise())
 * // But we can ask for the span to be balanced up to years:
 * check(zdt1.until(Pair(Unit.Year, zdt2)).getOrElse { return Result.failure(it) } == 3.months().days(28).hours(16).minutes(37).fieldwise())
 * ```
 *
 * While the [Span.round] API does balancing, it also, of course, does
 * rounding as well. Rounding occurs when the smallest unit is set to
 * something bigger than [Unit.Nanosecond]:
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.Unit
 *
 * val span = 2.hours().minutes(30)
 * check(span.round(Unit.Hour).getOrElse { return Result.failure(it) } == 3.hours().fieldwise())
 * ```
 *
 * When rounding spans with calendar units (years, months or weeks), then a
 * relative datetime is required:
 *
 * ```kotlin
 * import jiff.SpanRound
 * import jiff.ToSpan
 * import jiff.Unit
 * import jiff.civil.date
 *
 * val span = 10.years().months(11)
 * val options = SpanRound.new().smallest(Unit.Year).relative(date(2024, 1, 1))
 * check(span.round(options).getOrElse { return Result.failure(it) } == 11.years().fieldwise())
 * ```
 *
 * # Days are not always 24 hours!
 *
 * That is, a `Span` is made up of uniform and non-uniform units.
 *
 * A uniform unit is a unit whose elapsed duration is always the same.
 * A non-uniform unit is a unit whose elapsed duration is not always the same.
 * There are two things that can impact the length of a non-uniform unit:
 * the calendar date and the time zone.
 *
 * Years and months are always considered non-uniform units. For example,
 * 1 month from `2024 - 04 - 01` is 30 days, while 1 month from `2024 - 05 - 01` is
 * 31 days. Similarly for years because of leap years.
 *
 * Hours, minutes, seconds, milliseconds, microseconds and nanoseconds are
 * always considered uniform units.
 *
 * Days are only considered non-uniform when in the presence of a zone aware
 * datetime. A day can be more or less than 24 hours, and it can be balanced
 * up and down, but only when a relative zoned datetime is given. This
 * typically happens because of DST (daylight saving time), but can also occur
 * because of other time zone transitions too.
 *
 * ```kotlin
 * import jiff.SpanRound
 * import jiff.ToSpan
 * import jiff.Unit
 * import jiff.civil.date
 *
 * // 2024-03-10 in New York was 23 hours long,
 * // because of a jump to DST at 2am.
 * val zdt = date(2024, 3, 9).at(21, 0, 0, 0).inTz("America/NewYork").getOrElse { return Result.failure(it) }
 * // Goes from days to hours:
 * check(1.day().round(SpanRound.new().largest(Unit.Hour).relative(zdt)).getOrElse { return Result.failure(it) } == 23.hours().fieldwise())
 * // Goes from hours to days:
 * check(23.hours().round(SpanRound.new().largest(Unit.Day).relative(zdt)).getOrElse { return Result.failure(it) } == 1.day().fieldwise())
 * // 24 hours is more than 1 day starting at this time:
 * check(24.hours().round(SpanRound.new().largest(Unit.Day).relative(zdt)).getOrElse { return Result.failure(it) } == 1.day().hours(1).fieldwise())
 * ```
 *
 * And similarly, days can be longer than 24 hours:
 *
 * ```kotlin
 * import jiff.SpanRound
 * import jiff.ToSpan
 * import jiff.Unit
 * import jiff.civil.date
 *
 * // 2024-11-03 in New York was 25 hours long,
 * // because of a repetition of the 1 o'clock AM hour.
 * val zdt = date(2024, 11, 2).at(21, 0, 0, 0).inTz("America/NewYork").getOrElse { return Result.failure(it) }
 * // Goes from days to hours:
 * check(1.day().round(SpanRound.new().largest(Unit.Hour).relative(zdt)).getOrElse { return Result.failure(it) } == 25.hours().fieldwise())
 * // Goes from hours to days:
 * check(25.hours().round(SpanRound.new().largest(Unit.Day).relative(zdt)).getOrElse { return Result.failure(it) } == 1.day().fieldwise())
 * // 24 hours is less than 1 day starting at this time,
 * // so it stays in units of hours even though we ask
 * // for days (because 24 isn't enough hours to make
 * // 1 day):
 * check(24.hours().round(SpanRound.new().largest(Unit.Day).relative(zdt)).getOrElse { return Result.failure(it) } == 24.hours().fieldwise())
 * ```
 *
 * The APIs on `Span` will otherwise treat days as non-uniform unless a
 * relative civil date is given, or there is an explicit opt-in to invariant
 * 24-hour days. For example:
 *
 * ```kotlin
 * import jiff.SpanRelativeTo
 * import jiff.ToSpan
 * import jiff.Unit
 * import jiff.civil
 *
 * val span = 1.day()
 * // An error because days aren't always 24 hours:
 * check(span.total(Unit.Hour).unwrapErr().toString() == "using unit `day` in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo.daysAre24Hours()` is used to indicate invariant 24-hour days, but neither were provided")
 * // Opt into invariant 24 hour days without a relative date:
 * val marker = SpanRelativeTo.daysAre24Hours()
 * val hours = span.total(Pair(Unit.Hour, marker)).getOrElse { return Result.failure(it) }
 * // Or use a relative civil date, and all days are 24 hours:
 * val date = civil.date(2020, 1, 1)
 * val hours1 = span.total(Pair(Unit.Hour, date)).getOrElse { return Result.failure(it) }
 * check(hours1 == 24.0)
 * ```
 *
 * In Jiff, all weeks are 7 days. And generally speaking, weeks only appear in
 * a `Span` if they were explicitly put there by the caller or if they were
 * explicitly requested by the caller in an API. For example:
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.Unit
 * import jiff.civil.date
 *
 * val dt1 = date(2024, 1, 1).at(0, 0, 0, 0)
 * val dt2 = date(2024, 7, 16).at(0, 0, 0, 0)
 * // Default units go up to days.
 * check(dt1.until(dt2).getOrElse { return Result.failure(it) } == 197.days().fieldwise())
 * // No weeks, even though we requested up to year.
 * check(dt1.until(Pair(Unit.Year, dt2)).getOrElse { return Result.failure(it) } == 6.months().days(15).fieldwise())
 * // We get weeks only when we ask for them.
 * check(dt1.until(Pair(Unit.Week, dt2)).getOrElse { return Result.failure(it) } == 28.weeks().days(1).fieldwise())
 * ```
 *
 * # Integration with [std.time.Duration] and [SignedDuration]
 *
 * While Jiff primarily uses a `Span` for doing arithmetic on datetimes,
 * one can convert between a `Span` and a [std.time.Duration] or a
 * [SignedDuration]. The main difference between them is that a `Span`
 * always keeps tracks of its individual units, and a `Span` can represent
 * non-uniform units like months. In contrast, `Duration` and `SignedDuration`
 * are always an exact elapsed amount of time. They don't distinguish between
 * `120 seconds` and `2 minutes`. And they can't represent the concept of
 * "months" because a month doesn't have a single fixed amount of time.
 *
 * However, an exact duration is still useful in certain contexts. Beyond
 * that, it serves as an interoperability point due to the presence of an
 * unsigned exact duration type in the standard library. Because of that,
 * Jiff provides `TryFrom` trait implementations for converting to and from a
 * `std.time.Duration` (and, of course, a `SignedDuration`). For example, to
 * convert from a `std.time.Duration` to a `Span`:
 *
 * ```kotlin
 * import jiff.Span
 * import jiff.ToSpan
 * import std.time.Duration
 *
 * val duration = Duration.new(86400, 123456789)
 * val span = Span.tryFrom(duration).getOrElse { return Result.failure(it) }
 * // A duration-to-span conversion always results in a span with
 * // non-zero units no bigger than seconds.
 * check(span.fieldwise() == 86400.seconds().milliseconds(123).microseconds(456).nanoseconds(789))
 * // Note that the conversion is fallible! For example:
 * check(Span.tryFrom(Duration.fromSecs(ULong.MAX_VALUE)).isErr())
 * // At present, a Jiff `Span` can only represent a range of time equal to
 * // the range of time expressible via minimum and maximum Jiff timestamps.
 * // Which is roughly -9999-01-01 to 9999-12-31, or ~20,000 years.
 * check(Span.tryFrom(Duration.fromSecs(999999999999)).isErr())
 * ```
 *
 * And to convert from a `Span` to a `std.time.Duration`:
 *
 * ```kotlin
 * import jiff.Span
 * import jiff.ToSpan
 * import std.time.Duration
 *
 * val span = 86400.seconds().milliseconds(123).microseconds(456).nanoseconds(789)
 * val duration = Duration.tryFrom(span).getOrElse { return Result.failure(it) }
 * check(duration == Duration.new(86400, 123456789))
 * ```
 *
 * Note that an error will occur when converting a `Span` to a
 * `std.time.Duration` using the `TryFrom` trait implementation with units
 * bigger than hours:
 *
 * ```kotlin
 * import jiff.ToSpan
 * import std.time.Duration
 *
 * val span = 2.days().hours(10)
 * check(Duration.tryFrom(span).unwrapErr().toString() == "failed to convert span to duration without relative datetime (must use `Span.toDuration` instead): using unit `day` in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo.daysAre24Hours()` is used to indicate invariant 24-hour days, but neither were provided")
 * ```
 *
 * Similar code can be written for `SignedDuration` as well.
 *
 * If you need to convert such spans, then as the error suggests, you'll need
 * to use [Span.toDuration] with a relative date.
 *
 * And note that since a `Span` is signed and a `std.time.Duration` is unsigned,
 * converting a negative `Span` to `std.time.Duration` will always fail. One can use
 * [Span.signum] to get the sign of the span and [Span.abs] to make the
 * span positive before converting it to a `Duration`:
 *
 * ```kotlin
 * import jiff.Span
 * import jiff.ToSpan
 * import std.time.Duration
 *
 * val span = -86400.seconds().nanoseconds(1)
 * val (sign, duration) = Pair(span.signum(), Duration.tryFrom(span.abs()).getOrElse { return Result.failure(it) })
 * check(Pair(sign, duration) == Pair(-1, Duration.new(86400, 1)))
 * ```
 *
 * Or, consider using Jiff's own [SignedDuration] instead:
 *
 * ```kotlin
 * import jiff.SignedDuration
 * import jiff.Span
 * import jiff.ToSpan
 *
 * val span = -86400.seconds().nanoseconds(1)
 * val duration = SignedDuration.tryFrom(span).getOrElse { return Result.failure(it) }
 * check(duration == SignedDuration.new(-86400, -1))
 * ```
 */
public open class Span(
    public var sign: Sign,
    public var units: UnitSet,
    public var years: SpanYears,
    public var months: SpanMonths,
    public var weeks: SpanWeeks,
    public var days: SpanDays,
    public var hours: SpanHours,
    public var minutes: SpanMinutes,
    public var seconds: SpanSeconds,
    public var milliseconds: SpanMilliseconds,
    public var microseconds: SpanMicroseconds,
    public var nanoseconds: SpanNanoseconds,
) : FromStr<Error>, Neg<Span>, Mul<Long, Span>, Serialize, Deserialize {
    public open fun clone(): Span = Span(sign, units, years, months, weeks, days, hours, minutes, seconds, milliseconds, microseconds, nanoseconds)

    /**
     * Infallible routines for setting units on a `Span`.
     *
     * These are useful when the units are determined by the programmer or when
     * they have been validated elsewhere. In general, use these routines when
     * constructing an invalid `Span` should be considered a bug in the program.
     */
    /**
     * Set the number of years on this span. The value may be negative.
     *
     * The fallible version of this method is [Span.tryYears].
     *
     * # Panics
     *
     * This panics when the number of years is too small or too big.
     * The minimum value is `- 19, 998`.
     * The maximum value is `19, 998`.
     */
    public open fun years(years: Long): Span = this.tryYears(years).expect("value for years is out of bounds")

    /**
     * Set the number of months on this span. The value may be negative.
     *
     * The fallible version of this method is [Span.tryMonths].
     *
     * # Panics
     *
     * This panics when the number of months is too small or too big.
     * The minimum value is `- 239, 976`.
     * The maximum value is `239, 976`.
     */
    public open fun months(months: Long): Span = this.tryMonths(months).expect("value for months is out of bounds")

    /**
     * Set the number of weeks on this span. The value may be negative.
     *
     * The fallible version of this method is [Span.tryWeeks].
     *
     * # Panics
     *
     * This panics when the number of weeks is too small or too big.
     * The minimum value is `- 1, 043, 497`.
     * The maximum value is `1_043_497`.
     */
    public open fun weeks(weeks: Long): Span = this.tryWeeks(weeks).expect("value for weeks is out of bounds")

    /**
     * Set the number of days on this span. The value may be negative.
     *
     * The fallible version of this method is [Span.tryDays].
     *
     * # Panics
     *
     * This panics when the number of days is too small or too big.
     * The minimum value is `- 7, 304, 484`.
     * The maximum value is `7, 304, 484`.
     */
    public open fun days(days: Long): Span = this.tryDays(days).expect("value for days is out of bounds")

    /**
     * Set the number of hours on this span. The value may be negative.
     *
     * The fallible version of this method is [Span.tryHours].
     *
     * # Panics
     *
     * This panics when the number of hours is too small or too big.
     * The minimum value is `- 175, 307, 616`.
     * The maximum value is `175, 307, 616`.
     */
    public open fun hours(hours: Long): Span = this.tryHours(hours).expect("value for hours is out of bounds")

    /**
     * Set the number of minutes on this span. The value may be negative.
     *
     * The fallible version of this method is [Span.tryMinutes].
     *
     * # Panics
     *
     * This panics when the number of minutes is too small or too big.
     * The minimum value is `- 10, 518, 456, 960`.
     * The maximum value is `10, 518, 456, 960`.
     */
    public open fun minutes(minutes: Long): Span = this.tryMinutes(minutes).expect("value for minutes is out of bounds")

    /**
     * Set the number of seconds on this span. The value may be negative.
     *
     * The fallible version of this method is [Span.trySeconds].
     *
     * # Panics
     *
     * This panics when the number of seconds is too small or too big.
     * The minimum value is `- 631, 107, 417, 600`.
     * The maximum value is `631, 107, 417, 600`.
     */
    public open fun seconds(seconds: Long): Span = this.trySeconds(seconds).expect("value for seconds is out of bounds")

    /**
     * Set the number of milliseconds on this span. The value may be negative.
     *
     * The fallible version of this method is [Span.tryMilliseconds].
     *
     * # Panics
     *
     * This panics when the number of milliseconds is too small or too big.
     * The minimum value is `- 631, 107, 417, 600, 000`.
     * The maximum value is `631, 107, 417, 600, 000`.
     */
    public open fun milliseconds(milliseconds: Long): Span = this.tryMilliseconds(milliseconds).expect("value for milliseconds is out of bounds")

    /**
     * Set the number of microseconds on this span. The value may be negative.
     *
     * The fallible version of this method is [Span.tryMicroseconds].
     *
     * # Panics
     *
     * This panics when the number of microseconds is too small or too big.
     * The minimum value is `- 631, 107, 417, 600, 000, 000`.
     * The maximum value is `631, 107, 417, 600, 000, 000`.
     */
    public open fun microseconds(microseconds: Long): Span = this.tryMicroseconds(microseconds).expect("value for microseconds is out of bounds")

    /**
     * Set the number of nanoseconds on this span. The value may be negative.
     *
     * Note that unlike all other units, a 64-bit integer number of
     * nanoseconds is not big enough to represent all possible spans between
     * all possible datetimes supported by Jiff. This means, for example, that
     * computing a span between two datetimes that are far enough apart _and_
     * requesting a largest unit of [Unit.Nanosecond], might return an
     * error due to lack of precision.
     *
     * The fallible version of this method is [Span.tryNanoseconds].
     *
     * # Panics
     *
     * This panics when the number of nanoseconds is too small or too big.
     * The minimum value is `- 9, 223, 372, 036, 854, 775, 807`.
     * The maximum value is `9, 223, 372, 036, 854, 775, 807`.
     */
    public open fun nanoseconds(nanoseconds: Long): Span = this.tryNanoseconds(nanoseconds).expect("value for nanoseconds is out of bounds")

    /**
     * Fallible methods for setting units on a `Span`.
     *
     * These methods are useful when the span is made up of user provided values
     * that may not be in range.
     */
    /**
     * Set the number of years on this span. The value may be negative.
     *
     * The panicking version of this method is [Span.years].
     *
     * # Errors
     *
     * This returns an error when the number of years is too small or too big.
     * The minimum value is `- 19, 998`.
     * The maximum value is `19, 998`.
     */
    public open fun tryYears(years: Long): Result<Span, Error> {
        val years1 = when (val tryResult = SpanYears.tryNew("years", years)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.yearsRanged(years1))
    }

    /**
     * Set the number of months on this span. The value may be negative.
     *
     * The panicking version of this method is [Span.months].
     *
     * # Errors
     *
     * This returns an error when the number of months is too small or too big.
     * The minimum value is `- 239, 976`.
     * The maximum value is `239, 976`.
     */
    public open fun tryMonths(months: Long): Result<Span, Error> {
        val months1 = when (val tryResult = Ri64.tryNew("months", months)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.monthsRanged(months1))
    }

    /**
     * Set the number of weeks on this span. The value may be negative.
     *
     * The panicking version of this method is [Span.weeks].
     *
     * # Errors
     *
     * This returns an error when the number of weeks is too small or too big.
     * The minimum value is `- 1, 043, 497`.
     * The maximum value is `1_043_497`.
     */
    public open fun tryWeeks(weeks: Long): Result<Span, Error> {
        val weeks1 = when (val tryResult = Ri64.tryNew("weeks", weeks)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.weeksRanged(weeks1))
    }

    /**
     * Set the number of days on this span. The value may be negative.
     *
     * The panicking version of this method is [Span.days].
     *
     * # Errors
     *
     * This returns an error when the number of days is too small or too big.
     * The minimum value is `- 7, 304, 484`.
     * The maximum value is `7, 304, 484`.
     */
    public open fun tryDays(days: Long): Result<Span, Error> {
        val days1 = when (val tryResult = Ri64.tryNew("days", days)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.daysRanged(days1))
    }

    /**
     * Set the number of hours on this span. The value may be negative.
     *
     * The panicking version of this method is [Span.hours].
     *
     * # Errors
     *
     * This returns an error when the number of hours is too small or too big.
     * The minimum value is `- 175, 307, 616`.
     * The maximum value is `175, 307, 616`.
     */
    public open fun tryHours(hours: Long): Result<Span, Error> {
        val hours1 = when (val tryResult = Ri64.tryNew("hours", hours)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.hoursRanged(hours1))
    }

    /**
     * Set the number of minutes on this span. The value may be negative.
     *
     * The panicking version of this method is [Span.minutes].
     *
     * # Errors
     *
     * This returns an error when the number of minutes is too small or too big.
     * The minimum value is `- 10, 518, 456, 960`.
     * The maximum value is `10, 518, 456, 960`.
     */
    public open fun tryMinutes(minutes: Long): Result<Span, Error> {
        val minutes1 = when (val tryResult = Ri64.tryNew("minutes", minutes)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.minutesRanged(minutes1))
    }

    /**
     * Set the number of seconds on this span. The value may be negative.
     *
     * The panicking version of this method is [Span.seconds].
     *
     * # Errors
     *
     * This returns an error when the number of seconds is too small or too big.
     * The minimum value is `- 631, 107, 417, 600`.
     * The maximum value is `631, 107, 417, 600`.
     */
    public open fun trySeconds(seconds: Long): Result<Span, Error> {
        val seconds1 = when (val tryResult = Ri64.tryNew("seconds", seconds)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.secondsRanged(seconds1))
    }

    /**
     * Set the number of milliseconds on this span. The value may be negative.
     *
     * The panicking version of this method is [Span.milliseconds].
     *
     * # Errors
     *
     * This returns an error when the number of milliseconds is too small or
     * too big.
     * The minimum value is `- 631, 107, 417, 600, 000`.
     * The maximum value is `631, 107, 417, 600, 000`.
     */
    public open fun tryMilliseconds(milliseconds: Long): Result<Span, Error> {
        val milliseconds1 = when (val tryResult = Ri64.tryNew("milliseconds", milliseconds)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.millisecondsRanged(milliseconds1))
    }

    /**
     * Set the number of microseconds on this span. The value may be negative.
     *
     * The panicking version of this method is [Span.microseconds].
     *
     * # Errors
     *
     * This returns an error when the number of microseconds is too small or
     * too big.
     * The minimum value is `- 631, 107, 417, 600, 000, 000`.
     * The maximum value is `631, 107, 417, 600, 000, 000`.
     */
    public open fun tryMicroseconds(microseconds: Long): Result<Span, Error> {
        val microseconds1 = when (val tryResult = Ri64.tryNew("microseconds", microseconds)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.microsecondsRanged(microseconds1))
    }

    /**
     * Set the number of nanoseconds on this span. The value may be negative.
     *
     * Note that unlike all other units, a 64-bit integer number of
     * nanoseconds is not big enough to represent all possible spans between
     * all possible datetimes supported by Jiff. This means, for example, that
     * computing a span between two datetimes that are far enough apart _and_
     * requesting a largest unit of [Unit.Nanosecond], might return an
     * error due to lack of precision.
     *
     * The panicking version of this method is [Span.nanoseconds].
     *
     * # Errors
     *
     * This returns an error when the number of nanoseconds is too small or
     * too big.
     * The minimum value is `- 9, 223, 372, 036, 854, 775, 807`.
     * The maximum value is `9, 223, 372, 036, 854, 775, 807`.
     */
    public open fun tryNanoseconds(nanoseconds: Long): Result<Span, Error> {
        val nanoseconds1 = when (val tryResult = Ri64.tryNew("nanoseconds", nanoseconds)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.nanosecondsRanged(nanoseconds1))
    }

    /**
     * Routines for accessing the individual units in a `Span`.
     */
    /**
     * Returns the number of year units in this span.
     *
     * Note that this is not the same as the total number of years in the
     * span. To get that, you'll need to use either [Span.round] or
     * [Span.total].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.date
     *
     * val span = 3.years().months(24)
     * check(3 == span.getYears())
     * check(5.0 == span.total(Pair(Unit.Year, date(2024, 1, 1))).getOrElse { return Result.failure(it) })
     * ```
     */
    public open fun getYears(): Short = this.getYearsRanged().get()

    /**
     * Returns the number of month units in this span.
     *
     * Note that this is not the same as the total number of months in the
     * span. To get that, you'll need to use either [Span.round] or
     * [Span.total].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.date
     *
     * val span = 7.months().days(59)
     * check(7 == span.getMonths())
     * check(9.0 == span.total(Pair(Unit.Month, date(2022, 6, 1))).getOrElse { return Result.failure(it) })
     * ```
     */
    public open fun getMonths(): Int = this.getMonthsRanged().get()

    /**
     * Returns the number of week units in this span.
     *
     * Note that this is not the same as the total number of weeks in the
     * span. To get that, you'll need to use either [Span.round] or
     * [Span.total].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.date
     *
     * val span = 3.weeks().days(14)
     * check(3 == span.getWeeks())
     * check(5.0 == span.total(Pair(Unit.Week, date(2024, 1, 1))).getOrElse { return Result.failure(it) })
     * ```
     */
    public open fun getWeeks(): Int = this.getWeeksRanged().get()

    /**
     * Returns the number of day units in this span.
     *
     * Note that this is not the same as the total number of days in the
     * span. To get that, you'll need to use either [Span.round] or
     * [Span.total].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.Zoned
     *
     * val span = 3.days().hours(47)
     * check(3 == span.getDays())
     * val zdt: Zoned = "2024-03-07[America/NewYork]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
     * check(5.0 == span.total(Pair(Unit.Day, zdt)).getOrElse { return Result.failure(it) })
     * ```
     */
    public open fun getDays(): Int = this.getDaysRanged().get()

    /**
     * Returns the number of hour units in this span.
     *
     * Note that this is not the same as the total number of hours in the
     * span. To get that, you'll need to use either [Span.round] or
     * [Span.total].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span = 3.hours().minutes(120)
     * check(3 == span.getHours())
     * check(5.0 == span.total(Unit.Hour).getOrElse { return Result.failure(it) })
     * ```
     */
    public open fun getHours(): Int = this.getHoursRanged().get()

    /**
     * Returns the number of minute units in this span.
     *
     * Note that this is not the same as the total number of minutes in the
     * span. To get that, you'll need to use either [Span.round] or
     * [Span.total].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span = 3.minutes().seconds(120)
     * check(3 == span.getMinutes())
     * check(5.0 == span.total(Unit.Minute).getOrElse { return Result.failure(it) })
     * ```
     */
    public open fun getMinutes(): Long = this.getMinutesRanged().get()

    /**
     * Returns the number of second units in this span.
     *
     * Note that this is not the same as the total number of seconds in the
     * span. To get that, you'll need to use either [Span.round] or
     * [Span.total].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span = 3.seconds().milliseconds(2000)
     * check(3 == span.getSeconds())
     * check(5.0 == span.total(Unit.Second).getOrElse { return Result.failure(it) })
     * ```
     */
    public open fun getSeconds(): Long = this.getSecondsRanged().get()

    /**
     * Returns the number of millisecond units in this span.
     *
     * Note that this is not the same as the total number of milliseconds in
     * the span. To get that, you'll need to use either [Span.round] or
     * [Span.total].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span = 3.milliseconds().microseconds(2000)
     * check(3 == span.getMilliseconds())
     * check(5.0 == span.total(Unit.Millisecond).getOrElse { return Result.failure(it) })
     * ```
     */
    public open fun getMilliseconds(): Long = this.getMillisecondsRanged().get()

    /**
     * Returns the number of microsecond units in this span.
     *
     * Note that this is not the same as the total number of microseconds in
     * the span. To get that, you'll need to use either [Span.round] or
     * [Span.total].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span = 3.microseconds().nanoseconds(2000)
     * check(3 == span.getMicroseconds())
     * check(5.0 == span.total(Unit.Microsecond).getOrElse { return Result.failure(it) })
     * ```
     */
    public open fun getMicroseconds(): Long = this.getMicrosecondsRanged().get()

    /**
     * Returns the number of nanosecond units in this span.
     *
     * Note that this is not the same as the total number of nanoseconds in
     * the span. To get that, you'll need to use either [Span.round] or
     * [Span.total].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span = 3.microseconds().nanoseconds(2000)
     * check(2000 == span.getNanoseconds())
     * check(5000.0 == span.total(Unit.Nanosecond).getOrElse { return Result.failure(it) })
     * ```
     */
    public open fun getNanoseconds(): Long = this.getNanosecondsRanged().get()

    /**
     * Routines for manipulating, comparing and inspecting `Span` values.
     */
    /**
     * Returns a new span that is the absolute value of this span.
     *
     * If this span is zero or positive, then this is a no-op.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     *
     * val span = -100.seconds()
     * check(span.toString() == "-PT100S")
     * val span1 = span.abs()
     * check(span1.toString() == "PT100S")
     * ```
     */
    public open fun abs(): Span {
        if (this.isZero()) {
            return this
        }
        return this.copy(sign = Ri8.N(1))
    }

    /**
     * Returns a new span that negates this span.
     *
     * If this span is zero, then this is a no-op. If this span is negative,
     * then the returned span is positive. If this span is positive, then
     * the returned span is negative.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     *
     * val span = 100.days()
     * check(span.toString() == "P100D")
     * val span1 = span.negate()
     * check(span1.toString() == "-P100D")
     * ```
     *
     * # Example: available via the negation operator
     *
     * This routine can also be used via `-`:
     *
     * ```kotlin
     * import jiff.ToSpan
     *
     * val span = 100.days()
     * check(span.toString() == "P100D")
     * val span1 = -span
     * check(span1.toString() == "-P100D")
     * ```
     */
    public open fun negate(): Span = this.copy(sign = -this.sign)

    /**
     * Returns the "sign number" or "signum" of this span.
     *
     * The number returned is `- 1` when this span is negative,
     * `0` when this span is zero and `1` when this span is positive.
     */
    public open fun signum(): Byte = this.sign.signum().get()

    /**
     * Returns true if and only if this span is positive.
     *
     * This returns false when the span is zero or negative.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     *
     * check(!2.months().isNegative())
     * check((-2.months()).isNegative())
     * ```
     */
    public open fun isPositive(): Boolean = this.getSignRanged() > 0

    /**
     * Returns true if and only if this span is negative.
     *
     * This returns false when the span is zero or positive.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     *
     * check(!2.months().isNegative())
     * check((-2.months()).isNegative())
     * ```
     */
    public open fun isNegative(): Boolean = this.getSignRanged() < 0

    /**
     * Returns true if and only if every field in this span is set to `0`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.Span
     * import jiff.ToSpan
     *
     * check(Span.new().isZero())
     * check(Span.default().isZero())
     * check(0.seconds().isZero())
     * check(!0.seconds().seconds(1).isZero())
     * check(0.seconds().seconds(1).seconds(0).isZero())
     * ```
     */
    public open fun isZero(): Boolean = this.sign == 0

    /**
     * Returns this `Span` as a value with a type that implements the
     * `Hash`, `Eq` and `PartialEq` traits in a fieldwise fashion.
     *
     * A `SpanFieldwise` is meant to make it easy to compare two spans in a
     * "dumb" way based purely on its unit values. This is distinct from
     * something like [Span.compare] that performs a comparison on the
     * actual elapsed time of two spans.
     *
     * It is generally discouraged to use `SpanFieldwise` since spans that
     * represent an equivalent elapsed amount of time may compare unequal.
     * However, in some cases, it is useful to be able to assert precise
     * field values. For example, Jiff itself makes heavy use of fieldwise
     * comparisons for tests.
     *
     * # Example: the difference between `SpanFieldwise` and `Span.compare`
     *
     * In short, `SpanFieldwise` considers `2 hours` and `120 minutes` to be
     * distinct values, but `Span.compare` considers them to be equivalent:
     *
     * ```kotlin
     * import jiff.ToSpan
     * import std.cmp.Ordering
     *
     * check(120.minutes().fieldwise() != 2.hours().fieldwise())
     * check(120.minutes().compare(2.hours()).getOrElse { return Result.failure(it) } == Ordering.Equal)
     * ```
     */
    public open fun fieldwise(): SpanFieldwise = SpanFieldwise(this)

    /**
     * Multiplies each field in this span by a given integer.
     *
     * If this would cause any individual field in this span to overflow, then
     * this returns an error.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     *
     * val span = 4.days().seconds(8)
     * check(span.checkedMul(2).getOrElse { return Result.failure(it) } == 8.days().seconds(16).fieldwise())
     * check(span.checkedMul(-3).getOrElse { return Result.failure(it) } == -12.days().seconds(24).fieldwise())
     * // Notice that no re-balancing is done. It's "just" multiplication.
     * check(span.checkedMul(10).getOrElse { return Result.failure(it) } == 40.days().seconds(80).fieldwise())
     * val span1 = 10000.years()
     * // too big!
     * check(span1.checkedMul(3).isErr())
     * ```
     *
     * # Example: available via the multiplication operator
     *
     * This method can be used via the `*` operator. Note though that a panic
     * happens on overflow.
     *
     * ```kotlin
     * import jiff.ToSpan
     *
     * val span = 4.days().seconds(8)
     * check(span * 2 == 8.days().seconds(16).fieldwise())
     * check(2 * span == 8.days().seconds(16).fieldwise())
     * check(span * -3 == -12.days().seconds(24).fieldwise())
     * check(-3 * span == -12.days().seconds(24).fieldwise())
     * ```
     */
    public open fun checkedMul(rhs: Long): Result<Span, Error> {
        if (rhs == 0L) {
            return Result.Ok<Span, Error>(Span.default())
        } else if (rhs == 1L) {
            return Result.Ok<Span, Error>(this)
        }
        this.sign *= Sign.tryNew("span factor", rhs.signum()).expect("signum fits in ri8")
        // This is all somewhat odd, but since each of our span fields uses
        // a different primitive representation and range of allowed values,
        // we only seek to perform multiplications when they will actually
        // do something. Otherwise, we risk multiplying the mins/maxs of a
        // ranged integer and causing a spurious panic. Basically, the idea
        // here is the allowable values for our multiple depend on what we're
        // actually going to multiply with it. If our span has non-zero years,
        // then our multiple can't exceed the bounds of `SpanYears`, otherwise
        // it is guaranteed to overflow.
        if (this.years != 0) {
            val rhs1 = when (val tryResult = SpanYears.tryNew("years multiple", rhs)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
            this.years = when (val tryResult = this.years.tryCheckedMul("years", rhs1.abs())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        }
        if (this.months != 0) {
            val rhs2 = when (val tryResult = SpanMonths.tryNew("months multiple", rhs)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
            this.months = when (val tryResult = this.months.tryCheckedMul("months", rhs2.abs())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        }
        if (this.weeks != 0) {
            val rhs3 = when (val tryResult = SpanWeeks.tryNew("weeks multiple", rhs)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
            this.weeks = when (val tryResult = this.weeks.tryCheckedMul("weeks", rhs3.abs())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        }
        if (this.days != 0) {
            val rhs4 = when (val tryResult = SpanDays.tryNew("days multiple", rhs)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
            this.days = when (val tryResult = this.days.tryCheckedMul("days", rhs4.abs())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        }
        if (this.hours != 0) {
            val rhs5 = when (val tryResult = SpanHours.tryNew("hours multiple", rhs)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
            this.hours = when (val tryResult = this.hours.tryCheckedMul("hours", rhs5.abs())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        }
        if (this.minutes != 0) {
            val rhs6 = when (val tryResult = SpanMinutes.tryNew("minutes multiple", rhs)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
            this.minutes = when (val tryResult = this.minutes.tryCheckedMul("minutes", rhs6.abs())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        }
        if (this.seconds != 0) {
            val rhs7 = when (val tryResult = SpanSeconds.tryNew("seconds multiple", rhs)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
            this.seconds = when (val tryResult = this.seconds.tryCheckedMul("seconds", rhs7.abs())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        }
        if (this.milliseconds != 0) {
            val rhs8 = when (val tryResult = SpanMilliseconds.tryNew("milliseconds multiple", rhs)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
            this.milliseconds = when (val tryResult = this.milliseconds.tryCheckedMul("milliseconds", rhs8.abs())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        }
        if (this.microseconds != 0) {
            val rhs9 = when (val tryResult = SpanMicroseconds.tryNew("microseconds multiple", rhs)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
            this.microseconds = when (val tryResult = this.microseconds.tryCheckedMul("microseconds", rhs9.abs())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        }
        if (this.nanoseconds != 0) {
            val rhs10 = when (val tryResult = SpanNanoseconds.tryNew("nanoseconds multiple", rhs)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
            this.nanoseconds = when (val tryResult = this.nanoseconds.tryCheckedMul("nanoseconds", rhs10.abs())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        }
        // N.B. We don't need to update `self.units` here since it shouldn't
        // change. The only way it could is if a unit goes from zero to
        // non-zero (which can't happen, because multiplication by zero is
        // always zero), or if a unit goes from non-zero to zero. That also
        // can't happen because we handle the case of the factor being zero
        // specially above, and it returns a `Span` will all units zero
        // correctly.
        return Result.Ok<Span, Error>(this)
    }

    /**
     * Adds a span to this one and returns the sum as a new span.
     *
     * When adding a span with units greater than hours, callers must provide
     * a relative datetime to anchor the spans.
     *
     * Arithmetic proceeds as specified in [RFC 5545]. Bigger units are
     * added together before smaller units.
     *
     * This routine accepts anything that implements `Into<SpanArithmetic>`.
     * There are some trait implementations that make using this routine
     * ergonomic:
     *
     * * `From<Span> for SpanArithmetic` adds the given span to this one.
     * * `From<(Span, civil.Date)> for SpanArithmetic` adds the given
     * span to this one relative to the given date. There are also `From`
     * implementations for `civil.DateTime` and `Zoned`.
     *
     * This also works with different duration types, such as
     * [SignedDuration] and [std.time.Duration], via additional trait
     * implementations:
     *
     * * `From<SignedDuration> for SpanArithmetic` adds the given duration to
     * this one.
     * * `From<(SignedDuration, civil.Date)> for SpanArithmetic` adds the
     * given duration to this one relative to the given date. There are also
     * `From` implementations for `civil.DateTime` and `Zoned`.
     *
     * And similarly for `std.time.Duration`.
     *
     * Adding a negative span is equivalent to subtracting its absolute value.
     *
     * The largest non-zero unit in the span returned is at most the largest
     * non-zero unit among the two spans being added. For an absolute
     * duration, its "largest" unit is considered to be nanoseconds.
     *
     * The sum returned is automatically re-balanced so that the span is not
     * "bottom heavy."
     *
     * [RFC 5545]: https://datatracker.ietf.org/doc/html/rfc5545
     *
     * # Errors
     *
     * This returns an error when adding the two spans would overflow any
     * individual field of a span. This will also return an error if either
     * of the spans have non-zero units of days or greater and no relative
     * reference time is provided.
     *
     * Callers may use [SpanArithmetic.daysAre24Hours] as a special
     * marker instead of providing a relative civil date to indicate that
     * all days should be 24 hours long. This also results in treating all
     * weeks as seven 24 hour days (168 hours).
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     *
     * check(1.hour().checkedAdd(30.minutes()).getOrElse { return Result.failure(it) } == 1.hour().minutes(30).fieldwise())
     * ```
     *
     * # Example: re-balancing
     *
     * This example shows how units are automatically rebalanced into bigger
     * units when appropriate.
     *
     * ```kotlin
     * import jiff.ToSpan
     *
     * val span1 = 2.hours().minutes(59)
     * val span2 = 2.minutes()
     * check(span1.checkedAdd(span2).getOrElse { return Result.failure(it) } == 3.hours().minutes(1).fieldwise())
     * ```
     *
     * # Example: days are not assumed to be 24 hours by default
     *
     * When dealing with units involving days or weeks, one must either
     * provide a relative datetime (shown in the following examples) or opt
     * into invariant 24 hour days:
     *
     * ```kotlin
     * import jiff.SpanRelativeTo
     * import jiff.ToSpan
     *
     * val span1 = 2.days().hours(23)
     * val span2 = 2.hours()
     * check(span1.checkedAdd(Pair(span2, SpanRelativeTo.daysAre24Hours())).getOrElse { return Result.failure(it) } == 3.days().hours(1).fieldwise())
     * ```
     *
     * # Example: adding spans with calendar units
     *
     * If you try to add two spans with calendar units without specifying a
     * relative datetime, you'll get an error:
     *
     * ```kotlin
     * import jiff.ToSpan
     *
     * val span1 = 1.month().days(15)
     * val span2 = 15.days()
     * check(span1.checkedAdd(span2).isErr())
     * ```
     *
     * A relative datetime is needed because calendar spans may correspond to
     * different actual durations depending on where the span begins:
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val span1 = 1.month().days(15)
     * val span2 = 15.days()
     * // 1 month from March 1 is 31 days...
     * check(span1.checkedAdd(Pair(span2, date(2008, 3, 1))).getOrElse { return Result.failure(it) } == 2.months().fieldwise())
     * // ... but 1 month from April 1 is 30 days!
     * check(span1.checkedAdd(Pair(span2, date(2008, 4, 1))).getOrElse { return Result.failure(it) } == 1.month().days(30).fieldwise())
     * ```
     *
     * # Example: error on overflow
     *
     * Adding two spans can overflow, and this will result in an error:
     *
     * ```kotlin
     * import jiff.ToSpan
     *
     * check(19998.years().checkedAdd(1.year()).isErr())
     * ```
     *
     * # Example: adding an absolute duration to a span
     *
     * This shows how one isn't limited to just adding two spans together.
     * One can also add absolute durations to a span.
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import std.time.Duration
     *
     * check(1.hour().checkedAdd(SignedDuration.fromMins(30)).getOrElse { return Result.failure(it) } == 1.hour().minutes(30).fieldwise())
     * check(1.hour().checkedAdd(Duration.fromSecs(30 * 60)).getOrElse { return Result.failure(it) } == 1.hour().minutes(30).fieldwise())
     * ```
     *
     * Note that even when adding an absolute duration, if the span contains
     * non-uniform units, you still need to provide a relative datetime:
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * // Might be 1 month or less than 1 month!
     * val dur = SignedDuration.fromHours(30 * 24)
     * // No relative datetime provided even when the span
     * // contains non-uniform units results in an error.
     * check(1.month().checkedAdd(dur).isErr())
     * // In this case, 30 days is one month (April).
     * check(1.month().checkedAdd(Pair(dur, date(2024, 3, 1))).getOrElse { return Result.failure(it) } == 2.months().fieldwise())
     * // In this case, 30 days is less than one month (May).
     * check(1.month().checkedAdd(Pair(dur, date(2024, 4, 1))).getOrElse { return Result.failure(it) } == 1.month().days(30).fieldwise())
     * ```
     */
    public open fun checkedAdd(options: SpanArithmetic): Result<Span, Error> {
        val options1: SpanArithmetic = options
        return options1.checkedAdd(this)
    }

    public open fun checkedAddSpan(relative: SpanRelativeTo?, span: Span): Result<Span, Error> {
        val (span1, span2) = Pair(this, span)
        val unit = span1.largestUnit().max(span2.largestUnit())
        val start =
            when (relative) {
                null -> {
                    when (val tryResult = requiresRelativeDateErr(unit)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    return span1.checkedAddInvariant(unit, span2)
                }
                else -> {
                    val r = relative
                    when (val matchVal = when (val tryResult = r.toRelative(unit)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }) {
                        null -> { return span1.checkedAddInvariant(unit, span2) }
                        else -> {
                            val r1 = matchVal
                            r1
                        }
                    }
                }
            }
        val mid = when (val tryResult = start.checkedAdd(span1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        val end = when (val tryResult = mid.checkedAdd(span2)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return start.until(unit, end)
    }

    public open fun checkedAddDuration(relative: SpanRelativeTo?, duration: SignedDuration): Result<Span, Error> {
        val (span1, dur2) = Pair(this, duration)
        val unit = span1.largestUnit()
        val start =
            when (relative) {
                null -> {
                    when (val tryResult = requiresRelativeDateErr(unit)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    return span1.checkedAddInvariantDuration(unit, dur2)
                }
                else -> {
                    val r = relative
                    when (val matchVal = when (val tryResult = r.toRelative(unit)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }) {
                        null -> {
                            return span1.checkedAddInvariantDuration(unit, dur2)
                        }
                        else -> {
                            val r1 = matchVal
                            r1
                        }
                    }
                }
            }
        val mid = when (val tryResult = start.checkedAdd(span1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        val end = when (val tryResult = mid.checkedAddDuration(dur2)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return start.until(unit, end)
    }

    /**
     * Like `checkedAdd`, but only applies for invariant units. That is,
     * when *both* spans whose non-zero units are all hours or smaller
     * (or weeks or smaller with the "days are 24 hours" marker).
     */
    public open fun checkedAddInvariant(unit: Unit, span: Span): Result<Span, Error> {
        check(unit <= Unit.Week)
        val nanos1 = this.toInvariantNanoseconds()
        val nanos2 = span.toInvariantNanoseconds()
        val sum = nanos1 + nanos2
        return Span.fromInvariantNanoseconds(unit, sum)
    }

    /**
     * Like `checkedAddInvariant`, but adds an absolute duration.
     */
    public open fun checkedAddInvariantDuration(unit: Unit, duration: SignedDuration): Result<Span, Error> {
        check(unit <= Unit.Week)
        val nanos1 = this.toInvariantNanoseconds()
        val nanos2 = NoUnits96.newUnchecked(duration.asNanos())
        val sum = nanos1 + nanos2
        return Span.fromInvariantNanoseconds(unit, sum)
    }

    /**
     * This routine is identical to [Span.checkedAdd] with the given
     * duration negated.
     *
     * # Errors
     *
     * This has the same error conditions as [Span.checkedAdd].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import std.time.Duration
     *
     * check(1.hour().checkedSub(30.minutes()).getOrElse { return Result.failure(it) } == 30.minutes().fieldwise())
     * check(1.hour().checkedSub(SignedDuration.fromMins(30)).getOrElse { return Result.failure(it) } == 30.minutes().fieldwise())
     * check(1.hour().checkedSub(Duration.fromSecs(30 * 60)).getOrElse { return Result.failure(it) } == 30.minutes().fieldwise())
     * ```
     */
    public open fun checkedSub(options: SpanArithmetic): Result<Span, Error> {
        val options1: SpanArithmetic = options
        options1.duration = when (val tryResult = options1.duration.checkedNeg()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return options1.checkedAdd(this)
    }

    /**
     * Compares two spans in terms of how long they are. Negative spans are
     * considered shorter than the zero span.
     *
     * Two spans compare equal when they correspond to the same duration
     * of time, even if their individual fields are different. This is in
     * contrast to the `Eq` trait implementation of `Span`, which performs
     * exact field-wise comparisons. This split exists because the comparison
     * provided by this routine is "heavy" in that it may need to do
     * datetime arithmetic to return an answer. In contrast, the `Eq` trait
     * implementation is "cheap."
     *
     * This routine accepts anything that implements `Into<SpanCompare>`.
     * There are some trait implementations that make using this routine
     * ergonomic:
     *
     * * `From<Span> for SpanCompare` compares the given span to this one.
     * * `From<(Span, civil.Date)> for SpanArithmetic` compares the given
     * span to this one relative to the given date. There are also `From`
     * implementations for `civil.DateTime` and `Zoned`.
     *
     * # Errors
     *
     * If either of the spans being compared have a non-zero calendar unit
     * (units bigger than hours), then this routine requires a relative
     * datetime. If one is not provided, then an error is returned.
     *
     * An error can also occur when adding either span to the relative
     * datetime given results in overflow.
     *
     * Callers may use [SpanArithmetic.daysAre24Hours] as a special
     * marker instead of providing a relative civil date to indicate that
     * all days should be 24 hours long. This also results in treating all
     * weeks as seven 24 hour days (168 hours).
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     *
     * val span1 = 3.hours()
     * val span2 = 180.minutes()
     * check(span1.compare(span2).getOrElse { return Result.failure(it) } == Ordering.Equal)
     * // But notice that the two spans are not equal via `Eq`:
     * check(span1.fieldwise() != span2.fieldwise())
     * ```
     *
     * # Example: negative spans are less than zero
     *
     * ```kotlin
     * import jiff.ToSpan
     *
     * val span1 = -1.second()
     * val span2 = 0.seconds()
     * check(span1.compare(span2).getOrElse { return Result.failure(it) } == Ordering.Less)
     * ```
     *
     * # Example: comparisons take DST into account
     *
     * When a relative datetime is time zone aware, then DST is taken into
     * account when comparing spans:
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.Zoned
     * import jiff.civil
     *
     * val span1 = 79.hours().minutes(10)
     * val span2 = 3.days().hours(7).seconds(630)
     * val span3 = 3.days().hours(6).minutes(50)
     * val relative: Zoned = "2020-11-01T00-07[America/LosAngeles]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
     * var spans = mutableListOf(span1, span2, span3)
     * spans.sortBy({ s1, s2 -> s1.compare(Pair(s2, relative)).unwrap() })
     * check(spans.map({ sp -> sp.fieldwise() }) == listOf(span1.fieldwise(), span3.fieldwise(), span2.fieldwise()))
     * // Compare with the result of sorting without taking DST into account.
     * // We can that by providing a relative civil date:
     * val relative1 = civil.date(2020, 11, 1)
     * spans.sortBy({ s1, s2 -> s1.compare(Pair(s2, relative1)).unwrap() })
     * check(spans.map({ sp -> sp.fieldwise() }) == listOf(span3.fieldwise(), span1.fieldwise(), span2.fieldwise()))
     * ```
     *
     * See the examples for [Span.total] if you want to sort spans without
     * an `unwrap()` call.
     */
    public open fun compare(options: SpanCompare): Result<Ordering, Error> {
        val options1: SpanCompare = options
        return options1.compare(this)
    }

    /**
     * Returns a floating point number representing the total number of a
     * specific unit (as given) in this span. If the span is not evenly
     * divisible by the requested units, then the number returned may have a
     * fractional component.
     *
     * This routine accepts anything that implements `Into<SpanTotal>`. There
     * are some trait implementations that make using this routine ergonomic:
     *
     * * `From<Unit> for SpanTotal` computes a total for the given unit in
     * this span.
     * * `From<(Unit, civil.Date)> for SpanTotal` computes a total for the
     * given unit in this span, relative to the given date. There are also
     * `From` implementations for `civil.DateTime` and `Zoned`.
     *
     * # Errors
     *
     * If this span has any non-zero calendar unit (units bigger than hours),
     * then this routine requires a relative datetime. If one is not provided,
     * then an error is returned.
     *
     * An error can also occur when adding the span to the relative
     * datetime given results in overflow.
     *
     * Callers may use [SpanArithmetic.daysAre24Hours] as a special
     * marker instead of providing a relative civil date to indicate that
     * all days should be 24 hours long. This also results in treating all
     * weeks as seven 24 hour days (168 hours).
     *
     * # Example
     *
     * This example shows how to find the number of seconds in a particular
     * span:
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span = 3.hours().minutes(10)
     * check(span.total(Unit.Second).getOrElse { return Result.failure(it) } == 11400.0)
     * ```
     *
     * # Example: 24 hour days
     *
     * This shows how to find the total number of 24 hour days in
     * `123, 456, 789` seconds.
     *
     * ```kotlin
     * import jiff.SpanTotal
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span = 123456789.seconds()
     * check(span.total(SpanTotal.from(Unit.Day).daysAre24Hours()).getOrElse { return Result.failure(it) } == 1428.8980208333332)
     * ```
     *
     * # Example: DST is taken into account
     *
     * The month of March 2024 in `America / NewYork` had 31 days, but one of
     * those days was 23 hours long due a transition into daylight saving
     * time:
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.date
     *
     * val span = 744.hours()
     * val relative = date(2024, 3, 1).inTz("America/NewYork").getOrElse { return Result.failure(it) }
     * // Because of the short day, 744 hours is actually a little *more* than
     * // 1 month starting from 2024-03-01.
     * check(span.total(Pair(Unit.Month, relative)).getOrElse { return Result.failure(it) } == 1.0013888888888889)
     * ```
     *
     * Now compare what happens when the relative datetime is civil and not
     * time zone aware:
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.date
     *
     * val span = 744.hours()
     * val relative = date(2024, 3, 1)
     * check(span.total(Pair(Unit.Month, relative)).getOrElse { return Result.failure(it) } == 1.0)
     * ```
     *
     * # Example: infallible sorting
     *
     * The sorting example in [Span.compare] has to use `unwrap()` in
     * its `sortBy(..)` call because `Span.compare` may fail and there
     * is no "fallible" sorting routine in Rust's standard library (as of
     * 2024-07-07). While the ways in which `Span.compare` can fail for
     * a valid configuration are limited to overflow for "extreme" values, it
     * is possible to sort spans infallibly by computing floating point
     * representations for each span up-front:
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.Zoned
     * import jiff.civil.Date
     *
     * val span1 = 79.hours().minutes(10)
     * val span2 = 3.days().hours(7).seconds(630)
     * val span3 = 3.days().hours(6).minutes(50)
     * val relative: Zoned = "2020-11-01T00-07[America/LosAngeles]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
     * var spans = mutableListOf(Pair(span1, span1.total(Pair(Unit.Day, relative)).getOrElse { return Result.failure(it) }), Pair(span2, span2.total(Pair(Unit.Day, relative)).getOrElse { return Result.failure(it) }), Pair(span3, span3.total(Pair(Unit.Day, relative)).getOrElse { return Result.failure(it) }))
     * spans.sortBy({ (_, total1), (_, total2) -> total1.totalCmp(total2) })
     * check(spans.map({ (sp, _) -> sp.fieldwise() }) == listOf(span1.fieldwise(), span3.fieldwise(), span2.fieldwise()))
     * // Compare with the result of sorting without taking DST into account.
     * // We do that here by providing a relative civil date.
     * val relative1: Date = "2020-11-01".parse(Date.parse).getOrElse { return Result.failure(it) }
     * var spans1 = mutableListOf(Pair(span1, span1.total(Pair(Unit.Day, relative1)).getOrElse { return Result.failure(it) }), Pair(span2, span2.total(Pair(Unit.Day, relative1)).getOrElse { return Result.failure(it) }), Pair(span3, span3.total(Pair(Unit.Day, relative1)).getOrElse { return Result.failure(it) }))
     * spans1.sortBy({ (_, total1), (_, total2) -> total1.totalCmp(total2) })
     * check(spans1.map({ (sp, _) -> sp.fieldwise() }) == listOf(span3.fieldwise(), span1.fieldwise(), span2.fieldwise()))
     * ```
     */
    public open fun total(options: SpanTotal): Result<Double, Error> {
        val options1: SpanTotal = options
        return options1.total(this)
    }

    /**
     * Returns a new span that is balanced and rounded.
     *
     * Rounding a span has a number of parameters, all of which are optional.
     * When no parameters are given, then no rounding or balancing is done,
     * and the span as given is returned. That is, it's a no-op.
     *
     * The parameters are, in brief:
     *
     * * [SpanRound.largest] sets the largest [Unit] that is allowed to
     * be non-zero in the span returned. When _only_ the largest unit is set,
     * rounding itself doesn't occur and instead the span is merely balanced.
     * * [SpanRound.smallest] sets the smallest [Unit] that is allowed to
     * be non-zero in the span returned. By default, it is set to
     * [Unit.Nanosecond], i.e., no rounding occurs. When the smallest unit
     * is set to something bigger than nanoseconds, then the non-zero units
     * in the span smaller than the smallest unit are used to determine how
     * the span should be rounded. For example, rounding `1 hour 59 minutes`
     * to the nearest hour using the default rounding mode would produce
     * `2 hours`.
     * * [SpanRound.mode] determines how to handle the remainder when
     * rounding. The default is [RoundMode.HalfExpand], which corresponds
     * to how you were taught to round in school. Alternative modes, like
     * [RoundMode.Trunc], exist too. For example, a truncating rounding of
     * `1 hour 59 minutes` to the nearest hour would produce `1 hour`.
     * * [SpanRound.increment] sets the rounding granularity to use for
     * the configured smallest unit. For example, if the smallest unit is
     * minutes and the increment is 5, then the span returned will always have
     * its minute units set to a multiple of `5`.
     * * [SpanRound.relative] sets the datetime from which to interpret the
     * span. This is required when rounding spans with calendar units (years,
     * months or weeks). When a relative datetime is time zone aware, then
     * rounding accounts for the fact that not all days are 24 hours long.
     * When a relative datetime is omitted or is civil (not time zone aware),
     * then days are always 24 hours long.
     *
     * # Constructing a [SpanRound]
     *
     * This routine accepts anything that implements `Into<SpanRound>`. There
     * are a few key trait implementations that make this convenient:
     *
     * * `From<Unit> for SpanRound` will construct a rounding configuration
     * where the smallest unit is set to the one given.
     * * `From<(Unit, Long)> for SpanRound` will construct a rounding
     * configuration where the smallest unit and the rounding increment are
     * set to the ones given.
     *
     * To set other options (like the largest unit, the rounding mode and the
     * relative datetime), one must explicitly create a `SpanRound` and pass
     * it to this routine.
     *
     * # Errors
     *
     * In general, there are two main ways for rounding to fail: an improper
     * configuration like trying to round a span with calendar units but
     * without a relative datetime, or when overflow occurs. Overflow can
     * occur when the span, added to the relative datetime if given, would
     * exceed the minimum or maximum datetime values. Overflow can also occur
     * if the span is too big to fit into the requested unit configuration.
     * For example, a span like `19_998.years()` cannot be represented with a
     * 64-bit integer number of nanoseconds.
     *
     * Callers may use [SpanArithmetic.daysAre24Hours] as a special
     * marker instead of providing a relative civil date to indicate that
     * all days should be 24 hours long. This also results in treating all
     * weeks as seven 24 hour days (168 hours).
     *
     * # Example: balancing
     *
     * This example demonstrates balancing, not rounding. And in particular,
     * this example shows how to balance a span as much as possible (i.e.,
     * with units of hours or smaller) without needing to specify a relative
     * datetime:
     *
     * ```kotlin
     * import jiff.SpanRound
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span = 123456789123456789L.nanoseconds()
     * check(span.round(SpanRound.new().largest(Unit.Hour)).getOrElse { return Result.failure(it) }.fieldwise() == 34293.hours().minutes(33).seconds(9).milliseconds(123).microseconds(456).nanoseconds(789))
     * ```
     *
     * Or you can opt into invariant 24-hour days (and 7-day weeks) without a
     * relative date with [SpanRound.daysAre24Hours]:
     *
     * ```kotlin
     * import jiff.SpanRound
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span = 123456789123456789L.nanoseconds()
     * check(span.round(SpanRound.new().largest(Unit.Day).daysAre24Hours()).getOrElse { return Result.failure(it) }.fieldwise() == 1428.days().hours(21).minutes(33).seconds(9).milliseconds(123).microseconds(456).nanoseconds(789))
     * ```
     *
     * # Example: balancing and rounding
     *
     * This example is like the one before it, but where we round to the
     * nearest second:
     *
     * ```kotlin
     * import jiff.SpanRound
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span = 123456789123456789L.nanoseconds()
     * check(span.round(SpanRound.new().largest(Unit.Hour).smallest(Unit.Second)).getOrElse { return Result.failure(it) } == 34293.hours().minutes(33).seconds(9).fieldwise())
     * ```
     *
     * Or, just rounding to the nearest hour can make use of the
     * `From<Unit> for SpanRound` trait implementation:
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span = 123456789123456789L.nanoseconds()
     * check(span.round(Unit.Hour).getOrElse { return Result.failure(it) } == 34294.hours().fieldwise())
     * ```
     *
     * # Example: balancing with a relative datetime
     *
     * Even with calendar units, so long as a relative datetime is provided,
     * it's easy to turn days into bigger units:
     *
     * ```kotlin
     * import jiff.SpanRound
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.date
     *
     * val span = 1000.days()
     * val relative = date(2000, 1, 1)
     * val options = SpanRound.new().largest(Unit.Year).relative(relative)
     * check(span.round(options).getOrElse { return Result.failure(it) } == 2.years().months(8).days(26).fieldwise())
     * ```
     *
     * # Example: round to the nearest half-hour
     *
     * ```kotlin
     * import jiff.Span
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span: Span = "PT23h50m3.123s".parse(Span.parse).getOrElse { return Result.failure(it) }
     * check(span.round(Pair(Unit.Minute, 30)).getOrElse { return Result.failure(it) } == 24.hours().fieldwise())
     * ```
     *
     * # Example: yearly quarters in a span
     *
     * This example shows how to find how many full 3 month quarters are in a
     * particular span of time.
     *
     * ```kotlin
     * import jiff.RoundMode
     * import jiff.SpanRound
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.date
     *
     * val span1 = 10.months().days(15)
     * val round = SpanRound.new().smallest(Unit.Month).increment(3).mode(RoundMode.Trunc).relative(date(2024, 1, 1))
     * val span2 = span1.round(round).getOrElse { return Result.failure(it) }
     * check(span2.getMonths() / 3 == 3)
     * ```
     */
    public open fun round(options: SpanRound): Result<Span, Error> {
        val options1: SpanRound = options
        return options1.round(this)
    }

    /**
     * Converts a `Span` to a [SignedDuration] relative to the date given.
     *
     * In most cases, it is unlikely that you'll need to use this routine to
     * convert a `Span` to a `SignedDuration`. Namely, by default:
     *
     * * [Zoned.until] guarantees that the biggest non-zero unit is hours.
     * * [Timestamp.until] guarantees that the biggest non-zero unit is
     * seconds.
     * * [DateTime.until] guarantees that the biggest non-zero unit is
     * days.
     * * [Date.until] guarantees that the biggest non-zero unit is days.
     * * [Time.until] guarantees that the biggest non-zero unit is hours.
     *
     * In the above, only [DateTime.until] and [Date.until] return
     * calendar units by default. In which case, one may pass
     * [SpanRelativeTo.daysAre24Hours] or an actual relative date to
     * resolve the length of a day.
     *
     * Of course, any of the above can be changed by asking, for example,
     * `Zoned.until` to return units up to years.
     *
     * # Errors
     *
     * This returns an error if adding this span to the date given results in
     * overflow. This can also return an error if one uses
     * [SpanRelativeTo.daysAre24Hours] with a `Span` that has non-zero
     * units greater than weeks.
     *
     * # Example: converting a span with calendar units to a `SignedDuration`
     *
     * This compares the number of seconds in a non-leap year with a leap
     * year:
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val span = 1.year()
     * val duration = span.toDuration(date(2024, 1, 1)).getOrElse { return Result.failure(it) }
     * check(duration == SignedDuration.fromSecs(31622400))
     * val duration1 = span.toDuration(date(2023, 1, 1)).getOrElse { return Result.failure(it) }
     * check(duration1 == SignedDuration.fromSecs(31536000))
     * ```
     *
     * # Example: converting a span without a relative datetime
     *
     * If for some reason it doesn't make sense to include a
     * relative datetime, you can use this routine to convert a
     * `Span` with units up to weeks to a `SignedDuration` via the
     * [SpanRelativeTo.daysAre24Hours] marker:
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.SpanRelativeTo
     * import jiff.ToSpan
     * import jiff.civil.date
     *
     * val span = 1.week().days(1)
     * val duration = span.toDuration(SpanRelativeTo.daysAre24Hours()).getOrElse { return Result.failure(it) }
     * check(duration == SignedDuration.fromHours(192))
     * ```
     */
    public open fun toDuration(relative: SpanRelativeTo): Result<SignedDuration, Error> {
        val maxUnit = this.largestUnit()
        val relative1: SpanRelativeTo = relative
        val result = relative1.toRelative(maxUnit).transpose() ?: return Result.Ok<SignedDuration, Error>(this.toDurationInvariant())
        val relspan =
            when (val tryResult = result.andThen({ r -> r.intoRelativeSpan(Unit.Second, this) }).withContext({ when (val matchVal = relative1.kind) {
                is SpanRelativeToKind.Civil -> {
                    val (dt) = matchVal
                    err("could not compute normalized relative span from datetime {dt} and span {self}")
                }
                is SpanRelativeToKind.Zoned -> {
                    val (zdt) = matchVal
                    err("could not compute normalized relative span from datetime {zdt} and span {self}")
                }
                SpanRelativeToKind.DaysAre24Hours -> {
                    err("could not compute normalized relative span from {self} when all days are assumed to be 24 hours")
                }
            } })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<SignedDuration, Error>(tryResult.errValue()) }
        check(relspan.span.largestUnit() <= Unit.Second)
        return Result.Ok<SignedDuration, Error>(relspan.span.toDurationInvariant())
    }

    /**
     * Converts an entirely invariant span to a `SignedDuration`.
     *
     * Callers must ensure that this span has no units greater than weeks.
     * If it does have non-zero units of days or weeks, then every day is
     * considered 24 hours and every week 7 days. Generally speaking, callers
     * should also ensure that if this span does have non-zero day/week units,
     * then callers have either provided a civil relative date or the special
     * `SpanRelativeTo.daysAre24Hours()` marker.
     */
    public open fun toDurationInvariant(): SignedDuration {
        // This guarantees, at compile time, that a maximal invariant Span
        // (that is, all units are days or lower and all units are set to their
        // maximum values) will still balance out to a number of seconds that
        // fits into a `Long`. This in turn implies that a `SignedDuration` can
        // represent all possible invariant positive spans.
        val FITS_IN_U64: kotlin.Unit =
            run {
                check(I128.fromLong(Long.MAX_VALUE) > ((SpanWeeks.MAX * SECONDS_PER_CIVIL_WEEK.bound()) + (SpanDays.MAX * SECONDS_PER_CIVIL_DAY.bound()) + (SpanHours.MAX * SECONDS_PER_HOUR.bound()) + (SpanMinutes.MAX * SECONDS_PER_MINUTE.bound()) + SpanSeconds.MAX + (SpanMilliseconds.MAX / MILLIS_PER_SECOND.bound()) + (SpanMicroseconds.MAX / MICROS_PER_SECOND.bound()) + (SpanNanoseconds.MAX / NANOS_PER_SECOND.bound())))
            }
        val nanos = this.toInvariantNanoseconds()
        check(this.largestUnit() <= Unit.Week) { "units must be weeks or lower" }
        val seconds = nanos / NANOS_PER_SECOND
        val seconds1 = Long.from(seconds)
        val subsecNanos = nanos % NANOS_PER_SECOND
        // OK because % 1_000_000_000 above guarantees that the result fits
        // in a i32.
        val subsecNanos1 = Int.tryFrom(subsecNanos).unwrap()
        // SignedDuration.new can panic if |subsecNanos| >= 1_000_000_000
        // and seconds == (i64.Min,i64.Max). But this can never happen
        // because we guaranteed by construction above that |subsecNanos| <
        // 1_000_000_000.
        return SignedDuration.new(seconds1, subsecNanos1)
    }

    /**
     * Crate internal APIs that operate on ranged integer types.
     */
    public open fun yearsRanged(years: RInto<SpanYears>): Span {
        val years1 = years.rinto()
        val span = this.copy(years = years1.abs())
        span.sign = this.resign(years1, span)
        span.units = span.units.set(Unit.Year, years1 == 0)
        return span
    }

    public open fun monthsRanged(months: RInto<SpanMonths>): Span {
        val months1 = months.rinto()
        val span = this.copy(months = months1.abs())
        span.sign = this.resign(months1, span)
        span.units = span.units.set(Unit.Month, months1 == 0)
        return span
    }

    public open fun weeksRanged(weeks: RInto<SpanWeeks>): Span {
        val weeks1 = weeks.rinto()
        val span = this.copy(weeks = weeks1.abs())
        span.sign = this.resign(weeks1, span)
        span.units = span.units.set(Unit.Week, weeks1 == 0)
        return span
    }

    public open fun daysRanged(days: RInto<SpanDays>): Span {
        val days1 = days.rinto()
        val span = this.copy(days = days1.abs())
        span.sign = this.resign(days1, span)
        span.units = span.units.set(Unit.Day, days1 == 0)
        return span
    }

    public open fun hoursRanged(hours: RInto<SpanHours>): Span {
        val hours1 = hours.rinto()
        val span = this.copy(hours = hours1.abs())
        span.sign = this.resign(hours1, span)
        span.units = span.units.set(Unit.Hour, hours1 == 0)
        return span
    }

    public open fun minutesRanged(minutes: RInto<SpanMinutes>): Span {
        val minutes1 = minutes.rinto()
        val span = this.copy(minutes = minutes1.abs())
        span.sign = this.resign(minutes1, span)
        span.units = span.units.set(Unit.Minute, minutes1 == 0)
        return span
    }

    public open fun secondsRanged(seconds: RInto<SpanSeconds>): Span {
        val seconds1 = seconds.rinto()
        val span = this.copy(seconds = seconds1.abs())
        span.sign = this.resign(seconds1, span)
        span.units = span.units.set(Unit.Second, seconds1 == 0)
        return span
    }

    public open fun millisecondsRanged(milliseconds: RInto<SpanMilliseconds>): Span {
        val milliseconds1 = milliseconds.rinto()
        val span = this.copy(milliseconds = milliseconds1.abs())
        span.sign = this.resign(milliseconds1, span)
        span.units = span.units.set(Unit.Millisecond, milliseconds1 == 0)
        return span
    }

    public open fun microsecondsRanged(microseconds: RInto<SpanMicroseconds>): Span {
        val microseconds1 = microseconds.rinto()
        val span = this.copy(microseconds = microseconds1.abs())
        span.sign = this.resign(microseconds1, span)
        span.units = span.units.set(Unit.Microsecond, microseconds1 == 0)
        return span
    }

    public open fun nanosecondsRanged(nanoseconds: RInto<SpanNanoseconds>): Span {
        val nanoseconds1 = nanoseconds.rinto()
        val span = this.copy(nanoseconds = nanoseconds1.abs())
        span.sign = this.resign(nanoseconds1, span)
        span.units = span.units.set(Unit.Nanosecond, nanoseconds1 == 0)
        return span
    }

    public open fun tryYearsRanged(years: TryRInto<SpanYears>): Result<Span, Error> {
        val years1 = when (val tryResult = years.tryRinto("years")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.yearsRanged(years1))
    }

    public open fun tryMonthsRanged(months: TryRInto<SpanMonths>): Result<Span, Error> {
        val months1 = when (val tryResult = months.tryRinto("months")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.monthsRanged(months1))
    }

    public open fun tryWeeksRanged(weeks: TryRInto<SpanWeeks>): Result<Span, Error> {
        val weeks1 = when (val tryResult = weeks.tryRinto("weeks")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.weeksRanged(weeks1))
    }

    public open fun tryDaysRanged(days: TryRInto<SpanDays>): Result<Span, Error> {
        val days1 = when (val tryResult = days.tryRinto("days")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.daysRanged(days1))
    }

    public open fun tryHoursRanged(hours: TryRInto<SpanHours>): Result<Span, Error> {
        val hours1 = when (val tryResult = hours.tryRinto("hours")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.hoursRanged(hours1))
    }

    public open fun tryMinutesRanged(minutes: TryRInto<SpanMinutes>): Result<Span, Error> {
        val minutes1 = when (val tryResult = minutes.tryRinto("minutes")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.minutesRanged(minutes1))
    }

    public open fun trySecondsRanged(seconds: TryRInto<SpanSeconds>): Result<Span, Error> {
        val seconds1 = when (val tryResult = seconds.tryRinto("seconds")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.secondsRanged(seconds1))
    }

    public open fun tryMillisecondsRanged(milliseconds: TryRInto<SpanMilliseconds>): Result<Span, Error> {
        val milliseconds1 = when (val tryResult = milliseconds.tryRinto("milliseconds")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.millisecondsRanged(milliseconds1))
    }

    public open fun tryMicrosecondsRanged(microseconds: TryRInto<SpanMicroseconds>): Result<Span, Error> {
        val microseconds1 = when (val tryResult = microseconds.tryRinto("microseconds")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.microsecondsRanged(microseconds1))
    }

    public open fun tryNanosecondsRanged(nanoseconds: TryRInto<SpanNanoseconds>): Result<Span, Error> {
        val nanoseconds1 = when (val tryResult = nanoseconds.tryRinto("nanoseconds")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(this.nanosecondsRanged(nanoseconds1))
    }

    public open fun tryUnitsRanged(unit: Unit, value: RInto<NoUnits>): Result<Span, Error> {
        val value1 = value.rinto()
        return when (unit) {
            Unit.Year -> this.tryYearsRanged(value1)
            Unit.Month -> this.tryMonthsRanged(value1)
            Unit.Week -> this.tryWeeksRanged(value1)
            Unit.Day -> this.tryDaysRanged(value1)
            Unit.Hour -> this.tryHoursRanged(value1)
            Unit.Minute -> this.tryMinutesRanged(value1)
            Unit.Second -> this.trySecondsRanged(value1)
            Unit.Millisecond -> this.tryMillisecondsRanged(value1)
            Unit.Microsecond -> this.tryMicrosecondsRanged(value1)
            Unit.Nanosecond -> this.tryNanosecondsRanged(value1)
        }
    }

    public open fun getYearsRanged(): SpanYears = this.years * this.sign

    public open fun getMonthsRanged(): SpanMonths = this.months * this.sign

    public open fun getWeeksRanged(): SpanWeeks = this.weeks * this.sign

    public open fun getDaysRanged(): SpanDays = this.days * this.sign

    public open fun getHoursRanged(): SpanHours = this.hours * this.sign

    public open fun getMinutesRanged(): SpanMinutes = this.minutes * this.sign

    public open fun getSecondsRanged(): SpanSeconds = this.seconds * this.sign

    public open fun getMillisecondsRanged(): SpanMilliseconds = this.milliseconds * this.sign

    public open fun getMicrosecondsRanged(): SpanMicroseconds = this.microseconds * this.sign

    public open fun getNanosecondsRanged(): SpanNanoseconds = this.nanoseconds * this.sign

    public open fun getSignRanged(): Ri8 = this.sign

    public open fun getUnitsRanged(unit: Unit): NoUnits =
        when (unit) {
            Unit.Year -> this.getYearsRanged().rinto()
            Unit.Month -> this.getMonthsRanged().rinto()
            Unit.Week -> this.getWeeksRanged().rinto()
            Unit.Day -> this.getDaysRanged().rinto()
            Unit.Hour -> this.getHoursRanged().rinto()
            Unit.Minute -> this.getMinutesRanged().rinto()
            Unit.Second -> this.getSecondsRanged().rinto()
            Unit.Millisecond -> this.getMillisecondsRanged().rinto()
            Unit.Microsecond -> this.getMicrosecondsRanged().rinto()
            Unit.Nanosecond -> this.getNanosecondsRanged().rinto()
        }

    /**
     * Crate internal helper routines.
     */
    /**
     * Converts the non-variable units of this `Span` to a total number of
     * nanoseconds.
     *
     * This includes days and weeks, even though they can be of irregular
     * length during time zone transitions. If this applies, then callers
     * should set the days and weeks to `0` before calling this routine.
     *
     * All units above weeks are always ignored.
     */
    public open fun toInvariantNanoseconds(): NoUnits128 {
        var nanos = NoUnits128.rfrom(this.getNanosecondsRanged())
        nanos += NoUnits128.rfrom(this.getMicrosecondsRanged()) * NANOS_PER_MICRO
        nanos += NoUnits128.rfrom(this.getMillisecondsRanged()) * NANOS_PER_MILLI
        nanos += NoUnits128.rfrom(this.getSecondsRanged()) * NANOS_PER_SECOND
        nanos += NoUnits128.rfrom(this.getMinutesRanged()) * NANOS_PER_MINUTE
        nanos += NoUnits128.rfrom(this.getHoursRanged()) * NANOS_PER_HOUR
        nanos += NoUnits128.rfrom(this.getDaysRanged()) * NANOS_PER_CIVIL_DAY
        nanos += NoUnits128.rfrom(this.getWeeksRanged()) * NANOS_PER_CIVIL_WEEK
        return nanos
    }

    /**
     * Converts the non-variable units of this `Span` to a total number of
     * seconds if there is no fractional second component. Otherwise,
     * `None` is returned.
     *
     * This is useful for short-circuiting in arithmetic operations when
     * it's faster to only deal with seconds. And in particular, acknowledges
     * that nanosecond precision durations are somewhat rare.
     *
     * This includes days and weeks, even though they can be of irregular
     * length during time zone transitions. If this applies, then callers
     * should set the days and weeks to `0` before calling this routine.
     *
     * All units above weeks are always ignored.
     */
    public open fun toInvariantSeconds(): NoUnits? {
        if (this.hasFractionalSeconds()) {
            return null
        }
        var seconds = NoUnits.rfrom(this.getSecondsRanged())
        seconds += NoUnits.rfrom(this.getMinutesRanged()) * SECONDS_PER_MINUTE
        seconds += NoUnits.rfrom(this.getHoursRanged()) * SECONDS_PER_HOUR
        seconds += NoUnits.rfrom(this.getDaysRanged()) * SECONDS_PER_CIVIL_DAY
        seconds += NoUnits.rfrom(this.getWeeksRanged()) * SECONDS_PER_CIVIL_WEEK
        return seconds
    }

    /**
     * Returns true if and only if this span has at least one non-zero
     * fractional second unit.
     */
    public open fun hasFractionalSeconds(): Boolean = this.milliseconds != 0 || this.microseconds != 0 || this.nanoseconds != 0

    /**
     * Returns an equivalent span, but with all non-calendar (units below
     * days) set to zero.
     */
    public open fun onlyCalendar(): Span {
        val span = this
        span.hours = SpanHours.N(0)
        span.minutes = SpanMinutes.N(0)
        span.seconds = SpanSeconds.N(0)
        span.milliseconds = SpanMilliseconds.N(0)
        span.microseconds = SpanMicroseconds.N(0)
        span.nanoseconds = SpanNanoseconds.N(0)
        if (span.sign != 0 && span.years == 0 && span.months == 0 && span.weeks == 0 && span.days == 0) {
            span.sign = Sign.N(0)
        }
        span.units = span.units.onlyCalendar()
        return span
    }

    /**
     * Returns an equivalent span, but with all calendar (units above
     * hours) set to zero.
     */
    public open fun onlyTime(): Span {
        val span = this
        span.years = SpanYears.N(0)
        span.months = SpanMonths.N(0)
        span.weeks = SpanWeeks.N(0)
        span.days = SpanDays.N(0)
        if (span.sign != 0 && span.hours == 0 && span.minutes == 0 && span.seconds == 0 && span.milliseconds == 0 && span.microseconds == 0 && span.nanoseconds == 0) {
            span.sign = Sign.N(0)
        }
        span.units = span.units.onlyTime()
        return span
    }

    /**
     * Returns an equivalent span, but with all units greater than or equal to
     * the one given set to zero.
     */
    public open fun onlyLower(unit: Unit): Span {
        var span = this
        // Unit.Nanosecond is the minimum, so nothing can be smaller than it.
        if (unit <= Unit.Microsecond) {
            span = span.microsecondsRanged(C(0))
        }
        if (unit <= Unit.Millisecond) {
            span = span.millisecondsRanged(C(0))
        }
        if (unit <= Unit.Second) {
            span = span.secondsRanged(C(0))
        }
        if (unit <= Unit.Minute) {
            span = span.minutesRanged(C(0))
        }
        if (unit <= Unit.Hour) {
            span = span.hoursRanged(C(0))
        }
        if (unit <= Unit.Day) {
            span = span.daysRanged(C(0))
        }
        if (unit <= Unit.Week) {
            span = span.weeksRanged(C(0))
        }
        if (unit <= Unit.Month) {
            span = span.monthsRanged(C(0))
        }
        if (unit <= Unit.Year) {
            span = span.yearsRanged(C(0))
        }
        return span
    }

    /**
     * Returns an equivalent span, but with all units less than the one given
     * set to zero.
     */
    public open fun withoutLower(unit: Unit): Span {
        var span = this
        if (unit > Unit.Nanosecond) {
            span = span.nanosecondsRanged(C(0))
        }
        if (unit > Unit.Microsecond) {
            span = span.microsecondsRanged(C(0))
        }
        if (unit > Unit.Millisecond) {
            span = span.millisecondsRanged(C(0))
        }
        if (unit > Unit.Second) {
            span = span.secondsRanged(C(0))
        }
        if (unit > Unit.Minute) {
            span = span.minutesRanged(C(0))
        }
        if (unit > Unit.Hour) {
            span = span.hoursRanged(C(0))
        }
        if (unit > Unit.Day) {
            span = span.daysRanged(C(0))
        }
        if (unit > Unit.Week) {
            span = span.weeksRanged(C(0))
        }
        if (unit > Unit.Month) {
            span = span.monthsRanged(C(0))
        }
        // Unit.Year is the max, so nothing can be bigger than it.
        return span
    }

    /**
     * Returns an error corresponding to the smallest non-time non-zero unit.
     *
     * If all non-time units are zero, then this returns `None`.
     */
    public open fun smallestNonTimeNonZeroUnitError(): Error? {
        val nonTimeUnit = this.largestCalendarUnit()
        return err("operation can only be performed with units of hours or smaller, but found non-zero {unit} units (operations on `Timestamp`, `tz::Offset` and `civil::Time` don't support calendar units in a `Span`)", unit = nonTimeUnit.singular())
    }

    /**
     * Returns the largest non-zero calendar unit, or `None` if there are no
     * non-zero calendar units.
     */
    public open fun largestCalendarUnit(): Unit? = this.units().onlyCalendar().largestUnit()

    /**
     * Returns the largest non-zero unit in this span.
     *
     * If all components of this span are zero, then `Unit.Nanosecond` is
     * returned.
     */
    public open fun largestUnit() {
        (this.units().largestUnit() ?: Unit.Nanosecond)
    }

    /**
     * Returns the set of units on this `Span`.
     */
    public open fun units(): UnitSet = this.units

    /**
     * Returns a string containing the value of all non-zero fields.
     *
     * This is useful for debugging. Normally, this would be the "alternate"
     * debug impl (perhaps), but that's what insta uses and I preferred having
     * the friendly format used there since it is much more terse.
     */
    public open fun debug(): String {
        val buf = ""
        buf.append("Span { sign: ${this.sign}, units: ${this.units}").unwrap()
        if (this.years != 0) {
            buf.append(", years: ${this.years}").unwrap()
        }
        if (this.months != 0) {
            buf.append(", months: ${this.months}").unwrap()
        }
        if (this.weeks != 0) {
            buf.append(", weeks: ${this.weeks}").unwrap()
        }
        if (this.days != 0) {
            buf.append(", days: ${this.days}").unwrap()
        }
        if (this.hours != 0) {
            buf.append(", hours: ${this.hours}").unwrap()
        }
        if (this.minutes != 0) {
            buf.append(", minutes: ${this.minutes}").unwrap()
        }
        if (this.seconds != 0) {
            buf.append(", seconds: ${this.seconds}").unwrap()
        }
        if (this.milliseconds != 0) {
            buf.append(", milliseconds: ${this.milliseconds}").unwrap()
        }
        if (this.microseconds != 0) {
            buf.append(", microseconds: ${this.microseconds}").unwrap()
        }
        if (this.nanoseconds != 0) {
            buf.append(", nanoseconds: ${this.nanoseconds}").unwrap()
        }
        buf.append(" }").unwrap()
        return buf
    }

    /**
     * Given some new units to set on this span and the span updates with the
     * new units, this determines the what the sign of `new` should be.
     */
    public open fun resign(units: RInto<NoUnits>, new: Span): Sign {
        val units1 = units.rinto()
        // Negative units anywhere always makes the entire span negative.
        if (units1 < 0) {
            return Sign.N(-1)
        }
        var newIsZero = new.sign == 0 && units1 == 0
        // When `units == 0` and it was previously non-zero, then `new.sign`
        // won't be `0` and thus `newIsZero` will be false when it should
        // be true. So in this case, we need to re-check all the units to set
        // the sign correctly.
        if (units1 == 0) {
            newIsZero = new.years == 0 && new.months == 0 && new.weeks == 0 && new.days == 0 && new.hours == 0 && new.minutes == 0 && new.seconds == 0 && new.milliseconds == 0 && new.microseconds == 0 && new.nanoseconds == 0
        }
        return run {
            val matchVal = Pair(this.isZero(), newIsZero)
            when {
                matchVal.second == true -> Sign.N(0)
                matchVal.first == true && matchVal.second == false -> units1.signum().rinto()
                // If the old and new span are both non-zero, and we know our new
                // units are not negative, then the sign remains unchanged.
                else -> new.sign
            }
        }
    }

    public open fun fmt(f: StringBuilder) {
        DEFAULT_SPAN_PRINTER.printSpan(this, StdFmtWrite(f)).mapErr({ Error })
    }

    public open fun fmtDisplay(f: StringBuilder) {
        if (f.alternate()) {
            DEFAULT_SPAN_PRINTER.printSpan(this, StdFmtWrite(f)).mapErr({ Error })
        } else {
            io.github.kotlinmania.jiff.fmt.temporal.DEFAULT_SPAN_PRINTER.printSpan(this, StdFmtWrite(f)).mapErr({ Error })
        }
    }

    public override fun neg(): Span = this.negate()

    /**
     * This multiplies each unit in a span by an integer.
     *
     * This panics on overflow. For checked arithmetic, use [Span.checkedMul].
     */
    public override fun mul(rhs: Long): Span = (this.checkedMul(rhs) ?: error("multiplying `Span` by a scalar overflowed"))

    public open fun <S : Serializer> serialize(serializer: S): Result<Ok, Error> = serializer.collectStr(this)

    public open fun eq(rhs: SpanFieldwise): Boolean = this.fieldwise() == rhs

    public companion object {
        /**
         * Creates a new span representing a zero duration. That is, a duration
         * in which no time has passed.
         */
        public fun new(): Span = Span.default()

        /**
         * Converts the given number of nanoseconds to a `Span` whose units do not
         * exceed `largest`.
         *
         * Note that `largest` is capped at `Unit.Week`. Note though that if
         * any unit greater than `Unit.Week` is given, then it is treated as
         * `Unit.Day`. The only way to get weeks in the `Span` returned is to
         * specifically request `Unit.Week`.
         *
         * And also note that days in this context are civil days. That is, they
         * are always 24 hours long. Callers needing to deal with variable length
         * days should do so outside of this routine and should not provide a
         * `largest` unit bigger than `Unit.Hour`.
         */
        public fun fromInvariantNanoseconds(largest: Unit, nanos: RInto<NoUnits128>): Result<Span, Error> {
            val nanos1 = nanos.rinto()
            var span = Span.new()
            return when (largest) {
                Unit.Week -> {
                    val micros = nanos1.divCeil(NANOS_PER_MICRO)
                    span = when (val tryResult = span.tryNanosecondsRanged(nanos1.remCeil(NANOS_PER_MICRO))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val millis = micros.divCeil(MICROS_PER_MILLI)
                    span = when (val tryResult = span.tryMicrosecondsRanged(micros.remCeil(MICROS_PER_MILLI))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val secs = millis.divCeil(MILLIS_PER_SECOND)
                    span = when (val tryResult = span.tryMillisecondsRanged(millis.remCeil(MILLIS_PER_SECOND))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val mins = secs.divCeil(SECONDS_PER_MINUTE)
                    span = when (val tryResult = span.trySecondsRanged(secs.remCeil(SECONDS_PER_MINUTE))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val hours = mins.divCeil(MINUTES_PER_HOUR)
                    span = when (val tryResult = span.tryMinutesRanged(mins.remCeil(MINUTES_PER_HOUR))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val days = hours.divCeil(HOURS_PER_CIVIL_DAY)
                    span = when (val tryResult = span.tryHoursRanged(hours.remCeil(HOURS_PER_CIVIL_DAY))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val weeks = days.divCeil(DAYS_PER_CIVIL_WEEK)
                    span = when (val tryResult = span.tryDaysRanged(days.remCeil(DAYS_PER_CIVIL_WEEK))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    span = when (val tryResult = span.tryWeeksRanged(weeks)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    Result.Ok<Span, Error>(span)
                }
                Unit.Year, Unit.Month, Unit.Day -> {
                    // Unit.Year | Unit.Month | Unit.Week | Unit.Day => (
                    val micros1 = nanos1.divCeil(NANOS_PER_MICRO)
                    span = when (val tryResult = span.tryNanosecondsRanged(nanos1.remCeil(NANOS_PER_MICRO))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val millis1 = micros1.divCeil(MICROS_PER_MILLI)
                    span = when (val tryResult = span.tryMicrosecondsRanged(micros1.remCeil(MICROS_PER_MILLI))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val secs1 = millis1.divCeil(MILLIS_PER_SECOND)
                    span = when (val tryResult = span.tryMillisecondsRanged(millis1.remCeil(MILLIS_PER_SECOND))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val mins1 = secs1.divCeil(SECONDS_PER_MINUTE)
                    span = when (val tryResult = span.trySecondsRanged(secs1.remCeil(SECONDS_PER_MINUTE))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val hours1 = mins1.divCeil(MINUTES_PER_HOUR)
                    span = when (val tryResult = span.tryMinutesRanged(mins1.remCeil(MINUTES_PER_HOUR))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val days1 = hours1.divCeil(HOURS_PER_CIVIL_DAY)
                    span = when (val tryResult = span.tryHoursRanged(hours1.remCeil(HOURS_PER_CIVIL_DAY))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    span = when (val tryResult = span.tryDaysRanged(days1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    Result.Ok<Span, Error>(span)
                }
                Unit.Hour -> {
                    val micros2 = nanos1.divCeil(NANOS_PER_MICRO)
                    span = when (val tryResult = span.tryNanosecondsRanged(nanos1.remCeil(NANOS_PER_MICRO))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val millis2 = micros2.divCeil(MICROS_PER_MILLI)
                    span = when (val tryResult = span.tryMicrosecondsRanged(micros2.remCeil(MICROS_PER_MILLI))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val secs2 = millis2.divCeil(MILLIS_PER_SECOND)
                    span = when (val tryResult = span.tryMillisecondsRanged(millis2.remCeil(MILLIS_PER_SECOND))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val mins2 = secs2.divCeil(SECONDS_PER_MINUTE)
                    span = when (val tryResult = span.trySecondsRanged(secs2.remCeil(SECONDS_PER_MINUTE))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val hours2 = mins2.divCeil(MINUTES_PER_HOUR)
                    span = when (val tryResult = span.tryMinutesRanged(mins2.remCeil(MINUTES_PER_HOUR))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    span = when (val tryResult = span.tryHoursRanged(hours2)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    Result.Ok<Span, Error>(span)
                }
                Unit.Minute -> {
                    val micros3 = nanos1.divCeil(NANOS_PER_MICRO)
                    span = when (val tryResult = span.tryNanosecondsRanged(nanos1.remCeil(NANOS_PER_MICRO))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val millis3 = micros3.divCeil(MICROS_PER_MILLI)
                    span = when (val tryResult = span.tryMicrosecondsRanged(micros3.remCeil(MICROS_PER_MILLI))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val secs3 = millis3.divCeil(MILLIS_PER_SECOND)
                    span = when (val tryResult = span.tryMillisecondsRanged(millis3.remCeil(MILLIS_PER_SECOND))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val mins3 = secs3.divCeil(SECONDS_PER_MINUTE)
                    span = when (val tryResult = span.trySeconds(secs3.remCeil(SECONDS_PER_MINUTE))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    span = when (val tryResult = span.tryMinutesRanged(mins3)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    Result.Ok<Span, Error>(span)
                }
                Unit.Second -> {
                    val micros4 = nanos1.divCeil(NANOS_PER_MICRO)
                    span = when (val tryResult = span.tryNanosecondsRanged(nanos1.remCeil(NANOS_PER_MICRO))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val millis4 = micros4.divCeil(MICROS_PER_MILLI)
                    span = when (val tryResult = span.tryMicrosecondsRanged(micros4.remCeil(MICROS_PER_MILLI))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val secs4 = millis4.divCeil(MILLIS_PER_SECOND)
                    span = when (val tryResult = span.tryMillisecondsRanged(millis4.remCeil(MILLIS_PER_SECOND))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    span = when (val tryResult = span.trySecondsRanged(secs4)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    Result.Ok<Span, Error>(span)
                }
                Unit.Millisecond -> {
                    val micros5 = nanos1.divCeil(NANOS_PER_MICRO)
                    span = when (val tryResult = span.tryNanosecondsRanged(nanos1.remCeil(NANOS_PER_MICRO))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    val millis5 = micros5.divCeil(MICROS_PER_MILLI)
                    span = when (val tryResult = span.tryMicrosecondsRanged(micros5.remCeil(MICROS_PER_MILLI))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    span = when (val tryResult = span.tryMillisecondsRanged(millis5)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    Result.Ok<Span, Error>(span)
                }
                Unit.Microsecond -> {
                    val micros6 = nanos1.divCeil(NANOS_PER_MICRO)
                    span = when (val tryResult = span.tryNanosecondsRanged(nanos1.remCeil(NANOS_PER_MICRO))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    span = when (val tryResult = span.tryMicrosecondsRanged(micros6)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    Result.Ok<Span, Error>(span)
                }
                Unit.Nanosecond -> {
                    span = when (val tryResult = span.tryNanosecondsRanged(nanos1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    Result.Ok<Span, Error>(span)
                }
            }
        }

        public fun default(): Span = Span(sign = Ri8.N(0), units = UnitSet.empty(), years = C(0).rinto(), months = C(0).rinto(), weeks = C(0).rinto(), days = C(0).rinto(), hours = C(0).rinto(), minutes = C(0).rinto(), seconds = C(0).rinto(), milliseconds = C(0).rinto(), microseconds = C(0).rinto(), nanoseconds = C(0).rinto())

        public fun fromStr(string: String): Result<Span, Error> = parseIsoOrFriendly(string.encodeToByteArray().map { it.toUByte() })

        /**
         * Converts a [std.time.Duration] to a `Span`.
         *
         * The span returned from this conversion will only ever have non-zero units
         * of seconds or smaller.
         *
         * # Errors
         *
         * This only fails when the given `Duration` overflows the maximum number of
         * seconds representable by a `Span`.
         *
         * # Example
         *
         * This shows a basic conversion:
         *
         * ```kotlin
         * import jiff.Span
         * import jiff.ToSpan
         * import std.time.Duration
         *
         * val duration = Duration.new(86400, 123456789)
         * val span = Span.tryFrom(duration).getOrElse { return Result.failure(it) }
         * // A duration-to-span conversion always results in a span with
         * // non-zero units no bigger than seconds.
         * check(span.fieldwise() == 86400.seconds().milliseconds(123).microseconds(456).nanoseconds(789))
         * ```
         *
         * # Example: rounding
         *
         * This example shows how to convert a `Duration` to a `Span`, and then round
         * it up to bigger units given a relative date:
         *
         * ```kotlin
         * import jiff.Span
         * import jiff.SpanRound
         * import jiff.ToSpan
         * import jiff.Unit
         * import jiff.civil.date
         * import std.time.Duration
         *
         * val duration = Duration.new(450 * 86401, 0)
         * val span = Span.tryFrom(duration).getOrElse { return Result.failure(it) }
         * // We get back a simple span of just seconds:
         * check(span.fieldwise() == Span.new().seconds(450 * 86401))
         * // But we can balance it up to bigger units:
         * val options = SpanRound.new().largest(Unit.Year).relative(date(2024, 1, 1))
         * check(span.round(options).getOrElse { return Result.failure(it) } == 1.year().months(2).days(25).minutes(7).seconds(30).fieldwise())
         * ```
         */
        public fun tryFrom(d: UnsignedDuration): Result<Span, Error> {
            val seconds =
                when (val tryResult = Long.tryFrom(d.asSecs()).mapErr({
                    err("seconds from {d:?} overflows a 64-bit signed integer")
                })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
            val nanoseconds = Long.from(d.subsecNanos())
            val milliseconds = nanoseconds / NANOS_PER_MILLI.value()
            val microseconds = (nanoseconds % NANOS_PER_MILLI.value()) / NANOS_PER_MICRO.value()
            val nanoseconds1 = nanoseconds % NANOS_PER_MICRO.value()
            val span =
                when (val tryResult = Span.new().trySeconds(seconds).withContext({
                    err("duration {d:?} overflows limits of a Jiff `Span`")
                })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
            // These are all OK because `Duration.subsecNanos` is guaranteed to
            // return less than 1_000_000_000 nanoseconds. And splitting that up
            // into millis, micros and nano components is guaranteed to fit into
            // the limits of a `Span`.
            return Result.Ok<Span, Error>(span.milliseconds(milliseconds).microseconds(microseconds).nanoseconds(nanoseconds1))
        }

        /**
         * Converts a [SignedDuration] to a `Span`.
         *
         * The span returned from this conversion will only ever have non-zero units
         * of seconds or smaller.
         *
         * # Errors
         *
         * This only fails when the given `SignedDuration` overflows the maximum
         * number of seconds representable by a `Span`.
         *
         * # Example
         *
         * This shows a basic conversion:
         *
         * ```kotlin
         * import jiff.SignedDuration
         * import jiff.Span
         * import jiff.ToSpan
         *
         * val duration = SignedDuration.new(86400, 123456789)
         * val span = Span.tryFrom(duration).getOrElse { return Result.failure(it) }
         * // A duration-to-span conversion always results in a span with
         * // non-zero units no bigger than seconds.
         * check(span.fieldwise() == 86400.seconds().milliseconds(123).microseconds(456).nanoseconds(789))
         * ```
         *
         * # Example: rounding
         *
         * This example shows how to convert a `SignedDuration` to a `Span`, and then
         * round it up to bigger units given a relative date:
         *
         * ```kotlin
         * import jiff.SignedDuration
         * import jiff.Span
         * import jiff.SpanRound
         * import jiff.ToSpan
         * import jiff.Unit
         * import jiff.civil.date
         *
         * val duration = SignedDuration.new(450 * 86401, 0)
         * val span = Span.tryFrom(duration).getOrElse { return Result.failure(it) }
         * // We get back a simple span of just seconds:
         * check(span.fieldwise() == Span.new().seconds(450 * 86401))
         * // But we can balance it up to bigger units:
         * val options = SpanRound.new().largest(Unit.Year).relative(date(2024, 1, 1))
         * check(span.round(options).getOrElse { return Result.failure(it) } == 1.year().months(2).days(25).minutes(7).seconds(30).fieldwise())
         * ```
         */
        public fun tryFrom(d: SignedDuration): Result<Span, Error> {
            val seconds = d.asSecs()
            val nanoseconds = Long.from(d.subsecNanos())
            val milliseconds = nanoseconds / NANOS_PER_MILLI.value()
            val microseconds = (nanoseconds % NANOS_PER_MILLI.value()) / NANOS_PER_MICRO.value()
            val nanoseconds1 = nanoseconds % NANOS_PER_MICRO.value()
            val span =
                when (val tryResult = Span.new().trySeconds(seconds).withContext({
                    err("signed duration {d:?} overflows limits of a Jiff `Span`")
                })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
            // These are all OK because `| SignedDuration.subsecNanos |` is
            // guaranteed to return less than 1_000_000_000 nanoseconds. And
            // splitting that up into millis, micros and nano components is
            // guaranteed to fit into the limits of a `Span`.
            return Result.Ok<Span, Error>(span.milliseconds(milliseconds).microseconds(microseconds).nanoseconds(nanoseconds1))
        }

        public fun <D : Deserializer> deserialize(deserializer: D): Result<Span, Error> {
            open class SpanVisitor : de.Visitor {
                public open fun expecting(f: StringBuilder) {
                    f.append("a span duration string")
                }

                public open fun <E : de.Error> visitBytes(value: List<UByte>): Result<Span, E> = parseIsoOrFriendly(value).mapErr(de.Error::custom)

                public open fun <E : de.Error> visitStr(value: String): Result<Span, E> = this.visitBytes(value.encodeToByteArray().map { it.toUByte() })
            }
            return deserializer.deserializeStr(SpanVisitor())
        }

        public fun from(span: SpanFieldwise): Span = span.value
    }
}

/**
 * This multiplies each unit in a span by an integer.
 *
 * This panics on overflow. For checked arithmetic, use [Span.checkedMul].
 */
public fun Long.mul(rhs: Span): Span = (rhs.checkedMul(this) ?: error("multiplying `Span` by a scalar overflowed"))

/**
 * Converts a `Span` to a [std.time.Duration].
 *
 * Note that this assumes that days are always 24 hours long.
 *
 * # Errors
 *
 * This can fail for only two reasons:
 *
 * * The span is negative. This is an error because a `std.time.Duration` is
 *   unsigned.)
 * * The span has any non-zero units greater than hours. This is an error
 *   because it's impossible to determine the length of, e.g., a month without
 *   a reference date.
 *
 * This can never result in overflow because a `Duration` can represent a
 * bigger span of time than `Span` when limited to units of hours or lower.
 *
 * If you need to convert a `Span` to a `Duration` that has non-zero
 * units bigger than hours, then please use [Span.toDuration] with a
 * corresponding relative date.
 *
 * # Example: maximal span
 *
 * This example shows the maximum possible span using units of hours or
 * smaller, and the corresponding `Duration` value:
 *
 * ```kotlin
 * import jiff.Span
 * import std.time.Duration
 *
 * val sp = Span.new().hours(175307616).minutes(10518456960L).seconds(631107417600L).milliseconds(631107417600000L).microseconds(631107417600000000L).nanoseconds(9223372036854775807L)
 * val duration = Duration.tryFrom(sp).getOrElse { return Result.failure(it) }
 * check(duration == Duration.new(3164760460036, 854775807))
 * ```
 *
 * # Example: converting a negative span
 *
 * Since a `Span` is signed and a `Duration` is unsigned, converting
 * a negative `Span` to `Duration` will always fail. One can use
 * [Span.signum] to get the sign of the span and [Span.abs] to make the
 * span positive before converting it to a `Duration`:
 *
 * ```kotlin
 * import jiff.Span
 * import jiff.ToSpan
 * import std.time.Duration
 *
 * val span = -86400.seconds().nanoseconds(1)
 * val (sign, duration) = Pair(span.signum(), Duration.tryFrom(span.abs()).getOrElse { return Result.failure(it) })
 * check(Pair(sign, duration) == Pair(-1, Duration.new(86400, 1)))
 * ```
 */
public fun tryFromUnsignedDuration(sp: Span): Result<UnsignedDuration, Error> {
    // This isn't needed, but improves error messages.
    if (sp.isNegative()) {
        return Result.Err<UnsignedDuration, Error>(err("cannot convert negative span {sp:?} to unsigned std::time::Duration"))
    }
    return SignedDuration.tryFrom(sp).andThen(UnsignedDuration::tryFrom)
}

/**
 * Converts a `Span` to a [SignedDuration].
 *
 * Note that this assumes that days are always 24 hours long.
 *
 * # Errors
 *
 * This can fail for only when the span has any non-zero units greater than
 * hours. This is an error because it's impossible to determine the length of,
 * e.g., a month without a reference date.
 *
 * This can never result in overflow because a `SignedDuration` can represent
 * a bigger span of time than `Span` when limited to units of hours or lower.
 *
 * If you need to convert a `Span` to a `SignedDuration` that has non-zero
 * units bigger than hours, then please use [Span.toDuration] with a
 * corresponding relative date.
 *
 * # Example: maximal span
 *
 * This example shows the maximum possible span using units of hours or
 * smaller, and the corresponding `SignedDuration` value:
 *
 * ```kotlin
 * import jiff.SignedDuration
 * import jiff.Span
 *
 * val sp = Span.new().hours(175307616).minutes(10518456960L).seconds(631107417600L).milliseconds(631107417600000L).microseconds(631107417600000000L).nanoseconds(9223372036854775807L)
 * val duration = SignedDuration.tryFrom(sp).getOrElse { return Result.failure(it) }
 * check(duration == SignedDuration.new(3164760460036, 854775807))
 * ```
 */
public fun tryFromSignedDuration(sp: Span): Result<SignedDuration, Error> {
    when (val tryResult = requiresRelativeDateErr(sp.largestUnit()).context("failed to convert span to duration without relative datetime (must use `Span::to_duration` instead)")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<SignedDuration, Error>(tryResult.errValue()) }
    return Result.Ok<SignedDuration, Error>(sp.toDurationInvariant())
}

/**
 * A wrapper for [Span] that implements the `Hash`, `Eq` and `PartialEq`
 * traits.
 *
 * A `SpanFieldwise` is meant to make it easy to compare two spans in a "dumb"
 * way based purely on its unit values, while still providing a speed bump
 * to avoid accidentally doing this comparison on `Span` directly. This is
 * distinct from something like [Span.compare] that performs a comparison
 * on the actual elapsed time of two spans.
 *
 * It is generally discouraged to use `SpanFieldwise` since spans that
 * represent an equivalent elapsed amount of time may compare unequal.
 * However, in some cases, it is useful to be able to assert precise field
 * values. For example, Jiff itself makes heavy use of fieldwise comparisons
 * for tests.
 *
 * # Construction
 *
 * While callers may use `SpanFieldwise(span)` (where `span` has type [Span])
 * to construct a value of this type, callers may find [Span.fieldwise]
 * more convenient. Namely, `Span.fieldwise` may avoid the need to explicitly
 * import `SpanFieldwise`.
 *
 * # Trait implementations
 *
 * In addition to implementing the `Hash`, `Eq` and `PartialEq` traits, this
 * type also provides `PartialEq` impls for comparing a `Span` with a
 * `SpanFieldwise`. This simplifies comparisons somewhat while still requiring
 * that at least one of the values has an explicit fieldwise comparison type.
 *
 * # Safety
 *
 * This type is guaranteed to have the same layout in memory as [Span].
 *
 * # Example: the difference between `SpanFieldwise` and [Span.compare]
 *
 * In short, `SpanFieldwise` considers `2 hours` and `120 minutes` to be
 * distinct values, but `Span.compare` considers them to be equivalent:
 *
 * ```kotlin
 * import jiff.ToSpan
 * import std.cmp.Ordering
 *
 * check(120.minutes().fieldwise() != 2.hours().fieldwise())
 * check(120.minutes().compare(2.hours()).getOrElse { return Result.failure(it) } == Ordering.Equal)
 * // These comparisons are allowed between a `Span` and a `SpanFieldwise`.
 * // Namely, as long as one value is "fieldwise," then the comparison is OK.
 * check(120.minutes().fieldwise() != 2.hours())
 * check(120.minutes() != 2.hours().fieldwise())
 * ```
 */
public open class SpanFieldwise(
    public var value: Span,
) : Neg<SpanFieldwise> {
    public var field0: Span
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): SpanFieldwise = SpanFieldwise(value)

    // Exists so that things like `- 1.day().fieldwise()` works as expected.
    public override fun neg(): SpanFieldwise = SpanFieldwise(this.value.negate())

    public open fun eq(rhs: SpanFieldwise): Boolean = this.value.sign == rhs.value.sign && this.value.years == rhs.value.years && this.value.months == rhs.value.months && this.value.weeks == rhs.value.weeks && this.value.days == rhs.value.days && this.value.hours == rhs.value.hours && this.value.minutes == rhs.value.minutes && this.value.seconds == rhs.value.seconds && this.value.milliseconds == rhs.value.milliseconds && this.value.microseconds == rhs.value.microseconds && this.value.nanoseconds == rhs.value.nanoseconds

    public open fun eq(rhs: Span): Boolean = this == rhs.fieldwise()

    public override fun hashCode(): Int {
        var state = 0
        state = 31 * state + (this.value.sign).hashCode()
        state = 31 * state + (this.value.years).hashCode()
        state = 31 * state + (this.value.months).hashCode()
        state = 31 * state + (this.value.weeks).hashCode()
        state = 31 * state + (this.value.days).hashCode()
        state = 31 * state + (this.value.hours).hashCode()
        state = 31 * state + (this.value.minutes).hashCode()
        state = 31 * state + (this.value.seconds).hashCode()
        state = 31 * state + (this.value.milliseconds).hashCode()
        state = 31 * state + (this.value.microseconds).hashCode()
        state = 31 * state + (this.value.nanoseconds).hashCode()
        return state
    }

    public companion object {
        public fun from(span: Span): SpanFieldwise = SpanFieldwise(span)
    }
}

/**
 * A trait for enabling concise literals for creating [Span] values.
 *
 * In short, this trait lets you write something like `5.seconds()` or
 * `1.day()` to create a [Span]. Once a `Span` has been created, you can
 * use its mutator methods to add more fields. For example,
 * `1.day().hours(10)` is equivalent to `Span.new().days(1).hours(10)`.
 *
 * This trait is implemented for the following integer types: `Byte`, `Short`,
 * `Int` and `Long`.
 *
 * Note that this trait is provided as a convenience and should generally
 * only be used for literals in your source code. You should not use this
 * trait on numbers provided by end users. Namely, if the number provided
 * is not within Jiff's span limits, then these trait methods will panic.
 * Instead, use fallible mutator constructors like [Span.tryDays]
 * or [Span.trySeconds].
 *
 * # Example
 *
 * ```kotlin
 * import jiff.ToSpan
 *
 * check(5.days().toString() == "P5D")
 * check(5.days().hours(10).toString() == "P5DT10H")
 * // Negation works and it doesn't matter where the sign goes. It can be
 * // applied to the span itself or to the integer.
 * check((-5.days()).toString() == "-P5D")
 * check((-5).days().toString() == "-P5D")
 * ```
 *
 * # Example: alternative via span parsing
 *
 * Another way of tersely building a `Span` value is by parsing a ISO 8601
 * duration string:
 *
 * ```kotlin
 * import jiff.Span
 *
 * val span = "P5y2m15dT23h30m10s".parse<Span>().getOrElse { return Result.failure(it) }
 * check(span.fieldwise() == Span.new().years(5).months(2).days(15).hours(23).minutes(30).seconds(10))
 * ```
 */
public interface ToSpan {
    /**
     * Create a new span from this integer in units of years.
     *
     * # Panics
     *
     * When `Span.new().years(self)` would panic.
     */
    public fun years(): Span

    /**
     * Create a new span from this integer in units of months.
     *
     * # Panics
     *
     * When `Span.new().months(self)` would panic.
     */
    public fun months(): Span

    /**
     * Create a new span from this integer in units of weeks.
     *
     * # Panics
     *
     * When `Span.new().weeks(self)` would panic.
     */
    public fun weeks(): Span

    /**
     * Create a new span from this integer in units of days.
     *
     * # Panics
     *
     * When `Span.new().days(self)` would panic.
     */
    public fun days(): Span

    /**
     * Create a new span from this integer in units of hours.
     *
     * # Panics
     *
     * When `Span.new().hours(self)` would panic.
     */
    public fun hours(): Span

    /**
     * Create a new span from this integer in units of minutes.
     *
     * # Panics
     *
     * When `Span.new().minutes(self)` would panic.
     */
    public fun minutes(): Span

    /**
     * Create a new span from this integer in units of seconds.
     *
     * # Panics
     *
     * When `Span.new().seconds(self)` would panic.
     */
    public fun seconds(): Span

    /**
     * Create a new span from this integer in units of milliseconds.
     *
     * # Panics
     *
     * When `Span.new().milliseconds(self)` would panic.
     */
    public fun milliseconds(): Span

    /**
     * Create a new span from this integer in units of microseconds.
     *
     * # Panics
     *
     * When `Span.new().microseconds(self)` would panic.
     */
    public fun microseconds(): Span

    /**
     * Create a new span from this integer in units of nanoseconds.
     *
     * # Panics
     *
     * When `Span.new().nanoseconds(self)` would panic.
     */
    public fun nanoseconds(): Span

    /**
     * Equivalent to `years()`, but reads better for singular units.
     */
    public fun year(): Span = this.years()

    /**
     * Equivalent to `months()`, but reads better for singular units.
     */
    public fun month(): Span = this.months()

    /**
     * Equivalent to `weeks()`, but reads better for singular units.
     */
    public fun week(): Span = this.weeks()

    /**
     * Equivalent to `days()`, but reads better for singular units.
     */
    public fun day(): Span = this.days()

    /**
     * Equivalent to `hours()`, but reads better for singular units.
     */
    public fun hour(): Span = this.hours()

    /**
     * Equivalent to `minutes()`, but reads better for singular units.
     */
    public fun minute(): Span = this.minutes()

    /**
     * Equivalent to `seconds()`, but reads better for singular units.
     */
    public fun second(): Span = this.seconds()

    /**
     * Equivalent to `milliseconds()`, but reads better for singular units.
     */
    public fun millisecond(): Span = this.milliseconds()

    /**
     * Equivalent to `microseconds()`, but reads better for singular units.
     */
    public fun microsecond(): Span = this.microseconds()

    /**
     * Equivalent to `nanoseconds()`, but reads better for singular units.
     */
    public fun nanosecond(): Span = this.nanoseconds()
}

public fun Byte.years(): Span = Span.new().years(this)

public fun Byte.months(): Span = Span.new().months(this)

public fun Byte.weeks(): Span = Span.new().weeks(this)

public fun Byte.days(): Span = Span.new().days(this)

public fun Byte.hours(): Span = Span.new().hours(this)

public fun Byte.minutes(): Span = Span.new().minutes(this)

public fun Byte.seconds(): Span = Span.new().seconds(this)

public fun Byte.milliseconds(): Span = Span.new().milliseconds(this)

public fun Byte.microseconds(): Span = Span.new().microseconds(this)

public fun Byte.nanoseconds(): Span = Span.new().nanoseconds(this)

public fun Short.years(): Span = Span.new().years(this)

public fun Short.months(): Span = Span.new().months(this)

public fun Short.weeks(): Span = Span.new().weeks(this)

public fun Short.days(): Span = Span.new().days(this)

public fun Short.hours(): Span = Span.new().hours(this)

public fun Short.minutes(): Span = Span.new().minutes(this)

public fun Short.seconds(): Span = Span.new().seconds(this)

public fun Short.milliseconds(): Span = Span.new().milliseconds(this)

public fun Short.microseconds(): Span = Span.new().microseconds(this)

public fun Short.nanoseconds(): Span = Span.new().nanoseconds(this)

public fun Int.years(): Span = Span.new().years(this)

public fun Int.months(): Span = Span.new().months(this)

public fun Int.weeks(): Span = Span.new().weeks(this)

public fun Int.days(): Span = Span.new().days(this)

public fun Int.hours(): Span = Span.new().hours(this)

public fun Int.minutes(): Span = Span.new().minutes(this)

public fun Int.seconds(): Span = Span.new().seconds(this)

public fun Int.milliseconds(): Span = Span.new().milliseconds(this)

public fun Int.microseconds(): Span = Span.new().microseconds(this)

public fun Int.nanoseconds(): Span = Span.new().nanoseconds(this)

public fun Long.years(): Span = Span.new().years(this)

public fun Long.months(): Span = Span.new().months(this)

public fun Long.weeks(): Span = Span.new().weeks(this)

public fun Long.days(): Span = Span.new().days(this)

public fun Long.hours(): Span = Span.new().hours(this)

public fun Long.minutes(): Span = Span.new().minutes(this)

public fun Long.seconds(): Span = Span.new().seconds(this)

public fun Long.milliseconds(): Span = Span.new().milliseconds(this)

public fun Long.microseconds(): Span = Span.new().microseconds(this)

public fun Long.nanoseconds(): Span = Span.new().nanoseconds(this)

/**
 * A way to refer to a single calendar or clock unit.
 *
 * This type is principally used in APIs involving a [Span], which is a
 * duration of time. For example, routines like [Zoned.until] permit
 * specifying the largest unit of the span returned:
 *
 * ```kotlin
 * import jiff.Unit
 * import jiff.Zoned
 *
 * val zdt1: Zoned = "2024-07-06 17:40-04[America/NewYork]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
 * val zdt2: Zoned = "2024-11-05 08:00-05[America/NewYork]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
 * val span = zdt1.until(Pair(Unit.Year, zdt2)).getOrElse { return Result.failure(it) }
 * check("$span" == "3mo 29d 14h 20m")
 * ```
 *
 * But a `Unit` is also used in APIs for rounding datetimes themselves:
 *
 * ```kotlin
 * import jiff.Unit
 * import jiff.Zoned
 *
 * val zdt: Zoned = "2024-07-06 17:44:22.158-04[America/NewYork]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
 * val nearestMinute = zdt.round(Unit.Minute).getOrElse { return Result.failure(it) }
 * check(nearestMinute.toString() == "2024-07-06T17:44:00-04:00[America/NewYork]")
 * ```
 *
 * # Example: ordering
 *
 * This example demonstrates that `Unit` has an ordering defined such that
 * bigger units compare greater than smaller units.
 *
 * ```kotlin
 * import jiff.Unit
 *
 * check(Unit.Year > Unit.Nanosecond)
 * check(Unit.Day > Unit.Hour)
 * check(Unit.Hour > Unit.Minute)
 * check(Unit.Hour > Unit.Minute)
 * check(Unit.Hour == Unit.Hour)
 * ```
 */
public sealed class Unit(
    public val value: Int,
) {
    /**
     * A Gregorian calendar year. It usually has 365 days for non-leap years,
     * and 366 days for leap years.
     */
    public data object Year : Unit(9)
    /**
     * A Gregorian calendar month. It usually has one of 28, 29, 30 or 31
     * days.
     */
    public data object Month : Unit(8)
    /**
     * A week is 7 days that either begins on Sunday or Monday.
     */
    public data object Week : Unit(7)
    /**
     * A day is usually 24 hours, but some days may have different lengths
     * due to time zone transitions.
     */
    public data object Day : Unit(6)
    /**
     * An hour is always 60 minutes.
     */
    public data object Hour : Unit(5)
    /**
     * A minute is always 60 seconds. (Jiff behaves as if leap seconds do not
     * exist.)
     */
    public data object Minute : Unit(4)
    /**
     * A second is always 1,000 milliseconds.
     */
    public data object Second : Unit(3)
    /**
     * A millisecond is always 1,000 microseconds.
     */
    public data object Millisecond : Unit(2)
    /**
     * A microsecond is always 1,000 nanoseconds.
     */
    public data object Microsecond : Unit(1)
    /**
     * A nanosecond is the smallest granularity of time supported by Jiff.
     */
    public data object Nanosecond : Unit(0)

    public fun rustEquals(other: Unit): Boolean = this == other

    public fun toByte(): Byte = value.toByte()

    public fun toUByte(): UByte = value.toUByte()

    public fun toShort(): Short = value.toShort()

    public fun toUShort(): UShort = value.toUShort()

    public fun toInt(): Int = value

    public fun toUInt(): UInt = value.toUInt()

    public fun toLong(): Long = value.toLong()

    public fun toULong(): ULong = value.toULong()

    /**
     * Returns the next biggest unit, if one exists.
     */
    public open fun next(): Unit? =
        when (this) {
            Unit.Year -> null
            Unit.Month -> Unit.Year
            Unit.Week -> Unit.Month
            Unit.Day -> Unit.Week
            Unit.Hour -> Unit.Day
            Unit.Minute -> Unit.Hour
            Unit.Second -> Unit.Minute
            Unit.Millisecond -> Unit.Second
            Unit.Microsecond -> Unit.Millisecond
            Unit.Nanosecond -> Unit.Microsecond
        }

    /**
     * Returns the number of nanoseconds in this unit as a 128-bit integer.
     *
     * # Panics
     *
     * When this unit is always variable. That is, years or months.
     */
    public open fun nanoseconds(): NoUnits128 =
        when (this) {
            Unit.Nanosecond -> Constant(1)
            Unit.Microsecond -> NANOS_PER_MICRO
            Unit.Millisecond -> NANOS_PER_MILLI
            Unit.Second -> NANOS_PER_SECOND
            Unit.Minute -> NANOS_PER_MINUTE
            Unit.Hour -> NANOS_PER_HOUR
            Unit.Day -> NANOS_PER_CIVIL_DAY
            Unit.Week -> NANOS_PER_CIVIL_WEEK
            else -> {
                val unit = this
                error("$unit has no definitive time interval")
            }
        }.rinto()

    /**
     * Returns true when this unit is definitively variable.
     *
     * In effect, this is any unit bigger than `day`, because any such unit
     * can vary in time depending on its reference point. A `day` can as well,
     * but we sorta special case `day` to mean '24 hours' for cases where
     * the user is dealing with civil time.
     */
    public open fun isVariable(): Boolean =
        when (this) {
            Unit.Year, Unit.Month, Unit.Week, Unit.Day -> true
            else -> false
        }

    /**
     * A human readable singular description of this unit of time.
     */
    public open fun singular(): String =
        when (this) {
            Unit.Year -> "year"
            Unit.Month -> "month"
            Unit.Week -> "week"
            Unit.Day -> "day"
            Unit.Hour -> "hour"
            Unit.Minute -> "minute"
            Unit.Second -> "second"
            Unit.Millisecond -> "millisecond"
            Unit.Microsecond -> "microsecond"
            Unit.Nanosecond -> "nanosecond"
        }

    /**
     * A human readable plural description of this unit of time.
     */
    public open fun plural(): String =
        when (this) {
            Unit.Year -> "years"
            Unit.Month -> "months"
            Unit.Week -> "weeks"
            Unit.Day -> "days"
            Unit.Hour -> "hours"
            Unit.Minute -> "minutes"
            Unit.Second -> "seconds"
            Unit.Millisecond -> "milliseconds"
            Unit.Microsecond -> "microseconds"
            Unit.Nanosecond -> "nanoseconds"
        }

    /**
     * A very succinct label corresponding to this unit.
     */
    public open fun compact(): String =
        when (this) {
            Unit.Year -> "y"
            Unit.Month -> "mo"
            Unit.Week -> "w"
            Unit.Day -> "d"
            Unit.Hour -> "h"
            Unit.Minute -> "m"
            Unit.Second -> "s"
            Unit.Millisecond -> "ms"
            Unit.Microsecond -> "µs"
            Unit.Nanosecond -> "ns"
        }

    public companion object {
        /**
         * The inverse of `unit as Int`.
         */
        public fun fromUsize(n: Int): Unit? =
            when (n) {
                0 -> Unit.Nanosecond
                1 -> Unit.Microsecond
                2 -> Unit.Millisecond
                3 -> Unit.Second
                4 -> Unit.Minute
                5 -> Unit.Hour
                6 -> Unit.Day
                7 -> Unit.Week
                8 -> Unit.Month
                9 -> Unit.Year
                else -> null
            }
    }
}

/**
 * Options for [Span.checkedAdd] and [Span.checkedSub].
 *
 * This type provides a way to ergonomically add two spans with an optional
 * relative datetime. Namely, a relative datetime is only needed when at least
 * one of the two spans being added (or subtracted) has a non-zero calendar
 * unit (years, months, weeks or days). Otherwise, an error will be returned.
 *
 * Callers may use [SpanArithmetic.daysAre24Hours] to opt into 24-hour
 * invariant days (and 7-day weeks) without providing a relative datetime.
 *
 * The main way to construct values of this type is with its `From` trait
 * implementations:
 *
 * * `From<Span> for SpanArithmetic` adds (or subtracts) the given span to the
 * receiver in [Span.checkedAdd] (or [Span.checkedSub]).
 * * `From<(Span, civil.Date)> for SpanArithmetic` adds (or subtracts)
 * the given span to the receiver in [Span.checkedAdd] (or
 * [Span.checkedSub]), relative to the given date. There are also `From`
 * implementations for `civil.DateTime`, `Zoned` and [SpanRelativeTo].
 *
 * # Example
 *
 * ```kotlin
 * import jiff.ToSpan
 *
 * check(1.hour().checkedAdd(30.minutes()).getOrElse { return Result.failure(it) } == 1.hour().minutes(30).fieldwise())
 * ```
 */
public open class SpanArithmetic(
    public var duration: Duration,
    public var relative: SpanRelativeTo?,
) {
    public open fun clone(): SpanArithmetic = SpanArithmetic(duration, relative)

    /**
     * This is a convenience function for setting the relative option on
     * this configuration to [SpanRelativeTo.daysAre24Hours].
     *
     * # Example
     *
     * When doing arithmetic on spans involving days, either a relative
     * datetime must be provided, or a special assertion opting into 24-hour
     * days is required. Otherwise, you get an error.
     *
     * ```kotlin
     * import jiff.SpanArithmetic
     * import jiff.ToSpan
     *
     * val span1 = 2.days().hours(12)
     * val span2 = 12.hours()
     * // No relative date provided, which results in an error.
     * check(span1.checkedAdd(span2).unwrapErr().toString() == "using unit `day` in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo.daysAre24Hours()` is used to indicate invariant 24-hour days, but neither were provided")
     * val sum = span1.checkedAdd(SpanArithmetic.from(span2).daysAre24Hours()).getOrElse { return Result.failure(it) }
     * check(sum == 3.days().fieldwise())
     * ```
     */
    public open fun daysAre24Hours(): SpanArithmetic = this.relative(SpanRelativeTo.daysAre24Hours())

    public open fun relative(relative: SpanRelativeTo): SpanArithmetic = this.copy(relative = relative)

    public open fun checkedAdd(span1: Span): Result<Span, Error> {
        return when (val matchVal = when (val tryResult = this.duration.toSigned()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }) {
            is SDuration.Span -> {
                val (span2) = matchVal
                span1.checkedAddSpan(this.relative, span2)
            }
            is SDuration.Absolute -> {
                val (dur2) = matchVal
                span1.checkedAddDuration(this.relative, dur2)
            }
        }
    }

    public companion object {
        public fun from(span: Span): SpanArithmetic {
            val duration = Duration.from(span)
            return SpanArithmetic(duration = duration, relative = null)
        }

        public fun fromSpan(span: Span): SpanArithmetic {
            val duration = Duration.from(span)
            return SpanArithmetic(duration = duration, relative = null)
        }

        public fun from(tupleArg0: Pair<Span, Date>): SpanArithmetic {
            val (span, date) = tupleArg0
            return SpanArithmetic.from(span).relative(date)
        }

        public fun fromSpanDateTime(tupleArg0: Pair<Span, DateTime>): SpanArithmetic {
            val (span, datetime) = tupleArg0
            return SpanArithmetic.from(span).relative(datetime)
        }

        public fun fromSpanZoned(tupleArg0: Pair<Span, Zoned>): SpanArithmetic {
            val (span, zoned) = tupleArg0
            return SpanArithmetic.from(span).relative(zoned)
        }

        public fun fromSpanSpanRelativeTo(tupleArg0: Pair<Span, SpanRelativeTo>): SpanArithmetic {
            val (span, relative) = tupleArg0
            return SpanArithmetic.from(span).relative(relative)
        }

        public fun fromSpanDate(tupleArg0: Pair<Span, Date>): SpanArithmetic {
            val (span, date) = tupleArg0
            return SpanArithmetic.from(span).relative(date)
        }

        public fun fromSpanDateTimeSpanDateTime(tupleArg0: Pair<Span, DateTime>): SpanArithmetic {
            val (span, datetime) = tupleArg0
            return SpanArithmetic.from(span).relative(datetime)
        }

        public fun fromSpanZonedSpanZoned(tupleArg0: Pair<Span, Zoned>): SpanArithmetic {
            val (span, zoned) = tupleArg0
            return SpanArithmetic.from(span).relative(zoned)
        }

        public fun fromSpanSpanRelativeToSpanSpanRelativeTo(tupleArg0: Pair<Span, SpanRelativeTo>): SpanArithmetic {
            val (span, relative) = tupleArg0
            return SpanArithmetic.from(span).relative(relative)
        }

        public fun from(duration: SignedDuration): SpanArithmetic {
            val duration1 = Duration.from(duration)
            return SpanArithmetic(duration = duration1, relative = null)
        }

        public fun fromSignedDurationDate(tupleArg0: Pair<SignedDuration, Date>): SpanArithmetic {
            val (duration, date) = tupleArg0
            return SpanArithmetic.from(duration).relative(date)
        }

        public fun fromSignedDurationDateTime(tupleArg0: Pair<SignedDuration, DateTime>): SpanArithmetic {
            val (duration, datetime) = tupleArg0
            return SpanArithmetic.from(duration).relative(datetime)
        }

        public fun fromSignedDurationZoned(tupleArg0: Pair<SignedDuration, Zoned>): SpanArithmetic {
            val (duration, zoned) = tupleArg0
            return SpanArithmetic.from(duration).relative(zoned)
        }

        public fun from(duration: UnsignedDuration): SpanArithmetic {
            val duration1 = Duration.from(duration)
            return SpanArithmetic(duration = duration1, relative = null)
        }

        public fun fromUnsignedDurationDate(tupleArg0: Pair<UnsignedDuration, Date>): SpanArithmetic {
            val (duration, date) = tupleArg0
            return SpanArithmetic.from(duration).relative(date)
        }

        public fun fromUnsignedDurationDateTime(tupleArg0: Pair<UnsignedDuration, DateTime>): SpanArithmetic {
            val (duration, datetime) = tupleArg0
            return SpanArithmetic.from(duration).relative(datetime)
        }

        public fun fromUnsignedDurationZoned(tupleArg0: Pair<UnsignedDuration, Zoned>): SpanArithmetic {
            val (duration, zoned) = tupleArg0
            return SpanArithmetic.from(duration).relative(zoned)
        }
    }
}

/**
 * Options for [Span.compare].
 *
 * This type provides a way to ergonomically compare two spans with an
 * optional relative datetime. Namely, a relative datetime is only needed when
 * at least one of the two spans being compared has a non-zero calendar unit
 * (years, months, weeks or days). Otherwise, an error will be returned.
 *
 * Callers may use [SpanCompare.daysAre24Hours] to opt into 24-hour
 * invariant days (and 7-day weeks) without providing a relative datetime.
 *
 * The main way to construct values of this type is with its `From` trait
 * implementations:
 *
 * * `From<Span> for SpanCompare` compares the given span to the receiver
 * in [Span.compare].
 * * `From<(Span, civil.Date)> for SpanCompare` compares the given span
 * to the receiver in [Span.compare], relative to the given date. There
 * are also `From` implementations for `civil.DateTime`, `Zoned` and
 * [SpanRelativeTo].
 *
 * # Example
 *
 * ```kotlin
 * import jiff.ToSpan
 *
 * val span1 = 3.hours()
 * val span2 = 180.minutes()
 * check(span1.compare(span2).getOrElse { return Result.failure(it) } == Ordering.Equal)
 * ```
 */
public open class SpanCompare(
    public var span: Span,
    public var relative: SpanRelativeTo?,
) {
    public open fun clone(): SpanCompare = SpanCompare(span, relative)

    /**
     * This is a convenience function for setting the relative option on
     * this configuration to [SpanRelativeTo.daysAre24Hours].
     *
     * # Example
     *
     * When comparing spans involving days, either a relative datetime must be
     * provided, or a special assertion opting into 24-hour days is
     * required. Otherwise, you get an error.
     *
     * ```kotlin
     * import jiff.SpanCompare
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span1 = 2.days().hours(12)
     * val span2 = 60.hours()
     * // No relative date provided, which results in an error.
     * check(span1.compare(span2).unwrapErr().toString() == "using unit `day` in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo.daysAre24Hours()` is used to indicate invariant 24-hour days, but neither were provided")
     * val ordering = span1.compare(SpanCompare.from(span2).daysAre24Hours()).getOrElse { return Result.failure(it) }
     * check(ordering == Ordering.Equal)
     * ```
     */
    public open fun daysAre24Hours(): SpanCompare = this.relative(SpanRelativeTo.daysAre24Hours())

    public open fun relative(relative: SpanRelativeTo): SpanCompare = this.copy(relative = relative)

    public open fun compare(span: Span): Result<Ordering, Error> {
        val (span1, span2) = Pair(span, this.span)
        val unit = span1.largestUnit().max(span2.largestUnit())
        val start =
            when (val matchVal = this.relative) {
                null -> {
                    when (val tryResult = requiresRelativeDateErr(unit)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Ordering, Error>(tryResult.errValue()) }
                    val nanos1 = span1.toInvariantNanoseconds()
                    val nanos2 = span2.toInvariantNanoseconds()
                    return Result.Ok<Ordering, Error>(nanos1.cmp(nanos2))
                }
                else -> {
                    val r = matchVal
                    when (val matchVal1 = when (val tryResult = r.toRelative(unit)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Ordering, Error>(tryResult.errValue()) }) {
                        null -> {
                            val nanos11 = span1.toInvariantNanoseconds()
                            val nanos21 = span2.toInvariantNanoseconds()
                            return Result.Ok<Ordering, Error>(nanos11.cmp(nanos21))
                        }
                        else -> {
                            val r1 = matchVal1
                            r1
                        }
                    }
                }
            }
        val end1 = when (val tryResult = start.checkedAdd(span1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Ordering, Error>(tryResult.errValue()) }.toNanosecond()
        val end2 = when (val tryResult = start.checkedAdd(span2)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Ordering, Error>(tryResult.errValue()) }.toNanosecond()
        return Result.Ok<Ordering, Error>(end1.cmp(end2))
    }

    public companion object {
        public fun new(span: Span): SpanCompare = SpanCompare(span = span, relative = null)

        public fun from(span: Span): SpanCompare = SpanCompare.new(span)

        public fun fromSpan(span: Span): SpanCompare = SpanCompare.new(span)

        public fun from(tupleArg0: Pair<Span, Date>): SpanCompare {
            val (span, date) = tupleArg0
            return SpanCompare.from(span).relative(date)
        }

        public fun fromSpanDateTime(tupleArg0: Pair<Span, DateTime>): SpanCompare {
            val (span, datetime) = tupleArg0
            return SpanCompare.from(span).relative(datetime)
        }

        public fun fromSpanZoned(tupleArg0: Pair<Span, Zoned>): SpanCompare {
            val (span, zoned) = tupleArg0
            return SpanCompare.from(span).relative(zoned)
        }

        public fun fromSpanSpanRelativeTo(tupleArg0: Pair<Span, SpanRelativeTo>): SpanCompare {
            val (span, relative) = tupleArg0
            return SpanCompare.from(span).relative(relative)
        }

        public fun fromSpanDate(tupleArg0: Pair<Span, Date>): SpanCompare {
            val (span, date) = tupleArg0
            return SpanCompare.from(span).relative(date)
        }

        public fun fromSpanDateTimeSpanDateTime(tupleArg0: Pair<Span, DateTime>): SpanCompare {
            val (span, datetime) = tupleArg0
            return SpanCompare.from(span).relative(datetime)
        }

        public fun fromSpanZonedSpanZoned(tupleArg0: Pair<Span, Zoned>): SpanCompare {
            val (span, zoned) = tupleArg0
            return SpanCompare.from(span).relative(zoned)
        }

        public fun fromSpanSpanRelativeToSpanSpanRelativeTo(tupleArg0: Pair<Span, SpanRelativeTo>): SpanCompare {
            val (span, relative) = tupleArg0
            return SpanCompare.from(span).relative(relative)
        }
    }
}

/**
 * Options for [Span.total].
 *
 * This type provides a way to ergonomically determine the number of a
 * particular unit in a span, with a potentially fractional component, with
 * an optional relative datetime. Namely, a relative datetime is only needed
 * when the span has a non-zero calendar unit (years, months, weeks or days).
 * Otherwise, an error will be returned.
 *
 * Callers may use [SpanTotal.daysAre24Hours] to opt into 24-hour
 * invariant days (and 7-day weeks) without providing a relative datetime.
 *
 * The main way to construct values of this type is with its `From` trait
 * implementations:
 *
 * * `From<Unit> for SpanTotal` computes a total for the given unit in the
 * receiver span for [Span.total].
 * * `From<(Unit, civil.Date)> for SpanTotal` computes a total for the given
 * unit in the receiver span for [Span.total], relative to the given date.
 * There are also `From` implementations for `civil.DateTime`, `Zoned` and
 * [SpanRelativeTo].
 *
 * # Example
 *
 * This example shows how to find the number of seconds in a particular span:
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.Unit
 *
 * val span = 3.hours().minutes(10)
 * check(span.total(Unit.Second).getOrElse { return Result.failure(it) } == 11400.0)
 * ```
 *
 * # Example: 24 hour days
 *
 * This shows how to find the total number of 24 hour days in `123, 456, 789`
 * seconds.
 *
 * ```kotlin
 * import jiff.SpanTotal
 * import jiff.ToSpan
 * import jiff.Unit
 *
 * val span = 123456789.seconds()
 * check(span.total(SpanTotal.from(Unit.Day).daysAre24Hours()).getOrElse { return Result.failure(it) } == 1428.8980208333332)
 * ```
 *
 * # Example: DST is taken into account
 *
 * The month of March 2024 in `America / NewYork` had 31 days, but one of those
 * days was 23 hours long due a transition into daylight saving time:
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.Unit
 * import jiff.civil.date
 *
 * val span = 744.hours()
 * val relative = date(2024, 3, 1).inTz("America/NewYork").getOrElse { return Result.failure(it) }
 * // Because of the short day, 744 hours is actually a little *more* than
 * // 1 month starting from 2024-03-01.
 * check(span.total(Pair(Unit.Month, relative)).getOrElse { return Result.failure(it) } == 1.0013888888888889)
 * ```
 *
 * Now compare what happens when the relative datetime is civil and not
 * time zone aware:
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.Unit
 * import jiff.civil.date
 *
 * val span = 744.hours()
 * val relative = date(2024, 3, 1)
 * check(span.total(Pair(Unit.Month, relative)).getOrElse { return Result.failure(it) } == 1.0)
 * ```
 */
public open class SpanTotal(
    public var unit: Unit,
    public var relative: SpanRelativeTo?,
) {
    public open fun clone(): SpanTotal = SpanTotal(unit, relative)

    /**
     * This is a convenience function for setting the relative option on
     * this configuration to [SpanRelativeTo.daysAre24Hours].
     *
     * # Example
     *
     * When computing the total duration for spans involving days, either a
     * relative datetime must be provided, or a special assertion opting into
     * 24-hour days is required. Otherwise, you get an error.
     *
     * ```kotlin
     * import jiff.SpanTotal
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.date
     *
     * val span = 2.days().hours(12)
     * // No relative date provided, which results in an error.
     * check(span.total(Unit.Hour).unwrapErr().toString() == "using unit `day` in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo.daysAre24Hours()` is used to indicate invariant 24-hour days, but neither were provided")
     * // If we can assume all days are 24 hours, then we can assert it:
     * val total = span.total(SpanTotal.from(Unit.Hour).daysAre24Hours()).getOrElse { return Result.failure(it) }
     * check(total == 60.0)
     * // Or provide a relative datetime, which is preferred if possible:
     * val total1 = span.total(Pair(Unit.Hour, date(2025, 1, 26))).getOrElse { return Result.failure(it) }
     * check(total1 == 60.0)
     * ```
     */
    public open fun daysAre24Hours(): SpanTotal = this.relative(SpanRelativeTo.daysAre24Hours())

    public open fun relative(relative: SpanRelativeTo): SpanTotal = this.copy(relative = relative)

    public open fun total(span: Span): Result<Double, Error> {
        val maxUnit = this.unit.max(span.largestUnit())
        val relative =
            when (val matchVal = this.relative) {
                null -> {
                    when (val tryResult = requiresRelativeDateErr(maxUnit)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Double, Error>(tryResult.errValue()) }
                    return Result.Ok<Double, Error>(this.totalInvariant(span))
                }
                else -> {
                    val r = matchVal
                    when (val matchVal1 = when (val tryResult = r.toRelative(maxUnit)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Double, Error>(tryResult.errValue()) }) {
                        null -> {
                            return Result.Ok<Double, Error>(this.totalInvariant(span))
                        }
                        else -> {
                            val r1 = matchVal1
                            r1
                        }
                    }
                }
            }
        val relspan = when (val tryResult = relative.intoRelativeSpan(this.unit, span)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Double, Error>(tryResult.errValue()) }
        if (!this.unit.isVariable()) {
            return Result.Ok<Double, Error>(this.totalInvariant(relspan.span))
        }
        check(this.unit >= Unit.Day)
        val sign = relspan.span.getSignRanged()
        val (relativeStart, relativeEnd) =
            when (val matchVal2 = relspan.kind) {
                is RelativeSpanKind.Civil -> {
                    val start = matchVal2.start
                    val end = matchVal2.end
                    val start1 = Relative.Civil(start)
                    val end1 = Relative.Civil(end)
                    Pair(start1, end1)
                }
                is RelativeSpanKind.Zoned -> {
                    val start2 = matchVal2.start
                    val end2 = matchVal2.end
                    val start3 = Relative.Zoned(start2)
                    val end3 = Relative.Zoned(end2)
                    Pair(start3, end3)
                }
            }
        val (relative0, relative1) = when (val tryResult = clampRelativeSpan(relativeStart, relspan.span.withoutLower(this.unit), this.unit, sign.rinto())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Double, Error>(tryResult.errValue()) }
        val denom = (relative1 - relative0).get().toDouble()
        val numer = (relativeEnd.toNanosecond() - relative0).get().toDouble()
        val unitVal = relspan.span.getUnitsRanged(this.unit).get().toDouble()
        return Result.Ok<Double, Error>(unitVal + (numer / denom) * (sign.get().toDouble()))
    }

    public open fun totalInvariant(span: Span): Double {
        check(this.unit <= Unit.Week)
        val nanos = span.toInvariantNanoseconds()
        return (nanos.get().toDouble()) / (this.unit.nanoseconds().get().toDouble())
    }

    public companion object {
        public fun new(unit: Unit): SpanTotal = SpanTotal(unit = unit, relative = null)

        public fun from(unit: Unit): SpanTotal = SpanTotal.new(unit)

        public fun from(tupleArg0: Pair<Unit, Date>): SpanTotal {
            val (unit, date) = tupleArg0
            return SpanTotal.from(unit).relative(date)
        }

        public fun fromUnitDateTime(tupleArg0: Pair<Unit, DateTime>): SpanTotal {
            val (unit, datetime) = tupleArg0
            return SpanTotal.from(unit).relative(datetime)
        }

        public fun fromUnitZoned(tupleArg0: Pair<Unit, Zoned>): SpanTotal {
            val (unit, zoned) = tupleArg0
            return SpanTotal.from(unit).relative(zoned)
        }

        public fun fromUnitSpanRelativeTo(tupleArg0: Pair<Unit, SpanRelativeTo>): SpanTotal {
            val (unit, relative) = tupleArg0
            return SpanTotal.from(unit).relative(relative)
        }
    }
}

/**
 * Options for [Span.round].
 *
 * This type provides a way to configure the rounding of a span. This
 * includes setting the smallest unit (i.e., the unit to round), the
 * largest unit, the rounding increment, the rounding mode (e.g., "ceil" or
 * "truncate") and the datetime that the span is relative to.
 *
 * `Span.round` accepts anything that implements `Into<SpanRound>`. There are
 * a few key trait implementations that make this convenient:
 *
 * * `From<Unit> for SpanRound` will construct a rounding configuration where
 * the smallest unit is set to the one given.
 * * `From<(Unit, Long)> for SpanRound` will construct a rounding configuration
 * where the smallest unit and the rounding increment are set to the ones
 * given.
 *
 * In order to set other options (like the largest unit, the rounding mode
 * and the relative datetime), one must explicitly create a `SpanRound` and
 * pass it to `Span.round`.
 *
 * # Example
 *
 * This example shows how to find how many full 3 month quarters are in a
 * particular span of time.
 *
 * ```kotlin
 * import jiff.RoundMode
 * import jiff.SpanRound
 * import jiff.ToSpan
 * import jiff.Unit
 * import jiff.civil.date
 *
 * val span1 = 10.months().days(15)
 * val round = SpanRound.new().smallest(Unit.Month).increment(3).mode(RoundMode.Trunc).relative(date(2024, 1, 1))
 * val span2 = span1.round(round).getOrElse { return Result.failure(it) }
 * check(span2.getMonths() / 3 == 3)
 * ```
 */
public open class SpanRound(
    public var largest: Unit?,
    public var smallest: Unit,
    public var mode: RoundMode,
    public var increment: Long,
    public var relative: SpanRelativeTo?,
) {
    public open fun clone(): SpanRound = SpanRound(largest, smallest, mode, increment, relative)

    /**
     * Set the smallest units allowed in the span returned. These are the
     * units that the span is rounded to.
     *
     * # Errors
     *
     * The smallest units must be no greater than the largest units. If this
     * is violated, then rounding a span with this configuration will result
     * in an error.
     *
     * If a smallest unit bigger than days is selected without a relative
     * datetime reference point, then an error is returned when using this
     * configuration with [Span.round].
     *
     * # Example
     *
     * A basic example that rounds to the nearest minute:
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span = 15.minutes().seconds(46)
     * check(span.round(Unit.Minute).getOrElse { return Result.failure(it) } == 16.minutes().fieldwise())
     * ```
     */
    public open fun smallest(unit: Unit): SpanRound = this.copy(smallest = unit)

    /**
     * Set the largest units allowed in the span returned.
     *
     * When a largest unit is not specified, then it defaults to the largest
     * non-zero unit that is at least as big as the configured smallest
     * unit. For example, given a span of `2 months 17 hours`, the default
     * largest unit would be `Unit.Month`. The default implies that a span's
     * units do not get "bigger" than what was given.
     *
     * Once a largest unit is set, there is no way to change this rounding
     * configuration back to using the "automatic" default. Instead, callers
     * must create a new configuration.
     *
     * If a largest unit is set and no other options are set, then the
     * rounding operation can be said to be a "re-balancing." That is, the
     * span won't lose precision, but the way in which it is expressed may
     * change.
     *
     * # Errors
     *
     * The largest units, when set, must be at least as big as the smallest
     * units (which defaults to [Unit.Nanosecond]). If this is violated,
     * then rounding a span with this configuration will result in an error.
     *
     * If a largest unit bigger than days is selected without a relative
     * datetime reference point, then an error is returned when using this
     * configuration with [Span.round].
     *
     * # Example: re-balancing
     *
     * This shows how a span can be re-balanced without losing precision:
     *
     * ```kotlin
     * import jiff.SpanRound
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span = 86401123456789L.nanoseconds()
     * check(span.round(SpanRound.new().largest(Unit.Hour)).getOrElse { return Result.failure(it) }.fieldwise() == 24.hours().seconds(1).milliseconds(123).microseconds(456).nanoseconds(789))
     * ```
     *
     * If you need to use a largest unit bigger than hours, then you must
     * provide a relative datetime as a reference point (otherwise an error
     * will occur):
     *
     * ```kotlin
     * import jiff.SpanRound
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.date
     *
     * val span = 3968000.seconds()
     * val round = SpanRound.new().largest(Unit.Day).relative(date(2024, 7, 1))
     * check(span.round(round).getOrElse { return Result.failure(it) } == 45.days().hours(22).minutes(13).seconds(20).fieldwise())
     * ```
     *
     * As a special case for days, one can instead opt into invariant 24-hour
     * days (and 7-day weeks) without providing an explicit relative date:
     *
     * ```kotlin
     * import jiff.SpanRound
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span = 86401123456789L.nanoseconds()
     * check(span.round(SpanRound.new().largest(Unit.Day).daysAre24Hours()).getOrElse { return Result.failure(it) }.fieldwise() == 1.day().seconds(1).milliseconds(123).microseconds(456).nanoseconds(789))
     * ```
     *
     * # Example: re-balancing while taking DST into account
     *
     * When given a zone aware relative datetime, rounding will even take
     * DST into account:
     *
     * ```kotlin
     * import jiff.SpanRound
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.Zoned
     *
     * val span = 2756.hours()
     * val zdt = "2020-01-01T00:00+01:00[Europe/Rome]".parse<Zoned>().getOrElse { return Result.failure(it) }
     * val round = SpanRound.new().largest(Unit.Year).relative(zdt)
     * check(span.round(round).getOrElse { return Result.failure(it) } == 3.months().days(23).hours(21).fieldwise())
     * ```
     *
     * Now compare with the same operation, but on a civil datetime (which is
     * not aware of time zone):
     *
     * ```kotlin
     * import jiff.SpanRound
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.civil.DateTime
     *
     * val span = 2756.hours()
     * val dt = "2020-01-01T00:00".parse<DateTime>().getOrElse { return Result.failure(it) }
     * val round = SpanRound.new().largest(Unit.Year).relative(dt)
     * check(span.round(round).getOrElse { return Result.failure(it) } == 3.months().days(23).hours(20).fieldwise())
     * ```
     *
     * The result is 1 hour shorter. This is because, in the zone
     * aware re-balancing, it accounts for the transition into DST at
     * `2020 - 03 - 29T01: 00Z`, which skips an hour. This makes the span one hour
     * longer because one of the days in the span is actually only 23 hours
     * long instead of 24 hours.
     */
    public open fun largest(unit: Unit): SpanRound = this.copy(largest = unit)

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
     * import jiff.RoundMode
     * import jiff.SpanRound
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span = 15.minutes().seconds(46)
     * check(span.round(SpanRound.new().smallest(Unit.Minute).mode(RoundMode.Trunc)).getOrElse { return Result.failure(it) } == 15.minutes().fieldwise())
     * ```
     */
    public open fun mode(mode: RoundMode): SpanRound = this.copy(mode = mode)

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
     * This shows how to round a span to the nearest 5 minute increment:
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span = 4.hours().minutes(2).seconds(30)
     * check(span.round(Pair(Unit.Minute, 5)).getOrElse { return Result.failure(it) } == 4.hours().minutes(5).fieldwise())
     * ```
     */
    public open fun increment(increment: Long): SpanRound = this.copy(increment = increment)

    /**
     * Set the relative datetime to use when rounding a span.
     *
     * A relative datetime is only required when calendar units (units greater
     * than days) are involved. This includes having calendar units in the
     * original span, or calendar units in the configured smallest or largest
     * unit. A relative datetime is required when calendar units are used
     * because the duration of a particular calendar unit (like 1 month or 1
     * year) is variable and depends on the date. For example, 1 month from
     * 2024-01-01 is 31 days, but 1 month from 2024-02-01 is 29 days.
     *
     * A relative datetime is provided by anything that implements
     * `Into<SpanRelativeTo>`. There are a few convenience trait
     * implementations provided:
     *
     * * `From<Zoned> for SpanRelativeTo` uses a zone aware datetime to do
     * rounding. In this case, rounding will take time zone transitions into
     * account. In particular, when using a zoned relative datetime, not all
     * days are necessarily 24 hours.
     * * `From<civil.DateTime> for SpanRelativeTo` uses a civil datetime. In
     * this case, all days will be considered 24 hours long.
     * * `From<civil.Date> for SpanRelativeTo` uses a civil date. In this
     * case, all days will be considered 24 hours long.
     *
     * Note that one can impose 24-hour days without providing a reference
     * date via [SpanRelativeTo.daysAre24Hours].
     *
     * # Errors
     *
     * If rounding involves a calendar unit (units bigger than hours) and no
     * relative datetime is provided, then this configuration will lead to
     * an error when used with [Span.round].
     *
     * # Example
     *
     * This example shows very precisely how a DST transition can impact
     * rounding and re-balancing. For example, consider the day `2024 - 11 - 03`
     * in `America / NewYork`. On this day, the 1 o'clock hour was repeated,
     * making the day 24 hours long. This will be taken into account when
     * rounding if a zoned datetime is provided as a reference point:
     *
     * ```kotlin
     * import jiff.SpanRound
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.Zoned
     *
     * val zdt = "2024-11-03T00-04[America/NewYork]".parse<Zoned>().getOrElse { return Result.failure(it) }
     * val round = SpanRound.new().largest(Unit.Hour).relative(zdt)
     * check(1.day().round(round).getOrElse { return Result.failure(it) } == 25.hours().fieldwise())
     * ```
     *
     * And similarly for `2024 - 03 - 10`, where the 2 o'clock hour was skipped
     * entirely:
     *
     * ```kotlin
     * import jiff.SpanRound
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.Zoned
     *
     * val zdt = "2024-03-10T00-05[America/NewYork]".parse<Zoned>().getOrElse { return Result.failure(it) }
     * val round = SpanRound.new().largest(Unit.Hour).relative(zdt)
     * check(1.day().round(round).getOrElse { return Result.failure(it) } == 23.hours().fieldwise())
     * ```
     */
    public open fun relative(relative: SpanRelativeTo): SpanRound = this.copy(relative = relative)

    /**
     * This is a convenience function for setting the relative option on
     * this configuration to [SpanRelativeTo.daysAre24Hours].
     *
     * # Example
     *
     * When rounding spans involving days, either a relative datetime must be
     * provided, or a special assertion opting into 24-hour days is
     * required. Otherwise, you get an error.
     *
     * ```kotlin
     * import jiff.SpanRound
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val span = 2.days().hours(12)
     * // No relative date provided, which results in an error.
     * check(span.round(Unit.Day).unwrapErr().toString() == "error with `smallest` rounding option: using unit `day` in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo.daysAre24Hours()` is used to indicate invariant 24-hour days, but neither were provided")
     * val rounded = span.round(SpanRound.new().smallest(Unit.Day).daysAre24Hours()).getOrElse { return Result.failure(it) }
     * check(rounded == 3.days().fieldwise())
     * ```
     */
    public open fun daysAre24Hours(): SpanRound = this.relative(SpanRelativeTo.daysAre24Hours())

    /**
     * Returns the configured smallest unit on this round configuration.
     */
    public open fun getSmallest() {
        this.smallest
    }

    /**
     * Returns the configured largest unit on this round configuration.
     */
    public open fun getLargest(): Unit? = this.largest

    /**
     * Returns true only when rounding a span *may* change it. When it
     * returns false, and if the span is already balanced according to
     * the largest unit in this round configuration, then it is guaranteed
     * that rounding is a no-op.
     *
     * This is useful to avoid rounding calls after doing span arithmetic
     * on datetime types. This works because the "largest" unit is used to
     * construct a balanced span for the difference between two datetimes.
     * So we already know the span has been balanced. If this weren't the
     * case, then the largest unit being different from the one in the span
     * could result in rounding making a change. (And indeed, in the general
     * case of span rounding below, we do a more involved check for this.)
     */
    public open fun roundingMayChangeSpanIgnoreLargest(): Boolean = this.smallest > Unit.Nanosecond || this.increment > 1L

    /**
     * Does the actual span rounding.
     */
    public open fun round(span: Span): Result<Span, Error> {
        val existingLargest = span.largestUnit()
        val mode = this.mode
        val smallest = this.smallest
        val largest = (this.largest ?: smallest.max(existingLargest))
        val max = existingLargest.max(largest)
        val increment = when (val tryResult = forSpan(smallest, this.increment)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        if (largest < smallest) {
            return Result.Err<Span, Error>(err("largest unit ('{largest}') cannot be smaller than smallest unit ('{smallest}')", largest = largest.singular(), smallest = smallest.singular()))
        }
        val relative =
            when (val matchVal = this.relative) {
                null -> {
                    // This is only okay if none of our units are above `day`.
                    // That is, a reference point is only necessary when there is
                    // no reasonable invariant interpretation of the span. And this
                    // is only true when everything is less than `day`.
                    when (val tryResult = requiresRelativeDateErr(smallest).context("error with `smallest` rounding option")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    when (val matchVal1 = this.largest) {
                        null -> {}
                        else -> {
                            val largest1 = matchVal1
                            when (val tryResult = requiresRelativeDateErr(largest1).context("error with `largest` rounding option")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                        }
                    }
                    when (val tryResult = requiresRelativeDateErr(existingLargest).context("error with largest unit in span to be rounded")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    check(max <= Unit.Week)
                    return Result.Ok<Span, Error>(when (val tryResult = roundSpanInvariant(span, smallest, largest, increment, mode)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) })
                }
                else -> {
                    val r = matchVal
                    when (val matchVal2 = when (val tryResult = r.toRelative(max)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }) {
                        null -> {
                            // If our reference point is civil time, then its units
                            // are invariant as long as we are using day-or-lower
                            // everywhere. That is, the length of the duration is
                            // independent of the reference point. In which case,
                            // rounding is a simple matter of converting the span
                            // to a number of nanoseconds and then rounding that.
                            return Result.Ok<Span, Error>(when (val tryResult = roundSpanInvariant(span, smallest, largest, increment, mode)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) })
                        }
                        else -> {
                            val r1 = matchVal2
                            r1
                        }
                    }
                }
            }
        return relative.round(span, smallest, largest, increment, mode)
    }

    public companion object {
        /**
         * Create a new default configuration for rounding a span via
         * [Span.round].
         *
         * The default configuration does no rounding.
         */
        public fun new(): SpanRound = SpanRound(largest = null, smallest = Unit.Nanosecond, mode = RoundMode.HalfExpand, increment = 1L, relative = null)

        public fun default(): SpanRound = SpanRound.new()

        public fun from(unit: Unit): SpanRound = SpanRound.default().smallest(unit)

        public fun from(tupleArg0: Pair<Unit, Long>): SpanRound {
            val (unit, increment) = tupleArg0
            return SpanRound.default().smallest(unit).increment(increment)
        }
    }
}

/**
 * A relative datetime for use with [Span] APIs.
 *
 * A relative datetime can be one of the following: [`civil.Date`](Date),
 * [`civil.DateTime`](DateTime) or [Zoned]. It can be constructed from any
 * of the preceding types via `From` trait implementations.
 *
 * A relative datetime is used to indicate how the calendar units of a `Span`
 * should be interpreted. For example, the span "1 month" does not have a
 * fixed meaning. One month from `2024 - 03 - 01` is 31 days, but one month from
 * `2024 - 04 - 01` is 30 days. Similar for years.
 *
 * When a relative datetime in time zone aware (i.e., it is a `Zoned`), then
 * a `Span` will also consider its day units to be variable in length. For
 * example, `2024 - 03 - 10` in `America / NewYork` was only 23 hours long, where
 * as `2024 - 11 - 03` in `America / NewYork` was 25 hours long. When a relative
 * datetime is civil, then days are considered to always be of a fixed 24
 * hour length.
 *
 * This type is principally used as an input to one of several different
 * [Span] APIs:
 *
 * * [Span.round] rounds spans. A relative datetime is necessary when
 * dealing with calendar units. (But spans without calendar units can be
 * rounded without providing a relative datetime.)
 * * Span arithmetic via [Span.checkedAdd] and [Span.checkedSub].
 * A relative datetime is needed when adding or subtracting spans with
 * calendar units.
 * * Span comarisons via [Span.compare] require a relative datetime when
 * comparing spans with calendar units.
 * * Computing the "total" duration as a single floating point number via
 * [Span.total] also requires a relative datetime when dealing with
 * calendar units.
 *
 * # Example
 *
 * This example shows how to round a span with larger calendar units to
 * smaller units:
 *
 * ```kotlin
 * import jiff.SpanRound
 * import jiff.ToSpan
 * import jiff.Unit
 * import jiff.Zoned
 *
 * val zdt: Zoned = "2012-01-01[Antarctica/Troll]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
 * val round = SpanRound.new().largest(Unit.Day).relative(zdt)
 * check(1.year().round(round).getOrElse { return Result.failure(it) } == 366.days().fieldwise())
 * // If you tried this without a relative datetime, it would fail:
 * val round1 = SpanRound.new().largest(Unit.Day)
 * check(1.year().round(round1).isErr())
 * ```
 */
public open class SpanRelativeTo(
    public var kind: SpanRelativeToKind,
) {
    public open fun clone(): SpanRelativeTo = SpanRelativeTo(kind)

    /**
     * Converts this public API relative datetime into a more versatile
     * internal representation of the same concept.
     *
     * Basically, the internal `Relative` type is `Cow` which means it isn't
     * `Copy`. But it can present a more uniform API. The public API type
     * doesn't have `Cow` so that it can be `Copy`.
     *
     * We also take this opportunity to attach some convenient data, such
     * as a timestamp when the relative datetime type is civil.
     *
     * This can return `None` if this `SpanRelativeTo` isn't actually a
     * datetime but a "marker" indicating some unit (like days) should be
     * treated as invariant. Or `None` is returned when the given unit is
     * always invariant (hours or smaller).
     *
     * # Errors
     *
     * If there was a problem doing this conversion, then an error is
     * returned. In practice, this only occurs for a civil datetime near the
     * civil datetime minimum and maximum values.
     */
    public open fun toRelative(unit: Unit): Result<Relative?, Error> {
        if (!unit.isVariable()) {
            return Result.Ok<Relative?, Error>(null)
        }
        return when (val matchVal = this.kind) {
            is SpanRelativeToKind.Civil -> {
                val (dt) = matchVal
                Result.Ok<Relative?, Error>(Relative.Civil(when (val tryResult = RelativeCivil.new(dt)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Relative?, Error>(tryResult.errValue()) }))
            }
            is SpanRelativeToKind.Zoned -> {
                val (zdt) = matchVal
                Result.Ok<Relative?, Error>(Relative.Zoned(RelativeZoned(zoned = DumbCow.Borrowed(zdt))))
            }
            SpanRelativeToKind.DaysAre24Hours -> {
                if (when (unit) {
                    Unit.Year, Unit.Month -> true
                    else -> false
                }) {
                    return Result.Err<Relative?, Error>(err("using unit '{unit}' in span or configuration requires that a relative reference time be given (`SpanRelativeTo::days_are_24_hours()` was given but this only permits using days and weeks without a relative reference time)", unit = unit.singular()))
                }
                Result.Ok<Relative?, Error>(null)
            }
        }
    }

    public companion object {
        /**
         * Creates a special marker that indicates all days ought to be assumed
         * to be 24 hours without providing a relative reference time.
         *
         * This is relevant to the following APIs:
         *
         * * [Span.checkedAdd]
         * * [Span.checkedSub]
         * * [Span.compare]
         * * [Span.total]
         * * [Span.round]
         * * [Span.toDuration]
         *
         * Specifically, in a previous version of Jiff, the above APIs permitted
         * _silently_ assuming that days are always 24 hours when a relative
         * reference date wasn't provided. In the current version of Jiff, this
         * silent interpretation no longer happens and instead an error will
         * occur.
         *
         * If you need to use these APIs with spans that contain non-zero units
         * of days or weeks but without a relative reference date, then you may
         * use this routine to create a special marker for `SpanRelativeTo` that
         * permits the APIs above to assume days are always 24 hours.
         *
         * # Motivation
         *
         * The purpose of the marker is two-fold:
         *
         * * Requiring the marker is important for improving the consistency of
         * `Span` APIs. Previously, some APIs (like [Timestamp.checkedAdd])
         * would always return an error if the `Span` given had non-zero
         * units of days or greater. On the other hand, other APIs (like
         * [Span.checkedAdd]) would autoamtically assume days were always
         * 24 hours if no relative reference time was given and either span had
         * non-zero units of days. With this marker, APIs _never_ assume days are
         * always 24 hours automatically.
         * * When it _is_ appropriate to assume all days are 24 hours
         * (for example, when only dealing with spans derived from
         * [`civil`](civil) datetimes) and where providing a relative
         * reference datetime doesn't make sense. In this case, one _could_
         * provide a "dummy" reference date since the precise date in civil time
         * doesn't impact the length of a day. But a marker like the one returned
         * here is more explicit for the purpose of assuming days are always 24
         * hours.
         *
         * With that said, ideally, callers should provide a relative reference
         * datetime if possible.
         *
         * See [Issue #48] for more discussion on this topic.
         *
         * # Example: different interpretations of "1 day"
         *
         * This example shows how "1 day" can be interpreted differently via the
         * [Span.total] API:
         *
         * ```kotlin
         * import jiff.SpanRelativeTo
         * import jiff.ToSpan
         * import jiff.Unit
         * import jiff.Zoned
         *
         * val span = 1.day()
         * // An error because days aren't always 24 hours:
         * check(span.total(Unit.Hour).unwrapErr().toString() == "using unit `day` in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo.daysAre24Hours()` is used to indicate invariant 24-hour days, but neither were provided")
         * // Opt into invariant 24 hour days without a relative date:
         * val marker = SpanRelativeTo.daysAre24Hours()
         * val hours = span.total(Pair(Unit.Hour, marker)).getOrElse { return Result.failure(it) }
         * check(hours == 24.0)
         * // Days can be shorter than 24 hours:
         * val zdt: Zoned = "2024-03-10[America/NewYork]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
         * val hours1 = span.total(Pair(Unit.Hour, zdt)).getOrElse { return Result.failure(it) }
         * check(hours1 == 23.0)
         * // Days can be longer than 24 hours:
         * val zdt1: Zoned = "2024-11-03[America/NewYork]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
         * val hours2 = span.total(Pair(Unit.Hour, zdt1)).getOrElse { return Result.failure(it) }
         * check(hours2 == 25.0)
         * ```
         *
         * Similar behavior applies to the other APIs listed above.
         *
         * # Example: different interpretations of "1 week"
         *
         * This example shows how "1 week" can be interpreted differently via the
         * [Span.total] API:
         *
         * ```kotlin
         * import jiff.SpanRelativeTo
         * import jiff.ToSpan
         * import jiff.Unit
         * import jiff.Zoned
         *
         * val span = 1.week()
         * // An error because days aren't always 24 hours:
         * check(span.total(Unit.Hour).unwrapErr().toString() == "using unit `week` in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo.daysAre24Hours()` is used to indicate invariant 24-hour days, but neither were provided")
         * // Opt into invariant 24 hour days without a relative date:
         * val marker = SpanRelativeTo.daysAre24Hours()
         * val hours = span.total(Pair(Unit.Hour, marker)).getOrElse { return Result.failure(it) }
         * check(hours == 168.0)
         * // Weeks can be shorter than 24*7 hours:
         * val zdt: Zoned = "2024-03-10[America/NewYork]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
         * val hours1 = span.total(Pair(Unit.Hour, zdt)).getOrElse { return Result.failure(it) }
         * check(hours1 == 167.0)
         * // Weeks can be longer than 24*7 hours:
         * val zdt1: Zoned = "2024-11-03[America/NewYork]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
         * val hours2 = span.total(Pair(Unit.Hour, zdt1)).getOrElse { return Result.failure(it) }
         * check(hours2 == 169.0)
         * ```
         *
         * # Example: working with [`civil.Date`](civil.Date)
         *
         * A `Span` returned by computing the difference in time between two
         * [`civil.Date`](civil.Date)s will have a non-zero number of
         * days. In older versions of Jiff, if one wanted to add spans returned by
         * these APIs, you could do so without futzing with relative dates. But
         * now you either need to provide a relative date:
         *
         * ```kotlin
         * import jiff.ToSpan
         * import jiff.civil.date
         *
         * val d1 = date(2025, 1, 18)
         * val d2 = date(2025, 1, 26)
         * val d3 = date(2025, 2, 14)
         * val span1 = d2 - d1
         * val span2 = d3 - d2
         * val total = span1.checkedAdd(Pair(span2, d1)).getOrElse { return Result.failure(it) }
         * check(total == 27.days().fieldwise())
         * ```
         *
         * Or you can provide a marker indicating that days are always 24 hours.
         * This is fine for this use case since one is only doing civil calendar
         * arithmetic and not working with time zones:
         *
         * ```kotlin
         * import jiff.SpanRelativeTo
         * import jiff.ToSpan
         * import jiff.civil.date
         *
         * val d1 = date(2025, 1, 18)
         * val d2 = date(2025, 1, 26)
         * val d3 = date(2025, 2, 14)
         * val span1 = d2 - d1
         * val span2 = d3 - d2
         * val total = span1.checkedAdd(Pair(span2, SpanRelativeTo.daysAre24Hours())).getOrElse { return Result.failure(it) }
         * check(total == 27.days().fieldwise())
         * ```
         *
         * [Issue #48]: https://github.com/BurntSushi/jiff/issues/48
         */
        public fun daysAre24Hours(): SpanRelativeTo {
            val kind = SpanRelativeToKind.DaysAre24Hours
            return SpanRelativeTo(kind = kind)
        }

        public fun from(zdt: Zoned): SpanRelativeTo = SpanRelativeTo(kind = SpanRelativeToKind.Zoned(zdt))

        public fun from(dt: DateTime): SpanRelativeTo = SpanRelativeTo(kind = SpanRelativeToKind.Civil(dt))

        public fun from(date: Date): SpanRelativeTo {
            val dt = DateTime.fromParts(date, Time.midnight())
            return SpanRelativeTo(kind = SpanRelativeToKind.Civil(dt))
        }
    }
}

public sealed class SpanRelativeToKind {
    public data class Civil(public var value: DateTime) : SpanRelativeToKind()
    public data class Zoned(public var value: io.github.kotlinmania.jiff.zoned.Zoned) : SpanRelativeToKind()
    public data object DaysAre24Hours : SpanRelativeToKind()
}

/**
 * A bit set that keeps track of all non-zero units on a `Span`.
 *
 * Because of alignment, adding this to a `Span` does not make it any bigger.
 *
 * The benefit of this bit set is to make it extremely cheap to enable fast
 * paths in various places. For example, doing arithmetic on a `Date` with an
 * arbitrary `Span` is pretty involved. But if you know the `Span` only
 * consists of non-zero units of days (and zero for all other units), then you
 * can take a much cheaper path.
 */
public open class UnitSet(
    public var value: UShort,
) {
    public var field0: UShort
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): UnitSet = UnitSet(value)

    /**
     * Set the given `unit` to `isZero` status in this set.
     *
     * When `isZero` is false, the unit is added to this set. Otherwise,
     * the unit is removed from this set.
     */
    public open fun set(unit: Unit, isZero: Boolean): UnitSet {
        val bit = 1 shl unit.toInt()
        return if (isZero) {
            UnitSet(this.value and bit.inv())
        } else {
            UnitSet(this.value or bit)
        }
    }

    /**
     * Returns true if and only if no units are in this set.
     */
    public open fun isEmpty(): Boolean = this.value == 0u.toUShort()

    /**
     * Returns true if and only if this `Span` contains precisely one
     * non-zero unit corresponding to the unit given.
     */
    public open fun containsOnly(unit: Unit): Boolean = this.value == (((1u.toUShort()).toUInt() shl (unit.toInt())).toUShort())

    /**
     * Returns this set, but with only calendar units.
     */
    public open fun onlyCalendar(): UnitSet = UnitSet(this.value and 0x3C0u.toUShort())

    /**
     * Returns this set, but with only time units.
     */
    public open fun onlyTime(): UnitSet = UnitSet(this.value and 0x3Fu.toUShort())

    /**
     * Returns the largest unit in this set, or `None` if none are present.
     */
    public open fun largestUnit(): Unit? {
        val zeros = (Int.tryFrom(this.value.leadingZeros()).ok() ?: return null)
        return 15.checkedSub(zeros.toInt())?.let(Unit::fromUsize)
    }

    // N.B. This `Debug` impl isn't typically used.
    //
    // This is because the `Debug` impl for `Span` just emits itself in the
    // friendly duration format, which doesn't include internal representation
    // details like this set. It is included in `Span.debug`, but this isn't
    // part of the public crate API.
    public open fun fmt(f: StringBuilder) {
        f.append("{")
        var units = this
        var i = 0
        while (true) {
            val matchVal = units.largestUnit()
            if (matchVal == null) break
            val unit = matchVal
            if (i > 0) {
                f.append(", ")
            }
            i += 1
            f.append("${unit.compact()}")
            units = units.set(unit, false)
        }
        if (i == 0) {
            f.append("∅")
        }
        f.append("}")
    }

    public companion object {
        /**
         * Return a bit set representing all units as zero.
         */
        public fun empty(): UnitSet = UnitSet(0)
    }
}

/**
 * An internal abstraction for managing a relative datetime for use in some
 * `Span` APIs.
 *
 * This is effectively the same as a `SpanRelativeTo`, but uses a `Cow<Zoned>`
 * instead of a `Zoned`. This makes it non-`Copy`, but allows us to craft a
 * more uniform API. (i.e., `relative + span = relative` instead of `relative
 * + span = ownedRelative`or whatever.) Note that the`Copy` impl on
 * `SpanRelativeTo` means it has to accept a `Zoned`. It can't ever take a
 * `Zoned` since it is non-Copy.
 *
 * NOTE: Separately from above, I think it's plausible that this type could be
 * designed a bit differently. Namely, something like this:
 *
 * ```text
 * struct Relative<a> {
 *     tz: Option<&a TimeZone>,
 *     dt: DateTime,
 *     ts: Timestamp,
 * }
 * ```
 *
 * That is, we do zone aware stuff but without an actual `Zoned` type. But I
 * think in order to make that work, we would need to expose most of the
 * `Zoned` API as functions on its component types (DateTime, Timestamp and
 * TimeZone). I think we are likely to want to do that for public API reasons,
 * but I'd like to resist it since I think it will add a lot of complexity.
 * Or maybe we need a `Unzoned` type that is `DateTime` and `Timestamp`, but
 * requires passing the time zone in to each of its methods. That might work
 * quite well, even if it was just an internal type.
 *
 * Anyway, I'm not 100% sure the above would work, but I think it would. It
 * would be nicer because everything would be `Copy` all the time. We'd never
 * need a `Cow<TimeZone>` for example, because we never need to change or
 * create a new time zone.
 */
public sealed class Relative {
    public data class Civil(public var value: RelativeCivil) : Relative()
    public data class Zoned(public var value: RelativeZoned) : Relative()

    /**
     * Adds the given span to this relative datetime.
     *
     * This defers to either [DateTime.checkedAdd] or
     * [Zoned.checkedAdd], depending on the type of relative datetime.
     *
     * The `Relative` datetime returned is guaranteed to have the same
     * internal datetie type as `self`.
     *
     * # Errors
     *
     * This returns an error in the same cases as the underlying checked
     * arithmetic APIs. In general, this occurs when adding the given `span`
     * would result in overflow.
     */
    public open fun checkedAdd(span: Span): Result<Relative, Error> {
        return when (this) {
            is Relative.Civil -> {
                val (dt) = this as Relative.Civil
                Result.Ok<Relative, Error>(Relative.Civil(when (val tryResult = dt.checkedAdd(span)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Relative, Error>(tryResult.errValue()) }))
            }
            is Relative.Zoned -> {
                val (zdt) = this as Relative.Zoned
                Result.Ok<Relative, Error>(Relative.Zoned(when (val tryResult = zdt.checkedAdd(span)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Relative, Error>(tryResult.errValue()) }))
            }
        }
    }

    public open fun checkedAddDuration(duration: SignedDuration): Result<Relative, Error> {
        return when (this) {
            is Relative.Civil -> {
                val (dt) = this as Relative.Civil
                Result.Ok<Relative, Error>(Relative.Civil(when (val tryResult = dt.checkedAddDuration(duration)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Relative, Error>(tryResult.errValue()) }))
            }
            is Relative.Zoned -> {
                val (zdt) = this as Relative.Zoned
                Result.Ok<Relative, Error>(Relative.Zoned(when (val tryResult = zdt.checkedAddDuration(duration)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Relative, Error>(tryResult.errValue()) }))
            }
        }
    }

    /**
     * Returns the span of time from this relative datetime to the one given,
     * with units as large as `largest`.
     *
     * # Errors
     *
     * This returns an error in the same cases as when the underlying
     * [DateTime.until] or [Zoned.until] fail. Because this doesn't
     * set or expose any rounding configuration, this can generally only
     * occur when `largest` is `Unit.Nanosecond` and the span of time
     * between `self` and `other` is too big to represent as a 64-bit integer
     * nanosecond count.
     *
     * # Panics
     *
     * This panics if `self` and `other` are different internal datetime
     * types. For example, if `self` was a civil datetime and `other` were
     * a zoned datetime.
     */
    public open fun until(largest: Unit, other: Relative): Result<Span, Error> =
        run {
            val matchVal = Pair(this, other)
            when {
                matchVal.first is Relative.Civil && matchVal.second is Relative.Civil -> {
                    val (dt1) = matchVal.first as Relative.Civil
                    val (dt2) = matchVal.second as Relative.Civil
                    dt1.until(largest, dt2)
                }
                matchVal.first is Relative.Zoned && matchVal.second is Relative.Zoned -> {
                    val (zdt1) = matchVal.first as Relative.Zoned
                    val (zdt2) = matchVal.second as Relative.Zoned
                    zdt1.until(largest, zdt2)
                }
                // This would be bad if `Relative` were a public API, but in
                // practice, this case never occurs because we don't mixup our
                // `Relative` datetime types.
                else -> error("unreachable")
            }
        }

    /**
     * Converts this relative datetime to a nanosecond in UTC time.
     *
     * # Errors
     *
     * If there was a problem doing this conversion, then an error is
     * returned. In practice, this only occurs for a civil datetime near the
     * civil datetime minimum and maximum values.
     */
    public open fun toNanosecond(): NoUnits128 =
        when (this) {
            is Relative.Civil -> {
                val (dt) = this as Relative.Civil
                dt.timestamp.asNanosecondRanged().rinto()
            }
            is Relative.Zoned -> {
                val (zdt) = this as Relative.Zoned
                zdt.zoned.timestamp().asNanosecondRanged().rinto()
            }
        }

    /**
     * Create a balanced span of time relative to this datetime.
     *
     * The relative span returned has the same internal datetime type
     * (civil or zoned) as this relative datetime.
     *
     * # Errors
     *
     * This returns an error when the span in this range cannot be
     * represented. In general, this only occurs when asking for largest units
     * of `Unit.Nanosecond` *and* when the span is too big to fit into a
     * 64-bit nanosecond count.
     *
     * This can also return an error in other extreme cases, such as when
     * adding the given span to this relative datetime results in overflow,
     * or if this relative datetime is a civil datetime and it couldn't be
     * converted to a timestamp in UTC.
     */
    public open fun intoRelativeSpan(largest: Unit, span: Span): Result<RelativeSpan, Error> {
        val kind =
            when (this) {
                is Relative.Civil -> {
                    val (start) = this as Relative.Civil
                    val end = when (val tryResult = start.checkedAdd(span)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<RelativeSpan, Error>(tryResult.errValue()) }
                    RelativeSpanKind.Civil(start = start, end = end)
                }
                is Relative.Zoned -> {
                    val (start1) = this as Relative.Zoned
                    val end1 = when (val tryResult = start1.checkedAdd(span)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<RelativeSpan, Error>(tryResult.errValue()) }
                    RelativeSpanKind.Zoned(start = start1, end = end1)
                }
            }
        val relspan = when (val tryResult = kind.intoRelativeSpan(largest)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<RelativeSpan, Error>(tryResult.errValue()) }
        if (span.getSignRanged() != 0 && relspan.span.getSignRanged() != 0 && span.getSignRanged() != relspan.span.getSignRanged()) {
            // I haven't quite figured out when this case is hit. I think it's
            // actually impossible right? Balancing a duration should not flip
            // the sign.
            //
            // ref: https://github.com/fullcalendar/temporal-polyfill/blob/9e001042864394247181d1a5d591c18057ce32d2/packages/temporal-polyfill/src/internal/durationMath.ts#L236-L238
            error("balanced span should have same sign as original span")
        }
        return Result.Ok<RelativeSpan, Error>(relspan)
    }

    /**
     * Rounds the given span using the given rounding configuration.
     */
    public open fun round(span: Span, smallest: Unit, largest: Unit, increment: NoUnits128, mode: RoundMode): Result<Span, Error> {
        val relspan = when (val tryResult = this.intoRelativeSpan(largest, span)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
        if (relspan.span.getSignRanged() == 0) {
            return Result.Ok<Span, Error>(relspan.span)
        }
        val nudge =
            when (val matchVal = relspan.kind) {
                is RelativeSpanKind.Civil -> {
                    val start = matchVal.start
                    val end = matchVal.end
                    if (smallest > Unit.Day) {
                        when (val tryResult = Nudge.relativeCalendar(relspan.span, Relative.Civil(start), Relative.Civil(end), smallest, increment, mode)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    } else {
                        val relativeEnd = end.timestamp.asNanosecondRanged()
                        when (val tryResult = Nudge.relativeInvariant(relspan.span, relativeEnd.rinto(), smallest, largest, increment, mode)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    }
                }
                is RelativeSpanKind.Zoned -> {
                    val start1 = matchVal.start
                    val end1 = matchVal.end
                    if (smallest >= Unit.Day) {
                        when (val tryResult = Nudge.relativeCalendar(relspan.span, Relative.Zoned(start1.clone()), Relative.Zoned(end1.clone()), smallest, increment, mode)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    } else if (largest >= Unit.Day) {
                        // This is a special case for zoned datetimes when rounding
                        // could bleed into variable units.
                        when (val tryResult = Nudge.relativeZonedTime(relspan.span, start1, smallest, increment, mode)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    } else {
                        // Otherwise, rounding is the same as civil datetime.
                        val relativeEnd1 = end1.zoned.timestamp().asNanosecondRanged()
                        when (val tryResult = Nudge.relativeInvariant(relspan.span, relativeEnd1.rinto(), smallest, largest, increment, mode)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
                    }
                }
            }
        return nudge.bubble(relspan, smallest, largest)
    }
}

/**
 * A balanced span between a range of civil or zoned datetimes.
 *
 * The span is always balanced up to a certain unit as given to
 * `RelativeSpanKind.intoRelativeSpan`.
 */
public open class RelativeSpan(
    public var span: Span,
    public var kind: RelativeSpanKind,
) {
    public open fun clone(): RelativeSpan = RelativeSpan(span, kind)

    public companion object
}

/**
 * A civil or zoned datetime range of time.
 */
public sealed class RelativeSpanKind {
    public data class Civil(public var start: RelativeCivil, public var end: RelativeCivil) : RelativeSpanKind()
    public data class Zoned(public var start: RelativeZoned, public var end: RelativeZoned) : RelativeSpanKind()

    /**
     * Create a balanced `RelativeSpan` from this range of time.
     *
     * # Errors
     *
     * This returns an error when the span in this range cannot be
     * represented. In general, this only occurs when asking for largest units
     * of `Unit.Nanosecond` *and* when the span is too big to fit into a
     * 64-bit nanosecond count.
     */
    public open fun intoRelativeSpan(largest: Unit): Result<RelativeSpan, Error> {
        val span =
            when (this) {
                is RelativeSpanKind.Civil -> {
                    val start = (this as RelativeSpanKind.Civil).start
                    val end = (this as RelativeSpanKind.Civil).end
                    when (val tryResult = start.datetime.until(Pair(largest, end.datetime)).withContext({
                        err("failed to get span between {start} and {end} with largest unit as {unit}", start = start.datetime, end = end.datetime, unit = largest.plural())
                    })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<RelativeSpan, Error>(tryResult.errValue()) }
                }
                is RelativeSpanKind.Zoned -> {
                    val start1 = (this as RelativeSpanKind.Zoned).start
                    val end1 = (this as RelativeSpanKind.Zoned).end
                    when (val tryResult = start1.zoned.until(Pair(largest, end1.zoned)).withContext({
                        err("failed to get span between {start} and {end} with largest unit as {unit}", start1 = start1.zoned, end1 = end1.zoned, unit = largest.plural())
                    })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<RelativeSpan, Error>(tryResult.errValue()) }
                }
            }
        return Result.Ok<RelativeSpan, Error>(RelativeSpan(span = span, kind = this))
    }
}

/**
 * A wrapper around a civil datetime and a timestamp corresponding to that
 * civil datetime in UTC.
 *
 * Haphazardly interpreting a civil datetime in UTC is an odd and *usually*
 * incorrect thing to do. But the way we use it here is basically just to give
 * it an "anchoring" point such that we can represent it using a single
 * integer for rounding purposes. It is only used in a context *relative* to
 * another civil datetime interpreted in UTC. In this fashion, the selection
 * of UTC specifically doesn't really matter. We could use any time zone.
 * (Although, it must be a time zone without any transitions, otherwise we
 * could wind up with time zone aware results in a context where that would
 * be unexpected since this is civil time.)
 */
public open class RelativeCivil(
    public var datetime: DateTime,
    public var timestamp: Timestamp,
) {
    public open fun clone(): RelativeCivil = RelativeCivil(datetime, timestamp)

    /**
     * Returns the result of [DateTime.checkedAdd].
     *
     * # Errors
     *
     * Returns an error in the same cases as `DateTime.checkedAdd`. That is,
     * when adding the span to this zoned datetime would overflow.
     *
     * This also returns an error if the resulting datetime could not be
     * converted to a timestamp in UTC. This only occurs near the minimum and
     * maximum datetime values.
     */
    public open fun checkedAdd(span: Span): Result<RelativeCivil, Error> {
        val datetime =
            when (val tryResult = this.datetime.checkedAdd(span).withContext({
                err("failed to add {span} to {dt}", dt = this.datetime)
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<RelativeCivil, Error>(tryResult.errValue()) }
        val timestamp =
            when (val tryResult = datetime.toZoned(TimeZone.UTC).withContext({
                err("failed to convert {datetime} to timestamp")
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<RelativeCivil, Error>(tryResult.errValue()) }.timestamp()
        return Result.Ok<RelativeCivil, Error>(RelativeCivil(datetime = datetime, timestamp = timestamp))
    }

    /**
     * Returns the result of [DateTime.checkedAdd] with an absolute
     * duration.
     *
     * # Errors
     *
     * Returns an error in the same cases as `DateTime.checkedAdd`. That is,
     * when adding the span to this zoned datetime would overflow.
     *
     * This also returns an error if the resulting datetime could not be
     * converted to a timestamp in UTC. This only occurs near the minimum and
     * maximum datetime values.
     */
    public open fun checkedAddDuration(duration: SignedDuration): Result<RelativeCivil, Error> {
        val datetime =
            when (val tryResult = this.datetime.checkedAdd(duration).withContext({
                err("failed to add {duration:?} to {dt}", dt = this.datetime)
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<RelativeCivil, Error>(tryResult.errValue()) }
        val timestamp =
            when (val tryResult = datetime.toZoned(TimeZone.UTC).withContext({
                err("failed to convert {datetime} to timestamp")
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<RelativeCivil, Error>(tryResult.errValue()) }.timestamp()
        return Result.Ok<RelativeCivil, Error>(RelativeCivil(datetime = datetime, timestamp = timestamp))
    }

    /**
     * Returns the result of [DateTime.until].
     *
     * # Errors
     *
     * Returns an error in the same cases as `DateTime.until`. That is, when
     * the span for the given largest unit cannot be represented. This can
     * generally only happen when `largest` is `Unit.Nanosecond` and the span
     * cannot be represented as a 64-bit integer of nanoseconds.
     */
    public open fun until(largest: Unit, other: RelativeCivil): Result<Span, Error> =
        this.datetime.until(Pair(largest, other.datetime)).withContext({
            err("failed to get span between {dt1} and {dt2} with largest unit as {unit}", unit = largest.plural(), dt1 = this.datetime, dt2 = other.datetime)
        })

    public companion object {
        /**
         * Creates a new relative wrapper around the given civil datetime.
         *
         * This wrapper bundles a timestamp for the given datetime by interpreting
         * it as being in UTC. This is an "odd" thing to do, but it's only used
         * in the context of determining the length of time between two civil
         * datetimes. So technically, any time zone without transitions could be
         * used.
         *
         * # Errors
         *
         * This returns an error if the datetime could not be converted to a
         * timestamp. This only occurs near the minimum and maximum civil datetime
         * values.
         */
        public fun new(datetime: DateTime): Result<RelativeCivil, Error> {
            val timestamp =
                when (val tryResult = datetime.toZoned(TimeZone.UTC).withContext({
                    err("failed to convert {datetime} to timestamp")
                })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<RelativeCivil, Error>(tryResult.errValue()) }.timestamp()
            return Result.Ok<RelativeCivil, Error>(RelativeCivil(datetime = datetime, timestamp = timestamp))
        }
    }
}

/**
 * A simple wrapper around a possibly borrowed `Zoned`.
 */
public open class RelativeZoned internal constructor(
    zonedCtorArg: DumbCow<Zoned>,
) {
    public var zoned: DumbCow<Zoned> = zonedCtorArg
        internal set

    public open fun clone(): RelativeZoned = RelativeZoned(zoned)

    /**
     * Returns the result of [Zoned.checkedAdd].
     *
     * # Errors
     *
     * Returns an error in the same cases as `Zoned.checkedAdd`. That is,
     * when adding the span to this zoned datetime would overflow.
     */
    public open fun checkedAdd(span: Span): Result<RelativeZoned, Error> {
        val zoned =
            when (val tryResult = this.zoned.checkedAdd(span).withContext({
                err("failed to add {span} to {zoned}", zoned = this.zoned)
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<RelativeZoned, Error>(tryResult.errValue()) }
        return Result.Ok<RelativeZoned, Error>(RelativeZoned(zoned = DumbCow.Owned(zoned)))
    }

    /**
     * Returns the result of [Zoned.checkedAdd] with an absolute duration.
     *
     * # Errors
     *
     * Returns an error in the same cases as `Zoned.checkedAdd`. That is,
     * when adding the span to this zoned datetime would overflow.
     */
    public open fun checkedAddDuration(duration: SignedDuration): Result<RelativeZoned, Error> {
        val zoned =
            when (val tryResult = this.zoned.checkedAdd(duration).withContext({
                err("failed to add {duration:?} to {zoned}", zoned = this.zoned)
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<RelativeZoned, Error>(tryResult.errValue()) }
        return Result.Ok<RelativeZoned, Error>(RelativeZoned(zoned = DumbCow.Owned(zoned)))
    }

    /**
     * Returns the result of [Zoned.until].
     *
     * # Errors
     *
     * Returns an error in the same cases as `Zoned.until`. That is, when
     * the span for the given largest unit cannot be represented. This can
     * generally only happen when `largest` is `Unit.Nanosecond` and the span
     * cannot be represented as a 64-bit integer of nanoseconds.
     */
    public open fun until(largest: Unit, other: RelativeZoned): Result<Span, Error> =
        this.zoned.until(Pair(largest, other.zoned)).withContext({
            err("failed to get span between {zdt1} and {zdt2} with largest unit as {unit}", unit = largest.plural(), zdt1 = this.zoned, zdt2 = other.zoned)
        })

    public companion object {
        public operator fun invoke(
            zoned: DumbCow<Zoned>,
        ): RelativeZoned = RelativeZoned(
            zonedCtorArg = zoned,
        )
    }
}

// The code below is the "core" rounding logic for spans. It was greatly
// inspired by this gist[1] and the fullcalendar Temporal polyfill[2]. In
// particular, the algorithm implemented below is a major simplification from
// how Temporal used to work[3]. Parts of it are still in rough and unclear
// shape IMO.
//
// [1]: https://gist.github.com/arshaw/36d3152c21482bcb78ea2c69591b20e0
// [2]: https://github.com/fullcalendar/temporal-polyfill
// [3]: https://github.com/tc39/proposal-temporal/issues/2792

/**
 * The result of a span rounding strategy. There are three:
 *
 * * Rounding spans relative to civil datetimes using only invariant
 * units (days or less). This is achieved by converting the span to a simple
 * integer number of nanoseconds and then rounding that.
 * * Rounding spans relative to either a civil datetime or a zoned datetime
 * where rounding might involve changing non-uniform units. That is, when
 * the smallest unit is greater than days for civil datetimes and greater
 * than hours for zoned datetimes.
 * * Rounding spans relative to a zoned datetime whose smallest unit is
 * less than days.
 *
 * Each of these might produce a bottom heavy span that needs to be
 * re-balanced. This type represents that result via one of three constructors
 * corresponding to each of the above strategies, and then provides a routine
 * for rebalancing via "bubbling."
 */
public open class Nudge(
    /**
     * A possibly bottom heavy rounded span.
     */
    public var span: Span,
    /**
     * The nanosecond timestamp corresponding to `relative + span`, where
     * `span` is the (possibly bottom heavy) rounded span.
     */
    public var roundedRelativeEnd: NoUnits128,
    /**
     * Whether rounding may have created a bottom heavy span such that a
     * calendar unit might need to be incremented after re-balancing smaller
     * units.
     */
    public var grewBigUnit: Boolean,
) {
    /**
     * This "bubbles" up the units in a potentially "bottom heavy" span to
     * larger units. For example, P1m50d relative to March 1 is bottom heavy.
     * This routine will bubble the days up to months to get P2m19d.
     *
     * # Errors
     *
     * This routine fails if any arithmetic on the individual units fails, or
     * when span arithmetic on the relative datetime given fails.
     */
    public open fun bubble(relative: RelativeSpan, smallest: Unit, largest: Unit): Result<Span, Error> {
        if (!this.grewBigUnit || smallest == Unit.Week) {
            return Result.Ok<Span, Error>(this.span)
        }
        val smallest1 = smallest.max(Unit.Day)
        var balanced = this.span
        val sign = balanced.getSignRanged()
        var unit = smallest1
        while (true) {
            val matchVal = unit.next()
            if (matchVal == null) break
            val u = matchVal
            unit = u
            if (unit > largest) {
                break
            }
            // We only bubble smaller units up into weeks when the largest unit
            // is explicitly set to weeks. Otherwise, we leave it as-is.
            if (unit == Unit.Week && largest != Unit.Week) {
                continue
            }
            val spanStart = balanced.withoutLower(unit)
            val newUnits =
                when (val tryResult = spanStart.getUnitsRanged(unit).tryCheckedAdd("bubble-units", sign).withContext({
                    err("failed to add sign {sign} to {unit} value {value}", unit = unit.plural(), value = spanStart.getUnitsRanged(unit))
                })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
            val spanEnd =
                when (val tryResult = spanStart.tryUnitsRanged(unit, newUnits).withContext({
                    err("failed to set {unit} to value {new_units} on span {span_start}", unit = unit.plural())
                })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }
            val threshold =
                when (val matchVal1 = relative.kind) {
                    is RelativeSpanKind.Civil -> {
                        val start = matchVal1.start
                        when (val tryResult = start.checkedAdd(spanEnd)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }.timestamp
                    }
                    is RelativeSpanKind.Zoned -> {
                        val start1 = matchVal1.start
                        when (val tryResult = start1.checkedAdd(spanEnd)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Span, Error>(tryResult.errValue()) }.zoned.timestamp()
                    }
                }
            val beyond = this.roundedRelativeEnd - threshold.asNanosecondRanged()
            if (beyond == 0 || beyond.signum() == sign) {
                balanced = spanEnd
            } else {
                break
            }
        }
        return Result.Ok<Span, Error>(balanced)
    }

    public companion object {
        /**
         * Performs rounding on the given span limited to invariant units.
         *
         * For civil datetimes, this means the smallest unit must be days or less,
         * but the largest unit can be bigger. For zoned datetimes, this means
         * that *both* the largest and smallest unit must be hours or less. This
         * is because zoned datetimes with rounding that can spill up to days
         * requires special handling.
         *
         * It works by converting the span to a single integer number of
         * nanoseconds, rounding it and then converting back to a span.
         */
        public fun relativeInvariant(balanced: Span, relativeEnd: NoUnits128, smallest: Unit, largest: Unit, increment: NoUnits128, mode: RoundMode): Result<Nudge, Error> {
            // Ensures this is only called when rounding invariant units.
            check(smallest <= Unit.Week)
            val sign = balanced.getSignRanged()
            val balancedNanos = balanced.toInvariantNanoseconds()
            val roundedNanos = mode.roundByUnitInNanoseconds(balancedNanos, smallest, increment)
            val span =
                when (val tryResult = Span.fromInvariantNanoseconds(largest, roundedNanos).withContext({
                    err("failed to convert rounded nanoseconds {rounded_nanos} to span for largest unit as {unit}", unit = largest.plural())
                })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Nudge, Error>(tryResult.errValue()) }.yearsRanged(balanced.getYearsRanged()).monthsRanged(balanced.getMonthsRanged()).weeksRanged(balanced.getWeeksRanged())
            val diffNanos = roundedNanos - balancedNanos
            val diffDays = roundedNanos.divCeil(NANOS_PER_CIVIL_DAY) - balancedNanos.divCeil(NANOS_PER_CIVIL_DAY)
            val grewBigUnit = diffDays.signum() == sign
            val roundedRelativeEnd = relativeEnd + diffNanos
            return Result.Ok<Nudge, Error>(Nudge(span = span, roundedRelativeEnd = roundedRelativeEnd, grewBigUnit = grewBigUnit))
        }

        /**
         * Performs rounding on the given span where the smallest unit configured
         * implies that rounding will cover calendar or "non-uniform" units. (That
         * is, units whose length can change based on the relative datetime.)
         */
        public fun relativeCalendar(balanced: Span, relativeStart: Relative, relativeEnd: Relative, smallest: Unit, increment: NoUnits128, mode: RoundMode): Result<Nudge, Error> {
            check(smallest >= Unit.Day)
            val sign = balanced.getSignRanged()
            val truncated = increment * balanced.getUnitsRanged(smallest).divCeil(increment)
            val span =
                when (val tryResult = balanced.withoutLower(smallest).tryUnitsRanged(smallest, truncated).withContext({
                    err("failed to set {unit} to {truncated} on span {balanced}", unit = smallest.singular())
                })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Nudge, Error>(tryResult.errValue()) }
            val (relative0, relative1) = when (val tryResult = clampRelativeSpan(relativeStart, span, smallest, when (val tryResult = when (val tryResult = NoUnits.tryRfrom("increment", increment)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Nudge, Error>(tryResult.errValue()) }.tryCheckedMul("signed increment", sign)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Nudge, Error>(tryResult.errValue()) })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Nudge, Error>(tryResult.errValue()) }
            // Note: This is brutal. This is the only non-optional floating point
            // used so far in Jiff. We do expose floating point for things like
            // `Span.total`, but that's optional and not a core part of Jiff's
            // functionality. This is in the core part of Jiff's span rounding...
            val denom = (relative1 - relative0).get().toDouble()
            val numer = (relativeEnd.toNanosecond() - relative0).get().toDouble()
            val exact = (truncated.get().toDouble()) + (numer / denom) * (sign.get().toDouble()) * (increment.get().toDouble())
            val rounded = mode.roundFloat(exact, increment)
            val grewBigUnit = ((rounded.get().toDouble()) - exact).signum() == (sign.get().toDouble())
            val span1 =
                when (val tryResult = span.tryUnitsRanged(smallest, rounded).withContext({
                    err("failed to set {unit} to {truncated} on span {span}", unit = smallest.singular())
                })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Nudge, Error>(tryResult.errValue()) }
            val roundedRelativeEnd =
                if (grewBigUnit) {
                    relative1
                } else {
                    relative0
                }
            return Result.Ok<Nudge, Error>(Nudge(span = span1, roundedRelativeEnd = roundedRelativeEnd, grewBigUnit = grewBigUnit))
        }

        /**
         * Performs rounding on the given span where the smallest unit is hours
         * or less *and* the relative datetime is time zone aware.
         */
        public fun relativeZonedTime(balanced: Span, relativeStart: RelativeZoned, smallest: Unit, increment: NoUnits128, mode: RoundMode): Result<Nudge, Error> {
            val sign = balanced.getSignRanged()
            val timeNanos = balanced.onlyLower(Unit.Day).toInvariantNanoseconds()
            var roundedTimeNanos = mode.roundByUnitInNanoseconds(timeNanos, smallest, increment)
            val (relative0, relative1) = when (val tryResult = clampRelativeSpan(Relative.Zoned(relativeStart.clone()), balanced.withoutLower(Unit.Day), Unit.Day, sign.rinto())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Nudge, Error>(tryResult.errValue()) }
            val dayNanos = relative1 - relative0
            val beyondDayNanos = roundedTimeNanos - dayNanos
            var dayDelta = NoUnits.N(0)
            val roundedRelativeEnd =
                if (beyondDayNanos == 0 || beyondDayNanos.signum() == sign) {
                    dayDelta += C(1)
                    roundedTimeNanos = mode.roundByUnitInNanoseconds(beyondDayNanos, smallest, increment)
                    relative1 + roundedTimeNanos
                } else {
                    relative0 + roundedTimeNanos
                }
            val span =
                when (val tryResult = Span.fromInvariantNanoseconds(Unit.Hour, roundedTimeNanos).withContext({
                    err("failed to convert rounded nanoseconds {rounded_time_nanos} to span for largest unit as {unit}", unit = Unit.Hour.plural())
                })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Nudge, Error>(tryResult.errValue()) }.yearsRanged(balanced.getYearsRanged()).monthsRanged(balanced.getMonthsRanged()).weeksRanged(balanced.getWeeksRanged()).daysRanged(balanced.getDaysRanged() + dayDelta)
            val grewBigUnit = dayDelta != 0
            return Result.Ok<Nudge, Error>(Nudge(span = span, roundedRelativeEnd = roundedRelativeEnd, grewBigUnit = grewBigUnit))
        }
    }
}

/**
 * Rounds a span consisting of only invariant units.
 *
 * This only applies when the max of the units in the span being rounded,
 * the largest configured unit and the smallest configured unit are all
 * invariant. That is, days or lower for spans without a relative datetime or
 * a relative civil datetime, and hours or lower for spans with a relative
 * zoned datetime.
 *
 * All we do here is convert the span to an integer number of nanoseconds,
 * round that and then convert back. There aren't any tricky corner cases to
 * consider here.
 */
public fun roundSpanInvariant(span: Span, smallest: Unit, largest: Unit, increment: NoUnits128, mode: RoundMode): Result<Span, Error> {
    check(smallest <= Unit.Week)
    check(largest <= Unit.Week)
    val nanos = span.toInvariantNanoseconds()
    val rounded = mode.roundByUnitInNanoseconds(nanos, smallest, increment)
    return Span.fromInvariantNanoseconds(largest, rounded).withContext({
        err("failed to convert rounded nanoseconds {rounded} to span for largest unit as {unit}", unit = largest.plural())
    })
}

/**
 * Returns the nanosecond timestamps of `relative + span` and `relative +
 * (amount of unit) + span`.
 *
 * This is useful for determining the actual length, in nanoseconds, of some
 * unit amount (usually a single unit). Usually, this is called with a span
 * whose units lower than `unit` are zeroed out and with an `amount` that
 * is `- 1` or `1` or `0`. So for example, if `unit` were `Unit.Day`, then
 * you'd get back two nanosecond timestamps relative to the relative datetime
 * given that start exactly "one day" apart. (Which might be different than 24
 * hours, depending on the time zone.)
 *
 * # Errors
 *
 * This returns an error if adding the units overflows, or if doing the span
 * arithmetic on `relative` overflows.
 */
public fun clampRelativeSpan(relative: Relative, span: Span, unit: Unit, amount: NoUnits): Result<Pair<NoUnits128, NoUnits128>, Error> {
    val amount1 =
        when (val tryResult = span.getUnitsRanged(unit).tryCheckedAdd("clamp-units", amount).withContext({
            err("failed to add {amount} to {unit} value {value} on span {span}", unit = unit.plural(), value = span.getUnitsRanged(unit))
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Pair<NoUnits128, NoUnits128>, Error>(tryResult.errValue()) }
    val spanAmount =
        when (val tryResult = span.tryUnitsRanged(unit, amount1).withContext({
            err("failed to set {unit} unit to {amount} on span {span}", unit = unit.plural())
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Pair<NoUnits128, NoUnits128>, Error>(tryResult.errValue()) }
    val relative0 = when (val tryResult = relative.checkedAdd(span)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Pair<NoUnits128, NoUnits128>, Error>(tryResult.errValue()) }.toNanosecond()
    val relative1 = when (val tryResult = relative.checkedAdd(spanAmount)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Pair<NoUnits128, NoUnits128>, Error>(tryResult.errValue()) }.toNanosecond()
    return Result.Ok<Pair<NoUnits128, NoUnits128>, Error>(Pair(relative0, relative1))
}

/**
 * A common parsing function that works in bytes.
 *
 * Specifically, this parses either an ISO 8601 duration into a `Span` or
 * a "friendly" duration into a `Span`. It also tries to give decent error
 * messages.
 *
 * This works because the friendly and ISO 8601 formats have non-overlapping
 * prefixes. Both can start with a `+` or `-`, but aside from that, an ISO
 * 8601 duration _always_ has to start with a `P` or `p`. We can utilize this
 * property to very quickly determine how to parse the input. We just need to
 * handle the possibly ambiguous case with a leading sign a little carefully
 * in order to ensure good error messages.
 *
 * (We do the same thing for `SignedDuration`.)
 */
public fun parseIsoOrFriendly(bytes: List<UByte>): Result<Span, Error> {
    if (bytes.isEmpty()) {
        return Result.Err<Span, Error>(err("an empty string is not a valid `Span`, expected either a ISO 8601 or Jiff's 'friendly' format"))
    }
    var first = bytes[0]
    if (first == 43u.toUByte() || first == 45u.toUByte()) {
        if (bytes.size == 1) {
            return Result.Err<Span, Error>(err("found nothing after sign `{sign}`, which is not a valid `Span`, expected either a ISO 8601 or Jiff's 'friendly' format", sign = io.github.kotlinmania.jiff.util.escape.Byte(first)))
        }
        first = bytes[1]
    }
    return if (first == 80u.toUByte() || first == 112u.toUByte()) {
        DEFAULT_SPAN_PARSER.parseSpan(bytes)
    } else {
        io.github.kotlinmania.jiff.fmt.friendly.DEFAULT_SPAN_PARSER.parseSpan(bytes)
    }
}

public fun requiresRelativeDateErr(unit: Unit): Result<kotlin.Unit, Error> {
    if (unit.isVariable()) {
        return Result.Err<kotlin.Unit, Error>(if (when (unit) {
            Unit.Week, Unit.Day -> true
            else -> false
        }) {
            err("using unit '{unit}' in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo::days_are_24_hours()` is used to indicate invariant 24-hour days, but neither were provided", unit = unit.singular())
        } else {
            err("using unit '{unit}' in a span or configuration requires that a relative reference time be given, but none was provided", unit = unit.singular())
        })
    }
    return Result.Ok<kotlin.Unit, Error>(Unit)
}
