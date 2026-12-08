package io.github.kotlinmania.jiff.fmt

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.rustlang.core.result.Result

public fun String.writeStr(string: String): Result<Unit, Error> {
    this += string
    return Result.Ok<Unit, Error>(Unit)
}

public fun List<UByte>.writeStr(string: String): Result<Unit, Error> {
    this.extendFromSlice(string.encodeToByteArray().map { it.toUByte() })
    return Result.Ok<Unit, Error>(Unit)
}
