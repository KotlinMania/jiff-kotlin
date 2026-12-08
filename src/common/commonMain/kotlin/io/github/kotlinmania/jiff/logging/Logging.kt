// port-lint: source logging.rs
package io.github.kotlinmania.jiff.logging

internal const val CFG_FEATURE_STD: Boolean = true

private const val LOG_TEMPLATE: String = "{ \$(\$tt) * }"

private const val ERROR_TEMPLATE: String = "log(log.error(\$(\$tt) *))"

private const val WARN_TEMPLATE: String = "log(log.warn(\$(\$tt) *))"

private const val INFO_TEMPLATE: String = "log(log.info(\$(\$tt) *))"

private const val DEBUG_TEMPLATE: String = "log(log.debug(\$(\$tt) *))"

private const val TRACE_TEMPLATE: String = "log(log.trace(\$(\$tt) *))"

private const val DBG_TEMPLATE: String = "std.eprintln(\"[{}:{}:{}]\", file(), line(), column(),)"

private const val DBG_TEMPLATE_1: String = "when \$value { tmp -> { std.eprintln(\"[{}:{}:{}] {} = {:?}\", std.file(), std.line(), std.column(), std.stringify(\$value), tmp,); tmp } }"

internal fun log(tt: String = ""): String =
    LOG_TEMPLATE.replace("\$tt", tt)

internal fun error(tt: String = ""): String =
    ERROR_TEMPLATE.replace("\$tt", tt)

internal fun warn(tt: String = ""): String =
    WARN_TEMPLATE.replace("\$tt", tt)

internal fun info(tt: String = ""): String =
    INFO_TEMPLATE.replace("\$tt", tt)

internal fun debug(tt: String = ""): String =
    DEBUG_TEMPLATE.replace("\$tt", tt)

internal fun trace(tt: String = ""): String =
    TRACE_TEMPLATE.replace("\$tt", tt)

/**
 * A copy of std's `dbg` macro that doesn't do pretty printing.
 *
 * This is nice because we usually want more compact output in this crate.
 * Also, because we don't import std's prelude, we have to use `std.dbg`.
 * This macro definition makes it available as `dbg`.
 */

internal fun dbg(value: String = ""): String =
    if (CFG_FEATURE_STD) {
        when {
            value.isNotEmpty() -> DBG_TEMPLATE_1.replace("\$value", value)
            else -> DBG_TEMPLATE
        }
    } else {
        ""
    }
