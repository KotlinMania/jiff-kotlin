package io.github.kotlinmania.jiff.fmt.strtime

import io.github.kotlinmania.jiff.civil.date.Date
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.civil.isoweekdate.ISOWeekDate
import io.github.kotlinmania.jiff.civil.time.Time
import io.github.kotlinmania.jiff.civil.weekday.Weekday
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.context
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.error.withContext
import io.github.kotlinmania.jiff.fmt.StdFmtWrite
import io.github.kotlinmania.jiff.fmt.Write
import io.github.kotlinmania.jiff.fmt.strtime.format.Formatter
import io.github.kotlinmania.jiff.fmt.strtime.format.format
import io.github.kotlinmania.jiff.fmt.strtime.parse.Parser
import io.github.kotlinmania.jiff.shared.posix.toDatetime
import io.github.kotlinmania.jiff.shared.util.arraystr.Abbreviation
import io.github.kotlinmania.jiff.shared.util.arraystr.ArrayStr
import io.github.kotlinmania.jiff.shared.util.escape.Bytes
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.db.TimeZoneDatabase
import io.github.kotlinmania.jiff.tz.db.db
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.tz.offset.OffsetConflict
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.parse.i64
import io.github.kotlinmania.jiff.util.parse.offseter
import io.github.kotlinmania.jiff.util.parse.split
import io.github.kotlinmania.jiff.util.t.Day
import io.github.kotlinmania.jiff.util.t.DayOfYear
import io.github.kotlinmania.jiff.util.t.Hour
import io.github.kotlinmania.jiff.util.t.ISOWeek
import io.github.kotlinmania.jiff.util.t.ISOYear
import io.github.kotlinmania.jiff.util.t.Minute
import io.github.kotlinmania.jiff.util.t.Month
import io.github.kotlinmania.jiff.util.t.Second
import io.github.kotlinmania.jiff.util.t.SubsecNanosecond
import io.github.kotlinmania.jiff.util.t.WeekNum
import io.github.kotlinmania.jiff.util.t.Year
import io.github.kotlinmania.jiff.util.t.c
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.core.char.methods.isAsciiDigit
import io.github.kotlinmania.rustlang.core.convert.AsRef
import io.github.kotlinmania.rustlang.core.convert.num.from
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.fmt.DebugStruct
import io.github.kotlinmania.rustlang.core.num.checkedSub
import io.github.kotlinmania.rustlang.core.result.Result

// Design:
//
// This is meant to be very similar to libc's `class tm` in that it
// represents civil time, although may have an offset attached to it, in which
// case it represents an absolute time. The main difference is that each field
// is explicitly optional, where as in C, there's no way to tell whether a
// field is "set" or not. In C, this isn't so much a problem, because the
// caller needs to explicitly pass in a pointer to a `class tm`, and so the
// API makes it clear that it's going to mutate the time.
//
// But in Rust, we really just want to accept a format string, an input and
// return a fresh datetime. (Nevermind the fact that we don't provide a way
// to mutate datetimes in place.) We could just use "default" units like you
// might in C, but it would be very surprising if `% m - % d` just decided to fill
// in the year for you with some default value. So we track which pieces have
// been set individually and return errors when requesting, e.g., a `Date`
// when no `year` has been parsed.
//
// We do permit time units to be filled in by default, as-is consistent with
// the rest of Jiff's API. e.g., If a `DateTime` is requested but the format
// string has no directives for time, we'll happy default to midnight. The
// only catch is that you can't omit time units bigger than any present time
// unit. For example, only `% M` doesn't fly. If you want to parse minutes, you
// also have to parse hours.
//
// This design does also let us possibly do "incomplete" parsing by asking
// the caller for a datetime to "seed" a `Fields` struct, and then execute
// parsing. But Jiff doesn't currently expose an API to do that. But this
// implementation was intentionally designed to support that use case, C
// style, if it comes up.

/**
 * The "broken down time" used by parsing and formatting.
 *
 * This is a lower level aspect of the `strptime` and `strftime` APIs that you
 * probably won't need to use directly. The main use case is if you want to
 * observe formatting errors or if you want to format a datetime to something
 * other than a `String` via the [`fmt.Write`](Write) trait.
 *
 * Otherwise, typical use of this module happens indirectly via APIs like
 * [Zoned.strptime] and [Zoned.strftime].
 *
 * # Design
 *
 * This is the type that parsing writes to and formatting reads from. That
 * is, parsing proceeds by writing individual parsed fields to this type, and
 * then converting the fields to datetime types like [Zoned] only after
 * parsing is complete. Similarly, formatting always begins by converting
 * datetime types like `Zoned` into a `BrokenDownTime`, and then formatting
 * the individual fields from there.
 */
public open class BrokenDownTime(
    internal var year: Year?,
    internal var month: Month?,
    internal var day: Day?,
    internal var dayOfYear: DayOfYear?,
    internal var isoWeekYear: ISOYear?,
    internal var isoWeek: ISOWeek?,
    public var weekSun: WeekNum?,
    public var weekMon: WeekNum?,
    internal var hour: Hour?,
    internal var minute: Minute?,
    internal var second: Second?,
    public var subsec: SubsecNanosecond?,
    internal var offset: Offset?,
    // Used to confirm that it is consistent
    // with the date given. It usually isn't
    // used to pick a date on its own, but can
    // be for week dates.
    internal var weekday: Weekday?,
    // Only generally useful with %I. But can still
    // be used with, say, %H. In that case, AM will
    // turn 13 o'clock to 1 o'clock.
    internal var meridiem: Meridiem?,
    // The time zone abbreviation. Used only when
    // formatting a `Zoned`.
    public var tzabbrev: Abbreviation?,
) {
    /**
     * Format this broken down time using the format string given.
     *
     * See the [module documentation](self) for details on what's supported.
     *
     * This routine is like the module level free function
     * [`strtime.format`](parse()), except it takes a
     * [`fmt.Write`](Write) trait implementations instead of assuming
     * you want a `String`.
     *
     * # Errors
     *
     * This returns an error when formatting failed. Formatting can fail
     * either because of an invalid format string, or if formatting requires
     * a field in `BrokenDownTime` to be set that isn't. For example, trying
     * to format a [DateTime] with the `% z` specifier will fail because a
     * `DateTime` has no time zone or offset information associated with it.
     *
     * Formatting also fails if writing to the given writer fails.
     *
     * # Example
     *
     * This example shows a formatting option, `% Z`, that isn't available
     * during parsing. Namely, `% Z` inserts a time zone abbreviation. This
     * is generally only intended for display purposes, since it can be
     * ambiguous when parsing.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val zdt = when (val tryResult = date(2024, 7, 9).at(16, 24, 0, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val tm = BrokenDownTime.from(zdt)
     * var buf = RustAllocString.new()
     * when (val tryResult = tm.format("%a %b %e %I:%M:%S %p %Z %Y", buf)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(buf == "Tue Jul  9 04:24:00 PM EDT 2024")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun <W : Write> format(format: AsRef<List<UByte>>, wtr: W): Result<Unit, Error> {
        val fmt = format.asRef()
        val formatter = Formatter(fmt = fmt, tm = this, wtr = wtr)
        when (val tryResult = formatter.format().context("strftime formatting failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Extracts a zoned datetime from this broken down time.
     *
     * When an IANA time zone identifier is
     * present but an offset is not, then the
     * [`Disambiguation.Compatible`](tz.Disambiguation.Compatible)
     * strategy is used if the parsed datetime is ambiguous in the time zone.
     *
     * If you need to use a custom time zone database for doing IANA time
     * zone identifier lookups (via the `% Q` directive), then use
     * [BrokenDownTime.toZonedWith].
     *
     * # Warning
     *
     * The `strtime` module APIs do not require an IANA time zone identifier
     * to parse a `Zoned`. If one is not used, then if you format a zoned
     * datetime in a time zone like `America / NewYork` and then parse it back
     * again, the zoned datetime you get back will be a "fixed offset" zoned
     * datetime. This in turn means it will not perform daylight saving time
     * safe arithmetic.
     *
     * However, the `% Q` directive may be used to both format and parse an
     * IANA time zone identifier. It is strongly recommended to use this
     * directive whenever one is formatting or parsing `Zoned` values.
     *
     * # Errors
     *
     * This returns an error if there weren't enough components to construct
     * a civil datetime _and_ either a UTC offset or a IANA time zone
     * identifier. When both a UTC offset and an IANA time zone identifier
     * are found, then [OffsetConflict.Reject] is used to detect any
     * inconsistency between the offset and the time zone.
     *
     * # Example
     *
     * This example shows how to parse a zoned datetime:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.strtime
     *
     * val zdt = when (val tryResult = when (val tryResult = jiff.fmt.strtime.parse("%F %H:%M %:z %:Q", "2024-07-14 21:14 -04:00 US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toZoned()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.toString() == "2024-07-14T21:14:00-04:00[US/Eastern]")
     * return Result.Ok(Unit)
     * ```
     *
     * This shows that an error is returned when the offset is inconsistent
     * with the time zone. For example, `US / Eastern` is in daylight saving
     * time in July 2024:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.strtime
     *
     * val result = when (val tryResult = jiff.fmt.strtime.parse("%F %H:%M %:z %:Q", "2024-07-14 21:14 -05:00 US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toZoned()
     * check(result.unwrapErr().toString() == "datetime 2024-07-14T21:14:00 could not resolve to a timestamp since `reject` conflict resolution was chosen, and because datetime has offset -05, but the time zone US/Eastern for the given datetime unambiguously has offset -04")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun toZoned(): Result<Zoned, Error> = this.toZonedWith(db())

    /**
     * Extracts a zoned datetime from this broken down time and uses the time
     * zone database given for any IANA time zone identifier lookups.
     *
     * An IANA time zone identifier lookup is only performed when this
     * `BrokenDownTime` contains an IANA time zone identifier. An IANA time
     * zone identifier can be parsed with the `% Q` directive.
     *
     * When an IANA time zone identifier is
     * present but an offset is not, then the
     * [`Disambiguation.Compatible`](tz.Disambiguation.Compatible)
     * strategy is used if the parsed datetime is ambiguous in the time zone.
     *
     * # Warning
     *
     * The `strtime` module APIs do not require an IANA time zone identifier
     * to parse a `Zoned`. If one is not used, then if you format a zoned
     * datetime in a time zone like `America / NewYork` and then parse it back
     * again, the zoned datetime you get back will be a "fixed offset" zoned
     * datetime. This in turn means it will not perform daylight saving time
     * safe arithmetic.
     *
     * However, the `% Q` directive may be used to both format and parse an
     * IANA time zone identifier. It is strongly recommended to use this
     * directive whenever one is formatting or parsing `Zoned` values.
     *
     * # Errors
     *
     * This returns an error if there weren't enough components to construct
     * a civil datetime _and_ either a UTC offset or a IANA time zone
     * identifier. When both a UTC offset and an IANA time zone identifier
     * are found, then [OffsetConflict.Reject] is used to detect any
     * inconsistency between the offset and the time zone.
     *
     * # Example
     *
     * This example shows how to parse a zoned datetime:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.strtime
     * import jiff.tz.db
     *
     * val zdt = when (val tryResult = when (val tryResult = jiff.fmt.strtime.parse("%F %H:%M %:z %:Q", "2024-07-14 21:14 -04:00 US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toZonedWith(db())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.toString() == "2024-07-14T21:14:00-04:00[US/Eastern]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun toZonedWith(db: TimeZoneDatabase): Result<Zoned, Error> {
        val dt = when (val tryResult = this.toDatetime().context("datetime required to parse zoned datetime")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        return run {
            val matchVal = Pair(this.offset, this.ianaTimeZone())
            when {
                matchVal.first == null && matchVal.second == null -> err(err("either offset (from %z) or IANA time zone identifier (from %Q) is required for parsing zoned datetime"))
                matchVal.first != null && matchVal.second == null -> {
                    val offset = matchVal.first!!
                    val ts =
                        when (val tryResult = offset.toTimestamp(dt).withContext({
                            err("parsed datetime {dt} and offset {offset}, but combining them into a zoned datetime is outside Jiff's supported timestamp range")
                        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
                    Result.Ok<Zoned, Error>(ts.toZoned(TimeZone.fixed(offset)))
                }
                matchVal.first == null && matchVal.second != null -> {
                    val iana = matchVal.second!!
                    val tz = when (val tryResult = db.get(iana)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
                    val zdt = when (val tryResult = tz.toZoned(dt)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
                    Result.Ok<Zoned, Error>(zdt)
                }
                else -> {
                    val offset1 = matchVal.first!!
                    val iana1 = matchVal.second!!
                    val tz1 = when (val tryResult = db.get(iana1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
                    val azdt = when (val tryResult = OffsetConflict.Reject.resolve(dt, offset1, tz1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
                    // Guaranteed that if OffsetConflict.Reject doesn't reject,
                    // then we get back an unambiguous zoned datetime.
                    val zdt1 = azdt.unambiguous().unwrap()
                    Result.Ok<Zoned, Error>(zdt1)
                }
            }
        }
    }

    /**
     * Extracts a timestamp from this broken down time.
     *
     * # Errors
     *
     * This returns an error if there weren't enough components to construct
     * a civil datetime _and_ a UTC offset.
     *
     * # Example
     *
     * This example shows how to parse a timestamp from a broken down time:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.strtime
     *
     * val ts = when (val tryResult = when (val tryResult = jiff.fmt.strtime.parse("%F %H:%M %:z", "2024-07-14 21:14 -04:00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toTimestamp()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts.toString() == "2024-07-15T01:14:00Z")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun toTimestamp(): Result<Timestamp, Error> {
        val dt = when (val tryResult = this.toDatetime().context("datetime required to parse timestamp")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
        val offset = when (val tryResult = this.toOffset().context("offset required to parse timestamp")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, Error>(tryResult.errValue()) }
        return offset.toTimestamp(dt).withContext({
            err("parsed datetime {dt} and offset {offset}, but combining them into a timestamp is outside Jiff's supported timestamp range")
        })
    }

    public open fun toOffset(): Result<Offset, Error> {
        val offset = this.offset ?: return err(err("parsing format did not include time zone offset directive"))
        return Result.Ok<Offset, Error>(offset)
    }

    /**
     * Extracts a civil datetime from this broken down time.
     *
     * # Errors
     *
     * This returns an error if there weren't enough components to construct
     * a civil datetime. This means there must be at least a year, month and
     * day.
     *
     * It's okay if there are more units than are needed to construct a civil
     * datetime. For example, if this broken down time contains an offset,
     * then it won't prevent a conversion to a civil datetime.
     *
     * # Example
     *
     * This example shows how to parse a civil datetime from a broken down
     * time:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.strtime
     *
     * val dt = when (val tryResult = when (val tryResult = jiff.fmt.strtime.parse("%F %H:%M", "2024-07-14 21:14")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toDatetime()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(dt.toString() == "2024-07-14T21:14:00")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun toDatetime(): Result<DateTime, Error> {
        val date = when (val tryResult = this.toDate().context("date required to parse datetime")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
        val time = when (val tryResult = this.toTime().context("time required to parse datetime")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
        return Result.Ok<DateTime, Error>(DateTime.fromParts(date, time))
    }

    /**
     * Extracts a civil date from this broken down time.
     *
     * This requires that the year is set along with a way to identify the day
     * in the year. This can be done by either setting the month and the day
     * of the month (`% m` and `% d`), or by setting the day of the year (`% j`).
     *
     * # Errors
     *
     * This returns an error if there weren't enough components to construct
     * a civil date. This means there must be at least a year and either the
     * month and day or the day of the year.
     *
     * It's okay if there are more units than are needed to construct a civil
     * datetime. For example, if this broken down time contain a civil time,
     * then it won't prevent a conversion to a civil date.
     *
     * # Example
     *
     * This example shows how to parse a civil date from a broken down time:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.strtime
     *
     * val date = when (val tryResult = when (val tryResult = jiff.fmt.strtime.parse("%m/%d/%y", "7/14/24")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toDate()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(date.toString() == "2024-07-14")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun toDate(): Result<Date, Error> {
        val year = this.year ?: run {
            // The Gregorian year and ISO week year may be parsed separately.
            // That is, they are two different fields. So if the Gregorian year
            // is absent, we might still have an ISO 8601 week date.
            when (val matchVal = when (val tryResult = this.toDateFromIso()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }) {
                null -> {}
                else -> {
                    val date = matchVal
                    return Result.Ok<Date, Error>(date)
                }
            }
            return err(err("missing year, date cannot be created"))
        }
        var date1 = when (val tryResult = this.toDateFromGregorian(year)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
        if (date1 == null) {
            date1 = when (val tryResult = this.toDateFromIso()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
        }
        if (date1 == null) {
            date1 = when (val tryResult = this.toDateFromDayOfYear(year)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
        }
        if (date1 == null) {
            date1 = when (val tryResult = this.toDateFromWeekSun(year)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
        }
        if (date1 == null) {
            date1 = when (val tryResult = this.toDateFromWeekMon(year)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
        }
        val date2 = date1 ?: return err(err("a month/day, day-of-year or week date must be present to create a date, but none were found"))
        when (val matchVal1 = this.weekday) {
            null -> {}
            else -> {
                val weekday = matchVal1
                if (weekday != date2.weekday()) {
                    return err(err("parsed weekday {weekday} does not match weekday {got} from parsed date {date}", weekday = weekdayNameFull(weekday), got = weekdayNameFull(date2.weekday())))
                }
            }
        }
        return Result.Ok<Date, Error>(date2)
    }

    public open fun toDateFromGregorian(year: Year): Result<Date?, Error> {
        val month = this.month ?: return Result.Ok<Date?, Error>(null)
        val day = this.day ?: return Result.Ok<Date?, Error>(null)
        return Result.Ok<Date?, Error>(when (val tryResult = Date.newRanged(year, month, day).context("invalid date")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date?, Error>(tryResult.errValue()) })
    }

    public open fun toDateFromDayOfYear(year: Year): Result<Date?, Error> {
        val doy = this.dayOfYear ?: return Result.Ok<Date?, Error>(null)
        return Result.Ok<Date?, Error>(run {
            val first = Date.newRanged(year, c(1L), c(1L)).unwrap()
            when (val tryResult = first.with().dayOfYear(doy.get()).build().context("invalid date")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date?, Error>(tryResult.errValue()) }
        })
    }

    public open fun toDateFromIso(): Result<Date?, Error> {
        val y = this.isoWeekYear ?: return Result.Ok<Date?, Error>(null)
        val w = this.isoWeek ?: return Result.Ok<Date?, Error>(null)
        val d = this.weekday ?: return Result.Ok<Date?, Error>(null)
        val wd = when (val tryResult = ISOWeekDate.newRanged(y, w, d).context("invalid ISO 8601 week date")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date?, Error>(tryResult.errValue()) }
        return Result.Ok<Date?, Error>(wd.date())
    }

    public open fun toDateFromWeekSun(year: Year): Result<Date?, Error> {
        val week = this.weekSun ?: return Result.Ok<Date?, Error>(null)
        val weekday = this.weekday ?: return Result.Ok<Date?, Error>(null)
        val week1 = Short.from(week)
        val wday = weekday.toSundayZeroOffset().toShort()
        val firstOfYear = when (val tryResult = Date.newRanged(year, c(1L), c(1L)).context("invalid date")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date?, Error>(tryResult.errValue()) }
        val firstSunday = when (val tryResult = firstOfYear.nthWeekdayOfMonth(1, Weekday.Sunday).map({ d -> d.dayOfYear() }).context("invalid date")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date?, Error>(tryResult.errValue()) }
        val doy2 =
            if (week1 == 0.toShort()) {
                val daysBeforeFirstSunday = 7.toShort() - wday
                val doy = when (val tryResult = (firstSunday.checkedSub(daysBeforeFirstSunday)?.let { Result.Ok<Date?, Error>(it) } ?: Result.Err<Date?, Error>(err("weekday `{weekday:?}` is not valid for Sunday based week number `{week}` in year `{year}`")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date?, Error>(tryResult.errValue()) }
                if (doy == 0) {
                    return err(err("weekday `{weekday:?}` is not valid for Sunday based week number `{week}` in year `{year}`"))
                }
                doy
            } else {
                val daysSinceFirstSunday = ((week1 - 1.toShort()) * 7.toShort() + wday).toShort()
                val doy1 = firstSunday + daysSinceFirstSunday
                doy1
            }
        val date = when (val tryResult = firstOfYear.with().dayOfYear(doy2).build().context("invalid date")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date?, Error>(tryResult.errValue()) }
        return Result.Ok<Date?, Error>(date)
    }

    public open fun toDateFromWeekMon(year: Year): Result<Date?, Error> {
        val week = this.weekMon ?: return Result.Ok<Date?, Error>(null)
        val weekday = this.weekday ?: return Result.Ok<Date?, Error>(null)
        val week1 = Short.from(week)
        val wday = weekday.toMondayZeroOffset().toShort()
        val firstOfYear = when (val tryResult = Date.newRanged(year, c(1L), c(1L)).context("invalid date")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date?, Error>(tryResult.errValue()) }
        val firstMonday = when (val tryResult = firstOfYear.nthWeekdayOfMonth(1, Weekday.Monday).map({ d -> d.dayOfYear() }).context("invalid date")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date?, Error>(tryResult.errValue()) }
        val doy2 =
            if (week1 == 0.toShort()) {
                val daysBeforeFirstMonday = 7.toShort() - wday
                val doy = when (val tryResult = (firstMonday.checkedSub(daysBeforeFirstMonday)?.let { Result.Ok<Date?, Error>(it) } ?: Result.Err<Date?, Error>(err("weekday `{weekday:?}` is not valid for Monday based week number `{week}` in year `{year}`")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date?, Error>(tryResult.errValue()) }
                if (doy == 0) {
                    return err(err("weekday `{weekday:?}` is not valid for Monday based week number `{week}` in year `{year}`"))
                }
                doy
            } else {
                val daysSinceFirstMonday = ((week1 - 1.toShort()) * 7.toShort() + wday).toShort()
                val doy1 = firstMonday + daysSinceFirstMonday
                doy1
            }
        val date = when (val tryResult = firstOfYear.with().dayOfYear(doy2).build().context("invalid date")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date?, Error>(tryResult.errValue()) }
        return Result.Ok<Date?, Error>(date)
    }

    /**
     * Extracts a civil time from this broken down time.
     *
     * # Errors
     *
     * This returns an error if there weren't enough components to construct
     * a civil time. Interestingly, this succeeds if there are no time units,
     * since this will assume an absent time is midnight. However, this can
     * still error when, for example, there are minutes but no hours.
     *
     * It's okay if there are more units than are needed to construct a civil
     * time. For example, if this broken down time contains a date, then it
     * won't prevent a conversion to a civil time.
     *
     * # Example
     *
     * This example shows how to parse a civil time from a broken down
     * time:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.strtime
     *
     * val time = when (val tryResult = when (val tryResult = jiff.fmt.strtime.parse("%H:%M:%S", "21:14:59")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toTime()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(time.toString() == "21:14:59")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: time defaults to midnight
     *
     * Since time defaults to midnight, one can parse an empty input string
     * with an empty format string and still extract a `Time`:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.strtime
     *
     * val time = when (val tryResult = when (val tryResult = jiff.fmt.strtime.parse("", "")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toTime()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(time.toString() == "00:00:00")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: invalid time
     *
     * Other than using illegal values (like `24` for hours), if lower units
     * are parsed without higher units, then this results in an error:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.strtime
     *
     * check(when (val tryResult = jiff.fmt.strtime.parse("%M:%S", "15:36")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toTime().isErr())
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: invalid date
     *
     * Since validation of a date is only done when a date is requested, it is
     * actually possible to parse an invalid date and extract the time without
     * an error occurring:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.strtime
     *
     * // 31 is a legal day value, but not for June.
     * // However, this is not validated unless you
     * // ask for a `Date` from the parsed `BrokenDownTime`.
     * // Everything except for `BrokenDownTime.time`
     * // creates a date, so asking for only a `time`
     * // will circumvent date validation!
     * val tm = when (val tryResult = jiff.fmt.strtime.parse("%Y-%m-%d %H:%M:%S", "2024-06-31 21:14:59")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val time = when (val tryResult = tm.toTime()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(time.toString() == "21:14:59")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun toTime(): Result<Time, Error> {
        val hour = this.hourRanged() ?: run {
            if (this.minute != null) {
                return err(err("parsing format did not include hour directive, but did include minute directive (cannot have smaller time units with bigger time units missing)"))
            }
            if (this.second != null) {
                return err(err("parsing format did not include hour directive, but did include second directive (cannot have smaller time units with bigger time units missing)"))
            }
            if (this.subsec != null) {
                return err(err("parsing format did not include hour directive, but did include fractional second directive (cannot have smaller time units with bigger time units missing)"))
            }
            return Result.Ok<Time, Error>(Time.midnight())
        }
        val minute = this.minute ?: run {
            if (this.second != null) {
                return err(err("parsing format did not include minute directive, but did include second directive (cannot have smaller time units with bigger time units missing)"))
            }
            if (this.subsec != null) {
                return err(err("parsing format did not include minute directive, but did include fractional second directive (cannot have smaller time units with bigger time units missing)"))
            }
            return Result.Ok<Time, Error>(Time.newRanged(hour, c(0L), c(0L), c(0L)))
        }
        val second = this.second ?: run {
            if (this.subsec != null) {
                return err(err("parsing format did not include second directive, but did include fractional second directive (cannot have smaller time units with bigger time units missing)"))
            }
            return Result.Ok<Time, Error>(Time.newRanged(hour, minute, c(0L), c(0L)))
        }
        val subsec = this.subsec ?: return Result.Ok<Time, Error>(Time.newRanged(hour, minute, second, c(0L)))
        return Result.Ok<Time, Error>(Time.newRanged(hour, minute, second, subsec))
    }

    /**
     * Returns the parsed year, if available.
     *
     * This is also set when a 2 digit year is parsed. (But that's limited to
     * the years 1969 to 2068, inclusive.)
     *
     * # Example
     *
     * This shows how to parse just a year:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%Y", "2024")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.year() == 2024.toShort())
     * return Result.Ok(Unit)
     * ```
     *
     * And 2-digit years are supported too:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%y", "24")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.year() == 2024.toShort())
     * val tm1 = when (val tryResult = BrokenDownTime.parse("%y", "00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm1.year() == 2000.toShort())
     * val tm2 = when (val tryResult = BrokenDownTime.parse("%y", "69")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm2.year() == 1969.toShort())
     * // 2-digit years have limited range. They must
     * // be in the range 0-99.
     * check(BrokenDownTime.parse("%y", "2024").isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun year(): Short? = this.year?.let({ x -> x.get() })

    /**
     * Returns the parsed month, if available.
     *
     * # Example
     *
     * This shows a few different ways of parsing just a month:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%m", "12")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.month() == 12.toByte())
     * val tm1 = when (val tryResult = BrokenDownTime.parse("%B", "December")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm1.month() == 12.toByte())
     * val tm2 = when (val tryResult = BrokenDownTime.parse("%b", "Dec")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm2.month() == 12.toByte())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun month(): Byte? = this.month?.let({ x -> x.get() })

    /**
     * Returns the parsed day, if available.
     *
     * # Example
     *
     * This shows how to parse the day of the month:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%d", "5")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.day() == 5.toByte())
     * val tm1 = when (val tryResult = BrokenDownTime.parse("%d", "05")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm1.day() == 5.toByte())
     * val tm2 = when (val tryResult = BrokenDownTime.parse("%03d", "005")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm2.day() == 5.toByte())
     * // Parsing a day only works for all possible legal
     * // values, even if, e.g., 31 isn't valid for all
     * // possible year/month combinations.
     * val tm3 = when (val tryResult = BrokenDownTime.parse("%d", "31")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm3.day() == 31.toByte())
     * // This is true even if you're parsing a full date:
     * val tm4 = when (val tryResult = BrokenDownTime.parse("%Y-%m-%d", "2024-04-31")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm4.day() == 31.toByte())
     * // An error only occurs when you try to extract a date:
     * check(tm4.toDate().isErr())
     * // But parsing a value that is always illegal will
     * // result in an error:
     * check(BrokenDownTime.parse("%d", "32").isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun day(): Byte? = this.day?.let({ x -> x.get() })

    /**
     * Returns the parsed day of the year (1-366), if available.
     *
     * # Example
     *
     * This shows how to parse the day of the year:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%j", "5")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.dayOfYear() == 5.toShort())
     * check(when (val tryResult = tm.toString("%j")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "005")
     * check(when (val tryResult = tm.toString("%-j")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "5")
     * // Parsing the day of the year works for all possible legal
     * // values, even if, e.g., 366 isn't valid for all possible
     * // year/month combinations.
     * val tm1 = when (val tryResult = BrokenDownTime.parse("%j", "366")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm1.dayOfYear() == 366.toShort())
     * // This is true even if you're parsing a year:
     * val tm2 = when (val tryResult = BrokenDownTime.parse("%Y/%j", "2023/366")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm2.dayOfYear() == 366.toShort())
     * // An error only occurs when you try to extract a date:
     * check(tm2.toDate().unwrapErr().toString() == "invalid date: day-of-year=366 is out of range for year=2023, must be in range 1..=365")
     * // But parsing a value that is always illegal will
     * // result in an error:
     * check(BrokenDownTime.parse("%j", "0").isErr())
     * check(BrokenDownTime.parse("%j", "367").isErr())
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: extract a [Date]
     *
     * This example shows how parsing a year and a day of the year enables
     * the extraction of a date:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%Y-%j", "2024-60")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = tm.toDate()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 2, 29))
     * return Result.Ok(Unit)
     * ```
     *
     * When all of `% m`, `% d` and `% j` are used, then `% m` and `% d` take
     * priority over `% j` when extracting a `Date` from a `BrokenDownTime`.
     * However, `% j` is still parsed and accessible:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%Y-%m-%d (day of year: %j)", "2024-02-29 (day of year: 1)")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = tm.toDate()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 2, 29))
     * check(tm.dayOfYear() == 1.toShort())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun dayOfYear(): Short? = this.dayOfYear?.let({ x -> x.get() })

    /**
     * Returns the parsed ISO 8601 week-based year, if available.
     *
     * This is also set when a 2 digit ISO 8601 week-based year is parsed.
     * (But that's limited to the years 1969 to 2068, inclusive.)
     *
     * # Example
     *
     * This shows how to parse just an ISO 8601 week-based year:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%G", "2024")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.isoWeekYear() == 2024.toShort())
     * return Result.Ok(Unit)
     * ```
     *
     * And 2-digit years are supported too:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%g", "24")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.isoWeekYear() == 2024.toShort())
     * val tm1 = when (val tryResult = BrokenDownTime.parse("%g", "00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm1.isoWeekYear() == 2000.toShort())
     * val tm2 = when (val tryResult = BrokenDownTime.parse("%g", "69")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm2.isoWeekYear() == 1969.toShort())
     * // 2-digit years have limited range. They must
     * // be in the range 0-99.
     * check(BrokenDownTime.parse("%g", "2024").isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun isoWeekYear(): Short? = this.isoWeekYear?.let({ x -> x.get() })

    /**
     * Returns the parsed ISO 8601 week-based number, if available.
     *
     * The week number is guaranteed to be in the range `1 .. 53`. Week `1` is
     * the first week of the year to contain 4 days.
     *
     * # Example
     *
     * This shows how to parse just an ISO 8601 week-based dates:
     *
     * ```kotlin
     * import civil.Weekday
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%G-W%V-%w", "2020-W01-1")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.isoWeekYear() == 2020.toShort())
     * check(tm.isoWeek() == 1.toByte())
     * check(tm.weekday() == Weekday.Monday)
     * check(when (val tryResult = tm.toDate()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2019, 12, 30))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun isoWeek(): Byte? = this.isoWeek?.let({ x -> x.get() })

    /**
     * Returns the Sunday based week number.
     *
     * The week number returned is always in the range `0 ..= 53`. Week `1`
     * begins on the first Sunday of the year. Any days in the year prior to
     * week `1` are in week `0`.
     *
     * # Example
     *
     * ```kotlin
     * import civil.Weekday
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%Y-%U-%w", "2025-01-0")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.year() == 2025.toShort())
     * check(tm.sundayBasedWeek() == 1.toByte())
     * check(tm.weekday() == Weekday.Sunday)
     * check(when (val tryResult = tm.toDate()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2025, 1, 5))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun sundayBasedWeek(): Byte? = this.weekSun?.let({ x -> x.get() })

    /**
     * Returns the Monday based week number.
     *
     * The week number returned is always in the range `0 ..= 53`. Week `1`
     * begins on the first Monday of the year. Any days in the year prior to
     * week `1` are in week `0`.
     *
     * # Example
     *
     * ```kotlin
     * import civil.Weekday
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%Y-%U-%w", "2025-01-1")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.year() == 2025.toShort())
     * check(tm.sundayBasedWeek() == 1.toByte())
     * check(tm.weekday() == Weekday.Monday)
     * check(when (val tryResult = tm.toDate()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2025, 1, 6))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun mondayBasedWeek(): Byte? = this.weekMon?.let({ x -> x.get() })

    /**
     * Returns the parsed hour, if available.
     *
     * The hour returned incorporates [BrokenDownTime.meridiem] if it's
     * set. That is, if the actual parsed hour value is `1` but the meridiem
     * is `PM`, then the hour returned by this method will be `13`.
     *
     * # Example
     *
     * This shows a how to parse an hour:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%H", "13")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.hour() == 13.toByte())
     * // When parsing a 12-hour clock without a
     * // meridiem, the hour value is as parsed.
     * val tm1 = when (val tryResult = BrokenDownTime.parse("%I", "1")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm1.hour() == 1.toByte())
     * // If a meridiem is parsed, then it is used
     * // to calculate the correct hour value.
     * val tm2 = when (val tryResult = BrokenDownTime.parse("%I%P", "1pm")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm2.hour() == 13.toByte())
     * // This works even if the hour and meridiem are
     * // inconsistent with each other:
     * val tm3 = when (val tryResult = BrokenDownTime.parse("%H%P", "13am")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm3.hour() == 1.toByte())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun hour(): Byte? = this.hourRanged()?.let({ x -> x.get() })

    public open fun hourRanged(): Hour? {
        val hour = (this.hour ?: return null)
        return when (this.meridiem()) {
            null -> hour
            Meridiem.AM -> hour % c(12L)
            Meridiem.PM -> (hour % c(12L)) + c(12L)
        }
    }

    /**
     * Returns the parsed minute, if available.
     *
     * # Example
     *
     * This shows how to parse the minute:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%M", "5")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.minute() == 5.toByte())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun minute(): Byte? = this.minute?.let({ x -> x.get() })

    /**
     * Returns the parsed second, if available.
     *
     * # Example
     *
     * This shows how to parse the second:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%S", "5")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.second() == 5.toByte())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun second(): Byte? = this.second?.let({ x -> x.get() })

    /**
     * Returns the parsed subsecond nanosecond, if available.
     *
     * # Example
     *
     * This shows how to parse fractional seconds:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%f", "123456")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.subsecNanosecond() == 123456000)
     * return Result.Ok(Unit)
     * ```
     *
     * Note that when using `%.f`, the fractional component is optional!
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%S%.f", "1")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.second() == 1.toByte())
     * check(tm.subsecNanosecond() == null)
     * val tm1 = when (val tryResult = BrokenDownTime.parse("%S%.f", "1.789")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm1.second() == 1.toByte())
     * check(tm1.subsecNanosecond() == 789000000)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun subsecNanosecond(): Int? = this.subsec?.let({ x -> x.get() })

    /**
     * Returns the parsed offset, if available.
     *
     * # Example
     *
     * This shows how to parse the offset:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import tz.Offset
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%z", "-0430")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.offset() == Offset.fromSeconds(-4 * 60 * 60 - 30 * 60).unwrap())
     * val tm1 = when (val tryResult = BrokenDownTime.parse("%z", "-043059")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm1.offset() == Offset.fromSeconds(-4 * 60 * 60 - 30 * 60 - 59).unwrap())
     * // Or, if you want colons:
     * val tm2 = when (val tryResult = BrokenDownTime.parse("%:z", "-04:30")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm2.offset() == Offset.fromSeconds(-4 * 60 * 60 - 30 * 60).unwrap())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun offset(): Offset? = this.offset

    /**
     * Returns the time zone IANA identifier, if available.
     *
     * Note that when `alloc` is disabled, this always returns `None`. (And
     * there is no way to set it.)
     *
     * # Example
     *
     * This shows how to parse an IANA time zone identifier:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.tz.offset
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%Q", "US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.ianaTimeZone() == "US/Eastern")
     * check(tm.offset() == null)
     * // Note that %Q (and %:Q) also support parsing an offset
     * // as a fallback. If that occurs, an IANA time zone
     * // identifier is not available.
     * val tm1 = when (val tryResult = BrokenDownTime.parse("%Q", "-0400")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm1.ianaTimeZone() == null)
     * check(tm1.offset() == offset(-4))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun ianaTimeZone(): String? = null

    /**
     * Returns the parsed weekday, if available.
     *
     * # Example
     *
     * This shows a few different ways of parsing just a weekday:
     *
     * ```kotlin
     * import civil.Weekday
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%A", "Saturday")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.weekday() == Weekday.Saturday)
     * val tm1 = when (val tryResult = BrokenDownTime.parse("%a", "Sat")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm1.weekday() == Weekday.Saturday)
     * // A weekday is only available if it is explicitly parsed!
     * val tm2 = when (val tryResult = BrokenDownTime.parse("%F", "2024-07-27")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm2.weekday() == null)
     * // If you need a weekday derived from a parsed date, then:
     * check(when (val tryResult = tm2.toDate()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.weekday() == Weekday.Saturday)
     * return Result.Ok(Unit)
     * ```
     *
     * Note that this will return the parsed weekday even if
     * it's inconsistent with a parsed date:
     *
     * ```kotlin
     * import civil.Weekday
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * var tm = when (val tryResult = BrokenDownTime.parse("%a, %F", "Wed, 2024-07-27")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // 2024-07-27 is a Saturday, but Wednesday was parsed:
     * check(tm.weekday() == Weekday.Wednesday)
     * // An error only occurs when extracting a date:
     * check(tm.toDate().isErr())
     * // To skip the weekday, error checking, zero it out first:
     * tm.setWeekday(null)
     * check(when (val tryResult = tm.toDate()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 7, 27))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun weekday(): Weekday? = this.weekday

    /**
     * Returns the parsed meridiem, if available.
     *
     * Note that unlike other fields, there is no
     * `BrokenDownTime.setMeridiem`. Instead, when formatting, the meridiem
     * label (if it's used in the formatting string) is determined purely as a
     * function of the hour in a 24 hour clock.
     *
     * # Example
     *
     * This shows a how to parse the meridiem:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * val tm = when (val tryResult = BrokenDownTime.parse("%p", "AM")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm.meridiem() == Meridiem.AM)
     * val tm1 = when (val tryResult = BrokenDownTime.parse("%P", "pm")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(tm1.meridiem() == Meridiem.PM)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun meridiem(): Meridiem? = this.meridiem

    /**
     * Set the year on this broken down time.
     *
     * # Errors
     *
     * This returns an error if the given year is out of range.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * var tm = BrokenDownTime.default()
     * // out of range
     * check(tm.setYear(10000).isErr())
     * when (val tryResult = tm.setYear(2024)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = tm.toString("%Y")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "2024")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun setYear(year: Short?): Result<Unit, Error> {
        this.year = when (year) {
            null -> null
            else -> {
                val year1 = year
                when (val tryResult = Year.tryNew("year", year1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Set the month on this broken down time.
     *
     * # Errors
     *
     * This returns an error if the given month is out of range.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * var tm = BrokenDownTime.default()
     * // out of range
     * check(tm.setMonth(0).isErr())
     * when (val tryResult = tm.setMonth(12)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = tm.toString("%B")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "December")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun setMonth(month: Byte?): Result<Unit, Error> {
        this.month = when (month) {
            null -> null
            else -> {
                val month1 = month
                when (val tryResult = Month.tryNew("month", month1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Set the day on this broken down time.
     *
     * # Errors
     *
     * This returns an error if the given day is out of range.
     *
     * Note that setting a day to a value that is legal in any context is
     * always valid, even if it isn't valid for the year and month
     * components already set.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * var tm = BrokenDownTime.default()
     * // out of range
     * check(tm.setDay(32).isErr())
     * when (val tryResult = tm.setDay(31)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = tm.toString("%d")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "31")
     * // Works even if the resulting date is invalid.
     * var tm1 = BrokenDownTime.default()
     * when (val tryResult = tm1.setYear(2024)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * when (val tryResult = tm1.setMonth(4)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * when (val tryResult = tm1.setDay(31)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // April has 30 days, not 31
     * check(when (val tryResult = tm1.toString("%F")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "2024-04-31")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun setDay(day: Byte?): Result<Unit, Error> {
        this.day = when (day) {
            null -> null
            else -> {
                val day1 = day
                when (val tryResult = Day.tryNew("day", day1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Set the day of year on this broken down time.
     *
     * # Errors
     *
     * This returns an error if the given day is out of range.
     *
     * Note that setting a day to a value that is legal in any context
     * is always valid, even if it isn't valid for the year, month and
     * day-of-month components already set.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * var tm = BrokenDownTime.default()
     * // out of range
     * check(tm.setDayOfYear(367).isErr())
     * when (val tryResult = tm.setDayOfYear(31)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = tm.toString("%j")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "031")
     * // Works even if the resulting date is invalid.
     * var tm1 = BrokenDownTime.default()
     * when (val tryResult = tm1.setYear(2023)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * when (val tryResult = tm1.setDayOfYear(366)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // 2023 wasn't a leap year
     * check(when (val tryResult = tm1.toString("%Y/%j")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "2023/366")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun setDayOfYear(day: Short?): Result<Unit, Error> {
        this.dayOfYear = when (day) {
            null -> null
            else -> {
                val day1 = day
                when (val tryResult = DayOfYear.tryNew("day-of-year", day1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Set the ISO 8601 week-based year on this broken down time.
     *
     * # Errors
     *
     * This returns an error if the given year is out of range.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * var tm = BrokenDownTime.default()
     * // out of range
     * check(tm.setIsoWeekYear(10000).isErr())
     * when (val tryResult = tm.setIsoWeekYear(2024)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = tm.toString("%G")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "2024")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun setIsoWeekYear(year: Short?): Result<Unit, Error> {
        this.isoWeekYear = when (year) {
            null -> null
            else -> {
                val year1 = year
                when (val tryResult = ISOYear.tryNew("year", year1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Set the ISO 8601 week-based number on this broken down time.
     *
     * The week number must be in the range `1 .. 53`. Week `1` is
     * the first week of the year to contain 4 days.
     *
     * # Errors
     *
     * This returns an error if the given week number is out of range.
     *
     * # Example
     *
     * ```kotlin
     * import civil.Weekday
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * var tm = BrokenDownTime.default()
     * // out of range
     * check(tm.setIsoWeek(0).isErr())
     * // out of range
     * check(tm.setIsoWeek(54).isErr())
     * when (val tryResult = tm.setIsoWeekYear(2020)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * when (val tryResult = tm.setIsoWeek(1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * tm.setWeekday(Weekday.Monday)
     * check(when (val tryResult = tm.toString("%G-W%V-%w")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "2020-W01-1")
     * check(when (val tryResult = tm.toString("%F")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "2019-12-30")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun setIsoWeek(weekNumber: Byte?): Result<Unit, Error> {
        this.isoWeek = when (weekNumber) {
            null -> null
            else -> {
                val wk = weekNumber
                when (val tryResult = ISOWeek.tryNew("week-number", wk)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Set the Sunday based week number.
     *
     * The week number returned is always in the range `0 ..= 53`. Week `1`
     * begins on the first Sunday of the year. Any days in the year prior to
     * week `1` are in week `0`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * var tm = BrokenDownTime.default()
     * // out of range
     * check(tm.setSundayBasedWeek(56).isErr())
     * when (val tryResult = tm.setSundayBasedWeek(9)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = tm.toString("%U")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "09")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun setSundayBasedWeek(weekNumber: Byte?): Result<Unit, Error> {
        this.weekSun = when (weekNumber) {
            null -> null
            else -> {
                val wk = weekNumber
                when (val tryResult = WeekNum.tryNew("week-number", wk)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Set the Monday based week number.
     *
     * The week number returned is always in the range `0 ..= 53`. Week `1`
     * begins on the first Monday of the year. Any days in the year prior to
     * week `1` are in week `0`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * var tm = BrokenDownTime.default()
     * // out of range
     * check(tm.setMondayBasedWeek(56).isErr())
     * when (val tryResult = tm.setMondayBasedWeek(9)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = tm.toString("%W")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "09")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun setMondayBasedWeek(weekNumber: Byte?): Result<Unit, Error> {
        this.weekMon = when (weekNumber) {
            null -> null
            else -> {
                val wk = weekNumber
                when (val tryResult = WeekNum.tryNew("week-number", wk)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Set the hour on this broken down time.
     *
     * # Errors
     *
     * This returns an error if the given hour is out of range.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * var tm = BrokenDownTime.default()
     * // out of range
     * check(tm.setHour(24).isErr())
     * when (val tryResult = tm.setHour(0)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = tm.toString("%H")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "00")
     * check(when (val tryResult = tm.toString("%-H")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "0")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun setHour(hour: Byte?): Result<Unit, Error> {
        this.hour = when (hour) {
            null -> null
            else -> {
                val hour1 = hour
                when (val tryResult = Hour.tryNew("hour", hour1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Set the minute on this broken down time.
     *
     * # Errors
     *
     * This returns an error if the given minute is out of range.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * var tm = BrokenDownTime.default()
     * // out of range
     * check(tm.setMinute(60).isErr())
     * when (val tryResult = tm.setMinute(59)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = tm.toString("%M")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "59")
     * check(when (val tryResult = tm.toString("%03M")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "059")
     * check(when (val tryResult = tm.toString("%_3M")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == " 59")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun setMinute(minute: Byte?): Result<Unit, Error> {
        this.minute = when (minute) {
            null -> null
            else -> {
                val minute1 = minute
                when (val tryResult = Minute.tryNew("minute", minute1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Set the second on this broken down time.
     *
     * # Errors
     *
     * This returns an error if the given second is out of range.
     *
     * Jiff does not support leap seconds, so the range of valid seconds is
     * `0` to `59`, inclusive. Note though that when parsing, a parsed value
     * of `60` is automatically constrained to `59`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * var tm = BrokenDownTime.default()
     * // out of range
     * check(tm.setSecond(60).isErr())
     * when (val tryResult = tm.setSecond(59)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = tm.toString("%S")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "59")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun setSecond(second: Byte?): Result<Unit, Error> {
        this.second = when (second) {
            null -> null
            else -> {
                val second1 = second
                when (val tryResult = Second.tryNew("second", second1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Set the subsecond nanosecond on this broken down time.
     *
     * # Errors
     *
     * This returns an error if the given number of nanoseconds is out of
     * range. It must be non-negative and less than 1 whole second.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * var tm = BrokenDownTime.default()
     * // out of range
     * check(tm.setSubsecNanosecond(1000000000).isErr())
     * when (val tryResult = tm.setSubsecNanosecond(123000000)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = tm.toString("%f")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "123")
     * check(when (val tryResult = tm.toString("%.6f")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == ".123000")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun setSubsecNanosecond(subsecNanosecond: Int?): Result<Unit, Error> {
        this.subsec = when (subsecNanosecond) {
            null -> null
            else -> {
                val subsecNanosecond1 = subsecNanosecond
                when (val tryResult = SubsecNanosecond.tryNew("subsecond-nanosecond", subsecNanosecond1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Set the time zone offset on this broken down time.
     *
     * This can be useful for setting the offset after parsing if the offset
     * is known from the context or from some out-of-band information.
     *
     * Note that one can set any legal offset value, regardless of whether
     * it's consistent with the IANA time zone identifier on this broken down
     * time (if it's set). Similarly, setting the offset does not actually
     * change any other value in this broken down time.
     *
     * # Example: setting the offset after parsing
     *
     * One use case for this routine is when parsing a datetime _without_
     * an offset, but where one wants to set an offset based on the context.
     * For example, while it's usually not correct to assume a datetime is
     * in UTC, if you know it is, then you can parse it into a [Timestamp]
     * like so:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import tz.Offset
     *
     * var tm = when (val tryResult = BrokenDownTime.parse("%Y-%m-%d at %H:%M:%S", "1970-01-01 at 01:00:00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * tm.setOffset(Offset.UTC)
     * // Normally this would fail since the parse
     * // itself doesn't include an offset. It only
     * // works here because we explicitly set the
     * // offset after parsing.
     * check(when (val tryResult = tm.toTimestamp()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "1970-01-01T01:00:00Z")
     * return Result.Ok(Unit)
     * ```
     *
     * # Example: setting the offset is not "smart"
     *
     * This example shows how setting the offset on an existing broken down
     * time does not impact any other field, even if the result printed is
     * non-sensical:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz.offset
     *
     * val zdt = when (val tryResult = date(2024, 8, 28).at(14, 56, 0, 0).inTz("US/Eastern")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * var tm = BrokenDownTime.from(zdt)
     * tm.setOffset(offset(12))
     * check(when (val tryResult = tm.toString("%Y-%m-%d at %H:%M:%S in %Q %:z")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "2024-08-28 at 14:56:00 in US/Eastern +12:00")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun setOffset(offset: Offset?) {
        this.offset = offset
    }

    /**
     * Set the weekday on this broken down time.
     *
     * # Example
     *
     * ```kotlin
     * import civil.Weekday
     * import io.github.kotlinmania.rustlang.core.result.Result
     *
     * var tm = BrokenDownTime.default()
     * tm.setWeekday(Weekday.Saturday)
     * check(when (val tryResult = tm.toString("%A")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "Saturday")
     * check(when (val tryResult = tm.toString("%a")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "Sat")
     * check(when (val tryResult = tm.toString("%^a")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "SAT")
     * return Result.Ok(Unit)
     * ```
     *
     * Note that one use case for this routine is to enable parsing of
     * weekdays in datetime, but skip checking that the weekday is valid for
     * the parsed date.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     *
     * var tm = when (val tryResult = BrokenDownTime.parse("%a, %F", "Wed, 2024-07-27")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // 2024-07-27 was a Saturday, so asking for a date fails:
     * check(tm.toDate().isErr())
     * // But we can remove the weekday from our broken down time:
     * tm.setWeekday(null)
     * check(when (val tryResult = tm.toDate()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == date(2024, 7, 27))
     * return Result.Ok(Unit)
     * ```
     *
     * The advantage of this approach is that it still ensures the parsed
     * weekday is a valid weekday (for example, `Wat` will cause parsing to
     * fail), but doesn't require it to be consistent with the date. This
     * is useful for interacting with systems that don't do strict error
     * checking.
     */
    public open fun setWeekday(weekday: Weekday?) {
        this.weekday = weekday
    }

    public companion object {
        public fun default(): BrokenDownTime = BrokenDownTime(null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null)

        /**
         * Parse the given `input` according to the given `format` string.
         *
         * See the [module documentation](self) for details on what's supported.
         *
         * This routine is the same as the module level free function
         * [`strtime.parse`](parse()).
         *
         * # Errors
         *
         * This returns an error when parsing failed. This might happen because
         * the format string itself was invalid, or because the input didn't match
         * the format string.
         *
         * # Example
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.civil.date
         *
         * val tm = when (val tryResult = BrokenDownTime.parse("%m/%d/%y", "7/14/24")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * val date = when (val tryResult = tm.toDate()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(date == date(2024, 7, 14))
         * return Result.Ok(Unit)
         * ```
         */
        public fun parse(format: AsRef<List<UByte>>, input: AsRef<List<UByte>>): Result<BrokenDownTime, Error> = BrokenDownTime.parseMono(format.asRef(), input.asRef())

        public fun parseMono(fmt: List<UByte>, inp: List<UByte>): Result<BrokenDownTime, Error> {
            val pieces = BrokenDownTime.default()
            val p = Parser(fmt = fmt, inp = inp, tm = pieces)
            when (val tryResult = p.parse().context("strptime parsing failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<BrokenDownTime, Error>(tryResult.errValue()) }
            if (!p.inp.isEmpty()) {
                return err(err("strptime expects to consume the entire input, but {remaining:?} remains unparsed", remaining = Bytes(p.inp)))
            }
            return Result.Ok<BrokenDownTime, Error>(pieces)
        }

        /**
         * Parse a prefix of the given `input` according to the given `format`
         * string. The offset returned corresponds to the number of bytes parsed.
         * That is, the length of the prefix (which may be the length of the
         * entire input if there are no unparsed bytes remaining).
         *
         * See the [module documentation](self) for details on what's supported.
         *
         * This is like [BrokenDownTime.parse], but it won't return an error
         * if there is input remaining after parsing the format directives.
         *
         * # Errors
         *
         * This returns an error when parsing failed. This might happen because
         * the format string itself was invalid, or because the input didn't match
         * the format string.
         *
         * # Example
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.civil.date
         *
         * // %y only parses two-digit years, so the 99 following
         * // 24 is unparsed!
         * val input = "7/14/2499"
         * val (tm, offset) = when (val tryResult = BrokenDownTime.parsePrefix("%m/%d/%y", input)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * val date = when (val tryResult = tm.toDate()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(date == date(2024, 7, 14))
         * check(offset == 7)
         * check(input.substring(offset) == "99")
         * return Result.Ok(Unit)
         * ```
         *
         * If the entire input is parsed, then the offset is the length of the
         * input:
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.civil.date
         *
         * val (tm, offset) = when (val tryResult = BrokenDownTime.parsePrefix("%m/%d/%y", "7/14/24")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * val date = when (val tryResult = tm.toDate()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(date == date(2024, 7, 14))
         * check(offset == 7)
         * return Result.Ok(Unit)
         * ```
         *
         * # Example: how to parse a only parse of a timestamp
         *
         * If you only need, for example, the date from a timestamp, then you
         * can parse it as a prefix:
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.civil.date
         *
         * val input = "2024-01-20T17:55Z"
         * val (tm, offset) = when (val tryResult = BrokenDownTime.parsePrefix("%Y-%m-%d", input)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * val date = when (val tryResult = tm.toDate()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(date == date(2024, 1, 20))
         * check(offset == 10)
         * check(input.substring(offset) == "T17:55Z")
         * return Result.Ok(Unit)
         * ```
         *
         * Note though that Jiff's default parsing functions are already quite
         * flexible, and one can just parse a civil date directly from a timestamp
         * automatically:
         *
         * ```kotlin
         * import civil.Date
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.civil
         * import jiff.civil.date
         *
         * val input = "2024-01-20T17:55-05"
         * val date: jiff.civil.Date = when (val tryResult = input.parse(jiff.civil.Date.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(date == date(2024, 1, 20))
         * return Result.Ok(Unit)
         * ```
         *
         * Although in this case, you don't get the length of the prefix parsed.
         */
        public fun parsePrefix(format: AsRef<List<UByte>>, input: AsRef<List<UByte>>): Result<Pair<BrokenDownTime, Int>, Error> = BrokenDownTime.parsePrefixMono(format.asRef(), input.asRef())

        public fun parsePrefixMono(fmt: List<UByte>, inp: List<UByte>): Result<Pair<BrokenDownTime, Int>, Error> {
            val mkoffset = offseter(inp)
            val pieces = BrokenDownTime.default()
            val p = Parser(fmt = fmt, inp = inp, tm = pieces)
            when (val tryResult = p.parse().context("strptime parsing failed")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Pair<BrokenDownTime, Int>, Error>(tryResult.errValue()) }
            val remainder = mkoffset(p.inp)
            return Result.Ok<Pair<BrokenDownTime, Int>, Error>(Pair(pieces, remainder))
        }

        public fun from(zdt: Zoned): BrokenDownTime {
            val offsetInfo = zdt.timeZone().toOffsetInfo(zdt.timestamp())
            return BrokenDownTime.from(zdt.datetime()).let { structBase0 -> BrokenDownTime(year = structBase0.year, month = structBase0.month, day = structBase0.day, dayOfYear = structBase0.dayOfYear, isoWeekYear = structBase0.isoWeekYear, isoWeek = structBase0.isoWeek, weekSun = structBase0.weekSun, weekMon = structBase0.weekMon, hour = structBase0.hour, minute = structBase0.minute, second = structBase0.second, subsec = structBase0.subsec, offset = zdt.offset(), weekday = structBase0.weekday, meridiem = structBase0.meridiem, tzabbrev = ArrayStr.new(offsetInfo.abbreviation())) }
        }

        public fun from(ts: Timestamp): BrokenDownTime {
            val dt = Offset.UTC.toDatetime(ts)
            return BrokenDownTime.from(dt).let { structBase1 -> BrokenDownTime(year = structBase1.year, month = structBase1.month, day = structBase1.day, dayOfYear = structBase1.dayOfYear, isoWeekYear = structBase1.isoWeekYear, isoWeek = structBase1.isoWeek, weekSun = structBase1.weekSun, weekMon = structBase1.weekMon, hour = structBase1.hour, minute = structBase1.minute, second = structBase1.second, subsec = structBase1.subsec, offset = Offset.UTC, weekday = structBase1.weekday, meridiem = structBase1.meridiem, tzabbrev = structBase1.tzabbrev) }
        }

        public fun from(dt: DateTime): BrokenDownTime {
            val (d, t) = Pair(dt.date(), dt.time())
            return BrokenDownTime.default().let { structBase2 -> BrokenDownTime(year = d.yearRanged(), month = d.monthRanged(), day = d.dayRanged(), dayOfYear = structBase2.dayOfYear, isoWeekYear = structBase2.isoWeekYear, isoWeek = structBase2.isoWeek, weekSun = structBase2.weekSun, weekMon = structBase2.weekMon, hour = t.hourRanged(), minute = t.minuteRanged(), second = t.secondRanged(), subsec = t.subsecNanosecondRanged(), offset = structBase2.offset, weekday = structBase2.weekday, meridiem = Meridiem.from(t), tzabbrev = structBase2.tzabbrev) }
        }

        public fun from(d: Date): BrokenDownTime = BrokenDownTime.default().let { structBase3 -> BrokenDownTime(year = d.yearRanged(), month = d.monthRanged(), day = d.dayRanged(), dayOfYear = structBase3.dayOfYear, isoWeekYear = structBase3.isoWeekYear, isoWeek = structBase3.isoWeek, weekSun = structBase3.weekSun, weekMon = structBase3.weekMon, hour = structBase3.hour, minute = structBase3.minute, second = structBase3.second, subsec = structBase3.subsec, offset = structBase3.offset, weekday = structBase3.weekday, meridiem = structBase3.meridiem, tzabbrev = structBase3.tzabbrev) }

        public fun from(wd: ISOWeekDate): BrokenDownTime = BrokenDownTime.default().let { structBase4 -> BrokenDownTime(year = structBase4.year, month = structBase4.month, day = structBase4.day, dayOfYear = structBase4.dayOfYear, isoWeekYear = wd.yearRanged(), isoWeek = wd.weekRanged(), weekSun = structBase4.weekSun, weekMon = structBase4.weekMon, hour = structBase4.hour, minute = structBase4.minute, second = structBase4.second, subsec = structBase4.subsec, offset = structBase4.offset, weekday = wd.weekday(), meridiem = structBase4.meridiem, tzabbrev = structBase4.tzabbrev) }

        public fun from(t: Time): BrokenDownTime = BrokenDownTime.default().let { structBase5 -> BrokenDownTime(year = structBase5.year, month = structBase5.month, day = structBase5.day, dayOfYear = structBase5.dayOfYear, isoWeekYear = structBase5.isoWeekYear, isoWeek = structBase5.isoWeek, weekSun = structBase5.weekSun, weekMon = structBase5.weekMon, hour = t.hourRanged(), minute = t.minuteRanged(), second = t.secondRanged(), subsec = t.subsecNanosecondRanged(), offset = structBase5.offset, weekday = structBase5.weekday, meridiem = Meridiem.from(t), tzabbrev = structBase5.tzabbrev) }
    }
}

/**
 * A "lazy" implementation of `std.fmt.Display` for `strftime`.
 *
 * Values of this type are created by the `strftime` methods on the various
 * datetime types in this crate. For example, [Zoned.strftime].
 *
 * A `Display` captures the information needed from the datetime and waits to
 * do the actual formatting when this type's `std.fmt.Display` trait
 * implementation is actually used.
 *
 * # Errors and panics
 *
 * This trait implementation returns an error when the underlying formatting
 * can fail. Formatting can fail either because of an invalid format string,
 * or if formatting requires a field in `BrokenDownTime` to be set that isn't.
 * For example, trying to format a [DateTime] with the `% z` specifier will
 * fail because a `DateTime` has no time zone or offset information associated
 * with it.
 *
 * Note though that the `std.fmt.Display` API doesn't support surfacing
 * arbitrary errors. All errors collapse into the unit `std.fmt.Error`
 * struct. To see the actual error, use [BrokenDownTime.format],
 * [BrokenDownTime.toString] or [`strtime.format`](format()).
 * Unfortunately, the `std.fmt.Display` trait is used in many places where
 * there is no way to report errors other than panicking.
 *
 * Therefore, only use this type if you know your formatting string is valid
 * and that the datetime type being formatted has all of the information
 * required by the format string. For most conversion specifiers, this falls
 * in the category of things where "if it works, it works for all inputs."
 * Unfortunately, there are some exceptions to this. For example, the `% y`
 * modifier will only format a year if it falls in the range `1969 - 2068` and
 * will otherwise return an error.
 *
 * # Example
 *
 * This example shows how to format a zoned datetime using
 * [Zoned.strftime]:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 *
 * val zdt = when (val tryResult = date(2024, 7, 15).at(16, 24, 59, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val string = zdt.strftime("%a, %-d %b %Y %T %z").toString()
 * check(string == "Mon, 15 Jul 2024 16:24:59 -0400")
 * return Result.Ok(Unit)
 * ```
 *
 * Or use it directly when writing to something:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 *
 * val zdt = when (val tryResult = date(2024, 7, 15).at(16, 24, 59, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val string = RustAllocString.from("the date is: " + (zdt.strftime("%-m/%-d/%-Y")))
 * check(string == "the date is: 7/15/2024")
 * return Result.Ok(Unit)
 * ```
 */
public open class Display(
    internal var fmt: List<UByte>,
    public var tm: BrokenDownTime,
) {
    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = this.tm.format(this.fmt, StdFmtWrite(f)).mapErr({ io.github.kotlinmania.rustlang.core.fmt.Error() })

    public open fun fmtDebug(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = run { DebugStruct(f, "Display").field("fmt", Bytes(this.fmt)).field("tm", this.tm).finish(); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }

    public companion object
}

/**
 * These are "extensions" to the standard `strftime` conversion specifiers.
 *
 * Basically, these provide control over padding (zeros, spaces or none),
 * how much to pad and the case of string enumerations.
 */
public open class Extension(
    public var flag: Flag?,
    public var width: UByte?,
) {
    public open fun clone(): Extension = Extension(flag, width)

    public companion object {
        /**
         * Parses an optional directive flag from the beginning of `fmt`. This
         * assumes `fmt` is not empty and guarantees that the return unconsumed
         * slice is also non-empty.
         */
        public fun parseFlag(fmt: List<UByte>): Result<Pair<Flag?, List<UByte>>, Error> {
            val byte = fmt[0]
            val flag =
                when (byte) {
                    95u.toUByte() -> Flag.PadSpace
                    48u.toUByte() -> Flag.PadZero
                    45u.toUByte() -> Flag.NoPad
                    94u.toUByte() -> Flag.Uppercase
                    35u.toUByte() -> Flag.Swapcase
                    else -> { return Result.Ok<Pair<Flag?, List<UByte>>, Error>(Pair(null, fmt)) }
                }
            val fmt1 = ((fmt).subList(1, (fmt).size))
            if (fmt1.isEmpty()) {
                return err(err("expected to find specifier directive after flag {byte:?}, but found end of format string", byte = io.github.kotlinmania.jiff.shared.util.escape.Byte(byte)))
            }
            return Result.Ok<Pair<Flag?, List<UByte>>, Error>(Pair(flag, fmt1))
        }

        /**
         * Parses an optional width that comes after a (possibly absent) flag and
         * before the specifier directive itself. And if a width is parsed, the
         * slice returned does not contain it. (If that slice is empty, then an
         * error is returned.)
         *
         * Note that this is also used to parse precision settings for `% f`
         * and `%.f`. In the former case, the width is just re-interpreted as
         * a precision setting. In the latter case, something like `% 5.9f` is
         * technically valid, but the `5` is ignored.
         */
        public fun parseWidth(fmt: List<UByte>): Result<Pair<UByte?, List<UByte>>, Error> {
            var digits = 0
            while (digits < fmt.size && fmt[digits].isAsciiDigit()) {
                digits += 1
            }
            if (digits == 0) {
                return Result.Ok<Pair<UByte?, List<UByte>>, Error>(Pair(null, fmt))
            }
            val (digits1, fmt1) = split(fmt, digits)!!
            val width = when (val tryResult = i64(digits1).context("failed to parse conversion specifier width")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Pair<UByte?, List<UByte>>, Error>(tryResult.errValue()) }
            val width1 =
                when (val tryResult = UByte.tryFrom(width).mapErr({
                    err("{width} is too big, max is {max}", max = UByte.MAX_VALUE)
                })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Pair<UByte?, List<UByte>>, Error>(tryResult.errValue()) }
            if (fmt1.isEmpty()) {
                return err(err("expected to find specifier directive after width {width}, but found end of format string"))
            }
            return Result.Ok<Pair<UByte?, List<UByte>>, Error>(Pair(width1, fmt1))
        }
    }
}
