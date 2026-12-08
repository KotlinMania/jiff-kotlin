// port-lint: source tz/db/concatenated/disabled.rs
package io.github.kotlinmania.jiff.tz.db.concatenated.disabled

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.tz.db.TimeZoneNameIter
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.rustlang.core.result.Result

public open class Database {
    public open fun clone(): Database = Database()

    public open fun reset() {}

    public open fun get(query: String): TimeZone? = null

    public open fun available(): TimeZoneNameIter = TimeZoneNameIter.empty()

    public open fun isDefinitivelyEmpty(): Boolean = true

    public open fun fmt(f: StringBuilder) {
        f.append("Concatenated(unavailable)")
    }

    public companion object {
        public fun fromEnv(): Database = Database()

        public fun fromPath(path: Path): Result<Database, Error> = Result.Err<Database, Error>(err("system concatenated tzdb unavailable: crate feature `tzdb-concatenated` is disabled, opening tzdb at {path} has therefore failed", path = path.display()))

        public fun none(): Database = Database()
    }
}
