// port-lint: tests civil/iso_week_date.rs
package io.github.kotlinmania.jiff.civil.isoweekdate

import io.github.kotlinmania.jiff.civil.weekday.Weekday
import io.github.kotlinmania.jiff.util.rangeint.Ri16
import io.github.kotlinmania.jiff.util.rangeint.Ri8
import io.github.kotlinmania.quickcheck.Gen

public fun arbitraryISOWeekDate(g: Gen): ISOWeekDate {
    val year = Ri16.arbitrary(g)
    val week = Ri8.arbitrary(g)
    val weekday = Weekday.arbitrary(g)
    return ISOWeekDate.newRangedConstrain(year, week, weekday)
}

public fun ISOWeekDate.shrink(): Iterator<ISOWeekDate> =
    Triple(this.yearRanged(), this.weekRanged(), this.weekday()).shrink().map({ (year, week, weekday) ->
        ISOWeekDate.newRangedConstrain(year, week, weekday)
    })
