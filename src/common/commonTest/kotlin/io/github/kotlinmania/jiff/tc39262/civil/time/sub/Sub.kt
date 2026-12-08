// port-lint: tests tests/tc39_262/civil/time/sub.rs
package io.github.kotlinmania.jiff.tc39262.civil.time.sub

import io.github.kotlinmania.rustlang.core.num.checkedSub
import io.github.kotlinmania.rustlang.core.result.Result

public class SubTests {
    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/subtract/argument-string-fractional-units-rounding-mode.js
     */
    @kotlin.test.Test
    public fun argumentStringFractionalUnitsRoundingMode() {
        val span: Span = "PT1.03125H".parse().unwrap()
        check(Time.midnight() - span == time(22, 58, 7, 500000000))
        val span1: Span = "-PT1.03125H".parse().unwrap()
        check(Time.midnight() - span1 == time(1, 1, 52, 500000000))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/subtract/argument-string-negative-fractional-units.js
     */
    @kotlin.test.Test
    public fun argumentStringNegativeFractionalUnits() {
        val span: Span = "-PT24.567890123H".parse().unwrap()
        check(Time.midnight() - span == time(0, 34, 4, 404442800))
        val span1: Span = "-PT1440.567890123M".parse().unwrap()
        check(Time.midnight() - span1 == time(0, 0, 34, 73407380))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/subtract/argument-duration.js
     */
    @kotlin.test.Test
    public fun argumentDuration() {
        val t1 = time(15, 23, 30, 123456789)
        val span = Span.new().hours(16)
        val t2 = t1.wrappingSub(span)
        check(t2 == time(23, 23, 30, 123456789))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/subtract/argument-duration-max.js
     */
    @kotlin.test.Test
    public fun argumentDurationMax() {
        val t1 = Time.midnight()
        val expected = time(16, 23, 28, 1)
        val span = Span.new().years(19998).days(7304482).nanoseconds(27391999999999L)
        val t2 = t1.wrappingSub(span)
        check(t2 == expected)
        val span1 = Span.new().months(239976).days(7304482).nanoseconds(27391999999999L)
        val t21 = t1.wrappingSub(span1)
        check(t21 == expected)
        val span2 = Span.new().weeks(1043497).days(7304482).nanoseconds(27391999999999L)
        val t22 = t1.wrappingSub(span2)
        check(t22 == expected)
        val span3 = Span.new().days(7304482).nanoseconds(27391999999999L)
        val t23 = t1.wrappingSub(span3)
        check(t23 == expected)
        val span4 = Span.new().hours(175307591).nanoseconds(65498124754943L)
        val t24 = t1.wrappingSub(span4)
        check(t24 == expected)
        val span5 = Span.new().minutes(10518455460L).nanoseconds(65498124754943L)
        val t25 = t1.wrappingSub(span5)
        check(t25 == expected)
        val span6 = Span.new().seconds(631107327600L).nanoseconds(65498124754943L)
        val t26 = t1.wrappingSub(span6)
        check(t26 == expected)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/subtract/argument-duration-max.js
     */
    @kotlin.test.Test
    public fun argumentDurationMin() {
        val t1 = time(0, 0, 0, 0)
        val expected = time(7, 36, 31, 999999999)
        val span = Span.new().years(-19998).days(-7304482).nanoseconds(-27391999999999L)
        val t2 = t1.wrappingSub(span)
        check(t2 == expected)
        val span1 = Span.new().months(-239976).days(-7304482).nanoseconds(-27391999999999L)
        val t21 = t1.wrappingSub(span1)
        check(t21 == expected)
        val span2 = Span.new().weeks(-1043497).days(-7304482).nanoseconds(-27391999999999L)
        val t22 = t1.wrappingSub(span2)
        check(t22 == expected)
        val span3 = Span.new().days(-7304482).nanoseconds(-27391999999999L)
        val t23 = t1.wrappingSub(span3)
        check(t23 == expected)
        val span4 = Span.new().hours(-175307591).nanoseconds(-65498124754943L)
        val t24 = t1.wrappingSub(span4)
        check(t24 == expected)
        val span5 = Span.new().minutes(-10518455460L).nanoseconds(-65498124754943L)
        val t25 = t1.wrappingSub(span5)
        check(t25 == expected)
        val span6 = Span.new().seconds(-631107327600L).nanoseconds(-65498124754943L)
        val t26 = t1.wrappingSub(span6)
        check(t26 == expected)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/subtract/argument-higher-units.js
     */
    @kotlin.test.Test
    public fun argumentHigherUnits() {
        val t1 = time(15, 23, 30, 123456789)
        val span = Span.new().days(1)
        check(t1 == t1.wrappingSub(span))
        val span1 = Span.new().weeks(1)
        check(t1 == t1.wrappingSub(span1))
        val span2 = Span.new().months(1)
        check(t1 == t1.wrappingSub(span2))
        val span3 = Span.new().years(1)
        check(t1 == t1.wrappingSub(span3))
    }

    /**
     * DIFFERENCE: We "allow" mixed signs in spans, but they normalize. That is,
     * if *any* component of a span is negative, then the whole span is negative.
     *
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/subtract/argument-mixed-sign.js
     */
    @kotlin.test.Test
    public fun argumentMixedSign() {
        val t1 = time(15, 30, 45, 987654321)
        val span = Span.new().hours(1).minutes(-30)
        val t2 = t1.wrappingSub(span)
        check(t2 == time(17, 0, 45, 987654321))
    }

    /**
     * In Test262, this is seemingly just testing that "plain" objects can
     * be passed to the `PlainTime.add` API, as opposed to proper `Duration`
     * objects. That doesn't really apply to jiff, because Rust, but we still
     * capture the tests here.
     *
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/subtract/argument-object.js
     */
    @kotlin.test.Test
    public fun argumentObject() {
        val t1 = time(15, 23, 30, 123456789)
        val span = Span.new().hours(16)
        check(t1.wrappingSub(span) == time(23, 23, 30, 123456789))
        val span1 = Span.new().minutes(45)
        check(t1.wrappingSub(span1) == time(14, 38, 30, 123456789))
        val span2 = Span.new().seconds(45)
        check(t1.wrappingSub(span2) == time(15, 22, 45, 123456789))
        val span3 = Span.new().milliseconds(800)
        check(t1.wrappingSub(span3) == time(15, 23, 29, 323456789))
        val span4 = Span.new().microseconds(800)
        check(t1.wrappingSub(span4) == time(15, 23, 30, 122656789))
        val span5 = Span.new().nanoseconds(800)
        check(t1.wrappingSub(span5) == time(15, 23, 30, 123455989))
        val t11 = time(23, 23, 30, 123456789)
        val span6 = Span.new().hours(-16)
        check(t11.wrappingSub(span6) == time(15, 23, 30, 123456789))
        val t12 = time(14, 38, 30, 123456789)
        val span7 = Span.new().minutes(-45)
        check(t12.wrappingSub(span7) == time(15, 23, 30, 123456789))
        val t13 = time(15, 22, 45, 123456789)
        val span8 = Span.new().seconds(-45)
        check(t13.wrappingSub(span8) == time(15, 23, 30, 123456789))
        val t14 = time(15, 23, 29, 323456789)
        val span9 = Span.new().milliseconds(-800)
        check(t14.wrappingSub(span9) == time(15, 23, 30, 123456789))
        val t15 = time(15, 23, 30, 122656789)
        val span10 = Span.new().microseconds(-800)
        check(t15.wrappingSub(span10) == time(15, 23, 30, 123456789))
        val t16 = time(15, 23, 30, 123455989)
        val span11 = Span.new().nanoseconds(-800)
        check(t16.wrappingSub(span11) == time(15, 23, 30, 123456789))
    }

    /**
     * Temporal doesn't have checked arithmetic, so this test just copied
     * `argumentObject`, but with checked arithmetic.
     *
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/subtract/argument-object.js
     */
    @kotlin.test.Test
    public fun argumentObjectChecked() {
        val t1 = time(15, 23, 30, 123456789)
        val span = Span.new().hours(16)
        check(t1.checkedSub(span).ok() == null)
        // Added our own test to avoid wrapping.
        val span1 = Span.new().hours(2)
        check(t1.checkedSub(span1)!! == time(13, 23, 30, 123456789))
        val span2 = Span.new().minutes(45)
        check(t1.checkedSub(span2)!! == time(14, 38, 30, 123456789))
        val span3 = Span.new().seconds(45)
        check(t1.checkedSub(span3)!! == time(15, 22, 45, 123456789))
        val span4 = Span.new().milliseconds(800)
        check(t1.checkedSub(span4)!! == time(15, 23, 29, 323456789))
        val span5 = Span.new().microseconds(800)
        check(t1.checkedSub(span5)!! == time(15, 23, 30, 122656789))
        val span6 = Span.new().nanoseconds(800)
        check(t1.checkedSub(span6)!! == time(15, 23, 30, 123455989))
        val t11 = time(23, 23, 30, 123456789)
        val span7 = Span.new().hours(-16)
        check(t11.checkedSub(span7).ok() == null)
        // Added our own test to avoid wrapping.
        val t12 = time(23, 23, 30, 123456789)
        val span8 = Span.new().hours(2)
        check(t12.checkedSub(span8)!! == time(21, 23, 30, 123456789))
        val t13 = time(14, 38, 30, 123456789)
        val span9 = Span.new().minutes(-45)
        check(t13.checkedSub(span9)!! == time(15, 23, 30, 123456789))
        val t14 = time(15, 22, 45, 123456789)
        val span10 = Span.new().seconds(-45)
        check(t14.checkedSub(span10)!! == time(15, 23, 30, 123456789))
        val t15 = time(15, 23, 29, 323456789)
        val span11 = Span.new().milliseconds(-800)
        check(t15.checkedSub(span11)!! == time(15, 23, 30, 123456789))
        val t16 = time(15, 23, 30, 122656789)
        val span12 = Span.new().microseconds(-800)
        check(t16.checkedSub(span12)!! == time(15, 23, 30, 123456789))
        val t17 = time(15, 23, 30, 123455989)
        val span13 = Span.new().nanoseconds(-800)
        check(t17.checkedSub(span13)!! == time(15, 23, 30, 123456789))
    }

    /**
     * DIFFERENCE: Wrapping arithmetic on `Time` always wraps, even when the span
     * represents an interval of time bigger than what is supported.
     *
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/subtract/argument-string-duration-too-large.js
     */
    @kotlin.test.Test
    public fun argumentStringDurationTooLarge() {
        val t1 = time(0, 0, 0, 0)
        val span = Span.new().years(19998).months(239976)
        check(t1.wrappingSub(span) == t1)
        check(t1.checkedSub(span).ok() == null)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/subtract/balance-negative-time-units.js
     */
    @kotlin.test.Test
    public fun balanceNegativeTimeUnits() {
        val t1 = time(1, 1, 1, 1001001)
        val span = Span.new().nanoseconds(2)
        check(t1.wrappingSub(span) == time(1, 1, 1, 1000999))
        val span1 = Span.new().microseconds(2)
        check(t1.wrappingSub(span1) == time(1, 1, 1, 999001))
        val span2 = Span.new().milliseconds(2)
        check(t1.wrappingSub(span2) == time(1, 1, 0, 999001001))
        val span3 = Span.new().seconds(2)
        check(t1.wrappingSub(span3) == time(1, 0, 59, 1001001))
        val span4 = Span.new().minutes(2)
        check(t1.wrappingSub(span4) == time(0, 59, 1, 1001001))
        val span5 = Span.new().hours(2)
        check(t1.wrappingSub(span5) == time(23, 1, 1, 1001001))
    }
}
