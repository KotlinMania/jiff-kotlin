package io.github.kotlinmania.jiff.civil

/**
 * The era corresponding to a particular year.
 *
 * The BCE era corresponds to years less than or equal to `0`, while the CE
 * era corresponds to years greater than `0`.
 *
 * In particular, this crate allows years to be negative and also to be `0`,
 * which is contrary to the common practice of excluding the year `0` when
 * writing dates for the Gregorian calendar. Moreover, common practice eschews
 * negative years in favor of labeling a year with an era notation. That is,
 * the year `1 BCE` is year `0` in this crate. The year `2 BCE` is the year
 * `- 1` in this crate.
 *
 * To get the year in its era format, use [Date.eraYear].
 */
public sealed class Era {
    /**
     * The "before common era" era.
     *
     * This corresponds to all years less than or equal to `0`.
     *
     * This is precisely equivalent to the "BC" or "before Christ" era.
     */
    public data object Bce : Era()
    /**
     * The "common era" era.
     *
     * This corresponds to all years greater than `0`.
     *
     * This is precisely equivalent to the "AD" or "anno Domini" or "in the
     * year of the Lord" era.
     */
    public data object CE : Era()

    public fun rustEquals(other: Era): Boolean = this == other

    private fun kmDiscriminant(): Int =
        when (this) {
        Bce -> 0
        CE -> 1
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
