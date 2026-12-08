// port-lint: tests tests/tc39_262/span/total.rs
package io.github.kotlinmania.jiff.tc39262.span.total

import io.github.kotlinmania.jiff.tc39262.Result
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

public val DAY24: SpanRelativeTo = SpanRelativeTo.daysAre24Hours()

public class TotalTests {
    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/total/balance-negative-result.js
     */
    @kotlin.test.Test
    public fun balanceNegativeResult(): Result {
        val sp = -60.hours()
        val result = when (val tryResult = sp.total(Pair(Unit.Day, DAY24))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(result == -2.5)
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/total/balance-subseconds.js
     */
    @kotlin.test.Test
    public fun balanceSubseconds(): Result {
        val sp = 999.milliseconds().microseconds(999999).nanoseconds(999999999)
        val result = when (val tryResult = sp.total(Unit.Second)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(result == 2.998998999)
        val sp1 = -999.milliseconds().microseconds(999999).nanoseconds(999999999)
        val result1 = when (val tryResult = sp1.total(Unit.Second)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(result1 == -2.998998999)
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/total/calendar-possibly-required.js
     */
    @kotlin.test.Test
    public fun calendarPossiblyRequired(): Result {
        val year = 1999.years()
        val month = 49.months()
        val week = 1.week()
        val day = 42.days()
        val d = date(2021, 12, 15)
        assertSnapshot(year.total(Unit.Day).unwrapErr(), "using unit 'year' in a span or configuration requires that a relative reference time be given, but none was provided")
        val result = when (val tryResult = year.total(Pair(Unit.Day, d))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(result == 730120.0)
        assertSnapshot(month.total(Unit.Day).unwrapErr(), "using unit 'month' in a span or configuration requires that a relative reference time be given, but none was provided")
        val result1 = when (val tryResult = month.total(Pair(Unit.Day, d))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(result1 == 1492.0)
        assertSnapshot(week.total(Unit.Day).unwrapErr(), "using unit 'week' in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo::days_are_24_hours()` is used to indicate invariant 24-hour days, but neither were provided")
        val result2 = when (val tryResult = week.total(Pair(Unit.Day, d))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(result2 == 7.0)
        // Differs from Temporal. We require explicit opt-in for 24-hour days.
        assertSnapshot(day.total(Unit.Day).unwrapErr(), "using unit 'day' in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo::days_are_24_hours()` is used to indicate invariant 24-hour days, but neither were provided")
        val result3 = when (val tryResult = day.total(Pair(Unit.Day, DAY24))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(result3 == 42.0)
        val result4 = when (val tryResult = day.total(Pair(Unit.Day, d))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(result4 == 42.0)
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/total/dst-balancing-result.js
     */
    @kotlin.test.Test
    public fun dstBalancingResult(): Result {
        if (tz.db().isDefinitivelyEmpty()) {
            return RustResult.Ok(Unit)
        }
        val sp = 1.year().hours(24)
        val zdt = when (val tryResult = "1999-10-29T01-07[America/Los_Angeles]".parse<Zoned>()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val result = when (val tryResult = sp.total(Pair(Unit.Day, zdt))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(result == 366.96)
        // Added my own test here using a shorter duration since we use an
        // actual time zone for testing, where as Temporal uses a "dummy" time
        // zone with only one forward and one backward transition in the year 2000.
        // But with real TZ data, a span of 1 year will pretty much always cover
        // a DST backward transition.
        val sp1 = 1.month().hours(24)
        val zdt1 = when (val tryResult = "2000-09-29T01-07[America/Los_Angeles]".parse<Zoned>()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val result1 = when (val tryResult = sp1.total(Pair(Unit.Day, zdt1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(result1 == 30.96)
        // Try one month earlier, and we balance up to 1 day.
        val sp2 = 1.month().hours(24)
        val zdt2 = when (val tryResult = "2000-08-29T01-07[America/Los_Angeles]".parse<Zoned>()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val result2 = when (val tryResult = sp2.total(Pair(Unit.Day, zdt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(result2 == 32.0)
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/total/dst-day-length.js
     */
    @kotlin.test.Test
    public fun dstDayLength(): Result {
        if (tz.db().isDefinitivelyEmpty()) {
            return RustResult.Ok(Unit)
        }
        val skippedHourDay = when (val tryResult = "2000-04-02T00-08[America/Los_Angeles]".parse()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val repeatedHourDay = when (val tryResult = "2000-10-29T00-07[America/Los_Angeles]".parse()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val inRepeatedHour = when (val tryResult = "2000-10-29T01-07[America/Los_Angeles]".parse()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val oneDayAfterRepeatedHour = when (val tryResult = "2000-10-30T01-08[America/Los_Angeles]".parse()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val beforeSkippedHour = when (val tryResult = "2000-04-01T02:30-08[America/Los_Angeles]".parse()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val dayAfterSkippedHour = when (val tryResult = "2000-04-03T00-07[America/Los_Angeles]".parse()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val afterSkippedHour = when (val tryResult = "2000-04-02T12-07[America/Los_Angeles]".parse()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val afterRepeatedHour = when (val tryResult = "2000-10-30T00-08[America/Los_Angeles]".parse()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val afterRepeatedHourSameDay = when (val tryResult = "2000-10-29T12-08[America/Los_Angeles]".parse()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val beforeRepeatedHour = when (val tryResult = "2000-10-28T00-07[America/Los_Angeles]".parse()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(when (val tryResult = 25.hours().total(Pair(Unit.Day, inRepeatedHour))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 1.0)
        check(when (val tryResult = 1.day().total(Pair(Unit.Hour, inRepeatedHour))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 25.0)
        check(when (val tryResult = (-25.hours()).total(Pair(Unit.Day, oneDayAfterRepeatedHour))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == -1.0)
        check(when (val tryResult = (-1.day()).total(Pair(Unit.Hour, oneDayAfterRepeatedHour))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == -25.0)
        check(when (val tryResult = 25.hours().total(Pair(Unit.Day, beforeSkippedHour))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 24.0 / 23.0)
        check(when (val tryResult = 1.day().total(Pair(Unit.Hour, beforeSkippedHour))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 24.0)
        check(when (val tryResult = 25.hours().total(Pair(Unit.Day, skippedHourDay))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 13.0 / 12.0)
        check(when (val tryResult = 1.day().total(Pair(Unit.Hour, skippedHourDay))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 23.0)
        check(when (val tryResult = (-25.hours()).total(Pair(Unit.Day, dayAfterSkippedHour))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == -13.0 / 12.0)
        check(when (val tryResult = (-1.day()).total(Pair(Unit.Hour, dayAfterSkippedHour))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == -23.0)
        check(when (val tryResult = 12.hours().total(Pair(Unit.Day, skippedHourDay))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 12.0 / 23.0)
        check(when (val tryResult = (-12.hours()).total(Pair(Unit.Day, afterSkippedHour))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == -12.0 / 23.0)
        check(when (val tryResult = 25.hours().total(Pair(Unit.Day, repeatedHourDay))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 1.0)
        check(when (val tryResult = 1.day().total(Pair(Unit.Hour, repeatedHourDay))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 25.0)
        check(when (val tryResult = (-25.hours()).total(Pair(Unit.Day, afterRepeatedHour))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == -1.0)
        check(when (val tryResult = (-1.day()).total(Pair(Unit.Hour, afterRepeatedHour))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == -25.0)
        check(when (val tryResult = 12.hours().total(Pair(Unit.Day, repeatedHourDay))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 12.0 / 25.0)
        check(when (val tryResult = (-12.hours()).total(Pair(Unit.Day, afterRepeatedHourSameDay))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == -12.0 / 25.0)
        check(when (val tryResult = 48.hours().total(Pair(Unit.Day, beforeRepeatedHour))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 49.0 / 25.0)
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/total/dst-rounding-result.js
     */
    @kotlin.test.Test
    public fun dstRoundingResult(): Result {
        if (tz.db().isDefinitivelyEmpty()) {
            return RustResult.Ok(Unit)
        }
        val sp = 1.month().days(15).hours(11).minutes(30)
        val zdt = when (val tryResult = "2000-02-18T02-08[America/Los_Angeles]".parse()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(when (val tryResult = sp.total(Pair(Unit.Month, zdt))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 1.5)
        val sp1 = 1.month().days(15).minutes(30)
        val zdt1 = when (val tryResult = "2000-03-02T02-08[America/Los_Angeles]".parse()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(when (val tryResult = sp1.total(Pair(Unit.Month, zdt1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 1.5)
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/total/no-dst-day-length.js
     */
    @kotlin.test.Test
    public fun noDstDayLength(): Result {
        // We differ from Temporal in that we require opt-in for 24-hour days.
        check(when (val tryResult = 1.day().total(Pair(Unit.Hour, DAY24))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 24.0)
        check(when (val tryResult = 48.hours().total(Pair(Unit.Day, DAY24))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 2.0)
        val d = date(2017, 1, 1)
        check(when (val tryResult = 1.day().total(Pair(Unit.Hour, d))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 24.0)
        check(when (val tryResult = 48.hours().total(Pair(Unit.Day, d))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 2.0)
        val zdt = when (val tryResult = Timestamp.fromSecond(1000000000)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toZoned(tz.offset(4).toTimeZone())
        check(when (val tryResult = 1.day().total(Pair(Unit.Hour, zdt))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 24.0)
        check(when (val tryResult = 48.hours().total(Pair(Unit.Day, zdt))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == 2.0)
        return RustResult.Ok(Unit)
    }
}
