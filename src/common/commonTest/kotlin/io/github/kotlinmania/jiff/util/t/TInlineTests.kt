// port-lint: tests util/t.rs
package io.github.kotlinmania.jiff.util.t

import io.github.kotlinmania.jiff.util.rangeint.Ri64
import io.github.kotlinmania.rustlang.core.cmp.Ordering.*

public class TInlineTests {
    @kotlin.test.Test
    public fun divisible() {
        // We requires that our span of seconds is divisible by an even number
        // of days. When it's not divisible, some of the boundary conditions
        // get a little trickier, but I do not believe it's necessary for
        // correctness. Without this assertion, some of the minimum values for
        // our range types above need to be one less. (I believe.)
        check(0 == Ri64.MAX_REPR % 86400)
    }
}
