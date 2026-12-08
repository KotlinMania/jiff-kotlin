// port-lint: tests util/round/mode.rs
package io.github.kotlinmania.jiff.util.round.mode

import io.github.kotlinmania.jiff.util.t.NoUnits
import io.github.kotlinmania.rustlang.core.convert.num.from
import io.github.kotlinmania.rustlang.core.result.Result

public class ModeInlineTests {
    // Some ad hoc tests I wrote while writing the rounding increment code.
    @kotlin.test.Test
    public fun roundToIncrementHalfExpandAdHoc() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = NoUnits.new(quantity).unwrap()
                val increment1 = NoUnits.new(increment).unwrap()
                Long.from(RoundMode.HalfExpand.round(quantity1, increment1))
            }
        check(26 == round(20, 13))
        check(0 == round(29, 60))
        check(60 == round(30, 60))
        check(60 == round(31, 60))
        check(0 == round(3, 7))
        check(7 == round(4, 7))
    }

    // The Temporal tests are inspired by the table from here:
    // https://tc39.es/proposal-temporal/#sec-temporal-roundnumbertoincrement
    //
    // The main difference is that our rounding function specifically does not
    // use floating point, so we tweak the values a bit.
    @kotlin.test.Test
    public fun roundToIncrementTemporalTableCeil() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = NoUnits.new(quantity).unwrap()
                val increment1 = NoUnits.new(increment).unwrap()
                RoundMode.Ceil.round(quantity1, increment1).into()
            }
        check(-10 == round(-15, 10))
        check(0 == round(-5, 10))
        check(10 == round(4, 10))
        check(10 == round(5, 10))
        check(10 == round(6, 10))
        check(20 == round(15, 10))
    }

    @kotlin.test.Test
    public fun roundToIncrementTemporalTableFloor() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = NoUnits.new(quantity).unwrap()
                val increment1 = NoUnits.new(increment).unwrap()
                RoundMode.Floor.round(quantity1, increment1).into()
            }
        check(-20 == round(-15, 10))
        check(-10 == round(-5, 10))
        check(0 == round(4, 10))
        check(0 == round(5, 10))
        check(0 == round(6, 10))
        check(10 == round(15, 10))
    }

    @kotlin.test.Test
    public fun roundToIncrementTemporalTableExpand() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = NoUnits.new(quantity).unwrap()
                val increment1 = NoUnits.new(increment).unwrap()
                RoundMode.Expand.round(quantity1, increment1).into()
            }
        check(-20 == round(-15, 10))
        check(-10 == round(-5, 10))
        check(10 == round(4, 10))
        check(10 == round(5, 10))
        check(10 == round(6, 10))
        check(20 == round(15, 10))
    }

    @kotlin.test.Test
    public fun roundToIncrementTemporalTableTrunc() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = NoUnits.new(quantity).unwrap()
                val increment1 = NoUnits.new(increment).unwrap()
                RoundMode.Trunc.round(quantity1, increment1).into()
            }
        check(-10 == round(-15, 10))
        check(0 == round(-5, 10))
        check(0 == round(4, 10))
        check(0 == round(5, 10))
        check(0 == round(6, 10))
        check(10 == round(15, 10))
    }

    @kotlin.test.Test
    public fun roundToIncrementTemporalTableHalfCeil() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = NoUnits.new(quantity).unwrap()
                val increment1 = NoUnits.new(increment).unwrap()
                RoundMode.HalfCeil.round(quantity1, increment1).into()
            }
        check(-10 == round(-15, 10))
        check(0 == round(-5, 10))
        check(0 == round(4, 10))
        check(10 == round(5, 10))
        check(10 == round(6, 10))
        check(20 == round(15, 10))
    }

    @kotlin.test.Test
    public fun roundToIncrementTemporalTableHalfFloor() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = NoUnits.new(quantity).unwrap()
                val increment1 = NoUnits.new(increment).unwrap()
                RoundMode.HalfFloor.round(quantity1, increment1).into()
            }
        check(-20 == round(-15, 10))
        check(-10 == round(-5, 10))
        check(0 == round(4, 10))
        check(0 == round(5, 10))
        check(10 == round(6, 10))
        check(10 == round(15, 10))
    }

    @kotlin.test.Test
    public fun roundToIncrementTemporalTableHalfExpand() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = NoUnits.new(quantity).unwrap()
                val increment1 = NoUnits.new(increment).unwrap()
                RoundMode.HalfExpand.round(quantity1, increment1).into()
            }
        check(-20 == round(-15, 10))
        check(-10 == round(-5, 10))
        check(0 == round(4, 10))
        check(10 == round(5, 10))
        check(10 == round(6, 10))
        check(20 == round(15, 10))
    }

    @kotlin.test.Test
    public fun roundToIncrementTemporalTableHalfTrunc() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = NoUnits.new(quantity).unwrap()
                val increment1 = NoUnits.new(increment).unwrap()
                RoundMode.HalfTrunc.round(quantity1, increment1).into()
            }
        check(-10 == round(-15, 10))
        check(0 == round(-5, 10))
        check(0 == round(4, 10))
        check(0 == round(5, 10))
        check(10 == round(6, 10))
        check(10 == round(15, 10))
    }

    @kotlin.test.Test
    public fun roundToIncrementTemporalTableHalfEven() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = NoUnits.new(quantity).unwrap()
                val increment1 = NoUnits.new(increment).unwrap()
                RoundMode.HalfEven.round(quantity1, increment1).into()
            }
        check(-20 == round(-15, 10))
        check(0 == round(-5, 10))
        check(0 == round(4, 10))
        check(0 == round(5, 10))
        check(10 == round(6, 10))
        check(20 == round(15, 10))
    }
}
