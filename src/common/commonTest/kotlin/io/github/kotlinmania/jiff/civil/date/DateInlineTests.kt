// port-lint: tests civil/date.rs
package io.github.kotlinmania.jiff.civil.date

import io.github.kotlinmania.jiff.civil.date
import io.github.kotlinmania.jiff.civil.time.Time
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.span.SpanRound
import io.github.kotlinmania.jiff.span.ToSpan
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.span.spanEq
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.rangeint.RInto
import io.github.kotlinmania.jiff.util.rangeint.Ri16
import io.github.kotlinmania.jiff.util.rangeint.Ri32
import io.github.kotlinmania.jiff.util.rangeint.Ri8
import io.github.kotlinmania.jiff.util.round.mode.RoundMode
import io.github.kotlinmania.jiff.util.t.Day
import io.github.kotlinmania.jiff.util.t.Month
import io.github.kotlinmania.jiff.util.t.SpanMonths
import io.github.kotlinmania.jiff.util.t.UnixSeconds
import io.github.kotlinmania.jiff.util.t.Year
import io.github.kotlinmania.quickcheck.Gen
import io.github.kotlinmania.rustlang.core.io.cursor.Cursor
import io.github.kotlinmania.rustlang.core.mem.UnresolvedTypeLayout
import io.github.kotlinmania.rustlang.core.mem.sizeOf
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.num.checkedSub
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.serdeyaml.fromReader
import io.github.kotlinmania.serdeyaml.fromSlice
import io.github.kotlinmania.serdeyaml.fromStr

public fun arbitraryDate(g: Gen): Date {
    val year = Ri16.arbitrary(g)
    val month = Ri8.arbitrary(g)
    val day = Ri8.arbitrary(g)
    return Date.constrainRanged(year, month, day)
}

public fun Date.shrink(): Iterator<Date> =
    Triple(this.yearRanged(), this.monthRanged(), this.dayRanged()).shrink().map({ (year, month, day) ->
        Date.constrainRanged(year, month, day)
    })

public class DateInlineTests {
    @kotlin.test.Test
    public fun tFromUnix() {
        fun dateFromTimestamp(timestamp: Timestamp): Date = timestamp.toZoned(TimeZone.UTC).datetime().date()
        check(date(1970, 1, 1) == dateFromTimestamp(Timestamp.new(0L, 0).unwrap()))
        check(date(1969, 12, 31) == dateFromTimestamp(Timestamp.new(-1L, 0).unwrap()))
        check(date(1969, 12, 31) == dateFromTimestamp(Timestamp.new(-86400L, 0).unwrap()))
        check(date(1969, 12, 30) == dateFromTimestamp(Timestamp.new(-86401L, 0).unwrap()))
        check(date((-9999).toShort(), 1, 2) == dateFromTimestamp(Timestamp.new(UnixSeconds.MIN_REPR, 0).unwrap()))
        check(date(9999, 12, 30) == dateFromTimestamp(Timestamp.new(UnixSeconds.MAX_REPR, 0).unwrap()))
    }

    @kotlin.test.Test
    public fun allDaysToDateRoundtrip() {
        for (rd in -100000..100000) {
            val rd1 = Ri32.new(rd)!!
            val date = Date.fromUnixEpochDay(rd1)
            val got = date.toUnixEpochDay()
            check(rd1 == got)
        }
    }

    @kotlin.test.Test
    public fun allDateToDaysRoundtrip() {
        val yearRange = 2000..2500
        // let yearRange = -9999..=9999;
        for (year in yearRange) {
            val year1 = Ri16.new(year)!!
            for (month in Ri8.MIN_REPR..Ri8.MAX_REPR) {
                val month1 = Ri8.new(month)!!
                for (day in 1..daysInMonth(year1, month1).get()) {
                    val date = date(year1.get(), month1.get(), day)
                    val rd = date.toUnixEpochDay()
                    val got = Date.fromUnixEpochDay(rd)
                    check(date == got)
                }
            }
        }
    }

    @kotlin.test.Test
    public fun allDateToIsoWeekDateRoundtrip() {
        val yearRange = 2000..2500
        for (year in yearRange) {
            val year1 = Ri16.new(year)!!
            for (month in listOf(1, 2, 4)) {
                val month1 = Ri8.new(month)!!
                for (day in 20..daysInMonth(year1, month1).get()) {
                    val date = date(year1.get(), month1.get(), day)
                    val wd = date.isoWeekDate()
                    val got = wd.date()
                    check(date == got)
                }
            }
        }
    }

    @kotlin.test.Test
    public fun addConstrained() {
        val d1 = date(2023, 3, 31)
        val d2 = d1.checkedAdd(1.months().days(1))!!
        check(d2 == date(2023, 5, 1))
    }

    @kotlin.test.Test
    public fun sinceYears() {
        val d1 = date(2023, 4, 15)
        val d2 = date(2019, 2, 22)
        val span = d1.since(Pair(Unit.Year, d2)).unwrap()
        spanEq(span, 4.years().months(1).days(21))
        val span1 = d2.since(Pair(Unit.Year, d1)).unwrap()
        spanEq(span1, -4.years().months(1).days(24))
        val d11 = date(2023, 2, 22)
        val d21 = date(2019, 4, 15)
        val span2 = d11.since(Pair(Unit.Year, d21)).unwrap()
        spanEq(span2, 3.years().months(10).days(7))
        val span3 = d21.since(Pair(Unit.Year, d11)).unwrap()
        spanEq(span3, -3.years().months(10).days(7))
        val d12 = date(9999, 12, 31)
        val d22 = date((-9999).toShort(), 1, 1)
        val span4 = d12.since(Pair(Unit.Year, d22)).unwrap()
        spanEq(span4, 19998.years().months(11).days(30))
        val span5 = d22.since(Pair(Unit.Year, d12)).unwrap()
        spanEq(span5, -19998.years().months(11).days(30))
    }

    @kotlin.test.Test
    public fun sinceMonths() {
        val d1 = date(2024, 7, 24)
        val d2 = date(2024, 2, 22)
        val span = d1.since(Pair(Unit.Month, d2)).unwrap()
        spanEq(span, 5.months().days(2))
        val span1 = d2.since(Pair(Unit.Month, d1)).unwrap()
        spanEq(span1, -5.months().days(2))
        check(d2 == d1.checkedSub(5.months().days(2))!!)
        check(d1 == d2.checkedSub(-5.months().days(2))!!)
        val d11 = date(2024, 7, 15)
        val d21 = date(2024, 2, 22)
        val span2 = d11.since(Pair(Unit.Month, d21)).unwrap()
        spanEq(span2, 4.months().days(22))
        val span3 = d21.since(Pair(Unit.Month, d11)).unwrap()
        spanEq(span3, -4.months().days(23))
        check(d21 == d11.checkedSub(4.months().days(22))!!)
        check(d11 == d21.checkedSub(-4.months().days(23))!!)
        val d12 = date(2023, 4, 15)
        val d22 = date(2023, 2, 22)
        val span4 = d12.since(Pair(Unit.Month, d22)).unwrap()
        spanEq(span4, 1.month().days(21))
        val span5 = d22.since(Pair(Unit.Month, d12)).unwrap()
        spanEq(span5, -1.month().days(24))
        check(d22 == d12.checkedSub(1.month().days(21))!!)
        check(d12 == d22.checkedSub(-1.month().days(24))!!)
        val d13 = date(2023, 4, 15)
        val d23 = date(2019, 2, 22)
        val span6 = d13.since(Pair(Unit.Month, d23)).unwrap()
        spanEq(span6, 49.months().days(21))
        val span7 = d23.since(Pair(Unit.Month, d13)).unwrap()
        spanEq(span7, -49.months().days(24))
    }

    @kotlin.test.Test
    public fun sinceWeeks() {
        val d1 = date(2024, 7, 15)
        val d2 = date(2024, 6, 22)
        val span = d1.since(Pair(Unit.Week, d2)).unwrap()
        spanEq(span, 3.weeks().days(2))
        val span1 = d2.since(Pair(Unit.Week, d1)).unwrap()
        spanEq(span1, -3.weeks().days(2))
    }

    @kotlin.test.Test
    public fun sinceDays() {
        val d1 = date(2024, 7, 15)
        val d2 = date(2024, 2, 22)
        val span = d1.since(Pair(Unit.Day, d2)).unwrap()
        spanEq(span, 144.days())
        val span1 = d2.since(Pair(Unit.Day, d1)).unwrap()
        spanEq(span1, -144.days())
    }

    @kotlin.test.Test
    public fun untilMonthLengths() {
        val jan1 = date(2020, 1, 1)
        val feb1 = date(2020, 2, 1)
        val mar1 = date(2020, 3, 1)
        spanEq(jan1.until(feb1).unwrap(), 31.days())
        spanEq(jan1.until(Pair(Unit.Month, feb1)).unwrap(), 1.month())
        spanEq(feb1.until(mar1).unwrap(), 29.days())
        spanEq(feb1.until(Pair(Unit.Month, mar1)).unwrap(), 1.month())
        spanEq(jan1.until(mar1).unwrap(), 60.days())
        spanEq(jan1.until(Pair(Unit.Month, mar1)).unwrap(), 2.months())
    }

    // Ref: https://github.com/tc39/proposal-temporal/issues/2845#issuecomment-2121057896
    @kotlin.test.Test
    public fun sinceUntilNotCommutative() {
        // Temporal.PlainDate.from("2020-04-30").since("2020-02-29", (largestUnit: "months"))
        // // => P2M
        // Temporal.PlainDate.from("2020-02-29").until("2020-04-30", (largestUnit: "months"))
        // // => P2M1D
        val d1 = date(2020, 4, 30)
        val d2 = date(2020, 2, 29)
        val since = d1.since(Pair(Unit.Month, d2)).unwrap()
        spanEq(since, 2.months())
        val until = d2.until(Pair(Unit.Month, d1)).unwrap()
        spanEq(until, 2.months().days(1))
    }

    // Ref: https://github.com/tc39/proposal-temporal/issues/2893
    @kotlin.test.Test
    public fun untilWeeksRound() {
        val earlier = date(2019, 1, 8)
        val later = date(2021, 9, 7)
        val span = earlier.until(Pair(Unit.Week, later)).unwrap()
        spanEq(span, 139.weeks())
        val options = SpanRound.new().smallest(Unit.Week).mode(RoundMode.HalfExpand).relative(earlier.toDatetime(Time.midnight()))
        val rounded = span.round(options).unwrap()
        spanEq(rounded, 139.weeks())
    }

    // This test checks current behavior, but I think it's wrong. I think the
    // results below should be 11 months and 1 month.
    //
    // Ref: https://github.com/tc39/proposal-temporal/issues/2919
    @kotlin.test.Test
    public fun untilMonthsNoBalance() {
        val sp = date(2023, 5, 31).until(Pair(Unit.Month, date(2024, 4, 30))).unwrap()
        spanEq(sp, 10.months().days(30))
        val sp1 = date(2023, 5, 31).until(Pair(Unit.Month, date(2023, 6, 30))).unwrap()
        spanEq(sp1, 30.days())
    }

    @kotlin.test.Test
    public fun testMonthAdd() {
        val add =
            closure@{ year: Short, month: Byte, delta: Byte ->
                val year1 = Ri16.new(year)!!
                val month1 = Ri8.new(month)!!
                val delta1 = Ri8.new(delta)!!
                val (year2, month2) = when (val tryResult = monthAddOne(year1, month1, delta1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return@closure Result.Err<Pair<Short, Byte>, Error>(tryResult.errValue()) }
                Result.Ok<Pair<Short, Byte>, Error>(Pair(year2.get(), month2.get()))
            }
        check(add(2024, 1, 1).unwrap() == Pair(2024, 2))
        check(add(2024, 1, -1).unwrap() == Pair(2023, 12))
        check(add(2024, 12, 1).unwrap() == Pair(2025, 1))
        check(add(9999, 12, -1).unwrap() == Pair(9999, 11))
        check(add(-9999, 1, 1).unwrap() == Pair(-9999, 2))
        check(add(9999, 12, 1).isErr())
        check(add(-9999, 1, -1).isErr())
    }

    @kotlin.test.Test
    public fun testMonthAddOverflowing() {
        val monthAdd =
            { month: RInto<Month>, span: RInto<SpanMonths> ->
                val month1 = Month.new(month)!!
                val span1 = SpanMonths.new(span)!!
                val (month2, years) = monthAddOverflowing(month1, span1)
                Pair(month2.get(), years.get())
            }
        check(Pair(1, 0) == monthAdd(1, 0))
        check(Pair(12, 0) == monthAdd(1, 11))
        check(Pair(1, 1) == monthAdd(1, 12))
        check(Pair(2, 1) == monthAdd(1, 13))
        check(Pair(9, 1) == monthAdd(1, 20))
        check(Pair(12, 19998) == monthAdd(12, SpanMonths.MAX_REPR))
        check(Pair(12, -1) == monthAdd(1, -1))
        check(Pair(11, -1) == monthAdd(1, -2))
        check(Pair(1, -1) == monthAdd(1, -12))
        check(Pair(12, -2) == monthAdd(1, -13))
    }

    @kotlin.test.Test
    public fun dateSize() {
        run {
            check(12 == sizeOf<Date>(typeLayoutT = UnresolvedTypeLayout<Date>()))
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
    public fun civilDateDeserializeYaml() {
        val expected = date(2024, 10, 31)
        val deserialized: Date = fromStr("2024-10-31").unwrap()
        check(deserialized == expected)
        val deserialized1: Date = fromSlice(("2024-10-31").encodeToByteArray().map { it.toUByte() }).unwrap()
        check(deserialized1 == expected)
        val cursor = Cursor.new("2024-10-31".encodeToByteArray())
        val deserialized2: Date = fromReader(cursor).unwrap()
        check(deserialized2 == expected)
    }
}
