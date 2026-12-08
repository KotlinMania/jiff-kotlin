package io.github.kotlinmania.jiff.fmt.strtime

import io.github.kotlinmania.insta.assertDebugSnapshot
import io.github.kotlinmania.insta.runtime.assertSnapshot
import io.github.kotlinmania.jiff.civil.date
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.zoned.Zoned
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.core.convert.AsRef
import io.github.kotlinmania.rustlang.core.result.Result

// Support for "printf"-style parsing and formatting.
//
// While the routines exposed in this module very closely resemble the
// corresponding [strptime] and [strftime] POSIX functions, it is not a goal
// for the formatting machinery to precisely match POSIX semantics.
//
// If there is a conversion specifier you need that Jiff doesn't support, please
// [create a new issue][create-issue].
//
// The formatting and parsing in this module does not currently support any
// form of localization. Please see [this issue][locale] about the topic of
// localization in Jiff.
//
// [create-issue]: https://github.com/BurntSushi/jiff/issues/new
// [locale]: https://github.com/BurntSushi/jiff/issues/4
//
// # Example
//
// This shows how to parse a civil date and its weekday:
//
// ```kotlin
// import civil.Date
// import io.github.kotlinmania.rustlang.core.result.Result
//
// val date = when (val tryResult = Date.strptime("%Y-%m-%d is a %A", "2024-07-15 is a Monday")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
// check(date.toString() == "2024-07-15")
// // Leading zeros are optional for numbers in all cases:
// val date1 = when (val tryResult = Date.strptime("%Y-%m-%d is a %A", "2024-07-15 is a Monday")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
// check(date1.toString() == "2024-07-15")
// // Parsing does error checking! 2024-07-15 was not a Tuesday.
// check(Date.strptime("%Y-%m-%d is a %A", "2024-07-15 is a Tuesday").isErr())
// return Result.Ok(Unit)
// ```
//
// And this shows how to format a zoned datetime with a time zone abbreviation:
//
// ```kotlin
// import io.github.kotlinmania.rustlang.core.result.Result
// import jiff.civil.date
//
// val zdt = when (val tryResult = date(2024, 7, 15).at(17, 30, 59, 0).inTz("Australia/Tasmania")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
// // %-I instead of %I means no padding.
// val string = zdt.strftime("%A, %B %d, %Y at %-I:%M%P %Z").toString()
// check(string == "Monday, July 15, 2024 at 5:30pm AEST")
// return Result.Ok(Unit)
// ```
//
// Or parse a zoned datetime with an IANA time zone identifier:
//
// ```kotlin
// import Zoned
// import io.github.kotlinmania.rustlang.core.result.Result
// import jiff.civil.date
//
// val zdt = when (val tryResult = Zoned.strptime("%A, %B %d, %Y at %-I:%M%P %:Q", "Monday, July 15, 2024 at 5:30pm Australia/Tasmania")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
// check(zdt == when (val tryResult = date(2024, 7, 15).at(17, 30, 0, 0).inTz("Australia/Tasmania")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) })
// return Result.Ok(Unit)
// ```
//
// # Usage
//
// For most cases, you can use the `strptime` and `strftime` methods on the
// corresponding datetime type. For example, [Zoned.strptime] and
// [Zoned.strftime]. However, the [BrokenDownTime] type in this module
// provides a little more control.
//
// For example, assuming `t` is a `civil.Time`, then
// `t.strftime("%Y").toString()` will actually panic because a `civil.Time` does
// not have a year. While the underlying formatting machinery actually returns
// an error, this error gets turned into a panic by virtue of going through the
// `std.fmt.Display` and `std.string.ToString` APIs.
//
// In contrast, [BrokenDownTime.format] (or just [`format`](format())) can
// report the error to you without any panicking:
//
// ```kotlin
// import jiff.civil.time
// import jiff.fmt.strtime
// import util.t
//
// val t = time(23, 59, 59, 0)
// check(jiff.fmt.strtime.format("%Y", t).unwrapErr().toString() == "strftime formatting failed: %Y failed: requires date to format year")
// ```
//
// # Advice
//
// The formatting machinery supported by this module is not especially expressive.
// The pattern language is a simple sequence of conversion specifiers interspersed
// by literals and arbitrary whitespace. This means that you sometimes need
// delimiters or spaces between components. For example, this is fine:
//
// ```kotlin
// import io.github.kotlinmania.rustlang.core.result.Result
// import jiff.fmt.strtime
//
// val date = when (val tryResult = when (val tryResult = jiff.fmt.strtime.parse("%Y%m%d", "20240715")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toDate()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
// check(date.toString() == "2024-07-15")
// return Result.Ok(Unit)
// ```
//
// But this is ambiguous (is the year `999` or `9990`?):
//
// ```kotlin
// import jiff.fmt.strtime
//
// check(jiff.fmt.strtime.parse("%Y%m%d", "9990715").isErr())
// ```
//
// In this case, since years greedily consume up to 4 digits by default, `9990`
// is parsed as the year. And since months greedily consume up to 2 digits by
// default, `71` is parsed as the month, which results in an invalid day. If you
// expect your datetimes to always use 4 digits for the year, then it might be
// okay to skip on the delimiters. For example, the year `999` could be written
// with a leading zero:
//
// ```kotlin
// import io.github.kotlinmania.rustlang.core.result.Result
// import jiff.fmt.strtime
//
// val date = when (val tryResult = when (val tryResult = jiff.fmt.strtime.parse("%Y%m%d", "09990715")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }.toDate()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
// check(date.toString() == "0999-07-15")
// // Indeed, the leading zero is written by default when
// // formatting, since years are padded out to 4 digits
// // by default:
// check(date.strftime("%Y%m%d").toString() == "09990715")
// return Result.Ok(Unit)
// ```
//
// The main advice here is that these APIs can come in handy for ad hoc tasks that
// would otherwise be annoying to deal with. For example, I once wrote a tool to
// extract data from an XML dump of my SMS messages, and one of the date formats
// used was `Apr 1, 2022 20: 46: 15`. That doesn't correspond to any standard, and
// while parsing it with a regex isn't that difficult, it's pretty annoying,
// especially because of the English abbreviated month name. That's exactly the
// kind of use case where this module shines.
//
// If the formatting machinery in this module isn't flexible enough for your use
// case and you don't control the format, it is recommended to write a bespoke
// parser (possibly with regex). It is unlikely that the expressiveness of this
// formatting machinery will be improved much. (Although it is plausible to add
// new conversion specifiers.)
//
// # Conversion specifications
//
// This table lists the complete set of conversion specifiers supported in the
// format. While most conversion specifiers are supported as is in both parsing
// and formatting, there are some differences. Where differences occur, they are
// noted in the table below.
//
// When parsing, and whenever a conversion specifier matches an enumeration of
// strings, the strings are matched without regard to ASCII case.
//
// | Specifier | Example | Description |
// | --------- | ------- | ----------- |
// | `% %` | `% %` | A literal `%`. |
// | `% A`, `% a` | `Sunday`, `Sun` | The full and abbreviated weekday, respectively. |
// | `% B`, `% b`, `% h` | `June`, `Jun`, `Jun` | The full and abbreviated month name, respectively. |
// | `% C` | `20` | The century of the year. No padding. |
// | `% D` | `7 / 14 / 24` | Equivalent to `% m / % d / % y`. |
// | `% d`, `% e` | `25`, `5` | The day of the month. `% d` is zero-padded, `% e` is space padded. |
// | `% F` | `2024 - 07 - 14` | Equivalent to `% Y - % m - % d`. |
// | `% f` | `000456` | Fractional seconds, up to nanosecond precision. |
// | `%.f` | `.000456` | Optional fractional seconds, with dot, up to nanosecond precision. |
// | `% G` | `2024` | An [ISO 8601 week-based] year. Zero padded to 4 digits. |
// | `% g` | `24` | A two-digit [ISO 8601 week-based] year. Represents only 1969-2068. Zero padded. |
// | `% H` | `23` | The hour in a 24 hour clock. Zero padded. |
// | `% I` | `11` | The hour in a 12 hour clock. Zero padded. |
// | `% j` | `060` | The day of the year. Range is `1 ..= 366`. Zero padded to 3 digits. |
// | `% k` | `15` | The hour in a 24 hour clock. Space padded. |
// | `% l` | `3` | The hour in a 12 hour clock. Space padded. |
// | `% M` | `04` | The minute. Zero padded. |
// | `% m` | `01` | The month. Zero padded. |
// | `% n` | `\n` | Formats as a newline character. Parses arbitrary whitespace. |
// | `% P` | `am` | Whether the time is in the AM or PM, lowercase. |
// | `% p` | `PM` | Whether the time is in the AM or PM, uppercase. |
// | `% Q` | `America / NewYork`, `+ 0530` | An IANA time zone identifier, or `% z` if one doesn't exist. |
// | `%: Q` | `America / NewYork`, `+ 05: 30` | An IANA time zone identifier, or `%: z` if one doesn't exist. |
// | `% R` | `23: 30` | Equivalent to `% H: % M`. |
// | `% S` | `59` | The second. Zero padded. |
// | `% s` | `1737396540` | A Unix timestamp, in seconds. |
// | `% T` | `23: 30: 59` | Equivalent to `% H: % M: % S`. |
// | `% t` | `\t` | Formats as a tab character. Parses arbitrary whitespace. |
// | `% U` | `03` | Week number. Week 1 is the first week starting with a Sunday. Zero padded. |
// | `% u` | `7` | The day of the week beginning with Monday at `1`. |
// | `% V` | `05` | Week number in the [ISO 8601 week-based] calendar. Zero padded. |
// | `% W` | `03` | Week number. Week 1 is the first week starting with a Monday. Zero padded. |
// | `% w` | `0` | The day of the week beginning with Sunday at `0`. |
// | `% Y` | `2024` | A full year, including century. Zero padded to 4 digits. |
// | `% y` | `24` | A two-digit year. Represents only 1969-2068. Zero padded. |
// | `% Z` | `EDT` | A time zone abbreviation. Supported when formatting only. |
// | `% z` | `+ 0530` | A time zone offset in the format `[+ -] HHMM[SS]`. |
// | `%: z` | `+ 05: 30` | A time zone offset in the format `[+ -] HH: MM[: SS]`. |
//
// When formatting, the following flags can be inserted immediately after the `%`
// and before the directive:
//
// * `_` - Pad a numeric result to the left with spaces.
// * `-` - Do not pad a numeric result.
// * `0` - Pad a numeric result to the left with zeros.
// * `^` - Use alphabetic uppercase for all relevant strings.
// * `#` - Swap the case of the result string. This is typically only useful with
// `% p` or `% Z`, since they are the only conversion specifiers that emit strings
// entirely in uppercase by default.
//
// The above flags override the "default" settings of a specifier. For example,
// `% _d` pads with spaces instead of zeros, and `% 0e` pads with zeros instead of
// spaces. The exceptions are the `% z` and `%: z` specifiers. They are unaffected
// by any flags.
//
// Moreover, any number of decimal digits can be inserted after the (possibly
// absent) flag and before the directive, so long as the parsed number is less
// than 256. The number formed by these digits will correspond to the minimum
// amount of padding (to the left).
//
// The flags and padding amount above may be used when parsing as well. Most
// settings are ignored during parsing except for padding. For example, if one
// wanted to parse `003` as the day `3`, then one should use `% 03d`. Otherwise, by
// default, `% d` will only try to consume at most 2 digits.
//
// The `% f` and `%.f` flags also support specifying the precision, up to
// nanoseconds. For example, `% 3f` and `%.3f` will both always print a fractional
// second component to exactly 3 decimal places. When no precision is specified,
// then `% f` will always emit at least one digit, even if it's zero. But `%.f`
// will emit the empty string when the fractional component is zero. Otherwise, it
// will include the leading `.`. For parsing, `% f` does not include the leading
// dot, but `%.f` does. Note that all of the options above are still parsed for
// `% f` and `%.f`, but they are all no-ops (except for the padding for `% f`, which
// is instead interpreted as a precision setting). When using a precision setting,
// truncation is used. If you need a different rounding mode, you should use
// higher level APIs like [Timestamp.round] or [Zoned.round].
//
// # Conditionally unsupported
//
// Jiff does not support `% Q` or `%: Q` (IANA time zone identifier) when the
// `alloc` crate feature is not enabled. This is because a time zone identifier
// is variable width data. If you have a use case for this, please
// [detail it in a new issue](https://github.com/BurntSushi/jiff/issues/new).
//
// # Unsupported
//
// The following things are currently unsupported:
//
// * Parsing or formatting fractional seconds in the time time zone offset.
// * Locale oriented conversion specifiers, such as `% c`, `% r` and `% +`, are not
//  supported by Jiff. For locale oriented datetime formatting, please use the
//  [icu] crate via [jiff.icu].
//
// [strftime]: https://pubs.opengroup.org/onlinepubs/009695399/functions/strftime.html
// [strptime]: https://pubs.opengroup.org/onlinepubs/009695399/functions/strptime.html
// [ISO 8601 week-based]: https://en.wikipedia.org/wiki/IsoWeekDate
// [icu]: https://docs.rs/icu
// [jiff.icu]: https://docs.rs/jiff-icu

/**
 * Format the given broken down time using the format string given.
 *
 * See the [module documentation](self) for details on what's supported.
 *
 * This routine is like [BrokenDownTime.format], but may be more
 * convenient to call. Also, it returns a `String` instead of accepting a
 * [`fmt.Write`](Write) trait implementation to write to.
 *
 * Note that `brokenDownTime` can be _anything_ that can be converted into
 * it. This includes, for example, [Zoned], [Timestamp], [DateTime],
 * [Date] and [Time].
 *
 * # Errors
 *
 * This returns an error when formatting failed. Formatting can fail either
 * because of an invalid format string, or if formatting requires a field in
 * `BrokenDownTime` to be set that isn't. For example, trying to format a
 * [DateTime] with the `% z` specifier will fail because a `DateTime` has no
 * time zone or offset information associated with it.
 *
 * # Example
 *
 * This example shows how to format a `Zoned` into something resembling a RFC
 * 2822 datetime:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 * import jiff.fmt.strtime
 *
 * val zdt = when (val tryResult = date(2024, 7, 15).at(16, 24, 59, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val string = when (val tryResult = jiff.fmt.strtime.format("%a, %-d %b %Y %T %z", zdt)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(string == "Mon, 15 Jul 2024 16:24:59 -0400")
 * return Result.Ok(Unit)
 * ```
 *
 * Of course, one should prefer using the [`fmt.rfc2822`](rfc2822)
 * module, which contains a dedicated RFC 2822 printer.
 *
 * [RFC 2822]: https://datatracker.ietf.org/doc/html/rfc2822
 *
 * # Example: `date`-like output
 *
 * While the output of the Unix `date` command is likely locale specific,
 * this is what it looks like on my system:
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 * import jiff.fmt.strtime
 *
 * val zdt = when (val tryResult = date(2024, 7, 15).at(16, 24, 59, 0).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val string = when (val tryResult = jiff.fmt.strtime.format("%a %b %e %I:%M:%S %p %Z %Y", zdt)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(string == "Mon Jul 15 04:24:59 PM EDT 2024")
 * return Result.Ok(Unit)
 * ```
 *
 * # Example: RFC 3339 compatible output with fractional seconds
 *
 * ```kotlin
 * import io.github.kotlinmania.rustlang.core.result.Result
 * import jiff.civil.date
 * import jiff.fmt.strtime
 *
 * val zdt = when (val tryResult = date(2024, 7, 15).at(16, 24, 59, 123456789).inTz("America/NewYork")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * val string = when (val tryResult = jiff.fmt.strtime.format("%Y-%m-%dT%H:%M:%S%.f%:z", zdt)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err(tryResult.errValue()) }
 * check(string == "2024-07-15T16:24:59.123456789-04:00")
 * return Result.Ok(Unit)
 * ```
 */
public fun format(format: AsRef<List<UByte>>, brokenDownTime: Any): Result<RustAllocString, Error> {
    val brokenDownTime1: BrokenDownTime = brokenDownTime.into()
    val buf = RustAllocString.new()
    when (val tryResult = brokenDownTime1.format(format, buf)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RustAllocString, Error>(tryResult.errValue()) }
    return Result.Ok<RustAllocString, Error>(buf)
}

public class StrtimeInlineTests {
    // See: https://github.com/BurntSushi/jiff/issues/62
    @kotlin.test.Test
    public fun parseNonDelimited() {
        assertSnapshot(Timestamp.strptime("%Y%m%d-%H%M%S%z", "20240730-005625+0400").unwrap(), "2024-07-29T20:56:25Z")
        assertSnapshot(Zoned.strptime("%Y%m%d-%H%M%S%z", "20240730-005625+0400").unwrap(), "2024-07-30T00:56:25+04:00[+04:00]")
    }

    // Regression test for format strings with non-ASCII in them.
    //
    // We initially didn't support non-ASCII because I had thought it wouldn't
    // be used. i.e., If someone wanted to do something with non-ASCII, then
    // I thought they'd want to be using something more sophisticated that took
    // locale into account. But apparently not.
    //
    // See: https://github.com/BurntSushi/jiff/issues/155
    @kotlin.test.Test
    public fun okNonAscii() {
        val fmt = "%Y年%m月%d日，%H时%M分%S秒"
        val dt = date(2022, 2, 4).at(3, 58, 59, 0)
        assertSnapshot(dt.strftime(fmt), "2022年02月04日，03时58分59秒")
        assertDebugSnapshot(DateTime.strptime(fmt, "2022年02月04日，03时58分59秒").unwrap(), "2022-02-04T03:58:59")
    }
}
