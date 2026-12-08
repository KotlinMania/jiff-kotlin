// port-lint: source now.rs
package io.github.kotlinmania.jiff.now.sys

import io.github.kotlinmania.jiff.civil.time.Time

public fun systemTime(): SystemTime = Time.SystemTime.now()

public fun monotonicTime(): Instant? = Time.Instant.now()
