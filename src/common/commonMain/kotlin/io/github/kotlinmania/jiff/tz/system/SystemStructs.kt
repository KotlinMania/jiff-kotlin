package io.github.kotlinmania.jiff.tz.system

import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.cache.Expiration

/**
 * A simple global mutable cache of the most recently created system
 * `TimeZone`.
 *
 * This gets clearer periodically where subsequent calls to `get` must
 * re-create the time zone. This is likely wasted work in the vast majority
 * of cases, but the TTL should ensure it doesn't happen too often.
 *
 * Of course, in those cases where you want it to happen faster, we provide
 * a way to reset this cache and force a re-creation of the time zone.
 */
public open class Cache(
    public var tz: TimeZone?,
    public var expiration: Expiration,
) {
    public companion object {
        /**
         * Create an empty cache. The default state.
         */
        public fun empty(): Cache = Cache(tz = null, expiration = Expiration.expired())
    }
}
