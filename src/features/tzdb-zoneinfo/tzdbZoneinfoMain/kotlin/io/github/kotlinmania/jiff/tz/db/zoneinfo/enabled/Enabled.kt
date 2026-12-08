// port-lint: source tz/db/zoneinfo/enabled.rs
package io.github.kotlinmania.jiff.tz.db.zoneinfo.enabled

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.shared.posix.display
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.db.TimeZoneNameIter
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.tz.tzif.isPossiblyTzif
import io.github.kotlinmania.jiff.util.cache.Expiration
import io.github.kotlinmania.jiff.util.fs.lastModifiedFromFile
import io.github.kotlinmania.jiff.util.fs.lastModifiedFromPath
import io.github.kotlinmania.jiff.util.parse.osStrUtf8
import io.github.kotlinmania.jiff.util.utf8.cmpIgnoreAsciiCase
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.alloc.vec.new
import io.github.kotlinmania.rustlang.core.char.methods.toAsciiLowercase
import io.github.kotlinmania.rustlang.core.clone.clone
import io.github.kotlinmania.rustlang.core.cmp.Ordering
import io.github.kotlinmania.rustlang.core.cmp.Ordering.Equal
import io.github.kotlinmania.rustlang.core.cmp.Ordering.Greater
import io.github.kotlinmania.rustlang.core.cmp.Ordering.Less
import io.github.kotlinmania.rustlang.core.cmp.cmp
import io.github.kotlinmania.rustlang.core.mem.drop
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.binarySearchBy
import io.github.kotlinmania.rustlang.core.time.Duration
import io.github.kotlinmania.rustlang.std.env.varOs
import io.github.kotlinmania.rustlang.std.ffi.OsStr
import io.github.kotlinmania.rustlang.std.fs.File
import io.github.kotlinmania.rustlang.std.path.Path
import io.github.kotlinmania.rustlang.std.path.PathBuf
import io.github.kotlinmania.rustlang.std.sync.nonpoison.rwlock.RwLock

public val DEFAULT_TTL: Duration = Duration.new(5L * 60L, 0)

public var ZONEINFO_DIRECTORIES: List<String> = listOf("/usr/share/zoneinfo", "/etc/zoneinfo")

public open class Database internal constructor(
    public var dir: PathBuf?,
    public var names: ZoneInfoNames?,
    zonesCtorArg: RwLock<CachedZones>,
) {
    public var zones: RwLock<CachedZones> = zonesCtorArg
        internal set

    public open fun reset() {
        val zones = this.zones.write()
        when (val matchVal = this.names) {
            null -> {}
            else -> {
                val names = matchVal
                names.reset()
            }
        }
        zones.deref().reset()
    }

    public open fun get(query: String): TimeZone? {
        // We just always assume UTC exists and map it to our special const
        // TimeZone.Utc value.
        if (query == "UTC") {
            return TimeZone.UTC
        }
        // Similarly for the special `Etc / Unknown` value.
        if (query == "Etc/Unknown") {
            return TimeZone.unknown()
        }
        // If we couldn't build any time zone names, then every lookup will
        // fail. So just bail now.
        val names = (this.names ?: return null)
        // The fast path is when the query matches a pre-existing unexpired
        // time zone.
        run {
            val zones = this.zones.read()
            when (val matchVal = zones.get(query)) {
                null -> {}
                else -> {
                    val czone = matchVal
                    if (!czone.isExpired()) {
                        return czone.tz.clone()
                    }
                }
            }
        }
        // At this point, one of three possible cases is true:
        //
        // 1. The given query does not match any time zone in this database.
        // 2. A time zone exists, but isn't cached.
        // 3. A zime exists and is cached, but needs to be revalidated.
        //
        // While (3) is probably the common case since our TTLs are pretty
        // short, both (2) and (3) require write access. Thus we rule out (1)
        // before acquiring a write lock on the entire database. Plus, we'll
        // need the zone info for case (2) and possibly for (3) if cache
        // revalidation fails.
        //
        // I feel kind of bad about all this because it seems to me like there
        // is too much work being done while holding on to the write lock.
        // In particular, it seems like bad juju to do any I/O of any kind
        // while holding any lock at all. I think I could design something
        // that avoids doing I/O while holding a lock, but it seems a lot more
        // complicated. (And what happens if the I/O becomes outdated by the
        // time you acquire the lock?)
        val info = (names.get(query) ?: return null)
        val zones1 = this.zones.write()
        val ttl = (zones1).deref().ttl
        return run {
            val matchVal1 = zones1.deref().getZoneIndex(query)
            when (matchVal1) { is Result.Ok -> {
                val i = matchVal1.okValue()
                val czone1 = ((zones1).deref().zones).get(i)
                if (czone1.revalidate(info, ttl)) {
                    // Metadata on the file didn't change, so we assume the
                    // file hasn't either.
                    return czone1.tz.clone()
                }
                // Revalidation failed. Re-read the TZif data.
                val czone3 =
                    run {
                        val matchVal2 = CachedTimeZone.new(info, (zones1).deref().ttl)
                        when (matchVal2) { is Result.Ok -> {
                            val czone2 = matchVal2.okValue()
                            czone2
                        }; is Result.Err -> {
                            val err = matchVal2.errValue()
                            warn("failed to re-cache time zone from file {}: {_err}", info.inner.full.display())
                            return null
                        } }
                    }
                val tz = czone3.tz.clone()
                ((zones1).deref().zones).set(i, czone3)
                tz
            }; is Result.Err -> {
                val i1 = matchVal1.errValue()
                val czone5 =
                    run {
                        val matchVal3 = CachedTimeZone.new(info, ttl)
                        when (matchVal3) { is Result.Ok -> {
                            val czone4 = matchVal3.okValue()
                            czone4
                        }; is Result.Err -> {
                            val err1 = matchVal3.errValue()
                            warn("failed to cache time zone from file {}: {_err}", info.inner.full.display())
                            return null
                        } }
                    }
                val tz1 = czone5.tz.clone()
                (zones1).deref().zones.insert(i1, czone5)
                tz1
            } }
        }
    }

    public open fun available(): TimeZoneNameIter {
        val names = this.names ?: return TimeZoneNameIter.empty()
        return TimeZoneNameIter.fromIter(ArrayDeque(names.available().asSlice()))
    }

    public open fun isDefinitivelyEmpty(): Boolean = this.names == null

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> {
        f.append("ZoneInfo(")
        when (val matchVal = this.dir) {
            null -> {
                f.append("unavailable")
            }
            else -> {
                val dir = matchVal
                f.append("${dir.display()}")
            }
        }
        return run { f.append(")"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
    }

    public companion object {
        public operator fun invoke(
            dir: PathBuf?,
            names: ZoneInfoNames?,
            zones: RwLock<CachedZones>,
        ): Database = Database(
            dir = dir,
            names = names,
            zonesCtorArg = zones,
        )

        public fun fromEnv(): Database {
            when (val matchVal = varOs(OsStr.new("TZDIR"))) {
                null -> {}
                else -> {
                    val tzdir = matchVal
                    val tzdir1 = PathBuf.from(tzdir)
                    run {
                        val matchVal1 = Database.fromDir(tzdir1)
                        when (matchVal1) { is Result.Ok -> {
                            val db = matchVal1.okValue()
                            return db
                        }; is Result.Err -> {
                            val err = matchVal1.errValue()
                            warn("failed opening TZDIR={}: {_err}", tzdir1.display())
                        } }
                    }
                }
            }
            for (dir in ZONEINFO_DIRECTORIES) {
                val tzdir2 = Path.new(dir)
                run {
                    val matchVal2 = Database.fromDir(tzdir2)
                    when (matchVal2) { is Result.Ok -> {
                        val db1 = matchVal2.okValue()
                        return db1
                    }; is Result.Err -> {
                        val err1 = matchVal2.errValue()
                        trace("failed opening {}: {_err}", tzdir2.display())
                    } }
                }
            }
            return Database.none()
        }

        public fun fromDir(dir: Path): Result<Database, Error> {
            val names: ZoneInfoNames? = when (val tryResult = ZoneInfoNames.new(dir)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Database, Error>(tryResult.errValue()) }
            val zones = RwLock.new(CachedZones.new())
            return Result.Ok<Database, Error>(Database(dir = dir.toPathBuf(), names = names, zones = zones))
        }

        /**
         * Creates a "dummy" zoneinfo database in which all lookups fail.
         */
        public fun none(): Database {
            val dir: PathBuf? = null
            val names: ZoneInfoNames? = null
            val zones = RwLock.new(CachedZones.new())
            return Database(dir = dir, names = names, zones = zones)
        }
    }
}

public open class CachedZones internal constructor(
    zonesCtorArg: Vec<CachedTimeZone, Global>,
    public var ttl: Duration,
) {
    public var zones: Vec<CachedTimeZone, Global> = zonesCtorArg
        internal set

    public open fun get(query: String): CachedTimeZone? = this.getZoneIndex(query).ok()?.let({ i -> this.zones.get(i) })

    public open fun getZoneIndex(query: String): Result<Int, Int> {
        // The common case is that our query matches the time zone name case
        // sensitively, so check for that first. It's a bit cheaper than doing
        // a case insensitive search.
        when (val matchVal = this.zones.binarySearchBy({ zone -> zone.name.original().cmp(query) })) {
            is Result.Ok -> {
                val i = matchVal.okValue()
                return Result.Ok<Int, Int>(i)
            }
            else -> {}
        }
        return this.zones.binarySearchBy({ zone ->
            cmpIgnoreAsciiCase(zone.name.lower(), query)
        })
    }

    public open fun reset() {
        this.zones.clear()
    }

    public companion object {
        public operator fun invoke(
            zones: Vec<CachedTimeZone, Global>,
            ttl: Duration,
        ): CachedZones = CachedZones(
            zonesCtorArg = zones,
            ttl = ttl,
        )

        public val DEFAULT_TTL: Duration = DEFAULT_TTL

        public fun new(): CachedZones = CachedZones(zones = Vec.new<CachedTimeZone>(), ttl = CachedZones.DEFAULT_TTL)
    }
}

public open class CachedTimeZone(
    public var tz: TimeZone,
    public var name: ZoneInfoName,
    public var expiration: Expiration,
    public var lastModified: Timestamp?,
) {
    public open fun clone(): CachedTimeZone = CachedTimeZone(tz, name, expiration, lastModified)

    /**
     * Returns true if this time zone has gone stale and should, at minimum,
     * be revalidated.
     */
    public open fun isExpired(): Boolean = this.expiration.isExpired()

    /**
     * Attempts to revalidate this cached time zone.
     *
     * Upon successful revalidation (that is, the cached time zone is still
     * fresh and okay to use), this returns true. Otherwise, the cached time
     * zone should be considered stale and must be re-created.
     *
     * Note that technically another layer of revalidation could be done.
     * For example, we could keep a checksum of the TZif data, and only
     * consider rebuilding the time zone when the checksum changes. But I
     * think the last modified metadata will in practice be good enough, and
     * parsing a TZif file should be quite fast.
     */
    public open fun revalidate(info: ZoneInfoName, ttl: Duration): Boolean {
        // If we started with no last modified timestamp, then I guess we
        // should always fail revalidation? I suppose a case could be made to
        // do the opposite: always pass revalidation.
        val oldLastModified = this.lastModified ?: run {
            return false
        }
        val newLastModified = lastModifiedFromPath(info.inner.full) ?: run {
            return false
        }
        // We consider any change to invalidate cache.
        if (oldLastModified != newLastModified) {
            return false
        }
        this.expiration = Expiration.after(ttl)
        return true
    }

    public companion object {
        /**
         * Create a new cached time zone.
         *
         * The `info` says which time zone to create and where to find it. The
         * `ttl` says how long the cached time zone should minimally remain fresh
         * for.
         */
        public fun new(info: ZoneInfoName, ttl: Duration): Result<CachedTimeZone, Error> {
            val path = info.inner.full
            val file = when (val tryResult = File.open(path).mapErr({ e -> Error.io(e).path(path) })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<CachedTimeZone, Error>(tryResult.errValue()) }
            val data = Vec.new()
            when (val tryResult = file.readToEnd(data).mapErr({ e -> Error.io(e).path(path) })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<CachedTimeZone, Error>(tryResult.errValue()) }
            val tz = when (val tryResult = TimeZone.tzif(info.inner.original, data).mapErr({ e -> e.path(path) })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<CachedTimeZone, Error>(tryResult.errValue()) }
            val name = info.clone()
            val lastModified = lastModifiedFromFile(path, file)
            val expiration = Expiration.after(ttl)
            return Result.Ok<CachedTimeZone, Error>(CachedTimeZone(tz = tz, name = name, expiration = expiration, lastModified = lastModified))
        }
    }
}

/**
 * A collection of time zone names extracted from a zoneinfo directory.
 *
 * Each time zone name maps to a full path on the file system corresponding
 * to the TZif formatted data file for that time zone.
 *
 * This type is responsible not just for providing the names, but also for
 * updating them periodically.
 */
public open class ZoneInfoNames internal constructor(
    innerCtorArg: RwLock<ZoneInfoNamesInner>,
) {
    public var inner: RwLock<ZoneInfoNamesInner> = innerCtorArg
        internal set

    /**
     * Attempts to find the name entry for the given query using a case
     * insensitive search.
     *
     * If no match is found and the data is stale, then the time zone names
     * are refreshed from the file system before doing another check.
     */
    public open fun get(query: String): ZoneInfoName? {
        run {
            val inner = this.inner.read()
            when (val matchVal = inner.get(query)) {
                null -> {}
                else -> {
                    val zoneInfoName = matchVal
                    return zoneInfoName
                }
            }
            drop(inner)
            // unlock
        }
        val inner1 = this.inner.write()
        inner1.deref().attemptRefresh()
        return inner1.deref().get(query)
    }

    /**
     * Returns all available time zone names after attempting a refresh of
     * the underlying data if it's stale.
     */
    public open fun available(): Vec<RustAllocString, Global> {
        val inner = this.inner.write()
        inner.deref().attemptRefresh()
        return inner.deref().available()
    }

    public open fun reset() {
        this.inner.write().deref().reset()
    }

    public companion object {
        public operator fun invoke(
            inner: RwLock<ZoneInfoNamesInner>,
        ): ZoneInfoNames = ZoneInfoNames(
            innerCtorArg = inner,
        )

        /**
         * The default amount of time to wait before checking for added/removed
         * time zones.
         *
         * Note that this TTL is a necessary but not sufficient criterion to
         * provoke cache invalidation. Namely, since we don't expect the set of
         * possible time zone names to change often, we only invalidate the cache
         * under these circumstances:
         *
         * 1. The TTL or more has passed since the last time the names were
         * attempted to be refreshed (even if it wasn't successful).
         * 2. A name lookup is attempted and it isn't found. This is required
         * because otherwise there isn't much point in refreshing the names.
         *
         * This logic does not deal as well with removals from the underlying time
         * zone database. That in turn is covered by the TTL on constructing the
         * `TimeZone` values themselves.
         *
         * We could just use the second criterion on its own, but we require the
         * TTL to expire out of "good sense." Namely, if there is something borked
         * in the environment, the TTL will prevent doing a full scan of the
         * zoneinfo directory for every missed time zone lookup.
         */
        public val DEFAULT_TTL: Duration = DEFAULT_TTL

        /**
         * Create a new collection of names from the zoneinfo database directory
         * given.
         *
         * If no names of time zones with corresponding TZif data files could be
         * found in the given directory, then an error is returned.
         */
        public fun new(dir: Path): Result<ZoneInfoNames, Error> {
            val names = when (val tryResult = walk(dir)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneInfoNames, Error>(tryResult.errValue()) }
            val dir1 = dir.toPathBuf()
            val ttl = ZoneInfoNames.DEFAULT_TTL
            val expiration = Expiration.after(ttl)
            val inner = ZoneInfoNamesInner(dir = dir1, names = names, ttl = ttl, expiration = expiration)
            return Result.Ok<ZoneInfoNames, Error>(ZoneInfoNames(inner = RwLock.new(inner)))
        }
    }
}

public open class ZoneInfoNamesInner internal constructor(
    /**
     * The directory from which we collected time zone names.
     */
    public var dir: PathBuf,
    namesCtorArg: Vec<ZoneInfoName, Global>,
    /**
     * The expiration time of this cached value.
     *
     * Note that this is a necessary but not sufficient criterion for
     * invalidating the cached value.
     */
    public var ttl: Duration,
    /**
     * The time at which the data in `names` becomes stale.
     */
    public var expiration: Expiration,
) {
    /**
     * All available names from the `zoneinfo` directory.
     *
     * Each name corresponds to the suffix of a file path
     * starting with `dir`. For example, `America / NewYork` in
     * `/ usr / share / zoneinfo / America / NewYork`. Each name also has a normalized
     * lowercase version of the name for easy case insensitive lookup.
     */
    public var names: Vec<ZoneInfoName, Global> = namesCtorArg
        internal set

    /**
     * Attempts to find the name entry for the given query using a case
     * insensitive search.
     *
     * `None` is returned if one isn't found.
     */
    public open fun get(query: String): ZoneInfoName? =
        this.names.binarySearchBy({ n ->
            cmpIgnoreAsciiCase(n.inner.lower, query)
        }).ok()?.let({ i -> this.names.get(i).clone() })

    /**
     * Returns all available time zone names.
     */
    public open fun available(): Vec<RustAllocString, Global> = Vec.from(this.names.map({ n -> n.inner.original.clone() }).toList())

    /**
     * Attempts a refresh, but only follows through if the TTL has been
     * exceeded.
     *
     * The caller must ensure that the other cache invalidation criteria
     * have been upheld. For example, this should only be called for a missed
     * zone name lookup.
     */
    public open fun attemptRefresh() {
        if (this.expiration.isExpired()) {
            this.refresh()
        }
    }

    /**
     * Forcefully refreshes the cached names with possibly new data from disk.
     * If an error occurs when fetching the names, then no names are updated
     * (but the `expiresAt` is updated). This will also emit a warning log on
     * failure.
     */
    public open fun refresh() {
        // PERF: Should we try to move this `walk` call to run outside of a
        // lock? It probably happens pretty rarely, so it might not matter.
        val result = walk(this.dir)
        this.expiration = Expiration.after(this.ttl)
        when (result) { is Result.Ok -> {
            val names = result.okValue()
            this.names = names
        }; is Result.Err -> {
            val err = result.errValue()
            warn("failed to refresh zoneinfo time zone name cache for {}: {_err}", this.dir.display())
        } }
    }

    /**
     * Resets the state such that the next lookup is guaranteed to force a
     * cache refresh, and that it is impossible for any data to be stale.
     */
    public open fun reset() {
        // This will force the next lookup to fail.
        this.names.clear()
        // And this will force the next failed lookup to result in a refresh.
        this.expiration = Expiration.expired()
    }

    public companion object {
        public operator fun invoke(
            dir: PathBuf,
            names: Vec<ZoneInfoName, Global>,
            ttl: Duration,
            expiration: Expiration,
        ): ZoneInfoNamesInner = ZoneInfoNamesInner(
            dir = dir,
            namesCtorArg = names,
            ttl = ttl,
            expiration = expiration,
        )
    }
}

/**
 * A single TZif entry in a zoneinfo database directory.
 */
public open class ZoneInfoName(
    public var inner: ZoneInfoNameInner,
) {
    public open fun clone(): ZoneInfoName = ZoneInfoName(inner)

    /**
     * Returns the original name of this time zone.
     */
    public open fun original(): String = this.inner.original.asStr()

    /**
     * Returns the lowercase name of this time zone.
     */
    public open fun lower(): String = this.inner.lower.asStr()

    public open fun eq(rhs: ZoneInfoName): Boolean = this.inner.lower == rhs.inner.lower

    public open fun cmp(rhs: ZoneInfoName): Ordering = this.inner.lower.cmp(rhs.inner.lower)

    public open fun partialCmp(rhs: ZoneInfoName): Ordering? = this.cmp(rhs)

    public override fun hashCode(): Int {
        var state = 0
        state = 31 * state + (this.inner.lower).hashCode()
        return state
    }

    public open operator fun compareTo(other: ZoneInfoName): Int = when (this.cmp(other)) { Ordering.Less -> -1; Ordering.Greater -> 1; Ordering.Equal -> 0 }

    public companion object {
        /**
         * Create a new time zone info name.
         *
         * `base` should corresponding to the zoneinfo directory from which the
         * suffix `timeZoneName` path was returned.
         */
        public fun new(base: Path, timeZoneName: Path): Result<ZoneInfoName, Error> {
            val full = base.join(timeZoneName)
            val original = when (val tryResult = osStrUtf8(timeZoneName.asOsStr()).mapErr({ err -> err.path(base) })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneInfoName, Error>(tryResult.errValue()) }
            val lower = original.toAsciiLowercase()
            val inner = ZoneInfoNameInner(full = full, original = RustAllocString.from(original), lower = lower)
            return Result.Ok<ZoneInfoName, Error>(ZoneInfoName(inner = inner))
        }
    }
}

public open class ZoneInfoNameInner(
    /**
     * A file path resolvable to the corresponding file relative to the
     * working directory of this program.
     *
     * Should we canonicalize this to a absolute path? I guess in practice it
     * is an absolute path in most cases.
     */
    public var full: PathBuf,
    /**
     * The original name of this time zone taken from the file path with
     * no additional changes.
     */
    public var original: RustAllocString,
    /**
     * The lowercase version of `original`. This is how we determine name
     * equality.
     */
    public var lower: RustAllocString,
) {
    public open fun clone(): ZoneInfoNameInner = ZoneInfoNameInner(full, original, lower)

    public companion object
}

/**
 * Recursively walks the given directory and returns the names of all time
 * zones found.
 *
 * This is guaranteed to return either one or more time zone names OR an
 * error. That is, `Ok(listOf())` is an impossible result.
 *
 * This will attempt to collect as many names as possible, even if some I/O
 * operations fail.
 *
 * The names returned are sorted in lexicographic order according to the
 * lowercase form of each name.
 */
internal fun walk(start: Path): Result<Vec<ZoneInfoName, Global>, Error> {
    var firstErr: Error? = null
    var seterr =
        { path: Path, err: Error ->
            if (firstErr == null) {
                firstErr = err.path(path)
            }
        }
    val names = Vec.new<ZoneInfoName>()
    val stack = Vec.from(listOf(start.toPathBuf()))
    while (true) {
        val matchVal = stack.pop()
        if (matchVal == null) break
        val dir = matchVal
        val readdir1 =
            run {
                val matchVal1 = dir.readDir()
                when (matchVal1) { is Result.Ok -> {
                    val readdir = matchVal1.okValue()
                    readdir
                }; is Result.Err -> {
                    val err = matchVal1.errValue()
                    trace("error when reading {} as a directory: {err}", dir.display())
                    seterr(dir, Error.io(err))
                    continue
                } }
            }
        for (result in readdir1) {
            val dent1 =
                when (result) { is Result.Ok -> {
                    val dent = result.okValue()
                    dent
                }; is Result.Err -> {
                    val err1 = result.errValue()
                    trace("error when reading directory entry from {}: {err}", dir.display())
                    seterr(dir, Error.io(err1))
                    continue
                } }
            val fileType1 =
                run {
                    val matchVal2 = dent1.fileType()
                    when (matchVal2) { is Result.Ok -> {
                        val fileType = matchVal2.okValue()
                        fileType
                    }; is Result.Err -> {
                        val err2 = matchVal2.errValue()
                        val path = dent1.path()
                        trace("error when reading file type from {}: {err}", path.display())
                        seterr(path, Error.io(err2))
                        continue
                    } }
                }
            val path1 = dent1.path()
            if (fileType1.isDir()) {
                stack.push(path1)
                continue
            }
            // We assume symlinks are files, although this may not be
            // appropriate. If we need to also handle the case when they're
            // directories, then we'll need to add symlink loop detection.
            //
            // Otherwise, at this point, we peek at the first few bytes of a
            // file to do a low false positive and never false negative check
            // for a TZif file.
            var f1 =
                run {
                    val matchVal3 = File.open(path1)
                    when (matchVal3) { is Result.Ok -> {
                        val f = matchVal3.okValue()
                        f
                    }; is Result.Err -> {
                        val err3 = matchVal3.errValue()
                        trace("failed to open {}: {err}", path1.display())
                        seterr(path1, Error.io(err3))
                        continue
                    } }
                }
            val buf = MutableList(4) { 0 }
            when (val matchVal4 = f1.readExact(buf)) {
                is Result.Err -> {
                    val err4 = matchVal4.errValue()
                    seterr(path1, Error.io(err4))
                    continue
                }
                else -> {}
            }
            if (!isPossiblyTzif(buf)) {
                continue
            }
            val timeZoneName1 =
                run {
                    val matchVal5 = path1.takeIf { it.startsWith(start) }?.removePrefix(start)
                    when (matchVal5) { is Result.Ok -> {
                        val timeZoneName = matchVal5.okValue()
                        timeZoneName
                    }; is Result.Err -> {
                        val err5 = matchVal5.errValue()
                        trace("failed to extract time zone name from {} using {} as a base: {err}", path1.display(), start.display())
                        seterr(path1, Error.adhoc(err5))
                        continue
                    } }
                }
            val zoneInfoName1 =
                run {
                    val matchVal6 = ZoneInfoName.new(start, timeZoneName1)
                    when (matchVal6) { is Result.Ok -> {
                        val zoneInfoName = matchVal6.okValue()
                        zoneInfoName
                    }; is Result.Err -> {
                        val err6 = matchVal6.errValue()
                        seterr(path1, err6)
                        continue
                    } }
                }
            names.push(zoneInfoName1)
        }
    }
    return if (names.isEmpty()) {
        val err7 = (firstErr.also { firstErr = null } ?: err("{}: no TZif files", start.display()))
        err(err7)
    } else {
        // If we found at least one valid name, then we declare success and
        // drop any error we might have found. They do all get logged above
        // though.
        names.sort()
        Result.Ok<Vec<ZoneInfoName, Global>, Error>(names)
    }
}
