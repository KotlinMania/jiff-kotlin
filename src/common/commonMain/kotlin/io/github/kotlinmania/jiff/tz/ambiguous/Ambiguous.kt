// port-lint: source tz/ambiguous.rs
package io.github.kotlinmania.jiff.tz.ambiguous

import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.error.withContext
import io.github.kotlinmania.jiff.shared.util.itime.IAmbiguousOffset
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.core.result.Result

/**
 * Configuration for resolving ambiguous datetimes in a particular time zone.
 *
 * This is useful for specifying how to disambiguate ambiguous datetimes at
 * runtime. For example, as configuration for parsing [Zoned] values via
 * [`fmt.temporal.DateTimeParser.disambiguation`](fmt.temporal.DateTimeParser.disambiguation).
 *
 * Note that there is no difference in using
 * `Disambiguation.Compatible.disambiguate(ambiguousTimestamp)` and
 * `ambiguousTimestamp.compatible()`. They are equivalent. The purpose of
 * this enum is to expose the disambiguation strategy as a runtime value for
 * configuration purposes.
 *
 * The default value is `Disambiguation.Compatible`, which matches the
 * behavior specified in [RFC 5545 (iCalendar)]. Namely, when an ambiguous
 * datetime is found in a fold (the clocks are rolled back), then the earlier
 * time is selected. And when an ambiguous datetime is found in a gap (the
 * clocks are skipped forward), then the later time is selected.
 *
 * This enum is non-exhaustive so that other forms of disambiguation may be
 * added in semver compatible releases.
 *
 * [RFC 5545 (iCalendar)]: https://datatracker.ietf.org/doc/html/rfc5545
 *
 * # Example
 *
 * This example shows the default disambiguation mode ("compatible") when
 * given a datetime that falls in a "gap" (i.e., a forwards DST transition).
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 * import jiff.tz
 * import jiff.tz.Disambiguation
 * import jiff.tz.db
 * import jiff.tz.offset
 *
 * val newyork = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val ambiguous = newyork.toAmbiguousZoned(date(2024, 3, 10).at(2, 30, 0, 0))
 * // NOTE: This is identical to `ambiguous.compatible()`.
 * val zdt = when (val tryResult = ambiguous.disambiguate(Disambiguation.Compatible)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(zdt.datetime() == date(2024, 3, 10).at(3, 30, 0, 0))
 * // In compatible mode, forward transitions select the later
 * // time. In the EST->EDT transition, that's the -04 (EDT) offset.
 * check(zdt.offset() == offset(-4))
 * return Result.Ok(Unit)
 * ```
 *
 * # Example: parsing
 *
 * This example shows how to set the disambiguation configuration while
 * parsing a [Zoned] datetime. In this example, we always prefer the earlier
 * time.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 * import jiff.fmt.temporal.DateTimeParser
 * import jiff.tz
 * import jiff.tz.Disambiguation
 * import jiff.tz.offset
 *
 * var PARSER: DateTimeParser = DateTimeParser.new().disambiguation(Disambiguation.Earlier)
 * val zdt = when (val tryResult = PARSER.parseZoned("2024-03-10T02:30[America/NewYork]")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * // In earlier mode, forward transitions select the earlier time, unlike
 * // in compatible mode. In this case, that's the pre-DST offset of -05.
 * check(zdt.datetime() == date(2024, 3, 10).at(1, 30, 0, 0))
 * check(zdt.offset() == offset(-5))
 * return Result.Ok(Unit)
 * ```
 */
public sealed class Disambiguation {
    /**
     * In a backward transition, the earlier time is selected. In forward
     * transition, the later time is selected.
     *
     * This is equivalent to [AmbiguousTimestamp.compatible] and
     * [AmbiguousZoned.compatible].
     */
    public data object Compatible : Disambiguation()
    /**
     * The earlier time is always selected.
     *
     * This is equivalent to [AmbiguousTimestamp.earlier] and
     * [AmbiguousZoned.earlier].
     */
    public data object Earlier : Disambiguation()
    /**
     * The later time is always selected.
     *
     * This is equivalent to [AmbiguousTimestamp.later] and
     * [AmbiguousZoned.later].
     */
    public data object Later : Disambiguation()
    /**
     * When an ambiguous datetime is encountered, this strategy will always
     * result in an error. This is useful if you need to require datetimes
     * from users to unambiguously refer to a specific instant.
     *
     * This is equivalent to [AmbiguousTimestamp.unambiguous] and
     * [AmbiguousZoned.unambiguous].
     */
    public data object Reject : Disambiguation()

    private fun kmDiscriminant(): Int =
        when (this) {
        Compatible -> 0
        Earlier -> 1
        Later -> 2
        Reject -> 3
        }

    public fun toByte(): Byte = kmDiscriminant().toByte()

    public fun toUByte(): UByte = kmDiscriminant().toUByte()

    public fun toShort(): Short = kmDiscriminant().toShort()

    public fun toUShort(): UShort = kmDiscriminant().toUShort()

    public fun toInt(): Int = kmDiscriminant()

    public fun toUInt(): UInt = kmDiscriminant().toUInt()

    public fun toLong(): Long = kmDiscriminant().toLong()

    public fun toULong(): ULong = kmDiscriminant().toULong()
}

/**
 * A possibly ambiguous [Offset].
 *
 * An `AmbiguousOffset` is part of both [AmbiguousTimestamp] and
 * [AmbiguousZoned], which are created by
 * [TimeZone.toAmbiguousTimestamp] and
 * [TimeZone.toAmbiguousZoned], respectively.
 *
 * When converting a civil datetime in a particular time zone to a precise
 * instant in time (that is, either `Timestamp` or `Zoned`), then the primary
 * thing needed to form a precise instant in time is an [Offset]. The
 * problem is that some civil datetimes are ambiguous. That is, some do not
 * exist (because they fall into a gap, where some civil time is skipped),
 * or some are repeated (because they fall into a fold, where some civil time
 * is repeated).
 *
 * The purpose of this type is to represent that ambiguity when it occurs.
 * The ambiguity is manifest through the offset choice: it is either the
 * offset _before_ the transition or the offset _after_ the transition. This
 * is true regardless of whether the ambiguity occurs as a result of a gap
 * or a fold.
 *
 * It is generally considered very rare to need to inspect values of this
 * type directly. Instead, higher level routines like
 * [AmbiguousZoned.compatible] or [AmbiguousZoned.unambiguous] will
 * implement a strategy for you.
 *
 * # Example
 *
 * This example shows how the "compatible" disambiguation strategy is
 * implemented. Recall that the "compatible" strategy chooses the offset
 * corresponding to the civil datetime after a gap, and the offset
 * corresponding to the civil datetime before a gap.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 * import jiff.tz
 * import jiff.tz.AmbiguousOffset
 * import jiff.tz.db
 *
 * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val dt = date(2024, 3, 10).at(2, 30, 0, 0)
 * val offset1 = when (val matchVal = tz.toAmbiguousTimestamp(dt).offset()) {
 *     is AmbiguousOffset.Unambiguous -> {
 *         val offset = matchVal.offset
 *         offset
 *     }
 *     // This is counter-intuitive, but in order to get the civil datetime
 *     // *after* the gap, we need to select the offset from *before* the
 *     // gap.
 *     is AmbiguousOffset.Gap -> {
 *         val before = matchVal.before
 *         before
 *     }
 *     is AmbiguousOffset.Fold -> {
 *         val before1 = matchVal.before
 *         before1
 *     }
 * }
 * check(when (val tryResult = offset1.toTimestamp(dt)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-03-10T07:30:00Z")
 * return Result.Ok(Unit)
 * ```
 */
public sealed class AmbiguousOffset {
    /**
     * The offset for a particular civil datetime and time zone is
     * unambiguous.
     *
     * This is the overwhelmingly common case. In general, the only time this
     * case does not occur is when there is a transition to a different time
     * zone (rare) or to/from daylight saving time (occurs for 1 hour twice
     * in year in many geographic locations).
     */
    public data class Unambiguous(public var offset: Offset) : AmbiguousOffset()
    /**
     * The offset for a particular civil datetime and time zone is ambiguous
     * because there is a gap.
     *
     * This most commonly occurs when a civil datetime corresponds to an hour
     * that was "skipped" in a jump to DST (daylight saving time).
     */
    public data class Gap(public var before: Offset, public var after: Offset) : AmbiguousOffset()
    /**
     * The offset for a particular civil datetime and time zone is ambiguous
     * because there is a fold.
     *
     * This most commonly occurs when a civil datetime corresponds to an hour
     * that was "repeated" in a jump to standard time from DST (daylight
     * saving time).
     */
    public data class Fold(public var before: Offset, public var after: Offset) : AmbiguousOffset()

    public fun rustEquals(other: AmbiguousOffset): Boolean = this == other

    public companion object {
        public fun fromIambiguousOffsetConst(iaoff: IAmbiguousOffset): AmbiguousOffset =
            when (iaoff) {
                is IAmbiguousOffset.Unambiguous -> {
                    val offset = iaoff.offset
                    val offset1 = Offset.fromIoffsetConst(offset)
                    AmbiguousOffset.Unambiguous(offset = offset1)
                }
                is IAmbiguousOffset.Gap -> {
                    val before = iaoff.before
                    val after = iaoff.after
                    val before1 = Offset.fromIoffsetConst(before)
                    val after1 = Offset.fromIoffsetConst(after)
                    AmbiguousOffset.Gap(before = before1, after = after1)
                }
                is IAmbiguousOffset.Fold -> {
                    val before2 = iaoff.before
                    val after2 = iaoff.after
                    val before3 = Offset.fromIoffsetConst(before2)
                    val after3 = Offset.fromIoffsetConst(after2)
                    AmbiguousOffset.Fold(before = before3, after = after3)
                }
            }
    }
}

/**
 * A possibly ambiguous [Timestamp], created by
 * [TimeZone.toAmbiguousTimestamp].
 *
 * While this is called an ambiguous _timestamp_, the thing that is
 * actually ambiguous is the offset. That is, an ambiguous timestamp is
 * actually a pair of a [`civil.DateTime`](civil.DateTime) and an
 * [AmbiguousOffset].
 *
 * When the offset is ambiguous, it either represents a gap (civil time is
 * skipped) or a fold (civil time is repeated). In both cases, there are, by
 * construction, two different offsets to choose from: the offset from before
 * the transition and the offset from after the transition.
 *
 * The purpose of this type is to represent that ambiguity (when it occurs)
 * and enable callers to make a choice about how to resolve that ambiguity.
 * In some cases, you might want to reject ambiguity altogether, which is
 * supported by the [AmbiguousTimestamp.unambiguous] routine.
 *
 * This type provides four different out-of-the-box disambiguation strategies:
 *
 * * [AmbiguousTimestamp.compatible] implements the
 * [Disambiguation.Compatible] strategy. In the case of a gap, the offset
 * after the gap is selected. In the case of a fold, the offset before the
 * fold occurs is selected.
 * * [AmbiguousTimestamp.earlier] implements the
 * [Disambiguation.Earlier] strategy. This always selects the "earlier"
 * offset.
 * * [AmbiguousTimestamp.later] implements the
 * [Disambiguation.Later] strategy. This always selects the "later"
 * offset.
 * * [AmbiguousTimestamp.unambiguous] implements the
 * [Disambiguation.Reject] strategy. It acts as an assertion that the
 * offset is unambiguous. If it is ambiguous, then an appropriate error is
 * returned.
 *
 * The [AmbiguousTimestamp.disambiguate] method can be used with the
 * [Disambiguation] enum when the disambiguation strategy isn't known until
 * runtime.
 *
 * Note also that these aren't the only disambiguation strategies. The
 * [AmbiguousOffset] type, accessible via [AmbiguousTimestamp.offset],
 * exposes the full details of the ambiguity. So any strategy can be
 * implemented.
 *
 * # Example
 *
 * This example shows how the "compatible" disambiguation strategy is
 * implemented. Recall that the "compatible" strategy chooses the offset
 * corresponding to the civil datetime after a gap, and the offset
 * corresponding to the civil datetime before a gap.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 * import jiff.tz
 * import jiff.tz.AmbiguousOffset
 * import jiff.tz.db
 *
 * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val dt = date(2024, 3, 10).at(2, 30, 0, 0)
 * val offset1 = when (val matchVal = tz.toAmbiguousTimestamp(dt).offset()) {
 *     is AmbiguousOffset.Unambiguous -> {
 *         val offset = matchVal.offset
 *         offset
 *     }
 *     // This is counter-intuitive, but in order to get the civil datetime
 *     // *after* the gap, we need to select the offset from *before* the
 *     // gap.
 *     is AmbiguousOffset.Gap -> {
 *         val before = matchVal.before
 *         before
 *     }
 *     is AmbiguousOffset.Fold -> {
 *         val before1 = matchVal.before
 *         before1
 *     }
 * }
 * check(when (val tryResult = offset1.toTimestamp(dt)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-03-10T07:30:00Z")
 * return Result.Ok(Unit)
 * ```
 */
public open class AmbiguousTimestamp(
    public var dt: DateTime,
    internal var offset: AmbiguousOffset,
) {
    public open fun clone(): AmbiguousTimestamp = AmbiguousTimestamp(dt, offset)

    /**
     * Returns the civil datetime that was used to create this ambiguous
     * timestamp.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.db
     *
     * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val dt = date(2024, 7, 10).at(17, 15, 0, 0)
     * val ts = tz.toAmbiguousTimestamp(dt)
     * check(ts.datetime() == dt)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun datetime(): DateTime = this.dt

    /**
     * Returns the possibly ambiguous offset that is the ultimate source of
     * ambiguity.
     *
     * Most civil datetimes are not ambiguous, and thus, the offset will not
     * be ambiguous either. In this case, the offset returned will be the
     * [AmbiguousOffset.Unambiguous] variant.
     *
     * But, not all civil datetimes are unambiguous. There are exactly two
     * cases where a civil datetime can be ambiguous: when a civil datetime
     * does not exist (a gap) or when a civil datetime is repeated (a fold).
     * In both such cases, the _offset_ is the thing that is ambiguous as
     * there are two possible choices for the offset in both cases: the offset
     * before the transition (whether it's a gap or a fold) or the offset
     * after the transition.
     *
     * This type captures the fact that computing an offset from a civil
     * datetime in a particular time zone is in one of three possible states:
     *
     * 1. It is unambiguous.
     * 2. It is ambiguous because there is a gap in time.
     * 3. It is ambiguous because there is a fold in time.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.AmbiguousOffset
     * import jiff.tz.db
     * import jiff.tz.offset
     *
     * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Not ambiguous.
     * val dt = date(2024, 7, 15).at(17, 30, 0, 0)
     * val ts = tz.toAmbiguousTimestamp(dt)
     * check(ts.offset() == AmbiguousOffset.Unambiguous(offset = offset(-4)))
     * // Ambiguous because of a gap.
     * val dt1 = date(2024, 3, 10).at(2, 30, 0, 0)
     * val ts1 = tz.toAmbiguousTimestamp(dt1)
     * check(ts1.offset() == AmbiguousOffset.Gap(before = offset(-5), after = offset(-4)))
     * // Ambiguous because of a fold.
     * val dt2 = date(2024, 11, 3).at(1, 30, 0, 0)
     * val ts2 = tz.toAmbiguousTimestamp(dt2)
     * check(ts2.offset() == AmbiguousOffset.Fold(before = offset(-4), after = offset(-5)))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun offset(): AmbiguousOffset = this.offset

    /**
     * Returns true if and only if this possibly ambiguous timestamp is
     * actually ambiguous.
     *
     * This occurs precisely in cases when the offset is _not_
     * [AmbiguousOffset.Unambiguous].
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.AmbiguousOffset
     * import jiff.tz.db
     *
     * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Not ambiguous.
     * val dt = date(2024, 7, 15).at(17, 30, 0, 0)
     * val ts = tz.toAmbiguousTimestamp(dt)
     * check(!ts.isAmbiguous())
     * // Ambiguous because of a gap.
     * val dt1 = date(2024, 3, 10).at(2, 30, 0, 0)
     * val ts1 = tz.toAmbiguousTimestamp(dt1)
     * check(ts1.isAmbiguous())
     * // Ambiguous because of a fold.
     * val dt2 = date(2024, 11, 3).at(1, 30, 0, 0)
     * val ts2 = tz.toAmbiguousTimestamp(dt2)
     * check(ts2.isAmbiguous())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun isAmbiguous(): Boolean =
        !when (this.offset()) {
            is AmbiguousOffset.Unambiguous -> true
            else -> false
        }

    /**
     * Disambiguates this timestamp according to the
     * [Disambiguation.Compatible] strategy.
     *
     * If this timestamp is unambiguous, then this is a no-op.
     *
     * The "compatible" strategy selects the offset corresponding to the civil
     * time after a gap, and the offset corresponding to the civil time before
     * a fold. This is what is specified in [RFC 5545].
     *
     * [RFC 5545]: https://datatracker.ietf.org/doc/html/rfc5545
     *
     * # Errors
     *
     * This returns an error when the combination of the civil datetime
     * and offset would lead to a `Timestamp` outside of the
     * [Timestamp.Min] and [Timestamp.Max] limits. This only occurs
     * when the civil datetime is "close" to its own [DateTime.Min]
     * and [DateTime.Max] limits.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.db
     *
     * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Not ambiguous.
     * val dt = date(2024, 7, 15).at(17, 30, 0, 0)
     * val ts = tz.toAmbiguousTimestamp(dt)
     * check(when (val tryResult = ts.compatible()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-07-15T21:30:00Z")
     * // Ambiguous because of a gap.
     * val dt1 = date(2024, 3, 10).at(2, 30, 0, 0)
     * val ts1 = tz.toAmbiguousTimestamp(dt1)
     * check(when (val tryResult = ts1.compatible()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-03-10T07:30:00Z")
     * // Ambiguous because of a fold.
     * val dt2 = date(2024, 11, 3).at(1, 30, 0, 0)
     * val ts2 = tz.toAmbiguousTimestamp(dt2)
     * check(when (val tryResult = ts2.compatible()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-11-03T05:30:00Z")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun compatible(): Result<Timestamp, Error> {
        val offset1 =
            when (val matchVal = this.offset()) {
                is AmbiguousOffset.Unambiguous -> {
                    val offset = matchVal.offset
                    offset
                }
                is AmbiguousOffset.Gap -> {
                    val before = matchVal.before
                    before
                }
                is AmbiguousOffset.Fold -> {
                    val before1 = matchVal.before
                    before1
                }
            }
        return offset1.toTimestamp(this.dt)
    }

    /**
     * Disambiguates this timestamp according to the
     * [Disambiguation.Earlier] strategy.
     *
     * If this timestamp is unambiguous, then this is a no-op.
     *
     * The "earlier" strategy selects the offset corresponding to the civil
     * time before a gap, and the offset corresponding to the civil time
     * before a fold.
     *
     * # Errors
     *
     * This returns an error when the combination of the civil datetime
     * and offset would lead to a `Timestamp` outside of the
     * [Timestamp.Min] and [Timestamp.Max] limits. This only occurs
     * when the civil datetime is "close" to its own [DateTime.Min]
     * and [DateTime.Max] limits.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.db
     *
     * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Not ambiguous.
     * val dt = date(2024, 7, 15).at(17, 30, 0, 0)
     * val ts = tz.toAmbiguousTimestamp(dt)
     * check(when (val tryResult = ts.earlier()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-07-15T21:30:00Z")
     * // Ambiguous because of a gap.
     * val dt1 = date(2024, 3, 10).at(2, 30, 0, 0)
     * val ts1 = tz.toAmbiguousTimestamp(dt1)
     * check(when (val tryResult = ts1.earlier()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-03-10T06:30:00Z")
     * // Ambiguous because of a fold.
     * val dt2 = date(2024, 11, 3).at(1, 30, 0, 0)
     * val ts2 = tz.toAmbiguousTimestamp(dt2)
     * check(when (val tryResult = ts2.earlier()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-11-03T05:30:00Z")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun earlier(): Result<Timestamp, Error> {
        val offset1 =
            when (val matchVal = this.offset()) {
                is AmbiguousOffset.Unambiguous -> {
                    val offset = matchVal.offset
                    offset
                }
                is AmbiguousOffset.Gap -> {
                    val after = matchVal.after
                    after
                }
                is AmbiguousOffset.Fold -> {
                    val before = matchVal.before
                    before
                }
            }
        return offset1.toTimestamp(this.dt)
    }

    /**
     * Disambiguates this timestamp according to the
     * [Disambiguation.Later] strategy.
     *
     * If this timestamp is unambiguous, then this is a no-op.
     *
     * The "later" strategy selects the offset corresponding to the civil
     * time after a gap, and the offset corresponding to the civil time
     * after a fold.
     *
     * # Errors
     *
     * This returns an error when the combination of the civil datetime
     * and offset would lead to a `Timestamp` outside of the
     * [Timestamp.Min] and [Timestamp.Max] limits. This only occurs
     * when the civil datetime is "close" to its own [DateTime.Min]
     * and [DateTime.Max] limits.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.db
     *
     * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Not ambiguous.
     * val dt = date(2024, 7, 15).at(17, 30, 0, 0)
     * val ts = tz.toAmbiguousTimestamp(dt)
     * check(when (val tryResult = ts.later()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-07-15T21:30:00Z")
     * // Ambiguous because of a gap.
     * val dt1 = date(2024, 3, 10).at(2, 30, 0, 0)
     * val ts1 = tz.toAmbiguousTimestamp(dt1)
     * check(when (val tryResult = ts1.later()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-03-10T07:30:00Z")
     * // Ambiguous because of a fold.
     * val dt2 = date(2024, 11, 3).at(1, 30, 0, 0)
     * val ts2 = tz.toAmbiguousTimestamp(dt2)
     * check(when (val tryResult = ts2.later()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-11-03T06:30:00Z")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun later(): Result<Timestamp, Error> {
        val offset1 =
            when (val matchVal = this.offset()) {
                is AmbiguousOffset.Unambiguous -> {
                    val offset = matchVal.offset
                    offset
                }
                is AmbiguousOffset.Gap -> {
                    val before = matchVal.before
                    before
                }
                is AmbiguousOffset.Fold -> {
                    val after = matchVal.after
                    after
                }
            }
        return offset1.toTimestamp(this.dt)
    }

    /**
     * Disambiguates this timestamp according to the
     * [Disambiguation.Reject] strategy.
     *
     * If this timestamp is unambiguous, then this is a no-op.
     *
     * The "reject" strategy always returns an error when the timestamp
     * is ambiguous.
     *
     * # Errors
     *
     * This returns an error when the combination of the civil datetime
     * and offset would lead to a `Timestamp` outside of the
     * [Timestamp.Min] and [Timestamp.Max] limits. This only occurs
     * when the civil datetime is "close" to its own [DateTime.Min]
     * and [DateTime.Max] limits.
     *
     * This also returns an error when the timestamp is ambiguous.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.db
     *
     * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Not ambiguous.
     * val dt = date(2024, 7, 15).at(17, 30, 0, 0)
     * val ts = tz.toAmbiguousTimestamp(dt)
     * check(when (val tryResult = ts.later()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-07-15T21:30:00Z")
     * // Ambiguous because of a gap.
     * val dt1 = date(2024, 3, 10).at(2, 30, 0, 0)
     * val ts1 = tz.toAmbiguousTimestamp(dt1)
     * check(ts1.unambiguous().isErr())
     * // Ambiguous because of a fold.
     * val dt2 = date(2024, 11, 3).at(1, 30, 0, 0)
     * val ts2 = tz.toAmbiguousTimestamp(dt2)
     * check(ts2.unambiguous().isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun unambiguous(): Result<Timestamp, Error> {
        val offset1 =
            when (val matchVal = this.offset()) {
                is AmbiguousOffset.Unambiguous -> {
                    val offset = matchVal.offset
                    offset
                }
                is AmbiguousOffset.Gap -> {
                    val before = matchVal.before
                    val after = matchVal.after
                    return err(err("the datetime {dt} is ambiguous since it falls into a gap between offsets {before} and {after}", dt = this.dt))
                }
                is AmbiguousOffset.Fold -> {
                    val before1 = matchVal.before
                    val after1 = matchVal.after
                    return err(err("the datetime {dt} is ambiguous since it falls into a fold between offsets {before} and {after}", dt = this.dt))
                }
            }
        return offset1.toTimestamp(this.dt)
    }

    /**
     * Disambiguates this (possibly ambiguous) timestamp into a specific
     * timestamp.
     *
     * This is the same as calling one of the disambiguation methods, but
     * the method chosen is indicated by the option given. This is useful
     * when the disambiguation option needs to be chosen at runtime.
     *
     * # Errors
     *
     * This returns an error if this would have returned a timestamp
     * outside of its minimum and maximum values.
     *
     * This can also return an error when using the [Disambiguation.Reject]
     * strategy. Namely, when using the `Reject` strategy, any ambiguous
     * timestamp always results in an error.
     *
     * # Example
     *
     * This example shows the various disambiguation modes when given a
     * datetime that falls in a "fold" (i.e., a backwards DST transition).
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.Disambiguation
     * import jiff.tz.db
     *
     * val newyork = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val dt = date(2024, 11, 3).at(1, 30, 0, 0)
     * val ambiguous = newyork.toAmbiguousTimestamp(dt)
     * // In compatible mode, backward transitions select the earlier
     * // time. In the EDT->EST transition, that's the -04 (EDT) offset.
     * val ts = when (val tryResult = ambiguous.clone().disambiguate(Disambiguation.Compatible)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts.toString() == "2024-11-03T05:30:00Z")
     * // The earlier time in the EDT->EST transition is the -04 (EDT) offset.
     * val ts1 = when (val tryResult = ambiguous.clone().disambiguate(Disambiguation.Earlier)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts1.toString() == "2024-11-03T05:30:00Z")
     * // The later time in the EDT->EST transition is the -05 (EST) offset.
     * val ts2 = when (val tryResult = ambiguous.clone().disambiguate(Disambiguation.Later)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(ts2.toString() == "2024-11-03T06:30:00Z")
     * // Since our datetime is ambiguous, the `reject` strategy errors.
     * check(ambiguous.disambiguate(Disambiguation.Reject).isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun disambiguate(option: Disambiguation): Result<Timestamp, Error> =
        when (option) {
            Disambiguation.Compatible -> this.compatible()
            Disambiguation.Earlier -> this.earlier()
            Disambiguation.Later -> this.later()
            Disambiguation.Reject -> this.unambiguous()
        }

    /**
     * Convert this ambiguous timestamp into an ambiguous zoned date time by
     * attaching a time zone.
     *
     * This is useful when you have a [civil.DateTime], [TimeZone] and
     * want to convert it to an instant while applying a particular
     * disambiguation strategy without an extra clone of the `TimeZone`.
     *
     * This isn't currently exposed because I believe use cases for crate
     * users can be satisfied via [TimeZone.intoAmbiguousZoned] (which
     * is implemented via this routine).
     */
    public open fun intoAmbiguousZoned(tz: TimeZone): AmbiguousZoned = AmbiguousZoned.new(this, tz)

    public companion object {
        public fun new(dt: DateTime, kind: AmbiguousOffset): AmbiguousTimestamp = AmbiguousTimestamp(dt = dt, offset = kind)
    }
}

/**
 * A possibly ambiguous [Zoned], created by
 * [TimeZone.toAmbiguousZoned].
 *
 * While this is called an ambiguous zoned datetime, the thing that is
 * actually ambiguous is the offset. That is, an ambiguous zoned datetime
 * is actually a triple of a [`civil.DateTime`](civil.DateTime), a
 * [TimeZone] and an [AmbiguousOffset].
 *
 * When the offset is ambiguous, it either represents a gap (civil time is
 * skipped) or a fold (civil time is repeated). In both cases, there are, by
 * construction, two different offsets to choose from: the offset from before
 * the transition and the offset from after the transition.
 *
 * The purpose of this type is to represent that ambiguity (when it occurs)
 * and enable callers to make a choice about how to resolve that ambiguity.
 * In some cases, you might want to reject ambiguity altogether, which is
 * supported by the [AmbiguousZoned.unambiguous] routine.
 *
 * This type provides four different out-of-the-box disambiguation strategies:
 *
 * * [AmbiguousZoned.compatible] implements the
 * [Disambiguation.Compatible] strategy. In the case of a gap, the offset
 * after the gap is selected. In the case of a fold, the offset before the
 * fold occurs is selected.
 * * [AmbiguousZoned.earlier] implements the
 * [Disambiguation.Earlier] strategy. This always selects the "earlier"
 * offset.
 * * [AmbiguousZoned.later] implements the
 * [Disambiguation.Later] strategy. This always selects the "later"
 * offset.
 * * [AmbiguousZoned.unambiguous] implements the
 * [Disambiguation.Reject] strategy. It acts as an assertion that the
 * offset is unambiguous. If it is ambiguous, then an appropriate error is
 * returned.
 *
 * The [AmbiguousZoned.disambiguate] method can be used with the
 * [Disambiguation] enum when the disambiguation strategy isn't known until
 * runtime.
 *
 * Note also that these aren't the only disambiguation strategies. The
 * [AmbiguousOffset] type, accessible via [AmbiguousZoned.offset],
 * exposes the full details of the ambiguity. So any strategy can be
 * implemented.
 *
 * # Example
 *
 * This example shows how the "compatible" disambiguation strategy is
 * implemented. Recall that the "compatible" strategy chooses the offset
 * corresponding to the civil datetime after a gap, and the offset
 * corresponding to the civil datetime before a gap.
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 * import jiff.tz
 * import jiff.tz.AmbiguousOffset
 * import jiff.tz.db
 *
 * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val dt = date(2024, 3, 10).at(2, 30, 0, 0)
 * val ambiguous = tz.toAmbiguousZoned(dt)
 * val offset1 = when (val matchVal = ambiguous.offset()) {
 *     is AmbiguousOffset.Unambiguous -> {
 *         val offset = matchVal.offset
 *         offset
 *     }
 *     // This is counter-intuitive, but in order to get the civil datetime
 *     // *after* the gap, we need to select the offset from *before* the
 *     // gap.
 *     is AmbiguousOffset.Gap -> {
 *         val before = matchVal.before
 *         before
 *     }
 *     is AmbiguousOffset.Fold -> {
 *         val before1 = matchVal.before
 *         before1
 *     }
 * }
 * val zdt = when (val tryResult = offset1.toTimestamp(dt)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toZoned(ambiguous.intoTimeZone())
 * check(zdt.toString() == "2024-03-10T03:30:00-04:00[America/NewYork]")
 * return Result.Ok(Unit)
 * ```
 */
public open class AmbiguousZoned(
    public var ts: AmbiguousTimestamp,
    public var tz: TimeZone,
) {
    public open fun clone(): AmbiguousZoned = AmbiguousZoned(ts, tz)

    /**
     * Returns a reference to the time zone that was used to create this
     * ambiguous zoned datetime.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.db
     *
     * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val dt = date(2024, 7, 10).at(17, 15, 0, 0)
     * val zdt = tz.toAmbiguousZoned(dt)
     * check(tz == zdt.timeZone())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun timeZone(): TimeZone = this.tz

    /**
     * Consumes this ambiguous zoned datetime and returns the underlying
     * `TimeZone`. This is useful if you no longer need the ambiguous zoned
     * datetime and want its `TimeZone` without cloning it. (Cloning a
     * `TimeZone` is cheap but not free.)
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.db
     *
     * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val dt = date(2024, 7, 10).at(17, 15, 0, 0)
     * val zdt = tz.toAmbiguousZoned(dt)
     * check(tz == zdt.intoTimeZone())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun intoTimeZone(): TimeZone = this.tz

    /**
     * Returns the civil datetime that was used to create this ambiguous
     * zoned datetime.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.db
     *
     * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val dt = date(2024, 7, 10).at(17, 15, 0, 0)
     * val zdt = tz.toAmbiguousZoned(dt)
     * check(zdt.datetime() == dt)
     * return Result.Ok(Unit)
     * ```
     */
    public open fun datetime(): DateTime = this.ts.datetime()

    /**
     * Returns the possibly ambiguous offset that is the ultimate source of
     * ambiguity.
     *
     * Most civil datetimes are not ambiguous, and thus, the offset will not
     * be ambiguous either. In this case, the offset returned will be the
     * [AmbiguousOffset.Unambiguous] variant.
     *
     * But, not all civil datetimes are unambiguous. There are exactly two
     * cases where a civil datetime can be ambiguous: when a civil datetime
     * does not exist (a gap) or when a civil datetime is repeated (a fold).
     * In both such cases, the _offset_ is the thing that is ambiguous as
     * there are two possible choices for the offset in both cases: the offset
     * before the transition (whether it's a gap or a fold) or the offset
     * after the transition.
     *
     * This type captures the fact that computing an offset from a civil
     * datetime in a particular time zone is in one of three possible states:
     *
     * 1. It is unambiguous.
     * 2. It is ambiguous because there is a gap in time.
     * 3. It is ambiguous because there is a fold in time.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.AmbiguousOffset
     * import jiff.tz.db
     * import jiff.tz.offset
     *
     * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Not ambiguous.
     * val dt = date(2024, 7, 15).at(17, 30, 0, 0)
     * val zdt = tz.toAmbiguousZoned(dt)
     * check(zdt.offset() == AmbiguousOffset.Unambiguous(offset = offset(-4)))
     * // Ambiguous because of a gap.
     * val dt1 = date(2024, 3, 10).at(2, 30, 0, 0)
     * val zdt1 = tz.toAmbiguousZoned(dt1)
     * check(zdt1.offset() == AmbiguousOffset.Gap(before = offset(-5), after = offset(-4)))
     * // Ambiguous because of a fold.
     * val dt2 = date(2024, 11, 3).at(1, 30, 0, 0)
     * val zdt2 = tz.toAmbiguousZoned(dt2)
     * check(zdt2.offset() == AmbiguousOffset.Fold(before = offset(-4), after = offset(-5)))
     * return Result.Ok(Unit)
     * ```
     */
    public open fun offset(): AmbiguousOffset = this.ts.offset

    /**
     * Returns true if and only if this possibly ambiguous zoned datetime is
     * actually ambiguous.
     *
     * This occurs precisely in cases when the offset is _not_
     * [AmbiguousOffset.Unambiguous].
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.AmbiguousOffset
     * import jiff.tz.db
     *
     * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Not ambiguous.
     * val dt = date(2024, 7, 15).at(17, 30, 0, 0)
     * val zdt = tz.toAmbiguousZoned(dt)
     * check(!zdt.isAmbiguous())
     * // Ambiguous because of a gap.
     * val dt1 = date(2024, 3, 10).at(2, 30, 0, 0)
     * val zdt1 = tz.toAmbiguousZoned(dt1)
     * check(zdt1.isAmbiguous())
     * // Ambiguous because of a fold.
     * val dt2 = date(2024, 11, 3).at(1, 30, 0, 0)
     * val zdt2 = tz.toAmbiguousZoned(dt2)
     * check(zdt2.isAmbiguous())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun isAmbiguous(): Boolean =
        !when (this.offset()) {
            is AmbiguousOffset.Unambiguous -> true
            else -> false
        }

    /**
     * Disambiguates this zoned datetime according to the
     * [Disambiguation.Compatible] strategy.
     *
     * If this zoned datetime is unambiguous, then this is a no-op.
     *
     * The "compatible" strategy selects the offset corresponding to the civil
     * time after a gap, and the offset corresponding to the civil time before
     * a fold. This is what is specified in [RFC 5545].
     *
     * [RFC 5545]: https://datatracker.ietf.org/doc/html/rfc5545
     *
     * # Errors
     *
     * This returns an error when the combination of the civil datetime
     * and offset would lead to a `Zoned` with a timestamp outside of the
     * [Timestamp.Min] and [Timestamp.Max] limits. This only occurs
     * when the civil datetime is "close" to its own [DateTime.Min]
     * and [DateTime.Max] limits.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.db
     *
     * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Not ambiguous.
     * val dt = date(2024, 7, 15).at(17, 30, 0, 0)
     * val zdt = tz.toAmbiguousZoned(dt)
     * check(when (val tryResult = zdt.compatible()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-07-15T17:30:00-04:00[America/NewYork]")
     * // Ambiguous because of a gap.
     * val dt1 = date(2024, 3, 10).at(2, 30, 0, 0)
     * val zdt1 = tz.toAmbiguousZoned(dt1)
     * check(when (val tryResult = zdt1.compatible()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-03-10T03:30:00-04:00[America/NewYork]")
     * // Ambiguous because of a fold.
     * val dt2 = date(2024, 11, 3).at(1, 30, 0, 0)
     * val zdt2 = tz.toAmbiguousZoned(dt2)
     * check(when (val tryResult = zdt2.compatible()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-11-03T01:30:00-04:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun compatible(): Result<Zoned, Error> {
        val ts =
            when (val tryResult = this.ts.compatible().withContext({
                err("error converting datetime {dt} to instant in time zone {tz}", dt = this.datetime(), tz = this.timeZone().diagnosticName())
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        return Result.Ok<Zoned, Error>(ts.toZoned(this.tz))
    }

    /**
     * Disambiguates this zoned datetime according to the
     * [Disambiguation.Earlier] strategy.
     *
     * If this zoned datetime is unambiguous, then this is a no-op.
     *
     * The "earlier" strategy selects the offset corresponding to the civil
     * time before a gap, and the offset corresponding to the civil time
     * before a fold.
     *
     * # Errors
     *
     * This returns an error when the combination of the civil datetime
     * and offset would lead to a `Zoned` with a timestamp outside of the
     * [Timestamp.Min] and [Timestamp.Max] limits. This only occurs
     * when the civil datetime is "close" to its own [DateTime.Min]
     * and [DateTime.Max] limits.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.db
     *
     * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Not ambiguous.
     * val dt = date(2024, 7, 15).at(17, 30, 0, 0)
     * val zdt = tz.toAmbiguousZoned(dt)
     * check(when (val tryResult = zdt.earlier()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-07-15T17:30:00-04:00[America/NewYork]")
     * // Ambiguous because of a gap.
     * val dt1 = date(2024, 3, 10).at(2, 30, 0, 0)
     * val zdt1 = tz.toAmbiguousZoned(dt1)
     * check(when (val tryResult = zdt1.earlier()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-03-10T01:30:00-05:00[America/NewYork]")
     * // Ambiguous because of a fold.
     * val dt2 = date(2024, 11, 3).at(1, 30, 0, 0)
     * val zdt2 = tz.toAmbiguousZoned(dt2)
     * check(when (val tryResult = zdt2.earlier()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-11-03T01:30:00-04:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun earlier(): Result<Zoned, Error> {
        val ts =
            when (val tryResult = this.ts.earlier().withContext({
                err("error converting datetime {dt} to instant in time zone {tz}", dt = this.datetime(), tz = this.timeZone().diagnosticName())
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        return Result.Ok<Zoned, Error>(ts.toZoned(this.tz))
    }

    /**
     * Disambiguates this zoned datetime according to the
     * [Disambiguation.Later] strategy.
     *
     * If this zoned datetime is unambiguous, then this is a no-op.
     *
     * The "later" strategy selects the offset corresponding to the civil
     * time after a gap, and the offset corresponding to the civil time
     * after a fold.
     *
     * # Errors
     *
     * This returns an error when the combination of the civil datetime
     * and offset would lead to a `Zoned` with a timestamp outside of the
     * [Timestamp.Min] and [Timestamp.Max] limits. This only occurs
     * when the civil datetime is "close" to its own [DateTime.Min]
     * and [DateTime.Max] limits.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.db
     *
     * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Not ambiguous.
     * val dt = date(2024, 7, 15).at(17, 30, 0, 0)
     * val zdt = tz.toAmbiguousZoned(dt)
     * check(when (val tryResult = zdt.later()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-07-15T17:30:00-04:00[America/NewYork]")
     * // Ambiguous because of a gap.
     * val dt1 = date(2024, 3, 10).at(2, 30, 0, 0)
     * val zdt1 = tz.toAmbiguousZoned(dt1)
     * check(when (val tryResult = zdt1.later()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-03-10T03:30:00-04:00[America/NewYork]")
     * // Ambiguous because of a fold.
     * val dt2 = date(2024, 11, 3).at(1, 30, 0, 0)
     * val zdt2 = tz.toAmbiguousZoned(dt2)
     * check(when (val tryResult = zdt2.later()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-11-03T01:30:00-05:00[America/NewYork]")
     * return Result.Ok(Unit)
     * ```
     */
    public open fun later(): Result<Zoned, Error> {
        val ts =
            when (val tryResult = this.ts.later().withContext({
                err("error converting datetime {dt} to instant in time zone {tz}", dt = this.datetime(), tz = this.timeZone().diagnosticName())
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        return Result.Ok<Zoned, Error>(ts.toZoned(this.tz))
    }

    /**
     * Disambiguates this zoned datetime according to the
     * [Disambiguation.Reject] strategy.
     *
     * If this zoned datetime is unambiguous, then this is a no-op.
     *
     * The "reject" strategy always returns an error when the zoned datetime
     * is ambiguous.
     *
     * # Errors
     *
     * This returns an error when the combination of the civil datetime
     * and offset would lead to a `Zoned` with a timestamp outside of the
     * [Timestamp.Min] and [Timestamp.Max] limits. This only occurs
     * when the civil datetime is "close" to its own [DateTime.Min]
     * and [DateTime.Max] limits.
     *
     * This also returns an error when the timestamp is ambiguous.
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.db
     *
     * val tz = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * // Not ambiguous.
     * val dt = date(2024, 7, 15).at(17, 30, 0, 0)
     * val zdt = tz.toAmbiguousZoned(dt)
     * check(when (val tryResult = zdt.later()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toString() == "2024-07-15T17:30:00-04:00[America/NewYork]")
     * // Ambiguous because of a gap.
     * val dt1 = date(2024, 3, 10).at(2, 30, 0, 0)
     * val zdt1 = tz.toAmbiguousZoned(dt1)
     * check(zdt1.unambiguous().isErr())
     * // Ambiguous because of a fold.
     * val dt2 = date(2024, 11, 3).at(1, 30, 0, 0)
     * val zdt2 = tz.toAmbiguousZoned(dt2)
     * check(zdt2.unambiguous().isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun unambiguous(): Result<Zoned, Error> {
        val ts =
            when (val tryResult = this.ts.unambiguous().withContext({
                err("error converting datetime {dt} to instant in time zone {tz}", dt = this.datetime(), tz = this.timeZone().diagnosticName())
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Zoned, Error>(tryResult.errValue()) }
        return Result.Ok<Zoned, Error>(ts.toZoned(this.tz))
    }

    /**
     * Disambiguates this (possibly ambiguous) timestamp into a concrete
     * time zone aware timestamp.
     *
     * This is the same as calling one of the disambiguation methods, but
     * the method chosen is indicated by the option given. This is useful
     * when the disambiguation option needs to be chosen at runtime.
     *
     * # Errors
     *
     * This returns an error if this would have returned a zoned datetime
     * outside of its minimum and maximum values.
     *
     * This can also return an error when using the [Disambiguation.Reject]
     * strategy. Namely, when using the `Reject` strategy, any ambiguous
     * timestamp always results in an error.
     *
     * # Example
     *
     * This example shows the various disambiguation modes when given a
     * datetime that falls in a "fold" (i.e., a backwards DST transition).
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.civil.date
     * import jiff.tz
     * import jiff.tz.Disambiguation
     * import jiff.tz.db
     *
     * val newyork = when (val tryResult = db().get("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * val dt = date(2024, 11, 3).at(1, 30, 0, 0)
     * val ambiguous = newyork.toAmbiguousZoned(dt)
     * // In compatible mode, backward transitions select the earlier
     * // time. In the EDT->EST transition, that's the -04 (EDT) offset.
     * val zdt = when (val tryResult = ambiguous.clone().disambiguate(Disambiguation.Compatible)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt.toString() == "2024-11-03T01:30:00-04:00[America/NewYork]")
     * // The earlier time in the EDT->EST transition is the -04 (EDT) offset.
     * val zdt1 = when (val tryResult = ambiguous.clone().disambiguate(Disambiguation.Earlier)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt1.toString() == "2024-11-03T01:30:00-04:00[America/NewYork]")
     * // The later time in the EDT->EST transition is the -05 (EST) offset.
     * val zdt2 = when (val tryResult = ambiguous.clone().disambiguate(Disambiguation.Later)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(zdt2.toString() == "2024-11-03T01:30:00-05:00[America/NewYork]")
     * // Since our datetime is ambiguous, the `reject` strategy errors.
     * check(ambiguous.disambiguate(Disambiguation.Reject).isErr())
     * return Result.Ok(Unit)
     * ```
     */
    public open fun disambiguate(option: Disambiguation): Result<Zoned, Error> =
        when (option) {
            Disambiguation.Compatible -> this.compatible()
            Disambiguation.Earlier -> this.earlier()
            Disambiguation.Later -> this.later()
            Disambiguation.Reject -> this.unambiguous()
        }

    public companion object {
        public fun new(ts: AmbiguousTimestamp, tz: TimeZone): AmbiguousZoned = AmbiguousZoned(ts = ts, tz = tz)
    }
}
