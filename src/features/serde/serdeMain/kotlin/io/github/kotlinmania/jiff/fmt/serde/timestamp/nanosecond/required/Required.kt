// port-lint: source fmt/serde.rs
package io.github.kotlinmania.jiff.fmt.serde.timestamp.nanosecond.required

import io.github.kotlinmania.jiff.fmt.serde.timestamp.nanosecond.Visitor
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.rustlang.core.error.Error
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.serdecore.de.Deserializer
import io.github.kotlinmania.serdecore.ser.Serializer

// (De)serialize a required integer number of nanoseconds from the
// Unix epoch.

/**
 * Serialize a required integer number of nanoseconds since the
 * Unix epoch.
 */
public fun <S : Serializer> serialize(timestamp: Timestamp, se: S): Result<Ok, Error> = se.serializeI128(timestamp.asNanosecond())

/**
 * Deserialize a required integer number of nanoseconds since the
 * Unix epoch.
 */
public fun <D : Deserializer> deserialize(de: D): Result<Timestamp, Error> = de.deserializeI128(Visitor())
