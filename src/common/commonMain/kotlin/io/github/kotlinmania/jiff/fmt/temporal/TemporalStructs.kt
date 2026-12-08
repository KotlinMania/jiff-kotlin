package io.github.kotlinmania.jiff.fmt.temporal

import io.github.kotlinmania.jiff.civil.date.Date
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.civil.time.Time
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.fmt.Write
import io.github.kotlinmania.jiff.fmt.temporal.pieces.Pieces
import io.github.kotlinmania.jiff.signedduration.SignedDuration
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.ambiguous.Disambiguation
import io.github.kotlinmania.jiff.tz.db.TimeZoneDatabase
import io.github.kotlinmania.jiff.tz.db.db
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.tz.offset.OffsetConflict
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.core.result.Result

/**
 * A parser for Temporal datetimes.
 *
 * This parser converts a machine (but also human) readable format of a
 * datetime to the various types found in Jiff: [Zoned], [Timestamp],
 * [civil.DateTime], [civil.Date] or [civil.Time]. Note that all
 * of those types provide [`FromStr`](core.str.FromStr) implementations
 * that utilize the default configuration of this parser. However, this parser
 * can be configured to behave differently and can also parse directly from
 * a `[UByte]`.
 *
 * See the [`fmt.temporal`](fmt.temporal) module documentation for
 * more information on the specific format used.
 *
 * # Example
 *
 * This example shows how to parse a `Zoned` datetime from a byte string.
 * (That is, `[UByte]` and not a `String`.)
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 * import jiff.tz.db
 *
 * // A parser can be created in a const context.
 * var PARSER: DateTimeParser = DateTimeParser.new()
 * val zdt = when (val tryResult = PARSER.parseZoned("2024-06-15T07-04[America/NewYork]".encodeToByteArray())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(zdt.datetime() == date(2024, 6, 15).at(7, 0, 0, 0))
 * check(zdt.timeZone() == when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * return Result.Ok(Unit)
 * ```
 *
 * Note that an ASCII space instead of the `T` separator is automatically
 * supported too:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 * import jiff.tz.db
 *
 * // A parser can be created in a const context.
 * var PARSER: DateTimeParser = DateTimeParser.new()
 * val zdt = when (val tryResult = PARSER.parseZoned("2024-06-15 07-04[America/NewYork]".encodeToByteArray())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(zdt.datetime() == date(2024, 6, 15).at(7, 0, 0, 0))
 * check(zdt.timeZone() == when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * return Result.Ok(Unit)
 * ```
 */
public open class DateTimeParser(
    public var p: io.github.kotlinmania.jiff.fmt.temporal.parser.DateTimeParser,
    internal var offsetConflict: OffsetConflict,
    internal var disambiguation: Disambiguation,
) {
    /**
     * Set the conflict resolution strategy for when an offset in a datetime
     * string is inconsistent with the time zone.
     *
     * See the documentation on [OffsetConflict] for more details about the
     * different strategies one can choose.
     *
     * This only applies when parsing [Zoned] values.
     *
     * The default is [OffsetConflict.Reject], which results in an error
     * whenever parsing a datetime with an offset that is inconsistent with
     * the time zone.
     *
     * # Example: respecting offsets even when they're invalid
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.offset
     * import tz.OffsetConflict
     *
     * var PARSER: DateTimeParser = DateTimeParser.new().offsetConflict(jiff.tz.OffsetConflict.AlwaysOffset)
     * val zdt = when (val tryResult = PARSER.parseZoned("2024-06-09T07:00-05[America/NewYork]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Notice that the time *and* offset have been corrected. The offset
     * // given was invalid for `America / NewYork` at the given time, so
     * // it cannot be kept, but the instant returned is equivalent to
     * // `2024 - 06 - 09T07: 00 - 05`. It is just adjusted automatically to be
     * // correct in the `America / NewYork` time zone.
     * check(zdt.datetime() == date(2024, 6, 9).at(8, 0, 0, 0))
     * check(zdt.offset() == offset(-4))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: all offsets are invalid for gaps in civil time by default
     *
     * When parsing a datetime with an offset for a gap in civil time, the
     * offset is treated as invalid. This results in parsing failing. For
     * example, some parts of Indiana in the US didn't start using daylight
     * saving time until 2006. If a datetime for 2006 were serialized before
     * the updated daylight saving time rules were known, then this parse
     * error will prevent you from silently changing the originally intended
     * time:
     *
     * ```kotlin
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * // DST in Indiana/Vevay began at 2006-04-02T02:00 local time.
     * // The last time Indiana/Vevay observed DST was in 1972.
     * val result = PARSER.parseZoned("2006-04-02T02:30-05[America/Indiana/Vevay]")
     * check(result.unwrapErr().toString() == "parsing \"2006-04-02T02:30-05[America/Indiana/Vevay]\" failed: datetime 2006-04-02T02:30:00 could not resolve to timestamp since `reject` conflict resolution was chosen, and because datetime has offset -05, but the time zone America/Indiana/Vevay for the given datetime falls in a gap (between offsets -05 and -04), and all offsets for a gap are regarded as invalid")
     * ```
     *
     * If one doesn't want an error here, then you can either prioritize the
     * instant in time by respecting the offset:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.tz
     * import tz.OffsetConflict
     *
     * var PARSER: DateTimeParser = DateTimeParser.new().offsetConflict(jiff.tz.OffsetConflict.AlwaysOffset)
     * val zdt = when (val tryResult = PARSER.parseZoned("2006-04-02T02:30-05[America/Indiana/Vevay]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.toString() == "2006-04-02T03:30:00-04:00[America/Indiana/Vevay]")
     * return Result.Ok(Unit)
     * ```
     *
     * or you can force your own disambiguation rules, e.g., by taking the
     * earlier time:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.tz
     * import tz.Disambiguation
     * import tz.OffsetConflict
     *
     * var PARSER: DateTimeParser = DateTimeParser.new().disambiguation(jiff.tz.Disambiguation.Earlier).offsetConflict(jiff.tz.OffsetConflict.AlwaysTimeZone)
     * val zdt = when (val tryResult = PARSER.parseZoned("2006-04-02T02:30-05[America/Indiana/Vevay]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.toString() == "2006-04-02T01:30:00-05:00[America/Indiana/Vevay]")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: a `Z` never results in an offset conflict
     *
     * [RFC 9557] specifies that `Z` indicates that the offset from UTC to
     * get local time is unknown. Since it doesn't prescribe a particular
     * offset, when a `Z` is parsed with a time zone annotation, the
     * `OffsetConflict.ALwaysOffset` strategy is used regardless of what
     * is set here. For example:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * // NOTE: The default is reject.
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * val zdt = when (val tryResult = PARSER.parseZoned("2025-06-20T17:30Z[America/NewYork]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.toString() == "2025-06-20T13:30:00-04:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     *
     * Conversely, if the `+ 00: 00` offset was used, then an error would
     * occur because of the offset conflict:
     *
     * ```kotlin
     * // NOTE: The default is reject.
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * val result = PARSER.parseZoned("2025-06-20T17:30+00[America/NewYork]")
     * check(result.unwrapErr().toString() == "parsing \"2025-06-20T17:30+00[America/NewYork]\" failed: datetime 2025-06-20T17:30:00 could not resolve to a timestamp since `reject` conflict resolution was chosen, and because datetime has offset +00, but the time zone America/NewYork for the given datetime unambiguously has offset -04")
     * ```
     *
     * [RFC 9557]: https://datatracker.ietf.org/doc/rfc9557/
     */
    public open fun offsetConflict(strategy: OffsetConflict): DateTimeParser = this.let { structBase0 -> DateTimeParser(p = structBase0.p, offsetConflict = strategy, disambiguation = structBase0.disambiguation) }

    /**
     * Set the disambiguation strategy for when a datetime falls into a time
     * zone transition "fold" or "gap."
     *
     * The most common manifestation of such time zone transitions is daylight
     * saving time. In most cases, the transition into daylight saving time
     * moves the civil time ("the time you see on the clock") ahead one hour.
     * This is called a "gap" because an hour on the clock is skipped. While
     * the transition out of daylight saving time moves the civil time back
     * one hour. This is called a "fold" because an hour on the clock is
     * repeated.
     *
     * In the case of a gap, an ambiguous datetime manifests as a time that
     * never appears on a clock. (For example, `02: 30` on `2024 - 03 - 10` in New
     * York.) In the case of a fold, an ambiguous datetime manifests as a
     * time that repeats itself. (For example, `01: 30` on `2024 - 11 - 03` in New
     * York.) So when a fold occurs, you don't know whether it's the "first"
     * occurrence of that time or the "second."
     *
     * Time zone transitions are not just limited to daylight saving time,
     * although those are the most common. In other cases, a transition occurs
     * because of a change in the offset of the time zone itself. (See the
     * examples below.)
     *
     * # Example
     *
     * This example shows how to set the disambiguation configuration while
     * parsing a [Zoned] datetime. In this example, we always prefer the
     * earlier time.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.offset
     * import tz.Disambiguation
     *
     * var PARSER: DateTimeParser = DateTimeParser.new().disambiguation(jiff.tz.Disambiguation.Earlier)
     * val zdt = when (val tryResult = PARSER.parseZoned("2024-03-10T02:05[America/NewYork]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.datetime() == date(2024, 3, 10).at(1, 5, 0, 0))
     * check(zdt.offset() == offset(-5))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: time zone offset change
     *
     * In this example, we explore a time zone offset change in Hawaii that
     * occurred on `1947 - 06 - 08`. Namely, Hawaii went from a `- 10: 30` offset
     * to a `- 10: 00` offset at `02: 00`. This results in a 30 minute gap in
     * civil time.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.offset
     * import tz.Disambiguation
     *
     * var PARSER: DateTimeParser = DateTimeParser.new().disambiguation(jiff.tz.Disambiguation.Later)
     * // 02:05 didn't exist on clocks on 1947-06-08.
     * val zdt = when (val tryResult = PARSER.parseZoned("1947-06-08T02:05[Pacific/Honolulu]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Our parser is configured to select the later time, so we jump to
     * // 02:35. But if we used `Disambiguation.Earlier`, then we'd get
     * // 01:35.
     * check(zdt.datetime() == date(1947, 6, 8).at(2, 35, 0, 0))
     * check(zdt.offset() == offset(-10))
     * // If we subtract 10 minutes from 02:35, notice that we (correctly)
     * // jump to 01:55 *and* our offset is corrected to -10:30.
     * val zdt1 = when (val tryResult = zdt.checkedSub(10.minutes())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.datetime() == date(1947, 6, 8).at(1, 55, 0, 0))
     * check(zdt1.offset() == offset(-10).saturatingSub(30.minutes()))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun disambiguation(strategy: Disambiguation): DateTimeParser = this.let { structBase1 -> DateTimeParser(p = structBase1.p, offsetConflict = structBase1.offsetConflict, disambiguation = strategy) }

    /**
     * Parse a datetime string with a time zone annotation into a [Zoned]
     * value using the system time zone database.
     *
     * # Errors
     *
     * This returns an error if the datetime string given is invalid or if it
     * is valid but doesn't fit in the datetime range supported by Jiff.
     *
     * The [DateTimeParser.offsetConflict] and
     * [DateTimeParser.disambiguation] settings can also influence
     * whether an error occurs or not. Namely, if [OffsetConflict.Reject]
     * is used (which is the default), then an error occurs when there
     * is an inconsistency between the offset and the time zone. And if
     * [Disambiguation.Reject] is used, then an error occurs when the civil
     * time in the string is ambiguous.
     *
     * # Example: parsing without an IANA time zone
     *
     * Note that when parsing a `Zoned` value, it is required for the datetime
     * string to contain a time zone annotation in brackets. For example,
     * this fails to parse even though it refers to a precise instant in time:
     *
     * ```kotlin
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * check(PARSER.parseZoned("2024-06-08T07:00-04").isErr())
     * ```
     *
     * While it is better to include a time zone name, if the only thing
     * that's available is an offset, the offset can be repeated as a time
     * zone annotation:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz.offset
     *
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * val zdt = when (val tryResult = PARSER.parseZoned("2024-06-08T07:00-04[-04]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.datetime() == date(2024, 6, 8).at(7, 0, 0, 0))
     * check(zdt.offset() == offset(-4))
     * return Result.Ok(Unit)
     * ```
     *
     * Otherwise, if you need to be able to parse something like
     * `2024 - 06 - 08T07: 00 - 04` as-is, you should parse it into an [Timestamp]:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.offset
     * import tz.TimeZone
     *
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * val timestamp = when (val tryResult = PARSER.parseTimestamp("2024-06-08T07:00-04")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt = timestamp.toZoned(jiff.tz.TimeZone.UTC)
     * check(zdt.datetime() == date(2024, 6, 8).at(11, 0, 0, 0))
     * check(zdt.offset() == offset(0))
     * return Result.Ok(Unit)
     * ```
     *
     * If you _really_ need to parse something like `2024 - 06 - 08T07: 00 - 04`
     * into a `Zoned` with a fixed offset of `- 04: 00` as its `TimeZone`,
     * then you'll need to use lower level parsing routines. See the
     * documentation on [Pieces] for a case study of how to achieve this.
     */
    public open fun parseZoned(input: List<UByte>): Result<Zoned, Error> = this.parseZonedWith(db(), input)

    /**
     * Parse a datetime string with a time zone annotation into a [Zoned]
     * value using the time zone database given.
     *
     * # Errors
     *
     * This returns an error if the datetime string given is invalid or if it
     * is valid but doesn't fit in the datetime range supported by Jiff.
     *
     * The [DateTimeParser.offsetConflict] and
     * [DateTimeParser.disambiguation] settings can also influence
     * whether an error occurs or not. Namely, if [OffsetConflict.Reject]
     * is used (which is the default), then an error occurs when there
     * is an inconsistency between the offset and the time zone. And if
     * [Disambiguation.Reject] is used, then an error occurs when the civil
     * time in the string is ambiguous.
     *
     * # Example
     *
     * This example demonstrates the utility of this routine by parsing a
     * datetime using an older copy of the IANA Time Zone Database. This
     * example leverages the fact that the 2018 copy of `tzdb` preceded
     * Brazil's announcement that daylight saving time would be abolished.
     * This meant that datetimes in the future, when parsed with the older
     * copy of `tzdb`, would still follow the old daylight saving time rules.
     * But a mere update of `tzdb` would otherwise change the meaning of the
     * datetime.
     *
     * This scenario can come up if one stores datetimes in the future.
     * This is also why the default offset conflict resolution strategy
     * is [OffsetConflict.Reject], which prevents one from silently
     * re-interpreting datetimes to a different timestamp.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.tz.db
     * import jiff.tz.offset
     * import tz.TimeZoneDatabase
     *
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * // Open a version of tzdb from before Brazil announced its abolition
     * // of daylight saving time.
     * val tzdb2018 = when (val tryResult = TimeZoneDatabase.fromDir("path/to/tzdb-2018b")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Open the system tzdb.
     * val tzdb = db()
     * // Parse the same datetime string with the same parser, but using two
     * // different versions of tzdb.
     * val dt = "2020-01-15T12:00[America/SaoPaulo]"
     * val zdt2018 = when (val tryResult = PARSER.parseZonedWith(tzdb2018, dt)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val zdt = when (val tryResult = PARSER.parseZonedWith(tzdb, dt)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Before DST was abolished, 2020-01-15 was in DST, which corresponded
     * // to UTC offset -02. Since DST rules applied to datetimes in the
     * // future, the 2018 version of tzdb would lead one to interpret
     * // 2020-01-15 as being in DST.
     * check(zdt2018.offset() == offset(-2))
     * // But DST was abolished in 2019, which means that 2020-01-15 was no
     * // no longer in DST. So after a tzdb update, the same datetime as above
     * // now has a different offset.
     * check(zdt.offset() == offset(-3))
     * // So if you try to parse a datetime serialized from an older copy of
     * // tzdb, you'll get an error under the default configuration because
     * // of `OffsetConflict.Reject`. This would succeed if you parsed it
     * // using tzdb2018!
     * check(PARSER.parseZonedWith(tzdb, zdt2018.toString()).isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun parseZonedWith(db: TimeZoneDatabase, input: List<UByte>): Result<Zoned, Error> {
        val input1 = input
        val parsed = when (val tryResult = this.p.parseTemporalDatetime(input1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        val dt = when (val tryResult = parsed.intoFull()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        val zoned = when (val tryResult = dt.toZoned(db, this.offsetConflict, this.disambiguation)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        return Result.Ok<Zoned, Error>(zoned)
    }

    /**
     * Parse a datetime string into a [Timestamp].
     *
     * The datetime string must correspond to a specific instant in time. This
     * requires an offset in the datetime string.
     *
     * # Errors
     *
     * This returns an error if the datetime string given is invalid or if it
     * is valid but doesn't fit in the datetime range supported by Jiff.
     *
     * # Example
     *
     * This shows a basic example of parsing an `Timestamp`.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * val timestamp = when (val tryResult = PARSER.parseTimestamp("2024-03-10T02:05-04")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(timestamp.toString() == "2024-03-10T06:05:00Z")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: parsing a timestamp from a datetime with a time zone
     *
     * A timestamp can also be parsed fron a time zone aware datetime string.
     * The time zone is ignored and the offset is always used.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * val timestamp = when (val tryResult = PARSER.parseTimestamp("2024-03-10T02:05-04[America/NewYork]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(timestamp.toString() == "2024-03-10T06:05:00Z")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun parseTimestamp(input: List<UByte>): Result<Timestamp, Error> {
        val input1 = input
        val parsed = when (val tryResult = this.p.parseTemporalDatetime(input1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
        val dt = when (val tryResult = parsed.intoFull()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
        val timestamp = when (val tryResult = dt.toTimestamp()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
        return Result.Ok<Timestamp, Error>(timestamp)
    }

    /**
     * Parse a civil datetime string into a [civil.DateTime].
     *
     * A civil datetime can be parsed from anything that contains a datetime.
     * For example, a time zone aware string.
     *
     * # Errors
     *
     * This returns an error if the datetime string given is invalid or if it
     * is valid but doesn't fit in the datetime range supported by Jiff.
     *
     * This also returns an error if a `Z` (Zulu) offset is found, since
     * interpreting such strings as civil time is usually a bug.
     *
     * # Example
     *
     * This shows a basic example of parsing a `civil.DateTime`.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * val datetime = when (val tryResult = PARSER.parseDatetime("2024-03-10T02:05")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(datetime == date(2024, 3, 10).at(2, 5, 0, 0))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: parsing fails if a `Z` (Zulu) offset is encountered
     *
     * Because parsing a datetime with a `Z` offset and interpreting it as
     * a civil time is usually a bug, it is forbidden:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * check(PARSER.parseDatetime("2024-03-10T02:05Z").isErr())
     * // Note though that -00 and +00 offsets parse successfully.
     * val datetime = when (val tryResult = PARSER.parseDatetime("2024-03-10T02:05+00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(datetime == date(2024, 3, 10).at(2, 5, 0, 0))
     * val datetime1 = when (val tryResult = PARSER.parseDatetime("2024-03-10T02:05-00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(datetime1 == date(2024, 3, 10).at(2, 5, 0, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun parseDatetime(input: List<UByte>): Result<DateTime, Error> {
        val input1 = input
        val parsed = when (val tryResult = this.p.parseTemporalDatetime(input1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
        val dt = when (val tryResult = parsed.intoFull()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
        val datetime = when (val tryResult = dt.toDatetime()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
        return Result.Ok<DateTime, Error>(datetime)
    }

    /**
     * Parse a civil date string into a [civil.Date].
     *
     * A civil date can be parsed from anything that contains a date. For
     * example, a time zone aware string.
     *
     * # Errors
     *
     * This returns an error if the date string given is invalid or if it
     * is valid but doesn't fit in the date range supported by Jiff.
     *
     * This also returns an error if a `Z` (Zulu) offset is found, since
     * interpreting such strings as civil date or time is usually a bug.
     *
     * # Example
     *
     * This shows a basic example of parsing a `civil.Date`.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * val d = when (val tryResult = PARSER.parseDate("2024-03-10")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(d == date(2024, 3, 10))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: parsing fails if a `Z` (Zulu) offset is encountered
     *
     * Because parsing a date with a `Z` offset and interpreting it as
     * a civil date or time is usually a bug, it is forbidden:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * check(PARSER.parseDate("2024-03-10T00:00:00Z").isErr())
     * // Note though that -00 and +00 offsets parse successfully.
     * val d = when (val tryResult = PARSER.parseDate("2024-03-10T00:00:00+00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(d == date(2024, 3, 10))
     * val d1 = when (val tryResult = PARSER.parseDate("2024-03-10T00:00:00-00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(d1 == date(2024, 3, 10))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun parseDate(input: List<UByte>): Result<Date, Error> {
        val input1 = input
        val parsed = when (val tryResult = this.p.parseTemporalDatetime(input1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
        val dt = when (val tryResult = parsed.intoFull()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
        val date = when (val tryResult = dt.toDate()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
        return Result.Ok<Date, Error>(date)
    }

    /**
     * Parse a civil time string into a [civil.Time].
     *
     * A civil time can be parsed from anything that contains a time.
     * For example, a time zone aware string.
     *
     * # Errors
     *
     * This returns an error if the time string given is invalid or if it
     * is valid but doesn't fit in the time range supported by Jiff.
     *
     * This also returns an error if a `Z` (Zulu) offset is found, since
     * interpreting such strings as civil time is usually a bug.
     *
     * # Example
     *
     * This shows a basic example of parsing a `civil.Time`.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * val t = when (val tryResult = PARSER.parseTime("02:05")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(t == time(2, 5, 0, 0))
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: parsing fails if a `Z` (Zulu) offset is encountered
     *
     * Because parsing a time with a `Z` offset and interpreting it as
     * a civil time is usually a bug, it is forbidden:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.time
     *
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * check(PARSER.parseTime("02:05Z").isErr())
     * // Note though that -00 and +00 offsets parse successfully.
     * val t = when (val tryResult = PARSER.parseTime("02:05+00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(t == time(2, 5, 0, 0))
     * val t1 = when (val tryResult = PARSER.parseTime("02:05-00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(t1 == time(2, 5, 0, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun parseTime(input: List<UByte>): Result<Time, Error> {
        val input1 = input
        val parsed = when (val tryResult = this.p.parseTemporalTime(input1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Time, Error>(tryResult.errValue()) }
        val parsedTime = when (val tryResult = parsed.intoFull()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Time, Error>(tryResult.errValue()) }
        val time = parsedTime.toTime()
        return Result.Ok<Time, Error>(time)
    }

    /**
     * Parses a string representing a time zone into a [TimeZone].
     *
     * This will parse one of three different categories of strings:
     *
     * 1. An IANA Time Zone Database identifier. For example,
     * `America / NewYork` or `UTC`.
     * 2. A fixed offset. For example, `- 05: 00` or `- 00: 44: 30`.
     * 3. A POSIX time zone string. For example, `EST5EDT, M3.2.0, M11.1.0`.
     *
     * # Example
     *
     * This shows a few examples of parsing different kinds of time zones:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.tz
     * import jiff.tz.offset
     * import tz.Offset
     * import tz.TimeZone
     *
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * check(when (val tryResult = PARSER.parseTimeZone("-05:00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == TimeZone.fixed(offset(-5)))
     * check(when (val tryResult = PARSER.parseTimeZone("+05:00:01")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == TimeZone.fixed(jiff.tz.Offset.fromSeconds(5 * 60 * 60 + 1).unwrap()))
     * check(when (val tryResult = PARSER.parseTimeZone("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = TimeZone.get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * check(when (val tryResult = PARSER.parseTimeZone("Israel")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = TimeZone.get("Israel")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * check(when (val tryResult = PARSER.parseTimeZone("EST5EDT,M3.2.0,M11.1.0")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = TimeZone.posix("EST5EDT,M3.2.0,M11.1.0")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // Some error cases!
     * check(PARSER.parseTimeZone("Z").isErr())
     * check(PARSER.parseTimeZone("05:00").isErr())
     * check(PARSER.parseTimeZone("+05:00:01.5").isErr())
     * check(PARSER.parseTimeZone("Does/Not/Exist").isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun parseTimeZone(input: List<UByte>): Result<TimeZone, Error> = this.parseTimeZoneWith(db(), input)

    /**
     * Parses a string representing a time zone into a [TimeZone] and
     * performs any time zone database lookups using the [TimeZoneDatabase]
     * given.
     *
     * This is like [DateTimeParser.parseTimeZone], but uses the time
     * zone database given instead of the implicit global time zone database.
     *
     * This will parse one of three different categories of strings:
     *
     * 1. An IANA Time Zone Database identifier. For example,
     * `America / NewYork` or `UTC`.
     * 2. A fixed offset. For example, `- 05: 00` or `- 00: 44: 30`.
     * 3. A POSIX time zone string. For example, `EST5EDT, M3.2.0, M11.1.0`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.tz.db
     * import tz.TimeZone
     *
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * val db = db()
     * check(when (val tryResult = PARSER.parseTimeZoneWith(db, "America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = TimeZone.get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     *
     * See also the example for [DateTimeParser.parseZonedWith] for a
     * more interesting example using a time zone database other than the
     * default.
     */
    public open fun parseTimeZoneWith(db: TimeZoneDatabase, input: List<UByte>): Result<TimeZone, Error> {
        val input1 = input
        val parsed = when (val tryResult = when (val tryResult = this.p.parseTimeZone(input1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<TimeZone, Error>(tryResult.errValue()) }.intoFull()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<TimeZone, Error>(tryResult.errValue()) }
        return parsed.intoTimeZone(db)
    }

    /**
     * Parse a Temporal datetime string into [Pieces].
     *
     * This is a lower level routine meant to give callers raw access to the
     * individual "pieces" of a parsed Temporal ISO 8601 datetime string.
     * Note that this only includes strings that have a date component.
     *
     * The benefit of this routine is that it only checks that the datetime
     * is itself valid. It doesn't do any automatic diambiguation, offset
     * conflict resolution or attempt to prevent you from shooting yourself
     * in the foot. For example, this routine will let you parse a fixed
     * offset datetime into a `Zoned` without a time zone abbreviation.
     *
     * Note that when using this routine, the
     * [DateTimeParser.offsetConflict] and
     * [DateTimeParser.disambiguation] configuration knobs are completely
     * ignored. This is because with the lower level `Pieces`, callers must
     * handle offset conflict resolution (if they want it) themselves. See
     * the [Pieces] documentation for a case study on how to do this if
     * you need it.
     *
     * # Errors
     *
     * This returns an error if the datetime string given is invalid or if it
     * is valid but doesn't fit in the date range supported by Jiff.
     *
     * # Example
     *
     * This shows how to parse a fixed offset timestamp into a `Zoned`.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.Time
     * import tz.TimeZone
     *
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * val timestamp = "2025-01-02T15:13-05"
     * // Normally this operation will fail.
     * check(PARSER.parseZoned(timestamp).unwrapErr().toString() == "failed to find time zone in square brackets in \"2025-01-02T15:13-05\", which is required for parsing a zoned instant")
     * // But you can work-around this with `Pieces`, which gives you direct
     * // access to the components parsed from the string.
     * val pieces = when (val tryResult = PARSER.parsePieces(timestamp)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val time = pieces.time().unwrapOrElse(Time.midnight)
     * val dt = pieces.date().toDatetime(time)
     * val tz1 = when (val matchVal = when (val tryResult = pieces.toTimeZone()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }) {
     *     null -> {
     *         val offset = pieces.toNumericOffset() ?: run {
     *             val msg = RustAllocString.from("timestamp `$timestamp` has no time zone or offset, and thus cannot be parsed into an instant")
     *             return Result.Err(msg.into())
     *         }
     *         TimeZone.fixed(offset)
     *     }
     *     else -> {
     *         val tz = matchVal
     *         tz
     *     }
     * }
     * // We don't bother with offset conflict resolution. And note that
     * // this uses automatic "compatible" disambiguation in the case of
     * // discontinuities. Of course, this is all moot if `TimeZone` is
     * // fixed. The above code handles the case where it isn't!
     * val zdt = when (val tryResult = tz1.toZoned(dt)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.toString() == "2025-01-02T15:13:00-05:00[-05:00]")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: work around errors when a `Z` (Zulu) offset is encountered
     *
     * Because parsing a date with a `Z` offset and interpreting it as
     * a civil date or time is usually a bug, it is forbidden:
     *
     * ```kotlin
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * check(PARSER.parseDate("2024-03-10T00:00:00Z").unwrapErr().toString() == "cannot parse civil date from string with a Zulu offset, parse as a `Timestamp` and convert to a civil date instead")
     * ```
     *
     * But this sort of error checking doesn't happen when you parse into a
     * [Pieces]. You just get what was parsed, which lets you extract a
     * date even if the higher level APIs forbid it:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.civil.time
     * import tz.Offset
     *
     * var PARSER: DateTimeParser = DateTimeParser.new()
     * val pieces = when (val tryResult = PARSER.parsePieces("2024-03-10T00:00:00Z")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(pieces.date() == date(2024, 3, 10))
     * check(pieces.time() == time(0, 0, 0, 0))
     * check(pieces.toNumericOffset() == Offset.UTC)
     * check(when (val tryResult = pieces.toTimeZone()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == null)
     * return Result.Ok(Unit)
     * ```
     *
     * This is usually not the right thing to do. It isn't even suggested in
     * the error message above. But if you know it's the right thing, then
     * `Pieces` will let you do it.
     */
    public open fun parsePieces(input: List<UByte>): Result<Pieces, Error> {
        val input1 = input
        val parsed = when (val tryResult = when (val tryResult = this.p.parseTemporalDatetime(input1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Pieces, Error>(tryResult.errValue()) }.intoFull()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Pieces, Error>(tryResult.errValue()) }
        val pieces = when (val tryResult = parsed.toPieces()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Pieces, Error>(tryResult.errValue()) }
        return Result.Ok<Pieces, Error>(pieces)
    }

    public companion object {
        /**
         * Create a new Temporal datetime parser with the default configuration.
         */
        public fun new(): DateTimeParser = DateTimeParser(p = io.github.kotlinmania.jiff.fmt.temporal.parser.DateTimeParser.new(), offsetConflict = OffsetConflict.Reject, disambiguation = Disambiguation.Compatible)
    }
}

/**
 * A printer for Temporal datetimes.
 *
 * This printer converts an in memory representation of a datetime related
 * type to a machine (but also human) readable format. Using this printer, one
 * can convert [Zoned], [Timestamp], [civil.DateTime], [civil.Date]
 * or [civil.Time] values to a string. Note that all of those types provide
 * [`Diplay`](core.fmt.Display) implementations that utilize the default
 * configuration of this printer. However, this printer can be configured to
 * behave differently and can also print directly to anything that implements
 * the [`fmt.Write`](Write) trait.
 *
 * See the [`fmt.temporal`](fmt.temporal) module documentation for
 * more information on the specific format used. Note that the Temporal
 * datetime parser is strictly more flexible than what is supported by this
 * printer. For example, parsing `2024 - 06 - 15T07: 00 - 04[America / NewYork]` will
 * work just fine, even though the seconds are omitted. However, this printer
 * provides no way to write a datetime without the second component.
 *
 * # Example
 *
 * This example shows how to print a `Zoned` value with a space separating
 * the date and time instead of the more standard `T` separator.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 *
 * // A printer can be created in a const context.
 * val PRINTER: DateTimePrinter = DateTimePrinter.new().separator(32u.toUByte())
 * val zdt = when (val tryResult = date(2024, 6, 15).at(7, 0, 0, 123456789).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * var buf = RustAllocString.new()
 * // Printing to a `String` can never fail.
 * PRINTER.printZoned(zdt, buf).unwrap()
 * check(buf == "2024-06-15 07:00:00.123456789-04:00[America/NewYork]")
 * return Result.Ok(Unit)
 * ```
 *
 * # Example: using adapters with `std.io.Write` and `std.fmt.Write`
 *
 * By using the [`StdIoWrite`](StdIoWrite) and
 * [`StdFmtWrite`](StdFmtWrite) adapters, one can print datetimes
 * directly to implementations of `std.io.Write` and `std.fmt.Write`,
 * respectively. The example below demonstrates writing to anything
 * that implements `std.io.Write`. Similar code can be written for
 * `std.fmt.Write`.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.alloc.io.buffered.bufwriter.BufWriter
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.std.fs.File
 * import io.github.kotlinmania.rustlang.std.fs.readToString
 * import io.github.kotlinmania.rustlang.std.path.Path
 * import jiff.civil.date
 * import jiff.fmt.StdIoWrite
 *
 * val zdt = when (val tryResult = date(2024, 6, 15).at(7, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val path = Path.new("/tmp/output")
 * var file = BufWriter.new(when (val tryResult = File.create(path)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * DateTimePrinter.new().printZoned(zdt, StdIoWrite(file)).unwrap()
 * when (val tryResult = file.flush()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = readToString(path)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "2024-06-15T07:00:00-04:00[America/NewYork]")
 * return Result.Ok(Unit)
 * ```
 */
public open class DateTimePrinter(
    public var p: io.github.kotlinmania.jiff.fmt.temporal.printer.DateTimePrinter,
) {
    /**
     * Use lowercase for the datetime separator and the `Z` (Zulu) UTC offset.
     *
     * This is disabled by default.
     *
     * # Example
     *
     * This example shows how to print a `Zoned` value with a lowercase
     * datetime separator.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val PRINTER: DateTimePrinter = DateTimePrinter.new().lowercase(true)
     * val zdt = when (val tryResult = date(2024, 6, 15).at(7, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * var buf = RustAllocString.new()
     * // Printing to a `String` can never fail.
     * PRINTER.printZoned(zdt, buf).unwrap()
     * check(buf == "2024-06-15t07:00:00-04:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun lowercase(yes: Boolean): DateTimePrinter {
        this.p = this.p.lowercase(yes)
        return this
    }

    /**
     * Use the given ASCII character to separate the date and time when
     * printing [Zoned], [Timestamp] or [civil.DateTime] values.
     *
     * This is set to `T` by default.
     *
     * # Example
     *
     * This example shows how to print a `Zoned` value with a different
     * datetime separator.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * // We use a weird non-standard character here, but typically one would
     * // use this method with an ASCII space.
     * val PRINTER: DateTimePrinter = DateTimePrinter.new().separator(126u.toUByte())
     * val zdt = when (val tryResult = date(2024, 6, 15).at(7, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * var buf = RustAllocString.new()
     * // Printing to a `String` can never fail.
     * PRINTER.printZoned(zdt, buf).unwrap()
     * check(buf == "2024-06-15~07:00:00-04:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun separator(asciiChar: UByte): DateTimePrinter {
        this.p = this.p.separator(asciiChar)
        return this
    }

    /**
     * Set the precision to use for formatting the fractional second component
     * of a time.
     *
     * The default is `None`, which will automatically set the precision based
     * on the value.
     *
     * When the precision is set to `N`, you'll always get precisely `N`
     * digits after a decimal point (unless `N == 0`, then no fractional
     * component is printed), even if they are `0`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val PRINTER: DateTimePrinter = DateTimePrinter.new().precision(3)
     * val zdt = when (val tryResult = date(2024, 6, 15).at(7, 0, 0, 123456789).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * var buf = RustAllocString.new()
     * // Printing to a `String` can never fail.
     * PRINTER.printZoned(zdt, buf).unwrap()
     * check(buf == "2024-06-15T07:00:00.123-04:00[US/Eastern]")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: available via formatting machinery
     *
     * When formatting datetime types that may contain a fractional second
     * component, this can be set via Rust's formatting DSL. Specifically,
     * it corresponds to the [std.fmt.Formatter.precision] setting.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 6, 15).at(7, 0, 0, 123000000).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(RustAllocString.from("$zdt") == "2024-06-15T07:00:00.123000-04:00[US/Eastern]")
     * // Precision values greater than 9 are clamped to 9.
     * check(RustAllocString.from("$zdt") == "2024-06-15T07:00:00.123000000-04:00[US/Eastern]")
     * // A precision of 0 implies the entire fractional
     * // component is always truncated.
     * check(RustAllocString.from("$zdt") == "2024-06-15T07:00:00-04:00[US/Eastern]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun precision(precision: UByte?): DateTimePrinter {
        this.p = this.p.precision(precision)
        return this
    }

    /**
     * Print a `Zoned` datetime to the given writer.
     *
     * # Errors
     *
     * This only returns an error when writing to the given [Write]
     * implementation would fail. Some such implementations, like for `String`
     * and `Vec<UByte>`, never fail (unless memory allocation fails). In such
     * cases, it would be appropriate to call `unwrap()` on the result.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val PRINTER: DateTimePrinter = DateTimePrinter.new()
     * val zdt = when (val tryResult = date(2024, 6, 15).at(7, 0, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * var buf = RustAllocString.new()
     * // Printing to a `String` can never fail.
     * PRINTER.printZoned(zdt, buf).unwrap()
     * check(buf == "2024-06-15T07:00:00-04:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun <W : Write> printZoned(zdt: Zoned, wtr: W): Result<Unit, Error> = this.p.printZoned(zdt, wtr)

    /**
     * Print a `Timestamp` datetime to the given writer.
     *
     * This will always write an RFC 3339 compatible string with a `Z` or
     * Zulu offset. Zulu is chosen in accordance with RFC 9557's update to
     * RFC 3339 that establishes the `- 00: 00` offset as equivalent to Zulu:
     *
     * > If the time in UTC is known, but the offset to local time is
     * > unknown, this can be represented with an offset of "Z".  (The
     * > original version of this specification provided -00:00 for this
     * > purpose, which is not allowed by ISO8601:2000 and therefore is
     * > less interoperable; Section 3.3 of RFC5322 describes a related
     * > convention for email, which does not have this problem).  This
     * > differs semantically from an offset of +00:00, which implies that
     * > UTC is the preferred reference point for the specified time.
     *
     * In other words, both Zulu time and `- 00: 00` mean "the time in UTC is
     * known, but the offset to local time is unknown."
     *
     * If you need to write an RFC 3339 timestamp with a specific offset,
     * use [DateTimePrinter.printTimestampWithOffset].
     *
     * # Errors
     *
     * This only returns an error when writing to the given [Write]
     * implementation would fail. Some such implementations, like for `String`
     * and `Vec<UByte>`, never fail (unless memory allocation fails). In such
     * cases, it would be appropriate to call `unwrap()` on the result.
     *
     * # Example
     *
     * ```kotlin
     * import Timestamp
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     *
     * val timestamp = Timestamp.new(0, 1).expect("one nanosecond after Unix epoch is always valid")
     * var buf = RustAllocString.new()
     * // Printing to a `String` can never fail.
     * DateTimePrinter.new().printTimestamp(timestamp, buf).unwrap()
     * check(buf == "1970-01-01T00:00:00.000000001Z")
     * ```
     */
    public open fun <W : Write> printTimestamp(timestamp: Timestamp, wtr: W): Result<Unit, Error> = this.p.printTimestamp(timestamp, null, wtr)

    /**
     * Print a `Timestamp` datetime to the given writer with the given offset.
     *
     * This will always write an RFC 3339 compatible string with an offset.
     *
     * This will never write either `Z` (for Zulu time) or `- 00: 00` as an
     * offset. This is because Zulu time (and `- 00: 00`) mean "the time in UTC
     * is known, but the offset to local time is unknown." Since this routine
     * accepts an explicit offset, the offset is known. For example,
     * `Offset.UTC` will be formatted as `+ 00: 00`.
     *
     * To write an RFC 3339 string in Zulu time, use
     * [DateTimePrinter.printTimestamp].
     *
     * # Errors
     *
     * This only returns an error when writing to the given [Write]
     * implementation would fail. Some such implementations, like for `String`
     * and `Vec<UByte>`, never fail (unless memory allocation fails). In such
     * cases, it would be appropriate to call `unwrap()` on the result.
     *
     * # Example
     *
     * ```kotlin
     * import Timestamp
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import jiff.tz.offset
     *
     * val timestamp = Timestamp.new(0, 1).expect("one nanosecond after Unix epoch is always valid")
     * var buf = RustAllocString.new()
     * // Printing to a `String` can never fail.
     * DateTimePrinter.new().printTimestampWithOffset(timestamp, offset(-5), buf).unwrap()
     * check(buf == "1969-12-31T19:00:00.000000001-05:00")
     * ```
     *
     * # Example: `Offset.UTC` formats as `+ 00: 00`
     *
     * ```kotlin
     * import Timestamp
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import tz.Offset
     *
     * val timestamp = Timestamp.new(0, 1).expect("one nanosecond after Unix epoch is always valid")
     * var buf = RustAllocString.new()
     * // Printing to a `String` can never fail.
     * DateTimePrinter.new().printTimestampWithOffset(timestamp, Offset.UTC, buf).unwrap()
     * check(buf == "1970-01-01T00:00:00.000000001+00:00")
     * ```
     */
    public open fun <W : Write> printTimestampWithOffset(timestamp: Timestamp, offset: Offset, wtr: W): Result<Unit, Error> = this.p.printTimestamp(timestamp, offset, wtr)

    /**
     * Print a `civil.DateTime` to the given writer.
     *
     * # Errors
     *
     * This only returns an error when writing to the given [Write]
     * implementation would fail. Some such implementations, like for `String`
     * and `Vec<UByte>`, never fail (unless memory allocation fails). In such
     * cases, it would be appropriate to call `unwrap()` on the result.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import jiff.civil.date
     *
     * val PRINTER: DateTimePrinter = DateTimePrinter.new()
     * val d = date(2024, 6, 15).at(7, 0, 0, 0)
     * var buf = RustAllocString.new()
     * // Printing to a `String` can never fail.
     * PRINTER.printDatetime(d, buf).unwrap()
     * check(buf == "2024-06-15T07:00:00")
     * ```
     */
    public open fun <W : Write> printDatetime(dt: DateTime, wtr: W): Result<Unit, Error> = this.p.printDatetime(dt, wtr)

    /**
     * Print a `civil.Date` to the given writer.
     *
     * # Errors
     *
     * This only returns an error when writing to the given [Write]
     * implementation would fail. Some such implementations, like for `String`
     * and `Vec<UByte>`, never fail (unless memory allocation fails). In such
     * cases, it would be appropriate to call `unwrap()` on the result.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import jiff.civil.date
     *
     * val PRINTER: DateTimePrinter = DateTimePrinter.new()
     * val d = date(2024, 6, 15)
     * var buf = RustAllocString.new()
     * // Printing to a `String` can never fail.
     * PRINTER.printDate(d, buf).unwrap()
     * check(buf == "2024-06-15")
     * ```
     */
    public open fun <W : Write> printDate(date: Date, wtr: W): Result<Unit, Error> = this.p.printDate(date, wtr)

    /**
     * Print a `civil.Time` to the given writer.
     *
     * # Errors
     *
     * This only returns an error when writing to the given [Write]
     * implementation would fail. Some such implementations, like for `String`
     * and `Vec<UByte>`, never fail (unless memory allocation fails). In such
     * cases, it would be appropriate to call `unwrap()` on the result.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import jiff.civil.time
     *
     * val PRINTER: DateTimePrinter = DateTimePrinter.new()
     * val t = time(7, 0, 0, 0)
     * var buf = RustAllocString.new()
     * // Printing to a `String` can never fail.
     * PRINTER.printTime(t, buf).unwrap()
     * check(buf == "07:00:00")
     * ```
     */
    public open fun <W : Write> printTime(time: Time, wtr: W): Result<Unit, Error> = this.p.printTime(time, wtr)

    /**
     * Print a `TimeZone`.
     *
     * This will emit one of three different categories of strings:
     *
     * 1. An IANA Time Zone Database identifier. For example,
     * `America / NewYork` or `UTC`.
     * 2. A fixed offset. For example, `- 05: 00` or `- 00: 44: 30`.
     * 3. A POSIX time zone string. For example, `EST5EDT, M3.2.0, M11.1.0`.
     *
     * # Differences with RFC 9557 annotations
     *
     * Jiff's [Offset] has second precision. If a `TimeZone` is a fixed
     * offset and has fractional minutes, then they will be expressed in the
     * `[+ -] HH: MM: SS` format. Otherwise, the `: SS` will be omitted.
     *
     * This differs from RFC 3339 and RFC 9557 because neither support
     * sub-minute resolution in UTC offsets. Indeed, if one were to format
     * a `Zoned` with an offset that contains fractional minutes, the offset
     * would be rounded to the nearest minute to preserve compatibility with
     * RFC 3339 and RFC 9557. However, this routine does no such rounding.
     * This is because there is no RFC standardizing the serialization of
     * a lone time zone, and there is otherwise no need to reduce an offset's
     * precision.
     *
     * # Errors
     *
     * In some rare cases, serialization may fail when there is no succinct
     * representation of a time zone. One specific case in which this
     * occurs is when `TimeZone` is a user's system time zone derived from
     * `/ etc / localtime`, but where an IANA time zone identifier could not
     * be found. This can occur, for example, when `/ etc / localtime` is not
     * symlinked to an entry in `/ usr / share / zoneinfo`.
     *
     * An error can also occur when writing to the given [Write]
     * implementation would fail. Some such implementations, like for `String`
     * and `Vec<UByte>`, never fail (unless memory allocation fails).
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.tz
     * import jiff.tz.offset
     * import tz.TimeZone
     *
     * val PRINTER: DateTimePrinter = DateTimePrinter.new()
     * // IANA time zone
     * val tz = when (val tryResult = TimeZone.get("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * var buf = RustAllocString.new()
     * when (val tryResult = PRINTER.printTimeZone(tz, buf)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(buf == "US/Eastern")
     * // Fixed offset
     * val tz1 = TimeZone.fixed(offset(-5))
     * var buf1 = RustAllocString.new()
     * when (val tryResult = PRINTER.printTimeZone(tz1, buf1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(buf1 == "-05:00")
     * // POSIX time zone
     * val tz2 = when (val tryResult = TimeZone.posix("EST5EDT,M3.2.0,M11.1.0")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * var buf2 = RustAllocString.new()
     * when (val tryResult = PRINTER.printTimeZone(tz2, buf2)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(buf2 == "EST5EDT,M3.2.0,M11.1.0")
     * // The error case for a time zone that doesn't fall
     * // into one of the three categories about is not easy
     * // to create artificially. The only way, at time of
     * // writing, to produce it is via `TimeZone.system()`
     * // with a non-symlinked `/ etc / timezone`. (Or `TZ` set
     * // to the path of a similar file.)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun <W : Write> printTimeZone(tz: TimeZone, wtr: W): Result<Unit, Error> = this.p.printTimeZone(tz, wtr)

    /**
     * Print the `Pieces` of a Temporal datetime.
     *
     * # Errors
     *
     * This only returns an error when writing to the given [Write]
     * implementation would fail. Some such implementations, like for `String`
     * and `Vec<UByte>`, never fail (unless memory allocation fails). In such
     * cases, it would be appropriate to call `unwrap()` on the result.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import jiff.civil.date
     * import jiff.fmt.temporal.Pieces
     *
     * val PRINTER: DateTimePrinter = DateTimePrinter.new()
     * val pieces = Pieces.from(date(2024, 6, 15)).withTimeZoneName("US/Eastern")
     * var buf = RustAllocString.new()
     * // Printing to a `String` can never fail.
     * PRINTER.printPieces(pieces, buf).unwrap()
     * check(buf == "2024-06-15[US/Eastern]")
     * ```
     */
    public open fun <W : Write> printPieces(pieces: Pieces, wtr: W): Result<Unit, Error> = this.p.printPieces(pieces, wtr)

    public companion object {
        /**
         * Create a new Temporal datetime printer with the default configuration.
         */
        public fun new(): DateTimePrinter = DateTimePrinter(p = io.github.kotlinmania.jiff.fmt.temporal.printer.DateTimePrinter.new())
    }
}

/**
 * A parser for Temporal durations.
 *
 * Note that in Jiff, a "Temporal duration" is called a "span."
 *
 * See the [`fmt.temporal`](fmt.temporal) module documentation for
 * more information on the specific format used.
 *
 * # Example
 *
 * This example shows how to parse a [Span] from a byte string. (That is,
 * `[UByte]` and not a `String`.)
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 *
 * // A parser can be created in a const context.
 * var PARSER: SpanParser = SpanParser.new()
 * val span = when (val tryResult = PARSER.parseSpan("P3y7m25dT7h36m".encodeToByteArray())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(span == 3.years().months(7).days(25).hours(7).minutes(36).fieldwise())
 * return Result.Ok(Unit)
 * ```
 */
public open class SpanParser(
    public var p: io.github.kotlinmania.jiff.fmt.temporal.parser.SpanParser,
) {
    /**
     * Parse a span string into a [Span] value.
     *
     * # Errors
     *
     * This returns an error if the span string given is invalid or if it
     * is valid but doesn't fit in the span range supported by Jiff.
     *
     * # Example
     *
     * This shows a basic example of using this routine.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * var PARSER: SpanParser = SpanParser.new()
     * val span = when (val tryResult = PARSER.parseSpan("PT48m".encodeToByteArray())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span == 48.minutes().fieldwise())
     * return Result.Ok(Unit)
     * ```
     *
     * Note that unless you need to parse a span from a byte string,
     * at time of writing, there is no other advantage to using this
     * parser directly. It is likely more convenient to just use the
     * [`FromStr`](std.str.FromStr) trait implementation on [Span]:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import span.Span
     *
     * val span = when (val tryResult = "PT48m".parse<Span>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(span == 48.minutes().fieldwise())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun parseSpan(input: List<UByte>): Result<Span, Error> {
        val input1 = input
        val parsed = when (val tryResult = this.p.parseTemporalDuration(input1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
        val span = when (val tryResult = parsed.intoFull()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
        return Result.Ok<Span, Error>(span)
    }

    /**
     * Parse an ISO 8601 duration string into a [SignedDuration] value.
     *
     * # Errors
     *
     * This returns an error if the span string given is invalid or if it is
     * valid but can't be converted to a `SignedDuration`. This can occur
     * when the parsed time exceeds the minimum and maximum `SignedDuration`
     * values, or if there are any non-zero units greater than hours.
     *
     * # Example
     *
     * This shows a basic example of using this routine.
     *
     * ```kotlin
     * import SignedDuration
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * var PARSER: SpanParser = SpanParser.new()
     * val duration = when (val tryResult = PARSER.parseDuration("PT48m".encodeToByteArray())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(duration == SignedDuration.fromMins(48))
     * return Result.Ok(Unit)
     * ```
     *
     * Note that unless you need to parse a span from a byte string,
     * at time of writing, there is no other advantage to using this
     * parser directly. It is likely more convenient to just use
     * the [`FromStr`](std.str.FromStr) trait implementation on
     * [SignedDuration]:
     *
     * ```kotlin
     * import SignedDuration
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * val duration = when (val tryResult = "PT48m".parse<SignedDuration>()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(duration == SignedDuration.fromMins(48))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun parseDuration(input: List<UByte>): Result<SignedDuration, Error> {
        val input1 = input
        val parsed = when (val tryResult = this.p.parseSignedDuration(input1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<SignedDuration, Error>(tryResult.errValue()) }
        val dur = when (val tryResult = parsed.intoFull()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<SignedDuration, Error>(tryResult.errValue()) }
        return Result.Ok<SignedDuration, Error>(dur)
    }

    public companion object {
        /**
         * Create a new Temporal datetime printer with the default configuration.
         */
        public fun new(): SpanParser = SpanParser(p = io.github.kotlinmania.jiff.fmt.temporal.parser.SpanParser.new())
    }
}

/**
 * A printer for Temporal durations.
 *
 * Note that in Jiff, a "Temporal duration" is called a "span."
 *
 * This printer converts an in memory representation of a duration of time
 * to a machine (but also human) readable format. Using this printer,
 * one can convert a [Span] to a string. Note that a `Span` provides a
 * [`Display`](std.fmt.Display) trait implementation that utilize the
 * default configuration of this printer. However, this printer can print
 * directly to anything that implements the [`fmt.Write`](Write) trait.
 *
 * See the [`fmt.temporal`](fmt.temporal) module documentation for
 * more information on the specific format used.
 *
 * # Example
 *
 * This is a basic example showing how to print a [Span] directly to a
 * `Vec<UByte>`.
 *
 * ```kotlin
 * // A printer can be created in a const context.
 * val PRINTER: SpanPrinter = SpanPrinter.new()
 * val span = 48.minutes()
 * val buf = Vec.new()
 * // Printing to a `Vec<UByte>` can never fail.
 * PRINTER.printSpan(span, buf).unwrap()
 * check(buf == "PT48M".encodeToByteArray().map { it.toUByte() })
 * ```
 *
 * # Example: using adapters with `std.io.Write` and `std.fmt.Write`
 *
 * By using the [`StdIoWrite`](StdIoWrite) and
 * [`StdFmtWrite`](StdFmtWrite) adapters, one can print spans
 * directly to implementations of `std.io.Write` and `std.fmt.Write`,
 * respectively. The example below demonstrates writing to anything
 * that implements `std.io.Write`. Similar code can be written for
 * `std.fmt.Write`.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.alloc.io.buffered.bufwriter.BufWriter
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import io.github.kotlinmania.rustlang.std.fs.File
 * import io.github.kotlinmania.rustlang.std.fs.readToString
 * import io.github.kotlinmania.rustlang.std.path.Path
 * import jiff.fmt.StdIoWrite
 *
 * val span = 48.minutes()
 * val path = Path.new("/tmp/output")
 * var file = BufWriter.new(when (val tryResult = File.create(path)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * SpanPrinter.new().printSpan(span, StdIoWrite(file)).unwrap()
 * when (val tryResult = file.flush()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(when (val tryResult = readToString(path)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "PT48m")
 * return Result.Ok(Unit)
 * ```
 */
public open class SpanPrinter(
    public var p: io.github.kotlinmania.jiff.fmt.temporal.printer.SpanPrinter,
) {
    /**
     * Use lowercase for unit designator labels.
     *
     * By default, unit designator labels are written in uppercase.
     *
     * # Example
     *
     * This shows the difference between the default (uppercase) and enabling
     * lowercase. Lowercase unit designator labels tend to be easier to read
     * (in this author's opinion), but they aren't as broadly supported since
     * they are an extension to ISO 8601.
     *
     * ```kotlin
     * val span = 5.years().days(10).hours(1)
     * val printer = SpanPrinter.new()
     * check(printer.spanToString(span) == "P5Y10DT1H")
     * check(printer.lowercase(true).spanToString(span) == "P5y10dT1h")
     * ```
     */
    public open fun lowercase(yes: Boolean): SpanPrinter = SpanPrinter(p = this.p.lowercase(yes))

    /**
     * Print a `Span` to the given writer.
     *
     * # Errors
     *
     * This only returns an error when writing to the given [Write]
     * implementation would fail. Some such implementations, like for `String`
     * and `Vec<UByte>`, never fail (unless memory allocation fails). In such
     * cases, it would be appropriate to call `unwrap()` on the result.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     *
     * val PRINTER: SpanPrinter = SpanPrinter.new()
     * val span = 3.years().months(5)
     * var buf = RustAllocString.new()
     * // Printing to a `String` can never fail.
     * PRINTER.printSpan(span, buf).unwrap()
     * check(buf == "P3Y5M")
     * ```
     */
    public open fun <W : Write> printSpan(span: Span, wtr: W): Result<Unit, Error> = this.p.printSpan(span, wtr)

    /**
     * Print a `SignedDuration` to the given writer.
     *
     * This balances the units of the duration up to at most hours
     * automatically.
     *
     * # Errors
     *
     * This only returns an error when writing to the given [Write]
     * implementation would fail. Some such implementations, like for `String`
     * and `Vec<UByte>`, never fail (unless memory allocation fails). In such
     * cases, it would be appropriate to call `unwrap()` on the result.
     *
     * # Example
     *
     * ```kotlin
     * import SignedDuration
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     *
     * val PRINTER: SpanPrinter = SpanPrinter.new()
     * val dur = SignedDuration.new(86525, 123000789)
     * var buf = RustAllocString.new()
     * // Printing to a `String` can never fail.
     * PRINTER.printDuration(dur, buf).unwrap()
     * check(buf == "PT24H2M5.123000789S")
     * // Negative durations are supported.
     * buf.clear()
     * PRINTER.printDuration(-dur, buf).unwrap()
     * check(buf == "-PT24H2M5.123000789S")
     * ```
     */
    public open fun <W : Write> printDuration(duration: SignedDuration, wtr: W): Result<Unit, Error> = this.p.printDuration(duration, wtr)

    public companion object {
        /**
         * Create a new Temporal span printer with the default configuration.
         */
        public fun new(): SpanPrinter = SpanPrinter(p = io.github.kotlinmania.jiff.fmt.temporal.printer.SpanPrinter.new())
    }
}
