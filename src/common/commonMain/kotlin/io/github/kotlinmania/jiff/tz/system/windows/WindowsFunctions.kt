package io.github.kotlinmania.jiff.tz.system.windows

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.tz.db.TimeZoneDatabase
import io.github.kotlinmania.jiff.tz.system.readUnnamedTzifFile
import io.github.kotlinmania.jiff.tz.system.windows.windowszones.WINDOWS_TO_IANA
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.utf8.cmpIgnoreAsciiCase
import io.github.kotlinmania.rustlang.core.mem.UnresolvedTypeLayout
import io.github.kotlinmania.rustlang.core.mem.maybeuninit.MaybeUninit
import io.github.kotlinmania.rustlang.core.result.Result

/**
 * Attempts to find the default "system" time zone.
 *
 * This works by querying `GetDynamicTimeZoneInformation` via the Windows
 * API, and mapping the time zone key name returned to an IANA time zone
 * name via the [CLDR XML data].
 *
 * If the API call fails or a valid mapping could not be found, then `None`
 * is returned and some log messages are emitted.
 *
 * Windows does provide a [WinRT GetTimeZone] call that will return the IANA
 * time zone name directly, but it looks like a mess to use WinRT from Rust
 * currently. And this approach enjoys wider platform support.
 *
 * [CLDR XML data]: https://github.com/unicode-org/cldr/raw/main/common/supplemental/windowsZones.xml
 * [WinRT GetTimeZone]: https://learn.microsoft.com/en-us/uwp/api/windows.globalization.calendar.gettimezone?view=winrt-22621
 */
public fun get(db: TimeZoneDatabase): TimeZone? {
    val tzKeyName1 =
        run {
            val matchVal = getTzKeyName()
            when (matchVal) { is Result.Ok<*, *> -> {
                val tzKeyName = matchVal.okValue()
                tzKeyName
            }; is Result.Err<*, *> -> {
                val err = matchVal.errValue()
                warn("failed to discover current time zone via winapi GetDynamicTimeZoneInformation: {_err}")
                return null
            } }
        }
    val ianaName1 =
        run {
            val matchVal1 = windowsToIana(tzKeyName1)
            when (matchVal1) { is Result.Ok<*, *> -> {
                val ianaName = matchVal1.okValue()
                ianaName
            }; is Result.Err<*, *> -> {
                val err1 = matchVal1.errValue()
                warn("could not find IANA time zone name: {_err}")
                return null
            } }
        }
    val tz1 =
        run {
            val matchVal2 = db.get(ianaName1)
            when (matchVal2) { is Result.Ok<*, *> -> {
                val tz = matchVal2.okValue()
                tz
            }; is Result.Err<*, *> -> {
                val err2 = matchVal2.errValue()
                warn("could not find mapped IANA time zone {iana_name} in zoneinfo database {db:?}: {_err}")
                return null
            } }
        }
    return tz1
}

public fun read(db: TimeZoneDatabase, path: String): TimeZone? =
    run {
        val matchVal = readUnnamedTzifFile(path)
        when (matchVal) { is Result.Ok<*, *> -> {
            val tz = matchVal.okValue()
            tz
        }; is Result.Err<*, *> -> {
            val err = matchVal.errValue()
            trace("failed to read {path} as unnamed time zone: {_err}")
            null
        } }
    }

public fun windowsToIana(tzKeyName: String): Result<String, Error> {
    val result =
        WINDOWS_TO_IANA.binarySearchBy({ (winName, _) ->
            cmpIgnoreAsciiCase(winName, tzKeyName)
        })
    val index = when (val tryResult = result) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<String, Error>(err("found Windows time zone name {tz_key_name}, but could not find a mapping for it to an IANA time zone name")) }
    val ianaName = WINDOWS_TO_IANA[index].second
    trace("found Windows time zone name {tz_key_name}, and successfully mapped it to IANA time zone {iana_name}")
    return Result.Ok<String, Error>(ianaName)
}

public fun getTzKeyName(): Result<String, Error> {
    val info: MaybeUninit = MaybeUninit.uninit(UnresolvedTypeLayout<MaybeUninit>())
    // SAFETY: We pass a pointer to the expected input and signal it as
    // unitializaed to rustc via MaybeUninit.
    val rc = GetDynamicTimeZoneInformation(info.asMutPtr())
    if (rc == TIME_ZONE_ID_INVALID) {
        return Result.Err<String, Error>(Error.io(Error.lastOsError()))
    }
    // SAFETY: Windows API docs indicate that the pointer is correctly written
    // to unless it fails, and we check for failure above. So we're only here
    // when `info` is properly initialized.
    val info1 = info.assumeInit()
    val tzKeyName = when (val tryResult = nulTerminatedUtf16ToString(info1.timeZoneKeyName).context("could not get TimeZoneKeyName from winapi DYNAMIC_TIME_ZONE_INFORMATION")) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<String, Error>(tryResult.errValue()) }
    return Result.Ok<String, Error>(tzKeyName)
}

public fun nulTerminatedUtf16ToString(codeUnits: List<UShort>): Result<String, Error> {
    val nul = when (val tryResult = ((codeUnits.indexOfFirst({ cu -> cu == 0 }).takeIf { it >= 0 })?.let { Result.Ok<String, Error>(it) } ?: Result.Err<String, Error>(err("failed to convert u16 slice to UTF-8 (no NUL terminator found)")))) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<String, Error>(tryResult.errValue()) }
    val string =
        when (val tryResult = String.fromUtf16(((codeUnits).subList(0, nul))).mapErr(Error::adhoc).withContext({
            err("failed to convert u16 slice to UTF-8 (invalid UTF-16)")
        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<String, Error>(tryResult.errValue()) }
    return Result.Ok<String, Error>(string)
}
