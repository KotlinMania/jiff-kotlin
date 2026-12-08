package io.github.kotlinmania.jiff.shared

// only-jiff-start
public fun TzifStatic.intoJiff(): io.github.kotlinmania.jiff.tz.tzif.TzifStatic = io.github.kotlinmania.jiff.tz.tzif.TzifStatic.fromSharedConst(this)
