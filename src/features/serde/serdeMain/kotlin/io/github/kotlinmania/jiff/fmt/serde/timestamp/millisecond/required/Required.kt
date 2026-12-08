// port-lint: source fmt/serde.rs
package io.github.kotlinmania.jiff.fmt.serde.timestamp.millisecond.required

import io.github.kotlinmania.jiff.fmt.serde.timestamp.millisecond.Visitor
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.rustlang.core.error.Error
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.serdecore.de.Deserializer
import io.github.kotlinmania.serdecore.ser.Serializer

// (De)serialize a required integer number of milliseconds from the
// Unix epoch.

/**
 * Serialize a required integer number of milliseconds since the
 * Unix epoch.
 */
public fun <S : Serializer> serialize(timestamp: Timestamp, se: S): Result<Ok, Error> = se.serializeI64(timestamp.asMillisecond())

/**
 * Deserialize a required integer number of milliseconds since the
 * Unix epoch.
 */
public fun <D : Deserializer> deserialize(de: D): Result<Timestamp, Error> = de.deserializeI64(Visitor())
