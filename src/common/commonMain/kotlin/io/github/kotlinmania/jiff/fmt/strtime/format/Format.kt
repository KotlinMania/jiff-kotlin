// port-lint: source fmt/strtime/format.rs
package io.github.kotlinmania.jiff.fmt.strtime.format

import io.github.kotlinmania.jiff.civil.weekday.Weekday
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.context
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.fmt.Write
import io.github.kotlinmania.jiff.fmt.strtime.BrokenDownTime
import io.github.kotlinmania.jiff.fmt.strtime.Extension
import io.github.kotlinmania.jiff.fmt.strtime.Flag
import io.github.kotlinmania.jiff.fmt.strtime.monthNameAbbrev
import io.github.kotlinmania.jiff.fmt.strtime.monthNameFull
import io.github.kotlinmania.jiff.fmt.strtime.weekdayNameAbbrev
import io.github.kotlinmania.jiff.fmt.strtime.weekdayNameFull
import io.github.kotlinmania.jiff.fmt.util.DecimalFormatter
import io.github.kotlinmania.jiff.fmt.util.FractionalFormatter
import io.github.kotlinmania.jiff.shared.util.arraystr.Abbreviation
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.util.t.Day
import io.github.kotlinmania.jiff.util.t.Hour
import io.github.kotlinmania.jiff.util.t.ISOWeek
import io.github.kotlinmania.jiff.util.t.ISOYear
import io.github.kotlinmania.jiff.util.t.Minute
import io.github.kotlinmania.jiff.util.t.Month
import io.github.kotlinmania.jiff.util.t.Second
import io.github.kotlinmania.jiff.util.t.SubsecNanosecond
import io.github.kotlinmania.jiff.util.t.Year
import io.github.kotlinmania.jiff.util.utf8.decode
import io.github.kotlinmania.rustlang.core.char.methods.isAscii
import io.github.kotlinmania.rustlang.core.fmt.precision
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.str.rustChars

public open class Formatter<W>(
    public var fmt: List<UByte>,
    public var tm: BrokenDownTime,
    public var wtr: W,
) {
    public companion object
}

public fun <W : Write> Formatter<W>.format(): Result<Unit, Error> {
    while (!this.fmt.isEmpty()) {
        if (this.f() != 37u.toUByte()) {
            if (this.f().isAscii()) {
                this.wtr.writeChar(this.f().toInt().toChar())
                this.bumpFmt()
            } else {
                val ch = when (val tryResult = this.utf8DecodeAndBump()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                this.wtr.writeChar(ch)
            }
            continue
        }
        if (!this.bumpFmt()) {
            return err(err("invalid format string, expected byte after '%', but found end of format string"))
        }
        // Parse extensions like padding/case options and padding width.
        val ext = when (val tryResult = this.parseExtension()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        when (val matchVal = this.f()) {
            37u.toUByte() -> when (val tryResult = this.wtr.writeStr("%").context("%% failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            65u.toUByte() -> when (val tryResult = this.fmtWeekdayFull(ext).context("%A failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            97u.toUByte() -> when (val tryResult = this.fmtWeekdayAbbrev(ext).context("%a failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            66u.toUByte() -> when (val tryResult = this.fmtMonthFull(ext).context("%B failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            98u.toUByte() -> when (val tryResult = this.fmtMonthAbbrev(ext).context("%b failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            67u.toUByte() -> when (val tryResult = this.fmtCentury(ext).context("%C failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            68u.toUByte() -> when (val tryResult = this.fmtAmericanDate(ext).context("%D failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            100u.toUByte() -> when (val tryResult = this.fmtDayZero(ext).context("%d failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            101u.toUByte() -> when (val tryResult = this.fmtDaySpace(ext).context("%e failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            70u.toUByte() -> when (val tryResult = this.fmtIsoDate(ext).context("%F failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            102u.toUByte() -> when (val tryResult = this.fmtFractional(ext).context("%f failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            71u.toUByte() -> when (val tryResult = this.fmtIsoWeekYear(ext).context("%G failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            103u.toUByte() -> when (val tryResult = this.fmtIsoWeekYear2(ext).context("%g failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            72u.toUByte() -> when (val tryResult = this.fmtHour24Zero(ext).context("%H failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            104u.toUByte() -> when (val tryResult = this.fmtMonthAbbrev(ext).context("%b failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            73u.toUByte() -> when (val tryResult = this.fmtHour12Zero(ext).context("%H failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            106u.toUByte() -> when (val tryResult = this.fmtDayOfYear(ext).context("%j failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            107u.toUByte() -> when (val tryResult = this.fmtHour24Space(ext).context("%k failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            108u.toUByte() -> when (val tryResult = this.fmtHour12Space(ext).context("%l failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            77u.toUByte() -> when (val tryResult = this.fmtMinute(ext).context("%M failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            109u.toUByte() -> when (val tryResult = this.fmtMonth(ext).context("%m failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            110u.toUByte() -> when (val tryResult = this.fmtLiteral("\n").context("%n failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            80u.toUByte() -> when (val tryResult = this.fmtAmpmLower(ext).context("%P failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            112u.toUByte() -> when (val tryResult = this.fmtAmpmUpper(ext).context("%p failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            81u.toUByte() -> when (val tryResult = this.fmtIanaNocolon().context("%Q failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            82u.toUByte() -> when (val tryResult = this.fmtClockNosecs(ext).context("%R failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            83u.toUByte() -> when (val tryResult = this.fmtSecond(ext).context("%S failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            115u.toUByte() -> when (val tryResult = this.fmtTimestamp(ext).context("%s failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            84u.toUByte() -> when (val tryResult = this.fmtClockSecs(ext).context("%T failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            116u.toUByte() -> when (val tryResult = this.fmtLiteral("\t").context("%t failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            85u.toUByte() -> when (val tryResult = this.fmtWeekSun(ext).context("%U failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            117u.toUByte() -> when (val tryResult = this.fmtWeekdayMon(ext).context("%u failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            86u.toUByte() -> when (val tryResult = this.fmtWeekIso(ext).context("%V failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            87u.toUByte() -> when (val tryResult = this.fmtWeekMon(ext).context("%W failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            119u.toUByte() -> when (val tryResult = this.fmtWeekdaySun(ext).context("%w failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            89u.toUByte() -> when (val tryResult = this.fmtYear(ext).context("%Y failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            121u.toUByte() -> when (val tryResult = this.fmtYear2(ext).context("%y failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            90u.toUByte() -> when (val tryResult = this.fmtTzabbrev(ext).context("%Z failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            122u.toUByte() -> when (val tryResult = this.fmtOffsetNocolon().context("%z failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            58u.toUByte() -> {
                if (!this.bumpFmt()) {
                    return err(err("invalid format string, expected directive after '%:'"))
                }
                when (val matchVal1 = this.f()) {
                    81u.toUByte() -> when (val tryResult = this.fmtIanaColon().context("%:Q failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                    122u.toUByte() -> {
                        when (val tryResult = this.fmtOffsetColon().context("%:z failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                    }
                    else -> {
                        val unk = matchVal1
                        return err(err("found unrecognized directive %{unk} following %:", unk = io.github.kotlinmania.jiff.shared.util.escape.Byte(unk)))
                    }
                }
            }
            46u.toUByte() -> {
                if (!this.bumpFmt()) {
                    return err(err("invalid format string, expected directive after '%.'"))
                }
                // Parse precision settings after the `.`, effectively
                // overriding any digits that came before it.
                val ext1 = ext.let { structBase0 -> Extension(flag = structBase0.flag, width = when (val tryResult = this.parseWidth()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }) }
                when (val matchVal2 = this.f()) {
                    102u.toUByte() -> when (val tryResult = this.fmtDotFractional(ext1).context("%.f failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                    else -> {
                        val unk1 = matchVal2
                        return err(err("found unrecognized directive %{unk} following %.", unk1 = io.github.kotlinmania.jiff.shared.util.escape.Byte(unk1)))
                    }
                }
            }
            else -> {
                val unk2 = matchVal
                return err(err("found unrecognized specifier directive %{unk}", unk2 = io.github.kotlinmania.jiff.shared.util.escape.Byte(unk2)))
            }
        }
        this.bumpFmt()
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
public fun <W : Write> Formatter<W>.f(): UByte = this.fmt[0]

/**
 * Bumps the position of the format string.
 *
 * This returns true in precisely the cases where `self.f()` will not
 * panic. i.e., When the end of the format string hasn't been reached yet.
 */
public fun <W : Write> Formatter<W>.bumpFmt(): Boolean {
    this.fmt = ((this.fmt).subList(1, (this.fmt).size))
    return !this.fmt.isEmpty()
}

/**
 * Decodes a Unicode scalar value from the beginning of `fmt` and advances
 * the parser accordingly.
 *
 * If a Unicode scalar value could not be decoded, then an error is
 * returned.
 *
 * It would be nice to just pass through bytes as-is instead of doing
 * actual UTF-8 decoding, but since the `Write` trait only represents
 * Unicode-accepting buffers, we need to actually do decoding here.
 *
 * # Panics
 *
 * When `self.fmt` is empty. i.e., Only call this when you know there is
 * some remaining bytes to parse.
 */
public fun <W : Write> Formatter<W>.utf8DecodeAndBump(): Result<Char, Error> {
    return run {
        val matchVal = (decode(this.fmt) ?: error("non-empty fmt"))
        when (matchVal) { is Result.Ok -> {
            val ch = matchVal.okValue()
            this.fmt = ((this.fmt).subList(ch.lenUtf8(), (this.fmt).size))
            return Result.Ok<Char, Error>(ch)
        }; is Result.Err -> {
            val invalid = matchVal.errValue()
            err(err("found invalid UTF-8 byte {byte:?} in format string (format strings must be valid UTF-8)", byte = io.github.kotlinmania.jiff.shared.util.escape.Byte(invalid)))
        } }
    }
}

/**
 * Parses optional extensions before a specifier directive. That is, right
 * after the `%`. If any extensions are parsed, the parser is bumped
 * to the next byte. (If no next byte exists, then an error is returned.)
 */
public fun <W : Write> Formatter<W>.parseExtension(): Result<Extension, Error> {
    val flag = when (val tryResult = this.parseFlag()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Extension, Error>(tryResult.errValue()) }
    val width = when (val tryResult = this.parseWidth()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Extension, Error>(tryResult.errValue()) }
    return Result.Ok<Extension, Error>(Extension(flag = flag, width = width))
}

/**
 * Parses an optional flag. And if one is parsed, the parser is bumped
 * to the next byte. (If no next byte exists, then an error is returned.)
 */
public fun <W : Write> Formatter<W>.parseFlag(): Result<Flag?, Error> {
    val (flag, fmt) = when (val tryResult = Extension.parseFlag(this.fmt)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Flag?, Error>(tryResult.errValue()) }
    this.fmt = fmt
    return Result.Ok<Flag?, Error>(flag)
}

/**
 * Parses an optional width that comes after a (possibly absent) flag and
 * before the specifier directive itself. And if a width is parsed, the
 * parser is bumped to the next byte. (If no next byte exists, then an
 * error is returned.)
 *
 * Note that this is also used to parse precision settings for `% f` and
 * `%.f`. In the former case, the width is just re-interpreted as a
 * precision setting. In the latter case, something like `% 5.9f` is
 * technically valid, but the `5` is ignored.
 */
public fun <W : Write> Formatter<W>.parseWidth(): Result<UByte?, Error> {
    val (width, fmt) = when (val tryResult = Extension.parseWidth(this.fmt)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<UByte?, Error>(tryResult.errValue()) }
    this.fmt = fmt
    return Result.Ok<UByte?, Error>(width)
}

// These are the formatting functions. They are pretty much responsible
// for getting what they need for the broken down time and reporting a
// decent failure mode if what they need couldn't be found. And then,
// of course, doing the actual formatting.

/**
 * %P
 */
public fun <W : Write> Formatter<W>.fmtAmpmLower(ext: Extension): Result<Unit, Error> {
    val hour = when (val tryResult = (this.tm.hour?.let { Result.Ok<Hour, Error>(it) } ?: Result.Err<Hour, Error>(err("requires time to format AM/PM")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.get()
    return ext.writeStr(Case.AsIs, if (hour < 12.toByte()) {
        "am"
    } else {
        "pm"
    }, this.wtr)
}

/**
 * %p
 */
public fun <W : Write> Formatter<W>.fmtAmpmUpper(ext: Extension): Result<Unit, Error> {
    val hour = when (val tryResult = (this.tm.hour?.let { Result.Ok<Hour, Error>(it) } ?: Result.Err<Hour, Error>(err("requires time to format AM/PM")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.get()
    return ext.writeStr(Case.Upper, if (hour < 12.toByte()) {
        "AM"
    } else {
        "PM"
    }, this.wtr)
}

/**
 * %D
 */
public fun <W : Write> Formatter<W>.fmtAmericanDate(ext: Extension): Result<Unit, Error> {
    when (val tryResult = this.fmtMonth(ext)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    this.wtr.writeChar('/')
    when (val tryResult = this.fmtDayZero(ext)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    this.wtr.writeChar('/')
    when (val tryResult = this.fmtYear2(ext)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    return Result.Ok<Unit, Error>(Unit)
}

/**
 * %R
 */
public fun <W : Write> Formatter<W>.fmtClockNosecs(ext: Extension): Result<Unit, Error> {
    when (val tryResult = this.fmtHour24Zero(ext)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    this.wtr.writeChar(':')
    when (val tryResult = this.fmtMinute(ext)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    return Result.Ok<Unit, Error>(Unit)
}

/**
 * %T
 */
public fun <W : Write> Formatter<W>.fmtClockSecs(ext: Extension): Result<Unit, Error> {
    when (val tryResult = this.fmtHour24Zero(ext)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    this.wtr.writeChar(':')
    when (val tryResult = this.fmtMinute(ext)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    this.wtr.writeChar(':')
    when (val tryResult = this.fmtSecond(ext)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    return Result.Ok<Unit, Error>(Unit)
}

/**
 * %d
 */
public fun <W : Write> Formatter<W>.fmtDayZero(ext: Extension): Result<Unit, Error> {
    val day = when (val tryResult = ((this.tm.day ?: { this.tm.toDate().ok()?.let({ d -> d.dayRanged() }) }())?.let { Result.Ok<Day, Error>(it) } ?: Result.Err<Day, Error>(err("requires date to format day")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.get()
    return ext.writeInt(48u.toUByte(), 2, day, this.wtr)
}

/**
 * %e
 */
public fun <W : Write> Formatter<W>.fmtDaySpace(ext: Extension): Result<Unit, Error> {
    val day = when (val tryResult = ((this.tm.day ?: { this.tm.toDate().ok()?.let({ d -> d.dayRanged() }) }())?.let { Result.Ok<Day, Error>(it) } ?: Result.Err<Day, Error>(err("requires date to format day")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.get()
    return ext.writeInt(32u.toUByte(), 2, day, this.wtr)
}

/**
 * %I
 */
public fun <W : Write> Formatter<W>.fmtHour12Zero(ext: Extension): Result<Unit, Error> {
    var hour = when (val tryResult = (this.tm.hour?.let { Result.Ok<Hour, Error>(it) } ?: Result.Err<Hour, Error>(err("requires time to format hour")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.get()
    if (hour == 0.toByte()) {
        hour = 12
    } else if (hour > 12.toByte()) {
        hour -= 12
    }
    return ext.writeInt(48u.toUByte(), 2, hour, this.wtr)
}

/**
 * %H
 */
public fun <W : Write> Formatter<W>.fmtHour24Zero(ext: Extension): Result<Unit, Error> {
    val hour = when (val tryResult = (this.tm.hour?.let { Result.Ok<Hour, Error>(it) } ?: Result.Err<Hour, Error>(err("requires time to format hour")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.get()
    return ext.writeInt(48u.toUByte(), 2, hour, this.wtr)
}

/**
 * %l
 */
public fun <W : Write> Formatter<W>.fmtHour12Space(ext: Extension): Result<Unit, Error> {
    var hour = when (val tryResult = (this.tm.hour?.let { Result.Ok<Hour, Error>(it) } ?: Result.Err<Hour, Error>(err("requires time to format hour")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.get()
    if (hour == 0.toByte()) {
        hour = 12
    } else if (hour > 12.toByte()) {
        hour -= 12
    }
    return ext.writeInt(32u.toUByte(), 2, hour, this.wtr)
}

/**
 * %k
 */
public fun <W : Write> Formatter<W>.fmtHour24Space(ext: Extension): Result<Unit, Error> {
    val hour = when (val tryResult = (this.tm.hour?.let { Result.Ok<Hour, Error>(it) } ?: Result.Err<Hour, Error>(err("requires time to format hour")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.get()
    return ext.writeInt(32u.toUByte(), 2, hour, this.wtr)
}

/**
 * %F
 */
public fun <W : Write> Formatter<W>.fmtIsoDate(ext: Extension): Result<Unit, Error> {
    when (val tryResult = this.fmtYear(ext)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    this.wtr.writeChar('-')
    when (val tryResult = this.fmtMonth(ext)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    this.wtr.writeChar('-')
    when (val tryResult = this.fmtDayZero(ext)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    return Result.Ok<Unit, Error>(Unit)
}

/**
 * %M
 */
public fun <W : Write> Formatter<W>.fmtMinute(ext: Extension): Result<Unit, Error> {
    val minute = when (val tryResult = (this.tm.minute?.let { Result.Ok<Minute, Error>(it) } ?: Result.Err<Minute, Error>(err("requires time to format minute")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.get()
    return ext.writeInt(48u.toUByte(), 2, minute, this.wtr)
}

/**
 * %m
 */
public fun <W : Write> Formatter<W>.fmtMonth(ext: Extension): Result<Unit, Error> {
    val month = when (val tryResult = ((this.tm.month ?: { this.tm.toDate().ok()?.let({ d -> d.monthRanged() }) }())?.let { Result.Ok<Month, Error>(it) } ?: Result.Err<Month, Error>(err("requires date to format month")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.get()
    return ext.writeInt(48u.toUByte(), 2, month, this.wtr)
}

/**
 * %B
 */
public fun <W : Write> Formatter<W>.fmtMonthFull(ext: Extension): Result<Unit, Error> {
    val month = when (val tryResult = ((this.tm.month ?: { this.tm.toDate().ok()?.let({ d -> d.monthRanged() }) }())?.let { Result.Ok<Month, Error>(it) } ?: Result.Err<Month, Error>(err("requires date to format month")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    return ext.writeStr(Case.AsIs, monthNameFull(month), this.wtr)
}

/**
 * %b, %h
 */
public fun <W : Write> Formatter<W>.fmtMonthAbbrev(ext: Extension): Result<Unit, Error> {
    val month = when (val tryResult = ((this.tm.month ?: { this.tm.toDate().ok()?.let({ d -> d.monthRanged() }) }())?.let { Result.Ok<Month, Error>(it) } ?: Result.Err<Month, Error>(err("requires date to format month")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    return ext.writeStr(Case.AsIs, monthNameAbbrev(month), this.wtr)
}

/**
 * %Q
 */
public fun <W : Write> Formatter<W>.fmtIanaNocolon(): Result<Unit, Error> {
    val iana = this.tm.ianaTimeZone() ?: run {
        val offset = when (val tryResult = (this.tm.offset?.let { Result.Ok<Offset, Error>(it) } ?: Result.Err<Offset, Error>(err("requires IANA time zone identifier or time zone offset, but none were present")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        return writeOffset(offset, false, this.wtr)
    }
    this.wtr.writeStr(iana)
    return Result.Ok<Unit, Error>(Unit)
}

/**
 * %:Q
 */
public fun <W : Write> Formatter<W>.fmtIanaColon(): Result<Unit, Error> {
    val iana = this.tm.ianaTimeZone() ?: run {
        val offset = when (val tryResult = (this.tm.offset?.let { Result.Ok<Offset, Error>(it) } ?: Result.Err<Offset, Error>(err("requires IANA time zone identifier or time zone offset, but none were present")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        return writeOffset(offset, true, this.wtr)
    }
    this.wtr.writeStr(iana)
    return Result.Ok<Unit, Error>(Unit)
}

/**
 * %z
 */
public fun <W : Write> Formatter<W>.fmtOffsetNocolon(): Result<Unit, Error> {
    val offset = when (val tryResult = (this.tm.offset?.let { Result.Ok<Offset, Error>(it) } ?: Result.Err<Offset, Error>(err("requires offset to format time zone offset")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    return writeOffset(offset, false, this.wtr)
}

/**
 * %:z
 */
public fun <W : Write> Formatter<W>.fmtOffsetColon(): Result<Unit, Error> {
    val offset = when (val tryResult = (this.tm.offset?.let { Result.Ok<Offset, Error>(it) } ?: Result.Err<Offset, Error>(err("requires offset to format time zone offset")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    return writeOffset(offset, true, this.wtr)
}

/**
 * %S
 */
public fun <W : Write> Formatter<W>.fmtSecond(ext: Extension): Result<Unit, Error> {
    val second = when (val tryResult = (this.tm.second?.let { Result.Ok<Second, Error>(it) } ?: Result.Err<Second, Error>(err("requires time to format second")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.get()
    return ext.writeInt(48u.toUByte(), 2, second, this.wtr)
}

/**
 * %s
 */
public fun <W : Write> Formatter<W>.fmtTimestamp(ext: Extension): Result<Unit, Error> {
    val timestamp =
        when (val tryResult = this.tm.toTimestamp().mapErr({
            err("requires instant (a date, time and offset) to format Unix timestamp")
        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    return ext.writeInt(32u.toUByte(), null, timestamp.asSecond(), this.wtr)
}

/**
 * %f
 */
public fun <W : Write> Formatter<W>.fmtFractional(ext: Extension): Result<Unit, Error> {
    val subsec = when (val tryResult = (this.tm.subsec?.let { Result.Ok<SubsecNanosecond, Error>(it) } ?: Result.Err<SubsecNanosecond, Error>(err("requires time to format subsecond nanoseconds")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    // For %f, we always want to emit at least one digit. The only way we
    // wouldn't is if our fractional component is zero. One exception to
    // this is when the width is `0` (which looks like `% 00f`), in which
    // case, we emit an error. We could allow it to emit an empty string,
    // but this seems very odd. And an empty string cannot be parsed by
    // `% f`.
    if (ext.width == 0) {
        return err(err("zero precision with %f is not allowed"))
    }
    if (subsec == 0 && ext.width == null) {
        this.wtr.writeStr("0")
        return Result.Ok<Unit, Error>(Unit)
    }
    when (val tryResult = ext.writeFractionalSeconds(subsec, this.wtr)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    return Result.Ok<Unit, Error>(Unit)
}

/**
 * %.f
 */
public fun <W : Write> Formatter<W>.fmtDotFractional(ext: Extension): Result<Unit, Error> {
    val subsec = this.tm.subsec ?: return Result.Ok<Unit, Error>(Unit)
    if (subsec == 0 && ext.width == null || ext.width == 0) {
        return Result.Ok<Unit, Error>(Unit)
    }
    when (val tryResult = ext.writeStr(Case.AsIs, ".", this.wtr)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    when (val tryResult = ext.writeFractionalSeconds(subsec, this.wtr)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    return Result.Ok<Unit, Error>(Unit)
}

/**
 * %Z
 */
public fun <W : Write> Formatter<W>.fmtTzabbrev(ext: Extension): Result<Unit, Error> {
    val tzabbrev = when (val tryResult = (this.tm.tzabbrev?.let { Result.Ok<Abbreviation, Error>(it) } ?: Result.Err<Abbreviation, Error>(err("requires time zone abbreviation in broken down time")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    return ext.writeStr(Case.Upper, tzabbrev.asStr(), this.wtr)
}

/**
 * %A
 */
public fun <W : Write> Formatter<W>.fmtWeekdayFull(ext: Extension): Result<Unit, Error> {
    val weekday = when (val tryResult = ((this.tm.weekday ?: { this.tm.toDate().ok()?.let({ d -> d.weekday() }) }())?.let { Result.Ok<Weekday, Error>(it) } ?: Result.Err<Weekday, Error>(err("requires date to format weekday")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    return ext.writeStr(Case.AsIs, weekdayNameFull(weekday), this.wtr)
}

/**
 * %a
 */
public fun <W : Write> Formatter<W>.fmtWeekdayAbbrev(ext: Extension): Result<Unit, Error> {
    val weekday = when (val tryResult = ((this.tm.weekday ?: { this.tm.toDate().ok()?.let({ d -> d.weekday() }) }())?.let { Result.Ok<Weekday, Error>(it) } ?: Result.Err<Weekday, Error>(err("requires date to format weekday")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    return ext.writeStr(Case.AsIs, weekdayNameAbbrev(weekday), this.wtr)
}

/**
 * %u
 */
public fun <W : Write> Formatter<W>.fmtWeekdayMon(ext: Extension): Result<Unit, Error> {
    val weekday = when (val tryResult = ((this.tm.weekday ?: { this.tm.toDate().ok()?.let({ d -> d.weekday() }) }())?.let { Result.Ok<Weekday, Error>(it) } ?: Result.Err<Weekday, Error>(err("requires date to format weekday number")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    return ext.writeInt(32u.toUByte(), null, weekday.toMondayOneOffset(), this.wtr)
}

/**
 * %w
 */
public fun <W : Write> Formatter<W>.fmtWeekdaySun(ext: Extension): Result<Unit, Error> {
    val weekday = when (val tryResult = ((this.tm.weekday ?: { this.tm.toDate().ok()?.let({ d -> d.weekday() }) }())?.let { Result.Ok<Weekday, Error>(it) } ?: Result.Err<Weekday, Error>(err("requires date to format weekday number")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    return ext.writeInt(32u.toUByte(), null, weekday.toSundayZeroOffset(), this.wtr)
}

/**
 * %U
 */
public fun <W : Write> Formatter<W>.fmtWeekSun(ext: Extension): Result<Unit, Error> {
    // Short circuit if the week number was explicitly set.
    when (val matchVal = this.tm.weekSun) {
        null -> {}
        else -> {
            val weeknum = matchVal
            return ext.writeInt(48u.toUByte(), 2, weeknum, this.wtr)
        }
    }
    val day = when (val tryResult = ((this.tm.dayOfYear?.let({ day -> day.get() }) ?: { this.tm.toDate().ok()?.let({ d -> d.dayOfYear() }) }())?.let { Result.Ok<Short, Error>(it) } ?: Result.Err<Short, Error>(err("requires date to format Sunday-based week number")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    val weekday = when (val tryResult = ((this.tm.weekday ?: { this.tm.toDate().ok()?.let({ d -> d.weekday() }) }())?.let { Result.Ok<Weekday, Error>(it) } ?: Result.Err<Weekday, Error>(err("requires date to format Sunday-based week number")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.toSundayZeroOffset()
    // Example: 2025-01-05 is the first Sunday in 2025, and thus the start
    // of week 1. This means that 2025-01-04 (Saturday) is in week 0.
    //
    // So for 2025-01-05, day=5 and weekday=0. Thus we get 11/7 = 1.
    // For 2025-01-04, day=4 and weekday=6. Thus we get 4/7 = 0.
    val weeknum1 = ((day + 6.toShort() - weekday.toShort()).toShort()) / 7.toShort()
    return ext.writeInt(48u.toUByte(), 2, weeknum1, this.wtr)
}

/**
 * %V
 */
public fun <W : Write> Formatter<W>.fmtWeekIso(ext: Extension): Result<Unit, Error> {
    val weeknum =
        when (val tryResult = ((this.tm.isoWeek ?: {
            this.tm.toDate().ok()?.let({ d -> d.isoWeekDate().weekRanged() })
        }())?.let { Result.Ok<ISOWeek, Error>(it) } ?: Result.Err<ISOWeek, Error>(err("requires date to format ISO 8601 week number")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    return ext.writeInt(48u.toUByte(), 2, weeknum, this.wtr)
}

/**
 * %W
 */
public fun <W : Write> Formatter<W>.fmtWeekMon(ext: Extension): Result<Unit, Error> {
    // Short circuit if the week number was explicitly set.
    when (val matchVal = this.tm.weekMon) {
        null -> {}
        else -> {
            val weeknum = matchVal
            return ext.writeInt(48u.toUByte(), 2, weeknum, this.wtr)
        }
    }
    val day = when (val tryResult = ((this.tm.dayOfYear?.let({ day -> day.get() }) ?: { this.tm.toDate().ok()?.let({ d -> d.dayOfYear() }) }())?.let { Result.Ok<Short, Error>(it) } ?: Result.Err<Short, Error>(err("requires date to format Monday-based week number")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    val weekday = when (val tryResult = ((this.tm.weekday ?: { this.tm.toDate().ok()?.let({ d -> d.weekday() }) }())?.let { Result.Ok<Weekday, Error>(it) } ?: Result.Err<Weekday, Error>(err("requires date to format Monday-based week number")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.toSundayZeroOffset()
    // Example: 2025-01-06 is the first Monday in 2025, and thus the start
    // of week 1. This means that 2025-01-05 (Sunday) is in week 0.
    //
    // So for 2025-01-06, day=6 and weekday=1. Thus we get 12/7 = 1.
    // For 2025-01-05, day=5 and weekday=7. Thus we get 5/7 = 0.
    val weeknum1 = ((day + 6.toShort() - ((weekday.toShort() + 6.toShort()) % 7.toShort())).toShort()) / 7.toShort()
    return ext.writeInt(48u.toUByte(), 2, weeknum1, this.wtr)
}

/**
 * %Y
 */
public fun <W : Write> Formatter<W>.fmtYear(ext: Extension): Result<Unit, Error> {
    val year = when (val tryResult = ((this.tm.year ?: { this.tm.toDate().ok()?.let({ d -> d.yearRanged() }) }())?.let { Result.Ok<Year, Error>(it) } ?: Result.Err<Year, Error>(err("requires date to format year")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.get()
    return ext.writeInt(48u.toUByte(), 4, year, this.wtr)
}

/**
 * %y
 */
public fun <W : Write> Formatter<W>.fmtYear2(ext: Extension): Result<Unit, Error> {
    val year = when (val tryResult = ((this.tm.year ?: { this.tm.toDate().ok()?.let({ d -> d.yearRanged() }) }())?.let { Result.Ok<Year, Error>(it) } ?: Result.Err<Year, Error>(err("requires date to format year (2-digit)")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.get()
    if (!(1969.toShort() <= year && year <= 2068.toShort())) {
        return err(err("formatting a 2-digit year requires that it be in the inclusive range 1969 to 2068, but got {year}"))
    }
    val year1 = year % 100.toShort()
    return ext.writeInt(48u.toUByte(), 2, year1, this.wtr)
}

/**
 * %C
 */
public fun <W : Write> Formatter<W>.fmtCentury(ext: Extension): Result<Unit, Error> {
    val year = when (val tryResult = ((this.tm.year ?: { this.tm.toDate().ok()?.let({ d -> d.yearRanged() }) }())?.let { Result.Ok<Year, Error>(it) } ?: Result.Err<Year, Error>(err("requires date to format century (2-digit)")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.get()
    val century = year / 100.toShort()
    return ext.writeInt(32u.toUByte(), null, century, this.wtr)
}

/**
 * %G
 */
public fun <W : Write> Formatter<W>.fmtIsoWeekYear(ext: Extension): Result<Unit, Error> {
    val year =
        when (val tryResult = ((this.tm.isoWeekYear ?: {
            this.tm.toDate().ok()?.let({ d -> d.isoWeekDate().yearRanged() })
        }())?.let { Result.Ok<ISOYear, Error>(it) } ?: Result.Err<ISOYear, Error>(err("requires date to format ISO 8601 week-based year")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.get()
    return ext.writeInt(48u.toUByte(), 4, year, this.wtr)
}

/**
 * %g
 */
public fun <W : Write> Formatter<W>.fmtIsoWeekYear2(ext: Extension): Result<Unit, Error> {
    val year =
        when (val tryResult = ((this.tm.isoWeekYear ?: {
            this.tm.toDate().ok()?.let({ d -> d.isoWeekDate().yearRanged() })
        }())?.let { Result.Ok<ISOYear, Error>(it) } ?: Result.Err<ISOYear, Error>(err("requires date to format ISO 8601 week-based year (2-digit)")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }.get()
    if (!(1969.toShort() <= year && year <= 2068.toShort())) {
        return err(err("formatting a 2-digit ISO 8601 week-based year requires that it be in the inclusive range 1969 to 2068, but got {year}"))
    }
    val year1 = year % 100.toShort()
    return ext.writeInt(48u.toUByte(), 2, year1, this.wtr)
}

/**
 * %j
 */
public fun <W : Write> Formatter<W>.fmtDayOfYear(ext: Extension): Result<Unit, Error> {
    val day = when (val tryResult = ((this.tm.dayOfYear?.let({ day -> day.get() }) ?: { this.tm.toDate().ok()?.let({ d -> d.dayOfYear() }) }())?.let { Result.Ok<Short, Error>(it) } ?: Result.Err<Short, Error>(err("requires date to format day of year")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    return ext.writeInt(48u.toUByte(), 3, day, this.wtr)
}

/**
 * %n, %t
 */
public fun <W : Write> Formatter<W>.fmtLiteral(literal: String): Result<Unit, Error> = run { this.wtr.writeStr(literal); Result.Ok<Unit, Error>(Unit) }

/**
 * Writes the given time zone offset to the writer.
 *
 * When `colon` is true, the hour, minute and optional second components are
 * delimited by a colon. Otherwise, no delimiter is used.
 */
internal fun <W : Write> writeOffset(offset: Offset, colon: Boolean, wtr: W): Result<Unit, Error> {
    val FMT_TWO: DecimalFormatter = DecimalFormatter.new().padding(2u.toUByte())
    val hours = offset.partHoursRanged().abs().get()
    val minutes = offset.partMinutesRanged().abs().get()
    val seconds = offset.partSecondsRanged().abs().get()
    wtr.writeStr(if (offset.isNegative()) {
        "-"
    } else {
        "+"
    })
    when (val tryResult = wtr.writeInt(FMT_TWO, hours)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    if (colon) {
        wtr.writeStr(":")
    }
    when (val tryResult = wtr.writeInt(FMT_TWO, minutes)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    if (seconds != 0.toByte()) {
        if (colon) {
            wtr.writeStr(":")
        }
        when (val tryResult = wtr.writeInt(FMT_TWO, seconds)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    }
    return Result.Ok<Unit, Error>(Unit)
}

/**
 * Writes the given string using the default case rule provided, unless
 * an option in this extension config overrides the default case.
 */
public fun <W : Write> Extension.writeStr(default: Case, string: String, wtr: W): Result<Unit, Error> {
    val case =
        when (this.flag) {
            Flag.Uppercase -> Case.Upper
            Flag.Swapcase -> default.swap()
            else -> default
        }
    when (case) {
        Case.AsIs -> {
            wtr.writeStr(string)
        }
        Case.Upper -> {
            for (ch in string.rustChars()) {
                for (ch1 in ch.toUppercase()) {
                    wtr.writeChar(ch1)
                }
            }
        }
        Case.Lower -> {
            for (ch2 in string.rustChars()) {
                for (ch3 in ch2.toLowercase()) {
                    wtr.writeChar(ch3)
                }
            }
        }
    }
    return Result.Ok<Unit, Error>(Unit)
}

/**
 * Writes the given integer using the given padding width and byte, unless
 * an option in this extension config overrides a default setting.
 */
public fun <W : Write> Extension.writeInt(padByte: UByte, padWidth: UByte?, number: Any, wtr: W): Result<Unit, Error> {
    val number1 = number.into()
    val padByte1 =
        when (this.flag) {
            Flag.PadZero -> 48u.toUByte()
            Flag.PadSpace -> 32u.toUByte()
            else -> padByte
        }
    val padWidth1 =
        if (when (this.flag) {
            Flag.NoPad -> true
            else -> false
        }) {
            null
        } else {
            (this.width ?: padWidth)
        }
    var formatter = DecimalFormatter.new().paddingByte(padByte1)
    if (padWidth1 != null) {
        val width = padWidth1
        formatter = formatter.padding(width)
    }
    return wtr.writeInt(formatter, number1)
}

/**
 * Writes the given number of nanoseconds as a fractional component of
 * a second. This does not include the leading `.`.
 *
 * The `width` setting on `Extension` is treated as a precision setting.
 */
public fun <W : Write> Extension.writeFractionalSeconds(number: Any, wtr: W): Result<Unit, Error> {
    val number1 = number.into()
    val formatter = FractionalFormatter.new().precision(this.width)
    return wtr.writeFraction(formatter, number1)
}

/**
 * The case to use when printing a string like weekday or TZ abbreviation.
 */
public sealed class Case {
    public data object AsIs : Case()
    public data object Upper : Case()
    public data object Lower : Case()

    private fun kmDiscriminant(): Int =
        when (this) {
        AsIs -> 0
        Upper -> 1
        Lower -> 2
        }

    public fun toByte(): Byte = kmDiscriminant().toByte()

    public fun toUByte(): UByte = kmDiscriminant().toUByte()

    public fun toShort(): Short = kmDiscriminant().toShort()

    public fun toUShort(): UShort = kmDiscriminant().toUShort()

    public fun toInt(): Int = kmDiscriminant()

    public fun toUInt(): UInt = kmDiscriminant().toUInt()

    public fun toLong(): Long = kmDiscriminant().toLong()

    public fun toULong(): ULong = kmDiscriminant().toULong()

    /**
     * Swap upper to lowercase, and lower to uppercase.
     */
    public open fun swap(): Case =
        when (this) {
            Case.AsIs -> Case.AsIs
            Case.Upper -> Case.Lower
            Case.Lower -> Case.Upper
        }
}
