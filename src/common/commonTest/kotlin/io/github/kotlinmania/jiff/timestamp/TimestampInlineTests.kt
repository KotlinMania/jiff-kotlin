// port-lint: tests timestamp.rs
package io.github.kotlinmania.jiff.timestamp

import io.github.kotlinmania.jiff.civil.date.Date
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.civil.time.Time
import io.github.kotlinmania.rustlang.core.result.Result

// Omitted quickcheck/rand property test items pending quickcheck-kotlin / rand-kotlin port (Hermes Kanban card 19971811).

// Omitted quickcheck/rand property test items pending quickcheck-kotlin / rand-kotlin port (Hermes Kanban card 19971811).

public fun mkdt(year: Short, month: Byte, day: Byte, hour: Byte, minute: Byte, second: Byte, nano: Int): DateTime {
    val date = Date.new(year, month, day).unwrap()
    val time = Time.new(hour, minute, second, nano).unwrap()
    return DateTime.fromParts(date, time)
}
