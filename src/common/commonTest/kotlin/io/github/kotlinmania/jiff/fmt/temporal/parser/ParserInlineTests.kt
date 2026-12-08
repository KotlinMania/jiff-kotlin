// port-lint: tests fmt/temporal/parser.rs
package io.github.kotlinmania.jiff.fmt.temporal.parser

import io.github.kotlinmania.rustlang.core.result.Result

public class ParserInlineTests {
    @kotlin.test.Test
    public fun okSignedDuration() {
        val p = { input -> SpanParser.new().parseSignedDuration(input).unwrap() }
        assertDebugSnapshot(p("PT0s".encodeToByteArray()), "\n        Parsed {\n            value: 0s,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT0.000000001s".encodeToByteArray()), "\n        Parsed {\n            value: 1ns,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT1s".encodeToByteArray()), "\n        Parsed {\n            value: 1s,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT59s".encodeToByteArray()), "\n        Parsed {\n            value: 59s,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT60s".encodeToByteArray()), "\n        Parsed {\n            value: 1m,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT1m".encodeToByteArray()), "\n        Parsed {\n            value: 1m,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT1m0.000000001s".encodeToByteArray()), "\n        Parsed {\n            value: 1m 1ns,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT1.25m".encodeToByteArray()), "\n        Parsed {\n            value: 1m 15s,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT1h".encodeToByteArray()), "\n        Parsed {\n            value: 1h,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT1h0.000000001s".encodeToByteArray()), "\n        Parsed {\n            value: 1h 1ns,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT1.25h".encodeToByteArray()), "\n        Parsed {\n            value: 1h 15m,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("-PT2562047788015215h30m8.999999999s".encodeToByteArray()), "\n        Parsed {\n            value: 2562047788015215h 30m 8s 999ms 999µs 999ns ago,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT2562047788015215h30m7.999999999s".encodeToByteArray()), "\n        Parsed {\n            value: 2562047788015215h 30m 7s 999ms 999µs 999ns,\n            input: \"\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun errSignedDuration() {
        val p =
            { input ->
                SpanParser.new().parseSignedDuration(input).unwrapErr()
            }
        assertSnapshot(p("P0d".encodeToByteArray()), "failed to parse ISO 8601 duration string into `SignedDuration`: parsing ISO 8601 duration into SignedDuration requires that the duration contain a time component and no components of days or greater")
        assertSnapshot(p("PT0d".encodeToByteArray()), "failed to parse ISO 8601 duration string into `SignedDuration`: expected to find time unit designator suffix (H, M or S), but found \"d\" instead")
        assertSnapshot(p("P0dT1s".encodeToByteArray()), "failed to parse ISO 8601 duration string into `SignedDuration`: parsing ISO 8601 duration into SignedDuration requires that the duration contain a time component and no components of days or greater")
        assertSnapshot(p("".encodeToByteArray()), "failed to parse ISO 8601 duration string into `SignedDuration`: expected to find duration beginning with 'P' or 'p', but found end of input")
        assertSnapshot(p("P".encodeToByteArray()), "failed to parse ISO 8601 duration string into `SignedDuration`: parsing ISO 8601 duration into SignedDuration requires that the duration contain a time component and no components of days or greater")
        assertSnapshot(p("PT".encodeToByteArray()), "failed to parse ISO 8601 duration string into `SignedDuration`: expected at least one unit of time (hours, minutes or seconds) in ISO 8601 duration when parsing into a `SignedDuration`")
        assertSnapshot(p("PTs".encodeToByteArray()), "failed to parse ISO 8601 duration string into `SignedDuration`: expected at least one unit of time (hours, minutes or seconds) in ISO 8601 duration when parsing into a `SignedDuration`")
        assertSnapshot(p("PT1s1m".encodeToByteArray()), "failed to parse ISO 8601 duration string into `SignedDuration`: found value 1 with unit minute after unit second, but units must be written from largest to smallest (and they can't be repeated)")
        assertSnapshot(p("PT1s1h".encodeToByteArray()), "failed to parse ISO 8601 duration string into `SignedDuration`: found value 1 with unit hour after unit second, but units must be written from largest to smallest (and they can't be repeated)")
        assertSnapshot(p("PT1m1h".encodeToByteArray()), "failed to parse ISO 8601 duration string into `SignedDuration`: found value 1 with unit hour after unit minute, but units must be written from largest to smallest (and they can't be repeated)")
        assertSnapshot(p("-PT9223372036854775809s".encodeToByteArray()), "failed to parse ISO 8601 duration string into `SignedDuration`: failed to parse \"9223372036854775809\" as 64-bit signed integer: number '9223372036854775809' too big to parse into 64-bit integer")
        assertSnapshot(p("PT9223372036854775808s".encodeToByteArray()), "failed to parse ISO 8601 duration string into `SignedDuration`: failed to parse \"9223372036854775808\" as 64-bit signed integer: number '9223372036854775808' too big to parse into 64-bit integer")
        assertSnapshot(p("PT1m9223372036854775807s".encodeToByteArray()), "failed to parse ISO 8601 duration string into `SignedDuration`: adding value 9223372036854775807 from unit second overflowed signed duration 1m")
        assertSnapshot(p("PT2562047788015215.6h".encodeToByteArray()), "failed to parse ISO 8601 duration string into `SignedDuration`: adding fractional duration 36m from unit hour to 2562047788015215h overflowed signed duration limits")
    }

    @kotlin.test.Test
    public fun okTemporalDurationBasic() {
        val p = { input -> SpanParser.new().parseTemporalDuration(input).unwrap() }
        assertDebugSnapshot(p("P5d".encodeToByteArray()), "\n        Parsed {\n            value: 5d,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("-P5d".encodeToByteArray()), "\n        Parsed {\n            value: 5d ago,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("+P5d".encodeToByteArray()), "\n        Parsed {\n            value: 5d,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("P5DT1s".encodeToByteArray()), "\n        Parsed {\n            value: 5d 1s,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT1S".encodeToByteArray()), "\n        Parsed {\n            value: 1s,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT0S".encodeToByteArray()), "\n        Parsed {\n            value: 0s,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("P0Y".encodeToByteArray()), "\n        Parsed {\n            value: 0s,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("P1Y1M1W1DT1H1M1S".encodeToByteArray()), "\n        Parsed {\n            value: 1y 1mo 1w 1d 1h 1m 1s,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("P1y1m1w1dT1h1m1s".encodeToByteArray()), "\n        Parsed {\n            value: 1y 1mo 1w 1d 1h 1m 1s,\n            input: \"\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun okTemporalDurationFractional() {
        val p = { input -> SpanParser.new().parseTemporalDuration(input).unwrap() }
        assertDebugSnapshot(p("PT0.5h".encodeToByteArray()), "\n        Parsed {\n            value: 30m,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT0.123456789h".encodeToByteArray()), "\n        Parsed {\n            value: 7m 24s 444ms 440µs 400ns,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT1.123456789h".encodeToByteArray()), "\n        Parsed {\n            value: 1h 7m 24s 444ms 440µs 400ns,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT0.5m".encodeToByteArray()), "\n        Parsed {\n            value: 30s,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT0.123456789m".encodeToByteArray()), "\n        Parsed {\n            value: 7s 407ms 407µs 340ns,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT1.123456789m".encodeToByteArray()), "\n        Parsed {\n            value: 1m 7s 407ms 407µs 340ns,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT0.5s".encodeToByteArray()), "\n        Parsed {\n            value: 500ms,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT0.123456789s".encodeToByteArray()), "\n        Parsed {\n            value: 123ms 456µs 789ns,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT1.123456789s".encodeToByteArray()), "\n        Parsed {\n            value: 1s 123ms 456µs 789ns,\n            input: \"\",\n        }\n        ")
        // The tests below all have a whole second value that exceeds the
        // maximum allowed seconds in a span. But they should still parse
        // correctly by spilling over into milliseconds, microseconds and
        // nanoseconds.
        assertDebugSnapshot(p("PT1902545624836.854775807s".encodeToByteArray()), "\n        Parsed {\n            value: 631107417600s 631107417600000ms 631107417600000000µs 9223372036854775807ns,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("PT175307616h10518456960m640330789636.854775807s".encodeToByteArray()), "\n        Parsed {\n            value: 175307616h 10518456960m 631107417600s 9223372036854ms 775µs 807ns,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("-PT1902545624836.854775807s".encodeToByteArray()), "\n        Parsed {\n            value: 631107417600s 631107417600000ms 631107417600000000µs 9223372036854775807ns ago,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("-PT175307616h10518456960m640330789636.854775807s".encodeToByteArray()), "\n        Parsed {\n            value: 175307616h 10518456960m 631107417600s 9223372036854ms 775µs 807ns ago,\n            input: \"\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun okTemporalDurationUnbalanced() {
        val p = { input -> SpanParser.new().parseTemporalDuration(input).unwrap() }
        assertDebugSnapshot(p("PT175307616h10518456960m1774446656760s".encodeToByteArray()), "\n        Parsed {\n            value: 175307616h 10518456960m 631107417600s 631107417600000ms 512231821560000000µs,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("Pt843517082H".encodeToByteArray()), "\n        Parsed {\n            value: 175307616h 10518456960m 631107417600s 631107417600000ms 512231824800000000µs,\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("Pt843517081H".encodeToByteArray()), "\n        Parsed {\n            value: 175307616h 10518456960m 631107417600s 631107417600000ms 512231821200000000µs,\n            input: \"\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun okTemporalDatetimeBasic() {
        val p =
            { input ->
                DateTimeParser.new().parseTemporalDatetime(input).unwrap()
            }
        assertDebugSnapshot(p("2024-06-01".encodeToByteArray()), "\n        Parsed {\n            value: ParsedDateTime {\n                input: \"2024-06-01\",\n                date: ParsedDate {\n                    input: \"2024-06-01\",\n                    date: 2024-06-01,\n                },\n                time: None,\n                offset: None,\n                annotations: ParsedAnnotations {\n                    input: \"\",\n                    time_zone: None,\n                },\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("2024-06-01[America/New_York]".encodeToByteArray()), "\n        Parsed {\n            value: ParsedDateTime {\n                input: \"2024-06-01[America/New_York]\",\n                date: ParsedDate {\n                    input: \"2024-06-01\",\n                    date: 2024-06-01,\n                },\n                time: None,\n                offset: None,\n                annotations: ParsedAnnotations {\n                    input: \"[America/New_York]\",\n                    time_zone: Some(\n                        Named {\n                            critical: false,\n                            name: \"America/New_York\",\n                        },\n                    ),\n                },\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("2024-06-01T01:02:03".encodeToByteArray()), "\n        Parsed {\n            value: ParsedDateTime {\n                input: \"2024-06-01T01:02:03\",\n                date: ParsedDate {\n                    input: \"2024-06-01\",\n                    date: 2024-06-01,\n                },\n                time: Some(\n                    ParsedTime {\n                        input: \"01:02:03\",\n                        time: 01:02:03,\n                        extended: true,\n                    },\n                ),\n                offset: None,\n                annotations: ParsedAnnotations {\n                    input: \"\",\n                    time_zone: None,\n                },\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("2024-06-01T01:02:03-05".encodeToByteArray()), "\n        Parsed {\n            value: ParsedDateTime {\n                input: \"2024-06-01T01:02:03-05\",\n                date: ParsedDate {\n                    input: \"2024-06-01\",\n                    date: 2024-06-01,\n                },\n                time: Some(\n                    ParsedTime {\n                        input: \"01:02:03\",\n                        time: 01:02:03,\n                        extended: true,\n                    },\n                ),\n                offset: Some(\n                    ParsedOffset {\n                        kind: Numeric(\n                            -05,\n                        ),\n                    },\n                ),\n                annotations: ParsedAnnotations {\n                    input: \"\",\n                    time_zone: None,\n                },\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("2024-06-01T01:02:03-05[America/New_York]".encodeToByteArray()), "\n        Parsed {\n            value: ParsedDateTime {\n                input: \"2024-06-01T01:02:03-05[America/New_York]\",\n                date: ParsedDate {\n                    input: \"2024-06-01\",\n                    date: 2024-06-01,\n                },\n                time: Some(\n                    ParsedTime {\n                        input: \"01:02:03\",\n                        time: 01:02:03,\n                        extended: true,\n                    },\n                ),\n                offset: Some(\n                    ParsedOffset {\n                        kind: Numeric(\n                            -05,\n                        ),\n                    },\n                ),\n                annotations: ParsedAnnotations {\n                    input: \"[America/New_York]\",\n                    time_zone: Some(\n                        Named {\n                            critical: false,\n                            name: \"America/New_York\",\n                        },\n                    ),\n                },\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("2024-06-01T01:02:03Z[America/New_York]".encodeToByteArray()), "\n        Parsed {\n            value: ParsedDateTime {\n                input: \"2024-06-01T01:02:03Z[America/New_York]\",\n                date: ParsedDate {\n                    input: \"2024-06-01\",\n                    date: 2024-06-01,\n                },\n                time: Some(\n                    ParsedTime {\n                        input: \"01:02:03\",\n                        time: 01:02:03,\n                        extended: true,\n                    },\n                ),\n                offset: Some(\n                    ParsedOffset {\n                        kind: Zulu,\n                    },\n                ),\n                annotations: ParsedAnnotations {\n                    input: \"[America/New_York]\",\n                    time_zone: Some(\n                        Named {\n                            critical: false,\n                            name: \"America/New_York\",\n                        },\n                    ),\n                },\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("2024-06-01T01:02:03-01[America/New_York]".encodeToByteArray()), "\n        Parsed {\n            value: ParsedDateTime {\n                input: \"2024-06-01T01:02:03-01[America/New_York]\",\n                date: ParsedDate {\n                    input: \"2024-06-01\",\n                    date: 2024-06-01,\n                },\n                time: Some(\n                    ParsedTime {\n                        input: \"01:02:03\",\n                        time: 01:02:03,\n                        extended: true,\n                    },\n                ),\n                offset: Some(\n                    ParsedOffset {\n                        kind: Numeric(\n                            -01,\n                        ),\n                    },\n                ),\n                annotations: ParsedAnnotations {\n                    input: \"[America/New_York]\",\n                    time_zone: Some(\n                        Named {\n                            critical: false,\n                            name: \"America/New_York\",\n                        },\n                    ),\n                },\n            },\n            input: \"\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun okTemporalDatetimeIncomplete() {
        val p =
            { input ->
                DateTimeParser.new().parseTemporalDatetime(input).unwrap()
            }
        assertDebugSnapshot(p("2024-06-01T01".encodeToByteArray()), "\n        Parsed {\n            value: ParsedDateTime {\n                input: \"2024-06-01T01\",\n                date: ParsedDate {\n                    input: \"2024-06-01\",\n                    date: 2024-06-01,\n                },\n                time: Some(\n                    ParsedTime {\n                        input: \"01\",\n                        time: 01:00:00,\n                        extended: false,\n                    },\n                ),\n                offset: None,\n                annotations: ParsedAnnotations {\n                    input: \"\",\n                    time_zone: None,\n                },\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("2024-06-01T0102".encodeToByteArray()), "\n        Parsed {\n            value: ParsedDateTime {\n                input: \"2024-06-01T0102\",\n                date: ParsedDate {\n                    input: \"2024-06-01\",\n                    date: 2024-06-01,\n                },\n                time: Some(\n                    ParsedTime {\n                        input: \"0102\",\n                        time: 01:02:00,\n                        extended: false,\n                    },\n                ),\n                offset: None,\n                annotations: ParsedAnnotations {\n                    input: \"\",\n                    time_zone: None,\n                },\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("2024-06-01T01:02".encodeToByteArray()), "\n        Parsed {\n            value: ParsedDateTime {\n                input: \"2024-06-01T01:02\",\n                date: ParsedDate {\n                    input: \"2024-06-01\",\n                    date: 2024-06-01,\n                },\n                time: Some(\n                    ParsedTime {\n                        input: \"01:02\",\n                        time: 01:02:00,\n                        extended: true,\n                    },\n                ),\n                offset: None,\n                annotations: ParsedAnnotations {\n                    input: \"\",\n                    time_zone: None,\n                },\n            },\n            input: \"\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun okTemporalDatetimeSeparator() {
        val p =
            { input ->
                DateTimeParser.new().parseTemporalDatetime(input).unwrap()
            }
        assertDebugSnapshot(p("2024-06-01t01:02:03".encodeToByteArray()), "\n        Parsed {\n            value: ParsedDateTime {\n                input: \"2024-06-01t01:02:03\",\n                date: ParsedDate {\n                    input: \"2024-06-01\",\n                    date: 2024-06-01,\n                },\n                time: Some(\n                    ParsedTime {\n                        input: \"01:02:03\",\n                        time: 01:02:03,\n                        extended: true,\n                    },\n                ),\n                offset: None,\n                annotations: ParsedAnnotations {\n                    input: \"\",\n                    time_zone: None,\n                },\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("2024-06-01 01:02:03".encodeToByteArray()), "\n        Parsed {\n            value: ParsedDateTime {\n                input: \"2024-06-01 01:02:03\",\n                date: ParsedDate {\n                    input: \"2024-06-01\",\n                    date: 2024-06-01,\n                },\n                time: Some(\n                    ParsedTime {\n                        input: \"01:02:03\",\n                        time: 01:02:03,\n                        extended: true,\n                    },\n                ),\n                offset: None,\n                annotations: ParsedAnnotations {\n                    input: \"\",\n                    time_zone: None,\n                },\n            },\n            input: \"\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun okTemporalTimeBasic() {
        val p = { input -> DateTimeParser.new().parseTemporalTime(input).unwrap() }
        assertDebugSnapshot(p("01:02:03".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"01:02:03\",\n                time: 01:02:03,\n                extended: true,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("130113".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"130113\",\n                time: 13:01:13,\n                extended: false,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("T01:02:03".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"01:02:03\",\n                time: 01:02:03,\n                extended: true,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("T010203".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"010203\",\n                time: 01:02:03,\n                extended: false,\n            },\n            input: \"\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun okTemporalTimeFromFullDatetime() {
        val p = { input -> DateTimeParser.new().parseTemporalTime(input).unwrap() }
        assertDebugSnapshot(p("2024-06-01T01:02:03".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"01:02:03\",\n                time: 01:02:03,\n                extended: true,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("2024-06-01T01:02:03.123".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"01:02:03.123\",\n                time: 01:02:03.123,\n                extended: true,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("2024-06-01T01".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"01\",\n                time: 01:00:00,\n                extended: false,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("2024-06-01T0102".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"0102\",\n                time: 01:02:00,\n                extended: false,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("2024-06-01T010203".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"010203\",\n                time: 01:02:03,\n                extended: false,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("2024-06-01T010203-05".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"010203\",\n                time: 01:02:03,\n                extended: false,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("2024-06-01T010203-05[America/New_York]".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"010203\",\n                time: 01:02:03,\n                extended: false,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("2024-06-01T010203[America/New_York]".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"010203\",\n                time: 01:02:03,\n                extended: false,\n            },\n            input: \"\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun errTemporalTimeAmbiguous() {
        val p =
            { input ->
                DateTimeParser.new().parseTemporalTime(input).unwrapErr()
            }
        assertSnapshot(p("010203".encodeToByteArray()), "parsed time from \"010203\" is ambiguous with a month-day date")
        assertSnapshot(p("130112".encodeToByteArray()), "parsed time from \"130112\" is ambiguous with a year-month date")
    }

    @kotlin.test.Test
    public fun errTemporalTimeMissingTime() {
        val p =
            { input ->
                DateTimeParser.new().parseTemporalTime(input).unwrapErr()
            }
        assertSnapshot(p("2024-06-01[America/New_York]".encodeToByteArray()), "successfully parsed date from \"2024-06-01[America/New_York]\", but no time component was found")
        // 2099 is not a valid time, but 2099-12-01 is a valid date, so this
        // carves a path where a full datetime parse is OK, but a basic
        // time-only parse is not.
        assertSnapshot(p("2099-12-01[America/New_York]".encodeToByteArray()), "successfully parsed date from \"2099-12-01[America/New_York]\", but no time component was found")
        // Like above, but this time we use an invalid date. As a result, we
        // get an error reported not on the invalid date, but on how it is an
        // invalid time. (Because we're asking for a time here.)
        assertSnapshot(p("2099-13-01[America/New_York]".encodeToByteArray()), "failed to parse minute in time \"2099-13-01[America/New_York]\": minute is not valid: parameter 'minute' with value 99 is not in the required range of 0..=59")
    }

    @kotlin.test.Test
    public fun errTemporalTimeZulu() {
        val p =
            { input ->
                DateTimeParser.new().parseTemporalTime(input).unwrapErr()
            }
        assertSnapshot(p("T00:00:00Z".encodeToByteArray()), "cannot parse civil time from string with a Zulu offset, parse as a `Timestamp` and convert to a civil time instead")
        assertSnapshot(p("00:00:00Z".encodeToByteArray()), "cannot parse plain time from string with a Zulu offset, parse as a `Timestamp` and convert to a plain time instead")
        assertSnapshot(p("000000Z".encodeToByteArray()), "cannot parse plain time from string with a Zulu offset, parse as a `Timestamp` and convert to a plain time instead")
        assertSnapshot(p("2099-12-01T00:00:00Z".encodeToByteArray()), "cannot parse plain time from full datetime string with a Zulu offset, parse as a `Timestamp` and convert to a plain time instead")
    }

    @kotlin.test.Test
    public fun okDateBasic() {
        val p = { input -> DateTimeParser.new().parseDateSpec(input).unwrap() }
        assertDebugSnapshot(p("2010-03-14".encodeToByteArray()), "\n        Parsed {\n            value: ParsedDate {\n                input: \"2010-03-14\",\n                date: 2010-03-14,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("20100314".encodeToByteArray()), "\n        Parsed {\n            value: ParsedDate {\n                input: \"20100314\",\n                date: 2010-03-14,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("2010-03-14T01:02:03".encodeToByteArray()), "\n        Parsed {\n            value: ParsedDate {\n                input: \"2010-03-14\",\n                date: 2010-03-14,\n            },\n            input: \"T01:02:03\",\n        }\n        ")
        assertDebugSnapshot(p("-009999-03-14".encodeToByteArray()), "\n        Parsed {\n            value: ParsedDate {\n                input: \"-009999-03-14\",\n                date: -009999-03-14,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("+009999-03-14".encodeToByteArray()), "\n        Parsed {\n            value: ParsedDate {\n                input: \"+009999-03-14\",\n                date: 9999-03-14,\n            },\n            input: \"\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun errDateEmpty() {
        assertSnapshot(DateTimeParser.new().parseDateSpec("".encodeToByteArray()).unwrapErr(), "failed to parse year in date \"\": expected four digit year (or leading sign for six digit year), but found end of input")
    }

    @kotlin.test.Test
    public fun errDateYear() {
        assertSnapshot(DateTimeParser.new().parseDateSpec("123".encodeToByteArray()).unwrapErr(), "failed to parse year in date \"123\": expected four digit year (or leading sign for six digit year), but found end of input")
        assertSnapshot(DateTimeParser.new().parseDateSpec("123a".encodeToByteArray()).unwrapErr(), "failed to parse year in date \"123a\": failed to parse \"123a\" as year (a four digit integer): invalid digit, expected 0-9 but got a")
        assertSnapshot(DateTimeParser.new().parseDateSpec("-9999".encodeToByteArray()).unwrapErr(), "failed to parse year in date \"-9999\": expected six digit year (because of a leading sign), but found end of input")
        assertSnapshot(DateTimeParser.new().parseDateSpec("+9999".encodeToByteArray()).unwrapErr(), "failed to parse year in date \"+9999\": expected six digit year (because of a leading sign), but found end of input")
        assertSnapshot(DateTimeParser.new().parseDateSpec("-99999".encodeToByteArray()).unwrapErr(), "failed to parse year in date \"-99999\": expected six digit year (because of a leading sign), but found end of input")
        assertSnapshot(DateTimeParser.new().parseDateSpec("+99999".encodeToByteArray()).unwrapErr(), "failed to parse year in date \"+99999\": expected six digit year (because of a leading sign), but found end of input")
        assertSnapshot(DateTimeParser.new().parseDateSpec("-99999a".encodeToByteArray()).unwrapErr(), "failed to parse year in date \"-99999a\": failed to parse \"99999a\" as year (a six digit integer): invalid digit, expected 0-9 but got a")
        assertSnapshot(DateTimeParser.new().parseDateSpec("+999999".encodeToByteArray()).unwrapErr(), "failed to parse year in date \"+999999\": year is not valid: parameter 'year' with value 999999 is not in the required range of -9999..=9999")
        assertSnapshot(DateTimeParser.new().parseDateSpec("-010000".encodeToByteArray()).unwrapErr(), "failed to parse year in date \"-010000\": year is not valid: parameter 'year' with value 10000 is not in the required range of -9999..=9999")
    }

    @kotlin.test.Test
    public fun errDateMonth() {
        assertSnapshot(DateTimeParser.new().parseDateSpec("2024-".encodeToByteArray()).unwrapErr(), "failed to parse month in date \"2024-\": expected two digit month, but found end of input")
        assertSnapshot(DateTimeParser.new().parseDateSpec("2024".encodeToByteArray()).unwrapErr(), "failed to parse month in date \"2024\": expected two digit month, but found end of input")
        assertSnapshot(DateTimeParser.new().parseDateSpec("2024-13-01".encodeToByteArray()).unwrapErr(), "failed to parse month in date \"2024-13-01\": month is not valid: parameter 'month' with value 13 is not in the required range of 1..=12")
        assertSnapshot(DateTimeParser.new().parseDateSpec("20241301".encodeToByteArray()).unwrapErr(), "failed to parse month in date \"20241301\": month is not valid: parameter 'month' with value 13 is not in the required range of 1..=12")
    }

    @kotlin.test.Test
    public fun errDateDay() {
        assertSnapshot(DateTimeParser.new().parseDateSpec("2024-12-".encodeToByteArray()).unwrapErr(), "failed to parse day in date \"2024-12-\": expected two digit day, but found end of input")
        assertSnapshot(DateTimeParser.new().parseDateSpec("202412".encodeToByteArray()).unwrapErr(), "failed to parse day in date \"202412\": expected two digit day, but found end of input")
        assertSnapshot(DateTimeParser.new().parseDateSpec("2024-12-40".encodeToByteArray()).unwrapErr(), "failed to parse day in date \"2024-12-40\": day is not valid: parameter 'day' with value 40 is not in the required range of 1..=31")
        assertSnapshot(DateTimeParser.new().parseDateSpec("2024-11-31".encodeToByteArray()).unwrapErr(), "date parsed from \"2024-11-31\" is not valid: parameter 'day' with value 31 is not in the required range of 1..=30")
        assertSnapshot(DateTimeParser.new().parseDateSpec("2024-02-30".encodeToByteArray()).unwrapErr(), "date parsed from \"2024-02-30\" is not valid: parameter 'day' with value 30 is not in the required range of 1..=29")
        assertSnapshot(DateTimeParser.new().parseDateSpec("2023-02-29".encodeToByteArray()).unwrapErr(), "date parsed from \"2023-02-29\" is not valid: parameter 'day' with value 29 is not in the required range of 1..=28")
    }

    @kotlin.test.Test
    public fun errDateSeparator() {
        assertSnapshot(DateTimeParser.new().parseDateSpec("2024-1231".encodeToByteArray()).unwrapErr(), "failed to parse separator after month: expected '-' separator, but found \"3\" instead")
        assertSnapshot(DateTimeParser.new().parseDateSpec("202412-31".encodeToByteArray()).unwrapErr(), "failed to parse separator after month: expected no separator after month since none was found after the year, but found a '-' separator")
    }

    @kotlin.test.Test
    public fun okTimeBasic() {
        val p = { input -> DateTimeParser.new().parseTimeSpec(input).unwrap() }
        assertDebugSnapshot(p("01:02:03".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"01:02:03\",\n                time: 01:02:03,\n                extended: true,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("010203".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"010203\",\n                time: 01:02:03,\n                extended: false,\n            },\n            input: \"\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun okTimeFractional() {
        val p = { input -> DateTimeParser.new().parseTimeSpec(input).unwrap() }
        assertDebugSnapshot(p("01:02:03.123456789".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"01:02:03.123456789\",\n                time: 01:02:03.123456789,\n                extended: true,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("010203.123456789".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"010203.123456789\",\n                time: 01:02:03.123456789,\n                extended: false,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("01:02:03.9".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"01:02:03.9\",\n                time: 01:02:03.9,\n                extended: true,\n            },\n            input: \"\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun okTimeNoFractional() {
        val p = { input -> DateTimeParser.new().parseTimeSpec(input).unwrap() }
        assertDebugSnapshot(p("01:02.123456789".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"01:02\",\n                time: 01:02:00,\n                extended: true,\n            },\n            input: \".123456789\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun okTimeLeap() {
        val p = { input -> DateTimeParser.new().parseTimeSpec(input).unwrap() }
        assertDebugSnapshot(p("01:02:60".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"01:02:60\",\n                time: 01:02:59,\n                extended: true,\n            },\n            input: \"\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun okTimeMixedFormat() {
        val p = { input -> DateTimeParser.new().parseTimeSpec(input).unwrap() }
        assertDebugSnapshot(p("01:0203".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"01:02\",\n                time: 01:02:00,\n                extended: true,\n            },\n            input: \"03\",\n        }\n        ")
        assertDebugSnapshot(p("0102:03".encodeToByteArray()), "\n        Parsed {\n            value: ParsedTime {\n                input: \"0102\",\n                time: 01:02:00,\n                extended: false,\n            },\n            input: \":03\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun errTimeEmpty() {
        assertSnapshot(DateTimeParser.new().parseTimeSpec("".encodeToByteArray()).unwrapErr(), "failed to parse hour in time \"\": expected two digit hour, but found end of input")
    }

    @kotlin.test.Test
    public fun errTimeHour() {
        assertSnapshot(DateTimeParser.new().parseTimeSpec("a".encodeToByteArray()).unwrapErr(), "failed to parse hour in time \"a\": expected two digit hour, but found end of input")
        assertSnapshot(DateTimeParser.new().parseTimeSpec("1a".encodeToByteArray()).unwrapErr(), "failed to parse hour in time \"1a\": failed to parse \"1a\" as hour (a two digit integer): invalid digit, expected 0-9 but got a")
        assertSnapshot(DateTimeParser.new().parseTimeSpec("24".encodeToByteArray()).unwrapErr(), "failed to parse hour in time \"24\": hour is not valid: parameter 'hour' with value 24 is not in the required range of 0..=23")
    }

    @kotlin.test.Test
    public fun errTimeMinute() {
        assertSnapshot(DateTimeParser.new().parseTimeSpec("01:".encodeToByteArray()).unwrapErr(), "failed to parse minute in time \"01:\": expected two digit minute, but found end of input")
        assertSnapshot(DateTimeParser.new().parseTimeSpec("01:a".encodeToByteArray()).unwrapErr(), "failed to parse minute in time \"01:a\": expected two digit minute, but found end of input")
        assertSnapshot(DateTimeParser.new().parseTimeSpec("01:1a".encodeToByteArray()).unwrapErr(), "failed to parse minute in time \"01:1a\": failed to parse \"1a\" as minute (a two digit integer): invalid digit, expected 0-9 but got a")
        assertSnapshot(DateTimeParser.new().parseTimeSpec("01:60".encodeToByteArray()).unwrapErr(), "failed to parse minute in time \"01:60\": minute is not valid: parameter 'minute' with value 60 is not in the required range of 0..=59")
    }

    @kotlin.test.Test
    public fun errTimeSecond() {
        assertSnapshot(DateTimeParser.new().parseTimeSpec("01:02:".encodeToByteArray()).unwrapErr(), "failed to parse second in time \"01:02:\": expected two digit second, but found end of input")
        assertSnapshot(DateTimeParser.new().parseTimeSpec("01:02:a".encodeToByteArray()).unwrapErr(), "failed to parse second in time \"01:02:a\": expected two digit second, but found end of input")
        assertSnapshot(DateTimeParser.new().parseTimeSpec("01:02:1a".encodeToByteArray()).unwrapErr(), "failed to parse second in time \"01:02:1a\": failed to parse \"1a\" as second (a two digit integer): invalid digit, expected 0-9 but got a")
        assertSnapshot(DateTimeParser.new().parseTimeSpec("01:02:61".encodeToByteArray()).unwrapErr(), "failed to parse second in time \"01:02:61\": second is not valid: parameter 'second' with value 61 is not in the required range of 0..=59")
    }

    @kotlin.test.Test
    public fun errTimeFractional() {
        assertSnapshot(DateTimeParser.new().parseTimeSpec("01:02:03.".encodeToByteArray()).unwrapErr(), "failed to parse fractional nanoseconds in time \"01:02:03.\": found decimal after seconds component, but did not find any decimal digits after decimal")
        assertSnapshot(DateTimeParser.new().parseTimeSpec("01:02:03.a".encodeToByteArray()).unwrapErr(), "failed to parse fractional nanoseconds in time \"01:02:03.a\": found decimal after seconds component, but did not find any decimal digits after decimal")
    }
}
