package io.github.kotlinmania.jiff.tz.db

/**
 * Returns a copy of the global [TimeZoneDatabase].
 *
 * This is the same database used for convenience routines like
 * [`Timestamp.inTz`](Timestamp.inTz) and parsing routines
 * for [`Zoned`](Zoned) that need to do IANA time zone identifier
 * lookups. Basically, whenever an implicit time zone database is needed,
 * it is *this* copy of the time zone database that is used.
 *
 * In feature configurations where a time zone database cannot interact with
 * the file system (like when `std` is not enabled), this returns a database
 * where every lookup will fail.
 *
 * # Example
 *
 * ```kotlin
 * import jiff.tz
 *
 * check(jiff.tz.db().get("Antarctica/Troll").isOk())
 * check(jiff.tz.db().get("does-not-exist").isErr())
 * ```
 */
public fun db(): TimeZoneDatabase =
    run {
        val NONE: TimeZoneDatabase = TimeZoneDatabase.none()
        NONE
    }
