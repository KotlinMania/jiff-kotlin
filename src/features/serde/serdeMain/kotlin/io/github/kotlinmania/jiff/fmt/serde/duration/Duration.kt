// port-lint: source fmt/serde.rs
package io.github.kotlinmania.jiff.fmt.serde.duration

import io.github.kotlinmania.jiff.fmt.StdFmtWrite
import io.github.kotlinmania.jiff.fmt.friendly.printer.Designator
import io.github.kotlinmania.jiff.fmt.temporal.SpanPrinter
import io.github.kotlinmania.jiff.signedduration.SignedDuration
import io.github.kotlinmania.rustlang.core.fmt.Error
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.serdecore.ser.Serializer

// Convenience routines for serializing [`SignedDuration`](SignedDuration)
// values.
//
// These convenience routines exist because the `Serialize` implementation for
// `SignedDuration` always uses the ISO 8601 duration format. These routines
// provide a way to use the "[friendly](fmt.friendly)" format.
//
// Only serialization routines are provided because a `SignedDuration`s
// `Deserialize` implementation automatically handles both the ISO 8601
// duration format and the "friendly" format.
//
// # Advice
//
// The `Serialize` implementation uses ISO 8601 because it is a widely
// accepted interchange format for communicating durations. If you need to
// inter-operate with other systems, it is almost certainly the correct
// choice.
//
// The "friendly" format does not adhere to any universal specified format.
// However, it is perhaps easier to read. Beyond that, its utility for
// `SignedDuration` is somewhat less compared to [`Span`](Span), since
// for `Span`, the friendly format preserves all components of the `Span`
// faithfully. But a `SignedDuration` is just a 96-bit integer of nanoseconds,
// so there are no individual components to preserve. Still, even with a
// `SignedDuration`, you might prefer the friendly format.
//
// # Available routines
//
// A [`SpanPrinter`](fmt.friendly.SpanPrinter) has a lot of different
// configuration options. The convenience routines provided by this module
// only cover a small space of those options since it isn't feasible to
// provide a convenience routine for every possible set of configuration
// options.
//
// While more convenience routines could be added (please file an issue), only
// the most common or popular such routines can be feasibly added. So in the
// case where a convenience routine isn't available for the configuration you
// want, you can very easily define your own `serializeWith` routine.
//
// The recommended approach is to define a function and a type that
// implements the `std.fmt.Display` trait. This way, if a serializer can
// efficiently support `Display` implementations, then an allocation can be
// avoided.
//
// ```kotlin
// import io.github.kotlinmania.rustlang.core.fmt.Error
// import io.github.kotlinmania.rustlang.core.result.Result
// import jiff.SignedDuration
// import jiff.fmt.StdFmtWrite
// import jiff.fmt.friendly.SpanPrinter
// import serde.Serializer
// import serdejson.fromStr
// import serdejson.toString
//
// open class Data(
//     @serde(serializeWith = "customFriendly")
//     public var duration: SignedDuration,
// )
// fun <S : Serializer> customFriendly(duration: SignedDuration, se: S): Result<Ok, Error> {
//     open class Custom(public var value: SignedDuration) {
//         public var field0: SignedDuration
//             get() = value
//             set(v) {
//                 value = v
//             }
//
//         public open fun fmt(f: StringBuilder): Result<Unit, Error> {
//             var PRINTER: SpanPrinter = SpanPrinter.new().hoursMinutesSeconds(true).precision(3)
//             return PRINTER.printDuration(this.value, StdFmtWrite(f)).mapErr({ Error() })
//         }
//     }
//     return se.collectStr(Custom(duration))
// }
// val json = "{\"duration\": \"36 hours 1100ms\"}"
// val got: Data = fromStr(json).unwrap()
// check(got.duration == SignedDuration.new(36 * 60 * 60 + 1, 100000000))
// val expected = "{\"duration\":\"36:00:01.100\"}"
// check(toString(got).unwrap() == expected)
// ```
//
// Recall from above that you only need a custom serialization routine
// for this. Namely, deserialization automatically supports parsing all
// configuration options for serialization unconditionally.

public open class CompactDuration(
    public var value: SignedDuration,
) {
    public var field0: SignedDuration
        get() = value
        set(v) {
            value = v
        }

    public open fun fmt(f: StringBuilder): Result<Unit, Error> {
        val PRINTER: SpanPrinter = friendly.SpanPrinter.new().designator(friendly.Designator.Compact)
        return PRINTER.printDuration(this.value, StdFmtWrite(f)).mapErr({ Error() })
    }

    public companion object
}

/**
 * Serialize a required `SignedDuration` in the [friendly]
 * duration format using compact designators.
 */
public fun <S : Serializer> required(duration: SignedDuration, se: S): Result<Ok, Error> = se.collectStr(CompactDuration(duration))

/**
 * Serialize an optional `SignedDuration` in the [friendly]
 * duration format using compact designators.
 */
public fun <S : Serializer> optional(duration: SignedDuration?, se: S): Result<Ok, Error> =
    when (val matchVal = duration!!) {
        null -> se.serializeNone()
        else -> {
            val duration1 = matchVal
            required(duration1, se)
        }
    }
