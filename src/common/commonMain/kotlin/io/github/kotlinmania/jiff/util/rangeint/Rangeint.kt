// port-lint: source util/rangeint.rs
package io.github.kotlinmania.jiff.util.rangeint

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.shared.util.error.err
import io.github.kotlinmania.jiff.util.libm.signum
import io.github.kotlinmania.jiff.util.t.Constant
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.cmp.Ordering
import io.github.kotlinmania.rustlang.core.cmp.Ordering.Equal
import io.github.kotlinmania.rustlang.core.cmp.Ordering.Greater
import io.github.kotlinmania.rustlang.core.cmp.Ordering.Less
import io.github.kotlinmania.rustlang.core.cmp.cmp
import io.github.kotlinmania.rustlang.core.cmp.max
import io.github.kotlinmania.rustlang.core.cmp.min
import io.github.kotlinmania.rustlang.core.convert.num.from
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.fmt.fmt
import io.github.kotlinmania.rustlang.core.mem.kmCompareValues
import io.github.kotlinmania.rustlang.core.mem.kmPartialCompareValues
import io.github.kotlinmania.rustlang.core.num.checkedAbs
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.num.checkedDiv
import io.github.kotlinmania.rustlang.core.num.checkedDivEuclid
import io.github.kotlinmania.rustlang.core.num.checkedMul
import io.github.kotlinmania.rustlang.core.num.checkedNeg
import io.github.kotlinmania.rustlang.core.num.checkedRem
import io.github.kotlinmania.rustlang.core.num.checkedRemEuclid
import io.github.kotlinmania.rustlang.core.num.checkedSub
import io.github.kotlinmania.rustlang.core.num.saturatingAdd
import io.github.kotlinmania.rustlang.core.num.saturatingMul
import io.github.kotlinmania.rustlang.core.num.saturatingSub
import io.github.kotlinmania.rustlang.core.num.wrappingAdd
import io.github.kotlinmania.rustlang.core.num.wrappingMul
import io.github.kotlinmania.rustlang.core.num.wrappingSub
import io.github.kotlinmania.rustlang.core.ops.arith.Add
import io.github.kotlinmania.rustlang.core.ops.arith.AddAssign
import io.github.kotlinmania.rustlang.core.ops.arith.Div
import io.github.kotlinmania.rustlang.core.ops.arith.DivAssign
import io.github.kotlinmania.rustlang.core.ops.arith.Mul
import io.github.kotlinmania.rustlang.core.ops.arith.MulAssign
import io.github.kotlinmania.rustlang.core.ops.arith.Neg
import io.github.kotlinmania.rustlang.core.ops.arith.Rem
import io.github.kotlinmania.rustlang.core.ops.arith.RemAssign
import io.github.kotlinmania.rustlang.core.ops.arith.Sub
import io.github.kotlinmania.rustlang.core.ops.arith.SubAssign
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.getUnchecked

public open class Ri8(
    /**
     * The actual value of the integer.
     *
     * Callers should not access this directly. There are some very
     * rare cases where algorithms are too difficult to express on
     * ranged integers, and it's useful to be able to reach inside and
     * access the raw value directly. (For example, the conversions
     * between Unix epoch day and Gregorian date.)
     */
    public var value: Byte,
    /**
     * The minimum possible value computed so far.
     *
     * This value is only present when `debugAssertions` are enabled.
     * In that case, it is used to ensure the minimum possible value
     * when the integer is actually observed (or converted) is still
     * within the legal range.
     *
     * Callers should not access this directly. There are some very
     * rare cases where algorithms are too difficult to express on
     * ranged integers, and it's useful to be able to reach inside and
     * access the raw value directly. (For example, the conversions
     * between Unix epoch day and Gregorian date.)
     */
    internal var min: Byte,
    /**
     * The maximum possible value computed so far.
     *
     * This value is only present when `debugAssertions` are enabled.
     * In that case, it is used to ensure the maximum possible value
     * when the integer is actually observed (or converted) is still
     * within the legal range.
     *
     * Callers should not access this directly. There are some very
     * rare cases where algorithms are too difficult to express on
     * ranged integers, and it's useful to be able to reach inside and
     * access the raw value directly. (For example, the conversions
     * between Unix epoch day and Gregorian date.)
     */
    internal var max: Byte,
) : RFrom<Constant, Ri8>, Neg<Ri8>, Add<Constant, Ri8>, AddAssign<Constant>, Sub<Constant, Ri8>, SubAssign<Constant>, Mul<Constant, Ri8>, MulAssign<Constant>, Div<Constant, Ri8>, DivAssign<Constant>, Rem<Constant, Ri8>, RemAssign<Constant> {
    public open fun clone(): Ri8 = Ri8(value, min, max)

    public open fun get(): Byte =
        run {
            check(Ri8.contains(this.value, min, max)) { "ri8 val ${this.value} is not in range $min..=$max" }
            check(Ri8.contains(this.min, min, max)) { "ri8 min ${this.min} is not in range $min..=$max" }
            check(Ri8.contains(this.max, min, max)) { "ri8 max ${this.max} is not in range $min..=$max" }
            this.value
        }

    /**
     * Returns the underlying value without checking whether it's
     * in bounds or not.
     *
     * This should generally be avoided as it circumvents the
     * protections of this type. It is sometimes useful in cases
     * where the bounds are known not to matter. For example, in
     * producing an error message for checked arithmetic. It's also
     * good to use this in `Debug` impls for higher level types,
     * otherwise printing the debug representation of a type will fail
     * if a ranged integer is out of bounds. (And this is annoying.)
     */
    public open fun getUnchecked(): Byte = this.value

    /**
     * Turns this integer into an error.
     *
     * This is useful because it will use the integer's value even if
     * it falls outside of the bounds of this type.
     *
     * Callers can also use this routine to set custom context
     * dependent bounds. For example, when the day of the month is out
     * of bounds. The maximum value can vary based on the month (and
     * year).
     */
    public open fun toErrorWithBounds(what: String, min: Any, max: Any): Error = Error.range(what, this.getUnchecked(), min.into(), max.into())

    public open fun abs(): Ri8 =
        run {
            val value = (this.value.checkedAbs() ?: error("absolute value of ri8 value overflowed"))
            val min1 = (this.min.checkedAbs() ?: error("absolute value of ri8 minimum overflowed"))
            val max1 = (this.max.checkedAbs() ?: error("absolute value of ri8 maximum overflowed"))
            Ri8(value = value, min = min1, max = max1)
        }

    public open fun signum(): Ri8 =
        run {
            val value = this.value.signum()
            val min1 = this.min.signum()
            val max1 = this.max.signum()
            Ri8(value = value, min = min1, max = max1)
        }

    public open fun min(other: RInto<Ri8>): Ri8 {
        val other1 = other.rinto()
        return run {
            val value = this.value.min(other1.value.toByte())
            val min1 = this.value.min(other1.min.toByte())
            val max1 = this.max.min(other1.max.toByte())
            Ri8(value = value, min = min1, max = max1)
        }
    }

    public open fun max(other: RInto<Ri8>): Ri8 {
        val other1 = other.rinto()
        return run {
            val value = this.value.max(other1.value.toByte())
            val min1 = this.value.max(other1.min.toByte())
            val max1 = this.max.max(other1.max.toByte())
            Ri8(value = value, min = min1, max = max1)
        }
    }

    public open fun clamp(min: RInto<Ri8>, max: RInto<Ri8>): Ri8 = this.min(max).max(min)

    public open fun divCeil(rhs: RInto<Ri8>): Ri8 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedDiv(rhs1.value.toByte()) ?: error("dividing(ceil) ri8 values overflowed"))
            val min1 = (this.min.checkedDiv(rhs1.min.toByte()) ?: error("dividing(ceil) ri8 minimums overflowed"))
            val max1 = (this.max.checkedDiv(rhs1.max.toByte()) ?: error("dividing(ceil) ri8 maximums overflowed"))
            Ri8(value = value, min = min1, max = max1)
        }
    }

    public open fun divFloor(rhs: RInto<Ri8>): Ri8 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedDivEuclid(rhs1.value.toByte()) ?: error("dividing(ceil) ri8 values overflowed"))
            val min1 = (this.min.checkedDivEuclid(rhs1.min.toByte()) ?: error("dividing(ceil) ri8 minimums overflowed"))
            val max1 = (this.max.checkedDivEuclid(rhs1.max.toByte()) ?: error("dividing(ceil) ri8 maximums overflowed"))
            Ri8(value = value, min = min1, max = max1)
        }
    }

    public open fun remCeil(rhs: RInto<Ri8>): Ri8 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedRem(rhs1.value.toByte()) ?: error("modulo(ceil) ri8 values overflowed"))
            val min1 = (this.min.checkedRem(rhs1.min.toByte()) ?: error("modulo(ceil) ri8 minimums overflowed"))
            val max1 = (this.max.checkedRem(rhs1.max.toByte()) ?: error("modulo(ceil) ri8 maximums overflowed"))
            Ri8(value = value, min = min1, max = max1)
        }
    }

    public open fun remFloor(rhs: RInto<Ri8>): Ri8 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedRemEuclid(rhs1.value.toByte()) ?: error("modulo(ceil) ri8 values overflowed"))
            val min1 = (this.min.checkedRemEuclid(rhs1.min.toByte()) ?: error("modulo(ceil) ri8 minimums overflowed"))
            val max1 = (this.max.checkedRemEuclid(rhs1.max.toByte()) ?: error("modulo(ceil) ri8 maximums overflowed"))
            Ri8(value = value, min = min1, max = max1)
        }
    }

    public open fun tryCheckedAdd(what: String, rhs: RInto<Ri8>): Result<Ri8, Error> {
        val rhs1 = rhs.rinto()
        return (this.checkedAdd(rhs1)?.let { Result.Ok<Ri8, Error>(it) } ?: Result.Err<Ri8, Error>(Ri8.error(what, rhs1.getUnchecked(), min, max)))
    }

    public open fun tryCheckedSub(what: String, rhs: RInto<Ri8>): Result<Ri8, Error> {
        val rhs1 = rhs.rinto()
        return (this.checkedSub(rhs1)?.let { Result.Ok<Ri8, Error>(it) } ?: Result.Err<Ri8, Error>(Ri8.error(what, rhs1.getUnchecked(), min, max)))
    }

    public open fun tryCheckedMul(what: String, rhs: RInto<Ri8>): Result<Ri8, Error> {
        val rhs1 = rhs.rinto()
        return (this.checkedMul(rhs1)?.let { Result.Ok<Ri8, Error>(it) } ?: Result.Err<Ri8, Error>(Ri8.error(what, rhs1.getUnchecked(), min, max)))
    }

    public open fun checkedAdd(rhs: RInto<Ri8>): Ri8? {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedAdd(rhs1.value.toByte()) ?: return null)
            if (!Ri8.contains(value, min, max)) {
                return null
            }
            val min1 = this.min.saturatingAdd(rhs1.min.toByte()).clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)
            val max1 = this.max.saturatingAdd(rhs1.max.toByte()).clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)
            Ri8(value = value, min = min1, max = max1)
        }
    }

    public open fun checkedSub(rhs: RInto<Ri8>): Ri8? {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedSub(rhs1.value.toByte()) ?: return null)
            if (!Ri8.contains(value, min, max)) {
                return null
            }
            val min1 = this.min.saturatingSub(rhs1.min.toByte()).clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)
            val max1 = this.max.saturatingSub(rhs1.max.toByte()).clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)
            Ri8(value = value, min = min1, max = max1)
        }
    }

    public open fun checkedMul(rhs: RInto<Ri8>): Ri8? {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedMul(rhs1.value.toByte()) ?: return null)
            if (!Ri8.contains(value, min, max)) {
                return null
            }
            val min1 = this.min.saturatingMul(rhs1.min.toByte()).clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)
            val max1 = this.max.saturatingMul(rhs1.max.toByte()).clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)
            Ri8(value = value, min = min1, max = max1)
        }
    }

    public open fun wrappingAdd(rhs: RInto<Ri8>): Ri8 {
        val rhs1 = rhs.rinto()
        return if (Ri8.IS_PRIMITIVE) {
            val value = this.value.wrappingAdd(rhs1.value.toByte())
            val min1 = this.min.wrappingAdd(rhs1.min.toByte())
            val max1 = this.max.wrappingAdd(rhs1.max.toByte())
            Ri8(value = value, min = min1, max = max1)
        } else {
            error("wrapping arithmetic for non-primitive ranged integers is not implemented yet")
        }
    }

    public open fun wrappingSub(rhs: RInto<Ri8>): Ri8 {
        val rhs1 = rhs.rinto()
        return if (Ri8.IS_PRIMITIVE) {
            val value = this.value.wrappingSub(rhs1.value.toByte())
            val min1 = this.min.wrappingSub(rhs1.min.toByte())
            val max1 = this.max.wrappingSub(rhs1.max.toByte())
            Ri8(value = value, min = min1, max = max1)
        } else {
            error("wrapping arithmetic for non-primitive ranged integers is not implemented yet")
        }
    }

    public open fun wrappingMul(rhs: RInto<Ri8>): Ri8 {
        val rhs1 = rhs.rinto()
        return if (Ri8.IS_PRIMITIVE) {
            val value = this.value.wrappingMul(rhs1.value.toByte())
            val min1 = this.min.wrappingMul(rhs1.min.toByte())
            val max1 = this.max.wrappingMul(rhs1.max.toByte())
            Ri8(value = value, min = min1, max = max1)
        } else {
            error("wrapping arithmetic for non-primitive ranged integers is not implemented yet")
        }
    }

    public open fun saturatingAdd(rhs: RInto<Ri8>): Ri8 {
        val rhs1 = rhs.rinto()
        return run {
            val value = this.value.saturatingAdd(rhs1.value.toByte()).clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)
            val min1 = this.min.saturatingAdd(rhs1.value.toByte()).clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)
            val max1 = this.max.saturatingAdd(rhs1.value.toByte()).clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)
            Ri8(value = value, min = min1, max = max1)
        }
    }

    public open fun saturatingSub(rhs: RInto<Ri8>): Ri8 {
        val rhs1 = rhs.rinto()
        return run {
            val value = this.value.saturatingSub(rhs1.value.toByte()).clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)
            val min1 = this.min.saturatingSub(rhs1.value.toByte()).clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)
            val max1 = this.max.saturatingSub(rhs1.value.toByte()).clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)
            Ri8(value = value, min = min1, max = max1)
        }
    }

    public open fun saturatingMul(rhs: RInto<Ri8>): Ri8 {
        val rhs1 = rhs.rinto()
        return run {
            val value = this.value.saturatingMul(rhs1.value.toByte()).clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)
            val min1 = this.min.saturatingMul(rhs1.value.toByte()).clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)
            val max1 = this.max.saturatingMul(rhs1.value.toByte()).clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)
            Ri8(value = value, min = min1, max = max1)
        }
    }

    public open fun debug(): RangedDebug = RangedDebug(rint = this.rinto())

    public override fun rfrom(value: Constant): Ri8 = Companion.rfrom(value)

    public open fun eq(other: Short): Boolean = rfromRi16Min2Max2(this).eq(other)

    public open fun partialCmp(other: Short): Ordering? = rfromRi16Min2Max2(this).partialCmp(other)

    public open fun eq(other: Int): Boolean = rfromRi32Min2Max2(this).eq(other)

    public open fun partialCmp(other: Int): Ordering? = rfromRi32Min2Max2(this).partialCmp(other)

    public open fun eq(other: Long): Boolean = rfromRi64Min2Max2(this).eq(other)

    public open fun partialCmp(other: Long): Ordering? = rfromRi64Min2Max2(this).partialCmp(other)

    public open fun eq(other: I128): Boolean = rfromRi128Min2Max2(this).eq(other)

    public open fun partialCmp(other: I128): Ordering? = rfromRi128Min2Max2(this).partialCmp(other)

    public override fun neg(): Ri8 =
        run {
            val value = (this.value.checkedNeg() ?: error("negating ri8 values overflowed"))
            val min1 = (this.min.checkedNeg() ?: error("negating ri8 minimums overflowed"))
            val max1 = (this.max.checkedNeg() ?: error("negating ri8 maximums overflowed"))
            Ri8(value = value, min = min1, max = max1)
        }

    public override fun add(rhs: Constant): Ri8 = this.add(Ri8.rfrom(rhs))

    public override fun addAssign(rhs: Constant) {
        this.addAssign(Ri8.rfrom(rhs))
    }

    public override fun sub(rhs: Constant): Ri8 = this.sub(Ri8.rfrom(rhs))

    public override fun subAssign(rhs: Constant) {
        this.subAssign(Ri8.rfrom(rhs))
    }

    public override fun mul(rhs: Constant): Ri8 = this.mul(Ri8.rfrom(rhs))

    public override fun mulAssign(rhs: Constant) {
        this.mulAssign(Ri8.rfrom(rhs))
    }

    public override operator fun div(rhs: Constant): Ri8 = this.div(Ri8.rfrom(rhs))

    public override fun divAssign(rhs: Constant) {
        this.divAssign(Ri8.rfrom(rhs))
    }

    public override operator fun rem(rhs: Constant): Ri8 = this.rem(Ri8.rfrom(rhs))

    public override fun remAssign(rhs: Constant) {
        this.remAssign(Ri8.rfrom(rhs))
    }

    public open fun eq(other: Constant): Boolean = (this.value == Byte.from(other, min, max))

    public open fun eq(other: Byte): Boolean = (this.value == other)

    public open fun cmp(other: Ri8): Ordering = kmCompareValues(this.value, other.value).let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

    public open fun partialCmp(other: Constant): Ordering? = kmPartialCompareValues(this.value, Byte.from(other, min, max))?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

    public open fun partialCmp(other: Byte): Ordering? = kmPartialCompareValues(this.value, other)?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> =
        when (val matchVal = this.checkedAdd(Ri8.N(0))) {
            null -> run { f.append("${this}"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            else -> {
                val value = matchVal
                run { f.append((value.get()).toString()); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            }
        }

    public open fun fmtDebug(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = this.debug().fmt(f)

    public open fun withoutBounds(): Ri64 = rfromRi64Min2Max2(this)

    public open operator fun compareTo(other: Ri8): Int = when (this.cmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; Ordering.Equal -> 0 }

    public open operator fun compareTo(other: Short): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: Int): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: Long): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: I128): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public override operator fun plus(rhs: Constant): Ri8 = this.add(rhs)

    public override operator fun minus(rhs: Constant): Ri8 = this.sub(rhs)

    public open operator fun compareTo(other: Constant): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: Byte): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public companion object {
        /**
         * These are the absolute min/max values for the integer type
         * being used.
         */
        public val PRIMITIVE_MIN: I128 = I128.fromByte(Byte.MIN_VALUE)

        public val PRIMITIVE_MAX: I128 = I128.fromByte(Byte.MAX_VALUE)

        /**
         * When true, this range integer has bounds precisely equivalent
         * to its underlying primitive representation.
         */
        public val IS_PRIMITIVE: Boolean = Ri8.MIN_REPR == Byte.MIN_VALUE && Ri8.MAX_REPR == Byte.MAX_VALUE

        /**
         * The min/max values as given by our type parameters.
         */
        public val MIN: I128 = MIN

        public val MAX: I128 = MAX

        /**
         * The number of distinct elements in this type's range.
         */
        public val LEN: I128 = run {
            check(Ri8.PRIMITIVE_MIN < Ri8.PRIMITIVE_MAX)
            MAX - MIN + I128(0x0L, 0x1uL)
        }

        /**
         * The min/max values of this type, represented in their
         * primitive form for easy comparisons with incoming values.
         */
        public val MIN_REPR: Byte = run {
            check(Ri8.PRIMITIVE_MIN <= MIN && MIN <= Ri8.PRIMITIVE_MAX)
            MIN.toByte()
        }

        public val MAX_REPR: Byte = run {
            check(Ri8.PRIMITIVE_MIN <= MAX && MAX <= Ri8.PRIMITIVE_MAX)
            MAX.toByte()
        }

        /**
         * The min/max values of this type as a ranged type.
         */
        public val MIN_SELF: Ri8 = Ri8.newUnchecked(Ri8.MIN_REPR, min, max)

        public val MAX_SELF: Ri8 = Ri8.newUnchecked(Ri8.MAX_REPR, min, max)

        /**
         * The min/max values of this type as a constant.
         */
        public val MIN_CONST: Constant = Constant(Ri8.MIN_REPR.toLong())

        public val MAX_CONST: Constant = Constant(Ri8.MAX_REPR.toLong())

        public fun error(what: String, given: Byte, min: I128 = I128(), max: I128 = I128()): Error = Error.range(what, given, Ri8.MIN_REPR, Ri8.MAX_REPR)

        public fun new(value: Any, min: I128 = I128(), max: I128 = I128()): Ri8? {
            val value1 = (value.tryInto().ok() ?: return null)
            if (!Ri8.contains(value1, min, max)) {
                return null
            }
            return Ri8(value = value1, min = Ri8.MIN_REPR, max = Ri8.MAX_REPR)
        }

        /**
         * Like `new`, but monomorphic and works in a `const` context.
         */
        public fun newConst(value: Byte, min: I128 = I128(), max: I128 = I128()): Ri8? {
            if (!Ri8.contains(value, min, max)) {
                return null
            }
            return Ri8(value = value, min = Ri8.MIN_REPR, max = Ri8.MAX_REPR)
        }

        public fun tryNew(what: String, value: Any, min: I128 = I128(), max: I128 = I128()): Result<Ri8, Error> {
            val value1 = value.into()
            val value2 = when (val tryResult = Byte.tryFrom(value1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return err(Error.range(what, value1, Ri8.MIN_REPR, Ri8.MAX_REPR)) }
            return (Ri8.new(value2, min, max)?.let { Result.Ok<Ri8, Error>(it) } ?: Result.Err<Ri8, Error>(Ri8.error(what, value2, min, max)))
        }

        public fun tryNew128(what: String, value: Any, min: I128 = I128(), max: I128 = I128()): Result<Ri8, Error> {
            val value1 = value.into()
            val value2 = when (val tryResult = Byte.tryFrom(value1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return err(Error.range(what, value1, Ri8.MIN_REPR, Ri8.MAX_REPR)) }
            return (Ri8.new(value2, min, max)?.let { Result.Ok<Ri8, Error>(it) } ?: Result.Err<Ri8, Error>(Ri8.error(what, value2, min, max)))
        }

        public fun constrain(value: Any, min: I128 = I128(), max: I128 = I128()): Ri8 {
            val value1 = value.into().clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)
            return Ri8.newUnchecked(value1, min, max)
        }

        public fun newUnchecked(value: Byte, min: I128 = I128(), max: I128 = I128()): Ri8 =
            run {
                check(Ri8.contains(value, min, max)) { "val is not in range" }
                Ri8(value = value, min = Ri8.MIN_REPR, max = Ri8.MAX_REPR)
            }

        public fun n(min: I128 = I128(), max: I128 = I128(), value: Byte): Ri8 = Ri8(value = value, min = value, max = value)

        public fun n128(min: I128 = I128(), max: I128 = I128(), value: I128): Ri8 =
            run {
                if (!(min <= value && value <= max)) {
                    error("constant out of range")
                }
                val value1 = value.toByte()
                Ri8(value = value1, min = value1, max = value1)
            }

        public fun v(min: I128 = I128(), max: I128 = I128(), value: Byte, start: Byte, end: Byte): Ri8 = Ri8(value = value, min = start, max = end)

        public fun contains(value: Byte, min: I128 = I128(), max: I128 = I128()): Boolean = Ri8.MIN_REPR <= value && value <= Ri8.MAX_REPR

        public fun vary(numbers: List<Ri8>, with: (List<Ri8>) -> Ri8, min: I128 = I128(), max: I128 = I128(), n: Int = numbers.size, min2: I128 = I128(), max2: I128 = I128()): Ri8 {
            val sliceVal = Ri8.varyMany(numbers, { numbers1 -> listOf(with(numbers1)) }, min, max, n)
            val result = sliceVal[0]
            return result
        }

        public fun varyMany(numbers: List<Ri8>, with: (List<Ri8>) -> List<Ri8>, min: I128 = I128(), max: I128 = I128(), n: Int = numbers.size, m: Int = 0, min2: I128 = I128(), max2: I128 = I128()): List<Ri8> =
            run {
                val vals = with(numbers)
                val mins = with(numbers.map({ n1 -> Ri8(value = n1.min, min = n1.min, max = n1.max) }))
                val maxs = with(numbers.map({ n1 -> Ri8(value = n1.max, min = n1.min, max = n1.max) }))
                val result = MutableList(m) { Ri8.MIN_SELF }
                val it = ((vals.zip(mins)).zip(maxs)).mapIndexed { index, item -> Pair(index, item) }
                for ((i, value, min1, max1) in it) {
                    result[i] = Ri8(value = value.value, min = min1.value, max = max1.value)
                }
                result
            }

        public fun rfrom(c: Constant, min: I128 = I128(), max: I128 = I128()): Ri8 =
            run {
                val value = when (val tryResult = Byte.tryFrom(c.value())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error((c).toString() + " does not fit in " + "ri8") }
                Ri8(value = value, min = value, max = value)
            }
    }
}

public fun rfromRi8Min2Max2(r: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = Ri8(value = r.value, min = r.min, max = r.max)

public fun rfromByte(r: Ri8, min: I128 = I128(), max: I128 = I128()): Byte = r.get()

public fun Byte.Companion.from(r: Ri8, min: I128 = I128(), max: I128 = I128()): Byte = r.get()

public fun tryRfromRi8Min2Max2(what: String, r: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri8, Error> {
    return run {
        if (!Ri8.contains(r.value)) {
            return err(Ri8.error(what, r.value))
        }
        Result.Ok<Ri8, Error>(Ri8(value = r.value, min = r.min.clamp(Ri8.MIN_REPR, Ri8.MAX_REPR), max = r.max.clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)))
    }
}

public fun rfromRi8Min2Max2(r: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 =
    run {
        val value = when (val tryResult = Byte.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri16" + " value " + (r.value) + " does not fit in " + "ri8") }
        val min = when (val tryResult1 = Byte.tryFrom(r.min)) { is Result.Ok<*, *> -> tryResult1.okValue(); is Result.Err<*, *> -> error("ri16" + " min value " + (r.min) + " does not fit in " + "ri8") }
        val max = when (val tryResult2 = Byte.tryFrom(r.max)) { is Result.Ok<*, *> -> tryResult2.okValue(); is Result.Err<*, *> -> error("ri16" + " max value " + (r.max) + " does not fit in " + "ri8") }
        Ri8(value = value, min = min, max = max)
    }

public fun rfromShort(r: Ri8, min: I128 = I128(), max: I128 = I128()): Short = r.get().toShort()

public fun Short.Companion.from(r: Ri8, min: I128 = I128(), max: I128 = I128()): Short = Short.rfrom(r, min, max)

public fun tryRfromRi8Min2Max2(what: String, r: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri8, Error> {
    return run {
        val value =
            when (val tryResult = Byte.tryFrom(r.value).mapErr({
                Error.range(what, r.value, min2, max2)
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Ri8, Error>(tryResult.errValue()) }
        if (!Ri8.contains(value)) {
            return err(Ri8.error(what, value))
        }
        val min =
            Byte.tryFrom(r.min).unwrapOrElse({
                if ((I128.fromShort(r.min)) < min2) {
                    Ri8.MIN_REPR
                } else {
                    check(I128.fromShort(r.min) > max2)
                    Ri8.MAX_REPR
                }
            })
        val max =
            Byte.tryFrom(r.max).unwrapOrElse({
                if ((I128.fromShort(r.max)) < min2) {
                    Ri8.MIN_REPR
                } else {
                    check(I128.fromShort(r.max) > max2)
                    Ri8.MAX_REPR
                }
            })
        Result.Ok<Ri8, Error>(Ri8(value = value, min = min.clamp(Ri8.MIN_REPR, Ri8.MAX_REPR), max = max.clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)))
    }
}

public fun Ri8.eq(other: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = rfromRi16Min2Max2(this).eq(other, min1, max1, min2, max2)

public fun Ri8.partialCmp(other: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = rfromRi16Min2Max2(this).partialCmp(other, min1, max1, min2, max2)

public fun Ri8.add(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.add(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.addAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri8.sub(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.sub(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.subAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri8.mul(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.mul(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.mulAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri8.div(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.div(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.divAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri8.rem(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.rem(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.remAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun rfromRi8Min2Max2(r: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 =
    run {
        val value = when (val tryResult = Byte.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri32" + " value " + (r.value) + " does not fit in " + "ri8") }
        val min = when (val tryResult1 = Byte.tryFrom(r.min)) { is Result.Ok<*, *> -> tryResult1.okValue(); is Result.Err<*, *> -> error("ri32" + " min value " + (r.min) + " does not fit in " + "ri8") }
        val max = when (val tryResult2 = Byte.tryFrom(r.max)) { is Result.Ok<*, *> -> tryResult2.okValue(); is Result.Err<*, *> -> error("ri32" + " max value " + (r.max) + " does not fit in " + "ri8") }
        Ri8(value = value, min = min, max = max)
    }

public fun rfromInt(r: Ri8, min: I128 = I128(), max: I128 = I128()): Int = r.get().toInt()

public fun Int.Companion.from(r: Ri8, min: I128 = I128(), max: I128 = I128()): Int = Int.rfrom(r, min, max)

public fun tryRfromRi8Min2Max2(what: String, r: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri8, Error> {
    return run {
        val value =
            when (val tryResult = Byte.tryFrom(r.value).mapErr({
                Error.range(what, r.value, min2, max2)
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Ri8, Error>(tryResult.errValue()) }
        if (!Ri8.contains(value)) {
            return err(Ri8.error(what, value))
        }
        val min =
            Byte.tryFrom(r.min).unwrapOrElse({
                if ((I128.fromInt(r.min)) < min2) {
                    Ri8.MIN_REPR
                } else {
                    check(I128.fromInt(r.min) > max2)
                    Ri8.MAX_REPR
                }
            })
        val max =
            Byte.tryFrom(r.max).unwrapOrElse({
                if ((I128.fromInt(r.max)) < min2) {
                    Ri8.MIN_REPR
                } else {
                    check(I128.fromInt(r.max) > max2)
                    Ri8.MAX_REPR
                }
            })
        Result.Ok<Ri8, Error>(Ri8(value = value, min = min.clamp(Ri8.MIN_REPR, Ri8.MAX_REPR), max = max.clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)))
    }
}

public fun Ri8.eq(other: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = rfromRi32Min2Max2(this).eq(other, min1, max1, min2, max2)

public fun Ri8.partialCmp(other: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = rfromRi32Min2Max2(this).partialCmp(other, min1, max1, min2, max2)

public fun Ri8.add(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.add(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.addAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri8.sub(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.sub(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.subAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri8.mul(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.mul(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.mulAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri8.div(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.div(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.divAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri8.rem(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.rem(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.remAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun rfromRi8Min2Max2(r: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 =
    run {
        val value = when (val tryResult = Byte.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri64" + " value " + (r.value) + " does not fit in " + "ri8") }
        val min = when (val tryResult1 = Byte.tryFrom(r.min)) { is Result.Ok<*, *> -> tryResult1.okValue(); is Result.Err<*, *> -> error("ri64" + " min value " + (r.min) + " does not fit in " + "ri8") }
        val max = when (val tryResult2 = Byte.tryFrom(r.max)) { is Result.Ok<*, *> -> tryResult2.okValue(); is Result.Err<*, *> -> error("ri64" + " max value " + (r.max) + " does not fit in " + "ri8") }
        Ri8(value = value, min = min, max = max)
    }

public fun rfromLong(r: Ri8, min: I128 = I128(), max: I128 = I128()): Long = r.get().toLong()

public fun Long.Companion.from(r: Ri8, min: I128 = I128(), max: I128 = I128()): Long = Long.rfrom(r, min, max)

public fun tryRfromRi8Min2Max2(what: String, r: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri8, Error> {
    return run {
        val value =
            when (val tryResult = Byte.tryFrom(r.value).mapErr({
                Error.range(what, r.value, min2, max2)
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Ri8, Error>(tryResult.errValue()) }
        if (!Ri8.contains(value)) {
            return err(Ri8.error(what, value))
        }
        val min =
            Byte.tryFrom(r.min).unwrapOrElse({
                if ((I128.fromLong(r.min)) < min2) {
                    Ri8.MIN_REPR
                } else {
                    check(I128.fromLong(r.min) > max2)
                    Ri8.MAX_REPR
                }
            })
        val max =
            Byte.tryFrom(r.max).unwrapOrElse({
                if ((I128.fromLong(r.max)) < min2) {
                    Ri8.MIN_REPR
                } else {
                    check(I128.fromLong(r.max) > max2)
                    Ri8.MAX_REPR
                }
            })
        Result.Ok<Ri8, Error>(Ri8(value = value, min = min.clamp(Ri8.MIN_REPR, Ri8.MAX_REPR), max = max.clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)))
    }
}

public fun Ri8.eq(other: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = rfromRi64Min2Max2(this).eq(other, min1, max1, min2, max2)

public fun Ri8.partialCmp(other: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = rfromRi64Min2Max2(this).partialCmp(other, min1, max1, min2, max2)

public fun Ri8.add(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.add(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.addAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri8.sub(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.sub(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.subAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri8.mul(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.mul(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.mulAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri8.div(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.div(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.divAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri8.rem(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.rem(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.remAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun rfromRi8Min2Max2(r: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 =
    run {
        val value = when (val tryResult = Byte.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri128" + " value " + (r.value) + " does not fit in " + "ri8") }
        val min = when (val tryResult1 = Byte.tryFrom(r.min)) { is Result.Ok<*, *> -> tryResult1.okValue(); is Result.Err<*, *> -> error("ri128" + " min value " + (r.min) + " does not fit in " + "ri8") }
        val max = when (val tryResult2 = Byte.tryFrom(r.max)) { is Result.Ok<*, *> -> tryResult2.okValue(); is Result.Err<*, *> -> error("ri128" + " max value " + (r.max) + " does not fit in " + "ri8") }
        Ri8(value = value, min = min, max = max)
    }

public fun rfromI128(r: Ri8, min: I128 = I128(), max: I128 = I128()): I128 = I128.from(r.get(), min, max)

public fun I128.Companion.from(r: Ri8, min: I128 = I128(), max: I128 = I128()): I128 = I128.rfrom(r, min, max)

public fun tryRfromRi8Min2Max2(what: String, r: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri8, Error> {
    return run {
        val value =
            when (val tryResult = Byte.tryFrom(r.value).mapErr({
                Error.range(what, r.value, min2, max2)
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Ri8, Error>(tryResult.errValue()) }
        if (!Ri8.contains(value)) {
            return err(Ri8.error(what, value))
        }
        val min =
            Byte.tryFrom(r.min).unwrapOrElse({
                if ((r.min) < min2) {
                    Ri8.MIN_REPR
                } else {
                    check(r.min > max2)
                    Ri8.MAX_REPR
                }
            })
        val max =
            Byte.tryFrom(r.max).unwrapOrElse({
                if ((r.max) < min2) {
                    Ri8.MIN_REPR
                } else {
                    check(r.max > max2)
                    Ri8.MAX_REPR
                }
            })
        Result.Ok<Ri8, Error>(Ri8(value = value, min = min.clamp(Ri8.MIN_REPR, Ri8.MAX_REPR), max = max.clamp(Ri8.MIN_REPR, Ri8.MAX_REPR)))
    }
}

public fun Ri8.eq(other: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = rfromRi128Min2Max2(this).eq(other, min1, max1, min2, max2)

public fun Ri8.partialCmp(other: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = rfromRi128Min2Max2(this).partialCmp(other, min1, max1, min2, max2)

public fun Ri8.add(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.add(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.addAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri8.sub(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.sub(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.subAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri8.mul(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.mul(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.mulAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri8.div(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.div(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.divAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri8.rem(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 = this.rem(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri8.remAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri8.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri8.add(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 =
    run {
        val value = (this.value.checkedAdd(rhs.value) ?: error("adding ri8 values overflowed"))
        val min = (this.min.checkedAdd(rhs.min) ?: error("adding ri8 minimums overflowed"))
        val max = (this.max.checkedAdd(rhs.max) ?: error("adding ri8 maximums overflowed"))
        Ri8(value = value, min = min, max = max)
    }

public fun Ri8.addAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.add(rhs, min1, max1, min2, max2)
}

public fun Ri8.sub(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 =
    run {
        val value = (this.value.checkedSub(rhs.value) ?: error("subtracting ri8 values overflowed"))
        val min = (this.min.checkedSub(rhs.min) ?: error("subtracting ri8 minimums overflowed"))
        val max = (this.max.checkedSub(rhs.max) ?: error("subtracting ri8 maximums overflowed"))
        Ri8(value = value, min = min, max = max)
    }

public fun Ri8.subAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.sub(rhs, min1, max1, min2, max2)
}

public fun Ri8.mul(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 =
    run {
        val value = (this.value.checkedMul(rhs.value) ?: error("multiplying ri8 values overflowed"))
        val min = (this.min.checkedMul(rhs.min) ?: error("multiplying ri8 minimums overflowed"))
        val max = (this.max.checkedMul(rhs.max) ?: error("multiplying ri8 maximums overflowed"))
        Ri8(value = value, min = min, max = max)
    }

public fun Ri8.mulAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.mul(rhs, min1, max1, min2, max2)
}

public fun Ri8.div(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 =
    run {
        val value = (this.value.checkedDivEuclid(rhs.value) ?: error("dividing ri8 values overflowed"))
        val min = (this.min.checkedDivEuclid(rhs.min) ?: error("dividing ri8 minimums overflowed"))
        val max = (this.max.checkedDivEuclid(rhs.max) ?: error("dividing ri8 maximums overflowed"))
        Ri8(value = value, min = min, max = max)
    }

public fun Ri8.divAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.div(rhs, min1, max1, min2, max2)
}

public fun Ri8.rem(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri8 =
    run {
        val value = (this.value.checkedRemEuclid(rhs.value) ?: error("modulo ri8 values overflowed"))
        val min = (this.min.checkedRemEuclid(rhs.min) ?: error("modulo ri8 minimums overflowed"))
        val max = (this.max.checkedRemEuclid(rhs.max) ?: error("modulo ri8 maximums overflowed"))
        Ri8(value = value, min = min, max = max)
    }

public fun Ri8.remAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.rem(rhs, min1, max1, min2, max2)
}

public fun Constant.add(rhs: Ri8, min: I128 = I128(), max: I128 = I128()): Ri8 = rfromRi8Min2Max2(this).add(rhs)

public fun Constant.sub(rhs: Ri8, min: I128 = I128(), max: I128 = I128()): Ri8 = rfromRi8Min2Max2(this).sub(rhs)

public fun Constant.mul(rhs: Ri8, min: I128 = I128(), max: I128 = I128()): Ri8 = rfromRi8Min2Max2(this).mul(rhs)

public fun Constant.div(rhs: Ri8, min: I128 = I128(), max: I128 = I128()): Ri8 = rfromRi8Min2Max2(this).div(rhs)

public fun Constant.rem(rhs: Ri8, min: I128 = I128(), max: I128 = I128()): Ri8 = rfromRi8Min2Max2(this).rem(rhs)

public fun Ri8.eq(other: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = (this.value == other.value)

public fun Constant.eq(other: Ri8, min: I128 = I128(), max: I128 = I128()): Boolean = (Byte.from(this, min, max) == other.value)

public fun Byte.eqPartialEq(other: Ri8, min: I128 = I128(), max: I128 = I128()): Boolean = (this == other.value)

public fun Ri8.partialCmp(other: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = kmPartialCompareValues(this.value, other.value)?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

public fun Constant.partialCmp(other: Ri8, min: I128 = I128(), max: I128 = I128()): Ordering? = kmPartialCompareValues(Byte.from(this, min, max), other.value)?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

public fun Byte.partialCmpPartialOrd(other: Ri8, min: I128 = I128(), max: I128 = I128()): Ordering? = kmPartialCompareValues(this, other.value)?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

public open class Ri16(
    /**
     * The actual value of the integer.
     *
     * Callers should not access this directly. There are some very
     * rare cases where algorithms are too difficult to express on
     * ranged integers, and it's useful to be able to reach inside and
     * access the raw value directly. (For example, the conversions
     * between Unix epoch day and Gregorian date.)
     */
    public var value: Short,
    /**
     * The minimum possible value computed so far.
     *
     * This value is only present when `debugAssertions` are enabled.
     * In that case, it is used to ensure the minimum possible value
     * when the integer is actually observed (or converted) is still
     * within the legal range.
     *
     * Callers should not access this directly. There are some very
     * rare cases where algorithms are too difficult to express on
     * ranged integers, and it's useful to be able to reach inside and
     * access the raw value directly. (For example, the conversions
     * between Unix epoch day and Gregorian date.)
     */
    internal var min: Short,
    /**
     * The maximum possible value computed so far.
     *
     * This value is only present when `debugAssertions` are enabled.
     * In that case, it is used to ensure the maximum possible value
     * when the integer is actually observed (or converted) is still
     * within the legal range.
     *
     * Callers should not access this directly. There are some very
     * rare cases where algorithms are too difficult to express on
     * ranged integers, and it's useful to be able to reach inside and
     * access the raw value directly. (For example, the conversions
     * between Unix epoch day and Gregorian date.)
     */
    internal var max: Short,
) : RFrom<Constant, Ri16>, Neg<Ri16>, Add<Constant, Ri16>, AddAssign<Constant>, Sub<Constant, Ri16>, SubAssign<Constant>, Mul<Constant, Ri16>, MulAssign<Constant>, Div<Constant, Ri16>, DivAssign<Constant>, Rem<Constant, Ri16>, RemAssign<Constant> {
    public open fun clone(): Ri16 = Ri16(value, min, max)

    public open fun get(): Short =
        run {
            check(Ri16.contains(this.value, min, max)) { "ri16 val ${this.value} is not in range $min..=$max" }
            check(Ri16.contains(this.min, min, max)) { "ri16 min ${this.min} is not in range $min..=$max" }
            check(Ri16.contains(this.max, min, max)) { "ri16 max ${this.max} is not in range $min..=$max" }
            this.value
        }

    /**
     * Returns the underlying value without checking whether it's
     * in bounds or not.
     *
     * This should generally be avoided as it circumvents the
     * protections of this type. It is sometimes useful in cases
     * where the bounds are known not to matter. For example, in
     * producing an error message for checked arithmetic. It's also
     * good to use this in `Debug` impls for higher level types,
     * otherwise printing the debug representation of a type will fail
     * if a ranged integer is out of bounds. (And this is annoying.)
     */
    public open fun getUnchecked(): Short = this.value

    /**
     * Turns this integer into an error.
     *
     * This is useful because it will use the integer's value even if
     * it falls outside of the bounds of this type.
     *
     * Callers can also use this routine to set custom context
     * dependent bounds. For example, when the day of the month is out
     * of bounds. The maximum value can vary based on the month (and
     * year).
     */
    public open fun toErrorWithBounds(what: String, min: Any, max: Any): Error = Error.range(what, this.getUnchecked(), min.into(), max.into())

    public open fun abs(): Ri16 =
        run {
            val value = (this.value.checkedAbs() ?: error("absolute value of ri16 value overflowed"))
            val min1 = (this.min.checkedAbs() ?: error("absolute value of ri16 minimum overflowed"))
            val max1 = (this.max.checkedAbs() ?: error("absolute value of ri16 maximum overflowed"))
            Ri16(value = value, min = min1, max = max1)
        }

    public open fun signum(): Ri16 =
        run {
            val value = this.value.signum()
            val min1 = this.min.signum()
            val max1 = this.max.signum()
            Ri16(value = value, min = min1, max = max1)
        }

    public open fun min(other: RInto<Ri16>): Ri16 {
        val other1 = other.rinto()
        return run {
            val value = this.value.min(other1.value.toShort())
            val min1 = this.value.min(other1.min.toShort())
            val max1 = this.max.min(other1.max.toShort())
            Ri16(value = value, min = min1, max = max1)
        }
    }

    public open fun max(other: RInto<Ri16>): Ri16 {
        val other1 = other.rinto()
        return run {
            val value = this.value.max(other1.value.toShort())
            val min1 = this.value.max(other1.min.toShort())
            val max1 = this.max.max(other1.max.toShort())
            Ri16(value = value, min = min1, max = max1)
        }
    }

    public open fun clamp(min: RInto<Ri16>, max: RInto<Ri16>): Ri16 = this.min(max).max(min)

    public open fun divCeil(rhs: RInto<Ri16>): Ri16 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedDiv(rhs1.value.toShort()) ?: error("dividing(ceil) ri16 values overflowed"))
            val min1 = (this.min.checkedDiv(rhs1.min.toShort()) ?: error("dividing(ceil) ri16 minimums overflowed"))
            val max1 = (this.max.checkedDiv(rhs1.max.toShort()) ?: error("dividing(ceil) ri16 maximums overflowed"))
            Ri16(value = value, min = min1, max = max1)
        }
    }

    public open fun divFloor(rhs: RInto<Ri16>): Ri16 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedDivEuclid(rhs1.value.toShort()) ?: error("dividing(ceil) ri16 values overflowed"))
            val min1 = (this.min.checkedDivEuclid(rhs1.min.toShort()) ?: error("dividing(ceil) ri16 minimums overflowed"))
            val max1 = (this.max.checkedDivEuclid(rhs1.max.toShort()) ?: error("dividing(ceil) ri16 maximums overflowed"))
            Ri16(value = value, min = min1, max = max1)
        }
    }

    public open fun remCeil(rhs: RInto<Ri16>): Ri16 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedRem(rhs1.value.toShort()) ?: error("modulo(ceil) ri16 values overflowed"))
            val min1 = (this.min.checkedRem(rhs1.min.toShort()) ?: error("modulo(ceil) ri16 minimums overflowed"))
            val max1 = (this.max.checkedRem(rhs1.max.toShort()) ?: error("modulo(ceil) ri16 maximums overflowed"))
            Ri16(value = value, min = min1, max = max1)
        }
    }

    public open fun remFloor(rhs: RInto<Ri16>): Ri16 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedRemEuclid(rhs1.value.toShort()) ?: error("modulo(ceil) ri16 values overflowed"))
            val min1 = (this.min.checkedRemEuclid(rhs1.min.toShort()) ?: error("modulo(ceil) ri16 minimums overflowed"))
            val max1 = (this.max.checkedRemEuclid(rhs1.max.toShort()) ?: error("modulo(ceil) ri16 maximums overflowed"))
            Ri16(value = value, min = min1, max = max1)
        }
    }

    public open fun tryCheckedAdd(what: String, rhs: RInto<Ri16>): Result<Ri16, Error> {
        val rhs1 = rhs.rinto()
        return (this.checkedAdd(rhs1)?.let { Result.Ok<Ri16, Error>(it) } ?: Result.Err<Ri16, Error>(Ri16.error(what, rhs1.getUnchecked(), min, max)))
    }

    public open fun tryCheckedSub(what: String, rhs: RInto<Ri16>): Result<Ri16, Error> {
        val rhs1 = rhs.rinto()
        return (this.checkedSub(rhs1)?.let { Result.Ok<Ri16, Error>(it) } ?: Result.Err<Ri16, Error>(Ri16.error(what, rhs1.getUnchecked(), min, max)))
    }

    public open fun tryCheckedMul(what: String, rhs: RInto<Ri16>): Result<Ri16, Error> {
        val rhs1 = rhs.rinto()
        return (this.checkedMul(rhs1)?.let { Result.Ok<Ri16, Error>(it) } ?: Result.Err<Ri16, Error>(Ri16.error(what, rhs1.getUnchecked(), min, max)))
    }

    public open fun checkedAdd(rhs: RInto<Ri16>): Ri16? {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedAdd(rhs1.value.toShort()) ?: return null)
            if (!Ri16.contains(value, min, max)) {
                return null
            }
            val min1 = this.min.saturatingAdd(rhs1.min.toShort()).clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)
            val max1 = this.max.saturatingAdd(rhs1.max.toShort()).clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)
            Ri16(value = value, min = min1, max = max1)
        }
    }

    public open fun checkedSub(rhs: RInto<Ri16>): Ri16? {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedSub(rhs1.value.toShort()) ?: return null)
            if (!Ri16.contains(value, min, max)) {
                return null
            }
            val min1 = this.min.saturatingSub(rhs1.min.toShort()).clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)
            val max1 = this.max.saturatingSub(rhs1.max.toShort()).clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)
            Ri16(value = value, min = min1, max = max1)
        }
    }

    public open fun checkedMul(rhs: RInto<Ri16>): Ri16? {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedMul(rhs1.value.toShort()) ?: return null)
            if (!Ri16.contains(value, min, max)) {
                return null
            }
            val min1 = this.min.saturatingMul(rhs1.min.toShort()).clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)
            val max1 = this.max.saturatingMul(rhs1.max.toShort()).clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)
            Ri16(value = value, min = min1, max = max1)
        }
    }

    public open fun wrappingAdd(rhs: RInto<Ri16>): Ri16 {
        val rhs1 = rhs.rinto()
        return if (Ri16.IS_PRIMITIVE) {
            val value = this.value.wrappingAdd(rhs1.value.toShort())
            val min1 = this.min.wrappingAdd(rhs1.min.toShort())
            val max1 = this.max.wrappingAdd(rhs1.max.toShort())
            Ri16(value = value, min = min1, max = max1)
        } else {
            error("wrapping arithmetic for non-primitive ranged integers is not implemented yet")
        }
    }

    public open fun wrappingSub(rhs: RInto<Ri16>): Ri16 {
        val rhs1 = rhs.rinto()
        return if (Ri16.IS_PRIMITIVE) {
            val value = this.value.wrappingSub(rhs1.value.toShort())
            val min1 = this.min.wrappingSub(rhs1.min.toShort())
            val max1 = this.max.wrappingSub(rhs1.max.toShort())
            Ri16(value = value, min = min1, max = max1)
        } else {
            error("wrapping arithmetic for non-primitive ranged integers is not implemented yet")
        }
    }

    public open fun wrappingMul(rhs: RInto<Ri16>): Ri16 {
        val rhs1 = rhs.rinto()
        return if (Ri16.IS_PRIMITIVE) {
            val value = this.value.wrappingMul(rhs1.value.toShort())
            val min1 = this.min.wrappingMul(rhs1.min.toShort())
            val max1 = this.max.wrappingMul(rhs1.max.toShort())
            Ri16(value = value, min = min1, max = max1)
        } else {
            error("wrapping arithmetic for non-primitive ranged integers is not implemented yet")
        }
    }

    public open fun saturatingAdd(rhs: RInto<Ri16>): Ri16 {
        val rhs1 = rhs.rinto()
        return run {
            val value = this.value.saturatingAdd(rhs1.value.toShort()).clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)
            val min1 = this.min.saturatingAdd(rhs1.value.toShort()).clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)
            val max1 = this.max.saturatingAdd(rhs1.value.toShort()).clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)
            Ri16(value = value, min = min1, max = max1)
        }
    }

    public open fun saturatingSub(rhs: RInto<Ri16>): Ri16 {
        val rhs1 = rhs.rinto()
        return run {
            val value = this.value.saturatingSub(rhs1.value.toShort()).clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)
            val min1 = this.min.saturatingSub(rhs1.value.toShort()).clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)
            val max1 = this.max.saturatingSub(rhs1.value.toShort()).clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)
            Ri16(value = value, min = min1, max = max1)
        }
    }

    public open fun saturatingMul(rhs: RInto<Ri16>): Ri16 {
        val rhs1 = rhs.rinto()
        return run {
            val value = this.value.saturatingMul(rhs1.value.toShort()).clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)
            val min1 = this.min.saturatingMul(rhs1.value.toShort()).clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)
            val max1 = this.max.saturatingMul(rhs1.value.toShort()).clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)
            Ri16(value = value, min = min1, max = max1)
        }
    }

    public open fun debug(): RangedDebug = RangedDebug(rint = this.rinto())

    public override fun rfrom(value: Constant): Ri16 = Companion.rfrom(value)

    public open fun eq(other: Byte): Boolean = this.eq(other.toShort())

    public open fun partialCmp(other: Byte): Ordering? = this.partialCmp(other.toShort())

    public open fun eq(other: Int): Boolean = rfromRi32Min2Max2(this).eq(other)

    public open fun partialCmp(other: Int): Ordering? = rfromRi32Min2Max2(this).partialCmp(other)

    public open fun eq(other: Long): Boolean = rfromRi64Min2Max2(this).eq(other)

    public open fun partialCmp(other: Long): Ordering? = rfromRi64Min2Max2(this).partialCmp(other)

    public open fun eq(other: I128): Boolean = rfromRi128Min2Max2(this).eq(other)

    public open fun partialCmp(other: I128): Ordering? = rfromRi128Min2Max2(this).partialCmp(other)

    public override fun neg(): Ri16 =
        run {
            val value = (this.value.checkedNeg() ?: error("negating ri16 values overflowed"))
            val min1 = (this.min.checkedNeg() ?: error("negating ri16 minimums overflowed"))
            val max1 = (this.max.checkedNeg() ?: error("negating ri16 maximums overflowed"))
            Ri16(value = value, min = min1, max = max1)
        }

    public override fun add(rhs: Constant): Ri16 = this.add(Ri16.rfrom(rhs))

    public override fun addAssign(rhs: Constant) {
        this.addAssign(Ri16.rfrom(rhs))
    }

    public override fun sub(rhs: Constant): Ri16 = this.sub(Ri16.rfrom(rhs))

    public override fun subAssign(rhs: Constant) {
        this.subAssign(Ri16.rfrom(rhs))
    }

    public override fun mul(rhs: Constant): Ri16 = this.mul(Ri16.rfrom(rhs))

    public override fun mulAssign(rhs: Constant) {
        this.mulAssign(Ri16.rfrom(rhs))
    }

    public override operator fun div(rhs: Constant): Ri16 = this.div(Ri16.rfrom(rhs))

    public override fun divAssign(rhs: Constant) {
        this.divAssign(Ri16.rfrom(rhs))
    }

    public override operator fun rem(rhs: Constant): Ri16 = this.rem(Ri16.rfrom(rhs))

    public override fun remAssign(rhs: Constant) {
        this.remAssign(Ri16.rfrom(rhs))
    }

    public open fun eq(other: Constant): Boolean = (this.value == Short.from(other, min, max))

    public open fun eq(other: Short): Boolean = (this.value == other)

    public open fun cmp(other: Ri16): Ordering = kmCompareValues(this.value, other.value).let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

    public open fun partialCmp(other: Constant): Ordering? = kmPartialCompareValues(this.value, Short.from(other, min, max))?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

    public open fun partialCmp(other: Short): Ordering? = kmPartialCompareValues(this.value, other)?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> =
        when (val matchVal = this.checkedAdd(Ri16.N(0))) {
            null -> run { f.append("${this}"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            else -> {
                val value = matchVal
                run { f.append((value.get()).toString()); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            }
        }

    public open fun fmtDebug(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = this.debug().fmt(f)

    public open fun withoutBounds(): Ri64 = rfromRi64Min2Max2(this)

    public open operator fun compareTo(other: Ri16): Int = when (this.cmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; Ordering.Equal -> 0 }

    public open operator fun compareTo(other: Byte): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: Int): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: Long): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: I128): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public override operator fun plus(rhs: Constant): Ri16 = this.add(rhs)

    public override operator fun minus(rhs: Constant): Ri16 = this.sub(rhs)

    public open operator fun compareTo(other: Constant): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: Short): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public companion object {
        /**
         * These are the absolute min/max values for the integer type
         * being used.
         */
        public val PRIMITIVE_MIN: I128 = I128.fromShort(Short.MIN_VALUE)

        public val PRIMITIVE_MAX: I128 = I128.fromShort(Short.MAX_VALUE)

        /**
         * When true, this range integer has bounds precisely equivalent
         * to its underlying primitive representation.
         */
        public val IS_PRIMITIVE: Boolean = Ri16.MIN_REPR == Short.MIN_VALUE && Ri16.MAX_REPR == Short.MAX_VALUE

        /**
         * The min/max values as given by our type parameters.
         */
        public val MIN: I128 = MIN

        public val MAX: I128 = MAX

        /**
         * The number of distinct elements in this type's range.
         */
        public val LEN: I128 = run {
            check(Ri16.PRIMITIVE_MIN < Ri16.PRIMITIVE_MAX)
            MAX - MIN + I128(0x0L, 0x1uL)
        }

        /**
         * The min/max values of this type, represented in their
         * primitive form for easy comparisons with incoming values.
         */
        public val MIN_REPR: Short = run {
            check(Ri16.PRIMITIVE_MIN <= MIN && MIN <= Ri16.PRIMITIVE_MAX)
            MIN.toShort()
        }

        public val MAX_REPR: Short = run {
            check(Ri16.PRIMITIVE_MIN <= MAX && MAX <= Ri16.PRIMITIVE_MAX)
            MAX.toShort()
        }

        /**
         * The min/max values of this type as a ranged type.
         */
        public val MIN_SELF: Ri16 = Ri16.newUnchecked(Ri16.MIN_REPR, min, max)

        public val MAX_SELF: Ri16 = Ri16.newUnchecked(Ri16.MAX_REPR, min, max)

        /**
         * The min/max values of this type as a constant.
         */
        public val MIN_CONST: Constant = Constant(Ri16.MIN_REPR.toLong())

        public val MAX_CONST: Constant = Constant(Ri16.MAX_REPR.toLong())

        public fun error(what: String, given: Short, min: I128 = I128(), max: I128 = I128()): Error = Error.range(what, given, Ri16.MIN_REPR, Ri16.MAX_REPR)

        public fun new(value: Any, min: I128 = I128(), max: I128 = I128()): Ri16? {
            val value1 = (value.tryInto().ok() ?: return null)
            if (!Ri16.contains(value1, min, max)) {
                return null
            }
            return Ri16(value = value1, min = Ri16.MIN_REPR, max = Ri16.MAX_REPR)
        }

        /**
         * Like `new`, but monomorphic and works in a `const` context.
         */
        public fun newConst(value: Short, min: I128 = I128(), max: I128 = I128()): Ri16? {
            if (!Ri16.contains(value, min, max)) {
                return null
            }
            return Ri16(value = value, min = Ri16.MIN_REPR, max = Ri16.MAX_REPR)
        }

        public fun tryNew(what: String, value: Any, min: I128 = I128(), max: I128 = I128()): Result<Ri16, Error> {
            val value1 = value.into()
            val value2 = when (val tryResult = Short.tryFrom(value1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return err(Error.range(what, value1, Ri16.MIN_REPR, Ri16.MAX_REPR)) }
            return (Ri16.new(value2, min, max)?.let { Result.Ok<Ri16, Error>(it) } ?: Result.Err<Ri16, Error>(Ri16.error(what, value2, min, max)))
        }

        public fun tryNew128(what: String, value: Any, min: I128 = I128(), max: I128 = I128()): Result<Ri16, Error> {
            val value1 = value.into()
            val value2 = when (val tryResult = Short.tryFrom(value1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return err(Error.range(what, value1, Ri16.MIN_REPR, Ri16.MAX_REPR)) }
            return (Ri16.new(value2, min, max)?.let { Result.Ok<Ri16, Error>(it) } ?: Result.Err<Ri16, Error>(Ri16.error(what, value2, min, max)))
        }

        public fun constrain(value: Any, min: I128 = I128(), max: I128 = I128()): Ri16 {
            val value1 = value.into().clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)
            return Ri16.newUnchecked(value1, min, max)
        }

        public fun newUnchecked(value: Short, min: I128 = I128(), max: I128 = I128()): Ri16 =
            run {
                check(Ri16.contains(value, min, max)) { "val is not in range" }
                Ri16(value = value, min = Ri16.MIN_REPR, max = Ri16.MAX_REPR)
            }

        public fun n(min: I128 = I128(), max: I128 = I128(), value: Short): Ri16 = Ri16(value = value, min = value, max = value)

        public fun n128(min: I128 = I128(), max: I128 = I128(), value: I128): Ri16 =
            run {
                if (!(min <= value && value <= max)) {
                    error("constant out of range")
                }
                val value1 = value.toShort()
                Ri16(value = value1, min = value1, max = value1)
            }

        public fun v(min: I128 = I128(), max: I128 = I128(), value: Short, start: Short, end: Short): Ri16 = Ri16(value = value, min = start, max = end)

        public fun contains(value: Short, min: I128 = I128(), max: I128 = I128()): Boolean = Ri16.MIN_REPR <= value && value <= Ri16.MAX_REPR

        public fun vary(numbers: List<Ri16>, with: (List<Ri16>) -> Ri16, min: I128 = I128(), max: I128 = I128(), n: Int = numbers.size, min2: I128 = I128(), max2: I128 = I128()): Ri16 {
            val sliceVal = Ri16.varyMany(numbers, { numbers1 -> listOf(with(numbers1)) }, min, max, n)
            val result = sliceVal[0]
            return result
        }

        public fun varyMany(numbers: List<Ri16>, with: (List<Ri16>) -> List<Ri16>, min: I128 = I128(), max: I128 = I128(), n: Int = numbers.size, m: Int = 0, min2: I128 = I128(), max2: I128 = I128()): List<Ri16> =
            run {
                val vals = with(numbers)
                val mins = with(numbers.map({ n1 -> Ri16(value = n1.min, min = n1.min, max = n1.max) }))
                val maxs = with(numbers.map({ n1 -> Ri16(value = n1.max, min = n1.min, max = n1.max) }))
                val result = MutableList(m) { Ri16.MIN_SELF }
                val it = ((vals.zip(mins)).zip(maxs)).mapIndexed { index, item -> Pair(index, item) }
                for ((i, value, min1, max1) in it) {
                    result[i] = Ri16(value = value.value, min = min1.value, max = max1.value)
                }
                result
            }

        public fun rfrom(c: Constant, min: I128 = I128(), max: I128 = I128()): Ri16 =
            run {
                val value = when (val tryResult = Short.tryFrom(c.value())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error((c).toString() + " does not fit in " + "ri16") }
                Ri16(value = value, min = value, max = value)
            }
    }
}

public fun rfromRi16Min2Max2(r: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = Ri16(value = r.value, min = r.min, max = r.max)

public fun rfromShort(r: Ri16, min: I128 = I128(), max: I128 = I128()): Short = r.get()

public fun Short.Companion.from(r: Ri16, min: I128 = I128(), max: I128 = I128()): Short = r.get()

public fun tryRfromRi16Min2Max2(what: String, r: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri16, Error> {
    return run {
        if (!Ri16.contains(r.value)) {
            return err(Ri16.error(what, r.value))
        }
        Result.Ok<Ri16, Error>(Ri16(value = r.value, min = r.min.clamp(Ri16.MIN_REPR, Ri16.MAX_REPR), max = r.max.clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)))
    }
}

public fun rfromRi16Min2Max2(r: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = Ri16(value = r.value.toShort(), min = r.min.toShort(), max = r.max.toShort())

public fun rfromByte(r: Ri16, min: I128 = I128(), max: I128 = I128()): Byte =
    run {
        val value = when (val tryResult = Byte.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri16" + " value " + (r.value) + " does not fit in " + "ri8") }
        if (Byte.tryFrom(r.min).isErr()) {
            error("ri16" + " min value " + (r.min) + " does not fit in " + "ri8")
        }
        if (Byte.tryFrom(r.max).isErr()) {
            error("ri16" + " max value " + (r.max) + " does not fit in " + "ri8")
        }
        value
    }

public fun Byte.Companion.from(r: Ri16, min: I128 = I128(), max: I128 = I128()): Byte = Byte.rfrom(r, min, max)

public fun tryRfromRi16Min2Max2(what: String, r: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri16, Error> {
    return run {
        val value = r.value.toShort()
        if (!Ri16.contains(value)) {
            return err(Ri16.error(what, value))
        }
        Result.Ok<Ri16, Error>(Ri16(value = value, min = r.min.toShort().clamp(Ri16.MIN_REPR, Ri16.MAX_REPR), max = r.max.toShort().clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)))
    }
}

public fun Ri16.eqPartialEq(other: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = this.eq(Ri16.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.partialCmpPartialOrd(other: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = this.partialCmp(Ri16.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.add(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.add(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.addAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri16.sub(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.sub(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.subAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri16.mul(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.mul(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.mulAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri16.div(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.div(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.divAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri16.rem(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.rem(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.remAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun rfromRi16Min2Max2(r: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 =
    run {
        val value = when (val tryResult = Short.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri32" + " value " + (r.value) + " does not fit in " + "ri16") }
        val min = when (val tryResult1 = Short.tryFrom(r.min)) { is Result.Ok<*, *> -> tryResult1.okValue(); is Result.Err<*, *> -> error("ri32" + " min value " + (r.min) + " does not fit in " + "ri16") }
        val max = when (val tryResult2 = Short.tryFrom(r.max)) { is Result.Ok<*, *> -> tryResult2.okValue(); is Result.Err<*, *> -> error("ri32" + " max value " + (r.max) + " does not fit in " + "ri16") }
        Ri16(value = value, min = min, max = max)
    }

public fun rfromInt(r: Ri16, min: I128 = I128(), max: I128 = I128()): Int = r.get().toInt()

public fun Int.Companion.from(r: Ri16, min: I128 = I128(), max: I128 = I128()): Int = Int.rfrom(r, min, max)

public fun tryRfromRi16Min2Max2(what: String, r: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri16, Error> {
    return run {
        val value =
            when (val tryResult = Short.tryFrom(r.value).mapErr({
                Error.range(what, r.value, min2, max2)
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Ri16, Error>(tryResult.errValue()) }
        if (!Ri16.contains(value)) {
            return err(Ri16.error(what, value))
        }
        val min =
            Short.tryFrom(r.min).unwrapOrElse({
                if ((I128.fromInt(r.min)) < min2) {
                    Ri16.MIN_REPR
                } else {
                    check(I128.fromInt(r.min) > max2)
                    Ri16.MAX_REPR
                }
            })
        val max =
            Short.tryFrom(r.max).unwrapOrElse({
                if ((I128.fromInt(r.max)) < min2) {
                    Ri16.MIN_REPR
                } else {
                    check(I128.fromInt(r.max) > max2)
                    Ri16.MAX_REPR
                }
            })
        Result.Ok<Ri16, Error>(Ri16(value = value, min = min.clamp(Ri16.MIN_REPR, Ri16.MAX_REPR), max = max.clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)))
    }
}

public fun Ri16.eq(other: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = rfromRi32Min2Max2(this).eq(other, min1, max1, min2, max2)

public fun Ri16.partialCmp(other: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = rfromRi32Min2Max2(this).partialCmp(other, min1, max1, min2, max2)

public fun Ri16.add(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.add(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.addAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri16.sub(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.sub(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.subAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri16.mul(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.mul(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.mulAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri16.div(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.div(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.divAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri16.rem(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.rem(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.remAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun rfromRi16Min2Max2(r: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 =
    run {
        val value = when (val tryResult = Short.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri64" + " value " + (r.value) + " does not fit in " + "ri16") }
        val min = when (val tryResult1 = Short.tryFrom(r.min)) { is Result.Ok<*, *> -> tryResult1.okValue(); is Result.Err<*, *> -> error("ri64" + " min value " + (r.min) + " does not fit in " + "ri16") }
        val max = when (val tryResult2 = Short.tryFrom(r.max)) { is Result.Ok<*, *> -> tryResult2.okValue(); is Result.Err<*, *> -> error("ri64" + " max value " + (r.max) + " does not fit in " + "ri16") }
        Ri16(value = value, min = min, max = max)
    }

public fun rfromLong(r: Ri16, min: I128 = I128(), max: I128 = I128()): Long = r.get().toLong()

public fun Long.Companion.from(r: Ri16, min: I128 = I128(), max: I128 = I128()): Long = Long.rfrom(r, min, max)

public fun tryRfromRi16Min2Max2(what: String, r: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri16, Error> {
    return run {
        val value =
            when (val tryResult = Short.tryFrom(r.value).mapErr({
                Error.range(what, r.value, min2, max2)
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Ri16, Error>(tryResult.errValue()) }
        if (!Ri16.contains(value)) {
            return err(Ri16.error(what, value))
        }
        val min =
            Short.tryFrom(r.min).unwrapOrElse({
                if ((I128.fromLong(r.min)) < min2) {
                    Ri16.MIN_REPR
                } else {
                    check(I128.fromLong(r.min) > max2)
                    Ri16.MAX_REPR
                }
            })
        val max =
            Short.tryFrom(r.max).unwrapOrElse({
                if ((I128.fromLong(r.max)) < min2) {
                    Ri16.MIN_REPR
                } else {
                    check(I128.fromLong(r.max) > max2)
                    Ri16.MAX_REPR
                }
            })
        Result.Ok<Ri16, Error>(Ri16(value = value, min = min.clamp(Ri16.MIN_REPR, Ri16.MAX_REPR), max = max.clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)))
    }
}

public fun Ri16.eq(other: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = rfromRi64Min2Max2(this).eq(other, min1, max1, min2, max2)

public fun Ri16.partialCmp(other: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = rfromRi64Min2Max2(this).partialCmp(other, min1, max1, min2, max2)

public fun Ri16.add(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.add(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.addAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri16.sub(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.sub(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.subAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri16.mul(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.mul(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.mulAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri16.div(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.div(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.divAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri16.rem(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.rem(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.remAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun rfromRi16Min2Max2(r: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 =
    run {
        val value = when (val tryResult = Short.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri128" + " value " + (r.value) + " does not fit in " + "ri16") }
        val min = when (val tryResult1 = Short.tryFrom(r.min)) { is Result.Ok<*, *> -> tryResult1.okValue(); is Result.Err<*, *> -> error("ri128" + " min value " + (r.min) + " does not fit in " + "ri16") }
        val max = when (val tryResult2 = Short.tryFrom(r.max)) { is Result.Ok<*, *> -> tryResult2.okValue(); is Result.Err<*, *> -> error("ri128" + " max value " + (r.max) + " does not fit in " + "ri16") }
        Ri16(value = value, min = min, max = max)
    }

public fun rfromI128(r: Ri16, min: I128 = I128(), max: I128 = I128()): I128 = I128.from(r.get(), min, max)

public fun I128.Companion.from(r: Ri16, min: I128 = I128(), max: I128 = I128()): I128 = I128.rfrom(r, min, max)

public fun tryRfromRi16Min2Max2(what: String, r: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri16, Error> {
    return run {
        val value =
            when (val tryResult = Short.tryFrom(r.value).mapErr({
                Error.range(what, r.value, min2, max2)
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Ri16, Error>(tryResult.errValue()) }
        if (!Ri16.contains(value)) {
            return err(Ri16.error(what, value))
        }
        val min =
            Short.tryFrom(r.min).unwrapOrElse({
                if ((r.min) < min2) {
                    Ri16.MIN_REPR
                } else {
                    check(r.min > max2)
                    Ri16.MAX_REPR
                }
            })
        val max =
            Short.tryFrom(r.max).unwrapOrElse({
                if ((r.max) < min2) {
                    Ri16.MIN_REPR
                } else {
                    check(r.max > max2)
                    Ri16.MAX_REPR
                }
            })
        Result.Ok<Ri16, Error>(Ri16(value = value, min = min.clamp(Ri16.MIN_REPR, Ri16.MAX_REPR), max = max.clamp(Ri16.MIN_REPR, Ri16.MAX_REPR)))
    }
}

public fun Ri16.eq(other: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = rfromRi128Min2Max2(this).eq(other, min1, max1, min2, max2)

public fun Ri16.partialCmp(other: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = rfromRi128Min2Max2(this).partialCmp(other, min1, max1, min2, max2)

public fun Ri16.add(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.add(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.addAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri16.sub(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.sub(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.subAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri16.mul(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.mul(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.mulAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri16.div(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.div(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.divAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri16.rem(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 = this.rem(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri16.remAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri16.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri16.add(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 =
    run {
        val value = (this.value.checkedAdd(rhs.value) ?: error("adding ri16 values overflowed"))
        val min = (this.min.checkedAdd(rhs.min) ?: error("adding ri16 minimums overflowed"))
        val max = (this.max.checkedAdd(rhs.max) ?: error("adding ri16 maximums overflowed"))
        Ri16(value = value, min = min, max = max)
    }

public fun Ri16.addAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.add(rhs, min1, max1, min2, max2)
}

public fun Ri16.sub(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 =
    run {
        val value = (this.value.checkedSub(rhs.value) ?: error("subtracting ri16 values overflowed"))
        val min = (this.min.checkedSub(rhs.min) ?: error("subtracting ri16 minimums overflowed"))
        val max = (this.max.checkedSub(rhs.max) ?: error("subtracting ri16 maximums overflowed"))
        Ri16(value = value, min = min, max = max)
    }

public fun Ri16.subAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.sub(rhs, min1, max1, min2, max2)
}

public fun Ri16.mul(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 =
    run {
        val value = (this.value.checkedMul(rhs.value) ?: error("multiplying ri16 values overflowed"))
        val min = (this.min.checkedMul(rhs.min) ?: error("multiplying ri16 minimums overflowed"))
        val max = (this.max.checkedMul(rhs.max) ?: error("multiplying ri16 maximums overflowed"))
        Ri16(value = value, min = min, max = max)
    }

public fun Ri16.mulAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.mul(rhs, min1, max1, min2, max2)
}

public fun Ri16.div(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 =
    run {
        val value = (this.value.checkedDivEuclid(rhs.value) ?: error("dividing ri16 values overflowed"))
        val min = (this.min.checkedDivEuclid(rhs.min) ?: error("dividing ri16 minimums overflowed"))
        val max = (this.max.checkedDivEuclid(rhs.max) ?: error("dividing ri16 maximums overflowed"))
        Ri16(value = value, min = min, max = max)
    }

public fun Ri16.divAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.div(rhs, min1, max1, min2, max2)
}

public fun Ri16.rem(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri16 =
    run {
        val value = (this.value.checkedRemEuclid(rhs.value) ?: error("modulo ri16 values overflowed"))
        val min = (this.min.checkedRemEuclid(rhs.min) ?: error("modulo ri16 minimums overflowed"))
        val max = (this.max.checkedRemEuclid(rhs.max) ?: error("modulo ri16 maximums overflowed"))
        Ri16(value = value, min = min, max = max)
    }

public fun Ri16.remAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.rem(rhs, min1, max1, min2, max2)
}

public fun Constant.add(rhs: Ri16, min: I128 = I128(), max: I128 = I128()): Ri16 = rfromRi16Min2Max2(this).add(rhs)

public fun Constant.sub(rhs: Ri16, min: I128 = I128(), max: I128 = I128()): Ri16 = rfromRi16Min2Max2(this).sub(rhs)

public fun Constant.mul(rhs: Ri16, min: I128 = I128(), max: I128 = I128()): Ri16 = rfromRi16Min2Max2(this).mul(rhs)

public fun Constant.div(rhs: Ri16, min: I128 = I128(), max: I128 = I128()): Ri16 = rfromRi16Min2Max2(this).div(rhs)

public fun Constant.rem(rhs: Ri16, min: I128 = I128(), max: I128 = I128()): Ri16 = rfromRi16Min2Max2(this).rem(rhs)

public fun Ri16.eq(other: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = (this.value == other.value)

public fun Constant.eq(other: Ri16, min: I128 = I128(), max: I128 = I128()): Boolean = (Short.from(this, min, max) == other.value)

public fun Short.eqPartialEq(other: Ri16, min: I128 = I128(), max: I128 = I128()): Boolean = (this == other.value)

public fun Ri16.partialCmp(other: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = kmPartialCompareValues(this.value, other.value)?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

public fun Constant.partialCmp(other: Ri16, min: I128 = I128(), max: I128 = I128()): Ordering? = kmPartialCompareValues(Short.from(this, min, max), other.value)?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

public fun Short.partialCmpPartialOrd(other: Ri16, min: I128 = I128(), max: I128 = I128()): Ordering? = kmPartialCompareValues(this, other.value)?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

public open class Ri32(
    /**
     * The actual value of the integer.
     *
     * Callers should not access this directly. There are some very
     * rare cases where algorithms are too difficult to express on
     * ranged integers, and it's useful to be able to reach inside and
     * access the raw value directly. (For example, the conversions
     * between Unix epoch day and Gregorian date.)
     */
    public var value: Int,
    /**
     * The minimum possible value computed so far.
     *
     * This value is only present when `debugAssertions` are enabled.
     * In that case, it is used to ensure the minimum possible value
     * when the integer is actually observed (or converted) is still
     * within the legal range.
     *
     * Callers should not access this directly. There are some very
     * rare cases where algorithms are too difficult to express on
     * ranged integers, and it's useful to be able to reach inside and
     * access the raw value directly. (For example, the conversions
     * between Unix epoch day and Gregorian date.)
     */
    internal var min: Int,
    /**
     * The maximum possible value computed so far.
     *
     * This value is only present when `debugAssertions` are enabled.
     * In that case, it is used to ensure the maximum possible value
     * when the integer is actually observed (or converted) is still
     * within the legal range.
     *
     * Callers should not access this directly. There are some very
     * rare cases where algorithms are too difficult to express on
     * ranged integers, and it's useful to be able to reach inside and
     * access the raw value directly. (For example, the conversions
     * between Unix epoch day and Gregorian date.)
     */
    internal var max: Int,
) : RFrom<Constant, Ri32>, Neg<Ri32>, Add<Constant, Ri32>, AddAssign<Constant>, Sub<Constant, Ri32>, SubAssign<Constant>, Mul<Constant, Ri32>, MulAssign<Constant>, Div<Constant, Ri32>, DivAssign<Constant>, Rem<Constant, Ri32>, RemAssign<Constant> {
    public open fun clone(): Ri32 = Ri32(value, min, max)

    public open fun get(): Int =
        run {
            check(Ri32.contains(this.value, min, max)) { "ri32 val ${this.value} is not in range $min..=$max" }
            check(Ri32.contains(this.min, min, max)) { "ri32 min ${this.min} is not in range $min..=$max" }
            check(Ri32.contains(this.max, min, max)) { "ri32 max ${this.max} is not in range $min..=$max" }
            this.value
        }

    /**
     * Returns the underlying value without checking whether it's
     * in bounds or not.
     *
     * This should generally be avoided as it circumvents the
     * protections of this type. It is sometimes useful in cases
     * where the bounds are known not to matter. For example, in
     * producing an error message for checked arithmetic. It's also
     * good to use this in `Debug` impls for higher level types,
     * otherwise printing the debug representation of a type will fail
     * if a ranged integer is out of bounds. (And this is annoying.)
     */
    public open fun getUnchecked(): Int = this.value

    /**
     * Turns this integer into an error.
     *
     * This is useful because it will use the integer's value even if
     * it falls outside of the bounds of this type.
     *
     * Callers can also use this routine to set custom context
     * dependent bounds. For example, when the day of the month is out
     * of bounds. The maximum value can vary based on the month (and
     * year).
     */
    public open fun toErrorWithBounds(what: String, min: Any, max: Any): Error = Error.range(what, this.getUnchecked(), min.into(), max.into())

    public open fun abs(): Ri32 =
        run {
            val value = (this.value.checkedAbs() ?: error("absolute value of ri32 value overflowed"))
            val min1 = (this.min.checkedAbs() ?: error("absolute value of ri32 minimum overflowed"))
            val max1 = (this.max.checkedAbs() ?: error("absolute value of ri32 maximum overflowed"))
            Ri32(value = value, min = min1, max = max1)
        }

    public open fun signum(): Ri32 =
        run {
            val value = this.value.signum()
            val min1 = this.min.signum()
            val max1 = this.max.signum()
            Ri32(value = value, min = min1, max = max1)
        }

    public open fun min(other: RInto<Ri32>): Ri32 {
        val other1 = other.rinto()
        return run {
            val value = this.value.min(other1.value.toInt())
            val min1 = this.value.min(other1.min.toInt())
            val max1 = this.max.min(other1.max.toInt())
            Ri32(value = value, min = min1, max = max1)
        }
    }

    public open fun max(other: RInto<Ri32>): Ri32 {
        val other1 = other.rinto()
        return run {
            val value = this.value.max(other1.value.toInt())
            val min1 = this.value.max(other1.min.toInt())
            val max1 = this.max.max(other1.max.toInt())
            Ri32(value = value, min = min1, max = max1)
        }
    }

    public open fun clamp(min: RInto<Ri32>, max: RInto<Ri32>): Ri32 = this.min(max).max(min)

    public open fun divCeil(rhs: RInto<Ri32>): Ri32 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedDiv(rhs1.value.toInt()) ?: error("dividing(ceil) ri32 values overflowed"))
            val min1 = (this.min.checkedDiv(rhs1.min.toInt()) ?: error("dividing(ceil) ri32 minimums overflowed"))
            val max1 = (this.max.checkedDiv(rhs1.max.toInt()) ?: error("dividing(ceil) ri32 maximums overflowed"))
            Ri32(value = value, min = min1, max = max1)
        }
    }

    public open fun divFloor(rhs: RInto<Ri32>): Ri32 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedDivEuclid(rhs1.value.toInt()) ?: error("dividing(ceil) ri32 values overflowed"))
            val min1 = (this.min.checkedDivEuclid(rhs1.min.toInt()) ?: error("dividing(ceil) ri32 minimums overflowed"))
            val max1 = (this.max.checkedDivEuclid(rhs1.max.toInt()) ?: error("dividing(ceil) ri32 maximums overflowed"))
            Ri32(value = value, min = min1, max = max1)
        }
    }

    public open fun remCeil(rhs: RInto<Ri32>): Ri32 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedRem(rhs1.value.toInt()) ?: error("modulo(ceil) ri32 values overflowed"))
            val min1 = (this.min.checkedRem(rhs1.min.toInt()) ?: error("modulo(ceil) ri32 minimums overflowed"))
            val max1 = (this.max.checkedRem(rhs1.max.toInt()) ?: error("modulo(ceil) ri32 maximums overflowed"))
            Ri32(value = value, min = min1, max = max1)
        }
    }

    public open fun remFloor(rhs: RInto<Ri32>): Ri32 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedRemEuclid(rhs1.value.toInt()) ?: error("modulo(ceil) ri32 values overflowed"))
            val min1 = (this.min.checkedRemEuclid(rhs1.min.toInt()) ?: error("modulo(ceil) ri32 minimums overflowed"))
            val max1 = (this.max.checkedRemEuclid(rhs1.max.toInt()) ?: error("modulo(ceil) ri32 maximums overflowed"))
            Ri32(value = value, min = min1, max = max1)
        }
    }

    public open fun tryCheckedAdd(what: String, rhs: RInto<Ri32>): Result<Ri32, Error> {
        val rhs1 = rhs.rinto()
        return (this.checkedAdd(rhs1)?.let { Result.Ok<Ri32, Error>(it) } ?: Result.Err<Ri32, Error>(Ri32.error(what, rhs1.getUnchecked(), min, max)))
    }

    public open fun tryCheckedSub(what: String, rhs: RInto<Ri32>): Result<Ri32, Error> {
        val rhs1 = rhs.rinto()
        return (this.checkedSub(rhs1)?.let { Result.Ok<Ri32, Error>(it) } ?: Result.Err<Ri32, Error>(Ri32.error(what, rhs1.getUnchecked(), min, max)))
    }

    public open fun tryCheckedMul(what: String, rhs: RInto<Ri32>): Result<Ri32, Error> {
        val rhs1 = rhs.rinto()
        return (this.checkedMul(rhs1)?.let { Result.Ok<Ri32, Error>(it) } ?: Result.Err<Ri32, Error>(Ri32.error(what, rhs1.getUnchecked(), min, max)))
    }

    public open fun checkedAdd(rhs: RInto<Ri32>): Ri32? {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedAdd(rhs1.value.toInt()) ?: return null)
            if (!Ri32.contains(value, min, max)) {
                return null
            }
            val min1 = this.min.saturatingAdd(rhs1.min.toInt()).clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)
            val max1 = this.max.saturatingAdd(rhs1.max.toInt()).clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)
            Ri32(value = value, min = min1, max = max1)
        }
    }

    public open fun checkedSub(rhs: RInto<Ri32>): Ri32? {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedSub(rhs1.value.toInt()) ?: return null)
            if (!Ri32.contains(value, min, max)) {
                return null
            }
            val min1 = this.min.saturatingSub(rhs1.min.toInt()).clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)
            val max1 = this.max.saturatingSub(rhs1.max.toInt()).clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)
            Ri32(value = value, min = min1, max = max1)
        }
    }

    public open fun checkedMul(rhs: RInto<Ri32>): Ri32? {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedMul(rhs1.value.toInt()) ?: return null)
            if (!Ri32.contains(value, min, max)) {
                return null
            }
            val min1 = this.min.saturatingMul(rhs1.min.toInt()).clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)
            val max1 = this.max.saturatingMul(rhs1.max.toInt()).clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)
            Ri32(value = value, min = min1, max = max1)
        }
    }

    public open fun wrappingAdd(rhs: RInto<Ri32>): Ri32 {
        val rhs1 = rhs.rinto()
        return if (Ri32.IS_PRIMITIVE) {
            val value = this.value.wrappingAdd(rhs1.value.toInt())
            val min1 = this.min.wrappingAdd(rhs1.min.toInt())
            val max1 = this.max.wrappingAdd(rhs1.max.toInt())
            Ri32(value = value, min = min1, max = max1)
        } else {
            error("wrapping arithmetic for non-primitive ranged integers is not implemented yet")
        }
    }

    public open fun wrappingSub(rhs: RInto<Ri32>): Ri32 {
        val rhs1 = rhs.rinto()
        return if (Ri32.IS_PRIMITIVE) {
            val value = this.value.wrappingSub(rhs1.value.toInt())
            val min1 = this.min.wrappingSub(rhs1.min.toInt())
            val max1 = this.max.wrappingSub(rhs1.max.toInt())
            Ri32(value = value, min = min1, max = max1)
        } else {
            error("wrapping arithmetic for non-primitive ranged integers is not implemented yet")
        }
    }

    public open fun wrappingMul(rhs: RInto<Ri32>): Ri32 {
        val rhs1 = rhs.rinto()
        return if (Ri32.IS_PRIMITIVE) {
            val value = this.value.wrappingMul(rhs1.value.toInt())
            val min1 = this.min.wrappingMul(rhs1.min.toInt())
            val max1 = this.max.wrappingMul(rhs1.max.toInt())
            Ri32(value = value, min = min1, max = max1)
        } else {
            error("wrapping arithmetic for non-primitive ranged integers is not implemented yet")
        }
    }

    public open fun saturatingAdd(rhs: RInto<Ri32>): Ri32 {
        val rhs1 = rhs.rinto()
        return run {
            val value = this.value.saturatingAdd(rhs1.value.toInt()).clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)
            val min1 = this.min.saturatingAdd(rhs1.value.toInt()).clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)
            val max1 = this.max.saturatingAdd(rhs1.value.toInt()).clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)
            Ri32(value = value, min = min1, max = max1)
        }
    }

    public open fun saturatingSub(rhs: RInto<Ri32>): Ri32 {
        val rhs1 = rhs.rinto()
        return run {
            val value = this.value.saturatingSub(rhs1.value.toInt()).clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)
            val min1 = this.min.saturatingSub(rhs1.value.toInt()).clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)
            val max1 = this.max.saturatingSub(rhs1.value.toInt()).clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)
            Ri32(value = value, min = min1, max = max1)
        }
    }

    public open fun saturatingMul(rhs: RInto<Ri32>): Ri32 {
        val rhs1 = rhs.rinto()
        return run {
            val value = this.value.saturatingMul(rhs1.value.toInt()).clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)
            val min1 = this.min.saturatingMul(rhs1.value.toInt()).clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)
            val max1 = this.max.saturatingMul(rhs1.value.toInt()).clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)
            Ri32(value = value, min = min1, max = max1)
        }
    }

    public open fun debug(): RangedDebug = RangedDebug(rint = this.rinto())

    public override fun rfrom(value: Constant): Ri32 = Companion.rfrom(value)

    public open fun eq(other: Byte): Boolean = this.eq(other.toInt())

    public open fun partialCmp(other: Byte): Ordering? = this.partialCmp(other.toInt())

    public open fun eq(other: Short): Boolean = this.eq(other.toInt())

    public open fun partialCmp(other: Short): Ordering? = this.partialCmp(other.toInt())

    public open fun eq(other: Long): Boolean = rfromRi64Min2Max2(this).eq(other)

    public open fun partialCmp(other: Long): Ordering? = rfromRi64Min2Max2(this).partialCmp(other)

    public open fun eq(other: I128): Boolean = rfromRi128Min2Max2(this).eq(other)

    public open fun partialCmp(other: I128): Ordering? = rfromRi128Min2Max2(this).partialCmp(other)

    public override fun neg(): Ri32 =
        run {
            val value = (this.value.checkedNeg() ?: error("negating ri32 values overflowed"))
            val min1 = (this.min.checkedNeg() ?: error("negating ri32 minimums overflowed"))
            val max1 = (this.max.checkedNeg() ?: error("negating ri32 maximums overflowed"))
            Ri32(value = value, min = min1, max = max1)
        }

    public override fun add(rhs: Constant): Ri32 = this.add(Ri32.rfrom(rhs))

    public override fun addAssign(rhs: Constant) {
        this.addAssign(Ri32.rfrom(rhs))
    }

    public override fun sub(rhs: Constant): Ri32 = this.sub(Ri32.rfrom(rhs))

    public override fun subAssign(rhs: Constant) {
        this.subAssign(Ri32.rfrom(rhs))
    }

    public override fun mul(rhs: Constant): Ri32 = this.mul(Ri32.rfrom(rhs))

    public override fun mulAssign(rhs: Constant) {
        this.mulAssign(Ri32.rfrom(rhs))
    }

    public override operator fun div(rhs: Constant): Ri32 = this.div(Ri32.rfrom(rhs))

    public override fun divAssign(rhs: Constant) {
        this.divAssign(Ri32.rfrom(rhs))
    }

    public override operator fun rem(rhs: Constant): Ri32 = this.rem(Ri32.rfrom(rhs))

    public override fun remAssign(rhs: Constant) {
        this.remAssign(Ri32.rfrom(rhs))
    }

    public open fun eq(other: Constant): Boolean = (this.value == Int.from(other, min, max))

    public open fun eq(other: Int): Boolean = (this.value == other)

    public open fun cmp(other: Ri32): Ordering = kmCompareValues(this.value, other.value).let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

    public open fun partialCmp(other: Constant): Ordering? = kmPartialCompareValues(this.value, Int.from(other, min, max))?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

    public open fun partialCmp(other: Int): Ordering? = kmPartialCompareValues(this.value, other)?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> =
        when (val matchVal = this.checkedAdd(Ri32.N(0))) {
            null -> run { f.append("${this}"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            else -> {
                val value = matchVal
                run { f.append((value.get()).toString()); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            }
        }

    public open fun fmtDebug(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = this.debug().fmt(f)

    public open fun withoutBounds(): Ri64 = rfromRi64Min2Max2(this)

    public open operator fun compareTo(other: Ri32): Int = when (this.cmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; Ordering.Equal -> 0 }

    public open operator fun compareTo(other: Byte): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: Short): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: Long): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: I128): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public override operator fun plus(rhs: Constant): Ri32 = this.add(rhs)

    public override operator fun minus(rhs: Constant): Ri32 = this.sub(rhs)

    public open operator fun compareTo(other: Constant): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: Int): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public companion object {
        /**
         * These are the absolute min/max values for the integer type
         * being used.
         */
        public val PRIMITIVE_MIN: I128 = I128.fromInt(Int.MIN_VALUE)

        public val PRIMITIVE_MAX: I128 = I128.fromInt(Int.MAX_VALUE)

        /**
         * When true, this range integer has bounds precisely equivalent
         * to its underlying primitive representation.
         */
        public val IS_PRIMITIVE: Boolean = Ri32.MIN_REPR == Int.MIN_VALUE && Ri32.MAX_REPR == Int.MAX_VALUE

        /**
         * The min/max values as given by our type parameters.
         */
        public val MIN: I128 = MIN

        public val MAX: I128 = MAX

        /**
         * The number of distinct elements in this type's range.
         */
        public val LEN: I128 = run {
            check(Ri32.PRIMITIVE_MIN < Ri32.PRIMITIVE_MAX)
            MAX - MIN + I128(0x0L, 0x1uL)
        }

        /**
         * The min/max values of this type, represented in their
         * primitive form for easy comparisons with incoming values.
         */
        public val MIN_REPR: Int = run {
            check(Ri32.PRIMITIVE_MIN <= MIN && MIN <= Ri32.PRIMITIVE_MAX)
            MIN.toInt()
        }

        public val MAX_REPR: Int = run {
            check(Ri32.PRIMITIVE_MIN <= MAX && MAX <= Ri32.PRIMITIVE_MAX)
            MAX.toInt()
        }

        /**
         * The min/max values of this type as a ranged type.
         */
        public val MIN_SELF: Ri32 = Ri32.newUnchecked(Ri32.MIN_REPR, min, max)

        public val MAX_SELF: Ri32 = Ri32.newUnchecked(Ri32.MAX_REPR, min, max)

        /**
         * The min/max values of this type as a constant.
         */
        public val MIN_CONST: Constant = Constant(Ri32.MIN_REPR.toLong())

        public val MAX_CONST: Constant = Constant(Ri32.MAX_REPR.toLong())

        public fun error(what: String, given: Int, min: I128 = I128(), max: I128 = I128()): Error = Error.range(what, given, Ri32.MIN_REPR, Ri32.MAX_REPR)

        public fun new(value: Any, min: I128 = I128(), max: I128 = I128()): Ri32? {
            val value1 = (value.tryInto().ok() ?: return null)
            if (!Ri32.contains(value1, min, max)) {
                return null
            }
            return Ri32(value = value1, min = Ri32.MIN_REPR, max = Ri32.MAX_REPR)
        }

        /**
         * Like `new`, but monomorphic and works in a `const` context.
         */
        public fun newConst(value: Int, min: I128 = I128(), max: I128 = I128()): Ri32? {
            if (!Ri32.contains(value, min, max)) {
                return null
            }
            return Ri32(value = value, min = Ri32.MIN_REPR, max = Ri32.MAX_REPR)
        }

        public fun tryNew(what: String, value: Any, min: I128 = I128(), max: I128 = I128()): Result<Ri32, Error> {
            val value1 = value.into()
            val value2 = when (val tryResult = Int.tryFrom(value1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return err(Error.range(what, value1, Ri32.MIN_REPR, Ri32.MAX_REPR)) }
            return (Ri32.new(value2, min, max)?.let { Result.Ok<Ri32, Error>(it) } ?: Result.Err<Ri32, Error>(Ri32.error(what, value2, min, max)))
        }

        public fun tryNew128(what: String, value: Any, min: I128 = I128(), max: I128 = I128()): Result<Ri32, Error> {
            val value1 = value.into()
            val value2 = when (val tryResult = Int.tryFrom(value1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return err(Error.range(what, value1, Ri32.MIN_REPR, Ri32.MAX_REPR)) }
            return (Ri32.new(value2, min, max)?.let { Result.Ok<Ri32, Error>(it) } ?: Result.Err<Ri32, Error>(Ri32.error(what, value2, min, max)))
        }

        public fun constrain(value: Any, min: I128 = I128(), max: I128 = I128()): Ri32 {
            val value1 = value.into().clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)
            return Ri32.newUnchecked(value1, min, max)
        }

        public fun newUnchecked(value: Int, min: I128 = I128(), max: I128 = I128()): Ri32 =
            run {
                check(Ri32.contains(value, min, max)) { "val is not in range" }
                Ri32(value = value, min = Ri32.MIN_REPR, max = Ri32.MAX_REPR)
            }

        public fun n(min: I128 = I128(), max: I128 = I128(), value: Int): Ri32 = Ri32(value = value, min = value, max = value)

        public fun n128(min: I128 = I128(), max: I128 = I128(), value: I128): Ri32 =
            run {
                if (!(min <= value && value <= max)) {
                    error("constant out of range")
                }
                val value1 = value.toInt()
                Ri32(value = value1, min = value1, max = value1)
            }

        public fun v(min: I128 = I128(), max: I128 = I128(), value: Int, start: Int, end: Int): Ri32 = Ri32(value = value, min = start, max = end)

        public fun contains(value: Int, min: I128 = I128(), max: I128 = I128()): Boolean = Ri32.MIN_REPR <= value && value <= Ri32.MAX_REPR

        public fun vary(numbers: List<Ri32>, with: (List<Ri32>) -> Ri32, min: I128 = I128(), max: I128 = I128(), n: Int = numbers.size, min2: I128 = I128(), max2: I128 = I128()): Ri32 {
            val sliceVal = Ri32.varyMany(numbers, { numbers1 -> listOf(with(numbers1)) }, min, max, n)
            val result = sliceVal[0]
            return result
        }

        public fun varyMany(numbers: List<Ri32>, with: (List<Ri32>) -> List<Ri32>, min: I128 = I128(), max: I128 = I128(), n: Int = numbers.size, m: Int = 0, min2: I128 = I128(), max2: I128 = I128()): List<Ri32> =
            run {
                val vals = with(numbers)
                val mins = with(numbers.map({ n1 -> Ri32(value = n1.min, min = n1.min, max = n1.max) }))
                val maxs = with(numbers.map({ n1 -> Ri32(value = n1.max, min = n1.min, max = n1.max) }))
                val result = MutableList(m) { Ri32.MIN_SELF }
                val it = ((vals.zip(mins)).zip(maxs)).mapIndexed { index, item -> Pair(index, item) }
                for ((i, value, min1, max1) in it) {
                    result[i] = Ri32(value = value.value, min = min1.value, max = max1.value)
                }
                result
            }

        public fun rfrom(c: Constant, min: I128 = I128(), max: I128 = I128()): Ri32 =
            run {
                val value = when (val tryResult = Int.tryFrom(c.value())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error((c).toString() + " does not fit in " + "ri32") }
                Ri32(value = value, min = value, max = value)
            }
    }
}

public fun rfromRi32Min2Max2(r: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = Ri32(value = r.value, min = r.min, max = r.max)

public fun rfromInt(r: Ri32, min: I128 = I128(), max: I128 = I128()): Int = r.get()

public fun Int.Companion.from(r: Ri32, min: I128 = I128(), max: I128 = I128()): Int = r.get()

public fun tryRfromRi32Min2Max2(what: String, r: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri32, Error> {
    return run {
        if (!Ri32.contains(r.value)) {
            return err(Ri32.error(what, r.value))
        }
        Result.Ok<Ri32, Error>(Ri32(value = r.value, min = r.min.clamp(Ri32.MIN_REPR, Ri32.MAX_REPR), max = r.max.clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)))
    }
}

public fun rfromRi32Min2Max2(r: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = Ri32(value = r.value.toInt(), min = r.min.toInt(), max = r.max.toInt())

public fun rfromByte(r: Ri32, min: I128 = I128(), max: I128 = I128()): Byte =
    run {
        val value = when (val tryResult = Byte.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri32" + " value " + (r.value) + " does not fit in " + "ri8") }
        if (Byte.tryFrom(r.min).isErr()) {
            error("ri32" + " min value " + (r.min) + " does not fit in " + "ri8")
        }
        if (Byte.tryFrom(r.max).isErr()) {
            error("ri32" + " max value " + (r.max) + " does not fit in " + "ri8")
        }
        value
    }

public fun Byte.Companion.from(r: Ri32, min: I128 = I128(), max: I128 = I128()): Byte = Byte.rfrom(r, min, max)

public fun tryRfromRi32Min2Max2(what: String, r: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri32, Error> {
    return run {
        val value = r.value.toInt()
        if (!Ri32.contains(value)) {
            return err(Ri32.error(what, value))
        }
        Result.Ok<Ri32, Error>(Ri32(value = value, min = r.min.toInt().clamp(Ri32.MIN_REPR, Ri32.MAX_REPR), max = r.max.toInt().clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)))
    }
}

public fun Ri32.eqPartialEq(other: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = this.eq(Ri32.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.partialCmpPartialOrd(other: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = this.partialCmp(Ri32.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.add(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.add(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.addAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri32.sub(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.sub(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.subAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri32.mul(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.mul(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.mulAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri32.div(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.div(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.divAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri32.rem(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.rem(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.remAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun rfromRi32Min2Max2(r: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = Ri32(value = r.value.toInt(), min = r.min.toInt(), max = r.max.toInt())

public fun rfromShort(r: Ri32, min: I128 = I128(), max: I128 = I128()): Short =
    run {
        val value = when (val tryResult = Short.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri32" + " value " + (r.value) + " does not fit in " + "ri16") }
        if (Short.tryFrom(r.min).isErr()) {
            error("ri32" + " min value " + (r.min) + " does not fit in " + "ri16")
        }
        if (Short.tryFrom(r.max).isErr()) {
            error("ri32" + " max value " + (r.max) + " does not fit in " + "ri16")
        }
        value
    }

public fun Short.Companion.from(r: Ri32, min: I128 = I128(), max: I128 = I128()): Short = Short.rfrom(r, min, max)

public fun tryRfromRi32Min2Max2(what: String, r: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri32, Error> {
    return run {
        val value = r.value.toInt()
        if (!Ri32.contains(value)) {
            return err(Ri32.error(what, value))
        }
        Result.Ok<Ri32, Error>(Ri32(value = value, min = r.min.toInt().clamp(Ri32.MIN_REPR, Ri32.MAX_REPR), max = r.max.toInt().clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)))
    }
}

public fun Ri32.eqPartialEq(other: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = this.eq(Ri32.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.partialCmpPartialOrd(other: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = this.partialCmp(Ri32.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.add(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.add(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.addAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri32.sub(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.sub(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.subAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri32.mul(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.mul(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.mulAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri32.div(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.div(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.divAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri32.rem(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.rem(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.remAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun rfromRi32Min2Max2(r: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 =
    run {
        val value = when (val tryResult = Int.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri64" + " value " + (r.value) + " does not fit in " + "ri32") }
        val min = when (val tryResult1 = Int.tryFrom(r.min)) { is Result.Ok<*, *> -> tryResult1.okValue(); is Result.Err<*, *> -> error("ri64" + " min value " + (r.min) + " does not fit in " + "ri32") }
        val max = when (val tryResult2 = Int.tryFrom(r.max)) { is Result.Ok<*, *> -> tryResult2.okValue(); is Result.Err<*, *> -> error("ri64" + " max value " + (r.max) + " does not fit in " + "ri32") }
        Ri32(value = value, min = min, max = max)
    }

public fun rfromLong(r: Ri32, min: I128 = I128(), max: I128 = I128()): Long = r.get().toLong()

public fun Long.Companion.from(r: Ri32, min: I128 = I128(), max: I128 = I128()): Long = Long.rfrom(r, min, max)

public fun tryRfromRi32Min2Max2(what: String, r: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri32, Error> {
    return run {
        val value =
            when (val tryResult = Int.tryFrom(r.value).mapErr({
                Error.range(what, r.value, min2, max2)
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Ri32, Error>(tryResult.errValue()) }
        if (!Ri32.contains(value)) {
            return err(Ri32.error(what, value))
        }
        val min =
            Int.tryFrom(r.min).unwrapOrElse({
                if ((I128.fromLong(r.min)) < min2) {
                    Ri32.MIN_REPR
                } else {
                    check(I128.fromLong(r.min) > max2)
                    Ri32.MAX_REPR
                }
            })
        val max =
            Int.tryFrom(r.max).unwrapOrElse({
                if ((I128.fromLong(r.max)) < min2) {
                    Ri32.MIN_REPR
                } else {
                    check(I128.fromLong(r.max) > max2)
                    Ri32.MAX_REPR
                }
            })
        Result.Ok<Ri32, Error>(Ri32(value = value, min = min.clamp(Ri32.MIN_REPR, Ri32.MAX_REPR), max = max.clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)))
    }
}

public fun Ri32.eq(other: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = rfromRi64Min2Max2(this).eq(other, min1, max1, min2, max2)

public fun Ri32.partialCmp(other: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = rfromRi64Min2Max2(this).partialCmp(other, min1, max1, min2, max2)

public fun Ri32.add(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.add(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.addAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri32.sub(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.sub(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.subAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri32.mul(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.mul(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.mulAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri32.div(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.div(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.divAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri32.rem(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.rem(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.remAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun rfromRi32Min2Max2(r: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 =
    run {
        val value = when (val tryResult = Int.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri128" + " value " + (r.value) + " does not fit in " + "ri32") }
        val min = when (val tryResult1 = Int.tryFrom(r.min)) { is Result.Ok<*, *> -> tryResult1.okValue(); is Result.Err<*, *> -> error("ri128" + " min value " + (r.min) + " does not fit in " + "ri32") }
        val max = when (val tryResult2 = Int.tryFrom(r.max)) { is Result.Ok<*, *> -> tryResult2.okValue(); is Result.Err<*, *> -> error("ri128" + " max value " + (r.max) + " does not fit in " + "ri32") }
        Ri32(value = value, min = min, max = max)
    }

public fun rfromI128(r: Ri32, min: I128 = I128(), max: I128 = I128()): I128 = I128.from(r.get(), min, max)

public fun I128.Companion.from(r: Ri32, min: I128 = I128(), max: I128 = I128()): I128 = I128.rfrom(r, min, max)

public fun tryRfromRi32Min2Max2(what: String, r: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri32, Error> {
    return run {
        val value =
            when (val tryResult = Int.tryFrom(r.value).mapErr({
                Error.range(what, r.value, min2, max2)
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Ri32, Error>(tryResult.errValue()) }
        if (!Ri32.contains(value)) {
            return err(Ri32.error(what, value))
        }
        val min =
            Int.tryFrom(r.min).unwrapOrElse({
                if ((r.min) < min2) {
                    Ri32.MIN_REPR
                } else {
                    check(r.min > max2)
                    Ri32.MAX_REPR
                }
            })
        val max =
            Int.tryFrom(r.max).unwrapOrElse({
                if ((r.max) < min2) {
                    Ri32.MIN_REPR
                } else {
                    check(r.max > max2)
                    Ri32.MAX_REPR
                }
            })
        Result.Ok<Ri32, Error>(Ri32(value = value, min = min.clamp(Ri32.MIN_REPR, Ri32.MAX_REPR), max = max.clamp(Ri32.MIN_REPR, Ri32.MAX_REPR)))
    }
}

public fun Ri32.eq(other: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = rfromRi128Min2Max2(this).eq(other, min1, max1, min2, max2)

public fun Ri32.partialCmp(other: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = rfromRi128Min2Max2(this).partialCmp(other, min1, max1, min2, max2)

public fun Ri32.add(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.add(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.addAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri32.sub(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.sub(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.subAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri32.mul(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.mul(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.mulAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri32.div(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.div(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.divAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri32.rem(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 = this.rem(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri32.remAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri32.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri32.add(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 =
    run {
        val value = (this.value.checkedAdd(rhs.value) ?: error("adding ri32 values overflowed"))
        val min = (this.min.checkedAdd(rhs.min) ?: error("adding ri32 minimums overflowed"))
        val max = (this.max.checkedAdd(rhs.max) ?: error("adding ri32 maximums overflowed"))
        Ri32(value = value, min = min, max = max)
    }

public fun Ri32.addAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.add(rhs, min1, max1, min2, max2)
}

public fun Ri32.sub(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 =
    run {
        val value = (this.value.checkedSub(rhs.value) ?: error("subtracting ri32 values overflowed"))
        val min = (this.min.checkedSub(rhs.min) ?: error("subtracting ri32 minimums overflowed"))
        val max = (this.max.checkedSub(rhs.max) ?: error("subtracting ri32 maximums overflowed"))
        Ri32(value = value, min = min, max = max)
    }

public fun Ri32.subAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.sub(rhs, min1, max1, min2, max2)
}

public fun Ri32.mul(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 =
    run {
        val value = (this.value.checkedMul(rhs.value) ?: error("multiplying ri32 values overflowed"))
        val min = (this.min.checkedMul(rhs.min) ?: error("multiplying ri32 minimums overflowed"))
        val max = (this.max.checkedMul(rhs.max) ?: error("multiplying ri32 maximums overflowed"))
        Ri32(value = value, min = min, max = max)
    }

public fun Ri32.mulAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.mul(rhs, min1, max1, min2, max2)
}

public fun Ri32.div(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 =
    run {
        val value = (this.value.checkedDivEuclid(rhs.value) ?: error("dividing ri32 values overflowed"))
        val min = (this.min.checkedDivEuclid(rhs.min) ?: error("dividing ri32 minimums overflowed"))
        val max = (this.max.checkedDivEuclid(rhs.max) ?: error("dividing ri32 maximums overflowed"))
        Ri32(value = value, min = min, max = max)
    }

public fun Ri32.divAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.div(rhs, min1, max1, min2, max2)
}

public fun Ri32.rem(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri32 =
    run {
        val value = (this.value.checkedRemEuclid(rhs.value) ?: error("modulo ri32 values overflowed"))
        val min = (this.min.checkedRemEuclid(rhs.min) ?: error("modulo ri32 minimums overflowed"))
        val max = (this.max.checkedRemEuclid(rhs.max) ?: error("modulo ri32 maximums overflowed"))
        Ri32(value = value, min = min, max = max)
    }

public fun Ri32.remAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.rem(rhs, min1, max1, min2, max2)
}

public fun Constant.add(rhs: Ri32, min: I128 = I128(), max: I128 = I128()): Ri32 = rfromRi32Min2Max2(this).add(rhs)

public fun Constant.sub(rhs: Ri32, min: I128 = I128(), max: I128 = I128()): Ri32 = rfromRi32Min2Max2(this).sub(rhs)

public fun Constant.mul(rhs: Ri32, min: I128 = I128(), max: I128 = I128()): Ri32 = rfromRi32Min2Max2(this).mul(rhs)

public fun Constant.div(rhs: Ri32, min: I128 = I128(), max: I128 = I128()): Ri32 = rfromRi32Min2Max2(this).div(rhs)

public fun Constant.rem(rhs: Ri32, min: I128 = I128(), max: I128 = I128()): Ri32 = rfromRi32Min2Max2(this).rem(rhs)

public fun Ri32.eq(other: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = (this.value == other.value)

public fun Constant.eq(other: Ri32, min: I128 = I128(), max: I128 = I128()): Boolean = (Int.from(this, min, max) == other.value)

public fun Int.eqPartialEq(other: Ri32, min: I128 = I128(), max: I128 = I128()): Boolean = (this == other.value)

public fun Ri32.partialCmp(other: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = kmPartialCompareValues(this.value, other.value)?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

public fun Constant.partialCmp(other: Ri32, min: I128 = I128(), max: I128 = I128()): Ordering? = kmPartialCompareValues(Int.from(this, min, max), other.value)?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

public fun Int.partialCmpPartialOrd(other: Ri32, min: I128 = I128(), max: I128 = I128()): Ordering? = kmPartialCompareValues(this, other.value)?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

public open class Ri64(
    /**
     * The actual value of the integer.
     *
     * Callers should not access this directly. There are some very
     * rare cases where algorithms are too difficult to express on
     * ranged integers, and it's useful to be able to reach inside and
     * access the raw value directly. (For example, the conversions
     * between Unix epoch day and Gregorian date.)
     */
    public var value: Long,
    /**
     * The minimum possible value computed so far.
     *
     * This value is only present when `debugAssertions` are enabled.
     * In that case, it is used to ensure the minimum possible value
     * when the integer is actually observed (or converted) is still
     * within the legal range.
     *
     * Callers should not access this directly. There are some very
     * rare cases where algorithms are too difficult to express on
     * ranged integers, and it's useful to be able to reach inside and
     * access the raw value directly. (For example, the conversions
     * between Unix epoch day and Gregorian date.)
     */
    internal var min: Long,
    /**
     * The maximum possible value computed so far.
     *
     * This value is only present when `debugAssertions` are enabled.
     * In that case, it is used to ensure the maximum possible value
     * when the integer is actually observed (or converted) is still
     * within the legal range.
     *
     * Callers should not access this directly. There are some very
     * rare cases where algorithms are too difficult to express on
     * ranged integers, and it's useful to be able to reach inside and
     * access the raw value directly. (For example, the conversions
     * between Unix epoch day and Gregorian date.)
     */
    internal var max: Long,
) : RFrom<Constant, Ri64>, Neg<Ri64>, Add<Constant, Ri64>, AddAssign<Constant>, Sub<Constant, Ri64>, SubAssign<Constant>, Mul<Constant, Ri64>, MulAssign<Constant>, Div<Constant, Ri64>, DivAssign<Constant>, Rem<Constant, Ri64>, RemAssign<Constant> {
    public open fun clone(): Ri64 = Ri64(value, min, max)

    public open fun get(): Long =
        run {
            check(Ri64.contains(this.value, min, max)) { "ri64 val ${this.value} is not in range $min..=$max" }
            check(Ri64.contains(this.min, min, max)) { "ri64 min ${this.min} is not in range $min..=$max" }
            check(Ri64.contains(this.max, min, max)) { "ri64 max ${this.max} is not in range $min..=$max" }
            this.value
        }

    /**
     * Returns the underlying value without checking whether it's
     * in bounds or not.
     *
     * This should generally be avoided as it circumvents the
     * protections of this type. It is sometimes useful in cases
     * where the bounds are known not to matter. For example, in
     * producing an error message for checked arithmetic. It's also
     * good to use this in `Debug` impls for higher level types,
     * otherwise printing the debug representation of a type will fail
     * if a ranged integer is out of bounds. (And this is annoying.)
     */
    public open fun getUnchecked(): Long = this.value

    /**
     * Turns this integer into an error.
     *
     * This is useful because it will use the integer's value even if
     * it falls outside of the bounds of this type.
     *
     * Callers can also use this routine to set custom context
     * dependent bounds. For example, when the day of the month is out
     * of bounds. The maximum value can vary based on the month (and
     * year).
     */
    public open fun toErrorWithBounds(what: String, min: Any, max: Any): Error = Error.range(what, this.getUnchecked(), min.into(), max.into())

    public open fun abs(): Ri64 =
        run {
            val value = (this.value.checkedAbs() ?: error("absolute value of ri64 value overflowed"))
            val min1 = (this.min.checkedAbs() ?: error("absolute value of ri64 minimum overflowed"))
            val max1 = (this.max.checkedAbs() ?: error("absolute value of ri64 maximum overflowed"))
            Ri64(value = value, min = min1, max = max1)
        }

    public open fun signum(): Ri64 =
        run {
            val value = this.value.signum()
            val min1 = this.min.signum()
            val max1 = this.max.signum()
            Ri64(value = value, min = min1, max = max1)
        }

    public open fun min(other: RInto<Ri64>): Ri64 {
        val other1 = other.rinto()
        return run {
            val value = this.value.min(other1.value.toLong())
            val min1 = this.value.min(other1.min.toLong())
            val max1 = this.max.min(other1.max.toLong())
            Ri64(value = value, min = min1, max = max1)
        }
    }

    public open fun max(other: RInto<Ri64>): Ri64 {
        val other1 = other.rinto()
        return run {
            val value = this.value.max(other1.value.toLong())
            val min1 = this.value.max(other1.min.toLong())
            val max1 = this.max.max(other1.max.toLong())
            Ri64(value = value, min = min1, max = max1)
        }
    }

    public open fun clamp(min: RInto<Ri64>, max: RInto<Ri64>): Ri64 = this.min(max).max(min)

    public open fun divCeil(rhs: RInto<Ri64>): Ri64 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedDiv(rhs1.value.toLong()) ?: error("dividing(ceil) ri64 values overflowed"))
            val min1 = (this.min.checkedDiv(rhs1.min.toLong()) ?: error("dividing(ceil) ri64 minimums overflowed"))
            val max1 = (this.max.checkedDiv(rhs1.max.toLong()) ?: error("dividing(ceil) ri64 maximums overflowed"))
            Ri64(value = value, min = min1, max = max1)
        }
    }

    public open fun divFloor(rhs: RInto<Ri64>): Ri64 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedDivEuclid(rhs1.value.toLong()) ?: error("dividing(ceil) ri64 values overflowed"))
            val min1 = (this.min.checkedDivEuclid(rhs1.min.toLong()) ?: error("dividing(ceil) ri64 minimums overflowed"))
            val max1 = (this.max.checkedDivEuclid(rhs1.max.toLong()) ?: error("dividing(ceil) ri64 maximums overflowed"))
            Ri64(value = value, min = min1, max = max1)
        }
    }

    public open fun remCeil(rhs: RInto<Ri64>): Ri64 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedRem(rhs1.value.toLong()) ?: error("modulo(ceil) ri64 values overflowed"))
            val min1 = (this.min.checkedRem(rhs1.min.toLong()) ?: error("modulo(ceil) ri64 minimums overflowed"))
            val max1 = (this.max.checkedRem(rhs1.max.toLong()) ?: error("modulo(ceil) ri64 maximums overflowed"))
            Ri64(value = value, min = min1, max = max1)
        }
    }

    public open fun remFloor(rhs: RInto<Ri64>): Ri64 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedRemEuclid(rhs1.value.toLong()) ?: error("modulo(ceil) ri64 values overflowed"))
            val min1 = (this.min.checkedRemEuclid(rhs1.min.toLong()) ?: error("modulo(ceil) ri64 minimums overflowed"))
            val max1 = (this.max.checkedRemEuclid(rhs1.max.toLong()) ?: error("modulo(ceil) ri64 maximums overflowed"))
            Ri64(value = value, min = min1, max = max1)
        }
    }

    public open fun tryCheckedAdd(what: String, rhs: RInto<Ri64>): Result<Ri64, Error> {
        val rhs1 = rhs.rinto()
        return (this.checkedAdd(rhs1)?.let { Result.Ok<Ri64, Error>(it) } ?: Result.Err<Ri64, Error>(Ri64.error(what, rhs1.getUnchecked(), min, max)))
    }

    public open fun tryCheckedSub(what: String, rhs: RInto<Ri64>): Result<Ri64, Error> {
        val rhs1 = rhs.rinto()
        return (this.checkedSub(rhs1)?.let { Result.Ok<Ri64, Error>(it) } ?: Result.Err<Ri64, Error>(Ri64.error(what, rhs1.getUnchecked(), min, max)))
    }

    public open fun tryCheckedMul(what: String, rhs: RInto<Ri64>): Result<Ri64, Error> {
        val rhs1 = rhs.rinto()
        return (this.checkedMul(rhs1)?.let { Result.Ok<Ri64, Error>(it) } ?: Result.Err<Ri64, Error>(Ri64.error(what, rhs1.getUnchecked(), min, max)))
    }

    public open fun checkedAdd(rhs: RInto<Ri64>): Ri64? {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedAdd(rhs1.value.toLong()) ?: return null)
            if (!Ri64.contains(value, min, max)) {
                return null
            }
            val min1 = this.min.saturatingAdd(rhs1.min.toLong()).clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)
            val max1 = this.max.saturatingAdd(rhs1.max.toLong()).clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)
            Ri64(value = value, min = min1, max = max1)
        }
    }

    public open fun checkedSub(rhs: RInto<Ri64>): Ri64? {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedSub(rhs1.value.toLong()) ?: return null)
            if (!Ri64.contains(value, min, max)) {
                return null
            }
            val min1 = this.min.saturatingSub(rhs1.min.toLong()).clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)
            val max1 = this.max.saturatingSub(rhs1.max.toLong()).clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)
            Ri64(value = value, min = min1, max = max1)
        }
    }

    public open fun checkedMul(rhs: RInto<Ri64>): Ri64? {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedMul(rhs1.value.toLong()) ?: return null)
            if (!Ri64.contains(value, min, max)) {
                return null
            }
            val min1 = this.min.saturatingMul(rhs1.min.toLong()).clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)
            val max1 = this.max.saturatingMul(rhs1.max.toLong()).clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)
            Ri64(value = value, min = min1, max = max1)
        }
    }

    public open fun wrappingAdd(rhs: RInto<Ri64>): Ri64 {
        val rhs1 = rhs.rinto()
        return if (Ri64.IS_PRIMITIVE) {
            val value = this.value.wrappingAdd(rhs1.value.toLong())
            val min1 = this.min.wrappingAdd(rhs1.min.toLong())
            val max1 = this.max.wrappingAdd(rhs1.max.toLong())
            Ri64(value = value, min = min1, max = max1)
        } else {
            error("wrapping arithmetic for non-primitive ranged integers is not implemented yet")
        }
    }

    public open fun wrappingSub(rhs: RInto<Ri64>): Ri64 {
        val rhs1 = rhs.rinto()
        return if (Ri64.IS_PRIMITIVE) {
            val value = this.value.wrappingSub(rhs1.value.toLong())
            val min1 = this.min.wrappingSub(rhs1.min.toLong())
            val max1 = this.max.wrappingSub(rhs1.max.toLong())
            Ri64(value = value, min = min1, max = max1)
        } else {
            error("wrapping arithmetic for non-primitive ranged integers is not implemented yet")
        }
    }

    public open fun wrappingMul(rhs: RInto<Ri64>): Ri64 {
        val rhs1 = rhs.rinto()
        return if (Ri64.IS_PRIMITIVE) {
            val value = this.value.wrappingMul(rhs1.value.toLong())
            val min1 = this.min.wrappingMul(rhs1.min.toLong())
            val max1 = this.max.wrappingMul(rhs1.max.toLong())
            Ri64(value = value, min = min1, max = max1)
        } else {
            error("wrapping arithmetic for non-primitive ranged integers is not implemented yet")
        }
    }

    public open fun saturatingAdd(rhs: RInto<Ri64>): Ri64 {
        val rhs1 = rhs.rinto()
        return run {
            val value = this.value.saturatingAdd(rhs1.value.toLong()).clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)
            val min1 = this.min.saturatingAdd(rhs1.value.toLong()).clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)
            val max1 = this.max.saturatingAdd(rhs1.value.toLong()).clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)
            Ri64(value = value, min = min1, max = max1)
        }
    }

    public open fun saturatingSub(rhs: RInto<Ri64>): Ri64 {
        val rhs1 = rhs.rinto()
        return run {
            val value = this.value.saturatingSub(rhs1.value.toLong()).clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)
            val min1 = this.min.saturatingSub(rhs1.value.toLong()).clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)
            val max1 = this.max.saturatingSub(rhs1.value.toLong()).clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)
            Ri64(value = value, min = min1, max = max1)
        }
    }

    public open fun saturatingMul(rhs: RInto<Ri64>): Ri64 {
        val rhs1 = rhs.rinto()
        return run {
            val value = this.value.saturatingMul(rhs1.value.toLong()).clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)
            val min1 = this.min.saturatingMul(rhs1.value.toLong()).clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)
            val max1 = this.max.saturatingMul(rhs1.value.toLong()).clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)
            Ri64(value = value, min = min1, max = max1)
        }
    }

    public open fun debug(): RangedDebug = RangedDebug(rint = this.rinto())

    public override fun rfrom(value: Constant): Ri64 = Companion.rfrom(value)

    public open fun eq(other: Byte): Boolean = this.eq(other.toLong())

    public open fun partialCmp(other: Byte): Ordering? = this.partialCmp(other.toLong())

    public open fun eq(other: Short): Boolean = this.eq(other.toLong())

    public open fun partialCmp(other: Short): Ordering? = this.partialCmp(other.toLong())

    public open fun eq(other: Int): Boolean = this.eq(other.toLong())

    public open fun partialCmp(other: Int): Ordering? = this.partialCmp(other.toLong())

    public open fun eq(other: I128): Boolean = rfromRi128Min2Max2(this).eq(other)

    public open fun partialCmp(other: I128): Ordering? = rfromRi128Min2Max2(this).partialCmp(other)

    public override fun neg(): Ri64 =
        run {
            val value = (this.value.checkedNeg() ?: error("negating ri64 values overflowed"))
            val min1 = (this.min.checkedNeg() ?: error("negating ri64 minimums overflowed"))
            val max1 = (this.max.checkedNeg() ?: error("negating ri64 maximums overflowed"))
            Ri64(value = value, min = min1, max = max1)
        }

    public override fun add(rhs: Constant): Ri64 = this.add(Ri64.rfrom(rhs))

    public override fun addAssign(rhs: Constant) {
        this.addAssign(Ri64.rfrom(rhs))
    }

    public override fun sub(rhs: Constant): Ri64 = this.sub(Ri64.rfrom(rhs))

    public override fun subAssign(rhs: Constant) {
        this.subAssign(Ri64.rfrom(rhs))
    }

    public override fun mul(rhs: Constant): Ri64 = this.mul(Ri64.rfrom(rhs))

    public override fun mulAssign(rhs: Constant) {
        this.mulAssign(Ri64.rfrom(rhs))
    }

    public override operator fun div(rhs: Constant): Ri64 = this.div(Ri64.rfrom(rhs))

    public override fun divAssign(rhs: Constant) {
        this.divAssign(Ri64.rfrom(rhs))
    }

    public override operator fun rem(rhs: Constant): Ri64 = this.rem(Ri64.rfrom(rhs))

    public override fun remAssign(rhs: Constant) {
        this.remAssign(Ri64.rfrom(rhs))
    }

    public open fun eq(other: Constant): Boolean = (this.value == Long.from(other, min, max))

    public open fun eq(other: Long): Boolean = (this.value == other)

    public open fun cmp(other: Ri64): Ordering = kmCompareValues(this.value, other.value).let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

    public open fun partialCmp(other: Constant): Ordering? = kmPartialCompareValues(this.value, Long.from(other, min, max))?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

    public open fun partialCmp(other: Long): Ordering? = kmPartialCompareValues(this.value, other)?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> =
        when (val matchVal = this.checkedAdd(Ri64.N(0))) {
            null -> run { f.append("${this}"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            else -> {
                val value = matchVal
                run { f.append((value.get()).toString()); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            }
        }

    public open fun fmtDebug(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = this.debug().fmt(f)

    public open fun withoutBounds(): Ri64 = rfromRi64Min2Max2(this)

    public open operator fun compareTo(other: Ri64): Int = when (this.cmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; Ordering.Equal -> 0 }

    public open operator fun compareTo(other: Byte): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: Short): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: Int): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: I128): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public override operator fun plus(rhs: Constant): Ri64 = this.add(rhs)

    public override operator fun minus(rhs: Constant): Ri64 = this.sub(rhs)

    public open operator fun compareTo(other: Constant): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: Long): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public companion object {
        /**
         * These are the absolute min/max values for the integer type
         * being used.
         */
        public val PRIMITIVE_MIN: I128 = I128.fromLong(Long.MIN_VALUE)

        public val PRIMITIVE_MAX: I128 = I128.fromLong(Long.MAX_VALUE)

        /**
         * When true, this range integer has bounds precisely equivalent
         * to its underlying primitive representation.
         */
        public val IS_PRIMITIVE: Boolean = Ri64.MIN_REPR == Long.MIN_VALUE && Ri64.MAX_REPR == Long.MAX_VALUE

        /**
         * The min/max values as given by our type parameters.
         */
        public val MIN: I128 = MIN

        public val MAX: I128 = MAX

        /**
         * The number of distinct elements in this type's range.
         */
        public val LEN: I128 = run {
            check(Ri64.PRIMITIVE_MIN < Ri64.PRIMITIVE_MAX)
            MAX - MIN + I128(0x0L, 0x1uL)
        }

        /**
         * The min/max values of this type, represented in their
         * primitive form for easy comparisons with incoming values.
         */
        public val MIN_REPR: Long = run {
            check(Ri64.PRIMITIVE_MIN <= MIN && MIN <= Ri64.PRIMITIVE_MAX)
            MIN.toLong()
        }

        public val MAX_REPR: Long = run {
            check(Ri64.PRIMITIVE_MIN <= MAX && MAX <= Ri64.PRIMITIVE_MAX)
            MAX.toLong()
        }

        /**
         * The min/max values of this type as a ranged type.
         */
        public val MIN_SELF: Ri64 = Ri64.newUnchecked(Ri64.MIN_REPR, min, max)

        public val MAX_SELF: Ri64 = Ri64.newUnchecked(Ri64.MAX_REPR, min, max)

        /**
         * The min/max values of this type as a constant.
         */
        public val MIN_CONST: Constant = Constant(Ri64.MIN_REPR)

        public val MAX_CONST: Constant = Constant(Ri64.MAX_REPR)

        public fun error(what: String, given: Long, min: I128 = I128(), max: I128 = I128()): Error = Error.range(what, given, Ri64.MIN_REPR, Ri64.MAX_REPR)

        public fun new(value: Any, min: I128 = I128(), max: I128 = I128()): Ri64? {
            val value1 = (value.tryInto().ok() ?: return null)
            if (!Ri64.contains(value1, min, max)) {
                return null
            }
            return Ri64(value = value1, min = Ri64.MIN_REPR, max = Ri64.MAX_REPR)
        }

        /**
         * Like `new`, but monomorphic and works in a `const` context.
         */
        public fun newConst(value: Long, min: I128 = I128(), max: I128 = I128()): Ri64? {
            if (!Ri64.contains(value, min, max)) {
                return null
            }
            return Ri64(value = value, min = Ri64.MIN_REPR, max = Ri64.MAX_REPR)
        }

        public fun tryNew(what: String, value: Any, min: I128 = I128(), max: I128 = I128()): Result<Ri64, Error> {
            val value1 = value.into()
            val value2 = when (val tryResult = Long.tryFrom(value1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return err(Error.range(what, value1, Ri64.MIN_REPR, Ri64.MAX_REPR)) }
            return (Ri64.new(value2, min, max)?.let { Result.Ok<Ri64, Error>(it) } ?: Result.Err<Ri64, Error>(Ri64.error(what, value2, min, max)))
        }

        public fun tryNew128(what: String, value: Any, min: I128 = I128(), max: I128 = I128()): Result<Ri64, Error> {
            val value1 = value.into()
            val value2 = when (val tryResult = Long.tryFrom(value1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return err(Error.range(what, value1, Ri64.MIN_REPR, Ri64.MAX_REPR)) }
            return (Ri64.new(value2, min, max)?.let { Result.Ok<Ri64, Error>(it) } ?: Result.Err<Ri64, Error>(Ri64.error(what, value2, min, max)))
        }

        public fun constrain(value: Any, min: I128 = I128(), max: I128 = I128()): Ri64 {
            val value1 = value.into().clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)
            return Ri64.newUnchecked(value1, min, max)
        }

        public fun newUnchecked(value: Long, min: I128 = I128(), max: I128 = I128()): Ri64 =
            run {
                check(Ri64.contains(value, min, max)) { "val is not in range" }
                Ri64(value = value, min = Ri64.MIN_REPR, max = Ri64.MAX_REPR)
            }

        public fun n(min: I128 = I128(), max: I128 = I128(), value: Long): Ri64 = Ri64(value = value, min = value, max = value)

        public fun n128(min: I128 = I128(), max: I128 = I128(), value: I128): Ri64 =
            run {
                if (!(min <= value && value <= max)) {
                    error("constant out of range")
                }
                val value1 = value.toLong()
                Ri64(value = value1, min = value1, max = value1)
            }

        public fun v(min: I128 = I128(), max: I128 = I128(), value: Long, start: Long, end: Long): Ri64 = Ri64(value = value, min = start, max = end)

        public fun contains(value: Long, min: I128 = I128(), max: I128 = I128()): Boolean = Ri64.MIN_REPR <= value && value <= Ri64.MAX_REPR

        public fun vary(numbers: List<Ri64>, with: (List<Ri64>) -> Ri64, min: I128 = I128(), max: I128 = I128(), n: Int = numbers.size, min2: I128 = I128(), max2: I128 = I128()): Ri64 {
            val sliceVal = Ri64.varyMany(numbers, { numbers1 -> listOf(with(numbers1)) }, min, max, n)
            val result = sliceVal[0]
            return result
        }

        public fun varyMany(numbers: List<Ri64>, with: (List<Ri64>) -> List<Ri64>, min: I128 = I128(), max: I128 = I128(), n: Int = numbers.size, m: Int = 0, min2: I128 = I128(), max2: I128 = I128()): List<Ri64> =
            run {
                val vals = with(numbers)
                val mins = with(numbers.map({ n1 -> Ri64(value = n1.min, min = n1.min, max = n1.max) }))
                val maxs = with(numbers.map({ n1 -> Ri64(value = n1.max, min = n1.min, max = n1.max) }))
                val result = MutableList(m) { Ri64.MIN_SELF }
                val it = ((vals.zip(mins)).zip(maxs)).mapIndexed { index, item -> Pair(index, item) }
                for ((i, value, min1, max1) in it) {
                    result[i] = Ri64(value = value.value, min = min1.value, max = max1.value)
                }
                result
            }

        public fun rfrom(c: Constant, min: I128 = I128(), max: I128 = I128()): Ri64 =
            run {
                val value = when (val tryResult = Result.Ok<Long, Nothing>(c.value())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error((c).toString() + " does not fit in " + "ri64") }
                Ri64(value = value, min = value, max = value)
            }
    }
}

public fun rfromRi64Min2Max2(r: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = Ri64(value = r.value, min = r.min, max = r.max)

public fun rfromLong(r: Ri64, min: I128 = I128(), max: I128 = I128()): Long = r.get()

public fun Long.Companion.from(r: Ri64, min: I128 = I128(), max: I128 = I128()): Long = r.get()

public fun tryRfromRi64Min2Max2(what: String, r: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri64, Error> {
    return run {
        if (!Ri64.contains(r.value)) {
            return err(Ri64.error(what, r.value))
        }
        Result.Ok<Ri64, Error>(Ri64(value = r.value, min = r.min.clamp(Ri64.MIN_REPR, Ri64.MAX_REPR), max = r.max.clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)))
    }
}

public fun rfromRi64Min2Max2(r: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = Ri64(value = r.value.toLong(), min = r.min.toLong(), max = r.max.toLong())

public fun rfromByte(r: Ri64, min: I128 = I128(), max: I128 = I128()): Byte =
    run {
        val value = when (val tryResult = Byte.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri64" + " value " + (r.value) + " does not fit in " + "ri8") }
        if (Byte.tryFrom(r.min).isErr()) {
            error("ri64" + " min value " + (r.min) + " does not fit in " + "ri8")
        }
        if (Byte.tryFrom(r.max).isErr()) {
            error("ri64" + " max value " + (r.max) + " does not fit in " + "ri8")
        }
        value
    }

public fun Byte.Companion.from(r: Ri64, min: I128 = I128(), max: I128 = I128()): Byte = Byte.rfrom(r, min, max)

public fun tryRfromRi64Min2Max2(what: String, r: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri64, Error> {
    return run {
        val value = r.value.toLong()
        if (!Ri64.contains(value)) {
            return err(Ri64.error(what, value))
        }
        Result.Ok<Ri64, Error>(Ri64(value = value, min = r.min.toLong().clamp(Ri64.MIN_REPR, Ri64.MAX_REPR), max = r.max.toLong().clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)))
    }
}

public fun Ri64.eqPartialEq(other: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = this.eq(Ri64.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.partialCmpPartialOrd(other: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = this.partialCmp(Ri64.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.add(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.add(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.addAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri64.sub(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.sub(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.subAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri64.mul(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.mul(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.mulAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri64.div(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.div(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.divAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri64.rem(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.rem(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.remAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun rfromRi64Min2Max2(r: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = Ri64(value = r.value.toLong(), min = r.min.toLong(), max = r.max.toLong())

public fun rfromShort(r: Ri64, min: I128 = I128(), max: I128 = I128()): Short =
    run {
        val value = when (val tryResult = Short.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri64" + " value " + (r.value) + " does not fit in " + "ri16") }
        if (Short.tryFrom(r.min).isErr()) {
            error("ri64" + " min value " + (r.min) + " does not fit in " + "ri16")
        }
        if (Short.tryFrom(r.max).isErr()) {
            error("ri64" + " max value " + (r.max) + " does not fit in " + "ri16")
        }
        value
    }

public fun Short.Companion.from(r: Ri64, min: I128 = I128(), max: I128 = I128()): Short = Short.rfrom(r, min, max)

public fun tryRfromRi64Min2Max2(what: String, r: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri64, Error> {
    return run {
        val value = r.value.toLong()
        if (!Ri64.contains(value)) {
            return err(Ri64.error(what, value))
        }
        Result.Ok<Ri64, Error>(Ri64(value = value, min = r.min.toLong().clamp(Ri64.MIN_REPR, Ri64.MAX_REPR), max = r.max.toLong().clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)))
    }
}

public fun Ri64.eqPartialEq(other: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = this.eq(Ri64.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.partialCmpPartialOrd(other: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = this.partialCmp(Ri64.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.add(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.add(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.addAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri64.sub(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.sub(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.subAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri64.mul(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.mul(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.mulAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri64.div(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.div(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.divAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri64.rem(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.rem(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.remAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun rfromRi64Min2Max2(r: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = Ri64(value = r.value.toLong(), min = r.min.toLong(), max = r.max.toLong())

public fun rfromInt(r: Ri64, min: I128 = I128(), max: I128 = I128()): Int =
    run {
        val value = when (val tryResult = Int.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri64" + " value " + (r.value) + " does not fit in " + "ri32") }
        if (Int.tryFrom(r.min).isErr()) {
            error("ri64" + " min value " + (r.min) + " does not fit in " + "ri32")
        }
        if (Int.tryFrom(r.max).isErr()) {
            error("ri64" + " max value " + (r.max) + " does not fit in " + "ri32")
        }
        value
    }

public fun Int.Companion.from(r: Ri64, min: I128 = I128(), max: I128 = I128()): Int = Int.rfrom(r, min, max)

public fun tryRfromRi64Min2Max2(what: String, r: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri64, Error> {
    return run {
        val value = r.value.toLong()
        if (!Ri64.contains(value)) {
            return err(Ri64.error(what, value))
        }
        Result.Ok<Ri64, Error>(Ri64(value = value, min = r.min.toLong().clamp(Ri64.MIN_REPR, Ri64.MAX_REPR), max = r.max.toLong().clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)))
    }
}

public fun Ri64.eqPartialEq(other: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = this.eq(Ri64.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.partialCmpPartialOrd(other: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = this.partialCmp(Ri64.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.add(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.add(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.addAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri64.sub(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.sub(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.subAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri64.mul(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.mul(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.mulAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri64.div(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.div(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.divAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri64.rem(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.rem(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.remAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun rfromRi64Min2Max2(r: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 =
    run {
        val value = when (val tryResult = Long.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri128" + " value " + (r.value) + " does not fit in " + "ri64") }
        val min = when (val tryResult1 = Long.tryFrom(r.min)) { is Result.Ok<*, *> -> tryResult1.okValue(); is Result.Err<*, *> -> error("ri128" + " min value " + (r.min) + " does not fit in " + "ri64") }
        val max = when (val tryResult2 = Long.tryFrom(r.max)) { is Result.Ok<*, *> -> tryResult2.okValue(); is Result.Err<*, *> -> error("ri128" + " max value " + (r.max) + " does not fit in " + "ri64") }
        Ri64(value = value, min = min, max = max)
    }

public fun rfromI128(r: Ri64, min: I128 = I128(), max: I128 = I128()): I128 = I128.from(r.get(), min, max)

public fun I128.Companion.from(r: Ri64, min: I128 = I128(), max: I128 = I128()): I128 = I128.rfrom(r, min, max)

public fun tryRfromRi64Min2Max2(what: String, r: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri64, Error> {
    return run {
        val value =
            when (val tryResult = Long.tryFrom(r.value).mapErr({
                Error.range(what, r.value, min2, max2)
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Ri64, Error>(tryResult.errValue()) }
        if (!Ri64.contains(value)) {
            return err(Ri64.error(what, value))
        }
        val min =
            Long.tryFrom(r.min).unwrapOrElse({
                if ((r.min) < min2) {
                    Ri64.MIN_REPR
                } else {
                    check(r.min > max2)
                    Ri64.MAX_REPR
                }
            })
        val max =
            Long.tryFrom(r.max).unwrapOrElse({
                if ((r.max) < min2) {
                    Ri64.MIN_REPR
                } else {
                    check(r.max > max2)
                    Ri64.MAX_REPR
                }
            })
        Result.Ok<Ri64, Error>(Ri64(value = value, min = min.clamp(Ri64.MIN_REPR, Ri64.MAX_REPR), max = max.clamp(Ri64.MIN_REPR, Ri64.MAX_REPR)))
    }
}

public fun Ri64.eq(other: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = rfromRi128Min2Max2(this).eq(other, min1, max1, min2, max2)

public fun Ri64.partialCmp(other: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = rfromRi128Min2Max2(this).partialCmp(other, min1, max1, min2, max2)

public fun Ri64.add(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.add(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.addAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri64.sub(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.sub(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.subAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri64.mul(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.mul(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.mulAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri64.div(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.div(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.divAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri64.rem(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 = this.rem(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri64.remAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri64.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri64.add(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 =
    run {
        val value = (this.value.checkedAdd(rhs.value) ?: error("adding ri64 values overflowed"))
        val min = (this.min.checkedAdd(rhs.min) ?: error("adding ri64 minimums overflowed"))
        val max = (this.max.checkedAdd(rhs.max) ?: error("adding ri64 maximums overflowed"))
        Ri64(value = value, min = min, max = max)
    }

public fun Ri64.addAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.add(rhs, min1, max1, min2, max2)
}

public fun Ri64.sub(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 =
    run {
        val value = (this.value.checkedSub(rhs.value) ?: error("subtracting ri64 values overflowed"))
        val min = (this.min.checkedSub(rhs.min) ?: error("subtracting ri64 minimums overflowed"))
        val max = (this.max.checkedSub(rhs.max) ?: error("subtracting ri64 maximums overflowed"))
        Ri64(value = value, min = min, max = max)
    }

public fun Ri64.subAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.sub(rhs, min1, max1, min2, max2)
}

public fun Ri64.mul(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 =
    run {
        val value = (this.value.checkedMul(rhs.value) ?: error("multiplying ri64 values overflowed"))
        val min = (this.min.checkedMul(rhs.min) ?: error("multiplying ri64 minimums overflowed"))
        val max = (this.max.checkedMul(rhs.max) ?: error("multiplying ri64 maximums overflowed"))
        Ri64(value = value, min = min, max = max)
    }

public fun Ri64.mulAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.mul(rhs, min1, max1, min2, max2)
}

public fun Ri64.div(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 =
    run {
        val value = (this.value.checkedDivEuclid(rhs.value) ?: error("dividing ri64 values overflowed"))
        val min = (this.min.checkedDivEuclid(rhs.min) ?: error("dividing ri64 minimums overflowed"))
        val max = (this.max.checkedDivEuclid(rhs.max) ?: error("dividing ri64 maximums overflowed"))
        Ri64(value = value, min = min, max = max)
    }

public fun Ri64.divAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.div(rhs, min1, max1, min2, max2)
}

public fun Ri64.rem(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri64 =
    run {
        val value = (this.value.checkedRemEuclid(rhs.value) ?: error("modulo ri64 values overflowed"))
        val min = (this.min.checkedRemEuclid(rhs.min) ?: error("modulo ri64 minimums overflowed"))
        val max = (this.max.checkedRemEuclid(rhs.max) ?: error("modulo ri64 maximums overflowed"))
        Ri64(value = value, min = min, max = max)
    }

public fun Ri64.remAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.rem(rhs, min1, max1, min2, max2)
}

public fun Constant.add(rhs: Ri64, min: I128 = I128(), max: I128 = I128()): Ri64 = rfromRi64Min2Max2(this).add(rhs)

public fun Constant.sub(rhs: Ri64, min: I128 = I128(), max: I128 = I128()): Ri64 = rfromRi64Min2Max2(this).sub(rhs)

public fun Constant.mul(rhs: Ri64, min: I128 = I128(), max: I128 = I128()): Ri64 = rfromRi64Min2Max2(this).mul(rhs)

public fun Constant.div(rhs: Ri64, min: I128 = I128(), max: I128 = I128()): Ri64 = rfromRi64Min2Max2(this).div(rhs)

public fun Constant.rem(rhs: Ri64, min: I128 = I128(), max: I128 = I128()): Ri64 = rfromRi64Min2Max2(this).rem(rhs)

public fun Ri64.eq(other: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = (this.value == other.value)

public fun Constant.eq(other: Ri64, min: I128 = I128(), max: I128 = I128()): Boolean = (Long.from(this, min, max) == other.value)

public fun Long.eqPartialEq(other: Ri64, min: I128 = I128(), max: I128 = I128()): Boolean = (this == other.value)

public fun Ri64.partialCmp(other: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = kmPartialCompareValues(this.value, other.value)?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

public fun Constant.partialCmp(other: Ri64, min: I128 = I128(), max: I128 = I128()): Ordering? = kmPartialCompareValues(Long.from(this, min, max), other.value)?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

public fun Long.partialCmpPartialOrd(other: Ri64, min: I128 = I128(), max: I128 = I128()): Ordering? = kmPartialCompareValues(this, other.value)?.let { cmpSign -> when { cmpSign < 0 -> Ordering.Less; cmpSign > 0 -> Ordering.Greater; else -> Ordering.Equal } }

public open class Ri128(
    /**
     * The actual value of the integer.
     *
     * Callers should not access this directly. There are some very
     * rare cases where algorithms are too difficult to express on
     * ranged integers, and it's useful to be able to reach inside and
     * access the raw value directly. (For example, the conversions
     * between Unix epoch day and Gregorian date.)
     */
    public var value: I128,
    /**
     * The minimum possible value computed so far.
     *
     * This value is only present when `debugAssertions` are enabled.
     * In that case, it is used to ensure the minimum possible value
     * when the integer is actually observed (or converted) is still
     * within the legal range.
     *
     * Callers should not access this directly. There are some very
     * rare cases where algorithms are too difficult to express on
     * ranged integers, and it's useful to be able to reach inside and
     * access the raw value directly. (For example, the conversions
     * between Unix epoch day and Gregorian date.)
     */
    internal var min: I128,
    /**
     * The maximum possible value computed so far.
     *
     * This value is only present when `debugAssertions` are enabled.
     * In that case, it is used to ensure the maximum possible value
     * when the integer is actually observed (or converted) is still
     * within the legal range.
     *
     * Callers should not access this directly. There are some very
     * rare cases where algorithms are too difficult to express on
     * ranged integers, and it's useful to be able to reach inside and
     * access the raw value directly. (For example, the conversions
     * between Unix epoch day and Gregorian date.)
     */
    internal var max: I128,
) : RFrom<Constant, Ri128>, Neg<Ri128>, Add<Constant, Ri128>, AddAssign<Constant>, Sub<Constant, Ri128>, SubAssign<Constant>, Mul<Constant, Ri128>, MulAssign<Constant>, Div<Constant, Ri128>, DivAssign<Constant>, Rem<Constant, Ri128>, RemAssign<Constant> {
    public open fun clone(): Ri128 = Ri128(value, min, max)

    public open fun get(): I128 =
        run {
            check(Ri128.contains(this.value, min, max)) { "ri128 val ${this.value} is not in range $min..=$max" }
            check(Ri128.contains(this.min, min, max)) { "ri128 min ${this.min} is not in range $min..=$max" }
            check(Ri128.contains(this.max, min, max)) { "ri128 max ${this.max} is not in range $min..=$max" }
            this.value
        }

    /**
     * Returns the underlying value without checking whether it's
     * in bounds or not.
     *
     * This should generally be avoided as it circumvents the
     * protections of this type. It is sometimes useful in cases
     * where the bounds are known not to matter. For example, in
     * producing an error message for checked arithmetic. It's also
     * good to use this in `Debug` impls for higher level types,
     * otherwise printing the debug representation of a type will fail
     * if a ranged integer is out of bounds. (And this is annoying.)
     */
    public open fun getUnchecked(): I128 = this.value

    /**
     * Turns this integer into an error.
     *
     * This is useful because it will use the integer's value even if
     * it falls outside of the bounds of this type.
     *
     * Callers can also use this routine to set custom context
     * dependent bounds. For example, when the day of the month is out
     * of bounds. The maximum value can vary based on the month (and
     * year).
     */
    public open fun toErrorWithBounds(what: String, min: Any, max: Any): Error = Error.range(what, this.getUnchecked(), min.into(), max.into())

    public open fun abs(): Ri128 =
        run {
            val value = (this.value.checkedAbs() ?: error("absolute value of ri128 value overflowed"))
            val min1 = (this.min.checkedAbs() ?: error("absolute value of ri128 minimum overflowed"))
            val max1 = (this.max.checkedAbs() ?: error("absolute value of ri128 maximum overflowed"))
            Ri128(value = value, min = min1, max = max1)
        }

    public open fun signum(): Ri128 =
        run {
            val value = this.value.signum()
            val min1 = this.min.signum()
            val max1 = this.max.signum()
            Ri128(value = value, min = min1, max = max1)
        }

    public open fun min(other: RInto<Ri128>): Ri128 {
        val other1 = other.rinto()
        return run {
            val value = this.value.min(other1.value)
            val min1 = this.value.min(other1.min)
            val max1 = this.max.min(other1.max)
            Ri128(value = value, min = min1, max = max1)
        }
    }

    public open fun max(other: RInto<Ri128>): Ri128 {
        val other1 = other.rinto()
        return run {
            val value = this.value.max(other1.value)
            val min1 = this.value.max(other1.min)
            val max1 = this.max.max(other1.max)
            Ri128(value = value, min = min1, max = max1)
        }
    }

    public open fun clamp(min: RInto<Ri128>, max: RInto<Ri128>): Ri128 = this.min(max).max(min)

    public open fun divCeil(rhs: RInto<Ri128>): Ri128 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedDiv(rhs1.value) ?: error("dividing(ceil) ri128 values overflowed"))
            val min1 = (this.min.checkedDiv(rhs1.min) ?: error("dividing(ceil) ri128 minimums overflowed"))
            val max1 = (this.max.checkedDiv(rhs1.max) ?: error("dividing(ceil) ri128 maximums overflowed"))
            Ri128(value = value, min = min1, max = max1)
        }
    }

    public open fun divFloor(rhs: RInto<Ri128>): Ri128 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedDivEuclid(rhs1.value) ?: error("dividing(ceil) ri128 values overflowed"))
            val min1 = (this.min.checkedDivEuclid(rhs1.min) ?: error("dividing(ceil) ri128 minimums overflowed"))
            val max1 = (this.max.checkedDivEuclid(rhs1.max) ?: error("dividing(ceil) ri128 maximums overflowed"))
            Ri128(value = value, min = min1, max = max1)
        }
    }

    public open fun remCeil(rhs: RInto<Ri128>): Ri128 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedRem(rhs1.value) ?: error("modulo(ceil) ri128 values overflowed"))
            val min1 = (this.min.checkedRem(rhs1.min) ?: error("modulo(ceil) ri128 minimums overflowed"))
            val max1 = (this.max.checkedRem(rhs1.max) ?: error("modulo(ceil) ri128 maximums overflowed"))
            Ri128(value = value, min = min1, max = max1)
        }
    }

    public open fun remFloor(rhs: RInto<Ri128>): Ri128 {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedRemEuclid(rhs1.value) ?: error("modulo(ceil) ri128 values overflowed"))
            val min1 = (this.min.checkedRemEuclid(rhs1.min) ?: error("modulo(ceil) ri128 minimums overflowed"))
            val max1 = (this.max.checkedRemEuclid(rhs1.max) ?: error("modulo(ceil) ri128 maximums overflowed"))
            Ri128(value = value, min = min1, max = max1)
        }
    }

    public open fun tryCheckedAdd(what: String, rhs: RInto<Ri128>): Result<Ri128, Error> {
        val rhs1 = rhs.rinto()
        return (this.checkedAdd(rhs1)?.let { Result.Ok<Ri128, Error>(it) } ?: Result.Err<Ri128, Error>(Ri128.error(what, rhs1.getUnchecked(), min, max)))
    }

    public open fun tryCheckedSub(what: String, rhs: RInto<Ri128>): Result<Ri128, Error> {
        val rhs1 = rhs.rinto()
        return (this.checkedSub(rhs1)?.let { Result.Ok<Ri128, Error>(it) } ?: Result.Err<Ri128, Error>(Ri128.error(what, rhs1.getUnchecked(), min, max)))
    }

    public open fun tryCheckedMul(what: String, rhs: RInto<Ri128>): Result<Ri128, Error> {
        val rhs1 = rhs.rinto()
        return (this.checkedMul(rhs1)?.let { Result.Ok<Ri128, Error>(it) } ?: Result.Err<Ri128, Error>(Ri128.error(what, rhs1.getUnchecked(), min, max)))
    }

    public open fun checkedAdd(rhs: RInto<Ri128>): Ri128? {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedAdd(rhs1.value) ?: return null)
            if (!Ri128.contains(value, min, max)) {
                return null
            }
            val min1 = this.min.saturatingAdd(rhs1.min).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)
            val max1 = this.max.saturatingAdd(rhs1.max).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)
            Ri128(value = value, min = min1, max = max1)
        }
    }

    public open fun checkedSub(rhs: RInto<Ri128>): Ri128? {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedSub(rhs1.value) ?: return null)
            if (!Ri128.contains(value, min, max)) {
                return null
            }
            val min1 = this.min.saturatingSub(rhs1.min).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)
            val max1 = this.max.saturatingSub(rhs1.max).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)
            Ri128(value = value, min = min1, max = max1)
        }
    }

    public open fun checkedMul(rhs: RInto<Ri128>): Ri128? {
        val rhs1 = rhs.rinto()
        return run {
            val value = (this.value.checkedMul(rhs1.value) ?: return null)
            if (!Ri128.contains(value, min, max)) {
                return null
            }
            val min1 = this.min.saturatingMul(rhs1.min).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)
            val max1 = this.max.saturatingMul(rhs1.max).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)
            Ri128(value = value, min = min1, max = max1)
        }
    }

    public open fun wrappingAdd(rhs: RInto<Ri128>): Ri128 {
        val rhs1 = rhs.rinto()
        return if (Ri128.IS_PRIMITIVE) {
            val value = this.value.wrappingAdd(rhs1.value)
            val min1 = this.min.wrappingAdd(rhs1.min)
            val max1 = this.max.wrappingAdd(rhs1.max)
            Ri128(value = value, min = min1, max = max1)
        } else {
            error("wrapping arithmetic for non-primitive ranged integers is not implemented yet")
        }
    }

    public open fun wrappingSub(rhs: RInto<Ri128>): Ri128 {
        val rhs1 = rhs.rinto()
        return if (Ri128.IS_PRIMITIVE) {
            val value = this.value.wrappingSub(rhs1.value)
            val min1 = this.min.wrappingSub(rhs1.min)
            val max1 = this.max.wrappingSub(rhs1.max)
            Ri128(value = value, min = min1, max = max1)
        } else {
            error("wrapping arithmetic for non-primitive ranged integers is not implemented yet")
        }
    }

    public open fun wrappingMul(rhs: RInto<Ri128>): Ri128 {
        val rhs1 = rhs.rinto()
        return if (Ri128.IS_PRIMITIVE) {
            val value = this.value.wrappingMul(rhs1.value)
            val min1 = this.min.wrappingMul(rhs1.min)
            val max1 = this.max.wrappingMul(rhs1.max)
            Ri128(value = value, min = min1, max = max1)
        } else {
            error("wrapping arithmetic for non-primitive ranged integers is not implemented yet")
        }
    }

    public open fun saturatingAdd(rhs: RInto<Ri128>): Ri128 {
        val rhs1 = rhs.rinto()
        return run {
            val value = this.value.saturatingAdd(rhs1.value).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)
            val min1 = this.min.saturatingAdd(rhs1.value).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)
            val max1 = this.max.saturatingAdd(rhs1.value).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)
            Ri128(value = value, min = min1, max = max1)
        }
    }

    public open fun saturatingSub(rhs: RInto<Ri128>): Ri128 {
        val rhs1 = rhs.rinto()
        return run {
            val value = this.value.saturatingSub(rhs1.value).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)
            val min1 = this.min.saturatingSub(rhs1.value).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)
            val max1 = this.max.saturatingSub(rhs1.value).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)
            Ri128(value = value, min = min1, max = max1)
        }
    }

    public open fun saturatingMul(rhs: RInto<Ri128>): Ri128 {
        val rhs1 = rhs.rinto()
        return run {
            val value = this.value.saturatingMul(rhs1.value).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)
            val min1 = this.min.saturatingMul(rhs1.value).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)
            val max1 = this.max.saturatingMul(rhs1.value).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)
            Ri128(value = value, min = min1, max = max1)
        }
    }

    public open fun debug(): RangedDebug = RangedDebug(rint = this.rinto())

    public override fun rfrom(value: Constant): Ri128 = Companion.rfrom(value)

    public open fun eq(other: Byte): Boolean = this.eq(I128.from(other, min, max))

    public open fun partialCmp(other: Byte): Ordering? = this.partialCmp(I128.from(other, min, max))

    public open fun eq(other: Short): Boolean = this.eq(I128.from(other, min, max))

    public open fun partialCmp(other: Short): Ordering? = this.partialCmp(I128.from(other, min, max))

    public open fun eq(other: Int): Boolean = this.eq(I128.from(other, min, max))

    public open fun partialCmp(other: Int): Ordering? = this.partialCmp(I128.from(other, min, max))

    public open fun eq(other: Long): Boolean = this.eq(I128.from(other, min, max))

    public open fun partialCmp(other: Long): Ordering? = this.partialCmp(I128.from(other, min, max))

    public override fun neg(): Ri128 =
        run {
            val value = (this.value.checkedNeg() ?: error("negating ri128 values overflowed"))
            val min1 = (this.min.checkedNeg() ?: error("negating ri128 minimums overflowed"))
            val max1 = (this.max.checkedNeg() ?: error("negating ri128 maximums overflowed"))
            Ri128(value = value, min = min1, max = max1)
        }

    public override fun add(rhs: Constant): Ri128 = this.add(Ri128.rfrom(rhs))

    public override fun addAssign(rhs: Constant) {
        this.addAssign(Ri128.rfrom(rhs))
    }

    public override fun sub(rhs: Constant): Ri128 = this.sub(Ri128.rfrom(rhs))

    public override fun subAssign(rhs: Constant) {
        this.subAssign(Ri128.rfrom(rhs))
    }

    public override fun mul(rhs: Constant): Ri128 = this.mul(Ri128.rfrom(rhs))

    public override fun mulAssign(rhs: Constant) {
        this.mulAssign(Ri128.rfrom(rhs))
    }

    public override operator fun div(rhs: Constant): Ri128 = this.div(Ri128.rfrom(rhs))

    public override fun divAssign(rhs: Constant) {
        this.divAssign(Ri128.rfrom(rhs))
    }

    public override operator fun rem(rhs: Constant): Ri128 = this.rem(Ri128.rfrom(rhs))

    public override fun remAssign(rhs: Constant) {
        this.remAssign(Ri128.rfrom(rhs))
    }

    public open fun eq(other: Constant): Boolean = this.value.eq(I128.from(other, min, max), min, max)

    public open fun eq(other: I128): Boolean = this.value.eq(other, min, max)

    public open fun cmp(other: Ri128): Ordering = this.value.cmp(other.value)

    public open fun partialCmp(other: Constant): Ordering? = this.value.partialCmp(I128.from(other, min, max), min, max)

    public open fun partialCmp(other: I128): Ordering? = this.value.partialCmp(other, min, max)

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> =
        when (val matchVal = this.checkedAdd(Ri128.N(0))) {
            null -> run { f.append("${this}"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            else -> {
                val value = matchVal
                run { f.append((value.get()).toString()); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            }
        }

    public open fun fmtDebug(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = this.debug().fmt(f)

    public open fun withoutBounds(): Ri128 = rfromRi128Min2Max2(this)

    public open operator fun compareTo(other: Ri128): Int = when (this.cmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; Ordering.Equal -> 0 }

    public open operator fun compareTo(other: Byte): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: Short): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: Int): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: Long): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public override operator fun plus(rhs: Constant): Ri128 = this.add(rhs)

    public override operator fun minus(rhs: Constant): Ri128 = this.sub(rhs)

    public open operator fun compareTo(other: Constant): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public open operator fun compareTo(other: I128): Int = when (this.partialCmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; else -> 0 }

    public companion object {
        /**
         * These are the absolute min/max values for the integer type
         * being used.
         */
        public val PRIMITIVE_MIN: I128 = I128.MIN_VALUE

        public val PRIMITIVE_MAX: I128 = I128.MAX_VALUE

        /**
         * When true, this range integer has bounds precisely equivalent
         * to its underlying primitive representation.
         */
        public val IS_PRIMITIVE: Boolean = Ri128.MIN_REPR == I128.MIN_VALUE && Ri128.MAX_REPR == I128.MAX_VALUE

        /**
         * The min/max values as given by our type parameters.
         */
        public val MIN: I128 = MIN

        public val MAX: I128 = MAX

        /**
         * The number of distinct elements in this type's range.
         */
        public val LEN: I128 = run {
            check(Ri128.PRIMITIVE_MIN < Ri128.PRIMITIVE_MAX)
            MAX - MIN + I128(0x0L, 0x1uL)
        }

        /**
         * The min/max values of this type, represented in their
         * primitive form for easy comparisons with incoming values.
         */
        public val MIN_REPR: I128 = run {
            check(Ri128.PRIMITIVE_MIN <= MIN && MIN <= Ri128.PRIMITIVE_MAX)
            I128.fromLong(MIN.toLong())
        }

        public val MAX_REPR: I128 = run {
            check(Ri128.PRIMITIVE_MIN <= MAX && MAX <= Ri128.PRIMITIVE_MAX)
            I128.fromLong(MAX.toLong())
        }

        /**
         * The min/max values of this type as a ranged type.
         */
        public val MIN_SELF: Ri128 = Ri128.newUnchecked(Ri128.MIN_REPR, min, max)

        public val MAX_SELF: Ri128 = Ri128.newUnchecked(Ri128.MAX_REPR, min, max)

        /**
         * The min/max values of this type as a constant.
         */
        public val MIN_CONST: Constant = Constant(Ri128.MIN_REPR.toLong())

        public val MAX_CONST: Constant = Constant(Ri128.MAX_REPR.toLong())

        public fun error(what: String, given: I128, min: I128 = I128(), max: I128 = I128()): Error = Error.range(what, given, Ri128.MIN_REPR, Ri128.MAX_REPR)

        public fun new(value: Any, min: I128 = I128(), max: I128 = I128()): Ri128? {
            val value1 = (value.tryInto().ok() ?: return null)
            if (!Ri128.contains(value1, min, max)) {
                return null
            }
            return Ri128(value = value1, min = Ri128.MIN_REPR, max = Ri128.MAX_REPR)
        }

        /**
         * Like `new`, but monomorphic and works in a `const` context.
         */
        public fun newConst(value: I128, min: I128 = I128(), max: I128 = I128()): Ri128? {
            if (!Ri128.contains(value, min, max)) {
                return null
            }
            return Ri128(value = value, min = Ri128.MIN_REPR, max = Ri128.MAX_REPR)
        }

        public fun tryNew(what: String, value: Any, min: I128 = I128(), max: I128 = I128()): Result<Ri128, Error> {
            val value1 = value.into()
            val value2 = when (val tryResult = I128.tryFrom(value1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return err(Error.range(what, value1, Ri128.MIN_REPR, Ri128.MAX_REPR)) }
            return (Ri128.new(value2, min, max)?.let { Result.Ok<Ri128, Error>(it) } ?: Result.Err<Ri128, Error>(Ri128.error(what, value2, min, max)))
        }

        public fun tryNew128(what: String, value: Any, min: I128 = I128(), max: I128 = I128()): Result<Ri128, Error> {
            val value1 = value.into()
            val value2 = when (val tryResult = I128.tryFrom(value1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return err(Error.range(what, value1, Ri128.MIN_REPR, Ri128.MAX_REPR)) }
            return (Ri128.new(value2, min, max)?.let { Result.Ok<Ri128, Error>(it) } ?: Result.Err<Ri128, Error>(Ri128.error(what, value2, min, max)))
        }

        public fun constrain(value: Any, min: I128 = I128(), max: I128 = I128()): Ri128 {
            val value1 = value.into().clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)
            return Ri128.newUnchecked(value1, min, max)
        }

        public fun newUnchecked(value: I128, min: I128 = I128(), max: I128 = I128()): Ri128 =
            run {
                check(Ri128.contains(value, min, max)) { "val is not in range" }
                Ri128(value = value, min = Ri128.MIN_REPR, max = Ri128.MAX_REPR)
            }

        public fun n(min: I128 = I128(), max: I128 = I128(), value: I128): Ri128 = Ri128(value = value, min = value, max = value)

        public fun n128(min: I128 = I128(), max: I128 = I128(), value: I128): Ri128 =
            run {
                if (!(min <= value && value <= max)) {
                    error("constant out of range")
                }
                val value1 = value
                Ri128(value = value1, min = value1, max = value1)
            }

        public fun v(min: I128 = I128(), max: I128 = I128(), value: I128, start: I128, end: I128): Ri128 = Ri128(value = value, min = start, max = end)

        public fun contains(value: I128, min: I128 = I128(), max: I128 = I128()): Boolean = Ri128.MIN_REPR <= value && value <= Ri128.MAX_REPR

        public fun vary(numbers: List<Ri128>, with: (List<Ri128>) -> Ri128, min: I128 = I128(), max: I128 = I128(), n: Int = numbers.size, min2: I128 = I128(), max2: I128 = I128()): Ri128 {
            val sliceVal = Ri128.varyMany(numbers, { numbers1 -> listOf(with(numbers1)) }, min, max, n)
            val result = sliceVal[0]
            return result
        }

        public fun varyMany(numbers: List<Ri128>, with: (List<Ri128>) -> List<Ri128>, min: I128 = I128(), max: I128 = I128(), n: Int = numbers.size, m: Int = 0, min2: I128 = I128(), max2: I128 = I128()): List<Ri128> =
            run {
                val vals = with(numbers)
                val mins = with(numbers.map({ n1 -> Ri128(value = n1.min, min = n1.min, max = n1.max) }))
                val maxs = with(numbers.map({ n1 -> Ri128(value = n1.max, min = n1.min, max = n1.max) }))
                val result = MutableList(m) { Ri128.MIN_SELF }
                val it = ((vals.zip(mins)).zip(maxs)).mapIndexed { index, item -> Pair(index, item) }
                for ((i, value, min1, max1) in it) {
                    result[i] = Ri128(value = value.value, min = min1.value, max = max1.value)
                }
                result
            }

        public fun rfrom(c: Constant, min: I128 = I128(), max: I128 = I128()): Ri128 =
            run {
                val value = when (val tryResult = I128.tryFrom(c.value().toInt())) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error((c).toString() + " does not fit in " + "ri128") }
                Ri128(value = value, min = value, max = value)
            }
    }
}

public fun rfromRi128Min2Max2(r: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = Ri128(value = r.value, min = r.min, max = r.max)

public fun rfromI128(r: Ri128, min: I128 = I128(), max: I128 = I128()): I128 = r.get()

public fun I128.Companion.from(r: Ri128, min: I128 = I128(), max: I128 = I128()): I128 = r.get()

public fun tryRfromRi128Min2Max2(what: String, r: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri128, Error> {
    return run {
        if (!Ri128.contains(r.value)) {
            return err(Ri128.error(what, r.value))
        }
        Result.Ok<Ri128, Error>(Ri128(value = r.value, min = r.min.clamp(Ri128.MIN_REPR, Ri128.MAX_REPR), max = r.max.clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)))
    }
}

public fun rfromRi128Min2Max2(r: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = Ri128(value = I128.from(r.value), min = I128.from(r.min), max = I128.from(r.max))

public fun rfromByte(r: Ri128, min: I128 = I128(), max: I128 = I128()): Byte =
    run {
        val value = when (val tryResult = Byte.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri128" + " value " + (r.value) + " does not fit in " + "ri8") }
        if (Byte.tryFrom(r.min).isErr()) {
            error("ri128" + " min value " + (r.min) + " does not fit in " + "ri8")
        }
        if (Byte.tryFrom(r.max).isErr()) {
            error("ri128" + " max value " + (r.max) + " does not fit in " + "ri8")
        }
        value
    }

public fun Byte.Companion.from(r: Ri128, min: I128 = I128(), max: I128 = I128()): Byte = Byte.rfrom(r, min, max)

public fun tryRfromRi128Min2Max2(what: String, r: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri128, Error> {
    return run {
        val value = I128.from(r.value)
        if (!Ri128.contains(value)) {
            return err(Ri128.error(what, value))
        }
        Result.Ok<Ri128, Error>(Ri128(value = value, min = I128.from(r.min).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR), max = I128.from(r.max).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)))
    }
}

public fun Ri128.eqPartialEq(other: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = this.eq(Ri128.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.partialCmpPartialOrd(other: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = this.partialCmp(Ri128.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.add(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.add(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.addAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri128.sub(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.sub(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.subAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri128.mul(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.mul(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.mulAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri128.div(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.div(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.divAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri128.rem(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.rem(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.remAssign(rhs: Ri8, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun rfromRi128Min2Max2(r: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = Ri128(value = I128.from(r.value), min = I128.from(r.min), max = I128.from(r.max))

public fun rfromShort(r: Ri128, min: I128 = I128(), max: I128 = I128()): Short =
    run {
        val value = when (val tryResult = Short.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri128" + " value " + (r.value) + " does not fit in " + "ri16") }
        if (Short.tryFrom(r.min).isErr()) {
            error("ri128" + " min value " + (r.min) + " does not fit in " + "ri16")
        }
        if (Short.tryFrom(r.max).isErr()) {
            error("ri128" + " max value " + (r.max) + " does not fit in " + "ri16")
        }
        value
    }

public fun Short.Companion.from(r: Ri128, min: I128 = I128(), max: I128 = I128()): Short = Short.rfrom(r, min, max)

public fun tryRfromRi128Min2Max2(what: String, r: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri128, Error> {
    return run {
        val value = I128.from(r.value)
        if (!Ri128.contains(value)) {
            return err(Ri128.error(what, value))
        }
        Result.Ok<Ri128, Error>(Ri128(value = value, min = I128.from(r.min).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR), max = I128.from(r.max).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)))
    }
}

public fun Ri128.eqPartialEq(other: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = this.eq(Ri128.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.partialCmpPartialOrd(other: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = this.partialCmp(Ri128.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.add(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.add(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.addAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri128.sub(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.sub(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.subAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri128.mul(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.mul(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.mulAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri128.div(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.div(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.divAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri128.rem(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.rem(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.remAssign(rhs: Ri16, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun rfromRi128Min2Max2(r: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = Ri128(value = I128.from(r.value), min = I128.from(r.min), max = I128.from(r.max))

public fun rfromInt(r: Ri128, min: I128 = I128(), max: I128 = I128()): Int =
    run {
        val value = when (val tryResult = Int.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri128" + " value " + (r.value) + " does not fit in " + "ri32") }
        if (Int.tryFrom(r.min).isErr()) {
            error("ri128" + " min value " + (r.min) + " does not fit in " + "ri32")
        }
        if (Int.tryFrom(r.max).isErr()) {
            error("ri128" + " max value " + (r.max) + " does not fit in " + "ri32")
        }
        value
    }

public fun Int.Companion.from(r: Ri128, min: I128 = I128(), max: I128 = I128()): Int = Int.rfrom(r, min, max)

public fun tryRfromRi128Min2Max2(what: String, r: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri128, Error> {
    return run {
        val value = I128.from(r.value)
        if (!Ri128.contains(value)) {
            return err(Ri128.error(what, value))
        }
        Result.Ok<Ri128, Error>(Ri128(value = value, min = I128.from(r.min).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR), max = I128.from(r.max).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)))
    }
}

public fun Ri128.eqPartialEq(other: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = this.eq(Ri128.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.partialCmpPartialOrd(other: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = this.partialCmp(Ri128.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.add(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.add(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.addAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri128.sub(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.sub(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.subAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri128.mul(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.mul(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.mulAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri128.div(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.div(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.divAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri128.rem(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.rem(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.remAssign(rhs: Ri32, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun rfromRi128Min2Max2(r: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = Ri128(value = I128.from(r.value), min = I128.from(r.min), max = I128.from(r.max))

public fun rfromLong(r: Ri128, min: I128 = I128(), max: I128 = I128()): Long =
    run {
        val value = when (val tryResult = Long.tryFrom(r.value)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> error("ri128" + " value " + (r.value) + " does not fit in " + "ri64") }
        if (Long.tryFrom(r.min).isErr()) {
            error("ri128" + " min value " + (r.min) + " does not fit in " + "ri64")
        }
        if (Long.tryFrom(r.max).isErr()) {
            error("ri128" + " max value " + (r.max) + " does not fit in " + "ri64")
        }
        value
    }

public fun Long.Companion.from(r: Ri128, min: I128 = I128(), max: I128 = I128()): Long = Long.rfrom(r, min, max)

public fun tryRfromRi128Min2Max2(what: String, r: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Result<Ri128, Error> {
    return run {
        val value = I128.from(r.value)
        if (!Ri128.contains(value)) {
            return err(Ri128.error(what, value))
        }
        Result.Ok<Ri128, Error>(Ri128(value = value, min = I128.from(r.min).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR), max = I128.from(r.max).clamp(Ri128.MIN_REPR, Ri128.MAX_REPR)))
    }
}

public fun Ri128.eqPartialEq(other: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = this.eq(Ri128.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.partialCmpPartialOrd(other: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = this.partialCmp(Ri128.rfrom(other, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.add(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.add(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.addAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.addAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri128.sub(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.sub(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.subAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.subAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri128.mul(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.mul(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.mulAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.mulAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri128.div(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.div(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.divAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.divAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri128.rem(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 = this.rem(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)

public fun Ri128.remAssign(rhs: Ri64, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    this.remAssign(Ri128.rfrom(rhs, min1, max1, min2, max2), min1, max1, min2, max2)
}

public fun Ri128.add(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 =
    run {
        val value = (this.value.checkedAdd(rhs.value) ?: error("adding ri128 values overflowed"))
        val min = (this.min.checkedAdd(rhs.min) ?: error("adding ri128 minimums overflowed"))
        val max = (this.max.checkedAdd(rhs.max) ?: error("adding ri128 maximums overflowed"))
        Ri128(value = value, min = min, max = max)
    }

public fun Ri128.addAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.add(rhs, min1, max1, min2, max2)
}

public fun Ri128.sub(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 =
    run {
        val value = (this.value.checkedSub(rhs.value) ?: error("subtracting ri128 values overflowed"))
        val min = (this.min.checkedSub(rhs.min) ?: error("subtracting ri128 minimums overflowed"))
        val max = (this.max.checkedSub(rhs.max) ?: error("subtracting ri128 maximums overflowed"))
        Ri128(value = value, min = min, max = max)
    }

public fun Ri128.subAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.sub(rhs, min1, max1, min2, max2)
}

public fun Ri128.mul(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 =
    run {
        val value = (this.value.checkedMul(rhs.value) ?: error("multiplying ri128 values overflowed"))
        val min = (this.min.checkedMul(rhs.min) ?: error("multiplying ri128 minimums overflowed"))
        val max = (this.max.checkedMul(rhs.max) ?: error("multiplying ri128 maximums overflowed"))
        Ri128(value = value, min = min, max = max)
    }

public fun Ri128.mulAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.mul(rhs, min1, max1, min2, max2)
}

public fun Ri128.div(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 =
    run {
        val value = (this.value.checkedDivEuclid(rhs.value) ?: error("dividing ri128 values overflowed"))
        val min = (this.min.checkedDivEuclid(rhs.min) ?: error("dividing ri128 minimums overflowed"))
        val max = (this.max.checkedDivEuclid(rhs.max) ?: error("dividing ri128 maximums overflowed"))
        Ri128(value = value, min = min, max = max)
    }

public fun Ri128.divAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.div(rhs, min1, max1, min2, max2)
}

public fun Ri128.rem(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ri128 =
    run {
        val value = (this.value.checkedRemEuclid(rhs.value) ?: error("modulo ri128 values overflowed"))
        val min = (this.min.checkedRemEuclid(rhs.min) ?: error("modulo ri128 minimums overflowed"))
        val max = (this.max.checkedRemEuclid(rhs.max) ?: error("modulo ri128 maximums overflowed"))
        Ri128(value = value, min = min, max = max)
    }

public fun Ri128.remAssign(rhs: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()) {
    var selfMut = this
    selfMut = selfMut.rem(rhs, min1, max1, min2, max2)
}

public fun Constant.add(rhs: Ri128, min: I128 = I128(), max: I128 = I128()): Ri128 = rfromRi128Min2Max2(this).add(rhs)

public fun Constant.sub(rhs: Ri128, min: I128 = I128(), max: I128 = I128()): Ri128 = rfromRi128Min2Max2(this).sub(rhs)

public fun Constant.mul(rhs: Ri128, min: I128 = I128(), max: I128 = I128()): Ri128 = rfromRi128Min2Max2(this).mul(rhs)

public fun Constant.div(rhs: Ri128, min: I128 = I128(), max: I128 = I128()): Ri128 = rfromRi128Min2Max2(this).div(rhs)

public fun Constant.rem(rhs: Ri128, min: I128 = I128(), max: I128 = I128()): Ri128 = rfromRi128Min2Max2(this).rem(rhs)

public fun Ri128.eq(other: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Boolean = this.value.eq(other.value)

public fun Constant.eq(other: Ri128, min: I128 = I128(), max: I128 = I128()): Boolean = I128.from(this, min, max).eq(other.value, min, max)

public fun I128.eqPartialEq(other: Ri128, min: I128 = I128(), max: I128 = I128()): Boolean = this.eq(other.value, min, max)

public fun Ri128.partialCmp(other: Ri128, min1: I128 = I128(), max1: I128 = I128(), min2: I128 = I128(), max2: I128 = I128()): Ordering? = this.value.partialCmp(other.value)

public fun Constant.partialCmp(other: Ri128, min: I128 = I128(), max: I128 = I128()): Ordering? = I128.from(this, min, max).partialCmp(other.value, min, max)

public fun I128.partialCmpPartialOrd(other: Ri128, min: I128 = I128(), max: I128 = I128()): Ordering? = this.partialCmp(other.value, min, max)

public open class RangedDebug(
    public var rint: Ri128,
) {
    public val min: I128 = I128()

    public val max: I128 = I128()

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> =
        run {
            val value = this.rint.getUnchecked()
            val min1 = this.rint.min
            val max1 = this.rint.max
            if (Ri128.contains(value, min, max) && Ri128.contains(min1, min, max) && Ri128.contains(max1, min, max)) {
                value.fmt(f)
            } else {
                run { f.append("#$value [out of range: $min..=$max] [possible range: $min1..=$max1]#"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            }
        }

    public companion object
}

/**
 * A trait for losslessly converting between ranged integers.
 *
 * This trait exists despite the fact that the standard library `From` trait
 * is defined in precisely the same way. Indeed, the `From` trait _almost_
 * works for our use case. The problem arises from the fact that we want
 * to be able to write this trait impl:
 *
 * ```ignore
 * impl<
 *     const MIN1: i128,
 *     const MAX1: i128,
 *     const MIN2: i128,
 *     const MAX2: i128,
 * > From<ri64<MIN1, MAX1>> for ri64<MIN2, MAX2> {
 * // ...
 * }
 * ```
 *
 * (We want this impl because we want to be able to freely convert between any
 * kind of ranged integers, including ranged integers with the same primitive
 * representation but different bounds.)
 *
 * But this trait impl can't exist because it overlaps with the blanket
 * `implementation From<T> for T`. Indeed, here, we do not provide that blanket impl,
 * which lets us add the trait impl above for `RFrom`.
 *
 * This would normally be a no-go because it's too important for library
 * crates to provide types that work with `From` as you might expect, but
 * range integers are thankfully a crate internal abstraction. So we just need
 * to write `implementation RFrom<T>` and do `t.rinto()` instead of `implementation From<T>` and
 * `t.into()`.
 */
public interface RFrom<T, SelfType> {
    public fun rfrom(value: T): SelfType
}

/**
 * A trait for losslessly converting to ranged integers.
 *
 * This goes along with `RFrom` and exists to make things like `t.rinto()`
 * work without the need to do `T.rfrom(..)`. Like the standard library
 * `Into` trait, a blanket impl is provided based on impls of `RFrom`. Callers
 * are not expected to implement this trait directly.
 */
public interface RInto<T> {
    public fun rinto(): T
}

public fun <T, U> T.rinto(): U where U : RFrom<T, U> = RFrom.rfrom(this)

public interface TryRFrom<T, SelfType> {
    public fun tryRfrom(what: String, value: T): Result<SelfType, Error>
}

public interface TryRInto<T> {
    public fun tryRinto(what: String): Result<T, Error>
}

public fun <T, U> T.tryRinto(what: String, tryRfromUFn: (String, T) -> Result<U, Error>): Result<U, Error> where U : TryRFrom<T, U> = tryRfromUFn(what, this)

public open class Composite<T>(
    public var value: T,
    public var min: T,
    public var max: T,
) {
    public open fun clone(): Composite<T> = Composite(value, min, max)

    public open fun <U> map(map: (T) -> U): Composite<U> = Composite(value = map(this.value), min = map(this.min), max = map(this.max))

    public open fun <U> zip2(other: Composite<U>): Composite<Pair<T, U>> = Composite(value = Pair(this.value, other.value), min = Pair(this.min, other.min), max = Pair(this.max, other.max))

    public companion object
}

public fun <T, U> Composite<Pair<T, U>>.unzip2(): Pair<Composite<T>, Composite<U>> = Pair(Composite(value = this.value.first, min = this.min.first, max = this.max.first), Composite(value = this.value.second, min = this.min.second, max = this.max.second))

public fun <T, E> Composite<Result<T, E>>.transpose(): Result<Composite<T>, E> {
    return Result.Ok<Composite<T>, E>(Composite(value = when (val tryResult = this.value) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Composite<T>, E>(tryResult.errValue()) }, min = when (val tryResult = this.min) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Composite<T>, E>(tryResult.errValue()) }, max = when (val tryResult = this.max) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Composite<T>, E>(tryResult.errValue()) }))
}

@kotlin.jvm.JvmName("CompositeTransposeOverload2") public fun <T> Composite<T?>.transpose(): Composite<T>? {
    return Composite(value = (this.value ?: return null), min = (this.min ?: return null), max = (this.max ?: return null))
}

public fun Composite<Byte>.toRint(min: I128 = I128(), max: I128 = I128()): Ri8 = Ri8(value = this.value, min = this.min, max = this.max)

@kotlin.jvm.JvmName("CompositeToRintOverload2") public fun Composite<Short>.toRint(min: I128 = I128(), max: I128 = I128()): Ri16 = Ri16(value = this.value, min = this.min, max = this.max)

@kotlin.jvm.JvmName("CompositeToRintOverload3") public fun Composite<Int>.toRint(min: I128 = I128(), max: I128 = I128()): Ri32 = Ri32(value = this.value, min = this.min, max = this.max)

@kotlin.jvm.JvmName("CompositeToRintOverload4") public fun Composite<Long>.toRint(min: I128 = I128(), max: I128 = I128()): Ri64 = Ri64(value = this.value, min = this.min, max = this.max)

public fun Composite<Long>.tryToRint(what: String, min: I128 = I128(), max: I128 = I128()): Result<Ri64, Error> {
    return run {
        if (!Ri64.contains(this.value, min, max)) {
            return err(Ri64.error(what, this.value, min, max))
        }
        Result.Ok<Ri64, Error>(Ri64(value = this.value, min = this.min.clamp(min.toLong(), max.toLong()), max = this.max.clamp(min.toLong(), max.toLong())))
    }
}
