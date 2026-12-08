// port-lint: source util/borrow.rs
package io.github.kotlinmania.jiff.util.borrow

import io.github.kotlinmania.rustlang.core.fmt.Error
import io.github.kotlinmania.rustlang.core.ops.deref.Deref
import io.github.kotlinmania.rustlang.core.result.Result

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
            is DumbCow.Owned -> {
                val (t) = this
                t
            }
            is DumbCow.Borrowed -> {
                val (t1) = this
                t1
            }
        }

    public open fun fmt(f: StringBuilder): Result<Unit, Error> = run { f.append((Deref.deref(this)).toString()); Result.Ok<Unit, Error>(Unit) }
}

/**
 * A `Cow`, but can be used in core-only mode.
 *
 * In core-only, the `Owned` variant doesn't exist.
 */
public sealed class StringCow {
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
            is StringCow.Borrowed -> {
                val (s) = this
                s
            }
        }

    public open fun deref(): String = this.asStr()

    public open fun fmt(f: StringBuilder): Result<Unit, Error> = run { f.append(this.asStr()); Result.Ok<Unit, Error>(Unit) }

    public companion object {
        public fun from(string: String): StringCow = StringCow.Borrowed(string)
    }
}
