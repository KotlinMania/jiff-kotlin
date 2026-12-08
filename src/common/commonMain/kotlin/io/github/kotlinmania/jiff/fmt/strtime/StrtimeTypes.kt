package io.github.kotlinmania.jiff.fmt.strtime

import io.github.kotlinmania.jiff.civil.time.Time

/**
 * A label to disambiguate hours on a 12-hour clock.
 *
 * This can be accessed on a [BrokenDownTime] via
 * [BrokenDownTime.meridiem].
 */
public sealed class Meridiem {
    /**
     * "ante meridiem" or "before midday."
     *
     * Specifically, this describes hours less than 12 on a 24-hour clock.
     */
    public data object AM : Meridiem()
    /**
     * "post meridiem" or "after midday."
     *
     * Specifically, this describes hours greater than 11 on a 24-hour clock.
     */
    public data object PM : Meridiem()

    public fun rustEquals(other: Meridiem): Boolean = this == other

    private fun kmDiscriminant(): Int =
        when (this) {
        AM -> 0
        PM -> 1
        }

    public fun toByte(): Byte = kmDiscriminant().toByte()

    public fun toUByte(): UByte = kmDiscriminant().toUByte()

    public fun toShort(): Short = kmDiscriminant().toShort()

    public fun toUShort(): UShort = kmDiscriminant().toUShort()

    public fun toInt(): Int = kmDiscriminant()

    public fun toUInt(): UInt = kmDiscriminant().toUInt()

    public fun toLong(): Long = kmDiscriminant().toLong()

    public fun toULong(): ULong = kmDiscriminant().toULong()

    public companion object {
        public fun from(t: Time): Meridiem =
            if (t.hour() < 12.toByte()) {
                Meridiem.AM
            } else {
                Meridiem.PM
            }
    }
}

/**
 * The different flags one can set. They are mutually exclusive.
 */
public sealed class Flag {
    public data object PadSpace : Flag()
    public data object PadZero : Flag()
    public data object NoPad : Flag()
    public data object Uppercase : Flag()
    public data object Swapcase : Flag()

    private fun kmDiscriminant(): Int =
        when (this) {
        PadSpace -> 0
        PadZero -> 1
        NoPad -> 2
        Uppercase -> 3
        Swapcase -> 4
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
