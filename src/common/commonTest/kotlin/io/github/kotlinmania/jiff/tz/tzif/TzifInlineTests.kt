// port-lint: tests tz/tzif.rs
package io.github.kotlinmania.jiff.tz.tzif

import io.github.kotlinmania.jiff.Logger
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.shared.TzifDateTime
import io.github.kotlinmania.jiff.shared.TzifTransitionKind
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.tz.testdata.TZIF_TEST_FILES
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.str.len

// This module provides support for TZif binary files from the [Time Zone
// Database].
//
// These binary files are the ones commonly found in Unix distributions in the
// `/ usr / share / zoneinfo` directory.
//
// [Time Zone Database]: https://www.iana.org/time-zones

/**
 * This converts TZif data into a human readable format.
 *
 * This is useful for debugging (via `./ scripts / jiff - debug tzif`), but we
 * also use it for snapshot testing to make reading the test output at
 * least *somewhat* comprehensible for humans. Otherwise, one needs to
 * read and understand Unix timestamps. That ain't going to fly.
 *
 * For this to work, we make sure everything in a `Tzif` value is
 * represented in some way in this output.
 */
public fun tzifToHumanReadable(tzif: TzifOwned): String {
    fun datetime(dt: TzifDateTime): DateTime = DateTime.constant(dt.year(), dt.month(), dt.day(), dt.hour(), dt.minute(), dt.second(), 0)
    val out = TabWriter.new(mutableListOf()).alignment(Alignment.Left)
    out.appendLine("TIME ZONE NAME").unwrap()
    out.appendLine("  " + (tzif.name().unwrapOr("UNNAMED")).toString()).unwrap()
    out.appendLine("TIME ZONE VERSION").unwrap()
    out.appendLine("  ${Char.tryFrom(tzif.inner.fixed.version).unwrap()}").unwrap()
    out.appendLine("LOCAL TIME TYPES").unwrap()
    for ((i, typ) in tzif.inner.types.iter().mapIndexed { index, item -> Pair(index, item) }) {
        out.appendLine("  " + (i).toString() + ":\toffset=" + (Offset.fromSecondsUnchecked(typ.offset)).toString() + "\tdesignation=" + (tzif.designation(typ)).toString() + "\t" + (if (typ.isDst) {
            "dst"
        } else {
            ""
        }).toString() + "\tindicator=" + (typ.indicator).toString()).unwrap()
    }
    if (!tzif.timestamps().isEmpty()) {
        out.appendLine("TRANSITIONS").unwrap()
        for (i1 in 0 until tzif.timestamps().len()) {
            val timestamp = Timestamp.constant(tzif.timestamps()[i1], 0)
            val dt = Offset.UTC.toDatetime(timestamp)
            val typ1 = tzif.localTimeType(i1)
            val wall = "${datetime(tzif.civilStarts()[i1])}"
            val ambiguous =
                when (tzif.transitionKind(i1)) {
                    TzifTransitionKind.Unambiguous -> {
                        "unambiguous".toString()
                    }
                    TzifTransitionKind.Gap -> {
                        val end = datetime(tzif.civilEnds()[i1])
                        " gap-until($end)"
                    }
                    TzifTransitionKind.Fold -> {
                        "fold-until($end)"
                    }
                }
            out.appendLine("  " + (i).toString() + ":\t" + (dt).toString() + "Z\tunix=" + (timestamp.asSecond()).toString() + "\twall=" + (wall).toString() + "\t" + (ambiguous).toString() + "\ttype=" + (tzif.infos()[i1].typeIndex).toString() + "\t" + (Offset.fromSecondsUnchecked(typ1.offset)).toString() + "\t" + (tzif.designation(typ1)).toString() + "\t" + (if (typ1.isDst) {
                "dst"
            } else {
                ""
            }).toString()).unwrap()
        }
    }
    when (val matchVal = tzif.posixTz) {
        null -> {}
        else -> {
            val posixTz = matchVal
            out.appendLine("POSIX TIME ZONE STRING").unwrap()
            out.appendLine("  $posixTz").unwrap()
        }
    }
    return String.fromUtf8(out.intoInner().unwrap()).unwrap()
}

public class TzifInlineTests {
    /**
     * DEBUG COMMAND
     *
     * Takes environment variable `JIFF_DEBUG_TZIF_PATH` as input, and treats
     * the value as a TZif file path. This test will open the file, parse it
     * as a TZif and then dump debug data about the file in a human readable
     * plain text format.
     */
    @kotlin.test.Test
    public fun debugTzif(): Result<Unit> {
        val ENV: String = "JIFF_DEBUG_TZIF_PATH"
        Logger.init()
        val value = varOs(ENV) ?: return Result.Ok(Unit)
        val value1 = when (val tryResult = value.intoString()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> bail("{ENV} has invalid UTF-8") }
        val bytes = when (val tryResult = read(value1).withContext({ "$value" })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err(tryResult.errValue()) }
        val tzif = when (val tryResult = Tzif.parse(value1.toString(), bytes)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err(tryResult.errValue()) }
        print("${tzifToHumanReadable(tzif)}")
        return Result.Ok(Unit)
    }

    @kotlin.test.Test
    public fun tzifParseV2plus() {
        for (tzifTest in TZIF_TEST_FILES) {
            assertSnapshot("${tzifTest.name}_v2+", tzifToHumanReadable(tzifTest.parse()))
        }
    }

    @kotlin.test.Test
    public fun tzifParseV1() {
        for (tzifTest in TZIF_TEST_FILES) {
            assertSnapshot("${tzifTest.name}_v1", tzifToHumanReadable(tzifTest.parseV1()))
        }
    }

    /**
     * This tests walks the /usr/share/zoneinfo directory (if it exists) and
     * tries to parse every TZif formatted file it can find. We don't really
     * do much with it other than to ensure we don't panic or return an error.
     * That is, we check that we can parse each file, but not that we do so
     * correctly.
     */
    @kotlin.test.Test
    public fun zoneinfo() {
        val TZDIR: String = "/usr/share/zoneinfo"
        for (result in WalkDir.new(TZDIR)) {
            // Just skip if we got an error traversing the directory tree.
            // These aren't related to our parsing, so it's some other problem
            // (like the directory not existing).
            val dent = when (val tryResult = result) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> continue }
            // This test can take some time in debug mode, so skip parsing
            // some of the less frequently used TZif files.
            val name = dent.path().toStr() ?: continue
            if (name.contains("right/") || name.contains("posix/")) {
                continue
            }
            // Again, skip if we can't read. Not my monkeys, not my circus.
            val bytes = when (val tryResult1 = read(dent.path())) { is Result.Ok<*, *> -> tryResult1.okValue(); is Result.Err<*, *> -> continue }
            if (!isPossiblyTzif(bytes)) {
                continue
            }
            val tzname = (dent.path().takeIf { it.startsWith(TZDIR) }?.removePrefix(TZDIR) ?: error("all paths in TZDIR have $tzdir prefix")).toStr().expect("all paths to be valid UTF-8").toString()
            // OK at this point, we're pretty sure `bytes` should be a TZif
            // binary file. So try to parse it and fail the test if it fails.
            when (val matchVal = Tzif.parse(tzname, bytes)) {
                is Result.Err<*, *> -> {
                    val err = matchVal.errValue()
                    error("failed to parse TZif file ${dent.path()}: $err")
                }
                else -> {}
            }
        }
    }
}
