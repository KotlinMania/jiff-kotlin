package io.github.kotlinmania.jiff.tz.db

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.tz.db.concatenated.disabled.Database
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.rustlang.core.result.Result

/**
 * A handle to a [IANA Time Zone Database].
 *
 * A `TimeZoneDatabase` provides a way to lookup [TimeZone]s by their
 * human readable identifiers, such as `America / LosAngeles` and
 * `Europe / Warsaw`.
 *
 * It is rare to need to create or use this type directly. Routines
 * like zoned datetime parsing and time zone conversion provide
 * convenience routines for using an implicit global time zone database
 * by default. This global time zone database is available via
 * [`jiff.tz.db`](tz.db()`). But lower level parsing routines
 * such as
 * [`fmt.temporal.DateTimeParser.parseZonedWith`](fmt.temporal.DateTimeParser.parseZonedWith)
 * and
 * [`civil.DateTime.toZoned`](civil.DateTime.toZoned) provide a
 * means to use a custom copy of a `TimeZoneDatabase`.
 *
 * # Platform behavior
 *
 * This behavior is subject to change.
 *
 * On Unix systems, and when the `tzdb - zoneinfo` crate feature is enabled
 * (which it is by default), Jiff will read the `/ usr / share / zoneinfo`
 * directory for time zone data.
 *
 * On Windows systems and when the `tzdb - bundle - platform` crate feature is
 * enabled (which it is by default), _or_ when the `tzdb - bundle - always` crate
 * feature is enabled, then the `jiff - tzdb` crate will be used to embed the
 * entire Time Zone Database into the compiled artifact.
 *
 * On Android systems, and when the `tzdb - concatenated` crate feature is
 * enabled (which it is by default), Jiff will attempt to read a concatenated
 * zoneinfo database using the `ANDROID_DATA` or `ANDROID_ROOT` environment
 * variables.
 *
 * In general, using `/ usr / share / zoneinfo` (or an equivalent) is heavily
 * preferred in lieu of embedding the database into your compiled artifact.
 * The reason is because your system copy of the Time Zone Database may be
 * updated, perhaps a few times a year, and it is better to get seamless
 * updates through your system rather than needing to wait on a Rust crate
 * to update and then rebuild your software. The bundling approach should
 * only be used when there is no plausible alternative. For example, Windows
 * has no canonical location for a copy of the Time Zone Database. Indeed,
 * this is why the Cargo configuration of Jiff specifically does not enabled
 * bundling by default on Unix systems, but does enable it by default on
 * Windows systems. Of course, if you really do need a copy of the database
 * bundled, then you can enable the `tzdb - bundle - always` crate feature.
 *
 * # Cloning
 *
 * A `TimeZoneDatabase` can be cheaply cloned. It will share a thread safe
 * cache with other copies of the same `TimeZoneDatabase`.
 *
 * # Caching
 *
 * Because looking up a time zone on disk, reading the file into memory
 * and parsing the time zone transitions out of that file requires
 * a fair amount of work, a `TimeZoneDatabase` does a fair bit of
 * caching. This means that the vast majority of calls to, for example,
 * [`Timestamp.inTz`](Timestamp.inTz) don't actually need to hit
 * disk. It will just find a cached copy of a [TimeZone] and return that.
 *
 * Of course, with caching comes problems of cache invalidation. Invariably,
 * there are parameters that Jiff uses to manage when the cache should be
 * invalidated. Jiff tries to emit log messages about this when it happens. If
 * you find the caching behavior of Jiff to be sub-optimal for your use case,
 * please create an issue. (The plan is likely to expose some options for
 * configuring the behavior of a `TimeZoneDatabase`, but I wanted to collect
 * user feedback first.)
 *
 * [IANA Time Zone Database]: https://en.wikipedia.org/wiki/TzDatabase
 *
 * # Example: list all available time zones
 *
 * ```kotlin
 * import jiff.tz
 *
 * for (tzid in tz.db().available()) {
 *     println("$tzid")
 * }
 * ```
 *
 * # Example: using multiple time zone databases
 *
 * Jiff supports opening and using multiple time zone databases by default.
 * All you need to do is point [TimeZoneDatabase.fromDir] to your own
 * copy of the Time Zone Database, and it will handle the rest.
 *
 * This example shows how to utilize multiple databases by parsing a datetime
 * using an older copy of the IANA Time Zone Database. This example leverages
 * the fact that the 2018 copy of the database preceded Brazil's announcement
 * that daylight saving time would be abolished. This meant that datetimes
 * in the future, when parsed with the older copy of the Time Zone Database,
 * would still follow the old daylight saving time rules. But a mere update of
 * the database would otherwise change the meaning of the datetime.
 *
 * This scenario can come up if one stores datetimes in the future. This is
 * also why the default offset conflict resolution strategy when parsing zoned
 * datetimes is [`OffsetConflict.Reject`](tz.OffsetConflict.Reject),
 * which prevents one from silently re-interpreting datetimes to a different
 * timestamp.
 *
 * ```kotlin
 * import jiff.fmt.temporal.DateTimeParser
 * import jiff.tz
 *
 * var PARSER: DateTimeParser = DateTimeParser.new()
 * // Open a version of tzdb from before Brazil announced its abolition
 * // of daylight saving time.
 * val tzdb2018 = TimeZoneDatabase.fromDir("path/to/tzdb-2018b").getOrElse { return Result.failure(it) }
 * // Open the system tzdb.
 * val tzdb = tz.db()
 * // Parse the same datetime string with the same parser, but using two
 * // different versions of tzdb.
 * val dt = "2020-01-15T12:00[America/SaoPaulo]"
 * val zdt2018 = PARSER.parseZonedWith(tzdb2018, dt).getOrElse { return Result.failure(it) }
 * val zdt = PARSER.parseZonedWith(tzdb, dt).getOrElse { return Result.failure(it) }
 * // Before DST was abolished, 2020-01-15 was in DST, which corresponded
 * // to UTC offset -02. Since DST rules applied to datetimes in the
 * // future, the 2018 version of tzdb would lead one to interpret
 * // 2020-01-15 as being in DST.
 * check(zdt2018.offset() == tz.offset(-2))
 * // But DST was abolished in 2019, which means that 2020-01-15 was no
 * // no longer in DST. So after a tzdb update, the same datetime as above
 * // now has a different offset.
 * check(zdt.offset() == tz.offset(-3))
 * // So if you try to parse a datetime serialized from an older copy of
 * // tzdb, you'll get an error under the default configuration because
 * // of `OffsetConflict.Reject`. This would succeed if you parsed it
 * // using tzdb2018!
 * check(PARSER.parseZonedWith(tzdb, zdt2018.toString()).isErr())
 * ```
 */
public open class TimeZoneDatabase(
    public var inner: Kind?,
) {
    public open fun clone(): TimeZoneDatabase = TimeZoneDatabase(inner)

    /**
     * Returns a [TimeZone] corresponding to the IANA time zone identifier
     * given.
     *
     * The lookup is performed without regard to ASCII case.
     *
     * To see a list of all available time zone identifiers for this database,
     * use [TimeZoneDatabase.available].
     *
     * # Example
     *
     * ```kotlin
     * import jiff.tz
     *
     * val tz = tz.db().get("america/NEW_YORK").getOrElse { return Result.failure(it) }
     * check(tz.ianaName() == "America/NewYork")
     * ```
     */
    public open fun get(name: String): Result<TimeZone, Error> {
        val inner =
            when (val tryResult = this.inner.okOrElse({
                if (false) {
                    err("failed to find time zone `{name}` since there is no time zone database configured")
                } else {
                    err("failed to find time zone `{name}`, there is no global time zone database configured (and is currently impossible to do so without Jiff's `std` feature enabled, if you need this functionality, please file an issue on Jiff's tracker with your use case)")
                }
            })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<TimeZone, Error>(tryResult.errValue()) }
        when (inner) {
            is Kind.ZoneInfo -> {
                val (db) = inner
                when (val matchVal = db.get(name)) {
                    null -> {}
                    else -> {
                        val tz = matchVal
                        trace("found time zone `{name}` in {db:?}", db = this)
                        return Result.Ok<TimeZone, Error>(tz)
                    }
                }
            }
            is Kind.Concatenated -> {
                val (db1) = inner
                when (val matchVal1 = db1.get(name)) {
                    null -> {}
                    else -> {
                        val tz1 = matchVal1
                        trace("found time zone `{name}` in {db:?}", db1 = this)
                        return Result.Ok<TimeZone, Error>(tz1)
                    }
                }
            }
            is Kind.Bundled -> {
                val (db2) = inner
                when (val matchVal2 = db2.get(name)) {
                    null -> {}
                    else -> {
                        val tz2 = matchVal2
                        trace("found time zone `{name}` in {db:?}", db2 = this)
                        return Result.Ok<TimeZone, Error>(tz2)
                    }
                }
            }
        }
        return Result.Err<TimeZone, Error>(err("failed to find time zone `{name}` in time zone database"))
    }

    /**
     * Returns a list of all available time zone identifiers from this
     * database.
     *
     * Note that time zone identifiers are more of a machine readable
     * abstraction and not an end user level abstraction. Still, users
     * comfortable with configuring their system's default time zone through
     * IANA time zone identifiers are probably comfortable interacting with
     * the identifiers returned here.
     *
     * # Example
     *
     * ```kotlin
     * import jiff.tz
     *
     * for (tzid in tz.db().available()) {
     *     println("$tzid")
     * }
     * ```
     */
    public open fun available(): TimeZoneNameIter {
        val inner = this.inner ?: return TimeZoneNameIter.empty()
        return when (inner) {
            is Kind.ZoneInfo -> {
                val (db) = inner
                db.available()
            }
            is Kind.Concatenated -> {
                val (db1) = inner
                db1.available()
            }
            is Kind.Bundled -> {
                val (db2) = inner
                db2.available()
            }
        }
    }

    /**
     * Resets the internal cache of this database.
     *
     * Subsequent interactions with this database will need to re-read time
     * zone data from disk.
     *
     * It might be useful to call this if you know the time zone database
     * has changed on disk and want to force Jiff to re-load it immediately
     * without spawning a new process or waiting for Jiff's internal cache
     * invalidation heuristics to kick in.
     */
    public open fun reset() {
        val inner = this.inner ?: return
        when (inner) {
            is Kind.ZoneInfo -> {
                val (db) = inner
                db.reset()
            }
            is Kind.Concatenated -> {
                val (db1) = inner
                db1.reset()
            }
            is Kind.Bundled -> {
                val (db2) = inner
                db2.reset()
            }
        }
    }

    /**
     * Returns true if it is known that this time zone database is empty.
     *
     * When this returns true, it is guaranteed that all
     * [TimeZoneDatabase.get] calls will fail, and that
     * [TimeZoneDatabase.available] will always return an empty iterator.
     *
     * Note that if this returns false, it is still possible for this database
     * to be empty.
     *
     * # Example
     *
     * ```kotlin
     * val db = TimeZoneDatabase.none()
     * check(db.isDefinitivelyEmpty())
     * ```
     */
    public open fun isDefinitivelyEmpty(): Boolean {
        val inner = this.inner ?: return true
        return when (inner) {
            is Kind.ZoneInfo -> {
                val (db) = inner
                db.isDefinitivelyEmpty()
            }
            is Kind.Concatenated -> {
                val (db1) = inner
                db1.isDefinitivelyEmpty()
            }
            is Kind.Bundled -> {
                val (db2) = inner
                db2.isDefinitivelyEmpty()
            }
        }
    }

    public open fun fmt(f: StringBuilder) {
        f.append("TimeZoneDatabase(")
        val inner = this.inner ?: return f.append("unavailable)")
        when (inner) {
            is Kind.ZoneInfo -> {
                val (db) = inner
                f.append("$db")
            }
            is Kind.Concatenated -> {
                val (db1) = inner
                f.append("$db")
            }
            is Kind.Bundled -> {
                val (db2) = inner
                f.append("$db")
            }
        }
        f.append(")")
    }

    public companion object {
        /**
         * Returns a database for which all time zone lookups fail.
         *
         * # Example
         *
         * ```kotlin
         * val db = TimeZoneDatabase.none()
         * check(db.available().count() == 0)
         * ```
         */
        public fun none(): TimeZoneDatabase = TimeZoneDatabase(inner = null)

        /**
         * Returns a time zone database initialized from the current environment.
         *
         * This routine never fails, but it may not be able to find a copy of
         * your Time Zone Database. When this happens, log messages (with some
         * at least at the `WARN` level) will be emitted. They can be viewed by
         * installing a [log] compatible logger such as [envLogger].
         *
         * Typically, one does not need to call this routine directly. Instead,
         * it's done for you as part of [`jiff.tz.db`](tz.db()).
         * This does require Jiff's `std` feature to be enabled though. So for
         * example, you might use this constructor when the features `alloc`
         * and `tzdb - bundle - always` are enabled to get access to a bundled
         * copy of the IANA time zone database. (Accessing the system copy at
         * `/ usr / share / zoneinfo` requires `std`.)
         *
         * Beware that calling this constructor will create a new _distinct_
         * handle from the one returned by `jiff.tz.db` with its own cache.
         *
         * [log]: https://docs.rs/log
         * [envLogger]: https://docs.rs/envLogger
         *
         * # Platform behavior
         *
         * When the `TZDIR` environment variable is set, this will attempt to
         * open the Time Zone Database at the directory specified. Otherwise,
         * this will search a list of predefined directories for a system
         * installation of the Time Zone Database. Typically, it's found at
         * `/ usr / share / zoneinfo`.
         *
         * On Windows systems, under the default crate configuration, this will
         * return an embedded copy of the Time Zone Database since Windows does
         * not have a canonical installation of the Time Zone Database.
         */
        public fun fromEnv(): TimeZoneDatabase {
            // On Android, try the concatenated database first, since that's
            // typically what is used.
            //
            // Overall this logic might be sub-optimal. Like, does it really make
            // sense to check for the zoneinfo or concatenated database on non-Unix
            // platforms? Probably not to be honest. But these should only be
            // executed ~once generally, so it doesn't seem like a big deal to try.
            // And trying makes things a little more flexible I think.
            if (false) {
                val db = Database.fromEnv()
                if (!db.isDefinitivelyEmpty()) {
                    return TimeZoneDatabase.new(Kind.Concatenated(db))
                }
                val db1 = io.github.kotlinmania.jiff.tz.db.zoneinfo.disabled.Database.fromEnv()
                if (!db1.isDefinitivelyEmpty()) {
                    return TimeZoneDatabase.new(Kind.ZoneInfo(db1))
                }
            } else {
                val db2 = io.github.kotlinmania.jiff.tz.db.zoneinfo.disabled.Database.fromEnv()
                if (!db2.isDefinitivelyEmpty()) {
                    return TimeZoneDatabase.new(Kind.ZoneInfo(db2))
                }
                val db3 = Database.fromEnv()
                if (!db3.isDefinitivelyEmpty()) {
                    return TimeZoneDatabase.new(Kind.Concatenated(db3))
                }
            }
            val db4 = io.github.kotlinmania.jiff.tz.db.bundled.disabled.Database.new()
            if (!db4.isDefinitivelyEmpty()) {
                return TimeZoneDatabase.new(Kind.Bundled(db4))
            }
            warn("could not find zoneinfo, concatenated tzdata or bundled time zone database")
            return TimeZoneDatabase.none()
        }

        /**
         * Returns a time zone database initialized from the given directory.
         *
         * Unlike [TimeZoneDatabase.fromEnv], this always attempts to look for
         * a copy of the Time Zone Database at the directory given. And if it
         * fails to find one at that directory, then an error is returned.
         *
         * Basically, you should use this when you need to use a _specific_
         * copy of the Time Zone Database, and use `TimeZoneDatabase.fromEnv`
         * when you just want Jiff to try and "do the right thing for you."
         *
         * # Errors
         *
         * This returns an error if the given directory does not contain a valid
         * copy of the Time Zone Database. Generally, this means a directory with
         * at least one valid TZif file.
         */
        public fun fromDir(path: Path): Result<TimeZoneDatabase, Error> {
            val path1 = path
            val db = when (val tryResult = io.github.kotlinmania.jiff.tz.db.zoneinfo.disabled.Database.fromDir(path1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<TimeZoneDatabase, Error>(tryResult.errValue()) }
            if (db.isDefinitivelyEmpty()) {
                warn("could not find zoneinfo data at directory {path}", path1 = path1.display())
            }
            return Result.Ok<TimeZoneDatabase, Error>(TimeZoneDatabase.new(Kind.ZoneInfo(db)))
        }

        /**
         * Returns a time zone database initialized from a path pointing to a
         * concatenated `tzdata` file. This type of format is only known to be
         * found on Android environments. The specific format for this file isn't
         * defined formally anywhere, but Jiff parses the same format supported
         * by the [Android Platform].
         *
         * Unlike [TimeZoneDatabase.fromEnv], this always attempts to look for
         * a copy of the Time Zone Database at the path given. And if it
         * fails to find one at that path, then an error is returned.
         *
         * Basically, you should use this when you need to use a _specific_
         * copy of the Time Zone Database in its concatenated format, and use
         * `TimeZoneDatabase.fromEnv` when you just want Jiff to try and "do the
         * right thing for you." (`TimeZoneDatabase.fromEnv` will attempt to
         * automatically detect the presence of a system concatenated `tzdata`
         * file on Android.)
         *
         * # Errors
         *
         * This returns an error if the given path does not contain a valid
         * copy of the concatenated Time Zone Database.
         *
         * [Android Platform]: https://android.googlesource.com/platform/libcore/+/jb-mr2-release/luni/src/main/java/libcore/util/ZoneInfoDB.java
         */
        public fun fromConcatenatedPath(path: Path): Result<TimeZoneDatabase, Error> {
            val path1 = path
            val db = when (val tryResult = Database.fromPath(path1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<TimeZoneDatabase, Error>(tryResult.errValue()) }
            if (db.isDefinitivelyEmpty()) {
                warn("could not find concatenated tzdata in file {path}", path1 = path1.display())
            }
            return Result.Ok<TimeZoneDatabase, Error>(TimeZoneDatabase.new(Kind.Concatenated(db)))
        }

        /**
         * Returns a time zone database initialized from the bundled copy of
         * the [IANA Time Zone Database].
         *
         * While this API is always available, in order to get a non-empty
         * database back, this requires that one of the crate features
         * `tzdb - bundle - always` or `tzdb - bundle - platform` is enabled. In the
         * latter case, the bundled database is only available on platforms known
         * to lack a system copy of the IANA Time Zone Database (i.e., non-Unix
         * systems).
         *
         * This routine is infallible, but it may return a database
         * that is definitively empty if the bundled data is not
         * available. To query whether the data is empty or not, use
         * [TimeZoneDatabase.isDefinitivelyEmpty].
         *
         * # Data generation
         *
         * The data in this crate comes from the [IANA Time Zone Database] "data
         * only" distribution. [jiff.cli] is used to first compile the release
         * into binary TZif data using the `zic` compiler, and secondly, converts
         * the binary data into a flattened and de-duplicated representation that
         * is embedded into this crate's source code.
         *
         * The conversion into the TZif binary data uses the following settings:
         *
         * * The "rearguard" data is used (see below).
         * * The binary data itself is compiled using the "slim" format. Which
         *   effectively means that the TZif data primarily only uses explicit
         *   time zone transitions for historical data and POSIX time zones for
         *   current time zone transition rules. This doesn't have any impact
         *   on the actual results. The reason that there are "slim" and "fat"
         *   formats is to support legacy applications that can't deal with
         *   POSIX time zones. For example, `/ usr / share / zoneinfo` on my modern
         *   Archlinux installation (2025-02-27) is in the "fat" format.
         *
         * The reason that rearguard data is used is a bit more subtle and has
         * to do with a difference in how the IANA Time Zone Database treats its
         * internal "daylight saving time" flag and what people in the "real
         * world" consider "daylight saving time." For example, in the standard
         * distribution of the IANA Time Zone Database, `Europe / Dublin` has its
         * daylight saving time flag set to _true_ during Winter and set to
         * _false_ during Summer. The actual time shifts are the same as, e.g.,
         * `Europe / London`, but which one is actually labeled "daylight saving
         * time" is not.
         *
         * The IANA Time Zone Database does this for `Europe / Dublin`, presumably,
         * because _legally_, time during the Summer in Ireland is called `Irish
         * Standard Time`, and time during the Winter is called`Greenwich Mean
         * Time`. These legal names are reversed from what is typically the case,
         * where "standard" time is during the Winter and daylight saving time is
         * during the Summer. The IANA Time Zone Database implements this tweak in
         * legal language via a "negative daylight saving time offset." This is
         * somewhat odd, and some consumers of the IANA Time Zone Database cannot
         * handle it. Thus, the rearguard format was born for, seemingly, legacy
         * programs.
         *
         * Jiff can handle negative daylight saving time offsets just fine,
         * but we use the rearguard format anyway so that the underlying data
         * more accurately reflects on-the-ground reality for humans living in
         * `Europe / Dublin`. In particular, using the rearguard data enables
         * [localization of time zone names] to be done correctly.
         *
         * [IANA Time Zone Database]: https://en.wikipedia.org/wiki/TzDatabase
         * [jiff.cli]: https://github.com/BurntSushi/jiff/tree/master/crates/jiff-cli
         * [localization of time zone names]: https://github.com/BurntSushi/jiff/issues/258
         */
        public fun bundled(): TimeZoneDatabase {
            val db = io.github.kotlinmania.jiff.tz.db.bundled.disabled.Database.new()
            if (db.isDefinitivelyEmpty()) {
                warn("could not find embedded/bundled zoneinfo")
            }
            return TimeZoneDatabase.new(Kind.Bundled(db))
        }

        /**
         * Creates a new DB from the internal kind.
         */
        public fun new(kind: Kind): TimeZoneDatabase = TimeZoneDatabase(inner = kind)
    }
}

/**
 * An iterator over the time zone identifiers in a [TimeZoneDatabase].
 *
 * This iterator is created by [TimeZoneDatabase.available].
 *
 * There are no guarantees about the order in which this iterator yields
 * time zone identifiers.
 *
 * The scope parameter corresponds to the scope of the
 * `TimeZoneDatabase` from which this iterator was created.
 */
public open class TimeZoneNameIter(
    public var it: ArrayDeque<TimeZoneName>,
) : Iterable<TimeZoneName> {
    override fun iterator(): Iterator<TimeZoneName> = object : AbstractIterator<TimeZoneName>() {
        override fun computeNext() {
            when (val v = this@TimeZoneNameIter.next()) {
                null -> done()
                else -> setNext(v)
            }
        }
    }

    public open fun clone(): TimeZoneNameIter = TimeZoneNameIter(it)

    public open fun next(): TimeZoneName? = this.it.removeFirstOrNull()

    public companion object {
        /**
         * Creates a time zone name iterator that never yields any elements.
         */
        public fun empty(): TimeZoneNameIter = TimeZoneNameIter(it = ArrayDeque((mutableListOf()).toList()))

        /**
         * Creates a time zone name iterator that yields the elements from the
         * iterator given. (They are collected into a `List`.)
         */
        public fun fromIter(it: Any): TimeZoneNameIter {
            val names: List<TimeZoneName> = it.map({ name -> TimeZoneName.new(name.into()) }).toMutableList()
            return TimeZoneNameIter(it = ArrayDeque(names))
        }
    }
}

/**
 * A name for a time zone yield by the [TimeZoneNameIter] iterator.
 *
 * The iterator is created by [TimeZoneDatabase.available].
 *
 * The scope parameter corresponds to the scope of the
 * `TimeZoneDatabase` from which this name was created.
 */
public open class TimeZoneName(
    /**
     * The scope of the tzdb.
     *
     * We don't currently use this, but it could be quite useful if we ever
     * adopt a "compile time" tzdb like what `chrono - tz` has. Then we could
     * return strings directly from the embedded data. Or perhaps a "compile
     * time" TZif or some such.
     */
    public var lifetime: Unit,
    public var name: String,
) {
    public open fun clone(): TimeZoneName = TimeZoneName(lifetime, name)

    /**
     * Returns this time zone name as a borrowed string.
     *
     * Note that the scope of the string returned is tied to `self`,
     * which may be shorter than the scope `d` of the originating
     * `TimeZoneDatabase`.
     */
    public open fun asStr(): String = this.name

    public open fun fmt(f: StringBuilder) {
        f.append("${this.asStr()}")
    }

    public companion object {
        /**
         * Returns a new time zone name from the string given.
         *
         * The scope returned is inferred according to the caller's context.
         */
        public fun new(name: String): TimeZoneName = TimeZoneName(lifetime = Unit, name = name)
    }
}
