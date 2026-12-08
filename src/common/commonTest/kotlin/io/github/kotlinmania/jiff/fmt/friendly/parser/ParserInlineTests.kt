// port-lint: tests fmt/friendly/parser.rs
package io.github.kotlinmania.jiff.fmt.friendly.parser

public class ParserInlineTests {
    @kotlin.test.Test
    public fun parseSpanBasic() {
        val p = { s: String -> SpanParser.new().parseSpan(s).unwrap() }
        assertSnapshot(p("5 years"), "P5Y")
        assertSnapshot(p("5 years 4 months"), "P5Y4M")
        assertSnapshot(p("5 years 4 months 3 hours"), "P5Y4MT3H")
        assertSnapshot(p("5 years, 4 months, 3 hours"), "P5Y4MT3H")
        assertSnapshot(p("01:02:03"), "PT1H2M3S")
        assertSnapshot(p("5 days 01:02:03"), "P5DT1H2M3S")
        // This is Python's `String(timedelta)` format
        assertSnapshot(p("5 days, 01:02:03"), "P5DT1H2M3S")
        assertSnapshot(p("3yrs 5 days 01:02:03"), "P3Y5DT1H2M3S")
        assertSnapshot(p("3yrs 5 days, 01:02:03"), "P3Y5DT1H2M3S")
        assertSnapshot(p("3yrs 5 days, 01:02:03.123456789"), "P3Y5DT1H2M3.123456789S")
        assertSnapshot(p("999:999:999"), "PT999H999M999S")
    }

    @kotlin.test.Test
    public fun parseSpanFractional() {
        val p = { s: String -> SpanParser.new().parseSpan(s).unwrap() }
        assertSnapshot(p("1.5hrs"), "PT1H30M")
        assertSnapshot(p("1.5mins"), "PT1M30S")
        assertSnapshot(p("1.5secs"), "PT1.5S")
        assertSnapshot(p("1.5msecs"), "PT0.0015S")
        assertSnapshot(p("1.5µsecs"), "PT0.0000015S")
        assertSnapshot(p("1d 1.5hrs"), "P1DT1H30M")
        assertSnapshot(p("1h 1.5mins"), "PT1H1M30S")
        assertSnapshot(p("1m 1.5secs"), "PT1M1.5S")
        assertSnapshot(p("1s 1.5msecs"), "PT1.0015S")
        assertSnapshot(p("1ms 1.5µsecs"), "PT0.0010015S")
        assertSnapshot(p("1s2000ms"), "PT3S")
    }

    @kotlin.test.Test
    public fun parseSpanBoundaries() {
        val p = { s: String -> SpanParser.new().parseSpan(s).unwrap() }
        assertSnapshot(p("19998 years"), "P19998Y")
        assertSnapshot(p("19998 years ago"), "-P19998Y")
        assertSnapshot(p("239976 months"), "P239976M")
        assertSnapshot(p("239976 months ago"), "-P239976M")
        assertSnapshot(p("1043497 weeks"), "P1043497W")
        assertSnapshot(p("1043497 weeks ago"), "-P1043497W")
        assertSnapshot(p("7304484 days"), "P7304484D")
        assertSnapshot(p("7304484 days ago"), "-P7304484D")
        assertSnapshot(p("175307616 hours"), "PT175307616H")
        assertSnapshot(p("175307616 hours ago"), "-PT175307616H")
        assertSnapshot(p("10518456960 minutes"), "PT10518456960M")
        assertSnapshot(p("10518456960 minutes ago"), "-PT10518456960M")
        assertSnapshot(p("631107417600 seconds"), "PT631107417600S")
        assertSnapshot(p("631107417600 seconds ago"), "-PT631107417600S")
        assertSnapshot(p("631107417600000 milliseconds"), "PT631107417600S")
        assertSnapshot(p("631107417600000 milliseconds ago"), "-PT631107417600S")
        assertSnapshot(p("631107417600000000 microseconds"), "PT631107417600S")
        assertSnapshot(p("631107417600000000 microseconds ago"), "-PT631107417600S")
        assertSnapshot(p("9223372036854775807 nanoseconds"), "PT9223372036.854775807S")
        assertSnapshot(p("9223372036854775807 nanoseconds ago"), "-PT9223372036.854775807S")
        assertSnapshot(p("175307617 hours"), "PT175307616H60M")
        assertSnapshot(p("175307617 hours ago"), "-PT175307616H60M")
        assertSnapshot(p("10518456961 minutes"), "PT10518456960M60S")
        assertSnapshot(p("10518456961 minutes ago"), "-PT10518456960M60S")
        assertSnapshot(p("631107417601 seconds"), "PT631107417601S")
        assertSnapshot(p("631107417601 seconds ago"), "-PT631107417601S")
        assertSnapshot(p("631107417600001 milliseconds"), "PT631107417600.001S")
        assertSnapshot(p("631107417600001 milliseconds ago"), "-PT631107417600.001S")
        assertSnapshot(p("631107417600000001 microseconds"), "PT631107417600.000001S")
        assertSnapshot(p("631107417600000001 microseconds ago"), "-PT631107417600.000001S")
        // We don't include nanoseconds here, because that will fail to
        // parse due to overflowing i64.
    }

    @kotlin.test.Test
    public fun errSpanBasic() {
        val p = { s: String -> SpanParser.new().parseSpan(s).unwrapErr() }
        assertSnapshot(p(""), "failed to parse \"\" in the \"friendly\" format: an empty string is not a valid duration")
        assertSnapshot(p(" "), "failed to parse \" \" in the \"friendly\" format: parsing a friendly duration requires it to start with a unit value (a decimal integer) after an optional sign, but no integer was found")
        assertSnapshot(p("a"), "failed to parse \"a\" in the \"friendly\" format: parsing a friendly duration requires it to start with a unit value (a decimal integer) after an optional sign, but no integer was found")
        assertSnapshot(p("2 months 1 year"), "failed to parse \"2 months 1 year\" in the \"friendly\" format: found value 1 with unit year after unit month, but units must be written from largest to smallest (and they can't be repeated)")
        assertSnapshot(p("1 year 1 mont"), "failed to parse \"1 year 1 mont\" in the \"friendly\" format: parsed value 'P1Y1M', but unparsed input \"nt\" remains (expected no unparsed input)")
        assertSnapshot(p("2 months,"), "failed to parse \"2 months,\" in the \"friendly\" format: expected whitespace after comma, but found end of input")
        assertSnapshot(p("2 months, "), "failed to parse \"2 months, \" in the \"friendly\" format: found comma at the end of duration, but a comma indicates at least one more unit follows and none were found after months")
        assertSnapshot(p("2 months ,"), "failed to parse \"2 months ,\" in the \"friendly\" format: parsed value 'P2M', but unparsed input \",\" remains (expected no unparsed input)")
    }

    @kotlin.test.Test
    public fun errSpanSign() {
        val p = { s: String -> SpanParser.new().parseSpan(s).unwrapErr() }
        assertSnapshot(p("1yago"), "failed to parse \"1yago\" in the \"friendly\" format: parsed value 'P1Y', but unparsed input \"ago\" remains (expected no unparsed input)")
        assertSnapshot(p("1 year 1 monthago"), "failed to parse \"1 year 1 monthago\" in the \"friendly\" format: parsed value 'P1Y1M', but unparsed input \"ago\" remains (expected no unparsed input)")
        assertSnapshot(p("+1 year 1 month ago"), "failed to parse \"+1 year 1 month ago\" in the \"friendly\" format: expected to find either a prefix sign (+/-) or a suffix sign (ago), but found both")
        assertSnapshot(p("-1 year 1 month ago"), "failed to parse \"-1 year 1 month ago\" in the \"friendly\" format: expected to find either a prefix sign (+/-) or a suffix sign (ago), but found both")
    }

    @kotlin.test.Test
    public fun errSpanOverflowFraction() {
        val p = { s: String -> SpanParser.new().parseSpan(s).unwrap() }
        val pe = { s: String -> SpanParser.new().parseSpan(s).unwrapErr() }
        assertSnapshot(pe("640330789636854776 micros"), "failed to parse \"640330789636854776 micros\" in the \"friendly\" format: failed to set nanosecond value 9223372036854776000 on span determined from 640330789636854776.0: parameter 'nanoseconds' with value 9223372036854776000 is not in the required range of -9223372036854775807..=9223372036854775807")
        // one fewer is okay
        assertSnapshot(p("640330789636854775 micros"), "PT640330789636.854775S")
        assertSnapshot(pe("640330789636854775.808 micros"), "failed to parse \"640330789636854775.808 micros\" in the \"friendly\" format: failed to set nanosecond value 9223372036854775808 on span determined from 640330789636854775.808000000: parameter 'nanoseconds' with value 9223372036854775808 is not in the required range of -9223372036854775807..=9223372036854775807")
        // one fewer is okay
        assertSnapshot(p("640330789636854775.807 micros"), "PT640330789636.854775807S")
    }

    @kotlin.test.Test
    public fun errSpanOverflowUnits() {
        val p = { s: String -> SpanParser.new().parseSpan(s).unwrapErr() }
        assertSnapshot(p("19999 years"), "failed to parse \"19999 years\" in the \"friendly\" format: failed to set value 19999 as year unit on span: parameter 'years' with value 19999 is not in the required range of -19998..=19998")
        assertSnapshot(p("19999 years ago"), "failed to parse \"19999 years ago\" in the \"friendly\" format: failed to set value 19999 as year unit on span: parameter 'years' with value 19999 is not in the required range of -19998..=19998")
        assertSnapshot(p("239977 months"), "failed to parse \"239977 months\" in the \"friendly\" format: failed to set value 239977 as month unit on span: parameter 'months' with value 239977 is not in the required range of -239976..=239976")
        assertSnapshot(p("239977 months ago"), "failed to parse \"239977 months ago\" in the \"friendly\" format: failed to set value 239977 as month unit on span: parameter 'months' with value 239977 is not in the required range of -239976..=239976")
        assertSnapshot(p("1043498 weeks"), "failed to parse \"1043498 weeks\" in the \"friendly\" format: failed to set value 1043498 as week unit on span: parameter 'weeks' with value 1043498 is not in the required range of -1043497..=1043497")
        assertSnapshot(p("1043498 weeks ago"), "failed to parse \"1043498 weeks ago\" in the \"friendly\" format: failed to set value 1043498 as week unit on span: parameter 'weeks' with value 1043498 is not in the required range of -1043497..=1043497")
        assertSnapshot(p("7304485 days"), "failed to parse \"7304485 days\" in the \"friendly\" format: failed to set value 7304485 as day unit on span: parameter 'days' with value 7304485 is not in the required range of -7304484..=7304484")
        assertSnapshot(p("7304485 days ago"), "failed to parse \"7304485 days ago\" in the \"friendly\" format: failed to set value 7304485 as day unit on span: parameter 'days' with value 7304485 is not in the required range of -7304484..=7304484")
        assertSnapshot(p("9223372036854775808 nanoseconds"), "failed to parse \"9223372036854775808 nanoseconds\" in the \"friendly\" format: number '9223372036854775808' too big to parse into 64-bit integer")
        assertSnapshot(p("9223372036854775808 nanoseconds ago"), "failed to parse \"9223372036854775808 nanoseconds ago\" in the \"friendly\" format: number '9223372036854775808' too big to parse into 64-bit integer")
    }

    @kotlin.test.Test
    public fun errSpanFraction() {
        val p = { s: String -> SpanParser.new().parseSpan(s).unwrapErr() }
        assertSnapshot(p("1.5 years"), "failed to parse \"1.5 years\" in the \"friendly\" format: fractional year units are not allowed")
        assertSnapshot(p("1.5 nanos"), "failed to parse \"1.5 nanos\" in the \"friendly\" format: fractional nanosecond units are not allowed")
    }

    @kotlin.test.Test
    public fun errSpanHms() {
        val p = { s: String -> SpanParser.new().parseSpan(s).unwrapErr() }
        assertSnapshot(p("05:"), "failed to parse \"05:\" in the \"friendly\" format: expected to parse minute in 'HH:MM:SS' format following parsed hour of 5")
        assertSnapshot(p("05:06"), "failed to parse \"05:06\" in the \"friendly\" format: when parsing 'HH:MM:SS' format, expected to see a ':' after the parsed minute of 6")
        assertSnapshot(p("05:06:"), "failed to parse \"05:06:\" in the \"friendly\" format: expected to parse second in 'HH:MM:SS' format following parsed minute of 6")
        assertSnapshot(p("2 hours, 05:06:07"), "failed to parse \"2 hours, 05:06:07\" in the \"friendly\" format: found 'HH:MM:SS' after unit hour, but 'HH:MM:SS' can only appear after years, months, weeks or days")
    }

    @kotlin.test.Test
    public fun parseDurationBasic() {
        val p = { s: String -> SpanParser.new().parseDuration(s).unwrap() }
        assertSnapshot(p("1 hour, 2 minutes, 3 seconds"), "PT1H2M3S")
        assertSnapshot(p("01:02:03"), "PT1H2M3S")
        assertSnapshot(p("999:999:999"), "PT1015H55M39S")
    }

    @kotlin.test.Test
    public fun parseDurationNegate() {
        val p = { s: String -> SpanParser.new().parseDuration(s).unwrap() }
        val perr = { s: String -> SpanParser.new().parseDuration(s).unwrapErr() }
        assertSnapshot(p("9223372036854775807s"), "PT2562047788015215H30M7S")
        assertSnapshot(perr("9223372036854775808s"), "failed to parse \"9223372036854775808s\" in the \"friendly\" format: number '9223372036854775808' too big to parse into 64-bit integer")
        // This is kinda bush league, since -9223372036854775808 is the
        // minimum i64 value. But we fail to parse it because its absolute
        // value does not fit into an i64. Normally this would be bad juju
        // because it could imply that `SignedDuration.MIN` could serialize
        // successfully but then fail to deserialize. But the friendly printer
        // will try to use larger units before going to smaller units. So
        // `- 9223372036854775808s` will never actually be emitted by the
        // friendly printer.
        assertSnapshot(perr("-9223372036854775808s"), "failed to parse \"-9223372036854775808s\" in the \"friendly\" format: number '9223372036854775808' too big to parse into 64-bit integer")
    }

    @kotlin.test.Test
    public fun parseDurationFractional() {
        val p = { s: String -> SpanParser.new().parseDuration(s).unwrap() }
        assertSnapshot(p("1.5hrs"), "PT1H30M")
        assertSnapshot(p("1.5mins"), "PT1M30S")
        assertSnapshot(p("1.5secs"), "PT1.5S")
        assertSnapshot(p("1.5msecs"), "PT0.0015S")
        assertSnapshot(p("1.5µsecs"), "PT0.0000015S")
        assertSnapshot(p("1h 1.5mins"), "PT1H1M30S")
        assertSnapshot(p("1m 1.5secs"), "PT1M1.5S")
        assertSnapshot(p("1s 1.5msecs"), "PT1.0015S")
        assertSnapshot(p("1ms 1.5µsecs"), "PT0.0010015S")
        assertSnapshot(p("1s2000ms"), "PT3S")
    }

    @kotlin.test.Test
    public fun parseDurationBoundaries() {
        val p = { s: String -> SpanParser.new().parseDuration(s).unwrap() }
        val pe = { s: String -> SpanParser.new().parseDuration(s).unwrapErr() }
        assertSnapshot(p("175307616 hours"), "PT175307616H")
        assertSnapshot(p("175307616 hours ago"), "-PT175307616H")
        assertSnapshot(p("10518456960 minutes"), "PT175307616H")
        assertSnapshot(p("10518456960 minutes ago"), "-PT175307616H")
        assertSnapshot(p("631107417600 seconds"), "PT175307616H")
        assertSnapshot(p("631107417600 seconds ago"), "-PT175307616H")
        assertSnapshot(p("631107417600000 milliseconds"), "PT175307616H")
        assertSnapshot(p("631107417600000 milliseconds ago"), "-PT175307616H")
        assertSnapshot(p("631107417600000000 microseconds"), "PT175307616H")
        assertSnapshot(p("631107417600000000 microseconds ago"), "-PT175307616H")
        assertSnapshot(p("9223372036854775807 nanoseconds"), "PT2562047H47M16.854775807S")
        assertSnapshot(p("9223372036854775807 nanoseconds ago"), "-PT2562047H47M16.854775807S")
        assertSnapshot(p("175307617 hours"), "PT175307617H")
        assertSnapshot(p("175307617 hours ago"), "-PT175307617H")
        assertSnapshot(p("10518456961 minutes"), "PT175307616H1M")
        assertSnapshot(p("10518456961 minutes ago"), "-PT175307616H1M")
        assertSnapshot(p("631107417601 seconds"), "PT175307616H1S")
        assertSnapshot(p("631107417601 seconds ago"), "-PT175307616H1S")
        assertSnapshot(p("631107417600001 milliseconds"), "PT175307616H0.001S")
        assertSnapshot(p("631107417600001 milliseconds ago"), "-PT175307616H0.001S")
        assertSnapshot(p("631107417600000001 microseconds"), "PT175307616H0.000001S")
        assertSnapshot(p("631107417600000001 microseconds ago"), "-PT175307616H0.000001S")
        // We don't include nanoseconds here, because that will fail to
        // parse due to overflowing i64.
        // The above were copied from the corresponding `Span` test, which has
        // tighter limits on components. But a `SignedDuration` supports the
        // full range of `Long` seconds.
        assertSnapshot(p("2562047788015215hours"), "PT2562047788015215H")
        assertSnapshot(p("-2562047788015215hours"), "-PT2562047788015215H")
        assertSnapshot(pe("2562047788015216hrs"), "failed to parse \"2562047788015216hrs\" in the \"friendly\" format: converting 2562047788015216 hours to seconds overflows i64")
        assertSnapshot(p("153722867280912930minutes"), "PT2562047788015215H30M")
        assertSnapshot(p("153722867280912930minutes ago"), "-PT2562047788015215H30M")
        assertSnapshot(pe("153722867280912931mins"), "failed to parse \"153722867280912931mins\" in the \"friendly\" format: parameter 'minutes-to-seconds' with value 60 is not in the required range of -9223372036854775808..=9223372036854775807")
        assertSnapshot(p("9223372036854775807seconds"), "PT2562047788015215H30M7S")
        assertSnapshot(p("-9223372036854775807seconds"), "-PT2562047788015215H30M7S")
        assertSnapshot(pe("9223372036854775808s"), "failed to parse \"9223372036854775808s\" in the \"friendly\" format: number '9223372036854775808' too big to parse into 64-bit integer")
        assertSnapshot(pe("-9223372036854775808s"), "failed to parse \"-9223372036854775808s\" in the \"friendly\" format: number '9223372036854775808' too big to parse into 64-bit integer")
    }

    @kotlin.test.Test
    public fun errDurationBasic() {
        val p = { s: String -> SpanParser.new().parseDuration(s).unwrapErr() }
        assertSnapshot(p(""), "failed to parse \"\" in the \"friendly\" format: an empty string is not a valid duration")
        assertSnapshot(p(" "), "failed to parse \" \" in the \"friendly\" format: parsing a friendly duration requires it to start with a unit value (a decimal integer) after an optional sign, but no integer was found")
        assertSnapshot(p("5"), "failed to parse \"5\" in the \"friendly\" format: expected to find unit designator suffix (e.g., 'years' or 'secs'), but found end of input")
        assertSnapshot(p("a"), "failed to parse \"a\" in the \"friendly\" format: parsing a friendly duration requires it to start with a unit value (a decimal integer) after an optional sign, but no integer was found")
        assertSnapshot(p("2 minutes 1 hour"), "failed to parse \"2 minutes 1 hour\" in the \"friendly\" format: found value 1 with unit hour after unit minute, but units must be written from largest to smallest (and they can't be repeated)")
        assertSnapshot(p("1 hour 1 minut"), "failed to parse \"1 hour 1 minut\" in the \"friendly\" format: parsed value 'PT1H1M', but unparsed input \"ut\" remains (expected no unparsed input)")
        assertSnapshot(p("2 minutes,"), "failed to parse \"2 minutes,\" in the \"friendly\" format: expected whitespace after comma, but found end of input")
        assertSnapshot(p("2 minutes, "), "failed to parse \"2 minutes, \" in the \"friendly\" format: found comma at the end of duration, but a comma indicates at least one more unit follows and none were found after minutes")
        assertSnapshot(p("2 minutes ,"), "failed to parse \"2 minutes ,\" in the \"friendly\" format: parsed value 'PT2M', but unparsed input \",\" remains (expected no unparsed input)")
    }

    @kotlin.test.Test
    public fun errDurationSign() {
        val p = { s: String -> SpanParser.new().parseDuration(s).unwrapErr() }
        assertSnapshot(p("1hago"), "failed to parse \"1hago\" in the \"friendly\" format: parsed value 'PT1H', but unparsed input \"ago\" remains (expected no unparsed input)")
        assertSnapshot(p("1 hour 1 minuteago"), "failed to parse \"1 hour 1 minuteago\" in the \"friendly\" format: parsed value 'PT1H1M', but unparsed input \"ago\" remains (expected no unparsed input)")
        assertSnapshot(p("+1 hour 1 minute ago"), "failed to parse \"+1 hour 1 minute ago\" in the \"friendly\" format: expected to find either a prefix sign (+/-) or a suffix sign (ago), but found both")
        assertSnapshot(p("-1 hour 1 minute ago"), "failed to parse \"-1 hour 1 minute ago\" in the \"friendly\" format: expected to find either a prefix sign (+/-) or a suffix sign (ago), but found both")
    }

    @kotlin.test.Test
    public fun errDurationOverflowFraction() {
        val p = { s: String -> SpanParser.new().parseDuration(s).unwrap() }
        val pe = { s: String -> SpanParser.new().parseDuration(s).unwrapErr() }
        assertSnapshot(pe("9223372036854775808 micros"), "failed to parse \"9223372036854775808 micros\" in the \"friendly\" format: number '9223372036854775808' too big to parse into 64-bit integer")
        // one fewer is okay
        assertSnapshot(p("9223372036854775807 micros"), "PT2562047788H54.775807S")
    }

    @kotlin.test.Test
    public fun errDurationFraction() {
        val p = { s: String -> SpanParser.new().parseDuration(s).unwrapErr() }
        assertSnapshot(p("1.5 nanos"), "failed to parse \"1.5 nanos\" in the \"friendly\" format: fractional nanosecond units are not allowed")
    }

    @kotlin.test.Test
    public fun errDurationHms() {
        val p = { s: String -> SpanParser.new().parseDuration(s).unwrapErr() }
        assertSnapshot(p("05:"), "failed to parse \"05:\" in the \"friendly\" format: expected to parse minute in 'HH:MM:SS' format following parsed hour of 5")
        assertSnapshot(p("05:06"), "failed to parse \"05:06\" in the \"friendly\" format: when parsing 'HH:MM:SS' format, expected to see a ':' after the parsed minute of 6")
        assertSnapshot(p("05:06:"), "failed to parse \"05:06:\" in the \"friendly\" format: expected to parse second in 'HH:MM:SS' format following parsed minute of 6")
        assertSnapshot(p("2 hours, 05:06:07"), "failed to parse \"2 hours, 05:06:07\" in the \"friendly\" format: found 'HH:MM:SS' after unit hour, but 'HH:MM:SS' can only appear after years, months, weeks or days")
    }
}
