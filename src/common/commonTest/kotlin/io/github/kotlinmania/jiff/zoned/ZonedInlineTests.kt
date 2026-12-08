// port-lint: tests zoned.rs
package io.github.kotlinmania.jiff.zoned

import io.github.kotlinmania.jiff.civil.date
import io.github.kotlinmania.jiff.civil.datetime
import io.github.kotlinmania.jiff.civil.time.Time
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.span.days
import io.github.kotlinmania.jiff.span.hours
import io.github.kotlinmania.jiff.span.microseconds
import io.github.kotlinmania.jiff.span.milliseconds
import io.github.kotlinmania.jiff.span.minutes
import io.github.kotlinmania.jiff.span.months
import io.github.kotlinmania.jiff.span.nanoseconds
import io.github.kotlinmania.jiff.span.second
import io.github.kotlinmania.jiff.span.seconds
import io.github.kotlinmania.jiff.span.spanEq
import io.github.kotlinmania.jiff.span.years
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.ambiguous.Disambiguation
import io.github.kotlinmania.jiff.tz.db.db
import io.github.kotlinmania.jiff.tz.offset
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.quickcheck.Gen
import io.github.kotlinmania.rustlang.core.io.cursor.Cursor
import io.github.kotlinmania.rustlang.core.mem.UnresolvedTypeLayout
import io.github.kotlinmania.rustlang.core.mem.sizeOf
import io.github.kotlinmania.serdeyaml.fromReader
import io.github.kotlinmania.serdeyaml.fromSlice
import io.github.kotlinmania.serdeyaml.fromStr

public fun arbitraryZoned(g: Gen): Zoned {
    val timestamp = Timestamp.arbitrary(g)
    val tz = TimeZone.UTC
    // Note: do something better here?
    return Zoned.new(timestamp, tz)
}

public fun Zoned.shrink(): Iterator<Zoned> {
    val timestamp = this.timestamp()
    return timestamp.shrink().deref().map({ timestamp1 -> Zoned.new(timestamp1, TimeZone.UTC) })
}

public class ZonedInlineTests {
    @kotlin.test.Test
    public fun untilWithLargestUnit() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val zdt1: Zoned = date(1995, 12, 7).at(3, 24, 30, 3500).inTz("Asia/Kolkata").unwrap()
        val zdt2: Zoned = date(2019, 1, 31).at(15, 30, 0, 0).inTz("Asia/Kolkata").unwrap()
        val span = zdt1.until(zdt2).unwrap()
        spanEq(span, 202956.hours().minutes(5).seconds(29).milliseconds(999).microseconds(996).nanoseconds(500))
        val span1 = zdt1.until(Pair(Unit.Year, zdt2)).unwrap()
        spanEq(span1, 23.years().months(1).days(24).hours(12).minutes(5).seconds(29).milliseconds(999).microseconds(996).nanoseconds(500))
        val span2 = zdt2.until(Pair(Unit.Year, zdt1)).unwrap()
        spanEq(span2, -23.years().months(1).days(24).hours(12).minutes(5).seconds(29).milliseconds(999).microseconds(996).nanoseconds(500))
        val span3 = zdt1.until(Pair(Unit.Nanosecond, zdt2)).unwrap()
        spanEq(span3, 730641929999996500L.nanoseconds())
        val zdt11: Zoned = date(2020, 1, 1).at(0, 0, 0, 0).inTz("America/New_York").unwrap()
        val zdt21: Zoned = date(2020, 4, 24).at(21, 0, 0, 0).inTz("America/New_York").unwrap()
        val span4 = zdt11.until(zdt21).unwrap()
        spanEq(span4, 2756.hours())
        val span5 = zdt11.until(Pair(Unit.Year, zdt21)).unwrap()
        spanEq(span5, 3.months().days(23).hours(21))
        val zdt12: Zoned = date(2000, 10, 29).at(0, 0, 0, 0).inTz("America/Vancouver").unwrap()
        val zdt22: Zoned = date(2000, 10, 29).at(23, 0, 0, 5).inTz("America/Vancouver").unwrap()
        val span6 = zdt12.until(Pair(Unit.Day, zdt22)).unwrap()
        spanEq(span6, 24.hours().nanoseconds(5))
    }

    @kotlin.test.Test
    public fun zonedSize() {
        run {
            run {
                check(96 == sizeOf<Zoned>(typeLayoutT = UnresolvedTypeLayout<Zoned>()))
            }
        }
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
    public fun zonedDeserializeYaml() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val expected = datetime(2024, 10, 31, 16, 33, 53, 123456789).inTz("UTC").unwrap()
        val deserialized: Zoned = fromStr("2024-10-31T16:33:53.123456789+00:00[UTC]").unwrap()
        check(deserialized == expected)
        val deserialized1: Zoned = fromSlice(("2024-10-31T16:33:53.123456789+00:00[UTC]").encodeToByteArray().map { it.toUByte() }).unwrap()
        check(deserialized1 == expected)
        val cursor = Cursor.new("2024-10-31T16:33:53.123456789+00:00[UTC]".encodeToByteArray())
        val deserialized2: Zoned = fromReader(cursor).unwrap()
        check(deserialized2 == expected)
    }

    /**
     * This is a regression test for a case where changing a zoned datetime
     * to have a time of midnight ends up producing a counter-intuitive
     * result.
     *
     * See: <https://github.com/BurntSushi/jiff/issues/211>
     */
    @kotlin.test.Test
    public fun zonedWithTimeDstAfterGap() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val zdt1: Zoned = "2024-03-31T12:00[Atlantic/Azores]".parse().unwrap()
        check(zdt1.toString() == "2024-03-31T12:00:00+00:00[Atlantic/Azores]")
        val zdt2 = zdt1.with().time(Time.midnight()).build().unwrap()
        check(zdt2.toString() == "2024-03-31T01:00:00+00:00[Atlantic/Azores]")
    }

    /**
     * Similar to `zonedWithTimeDstAfterGap`, but tests what happens
     * when moving from/to both sides of the gap.
     *
     * See: <https://github.com/BurntSushi/jiff/issues/211>
     */
    @kotlin.test.Test
    public fun zonedWithTimeDstUsEastern() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val zdt1: Zoned = "2024-03-10T01:30[US/Eastern]".parse().unwrap()
        check(zdt1.toString() == "2024-03-10T01:30:00-05:00[US/Eastern]")
        val zdt2 = zdt1.with().hour(2).build().unwrap()
        check(zdt2.toString() == "2024-03-10T03:30:00-04:00[US/Eastern]")
        val zdt11: Zoned = "2024-03-10T03:30[US/Eastern]".parse().unwrap()
        check(zdt11.toString() == "2024-03-10T03:30:00-04:00[US/Eastern]")
        val zdt21 = zdt11.with().hour(2).build().unwrap()
        check(zdt21.toString() == "2024-03-10T03:30:00-04:00[US/Eastern]")
        // I originally thought that this was difference from Temporal. Namely,
        // I thought that Temporal ignored the disambiguation setting (and the
        // bad offset). But it doesn't. I was holding it wrong.
        //
        // See: https://github.com/tc39/proposal-temporal/issues/3078
        val zdt12: Zoned = "2024-03-10T01:30[US/Eastern]".parse().unwrap()
        check(zdt12.toString() == "2024-03-10T01:30:00-05:00[US/Eastern]")
        val zdt22 = zdt12.with().offset(offset(10)).hour(2).disambiguation(Disambiguation.Earlier).build().unwrap()
        check(zdt22.toString() == "2024-03-10T01:30:00-05:00[US/Eastern]")
        // This should also respect the disambiguation setting even without
        // explicitly specifying an invalid offset. This is becaue `02: 30 - 05`
        // is regarded as invalid since `02: 30` isn't a valid civil time on
        // this date in this time zone.
        val zdt13: Zoned = "2024-03-10T01:30[US/Eastern]".parse().unwrap()
        check(zdt13.toString() == "2024-03-10T01:30:00-05:00[US/Eastern]")
        val zdt23 = zdt13.with().hour(2).disambiguation(Disambiguation.Earlier).build().unwrap()
        check(zdt23.toString() == "2024-03-10T01:30:00-05:00[US/Eastern]")
    }

    @kotlin.test.Test
    public fun zonedPrecisionLoss() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val zdt1: Zoned = "2025-01-25T19:32:21.783444592+01:00[Europe/Paris]".parse().unwrap()
        val span = 1.second()
        val zdt2 = zdt1 + span
        check(zdt2.toString() == "2025-01-25T19:32:22.783444592+01:00[Europe/Paris]")
        check(zdt1 == zdt2 - span)
    }

    // See: https://github.com/BurntSushi/jiff/issues/290
    @kotlin.test.Test
    public fun zonedRoundtripRegression() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val zdt: Zoned = "2063-03-31T10:00:00+11:00[Australia/Sydney]".parse().unwrap()
        check(zdt.offset() == Offset.constant(11))
        val roundtrip = zdt.timeZone().toZoned(zdt.datetime()).unwrap()
        check(zdt == roundtrip)
    }
}
