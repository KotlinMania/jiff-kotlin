// port-lint: tests civil/time.rs
package io.github.kotlinmania.jiff.civil.time

import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.spanEq
import io.github.kotlinmania.jiff.util.t.Hour
import io.github.kotlinmania.jiff.util.t.Microsecond
import io.github.kotlinmania.jiff.util.t.Millisecond
import io.github.kotlinmania.jiff.util.t.Minute
import io.github.kotlinmania.jiff.util.t.Nanosecond
import io.github.kotlinmania.jiff.util.t.Second
import io.github.kotlinmania.jiff.util.t.SpanHours
import io.github.kotlinmania.jiff.util.t.SpanMicroseconds
import io.github.kotlinmania.jiff.util.t.SpanMilliseconds
import io.github.kotlinmania.jiff.util.t.SpanMinutes
import io.github.kotlinmania.jiff.util.t.SpanNanoseconds
import io.github.kotlinmania.jiff.util.t.SpanSeconds
import io.github.kotlinmania.rustlang.core.result.Result

// Omitted quickcheck/rand property test items pending quickcheck-kotlin / rand-kotlin port (Hermes Kanban card 19971811).

// Omitted quickcheck/rand property test items pending quickcheck-kotlin / rand-kotlin port (Hermes Kanban card 19971811).

public class TimeInlineTests {
    @kotlin.test.Test
    public fun roundingCrossMidnight() {
        val t1 = Time(23, 59, 59, 999999999)
        val t2 = t1.round(Unit.Nanosecond).unwrap()
        check(t2 == t1)
        val t21 = t1.round(Unit.Millisecond).unwrap()
        check(t21 == Time(0, 0, 0, 0))
        val t22 = t1.round(Unit.Microsecond).unwrap()
        check(t22 == Time(0, 0, 0, 0))
        val t23 = t1.round(Unit.Millisecond).unwrap()
        check(t23 == Time(0, 0, 0, 0))
        val t24 = t1.round(Unit.Second).unwrap()
        check(t24 == Time(0, 0, 0, 0))
        val t25 = t1.round(Unit.Minute).unwrap()
        check(t25 == Time(0, 0, 0, 0))
        val t26 = t1.round(Unit.Hour).unwrap()
        check(t26 == Time(0, 0, 0, 0))
        val t11 = Time(22, 15, 0, 0)
        check(Time(22, 30, 0, 0) == t11.round(TimeRound.new().smallest(Unit.Minute).increment(30)).unwrap())
    }

    @kotlin.test.Test
    public fun overflowingAdd() {
        val t1 = Time(23, 30, 0, 0)
        val (t2, span) = t1.overflowingAdd(5.hours()).unwrap()
        check(t2 == Time(4, 30, 0, 0))
        spanEq(span, 1.days())
    }

    @kotlin.test.Test
    public fun overflowingAddOverflows() {
        val t1 = Time(23, 30, 0, 0)
        val span = Span.new().hours(SpanHours.MAX_REPR).minutes(SpanMinutes.MAX_REPR).seconds(SpanSeconds.MAX_REPR).milliseconds(SpanMilliseconds.MAX_REPR).microseconds(SpanMicroseconds.MAX_REPR).nanoseconds(SpanNanoseconds.MAX_REPR)
        check(t1.overflowingAdd(span).isErr())
    }
}
