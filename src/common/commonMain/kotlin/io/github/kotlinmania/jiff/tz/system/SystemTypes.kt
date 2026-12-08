package io.github.kotlinmania.jiff.tz.system

import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.tz.db.TimeZoneDatabase
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.rustlang.core.result.Result

public fun get(db: TimeZoneDatabase): TimeZone? {
    warn("getting system time zone on this platform is unsupported")
    return null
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
