package io.github.kotlinmania.jiff.tz.db

import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.mem.UnresolvedTypeLayout
import io.github.kotlinmania.rustlang.core.mem.sizeOf

public class DbInlineTests {
    /**
     * This tests that the size of a time zone database is kept at a single
     * word.
     *
     * I think it would probably be okay to make this bigger if we had a
     * good reason to, but it seems sensible to put a road-block to avoid
     * accidentally increasing its size.
     */
    @kotlin.test.Test
    public fun timeZoneDatabaseSize() {
        run {
            val word = sizeOf<Int>(typeLayoutT = PrimitiveLayouts.USIZE32)
            check(word == sizeOf<TimeZoneDatabase>(typeLayoutT = UnresolvedTypeLayout<TimeZoneDatabase>()))
        }
    }
}
