// port-lint: tests civil/time.rs
package io.github.kotlinmania.jiff.civil.time

import io.github.kotlinmania.jiff.civil.time
import io.github.kotlinmania.jiff.duration.Duration
import io.github.kotlinmania.jiff.signedduration.SignedDuration
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.span.days
import io.github.kotlinmania.jiff.span.hours
import io.github.kotlinmania.jiff.span.spanEq
import io.github.kotlinmania.jiff.util.rangeint.Ri32
import io.github.kotlinmania.jiff.util.rangeint.Ri8
import io.github.kotlinmania.jiff.util.t.Hour
import io.github.kotlinmania.jiff.util.t.Microsecond
import io.github.kotlinmania.jiff.util.t.Millisecond
import io.github.kotlinmania.jiff.util.t.Minute
import io.github.kotlinmania.jiff.util.t.NANOS_PER_CIVIL_DAY
import io.github.kotlinmania.jiff.util.t.Nanosecond
import io.github.kotlinmania.jiff.util.t.Second
import io.github.kotlinmania.jiff.util.t.SpanHours
import io.github.kotlinmania.jiff.util.t.SpanMicroseconds
import io.github.kotlinmania.jiff.util.t.SpanMilliseconds
import io.github.kotlinmania.jiff.util.t.SpanMinutes
import io.github.kotlinmania.jiff.util.t.SpanNanoseconds
import io.github.kotlinmania.jiff.util.t.SpanSeconds
import io.github.kotlinmania.quickcheck.Gen
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.io.cursor.Cursor
import io.github.kotlinmania.rustlang.core.mem.UnresolvedTypeLayout
import io.github.kotlinmania.rustlang.core.mem.sizeOf
import io.github.kotlinmania.rustlang.core.num.remEuclid
import io.github.kotlinmania.serdeyaml.fromReader
import io.github.kotlinmania.serdeyaml.fromSlice
import io.github.kotlinmania.serdeyaml.fromStr

public fun arbitraryTime(g: Gen): Time {
    val hour = Ri8.arbitrary(g)
    val minute = Ri8.arbitrary(g)
    val second = Ri8.arbitrary(g)
    val subsecNanosecond = Ri32.arbitrary(g)
    return Time.newRanged(hour, minute, second, subsecNanosecond)
}

public fun Time.shrink(): Iterator<Time> =
    listOf(this.hourRanged(), this.minuteRanged(), this.secondRanged(), this.subsecNanosecondRanged()).shrink().map({ (hour, minute, second, subsecNanosecond) ->
        Time.newRanged(hour, minute, second, subsecNanosecond)
    })

public class TimeInlineTests {
    @kotlin.test.Test
    public fun min() {
        val t = Time.MIN
        check(t.hour() == 0.toByte())
        check(t.minute() == 0.toByte())
        check(t.second() == 0.toByte())
        check(t.subsecNanosecond() == 0)
    }

    @kotlin.test.Test
    public fun max() {
        val t = Time.MAX
        check(t.hour() == 23.toByte())
        check(t.minute() == 59.toByte())
        check(t.second() == 59.toByte())
        check(t.subsecNanosecond() == 999999999)
    }

    @kotlin.test.Test
    public fun invalid() {
        check(Time.new(24, 0, 0, 0).isErr())
        check(Time.new(23, 60, 0, 0).isErr())
        check(Time.new(23, 59, 60, 0).isErr())
        check(Time.new(23, 59, 61, 0).isErr())
        check(Time.new((-1).toByte(), 0, 0, 0).isErr())
        check(Time.new(0, (-1).toByte(), 0, 0).isErr())
        check(Time.new(0, 0, (-1).toByte(), 0).isErr())
        check(Time.new(0, 0, 0, 1000000000).isErr())
        check(Time.new(0, 0, 0, -1).isErr())
        check(Time.new(23, 59, 59, 1000000000).isErr())
        check(Time.new(23, 59, 59, -1).isErr())
    }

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
        val t11 = time(22, 15, 0, 0)
        check(time(22, 30, 0, 0) == t11.round(TimeRound.new().smallest(Unit.Minute).increment(30L)).unwrap())
    }

    @kotlin.test.Test
    public fun overflowingAdd() {
        val t1 = time(23, 30, 0, 0)
        val (t2, span) = t1.overflowingAdd(5.hours()).unwrap()
        check(t2 == time(4, 30, 0, 0))
        spanEq(span, 1.days())
    }

    @kotlin.test.Test
    public fun overflowingAddOverflows() {
        val t1 = time(23, 30, 0, 0)
        val span = Span.new().hours(SpanHours.MAX_REPR).minutes(SpanMinutes.MAX_REPR).seconds(SpanSeconds.MAX_REPR).milliseconds(SpanMilliseconds.MAX_REPR).microseconds(SpanMicroseconds.MAX_REPR).nanoseconds(SpanNanoseconds.MAX_REPR)
        check(t1.overflowingAdd(span).isErr())
    }

    @kotlin.test.Test
    public fun timeSize() {
        run {
            check(24 == sizeOf<Time>(typeLayoutT = UnresolvedTypeLayout<Time>()))
        }
    }

    // This test checks that a wrapping subtraction with the minimum signed
    // duration is as expected.
    @kotlin.test.Test
    public fun wrappingSubSignedDurationMin() {
        val max = -SignedDuration.MIN.asNanos()
        val got = time(15, 30, 8, 999999999).toNanosecond()
        val expected = max.remEuclid(NANOS_PER_CIVIL_DAY.bound())
        check(got == expected)
    }

    // This test checks that a wrapping subtraction with the maximum signed
    // duration is as expected.
    @kotlin.test.Test
    public fun wrappingSubSignedDurationMax() {
        val max = -SignedDuration.MAX.asNanos()
        val got = time(8, 29, 52, 1).toNanosecond()
        val expected = max.remEuclid(NANOS_PER_CIVIL_DAY.bound())
        check(got == expected)
    }

    // This test checks that a wrapping subtraction with the maximum unsigned
    // duration is as expected.
    @kotlin.test.Test
    public fun wrappingSubUnsignedDurationMax() {
        val max = -I128.tryFrom(io.github.kotlinmania.rustlang.core.time.Duration.MAX.asNanos()).unwrap()
        val got = time(16, 59, 44, 1).toNanosecond()
        val expected = max.remEuclid(NANOS_PER_CIVIL_DAY.bound())
        check(got == expected)
    }

    /**
     * # `serde` deserializer compatibility test
     *
     * Serde YAML used to be unable to deserialize `jiff` types,
     * as deserializing from bytes is not supported by the deserializer.
     *
     * - <https://github.com/BurntSushi/jiff/issues/138>
     * - <https://github.com/BurntSushi/jiff/discussions/148>
     */
    @kotlin.test.Test
    public fun civilTimeDeserializeYaml() {
        val expected = time(16, 35, 4, 987654321)
        val deserialized: Time = fromStr("16:35:04.987654321").unwrap()
        check(deserialized == expected)
        val deserialized1: Time = fromSlice(("16:35:04.987654321").encodeToByteArray().map { it.toUByte() }).unwrap()
        check(deserialized1 == expected)
        val cursor = Cursor.new("16:35:04.987654321".encodeToByteArray())
        val deserialized2: Time = fromReader(cursor).unwrap()
        check(deserialized2 == expected)
    }
}
