// port-lint: source util/round/mode.rs
package io.github.kotlinmania.jiff.util.round.mode

import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.util.libm.Float
import io.github.kotlinmania.jiff.util.libm.abs
import io.github.kotlinmania.jiff.util.libm.round
import io.github.kotlinmania.jiff.util.libm.signum
import io.github.kotlinmania.jiff.util.rangeint.RInto
import io.github.kotlinmania.jiff.util.rangeint.Ri128
import io.github.kotlinmania.jiff.util.rangeint.Ri64
import io.github.kotlinmania.jiff.util.t.NoUnits128
import io.github.kotlinmania.jiff.util.t.c
import io.github.kotlinmania.jiff.util.t.c128
import io.github.kotlinmania.rustlang.core.intrinsics.kmCeilf64
import io.github.kotlinmania.rustlang.core.intrinsics.kmFabsf64
import io.github.kotlinmania.rustlang.core.intrinsics.kmFloorf64
import io.github.kotlinmania.rustlang.core.intrinsics.kmRoundf64
import io.github.kotlinmania.rustlang.core.intrinsics.kmTruncf64
import io.github.kotlinmania.rustlang.core.num.divCeil
import io.github.kotlinmania.rustlang.core.num.f64.signum
import io.github.kotlinmania.rustlang.core.num.saturatingMul

/**
 * The mode for dealing with the remainder when rounding datetimes or spans.
 *
 * This is used in APIs like [`Span.round`](Span.round) for rounding
 * spans, and APIs like [`Zoned.round`](Zoned.round) for rounding
 * datetimes.
 *
 * In the documentation for each variant, we refer to concepts like the
 * "smallest" unit and the "rounding increment." These are best described
 * in the documentation for what you're rounding. For example,
 * [`SpanRound.smallest`](SpanRound.smallest)
 * and [`SpanRound.increment`](SpanRound.increment).
 *
 * # Example
 *
 * This shows how to round a span with a different rounding mode than the
 * default:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.RoundMode
 * import jiff.SpanRound
 * import jiff.ToSpan
 * import jiff.Unit
 *
 * // The default rounds like how you were taught in school:
 * check(when (val tryResult = 1.hour().minutes(59).round(Unit.Hour)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 2.hours().fieldwise())
 * // But we can change the mode, e.g., truncation:
 * val options = SpanRound.new().smallest(Unit.Hour).mode(RoundMode.Trunc)
 * check(when (val tryResult = 1.hour().minutes(59).round(options)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == 1.hour().fieldwise())
 * return Result.Ok(Unit)
 * ```
 */
public sealed class RoundMode {
    /**
     * Rounds toward positive infinity.
     *
     * For negative spans and datetimes, this option will make the value
     * smaller, which could be unexpected. To round away from zero, use
     * `Expand`.
     */
    public data object Ceil : RoundMode()
    /**
     * Rounds toward negative infinity.
     *
     * This mode acts like `Trunc` for positive spans and datetimes, but
     * for negative values it will make the value larger, which could be
     * unexpected. To round towards zero, use `Trunc`.
     */
    public data object Floor : RoundMode()
    /**
     * Rounds away from zero like `Ceil` for positive spans and datetimes,
     * and like `Floor` for negative spans and datetimes.
     */
    public data object Expand : RoundMode()
    /**
     * Rounds toward zero, chopping off any fractional part of a unit.
     *
     * This is the default when rounding spans returned from
     * datetime arithmetic. (But it is not the default for
     * [`Span.round`](Span.round).)
     */
    public data object Trunc : RoundMode()
    /**
     * Rounds to the nearest allowed value like `HalfExpand`, but when there
     * is a tie, round towards positive infinity like `Ceil`.
     */
    public data object HalfCeil : RoundMode()
    /**
     * Rounds to the nearest allowed value like `HalfExpand`, but when there
     * is a tie, round towards negative infinity like `Floor`.
     */
    public data object HalfFloor : RoundMode()
    /**
     * Rounds to the nearest value allowed by the rounding increment and the
     * smallest unit. When there is a tie, round away from zero like `Ceil`
     * for positive spans and datetimes and like `Floor` for negative spans
     * and datetimes.
     *
     * This corresponds to how rounding is often taught in school.
     *
     * This is the default for rounding spans and datetimes.
     */
    public data object HalfExpand : RoundMode()
    /**
     * Rounds to the nearest allowed value like `HalfExpand`, but when there
     * is a tie, round towards zero like `Trunc`.
     */
    public data object HalfTrunc : RoundMode()
    /**
     * Rounds to the nearest allowed value like `HalfExpand`, but when there
     * is a tie, round towards the value that is an even multiple of the
     * rounding increment. For example, with a rounding increment of `3`,
     * the number `10` would round up to `12` instead of down to `9`, because
     * `12` is an even multiple of `3`, where as `9` is is an odd multiple.
     */
    public data object HalfEven : RoundMode()

    public fun rustEquals(other: RoundMode): Boolean = this == other

    private fun kmDiscriminant(): Int =
        when (this) {
        Ceil -> 0
        Floor -> 1
        Expand -> 2
        Trunc -> 3
        HalfCeil -> 4
        HalfFloor -> 5
        HalfExpand -> 6
        HalfTrunc -> 7
        HalfEven -> 8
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
     * Given a `quantity` in nanoseconds and an `increment` in units of
     * `unit`, this rounds it according to this mode and returns the result
     * in nanoseconds.
     */
    public open fun roundByUnitInNanoseconds(quantity: RInto<NoUnits128>, unit: Unit, increment: RInto<NoUnits128>): NoUnits128 {
        val quantity1 = quantity.rinto()
        val increment1 = unit.nanoseconds() * increment.rinto()
        val rounded = this.round(quantity1, increment1)
        return rounded
    }

    public open fun round(quantity: RInto<NoUnits128>, increment: RInto<NoUnits128>): NoUnits128 {
        // ref: https://tc39.es/proposal-temporal/#sec-temporal-roundnumbertoincrement
        fun inner(mode: RoundMode, quantity1: NoUnits128, increment1: NoUnits128): NoUnits128 {
            var quotient = quantity1.divCeil(increment1)
            val remainder = quantity1.remCeil(increment1)
            if (remainder == 0) {
                return quantity1
            }
            val sign =
                if (remainder < 0) {
                    c128(-1L)
                } else {
                    c128(1L)
                }
            val tiebreaker = (remainder * c128(2L)).abs()
            val tie = tiebreaker == increment1
            val expandIsNearer = tiebreaker > increment1
            // ref: https://tc39.es/proposal-temporal/#sec-temporal-roundnumbertoincrement
            when (mode) {
                RoundMode.Ceil -> {
                    if (sign > 0) {
                        quotient += sign
                    }
                }
                RoundMode.Floor -> {
                    if (sign < 0) {
                        quotient += sign
                    }
                }
                RoundMode.Expand -> {
                    quotient += sign
                }
                RoundMode.Trunc -> {}
                RoundMode.HalfCeil -> {
                    if (expandIsNearer || (tie && sign > 0)) {
                        quotient += sign
                    }
                }
                RoundMode.HalfFloor -> {
                    if (expandIsNearer || (tie && sign < 0)) {
                        quotient += sign
                    }
                }
                RoundMode.HalfExpand -> {
                    if (expandIsNearer || tie) {
                        quotient += sign
                    }
                }
                RoundMode.HalfTrunc -> {
                    if (expandIsNearer) {
                        quotient += sign
                    }
                }
                RoundMode.HalfEven -> {
                    if (expandIsNearer || (tie && quotient % c(2L) == 1)) {
                        quotient += sign
                    }
                }
            }
            // We use saturating arithmetic here because this can overflow
            // when `quantity` is the max value. Since we're rounding, we just
            // refuse to go over the maximum. I'm not 100% convinced this is
            // correct, but I think the only alternative is to return an error,
            // and I'm not sure that's ideal either.
            return quotient.saturatingMul(increment1)
        }
        return inner(this, quantity.rinto(), increment.rinto())
    }

    public open fun roundFloat(quantity: Double, increment: NoUnits128): NoUnits128 {
        val quotient = quantity / (increment.get().toDouble())
        val rounded =
            when (this) {
                RoundMode.Ceil -> kmCeilf64(quotient)
                RoundMode.Floor -> kmFloorf64(quotient)
                RoundMode.Expand -> {
                    if (quotient < 0.0) {
                        kmFloorf64(quotient)
                    } else {
                        kmCeilf64(quotient)
                    }
                }
                RoundMode.Trunc -> kmTruncf64(quotient)
                RoundMode.HalfCeil -> {
                    if (quotient % 1.0 == 0.5) {
                        kmCeilf64(quotient)
                    } else {
                        kmRoundf64(quotient)
                    }
                }
                RoundMode.HalfFloor -> {
                    if (quotient % 1.0 == 0.5) {
                        kmFloorf64(quotient)
                    } else {
                        kmRoundf64(quotient)
                    }
                }
                RoundMode.HalfExpand -> {
                    quotient.signum() * kmRoundf64(kmFabsf64(quotient))
                }
                RoundMode.HalfTrunc -> {
                    if (quotient % 1.0 == 0.5) {
                        kmTruncf64(quotient)
                    } else {
                        kmRoundf64(quotient)
                    }
                }
                RoundMode.HalfEven -> {
                    if (quotient % 1.0 == 0.5) {
                        kmTruncf64(quotient) + (quotient % 2.0)
                    } else {
                        kmRoundf64(quotient)
                    }
                }
            }
        val rounded1 = Ri64.new(rounded.toLong())!!
        return Ri128.rfrom(rounded1.saturatingMul(increment))
    }
}
