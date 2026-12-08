// port-lint: source tz/db/concatenated/disabled.rs
package io.github.kotlinmania.jiff.tz.db.concatenated.disabled

import io.github.kotlinmania.jiff.tz.db.TimeZoneNameIter
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.rustlang.core.fmt.Error
import io.github.kotlinmania.rustlang.core.result.Result

public open class Database {
    public open fun clone(): Database = Database()

    public open fun reset() {}

    public open fun get(query: String): TimeZone? = null

    public open fun available(): TimeZoneNameIter = TimeZoneNameIter.empty()

    public open fun isDefinitivelyEmpty(): Boolean = true

    public open fun fmt(f: StringBuilder): Result<Unit, Error> = run { f.append("Concatenated(unavailable)"); Result.Ok<Unit, Error>(Unit) }

    public companion object {
        public fun fromEnv(): Database = Database()

        public fun none(): Database = Database()
    }
}
