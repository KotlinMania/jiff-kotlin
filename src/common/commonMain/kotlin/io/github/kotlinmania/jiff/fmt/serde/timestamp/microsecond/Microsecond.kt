// port-lint: source fmt/serde.rs
package io.github.kotlinmania.jiff.fmt.serde.timestamp.microsecond

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.serde.de
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.U128
import io.github.kotlinmania.rustlang.core.convert.num.from
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.result.Result

// (De)serialize an integer number of microseconds from the Unix epoch.

public typealias Value = Timestamp

public open class Visitor : de.Visitor {
    public open fun expecting(f: StringBuilder) {
        f.append("an integer number of microseconds from the Unix epoch")
    }

    public open fun <E : de.Error> visitI8(v: Byte): Result<Timestamp, E> = this.visitI64(Long.from(v))

    public open fun <E : de.Error> visitU8(v: UByte): Result<Timestamp, E> = this.visitI64(Long.from(v))

    public open fun <E : de.Error> visitI16(v: Short): Result<Timestamp, E> = this.visitI64(Long.from(v))

    public open fun <E : de.Error> visitU16(v: UShort): Result<Timestamp, E> = this.visitI64(Long.from(v))

    public open fun <E : de.Error> visitI32(v: Int): Result<Timestamp, E> = this.visitI64(Long.from(v))

    public open fun <E : de.Error> visitU32(v: UInt): Result<Timestamp, E> = this.visitI64(Long.from(v))

    public open fun <E : de.Error> visitI64(v: Long): Result<Timestamp, E> = Timestamp.fromMicrosecond(v).mapErr(de.Error::custom)

    public open fun <E : de.Error> visitU64(v: ULong): Result<Timestamp, E> {
        val v1 =
            when (val tryResult = Long.tryFrom(v).mapErr({
                de.Error.custom("got unsigned integer $v microseconds, which is too big to fit in a Jiff `Timestamp`")
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Timestamp, E>(tryResult.errValue()) }
        return this.visitI64(v1)
    }

    public open fun <E : de.Error> visitI128(v: I128): Result<Timestamp, E> {
        val v1 =
            when (val tryResult = Long.tryFrom(v).mapErr({
                de.Error.custom("got signed integer $v microseconds, which is too big to fit in a Jiff `Timestamp`")
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Timestamp, E>(tryResult.errValue()) }
        return this.visitI64(v1)
    }

    public open fun <E : de.Error> visitU128(v: U128): Result<Timestamp, E> {
        val v1 =
            when (val tryResult = Long.tryFrom(v).mapErr({
                de.Error.custom("got unsigned integer $v microseconds, which is too big to fit in a Jiff `Timestamp`")
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Timestamp, E>(tryResult.errValue()) }
        return this.visitI64(v1)
    }

    public companion object
}
