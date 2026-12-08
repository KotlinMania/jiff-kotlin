// port-lint: source tz/db/bundled/enabled.rs
package io.github.kotlinmania.jiff.tz.db.bundled.enabled

import io.github.kotlinmania.jiff.tz.db.TimeZoneNameIter
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.utf8.cmpIgnoreAsciiCase
import io.github.kotlinmania.rustlang.core.clone.clone
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.std.sync.nonpoison.rwlock.RwLock

public open class Database {
    public open fun reset() {
        clear()
    }

    public open fun get(name: String): TimeZone? {
        when (val matchVal = get(name)) {
            null -> {}
            else -> {
                val tz = matchVal
                return tz
            }
        }
        // Check for the special `Etc / Unknown` value, which isn't in the
        // IANA time zone database.
        if (name == "Etc/Unknown") {
            return TimeZone.unknown()
        }
        val (canonicalName, tzif) = (lookup(name) ?: return null)
        val tz2 =
            run {
                val matchVal1 = TimeZone.tzif(canonicalName, tzif)
                when (matchVal1) { is Result.Ok<*, *> -> {
                    val tz1 = matchVal1.okValue()
                    tz1
                }; is Result.Err<*, *> -> {
                    val err = matchVal1.errValue()
                    warn("failed to parse TZif data from bundled tzdb for time zone {canonical_name} (this is like a bug, please report it): {_err}")
                    return null
                } }
            }
        Global.add(canonicalName, tz2)
        return tz2
    }

    public open fun available(): TimeZoneNameIter = TimeZoneNameIter.fromIter(available())

    public open fun isDefinitivelyEmpty(): Boolean = false

    public open fun fmt(f: StringBuilder) {
        f.append("Bundled(available)")
    }

    public companion object {
        public fun new(): Database = Database()
    }
}

public fun available(): Any = available()

public fun lookup(name: String): Pair<String, List<UByte>>? = get(name)

public var CACHED_ZONES: RwLock<CachedZones> = RwLock.new(CachedZones(zones = mutableListOf()))

/**
 * Returns a cached time zone for the given name if it exists.
 *
 * If the time zone isn't in the cache, then this returns `None`.
 */
public fun get(name: String): TimeZone? = CACHED_ZONES.read().unwrap().get(name)

/**
 * Associates the given time zone name with the given time zone in this
 * cache.
 *
 * If the given time zone is already cached, then this is a no-op.
 *
 * The only way a time zone can be remove from the cache is if it's
 * overwritten or if the cache is cleared entirely.
 */
public fun add(name: String, tz: TimeZone) {
    val cache = CACHED_ZONES.write().unwrap()
    when (val matchVal = cache.getZoneIndex(name)) {
        is Result.Err<*, *> -> {
            val i = matchVal.errValue()
            cache.zones.insert(i, CachedZone(name = name.toString(), tz = tz.clone()))
        }
        else -> {}
    }
}

/**
 * Clear the entire global cache.
 */
public fun clear() {
    CACHED_ZONES.write().unwrap().clear()
}

public open class CachedZones(
    public var zones: MutableList<CachedZone>,
) {
    public open fun get(query: String): TimeZone? = this.getZoneIndex(query).ok()?.let({ i -> this.zones[i].tz })

    public open fun getZoneIndex(query: String): Result<Int, Int> =
        this.zones.binarySearchBy({ entry ->
            cmpIgnoreAsciiCase(entry.name, query)
        })

    public open fun clear() {
        this.zones.clear()
    }

    public companion object
}

public open class CachedZone(
    public var name: String,
    public var tz: TimeZone,
) {
    public companion object
}
