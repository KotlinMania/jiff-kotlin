// port-lint: tests fmt/friendly/printer.rs
package io.github.kotlinmania.jiff.fmt.friendly.printer

import io.github.kotlinmania.jiff.signedduration.SignedDuration

public class PrinterInlineTests {
    @kotlin.test.Test
    public fun printSpanDesignatorDefault() {
        val printer = { SpanPrinter.new() }
        val p = { span -> printer().spanToString(span) }
        assertSnapshot(p(1.second()), "1s")
        assertSnapshot(p(2.seconds()), "2s")
        assertSnapshot(p(10.seconds()), "10s")
        assertSnapshot(p(1.minute().seconds(40)), "1m 40s")
        assertSnapshot(p(1.minute()), "1m")
        assertSnapshot(p(2.minutes()), "2m")
        assertSnapshot(p(10.minutes()), "10m")
        assertSnapshot(p(1.hour().minutes(40)), "1h 40m")
        assertSnapshot(p(1.hour()), "1h")
        assertSnapshot(p(2.hours()), "2h")
        assertSnapshot(p(10.hours()), "10h")
        assertSnapshot(p(100.hours()), "100h")
        assertSnapshot(p(1.hour().minutes(1).seconds(1)), "1h 1m 1s")
        assertSnapshot(p(2.hours().minutes(2).seconds(2)), "2h 2m 2s")
        assertSnapshot(p(10.hours().minutes(10).seconds(10)), "10h 10m 10s")
        assertSnapshot(p(100.hours().minutes(100).seconds(100)), "100h 100m 100s")
        assertSnapshot(p(-1.hour()), "1h ago")
        assertSnapshot(p(-1.hour().seconds(30)), "1h 30s ago")
        assertSnapshot(p(1.second().milliseconds(2000)), "1s 2000ms")
    }

    @kotlin.test.Test
    public fun printSpanDesignatorVerbose() {
        val printer = { SpanPrinter.new().designator(Designator.Verbose) }
        val p = { span -> printer().spanToString(span) }
        assertSnapshot(p(1.second()), "1second")
        assertSnapshot(p(2.seconds()), "2seconds")
        assertSnapshot(p(10.seconds()), "10seconds")
        assertSnapshot(p(1.minute().seconds(40)), "1minute 40seconds")
        assertSnapshot(p(1.minute()), "1minute")
        assertSnapshot(p(2.minutes()), "2minutes")
        assertSnapshot(p(10.minutes()), "10minutes")
        assertSnapshot(p(1.hour().minutes(40)), "1hour 40minutes")
        assertSnapshot(p(1.hour()), "1hour")
        assertSnapshot(p(2.hours()), "2hours")
        assertSnapshot(p(10.hours()), "10hours")
        assertSnapshot(p(100.hours()), "100hours")
        assertSnapshot(p(1.hour().minutes(1).seconds(1)), "1hour 1minute 1second")
        assertSnapshot(p(2.hours().minutes(2).seconds(2)), "2hours 2minutes 2seconds")
        assertSnapshot(p(10.hours().minutes(10).seconds(10)), "10hours 10minutes 10seconds")
        assertSnapshot(p(100.hours().minutes(100).seconds(100)), "100hours 100minutes 100seconds")
        assertSnapshot(p(-1.hour()), "1hour ago")
        assertSnapshot(p(-1.hour().seconds(30)), "1hour 30seconds ago")
    }

    @kotlin.test.Test
    public fun printSpanDesignatorShort() {
        val printer = { SpanPrinter.new().designator(Designator.Short) }
        val p = { span -> printer().spanToString(span) }
        assertSnapshot(p(1.second()), "1sec")
        assertSnapshot(p(2.seconds()), "2secs")
        assertSnapshot(p(10.seconds()), "10secs")
        assertSnapshot(p(1.minute().seconds(40)), "1min 40secs")
        assertSnapshot(p(1.minute()), "1min")
        assertSnapshot(p(2.minutes()), "2mins")
        assertSnapshot(p(10.minutes()), "10mins")
        assertSnapshot(p(1.hour().minutes(40)), "1hr 40mins")
        assertSnapshot(p(1.hour()), "1hr")
        assertSnapshot(p(2.hours()), "2hrs")
        assertSnapshot(p(10.hours()), "10hrs")
        assertSnapshot(p(100.hours()), "100hrs")
        assertSnapshot(p(1.hour().minutes(1).seconds(1)), "1hr 1min 1sec")
        assertSnapshot(p(2.hours().minutes(2).seconds(2)), "2hrs 2mins 2secs")
        assertSnapshot(p(10.hours().minutes(10).seconds(10)), "10hrs 10mins 10secs")
        assertSnapshot(p(100.hours().minutes(100).seconds(100)), "100hrs 100mins 100secs")
        assertSnapshot(p(-1.hour()), "1hr ago")
        assertSnapshot(p(-1.hour().seconds(30)), "1hr 30secs ago")
    }

    @kotlin.test.Test
    public fun printSpanDesignatorCompact() {
        val printer = { SpanPrinter.new().designator(Designator.Compact) }
        val p = { span -> printer().spanToString(span) }
        assertSnapshot(p(1.second()), "1s")
        assertSnapshot(p(2.seconds()), "2s")
        assertSnapshot(p(10.seconds()), "10s")
        assertSnapshot(p(1.minute().seconds(40)), "1m 40s")
        assertSnapshot(p(1.minute()), "1m")
        assertSnapshot(p(2.minutes()), "2m")
        assertSnapshot(p(10.minutes()), "10m")
        assertSnapshot(p(1.hour().minutes(40)), "1h 40m")
        assertSnapshot(p(1.hour()), "1h")
        assertSnapshot(p(2.hours()), "2h")
        assertSnapshot(p(10.hours()), "10h")
        assertSnapshot(p(100.hours()), "100h")
        assertSnapshot(p(1.hour().minutes(1).seconds(1)), "1h 1m 1s")
        assertSnapshot(p(2.hours().minutes(2).seconds(2)), "2h 2m 2s")
        assertSnapshot(p(10.hours().minutes(10).seconds(10)), "10h 10m 10s")
        assertSnapshot(p(100.hours().minutes(100).seconds(100)), "100h 100m 100s")
        assertSnapshot(p(-1.hour()), "1h ago")
        assertSnapshot(p(-1.hour().seconds(30)), "1h 30s ago")
    }

    @kotlin.test.Test
    public fun printSpanDesignatorDirectionForce() {
        val printer = { SpanPrinter.new().direction(Direction.ForceSign) }
        val p = { span -> printer().spanToString(span) }
        assertSnapshot(p(1.second()), "+1s")
        assertSnapshot(p(2.seconds()), "+2s")
        assertSnapshot(p(10.seconds()), "+10s")
        assertSnapshot(p(1.minute().seconds(40)), "+1m 40s")
        assertSnapshot(p(1.minute()), "+1m")
        assertSnapshot(p(2.minutes()), "+2m")
        assertSnapshot(p(10.minutes()), "+10m")
        assertSnapshot(p(1.hour().minutes(40)), "+1h 40m")
        assertSnapshot(p(1.hour()), "+1h")
        assertSnapshot(p(2.hours()), "+2h")
        assertSnapshot(p(10.hours()), "+10h")
        assertSnapshot(p(100.hours()), "+100h")
        assertSnapshot(p(1.hour().minutes(1).seconds(1)), "+1h 1m 1s")
        assertSnapshot(p(2.hours().minutes(2).seconds(2)), "+2h 2m 2s")
        assertSnapshot(p(10.hours().minutes(10).seconds(10)), "+10h 10m 10s")
        assertSnapshot(p(100.hours().minutes(100).seconds(100)), "+100h 100m 100s")
        assertSnapshot(p(-1.hour()), "-1h")
        assertSnapshot(p(-1.hour().seconds(30)), "-1h 30s")
    }

    @kotlin.test.Test
    public fun printSpanDesignatorPadding() {
        val printer = { SpanPrinter.new().padding(2) }
        val p = { span -> printer().spanToString(span) }
        assertSnapshot(p(1.second()), "01s")
        assertSnapshot(p(2.seconds()), "02s")
        assertSnapshot(p(10.seconds()), "10s")
        assertSnapshot(p(1.minute().seconds(40)), "01m 40s")
        assertSnapshot(p(1.minute()), "01m")
        assertSnapshot(p(2.minutes()), "02m")
        assertSnapshot(p(10.minutes()), "10m")
        assertSnapshot(p(1.hour().minutes(40)), "01h 40m")
        assertSnapshot(p(1.hour()), "01h")
        assertSnapshot(p(2.hours()), "02h")
        assertSnapshot(p(10.hours()), "10h")
        assertSnapshot(p(100.hours()), "100h")
        assertSnapshot(p(1.hour().minutes(1).seconds(1)), "01h 01m 01s")
        assertSnapshot(p(2.hours().minutes(2).seconds(2)), "02h 02m 02s")
        assertSnapshot(p(10.hours().minutes(10).seconds(10)), "10h 10m 10s")
        assertSnapshot(p(100.hours().minutes(100).seconds(100)), "100h 100m 100s")
        assertSnapshot(p(-1.hour()), "01h ago")
        assertSnapshot(p(-1.hour().seconds(30)), "01h 30s ago")
    }

    @kotlin.test.Test
    public fun printSpanDesignatorSpacingNone() {
        val printer = { SpanPrinter.new().spacing(Spacing.None) }
        val p = { span -> printer().spanToString(span) }
        assertSnapshot(p(1.second()), "1s")
        assertSnapshot(p(2.seconds()), "2s")
        assertSnapshot(p(10.seconds()), "10s")
        assertSnapshot(p(1.minute().seconds(40)), "1m40s")
        assertSnapshot(p(1.minute()), "1m")
        assertSnapshot(p(2.minutes()), "2m")
        assertSnapshot(p(10.minutes()), "10m")
        assertSnapshot(p(1.hour().minutes(40)), "1h40m")
        assertSnapshot(p(1.hour()), "1h")
        assertSnapshot(p(2.hours()), "2h")
        assertSnapshot(p(10.hours()), "10h")
        assertSnapshot(p(100.hours()), "100h")
        assertSnapshot(p(1.hour().minutes(1).seconds(1)), "1h1m1s")
        assertSnapshot(p(2.hours().minutes(2).seconds(2)), "2h2m2s")
        assertSnapshot(p(10.hours().minutes(10).seconds(10)), "10h10m10s")
        assertSnapshot(p(100.hours().minutes(100).seconds(100)), "100h100m100s")
        assertSnapshot(p(-1.hour()), "-1h")
        assertSnapshot(p(-1.hour().seconds(30)), "-1h30s")
    }

    @kotlin.test.Test
    public fun printSpanDesignatorSpacingMore() {
        val printer = { SpanPrinter.new().spacing(Spacing.BetweenUnitsAndDesignators) }
        val p = { span -> printer().spanToString(span) }
        assertSnapshot(p(1.second()), "1 s")
        assertSnapshot(p(2.seconds()), "2 s")
        assertSnapshot(p(10.seconds()), "10 s")
        assertSnapshot(p(1.minute().seconds(40)), "1 m 40 s")
        assertSnapshot(p(1.minute()), "1 m")
        assertSnapshot(p(2.minutes()), "2 m")
        assertSnapshot(p(10.minutes()), "10 m")
        assertSnapshot(p(1.hour().minutes(40)), "1 h 40 m")
        assertSnapshot(p(1.hour()), "1 h")
        assertSnapshot(p(2.hours()), "2 h")
        assertSnapshot(p(10.hours()), "10 h")
        assertSnapshot(p(100.hours()), "100 h")
        assertSnapshot(p(1.hour().minutes(1).seconds(1)), "1 h 1 m 1 s")
        assertSnapshot(p(2.hours().minutes(2).seconds(2)), "2 h 2 m 2 s")
        assertSnapshot(p(10.hours().minutes(10).seconds(10)), "10 h 10 m 10 s")
        assertSnapshot(p(100.hours().minutes(100).seconds(100)), "100 h 100 m 100 s")
        assertSnapshot(p(-1.hour()), "1 h ago")
        assertSnapshot(p(-1.hour().seconds(30)), "1 h 30 s ago")
    }

    @kotlin.test.Test
    public fun printSpanDesignatorSpacingComma() {
        val printer =
            {
                SpanPrinter.new().commaAfterDesignator(true).spacing(Spacing.BetweenUnitsAndDesignators)
            }
        val p = { span -> printer().spanToString(span) }
        assertSnapshot(p(1.second()), "1 s")
        assertSnapshot(p(2.seconds()), "2 s")
        assertSnapshot(p(10.seconds()), "10 s")
        assertSnapshot(p(1.minute().seconds(40)), "1 m, 40 s")
        assertSnapshot(p(1.minute()), "1 m")
        assertSnapshot(p(2.minutes()), "2 m")
        assertSnapshot(p(10.minutes()), "10 m")
        assertSnapshot(p(1.hour().minutes(40)), "1 h, 40 m")
        assertSnapshot(p(1.hour()), "1 h")
        assertSnapshot(p(2.hours()), "2 h")
        assertSnapshot(p(10.hours()), "10 h")
        assertSnapshot(p(100.hours()), "100 h")
        assertSnapshot(p(1.hour().minutes(1).seconds(1)), "1 h, 1 m, 1 s")
        assertSnapshot(p(2.hours().minutes(2).seconds(2)), "2 h, 2 m, 2 s")
        assertSnapshot(p(10.hours().minutes(10).seconds(10)), "10 h, 10 m, 10 s")
        assertSnapshot(p(100.hours().minutes(100).seconds(100)), "100 h, 100 m, 100 s")
        assertSnapshot(p(-1.hour()), "1 h ago")
        assertSnapshot(p(-1.hour().seconds(30)), "1 h, 30 s ago")
    }

    @kotlin.test.Test
    public fun printSpanDesignatorFractionalHour() {
        val printer = { SpanPrinter.new().fractional(FractionalUnit.Hour) }
        val p = { span -> printer().spanToString(span) }
        val pp =
            { precision, span ->
                printer().precision(precision).spanToString(span)
            }
        assertSnapshot(p(1.hour()), "1h")
        assertSnapshot(pp(0, 1.hour()), "1h")
        assertSnapshot(pp(1, 1.hour()), "1.0h")
        assertSnapshot(pp(2, 1.hour()), "1.00h")
        assertSnapshot(p(1.hour().minutes(30)), "1.5h")
        assertSnapshot(pp(0, 1.hour().minutes(30)), "1h")
        assertSnapshot(pp(1, 1.hour().minutes(30)), "1.5h")
        assertSnapshot(pp(2, 1.hour().minutes(30)), "1.50h")
        assertSnapshot(p(1.hour().minutes(3)), "1.05h")
        assertSnapshot(p(1.hour().minutes(3).nanoseconds(1)), "1.05h")
        assertSnapshot(p(1.second()), "0.000277777h")
        // precision loss!
        assertSnapshot(p(1.second().nanoseconds(1)), "0.000277777h")
        assertSnapshot(p(0.seconds()), "0h")
        // precision loss!
        assertSnapshot(p(1.nanosecond()), "0h")
    }

    @kotlin.test.Test
    public fun printSpanDesignatorFractionalMinute() {
        val printer = { SpanPrinter.new().fractional(FractionalUnit.Minute) }
        val p = { span -> printer().spanToString(span) }
        val pp =
            { precision, span ->
                printer().precision(precision).spanToString(span)
            }
        assertSnapshot(p(1.hour()), "1h")
        assertSnapshot(p(1.hour().minutes(30)), "1h 30m")
        assertSnapshot(p(1.minute()), "1m")
        assertSnapshot(pp(0, 1.minute()), "1m")
        assertSnapshot(pp(1, 1.minute()), "1.0m")
        assertSnapshot(pp(2, 1.minute()), "1.00m")
        assertSnapshot(p(1.minute().seconds(30)), "1.5m")
        assertSnapshot(pp(0, 1.minute().seconds(30)), "1m")
        assertSnapshot(pp(1, 1.minute().seconds(30)), "1.5m")
        assertSnapshot(pp(2, 1.minute().seconds(30)), "1.50m")
        assertSnapshot(p(1.hour().nanoseconds(1)), "1h")
        assertSnapshot(p(1.minute().seconds(3)), "1.05m")
        assertSnapshot(p(1.minute().seconds(3).nanoseconds(1)), "1.05m")
        assertSnapshot(p(1.second()), "0.016666666m")
        // precision loss!
        assertSnapshot(p(1.second().nanoseconds(1)), "0.016666666m")
        assertSnapshot(p(0.seconds()), "0m")
        // precision loss!
        assertSnapshot(p(1.nanosecond()), "0m")
    }

    @kotlin.test.Test
    public fun printSpanDesignatorFractionalSecond() {
        val printer = { SpanPrinter.new().fractional(FractionalUnit.Second) }
        val p = { span -> printer().spanToString(span) }
        val pp =
            { precision, span ->
                printer().precision(precision).spanToString(span)
            }
        assertSnapshot(p(1.hour()), "1h")
        assertSnapshot(p(1.hour().minutes(30)), "1h 30m")
        assertSnapshot(p(1.second()), "1s")
        assertSnapshot(pp(0, 1.second()), "1s")
        assertSnapshot(pp(1, 1.second()), "1.0s")
        assertSnapshot(pp(2, 1.second()), "1.00s")
        assertSnapshot(p(1.second().milliseconds(500)), "1.5s")
        assertSnapshot(pp(0, 1.second().milliseconds(500)), "1s")
        assertSnapshot(pp(1, 1.second().milliseconds(500)), "1.5s")
        assertSnapshot(pp(2, 1.second().milliseconds(500)), "1.50s")
        assertSnapshot(p(1.second().nanoseconds(1)), "1.000000001s")
        assertSnapshot(p(1.nanosecond()), "0.000000001s")
        assertSnapshot(p(0.seconds()), "0s")
        assertSnapshot(p(1.second().milliseconds(2000)), "3s")
    }

    @kotlin.test.Test
    public fun printSpanDesignatorFractionalMillisecond() {
        val printer =
            {
                SpanPrinter.new().fractional(FractionalUnit.Millisecond)
            }
        val p = { span -> printer().spanToString(span) }
        val pp =
            { precision, span ->
                printer().precision(precision).spanToString(span)
            }
        assertSnapshot(p(1.hour()), "1h")
        assertSnapshot(p(1.hour().minutes(30)), "1h 30m")
        assertSnapshot(p(1.hour().minutes(30).seconds(10)), "1h 30m 10s")
        assertSnapshot(p(1.second()), "1s")
        assertSnapshot(pp(0, 1.second()), "1s")
        assertSnapshot(pp(1, 1.second()), "1s 0.0ms")
        assertSnapshot(pp(2, 1.second()), "1s 0.00ms")
        assertSnapshot(p(1.second().milliseconds(500)), "1s 500ms")
        assertSnapshot(pp(0, 1.second().milliseconds(1).microseconds(500)), "1s 1ms")
        assertSnapshot(pp(1, 1.second().milliseconds(1).microseconds(500)), "1s 1.5ms")
        assertSnapshot(pp(2, 1.second().milliseconds(1).microseconds(500)), "1s 1.50ms")
        assertSnapshot(p(1.millisecond().nanoseconds(1)), "1.000001ms")
        assertSnapshot(p(1.nanosecond()), "0.000001ms")
        assertSnapshot(p(0.seconds()), "0ms")
    }

    @kotlin.test.Test
    public fun printSpanDesignatorFractionalMicrosecond() {
        val printer =
            {
                SpanPrinter.new().fractional(FractionalUnit.Microsecond)
            }
        val p = { span -> printer().spanToString(span) }
        val pp =
            { precision, span ->
                printer().precision(precision).spanToString(span)
            }
        assertSnapshot(p(1.hour()), "1h")
        assertSnapshot(p(1.hour().minutes(30)), "1h 30m")
        assertSnapshot(p(1.hour().minutes(30).seconds(10)), "1h 30m 10s")
        assertSnapshot(p(1.second()), "1s")
        assertSnapshot(pp(0, 1.second()), "1s")
        assertSnapshot(pp(1, 1.second()), "1s 0.0µs")
        assertSnapshot(pp(2, 1.second()), "1s 0.00µs")
        assertSnapshot(p(1.second().milliseconds(500)), "1s 500ms")
        assertSnapshot(pp(0, 1.second().milliseconds(1).microseconds(500)), "1s 1ms 500µs")
        assertSnapshot(pp(1, 1.second().milliseconds(1).microseconds(500)), "1s 1ms 500.0µs")
        assertSnapshot(pp(2, 1.second().milliseconds(1).microseconds(500)), "1s 1ms 500.00µs")
        assertSnapshot(p(1.millisecond().nanoseconds(1)), "1ms 0.001µs")
        assertSnapshot(p(1.nanosecond()), "0.001µs")
        assertSnapshot(p(0.second()), "0µs")
    }

    @kotlin.test.Test
    public fun printDurationDesignatorDefault() {
        val printer = { SpanPrinter.new() }
        val p =
            { secs ->
                printer().durationToString(SignedDuration.fromSecs(secs))
            }
        assertSnapshot(p(1), "1s")
        assertSnapshot(p(2), "2s")
        assertSnapshot(p(10), "10s")
        assertSnapshot(p(100), "1m 40s")
        assertSnapshot(p(1 * 60), "1m")
        assertSnapshot(p(2 * 60), "2m")
        assertSnapshot(p(10 * 60), "10m")
        assertSnapshot(p(100 * 60), "1h 40m")
        assertSnapshot(p(1 * 60 * 60), "1h")
        assertSnapshot(p(2 * 60 * 60), "2h")
        assertSnapshot(p(10 * 60 * 60), "10h")
        assertSnapshot(p(100 * 60 * 60), "100h")
        assertSnapshot(p(60 * 60 + 60 + 1), "1h 1m 1s")
        assertSnapshot(p(2 * 60 * 60 + 2 * 60 + 2), "2h 2m 2s")
        assertSnapshot(p(10 * 60 * 60 + 10 * 60 + 10), "10h 10m 10s")
        assertSnapshot(p(100 * 60 * 60 + 100 * 60 + 100), "101h 41m 40s")
        assertSnapshot(p(-1 * 60 * 60), "1h ago")
        assertSnapshot(p(-1 * 60 * 60 - 30), "1h 30s ago")
    }

    @kotlin.test.Test
    public fun printDurationDesignatorVerbose() {
        val printer = { SpanPrinter.new().designator(Designator.Verbose) }
        val p =
            { secs ->
                printer().durationToString(SignedDuration.fromSecs(secs))
            }
        assertSnapshot(p(1), "1second")
        assertSnapshot(p(2), "2seconds")
        assertSnapshot(p(10), "10seconds")
        assertSnapshot(p(100), "1minute 40seconds")
        assertSnapshot(p(1 * 60), "1minute")
        assertSnapshot(p(2 * 60), "2minutes")
        assertSnapshot(p(10 * 60), "10minutes")
        assertSnapshot(p(100 * 60), "1hour 40minutes")
        assertSnapshot(p(1 * 60 * 60), "1hour")
        assertSnapshot(p(2 * 60 * 60), "2hours")
        assertSnapshot(p(10 * 60 * 60), "10hours")
        assertSnapshot(p(100 * 60 * 60), "100hours")
        assertSnapshot(p(60 * 60 + 60 + 1), "1hour 1minute 1second")
        assertSnapshot(p(2 * 60 * 60 + 2 * 60 + 2), "2hours 2minutes 2seconds")
        assertSnapshot(p(10 * 60 * 60 + 10 * 60 + 10), "10hours 10minutes 10seconds")
        assertSnapshot(p(100 * 60 * 60 + 100 * 60 + 100), "101hours 41minutes 40seconds")
        assertSnapshot(p(-1 * 60 * 60), "1hour ago")
        assertSnapshot(p(-1 * 60 * 60 - 30), "1hour 30seconds ago")
    }

    @kotlin.test.Test
    public fun printDurationDesignatorShort() {
        val printer = { SpanPrinter.new().designator(Designator.Short) }
        val p =
            { secs ->
                printer().durationToString(SignedDuration.fromSecs(secs))
            }
        assertSnapshot(p(1), "1sec")
        assertSnapshot(p(2), "2secs")
        assertSnapshot(p(10), "10secs")
        assertSnapshot(p(100), "1min 40secs")
        assertSnapshot(p(1 * 60), "1min")
        assertSnapshot(p(2 * 60), "2mins")
        assertSnapshot(p(10 * 60), "10mins")
        assertSnapshot(p(100 * 60), "1hr 40mins")
        assertSnapshot(p(1 * 60 * 60), "1hr")
        assertSnapshot(p(2 * 60 * 60), "2hrs")
        assertSnapshot(p(10 * 60 * 60), "10hrs")
        assertSnapshot(p(100 * 60 * 60), "100hrs")
        assertSnapshot(p(60 * 60 + 60 + 1), "1hr 1min 1sec")
        assertSnapshot(p(2 * 60 * 60 + 2 * 60 + 2), "2hrs 2mins 2secs")
        assertSnapshot(p(10 * 60 * 60 + 10 * 60 + 10), "10hrs 10mins 10secs")
        assertSnapshot(p(100 * 60 * 60 + 100 * 60 + 100), "101hrs 41mins 40secs")
        assertSnapshot(p(-1 * 60 * 60), "1hr ago")
        assertSnapshot(p(-1 * 60 * 60 - 30), "1hr 30secs ago")
    }

    @kotlin.test.Test
    public fun printDurationDesignatorCompact() {
        val printer = { SpanPrinter.new().designator(Designator.Compact) }
        val p =
            { secs ->
                printer().durationToString(SignedDuration.fromSecs(secs))
            }
        assertSnapshot(p(1), "1s")
        assertSnapshot(p(2), "2s")
        assertSnapshot(p(10), "10s")
        assertSnapshot(p(100), "1m 40s")
        assertSnapshot(p(1 * 60), "1m")
        assertSnapshot(p(2 * 60), "2m")
        assertSnapshot(p(10 * 60), "10m")
        assertSnapshot(p(100 * 60), "1h 40m")
        assertSnapshot(p(1 * 60 * 60), "1h")
        assertSnapshot(p(2 * 60 * 60), "2h")
        assertSnapshot(p(10 * 60 * 60), "10h")
        assertSnapshot(p(100 * 60 * 60), "100h")
        assertSnapshot(p(60 * 60 + 60 + 1), "1h 1m 1s")
        assertSnapshot(p(2 * 60 * 60 + 2 * 60 + 2), "2h 2m 2s")
        assertSnapshot(p(10 * 60 * 60 + 10 * 60 + 10), "10h 10m 10s")
        assertSnapshot(p(100 * 60 * 60 + 100 * 60 + 100), "101h 41m 40s")
        assertSnapshot(p(-1 * 60 * 60), "1h ago")
        assertSnapshot(p(-1 * 60 * 60 - 30), "1h 30s ago")
    }

    @kotlin.test.Test
    public fun printDurationDesignatorDirectionForce() {
        val printer = { SpanPrinter.new().direction(Direction.ForceSign) }
        val p =
            { secs ->
                printer().durationToString(SignedDuration.fromSecs(secs))
            }
        assertSnapshot(p(1), "+1s")
        assertSnapshot(p(2), "+2s")
        assertSnapshot(p(10), "+10s")
        assertSnapshot(p(100), "+1m 40s")
        assertSnapshot(p(1 * 60), "+1m")
        assertSnapshot(p(2 * 60), "+2m")
        assertSnapshot(p(10 * 60), "+10m")
        assertSnapshot(p(100 * 60), "+1h 40m")
        assertSnapshot(p(1 * 60 * 60), "+1h")
        assertSnapshot(p(2 * 60 * 60), "+2h")
        assertSnapshot(p(10 * 60 * 60), "+10h")
        assertSnapshot(p(100 * 60 * 60), "+100h")
        assertSnapshot(p(60 * 60 + 60 + 1), "+1h 1m 1s")
        assertSnapshot(p(2 * 60 * 60 + 2 * 60 + 2), "+2h 2m 2s")
        assertSnapshot(p(10 * 60 * 60 + 10 * 60 + 10), "+10h 10m 10s")
        assertSnapshot(p(100 * 60 * 60 + 100 * 60 + 100), "+101h 41m 40s")
        assertSnapshot(p(-1 * 60 * 60), "-1h")
        assertSnapshot(p(-1 * 60 * 60 - 30), "-1h 30s")
    }

    @kotlin.test.Test
    public fun printDurationDesignatorPadding() {
        val printer = { SpanPrinter.new().padding(2) }
        val p =
            { secs ->
                printer().durationToString(SignedDuration.fromSecs(secs))
            }
        assertSnapshot(p(1), "01s")
        assertSnapshot(p(2), "02s")
        assertSnapshot(p(10), "10s")
        assertSnapshot(p(100), "01m 40s")
        assertSnapshot(p(1 * 60), "01m")
        assertSnapshot(p(2 * 60), "02m")
        assertSnapshot(p(10 * 60), "10m")
        assertSnapshot(p(100 * 60), "01h 40m")
        assertSnapshot(p(1 * 60 * 60), "01h")
        assertSnapshot(p(2 * 60 * 60), "02h")
        assertSnapshot(p(10 * 60 * 60), "10h")
        assertSnapshot(p(100 * 60 * 60), "100h")
        assertSnapshot(p(60 * 60 + 60 + 1), "01h 01m 01s")
        assertSnapshot(p(2 * 60 * 60 + 2 * 60 + 2), "02h 02m 02s")
        assertSnapshot(p(10 * 60 * 60 + 10 * 60 + 10), "10h 10m 10s")
        assertSnapshot(p(100 * 60 * 60 + 100 * 60 + 100), "101h 41m 40s")
        assertSnapshot(p(-1 * 60 * 60), "01h ago")
        assertSnapshot(p(-1 * 60 * 60 - 30), "01h 30s ago")
    }

    @kotlin.test.Test
    public fun printDurationDesignatorSpacingNone() {
        val printer = { SpanPrinter.new().spacing(Spacing.None) }
        val p =
            { secs ->
                printer().durationToString(SignedDuration.fromSecs(secs))
            }
        assertSnapshot(p(1), "1s")
        assertSnapshot(p(2), "2s")
        assertSnapshot(p(10), "10s")
        assertSnapshot(p(100), "1m40s")
        assertSnapshot(p(1 * 60), "1m")
        assertSnapshot(p(2 * 60), "2m")
        assertSnapshot(p(10 * 60), "10m")
        assertSnapshot(p(100 * 60), "1h40m")
        assertSnapshot(p(1 * 60 * 60), "1h")
        assertSnapshot(p(2 * 60 * 60), "2h")
        assertSnapshot(p(10 * 60 * 60), "10h")
        assertSnapshot(p(100 * 60 * 60), "100h")
        assertSnapshot(p(60 * 60 + 60 + 1), "1h1m1s")
        assertSnapshot(p(2 * 60 * 60 + 2 * 60 + 2), "2h2m2s")
        assertSnapshot(p(10 * 60 * 60 + 10 * 60 + 10), "10h10m10s")
        assertSnapshot(p(100 * 60 * 60 + 100 * 60 + 100), "101h41m40s")
        assertSnapshot(p(-1 * 60 * 60), "-1h")
        assertSnapshot(p(-1 * 60 * 60 - 30), "-1h30s")
    }

    @kotlin.test.Test
    public fun printDurationDesignatorSpacingMore() {
        val printer = { SpanPrinter.new().spacing(Spacing.BetweenUnitsAndDesignators) }
        val p =
            { secs ->
                printer().durationToString(SignedDuration.fromSecs(secs))
            }
        assertSnapshot(p(1), "1 s")
        assertSnapshot(p(2), "2 s")
        assertSnapshot(p(10), "10 s")
        assertSnapshot(p(100), "1 m 40 s")
        assertSnapshot(p(1 * 60), "1 m")
        assertSnapshot(p(2 * 60), "2 m")
        assertSnapshot(p(10 * 60), "10 m")
        assertSnapshot(p(100 * 60), "1 h 40 m")
        assertSnapshot(p(1 * 60 * 60), "1 h")
        assertSnapshot(p(2 * 60 * 60), "2 h")
        assertSnapshot(p(10 * 60 * 60), "10 h")
        assertSnapshot(p(100 * 60 * 60), "100 h")
        assertSnapshot(p(60 * 60 + 60 + 1), "1 h 1 m 1 s")
        assertSnapshot(p(2 * 60 * 60 + 2 * 60 + 2), "2 h 2 m 2 s")
        assertSnapshot(p(10 * 60 * 60 + 10 * 60 + 10), "10 h 10 m 10 s")
        assertSnapshot(p(100 * 60 * 60 + 100 * 60 + 100), "101 h 41 m 40 s")
        assertSnapshot(p(-1 * 60 * 60), "1 h ago")
        assertSnapshot(p(-1 * 60 * 60 - 30), "1 h 30 s ago")
    }

    @kotlin.test.Test
    public fun printDurationDesignatorSpacingComma() {
        val printer =
            {
                SpanPrinter.new().commaAfterDesignator(true).spacing(Spacing.BetweenUnitsAndDesignators)
            }
        val p =
            { secs ->
                printer().durationToString(SignedDuration.fromSecs(secs))
            }
        assertSnapshot(p(1), "1 s")
        assertSnapshot(p(2), "2 s")
        assertSnapshot(p(10), "10 s")
        assertSnapshot(p(100), "1 m, 40 s")
        assertSnapshot(p(1 * 60), "1 m")
        assertSnapshot(p(2 * 60), "2 m")
        assertSnapshot(p(10 * 60), "10 m")
        assertSnapshot(p(100 * 60), "1 h, 40 m")
        assertSnapshot(p(1 * 60 * 60), "1 h")
        assertSnapshot(p(2 * 60 * 60), "2 h")
        assertSnapshot(p(10 * 60 * 60), "10 h")
        assertSnapshot(p(100 * 60 * 60), "100 h")
        assertSnapshot(p(60 * 60 + 60 + 1), "1 h, 1 m, 1 s")
        assertSnapshot(p(2 * 60 * 60 + 2 * 60 + 2), "2 h, 2 m, 2 s")
        assertSnapshot(p(10 * 60 * 60 + 10 * 60 + 10), "10 h, 10 m, 10 s")
        assertSnapshot(p(100 * 60 * 60 + 100 * 60 + 100), "101 h, 41 m, 40 s")
        assertSnapshot(p(-1 * 60 * 60), "1 h ago")
        assertSnapshot(p(-1 * 60 * 60 - 30), "1 h, 30 s ago")
    }

    @kotlin.test.Test
    public fun printDurationDesignatorFractionalHour() {
        val printer = { SpanPrinter.new().fractional(FractionalUnit.Hour) }
        val p =
            { secs, nanos ->
                printer().durationToString(SignedDuration.new(secs, nanos))
            }
        val pp =
            { precision, secs, nanos ->
                printer().precision(precision).durationToString(SignedDuration.new(secs, nanos))
            }
        assertSnapshot(p(1 * 60 * 60, 0), "1h")
        assertSnapshot(pp(0, 1 * 60 * 60, 0), "1h")
        assertSnapshot(pp(1, 1 * 60 * 60, 0), "1.0h")
        assertSnapshot(pp(2, 1 * 60 * 60, 0), "1.00h")
        assertSnapshot(p(1 * 60 * 60 + 30 * 60, 0), "1.5h")
        assertSnapshot(pp(0, 1 * 60 * 60 + 30 * 60, 0), "1h")
        assertSnapshot(pp(1, 1 * 60 * 60 + 30 * 60, 0), "1.5h")
        assertSnapshot(pp(2, 1 * 60 * 60 + 30 * 60, 0), "1.50h")
        assertSnapshot(p(1 * 60 * 60 + 3 * 60, 0), "1.05h")
        assertSnapshot(p(1 * 60 * 60 + 3 * 60, 1), "1.05h")
        assertSnapshot(p(1, 0), "0.000277777h")
        // precision loss!
        assertSnapshot(p(1, 1), "0.000277777h")
        assertSnapshot(p(0, 0), "0h")
        // precision loss!
        assertSnapshot(p(0, 1), "0h")
        assertSnapshot(printer().durationToString(SignedDuration.MIN), "2562047788015215.502499999h ago")
    }

    @kotlin.test.Test
    public fun printDurationDesignatorFractionalMinute() {
        val printer = { SpanPrinter.new().fractional(FractionalUnit.Minute) }
        val p =
            { secs, nanos ->
                printer().durationToString(SignedDuration.new(secs, nanos))
            }
        val pp =
            { precision, secs, nanos ->
                printer().precision(precision).durationToString(SignedDuration.new(secs, nanos))
            }
        assertSnapshot(p(1 * 60 * 60, 0), "1h")
        assertSnapshot(p(1 * 60 * 60 + 30 * 60, 0), "1h 30m")
        assertSnapshot(p(60, 0), "1m")
        assertSnapshot(pp(0, 60, 0), "1m")
        assertSnapshot(pp(1, 60, 0), "1.0m")
        assertSnapshot(pp(2, 60, 0), "1.00m")
        assertSnapshot(p(90, 0), "1.5m")
        assertSnapshot(pp(0, 90, 0), "1m")
        assertSnapshot(pp(1, 90, 0), "1.5m")
        assertSnapshot(pp(2, 90, 0), "1.50m")
        assertSnapshot(p(1 * 60 * 60, 1), "1h")
        assertSnapshot(p(63, 0), "1.05m")
        assertSnapshot(p(63, 1), "1.05m")
        assertSnapshot(p(1, 0), "0.016666666m")
        // precision loss!
        assertSnapshot(p(1, 1), "0.016666666m")
        assertSnapshot(p(0, 0), "0m")
        // precision loss!
        assertSnapshot(p(0, 1), "0m")
        assertSnapshot(printer().durationToString(SignedDuration.MIN), "2562047788015215h 30.149999999m ago")
    }

    @kotlin.test.Test
    public fun printDurationDesignatorFractionalSecond() {
        val printer = { SpanPrinter.new().fractional(FractionalUnit.Second) }
        val p =
            { secs, nanos ->
                printer().durationToString(SignedDuration.new(secs, nanos))
            }
        val pp =
            { precision, secs, nanos ->
                printer().precision(precision).durationToString(SignedDuration.new(secs, nanos))
            }
        assertSnapshot(p(1 * 60 * 60, 0), "1h")
        assertSnapshot(p(1 * 60 * 60 + 30 * 60, 0), "1h 30m")
        assertSnapshot(p(1, 0), "1s")
        assertSnapshot(pp(0, 1, 0), "1s")
        assertSnapshot(pp(1, 1, 0), "1.0s")
        assertSnapshot(pp(2, 1, 0), "1.00s")
        assertSnapshot(p(1, 500000000), "1.5s")
        assertSnapshot(pp(0, 1, 500000000), "1s")
        assertSnapshot(pp(1, 1, 500000000), "1.5s")
        assertSnapshot(pp(2, 1, 500000000), "1.50s")
        assertSnapshot(p(1, 1), "1.000000001s")
        assertSnapshot(p(0, 1), "0.000000001s")
        assertSnapshot(p(0, 0), "0s")
        assertSnapshot(printer().durationToString(SignedDuration.MIN), "2562047788015215h 30m 8.999999999s ago")
    }

    @kotlin.test.Test
    public fun printDurationDesignatorFractionalMillisecond() {
        val printer =
            {
                SpanPrinter.new().fractional(FractionalUnit.Millisecond)
            }
        val p =
            { secs, nanos ->
                printer().durationToString(SignedDuration.new(secs, nanos))
            }
        val pp =
            { precision, secs, nanos ->
                printer().precision(precision).durationToString(SignedDuration.new(secs, nanos))
            }
        assertSnapshot(p(1 * 60 * 60, 0), "1h")
        assertSnapshot(p(1 * 60 * 60 + 30 * 60, 0), "1h 30m")
        assertSnapshot(p(1 * 60 * 60 + 30 * 60 + 10, 0), "1h 30m 10s")
        assertSnapshot(p(1, 0), "1s")
        assertSnapshot(pp(0, 1, 0), "1s")
        assertSnapshot(pp(1, 1, 0), "1s 0.0ms")
        assertSnapshot(pp(2, 1, 0), "1s 0.00ms")
        assertSnapshot(p(1, 500000000), "1s 500ms")
        assertSnapshot(pp(0, 1, 1500000), "1s 1ms")
        assertSnapshot(pp(1, 1, 1500000), "1s 1.5ms")
        assertSnapshot(pp(2, 1, 1500000), "1s 1.50ms")
        assertSnapshot(p(0, 1000001), "1.000001ms")
        assertSnapshot(p(0, 1), "0.000001ms")
        assertSnapshot(p(0, 0), "0ms")
        assertSnapshot(printer().durationToString(SignedDuration.MIN), "2562047788015215h 30m 8s 999.999999ms ago")
    }

    @kotlin.test.Test
    public fun printDurationDesignatorFractionalMicrosecond() {
        val printer =
            {
                SpanPrinter.new().fractional(FractionalUnit.Microsecond)
            }
        val p =
            { secs, nanos ->
                printer().durationToString(SignedDuration.new(secs, nanos))
            }
        val pp =
            { precision, secs, nanos ->
                printer().precision(precision).durationToString(SignedDuration.new(secs, nanos))
            }
        assertSnapshot(p(1 * 60 * 60, 0), "1h")
        assertSnapshot(p(1 * 60 * 60 + 30 * 60, 0), "1h 30m")
        assertSnapshot(p(1 * 60 * 60 + 30 * 60 + 10, 0), "1h 30m 10s")
        assertSnapshot(p(1, 0), "1s")
        assertSnapshot(pp(0, 1, 0), "1s")
        assertSnapshot(pp(1, 1, 0), "1s 0.0µs")
        assertSnapshot(pp(2, 1, 0), "1s 0.00µs")
        assertSnapshot(p(1, 500000000), "1s 500ms")
        assertSnapshot(pp(0, 1, 1500000), "1s 1ms 500µs")
        assertSnapshot(pp(1, 1, 1500000), "1s 1ms 500.0µs")
        assertSnapshot(pp(2, 1, 1500000), "1s 1ms 500.00µs")
        assertSnapshot(p(0, 1000001), "1ms 0.001µs")
        assertSnapshot(p(0, 1), "0.001µs")
        assertSnapshot(p(0, 0), "0µs")
        assertSnapshot(printer().durationToString(SignedDuration.MIN), "2562047788015215h 30m 8s 999ms 999.999µs ago")
    }

    @kotlin.test.Test
    public fun printSpanHms() {
        val printer = { SpanPrinter.new().hoursMinutesSeconds(true) }
        val p = { span -> printer().spanToString(span) }
        assertSnapshot(p(1.second()), "00:00:01")
        assertSnapshot(p(2.seconds()), "00:00:02")
        assertSnapshot(p(10.seconds()), "00:00:10")
        assertSnapshot(p(100.seconds()), "00:00:100")
        assertSnapshot(p(1.minute()), "00:01:00")
        assertSnapshot(p(2.minutes()), "00:02:00")
        assertSnapshot(p(10.minutes()), "00:10:00")
        assertSnapshot(p(100.minutes()), "00:100:00")
        assertSnapshot(p(1.hour()), "01:00:00")
        assertSnapshot(p(2.hours()), "02:00:00")
        assertSnapshot(p(10.hours()), "10:00:00")
        assertSnapshot(p(100.hours()), "100:00:00")
        assertSnapshot(p(1.hour().minutes(1).seconds(1)), "01:01:01")
        assertSnapshot(p(2.hours().minutes(2).seconds(2)), "02:02:02")
        assertSnapshot(p(10.hours().minutes(10).seconds(10)), "10:10:10")
        assertSnapshot(p(100.hours().minutes(100).seconds(100)), "100:100:100")
        assertSnapshot(p(1.day().hours(1).minutes(1).seconds(1)), "1d 01:01:01")
        assertSnapshot(p(1.day()), "1d 00:00:00")
        assertSnapshot(p(1.day().seconds(2)), "1d 00:00:02")
    }

    @kotlin.test.Test
    public fun printSpanHmsFmt() {
        val printer =
            {
                SpanPrinter.new().hoursMinutesSeconds(true).commaAfterDesignator(true).spacing(Spacing.BetweenUnitsAndDesignators)
            }
        val p = { span -> printer().spanToString(span) }
        assertSnapshot(p(1.day().hours(1).minutes(1).seconds(1)), "1 d, 01:01:01")
        assertSnapshot(p(1.year().months(1).weeks(1).days(1).hours(1).minutes(1).seconds(1)), "1 y, 1 mo, 1 w, 1 d, 01:01:01")
        assertSnapshot(p(1.day().hours(1).minutes(1).seconds(1).nanoseconds(1)), "1 d, 01:01:01.000000001")
    }

    @kotlin.test.Test
    public fun printSpanHmsSign() {
        val printer =
            { direction ->
                SpanPrinter.new().hoursMinutesSeconds(true).direction(direction)
            }
        val p = { direction, span -> printer(direction).spanToString(span) }
        assertSnapshot(p(Direction.Auto, 1.hour()), "01:00:00")
        assertSnapshot(p(Direction.Sign, 1.hour()), "01:00:00")
        assertSnapshot(p(Direction.ForceSign, 1.hour()), "+01:00:00")
        assertSnapshot(p(Direction.Suffix, 1.hour()), "01:00:00")
        assertSnapshot(p(Direction.Auto, -1.hour()), "-01:00:00")
        assertSnapshot(p(Direction.Sign, -1.hour()), "-01:00:00")
        assertSnapshot(p(Direction.ForceSign, -1.hour()), "-01:00:00")
        assertSnapshot(p(Direction.Suffix, -1.hour()), "01:00:00 ago")
        assertSnapshot(p(Direction.Auto, 1.day().hours(1)), "1d 01:00:00")
        assertSnapshot(p(Direction.Sign, 1.day().hours(1)), "1d 01:00:00")
        assertSnapshot(p(Direction.ForceSign, 1.day().hours(1)), "+1d 01:00:00")
        assertSnapshot(p(Direction.Suffix, 1.day().hours(1)), "1d 01:00:00")
        // This is the main change from above. With non-zero
        // calendar units, the default for expressing a negative
        // sign switches to a suffix in the HH:MM:SS format.
        assertSnapshot(p(Direction.Auto, -1.day().hours(1)), "1d 01:00:00 ago")
        assertSnapshot(p(Direction.Sign, -1.day().hours(1)), "-1d 01:00:00")
        assertSnapshot(p(Direction.ForceSign, -1.day().hours(1)), "-1d 01:00:00")
        assertSnapshot(p(Direction.Suffix, -1.day().hours(1)), "1d 01:00:00 ago")
    }

    @kotlin.test.Test
    public fun printSpanHmsFractionAuto() {
        val printer = { SpanPrinter.new().hoursMinutesSeconds(true) }
        val p = { span -> printer().spanToString(span) }
        assertSnapshot(p(1.nanosecond()), "00:00:00.000000001")
        assertSnapshot(p(-1.nanosecond()), "-00:00:00.000000001")
        assertSnapshot(printer().direction(Direction.ForceSign).spanToString(1.nanosecond()), "+00:00:00.000000001")
        assertSnapshot(p(1.second().nanoseconds(123)), "00:00:01.000000123")
        assertSnapshot(p(1.second().milliseconds(123)), "00:00:01.123")
        assertSnapshot(p(1.second().milliseconds(1123)), "00:00:02.123")
        assertSnapshot(p(1.second().milliseconds(61123)), "00:00:62.123")
    }

    @kotlin.test.Test
    public fun printSpanHmsFractionFixedPrecision() {
        val printer = { SpanPrinter.new().hoursMinutesSeconds(true) }
        val p =
            { precision, span ->
                printer().precision(precision).spanToString(span)
            }
        assertSnapshot(p(3, 1.second()), "00:00:01.000")
        assertSnapshot(p(3, 1.second().milliseconds(1)), "00:00:01.001")
        assertSnapshot(p(3, 1.second().milliseconds(123)), "00:00:01.123")
        assertSnapshot(p(3, 1.second().milliseconds(100)), "00:00:01.100")
        assertSnapshot(p(0, 1.second()), "00:00:01")
        assertSnapshot(p(0, 1.second().milliseconds(1)), "00:00:01")
        assertSnapshot(p(1, 1.second().milliseconds(999)), "00:00:01.9")
    }

    @kotlin.test.Test
    public fun printDurationHms() {
        val printer = { SpanPrinter.new().hoursMinutesSeconds(true) }
        val p =
            { secs ->
                printer().durationToString(SignedDuration.fromSecs(secs))
            }
        // Note the differences with `Span`, since with a `SignedDuration`,
        // all units are balanced.
        assertSnapshot(p(1), "00:00:01")
        assertSnapshot(p(2), "00:00:02")
        assertSnapshot(p(10), "00:00:10")
        assertSnapshot(p(100), "00:01:40")
        assertSnapshot(p(1 * 60), "00:01:00")
        assertSnapshot(p(2 * 60), "00:02:00")
        assertSnapshot(p(10 * 60), "00:10:00")
        assertSnapshot(p(100 * 60), "01:40:00")
        assertSnapshot(p(1 * 60 * 60), "01:00:00")
        assertSnapshot(p(2 * 60 * 60), "02:00:00")
        assertSnapshot(p(10 * 60 * 60), "10:00:00")
        assertSnapshot(p(100 * 60 * 60), "100:00:00")
        assertSnapshot(p(60 * 60 + 60 + 1), "01:01:01")
        assertSnapshot(p(2 * 60 * 60 + 2 * 60 + 2), "02:02:02")
        assertSnapshot(p(10 * 60 * 60 + 10 * 60 + 10), "10:10:10")
        assertSnapshot(p(100 * 60 * 60 + 100 * 60 + 100), "101:41:40")
    }

    @kotlin.test.Test
    public fun printDurationHmsSign() {
        val printer =
            { direction ->
                SpanPrinter.new().hoursMinutesSeconds(true).direction(direction)
            }
        val p =
            { direction, secs ->
                printer(direction).durationToString(SignedDuration.fromSecs(secs))
            }
        assertSnapshot(p(Direction.Auto, 1), "00:00:01")
        assertSnapshot(p(Direction.Sign, 1), "00:00:01")
        assertSnapshot(p(Direction.ForceSign, 1), "+00:00:01")
        assertSnapshot(p(Direction.Suffix, 1), "00:00:01")
        assertSnapshot(p(Direction.Auto, -1), "-00:00:01")
        assertSnapshot(p(Direction.Sign, -1), "-00:00:01")
        assertSnapshot(p(Direction.ForceSign, -1), "-00:00:01")
        assertSnapshot(p(Direction.Suffix, -1), "00:00:01 ago")
    }

    @kotlin.test.Test
    public fun printDurationHmsFractionAuto() {
        val printer = { SpanPrinter.new().hoursMinutesSeconds(true) }
        val p =
            { secs, nanos ->
                printer().durationToString(SignedDuration.new(secs, nanos))
            }
        assertSnapshot(p(0, 1), "00:00:00.000000001")
        assertSnapshot(p(0, -1), "-00:00:00.000000001")
        assertSnapshot(printer().direction(Direction.ForceSign).durationToString(SignedDuration.new(0L, 1)), "+00:00:00.000000001")
        assertSnapshot(p(1, 123), "00:00:01.000000123")
        assertSnapshot(p(1, 123000000), "00:00:01.123")
        assertSnapshot(p(1, 1123000000), "00:00:02.123")
        assertSnapshot(p(61, 1123000000), "00:01:02.123")
    }

    @kotlin.test.Test
    public fun printDurationHmsFractionFixedPrecision() {
        val printer = { SpanPrinter.new().hoursMinutesSeconds(true) }
        val p =
            { precision, secs, nanos ->
                printer().precision(precision).durationToString(SignedDuration.new(secs, nanos))
            }
        assertSnapshot(p(3, 1, 0), "00:00:01.000")
        assertSnapshot(p(3, 1, 1000000), "00:00:01.001")
        assertSnapshot(p(3, 1, 123000000), "00:00:01.123")
        assertSnapshot(p(3, 1, 100000000), "00:00:01.100")
        assertSnapshot(p(0, 1, 0), "00:00:01")
        assertSnapshot(p(0, 1, 1000000), "00:00:01")
        assertSnapshot(p(1, 1, 999000000), "00:00:01.9")
    }
}
