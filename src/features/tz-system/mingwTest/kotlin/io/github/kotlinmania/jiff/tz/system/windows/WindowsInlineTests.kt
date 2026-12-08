package io.github.kotlinmania.jiff.tz.system.windows

import io.github.kotlinmania.jiff.logging.Logger
import io.github.kotlinmania.jiff.tz.db.db
import io.github.kotlinmania.rustlang.std.path.Path

public class WindowsInlineTests {
    @kotlin.test.Test
    public fun getTimeZoneNameWindowsDynamicTimeZone() {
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
