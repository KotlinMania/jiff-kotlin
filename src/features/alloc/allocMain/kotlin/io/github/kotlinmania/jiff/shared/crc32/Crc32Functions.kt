package io.github.kotlinmania.jiff.shared.crc32

import io.github.kotlinmania.jiff.shared.crc32.table.TABLE
import io.github.kotlinmania.jiff.shared.crc32.table.TABLE16
import io.github.kotlinmania.rustlang.core.num.wrappingAdd
import io.github.kotlinmania.rustlang.core.num.wrappingShl
import io.github.kotlinmania.rustlang.core.num.wrappingShr

/**
 * Returns the "masked" CRC32 checksum of the slice using the Castagnoli
 * polynomial.
 *
 * This "masked" checksum is the same one used by the Snappy frame format.
 * Masking is supposed to make the checksum robust with respect to data that
 * contains the checksum itself.
 */
public fun sum(buf: List<UByte>): UInt {
    val sum = slice16(0u, buf)
    return (sum.wrappingShr(15u) or sum.wrappingShl(17u)).wrappingAdd(0xA282EAD8u)
}

/**
 * Returns the CRC32 checksum of `buf` using the Castagnoli polynomial.
 *
 * This computes the checksum by looking at 16 bytes from the given slice
 * per iteration.
 */
internal fun slice16(prev: UInt, buf: List<UByte>): UInt {
    var buf1 = buf
    var crc: UInt = prev.inv()
    while (buf1.size >= 16) {
        crc = crc xor run { val bytesTmp0 = ((buf1).subList(0, 4)); ((bytesTmp0[3].toUInt() shl 24) or (bytesTmp0[2].toUInt() shl 16) or (bytesTmp0[1].toUInt() shl 8) or bytesTmp0[0].toUInt()) }
        crc = TABLE16[0][buf1[15].toInt()] xor TABLE16[1][buf1[14].toInt()] xor TABLE16[2][buf1[13].toInt()] xor TABLE16[3][buf1[12].toInt()] xor TABLE16[4][buf1[11].toInt()] xor TABLE16[5][buf1[10].toInt()] xor TABLE16[6][buf1[9].toInt()] xor TABLE16[7][buf1[8].toInt()] xor TABLE16[8][buf1[7].toInt()] xor TABLE16[9][buf1[6].toInt()] xor TABLE16[10][buf1[5].toInt()] xor TABLE16[11][buf1[4].toInt()] xor TABLE16[12][((crc shr 24).toUByte()).toInt()] xor TABLE16[13][((crc shr 16).toUByte()).toInt()] xor TABLE16[14][((crc shr 8).toUByte()).toInt()] xor TABLE16[15][((crc).toUByte()).toInt()]
        buf1 = ((buf1).subList(16, (buf1).size))
    }
    for (b in buf1) {
        crc = TABLE[((crc.toUByte()) xor b).toInt()] xor (crc shr 8)
    }
    return crc.inv()
}
