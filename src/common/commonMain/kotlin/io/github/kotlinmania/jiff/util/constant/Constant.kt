// port-lint: source util/constant.rs
package io.github.kotlinmania.jiff.util.constant

private const val UNWRAP_TEMPLATE: String = "when \$value { Some(value) -> value, None -> panic(\$msg), }"

/**
 * Unwrap an `Option<T>` in a `const` context.
 *
 * If it fails, panics with the given message.
 */

internal fun unwrap(value: String = "", msg: String = ""): String =
    arrayOf("\$value" to value, "\$msg" to msg).fold(UNWRAP_TEMPLATE) { acc0, (k0, v0) -> acc0.replace(k0, v0) }
