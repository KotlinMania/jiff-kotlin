// port-lint: tests fmt/strtime/parse.rs
package io.github.kotlinmania.jiff.fmt.strtime.parse

import io.github.kotlinmania.jiff.fmt.strtime.BrokenDownTime
import io.github.kotlinmania.jiff.tz.db

public class ParseInlineTests {
    @kotlin.test.Test
    public fun okParseZoned() {
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val p =
            { fmt: String, input: String ->
                BrokenDownTime.parseMono(fmt.encodeToByteArray().map { it.toUByte() }, input.encodeToByteArray().map { it.toUByte() }).unwrap().toZoned().unwrap()
            }
        assertDebugSnapshot(p("%h %d, %Y %H:%M:%S %z", "Apr 1, 2022 20:46:15 -0400"), "2022-04-01T20:46:15-04:00[-04:00]")
        assertDebugSnapshot(p("%h %d, %Y %H:%M:%S %Q", "Apr 1, 2022 20:46:15 -0400"), "2022-04-01T20:46:15-04:00[-04:00]")
        assertDebugSnapshot(p("%h %d, %Y %H:%M:%S [%Q]", "Apr 1, 2022 20:46:15 [America/New_York]"), "2022-04-01T20:46:15-04:00[America/New_York]")
        assertDebugSnapshot(p("%h %d, %Y %H:%M:%S %Q", "Apr 1, 2022 20:46:15 America/New_York"), "2022-04-01T20:46:15-04:00[America/New_York]")
        assertDebugSnapshot(p("%h %d, %Y %H:%M:%S %:z %:Q", "Apr 1, 2022 20:46:15 -08:00 -04:00"), "2022-04-01T20:46:15-04:00[-04:00]")
    }

    @kotlin.test.Test
    public fun okParseTimestamp() {
        val p =
            { fmt: String, input: String ->
                BrokenDownTime.parseMono(fmt.encodeToByteArray().map { it.toUByte() }, input.encodeToByteArray().map { it.toUByte() }).unwrap().toTimestamp().unwrap()
            }
        assertDebugSnapshot(p("%h %d, %Y %H:%M:%S %z", "Apr 1, 2022 20:46:15 -0400"), "2022-04-02T00:46:15Z")
        assertDebugSnapshot(p("%h %d, %Y %H:%M:%S %z", "Apr 1, 2022 20:46:15 +0400"), "2022-04-01T16:46:15Z")
        assertDebugSnapshot(p("%h %d, %Y %H:%M:%S %z", "Apr 1, 2022 20:46:15 -040059"), "2022-04-02T00:47:14Z")
        assertDebugSnapshot(p("%h %d, %Y %H:%M:%S %:z", "Apr 1, 2022 20:46:15 -04:00"), "2022-04-02T00:46:15Z")
        assertDebugSnapshot(p("%h %d, %Y %H:%M:%S %:z", "Apr 1, 2022 20:46:15 +04:00"), "2022-04-01T16:46:15Z")
        assertDebugSnapshot(p("%h %d, %Y %H:%M:%S %:z", "Apr 1, 2022 20:46:15 -04:00:59"), "2022-04-02T00:47:14Z")
        assertDebugSnapshot(p("%s", "0"), "1970-01-01T00:00:00Z")
        assertDebugSnapshot(p("%s", "-0"), "1970-01-01T00:00:00Z")
        assertDebugSnapshot(p("%s", "-1"), "1969-12-31T23:59:59Z")
        assertDebugSnapshot(p("%s", "1"), "1970-01-01T00:00:01Z")
        assertDebugSnapshot(p("%s", "+1"), "1970-01-01T00:00:01Z")
        assertDebugSnapshot(p("%s", "1737396540"), "2025-01-20T18:09:00Z")
        assertDebugSnapshot(p("%s", "-377705023201"), "-009999-01-02T01:59:59Z")
        assertDebugSnapshot(p("%s", "253402207200"), "9999-12-30T22:00:00Z")
    }

    @kotlin.test.Test
    public fun okParseDatetime() {
        val p =
            { fmt: String, input: String ->
                BrokenDownTime.parseMono(fmt.encodeToByteArray().map { it.toUByte() }, input.encodeToByteArray().map { it.toUByte() }).unwrap().toDatetime().unwrap()
            }
        assertDebugSnapshot(p("%h %d, %Y %H:%M:%S", "Apr 1, 2022 20:46:15"), "2022-04-01T20:46:15")
        assertDebugSnapshot(p("%h %05d, %Y %H:%M:%S", "Apr 1, 2022 20:46:15"), "2022-04-01T20:46:15")
    }

    @kotlin.test.Test
    public fun okParseDate() {
        val p =
            { fmt: String, input: String ->
                BrokenDownTime.parseMono(fmt.encodeToByteArray().map { it.toUByte() }, input.encodeToByteArray().map { it.toUByte() }).unwrap().toDate().unwrap()
            }
        assertDebugSnapshot(p("%m/%d/%y", "1/1/99"), "1999-01-01")
        assertDebugSnapshot(p("%m/%d/%04y", "1/1/0099"), "1999-01-01")
        assertDebugSnapshot(p("%D", "1/1/99"), "1999-01-01")
        assertDebugSnapshot(p("%m/%d/%Y", "1/1/0099"), "0099-01-01")
        assertDebugSnapshot(p("%m/%d/%Y", "1/1/1999"), "1999-01-01")
        assertDebugSnapshot(p("%m/%d/%Y", "12/31/9999"), "9999-12-31")
        assertDebugSnapshot(p("%m/%d/%Y", "01/01/-9999"), "-009999-01-01")
        assertSnapshot(p("%a %m/%d/%Y", "sun 7/14/2024"), "2024-07-14")
        assertSnapshot(p("%A %m/%d/%Y", "sUnDaY 7/14/2024"), "2024-07-14")
        assertSnapshot(p("%b %d %Y", "Jul 14 2024"), "2024-07-14")
        assertSnapshot(p("%B %d, %Y", "July 14, 2024"), "2024-07-14")
        assertSnapshot(p("%A, %B %d, %Y", "Wednesday, dEcEmBeR 25, 2024"), "2024-12-25")
        assertDebugSnapshot(p("%Y%m%d", "20240730"), "2024-07-30")
        assertDebugSnapshot(p("%Y%m%d", "09990730"), "0999-07-30")
        assertDebugSnapshot(p("%Y%m%d", "9990111"), "9990-11-01")
        assertDebugSnapshot(p("%3Y%m%d", "09990111"), "0999-01-11")
        assertDebugSnapshot(p("%5Y%m%d", "09990111"), "9990-11-01")
        assertDebugSnapshot(p("%5Y%m%d", "009990111"), "0999-01-11")
        assertDebugSnapshot(p("%C-%m-%d", "20-07-01"), "2000-07-01")
        assertDebugSnapshot(p("%C-%m-%d", "-20-07-01"), "-002000-07-01")
        assertDebugSnapshot(p("%C-%m-%d", "9-07-01"), "0900-07-01")
        assertDebugSnapshot(p("%C-%m-%d", "-9-07-01"), "-000900-07-01")
        assertDebugSnapshot(p("%C-%m-%d", "09-07-01"), "0900-07-01")
        assertDebugSnapshot(p("%C-%m-%d", "-09-07-01"), "-000900-07-01")
        assertDebugSnapshot(p("%C-%m-%d", "0-07-01"), "0000-07-01")
        assertDebugSnapshot(p("%C-%m-%d", "-0-07-01"), "0000-07-01")
        assertSnapshot(p("%u %m/%d/%Y", "7 7/14/2024"), "2024-07-14")
        assertSnapshot(p("%w %m/%d/%Y", "0 7/14/2024"), "2024-07-14")
        assertSnapshot(p("%Y-%U-%u", "2025-00-6"), "2025-01-04")
        assertSnapshot(p("%Y-%U-%u", "2025-01-7"), "2025-01-05")
        assertSnapshot(p("%Y-%U-%u", "2025-01-1"), "2025-01-06")
        assertSnapshot(p("%Y-%W-%u", "2025-00-6"), "2025-01-04")
        assertSnapshot(p("%Y-%W-%u", "2025-00-7"), "2025-01-05")
        assertSnapshot(p("%Y-%W-%u", "2025-01-1"), "2025-01-06")
        assertSnapshot(p("%Y-%W-%u", "2025-01-2"), "2025-01-07")
    }

    @kotlin.test.Test
    public fun okParseTime() {
        val p =
            { fmt: String, input: String ->
                BrokenDownTime.parseMono(fmt.encodeToByteArray().map { it.toUByte() }, input.encodeToByteArray().map { it.toUByte() }).unwrap().toTime().unwrap()
            }
        assertDebugSnapshot(p("%H:%M", "15:48"), "15:48:00")
        assertDebugSnapshot(p("%H:%M:%S", "15:48:59"), "15:48:59")
        assertDebugSnapshot(p("%H:%M:%S", "15:48:60"), "15:48:59")
        assertDebugSnapshot(p("%T", "15:48:59"), "15:48:59")
        assertDebugSnapshot(p("%R", "15:48"), "15:48:00")
        assertDebugSnapshot(p("%H %p", "5 am"), "05:00:00")
        assertDebugSnapshot(p("%H%p", "5am"), "05:00:00")
        assertDebugSnapshot(p("%H%p", "11pm"), "23:00:00")
        assertDebugSnapshot(p("%I%p", "11pm"), "23:00:00")
        assertDebugSnapshot(p("%I%p", "12am"), "00:00:00")
        assertDebugSnapshot(p("%H%p", "23pm"), "23:00:00")
        assertDebugSnapshot(p("%H%p", "23am"), "11:00:00")
        assertDebugSnapshot(p("%H:%M:%S%.f", "15:48:01.1"), "15:48:01.1")
        assertDebugSnapshot(p("%H:%M:%S%.255f", "15:48:01.1"), "15:48:01.1")
        assertDebugSnapshot(p("%H:%M:%S%255.255f", "15:48:01.1"), "15:48:01.1")
        assertDebugSnapshot(p("%H:%M:%S%.f", "15:48:01"), "15:48:01")
        assertDebugSnapshot(p("%H:%M:%S%.fa", "15:48:01a"), "15:48:01")
        assertDebugSnapshot(p("%H:%M:%S%.f", "15:48:01.123456789"), "15:48:01.123456789")
        assertDebugSnapshot(p("%H:%M:%S%.f", "15:48:01.000000001"), "15:48:01.000000001")
        assertDebugSnapshot(p("%H:%M:%S.%f", "15:48:01.1"), "15:48:01.1")
        assertDebugSnapshot(p("%H:%M:%S.%3f", "15:48:01.123"), "15:48:01.123")
        assertDebugSnapshot(p("%H:%M:%S.%3f", "15:48:01.123456"), "15:48:01.123456")
        assertDebugSnapshot(p("%H", "09"), "09:00:00")
        assertDebugSnapshot(p("%H", " 9"), "09:00:00")
        assertDebugSnapshot(p("%H", "15"), "15:00:00")
        assertDebugSnapshot(p("%k", "09"), "09:00:00")
        assertDebugSnapshot(p("%k", " 9"), "09:00:00")
        assertDebugSnapshot(p("%k", "15"), "15:00:00")
        assertDebugSnapshot(p("%I", "09"), "09:00:00")
        assertDebugSnapshot(p("%I", " 9"), "09:00:00")
        assertDebugSnapshot(p("%l", "09"), "09:00:00")
        assertDebugSnapshot(p("%l", " 9"), "09:00:00")
    }

    @kotlin.test.Test
    public fun okParseWhitespace() {
        val p =
            { fmt: String, input: String ->
                BrokenDownTime.parseMono(fmt.encodeToByteArray().map { it.toUByte() }, input.encodeToByteArray().map { it.toUByte() }).unwrap().toTime().unwrap()
            }
        assertDebugSnapshot(p("%H%M", "1548"), "15:48:00")
        assertDebugSnapshot(p("%H%M", "15\n48"), "15:48:00")
        assertDebugSnapshot(p("%H%M", "15\t48"), "15:48:00")
        assertDebugSnapshot(p("%H%n%M", "1548"), "15:48:00")
        assertDebugSnapshot(p("%H%n%M", "15\n48"), "15:48:00")
        assertDebugSnapshot(p("%H%n%M", "15\t48"), "15:48:00")
        assertDebugSnapshot(p("%H%t%M", "1548"), "15:48:00")
        assertDebugSnapshot(p("%H%t%M", "15\n48"), "15:48:00")
        assertDebugSnapshot(p("%H%t%M", "15\t48"), "15:48:00")
    }

    @kotlin.test.Test
    public fun errParse() {
        val p =
            { fmt: String, input: String ->
                BrokenDownTime.parseMono(fmt.encodeToByteArray().map { it.toUByte() }, input.encodeToByteArray().map { it.toUByte() }).unwrapErr().toString()
            }
        assertSnapshot(p("%M", ""), "strptime parsing failed: expected non-empty input for directive %M, but found end of input")
        assertSnapshot(p("%M", "a"), "strptime parsing failed: %M failed: failed to parse minute: invalid number, no digits found")
        assertSnapshot(p("%M%S", "15"), "strptime parsing failed: expected non-empty input for directive %S, but found end of input")
        assertSnapshot(p("%M%a", "Sun"), "strptime parsing failed: %M failed: failed to parse minute: invalid number, no digits found")
        assertSnapshot(p("%y", "999"), "strptime expects to consume the entire input, but \"9\" remains unparsed")
        assertSnapshot(p("%Y", "-10000"), "strptime expects to consume the entire input, but \"0\" remains unparsed")
        assertSnapshot(p("%Y", "10000"), "strptime expects to consume the entire input, but \"0\" remains unparsed")
        assertSnapshot(p("%A %m/%d/%y", "Mon 7/14/24"), "strptime parsing failed: %A failed: unrecognized weekday abbreviation: failed to find expected choice at beginning of \"Mon 7/14/24\", available choices are: Sunday, Monday, Tueday, Wednesday, Thursday, Friday, Saturday")
        assertSnapshot(p("%b", "Bad"), "strptime parsing failed: %b failed: expected to find month name abbreviation, but found \"Bad\" instead")
        assertSnapshot(p("%h", "July"), "strptime expects to consume the entire input, but \"y\" remains unparsed")
        assertSnapshot(p("%B", "Jul"), "strptime parsing failed: %B failed: unrecognized month name: failed to find expected choice at beginning of \"Jul\", available choices are: January, February, March, April, May, June, July, August, September, October, November, December")
        assertSnapshot(p("%H", "24"), "strptime parsing failed: %H failed: hour number is invalid: parameter 'hour' with value 24 is not in the required range of 0..=23")
        assertSnapshot(p("%M", "60"), "strptime parsing failed: %M failed: minute number is invalid: parameter 'minute' with value 60 is not in the required range of 0..=59")
        assertSnapshot(p("%S", "61"), "strptime parsing failed: %S failed: second number is invalid: parameter 'second' with value 61 is not in the required range of 0..=59")
        assertSnapshot(p("%I", "0"), "strptime parsing failed: %I failed: hour number is invalid: parameter 'hour' with value 0 is not in the required range of 1..=12")
        assertSnapshot(p("%I", "13"), "strptime parsing failed: %I failed: hour number is invalid: parameter 'hour' with value 13 is not in the required range of 1..=12")
        assertSnapshot(p("%p", "aa"), "strptime parsing failed: %p failed: expected to find AM or PM, but found \"aa\" instead")
        assertSnapshot(p("%_", " "), "strptime parsing failed: expected to find specifier directive after flag \"_\", but found end of format string")
        assertSnapshot(p("%-", " "), "strptime parsing failed: expected to find specifier directive after flag \"-\", but found end of format string")
        assertSnapshot(p("%0", " "), "strptime parsing failed: expected to find specifier directive after flag \"0\", but found end of format string")
        assertSnapshot(p("%^", " "), "strptime parsing failed: expected to find specifier directive after flag \"^\", but found end of format string")
        assertSnapshot(p("%#", " "), "strptime parsing failed: expected to find specifier directive after flag \"#\", but found end of format string")
        assertSnapshot(p("%_1", " "), "strptime parsing failed: expected to find specifier directive after width 1, but found end of format string")
        assertSnapshot(p("%_23", " "), "strptime parsing failed: expected to find specifier directive after width 23, but found end of format string")
        assertSnapshot(p("%H:%M:%S%.f", "15:59:01."), "strptime parsing failed: %.f failed: expected at least one fractional decimal digit, but did not find any")
        assertSnapshot(p("%H:%M:%S%.f", "15:59:01.a"), "strptime parsing failed: %.f failed: expected at least one fractional decimal digit, but did not find any")
        assertSnapshot(p("%H:%M:%S%.f", "15:59:01.1234567891"), "strptime expects to consume the entire input, but \"1\" remains unparsed")
        assertSnapshot(p("%H:%M:%S.%f", "15:59:01."), "strptime parsing failed: expected non-empty input for directive %f, but found end of input")
        assertSnapshot(p("%H:%M:%S.%f", "15:59:01"), "strptime parsing failed: expected to match literal byte \".\" from format string, but found end of input")
        assertSnapshot(p("%H:%M:%S.%f", "15:59:01.a"), "strptime parsing failed: %f failed: expected at least one fractional decimal digit, but did not find any")
        assertSnapshot(p("%Q", "+America/New_York"), "strptime parsing failed: %Q failed: failed to parse hours from time zone offset Amer: invalid digit, expected 0-9 but got A")
        assertSnapshot(p("%Q", "-America/New_York"), "strptime parsing failed: %Q failed: failed to parse hours from time zone offset Amer: invalid digit, expected 0-9 but got A")
        assertSnapshot(p("%:Q", "+0400"), "strptime parsing failed: %:Q failed: expected at least HH:MM digits for time zone offset after sign, but found only 4 bytes remaining")
        assertSnapshot(p("%Q", "+04:00"), "strptime parsing failed: %Q failed: failed to parse minutes from time zone offset 04:0: invalid digit, expected 0-9 but got :")
        assertSnapshot(p("%Q", "America/"), "strptime parsing failed: %Q failed: expected the start of an IANA time zone identifier name or component, but found end of input instead")
        assertSnapshot(p("%Q", "America/+"), "strptime parsing failed: %Q failed: expected the start of an IANA time zone identifier name or component, but found \"+\" instead")
        assertSnapshot(p("%s", "-377705023202"), "strptime parsing failed: %s failed: parsed Unix timestamp `-377705023202`, but out of range of valid Jiff `Timestamp`: parameter 'second' with value -377705023202 is not in the required range of -377705023201..=253402207200")
        assertSnapshot(p("%s", "253402207201"), "strptime parsing failed: %s failed: parsed Unix timestamp `253402207201`, but out of range of valid Jiff `Timestamp`: parameter 'second' with value 253402207201 is not in the required range of -377705023201..=253402207200")
        assertSnapshot(p("%s", "-9999999999999999999"), "strptime parsing failed: %s failed: failed to parse Unix timestamp (in seconds): number '9999999999999999999' too big to parse into 64-bit integer")
        assertSnapshot(p("%s", "9999999999999999999"), "strptime parsing failed: %s failed: failed to parse Unix timestamp (in seconds): number '9999999999999999999' too big to parse into 64-bit integer")
        assertSnapshot(p("%u", "0"), "strptime parsing failed: %u failed: weekday number is invalid: parameter 'weekday' with value 0 is not in the required range of 1..=7")
        assertSnapshot(p("%w", "7"), "strptime parsing failed: %w failed: weekday number is invalid: parameter 'weekday' with value 7 is not in the required range of 0..=6")
        assertSnapshot(p("%u", "128"), "strptime expects to consume the entire input, but \"28\" remains unparsed")
        assertSnapshot(p("%w", "128"), "strptime expects to consume the entire input, but \"28\" remains unparsed")
    }

    @kotlin.test.Test
    public fun errParseDate() {
        val p =
            { fmt: String, input: String ->
                BrokenDownTime.parseMono(fmt.encodeToByteArray().map { it.toUByte() }, input.encodeToByteArray().map { it.toUByte() }).unwrap().toDate().unwrapErr().toString()
            }
        assertSnapshot(p("%Y", "2024"), "a month/day, day-of-year or week date must be present to create a date, but none were found")
        assertSnapshot(p("%m", "7"), "missing year, date cannot be created")
        assertSnapshot(p("%d", "25"), "missing year, date cannot be created")
        assertSnapshot(p("%Y-%m", "2024-7"), "a month/day, day-of-year or week date must be present to create a date, but none were found")
        assertSnapshot(p("%Y-%d", "2024-25"), "a month/day, day-of-year or week date must be present to create a date, but none were found")
        assertSnapshot(p("%m-%d", "7-25"), "missing year, date cannot be created")
        assertSnapshot(p("%m/%d/%y", "6/31/24"), "invalid date: parameter 'day' with value 31 is not in the required range of 1..=30")
        assertSnapshot(p("%m/%d/%y", "2/29/23"), "invalid date: parameter 'day' with value 29 is not in the required range of 1..=28")
        assertSnapshot(p("%a %m/%d/%y", "Mon 7/14/24"), "parsed weekday Monday does not match weekday Sunday from parsed date 2024-07-14")
        assertSnapshot(p("%A %m/%d/%y", "Monday 7/14/24"), "parsed weekday Monday does not match weekday Sunday from parsed date 2024-07-14")
        assertSnapshot(p("%Y-%U-%u", "2025-00-2"), "weekday `Tuesday` is not valid for Sunday based week number `0` in year `2025`")
        assertSnapshot(p("%Y-%W-%u", "2025-00-2"), "weekday `Tuesday` is not valid for Monday based week number `0` in year `2025`")
    }

    @kotlin.test.Test
    public fun errParseTime() {
        val p =
            { fmt: String, input: String ->
                BrokenDownTime.parseMono(fmt.encodeToByteArray().map { it.toUByte() }, input.encodeToByteArray().map { it.toUByte() }).unwrap().toTime().unwrapErr().toString()
            }
        assertSnapshot(p("%M", "59"), "parsing format did not include hour directive, but did include minute directive (cannot have smaller time units with bigger time units missing)")
        assertSnapshot(p("%S", "59"), "parsing format did not include hour directive, but did include second directive (cannot have smaller time units with bigger time units missing)")
        assertSnapshot(p("%M:%S", "59:59"), "parsing format did not include hour directive, but did include minute directive (cannot have smaller time units with bigger time units missing)")
        assertSnapshot(p("%H:%S", "15:59"), "parsing format did not include minute directive, but did include second directive (cannot have smaller time units with bigger time units missing)")
    }
}
