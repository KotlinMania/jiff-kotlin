// port-lint: source tz/timezone.rs
package io.github.kotlinmania.jiff.tz.timezone

import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.shared.util.arraystr.ArrayStr
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.ambiguous.AmbiguousOffset
import io.github.kotlinmania.jiff.tz.ambiguous.AmbiguousTimestamp
import io.github.kotlinmania.jiff.tz.ambiguous.AmbiguousZoned
import io.github.kotlinmania.jiff.tz.db
import io.github.kotlinmania.jiff.tz.offset.Dst
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.tz.posix.PosixTimeZoneOwned
import io.github.kotlinmania.jiff.tz.system.get
import io.github.kotlinmania.jiff.tz.tzif.Tzif
import io.github.kotlinmania.jiff.tz.tzif.TzifOwned
import io.github.kotlinmania.jiff.tz.tzif.TzifStatic
import io.github.kotlinmania.jiff.util.constant.unwrap
import io.github.kotlinmania.jiff.util.sync.Arc
import io.github.kotlinmania.jiff.util.t.SpanZoneOffset
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.core.clone.clone
import io.github.kotlinmania.rustlang.core.fmt.DebugTuple
import io.github.kotlinmania.rustlang.core.hint.unreachableUnchecked
import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.mem.TypeLayout
import io.github.kotlinmania.rustlang.core.mem.UnresolvedTypeLayout
import io.github.kotlinmania.rustlang.core.mem.alignOf
import io.github.kotlinmania.rustlang.core.mem.constPtrFromRustCast
import io.github.kotlinmania.rustlang.core.mem.transmuteWithLayouts
import io.github.kotlinmania.rustlang.core.num.wrappingSub
import io.github.kotlinmania.rustlang.core.ptr.ConstPtr
import io.github.kotlinmania.rustlang.core.ptr.MutPtr
import io.github.kotlinmania.rustlang.core.ptr.constptr.addr
import io.github.kotlinmania.rustlang.core.ptr.constptr.cast
import io.github.kotlinmania.rustlang.core.ptr.constptr.mapAddr
import io.github.kotlinmania.rustlang.core.ptr.constptr.withAddr
import io.github.kotlinmania.rustlang.core.ptr.constptr.wrappingOffset
import io.github.kotlinmania.rustlang.core.ptr.constptr.wrappingSub
import io.github.kotlinmania.rustlang.core.ptr.mutptr.addr
import io.github.kotlinmania.rustlang.core.ptr.mutptr.cast
import io.github.kotlinmania.rustlang.core.ptr.mutptr.mapAddr
import io.github.kotlinmania.rustlang.core.ptr.mutptr.withAddr
import io.github.kotlinmania.rustlang.core.ptr.mutptr.wrappingOffset
import io.github.kotlinmania.rustlang.core.ptr.mutptr.wrappingSub
import io.github.kotlinmania.rustlang.core.ptr.mutptr.writeBytes
import io.github.kotlinmania.rustlang.core.ptr.writeBytes
import io.github.kotlinmania.rustlang.core.result.Result

/**
 * A representation of a [time zone].
 *
 * A time zone is a set of rules for determining the civil time, via an offset
 * from UTC, in a particular geographic region. In many cases, the offset
 * in a particular time zone can vary over the course of a year through
 * transitions into and out of [daylight saving time].
 *
 * A `TimeZone` can be one of three possible representations:
 *
 * * An identifier from the [IANA Time Zone Database] and the rules associated
 * with that identifier.
 * * A fixed offset where there are never any time zone transitions.
 * * A [POSIX TZ] string that specifies a standard offset and an optional
 * daylight saving time offset along with a rule for when DST is in effect.
 * The rule applies for every year. Since POSIX TZ strings cannot capture the
 * full complexity of time zone rules, they generally should not be used.
 *
 * The most practical and useful representation is an IANA time zone. Namely,
 * it enjoys broad support and its database is regularly updated to reflect
 * real changes in time zone rules throughout the world. On Unix systems,
 * the time zone database is typically found at `/ usr / share / zoneinfo`. For
 * more information on how Jiff interacts with The Time Zone Database, see
 * [`TimeZoneDatabase`](tz.TimeZoneDatabase).
 *
 * In typical usage, users of Jiff shouldn't need to reference a `TimeZone`
 * directly. Instead, there are convenience APIs on datetime types that accept
 * IANA time zone identifiers and do automatic database lookups for you. For
 * example, to convert a timestamp to a zone aware datetime:
 *
 * ```kotlin
 * import jiff.Timestamp
 *
 * val ts = Timestamp.fromSecond(1456789123).getOrElse { return Result.failure(it) }
 * val zdt = ts.inTz("America/NewYork").getOrElse { return Result.failure(it) }
 * check(zdt.toString() == "2016-02-29T18:38:43-05:00[America/NewYork]")
 * ```
 *
 * Or to convert a civil datetime to a zoned datetime corresponding to a
 * precise instant in time:
 *
 * ```kotlin
 * import jiff.civil.date
 *
 * val dt = date(2024, 7, 15).at(21, 27, 0, 0)
 * val zdt = dt.inTz("America/NewYork").getOrElse { return Result.failure(it) }
 * check(zdt.toString() == "2024-07-15T21:27:00-04:00[America/NewYork]")
 * ```
 *
 * Or even converted a zoned datetime from one time zone to another:
 *
 * ```kotlin
 * import jiff.civil.date
 *
 * val dt = date(2024, 7, 15).at(21, 27, 0, 0)
 * val zdt1 = dt.inTz("America/NewYork").getOrElse { return Result.failure(it) }
 * val zdt2 = zdt1.inTz("Israel").getOrElse { return Result.failure(it) }
 * check(zdt2.toString() == "2024-07-16T04:27:00+03:00[Israel]")
 * ```
 *
 * # The system time zone
 *
 * The system time zone can be retrieved via [TimeZone.system]. If it
 * couldn't be detected or if the `tz - system` crate feature is not enabled,
 * then [TimeZone.Utc] is returned. `TimeZone.system` is what's used
 * internally for retrieving the current zoned datetime via [Zoned.now].
 *
 * While there is no platform independent way to detect your system's
 * "default" time zone, Jiff employs best-effort heuristics to determine it.
 * (For example, by examining `/ etc / localtime` on Unix systems.) When the
 * heuristics fail, Jiff will emit a `WARN` level log. It can be viewed by
 * installing a `log` compatible logger, such as [envLogger].
 *
 * # Custom time zones
 *
 * At present, Jiff doesn't provide any APIs for manually constructing a
 * custom time zone. However, [TimeZone.tzif] is provided for reading
 * any valid TZif formatted data, as specified by [RFC 8536]. This provides
 * an interoperable way of utilizing custom time zone rules.
 *
 * # A `TimeZone` is immutable
 *
 * Once a `TimeZone` is created, it is immutable. That is, its underlying
 * time zone transition rules will never change. This is true for system time
 * zones or even if the IANA Time Zone Database it was loaded from changes on
 * disk. The only way such changes can be observed is by re-requesting the
 * `TimeZone` from a `TimeZoneDatabase`. (Or, in the case of the system time
 * zone, by calling `TimeZone.system`.)
 *
 * # A `TimeZone` is cheap to clone
 *
 * A `TimeZone` can be cheaply cloned. It uses automic reference counting
 * internally. When `alloc` is disabled, cloning a `TimeZone` is still cheap
 * because POSIX time zones and TZif time zones are unsupported. Therefore,
 * cloning a time zone does a deep copy (since automic reference counting is
 * not available), but the data being copied is small.
 *
 * # Time zone equality
 *
 * `TimeZone` provides an imperfect notion of equality. That is, when two time
 * zones are equal, then it is guaranteed for them to have the same rules.
 * However, two time zones may compare unequal and yet still have the same
 * rules.
 *
 * The equality semantics are as follows:
 *
 * * Two fixed offset time zones are equal when their offsets are equal.
 * * Two POSIX time zones are equal when their original rule strings are
 * byte-for-byte identical.
 * * Two IANA time zones are equal when their identifiers are equal _and_
 * checksums of their rules are equal.
 * * In all other cases, time zones are unequal.
 *
 * Time zone equality is, for example, used in APIs like [Zoned.since]
 * when asking for spans with calendar units. Namely, since days can be of
 * different lengths in different time zones, `Zoned.since` will return an
 * error when the two zoned datetimes are in different time zones and when
 * the caller requests units greater than hours.
 *
 * # Dealing with ambiguity
 *
 * The principal job of a `TimeZone` is to provide two different
 * transformations:
 *
 * * A conversion from a [Timestamp] to a civil time (also known as local,
 * naive or plain time). This conversion is always unambiguous. That is,
 * there is always precisely one representation of civil time for any
 * particular instant in time for a particular time zone.
 * * A conversion from a [`civil.DateTime`](civil.DateTime) to an
 * instant in time. This conversion is sometimes ambiguous in that a civil
 * time might have either never appear on the clocks in a particular
 * time zone (a gap), or in that the civil time may have been repeated on the
 * clocks in a particular time zone (a fold). Typically, a transition to
 * daylight saving time is a gap, while a transition out of daylight saving
 * time is a fold.
 *
 * The timestamp-to-civil time conversion is done via
 * [TimeZone.toDatetime], or its lower level counterpart,
 * [TimeZone.toOffset]. The civil time-to-timestamp conversion is done
 * via one of the following routines:
 *
 * * [TimeZone.toZoned] conveniently returns a [Zoned] and automatically
 * uses the
 * [`Disambiguation.Compatible`](tz.Disambiguation.Compatible)
 * strategy if the given civil datetime is ambiguous in the time zone.
 * * [TimeZone.toAmbiguousZoned] returns a potentially ambiguous
 * zoned datetime, [AmbiguousZoned], and provides fine-grained control over
 * how to resolve ambiguity, if it occurs.
 * * [TimeZone.toTimestamp] is like `TimeZone.toZoned`, but returns
 * a [Timestamp] instead.
 * * [TimeZone.toAmbiguousTimestamp] is like
 * `TimeZone.toAmbiguousZoned`, but returns an [AmbiguousTimestamp]
 * instead.
 *
 * Here is an example where we explore the different disambiguation strategies
 * for a fold in time, where in this case, the 1 o'clock hour is repeated:
 *
 * ```kotlin
 * import jiff.civil.date
 * import jiff.tz.TimeZone
 *
 * val tz = TimeZone.get("America/NewYork").getOrElse { return Result.failure(it) }
 * val dt = date(2024, 11, 3).at(1, 30, 0, 0)
 * // It's ambiguous, so asking for an unambiguous instant presents an error!
 * check(tz.toAmbiguousZoned(dt).unambiguous().isErr())
 * // Gives you the earlier time in a fold, i.e., before DST ends:
 * check(tz.toAmbiguousZoned(dt).earlier().getOrElse { return Result.failure(it) }.toString() == "2024-11-03T01:30:00-04:00[America/NewYork]")
 * // Gives you the later time in a fold, i.e., after DST ends.
 * // Notice the offset change from the previous example!
 * check(tz.toAmbiguousZoned(dt).later().getOrElse { return Result.failure(it) }.toString() == "2024-11-03T01:30:00-05:00[America/NewYork]")
 * // "Just give me something reasonable"
 * check(tz.toAmbiguousZoned(dt).compatible().getOrElse { return Result.failure(it) }.toString() == "2024-11-03T01:30:00-04:00[America/NewYork]")
 * ```
 *
 * # Serde integration
 *
 * At present, a `TimeZone` does not implement Serde's `Serialize` or
 * `Deserialize` traits directly. Nor does it implement `std.fmt.Display`
 * or `std.String.FromStr`. The reason for this is that it's not totally
 * clear if there is one single obvious behavior. Moreover, some `TimeZone`
 * values do not have an obvious succinct serialized representation. (For
 * example, when `/ etc / localtime` on a Unix system is your system's time zone,
 * and it isn't a symlink to a TZif file in `/ usr / share / zoneinfo`. In which
 * case, an IANA time zone identifier cannot easily be deduced by Jiff.)
 *
 * Instead, Jiff offers helpers for use with Serde's [`with` attribute] via
 * the [`fmt.serde`](fmt.serde) module:
 *
 * ```kotlin
 * import jiff.tz.TimeZone
 *
 * open class Record(
 *     @serde(with = "jiff.fmt.serde.tz.optional")
 *     public var tz: TimeZone?,
 * )
 * val json = "{\"tz\":\"America/Nuuk\"}"
 * val got: Record = fromStr(json).getOrElse { return Result.failure(it) }
 * check(got.tz == TimeZone.get("America/Nuuk").getOrElse { return Result.failure(it) })
 * check(toString(got).getOrElse { return Result.failure(it) } == json)
 * ```
 *
 * Alternatively, you may use the
 * [`fmt.temporal.DateTimeParser.parseTimeZone`](fmt.temporal.DateTimeParser.parseTimeZone)
 * or
 * [`fmt.temporal.DateTimePrinter.printTimeZone`](fmt.temporal.DateTimePrinter.printTimeZone)
 * routines to parse or print `TimeZone` values without using Serde.
 *
 * [time zone]: https://en.wikipedia.org/wiki/TimeZone
 * [daylight saving time]: https://en.wikipedia.org/wiki/DaylightSavingTime
 * [IANA Time Zone Database]: https://en.wikipedia.org/wiki/TzDatabase
 * [POSIX TZ]: https://pubs.opengroup.org/onlinepubs/9699919799/basedefs/V1Chap08.html
 * [envLogger]: https://docs.rs/envLogger
 * [RFC 8536]: https://datatracker.ietf.org/doc/html/rfc8536
 * [`with` attribute]: https://serde.rs/field-attrs.html#with
 */
public open class TimeZone(
    public var repr: Repr,
) {
    public open fun clone(): TimeZone = TimeZone(repr)

    public open fun diagnosticName(): DiagnosticName = DiagnosticName(this)

    /**
     * Returns true if and only if this `TimeZone` can be succinctly
     * serialized.
     *
     * Basically, this is only `false` when this `TimeZone` was created from
     * a `/ etc / localtime` for which a valid IANA time zone identifier could
     * not be extracted.
     */
    public open fun hasSuccinctSerialization(): Boolean = each(this.repr, UTC, true, UNKNOWN, true, FIXED, offset, true, STATIC_TZIF, tzif, tzif, name, isSome, ARC_TZIF, tzif, tzif, name, isSome, ARC_POSIX, posix, true)

    /**
     * When this time zone was loaded from an IANA time zone database entry,
     * then this returns the canonicalized name for that time zone.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.tz.TimeZone
     *
     * val tz = TimeZone.get("america/NEW_YORK").getOrElse { return Result.failure(it) }
     * check(tz.ianaName() == "America/NewYork")
     * ```
     */
    public open fun ianaName(): String? = each(this.repr, UTC, Some, "UTC", UNKNOWN, None, FIXED, offset, None, STATIC_TZIF, tzif, tzif, name, ARC_TZIF, tzif, tzif, name, ARC_POSIX, posix, None)

    /**
     * Returns true if and only if this time zone is unknown.
     *
     * This has the special internal identifier of `Etc / Unknown`, and this
     * is what will be used when converting a `Zoned` to a string.
     *
     * Note that while `Etc / Unknown` looks like an IANA time zone identifier,
     * it is specifically and explicitly not one. It is reserved and is
     * guaranteed to never be an IANA time zone identifier.
     *
     * An unknown time zone can be created via [TimeZone.unknown]. It is
     * also returned by [TimeZone.system] when a system configured time
     * zone could not be found.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.tz.TimeZone
     *
     * val tz = TimeZone.unknown()
     * check(tz.ianaName() == null)
     * check(tz.isUnknown())
     * ```
     */
    public open fun isUnknown(): Boolean = this.repr.isUnknown()

    /**
     * When this time zone is a POSIX time zone, return it.
     *
     * This doesn't attempt to convert other time zones that are representable
     * as POSIX time zones to POSIX time zones (e.g., fixed offset time
     * zones). Instead, this only returns something when the actual
     * representation of the time zone is a POSIX time zone.
     */
    public open fun posixTz(): PosixTimeZoneOwned? = each(this.repr, UTC, None, UNKNOWN, None, FIXED, offset, None, STATIC_TZIF, tzif, None, ARC_TZIF, tzif, None, ARC_POSIX, posix, Some, posix)

    /**
     * Returns the civil datetime corresponding to the given timestamp in this
     * time zone.
     *
     * This operation is always unambiguous. That is, for any instant in time
     * supported by Jiff (that is, a `Timestamp`), there is always precisely
     * one civil datetime corresponding to that instant.
     *
     * Note that this is considered a lower level routine. Consider working
     * with zoned datetimes instead, and use [Zoned.datetime] to get its
     * civil time if necessary.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.Timestamp
     * import jiff.tz.TimeZone
     *
     * val tz = TimeZone.get("Europe/Rome").getOrElse { return Result.failure(it) }
     * check(tz.toDatetime(Timestamp.UNIX_EPOCH).toString() == "1970-01-01T01:00:00")
     * ```
     *
     * As mentioned above, consider using `Zoned` instead:
     *
     * ```kotlin
     * import jiff.Timestamp
     * import jiff.tz.TimeZone
     *
     * val zdt = Timestamp.UNIX_EPOCH.inTz("Europe/Rome").getOrElse { return Result.failure(it) }
     * check(zdt.datetime().toString() == "1970-01-01T01:00:00")
     * ```
     */
    public open fun toDatetime(timestamp: Timestamp): DateTime = this.toOffset(timestamp).toDatetime(timestamp)

    /**
     * Returns the offset corresponding to the given timestamp in this time
     * zone.
     *
     * This operation is always unambiguous. That is, for any instant in time
     * supported by Jiff (that is, a `Timestamp`), there is always precisely
     * one offset corresponding to that instant.
     *
     * Given an offset, one can use APIs like [Offset.toDatetime] to
     * create a civil datetime from a timestamp.
     *
     * This also returns whether this timestamp is considered to be in
     * "daylight saving time," as well as the abbreviation for the time zone
     * at this time.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.Timestamp
     * import jiff.tz
     * import jiff.tz.Dst
     * import jiff.tz.TimeZone
     *
     * val tz = TimeZone.get("America/NewYork").getOrElse { return Result.failure(it) }
     * // A timestamp in DST in New York.
     * val ts = Timestamp.fromSecond(1720493204).getOrElse { return Result.failure(it) }
     * val offset = tz.toOffset(ts)
     * check(offset == tz.offset(-4))
     * check(offset.toDatetime(ts).toString() == "2024-07-08T22:46:44")
     * // A timestamp *not* in DST in New York.
     * val ts1 = Timestamp.fromSecond(1704941204).getOrElse { return Result.failure(it) }
     * val offset1 = tz.toOffset(ts1)
     * check(offset1 == tz.offset(-5))
     * check(offset1.toDatetime(ts1).toString() == "2024-01-10T21:46:44")
     * ```
     */
    public open fun toOffset(timestamp: Timestamp): Offset = each(this.repr, UTC, Offset, UTC, UNKNOWN, Offset, UTC, FIXED, offset, offset, STATIC_TZIF, tzif, tzif, toOffset, timestamp, ARC_TZIF, tzif, tzif, toOffset, timestamp, ARC_POSIX, posix, posix, toOffset, timestamp)

    /**
     * Returns the offset information corresponding to the given timestamp in
     * this time zone. This includes the offset along with daylight saving
     * time status and a time zone abbreviation.
     *
     * This is like [TimeZone.toOffset], but returns the aforementioned
     * extra data in addition to the offset. This data may, in some cases, be
     * more expensive to compute.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.Timestamp
     * import jiff.tz
     * import jiff.tz.Dst
     * import jiff.tz.TimeZone
     *
     * val tz = TimeZone.get("America/NewYork").getOrElse { return Result.failure(it) }
     * // A timestamp in DST in New York.
     * val ts = Timestamp.fromSecond(1720493204).getOrElse { return Result.failure(it) }
     * val info = tz.toOffsetInfo(ts)
     * check(info.offset() == tz.offset(-4))
     * check(info.dst() == Dst.Yes)
     * check(info.abbreviation() == "EDT")
     * check(info.offset().toDatetime(ts).toString() == "2024-07-08T22:46:44")
     * // A timestamp *not* in DST in New York.
     * val ts1 = Timestamp.fromSecond(1704941204).getOrElse { return Result.failure(it) }
     * val info1 = tz.toOffsetInfo(ts1)
     * check(info1.offset() == tz.offset(-5))
     * check(info1.dst() == Dst.No)
     * check(info1.abbreviation() == "EST")
     * check(info1.offset().toDatetime(ts1).toString() == "2024-01-10T21:46:44")
     * ```
     */
    public open fun toOffsetInfo(timestamp: Timestamp): TimeZoneOffsetInfo = each(this.repr, UTC, TimeZoneOffsetInfo, offset, Offset, UTC, dst, Dst, No, abbreviation, TimeZoneAbbreviation, Borrowed, "UTC", UNKNOWN, TimeZoneOffsetInfo, offset, Offset, UTC, dst, Dst, No, abbreviation, TimeZoneAbbreviation, Borrowed, "UTC", FIXED, offset, abbreviation, TimeZoneAbbreviation, Owned, offset, toArrayStr, TimeZoneOffsetInfo, offset, dst, Dst, No, abbreviation, STATIC_TZIF, tzif, tzif, toOffsetInfo, timestamp, ARC_TZIF, tzif, tzif, toOffsetInfo, timestamp, ARC_POSIX, posix, posix, toOffsetInfo, timestamp)

    /**
     * If this time zone is a fixed offset, then this returns the offset.
     * If this time zone is not a fixed offset, then an error is returned.
     *
     * If you just need an offset for a given timestamp, then you can use
     * [TimeZone.toOffset]. Or, if you need an offset for a civil
     * datetime, then you can use [TimeZone.toAmbiguousTimestamp] or
     * [TimeZone.toAmbiguousZoned], although the result may be ambiguous.
     *
     * Generally, this routine is useful when you need to know whether the
     * time zone is fixed, and you want to get the offset without having to
     * specify a timestamp. This is sometimes required for interoperating with
     * other datetime systems that need to distinguish between time zones that
     * are fixed and time zones that are based on rules such as those found in
     * the IANA time zone database.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.tz.Offset
     * import jiff.tz.TimeZone
     * import jiff.tz.offset
     *
     * val tz = TimeZone.get("America/NewYork").getOrElse { return Result.failure(it) }
     * // A named time zone is not a fixed offset
     * // and so cannot be converted to an offset
     * // without a timestamp or civil datetime.
     * check(tz.toFixedOffset().unwrapErr().toString() == "cannot convert non-fixed IANA time zone to offset without timestamp or civil datetime")
     * val tz1 = TimeZone.UTC
     * // UTC is a fixed offset and so can be converted
     * // without a timestamp.
     * check(tz1.toFixedOffset().getOrElse { return Result.failure(it) } == Offset.UTC)
     * // And of course, creating a time zone from a
     * // fixed offset results in a fixed offset time
     * // zone too:
     * val tz2 = TimeZone.fixed(offset(-10))
     * check(tz2.toFixedOffset().getOrElse { return Result.failure(it) } == offset(-10))
     * ```
     */
    public open fun toFixedOffset(): Result<Offset, Error> {
        val mkerr =
            {
                err("cannot convert non-fixed {kind} time zone to offset without timestamp or civil datetime", kind = this.kindDescription())
            }
        return each(this.repr, UTC, Ok, Offset, UTC, UNKNOWN, Ok, Offset, UTC, FIXED, offset, Ok, offset, STATIC_TZIF, tzif, Err, mkerr, ARC_TZIF, tzif, Err, mkerr, ARC_POSIX, posix, Err, mkerr)
    }

    /**
     * Converts a civil datetime to a [Zoned] in this time zone.
     *
     * The given civil datetime may be ambiguous in this time zone. A civil
     * datetime is ambiguous when either of the following occurs:
     *
     * * When the civil datetime falls into a "gap." That is, when there is a
     * jump forward in time where a span of time does not appear on the clocks
     * in this time zone. This _typically_ manifests as a 1 hour jump forward
     * into daylight saving time.
     * * When the civil datetime falls into a "fold." That is, when there is
     * a jump backward in time where a span of time is _repeated_ on the
     * clocks in this time zone. This _typically_ manifests as a 1 hour jump
     * backward out of daylight saving time.
     *
     * This routine automatically resolves both of the above ambiguities via
     * the
     * [`Disambiguation.Compatible`](tz.Disambiguation.Compatible)
     * strategy. That in, the case of a gap, the time after the gap is used.
     * In the case of a fold, the first repetition of the clock time is used.
     *
     * # Example
     *
     * This example shows how disambiguation works:
     *
     * ```kotlin
     * import jiff.civil.date
     * import jiff.tz.TimeZone
     *
     * val tz = TimeZone.get("America/NewYork").getOrElse { return Result.failure(it) }
     * // This demonstrates disambiguation behavior for a gap.
     * val zdt = tz.toZoned(date(2024, 3, 10).at(2, 30, 0, 0)).getOrElse { return Result.failure(it) }
     * check(zdt.toString() == "2024-03-10T03:30:00-04:00[America/NewYork]")
     * // This demonstrates disambiguation behavior for a fold.
     * // Notice the offset: the -04 corresponds to the time while
     * // still in DST. The second repetition of the 1 o'clock hour
     * // occurs outside of DST, in "standard" time, with the offset -5.
     * val zdt1 = tz.toZoned(date(2024, 11, 3).at(1, 30, 0, 0)).getOrElse { return Result.failure(it) }
     * check(zdt1.toString() == "2024-11-03T01:30:00-04:00[America/NewYork]")
     * ```
     */
    public open fun toZoned(dt: DateTime): Result<Zoned, Error> = this.toAmbiguousZoned(dt).compatible()

    /**
     * Converts a civil datetime to a possibly ambiguous zoned datetime in
     * this time zone.
     *
     * The given civil datetime may be ambiguous in this time zone. A civil
     * datetime is ambiguous when either of the following occurs:
     *
     * * When the civil datetime falls into a "gap." That is, when there is a
     * jump forward in time where a span of time does not appear on the clocks
     * in this time zone. This _typically_ manifests as a 1 hour jump forward
     * into daylight saving time.
     * * When the civil datetime falls into a "fold." That is, when there is
     * a jump backward in time where a span of time is _repeated_ on the
     * clocks in this time zone. This _typically_ manifests as a 1 hour jump
     * backward out of daylight saving time.
     *
     * Unlike [TimeZone.toZoned], this method does not do any automatic
     * disambiguation. Instead, callers are expected to use the methods on
     * [AmbiguousZoned] to resolve any ambiguity, if it occurs.
     *
     * # Example
     *
     * This example shows how to return an error when the civil datetime given
     * is ambiguous:
     *
     * ```kotlin
     * import jiff.civil.date
     * import jiff.tz.TimeZone
     *
     * val tz = TimeZone.get("America/NewYork").getOrElse { return Result.failure(it) }
     * // This is not ambiguous:
     * val dt = date(2024, 3, 10).at(1, 0, 0, 0)
     * check(tz.toAmbiguousZoned(dt).unambiguous().getOrElse { return Result.failure(it) }.toString() == "2024-03-10T01:00:00-05:00[America/NewYork]")
     * // But this is a gap, and thus ambiguous! So an error is returned.
     * val dt1 = date(2024, 3, 10).at(2, 0, 0, 0)
     * check(tz.toAmbiguousZoned(dt1).unambiguous().isErr())
     * // And so is this, because it's a fold.
     * val dt2 = date(2024, 11, 3).at(1, 0, 0, 0)
     * check(tz.toAmbiguousZoned(dt2).unambiguous().isErr())
     * ```
     */
    public open fun toAmbiguousZoned(dt: DateTime): AmbiguousZoned = this.clone().intoAmbiguousZoned(dt)

    /**
     * Converts a civil datetime to a possibly ambiguous zoned datetime in
     * this time zone, and does so by assuming ownership of this `TimeZone`.
     *
     * This is identical to [TimeZone.toAmbiguousZoned], but it avoids
     * a `TimeZone.clone()` call. (Which are cheap, but not completely free.)
     *
     * # Example
     *
     * This example shows how to create a `Zoned` value from a `TimeZone`
     * and a `DateTime` without cloning the `TimeZone`:
     *
     * ```kotlin
     * import jiff.civil.date
     * import jiff.tz.TimeZone
     *
     * val tz = TimeZone.get("America/NewYork").getOrElse { return Result.failure(it) }
     * val dt = date(2024, 3, 10).at(1, 0, 0, 0)
     * check(tz.intoAmbiguousZoned(dt).unambiguous().getOrElse { return Result.failure(it) }.toString() == "2024-03-10T01:00:00-05:00[America/NewYork]")
     * ```
     */
    public open fun intoAmbiguousZoned(dt: DateTime): AmbiguousZoned = this.toAmbiguousTimestamp(dt).intoAmbiguousZoned(this)

    /**
     * Converts a civil datetime to a [Timestamp] in this time zone.
     *
     * The given civil datetime may be ambiguous in this time zone. A civil
     * datetime is ambiguous when either of the following occurs:
     *
     * * When the civil datetime falls into a "gap." That is, when there is a
     * jump forward in time where a span of time does not appear on the clocks
     * in this time zone. This _typically_ manifests as a 1 hour jump forward
     * into daylight saving time.
     * * When the civil datetime falls into a "fold." That is, when there is
     * a jump backward in time where a span of time is _repeated_ on the
     * clocks in this time zone. This _typically_ manifests as a 1 hour jump
     * backward out of daylight saving time.
     *
     * This routine automatically resolves both of the above ambiguities via
     * the
     * [`Disambiguation.Compatible`](tz.Disambiguation.Compatible)
     * strategy. That in, the case of a gap, the time after the gap is used.
     * In the case of a fold, the first repetition of the clock time is used.
     *
     * This routine is identical to [TimeZone.toZoned], except it returns
     * a `Timestamp` instead of a zoned datetime. The benefit of this
     * method is that it never requires cloning or consuming ownership of a
     * `TimeZone`, and it doesn't require construction of `Zoned` which has
     * a small but non-zero cost. (This is partially because a `Zoned` value
     * contains a `TimeZone`, but of course, a `Timestamp` does not.)
     *
     * # Example
     *
     * This example shows how disambiguation works:
     *
     * ```kotlin
     * import jiff.civil.date
     * import jiff.tz.TimeZone
     *
     * val tz = TimeZone.get("America/NewYork").getOrElse { return Result.failure(it) }
     * // This demonstrates disambiguation behavior for a gap.
     * val ts = tz.toTimestamp(date(2024, 3, 10).at(2, 30, 0, 0)).getOrElse { return Result.failure(it) }
     * check(ts.toString() == "2024-03-10T07:30:00Z")
     * // This demonstrates disambiguation behavior for a fold.
     * // Notice the offset: the -04 corresponds to the time while
     * // still in DST. The second repetition of the 1 o'clock hour
     * // occurs outside of DST, in "standard" time, with the offset -5.
     * val ts1 = tz.toTimestamp(date(2024, 11, 3).at(1, 30, 0, 0)).getOrElse { return Result.failure(it) }
     * check(ts1.toString() == "2024-11-03T05:30:00Z")
     * ```
     */
    public open fun toTimestamp(dt: DateTime): Result<Timestamp, Error> = this.toAmbiguousTimestamp(dt).compatible()

    /**
     * Converts a civil datetime to a possibly ambiguous timestamp in
     * this time zone.
     *
     * The given civil datetime may be ambiguous in this time zone. A civil
     * datetime is ambiguous when either of the following occurs:
     *
     * * When the civil datetime falls into a "gap." That is, when there is a
     * jump forward in time where a span of time does not appear on the clocks
     * in this time zone. This _typically_ manifests as a 1 hour jump forward
     * into daylight saving time.
     * * When the civil datetime falls into a "fold." That is, when there is
     * a jump backward in time where a span of time is _repeated_ on the
     * clocks in this time zone. This _typically_ manifests as a 1 hour jump
     * backward out of daylight saving time.
     *
     * Unlike [TimeZone.toTimestamp], this method does not do any
     * automatic disambiguation. Instead, callers are expected to use the
     * methods on [AmbiguousTimestamp] to resolve any ambiguity, if it
     * occurs.
     *
     * This routine is identical to [TimeZone.toAmbiguousZoned], except
     * it returns an `AmbiguousTimestamp` instead of a `AmbiguousZoned`. The
     * benefit of this method is that it never requires cloning or consuming
     * ownership of a `TimeZone`, and it doesn't require construction of
     * `Zoned` which has a small but non-zero cost. (This is partially because
     * a `Zoned` value contains a `TimeZone`, but of course, a `Timestamp`
     * does not.)
     *
     * # Example
     *
     * This example shows how to return an error when the civil datetime given
     * is ambiguous:
     *
     * ```kotlin
     * import jiff.civil.date
     * import jiff.tz.TimeZone
     *
     * val tz = TimeZone.get("America/NewYork").getOrElse { return Result.failure(it) }
     * // This is not ambiguous:
     * val dt = date(2024, 3, 10).at(1, 0, 0, 0)
     * check(tz.toAmbiguousTimestamp(dt).unambiguous().getOrElse { return Result.failure(it) }.toString() == "2024-03-10T06:00:00Z")
     * // But this is a gap, and thus ambiguous! So an error is returned.
     * val dt1 = date(2024, 3, 10).at(2, 0, 0, 0)
     * check(tz.toAmbiguousTimestamp(dt1).unambiguous().isErr())
     * // And so is this, because it's a fold.
     * val dt2 = date(2024, 11, 3).at(1, 0, 0, 0)
     * check(tz.toAmbiguousTimestamp(dt2).unambiguous().isErr())
     * ```
     */
    public open fun toAmbiguousTimestamp(dt: DateTime): AmbiguousTimestamp {
        val ambiguousKind = each(this.repr, UTC, AmbiguousOffset, Unambiguous, offset, Offset, UTC, UNKNOWN, AmbiguousOffset, Unambiguous, offset, Offset, UTC, FIXED, offset, AmbiguousOffset, Unambiguous, offset, STATIC_TZIF, tzif, tzif, toAmbiguousKind, dt, ARC_TZIF, tzif, tzif, toAmbiguousKind, dt, ARC_POSIX, posix, posix, toAmbiguousKind, dt)
        return AmbiguousTimestamp.new(dt, ambiguousKind)
    }

    /**
     * Returns an iterator of time zone transitions preceding the given
     * timestamp. The iterator returned yields [TimeZoneTransition]
     * elements.
     *
     * The order of the iterator returned moves backward through time. If
     * there is a previous transition, then the timestamp of that transition
     * is guaranteed to be strictly less than the timestamp given.
     *
     * This is a low level API that you generally shouldn't need. It's
     * useful in cases where you need to know something about the specific
     * instants at which time zone transitions occur. For example, an embedded
     * device might need to be explicitly programmed with daylight saving
     * time transitions. APIs like this enable callers to explore those
     * transitions.
     *
     * A time zone transition refers to a specific point in time when the
     * offset from UTC for a particular geographical region changes. This
     * is usually a result of daylight saving time, but it can also occur
     * when a geographic region changes its permanent offset from UTC.
     *
     * The iterator returned is not guaranteed to yield any elements. For
     * example, this occurs with a fixed offset time zone. Logically, it
     * would also be possible for the iterator to be infinite, except that
     * eventually the timestamp would overflow Jiff's minimum timestamp
     * value, at which point, iteration stops.
     *
     * # Example: time since the previous transition
     *
     * This example shows how much time has passed since the previous time
     * zone transition:
     *
     * ```kotlin
     * import jiff.Unit
     * import jiff.Zoned
     *
     * val now: Zoned = "2024-12-31 18:25-05[US/Eastern]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
     * val trans = now.timeZone().preceding(now.timestamp()).next()!!
     * val prevAt = trans.timestamp().toZoned(now.timeZone().clone())
     * val span = now.since(Pair(Unit.Year, prevAt)).getOrElse { return Result.failure(it) }
     * check("$span" == "1mo 27d 17h 25m")
     * ```
     *
     * # Example: show the 5 previous time zone transitions
     *
     * This shows how to find the 5 preceding time zone transitions (from a
     * particular datetime) for a particular time zone:
     *
     * ```kotlin
     * import jiff.Zoned
     * import jiff.tz.offset
     *
     * val now: Zoned = "2024-12-31 18:25-05[US/Eastern]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
     * val transitions = now.timeZone().preceding(now.timestamp()).take(5)?.let({ t -> Triple(t.timestamp().toZoned(now.timeZone().clone()), t.offset(), t.abbreviation().toString()) }).collect<Vec>()
     * check(transitions == mutableListOf(Triple("2024-11-03 01:00-05[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-5), "EST".toString()), Triple("2024-03-10 03:00-04[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-4), "EDT".toString()), Triple("2023-11-05 01:00-05[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-5), "EST".toString()), Triple("2023-03-12 03:00-04[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-4), "EDT".toString()), Triple("2022-11-06 01:00-05[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-5), "EST".toString())))
     * ```
     */
    public open fun preceding(timestamp: Timestamp): TimeZonePrecedingTransitions = TimeZonePrecedingTransitions(tz = this, cur = timestamp)

    /**
     * Returns an iterator of time zone transitions following the given
     * timestamp. The iterator returned yields [TimeZoneTransition]
     * elements.
     *
     * The order of the iterator returned moves forward through time. If
     * there is a following transition, then the timestamp of that transition
     * is guaranteed to be strictly greater than the timestamp given.
     *
     * This is a low level API that you generally shouldn't need. It's
     * useful in cases where you need to know something about the specific
     * instants at which time zone transitions occur. For example, an embedded
     * device might need to be explicitly programmed with daylight saving
     * time transitions. APIs like this enable callers to explore those
     * transitions.
     *
     * A time zone transition refers to a specific point in time when the
     * offset from UTC for a particular geographical region changes. This
     * is usually a result of daylight saving time, but it can also occur
     * when a geographic region changes its permanent offset from UTC.
     *
     * The iterator returned is not guaranteed to yield any elements. For
     * example, this occurs with a fixed offset time zone. Logically, it
     * would also be possible for the iterator to be infinite, except that
     * eventually the timestamp would overflow Jiff's maximum timestamp
     * value, at which point, iteration stops.
     *
     * # Example: time until the next transition
     *
     * This example shows how much time is left until the next time zone
     * transition:
     *
     * ```kotlin
     * import jiff.Unit
     * import jiff.Zoned
     *
     * val now: Zoned = "2024-12-31 18:25-05[US/Eastern]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
     * val trans = now.timeZone().following(now.timestamp()).next()!!
     * val nextAt = trans.timestamp().toZoned(now.timeZone().clone())
     * val span = now.until(Pair(Unit.Year, nextAt)).getOrElse { return Result.failure(it) }
     * check("$span" == "2mo 8d 7h 35m")
     * ```
     *
     * # Example: show the 5 next time zone transitions
     *
     * This shows how to find the 5 following time zone transitions (from a
     * particular datetime) for a particular time zone:
     *
     * ```kotlin
     * import jiff.Zoned
     * import jiff.tz.offset
     *
     * val now: Zoned = "2024-12-31 18:25-05[US/Eastern]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
     * val transitions = now.timeZone().following(now.timestamp()).take(5)?.let({ t -> Triple(t.timestamp().toZoned(now.timeZone().clone()), t.offset(), t.abbreviation().toString()) }).collect<Vec>()
     * check(transitions == mutableListOf(Triple("2025-03-09 03:00-04[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-4), "EDT".toString()), Triple("2025-11-02 01:00-05[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-5), "EST".toString()), Triple("2026-03-08 03:00-04[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-4), "EDT".toString()), Triple("2026-11-01 01:00-05[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-5), "EST".toString()), Triple("2027-03-14 03:00-04[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-4), "EDT".toString())))
     * ```
     */
    public open fun following(timestamp: Timestamp): TimeZoneFollowingTransitions = TimeZoneFollowingTransitions(tz = this, cur = timestamp)

    /**
     * Used by the "preceding transitions" iterator.
     */
    public open fun previousTransition(timestamp: Timestamp): TimeZoneTransition? = each(this.repr, UTC, None, UNKNOWN, None, FIXED, offset, None, STATIC_TZIF, tzif, tzif, previousTransition, timestamp, ARC_TZIF, tzif, tzif, previousTransition, timestamp, ARC_POSIX, posix, posix, previousTransition, timestamp)

    /**
     * Used by the "following transitions" iterator.
     */
    public open fun nextTransition(timestamp: Timestamp): TimeZoneTransition? = each(this.repr, UTC, None, UNKNOWN, None, FIXED, offset, None, STATIC_TZIF, tzif, tzif, nextTransition, timestamp, ARC_TZIF, tzif, tzif, nextTransition, timestamp, ARC_POSIX, posix, posix, nextTransition, timestamp)

    /**
     * Returns a short description about the kind of this time zone.
     *
     * This is useful in error messages.
     */
    public open fun kindDescription(): String = each(this.repr, UTC, "UTC", UNKNOWN, "Etc/Unknown", FIXED, offset, "fixed", STATIC_TZIF, tzif, "IANA", ARC_TZIF, tzif, "IANA", ARC_POSIX, posix, "POSIX")

    // Exposed APIs for Jiff's time zone proc macro.
    //
    // These are NOT part of Jiff's public API. There are *zero* semver guarantees
    // for them.

    /**
     * Returns a dumb copy of this `TimeZone`.
     *
     * # Safety
     *
     * Callers must ensure that this time zone is UTC, unknown, a fixed
     * offset or created with `TimeZone.__internal_from_tzif`.
     *
     * Namely, this specifically does not increment the ref count for
     * the `Arc` pointers when the tag is `ARC_TZIF` or `ARC_POSIX`.
     * This means that incorrect usage of this routine can lead to
     * use-after-free.
     */
    public open fun copy(): TimeZone {
        // SAFETY: Requirements are forwarded to the caller.
        return TimeZone(repr = this.repr.copy())
    }

    public open fun fmt(f: StringBuilder) {
        DebugTuple(f, "TimeZone").field(this.repr).finish()
    }

    public companion object {
        public fun typeLayout(): TypeLayout<TimeZone> =
            object : TypeLayout<TimeZone> {
                override val alignBytes: Long = 8L
                override val sizeBytes: Long = 8L
                override fun readNative(addr: Long): TimeZone =
                    TimeZone(
                        (Repr.typeLayout()).readNative(addr),
                    )
                override fun writeNative(addr: Long, value: TimeZone) {
                    (Repr.typeLayout()).writeNative(addr, value.repr)
                }
                override fun readBytes(buf: ByteArray, offset: Int): TimeZone =
                    TimeZone(
                        (Repr.typeLayout()).readBytes(buf, offset),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: TimeZone) {
                    (Repr.typeLayout()).writeBytes(buf, offset, value.repr)
                }
            }

        /**
         * The UTC time zone.
         *
         * The offset of this time is `0` and never has any transitions.
         */
        public val UTC: TimeZone = TimeZone(repr = Repr.utc())

        /**
         * Returns the system configured time zone, if available.
         *
         * Detection of a system's default time zone is generally heuristic
         * based and platform specific.
         *
         * If callers need to know whether discovery of the system time zone
         * failed, then use [TimeZone.trySystem].
         *
         * # Fallback behavior
         *
         * If the system's default time zone could not be determined, or if
         * the `tz - system` crate feature is not enabled, then this returns
         * [TimeZone.unknown]. A `WARN` level log will also be emitted with
         * a message explaining why time zone detection failed. The fallback to
         * an unknown time zone is a practical trade-off, is what most other
         * systems tend to do and is also recommended by [relevant standards such
         * as freedesktop.org][freedesktop-org-localtime].
         *
         * An unknown time zone _behaves_ like [TimeZone.Utc], but will
         * print as `Etc / Unknown` when converting a `Zoned` to a string.
         *
         * If you would instead like to fall back to UTC instead
         * of the special "unknown" time zone, then you can do
         * `TimeZone.trySystem().unwrapOr(TimeZone.UTC)`.
         *
         * # Platform behavior
         *
         * This section is a "best effort" explanation of how the time zone is
         * detected on supported platforms. The behavior is subject to change.
         *
         * On all platforms, the `TZ` environment variable overrides any other
         * heuristic, and provides a way for end users to set the time zone for
         * specific use cases. In general, Jiff respects the [POSIX TZ] rules.
         * Here are some examples:
         *
         * * `TZ = America / NewYork` for setting a time zone via an IANA Time Zone
         * Database Identifier.
         * * `TZ = / usr / share / zoneinfo / America / NewYork` for setting a time zone
         * by providing a file path to a TZif file directly.
         * * `TZ = EST5EDT, M3.2.0, M11.1.0` for setting a time zone via a daylight
         * saving time transition rule.
         *
         * Otherwise, when `TZ` isn't set, then:
         *
         * On Unix non-Android systems, this inspects `/ etc / localtime`. If it's
         * a symbolic link to an entry in `/ usr / share / zoneinfo`, then the suffix
         * is considered an IANA Time Zone Database identifier. Otherwise,
         * `/ etc / localtime` is read as a TZif file directly.
         *
         * On Android systems, this inspects the `persist.sys.timezone` property.
         *
         * On Windows, the system time zone is determined via
         * [GetDynamicTimeZoneInformation]. The result is then mapped to an
         * IANA Time Zone Database identifier via Unicode's
         * [CLDR XML data].
         *
         * [freedesktop-org-localtime]: https://www.freedesktop.org/software/systemd/man/latest/localtime.html
         * [POSIX TZ]: https://pubs.opengroup.org/onlinepubs/9699919799/basedefs/V1Chap08.html
         * [GetDynamicTimeZoneInformation]: https://learn.microsoft.com/en-us/windows/win32/api/timezoneapi/nf-timezoneapi-getdynamictimezoneinformation
         * [CLDR XML data]: https://github.com/unicode-org/cldr/raw/main/common/supplemental/windowsZones.xml
         */
        public fun system(): TimeZone =
            run {
                val matchVal = TimeZone.trySystem()
                when (matchVal) { is Result.Ok<*, *> -> {
                    val tz = matchVal.okValue()
                    tz
                }; is Result.Err<*, *> -> {
                    val err = matchVal.errValue()
                    warn("failed to get system time zone, falling back to `Etc/Unknown` (which behaves like UTC): {_err}")
                    TimeZone.unknown()
                } }
            }

        /**
         * Returns the system configured time zone, if available.
         *
         * If the system's default time zone could not be determined, or if the
         * `tz - system` crate feature is not enabled, then this returns an error.
         *
         * Detection of a system's default time zone is generally heuristic
         * based and platform specific.
         *
         * Note that callers should generally prefer using [TimeZone.system].
         * If a system time zone could not be found, then it falls
         * back to [TimeZone.Utc] automatically. This is often
         * what is recommended by [relevant standards such as
         * freedesktop.org][freedesktop-org-localtime]. Conversely, this routine
         * is useful if detection of a system's default time zone is critical.
         *
         * # Platform behavior
         *
         * This section is a "best effort" explanation of how the time zone is
         * detected on supported platforms. The behavior is subject to change.
         *
         * On all platforms, the `TZ` environment variable overrides any other
         * heuristic, and provides a way for end users to set the time zone for
         * specific use cases. In general, Jiff respects the [POSIX TZ] rules.
         * Here are some examples:
         *
         * * `TZ = America / NewYork` for setting a time zone via an IANA Time Zone
         * Database Identifier.
         * * `TZ = / usr / share / zoneinfo / America / NewYork` for setting a time zone
         * by providing a file path to a TZif file directly.
         * * `TZ = EST5EDT, M3.2.0, M11.1.0` for setting a time zone via a daylight
         * saving time transition rule.
         *
         * Otherwise, when `TZ` isn't set, then:
         *
         * On Unix systems, this inspects `/ etc / localtime`. If it's a symbolic
         * link to an entry in `/ usr / share / zoneinfo`, then the suffix is
         * considered an IANA Time Zone Database identifier. Otherwise,
         * `/ etc / localtime` is read as a TZif file directly.
         *
         * On Windows, the system time zone is determined via
         * [GetDynamicTimeZoneInformation]. The result is then mapped to an
         * IANA Time Zone Database identifier via Unicode's
         * [CLDR XML data].
         *
         * [freedesktop-org-localtime]: https://www.freedesktop.org/software/systemd/man/latest/localtime.html
         * [POSIX TZ]: https://pubs.opengroup.org/onlinepubs/9699919799/basedefs/V1Chap08.html
         * [GetDynamicTimeZoneInformation]: https://learn.microsoft.com/en-us/windows/win32/api/timezoneapi/nf-timezoneapi-getdynamictimezoneinformation
         * [CLDR XML data]: https://github.com/unicode-org/cldr/raw/main/common/supplemental/windowsZones.xml
         */
        public fun trySystem(): Result<TimeZone, Error> = get(db())

        /**
         * A convenience function for performing a time zone database lookup for
         * the given time zone identifier. It uses the default global time zone
         * database via [`tz.db`](tz.db()).
         *
         * # Errors
         *
         * This returns an error if the given time zone identifier could not be
         * found in the default [`TimeZoneDatabase`](tz.TimeZoneDatabase).
         *
         * # Example
         *
         * ```kotlin
         * import jiff.Timestamp
         * import jiff.tz.TimeZone
         *
         * val tz = TimeZone.get("Japan").getOrElse { return Result.failure(it) }
         * check(tz.toDatetime(Timestamp.UNIX_EPOCH).toString() == "1970-01-01T09:00:00")
         * ```
         */
        public fun get(timeZoneName: String): Result<TimeZone, Error> = db().get(timeZoneName)

        /**
         * Returns a time zone with a fixed offset.
         *
         * A fixed offset will never have any transitions and won't follow any
         * particular time zone rules. In general, one should avoid using fixed
         * offset time zones unless you have a specific need for them. Otherwise,
         * IANA time zones via [TimeZone.get] should be preferred, as they
         * more accurately model the actual time zone transitions rules used in
         * practice.
         *
         * # Example
         *
         * ```kotlin
         * import jiff.Timestamp
         * import jiff.tz
         * import jiff.tz.TimeZone
         *
         * val tz = TimeZone.fixed(tz.offset(10))
         * check(tz.toDatetime(Timestamp.UNIX_EPOCH).toString() == "1970-01-01T10:00:00")
         * ```
         */
        public fun fixed(offset: Offset): TimeZone {
            // Not doing `offset == Offset.UTC` because of `const`.
            if (offset.secondsRanged().getUnchecked() == 0) {
                return TimeZone.UTC
            }
            val repr = Repr.fixed(offset)
            return TimeZone(repr = repr)
        }

        /**
         * Creates a time zone from a [POSIX TZ] rule string.
         *
         * A POSIX time zone provides a way to tersely define a single daylight
         * saving time transition rule (or none at all) that applies for all
         * years.
         *
         * Users should avoid using this kind of time zone unless there is a
         * specific need for it. Namely, POSIX time zones cannot capture the full
         * complexity of time zone transition rules in the real world. (See the
         * example below.)
         *
         * [POSIX TZ]: https://pubs.opengroup.org/onlinepubs/9699919799/basedefs/V1Chap08.html
         *
         * # Errors
         *
         * This returns an error if the given POSIX time zone string is invalid.
         *
         * # Example
         *
         * This example demonstrates how a POSIX time zone may be historically
         * inaccurate:
         *
         * ```kotlin
         * import jiff.civil.date
         * import jiff.tz.TimeZone
         *
         * // The tzdb entry for America/NewYork.
         * val iana = TimeZone.get("America/NewYork").getOrElse { return Result.failure(it) }
         * // The POSIX TZ string for New York DST that went into effect in 2007.
         * val posix = TimeZone.posix("EST5EDT,M3.2.0,M11.1.0").getOrElse { return Result.failure(it) }
         * // New York entered DST on April 2, 2006 at 2am:
         * val dt = date(2006, 4, 2).at(2, 0, 0, 0)
         * // The IANA tzdb entry correctly reports it as ambiguous:
         * check(iana.toAmbiguousTimestamp(dt).isAmbiguous())
         * // But the POSIX time zone does not:
         * check(!posix.toAmbiguousTimestamp(dt).isAmbiguous())
         * ```
         */
        public fun posix(posixTzString: String): Result<TimeZone, Error> {
            val posixTz = when (val tryResult = PosixTimeZoneOwned.parse(posixTzString)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<TimeZone, Error>(tryResult.errValue()) }
            return Result.Ok<TimeZone, Error>(TimeZone.fromPosixTz(posixTz))
        }

        /**
         * Creates a time zone from a POSIX tz. Expose so that other parts of Jiff
         * can create a `TimeZone` from a POSIX tz. (Kinda sloppy to be honest.)
         */
        public fun fromPosixTz(posix: PosixTimeZoneOwned): TimeZone {
            val repr = Repr.arcPosix(posix)
            return TimeZone(repr = repr)
        }

        /**
         * Creates a time zone from TZif binary data, whose format is specified
         * in [RFC 8536]. All versions of TZif (up through version 4) are
         * supported.
         *
         * This constructor is typically not used, and instead, one should rely
         * on time zone lookups via time zone identifiers with routines like
         * [TimeZone.get]. However, this constructor does provide one way
         * of using custom time zones with Jiff.
         *
         * The name given should be a IANA time zone database identifier.
         *
         * [RFC 8536]: https://datatracker.ietf.org/doc/html/rfc8536
         *
         * # Errors
         *
         * This returns an error if the given data was not recognized as valid
         * TZif.
         */
        public fun tzif(name: String, data: List<UByte>): Result<TimeZone, Error> {
            val name1 = name.toString()
            val tzif = when (val tryResult = Tzif.parse(name1, data)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<TimeZone, Error>(tryResult.errValue()) }
            val repr = Repr.arcTzif(tzif)
            return Result.Ok<TimeZone, Error>(TimeZone(repr = repr))
        }

        /**
         * Returns a `TimeZone` that is specifially marked as "unknown."
         *
         * This corresponds to the Unicode CLDR identifier `Etc / Unknown`, which
         * is guaranteed to never be a valid IANA time zone identifier (as of
         * the `2025a` release of tzdb).
         *
         * This type of `TimeZone` is used in circumstances where one wants to
         * signal that discovering a time zone failed for some reason, but that
         * execution can reasonably continue. For example, [TimeZone.system]
         * returns this type of time zone when the system time zone could not be
         * discovered.
         *
         * # Example
         *
         * Jiff permits an "unknown" time zone to losslessly be transmitted
         * through serialization:
         *
         * ```kotlin
         * import jiff.Zoned
         * import jiff.civil.date
         * import jiff.tz.TimeZone
         *
         * val tz = TimeZone.unknown()
         * val zdt = date(2025, 2, 1).at(17, 0, 0, 0).toZoned(tz).getOrElse { return Result.failure(it) }
         * check(zdt.toString() == "2025-02-01T17:00:00Z[Etc/Unknown]")
         * val got: Zoned = "2025-02-01T17:00:00Z[Etc/Unknown]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
         * check(got == zdt)
         * ```
         *
         * Note that not all systems support this. Some systems will reject
         * `Etc / Unknown` because it is not a valid IANA time zone identifier and
         * does not have an entry in the IANA time zone database. However, Jiff
         * takes this approach because it surfaces an error condition in detecting
         * the end user's time zone. Callers not wanting an "unknown" time zone
         * can use `TimeZone.trySystem().unwrapOr(TimeZone.UTC)` instead of
         * `TimeZone.system`. (Where the latter falls back to the "unknown" time
         * zone when a system configured time zone could not be found.)
         */
        public fun unknown(): TimeZone {
            val repr = Repr.unknown()
            return TimeZone(repr = repr)
        }

        /**
         * This creates an unnamed TZif-backed `TimeZone`.
         *
         * At present, the only way for an unnamed TZif-backed `TimeZone` to be
         * created is when the system time zone has no identifiable name. For
         * example, when `/ etc / localtime` is hard-linked to a TZif file instead
         * of being symlinked. In this case, there is no cheap and unambiguous
         * way to determine the time zone name. So we just let it be unnamed.
         * Since this is the only such case, and hopefully will only ever be the
         * only such case, we consider such unnamed TZif-back `TimeZone` values
         * as being the "system" time zone.
         *
         * When this is used to construct a `TimeZone`, the `TimeZone.name`
         * method will be "Local". This is... pretty unfortunate. I'm not sure
         * what else to do other than to make `TimeZone.name` return an
         * `Option<String>`. But... we use it in a bunch of places and it just
         * seems bad for a time zone to not have a name.
         *
         * OK, because of the above, I renamed `TimeZone.name` to
         * `TimeZone.diagnosticName`. This should make it clearer that you can't
         * really use the name to do anything interesting. This also makes more
         * sense for POSIX TZ strings too.
         *
         * In any case, this routine stays unexported because I don't want TZif
         * backed `TimeZone` values to proliferate. If you have a legitimate use
         * case otherwise, please file an issue. It will require API design.
         *
         * # Errors
         *
         * This returns an error if the given TZif data is invalid.
         */
        public fun tzifSystem(data: List<UByte>): Result<TimeZone, Error> {
            val tzif = when (val tryResult = Tzif.parse(null, data)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<TimeZone, Error>(tryResult.errValue()) }
            val repr = Repr.arcTzif(tzif)
            return Result.Ok<TimeZone, Error>(TimeZone(repr = repr))
        }

        public fun internalFromTzif(tzif: TzifStatic): TimeZone {
            val repr = Repr.staticTzif(tzif)
            return TimeZone(repr = repr)
        }
    }
}

/**
 * A representation a single time zone transition.
 *
 * A time zone transition is an instant in time the marks the beginning of
 * a change in the offset from UTC that civil time is computed from in a
 * particular time zone. For example, when daylight saving time comes into
 * effect (or goes away). Another example is when a geographic region changes
 * its permanent offset from UTC.
 *
 * This is a low level type that you generally shouldn't need. It's useful in
 * cases where you need to know something about the specific instants at which
 * time zone transitions occur. For example, an embedded device might need to
 * be explicitly programmed with daylight saving time transitions. APIs like
 * this enable callers to explore those transitions.
 *
 * This type is yielded by the iterators
 * [TimeZonePrecedingTransitions] and
 * [TimeZoneFollowingTransitions]. The iterators are created by
 * [TimeZone.preceding] and [TimeZone.following], respectively.
 *
 * # Example
 *
 * This shows a somewhat silly example that finds all of the unique civil
 * (or "clock" or "local") times at which a time zone transition has occurred
 * in a particular time zone:
 *
 * ```kotlin
 * import jiff.civil
 * import jiff.tz.TimeZone
 *
 * val tz = TimeZone.get("America/NewYork").getOrElse { return Result.failure(it) }
 * val now = civil.date(2024, 12, 31).at(18, 25, 0, 0).toZoned(tz.clone()).getOrElse { return Result.failure(it) }
 * var set = mutableSetOf()
 * for (trans in tz.preceding(now.timestamp())) {
 *     val time = tz.toDatetime(trans.timestamp()).time()
 *     set.add(time)
 * }
 * check(Vec.fromIter(set) == mutableListOf(civil.time(1, 0, 0, 0), civil.time(3, 0, 0, 0), civil.time(12, 0, 0, 0), civil.time(19, 0, 0, 0)))
 * ```
 */
public open class TimeZoneTransition(
    // We don't currently do anything smart to make iterating over
    // transitions faster. We could if we pushed the iterator impl down into
    // the respective modules (`posix` and `tzif`), but it's not clear such
    // optimization is really worth it. However, this API should permit that
    // kind of optimization in the future.
    public var timestamp: Timestamp,
    public var offset: Offset,
    public var abbrev: String,
    public var dst: Dst,
) {
    public open fun clone(): TimeZoneTransition = TimeZoneTransition(timestamp, offset, abbrev, dst)

    /**
     * Returns the timestamp at which this transition began.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil
     * import jiff.tz.TimeZone
     *
     * val tz = TimeZone.get("US/Eastern").getOrElse { return Result.failure(it) }
     * // Look for the first time zone transition in `US / Eastern` following
     * // 2023-03-09 00:00:00.
     * val start = civil.date(2024, 3, 9).toZoned(tz.clone()).getOrElse { return Result.failure(it) }.timestamp()
     * val next = tz.following(start).next()!!
     * check(next.timestamp().toZoned(tz.clone()).toString() == "2024-03-10T03:00:00-04:00[US/Eastern]")
     * ```
     */
    public open fun timestamp(): Timestamp = this.timestamp

    /**
     * Returns the offset corresponding to this time zone transition. All
     * instants at and following this transition's timestamp (and before the
     * next transition's timestamp) need to apply this offset from UTC to get
     * the civil or "local" time in the corresponding time zone.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil
     * import jiff.tz.TimeZone
     * import jiff.tz.offset
     *
     * val tz = TimeZone.get("US/Eastern").getOrElse { return Result.failure(it) }
     * // Get the offset of the next transition after
     * // 2023-03-09 00:00:00.
     * val start = civil.date(2024, 3, 9).toZoned(tz.clone()).getOrElse { return Result.failure(it) }.timestamp()
     * val next = tz.following(start).next()!!
     * check(next.offset() == offset(-4))
     * // Or go backwards to find the previous transition.
     * val prev = tz.preceding(start).next()!!
     * check(prev.offset() == offset(-5))
     * ```
     */
    public open fun offset(): Offset = this.offset

    /**
     * Returns the time zone abbreviation corresponding to this time
     * zone transition. All instants at and following this transition's
     * timestamp (and before the next transition's timestamp) may use this
     * abbreviation when creating a human readable string. For example,
     * this is the abbreviation used with the `% Z` specifier with Jiff's
     * [`fmt.strtime`](fmt.strtime) module.
     *
     * Note that abbreviations can to be ambiguous. For example, the
     * abbreviation `CST` can be used for the time zones `Asia / Shanghai`,
     * `America / Chicago` and `America / Havana`.
     *
     * The scope of the string returned is tied to this
     * `TimeZoneTransition`, which may be shorter than `t` (the scope of
     * the time zone this transition was created from).
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil
     * import jiff.tz.TimeZone
     *
     * val tz = TimeZone.get("US/Eastern").getOrElse { return Result.failure(it) }
     * // Get the abbreviation of the next transition after
     * // 2023-03-09 00:00:00.
     * val start = civil.date(2024, 3, 9).toZoned(tz.clone()).getOrElse { return Result.failure(it) }.timestamp()
     * val next = tz.following(start).next()!!
     * check(next.abbreviation() == "EDT")
     * // Or go backwards to find the previous transition.
     * val prev = tz.preceding(start).next()!!
     * check(prev.abbreviation() == "EST")
     * ```
     */
    public open fun abbreviation(): String = this.abbrev

    /**
     * Returns whether daylight saving time is enabled for this time zone
     * transition.
     *
     * Callers should generally treat this as informational only. In
     * particular, not all time zone transitions are related to daylight
     * saving time. For example, some transitions are a result of a region
     * permanently changing their offset from UTC.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil
     * import jiff.tz.Dst
     * import jiff.tz.TimeZone
     *
     * val tz = TimeZone.get("US/Eastern").getOrElse { return Result.failure(it) }
     * // Get the DST status of the next transition after
     * // 2023-03-09 00:00:00.
     * val start = civil.date(2024, 3, 9).toZoned(tz.clone()).getOrElse { return Result.failure(it) }.timestamp()
     * val next = tz.following(start).next()!!
     * check(next.dst() == Dst.Yes)
     * // Or go backwards to find the previous transition.
     * val prev = tz.preceding(start).next()!!
     * check(prev.dst() == Dst.No)
     * ```
     */
    public open fun dst(): Dst = this.dst

    public companion object
}

/**
 * An offset along with DST status and a time zone abbreviation.
 *
 * This information can be computed from a [TimeZone] given a [Timestamp]
 * via [TimeZone.toOffsetInfo].
 *
 * Generally, the extra information associated with the offset is not commonly
 * needed. And indeed, inspecting the daylight saving time status of a
 * particular instant in a time zone _usually_ leads to bugs. For example, not
 * all time zone transitions are the result of daylight saving time. Some are
 * the result of permanent changes to the standard UTC offset of a region.
 *
 * This information is available via an API distinct from
 * [TimeZone.toOffset] because it is not commonly needed and because it
 * can sometimes be more expensive to compute.
 *
 * The main use case for daylight saving time status or time zone
 * abbreviations is for formatting datetimes in an end user's locale. If you
 * want this, consider using the [icu] crate via [jiff.icu].
 *
 * The scope parameter `t` corresponds to the scope of the `TimeZone`
 * that this info was extracted from.
 *
 * # Example
 *
 * ```kotlin
 * import jiff.Timestamp
 * import jiff.tz
 * import jiff.tz.Dst
 * import jiff.tz.TimeZone
 *
 * val tz = TimeZone.get("America/NewYork").getOrElse { return Result.failure(it) }
 * // A timestamp in DST in New York.
 * val ts = Timestamp.fromSecond(1720493204).getOrElse { return Result.failure(it) }
 * val info = tz.toOffsetInfo(ts)
 * check(info.offset() == tz.offset(-4))
 * check(info.dst() == Dst.Yes)
 * check(info.abbreviation() == "EDT")
 * check(info.offset().toDatetime(ts).toString() == "2024-07-08T22:46:44")
 * // A timestamp *not* in DST in New York.
 * val ts1 = Timestamp.fromSecond(1704941204).getOrElse { return Result.failure(it) }
 * val info1 = tz.toOffsetInfo(ts1)
 * check(info1.offset() == tz.offset(-5))
 * check(info1.dst() == Dst.No)
 * check(info1.abbreviation() == "EST")
 * check(info1.offset().toDatetime(ts1).toString() == "2024-01-10T21:46:44")
 * ```
 *
 * [icu]: https://docs.rs/icu
 * [jiff.icu]: https://docs.rs/jiff-icu
 */
public open class TimeZoneOffsetInfo(
    public var offset: Offset,
    public var dst: Dst,
    public var abbreviation: TimeZoneAbbreviation,
) {
    public open fun clone(): TimeZoneOffsetInfo = TimeZoneOffsetInfo(offset, dst, abbreviation)

    /**
     * Returns the offset.
     *
     * The offset is duration, from UTC, that should be used to offset the
     * civil time in a particular location.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil
     * import jiff.tz.TimeZone
     * import jiff.tz.offset
     *
     * val tz = TimeZone.get("US/Eastern").getOrElse { return Result.failure(it) }
     * // Get the offset for 2023-03-10 00:00:00.
     * val start = civil.date(2024, 3, 10).toZoned(tz.clone()).getOrElse { return Result.failure(it) }.timestamp()
     * val info = tz.toOffsetInfo(start)
     * check(info.offset() == offset(-5))
     * // Go forward a day and notice the offset changes due to DST!
     * val start1 = civil.date(2024, 3, 11).toZoned(tz.clone()).getOrElse { return Result.failure(it) }.timestamp()
     * val info1 = tz.toOffsetInfo(start1)
     * check(info1.offset() == offset(-4))
     * ```
     */
    public open fun offset(): Offset = this.offset

    /**
     * Returns the time zone abbreviation corresponding to this offset info.
     *
     * Note that abbreviations can to be ambiguous. For example, the
     * abbreviation `CST` can be used for the time zones `Asia / Shanghai`,
     * `America / Chicago` and `America / Havana`.
     *
     * The scope of the string returned is tied to this
     * `TimeZoneOffsetInfo`, which may be shorter than `t` (the scope of
     * the time zone this transition was created from).
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil
     * import jiff.tz.TimeZone
     *
     * val tz = TimeZone.get("US/Eastern").getOrElse { return Result.failure(it) }
     * // Get the time zone abbreviation for 2023-03-10 00:00:00.
     * val start = civil.date(2024, 3, 10).toZoned(tz.clone()).getOrElse { return Result.failure(it) }.timestamp()
     * val info = tz.toOffsetInfo(start)
     * check(info.abbreviation() == "EST")
     * // Go forward a day and notice the abbreviation changes due to DST!
     * val start1 = civil.date(2024, 3, 11).toZoned(tz.clone()).getOrElse { return Result.failure(it) }.timestamp()
     * val info1 = tz.toOffsetInfo(start1)
     * check(info1.abbreviation() == "EDT")
     * ```
     */
    public open fun abbreviation(): String = this.abbreviation.asStr()

    /**
     * Returns whether daylight saving time is enabled for this offset
     * info.
     *
     * Callers should generally treat this as informational only. In
     * particular, not all time zone transitions are related to daylight
     * saving time. For example, some transitions are a result of a region
     * permanently changing their offset from UTC.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil
     * import jiff.tz.Dst
     * import jiff.tz.TimeZone
     *
     * val tz = TimeZone.get("US/Eastern").getOrElse { return Result.failure(it) }
     * // Get the DST status of 2023-03-11 00:00:00.
     * val start = civil.date(2024, 3, 11).toZoned(tz.clone()).getOrElse { return Result.failure(it) }.timestamp()
     * val info = tz.toOffsetInfo(start)
     * check(info.dst() == Dst.Yes)
     * ```
     */
    public open fun dst(): Dst = this.dst

    public companion object
}

/**
 * An iterator over time zone transitions going backward in time.
 *
 * This iterator is created by [TimeZone.preceding].
 *
 * # Example: show the 5 previous time zone transitions
 *
 * This shows how to find the 5 preceding time zone transitions (from a
 * particular datetime) for a particular time zone:
 *
 * ```kotlin
 * import jiff.Zoned
 * import jiff.tz.offset
 *
 * val now: Zoned = "2024-12-31 18:25-05[US/Eastern]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
 * val transitions = now.timeZone().preceding(now.timestamp()).take(5)?.let({ t -> Triple(t.timestamp().toZoned(now.timeZone().clone()), t.offset(), t.abbreviation().toString()) }).collect<Vec>()
 * check(transitions == mutableListOf(Triple("2024-11-03 01:00-05[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-5), "EST".toString()), Triple("2024-03-10 03:00-04[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-4), "EDT".toString()), Triple("2023-11-05 01:00-05[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-5), "EST".toString()), Triple("2023-03-12 03:00-04[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-4), "EDT".toString()), Triple("2022-11-06 01:00-05[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-5), "EST".toString())))
 * ```
 */
public open class TimeZonePrecedingTransitions(
    public var tz: TimeZone,
    public var cur: Timestamp,
) : Iterable<TimeZoneTransition> {
    override fun iterator(): Iterator<TimeZoneTransition> = object : AbstractIterator<TimeZoneTransition>() {
        override fun computeNext() {
            when (val v = this@TimeZonePrecedingTransitions.next()) {
                null -> done()
                else -> setNext(v)
            }
        }
    }

    public open fun clone(): TimeZonePrecedingTransitions = TimeZonePrecedingTransitions(tz, cur)

    public open fun next(): TimeZoneTransition? {
        val trans = (this.tz.previousTransition(this.cur) ?: return null)
        this.cur = trans.timestamp()
        return trans
    }

    public companion object
}

/**
 * An iterator over time zone transitions going forward in time.
 *
 * This iterator is created by [TimeZone.following].
 *
 * # Example: show the 5 next time zone transitions
 *
 * This shows how to find the 5 following time zone transitions (from a
 * particular datetime) for a particular time zone:
 *
 * ```kotlin
 * import jiff.Zoned
 * import jiff.tz.offset
 *
 * val now: Zoned = "2024-12-31 18:25-05[US/Eastern]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
 * val transitions = now.timeZone().following(now.timestamp()).take(5)?.let({ t -> Triple(t.timestamp().toZoned(now.timeZone().clone()), t.offset(), t.abbreviation().toString()) }).collect<Vec>()
 * check(transitions == mutableListOf(Triple("2025-03-09 03:00-04[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-4), "EDT".toString()), Triple("2025-11-02 01:00-05[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-5), "EST".toString()), Triple("2026-03-08 03:00-04[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-4), "EDT".toString()), Triple("2026-11-01 01:00-05[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-5), "EST".toString()), Triple("2027-03-14 03:00-04[US/Eastern]".parse().getOrElse { return Result.failure(it) }, offset(-4), "EDT".toString())))
 * ```
 */
public open class TimeZoneFollowingTransitions(
    public var tz: TimeZone,
    public var cur: Timestamp,
) : Iterable<TimeZoneTransition> {
    override fun iterator(): Iterator<TimeZoneTransition> = object : AbstractIterator<TimeZoneTransition>() {
        override fun computeNext() {
            when (val v = this@TimeZoneFollowingTransitions.next()) {
                null -> done()
                else -> setNext(v)
            }
        }
    }

    public open fun clone(): TimeZoneFollowingTransitions = TimeZoneFollowingTransitions(tz, cur)

    public open fun next(): TimeZoneTransition? {
        val trans = (this.tz.nextTransition(this.cur) ?: return null)
        this.cur = trans.timestamp()
        return trans
    }

    public companion object
}

/**
 * A helper type for converting a `TimeZone` to a succinct human readable
 * description.
 *
 * This is principally used in error messages in various places.
 *
 * A previous iteration of this was just an `asStr() -> String` method on
 * `TimeZone`, but that's difficult to do without relying on dynamic memory
 * allocation (or chunky arrays).
 */
public open class DiagnosticName(
    public var value: TimeZone,
) {
    public var field0: TimeZone
        get() = value
        set(v) {
            value = v
        }

    public open fun fmt(f: StringBuilder) {
        each(this.value.repr, UTC, write, f, "UTC", UNKNOWN, write, f, "Etc/Unknown", FIXED, offset, write, f, "{offset}", STATIC_TZIF, tzif, write, f, "{}", tzif, name, unwrapOr, "Local", ARC_TZIF, tzif, write, f, "{}", tzif, name, unwrapOr, "Local", ARC_POSIX, posix, write, f, "{posix}")
    }

    public companion object
}

/**
 * A light abstraction over different representations of a time zone
 * abbreviation.
 *
 * The scope parameter `t` corresponds to the scope of the time zone
 * that produced this abbreviation.
 */
public sealed class TimeZoneAbbreviation {
    /**
     * For when the abbreviation is borrowed directly from other data. For
     * example, from TZif or from POSIX TZ strings.
     */
    public data class Borrowed(public var value: String) : TimeZoneAbbreviation()
    /**
     * For when the abbreviation has to be derived from other data. For
     * example, from a fixed offset.
     *
     * The idea here is that a `TimeZone` shouldn't need to store the
     * string representation of a fixed offset. Particularly in core-only
     * environments, this is quite wasteful. So we make the string on-demand
     * only when it's requested.
     *
     * An alternative design is to just implement `Display` and reuse
     * `Offset`s `Display` impl, but then we couldn't offer a `-> String` API.
     * I feel like that's just a bit overkill, and really just comes from the
     * core-only straight-jacket.
     */
    public data class Owned(public var value: ArrayStr) : TimeZoneAbbreviation()

    public fun rustEquals(other: TimeZoneAbbreviation): Boolean = this == other

    /**
     * Returns this abbreviation as a string borrowed from `self`.
     *
     * Notice that, like `Cow`, the scope of the string returned is
     * tied to `self` and thus may be shorter than `t`.
     */
    public open fun asStr(): String =
        when (this) {
            is TimeZoneAbbreviation.Borrowed -> {
                val (s) = this as TimeZoneAbbreviation.Borrowed
                s
            }
            is TimeZoneAbbreviation.Owned -> {
                val (s1) = this as TimeZoneAbbreviation.Owned
                s1.asStr()
            }
        }
}

/**
 * The internal representation of a `TimeZone`.
 *
 * It has 6 different possible variants: `UTC`, `Etc / Unknown`, fixed
 * offset, `static` TZif, `Arc` TZif or `Arc` POSIX time zone.
 *
 * This design uses pointer tagging so that:
 *
 * * The size of a `TimeZone` stays no bigger than a single word.
 * * In core-only environments, a `TimeZone` can be created from
 *   compile-time TZif data without allocating.
 * * UTC, unknown and fixed offset time zone does not require allocating.
 * * We can still alloc for TZif and POSIX time zones created at runtime.
 *   (Allocating for TZif at runtime is the intended common case, and
 *   corresponds to reading `/ usr / share / zoneinfo` entries.)
 *
 * We achieve this through pointer tagging and careful use of a strict
 * provenance polyfill (because of MSRV). We use the lower 4 bits of a
 * pointer to indicate which variant we have. This is sound because we
 * require all types that we allocate for to have a minimum alignment of
 * 4 bytes.
 */
public open class Repr internal constructor(
    ptrCtorArg: ConstPtr,
) : AutoCloseable {
    public var ptr: ConstPtr = ptrCtorArg
        internal set

    override fun close() {
        this.drop()
    }

    /**
     * Gets the offset representation.
     *
     * # Safety
     *
     * Callers must ensure that the pointer tag is `FIXED`.
     */
    public open fun getFixed(): Offset {
        val addr = this.ptr.addr()
        // NOTE: Because of sign extension, we need to case to `Int`
        // before shifting.
        val seconds = SpanZoneOffset.newUnchecked((addr.toInt()) shr 4)
        return Offset.fromSecondsRanged(seconds)
    }

    /**
     * Returns true if and only if this representation corresponds to the
     * `Etc / Unknown` time zone.
     */
    public open fun isUnknown(): Boolean = this.tag() == Repr.UNKNOWN

    /**
     * Gets the static TZif representation.
     *
     * # Safety
     *
     * Callers must ensure that the pointer tag is `STATIC_TZIF`.
     */
    public open fun getStaticTzif(): TzifStatic {
        val ptr = this.ptr.mapAddr({ addr -> addr and Repr.BITS.inv() })
        // SAFETY: Getting a `STATIC_TZIF` tag is only possible when
        // `self.ptr` was constructed from a valid and aligned (to at least
        // 4 bytes) `TzifStatic` borrow. Which must be guaranteed by the
        // caller. We've also removed the tag bits above, so we must now
        // have the original pointer.
        return ptr.cast()
    }

    /**
     * Gets the `Arc` TZif representation.
     *
     * # Safety
     *
     * Callers must ensure that the pointer tag is `ARC_TZIF`.
     */
    public open fun getArcTzif(): TzifOwned {
        val ptr = this.ptr.mapAddr({ addr -> addr and Repr.BITS.inv() })
        // SAFETY: Getting a `ARC_TZIF` tag is only possible when
        // `self.ptr` was constructed from a valid and aligned
        // (to at least 4 bytes) `Arc<TzifOwned>`. We've removed
        // the tag bits above, so we must now have the original
        // pointer.
        val arc = Arc.fromRaw(ptr.cast())
        // SAFETY: The scope of the pointer returned is always
        // valid as long as the strong count on `arc` is at least
        // 1. Since the scope is no longer than `Repr` itself,
        // and a `Repr` being alive implies there is at least 1
        // for the strong `Arc` count, it follows that the scope
        // returned here is correct.
        return Arc.asPtr(arc)
    }

    /**
     * Gets the `Arc` POSIX time zone representation.
     *
     * # Safety
     *
     * Callers must ensure that the pointer tag is `ARC_POSIX`.
     */
    public open fun getArcPosix(): PosixTimeZoneOwned {
        val ptr = this.ptr.mapAddr({ addr -> addr and Repr.BITS.inv() })
        // SAFETY: Getting a `ARC_POSIX` tag is only possible when
        // `self.ptr` was constructed from a valid and aligned (to at least
        // 4 bytes) `Arc<PosixTimeZoneOwned>`. We've removed the tag
        // bits above, so we must now have the original pointer.
        val arc = Arc.fromRaw(ptr.cast())
        // SAFETY: The scope of the pointer returned is always
        // valid as long as the strong count on `arc` is at least
        // 1. Since the scope is no longer than `Repr` itself,
        // and a `Repr` being alive implies there is at least 1
        // for the strong `Arc` count, it follows that the scope
        // returned here is correct.
        return Arc.asPtr(arc)
    }

    /**
     * Returns the tag on the representation's pointer.
     *
     * The value is guaranteed to be one of the constant tag values.
     */
    public open fun tag(): Int = this.ptr.addr() and Repr.BITS

    /**
     * Returns a dumb copy of this representation.
     *
     * # Safety
     *
     * Callers must ensure that this representation's tag is UTC,
     * UNKNOWN, FIXED or STATIC_TZIF.
     *
     * Namely, this specifically does not increment the ref count for
     * the `Arc` pointers when the tag is `ARC_TZIF` or `ARC_POSIX`.
     * This means that incorrect usage of this routine can lead to
     * use-after-free.
     *
     * NOTE: It would be nice if we could make this `copy` routine safe,
     * or at least panic if it's misused. But to do that, you need to know
     * the time zone variant. And to know the time zone variant, you need
     * to "look" at the tag in the pointer. And looking at the address of
     * a pointer in a `const` context is precarious.
     */
    public open fun copy(): Repr = Repr(ptr = this.ptr)

    // SAFETY: We use automic reference counting.

    // SAFETY: We don't use an interior mutability and otherwise don't permit
    // any kind of mutation (other than for an `Arc` managing its ref counts)
    // of a `Repr`.

    public open fun fmt(f: StringBuilder) {
        run {
            val repr = this
            when (repr.tag()) {
                Repr.utc -> f.append("UTC")
                Repr.unknown -> f.append("Etc/Unknown")
                Repr.fixed -> {
                    val offset = repr.getFixed()
                    f.append("$offset")
                }
                Repr.staticTzif -> {
                    val tzif = repr.getStaticTzif()
                    run {
                        // The full debug output is a bit much, so constrain it.
                        val field = tzif.name().unwrapOr("Local")
                        DebugTuple(f, "TZif").field(field).finish()
                    }
                }
                Repr.arcTzif -> {
                    val tzif1 = repr.getArcTzif()
                    run {
                        // The full debug output is a bit much, so constrain it.
                        val field1 = tzif1.name().unwrapOr("Local")
                        DebugTuple(f, "TZif").field(field1).finish()
                    }
                }
                Repr.arcPosix -> {
                    val posix = repr.getArcPosix()
                    f.append("Posix($posix)")
                }
                else -> {
                    check(false) { "each: invalid time zone repr tag!" }
                    run {
                        unreachableUnchecked()
                    }
                }
            }
        }
    }

    public open fun clone(): Repr {
        // This `when` is written in an exhaustive fashion so that if
        // a new tag is added, it should be explicitly considered here.
        return when (this.tag()) {
            // These are all `Copy` and can just be memcpy'd as-is.
            Repr.utc, Repr.unknown, Repr.fixed, Repr.staticTzif -> Repr(ptr = this.ptr)
            Repr.arcTzif -> {
                val ptr = this.ptr.mapAddr({ addr -> addr and Repr.BITS.inv() })
                // SAFETY: Getting a `ARC_TZIF` tag is only possible when
                // `self.ptr` was constructed from a valid and aligned
                // (to at least 4 bytes) `Arc<TzifOwned>`. We've removed
                // the tag bits above, so we must now have the original
                // pointer.
                run {
                    Arc.incrementStrongCount(ptr.cast())
                }
                Repr(ptr = this.ptr)
            }
            Repr.arcPosix -> {
                val ptr1 = this.ptr.mapAddr({ addr -> addr and Repr.BITS.inv() })
                // SAFETY: Getting a `ARC_POSIX` tag is only possible when
                // `self.ptr` was constructed from a valid and aligned (to
                // at least 4 bytes) `Arc<PosixTimeZoneOwned>`. We've
                // removed the tag bits above, so we must now have the
                // original pointer.
                run {
                    Arc.incrementStrongCount(ptr1.cast())
                }
                Repr(ptr = this.ptr)
            }
            else -> {
                check(false) { "clone: invalid time zone repr tag!" }
                // SAFETY: The constructors for `Repr` guarantee that the
                // tag is always one of the values matched above.
                run {
                    unreachableUnchecked()
                }
            }
        }
    }

    public open fun drop() {
        // This `when` is written in an exhaustive fashion so that if
        // a new tag is added, it should be explicitly considered here.
        when (this.tag()) {
            // These are all `Copy` and have no destructor.
            Repr.utc, Repr.unknown, Repr.fixed, Repr.staticTzif -> {}
            Repr.arcTzif -> {
                val ptr = this.ptr.mapAddr({ addr -> addr and Repr.BITS.inv() })
                // SAFETY: Getting a `ARC_TZIF` tag is only possible when
                // `self.ptr` was constructed from a valid and aligned
                // (to at least 4 bytes) `Arc<TzifOwned>`. We've removed
                // the tag bits above, so we must now have the original
                // pointer.
                run {
                    Arc.decrementStrongCount(ptr.cast())
                }
            }
            Repr.arcPosix -> {
                val ptr1 = this.ptr.mapAddr({ addr -> addr and Repr.BITS.inv() })
                // SAFETY: Getting a `ARC_POSIX` tag is only possible when
                // `self.ptr` was constructed from a valid and aligned (to
                // at least 4 bytes) `Arc<PosixTimeZoneOwned>`. We've
                // removed the tag bits above, so we must now have the
                // original pointer.
                run {
                    Arc.decrementStrongCount(ptr1.cast())
                }
            }
            else -> {
                check(false) { "drop: invalid time zone repr tag!" }
                // SAFETY: The constructors for `Repr` guarantee that the
                // tag is always one of the values matched above.
                run {
                    unreachableUnchecked()
                }
            }
        }
    }

    public open fun eq(other: Repr): Boolean {
        if (this.tag() != other.tag()) {
            return false
        }
        return run {
            val repr = this
            when (repr.tag()) {
                Repr.utc -> true
                Repr.unknown -> true
                Repr.fixed -> {
                    val offset = repr.getFixed()
                    offset == other.getFixed()
                }
                Repr.staticTzif -> {
                    val tzif = repr.getStaticTzif()
                    tzif == other.getStaticTzif()
                }
                Repr.arcTzif -> {
                    val tzif1 = repr.getArcTzif()
                    tzif1 == other.getArcTzif()
                }
                Repr.arcPosix -> {
                    val posix = repr.getArcPosix()
                    posix == other.getArcPosix()
                }
                else -> {
                    check(false) { "each: invalid time zone repr tag!" }
                    run {
                        unreachableUnchecked()
                    }
                }
            }
        }
    }

    public companion object {
        public fun typeLayout(): TypeLayout<Repr> =
            object : TypeLayout<Repr> {
                override val alignBytes: Long = 8L
                override val sizeBytes: Long = 8L
                override fun readNative(addr: Long): Repr =
                    Repr(
                        (PrimitiveLayouts.constPtrLayout(64)).readNative(addr),
                    )
                override fun writeNative(addr: Long, value: Repr) {
                    (PrimitiveLayouts.constPtrLayout(64)).writeNative(addr, value.ptr)
                }
                override fun readBytes(buf: ByteArray, offset: Int): Repr =
                    Repr(
                        (PrimitiveLayouts.constPtrLayout(64)).readBytes(buf, offset),
                    )
                override fun writeBytes(buf: ByteArray, offset: Int, value: Repr) {
                    (PrimitiveLayouts.constPtrLayout(64)).writeBytes(buf, offset, value.ptr)
                }
            }

        public operator fun invoke(
            ptr: ConstPtr,
        ): Repr = Repr(
            ptrCtorArg = ptr,
        )

        public val BITS: Int = 0x7

        public val UTC: Int = 1

        public val UNKNOWN: Int = 2

        public val FIXED: Int = 3

        public val STATIC_TZIF: Int = 0

        public val ARC_TZIF: Int = 4

        public val ARC_POSIX: Int = 5

        // The minimum alignment required for any heap allocated time zone
        // variants. This is related to the number of tags. We have 6 distinct
        // values above, which means we need an alignment of at least 6. Since
        // alignment must be a power of 2, the smallest possible alignment
        // is 8.
        public val ALIGN: Int = 8

        /**
         * Creates a representation for a `UTC` time zone.
         */
        public fun utc(): Repr {
            val ptr = withoutProvenance(Repr.UTC)
            return Repr(ptr = ptr)
        }

        /**
         * Creates a representation for a `Etc / Unknown` time zone.
         */
        public fun unknown(): Repr {
            val ptr = withoutProvenance(Repr.UNKNOWN)
            return Repr(ptr = ptr)
        }

        /**
         * Creates a representation for a fixed offset time zone.
         */
        public fun fixed(offset: Offset): Repr {
            val seconds = offset.secondsRanged().getUnchecked()
            // OK because offset is in -93599..=93599.
            val shifted = unwrap(seconds.checkedShl(4), "offset small enough for left shift by 4 bits")
            check(Int.MAX_VALUE >= 4294967295.toInt())
            // Int cast is okay because Jiff requires 32-bit.
            val ptr = withoutProvenance((shifted.toInt()) or Repr.FIXED)
            return Repr(ptr = ptr)
        }

        /**
         * Creates a representation for a created-at-compile-time TZif time
         * zone.
         *
         * This can only be correctly called by the `jiff - static` proc macro.
         */
        public fun staticTzif(tzif: TzifStatic): Repr {
            check(alignOf<TzifStatic>(typeLayoutT = UnresolvedTypeLayout<TzifStatic>()) >= Repr.ALIGN)
            val tzif1 = (constPtrFromRustCast(tzif)).cast()
            // We very specifically do no materialize the pointer address here
            // because 1) it's UB and 2) the compiler generally prevents. This
            // is because in a const context, the specific pointer address
            // cannot be relied upon. Yet, we still want to do pointer tagging.
            //
            // Thankfully, this is the only variant that is a pointer that
            // we want to create in a const context. So we just make this
            // variant's tag `0`, and thus, no explicit pointer tagging is
            // required. (Becuase we ensure the alignment is at least 4, and
            // thus the least significant 3 bits are 0.)
            //
            // If this ends up not working out or if we need to support
            // another `static` variant, then we could perhaps to pointer
            // tagging with pointer arithmetic (like what the `tagged - pointer`
            // crate does). I haven't tried it though and I'm unclear if it
            // work.
            return Repr(ptr = tzif1)
        }

        /**
         * Creates a representation for a TZif time zone.
         */
        public fun arcTzif(tzif: TzifOwned): Repr {
            check(alignOf<TzifOwned>(typeLayoutT = UnresolvedTypeLayout<TzifOwned>()) >= Repr.ALIGN)
            val tzif1 = Arc.intoRaw(tzif).cast()
            check(tzif1.addr() % 4 == 0)
            val ptr = tzif1.mapAddr({ addr -> addr or Repr.ARC_TZIF })
            return Repr(ptr = ptr)
        }

        /**
         * Creates a representation for a POSIX time zone.
         */
        public fun arcPosix(posixTz: PosixTimeZoneOwned): Repr {
            check(alignOf<PosixTimeZoneOwned>(typeLayoutT = UnresolvedTypeLayout<PosixTimeZoneOwned>()) >= Repr.ALIGN)
            val posixTz1 = Arc.intoRaw(posixTz).cast()
            check(posixTz1.addr() % 4 == 0)
            val ptr = posixTz1.mapAddr({ addr -> addr or Repr.ARC_POSIX })
            return Repr(ptr = ptr)
        }
    }
}

public fun withoutProvenance(addr: Int): ConstPtr {
    // SAFETY: Every valid `Int` is also a valid pointer (but not
    // necessarily legal to dereference).
    //
    // MSRV(1.84): We *really* ought to be using
    // `core.ptr.withoutProvenance` here, but Jiff's MSRV prevents
    // us.
    return transmuteWithLayouts<Int, ConstPtr>(addr, PrimitiveLayouts.USIZE32, PrimitiveLayouts.constPtrLayout(64L))
}

// On Rust 1.84+, `StrictProvenancePolyfill` isn't actually used.
public interface StrictProvenancePolyfill<T> {
    public fun addr(): Int

    public fun withAddr(addr: Int): T

    public fun mapAddr(map: (Int) -> Int): T = this.withAddr(map(this.addr()))
}

public fun ConstPtr.addr(): Int {
    // SAFETY: Pointer-to-integer transmutes are valid (if you are
    // okay with losing the provenance).
    //
    // The implementation in std says that this isn't guaranteed to
    // be sound outside of std, but I'm not sure how else to do it.
    // In practice, this seems likely fine?
    return transmuteWithLayouts<MutPtr, Int>(this.cast(), PrimitiveLayouts.mutPtrLayout(64L), PrimitiveLayouts.USIZE32)
}

public fun ConstPtr.withAddr(address: Int): ConstPtr {
    val selfAddr = this.addr().toInt()
    val destAddr = address
    val offset = destAddr.wrappingSub(selfAddr)
    return this.wrappingOffset(offset, PrimitiveLayouts.U8)
}
