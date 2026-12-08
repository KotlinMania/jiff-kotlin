package io.github.kotlinmania.jiff.tz.system.windows

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.context
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.error.withContext
import io.github.kotlinmania.jiff.tz.db.TimeZoneDatabase
import io.github.kotlinmania.jiff.tz.system.readUnnamedTzifFile
import io.github.kotlinmania.jiff.tz.system.windows.windowszones.WINDOWS_TO_IANA
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.utf8.cmpIgnoreAsciiCase
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.core.mem.UnresolvedTypeLayout
import io.github.kotlinmania.rustlang.core.mem.maybeuninit.MaybeUninit
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.asMutPtr
import io.github.kotlinmania.rustlang.core.slice.binarySearchBy
import io.github.kotlinmania.rustlang.std.io.error.lastOsError
import io.github.kotlinmania.windowssys.win32.system.Time.GetDynamicTimeZoneInformation
import io.github.kotlinmania.windowssys.windows.win32.system.time.DynamicTimeZoneInformation
import io.github.kotlinmania.windowssys.windows.win32.system.time.TIME_ZONE_ID_INVALID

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
            when (matchVal) { is Result.Ok -> {
                val tzKeyName = matchVal.okValue()
                tzKeyName
            }; is Result.Err -> {
                val err = matchVal.errValue()
                warn("failed to discover current time zone via winapi GetDynamicTimeZoneInformation: {_err}")
                return null
            } }
        }
    val ianaName1 =
        run {
            val matchVal1 = windowsToIana(tzKeyName1.asStr())
            when (matchVal1) { is Result.Ok -> {
                val ianaName = matchVal1.okValue()
                ianaName
            }; is Result.Err -> {
                val err1 = matchVal1.errValue()
                warn("could not find IANA time zone name: {_err}")
                return null
            } }
        }
    val tz1 =
        run {
            val matchVal2 = db.get(ianaName1)
            when (matchVal2) { is Result.Ok -> {
                val tz = matchVal2.okValue()
                tz
            }; is Result.Err -> {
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
        when (matchVal) { is Result.Ok -> {
            val tz = matchVal.okValue()
            tz
        }; is Result.Err -> {
            val err = matchVal.errValue()
            trace("failed to read {path} as unnamed time zone: {_err}")
            null
        } }
    }

internal fun windowsToIana(tzKeyName: String): Result<String, Error> {
    val result =
        WINDOWS_TO_IANA.binarySearchBy({ (winName, _) ->
            cmpIgnoreAsciiCase(winName, tzKeyName)
        })
    val index = when (val tryResult = result) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return err(err("found Windows time zone name {tz_key_name}, but could not find a mapping for it to an IANA time zone name")) }
    val ianaName = WINDOWS_TO_IANA[index].second
    return Result.Ok<String, Error>(ianaName)
}

internal fun getTzKeyName(): Result<RustAllocString, Error> {
    val info: MaybeUninit<DynamicTimeZoneInformation> = MaybeUninit.uninit(UnresolvedTypeLayout<DynamicTimeZoneInformation>())
    // SAFETY: We pass a pointer to the expected input and signal it as
    // unitializaed to rustc via MaybeUninit.
    val rc = GetDynamicTimeZoneInformation(info.asMutPtr())
    if (rc == TIME_ZONE_ID_INVALID) {
        return err(Error.io(io.github.kotlinmania.rustlang.core.io.error.Error.lastOsError()))
    }
    // SAFETY: Windows API docs indicate that the pointer is correctly written
    // to unless it fails, and we check for failure above. So we're only here
    // when `info` is properly initialized.
    val info1 = info.assumeInit()
    val tzKeyName = when (val tryResult = nulTerminatedUtf16ToString(info1.timeZoneKeyName).context("could not get TimeZoneKeyName from winapi DYNAMIC_TIME_ZONE_INFORMATION")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RustAllocString, Error>(tryResult.errValue()) }
    return Result.Ok<RustAllocString, Error>(tzKeyName)
}

internal fun nulTerminatedUtf16ToString(codeUnits: List<UShort>): Result<RustAllocString, Error> {
    val nul = when (val tryResult = ((codeUnits.indexOfFirst({ cu -> cu == 0u.toUShort() }).takeIf { it >= 0 })?.let { Result.Ok<RustAllocString, Error>(it) } ?: Result.Err<RustAllocString, Error>(err("failed to convert u16 slice to UTF-8 (no NUL terminator found)")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RustAllocString, Error>(tryResult.errValue()) }
    val string =
        when (val tryResult = RustAllocString.fromUtf16(((codeUnits).subList(0, nul))).mapErr(Error::adhoc).withContext({
            err("failed to convert u16 slice to UTF-8 (invalid UTF-16)")
        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RustAllocString, Error>(tryResult.errValue()) }
    return Result.Ok<RustAllocString, Error>(string)
}
