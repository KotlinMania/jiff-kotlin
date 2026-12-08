package io.github.kotlinmania.jiff.tz.system

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.tz.db.TimeZoneDatabase
import io.github.kotlinmania.jiff.tz.posix.PosixTzEnv
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.cache.Expiration
import io.github.kotlinmania.rustlang.core.clone.clone
import io.github.kotlinmania.rustlang.core.mem.get
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len

/**
 * Retrieve the "system" time zone.
 *
 * If there is a cached time zone that isn't stale, then that is returned
 * instead.
 *
 * If there is no cached time zone, then this tries to determine the system
 * time zone in a platform specific manner. This may involve reading files
 * or making system calls. If that fails then an error is returned.
 *
 * Note that the `TimeZone` returned may not have an IANA name! In some cases,
 * it is just impractical to determine the time zone name. For example, when
 * `/ etc / localtime` is a hard link to a TZif file instead of a symlink and
 * when the time zone name isn't recorded in any of the other obvious places.
 */
public fun get(db: TimeZoneDatabase): Result<TimeZone, Error> {
    run {
        val cache = CACHE.read().unwrap()
        when (val matchVal = cache.tz) {
            null -> {}
            else -> {
                val tz = matchVal
                if (!cache.expiration.isExpired()) {
                    return Result.Ok<TimeZone, Error>(tz.clone())
                }
            }
        }
    }
    val tz1 = when (val tryResult = getForce(db)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<TimeZone, Error>(tryResult.errValue()) }
    run {
        // It's okay that we race here. We basically assume that any
        // sufficiently close but approximately simultaneous detection of
        // "system" time will lead to the same result. Of course, this is not
        // strictly true, but since we invalidate the cache after a TTL, it
        // will eventually be true in any sane environment.
        val cache1 = CACHE.write().unwrap()
        cache1.tz = tz1.clone()
        cache1.expiration = Expiration.after(TTL)
    }
    return Result.Ok<TimeZone, Error>(tz1)
}

/**
 * Always attempt retrieve the system time zone. This never uses a cache.
 */
public fun getForce(db: TimeZoneDatabase): Result<TimeZone, Error> {
    run {
        val matchVal = getEnvTz(db)
        when {
            matchVal is Result.Ok<*, *> && matchVal.okValue() != null -> {
                val okValueVal = matchVal.okValue()
                val tz = okValueVal
                debug("checked TZ environment variable and found {tz:?}")
                return Result.Ok<TimeZone, Error>(tz)
            }
            matchVal is Result.Ok<*, *> && matchVal.okValue() == null -> {
                val None = matchVal.okValue()
                trace("checked TZ environment variable but found nothing")
            }
            else -> {
                trace("checked TZ environment variable but got error: {_err}")
            }
        }
    }
    when (val matchVal1 = get(db)) {
        null -> {}
        else -> {
            val tz1 = matchVal1
            return Result.Ok<TimeZone, Error>(tz1)
        }
    }
    return Result.Err<TimeZone, Error>(err("failed to find system time zone"))
}

/**
 * Materializes a `TimeZone` from a `TZ` environment variable.
 *
 * Basically, `TZ` is usually just an IANA Time Zone Database name like
 * `TZ = America / NewYork` or `TZ = UTC`. But it can also be a POSIX time zone
 * transition string like `TZ = EST5EDTM3.2.0, M11.1.0` or it can be a file path
 * (absolute or relative) to a TZif file.
 *
 * We try very hard to extract a time zone name from `TZ` and use that to look
 * it up via `TimeZoneDatabase`. But we will fall back to unnamed TZif
 * `TimeZone` if necessary.
 */
public fun getEnvTz(db: TimeZoneDatabase): Result<TimeZone?, Error> {
    // This routine is pretty Unix-y, but there's no reason it can't
    // partially work on Windows. For example, setting TZ=America/NewYork
    // should work totally fine on Windows. I don't see a good reason not to
    // support it anyway.
    val tzenv = varOs("TZ") ?: return Result.Ok<TimeZone?, Error>(null)
    if (tzenv.isEmpty()) {
        return Result.Ok<TimeZone?, Error>(null)
    }
    val tzNameOrPath =
        run {
            val matchVal = PosixTzEnv.parseOsStr(tzenv)
            when {
                matchVal is Result.Err<*, *> -> {
                    trace("failed to parse {tzenv:?} as POSIX TZ rule (attempting to treat it as an IANA time zone): {_err}")
                    when (val tryResult = tzenv.toStr().okOrElse({
                        err("failed to parse {tzenv:?} as a POSIX TZ transition string, or as valid UTF-8 (therefore ignoring TZ environment variable)")
                    })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<TimeZone?, Error>(tryResult.errValue()) }.toString()
                }
                matchVal is Result.Ok<*, *> && matchVal.okValue() is PosixTzEnv.Implementation -> {
                    val okValueVal = matchVal.okValue()
                    val (string) = okValueVal as PosixTzEnv.Implementation
                    string.toString()
                }
                else -> {
                    val okValueVal1 = matchVal.okValue()
                    val (tz) = okValueVal1 as PosixTzEnv.Rule
                    return Result.Ok<TimeZone?, Error>(TimeZone.fromPosixTz(tz))
                }
            }
        }
    // At this point, TZ is set to something that is definitively not a
    // POSIX TZ transition string. Some possible values at this point are:
    //
    // TZ=America/NewYork
    // TZ=:America/NewYork
    // TZ=EST5EDT
    // TZ=:EST5EDT
    // TZ=/usr/share/zoneinfo/America/NewYork
    // TZ=:/usr/share/zoneinfo/America/NewYork
    // TZ=../zoneinfo/America/NewYork
    // TZ=:../zoneinfo/America/NewYork
    //
    // `zoneinfo` is the common thread here. So we look for that first. If we
    // can't find it, then we assume the entire string is a time zone name
    // that we can look up in the system zoneinfo database.
    val needle = "zoneinfo/"
    val rpos = tzNameOrPath.rfind(needle) ?: run {
        trace("could not find {needle:?} in TZ={tz_name_or_path:?}, therefore attempting lookup in {db:?}")
        return run {
            val matchVal1 = db.get(tzNameOrPath)
            when (matchVal1) { is Result.Ok<*, *> -> {
                val tz1 = matchVal1.okValue()
                Result.Ok<TimeZone?, Error>(tz1)
            }; is Result.Err<*, *> -> {
                val err = matchVal1.errValue()
                trace("using TZ={tz_name_or_path:?} as time zone name failed, could not find time zone in zoneinfo database {db:?} (continuing to try and use {tz_name_or_path:?}")
                Result.Ok<TimeZone?, Error>(read(db, tzNameOrPath))
            } }
        }
    }
    // We now try to be a little cute here and extract the IANA time zone name
    // from what we now believe is a file path by taking everything after
    // `zoneinfo /`. Once we have that, we try to look it up in our tzdb.
    val name = tzNameOrPath[rpos + needle.len() until tzNameOrPath.size]
    trace("extracted {name:?} from TZ={tz_name_or_path:?} and assuming it is an IANA time zone name")
    run {
        val matchVal2 = db.get(name)
        when (matchVal2) { is Result.Ok<*, *> -> {
            val tz2 = matchVal2.okValue()
            return Result.Ok<TimeZone?, Error>(tz2)
        }; is Result.Err<*, *> -> {
            val err1 = matchVal2.errValue()
            trace("using {name:?} from TZ={tz_name_or_path:?}, could not find time zone in zoneinfo database {db:?} (continuing to try and use {tz_name_or_path:?})")
        } }
    }
    // At this point, we have tried our hardest but we just cannot seem to
    // extract an IANA time zone name out of the `TZ` environment variable.
    // The only thing left for us to do is treat the value as a file path
    // and read the data as TZif. This will give us time zone data if it works,
    // but without a name.
    return Result.Ok<TimeZone?, Error>(read(db, tzNameOrPath))
}

/**
 * Returns the given file path as TZif data without a time zone name.
 *
 * Normally we require TZif time zones to have a name associated with it.
 * But because there are likely platforms that hardlink /etc/localtime and
 * perhaps have no other way to get a time zone name, we choose to support
 * that use case. Although I cannot actually name such a platform...
 */
public fun readUnnamedTzifFile(path: String): Result<TimeZone, Error> {
    val data = when (val tryResult = read(path).mapErr(Error::io).withContext({ err("failed to read {path:?} as TZif file") })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<TimeZone, Error>(tryResult.errValue()) }
    val tz = when (val tryResult = TimeZone.tzifSystem(data).withContext({ err("found invalid TZif data at {path:?}") })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<TimeZone, Error>(tryResult.errValue()) }
    return Result.Ok<TimeZone, Error>(tz)
}
