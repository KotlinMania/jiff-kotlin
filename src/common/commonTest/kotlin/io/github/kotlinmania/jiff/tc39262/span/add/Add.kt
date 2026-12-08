// port-lint: tests tests/tc39_262/span/add.rs
package io.github.kotlinmania.jiff.tc39262.span.add

import io.github.kotlinmania.jiff.tc39262.Result
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.convert.num.from
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

public val MAX_SPAN_SECONDS: Long = 631107417600L

public val MAX_SPAN_NANOSECONDS: Long = 9223372036854775807L

public val DAY24: SpanRelativeTo = SpanRelativeTo.daysAre24Hours()

public class AddTests {
    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/add/balance-negative-result.js
     */
    @kotlin.test.Test
    public fun balanceNegativeResult(): Result {
        val sp1 = -60.hours()
        val sp2 = -1.day()
        val result = when (val tryResult = sp1.checkedAdd(Pair(sp2, DAY24))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result.fieldwise() == -3.days().hours(12).fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/add/balance-negative-time-units.js
     */
    @kotlin.test.Test
    public fun balanceNegativeTimeUnits(): Result {
        val sp = 1.hour().minutes(1).seconds(1).milliseconds(1).microseconds(1).nanoseconds(1)
        val result = when (val tryResult = sp.checkedAdd(-2.nanoseconds())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result.fieldwise() == 1.hour().minutes(1).seconds(1).milliseconds(1).microseconds(0).nanoseconds(999).fieldwise())
        }
        val result1 = when (val tryResult = sp.checkedAdd(-2.microseconds())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result1.fieldwise() == 1.hour().minutes(1).seconds(1).milliseconds(0).microseconds(999).nanoseconds(1).fieldwise())
        }
        val result2 = when (val tryResult = sp.checkedAdd(-2.milliseconds())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result2.fieldwise() == 1.hour().minutes(1).seconds(0).milliseconds(999).microseconds(1).nanoseconds(1).fieldwise())
        }
        val result3 = when (val tryResult = sp.checkedAdd(-2.seconds())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result3.fieldwise() == 1.hour().minutes(0).seconds(59).milliseconds(1).microseconds(1).nanoseconds(1).fieldwise())
        }
        val result4 = when (val tryResult = sp.checkedAdd(-2.minutes())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result4.fieldwise() == 0.hours().minutes(59).seconds(1).milliseconds(1).microseconds(1).nanoseconds(1).fieldwise())
        }
        val result5 = when (val tryResult = sp.checkedAdd(-2.hours())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result5.fieldwise() == -58.minutes().seconds(58).milliseconds(998).microseconds(998).nanoseconds(999).fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/add/basic.js
     */
    @kotlin.test.Test
    public fun basic(): Result {
        val sp = 1.day().minutes(5)
        val result = when (val tryResult = sp.checkedAdd(Pair(2.days().minutes(5), DAY24))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result.fieldwise() == 3.days().minutes(10).fieldwise())
        }
        val result1 = when (val tryResult = sp.checkedAdd(Pair(12.hours().seconds(30), DAY24))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result1.fieldwise() == 1.day().hours(12).minutes(5).seconds(30).fieldwise())
        }
        val sp1 = 3.days().minutes(10)
        val result2 = when (val tryResult = sp1.checkedAdd(Pair(-2.days().minutes(5), DAY24))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result2.fieldwise() == 1.day().minutes(5).fieldwise())
        }
        val sp2 = 1.day().hours(12).minutes(5).seconds(30)
        val result3 = when (val tryResult = sp2.checkedAdd(Pair(-12.hours().seconds(30), DAY24))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result3.fieldwise() == 1.day().minutes(5).fieldwise())
        }
        val sp3 = when (val tryResult = "P50DT50H50M50.500500500S".parse<Span>()) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val result4 = when (val tryResult = sp3.checkedAdd(Pair(sp3, DAY24))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result4.fieldwise() == 104.days().hours(5).minutes(41).seconds(41).milliseconds(1).microseconds(1).fieldwise())
        }
        val sp4 = -1.hour().seconds(60)
        val result5 = when (val tryResult = sp4.checkedAdd(122.minutes())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result5.fieldwise() == 1.hour().minutes(1).fieldwise())
        }
        val sp5 = -1.hour().seconds(3721)
        val result6 = when (val tryResult = sp5.checkedAdd(61.minutes().nanoseconds(3722000000001L))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(result6.fieldwise() == 1.minute().seconds(1).nanoseconds(1).fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/add/nanoseconds-is-number-max-safe-integer.js
     */
    @kotlin.test.Test
    public fun nanosecondsIsNumberMaxSafeInteger(): Result {
        val sp1 = MAX_SPAN_NANOSECONDS.nanoseconds()
        val sp2 = 1.day().nanoseconds(2)
        val result = when (val tryResult = sp1.checkedAdd(Pair(sp2, DAY24))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val nanos = I128.from(MAX_SPAN_NANOSECONDS) + 2
        val expected = Span.new().days(1L + (nanos / (24 * 60 * 60 * 1000000000)).toLong()).hours(((nanos / (60 * 60 * 1000000000)) % 24).toLong()).minutes(((nanos / (60 * 1000000000)) % 60).toLong()).seconds(((nanos / 1000000000) % 60).toLong()).milliseconds(((nanos / 1000000) % 1000).toLong()).microseconds(((nanos / 1000) % 1000).toLong()).nanoseconds((nanos % 1000).toLong())
        run {
            check(result.fieldwise() == expected.fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/add/no-calendar-units.js
     */
    @kotlin.test.Test
    public fun noCalendarUnits(): Result {
        val blank = Span.new()
        assertSnapshot(1.year().checkedAdd(blank).unwrapErr(), "using unit 'year' in a span or configuration requires that a relative reference time be given, but none was provided")
        assertSnapshot(1.month().checkedAdd(blank).unwrapErr(), "using unit 'month' in a span or configuration requires that a relative reference time be given, but none was provided")
        assertSnapshot(1.week().checkedAdd(blank).unwrapErr(), "using unit 'week' in a span or configuration requires that either a relative reference time be given or `SpanRelativeTo::days_are_24_hours()` is used to indicate invariant 24-hour days, but neither were provided")
        val ok = 1.day()
        assertSnapshot(ok.checkedAdd(1.year()).unwrapErr(), "using unit 'year' in a span or configuration requires that a relative reference time be given, but none was provided")
        assertSnapshot(ok.checkedAdd(1.month()).unwrapErr(), "using unit 'month' in a span or configuration requires that a relative reference time be given, but none was provided")
        assertSnapshot(ok.checkedAdd(1.month()).unwrapErr(), "using unit 'month' in a span or configuration requires that a relative reference time be given, but none was provided")
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/Duration/prototype/add/result-out-of-range-1.js
     */
    @kotlin.test.Test
    public fun resultOutOfRange(): Result {
        val sp = MAX_SPAN_SECONDS.seconds()
        assertSnapshot(sp.checkedAdd(sp).unwrapErr(), "parameter 'seconds' with value 1262214835200 is not in the required range of -631107417600..=631107417600")
        return RustResult.Ok(Unit)
    }
}
