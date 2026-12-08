// port-lint: tests tz/timezone.rs
package io.github.kotlinmania.jiff.tz.timezone

import io.github.kotlinmania.jiff.civil.date
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.ambiguous.AmbiguousOffset
import io.github.kotlinmania.jiff.tz.offset
import io.github.kotlinmania.jiff.tz.offset.Dst
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.util.constant.unwrap
import io.github.kotlinmania.rustlang.core.mem.UnresolvedTypeLayout
import io.github.kotlinmania.rustlang.core.mem.sizeOf

internal fun unambiguous(offsetHours: Byte): AmbiguousOffset {
    val offset = offset(offsetHours)
    return oUnambiguous(offset)
}

internal fun gap(earlierOffsetHours: Byte, laterOffsetHours: Byte): AmbiguousOffset {
    val earlier = offset(earlierOffsetHours)
    val later = offset(laterOffsetHours)
    return oGap(earlier, later)
}

internal fun fold(earlierOffsetHours: Byte, laterOffsetHours: Byte): AmbiguousOffset {
    val earlier = offset(earlierOffsetHours)
    val later = offset(laterOffsetHours)
    return oFold(earlier, later)
}

internal fun oUnambiguous(offset: Offset): AmbiguousOffset = AmbiguousOffset.Unambiguous(offset = offset)

internal fun oGap(earlier: Offset, later: Offset): AmbiguousOffset = AmbiguousOffset.Gap(before = earlier, after = later)

internal fun oFold(earlier: Offset, later: Offset): AmbiguousOffset = AmbiguousOffset.Fold(before = earlier, after = later)

public class TimezoneInlineTests {
    @kotlin.test.Test
    public fun timeZoneFixedToDatetime() {
        val tz = offset((-5).toByte()).toTimeZone()
        val unixEpoch = Timestamp.new(0L, 0).unwrap()
        check(tz.toDatetime(unixEpoch) == date(1969, 12, 31).at(19, 0, 0, 0))
        val tz1 = Offset.fromSeconds(93599).unwrap().toTimeZone()
        val timestamp = Timestamp.new(253402207200L, 999999999).unwrap()
        check(tz1.toDatetime(timestamp) == date(9999, 12, 31).at(23, 59, 59, 999999999))
        val tz2 = Offset.fromSeconds(-93599).unwrap().toTimeZone()
        val timestamp1 = Timestamp.new(-377705023201L, 0).unwrap()
        check(tz2.toDatetime(timestamp1) == date((-9999).toShort(), 1, 1).at(0, 0, 0, 0))
    }

    @kotlin.test.Test
    public fun timeZoneFixedToTimestamp() {
        val tz = offset((-5).toByte()).toTimeZone()
        val dt = date(1969, 12, 31).at(19, 0, 0, 0)
        check(tz.toZoned(dt).unwrap().timestamp() == Timestamp.new(0L, 0).unwrap())
        val tz1 = Offset.fromSeconds(93599).unwrap().toTimeZone()
        val dt1 = date(9999, 12, 31).at(23, 59, 59, 999999999)
        check(tz1.toZoned(dt1).unwrap().timestamp() == Timestamp.new(253402207200L, 999999999).unwrap())
        val tz2 = Offset.fromSeconds(93598).unwrap().toTimeZone()
        check(tz2.toZoned(dt1).isErr())
        val tz3 = Offset.fromSeconds(-93599).unwrap().toTimeZone()
        val dt2 = date((-9999).toShort(), 1, 1).at(0, 0, 0, 0)
        check(tz3.toZoned(dt2).unwrap().timestamp() == Timestamp.new(-377705023201L, 0).unwrap())
        val tz4 = Offset.fromSeconds(-93598).unwrap().toTimeZone()
        check(tz4.toZoned(dt2).isErr())
    }

    /**
     * This tests that the size of a time zone is kept at a single word.
     *
     * This is important because every jiff.Zoned has a TimeZone inside of
     * it, and we want to keep its size as small as we can.
     */
    @kotlin.test.Test
    public fun timeZoneSize() {
        run {
            run {
                check(8 == sizeOf<TimeZone>(typeLayoutT = UnresolvedTypeLayout<TimeZone>()))
            }
        }
    }

    /**
     * This tests a few other cases for `TimeZone.toOffset` that
     * probably aren't worth showing in doctest examples.
     */
    @kotlin.test.Test
    public fun timeZoneToOffset() {
        val ts = Timestamp.fromSecond(123456789L).unwrap()
        val tz = TimeZone.fixed(offset((-5).toByte()))
        val info = tz.toOffsetInfo(ts)
        check(info.offset() == offset((-5).toByte()))
        check(info.dst() == Dst.No)
        check(info.abbreviation() == "-05")
        val tz1 = TimeZone.fixed(offset(5))
        val info1 = tz1.toOffsetInfo(ts)
        check(info1.offset() == offset(5))
        check(info1.dst() == Dst.No)
        check(info1.abbreviation() == "+05")
        val tz2 = TimeZone.fixed(offset((-12).toByte()))
        val info2 = tz2.toOffsetInfo(ts)
        check(info2.offset() == offset((-12).toByte()))
        check(info2.dst() == Dst.No)
        check(info2.abbreviation() == "-12")
        val tz3 = TimeZone.fixed(offset(12))
        val info3 = tz3.toOffsetInfo(ts)
        check(info3.offset() == offset(12))
        check(info3.dst() == Dst.No)
        check(info3.abbreviation() == "+12")
        val tz4 = TimeZone.fixed(offset(0))
        val info4 = tz4.toOffsetInfo(ts)
        check(info4.offset() == offset(0))
        check(info4.dst() == Dst.No)
        check(info4.abbreviation() == "UTC")
    }

    /**
     * This tests a few other cases for `TimeZone.toFixedOffset` that
     * probably aren't worth showing in doctest examples.
     */
    @kotlin.test.Test
    public fun timeZoneToFixedOffset() {
        val tz = TimeZone.UTC
        check(tz.toFixedOffset().unwrap() == Offset.UTC)
        val offset = Offset.fromHours(1).unwrap()
        val tz1 = TimeZone.fixed(offset)
        check(tz1.toFixedOffset().unwrap() == offset)
    }
}
