// port-lint: source util/fs.rs
package io.github.kotlinmania.jiff.util.fs

import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.std.fs.File
import io.github.kotlinmania.rustlang.std.path.Path

/**
 * Returns the last modified time for the given file path as a Jiff timestamp.
 *
 * If there was a problem accessing the last modified time or if it could not
 * fit in a Jiff timestamp, then a warning message is logged and `None` is
 * returned.
 */
public fun lastModifiedFromPath(path: Path): Timestamp? {
    val file1 =
        run {
            val matchVal = File.open(path)
            when (matchVal) { is Result.Ok -> {
                val file = matchVal.okValue()
                file
            }; is Result.Err -> {
                val err = matchVal.errValue()
                warn("failed to open file to get last modified time {}: {_err}", path.display())
                return null
            } }
        }
    return lastModifiedFromFile(path, file1)
}

/**
 * Returns the last modified time for the given file as a Jiff timestamp.
 *
 * If there was a problem accessing the last modified time or if it could not
 * fit in a Jiff timestamp, then a warning message is logged and `None` is
 * returned.
 *
 * The path given should be the path to the given file. It is used for
 * diagnostic purposes.
 */
public fun lastModifiedFromFile(path: Path, file: File): Timestamp? {
    val md1 =
        run {
            val matchVal = file.metadata()
            when (matchVal) { is Result.Ok -> {
                val md = matchVal.okValue()
                md
            }; is Result.Err -> {
                val err = matchVal.errValue()
                warn("failed to get metadata (for last modified time) for {}: {_err}", path.display())
                return null
            } }
        }
    val systime1 =
        run {
            val matchVal1 = md1.modified()
            when (matchVal1) { is Result.Ok -> {
                val systime = matchVal1.okValue()
                systime
            }; is Result.Err -> {
                val err1 = matchVal1.errValue()
                warn("failed to get last modified time for {}: {_err}", path.display())
                return null
            } }
        }
    val timestamp1 =
        run {
            val matchVal2 = Timestamp.tryFrom(systime1)
            when (matchVal2) { is Result.Ok -> {
                val timestamp = matchVal2.okValue()
                timestamp
            }; is Result.Err -> {
                val err2 = matchVal2.errValue()
                warn("system time {systime:?} out of bounds for Jiff timestamp for last modified time from {}: {_err}", path.display())
                return null
            } }
        }
    return timestamp1
}
