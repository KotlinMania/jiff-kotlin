// port-lint: source fmt/serde.rs
package io.github.kotlinmania.jiff.fmt.serde.tz.required

import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.fmt.serde.tz.TemporalTimeZone
import io.github.kotlinmania.jiff.fmt.serde.tz.Visitor
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.rustlang.core.error.Error
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.serdecore.de.Deserializer
import io.github.kotlinmania.serdecore.ser.Serializer

// (De)serialize a required [`TimeZone`](tz.TimeZone).

/**
 * Serialize a required [`TimeZone`](tz.TimeZone).
 *
 * This will result in an IANA time zone identifier, fixed offset or a
 * POSIX time zone string.
 *
 * This can return an error in some cases when the `TimeZone` has no
 * succinct string representation. For example, when the `TimeZone` is
 * derived from a system `/ etc / localtime` for which no IANA time zone
 * identifier could be found.
 */
public fun <S : Serializer> serialize(tz: TimeZone, se: S): Result<Ok, Error> {
    if (!tz.hasSuccinctSerialization()) {
        return err(Error.custom("time zones without IANA identifiers that aren't either fixed offsets or a POSIX time zone can't be serialized (this typically occurs when this is a system time zone derived from `/etc/localtime` on Unix systems that isn't symlinked to an entry in `/usr/share/zoneinfo)"))
    }
    return se.collectStr(TemporalTimeZone(tz))
}

/**
 * Deserialize a required [`TimeZone`](tz.TimeZone).
 *
 * This will attempt to parse an IANA time zone identifier, a fixed
 * offset or a POSIX time zone string.
 */
public fun <D : Deserializer> deserialize(de: D): Result<TimeZone, Error> = de.deserializeStr(Visitor())
