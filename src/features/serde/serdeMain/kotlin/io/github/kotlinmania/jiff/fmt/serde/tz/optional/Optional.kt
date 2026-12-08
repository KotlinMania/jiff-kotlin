// port-lint: source fmt/serde.rs
package io.github.kotlinmania.jiff.fmt.serde.tz.optional

import io.github.kotlinmania.jiff.fmt.serde.tz.OptionalVisitor
import io.github.kotlinmania.jiff.fmt.serde.tz.Required
import io.github.kotlinmania.jiff.fmt.serde.tz.Visitor
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.rustlang.core.error.Error
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.serdecore.de.Deserializer
import io.github.kotlinmania.serdecore.ser.Serializer

// (De)serialize an optional [`TimeZone`](tz.TimeZone).

/**
 * Serialize an optional [`TimeZone`](tz.TimeZone).
 *
 * This will result in an IANA time zone identifier, fixed offset or a
 * POSIX time zone string.
 *
 * This can return an error in some cases when the `TimeZone` has no
 * succinct string representation. For example, when the `TimeZone` is
 * derived from a system `/ etc / localtime` for which no IANA time zone
 * identifier could be found.
 */
public fun <S : Serializer> serialize(tz: TimeZone?, se: S): Result<Ok, Error> =
    when (val matchVal = tz!!) {
        null -> se.serializeNone()
        else -> {
            val tz1 = matchVal
            Required.serialize(tz1, se)
        }
    }

/**
 * Deserialize an optional [`TimeZone`](tz.TimeZone).
 *
 * This will attempt to parse an IANA time zone identifier, a fixed
 * offset or a POSIX time zone string.
 */
public fun <D : Deserializer> deserialize(de: D): Result<TimeZone?, Error> = de.deserializeOption(OptionalVisitor(Visitor()))
