// port-lint: source fmt/strtime/parse.rs
package io.github.kotlinmania.jiff.fmt.strtime.parse

import io.github.kotlinmania.jiff.civil.weekday.Weekday
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.fmt.strtime.BrokenDownTime
import io.github.kotlinmania.jiff.fmt.strtime.Extension
import io.github.kotlinmania.jiff.fmt.strtime.Flag
import io.github.kotlinmania.jiff.fmt.strtime.Meridiem
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.util.escape.Bytes
import io.github.kotlinmania.jiff.util.parse.fraction
import io.github.kotlinmania.jiff.util.parse.i64
import io.github.kotlinmania.jiff.util.parse.slicer
import io.github.kotlinmania.jiff.util.parse.split
import io.github.kotlinmania.jiff.util.rangeint.Ri8
import io.github.kotlinmania.jiff.util.t.C
import io.github.kotlinmania.jiff.util.t.Day
import io.github.kotlinmania.jiff.util.t.DayOfYear
import io.github.kotlinmania.jiff.util.t.Hour
import io.github.kotlinmania.jiff.util.t.ISOWeek
import io.github.kotlinmania.jiff.util.t.ISOYear
import io.github.kotlinmania.jiff.util.t.Minute
import io.github.kotlinmania.jiff.util.t.Month
import io.github.kotlinmania.jiff.util.t.Second
import io.github.kotlinmania.jiff.util.t.Sign
import io.github.kotlinmania.jiff.util.t.SpanZoneOffset
import io.github.kotlinmania.jiff.util.t.SubsecNanosecond
import io.github.kotlinmania.jiff.util.t.WeekNum
import io.github.kotlinmania.jiff.util.t.Year
import io.github.kotlinmania.rustlang.core.char.methods.isAsciiDigit
import io.github.kotlinmania.rustlang.core.char.methods.isAsciiWhitespace
import io.github.kotlinmania.rustlang.core.char.methods.toAsciiLowercase
import io.github.kotlinmania.rustlang.core.cmp.max
import io.github.kotlinmania.rustlang.core.convert.num.from
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.num.checkedMul
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.slice.splitAt
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.core.str.splitAt

public typealias Hour12 = Ri8

public typealias Year2Digit = Ri8

// Custom offset value ranges. They're the same as what we use for `Offset`,
// but always positive since parsing proceeds by getting the absolute value
// and then applying the sign.
public typealias ParsedOffsetHours = Ri8

public typealias ParsedOffsetMinutes = Ri8

public typealias ParsedOffsetSeconds = Ri8

public open class Parser(
    public var fmt: List<UByte>,
    public var inp: List<UByte>,
    public var tm: BrokenDownTime,
) {
    public open fun parse(): Result<Unit, Error> {
        while (!this.fmt.isEmpty()) {
            if (this.f() != 37u.toUByte()) {
                when (val tryResult = this.parseLiteral()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                continue
            }
            if (!this.bumpFmt()) {
                return Result.Err<Unit, Error>(err("invalid format string, expected byte after '%', but found end of format string"))
            }
            // We don't check this for `%.` since that currently always
            // must lead to `%.f` which can actually parse the empty string!
            if (this.inp.isEmpty() && this.f() != 46u.toUByte()) {
                return Result.Err<Unit, Error>(err("expected non-empty input for directive %{directive}, but found end of input", directive = io.github.kotlinmania.jiff.util.escape.Byte(this.f())))
            }
            // Parse extensions like padding/case options and padding width.
            val ext = when (val tryResult = this.parseExtension()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            when (val matchVal = this.f()) {
                37u.toUByte() -> when (val tryResult = this.parsePercent().context("%% failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                65u.toUByte() -> when (val tryResult = this.parseWeekdayFull().context("%A failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                97u.toUByte() -> when (val tryResult = this.parseWeekdayAbbrev().context("%a failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                66u.toUByte() -> when (val tryResult = this.parseMonthNameFull().context("%B failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                98u.toUByte() -> when (val tryResult = this.parseMonthNameAbbrev().context("%b failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                67u.toUByte() -> when (val tryResult = this.parseCentury(ext).context("%C failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                68u.toUByte() -> when (val tryResult = this.parseAmericanDate().context("%D failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                100u.toUByte() -> when (val tryResult = this.parseDay(ext).context("%d failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                101u.toUByte() -> when (val tryResult = this.parseDay(ext).context("%e failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                70u.toUByte() -> when (val tryResult = this.parseIsoDate().context("%F failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                102u.toUByte() -> when (val tryResult = this.parseFractional(ext).context("%f failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                71u.toUByte() -> when (val tryResult = this.parseIsoWeekYear(ext).context("%G failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                103u.toUByte() -> when (val tryResult = this.parseIsoWeekYear2(ext).context("%g failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                72u.toUByte() -> when (val tryResult = this.parseHour24(ext).context("%H failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                104u.toUByte() -> when (val tryResult = this.parseMonthNameAbbrev().context("%h failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                73u.toUByte() -> when (val tryResult = this.parseHour12(ext).context("%I failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                106u.toUByte() -> when (val tryResult = this.parseDayOfYear(ext).context("%j failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                107u.toUByte() -> when (val tryResult = this.parseHour24(ext).context("%k failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                108u.toUByte() -> when (val tryResult = this.parseHour12(ext).context("%l failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                77u.toUByte() -> when (val tryResult = this.parseMinute(ext).context("%M failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                109u.toUByte() -> when (val tryResult = this.parseMonth(ext).context("%m failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                110u.toUByte() -> when (val tryResult = this.parseWhitespace().context("%n failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                80u.toUByte() -> when (val tryResult = this.parseAmpm().context("%P failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                112u.toUByte() -> when (val tryResult = this.parseAmpm().context("%p failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                81u.toUByte() -> when (val tryResult = this.parseIanaNocolon().context("%Q failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                82u.toUByte() -> when (val tryResult = this.parseClockNosecs().context("%R failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                83u.toUByte() -> when (val tryResult = this.parseSecond(ext).context("%S failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                115u.toUByte() -> when (val tryResult = this.parseTimestamp(ext).context("%s failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                84u.toUByte() -> when (val tryResult = this.parseClockSecs().context("%T failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                116u.toUByte() -> when (val tryResult = this.parseWhitespace().context("%t failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                85u.toUByte() -> when (val tryResult = this.parseWeekSun(ext).context("%U failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                117u.toUByte() -> when (val tryResult = this.parseWeekdayMon(ext).context("%u failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                86u.toUByte() -> when (val tryResult = this.parseWeekIso(ext).context("%V failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                87u.toUByte() -> when (val tryResult = this.parseWeekMon(ext).context("%W failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                119u.toUByte() -> when (val tryResult = this.parseWeekdaySun(ext).context("%w failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                89u.toUByte() -> when (val tryResult = this.parseYear(ext).context("%Y failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                121u.toUByte() -> when (val tryResult = this.parseYear2(ext).context("%y failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                122u.toUByte() -> when (val tryResult = this.parseOffsetNocolon().context("%z failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                58u.toUByte() -> {
                    if (!this.bumpFmt()) {
                        return Result.Err<Unit, Error>(err("invalid format string, expected directive after '%:'"))
                    }
                    when (val matchVal1 = this.f()) {
                        81u.toUByte() -> {
                            when (val tryResult = this.parseIanaColon().context("%:Q failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                        }
                        122u.toUByte() -> {
                            when (val tryResult = this.parseOffsetColon().context("%:z failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                        }
                        else -> {
                            val unk = matchVal1
                            return Result.Err<Unit, Error>(err("found unrecognized directive %{unk} following %:", unk = io.github.kotlinmania.jiff.util.escape.Byte(unk)))
                        }
                    }
                }
                90u.toUByte() -> {
                    return Result.Err<Unit, Error>(err("cannot parse time zone abbreviations"))
                }
                46u.toUByte() -> {
                    if (!this.bumpFmt()) {
                        return Result.Err<Unit, Error>(err("invalid format string, expected directive after '%.'"))
                    }
                    // Skip over any precision settings that might be here.
                    // This is a specific special format supported by `%.f`.
                    val (width, fmt) = when (val tryResult = Extension.parseWidth(this.fmt)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                    val ext1 = ext.copy(width = width)
                    this.fmt = fmt
                    when (val matchVal2 = this.f()) {
                        102u.toUByte() -> when (val tryResult = this.parseDotFractional(ext1).context("%.f failed")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                        else -> {
                            val unk1 = matchVal2
                            return Result.Err<Unit, Error>(err("found unrecognized directive %{unk} following %.", unk1 = io.github.kotlinmania.jiff.util.escape.Byte(unk1)))
                        }
                    }
                }
                else -> {
                    val unk2 = matchVal
                    return Result.Err<Unit, Error>(err("found unrecognized directive %{unk}", unk2 = io.github.kotlinmania.jiff.util.escape.Byte(unk2)))
                }
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Returns the byte at the current position of the format string.
     *
     * # Panics
     *
     * This panics when the entire format string has been consumed.
     */
    public open fun f(): UByte = this.fmt[0]

    /**
     * Returns the byte at the current position of the input string.
     *
     * # Panics
     *
     * This panics when the entire input string has been consumed.
     */
    public open fun i(): UByte = this.inp[0]

    /**
     * Bumps the position of the format string.
     *
     * This returns true in precisely the cases where `self.f()` will not
     * panic. i.e., When the end of the format string hasn't been reached yet.
     */
    public open fun bumpFmt(): Boolean {
        this.fmt = ((this.fmt).subList(1, (this.fmt).size))
        return !this.fmt.isEmpty()
    }

    /**
     * Bumps the position of the input string.
     *
     * This returns true in precisely the cases where `self.i()` will not
     * panic. i.e., When the end of the input string hasn't been reached yet.
     */
    public open fun bumpInput(): Boolean {
        this.inp = ((this.inp).subList(1, (this.inp).size))
        return !this.inp.isEmpty()
    }

    /**
     * Parses optional extensions before a specifier directive. That is, right
     * after the `%`. If any extensions are parsed, the parser is bumped
     * to the next byte. (If no next byte exists, then an error is returned.)
     */
    public open fun parseExtension(): Result<Extension, Error> {
        val (flag, fmt) = when (val tryResult = Extension.parseFlag(this.fmt)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Extension, Error>(tryResult.errValue()) }
        val (width, fmt1) = when (val tryResult = Extension.parseWidth(fmt)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Extension, Error>(tryResult.errValue()) }
        this.fmt = fmt1
        return Result.Ok<Extension, Error>(Extension(flag = flag, width = width))
    }

    // We write out a parsing routine for each directive below. Each parsing
    // routine assumes that the parser is positioned immediately after the
    // `%` for the current directive, and that there is at least one unconsumed
    // byte in the input.

    /**
     * Parses a literal from the input that matches the current byte in the
     * format string.
     *
     * This may consume multiple bytes from the input, for example, a single
     * whitespace byte in the format string can match zero or more whitespace
     * in the input.
     */
    public open fun parseLiteral(): Result<Unit, Error> {
        if (this.f().isAsciiWhitespace()) {
            if (!this.inp.isEmpty()) {
                while (this.i().isAsciiWhitespace() && this.bumpInput()) {}
            }
        } else if (this.inp.isEmpty()) {
            return Result.Err<Unit, Error>(err("expected to match literal byte {byte:?} from format string, but found end of input", byte = io.github.kotlinmania.jiff.util.escape.Byte(this.fmt[0])))
        } else if (this.f() != this.i()) {
            return Result.Err<Unit, Error>(err("expected to match literal byte {expect:?} from format string, but found byte {found:?} in input", expect = io.github.kotlinmania.jiff.util.escape.Byte(this.f()), found = io.github.kotlinmania.jiff.util.escape.Byte(this.i())))
        } else {
            this.bumpInput()
        }
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses an arbitrary (zero or more) amount ASCII whitespace.
     *
     * This is for `% n` and `% t`.
     */
    public open fun parseWhitespace(): Result<Unit, Error> {
        if (!this.inp.isEmpty()) {
            while (this.i().isAsciiWhitespace() && this.bumpInput()) {}
        }
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses a literal '%' from the input.
     */
    public open fun parsePercent(): Result<Unit, Error> {
        if (this.i() != 37u.toUByte()) {
            return Result.Err<Unit, Error>(err("expected '%' due to '%%' in format string, but found {byte:?} in input", byte = io.github.kotlinmania.jiff.util.escape.Byte(this.inp[0])))
        }
        this.bumpFmt()
        this.bumpInput()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses `% D`, which is equivalent to `% m / % d / % y`.
     */
    public open fun parseAmericanDate(): Result<Unit, Error> {
        val p = Parser(fmt = "%m/%d/%y".encodeToByteArray().map { it.toUByte() }, inp = this.inp, tm = this.tm)
        when (val tryResult = p.parse()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = p.inp
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parse `% p`, which indicates whether the time is AM or PM.
     *
     * This is generally only useful with `% I`. If, say, `% H` is used, then
     * the AM/PM moniker will be validated, but it doesn't actually influence
     * the clock time.
     */
    public open fun parseAmpm(): Result<Unit, Error> {
        val (index, inp) = when (val tryResult = parseAmpm(this.inp)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        this.tm.meridiem = when (index) {
            0 -> Meridiem.AM
            1 -> Meridiem.PM
            // OK because 0 <= index <= 1.
            else -> {
                val index1 = index
                error("unknown AM/PM index $index")
            }
        }
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses `% T`, which is equivalent to `% H: % M: % S`.
     */
    public open fun parseClockSecs(): Result<Unit, Error> {
        val p = Parser(fmt = "%H:%M:%S".encodeToByteArray().map { it.toUByte() }, inp = this.inp, tm = this.tm)
        when (val tryResult = p.parse()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = p.inp
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses `% R`, which is equivalent to `% H: % M`.
     */
    public open fun parseClockNosecs(): Result<Unit, Error> {
        val p = Parser(fmt = "%H:%M".encodeToByteArray().map { it.toUByte() }, inp = this.inp, tm = this.tm)
        when (val tryResult = p.parse()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = p.inp
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses `% d` and `% e`, which is equivalent to the day of the month.
     *
     * We merely require that it is in the range 1-31 here.
     */
    public open fun parseDay(ext: Extension): Result<Unit, Error> {
        val (day, inp) = when (val tryResult = ext.parseNumber(2, Flag.PadZero, this.inp).context("failed to parse day")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        val day1 = when (val tryResult = Day.tryNew("day", day).context("day number is invalid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.tm.day = day1
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses `% j`, which is equivalent to the day of the year.
     *
     * We merely require that it is in the range 1-366 here.
     */
    public open fun parseDayOfYear(ext: Extension): Result<Unit, Error> {
        val (day, inp) = when (val tryResult = ext.parseNumber(3, Flag.PadZero, this.inp).context("failed to parse day of year")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        val day1 = when (val tryResult = DayOfYear.tryNew("day-of-year", day).context("day of year number is invalid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.tm.dayOfYear = day1
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses `% H`, which is equivalent to the hour.
     */
    public open fun parseHour24(ext: Extension): Result<Unit, Error> {
        val (hour, inp) = when (val tryResult = ext.parseNumber(2, Flag.PadZero, this.inp).context("failed to parse hour")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        val hour1 = when (val tryResult = Hour.tryNew("hour", hour).context("hour number is invalid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.tm.hour = hour1
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses `% I`, which is equivalent to the hour on a 12-hour clock.
     */
    public open fun parseHour12(ext: Extension): Result<Unit, Error> {
        val (hour, inp) = when (val tryResult = ext.parseNumber(2, Flag.PadZero, this.inp).context("failed to parse hour")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        val hour1 = when (val tryResult = Ri8.tryNew("hour", hour).context("hour number is invalid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.tm.hour = Hour.rfrom(hour1)
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses `% F`, which is equivalent to `% Y - % m - % d`.
     */
    public open fun parseIsoDate(): Result<Unit, Error> {
        val p = Parser(fmt = "%Y-%m-%d".encodeToByteArray().map { it.toUByte() }, inp = this.inp, tm = this.tm)
        when (val tryResult = p.parse()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = p.inp
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses `% M`, which is equivalent to the minute.
     */
    public open fun parseMinute(ext: Extension): Result<Unit, Error> {
        val (minute, inp) = when (val tryResult = ext.parseNumber(2, Flag.PadZero, this.inp).context("failed to parse minute")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        val minute1 = when (val tryResult = Minute.tryNew("minute", minute).context("minute number is invalid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.tm.minute = minute1
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parse `% Q`, which is the IANA time zone identifier or an offset without
     * colons.
     */
    public open fun parseIanaNocolon(): Result<Unit, Error> {
        return run {
            if (!this.inp.isEmpty() &&
                when (this.inp[0]) {
                    43u.toUByte(), 45u.toUByte() -> true
                    else -> false
                }) {
                return this.parseOffsetNocolon()
            }
            val (iana, inp) = when (val tryResult = parseIana(this.inp)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            this.inp = inp
            this.tm.iana = iana.toString()
            this.bumpFmt()
            Result.Ok<Unit, Error>(Unit)
        }
    }

    /**
     * Parse `%: Q`, which is the IANA time zone identifier or an offset with
     * colons.
     */
    public open fun parseIanaColon(): Result<Unit, Error> {
        return run {
            if (!this.inp.isEmpty() &&
                when (this.inp[0]) {
                    43u.toUByte(), 45u.toUByte() -> true
                    else -> false
                }) {
                return this.parseOffsetColon()
            }
            val (iana, inp) = when (val tryResult = parseIana(this.inp)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            this.inp = inp
            this.tm.iana = iana.toString()
            this.bumpFmt()
            Result.Ok<Unit, Error>(Unit)
        }
    }

    /**
     * Parse `% z`, which is a time zone offset without colons.
     */
    public open fun parseOffsetNocolon(): Result<Unit, Error> {
        val (sign, inp) = when (val tryResult = parseRequiredSign(this.inp).context("sign is required for time zone offset")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        val (hhmm, inp1) =
            when (val tryResult = split(inp, 4).okOrElse({
                err("expected at least 4 digits for time zone offset after sign, but found only {len} bytes remaining", len = inp.len())
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        val hh =
            when (val tryResult = i64(hhmm[0 until 2]).withContext({
                err("failed to parse hours from time zone offset {hhmm}", hhmm = Bytes(hhmm))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        val hh1 = when (val tryResult = Ri8.tryNew("zone-offset-hours", hh).context("time zone offset hours are not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        val hh2 = SpanZoneOffset.rfrom(hh1)
        val mm =
            when (val tryResult = i64(hhmm[2 until 4]).withContext({
                err("failed to parse minutes from time zone offset {hhmm}", hhmm = Bytes(hhmm))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        val mm1 = when (val tryResult = Ri8.tryNew("zone-offset-minutes", mm).context("time zone offset minutes are not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        val mm2 = SpanZoneOffset.rfrom(mm1)
        val (ss3, inp3) =
            if (inp1.len() < 2 || !inp1[0 until 2].all(UByte::isAsciiDigit)) {
                Pair(SpanZoneOffset.N(0), inp1)
            } else {
                val (ss, inp2) = split(inp1, 2).unwrap()
                val ss1 =
                    when (val tryResult = i64(ss).withContext({
                        err("failed to parse seconds from time zone offset {ss}", ss = Bytes(ss))
                    })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                val ss2 = when (val tryResult = Ri8.tryNew("zone-offset-seconds", ss1).context("time zone offset seconds are not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                if (inp2.startsWith(".".encodeToByteArray())) {
                    // I suppose we could parse them and then round, but meh...
                    // (At time of writing, the precision of tz.Offset is
                    // seconds. If that improves to nanoseconds, then yes, let's
                    // parse fractional seconds here.)
                    return Result.Err<Unit, Error>(err("parsing fractional seconds in time zone offset is not supported"))
                }
                Pair(SpanZoneOffset.rfrom(ss2), inp2)
            }
        val seconds = hh2 * C(3600) + mm2 * C(60) + ss3
        val offset = Offset.fromSecondsRanged(seconds * sign)
        this.tm.offset = offset
        this.inp = inp3
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parse `%: z`, which is a time zone offset with colons.
     */
    public open fun parseOffsetColon(): Result<Unit, Error> {
        val (sign, inp) = when (val tryResult = parseRequiredSign(this.inp).context("sign is required for time zone offset")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        val (hhmm, inp1) =
            when (val tryResult = split(inp, 5).okOrElse({
                err("expected at least HH:MM digits for time zone offset after sign, but found only {len} bytes remaining", len = inp.len())
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        if (hhmm[2] != 58u.toUByte()) {
            return Result.Err<Unit, Error>(err("expected colon after between HH and MM in time zone offset, but found {found:?} instead", found = io.github.kotlinmania.jiff.util.escape.Byte(hhmm[2])))
        }
        val hh =
            when (val tryResult = i64(hhmm[0 until 2]).withContext({
                err("failed to parse hours from time zone offset {hhmm}", hhmm = Bytes(hhmm))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        val hh1 = when (val tryResult = Ri8.tryNew("zone-offset-hours", hh).context("time zone offset hours are not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        val hh2 = SpanZoneOffset.rfrom(hh1)
        val mm =
            when (val tryResult = i64(hhmm[3 until 5]).withContext({
                err("failed to parse minutes from time zone offset {hhmm}", hhmm = Bytes(hhmm))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        val mm1 = when (val tryResult = Ri8.tryNew("zone-offset-minutes", mm).context("time zone offset minutes are not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        val mm2 = SpanZoneOffset.rfrom(mm1)
        val (ss3, inp3) =
            if (inp1.len() < 3 || inp1[0] != 58u.toUByte() || !inp1[1 until 3].all(UByte::isAsciiDigit)) {
                Pair(SpanZoneOffset.N(0), inp1)
            } else {
                val (ss, inp2) = split(inp1[1 until inp1.size], 2).unwrap()
                val ss1 =
                    when (val tryResult = i64(ss).withContext({
                        err("failed to parse seconds from time zone offset {ss}", ss = Bytes(ss))
                    })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                val ss2 = when (val tryResult = Ri8.tryNew("zone-offset-seconds", ss1).context("time zone offset seconds are not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                if (inp2.startsWith(".".encodeToByteArray())) {
                    // I suppose we could parse them and then round, but meh...
                    // (At time of writing, the precision of tz.Offset is
                    // seconds. If that improves to nanoseconds, then yes, let's
                    // parse fractional seconds here.)
                    return Result.Err<Unit, Error>(err("parsing fractional seconds in time zone offset is not supported"))
                }
                Pair(SpanZoneOffset.rfrom(ss2), inp2)
            }
        val seconds = hh2 * C(3600) + mm2 * C(60) + ss3
        val offset = Offset.fromSecondsRanged(seconds * sign)
        this.tm.offset = offset
        this.inp = inp3
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses `% S`, which is equivalent to the second.
     */
    public open fun parseSecond(ext: Extension): Result<Unit, Error> {
        var (second, inp) = when (val tryResult = ext.parseNumber(2, Flag.PadZero, this.inp).context("failed to parse second")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        // As with other parses in Jiff, and like Temporal,
        // we constrain `60` seconds to `59` because we don't
        // support leap seconds.
        if (second == 60) {
            second = 59
        }
        val second1 = when (val tryResult = Second.tryNew("second", second).context("second number is invalid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.tm.second = second1
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses `% s`, which is equivalent to a Unix timestamp.
     */
    public open fun parseTimestamp(ext: Extension): Result<Unit, Error> {
        val (sign, inp) = parseOptionalSign(this.inp)
        val (timestamp, inp1) = when (val tryResult = ext.parseNumber(19, Flag.PadSpace, inp).context("failed to parse Unix timestamp (in seconds)")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        // I believe this error case is actually impossible. Since `timestamp`
        // is guaranteed to be positive, and negating any positive `Long` will
        // always result in a valid `Long`.
        val timestamp1 = when (val tryResult = (timestamp.checkedMul(sign)?.let { Result.Ok<Unit, Error>(it) } ?: Result.Err<Unit, Error>(err("parsed Unix timestamp `{timestamp}` with a leading `-` sign, which causes overflow")))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        val timestamp2 =
            when (val tryResult = Timestamp.fromSecond(timestamp1).withContext({
                err("parsed Unix timestamp `{timestamp}`, but out of range of valid Jiff `Timestamp`")
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp1
        // This is basically just repeating the
        // `From<Timestamp> for BrokenDownTime`
        // trait implementation.
        val dt = Offset.UTC.toDatetime(timestamp2)
        val (d, t) = Pair(dt.date(), dt.time())
        this.tm.offset = Offset.UTC
        this.tm.year = d.yearRanged()
        this.tm.month = d.monthRanged()
        this.tm.day = d.dayRanged()
        this.tm.hour = t.hourRanged()
        this.tm.minute = t.minuteRanged()
        this.tm.second = t.secondRanged()
        this.tm.subsec = t.subsecNanosecondRanged()
        this.tm.meridiem = Meridiem.from(t)
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses `% f`, which is equivalent to a fractional second up to
     * nanosecond precision. This must always parse at least one decimal digit
     * and does not parse any leading dot.
     *
     * At present, we don't use any flags/width/precision settings to
     * influence parsing. That is, `% 3f` will parse the fractional component
     * in `0.123456789`.
     */
    public open fun parseFractional(ext: Extension): Result<Unit, Error> {
        val mkdigits = slicer(this.inp)
        while (mkdigits(this.inp).len() < 9 && (this.inp.first()?.let(UByte::isAsciiDigit) ?: false)) {
            this.inp = ((this.inp).subList(1, (this.inp).size))
        }
        val digits = mkdigits(this.inp)
        if (digits.isEmpty()) {
            return Result.Err<Unit, Error>(err("expected at least one fractional decimal digit, but did not find any"))
        }
        // I believe this error can never happen, since we know we have no more
        // than 9 ASCII digits. Any sequence of 9 ASCII digits can be parsed
        // into an `Long`.
        val nanoseconds =
            when (val tryResult = fraction(digits, 9).mapErr({ err ->
                err("failed to parse {digits:?} as fractional second component (up to 9 digits, nanosecond precision): {err}", digits = Bytes(digits))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        // I believe this is also impossible to fail, since the maximal
        // fractional nanosecond is 999_999_999, and which also corresponds
        // to the maximal expressible number with 9 ASCII digits. So every
        // possible expressible value here is in range.
        val nanoseconds1 = when (val tryResult = SubsecNanosecond.tryNew("nanoseconds", nanoseconds).mapErr({ err -> err("fractional nanoseconds are not valid: {err}") })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.tm.subsec = nanoseconds1
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses `% f`, which is equivalent to a dot followed by a fractional
     * second up to nanosecond precision. Note that if there is no leading
     * dot, then this successfully parses the empty string.
     */
    public open fun parseDotFractional(ext: Extension): Result<Unit, Error> {
        if (!this.inp.startsWith(".".encodeToByteArray())) {
            this.bumpFmt()
            return Result.Ok<Unit, Error>(Unit)
        }
        this.inp = ((this.inp).subList(1, (this.inp).size))
        return this.parseFractional(ext)
    }

    /**
     * Parses `% m`, which is equivalent to the month.
     */
    public open fun parseMonth(ext: Extension): Result<Unit, Error> {
        val (month, inp) = when (val tryResult = ext.parseNumber(2, Flag.PadZero, this.inp).context("failed to parse month")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        val month1 = when (val tryResult = Month.tryNew("month", month).context("month number is invalid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.tm.month = month1
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parse `% b` or `% h`, which is an abbreviated month name.
     */
    public open fun parseMonthNameAbbrev(): Result<Unit, Error> {
        val (index, inp) = when (val tryResult = parseMonthNameAbbrev(this.inp)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        // Both are OK because 0 <= index <= 11.
        val index1 = Byte.tryFrom(index).unwrap()
        this.tm.month = Month.new(index1 + 1).unwrap()
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parse `% B`, which is a full month name.
     */
    public open fun parseMonthNameFull(): Result<Unit, Error> {
        val CHOICES: List<List<UByte>> = listOf("January".encodeToByteArray().map { it.toUByte() }, "February".encodeToByteArray().map { it.toUByte() }, "March".encodeToByteArray().map { it.toUByte() }, "April".encodeToByteArray().map { it.toUByte() }, "May".encodeToByteArray().map { it.toUByte() }, "June".encodeToByteArray().map { it.toUByte() }, "July".encodeToByteArray().map { it.toUByte() }, "August".encodeToByteArray().map { it.toUByte() }, "September".encodeToByteArray().map { it.toUByte() }, "October".encodeToByteArray().map { it.toUByte() }, "November".encodeToByteArray().map { it.toUByte() }, "December".encodeToByteArray().map { it.toUByte() })
        val (index, inp) = when (val tryResult = parseChoice(this.inp, CHOICES).context("unrecognized month name")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        // Both are OK because 0 <= index <= 11.
        val index1 = Byte.tryFrom(index).unwrap()
        this.tm.month = Month.new(index1 + 1).unwrap()
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parse `% a`, which is an abbreviated weekday.
     */
    public open fun parseWeekdayAbbrev(): Result<Unit, Error> {
        val (index, inp) = when (val tryResult = parseWeekdayAbbrev(this.inp)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        // Both are OK because 0 <= index <= 6.
        val index1 = Byte.tryFrom(index).unwrap()
        this.tm.weekday = Weekday.fromSundayZeroOffset(index1).unwrap()
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parse `% A`, which is a full weekday name.
     */
    public open fun parseWeekdayFull(): Result<Unit, Error> {
        val CHOICES: List<List<UByte>> = listOf("Sunday".encodeToByteArray().map { it.toUByte() }, "Monday".encodeToByteArray().map { it.toUByte() }, "Tueday".encodeToByteArray().map { it.toUByte() }, "Wednesday".encodeToByteArray().map { it.toUByte() }, "Thursday".encodeToByteArray().map { it.toUByte() }, "Friday".encodeToByteArray().map { it.toUByte() }, "Saturday".encodeToByteArray().map { it.toUByte() })
        val (index, inp) = when (val tryResult = parseChoice(this.inp, CHOICES).context("unrecognized weekday abbreviation")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        // Both are OK because 0 <= index <= 6.
        val index1 = Byte.tryFrom(index).unwrap()
        this.tm.weekday = Weekday.fromSundayZeroOffset(index1).unwrap()
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parse `% u`, which is a weekday number with Monday being `1` and
     * Sunday being `7`.
     */
    public open fun parseWeekdayMon(ext: Extension): Result<Unit, Error> {
        val (weekday, inp) = when (val tryResult = ext.parseNumber(1, Flag.NoPad, this.inp).context("failed to parse weekday number")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        val weekday1 =
            when (val tryResult = Byte.tryFrom(weekday).mapErr({
                err("parsed weekday number `{weekday}` is invalid")
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        val weekday2 = when (val tryResult = Weekday.fromMondayOneOffset(weekday1).context("weekday number is invalid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.tm.weekday = weekday2
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parse `% w`, which is a weekday number with Sunday being `0`.
     */
    public open fun parseWeekdaySun(ext: Extension): Result<Unit, Error> {
        val (weekday, inp) = when (val tryResult = ext.parseNumber(1, Flag.NoPad, this.inp).context("failed to parse weekday number")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        val weekday1 =
            when (val tryResult = Byte.tryFrom(weekday).mapErr({
                err("parsed weekday number `{weekday}` is invalid")
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        val weekday2 = when (val tryResult = Weekday.fromSundayZeroOffset(weekday1).context("weekday number is invalid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.tm.weekday = weekday2
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parse `% U`, which is a week number with Sunday being the first day
     * in the first week numbered `01`.
     */
    public open fun parseWeekSun(ext: Extension): Result<Unit, Error> {
        val (week, inp) = when (val tryResult = ext.parseNumber(2, Flag.PadZero, this.inp).context("failed to parse Sunday-based week number")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        val week1 = when (val tryResult = WeekNum.tryNew("week", week).context("Sunday-based week number is invalid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.tm.weekSun = week1
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parse `% V`, which is an ISO 8601 week number.
     */
    public open fun parseWeekIso(ext: Extension): Result<Unit, Error> {
        val (week, inp) = when (val tryResult = ext.parseNumber(2, Flag.PadZero, this.inp).context("failed to parse ISO 8601 week number")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        val week1 = when (val tryResult = ISOWeek.tryNew("week", week).context("ISO 8601 week number is invalid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.tm.isoWeek = week1
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parse `% W`, which is a week number with Monday being the first day
     * in the first week numbered `01`.
     */
    public open fun parseWeekMon(ext: Extension): Result<Unit, Error> {
        val (week, inp) = when (val tryResult = ext.parseNumber(2, Flag.PadZero, this.inp).context("failed to parse Monday-based week number")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        val week1 = when (val tryResult = WeekNum.tryNew("week", week).context("Monday-based week number is invalid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.tm.weekMon = week1
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses `% Y`, which we permit to be any year, including a negative year.
     */
    public open fun parseYear(ext: Extension): Result<Unit, Error> {
        val (sign, inp) = parseOptionalSign(this.inp)
        val (year, inp1) = when (val tryResult = ext.parseNumber(4, Flag.PadZero, inp).context("failed to parse year")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp1
        // OK because sign==(1,-1) and year can't be bigger than 4 digits
        // so overflow isn't possible.
        val year1 = sign.checkedMul(year)!!
        val year2 = when (val tryResult = Year.tryNew("year", year1).context("year number is invalid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.tm.year = year2
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses `% y`, which is equivalent to a 2-digit year.
     *
     * The numbers 69-99 refer to 1969-1999, while 00-68 refer to 2000-2068.
     */
    public open fun parseYear2(ext: Extension): Result<Unit, Error> {
        val (year, inp) = when (val tryResult = ext.parseNumber(2, Flag.PadZero, this.inp).context("failed to parse 2-digit year")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        val year1 = when (val tryResult = Ri8.tryNew("year (2 digits)", year).context("year number is invalid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        var year2 = Year.rfrom(year1)
        if (year2 <= 68) {
            year2 += C(2000)
        } else {
            year2 += C(1900)
        }
        this.tm.year = year2
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses `% C`, which we permit to just be a century, including a negative
     * century.
     */
    public open fun parseCentury(ext: Extension): Result<Unit, Error> {
        val (sign, inp) = parseOptionalSign(this.inp)
        val (century, inp1) = when (val tryResult = ext.parseNumber(2, Flag.NoPad, inp).context("failed to parse century")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp1
        // OK because sign==(1,-1) and century can't be bigger than 2 digits
        // so overflow isn't possible.
        val century1 = sign.checkedMul(century)!!
        // Similarly, we have 64-bit integers here. Two digits multiplied by
        // 100 will never overflow.
        val year = century1.checkedMul(100)!!
        // I believe the error condition here is impossible.
        val year1 = when (val tryResult = Year.tryNew("year", year).context("year number (from century) is invalid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.tm.year = year1
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses `% G`, which we permit to be any year, including a negative year.
     */
    public open fun parseIsoWeekYear(ext: Extension): Result<Unit, Error> {
        val (sign, inp) = parseOptionalSign(this.inp)
        val (year, inp1) = when (val tryResult = ext.parseNumber(4, Flag.PadZero, inp).context("failed to parse ISO 8601 week-based year")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp1
        // OK because sign==(1,-1) and year can't be bigger than 4 digits
        // so overflow isn't possible.
        val year1 = sign.checkedMul(year)!!
        val year2 = when (val tryResult = ISOYear.tryNew("year", year1).context("ISO 8601 week-based year number is invalid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.tm.isoWeekYear = year2
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parses `% g`, which is equivalent to a 2-digit ISO 8601 week-based year.
     *
     * The numbers 69-99 refer to 1969-1999, while 00-68 refer to 2000-2068.
     */
    public open fun parseIsoWeekYear2(ext: Extension): Result<Unit, Error> {
        val (year, inp) = when (val tryResult = ext.parseNumber(2, Flag.PadZero, this.inp).context("failed to parse 2-digit ISO 8601 week-based year")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        this.inp = inp
        val year1 = when (val tryResult = Ri8.tryNew("year (2 digits)", year).context("ISO 8601 week-based year number is invalid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        var year2 = ISOYear.rfrom(year1)
        if (year2 <= 68) {
            year2 += C(2000)
        } else {
            year2 += C(1900)
        }
        this.tm.isoWeekYear = year2
        this.bumpFmt()
        return Result.Ok<Unit, Error>(Unit)
    }

    public companion object
}

/**
 * Parse an integer with the given default padding and flag settings.
 *
 * The default padding is usually 2 (4 for %Y) and the default flag is
 * usually Flag.PadZero (there are no cases where the default flag is
 * different at time of writing). But both the padding and the flag can be
 * overridden by the settings on this extension.
 *
 * Generally speaking, parsing ignores everything in an extension except
 * for padding. When padding is set, then parsing will limit itself to a
 * number of digits equal to the greater of the default padding size or
 * the configured padding size. This permits `% Y % m % d` to parse `20240730`
 * successfully, for example.
 *
 * The remaining input is returned. This returns an error if the given
 * input is empty.
 */
public fun Extension.parseNumber(defaultPadWidth: Int, defaultFlag: Flag, inp: List<UByte>): Result<Pair<Long, List<UByte>>, Error> {
    var inp1 = inp
    val flag = this.flag.unwrapOr(defaultFlag)
    val zeroPadWidth =
        when (flag) {
            Flag.PadSpace, Flag.NoPad -> 0
            else -> this.width.map(Int::from).unwrapOr(defaultPadWidth)
        }
    val maxDigits = defaultPadWidth.max(zeroPadWidth)
    // Strip and ignore any whitespace we might see here.
    while ((inp1.getOrNull(0)?.let({ b -> b.isAsciiWhitespace() }) ?: false)) {
        inp1 = ((inp1).subList(1, (inp1).size))
    }
    var digits = 0
    while (digits < inp1.size && digits < zeroPadWidth && inp1[digits] == 48u.toUByte()) {
        digits += 1
    }
    var n: Long = 0L
    while (digits < inp1.size && digits < maxDigits && inp1[digits].isAsciiDigit()) {
        val byte = inp1[digits]
        digits += 1
        // This is manually inlined from `util.parse.i64` to avoid
        // repeating this loop, and with some error cases removed since we
        // know that `byte` is an ASCII digit.
        val digit = Long.from(byte - 48u.toUByte())
        n = when (val tryResult = (n.checkedMul(10L)?.let({ n1 -> n1.checkedAdd(digit) })?.let { Result.Ok(it) } ?: Result.Err(err("number '{}' too big to parse into 64-bit integer", Bytes(((inp1).subList(0, digits))))))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Pair<Long, List<UByte>>, Error>(tryResult.errValue()) }
    }
    if (digits == 0) {
        return Result.Err<Pair<Long, List<UByte>>, Error>(err("invalid number, no digits found"))
    }
    return Result.Ok<Pair<Long, List<UByte>>, Error>(Pair(n, ((inp1).subList(digits, (inp1).size))))
}

/**
 * Parses an optional sign from the beginning of the input. If one isn't
 * found, then the sign returned is positive.
 *
 * This also returns the remaining unparsed input.
 */
public fun parseOptionalSign(input: List<UByte>): Pair<Long, List<UByte>> =
    if (input.isEmpty()) {
        Pair(1, input)
    } else if (input[0] == 45u.toUByte()) {
        Pair(-1, ((input).subList(1, (input).size)))
    } else if (input[0] == 43u.toUByte()) {
        Pair(1, ((input).subList(1, (input).size)))
    } else {
        Pair(1, input)
    }

/**
 * Parses an optional sign from the beginning of the input. If one isn't
 * found, then the sign returned is positive.
 *
 * This also returns the remaining unparsed input.
 */
public fun parseRequiredSign(input: List<UByte>): Result<Pair<Sign, List<UByte>>, Error> =
    if (input.isEmpty()) {
        Result.Err<Pair<Sign, List<UByte>>, Error>(err("expected +/- sign, but found end of input"))
    } else if (input[0] == 45u.toUByte()) {
        Result.Ok<Pair<Sign, List<UByte>>, Error>(Pair(Sign.N(-1), ((input).subList(1, (input).size))))
    } else if (input[0] == 43u.toUByte()) {
        Result.Ok<Pair<Sign, List<UByte>>, Error>(Pair(Sign.N(1), ((input).subList(1, (input).size))))
    } else {
        Result.Err<Pair<Sign, List<UByte>>, Error>(err("expected +/- sign, but found {found:?} instead", found = io.github.kotlinmania.jiff.util.escape.Byte(input[0])))
    }

/**
 * Parses the input such that, on success, the index of the first matching
 * choice (via ASCII case insensitive comparisons) is returned, along with
 * any remaining unparsed input.
 *
 * If no choice given is a prefix of the input, then an error is returned.
 * The error includes the possible allowed choices.
 */
public fun parseChoice(input: List<UByte>, choices: List<List<UByte>>): Result<Pair<Int, List<UByte>>, Error> {
    for ((i, choice) in choices.mapIndexed { index, item -> Pair(index, item) }) {
        if (input.size < choice.len()) {
            continue
        }
        val (candidate, input1) = input.splitAt(choice.len())
        if (candidate.eqIgnoreAsciiCase(choice)) {
            return Result.Ok<Pair<Int, List<UByte>>, Error>(Pair(i, input1))
        }
    }
    return run {
        val err = "failed to find expected choice at beginning of ${Bytes(input)}, available choices are: "
        for ((i1, choice1) in choices.mapIndexed { index, item -> Pair(index, item) }) {
            if (i1 > 0) {
                err.append(", ").unwrap()
            }
            err.append("${Bytes(choice1)}").unwrap()
        }
        Result.Err<Pair<Int, List<UByte>>, Error>(Error.adhoc(err))
    }
}

/**
 * Like `parseChoice`, but specialized for AM/PM.
 *
 * This exists because AM/PM is common and we can take advantage of the fact
 * that they are both exactly two bytes.
 */
public fun parseAmpm(input: List<UByte>): Result<Pair<Int, List<UByte>>, Error> {
    if (input.size < 2) {
        return Result.Err<Pair<Int, List<UByte>>, Error>(err("expected to find AM or PM, but the remaining input, {input:?}, is too short to contain one", input = Bytes(input)))
    }
    val (x, input1) = input.splitAt(2)
    val candidate = listOf(x[0].toAsciiLowercase(), x[1].toAsciiLowercase())
    val index =
        when (candidate) {
            "am".encodeToByteArray() -> 0
            "pm".encodeToByteArray() -> 1
            else -> {
                return Result.Err<Pair<Int, List<UByte>>, Error>(err("expected to find AM or PM, but found {candidate:?} instead", candidate = Bytes(x)))
            }
        }
    return Result.Ok<Pair<Int, List<UByte>>, Error>(Pair(index, input1))
}

/**
 * Like `parseChoice`, but specialized for weekday abbreviation.
 *
 * This exists because weekday abbreviations are common and we can take
 * advantage of the fact that they are all exactly three bytes.
 */
public fun parseWeekdayAbbrev(input: List<UByte>): Result<Pair<Int, List<UByte>>, Error> {
    if (input.size < 3) {
        return Result.Err<Pair<Int, List<UByte>>, Error>(err("expected to find a weekday abbreviation, but the remaining input, {input:?}, is too short to contain one", input = Bytes(input)))
    }
    val (x, input1) = input.splitAt(3)
    val candidate = listOf(x[0].toAsciiLowercase(), x[1].toAsciiLowercase(), x[2].toAsciiLowercase())
    val index =
        when (candidate) {
            "sun".encodeToByteArray() -> 0
            "mon".encodeToByteArray() -> 1
            "tue".encodeToByteArray() -> 2
            "wed".encodeToByteArray() -> 3
            "thu".encodeToByteArray() -> 4
            "fri".encodeToByteArray() -> 5
            "sat".encodeToByteArray() -> 6
            else -> {
                return Result.Err<Pair<Int, List<UByte>>, Error>(err("expected to find weekday abbreviation, but found {candidate:?} instead", candidate = Bytes(x)))
            }
        }
    return Result.Ok<Pair<Int, List<UByte>>, Error>(Pair(index, input1))
}

/**
 * Like `parseChoice`, but specialized for month name abbreviation.
 *
 * This exists because month name abbreviations are common and we can take
 * advantage of the fact that they are all exactly three bytes.
 */
public fun parseMonthNameAbbrev(input: List<UByte>): Result<Pair<Int, List<UByte>>, Error> {
    if (input.size < 3) {
        return Result.Err<Pair<Int, List<UByte>>, Error>(err("expected to find a month name abbreviation, but the remaining input, {input:?}, is too short to contain one", input = Bytes(input)))
    }
    val (x, input1) = input.splitAt(3)
    val candidate = listOf(x[0].toAsciiLowercase(), x[1].toAsciiLowercase(), x[2].toAsciiLowercase())
    val index =
        when (candidate) {
            "jan".encodeToByteArray() -> 0
            "feb".encodeToByteArray() -> 1
            "mar".encodeToByteArray() -> 2
            "apr".encodeToByteArray() -> 3
            "may".encodeToByteArray() -> 4
            "jun".encodeToByteArray() -> 5
            "jul".encodeToByteArray() -> 6
            "aug".encodeToByteArray() -> 7
            "sep".encodeToByteArray() -> 8
            "oct".encodeToByteArray() -> 9
            "nov".encodeToByteArray() -> 10
            "dec".encodeToByteArray() -> 11
            else -> {
                return Result.Err<Pair<Int, List<UByte>>, Error>(err("expected to find month name abbreviation, but found {candidate:?} instead", candidate = Bytes(x)))
            }
        }
    return Result.Ok<Pair<Int, List<UByte>>, Error>(Pair(index, input1))
}

public fun parseIana(input: List<UByte>): Result<Pair<String, List<UByte>>, Error> {
    val input1 = input
    val mkiana = slicer(input1)
    var (_, input2) = when (val tryResult = parseIanaComponent(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Pair<String, List<UByte>>, Error>(tryResult.errValue()) }
    while (input2.startsWith("/".encodeToByteArray())) {
        input2 = input2[1 until input2.size]
        val (_, unconsumed) = when (val tryResult = parseIanaComponent(input2)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Pair<String, List<UByte>>, Error>(tryResult.errValue()) }
        input2 = unconsumed
    }
    // This is OK because all bytes in a IANA TZ annotation are guaranteed
    // to be ASCII, or else we wouldn't be here. If this turns out to be
    // a perf issue, we can do an unchecked conversion here. But I figured
    // it would be better to start conservative.
    val iana = String.fromUtf8(mkiana(input2)).expect("ASCII")
    return Result.Ok<Pair<String, List<UByte>>, Error>(Pair(iana, input2))
}

/**
 * Parses a single IANA name component. That is, the thing that leads all IANA
 * time zone identifiers and the thing that must always come after a `/`. This
 * returns an error if no component could be found.
 */
public fun parseIanaComponent(input: List<UByte>): Result<Pair<List<UByte>, List<UByte>>, Error> {
    var input1 = input
    val mkname = slicer(input1)
    if (input1.isEmpty()) {
        return Result.Err<Pair<List<UByte>, List<UByte>>, Error>(err("expected the start of an IANA time zone identifier name or component, but found end of input instead"))
    }
    if (!when (input1[0]) {
        95u.toUByte(), 46u.toUByte(), in 65u.toUByte()..90u.toUByte(), in 97u.toUByte()..122u.toUByte() -> true
        else -> false
    }) {
        return Result.Err<Pair<List<UByte>, List<UByte>>, Error>(err("expected the start of an IANA time zone identifier name or component, but found {:?} instead", io.github.kotlinmania.jiff.util.escape.Byte(input1[0])))
    }
    input1 = ((input1).subList(1, (input1).size))
    val isIanaChar =
        { byte ->
            when (byte) {
                95u.toUByte(), 46u.toUByte(), 43u.toUByte(), 45u.toUByte(), in 48u.toUByte()..57u.toUByte(), in 65u.toUByte()..90u.toUByte(), in 97u.toUByte()..122u.toUByte() -> true
                else -> false
            }
        }
    while (!input1.isEmpty() && isIanaChar(input1[0])) {
        input1 = ((input1).subList(1, (input1).size))
    }
    return Result.Ok<Pair<List<UByte>, List<UByte>>, Error>(Pair(mkname(input1), input1))
}
