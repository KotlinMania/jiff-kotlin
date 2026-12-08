// port-lint: source tz/tzif.rs
package io.github.kotlinmania.jiff.tz.tzif

import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.shared.TzifDateTime
import io.github.kotlinmania.jiff.shared.TzifIndicator
import io.github.kotlinmania.jiff.shared.TzifLocalTimeType
import io.github.kotlinmania.jiff.shared.TzifTransitionInfo
import io.github.kotlinmania.jiff.shared.TzifTransitionKind
import io.github.kotlinmania.jiff.shared.util.arraystr.Abbreviation
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.ambiguous.AmbiguousOffset
import io.github.kotlinmania.jiff.tz.offset.Dst
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.tz.posix.PosixTimeZone
import io.github.kotlinmania.jiff.tz.timezone.TimeZoneAbbreviation
import io.github.kotlinmania.jiff.tz.timezone.TimeZoneOffsetInfo
import io.github.kotlinmania.jiff.tz.timezone.TimeZoneTransition
import io.github.kotlinmania.rustlang.core.convert.num.from
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.num.checkedSub
import io.github.kotlinmania.rustlang.core.num.saturatingAdd
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len

// This module provides support for TZif binary files from the [Time Zone
// Database].
//
// These binary files are the ones commonly found in Unix distributions in the
// `/ usr / share / zoneinfo` directory.
//
// [Time Zone Database]: https://www.iana.org/time-zones

/**
 * The owned variant of `Tzif`.
 */
public typealias TzifOwned = Tzif<String, Abbreviation, List<TzifLocalTimeType>, List<Long>, List<TzifDateTime>, List<TzifDateTime>, List<TzifTransitionInfo>>

/**
 * The static variant of `Tzif`.
 */
public typealias TzifStatic = Tzif<String, String, List<TzifLocalTimeType>, List<Long>, List<TzifDateTime>, List<TzifDateTime>, List<TzifTransitionInfo>>

// not part of Jiff's public API
// This ensures the alignment of this type is always *at least* 8 bytes. This
// is required for the pointer tagging inside of `TimeZone` to be sound. At
// time of writing (2024-02-24), this explicit `repr` isn't required on 64-bit
// systems since the type definition is such that it will have an alignment of
// at least 8 bytes anyway. But this *is* required for 32-bit systems, where
// the type definition at present only has an alignment of 4 bytes.

/**
 * A time zone based on IANA TZif formatted data.
 *
 * TZif is a binary format described by RFC 8536. Its typical structure is to
 * define a single time zone per file in the `/ usr / share / zoneinfo` directory
 * on Unix systems. The name of a time zone is its file path with the
 * `/ usr / share / zoneinfo /` prefix stripped from it.
 *
 * This type doesn't provide any facilities for dealing with files on disk
 * or the `/ usr / share / zoneinfo` directory. This type is just for parsing the
 * contents of TZif formatted data in memory, and turning it into a data type
 * that can be used as a time zone.
 */
public open class Tzif<Str, Abbrev, Types, Timestamps, Starts, Ends, Infos>(
    public var inner: io.github.kotlinmania.jiff.shared.Tzif<Str, Abbrev, Types, Timestamps, Starts, Ends, Infos>,
    /**
     * The POSIX time zone for this TZif data, if present.
     *
     * Note that this is also present on `shared.Tzif`, but uses the
     * `shared.PosixTimeZone` type, which isn't quite what we want here.
     *
     * For now we just duplicate it, which is slightly unfortunate. But this
     * is small and not a huge deal. Ideally we can clean this up later.
     */
    public var posixTz: PosixTimeZone<Abbrev>?,
) {
    /**
     * Returns the name given to this TZif data in its constructor.
     */
    public open fun name(): String? = this.inner.fixed.name.asRef().map({ n -> n.asRef() })

    /**
     * Returns the appropriate time zone offset to use for the given
     * timestamp.
     */
    public open fun toOffset(timestamp: Timestamp): Offset =
        run {
            val matchVal = this.toLocalTimeType(timestamp)
            when (matchVal) { is Result.Ok<*, *> -> {
                val typ = matchVal.okValue()
                Offset.fromSecondsUnchecked(typ.offset)
            }; is Result.Err<*, *> -> {
                val tz = matchVal.errValue()
                tz.toOffset(timestamp)
            } }
        }

    /**
     * Returns the appropriate time zone offset to use for the given
     * timestamp.
     *
     * This also includes whether the offset returned should be considered to
     * be DST or not, along with the time zone abbreviation (e.g., EST for
     * standard time in New York, and EDT for DST in New York).
     */
    public open fun toOffsetInfo(timestamp: Timestamp): TimeZoneOffsetInfo {
        val typ1 =
            run {
                val matchVal = this.toLocalTimeType(timestamp)
                when (matchVal) { is Result.Ok<*, *> -> {
                    val typ = matchVal.okValue()
                    typ
                }; is Result.Err<*, *> -> {
                    val tz = matchVal.errValue()
                    return tz.toOffsetInfo(timestamp)
                } }
            }
        val abbreviation = TimeZoneAbbreviation.Borrowed(this.designation(typ1))
        return TimeZoneOffsetInfo(offset = Offset.fromSecondsUnchecked(typ1.offset), dst = Dst.from(typ1.isDst), abbreviation = abbreviation)
    }

    /**
     * Returns the local time type for the timestamp given.
     *
     * If one could not be found, then this implies that the caller should
     * use the POSIX time zone returned in the error variant.
     */
    public open fun toLocalTimeType(timestamp: Timestamp): Result<TzifLocalTimeType, PosixTimeZone> {
        val timestamp1 = timestamp.asSecond()
        // This is guaranteed because we always push at least one transition.
        // This isn't guaranteed by TZif since it might have 0 transitions,
        // but we always add a "dummy" first transition with our minimum
        // `Timestamp` value. TZif doesn't do this because there is no
        // universal minimum timestamp. (`Long.MIN` is a candidate, but that's
        // likely to cause overflow in readers that don't do error checking.)
        //
        // The result of the dummy transition is that the code below is simpler
        // with fewer special cases.
        val timestamps = this.timestamps()
        check(!timestamps.isEmpty()) { "transitions is non-empty" }
        val index =
            if (timestamp1 > timestamps.last()!!) {
                timestamps.len() - 1
            } else {
                val search = this.timestamps().binarySearch(timestamp1)
                when {
                    // Since the first transition is always Timestamp.Min, it's
                    // impossible for any timestamp to sort before it.
                    search is Result.Err<*, *> && search.errValue() == 0 -> {
                        val errValueVal = search.errValue()
                        error("impossible to come before Timestamp::MIN")
                    }
                    search is Result.Ok<*, *> -> {
                        val i = search.okValue()
                        i
                    }
                    // i points to the position immediately after the matching
                    // timestamp. And since we know that i>0 because of the i==0
                    // check above, we can safely subtract 1.
                    else -> {
                        val i1 = search.errValue()
                        (i1.checkedSub(1) ?: error("i is non-zero"))
                    }
                }
            }
        // Our index is always in bounds. The only way it couldn't be is if
        // binary search returns an Err(len) for a time greater than the
        // maximum transition. But we account for that above by converting
        // Err(len) to Err(len-1).
        check(index < timestamps.len())
        // RFC 8536 says: "Local time for timestamps on or after the last
        // transition is specified by the TZ string in the footer (Section 3.3)
        // if present and nonempty; otherwise, it is unspecified."
        //
        // Subtracting 1 is OK because we know self.transitions is not empty.
        val index1 =
            if (index < timestamps.len() - 1) {
                // This is the typical case in "fat" TZif files: we found a
                // matching transition.
                index
            } else {
                when (val matchVal = this.posixTz()) {
                    // This case is technically unspecified, but I think the
                    // typical thing to do is to just use the last transition.
                    // I'm not 100% sure on this one.
                    null -> index
                    // This is the typical case in "slim" TZif files, where the
                    // last transition is, as I understand it, the transition at
                    // which a consistent rule started that a POSIX TZ string can
                    // fully describe. For example, (as of 2024-03-27) the last
                    // transition in the "fat" America/NewYork TZif file is
                    // in 2037, where as in the "slim" version it is 2007.
                    //
                    // This is likely why some things break with the "slim"
                    // version: they don't support POSIX TZ strings (or don't
                    // support them correctly).
                    else -> {
                        val tz = matchVal
                        return Result.Err<TzifLocalTimeType, PosixTimeZone>(tz)
                    }
                }
            }
        return Result.Ok<TzifLocalTimeType, PosixTimeZone>(this.localTimeType(index1))
    }

    /**
     * Returns a possibly ambiguous timestamp for the given civil datetime.
     *
     * The given datetime should correspond to the "wall" clock time of what
     * humans use to tell time for this time zone.
     *
     * Note that "ambiguous timestamp" is represented by the possible
     * selection of offsets that could be applied to the given datetime. In
     * general, it is only ambiguous around transitions to-and-from DST. The
     * ambiguity can arise as a "fold" (when a particular wall clock time is
     * repeated) or as a "gap" (when a particular wall clock time is skipped
     * entirely).
     */
    public open fun toAmbiguousKind(dt: DateTime): AmbiguousOffset {
        // This implementation very nearly mirrors `toLocalTimeType`
        // above in the beginning: we do a binary search to find transition
        // applicable for the given datetime. Except, we do it on wall clock
        // times instead of timestamps. And in particular, each transition
        // begins with a possibly ambiguous range of wall clock times
        // corresponding to either a "gap" or "fold" in time.
        val dtt = TzifDateTime.new(dt.year(), dt.month(), dt.day(), dt.hour(), dt.minute(), dt.second())
        val (starts, ends) = Pair(this.civilStarts(), this.civilEnds())
        check(!starts.isEmpty()) { "transitions is non-empty" }
        val thisIndex =
            run {
                val matchVal = starts.binarySearch(dtt)
                when {
                    matchVal is Result.Err<*, *> && matchVal.errValue() == 0 -> {
                        val errValueVal = matchVal.errValue()
                        error("impossible to come before DateTime::MIN")
                    }
                    matchVal is Result.Ok<*, *> -> {
                        val i = matchVal.okValue()
                        i
                    }
                    else -> {
                        val i1 = matchVal.errValue()
                        (i1.checkedSub(1) ?: error("i is non-zero"))
                    }
                }
            }
        check(thisIndex < starts.len())
        val thisOffset = this.localTimeType(thisIndex).offset
        // This is a little tricky, but we need to check for ambiguous civil
        // datetimes before possibly using the POSIX TZ string. Namely, a
        // datetime could be ambiguous with respect to the last transition,
        // and we should handle that according to the gap/fold determined for
        // that transition. We cover this case in tests in tz/mod.rs for the
        // Pacific/Honolulu time zone, whose last transition begins with a gap.
        run {
            val matchVal1 = this.transitionKind(thisIndex)
            when {
                matchVal1 == TzifTransitionKind.Gap && dtt < ends[thisIndex] -> {
                    // A gap/fold can only appear when there exists a previous
                    // transition.
                    val prevIndex = thisIndex.checkedSub(1)!!
                    val prevOffset = this.localTimeType(prevIndex).offset
                    return AmbiguousOffset.Gap(before = Offset.fromSecondsUnchecked(prevOffset), after = Offset.fromSecondsUnchecked(thisOffset))
                }
                matchVal1 == TzifTransitionKind.Fold && dtt < ends[thisIndex] -> {
                    // A gap/fold can only appear when there exists a previous
                    // transition.
                    val prevIndex1 = thisIndex.checkedSub(1)!!
                    val prevOffset1 = this.localTimeType(prevIndex1).offset
                    return AmbiguousOffset.Fold(before = Offset.fromSecondsUnchecked(prevOffset1), after = Offset.fromSecondsUnchecked(thisOffset))
                }
                else -> {}
            }
        }
        // The datetime given is not ambiguous with respect to any of the
        // transitions in the TZif data. But, if we matched at or after the
        // last transition, then we need to use the POSIX TZ string (which
        // could still return an ambiguous offset).
        if (thisIndex == starts.len() - 1) {
            when (val matchVal2 = this.posixTz()) {
                null -> {}
                else -> {
                    val tz = matchVal2
                    return tz.toAmbiguousKind(dt)
                }
            }
            // This case is unspecified according to RFC 8536. It means that
            // the given datetime exceeds all transitions *and* there is no
            // POSIX TZ string. So this can happen in V1 files for example.
            // But those should hopefully be essentially non-existent nowadays
            // (2024-03). In any case, we just fall through to using the last
            // transition, which does seem likely to be wrong ~half the time
            // in time zones with DST. But there really isn't much else we can
            // do I think.
        }
        return AmbiguousOffset.Unambiguous(offset = Offset.fromSecondsUnchecked(thisOffset))
    }

    /**
     * Returns the timestamp of the most recent time zone transition prior
     * to the timestamp given. If one doesn't exist, `None` is returned.
     */
    public open fun previousTransition(ts: Timestamp): TimeZoneTransition? {
        check(!this.timestamps().isEmpty()) { "transitions is non-empty" }
        var timestamp = ts.asSecond()
        if (ts.subsecNanosecond() != 0) {
            timestamp = timestamp.saturatingAdd(1L)
        }
        val search = this.timestamps().binarySearch(timestamp)
        val index =
            when (search) {
                is Result.Ok<*, *> -> {
                    val i = search.okValue()
                    (i.checkedSub(1) ?: return null)
                }
                is Result.Err<*, *> -> {
                    val i1 = search.errValue()
                    (i1.checkedSub(1) ?: return null)
                }
            }
        val index1 =
            if (index == 0) {
                // The first transition is a dummy that we insert, so if we land on
                // it here, treat it as if it doesn't exist.
                return null
            } else if (index == this.timestamps().len() - 1) {
                when (val matchVal = this.posixTz()) {
                    null -> {}
                    else -> {
                        val posixTz = matchVal
                        // Since the POSIX TZ must be consistent with the last
                        // transition, it must be the case that tzifLast <=
                        // posixPrevTrans in all cases. So the transition according
                        // to the POSIX TZ is always correct here.
                        //
                        // What if this returns `None` though? I'm not sure in which
                        // cases that could matter, and I think it might be a violation
                        // of the TZif format if it does.
                        return posixTz.previousTransition(ts)
                    }
                }
                index
            } else {
                index
            }
        val timestamp1 = this.timestamps()[index1]
        val typ = this.localTimeType(index1)
        return TimeZoneTransition(timestamp = Timestamp.constant(timestamp1, 0), offset = Offset.fromSecondsUnchecked(typ.offset), abbrev = this.designation(typ), dst = Dst.from(typ.isDst))
    }

    /**
     * Returns the timestamp of the soonest time zone transition after the
     * timestamp given. If one doesn't exist, `None` is returned.
     */
    public open fun nextTransition(ts: Timestamp): TimeZoneTransition? {
        check(!this.timestamps().isEmpty()) { "transitions is non-empty" }
        val timestamp = ts.asSecond()
        val search = this.timestamps().binarySearch(timestamp)
        val index =
            when (search) { is Result.Ok<*, *> -> {
                val i = search.okValue()
                (i.checkedAdd(1) ?: return null)
            }; is Result.Err<*, *> -> {
                val i1 = search.errValue()
                i1
            } }
        val index1 =
            if (index == 0) {
                // The first transition is a dummy that we insert, so if we land on
                // it here, treat it as if it doesn't exist.
                return null
            } else if (index >= this.timestamps().len() - 1) {
                when (val matchVal = this.posixTz()) {
                    null -> {}
                    else -> {
                        val posixTz = matchVal
                        // Since the POSIX TZ must be consistent with the last
                        // transition, it must be the case that next.timestamp <=
                        // posixNextTans in all cases. So the transition according to
                        // the POSIX TZ is always correct here.
                        //
                        // What if this returns `None` though? I'm not sure in which
                        // cases that could matter, and I think it might be a violation
                        // of the TZif format if it does.
                        return posixTz.nextTransition(ts)
                    }
                }
                this.timestamps().len() - 1
            } else {
                index
            }
        val timestamp1 = this.timestamps()[index1]
        val typ = this.localTimeType(index1)
        return TimeZoneTransition(timestamp = Timestamp.constant(timestamp1, 0), offset = Offset.fromSecondsUnchecked(typ.offset), abbrev = this.designation(typ), dst = Dst.from(typ.isDst))
    }

    public open fun designation(typ: TzifLocalTimeType): String {
        // OK because we verify that the designation range on every local
        // time type is a valid range into `self.designations`.
        return this.designations()[typ.designation()]
    }

    public open fun localTimeType(transitionIndex: Int): TzifLocalTimeType {
        // OK because we require that `typeIndex` always points to a valid
        // local time type.
        return this.types()[Int.from(this.infos()[transitionIndex].typeIndex)]
    }

    public open fun transitionKind(transitionIndex: Int): TzifTransitionKind = this.infos()[transitionIndex].kind

    public open fun posixTz(): PosixTimeZone? = this.posixTz

    public open fun designations(): String = this.inner.fixed.designations.asRef()

    public open fun types(): List<TzifLocalTimeType> = this.inner.types.asRef()

    public open fun timestamps(): List<Long> = this.inner.transitions.timestamps.asRef()

    public open fun civilStarts(): List<TzifDateTime> = this.inner.transitions.civilStarts.asRef()

    public open fun civilEnds(): List<TzifDateTime> = this.inner.transitions.civilEnds.asRef()

    public open fun infos(): List<TzifTransitionInfo> = this.inner.transitions.infos.asRef()

    public companion object
}

/**
 * Converts from the shared-but-internal API for use in proc macros.
 *
 * This specifically works in a `const` context. And it requires that
 * caller to pass in the parsed `Tzif` in its fixed form along with the
 * variable length local time types and transitions. (Technically, the
 * TZ identifier and the designations are also variable length despite
 * being parsed of `TzifFixed`, but in practice they can be handled just
 * fine via `String`.)
 *
 * Notice that the `types` and `transitions` are *not* from the `shared`
 * API, but rather, from the types defined in this module. They have to
 * be this way because there's a conversion step that occurs. In practice,
 * this sort of thing is embedded as a literal in source code via a proc
 * macro. Like this:
 *
 * ```text
 * static TZIF: Tzif<&str, &str, &[LocalTimeType], &[Transition]> =
 *     Tzif.fromSharedConst(
 *         shared.TzifFixed {
 *             name: Some("America/NewYork"),
 *             version: b'3',
 *             checksum: 0xDEADBEEF,
 *             designations: "ESTEDT",
 *             posixTz: None,
 *         },
 *         &[
 *             shared.TzifLocalTimeType {
 *                 offset: -5 * 60 * 60,
 *                 isDst: false,
 *                 designation: 0..3,
 *                 indicator: shared.TzifIndicator.LocalWall,
 *             }.toJiff(),
 *         ],
 *         &[
 *             shared.TzifTransition {
 *                 timestamp: 123456789,
 *                 typeIndex: 0,
 *             }.toJiff(-5, -5),
 *         ],
 *     );
 * ```
 *
 * Or something like that anyway. The point is, our `static` slices are
 * variable length and they need to be the right types. At least, I
 * couldn't see a simpler way to arrange this.
 */
public fun TzifStatic.Companion.fromSharedConst(sh: io.github.kotlinmania.jiff.shared.TzifStatic): TzifStatic {
    val posixTz1 =
        when (val matchVal = sh.fixed.posixTz) {
            null -> null
            else -> {
                val posixTz = matchVal
                PosixTimeZone.fromSharedConst(posixTz)
            }
        }
    return Tzif(inner = sh, posixTz = posixTz1)
}

/**
 * Parses the given data as a TZif formatted file.
 *
 * The name given is attached to the `Tzif` value returned, but is
 * otherwise not significant.
 *
 * If the given data is not recognized to be valid TZif, then an error is
 * returned.
 *
 * In general, callers may assume that it is safe to pass arbitrary or
 * even untrusted data to this function and count on it not panicking
 * or using resources that aren't limited to a small constant factor of
 * the size of the data itself. That is, callers can reliably limit the
 * resources used by limiting the size of the data given to this parse
 * function.
 */
public fun TzifOwned.Companion.parse(name: String?, bytes: List<UByte>): Result<TzifOwned, Error> {
    val sh = when (val tryResult = io.github.kotlinmania.jiff.shared.TzifOwned.parse(name, bytes).mapErr(Error::shared)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<TzifOwned, Error>(tryResult.errValue()) }
    return Result.Ok<TzifOwned, Error>(Tzif.fromSharedOwned(sh))
}

/**
 * Converts from the shared-but-internal API for use in proc macros.
 *
 * This is not `const` since it accepts owned values on the heap for
 * variable length data inside `Tzif`.
 */
public fun TzifOwned.Companion.fromSharedOwned(sh: io.github.kotlinmania.jiff.shared.TzifOwned): TzifOwned {
    val posixTz1 =
        when (val matchVal = sh.fixed.posixTz) {
            null -> null
            else -> {
                val posixTz = matchVal
                PosixTimeZone.fromSharedOwned(posixTz)
            }
        }
    return Tzif(inner = sh, posixTz = posixTz1)
}

public fun <Abbrev, Types, Timestamps, Starts, Ends, Infos> Tzif<Str, Abbrev, Types, Timestamps, Starts, Ends, Infos>.eq(rhs: Tzif<Str, Abbrev, Types, Timestamps, Starts, Ends, Infos>): Boolean = this.inner.fixed.name.asRef().map({ n -> n.asRef() }) == rhs.inner.fixed.name.asRef().map({ n -> n.asRef() }) && this.inner.fixed.checksum == rhs.inner.fixed.checksum

public fun TzifLocalTimeType.designation(): IntRange = Int.from(this.designation.first) until Int.from(this.designation.second)

public fun TzifIndicator.fmt(f: StringBuilder) {
    when (this) {
        TzifIndicator.LocalWall -> f.append("local/wall")
        TzifIndicator.LocalStandard -> f.append("local/std")
        TzifIndicator.UTStandard -> f.append("ut/std")
    }
}

/**
 * Does a quick check that returns true if the data might be in TZif format.
 *
 * It is possible that this returns true even if the given data is not in TZif
 * format. However, it is impossible for this to return false when the given
 * data is TZif. That is, a false positive is allowed but a false negative is
 * not.
 */
public fun isPossiblyTzif(data: List<UByte>): Boolean = data.startsWith("TZif".encodeToByteArray())
