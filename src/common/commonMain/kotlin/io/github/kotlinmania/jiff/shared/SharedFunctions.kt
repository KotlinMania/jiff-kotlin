package io.github.kotlinmania.jiff.shared

import io.github.kotlinmania.jiff.tz.tzif.fromSharedConst

// only-jiff-start
public fun TzifStatic.intoJiff(): io.github.kotlinmania.jiff.tz.tzif.TzifStatic = io.github.kotlinmania.jiff.tz.tzif.TzifStatic.fromSharedConst(this)
