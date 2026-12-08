// port-lint: tests timestamp.rs
package io.github.kotlinmania.jiff.timestamp

import io.github.kotlinmania.insta.runtime.assertSnapshot
import io.github.kotlinmania.jiff.civil.date.Date
import io.github.kotlinmania.jiff.civil.datetime
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.civil.time.Time
import io.github.kotlinmania.jiff.shared.posix.toDatetime
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.second
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.rangeint.Ri32
import io.github.kotlinmania.jiff.util.rangeint.Ri64
import io.github.kotlinmania.jiff.util.t.FractionalNanosecond
import io.github.kotlinmania.jiff.util.t.NANOS_PER_SECOND
import io.github.kotlinmania.jiff.util.t.UnixEpochDay
import io.github.kotlinmania.jiff.util.t.UnixSeconds
import io.github.kotlinmania.jiff.util.t.c
import io.github.kotlinmania.quickcheck.Arbitrary
import io.github.kotlinmania.quickcheck.Gen
import io.github.kotlinmania.rustlang.core.convert.num.from
import io.github.kotlinmania.rustlang.core.io.cursor.Cursor
import io.github.kotlinmania.rustlang.core.mem.UnresolvedTypeLayout
import io.github.kotlinmania.rustlang.core.mem.sizeOf
import io.github.kotlinmania.rustlang.core.num.saturatingAdd
import io.github.kotlinmania.rustlang.core.num.saturatingSub
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.serdeyaml.fromReader
import io.github.kotlinmania.serdeyaml.fromSlice
import io.github.kotlinmania.serdeyaml.fromStr

public fun arbitraryTimestamp(g: Gen): Timestamp {
    val seconds: UnixSeconds = Arbitrary.arbitrary(g)
    var nanoseconds: FractionalNanosecond = Arbitrary.arbitrary(g)
    // nanoseconds must be zero for the minimum second value,
    // so just clamp it to 0.
    if (seconds == Ri64.MIN_REPR && nanoseconds < 0) {
        nanoseconds = c(0L).rinto()
    }
    return Timestamp.newRanged(seconds, nanoseconds).unwrapOrDefault(defaultTFn = { Timestamp.default() })
}

public fun Timestamp.shrink(): Iterator<Timestamp> {
    val second = this.asSecondRanged()
    val nanosecond = this.subsecNanosecondRanged()
    return Pair(second, nanosecond).shrink().mapNotNull({ (second1, nanosecond1) ->
        if (second1 == Ri64.MIN_REPR && nanosecond1 > 0) {
            null
        } else {
            Timestamp.newRanged(second1, nanosecond1).ok()
        }
    })
}

internal fun mktime(seconds: Long, nanos: Int): Timestamp = Timestamp.new(seconds, nanos).unwrap()

internal fun mkdt(year: Short, month: Byte, day: Byte, hour: Byte, minute: Byte, second: Byte, nano: Int): DateTime {
    val date = Date.new(year, month, day).unwrap()
    val time = Time.new(hour, minute, second, nano).unwrap()
    return DateTime.fromParts(date, time)
}

public class TimestampInlineTests {
    @kotlin.test.Test
    public fun toDatetimeSpecificExamples() {
        val tests = listOf(Pair(Pair(Ri64.MIN_REPR, 0), listOf(-9999, 1, 2, 1, 59, 59, 0)), Pair(Pair(Ri64.MIN_REPR + 1, -999999999), listOf(-9999, 1, 2, 1, 59, 59, 1)), Pair(Pair(-1, 1), listOf(1969, 12, 31, 23, 59, 59, 1)), Pair(Pair(Ri64.MAX_REPR, 0), listOf(9999, 12, 30, 22, 0, 0, 0)), Pair(Pair(Ri64.MAX_REPR - 1, 0), listOf(9999, 12, 30, 21, 59, 59, 0)), Pair(Pair(Ri64.MAX_REPR - 1, 999999999), listOf(9999, 12, 30, 21, 59, 59, 999999999)), Pair(Pair(Ri64.MAX_REPR, 999999999), listOf(9999, 12, 30, 22, 0, 0, 999999999)), Pair(Pair(-2, -1), listOf(1969, 12, 31, 23, 59, 57, 999999999)), Pair(Pair(-86398, -1), listOf(1969, 12, 31, 0, 0, 1, 999999999)), Pair(Pair(-86399, -1), listOf(1969, 12, 31, 0, 0, 0, 999999999)), Pair(Pair(-86400, -1), listOf(1969, 12, 30, 23, 59, 59, 999999999)))
        for ((t, dt) in tests) {
            val timestamp = mktime(t.first, t.second)
            val datetime = mkdt(dt.first, dt.second, dt.third, dt[3], dt[4], dt[5], dt[6])
            check(Offset.UTC.toDatetime(timestamp) == datetime)
            check(timestamp == datetime.toZoned(TimeZone.UTC).unwrap().timestamp())
        }
    }

    @kotlin.test.Test
    public fun toDatetimeManySecondsInSomeDays() {
        val days = longArrayOf(Long.from(UnixEpochDay.MIN_REPR), -1000L, -5L, 23L, 2000L, Long.from(UnixEpochDay.MAX_REPR))
        val seconds = listOf(-86400, -10, -9, -8, -7, -6, -5, -4, -3, -2, -1, 0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 86400)
        val nanos = listOf(0, 1, 5, 999999999)
        for (day in days) {
            val midpoint = day * 86400L
            for (second in seconds) {
                val second1 = midpoint + second
                if (!Ri64.contains(second1)) {
                    continue
                }
                for (nano in nanos) {
                    if (second1 == Ri64.MIN_REPR && nano != 0) {
                        continue
                    }
                    val t = Timestamp.new(second1, nano).unwrap()
                    val got = when (val tryResult = Offset.UTC.toDatetime(t).toZoned(TimeZone.UTC)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> continue }
                    check(t == got.timestamp())
                }
            }
        }
    }

    @kotlin.test.Test
    public fun invalidTime() {
        check(Timestamp.new(Ri64.MIN_REPR, -1).isErr())
        check(Timestamp.new(Ri64.MIN_REPR, -999999999).isErr())
        // These are greater than the minimum and thus okay!
        check(Timestamp.new(Ri64.MIN_REPR, 1).isOk())
        check(Timestamp.new(Ri64.MIN_REPR, 999999999).isOk())
    }

    @kotlin.test.Test
    public fun timestampSize() {
        run {
            check(40 == sizeOf<Timestamp>(typeLayoutT = UnresolvedTypeLayout<Timestamp>()))
        }
    }

    @kotlin.test.Test
    public fun nanosecondRoundtripBoundaries() {
        val inst = Timestamp.MIN
        val nanos = inst.asNanosecondRanged()
        check(0 == nanos % NANOS_PER_SECOND)
        val got = Timestamp.fromNanosecondRanged(nanos)
        check(inst == got)
        val inst1 = Timestamp.MAX
        val nanos1 = inst1.asNanosecondRanged()
        check(Ri32.MAX_SELF == nanos1 % NANOS_PER_SECOND)
        val got1 = Timestamp.fromNanosecondRanged(nanos1)
        check(inst1 == got1)
    }

    @kotlin.test.Test
    public fun timestampSaturatingAdd() {
        assertSnapshot(Timestamp.MIN.saturatingAdd(Span.new().days(1)).unwrapErr(), "saturating `Timestamp` arithmetic requires only time units: operation can only be performed with units of hours or smaller, but found non-zero day units (operations on `Timestamp`, `tz::Offset` and `civil::Time` don't support calendar units in a `Span`)")
    }

    @kotlin.test.Test
    public fun timestampSaturatingSub() {
        assertSnapshot(Timestamp.MAX.saturatingSub(Span.new().days(1)).unwrapErr(), "saturating `Timestamp` arithmetic requires only time units: operation can only be performed with units of hours or smaller, but found non-zero day units (operations on `Timestamp`, `tz::Offset` and `civil::Time` don't support calendar units in a `Span`)")
    }

    /**
     * A `serde` deserializer compatibility test.
     *
     * Serde YAML used to be unable to deserialize `jiff` types,
     * as deserializing from bytes is not supported by the deserializer.
     *
     * - <https://github.com/BurntSushi/jiff/issues/138>
     * - <https://github.com/BurntSushi/jiff/discussions/148>
     */
    @kotlin.test.Test
    public fun timestampDeserializeYaml() {
        val expected = datetime(2024, 10, 31, 16, 33, 53, 123456789).toZoned(TimeZone.UTC).unwrap().timestamp()
        val deserialized: Timestamp = fromStr("2024-10-31T16:33:53.123456789+00:00").unwrap()
        check(deserialized == expected)
        val deserialized1: Timestamp = fromSlice(("2024-10-31T16:33:53.123456789+00:00").encodeToByteArray().map { it.toUByte() }).unwrap()
        check(deserialized1 == expected)
        val cursor = Cursor.new("2024-10-31T16:33:53.123456789+00:00".encodeToByteArray())
        val deserialized2: Timestamp = fromReader(cursor).unwrap()
        check(deserialized2 == expected)
    }

    @kotlin.test.Test
    public fun timestampPrecisionLoss() {
        val ts1: Timestamp = "2025-01-25T19:32:21.783444592+01:00".parse().unwrap()
        val span = 1.second()
        val ts2 = ts1 + span
        check(ts2.toString() == "2025-01-25T18:32:22.783444592Z")
        check(ts1 == ts2 - span)
    }
}
