// port-lint: tests tz/db/concatenated/enabled.rs
package io.github.kotlinmania.jiff.tz.db.concatenated.enabled

import io.github.kotlinmania.jiff.Logger
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.rustlang.core.result.Result

public class EnabledInlineTests {
    /**
     * DEBUG COMMAND
     *
     * Takes environment variable `JIFF_DEBUG_ZONEINFO_DIR` as input and
     * prints a list of all time zone names in the directory (one per line).
     *
     * Callers may also set `RUST_LOG` to get extra debugging output.
     */
    @kotlin.test.Test
    public fun debugTzdataList(): Result<Unit> {
        val ENV: String = "JIFF_DEBUG_CONCATENATED_TZDATA"
        Logger.init()
        val value = varOs(ENV) ?: return Result.Ok(Unit)
        val path = PathBuf.from(value)
        val db = when (val tryResult = Database.fromPath(path)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        for (name in db.available()) {
            println("$name")
        }
        return Result.Ok<Unit, Error>(Unit)
    }
}
