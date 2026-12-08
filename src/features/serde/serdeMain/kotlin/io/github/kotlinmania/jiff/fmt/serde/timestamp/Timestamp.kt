// port-lint: source fmt/serde.rs
package io.github.kotlinmania.jiff.fmt.serde.timestamp

import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.rustlang.core.fmt.Error
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.serdecore.de.Deserializer
import io.github.kotlinmania.serdecore.de.Visitor

// Convenience routines for (de)serializing [`Timestamp`](Timestamp) as
// raw integer values.
//
// At present, the helpers are limited to serializing and deserializing
// [`Timestamp`](Timestamp) values as an integer number of seconds,
// milliseconds, microseconds or nanoseconds.
//
// # Advice
//
// In general, these helpers should only be used to interface with "legacy"
// APIs that transmit times as integer number of seconds (or milliseconds or
// whatever). If you're designing a new API and need to transmit instants in
// time that don't care about time zones, then you should use `Timestamp`
// directly. It will automatically use RFC 3339. (And if you do want to
// include the time zone, then using [`Zoned`](Zoned) directly will
// work as well by utilizing the RFC 9557 extension to RFC 3339.)

public typealias Value = Timestamp?

/**
 * A generic visitor for `Option<Timestamp>`.
 */
public open class OptionalVisitor<V>(
    public var value: V,
) {
    public var field0: V
        get() = value
        set(v) {
            value = v
        }

    public companion object
}

public fun <V : Visitor<Timestamp>> OptionalVisitor<V>.expecting(f: StringBuilder): Result<Unit, Error> = run { f.append("an integer number of seconds from the Unix epoch or `None`"); Result.Ok<Unit, Error>(Unit) }

public fun <V : Visitor<Timestamp>, D : Deserializer> OptionalVisitor<V>.visitSome(de: D): Result<Timestamp?, Error> = de.deserializeI64(this.value).map({ it })

public fun <V : Visitor<Timestamp>, E : io.github.kotlinmania.serde.de.Error> OptionalVisitor<V>.visitNone(): Result<Timestamp?, E> = Result.Ok<Timestamp?, E>(null)
