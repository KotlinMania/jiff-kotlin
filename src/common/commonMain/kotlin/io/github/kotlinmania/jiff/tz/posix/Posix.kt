// port-lint: source tz/posix.rs
package io.github.kotlinmania.jiff.tz.posix

import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.shared.util.arraystr.Abbreviation
import io.github.kotlinmania.jiff.shared.util.escape.Bytes
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.ambiguous.AmbiguousOffset
import io.github.kotlinmania.jiff.tz.offset.Dst
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.tz.timezone.TimeZoneAbbreviation
import io.github.kotlinmania.jiff.tz.timezone.TimeZoneOffsetInfo
import io.github.kotlinmania.jiff.tz.timezone.TimeZoneTransition
import io.github.kotlinmania.jiff.util.parse.osStrBytes
import io.github.kotlinmania.rustlang.core.mem.get
import io.github.kotlinmania.rustlang.core.result.Result

// Provides a parser for [POSIX's `TZ` environment variable][posix-env].
//
// NOTE: Sadly, at time of writing, the actual parser is in `src / shared / posix.rs`.
// This is so it can be shared (via simple code copying) with proc macros like
// the one found in `jiff - tzdb - static`. The parser populates a "lowest common
// denominator" data type. In normal use in Jiff, this type is converted into
// the types defined below. This module still does provide the various time zone
// operations. Only the parsing is written elsewhere.
//
// The `TZ` environment variable is most commonly used to set a time zone. For
// example, `TZ = America / NewYork`. But it can also be used to tersely define DST
// transitions. Moreover, the format is not just used as an environment variable,
// but is also included at the end of TZif files (version 2 or greater). The IANA
// Time Zone Database project also [documents the `TZ` variable][iana-env] with
// a little more commentary.
//
// Note that we (along with pretty much everyone else) don't strictly follow
// POSIX here. Namely, `TZ = America / NewYork` isn't a POSIX compatible usage,
// and I believe it technically should be `TZ =: America / NewYork`. Nevertheless,
// apparently some group of people (IANA folks?) decided `TZ = America / NewYork`
// should be fine. From the [IANA `theory.html` documentation][iana-env]:
//
// > It was recognized that allowing the TZ environment variable to take on values
// > such as America/NewYork' might cause "old" programs (that expect TZ to have
// > a certain form) to operate incorrectly; consideration was given to using
// > some other environment variable (for example, TIMEZONE) to hold the string
// > used to generate the TZif file's name. In the end, however, it was decided
// > to continue using TZ: it is widely used for time zone purposes; separately
// > maintaining both TZ and TIMEZONE seemed a nuisance; and systems where "new"
// > forms of TZ might cause problems can simply use legacy TZ values such as
// > "EST5EDT" which can be used by "new" programs as well as by "old" programs
// > that assume pre-POSIX TZ values.
//
// Indeed, even [musl subscribes to this behavior][musl-env]. So that's what we do
// here too.
//
// Note that a POSIX time zone like `EST5` corresponds to the UTC offset `- 05: 00`,
// and `GMT - 4` corresponds to the UTC offset `+ 04: 00`. Yes, it's backwards. How
// fun.
//
// # IANA v3+ Support
//
// While this module and many of its types are directly associated with POSIX,
// this module also plays a supporting role for `TZ` strings in the IANA TZif
// binary format for versions 2 and greater. Specifically, for versions 3 and
// greater, some minor extensions are supported here via `IanaTz.parse`. But
// using `PosixTz.parse` is limited to parsing what is specified by POSIX.
// Nevertheless, we generally use `IanaTz.parse` everywhere, even when parsing
// the `TZ` environment variable. The reason for this is that it seems to be what
// other programs do in practice (for example, GNU date).
//
// # `no - std` and `no - alloc` support
//
// A big part of this module works fine in core-only environments. But because
// core-only environments provide means of indirection, and embedding a
// `PosixTimeZone` into a `TimeZone` without indirection would use up a lot of
// space (and thereby make `Zoned` quite chunky), we provide core-only support
// principally through a proc macro. Namely, a `PosixTimeZone` can be parsed by
// the proc macro and then turned into static data.
//
// POSIX time zone support isn't explicitly provided directly as a public API
// for core-only environments, but is implicitly supported via TZif. (Since TZif
// data contains POSIX time zone strings.)
//
// [posix-env]: https://pubs.opengroup.org/onlinepubs/9699919799/basedefs/V1Chap08.html#tag0803
// [iana-env]: https://data.iana.org/time-zones/tzdb-2024a/theory.html#functions
// [musl-env]: https://wiki.musl-libc.org/environment-variables

/**
 * The result of parsing the POSIX `TZ` environment variable.
 *
 * A `TZ` variable can either be a time zone string with an optional DST
 * transition rule, or it can begin with a `:` followed by an arbitrary set of
 * bytes that is implementation defined.
 *
 * In practice, the content following a `:` is treated as an IANA time zone
 * name. Moreover, even if the `TZ` string doesn't start with a `:` but
 * corresponds to a IANA time zone name, then it is interpreted as such.
 * (See the module docs.) However, this type only encapsulates the choices
 * strictly provided by POSIX: either a time zone string with an optional DST
 * transition rule, or an implementation defined string with a `:` prefix. If,
 * for example, `TZ = "America/NewYork"`, then that case isn't encapsulated by
 * this type. Callers needing that functionality will need to handle the error
 * returned by parsing this type and layer their own semantics on top.
 */
public sealed class PosixTzEnv {
    /**
     * A valid POSIX time zone with an optional DST transition rule.
     */
    public class Rule internal constructor(valueCtorArg: PosixTimeZoneOwned) : PosixTzEnv() {
        public var value: PosixTimeZoneOwned = valueCtorArg
            internal set

        public operator fun component1(): PosixTimeZoneOwned = this.value

        public fun copy(value: PosixTimeZoneOwned = this.value): Rule = Rule(valueCtorArg = value)

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Rule) return false
            if (this.value != other.value) return false
            return true
        }

        override fun hashCode(): Int = this.value.hashCode()

        public companion object {
            public operator fun invoke(
                value: PosixTimeZoneOwned,
            ): Rule = Rule(
                valueCtorArg = value,
            )
        }
    }
    /**
     * An implementation defined string. This occurs when the `TZ` value
     * starts with a `:`. The string returned here does not include the `:`.
     */
    public data class Implementation(public var value: String) : PosixTzEnv()

    public fun rustEquals(other: PosixTzEnv): Boolean = this == other

    public open fun fmt(f: StringBuilder) {
        when (this) {
            is PosixTzEnv.Rule -> {
                val (tz) = this as PosixTzEnv.Rule
                f.append("$tz")
            }
            is PosixTzEnv.Implementation -> {
                val (imp) = this as PosixTzEnv.Implementation
                f.append(":$imp")
            }
        }
    }

    public companion object {
        /**
         * Parse a POSIX `TZ` environment variable string from the given bytes.
         */
        public fun parse(bytes: AsRef<List<UByte>>): Result<PosixTzEnv, Error> {
            val bytes1 = bytes.asRef()
            return if (bytes1.get(0) == 58u.toUByte()) {
                val string = when (val tryResult = String.fromUtf8(bytes1[1 until bytes1.size])) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<PosixTzEnv, Error>(err("POSIX time zone string with a ':' prefix contains invalid UTF-8: {:?}", Bytes(bytes1[1 until bytes1.size]))) }
                Result.Ok<PosixTzEnv, Error>(PosixTzEnv.Implementation(string.into()))
            } else {
                PosixTimeZone.parse(bytes1).map({ PosixTzEnv.Rule(it) })
            }
        }

        /**
         * Parse a POSIX `TZ` environment variable string from the given `OsStr`.
         */
        public fun parseOsStr(osstr: AsRef<OsStr>): Result<PosixTzEnv, Error> {
            return PosixTzEnv.parse(when (val tryResult = osStrBytes(osstr.asRef())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<PosixTzEnv, Error>(tryResult.errValue()) })
        }
    }
}

/**
 * An owned POSIX time zone.
 *
 * That is, a POSIX time zone whose abbreviations are inlined into the
 * representation. As opposed to a static POSIX time zone whose abbreviations
 * are `String`.
 */
public typealias PosixTimeZoneOwned = PosixTimeZone<Abbreviation>

/**
 * An owned POSIX time zone whose abbreviations are `String`.
 */
public typealias PosixTimeZoneStatic = PosixTimeZone<String>

// NOT part of Jiff's public API
// This ensures the alignment of this type is always *at least* 8 bytes. This
// is required for the pointer tagging inside of `TimeZone` to be sound. At
// time of writing (2024-02-24), this explicit `repr` isn't required on 64-bit
// systems since the type definition is such that it will have an alignment of
// at least 8 bytes anyway. But this *is* required for 32-bit systems, where
// the type definition at present only has an alignment of 4 bytes.

/**
 * A POSIX time zone.
 *
 * # On "reasonable" POSIX time zones
 *
 * Jiff only supports "reasonable" POSIX time zones. A "reasonable" POSIX time
 * zone is a POSIX time zone that has a DST transition rule _when_ it has a
 * DST time zone abbreviation. Without the transition rule, it isn't possible
 * to know when DST starts and stops.
 *
 * POSIX technically allows a DST time zone abbreviation *without* a
 * transition rule, but the behavior is literally unspecified. So Jiff just
 * rejects them.
 *
 * Note that if you're confused as to why Jiff accepts `TZ = EST5EDT` (where
 * `EST5EDT` is an example of an _unreasonable_ POSIX time zone), that's
 * because Jiff rejects `EST5EDT` and instead attempts to use it as an IANA
 * time zone identifier. And indeed, the IANA Time Zone Database contains an
 * entry for `EST5EDT` (presumably for legacy reasons).
 *
 * Also, we expect `TZ` strings parsed from IANA v2+ formatted `tzfile`s to
 * also be reasonable or parsing fails. This also seems to be consistent with
 * the [GNU C Library]'s treatment of the `TZ` variable: it only documents
 * support for reasonable POSIX time zone strings.
 *
 * Note that a V2 `TZ` string is precisely identical to a POSIX `TZ`
 * environment variable string. A V3 `TZ` string however supports signed DST
 * transition times, and hours in the range `0 ..= 167`. The V2 and V3 here
 * reference how `TZ` strings are defined in the TZif format specified by
 * [RFC 9636]. V2 is the original version of it straight from POSIX, where as
 * V3+ corresponds to an extension added to V3 (and newer versions) of the
 * TZif format. V3 is a superset of V2, so in practice, Jiff just permits
 * V3 everywhere.
 *
 * [GNU C Library]: https://www.gnu.org/software/libc/manual/2.25/htmlNode/TZ-Variable.html
 * [RFC 9636]: https://datatracker.ietf.org/doc/rfc9636/
 */
public open class PosixTimeZone<Abbrev>(
    public var inner: io.github.kotlinmania.jiff.shared.PosixTimeZone<Abbrev>,
) {
    public open fun clone(): PosixTimeZone<Abbrev> = PosixTimeZone(inner)

    /**
     * Returns the appropriate time zone offset to use for the given
     * timestamp.
     *
     * If you need information like whether the offset is in DST or not, or
     * the time zone abbreviation, then use `PosixTimeZone.toOffsetInfo`.
     * But that API may be more expensive to use, so only use it if you need
     * the additional data.
     */
    public open fun toOffset(timestamp: Timestamp): Offset = Offset.fromIoffsetConst(this.inner.toOffset(timestamp.toItimestampConst()))

    /**
     * Returns the appropriate time zone offset to use for the given
     * timestamp.
     *
     * This also includes whether the offset returned should be considered
     * to be "DST" or not, along with the time zone abbreviation (e.g., EST
     * for standard time in New York, and EDT for DST in New York).
     */
    public open fun toOffsetInfo(timestamp: Timestamp): TimeZoneOffsetInfo {
        val (ioff, abbrev, isDst) = this.inner.toOffsetInfo(timestamp.toItimestampConst())
        val offset = Offset.fromIoffsetConst(ioff)
        val abbreviation = TimeZoneAbbreviation.Borrowed(abbrev)
        return TimeZoneOffsetInfo(offset = offset, dst = Dst.from(isDst), abbreviation = abbreviation)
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
        val iamoff = this.inner.toAmbiguousKind(dt.toIdatetimeConst())
        return AmbiguousOffset.fromIambiguousOffsetConst(iamoff)
    }

    /**
     * Returns the timestamp of the most recent time zone transition prior
     * to the timestamp given. If one doesn't exist, `None` is returned.
     */
    public open fun previousTransition(timestamp: Timestamp): TimeZoneTransition? {
        val (its, ioff, abbrev, isDst) = (this.inner.previousTransition(timestamp.toItimestampConst()) ?: return null)
        val timestamp1 = Timestamp.fromItimestampConst(its)
        val offset = Offset.fromIoffsetConst(ioff)
        val dst = Dst.from(isDst)
        return TimeZoneTransition(timestamp = timestamp1, offset = offset, abbrev = abbrev, dst = dst)
    }

    /**
     * Returns the timestamp of the soonest time zone transition after the
     * timestamp given. If one doesn't exist, `None` is returned.
     */
    public open fun nextTransition(timestamp: Timestamp): TimeZoneTransition? {
        val (its, ioff, abbrev, isDst) = (this.inner.nextTransition(timestamp.toItimestampConst()) ?: return null)
        val timestamp1 = Timestamp.fromItimestampConst(its)
        val offset = Offset.fromIoffsetConst(ioff)
        val dst = Dst.from(isDst)
        return TimeZoneTransition(timestamp = timestamp1, offset = offset, abbrev = abbrev, dst = dst)
    }

    public companion object
}

/**
 * Parse a IANA tzfile v3+ `TZ` string from the given bytes.
 */
public fun PosixTimeZone.Companion.parse(bytes: AsRef<List<UByte>>): Result<PosixTimeZoneOwned, Error> {
    val bytes1 = bytes.asRef()
    val inner =
        when (val tryResult = io.github.kotlinmania.jiff.shared.PosixTimeZone.parse(bytes1.asRef()).mapErr(Error::shared).mapErr({ e ->
            e.context(err("invalid POSIX TZ string {:?}", Bytes(bytes1)))
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<PosixTimeZoneOwned, Error>(tryResult.errValue()) }
    return Result.Ok<PosixTimeZoneOwned, Error>(PosixTimeZone(inner = inner))
}

/**
 * Like `parse`, but parses a POSIX TZ string from a prefix of the
 * given input. And remaining input is returned.
 */
public fun PosixTimeZone.Companion.parsePrefix(bytes: List<UByte>): Result<Pair<PosixTimeZoneOwned, List<UByte>>, Error> {
    val bytes1 = bytes
    val (inner, remaining) =
        when (val tryResult = io.github.kotlinmania.jiff.shared.PosixTimeZone.parsePrefix(bytes1.asRef()).mapErr(Error::shared).mapErr({ e ->
            e.context(err("invalid POSIX TZ string {:?}", Bytes(bytes1)))
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Pair<PosixTimeZoneOwned, List<UByte>>, Error>(tryResult.errValue()) }
    return Result.Ok<Pair<PosixTimeZoneOwned, List<UByte>>, Error>(Pair(PosixTimeZone(inner = inner), remaining))
}

/**
 * Converts from the shared-but-internal API for use in proc macros.
 */
public fun PosixTimeZone.Companion.fromSharedOwned(sh: io.github.kotlinmania.jiff.shared.PosixTimeZone<Abbreviation>): PosixTimeZoneOwned = PosixTimeZone(inner = sh)

/**
 * Converts from the shared-but-internal API for use in proc macros.
 *
 * This works in a `const` context by requiring that the time zone
 * abbreviations are `static` strings. This is used when converting
 * code generated by a proc macro to this Jiff internal type.
 */
public fun PosixTimeZone.Companion.fromSharedConst(sh: io.github.kotlinmania.jiff.shared.PosixTimeZone<String>): PosixTimeZoneStatic = PosixTimeZone(inner = sh)

public fun PosixTimeZone<Abbrev>.fmt(f: StringBuilder) {
    f.append((this.inner).toString())
}
