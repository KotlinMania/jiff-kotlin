// port-lint: source error.rs
package io.github.kotlinmania.jiff.error

import io.github.kotlinmania.jiff.util.sync.Arc
import io.github.kotlinmania.rustlang.core.I128
import io.github.kotlinmania.rustlang.core.cmp.max
import io.github.kotlinmania.rustlang.core.cmp.min
import io.github.kotlinmania.rustlang.core.fmt.DebugStruct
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

    /**
     * Contextualizes this error by associating the given file path with it.
     *
     * This is a convenience routine for calling `Error.context` with a
     * `FilePathError`.
     *
     * This is only available when the `std` feature is enabled.
     */
    public open fun path(path: Any): Error {
        val err = Error.from(ErrorKind.FilePath(FilePathError(path = path.into())))
        return this.context(err)
    }

    public open fun fmt(f: StringBuilder) {
        run {
            var err = this
            while (true) {
                val inner = err.inner ?: run {
                    f.append("unknown jiff error")
                    break
                }
                f.append("${inner.kind}")
                err = when (val matchVal = inner.cause) {
                    null -> { break }
                    else -> {
                        val err1 = matchVal
                        err1
                    }
                }
                f.append(": ")
            }
        }
    }

    public open fun fmtDebug(f: StringBuilder) {
        if (!f.alternate()) {
            f.append((this).toString())
        } else {
            val inner = this.inner ?: return DebugStruct(f, "Error").field("kind", "None").finish()
            DebugStruct(f, "Error").field("kind", inner.kind).field("cause", inner.cause).finish()
        }
    }

    public override fun intoError(): Error = this

    public override fun context(consequent: IntoError): Error =
        run {
            var err = consequent.intoError()
            if (err.inner == null) {
                err = Error.adhocFromArgs("unknown jiff error")
            }
            val inner = err.inner.asMut().unwrap()
            check(inner.cause == null) { "cause of consequence must be `None`" }
            // OK because we just created this error so the Arc
            // has one reference.
            Arc.getMut(inner).unwrap().cause = this
            err
        }

    public override fun <E : IntoError> withContext(consequent: () -> E): Error =
        run {
            var err = consequent().intoError()
            if (err.inner == null) {
                err = Error.adhocFromArgs("unknown jiff error")
            }
            val inner = err.inner.asMut().unwrap()
            check(inner.cause == null) { "cause of consequence must be `None`" }
            // OK because we just created this error so the Arc
            // has one reference.
            Arc.getMut(inner).unwrap().cause = this
            err
        }

    public companion object {
        /**
         * Creates a new "ad hoc" error value.
         *
         * An ad hoc error value is just an opaque string. In theory we should
         * avoid creating such error values, but in practice, they are extremely
         * convenient. And the alternative is quite brutal given the varied ways
         * in which things in a datetime library can fail. (Especially parsing
         * errors.)
         */
        public fun adhoc(message: Any): Error = Error.from(ErrorKind.Adhoc(AdhocError.fromDisplay(message)))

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

        /**
         * A convenience constructor for building an I/O error.
         *
         * This returns an error that is just a simple wrapper around the
         * `std.io.Error` type. In general, callers should alwasys attach some
         * kind of context to this error (like a file path).
         *
         * This is only available when the `std` feature is enabled.
         */
        public fun io(err: Error): Error = Error.from(ErrorKind.IO(IOError(err = err)))

        public fun from(kind: ErrorKind): Error = Error(inner = ErrorInner(kind = kind, cause = null))
    }
}

public open class ErrorInner(
    public var kind: ErrorKind,
    public var cause: Error?,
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

    public open fun fmt(f: StringBuilder) {
        when (this) {
            is ErrorKind.Adhoc -> {
                val (msg) = this as ErrorKind.Adhoc
                msg.fmt(f)
            }
            is ErrorKind.Range -> {
                val (err) = this as ErrorKind.Range
                err.fmt(f)
            }
            is ErrorKind.Shared -> {
                val (err1) = this as ErrorKind.Shared
                err1.fmt(f)
            }
            is ErrorKind.FilePath -> {
                val (err2) = this as ErrorKind.FilePath
                err2.fmt(f)
            }
            is ErrorKind.IO -> {
                val (err3) = this as ErrorKind.IO
                err3.fmt(f)
            }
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
) : Error {
    public open fun fmt(f: StringBuilder) {
        f.append((this.message).toString())
    }

    public open fun fmtDebug(f: StringBuilder) {
        f.append((this.message).toString())
    }

    public companion object {
        public fun fromDisplay(message: Any): AdhocError {
            val message1 = message.toString().intoBoxedStr()
            return AdhocError(message = message1)
        }

        public fun fromArgs(message: Arguments): AdhocError = AdhocError.fromDisplay(message)

        public fun fromStaticStr(message: String): AdhocError = AdhocError.fromDisplay(message)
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
    public var given: I128,
    public var min: I128,
    public var max: I128,
) : Error {
    public open fun fmt(f: StringBuilder) {
        run {
            val what = this.what
            val given = this.given
            val min = this.min
            val max = this.max
            f.append("parameter '$what' with value $given is not in the required range of $min..=$max")
        }
    }

    public companion object {
        public fun new(what: String, given: Any, min: Any, max: Any): RangeError = RangeError(what = what, given = given.into(), min = min.into(), max = max.into())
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
public open class IOError(
    public var err: Error,
) : Error {
    public open fun fmt(f: StringBuilder) {
        f.append("${this.err}")
    }

    public open fun fmtDebug(f: StringBuilder) {
        DebugStruct(f, "IOError").field("err", this.err).finish()
    }

    public companion object {
        public fun from(err: Error): IOError = IOError(err = err)
    }
}

public open class FilePathError(
    public var path: PathBuf,
) : Error {
    public open fun fmt(f: StringBuilder) {
        f.append("${this.path.display()}")
    }

    public open fun fmtDebug(f: StringBuilder) {
        DebugStruct(f, "FilePathError").field("path", this.path).finish()
    }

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
