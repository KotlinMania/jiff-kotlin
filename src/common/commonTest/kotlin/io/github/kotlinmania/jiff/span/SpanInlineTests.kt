// port-lint: tests span.rs
package io.github.kotlinmania.jiff.span

import io.github.kotlinmania.humantime.formatDuration
import io.github.kotlinmania.humantime.parseDuration
import io.github.kotlinmania.insta.runtime.assertSnapshot
import io.github.kotlinmania.jiff.civil.date
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.duration.Duration
import io.github.kotlinmania.jiff.fmt.friendly.printer.Designator
import io.github.kotlinmania.jiff.fmt.friendly.printer.SpanPrinter
import io.github.kotlinmania.jiff.tz.db.db
import io.github.kotlinmania.jiff.util.libm.round
import io.github.kotlinmania.jiff.util.rangeint.Ri64
import io.github.kotlinmania.jiff.util.round.mode.RoundMode
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.quickcheck.Gen
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.core.io.cursor.Cursor
import io.github.kotlinmania.rustlang.core.mem.UnresolvedTypeLayout
import io.github.kotlinmania.rustlang.core.mem.alignOf
import io.github.kotlinmania.rustlang.core.mem.sizeOf
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.serdeyaml.fromReader
import io.github.kotlinmania.serdeyaml.fromSlice

// A macro helper, only used in tests, for comparing spans for equality.

public typealias Nanos = Ri64

public fun arbitrarySpan(g: Gen): Span {
    // In order to sample from the full space of possible spans, we need
    // to provide a relative datetime. But if we do that, then it's
    // possible the span plus the datetime overflows. So we pick one
    // datetime and shrink the size of the span we can produce.
    val nanos = Ri64.arbitrary(g).get()
    val relative = SpanRelativeTo.from(DateTime.constant(0, 1, 1, 0, 0, 0, 0))
    val round = SpanRound.new().largest(Unit.arbitrary(g)).relative(relative)
    return Span.new().nanoseconds(nanos).round(round).unwrap()
}

public fun Span.shrink(): Iterator<Span> =
    Triple(listOf(this.getYearsRanged(), this.getMonthsRanged(), this.getWeeksRanged(), this.getDaysRanged()), listOf(this.getHoursRanged(), this.getMinutesRanged(), this.getSecondsRanged(), this.getMillisecondsRanged()), Pair(this.getMicrosecondsRanged(), this.getNanosecondsRanged())).shrink().mapNotNull({ (tuple0, tuple1, tuple2) ->
        val (years, months, weeks, days) = tuple0
        val (hours, minutes, seconds, milliseconds) = tuple1
        val (microseconds, nanoseconds) = tuple2
        val span = Span.new().yearsRanged(years).monthsRanged(months).weeksRanged(weeks).daysRanged(days).hoursRanged(hours).minutesRanged(minutes).secondsRanged(seconds).millisecondsRanged(milliseconds).microsecondsRanged(microseconds).nanosecondsRanged(nanoseconds)
        span
    })

public fun arbitraryUnit(g: Gen) {
    Unit.fromUsize(Int.arbitrary(g) % 10)!!
}

public fun Unit.shrink(): Iterator<Unit> = (this.toInt()).shrink().map({ n -> Unit.fromUsize(n % 10)!! })

public class SpanInlineTests {
    @kotlin.test.Test
    public fun testTotal() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val span = 130.hours().minutes(20)
        val total = span.total(Unit.Second).unwrap()
        check(total == 469200.0)
        val span1 = 123456789.seconds()
        val total1 = span1.total(SpanTotal.from(Unit.Day).daysAre24Hours()).unwrap()
        check(total1 == 1428.8980208333332)
        val span2 = 2756.hours()
        val dt = date(2020, 1, 1).at(0, 0, 0, 0)
        val zdt = dt.inTz("Europe/Rome").unwrap()
        val total2 = span2.total(Pair(Unit.Month, zdt)).unwrap()
        check(total2 == 3.7958333333333334)
        val total3 = span2.total(Pair(Unit.Month, dt)).unwrap()
        check(total3 == 3.7944444444444443)
    }

    @kotlin.test.Test
    public fun testCompare() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val span1 = 79.hours().minutes(10)
        val span2 = 79.hours().seconds(630)
        val span3 = 78.hours().minutes(50)
        val array = mutableListOf(span1, span2, span3)
        array.sortWith(Comparator { sp1, sp2 -> (sp1.compare(sp2).unwrap()).toInt() })
        check(array == listOf(span3, span1, span2).map({ SpanFieldwise(it) }))
        val day24 = SpanRelativeTo.daysAre24Hours()
        val span11 = 79.hours().minutes(10)
        val span21 = 3.days().hours(7).seconds(630)
        val span31 = 3.days().hours(6).minutes(50)
        val array1 = mutableListOf(span11, span21, span31)
        array1.sortWith(Comparator { sp1, sp2 -> (sp1.compare(Pair(sp2, day24)).unwrap()).toInt() })
        check(array1 == listOf(span31, span11, span21).map({ SpanFieldwise(it) }))
        val dt = date(2020, 11, 1).at(0, 0, 0, 0)
        val zdt = dt.inTz("America/Los_Angeles").unwrap()
        array1.sortWith(Comparator { sp1, sp2 -> (sp1.compare(Pair(sp2, zdt)).unwrap()).toInt() })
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
        val span3 = 1.month().days(15)
        val relative1 = date(2000, 2, 1).at(0, 0, 0, 0)
        val sum3 = span3.checkedAdd(Pair(span3, relative1))!!
        run {
            check(sum3.fieldwise() == 3.months().fieldwise())
        }
        val relative2 = date(2000, 3, 1).at(0, 0, 0, 0)
        val sum4 = span3.checkedAdd(Pair(span3, relative2))!!
        run {
            check(sum4.fieldwise() == 2.months().days(30).fieldwise())
        }
    }

    @kotlin.test.Test
    public fun testRoundDayTime() {
        val span = 29.seconds()
        val rounded = span.round(Unit.Minute).unwrap()
        run {
            check(rounded.fieldwise() == 0.minute().fieldwise())
        }
        val span1 = 30.seconds()
        val rounded1 = span1.round(Unit.Minute).unwrap()
        run {
            check(rounded1.fieldwise() == 1.minute().fieldwise())
        }
        val span2 = 8.seconds()
        val rounded2 = span2.round(SpanRound.new().smallest(Unit.Nanosecond).largest(Unit.Microsecond)).unwrap()
        run {
            check(rounded2.fieldwise() == 8000000.microseconds().fieldwise())
        }
        val span3 = 130.minutes()
        val rounded3 = span3.round(SpanRound.new().largest(Unit.Day).daysAre24Hours()).unwrap()
        run {
            check(rounded3.fieldwise() == 2.hours().minutes(10).fieldwise())
        }
        val span4 = 10.minutes().seconds(52)
        val rounded4 = span4.round(Unit.Minute).unwrap()
        run {
            check(rounded4.fieldwise() == 11.minutes().fieldwise())
        }
        val span5 = 10.minutes().seconds(52)
        val rounded5 = span5.round(SpanRound.new().smallest(Unit.Minute).mode(RoundMode.Trunc)).unwrap()
        run {
            check(rounded5.fieldwise() == 10.minutes().fieldwise())
        }
        val span6 = 2.hours().minutes(34).seconds(18)
        val rounded6 = span6.round(SpanRound.new().largest(Unit.Second)).unwrap()
        run {
            check(rounded6.fieldwise() == 9258.seconds().fieldwise())
        }
        val span7 = 6.minutes()
        val rounded7 = span7.round(SpanRound.new().smallest(Unit.Minute).increment(5L).mode(RoundMode.Ceil)).unwrap()
        run {
            check(rounded7.fieldwise() == 10.minutes().fieldwise())
        }
    }

    @kotlin.test.Test
    public fun testRoundRelativeZonedCalendar() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val span = 2756.hours()
        val relative = date(2020, 1, 1).at(0, 0, 0, 0).inTz("America/New_York").unwrap()
        val options = SpanRound.new().largest(Unit.Year).smallest(Unit.Day).relative(relative)
        val rounded = span.round(options).unwrap()
        run {
            check(rounded.fieldwise() == 3.months().days(24).fieldwise())
        }
        val span1 = 24.hours().nanoseconds(5)
        val relative1 = date(2000, 10, 29).at(0, 0, 0, 0).inTz("America/Vancouver").unwrap()
        val options1 = SpanRound.new().largest(Unit.Day).smallest(Unit.Minute).relative(relative1).mode(RoundMode.Expand).increment(30L)
        val rounded1 = span1.round(options1).unwrap()
        run {
            check(rounded1.fieldwise() == 24.hours().minutes(30).fieldwise())
        }
        // Ref: https://github.com/tc39/proposal-temporal/issues/2816#issuecomment-2115608460
        val span2 = -1.month().hours(24)
        val relative2: io.github.kotlinmania.jiff.zoned.Zoned = date(2024, 4, 11).at(2, 0, 0, 0).inTz("America/New_York").unwrap()
        val options2 = SpanRound.new().smallest(Unit.Millisecond).relative(relative2)
        val rounded2 = span2.round(options2).unwrap()
        run {
            check(rounded2.fieldwise() == -1.month().days(1).hours(1).fieldwise())
        }
        val dt = relative2.checkedAdd(span2)!!
        val diff = relative2.until(Pair(Unit.Month, dt)).unwrap()
        run {
            check(diff.fieldwise() == -1.month().days(1).hours(1).fieldwise())
        }
        // Like the above, but don't use a datetime near a DST transition. In
        // this case, a day is a normal 24 hours. (Unlike above, where the
        // duration includes a 23 hour day, and so an additional hour has to be
        // added to the span to account for that.)
        val span3 = -1.month().hours(24)
        val relative3 = date(2024, 6, 11).at(2, 0, 0, 0).inTz("America/New_York").unwrap()
        val options3 = SpanRound.new().smallest(Unit.Millisecond).relative(relative3)
        val rounded3 = span3.round(options3).unwrap()
        run {
            check(rounded3.fieldwise() == -1.month().days(1).fieldwise())
        }
    }

    @kotlin.test.Test
    public fun testRoundRelativeZonedTime() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val span = 2756.hours()
        val relative = date(2020, 1, 1).at(0, 0, 0, 0).inTz("America/New_York").unwrap()
        val options = SpanRound.new().largest(Unit.Year).relative(relative)
        val rounded = span.round(options).unwrap()
        run {
            check(rounded.fieldwise() == 3.months().days(23).hours(21).fieldwise())
        }
        val span1 = 2756.hours()
        val relative1 = date(2020, 9, 1).at(0, 0, 0, 0).inTz("America/New_York").unwrap()
        val options1 = SpanRound.new().largest(Unit.Year).relative(relative1)
        val rounded1 = span1.round(options1).unwrap()
        run {
            check(rounded1.fieldwise() == 3.months().days(23).hours(19).fieldwise())
        }
        val span2 = 3.hours()
        val relative2 = date(2020, 3, 8).at(0, 0, 0, 0).inTz("America/New_York").unwrap()
        val options2 = SpanRound.new().largest(Unit.Year).relative(relative2)
        val rounded2 = span2.round(options2).unwrap()
        run {
            check(rounded2.fieldwise() == 3.hours().fieldwise())
        }
    }

    @kotlin.test.Test
    public fun testRoundRelativeDayTime() {
        val span = 2756.hours()
        val options = SpanRound.new().largest(Unit.Year).relative(date(2020, 1, 1))
        val rounded = span.round(options).unwrap()
        run {
            check(rounded.fieldwise() == 3.months().days(23).hours(20).fieldwise())
        }
        val span1 = 2756.hours()
        val options1 = SpanRound.new().largest(Unit.Year).relative(date(2020, 9, 1))
        val rounded1 = span1.round(options1).unwrap()
        run {
            check(rounded1.fieldwise() == 3.months().days(23).hours(20).fieldwise())
        }
        val span2 = 190.days()
        val options2 = SpanRound.new().largest(Unit.Year).relative(date(2020, 1, 1))
        val rounded2 = span2.round(options2).unwrap()
        run {
            check(rounded2.fieldwise() == 6.months().days(8).fieldwise())
        }
        val span3 = 30.days().hours(23).minutes(59).seconds(59).milliseconds(999).microseconds(999).nanoseconds(999)
        val options3 = SpanRound.new().smallest(Unit.Microsecond).largest(Unit.Year).relative(date(2024, 5, 1))
        val rounded3 = span3.round(options3).unwrap()
        run {
            check(rounded3.fieldwise() == 1.month().fieldwise())
        }
        val span4 = 364.days().hours(23).minutes(59).seconds(59).milliseconds(999).microseconds(999).nanoseconds(999)
        val options4 = SpanRound.new().smallest(Unit.Microsecond).largest(Unit.Year).relative(date(2023, 1, 1))
        val rounded4 = span4.round(options4).unwrap()
        run {
            check(rounded4.fieldwise() == 1.year().fieldwise())
        }
        val span5 = 365.days().hours(23).minutes(59).seconds(59).milliseconds(999).microseconds(999).nanoseconds(999)
        val options5 = SpanRound.new().smallest(Unit.Microsecond).largest(Unit.Year).relative(date(2023, 1, 1))
        val rounded5 = span5.round(options5).unwrap()
        run {
            check(rounded5.fieldwise() == 1.year().days(1).fieldwise())
        }
        val span6 = 365.days().hours(23).minutes(59).seconds(59).milliseconds(999).microseconds(999).nanoseconds(999)
        val options6 = SpanRound.new().smallest(Unit.Microsecond).largest(Unit.Year).relative(date(2024, 1, 1))
        val rounded6 = span6.round(options6).unwrap()
        run {
            check(rounded6.fieldwise() == 1.year().fieldwise())
        }
        val span7 = 3.hours()
        val options7 = SpanRound.new().largest(Unit.Year).relative(date(2020, 3, 8))
        val rounded7 = span7.round(options7).unwrap()
        run {
            check(rounded7.fieldwise() == 3.hours().fieldwise())
        }
    }

    @kotlin.test.Test
    public fun spanSign() {
        check(Span.new().getSignRanged() == 0)
        check(Span.new().days(1).getSignRanged() == 1)
        check(Span.new().days(-1).getSignRanged() == -1)
        check(Span.new().days(1).days(0).getSignRanged() == 0)
        check(Span.new().days(-1).days(0).getSignRanged() == 0)
        check(Span.new().years(1).days(1).days(0).getSignRanged() == 1)
        check(Span.new().years(-1).days(-1).days(0).getSignRanged() == -1)
    }

    @kotlin.test.Test
    public fun spanSize() {
        run {
            run {
                check(alignOf<Span>(typeLayoutT = UnresolvedTypeLayout<Span>()) == 8)
                check(sizeOf<Span>(typeLayoutT = UnresolvedTypeLayout<Span>()) == 184)
            }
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
    public fun spanDeserializeYaml() {
        val expected = Span.new().years(1).months(2).weeks(3).days(4).hours(5).minutes(6).seconds(7)
        val deserialized: Span = io.github.kotlinmania.serdeyaml.fromStr("P1y2m3w4dT5h6m7s").unwrap()
        run {
            check(deserialized.fieldwise() == expected.fieldwise())
        }
        val deserialized1: Span = fromSlice("P1y2m3w4dT5h6m7s".encodeToByteArray().map { it.toUByte() }).unwrap()
        run {
            check(deserialized1.fieldwise() == expected.fieldwise())
        }
        val cursor = Cursor.new("P1y2m3w4dT5h6m7s".encodeToByteArray())
        val deserialized2: Span = fromReader(cursor).unwrap()
        run {
            check(deserialized2.fieldwise() == expected.fieldwise())
        }
    }

    @kotlin.test.Test
    public fun display() {
        val span = Span.new().years(1).months(2).weeks(3).days(4).hours(5).minutes(6).seconds(7).milliseconds(8).microseconds(9).nanoseconds(10)
        assertSnapshot(span, "P1Y2M3W4DT5H6M7.00800901S")
        assertSnapshot(RustAllocString.from("$span"), "1y 2mo 3w 4d 5h 6m 7s 8ms 9µs 10ns")
    }

    /**
     * This test ensures that we can parse `humantime` formatted durations.
     */
    @kotlin.test.Test
    public fun humantimeCompatibilityParse() {
        val dur = io.github.kotlinmania.rustlang.core.time.Duration.new(60uL * 60uL * 24uL * 411uL, 123456789u)
        val formatted = formatDuration(dur).toString()
        check(formatted == "1year 1month 15days 7h 26m 24s 123ms 456us 789ns")
        val expected = 1.year().months(1).days(15).hours(7).minutes(26).seconds(24).milliseconds(123).microseconds(456).nanoseconds(789)
        run {
            check(formatted.parse<Span>().unwrap().fieldwise() == expected.fieldwise())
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
        val expected = io.github.kotlinmania.rustlang.core.time.Duration.new(60uL * 60uL * 24uL * 411uL, 123456789u)
        check(dur == expected)
    }

    @kotlin.test.Test
    public fun fromStr() {
        val p =
            { s: String ->
                s.parse()
            }
        assertSnapshot(p("1 day").unwrap(), "P1D")
        assertSnapshot(p("+1 day").unwrap(), "P1D")
        assertSnapshot(p("-1 day").unwrap(), "-P1D")
        assertSnapshot(p("P1d").unwrap(), "P1D")
        assertSnapshot(p("+P1d").unwrap(), "P1D")
        assertSnapshot(p("-P1d").unwrap(), "-P1D")
        assertSnapshot(p("").unwrapErr(), "an empty string is not a valid `Span`, expected either a ISO 8601 or Jiff's 'friendly' format")
        assertSnapshot(p("+").unwrapErr(), "found nothing after sign `+`, which is not a valid `Span`, expected either a ISO 8601 or Jiff's 'friendly' format")
        assertSnapshot(p("-").unwrapErr(), "found nothing after sign `-`, which is not a valid `Span`, expected either a ISO 8601 or Jiff's 'friendly' format")
    }

    @kotlin.test.Test
    public fun serdeDeserialize() {
        val p =
            { s: String ->
                io.github.kotlinmania.serdejson.de.fromStr((RustAllocString.from("\"$s\"")).asStr())
            }
        assertSnapshot(p("1 day").unwrap(), "P1D")
        assertSnapshot(p("+1 day").unwrap(), "P1D")
        assertSnapshot(p("-1 day").unwrap(), "-P1D")
        assertSnapshot(p("P1d").unwrap(), "P1D")
        assertSnapshot(p("+P1d").unwrap(), "P1D")
        assertSnapshot(p("-P1d").unwrap(), "-P1D")
        assertSnapshot(p("").unwrapErr(), "an empty string is not a valid `Span`, expected either a ISO 8601 or Jiff's 'friendly' format at line 1 column 2")
        assertSnapshot(p("+").unwrapErr(), "found nothing after sign `+`, which is not a valid `Span`, expected either a ISO 8601 or Jiff's 'friendly' format at line 1 column 3")
        assertSnapshot(p("-").unwrapErr(), "found nothing after sign `-`, which is not a valid `Span`, expected either a ISO 8601 or Jiff's 'friendly' format at line 1 column 3")
    }
}
