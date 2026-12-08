// port-lint: tests civil/datetime.rs
package io.github.kotlinmania.jiff.civil.datetime

import io.github.kotlinmania.jiff.civil.date
import io.github.kotlinmania.jiff.civil.date.Date
import io.github.kotlinmania.jiff.civil.datetime
import io.github.kotlinmania.jiff.civil.time
import io.github.kotlinmania.jiff.civil.time.Time
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.span.days
import io.github.kotlinmania.jiff.span.hours
import io.github.kotlinmania.jiff.span.microseconds
import io.github.kotlinmania.jiff.span.milliseconds
import io.github.kotlinmania.jiff.span.minutes
import io.github.kotlinmania.jiff.span.month
import io.github.kotlinmania.jiff.span.months
import io.github.kotlinmania.jiff.span.nanoseconds
import io.github.kotlinmania.jiff.span.seconds
import io.github.kotlinmania.jiff.span.spanEq
import io.github.kotlinmania.jiff.span.years
import io.github.kotlinmania.jiff.util.round.mode.RoundMode
import io.github.kotlinmania.quickcheck.Gen
import io.github.kotlinmania.rustlang.core.io.cursor.Cursor
import io.github.kotlinmania.rustlang.core.mem.UnresolvedTypeLayout
import io.github.kotlinmania.rustlang.core.mem.sizeOf
import io.github.kotlinmania.serdeyaml.fromReader
import io.github.kotlinmania.serdeyaml.fromSlice
import io.github.kotlinmania.serdeyaml.fromStr

public fun arbitraryDateTime(g: Gen): DateTime {
    val date = Date.arbitrary(g)
    val time = Time.arbitrary(g)
    return DateTime.fromParts(date, time)
}

public fun DateTime.shrink(): Iterator<DateTime> = Pair(this.date(), this.time()).shrink().map({ (date, time) -> DateTime.fromParts(date, time) })

public class DatetimeInlineTests {
    @kotlin.test.Test
    public fun fromTemporalDocs() {
        val dt = DateTime.fromParts(date(1995, 12, 7), time(3, 24, 30, 3500))
        val got = dt.round(Unit.Hour).unwrap()
        val expected = DateTime.fromParts(date(1995, 12, 7), time(3, 0, 0, 0))
        check(got == expected)
        val got1 = dt.round(Pair(Unit.Minute, 30)).unwrap()
        val expected1 = DateTime.fromParts(date(1995, 12, 7), time(3, 30, 0, 0))
        check(got1 == expected1)
        val got2 = dt.round(DateTimeRound.new().smallest(Unit.Minute).increment(30L).mode(RoundMode.Floor)).unwrap()
        val expected2 = DateTime.fromParts(date(1995, 12, 7), time(3, 0, 0, 0))
        check(got2 == expected2)
    }

    @kotlin.test.Test
    public fun since() {
        val later = date(2024, 5, 9).at(2, 0, 0, 0)
        val earlier = date(2024, 5, 8).at(3, 0, 0, 0)
        spanEq(later.since(earlier).unwrap(), 23.hours())
        val later1 = date(2024, 5, 9).at(3, 0, 0, 0)
        val earlier1 = date(2024, 5, 8).at(2, 0, 0, 0)
        spanEq(later1.since(earlier1).unwrap(), 1.days().hours(1))
        val later2 = date(2024, 5, 9).at(2, 0, 0, 0)
        val earlier2 = date(2024, 5, 10).at(3, 0, 0, 0)
        spanEq(later2.since(earlier2).unwrap(), -1.days().hours(1))
        val later3 = date(2024, 5, 9).at(3, 0, 0, 0)
        val earlier3 = date(2024, 5, 10).at(2, 0, 0, 0)
        spanEq(later3.since(earlier3).unwrap(), -23.hours())
    }

    @kotlin.test.Test
    public fun until() {
        val a = date(9999, 12, 30).at(3, 0, 0, 0)
        val b = date(9999, 12, 31).at(2, 0, 0, 0)
        spanEq(a.until(b).unwrap(), 23.hours())
        val a1 = date((-9999).toShort(), 1, 2).at(2, 0, 0, 0)
        val b1 = date((-9999).toShort(), 1, 1).at(3, 0, 0, 0)
        spanEq(a1.until(b1).unwrap(), -23.hours())
        val a2 = date(1995, 12, 7).at(3, 24, 30, 3500)
        val b2 = date(2019, 1, 31).at(15, 30, 0, 0)
        spanEq(a2.until(b2).unwrap(), 8456.days().hours(12).minutes(5).seconds(29).milliseconds(999).microseconds(996).nanoseconds(500))
        spanEq(a2.until(Pair(Unit.Year, b2)).unwrap(), 23.years().months(1).days(24).hours(12).minutes(5).seconds(29).milliseconds(999).microseconds(996).nanoseconds(500))
        spanEq(b2.until(Pair(Unit.Year, a2)).unwrap(), -23.years().months(1).days(24).hours(12).minutes(5).seconds(29).milliseconds(999).microseconds(996).nanoseconds(500))
        spanEq(a2.until(Pair(Unit.Nanosecond, b2)).unwrap(), 730641929999996500L.nanoseconds())
        val a3 = date((-9999).toShort(), 1, 1).at(0, 0, 0, 0)
        val b3 = date(9999, 12, 31).at(23, 59, 59, 999999999)
        check(a3.until(Pair(Unit.Nanosecond, b3)).isErr())
        spanEq(a3.until(Pair(Unit.Microsecond, b3)).unwrap(), Span.new().microseconds(631107417600000000L - 1L).nanoseconds(999))
    }

    @kotlin.test.Test
    public fun untilMonthLengths() {
        val jan1 = date(2020, 1, 1).at(0, 0, 0, 0)
        val feb1 = date(2020, 2, 1).at(0, 0, 0, 0)
        val mar1 = date(2020, 3, 1).at(0, 0, 0, 0)
        spanEq(jan1.until(feb1).unwrap(), 31.days())
        spanEq(jan1.until(Pair(Unit.Month, feb1)).unwrap(), 1.month())
        spanEq(feb1.until(mar1).unwrap(), 29.days())
        spanEq(feb1.until(Pair(Unit.Month, mar1)).unwrap(), 1.month())
        spanEq(jan1.until(mar1).unwrap(), 60.days())
        spanEq(jan1.until(Pair(Unit.Month, mar1)).unwrap(), 2.months())
    }

    @kotlin.test.Test
    public fun datetimeSize() {
        run {
            check(36 == sizeOf<DateTime>(typeLayoutT = UnresolvedTypeLayout<DateTime>()))
        }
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
    public fun civilDatetimeDeserializeYaml() {
        val expected = datetime(2024, 10, 31, 16, 33, 53, 123456789)
        val deserialized: DateTime = fromStr("2024-10-31 16:33:53.123456789").unwrap()
        check(deserialized == expected)
        val deserialized1: DateTime = fromSlice(("2024-10-31 16:33:53.123456789").encodeToByteArray().map { it.toUByte() }).unwrap()
        check(deserialized1 == expected)
        val cursor = Cursor.new("2024-10-31 16:33:53.123456789".encodeToByteArray())
        val deserialized2: DateTime = fromReader(cursor).unwrap()
        check(deserialized2 == expected)
    }
}
