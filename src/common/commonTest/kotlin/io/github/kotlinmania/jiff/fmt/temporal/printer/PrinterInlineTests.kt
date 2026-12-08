// port-lint: tests fmt/temporal/printer.rs
package io.github.kotlinmania.jiff.fmt.temporal.printer

import io.github.kotlinmania.jiff.civil.date
import io.github.kotlinmania.jiff.signedduration.SignedDuration
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.tz.db
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.t.SpanMicroseconds
import io.github.kotlinmania.jiff.util.t.SpanMilliseconds
import io.github.kotlinmania.jiff.util.t.SpanNanoseconds
import io.github.kotlinmania.jiff.util.t.SpanSeconds
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.core.result.Result

public class PrinterInlineTests {
    @kotlin.test.Test
    public fun printZoned() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val dt = date(2024, 3, 10).at(5, 34, 45, 0)
        val zoned: Zoned = dt.inTz("America/New_York").unwrap()
        val buf = ""
        DateTimePrinter.new().printZoned(zoned, buf).unwrap()
        check(buf == "2024-03-10T05:34:45-04:00[America/New_York]")
        val dt1 = date(2024, 3, 10).at(5, 34, 45, 0)
        val zoned1: Zoned = dt1.inTz("America/New_York").unwrap()
        val zoned2 = zoned1.withTimeZone(TimeZone.UTC)
        val buf1 = ""
        DateTimePrinter.new().printZoned(zoned2, buf1).unwrap()
        check(buf1 == "2024-03-10T09:34:45+00:00[UTC]")
    }

    @kotlin.test.Test
    public fun printTimestamp() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val dt = date(2024, 3, 10).at(5, 34, 45, 0)
        val zoned: Zoned = dt.inTz("America/New_York").unwrap()
        val buf = ""
        DateTimePrinter.new().printTimestamp(zoned.timestamp(), null, buf).unwrap()
        check(buf == "2024-03-10T09:34:45Z")
        val dt1 = date((-2024).toShort(), 3, 10).at(5, 34, 45, 0)
        val zoned1: Zoned = dt1.inTz("America/New_York").unwrap()
        val buf1 = ""
        DateTimePrinter.new().printTimestamp(zoned1.timestamp(), null, buf1).unwrap()
        check(buf1 == "-002024-03-10T10:30:47Z")
    }

    @kotlin.test.Test
    public fun printSpanBasic() {
        val p =
            { span: Span ->
                var buf = ""
                SpanPrinter.new().printSpan(span, buf).unwrap()
                buf
            }
        assertSnapshot(p(Span.new()), "PT0S")
        assertSnapshot(p(1.second()), "PT1S")
        assertSnapshot(p(-1.second()), "-PT1S")
        assertSnapshot(p(1.second().milliseconds(1).microseconds(1).nanoseconds(1)), "PT1.001001001S")
        assertSnapshot(p(0.second().milliseconds(999).microseconds(999).nanoseconds(999)), "PT0.999999999S")
        assertSnapshot(p(1.year().months(1).weeks(1).days(1).hours(1).minutes(1).seconds(1).milliseconds(1).microseconds(1).nanoseconds(1)), "P1Y1M1W1DT1H1M1.001001001S")
        assertSnapshot(p(-1.year().months(1).weeks(1).days(1).hours(1).minutes(1).seconds(1).milliseconds(1).microseconds(1).nanoseconds(1)), "-P1Y1M1W1DT1H1M1.001001001S")
    }

    @kotlin.test.Test
    public fun printSpanSubsecondPositive() {
        val p =
            { span: Span ->
                var buf = ""
                SpanPrinter.new().printSpan(span, buf).unwrap()
                buf
            }
        // These are all sub-second trickery tests.
        assertSnapshot(p(0.second().milliseconds(1000).microseconds(1000).nanoseconds(1000)), "PT1.001001S")
        assertSnapshot(p(1.second().milliseconds(1000).microseconds(1000).nanoseconds(1000)), "PT2.001001S")
        assertSnapshot(p(0.second().milliseconds(SpanMilliseconds.MAX_REPR)), "PT631107417600S")
        assertSnapshot(p(0.second().microseconds(SpanMicroseconds.MAX_REPR)), "PT631107417600S")
        assertSnapshot(p(0.second().nanoseconds(SpanNanoseconds.MAX_REPR)), "PT9223372036.854775807S")
        assertSnapshot(p(0.second().milliseconds(SpanMilliseconds.MAX_REPR).microseconds(999999)), "PT631107417600.999999S")
        // This is 1 microsecond more than the maximum number of seconds
        // representable in a span.
        assertSnapshot(p(0.second().milliseconds(SpanMilliseconds.MAX_REPR).microseconds(1000000)), "PT631107417601S")
        assertSnapshot(p(0.second().milliseconds(SpanMilliseconds.MAX_REPR).microseconds(1000001)), "PT631107417601.000001S")
        // This is 1 nanosecond more than the maximum number of seconds
        // representable in a span.
        assertSnapshot(p(0.second().milliseconds(SpanMilliseconds.MAX_REPR).nanoseconds(1000000000)), "PT631107417601S")
        assertSnapshot(p(0.second().milliseconds(SpanMilliseconds.MAX_REPR).nanoseconds(1000000001)), "PT631107417601.000000001S")
        // The max millis, micros and nanos, combined.
        assertSnapshot(p(0.second().milliseconds(SpanMilliseconds.MAX_REPR).microseconds(SpanMicroseconds.MAX_REPR).nanoseconds(SpanNanoseconds.MAX_REPR)), "PT1271438207236.854775807S")
        // The max seconds, millis, micros and nanos, combined.
        assertSnapshot(p(Span.new().seconds(SpanSeconds.MAX_REPR).milliseconds(SpanMilliseconds.MAX_REPR).microseconds(SpanMicroseconds.MAX_REPR).nanoseconds(SpanNanoseconds.MAX_REPR)), "PT1902545624836.854775807S")
    }

    @kotlin.test.Test
    public fun printSpanSubsecondNegative() {
        val p =
            { span: Span ->
                var buf = ""
                SpanPrinter.new().printSpan(span, buf).unwrap()
                buf
            }
        // These are all sub-second trickery tests.
        assertSnapshot(p(-0.second().milliseconds(1000).microseconds(1000).nanoseconds(1000)), "-PT1.001001S")
        assertSnapshot(p(-1.second().milliseconds(1000).microseconds(1000).nanoseconds(1000)), "-PT2.001001S")
        assertSnapshot(p(0.second().milliseconds(SpanMilliseconds.MIN_REPR)), "-PT631107417600S")
        assertSnapshot(p(0.second().microseconds(SpanMicroseconds.MIN_REPR)), "-PT631107417600S")
        assertSnapshot(p(0.second().nanoseconds(SpanNanoseconds.MIN_REPR)), "-PT9223372036.854775807S")
        assertSnapshot(p(0.second().milliseconds(SpanMilliseconds.MIN_REPR).microseconds(999999)), "-PT631107417600.999999S")
        // This is 1 microsecond more than the maximum number of seconds
        // representable in a span.
        assertSnapshot(p(0.second().milliseconds(SpanMilliseconds.MIN_REPR).microseconds(1000000)), "-PT631107417601S")
        assertSnapshot(p(0.second().milliseconds(SpanMilliseconds.MIN_REPR).microseconds(1000001)), "-PT631107417601.000001S")
        // This is 1 nanosecond more than the maximum number of seconds
        // representable in a span.
        assertSnapshot(p(0.second().milliseconds(SpanMilliseconds.MIN_REPR).nanoseconds(1000000000)), "-PT631107417601S")
        assertSnapshot(p(0.second().milliseconds(SpanMilliseconds.MIN_REPR).nanoseconds(1000000001)), "-PT631107417601.000000001S")
        // The max millis, micros and nanos, combined.
        assertSnapshot(p(0.second().milliseconds(SpanMilliseconds.MIN_REPR).microseconds(SpanMicroseconds.MIN_REPR).nanoseconds(SpanNanoseconds.MIN_REPR)), "-PT1271438207236.854775807S")
        // The max seconds, millis, micros and nanos, combined.
        assertSnapshot(p(Span.new().seconds(SpanSeconds.MIN_REPR).milliseconds(SpanMilliseconds.MIN_REPR).microseconds(SpanMicroseconds.MIN_REPR).nanoseconds(SpanNanoseconds.MIN_REPR)), "-PT1902545624836.854775807S")
    }

    @kotlin.test.Test
    public fun printDuration() {
        val p =
            { secs, nanos ->
                val dur = SignedDuration.new(secs, nanos)
                var buf = ""
                SpanPrinter.new().printDuration(dur, buf).unwrap()
                buf
            }
        assertSnapshot(p(0, 0), "PT0S")
        assertSnapshot(p(0, 1), "PT0.000000001S")
        assertSnapshot(p(1, 0), "PT1S")
        assertSnapshot(p(59, 0), "PT59S")
        assertSnapshot(p(60, 0), "PT1M")
        assertSnapshot(p(60, 1), "PT1M0.000000001S")
        assertSnapshot(p(61, 1), "PT1M1.000000001S")
        assertSnapshot(p(3600, 0), "PT1H")
        assertSnapshot(p(3600, 1), "PT1H0.000000001S")
        assertSnapshot(p(3660, 0), "PT1H1M")
        assertSnapshot(p(3660, 1), "PT1H1M0.000000001S")
        assertSnapshot(p(3661, 0), "PT1H1M1S")
        assertSnapshot(p(3661, 1), "PT1H1M1.000000001S")
        assertSnapshot(p(0, -1), "-PT0.000000001S")
        assertSnapshot(p(-1, 0), "-PT1S")
        assertSnapshot(p(-59, 0), "-PT59S")
        assertSnapshot(p(-60, 0), "-PT1M")
        assertSnapshot(p(-60, -1), "-PT1M0.000000001S")
        assertSnapshot(p(-61, -1), "-PT1M1.000000001S")
        assertSnapshot(p(-3600, 0), "-PT1H")
        assertSnapshot(p(-3600, -1), "-PT1H0.000000001S")
        assertSnapshot(p(-3660, 0), "-PT1H1M")
        assertSnapshot(p(-3660, -1), "-PT1H1M0.000000001S")
        assertSnapshot(p(-3661, 0), "-PT1H1M1S")
        assertSnapshot(p(-3661, -1), "-PT1H1M1.000000001S")
        assertSnapshot(p(Long.MIN_VALUE, -999999999), "-PT2562047788015215H30M8.999999999S")
        assertSnapshot(p(Long.MAX_VALUE, 999999999), "PT2562047788015215H30M7.999999999S")
    }
}
