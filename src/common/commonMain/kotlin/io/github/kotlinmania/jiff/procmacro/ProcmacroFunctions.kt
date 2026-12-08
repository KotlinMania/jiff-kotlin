package io.github.kotlinmania.jiff.procmacro

import io.github.kotlinmania.rustlang.core.result.Result

public fun hms(hours: Byte, minutes: Byte, seconds: Byte): Offset {
    val seconds1 = (hours.toInt() * 60 * 60) + (minutes.toInt() * 60) + (seconds.toInt())
    return Offset.fromSeconds(seconds1).unwrap()
}

public fun unambiguous(offsetHours: Byte): AmbiguousOffset {
    val offset = tz.offset(offsetHours)
    return oUnambiguous(offset)
}

public fun gap(earlierOffsetHours: Byte, laterOffsetHours: Byte): AmbiguousOffset {
    val earlier = tz.offset(earlierOffsetHours)
    val later = tz.offset(laterOffsetHours)
    return oGap(earlier, later)
}

public fun fold(earlierOffsetHours: Byte, laterOffsetHours: Byte): AmbiguousOffset {
    val earlier = tz.offset(earlierOffsetHours)
    val later = tz.offset(laterOffsetHours)
    return oFold(earlier, later)
}

public fun oUnambiguous(offset: Offset): AmbiguousOffset = AmbiguousOffset.Unambiguous(offset = offset)

public fun oGap(earlier: Offset, later: Offset): AmbiguousOffset = AmbiguousOffset.Gap(before = earlier, after = later)

public fun oFold(earlier: Offset, later: Offset): AmbiguousOffset = AmbiguousOffset.Fold(before = earlier, after = later)
