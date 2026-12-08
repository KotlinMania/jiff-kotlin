// port-lint: source logging.rs
package io.github.kotlinmania.jiff.logging

private const val LOG_TEMPLATE: String = "{ \$(\$tt) * }"

private const val ERROR_TEMPLATE: String = "log(log.error(\$(\$tt) *))"

private const val WARN_TEMPLATE: String = "log(log.warn(\$(\$tt) *))"

private const val INFO_TEMPLATE: String = "log(log.info(\$(\$tt) *))"

private const val DEBUG_TEMPLATE: String = "log(log.debug(\$(\$tt) *))"

private const val TRACE_TEMPLATE: String = "log(log.trace(\$(\$tt) *))"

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
