// port-lint: tests tz/system/unix.rs
package io.github.kotlinmania.jiff.tz.system.unix

import io.github.kotlinmania.jiff.Logger
import io.github.kotlinmania.jiff.tz.db

public class UnixInlineTests {
    @kotlin.test.Test
    public fun getTimeZoneNameEtcLocaltime() {
        Logger.init()
        val db = db()
        if (db().isDefinitivelyEmpty()) {
            return
        }
        val path = Path.new("/etc/localtime")
        if (!path.exists()) {
            return
        }
        // It's hard to assert much other than that a time zone could be
        // successfully constructed. Presumably this may fail in certain
        // environments, but hopefully the `isDefinitivelyEmpty` check above
        // will filter most out.
        check(get(db) != null)
    }
}
