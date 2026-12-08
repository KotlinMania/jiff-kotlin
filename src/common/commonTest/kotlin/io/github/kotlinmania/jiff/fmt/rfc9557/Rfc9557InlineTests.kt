// port-lint: tests fmt/rfc9557.rs
package io.github.kotlinmania.jiff.fmt.rfc9557

import io.github.kotlinmania.jiff.tz.db
import io.github.kotlinmania.rustlang.core.result.Result

// This module provides parsing facilities for [RFC 9557] extensions to
// [RFC 3339].
//
// This only provides internal helper routines that can be used in other parsers.
// Namely, RFC 9557 is just a backward compatible expansion to RFC 3339.
//
// The parser in this module checks for full syntactic validity of the annotation
// syntax defined in RFC 9557. However, Jiff doesn't make use of any of these
// annotations except for time zone annotations. So for example,
// `2024 - 05 - 25T13: 33: 00 - 05[America / NewYork][foo = bar]` is valid, but the parser
// will only expose the `America / NewYork` annotation.
//
// Note though that even for things that are ignored, validity
// and criticality are still respected. So for example,
// `2024 - 05 - 25T13: 33: 00 - 05[America / NewYork][!foo = bar]` will fail to parse because
// of the `!` indicating that consumers must take action on the annotation,
// including by returning an error if it isn't supported.
//
// [RFC 3339]: https://www.rfc-editor.org/rfc/rfc3339
// [RFC 9557]: https://www.rfc-editor.org/rfc/rfc9557.html

public class Rfc9557InlineTests {
    @kotlin.test.Test
    public fun okTimeZone() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val p =
            { input ->
                Parser.new().parse(input).unwrap().value.toTimeZoneAnnotation().unwrap().map({ ann -> Pair(ann.toTimeZone().unwrap(), ann.isCritical()) })
            }
        assertDebugSnapshot(p("[America/New_York]".encodeToByteArray()), "\n        Some(\n            (\n                TimeZone(\n                    TZif(\n                        \"America/New_York\",\n                    ),\n                ),\n                false,\n            ),\n        )\n        ")
        assertDebugSnapshot(p("[!America/New_York]".encodeToByteArray()), "\n        Some(\n            (\n                TimeZone(\n                    TZif(\n                        \"America/New_York\",\n                    ),\n                ),\n                true,\n            ),\n        )\n        ")
        assertDebugSnapshot(p("[america/new_york]".encodeToByteArray()), "\n        Some(\n            (\n                TimeZone(\n                    TZif(\n                        \"America/New_York\",\n                    ),\n                ),\n                false,\n            ),\n        )\n        ")
        assertDebugSnapshot(p("[+25:59]".encodeToByteArray()), "\n        Some(\n            (\n                TimeZone(\n                    25:59:00,\n                ),\n                false,\n            ),\n        )\n        ")
        assertDebugSnapshot(p("[-25:59]".encodeToByteArray()), "\n        Some(\n            (\n                TimeZone(\n                    -25:59:00,\n                ),\n                false,\n            ),\n        )\n        ")
    }

    @kotlin.test.Test
    public fun okEmpty() {
        val p = { input -> Parser.new().parse(input).unwrap() }
        assertDebugSnapshot(p("".encodeToByteArray()), "\n        Parsed {\n            value: ParsedAnnotations {\n                input: \"\",\n                time_zone: None,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("blah".encodeToByteArray()), "\n        Parsed {\n            value: ParsedAnnotations {\n                input: \"\",\n                time_zone: None,\n            },\n            input: \"blah\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun okUnsupported() {
        val p = { input -> Parser.new().parse(input).unwrap() }
        assertDebugSnapshot(p("[u-ca=chinese]".encodeToByteArray()), "\n        Parsed {\n            value: ParsedAnnotations {\n                input: \"[u-ca=chinese]\",\n                time_zone: None,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("[u-ca=chinese-japanese]".encodeToByteArray()), "\n        Parsed {\n            value: ParsedAnnotations {\n                input: \"[u-ca=chinese-japanese]\",\n                time_zone: None,\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("[u-ca=chinese-japanese-russian]".encodeToByteArray()), "\n        Parsed {\n            value: ParsedAnnotations {\n                input: \"[u-ca=chinese-japanese-russian]\",\n                time_zone: None,\n            },\n            input: \"\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun okIana() {
        val p = { input -> Parser.new().parse(input).unwrap() }
        assertDebugSnapshot(p("[America/New_York]".encodeToByteArray()), "\n        Parsed {\n            value: ParsedAnnotations {\n                input: \"[America/New_York]\",\n                time_zone: Some(\n                    Named {\n                        critical: false,\n                        name: \"America/New_York\",\n                    },\n                ),\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("[!America/New_York]".encodeToByteArray()), "\n        Parsed {\n            value: ParsedAnnotations {\n                input: \"[!America/New_York]\",\n                time_zone: Some(\n                    Named {\n                        critical: true,\n                        name: \"America/New_York\",\n                    },\n                ),\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("[UTC]".encodeToByteArray()), "\n        Parsed {\n            value: ParsedAnnotations {\n                input: \"[UTC]\",\n                time_zone: Some(\n                    Named {\n                        critical: false,\n                        name: \"UTC\",\n                    },\n                ),\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("[.._foo_../.0+-]".encodeToByteArray()), "\n        Parsed {\n            value: ParsedAnnotations {\n                input: \"[.._foo_../.0+-]\",\n                time_zone: Some(\n                    Named {\n                        critical: false,\n                        name: \".._foo_../.0+-\",\n                    },\n                ),\n            },\n            input: \"\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun okOffset() {
        val p = { input -> Parser.new().parse(input).unwrap() }
        assertDebugSnapshot(p("[-00]".encodeToByteArray()), "\n        Parsed {\n            value: ParsedAnnotations {\n                input: \"[-00]\",\n                time_zone: Some(\n                    Offset {\n                        critical: false,\n                        offset: ParsedOffset {\n                            kind: Numeric(\n                                -00,\n                            ),\n                        },\n                    },\n                ),\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("[+00]".encodeToByteArray()), "\n        Parsed {\n            value: ParsedAnnotations {\n                input: \"[+00]\",\n                time_zone: Some(\n                    Offset {\n                        critical: false,\n                        offset: ParsedOffset {\n                            kind: Numeric(\n                                +00,\n                            ),\n                        },\n                    },\n                ),\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("[-05]".encodeToByteArray()), "\n        Parsed {\n            value: ParsedAnnotations {\n                input: \"[-05]\",\n                time_zone: Some(\n                    Offset {\n                        critical: false,\n                        offset: ParsedOffset {\n                            kind: Numeric(\n                                -05,\n                            ),\n                        },\n                    },\n                ),\n            },\n            input: \"\",\n        }\n        ")
        assertDebugSnapshot(p("[!+05:12]".encodeToByteArray()), "\n        Parsed {\n            value: ParsedAnnotations {\n                input: \"[!+05:12]\",\n                time_zone: Some(\n                    Offset {\n                        critical: true,\n                        offset: ParsedOffset {\n                            kind: Numeric(\n                                +05:12,\n                            ),\n                        },\n                    },\n                ),\n            },\n            input: \"\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun okIanaUnsupported() {
        val p = { input -> Parser.new().parse(input).unwrap() }
        assertDebugSnapshot(p("[America/New_York][u-ca=chinese-japanese-russian]".encodeToByteArray()), "\n        Parsed {\n            value: ParsedAnnotations {\n                input: \"[America/New_York][u-ca=chinese-japanese-russian]\",\n                time_zone: Some(\n                    Named {\n                        critical: false,\n                        name: \"America/New_York\",\n                    },\n                ),\n            },\n            input: \"\",\n        }\n        ")
    }

    @kotlin.test.Test
    public fun errIana() {
        assertSnapshot(Parser.new().parse("[0/Foo]".encodeToByteArray()).unwrapErr(), "expected ASCII alphabetic byte (or underscore or period) at the start of an RFC 9557 annotation or time zone component name, but found \"0\" instead")
        assertSnapshot(Parser.new().parse("[Foo/0Bar]".encodeToByteArray()).unwrapErr(), "expected ASCII alphabetic byte (or underscore or period) at the start of an RFC 9557 annotation or time zone component name, but found \"0\" instead")
    }

    @kotlin.test.Test
    public fun errOffset() {
        assertSnapshot(Parser.new().parse("[+".encodeToByteArray()).unwrapErr(), "failed to parse hours in UTC numeric offset \"+\": expected two digit hour after sign, but found end of input")
        assertSnapshot(Parser.new().parse("[+26]".encodeToByteArray()).unwrapErr(), "failed to parse hours in UTC numeric offset \"+26]\": offset hours are not valid: parameter 'hours' with value 26 is not in the required range of 0..=25")
        assertSnapshot(Parser.new().parse("[-26]".encodeToByteArray()).unwrapErr(), "failed to parse hours in UTC numeric offset \"-26]\": offset hours are not valid: parameter 'hours' with value 26 is not in the required range of 0..=25")
        assertSnapshot(Parser.new().parse("[+05:12:34]".encodeToByteArray()).unwrapErr(), "subminute precision for UTC numeric offset \"+05:12:34]\" is not enabled in this context (must provide only integral minutes)")
        assertSnapshot(Parser.new().parse("[+05:12:34.123456789]".encodeToByteArray()).unwrapErr(), "subminute precision for UTC numeric offset \"+05:12:34.123456789]\" is not enabled in this context (must provide only integral minutes)")
    }

    @kotlin.test.Test
    public fun errCriticalUnsupported() {
        assertSnapshot(Parser.new().parse("[!u-ca=chinese]".encodeToByteArray()).unwrapErr(), "found unsupported RFC 9557 annotation with key \"u-ca\" with the critical flag ('!') set")
    }

    @kotlin.test.Test
    public fun errKeyLeadingChar() {
        assertSnapshot(Parser.new().parse("[".encodeToByteArray()).unwrapErr(), "expected the start of an RFC 9557 annotation or IANA time zone component name, but found end of input instead")
        assertSnapshot(Parser.new().parse("[&".encodeToByteArray()).unwrapErr(), "expected ASCII alphabetic byte (or underscore or period) at the start of an RFC 9557 annotation or time zone component name, but found \"&\" instead")
        assertSnapshot(Parser.new().parse("[Foo][".encodeToByteArray()).unwrapErr(), "expected the start of an RFC 9557 annotation key, but found end of input instead")
        assertSnapshot(Parser.new().parse("[Foo][&".encodeToByteArray()).unwrapErr(), "expected lowercase alphabetic byte (or underscore) at the start of an RFC 9557 annotation key, but found \"&\" instead")
    }

    @kotlin.test.Test
    public fun errSeparator() {
        assertSnapshot(Parser.new().parse("[abc".encodeToByteArray()).unwrapErr(), "expected an ']' after parsing an RFC 9557 time zone annotation, but found end of input instead")
        assertSnapshot(Parser.new().parse("[_abc".encodeToByteArray()).unwrapErr(), "expected an ']' after parsing an RFC 9557 time zone annotation, but found end of input instead")
        assertSnapshot(Parser.new().parse("[abc^".encodeToByteArray()).unwrapErr(), "expected an ']' after parsing an RFC 9557 time zone annotation, but found \"^\" instead")
        assertSnapshot(Parser.new().parse("[Foo][abc".encodeToByteArray()).unwrapErr(), "expected an '=' after parsing an RFC 9557 annotation key, but found end of input instead")
        assertSnapshot(Parser.new().parse("[Foo][_abc".encodeToByteArray()).unwrapErr(), "expected an '=' after parsing an RFC 9557 annotation key, but found end of input instead")
        assertSnapshot(Parser.new().parse("[Foo][abc^".encodeToByteArray()).unwrapErr(), "expected an '=' after parsing an RFC 9557 annotation key, but found \"^\" instead")
    }

    @kotlin.test.Test
    public fun errValue() {
        assertSnapshot(Parser.new().parse("[abc=".encodeToByteArray()).unwrapErr(), "expected the start of an RFC 9557 annotation value, but found end of input instead")
        assertSnapshot(Parser.new().parse("[_abc=".encodeToByteArray()).unwrapErr(), "expected the start of an RFC 9557 annotation value, but found end of input instead")
        assertSnapshot(Parser.new().parse("[abc=^".encodeToByteArray()).unwrapErr(), "expected alphanumeric ASCII byte at the start of an RFC 9557 annotation value, but found \"^\" instead")
        assertSnapshot(Parser.new().parse("[abc=]".encodeToByteArray()).unwrapErr(), "expected alphanumeric ASCII byte at the start of an RFC 9557 annotation value, but found \"]\" instead")
    }

    @kotlin.test.Test
    public fun errClose() {
        assertSnapshot(Parser.new().parse("[abc=123".encodeToByteArray()).unwrapErr(), "expected an ']' after parsing an RFC 9557 annotation key and value, but found end of input instead")
        assertSnapshot(Parser.new().parse("[abc=123*".encodeToByteArray()).unwrapErr(), "expected an ']' after parsing an RFC 9557 annotation key and value, but found \"*\" instead")
    }

    @kotlin.test.Test
    public fun errTimeZoneDbLookup() {
        // The error message snapshotted below can vary based on tzdb
        // config, so only run this when we know we've got a real tzdb.
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val p =
            { input ->
                Parser.new().parse(input).unwrap().value.toTimeZoneAnnotation().unwrap().unwrap().toTimeZone().unwrapErr()
            }
        assertSnapshot(p("[Foo]".encodeToByteArray()), "failed to find time zone `Foo` in time zone database")
    }

    @kotlin.test.Test
    public fun errRepeatedTimeZone() {
        val p = { input -> Parser.new().parse(input).unwrapErr() }
        assertSnapshot(p("[america/new_york][america/new_york]".encodeToByteArray()), "expected an '=' after parsing an RFC 9557 annotation key, but found / instead (time zone annotations must come first)")
    }
}
