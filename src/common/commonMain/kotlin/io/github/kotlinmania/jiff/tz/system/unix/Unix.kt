// port-lint: source tz/system/unix.rs
package io.github.kotlinmania.jiff.tz.system.unix

import io.github.kotlinmania.jiff.tz.db.TimeZoneDatabase
import io.github.kotlinmania.jiff.tz.system.readUnnamedTzifFile
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.rustlang.core.mem.get
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len

public var UNIX_LOCALTIME_PATH: String = "/etc/localtime"

/**
 * Attempts to find the default "system" time zone.
 *
 * In the happy path, this looks at `/ etc / localtime`, assumes it is a
 * symlink to something in `/ usr / share / zoneinfo` and extracts out the IANA
 * time zone name. From there, it looks up that time zone name in the given
 * time zone database.
 *
 * When `/ etc / localtime` isn't a symlink, or if the time zone couldn't be
 * found in the given time zone database, then `/ etc / localtime` is read
 * directly as a TZif data file describing a time zone. The reason why we
 * try to avoid this is because a TZif data file does not contain the time
 * zone name. And we *really* want the time zone name as it is the only
 * standardized way to roundtrip a datetime in a particular time zone.
 */
public fun get(db: TimeZoneDatabase): TimeZone? = read(db, UNIX_LOCALTIME_PATH)

/**
 * Given a path to a system default TZif file, return its corresponding
 * time zone.
 *
 * In Unix, we attempt to read it as a symlink and extract an IANA time zone
 * identifier. If that ID exists in the tzdb, we return that. Otherwise, we
 * read the TZif file as an unnamed time zone.
 */
public fun read(db: TimeZoneDatabase, path: String): TimeZone? {
    when (val matchVal = readLinkToZoneinfo(db, path)) {
        null -> {}
        else -> {
            val tz = matchVal
            return tz
        }
    }
    trace("failed to find time zone name using Unix-specific heuristics, attempting to read {UNIX_LOCALTIME_PATH} as unnamed time zone")
    return run {
        val matchVal1 = readUnnamedTzifFile(path)
        when (matchVal1) { is Result.Ok<*, *> -> {
            val tz1 = matchVal1.okValue()
            tz1
        }; is Result.Err<*, *> -> {
            val err = matchVal1.errValue()
            trace("failed to read {path} as unnamed time zone: {_err}")
            null
        } }
    }
}

/**
 * Attempt to determine the time zone name from the symlink path given.
 *
 * If the path isn't a symlink or if its target wasn't recognized as
 * pointing into a known zoneinfo database, then this returns `None` (and
 * emits some log messages).
 */
public fun readLinkToZoneinfo(db: TimeZoneDatabase, path: String): TimeZone? {
    val target1 =
        run {
            val matchVal = readLink(path)
            when (matchVal) { is Result.Ok<*, *> -> {
                val target = matchVal.okValue()
                target
            }; is Result.Err<*, *> -> {
                val err = matchVal.errValue()
                trace("failed to read {path} as symbolic link: {_err}")
                return null
            } }
        }
    val target2 = target1.toStr() ?: run {
        trace("symlink target {target:?} for {path:?} is not valid UTF-8")
        return null
    }
    val needle = "zoneinfo/"
    val rpos = target2.rfind(needle) ?: run {
        trace("could not find {needle:?} in symlink target {target:?} for path {path:?}, so could not determine time zone name from symlink")
        return null
    }
    val name = target2[rpos + needle.len() until target2.size]
    trace("extracted {name:?} from symlink target {target:?} for path {path:?} and assuming it is an IANA time zone name")
    val tz1 =
        run {
            val matchVal1 = db.get(name)
            when (matchVal1) { is Result.Ok<*, *> -> {
                val tz = matchVal1.okValue()
                tz
            }; is Result.Err<*, *> -> {
                val err1 = matchVal1.errValue()
                trace("using {name:?} symlink target {target:?} for path {path:?} as time zone name, but failed to find time zone with that name in zoneinfo database {db:?}")
                return null
            } }
        }
    return tz1
}
