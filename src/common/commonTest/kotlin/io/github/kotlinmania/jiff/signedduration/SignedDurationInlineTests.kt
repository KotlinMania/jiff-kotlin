// port-lint: tests signed_duration.rs
package io.github.kotlinmania.jiff.signedduration

import io.github.kotlinmania.humantime.formatDuration
import io.github.kotlinmania.humantime.parseDuration
import io.github.kotlinmania.insta.runtime.assertSnapshot
import io.github.kotlinmania.jiff.fmt.friendly.printer.Designator
import io.github.kotlinmania.jiff.fmt.friendly.printer.SpanPrinter
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.core.io.cursor.Cursor
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.time.Duration
import io.github.kotlinmania.serdeyaml.fromReader
import io.github.kotlinmania.serdeyaml.fromSlice

public class SignedDurationInlineTests {
    @kotlin.test.Test
    public fun new() {
        val d = SignedDuration.new(12L, Int.MAX_VALUE)
        check(d.asSecs() == 14L)
        check(d.subsecNanos() == 147483647)
        val d1 = SignedDuration.new(-12L, Int.MIN_VALUE)
        check(d1.asSecs() == -14L)
        check(d1.subsecNanos() == -147483648)
        val d2 = SignedDuration.new(Long.MAX_VALUE, Int.MIN_VALUE)
        check(d2.asSecs() == Long.MAX_VALUE - 3L)
        check(d2.subsecNanos() == 852516352)
        val d3 = SignedDuration.new(Long.MIN_VALUE, Int.MAX_VALUE)
        check(d3.asSecs() == Long.MIN_VALUE + 3L)
        check(d3.subsecNanos() == -852516353)
    }

    @kotlin.test.Test
    public fun newFailPositive() {
        kotlin.test.assertFails(block = fun() {
            SignedDuration.new(Long.MAX_VALUE, 1000000000)
        })
    }

    @kotlin.test.Test
    public fun newFailNegative() {
        kotlin.test.assertFails(block = fun() {
            SignedDuration.new(Long.MIN_VALUE, -1000000000)
        })
    }

    @kotlin.test.Test
    public fun fromHoursLimits() {
        val d = SignedDuration.fromHours(2562047788015215L)
        check(d.asSecs() == 9223372036854774000L)
        val d1 = SignedDuration.fromHours(-2562047788015215L)
        check(d1.asSecs() == -9223372036854774000L)
    }

    @kotlin.test.Test
    public fun fromHoursFailPositive() {
        kotlin.test.assertFails(block = fun() {
            SignedDuration.fromHours(2562047788015216L)
        })
    }

    @kotlin.test.Test
    public fun fromHoursFailNegative() {
        kotlin.test.assertFails(block = fun() {
            SignedDuration.fromHours(-2562047788015216L)
        })
    }

    @kotlin.test.Test
    public fun fromMinutesLimits() {
        val d = SignedDuration.fromMins(153722867280912930L)
        check(d.asSecs() == 9223372036854775800L)
        val d1 = SignedDuration.fromMins(-153722867280912930L)
        check(d1.asSecs() == -9223372036854775800L)
    }

    @kotlin.test.Test
    public fun fromMinutesFailPositive() {
        kotlin.test.assertFails(block = fun() {
            SignedDuration.fromMins(153722867280912931L)
        })
    }

    @kotlin.test.Test
    public fun fromMinutesFailNegative() {
        kotlin.test.assertFails(block = fun() {
            SignedDuration.fromMins(-153722867280912931L)
        })
    }

    @kotlin.test.Test
    public fun add() {
        val add =
            { (secs1, nanos1): Pair<Long, Int>, (secs2, nanos2): Pair<Long, Int> ->
                val d1 = SignedDuration.new(secs1, nanos1)
                val d2 = SignedDuration.new(secs2, nanos2)
                val sum = d1.checkedAdd(d2)!!
                Pair(sum.asSecs(), sum.subsecNanos())
            }
        check(add(Pair(1L, 1), Pair(1L, 1)) == Pair(2, 2))
        check(add(Pair(1L, 1), Pair(-1L, -1)) == Pair(0, 0))
        check(add(Pair(-1L, -1), Pair(1L, 1)) == Pair(0, 0))
        check(add(Pair(-1L, -1), Pair(-1L, -1)) == Pair(-2, -2))
        check(add(Pair(1L, 500000000), Pair(1L, 500000000)) == Pair(3, 0))
        check(add(Pair(-1L, -500000000), Pair(-1L, -500000000)) == Pair(-3, 0))
        check(add(Pair(5L, 200000000), Pair(-1L, -500000000)) == Pair(3, 700000000))
        check(add(Pair(-5L, -200000000), Pair(1L, 500000000)) == Pair(-3, -700000000))
    }

    @kotlin.test.Test
    public fun addOverflow() {
        val add =
            { (secs1, nanos1): Pair<Long, Int>, (secs2, nanos2): Pair<Long, Int> ->
                val d1 = SignedDuration.new(secs1, nanos1)
                val d2 = SignedDuration.new(secs2, nanos2)
                d1.checkedAdd(d2)?.let({ d -> Pair(d.asSecs(), d.subsecNanos()) })
            }
        check(null == add(Pair(Long.MAX_VALUE, 0), Pair(1L, 0)))
        check(null == add(Pair(Long.MIN_VALUE, 0), Pair(-1L, 0)))
        check(null == add(Pair(Long.MAX_VALUE, 1), Pair(0L, 999999999)))
        check(null == add(Pair(Long.MIN_VALUE, -1), Pair(0L, -999999999)))
    }

    /**
     * # `serde` deserializer compatibility test
     *
     * Serde YAML used to be unable to deserialize `jiff` types,
     * as deserializing from bytes is not supported by the deserializer.
     *
     * - <https://github.com/BurntSushi/jiff/issues/138>
     * - <https://github.com/BurntSushi/jiff/discussions/148>
     */
    @kotlin.test.Test
    public fun signedDurationDeserializeYaml() {
        val expected = SignedDuration.fromSecs(123456789L)
        val deserialized: SignedDuration = io.github.kotlinmania.serdeyaml.fromStr("PT34293h33m9s").unwrap()
        check(deserialized == expected)
        val deserialized1: SignedDuration = fromSlice("PT34293h33m9s".encodeToByteArray().map { it.toUByte() }).unwrap()
        check(deserialized1 == expected)
        val cursor = Cursor.new("PT34293h33m9s".encodeToByteArray())
        val deserialized2: SignedDuration = fromReader(cursor).unwrap()
        check(deserialized2 == expected)
    }

    @kotlin.test.Test
    public fun fromStr() {
        val p =
            { s: String ->
                s.parse()
            }
        assertSnapshot(p("1 hour").unwrap(), "PT1H")
        assertSnapshot(p("+1 hour").unwrap(), "PT1H")
        assertSnapshot(p("-1 hour").unwrap(), "-PT1H")
        assertSnapshot(p("PT1h").unwrap(), "PT1H")
        assertSnapshot(p("+PT1h").unwrap(), "PT1H")
        assertSnapshot(p("-PT1h").unwrap(), "-PT1H")
        assertSnapshot(p("").unwrapErr(), "an empty string is not a valid `SignedDuration`, expected either a ISO 8601 or Jiff's 'friendly' format")
        assertSnapshot(p("+").unwrapErr(), "found nothing after sign `+`, which is not a valid `SignedDuration`, expected either a ISO 8601 or Jiff's 'friendly' format")
        assertSnapshot(p("-").unwrapErr(), "found nothing after sign `-`, which is not a valid `SignedDuration`, expected either a ISO 8601 or Jiff's 'friendly' format")
    }

    @kotlin.test.Test
    public fun serdeDeserialize() {
        val p =
            { s: String ->
                io.github.kotlinmania.serdejson.de.fromStr((RustAllocString.from("\"$s\"")).asStr())
            }
        assertSnapshot(p("1 hour").unwrap(), "PT1H")
        assertSnapshot(p("+1 hour").unwrap(), "PT1H")
        assertSnapshot(p("-1 hour").unwrap(), "-PT1H")
        assertSnapshot(p("PT1h").unwrap(), "PT1H")
        assertSnapshot(p("+PT1h").unwrap(), "PT1H")
        assertSnapshot(p("-PT1h").unwrap(), "-PT1H")
        assertSnapshot(p("").unwrapErr(), "an empty string is not a valid `SignedDuration`, expected either a ISO 8601 or Jiff's 'friendly' format at line 1 column 2")
        assertSnapshot(p("+").unwrapErr(), "found nothing after sign `+`, which is not a valid `SignedDuration`, expected either a ISO 8601 or Jiff's 'friendly' format at line 1 column 3")
        assertSnapshot(p("-").unwrapErr(), "found nothing after sign `-`, which is not a valid `SignedDuration`, expected either a ISO 8601 or Jiff's 'friendly' format at line 1 column 3")
    }

    /**
     * This test ensures that we can parse `humantime` formatted durations.
     */
    @kotlin.test.Test
    public fun humantimeCompatibilityParse() {
        val dur = Duration.new(26784L, 123456789)
        val formatted = formatDuration(dur).toString()
        check(formatted == "7h 26m 24s 123ms 456us 789ns")
        val expected = SignedDuration.tryFrom(dur).unwrap()
        check(formatted.parse<SignedDuration>().unwrap() == expected)
    }

    /**
     * This test ensures that we can print a `SignedDuration` that `humantime`
     * can parse.
     *
     * Note that this isn't the default since `humantime`s parser is
     * pretty limited. e.g., It doesn't support things like `nsecs`
     * despite supporting `secs`. And other reasons. See the docs on
     * `Designator.HumanTime` for why we sadly provide a custom variant for
     * it.
     */
    @kotlin.test.Test
    public fun humantimeCompatibilityPrint() {
        val PRINTER: SpanPrinter = SpanPrinter.new().designator(Designator.HumanTime)
        val sdur = SignedDuration.new(26784L, 123456789)
        val formatted = PRINTER.durationToString(sdur)
        check(formatted == "7h 26m 24s 123ms 456us 789ns")
        val dur = parseDuration(formatted).unwrap()
        val expected = Duration.tryFrom(sdur).unwrap()
        check(dur == expected)
    }

    @kotlin.test.Test
    public fun usingSum() {
        val signedDurations = listOf(SignedDuration.new(12L, 600000000), SignedDuration.new(13L, 400000000))
        val sum1: SignedDuration = signedDurations.sum()
        val sum2: SignedDuration = signedDurations.sum()
        check(sum1 == SignedDuration.new(26L, 0))
        check(sum2 == SignedDuration.new(26L, 0))
    }

    @kotlin.test.Test
    public fun usingSumWhenMaxExceeds() {
        kotlin.test.assertFails(block = fun() {
            listOf(SignedDuration.new(Long.MAX_VALUE, 0), SignedDuration.new(0L, 1000000000)).sum<SignedDuration>()
        })
    }
}
