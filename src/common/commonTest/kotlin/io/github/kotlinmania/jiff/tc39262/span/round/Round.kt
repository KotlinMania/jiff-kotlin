// port-lint: tests tests/tc39_262/span/round.rs
package io.github.kotlinmania.jiff.tc39262.span.round

import io.github.kotlinmania.jiff.tc39262.Result
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

public val MAX_SPAN_SECONDS: Long = 631107417600L

public val DAY24: SpanRelativeTo = SpanRelativeTo.daysAre24Hours()

public fun mk(units: LongArray, n: Int = 0): Span {
    check(n <= 10)
    return Span.new().years((units.getOrNull(0) ?: 0)).months((units.getOrNull(1) ?: 0)).weeks((units.getOrNull(2) ?: 0)).days((units.getOrNull(3) ?: 0)).hours((units.getOrNull(4) ?: 0)).minutes((units.getOrNull(5) ?: 0)).seconds((units.getOrNull(6) ?: 0)).milliseconds((units.getOrNull(7) ?: 0)).microseconds((units.getOrNull(8) ?: 0)).nanoseconds((units.getOrNull(9) ?: 0))
}

public class RoundTests {
    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/balance-negative-result.js
     */
    @kotlin.test.Test
    public fun balanceNegativeResult(): Result {
        val span1 = -60.hours()
        val span2 = when (val tryResult = span1.round(SpanRound.new().largest(Unit.Day).daysAre24Hours())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(span2.fieldwise() == -2.days().hours(12).fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/balance-subseconds.js
     */
    @kotlin.test.Test
    public fun balanceSubseconds(): Result {
        val span1 = 999.milliseconds().microseconds(999999).nanoseconds(999999999)
        val span2 = when (val tryResult = span1.round(SpanRound.new().largest(Unit.Second))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(span2.fieldwise() == 2.seconds().milliseconds(998).microseconds(998).nanoseconds(999).fieldwise())
        }
        val span11 = -999.milliseconds().microseconds(999999).nanoseconds(999999999)
        val span21 = when (val tryResult = span11.round(SpanRound.new().largest(Unit.Second))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(span21.fieldwise() == -2.seconds().milliseconds(998).microseconds(998).nanoseconds(999).fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/calendar-possibly-required.js
     */
    @kotlin.test.Test
    public fun calendarPossiblyRequired(): Result {
        val d = date(2021, 12, 15)
        val relativeYears = SpanRound.new().largest(Unit.Year).relative(d)
        val relativeMonths = SpanRound.new().largest(Unit.Month).relative(d)
        val relativeWeeks = SpanRound.new().largest(Unit.Week).relative(d)
        val relativeDays = SpanRound.new().largest(Unit.Day).relative(d)
        val sp = 1.year()
        assertSnapshot(sp.round(Unit.Hour).unwrapErr(), "error with largest unit in span to be rounded: using unit 'year' in a span or configuration requires that a relative reference time be given, but none was provided")
        run {
            check(when (val tryResult = sp.round(relativeYears)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.year().fieldwise())
        }
        run {
            check(when (val tryResult = sp.round(relativeMonths)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 12.months().fieldwise())
        }
        run {
            check(when (val tryResult = sp.round(relativeWeeks)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 52.weeks().days(1).fieldwise())
        }
        run {
            check(when (val tryResult = sp.round(relativeDays)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 365.days().fieldwise())
        }
        val sp1 = 12.months()
        assertSnapshot(sp1.round(Unit.Hour).unwrapErr(), "error with largest unit in span to be rounded: using unit 'month' in a span or configuration requires that a relative reference time be given, but none was provided")
        run {
            check(when (val tryResult = sp1.round(relativeYears)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.year().fieldwise())
        }
        run {
            check(when (val tryResult = sp1.round(relativeMonths)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 12.months().fieldwise())
        }
        run {
            check(when (val tryResult = sp1.round(relativeWeeks)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 52.weeks().days(1).fieldwise())
        }
        run {
            check(when (val tryResult = sp1.round(relativeDays)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 365.days().fieldwise())
        }
        val sp2 = 5.weeks()
        assertSnapshot(sp2.round(Unit.Hour).unwrapErr(), "error with largest unit in span to be rounded: using unit 'week' in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo::days_are_24_hours()` is used to indicate invariant 24-hour days, but neither were provided")
        run {
            check(when (val tryResult = sp2.round(relativeYears)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.month().days(4).fieldwise())
        }
        run {
            check(when (val tryResult = sp2.round(relativeMonths)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.month().days(4).fieldwise())
        }
        run {
            check(when (val tryResult = sp2.round(relativeWeeks)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 5.weeks().fieldwise())
        }
        run {
            check(when (val tryResult = sp2.round(relativeDays)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 35.days().fieldwise())
        }
        val sp3 = 42.days()
        // We differ from Temporal in that we require opt-in for 24-hour days.
        assertSnapshot(sp3.round(Unit.Hour).unwrapErr(), "error with largest unit in span to be rounded: using unit 'day' in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo::days_are_24_hours()` is used to indicate invariant 24-hour days, but neither were provided")
        run {
            check(when (val tryResult = sp3.round(relativeYears)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.month().days(11).fieldwise())
        }
        run {
            check(when (val tryResult = sp3.round(relativeMonths)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.month().days(11).fieldwise())
        }
        run {
            check(when (val tryResult = sp3.round(relativeWeeks)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 6.weeks().fieldwise())
        }
        run {
            check(when (val tryResult = sp3.round(relativeDays)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 42.days().fieldwise())
        }
        run {
            check(when (val tryResult = sp3.round(SpanRound.new().largest(Unit.Day).relative(DAY24))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 42.days().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/dst-balancing-result.js
     */
    @kotlin.test.Test
    public fun dstBalancingResult(): Result {
        if (db().isDefinitivelyEmpty()) {
            return RustResult.Ok(Unit)
        }
        val sp = 1.year().hours(24)
        val zdt = when (val tryResult = "1999-10-29T01-07[America/Los_Angeles]".parse<Zoned>()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val result = when (val tryResult = sp.round(SpanRound.new().largest(Unit.Year).relative(zdt))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result.fieldwise() == 1.year().hours(24).fieldwise())
        }
        // Added my own test here using a shorter duration since we use an
        // actual time zone for testing, where as Temporal uses a "dummy" time
        // zone with only one forward and one backward transition in the year 2000.
        // But with real TZ data, a span of 1 year will pretty much always cover
        // a DST backward transition.
        val sp1 = 1.month().hours(24)
        val zdt1 = when (val tryResult = "2000-09-29T01-07[America/Los_Angeles]".parse<Zoned>()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val result1 = when (val tryResult = sp1.round(SpanRound.new().largest(Unit.Year).relative(zdt1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result1.fieldwise() == 1.month().hours(24).fieldwise())
        }
        // Try one month earlier, and we balance up to 1 day.
        val sp2 = 1.month().hours(24)
        val zdt2 = when (val tryResult = "2000-08-29T01-07[America/Los_Angeles]".parse<Zoned>()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val result2 = when (val tryResult = sp2.round(SpanRound.new().largest(Unit.Year).relative(zdt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result2.fieldwise() == 1.month().days(1).fieldwise())
        }
        val sp3 = 24.hours().nanoseconds(5)
        val zdt3 = when (val tryResult = "2000-10-29T00-07[America/Los_Angeles]".parse<Zoned>()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val result3 = when (val tryResult = sp3.round(SpanRound.new().largest(Unit.Day).smallest(Unit.Minute).mode(RoundMode.Expand).increment(30).relative(zdt3))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result3.fieldwise() == 24.hours().minutes(30).fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/dst-rounding-result.js
     */
    @kotlin.test.Test
    public fun dstRoundingResult(): Result {
        if (db().isDefinitivelyEmpty()) {
            return RustResult.Ok(Unit)
        }
        val sp = 1.month().days(15).hours(11).minutes(30)
        val zdt = when (val tryResult = "2000-02-18T02-08[America/Los_Angeles]".parse<Zoned>()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val result = when (val tryResult = sp.round(SpanRound.new().smallest(Unit.Month).relative(zdt))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result.fieldwise() == 2.months().fieldwise())
        }
        val sp1 = 1.month().days(15).minutes(30)
        val zdt1 = when (val tryResult = "2000-03-02T02-08[America/Los_Angeles]".parse<Zoned>()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val result1 = when (val tryResult = sp1.round(SpanRound.new().smallest(Unit.Month).relative(zdt1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result1.fieldwise() == 2.months().fieldwise())
        }
        val result2 = when (val tryResult = sp1.round(SpanRound.new().smallest(Unit.Month).mode(RoundMode.HalfTrunc).relative(zdt1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result2.fieldwise() == 1.month().fieldwise())
        }
        val sp2 = 11.hours().minutes(30)
        val zdt2 = when (val tryResult = "2000-04-02T00:00:00[America/Los_Angeles]".parse<Zoned>()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val result3 = when (val tryResult = sp2.round(SpanRound.new().smallest(Unit.Day).relative(zdt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result3.fieldwise() == 1.day().fieldwise())
        }
        val result4 = when (val tryResult = sp2.round(SpanRound.new().smallest(Unit.Day).mode(RoundMode.HalfTrunc).relative(zdt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result4.fieldwise() == 0.days().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/duration-out-of-range-added-to-relativeto.js
     */
    @kotlin.test.Test
    public fun durationOutOfRangeAddedToRelative(): Result {
        val d = date(2000, 1, 1)
        val sp = 2000000.days().hours(170000000)
        val relative = SpanRound.new().relative(d)
        assertSnapshot(sp.round(relative.smallest(Unit.Year)).unwrapErr(), "failed to add P2000000DT170000000H to 2000-01-01T00:00:00: failed to add overflowing span, P7083333D, from adding PT170000000H to 00:00:00, to 7475-10-25: parameter 'days' with value 7083333 is not in the required range of -4371587..=2932896")
        val sp1 = -2000000.days().hours(170000000)
        val relative1 = SpanRound.new().relative(d)
        assertSnapshot(sp1.round(relative1.smallest(Unit.Year)).unwrapErr(), "failed to add -P2000000DT170000000H to 2000-01-01T00:00:00: failed to add overflowing span, -P7083334D, from adding -PT170000000H to 00:00:00, to -003476-03-09: parameter 'days' with value -7083334 is not in the required range of -4371587..=2932896")
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/february-leap-year.js
     */
    @kotlin.test.Test
    public fun februaryLeapYear(): Result {
        val d = date(1972, 3, 1)
        val options = SpanRound.new().largest(Unit.Year).relative(d)
        val sp = 3.years().months(11).days(27)
        val result = when (val tryResult = sp.round(options)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result.fieldwise() == 3.years().months(11).days(27).fieldwise())
        }
        val sp1 = 3.years().months(11).days(28)
        val result1 = when (val tryResult = sp1.round(options)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result1.fieldwise() == 3.years().months(11).days(28).fieldwise())
        }
        val sp2 = 3.years().months(11).days(29)
        val result2 = when (val tryResult = sp2.round(options)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result2.fieldwise() == 4.years().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/largestunit-correct-rebalancing.js
     */
    @kotlin.test.Test
    public fun largestunitCorrectRebalancing(): Result {
        val days: Long = 100L
        val d = date(2023, 2, 21)
        val options = SpanRound.new().largest(Unit.Month).relative(d)
        val sp = Span.new().days(days)
        run {
            check(when (val tryResult = sp.round(options)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 3.months().days(11).fieldwise())
        }
        val sp1 = Span.new().hours(days * 24L)
        run {
            check(when (val tryResult = sp1.round(options)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 3.months().days(11).fieldwise())
        }
        val sp2 = Span.new().minutes(days * 24L * 60L)
        run {
            check(when (val tryResult = sp2.round(options)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 3.months().days(11).fieldwise())
        }
        val sp3 = Span.new().seconds(days * 24L * 60L * 60L)
        run {
            check(when (val tryResult = sp3.round(options)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 3.months().days(11).fieldwise())
        }
        val sp4 = Span.new().milliseconds(days * 24L * 60L * 60L * 1000L)
        run {
            check(when (val tryResult = sp4.round(options)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 3.months().days(11).fieldwise())
        }
        val sp5 = Span.new().microseconds(days * 24L * 60L * 60L * 1000000L)
        run {
            check(when (val tryResult = sp5.round(options)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 3.months().days(11).fieldwise())
        }
        val sp6 = Span.new().nanoseconds(days * 24L * 60L * 60L * 1000000000L)
        run {
            check(when (val tryResult = sp6.round(options)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 3.months().days(11).fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/largestunit-smallestunit-combinations-relativeto.js
     */
    @kotlin.test.Test
    public fun largestunitSmallestunitCombinationsRelative(): Result {
        val sp = mk(longArrayOf(5L, 5L, 5L, 5L, 5L, 5L, 5L, 5L, 5L, 5L))
        val d = date(2000, 1, 1)
        val zdt = when (val tryResult = date(1972, 1, 1).toZoned(TimeZone.UTC)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val exact: List<Pair<Unit, List<Pair<Unit, Span>>>> = listOf(Pair(Unit.Year, listOf(Pair(Unit.Year, mk(longArrayOf(6L))), Pair(Unit.Month, mk(longArrayOf(5L, 6L))), Pair(Unit.Week, mk(longArrayOf(5L, 6L, 1L))), Pair(Unit.Day, mk(longArrayOf(5L, 6L, 0L, 10L))), Pair(Unit.Hour, mk(longArrayOf(5L, 6L, 0L, 10L, 5L))), Pair(Unit.Minute, mk(longArrayOf(5L, 6L, 0L, 10L, 5L, 5L))), Pair(Unit.Second, mk(longArrayOf(5L, 6L, 0L, 10L, 5L, 5L, 5L))), Pair(Unit.Millisecond, mk(longArrayOf(5L, 6L, 0L, 10L, 5L, 5L, 5L, 5L))), Pair(Unit.Microsecond, mk(longArrayOf(5L, 6L, 0L, 10L, 5L, 5L, 5L, 5L, 5L))), Pair(Unit.Nanosecond, mk(longArrayOf(5L, 6L, 0L, 10L, 5L, 5L, 5L, 5L, 5L, 5L))))), Pair(Unit.Month, listOf(Pair(Unit.Month, mk(longArrayOf(0L, 66L))), Pair(Unit.Week, mk(longArrayOf(0L, 66L, 1L))), Pair(Unit.Day, mk(longArrayOf(0L, 66L, 0L, 10L))), Pair(Unit.Hour, mk(longArrayOf(0L, 66L, 0L, 10L, 5L))), Pair(Unit.Minute, mk(longArrayOf(0L, 66L, 0L, 10L, 5L, 5L))), Pair(Unit.Second, mk(longArrayOf(0L, 66L, 0L, 10L, 5L, 5L, 5L))), Pair(Unit.Millisecond, mk(longArrayOf(0L, 66L, 0L, 10L, 5L, 5L, 5L, 5L))), Pair(Unit.Microsecond, mk(longArrayOf(0L, 66L, 0L, 10L, 5L, 5L, 5L, 5L, 5L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 66L, 0L, 10L, 5L, 5L, 5L, 5L, 5L, 5L))))), Pair(Unit.Week, listOf(Pair(Unit.Week, mk(longArrayOf(0L, 0L, 288L))), Pair(Unit.Day, mk(longArrayOf(0L, 0L, 288L, 2L))), Pair(Unit.Hour, mk(longArrayOf(0L, 0L, 288L, 2L, 5L))), Pair(Unit.Minute, mk(longArrayOf(0L, 0L, 288L, 2L, 5L, 5L))), Pair(Unit.Second, mk(longArrayOf(0L, 0L, 288L, 2L, 5L, 5L, 5L))), Pair(Unit.Millisecond, mk(longArrayOf(0L, 0L, 288L, 2L, 5L, 5L, 5L, 5L))), Pair(Unit.Microsecond, mk(longArrayOf(0L, 0L, 288L, 2L, 5L, 5L, 5L, 5L, 5L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 288L, 2L, 5L, 5L, 5L, 5L, 5L, 5L))))), Pair(Unit.Day, listOf(Pair(Unit.Day, mk(longArrayOf(0L, 0L, 0L, 2018L))), Pair(Unit.Hour, mk(longArrayOf(0L, 0L, 0L, 2018L, 5L))), Pair(Unit.Minute, mk(longArrayOf(0L, 0L, 0L, 2018L, 5L, 5L))), Pair(Unit.Second, mk(longArrayOf(0L, 0L, 0L, 2018L, 5L, 5L, 5L))), Pair(Unit.Millisecond, mk(longArrayOf(0L, 0L, 0L, 2018L, 5L, 5L, 5L, 5L))), Pair(Unit.Microsecond, mk(longArrayOf(0L, 0L, 0L, 2018L, 5L, 5L, 5L, 5L, 5L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 2018L, 5L, 5L, 5L, 5L, 5L, 5L))))), Pair(Unit.Hour, listOf(Pair(Unit.Hour, mk(longArrayOf(0L, 0L, 0L, 0L, 48437L))), Pair(Unit.Minute, mk(longArrayOf(0L, 0L, 0L, 0L, 48437L, 5L))), Pair(Unit.Second, mk(longArrayOf(0L, 0L, 0L, 0L, 48437L, 5L, 5L))), Pair(Unit.Millisecond, mk(longArrayOf(0L, 0L, 0L, 0L, 48437L, 5L, 5L, 5L))), Pair(Unit.Microsecond, mk(longArrayOf(0L, 0L, 0L, 0L, 48437L, 5L, 5L, 5L, 5L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 0L, 48437L, 5L, 5L, 5L, 5L, 5L))))), Pair(Unit.Minute, listOf(Pair(Unit.Minute, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 2906225L))), Pair(Unit.Second, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 2906225L, 5L))), Pair(Unit.Millisecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 2906225L, 5L, 5L))), Pair(Unit.Microsecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 2906225L, 5L, 5L, 5L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 2906225L, 5L, 5L, 5L, 5L))))), Pair(Unit.Second, listOf(Pair(Unit.Second, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 174373505L))), Pair(Unit.Millisecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 174373505L, 5L))), Pair(Unit.Microsecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 174373505L, 5L, 5L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 174373505L, 5L, 5L, 5L))))), Pair(Unit.Millisecond, listOf(Pair(Unit.Millisecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 174373505005L))), Pair(Unit.Microsecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 174373505005L, 5L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 174373505005L, 5L, 5L))))), Pair(Unit.Microsecond, listOf(Pair(Unit.Microsecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 174373505005005L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 174373505005005L, 5L))))), Pair(Unit.Nanosecond, listOf(Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 174373505005005005L))))))
        for ((largest, entry) in exact.iter()) {
            for ((smallest, expected) in entry.iter()) {
                val dates = listOf(SpanRelativeTo.from(d), SpanRelativeTo.from(zdt))
                for (relative in dates) {
                    val result = when (val tryResult = sp.round(SpanRound.new().largest(largest).smallest(smallest).relative(relative))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
                    run {
                        check(result.fieldwise() == expected.fieldwise())
                    }
                }
            }
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/largestunit-smallestunit-combinations.js
     */
    @kotlin.test.Test
    public fun largestunitSmallestunitCombinations(): Result {
        val sp = mk(longArrayOf(0L, 0L, 0L, 5L, 5L, 5L, 5L, 5L, 5L, 5L))
        val exact: List<Pair<Unit, List<Pair<Unit, Span>>>> = listOf(Pair(Unit.Day, listOf(Pair(Unit.Day, mk(longArrayOf(0L, 0L, 0L, 5L))), Pair(Unit.Hour, mk(longArrayOf(0L, 0L, 0L, 5L, 5L))), Pair(Unit.Minute, mk(longArrayOf(0L, 0L, 0L, 5L, 5L, 5L))), Pair(Unit.Second, mk(longArrayOf(0L, 0L, 0L, 5L, 5L, 5L, 5L))), Pair(Unit.Millisecond, mk(longArrayOf(0L, 0L, 0L, 5L, 5L, 5L, 5L, 5L))), Pair(Unit.Microsecond, mk(longArrayOf(0L, 0L, 0L, 5L, 5L, 5L, 5L, 5L, 5L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 5L, 5L, 5L, 5L, 5L, 5L, 5L))))), Pair(Unit.Hour, listOf(Pair(Unit.Hour, mk(longArrayOf(0L, 0L, 0L, 0L, 125L))), Pair(Unit.Minute, mk(longArrayOf(0L, 0L, 0L, 0L, 125L, 5L))), Pair(Unit.Second, mk(longArrayOf(0L, 0L, 0L, 0L, 125L, 5L, 5L))), Pair(Unit.Millisecond, mk(longArrayOf(0L, 0L, 0L, 0L, 125L, 5L, 5L, 5L))), Pair(Unit.Microsecond, mk(longArrayOf(0L, 0L, 0L, 0L, 125L, 5L, 5L, 5L, 5L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 0L, 125L, 5L, 5L, 5L, 5L, 5L))))), Pair(Unit.Minute, listOf(Pair(Unit.Minute, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 7505L))), Pair(Unit.Second, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 7505L, 5L))), Pair(Unit.Millisecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 7505L, 5L, 5L))), Pair(Unit.Microsecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 7505L, 5L, 5L, 5L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 7505L, 5L, 5L, 5L, 5L))))), Pair(Unit.Second, listOf(Pair(Unit.Second, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 450305L))), Pair(Unit.Millisecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 450305L, 5L))), Pair(Unit.Microsecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 450305L, 5L, 5L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 450305L, 5L, 5L, 5L))))), Pair(Unit.Millisecond, listOf(Pair(Unit.Millisecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 450305005L))), Pair(Unit.Microsecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 450305005L, 5L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 450305005L, 5L, 5L))))), Pair(Unit.Microsecond, listOf(Pair(Unit.Microsecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 450305005005L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 450305005005L, 5L))))), Pair(Unit.Nanosecond, listOf(Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 450305005005005L))))))
        for ((largest, entry) in exact.iter()) {
            for ((smallest, expected) in entry.iter()) {
                val result = when (val tryResult = sp.round(SpanRound.new().largest(largest).smallest(smallest).relative(DAY24))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
                run {
                    check(result.fieldwise() == expected.fieldwise())
                }
            }
        }
        return RustResult.Ok(Unit)
    }

    @kotlin.test.Test
    public fun largestunitSmallestunitCombinationsWithoutDay(): Result {
        val sp = mk(longArrayOf(0L, 0L, 0L, 0L, 125L, 5L, 5L, 5L, 5L, 5L))
        val exact: List<Pair<Unit, List<Pair<Unit, Span>>>> = listOf(Pair(Unit.Hour, listOf(Pair(Unit.Hour, mk(longArrayOf(0L, 0L, 0L, 0L, 125L))), Pair(Unit.Minute, mk(longArrayOf(0L, 0L, 0L, 0L, 125L, 5L))), Pair(Unit.Second, mk(longArrayOf(0L, 0L, 0L, 0L, 125L, 5L, 5L))), Pair(Unit.Millisecond, mk(longArrayOf(0L, 0L, 0L, 0L, 125L, 5L, 5L, 5L))), Pair(Unit.Microsecond, mk(longArrayOf(0L, 0L, 0L, 0L, 125L, 5L, 5L, 5L, 5L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 0L, 125L, 5L, 5L, 5L, 5L, 5L))))), Pair(Unit.Minute, listOf(Pair(Unit.Minute, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 7505L))), Pair(Unit.Second, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 7505L, 5L))), Pair(Unit.Millisecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 7505L, 5L, 5L))), Pair(Unit.Microsecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 7505L, 5L, 5L, 5L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 7505L, 5L, 5L, 5L, 5L))))), Pair(Unit.Second, listOf(Pair(Unit.Second, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 450305L))), Pair(Unit.Millisecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 450305L, 5L))), Pair(Unit.Microsecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 450305L, 5L, 5L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 450305L, 5L, 5L, 5L))))), Pair(Unit.Millisecond, listOf(Pair(Unit.Millisecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 450305005L))), Pair(Unit.Microsecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 450305005L, 5L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 450305005L, 5L, 5L))))), Pair(Unit.Microsecond, listOf(Pair(Unit.Microsecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 450305005005L))), Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 450305005005L, 5L))))), Pair(Unit.Nanosecond, listOf(Pair(Unit.Nanosecond, mk(longArrayOf(0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 450305005005005L))))))
        for ((largest, entry) in exact.iter()) {
            for ((smallest, expected) in entry.iter()) {
                val result = when (val tryResult = sp.round(SpanRound.new().largest(largest).smallest(smallest))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
                run {
                    check(result.fieldwise() == expected.fieldwise())
                }
            }
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/largestunit-smallestunit-default.js
     */
    @kotlin.test.Test
    public fun largestunitSmallestunitDefault(): Result {
        val d = date(2020, 1, 1)
        val almostYear = 364.days()
        val options = SpanRound.new().smallest(Unit.Year).relative(d)
        run {
            check(when (val tryResult = almostYear.round(options)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.year().fieldwise())
        }
        val almostMonth = 27.days()
        val options1 = SpanRound.new().smallest(Unit.Month).relative(d)
        run {
            check(when (val tryResult = almostMonth.round(options1)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.month().fieldwise())
        }
        val almostWeek = 6.days()
        val options2 = SpanRound.new().smallest(Unit.Week).relative(d)
        run {
            check(when (val tryResult = almostWeek.round(options2)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.week().fieldwise())
        }
        val almostWeek1 = 6.days()
        val options3 = SpanRound.new().smallest(Unit.Week).daysAre24Hours()
        run {
            check(when (val tryResult = almostWeek1.round(options3)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.week().fieldwise())
        }
        val almostDay = 86399.seconds()
        val options4 = SpanRound.new().smallest(Unit.Day).relative(d)
        run {
            check(when (val tryResult = almostDay.round(options4)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.day().fieldwise())
        }
        val almostDay1 = 86399.seconds()
        val options5 = SpanRound.new().smallest(Unit.Day).daysAre24Hours()
        run {
            check(when (val tryResult = almostDay1.round(options5)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.day().fieldwise())
        }
        val almostHour = 3599.seconds()
        run {
            check(when (val tryResult = almostHour.round(Unit.Hour)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.hour().fieldwise())
        }
        val almostMinute = 59.seconds()
        run {
            check(when (val tryResult = almostMinute.round(Unit.Minute)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.minute().fieldwise())
        }
        val almostSecond = 999999999.nanoseconds()
        run {
            check(when (val tryResult = almostSecond.round(Unit.Second)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.second().fieldwise())
        }
        val almostMillisecond = 999999.nanoseconds()
        run {
            check(when (val tryResult = almostMillisecond.round(Unit.Millisecond)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.millisecond().fieldwise())
        }
        val almostMicrosecond = 999.nanoseconds()
        run {
            check(when (val tryResult = almostMicrosecond.round(Unit.Microsecond)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.microsecond().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/largestunit-smallestunit-mismatch.js
     */
    @kotlin.test.Test
    public fun largestunitSmallestunitMismatch(): Result {
        val sp = mk(longArrayOf(5L, 5L, 5L, 5L, 5L, 5L, 5L, 5L, 5L, 5L))
        val options = SpanRound.new().relative(date(2020, 1, 1))
        val units = listOf(Unit.Year, Unit.Month, Unit.Week, Unit.Day, Unit.Hour, Unit.Minute, Unit.Second, Unit.Millisecond, Unit.Microsecond, Unit.Nanosecond)
        for (largest in 1 until units.len()) {
            for (smallest in 0 until largest) {
                val (largest1, smallest1) = Pair(units[largest], units[smallest])
                val options1 = options.largest(largest1).smallest(smallest1)
                check(sp.round(options1).isErr())
            }
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/largestunit-undefined.js
     */
    @kotlin.test.Test
    public fun largestunitUndefined(): Result {
        val sp = when (val tryResult = "PT1h120m1.123456789s".parse<Span>()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val result = when (val tryResult = sp.round(Unit.Nanosecond)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result.fieldwise() == when (val tryResult = "PT3h1.123456789s".parse<Span>()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise())
        }
        val sp1 = when (val tryResult = "PT120m1.123456789s".parse<Span>()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val result1 = when (val tryResult = sp1.round(Unit.Nanosecond)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result1.fieldwise() == when (val tryResult = "PT120m1.123456789s".parse<Span>()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/out-of-range-when-adjusting-rounded-days.js
     */
    @kotlin.test.Test
    public fun outOfRangeWhenAdjustingRoundedDays(): Result {
        val sp = 1.days().seconds(MAX_SPAN_SECONDS - 86400L).nanoseconds(999999999)
        val zdt = Timestamp.UNIX_EPOCH.toZoned(TimeZone.UTC)
        val options = SpanRound.new().largest(Unit.Nanosecond).increment(2).relative(zdt)
        assertSnapshot(sp.round(options).unwrapErr(), "failed to add P1DT631107331200.999999999S to 1970-01-01T00:00:00+00:00[UTC]: failed to add span PT631107331200.999999999S to timestamp 1970-01-02T00:00:00Z (which was created from 1970-01-02T00:00:00): adding PT631107331200.999999999S to 1970-01-02T00:00:00Z overflowed: parameter 'span' with value 631107331200999999999 is not in the required range of -377705023201000000000..=253402207200999999999")
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/out-of-range-when-converting-from-normalized-duration.js
     */
    @kotlin.test.Test
    public fun outOfRangeWhenConvertingFromNormalizedDuration(): Result {
        val sp = MAX_SPAN_SECONDS.seconds().nanoseconds(999999999)
        val options = SpanRound.new().largest(Unit.Nanosecond).increment(1)
        assertSnapshot(sp.round(options).unwrapErr(), "failed to convert rounded nanoseconds 631107417600999999999 to span for largest unit as nanoseconds: parameter 'nanoseconds' with value 631107417600999999999 is not in the required range of -9223372036854775807..=9223372036854775807")
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/precision-exact-in-round-duration.js
     */
    @kotlin.test.Test
    public fun precisionExactInRoundDuration(): Result {
        val sp = 100000.hours().nanoseconds(5)
        val result = when (val tryResult = sp.round(SpanRound.new().smallest(Unit.Hour).mode(RoundMode.Ceil))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result.fieldwise() == 100001.hours().fieldwise())
        }
        val sp1 = 1000.days().nanoseconds(5)
        val result1 = when (val tryResult = sp1.round(SpanRound.new().smallest(Unit.Day).mode(RoundMode.Ceil).daysAre24Hours())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result1.fieldwise() == 1001.days().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/relativeto-undefined-throw-on-calendar-units.js
     */
    @kotlin.test.Test
    public fun relativetoUndefinedThrowOnCalendarUnits(): Result {
        assertSnapshot(1.day().round(SpanRound.new().largest(Unit.Hour)).unwrapErr(), "error with largest unit in span to be rounded: using unit 'day' in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo::days_are_24_hours()` is used to indicate invariant 24-hour days, but neither were provided")
        assertSnapshot(1.day().round(SpanRound.new().largest(Unit.Hour)).unwrapErr(), "error with largest unit in span to be rounded: using unit 'day' in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo::days_are_24_hours()` is used to indicate invariant 24-hour days, but neither were provided")
        assertSnapshot(1.week().round(SpanRound.new().largest(Unit.Hour)).unwrapErr(), "error with largest unit in span to be rounded: using unit 'week' in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo::days_are_24_hours()` is used to indicate invariant 24-hour days, but neither were provided")
        assertSnapshot(1.month().round(SpanRound.new().largest(Unit.Hour)).unwrapErr(), "error with largest unit in span to be rounded: using unit 'month' in a span or configuration requires that a relative reference time be given, but none was provided")
        assertSnapshot(1.year().round(SpanRound.new().largest(Unit.Hour)).unwrapErr(), "error with largest unit in span to be rounded: using unit 'year' in a span or configuration requires that a relative reference time be given, but none was provided")
        assertSnapshot(1.month().round(SpanRound.new().largest(Unit.Hour).daysAre24Hours()).unwrapErr(), "using unit 'month' in span or configuration requires that a relative reference time be given (`SpanRelativeTo::days_are_24_hours()` was given but this only permits using days and weeks without a relative reference time)")
        assertSnapshot(1.year().round(SpanRound.new().largest(Unit.Hour).daysAre24Hours()).unwrapErr(), "using unit 'year' in span or configuration requires that a relative reference time be given (`SpanRelativeTo::days_are_24_hours()` was given but this only permits using days and weeks without a relative reference time)")
        assertSnapshot(1.hour().round(SpanRound.new().largest(Unit.Day)).unwrapErr(), "error with `largest` rounding option: using unit 'day' in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo::days_are_24_hours()` is used to indicate invariant 24-hour days, but neither were provided")
        assertSnapshot(1.day().round(SpanRound.new().largest(Unit.Day)).unwrapErr(), "error with `largest` rounding option: using unit 'day' in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo::days_are_24_hours()` is used to indicate invariant 24-hour days, but neither were provided")
        assertSnapshot(1.week().round(SpanRound.new().largest(Unit.Day)).unwrapErr(), "error with `largest` rounding option: using unit 'day' in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo::days_are_24_hours()` is used to indicate invariant 24-hour days, but neither were provided")
        assertSnapshot(1.month().round(SpanRound.new().largest(Unit.Day)).unwrapErr(), "error with `largest` rounding option: using unit 'day' in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo::days_are_24_hours()` is used to indicate invariant 24-hour days, but neither were provided")
        assertSnapshot(1.year().round(SpanRound.new().largest(Unit.Day)).unwrapErr(), "error with `largest` rounding option: using unit 'day' in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo::days_are_24_hours()` is used to indicate invariant 24-hour days, but neither were provided")
        assertSnapshot(1.day().round(SpanRound.new().largest(Unit.Week)).unwrapErr(), "error with `largest` rounding option: using unit 'week' in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo::days_are_24_hours()` is used to indicate invariant 24-hour days, but neither were provided")
        assertSnapshot(1.day().round(SpanRound.new().largest(Unit.Month)).unwrapErr(), "error with `largest` rounding option: using unit 'month' in a span or configuration requires that a relative reference time be given, but none was provided")
        assertSnapshot(1.day().round(SpanRound.new().largest(Unit.Year)).unwrapErr(), "error with `largest` rounding option: using unit 'year' in a span or configuration requires that a relative reference time be given, but none was provided")
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/relativeto-zoneddatetime-negative-epochnanoseconds.js
     */
    @kotlin.test.Test
    public fun relativetoZoneddatetimeNegativeEpochnanoseconds(): Result {
        val zdt = when (val tryResult = Timestamp.fromNanosecond(-13849764999999999)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toZoned(TimeZone.UTC)
        val sp = 1.day()
        val result = when (val tryResult = sp.round(SpanRound.new().largest(Unit.Day).relative(zdt))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result.fieldwise() == 1.day().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/result-out-of-range.js
     */
    @kotlin.test.Test
    public fun resultOutOfRange(): Result {
        val sp = MAX_SPAN_SECONDS.seconds().nanoseconds(999999999)
        assertSnapshot(sp.round(Unit.Second).unwrapErr(), "failed to convert rounded nanoseconds 631107417601000000000 to span for largest unit as seconds: parameter 'seconds' with value 631107417601 is not in the required range of -631107417600..=631107417600")
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/round-cross-unit-boundary.js
     */
    @kotlin.test.Test
    public fun roundCrossUnitBondary(): Result {
        val d = date(2022, 1, 1)
        val mode = RoundMode.Expand
        val sp = 1.year().months(11).days(24)
        val result = when (val tryResult = sp.round(SpanRound.new().smallest(Unit.Month).mode(mode).relative(d))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result.fieldwise() == 2.years().fieldwise())
        }
        val sp1 = -1.year().months(11).days(24)
        val result1 = when (val tryResult = sp1.round(SpanRound.new().smallest(Unit.Month).mode(mode).relative(d))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result1.fieldwise() == -2.years().fieldwise())
        }
        val sp2 = 1.hour().minutes(59).seconds(59).milliseconds(900)
        val result2 = when (val tryResult = sp2.round(SpanRound.new().smallest(Unit.Second).mode(mode).relative(d))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result2.fieldwise() == 2.hours().fieldwise())
        }
        val sp3 = -1.hour().minutes(59).seconds(59).milliseconds(900)
        val result3 = when (val tryResult = sp3.round(SpanRound.new().smallest(Unit.Second).mode(mode).relative(d))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result3.fieldwise() == -2.hours().fieldwise())
        }
        val sp4 = 11.months().days(24)
        val result4 = when (val tryResult = sp4.round(SpanRound.new().smallest(Unit.Month).mode(mode).relative(d))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result4.fieldwise() == 12.months().fieldwise())
        }
        val sp5 = -11.months().days(24)
        val result5 = when (val tryResult = sp5.round(SpanRound.new().smallest(Unit.Month).mode(mode).relative(d))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result5.fieldwise() == -12.months().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/round-negative-result.js
     */
    @kotlin.test.Test
    public fun roundNegativeResult(): Result {
        val sp = -60.hours()
        val result = when (val tryResult = sp.round(SpanRound.from(Unit.Day).daysAre24Hours())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result.fieldwise() == -3.days().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/roundingincrement-non-integer.js
     */
    @kotlin.test.Test
    public fun roundingincrementNonInteger(): Result {
        val sp = 1.day()
        val options = SpanRound.new().smallest(Unit.Day).mode(RoundMode.Expand).relative(date(2000, 1, 1))
        val result = when (val tryResult = sp.round(options.increment(2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result.fieldwise() == 2.days().fieldwise())
        }
        val result1 = when (val tryResult = sp.round(options.increment(1000000))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result1.fieldwise() == 1000000.days().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/roundingmode-ceil.js
     */
    @kotlin.test.Test
    public fun roundingmodeCeil(): Result {
        val options = SpanRound.new().mode(RoundMode.Ceil)
        val sp = mk(longArrayOf(5L, 6L, 7L, 8L, 40L, 30L, 20L, 123L, 987L, 500L))
        val fwd = date(2020, 4, 1)
        val bck = date(2020, 12, 1)
        val expected: List<Triple<Unit, Span, Span>> = listOf(Triple(Unit.Year, mk(longArrayOf(6L)), mk(longArrayOf(-5L))), Triple(Unit.Month, mk(longArrayOf(5L, 8L)), mk(longArrayOf(-5L, -7L))), Triple(Unit.Week, mk(longArrayOf(5L, 7L, 4L)), mk(longArrayOf(-5L, -7L, -3L))), Triple(Unit.Hour, mk(longArrayOf(5L, 7L, 0L, 27L, 17L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L))), Triple(Unit.Minute, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 31L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L))), Triple(Unit.Second, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 21L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L))), Triple(Unit.Millisecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 124L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L))), Triple(Unit.Microsecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L, 988L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L, -987L))), Triple(Unit.Nanosecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L, 987L, 500L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L, -987L, -500L))))
        for ((smallest, positive, negative) in expected) {
            val options1 = options.smallest(smallest)
            run {
                check(when (val tryResult = sp.round(options1.relative(fwd))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == positive.fieldwise())
            }
            run {
                check(when (val tryResult = sp.negate().round(options1.relative(bck))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == negative.fieldwise())
            }
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/roundingmode-expand.js
     */
    @kotlin.test.Test
    public fun roundingmodeExpand(): Result {
        val options = SpanRound.new().mode(RoundMode.Expand)
        val sp = mk(longArrayOf(5L, 6L, 7L, 8L, 40L, 30L, 20L, 123L, 987L, 500L))
        val fwd = date(2020, 4, 1)
        val bck = date(2020, 12, 1)
        val expected: List<Triple<Unit, Span, Span>> = listOf(Triple(Unit.Year, mk(longArrayOf(6L)), mk(longArrayOf(-6L))), Triple(Unit.Month, mk(longArrayOf(5L, 8L)), mk(longArrayOf(-5L, -8L))), Triple(Unit.Week, mk(longArrayOf(5L, 7L, 4L)), mk(longArrayOf(-5L, -7L, -4L))), Triple(Unit.Day, mk(longArrayOf(5L, 7L, 0L, 28L)), mk(longArrayOf(-5L, -7L, 0L, -28L))), Triple(Unit.Hour, mk(longArrayOf(5L, 7L, 0L, 27L, 17L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -17L))), Triple(Unit.Minute, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 31L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -31L))), Triple(Unit.Second, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 21L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -21L))), Triple(Unit.Millisecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 124L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -124L))), Triple(Unit.Microsecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L, 988L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L, -988L))), Triple(Unit.Nanosecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L, 987L, 500L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L, -987L, -500L))))
        for ((smallest, positive, negative) in expected) {
            val options1 = options.smallest(smallest)
            run {
                check(when (val tryResult = sp.round(options1.relative(fwd))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == positive.fieldwise())
            }
            run {
                check(when (val tryResult = sp.negate().round(options1.relative(bck))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == negative.fieldwise())
            }
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/roundingmode-floor.js
     */
    @kotlin.test.Test
    public fun roundingmodeFloor(): Result {
        val options = SpanRound.new().mode(RoundMode.Floor)
        val sp = mk(longArrayOf(5L, 6L, 7L, 8L, 40L, 30L, 20L, 123L, 987L, 500L))
        val fwd = date(2020, 4, 1)
        val bck = date(2020, 12, 1)
        val expected: List<Triple<Unit, Span, Span>> = listOf(Triple(Unit.Year, mk(longArrayOf(5L)), mk(longArrayOf(-6L))), Triple(Unit.Month, mk(longArrayOf(5L, 7L)), mk(longArrayOf(-5L, -8L))), Triple(Unit.Week, mk(longArrayOf(5L, 7L, 3L)), mk(longArrayOf(-5L, -7L, -4L))), Triple(Unit.Day, mk(longArrayOf(5L, 7L, 0L, 27L)), mk(longArrayOf(-5L, -7L, 0L, -28L))), Triple(Unit.Hour, mk(longArrayOf(5L, 7L, 0L, 27L, 16L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -17L))), Triple(Unit.Minute, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -31L))), Triple(Unit.Second, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -21L))), Triple(Unit.Millisecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -124L))), Triple(Unit.Microsecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L, 987L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L, -988L))), Triple(Unit.Nanosecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L, 987L, 500L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L, -987L, -500L))))
        for ((smallest, positive, negative) in expected) {
            val options1 = options.smallest(smallest)
            run {
                check(when (val tryResult = sp.round(options1.relative(fwd))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == positive.fieldwise())
            }
            run {
                check(when (val tryResult = sp.negate().round(options1.relative(bck))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == negative.fieldwise())
            }
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/roundingmode-halfCeil.js
     */
    @kotlin.test.Test
    public fun roundingmodeHalfceil(): Result {
        val options = SpanRound.new().mode(RoundMode.HalfCeil)
        val sp = mk(longArrayOf(5L, 6L, 7L, 8L, 40L, 30L, 20L, 123L, 987L, 500L))
        val fwd = date(2020, 4, 1)
        val bck = date(2020, 12, 1)
        val expected: List<Triple<Unit, Span, Span>> = listOf(Triple(Unit.Year, mk(longArrayOf(6L)), mk(longArrayOf(-6L))), Triple(Unit.Month, mk(longArrayOf(5L, 8L)), mk(longArrayOf(-5L, -8L))), Triple(Unit.Week, mk(longArrayOf(5L, 7L, 4L)), mk(longArrayOf(-5L, -7L, -4L))), Triple(Unit.Day, mk(longArrayOf(5L, 7L, 0L, 28L)), mk(longArrayOf(-5L, -7L, 0L, -28L))), Triple(Unit.Hour, mk(longArrayOf(5L, 7L, 0L, 27L, 17L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -17L))), Triple(Unit.Minute, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L))), Triple(Unit.Second, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L))), Triple(Unit.Millisecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 124L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -124L))), Triple(Unit.Microsecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L, 988L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L, -987L))), Triple(Unit.Nanosecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L, 987L, 500L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L, -987L, -500L))))
        for ((smallest, positive, negative) in expected) {
            val options1 = options.smallest(smallest)
            run {
                check(when (val tryResult = sp.round(options1.relative(fwd))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == positive.fieldwise())
            }
            run {
                check(when (val tryResult = sp.negate().round(options1.relative(bck))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == negative.fieldwise())
            }
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/roundingmode-halfEven.js
     */
    @kotlin.test.Test
    public fun roundingmodeHalfeven(): Result {
        val options = SpanRound.new().mode(RoundMode.HalfEven)
        val sp = mk(longArrayOf(5L, 6L, 7L, 8L, 40L, 30L, 20L, 123L, 987L, 500L))
        val fwd = date(2020, 4, 1)
        val bck = date(2020, 12, 1)
        val expected: List<Triple<Unit, Span, Span>> = listOf(Triple(Unit.Year, mk(longArrayOf(6L)), mk(longArrayOf(-6L))), Triple(Unit.Month, mk(longArrayOf(5L, 8L)), mk(longArrayOf(-5L, -8L))), Triple(Unit.Week, mk(longArrayOf(5L, 7L, 4L)), mk(longArrayOf(-5L, -7L, -4L))), Triple(Unit.Day, mk(longArrayOf(5L, 7L, 0L, 28L)), mk(longArrayOf(-5L, -7L, 0L, -28L))), Triple(Unit.Hour, mk(longArrayOf(5L, 7L, 0L, 27L, 17L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -17L))), Triple(Unit.Minute, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L))), Triple(Unit.Second, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L))), Triple(Unit.Millisecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 124L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -124L))), Triple(Unit.Microsecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L, 988L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L, -988L))), Triple(Unit.Nanosecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L, 987L, 500L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L, -987L, -500L))))
        for ((smallest, positive, negative) in expected) {
            val options1 = options.smallest(smallest)
            run {
                check(when (val tryResult = sp.round(options1.relative(fwd))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == positive.fieldwise())
            }
            run {
                check(when (val tryResult = sp.negate().round(options1.relative(bck))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == negative.fieldwise())
            }
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/roundingmode-halfExpand.js
     */
    @kotlin.test.Test
    public fun roundingmodeHalfexpand(): Result {
        val options = SpanRound.new().mode(RoundMode.HalfExpand)
        val sp = mk(longArrayOf(5L, 6L, 7L, 8L, 40L, 30L, 20L, 123L, 987L, 500L))
        val fwd = date(2020, 4, 1)
        val bck = date(2020, 12, 1)
        val expected: List<Triple<Unit, Span, Span>> = listOf(Triple(Unit.Year, mk(longArrayOf(6L)), mk(longArrayOf(-6L))), Triple(Unit.Month, mk(longArrayOf(5L, 8L)), mk(longArrayOf(-5L, -8L))), Triple(Unit.Week, mk(longArrayOf(5L, 7L, 4L)), mk(longArrayOf(-5L, -7L, -4L))), Triple(Unit.Day, mk(longArrayOf(5L, 7L, 0L, 28L)), mk(longArrayOf(-5L, -7L, 0L, -28L))), Triple(Unit.Hour, mk(longArrayOf(5L, 7L, 0L, 27L, 17L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -17L))), Triple(Unit.Minute, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L))), Triple(Unit.Second, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L))), Triple(Unit.Millisecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 124L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -124L))), Triple(Unit.Microsecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L, 988L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L, -988L))), Triple(Unit.Nanosecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L, 987L, 500L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L, -987L, -500L))))
        for ((smallest, positive, negative) in expected) {
            val options1 = options.smallest(smallest)
            run {
                check(when (val tryResult = sp.round(options1.relative(fwd))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == positive.fieldwise())
            }
            run {
                check(when (val tryResult = sp.negate().round(options1.relative(bck))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == negative.fieldwise())
            }
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/roundingmode-halfFloor.js
     */
    @kotlin.test.Test
    public fun roundingmodeHalffloor(): Result {
        val options = SpanRound.new().mode(RoundMode.HalfFloor)
        val sp = mk(longArrayOf(5L, 6L, 7L, 8L, 40L, 30L, 20L, 123L, 987L, 500L))
        val fwd = date(2020, 4, 1)
        val bck = date(2020, 12, 1)
        val expected: List<Triple<Unit, Span, Span>> = listOf(Triple(Unit.Year, mk(longArrayOf(6L)), mk(longArrayOf(-6L))), Triple(Unit.Month, mk(longArrayOf(5L, 8L)), mk(longArrayOf(-5L, -8L))), Triple(Unit.Week, mk(longArrayOf(5L, 7L, 4L)), mk(longArrayOf(-5L, -7L, -4L))), Triple(Unit.Day, mk(longArrayOf(5L, 7L, 0L, 28L)), mk(longArrayOf(-5L, -7L, 0L, -28L))), Triple(Unit.Hour, mk(longArrayOf(5L, 7L, 0L, 27L, 17L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -17L))), Triple(Unit.Minute, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L))), Triple(Unit.Second, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L))), Triple(Unit.Millisecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 124L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -124L))), Triple(Unit.Microsecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L, 987L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L, -988L))), Triple(Unit.Nanosecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L, 987L, 500L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L, -987L, -500L))))
        for ((smallest, positive, negative) in expected) {
            val options1 = options.smallest(smallest)
            run {
                check(when (val tryResult = sp.round(options1.relative(fwd))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == positive.fieldwise())
            }
            run {
                check(when (val tryResult = sp.negate().round(options1.relative(bck))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == negative.fieldwise())
            }
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/roundingmode-halfTrunc.js
     */
    @kotlin.test.Test
    public fun roundingmodeHalftrunc(): Result {
        val options = SpanRound.new().mode(RoundMode.HalfTrunc)
        val sp = mk(longArrayOf(5L, 6L, 7L, 8L, 40L, 30L, 20L, 123L, 987L, 500L))
        val fwd = date(2020, 4, 1)
        val bck = date(2020, 12, 1)
        val expected: List<Triple<Unit, Span, Span>> = listOf(Triple(Unit.Year, mk(longArrayOf(6L)), mk(longArrayOf(-6L))), Triple(Unit.Month, mk(longArrayOf(5L, 8L)), mk(longArrayOf(-5L, -8L))), Triple(Unit.Week, mk(longArrayOf(5L, 7L, 4L)), mk(longArrayOf(-5L, -7L, -4L))), Triple(Unit.Day, mk(longArrayOf(5L, 7L, 0L, 28L)), mk(longArrayOf(-5L, -7L, 0L, -28L))), Triple(Unit.Hour, mk(longArrayOf(5L, 7L, 0L, 27L, 17L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -17L))), Triple(Unit.Minute, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L))), Triple(Unit.Second, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L))), Triple(Unit.Millisecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 124L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -124L))), Triple(Unit.Microsecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L, 987L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L, -987L))), Triple(Unit.Nanosecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L, 987L, 500L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L, -987L, -500L))))
        for ((smallest, positive, negative) in expected) {
            val options1 = options.smallest(smallest)
            run {
                check(when (val tryResult = sp.round(options1.relative(fwd))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == positive.fieldwise())
            }
            run {
                check(when (val tryResult = sp.negate().round(options1.relative(bck))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == negative.fieldwise())
            }
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/roundingmode-trunc.js
     */
    @kotlin.test.Test
    public fun roundingmodeTrunc(): Result {
        val options = SpanRound.new().mode(RoundMode.Trunc)
        val sp = mk(longArrayOf(5L, 6L, 7L, 8L, 40L, 30L, 20L, 123L, 987L, 500L))
        val fwd = date(2020, 4, 1)
        val bck = date(2020, 12, 1)
        val expected: List<Triple<Unit, Span, Span>> = listOf(Triple(Unit.Year, mk(longArrayOf(5L)), mk(longArrayOf(-5L))), Triple(Unit.Month, mk(longArrayOf(5L, 7L)), mk(longArrayOf(-5L, -7L))), Triple(Unit.Week, mk(longArrayOf(5L, 7L, 3L)), mk(longArrayOf(-5L, -7L, -3L))), Triple(Unit.Day, mk(longArrayOf(5L, 7L, 0L, 27L)), mk(longArrayOf(-5L, -7L, 0L, -27L))), Triple(Unit.Hour, mk(longArrayOf(5L, 7L, 0L, 27L, 16L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L))), Triple(Unit.Minute, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L))), Triple(Unit.Second, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L))), Triple(Unit.Millisecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L))), Triple(Unit.Microsecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L, 987L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L, -987L))), Triple(Unit.Nanosecond, mk(longArrayOf(5L, 7L, 0L, 27L, 16L, 30L, 20L, 123L, 987L, 500L)), mk(longArrayOf(-5L, -7L, 0L, -27L, -16L, -30L, -20L, -123L, -987L, -500L))))
        for ((smallest, positive, negative) in expected) {
            val options1 = options.smallest(smallest)
            run {
                check(when (val tryResult = sp.round(options1.relative(fwd))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == positive.fieldwise())
            }
            run {
                check(when (val tryResult = sp.negate().round(options1.relative(bck))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == negative.fieldwise())
            }
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/round/smallestunit.js
     */
    @kotlin.test.Test
    public fun smallestunit(): Result {
        val sp = 1.day().hours(2).minutes(3).seconds(4).milliseconds(5).microseconds(6).nanoseconds(7)
        val tests: List<Pair<Unit, Span>> = listOf(Pair(Unit.Day, 1.day()), Pair(Unit.Hour, 1.day().hours(2)), Pair(Unit.Minute, 1.day().hours(2).minutes(3)), Pair(Unit.Second, 1.day().hours(2).minutes(3).seconds(4)), Pair(Unit.Millisecond, 1.day().hours(2).minutes(3).seconds(4).milliseconds(5)), Pair(Unit.Microsecond, 1.day().hours(2).minutes(3).seconds(4).milliseconds(5).microseconds(6)), Pair(Unit.Nanosecond, 1.day().hours(2).minutes(3).seconds(4).milliseconds(5).microseconds(6).nanoseconds(7)))
        for ((smallest, expected) in tests) {
            run {
                check(when (val tryResult = sp.round(SpanRound.from(smallest).daysAre24Hours())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == expected.fieldwise())
            }
        }
        return RustResult.Ok(Unit)
    }

    @kotlin.test.Test
    public fun smallestunitNoDays(): Result {
        val sp = 2.hours().minutes(3).seconds(4).milliseconds(5).microseconds(6).nanoseconds(7)
        val tests: List<Pair<Unit, Span>> = listOf(Pair(Unit.Hour, 2.hours()), Pair(Unit.Minute, 2.hours().minutes(3)), Pair(Unit.Second, 2.hours().minutes(3).seconds(4)), Pair(Unit.Millisecond, 2.hours().minutes(3).seconds(4).milliseconds(5)), Pair(Unit.Microsecond, 2.hours().minutes(3).seconds(4).milliseconds(5).microseconds(6)), Pair(Unit.Nanosecond, 2.hours().minutes(3).seconds(4).milliseconds(5).microseconds(6).nanoseconds(7)))
        for ((smallest, expected) in tests) {
            run {
                check(when (val tryResult = sp.round(smallest)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == expected.fieldwise())
            }
        }
        return RustResult.Ok(Unit)
    }
}
