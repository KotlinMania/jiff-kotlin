package io.github.kotlinmania.jiff.shared

import io.github.kotlinmania.jiff.tz.posix.PosixTimeZoneStatic
import io.github.kotlinmania.jiff.tz.posix.fromSharedConst

public open class Tzif<Str, Abbrev, Types, Timestamps, Starts, Ends, Infos>(
    public var fixed: TzifFixed<Str, Abbrev>,
    public var types: Types,
    public var transitions: TzifTransitions<Timestamps, Starts, Ends, Infos>,
) {
    public open fun clone(): Tzif<Str, Abbrev, Types, Timestamps, Starts, Ends, Infos> = Tzif(fixed, types, transitions)

    public companion object
}

public open class TzifFixed<Str, Abbrev>(
    public var name: Str?,
    /**
     * An ASCII byte corresponding to the version number. So, 0x50 is '2'.
     *
     * This is unused. It's only used in `test` compilation for emitting
     * diagnostic data about TZif files. If we really need to use this, we
     * should probably just convert it to an actual integer.
     */
    public var version: UByte,
    public var checksum: UInt,
    public var designations: Str,
    public var posixTz: PosixTimeZone<Abbrev>?,
) {
    public open fun clone(): TzifFixed<Str, Abbrev> = TzifFixed(name, version, checksum, designations, posixTz)

    public companion object
}

public open class TzifLocalTimeType(
    public var offset: Int,
    public var isDst: Boolean,
    public var designation: Pair<UByte, UByte>,
    // inclusive..exclusive
    public var indicator: TzifIndicator,
) {
    public open fun clone(): TzifLocalTimeType = TzifLocalTimeType(offset, isDst, designation, indicator)

    public companion object
}

/**
 * The set of transitions in TZif data, laid out in column orientation.
 *
 * The column orientation is used to make TZ lookups faster. Specifically,
 * for finding an offset for a timestamp, we do a binary search on
 * `timestamps`. For finding an offset for a local datetime, we do a binary
 * search on `civilStarts`. By making these two distinct sequences with
 * nothing else in them, we make them as small as possible and thus improve
 * cache locality.
 *
 * All sequences in this type are in correspondence with one another. They
 * are all guaranteed to have the same length.
 */
public open class TzifTransitions<Timestamps, Starts, Ends, Infos>(
    /**
     * The timestamp at which this transition begins.
     */
    public var timestamps: Timestamps,
    /**
     * The wall clock time for when a transition begins.
     */
    public var civilStarts: Starts,
    /**
     * The wall clock time for when a transition ends.
     *
     * This is only non-zero when the transition kind is a gap or a fold.
     */
    public var civilEnds: Ends,
    /**
     * Any other relevant data about a transition, such as its local type
     * index and the transition kind.
     */
    public var infos: Infos,
) {
    public open fun clone(): TzifTransitions<Timestamps, Starts, Ends, Infos> = TzifTransitions(timestamps, civilStarts, civilEnds, infos)

    public companion object
}

/**
 * TZif transition info beyond the timestamp and civil datetime.
 *
 * For example, this contains a transition's "local type index," which in
 * turn gives access to the offset (among other metadata) for that transition.
 */
public open class TzifTransitionInfo(
    /**
     * The index into the sequence of local time type records. This is what
     * provides the correct offset (from UTC) that is active beginning at
     * this transition.
     */
    public var typeIndex: UByte,
    /**
     * The boundary condition for quickly determining if a given wall clock
     * time is ambiguous (i.e., falls in a gap or a fold).
     */
    public var kind: TzifTransitionKind,
) {
    public open fun clone(): TzifTransitionInfo = TzifTransitionInfo(typeIndex, kind)

    public companion object
}

/**
 * The representation we use to represent a civil datetime.
 *
 * We don't use `shared.util.itime.IDateTime` here because we specifically
 * do not need to represent fractional seconds. This lets us easily represent
 * what we need in 8 bytes instead of the 12 bytes used by `IDateTime`.
 *
 * Moreover, we pack the fields into a single `Long` to make comparisons
 * extremely cheap. This is especially useful since we do a binary search on
 * `[TzifDateTime]` when doing a TZ lookup for a civil datetime.
 */
public open class TzifDateTime(
    public var bits: Long,
) {
    public open fun clone(): TzifDateTime = TzifDateTime(bits)

    public open fun year(): Short = ((this.bits.toULong() shr 48).toUShort()).toShort()

    public open fun month(): Byte = ((this.bits.toULong() shr 40).toUByte()).toByte()

    public open fun day(): Byte = ((this.bits.toULong() shr 32).toUByte()).toByte()

    public open fun hour(): Byte = ((this.bits.toULong() shr 24).toUByte()).toByte()

    public open fun minute(): Byte = ((this.bits.toULong() shr 16).toUByte()).toByte()

    public open fun second(): Byte = ((this.bits.toULong() shr 8).toUByte()).toByte()

    public companion object {
        public val ZERO: TzifDateTime = TzifDateTime.new(0, 0, 0, 0, 0, 0)

        public fun new(year: Short, month: Byte, day: Byte, hour: Byte, minute: Byte, second: Byte): TzifDateTime {
            // TzifDateTime ( year, month, day, hour, minute, second )
            var bits = (year.toULong()) shl 48
            bits = bits or ((month.toULong()) shl 40)
            bits = bits or ((day.toULong()) shl 32)
            bits = bits or ((hour.toULong()) shl 24)
            bits = bits or ((minute.toULong()) shl 16)
            bits = bits or ((second.toULong()) shl 8)
            // The least significant 8 bits remain 0.
            return TzifDateTime(bits = bits.toLong())
        }
    }
}

public open class PosixTimeZone<Abbrev>(
    public var stdAbbrev: Abbrev,
    public var stdOffset: PosixOffset,
    public var dst: PosixDst<Abbrev>?,
) {
    public open fun clone(): PosixTimeZone<Abbrev> = PosixTimeZone(stdAbbrev, stdOffset, dst)

    public companion object
}

// only-jiff-end
// only-jiff-start
public fun PosixTimeZone<String>.intoJiff(): PosixTimeZoneStatic = io.github.kotlinmania.jiff.tz.posix.PosixTimeZone.fromSharedConst(this)

public open class PosixDst<Abbrev>(
    public var abbrev: Abbrev,
    public var offset: PosixOffset,
    public var rule: PosixRule,
) {
    public open fun clone(): PosixDst<Abbrev> = PosixDst(abbrev, offset, rule)

    public companion object
}

public open class PosixRule(
    public var start: PosixDayTime,
    public var end: PosixDayTime,
) {
    public open fun clone(): PosixRule = PosixRule(start, end)

    public companion object
}

public open class PosixDayTime(
    public var date: PosixDay,
    public var time: PosixTime,
) {
    public open fun clone(): PosixDayTime = PosixDayTime(date, time)

    public companion object
}

public open class PosixTime(
    public var second: Int,
) {
    public open fun clone(): PosixTime = PosixTime(second)

    public companion object
}

public open class PosixOffset(
    public var second: Int,
) {
    public open fun clone(): PosixOffset = PosixOffset(second)

    public companion object
}
