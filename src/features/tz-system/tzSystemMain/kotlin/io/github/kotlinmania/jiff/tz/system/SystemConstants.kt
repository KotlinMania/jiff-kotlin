package io.github.kotlinmania.jiff.tz.system

import io.github.kotlinmania.rustlang.core.time.Duration
import io.github.kotlinmania.rustlang.std.sync.nonpoison.rwlock.RwLock

/**
 * The duration of time that a cached time zone should be considered valid.
 */
public var TTL: Duration = Duration.new(5L * 60L, 0)

/**
 * A cached time zone.
 *
 * When there's a cached time zone that hasn't expired, then we return what's
 * in the cache. This is because determining the time zone can be mildly
 * expensive. For example, doing syscalls and potentially parsing TZif data.
 *
 * We could use a `threadLocal` for this instead which may perhaps be
 * faster.
 *
 * Note that our cache here is somewhat simplistic because we lean on the
 * fact that: 1) in the vast majority of cases, our platform specific code is
 * limited to finding a time zone name, and 2) looking up a time zone name in
 * `TimeZoneDatabase` has its own cache. The main cases this doesn't really
 * cover are when we can't find a time zone name. In which case, we might be
 * re-parsing POSIX TZ strings or TZif data unnecessarily. But it's not clear
 * this matters much. It might matter more if we shrink our TTL though.
 */
public var CACHE: RwLock<Cache> = RwLock.new(Cache.empty())
