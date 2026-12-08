// port-lint: source util/sync.rs
package io.github.kotlinmania.jiff.util.sync

// This module re-exports `Arc`.
//
// That is, it provides some indirection for the case when `alloc.sync.Arc` is
// unavailable.
//
// It also defines a "dumb" `Arc` in core-only mode that doesn't actually do
// anything (no indirection, no reference counting).

/**
 * A "fake" `Arc`.
 *
 * Basically, it exposes the `Arc` APIs we use in Jiff, but doesn't
 * actually introduce indirection or reference counting. It's only used
 * in core-only mode and in effect results in inlining all data into its
 * container.
 *
 * Not ideal, but we use `Arc` in very few places. One is `TimeZone`,
 * which ends up being pretty small in core-only mode since it doesn't
 * support carrying TZif data.
 */
public open class Arc<T>(
    public var value: T,
) {
    public var field0: T
        get() = value
        set(v) {
            value = v
        }

    public open fun clone(): Arc<T> = Arc(value)

    public open fun deref(): T = this.value

    public companion object {
        public fun <T> new(t: T): Arc<T> = Arc(t)

        public fun <T> getMut(thisRef: Arc<T>): T? = thisRef.value
    }
}
