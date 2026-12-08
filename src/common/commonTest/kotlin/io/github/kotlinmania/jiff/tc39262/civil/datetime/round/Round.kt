// port-lint: tests tests/tc39_262/civil/datetime/round.rs
package io.github.kotlinmania.jiff.tc39262.civil.datetime.round

import io.github.kotlinmania.jiff.tc39262.Result
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

public class RoundTests {
    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainDateTime/prototype/round/balance.js
     */
    @kotlin.test.Test
    public fun balance(): Result {
        val dt = date(1976, 11, 18).at(23, 59, 59, 999999999)
        val expected = date(1976, 11, 19).at(0, 0, 0, 0)
        check(when (val tryResult = dt.round(Unit.Day)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == expected)
        check(when (val tryResult = dt.round(Unit.Hour)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == expected)
        check(when (val tryResult = dt.round(Unit.Minute)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == expected)
        check(when (val tryResult = dt.round(Unit.Second)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == expected)
        check(when (val tryResult = dt.round(Unit.Millisecond)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == expected)
        check(when (val tryResult = dt.round(Unit.Microsecond)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == expected)
        check(when (val tryResult = dt.round(Unit.Nanosecond)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == dt)
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainDateTime/prototype/round/limits.js
     *
     * DIFFERENCE: Temporal and Jiff have different maximums, so we use our own
     * values here.
     */
    @kotlin.test.Test
    public fun limits(): Result {
        val dt = date(9999, 12, 31).at(23, 59, 59, 999999999)
        check(dt.round(Unit.Day).isErr())
        check(dt.round(Unit.Microsecond).isErr())
        val dt1 = date(9999, 12, 31).at(23, 59, 59, 999999499)
        check(dt1.round(Unit.Day).isErr())
        check(when (val tryResult = dt1.round(Unit.Microsecond)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == date(9999, 12, 31).at(23, 59, 59, 999999000))
        val dt2 = date(-9999, 1, 1).at(0, 0, 0, 1)
        check(when (val tryResult = dt2.round(DateTimeRound.new().smallest(Unit.Microsecond).mode(RoundMode.Floor))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == date(-9999, 1, 1).at(0, 0, 0, 0))
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/round/rounding-direction.js
     */
    @kotlin.test.Test
    public fun roundingDirection(): Result {
        val dt = date(-99, 12, 15).at(12, 0, 0, 500000000)
        val args = DateTimeRound.new().smallest(Unit.Second).mode(RoundMode.Floor)
        check(when (val tryResult = dt.round(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == date(-99, 12, 15).at(12, 0, 0, 0))
        val args1 = DateTimeRound.new().smallest(Unit.Second).mode(RoundMode.Trunc)
        check(when (val tryResult = dt.round(args1)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == date(-99, 12, 15).at(12, 0, 0, 0))
        val args2 = DateTimeRound.new().smallest(Unit.Second).mode(RoundMode.Ceil)
        check(when (val tryResult = dt.round(args2)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == date(-99, 12, 15).at(12, 0, 1, 0))
        val args3 = DateTimeRound.new().smallest(Unit.Second).mode(RoundMode.HalfExpand)
        check(when (val tryResult = dt.round(args3)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == date(-99, 12, 15).at(12, 0, 1, 0))
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/round/roundingincrement-divides.js
     */
    @kotlin.test.Test
    public fun roundingincrementDivides() {
        val dt = date(1976, 11, 18).at(14, 23, 30, 123456789)
        for (increment in listOf(1, 2, 3, 4, 6, 8, 12)) {
            check(dt.round(Pair(Unit.Hour, increment)).isOk())
        }
        for (unit in listOf(Unit.Minute, Unit.Second)) {
            for (increment1 in listOf(1, 2, 3, 4, 5, 6, 10, 12, 15, 20, 30)) {
                check(dt.round(Pair(unit, increment1)).isOk())
            }
        }
        for (unit1 in listOf(Unit.Millisecond, Unit.Microsecond, Unit.Nanosecond)) {
            val increments = listOf(1, 2, 4, 5, 8, 10, 20, 25, 40, 50, 100, 125, 200, 250, 500)
            for (increment2 in increments) {
                check(dt.round(Pair(unit1, increment2)).isOk())
            }
        }
        val nextIncrements = listOf(Pair(Unit.Hour, 23), Pair(Unit.Minute, 60), Pair(Unit.Second, 60), Pair(Unit.Millisecond, 1000), Pair(Unit.Microsecond, 1000), Pair(Unit.Nanosecond, 1000))
        for ((unit2, increment3) in nextIncrements) {
            check(dt.round(Pair(unit2, increment3)).isErr())
        }
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/round/roundingincrement-does-not-divide.js
     */
    @kotlin.test.Test
    public fun roundingincrementDoesNotDivide() {
        val dt = date(1976, 11, 18).at(14, 23, 30, 123456789)
        val units = listOf(Unit.Day, Unit.Hour, Unit.Minute, Unit.Second, Unit.Millisecond, Unit.Microsecond, Unit.Nanosecond)
        for (unit in units) {
            check(dt.round(Pair(unit, 29)).isErr())
        }
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/round/roundingincrement-one-day.js
     */
    @kotlin.test.Test
    public fun roundingincrementOneDay(): Result {
        val dt = date(1976, 11, 18).at(14, 23, 30, 123456789)
        check(when (val tryResult = dt.round(Pair(Unit.Day, 1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == date(1976, 11, 19).at(0, 0, 0, 0))
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/round/roundingmode-basic.js
     */
    @kotlin.test.Test
    public fun roundingmodeBasic(): Result {
        val dt = date(1976, 11, 18).at(14, 23, 30, 123456789)
        check(when (val tryResult = dt.round(Pair(Unit.Hour, 4))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == date(1976, 11, 18).at(16, 0, 0, 0))
        check(when (val tryResult = dt.round(Pair(Unit.Minute, 15))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == date(1976, 11, 18).at(14, 30, 0, 0))
        check(when (val tryResult = dt.round(Pair(Unit.Second, 30))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == date(1976, 11, 18).at(14, 23, 30, 0))
        check(when (val tryResult = dt.round(Pair(Unit.Millisecond, 10))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == date(1976, 11, 18).at(14, 23, 30, 120000000))
        check(when (val tryResult = dt.round(Pair(Unit.Microsecond, 10))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == date(1976, 11, 18).at(14, 23, 30, 123460000))
        check(when (val tryResult = dt.round(Pair(Unit.Nanosecond, 10))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == date(1976, 11, 18).at(14, 23, 30, 123456790))
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/round/roundingmode-ceil.js
     */
    @kotlin.test.Test
    public fun roundingmodeCeil(): Result {
        val dt = date(1976, 11, 18).at(14, 23, 30, 123987500)
        val mode = RoundMode.Ceil
        val expected = listOf(Pair(Unit.Day, date(1976, 11, 19).at(0, 0, 0, 0)), Pair(Unit.Hour, date(1976, 11, 18).at(15, 0, 0, 0)), Pair(Unit.Minute, date(1976, 11, 18).at(14, 24, 0, 0)), Pair(Unit.Second, date(1976, 11, 18).at(14, 23, 31, 0)), Pair(Unit.Millisecond, date(1976, 11, 18).at(14, 23, 30, 124000000)), Pair(Unit.Microsecond, date(1976, 11, 18).at(14, 23, 30, 123988000)), Pair(Unit.Nanosecond, date(1976, 11, 18).at(14, 23, 30, 123987500)))
        for ((unit, expected1) in expected) {
            val args = DateTimeRound.new().smallest(unit).mode(mode)
            check(when (val tryResult = dt.round(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == expected1)
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/round/roundingmode-expand.js
     */
    @kotlin.test.Test
    public fun roundingmodeExpand(): Result {
        val dt = date(1976, 11, 18).at(14, 23, 30, 123987500)
        val mode = RoundMode.Expand
        val expected = listOf(Pair(Unit.Day, date(1976, 11, 19).at(0, 0, 0, 0)), Pair(Unit.Hour, date(1976, 11, 18).at(15, 0, 0, 0)), Pair(Unit.Minute, date(1976, 11, 18).at(14, 24, 0, 0)), Pair(Unit.Second, date(1976, 11, 18).at(14, 23, 31, 0)), Pair(Unit.Millisecond, date(1976, 11, 18).at(14, 23, 30, 124000000)), Pair(Unit.Microsecond, date(1976, 11, 18).at(14, 23, 30, 123988000)), Pair(Unit.Nanosecond, date(1976, 11, 18).at(14, 23, 30, 123987500)))
        for ((unit, expected1) in expected) {
            val args = DateTimeRound.new().smallest(unit).mode(mode)
            check(when (val tryResult = dt.round(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == expected1)
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/round/roundingmode-floor.js
     */
    @kotlin.test.Test
    public fun roundingmodeFloor(): Result {
        val dt = date(1976, 11, 18).at(14, 23, 30, 123987500)
        val mode = RoundMode.Floor
        val expected = listOf(Pair(Unit.Day, date(1976, 11, 18).at(0, 0, 0, 0)), Pair(Unit.Hour, date(1976, 11, 18).at(14, 0, 0, 0)), Pair(Unit.Minute, date(1976, 11, 18).at(14, 23, 0, 0)), Pair(Unit.Second, date(1976, 11, 18).at(14, 23, 30, 0)), Pair(Unit.Millisecond, date(1976, 11, 18).at(14, 23, 30, 123000000)), Pair(Unit.Microsecond, date(1976, 11, 18).at(14, 23, 30, 123987000)), Pair(Unit.Nanosecond, date(1976, 11, 18).at(14, 23, 30, 123987500)))
        for ((unit, expected1) in expected) {
            val args = DateTimeRound.new().smallest(unit).mode(mode)
            check(when (val tryResult = dt.round(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == expected1)
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/round/roundingmode-halfCeil.js
     */
    @kotlin.test.Test
    public fun roundingmodeHalfceil(): Result {
        val dt = date(1976, 11, 18).at(14, 23, 30, 123987500)
        val mode = RoundMode.HalfCeil
        val expected = listOf(Pair(Unit.Day, date(1976, 11, 19).at(0, 0, 0, 0)), Pair(Unit.Hour, date(1976, 11, 18).at(14, 0, 0, 0)), Pair(Unit.Minute, date(1976, 11, 18).at(14, 24, 0, 0)), Pair(Unit.Second, date(1976, 11, 18).at(14, 23, 30, 0)), Pair(Unit.Millisecond, date(1976, 11, 18).at(14, 23, 30, 124000000)), Pair(Unit.Microsecond, date(1976, 11, 18).at(14, 23, 30, 123988000)), Pair(Unit.Nanosecond, date(1976, 11, 18).at(14, 23, 30, 123987500)))
        for ((unit, expected1) in expected) {
            val args = DateTimeRound.new().smallest(unit).mode(mode)
            check(when (val tryResult = dt.round(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == expected1)
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/round/roundingmode-halfEven.js
     */
    @kotlin.test.Test
    public fun roundingmodeHalfeven(): Result {
        val dt = date(1976, 11, 18).at(14, 23, 30, 123987500)
        val mode = RoundMode.HalfEven
        val expected = listOf(Pair(Unit.Day, date(1976, 11, 19).at(0, 0, 0, 0)), Pair(Unit.Hour, date(1976, 11, 18).at(14, 0, 0, 0)), Pair(Unit.Minute, date(1976, 11, 18).at(14, 24, 0, 0)), Pair(Unit.Second, date(1976, 11, 18).at(14, 23, 30, 0)), Pair(Unit.Millisecond, date(1976, 11, 18).at(14, 23, 30, 124000000)), Pair(Unit.Microsecond, date(1976, 11, 18).at(14, 23, 30, 123988000)), Pair(Unit.Nanosecond, date(1976, 11, 18).at(14, 23, 30, 123987500)))
        for ((unit, expected1) in expected) {
            val args = DateTimeRound.new().smallest(unit).mode(mode)
            check(when (val tryResult = dt.round(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == expected1)
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/round/roundingmode-halfExpand.js
     */
    @kotlin.test.Test
    public fun roundingmodeHalfexpand(): Result {
        val dt = date(1976, 11, 18).at(14, 23, 30, 123987500)
        val mode = RoundMode.HalfExpand
        val expected = listOf(Pair(Unit.Day, date(1976, 11, 19).at(0, 0, 0, 0)), Pair(Unit.Hour, date(1976, 11, 18).at(14, 0, 0, 0)), Pair(Unit.Minute, date(1976, 11, 18).at(14, 24, 0, 0)), Pair(Unit.Second, date(1976, 11, 18).at(14, 23, 30, 0)), Pair(Unit.Millisecond, date(1976, 11, 18).at(14, 23, 30, 124000000)), Pair(Unit.Microsecond, date(1976, 11, 18).at(14, 23, 30, 123988000)), Pair(Unit.Nanosecond, date(1976, 11, 18).at(14, 23, 30, 123987500)))
        for ((unit, expected1) in expected) {
            val args = DateTimeRound.new().smallest(unit).mode(mode)
            check(when (val tryResult = dt.round(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == expected1)
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/round/roundingmode-halfFloor.js
     */
    @kotlin.test.Test
    public fun roundingmodeHalffloor(): Result {
        val dt = date(1976, 11, 18).at(14, 23, 30, 123987500)
        val mode = RoundMode.HalfFloor
        val expected = listOf(Pair(Unit.Day, date(1976, 11, 19).at(0, 0, 0, 0)), Pair(Unit.Hour, date(1976, 11, 18).at(14, 0, 0, 0)), Pair(Unit.Minute, date(1976, 11, 18).at(14, 24, 0, 0)), Pair(Unit.Second, date(1976, 11, 18).at(14, 23, 30, 0)), Pair(Unit.Millisecond, date(1976, 11, 18).at(14, 23, 30, 124000000)), Pair(Unit.Microsecond, date(1976, 11, 18).at(14, 23, 30, 123987000)), Pair(Unit.Nanosecond, date(1976, 11, 18).at(14, 23, 30, 123987500)))
        for ((unit, expected1) in expected) {
            val args = DateTimeRound.new().smallest(unit).mode(mode)
            check(when (val tryResult = dt.round(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == expected1)
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/round/roundingmode-halfTrunc.js
     */
    @kotlin.test.Test
    public fun roundingmodeHalftrunc(): Result {
        val dt = date(1976, 11, 18).at(14, 23, 30, 123987500)
        val mode = RoundMode.HalfTrunc
        val expected = listOf(Pair(Unit.Day, date(1976, 11, 19).at(0, 0, 0, 0)), Pair(Unit.Hour, date(1976, 11, 18).at(14, 0, 0, 0)), Pair(Unit.Minute, date(1976, 11, 18).at(14, 24, 0, 0)), Pair(Unit.Second, date(1976, 11, 18).at(14, 23, 30, 0)), Pair(Unit.Millisecond, date(1976, 11, 18).at(14, 23, 30, 124000000)), Pair(Unit.Microsecond, date(1976, 11, 18).at(14, 23, 30, 123987000)), Pair(Unit.Nanosecond, date(1976, 11, 18).at(14, 23, 30, 123987500)))
        for ((unit, expected1) in expected) {
            val args = DateTimeRound.new().smallest(unit).mode(mode)
            check(when (val tryResult = dt.round(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == expected1)
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/round/roundingmode-halfexpand-is-default.js
     */
    @kotlin.test.Test
    public fun roundingmodeHalfexpandIsDefault(): Result {
        val dt = date(1976, 11, 18).at(14, 23, 30, 123456789)
        val expected = listOf(Pair(Unit.Day, date(1976, 11, 19).at(0, 0, 0, 0)), Pair(Unit.Hour, date(1976, 11, 18).at(14, 0, 0, 0)), Pair(Unit.Minute, date(1976, 11, 18).at(14, 24, 0, 0)), Pair(Unit.Second, date(1976, 11, 18).at(14, 23, 30, 0)), Pair(Unit.Millisecond, date(1976, 11, 18).at(14, 23, 30, 123000000)), Pair(Unit.Microsecond, date(1976, 11, 18).at(14, 23, 30, 123457000)), Pair(Unit.Nanosecond, date(1976, 11, 18).at(14, 23, 30, 123456789)))
        for ((unit, expected1) in expected) {
            check(when (val tryResult = dt.round(unit)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == expected1)
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDateTime/prototype/round/roundingmode-trunc.js
     */
    @kotlin.test.Test
    public fun roundingmodeTrunc(): Result {
        val dt = date(1976, 11, 18).at(14, 23, 30, 123987500)
        val mode = RoundMode.Trunc
        val expected = listOf(Pair(Unit.Day, date(1976, 11, 18).at(0, 0, 0, 0)), Pair(Unit.Hour, date(1976, 11, 18).at(14, 0, 0, 0)), Pair(Unit.Minute, date(1976, 11, 18).at(14, 23, 0, 0)), Pair(Unit.Second, date(1976, 11, 18).at(14, 23, 30, 0)), Pair(Unit.Millisecond, date(1976, 11, 18).at(14, 23, 30, 123000000)), Pair(Unit.Microsecond, date(1976, 11, 18).at(14, 23, 30, 123987000)), Pair(Unit.Nanosecond, date(1976, 11, 18).at(14, 23, 30, 123987500)))
        for ((unit, expected1) in expected) {
            val args = DateTimeRound.new().smallest(unit).mode(mode)
            check(when (val tryResult = dt.round(args)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == expected1)
        }
        return RustResult.Ok(Unit)
    }
}
