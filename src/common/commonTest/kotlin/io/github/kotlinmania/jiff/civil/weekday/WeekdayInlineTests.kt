// port-lint: tests civil/weekday.rs
package io.github.kotlinmania.jiff.civil.weekday

import io.github.kotlinmania.jiff.util.t.WeekdayZero
import io.github.kotlinmania.quickcheck.Gen

public fun arbitraryWeekday(g: Gen): Weekday {
    val offset = WeekdayZero.arbitrary(g)
    return Weekday.fromMondayZeroOffsetRanged(offset)
}

public fun Weekday.shrink(): Iterator<Weekday> = this.toMondayZeroOffsetRanged().shrink().map({ Weekday.fromMondayZeroOffsetRanged(it) })
