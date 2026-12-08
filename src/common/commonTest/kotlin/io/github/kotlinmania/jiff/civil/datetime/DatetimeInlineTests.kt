// port-lint: tests civil/datetime.rs
package io.github.kotlinmania.jiff.civil.datetime

import io.github.kotlinmania.jiff.civil.date
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.spanEq

// Omitted quickcheck/rand property test items pending quickcheck-kotlin / rand-kotlin port (Hermes Kanban card 19971811).

// Omitted quickcheck/rand property test items pending quickcheck-kotlin / rand-kotlin port (Hermes Kanban card 19971811).

public class DatetimeInlineTests {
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
}
