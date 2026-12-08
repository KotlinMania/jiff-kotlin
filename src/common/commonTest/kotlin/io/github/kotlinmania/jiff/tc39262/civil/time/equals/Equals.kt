// port-lint: tests tests/tc39_262/civil/time/equals.rs
package io.github.kotlinmania.jiff.tc39262.civil.time.equals

import io.github.kotlinmania.rustlang.core.result.Result

public class EqualsTests {
    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/equals/argument-string-calendar-annotation-invalid-key.js
     */
    @kotlin.test.Test
    public fun argumentStringCalendarAnnotationInvalidKey() {
        val strings = listOf("00:00[U-CA=iso8601]", "T00:00[U-CA=iso8601]", "1970-01-01T00:00[U-CA=iso8601]", "00:00[u-CA=iso8601]", "T00:00[u-CA=iso8601]", "1970-01-01T00:00[u-CA=iso8601]", "00:00[FOO=bar]", "T00:00[FOO=bar]", "1970-01-01T00:00[FOO=bar]")
        for (string in strings) {
            check(string.parse<Time>().isErr()) { "$string should fail to parse as `Time`" }
        }
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/equals/argument-string-date-with-utc-offset.js
     */
    @kotlin.test.Test
    public fun argumentStringDateWithUtcOffset() {
        val valid = listOf("12:34:56.987654321+00:00", "12:34:56.987654321+00:00[UTC]", "12:34:56.987654321+00:00[!UTC]", "12:34:56.987654321-02:30[America/St_Johns]", "1976-11-18T12:34:56.987654321+00:00", "1976-11-18T12:34:56.987654321+00:00[UTC]", "1976-11-18T12:34:56.987654321+00:00[!UTC]", "1976-11-18T12:34:56.987654321-02:30[America/St_Johns]")
        for (string in valid) {
            val got: Time = string.parse().unwrap()
            check(got == time(12, 34, 56, 987654321))
        }
        val invalid = listOf("2022-09-15Z", "2022-09-15Z[UTC]", "2022-09-15Z[Europe/Vienna]", "2022-09-15+00:00", "2022-09-15+00:00[UTC]", "2022-09-15-02:30", "2022-09-15-02:30[America/St_Johns]")
        for (string1 in invalid) {
            check(string1.parse<Time>().isErr()) { "expected $string to fail to parse as `Time`" }
        }
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/equals/argument-string-no-implicit-midnight.js
     */
    @kotlin.test.Test
    public fun argumentStringNoImplicitMidnight() {
        check("2019-10-01".parse<Time>().isErr())
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/equals/argument-string-time-separators.js
     */
    @kotlin.test.Test
    public fun argumentStringTimeSeparators() {
        val tests = listOf("1976-11-18T12:34:56.987654321", "1976-11-18t12:34:56.987654321", "1976-11-18 12:34:56.987654321", "T12:34:56.987654321", "t12:34:56.987654321")
        for (string in tests) {
            val t: Time = string.parse().unwrap()
            check(t == time(12, 34, 56, 987654321))
        }
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/equals/argument-string-time-zone-annotation.js
     */
    @kotlin.test.Test
    public fun argumentStringTimeZoneAnnotation() {
        val tests = listOf("12:34:56.987654321[Asia/Kolkata]", "12:34:56.987654321[!Europe/Vienna]", "12:34:56.987654321[+00:00]", "12:34:56.987654321[!-02:30]", "T12:34:56.987654321[UTC]", "T12:34:56.987654321[!Africa/Abidjan]", "T12:34:56.987654321[+01:00]", "T12:34:56.987654321[!-08:00]", "12:34:56.987654321+00:00[America/Sao_Paulo]", "12:34:56.987654321+00:00[!Asia/Tokyo]", "12:34:56.987654321+00:00[-02:30]", "12:34:56.987654321+00:00[!+00:00]", "T12:34:56.987654321+00:00[America/New_York]", "T12:34:56.987654321+00:00[!UTC]", "T12:34:56.987654321+00:00[-08:00]", "T12:34:56.987654321+00:00[!+01:00]", "1970-01-01T12:34:56.987654321[Africa/Lagos]", "1970-01-01T12:34:56.987654321[!America/Vancouver]", "1970-01-01T12:34:56.987654321[+00:00]", "1970-01-01T12:34:56.987654321[!-02:30]", "1970-01-01T12:34:56.987654321+00:00[Europe/London]", "1970-01-01T12:34:56.987654321+00:00[!Asia/Seoul]", "1970-01-01T12:34:56.987654321+00:00[+01:00]", "1970-01-01T12:34:56.987654321+00:00[!-08:00]")
        for (string in tests) {
            val t: Time = string.parse().unwrap()
            check(t == time(12, 34, 56, 987654321))
        }
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/equals/argument-string-with-time-designator.js
     */
    @kotlin.test.Test
    public fun argumentStringWithTimeDesignator() {
        val tests = listOf("T00:30", "t00:30", "T0030", "t0030", "T00:30:00", "t00:30:00", "T003000", "t003000", "T00:30:00.000000000", "t00:30:00.000000000", "T003000.000000000", "t003000.000000000")
        for (string in tests) {
            val t: Time = string.parse().unwrap()
            check(t == time(0, 30, 0, 0))
        }
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/equals/argument-string-with-utc-designator.js
     */
    @kotlin.test.Test
    public fun argumentStringWithUtcDesignator() {
        val invalid = listOf("2019-10-01T09:00:00Z", "2019-10-01T09:00:00Z[UTC]", "09:00:00Z[UTC]", "09:00:00Z")
        for (string in invalid) {
            check(string.parse<Time>().isErr()) { "expected $string to fail to parse into a `Time`" }
        }
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/equals/argument-zoneddatetime-balance-negative-time-units.js
     */
    @kotlin.test.Test
    public fun argumentZoneddatetimeBalanceNegativeTimeUnits() {
        val timestamp = Timestamp.new(3661, 1001001).unwrap()
        val zdt = Zoned.new(timestamp, TimeZone.UTC)
        // DIFFERENCE: Temporal has a different result here? Not sure why.
        check(zdt.datetime().time() == time(1, 1, 1, 1001001))
    }

    /**
     * Source: https://github.com/tc39/test262/blob/29c6f7028a683b8259140e7d6352ae0ca6448a85/test/built-ins/Temporal/PlainTime/prototype/equals/argument-zoneddatetime-negative-epochnanoseconds.js
     */
    @kotlin.test.Test
    public fun argumentZoneddatetimeNegativeEpochnanoseconds() {
        val timestamp = Timestamp.new(-13849764, -999999999).unwrap()
        val zdt = Zoned.new(timestamp, TimeZone.UTC)
        check(zdt.datetime().time() == time(16, 50, 35, 1))
    }
}
