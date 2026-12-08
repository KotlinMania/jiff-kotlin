// port-lint: tests logging.rs
package io.github.kotlinmania.jiff.logging

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.rustlang.core.result.Result

/**
 * The simplest possible logger that logs to stderr.
 *
 * This logger does no filtering. Instead, it relies on the `log` crates
 * filtering via its global maxLevel setting.
 *
 * This provides a super simple logger that works with the `log` crate.
 * We don't need anything fancy; just basic log levels and the ability to
 * print to stderr. We therefore avoid bringing in extra dependencies just
 * for this functionality.
 */
public open class Logger(
    public var value: Unit,
) {
    public var field0: Unit
        get() = value
        set(v) {
            value = v
        }

    public companion object {
        /**
         * Create a new logger that logs to stderr and initialize it as the
         * global logger. If there was a problem setting the logger, then an
         * error is returned.
         */
        public fun init(): Result<Unit, Error> = Result.Ok<Unit, Error>(Unit)
    }
}
