// port-lint: source fmt/friendly/parser_label.rs
package io.github.kotlinmania.jiff.fmt.friendly.parserlabel

import io.github.kotlinmania.jiff.span.Unit

public fun find(haystack: List<UByte>): Pair<Unit, Int>? =
    when {
        haystack.size >= 12 && haystack[0] == 109u.toUByte() && haystack[1] == 105u.toUByte() && haystack[2] == 108u.toUByte() && haystack[3] == 108u.toUByte() && haystack[4] == 105u.toUByte() && haystack[5] == 115u.toUByte() && haystack[6] == 101u.toUByte() && haystack[7] == 99u.toUByte() && haystack[8] == 111u.toUByte() && haystack[9] == 110u.toUByte() && haystack[10] == 100u.toUByte() && haystack[11] == 115u.toUByte() -> {
            Pair(Unit.Millisecond, 12)
        }
        haystack.size >= 12 && haystack[0] == 109u.toUByte() && haystack[1] == 105u.toUByte() && haystack[2] == 99u.toUByte() && haystack[3] == 114u.toUByte() && haystack[4] == 111u.toUByte() && haystack[5] == 115u.toUByte() && haystack[6] == 101u.toUByte() && haystack[7] == 99u.toUByte() && haystack[8] == 111u.toUByte() && haystack[9] == 110u.toUByte() && haystack[10] == 100u.toUByte() && haystack[11] == 115u.toUByte() -> {
            Pair(Unit.Microsecond, 12)
        }
        haystack.size >= 11 && haystack[0] == 110u.toUByte() && haystack[1] == 97u.toUByte() && haystack[2] == 110u.toUByte() && haystack[3] == 111u.toUByte() && haystack[4] == 115u.toUByte() && haystack[5] == 101u.toUByte() && haystack[6] == 99u.toUByte() && haystack[7] == 111u.toUByte() && haystack[8] == 110u.toUByte() && haystack[9] == 100u.toUByte() && haystack[10] == 115u.toUByte() -> {
            Pair(Unit.Nanosecond, 11)
        }
        haystack.size >= 11 && haystack[0] == 109u.toUByte() && haystack[1] == 105u.toUByte() && haystack[2] == 108u.toUByte() && haystack[3] == 108u.toUByte() && haystack[4] == 105u.toUByte() && haystack[5] == 115u.toUByte() && haystack[6] == 101u.toUByte() && haystack[7] == 99u.toUByte() && haystack[8] == 111u.toUByte() && haystack[9] == 110u.toUByte() && haystack[10] == 100u.toUByte() -> {
            Pair(Unit.Millisecond, 11)
        }
        haystack.size >= 11 && haystack[0] == 109u.toUByte() && haystack[1] == 105u.toUByte() && haystack[2] == 99u.toUByte() && haystack[3] == 114u.toUByte() && haystack[4] == 111u.toUByte() && haystack[5] == 115u.toUByte() && haystack[6] == 101u.toUByte() && haystack[7] == 99u.toUByte() && haystack[8] == 111u.toUByte() && haystack[9] == 110u.toUByte() && haystack[10] == 100u.toUByte() -> {
            Pair(Unit.Microsecond, 11)
        }
        haystack.size >= 10 && haystack[0] == 110u.toUByte() && haystack[1] == 97u.toUByte() && haystack[2] == 110u.toUByte() && haystack[3] == 111u.toUByte() && haystack[4] == 115u.toUByte() && haystack[5] == 101u.toUByte() && haystack[6] == 99u.toUByte() && haystack[7] == 111u.toUByte() && haystack[8] == 110u.toUByte() && haystack[9] == 100u.toUByte() -> {
            Pair(Unit.Nanosecond, 10)
        }
        haystack.size >= 7 && haystack[0] == 115u.toUByte() && haystack[1] == 101u.toUByte() && haystack[2] == 99u.toUByte() && haystack[3] == 111u.toUByte() && haystack[4] == 110u.toUByte() && haystack[5] == 100u.toUByte() && haystack[6] == 115u.toUByte() -> {
            Pair(Unit.Second, 7)
        }
        haystack.size >= 7 && haystack[0] == 109u.toUByte() && haystack[1] == 105u.toUByte() && haystack[2] == 110u.toUByte() && haystack[3] == 117u.toUByte() && haystack[4] == 116u.toUByte() && haystack[5] == 101u.toUByte() && haystack[6] == 115u.toUByte() -> {
            Pair(Unit.Minute, 7)
        }
        haystack.size >= 6 && haystack[0] == 194u.toUByte() && haystack[1] == 181u.toUByte() && haystack[2] == 115u.toUByte() && haystack[3] == 101u.toUByte() && haystack[4] == 99u.toUByte() && haystack[5] == 115u.toUByte() -> {
            Pair(Unit.Microsecond, 6)
        }
        haystack.size >= 6 && haystack[0] == 115u.toUByte() && haystack[1] == 101u.toUByte() && haystack[2] == 99u.toUByte() && haystack[3] == 111u.toUByte() && haystack[4] == 110u.toUByte() && haystack[5] == 100u.toUByte() -> Pair(Unit.Second, 6)
        haystack.size >= 6 && haystack[0] == 109u.toUByte() && haystack[1] == 111u.toUByte() && haystack[2] == 110u.toUByte() && haystack[3] == 116u.toUByte() && haystack[4] == 104u.toUByte() && haystack[5] == 115u.toUByte() -> Pair(Unit.Month, 6)
        haystack.size >= 6 && haystack[0] == 109u.toUByte() && haystack[1] == 105u.toUByte() && haystack[2] == 110u.toUByte() && haystack[3] == 117u.toUByte() && haystack[4] == 116u.toUByte() && haystack[5] == 101u.toUByte() -> Pair(Unit.Minute, 6)
        haystack.size >= 6 && haystack[0] == 109u.toUByte() && haystack[1] == 105u.toUByte() && haystack[2] == 108u.toUByte() && haystack[3] == 108u.toUByte() && haystack[4] == 105u.toUByte() && haystack[5] == 115u.toUByte() -> {
            Pair(Unit.Millisecond, 6)
        }
        haystack.size >= 6 && haystack[0] == 109u.toUByte() && haystack[1] == 105u.toUByte() && haystack[2] == 99u.toUByte() && haystack[3] == 114u.toUByte() && haystack[4] == 111u.toUByte() && haystack[5] == 115u.toUByte() -> {
            Pair(Unit.Microsecond, 6)
        }
        haystack.size >= 5 && haystack[0] == 194u.toUByte() && haystack[1] == 181u.toUByte() && haystack[2] == 115u.toUByte() && haystack[3] == 101u.toUByte() && haystack[4] == 99u.toUByte() -> {
            Pair(Unit.Microsecond, 5)
        }
        haystack.size >= 5 && haystack[0] == 121u.toUByte() && haystack[1] == 101u.toUByte() && haystack[2] == 97u.toUByte() && haystack[3] == 114u.toUByte() && haystack[4] == 115u.toUByte() -> Pair(Unit.Year, 5)
        haystack.size >= 5 && haystack[0] == 119u.toUByte() && haystack[1] == 101u.toUByte() && haystack[2] == 101u.toUByte() && haystack[3] == 107u.toUByte() && haystack[4] == 115u.toUByte() -> Pair(Unit.Week, 5)
        haystack.size >= 5 && haystack[0] == 117u.toUByte() && haystack[1] == 115u.toUByte() && haystack[2] == 101u.toUByte() && haystack[3] == 99u.toUByte() && haystack[4] == 115u.toUByte() -> Pair(Unit.Microsecond, 5)
        haystack.size >= 5 && haystack[0] == 110u.toUByte() && haystack[1] == 115u.toUByte() && haystack[2] == 101u.toUByte() && haystack[3] == 99u.toUByte() && haystack[4] == 115u.toUByte() -> Pair(Unit.Nanosecond, 5)
        haystack.size >= 5 && haystack[0] == 110u.toUByte() && haystack[1] == 97u.toUByte() && haystack[2] == 110u.toUByte() && haystack[3] == 111u.toUByte() && haystack[4] == 115u.toUByte() -> Pair(Unit.Nanosecond, 5)
        haystack.size >= 5 && haystack[0] == 109u.toUByte() && haystack[1] == 115u.toUByte() && haystack[2] == 101u.toUByte() && haystack[3] == 99u.toUByte() && haystack[4] == 115u.toUByte() -> Pair(Unit.Millisecond, 5)
        haystack.size >= 5 && haystack[0] == 109u.toUByte() && haystack[1] == 111u.toUByte() && haystack[2] == 110u.toUByte() && haystack[3] == 116u.toUByte() && haystack[4] == 104u.toUByte() -> Pair(Unit.Month, 5)
        haystack.size >= 5 && haystack[0] == 109u.toUByte() && haystack[1] == 105u.toUByte() && haystack[2] == 108u.toUByte() && haystack[3] == 108u.toUByte() && haystack[4] == 105u.toUByte() -> Pair(Unit.Millisecond, 5)
        haystack.size >= 5 && haystack[0] == 109u.toUByte() && haystack[1] == 105u.toUByte() && haystack[2] == 99u.toUByte() && haystack[3] == 114u.toUByte() && haystack[4] == 111u.toUByte() -> Pair(Unit.Microsecond, 5)
        haystack.size >= 5 && haystack[0] == 104u.toUByte() && haystack[1] == 111u.toUByte() && haystack[2] == 117u.toUByte() && haystack[3] == 114u.toUByte() && haystack[4] == 115u.toUByte() -> Pair(Unit.Hour, 5)
        haystack.size >= 4 && haystack[0] == 121u.toUByte() && haystack[1] == 101u.toUByte() && haystack[2] == 97u.toUByte() && haystack[3] == 114u.toUByte() -> Pair(Unit.Year, 4)
        haystack.size >= 4 && haystack[0] == 119u.toUByte() && haystack[1] == 101u.toUByte() && haystack[2] == 101u.toUByte() && haystack[3] == 107u.toUByte() -> Pair(Unit.Week, 4)
        haystack.size >= 4 && haystack[0] == 117u.toUByte() && haystack[1] == 115u.toUByte() && haystack[2] == 101u.toUByte() && haystack[3] == 99u.toUByte() -> Pair(Unit.Microsecond, 4)
        haystack.size >= 4 && haystack[0] == 115u.toUByte() && haystack[1] == 101u.toUByte() && haystack[2] == 99u.toUByte() && haystack[3] == 115u.toUByte() -> Pair(Unit.Second, 4)
        haystack.size >= 4 && haystack[0] == 110u.toUByte() && haystack[1] == 115u.toUByte() && haystack[2] == 101u.toUByte() && haystack[3] == 99u.toUByte() -> Pair(Unit.Nanosecond, 4)
        haystack.size >= 4 && haystack[0] == 110u.toUByte() && haystack[1] == 97u.toUByte() && haystack[2] == 110u.toUByte() && haystack[3] == 111u.toUByte() -> Pair(Unit.Nanosecond, 4)
        haystack.size >= 4 && haystack[0] == 109u.toUByte() && haystack[1] == 115u.toUByte() && haystack[2] == 101u.toUByte() && haystack[3] == 99u.toUByte() -> Pair(Unit.Millisecond, 4)
        haystack.size >= 4 && haystack[0] == 109u.toUByte() && haystack[1] == 105u.toUByte() && haystack[2] == 110u.toUByte() && haystack[3] == 115u.toUByte() -> Pair(Unit.Minute, 4)
        haystack.size >= 4 && haystack[0] == 104u.toUByte() && haystack[1] == 111u.toUByte() && haystack[2] == 117u.toUByte() && haystack[3] == 114u.toUByte() -> Pair(Unit.Hour, 4)
        haystack.size >= 4 && haystack[0] == 100u.toUByte() && haystack[1] == 97u.toUByte() && haystack[2] == 121u.toUByte() && haystack[3] == 115u.toUByte() -> Pair(Unit.Day, 4)
        haystack.size >= 3 && haystack[0] == 194u.toUByte() && haystack[1] == 181u.toUByte() && haystack[2] == 115u.toUByte() -> Pair(Unit.Microsecond, 3)
        haystack.size >= 3 && haystack[0] == 121u.toUByte() && haystack[1] == 114u.toUByte() && haystack[2] == 115u.toUByte() -> Pair(Unit.Year, 3)
        haystack.size >= 3 && haystack[0] == 119u.toUByte() && haystack[1] == 107u.toUByte() && haystack[2] == 115u.toUByte() -> Pair(Unit.Week, 3)
        haystack.size >= 3 && haystack[0] == 115u.toUByte() && haystack[1] == 101u.toUByte() && haystack[2] == 99u.toUByte() -> Pair(Unit.Second, 3)
        haystack.size >= 3 && haystack[0] == 109u.toUByte() && haystack[1] == 111u.toUByte() && haystack[2] == 115u.toUByte() -> Pair(Unit.Month, 3)
        haystack.size >= 3 && haystack[0] == 109u.toUByte() && haystack[1] == 105u.toUByte() && haystack[2] == 110u.toUByte() -> Pair(Unit.Minute, 3)
        haystack.size >= 3 && haystack[0] == 104u.toUByte() && haystack[1] == 114u.toUByte() && haystack[2] == 115u.toUByte() -> Pair(Unit.Hour, 3)
        haystack.size >= 3 && haystack[0] == 100u.toUByte() && haystack[1] == 97u.toUByte() && haystack[2] == 121u.toUByte() -> Pair(Unit.Day, 3)
        haystack.size >= 2 && haystack[0] == 121u.toUByte() && haystack[1] == 114u.toUByte() -> Pair(Unit.Year, 2)
        haystack.size >= 2 && haystack[0] == 119u.toUByte() && haystack[1] == 107u.toUByte() -> Pair(Unit.Week, 2)
        haystack.size >= 2 && haystack[0] == 117u.toUByte() && haystack[1] == 115u.toUByte() -> Pair(Unit.Microsecond, 2)
        haystack.size >= 2 && haystack[0] == 110u.toUByte() && haystack[1] == 115u.toUByte() -> Pair(Unit.Nanosecond, 2)
        haystack.size >= 2 && haystack[0] == 109u.toUByte() && haystack[1] == 115u.toUByte() -> Pair(Unit.Millisecond, 2)
        haystack.size >= 2 && haystack[0] == 109u.toUByte() && haystack[1] == 111u.toUByte() -> Pair(Unit.Month, 2)
        haystack.size >= 2 && haystack[0] == 104u.toUByte() && haystack[1] == 114u.toUByte() -> Pair(Unit.Hour, 2)
        haystack.size >= 1 && haystack[0] == 121u.toUByte() -> Pair(Unit.Year, 1)
        haystack.size >= 1 && haystack[0] == 119u.toUByte() -> Pair(Unit.Week, 1)
        haystack.size >= 1 && haystack[0] == 115u.toUByte() -> Pair(Unit.Second, 1)
        haystack.size >= 1 && haystack[0] == 109u.toUByte() -> Pair(Unit.Minute, 1)
        haystack.size >= 1 && haystack[0] == 104u.toUByte() -> Pair(Unit.Hour, 1)
        haystack.size >= 1 && haystack[0] == 100u.toUByte() -> Pair(Unit.Day, 1)
        else -> null
    }
