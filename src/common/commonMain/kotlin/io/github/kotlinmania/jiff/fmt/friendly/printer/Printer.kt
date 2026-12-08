// port-lint: source fmt/friendly/printer.rs
package io.github.kotlinmania.jiff.fmt.friendly.printer

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.fmt.Write
import io.github.kotlinmania.jiff.fmt.util.DecimalFormatter
import io.github.kotlinmania.jiff.fmt.util.FractionalFormatter
import io.github.kotlinmania.jiff.signedduration.SignedDuration
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.util.libm.abs
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.convert.num.from
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.result.Result

public val MINS_PER_HOUR: Long = 60L

public val SECS_PER_MIN: Long = 60L

public val SECS_PER_HOUR: Long = MINS_PER_HOUR * SECS_PER_MIN

public val NANOS_PER_SEC: Long = 1000000000L

public val NANOS_PER_HOUR: I128 = I128.fromLong((SECS_PER_MIN * MINS_PER_HOUR * NANOS_PER_SEC))

public val NANOS_PER_MIN: I128 = I128.fromLong((SECS_PER_MIN * NANOS_PER_SEC))

public val NANOS_PER_MILLI: Int = 1000000

public val NANOS_PER_MICRO: Int = 1000

/**
 * Configuration for [SpanPrinter.designator].
 *
 * This controls which kinds of designators to use when formatting a
 * "friendly" duration. Generally, this only provides one axis of control:
 * the length of each designator.
 *
 * # Example
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.fmt.friendly.Designator
 * import jiff.fmt.friendly.SpanPrinter
 *
 * val span = 1.year().months(2)
 * val printer = SpanPrinter.new()
 * check(printer.spanToString(span) == "1y 2mo")
 * val printer1 = SpanPrinter.new().designator(Designator.Short)
 * check(printer1.spanToString(span) == "1yr 2mos")
 * val printer2 = SpanPrinter.new().designator(Designator.Verbose)
 * check(printer2.spanToString(span) == "1year 2months")
 * val printer3 = SpanPrinter.new().designator(Designator.HumanTime)
 * check(printer3.spanToString(span) == "1y 2months")
 * ```
 */
public sealed class Designator {
    /**
     * This writes out the full word of each unit designation. For example,
     * `year`.
     */
    public data object Verbose : Designator()
    /**
     * This writes out a short but not minimal label for each unit. For
     * example, `yr` for `year` and `yrs` for `years`.
     */
    public data object Short : Designator()
    /**
     * This writes out the shortest possible label for each unit that is still
     * generally recognizable. For example, `y`. Note that in the compact
     * representation, and unlike the verbose and short representations, there
     * is no distinction between singular or plural.
     */
    public data object Compact : Designator()
    /**
     * A special mode that uses designator labels that are known to be
     * compatible with the `humantime` crate.
     *
     * None of `Verbose`, `Short` or `Compact` are compatible with
     * `humantime`.
     *
     * `Compact` is, on its own, nearly compatible. When using `Compact`, all
     * designator labels are parsable by `humantime` except for months and
     * microseconds. For months, Jiff uses `mo` and `mos`, but `humantime`
     * only parses `months`, `month` and `M`. Jiff specifically doesn't
     * support `M` for months because of the confusability with minutes.
     * For microseconds, Jiff uses `µs` which `humantime` does not support
     * parsing.
     *
     * Most of the designator labels Jiff uses for `Short` aren't supported
     * by `humantime`. And even when they are, `humantime` is inconsistent.
     * For example, `humantime` supports `sec` and `secs`, but only `nsec`
     * and not `nsecs`.
     *
     * Finally, for `Verbose`, humantime supports spelling out some units
     * in their entirety (e.g., `seconds`) but not others (e.g., `nanoseconds`
     * is not supported by `humantime`).
     *
     * Therefore, this custom variant is provided so that designator labels
     * that are compatible with both Jiff and `humantime`, even when there
     * isn't a coherent concept otherwise connecting their style.
     */
    public data object HumanTime : Designator()

    private fun kmDiscriminant(): Int =
        when (this) {
        Verbose -> 0
        Short -> 1
        Compact -> 2
        HumanTime -> 3
        }

    public fun toByte(): Byte = kmDiscriminant().toByte()

    public fun toUByte(): UByte = kmDiscriminant().toUByte()

    public fun toShort(): kotlin.Short = kmDiscriminant().toShort()

    public fun toUShort(): UShort = kmDiscriminant().toUShort()

    public fun toInt(): Int = kmDiscriminant()

    public fun toUInt(): UInt = kmDiscriminant().toUInt()

    public fun toLong(): Long = kmDiscriminant().toLong()

    public fun toULong(): ULong = kmDiscriminant().toULong()
}

/**
 * Configuration for [SpanPrinter.spacing].
 *
 * This controls how much or how little whitespace is inserted into a
 * "friendly" formatted duration. Typically, one wants less whitespace when
 * using short unit designators (i.e., `y` instead of `years`), and more
 * whitespace when using longer unit designators.
 *
 * # Example
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.fmt.friendly.Designator
 * import jiff.fmt.friendly.Spacing
 * import jiff.fmt.friendly.SpanPrinter
 *
 * val span = 1.year().months(2)
 * // The default tries to balance spacing with compact
 * // unit designators.
 * val printer = SpanPrinter.new()
 * check(printer.spanToString(span) == "1y 2mo")
 * // But you can use slightly more descriptive
 * // designators without being too verbose.
 * val printer1 = SpanPrinter.new().designator(Designator.Short)
 * check(printer1.spanToString(span) == "1yr 2mos")
 * // When spacing is removed, it usually looks nicer
 * // to use compact unit designators.
 * val printer2 = SpanPrinter.new().spacing(Spacing.None).designator(Designator.Compact)
 * check(printer2.spanToString(span) == "1y2mo")
 * // Conversely, when using more spacing, it usually
 * // looks nicer to use verbose unit designators.
 * val printer3 = SpanPrinter.new().spacing(Spacing.BetweenUnitsAndDesignators).designator(Designator.Verbose)
 * check(printer3.spanToString(span) == "1 year 2 months")
 * ```
 */
public sealed class Spacing {
    /**
     * Does not insert any ASCII whitespace.
     *
     * Except in the case that [SpanPrinter.hoursMinutesSeconds] is
     * enabled and one is formatting a span with non-zero calendar units, then
     * an ASCII whitespace is inserted between the calendar and non-calendar
     * units even when `Spacing.None` is used.
     */
    public data object None : Spacing()
    /**
     * Inserts one ASCII whitespace between the unit designator and the next
     * unit value.
     *
     * For example, `1year 2months`.
     */
    public data object BetweenUnits : Spacing()
    /**
     * Inserts one ASCII whitespace between the unit value and the unit
     * designator, in addition to inserting one ASCII whitespace between the
     * unit designator and the next unit value.
     *
     * For example, `1 year 2 months`.
     */
    public data object BetweenUnitsAndDesignators : Spacing()

    private fun kmDiscriminant(): Int =
        when (this) {
        None -> 0
        BetweenUnits -> 1
        BetweenUnitsAndDesignators -> 2
        }

    public fun toByte(): Byte = kmDiscriminant().toByte()

    public fun toUByte(): UByte = kmDiscriminant().toUByte()

    public fun toShort(): Short = kmDiscriminant().toShort()

    public fun toUShort(): UShort = kmDiscriminant().toUShort()

    public fun toInt(): Int = kmDiscriminant()

    public fun toUInt(): UInt = kmDiscriminant().toUInt()

    public fun toLong(): Long = kmDiscriminant().toLong()

    public fun toULong(): ULong = kmDiscriminant().toULong()

    public open fun betweenUnits(): String =
        when (this) {
            Spacing.None -> ""
            Spacing.BetweenUnits -> " "
            Spacing.BetweenUnitsAndDesignators -> " "
        }

    public open fun betweenUnitsAndDesignators(): String =
        when (this) {
            Spacing.None -> ""
            Spacing.BetweenUnits -> ""
            Spacing.BetweenUnitsAndDesignators -> " "
        }
}

/**
 * Configuration for [SpanPrinter.direction].
 *
 * This controls how the sign, if at all, is included in the formatted
 * duration.
 *
 * When using the "hours-minutes-seconds" format, `Auto` and `Suffix` are
 * both treated as equivalent to `Sign` when all calendar units (days and
 * greater) are zero.
 *
 * # Example
 *
 * ```kotlin
 * import jiff.SignedDuration
 * import jiff.fmt.friendly.Direction
 * import jiff.fmt.friendly.SpanPrinter
 *
 * val duration = SignedDuration.fromSecs(-1)
 * val printer = SpanPrinter.new()
 * check(printer.durationToString(duration) == "1s ago")
 * val printer1 = SpanPrinter.new().direction(Direction.Sign)
 * check(printer1.durationToString(duration) == "-1s")
 * ```
 */
public sealed class Direction {
    /**
     * Sets the sign format based on other configuration options.
     *
     * When [SpanPrinter.spacing] is set to [Spacing.None], then
     * `Auto` is equivalent to `Sign`.
     *
     * When using the "hours-minutes-seconds" format, `Auto` is equivalent to
     * `Sign` when all calendar units (days and greater) are zero.
     *
     * Otherwise, `Auto` is equivalent to `Suffix`.
     *
     * This is the default used by [SpanPrinter].
     */
    public data object Auto : Direction()
    /**
     * When set, a sign is only written when the span or duration is negative.
     * And when it is written, it is written as a prefix of the formatted
     * duration.
     */
    public data object Sign : Direction()
    /**
     * A sign is always written, with `-` for negative spans and `+` for all
     * non-negative spans. The sign is always written as a prefix of the
     * formatted duration.
     */
    public data object ForceSign : Direction()
    /**
     * When set, a sign is only written when the span or duration is negative.
     * And when it is written, it is written as a suffix via a trailing `ago`
     * string.
     */
    public data object Suffix : Direction()

    private fun kmDiscriminant(): Int =
        when (this) {
        Auto -> 0
        Sign -> 1
        ForceSign -> 2
        Suffix -> 3
        }

    public fun toByte(): Byte = kmDiscriminant().toByte()

    public fun toUByte(): UByte = kmDiscriminant().toUByte()

    public fun toShort(): Short = kmDiscriminant().toShort()

    public fun toUShort(): UShort = kmDiscriminant().toUShort()

    public fun toInt(): Int = kmDiscriminant()

    public fun toUInt(): UInt = kmDiscriminant().toUInt()

    public fun toLong(): Long = kmDiscriminant().toLong()

    public fun toULong(): ULong = kmDiscriminant().toULong()

    /**
     * Returns the sign string to use (as either a prefix or a suffix) based
     * on the given parameters.
     *
     * This lets us do the case analysis for how to write the sign exactly
     * once.
     */
    public open fun sign(printer: SpanPrinter, hasCalendar: Boolean, signum: Byte): DirectionSign? =
        when (this) {
            Direction.Auto -> when (printer.spacing) {
                Spacing.None -> {
                    if (signum < 0.toByte()) {
                        DirectionSign.Prefix("-")
                    } else {
                        null
                    }
                }
                Spacing.BetweenUnits, Spacing.BetweenUnitsAndDesignators -> {
                    if (signum < 0.toByte()) {
                        if (printer.hms && !hasCalendar) {
                            DirectionSign.Prefix("-")
                        } else {
                            DirectionSign.Suffix(" ago")
                        }
                    } else {
                        null
                    }
                }
            }
            Direction.Sign -> {
                if (signum < 0.toByte()) {
                    DirectionSign.Prefix("-")
                } else {
                    null
                }
            }
            Direction.ForceSign -> {
                DirectionSign.Prefix(if (signum < 0.toByte()) {
                    "-"
                } else {
                    "+"
                })
            }
            Direction.Suffix -> {
                if (signum < 0.toByte()) {
                    DirectionSign.Suffix(" ago")
                } else {
                    null
                }
            }
        }
}

/**
 * The sign to write and whether it should be a prefix or a suffix.
 */
public sealed class DirectionSign {
    public data class Prefix(public var value: String) : DirectionSign()
    public data class Suffix(public var value: String) : DirectionSign()
}

/**
 * Configuration for [SpanPrinter.fractional].
 *
 * This controls what kind of fractional unit to use when printing a duration.
 * The default, unless [SpanPrinter.hoursMinutesSeconds] is enabled, is
 * to not write any fractional numbers at all.
 *
 * The fractional unit set refers to the smallest whole integer that can occur
 * in a "friendly" formatted duration. If there are any non-zero units less
 * than the fractional unit in the duration, then they are formatted as a
 * fraction.
 *
 * # Example
 *
 * This example shows how to write the same duration with different
 * fractional settings:
 *
 * ```kotlin
 * import jiff.SignedDuration
 * import jiff.fmt.friendly.FractionalUnit
 * import jiff.fmt.friendly.SpanPrinter
 *
 * val duration = SignedDuration.fromSecs(3663)
 * val printer = SpanPrinter.new().fractional(FractionalUnit.Hour)
 * check(printer.durationToString(duration) == "1.0175h")
 * val printer1 = SpanPrinter.new().fractional(FractionalUnit.Minute)
 * check(printer1.durationToString(duration) == "1h 1.05m")
 * val printer2 = SpanPrinter.new().fractional(FractionalUnit.Second)
 * check(printer2.durationToString(duration) == "1h 1m 3s")
 * ```
 */
public sealed class FractionalUnit {
    /**
     * The smallest whole integer unit allowed is hours.
     *
     * **WARNING**: Since fractional units are limited to 9 decimal places,
     * using this setting could result in precision loss.
     */
    public data object Hour : FractionalUnit()
    /**
     * The smallest whole integer unit allowed is minutes.
     *
     * **WARNING**: Since fractional units are limited to 9 decimal places,
     * using this setting could result in precision loss.
     */
    public data object Minute : FractionalUnit()
    /**
     * The smallest whole integer unit allowed is seconds.
     */
    public data object Second : FractionalUnit()
    /**
     * The smallest whole integer unit allowed is milliseconds.
     */
    public data object Millisecond : FractionalUnit()
    /**
     * The smallest whole integer unit allowed is microseconds.
     */
    public data object Microsecond : FractionalUnit()

    private fun kmDiscriminant(): Int =
        when (this) {
        Hour -> 0
        Minute -> 1
        Second -> 2
        Millisecond -> 3
        Microsecond -> 4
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

public fun fromUnit(u: FractionalUnit) {
    when (u) {
        FractionalUnit.Hour -> Unit.Hour
        FractionalUnit.Minute -> Unit.Minute
        FractionalUnit.Second -> Unit.Second
        FractionalUnit.Millisecond -> Unit.Millisecond
        FractionalUnit.Microsecond -> Unit.Microsecond
    }
}

/**
 * A printer for Jiff's "friendly" duration format.
 *
 * This printer provides a lot of different knobs for controlling how
 * durations are formatted. It supports formatting both [SignedDuration]
 * and [Span].
 *
 * # Example: automatic use through `Display`
 *
 * The default configuration of this printer is used for "alternate" display
 * formatting for both [SignedDuration] and [Span]:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
 * import jiff.SignedDuration
 * import jiff.ToSpan
 *
 * val span = 1.year().months(2).hours(15).seconds(30).nanoseconds(1)
 * check(RustAllocString.from("$span") == "1y 2mo 15h 30s 1ns")
 * val sdur = SignedDuration.new(15 * 60 * 60 + 30, 1)
 * check(RustAllocString.from("$sdur") == "15h 30s 1ns")
 * ```
 *
 * # Example: variety of formatting configurations
 *
 * This example shows a few different ways of formatting the same `Span`:
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.fmt.friendly.Designator
 * import jiff.fmt.friendly.Spacing
 * import jiff.fmt.friendly.SpanPrinter
 *
 * val span = 1.year().months(2).hours(15).seconds(30).nanoseconds(1)
 * val printer = SpanPrinter.new()
 * check(printer.spanToString(span) == "1y 2mo 15h 30s 1ns")
 * val printer1 = SpanPrinter.new().designator(Designator.Short)
 * check(printer1.spanToString(span) == "1yr 2mos 15hrs 30secs 1nsec")
 * val printer2 = SpanPrinter.new().spacing(Spacing.None).designator(Designator.Compact)
 * check(printer2.spanToString(span) == "1y2mo15h30s1ns")
 * val printer3 = SpanPrinter.new().spacing(Spacing.BetweenUnitsAndDesignators).commaAfterDesignator(true).designator(Designator.Verbose)
 * check(printer3.spanToString(span) == "1 year, 2 months, 15 hours, 30 seconds, 1 nanosecond")
 * val printer4 = SpanPrinter.new().hoursMinutesSeconds(true).spacing(Spacing.BetweenUnitsAndDesignators).commaAfterDesignator(true).designator(Designator.Verbose)
 * check(printer4.spanToString(span) == "1 year, 2 months, 15:00:30.000000001")
 * ```
 *
 * # Example: negative durations
 *
 * By default, a negative duration will be represented with an `ago` suffix:
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.fmt.friendly.SpanPrinter
 *
 * val span = -1.year().months(2).hours(15).seconds(30).nanoseconds(1)
 * val printer = SpanPrinter.new()
 * check(printer.spanToString(span) == "1y 2mo 15h 30s 1ns ago")
 * ```
 *
 * But one can also use a prefix `-` sign instead. Usually this works better
 * without any spacing and compact designators:
 *
 * ```kotlin
 * import jiff.ToSpan
 * import jiff.fmt.friendly.Designator
 * import jiff.fmt.friendly.Spacing
 * import jiff.fmt.friendly.SpanPrinter
 *
 * val span = -1.year().months(2).hours(15).seconds(30).nanoseconds(1)
 * val printer = SpanPrinter.new().spacing(Spacing.None).designator(Designator.Compact)
 * check(printer.spanToString(span) == "-1y2mo15h30s1ns")
 * ```
 */
public open class SpanPrinter(
    internal var designator: Designator,
    internal var spacing: Spacing,
    internal var direction: Direction,
    internal var fractional: FractionalUnit?,
    internal var commaAfterDesignator: Boolean,
    public var hms: Boolean,
    internal var padding: UByte?,
    internal var precision: UByte?,
    internal var zeroUnit: Unit,
) {
    public open fun clone(): SpanPrinter = SpanPrinter(designator, spacing, direction, fractional, commaAfterDesignator, hms, padding, precision, zeroUnit)

    /**
     * Configures the kind of unit designators to use.
     *
     * There are no specific advantages or disadvantages to the kind
     * of designator you pick other than aesthetic preference. Shorter
     * designators are also likely faster to parse and print.
     *
     * The default is [Designator.Compact], which uses things like `yr`
     * instead of `year` (verbose) or `y` (compact).
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.fmt.friendly.Designator
     * import jiff.fmt.friendly.SpanPrinter
     *
     * val span = 1.year().months(2)
     * val printer = SpanPrinter.new()
     * check(printer.spanToString(span) == "1y 2mo")
     * val printer1 = SpanPrinter.new().designator(Designator.Short)
     * check(printer1.spanToString(span) == "1yr 2mos")
     * val printer2 = SpanPrinter.new().designator(Designator.Verbose)
     * check(printer2.spanToString(span) == "1year 2months")
     * ```
     */
    public open fun designator(designator: Designator): SpanPrinter = this.let { structBase0 -> SpanPrinter(designator = designator, spacing = structBase0.spacing, direction = structBase0.direction, fractional = structBase0.fractional, commaAfterDesignator = structBase0.commaAfterDesignator, hms = structBase0.hms, padding = structBase0.padding, precision = structBase0.precision, zeroUnit = structBase0.zeroUnit) }

    /**
     * Configures the spacing between the units and the designator labels.
     *
     * The default is [Spacing.BetweenUnits], which results in durations
     * like `1y 2mo`. `Spacing.None` would result in `1y2mo` and
     * `Spacing.BetweenUnitsAndDesignators` would result in `1 y 2 mo`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.fmt.friendly.Designator
     * import jiff.fmt.friendly.Spacing
     * import jiff.fmt.friendly.SpanPrinter
     *
     * val span = 1.year().months(2)
     * // The default tries to balance spacing with compact
     * // unit designators.
     * val printer = SpanPrinter.new()
     * check(printer.spanToString(span) == "1y 2mo")
     * // But you can use slightly more descriptive
     * // designators without being too verbose.
     * val printer1 = SpanPrinter.new().designator(Designator.Short)
     * check(printer1.spanToString(span) == "1yr 2mos")
     * // When spacing is removed, it usually looks nicer
     * // to use compact unit designators.
     * val printer2 = SpanPrinter.new().spacing(Spacing.None).designator(Designator.Compact)
     * check(printer2.spanToString(span) == "1y2mo")
     * // Conversely, when using more spacing, it usually
     * // looks nicer to use verbose unit designators.
     * val printer3 = SpanPrinter.new().spacing(Spacing.BetweenUnitsAndDesignators).designator(Designator.Verbose)
     * check(printer3.spanToString(span) == "1 year 2 months")
     * ```
     *
     * # Example: `Spacing.None` can still result in whitespace
     *
     * In the case that [SpanPrinter.hoursMinutesSeconds] is enabled
     * and one is formatting a span with non-zero calendar units, then an
     * ASCII whitespace is inserted between the calendar and non-calendar
     * units even when `Spacing.None` is used:
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.fmt.friendly.Spacing
     * import jiff.fmt.friendly.SpanPrinter
     *
     * val span = 1.year().months(2).hours(15)
     * val printer = SpanPrinter.new().spacing(Spacing.None).hoursMinutesSeconds(true)
     * check(printer.spanToString(span) == "1y2mo 15:00:00")
     * ```
     */
    public open fun spacing(spacing: Spacing): SpanPrinter = this.let { structBase1 -> SpanPrinter(designator = structBase1.designator, spacing = spacing, direction = structBase1.direction, fractional = structBase1.fractional, commaAfterDesignator = structBase1.commaAfterDesignator, hms = structBase1.hms, padding = structBase1.padding, precision = structBase1.precision, zeroUnit = structBase1.zeroUnit) }

    /**
     * Configures how and when the sign for the duration is written.
     *
     * The default is [Direction.Auto]. In most cases, this results in
     * writing the suffix `ago` after printing the duration units when the
     * sign of the duration is negative. And when the sign is positive, there
     * is no suffix. However, this can vary based on other settings. For
     * example, when [SpanPrinter.spacing] is set to [Spacing.None],
     * then `Direction.Auto` is treated as if it were [Direction.Sign].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.fmt.friendly.Direction
     * import jiff.fmt.friendly.SpanPrinter
     *
     * val duration = SignedDuration.fromSecs(-1)
     * val printer = SpanPrinter.new()
     * check(printer.durationToString(duration) == "1s ago")
     * val printer1 = SpanPrinter.new().direction(Direction.Sign)
     * check(printer1.durationToString(duration) == "-1s")
     * ```
     */
    public open fun direction(direction: Direction): SpanPrinter = this.let { structBase2 -> SpanPrinter(designator = structBase2.designator, spacing = structBase2.spacing, direction = direction, fractional = structBase2.fractional, commaAfterDesignator = structBase2.commaAfterDesignator, hms = structBase2.hms, padding = structBase2.padding, precision = structBase2.precision, zeroUnit = structBase2.zeroUnit) }

    /**
     * Enable fractional formatting for the given unit.
     *
     * When [SpanPrinter.hoursMinutesSeconds] is enabled, then this
     * setting is automatically set to [FractionalUnit.Second]. Otherwise,
     * it defaults to `None`, which means no fractions are ever written.
     *
     * # Example
     *
     * This example shows how to write the same duration with different
     * fractional settings:
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.fmt.friendly.FractionalUnit
     * import jiff.fmt.friendly.SpanPrinter
     *
     * val duration = SignedDuration.fromSecs(3663)
     * val printer = SpanPrinter.new().fractional(FractionalUnit.Hour)
     * check(printer.durationToString(duration) == "1.0175h")
     * val printer1 = SpanPrinter.new().fractional(FractionalUnit.Minute)
     * check(printer1.durationToString(duration) == "1h 1.05m")
     * val printer2 = SpanPrinter.new().fractional(FractionalUnit.Second)
     * check(printer2.durationToString(duration) == "1h 1m 3s")
     * ```
     *
     * # Example: precision loss
     *
     * Because the "friendly" format is limited to 9 decimal places, when
     * using `FractionalUnit.Hour` or `FractionalUnit.Minute`, it is
     * possible for precision loss to occur.
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.fmt.friendly.FractionalUnit
     * import jiff.fmt.friendly.SpanPrinter
     *
     * // one nanosecond
     * val duration = SignedDuration.new(0, 1)
     * val printer = SpanPrinter.new().fractional(FractionalUnit.Hour)
     * check(printer.durationToString(duration) == "0h")
     * val printer1 = SpanPrinter.new().fractional(FractionalUnit.Minute)
     * check(printer1.durationToString(duration) == "0m")
     * ```
     */
    public open fun fractional(unit: FractionalUnit?): SpanPrinter = this.let { structBase3 -> SpanPrinter(designator = structBase3.designator, spacing = structBase3.spacing, direction = structBase3.direction, fractional = unit, commaAfterDesignator = structBase3.commaAfterDesignator, hms = structBase3.hms, padding = structBase3.padding, precision = structBase3.precision, zeroUnit = structBase3.zeroUnit) }

    /**
     * When enabled, commas are written after unit designators.
     *
     * This is disabled by default.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.fmt.friendly.Designator
     * import jiff.fmt.friendly.Spacing
     * import jiff.fmt.friendly.SpanPrinter
     *
     * var PRINTER: SpanPrinter = SpanPrinter.new().designator(Designator.Verbose).spacing(Spacing.BetweenUnitsAndDesignators).commaAfterDesignator(true)
     * val span = 5.years().months(3).milliseconds(123)
     * check(PRINTER.spanToString(span) == "5 years, 3 months, 123 milliseconds")
     * ```
     */
    public open fun commaAfterDesignator(yes: Boolean): SpanPrinter = this.let { structBase4 -> SpanPrinter(designator = structBase4.designator, spacing = structBase4.spacing, direction = structBase4.direction, fractional = structBase4.fractional, commaAfterDesignator = yes, hms = structBase4.hms, padding = structBase4.padding, precision = structBase4.precision, zeroUnit = structBase4.zeroUnit) }

    /**
     * Formats the span or duration into a `HH: MM: SS[.fffffffff]` format.
     *
     * When formatting a `Span` with non-zero calendar units (units of days
     * or greater), then the calendar units are formatted as typical with
     * their corresponding designators. For example, `1d 01: 00: 00`. Note
     * that when formatting a `SignedDuration`, calendar units are never used.
     *
     * When this is enabled, many of the other options are either ignored or
     * fixed to a specific setting:
     *
     * * Since this format does not use any unit designators for units of
     * hours or smaller, the [SpanPrinter.designator] setting is ignored
     * for hours or smaller. It is still used when formatting a `Span` with
     * non-zero calendar units.
     * * [SpanPrinter.spacing] setting is ignored for units of hours or
     * smaller.
     * * The [SpanPrinter.fractional] setting is forcefully set to
     * [FractionalUnit.Second]. It cannot be changed.
     * * The [SpanPrinter.commaAfterDesignator] setting is ignored for
     * units of hours or smaller.
     * * When the padding is not specified, it defaults to `2` for hours,
     * minutes and seconds and `0` for any calendar units present.
     * * The precision setting is respected as documented.
     *
     * This format is useful in contexts for interfacing with existing systems
     * that require this style of format, or if the `HH: MM: SS` is just in
     * general preferred.
     *
     * # Loss of fidelity
     *
     * When using this format with a `Span`, sub-second units are formatted
     * as a fractional second. This means that `1000 milliseconds` and
     * `1 second` format to precisely the same string. This is similar to the
     * loss of fidelity when using [`fmt.temporal`](fmt.temporal)
     * to format spans in the ISO 8601 duration format.
     *
     * # Example
     *
     * This shows how to format a `Span` in `HH: MM: SS` format:
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.fmt.friendly.SpanPrinter
     *
     * var PRINTER: SpanPrinter = SpanPrinter.new().hoursMinutesSeconds(true)
     * val span = 2.hours().minutes(59).seconds(15).milliseconds(123)
     * check(PRINTER.spanToString(span) == "02:59:15.123")
     * check(PRINTER.spanToString(-span) == "-02:59:15.123")
     * // This shows what happens with calendar units.
     * val span1 = 15.days().hours(2).minutes(59).seconds(15).milliseconds(123)
     * check(PRINTER.spanToString(span1) == "15d 02:59:15.123")
     * // Notice that because calendar units are specified and the sign
     * // setting is set to "auto" by default, it has switched to a suffix.
     * check(PRINTER.spanToString(-span1) == "15d 02:59:15.123 ago")
     * ```
     *
     * And this shows the same, but with a [SignedDuration]:
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.fmt.friendly.SpanPrinter
     *
     * var PRINTER: SpanPrinter = SpanPrinter.new().hoursMinutesSeconds(true)
     * val duration = SignedDuration.new(2 * 60 * 60 + 59 * 60 + 15, 123000000)
     * check(PRINTER.durationToString(duration) == "02:59:15.123")
     * check(PRINTER.durationToString(-duration) == "-02:59:15.123")
     * ```
     *
     * # Example: `Span` versus `SignedDuration`
     *
     * The main advantage of a `Span` is that, except for fractional
     * components, the unit values emitted correspond precisely to the values
     * in the `Span`. Where as for a `SignedDuration`, the units are always
     * computed from a single absolute duration in a way that is always
     * balanced:
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.ToSpan
     * import jiff.fmt.friendly.SpanPrinter
     *
     * var PRINTER: SpanPrinter = SpanPrinter.new().hoursMinutesSeconds(true)
     * val span = 120.minutes()
     * check(PRINTER.spanToString(span) == "00:120:00")
     * val duration = SignedDuration.fromMins(120)
     * check(PRINTER.durationToString(duration) == "02:00:00")
     * ```
     *
     * Of course, a balanced duration is sometimes what you want. But `Span`
     * affords the flexibility of controlling precisely what the unit values
     * are.
     */
    public open fun hoursMinutesSeconds(yes: Boolean): SpanPrinter = this.let { structBase5 -> SpanPrinter(designator = structBase5.designator, spacing = structBase5.spacing, direction = structBase5.direction, fractional = structBase5.fractional, commaAfterDesignator = structBase5.commaAfterDesignator, hms = yes, padding = structBase5.padding, precision = structBase5.precision, zeroUnit = structBase5.zeroUnit) }

    /**
     * The padding to use when writing unit values.
     *
     * If a unit value has fewer digits than specified here, it is padded to
     * the left with zeroes. (To control precision, i.e., padding to the right
     * when writing fractional values, use [SpanPrinter.precision].)
     *
     * By default, when writing in the hours-minutes-seconds format, a padding
     * of `2` is used for units of hours, minutes and seconds. Otherwise, a
     * padding of `0` is used.
     *
     * # Example
     *
     * This shows some examples of configuring padding when writing in default
     * format with unit designators:
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.fmt.friendly.SpanPrinter
     *
     * val printer = SpanPrinter.new()
     * check(printer.spanToString(1.hour()) == "1h")
     * val printer1 = SpanPrinter.new().padding(3)
     * check(printer1.spanToString(1.hour()) == "001h")
     * ```
     *
     * And this shows some examples with the hours-minutes-seconds format.
     * Notice how padding is enabled by default.
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.fmt.friendly.SpanPrinter
     *
     * val printer = SpanPrinter.new().hoursMinutesSeconds(true)
     * check(printer.spanToString(1.hour()) == "01:00:00")
     * val printer1 = SpanPrinter.new().hoursMinutesSeconds(true).padding(0)
     * check(printer1.spanToString(1.hour()) == "1:0:0")
     * // In this case, under the default configuration, the padding
     * // for calendar units is 0 but the padding for time units is 2.
     * val printer2 = SpanPrinter.new().hoursMinutesSeconds(true)
     * check(printer2.spanToString(1.day().hours(1)) == "1d 01:00:00")
     * ```
     */
    public open fun padding(digits: UByte): SpanPrinter = this.let { structBase6 -> SpanPrinter(designator = structBase6.designator, spacing = structBase6.spacing, direction = structBase6.direction, fractional = structBase6.fractional, commaAfterDesignator = structBase6.commaAfterDesignator, hms = structBase6.hms, padding = digits, precision = structBase6.precision, zeroUnit = structBase6.zeroUnit) }

    /**
     * The precision to use when writing fractional unit values.
     *
     * This setting has no effect if fractional formatting isn't enabled.
     * Fractional formatting is only enabled when [SpanPrinter.fractional]
     * is set or if [SpanPrinter.hoursMinutesSeconds] are enabled.
     * Neither are enabled by default.
     *
     * A precision of `Some(0)` implies that truncation of any fractional
     * component always occurs.
     *
     * The default value is `None`, which means the precision is automatically
     * determined from the value. If no fractional component is needed, then
     * none will be printed.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.ToSpan
     * import jiff.fmt.friendly.FractionalUnit
     * import jiff.fmt.friendly.SpanPrinter
     *
     * // No effect, because fractions aren't enabled.
     * val printer = SpanPrinter.new().precision(2)
     * check(printer.spanToString(1.hour()) == "1h")
     * // Precision setting takes effect!
     * val printer1 = SpanPrinter.new().precision(2).fractional(FractionalUnit.Hour)
     * check(printer1.spanToString(1.hour()) == "1.00h")
     * // The HH:MM:SS format automatically enables fractional
     * // second values.
     * val printer2 = SpanPrinter.new().precision(3).hoursMinutesSeconds(true)
     * val span = 1.second().milliseconds(1).microseconds(1).nanoseconds(1)
     * check(printer2.spanToString(span) == "00:00:01.001")
     * // Same as above, but with the designator or "expanded"
     * // format. This requires explicitly enabling fractional
     * // units.
     * val printer3 = SpanPrinter.new().precision(3).fractional(FractionalUnit.Second)
     * val span1 = 1.second().milliseconds(1).microseconds(1).nanoseconds(1)
     * check(printer3.spanToString(span1) == "1.001s")
     * ```
     */
    public open fun precision(precision: UByte?): SpanPrinter = this.let { structBase7 -> SpanPrinter(designator = structBase7.designator, spacing = structBase7.spacing, direction = structBase7.direction, fractional = structBase7.fractional, commaAfterDesignator = structBase7.commaAfterDesignator, hms = structBase7.hms, padding = structBase7.padding, precision = precision, zeroUnit = structBase7.zeroUnit) }

    /**
     * Sets the unit to use when printing a duration that is zero.
     *
     * When [SpanPrinter.fractional] is set, then this setting is ignored
     * and the zero unit corresponds to the fractional unit specified.
     *
     * This defaults to [Unit.Second].
     *
     * # Example
     *
     * ```kotlin
     * import io.github.kotlinmania.rustlang.core.result.Result
     * import jiff.ToSpan
     * import jiff.Unit
     * import jiff.fmt.friendly.FractionalUnit
     * import jiff.fmt.friendly.SpanPrinter
     *
     * // The default just always uses seconds.
     * val printer = SpanPrinter.new()
     * check(printer.spanToString(0.years()) == "0s")
     * // We can set our own unit.
     * val printer1 = SpanPrinter.new().zeroUnit(Unit.Year)
     * check(printer1.spanToString(0.years()) == "0y")
     * // But it's overridden if fractional units are set.
     * val printer2 = SpanPrinter.new().zeroUnit(Unit.Year).fractional(FractionalUnit.Minute)
     * check(printer2.spanToString(0.years()) == "0m")
     * // One use case for this option is if you're rounding
     * // spans and want the zero unit to reflect the smallest
     * // unit you're using.
     * val printer3 = SpanPrinter.new().zeroUnit(Unit.Minute)
     * val span = 5.hours().minutes(30).seconds(59)
     * val rounded = when (val tryResult = span.round(Unit.Minute)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(printer3.spanToString(rounded) == "5h 31m")
     * val span1 = 5.seconds()
     * val rounded1 = when (val tryResult = span1.round(Unit.Minute)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
     * check(printer3.spanToString(rounded1) == "0m")
     * return Result.Ok(Unit)
     * ```
     *
     * The same applies for `SignedDuration`:
     *
     * ```kotlin
     * import jiff.SignedDuration
     * import jiff.Unit
     * import jiff.fmt.friendly.SpanPrinter
     *
     * // The default just always uses seconds.
     * val printer = SpanPrinter.new()
     * check(printer.durationToString(SignedDuration.ZERO) == "0s")
     * // We can set our own unit.
     * val printer1 = SpanPrinter.new().zeroUnit(Unit.Minute)
     * check(printer1.durationToString(SignedDuration.ZERO) == "0m")
     * ```
     */
    public open fun zeroUnit(unit: Unit): SpanPrinter = this.let { structBase8 -> SpanPrinter(designator = structBase8.designator, spacing = structBase8.spacing, direction = structBase8.direction, fractional = structBase8.fractional, commaAfterDesignator = structBase8.commaAfterDesignator, hms = structBase8.hms, padding = structBase8.padding, precision = structBase8.precision, zeroUnit = unit) }

    /**
     * Print a `Span` to the given writer using the "friendly" format.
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
     * import jiff.ToSpan
     * import jiff.fmt.friendly.SpanPrinter
     *
     * var PRINTER: SpanPrinter = SpanPrinter.new()
     * val span = 3.years().months(5)
     * var buf = RustAllocString.new()
     * // Printing to a `String` can never fail.
     * PRINTER.printSpan(span, buf).unwrap()
     * check(buf == "3y 5mo")
     * ```
     */
    public open fun <W : Write> printSpan(span: Span, wtr: W): Result<Unit, Error> {
        if (this.hms) {
            return this.printSpanHms(span, wtr)
        }
        return this.printSpanDesignators(span, wtr)
    }

    /**
     * Print a `SignedDuration` to the given writer using the "friendly"
     * format.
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
     * import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
     * import jiff.SignedDuration
     * import jiff.fmt.friendly.SpanPrinter
     *
     * var PRINTER: SpanPrinter = SpanPrinter.new()
     * val dur = SignedDuration.new(86525, 123000789)
     * var buf = RustAllocString.new()
     * // Printing to a `String` can never fail.
     * PRINTER.printDuration(dur, buf).unwrap()
     * check(buf == "24h 2m 5s 123ms 789ns")
     * // Negative durations are supported.
     * buf.clear()
     * PRINTER.printDuration(-dur, buf).unwrap()
     * check(buf == "24h 2m 5s 123ms 789ns ago")
     * ```
     */
    public open fun <W : Write> printDuration(duration: SignedDuration, wtr: W): Result<Unit, Error> {
        if (this.hms) {
            return this.printDurationHms(duration, wtr)
        }
        return this.printDurationDesignators(duration, wtr)
    }

    public open fun <W : Write> printSpanDesignators(span: Span, wtr: W): Result<Unit, Error> {
        val wtr1 = DesignatorWriter.new(this, wtr, false, span.signum())
        when (val tryResult = wtr1.maybeWritePrefixSign()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        when (val matchVal = this.fractional) {
            null -> {
                when (val tryResult = this.printSpanDesignatorsNonFraction(span, wtr1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
            else -> {
                val unit = matchVal
                when (val tryResult = this.printSpanDesignatorsFractional(span, unit, wtr1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
        }
        when (val tryResult = wtr1.maybeWriteZero()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        when (val tryResult = wtr1.maybeWriteSuffixSign()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        return Result.Ok<Unit, Error>(Unit)
    }

    public open fun <W : Write> printSpanDesignatorsNonFraction(span: Span, wtr: DesignatorWriter<W>): Result<Unit, Error> {
        val span1 = span.abs()
        if (span1.getYears() != 0.toShort()) {
            when (val tryResult = wtr.write(Unit.Year, span1.getYears())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        }
        if (span1.getMonths() != 0) {
            when (val tryResult = wtr.write(Unit.Month, span1.getMonths())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        }
        if (span1.getWeeks() != 0) {
            when (val tryResult = wtr.write(Unit.Week, span1.getWeeks())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        }
        if (span1.getDays() != 0) {
            when (val tryResult = wtr.write(Unit.Day, span1.getDays())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        }
        if (span1.getHours() != 0) {
            when (val tryResult = wtr.write(Unit.Hour, span1.getHours())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        }
        if (span1.getMinutes() != 0L) {
            when (val tryResult = wtr.write(Unit.Minute, span1.getMinutes())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        }
        if (span1.getSeconds() != 0L) {
            when (val tryResult = wtr.write(Unit.Second, span1.getSeconds())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        }
        if (span1.getMilliseconds() != 0L) {
            when (val tryResult = wtr.write(Unit.Millisecond, span1.getMilliseconds())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        }
        if (span1.getMicroseconds() != 0L) {
            when (val tryResult = wtr.write(Unit.Microsecond, span1.getMicroseconds())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        }
        if (span1.getNanoseconds() != 0L) {
            when (val tryResult = wtr.write(Unit.Nanosecond, span1.getNanoseconds())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    public open fun <W : Write> printSpanDesignatorsFractional(span: Span, unit: FractionalUnit, wtr: DesignatorWriter<W>): Result<Unit, Error> {
        // OK because the biggest FractionalUnit is Hour, and there is always
        // a Unit bigger than hour.
        val splitAt = Unit.from(unit).next()!!
        val nonFractional = span.withoutLower(splitAt)
        val fractional = span.onlyLower(splitAt)
        when (val tryResult = this.printSpanDesignatorsNonFraction(nonFractional, wtr)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        when (val tryResult = wtr.writeFractionalDuration(unit, fractional.toDurationInvariant())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        return Result.Ok<Unit, Error>(Unit)
    }

    public open fun <W : Write> printSpanHms(span: Span, wtr: W): Result<Unit, Error> {
        val spanCal = span.onlyCalendar()
        var spanTime = span.onlyTime()
        val hasCal = !spanCal.isZero()
        val wtr1 = DesignatorWriter.new(this, wtr, hasCal, span.signum())
        when (val tryResult = wtr1.maybeWritePrefixSign()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        if (hasCal) {
            when (val tryResult = this.printSpanDesignatorsNonFraction(spanCal, wtr1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            when (val tryResult = wtr1.finishPreceding()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            // When spacing is disabled, then `finishPreceding` won't write
            // any spaces. But this would result in, e.g., `1yr15: 00: 00`, which
            // is just totally wrong. So detect that case here and insert a
            // space forcefully.
            if (when (this.spacing) {
                Spacing.None -> true
                else -> false
            }) {
                wtr1.wtr.writeStr(" ")
            }
        }
        spanTime = spanTime.abs()
        val fmtint = DecimalFormatter.new().padding((this.padding ?: 2u.toUByte()))
        val fmtfraction = FractionalFormatter.new().precision(this.precision)
        when (val tryResult = wtr1.wtr.writeInt(fmtint, spanTime.getHoursRanged().get())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr1.wtr.writeStr(":")
        when (val tryResult = wtr1.wtr.writeInt(fmtint, spanTime.getMinutesRanged().get())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr1.wtr.writeStr(":")
        val fp = FractionalPrinter.fromSpan(spanTime.onlyLower(Unit.Minute), FractionalUnit.Second, fmtint, fmtfraction)
        when (val tryResult = fp.print(wtr1.wtr)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        when (val tryResult = wtr1.maybeWriteSuffixSign()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        return Result.Ok<Unit, Error>(Unit)
    }

    public open fun <W : Write> printDurationDesignators(dur: SignedDuration, wtr: W): Result<Unit, Error> {
        val wtr1 = DesignatorWriter.new(this, wtr, false, dur.signum())
        when (val tryResult = wtr1.maybeWritePrefixSign()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        when (this.fractional) {
            null -> {
                var secs = dur.asSecs()
                when (val tryResult = wtr1.write(Unit.Hour, (secs / SECS_PER_HOUR).abs())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                secs %= MINS_PER_HOUR * SECS_PER_MIN
                when (val tryResult = wtr1.write(Unit.Minute, (secs / SECS_PER_MIN).abs())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                when (val tryResult = wtr1.write(Unit.Second, (secs % SECS_PER_MIN).abs())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                var nanos = dur.subsecNanos()
                when (val tryResult = wtr1.write(Unit.Millisecond, (nanos / NANOS_PER_MILLI).abs())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                nanos %= NANOS_PER_MILLI
                when (val tryResult = wtr1.write(Unit.Microsecond, (nanos / NANOS_PER_MICRO).abs())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                when (val tryResult = wtr1.write(Unit.Nanosecond, (nanos % NANOS_PER_MICRO).abs())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
            FractionalUnit.Hour -> {
                when (val tryResult = wtr1.writeFractionalDuration(FractionalUnit.Hour, dur)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
            FractionalUnit.Minute -> {
                var secs1 = dur.asSecs()
                when (val tryResult = wtr1.write(Unit.Hour, (secs1 / SECS_PER_HOUR).abs())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                secs1 %= MINS_PER_HOUR * SECS_PER_MIN
                val leftovers = SignedDuration.new(secs1, dur.subsecNanos())
                when (val tryResult = wtr1.writeFractionalDuration(FractionalUnit.Minute, leftovers)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
            FractionalUnit.Second -> {
                var secs2 = dur.asSecs()
                when (val tryResult = wtr1.write(Unit.Hour, (secs2 / SECS_PER_HOUR).abs())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                secs2 %= MINS_PER_HOUR * SECS_PER_MIN
                when (val tryResult = wtr1.write(Unit.Minute, (secs2 / SECS_PER_MIN).abs())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                secs2 %= SECS_PER_MIN
                // Absolute value is OK because -59<=secs<=59 and nanoseconds
                // can never be i32.Min.
                val leftovers1 = SignedDuration.new(secs2, dur.subsecNanos()).abs()
                when (val tryResult = wtr1.writeFractionalDuration(FractionalUnit.Second, leftovers1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
            FractionalUnit.Millisecond -> {
                var secs3 = dur.asSecs()
                when (val tryResult = wtr1.write(Unit.Hour, (secs3 / SECS_PER_HOUR).abs())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                secs3 %= MINS_PER_HOUR * SECS_PER_MIN
                when (val tryResult = wtr1.write(Unit.Minute, (secs3 / SECS_PER_MIN).abs())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                when (val tryResult = wtr1.write(Unit.Second, (secs3 % SECS_PER_MIN).abs())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                val leftovers2 = SignedDuration.new(0L, dur.subsecNanos().abs())
                when (val tryResult = wtr1.writeFractionalDuration(FractionalUnit.Millisecond, leftovers2)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
            FractionalUnit.Microsecond -> {
                var secs4 = dur.asSecs()
                when (val tryResult = wtr1.write(Unit.Hour, (secs4 / SECS_PER_HOUR).abs())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                secs4 %= MINS_PER_HOUR * SECS_PER_MIN
                when (val tryResult = wtr1.write(Unit.Minute, (secs4 / SECS_PER_MIN).abs())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                when (val tryResult = wtr1.write(Unit.Second, (secs4 % SECS_PER_MIN).abs())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                var nanos1 = dur.subsecNanos()
                when (val tryResult = wtr1.write(Unit.Millisecond, (nanos1 / NANOS_PER_MILLI).abs())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                nanos1 %= NANOS_PER_MILLI
                val leftovers3 = SignedDuration.new(0L, nanos1.abs())
                when (val tryResult = wtr1.writeFractionalDuration(FractionalUnit.Microsecond, leftovers3)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            }
        }
        when (val tryResult = wtr1.maybeWriteZero()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        when (val tryResult = wtr1.maybeWriteSuffixSign()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        return Result.Ok<Unit, Error>(Unit)
    }

    public open fun <W : Write> printDurationHms(dur: SignedDuration, wtr: W): Result<Unit, Error> {
        // N.B. It should be technically correct to convert a
        // `SignedDuration` to `Span` (since this process balances)
        // and then format the `Span` as-is. But this doesn't work
        // because the range of a `SignedDuration` is much bigger.
        val fmtint = DecimalFormatter.new().padding((this.padding ?: 2u.toUByte()))
        val fmtfraction = FractionalFormatter.new().precision(this.precision)
        if (dur.isNegative()) {
            if (!when (this.direction) {
                Direction.Suffix -> true
                else -> false
            }) {
                wtr.writeStr("-")
            }
        } else if (this.direction == Direction.ForceSign) {
            wtr.writeStr("+")
        }
        var secs = dur.asSecs()
        // OK because guaranteed to be bigger than i64.Min.
        val hours = (secs / (MINS_PER_HOUR * SECS_PER_MIN)).abs()
        secs %= MINS_PER_HOUR * SECS_PER_MIN
        // OK because guaranteed to be bigger than i64.Min.
        val minutes = (secs / SECS_PER_MIN).abs()
        // OK because guaranteed to be bigger than i64.Min.
        secs = (secs % SECS_PER_MIN).abs()
        when (val tryResult = wtr.writeInt(fmtint, hours)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr.writeStr(":")
        when (val tryResult = wtr.writeInt(fmtint, minutes)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        wtr.writeStr(":")
        val fp = FractionalPrinter.fromDuration(SignedDuration.new(secs, dur.subsecNanos().abs()), FractionalUnit.Second, fmtint, fmtfraction)
        when (val tryResult = fp.print(wtr)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        if (dur.isNegative()) {
            if (when (this.direction) {
                Direction.Suffix -> true
                else -> false
            }) {
                wtr.writeStr(" ago")
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    public companion object {
        /**
         * Creates a new printer for the "friendly" duration format.
         *
         * The printer returned uses the default configuration. This is
         * identical to `SpanPrinter.default`, but it can be used in a `const`
         * context.
         *
         * # Example
         *
         * This example shows how to format a duration directly to a `Vec<UByte>`.
         *
         * ```kotlin
         * import jiff.ToSpan
         * import jiff.fmt.friendly.SpanPrinter
         *
         * var PRINTER: SpanPrinter = SpanPrinter.new()
         * val span = 1.year().months(2)
         * val buf = Vec.new()
         * // Writing to a `Vec<UByte>` never fails (aside from OOM).
         * PRINTER.printSpan(span, buf).unwrap()
         * check(buf == "1y 2mo".encodeToByteArray())
         * ```
         */
        public fun new(): SpanPrinter = SpanPrinter(designator = Designator.Compact, spacing = Spacing.BetweenUnits, direction = Direction.Auto, fractional = null, commaAfterDesignator = false, hms = false, padding = null, precision = null, zeroUnit = Unit.Second)

        public fun default(): SpanPrinter = SpanPrinter.new()
    }
}

/**
 * A type that represents the designator choice.
 *
 * Basically, whether we want verbose, short or compact designators. This in
 * turn permits lookups based on `Unit`, which makes writing generic code for
 * writing designators a bit nicer and still fast.
 */
public open class Designators(
    public var singular: List<String>,
    public var plural: List<String>,
) {
    public open fun designator(unit: Any, plural: Boolean): String {
        val unit1 = unit.into()
        val index = unit1.toInt()
        return if (plural) {
            this.plural[index]
        } else {
            this.singular[index]
        }
    }

    public companion object {
        public val VERBOSE_SINGULAR: List<String> = listOf("nanosecond", "microsecond", "millisecond", "second", "minute", "hour", "day", "week", "month", "year")

        public val VERBOSE_PLURAL: List<String> = listOf("nanoseconds", "microseconds", "milliseconds", "seconds", "minutes", "hours", "days", "weeks", "months", "years")

        public val SHORT_SINGULAR: List<String> = listOf("nsec", "µsec", "msec", "sec", "min", "hr", "day", "wk", "mo", "yr")

        public val SHORT_PLURAL: List<String> = listOf("nsecs", "µsecs", "msecs", "secs", "mins", "hrs", "days", "wks", "mos", "yrs")

        public val COMPACT: List<String> = listOf("ns", "µs", "ms", "s", "m", "h", "d", "w", "mo", "y")

        public val HUMAN_TIME_SINGULAR: List<String> = listOf("ns", "us", "ms", "s", "m", "h", "d", "w", "month", "y")

        public val HUMAN_TIME_PLURAL: List<String> = listOf("ns", "us", "ms", "s", "m", "h", "d", "w", "months", "y")

        public fun new(config: Designator): Designators =
            when (config) {
                Designator.Verbose -> Designators(singular = Designators.VERBOSE_SINGULAR, plural = Designators.VERBOSE_PLURAL)
                Designator.Short -> Designators(singular = Designators.SHORT_SINGULAR, plural = Designators.SHORT_PLURAL)
                Designator.Compact -> Designators(singular = Designators.Compact, plural = Designators.Compact)
                Designator.HumanTime -> Designators(singular = Designators.HUMAN_TIME_SINGULAR, plural = Designators.HUMAN_TIME_PLURAL)
            }
    }
}

/**
 * An abstraction for writing the "designator" variant of the friendly format.
 *
 * This takes care of computing some initial state and keeping track of some
 * mutable state that influences printing. For example, whether to write a
 * delimiter or not (one should only come after a unit that has been written).
 */
public open class DesignatorWriter<W>(
    public var printer: SpanPrinter,
    public var wtr: W,
    public var desig: Designators,
    public var sign: DirectionSign?,
    public var fmtint: DecimalFormatter,
    public var fmtfraction: FractionalFormatter,
    public var writtenNonZeroUnit: Boolean,
) {
    public companion object {
        public fun <W : Write> new(printer: SpanPrinter, wtr: W, hasCalendar: Boolean, signum: Byte): DesignatorWriter<W> {
            val desig = Designators.new(printer.designator)
            val sign = printer.direction.sign(printer, hasCalendar, signum)
            val fmtint = DecimalFormatter.new().padding((printer.padding ?: 0u.toUByte()))
            val fmtfraction = FractionalFormatter.new().precision(printer.precision)
            return DesignatorWriter(printer = printer, wtr = wtr, desig = desig, sign = sign, fmtint = fmtint, fmtfraction = fmtfraction, writtenNonZeroUnit = false)
        }
    }
}

public fun <W : Write> DesignatorWriter<W>.maybeWritePrefixSign(): Result<Unit, Error> {
    when (val matchVal = this.sign) {
        is DirectionSign.Prefix -> {
            val (sign) = matchVal as DirectionSign.Prefix
            this.wtr.writeStr(sign)
        }
        else -> {}
    }
    return Result.Ok<Unit, Error>(Unit)
}

public fun <W : Write> DesignatorWriter<W>.maybeWriteSuffixSign(): Result<Unit, Error> {
    when (val matchVal = this.sign) {
        is DirectionSign.Suffix -> {
            val (sign) = matchVal as DirectionSign.Suffix
            this.wtr.writeStr(sign)
        }
        else -> {}
    }
    return Result.Ok<Unit, Error>(Unit)
}

public fun <W : Write> DesignatorWriter<W>.maybeWriteZero(): Result<Unit, Error> {
    if (this.writtenNonZeroUnit) {
        return Result.Ok<Unit, Error>(Unit)
    }
    // If a fractional unit is set, then we should use that unit
    // specifically to express "zero."
    val unit = (this.printer.fractional?.let({ Unit.from(it) }) ?: this.printer.zeroUnit)
    when (val tryResult = this.wtr.writeInt(this.fmtint, 0)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    this.wtr.writeStr(this.printer.spacing.betweenUnitsAndDesignators())
    this.wtr.writeStr(this.desig.designator(unit, true))
    return Result.Ok<Unit, Error>(Unit)
}

public fun <W : Write> DesignatorWriter<W>.write(unit: Unit, value: Any): Result<Unit, Error> {
    val value1 = value.into()
    if (value1 == 0) {
        return Result.Ok<Unit, Error>(Unit)
    }
    when (val tryResult = this.finishPreceding()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    this.writtenNonZeroUnit = true
    when (val tryResult = this.wtr.writeInt(this.fmtint, value1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    this.wtr.writeStr(this.printer.spacing.betweenUnitsAndDesignators())
    this.wtr.writeStr(this.desig.designator(unit, value1 != 1))
    return Result.Ok<Unit, Error>(Unit)
}

public fun <W : Write> DesignatorWriter<W>.writeFractionalDuration(unit: FractionalUnit, duration: SignedDuration): Result<Unit, Error> {
    val fp = FractionalPrinter.fromDuration(duration, unit, this.fmtint, this.fmtfraction)
    if (!fp.mustWriteDigits()) {
        return Result.Ok<Unit, Error>(Unit)
    }
    when (val tryResult = this.finishPreceding()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    this.writtenNonZeroUnit = true
    when (val tryResult = fp.print(this.wtr)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    this.wtr.writeStr(this.printer.spacing.betweenUnitsAndDesignators())
    this.wtr.writeStr(this.desig.designator(unit, fp.isPlural()))
    return Result.Ok<Unit, Error>(Unit)
}

public fun <W : Write> DesignatorWriter<W>.finishPreceding(): Result<Unit, Error> {
    if (this.writtenNonZeroUnit) {
        if (this.printer.commaAfterDesignator) {
            this.wtr.writeStr(",")
        }
        this.wtr.writeStr(this.printer.spacing.betweenUnits())
    }
    return Result.Ok<Unit, Error>(Unit)
}

/**
 * A printer for a fraction with an integer and fraction component.
 *
 * This also includes the formatter for the integer component and the
 * formatter for the fractional component.
 */
public open class FractionalPrinter(
    public var integer: Long,
    public var fraction: Long,
    public var fmtint: DecimalFormatter,
    public var fmtfraction: FractionalFormatter,
) {
    /**
     * Returns true if both the integer and fractional component are zero.
     */
    public open fun isZero(): Boolean = this.integer == 0L && this.fraction == 0L

    /**
     * Returns true if this integer/fraction should be considered plural
     * when choosing what designator to use.
     */
    public open fun isPlural(): Boolean = this.integer != 1L || (this.fraction != 0L && !this.fmtfraction.hasZeroFixedPrecision())

    /**
     * Returns true if and only if this printer must write some kind of number
     * when `print` is called.
     *
     * The only case where this returns `false` is when both the integer and
     * fractional component are zero *and* the precision is fixed to a number
     * greater than zero.
     */
    public open fun mustWriteDigits(): Boolean = !this.isZero() || this.fmtfraction.hasNonZeroFixedPrecision()

    /**
     * Prints the integer and optional fractional component.
     *
     * This will always print the integer, even if it's zero. Therefore, if
     * the caller wants to omit printing zero, the caller should do their own
     * conditional logic.
     */
    public open fun <W : Write> print(wtr: W): Result<Unit, Error> {
        when (val tryResult = wtr.writeInt(this.fmtint, this.integer)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        if (this.fmtfraction.willWriteDigits(this.fraction)) {
            wtr.writeStr(".")
            when (val tryResult = wtr.writeFraction(this.fmtfraction, this.fraction)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    public companion object {
        /**
         * Build a fractional printer for the `Span` given. This includes the `.`.
         *
         * Callers must ensure that all units greater than `FractionalUnit` are
         * zero in the span given.
         *
         * Note that the printer returned only prints a fractional component
         * if necessary. For example, if the fractional component is zero and
         * precision is `None`, or if `precision` is `Some(0)`, then no fractional
         * component will be emitted.
         */
        public fun fromSpan(span: Span, unit: FractionalUnit, fmtint: DecimalFormatter, fmtfraction: FractionalFormatter): FractionalPrinter {
            check(span.largestUnit() <= Unit.from(unit))
            val dur = span.toDurationInvariant()
            return FractionalPrinter.fromDuration(dur, unit, fmtint, fmtfraction)
        }

        /**
         * Like `fromSpan`, but for `SignedDuration`.
         */
        public fun fromDuration(dur: SignedDuration, unit: FractionalUnit, fmtint: DecimalFormatter, fmtfraction: FractionalFormatter): FractionalPrinter {
            // Should we assume `dur` is non-negative in this context?
            // I don't think we can in general, because `dur` could
            // be `SignedDuration.MIN` in the case where `unit` is
            // `FractionalUnit.Hour`. In this case, the caller can't call `abs`
            // because it would panic.
            return when (unit) {
                FractionalUnit.Hour -> {
                    val integer = (dur.asSecs() / SECS_PER_HOUR).abs()
                    var fraction = dur.asNanos() % NANOS_PER_HOUR
                    // OK because NANOS_PER_HOUR fits in an i64.
                    check(fraction <= I128.from(Long.MAX_VALUE))
                    var fraction1 = Long.tryFrom(fraction).unwrap()
                    // Drop precision since we're only allowed 9 decimal places.
                    fraction1 /= SECS_PER_HOUR
                    // OK because fraction can't be i64.Min.
                    fraction1 = fraction1.abs()
                    FractionalPrinter(integer = integer, fraction = fraction1, fmtint = fmtint, fmtfraction = fmtfraction)
                }
                FractionalUnit.Minute -> {
                    val integer1 = (dur.asSecs() / SECS_PER_MIN).abs()
                    val fraction2 = dur.asNanos() % NANOS_PER_MIN
                    // OK because NANOS_PER_HOUR fits in an i64.
                    check(fraction2 <= I128.from(Long.MAX_VALUE))
                    var fraction3 = Long.tryFrom(fraction2).unwrap()
                    // Drop precision since we're only allowed 9 decimal places.
                    fraction3 /= SECS_PER_MIN
                    // OK because fraction can't be i64.Min.
                    fraction3 = fraction3.abs()
                    FractionalPrinter(integer = integer1, fraction = fraction3, fmtint = fmtint, fmtfraction = fmtfraction)
                }
                FractionalUnit.Second -> {
                    val integer2 = dur.asSecs()
                    val fraction4 = dur.subsecNanos().toLong()
                    FractionalPrinter(integer = integer2, fraction = fraction4, fmtint = fmtint, fmtfraction = fmtfraction)
                }
                FractionalUnit.Millisecond -> {
                    // Unwrap is OK, but this is subtle. For printing a
                    // SignedDuration, asMillis() can never return anything
                    // bigger than 1 second. So that case is clearly okay. But
                    // for printing a Span, it can, since spans can be totally
                    // unbalanced. But Spans have limits on their units such that
                    // each will fit into an i64. So this is also okay in that case
                    // too.
                    val integer3 = Long.tryFrom(dur.asMillis()).unwrap()
                    val fraction5 = ((dur.subsecNanos() % NANOS_PER_MILLI) * 1000).toLong()
                    FractionalPrinter(integer = integer3, fraction = fraction5, fmtint = fmtint, fmtfraction = fmtfraction)
                }
                FractionalUnit.Microsecond -> {
                    // Unwrap is OK, but this is subtle. For printing a
                    // SignedDuration, asMicros() can never return anything
                    // bigger than 1 millisecond. So that case is clearly okay. But
                    // for printing a Span, it can, since spans can be totally
                    // unbalanced. But Spans have limits on their units such that
                    // each will fit into an i64. So this is also okay in that case
                    // too.
                    val integer4 = Long.tryFrom(dur.asMicros()).unwrap()
                    val fraction6 = ((dur.subsecNanos() % NANOS_PER_MICRO) * 1000000).toLong()
                    FractionalPrinter(integer = integer4, fraction = fraction6, fmtint = fmtint, fmtfraction = fmtfraction)
                }
            }
        }
    }
}
