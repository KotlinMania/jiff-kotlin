// port-lint: source fmt/serde.rs
package io.github.kotlinmania.jiff.fmt.serde.tz

import io.github.kotlinmania.jiff.fmt.StdFmtWrite
import io.github.kotlinmania.jiff.fmt.temporal.DateTimeParser
import io.github.kotlinmania.jiff.fmt.temporal.DateTimePrinter
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.rustlang.core.fmt.Error
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.serdecore.de.Deserializer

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
// import io.github.kotlinmania.rustlang.core.result.Result
// import jiff.tz.TimeZone
// import serdejson.fromStr
// import serdejson.toString
//
// open class Record(
//     @serde(with = "jiff.fmt.serde.tz.required")
//     public var tz: TimeZone,
// )
// val json = "{\"tz\":\"America/Nuuk\"}"
// val got: Record = when (val tryResult = fromStr(json)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
// check(got.tz == when (val tryResult = TimeZone.get("America/Nuuk")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
// check(when (val tryResult = toString(got)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == json)
// return Result.Ok(Unit)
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
// import io.github.kotlinmania.rustlang.core.result.Result
// import jiff.tz.TimeZone
// import serdejson.toString
//
// open class Record(
//     @serde(with = "jiff.fmt.serde.tz.required")
//     public var tz: TimeZone,
// )
// val record = Record(tz = TimeZone.unknown())
// check(when (val tryResult = toString(record)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) } == "{\"tz\":\"Etc/Unknown\"}")
// return Result.Ok(Unit)
// ```
//
// And it deserializes as well:
//
// ```kotlin
// import io.github.kotlinmania.rustlang.core.result.Result
// import jiff.tz.TimeZone
// import serdejson.fromStr
//
// open class Record(
//     @serde(with = "jiff.fmt.serde.tz.required")
//     public var tz: TimeZone,
// )
// val json = "{\"tz\":\"Etc/Unknown\"}"
// val got: Record = when (val tryResult = fromStr(json)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
// check(got.tz.isUnknown())
// return Result.Ok(Unit)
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

    public open fun fmt(f: StringBuilder): Result<Unit, Error> {
        val PRINTER: DateTimePrinter = DateTimePrinter.new()
        return PRINTER.printTimeZone(this.value, StdFmtWrite(f)).mapErr({ Error() })
    }

    public companion object
}

/**
 * A required visitor for `TimeZone`.
 */
public open class Visitor : io.github.kotlinmania.serdecore.de.Visitor {
    public open fun expecting(f: StringBuilder): Result<Unit, Error> = run { f.append("a string representing a time zone via an IANA time zone identifier, fixed offset from UTC or a POSIX time zone string"); Result.Ok<Unit, Error>(Unit) }

    public open fun <E : io.github.kotlinmania.serde.de.Error> visitBytes(value: List<UByte>): Result<TimeZone, E> {
        val PARSER: DateTimeParser = DateTimeParser.new()
        return PARSER.parseTimeZone(value).mapErr(io.github.kotlinmania.serde.de.Error::custom)
    }

    public open fun <E : io.github.kotlinmania.serde.de.Error> visitStr(value: String): Result<TimeZone, E> = this.visitBytes(value.encodeToByteArray().map { it.toUByte() })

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

public fun <V : io.github.kotlinmania.serdecore.de.Visitor> OptionalVisitor<V>.expecting(f: StringBuilder): Result<Unit, Error> = run { f.append("a string representing a time zone via an IANA time zone identifier, fixed offset from UTC or a POSIX time zone string"); Result.Ok<Unit, Error>(Unit) }

public fun <V : io.github.kotlinmania.serdecore.de.Visitor, D : Deserializer> OptionalVisitor<V>.visitSome(de: D): Result<TimeZone?, Error> = de.deserializeStr(this.value).map({ it })

public fun <V : io.github.kotlinmania.serdecore.de.Visitor, E : io.github.kotlinmania.serde.de.Error> OptionalVisitor<V>.visitNone(): Result<TimeZone?, E> = Result.Ok<TimeZone?, E>(null)
