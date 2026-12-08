// port-lint: source tz/db/bundled/enabled.rs
package io.github.kotlinmania.jiff.tz.db.bundled.enabled

import io.github.kotlinmania.jiff.tz.db.TimeZoneNameIter
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jifftzdbplatform.jifftzdb.get
import io.github.kotlinmania.rustlang.core.fmt.Error
import io.github.kotlinmania.rustlang.core.result.Result

public open class Database {
    public open fun reset() {}

    public open fun get(name: String): TimeZone? {
        // Check for the special `Etc / Unknown` value, which isn't in the
        // IANA time zone database.
        if (name == "Etc/Unknown") {
            return TimeZone.unknown()
        }
        val (canonicalName, tzif) = (lookup(name) ?: return null)
        val tz1 =
            run {
                val matchVal = TimeZone.tzif(canonicalName, tzif)
                when (matchVal) { is Result.Ok -> {
                    val tz = matchVal.okValue()
                    tz
                }; is Result.Err -> {
                    val err = matchVal.errValue()
                    warn("failed to parse TZif data from bundled tzdb for time zone {canonical_name} (this is like a bug, please report it): {_err}")
                    return null
                } }
            }
        return tz1
    }

    public open fun available(): TimeZoneNameIter = TimeZoneNameIter.fromIter(io.github.kotlinmania.jiff.tz.db.bundled.enabled.available())

    public open fun isDefinitivelyEmpty(): Boolean = false

    public open fun fmt(f: StringBuilder): Result<Unit, Error> = run { f.append("Bundled(available)"); Result.Ok<Unit, Error>(Unit) }

    public companion object {
        public fun new(): Database = Database()
    }
}

internal fun available(): Iterator<String> = io.github.kotlinmania.jifftzdbplatform.jifftzdb.available()

internal fun lookup(name: String): Pair<String, List<UByte>>? = get(name)
