// port-lint: source civil/weekday.rs
package io.github.kotlinmania.jiff.civil.weekday

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.shared.util.itime.IWeekday
import io.github.kotlinmania.jiff.util.rangeint.RInto
import io.github.kotlinmania.jiff.util.t.NoUnits
import io.github.kotlinmania.jiff.util.t.WeekdayOne
import io.github.kotlinmania.jiff.util.t.WeekdayZero
import io.github.kotlinmania.jiff.util.t.c
import io.github.kotlinmania.rustlang.core.array.iter.IntoIter
import io.github.kotlinmania.rustlang.core.iter.adapters.cycle.Cycle
import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.mem.TransparentTypeLayout
import io.github.kotlinmania.rustlang.core.mem.TypeLayout
import io.github.kotlinmania.rustlang.core.num.wrappingAdd
import io.github.kotlinmania.rustlang.core.num.wrappingSub
import io.github.kotlinmania.rustlang.core.ops.arith.Add
import io.github.kotlinmania.rustlang.core.ops.arith.AddAssign
import io.github.kotlinmania.rustlang.core.ops.arith.Sub
import io.github.kotlinmania.rustlang.core.ops.arith.SubAssign
import io.github.kotlinmania.rustlang.core.result.Result

/**
 * A representation for the day of the week.
 *
 * The default representation follows ISO 8601. That is, the week starts with
 * Monday and numbering starts at `1`. However, the various constructors and
 * accessors support using other schemes in wide use:
 *
 * * [Weekday.fromMondayZeroOffset] builds a weekday from
 * a scheme that starts the week on Monday at offset `0`, while
 * [Weekday.toMondayZeroOffset] converts to it.
 * * [Weekday.fromMondayOneOffset] builds a weekday from a scheme
 * that starts the week on Monday at offset `1` (the default representation),
 * while [Weekday.toMondayOneOffset] converts to it.
 * * [Weekday.fromSundayZeroOffset] builds a weekday from
 * a scheme that starts the week on Sunday at offset `0`, while
 * [Weekday.toSundayZeroOffset] converts to it.
 * * [Weekday.fromSundayOneOffset] builds a weekday from
 * a scheme that starts the week on Sunday at offset `1`, while
 * [Weekday.toSundayOneOffset] converts to it.
 *
 * # Arithmetic
 *
 * This type provides [Weekday.wrappingAdd] and [Weekday.wrappingSub]
 * for performing wrapping arithmetic on weekdays. These are also available
 * via operator overloading:
 *
 * ```kotlin
 * import jiff.civil.Weekday
 *
 * check(Weekday.Monday + 1 == Weekday.Tuesday)
 * check(Weekday.Sunday - 1 == Weekday.Saturday)
 * ```
 *
 * # Comparisons
 *
 * This type provides `Eq` and `PartialEq` trait implementations for easy
 * comparison:
 *
 * ```kotlin
 * import jiff.civil.Weekday
 *
 * check(Weekday.Wednesday == Weekday.Wednesday + 7)
 * check(Weekday.Thursday != Weekday.Friday)
 * ```
 *
 * But this type specifically does not provide `Ord` or `PartialOrd` trait
 * implementations. Such an implementation would require deciding whether
 * Sunday is less than Monday or greater than Monday. The former case
 * corresponds to a week scheme where Sunday is the first day in the week,
 * where as the latter corresponds to a scheme where Monday is the first day.
 * Since both schemes are in widespread use, it would be inappropriate to bake
 * in an assumption of one or the other. Instead, one can convert a weekday
 * into the desired offset scheme, and then compare the offsets:
 *
 * ```kotlin
 * import jiff.civil.Weekday
 *
 * val (sun, mon) = Pair(Weekday.Sunday, Weekday.Monday)
 * check(sun.toSundayZeroOffset() < mon.toSundayZeroOffset())
 * check(sun.toMondayZeroOffset() > mon.toMondayZeroOffset())
 * ```
 *
 * # Example
 *
 * This example shows the result of converting to and from different schemes:
 *
 * ```kotlin
 * import jiff.civil.Weekday
 *
 * // The different representations of Monday.
 * check(Weekday.Monday.toMondayZeroOffset() == 0)
 * check(Weekday.Monday.toMondayOneOffset() == 1)
 * check(Weekday.Monday.toSundayZeroOffset() == 1)
 * check(Weekday.Monday.toSundayOneOffset() == 2)
 * // The different representations of Sunday.
 * check(Weekday.Sunday.toMondayZeroOffset() == 6)
 * check(Weekday.Sunday.toMondayOneOffset() == 7)
 * check(Weekday.Sunday.toSundayZeroOffset() == 0)
 * check(Weekday.Sunday.toSundayOneOffset() == 1)
 * ```
 */
public sealed class Weekday(
    public val value: UByte,
) : Add<Byte, Weekday>, AddAssign<Byte>, Sub<Byte, Weekday>, SubAssign<Byte> {
    public data object Monday : Weekday(1u.toUByte())
    public data object Tuesday : Weekday(2u.toUByte())
    public data object Wednesday : Weekday(3u.toUByte())
    public data object Thursday : Weekday(4u.toUByte())
    public data object Friday : Weekday(5u.toUByte())
    public data object Saturday : Weekday(6u.toUByte())
    public data object Sunday : Weekday(7u.toUByte())

    public fun rustEquals(other: Weekday): Boolean = this == other

    public fun toByte(): Byte = value.toByte()

    public fun toUByte(): UByte = value

    public fun toShort(): Short = value.toShort()

    public fun toUShort(): UShort = value.toUShort()

    public fun toInt(): Int = value.toInt()

    public fun toUInt(): UInt = value.toUInt()

    public fun toLong(): Long = value.toLong()

    public fun toULong(): ULong = value.toULong()

    /**
     * Returns this weekday as an offset.
     *
     * The offset returned is computed based on a week that starts with Monday
     * and begins numbering at `0`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.Weekday
     *
     * check(Weekday.Thursday.toMondayZeroOffset() == 3)
     * ```
     */
    public open fun toMondayZeroOffset(): Byte = this.toMondayZeroOffsetRanged().get()

    /**
     * Returns this weekday as an offset.
     *
     * The offset returned is computed based on a week that starts with Monday
     * and begins numbering at `1`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.Weekday
     *
     * check(Weekday.Thursday.toMondayOneOffset() == 4)
     * ```
     */
    public open fun toMondayOneOffset(): Byte = this.toMondayOneOffsetRanged().get()

    /**
     * Returns this weekday as an offset.
     *
     * The offset returned is computed based on a week that starts with Sunday
     * and begins numbering at `0`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.Weekday
     *
     * check(Weekday.Thursday.toSundayZeroOffset() == 4)
     * ```
     */
    public open fun toSundayZeroOffset(): Byte = this.toSundayZeroOffsetRanged().get()

    /**
     * Returns this weekday as an offset.
     *
     * The offset returned is computed based on a week that starts with Sunday
     * and begins numbering at `1`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.Weekday
     *
     * check(Weekday.Thursday.toSundayOneOffset() == 5)
     * ```
     */
    public open fun toSundayOneOffset(): Byte = this.toSundayOneOffsetRanged().get()

    /**
     * Returns the next weekday, wrapping around at the end of week to the
     * beginning of the week.
     *
     * This is a convenience routing for calling [Weekday.wrappingAdd]
     * with a value of `1`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.Weekday
     *
     * check(Weekday.Wednesday.next() == Weekday.Thursday)
     * check(Weekday.Sunday.next() == Weekday.Monday)
     * check(Weekday.Saturday.next() == Weekday.Sunday)
     * ```
     */
    public open fun next(): Weekday = this.wrappingAdd(1)

    /**
     * Returns the previous weekday, wrapping around at the beginning of week
     * to the end of the week.
     *
     * This is a convenience routing for calling [Weekday.wrappingSub]
     * with a value of `1`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.Weekday
     *
     * check(Weekday.Wednesday.previous() == Weekday.Tuesday)
     * check(Weekday.Sunday.previous() == Weekday.Saturday)
     * check(Weekday.Saturday.previous() == Weekday.Friday)
     * ```
     */
    public open fun previous(): Weekday = this.wrappingSub(1)

    /**
     * Returns the number of days from `other` to this weekday.
     *
     * Adding the returned number of days to `other` is guaranteed to sum to
     * this weekday. The number of days returned is guaranteed to be in the
     * range `0 ..= 6`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.Weekday
     *
     * check(Weekday.Friday.since(Weekday.Tuesday) == 3)
     * check(Weekday.Tuesday.since(Weekday.Tuesday) == 0)
     * check(Weekday.Monday.since(Weekday.Sunday) == 1)
     * check(Weekday.Sunday.since(Weekday.Monday) == 6)
     * ```
     */
    public open fun since(other: Weekday): Byte = this.sinceRanged(other).get()

    /**
     * Returns the number of days until `other` from this weekday.
     *
     * Adding the returned number of days to this weekday is guaranteed to sum
     * to `other` weekday. The number of days returned is guaranteed to be in
     * the range `0 ..= 6`.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.Weekday
     *
     * check(Weekday.Friday.until(Weekday.Tuesday) == 4)
     * check(Weekday.Tuesday.until(Weekday.Tuesday) == 0)
     * check(Weekday.Monday.until(Weekday.Sunday) == 6)
     * check(Weekday.Sunday.until(Weekday.Monday) == 1)
     * ```
     */
    public open fun until(other: Weekday): Byte = this.untilRanged(other).get()

    /**
     * Add the given number of days to this weekday, using wrapping arithmetic,
     * and return the resulting weekday.
     *
     * Adding a multiple of `7` (including `0`) is guaranteed to produce the
     * same weekday as this one.
     *
     * Note that this routine is also available via the `+` operator.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.Weekday
     *
     * check(Weekday.Sunday.wrappingAdd(1) == Weekday.Monday)
     * check(Weekday.Sunday.wrappingAdd(2) == Weekday.Tuesday)
     * check(Weekday.Saturday.wrappingAdd(1) == Weekday.Sunday)
     * check(Weekday.Saturday.wrappingAdd(7) == Weekday.Saturday)
     * check(Weekday.Sunday.wrappingAdd(-1) == Weekday.Saturday)
     * ```
     *
     * Wrapping arithmetic is also performed by the `+` operator:
     *
     * ```kotlin
     * import jiff.civil.Weekday
     *
     * check(Weekday.Sunday + 1 == Weekday.Monday)
     * check(Weekday.Sunday + 2 == Weekday.Tuesday)
     * check(Weekday.Saturday + 1 == Weekday.Sunday)
     * check(Weekday.Saturday + 7 == Weekday.Saturday)
     * check(Weekday.Sunday + -1 == Weekday.Saturday)
     * // The weekday can also be on the right hand side of addition:
     * check(1 + Weekday.Sunday == Weekday.Monday)
     * ```
     */
    public open fun wrappingAdd(days: Long): Weekday {
        val start = NoUnits.rfrom(this.toMondayZeroOffsetRanged())
        // OK because all i64 values fit in a NoUnits.
        val rhs = NoUnits.new(days)!!
        val end = start.wrappingAdd(rhs) % c(7L)
        return Weekday.fromMondayZeroOffsetRanged(end)
    }

    /**
     * Subtract the given number of days from this weekday, using wrapping
     * arithmetic, and return the resulting weekday.
     *
     * Subtracting a multiple of `7` (including `0`) is guaranteed to produce
     * the same weekday as this one.
     *
     * Note that this routine is also available via the `-` operator.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.Weekday
     *
     * check(Weekday.Sunday.wrappingSub(1) == Weekday.Saturday)
     * check(Weekday.Sunday.wrappingSub(2) == Weekday.Friday)
     * check(Weekday.Saturday.wrappingSub(1) == Weekday.Friday)
     * check(Weekday.Saturday.wrappingSub(7) == Weekday.Saturday)
     * check(Weekday.Sunday.wrappingSub(-1) == Weekday.Monday)
     * ```
     *
     * Wrapping arithmetic is also performed by the `-` operator:
     *
     * ```kotlin
     * import jiff.civil.Weekday
     *
     * check(Weekday.Sunday - 1 == Weekday.Saturday)
     * check(Weekday.Sunday - 2 == Weekday.Friday)
     * check(Weekday.Saturday - 1 == Weekday.Friday)
     * check(Weekday.Saturday - 7 == Weekday.Saturday)
     * check(Weekday.Sunday - -1 == Weekday.Monday)
     * ```
     *
     * Unlike addition, since subtraction is not commutative and negating a
     * weekday has no semantic meaning, the weekday cannot be on the right
     * hand side of the `-` operator.
     */
    public open fun wrappingSub(days: Long): Weekday = this.wrappingAdd(-days)

    /**
     * Starting with this weekday, this returns an unending iterator that
     * cycles forward through the days of the week.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.Weekday
     *
     * var it = Weekday.Tuesday.cycleForward()
     * check(it.next() == Weekday.Tuesday)
     * check(it.next() == Weekday.Wednesday)
     * check(it.next() == Weekday.Thursday)
     * check(it.next() == Weekday.Friday)
     * check(it.next() == Weekday.Saturday)
     * check(it.next() == Weekday.Sunday)
     * check(it.next() == Weekday.Monday)
     * check(it.next() == Weekday.Tuesday)
     * ```
     */
    public open fun cycleForward(): WeekdaysForward {
        val nexts = listOf(this, this.wrappingAdd(1), this.wrappingAdd(2), this.wrappingAdd(3), this.wrappingAdd(4), this.wrappingAdd(5), this.wrappingAdd(6))
        return WeekdaysForward(it = ArrayDeque(nexts).cycle())
    }

    /**
     * Starting with this weekday, this returns an unending iterator that
     * cycles backward through the days of the week.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.civil.Weekday
     *
     * var it = Weekday.Tuesday.cycleReverse()
     * check(it.next() == Weekday.Tuesday)
     * check(it.next() == Weekday.Monday)
     * check(it.next() == Weekday.Sunday)
     * check(it.next() == Weekday.Saturday)
     * check(it.next() == Weekday.Friday)
     * check(it.next() == Weekday.Thursday)
     * check(it.next() == Weekday.Wednesday)
     * check(it.next() == Weekday.Tuesday)
     * ```
     */
    public open fun cycleReverse(): WeekdaysReverse {
        val nexts = listOf(this, this.wrappingSub(1), this.wrappingSub(2), this.wrappingSub(3), this.wrappingSub(4), this.wrappingSub(5), this.wrappingSub(6))
        return WeekdaysReverse(it = ArrayDeque(nexts).cycle())
    }

    public open fun toMondayZeroOffsetRanged(): WeekdayZero = (this.toMondayOneOffsetRanged() - c(1L)).rinto()

    public open fun toMondayOneOffsetRanged(): WeekdayOne = WeekdayOne.newUnchecked(this.toByte())

    public open fun toSundayZeroOffsetRanged(): WeekdayZero = (this.toMondayZeroOffsetRanged() + c(1L)) % c(7L)

    public open fun toSundayOneOffsetRanged(): WeekdayOne = (this.toSundayZeroOffsetRanged() + c(1L)).rinto()

    public open fun toIweekday(): IWeekday = IWeekday.fromMondayOneOffset(this.toMondayOneOffset())

    public open fun sinceRanged(other: Weekday): WeekdayZero = (this.toMondayZeroOffsetRanged() - other.toMondayZeroOffsetRanged()) % c(7L)

    public open fun untilRanged(other: Weekday): WeekdayZero = other.sinceRanged(this)

    public override fun add(rhs: Byte): Weekday = this.wrappingAdd(rhs)

    public override fun add(rhs: Short): Weekday = this.wrappingAdd(rhs)

    public override fun add(rhs: Int): Weekday = this.wrappingAdd(rhs)

    public override fun add(rhs: Long): Weekday = this.wrappingAdd(rhs)

    public override fun addAssign(rhs: Byte) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    public override fun addAssign(rhs: Short) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    public override fun addAssign(rhs: Int) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    public override fun addAssign(rhs: Long) {
        var selfMut = this
        selfMut = selfMut + rhs
    }

    // Subtraction isn't commutative, so we only define it when the right hand
    // side is an integer. Otherwise we'd need a concept of what it means to
    // "negate" a weekday, which doesn't really make sense?
    public override fun sub(rhs: Byte): Weekday = this.wrappingSub(rhs)

    public override fun sub(rhs: Short): Weekday = this.wrappingSub(rhs)

    public override fun sub(rhs: Int): Weekday = this.wrappingSub(rhs)

    public override fun sub(rhs: Long): Weekday = this.wrappingSub(rhs)

    public override fun subAssign(rhs: Byte) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    public override fun subAssign(rhs: Short) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    public override fun subAssign(rhs: Int) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    public override fun subAssign(rhs: Long) {
        var selfMut = this
        selfMut = selfMut - rhs
    }

    public override operator fun plus(rhs: Byte): Weekday = this.add(rhs)

    public override operator fun plus(rhs: Short): Weekday = this.add(rhs)

    public override operator fun plus(rhs: Int): Weekday = this.add(rhs)

    public override operator fun plus(rhs: Long): Weekday = this.add(rhs)

    public override operator fun minus(rhs: Byte): Weekday = this.sub(rhs)

    public override operator fun minus(rhs: Short): Weekday = this.sub(rhs)

    public override operator fun minus(rhs: Int): Weekday = this.sub(rhs)

    public override operator fun minus(rhs: Long): Weekday = this.sub(rhs)

    public companion object {
        public fun typeLayout(): TypeLayout<Weekday> =
            TransparentTypeLayout<Weekday, UByte>(PrimitiveLayouts.U8, { discriminant ->
                when (discriminant) {
                    Weekday.Monday.value -> Weekday.Monday
                    Weekday.Tuesday.value -> Weekday.Tuesday
                    Weekday.Wednesday.value -> Weekday.Wednesday
                    Weekday.Thursday.value -> Weekday.Thursday
                    Weekday.Friday.value -> Weekday.Friday
                    Weekday.Saturday.value -> Weekday.Saturday
                    Weekday.Sunday.value -> Weekday.Sunday
                    else -> throw IllegalArgumentException("Invalid Weekday discriminant: " + discriminant)
                }
            }, { it.value })

        /**
         * Convert an offset to a structured `Weekday`.
         *
         * The offset should be from a scheme where the first day of the week
         * is Monday and starts numbering at `0`.
         *
         * # Errors
         *
         * This returns an error when the given offset is not in the range
         * `0 ..= 6`.
         *
         * # Example
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.civil.Weekday
         *
         * val weekday = when (val tryResult = Weekday.fromMondayZeroOffset(3)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(weekday == Weekday.Thursday)
         * check(Weekday.fromMondayZeroOffset(7).isErr())
         * check(Weekday.fromMondayZeroOffset(-1).isErr())
         * return Result.Ok(Unit)
         * ```
         */
        public fun fromMondayZeroOffset(offset: Byte): Result<Weekday, Error> {
            val offset1 = when (val tryResult = WeekdayZero.tryNew("weekday", offset)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Weekday, Error>(tryResult.errValue()) }
            return Result.Ok<Weekday, Error>(Weekday.fromMondayZeroOffsetRanged(offset1))
        }

        /**
         * Convert an offset to a structured `Weekday`.
         *
         * The offset should be from a scheme where the first day of the week
         * is Monday and starts numbering at `1`.
         *
         * # Errors
         *
         * This returns an error when the given offset is not in the range
         * `1 ..= 7`.
         *
         * # Example
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.civil.Weekday
         *
         * val weekday = when (val tryResult = Weekday.fromMondayOneOffset(4)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(weekday == Weekday.Thursday)
         * check(Weekday.fromMondayOneOffset(8).isErr())
         * check(Weekday.fromMondayOneOffset(0).isErr())
         * return Result.Ok(Unit)
         * ```
         */
        public fun fromMondayOneOffset(offset: Byte): Result<Weekday, Error> {
            val offset1 = when (val tryResult = WeekdayOne.tryNew("weekday", offset)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Weekday, Error>(tryResult.errValue()) }
            return Result.Ok<Weekday, Error>(Weekday.fromMondayOneOffsetRanged(offset1))
        }

        /**
         * Convert an offset to a structured `Weekday`.
         *
         * The offset should be from a scheme where the first day of the week
         * is Sunday and starts numbering at `0`.
         *
         * # Errors
         *
         * This returns an error when the given offset is not in the range
         * `0 ..= 6`.
         *
         * # Example
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.civil.Weekday
         *
         * val weekday = when (val tryResult = Weekday.fromSundayZeroOffset(4)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(weekday == Weekday.Thursday)
         * check(Weekday.fromSundayZeroOffset(7).isErr())
         * check(Weekday.fromSundayZeroOffset(-1).isErr())
         * return Result.Ok(Unit)
         * ```
         */
        public fun fromSundayZeroOffset(offset: Byte): Result<Weekday, Error> {
            val offset1 = when (val tryResult = WeekdayZero.tryNew("weekday", offset)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Weekday, Error>(tryResult.errValue()) }
            return Result.Ok<Weekday, Error>(Weekday.fromSundayZeroOffsetRanged(offset1))
        }

        /**
         * Convert an offset to a structured `Weekday`.
         *
         * The offset should be from a scheme where the first day of the week
         * is Sunday and starts numbering at `1`.
         *
         * # Errors
         *
         * This returns an error when the given offset is not in the range
         * `1 ..= 7`.
         *
         * # Example
         *
         * ```kotlin
         * import io.github.kotlinmania.rustlang.core.result.Result
         * import jiff.civil.Weekday
         *
         * val weekday = when (val tryResult = Weekday.fromSundayOneOffset(5)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
         * check(weekday == Weekday.Thursday)
         * check(Weekday.fromSundayOneOffset(8).isErr())
         * check(Weekday.fromSundayOneOffset(0).isErr())
         * return Result.Ok(Unit)
         * ```
         */
        public fun fromSundayOneOffset(offset: Byte): Result<Weekday, Error> {
            val offset1 = when (val tryResult = WeekdayOne.tryNew("weekday", offset)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Weekday, Error>(tryResult.errValue()) }
            return Result.Ok<Weekday, Error>(Weekday.fromSundayOneOffsetRanged(offset1))
        }

        public fun fromMondayZeroOffsetRanged(offset: RInto<WeekdayZero>): Weekday =
            when (offset.rinto().get()) {
                0 -> Weekday.Monday
                1 -> Weekday.Tuesday
                2 -> Weekday.Wednesday
                3 -> Weekday.Thursday
                4 -> Weekday.Friday
                5 -> Weekday.Saturday
                6 -> Weekday.Sunday
                else -> error("unreachable")
            }

        public fun fromMondayOneOffsetRanged(offset: RInto<WeekdayOne>): Weekday {
            val offsetZero = offset.rinto() - c(1L)
            return Weekday.fromMondayZeroOffsetRanged(offsetZero)
        }

        public fun fromSundayZeroOffsetRanged(offset: RInto<WeekdayZero>): Weekday {
            val offsetSunday = (offset.rinto() - c(1L)) % c(7L)
            return Weekday.fromMondayZeroOffsetRanged(offsetSunday)
        }

        public fun fromSundayOneOffsetRanged(offset: RInto<WeekdayOne>): Weekday {
            val offsetZero = offset.rinto() - c(1L)
            return Weekday.fromSundayZeroOffsetRanged(offsetZero)
        }

        public fun fromIweekday(iweekday: IWeekday): Weekday =
            when (iweekday.toMondayOneOffset()) {
                1.toByte() -> Weekday.Monday
                2.toByte() -> Weekday.Tuesday
                3.toByte() -> Weekday.Wednesday
                4.toByte() -> Weekday.Thursday
                5.toByte() -> Weekday.Friday
                6.toByte() -> Weekday.Saturday
                7.toByte() -> Weekday.Sunday
                else -> error("unreachable")
            }
    }
}

// Since addition is commutative, we don't might if users write `n + weekday`
// or `weekday + n`.
public fun Byte.add(rhs: Weekday): Weekday = rhs.wrappingAdd(this)

public fun Short.add(rhs: Weekday): Weekday = rhs.wrappingAdd(this)

public fun Int.add(rhs: Weekday): Weekday = rhs.wrappingAdd(this)

public fun Long.add(rhs: Weekday): Weekday = rhs.wrappingAdd(this)

/**
 * An unending iterator of the days of the week.
 *
 * This iterator is created by calling [Weekday.cycleForward].
 */
public open class WeekdaysForward internal constructor(
    itCtorArg: Cycle<IntoIter<Weekday>>,
) : Iterable<Weekday> {
    public var it: Cycle<IntoIter<Weekday>> = itCtorArg
        internal set

    override fun iterator(): Iterator<Weekday> = object : AbstractIterator<Weekday>() {
        override fun computeNext() {
            when (val v = this@WeekdaysForward.next()) {
                null -> done()
                else -> setNext(v)
            }
        }
    }

    public open fun clone(): WeekdaysForward = WeekdaysForward(it)

    public open fun next(): Weekday? = this.it.next()

    public companion object {
        public operator fun invoke(
            it: Cycle<IntoIter<Weekday>>,
        ): WeekdaysForward = WeekdaysForward(
            itCtorArg = it,
        )
    }
}

/**
 * An unending iterator of the days of the week in reverse.
 *
 * This iterator is created by calling [Weekday.cycleReverse].
 */
public open class WeekdaysReverse internal constructor(
    itCtorArg: Cycle<IntoIter<Weekday>>,
) : Iterable<Weekday> {
    public var it: Cycle<IntoIter<Weekday>> = itCtorArg
        internal set

    override fun iterator(): Iterator<Weekday> = object : AbstractIterator<Weekday>() {
        override fun computeNext() {
            when (val v = this@WeekdaysReverse.next()) {
                null -> done()
                else -> setNext(v)
            }
        }
    }

    public open fun clone(): WeekdaysReverse = WeekdaysReverse(it)

    public open fun next(): Weekday? = this.it.next()

    public companion object {
        public operator fun invoke(
            it: Cycle<IntoIter<Weekday>>,
        ): WeekdaysReverse = WeekdaysReverse(
            itCtorArg = it,
        )
    }
}
