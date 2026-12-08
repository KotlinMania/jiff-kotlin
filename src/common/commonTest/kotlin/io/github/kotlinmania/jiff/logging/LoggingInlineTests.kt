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
) : Log {
    public var field0: Unit
        get() = value
        set(v) {
            value = v
        }

    public open fun enabled(arg0: Metadata): Boolean {
        // We set the log level via log.setMaxLevel, so we don't need to
        // implement filtering here.
        return true
    }

    public open fun log(record: Record) {
        run {
            val matchVal = Pair(record.file(), record.line())
            when {
                matchVal.first != null && matchVal.second != null -> {
                    val file = matchVal.first
                    val line = matchVal.second
                    println("${record.level()}|${record.target()}|$file:$line: ${record.args()}")
                }
                matchVal.first != null && matchVal.second == null -> {
                    val file1 = matchVal.first
                    println("${record.level()}|${record.target()}|$file1: ${record.args()}")
                }
                else -> {
                    println("${record.level()}|${record.target()}: ${record.args()}")
                }
            }
        }
    }

    public open fun flush() {
        // We use eprintln which is flushed on every call.
    }

    public companion object {
        /**
         * Create a new logger that logs to stderr and initialize it as the
         * global logger. If there was a problem setting the logger, then an
         * error is returned.
         */
        public fun init(): Result<Unit, Error> {
            return run {
                when (val tryResult = setLogger(LOGGER).mapErr(Error::adhoc)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                setMaxLevel(LevelFilter.Trace)
                Result.Ok<Unit, Error>(Unit)
            }
        }
    }
}

public val LOGGER: Logger = Logger(Unit)
