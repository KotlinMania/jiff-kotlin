// port-lint: source tz/db/concatenated/enabled.rs
package io.github.kotlinmania.jiff.tz.db.concatenated.enabled

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.shared.util.arraystr.ArrayStr
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.concatenated.ConcatenatedTzif
import io.github.kotlinmania.jiff.tz.concatenated.readExactAt
import io.github.kotlinmania.jiff.tz.db.TimeZoneNameIter
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.tz.tzif.name
import io.github.kotlinmania.jiff.util.cache.Expiration
import io.github.kotlinmania.jiff.util.fs.lastModifiedFromFile
import io.github.kotlinmania.jiff.util.fs.lastModifiedFromPath
import io.github.kotlinmania.jiff.util.utf8.cmpIgnoreAsciiCase
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.ffi.cstr.toStringLossy
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.alloc.vec.new
import io.github.kotlinmania.rustlang.core.clone.clone
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.binarySearchBy
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.core.time.Duration
import io.github.kotlinmania.rustlang.std.env.varOs
import io.github.kotlinmania.rustlang.std.ffi.OsString
import io.github.kotlinmania.rustlang.std.fs.File
import io.github.kotlinmania.rustlang.std.path.Path
import io.github.kotlinmania.rustlang.std.path.PathBuf
import io.github.kotlinmania.rustlang.std.sync.nonpoison.rwlock.RwLock

public val DEFAULT_TTL: Duration = Duration.new(5L * 60L, 0)

/**
 * The places to look for a concatenated `tzdata` file.
 */
public var TZDATA_LOCATIONS: List<TzdataLocation> = listOf(TzdataLocation.Env(name = "ANDROID_ROOT", default = "/system", suffix = "usr/share/zoneinfo/tzdata"), TzdataLocation.Env(name = "ANDROID_DATA", default = "/data/misc", suffix = "zoneinfo/current/tzdata"))

public open class Database internal constructor(
    public var path: PathBuf?,
    public var names: Names?,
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
        val path = (this.path ?: return null)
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
        val zones1 = this.zones.write()
        val ttl = (zones1).deref().ttl
        return run {
            val matchVal1 = zones1.deref().getZoneIndex(query)
            when (matchVal1) { is Result.Ok -> {
                val i = matchVal1.okValue()
                val czone1 = ((zones1).deref().zones).get(i)
                if (czone1.revalidate(path, ttl)) {
                    // Metadata on the file didn't change, so we assume the
                    // file hasn't either.
                    return czone1.tz.clone()
                }
                // Revalidation failed. Re-read the TZif data.
                val (scratch1, scratch2) = zones1.deref().scratch()
                val czone3 =
                    run {
                        val matchVal2 = CachedTimeZone.new(path, query, ttl, scratch1, scratch2)
                        when {
                            matchVal2 is Result.Ok && matchVal2.okValue() != null -> {
                                val okValueVal = matchVal2.okValue()!!
                                val czone2 = okValueVal
                                czone2
                            }
                            matchVal2 is Result.Ok && matchVal2.okValue() == null -> { return null }
                            matchVal2 is Result.Err -> {
                                val err = matchVal2.errValue()
                                warn("failed to re-cache time zone {query} from {path}: {_err}", path = path.display())
                                return null
                            }
                            else -> error("unreachable")
                        }
                    }
                val tz = czone3.tz.clone()
                ((zones1).deref().zones).set(i, czone3)
                tz
            }; is Result.Err -> {
                val i1 = matchVal1.errValue()
                val (scratch11, scratch21) = zones1.deref().scratch()
                val czone5 =
                    run {
                        val matchVal3 = CachedTimeZone.new(path, query, ttl, scratch11, scratch21)
                        when {
                            matchVal3 is Result.Ok && matchVal3.okValue() != null -> {
                                val okValueVal1 = matchVal3.okValue()!!
                                val czone4 = okValueVal1
                                czone4
                            }
                            matchVal3 is Result.Ok && matchVal3.okValue() == null -> { return null }
                            matchVal3 is Result.Err -> {
                                val err1 = matchVal3.errValue()
                                warn("failed to cache time zone {query} from {path}: {_err}", path = path.display())
                                return null
                            }
                            else -> error("unreachable")
                        }
                    }
                val tz1 = czone5.tz.clone()
                (zones1).deref().zones.insert(i1, czone5)
                tz1
            } }
        }
    }

    public open fun available(): TimeZoneNameIter {
        val path = this.path ?: return TimeZoneNameIter.empty()
        val names = this.names ?: return TimeZoneNameIter.empty()
        return TimeZoneNameIter.fromIter(ArrayDeque(names.available(path).asSlice()))
    }

    public open fun isDefinitivelyEmpty(): Boolean = this.names == null

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> {
        f.append("Concatenated(")
        when (val matchVal = this.path) {
            null -> {
                f.append("unavailable")
            }
            else -> {
                val path = matchVal
                f.append("${path.display()}")
            }
        }
        return run { f.append(")"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
    }

    public companion object {
        public operator fun invoke(
            path: PathBuf?,
            names: Names?,
            zones: RwLock<CachedZones>,
        ): Database = Database(
            path = path,
            names = names,
            zonesCtorArg = zones,
        )

        public fun fromEnv(): Database {
            val attempted = Vec.new()
            for (loc in TZDATA_LOCATIONS) {
                val path = loc.toPathBuf()
                run {
                    val matchVal = Database.fromPath(path)
                    when (matchVal) { is Result.Ok -> {
                        val db = matchVal.okValue()
                        return db
                    }; is Result.Err -> {
                        val err = matchVal.errValue()
                        trace("failed opening {}: {_err}", path.display())
                    } }
                }
                attempted.push(path.toStringLossy().intoOwned())
            }
            return Database.none()
        }

        public fun fromPath(path: Path): Result<Database, Error> {
            val names: Names? = when (val tryResult = Names.new(path)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Database, Error>(tryResult.errValue()) }
            val zones = RwLock.new(CachedZones.new())
            return Result.Ok<Database, Error>(Database(path = path.toPathBuf(), names = names, zones = zones))
        }

        /**
         * Creates a "dummy" zoneinfo database in which all lookups fail.
         */
        public fun none(): Database {
            val path: PathBuf? = null
            val names: Names? = null
            val zones = RwLock.new(CachedZones.new())
            return Database(path = path, names = names, zones = zones)
        }
    }
}

public open class CachedZones internal constructor(
    zonesCtorArg: Vec<CachedTimeZone, Global>,
    public var ttl: Duration,
    scratch1CtorArg: Vec<UByte, Global>,
    scratch2CtorArg: Vec<UByte, Global>,
) {
    public var zones: Vec<CachedTimeZone, Global> = zonesCtorArg
        internal set

    public var scratch1: Vec<UByte, Global> = scratch1CtorArg
        internal set

    public var scratch2: Vec<UByte, Global> = scratch2CtorArg
        internal set

    public open fun get(query: String): CachedTimeZone? = this.getZoneIndex(query).ok()?.let({ i -> this.zones.get(i) })

    public open fun getZoneIndex(query: String): Result<Int, Int> =
        this.zones.binarySearchBy({ zone ->
            cmpIgnoreAsciiCase(zone.name(), query)
        })

    public open fun reset() {
        this.zones.clear()
    }

    public open fun scratch(): Pair<Vec<UByte, Global>, Vec<UByte, Global>> = Pair(this.scratch1, this.scratch2)

    public companion object {
        public operator fun invoke(
            zones: Vec<CachedTimeZone, Global>,
            ttl: Duration,
            scratch1: Vec<UByte, Global>,
            scratch2: Vec<UByte, Global>,
        ): CachedZones = CachedZones(
            zonesCtorArg = zones,
            ttl = ttl,
            scratch1CtorArg = scratch1,
            scratch2CtorArg = scratch2,
        )

        public val DEFAULT_TTL: Duration = DEFAULT_TTL

        public fun new(): CachedZones = CachedZones(zones = Vec.new<CachedTimeZone>(), ttl = CachedZones.DEFAULT_TTL, scratch1 = Vec.new<UByte>(), scratch2 = Vec.new<UByte>())
    }
}

public open class CachedTimeZone(
    public var tz: TimeZone,
    public var expiration: Expiration,
    public var lastModified: Timestamp?,
) {
    public open fun clone(): CachedTimeZone = CachedTimeZone(tz, expiration, lastModified)

    /**
     * Returns true if this time zone has gone stale and should, at minimum,
     * be revalidated.
     */
    public open fun isExpired(): Boolean = this.expiration.isExpired()

    /**
     * Returns the IANA time zone identifier of this cached time zone.
     */
    public open fun name(): String {
        // OK because `ConcatenatedTzif` guarantees all `TimeZone` values it
        // returns have an IANA name.
        return this.tz.ianaName()!!
    }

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
     * parsing TZif data should be quite fast.
     *
     * `path` should be a concatenated `tzdata` file.
     */
    public open fun revalidate(path: Path, ttl: Duration): Boolean {
        // If we started with no last modified timestamp, then I guess we
        // should always fail revalidation? I suppose a case could be made to
        // do the opposite: always pass revalidation.
        val oldLastModified = this.lastModified ?: run {
            return false
        }
        val newLastModified = lastModifiedFromPath(path) ?: run {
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
         * `path` should be a concatenated `tzdata` file. `query` is the IANA time
         * zone identifier we're looing for. The `ttl` says how long
         * the cached time zone should minimally remain fresh for.
         *
         * The `scratch1` and `scratch2` given are used to help amortize
         * allocation when deserializing TZif data from the concatenated `tzdata`
         * file.
         *
         * If no such time zone exists and no other error occurred, then
         * `Ok(None)` is returned.
         */
        public fun new(path: Path, query: String, ttl: Duration, scratch1: Vec<UByte, Global>, scratch2: Vec<UByte, Global>): Result<CachedTimeZone?, Error> {
            val file = when (val tryResult = File.open(path).mapErr({ e -> Error.io(e).path(path) })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<CachedTimeZone?, Error>(tryResult.errValue()) }
            val db = when (val tryResult = ConcatenatedTzif.open(file, { wArg0, wArg1, wArg2 -> wArg0.readExactAt(wArg1, wArg2) })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<CachedTimeZone?, Error>(tryResult.errValue()) }
            val tz = when (val tryResult = db.get(query, scratch1, scratch2)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<CachedTimeZone?, Error>(tryResult.errValue()) } ?: return Result.Ok<CachedTimeZone?, Error>(null)
            val lastModified = lastModifiedFromFile(path, file)
            val expiration = Expiration.after(ttl)
            return Result.Ok<CachedTimeZone?, Error>(CachedTimeZone(tz = tz, expiration = expiration, lastModified = lastModified))
        }
    }
}

/**
 * A collection of time zone names extracted from a concatenated tzdata file.
 *
 * This type is responsible not just for providing the names, but also for
 * updating them periodically.
 *
 * Every name _should_ correspond to an entry in the data block of the
 * corresponding `tzdata` file, but we generally don't take advantage of this.
 * The reason is that the file could theoretically change. Between when we
 * extract the names and when we do a TZif lookup later. This is all perfectly
 * manageable, but it should only be done if there's a benchmark demanding
 * more effort be spent here. As it stands, we do have a rudimentary caching
 * mechanism, so not all time zone lookups go through this slower path. (This
 * is also why `Names` has no lookup routine. There's just a routine to return
 * all names.)
 */
public open class Names internal constructor(
    innerCtorArg: RwLock<NamesInner>,
) {
    public var inner: RwLock<NamesInner> = innerCtorArg
        internal set

    /**
     * Returns all available time zone names after attempting a refresh of
     * the underlying data if it's stale.
     */
    public open fun available(path: Path): Vec<RustAllocString, Global> {
        val inner = this.inner.write()
        inner.deref().attemptRefresh(path)
        return inner.deref().available()
    }

    public open fun reset() {
        this.inner.write().deref().reset()
    }

    public companion object {
        public operator fun invoke(
            inner: RwLock<NamesInner>,
        ): Names = Names(
            innerCtorArg = inner,
        )

        /**
         * See commnents in `tz / db / zoneinfo / enabled.rs` about this. We just copied
         * it from there.
         */
        public val DEFAULT_TTL: Duration = DEFAULT_TTL

        /**
         * Create a new collection of names from the concatenated `tzdata` file
         * path given.
         *
         * If no names of time zones could be found in the given directory, then
         * an error is returned.
         */
        public fun new(path: Path): Result<Names, Error> {
            val path1 = path.toPathBuf()
            val scratch = Vec.new<UByte>()
            val (names, version) = when (val tryResult = readNamesAndVersion(path1, scratch)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Names, Error>(tryResult.errValue()) }
            val ttl = Names.DEFAULT_TTL
            val expiration = Expiration.after(ttl)
            val inner = NamesInner(names = names, version = version, scratch = scratch, ttl = ttl, expiration = expiration)
            return Result.Ok<Names, Error>(Names(inner = RwLock.new(inner)))
        }
    }
}

public open class NamesInner internal constructor(
    namesCtorArg: Vec<String, Global>,
    /**
     * The version string read from the `tzdata` file.
     */
    public var version: ArrayStr,
    scratchCtorArg: Vec<UByte, Global>,
    /**
     * The expiration time of these cached names.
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
     * All available names from the `tzdata` file.
     */
    public var names: Vec<String, Global> = namesCtorArg
        internal set

    /**
     * Scratch space used to help amortize allocation when extracting names
     * from a `tzdata` file.
     */
    public var scratch: Vec<UByte, Global> = scratchCtorArg
        internal set

    /**
     * Returns all available time zone names.
     */
    public open fun available(): Vec<RustAllocString, Global> = Vec.from(this.names.map({ name -> RustAllocString.from(name) }).toList())

    /**
     * Attempts a refresh, but only follows through if the TTL has been
     * exceeded.
     *
     * The caller must ensure that the other cache invalidation criteria
     * have been upheld. For example, this should only be called for a missed
     * zone name lookup.
     */
    public open fun attemptRefresh(path: Path) {
        if (this.expiration.isExpired()) {
            this.refresh(path)
        }
    }

    /**
     * Forcefully refreshes the cached names with possibly new data from disk.
     * If an error occurs when fetching the names, then no names are updated
     * (but the `expiresAt` is updated). This will also emit a warning log on
     * failure.
     */
    public open fun refresh(path: Path) {
        // PERF: Should we try to move this tzdb handling to run outside of a
        // lock? It probably happens pretty rarely, so it might not matter.
        val result = readNamesAndVersion(path, this.scratch)
        this.expiration = Expiration.after(this.ttl)
        when (result) { is Result.Ok -> {
            val okVal = result.okValue()
            val names = okVal.first
            val version = okVal.second
            trace("refreshed concatenated tzdata at {path} with version {version} and {len} IANA time zone identifiers", path = path.display(), len = names.len())
            this.names = names
            this.version = version
        }; is Result.Err -> {
            val err = result.errValue()
            warn("failed to refresh concatenated time zone name cache for {path}: {_err}", path = path.display())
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
            names: Vec<String, Global>,
            version: ArrayStr,
            scratch: Vec<UByte, Global>,
            ttl: Duration,
            expiration: Expiration,
        ): NamesInner = NamesInner(
            namesCtorArg = names,
            version = version,
            scratchCtorArg = scratch,
            ttl = ttl,
            expiration = expiration,
        )
    }
}

/**
 * A type representing how to find a `tzdata` file.
 *
 * This currently only supports an Android-centric lookup via env vars, but if
 * we wanted to check a fixed path like we do for `ZoneInfo`, then adding a
 * `Fixed` variant here would be appropriate.
 */
public sealed class TzdataLocation {
    public data class Env(public var name: String, public var default: String, public var suffix: String) : TzdataLocation()

    /**
     * Converts this location to an actual path, which might involve an
     * environment variable lookup.
     */
    public open fun toPathBuf(): PathBuf =
        when (this) {
            is TzdataLocation.Env -> {
                val name = this.name
                val default = this.default
                val suffix = this.suffix
                val variable = (varOs(name) ?: OsString.from(default))
                val prefix = PathBuf.from(variable)
                prefix.join(suffix)
            }
        }
}

/**
 * Reads only the IANA time zone identifiers from the given path (and the
 * version of the database).
 *
 * The `scratch` given is used to help amortize allocation when deserializing
 * names from the concatenated `tzdata` file.
 *
 * This returns an error if reading was successful but no names were found.
 */
internal fun readNamesAndVersion(path: Path, scratch: Vec<UByte, Global>): Result<Pair<Vec<String, Global>, ArrayStr>, Error> {
    val file = when (val tryResult = File.open(path).mapErr({ e -> Error.io(e).path(path) })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Pair<Vec<String, Global>, ArrayStr>, Error>(tryResult.errValue()) }
    val db = when (val tryResult = ConcatenatedTzif.open(file, { wArg0, wArg1, wArg2 -> wArg0.readExactAt(wArg1, wArg2) })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Pair<Vec<String, Global>, ArrayStr>, Error>(tryResult.errValue()) }
    val names: Vec<String, Global> = Vec.from((when (val tryResult = db.available(scratch)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Pair<Vec<String, Global>, ArrayStr>, Error>(tryResult.errValue()) }.map({ Arc.from(it) })).toList())
    if (names.isEmpty()) {
        return err(err("found no IANA time zone identifiers in concatenated tzdata file at {path}", path = path.display()))
    }
    return Result.Ok<Pair<Vec<String, Global>, ArrayStr>, Error>(Pair(names, db.version()))
}
