// port-lint: source util/borrow.rs
package io.github.kotlinmania.jiff.util.borrow

// This module re-exports a "dumb" version of `std.borrow.Cow`.
//
// It doesn't have any of the generic goodness and doesn't support dynamically
// sized types. It's just either a `T` or a `T`.
//
// We have pretty simplistic needs, and we use this simpler type that works
// in core-only mode.

public sealed class DumbCow<T> {
    public data class Owned<T>(public var value: T) : DumbCow<T>()
    public data class Borrowed<T>(public var value: T) : DumbCow<T>()

    public open fun deref(): T =
        when (this) {
            is DumbCow.Owned<*> -> {
                val (t) = this as DumbCow.Owned<T>
                t
            }
            is DumbCow.Borrowed<*> -> {
                val (t1) = this as DumbCow.Borrowed<T>
                t1
            }
        }

    public open fun fmt(f: StringBuilder) {
        f.append((Deref.deref(this)).toString())
    }
}

/**
 * A `Cow`, but can be used in core-only mode.
 *
 * In core-only, the `Owned` variant doesn't exist.
 */
public sealed class StringCow {
    public data class Owned(public var value: String) : StringCow()
    public data class Borrowed(public var value: String) : StringCow()

    public fun rustEquals(other: StringCow): Boolean = this == other

    /**
     * Returns this `String` or `String` as a `String`.
     *
     * Like `std.borrow.Cow`, the scope of the string slice returned
     * is tied to `StringCow`, and _not_ the original scope of the string
     * slice.
     */
    public open fun asStr(): String =
        when (this) {
            is StringCow.Owned -> {
                val (s) = this as StringCow.Owned<*>
                s
            }
            is StringCow.Borrowed -> {
                val (s1) = this as StringCow.Borrowed<*>
                s1
            }
        }

    /**
     * Converts this cow into an "owned" variant, copying if necessary.
     *
     * If this cow is already an "owned" variant, then this is a no-op.
     */
    public open fun intoOwned(): StringCow =
        when (this) {
            is StringCow.Owned -> {
                val (string) = this as StringCow.Owned<*>
                StringCow.Owned(string)
            }
            is StringCow.Borrowed -> {
                val (string1) = this as StringCow.Borrowed<*>
                StringCow.Owned(string1.toString())
            }
        }

    public open fun deref(): String = this.asStr()

    public open fun fmt(f: StringBuilder) {
        f.append((this.asStr()).toString())
    }

    public companion object {
        public fun from(string: String): StringCow = StringCow.Owned(string)

        public fun fromString(string: String): StringCow = StringCow.Borrowed(string)
    }
}
