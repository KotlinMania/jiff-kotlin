// port-lint: source shared/util/error.rs
package io.github.kotlinmania.jiff.shared.util.error

import io.github.kotlinmania.rustlang.core.fmt.Arguments
import io.github.kotlinmania.rustlang.core.result.Result

/**
 * An error that can be returned when parsing.
 */
public open class Error(
    // only-jiff-start
    public var message: String,
) {
    public open fun clone(): Error = Error(message)

    public open fun fmt(f: StringBuilder): Result<Unit, io.github.kotlinmania.rustlang.core.fmt.Error> = run { f.append(this.message); Result.Ok<Unit, io.github.kotlinmania.rustlang.core.fmt.Error>(Unit) }

    public companion object {
        public fun fromArgs(message: Arguments): Error {
            // only-jiff-start
            return run {
                val message1 = message.asStr().unwrapOr("unknown Jiff error (better error messages require enabling the `alloc` feature for the `jiff` crate)")
                Error(message = message1)
            }
            // only-jiff-end
        }
    }
}
