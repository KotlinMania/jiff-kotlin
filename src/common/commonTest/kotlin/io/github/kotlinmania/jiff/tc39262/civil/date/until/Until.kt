// port-lint: tests tests/tc39_262/civil/date/until.rs
package io.github.kotlinmania.jiff.tc39262.civil.date.until

import io.github.kotlinmania.jiff.tc39262.Result
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

public class UntilTests {
    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDate/prototype/until/basic.js
     */
    @kotlin.test.Test
    public fun basic() {
        val d1 = date(1969, 7, 24)
        val d2 = date(1969, 10, 5)
        run {
            check(d2 - d1.fieldwise() == 73.days().fieldwise())
        }
        val d21 = date(1996, 3, 3)
        run {
            check(d21 - d1.fieldwise() == 9719.days().fieldwise())
        }
        val d22 = date(2019, 7, 24)
        run {
            check(d22 - d1.fieldwise() == 18262.days().fieldwise())
        }
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDate/prototype/until/largestunit-higher-units.js
     */
    @kotlin.test.Test
    public fun largestunitHigherUnits(): Result {
        val d1 = date(1969, 7, 24)
        val d2 = date(2019, 7, 24)
        run {
            check(when (val tryResult = d1.until(Pair(Unit.Year, d2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 50.years().fieldwise())
        }
        val d11 = date(2020, 2, 1)
        val d21 = date(2021, 2, 1)
        run {
            check(when (val tryResult = d11.until(Pair(Unit.Year, d21))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.year().fieldwise())
        }
        run {
            check(when (val tryResult = d11.until(Pair(Unit.Month, d21))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 12.months().fieldwise())
        }
        run {
            check(when (val tryResult = d11.until(Pair(Unit.Week, d21))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 52.weeks().days(2).fieldwise())
        }
        val d12 = date(2021, 2, 28)
        val d22 = date(2022, 2, 28)
        run {
            check(when (val tryResult = d12.until(Pair(Unit.Year, d22))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.year().fieldwise())
        }
        run {
            check(when (val tryResult = d12.until(Pair(Unit.Month, d22))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 12.months().fieldwise())
        }
        run {
            check(when (val tryResult = d12.until(Pair(Unit.Week, d22))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 52.weeks().days(1).fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDate/prototype/until/largestunit-smallestunit-mismatch.js
     */
    @kotlin.test.Test
    public fun largestunitSmallestunitMismatch() {
        val d1 = date(2000, 5, 2)
        val d2 = date(2001, 6, 3)
        val units = listOf(Unit.Year, Unit.Month, Unit.Week, Unit.Day)
        for (largest in 1 until units.len()) {
            for (smallest in 0 until largest) {
                val (largest1, smallest1) = Pair(units[largest], units[smallest])
                val args = DateDifference.new(d2).largest(largest1).smallest(smallest1)
                check(d1.until(args).isErr()) { "Date::until should fail with largest units $largest and smallest units $smallest" }
            }
        }
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDate/prototype/until/round-cross-unit-boundary.js
     */
    @kotlin.test.Test
    public fun roundCrossUnitBoundary(): Result {
        val d1 = date(2022, 1, 1)
        val d2 = date(2023, 12, 25)
        val args = DateDifference.new(d2).largest(Unit.Year).smallest(Unit.Month).mode(RoundMode.Expand)
        run {
            check(when (val tryResult = d1.until(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 2.years().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDate/prototype/until/rounding-relative.js
     */
    @kotlin.test.Test
    public fun roundingRelative(): Result {
        val d1 = date(2019, 1, 1)
        val d2 = date(2019, 2, 15)
        val args = DateDifference.new(d2).smallest(Unit.Month).mode(RoundMode.HalfExpand)
        run {
            check(when (val tryResult = d1.until(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 2.months().fieldwise())
        }
        val args1 = DateDifference.new(d1).smallest(Unit.Month).mode(RoundMode.HalfExpand)
        run {
            check(when (val tryResult = d2.until(args1)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == -1.month().fieldwise())
        }
        val cases = listOf(listOf("2019-03-01", "2019-01-29", 1, 1), listOf("2019-01-29", "2019-03-01", -1, -3), listOf("2019-03-29", "2019-01-30", 1, 29), listOf("2019-01-30", "2019-03-29", -1, -29), listOf("2019-03-30", "2019-01-31", 1, 30), listOf("2019-01-31", "2019-03-30", -1, -28), listOf("2019-03-31", "2019-01-31", 2, 0), listOf("2019-01-31", "2019-03-31", -2, 0))
        for ((end, start, months, days) in cases) {
            val (start1: Date, end1: Date) = Pair(when (val tryResult = start.parse(Date::parse)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }, when (val tryResult = end.parse(Date::parse)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) })
            val span = when (val tryResult = start1.until(Pair(Unit.Month, end1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
            run {
                check(span.fieldwise() == Span.new().months(months).days(days).fieldwise())
            }
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDate/prototype/until/roundingincrement.js
     */
    @kotlin.test.Test
    public fun roundingincrement(): Result {
        val d1 = date(2019, 1, 8)
        val d2 = date(2021, 9, 7)
        val args = DateDifference.new(d2).smallest(Unit.Year).mode(RoundMode.HalfExpand).increment(4)
        run {
            check(when (val tryResult = d1.until(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 4.years().fieldwise())
        }
        val args1 = DateDifference.new(d2).smallest(Unit.Month).mode(RoundMode.HalfExpand).increment(10)
        run {
            check(when (val tryResult = d1.until(args1)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 30.months().fieldwise())
        }
        val args2 = DateDifference.new(d2).smallest(Unit.Week).mode(RoundMode.HalfExpand).increment(12)
        run {
            check(when (val tryResult = d1.until(args2)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 144.weeks().fieldwise())
        }
        val args3 = DateDifference.new(d2).smallest(Unit.Day).mode(RoundMode.HalfExpand).increment(100)
        run {
            check(when (val tryResult = d1.until(args3)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1000.days().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDate/prototype/until/roundingmode-ceil.js
     *
     * We just test one rounding mode and rely on tests for span rounding
     * specifically to cover the other modes.
     */
    @kotlin.test.Test
    public fun roundingmodeCeil(): Result {
        val d1 = date(2019, 1, 8)
        val d2 = date(2021, 9, 7)
        val args = DateDifference.new(d2).smallest(Unit.Year).mode(RoundMode.Ceil)
        run {
            check(when (val tryResult = d1.until(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 3.years().fieldwise())
        }
        val args1 = DateDifference.new(d1).smallest(Unit.Year).mode(RoundMode.Ceil)
        run {
            check(when (val tryResult = d2.until(args1)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == -2.years().fieldwise())
        }
        val args2 = DateDifference.new(d2).smallest(Unit.Month).mode(RoundMode.Ceil)
        run {
            check(when (val tryResult = d1.until(args2)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 32.months().fieldwise())
        }
        val args3 = DateDifference.new(d1).smallest(Unit.Month).mode(RoundMode.Ceil)
        run {
            check(when (val tryResult = d2.until(args3)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == -31.months().fieldwise())
        }
        val args4 = DateDifference.new(d2).smallest(Unit.Week).mode(RoundMode.Ceil)
        run {
            check(when (val tryResult = d1.until(args4)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 139.weeks().fieldwise())
        }
        val args5 = DateDifference.new(d1).smallest(Unit.Week).mode(RoundMode.Ceil)
        run {
            check(when (val tryResult = d2.until(args5)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == -139.weeks().fieldwise())
        }
        val args6 = DateDifference.new(d2).smallest(Unit.Day).mode(RoundMode.Ceil)
        run {
            check(when (val tryResult = d1.until(args6)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 973.days().fieldwise())
        }
        val args7 = DateDifference.new(d1).smallest(Unit.Day).mode(RoundMode.Ceil)
        run {
            check(when (val tryResult = d2.until(args7)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == -973.days().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDate/prototype/until/smallestunit-higher-units.js
     */
    @kotlin.test.Test
    public fun smallestunitHigherUnits(): Result {
        val d1 = date(2019, 1, 8)
        val d2 = date(2021, 9, 7)
        val args = DateDifference.new(d2).smallest(Unit.Year).mode(RoundMode.HalfExpand)
        run {
            check(when (val tryResult = d1.until(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 3.years().fieldwise())
        }
        val args1 = DateDifference.new(d2).smallest(Unit.Month).mode(RoundMode.HalfExpand)
        run {
            check(when (val tryResult = d1.until(args1)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 32.months().fieldwise())
        }
        val args2 = DateDifference.new(d2).smallest(Unit.Week).mode(RoundMode.HalfExpand)
        run {
            check(when (val tryResult = d1.until(args2)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 139.weeks().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDate/prototype/until/weeks-months.js
     */
    @kotlin.test.Test
    public fun weeksMonths(): Result {
        val d1 = date(1969, 7, 24)
        val d2 = date(1969, 9, 4)
        run {
            check(when (val tryResult = d1.until(Pair(Unit.Week, d2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 6.weeks().fieldwise())
        }
        run {
            check(when (val tryResult = d1.until(Pair(Unit.Month, d2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.month().days(11).fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDate/prototype/until/wrapping-at-end-of-month.js
     */
    @kotlin.test.Test
    public fun wrappingAtEndOfMonth(): Result {
        // Span between end of longer month to end of following shorter month.
        val end = date(1970, 2, 28)
        for (largest in listOf(Unit.Year, Unit.Month)) {
            run {
                check(when (val tryResult = date(1970, 1, 28).until(Pair(largest, end))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.month().fieldwise())
            }
            run {
                check(when (val tryResult = date(1970, 1, 29).until(Pair(largest, end))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 30.days().fieldwise())
            }
            run {
                check(when (val tryResult = date(1970, 1, 30).until(Pair(largest, end))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 29.days().fieldwise())
            }
            run {
                check(when (val tryResult = date(1970, 1, 31).until(Pair(largest, end))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 28.days().fieldwise())
            }
        }
        // Span between end of leap-year January to end of leap-year February.
        val end1 = date(1972, 2, 29)
        for (largest1 in listOf(Unit.Year, Unit.Month)) {
            run {
                check(when (val tryResult = date(1972, 1, 29).until(Pair(largest1, end1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.month().fieldwise())
            }
            run {
                check(when (val tryResult = date(1972, 1, 30).until(Pair(largest1, end1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 30.days().fieldwise())
            }
            run {
                check(when (val tryResult = date(1972, 1, 31).until(Pair(largest1, end1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 29.days().fieldwise())
            }
        }
        // Span between end of longer month to end of not-immediately-following
        // shorter month.
        val end2 = date(1970, 11, 30)
        for (largest2 in listOf(Unit.Year, Unit.Month)) {
            run {
                check(when (val tryResult = date(1970, 8, 30).until(Pair(largest2, end2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 3.months().fieldwise())
            }
            run {
                check(when (val tryResult = date(1970, 8, 31).until(Pair(largest2, end2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 2.months().days(30).fieldwise())
            }
        }
        // Span between end of longer month in one year to shorter month in
        // later year.
        val end3 = date(1973, 4, 30)
        run {
            check(when (val tryResult = date(1970, 12, 30).until(Pair(Unit.Month, end3))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 28.months().fieldwise())
        }
        run {
            check(when (val tryResult = date(1970, 12, 30).until(Pair(Unit.Year, end3))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 2.years().months(4).fieldwise())
        }
        run {
            check(when (val tryResult = date(1970, 12, 31).until(Pair(Unit.Month, end3))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 27.months().days(30).fieldwise())
        }
        run {
            check(when (val tryResult = date(1970, 12, 31).until(Pair(Unit.Year, end3))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 2.years().months(3).days(30).fieldwise())
        }
        run {
            check(when (val tryResult = date(1970, 1, 29).until(Pair(Unit.Month, date(1970, 3, 28)))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.month().days(28).fieldwise())
        }
        run {
            check(when (val tryResult = date(1970, 1, 31).until(Pair(Unit.Year, date(1971, 5, 30)))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 1.year().months(3).days(30).fieldwise())
        }
        return RustResult.Ok(Unit)
    }
}
