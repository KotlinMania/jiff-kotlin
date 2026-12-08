// port-lint: tests util/round/mode.rs
package io.github.kotlinmania.jiff.util.round.mode

import io.github.kotlinmania.jiff.util.rangeint.Ri64
import io.github.kotlinmania.rustlang.core.convert.num.from

public class ModeInlineTests {
    // Some ad hoc tests I wrote while writing the rounding increment code.
    @kotlin.test.Test
    public fun roundToIncrementHalfExpandAdHoc() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = Ri64.new(quantity)!!
                val increment1 = Ri64.new(increment)!!
                Long.from(RoundMode.HalfExpand.round(quantity1, increment1))
            }
        check(26L == round(20, 13))
        check(0L == round(29, 60))
        check(60L == round(30, 60))
        check(60L == round(31, 60))
        check(0L == round(3, 7))
        check(7L == round(4, 7))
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
                val quantity1 = Ri64.new(quantity)!!
                val increment1 = Ri64.new(increment)!!
                RoundMode.Ceil.round(quantity1, increment1).into()
            }
        check(-10L == round(-15, 10))
        check(0L == round(-5, 10))
        check(10L == round(4, 10))
        check(10L == round(5, 10))
        check(10L == round(6, 10))
        check(20L == round(15, 10))
    }

    @kotlin.test.Test
    public fun roundToIncrementTemporalTableFloor() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = Ri64.new(quantity)!!
                val increment1 = Ri64.new(increment)!!
                RoundMode.Floor.round(quantity1, increment1).into()
            }
        check(-20L == round(-15, 10))
        check(-10L == round(-5, 10))
        check(0L == round(4, 10))
        check(0L == round(5, 10))
        check(0L == round(6, 10))
        check(10L == round(15, 10))
    }

    @kotlin.test.Test
    public fun roundToIncrementTemporalTableExpand() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = Ri64.new(quantity)!!
                val increment1 = Ri64.new(increment)!!
                RoundMode.Expand.round(quantity1, increment1).into()
            }
        check(-20L == round(-15, 10))
        check(-10L == round(-5, 10))
        check(10L == round(4, 10))
        check(10L == round(5, 10))
        check(10L == round(6, 10))
        check(20L == round(15, 10))
    }

    @kotlin.test.Test
    public fun roundToIncrementTemporalTableTrunc() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = Ri64.new(quantity)!!
                val increment1 = Ri64.new(increment)!!
                RoundMode.Trunc.round(quantity1, increment1).into()
            }
        check(-10L == round(-15, 10))
        check(0L == round(-5, 10))
        check(0L == round(4, 10))
        check(0L == round(5, 10))
        check(0L == round(6, 10))
        check(10L == round(15, 10))
    }

    @kotlin.test.Test
    public fun roundToIncrementTemporalTableHalfCeil() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = Ri64.new(quantity)!!
                val increment1 = Ri64.new(increment)!!
                RoundMode.HalfCeil.round(quantity1, increment1).into()
            }
        check(-10L == round(-15, 10))
        check(0L == round(-5, 10))
        check(0L == round(4, 10))
        check(10L == round(5, 10))
        check(10L == round(6, 10))
        check(20L == round(15, 10))
    }

    @kotlin.test.Test
    public fun roundToIncrementTemporalTableHalfFloor() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = Ri64.new(quantity)!!
                val increment1 = Ri64.new(increment)!!
                RoundMode.HalfFloor.round(quantity1, increment1).into()
            }
        check(-20L == round(-15, 10))
        check(-10L == round(-5, 10))
        check(0L == round(4, 10))
        check(0L == round(5, 10))
        check(10L == round(6, 10))
        check(10L == round(15, 10))
    }

    @kotlin.test.Test
    public fun roundToIncrementTemporalTableHalfExpand() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = Ri64.new(quantity)!!
                val increment1 = Ri64.new(increment)!!
                RoundMode.HalfExpand.round(quantity1, increment1).into()
            }
        check(-20L == round(-15, 10))
        check(-10L == round(-5, 10))
        check(0L == round(4, 10))
        check(10L == round(5, 10))
        check(10L == round(6, 10))
        check(20L == round(15, 10))
    }

    @kotlin.test.Test
    public fun roundToIncrementTemporalTableHalfTrunc() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = Ri64.new(quantity)!!
                val increment1 = Ri64.new(increment)!!
                RoundMode.HalfTrunc.round(quantity1, increment1).into()
            }
        check(-10L == round(-15, 10))
        check(0L == round(-5, 10))
        check(0L == round(4, 10))
        check(0L == round(5, 10))
        check(10L == round(6, 10))
        check(10L == round(15, 10))
    }

    @kotlin.test.Test
    public fun roundToIncrementTemporalTableHalfEven() {
        val round =
            { quantity: Long, increment: Long ->
                val quantity1 = Ri64.new(quantity)!!
                val increment1 = Ri64.new(increment)!!
                RoundMode.HalfEven.round(quantity1, increment1).into()
            }
        check(-20L == round(-15, 10))
        check(0L == round(-5, 10))
        check(0L == round(4, 10))
        check(0L == round(5, 10))
        check(10L == round(6, 10))
        check(20L == round(15, 10))
    }
}
