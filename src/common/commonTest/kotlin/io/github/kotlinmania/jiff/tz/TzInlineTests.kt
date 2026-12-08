package io.github.kotlinmania.jiff.tz

// Routines for interacting with time zones and the zoneinfo database.
//
// The main type in this module is [TimeZone]. For most use cases, you may not
// even need to interact with this type at all. For example, this code snippet
// converts a civil datetime to a zone aware datetime:
//
// ```kotlin
// import jiff.civil.date
//
// val zdt = date(2024, 7, 10).at(20, 48, 0, 0).inTz("America/NewYork").getOrElse { return Result.failure(it) }
// check(zdt.toString() == "2024-07-10T20:48:00-04:00[America/NewYork]")
// ```
//
// And this example parses a zone aware datetime from a string:
//
// ```kotlin
// import jiff.Zoned
//
// val zdt: Zoned = "2024-07-10 20:48[america/newYork]".parse(Zoned.parse).getOrElse { return Result.failure(it) }
// check(zdt.year() == 2024)
// check(zdt.month() == 7)
// check(zdt.day() == 10)
// check(zdt.hour() == 20)
// check(zdt.minute() == 48)
// check(zdt.offset().seconds() == -4 * 60 * 60)
// check(zdt.timeZone().ianaName() == "America/NewYork")
// ```
//
// Yet, neither of the above examples require uttering [TimeZone]. This is
// because the datetime types in this crate provide higher level abstractions for
// working with time zone identifiers. Nevertheless, sometimes it is useful to
// work with a `TimeZone` directly. For example, if one has a `TimeZone`, then
// conversion from a [`Timestamp`](Timestamp) to a [`Zoned`](Zoned)
// is infallible:
//
// ```kotlin
// import jiff.Timestamp
// import jiff.tz.TimeZone
// import jiffstatic.get
//
// val tz = TimeZone.get("America/NewYork").getOrElse { return Result.failure(it) }
// val ts = Timestamp.UNIX_EPOCH
// val zdt = ts.toZoned(tz)
// check(zdt.toString() == "1969-12-31T19:00:00-05:00[America/NewYork]")
// ```
//
// # The [IANA Time Zone Database]
//
// Since a time zone is a set of rules for determining the civil time, via an
// offset from UTC, in a particular geographic region, a database is required to
// represent the full complexity of these rules in practice. The standard database
// is widespread use is the [IANA Time Zone Database]. On Unix systems, this is
// typically found at `/ usr / share / zoneinfo`, and Jiff will read it automatically.
// On Windows systems, there is no canonical Time Zone Database installation, and
// so Jiff embeds it into the compiled artifact. (This does not happen on Unix
// by default.)
//
// See the [TimeZoneDatabase] for more information.
//
// # The system or "local" time zone
//
// In many cases, the operating system manages a "default" time zone. It might,
// for example, be how the `date` program converts a Unix timestamp to a time that
// is "local" to you.
//
// Unfortunately, there is no universal approach to discovering a system's default
// time zone. Instead, Jiff uses heuristics like reading `/ etc / localtime` on Unix,
// and calling [GetDynamicTimeZoneInformation] on Windows. But in all cases,
// Jiff will always use the IANA Time Zone Database for implementing time zone
// transition rules. (For example, Windows specific APIs for time zone transitions
// are not supported by Jiff.)
//
// Moreover, Jiff supports reading the `TZ` environment variable, as specified
// by POSIX, on all systems.
//
// To get the system's default time zone, use [TimeZone.system].
//
// # Core-only environments
//
// By default, Jiff attempts to read time zone rules from `/ usr / share / zoneinfo`
// on Unix and a bundled database on other platforms (like on Windows). This happens
// at runtime, and aside from requiring APIs to interact with the file system
// on Unix, it also requires dynamic memory allocation.
//
// For core-only environments that don't have file system APIs or dynamic
// memory allocation, Jiff provides a way to construct `TimeZone` values at
// compile time by compiling time zone rules into your binary. This does mean
// that your program will need to be re-compiled if the time zone rules change
// (in contrast to Jiff's default behavior of reading `/ usr / share / zoneinfo` at
// runtime on Unix), but sometimes there isn't a practical alternative.
//
// With the `static` crate feature enabled, the [`jiff.tz.get`](tz.get)
// macro becomes available in this module. This example shows how use it to build
// a `TimeZone` at compile time. Here, we find the next DST transition from a
// particular timestamp in `Europe / Zurich`, and then print that in local time for
// Zurich:
//
// ```kotlin
// import jiff.Timestamp
// import jiff.tz
// import jiff.tz.TimeZone
// import jiffstatic.get
//
// var TZ: TimeZone = tz.get("Europe/Zurich")
// val ts: Timestamp = "2025-02-25T00:00Z".parse(Timestamp.parse).getOrElse { return Result.failure(it) }
// val nextTransition = TZ.following(ts).next() ?: return Result.failure("no time zone transitions".into())
// val zdt = nextTransition.timestamp().toZoned(TZ.clone())
// check(zdt.toString() == "2025-03-30T03:00:00+02:00[Europe/Zurich]")
// ```
//
// The above example does not require dynamic memory allocation or access to file
// system APIs. It also _only_ embeds the `Europe / Zurich` time zone into your
// compiled binary.
//
// [IANA Time Zone Database]: https://en.wikipedia.org/wiki/TzDatabase
// [GetDynamicTimeZoneInformation]: https://learn.microsoft.com/en-us/windows/win32/api/timezoneapi/nf-timezoneapi-getdynamictimezoneinformation

