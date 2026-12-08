// port-lint: tests fmt/strtime/format.rs
package io.github.kotlinmania.jiff.fmt.strtime.format

import io.github.kotlinmania.jiff.civil.date
import io.github.kotlinmania.jiff.civil.date.Date
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.civil.time
import io.github.kotlinmania.jiff.civil.time.Time
import io.github.kotlinmania.jiff.fmt.strtime.format
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.db
import io.github.kotlinmania.jiff.tz.offset
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.core.num.checkedAdd

public class FormatInlineTests {
    @kotlin.test.Test
    public fun okFormatAmericanDate() {
        val f = { fmt: String, date: Date -> format(fmt, date).unwrap() }
        assertSnapshot(f("%D", date(2024, 7, 9)), "07/09/24")
        assertSnapshot(f("%-D", date(2024, 7, 9)), "7/9/24")
        assertSnapshot(f("%3D", date(2024, 7, 9)), "007/009/024")
        assertSnapshot(f("%03D", date(2024, 7, 9)), "007/009/024")
    }

    @kotlin.test.Test
    public fun okFormatAmpm() {
        val f = { fmt: String, time: Time -> format(fmt, time).unwrap() }
        assertSnapshot(f("%H%P", time(9, 0, 0, 0)), "09am")
        assertSnapshot(f("%H%P", time(11, 0, 0, 0)), "11am")
        assertSnapshot(f("%H%P", time(23, 0, 0, 0)), "23pm")
        assertSnapshot(f("%H%P", time(0, 0, 0, 0)), "00am")
        assertSnapshot(f("%H%p", time(9, 0, 0, 0)), "09AM")
        assertSnapshot(f("%H%p", time(11, 0, 0, 0)), "11AM")
        assertSnapshot(f("%H%p", time(23, 0, 0, 0)), "23PM")
        assertSnapshot(f("%H%p", time(0, 0, 0, 0)), "00AM")
        assertSnapshot(f("%H%#p", time(9, 0, 0, 0)), "09am")
    }

    @kotlin.test.Test
    public fun okFormatClock() {
        val f = { fmt: String, time: Time -> format(fmt, time).unwrap() }
        assertSnapshot(f("%R", time(23, 59, 8, 0)), "23:59")
        assertSnapshot(f("%T", time(23, 59, 8, 0)), "23:59:08")
    }

    @kotlin.test.Test
    public fun okFormatDay() {
        val f = { fmt: String, date: Date -> format(fmt, date).unwrap() }
        assertSnapshot(f("%d", date(2024, 7, 9)), "09")
        assertSnapshot(f("%0d", date(2024, 7, 9)), "09")
        assertSnapshot(f("%-d", date(2024, 7, 9)), "9")
        assertSnapshot(f("%_d", date(2024, 7, 9)), " 9")
        assertSnapshot(f("%e", date(2024, 7, 9)), " 9")
        assertSnapshot(f("%0e", date(2024, 7, 9)), "09")
        assertSnapshot(f("%-e", date(2024, 7, 9)), "9")
        assertSnapshot(f("%_e", date(2024, 7, 9)), " 9")
    }

    @kotlin.test.Test
    public fun okFormatIsoDate() {
        val f = { fmt: String, date: Date -> format(fmt, date).unwrap() }
        assertSnapshot(f("%F", date(2024, 7, 9)), "2024-07-09")
        assertSnapshot(f("%-F", date(2024, 7, 9)), "2024-7-9")
        assertSnapshot(f("%3F", date(2024, 7, 9)), "2024-007-009")
        assertSnapshot(f("%03F", date(2024, 7, 9)), "2024-007-009")
    }

    @kotlin.test.Test
    public fun okFormatHour() {
        val f = { fmt: String, time: Time -> format(fmt, time).unwrap() }
        assertSnapshot(f("%H", time(9, 0, 0, 0)), "09")
        assertSnapshot(f("%H", time(11, 0, 0, 0)), "11")
        assertSnapshot(f("%H", time(23, 0, 0, 0)), "23")
        assertSnapshot(f("%H", time(0, 0, 0, 0)), "00")
        assertSnapshot(f("%I", time(9, 0, 0, 0)), "09")
        assertSnapshot(f("%I", time(11, 0, 0, 0)), "11")
        assertSnapshot(f("%I", time(23, 0, 0, 0)), "11")
        assertSnapshot(f("%I", time(0, 0, 0, 0)), "12")
        assertSnapshot(f("%k", time(9, 0, 0, 0)), " 9")
        assertSnapshot(f("%k", time(11, 0, 0, 0)), "11")
        assertSnapshot(f("%k", time(23, 0, 0, 0)), "23")
        assertSnapshot(f("%k", time(0, 0, 0, 0)), " 0")
        assertSnapshot(f("%l", time(9, 0, 0, 0)), " 9")
        assertSnapshot(f("%l", time(11, 0, 0, 0)), "11")
        assertSnapshot(f("%l", time(23, 0, 0, 0)), "11")
        assertSnapshot(f("%l", time(0, 0, 0, 0)), "12")
    }

    @kotlin.test.Test
    public fun okFormatMinute() {
        val f = { fmt: String, time: Time -> format(fmt, time).unwrap() }
        assertSnapshot(f("%M", time(0, 9, 0, 0)), "09")
        assertSnapshot(f("%M", time(0, 11, 0, 0)), "11")
        assertSnapshot(f("%M", time(0, 23, 0, 0)), "23")
        assertSnapshot(f("%M", time(0, 0, 0, 0)), "00")
    }

    @kotlin.test.Test
    public fun okFormatMonth() {
        val f = { fmt: String, date: Date -> format(fmt, date).unwrap() }
        assertSnapshot(f("%m", date(2024, 7, 14)), "07")
        assertSnapshot(f("%m", date(2024, 12, 14)), "12")
        assertSnapshot(f("%0m", date(2024, 7, 14)), "07")
        assertSnapshot(f("%0m", date(2024, 12, 14)), "12")
        assertSnapshot(f("%-m", date(2024, 7, 14)), "7")
        assertSnapshot(f("%-m", date(2024, 12, 14)), "12")
        assertSnapshot(f("%_m", date(2024, 7, 14)), " 7")
        assertSnapshot(f("%_m", date(2024, 12, 14)), "12")
    }

    @kotlin.test.Test
    public fun okFormatMonthName() {
        val f = { fmt: String, date: Date -> format(fmt, date).unwrap() }
        assertSnapshot(f("%B", date(2024, 7, 14)), "July")
        assertSnapshot(f("%b", date(2024, 7, 14)), "Jul")
        assertSnapshot(f("%h", date(2024, 7, 14)), "Jul")
        assertSnapshot(f("%#B", date(2024, 7, 14)), "July")
        assertSnapshot(f("%^B", date(2024, 7, 14)), "JULY")
    }

    @kotlin.test.Test
    public fun okFormatOffset() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val f = { fmt: String, zdt: Zoned -> format(fmt, zdt).unwrap() }
        val zdt = date(2024, 7, 14).at(22, 24, 0, 0).inTz("America/New_York").unwrap()
        assertSnapshot(f("%z", zdt), "-0400")
        assertSnapshot(f("%:z", zdt), "-04:00")
        val zdt1 = zdt.checkedAdd(Span.new().months(5))!!
        assertSnapshot(f("%z", zdt1), "-0500")
        assertSnapshot(f("%:z", zdt1), "-05:00")
    }

    @kotlin.test.Test
    public fun okFormatSecond() {
        val f = { fmt: String, time: Time -> format(fmt, time).unwrap() }
        assertSnapshot(f("%S", time(0, 0, 9, 0)), "09")
        assertSnapshot(f("%S", time(0, 0, 11, 0)), "11")
        assertSnapshot(f("%S", time(0, 0, 23, 0)), "23")
        assertSnapshot(f("%S", time(0, 0, 0, 0)), "00")
    }

    @kotlin.test.Test
    public fun okFormatSubsecNanosecond() {
        val f = { fmt: String, time: Time -> format(fmt, time).unwrap() }
        val mk = { subsec -> time(0, 0, 0, subsec) }
        assertSnapshot(f("%f", mk(123000000)), "123")
        assertSnapshot(f("%f", mk(0)), "0")
        assertSnapshot(f("%3f", mk(0)), "000")
        assertSnapshot(f("%3f", mk(123000000)), "123")
        assertSnapshot(f("%6f", mk(123000000)), "123000")
        assertSnapshot(f("%9f", mk(123000000)), "123000000")
        assertSnapshot(f("%255f", mk(123000000)), "123000000")
        assertSnapshot(f("%.f", mk(123000000)), ".123")
        assertSnapshot(f("%.f", mk(0)), "")
        assertSnapshot(f("%3.f", mk(0)), "")
        assertSnapshot(f("%.3f", mk(0)), ".000")
        assertSnapshot(f("%.3f", mk(123000000)), ".123")
        assertSnapshot(f("%.6f", mk(123000000)), ".123000")
        assertSnapshot(f("%.9f", mk(123000000)), ".123000000")
        assertSnapshot(f("%.255f", mk(123000000)), ".123000000")
        assertSnapshot(f("%3f", mk(123456789)), "123")
        assertSnapshot(f("%6f", mk(123456789)), "123456")
        assertSnapshot(f("%9f", mk(123456789)), "123456789")
        assertSnapshot(f("%.0f", mk(123456789)), "")
        assertSnapshot(f("%.3f", mk(123456789)), ".123")
        assertSnapshot(f("%.6f", mk(123456789)), ".123456")
        assertSnapshot(f("%.9f", mk(123456789)), ".123456789")
    }

    @kotlin.test.Test
    public fun okFormatTzabbrev() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val f = { fmt: String, zdt: Zoned -> format(fmt, zdt).unwrap() }
        val zdt = date(2024, 7, 14).at(22, 24, 0, 0).inTz("America/New_York").unwrap()
        assertSnapshot(f("%Z", zdt), "EDT")
        assertSnapshot(f("%^Z", zdt), "EDT")
        assertSnapshot(f("%#Z", zdt), "edt")
        val zdt1 = zdt.checkedAdd(Span.new().months(5))!!
        assertSnapshot(f("%Z", zdt1), "EST")
    }

    @kotlin.test.Test
    public fun okFormatIana() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val f = { fmt: String, zdt: Zoned -> format(fmt, zdt).unwrap() }
        val zdt = date(2024, 7, 14).at(22, 24, 0, 0).inTz("America/New_York").unwrap()
        assertSnapshot(f("%Q", zdt), "America/New_York")
        assertSnapshot(f("%:Q", zdt), "America/New_York")
        val zdt1 = date(2024, 7, 14).at(22, 24, 0, 0).toZoned(offset((-4).toByte()).toTimeZone()).unwrap()
        assertSnapshot(f("%Q", zdt1), "-0400")
        assertSnapshot(f("%:Q", zdt1), "-04:00")
        val zdt2 = date(2024, 7, 14).at(22, 24, 0, 0).toZoned(TimeZone.UTC).unwrap()
        assertSnapshot(f("%Q", zdt2), "UTC")
        assertSnapshot(f("%:Q", zdt2), "UTC")
    }

    @kotlin.test.Test
    public fun okFormatWeekdayName() {
        val f = { fmt: String, date: Date -> format(fmt, date).unwrap() }
        assertSnapshot(f("%A", date(2024, 7, 14)), "Sunday")
        assertSnapshot(f("%a", date(2024, 7, 14)), "Sun")
        assertSnapshot(f("%#A", date(2024, 7, 14)), "Sunday")
        assertSnapshot(f("%^A", date(2024, 7, 14)), "SUNDAY")
        assertSnapshot(f("%u", date(2024, 7, 14)), "7")
        assertSnapshot(f("%w", date(2024, 7, 14)), "0")
    }

    @kotlin.test.Test
    public fun okFormatYear() {
        val f = { fmt: String, date: Date -> format(fmt, date).unwrap() }
        assertSnapshot(f("%Y", date(2024, 7, 14)), "2024")
        assertSnapshot(f("%Y", date(24, 7, 14)), "0024")
        assertSnapshot(f("%Y", date((-24).toShort(), 7, 14)), "-0024")
        assertSnapshot(f("%C", date(2024, 7, 14)), "20")
        assertSnapshot(f("%C", date(1815, 7, 14)), "18")
        assertSnapshot(f("%C", date(915, 7, 14)), "9")
        assertSnapshot(f("%C", date(1, 7, 14)), "0")
        assertSnapshot(f("%C", date(0, 7, 14)), "0")
        assertSnapshot(f("%C", date((-1).toShort(), 7, 14)), "0")
        assertSnapshot(f("%C", date((-2024).toShort(), 7, 14)), "-20")
        assertSnapshot(f("%C", date((-1815).toShort(), 7, 14)), "-18")
        assertSnapshot(f("%C", date((-915).toShort(), 7, 14)), "-9")
    }

    @kotlin.test.Test
    public fun okFormatYear2digit() {
        val f = { fmt: String, date: Date -> format(fmt, date).unwrap() }
        assertSnapshot(f("%y", date(2024, 7, 14)), "24")
        assertSnapshot(f("%y", date(2001, 7, 14)), "01")
        assertSnapshot(f("%-y", date(2001, 7, 14)), "1")
        assertSnapshot(f("%5y", date(2001, 7, 14)), "00001")
        assertSnapshot(f("%-5y", date(2001, 7, 14)), "1")
        assertSnapshot(f("%05y", date(2001, 7, 14)), "00001")
        assertSnapshot(f("%_y", date(2001, 7, 14)), " 1")
        assertSnapshot(f("%_5y", date(2001, 7, 14)), "    1")
    }

    @kotlin.test.Test
    public fun okFormatIsoWeekYear() {
        val f = { fmt: String, date: Date -> format(fmt, date).unwrap() }
        assertSnapshot(f("%G", date(2019, 11, 30)), "2019")
        assertSnapshot(f("%G", date(19, 11, 30)), "0019")
        assertSnapshot(f("%G", date((-19).toShort(), 11, 30)), "-0019")
        // tricksy
        assertSnapshot(f("%G", date(2019, 12, 30)), "2020")
    }

    @kotlin.test.Test
    public fun okFormatWeekNum() {
        val f = { fmt: String, date: Date -> format(fmt, date).unwrap() }
        assertSnapshot(f("%U", date(2025, 1, 4)), "00")
        assertSnapshot(f("%U", date(2025, 1, 5)), "01")
        assertSnapshot(f("%W", date(2025, 1, 5)), "00")
        assertSnapshot(f("%W", date(2025, 1, 6)), "01")
    }

    @kotlin.test.Test
    public fun okFormatTimestamp() {
        val f = { fmt: String, ts: Timestamp -> format(fmt, ts).unwrap() }
        val ts = "1970-01-01T00:00Z".parse().unwrap()
        assertSnapshot(f("%s", ts), "0")
        assertSnapshot(f("%3s", ts), "  0")
        assertSnapshot(f("%03s", ts), "000")
        val ts1 = "2025-01-20T13:09-05[US/Eastern]".parse().unwrap()
        assertSnapshot(f("%s", ts1), "1737396540")
    }

    @kotlin.test.Test
    public fun errFormatSubsecNanosecond() {
        val f = { fmt: String, time: Time -> format(fmt, time).unwrapErr() }
        val mk = { subsec -> time(0, 0, 0, subsec) }
        assertSnapshot(f("%00f", mk(123456789)), "strftime formatting failed: %f failed: zero precision with %f is not allowed")
    }

    @kotlin.test.Test
    public fun errFormatTimestamp() {
        val f = { fmt: String, dt: DateTime -> format(fmt, dt).unwrapErr() }
        val dt = date(2025, 1, 20).at(13, 9, 0, 0)
        assertSnapshot(f("%s", dt), "strftime formatting failed: %s failed: requires instant (a date, time and offset) to format Unix timestamp")
    }
}
