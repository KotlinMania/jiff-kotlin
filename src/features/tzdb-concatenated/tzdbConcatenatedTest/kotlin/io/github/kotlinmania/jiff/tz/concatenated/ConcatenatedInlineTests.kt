// port-lint: tests tz/concatenated.rs
package io.github.kotlinmania.jiff.tz.concatenated

import io.github.kotlinmania.jiff.civil.date
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.ambiguous.AmbiguousOffset
import io.github.kotlinmania.jiff.tz.offset
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.tz.testdata.ANDROID_CONCATENATED_TZIF
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.alloc.vec.new
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len

public fun List<UByte>.readExactAt(buf: MutableList<UByte>, offset: ULong): Result<Unit, Error> {
    val offset1 = when (val tryResult = Int.tryFrom(offset).mapErr({ err("offset `{offset}` overflowed `usize`") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    val slice = run { val rRecv = this; val rStart = offset1; if (rStart in 0..rRecv.size) rRecv.subList(rStart, rRecv.size) else null } ?: return err(err("given offset `{offset}` is not valid (only {len} bytes are available)", len = this.size))
    if (buf.size > slice.size) {
        return err(err("unexpected EOF, expected {len} bytes but only have {have}", len = buf.size, have = slice.size))
    }
    run { val dstTmp0 = buf; val srcTmp0 = ((slice).subList(0, buf.size)); for (idxTmp0 in srcTmp0.indices) dstTmp0[idxTmp0] = srcTmp0[idxTmp0] }
    return Result.Ok<Unit, Error>(Unit)
}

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

public class ConcatenatedInlineTests {
    // Copied from src/tz/mod.rs.
    @kotlin.test.Test
    public fun timeZoneTzifToAmbiguousTimestamp() {
        val tests = listOf(Pair("America/New_York", listOf(Pair(listOf(1969, 12, 31, 19, 0, 0, 0), unambiguous(-5)), Pair(listOf(2024, 3, 10, 1, 59, 59, 999999999), unambiguous(-5)), Pair(listOf(2024, 3, 10, 2, 0, 0, 0), gap(-5, -4)), Pair(listOf(2024, 3, 10, 2, 59, 59, 999999999), gap(-5, -4)), Pair(listOf(2024, 3, 10, 3, 0, 0, 0), unambiguous(-4)), Pair(listOf(2024, 11, 3, 0, 59, 59, 999999999), unambiguous(-4)), Pair(listOf(2024, 11, 3, 1, 0, 0, 0), fold(-4, -5)), Pair(listOf(2024, 11, 3, 1, 59, 59, 999999999), fold(-4, -5)), Pair(listOf(2024, 11, 3, 2, 0, 0, 0), unambiguous(-5)))), Pair("Europe/Dublin", listOf(Pair(listOf(1970, 1, 1, 0, 0, 0, 0), unambiguous(1)), Pair(listOf(2024, 3, 31, 0, 59, 59, 999999999), unambiguous(0)), Pair(listOf(2024, 3, 31, 1, 0, 0, 0), gap(0, 1)), Pair(listOf(2024, 3, 31, 1, 59, 59, 999999999), gap(0, 1)), Pair(listOf(2024, 3, 31, 2, 0, 0, 0), unambiguous(1)), Pair(listOf(2024, 10, 27, 0, 59, 59, 999999999), unambiguous(1)), Pair(listOf(2024, 10, 27, 1, 0, 0, 0), fold(1, 0)), Pair(listOf(2024, 10, 27, 1, 59, 59, 999999999), fold(1, 0)), Pair(listOf(2024, 10, 27, 2, 0, 0, 0), unambiguous(0)))), Pair("Australia/Tasmania", listOf(Pair(listOf(1970, 1, 1, 11, 0, 0, 0), unambiguous(11)), Pair(listOf(2024, 4, 7, 1, 59, 59, 999999999), unambiguous(11)), Pair(listOf(2024, 4, 7, 2, 0, 0, 0), fold(11, 10)), Pair(listOf(2024, 4, 7, 2, 59, 59, 999999999), fold(11, 10)), Pair(listOf(2024, 4, 7, 3, 0, 0, 0), unambiguous(10)), Pair(listOf(2024, 10, 6, 1, 59, 59, 999999999), unambiguous(10)), Pair(listOf(2024, 10, 6, 2, 0, 0, 0), gap(10, 11)), Pair(listOf(2024, 10, 6, 2, 59, 59, 999999999), gap(10, 11)), Pair(listOf(2024, 10, 6, 3, 0, 0, 0), unambiguous(11)))), Pair("Antarctica/Troll", listOf(Pair(listOf(1970, 1, 1, 0, 0, 0, 0), unambiguous(0)), Pair(listOf(2024, 3, 31, 0, 59, 59, 999999999), unambiguous(0)), Pair(listOf(2024, 3, 31, 1, 0, 0, 0), gap(0, 2)), Pair(listOf(2024, 3, 31, 1, 59, 59, 999999999), gap(0, 2)), Pair(listOf(2024, 3, 31, 2, 0, 0, 0), gap(0, 2)), Pair(listOf(2024, 3, 31, 2, 59, 59, 999999999), gap(0, 2)), Pair(listOf(2024, 3, 31, 3, 0, 0, 0), unambiguous(2)), Pair(listOf(2024, 10, 27, 0, 59, 59, 999999999), unambiguous(2)), Pair(listOf(2024, 10, 27, 1, 0, 0, 0), fold(2, 0)), Pair(listOf(2024, 10, 27, 1, 59, 59, 999999999), fold(2, 0)), Pair(listOf(2024, 10, 27, 2, 0, 0, 0), fold(2, 0)), Pair(listOf(2024, 10, 27, 2, 59, 59, 999999999), fold(2, 0)), Pair(listOf(2024, 10, 27, 3, 0, 0, 0), unambiguous(0)))), Pair("America/St_Johns", listOf(Pair(listOf(1969, 12, 31, 20, 30, 0, 0), oUnambiguous(-Offset.hms(3, 30, 0))), Pair(listOf(2024, 3, 10, 1, 59, 59, 999999999), oUnambiguous(-Offset.hms(3, 30, 0))), Pair(listOf(2024, 3, 10, 2, 0, 0, 0), oGap(-Offset.hms(3, 30, 0), -Offset.hms(2, 30, 0))), Pair(listOf(2024, 3, 10, 2, 59, 59, 999999999), oGap(-Offset.hms(3, 30, 0), -Offset.hms(2, 30, 0))), Pair(listOf(2024, 3, 10, 3, 0, 0, 0), oUnambiguous(-Offset.hms(2, 30, 0))), Pair(listOf(2024, 11, 3, 0, 59, 59, 999999999), oUnambiguous(-Offset.hms(2, 30, 0))), Pair(listOf(2024, 11, 3, 1, 0, 0, 0), oFold(-Offset.hms(2, 30, 0), -Offset.hms(3, 30, 0))), Pair(listOf(2024, 11, 3, 1, 59, 59, 999999999), oFold(-Offset.hms(2, 30, 0), -Offset.hms(3, 30, 0))), Pair(listOf(2024, 11, 3, 2, 0, 0, 0), oUnambiguous(-Offset.hms(3, 30, 0))))), Pair("America/Sitka", listOf(Pair(listOf(1969, 12, 31, 16, 0, 0, 0), unambiguous(-8)), Pair(listOf(-9999, 1, 2, 16, 58, 46, 0), oUnambiguous(Offset.hms(14, 58, 47))), Pair(listOf(1867, 10, 18, 15, 29, 59, 0), oUnambiguous(Offset.hms(14, 58, 47))), Pair(listOf(1867, 10, 18, 15, 30, 0, 0), oFold(Offset.hms(14, 58, 47), -Offset.hms(9, 1, 13))), Pair(listOf(1867, 10, 19, 15, 29, 59, 999999999), oFold(Offset.hms(14, 58, 47), -Offset.hms(9, 1, 13))), Pair(listOf(1867, 10, 19, 15, 30, 0, 0), oUnambiguous(-Offset.hms(9, 1, 13))))), Pair("Pacific/Honolulu", listOf(Pair(listOf(1896, 1, 13, 11, 59, 59, 0), oUnambiguous(-Offset.hms(10, 31, 26))), Pair(listOf(1896, 1, 13, 12, 0, 0, 0), oGap(-Offset.hms(10, 31, 26), -Offset.hms(10, 30, 0))), Pair(listOf(1896, 1, 13, 12, 1, 25, 0), oGap(-Offset.hms(10, 31, 26), -Offset.hms(10, 30, 0))), Pair(listOf(1896, 1, 13, 12, 1, 26, 0), oUnambiguous(-Offset.hms(10, 30, 0))), Pair(listOf(1933, 4, 30, 1, 59, 59, 0), oUnambiguous(-Offset.hms(10, 30, 0))), Pair(listOf(1933, 4, 30, 2, 0, 0, 0), oGap(-Offset.hms(10, 30, 0), -Offset.hms(9, 30, 0))), Pair(listOf(1933, 4, 30, 2, 59, 59, 0), oGap(-Offset.hms(10, 30, 0), -Offset.hms(9, 30, 0))), Pair(listOf(1933, 4, 30, 3, 0, 0, 0), oUnambiguous(-Offset.hms(9, 30, 0))), Pair(listOf(1933, 5, 21, 10, 59, 59, 0), oUnambiguous(-Offset.hms(9, 30, 0))), Pair(listOf(1933, 5, 21, 11, 0, 0, 0), oFold(-Offset.hms(9, 30, 0), -Offset.hms(10, 30, 0))), Pair(listOf(1933, 5, 21, 11, 59, 59, 0), oFold(-Offset.hms(9, 30, 0), -Offset.hms(10, 30, 0))), Pair(listOf(1933, 5, 21, 12, 0, 0, 0), oUnambiguous(-Offset.hms(10, 30, 0))), Pair(listOf(1942, 2, 9, 1, 59, 59, 0), oUnambiguous(-Offset.hms(10, 30, 0))), Pair(listOf(1942, 2, 9, 2, 0, 0, 0), oGap(-Offset.hms(10, 30, 0), -Offset.hms(9, 30, 0))), Pair(listOf(1942, 2, 9, 2, 59, 59, 0), oGap(-Offset.hms(10, 30, 0), -Offset.hms(9, 30, 0))), Pair(listOf(1942, 2, 9, 3, 0, 0, 0), oUnambiguous(-Offset.hms(9, 30, 0))), Pair(listOf(1945, 8, 14, 13, 29, 59, 0), oUnambiguous(-Offset.hms(9, 30, 0))), Pair(listOf(1945, 8, 14, 13, 30, 0, 0), oUnambiguous(-Offset.hms(9, 30, 0))), Pair(listOf(1945, 8, 14, 13, 30, 1, 0), oUnambiguous(-Offset.hms(9, 30, 0))), Pair(listOf(1945, 9, 30, 0, 59, 59, 0), oUnambiguous(-Offset.hms(9, 30, 0))), Pair(listOf(1945, 9, 30, 1, 0, 0, 0), oFold(-Offset.hms(9, 30, 0), -Offset.hms(10, 30, 0))), Pair(listOf(1945, 9, 30, 1, 59, 59, 0), oFold(-Offset.hms(9, 30, 0), -Offset.hms(10, 30, 0))), Pair(listOf(1945, 9, 30, 2, 0, 0, 0), oUnambiguous(-Offset.hms(10, 30, 0))), Pair(listOf(1947, 6, 8, 1, 59, 59, 0), oUnambiguous(-Offset.hms(10, 30, 0))), Pair(listOf(1947, 6, 8, 2, 0, 0, 0), oGap(-Offset.hms(10, 30, 0), -offset(10))), Pair(listOf(1947, 6, 8, 2, 29, 59, 0), oGap(-Offset.hms(10, 30, 0), -offset(10))), Pair(listOf(1947, 6, 8, 2, 30, 0, 0), unambiguous(-10)))))
        val db = ConcatenatedTzif.open(ANDROID_CONCATENATED_TZIF).unwrap()
        var (buf1, buf2) = Pair(Vec.new(), Vec.new())
        for ((tzname, datetimesToAmbiguous) in tests) {
            val tz = db.get(tzname, buf1, buf2)!!!!
            for ((datetime, ambiguousKind) in datetimesToAmbiguous) {
                val year = datetime[0]
                val month = datetime[1]
                val day = datetime[2]
                val hour = datetime[3]
                val min = datetime[4]
                val sec = datetime[5]
                val nano = datetime[6]
                val dt = date(year, month, day).at(hour, min, sec, nano)
                val got = tz.toAmbiguousZoned(dt)
                check(got.offset() == ambiguousKind)
            }
        }
    }

    // Copied from src/tz/mod.rs.
    @kotlin.test.Test
    public fun timeZoneTzifToDatetime() {
        val o = { hours: Int -> offset(hours.toByte()) }
        val tests = listOf(Pair("America/New_York", listOf(listOf(Pair(0, 0), o(-5), "EST", listOf(1969, 12, 31, 19, 0, 0, 0)), listOf(Pair(1710052200, 0), o(-5), "EST", listOf(2024, 3, 10, 1, 30, 0, 0)), listOf(Pair(1710053999, 999999999), o(-5), "EST", listOf(2024, 3, 10, 1, 59, 59, 999999999)), listOf(Pair(1710054000, 0), o(-4), "EDT", listOf(2024, 3, 10, 3, 0, 0, 0)), listOf(Pair(1710055800, 0), o(-4), "EDT", listOf(2024, 3, 10, 3, 30, 0, 0)), listOf(Pair(1730610000, 0), o(-4), "EDT", listOf(2024, 11, 3, 1, 0, 0, 0)), listOf(Pair(1730611800, 0), o(-4), "EDT", listOf(2024, 11, 3, 1, 30, 0, 0)), listOf(Pair(1730613599, 999999999), o(-4), "EDT", listOf(2024, 11, 3, 1, 59, 59, 999999999)), listOf(Pair(1730613600, 0), o(-5), "EST", listOf(2024, 11, 3, 1, 0, 0, 0)), listOf(Pair(1730615400, 0), o(-5), "EST", listOf(2024, 11, 3, 1, 30, 0, 0)))), Pair("Australia/Tasmania", listOf(listOf(Pair(0, 0), o(11), "AEDT", listOf(1970, 1, 1, 11, 0, 0, 0)), listOf(Pair(1728142200, 0), o(10), "AEST", listOf(2024, 10, 6, 1, 30, 0, 0)), listOf(Pair(1728143999, 999999999), o(10), "AEST", listOf(2024, 10, 6, 1, 59, 59, 999999999)), listOf(Pair(1728144000, 0), o(11), "AEDT", listOf(2024, 10, 6, 3, 0, 0, 0)), listOf(Pair(1728145800, 0), o(11), "AEDT", listOf(2024, 10, 6, 3, 30, 0, 0)), listOf(Pair(1712415600, 0), o(11), "AEDT", listOf(2024, 4, 7, 2, 0, 0, 0)), listOf(Pair(1712417400, 0), o(11), "AEDT", listOf(2024, 4, 7, 2, 30, 0, 0)), listOf(Pair(1712419199, 999999999), o(11), "AEDT", listOf(2024, 4, 7, 2, 59, 59, 999999999)), listOf(Pair(1712419200, 0), o(10), "AEST", listOf(2024, 4, 7, 2, 0, 0, 0)), listOf(Pair(1712421000, 0), o(10), "AEST", listOf(2024, 4, 7, 2, 30, 0, 0)))), Pair("Pacific/Honolulu", listOf(listOf(Pair(-2334101315, 0), -Offset.hms(10, 31, 26), "LMT", listOf(1896, 1, 13, 11, 59, 59, 0)), listOf(Pair(-2334101314, 0), -Offset.hms(10, 30, 0), "HST", listOf(1896, 1, 13, 12, 1, 26, 0)), listOf(Pair(-2334101313, 0), -Offset.hms(10, 30, 0), "HST", listOf(1896, 1, 13, 12, 1, 27, 0)), listOf(Pair(-1157283001, 0), -Offset.hms(10, 30, 0), "HST", listOf(1933, 4, 30, 1, 59, 59, 0)), listOf(Pair(-1157283000, 0), -Offset.hms(9, 30, 0), "HDT", listOf(1933, 4, 30, 3, 0, 0, 0)), listOf(Pair(-1157282999, 0), -Offset.hms(9, 30, 0), "HDT", listOf(1933, 4, 30, 3, 0, 1, 0)), listOf(Pair(-1155436201, 0), -Offset.hms(9, 30, 0), "HDT", listOf(1933, 5, 21, 11, 59, 59, 0)), listOf(Pair(-1155436200, 0), -Offset.hms(10, 30, 0), "HST", listOf(1933, 5, 21, 11, 0, 0, 0)), listOf(Pair(-1155436199, 0), -Offset.hms(10, 30, 0), "HST", listOf(1933, 5, 21, 11, 0, 1, 0)), listOf(Pair(-880198201, 0), -Offset.hms(10, 30, 0), "HST", listOf(1942, 2, 9, 1, 59, 59, 0)), listOf(Pair(-880198200, 0), -Offset.hms(9, 30, 0), "HWT", listOf(1942, 2, 9, 3, 0, 0, 0)), listOf(Pair(-880198199, 0), -Offset.hms(9, 30, 0), "HWT", listOf(1942, 2, 9, 3, 0, 1, 0)), listOf(Pair(-769395601, 0), -Offset.hms(9, 30, 0), "HWT", listOf(1945, 8, 14, 13, 29, 59, 0)), listOf(Pair(-769395600, 0), -Offset.hms(9, 30, 0), "HPT", listOf(1945, 8, 14, 13, 30, 0, 0)), listOf(Pair(-769395599, 0), -Offset.hms(9, 30, 0), "HPT", listOf(1945, 8, 14, 13, 30, 1, 0)), listOf(Pair(-765376201, 0), -Offset.hms(9, 30, 0), "HPT", listOf(1945, 9, 30, 1, 59, 59, 0)), listOf(Pair(-765376200, 0), -Offset.hms(10, 30, 0), "HST", listOf(1945, 9, 30, 1, 0, 0, 0)), listOf(Pair(-765376199, 0), -Offset.hms(10, 30, 0), "HST", listOf(1945, 9, 30, 1, 0, 1, 0)), listOf(Pair(-712150201, 0), -Offset.hms(10, 30, 0), "HST", listOf(1947, 6, 8, 1, 59, 59, 0)), listOf(Pair(-712150200, 0), -Offset.hms(10, 0, 0), "HST", listOf(1947, 6, 8, 2, 30, 0, 0)), listOf(Pair(-712150199, 0), -Offset.hms(10, 0, 0), "HST", listOf(1947, 6, 8, 2, 30, 1, 0)))), Pair("America/Sitka", listOf(listOf(Pair(0, 0), o(-8), "PST", listOf(1969, 12, 31, 16, 0, 0, 0)), listOf(Pair(-377705023201, 0), Offset.hms(14, 58, 47), "LMT", listOf(-9999, 1, 2, 16, 58, 46, 0)), listOf(Pair(-3225223728, 0), Offset.hms(14, 58, 47), "LMT", listOf(1867, 10, 19, 15, 29, 59, 0)), listOf(Pair(-3225223727, 0), -Offset.hms(9, 1, 13), "LMT", listOf(1867, 10, 18, 15, 30, 0, 0)), listOf(Pair(-3225223726, 0), -Offset.hms(9, 1, 13), "LMT", listOf(1867, 10, 18, 15, 30, 1, 0)))))
        val db = ConcatenatedTzif.open(ANDROID_CONCATENATED_TZIF).unwrap()
        var (buf1, buf2) = Pair(Vec.new(), Vec.new())
        for ((tzname, timestampsToDatetimes) in tests) {
            val tz = db.get(tzname, buf1, buf2)!!!!
            for ((unixSec, unixNano, offset, abbrev, datetime) in timestampsToDatetimes) {
                val year = datetime[0]
                val month = datetime[1]
                val day = datetime[2]
                val hour = datetime[3]
                val min = datetime[4]
                val sec = datetime[5]
                val nano = datetime[6]
                val timestamp = Timestamp.new(unixSec, unixNano).unwrap()
                val info = tz.toOffsetInfo(timestamp)
                check(info.offset() == offset)
                check(info.abbreviation() == abbrev)
                check(info.offset().toDatetime(timestamp) == date(year, month, day).at(hour, min, sec, nano))
            }
        }
    }

    @kotlin.test.Test
    public fun readAllTimeZones() {
        val db = ConcatenatedTzif.open(ANDROID_CONCATENATED_TZIF).unwrap()
        val available = db.available(Vec.new<UByte>()).unwrap()
        var (buf1, buf2) = Pair(Vec.new(), Vec.new())
        for (tzname in ArrayDeque(available.asSlice())) {
            val tz = db.get(tzname, buf1, buf2)!!!!
            check(tzname == tz.ianaName()!!)
        }
    }

    @kotlin.test.Test
    public fun availableLen() {
        val db = ConcatenatedTzif.open(ANDROID_CONCATENATED_TZIF).unwrap()
        val available = db.available(Vec.new<UByte>()).unwrap()
        check(596 == available.len())
        for (window in available.windows(2)) {
            val (x1, x2) = Pair(window[0], window[1])
            check(x1 < x2) { "$x1 is not less than $x2" }
        }
    }
}
