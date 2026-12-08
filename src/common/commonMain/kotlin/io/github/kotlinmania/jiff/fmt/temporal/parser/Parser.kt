// port-lint: source fmt/temporal/parser.rs
package io.github.kotlinmania.jiff.fmt.temporal.parser

import io.github.kotlinmania.jiff.civil.date.Date
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.civil.time.Time
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.fmt.Parsed
import io.github.kotlinmania.jiff.fmt.offset.ParsedOffset
import io.github.kotlinmania.jiff.fmt.offset.Parser
import io.github.kotlinmania.jiff.fmt.rfc9557.ParsedAnnotations
import io.github.kotlinmania.jiff.fmt.temporal.pieces.Pieces
import io.github.kotlinmania.jiff.fmt.util.fractionalTimeToDuration
import io.github.kotlinmania.jiff.fmt.util.fractionalTimeToSpan
import io.github.kotlinmania.jiff.fmt.util.parseTemporalFraction
import io.github.kotlinmania.jiff.signedduration.SignedDuration
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.ambiguous.AmbiguousZoned
import io.github.kotlinmania.jiff.tz.ambiguous.Disambiguation
import io.github.kotlinmania.jiff.tz.db.TimeZoneDatabase
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.tz.offset.OffsetConflict
import io.github.kotlinmania.jiff.tz.posix.PosixTimeZone
import io.github.kotlinmania.jiff.tz.posix.PosixTimeZoneOwned
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.escape.Bytes
import io.github.kotlinmania.jiff.util.parse.i64
import io.github.kotlinmania.jiff.util.parse.slicer
import io.github.kotlinmania.jiff.util.parse.split
import io.github.kotlinmania.jiff.util.t.Day
import io.github.kotlinmania.jiff.util.t.Hour
import io.github.kotlinmania.jiff.util.t.Minute
import io.github.kotlinmania.jiff.util.t.Month
import io.github.kotlinmania.jiff.util.t.NoUnits
import io.github.kotlinmania.jiff.util.t.Second
import io.github.kotlinmania.jiff.util.t.Sign
import io.github.kotlinmania.jiff.util.t.SubsecNanosecond
import io.github.kotlinmania.jiff.util.t.Year
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.core.char.methods.isAsciiDigit
import io.github.kotlinmania.rustlang.core.char.methods.isAsciiWhitespace
import io.github.kotlinmania.rustlang.core.mem.get
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.num.checkedMul
import io.github.kotlinmania.rustlang.core.num.checkedSub
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len

/**
 * The datetime components parsed from a string.
 */
public open class ParsedDateTime(
    /**
     * The original input that the datetime was parsed from.
     */
    public var input: Bytes,
    /**
     * A required civil date.
     */
    public var date: ParsedDate,
    /**
     * An optional civil time.
     */
    public var time: ParsedTime?,
    /**
     * An optional UTC offset.
     */
    public var offset: ParsedOffset?,
    /**
     * An optional RFC 9557 annotations parsed.
     *
     * An empty `ParsedAnnotations` is valid and possible, so this bakes
     * optionality into the type and doesn't need to be an `Option` itself.
     */
    public var annotations: ParsedAnnotations,
) {
    public open fun toPieces(): Result<Pieces, Error> {
        var pieces = Pieces.from(this.date.date)
        when (val matchVal = this.time) {
            null -> {}
            else -> {
                val time = matchVal
                pieces = pieces.withTime(time.time)
            }
        }
        when (val matchVal1 = this.offset) {
            null -> {}
            else -> {
                val offset = matchVal1
                pieces = pieces.withOffset(when (val tryResult = offset.toPiecesOffset()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Pieces, Error>(tryResult.errValue()) })
            }
        }
        when (val matchVal2 = when (val tryResult = this.annotations.toTimeZoneAnnotation()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Pieces, Error>(tryResult.errValue()) }) {
            null -> {}
            else -> {
                val ann = matchVal2
                pieces = pieces.withTimeZoneAnnotation(ann)
            }
        }
        return Result.Ok<Pieces, Error>(pieces)
    }

    public open fun toZoned(db: TimeZoneDatabase, offsetConflict: OffsetConflict, disambiguation: Disambiguation): Result<Zoned, Error> {
        return when (val tryResult = this.toAmbiguousZoned(db, offsetConflict)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Zoned, Error>(tryResult.errValue()) }.disambiguate(disambiguation)
    }

    public open fun toAmbiguousZoned(db: TimeZoneDatabase, offsetConflict: OffsetConflict): Result<AmbiguousZoned, Error> {
        val time = run { val optRecv0 = this.time; val optDefault0 = Time.midnight(); if (optRecv0 != null) optRecv0.let({ p -> p.time }) else optDefault0 }
        val dt = DateTime.fromParts(this.date.date, time)
        // We always require a time zone when parsing a zoned instant.
        val tzAnnotation =
            when (val tryResult = when (val tryResult = this.annotations.toTimeZoneAnnotation()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<AmbiguousZoned, Error>(tryResult.errValue()) }.okOrElse({
                err("failed to find time zone in square brackets in {:?}, which is required for parsing a zoned instant", this.input)
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<AmbiguousZoned, Error>(tryResult.errValue()) }
        val tz = when (val tryResult = tzAnnotation.toTimeZoneWith(db)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<AmbiguousZoned, Error>(tryResult.errValue()) }
        // If there's no offset, then our only choice, regardless of conflict
        // resolution preference, is to use the time zone. That is, there is no
        // possible conflict.
        val parsedOffset = this.offset ?: return Result.Ok<AmbiguousZoned, Error>(tz.intoAmbiguousZoned(dt))
        if (parsedOffset.isZulu()) {
            // When `Z` is used, that means the offset to local time is not
            // known. In this case, there really can't be a conflict because
            // there is an explicit acknowledgment that the offset could be
            // anything. So we just always accept `Z` as if it were `UTC` and
            // respect that. If we didn't have this special check, we'd fall
            // below and the `Z` would just be treated as `+ 00: 00`, which would
            // likely result in `OffsetConflict.Reject` raising an error.
            // (Unless the actual correct offset at the time is `+ 00: 00` for
            // the time zone parsed.)
            return OffsetConflict.AlwaysOffset.resolve(dt, Offset.UTC, tz).withContext({
                err("parsing {input:?} failed", input = this.input)
            })
        }
        val offset = when (val tryResult = parsedOffset.toOffset()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<AmbiguousZoned, Error>(tryResult.errValue()) }
        val isEqual =
            closure1@{ parsed: Offset, candidate: Offset ->
                // If they're equal down to the second, then no amount of rounding
                // or whatever should change that.
                if (parsed == candidate) {
                    return@closure1 true
                }
                // If the candidate offset we're considering is a whole minute,
                // then we never need rounding.
                if (candidate.partSecondsRanged() == 0) {
                    return@closure1 parsed == candidate
                }
                val candidate1 = when (val tryResult = candidate.round(Unit.Minute)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> // This is a degenerate case and this is the only sensible
    // thing to do.
    return@closure1 parsed == candidate }
                parsed == candidate1
            }
        return offsetConflict.resolveWith(dt, offset, tz, isEqual).withContext({ err("parsing {input:?} failed", input = this.input) })
    }

    public open fun toTimestamp(): Result<Timestamp, Error> {
        val time = when (val tryResult = (this.time?.let({ p -> p.time })?.let { Result.Ok<Any, Error>(it) } ?: Result.Err<Any, Error>(err("failed to find time component in {:?}, which is required for parsing a timestamp", this.input)))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
        val parsedOffset = when (val tryResult = (this.offset?.let { Result.Ok<ParsedOffset, Error>(it) } ?: Result.Err<ParsedOffset, Error>(err("failed to find offset component in {:?}, which is required for parsing a timestamp", this.input)))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
        val offset = when (val tryResult = parsedOffset.toOffset()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
        val dt = DateTime.fromParts(this.date.date, time)
        val timestamp =
            when (val tryResult = offset.toTimestamp(dt).withContext({
                err("failed to convert civil datetime to timestamp with offset {offset}")
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
        return Result.Ok<Timestamp, Error>(timestamp)
    }

    public open fun toDatetime(): Result<DateTime, Error> {
        if ((this.offset?.let({ o -> o.isZulu() }) ?: false)) {
            return Result.Err<DateTime, Error>(err("cannot parse civil date from string with a Zulu offset, parse as a `Timestamp` and convert to a civil datetime instead"))
        }
        return Result.Ok<DateTime, Error>(DateTime.fromParts(this.date.date, this.time()))
    }

    public open fun toDate(): Result<Date, Error> {
        if ((this.offset?.let({ o -> o.isZulu() }) ?: false)) {
            return Result.Err<Date, Error>(err("cannot parse civil date from string with a Zulu offset, parse as a `Timestamp` and convert to a civil date instead"))
        }
        return Result.Ok<Date, Error>(this.date.date)
    }

    public open fun time(): Time = run { val optRecv2 = this.time?.let({ p -> p.time }); val optDefault2 = Time.midnight(); optRecv2 ?: optDefault2 }

    public open fun fmt(f: StringBuilder) {
        f.append((this.input).toString())
    }

    public companion object
}

/**
 * The result of parsing a Gregorian calendar civil date.
 */
public open class ParsedDate(
    /**
     * The original input that the date was parsed from.
     */
    public var input: Bytes,
    /**
     * The actual parsed date.
     */
    public var date: Date,
) {
    public open fun fmt(f: StringBuilder) {
        f.append((this.input).toString())
    }

    public companion object
}

/**
 * The result of parsing a 24-hour civil time.
 */
public open class ParsedTime(
    /**
     * The original input that the time was parsed from.
     */
    public var input: Bytes,
    /**
     * The actual parsed time.
     */
    public var time: Time,
    /**
     * Whether the time was parsed in extended format or not.
     */
    public var extended: Boolean,
) {
    public open fun toTime(): Time = this.time

    public open fun fmt(f: StringBuilder) {
        f.append((this.input).toString())
    }

    public companion object
}

public open class ParsedTimeZone(
    /**
     * The original input that the time zone was parsed from.
     */
    public var input: Bytes,
    /**
     * The kind of time zone parsed.
     */
    public var kind: ParsedTimeZoneKind,
) {
    public open fun fmt(f: StringBuilder) {
        f.append((this.input).toString())
    }

    public open fun intoTimeZone(db: TimeZoneDatabase): Result<TimeZone, Error> {
        return when (val matchVal = this.kind) {
            is ParsedTimeZoneKind.Named -> {
                val (ianaName) = matchVal
                val tz =
                    when (val tryResult = db.get(ianaName).withContext({
                        err("parsed apparent IANA time zone identifier {iana_name} from {input}, but the tzdb lookup failed", input = this.input)
                    })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<TimeZone, Error>(tryResult.errValue()) }
                Result.Ok<TimeZone, Error>(tz)
            }
            is ParsedTimeZoneKind.Offset -> {
                val (poff) = matchVal
                val offset =
                    when (val tryResult = poff.toOffset().withContext({
                        err("offset successfully parsed from {input}, but failed to convert to numeric `Offset`", input = this.input)
                    })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<TimeZone, Error>(tryResult.errValue()) }
                Result.Ok<TimeZone, Error>(TimeZone.fixed(offset))
            }
            is ParsedTimeZoneKind.Posix -> {
                val (posixTz) = matchVal
                Result.Ok<TimeZone, Error>(TimeZone.fromPosixTz(posixTz))
            }
        }
    }

    public companion object
}

public sealed class ParsedTimeZoneKind {
    public data class Named(public var value: String) : ParsedTimeZoneKind()
    public data class Offset(public var value: ParsedOffset) : ParsedTimeZoneKind()
    public data class Posix(public var value: PosixTimeZoneOwned) : ParsedTimeZoneKind()
}

/**
 * A parser for Temporal datetimes.
 */
public open class DateTimeParser(
    /**
     * There are currently no configuration options for this parser.
     */
    public var priv: Unit,
) {
    // TemporalDateTimeString[Zoned] :::
    // AnnotatedDateTime[?Zoned]
    //
    // AnnotatedDateTime[Zoned] :::
    // [~Zoned] DateTime TimeZoneAnnotation[opt] Annotations[opt]
    // [+Zoned] DateTime TimeZoneAnnotation Annotations[opt]
    //
    // DateTime :::
    // Date
    // Date DateTimeSeparator TimeSpec DateTimeUTCOffset[opt]
    public open fun parseTemporalDatetime(input: List<UByte>): Result<Parsed<ParsedDateTime>, Error> {
        val mkslice = slicer(input)
        val structVal = when (val tryResult = this.parseDateSpec(input)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedDateTime>, Error>(tryResult.errValue()) }
        val date = structVal.value
        val input1 = structVal.input
        if (input1.isEmpty()) {
            val value = ParsedDateTime(input = Bytes(mkslice(input1)), date = date, time = null, offset = null, annotations = ParsedAnnotations.none())
            return Result.Ok<Parsed<ParsedDateTime>, Error>(Parsed(value = value, input = input1))
        }
        val (time1, offset1, input5) =
            if (!when (input1[0]) {
                32u.toUByte(), 84u.toUByte(), 116u.toUByte() -> true
                else -> false
            }) {
                Triple(null, null, input1)
            } else {
                val input2 = input1[1 until input1.size]
                // If there's a separator, then we must parse a time and we are
                // *allowed* to parse an offset. But without a separator, we don't
                // support offsets. Just annotations (which are parsed below).
                val structVal1 = when (val tryResult = this.parseTimeSpec(input2)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedDateTime>, Error>(tryResult.errValue()) }
                val time = structVal1.value
                val input3 = structVal1.input
                val structVal2 = when (val tryResult = this.parseOffset(input3)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedDateTime>, Error>(tryResult.errValue()) }
                val offset = structVal2.value
                val input4 = structVal2.input
                Triple(time, offset, input4)
            }
        val structVal3 = when (val tryResult = this.parseAnnotations(input5)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedDateTime>, Error>(tryResult.errValue()) }
        val annotations = structVal3.value
        val input6 = structVal3.input
        val value1 = ParsedDateTime(input = Bytes(mkslice(input6)), date = date, time = time1, offset = offset1, annotations = annotations)
        return Result.Ok<Parsed<ParsedDateTime>, Error>(Parsed(value = value1, input = input6))
    }

    // TemporalTimeString :::
    // AnnotatedTime
    // AnnotatedDateTimeTimeRequired
    //
    // AnnotatedTime :::
    // TimeDesignator TimeSpec
    // DateTimeUTCOffset[opt]
    // TimeZoneAnnotation[opt]
    // Annotations[opt]
    // TimeSpecWithOptionalOffsetNotAmbiguous TimeZoneAnnotation[opt]
    // Annotations[opt]
    //
    // TimeSpecWithOptionalOffsetNotAmbiguous :::
    // TimeSpec DateTimeUTCOffsetopt (but not one of ValidMonthDay or DateSpecYearMonth)
    //
    // TimeDesignator ::: one of
    // T t
    public open fun parseTemporalTime(input: List<UByte>): Result<Parsed<ParsedTime>, Error> {
        var input1 = input
        val mkslice = slicer(input1)
        if (input1.startsWith("T".encodeToByteArray()) || input1.startsWith("t".encodeToByteArray())) {
            input1 = ((input1).subList(1, (input1).size))
            val structVal = when (val tryResult = this.parseTimeSpec(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedTime>, Error>(tryResult.errValue()) }
            val time = structVal.value
            val input2 = structVal.input
            val structVal1 = when (val tryResult = this.parseOffset(input2)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedTime>, Error>(tryResult.errValue()) }
            val offset = structVal1.value
            val input3 = structVal1.input
            if (offset.mapOr(false, { o -> o.isZulu() })) {
                return Result.Err<Parsed<ParsedTime>, Error>(err("cannot parse civil time from string with a Zulu offset, parse as a `Timestamp` and convert to a civil time instead"))
            }
            val structVal2 = when (val tryResult = this.parseAnnotations(input3)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedTime>, Error>(tryResult.errValue()) }
            val input4 = structVal2.input
            return Result.Ok<Parsed<ParsedTime>, Error>(Parsed(value = time, input = input4))
        }
        // We now look for a full datetime and extract the time from that.
        // We do this before looking for a non-T time-only component because
        // otherwise things like `2024 - 06 - 01T01: 02: 03` end up having `2024 - 06`
        // parsed as a `HHMM - OFFSET` time, and then result in an "ambiguous"
        // error.
        //
        // This is largely a result of us trying to parse a time off of the
        // beginning of the input without assuming that the time must consume
        // the entire input.
        when (val matchVal = this.parseTemporalDatetime(input1)) {
            is Result.Ok<*, *> -> {
                val parsed = matchVal.okValue()
                val dt = parsed.value
                val input5 = parsed.input
                if (dt.offset.mapOr(false, { o -> o.isZulu() })) {
                    return Result.Err<Parsed<ParsedTime>, Error>(err("cannot parse plain time from full datetime string with a Zulu offset, parse as a `Timestamp` and convert to a plain time instead"))
                }
                val time1 = dt.time ?: return Result.Err<Parsed<ParsedTime>, Error>(err("successfully parsed date from {parsed:?}, but no time component was found", parsed = dt.input))
                return Result.Ok<Parsed<ParsedTime>, Error>(Parsed(value = time1, input = input5))
            }
            else -> {}
        }
        // At this point, we look for something that is a time that doesn't
        // start with a `T`. We need to check that it isn't ambiguous with a
        // possible date.
        val structVal3 = when (val tryResult = this.parseTimeSpec(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedTime>, Error>(tryResult.errValue()) }
        val time2 = structVal3.value
        val input6 = structVal3.input
        val structVal4 = when (val tryResult = this.parseOffset(input6)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedTime>, Error>(tryResult.errValue()) }
        val offset1 = structVal4.value
        val input7 = structVal4.input
        if (offset1.mapOr(false, { o -> o.isZulu() })) {
            return Result.Err<Parsed<ParsedTime>, Error>(err("cannot parse plain time from string with a Zulu offset, parse as a `Timestamp` and convert to a plain time instead"))
        }
        // The possible ambiguities occur with the time AND the
        // optional offset, so try to parse what we have so far as
        // either a "month-day" or a "year-month." If either succeeds,
        // then the time is ambiguous and we can report an error.
        //
        // ... but this can only happen when the time was parsed in
        // "basic" mode. i.e., without the `:` separators.
        if (!time2.extended) {
            val possiblyAmbiguous = mkslice(input7)
            if (this.parseMonthDay(possiblyAmbiguous).isOk()) {
                return Result.Err<Parsed<ParsedTime>, Error>(err("parsed time from {parsed:?} is ambiguous with a month-day date", parsed = Bytes(possiblyAmbiguous)))
            }
            if (this.parseYearMonth(possiblyAmbiguous).isOk()) {
                return Result.Err<Parsed<ParsedTime>, Error>(err("parsed time from {parsed:?} is ambiguous with a year-month date", parsed = Bytes(possiblyAmbiguous)))
            }
        }
        // OK... carry on.
        val structVal5 = when (val tryResult = this.parseAnnotations(input7)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedTime>, Error>(tryResult.errValue()) }
        val input8 = structVal5.input
        return Result.Ok<Parsed<ParsedTime>, Error>(Parsed(value = time2, input = input8))
    }

    public open fun parseTimeZone(input: List<UByte>): Result<Parsed<ParsedTimeZone>, Error> {
        var input1 = input
        val first = input1.first() ?: return Result.Err<Parsed<ParsedTimeZone>, Error>(err("an empty string is not a valid time zone"))
        val original = Bytes(input1)
        if (when (first) {
            43u.toUByte(), 45u.toUByte() -> true
            else -> false
        }) {
            val P: Parser = Parser.new().zulu(false).subminute(true).subsecond(false)
            val structVal = when (val tryResult = P.parse(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedTimeZone>, Error>(tryResult.errValue()) }
            val offset = structVal.value
            val input2 = structVal.input
            val kind = ParsedTimeZoneKind.Offset(offset)
            val value = ParsedTimeZone(input = original, kind = kind)
            return Result.Ok<Parsed<ParsedTimeZone>, Error>(Parsed(value = value, input = input2))
        }
        // Creates a "named" parsed time zone, generally meant to
        // be an IANA time zone identifier. We do this in a couple
        // different cases below, hence the helper function.
        val mknamed =
            closure3@{ consumed, remaining ->
                val tzid = when (val tryResult = String.fromUtf8(consumed)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return@closure3 Result.Err(err("found plausible IANA time zone identifier {input:?}, but it is not valid UTF-8", input1 = Bytes(consumed))) }
                val kind1 = ParsedTimeZoneKind.Named(tzid)
                val value1 = ParsedTimeZone(input = original, kind = kind1)
                Result.Ok(Parsed(value = value1, input = remaining))
            }
        // This part get tricky. The common case is absolutely an IANA time
        // zone identifer. So we try to parse something that looks like an IANA
        // tz id.
        //
        // In theory, IANA tz ids can never be valid POSIX TZ strings, since
        // POSIX TZ strings minimally require an offset in them (e.g., `EST5`)
        // and IANA tz ids aren't supposed to contain numbers. But there are
        // some legacy IANA tz ids (`EST5EDT`) that do contain numbers.
        //
        // However, the legacy IANA tz ids, like `EST5EDT`, are pretty much
        // nonsense as POSIX TZ strings since there is no DST transition rule.
        // So in cases of nonsense tz ids, we assume they are IANA tz ids.
        val mkconsumed = slicer(input1)
        var sawNumber = false
        while (true) {
            val byte = input1.first() ?: break
            if (byte.isAsciiWhitespace()) {
                break
            }
            sawNumber = sawNumber || byte.isAsciiDigit()
            input1 = ((input1).subList(1, (input1).size))
        }
        val consumed = mkconsumed(input1)
        if (!sawNumber) {
            return mknamed(consumed, input1)
        }
        return run {
            run {
                val matchVal = PosixTimeZone.parsePrefix(consumed)
                when (matchVal) { is Result.Ok<*, *> -> {
                    val okVal = matchVal.okValue()
                    val posixTz = okVal.first
                    val input3 = okVal.second
                    val kind1 = ParsedTimeZoneKind.Posix(posixTz)
                    val value1 = ParsedTimeZone(input = original, kind = kind1)
                    Result.Ok<Parsed<ParsedTimeZone>, Error>(Parsed(value = value1, input = input3))
                }; is Result.Err<*, *> -> {
                    mknamed(consumed, input1)
                } }
            }
        }
    }

    // Date :::
    // DateYear - DateMonth - DateDay
    // DateYear DateMonth DateDay
    public open fun parseDateSpec(input: List<UByte>): Result<Parsed<ParsedDate>, Error> {
        val mkslice = slicer(input)
        // Parse year component.
        val structVal = when (val tryResult = this.parseYear(input).withContext({
            err("failed to parse year in date {original:?}")
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedDate>, Error>(tryResult.errValue()) }
        val year = structVal.value
        val input1 = structVal.input
        val extended = input1.startsWith("-".encodeToByteArray())
        // Parse optional separator.
        val structVal1 = when (val tryResult = this.parseDateSeparator(input1, extended).context("failed to parse separator after year")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedDate>, Error>(tryResult.errValue()) }
        val input2 = structVal1.input
        // Parse month component.
        val structVal2 = when (val tryResult = this.parseMonth(input2).withContext({
            err("failed to parse month in date {original:?}")
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedDate>, Error>(tryResult.errValue()) }
        val month = structVal2.value
        val input3 = structVal2.input
        // Parse optional separator.
        val structVal3 = when (val tryResult = this.parseDateSeparator(input3, extended).context("failed to parse separator after month")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedDate>, Error>(tryResult.errValue()) }
        val input4 = structVal3.input
        // Parse day component.
        val structVal4 = when (val tryResult = this.parseDay(input4).withContext({
            err("failed to parse day in date {original:?}")
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedDate>, Error>(tryResult.errValue()) }
        val day = structVal4.value
        val input5 = structVal4.input
        val date =
            when (val tryResult = Date.newRanged(year, month, day).withContext({
                err("date parsed from {original:?} is not valid")
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedDate>, Error>(tryResult.errValue()) }
        val value = ParsedDate(input = Bytes(mkslice(input5)), date = date)
        return Result.Ok<Parsed<ParsedDate>, Error>(Parsed(value = value, input = input5))
    }

    // TimeSpec :::
    // TimeHour
    // TimeHour : TimeMinute
    // TimeHour TimeMinute
    // TimeHour : TimeMinute : TimeSecond TimeFraction[opt]
    // TimeHour TimeMinute TimeSecond TimeFraction[opt]
    public open fun parseTimeSpec(input: List<UByte>): Result<Parsed<ParsedTime>, Error> {
        val mkslice = slicer(input)
        // Parse hour component.
        val structVal = when (val tryResult = this.parseHour(input).withContext({
            err("failed to parse hour in time {original:?}")
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedTime>, Error>(tryResult.errValue()) }
        val hour = structVal.value
        val input1 = structVal.input
        val extended = input1.startsWith(":".encodeToByteArray())
        // Parse optional minute component.
        val structVal1 = this.parseTimeSeparator(input1, extended)
        val hasMinute = structVal1.value
        val input2 = structVal1.input
        if (!hasMinute) {
            val time = Time.newRanged(hour, Minute.N(0), Second.N(0), SubsecNanosecond.N(0))
            val value = ParsedTime(input = Bytes(mkslice(input2)), time = time, extended = extended)
            return Result.Ok<Parsed<ParsedTime>, Error>(Parsed(value = value, input = input2))
        }
        val structVal2 = when (val tryResult = this.parseMinute(input2).withContext({
            err("failed to parse minute in time {original:?}")
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedTime>, Error>(tryResult.errValue()) }
        val minute = structVal2.value
        val input3 = structVal2.input
        // Parse optional second component.
        val structVal3 = this.parseTimeSeparator(input3, extended)
        val hasSecond = structVal3.value
        val input4 = structVal3.input
        if (!hasSecond) {
            val time1 = Time.newRanged(hour, minute, Second.N(0), SubsecNanosecond.N(0))
            val value1 = ParsedTime(input = Bytes(mkslice(input4)), time = time1, extended = extended)
            return Result.Ok<Parsed<ParsedTime>, Error>(Parsed(value = value1, input = input4))
        }
        val structVal4 = when (val tryResult = this.parseSecond(input4).withContext({
            err("failed to parse second in time {original:?}")
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedTime>, Error>(tryResult.errValue()) }
        val second = structVal4.value
        val input5 = structVal4.input
        // Parse an optional fractional component.
        val structVal5 = when (val tryResult = parseTemporalFraction(input5).withContext({
            err("failed to parse fractional nanoseconds in time {original:?}")
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedTime>, Error>(tryResult.errValue()) }
        val nanosecond = structVal5.value
        val input6 = structVal5.input
        val time2 = Time.newRanged(hour, minute, second, nanosecond.unwrapOr(SubsecNanosecond.N(0)))
        val value2 = ParsedTime(input = Bytes(mkslice(input6)), time = time2, extended = extended)
        return Result.Ok<Parsed<ParsedTime>, Error>(Parsed(value = value2, input = input6))
    }

    // ValidMonthDay :::
    // DateMonth -[opt] 0 NonZeroDigit
    // DateMonth -[opt] 1 DecimalDigit
    // DateMonth -[opt] 2 DecimalDigit
    // DateMonth -[opt] 30 but not one of 0230 or 02-30
    // DateMonthWithThirtyOneDays -opt 31
    //
    // DateMonthWithThirtyOneDays ::: one of
    // 01 03 05 07 08 10 12
    //
    // NOTE: Jiff doesn't have a "month-day" type, but we still have a parsing
    // function for it so that we can detect ambiguous time strings.
    public open fun parseMonthDay(input: List<UByte>): Result<Parsed<Unit>, Error> {
        val input1 = input
        // Parse month component.
        val structVal = when (val tryResult = this.parseMonth(input1).withContext({
            err("failed to parse month in month-day {original:?}")
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Unit>, Error>(tryResult.errValue()) }
        val month = structVal.value
        var input2 = structVal.input
        // Skip over optional separator.
        if (input2.startsWith("-".encodeToByteArray())) {
            input2 = input2[1 until input2.size]
        }
        // Parse day component.
        val structVal1 = when (val tryResult = this.parseDay(input2).withContext({
            err("failed to parse day in month-day {original:?}")
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Unit>, Error>(tryResult.errValue()) }
        val day = structVal1.value
        val input3 = structVal1.input
        // Check that the month-day is valid. Since Temporal's month-day
        // permits 02-29, we use a leap year. The error message here is
        // probably confusing, but these errors should never be exposed to the
        // user.
        val year = Year.N(2024)
        when (val tryResult = Date.newRanged(year, month, day).withContext({
            err("month-day parsed from {original:?} is not valid")
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Unit>, Error>(tryResult.errValue()) }
        // We have a valid year-month. But we don't return it because we just
        // need to check validity.
        return Result.Ok<Parsed<Unit>, Error>(Parsed(value = Unit, input = input3))
    }

    // DateSpecYearMonth :::
    // DateYear -[opt] DateMonth
    //
    // NOTE: Jiff doesn't have a "year-month" type, but we still have a parsing
    // function for it so that we can detect ambiguous time strings.
    public open fun parseYearMonth(input: List<UByte>): Result<Parsed<Unit>, Error> {
        val input1 = input
        // Parse year component.
        val structVal = when (val tryResult = this.parseYear(input1).withContext({
            err("failed to parse year in date {original:?}")
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Unit>, Error>(tryResult.errValue()) }
        val year = structVal.value
        var input2 = structVal.input
        // Skip over optional separator.
        if (input2.startsWith("-".encodeToByteArray())) {
            input2 = input2[1 until input2.size]
        }
        // Parse month component.
        val structVal1 = when (val tryResult = this.parseMonth(input2).withContext({
            err("failed to parse month in month-day {original:?}")
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Unit>, Error>(tryResult.errValue()) }
        val month = structVal1.value
        val input3 = structVal1.input
        // Check that the year-month is valid. We just use a day of 1, since
        // every month in every year must have a day 1.
        val day = Day.N(1)
        when (val tryResult = Date.newRanged(year, month, day).withContext({
            err("year-month parsed from {original:?} is not valid")
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Unit>, Error>(tryResult.errValue()) }
        // We have a valid year-month. But we don't return it because we just
        // need to check validity.
        return Result.Ok<Parsed<Unit>, Error>(Parsed(value = Unit, input = input3))
    }

    // DateYear :::
    // DecimalDigit DecimalDigit DecimalDigit DecimalDigit
    // TemporalSign DecimalDigit DecimalDigit DecimalDigit DecimalDigit DecimalDigit DecimalDigit
    //
    // NOTE: I don't really like the fact that in order to write a negative
    // year, you need to use the six digit variant. Like, why not allow
    // `- 0001`? I'm not sure why, so for Chesterton's fence reasons, I'm
    // sticking with the Temporal spec. But I may loosen this in the future. We
    // should be careful not to introduce any possible ambiguities, though, I
    // don't think there are any?
    public open fun parseYear(input: List<UByte>): Result<Parsed<Year>, Error> {
        val structVal = this.parseYearSign(input)
        val sign = structVal.value
        val input1 = structVal.input
        return if (sign != null) {
            val sign1 = sign
            val (year, input2) =
                when (val tryResult = split(input1, 6).okOrElse({
                    err("expected six digit year (because of a leading sign), but found end of input")
                })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Year>, Error>(tryResult.errValue()) }
            val year1 =
                when (val tryResult = i64(year).withContext({
                    err("failed to parse {year:?} as year (a six digit integer)", year = Bytes(year))
                })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Year>, Error>(tryResult.errValue()) }
            val year2 = when (val tryResult = Year.tryNew("year", year1).context("year is not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Year>, Error>(tryResult.errValue()) }
            if (year2 == 0 && sign1 < 0) {
                return Result.Err<Parsed<Year>, Error>(err("year zero must be written without a sign or a positive sign, but not a negative sign"))
            }
            Result.Ok<Parsed<Year>, Error>(Parsed(value = year2 * sign1, input = input2))
        } else {
            val (year3, input3) =
                when (val tryResult = split(input1, 4).okOrElse({
                    err("expected four digit year (or leading sign for six digit year), but found end of input")
                })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Year>, Error>(tryResult.errValue()) }
            val year4 =
                when (val tryResult = i64(year3).withContext({
                    err("failed to parse {year:?} as year (a four digit integer)", year3 = Bytes(year3))
                })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Year>, Error>(tryResult.errValue()) }
            val year5 = when (val tryResult = Year.tryNew("year", year4).context("year is not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Year>, Error>(tryResult.errValue()) }
            Result.Ok<Parsed<Year>, Error>(Parsed(value = year5, input = input3))
        }
    }

    // DateMonth :::
    // 0 NonZeroDigit
    // 10
    // 11
    // 12
    public open fun parseMonth(input: List<UByte>): Result<Parsed<Month>, Error> {
        val (month, input1) =
            when (val tryResult = split(input, 2).okOrElse({
                err("expected two digit month, but found end of input")
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Month>, Error>(tryResult.errValue()) }
        val month1 =
            when (val tryResult = i64(month).withContext({
                err("failed to parse {month:?} as month (a two digit integer)", month = Bytes(month))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Month>, Error>(tryResult.errValue()) }
        val month2 = when (val tryResult = Month.tryNew("month", month1).context("month is not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Month>, Error>(tryResult.errValue()) }
        return Result.Ok<Parsed<Month>, Error>(Parsed(value = month2, input = input1))
    }

    // DateDay :::
    // 0 NonZeroDigit
    // 1 DecimalDigit
    // 2 DecimalDigit
    // 30
    // 31
    public open fun parseDay(input: List<UByte>): Result<Parsed<Day>, Error> {
        val (day, input1) =
            when (val tryResult = split(input, 2).okOrElse({
                err("expected two digit day, but found end of input")
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Day>, Error>(tryResult.errValue()) }
        val day1 =
            when (val tryResult = i64(day).withContext({
                err("failed to parse {day:?} as day (a two digit integer)", day = Bytes(day))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Day>, Error>(tryResult.errValue()) }
        val day2 = when (val tryResult = Day.tryNew("day", day1).context("day is not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Day>, Error>(tryResult.errValue()) }
        return Result.Ok<Parsed<Day>, Error>(Parsed(value = day2, input = input1))
    }

    // TimeHour :::
    // Hour
    //
    // Hour :::
    // 0 DecimalDigit
    // 1 DecimalDigit
    // 20
    // 21
    // 22
    // 23
    public open fun parseHour(input: List<UByte>): Result<Parsed<Hour>, Error> {
        val (hour, input1) =
            when (val tryResult = split(input, 2).okOrElse({
                err("expected two digit hour, but found end of input")
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Hour>, Error>(tryResult.errValue()) }
        val hour1 =
            when (val tryResult = i64(hour).withContext({
                err("failed to parse {hour:?} as hour (a two digit integer)", hour = Bytes(hour))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Hour>, Error>(tryResult.errValue()) }
        val hour2 = when (val tryResult = Hour.tryNew("hour", hour1).context("hour is not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Hour>, Error>(tryResult.errValue()) }
        return Result.Ok<Parsed<Hour>, Error>(Parsed(value = hour2, input = input1))
    }

    // TimeMinute :::
    // MinuteSecond
    //
    // MinuteSecond :::
    // 0 DecimalDigit
    // 1 DecimalDigit
    // 2 DecimalDigit
    // 3 DecimalDigit
    // 4 DecimalDigit
    // 5 DecimalDigit
    public open fun parseMinute(input: List<UByte>): Result<Parsed<Minute>, Error> {
        val (minute, input1) =
            when (val tryResult = split(input, 2).okOrElse({
                err("expected two digit minute, but found end of input")
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Minute>, Error>(tryResult.errValue()) }
        val minute1 =
            when (val tryResult = i64(minute).withContext({
                err("failed to parse {minute:?} as minute (a two digit integer)", minute = Bytes(minute))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Minute>, Error>(tryResult.errValue()) }
        val minute2 = when (val tryResult = Minute.tryNew("minute", minute1).context("minute is not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Minute>, Error>(tryResult.errValue()) }
        return Result.Ok<Parsed<Minute>, Error>(Parsed(value = minute2, input = input1))
    }

    // TimeSecond :::
    // MinuteSecond
    // 60
    //
    // MinuteSecond :::
    // 0 DecimalDigit
    // 1 DecimalDigit
    // 2 DecimalDigit
    // 3 DecimalDigit
    // 4 DecimalDigit
    // 5 DecimalDigit
    public open fun parseSecond(input: List<UByte>): Result<Parsed<Second>, Error> {
        val (second, input1) =
            when (val tryResult = split(input, 2).okOrElse({
                err("expected two digit second, but found end of input")
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Second>, Error>(tryResult.errValue()) }
        var second1 =
            when (val tryResult = i64(second).withContext({
                err("failed to parse {second:?} as second (a two digit integer)", second = Bytes(second))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Second>, Error>(tryResult.errValue()) }
        // NOTE: I believe Temporal allows one to make this configurable. That
        // is, to reject it. But for now, we just always clamp a leap second.
        if (second1 == 60) {
            second1 = 59
        }
        val second2 = when (val tryResult = Second.tryNew("second", second1).context("second is not valid")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Second>, Error>(tryResult.errValue()) }
        return Result.Ok<Parsed<Second>, Error>(Parsed(value = second2, input = input1))
    }

    public open fun parseOffset(input: List<UByte>): Result<Parsed<ParsedOffset?>, Error> {
        val P: Parser = Parser.new().zulu(true).subminute(true)
        return P.parseOptional(input)
    }

    public open fun parseAnnotations(input: List<UByte>): Result<Parsed<ParsedAnnotations>, Error> {
        val P: io.github.kotlinmania.jiff.fmt.rfc9557.Parser = io.github.kotlinmania.jiff.fmt.rfc9557.Parser.new()
        if (input.isEmpty() || input[0] != 91u.toUByte()) {
            val value = ParsedAnnotations.none()
            return Result.Ok<Parsed<ParsedAnnotations>, Error>(Parsed(input = input, value = value))
        }
        return P.parse(input)
    }

    /**
     * Parses the separator that is expected to appear between
     * date components.
     *
     * When in extended mode, a `-` is expected. When not in extended mode,
     * no input is consumed and this routine never fails.
     */
    public open fun parseDateSeparator(input: List<UByte>, extended: Boolean): Result<Parsed<Unit>, Error> {
        var input1 = input
        if (!extended) {
            // If we see a '-' when not in extended mode, then we can report
            // a better error message than, e.g., "-3 isn't a valid day."
            if (input1.startsWith("-".encodeToByteArray())) {
                return Result.Err<Parsed<Unit>, Error>(err("expected no separator after month since none was found after the year, but found a '-' separator"))
            }
            return Result.Ok<Parsed<Unit>, Error>(Parsed(value = Unit, input = input1))
        }
        if (input1.isEmpty()) {
            return Result.Err<Parsed<Unit>, Error>(err("expected '-' separator, but found end of input"))
        }
        if (input1[0] != 45u.toUByte()) {
            return Result.Err<Parsed<Unit>, Error>(err("expected '-' separator, but found {found:?} instead", found = io.github.kotlinmania.jiff.util.escape.Byte(input1[0])))
        }
        input1 = ((input1).subList(1, (input1).size))
        return Result.Ok<Parsed<Unit>, Error>(Parsed(value = Unit, input = input1))
    }

    /**
     * Parses the separator that is expected to appear between time
     * components. When `true` is returned, we expect to parse the next
     * component. When `false` is returned, then no separator was found and
     * there is no expectation of finding another component.
     *
     * When in extended mode, true is returned if and only if a separator is
     * found.
     *
     * When in basic mode (not extended), then a subsequent component is only
     * expected when `input` begins with two ASCII digits.
     */
    public open fun parseTimeSeparator(input: List<UByte>, extended: Boolean): Parsed<Boolean> {
        var input1 = input
        if (!extended) {
            val expected = input1.size >= 2 && ((input1).subList(0, 2)).all(UByte::isAsciiDigit)
            return Parsed(value = expected, input = input1)
        }
        val isSeparator = (input1.getOrNull(0)?.let({ b -> b == 58u.toUByte() }) ?: false)
        if (isSeparator) {
            input1 = ((input1).subList(1, (input1).size))
        }
        return Parsed(value = isSeparator, input = input1)
    }

    // TemporalSign :::
    // ASCIISign
    // <MINUS>
    //
    // ASCIISign ::: one of
    // + -
    //
    // NOTE: We specifically only support ASCII signs. I think Temporal needs
    // to support `<MINUS>` because of other things in ECMA script that
    // require it?[1]
    //
    // [1]: https://github.com/tc39/proposal-temporal/issues/2843
    public open fun parseYearSign(input: List<UByte>): Parsed<Sign?> {
        var input1 = input
        val sign = input1.getOrNull(0) ?: return Parsed(value = null, input = input1)
        val sign1 =
            if (sign == 43u.toUByte()) {
                Sign.N(1)
            } else if (sign == 45u.toUByte()) {
                Sign.N(-1)
            } else {
                return Parsed(value = null, input = input1)
            }
        input1 = ((input1).subList(1, (input1).size))
        return Parsed(value = sign1, input = input1)
    }

    public companion object {
        /**
         * Create a new Temporal datetime parser with the default configuration.
         */
        public fun new(): DateTimeParser = DateTimeParser(priv = Unit)
    }
}

/**
 * A parser for Temporal spans.
 *
 * Note that in Temporal, a "span" is called a "duration."
 */
public open class SpanParser(
    /**
     * There are currently no configuration options for this parser.
     */
    public var priv: Unit,
) {
    public open fun parseTemporalDuration(input: List<UByte>): Result<Parsed<Span>, Error> = this.parseSpan(input).context("failed to parse ISO 8601 duration string into `Span`")

    public open fun parseSignedDuration(input: List<UByte>): Result<Parsed<SignedDuration>, Error> = this.parseDuration(input).context("failed to parse ISO 8601 duration string into `SignedDuration`")

    public open fun parseSpan(input: List<UByte>): Result<Parsed<Span>, Error> {
        val input1 = input
        val structVal = this.parseSign(input1)
        val sign = structVal.value
        val input2 = structVal.input
        val structVal1 = when (val tryResult = this.parseDurationDesignator(input2)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Span>, Error>(tryResult.errValue()) }
        val input3 = structVal1.input
        val structVal2 = when (val tryResult = this.parseDateUnits(input3, Span.new())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Span>, Error>(tryResult.errValue()) }
        val span = structVal2.value.first
        val parsedAnyDate = structVal2.value.second
        val input4 = structVal2.input
        val structVal3 = this.parseTimeDesignator(input4)
        val hasTime = structVal3.value
        var input5 = structVal3.input
        if (hasTime) {
            val parsed = when (val tryResult = this.parseTimeUnits(input5, span)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Span>, Error>(tryResult.errValue()) }
            input5 = parsed.input
            val (timeSpan, parsedAnyTime) = parsed.value
            if (!parsedAnyTime) {
                return Result.Err<Parsed<Span>, Error>(err("found a time designator (T or t) in an ISO 8601 duration string in {original:?}, but did not find any time units"))
            }
            span = timeSpan
        } else if (!parsedAnyDate) {
            return Result.Err<Parsed<Span>, Error>(err("found the start of a ISO 8601 duration string in {original:?}, but did not find any units"))
        }
        if (sign < 0) {
            span = span.negate()
        }
        return Result.Ok<Parsed<Span>, Error>(Parsed(value = span, input = input5))
    }

    public open fun parseDuration(input: List<UByte>): Result<Parsed<SignedDuration>, Error> {
        val structVal = this.parseSign(input)
        val sign = structVal.value
        val input1 = structVal.input
        val structVal1 = when (val tryResult = this.parseDurationDesignator(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
        val input2 = structVal1.input
        val structVal2 = this.parseTimeDesignator(input2)
        val hasTime = structVal2.value
        val input3 = structVal2.input
        if (!hasTime) {
            return Result.Err<Parsed<SignedDuration>, Error>(err("parsing ISO 8601 duration into SignedDuration requires that the duration contain a time component and no components of days or greater"))
        }
        val structVal3 = when (val tryResult = this.parseTimeUnitsDuration(input3, sign == -1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
        val dur = structVal3.value
        val input4 = structVal3.input
        return Result.Ok<Parsed<SignedDuration>, Error>(Parsed(value = dur, input = input4))
    }

    /**
     * Parses consecutive date units from an ISO 8601 duration string into the
     * span given.
     *
     * If 1 or more units were found, then `true` is also returned. Otherwise,
     * `false` indicates that no units were parsed. (Which the caller may want
     * to treat as an error.)
     */
    public open fun parseDateUnits(input: List<UByte>, span: Span): Result<Parsed<Pair<Span, Boolean>>, Error> {
        var input1 = input
        var span1 = span
        var parsedAny = false
        var prevUnit: Unit? = null
        while (true) {
            val parsed = when (val tryResult = this.parseUnitValue(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Pair<Span, Boolean>>, Error>(tryResult.errValue()) }
            input1 = parsed.input
            val value = parsed.value ?: break
            val parsed1 = when (val tryResult = this.parseUnitDateDesignator(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Pair<Span, Boolean>>, Error>(tryResult.errValue()) }
            input1 = parsed1.input
            val unit = parsed1.value
            if (prevUnit != null) {
                val prevUnit1 = prevUnit
                if (prevUnit1 <= unit) {
                    return Result.Err<Parsed<Pair<Span, Boolean>>, Error>(err("found value {value:?} with unit {unit} after unit {prev_unit}, but units must be written from largest to smallest (and they can't be repeated)", unit = unit.singular(), prevUnit1 = prevUnit1.singular()))
                }
            }
            prevUnit = unit
            span1 = when (val tryResult = span1.tryUnitsRanged(unit, value).withContext({
                err("failed to set value {value:?} as {unit} unit on span", unit = Unit.from(unit).singular())
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Pair<Span, Boolean>>, Error>(tryResult.errValue()) }
            parsedAny = true
        }
        return Result.Ok<Parsed<Pair<Span, Boolean>>, Error>(Parsed(value = Pair(span1, parsedAny), input = input1))
    }

    /**
     * Parses consecutive time units from an ISO 8601 duration string into the
     * span given.
     *
     * If 1 or more units were found, then `true` is also returned. Otherwise,
     * `false` indicates that no units were parsed. (Which the caller may want
     * to treat as an error.)
     */
    public open fun parseTimeUnits(input: List<UByte>, span: Span): Result<Parsed<Pair<Span, Boolean>>, Error> {
        var input1 = input
        var span1 = span
        var parsedAny = false
        var prevUnit: Unit? = null
        while (true) {
            val parsed = when (val tryResult = this.parseUnitValue(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Pair<Span, Boolean>>, Error>(tryResult.errValue()) }
            input1 = parsed.input
            val value = parsed.value ?: break
            val parsed1 = when (val tryResult = parseTemporalFraction(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Pair<Span, Boolean>>, Error>(tryResult.errValue()) }
            input1 = parsed1.input
            val fraction = parsed1.value
            val parsed2 = when (val tryResult = this.parseUnitTimeDesignator(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Pair<Span, Boolean>>, Error>(tryResult.errValue()) }
            input1 = parsed2.input
            val unit = parsed2.value
            if (prevUnit != null) {
                val prevUnit1 = prevUnit
                if (prevUnit1 <= unit) {
                    return Result.Err<Parsed<Pair<Span, Boolean>>, Error>(err("found value {value:?} with unit {unit} after unit {prev_unit}, but units must be written from largest to smallest (and they can't be repeated)", unit = unit.singular(), prevUnit1 = prevUnit1.singular()))
                }
            }
            prevUnit = unit
            parsedAny = true
            if (fraction != null) {
                val fraction1 = fraction
                span1 = when (val tryResult = fractionalTimeToSpan(unit, value, fraction1, span1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Pair<Span, Boolean>>, Error>(tryResult.errValue()) }
                // Once we see a fraction, we are done. We don't permit parsing
                // any more units. That is, a fraction can only occur on the
                // lowest unit of time.
                break
            } else {
                val result =
                    span1.tryUnitsRanged(unit, value).withContext({
                        err("failed to set value {value:?} as {unit} unit on span", unit = Unit.from(unit).singular())
                    })
                // This is annoying, but because we can write out a larger
                // number of hours/minutes/seconds than what we actually
                // support, we need to be prepared to parse an unbalanced span
                // if our time units are too big here. This entire dance is
                // because ISO 8601 requires fractional seconds to represent
                // milli-, micro- and nano-seconds. This means that spans
                // cannot retain their full fidelity when roundtripping through
                // ISO 8601. However, it is guaranteed that their total elapsed
                // time represented will never change.
                span1 = when (result) { is Result.Ok<*, *> -> {
                    val span2 = result.okValue()
                    span2
                }; is Result.Err<*, *> -> {
                    when (val tryResult = fractionalTimeToSpan(unit, value, SubsecNanosecond.N(0), span1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Pair<Span, Boolean>>, Error>(tryResult.errValue()) }
                } }
            }
        }
        return Result.Ok<Parsed<Pair<Span, Boolean>>, Error>(Parsed(value = Pair(span1, parsedAny), input = input1))
    }

    /**
     * Parses consecutive time units from an ISO 8601 duration string into
     * a Jiff signed duration.
     *
     * If no time units are found, then this returns an error.
     */
    public open fun parseTimeUnitsDuration(input: List<UByte>, negative: Boolean): Result<Parsed<SignedDuration>, Error> {
        var input1 = input
        var parsedAny = false
        var prevUnit: Unit? = null
        var dur = SignedDuration.ZERO
        while (true) {
            val parsed = when (val tryResult = this.parseUnitValue(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
            input1 = parsed.input
            val value = parsed.value ?: break
            val parsed1 = when (val tryResult = parseTemporalFraction(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
            input1 = parsed1.input
            val fraction = parsed1.value
            val parsed2 = when (val tryResult = this.parseUnitTimeDesignator(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
            input1 = parsed2.input
            val unit = parsed2.value
            if (prevUnit != null) {
                val prevUnit1 = prevUnit
                if (prevUnit1 <= unit) {
                    return Result.Err<Parsed<SignedDuration>, Error>(err("found value {value:?} with unit {unit} after unit {prev_unit}, but units must be written from largest to smallest (and they can't be repeated)", unit = unit.singular(), prevUnit1 = prevUnit1.singular()))
                }
            }
            prevUnit = unit
            parsedAny = true
            // Convert our parsed unit into a number of seconds.
            val unitSecs =
                when (unit) {
                    Unit.Second -> value.get()
                    Unit.Minute -> {
                        val mins = value.get()
                        when (val tryResult = (mins.checkedMul(60)?.let { Result.Ok<Parsed<SignedDuration>, Error>(it) } ?: Result.Err<Parsed<SignedDuration>, Error>(err("minute units {mins} overflowed i64 when converted to seconds")))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
                    }
                    Unit.Hour -> {
                        val hours = value.get()
                        when (val tryResult = (hours.checkedMul(3600)?.let { Result.Ok<Parsed<SignedDuration>, Error>(it) } ?: Result.Err<Parsed<SignedDuration>, Error>(err("hour units {hours} overflowed i64 when converted to seconds")))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
                    }
                    // Guaranteed not to be here since `parseUnitTimeDesignator`
                    // always returns hours, minutes or seconds.
                    else -> error("unreachable")
                }
            // Never panics since nanos==0.
            val unitDur = SignedDuration.new(unitSecs, 0)
            // And now try to add it to our existing duration.
            val result =
                if (negative) {
                    dur.checkedSub(unitDur)
                } else {
                    dur.checkedAdd(unitDur)
                }
            dur = when (val tryResult = result.okOrElse({
                err("adding value {value} from unit {unit} overflowed signed duration {dur:?}", unit = unit.singular())
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
            if (fraction != null) {
                val fraction1 = fraction
                val fractionDur = when (val tryResult = fractionalTimeToDuration(unit, fraction1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
                val result1 =
                    if (negative) {
                        dur.checkedSub(fractionDur)
                    } else {
                        dur.checkedAdd(fractionDur)
                    }
                dur = when (val tryResult = result1.okOrElse({
                    err("adding fractional duration {fraction_dur:?} from unit {unit} to {dur:?} overflowed signed duration limits", unit = unit.singular())
                })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<SignedDuration>, Error>(tryResult.errValue()) }
                // Once we see a fraction, we are done. We don't permit parsing
                // any more units. That is, a fraction can only occur on the
                // lowest unit of time.
                break
            }
        }
        if (!parsedAny) {
            return Result.Err<Parsed<SignedDuration>, Error>(err("expected at least one unit of time (hours, minutes or seconds) in ISO 8601 duration when parsing into a `SignedDuration`"))
        }
        return Result.Ok<Parsed<SignedDuration>, Error>(Parsed(value = dur, input = input1))
    }

    public open fun parseUnitValue(input: List<UByte>): Result<Parsed<NoUnits?>, Error> {
        var input1 = input
        // Discovered via `Long.MAX.toString().len()`.
        val MAX_I64_DIGITS: Int = 19
        val mkdigits = slicer(input1)
        while (mkdigits(input1).len() <= MAX_I64_DIGITS && (input1.first()?.let(UByte::isAsciiDigit) ?: false)) {
            input1 = ((input1).subList(1, (input1).size))
        }
        val digits = mkdigits(input1)
        if (digits.isEmpty()) {
            return Result.Ok<Parsed<NoUnits?>, Error>(Parsed(value = null, input = input1))
        }
        val value =
            when (val tryResult = i64(digits).withContext({
                err("failed to parse {digits:?} as 64-bit signed integer", digits = Bytes(digits))
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<NoUnits?>, Error>(tryResult.errValue()) }
        // OK because t.NoUnits permits all possible i64 values.
        val value1 = NoUnits.new(value).unwrap()
        return Result.Ok<Parsed<NoUnits?>, Error>(Parsed(value = value1, input = input1))
    }

    public open fun parseUnitDateDesignator(input: List<UByte>): Result<Parsed<Unit>, Error> {
        if (input.isEmpty()) {
            return Result.Err<Parsed<Unit>, Error>(err("expected to find date unit designator suffix (Y, M, W or D), but found end of input"))
        }
        val unit =
            when (val matchVal = input[0]) {
                89u.toUByte(), 121u.toUByte() -> Unit.Year
                77u.toUByte(), 109u.toUByte() -> Unit.Month
                87u.toUByte(), 119u.toUByte() -> Unit.Week
                68u.toUByte(), 100u.toUByte() -> Unit.Day
                else -> {
                    val unknown = matchVal
                    return Result.Err<Parsed<Unit>, Error>(err("expected to find date unit designator suffix (Y, M, W or D), but found {found:?} instead", found = io.github.kotlinmania.jiff.util.escape.Byte(unknown)))
                }
            }
        return Result.Ok<Parsed<Unit>, Error>(Parsed(value = unit, input = ((input).subList(1, (input).size))))
    }

    public open fun parseUnitTimeDesignator(input: List<UByte>): Result<Parsed<Unit>, Error> {
        if (input.isEmpty()) {
            return Result.Err<Parsed<Unit>, Error>(err("expected to find time unit designator suffix (H, M or S), but found end of input"))
        }
        val unit =
            when (val matchVal = input[0]) {
                72u.toUByte(), 104u.toUByte() -> Unit.Hour
                77u.toUByte(), 109u.toUByte() -> Unit.Minute
                83u.toUByte(), 115u.toUByte() -> Unit.Second
                else -> {
                    val unknown = matchVal
                    return Result.Err<Parsed<Unit>, Error>(err("expected to find time unit designator suffix (H, M or S), but found {found:?} instead", found = io.github.kotlinmania.jiff.util.escape.Byte(unknown)))
                }
            }
        return Result.Ok<Parsed<Unit>, Error>(Parsed(value = unit, input = ((input).subList(1, (input).size))))
    }

    // DurationDesignator ::: one of
    // P p
    public open fun parseDurationDesignator(input: List<UByte>): Result<Parsed<Unit>, Error> {
        if (input.isEmpty()) {
            return Result.Err<Parsed<Unit>, Error>(err("expected to find duration beginning with 'P' or 'p', but found end of input"))
        }
        if (!when (input[0]) {
            80u.toUByte(), 112u.toUByte() -> true
            else -> false
        }) {
            return Result.Err<Parsed<Unit>, Error>(err("expected 'P' or 'p' prefix to begin duration, but found {found:?} instead", found = io.github.kotlinmania.jiff.util.escape.Byte(input[0])))
        }
        return Result.Ok<Parsed<Unit>, Error>(Parsed(value = Unit, input = ((input).subList(1, (input).size))))
    }

    // TimeDesignator ::: one of
    // T t
    public open fun parseTimeDesignator(input: List<UByte>): Parsed<Boolean> {
        if (input.isEmpty() ||
            !when (input[0]) {
                84u.toUByte(), 116u.toUByte() -> true
                else -> false
            }) {
            return Parsed(value = false, input = input)
        }
        return Parsed(value = true, input = ((input).subList(1, (input).size)))
    }

    // TemporalSign :::
    // ASCIISign
    // <MINUS>
    //
    // NOTE: Like with other things with signs, we don't support the Unicode
    // <MINUS> sign. Just ASCII.
    public open fun parseSign(input: List<UByte>): Parsed<Sign> {
        val sign = input.getOrNull(0) ?: return Parsed(value = Sign.N(1), input = input)
        val sign1 =
            if (sign == 43u.toUByte()) {
                Sign.N(1)
            } else if (sign == 45u.toUByte()) {
                Sign.N(-1)
            } else {
                return Parsed(value = Sign.N(1), input = input)
            }
        return Parsed(value = sign1, input = ((input).subList(1, (input).size)))
    }

    public companion object {
        /**
         * Create a new Temporal span parser with the default configuration.
         */
        public fun new(): SpanParser = SpanParser(priv = Unit)
    }
}
