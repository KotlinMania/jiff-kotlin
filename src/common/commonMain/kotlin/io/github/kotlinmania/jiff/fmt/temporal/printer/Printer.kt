// port-lint: source fmt/temporal/printer.rs
package io.github.kotlinmania.jiff.fmt.temporal.printer

import io.github.kotlinmania.jiff.civil.date.Date
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.civil.time.Time
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.fmt.Write
import io.github.kotlinmania.jiff.fmt.temporal.pieces.Pieces
import io.github.kotlinmania.jiff.fmt.temporal.pieces.PiecesOffset
import io.github.kotlinmania.jiff.fmt.temporal.pieces.TimeZoneAnnotationKind
import io.github.kotlinmania.jiff.fmt.util.DecimalFormatter
import io.github.kotlinmania.jiff.fmt.util.FractionalFormatter
import io.github.kotlinmania.jiff.signedduration.SignedDuration
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.t.NANOS_PER_MICRO
import io.github.kotlinmania.jiff.util.t.NANOS_PER_MILLI
import io.github.kotlinmania.jiff.util.t.NANOS_PER_SECOND
import io.github.kotlinmania.jiff.util.t.SpanSecondsOrLower
import io.github.kotlinmania.jiff.util.t.SpanSecondsOrLowerNanoseconds
import io.github.kotlinmania.jiff.util.t.SubsecNanosecond
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.core.char.methods.isAscii
import io.github.kotlinmania.rustlang.core.char.methods.toAsciiLowercase
import io.github.kotlinmania.rustlang.core.num.saturatingAdd
import io.github.kotlinmania.rustlang.core.result.Result

public open class DateTimePrinter(
    public var lowercase: Boolean,
    public var separator: UByte,
    public var rfc9557: Boolean,
    public var precision: UByte?,
) {
    public open fun clone(): DateTimePrinter = DateTimePrinter(lowercase, separator, rfc9557, precision)

    public open fun lowercase(yes: Boolean): DateTimePrinter = this.copy(lowercase = yes)

    public open fun separator(asciiChar: UByte): DateTimePrinter {
        check(asciiChar.isAscii()) { "RFC3339 separator must be ASCII" }
        return this.copy(separator = asciiChar)
    }

    public open fun precision(precision: UByte?): DateTimePrinter = this.copy(precision = precision)

    public open fun <W : Write<W>> printZoned(zdt: Zoned, wtr: W): Result<Unit, Error> {
        val timestamp = zdt.timestamp()
        val tz = zdt.timeZone()
        val offset = tz.toOffset(timestamp)
        val dt = offset.toDatetime(timestamp)
        when (val tryResult = this.printDatetime(dt, wtr)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        if (tz.isUnknown()) {
            wtr.writeStr("Z[Etc/Unknown]")
        } else {
            when (val tryResult = this.printOffsetRounded(offset, wtr)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            when (val tryResult = this.printTimeZoneAnnotation(tz, offset, wtr)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    public open fun <W : Write<W>> printTimestamp(timestamp: Timestamp, offset: Offset?, wtr: W): Result<Unit, Error> {
        val offset1 = offset ?: run {
            val dt = TimeZone.UTC.toDatetime(timestamp)
            when (val tryResult = this.printDatetime(dt, wtr)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            when (val tryResult = this.printZulu(wtr)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            return Result.Ok<Unit, Error>(Unit)
        }
        val dt1 = offset1.toDatetime(timestamp)
        when (val tryResult = this.printDatetime(dt1, wtr)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        when (val tryResult = this.printOffsetRounded(offset1, wtr)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Formats the given datetime into the writer given.
     */
    public open fun <W : Write<W>> printDatetime(dt: DateTime, wtr: W): Result<Unit, Error> {
        when (val tryResult = this.printDate(dt.date(), wtr)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr.writeChar(Char.from(if (this.lowercase) {
            this.separator.toAsciiLowercase()
        } else {
            this.separator
        }))
        when (val tryResult = this.printTime(dt.time(), wtr)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Formats the given date into the writer given.
     */
    public open fun <W : Write<W>> printDate(date: Date, wtr: W): Result<Unit, Error> {
        val FMT_YEAR_POSITIVE: DecimalFormatter = DecimalFormatter.new().padding(4)
        val FMT_YEAR_NEGATIVE: DecimalFormatter = DecimalFormatter.new().padding(6)
        val FMT_TWO: DecimalFormatter = DecimalFormatter.new().padding(2)
        if (date.year() >= 0.toShort()) {
            when (val tryResult = wtr.writeInt(FMT_YEAR_POSITIVE, date.year())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        } else {
            when (val tryResult = wtr.writeInt(FMT_YEAR_NEGATIVE, date.year())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        }
        wtr.writeStr("-")
        when (val tryResult = wtr.writeInt(FMT_TWO, date.month())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr.writeStr("-")
        when (val tryResult = wtr.writeInt(FMT_TWO, date.day())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Formats the given time into the writer given.
     */
    public open fun <W : Write<W>> printTime(time: Time, wtr: W): Result<Unit, Error> {
        val FMT_TWO: DecimalFormatter = DecimalFormatter.new().padding(2)
        val FMT_FRACTION: FractionalFormatter = FractionalFormatter.new()
        when (val tryResult = wtr.writeInt(FMT_TWO, time.hour())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr.writeStr(":")
        when (val tryResult = wtr.writeInt(FMT_TWO, time.minute())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr.writeStr(":")
        when (val tryResult = wtr.writeInt(FMT_TWO, time.second())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        val fractionalNanosecond = time.subsecNanosecond()
        if (run { val optRecv0 = this.precision; val optDefault0 = fractionalNanosecond != 0; if (optRecv0 != null) optRecv0.let({ p -> p > 0 }) else optDefault0 }) {
            wtr.writeStr(".")
            when (val tryResult = wtr.writeFraction(FMT_FRACTION.precision(this.precision), fractionalNanosecond)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Formats the given time zone into the writer given.
     */
    public open fun <W : Write<W>> printTimeZone(tz: TimeZone, wtr: W): Result<Unit, Error> {
        when (val matchVal = tz.ianaName()) {
            null -> {}
            else -> {
                val ianaName = matchVal
                return run { wtr.writeStr(ianaName); Result.Ok<Unit, Error>(Unit) }
            }
        }
        if (tz.isUnknown()) {
            return run { wtr.writeStr("Etc/Unknown"); Result.Ok<Unit, Error>(Unit) }
        }
        when (val matchVal1 = tz.toFixedOffset()) {
            is Result.Ok<*, *> -> {
                val offset = matchVal1.okValue()
                return this.printOffsetFullPrecision(offset, wtr)
            }
            else -> {}
        }
        // We get this on `alloc` because we format the POSIX time zone into a
        // `String` first. See the note below.
        //
        // This is generally okay because there is no current (2025-02-28) way
        // to create a `TimeZone` that is *only* a POSIX time zone in core-only
        // environments. (All you can do is create a TZif time zone, which may
        // contain a POSIX time zone, but `tz.posixTz()` would still return
        // `None` in that case.)
        when (val matchVal2 = tz.posixTz()) {
            null -> {}
            else -> {
                val posixTz = matchVal2
                // This is pretty unfortunate, but at time of writing, I
                // didn't see an easy way to make the `Display` impl for
                // `PosixTimeZone` automatically work with
                // `jiff.fmt.Write` without allocating a new string. As
                // far as I can see, I either have to duplicate the code or
                // make it generic in some way. I judged neither to be worth
                // doing for such a rare case. ---AG
                val s = ToString.toString(posixTz)
                return run { wtr.writeStr(s); Result.Ok<Unit, Error>(Unit) }
            }
        }
        // Ideally this never actually happens, but it can, and there
        // are likely system configurations out there in which it does.
        // I can imagine "lightweight" installations that just have a
        // `/ etc / localtime` as a TZif file that doesn't point to any IANA time
        // zone. In which case, serializing a time zone probably doesn't make
        // much sense.
        //
        // Anyway, if you're seeing this error and think there should be a
        // different behavior, please file an issue.
        return Result.Err<Unit, Error>(err("time zones without IANA identifiers that aren't either fixed offsets or a POSIX time zone can't be serialized (this typically occurs when this is a system time zone derived from `/etc/localtime` on Unix systems that isn't symlinked to an entry in `/usr/share/zoneinfo`)"))
    }

    public open fun <W : Write<W>> printPieces(pieces: Pieces, wtr: W): Result<Unit, Error> {
        when (val matchVal1 = pieces.time()) {
            null -> {
                when (val matchVal = pieces.offset()) {
                    null -> {
                        // We have no time and no offset, so we can just write the date.
                        // It's okay to write this followed by an annotation, e.g.,
                        // `2025 - 01 - 02[America / NewYork]` or even `2025 - 01 - 02[- 05: 00]`.
                        when (val tryResult = this.printDate(pieces.date(), wtr)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                    }
                    else -> {
                        val poffset = matchVal
                        // In this case, we have an offset but no time component. Since
                        // `2025 - 01 - 02 - 05: 00` isn't valid, we forcefully write out the
                        // default time (which is what would be assumed anyway).
                        val dt = DateTime.fromParts(pieces.date(), Time.midnight())
                        when (val tryResult = this.printDatetime(dt, wtr)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                        when (val tryResult = this.printPiecesOffset(poffset, wtr)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                    }
                }
            }
            else -> {
                val time = matchVal1
                val dt1 = DateTime.fromParts(pieces.date(), time)
                when (val tryResult = this.printDatetime(dt1, wtr)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                when (val matchVal2 = pieces.offset()) {
                    null -> {}
                    else -> {
                        val poffset1 = matchVal2
                        when (val tryResult = this.printPiecesOffset(poffset1, wtr)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                    }
                }
            }
        }
        // For the time zone annotation, a `Pieces` gives us the annotation
        // name or offset directly, where as with `Zoned`, we have a
        // `TimeZone`. So we hand-roll our own formatter directly from the
        // annotation.
        when (val matchVal3 = pieces.timeZoneAnnotation()) {
            null -> {}
            else -> {
                val ann = matchVal3
                // Note that we explicitly ignore `self.rfc9557` here, since with
                // `Pieces`, the annotation has been explicitly provided. Also,
                // at time of writing, `self.rfc9557` is always enabled anyway.
                wtr.writeStr("[")
                if (ann.isCritical()) {
                    wtr.writeStr("!")
                }
                when (val matchVal4 = ann.kind()) {
                    is TimeZoneAnnotationKind.Named -> {
                        val (name) = matchVal4
                        wtr.writeStr(name)
                    }
                    is TimeZoneAnnotationKind.Offset -> {
                        val (offset) = matchVal4
                        when (val tryResult = this.printOffsetRounded(offset, wtr)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                    }
                }
                wtr.writeStr("]")
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Formats the given "pieces" offset into the writer given.
     */
    public open fun <W : Write<W>> printPiecesOffset(poffset: PiecesOffset, wtr: W): Result<Unit, Error> =
        when (poffset) {
            PiecesOffset.Zulu -> this.printZulu(wtr)
            is PiecesOffset.Numeric -> {
                val (noffset) = poffset
                if (noffset.offset().isZero() && noffset.isNegative()) {
                    run { wtr.writeStr("-00:00"); Result.Ok<Unit, Error>(Unit) }
                } else {
                    this.printOffsetRounded(noffset.offset(), wtr)
                }
            }
        }

    /**
     * Formats the given offset into the writer given.
     *
     * If the given offset has non-zero seconds, then they are rounded to
     * the nearest minute.
     */
    public open fun <W : Write<W>> printOffsetRounded(offset: Offset, wtr: W): Result<Unit, Error> {
        val FMT_TWO: DecimalFormatter = DecimalFormatter.new().padding(2)
        wtr.writeStr(if (offset.isNegative()) {
            "-"
        } else {
            "+"
        })
        var hours = offset.partHoursRanged().abs().get()
        var minutes = offset.partMinutesRanged().abs().get()
        // RFC 3339 requires that time zone offsets are an integral number
        // of minutes. While rounding based on seconds doesn't seem clearly
        // indicated, the `1937 - 01 - 01T12: 00: 27.87 + 00: 20` example seems
        // to suggest that the number of minutes should be "as close as
        // possible" to the actual offset. So we just do basic rounding
        // here.
        if (offset.partSecondsRanged().abs() >= 30) {
            if (minutes == 59) {
                hours = hours.saturatingAdd(1)
                minutes = 0
            } else {
                minutes = minutes.saturatingAdd(1)
            }
        }
        when (val tryResult = wtr.writeInt(FMT_TWO, hours)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr.writeStr(":")
        when (val tryResult = wtr.writeInt(FMT_TWO, minutes)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Formats the given offset into the writer given.
     *
     * If the given offset has non-zero seconds, then they are emitted as a
     * third `:`-delimited component of the offset. If seconds are zero, then
     * only the hours and minute components are emitted.
     */
    public open fun <W : Write<W>> printOffsetFullPrecision(offset: Offset, wtr: W): Result<Unit, Error> {
        val FMT_TWO: DecimalFormatter = DecimalFormatter.new().padding(2)
        wtr.writeStr(if (offset.isNegative()) {
            "-"
        } else {
            "+"
        })
        val hours = offset.partHoursRanged().abs().get()
        val minutes = offset.partMinutesRanged().abs().get()
        val seconds = offset.partSecondsRanged().abs().get()
        when (val tryResult = wtr.writeInt(FMT_TWO, hours)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr.writeStr(":")
        when (val tryResult = wtr.writeInt(FMT_TWO, minutes)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        if (seconds > 0) {
            wtr.writeStr(":")
            when (val tryResult = wtr.writeInt(FMT_TWO, seconds)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Prints the "zulu" indicator.
     *
     * This should only be used when the offset is not known. For example,
     * when printing a `Timestamp`.
     */
    public open fun <W : Write<W>> printZulu(wtr: W): Result<Unit, Error> =
        run {
wtr.writeStr(if (this.lowercase) {
            "z"
        } else {
            "Z"
        })
Result.Ok<Unit, Error>(Unit)
}

    /**
     * Formats the given time zone name into the writer given as an RFC 9557
     * time zone annotation.
     *
     * This is a no-op when RFC 9557 support isn't enabled. And when the given
     * time zone is not an IANA time zone name, then the offset is printed
     * instead. (This means the offset will be printed twice, which is indeed
     * an intended behavior of RFC 9557 for cases where a time zone name is
     * not used or unavailable.)
     */
    public open fun <W : Write<W>> printTimeZoneAnnotation(timeZone: TimeZone, offset: Offset, wtr: W): Result<Unit, Error> {
        if (!this.rfc9557) {
            return Result.Ok<Unit, Error>(Unit)
        }
        wtr.writeStr("[")
        when (val matchVal = timeZone.ianaName()) {
            null -> {
                when (val tryResult = this.printOffsetRounded(offset, wtr)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
            else -> {
                val ianaName = matchVal
                wtr.writeStr(ianaName)
            }
        }
        wtr.writeStr("]")
        return Result.Ok<Unit, Error>(Unit)
    }

    public companion object {
        public fun new(): DateTimePrinter = DateTimePrinter(lowercase = false, separator = 84u.toUByte(), rfc9557 = true, precision = null)

        public fun default(): DateTimePrinter = DateTimePrinter.new()
    }
}

/**
 * A printer for Temporal spans.
 *
 * Note that in Temporal, a "span" is called a "duration."
 */
public open class SpanPrinter(
    /**
     * Whether to use lowercase unit designators.
     */
    public var lowercase: Boolean,
) {
    /**
     * Use lowercase for unit designator labels.
     *
     * By default, unit designator labels are written in uppercase.
     */
    public open fun lowercase(yes: Boolean): SpanPrinter = SpanPrinter(lowercase = yes)

    /**
     * Print the given span to the writer given.
     *
     * This only returns an error when the given writer returns an error.
     */
    public open fun <W : Write<W>> printSpan(span: Span, wtr: W): Result<Unit, Error> {
        val FMT_INT: DecimalFormatter = DecimalFormatter.new()
        val FMT_FRACTION: FractionalFormatter = FractionalFormatter.new()
        if (span.isNegative()) {
            wtr.writeStr("-")
        }
        wtr.writeStr("P")
        var nonZeroGreaterThanSecond = false
        if (span.getYearsRanged() != 0) {
            when (val tryResult = wtr.writeInt(FMT_INT, span.getYearsRanged().get().abs())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            wtr.writeChar(this.label('Y'))
            nonZeroGreaterThanSecond = true
        }
        if (span.getMonthsRanged() != 0) {
            when (val tryResult = wtr.writeInt(FMT_INT, span.getMonthsRanged().get().abs())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            wtr.writeChar(this.label('M'))
            nonZeroGreaterThanSecond = true
        }
        if (span.getWeeksRanged() != 0) {
            when (val tryResult = wtr.writeInt(FMT_INT, span.getWeeksRanged().get().abs())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            wtr.writeChar(this.label('W'))
            nonZeroGreaterThanSecond = true
        }
        if (span.getDaysRanged() != 0) {
            when (val tryResult = wtr.writeInt(FMT_INT, span.getDaysRanged().get().abs())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            wtr.writeChar(this.label('D'))
            nonZeroGreaterThanSecond = true
        }
        var printedTimePrefix = false
        if (span.getHoursRanged() != 0) {
            if (!printedTimePrefix) {
                wtr.writeStr("T")
                printedTimePrefix = true
            }
            when (val tryResult = wtr.writeInt(FMT_INT, span.getHoursRanged().get().abs())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            wtr.writeChar(this.label('H'))
            nonZeroGreaterThanSecond = true
        }
        if (span.getMinutesRanged() != 0) {
            if (!printedTimePrefix) {
                wtr.writeStr("T")
                printedTimePrefix = true
            }
            when (val tryResult = wtr.writeInt(FMT_INT, span.getMinutesRanged().get().abs())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            wtr.writeChar(this.label('M'))
            nonZeroGreaterThanSecond = true
        }
        // ISO 8601 (and Temporal) don't support writing out milliseconds,
        // microseconds or nanoseconds as separate components like for all
        // the other units. Instead, they must be incorporated as fractional
        // seconds. But we only want to do that work if we need to.
        val (seconds, millis, micros, nanos) = listOf(span.getSecondsRanged().abs(), span.getMillisecondsRanged().abs(), span.getMicrosecondsRanged().abs(), span.getNanosecondsRanged().abs())
        if ((seconds != 0 || !nonZeroGreaterThanSecond) && millis == 0 && micros == 0 && nanos == 0) {
            if (!printedTimePrefix) {
                wtr.writeStr("T")
            }
            when (val tryResult = wtr.writeInt(FMT_INT, seconds.get())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            wtr.writeChar(this.label('S'))
        } else if (millis != 0 || micros != 0 || nanos != 0) {
            if (!printedTimePrefix) {
                wtr.writeStr("T")
            }
            // We want to combine our seconds, milliseconds, microseconds and
            // nanoseconds into one single value in terms of nanoseconds. Then
            // we can "balance" that out so that we have a number of seconds
            // and a number of nanoseconds not greater than 1 second. (Which is
            // our fraction.)
            val combinedAsNanos = SpanSecondsOrLowerNanoseconds.rfrom(nanos) + (SpanSecondsOrLowerNanoseconds.rfrom(micros) * NANOS_PER_MICRO) + (SpanSecondsOrLowerNanoseconds.rfrom(millis) * NANOS_PER_MILLI) + (SpanSecondsOrLowerNanoseconds.rfrom(seconds) * NANOS_PER_SECOND)
            val fractionSecond = SpanSecondsOrLower.rfrom(combinedAsNanos / NANOS_PER_SECOND)
            val fractionNano = SubsecNanosecond.rfrom(combinedAsNanos % NANOS_PER_SECOND)
            when (val tryResult = wtr.writeInt(FMT_INT, fractionSecond.get())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            if (fractionNano != 0) {
                wtr.writeStr(".")
                when (val tryResult = wtr.writeFraction(FMT_FRACTION, fractionNano.get())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
            wtr.writeChar(this.label('S'))
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Print the given signed duration to the writer given.
     *
     * This only returns an error when the given writer returns an error.
     */
    public open fun <W : Write<W>> printDuration(dur: SignedDuration, wtr: W): Result<Unit, Error> {
        val FMT_INT: DecimalFormatter = DecimalFormatter.new()
        val FMT_FRACTION: FractionalFormatter = FractionalFormatter.new()
        var nonZeroGreaterThanSecond = false
        if (dur.isNegative()) {
            wtr.writeStr("-")
        }
        wtr.writeStr("PT")
        var secs = dur.asSecs()
        // OK because subsecNanos -999_999_999<=nanos<=999_999_999.
        val nanos = dur.subsecNanos().abs()
        // OK because guaranteed to be bigger than i64.Min.
        val hours = (secs / (60L * 60L)).abs()
        secs %= 60L * 60L
        // OK because guaranteed to be bigger than i64.Min.
        val minutes = (secs / 60L).abs()
        // OK because guaranteed to be bigger than i64.Min.
        secs = (secs % 60L).abs()
        if (hours != 0) {
            when (val tryResult = wtr.writeInt(FMT_INT, hours)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            wtr.writeChar(this.label('H'))
            nonZeroGreaterThanSecond = true
        }
        if (minutes != 0) {
            when (val tryResult = wtr.writeInt(FMT_INT, minutes)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            wtr.writeChar(this.label('M'))
            nonZeroGreaterThanSecond = true
        }
        if ((secs != 0L || !nonZeroGreaterThanSecond) && nanos == 0) {
            when (val tryResult = wtr.writeInt(FMT_INT, secs)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            wtr.writeChar(this.label('S'))
        } else if (nanos != 0) {
            when (val tryResult = wtr.writeInt(FMT_INT, secs)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            wtr.writeStr(".")
            when (val tryResult = wtr.writeFraction(FMT_FRACTION, nanos)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            wtr.writeChar(this.label('S'))
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Converts the uppercase unit designator label to lowercase if this
     * printer is configured to use lowercase. Otherwise the label is returned
     * unchanged.
     */
    public open fun label(upper: Char): Char {
        check(upper.isAscii())
        return if (this.lowercase) {
            upper.toAsciiLowercase()
        } else {
            upper
        }
    }

    public companion object {
        /**
         * Create a new Temporal span printer with the default configuration.
         */
        public fun new(): SpanPrinter = SpanPrinter(lowercase = false)
    }
}
