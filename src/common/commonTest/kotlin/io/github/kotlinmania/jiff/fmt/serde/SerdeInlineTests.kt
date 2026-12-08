// port-lint: tests fmt/serde.rs
package io.github.kotlinmania.jiff.fmt.serde

import io.github.kotlinmania.jiff.signedduration.SignedDuration
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.SpanFieldwise
import io.github.kotlinmania.jiff.spanEq
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.result.Result

// This module provides helpers to use with [Serde].
//
// Some helpers, like those for `Timestamp`, are exposed as modules meant
// to be used with Serde's [`with` attribute]. Others, like for `Span` and
// `SignedDuration`, only provide serialization helpers to be used with Serde's
// [`serializeWith` attribute].
//
// # Module hierarchy
//
// The available helpers can be more quickly understood by looking at a fully
// rendered tree of this module's hierarchy. Only the leaves of the tree are
// usable with Serde's attributes. For each leaf, the full path is spelled out for
// easy copy & paste.
//
// * [duration]
//    * [`friendly`](duration.friendly)
//        * [`compact`](duration.friendly.compact)
//            * [`jiff.fmt.serde.duration.friendly.compact.required`](duration.friendly.compact.required)
//            * [`jiff.fmt.serde.duration.friendly.compact.optional`](duration.friendly.compact.optional)
// * [span]
//    * [`friendly`](span.friendly)
//        * [`compact`](span.friendly.compact)
//            * [`jiff.fmt.serde.span.friendly.compact.required`](span.friendly.compact.required)
//            * [`jiff.fmt.serde.span.friendly.compact.optional`](span.friendly.compact.optional)
// * [timestamp]
//    * [`second`](timestamp.second)
//        * [`jiff.fmt.serde.timestamp.second.required`](timestamp.second.required)
//        * [`jiff.fmt.serde.timestamp.second.optional`](timestamp.second.optional)
//    * [`millisecond`](timestamp.millisecond)
//        * [`jiff.fmt.serde.timestamp.millisecond.required`](timestamp.millisecond.required)
//        * [`jiff.fmt.serde.timestamp.millisecond.optional`](timestamp.millisecond.optional)
//    * [`microsecond`](timestamp.millisecond)
//        * [`jiff.fmt.serde.timestamp.microsecond.required`](timestamp.microsecond.required)
//        * [`jiff.fmt.serde.timestamp.microsecond.optional`](timestamp.microsecond.optional)
//    * [`nanosecond`](timestamp.millisecond)
//        * [`jiff.fmt.serde.timestamp.nanosecond.required`](timestamp.nanosecond.required)
//        * [`jiff.fmt.serde.timestamp.nanosecond.optional`](timestamp.nanosecond.optional)
// * [tz]
//    * [`jiff.fmt.serde.tz.required`](tz.required)
//    * [`jiff.fmt.serde.tz.optional`](tz.optional)
//
// # Example: timestamps as an integer
//
// This example shows how to deserialize an integer number of seconds since the
// Unix epoch into a [`Timestamp`](Timestamp). And the reverse operation
// for serialization:
//
// ```kotlin
// import Timestamp
//
// open class Record(
//     @serde(with = "jiff.fmt.serde.timestamp.second.required")
//     public var timestamp: Timestamp,
// )
// val json = "{\"timestamp\":1517644800}"
// val got: Record = fromStr(json).getOrElse { return Result.failure(it) }
// check(got.timestamp == Timestamp.fromSecond(1517644800).getOrElse { return Result.failure(it) })
// check(toString(got).getOrElse { return Result.failure(it) } == json)
// ```
//
// # Example: optional timestamp support
//
// And this example shows how to use an `Option<Timestamp>` instead of a
// `Timestamp`. Note that in this case, we show how to roundtrip the number of
// **milliseconds** since the Unix epoch:
//
// ```kotlin
// import Timestamp
//
// open class Record(
//     @serde(with = "jiff.fmt.serde.timestamp.millisecond.optional")
//     public var timestamp: Timestamp?,
// )
// val json = "{\"timestamp\":1517644800123}"
// val got: Record = fromStr(json).getOrElse { return Result.failure(it) }
// check(got.timestamp == Timestamp.fromMillisecond(1517644800123).getOrElse { return Result.failure(it) })
// check(toString(got).getOrElse { return Result.failure(it) } == json)
// ```
//
// # Example: the "friendly" duration format
//
// The [`Span`](Span) and [`SignedDuration`](SignedDuration) types
// in this crate both implement Serde's `Serialize` and `Deserialize` traits. For
// `Serialize`, they both use the [ISO 8601 Temporal duration format], but for
// `Deserialize`, they both support the ISO 8601 Temporal duration format and
// the ["friendly" duration format] simultaneously. In order to serialize either
// type in the "friendly" format, you can either define your own serialization
// functions or use one of the convenience routines provided by this module. For
// example:
//
// ```kotlin
// import Span
//
// open class Record(
//     @serde(serializeWith = "jiff.fmt.serde.span.friendly.compact.required")
//     public var span: Span,
// )
// val json = "{\"span\":\"1 year 2 months 36 hours 1100ms\"}"
// val got: Record = fromStr(json).getOrElse { return Result.failure(it) }
// check(got.span == 1.year().months(2).hours(36).milliseconds(1100).fieldwise())
// val expected = "{\"span\":\"1y 2mo 36h 1100ms\"}"
// check(toString(got).unwrap() == expected)
// ```
//
// [Serde]: https://serde.rs/
// [`with` attribute]: https://serde.rs/field-attrs.html#with
// [`serializeWith` attribute]: https://serde.rs/field-attrs.html#serializeWith

public class SerdeInlineTests {
    @kotlin.test.Test
    public fun durationFriendlyCompactRequired() {
        open class Data(
            public var duration: SignedDuration,
        )
        val json = "{\"duration\":\"36 hours 1100ms\"}"
        val got: Data = fromStr(json).unwrap()
        check(got.duration == SignedDuration.new(36L * 60L * 60L + 1L, 100000000))
        val expected = "{\"duration\":\"36h 1s 100ms\"}"
        check(toString(got).unwrap() == expected)
    }

    @kotlin.test.Test
    public fun durationFriendlyCompactOptional() {
        open class Data(
            public var duration: SignedDuration?,
        )
        val json = "{\"duration\":\"36 hours 1100ms\"}"
        val got: Data = fromStr(json).unwrap()
        check(got.duration == SignedDuration.new(36L * 60L * 60L + 1L, 100000000))
        val expected = "{\"duration\":\"36h 1s 100ms\"}"
        check(toString(got).unwrap() == expected)
    }

    @kotlin.test.Test
    public fun spanFriendlyCompactRequired() {
        open class Data(
            public var span: Span,
        )
        val json = "{\"span\":\"1 year 2 months 36 hours 1100ms\"}"
        val got: Data = fromStr(json).unwrap()
        spanEq(got.span, 1.year().months(2).hours(36).milliseconds(1100))
        val expected = "{\"span\":\"1y 2mo 36h 1100ms\"}"
        check(toString(got).unwrap() == expected)
    }

    @kotlin.test.Test
    public fun spanFriendlyCompactOptional() {
        open class Data(
            public var span: Span?,
        )
        val json = "{\"span\":\"1 year 2 months 36 hours 1100ms\"}"
        val got: Data = fromStr(json).unwrap()
        check(got.span.map({ SpanFieldwise(it) }) == 1.year().months(2).hours(36).milliseconds(1100).fieldwise())
        val expected = "{\"span\":\"1y 2mo 36h 1100ms\"}"
        check(toString(got).unwrap() == expected)
    }

    @kotlin.test.Test
    public fun timestampSecondRequired() {
        open class Data(
            public var ts: Timestamp,
        )
        val json = "{\"ts\":1517644800}"
        val got: Data = fromStr(json).unwrap()
        check(got.ts == Timestamp.fromSecond(1517644800L).unwrap())
        check(toString(got).unwrap() == json)
    }

    @kotlin.test.Test
    public fun timestampSecondOptional() {
        open class Data(
            public var ts: Timestamp?,
        )
        val json = "{\"ts\":1517644800}"
        val got: Data = fromStr(json).unwrap()
        check(got.ts == Timestamp.fromSecond(1517644800L).unwrap())
        check(toString(got).unwrap() == json)
    }

    @kotlin.test.Test
    public fun timestampMillisecondRequired() {
        open class Data(
            public var ts: Timestamp,
        )
        val json = "{\"ts\":1517644800000}"
        val got: Data = fromStr(json).unwrap()
        check(got.ts == Timestamp.fromMillisecond(1517644800000L).unwrap())
        check(toString(got).unwrap() == json)
        val json1 = "{\"ts\":1517644800123}"
        val got1: Data = fromStr(json1).unwrap()
        check(got1.ts == Timestamp.fromMillisecond(1517644800123L).unwrap())
        check(toString(got1).unwrap() == json1)
    }

    @kotlin.test.Test
    public fun timestampMillisecondOptional() {
        open class Data(
            public var ts: Timestamp?,
        )
        val json = "{\"ts\":1517644800000}"
        val got: Data = fromStr(json).unwrap()
        check(got.ts == Timestamp.fromMillisecond(1517644800000L).unwrap())
        check(toString(got).unwrap() == json)
        val json1 = "{\"ts\":1517644800123}"
        val got1: Data = fromStr(json1).unwrap()
        check(got1.ts == Timestamp.fromMillisecond(1517644800123L).unwrap())
        check(toString(got1).unwrap() == json1)
    }

    @kotlin.test.Test
    public fun timestampMicrosecondRequired() {
        open class Data(
            public var ts: Timestamp,
        )
        val json = "{\"ts\":1517644800000000}"
        val got: Data = fromStr(json).unwrap()
        check(got.ts == Timestamp.fromMicrosecond(1517644800000000L).unwrap())
        check(toString(got).unwrap() == json)
        val json1 = "{\"ts\":1517644800123456}"
        val got1: Data = fromStr(json1).unwrap()
        check(got1.ts == Timestamp.fromMicrosecond(1517644800123456L).unwrap())
        check(toString(got1).unwrap() == json1)
    }

    @kotlin.test.Test
    public fun timestampMicrosecondOptional() {
        open class Data(
            public var ts: Timestamp?,
        )
        val json = "{\"ts\":1517644800000000}"
        val got: Data = fromStr(json).unwrap()
        check(got.ts == Timestamp.fromMicrosecond(1517644800000000L).unwrap())
        check(toString(got).unwrap() == json)
        val json1 = "{\"ts\":1517644800123456}"
        val got1: Data = fromStr(json1).unwrap()
        check(got1.ts == Timestamp.fromMicrosecond(1517644800123456L).unwrap())
        check(toString(got1).unwrap() == json1)
    }

    @kotlin.test.Test
    public fun timestampNanosecondRequired() {
        open class Data(
            public var ts: Timestamp,
        )
        val json = "{\"ts\":1517644800000000000}"
        val got: Data = fromStr(json).unwrap()
        check(got.ts == Timestamp.fromNanosecond(I128(0x0L, 0x150fc1e79f380000uL)).unwrap())
        check(toString(got).unwrap() == json)
        val json1 = "{\"ts\":1517644800123456789}"
        val got1: Data = fromStr(json1).unwrap()
        check(got1.ts == Timestamp.fromNanosecond(I128(0x0L, 0x150fc1e7a693cd15uL)).unwrap())
        check(toString(got1).unwrap() == json1)
    }

    @kotlin.test.Test
    public fun timestampNanosecondOptional() {
        open class Data(
            public var ts: Timestamp?,
        )
        val json = "{\"ts\":1517644800000000000}"
        val got: Data = fromStr(json).unwrap()
        check(got.ts == Timestamp.fromNanosecond(I128(0x0L, 0x150fc1e79f380000uL)).unwrap())
        check(toString(got).unwrap() == json)
        val json1 = "{\"ts\":1517644800123456789}"
        val got1: Data = fromStr(json1).unwrap()
        check(got1.ts == Timestamp.fromNanosecond(I128(0x0L, 0x150fc1e7a693cd15uL)).unwrap())
        check(toString(got1).unwrap() == json1)
    }
}
