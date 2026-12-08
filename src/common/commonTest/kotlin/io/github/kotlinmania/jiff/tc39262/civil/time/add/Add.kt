// port-lint: tests tests/tc39_262/civil/time/add.rs
package io.github.kotlinmania.jiff.tc39262.civil.time.add

import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.result.Result

public class AddTests {
    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/add/argument-string-fractional-units-rounding-mode.js
     */
    @kotlin.test.Test
    public fun argumentStringFractionalUnitsRoundingMode() {
        val span: Span = "PT1.03125H".parse().unwrap()
        check(Time.midnight() + span == time(1, 1, 52, 500000000))
        val span1: Span = "-PT1.03125H".parse().unwrap()
        check(Time.midnight() + span1 == time(22, 58, 7, 500000000))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/add/argument-string-negative-fractional-units.js
     */
    @kotlin.test.Test
    public fun argumentStringNegativeFractionalUnits() {
        val span: Span = "-PT24.567890123H".parse().unwrap()
        check(Time.midnight() + span == time(23, 25, 55, 595557200))
        val span1: Span = "-PT1440.567890123M".parse().unwrap()
        check(Time.midnight() + span1 == time(23, 59, 25, 926592620))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/add/argument-duration.js
     */
    @kotlin.test.Test
    public fun argumentDuration() {
        val t1 = time(15, 23, 30, 123456789)
        val span = Span.new().hours(16)
        val t2 = t1.wrappingAdd(span)
        check(t2 == time(7, 23, 30, 123456789))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/add/argument-duration-max.js
     */
    @kotlin.test.Test
    public fun argumentDurationMax() {
        val t1 = time(0, 0, 0, 0)
        val expected = time(7, 36, 31, 999999999)
        val span = Span.new().years(19998).days(7304482).nanoseconds(27391999999999L)
        val t2 = t1.wrappingAdd(span)
        check(t2 == expected)
        val span1 = Span.new().months(239976).days(7304482).nanoseconds(27391999999999L)
        val t21 = t1.wrappingAdd(span1)
        check(t21 == expected)
        val span2 = Span.new().weeks(1043497).days(7304482).nanoseconds(27391999999999L)
        val t22 = t1.wrappingAdd(span2)
        check(t22 == expected)
        val span3 = Span.new().days(7304482).nanoseconds(27391999999999L)
        val t23 = t1.wrappingAdd(span3)
        check(t23 == expected)
        val span4 = Span.new().hours(175307591).nanoseconds(65498124754943L)
        val t24 = t1.wrappingAdd(span4)
        check(t24 == expected)
        val span5 = Span.new().minutes(10518455460L).nanoseconds(65498124754943L)
        val t25 = t1.wrappingAdd(span5)
        check(t25 == expected)
        val span6 = Span.new().seconds(631107327600L).nanoseconds(65498124754943L)
        val t26 = t1.wrappingAdd(span6)
        check(t26 == expected)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/add/argument-duration-max.js
     */
    @kotlin.test.Test
    public fun argumentDurationMin() {
        val t1 = time(0, 0, 0, 0)
        val expected = time(16, 23, 28, 1)
        val span = Span.new().years(-19998).days(-7304482).nanoseconds(-27391999999999L)
        val t2 = t1.wrappingAdd(span)
        check(t2 == expected)
        val span1 = Span.new().months(-239976).days(-7304482).nanoseconds(-27391999999999L)
        val t21 = t1.wrappingAdd(span1)
        check(t21 == expected)
        val span2 = Span.new().weeks(-1043497).days(-7304482).nanoseconds(-27391999999999L)
        val t22 = t1.wrappingAdd(span2)
        check(t22 == expected)
        val span3 = Span.new().days(-7304482).nanoseconds(-27391999999999L)
        val t23 = t1.wrappingAdd(span3)
        check(t23 == expected)
        val span4 = Span.new().hours(-175307591).nanoseconds(-65498124754943L)
        val t24 = t1.wrappingAdd(span4)
        check(t24 == expected)
        val span5 = Span.new().minutes(-10518455460L).nanoseconds(-65498124754943L)
        val t25 = t1.wrappingAdd(span5)
        check(t25 == expected)
        val span6 = Span.new().seconds(-631107327600L).nanoseconds(-65498124754943L)
        val t26 = t1.wrappingAdd(span6)
        check(t26 == expected)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/add/argument-higher-units.js
     */
    @kotlin.test.Test
    public fun argumentHigherUnits() {
        val t1 = time(15, 23, 30, 123456789)
        val span = Span.new().days(1)
        check(t1 == t1.wrappingAdd(span))
        val span1 = Span.new().weeks(1)
        check(t1 == t1.wrappingAdd(span1))
        val span2 = Span.new().months(1)
        check(t1 == t1.wrappingAdd(span2))
        val span3 = Span.new().years(1)
        check(t1 == t1.wrappingAdd(span3))
    }

    /**
     * DIFFERENCE: We "allow" mixed signs in spans, but they normalize. That is,
     * if *any* component of a span is negative, then the whole span is negative.
     *
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/add/argument-mixed-sign.js
     */
    @kotlin.test.Test
    public fun argumentMixedSign() {
        val t1 = time(15, 30, 45, 987654321)
        val span = Span.new().hours(1).minutes(-30)
        val t2 = t1.wrappingAdd(span)
        check(t2 == time(14, 0, 45, 987654321))
    }

    /**
     * In Test262, this is seemingly just testing that "plain" objects can
     * be passed to the `PlainTime.add` API, as opposed to proper `Duration`
     * objects. That doesn't really apply to jiff, because Rust, but we still
     * capture the tests here.
     *
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/add/argument-object.js
     */
    @kotlin.test.Test
    public fun argumentObject() {
        val t1 = time(15, 23, 30, 123456789)
        val span = Span.new().hours(16)
        check(t1.wrappingAdd(span) == time(7, 23, 30, 123456789))
        val span1 = Span.new().minutes(45)
        check(t1.wrappingAdd(span1) == time(16, 8, 30, 123456789))
        val span2 = Span.new().seconds(800)
        check(t1.wrappingAdd(span2) == time(15, 36, 50, 123456789))
        val span3 = Span.new().milliseconds(800)
        check(t1.wrappingAdd(span3) == time(15, 23, 30, 923456789))
        val span4 = Span.new().microseconds(800)
        check(t1.wrappingAdd(span4) == time(15, 23, 30, 124256789))
        val span5 = Span.new().nanoseconds(300)
        check(t1.wrappingAdd(span5) == time(15, 23, 30, 123457089))
        val t11 = time(7, 23, 30, 123456789)
        val span6 = Span.new().hours(-16)
        check(t11.wrappingAdd(span6) == time(15, 23, 30, 123456789))
        val t12 = time(16, 8, 30, 123456789)
        val span7 = Span.new().minutes(-45)
        check(t12.wrappingAdd(span7) == time(15, 23, 30, 123456789))
        val t13 = time(15, 36, 50, 123456789)
        val span8 = Span.new().seconds(-800)
        check(t13.wrappingAdd(span8) == time(15, 23, 30, 123456789))
        val t14 = time(15, 23, 30, 923456789)
        val span9 = Span.new().milliseconds(-800)
        check(t14.wrappingAdd(span9) == time(15, 23, 30, 123456789))
        val t15 = time(15, 23, 30, 124256789)
        val span10 = Span.new().microseconds(-800)
        check(t15.wrappingAdd(span10) == time(15, 23, 30, 123456789))
        val t16 = time(15, 23, 30, 123457089)
        val span11 = Span.new().nanoseconds(-300)
        check(t16.wrappingAdd(span11) == time(15, 23, 30, 123456789))
    }

    /**
     * Temporal doesn't have checked arithmetic, so this test just copied
     * `argumentObject`, but with checked arithmetic.
     *
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/add/argument-object.js
     */
    @kotlin.test.Test
    public fun argumentObjectChecked() {
        val t1 = time(15, 23, 30, 123456789)
        val span = Span.new().hours(16)
        check(t1.checkedAdd(span).ok() == null)
        // Added our own test to avoid wrapping.
        val span1 = Span.new().hours(2)
        check(t1.checkedAdd(span1)!! == time(17, 23, 30, 123456789))
        val span2 = Span.new().minutes(45)
        check(t1.checkedAdd(span2)!! == time(16, 8, 30, 123456789))
        val span3 = Span.new().seconds(800)
        check(t1.checkedAdd(span3)!! == time(15, 36, 50, 123456789))
        val span4 = Span.new().milliseconds(800)
        check(t1.checkedAdd(span4)!! == time(15, 23, 30, 923456789))
        val span5 = Span.new().microseconds(800)
        check(t1.checkedAdd(span5)!! == time(15, 23, 30, 124256789))
        val span6 = Span.new().nanoseconds(300)
        check(t1.checkedAdd(span6)!! == time(15, 23, 30, 123457089))
        val t11 = time(7, 23, 30, 123456789)
        val span7 = Span.new().hours(-16)
        check(t11.checkedAdd(span7).ok() == null)
        // Added our own test to avoid wrapping.
        val t12 = time(7, 23, 30, 123456789)
        val span8 = Span.new().hours(-2)
        check(t12.checkedAdd(span8)!! == time(5, 23, 30, 123456789))
        val t13 = time(16, 8, 30, 123456789)
        val span9 = Span.new().minutes(-45)
        check(t13.checkedAdd(span9)!! == time(15, 23, 30, 123456789))
        val t14 = time(15, 36, 50, 123456789)
        val span10 = Span.new().seconds(-800)
        check(t14.checkedAdd(span10)!! == time(15, 23, 30, 123456789))
        val t15 = time(15, 23, 30, 923456789)
        val span11 = Span.new().milliseconds(-800)
        check(t15.checkedAdd(span11)!! == time(15, 23, 30, 123456789))
        val t16 = time(15, 23, 30, 124256789)
        val span12 = Span.new().microseconds(-800)
        check(t16.checkedAdd(span12)!! == time(15, 23, 30, 123456789))
        val t17 = time(15, 23, 30, 123457089)
        val span13 = Span.new().nanoseconds(-300)
        check(t17.checkedAdd(span13)!! == time(15, 23, 30, 123456789))
    }

    /**
     * DIFFERENCE: Wrapping arithmetic on `Time` always wraps, even when the span
     * represents an interval of time bigger than what is supported.
     *
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/add/argument-string-duration-too-large.js
     */
    @kotlin.test.Test
    public fun argumentStringDurationTooLarge() {
        val t1 = time(0, 0, 0, 0)
        val span = Span.new().years(19998).months(239976)
        check(t1.wrappingAdd(span) == t1)
        check(t1.checkedAdd(span).ok() == null)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/add/balance-negative-time-units.js
     */
    @kotlin.test.Test
    public fun balanceNegativeTimeUnits() {
        val t1 = time(1, 1, 1, 1001001)
        val span = Span.new().nanoseconds(-2)
        check(t1.wrappingAdd(span) == time(1, 1, 1, 1000999))
        val span1 = Span.new().microseconds(-2)
        check(t1.wrappingAdd(span1) == time(1, 1, 1, 999001))
        val span2 = Span.new().milliseconds(-2)
        check(t1.wrappingAdd(span2) == time(1, 1, 0, 999001001))
        val span3 = Span.new().seconds(-2)
        check(t1.wrappingAdd(span3) == time(1, 0, 59, 1001001))
        val span4 = Span.new().minutes(-2)
        check(t1.wrappingAdd(span4) == time(0, 59, 1, 1001001))
        val span5 = Span.new().hours(-2)
        check(t1.wrappingAdd(span5) == time(23, 1, 1, 1001001))
    }
}
