// port-lint: tests tz/timezone.rs
package io.github.kotlinmania.jiff.tz.timezone

import io.github.kotlinmania.jiff.civil.date
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.ambiguous.AmbiguousOffset
import io.github.kotlinmania.jiff.tz.offset
import io.github.kotlinmania.jiff.tz.offset.Dst
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.tz.testdata.TzifTestFile
import io.github.kotlinmania.jiff.util.constant.unwrap
import io.github.kotlinmania.rustlang.core.cmp.min
import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.mem.UnresolvedTypeLayout
import io.github.kotlinmania.rustlang.core.mem.component6
import io.github.kotlinmania.rustlang.core.mem.component7
import io.github.kotlinmania.rustlang.core.mem.sizeOf
import io.github.kotlinmania.rustlang.core.result.Result

public fun unambiguous(offsetHours: Byte): AmbiguousOffset {
    val offset = offset(offsetHours)
    return oUnambiguous(offset)
}

public fun gap(earlierOffsetHours: Byte, laterOffsetHours: Byte): AmbiguousOffset {
    val earlier = offset(earlierOffsetHours)
    val later = offset(laterOffsetHours)
    return oGap(earlier, later)
}

public fun fold(earlierOffsetHours: Byte, laterOffsetHours: Byte): AmbiguousOffset {
    val earlier = offset(earlierOffsetHours)
    val later = offset(laterOffsetHours)
    return oFold(earlier, later)
}

public fun oUnambiguous(offset: Offset): AmbiguousOffset = AmbiguousOffset.Unambiguous(offset = offset)

public fun oGap(earlier: Offset, later: Offset): AmbiguousOffset = AmbiguousOffset.Gap(before = earlier, after = later)

public fun oFold(earlier: Offset, later: Offset): AmbiguousOffset = AmbiguousOffset.Fold(before = earlier, after = later)

public class TimezoneInlineTests {
    @kotlin.test.Test
    public fun timeZoneTzifToAmbiguousTimestamp() {
        val tests: List<Pair<String, List<Any?>>> = listOf(Pair("America/New_York", listOf(Pair(listOf(1969, 12, 31, 19, 0, 0, 0), unambiguous(-5)), Pair(listOf(2024, 3, 10, 1, 59, 59, 999999999), unambiguous(-5)), Pair(listOf(2024, 3, 10, 2, 0, 0, 0), gap(-5, -4)), Pair(listOf(2024, 3, 10, 2, 59, 59, 999999999), gap(-5, -4)), Pair(listOf(2024, 3, 10, 3, 0, 0, 0), unambiguous(-4)), Pair(listOf(2024, 11, 3, 0, 59, 59, 999999999), unambiguous(-4)), Pair(listOf(2024, 11, 3, 1, 0, 0, 0), fold(-4, -5)), Pair(listOf(2024, 11, 3, 1, 59, 59, 999999999), fold(-4, -5)), Pair(listOf(2024, 11, 3, 2, 0, 0, 0), unambiguous(-5)))), Pair("Europe/Dublin", listOf(Pair(listOf(1970, 1, 1, 0, 0, 0, 0), unambiguous(1)), Pair(listOf(2024, 3, 31, 0, 59, 59, 999999999), unambiguous(0)), Pair(listOf(2024, 3, 31, 1, 0, 0, 0), gap(0, 1)), Pair(listOf(2024, 3, 31, 1, 59, 59, 999999999), gap(0, 1)), Pair(listOf(2024, 3, 31, 2, 0, 0, 0), unambiguous(1)), Pair(listOf(2024, 10, 27, 0, 59, 59, 999999999), unambiguous(1)), Pair(listOf(2024, 10, 27, 1, 0, 0, 0), fold(1, 0)), Pair(listOf(2024, 10, 27, 1, 59, 59, 999999999), fold(1, 0)), Pair(listOf(2024, 10, 27, 2, 0, 0, 0), unambiguous(0)))), Pair("Australia/Tasmania", listOf(Pair(listOf(1970, 1, 1, 11, 0, 0, 0), unambiguous(11)), Pair(listOf(2024, 4, 7, 1, 59, 59, 999999999), unambiguous(11)), Pair(listOf(2024, 4, 7, 2, 0, 0, 0), fold(11, 10)), Pair(listOf(2024, 4, 7, 2, 59, 59, 999999999), fold(11, 10)), Pair(listOf(2024, 4, 7, 3, 0, 0, 0), unambiguous(10)), Pair(listOf(2024, 10, 6, 1, 59, 59, 999999999), unambiguous(10)), Pair(listOf(2024, 10, 6, 2, 0, 0, 0), gap(10, 11)), Pair(listOf(2024, 10, 6, 2, 59, 59, 999999999), gap(10, 11)), Pair(listOf(2024, 10, 6, 3, 0, 0, 0), unambiguous(11)))), Pair("Antarctica/Troll", listOf(Pair(listOf(1970, 1, 1, 0, 0, 0, 0), unambiguous(0)), Pair(listOf(2024, 3, 31, 0, 59, 59, 999999999), unambiguous(0)), Pair(listOf(2024, 3, 31, 1, 0, 0, 0), gap(0, 2)), Pair(listOf(2024, 3, 31, 1, 59, 59, 999999999), gap(0, 2)), Pair(listOf(2024, 3, 31, 2, 0, 0, 0), gap(0, 2)), Pair(listOf(2024, 3, 31, 2, 59, 59, 999999999), gap(0, 2)), Pair(listOf(2024, 3, 31, 3, 0, 0, 0), unambiguous(2)), Pair(listOf(2024, 10, 27, 0, 59, 59, 999999999), unambiguous(2)), Pair(listOf(2024, 10, 27, 1, 0, 0, 0), fold(2, 0)), Pair(listOf(2024, 10, 27, 1, 59, 59, 999999999), fold(2, 0)), Pair(listOf(2024, 10, 27, 2, 0, 0, 0), fold(2, 0)), Pair(listOf(2024, 10, 27, 2, 59, 59, 999999999), fold(2, 0)), Pair(listOf(2024, 10, 27, 3, 0, 0, 0), unambiguous(0)))), Pair("America/St_Johns", listOf(Pair(listOf(1969, 12, 31, 20, 30, 0, 0), oUnambiguous(-Offset.hms(3, 30, 0))), Pair(listOf(2024, 3, 10, 1, 59, 59, 999999999), oUnambiguous(-Offset.hms(3, 30, 0))), Pair(listOf(2024, 3, 10, 2, 0, 0, 0), oGap(-Offset.hms(3, 30, 0), -Offset.hms(2, 30, 0))), Pair(listOf(2024, 3, 10, 2, 59, 59, 999999999), oGap(-Offset.hms(3, 30, 0), -Offset.hms(2, 30, 0))), Pair(listOf(2024, 3, 10, 3, 0, 0, 0), oUnambiguous(-Offset.hms(2, 30, 0))), Pair(listOf(2024, 11, 3, 0, 59, 59, 999999999), oUnambiguous(-Offset.hms(2, 30, 0))), Pair(listOf(2024, 11, 3, 1, 0, 0, 0), oFold(-Offset.hms(2, 30, 0), -Offset.hms(3, 30, 0))), Pair(listOf(2024, 11, 3, 1, 59, 59, 999999999), oFold(-Offset.hms(2, 30, 0), -Offset.hms(3, 30, 0))), Pair(listOf(2024, 11, 3, 2, 0, 0, 0), oUnambiguous(-Offset.hms(3, 30, 0))))), Pair("America/Sitka", listOf(Pair(listOf(1969, 12, 31, 16, 0, 0, 0), unambiguous(-8)), Pair(listOf(-9999, 1, 2, 16, 58, 46, 0), oUnambiguous(Offset.hms(14, 58, 47))), Pair(listOf(1867, 10, 18, 15, 29, 59, 0), oUnambiguous(Offset.hms(14, 58, 47))), Pair(listOf(1867, 10, 18, 15, 30, 0, 0), oFold(Offset.hms(14, 58, 47), -Offset.hms(9, 1, 13))), Pair(listOf(1867, 10, 19, 15, 29, 59, 999999999), oFold(Offset.hms(14, 58, 47), -Offset.hms(9, 1, 13))), Pair(listOf(1867, 10, 19, 15, 30, 0, 0), oUnambiguous(-Offset.hms(9, 1, 13))))), Pair("Pacific/Honolulu", listOf(Pair(listOf(1896, 1, 13, 11, 59, 59, 0), oUnambiguous(-Offset.hms(10, 31, 26))), Pair(listOf(1896, 1, 13, 12, 0, 0, 0), oGap(-Offset.hms(10, 31, 26), -Offset.hms(10, 30, 0))), Pair(listOf(1896, 1, 13, 12, 1, 25, 0), oGap(-Offset.hms(10, 31, 26), -Offset.hms(10, 30, 0))), Pair(listOf(1896, 1, 13, 12, 1, 26, 0), oUnambiguous(-Offset.hms(10, 30, 0))), Pair(listOf(1933, 4, 30, 1, 59, 59, 0), oUnambiguous(-Offset.hms(10, 30, 0))), Pair(listOf(1933, 4, 30, 2, 0, 0, 0), oGap(-Offset.hms(10, 30, 0), -Offset.hms(9, 30, 0))), Pair(listOf(1933, 4, 30, 2, 59, 59, 0), oGap(-Offset.hms(10, 30, 0), -Offset.hms(9, 30, 0))), Pair(listOf(1933, 4, 30, 3, 0, 0, 0), oUnambiguous(-Offset.hms(9, 30, 0))), Pair(listOf(1933, 5, 21, 10, 59, 59, 0), oUnambiguous(-Offset.hms(9, 30, 0))), Pair(listOf(1933, 5, 21, 11, 0, 0, 0), oFold(-Offset.hms(9, 30, 0), -Offset.hms(10, 30, 0))), Pair(listOf(1933, 5, 21, 11, 59, 59, 0), oFold(-Offset.hms(9, 30, 0), -Offset.hms(10, 30, 0))), Pair(listOf(1933, 5, 21, 12, 0, 0, 0), oUnambiguous(-Offset.hms(10, 30, 0))), Pair(listOf(1942, 2, 9, 1, 59, 59, 0), oUnambiguous(-Offset.hms(10, 30, 0))), Pair(listOf(1942, 2, 9, 2, 0, 0, 0), oGap(-Offset.hms(10, 30, 0), -Offset.hms(9, 30, 0))), Pair(listOf(1942, 2, 9, 2, 59, 59, 0), oGap(-Offset.hms(10, 30, 0), -Offset.hms(9, 30, 0))), Pair(listOf(1942, 2, 9, 3, 0, 0, 0), oUnambiguous(-Offset.hms(9, 30, 0))), Pair(listOf(1945, 8, 14, 13, 29, 59, 0), oUnambiguous(-Offset.hms(9, 30, 0))), Pair(listOf(1945, 8, 14, 13, 30, 0, 0), oUnambiguous(-Offset.hms(9, 30, 0))), Pair(listOf(1945, 8, 14, 13, 30, 1, 0), oUnambiguous(-Offset.hms(9, 30, 0))), Pair(listOf(1945, 9, 30, 0, 59, 59, 0), oUnambiguous(-Offset.hms(9, 30, 0))), Pair(listOf(1945, 9, 30, 1, 0, 0, 0), oFold(-Offset.hms(9, 30, 0), -Offset.hms(10, 30, 0))), Pair(listOf(1945, 9, 30, 1, 59, 59, 0), oFold(-Offset.hms(9, 30, 0), -Offset.hms(10, 30, 0))), Pair(listOf(1945, 9, 30, 2, 0, 0, 0), oUnambiguous(-Offset.hms(10, 30, 0))), Pair(listOf(1947, 6, 8, 1, 59, 59, 0), oUnambiguous(-Offset.hms(10, 30, 0))), Pair(listOf(1947, 6, 8, 2, 0, 0, 0), oGap(-Offset.hms(10, 30, 0), -offset(10))), Pair(listOf(1947, 6, 8, 2, 29, 59, 0), oGap(-Offset.hms(10, 30, 0), -offset(10))), Pair(listOf(1947, 6, 8, 2, 30, 0, 0), unambiguous(-10)))))
        for ((tzname, datetimesToAmbiguous) in tests) {
            val testFile = TzifTestFile.get(tzname)
            val tz = TimeZone.tzif(testFile.name, testFile.data).unwrap()
            for ((datetime, ambiguousKind) in datetimesToAmbiguous) {
                val (year, month, day, hour, min, sec, nano) = datetime
                val dt = date(year, month, day).at(hour, min, sec, nano)
                val got = tz.toAmbiguousZoned(dt)
                check(got.offset() == ambiguousKind)
            }
        }
    }

    @kotlin.test.Test
    public fun timeZoneTzifToDatetime() {
        val o = { hours -> offset(hours) }
        val tests: List<Pair<String, List<Any?>>> = listOf(Pair("America/New_York", listOf(listOf(Pair(0, 0), o(-5), "EST", listOf(1969, 12, 31, 19, 0, 0, 0)), listOf(Pair(1710052200, 0), o(-5), "EST", listOf(2024, 3, 10, 1, 30, 0, 0)), listOf(Pair(1710053999, 999999999), o(-5), "EST", listOf(2024, 3, 10, 1, 59, 59, 999999999)), listOf(Pair(1710054000, 0), o(-4), "EDT", listOf(2024, 3, 10, 3, 0, 0, 0)), listOf(Pair(1710055800, 0), o(-4), "EDT", listOf(2024, 3, 10, 3, 30, 0, 0)), listOf(Pair(1730610000, 0), o(-4), "EDT", listOf(2024, 11, 3, 1, 0, 0, 0)), listOf(Pair(1730611800, 0), o(-4), "EDT", listOf(2024, 11, 3, 1, 30, 0, 0)), listOf(Pair(1730613599, 999999999), o(-4), "EDT", listOf(2024, 11, 3, 1, 59, 59, 999999999)), listOf(Pair(1730613600, 0), o(-5), "EST", listOf(2024, 11, 3, 1, 0, 0, 0)), listOf(Pair(1730615400, 0), o(-5), "EST", listOf(2024, 11, 3, 1, 30, 0, 0)))), Pair("Australia/Tasmania", listOf(listOf(Pair(0, 0), o(11), "AEDT", listOf(1970, 1, 1, 11, 0, 0, 0)), listOf(Pair(1728142200, 0), o(10), "AEST", listOf(2024, 10, 6, 1, 30, 0, 0)), listOf(Pair(1728143999, 999999999), o(10), "AEST", listOf(2024, 10, 6, 1, 59, 59, 999999999)), listOf(Pair(1728144000, 0), o(11), "AEDT", listOf(2024, 10, 6, 3, 0, 0, 0)), listOf(Pair(1728145800, 0), o(11), "AEDT", listOf(2024, 10, 6, 3, 30, 0, 0)), listOf(Pair(1712415600, 0), o(11), "AEDT", listOf(2024, 4, 7, 2, 0, 0, 0)), listOf(Pair(1712417400, 0), o(11), "AEDT", listOf(2024, 4, 7, 2, 30, 0, 0)), listOf(Pair(1712419199, 999999999), o(11), "AEDT", listOf(2024, 4, 7, 2, 59, 59, 999999999)), listOf(Pair(1712419200, 0), o(10), "AEST", listOf(2024, 4, 7, 2, 0, 0, 0)), listOf(Pair(1712421000, 0), o(10), "AEST", listOf(2024, 4, 7, 2, 30, 0, 0)))), Pair("Pacific/Honolulu", listOf(listOf(Pair(-2334101315, 0), -Offset.hms(10, 31, 26), "LMT", listOf(1896, 1, 13, 11, 59, 59, 0)), listOf(Pair(-2334101314, 0), -Offset.hms(10, 30, 0), "HST", listOf(1896, 1, 13, 12, 1, 26, 0)), listOf(Pair(-2334101313, 0), -Offset.hms(10, 30, 0), "HST", listOf(1896, 1, 13, 12, 1, 27, 0)), listOf(Pair(-1157283001, 0), -Offset.hms(10, 30, 0), "HST", listOf(1933, 4, 30, 1, 59, 59, 0)), listOf(Pair(-1157283000, 0), -Offset.hms(9, 30, 0), "HDT", listOf(1933, 4, 30, 3, 0, 0, 0)), listOf(Pair(-1157282999, 0), -Offset.hms(9, 30, 0), "HDT", listOf(1933, 4, 30, 3, 0, 1, 0)), listOf(Pair(-1155436201, 0), -Offset.hms(9, 30, 0), "HDT", listOf(1933, 5, 21, 11, 59, 59, 0)), listOf(Pair(-1155436200, 0), -Offset.hms(10, 30, 0), "HST", listOf(1933, 5, 21, 11, 0, 0, 0)), listOf(Pair(-1155436199, 0), -Offset.hms(10, 30, 0), "HST", listOf(1933, 5, 21, 11, 0, 1, 0)), listOf(Pair(-880198201, 0), -Offset.hms(10, 30, 0), "HST", listOf(1942, 2, 9, 1, 59, 59, 0)), listOf(Pair(-880198200, 0), -Offset.hms(9, 30, 0), "HWT", listOf(1942, 2, 9, 3, 0, 0, 0)), listOf(Pair(-880198199, 0), -Offset.hms(9, 30, 0), "HWT", listOf(1942, 2, 9, 3, 0, 1, 0)), listOf(Pair(-769395601, 0), -Offset.hms(9, 30, 0), "HWT", listOf(1945, 8, 14, 13, 29, 59, 0)), listOf(Pair(-769395600, 0), -Offset.hms(9, 30, 0), "HPT", listOf(1945, 8, 14, 13, 30, 0, 0)), listOf(Pair(-769395599, 0), -Offset.hms(9, 30, 0), "HPT", listOf(1945, 8, 14, 13, 30, 1, 0)), listOf(Pair(-765376201, 0), -Offset.hms(9, 30, 0), "HPT", listOf(1945, 9, 30, 1, 59, 59, 0)), listOf(Pair(-765376200, 0), -Offset.hms(10, 30, 0), "HST", listOf(1945, 9, 30, 1, 0, 0, 0)), listOf(Pair(-765376199, 0), -Offset.hms(10, 30, 0), "HST", listOf(1945, 9, 30, 1, 0, 1, 0)), listOf(Pair(-712150201, 0), -Offset.hms(10, 30, 0), "HST", listOf(1947, 6, 8, 1, 59, 59, 0)), listOf(Pair(-712150200, 0), -Offset.hms(10, 0, 0), "HST", listOf(1947, 6, 8, 2, 30, 0, 0)), listOf(Pair(-712150199, 0), -Offset.hms(10, 0, 0), "HST", listOf(1947, 6, 8, 2, 30, 1, 0)))), Pair("America/Sitka", listOf(listOf(Pair(0, 0), o(-8), "PST", listOf(1969, 12, 31, 16, 0, 0, 0)), listOf(Pair(-377705023201, 0), Offset.hms(14, 58, 47), "LMT", listOf(-9999, 1, 2, 16, 58, 46, 0)), listOf(Pair(-3225223728, 0), Offset.hms(14, 58, 47), "LMT", listOf(1867, 10, 19, 15, 29, 59, 0)), listOf(Pair(-3225223727, 0), -Offset.hms(9, 1, 13), "LMT", listOf(1867, 10, 18, 15, 30, 0, 0)), listOf(Pair(-3225223726, 0), -Offset.hms(9, 1, 13), "LMT", listOf(1867, 10, 18, 15, 30, 1, 0)))))
        for ((tzname, timestampsToDatetimes) in tests) {
            val testFile = TzifTestFile.get(tzname)
            val tz = TimeZone.tzif(testFile.name, testFile.data).unwrap()
            for ((unixSec, unixNano, offset, abbrev, datetime) in timestampsToDatetimes) {
                val (year, month, day, hour, min, sec, nano) = datetime
                val timestamp = Timestamp.new(unixSec, unixNano).unwrap()
                val info = tz.toOffsetInfo(timestamp)
                check(info.offset() == offset)
                check(info.abbreviation() == abbrev)
                check(info.offset().toDatetime(timestamp) == date(year, month, day).at(hour, min, sec, nano))
            }
        }
    }

    @kotlin.test.Test
    public fun timeZonePosixToAmbiguousTimestamp() {
        val tests: List<Pair<String, List<Any?>>> = listOf(Pair("EST5", listOf(Pair(listOf(1969, 12, 31, 19, 0, 0, 0), unambiguous(-5)), Pair(listOf(2024, 3, 10, 2, 0, 0, 0), unambiguous(-5)))), Pair("EST5EDT,M3.2.0,M11.1.0", listOf(Pair(listOf(1969, 12, 31, 19, 0, 0, 0), unambiguous(-5)), Pair(listOf(2024, 3, 10, 1, 59, 59, 999999999), unambiguous(-5)), Pair(listOf(2024, 3, 10, 2, 0, 0, 0), gap(-5, -4)), Pair(listOf(2024, 3, 10, 2, 59, 59, 999999999), gap(-5, -4)), Pair(listOf(2024, 3, 10, 3, 0, 0, 0), unambiguous(-4)), Pair(listOf(2024, 11, 3, 0, 59, 59, 999999999), unambiguous(-4)), Pair(listOf(2024, 11, 3, 1, 0, 0, 0), fold(-4, -5)), Pair(listOf(2024, 11, 3, 1, 59, 59, 999999999), fold(-4, -5)), Pair(listOf(2024, 11, 3, 2, 0, 0, 0), unambiguous(-5)))), Pair("EST5EDT5,M3.2.0,M11.1.0", listOf(Pair(listOf(1969, 12, 31, 19, 0, 0, 0), unambiguous(-5)), Pair(listOf(2024, 3, 10, 1, 59, 59, 999999999), unambiguous(-5)), Pair(listOf(2024, 3, 10, 2, 0, 0, 0), unambiguous(-5)), Pair(listOf(2024, 3, 10, 2, 59, 59, 999999999), unambiguous(-5)), Pair(listOf(2024, 3, 10, 3, 0, 0, 0), unambiguous(-5)), Pair(listOf(2024, 11, 3, 0, 59, 59, 999999999), unambiguous(-5)), Pair(listOf(2024, 11, 3, 1, 0, 0, 0), unambiguous(-5)), Pair(listOf(2024, 11, 3, 1, 59, 59, 999999999), unambiguous(-5)), Pair(listOf(2024, 11, 3, 2, 0, 0, 0), unambiguous(-5)))), Pair("IST-1GMT0,M10.5.0,M3.5.0/1", listOf(Pair(listOf(1970, 1, 1, 0, 0, 0, 0), unambiguous(0)), Pair(listOf(2024, 3, 31, 0, 59, 59, 999999999), unambiguous(0)), Pair(listOf(2024, 3, 31, 1, 0, 0, 0), gap(0, 1)), Pair(listOf(2024, 3, 31, 1, 59, 59, 999999999), gap(0, 1)), Pair(listOf(2024, 3, 31, 2, 0, 0, 0), unambiguous(1)), Pair(listOf(2024, 10, 27, 0, 59, 59, 999999999), unambiguous(1)), Pair(listOf(2024, 10, 27, 1, 0, 0, 0), fold(1, 0)), Pair(listOf(2024, 10, 27, 1, 59, 59, 999999999), fold(1, 0)), Pair(listOf(2024, 10, 27, 2, 0, 0, 0), unambiguous(0)))), Pair("AEST-10AEDT,M10.1.0,M4.1.0/3", listOf(Pair(listOf(1970, 1, 1, 11, 0, 0, 0), unambiguous(11)), Pair(listOf(2024, 4, 7, 1, 59, 59, 999999999), unambiguous(11)), Pair(listOf(2024, 4, 7, 2, 0, 0, 0), fold(11, 10)), Pair(listOf(2024, 4, 7, 2, 59, 59, 999999999), fold(11, 10)), Pair(listOf(2024, 4, 7, 3, 0, 0, 0), unambiguous(10)), Pair(listOf(2024, 10, 6, 1, 59, 59, 999999999), unambiguous(10)), Pair(listOf(2024, 10, 6, 2, 0, 0, 0), gap(10, 11)), Pair(listOf(2024, 10, 6, 2, 59, 59, 999999999), gap(10, 11)), Pair(listOf(2024, 10, 6, 3, 0, 0, 0), unambiguous(11)))), Pair("<+00>0<+02>-2,M3.5.0/1,M10.5.0/3", listOf(Pair(listOf(1970, 1, 1, 0, 0, 0, 0), unambiguous(0)), Pair(listOf(2024, 3, 31, 0, 59, 59, 999999999), unambiguous(0)), Pair(listOf(2024, 3, 31, 1, 0, 0, 0), gap(0, 2)), Pair(listOf(2024, 3, 31, 1, 59, 59, 999999999), gap(0, 2)), Pair(listOf(2024, 3, 31, 2, 0, 0, 0), gap(0, 2)), Pair(listOf(2024, 3, 31, 2, 59, 59, 999999999), gap(0, 2)), Pair(listOf(2024, 3, 31, 3, 0, 0, 0), unambiguous(2)), Pair(listOf(2024, 10, 27, 0, 59, 59, 999999999), unambiguous(2)), Pair(listOf(2024, 10, 27, 1, 0, 0, 0), fold(2, 0)), Pair(listOf(2024, 10, 27, 1, 59, 59, 999999999), fold(2, 0)), Pair(listOf(2024, 10, 27, 2, 0, 0, 0), fold(2, 0)), Pair(listOf(2024, 10, 27, 2, 59, 59, 999999999), fold(2, 0)), Pair(listOf(2024, 10, 27, 3, 0, 0, 0), unambiguous(0)))), Pair("NST3:30NDT,M3.2.0,M11.1.0", listOf(Pair(listOf(1969, 12, 31, 20, 30, 0, 0), oUnambiguous(-Offset.hms(3, 30, 0))), Pair(listOf(2024, 3, 10, 1, 59, 59, 999999999), oUnambiguous(-Offset.hms(3, 30, 0))), Pair(listOf(2024, 3, 10, 2, 0, 0, 0), oGap(-Offset.hms(3, 30, 0), -Offset.hms(2, 30, 0))), Pair(listOf(2024, 3, 10, 2, 59, 59, 999999999), oGap(-Offset.hms(3, 30, 0), -Offset.hms(2, 30, 0))), Pair(listOf(2024, 3, 10, 3, 0, 0, 0), oUnambiguous(-Offset.hms(2, 30, 0))), Pair(listOf(2024, 11, 3, 0, 59, 59, 999999999), oUnambiguous(-Offset.hms(2, 30, 0))), Pair(listOf(2024, 11, 3, 1, 0, 0, 0), oFold(-Offset.hms(2, 30, 0), -Offset.hms(3, 30, 0))), Pair(listOf(2024, 11, 3, 1, 59, 59, 999999999), oFold(-Offset.hms(2, 30, 0), -Offset.hms(3, 30, 0))), Pair(listOf(2024, 11, 3, 2, 0, 0, 0), oUnambiguous(-Offset.hms(3, 30, 0))))))
        for ((posixTz, datetimesToAmbiguous) in tests) {
            val tz = TimeZone.posix(posixTz).unwrap()
            for ((datetime, ambiguousKind) in datetimesToAmbiguous) {
                val (year, month, day, hour, min, sec, nano) = datetime
                val dt = date(year, month, day).at(hour, min, sec, nano)
                val got = tz.toAmbiguousZoned(dt)
                check(got.offset() == ambiguousKind)
            }
        }
    }

    @kotlin.test.Test
    public fun timeZonePosixToDatetime() {
        val o = { hours -> offset(hours) }
        val tests: List<Pair<String, List<Any?>>> = listOf(Pair("EST5", listOf(Triple(Pair(0, 0), o(-5), listOf(1969, 12, 31, 19, 0, 0, 0)))), Pair("EST5EDT,M3.2.0,M11.1.0", listOf(Triple(Pair(0, 0), o(-5), listOf(1969, 12, 31, 19, 0, 0, 0)), Triple(Pair(1710052200, 0), o(-5), listOf(2024, 3, 10, 1, 30, 0, 0)), Triple(Pair(1710053999, 999999999), o(-5), listOf(2024, 3, 10, 1, 59, 59, 999999999)), Triple(Pair(1710054000, 0), o(-4), listOf(2024, 3, 10, 3, 0, 0, 0)), Triple(Pair(1710055800, 0), o(-4), listOf(2024, 3, 10, 3, 30, 0, 0)), Triple(Pair(1730610000, 0), o(-4), listOf(2024, 11, 3, 1, 0, 0, 0)), Triple(Pair(1730611800, 0), o(-4), listOf(2024, 11, 3, 1, 30, 0, 0)), Triple(Pair(1730613599, 999999999), o(-4), listOf(2024, 11, 3, 1, 59, 59, 999999999)), Triple(Pair(1730613600, 0), o(-5), listOf(2024, 11, 3, 1, 0, 0, 0)), Triple(Pair(1730615400, 0), o(-5), listOf(2024, 11, 3, 1, 30, 0, 0)))), Pair("AEST-10AEDT,M10.1.0,M4.1.0/3", listOf(Triple(Pair(0, 0), o(11), listOf(1970, 1, 1, 11, 0, 0, 0)), Triple(Pair(1728142200, 0), o(10), listOf(2024, 10, 6, 1, 30, 0, 0)), Triple(Pair(1728143999, 999999999), o(10), listOf(2024, 10, 6, 1, 59, 59, 999999999)), Triple(Pair(1728144000, 0), o(11), listOf(2024, 10, 6, 3, 0, 0, 0)), Triple(Pair(1728145800, 0), o(11), listOf(2024, 10, 6, 3, 30, 0, 0)), Triple(Pair(1712415600, 0), o(11), listOf(2024, 4, 7, 2, 0, 0, 0)), Triple(Pair(1712417400, 0), o(11), listOf(2024, 4, 7, 2, 30, 0, 0)), Triple(Pair(1712419199, 999999999), o(11), listOf(2024, 4, 7, 2, 59, 59, 999999999)), Triple(Pair(1712419200, 0), o(10), listOf(2024, 4, 7, 2, 0, 0, 0)), Triple(Pair(1712421000, 0), o(10), listOf(2024, 4, 7, 2, 30, 0, 0)))), Pair("XXX-24:59:59YYY,M3.2.0,M11.1.0", listOf(Triple(Pair(1704412800, 0), Offset.hms(24, 59, 59), listOf(2024, 1, 6, 0, 59, 59, 0)), Triple(Pair(1717545600, 0), Offset.hms(25, 59, 59), listOf(2024, 6, 6, 1, 59, 59, 0)))))
        for ((posixTz, timestampsToDatetimes) in tests) {
            val tz = TimeZone.posix(posixTz).unwrap()
            for ((unixSec, unixNano, offset, datetime) in timestampsToDatetimes) {
                val (year, month, day, hour, min, sec, nano) = datetime
                val timestamp = Timestamp.new(unixSec, unixNano).unwrap()
                check(tz.toOffset(timestamp) == offset)
                check(tz.toDatetime(timestamp) == date(year, month, day).at(hour, min, sec, nano))
            }
        }
    }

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

    @kotlin.test.Test
    public fun timeZoneTzifPreviousTransition() {
        val tests: List<Pair<String, List<Pair<String, String?>>>> = listOf(Pair("UTC", listOf(Pair("1969-12-31T19Z", null), Pair("2024-03-10T02Z", null), Pair("-009999-12-01 00Z", null), Pair("9999-12-01 00Z", null))), Pair("America/New_York", listOf(Pair("2024-03-10 08Z", "2024-03-10 07Z"), Pair("2024-03-10 07:00:00.000000001Z", "2024-03-10 07Z"), Pair("2024-03-10 07Z", "2023-11-05 06Z"), Pair("2023-11-05 06Z", "2023-03-12 07Z"), Pair("-009999-01-31 00Z", null), Pair("9999-12-01 00Z", "9999-11-07 06Z"), Pair("1969-12-31 19Z", "1969-10-26 06Z"), Pair("2000-04-02 08Z", "2000-04-02 07Z"), Pair("2000-04-02 07:00:00.000000001Z", "2000-04-02 07Z"), Pair("2000-04-02 07Z", "1999-10-31 06Z"), Pair("1999-10-31 06Z", "1999-04-04 07Z"))), Pair("Australia/Tasmania", listOf(Pair("2010-04-03 17Z", "2010-04-03 16Z"), Pair("2010-04-03 16:00:00.000000001Z", "2010-04-03 16Z"), Pair("2010-04-03 16Z", "2009-10-03 16Z"), Pair("2009-10-03 16Z", "2009-04-04 16Z"), Pair("-009999-01-31 00Z", null), Pair("9999-12-01 00Z", "9999-10-02 16Z"), Pair("2000-03-25 17Z", "2000-03-25 16Z"), Pair("2000-03-25 16:00:00.000000001Z", "2000-03-25 16Z"), Pair("2000-03-25 16Z", "1999-10-02 16Z"), Pair("1999-10-02 16Z", "1999-03-27 16Z"))), Pair("Europe/Dublin", listOf(Pair("2010-03-28 02Z", "2010-03-28 01Z"), Pair("2010-03-28 01:00:00.000000001Z", "2010-03-28 01Z"), Pair("2010-03-28 01Z", "2009-10-25 01Z"), Pair("2009-10-25 01Z", "2009-03-29 01Z"), Pair("-009999-01-31 00Z", null), Pair("9999-12-01 00Z", "9999-10-31 01Z"), Pair("1990-03-25 02Z", "1990-03-25 01Z"), Pair("1990-03-25 01:00:00.000000001Z", "1990-03-25 01Z"), Pair("1990-03-25 01Z", "1989-10-29 01Z"), Pair("1989-10-25 01Z", "1989-03-26 01Z"))))
        for ((tzname, prevTrans) in tests) {
            val testFile = TzifTestFile.get(tzname)
            val tz = TimeZone.tzif(testFile.name, testFile.data).unwrap()
            for ((given, expected) in prevTrans) {
                val given1: Timestamp = given.parse().unwrap()
                val expected1 = expected.map({ s -> s.parse<Timestamp>().unwrap() })
                val got = tz.previousTransition(given1).map({ t -> t.timestamp() })
                check(got == expected1)
            }
        }
    }

    @kotlin.test.Test
    public fun timeZoneTzifNextTransition() {
        val tests: List<Pair<String, List<Pair<String, String?>>>> = listOf(Pair("UTC", listOf(Pair("1969-12-31T19Z", null), Pair("2024-03-10T02Z", null), Pair("-009999-12-01 00Z", null), Pair("9999-12-01 00Z", null))), Pair("America/New_York", listOf(Pair("2024-03-10 06Z", "2024-03-10 07Z"), Pair("2024-03-10 06:59:59.999999999Z", "2024-03-10 07Z"), Pair("2024-03-10 07Z", "2024-11-03 06Z"), Pair("2024-11-03 06Z", "2025-03-09 07Z"), Pair("-009999-12-01 00Z", "1883-11-18 17Z"), Pair("9999-12-01 00Z", null), Pair("1969-12-31 19Z", "1970-04-26 07Z"), Pair("2000-04-02 06Z", "2000-04-02 07Z"), Pair("2000-04-02 06:59:59.999999999Z", "2000-04-02 07Z"), Pair("2000-04-02 07Z", "2000-10-29 06Z"), Pair("2000-10-29 06Z", "2001-04-01 07Z"))), Pair("Australia/Tasmania", listOf(Pair("2010-04-03 15Z", "2010-04-03 16Z"), Pair("2010-04-03 15:59:59.999999999Z", "2010-04-03 16Z"), Pair("2010-04-03 16Z", "2010-10-02 16Z"), Pair("2010-10-02 16Z", "2011-04-02 16Z"), Pair("-009999-12-01 00Z", "1895-08-31 14:10:44Z"), Pair("9999-12-01 00Z", null), Pair("2000-03-25 15Z", "2000-03-25 16Z"), Pair("2000-03-25 15:59:59.999999999Z", "2000-03-25 16Z"), Pair("2000-03-25 16Z", "2000-08-26 16Z"), Pair("2000-08-26 16Z", "2001-03-24 16Z"))), Pair("Europe/Dublin", listOf(Pair("2010-03-28 00Z", "2010-03-28 01Z"), Pair("2010-03-28 00:59:59.999999999Z", "2010-03-28 01Z"), Pair("2010-03-28 01Z", "2010-10-31 01Z"), Pair("2010-10-31 01Z", "2011-03-27 01Z"), Pair("-009999-12-01 00Z", "1880-08-02 00:25:21Z"), Pair("9999-12-01 00Z", null), Pair("1990-03-25 00Z", "1990-03-25 01Z"), Pair("1990-03-25 00:59:59.999999999Z", "1990-03-25 01Z"), Pair("1990-03-25 01Z", "1990-10-28 01Z"), Pair("1990-10-28 01Z", "1991-03-31 01Z"))))
        for ((tzname, nextTrans) in tests) {
            val testFile = TzifTestFile.get(tzname)
            val tz = TimeZone.tzif(testFile.name, testFile.data).unwrap()
            for ((given, expected) in nextTrans) {
                val given1: Timestamp = given.parse().unwrap()
                val expected1 = expected.map({ s -> s.parse<Timestamp>().unwrap() })
                val got = tz.nextTransition(given1).map({ t -> t.timestamp() })
                check(got == expected1)
            }
        }
    }

    @kotlin.test.Test
    public fun timeZonePosixPreviousTransition() {
        val tests: List<Pair<String, List<Pair<String, String?>>>> = listOf(Pair("EST5", listOf(Pair("1969-12-31T19Z", null), Pair("2024-03-10T02Z", null), Pair("-009999-12-01 00Z", null), Pair("9999-12-01 00Z", null))), Pair("EST5EDT,M3.2.0,M11.1.0", listOf(Pair("1969-12-31 19Z", "1969-11-02 06Z"), Pair("2024-03-10 08Z", "2024-03-10 07Z"), Pair("2024-03-10 07:00:00.000000001Z", "2024-03-10 07Z"), Pair("2024-03-10 07Z", "2023-11-05 06Z"), Pair("2023-11-05 06Z", "2023-03-12 07Z"), Pair("-009999-01-31 00Z", null), Pair("9999-12-01 00Z", "9999-11-07 06Z"))), Pair("AEST-10AEDT,M10.1.0,M4.1.0/3", listOf(Pair("2010-04-03 17Z", "2010-04-03 16Z"), Pair("2010-04-03 16:00:00.000000001Z", "2010-04-03 16Z"), Pair("2010-04-03 16Z", "2009-10-03 16Z"), Pair("2009-10-03 16Z", "2009-04-04 16Z"), Pair("-009999-01-31 00Z", null), Pair("9999-12-01 00Z", "9999-10-02 16Z"))), Pair("IST-1GMT0,M10.5.0,M3.5.0/1", listOf(Pair("2010-03-28 02Z", "2010-03-28 01Z"), Pair("2010-03-28 01:00:00.000000001Z", "2010-03-28 01Z"), Pair("2010-03-28 01Z", "2009-10-25 01Z"), Pair("2009-10-25 01Z", "2009-03-29 01Z"), Pair("-009999-01-31 00Z", null), Pair("9999-12-01 00Z", "9999-10-31 01Z"))))
        for ((posixTz, prevTrans) in tests) {
            val tz = TimeZone.posix(posixTz).unwrap()
            for ((given, expected) in prevTrans) {
                val given1: Timestamp = given.parse().unwrap()
                val expected1 = expected.map({ s -> s.parse<Timestamp>().unwrap() })
                val got = tz.previousTransition(given1).map({ t -> t.timestamp() })
                check(got == expected1)
            }
        }
    }

    @kotlin.test.Test
    public fun timeZonePosixNextTransition() {
        val tests: List<Pair<String, List<Pair<String, String?>>>> = listOf(Pair("EST5", listOf(Pair("1969-12-31T19Z", null), Pair("2024-03-10T02Z", null), Pair("-009999-12-01 00Z", null), Pair("9999-12-01 00Z", null))), Pair("EST5EDT,M3.2.0,M11.1.0", listOf(Pair("1969-12-31 19Z", "1970-03-08 07Z"), Pair("2024-03-10 06Z", "2024-03-10 07Z"), Pair("2024-03-10 06:59:59.999999999Z", "2024-03-10 07Z"), Pair("2024-03-10 07Z", "2024-11-03 06Z"), Pair("2024-11-03 06Z", "2025-03-09 07Z"), Pair("-009999-12-01 00Z", "-009998-03-10 07Z"), Pair("9999-12-01 00Z", null))), Pair("AEST-10AEDT,M10.1.0,M4.1.0/3", listOf(Pair("2010-04-03 15Z", "2010-04-03 16Z"), Pair("2010-04-03 15:59:59.999999999Z", "2010-04-03 16Z"), Pair("2010-04-03 16Z", "2010-10-02 16Z"), Pair("2010-10-02 16Z", "2011-04-02 16Z"), Pair("-009999-12-01 00Z", "-009998-04-06 16Z"), Pair("9999-12-01 00Z", null))), Pair("IST-1GMT0,M10.5.0,M3.5.0/1", listOf(Pair("2010-03-28 00Z", "2010-03-28 01Z"), Pair("2010-03-28 00:59:59.999999999Z", "2010-03-28 01Z"), Pair("2010-03-28 01Z", "2010-10-31 01Z"), Pair("2010-10-31 01Z", "2011-03-27 01Z"), Pair("-009999-12-01 00Z", "-009998-03-31 01Z"), Pair("9999-12-01 00Z", null))))
        for ((posixTz, nextTrans) in tests) {
            val tz = TimeZone.posix(posixTz).unwrap()
            for ((given, expected) in nextTrans) {
                val given1: Timestamp = given.parse().unwrap()
                val expected1 = expected.map({ s -> s.parse<Timestamp>().unwrap() })
                val got = tz.nextTransition(given1).map({ t -> t.timestamp() })
                check(got == expected1)
            }
        }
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
            val word = sizeOf<Int>(typeLayoutT = PrimitiveLayouts.USIZE32)
            check(word == sizeOf<TimeZone>(typeLayoutT = UnresolvedTypeLayout<TimeZone>()))
        }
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
        run {
            val tz2 = TimeZone.posix("EST5").unwrap()
            check(tz2.toFixedOffset().isErr())
            val testFile = TzifTestFile.get("America/New_York")
            val tz3 = TimeZone.tzif(testFile.name, testFile.data).unwrap()
            check(tz3.toFixedOffset().isErr())
        }
    }
}
