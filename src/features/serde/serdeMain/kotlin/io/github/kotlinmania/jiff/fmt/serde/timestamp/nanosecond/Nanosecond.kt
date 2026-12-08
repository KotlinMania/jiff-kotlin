// port-lint: source fmt/serde.rs
package io.github.kotlinmania.jiff.fmt.serde.timestamp.nanosecond

import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.U128
import io.github.kotlinmania.rustlang.core.convert.num.from
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.fmt.Error
import io.github.kotlinmania.rustlang.core.result.Result

// (De)serialize an integer number of nanoseconds from the Unix epoch.

public typealias Value = Timestamp

public open class Visitor : io.github.kotlinmania.serdecore.de.Visitor {
    public open fun expecting(f: StringBuilder): Result<Unit, Error> = run { f.append("an integer number of nanoseconds from the Unix epoch"); Result.Ok<Unit, Error>(Unit) }

    public open fun <E : io.github.kotlinmania.serde.de.Error> visitI64(v: Long): Result<Timestamp, E> = this.visitI128(I128.from(v))

    public open fun <E : io.github.kotlinmania.serde.de.Error> visitU64(v: ULong): Result<Timestamp, E> = this.visitU128(U128.from(v))

    public open fun <E : io.github.kotlinmania.serde.de.Error> visitI128(v: I128): Result<Timestamp, E> = Timestamp.fromNanosecond(v).mapErr(io.github.kotlinmania.serde.de.Error::custom)

    public open fun <E : io.github.kotlinmania.serde.de.Error> visitU128(v: U128): Result<Timestamp, E> {
        val v1 =
            when (val tryResult = I128.tryFrom(v.toInt()).mapErr({
                io.github.kotlinmania.serde.de.Error.custom("got unsigned integer $v nanoseconds, which is too big to fit in a Jiff `Timestamp`")
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Timestamp, E>(tryResult.errValue()) }
        return this.visitI128(v1)
    }

    public companion object
}
