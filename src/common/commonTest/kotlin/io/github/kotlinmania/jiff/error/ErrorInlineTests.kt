// port-lint: tests error.rs
package io.github.kotlinmania.jiff.error

import io.github.kotlinmania.rustlang.core.mem.PrimitiveLayouts
import io.github.kotlinmania.rustlang.core.mem.UnresolvedTypeLayout
import io.github.kotlinmania.rustlang.core.mem.sizeOf

// Creates a new ad hoc error with no causal chain.
//
// This accepts the same arguments as the `format` macro. The error it
// creates is just a wrapper around the string created by `format`.

public class ErrorInlineTests {
    // We test that our `Error` type is the size we expect. This isn't an API
    // guarantee, but if the size increases, we really want to make sure we
    // decide to do that intentionally. So this should be a speed bump. And in
    // general, we should not increase the size without a very good reason.
    @kotlin.test.Test
    public fun errorSize() {
        var expectedSize = sizeOf<Int>(typeLayoutT = PrimitiveLayouts.USIZE32)
        if (!false) {
            // oooowwwwwwwwwwwch.
            //
            // Like, this is horrible, right? core-only environments are
            // precisely the place where one want to keep things slim. But
            // in core-only, I don't know of a way to introduce any sort of
            // indirection in the library level without using a completely
            // different API.
            //
            // This is what makes me doubt that core-only Jiff is actually
            // useful. In what context are people using a huge library like
            // Jiff but can't define a small little heap allocator?
            //
            // OK, this used to be `expectedSize *= 10`, but I slimmed it down
            // to x3. Still kinda sucks right? If we tried harder, I think we
            // could probably slim this down more. And if we were willing to
            // sacrifice error message quality even more (like, all the way),
            // then we could make `Error` a zero sized type. Which might
            // actually be the right trade-off for core-only, but I'll hold off
            // until we have some real world use cases.
            expectedSize *= 3
        }
        check(expectedSize == sizeOf<Error>(typeLayoutT = UnresolvedTypeLayout<Error>()))
    }
}
