// port-lint: source tz/db/bundled/disabled.rs
package io.github.kotlinmania.jiff.tz.db.bundled.disabled

import io.github.kotlinmania.jiff.tz.db.TimeZoneNameIter
import io.github.kotlinmania.jiff.tz.timezone.TimeZone

public open class Database {
    public open fun clone(): Database = Database()

    public open fun reset() {}

    public open fun get(query: String): TimeZone? = null

    public open fun available(): TimeZoneNameIter = TimeZoneNameIter.empty()

    public open fun isDefinitivelyEmpty(): Boolean = true

    public open fun fmt(f: StringBuilder) {
        f.append("Bundled(unavailable)")
    }

    public companion object {
        public fun new(): Database = Database()
    }
}
