// port-lint: source error.rs
package io.github.kotlinmania.jiff.error

import io.github.kotlinmania.rustlang.core.fmt.Arguments
import io.github.kotlinmania.rustlang.core.fmt.DebugStruct
import io.github.kotlinmania.rustlang.core.fmt.fmt
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.jiff.shared.util.error.Error as SharedError

// Creates a new ad hoc error with no causal chain.
//
// This accepts the same arguments as the `format` macro. The error it
// creates is just a wrapper around the string created by `format`.

/**
 * An error that can occur in this crate.
 *
 * The most common type of error is a result of overflow. But other errors
 * exist as well:
 *
 * * Time zone database lookup failure.
 * * Configuration problem. (For example, trying to round a span with calendar
 * units without providing a relative datetime.)
 * * An I/O error as a result of trying to open a time zone database from a
 * directory via
 * [`TimeZoneDatabase.fromDir`](tz.TimeZoneDatabase.fromDir).
 * * Parse errors.
 *
 * # Introspection is limited
 *
 * Other than implementing the [std.error.Error] trait when the
 * `std` feature is enabled, the [core.fmt.Debug] trait and the
 * [core.fmt.Display] trait, this error type currently provides no
 * introspection capabilities.
 *
 * # Design
 *
 * This crate follows the "One True God Error Type Pattern," where only one
 * error type exists for a variety of different operations. This design was
 * chosen after attempting to provide finer grained error types. But finer
 * grained error types proved difficult in the face of composition.
 *
 * More about this design choice can be found in a GitHub issue
 * [about error types].
 *
 * [about error types]: https://github.com/BurntSushi/jiff/issues/8
 */
public open class Error(
    /**
     * The internal representation of an error.
     *
     * This is in an `Arc` to make an `Error` cloneable. It could otherwise
     * be automatically cloneable, but it embeds a `std.io.Error` when the
     * `std` feature is enabled, which isn't cloneable.
     *
     * This also makes clones cheap. And it also make the size of error equal
     * to one word (although a `Holder` would achieve that last goal). This is
     * why we put the `Arc` here instead of on `std.io.Error` directly.
     */
    public var inner: ErrorInner?,
) : IntoError, ErrorContext<Error> {
    public open fun clone(): Error = Error(inner)

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> =
        when (val matchVal = this.inner) {
            null -> run { f.append("unknown jiff error"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            else -> {
                val inner = matchVal
                run { f.append("${inner.kind}"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            }
        }

    public open fun fmtDebug(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> {
        return if (!f.alternate()) {
            run { f.append((this).toString()); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
        } else {
            val inner = this.inner ?: return run { DebugStruct(f, "Error").field("kind", "None").finish(); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
            DebugStruct(f, "Error").field("kind", inner.kind).finish()
        }
    }

    public override fun intoError(): Error = this

    public override fun context(consequent: IntoError): Error = consequent.intoError()

    public override fun <E : IntoError> withContext(consequent: () -> E): Error = consequent().intoError()

    public companion object {
        /**
         * Like `Error.adhoc`, but accepts a `core.fmt.Arguments`.
         *
         * This is used with the `err` macro so that we can thread a
         * `core.fmt.Arguments` down. This lets us extract a `String`
         * from some messages in core-only mode and provide somewhat decent error
         * messages in some cases.
         */
        public fun adhocFromArgs(message: Arguments): Error = Error.from(ErrorKind.Adhoc(AdhocError.fromArgs(message)))

        /**
         * Like `Error.adhoc`, but creates an error from a `String`
         * directly.
         *
         * This is useful in contexts where you know you have a `String`,
         * and avoids relying on `alloc`-only routines like `Error.adhoc`.
         */
        public fun adhocFromStaticStr(message: String): Error = Error.from(ErrorKind.Adhoc(AdhocError.fromStaticStr(message)))

        /**
         * Creates a new error indicating that a `given` value is out of the
         * specified `min ..= max` range. The given `what` label is used in the
         * error message as a human readable description of what exactly is out
         * of range. (e.g., "seconds")
         */
        public fun range(what: String, given: Any, min: Any, max: Any): Error = Error.from(ErrorKind.Range(RangeError.new(what, given, min, max)))

        /**
         * Creates a new error from the special "shared" error type.
         */
        public fun shared(err: SharedError): Error = Error.from(ErrorKind.Shared(err))

        public fun from(kind: ErrorKind): Error = Error(inner = ErrorInner(kind = kind))
    }
}

public open class ErrorInner(
    public var kind: ErrorKind,
) {
    public companion object
}

/**
 * The underlying kind of a [Error].
 */
public sealed class ErrorKind {
    /**
     * An ad hoc error that is constructed from anything that implements
     * the `core.fmt.Display` trait.
     *
     * In theory we try to avoid these, but they tend to be awfully
     * convenient. In practice, we use them a lot, and only use a structured
     * representation when a lot of different error cases fit neatly into a
     * structure (like range errors).
     */
    public data class Adhoc(public var value: AdhocError) : ErrorKind()
    /**
     * An error that occurs when a number is not within its allowed range.
     *
     * This can occur directly as a result of a number provided by the caller
     * of a public API, or as a result of an operation on a number that
     * results in it being out of range.
     */
    public data class Range(public var value: RangeError) : ErrorKind()
    /**
     * An error that occurs within `jiff.shared`.
     *
     * It has its own error type to avoid bringing in this much bigger error
     * type.
     */
    public data class Shared(public var value: SharedError) : ErrorKind()
    // not used in some feature configs

    /**
     * An error associated with a file path.
     *
     * This is generally expected to always have a cause attached to it
     * explaining what went wrong. The error variant is just a path to make
     * it composable with other error types.
     *
     * The cause is typically `Adhoc` or `IO`.
     *
     * When `std` is not enabled, this variant can never be constructed.
     */
    public data class FilePath(public var value: FilePathError) : ErrorKind()
    // not used in some feature configs

    /**
     * An error that occurs when interacting with the file system.
     *
     * This is effectively a wrapper around `std.io.Error` coupled with a
     * `std.path.PathBuf`.
     *
     * When `std` is not enabled, this variant can never be constructed.
     */
    public data class IO(public var value: IOError) : ErrorKind()

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> =
        when (this) {
            is ErrorKind.Adhoc -> {
                val (msg) = this
                msg.fmt(f)
            }
            is ErrorKind.Range -> {
                val (err) = this
                err.fmt(f)
            }
            is ErrorKind.Shared -> {
                val (err1) = this
                err1.fmt(f)
            }
            is ErrorKind.FilePath -> {
                val (err2) = this
                err2.fmt(f)
            }
            is ErrorKind.IO -> {
                val (err3) = this
                err3.fmt(f)
            }
        }
}

/**
 * A generic error message.
 *
 * This somewhat unfortunately represents most of the errors in Jiff. When I
 * first started building Jiff, I had a goal of making every error structured.
 * But this ended up being a ton of work, and I find it much easier and nicer
 * for error messages to be embedded where they occur.
 */
public open class AdhocError(
    public var message: String,
) {
    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = run { f.append(this.message); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }

    public open fun fmtDebug(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = run { f.append(this.message); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }

    public companion object {
        public fun fromArgs(message: Arguments): AdhocError =
            run {
                val message1 = message.asStr().unwrapOr("unknown Jiff error (better error messages require enabling the `alloc` feature for the `jiff` crate)")
                AdhocError.fromStaticStr(message1)
            }

        public fun fromStaticStr(message: String): AdhocError = AdhocError(message = message)
    }
}

/**
 * An error that occurs when an input value is out of bounds.
 *
 * The error message produced by this type will include a name describing
 * which input was out of bounds, the value given and its minimum and maximum
 * allowed values.
 */
public open class RangeError(
    public var what: String,
) {
    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> =
        run {
            val what = this.what
            run { f.append("parameter '$what' is not in the required range"); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }
        }

    public companion object {
        public fun new(what: String, given: Any, min: Any, max: Any): RangeError = RangeError(what = what)
    }
}

/**
 * A `std.io.Error`.
 *
 * This type is itself always available, even when the `std` feature is not
 * enabled. When `std` is not enabled, a value of this type can never be
 * constructed.
 *
 * Otherwise, this type is a simple wrapper around `std.io.Error`. Its
 * purpose is to encapsulate the conditional compilation based on the `std`
 * feature.
 */
public open class IOError {
    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = f.append("<BUG: SHOULD NOT EXIST>")

    public open fun fmtDebug(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = f.append("<BUG: SHOULD NOT EXIST>")

    public companion object
}

public open class FilePathError {
    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = f.append("<BUG: SHOULD NOT EXIST>")

    public open fun fmtDebug(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = f.append("<BUG: SHOULD NOT EXIST>")

    public companion object
}

/**
 * A simple trait to encapsulate automatic conversion to `Error`.
 *
 * This trait basically exists to make `Error.context` work without needing
 * to rely on public `From` impls. For example, without this trait, we might
 * otherwise write `implementation From<String> for Error`. But this would make it part
 * of the public API. Which... maybe we should do, but at time of writing,
 * I'm starting very conservative so that we can evolve errors in semver
 * compatible ways.
 */
public interface IntoError {
    public fun intoError(): Error
}

public fun String.intoError(): Error = Error.adhocFromStaticStr(this)

/**
 * A trait for contextualizing error values.
 *
 * This makes it easy to contextualize either `Error` or `Result<T, Error>`.
 * Specifically, in the latter case, it absolves one of the need to call
 * `mapErr` everywhere one wants to add context to an error.
 *
 * This trick was borrowed from `anyhow`.
 */
public interface ErrorContext<T> {
    /**
     * Contextualize the given consequent error with this (`self`) error as
     * the cause.
     *
     * This is equivalent to saying that "consequent is caused by self."
     *
     * Note that if an `Error` is given for `kind`, then this panics if it has
     * a cause. (Because the cause would otherwise be dropped. An error causal
     * chain is just a linked list, not a tree.)
     */
    public fun context(consequent: IntoError): T

    /**
     * Like `context`, but hides error construction within a closure.
     *
     * This is useful if the creation of the consequent error is not otherwise
     * guarded and when error construction is potentially "costly" (i.e., it
     * allocates). The closure avoids paying the cost of contextual error
     * creation in the happy path.
     *
     * Usually this only makes sense to use on a `Result<T, Error>`, otherwise
     * the closure is just executed immediately anyway.
     */
    public fun <E : IntoError> withContext(consequent: () -> E): T
}

public fun <T> Result<T, Error>.context(consequent: IntoError): Result<T, Error> = this.mapErr({ err -> err.context(consequent) })

public fun <T, E : IntoError> Result<T, Error>.withContext(consequent: () -> E): Result<T, Error> = this.mapErr({ err -> err.withContext(consequent) })
