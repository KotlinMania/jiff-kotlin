// port-lint: source fmt/serde.rs
package io.github.kotlinmania.jiff.fmt.serde.timestamp.microsecond.optional

import io.github.kotlinmania.jiff.fmt.serde.timestamp.OptionalVisitor
import io.github.kotlinmania.jiff.fmt.serde.timestamp.microsecond.Visitor
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.rustlang.core.error.Error
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.serdecore.de.Deserializer
import io.github.kotlinmania.serdecore.ser.Serializer

// (De)serialize an optional integer number of microseconds from the
// Unix epoch.

/**
 * Serialize an optional integer number of microseconds since the
 * Unix epoch.
 */
public fun <S : Serializer> serialize(timestamp: Timestamp?, se: S): Result<Ok, Error> =
    when (val matchVal = timestamp!!) {
        null -> se.serializeNone()
        else -> {
            val ts = matchVal
            se.serializeI64(ts.asMicrosecond())
        }
    }

/**
 * Deserialize an optional integer number of microseconds since
 * the Unix epoch.
 */
public fun <D : Deserializer> deserialize(de: D): Result<Timestamp?, Error> = de.deserializeOption(OptionalVisitor(Visitor()))
