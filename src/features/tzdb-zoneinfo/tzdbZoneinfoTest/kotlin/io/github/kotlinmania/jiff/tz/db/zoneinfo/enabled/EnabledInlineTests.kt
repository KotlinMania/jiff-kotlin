// port-lint: tests tz/db/zoneinfo/enabled.rs
package io.github.kotlinmania.jiff.tz.db.zoneinfo.enabled

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.logging.Logger
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.std.env.varOs
import io.github.kotlinmania.rustlang.std.ffi.OsStr
import io.github.kotlinmania.rustlang.std.path.PathBuf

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
    public fun debugZoneinfoWalk(): io.github.kotlinmania.anyhow.Result<Unit> {
        val ENV: String = "JIFF_DEBUG_ZONEINFO_DIR"
        Logger.init()
        val value = varOs(OsStr.new(ENV)) ?: return Result.Ok(Unit)
        val dir = PathBuf.from(value)
        val names = when (val tryResult = walk(dir)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        for (n in names) {
            println("${n.inner.original}")
        }
        return Result.Ok<Unit, Error>(Unit)
    }
}
