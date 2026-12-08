// port-lint: tests fmt/offset.rs
package io.github.kotlinmania.jiff.fmt.offset

import io.github.kotlinmania.insta.assertDebugSnapshot
import io.github.kotlinmania.insta.runtime.assertSnapshot
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.util.rangeint.Ri8
import io.github.kotlinmania.jiff.util.t.Sign
import io.github.kotlinmania.jiff.util.t.c

// This module provides facilities for parsing time zone offsets.
//
// The parsing here follows primarily from [RFC 3339] and [ISO 8601], but also
// from [Temporal's hybrid grammar].
//
// [RFC 3339]: https://www.rfc-editor.org/rfc/rfc3339
// [ISO 8601]: https://www.iso.org/iso-8601-date-and-time-format.html
// [Temporal's hybrid grammar]: https://tc39.es/proposal-temporal/#sec-temporal-iso8601grammar

public class OffsetInlineTests {
    @kotlin.test.Test
    public fun okZulu() {
        val p = { input -> Parser.new().parse(input).unwrap() }
        assertDebugSnapshot(p("Z".encodeToByteArray()), "\n        Parsed {\n            value: ParsedOffset {\n                kind: Zulu,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("z".encodeToByteArray()), "\n        Parsed {\n            value: ParsedOffset {\n                kind: Zulu,\n            },\n            input: \"\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun okNumeric() {
        val p = { input -> Parser.new().parse(input).unwrap() }
        assertDebugSnapshot(p("-05".encodeToByteArray()), "\n        Parsed {\n            value: ParsedOffset {\n                kind: Numeric(\n                    -05,\n                ),\n            },\n            input: \"\",\n        }\n        ")
    }

    // Successful parse tests where the offset ends at the end of the string.
    @kotlin.test.Test
    public fun okNumericComplete() {
        val p = { input -> Parser.new().parseNumeric(input).unwrap() }
        assertDebugSnapshot(p("-05".encodeToByteArray()), "\n        Parsed {\n            value: -05,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("+05".encodeToByteArray()), "\n        Parsed {\n            value: +05,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("+25:59".encodeToByteArray()), "\n        Parsed {\n            value: +25:59,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("+2559".encodeToByteArray()), "\n        Parsed {\n            value: +25:59,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("+25:59:59".encodeToByteArray()), "\n        Parsed {\n            value: +25:59:59,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("+255959".encodeToByteArray()), "\n        Parsed {\n            value: +25:59:59,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("+25:59:59.999".encodeToByteArray()), "\n        Parsed {\n            value: +25:59:59.999,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("+25:59:59,999".encodeToByteArray()), "\n        Parsed {\n            value: +25:59:59.999,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("+255959.999".encodeToByteArray()), "\n        Parsed {\n            value: +25:59:59.999,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("+255959,999".encodeToByteArray()), "\n        Parsed {\n            value: +25:59:59.999,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("+25:59:59.999999999".encodeToByteArray()), "\n        Parsed {\n            value: +25:59:59.999999999,\n            input: \"\",\n        }\n        ")
    }

    // Successful parse tests where the offset ends before the end of the
    // string.
    @kotlin.test.Test
    public fun okNumericIncomplete() {
        val p = { input -> Parser.new().parseNumeric(input).unwrap() }
        assertDebugSnapshot(p("-05a".encodeToByteArray()), "\n        Parsed {\n            value: -05,\n            input: \"a\",\n        }\n        ")
        assertDebugSnapshot(p("-05:12a".encodeToByteArray()), "\n        Parsed {\n            value: -05:12,\n            input: \"a\",\n        }\n        ")
        assertDebugSnapshot(p("-05:12.".encodeToByteArray()), "\n        Parsed {\n            value: -05:12,\n            input: \".\",\n        }\n        ")
        assertDebugSnapshot(p("-05:12,".encodeToByteArray()), "\n        Parsed {\n            value: -05:12,\n            input: \",\",\n        }\n        ")
        assertDebugSnapshot(p("-0512a".encodeToByteArray()), "\n        Parsed {\n            value: -05:12,\n            input: \"a\",\n        }\n        ")
        assertDebugSnapshot(p("-0512:".encodeToByteArray()), "\n        Parsed {\n            value: -05:12,\n            input: \":\",\n        }\n        ")
        assertDebugSnapshot(p("-05:12:34a".encodeToByteArray()), "\n        Parsed {\n            value: -05:12:34,\n            input: \"a\",\n        }\n        ")
        assertDebugSnapshot(p("-05:12:34.9a".encodeToByteArray()), "\n        Parsed {\n            value: -05:12:34.9,\n            input: \"a\",\n        }\n        ")
        assertDebugSnapshot(p("-05:12:34.9.".encodeToByteArray()), "\n        Parsed {\n            value: -05:12:34.9,\n            input: \".\",\n        }\n        ")
        assertDebugSnapshot(p("-05:12:34.9,".encodeToByteArray()), "\n        Parsed {\n            value: -05:12:34.9,\n            input: \",\",\n        }\n        ")
    }

    // An empty string is invalid. The parser is written from the perspective
    // that if it's called, then the caller expects a numeric UTC offset at
    // that position.
    @kotlin.test.Test
    public fun errNumericEmpty() {
        assertSnapshot(Parser.new().parseNumeric("".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "failed to parse sign in UTC numeric offset \"\": expected UTC numeric offset, but found end of input")
    }

    // A numeric offset always has to begin with a '+' or a '-'.
    @kotlin.test.Test
    public fun errNumericNotsign() {
        assertSnapshot(Parser.new().parseNumeric("*".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "failed to parse sign in UTC numeric offset \"*\": expected '+' or '-' sign at start of UTC numeric offset, but found \"*\" instead")
    }

    // The hours component must be at least two bytes.
    @kotlin.test.Test
    public fun errNumericHoursTooShort() {
        assertSnapshot(Parser.new().parseNumeric("+a".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "failed to parse hours in UTC numeric offset \"+a\": expected two digit hour after sign, but found end of input")
    }

    // The hours component must be at least two ASCII digits.
    @kotlin.test.Test
    public fun errNumericHoursInvalidDigits() {
        assertSnapshot(Parser.new().parseNumeric("+ab".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "failed to parse hours in UTC numeric offset \"+ab\": failed to parse \"ab\" as hours (a two digit integer): invalid digit, expected 0-9 but got a")
    }

    // The hours component must be in range.
    @kotlin.test.Test
    public fun errNumericHoursOutOfRange() {
        assertSnapshot(Parser.new().parseNumeric("-26".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "failed to parse hours in UTC numeric offset \"-26\": offset hours are not valid: parameter 'hours' with value 26 is not in the required range of 0..=25")
    }

    // The minutes component must be at least two bytes.
    @kotlin.test.Test
    public fun errNumericMinutesTooShort() {
        assertSnapshot(Parser.new().parseNumeric("+05:a".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "failed to parse minutes in UTC numeric offset \"+05:a\": expected two digit minute after hours, but found end of input")
    }

    // The minutes component must be at least two ASCII digits.
    @kotlin.test.Test
    public fun errNumericMinutesInvalidDigits() {
        assertSnapshot(Parser.new().parseNumeric("+05:ab".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "failed to parse minutes in UTC numeric offset \"+05:ab\": failed to parse \"ab\" as minutes (a two digit integer): invalid digit, expected 0-9 but got a")
    }

    // The minutes component must be in range.
    @kotlin.test.Test
    public fun errNumericMinutesOutOfRange() {
        assertSnapshot(Parser.new().parseNumeric("-05:60".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "failed to parse minutes in UTC numeric offset \"-05:60\": minutes are not valid: parameter 'minutes' with value 60 is not in the required range of 0..=59")
    }

    // The seconds component must be at least two bytes.
    @kotlin.test.Test
    public fun errNumericSecondsTooShort() {
        assertSnapshot(Parser.new().parseNumeric("+05:30:a".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "failed to parse seconds in UTC numeric offset \"+05:30:a\": expected two digit second after hours, but found end of input")
    }

    // The seconds component must be at least two ASCII digits.
    @kotlin.test.Test
    public fun errNumericSecondsInvalidDigits() {
        assertSnapshot(Parser.new().parseNumeric("+05:30:ab".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "failed to parse seconds in UTC numeric offset \"+05:30:ab\": failed to parse \"ab\" as seconds (a two digit integer): invalid digit, expected 0-9 but got a")
    }

    // The seconds component must be in range.
    @kotlin.test.Test
    public fun errNumericSecondsOutOfRange() {
        assertSnapshot(Parser.new().parseNumeric("-05:30:60".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "failed to parse seconds in UTC numeric offset \"-05:30:60\": time zone offset seconds are not valid: parameter 'seconds' with value 60 is not in the required range of 0..=59")
    }

    // The fraction component, if present as indicated by a separator, must be
    // non-empty.
    @kotlin.test.Test
    public fun errNumericFractionNonEmpty() {
        assertSnapshot(Parser.new().parseNumeric("-05:30:44.".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "failed to parse fractional nanoseconds in UTC numeric offset \"-05:30:44.\": found decimal after seconds component, but did not find any decimal digits after decimal")
        assertSnapshot(Parser.new().parseNumeric("-05:30:44,".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "failed to parse fractional nanoseconds in UTC numeric offset \"-05:30:44,\": found decimal after seconds component, but did not find any decimal digits after decimal")
        // Instead of end-of-string, add invalid digit.
        assertSnapshot(Parser.new().parseNumeric("-05:30:44.a".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "failed to parse fractional nanoseconds in UTC numeric offset \"-05:30:44.a\": found decimal after seconds component, but did not find any decimal digits after decimal")
        assertSnapshot(Parser.new().parseNumeric("-05:30:44,a".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "failed to parse fractional nanoseconds in UTC numeric offset \"-05:30:44,a\": found decimal after seconds component, but did not find any decimal digits after decimal")
        // And also test basic format.
        assertSnapshot(Parser.new().parseNumeric("-053044.a".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "failed to parse fractional nanoseconds in UTC numeric offset \"-053044.a\": found decimal after seconds component, but did not find any decimal digits after decimal")
        assertSnapshot(Parser.new().parseNumeric("-053044,a".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "failed to parse fractional nanoseconds in UTC numeric offset \"-053044,a\": found decimal after seconds component, but did not find any decimal digits after decimal")
    }

    // A special case where it is clear that sub-minute precision has been
    // requested, but that it is has been forcefully disabled. This error is
    // meant to make what is likely a subtle failure mode more explicit.
    @kotlin.test.Test
    public fun errNumericSubminuteDisabledButDesired() {
        assertSnapshot(Parser.new().subminute(false).parseNumeric("-05:59:32".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "subminute precision for UTC numeric offset \"-05:59:32\" is not enabled in this context (must provide only integral minutes)")
    }

    // Another special case where Zulu parsing has been explicitly disabled,
    // but a Zulu string was found.
    @kotlin.test.Test
    public fun errZuluDisabledButDesired() {
        assertSnapshot(Parser.new().zulu(false).parse("Z".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "found \"Z\" in \"Z\" where a numeric UTC offset was expected (this context does not permit the Zulu offset)")
        assertSnapshot(Parser.new().zulu(false).parse("z".encodeToByteArray().map { it.toUByte() }).unwrapErr(), "found \"z\" in \"z\" where a numeric UTC offset was expected (this context does not permit the Zulu offset)")
    }

    // Once a `Numeric` has been parsed, it is almost possible to assume that
    // it can be infallibly converted to an `Offset`. The one case where this
    // isn't true is when there is a fractional nanosecond part along with
    // maximal
    @kotlin.test.Test
    public fun errNumericTooBigForOffset() {
        val numeric = Numeric(sign = Sign.MAX_SELF, hours = Ri8.MAX_SELF, minutes = Ri8.MAX_SELF, seconds = Ri8.MAX_SELF, nanoseconds = c(499999999L).rinto())
        check(numeric.toOffset().unwrap() == Offset.MAX)
        val numeric1 = Numeric(sign = Sign.MAX_SELF, hours = Ri8.MAX_SELF, minutes = Ri8.MAX_SELF, seconds = Ri8.MAX_SELF, nanoseconds = c(500000000L).rinto())
        assertSnapshot(numeric1.toOffset().unwrapErr(), "due to precision loss, UTC offset '+25:59:59.5' is rounded to a value that is out of bounds: parameter 'offset-seconds' with value 1 is not in the required range of -93599..=93599")
    }

    // Same as numericTooBigForOffset, but at the minimum boundary.
    @kotlin.test.Test
    public fun errNumericTooSmallForOffset() {
        val numeric = Numeric(sign = Sign.MIN_SELF, hours = Ri8.MAX_SELF, minutes = Ri8.MAX_SELF, seconds = Ri8.MAX_SELF, nanoseconds = c(499999999L).rinto())
        check(numeric.toOffset().unwrap() == Offset.MIN)
        val numeric1 = Numeric(sign = Sign.MIN_SELF, hours = Ri8.MAX_SELF, minutes = Ri8.MAX_SELF, seconds = Ri8.MAX_SELF, nanoseconds = c(500000000L).rinto())
        assertSnapshot(numeric1.toOffset().unwrapErr(), "due to precision loss, UTC offset '-25:59:59.5' is rounded to a value that is out of bounds: parameter 'offset-seconds' with value 1 is not in the required range of -93599..=93599")
    }
}
