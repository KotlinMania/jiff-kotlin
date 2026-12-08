// port-lint: tests tests/tc39_262/civil/time/round.rs
package io.github.kotlinmania.jiff.tc39262.civil.time.round

public class RoundTests {
    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/rounding-cross-midnight.js
     */
    @kotlin.test.Test
    public fun roundingCrossMidnight() {
        val t1 = time(23, 59, 59, 999999999)
        val t2 = t1.round(Unit.Nanosecond).unwrap()
        check(t2 == t1)
        val t21 = t1.round(Unit.Millisecond).unwrap()
        check(t21 == time(0, 0, 0, 0))
        val t22 = t1.round(Unit.Microsecond).unwrap()
        check(t22 == time(0, 0, 0, 0))
        val t23 = t1.round(Unit.Millisecond).unwrap()
        check(t23 == time(0, 0, 0, 0))
        val t24 = t1.round(Unit.Second).unwrap()
        check(t24 == time(0, 0, 0, 0))
        val t25 = t1.round(Unit.Minute).unwrap()
        check(t25 == time(0, 0, 0, 0))
        val t26 = t1.round(Unit.Hour).unwrap()
        check(t26 == time(0, 0, 0, 0))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/roundingincrement-hours.js
     */
    @kotlin.test.Test
    public fun roundingIncrementHours() {
        val t1 = time(3, 34, 56, 987654321)
        val t2 = t1.round(Pair(Unit.Hour, 1)).unwrap()
        check(t2 == time(4, 0, 0, 0))
        val t21 = t1.round(Pair(Unit.Hour, 2)).unwrap()
        check(t21 == time(4, 0, 0, 0))
        val t22 = t1.round(Pair(Unit.Hour, 3)).unwrap()
        check(t22 == time(3, 0, 0, 0))
        val t23 = t1.round(Pair(Unit.Hour, 4)).unwrap()
        check(t23 == time(4, 0, 0, 0))
        val t24 = t1.round(Pair(Unit.Hour, 6)).unwrap()
        check(t24 == time(6, 0, 0, 0))
        val t25 = t1.round(Pair(Unit.Hour, 8)).unwrap()
        check(t25 == time(0, 0, 0, 0))
        val t26 = t1.round(Pair(Unit.Hour, 12)).unwrap()
        check(t26 == time(0, 0, 0, 0))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/roundingincrement-minutes.js
     */
    @kotlin.test.Test
    public fun roundingIncrementMinutes() {
        val t1 = time(3, 34, 56, 987654321)
        val t2 = t1.round(Pair(Unit.Minute, 1)).unwrap()
        check(t2 == time(3, 35, 0, 0))
        val t21 = t1.round(Pair(Unit.Minute, 2)).unwrap()
        check(t21 == time(3, 34, 0, 0))
        val t22 = t1.round(Pair(Unit.Minute, 3)).unwrap()
        check(t22 == time(3, 36, 0, 0))
        val t23 = t1.round(Pair(Unit.Minute, 4)).unwrap()
        check(t23 == time(3, 36, 0, 0))
        val t24 = t1.round(Pair(Unit.Minute, 5)).unwrap()
        check(t24 == time(3, 35, 0, 0))
        val t25 = t1.round(Pair(Unit.Minute, 6)).unwrap()
        check(t25 == time(3, 36, 0, 0))
        val t26 = t1.round(Pair(Unit.Minute, 10)).unwrap()
        check(t26 == time(3, 30, 0, 0))
        val t27 = t1.round(Pair(Unit.Minute, 12)).unwrap()
        check(t27 == time(3, 36, 0, 0))
        val t28 = t1.round(Pair(Unit.Minute, 15)).unwrap()
        check(t28 == time(3, 30, 0, 0))
        val t29 = t1.round(Pair(Unit.Minute, 20)).unwrap()
        check(t29 == time(3, 40, 0, 0))
        val t210 = t1.round(Pair(Unit.Minute, 30)).unwrap()
        check(t210 == time(3, 30, 0, 0))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/roundingincrement-seconds.js
     */
    @kotlin.test.Test
    public fun roundingIncrementSeconds() {
        val t1 = time(3, 34, 56, 987654321)
        val t2 = t1.round(Pair(Unit.Second, 1)).unwrap()
        check(t2 == time(3, 34, 57, 0))
        val t21 = t1.round(Pair(Unit.Second, 2)).unwrap()
        check(t21 == time(3, 34, 56, 0))
        val t22 = t1.round(Pair(Unit.Second, 3)).unwrap()
        check(t22 == time(3, 34, 57, 0))
        val t23 = t1.round(Pair(Unit.Second, 4)).unwrap()
        check(t23 == time(3, 34, 56, 0))
        val t24 = t1.round(Pair(Unit.Second, 5)).unwrap()
        check(t24 == time(3, 34, 55, 0))
        val t25 = t1.round(Pair(Unit.Second, 6)).unwrap()
        check(t25 == time(3, 34, 54, 0))
        val t26 = t1.round(Pair(Unit.Second, 10)).unwrap()
        check(t26 == time(3, 35, 0, 0))
        val t27 = t1.round(Pair(Unit.Second, 12)).unwrap()
        check(t27 == time(3, 35, 0, 0))
        val t28 = t1.round(Pair(Unit.Second, 15)).unwrap()
        check(t28 == time(3, 35, 0, 0))
        val t29 = t1.round(Pair(Unit.Second, 20)).unwrap()
        check(t29 == time(3, 35, 0, 0))
        val t210 = t1.round(Pair(Unit.Second, 30)).unwrap()
        check(t210 == time(3, 35, 0, 0))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/roundingincrement-milliseconds.js
     */
    @kotlin.test.Test
    public fun roundingIncrementMilliseconds() {
        val t1 = time(3, 34, 56, 987654321)
        val t2 = t1.round(Pair(Unit.Millisecond, 1)).unwrap()
        check(t2 == time(3, 34, 56, 988000000))
        val t21 = t1.round(Pair(Unit.Millisecond, 2)).unwrap()
        check(t21 == time(3, 34, 56, 988000000))
        val t22 = t1.round(Pair(Unit.Millisecond, 4)).unwrap()
        check(t22 == time(3, 34, 56, 988000000))
        val t23 = t1.round(Pair(Unit.Millisecond, 5)).unwrap()
        check(t23 == time(3, 34, 56, 990000000))
        val t24 = t1.round(Pair(Unit.Millisecond, 8)).unwrap()
        check(t24 == time(3, 34, 56, 984000000))
        val t25 = t1.round(Pair(Unit.Millisecond, 10)).unwrap()
        check(t25 == time(3, 34, 56, 990000000))
        val t26 = t1.round(Pair(Unit.Millisecond, 20)).unwrap()
        check(t26 == time(3, 34, 56, 980000000))
        val t27 = t1.round(Pair(Unit.Millisecond, 25)).unwrap()
        check(t27 == time(3, 34, 57, 0))
        val t28 = t1.round(Pair(Unit.Millisecond, 40)).unwrap()
        check(t28 == time(3, 34, 57, 0))
        val t29 = t1.round(Pair(Unit.Millisecond, 50)).unwrap()
        check(t29 == time(3, 34, 57, 0))
        val t210 = t1.round(Pair(Unit.Millisecond, 100)).unwrap()
        check(t210 == time(3, 34, 57, 0))
        val t211 = t1.round(Pair(Unit.Millisecond, 125)).unwrap()
        check(t211 == time(3, 34, 57, 0))
        val t212 = t1.round(Pair(Unit.Millisecond, 200)).unwrap()
        check(t212 == time(3, 34, 57, 0))
        val t213 = t1.round(Pair(Unit.Millisecond, 250)).unwrap()
        check(t213 == time(3, 34, 57, 0))
        val t214 = t1.round(Pair(Unit.Millisecond, 500)).unwrap()
        check(t214 == time(3, 34, 57, 0))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/roundingincrement-microseconds.js
     */
    @kotlin.test.Test
    public fun roundingIncrementMicroseconds() {
        val t1 = time(3, 34, 56, 987654321)
        val t2 = t1.round(Pair(Unit.Microsecond, 1)).unwrap()
        check(t2 == time(3, 34, 56, 987654000))
        val t21 = t1.round(Pair(Unit.Microsecond, 2)).unwrap()
        check(t21 == time(3, 34, 56, 987654000))
        val t22 = t1.round(Pair(Unit.Microsecond, 4)).unwrap()
        check(t22 == time(3, 34, 56, 987656000))
        val t23 = t1.round(Pair(Unit.Microsecond, 5)).unwrap()
        check(t23 == time(3, 34, 56, 987655000))
        val t24 = t1.round(Pair(Unit.Microsecond, 8)).unwrap()
        check(t24 == time(3, 34, 56, 987656000))
        val t25 = t1.round(Pair(Unit.Microsecond, 10)).unwrap()
        check(t25 == time(3, 34, 56, 987650000))
        val t26 = t1.round(Pair(Unit.Microsecond, 20)).unwrap()
        check(t26 == time(3, 34, 56, 987660000))
        val t27 = t1.round(Pair(Unit.Microsecond, 25)).unwrap()
        check(t27 == time(3, 34, 56, 987650000))
        val t28 = t1.round(Pair(Unit.Microsecond, 40)).unwrap()
        check(t28 == time(3, 34, 56, 987640000))
        val t29 = t1.round(Pair(Unit.Microsecond, 50)).unwrap()
        check(t29 == time(3, 34, 56, 987650000))
        val t210 = t1.round(Pair(Unit.Microsecond, 100)).unwrap()
        check(t210 == time(3, 34, 56, 987700000))
        val t211 = t1.round(Pair(Unit.Microsecond, 125)).unwrap()
        check(t211 == time(3, 34, 56, 987625000))
        val t212 = t1.round(Pair(Unit.Microsecond, 200)).unwrap()
        check(t212 == time(3, 34, 56, 987600000))
        val t213 = t1.round(Pair(Unit.Microsecond, 250)).unwrap()
        check(t213 == time(3, 34, 56, 987750000))
        val t214 = t1.round(Pair(Unit.Microsecond, 500)).unwrap()
        check(t214 == time(3, 34, 56, 987500000))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/roundingincrement-nanoseconds.js
     */
    @kotlin.test.Test
    public fun roundingIncrementNanoseconds() {
        val t1 = time(3, 34, 56, 987654321)
        val t2 = t1.round(Pair(Unit.Nanosecond, 1)).unwrap()
        check(t2 == time(3, 34, 56, 987654321))
        val t21 = t1.round(Pair(Unit.Nanosecond, 2)).unwrap()
        check(t21 == time(3, 34, 56, 987654322))
        val t22 = t1.round(Pair(Unit.Nanosecond, 4)).unwrap()
        check(t22 == time(3, 34, 56, 987654320))
        val t23 = t1.round(Pair(Unit.Nanosecond, 5)).unwrap()
        check(t23 == time(3, 34, 56, 987654320))
        val t24 = t1.round(Pair(Unit.Nanosecond, 8)).unwrap()
        check(t24 == time(3, 34, 56, 987654320))
        val t25 = t1.round(Pair(Unit.Nanosecond, 10)).unwrap()
        check(t25 == time(3, 34, 56, 987654320))
        val t26 = t1.round(Pair(Unit.Nanosecond, 20)).unwrap()
        check(t26 == time(3, 34, 56, 987654320))
        val t27 = t1.round(Pair(Unit.Nanosecond, 25)).unwrap()
        check(t27 == time(3, 34, 56, 987654325))
        val t28 = t1.round(Pair(Unit.Nanosecond, 40)).unwrap()
        check(t28 == time(3, 34, 56, 987654320))
        val t29 = t1.round(Pair(Unit.Nanosecond, 50)).unwrap()
        check(t29 == time(3, 34, 56, 987654300))
        val t210 = t1.round(Pair(Unit.Nanosecond, 100)).unwrap()
        check(t210 == time(3, 34, 56, 987654300))
        val t211 = t1.round(Pair(Unit.Nanosecond, 125)).unwrap()
        check(t211 == time(3, 34, 56, 987654375))
        val t212 = t1.round(Pair(Unit.Nanosecond, 200)).unwrap()
        check(t212 == time(3, 34, 56, 987654400))
        val t213 = t1.round(Pair(Unit.Nanosecond, 250)).unwrap()
        check(t213 == time(3, 34, 56, 987654250))
        val t214 = t1.round(Pair(Unit.Nanosecond, 500)).unwrap()
        check(t214 == time(3, 34, 56, 987654500))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/roundingincrement-invalid.js
     */
    @kotlin.test.Test
    public fun roundingIncrementInvalid() {
        val t1 = time(8, 22, 36, 123456789)
        check(t1.round(Pair(Unit.Hour, 11)).isErr())
        check(t1.round(Pair(Unit.Minute, 29)).isErr())
        check(t1.round(Pair(Unit.Second, 29)).isErr())
        check(t1.round(Pair(Unit.Millisecond, 29)).isErr())
        check(t1.round(Pair(Unit.Microsecond, 29)).isErr())
        check(t1.round(Pair(Unit.Nanosecond, 29)).isErr())
        check(t1.round(Pair(Unit.Hour, 24)).isErr())
        check(t1.round(Pair(Unit.Minute, 60)).isErr())
        check(t1.round(Pair(Unit.Second, 60)).isErr())
        check(t1.round(Pair(Unit.Millisecond, 1000)).isErr())
        check(t1.round(Pair(Unit.Microsecond, 1000)).isErr())
        check(t1.round(Pair(Unit.Nanosecond, 1000)).isErr())
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/roundingincrement-out-of-range.js
     */
    @kotlin.test.Test
    public fun roundingIncrementOutOfRange() {
        val t1 = time(12, 34, 56, 5)
        check(t1.round(Pair(Unit.Nanosecond, -1)).isErr())
        check(t1.round(Pair(Unit.Nanosecond, 0)).isErr())
        check(t1.round(Pair(Unit.Nanosecond, 1000)).isErr())
        check(t1.round(Pair(Unit.Nanosecond, 1000000001)).isErr())
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/roundingmode-ceil.js
     */
    @kotlin.test.Test
    public fun roundingModeCeil() {
        val t1 = time(13, 46, 23, 123987500)
        val round = TimeRound.new().smallest(Unit.Hour).mode(RoundMode.Ceil)
        val t2 = t1.round(round).unwrap()
        check(t2 == time(14, 0, 0, 0))
        val round1 = TimeRound.new().smallest(Unit.Minute).mode(RoundMode.Ceil)
        val t21 = t1.round(round1).unwrap()
        check(t21 == time(13, 47, 0, 0))
        val round2 = TimeRound.new().smallest(Unit.Second).mode(RoundMode.Ceil)
        val t22 = t1.round(round2).unwrap()
        check(t22 == time(13, 46, 24, 0))
        val round3 = TimeRound.new().smallest(Unit.Millisecond).mode(RoundMode.Ceil)
        val t23 = t1.round(round3).unwrap()
        check(t23 == time(13, 46, 23, 124000000))
        val round4 = TimeRound.new().smallest(Unit.Microsecond).mode(RoundMode.Ceil)
        val t24 = t1.round(round4).unwrap()
        check(t24 == time(13, 46, 23, 123988000))
        val round5 = TimeRound.new().smallest(Unit.Nanosecond).mode(RoundMode.Ceil)
        val t25 = t1.round(round5).unwrap()
        check(t25 == time(13, 46, 23, 123987500))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/roundingmode-expand.js
     */
    @kotlin.test.Test
    public fun roundingModeExpand() {
        val t1 = time(13, 46, 23, 123987500)
        val round = TimeRound.new().smallest(Unit.Hour).mode(RoundMode.Expand)
        val t2 = t1.round(round).unwrap()
        check(t2 == time(14, 0, 0, 0))
        val round1 = TimeRound.new().smallest(Unit.Minute).mode(RoundMode.Expand)
        val t21 = t1.round(round1).unwrap()
        check(t21 == time(13, 47, 0, 0))
        val round2 = TimeRound.new().smallest(Unit.Second).mode(RoundMode.Expand)
        val t22 = t1.round(round2).unwrap()
        check(t22 == time(13, 46, 24, 0))
        val round3 = TimeRound.new().smallest(Unit.Millisecond).mode(RoundMode.Expand)
        val t23 = t1.round(round3).unwrap()
        check(t23 == time(13, 46, 23, 124000000))
        val round4 = TimeRound.new().smallest(Unit.Microsecond).mode(RoundMode.Expand)
        val t24 = t1.round(round4).unwrap()
        check(t24 == time(13, 46, 23, 123988000))
        val round5 = TimeRound.new().smallest(Unit.Nanosecond).mode(RoundMode.Expand)
        val t25 = t1.round(round5).unwrap()
        check(t25 == time(13, 46, 23, 123987500))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/roundingmode-floor.js
     */
    @kotlin.test.Test
    public fun roundingModeFloor() {
        val t1 = time(13, 46, 23, 123987500)
        val round = TimeRound.new().smallest(Unit.Hour).mode(RoundMode.Floor)
        val t2 = t1.round(round).unwrap()
        check(t2 == time(13, 0, 0, 0))
        val round1 = TimeRound.new().smallest(Unit.Minute).mode(RoundMode.Floor)
        val t21 = t1.round(round1).unwrap()
        check(t21 == time(13, 46, 0, 0))
        val round2 = TimeRound.new().smallest(Unit.Second).mode(RoundMode.Floor)
        val t22 = t1.round(round2).unwrap()
        check(t22 == time(13, 46, 23, 0))
        val round3 = TimeRound.new().smallest(Unit.Millisecond).mode(RoundMode.Floor)
        val t23 = t1.round(round3).unwrap()
        check(t23 == time(13, 46, 23, 123000000))
        val round4 = TimeRound.new().smallest(Unit.Microsecond).mode(RoundMode.Floor)
        val t24 = t1.round(round4).unwrap()
        check(t24 == time(13, 46, 23, 123987000))
        val round5 = TimeRound.new().smallest(Unit.Nanosecond).mode(RoundMode.Floor)
        val t25 = t1.round(round5).unwrap()
        check(t25 == time(13, 46, 23, 123987500))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/roundingmode-halfCeil.js
     */
    @kotlin.test.Test
    public fun roundingModeHalfCeil() {
        val t1 = time(13, 46, 23, 123987500)
        val round = TimeRound.new().smallest(Unit.Hour).mode(RoundMode.HalfCeil)
        val t2 = t1.round(round).unwrap()
        check(t2 == time(14, 0, 0, 0))
        val round1 = TimeRound.new().smallest(Unit.Minute).mode(RoundMode.HalfCeil)
        val t21 = t1.round(round1).unwrap()
        check(t21 == time(13, 46, 0, 0))
        val round2 = TimeRound.new().smallest(Unit.Second).mode(RoundMode.HalfCeil)
        val t22 = t1.round(round2).unwrap()
        check(t22 == time(13, 46, 23, 0))
        val round3 = TimeRound.new().smallest(Unit.Millisecond).mode(RoundMode.HalfCeil)
        val t23 = t1.round(round3).unwrap()
        check(t23 == time(13, 46, 23, 124000000))
        val round4 = TimeRound.new().smallest(Unit.Microsecond).mode(RoundMode.HalfCeil)
        val t24 = t1.round(round4).unwrap()
        check(t24 == time(13, 46, 23, 123988000))
        val round5 = TimeRound.new().smallest(Unit.Nanosecond).mode(RoundMode.HalfCeil)
        val t25 = t1.round(round5).unwrap()
        check(t25 == time(13, 46, 23, 123987500))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/roundingmode-halfEven.js
     */
    @kotlin.test.Test
    public fun roundingModeHalfEven() {
        val t1 = time(13, 46, 23, 123987500)
        val round = TimeRound.new().smallest(Unit.Hour).mode(RoundMode.HalfEven)
        val t2 = t1.round(round).unwrap()
        check(t2 == time(14, 0, 0, 0))
        val round1 = TimeRound.new().smallest(Unit.Minute).mode(RoundMode.HalfEven)
        val t21 = t1.round(round1).unwrap()
        check(t21 == time(13, 46, 0, 0))
        val round2 = TimeRound.new().smallest(Unit.Second).mode(RoundMode.HalfEven)
        val t22 = t1.round(round2).unwrap()
        check(t22 == time(13, 46, 23, 0))
        val round3 = TimeRound.new().smallest(Unit.Millisecond).mode(RoundMode.HalfEven)
        val t23 = t1.round(round3).unwrap()
        check(t23 == time(13, 46, 23, 124000000))
        val round4 = TimeRound.new().smallest(Unit.Microsecond).mode(RoundMode.HalfEven)
        val t24 = t1.round(round4).unwrap()
        check(t24 == time(13, 46, 23, 123988000))
        val round5 = TimeRound.new().smallest(Unit.Nanosecond).mode(RoundMode.HalfEven)
        val t25 = t1.round(round5).unwrap()
        check(t25 == time(13, 46, 23, 123987500))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/roundingmode-halfExpand.js
     */
    @kotlin.test.Test
    public fun roundingModeHalfExpand() {
        val t1 = time(13, 46, 23, 123987500)
        val round = TimeRound.new().smallest(Unit.Hour).mode(RoundMode.HalfExpand)
        val t2 = t1.round(round).unwrap()
        check(t2 == time(14, 0, 0, 0))
        val round1 = TimeRound.new().smallest(Unit.Minute).mode(RoundMode.HalfExpand)
        val t21 = t1.round(round1).unwrap()
        check(t21 == time(13, 46, 0, 0))
        val round2 = TimeRound.new().smallest(Unit.Second).mode(RoundMode.HalfExpand)
        val t22 = t1.round(round2).unwrap()
        check(t22 == time(13, 46, 23, 0))
        val round3 = TimeRound.new().smallest(Unit.Millisecond).mode(RoundMode.HalfExpand)
        val t23 = t1.round(round3).unwrap()
        check(t23 == time(13, 46, 23, 124000000))
        val round4 = TimeRound.new().smallest(Unit.Microsecond).mode(RoundMode.HalfExpand)
        val t24 = t1.round(round4).unwrap()
        check(t24 == time(13, 46, 23, 123988000))
        val round5 = TimeRound.new().smallest(Unit.Nanosecond).mode(RoundMode.HalfExpand)
        val t25 = t1.round(round5).unwrap()
        check(t25 == time(13, 46, 23, 123987500))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/roundingmode-halfFloor.js
     */
    @kotlin.test.Test
    public fun roundingModeHalfFloor() {
        val t1 = time(13, 46, 23, 123987500)
        val round = TimeRound.new().smallest(Unit.Hour).mode(RoundMode.HalfFloor)
        val t2 = t1.round(round).unwrap()
        check(t2 == time(14, 0, 0, 0))
        val round1 = TimeRound.new().smallest(Unit.Minute).mode(RoundMode.HalfFloor)
        val t21 = t1.round(round1).unwrap()
        check(t21 == time(13, 46, 0, 0))
        val round2 = TimeRound.new().smallest(Unit.Second).mode(RoundMode.HalfFloor)
        val t22 = t1.round(round2).unwrap()
        check(t22 == time(13, 46, 23, 0))
        val round3 = TimeRound.new().smallest(Unit.Millisecond).mode(RoundMode.HalfFloor)
        val t23 = t1.round(round3).unwrap()
        check(t23 == time(13, 46, 23, 124000000))
        val round4 = TimeRound.new().smallest(Unit.Microsecond).mode(RoundMode.HalfFloor)
        val t24 = t1.round(round4).unwrap()
        check(t24 == time(13, 46, 23, 123987000))
        val round5 = TimeRound.new().smallest(Unit.Nanosecond).mode(RoundMode.HalfFloor)
        val t25 = t1.round(round5).unwrap()
        check(t25 == time(13, 46, 23, 123987500))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/roundingmode-halfTrunc.js
     */
    @kotlin.test.Test
    public fun roundingModeHalfTrunc() {
        val t1 = time(13, 46, 23, 123987500)
        val round = TimeRound.new().smallest(Unit.Hour).mode(RoundMode.HalfTrunc)
        val t2 = t1.round(round).unwrap()
        check(t2 == time(14, 0, 0, 0))
        val round1 = TimeRound.new().smallest(Unit.Minute).mode(RoundMode.HalfTrunc)
        val t21 = t1.round(round1).unwrap()
        check(t21 == time(13, 46, 0, 0))
        val round2 = TimeRound.new().smallest(Unit.Second).mode(RoundMode.HalfTrunc)
        val t22 = t1.round(round2).unwrap()
        check(t22 == time(13, 46, 23, 0))
        val round3 = TimeRound.new().smallest(Unit.Millisecond).mode(RoundMode.HalfTrunc)
        val t23 = t1.round(round3).unwrap()
        check(t23 == time(13, 46, 23, 124000000))
        val round4 = TimeRound.new().smallest(Unit.Microsecond).mode(RoundMode.HalfTrunc)
        val t24 = t1.round(round4).unwrap()
        check(t24 == time(13, 46, 23, 123987000))
        val round5 = TimeRound.new().smallest(Unit.Nanosecond).mode(RoundMode.HalfTrunc)
        val t25 = t1.round(round5).unwrap()
        check(t25 == time(13, 46, 23, 123987500))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/roundingmode-trunc.js
     */
    @kotlin.test.Test
    public fun roundingModeTrunc() {
        val t1 = time(13, 46, 23, 123987500)
        val round = TimeRound.new().smallest(Unit.Hour).mode(RoundMode.Trunc)
        val t2 = t1.round(round).unwrap()
        check(t2 == time(13, 0, 0, 0))
        val round1 = TimeRound.new().smallest(Unit.Minute).mode(RoundMode.Trunc)
        val t21 = t1.round(round1).unwrap()
        check(t21 == time(13, 46, 0, 0))
        val round2 = TimeRound.new().smallest(Unit.Second).mode(RoundMode.Trunc)
        val t22 = t1.round(round2).unwrap()
        check(t22 == time(13, 46, 23, 0))
        val round3 = TimeRound.new().smallest(Unit.Millisecond).mode(RoundMode.Trunc)
        val t23 = t1.round(round3).unwrap()
        check(t23 == time(13, 46, 23, 123000000))
        val round4 = TimeRound.new().smallest(Unit.Microsecond).mode(RoundMode.Trunc)
        val t24 = t1.round(round4).unwrap()
        check(t24 == time(13, 46, 23, 123987000))
        val round5 = TimeRound.new().smallest(Unit.Nanosecond).mode(RoundMode.Trunc)
        val t25 = t1.round(round5).unwrap()
        check(t25 == time(13, 46, 23, 123987500))
    }

    /**
     * DIFFERENCE: Unlike Temporal, we permit the smallest unit to be missing. It
     * defaults to `Nanosecond`.
     *
     * Source: https://github.com/tc39/test262/blob/62626e083bd506124aac6c799464d76c2c42851b/test/built-ins/Temporal/PlainTime/prototype/round/smallestunit-missing.js
     */
    @kotlin.test.Test
    public fun smallestUnitMissing() {
        val t1 = time(13, 46, 23, 123987499)
        val t2 = t1.round(TimeRound.new()).unwrap()
        check(t2 == t1)
        val t21 = t1.round(TimeRound.new().increment(500)).unwrap()
        check(t21 == time(13, 46, 23, 123987500))
    }
}
