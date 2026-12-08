// port-lint: tests tests/tc39_262/civil/datetime/until.rs
package io.github.kotlinmania.jiff.tc39262.civil.datetime.until

import io.github.kotlinmania.jiff.tc39262.Result
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

public class UntilTests {
    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/until/balance-negative-duration.js
     */
    @kotlin.test.Test
    public fun balanceNegativeDuration(): Result {
        val dt1 = date(2000, 5, 2).at(9, 0, 0, 0)
        val dt2 = date(2000, 5, 5).at(10, 0, 0, 0)
        run {
            check(when (val tryResult = dt2.until(Pair(Unit.Day, dt1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == -3.days().hours(1).fieldwise())
        }
        val dt11 = date(2000, 5, 2).at(10, 0, 0, 0)
        val dt21 = date(2000, 5, 5).at(9, 0, 0, 0)
        run {
            check(when (val tryResult = dt21.until(Pair(Unit.Day, dt11))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == -2.days().hours(23).fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/until/balance-negative-time-units.js
     */
    @kotlin.test.Test
    public fun balanceNegativeTimeUnits() {
        val dt = date(1996, 5, 2).at(1, 1, 1, 1001001)
        run {
            check(dt - date(1996, 5, 2).at(0, 0, 0, 2).fieldwise() == 1.hour().minutes(1).seconds(1).milliseconds(1).microseconds(0).nanoseconds(999).fieldwise())
        }
        run {
            check(dt - date(1996, 5, 2).at(0, 0, 0, 2000).fieldwise() == 1.hour().minutes(1).seconds(1).milliseconds(0).microseconds(999).nanoseconds(1).fieldwise())
        }
        run {
            check(dt - date(1996, 5, 2).at(0, 0, 0, 2000000).fieldwise() == 1.hour().minutes(1).seconds(0).milliseconds(999).microseconds(1).nanoseconds(1).fieldwise())
        }
        run {
            check(dt - date(1996, 5, 2).at(0, 0, 2, 0).fieldwise() == 1.hour().minutes(0).seconds(59).milliseconds(1).microseconds(1).nanoseconds(1).fieldwise())
        }
        run {
            check(dt - date(1996, 5, 2).at(0, 2, 0, 0).fieldwise() == 0.hour().minutes(59).seconds(1).milliseconds(1).microseconds(1).nanoseconds(1).fieldwise())
        }
        run {
            check(dt - date(1996, 5, 2).at(2, 0, 0, 0).fieldwise() == -0.hour().minutes(58).seconds(58).milliseconds(998).microseconds(998).nanoseconds(999).fieldwise())
        }
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/until/balance.js
     */
    @kotlin.test.Test
    public fun balance(): Result {
        val a: DateTime = when (val tryResult = "2017-10-05T08:07:14+00:00[UTC]".parse(DateTime::parse)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val b: DateTime = when (val tryResult = "2021-03-05T03:32:45+00:00[UTC]".parse(DateTime::parse)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val c: DateTime = when (val tryResult = "2021-03-05T09:32:45+00:00[UTC]".parse(DateTime::parse)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val span = when (val tryResult = a.until(Pair(Unit.Month, b))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(span.toString() == "P40M27DT19H25M31S")
        check(a + span == b)
        val span1 = when (val tryResult = b.until(Pair(Unit.Month, a))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(span1.toString() == "-P40M30DT19H25M31S")
        check(b + span1 == a)
        val span2 = when (val tryResult = c.until(Pair(Unit.Month, a))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(span2.toString() == "-P41MT1H25M31S")
        check(c + span2 == a)
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/until/inverse.js
     */
    @kotlin.test.Test
    public fun inverse(): Result {
        val dt1 = date(1976, 11, 18).at(15, 23, 30, 123456789)
        val dt2 = date(2016, 3, 3).at(18, 0, 0, 0)
        run {
            check(when (val tryResult = dt1.until(dt2)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == when (val tryResult = dt2.since(dt1)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/until/largestunit-smallestunit-mismatch.js
     */
    @kotlin.test.Test
    public fun largestunitSmallestunitMismatch() {
        val dt1 = date(2000, 5, 2).at(12, 34, 56, 0)
        val dt2 = date(2001, 6, 3).at(13, 35, 57, 987654321)
        val units = listOf(Unit.Year, Unit.Month, Unit.Week, Unit.Day, Unit.Hour, Unit.Minute, Unit.Second, Unit.Millisecond, Unit.Microsecond, Unit.Nanosecond)
        for (largest in 1 until units.len()) {
            for (smallest in 0 until largest) {
                val (largest1, smallest1) = Pair(units[largest], units[smallest])
                val args = DateTimeDifference.new(dt2).largest(largest1).smallest(smallest1)
                check(dt1.until(args).isErr()) { "DateTime::until should fail with largest units $largest and smallest units $smallest" }
            }
        }
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/until/no-unnecessary-units.js
     */
    @kotlin.test.Test
    public fun noUnncessaryUnits(): Result {
        val dt1 = DateTime.from(date(2021, 2, 28))
        val dt2 = DateTime.from(date(2022, 2, 28))
        run {
            check(when (val tryResult = dt1.until(Pair(Unit.Month, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 12.months().fieldwise())
        }
        run {
            check(when (val tryResult = dt1.until(Pair(Unit.Year, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.year().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/until/round-cross-unit-boundary.js
     */
    @kotlin.test.Test
    public fun roundCrossUnitBoundary(): Result {
        // Date units.
        val dt1 = date(2022, 1, 1).at(0, 0, 0, 0)
        val dt2 = date(2023, 12, 25).at(0, 0, 0, 0)
        val args = DateTimeDifference.new(dt2).largest(Unit.Year).smallest(Unit.Month).mode(RoundMode.Expand)
        run {
            check(when (val tryResult = dt1.until(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 2.years().fieldwise())
        }
        // Time units.
        val dt11 = date(2000, 5, 2).at(0, 0, 0, 0)
        val dt21 = date(2000, 5, 2).at(1, 59, 59, 0)
        val args1 = DateTimeDifference.new(dt21).largest(Unit.Hour).smallest(Unit.Minute).mode(RoundMode.Expand)
        run {
            check(when (val tryResult = dt11.until(args1)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 2.hours().fieldwise())
        }
        // Both.
        val dt12 = date(1970, 1, 1).at(0, 0, 0, 0)
        val dt22 = date(1971, 12, 31).at(23, 59, 59, 999999999)
        val args2 = DateTimeDifference.new(dt22).largest(Unit.Year).smallest(Unit.Microsecond).mode(RoundMode.Expand)
        run {
            check(when (val tryResult = dt12.until(args2)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 2.years().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/until/round-negative-duration.js
     */
    @kotlin.test.Test
    public fun roundNegativeDuration(): Result {
        val dt1 = date(2000, 5, 2).at(12, 0, 0, 0)
        val dt2 = date(2000, 5, 5).at(0, 0, 0, 0)
        val args = DateTimeDifference.new(dt1).smallest(Unit.Day).increment(2)
        run {
            check(when (val tryResult = dt2.until(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == -2.days().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/until/round-relative-to-receiver.js
     */
    @kotlin.test.Test
    public fun roundRelativeToReceiver(): Result {
        val dt1 = date(2019, 1, 1).at(0, 0, 0, 0)
        val dt2 = date(2020, 7, 2).at(0, 0, 0, 0)
        val args = DateTimeDifference.new(dt2).smallest(Unit.Year).mode(RoundMode.HalfExpand)
        run {
            check(when (val tryResult = dt1.until(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 2.years().fieldwise())
        }
        val args1 = DateTimeDifference.new(dt1).smallest(Unit.Year).mode(RoundMode.HalfExpand)
        run {
            check(when (val tryResult = dt2.until(args1)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == -1.years().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/until/roundingincrement-basic.js
     */
    @kotlin.test.Test
    public fun roundingincrementBasic(): Result {
        val dt1 = date(2019, 1, 8).at(8, 22, 36, 123456789)
        val dt2 = date(2021, 9, 7).at(12, 39, 40, 987654321)
        val args = DateTimeDifference.new(dt2).smallest(Unit.Hour).mode(RoundMode.HalfExpand).increment(3)
        run {
            check(when (val tryResult = dt1.until(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 973.days().hours(3).fieldwise())
        }
        val args1 = DateTimeDifference.new(dt2).smallest(Unit.Minute).mode(RoundMode.HalfExpand).increment(30)
        run {
            check(when (val tryResult = dt1.until(args1)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 973.days().hours(4).minutes(30).fieldwise())
        }
        val args2 = DateTimeDifference.new(dt2).smallest(Unit.Second).mode(RoundMode.HalfExpand).increment(15)
        run {
            check(when (val tryResult = dt1.until(args2)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 973.days().hours(4).minutes(17).seconds(0).fieldwise())
        }
        val args3 = DateTimeDifference.new(dt2).smallest(Unit.Millisecond).mode(RoundMode.HalfExpand).increment(10)
        run {
            check(when (val tryResult = dt1.until(args3)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 973.days().hours(4).minutes(17).seconds(4).milliseconds(860).fieldwise())
        }
        val args4 = DateTimeDifference.new(dt2).smallest(Unit.Microsecond).mode(RoundMode.HalfExpand).increment(10)
        run {
            check(when (val tryResult = dt1.until(args4)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 973.days().hours(4).minutes(17).seconds(4).milliseconds(864).microseconds(200).fieldwise())
        }
        val args5 = DateTimeDifference.new(dt2).smallest(Unit.Nanosecond).mode(RoundMode.HalfExpand).increment(10)
        run {
            check(when (val tryResult = dt1.until(args5)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 973.days().hours(4).minutes(17).seconds(4).milliseconds(864).microseconds(197).nanoseconds(530).fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/until/roundingincrement-cleanly-divides.js
     */
    @kotlin.test.Test
    public fun roundingincrementCleanlyDivides() {
        val dt1 = date(2019, 1, 8).at(8, 22, 36, 123456789)
        val dt2 = date(2021, 9, 7).at(12, 39, 40, 987654321)
        for (increment in listOf(1, 2, 3, 4, 6, 8, 12)) {
            val args = DateTimeDifference.new(dt2).smallest(Unit.Hour).increment(increment)
            check(dt1.until(args).isOk())
        }
        for (unit in listOf(Unit.Minute, Unit.Second)) {
            for (increment1 in listOf(1, 2, 3, 4, 5, 6, 10, 12, 15, 20, 30)) {
                val args1 = DateTimeDifference.new(dt2).smallest(unit).increment(increment1)
                check(dt1.until(args1).isOk())
            }
        }
        for (unit1 in listOf(Unit.Millisecond, Unit.Microsecond, Unit.Nanosecond)) {
            val increments = listOf(1, 2, 4, 5, 8, 10, 20, 25, 40, 50, 100, 125, 200, 250, 500)
            for (increment2 in increments) {
                val args2 = DateTimeDifference.new(dt2).smallest(unit1).increment(increment2)
                check(dt1.until(args2).isOk())
            }
        }
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/until/roundingincrement-does-not-divide.js
     */
    @kotlin.test.Test
    public fun roundingincrementDoesNotDivide() {
        val dt1 = date(2019, 1, 8).at(8, 22, 36, 123456789)
        val dt2 = date(2021, 9, 7).at(12, 39, 40, 987654321)
        val nonDivisible = listOf(Pair(Unit.Hour, 11), Pair(Unit.Minute, 29), Pair(Unit.Second, 29), Pair(Unit.Millisecond, 29), Pair(Unit.Microsecond, 29), Pair(Unit.Nanosecond, 29))
        for ((unit, increment) in nonDivisible) {
            val args = DateTimeDifference.new(dt2).smallest(unit).increment(increment)
            check(dt1.until(args).isErr())
        }
        val equalDivisibleUnits = listOf(Pair(Unit.Hour, 24), Pair(Unit.Minute, 60), Pair(Unit.Second, 60), Pair(Unit.Millisecond, 1000), Pair(Unit.Microsecond, 1000), Pair(Unit.Nanosecond, 1000))
        for ((unit1, increment1) in equalDivisibleUnits) {
            val args1 = DateTimeDifference.new(dt2).smallest(unit1).increment(increment1)
            check(dt1.until(args1).isErr())
        }
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/until/roundingmode-ceil.js
     *
     * We just test ceil and rely on the span specific tests to cover the other
     * rounding modes.
     */
    @kotlin.test.Test
    public fun roundingmodeCeil(): Result {
        val dt1 = date(2019, 1, 8).at(8, 22, 36, 123456789)
        val dt2 = date(2021, 9, 7).at(12, 39, 40, 987654289)
        val mkargs =
            { smallest, dt ->
                DateTimeDifference.new(dt).smallest(smallest).mode(RoundMode.Ceil)
            }
        run {
            check(when (val tryResult = dt1.until(mkargs(Unit.Year, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 3.years().fieldwise())
        }
        run {
            check(when (val tryResult = dt1.until(mkargs(Unit.Month, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 32.months().fieldwise())
        }
        run {
            check(when (val tryResult = dt1.until(mkargs(Unit.Week, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 140.weeks().fieldwise())
        }
        run {
            check(when (val tryResult = dt1.until(mkargs(Unit.Day, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 974.days().fieldwise())
        }
        var span = 973.days()
        run {
            check(when (val tryResult = dt1.until(mkargs(Unit.Hour, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.hours(5).fieldwise())
        }
        span = span.hours(4)
        run {
            check(when (val tryResult = dt1.until(mkargs(Unit.Minute, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.minutes(18).fieldwise())
        }
        span = span.minutes(17)
        run {
            check(when (val tryResult = dt1.until(mkargs(Unit.Second, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.seconds(5).fieldwise())
        }
        span = span.seconds(4)
        run {
            check(when (val tryResult = dt1.until(mkargs(Unit.Millisecond, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.milliseconds(865).fieldwise())
        }
        span = span.milliseconds(864)
        run {
            check(when (val tryResult = dt1.until(mkargs(Unit.Microsecond, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.microseconds(198).fieldwise())
        }
        span = span.microseconds(197)
        run {
            check(when (val tryResult = dt1.until(mkargs(Unit.Nanosecond, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.nanoseconds(500).fieldwise())
        }
        run {
            check(when (val tryResult = dt2.until(mkargs(Unit.Year, dt1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == -2.years().fieldwise())
        }
        run {
            check(when (val tryResult = dt2.until(mkargs(Unit.Month, dt1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == -31.months().fieldwise())
        }
        run {
            check(when (val tryResult = dt2.until(mkargs(Unit.Week, dt1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == -139.weeks().fieldwise())
        }
        run {
            check(when (val tryResult = dt2.until(mkargs(Unit.Day, dt1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == -973.days().fieldwise())
        }
        var span1 = -973.days()
        run {
            check(when (val tryResult = dt2.until(mkargs(Unit.Hour, dt1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span1.hours(4).fieldwise())
        }
        span1 = span1.hours(4)
        run {
            check(when (val tryResult = dt2.until(mkargs(Unit.Minute, dt1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span1.minutes(17).fieldwise())
        }
        span1 = span1.minutes(17)
        run {
            check(when (val tryResult = dt2.until(mkargs(Unit.Second, dt1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span1.seconds(4).fieldwise())
        }
        span1 = span1.seconds(4)
        run {
            check(when (val tryResult = dt2.until(mkargs(Unit.Millisecond, dt1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span1.milliseconds(864).fieldwise())
        }
        span1 = span1.milliseconds(864)
        run {
            check(when (val tryResult = dt2.until(mkargs(Unit.Microsecond, dt1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span1.microseconds(197).fieldwise())
        }
        span1 = span1.microseconds(197)
        run {
            check(when (val tryResult = dt2.until(mkargs(Unit.Nanosecond, dt1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span1.nanoseconds(500).fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/until/subseconds.js
     */
    @kotlin.test.Test
    public fun subseconds(): Result {
        val dt1 = date(2020, 2, 1).at(0, 0, 0, 0)
        val dt2 = date(2020, 2, 2).at(0, 0, 0, 250250250)
        run {
            check(when (val tryResult = dt1.until(Pair(Unit.Millisecond, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 86400250.milliseconds().microseconds(250).nanoseconds(250).fieldwise())
        }
        run {
            check(when (val tryResult = dt1.until(Pair(Unit.Microsecond, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 86400250250L.microseconds().nanoseconds(250).fieldwise())
        }
        run {
            check(when (val tryResult = dt1.until(Pair(Unit.Nanosecond, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 86400250250250L.nanoseconds().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/until/units-changed.js
     */
    @kotlin.test.Test
    public fun unitsChanged(): Result {
        val dt1 = date(2020, 2, 1).at(0, 0, 0, 0)
        val dt2 = date(2021, 2, 1).at(0, 0, 0, 0)
        run {
            check(when (val tryResult = dt1.until(Pair(Unit.Year, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.year().fieldwise())
        }
        run {
            check(when (val tryResult = dt1.until(Pair(Unit.Month, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 12.months().fieldwise())
        }
        run {
            check(when (val tryResult = dt1.until(Pair(Unit.Week, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 52.weeks().days(2).fieldwise())
        }
        run {
            check(when (val tryResult = dt1.until(Pair(Unit.Day, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 366.days().fieldwise())
        }
        run {
            check(when (val tryResult = dt1.until(Pair(Unit.Hour, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 8784.hours().fieldwise())
        }
        run {
            check(when (val tryResult = dt1.until(Pair(Unit.Minute, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 527040.minutes().fieldwise())
        }
        run {
            check(when (val tryResult = dt1.until(Pair(Unit.Second, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 31622400.seconds().fieldwise())
        }
        run {
            check(when (val tryResult = dt1.until(Pair(Unit.Millisecond, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 31622400000L.milliseconds().fieldwise())
        }
        run {
            check(when (val tryResult = dt1.until(Pair(Unit.Microsecond, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 31622400000000L.microseconds().fieldwise())
        }
        run {
            check(when (val tryResult = dt1.until(Pair(Unit.Nanosecond, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 31622400000000000L.nanoseconds().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/until/weeks-months-mutually-exclusive.js
     */
    @kotlin.test.Test
    public fun weeksMonthsMutuallyExclusive(): Result {
        val dt1 = date(1976, 11, 18).at(15, 23, 30, 123456789)
        val dt2 = dt1 + 42.days().hours(3)
        check(when (val tryResult = dt1.until(Pair(Unit.Week, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "P6WT3H")
        check(when (val tryResult = dt1.until(Pair(Unit.Month, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "P1M12DT3H")
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/until/wrapping-at-end-of-month.js
     */
    @kotlin.test.Test
    public fun wrappingAtEndOfMonth(): Result {
        val mkdt = { year, month, day -> date(year, month, day).at(0, 0, 0, 0) }
        // Span between end of longer month to end of following shorter month.
        val end = mkdt(1970, 2, 28)
        for (largest in listOf(Unit.Year, Unit.Month)) {
            run {
                check(when (val tryResult = mkdt(1970, 1, 28).until(Pair(largest, end))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.month().fieldwise())
            }
            run {
                check(when (val tryResult = mkdt(1970, 1, 29).until(Pair(largest, end))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 30.days().fieldwise())
            }
            run {
                check(when (val tryResult = mkdt(1970, 1, 30).until(Pair(largest, end))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 29.days().fieldwise())
            }
            run {
                check(when (val tryResult = mkdt(1970, 1, 31).until(Pair(largest, end))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 28.days().fieldwise())
            }
        }
        // Span between end of leap-year January to end of leap-year February.
        val end1 = mkdt(1972, 2, 29)
        for (largest1 in listOf(Unit.Year, Unit.Month)) {
            run {
                check(when (val tryResult = mkdt(1972, 1, 29).until(Pair(largest1, end1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.month().fieldwise())
            }
            run {
                check(when (val tryResult = mkdt(1972, 1, 30).until(Pair(largest1, end1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 30.days().fieldwise())
            }
            run {
                check(when (val tryResult = mkdt(1972, 1, 31).until(Pair(largest1, end1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 29.days().fieldwise())
            }
        }
        // Span between end of longer month to end of not-immediately-following
        // shorter month.
        val end2 = mkdt(1970, 11, 30)
        for (largest2 in listOf(Unit.Year, Unit.Month)) {
            run {
                check(when (val tryResult = mkdt(1970, 8, 30).until(Pair(largest2, end2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 3.months().fieldwise())
            }
            run {
                check(when (val tryResult = mkdt(1970, 8, 31).until(Pair(largest2, end2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 2.months().days(30).fieldwise())
            }
        }
        // Span between end of longer month in one year to shorter month in
        // later year.
        val end3 = mkdt(1973, 4, 30)
        run {
            check(when (val tryResult = mkdt(1970, 12, 30).until(Pair(Unit.Month, end3))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 28.months().fieldwise())
        }
        run {
            check(when (val tryResult = mkdt(1970, 12, 30).until(Pair(Unit.Year, end3))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 2.years().months(4).fieldwise())
        }
        run {
            check(when (val tryResult = mkdt(1970, 12, 31).until(Pair(Unit.Month, end3))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 27.months().days(30).fieldwise())
        }
        run {
            check(when (val tryResult = mkdt(1970, 12, 31).until(Pair(Unit.Year, end3))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 2.years().months(3).days(30).fieldwise())
        }
        run {
            check(when (val tryResult = mkdt(1970, 1, 29).until(Pair(Unit.Month, mkdt(1970, 3, 28)))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.month().days(28).fieldwise())
        }
        run {
            check(when (val tryResult = mkdt(1970, 1, 31).until(Pair(Unit.Year, mkdt(1971, 5, 30)))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.year().months(3).days(30).fieldwise())
        }
        // Test that 1-day backoff to maintain date/time sign compatibility
        // backs-off from correct end while moving *backwards*
        // in time and does not interfere with month boundaries.
        //
        // See: https://github.com/tc39/proposal-temporal/issues/2820
        val dt1 = date(2023, 2, 28).at(3, 0, 0, 0)
        val dt2 = date(2023, 4, 1).at(2, 0, 0, 0)
        run {
            check(when (val tryResult = dt1.until(Pair(Unit.Year, dt2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.month().days(3).hours(23).fieldwise())
        }
        // Test that 1-day backoff to maintain date/time sign compatibility
        // backs-off from correct end while moving *forwards* in time and does not
        // interfere with month boundaries.
        //
        // See: https://github.com/tc39/proposal-temporal/issues/2820
        val dt11 = date(2023, 3, 1).at(2, 0, 0, 0)
        val dt21 = date(2023, 1, 1).at(3, 0, 0, 0)
        run {
            check(when (val tryResult = dt11.until(Pair(Unit.Year, dt21))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == -1.month().days(30).hours(23).fieldwise())
        }
        return RustResult.Ok(Unit)
    }
}
