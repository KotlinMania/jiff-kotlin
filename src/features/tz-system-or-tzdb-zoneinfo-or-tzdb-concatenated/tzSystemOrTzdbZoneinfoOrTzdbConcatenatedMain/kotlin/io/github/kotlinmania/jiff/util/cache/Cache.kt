// port-lint: source util/cache.rs
package io.github.kotlinmania.jiff.util.cache

import io.github.kotlinmania.jiff.monotonicTime
import io.github.kotlinmania.rustlang.core.fmt.Error
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.time.Duration
import io.github.kotlinmania.rustlang.std.time.Instant as MonotonicInstant

/**
 * A little helper for representing expiration time.
 *
 * An overflowing expiration time is treated identically to a time that is
 * always expired.
 *
 * When `None` internally, it implies that the expiration time is at some
 * arbitrary point in the past beyond all possible "time to live" values.
 * i.e., A `None` value invalidates the cache at the next failed lookup.
 */
public open class Expiration(
    public var value: MonotonicInstant?,
) {
    public var field0: MonotonicInstant?
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): Expiration = Expiration(value)

    /**
     * Whether expiration has occurred or not.
     */
    public open fun isExpired(): Boolean {
        return (this.value?.let(closure@{ t ->
            val now = monotonicTime() ?: return@closure true
            now > t
        }) ?: true)
    }

    public open fun fmt(f: StringBuilder): Result<Unit, Error> {
        val instant = this.value ?: return run { f.append("expired"); Result.Ok<Unit, Error>(Unit) }
        val now = monotonicTime() ?: return run { f.append("expired"); Result.Ok<Unit, Error>(Unit) }
        val duration = instant.checkedDurationSince(now) ?: return run { f.append("expired"); Result.Ok<Unit, Error>(Unit) }
        return run { f.append("$duration"); Result.Ok<Unit, Error>(Unit) }
    }

    public companion object {
        /**
         * Returns an expiration time for which `isExpired` returns true after
         * the given duration has elapsed from this instant.
         */
        public fun after(ttl: Duration): Expiration = Expiration(monotonicTime().andThen({ now -> now.checkedAdd(ttl) }))

        /**
         * Returns an expiration time for which `isExpired` always returns true.
         */
        public fun expired(): Expiration = Expiration(null)
    }
}
