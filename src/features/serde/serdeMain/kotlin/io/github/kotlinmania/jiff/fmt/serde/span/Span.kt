// port-lint: source fmt/serde.rs
package io.github.kotlinmania.jiff.fmt.serde.span

import io.github.kotlinmania.jiff.fmt.StdFmtWrite
import io.github.kotlinmania.jiff.fmt.friendly.printer.Designator
import io.github.kotlinmania.jiff.fmt.temporal.SpanPrinter
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.rustlang.core.fmt.Error
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.serdecore.ser.Serializer

// Convenience routines for serializing [`Span`](Span) values.
//
// These convenience routines exist because the `Serialize` implementation for
// `Span` always uses the ISO 8601 duration format. These routines provide a
// way to use the "[friendly](fmt.friendly)" format.
//
// Only serialization routines are provided because a `Span`s `Deserialize`
// implementation automatically handles both the ISO 8601 duration format and
// the "friendly" format.
//
// # Advice
//
// The `Serialize` implementation uses ISO 8601 because it is a widely
// accepted interchange format for communicating durations. If you need to
// inter-operate with other systems, it is almost certainly the correct choice.
//
// The "friendly" format does not adhere to any universal specified format.
// However, it is perhaps easier to read, and crucially, unambiguously
// represents all components of a `Span` faithfully. (In contrast, the ISO
// 8601 format always normalizes sub-second durations into fractional seconds,
// which means durations like `1100ms` and `1s100ms` are alwasys considered
// equivalent.)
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
// import jiff.Span
// import jiff.ToSpan
// import jiff.fmt.StdFmtWrite
// import jiff.fmt.friendly.Designator
// import jiff.fmt.friendly.Spacing
// import jiff.fmt.friendly.SpanPrinter
// import serde.Serializer
// import serdejson.fromStr
// import serdejson.toString
//
// open class Data(
//     @serde(serializeWith = "customFriendly")
//     public var duration: Span,
// )
// fun <S : Serializer> customFriendly(span: Span, se: S): Result<Ok, Error> {
//     open class Custom(public var value: Span) {
//         public var field0: Span
//             get() = value
//             set(v) {
//                 value = v
//             }
//
//         public open fun fmt(f: StringBuilder): Result<Unit, Error> {
//             var PRINTER: SpanPrinter = SpanPrinter.new().designator(Designator.Verbose).commaAfterDesignator(true).spacing(Spacing.BetweenUnitsAndDesignators).hoursMinutesSeconds(true).precision(3)
//             return PRINTER.printSpan(this.value, StdFmtWrite(f)).mapErr({ Error() })
//         }
//     }
//     return se.collectStr(Custom(span))
// }
// val json = "{\"duration\": \"1 year 2 months 36 hours 1100ms\"}"
// val got: Data = fromStr(json).unwrap()
// check(got.duration == 1.year().months(2).hours(36).milliseconds(1100).fieldwise())
// val expected = "{\"duration\":\"1 year, 2 months, 36:00:01.100\"}"
// check(toString(got).unwrap() == expected)
// ```
//
// Recall from above that you only need a custom serialization routine
// for this. Namely, deserialization automatically supports parsing all
// configuration options for serialization unconditionally.

public open class CompactSpan(
    public var value: Span,
) {
    public var field0: Span
        get() = value
        set(v) {
            value = v
        }

    public open fun fmt(f: StringBuilder): Result<Unit, Error> {
        val PRINTER: SpanPrinter = friendly.SpanPrinter.new().designator(friendly.Designator.Compact)
        return PRINTER.printSpan(this.value, StdFmtWrite(f)).mapErr({ Error() })
    }

    public companion object
}

/**
 * Serialize a required `Span` in the [friendly] duration format
 * using compact designators.
 */
public fun <S : Serializer> required(span: Span, se: S): Result<Ok, Error> = se.collectStr(CompactSpan(span))

/**
 * Serialize an optional `Span` in the [friendly] duration
 * format using compact designators.
 */
public fun <S : Serializer> optional(span: Span?, se: S): Result<Ok, Error> =
    when (val matchVal = span!!) {
        null -> se.serializeNone()
        else -> {
            val span1 = matchVal
            required(span1, se)
        }
    }
