// port-lint: tests tests/tc39_262/civil/time/until.rs
package io.github.kotlinmania.jiff.tc39262.civil.time.until

import io.github.kotlinmania.jiff.tc39262.Result
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.core.result.Result as RustResult

public class UntilTests {
    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/until/argument-cast.js
     */
    @kotlin.test.Test
    public fun argumentCast(): Result {
        val t1 = time(15, 23, 30, 123456789)
        val t2 = time(16, 34, 0, 0)
        val span = 1.hours().minutes(10).seconds(29).milliseconds(876).microseconds(543).nanoseconds(211)
        run {
            check(when (val tryResult = t1.until(t2)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/until/balance-negative-time-units.js
     */
    @kotlin.test.Test
    public fun balanceNegativeTimeUnits(): Result {
        val t2 = time(1, 1, 1, 1001001)
        val t1 = time(0, 0, 0, 2)
        check(when (val tryResult = t1.until(t2)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "PT1H1M1.001000999S")
        val t11 = time(0, 0, 0, 2000)
        check(when (val tryResult = t11.until(t2)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "PT1H1M1.000999001S")
        val t12 = time(0, 0, 0, 2000000)
        check(when (val tryResult = t12.until(t2)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "PT1H1M0.999001001S")
        val t13 = time(0, 0, 2, 0)
        check(when (val tryResult = t13.until(t2)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "PT1H59.001001001S")
        val t14 = time(0, 2, 0, 0)
        check(when (val tryResult = t14.until(t2)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "PT59M1.001001001S")
        val t15 = time(2, 0, 0, 0)
        check(when (val tryResult = t15.until(t2)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "-PT58M58.998998999S")
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/until/basic.js
     */
    @kotlin.test.Test
    public fun basic(): Result {
        val one = time(15, 23, 30, 123456789)
        val two = time(16, 23, 30, 123456789)
        val three = time(17, 0, 30, 123456789)
        check(when (val tryResult = one.until(two)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "PT1H")
        check(when (val tryResult = two.until(one)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "-PT1H")
        check(when (val tryResult = one.until(three)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "PT1H37M")
        check(when (val tryResult = three.until(one)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "-PT1H37M")
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/until/largestunit-invalid-string.js
     */
    @kotlin.test.Test
    public fun largestunitInvalidString() {
        val earlier = time(12, 34, 56, 0)
        val later = time(13, 35, 57, 987654321)
        val badValues = listOf(Unit.Year, Unit.Month, Unit.Week, Unit.Day)
        for (unit in badValues) {
            check(earlier.until(Pair(unit, later)).isErr()) { "calling Time::until with largest unit $unit should fail" }
        }
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/until/largestunit-smallestunit-mismatch.js
     */
    @kotlin.test.Test
    public fun largestunitSmallestunitMismatch() {
        val earlier = time(12, 34, 56, 0)
        val later = time(13, 35, 57, 987654321)
        val units = listOf(Unit.Hour, Unit.Minute, Unit.Second, Unit.Millisecond, Unit.Microsecond, Unit.Nanosecond)
        for (largest in 1 until units.len()) {
            for (smallest in 0 until largest) {
                val (largest1, smallest1) = Pair(units[largest], units[smallest])
                val args = TimeDifference.new(later).largest(largest1).smallest(smallest1)
                check(earlier.until(args).isErr()) { "Time::until with smallest unit $smallest and largest unit $largest should fail" }
            }
        }
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/until/largestunit.js
     */
    @kotlin.test.Test
    public fun largestunit(): Result {
        val t1 = time(4, 48, 55, 0)
        val t2 = time(11, 59, 58, 0)
        check(when (val tryResult = t1.until(t2)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "PT7H11M3S")
        check(when (val tryResult = t1.until(Pair(Unit.Hour, t2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "PT7H11M3S")
        check(when (val tryResult = t1.until(Pair(Unit.Minute, t2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "PT431M3S")
        check(when (val tryResult = t1.until(Pair(Unit.Second, t2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "PT25863S")
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/until/result-sub-second.js
     */
    @kotlin.test.Test
    public fun resultSubSecond(): Result {
        val t1 = time(10, 23, 15, 0)
        val t2 = time(17, 15, 57, 250250250)
        run {
            check(when (val tryResult = t1.until(Pair(Unit.Millisecond, t2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 24762250.milliseconds().microseconds(250).nanoseconds(250).fieldwise())
        }
        // Same as above, but tests that a span converted to a string is done
        // correctly. (Since ISO 8601 durations only support units below seconds
        // via fractional seconds.)
        check(when (val tryResult = t1.until(Pair(Unit.Millisecond, t2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "PT24762.25025025S")
        run {
            check(when (val tryResult = t1.until(Pair(Unit.Microsecond, t2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 24762250250L.microseconds().nanoseconds(250).fieldwise())
        }
        check(when (val tryResult = t1.until(Pair(Unit.Microsecond, t2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "PT24762.25025025S")
        run {
            check(when (val tryResult = t1.until(Pair(Unit.Nanosecond, t2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 24762250250250L.nanoseconds().fieldwise())
        }
        check(when (val tryResult = t1.until(Pair(Unit.Nanosecond, t2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.toString() == "PT24762.25025025S")
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/until/round-cross-unit-boundary.js
     */
    @kotlin.test.Test
    public fun roundCrossUnitBoundary(): Result {
        val t1 = time(0, 0, 0, 0)
        val t2 = time(1, 59, 59, 0)
        val span = when (val tryResult = t1.until(TimeDifference.new(t2).smallest(Unit.Minute).largest(Unit.Hour).mode(RoundMode.Expand))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        run {
            check(span.fieldwise() == 2.hours().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/until/roundingincrement-hours.js
     */
    @kotlin.test.Test
    public fun roundingincrementHours(): Result {
        val t1 = time(3, 12, 34, 123456789)
        val t2 = time(13, 47, 57, 988655322)
        val args = TimeDifference.new(t2).smallest(Unit.Hour)
        run {
            check(when (val tryResult = t1.until(args.increment(1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 10.hours().fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 10.hours().fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(3))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 9.hours().fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(4))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 8.hours().fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(6))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 6.hours().fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(8))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 8.hours().fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(12))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 0.hours().fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/until/roundingincrement-invalid.js
     */
    @kotlin.test.Test
    public fun roundingincrementInvalid(): Result {
        val t1: Time = when (val tryResult = "08:22:36.123456789".parse(Time::parse)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val t2: Time = when (val tryResult = "12:39:40.987654321".parse(Time::parse)) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }
        val args = TimeDifference.new(t2)
        check(t1.until(args.smallest(Unit.Hour).increment(11)).isErr())
        check(t1.until(args.smallest(Unit.Minute).increment(29)).isErr())
        check(t1.until(args.smallest(Unit.Second).increment(29)).isErr())
        check(t1.until(args.smallest(Unit.Millisecond).increment(29)).isErr())
        check(t1.until(args.smallest(Unit.Microsecond).increment(29)).isErr())
        check(t1.until(args.smallest(Unit.Nanosecond).increment(29)).isErr())
        check(t1.until(args.smallest(Unit.Hour).increment(24)).isErr())
        check(t1.until(args.smallest(Unit.Minute).increment(60)).isErr())
        check(t1.until(args.smallest(Unit.Second).increment(60)).isErr())
        check(t1.until(args.smallest(Unit.Millisecond).increment(1000)).isErr())
        check(t1.until(args.smallest(Unit.Microsecond).increment(1000)).isErr())
        check(t1.until(args.smallest(Unit.Nanosecond).increment(1000)).isErr())
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/until/roundingincrement-microseconds.js
     */
    @kotlin.test.Test
    public fun roundingincrementMicroseconds(): Result {
        val t1 = time(3, 12, 34, 123456789)
        val t2 = time(13, 47, 57, 988655322)
        val args = TimeDifference.new(t2).smallest(Unit.Microsecond)
        val span = 10.hours().minutes(35).seconds(23).milliseconds(865)
        run {
            check(when (val tryResult = t1.until(args.increment(1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.microseconds(198).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.microseconds(198).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(4))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.microseconds(196).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(5))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.microseconds(195).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(8))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.microseconds(192).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(10))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.microseconds(190).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(20))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.microseconds(180).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(25))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.microseconds(175).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(40))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.microseconds(160).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(50))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.microseconds(150).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(100))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.microseconds(100).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(125))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.microseconds(125).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(200))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.microseconds(0).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(250))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.microseconds(0).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(500))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.microseconds(0).fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/until/roundingincrement-milliseconds.js
     */
    @kotlin.test.Test
    public fun roundingincrementMilliseconds(): Result {
        val t1 = time(3, 12, 34, 123456789)
        val t2 = time(13, 47, 57, 988655322)
        val args = TimeDifference.new(t2).smallest(Unit.Millisecond)
        val span = 10.hours().minutes(35).seconds(23)
        run {
            check(when (val tryResult = t1.until(args.increment(1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.milliseconds(865).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.milliseconds(864).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(4))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.milliseconds(864).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(5))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.milliseconds(865).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(8))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.milliseconds(864).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(10))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.milliseconds(860).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(20))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.milliseconds(860).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(25))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.milliseconds(850).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(40))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.milliseconds(840).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(50))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.milliseconds(850).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(100))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.milliseconds(800).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(125))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.milliseconds(750).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(200))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.milliseconds(800).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(250))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.milliseconds(750).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(500))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.milliseconds(500).fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/until/roundingincrement-minutes.js
     */
    @kotlin.test.Test
    public fun roundingincrementMinutes(): Result {
        val t1 = time(3, 12, 34, 123456789)
        val t2 = time(13, 47, 57, 988655322)
        val args = TimeDifference.new(t2).smallest(Unit.Minute)
        val span = 10.hours()
        run {
            check(when (val tryResult = t1.until(args.increment(1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.minutes(35).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.minutes(34).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(3))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.minutes(33).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(4))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.minutes(32).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(5))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.minutes(35).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(6))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.minutes(30).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(10))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.minutes(30).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(12))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.minutes(24).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(15))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.minutes(30).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(20))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.minutes(20).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(30))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.minutes(30).fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/until/roundingincrement-nanoseconds.js
     */
    @kotlin.test.Test
    public fun roundingincrementNanoseconds(): Result {
        val t1 = time(3, 12, 34, 123456789)
        val t2 = time(13, 47, 57, 988655322)
        val args = TimeDifference.new(t2).smallest(Unit.Nanosecond)
        val span = 10.hours().minutes(35).seconds(23).milliseconds(865).microseconds(198)
        run {
            check(when (val tryResult = t1.until(args.increment(1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.nanoseconds(533).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.nanoseconds(532).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(4))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.nanoseconds(532).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(5))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.nanoseconds(530).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(8))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.nanoseconds(528).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(10))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.nanoseconds(530).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(20))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.nanoseconds(520).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(25))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.nanoseconds(525).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(40))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.nanoseconds(520).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(50))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.nanoseconds(500).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(100))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.nanoseconds(500).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(125))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.nanoseconds(500).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(200))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.nanoseconds(400).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(250))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.nanoseconds(500).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(500))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.nanoseconds(500).fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/until/roundingincrement-seconds.js
     */
    @kotlin.test.Test
    public fun roundingincrementSeconds(): Result {
        val t1 = time(3, 12, 34, 123456789)
        val t2 = time(13, 47, 57, 988655322)
        val args = TimeDifference.new(t2).smallest(Unit.Second)
        val span = 10.hours().minutes(35)
        run {
            check(when (val tryResult = t1.until(args.increment(1))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.seconds(23).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(2))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.seconds(22).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(3))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.seconds(21).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(4))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.seconds(20).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(5))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.seconds(20).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(6))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.seconds(18).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(10))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.seconds(20).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(12))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.seconds(12).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(15))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.seconds(15).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(20))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.seconds(20).fieldwise())
        }
        run {
            check(when (val tryResult = t1.until(args.increment(30))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.seconds(0).fieldwise())
        }
        return RustResult.Ok(Unit)
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/until/roundingmode-ceil.js
     *
     * NOTE: I got tired of writing tests, so I just wrote tests for one rounding
     * mode. We can rely on more coverage of rounding mode for spans for the span
     * tests.
     */
    @kotlin.test.Test
    public fun roundingmodeCeil(): Result {
        val t1 = time(8, 22, 36, 123456789)
        val t2 = time(12, 39, 40, 987654289)
        val args = TimeDifference.new(t2).mode(RoundMode.Ceil)
        run {
            check(when (val tryResult = t1.until(args.smallest(Unit.Hour))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == 5.hours().fieldwise())
        }
        val span = 4.hours()
        run {
            check(when (val tryResult = t1.until(args.smallest(Unit.Minute))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span.minutes(18).fieldwise())
        }
        val span1 = span.minutes(17)
        run {
            check(when (val tryResult = t1.until(args.smallest(Unit.Second))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span1.seconds(5).fieldwise())
        }
        val span2 = span1.seconds(4)
        run {
            check(when (val tryResult = t1.until(args.smallest(Unit.Millisecond))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span2.milliseconds(865).fieldwise())
        }
        val span3 = span2.milliseconds(864)
        run {
            check(when (val tryResult = t1.until(args.smallest(Unit.Microsecond))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span3.microseconds(198).fieldwise())
        }
        val span4 = span3.microseconds(197)
        run {
            check(when (val tryResult = t1.until(args.smallest(Unit.Nanosecond))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span4.nanoseconds(500).fieldwise())
        }
        val args1 = TimeDifference.new(t1).mode(RoundMode.Ceil)
        run {
            check(when (val tryResult = t2.until(args1.smallest(Unit.Hour))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == -4.hours().fieldwise())
        }
        val span5 = -4.hours()
        run {
            check(when (val tryResult = t2.until(args1.smallest(Unit.Minute))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span5.minutes(17).fieldwise())
        }
        val span6 = span5.minutes(17)
        run {
            check(when (val tryResult = t2.until(args1.smallest(Unit.Second))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span6.seconds(4).fieldwise())
        }
        val span7 = span6.seconds(4)
        run {
            check(when (val tryResult = t2.until(args1.smallest(Unit.Millisecond))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span7.milliseconds(864).fieldwise())
        }
        val span8 = span7.milliseconds(864)
        run {
            check(when (val tryResult = t2.until(args1.smallest(Unit.Microsecond))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span8.microseconds(197).fieldwise())
        }
        val span9 = span8.microseconds(197)
        run {
            check(when (val tryResult = t2.until(args1.smallest(Unit.Nanosecond))) { is RustResult.Ok<*, *> -> tryResult.okValue(); is RustResult.Err<*, *> -> return RustResult.Err(tryResult.errValue()) }.fieldwise() == span9.nanoseconds(500).fieldwise())
        }
        return RustResult.Ok(Unit)
    }
}
