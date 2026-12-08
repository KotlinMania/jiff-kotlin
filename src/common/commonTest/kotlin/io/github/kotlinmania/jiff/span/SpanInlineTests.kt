// port-lint: tests span.rs
package io.github.kotlinmania.jiff.span

import io.github.kotlinmania.jiff.civil.date
import io.github.kotlinmania.jiff.civil.time.Time
import io.github.kotlinmania.jiff.duration.Duration
import io.github.kotlinmania.jiff.fmt.friendly.printer.Designator
import io.github.kotlinmania.jiff.fmt.friendly.printer.SpanPrinter
import io.github.kotlinmania.jiff.tz.db
import io.github.kotlinmania.jiff.util.rangeint.Ri64
import io.github.kotlinmania.rustlang.core.num.checkedAdd

// A macro helper, only used in tests, for comparing spans for equality.

public typealias Nanos = Ri64

// Omitted quickcheck/rand property test items pending quickcheck-kotlin / rand-kotlin port (Hermes Kanban card 19971811).

// Omitted quickcheck/rand property test items pending quickcheck-kotlin / rand-kotlin port (Hermes Kanban card 19971811).

public class SpanInlineTests {
    @kotlin.test.Test
    public fun testCompare() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val span1 = 79.hours().minutes(10)
        val span2 = 79.hours().seconds(630)
        val span3 = 78.hours().minutes(50)
        val array = mutableListOf(span1, span2, span3)
        array.sortBy({ sp1, sp2 -> sp1.compare(sp2).unwrap() })
        check(array == listOf(span3, span1, span2).map({ SpanFieldwise(it) }))
        val day24 = SpanRelativeTo.daysAre24Hours()
        val span11 = 79.hours().minutes(10)
        val span21 = 3.days().hours(7).seconds(630)
        val span31 = 3.days().hours(6).minutes(50)
        val array1 = mutableListOf(span11, span21, span31)
        array1.sortBy({ sp1, sp2 -> sp1.compare(Pair(sp2, day24)).unwrap() })
        check(array1 == listOf(span31, span11, span21).map({ SpanFieldwise(it) }))
        val dt = date(2020, 11, 1).at(0, 0, 0, 0)
        val zdt = dt.inTz("America/Los_Angeles").unwrap()
        array1.sortBy({ sp1, sp2 -> sp1.compare(Pair(sp2, zdt)).unwrap() })
        check(array1 == listOf(span11, span31, span21).map({ SpanFieldwise(it) }))
    }

    @kotlin.test.Test
    public fun testCheckedAdd() {
        val span1 = 1.hour()
        val span2 = 30.minutes()
        val sum = span1.checkedAdd(span2)!!
        run {
            check(sum.fieldwise() == 1.hour().minutes(30).fieldwise())
        }
        val span11 = 1.hour().minutes(30)
        val span21 = 2.hours().minutes(45)
        val sum1 = span11.checkedAdd(span21)!!
        run {
            check(sum1.fieldwise() == 4.hours().minutes(15).fieldwise())
        }
        val span = 50.years().months(50).days(50).hours(50).minutes(50).seconds(50).milliseconds(500).microseconds(500).nanoseconds(500)
        val relative = date(1900, 1, 1).at(0, 0, 0, 0)
        val sum2 = span.checkedAdd(Pair(span, relative))!!
        val expected = 108.years().months(7).days(12).hours(5).minutes(41).seconds(41).milliseconds(1).microseconds(1).nanoseconds(0)
        run {
            check(sum2.fieldwise() == expected.fieldwise())
        }
        val span1 = 1.month().days(15)
        val relative1 = date(2000, 2, 1).at(0, 0, 0, 0)
        val sum3 = span1.checkedAdd(Pair(span1, relative1))!!
        run {
            check(sum3.fieldwise() == 3.months().fieldwise())
        }
        val relative2 = date(2000, 3, 1).at(0, 0, 0, 0)
        val sum4 = span1.checkedAdd(Pair(span1, relative2))!!
        run {
            check(sum4.fieldwise() == 2.months().days(30).fieldwise())
        }
    }

    /**
     * This test ensures that we can print a `Span` that `humantime` can
     * parse.
     *
     * Note that this isn't the default since `humantime`s parser is
     * pretty limited. e.g., It doesn't support things like `nsecs`
     * despite supporting `secs`. And other reasons. See the docs on
     * `Designator.HumanTime` for why we sadly provide a custom variant for
     * it.
     */
    @kotlin.test.Test
    public fun humantimeCompatibilityPrint() {
        val PRINTER: SpanPrinter = SpanPrinter.new().designator(Designator.HumanTime)
        val span = 1.year().months(1).days(15).hours(7).minutes(26).seconds(24).milliseconds(123).microseconds(456).nanoseconds(789)
        val formatted = PRINTER.spanToString(span)
        check(formatted == "1y 1month 15d 7h 26m 24s 123ms 456us 789ns")
        val dur = parseDuration(formatted).unwrap()
        val expected = Time.Duration.new(60 * 60 * 24 * 411, 123456789)
        check(dur == expected)
    }
}
