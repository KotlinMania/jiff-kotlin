// port-lint: tests tests/tc39_262/civil/date/add.rs
package io.github.kotlinmania.jiff.tc39262.civil.date.add

import io.github.kotlinmania.jiff.tc39262.Result
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

public class AddTests {
    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDate/prototype/add/balance-smaller-units-basic.js
     */
    @kotlin.test.Test
    public fun balanceSmallerUnitsBasic(): Result {
        val d1 = date(1976, 11, 18)
        check(when (val tryResult = d1.checkedAdd(1.hour())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == d1)
        check(when (val tryResult = d1.checkedAdd(1.minute())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == d1)
        check(when (val tryResult = d1.checkedAdd(1.second())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == d1)
        check(when (val tryResult = d1.checkedAdd(1.millisecond())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == d1)
        check(when (val tryResult = d1.checkedAdd(1.microsecond())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == d1)
        check(when (val tryResult = d1.checkedAdd(1.nanosecond())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == d1)
        val d2 = date(1976, 11, 19)
        check(when (val tryResult = d1.checkedAdd(24.hours())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == d2)
        check(when (val tryResult = d1.checkedAdd(36.hours())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == d2)
        check(when (val tryResult = d1.checkedAdd(48.hours())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == date(1976, 11, 20))
        check(when (val tryResult = d1.checkedAdd(1440.minutes())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == d2)
        check(when (val tryResult = d1.checkedAdd(86400.seconds())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == d2)
        check(when (val tryResult = d1.checkedAdd(86400000.milliseconds())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == d2)
        check(when (val tryResult = d1.checkedAdd(86400000000L.microseconds())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == d2)
        check(when (val tryResult = d1.checkedAdd(86400000000000L.nanoseconds())) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) } == d2)
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDate/prototype/add/balance-smaller-units.js
     */
    @kotlin.test.Test
    public fun balanceSmallerUnits(): Result {
        val d = date(2000, 5, 2)
        val span: Span = when (val tryResult = "P1dT24h1440m86400s".parse(Span::parse)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(d + span == date(2000, 5, 6))
        val span1 = 1.day().hours(24).minutes(1440).seconds(86400).milliseconds(86400000).microseconds(86400000000L).nanoseconds(86400000000000L)
        check(d + span1 == date(2000, 5, 9))
        check(d + -span1 == date(2000, 4, 25))
        check(d - span1 == date(2000, 4, 25))
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDate/prototype/add/basic.js
     */
    @kotlin.test.Test
    public fun basic(): Result {
        val d: Date = when (val tryResult = "1976-11-18".parse(Date::parse)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(d + 43.years() == date(2019, 11, 18))
        check(d + 3.months() == date(1977, 2, 18))
        check(d + 20.days() == date(1976, 12, 8))
        val d1: Date = when (val tryResult = "2019-01-31".parse(Date::parse)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(d1 + 1.month() == date(2019, 2, 28))
        val d2: Date = when (val tryResult = "2019-11-18".parse(Date::parse)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(d2 + -43.years() == date(1976, 11, 18))
        check(d2 - 43.years() == date(1976, 11, 18))
        val d3: Date = when (val tryResult = "1977-02-18".parse(Date::parse)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(d3 + -3.months() == date(1976, 11, 18))
        check(d3 - 3.months() == date(1976, 11, 18))
        val d4: Date = when (val tryResult = "1976-12-08".parse(Date::parse)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(d4 + -20.days() == date(1976, 11, 18))
        check(d4 - 20.days() == date(1976, 11, 18))
        val d5: Date = when (val tryResult = "2019-02-28".parse(Date::parse)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        check(d5 + -1.month() == date(2019, 1, 28))
        check(d5 - 1.month() == date(2019, 1, 28))
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDate/prototype/add/overflow-constrain.js
     */
    @kotlin.test.Test
    public fun overflowConstrain() {
        val d = date(2020, 1, 31)
        check(d + 1.month() == date(2020, 2, 29))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainDate/prototype/add/overflow-reject.js
     */
    @kotlin.test.Test
    public fun overflowReject() {
        // DIFFERENCE: We don't support `reject` semantics.
        val d = date(2020, 1, 31)
        check(d + 1.month() == date(2020, 2, 29))
    }
}
