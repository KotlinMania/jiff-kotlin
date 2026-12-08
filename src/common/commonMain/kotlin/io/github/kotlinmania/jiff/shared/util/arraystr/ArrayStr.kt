// port-lint: source shared/util/array_str.rs
@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.kotlinmania.jiff.shared.util.arraystr

import io.github.kotlinmania.jiff.shared.util.error.err
import io.github.kotlinmania.rustlang.core.convert.AsRef
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.fmt.Error
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.str.fromUtf8

// not part of Jiff's public API

/**
 * A simple and not the most-efficient fixed size string on the stack.
 *
 * This supplanted some uses of `Holder<String>` for storing tiny strings in an
 * effort to reduce our dependence on dynamic memory allocation.
 *
 * Also, since it isn't needed and it lets us save on storage requirements,
 * `N` must be less than `256` (so that the length can fit in a `UByte`).
 */
public open class ArrayStr(
    /**
     * The UTF-8 bytes that make up the string.
     *
     * This array---the entire array---is always valid UTF-8. And
     * the `0 .. self.len` sub-slice is also always valid UTF-8.
     */
    public var bytes: UByteArray,
    /**
     * The number of bytes used by the string in `bytes`.
     *
     * (We could technically save this byte in some cases and use a NUL
     * terminator. For example, since we don't permit NUL bytes in POSIX time
     * zone abbreviation strings, but this is simpler and only one byte and
     * generalizes. And we're not really trying to micro-optimize the storage
     * requirements when we use these array strings. Or at least, I don't know
     * of a reason to.)
     */
    public var len: UByte,
) : Appendable, AsRef<String> {
    public val n: Int = 0

    public open fun clone(): ArrayStr = ArrayStr(bytes, len)

    public override fun append(value: CharSequence?): Appendable { this.writeStr(value?.toString() ?: "null"); return this }

    public override fun append(value: CharSequence?, startIndex: Int, endIndex: Int): Appendable { this.writeStr((value ?: "null").subSequence(startIndex, endIndex).toString()); return this }

    public override fun append(value: Char): Appendable { this.writeStr(value.toString()); return this }

    public open fun writeFmt(s: String) { this.writeStr(s) }

    /**
     * Append the bytes given to the end of this string.
     *
     * If the capacity would be exceeded, then this is a no-op and `false`
     * is returned.
     */
    public open fun pushStr(s: String): Boolean {
        val len = this.len.toInt()
        val newLen = len.checkedAdd(s.length) ?: return false
        if (newLen > n) {
            return false
        }
        run { val dstTmp0 = this.bytes; val srcTmp0 = (s.encodeToByteArray().map { it.toUByte() }); for (idxTmp0 in srcTmp0.indices) dstTmp0[(len) + idxTmp0] = srcTmp0[idxTmp0] }
        // OK because we don't ever use anything bigger than u8.Max for `N`.
        // And we probably shouldn't, because that would be a pretty chunky
        // array. If such a thing is needed, please file an issue to discuss.
        check(n <= UByte.MAX_VALUE.toInt()) { "size of ArrayStr is too big" }
        this.len = UByte.tryFrom(newLen).unwrap()
        return true
    }

    /**
     * Returns this array string as a string slice.
     */
    public open fun asStr(): String {
        // OK because construction guarantees valid UTF-8.
        //
        // This is bullet proof enough to use unchecked `String` construction
        // here, but I can't dream up of a benchmark where it matters.
        return fromUtf8(((this.bytes).sliceArray(0 until this.len.toInt())).asList()).unwrap()
    }

    public open fun eq(rhs: String): Boolean = this.asStr() == rhs

    public open fun eqString(rhs: String): Boolean = this.asStr() == rhs

    public open fun fmt(f: StringBuilder): Result<Unit, Error> = run { f.append(this.asStr()); Result.Ok<Unit, Error>(Unit) }

    public open fun fmtDisplay(f: StringBuilder): Result<Unit, Error> = run { f.append(this.asStr()); Result.Ok<Unit, Error>(Unit) }

    public open fun writeStr(s: String): Result<Unit, Error> =
        if (this.pushStr(s)) {
            Result.Ok<Unit, Error>(Unit)
        } else {
            err(Error())
        }

    public override fun asRef(): String = this.asStr()

    public companion object {
        /**
         * Creates a new fixed capacity string.
         *
         * If the given string exceeds `N` bytes, then this returns
         * `None`.
         */
        public fun new(s: String, n: Int = 0): ArrayStr? {
            val len = s.length
            if (len > n) {
                return null
            }
            var bytes = UByteArray(n) { 0u.toUByte() }
            var i = 0
            while (i < (s.encodeToByteArray().map { it.toUByte() }).size) {
                bytes[i] = s.encodeToByteArray().map { it.toUByte() }[i]
                i += 1
            }
            // OK because we don't ever use anything bigger than u8.Max for `N`.
            // And we probably shouldn't, because that would be a pretty chunky
            // array. If such a thing is needed, please file an issue to discuss.
            check(n <= UByte.MAX_VALUE.toInt()) { "size of ArrayStr is too big" }
            return ArrayStr(bytes = bytes, len = len.toUByte())
        }

        /**
         * Returns the capacity of this array string.
         */
        public fun capacity(n: Int = 0): Int = n

        /**
         * Easy construction of `ArrayStr` from `String`.
         *
         * We specifically limit to `String` to approximate string literals.
         * This prevents most cases of accidentally creating a non-string literal
         * that panics if the string is too big.
         *
         * This impl primarily exists to make writing tests more convenient.
         */
        public fun from(s: String, n: Int = 0): ArrayStr = ArrayStr.new(s, n)!!
    }
}

public fun String.eq(rhs: ArrayStr, n: Int = 0): Boolean = this == rhs.asStr()

/**
 * A self-imposed limit on the size of a time zone abbreviation, in bytes.
 *
 * POSIX says this:
 *
 * > Indicate no less than three, nor more than (TZNAME_MAX), bytes that are
 * > the designation for the standard (std) or the alternative (dst -such as
 * > Daylight Savings Time) timezone.
 *
 * But it doesn't seem worth the trouble to query `TZNAME_MAX`. Interestingly,
 * IANA says:
 *
 * > are 3 or more characters specifying the standard and daylight saving time
 * > (DST) zone abbreviations
 *
 * Which implies that IANA thinks there is no limit. But that seems unwise.
 * Moreover, in practice, it seems like the `date` utility supports fairly
 * long abbreviations. On my mac (so, BSD `date` as I understand it):
 *
 * ```text
 * $ TZ=ZZZ5YYYYYYYYYYYYYYYYYYYYY date
 * Sun Mar 17 20:05:58 YYYYYYYYYYYYYYYYYYYYY 2024
 * ```
 *
 * And on my Linux machine (so, GNU `date`):
 *
 * ```text
 * $ TZ=ZZZ5YYYYYYYYYYYYYYYYYYYYY date
 * Sun Mar 17 08:05:36 PM YYYYYYYYYYYYYYYYYYYYY 2024
 * ```
 *
 * I don't know exactly what limit these programs use, but 30 seems good
 * enough?
 *
 * (Previously, I had been using 255 and stuffing the string in a `Holder<String>`.
 * But as part of work on [#168], I was looking to remove allocation from as
 * many places as possible. And this was one candidate. But making room on the
 * stack for 255 byte abbreviations seemed gratuitous. So I picked something
 * smaller. If we come across an abbreviation bigger than this max, then we'll
 * error.)
 *
 * [#168]: https://github.com/BurntSushi/jiff/issues/168
 */
public val ABBREVIATION_MAX: Int = 30

// not part of Jiff's public API

/**
 * A type alias for centralizing the definition of a time zone abbreviation.
 *
 * Basically, this creates one single coherent place where we control the
 * length of a time zone abbreviation.
 */
public typealias Abbreviation = ArrayStr
