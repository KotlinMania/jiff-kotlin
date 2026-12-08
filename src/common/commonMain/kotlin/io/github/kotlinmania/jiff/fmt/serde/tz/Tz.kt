// port-lint: source fmt/serde.rs
package io.github.kotlinmania.jiff.fmt.serde.tz

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.fmt.StdFmtWrite
import io.github.kotlinmania.jiff.fmt.temporal.DateTimeParser
import io.github.kotlinmania.jiff.fmt.temporal.DateTimePrinter
import io.github.kotlinmania.jiff.serde.de
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.rustlang.core.result.Result

// Convenience routines for (de)serializing [`TimeZone`](tz.TimeZone)
// values.
//
// The `required` and `optional` sub-modules each provide serialization and
// deserialization routines. They are meant to be used with Serde's
// [`with` attribute].
//
// # Advice
//
// Serializing time zones is useful when you want to accept user configuration
// selecting a time zone to use. This might be beneficial when one cannot rely
// on a system's time zone.
//
// Note that when deserializing time zones that are IANA time zone
// identifiers, Jiff will automatically use the implicit global database to
// resolve the identifier to an actual time zone. If you do not want to use
// Jiff's global time zone database for this, you'll need to write your own
// Serde integration.
//
// [`with` attribute]: https://serde.rs/field-attrs.html#with
//
// # Example
//
// ```kotlin
// import jiff.tz.TimeZone
//
// open class Record(
//     @serde(with = "jiff.fmt.serde.tz.required")
//     public var tz: TimeZone,
// )
// val json = "{\"tz\":\"America/Nuuk\"}"
// val got: Record = fromStr(json).getOrElse { return Result.failure(it) }
// check(got.tz == TimeZone.get("America/Nuuk").getOrElse { return Result.failure(it) })
// check(toString(got).getOrElse { return Result.failure(it) } == json)
// ```
//
// # Example: serializing an unknown `TimeZone` works
//
// For example, when a time zone was created from
// [`TimeZone.system`](tz.TimeZone.system) and a system configured
// time zone could not be found. One can artifically create this situation
// with [`TimeZone.unknown`](tz.TimeZone.unknown):
//
// ```kotlin
// import jiff.tz.TimeZone
//
// open class Record(
//     @serde(with = "jiff.fmt.serde.tz.required")
//     public var tz: TimeZone,
// )
// val record = Record(tz = TimeZone.unknown())
// check(toString(record).getOrElse { return Result.failure(it) } == "{\"tz\":\"Etc/Unknown\"}")
// ```
//
// And it deserializes as well:
//
// ```kotlin
// import jiff.tz.TimeZone
//
// open class Record(
//     @serde(with = "jiff.fmt.serde.tz.required")
//     public var tz: TimeZone,
// )
// val json = "{\"tz\":\"Etc/Unknown\"}"
// val got: Record = fromStr(json).getOrElse { return Result.failure(it) }
// check(got.tz.isUnknown())
// ```
//
// An unknown time zone is "allowed" to percolate through Jiff because it's
// usually not desirable to return an error and completely fail if a system
// time zone could not be detected. On the other hand, by using a special
// `Etc / Unknown` identifier for this case, it still surfaces the fact that
// something has gone wrong.

public open class TemporalTimeZone(
    public var value: TimeZone,
) {
    public var field0: TimeZone
        get() = value
        set(v) {
            value = v
        }

    public open fun fmt(f: StringBuilder) {
        val PRINTER: DateTimePrinter = DateTimePrinter.new()
        PRINTER.printTimeZone(this.value, StdFmtWrite(f)).mapErr({ Error })
    }

    public companion object
}

/**
 * A required visitor for `TimeZone`.
 */
public open class Visitor : de.Visitor {
    public open fun expecting(f: StringBuilder) {
        f.append("a string representing a time zone via an IANA time zone identifier, fixed offset from UTC or a POSIX time zone string")
    }

    public open fun <E : de.Error> visitBytes(value: List<UByte>): Result<TimeZone, E> {
        val PARSER: DateTimeParser = DateTimeParser.new()
        return PARSER.parseTimeZone(value).mapErr(de.Error::custom)
    }

    public open fun <E : de.Error> visitStr(value: String): Result<TimeZone, E> = this.visitBytes(value.encodeToByteArray().map { it.toUByte() })

    public companion object
}

/**
 * A generic optional visitor for `TimeZone`.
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

public fun <V : de.Visitor> OptionalVisitor<V>.expecting(f: StringBuilder) {
    f.append("a string representing a time zone via an IANA time zone identifier, fixed offset from UTC or a POSIX time zone string")
}

public fun <V : de.Visitor, D : de.Deserializer> OptionalVisitor<V>.visitSome(de: D): Result<TimeZone?, Error> = de.deserializeStr(this.value).map({ it })

public fun <V : de.Visitor, E : de.Error> OptionalVisitor<V>.visitNone(): Result<TimeZone?, E> = Result.Ok<TimeZone?, E>(null)
