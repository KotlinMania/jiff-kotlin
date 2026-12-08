// port-lint: source util/libm.rs
package io.github.kotlinmania.jiff.util.libm

import io.github.kotlinmania.rustlang.core.hint.blackBox
import io.github.kotlinmania.rustlang.core.intrinsics.kmTruncf32
import io.github.kotlinmania.rustlang.core.intrinsics.kmTruncf64
import io.github.kotlinmania.rustlang.core.num.f32.isSignNegative
import io.github.kotlinmania.rustlang.core.num.f64.isSignNegative
import io.github.kotlinmania.rustlang.core.num.wrappingSub

// A no-std module for some floating point operations.
//
// These were vendored from the [libm] crate. For no-std specifically, I
// wouldn't necessarily mind depending on `libm`, but I don't think there's a
// way to express "only depend on a crate if some on-by-default feature is not
// enabled."
//
// We also very intentionally have very minimal floating point requirements. It's
// used for `Span.total` where it's part of the API and thus necessary. It's also
// used when rounding in some cases, although I would like to remove that use of
// floating point. And now it's also used in parts of `SignedDuration`.
//
// [libm]: https://github.com/rust-lang/libm

public interface Float<T> {
    public fun abs(): T

    public fun ceil(): T

    public fun floor(): T

    public fun round(): T

    public fun signum(): T

    public fun trunc(): T

    public fun fract(): T
}

public val TOINT64: Double = 1.0 / 2.220446049250313E-16

public fun Double.abs(): Double =
    if (this.isSignNegative()) {
        -this
    } else {}

public fun Double.ceil(): Double {
    val x = this
    val u: ULong = x.toRawBits().toULong()
    val e: Long = (u shr 52 and 0x7ffuL).toLong()
    val y: Double
    if (e >= 0x3ffL + 52L || x == 0.0) {
        return x
    }
    // y = int(x) - x, where int(x) is an integer neighbor of x
    y = if ((u shr 63) != 0uL) {
        x - TOINT64 + TOINT64 - x
    } else {
        x + TOINT64 - TOINT64 - x
    }
    // special case because of non-nearest rounding modes
    if (e < 0x3ffL) {
        blackBox(y)
        return if ((u shr 63) != 0uL) {
            -0.0
        } else {
            1.0
        }
    }
    return if (y < 0.0) {
        x + y + 1.0
    } else {
        x + y
    }
}

public fun Double.floor(): Double {
    val x = this
    val ui = x.toRawBits().toULong()
    val e = ((ui shr 52) and 0x7ffuL).toInt()
    if ((e >= 0x3ff + 52) || (x == 0.0)) {
        return x
    }
    // y = int(x) - x, where int(x) is an integer neighbor of x
    val y =
        if ((ui shr 63) != 0uL) {
            x - TOINT64 + TOINT64 - x
        } else {
            x + TOINT64 - TOINT64 - x
        }
    // special case because of non-nearest rounding modes
    if (e < 0x3ff) {
        blackBox(y)
        return if ((ui shr 63) != 0uL) {
            -1.0
        } else {
            0.0
        }
    }
    return if (y > 0.0) {
        x + y - 1.0
    } else {
        x + y
    }
}

public fun Double.round(): Double = kmTruncf64((this + copysign64(0.5 - 0.25 * 2.220446049250313E-16, this)))

public fun Double.signum(): Double =
    if (this.isNaN()) {
        Double.NaN
    } else {
        copysign64(1.0, this)
    }

public fun Double.trunc(): Double {
    val x = this
    val x1p120 = Double.fromBits(0x4770000000000000uL.toLong())
    // 0x1p120f === 2 ^ 120
    var i: ULong = x.toRawBits().toULong()
    var e: Long = (i shr 52 and 0x7ffuL).toLong() - 0x3ffL + 12L
    val m: ULong
    if (e >= 52L + 12L) {
        return x
    }
    if (e < 12L) {
        e = 1L
    }
    m = (-1L).toULong() shr e.toInt()
    if ((i and m) == 0uL) {
        return x
    }
    blackBox(x + x1p120)
    i = i and m.inv()
    return Double.fromBits(i.toLong())
}

public fun Double.fract(): Double = this - kmTruncf64(this)

public fun kotlin.Float.abs(): kotlin.Float =
    if (this.isSignNegative()) {
        -this
    } else {}

public fun kotlin.Float.ceil(): kotlin.Float {
    val x = this
    var ui = x.toRawBits().toUInt()
    val e = (((ui shr 23) and 0xffu).wrappingSub(0x7fu)).toInt()
    if (e >= 23) {
        return x
    }
    if (e >= 0) {
        val m = 0x007fffff shr e
        if ((ui and m) == 0u) {
            return x
        }
        blackBox(x + kotlin.Float.fromBits(0x7b800000u.toInt()))
        if (ui shr 31 == 0u) {
            ui += m
        }
        ui = ui and m.inv()
    } else {
        blackBox(x + kotlin.Float.fromBits(0x7b800000u.toInt()))
        if (ui shr 31 != 0u) {
            return -0.0f
        } else if (ui shl 1 != 0u) {
            return 1.0f
        }
    }
    return kotlin.Float.fromBits(ui.toInt())
}

public fun kotlin.Float.floor(): kotlin.Float {
    val x = this
    var ui = x.toRawBits().toUInt()
    val e = (((ui shr 23).toInt()) and 0xff) - 0x7f
    if (e >= 23) {
        return x
    }
    if (e >= 0) {
        val m: UInt = 0x007fffffu shr e
        if ((ui and m) == 0u) {
            return x
        }
        blackBox(x + kotlin.Float.fromBits(0x7b800000u.toInt()))
        if (ui shr 31 != 0u) {
            ui += m
        }
        ui = ui and m.inv()
    } else {
        blackBox(x + kotlin.Float.fromBits(0x7b800000u.toInt()))
        if (ui shr 31 == 0u) {
            ui = 0u
        } else if (ui shl 1 != 0u) {
            return -1.0f
        }
    }
    return kotlin.Float.fromBits(ui.toInt())
}

public fun kotlin.Float.round(): kotlin.Float = kmTruncf32((this + copysign32(0.5f - 0.25f * 1.1920929E-7f, this)))

public fun kotlin.Float.signum(): kotlin.Float =
    if (this.isNaN()) {
        kotlin.Float.NaN
    } else {
        copysign32(1.0f, this)
    }

public fun kotlin.Float.trunc(): kotlin.Float {
    val x = this
    val x1p120 = kotlin.Float.fromBits(0x7b800000u.toInt())
    // 0x1p120f === 2 ^ 120
    var i: UInt = x.toRawBits().toUInt()
    var e: Int = (i shr 23 and 0xffu).toInt() - 0x7f + 9
    val m: UInt
    if (e >= 23 + 9) {
        return x
    }
    if (e < 9) {
        e = 1
    }
    m = (-1).toUInt() shr e
    if ((i and m) == 0u) {
        return x
    }
    blackBox(x + x1p120)
    i = i and m.inv()
    return kotlin.Float.fromBits(i.toInt())
}

public fun kotlin.Float.fract(): kotlin.Float = this - kmTruncf32(this)

internal fun copysign64(x: Double, y: Double): Double {
    var ux = x.toRawBits().toULong()
    val uy = y.toRawBits().toULong()
    ux = ux and ((0uL.inv()) shr 1)
    ux = ux or (uy and (1uL shl 63))
    return Double.fromBits(ux.toLong())
}

internal fun copysign32(x: kotlin.Float, y: kotlin.Float): kotlin.Float {
    var ux = x.toRawBits().toUInt()
    val uy = y.toRawBits().toUInt()
    ux = ux and 0x7fffffffu
    ux = ux or (uy and 0x80000000u)
    return kotlin.Float.fromBits(ux.toInt())
}
