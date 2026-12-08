package io.github.kotlinmania.jiff.fmt.temporal

import io.github.kotlinmania.insta.runtime.assertSnapshot
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.Unit

// A hybrid format derived from [RFC 3339], [RFC 9557] and [ISO 8601].
//
// This module provides an implementation of the [Temporal ISO 8601 grammar]. The
// API is spread out over parsers and printers for datetimes and spans.
//
// Note that for most use cases, you should be using the corresponding
// [`Display`](std.fmt.Display) or [`FromStr`](std.str.FromStr) trait
// implementations for printing and parsing respectively. This module provides
// a "lower level" API for configuring the behavior of printing and parsing,
// including the ability to parse from byte strings (i.e., `[UByte]`).
//
// # Date and time format
//
// The specific format supported depends on what kind of type you're trying to
// parse into. Here are some examples to give a general idea:
//
// * `02: 21: 58` parses into a [civil.Time].
// * `2020 - 08 - 21` parses into a [civil.Date].
// * `2020 - 08 - 21T02: 21: 58` and `2020 - 08 - 21 02: 21: 58` both parse into a
//  [civil.DateTime].
// * `2020 - 08 - 21T02: 21: 58 - 04` parses into an [Timestamp].
// * `2020 - 08 - 21T02: 21: 58 - 04[America / NewYork]` parses into a [Zoned].
//
// Smaller types can generally be parsed from strings representing a bigger type.
// For example, a `civil.Date` can be parsed from `2020 - 08 - 21T02: 21: 58`.
//
// As mentioned above, the datetime format supported by Jiff is a hybrid of the
// "best" parts of [RFC 3339], [RFC 9557] and [ISO 8601]. Generally speaking, [RFC
// 3339] and [RFC 9557] are supported in their entirety, but not all of ISO 8601
// is. For example, `2024 - 06 - 16T10.5` is a valid ISO 8601 datetime, but isn't
// supported by Jiff. (Only fractional seconds are supported.)
//
// Some additional details worth noting:
//
// * Parsing `Zoned` values requires a datetime string with a time zone
// annotation like `[America / NewYork]` or `[- 07: 00]`. If you need to parse a
// datetime without a time zone annotation (but with an offset), then you should
// parse it as an [Timestamp]. From there, it can be converted to a `Zoned` via
// [Timestamp.toZoned].
// * When parsing `Zoned` values, ambiguous datetimes are handled via the
// [DateTimeParser.disambiguation] configuration. By default, a "compatible"
// mode is used where the earlier time is selected in a backward transition, while
// the later time is selected in a forward transition.
// * When parsing `Zoned` values, conflicts between the offset and the time zone
// in the datetime string are handled via the [DateTimeParser.offsetConflict]
// configuration. By default, any inconsistency between the offset and the time
// zone results in a parse error.
// * When parsing civil types like `civil.DateTime`, it's always an error if the
// datetime string has a `Z` (Zulu) offset. It's an error since interpreting such
// strings as civil time is usually a bug.
// * In all cases, the `T` designator separating the date and time may be an ASCII
// space instead.
//
// The complete datetime format supported is described by the
// [Temporal ISO 8601 grammar].
//
// # Span format
//
// To a first approximation, the span format supported roughly corresponds to this
// regular expression:
//
// ```text
// P(\d+y)?(\d+m)?(\d+w)?(\d+d)?(T(\d+h)?(\d+m)?(\d+s)?)?
// ```
//
// But there are some details not easily captured by a simple regular expression:
//
// * At least one unit must be specified. To write a zero span, specify `0` for
// any unit. For example, `P0d` and `PT0s` are equivalent.
// * The format is case insensitive. The printer will by default capitalize all
// designators, but the unit designators can be configured to use lowercase with
// [SpanPrinter.lowercase]. For example, `P3y1m10dT5h` instead of
// `P3Y1M10DT5H`. You might prefer lowercase since you may find it easier to read.
// However, it is an extension to ISO 8601 and isn't as broadly supported.
// * Hours, minutes or seconds may be fractional. And the only units that may be
// fractional are the lowest units.
// * A span like `P99999999999y` is invalid because it exceeds the allowable range
// of time representable by a [Span].
//
// This is, roughly speaking, a subset of what [ISO 8601] specifies. It isn't
// strictly speaking a subset since Jiff (like Temporal) permits week units to be
// mixed with other units.
//
// Here are some examples:
//
// ```kotlin
// import Unit
// import io.github.kotlinmania.rustlang.core.result.Result
// import span.Span
//
// val spans = listOf(Pair("P40D", 40.days()), Pair("P1y1d", 1.year().days(1)), Pair("P3dT4h59m", 3.days().hours(4).minutes(59)), Pair("PT2H30M", 2.hours().minutes(30)), Pair("P1m", 1.month()), Pair("P1w", 1.week()), Pair("P1w4d", 1.week().days(4)), Pair("PT1m", 1.minute()), Pair("PT0.0021s", 2.milliseconds().microseconds(100)), Pair("PT0s", 0.seconds()), Pair("P0d", 0.seconds()), Pair("P1y1m1dT1h1m1.1s", 1.year().months(1).days(1).hours(1).minutes(1).seconds(1).milliseconds(100)))
// for ((string, span) in spans) {
//     val parsed: Span = when (val tryResult = string.parse(Span.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
//     check(span.fieldwise() == parsed.fieldwise())
// }
// return Result.Ok(Unit)
// ```
//
// One can also parse ISO 8601 durations into a [SignedDuration], but units are
// limited to hours or smaller:
//
// ```kotlin
// import SignedDuration
// import Unit
// import io.github.kotlinmania.rustlang.core.result.Result
//
// val durations = listOf(Pair("PT2H30M", SignedDuration.fromSecs(2 * 60 * 60 + 30 * 60)), Pair("PT2.5h", SignedDuration.fromSecs(2 * 60 * 60 + 30 * 60)), Pair("PT1m", SignedDuration.fromMins(1)), Pair("PT1.5m", SignedDuration.fromSecs(90)), Pair("PT0.0021s", SignedDuration.new(0, 2100000)), Pair("PT0s", SignedDuration.ZERO), Pair("PT0.000000001s", SignedDuration.fromNanos(1)))
// for ((string, duration) in durations) {
//     val parsed: SignedDuration = when (val tryResult = string.parse(SignedDuration.parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
//     check(duration == parsed)
// }
// return Result.Ok(Unit)
// ```
//
// The complete span format supported is described by the [Temporal ISO 8601
// grammar].
//
// # Differences with Temporal
//
// Jiff implements Temporal's grammar pretty closely, but there are a few
// differences at the time of writing. It is a specific goal that all differences
// should be rooted in what Jiff itself supports, and not in the grammar itself.
//
// * The maximum UTC offset value expressible is `25: 59: 59` in Jiff, where as in
// Temporal it's `23: 59: 59.999999999`. Jiff supports a slightly bigger maximum
// to account for all valid values of POSIX time zone strings. Jiff also lacks
// nanosecond precision for UTC offsets, as it's not clear how useful that is in
// practice.
// * Jiff doesn't support a datetime range as big as Temporal. For example,
// in Temporal, `+ 202024 - 06 - 14T17: 30[America / NewYork]` is valid. But in Jiff,
// since the maximum supported year is `9999`, parsing will fail. Jiff's datetime
// range may be expanded in the future, but it is a non-goal to match Temporal's
// range precisely.
// * Jiff doesn't support RFC 9557 calendar annotations because Jiff only supports
// the Gregorian calendar.
//
// There is some more [background on Temporal's format] available.
//
// [Temporal ISO 8601 grammar]: https://tc39.es/proposal-temporal/#sec-temporal-iso8601grammar
// [RFC 3339]: https://www.rfc-editor.org/rfc/rfc3339
// [RFC 9557]: https://www.rfc-editor.org/rfc/rfc9557.html
// [ISO 8601]: https://www.iso.org/iso-8601-date-and-time-format.html
// [background on Temporal's format]: https://github.com/tc39/proposal-temporal/issues/2843

public class TemporalInlineTests {
    // This test ensures that strings like `2024 - 07 - 15 + 02` fail to parse.
    // Note though that `2024 - 07 - 15[America / NewYork]` is okay!
    @kotlin.test.Test
    public fun errTemporalDatetimeOffset() {
        assertSnapshot(DateTimeParser.new().parseDate("2024-07-15+02".encodeToByteArray()).unwrapErr(), "parsed value '2024-07-15', but unparsed input \"+02\" remains (expected no unparsed input)")
        assertSnapshot(DateTimeParser.new().parseDate("2024-07-15-02".encodeToByteArray()).unwrapErr(), "parsed value '2024-07-15', but unparsed input \"-02\" remains (expected no unparsed input)")
    }

    @kotlin.test.Test
    public fun yearZero() {
        assertSnapshot(DateTimeParser.new().parseDate("0000-01-01").unwrap(), "0000-01-01")
        assertSnapshot(DateTimeParser.new().parseDate("+000000-01-01").unwrap(), "0000-01-01")
        assertSnapshot(DateTimeParser.new().parseDate("-000000-01-01").unwrapErr(), "failed to parse year in date \"-000000-01-01\": year zero must be written without a sign or a positive sign, but not a negative sign")
    }

    // Regression test for: https://github.com/BurntSushi/jiff/issues/59
    @kotlin.test.Test
    public fun fractionalDurationRoundtrip() {
        val span1: Span = "Pt843517081,1H".parse().unwrap()
        val span2: Span = span1.toString().parse().unwrap()
        check(span1.total(Unit.Hour).unwrap() == span2.total(Unit.Hour).unwrap())
    }
}
