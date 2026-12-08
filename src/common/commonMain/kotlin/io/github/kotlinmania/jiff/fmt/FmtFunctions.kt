package io.github.kotlinmania.jiff.fmt

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.fmt.util.Decimal
import io.github.kotlinmania.jiff.fmt.util.DecimalFormatter
import io.github.kotlinmania.jiff.fmt.util.Fractional
import io.github.kotlinmania.jiff.fmt.util.FractionalFormatter
import io.github.kotlinmania.rustlang.core.result.Result

/**
 * Write the given number as a decimal using ASCII digits to this buffer.
 * The given formatter controls how the decimal is formatted.
 */
public fun <W : Write> W.writeInt(formatter: DecimalFormatter, n: Any): Result<Unit, Error> = this.writeDecimal(Decimal.new(formatter, n.into()))

/**
 * Write the given fractional number using ASCII digits to this buffer.
 * The given formatter controls how the fractional number is formatted.
 */
public fun <W : Write> W.writeFraction(formatter: FractionalFormatter, n: Any): Result<Unit, Error> = this.writeFractional(Fractional.new(formatter, n.into()))

/**
 * Write the given decimal number to this buffer.
 */
public fun <W : Write> W.writeDecimal(decimal: Decimal): Result<Unit, Error> = run { this.writeStr(decimal.asStr()); Result.Ok<Unit, Error>(Unit) }

/**
 * Write the given fractional number to this buffer.
 */
public fun <W : Write> W.writeFractional(fractional: Fractional): Result<Unit, Error> = run { this.writeStr(fractional.asStr()); Result.Ok<Unit, Error>(Unit) }
