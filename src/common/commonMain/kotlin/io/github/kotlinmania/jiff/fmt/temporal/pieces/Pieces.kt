// port-lint: source fmt/temporal/pieces.rs
package io.github.kotlinmania.jiff.fmt.temporal.pieces

import io.github.kotlinmania.jiff.civil.date.Date
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.civil.time.Time
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.fmt.StdFmtWrite
import io.github.kotlinmania.jiff.fmt.temporal.DEFAULT_DATETIME_PARSER
import io.github.kotlinmania.jiff.fmt.temporal.DateTimePrinter
import io.github.kotlinmania.jiff.shared.posix.toDatetime
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.db.TimeZoneDatabase
import io.github.kotlinmania.jiff.tz.db.db
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.borrow.StringCow
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.fmt.precision
import io.github.kotlinmania.rustlang.core.result.Result

/**
 * A low level representation of a parsed Temporal ISO 8601 datetime string.
 *
 * Most users should not need to use or care about this type. Its purpose is
 * to represent the individual components of a datetime string for more
 * flexible parsing when use cases call for it.
 *
 * One can parse into `Pieces` via [Pieces.parse]. Its date, time
 * (optional), offset (optional) and time zone annotation (optional) can be
 * queried independently. Each component corresponds to the following in a
 * datetime string:
 *
 * ```text
 * {date}T{time}{offset}[{time-zone-annotation}]
 * ```
 *
 * For example:
 *
 * ```text
 * 2025-01-03T19:54-05[America/NewYork]
 * ```
 *
 * A date is the only required component.
 *
 * A `Pieces` can also be constructed from structured values via its `From`
 * trait implementations. The `From` trait has the following implementations
 * available:
 *
 * * `From<Date>` creates a `Pieces` with just a civil [Date]. All other
 * components are left empty.
 * * `From<DateTime>` creates a `Pieces` with a civil [Date] and [Time].
 * The offset and time zone annotation are left empty.
 * * `From<Timestamp>` creates a `Pieces` from a [Timestamp] using
 * a Zulu offset. This signifies that the precise instant is known, but the
 * local time's offset from UTC is unknown. The [Date] and [Time] are
 * determined via `Offset.UTC.toDatetime(timestamp)`. The time zone
 * annotation is left empty.
 * * `From<(Timestamp, Offset)>` creates a `Pieces` from a [Timestamp] and
 * an [Offset]. The [Date] and [Time] are determined via
 * `offset.toDatetime(timestamp)`. The time zone annotation is left empty.
 * * `From<Zoned>` creates a `Pieces` from a [Zoned]. This populates all
 * fields of a `Pieces`.
 *
 * A `Pieces` can be converted to a Temporal ISO 8601 string via its `Display`
 * trait implementation.
 *
 * # Example: distinguishing between `Z`, `+ 00: 00` and `- 00: 00`
 *
 * With `Pieces`, it's possible to parse a datetime string and inspect the
 * "type" of its offset when it is zero. This makes use of the
 * [PiecesOffset] and [PiecesNumericOffset] auxiliary types.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.fmt.temporal.Pieces
 * import jiff.fmt.temporal.PiecesNumericOffset
 * import jiff.fmt.temporal.PiecesOffset
 * import jiff.tz.Offset
 *
 * val pieces = when (val tryResult = Pieces.parse("1970-01-01T00:00:00Z")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val off = pieces.offset().unwrap()
 * // Parsed as Zulu.
 * check(off == PiecesOffset.Zulu)
 * // Gets converted from Zulu to UTC, i.e., just zero.
 * check(off.toNumericOffset() == Offset.UTC)
 * val pieces1 = when (val tryResult = Pieces.parse("1970-01-01T00:00:00-00:00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val off1 = pieces1.offset().unwrap()
 * // Parsed as a negative zero.
 * check(off1 == PiecesOffset.from(PiecesNumericOffset.from(Offset.UTC).withNegativeZero()))
 * // Gets converted from -00:00 to UTC, i.e., just zero.
 * check(off1.toNumericOffset() == Offset.UTC)
 * val pieces2 = when (val tryResult = Pieces.parse("1970-01-01T00:00:00+00:00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val off2 = pieces2.offset().unwrap()
 * // Parsed as a positive zero.
 * check(off2 == PiecesOffset.from(PiecesNumericOffset.from(Offset.UTC)))
 * // Gets converted from -00:00 to UTC, i.e., just zero.
 * check(off2.toNumericOffset() == Offset.UTC)
 * return Result.Ok(Unit)
 * ```
 *
 * It's rare to need to care about these differences, but the above example
 * demonstrates that `Pieces` doesn't try to do any automatic translation for
 * you.
 *
 * # Example: it is very easy to misuse `Pieces`
 *
 * This example shows how easily you can shoot yourself in the foot with
 * `Pieces`:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.fmt.temporal.Pieces
 * import jiff.fmt.temporal.TimeZoneAnnotation
 * import jiff.tz
 * import jiff.tz.offset
 *
 * var pieces = when (val tryResult = Pieces.parse("2025-01-03T07:55+02[Africa/Cairo]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * pieces = pieces.withOffset(offset(-10))
 * // This is nonsense because the offset isn't compatible with the time zone!
 * // Moreover, the actual instant that this timestamp represents has changed.
 * check(pieces.toString() == "2025-01-03T07:55:00-10:00[Africa/Cairo]")
 * return Result.Ok(Unit)
 * ```
 *
 * In the above example, we take a parsed `Pieces`, change its offset and
 * then format it back into a string. There are no speed bumps or errors.
 * A `Pieces` will just blindly follow your instruction, even if it produces
 * a nonsense result. Nonsense results are still parsable back into `Pieces`:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil
 * import jiff.civil.date
 * import jiff.civil.time
 * import jiff.fmt.temporal.Pieces
 * import jiff.tz.TimeZone
 * import jiff.tz.offset
 *
 * val pieces = when (val tryResult = Pieces.parse("2025-01-03T07:55:00-10:00[Africa/Cairo]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(pieces.date() == date(2025, 1, 3))
 * check(pieces.time() == time(7, 55, 0, 0))
 * check(pieces.toNumericOffset() == offset(-10))
 * check(when (val tryResult = pieces.toTimeZone()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = TimeZone.get("Africa/Cairo")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * return Result.Ok(Unit)
 * ```
 *
 * This exemplifies that `Pieces` is a mostly "dumb" type that passes
 * through the data it contains, even if it doesn't make sense.
 *
 * # Case study: how to parse `2025 - 01 - 03T17: 28 - 05` into `Zoned`
 *
 * One thing in particular that `Pieces` enables callers to do is side-step
 * some of the stricter requirements placed on the higher level parsing
 * functions (such as `Zoned`s `FromStr` trait implementation). For example,
 * parsing a datetime string into a `Zoned` _requires_ that the string contain
 * a time zone annotation. Namely, parsing `2025 - 01 - 03T17: 28 - 05` into a
 * `Zoned` will fail:
 *
 * ```kotlin
 * import jiff.Zoned
 *
 * check("2025-01-03T17:28-05".parse<Zoned>().unwrapErr().toString() == "failed to find time zone in square brackets in \"2025-01-03T17:28-05\", which is required for parsing a zoned instant")
 * ```
 *
 * The above fails because an RFC 3339 timestamp only contains an offset,
 * not a time zone, and thus the resulting `Zoned` could never do time zone
 * aware arithmetic.
 *
 * However, in some cases, you might want to bypass these protections and
 * creat a `Zoned` value with a fixed offset time zone anyway. For example,
 * perhaps your use cases don't need time zone aware arithmetic, but want to
 * preserve the offset anyway. This can be accomplished with `Pieces`:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.Time
 * import jiff.fmt.temporal.Pieces
 * import jiff.tz.TimeZone
 *
 * val pieces = when (val tryResult = Pieces.parse("2025-01-03T17:28-05")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val time = pieces.time().unwrapOrElse(Time.midnight)
 * val dt = pieces.date().toDatetime(time)
 * val offset = pieces.toNumericOffset() ?: run {
 *     val msg = RustAllocString.from("datetime string has no offset, and thus cannot be parsed into an instant")
 *     return Result.Err(msg.into())
 * }
 * val zdt = when (val tryResult = TimeZone.fixed(offset).toZoned(dt)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(zdt.toString() == "2025-01-03T17:28:00-05:00[-05:00]")
 * return Result.Ok(Unit)
 * ```
 *
 * One problem with the above code snippet is that it completely ignores if
 * a time zone annotation is present. If it is, it probably makes sense to use
 * it, but "fall back" to a fixed offset time zone if it isn't (which the
 * higher level `Zoned` parsing function won't do for you):
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.Time
 * import jiff.fmt.temporal.Pieces
 * import jiff.tz.TimeZone
 *
 * val timestamp = "2025-01-02T15:13-05"
 * val pieces = when (val tryResult = Pieces.parse(timestamp)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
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
 * This is mostly the same as above, but if an annotation is present, we use
 * a `TimeZone` derived from that over the offset present.
 *
 * However, this still doesn't quite capture what happens when parsing into a
 * `Zoned` value. In particular, parsing into a `Zoned` is _also_ doing offset
 * conflict resolution for you. An offset conflict occurs when there is a
 * mismatch between the offset in an RFC 3339 timestamp and the time zone in
 * an RFC 9557 time zone annotation.
 *
 * For example, `2024 - 06 - 14T17: 30 - 05[America / NewYork]` has a mismatch
 * since the date is in daylight saving time, but the offset, `- 05`, is the
 * offset for standard time in `America / NewYork`. If this datetime were
 * fed to the above code, then the `- 05` offset would be completely ignored
 * and `America / NewYork` would resolve the datetime based on its rules. In
 * this case, you'd get `2024 - 06 - 14T17: 30 - 04`, which is a different instant
 * than the original datetime!
 *
 * You can either implement your own conflict resolution or use
 * [`tz.OffsetConflict`](tz.OffsetConflict) to do it for you.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.Time
 * import jiff.fmt.temporal.Pieces
 * import jiff.tz.OffsetConflict
 * import jiff.tz.TimeZone
 *
 * val timestamp = "2024-06-14T17:30-05[America/NewYork]"
 * // The default for conflict resolution when parsing into a `Zoned` is
 * // actually `Reject`, but we use `AlwaysOffset` here to show a different
 * // strategy. You'll want to pick the conflict resolution that suits your
 * // needs. The `Reject` strategy is what you should pick if you aren't
 * // sure.
 * val conflictResolution = OffsetConflict.AlwaysOffset
 * val pieces = when (val tryResult = Pieces.parse(timestamp)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val time = pieces.time().unwrapOrElse(Time.midnight)
 * val dt = pieces.date().toDatetime(time)
 * val ambiguousZdt = when (val matchVal = when (val tryResult = pieces.toTimeZone()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }) {
 *     null -> {
 *         val offset = pieces.toNumericOffset() ?: run {
 *             val msg = RustAllocString.from("timestamp `$timestamp` has no time zone or offset, and thus cannot be parsed into an instant")
 *             return Result.Err(msg.into())
 *         }
 *         // Won't even be ambiguous, but gets us the same
 *         // type as the branch above.
 *         TimeZone.fixed(offset).intoAmbiguousZoned(dt)
 *     }
 *     else -> {
 *         val tz = matchVal
 *         when (val matchVal1 = pieces.toNumericOffset()) {
 *             null -> tz.intoAmbiguousZoned(dt)
 *             else -> {
 *                 val offset1 = matchVal1
 *                 when (val tryResult = conflictResolution.resolve(dt, offset1, tz)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 *             }
 *         }
 *     }
 * }
 * // We do compatible disambiguation here like we do in the previous
 * // examples, but you could choose any strategy. As with offset conflict
 * // resolution, if you aren't sure what to pick, a safe choice here would
 * // be `ambiguousZdt.unambiguous()`, which will return an error if the
 * // datetime is ambiguous in any way. Then, if you ever hit an error, you
 * // can examine the case to see if it should be handled in a different way.
 * val zdt = when (val tryResult = ambiguousZdt.compatible()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * // Notice that we now have a different civil time and offset, but the
 * // instant it corresponds to is the same as the one we started with.
 * check(zdt.toString() == "2024-06-14T18:30:00-04:00[America/NewYork]")
 * return Result.Ok(Unit)
 * ```
 *
 * The above has effectively completely rebuilt the higher level `Zoned`
 * parsing routine, but with a fallback to a fixed time zone when a time zone
 * annotation is not present.
 *
 * # Case study: inferring the time zone of RFC 3339 timestamps
 *
 * As [one real world use case details][infer-time-zone], it might be
 * desirable to try and infer the time zone of RFC 3339 timestamps with
 * varying offsets. This might be applicable when:
 *
 * * You have out-of-band information, possibly contextual, that indicates
 * the timestamps have to come from a fixed set of time zones.
 * * The time zones have different standard offsets.
 * * You have a specific desire or need to use a [Zoned] value for its
 * ergonomics and time zone aware handling. After all, in this case, you
 * believe the timestamps to actually be generated from a specific time zone,
 * but the interchange format doesn't support carrying that information. Or
 * the source data simply omits it.
 *
 * In other words, you might be trying to make the best of a bad situation.
 *
 * A `Pieces` can help you accomplish this because it gives you access to each
 * component of a parsed datetime, and thus lets you implement arbitrary logic
 * for how to translate that into a `Zoned`. In this case, there is
 * contextual information that Jiff can't possibly know about.
 *
 * The general approach we take here is to make use of
 * [`tz.OffsetConflict`](tz.OffsetConflict) to query whether a
 * timestamp has a fixed offset compatible with a particular time zone. And if
 * so, we can _probably_ assume it comes from that time zone. One hitch is
 * that it's possible for the timestamp to be valid for multiple time zones,
 * so we check that as well.
 *
 * In the use case linked above, we have fixed offset timestamps from
 * `America / Chicago` and `America / NewYork`. So let's try implementing the
 * above strategy. Note that we assume our inputs are RFC 3339 fixed offset
 * timestamps and error otherwise. This is just to keep things simple. To
 * handle data that is more varied, see the previous case study where we
 * respect a time zone annotation if it's present, and fall back to a fixed
 * offset time zone if it isn't.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.Zoned
 * import jiff.civil.Time
 * import jiff.fmt.temporal.Pieces
 * import jiff.tz.OffsetConflict
 * import jiff.tz.TimeZone
 *
 * // The time zones we're allowed to choose from.
 * val tzs = listOf(when (val tryResult = TimeZone.get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }, when (val tryResult = TimeZone.get("America/Chicago")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
 * // Here's our data that lacks time zones. The task is to assign a time zone
 * // from `tzs` to each below and convert it to a `Zoned`. If we fail on any
 * // one, then we substitute `None`.
 * val data = listOf("2024-01-13T10:33-05", "2024-01-25T12:15-06", "2024-03-10T02:30-05", "2024-06-08T14:01-05", "2024-06-12T11:46-04", "2024-11-03T01:30-05")
 * // Our answers.
 * val zdts: Vec<Zoned?, Global> = Vec.new<Zoned?>()
 * for (string in data) {
 *     // Parse and gather up the data that we can from the input.
 *     // In this case, that's a civil datetime and an offset from UTC.
 *     val pieces = when (val tryResult = Pieces.parse(string)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 *     val time = pieces.time().unwrapOrElse(Time.midnight)
 *     val dt = pieces.date().toDatetime(time)
 *     val offset = pieces.toNumericOffset() ?: // A robust implementation should use a TZ annotation if present.
 * return Result.Err("missing offset")
 *     // Now collect all time zones that are valid for this timestamp.
 *     val candidates = Vec.new()
 *     for (tz in tzs) {
 *         val result = OffsetConflict.Reject.resolve(dt, offset, tz.clone())
 *         // The parsed offset isn't valid for this time zone, so reject it.
 *         val ambiguousZdt = when (val tryResult = result) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> continue }
 *         // This can never fail because we used the "reject" conflict
 *         // resolution strategy. It will never return an ambiguous
 *         // `Zoned` since we always have a valid offset that does
 *         // disambiguation for us.
 *         val zdt = ambiguousZdt.unambiguous().unwrap()
 *         candidates.push(zdt)
 *     }
 *     if (candidates.len() == 1) {
 *         zdts.push(candidates.pop()!!)
 *     } else {
 *         zdts.push(null)
 *     }
 * }
 * check(zdts == Vec.from(listOf(when (val tryResult = "2024-01-13T10:33-05[America/NewYork]".parse()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }, when (val tryResult = "2024-01-25T12:15-06[America/Chicago]".parse()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }, null, when (val tryResult = "2024-06-08T14:01-05[America/Chicago]".parse()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }, when (val tryResult = "2024-06-12T11:46-04[America/NewYork]".parse()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }, null)))
 * return Result.Ok(Unit)
 * ```
 *
 * The one hitch here is that if the time zones are close to each
 * geographically and both have daylight saving time, then there are some
 * RFC 3339 timestamps that are truly ambiguous. For example,
 * `2024 - 11 - 03T01: 30 - 05` is perfectly valid for both `America / NewYork` and
 * `America / Chicago`. In this case, there is no way to tell which time zone
 * the timestamp belongs to. It might be reasonable to return an error in
 * this case or omit the timestamp. It depends on what you need to do.
 *
 * With more effort, it would also be possible to optimize the above routine
 * by utilizing [TimeZone.preceding] and [TimeZone.following] to get
 * the exact boundaries of each time zone transition. Then you could use an
 * offset lookup table for each range to determine the appropriate time zone.
 *
 * [infer-time-zone]: https://github.com/BurntSushi/jiff/discussions/181#discussioncomment-11729435
 */
public open class Pieces(
    internal var date: Date,
    internal var time: Time?,
    internal var offset: PiecesOffset?,
    internal var timeZoneAnnotation: TimeZoneAnnotation?,
) {
    public open fun clone(): Pieces = Pieces(date, time, offset, timeZoneAnnotation)

    /**
     * Returns the civil date in this `Pieces`.
     *
     * Note that every `Pieces` value is guaranteed to have a `Date`.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil
     * import jiff.civil.date
     * import jiff.fmt.temporal.Pieces
     *
     * val pieces = when (val tryResult = Pieces.parse("2025-01-03")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(pieces.date() == date(2025, 1, 3))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun date(): Date = this.date

    /**
     * Returns the civil time in this `Pieces`.
     *
     * The time component is optional. In
     * [`DateTimeParser`](fmt.temporal.DateTimeParser), parsing
     * into types that require a time (like [DateTime]) when a time is
     * missing automatically set the time to midnight. (Or, more precisely,
     * the first instant of the day.)
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Zoned
     * import jiff.civil
     * import jiff.civil.date
     * import jiff.civil.time
     * import jiff.fmt.temporal.Pieces
     *
     * val pieces = when (val tryResult = Pieces.parse("2025-01-03T14:49:01")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(pieces.date() == date(2025, 1, 3))
     * check(pieces.time() == time(14, 49, 1, 0))
     * // tricksy tricksy, the first instant of 2015-10-18 in Sao Paulo is
     * // not midnight!
     * val pieces1 = when (val tryResult = Pieces.parse("2015-10-18[America/SaoPaulo]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Parsing into pieces just gives us the component parts, so no time:
     * check(pieces1.time() == null)
     * // But if this uses higher level routines to parse into a `Zoned`,
     * // then we can see that the missing time implies the first instant
     * // of the day:
     * val zdt: Zoned = when (val tryResult = "2015-10-18[America/SaoPaulo]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.time() == time(1, 0, 0, 0))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun time(): Time? = this.time

    /**
     * Returns the offset in this `Pieces`.
     *
     * The offset returned can be infallibly converted to a numeric offset,
     * i.e., [Offset]. But it also includes extra data to indicate whether
     * a `Z` or a `- 00: 00` was parsed. (Neither of which are representable by
     * an `Offset`, which doesn't distinguish between Zulu and UTC and doesn't
     * represent negative and positive zero differently.)
     *
     * # Example
     *
     * This example shows how different flavors of `Offset.UTC` can be parsed
     * and inspected.
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.temporal.Pieces
     * import jiff.fmt.temporal.PiecesNumericOffset
     * import jiff.fmt.temporal.PiecesOffset
     * import jiff.tz.Offset
     *
     * val pieces = when (val tryResult = Pieces.parse("1970-01-01T00:00:00Z")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val off = pieces.offset().unwrap()
     * // Parsed as Zulu.
     * check(off == PiecesOffset.Zulu)
     * // Gets converted from Zulu to UTC, i.e., just zero.
     * check(off.toNumericOffset() == Offset.UTC)
     * val pieces1 = when (val tryResult = Pieces.parse("1970-01-01T00:00:00-00:00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val off1 = pieces1.offset().unwrap()
     * // Parsed as a negative zero.
     * check(off1 == PiecesOffset.from(PiecesNumericOffset.from(Offset.UTC).withNegativeZero()))
     * // Gets converted from -00:00 to UTC, i.e., just zero.
     * check(off1.toNumericOffset() == Offset.UTC)
     * val pieces2 = when (val tryResult = Pieces.parse("1970-01-01T00:00:00+00:00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val off2 = pieces2.offset().unwrap()
     * // Parsed as a positive zero.
     * check(off2 == PiecesOffset.from(PiecesNumericOffset.from(Offset.UTC)))
     * // Gets converted from -00:00 to UTC, i.e., just zero.
     * check(off2.toNumericOffset() == Offset.UTC)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun offset(): PiecesOffset? = this.offset

    /**
     * Returns the time zone annotation in this `Pieces`.
     *
     * A time zone annotation is optional. The higher level
     * [`DateTimeParser`](fmt.temporal.DateTimeParser)
     * requires a time zone annotation when parsing into a [Zoned].
     *
     * A time zone annotation is either an offset, or more commonly, an IANA
     * time zone identifier.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.temporal.Pieces
     * import jiff.fmt.temporal.TimeZoneAnnotation
     * import jiff.tz.offset
     *
     * // A time zone annotation from a name:
     * val pieces = when (val tryResult = Pieces.parse("2025-01-02T16:47-05[America/NewYork]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(pieces.timeZoneAnnotation().unwrap() == TimeZoneAnnotation.from("America/NewYork"))
     * // A time zone annotation from an offset:
     * val pieces1 = when (val tryResult = Pieces.parse("2025-01-02T16:47-05[-05:00]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(pieces1.timeZoneAnnotation().unwrap() == TimeZoneAnnotation.from(offset(-5)))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun timeZoneAnnotation(): TimeZoneAnnotation? = this.timeZoneAnnotation

    /**
     * A convenience routine for converting an offset on this `Pieces`,
     * if present, to a numeric [Offset].
     *
     * This collapses the offsets `Z`, `- 00: 00` and `+ 00: 00` all to
     * [Offset.Utc]. If you need to distinguish between them, then use
     * [Pieces.offset].
     *
     * # Example
     *
     * This example shows how `Z`, `- 00: 00` and `+ 00: 00` all map to the same
     * [Offset] value:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.temporal.Pieces
     * import jiff.tz.Offset
     *
     * val pieces = when (val tryResult = Pieces.parse("1970-01-01T00:00:00Z")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(pieces.toNumericOffset() == Offset.UTC)
     * val pieces1 = when (val tryResult = Pieces.parse("1970-01-01T00:00:00-00:00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(pieces1.toNumericOffset() == Offset.UTC)
     * val pieces2 = when (val tryResult = Pieces.parse("1970-01-01T00:00:00+00:00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(pieces2.toNumericOffset() == Offset.UTC)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun toNumericOffset(): Offset? = this.offset()?.let({ poffset -> poffset.toNumericOffset() })

    /**
     * A convenience routine for converting a time zone annotation, if
     * present, into a [TimeZone].
     *
     * If no annotation is on this `Pieces`, then this returns `Ok(None)`.
     *
     * This may return an error if the time zone annotation is a name and it
     * couldn't be found in Jiff's global time zone database.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.temporal.Pieces
     * import jiff.tz.TimeZone
     * import jiff.tz.offset
     *
     * // No time zone annotations means you get `Ok(None)`:
     * val pieces = when (val tryResult = Pieces.parse("2025-01-03T17:13-05")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = pieces.toTimeZone()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == null)
     * // An offset time zone annotation gets you a fixed offset `TimeZone`:
     * val pieces1 = when (val tryResult = Pieces.parse("2025-01-03T17:13-05[-05]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = pieces1.toTimeZone()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == TimeZone.fixed(offset(-5)))
     * // A time zone annotation name gets you a IANA time zone:
     * val pieces2 = when (val tryResult = Pieces.parse("2025-01-03T17:13-05[America/NewYork]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = pieces2.toTimeZone()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = TimeZone.get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * // A time zone annotation name that doesn't exist gives you an error:
     * val pieces3 = when (val tryResult = Pieces.parse("2025-01-03T17:13-05[Australia/Bluey]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(pieces3.toTimeZone().unwrapErr().toString() == "failed to find time zone `Australia/Bluey` in time zone database")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun toTimeZone(): Result<TimeZone?, Error> = this.toTimeZoneWith(db())

    /**
     * A convenience routine for converting a time zone annotation, if
     * present, into a [TimeZone] using the given [TimeZoneDatabase].
     *
     * If no annotation is on this `Pieces`, then this returns `Ok(None)`.
     *
     * This may return an error if the time zone annotation is a name and it
     * couldn't be found in Jiff's global time zone database.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.temporal.Pieces
     * import jiff.tz.TimeZone
     * import jiff.tz.db
     *
     * // A time zone annotation name gets you a IANA time zone:
     * val pieces = when (val tryResult = Pieces.parse("2025-01-03T17:13-05[America/NewYork]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = pieces.toTimeZoneWith(db())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = TimeZone.get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * return Result.Ok(Unit)
     * ```
     */
    public open fun toTimeZoneWith(db: TimeZoneDatabase): Result<TimeZone?, Error> {
        val ann = this.timeZoneAnnotation() ?: return Result.Ok<TimeZone?, Error>(null)
        return ann.toTimeZoneWith(db).map({ it })
    }

    /**
     * Set the date on this `Pieces` to the one given.
     *
     * A `Date` is the minimal piece of information necessary to create a
     * `Pieces`. This method will override any previous setting.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.civil
     * import jiff.civil.date
     * import jiff.fmt.temporal.Pieces
     *
     * val pieces = Pieces.from(date(2025, 1, 3))
     * check(pieces.toString() == "2025-01-03")
     * // Alternatively, build a `Pieces` from another data type, and the
     * // date field will be automatically populated.
     * val pieces1 = Pieces.from(when (val tryResult = Timestamp.fromSecond(1735930208)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
     * check(pieces1.date() == date(2025, 1, 3))
     * check(pieces1.toString() == "2025-01-03T18:50:08Z")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun withDate(date: Date): Pieces = this.let { structBase0 -> Pieces(date = date, time = structBase0.time, offset = structBase0.offset, timeZoneAnnotation = structBase0.timeZoneAnnotation) }

    /**
     * Set the time on this `Pieces` to the one given.
     *
     * Setting a [Time] on `Pieces` is optional. When formatting a
     * `Pieces` to a string, a missing `Time` may be omitted from the datetime
     * string in some cases. See [Pieces.withOffset] for more details.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil
     * import jiff.civil.date
     * import jiff.civil.time
     * import jiff.fmt.temporal.Pieces
     *
     * val pieces = Pieces.from(date(2025, 1, 3)).withTime(time(13, 48, 0, 0))
     * check(pieces.toString() == "2025-01-03T13:48:00")
     * // Alternatively, build a `Pieces` from a `DateTime` directly:
     * val pieces1 = Pieces.from(date(2025, 1, 3).at(13, 48, 0, 0))
     * check(pieces1.toString() == "2025-01-03T13:48:00")
     * ```
     */
    public open fun withTime(time: Time): Pieces = this.let { structBase1 -> Pieces(date = structBase1.date, time = time, offset = structBase1.offset, timeZoneAnnotation = structBase1.timeZoneAnnotation) }

    /**
     * Set the offset on this `Pieces` to the one given.
     *
     * Setting the offset on `Pieces` is optional.
     *
     * The type of offset is polymorphic, and includes anything that can be
     * infallibly converted into a [PiecesOffset]. This includes an
     * [Offset].
     *
     * This refers to the offset in the [RFC 3339] component of a Temporal
     * ISO 8601 datetime string.
     *
     * Since a string like `2025 - 01 - 03 + 11` is not valid, if a `Pieces` has
     * an offset set but no [Time] set, then formatting the `Pieces` will
     * write an explicit `Time` set to midnight.
     *
     * Note that this is distinct from [Pieces.withTimeZoneOffset].
     * This routine sets the offset on the datetime, while
     * `Pieces.withTimeZoneOffset` sets the offset inside the time zone
     * annotation. When the timestamp offset and the time zone annotation
     * offset are both present, then they must be equivalent or else the
     * datetime string is not a valid Temporal ISO 8601 string. However, a
     * `Pieces` will let you format a string with mismatching offsets.
     *
     * # Example
     *
     * This example shows how easily you can shoot yourself in the foot with
     * this routine:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.temporal.Pieces
     * import jiff.fmt.temporal.TimeZoneAnnotation
     * import jiff.tz
     * import jiff.tz.offset
     *
     * var pieces = when (val tryResult = Pieces.parse("2025-01-03T07:55+02[+02]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * pieces = pieces.withOffset(offset(-10))
     * // This is nonsense because the offsets don't match!
     * // And notice also that the instant that this timestamp refers to has
     * // changed.
     * check(pieces.toString() == "2025-01-03T07:55:00-10:00[+02:00]")
     * return Result.Ok(Unit)
     * ```
     *
     * This exemplifies that `Pieces` is a mostly "dumb" type that passes
     * through the data it contains, even if it doesn't make sense.
     *
     * # Example: changing the offset can change the instant
     *
     * Consider this case where a `Pieces` is created directly from a
     * `Timestamp`, and then the offset is changed.
     *
     * ```kotlin
     * import jiff.Timestamp
     * import jiff.fmt.temporal.Pieces
     * import jiff.tz
     * import jiff.tz.offset
     *
     * val pieces = Pieces.from(Timestamp.UNIX_EPOCH).withOffset(offset(-5))
     * check(pieces.toString() == "1970-01-01T00:00:00-05:00")
     * ```
     *
     * You might do this naively as a way of printing the timestamp of the
     * Unix epoch with an offset of `- 05` from UTC. But the above does not
     * correspond to the Unix epoch:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Timestamp
     * import jiff.ToSpan
     * import jiff.Unit
     *
     * val ts: Timestamp = when (val tryResult = "1970-01-01T00:00:00-05:00".parse(Timestamp.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(when (val tryResult = ts.since(Pair(Unit.Hour, Timestamp.UNIX_EPOCH))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 5.hours().fieldwise())
     * return Result.Ok(Unit)
     * ```
     *
     * This further exemplifies how `Pieces` is just a "dumb" type that
     * passes through the data it contains.
     *
     * This specific example is also why `Pieces` has a `From` trait
     * implementation for `(Timestamp, Offset)`, which correspond more to
     * what you want:
     *
     * ```kotlin
     * import jiff.Timestamp
     * import jiff.fmt.temporal.Pieces
     * import jiff.tz
     * import jiff.tz.offset
     *
     * val pieces = Pieces.from(Pair(Timestamp.UNIX_EPOCH, offset(-5)))
     * check(pieces.toString() == "1969-12-31T19:00:00-05:00")
     * ```
     *
     * A decent mental model of `Pieces` is that setting fields on `Pieces`
     * can't change the values in memory of other fields.
     *
     * # Example: setting an offset forces a time to be written
     *
     * Consider these cases where formatting a `Pieces` won't write a
     * [Time]:
     *
     * ```kotlin
     * import jiff.civil.date
     * import jiff.fmt.temporal.Pieces
     *
     * val pieces = Pieces.from(date(2025, 1, 3))
     * check(pieces.toString() == "2025-01-03")
     * val pieces1 = Pieces.from(date(2025, 1, 3)).withTimeZoneName("Africa/Cairo")
     * check(pieces1.toString() == "2025-01-03[Africa/Cairo]")
     * ```
     *
     * This works because the resulting strings are valid. In particular, when
     * one parses a `2025 - 01 - 03[Africa / Cairo]` into a `Zoned`, it results in a
     * time component of midnight automatically (or more precisely, the first
     * instead of the corresponding day):
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.Zoned
     * import jiff.civil.Time
     * import jiff.civil.time
     *
     * val zdt: Zoned = when (val tryResult = "2025-01-03[Africa/Cairo]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.time() == Time.midnight())
     * // tricksy tricksy, the first instant of 2015-10-18 in Sao Paulo is
     * // not midnight!
     * val zdt1: Zoned = when (val tryResult = "2015-10-18[America/SaoPaulo]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.time() == time(1, 0, 0, 0))
     * // This happens because midnight didn't appear on the clocks in
     * // Sao Paulo on 2015-10-18. So if you try to parse a datetime with
     * // midnight, automatic disambiguation kicks in and chooses the time
     * // after the gap automatically:
     * val zdt2: Zoned = when (val tryResult = "2015-10-18T00:00:00[America/SaoPaulo]".parse(Zoned.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.time() == time(1, 0, 0, 0))
     * return Result.Ok(Unit)
     * ```
     *
     * However, if you have a date and an offset, then since things like
     * `2025 - 01 - 03 + 10` aren't valid Temporal ISO 8601 datetime strings, the
     * default midnight time is automatically written:
     *
     * ```kotlin
     * import jiff.civil.date
     * import jiff.fmt.temporal.Pieces
     * import jiff.tz
     * import jiff.tz.offset
     *
     * val pieces = Pieces.from(date(2025, 1, 3)).withOffset(offset(-5))
     * check(pieces.toString() == "2025-01-03T00:00:00-05:00")
     * val pieces1 = Pieces.from(date(2025, 1, 3)).withOffset(offset(2)).withTimeZoneName("Africa/Cairo")
     * check(pieces1.toString() == "2025-01-03T00:00:00+02:00[Africa/Cairo]")
     * ```
     *
     * # Example: formatting a Zulu or `- 00: 00` offset
     *
     * A [PiecesOffset] encapsulates not just a numeric offset, but also
     * whether a `Z` or a signed zero are used. While it's uncommon to need
     * this, this permits one to format a `Pieces` using either of these
     * constructs:
     *
     * ```kotlin
     * import jiff.civil
     * import jiff.civil.date
     * import jiff.fmt.temporal.Pieces
     * import jiff.fmt.temporal.PiecesNumericOffset
     * import jiff.fmt.temporal.PiecesOffset
     * import jiff.tz.Offset
     *
     * val pieces = Pieces.from(date(1970, 1, 1).at(0, 0, 0, 0)).withOffset(Offset.UTC)
     * check(pieces.toString() == "1970-01-01T00:00:00+00:00")
     * val pieces1 = Pieces.from(date(1970, 1, 1).at(0, 0, 0, 0)).withOffset(PiecesOffset.Zulu)
     * check(pieces1.toString() == "1970-01-01T00:00:00Z")
     * val pieces2 = Pieces.from(date(1970, 1, 1).at(0, 0, 0, 0)).withOffset(PiecesNumericOffset.from(Offset.UTC).withNegativeZero())
     * check(pieces2.toString() == "1970-01-01T00:00:00-00:00")
     * ```
     *
     * [RFC 3339]: https://www.rfc-editor.org/rfc/rfc3339
     */
    public open fun withOffset(offset: PiecesOffset): Pieces = this.let { structBase2 -> Pieces(date = structBase2.date, time = structBase2.time, offset = offset, timeZoneAnnotation = structBase2.timeZoneAnnotation) }

    /**
     * Sets the time zone annotation on this `Pieces` to the given time zone
     * name.
     *
     * Setting a time zone annotation on `Pieces` is optional.
     *
     * This is a convenience routine for using
     * [Pieces.withTimeZoneAnnotation] with an explicitly constructed
     * [TimeZoneAnnotation] for a time zone name.
     *
     * # Example
     *
     * This example shows how easily you can shoot yourself in the foot with
     * this routine:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.temporal.Pieces
     * import jiff.fmt.temporal.TimeZoneAnnotation
     *
     * var pieces = when (val tryResult = Pieces.parse("2025-01-03T07:55+02[Africa/Cairo]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * pieces = pieces.withTimeZoneName("Australia/Bluey")
     * // This is nonsense because `Australia / Bluey` isn't a valid time zone!
     * check(pieces.toString() == "2025-01-03T07:55:00+02:00[Australia/Bluey]")
     * return Result.Ok(Unit)
     * ```
     *
     * This exemplifies that `Pieces` is a mostly "dumb" type that passes
     * through the data it contains, even if it doesn't make sense.
     */
    public open fun withTimeZoneName(name: String): Pieces = this.withTimeZoneAnnotation(TimeZoneAnnotation.from(name))

    /**
     * Sets the time zone annotation on this `Pieces` to the given offset.
     *
     * Setting a time zone annotation on `Pieces` is optional.
     *
     * This is a convenience routine for using
     * [Pieces.withTimeZoneAnnotation] with an explicitly constructed
     * [TimeZoneAnnotation] for a time zone offset.
     *
     * Note that this is distinct from [Pieces.withOffset]. This
     * routine sets the offset inside the time zone annotation, while
     * `Pieces.withOffset` sets the offset on the timestamp itself. When the
     * timestamp offset and the time zone annotation offset are both present,
     * then they must be equivalent or else the datetime string is not a valid
     * Temporal ISO 8601 string. However, a `Pieces` will let you format a
     * string with mismatching offsets.
     *
     * # Example
     *
     * This example shows how easily you can shoot yourself in the foot with
     * this routine:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.temporal.Pieces
     * import jiff.fmt.temporal.TimeZoneAnnotation
     * import jiff.tz
     * import jiff.tz.offset
     *
     * var pieces = when (val tryResult = Pieces.parse("2025-01-03T07:55+02[Africa/Cairo]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * pieces = pieces.withTimeZoneOffset(offset(-7))
     * // This is nonsense because the offset `+ 02` does not match `- 07`.
     * check(pieces.toString() == "2025-01-03T07:55:00+02:00[-07:00]")
     * return Result.Ok(Unit)
     * ```
     *
     * This exemplifies that `Pieces` is a mostly "dumb" type that passes
     * through the data it contains, even if it doesn't make sense.
     */
    public open fun withTimeZoneOffset(offset: Offset): Pieces = this.withTimeZoneAnnotation(TimeZoneAnnotation.from(offset))

    /**
     * Returns a new `Pieces` with the given time zone annotation.
     *
     * Setting a time zone annotation on `Pieces` is optional.
     *
     * You may find it more convenient to use
     * [Pieces.withTimeZoneName] or [Pieces.withTimeZoneOffset].
     *
     * # Example
     *
     * This example shows how easily you can shoot yourself in the foot with
     * this routine:
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.temporal.Pieces
     * import jiff.fmt.temporal.TimeZoneAnnotation
     *
     * var pieces = when (val tryResult = Pieces.parse("2025-01-03T07:55+02[Africa/Cairo]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * pieces = pieces.withTimeZoneAnnotation(TimeZoneAnnotation.from("Canada/Yukon"))
     * // This is nonsense because the offset `+ 02` is never valid for the
     * // `Canada / Yukon` time zone.
     * check(pieces.toString() == "2025-01-03T07:55:00+02:00[Canada/Yukon]")
     * return Result.Ok(Unit)
     * ```
     *
     * This exemplifies that `Pieces` is a mostly "dumb" type that passes
     * through the data it contains, even if it doesn't make sense.
     */
    public open fun withTimeZoneAnnotation(ann: TimeZoneAnnotation): Pieces = this.let { structBase3 -> Pieces(date = structBase3.date, time = structBase3.time, offset = structBase3.offset, timeZoneAnnotation = ann) }

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> {
        val precision = f.precision()?.let({ p -> UByte.tryFrom(p).unwrapOr(UByte.MAX_VALUE) })
        return DateTimePrinter.new().precision(precision).printPieces(this, StdFmtWrite(f)).mapErr({ io.github.kotlinmania.rustlang.core.fmt.Error() })
    }

    public companion object {
        /**
         * Parses a Temporal ISO 8601 datetime string into a `Pieces`.
         *
         * This is a convenience routine for
         * [`DateTimeParser.parsesPieces`](fmt.temporal.DateTimeParser.parsePieces).
         *
         * Note that the `Pieces` returned is parameterized by the scope of
         * `input`. This is because it might borrow a sub-slice of `input` for
         * a time zone annotation name. For example,
         * `Canada / Yukon` in `2025 - 01 - 03T16: 42 - 07[Canada / Yukon]`.
         *
         * # Example
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.civil
         * import jiff.civil.date
         * import jiff.civil.time
         * import jiff.fmt.temporal.Pieces
         * import jiff.tz.TimeZone
         *
         * val pieces = when (val tryResult = Pieces.parse("2025-01-03T16:42[Canada/Yukon]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(pieces.date() == date(2025, 1, 3))
         * check(pieces.time() == time(16, 42, 0, 0))
         * check(pieces.toNumericOffset() == null)
         * check(when (val tryResult = pieces.toTimeZone()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == when (val tryResult = TimeZone.get("Canada/Yukon")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
         * return Result.Ok(Unit)
         * ```
         */
        public fun parse(input: List<UByte>): Result<Pieces, Error> {
            val input1 = input
            return DEFAULT_DATETIME_PARSER.parsePieces(input1)
        }

        public fun from(date: Date): Pieces = Pieces(date = date, time = null, offset = null, timeZoneAnnotation = null)

        public fun from(dt: DateTime): Pieces = Pieces.from(dt.date()).withTime(dt.time())

        public fun from(ts: Timestamp): Pieces {
            val dt = Offset.UTC.toDatetime(ts)
            return Pieces.from(dt).withOffset(PiecesOffset.Zulu)
        }

        public fun from(tupleArg0: Pair<Timestamp, Offset>): Pieces {
            val (ts, offset) = tupleArg0
            return Pieces.from(offset.toDatetime(ts)).withOffset(offset)
        }

        public fun from(zdt: Zoned): Pieces {
            var pieces = Pieces.from(zdt.datetime()).withOffset(zdt.offset())
            when (val matchVal = zdt.timeZone().ianaName()) {
                null -> {
                    pieces = pieces.withTimeZoneOffset(zdt.offset())
                }
                else -> {
                    val name = matchVal
                    pieces = pieces.withTimeZoneName(name)
                }
            }
            return pieces
        }
    }
}

/**
 * An offset parsed from a Temporal ISO 8601 datetime string, for use with
 * [Pieces].
 *
 * One can almost think of this as effectively equivalent to an `Offset`. And
 * indeed, all `PiecesOffset` values can be convert to an `Offset`. However,
 * some offsets in a datetime string have a different connotation that can't
 * be captured by an `Offset`.
 *
 * For example, the offsets `Z`, `- 00: 00` and `+ 00: 00` all map to
 * [Offset.Utc] after parsing. However, `Z` and `- 00: 00` generally
 * indicate that the offset from local time is unknown, where as `+ 00: 00`
 * indicates that the offset from local is _known_ and is zero. This type
 * permits callers to inspect what offset was actually written.
 *
 * # Example
 *
 * This example shows how one can create Temporal ISO 8601 datetime strings
 * with `+ 00: 00`, `- 00: 00` or `Z` offsets.
 *
 * ```kotlin
 * import jiff.Timestamp
 * import jiff.fmt.temporal.Pieces
 * import jiff.fmt.temporal.PiecesNumericOffset
 * import jiff.tz.Offset
 *
 * // If you create a `Pieces` from a `Timestamp` with a UTC offset,
 * // then this is interpreted as "the offset from UTC is known and is
 * // zero."
 * val pieces = Pieces.from(Pair(Timestamp.UNIX_EPOCH, Offset.UTC))
 * check(pieces.toString() == "1970-01-01T00:00:00+00:00")
 * // Otherwise, if you create a `Pieces` from just a `Timestamp` with
 * // no offset, then it is interpreted as "the offset from UTC is not
 * // known." Typically, this is rendered with `Z` for "Zulu":
 * val pieces1 = Pieces.from(Timestamp.UNIX_EPOCH)
 * check(pieces1.toString() == "1970-01-01T00:00:00Z")
 * // But it might be the case that you want to use `- 00: 00` instead,
 * // perhaps to conform to some existing convention or legacy
 * // applications that require it:
 * val pieces2 = Pieces.from(Timestamp.UNIX_EPOCH).withOffset(PiecesNumericOffset.from(Offset.UTC).withNegativeZero())
 * check(pieces2.toString() == "1970-01-01T00:00:00-00:00")
 * ```
 *
 * Without `Pieces`, it's not otherwise possible to emit a `- 00: 00` offset.
 * For example,
 * [`DateTimePrinter.printTimestamp`](fmt.temporal.DateTimePrinter.printTimestamp)
 * will always emit `Z`, which is consider semantically identical to `- 00: 00`
 * by [RFC 9557]. There's no specific use case where it's expected that you
 * should need to write `- 00: 00` instead of `Z`, but it's conceivable legacy
 * or otherwise inflexible applications might want it. Or perhaps, in some
 * systems, there is a distinction to draw between `Z` and `- 00: 00`.
 *
 * [RFC 9557]: https://www.rfc-editor.org/rfc/rfc9557.html
 */
public sealed class PiecesOffset {
    /**
     * The "Zulu" offset, corresponding to UTC in a context where the offset
     * for civil time is unknown or unavailable.
     *
     * [RFC 9557] defines this as equivalent in semantic meaning to `- 00: 00`:
     *
     * > If the time in UTC is known, but the offset to local time is unknown,
     * > this can be represented with an offset of `Z`. (The original version
     * > of this specification provided `- 00: 00` for this purpose, which is
     * > not allowed by ISO-8601:2000 and therefore is less interoperable;
     * > Section 3.3 of RFC 5322 describes a related convention for email,
     * > which does not have this problem). This differs semantically from an
     * > offset of `+ 00: 00`, which implies that UTC is the preferred reference
     * > point for the specified time.
     *
     * [RFC 9557]: https://www.rfc-editor.org/rfc/rfc9557
     */
    public data object Zulu : PiecesOffset()
    /**
     * A specific numeric offset, including whether the parsed sign is
     * negative.
     *
     * The sign is usually redundant, since an `Offset` is itself signed. But
     * it can be used to distinguish between `+ 00: 00` (`+ 00` is the preferred
     * offset) and `- 00: 00` (`+ 00` is what should be used, but only because
     * the offset to local time is not known). Generally speaking, one should
     * regard `- 00: 00` as equivalent to `Z`, per RFC 9557.
     */
    public data class Numeric(public var value: PiecesNumericOffset) : PiecesOffset()

    public fun rustEquals(other: PiecesOffset): Boolean = this == other

    /**
     * Converts this offset to a concrete numeric offset in all cases.
     *
     * If this was a `Z` or a `- 00: 00` offset, then `Offset.UTC` is returned.
     * In all other cases, the underlying numeric offset is returned as-is.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.temporal.Pieces
     * import jiff.fmt.temporal.PiecesNumericOffset
     * import jiff.fmt.temporal.PiecesOffset
     * import jiff.tz.Offset
     *
     * val pieces = when (val tryResult = Pieces.parse("1970-01-01T00:00:00Z")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val off = pieces.offset().unwrap()
     * // Parsed as Zulu.
     * check(off == PiecesOffset.Zulu)
     * // Gets converted from Zulu to UTC, i.e., just zero.
     * check(off.toNumericOffset() == Offset.UTC)
     * val pieces1 = when (val tryResult = Pieces.parse("1970-01-01T00:00:00-00:00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val off1 = pieces1.offset().unwrap()
     * // Parsed as a negative zero.
     * check(off1 == PiecesOffset.from(PiecesNumericOffset.from(Offset.UTC).withNegativeZero()))
     * // Gets converted from -00:00 to UTC, i.e., just zero.
     * check(off1.toNumericOffset() == Offset.UTC)
     * val pieces2 = when (val tryResult = Pieces.parse("1970-01-01T00:00:00+00:00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val off2 = pieces2.offset().unwrap()
     * // Parsed as a positive zero.
     * check(off2 == PiecesOffset.from(PiecesNumericOffset.from(Offset.UTC)))
     * // Gets converted from -00:00 to UTC, i.e., just zero.
     * check(off2.toNumericOffset() == Offset.UTC)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun toNumericOffset(): Offset =
        when (this) {
            PiecesOffset.Zulu -> Offset.UTC
            // -00:00 and +00:00 both collapse to zero here.
            is PiecesOffset.Numeric -> {
                val (noffset) = this
                noffset.offset()
            }
        }

    public companion object {
        public fun from(offset: Offset): PiecesOffset = PiecesOffset.from(PiecesNumericOffset.from(offset))

        public fun from(offset: PiecesNumericOffset): PiecesOffset = PiecesOffset.Numeric(offset)
    }
}

/**
 * A specific numeric offset, including the sign of the offset, for use with
 * [Pieces].
 *
 * # Signedness
 *
 * The sign attached to this type is usually redundant, since the underlying
 * [Offset] is itself signed. But it can be used to distinguish between
 * `+ 00: 00` (`+ 00` is the preferred offset) and `- 00: 00` (`+ 00` is what should
 * be used, but only because the offset to local time is not known). Generally
 * speaking, one should regard `- 00: 00` as equivalent to `Z`, per [RFC 9557].
 *
 * [RFC 9557]: https://www.rfc-editor.org/rfc/rfc9557
 */
public open class PiecesNumericOffset(
    internal var offset: Offset,
    internal var isNegative: Boolean,
) {
    public open fun clone(): PiecesNumericOffset = PiecesNumericOffset(offset, isNegative)

    /**
     * Returns the numeric offset.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.temporal.Pieces
     * import jiff.fmt.temporal.PiecesOffset
     * import jiff.tz.Offset
     *
     * val pieces = when (val tryResult = Pieces.parse("1970-01-01T00:00:00-05:30")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val off1 = when (val matchVal = pieces.offset().unwrap()) {
     *     is PiecesOffset.Numeric -> {
     *         val (off) = matchVal
     *         off
     *     }
     *     else -> error("unreachable")
     * }
     * // This is really only useful if you care that an actual
     * // numeric offset was written and not, e.g., `Z`. Otherwise,
     * // you could just use `PiecesOffset.toNumericOffset`.
     * check(off1.offset() == Offset.fromSeconds(-5 * 60 * 60 - 30 * 60).unwrap())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun offset(): Offset = this.offset

    /**
     * Returns whether the sign of the offset is negative or not.
     *
     * When formatting a [Pieces] to a string, this is _only_ used to
     * determine the rendered sign when the [Offset] is itself zero. In
     * all other cases, the sign rendered matches the sign of the `Offset`.
     *
     * Since `Offset` does not keep track of a sign when its value is zero,
     * when using the `From<Offset>` trait implementation for this type,
     * `isNegative` is always set to `false` when the offset is zero.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.temporal.Pieces
     * import jiff.fmt.temporal.PiecesOffset
     * import jiff.tz.Offset
     *
     * val pieces = when (val tryResult = Pieces.parse("1970-01-01T00:00:00-00:00")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val off1 = when (val matchVal = pieces.offset().unwrap()) {
     *     is PiecesOffset.Numeric -> {
     *         val (off) = matchVal
     *         off
     *     }
     *     else -> error("unreachable")
     * }
     * // The numeric offset component in this case is
     * // indistiguisable from `Offset.UTC`. This is
     * // because an `Offset` does not use different
     * // representations for negative and positive zero.
     * check(off1.offset() == Offset.UTC)
     * // This is where `isNegative` comes in handy:
     * check(off1.isNegative() == true)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun isNegative(): Boolean = this.isNegative

    /**
     * Sets this numeric offset to use `- 00: 00` if and only if the offset
     * is zero.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.Timestamp
     * import jiff.fmt.temporal.Pieces
     * import jiff.fmt.temporal.PiecesNumericOffset
     * import jiff.tz.Offset
     *
     * // If you create a `Pieces` from a `Timestamp` with a UTC offset,
     * // then this is interpreted as "the offset from UTC is known and is
     * // zero."
     * val pieces = Pieces.from(Pair(Timestamp.UNIX_EPOCH, Offset.UTC))
     * check(pieces.toString() == "1970-01-01T00:00:00+00:00")
     * // Otherwise, if you create a `Pieces` from just a `Timestamp` with
     * // no offset, then it is interpreted as "the offset from UTC is not
     * // known." Typically, this is rendered with `Z` for "Zulu":
     * val pieces1 = Pieces.from(Timestamp.UNIX_EPOCH)
     * check(pieces1.toString() == "1970-01-01T00:00:00Z")
     * // But it might be the case that you want to use `- 00: 00` instead,
     * // perhaps to conform to some existing convention or legacy
     * // applications that require it:
     * val pieces2 = Pieces.from(Timestamp.UNIX_EPOCH).withOffset(PiecesNumericOffset.from(Offset.UTC).withNegativeZero())
     * check(pieces2.toString() == "1970-01-01T00:00:00-00:00")
     * ```
     */
    public open fun withNegativeZero(): PiecesNumericOffset = this.let { structBase4 -> PiecesNumericOffset(offset = structBase4.offset, isNegative = true) }

    public companion object {
        public fun from(offset: Offset): PiecesNumericOffset {
            // This can of course never return a -00:00 offset, only +00:00.
            return PiecesNumericOffset(offset = offset, isNegative = offset.isNegative())
        }
    }
}

/**
 * An [RFC 9557] time zone annotation, for use with [Pieces].
 *
 * A time zone annotation is either a time zone name (typically an IANA time
 * zone identifier) like `America / NewYork`, or an offset like `- 05: 00`. This
 * is normally an implementation detail of parsing into a [Zoned], but the
 * raw annotation can be accessed via [Pieces.timeZoneAnnotation] after
 * parsing into a [Pieces].
 *
 * The scope parameter refers to the scope of the time zone
 * name. The scope is static when the time zone annotation is
 * offset or if the name is owned. An owned value can be produced via
 * [TimeZoneAnnotation.intoOwned] when the `alloc` crate feature is
 * enabled.
 *
 * # Construction
 *
 * If you're using [Pieces], then its [Pieces.withTimeZoneName] and
 * [Pieces.withTimeZoneOffset] methods should absolve you of needing to
 * build values of this type explicitly. But if the need arises, there are
 * `From` impls for `String` (time zone annotation name) and [Offset] (time
 * zone annotation offset) for this type.
 *
 * # Example
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.fmt.temporal.Pieces
 * import jiff.fmt.temporal.TimeZoneAnnotation
 * import jiff.tz.offset
 *
 * // A time zone annotation from a name:
 * val pieces = when (val tryResult = Pieces.parse("2025-01-02T16:47-05[America/NewYork]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(pieces.timeZoneAnnotation().unwrap() == TimeZoneAnnotation.from("America/NewYork"))
 * // A time zone annotation from an offset:
 * val pieces1 = when (val tryResult = Pieces.parse("2025-01-02T16:47-05[-05:00]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(pieces1.timeZoneAnnotation().unwrap() == TimeZoneAnnotation.from(offset(-5)))
 * return Result.Ok(Unit)
 * ```
 *
 * [RFC 9557]: https://www.rfc-editor.org/rfc/rfc9557.html
 */
public open class TimeZoneAnnotation(
    internal var kind: TimeZoneAnnotationKind,
    /**
     * Whether the annotation is marked as "critical," i.e., with a
     * `!` prefix. When enabled, it's supposed to make the annotation
     * un-ignorable.
     *
     * This is basically unused. And there's no way for callers to flip this
     * switch currently. But it can be queried after parsing. Jiff also
     * doesn't alter its behavior based on this flag. In particular, Jiff
     * basically always behaves as if `critical` is true.
     */
    public var critical: Boolean,
) {
    public open fun clone(): TimeZoneAnnotation = TimeZoneAnnotation(kind, critical)

    /**
     * Returns the "kind" of this annotation. The kind is either a name or an
     * offset.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.temporal.Pieces
     * import jiff.fmt.temporal.TimeZoneAnnotation
     *
     * // A time zone annotation from a name, which doesn't necessarily have
     * // to point to a valid IANA time zone.
     * val pieces = when (val tryResult = Pieces.parse("2025-01-02T16:47-05[Australia/Bluey]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(pieces.timeZoneAnnotation().unwrap() == TimeZoneAnnotation.from("Australia/Bluey"))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun kind(): TimeZoneAnnotationKind = this.kind

    /**
     * Returns true when this time zone is marked as "critical." This occurs
     * when the time zone annotation is preceded by a `!`. It is meant to
     * signify that, basically, implementations should error if the annotation
     * is invalid in some way. And when it's absent, it's left up to the
     * implementation's discretion about what to do (including silently
     * ignoring the invalid annotation).
     *
     * Generally speaking, Jiff ignores this altogether for time zone
     * annotations and behaves as if it's always true. But it's exposed here
     * for callers to query in case it's useful.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.temporal.Pieces
     * import jiff.fmt.temporal.TimeZoneAnnotation
     *
     * // not critical
     * val pieces = when (val tryResult = Pieces.parse("2025-01-02T16:47-05[Australia/Bluey]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(false == pieces.timeZoneAnnotation().map({ a -> a.isCritical() }))
     * // critical
     * val pieces1 = when (val tryResult = Pieces.parse("2025-01-02T16:47-05[!Australia/Bluey]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(true == pieces1.timeZoneAnnotation().map({ a -> a.isCritical() }))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun isCritical(): Boolean = this.critical

    /**
     * A convenience routine for converting this annotation into a time zone.
     *
     * This can fail if the annotation contains a name that couldn't be found
     * in the global time zone database. If you need to use something other
     * than the global time zone database, then use
     * [TimeZoneAnnotation.toTimeZoneWith].
     *
     * Note that it may be more convenient to use
     * [Pieces.toTimeZone].
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.temporal.Pieces
     * import jiff.tz.TimeZone
     *
     * val pieces = when (val tryResult = Pieces.parse("2025-01-02T16:47-05[Australia/Tasmania]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val ann = pieces.timeZoneAnnotation().unwrap()
     * check(ann.toTimeZone().unwrap() == TimeZone.get("Australia/Tasmania").unwrap())
     * val pieces1 = when (val tryResult = Pieces.parse("2025-01-02T16:47-05[Australia/Bluey]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val ann1 = pieces1.timeZoneAnnotation().unwrap()
     * check(ann1.toTimeZone().unwrapErr().toString() == "failed to find time zone `Australia/Bluey` in time zone database")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun toTimeZone(): Result<TimeZone, Error> = this.toTimeZoneWith(db())

    /**
     * This is like [TimeZoneAnnotation.toTimeZone], but permits the
     * caller to pass in their own time zone database.
     *
     * This can fail if the annotation contains a name that couldn't be found
     * in the global time zone database. If you need to use something other
     * than the global time zone database, then use
     * [TimeZoneAnnotation.toTimeZoneWith].
     *
     * Note that it may be more convenient to use
     * [Pieces.toTimeZoneWith].
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.fmt.temporal.Pieces
     * import jiff.tz.TimeZone
     * import jiff.tz.db
     *
     * val pieces = when (val tryResult = Pieces.parse("2025-01-02T16:47-05[Australia/Tasmania]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val ann = pieces.timeZoneAnnotation().unwrap()
     * check(ann.toTimeZoneWith(db()).unwrap() == TimeZone.get("Australia/Tasmania").unwrap())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun toTimeZoneWith(db: TimeZoneDatabase): Result<TimeZone, Error> {
        // NOTE: We don't currently utilize the critical flag here. Temporal
        // seems to ignore it. It's not quite clear what else we'd do with it,
        // particularly given that we provide a way to do conflict resolution
        // between offsets and time zones.
        val tz =
            when (val matchVal = this.kind()) {
                is TimeZoneAnnotationKind.Named -> {
                    val (name) = matchVal
                    when (val tryResult = db.get(name.asStr())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<TimeZone, Error>(tryResult.errValue()) }
                }
                is TimeZoneAnnotationKind.Offset -> {
                    val (offset) = matchVal
                    TimeZone.fixed(offset)
                }
            }
        return Result.Ok<TimeZone, Error>(tz)
    }

    public companion object {
        public fun from(string: String): TimeZoneAnnotation {
            val kind = TimeZoneAnnotationKind.from(string)
            return TimeZoneAnnotation(kind = kind, critical = false)
        }

        public fun from(offset: Offset): TimeZoneAnnotation {
            val kind = TimeZoneAnnotationKind.from(offset)
            return TimeZoneAnnotation(kind = kind, critical = false)
        }
    }
}

/**
 * The kind of time zone found in an [RFC 9557] timestamp, for use with
 * [Pieces].
 *
 * The scope parameter refers to the scope of the time zone
 * name. The scope is static when the time zone annotation is
 * offset or if the name is owned. An owned value can be produced via
 * [TimeZoneAnnotation.intoOwned] when the `alloc` crate feature is
 * enabled.
 *
 * [RFC 9557]: https://www.rfc-editor.org/rfc/rfc9557.html
 */
public sealed class TimeZoneAnnotationKind {
    /**
     * The time zone annotation is a name, usually an IANA time zone
     * identifier. For example, `America / NewYork`.
     */
    public data class Named(public var value: TimeZoneAnnotationName) : TimeZoneAnnotationKind()
    /**
     * The time zone annotation is an offset. For example, `- 05: 00`.
     */
    public data class Offset(public var value: io.github.kotlinmania.jiff.tz.offset.Offset) : TimeZoneAnnotationKind()

    public fun rustEquals(other: TimeZoneAnnotationKind): Boolean = this == other

    public companion object {
        public fun from(string: String): TimeZoneAnnotationKind {
            val name = TimeZoneAnnotationName.from(string)
            return TimeZoneAnnotationKind.Named(name)
        }

        public fun from(offset: io.github.kotlinmania.jiff.tz.offset.Offset): TimeZoneAnnotationKind = TimeZoneAnnotationKind.Offset(offset)
    }
}

/**
 * A time zone annotation parsed from a datetime string.
 *
 * By default, a time zone annotation name borrows its name from the
 * input it was parsed from. When the `alloc` feature is enabled,
 * callers can de-couple the annotation from the parsed input with
 * [TimeZoneAnnotationName.intoOwned].
 *
 * A value of this type is usually found via [Pieces.timeZoneAnnotation],
 * but callers can also construct one via this type's `From<String>` trait
 * implementation if necessary.
 */
public open class TimeZoneAnnotationName(
    public var name: StringCow,
) {
    public open fun clone(): TimeZoneAnnotationName = TimeZoneAnnotationName(name)

    /**
     * Returns the name of this time zone annotation as a string slice.
     *
     * Note that the scope of the string slice returned is tied to the
     * scope of this time zone annotation. This may be shorter than the
     * scope of the string, `n`, in this annotation.
     */
    public open fun asStr(): String = this.name.asStr()

    public companion object {
        public fun from(string: String): TimeZoneAnnotationName = TimeZoneAnnotationName(name = StringCow.from(string))
    }
}
