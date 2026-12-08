package io.github.kotlinmania.jiff.tz.db

import io.github.kotlinmania.jiff.tz.db.zoneinfo.disabled.Database

// Needed for core-only "dumb" `Arc`.
public sealed class Kind {
    public data class ZoneInfo(public var value: Database) : Kind()
    public data class Concatenated(public var value: io.github.kotlinmania.jiff.tz.db.concatenated.disabled.Database) : Kind()
    public data class Bundled(public var value: io.github.kotlinmania.jiff.tz.db.bundled.disabled.Database) : Kind()
}
