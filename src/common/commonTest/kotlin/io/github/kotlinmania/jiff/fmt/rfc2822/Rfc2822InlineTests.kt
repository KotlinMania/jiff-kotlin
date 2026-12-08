// port-lint: tests fmt/rfc2822.rs
package io.github.kotlinmania.jiff.fmt.rfc2822

import io.github.kotlinmania.jiff.civil.date
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.db
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.core.result.Result

// Support for printing and parsing instants using the [RFC 2822] datetime format.
//
// RFC 2822 is most commonly found when dealing with email messages.
//
// Since RFC 2822 only supports specifying a complete instant in time, the parser
// and printer in this module only use [Zoned] and [Timestamp]. If you need
// inexact time, you can get it from [Zoned] via [Zoned.datetime].
//
// [RFC 2822]: https://datatracker.ietf.org/doc/html/rfc2822
//
// # Incomplete support
//
// The RFC 2822 support in this crate is technically incomplete. Specifically,
// it does not support parsing comments within folding whitespace. It will parse
// comments after the datetime itself (including nested comments). See [Issue
// #39][issue39] for an example. If you find a real world use case for parsing
// comments within whitespace at any point in the datetime string, please file
// an issue. That is, the main reason it isn't currently supported is because
// it didn't seem worth the implementation complexity to account for it. But if
// there are real world use cases that need it, then that would be sufficient
// justification for adding it.
//
// RFC 2822 support should otherwise be complete, including support for parsing
// obselete offsets.
//
// [issue39]: https://github.com/BurntSushi/jiff/issues/39
//
// # Warning
//
// The RFC 2822 format only supports writing a precise instant in time
// expressed via a time zone offset. It does *not* support serializing
// the time zone itself. This means that if you format a zoned datetime
// in a time zone like `America / NewYork` and then deserialize it, the
// zoned datetime you get back will be a "fixed offset" zoned datetime.
// This in turn means it will not perform daylight saving time safe
// arithmetic.
//
// Basically, you should use the RFC 2822 format if it's required (for
// example, when dealing with email). But you should not choose it as a
// general interchange format for new applications.

public class Rfc2822InlineTests {
    @kotlin.test.Test
    public fun okParseBasic() {
        val p = { input -> DateTimeParser.new().parseZoned(input).unwrap() }
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 -0500"), "2024-01-10T05:34:45-05:00[-05:00]")
        assertDebugSnapshot(p("Tue, 9 Jan 2024 05:34:45 -0500"), "2024-01-09T05:34:45-05:00[-05:00]")
        assertDebugSnapshot(p("Tue, 09 Jan 2024 05:34:45 -0500"), "2024-01-09T05:34:45-05:00[-05:00]")
        assertDebugSnapshot(p("10 Jan 2024 05:34:45 -0500"), "2024-01-10T05:34:45-05:00[-05:00]")
        assertDebugSnapshot(p("10 Jan 2024 05:34 -0500"), "2024-01-10T05:34:00-05:00[-05:00]")
        assertDebugSnapshot(p("10 Jan 2024 05:34:45 +0500"), "2024-01-10T05:34:45+05:00[+05:00]")
        assertDebugSnapshot(p("Thu, 29 Feb 2024 05:34 -0500"), "2024-02-29T05:34:00-05:00[-05:00]")
        // leap second constraining
        assertDebugSnapshot(p("10 Jan 2024 05:34:60 -0500"), "2024-01-10T05:34:59-05:00[-05:00]")
    }

    @kotlin.test.Test
    public fun okParseObsoleteZone() {
        val p = { input -> DateTimeParser.new().parseZoned(input).unwrap() }
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 EST"), "2024-01-10T05:34:45-05:00[-05:00]")
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 EDT"), "2024-01-10T05:34:45-04:00[-04:00]")
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 CST"), "2024-01-10T05:34:45-06:00[-06:00]")
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 CDT"), "2024-01-10T05:34:45-05:00[-05:00]")
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 mst"), "2024-01-10T05:34:45-07:00[-07:00]")
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 mdt"), "2024-01-10T05:34:45-06:00[-06:00]")
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 pst"), "2024-01-10T05:34:45-08:00[-08:00]")
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 pdt"), "2024-01-10T05:34:45-07:00[-07:00]")
        // Various things that mean UTC.
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 UT"), "2024-01-10T05:34:45+00:00[UTC]")
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 Z"), "2024-01-10T05:34:45+00:00[UTC]")
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 gmt"), "2024-01-10T05:34:45+00:00[UTC]")
        // Even things that are unrecognized just get treated as having
        // an offset of 0.
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 XXX"), "2024-01-10T05:34:45+00:00[UTC]")
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 ABCDE"), "2024-01-10T05:34:45+00:00[UTC]")
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 FUCK"), "2024-01-10T05:34:45+00:00[UTC]")
    }

    // whyyyyyyyyyyyyy
    @kotlin.test.Test
    public fun okParseComment() {
        val p = { input -> DateTimeParser.new().parseZoned(input).unwrap() }
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 -0500 (wat)"), "2024-01-10T05:34:45-05:00[-05:00]")
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 -0500 (w(a)t)"), "2024-01-10T05:34:45-05:00[-05:00]")
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 -0500 (w\\(a\\)t)"), "2024-01-10T05:34:45-05:00[-05:00]")
    }

    @kotlin.test.Test
    public fun okParseWhitespace() {
        val p = { input -> DateTimeParser.new().parseZoned(input).unwrap() }
        assertDebugSnapshot(p("Wed, 10 \t   Jan \n\r\n\n 2024       05:34:45    -0500"), "2024-01-10T05:34:45-05:00[-05:00]")
        assertDebugSnapshot(p("Wed, 10 Jan 2024 05:34:45 -0500 "), "2024-01-10T05:34:45-05:00[-05:00]")
    }

    @kotlin.test.Test
    public fun errParseInvalid() {
        val p =
            { input ->
                DateTimeParser.new().parseZoned(input).unwrapErr().toString()
            }
        assertSnapshot(p("Thu, 10 Jan 2024 05:34:45 -0500"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: found parsed weekday of Thu, but parsed datetime of 2024-01-10T05:34:45 has weekday Wed")
        assertSnapshot(p("Wed, 29 Feb 2023 05:34:45 -0500"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: invalid date: parameter 'day' with value 29 is not in the required range of 1..=28")
        assertSnapshot(p("Mon, 31 Jun 2024 05:34:45 -0500"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: invalid date: parameter 'day' with value 31 is not in the required range of 1..=30")
        assertSnapshot(p("Tue, 32 Jun 2024 05:34:45 -0500"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: day is not valid: parameter 'day' with value 32 is not in the required range of 1..=31")
        assertSnapshot(p("Sun, 30 Jun 2024 24:00:00 -0500"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: hour is not valid: parameter 'hour' with value 24 is not in the required range of 0..=23")
    }

    @kotlin.test.Test
    public fun errParseIncomplete() {
        val p =
            { input ->
                DateTimeParser.new().parseZoned(input).unwrapErr().toString()
            }
        assertSnapshot(p(""), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected RFC 2822 datetime, but got empty string")
        assertSnapshot(p(" "), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected RFC 2822 datetime, but got empty string after trimming whitespace")
        assertSnapshot(p("Wat"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected day at beginning of RFC 2822 datetime since first non-whitespace byte, \"W\", is not a digit, but given string is too short (length is 3)")
        assertSnapshot(p("Wed"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected day at beginning of RFC 2822 datetime since first non-whitespace byte, \"W\", is not a digit, but given string is too short (length is 3)")
        assertSnapshot(p("Wat, "), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected day at beginning of RFC 2822 datetime since first non-whitespace byte, \"W\", is not a digit, but did not recognize \"Wat\" as a valid weekday abbreviation")
        assertSnapshot(p("Wed, "), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected day, but found end of input")
        assertSnapshot(p("Wed, 1"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected whitespace after parsing day 1: expected at least one whitespace character (space or tab), but found none")
        assertSnapshot(p("Wed, 10"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected whitespace after parsing day 10: expected at least one whitespace character (space or tab), but found none")
        assertSnapshot(p("Wed, 10 J"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected abbreviated month name, but remaining input is too short (remaining bytes is 1)")
        assertSnapshot(p("Wed, 10 Wat"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected abbreviated month name, but did not recognize \"Wat\" as a valid month")
        assertSnapshot(p("Wed, 10 Jan"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected whitespace after parsing month name: expected at least one whitespace character (space or tab), but found none")
        assertSnapshot(p("Wed, 10 Jan 2"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected at least two ASCII digits for parsing a year, but only found 1")
        assertSnapshot(p("Wed, 10 Jan 2024"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected whitespace after parsing year: expected at least one whitespace character (space or tab), but found none")
        assertSnapshot(p("Wed, 10 Jan 2024 05"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected time separator of ':', but found end of input")
        assertSnapshot(p("Wed, 10 Jan 2024 053"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected time separator of ':', but found 3")
        assertSnapshot(p("Wed, 10 Jan 2024 05:34"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected whitespace after parsing time: expected at least one whitespace character (space or tab), but found none")
        assertSnapshot(p("Wed, 10 Jan 2024 05:34:"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected two digit second, but found end of input")
        assertSnapshot(p("Wed, 10 Jan 2024 05:34:45"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected whitespace after parsing time: expected at least one whitespace character (space or tab), but found none")
        assertSnapshot(p("Wed, 10 Jan 2024 05:34:45 J"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: expected obsolete RFC 2822 time zone abbreviation, but found \"J\"")
    }

    @kotlin.test.Test
    public fun errParseComment() {
        val p =
            { input ->
                DateTimeParser.new().parseZoned(input).unwrapErr().toString()
            }
        assertSnapshot(p("Wed, 10 Jan 2024 05:34:45 -0500 (wa)t)"), "parsed value '2024-01-10T05:34:45-05:00[-05:00]', but unparsed input \"t)\" remains (expected no unparsed input)")
        assertSnapshot(p("Wed, 10 Jan 2024 05:34:45 -0500 (wa(t)"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: found opening parenthesis in comment with no matching closing parenthesis")
        assertSnapshot(p("Wed, 10 Jan 2024 05:34:45 -0500 (w"), "failed to parse RFC 2822 datetime into Jiff zoned datetime: found opening parenthesis in comment with no matching closing parenthesis")
        assertSnapshot(p("Wed, 10 Jan 2024 05:34:45 -0500 ("), "failed to parse RFC 2822 datetime into Jiff zoned datetime: found opening parenthesis in comment with no matching closing parenthesis")
        assertSnapshot(p("Wed, 10 Jan 2024 05:34:45 -0500 (  "), "failed to parse RFC 2822 datetime into Jiff zoned datetime: found opening parenthesis in comment with no matching closing parenthesis")
    }

    @kotlin.test.Test
    public fun okPrintZoned() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val p =
            { zdt: Zoned ->
                var buf = ""
                DateTimePrinter.new().printZoned(zdt, buf).unwrap()
                buf
            }
        val zdt = date(2024, 1, 10).at(5, 34, 45, 0).inTz("America/New_York").unwrap()
        assertSnapshot(p(zdt), "Wed, 10 Jan 2024 05:34:45 -0500")
        val zdt1 = date(2024, 2, 5).at(5, 34, 45, 0).inTz("America/New_York").unwrap()
        assertSnapshot(p(zdt1), "Mon, 5 Feb 2024 05:34:45 -0500")
        val zdt2 = date(2024, 7, 31).at(5, 34, 45, 0).inTz("America/New_York").unwrap()
        assertSnapshot(p(zdt2), "Wed, 31 Jul 2024 05:34:45 -0400")
        val zdt3 = date(2024, 3, 5).at(5, 34, 45, 0).inTz("UTC").unwrap()
        // Notice that this prints a +0000 offset.
        // But when printing a Timestamp, a -0000 offset is used.
        // This is because in the case of Timestamp, the "true"
        // offset is not known.
        assertSnapshot(p(zdt3), "Tue, 5 Mar 2024 05:34:45 +0000")
    }

    @kotlin.test.Test
    public fun okPrintTimestamp() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val p =
            { ts: Timestamp ->
                var buf = ""
                DateTimePrinter.new().printTimestamp(ts, buf).unwrap()
                buf
            }
        val ts = date(2024, 1, 10).at(5, 34, 45, 0).inTz("America/New_York").unwrap().timestamp()
        assertSnapshot(p(ts), "Wed, 10 Jan 2024 10:34:45 -0000")
        val ts1 = date(2024, 2, 5).at(5, 34, 45, 0).inTz("America/New_York").unwrap().timestamp()
        assertSnapshot(p(ts1), "Mon, 5 Feb 2024 10:34:45 -0000")
        val ts2 = date(2024, 7, 31).at(5, 34, 45, 0).inTz("America/New_York").unwrap().timestamp()
        assertSnapshot(p(ts2), "Wed, 31 Jul 2024 09:34:45 -0000")
        val ts3 = date(2024, 3, 5).at(5, 34, 45, 0).inTz("UTC").unwrap().timestamp()
        // Notice that this prints a +0000 offset.
        // But when printing a Timestamp, a -0000 offset is used.
        // This is because in the case of Timestamp, the "true"
        // offset is not known.
        assertSnapshot(p(ts3), "Tue, 5 Mar 2024 05:34:45 -0000")
    }

    @kotlin.test.Test
    public fun okPrintRfc9110Timestamp() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val p =
            { ts: Timestamp ->
                var buf = ""
                DateTimePrinter.new().printTimestampRfc9110(ts, buf).unwrap()
                buf
            }
        val ts = date(2024, 1, 10).at(5, 34, 45, 0).inTz("America/New_York").unwrap().timestamp()
        assertSnapshot(p(ts), "Wed, 10 Jan 2024 10:34:45 GMT")
        val ts1 = date(2024, 2, 5).at(5, 34, 45, 0).inTz("America/New_York").unwrap().timestamp()
        assertSnapshot(p(ts1), "Mon, 05 Feb 2024 10:34:45 GMT")
        val ts2 = date(2024, 7, 31).at(5, 34, 45, 0).inTz("America/New_York").unwrap().timestamp()
        assertSnapshot(p(ts2), "Wed, 31 Jul 2024 09:34:45 GMT")
        val ts3 = date(2024, 3, 5).at(5, 34, 45, 0).inTz("UTC").unwrap().timestamp()
        // Notice that this prints a +0000 offset.
        // But when printing a Timestamp, a -0000 offset is used.
        // This is because in the case of Timestamp, the "true"
        // offset is not known.
        assertSnapshot(p(ts3), "Tue, 05 Mar 2024 05:34:45 GMT")
    }

    @kotlin.test.Test
    public fun errPrintZoned() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val p =
            { zdt: Zoned ->
                var buf = ""
                DateTimePrinter.new().printZoned(zdt, buf).unwrapErr().toString()
            }
        val zdt = date((-1).toShort(), 1, 10).at(5, 34, 45, 0).inTz("America/New_York").unwrap()
        assertSnapshot(p(zdt), "datetime -000001-01-10T05:34:45 has negative year, which cannot be formatted with RFC 2822")
    }

    @kotlin.test.Test
    public fun errPrintTimestamp() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val p =
            { ts: Timestamp ->
                var buf = ""
                DateTimePrinter.new().printTimestamp(ts, buf).unwrapErr().toString()
            }
        val ts = date((-1).toShort(), 1, 10).at(5, 34, 45, 0).inTz("America/New_York").unwrap().timestamp()
        assertSnapshot(p(ts), "datetime -000001-01-10T10:30:47 has negative year, which cannot be formatted with RFC 2822")
    }
}
