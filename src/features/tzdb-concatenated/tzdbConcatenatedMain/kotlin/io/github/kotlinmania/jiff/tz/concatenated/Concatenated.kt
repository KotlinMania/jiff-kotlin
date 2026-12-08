// port-lint: source tz/concatenated.rs
package io.github.kotlinmania.jiff.tz.concatenated

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.context
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.shared.util.arraystr.ArrayStr
import io.github.kotlinmania.jiff.shared.util.escape.Bytes
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jiff.util.utf8.cmpIgnoreAsciiCaseBytes
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.alloc.vec.withCapacity
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.fmt.DebugStruct
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.num.checkedSub
import io.github.kotlinmania.rustlang.core.num.saturatingAdd
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.fromUtf8
import io.github.kotlinmania.rustlang.core.str.len

/**
 * An abstraction for reading data from Android's concatenated TZif data file.
 *
 * This abstraction is designed in a way that the data is reads from is
 * largely untrusted. This means that, no matter what sequence of bytes is
 * given, this should never panic (or else there is a bug). Moreover, there is
 * some guarding against disproportionate allocation. While big allocations
 * can still happen, they require a proportionally large data file. (Thus,
 * callers can guard against this by considering the size of the data.) What
 * this implementation prevents against is accidentally OOMing or panicking as
 * a result of naively doing `Vec.withCapacity(rdr.decodeInteger())`.
 *
 * This is also designed to work in alloc-only contexts mostly out of "good
 * sense." Technically we don't (currently) use this outside of `std`, since
 * it's only used for reading tzdb on Android from the file system. But we do
 * things this way in case we end up wanting to use it for something else.
 * If we needed this for no-alloc environments, then that's a much bigger
 * change, if only because it would require making the TZif parser no-alloc
 * compatible, and it's not quite clear what the best way to do that is. We
 * achieve the alloc-only API be introducing a trait that abstracts over a
 * `File` for random access to bytes.
 */
public open class ConcatenatedTzif<R>(
    public var rdr: R,
    public var header: Header,
) {
    public companion object {
        /**
         * Open the concatenated TZif file using the reader given.
         *
         * This reads the header and will return an error if the header is
         * invalid.
         */
        public fun <R> open(rdr: R, readExactAtRFn: (R, MutableList<UByte>, ULong) -> Result<Unit, Error>): Result<ConcatenatedTzif<R>, Error> {
            val header = when (val tryResult = Header.read(rdr, readExactAtRFn)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ConcatenatedTzif<R>, Error>(tryResult.errValue()) }
            return Result.Ok<ConcatenatedTzif<R>, Error>(ConcatenatedTzif(rdr = rdr, header = header))
        }
    }
}

/**
 * Returns the version of this `tzdata` database.
 */
public fun <R> ConcatenatedTzif<R>.version(): ArrayStr = this.header.version

/**
 * Returns a `TimeZone` extracted from this concatenated TZif data.
 *
 * This is only successful if an index entry with the corresponding
 * IANA time zone identifier could be found.
 *
 * Callers must provide two scratch buffers that are used for temporary
 * allocation internally. Callers can create a new buffer for each call,
 * but it's likely faster to reuse them if possible.
 *
 * If a `TimeZone` is returned, it is guaranteed to have a present IANA
 * name (accessible via `TimeZone.ianaName`).
 */
public fun <R> ConcatenatedTzif<R>.get(query: String, scratch1: Vec<UByte, Global>, scratch2: Vec<UByte, Global>, readExactAtRFn: (R, MutableList<UByte>, ULong) -> Result<Unit, Error>): Result<TimeZone?, Error> {
    scratch1.clear()
    when (val tryResult = alloc(scratch1, this.header.indexLen())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<TimeZone?, Error>(tryResult.errValue()) }
    when (val tryResult = readExactAtRFn(this.rdr, scratch1, this.header.indexOffset).context("failed to read index block")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<TimeZone?, Error>(tryResult.errValue()) }
    var index = scratch1
    while (!index.isEmpty()) {
        val entry = IndexEntry.new(((index).asSlice().subList(0, IndexEntry.LEN)))
        index = ((index).asSlice().subList(IndexEntry.LEN, (index).len()))
        val ordering = cmpIgnoreAsciiCaseBytes(entry.nameBytes(), query.encodeToByteArray().map { it.toUByte() })
        if (ordering.isNe()) {
            continue
        }
        // OK because `entry.nameBytes()` is equal to `query`,
        // ignoring ASCII case. The only way this can be true is is
        // `entry.nameBytes()` is itself valid UTF-8.
        val name = entry.name().unwrap()
        scratch2.clear()
        when (val tryResult = alloc(scratch2, entry.len())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<TimeZone?, Error>(tryResult.errValue()) }
        val start = this.header.dataOffset.saturatingAdd(entry.start())
        when (val tryResult = readExactAtRFn(this.rdr, scratch2, start).context("failed to read TZif data block")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<TimeZone?, Error>(tryResult.errValue()) }
        return TimeZone.tzif(name, scratch2).map({ it })
    }
    return Result.Ok<TimeZone?, Error>(null)
}

/**
 * Returns a list of all IANA time zone identifiers in this concatenated
 * TZif data.
 *
 * Callers must provide a scratch buffer that is used for temporary
 * allocation internally. Callers can create a new buffer for each call,
 * but it's likely faster to reuse them if possible.
 */
public fun <R> ConcatenatedTzif<R>.available(scratch: Vec<UByte, Global>, readExactAtRFn: (R, MutableList<UByte>, ULong) -> Result<Unit, Error>): Result<Vec<RustAllocString, Global>, Error> {
    scratch.clear()
    when (val tryResult = alloc(scratch, this.header.indexLen())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Vec<RustAllocString, Global>, Error>(tryResult.errValue()) }
    when (val tryResult = readExactAtRFn(this.rdr, scratch, this.header.indexOffset).context("failed to read index block")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Vec<RustAllocString, Global>, Error>(tryResult.errValue()) }
    val namesLen = this.header.indexLen() / IndexEntry.LEN
    // Why are we careless with this alloc? Well, its size is proportional
    // to the actual amount of data in the file. So the only way to get a
    // big alloc is to create a huge file. This seems... fine... I guess.
    // Where as the `alloc` above is done on the basis of an arbitrary
    // 32-bit integer.
    val names = Vec.withCapacity<String>(namesLen)
    var index = scratch
    while (!index.isEmpty()) {
        val entry = IndexEntry.new(((index).asSlice().subList(0, IndexEntry.LEN)))
        index = ((index).asSlice().subList(IndexEntry.LEN, (index).len()))
        names.push(RustAllocString.from(when (val tryResult = entry.name()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Vec<RustAllocString, Global>, Error>(tryResult.errValue()) }))
    }
    return Result.Ok<Vec<RustAllocString, Global>, Error>(names)
}

/**
 * The header of Android concatenated TZif data.
 *
 * The header has the version and some offsets indicating the location of
 * the index entry (a list of IANA time zone identifiers and offsets into
 * the data block) and the actual TZif data.
 */
public open class Header(
    public var version: ArrayStr,
    public var indexOffset: ULong,
    public var dataOffset: ULong,
) {
    /**
     * Returns the length of the index section of the concatenated tzdb.
     *
     * Beware of using this to create allocations. In theory, this should be
     * trusted data, but the length can be any 32-bit integer. If it's used to
     * create an allocation, it could potentially be up to 4GB.
     */
    public open fun indexLen(): Int {
        // OK because `Header` parsing returns an error if this overflows.
        val len = this.dataOffset.checkedSub(this.indexOffset)!!
        // N.B. Overflow only occurs here on 16-bit (or smaller) platforms,
        // which at the time of writing, is not supported by Jiff. Instead,
        // a `Int.MAX` will trigger an allocation error.
        return Int.tryFrom(len).unwrapOr(Int.MAX_VALUE)
    }

    public companion object {
        /**
         * Reads the header from Android's concatenated TZif concatenated data
         * file.
         *
         * Basically, this gives us the version and some offsets for where to find
         * data.
         */
        public fun <R> read(rdr: R, readExactAtRFn: (R, MutableList<UByte>, ULong) -> Result<Unit, Error>): Result<Header, Error> {
            // 12 bytes plus 3 4-byte big endian integers.
            val buf = MutableList((12 + 3 * 4).toInt()) { 0u.toUByte() }
            when (val tryResult = readExactAtRFn(rdr, buf, 0uL).context("failed to read concatenated TZif header")) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Header, Error>(tryResult.errValue()) }
            if (!((buf).subList(0, 6)).contentEquals("tzdata".encodeToByteArray())) {
                return err(err("expected first 6 bytes of concatenated TZif header to be `tzdata`, but found `{found}`", found = Bytes(((buf).subList(0, 6)))))
            }
            if (buf[11] != 0u.toUByte()) {
                return err(err("expected last byte of concatenated TZif header to be NUL, but found `{found}`", found = Bytes(((buf).subList(0, 12)))))
            }
            val version1 = run {
                val version =
                    when (val tryResult = fromUtf8(((buf).subList(6, 11))).mapErr({
                        err("expected version in concatenated TZif header to be valid UTF-8, but found `{found}`", found = Bytes(((buf).subList(6, 11))))
                    })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Header, Error>(tryResult.errValue()) }
                // OK because `version` is exactly 5 bytes, by construction.
                ArrayStr.new(version)!!
            }
            // OK because the sub-slice is sized to exactly 4 bytes.
            val indexOffset = readBe32(((buf).subList(12, 16))).toULong()
            // OK because the sub-slice is sized to exactly 4 bytes.
            val dataOffset = readBe32(((buf).subList(16, 20))).toULong()
            if (indexOffset > dataOffset) {
                return err(err("invalid index ({index_offset}) and data ({data_offset}) offsets, expected index offset to be less than or equal to data offset"))
            }
            // we don't read 20..24 since we don't care about zonetab (yet)
            val header = Header(version = version1, indexOffset = indexOffset, dataOffset = dataOffset)
            if (header.indexLen() % IndexEntry.LEN != 0) {
                return err(err("length of index block is not a multiple {len}", len = IndexEntry.LEN))
            }
            return Result.Ok<Header, Error>(header)
        }
    }
}

/**
 * A view into a single index entry in the index block of concatenated TZif
 * data.
 *
 * If we had safe reinterpret, it would be much nicer to define this as
 *
 * ```text
 * @derive(Clone, Copy)
 * @repr(transparent, align(1))
 * struct IndexEntry {
 *     name: [u8; 40],
 *     start: u32,
 *     len: u32,
 *     _raw_utc_offset: u32, // we don't use this here
 * }
 * ```
 *
 * And probably implement a trait asserting that this is plain old data (or
 * derive it safely). And then we could cast `[UByte]` to `[IndexEntry]`
 * safely and access the individual fields as is. We could do this today,
 * but not in safe code. And since this isn't performance critical, it's just
 * not worth flagging this code as potentially containing undefined behavior.
 */
public open class IndexEntry(
    public var value: List<UByte>,
) {
    public var field0: List<UByte>
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): IndexEntry = IndexEntry(value)

    /**
     * Like `nameBytes`, but as a `String`.
     *
     * This returns an error if the name isn't valid UTF-8.
     */
    public open fun name(): Result<String, Error> =
        fromUtf8(this.nameBytes()).mapErr({
            err("IANA time zone identifier `{name}` is not valid UTF-8", name = Bytes(this.nameBytes()))
        })

    /**
     * Returns the IANA time zone identifier as a byte slice.
     *
     * In theory, an empty slice could be returned. But if that happens,
     * then there is probably a bug in this code somewhere, the format
     * changed or the source data is corrupt somehow.
     */
    public open fun nameBytes(): List<UByte> {
        var block = ((this.value).subList(0, 40))
        while (block.last() == 0) {
            block = ((block).subList(0, block.size - 1))
        }
        return block
    }

    /**
     * Returns the starting offset (relative to the beginning of the TZif
     * data block) of the corresponding TZif data.
     */
    public open fun start(): ULong = readBe32(((this.value).subList(40, 44))).toULong()

    /**
     * Returns the length of the TZif data block.
     *
     * Beware of using this to create allocations. In theory, this should be
     * trusted data, but the length can be any 32-bit integer. If it's used to
     * create an allocation, it could potentially be up to 4GB.
     */
    public open fun len(): Int {
        // N.B. Overflow only occurs here on 16-bit (or smaller) platforms,
        // which at the time of writing, is not supported by Jiff. Instead,
        // a `Int.MAX` will trigger an allocation error.
        return Int.tryFrom(readBe32(((this.value).subList(44, 48)))).unwrapOr(Int.MAX_VALUE)
    }

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = run { DebugStruct(f, "IndexEntry").field("name", Bytes(this.nameBytes())).field("start", this.start()).field("len", this.len()).finish(); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }

    public companion object {
        /**
         * The length of an index entry. It's fixed size. 40 bytes for the IANA
         * time zone identifier. 4 bytes for each of 3 big-endian integers. The
         * first is the start of the corresponding TZif data within the data
         * block. The second is the length of said TZif data. And the third is
         * the "raw UTC offset" of the time zone. (I'm unclear on the semantics
         * of this third, since some time zones have more than one because of
         * DST. And of course, it can change over time. Since I don't know what
         * Android uses this for, I'm not sure how I'm supposed to interpret it.)
         */
        public val LEN: Int = 40 + 3 * 4

        /**
         * Creates a new view into an entry in the concatenated TZif index.
         *
         * # Panics
         *
         * When `slice` does not have the expected length (`IndexEntry.LEN`).
         */
        public fun new(slice: List<UByte>): IndexEntry {
            check(slice.size == IndexEntry.LEN)
            return IndexEntry(slice)
        }
    }
}

/**
 * A crate-internal trait defining the source of concatenated TZif data.
 *
 * Basically, this just provides a way to read a fixed amount of data at a
 * particular offset. This is obviously trivial to implement on `[UByte]` (and
 * indeed, we do so for testing), but we use it to abstract over platform
 * differences when reading from a `File`.
 *
 * The intent is that on Unix, this will use `pread`, which avoids a file
 * seek followed by a `read` call.
 */
public interface Read {
    public fun readExactAt(buf: MutableList<UByte>, offset: ULong): Result<Unit, Error>
}

/**
 * Reads a 32-bit big endian encoded integer from `bytes`.
 *
 * # Panics
 *
 * If `bytes.len() != 4`.
 */
internal fun readBe32(bytes: List<UByte>): UInt = run { val bytesTmp0 = bytes; ((bytesTmp0[0].toUInt() shl 24) or (bytesTmp0[1].toUInt() shl 16) or (bytesTmp0[2].toUInt() shl 8) or bytesTmp0[3].toUInt()) }

/**
 * Allocates `additional` extra bytes on the `Vec` given and set them to `0`.
 *
 * This specifically will never do an "OOM panic" and will instead return an
 * error (courtesy of `Vec.tryReserveExact`). It will also return an error
 * without even trying the allocation if it's deemed to be "too big."
 *
 * This is used so that we are extra careful about creating allocations based
 * on integers parsed from concatenated TZif data. Generally speaking, the
 * data we parse should be "trusted" (since it's probably not writable by
 * anyone other than `root`), but who knows where this code will ultimately be
 * used. So we try pretty hard to avoid panicking (even for OOM).
 *
 * To be clear, we probably could panic on the error path. The goal here
 * isn't to avoid OOM because you can't allocate 10 bytes---Jiff isn't robust
 * enough in that kind of environment by far. The goal is to avoid OOM for
 * exorbitantly large allocations through some kind of attack vector.
 */
internal fun alloc(bytes: Vec<UByte, Global>, additional: Int): Result<Unit, Error> {
    // At time of writing, the biggest TZif data file is a few KB. And the
    // index block is tens of KB. So impose a limit that is a couple of orders
    // of magnitude bigger, but still overall pretty small for... some systems.
    // Anyway, I welcome improvements to this heuristic!
    val LIMIT: Int = 10 * 1 shl 20
    if (additional > LIMIT) {
        return err(err("attempted to allocate more than {LIMIT} bytes while reading concatenated TZif data, which exceeds a heuristic limit to prevent huge allocations (please file a bug if this error is inappropriate)"))
    }
    when (val tryResult = bytes.tryReserveExact(additional).mapErr({
        err("failed to allocation {additional} bytes for reading concatenated TZif data")
    })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    // This... can't actually happen right?
    val newLen = when (val tryResult = (bytes.len().checkedAdd(additional)?.let { Result.Ok<Int, Error>(it) } ?: Result.Err<Int, Error>(err("total allocation length overflowed `usize`")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
    bytes.resize(newLen, 0)
    return Result.Ok<Unit, Error>(Unit)
}
