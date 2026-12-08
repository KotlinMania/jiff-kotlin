// port-lint: tests fmt/util.rs
package io.github.kotlinmania.jiff.fmt.util

public class UtilInlineTests {
    @kotlin.test.Test
    public fun decimal() {
        val x = DecimalFormatter.new().format(Long.MIN_VALUE)
        check(x.asStr() == "-9223372036854775808")
        val x1 = DecimalFormatter.new().format(Long.MIN_VALUE + 1L)
        check(x1.asStr() == "-9223372036854775807")
        val x2 = DecimalFormatter.new().format(Long.MAX_VALUE)
        check(x2.asStr() == "9223372036854775807")
        val x3 = DecimalFormatter.new().forceSign(true).format(Long.MAX_VALUE)
        check(x3.asStr() == "+9223372036854775807")
        val x4 = DecimalFormatter.new().format(0)
        check(x4.asStr() == "0")
        val x5 = DecimalFormatter.new().forceSign(true).format(0)
        check(x5.asStr() == "+0")
        val x6 = DecimalFormatter.new().forceSign(false).format(0)
        check(x6.asStr() == "-0")
        val x7 = DecimalFormatter.new().padding(4).format(0)
        check(x7.asStr() == "0000")
        val x8 = DecimalFormatter.new().padding(4).format(789)
        check(x8.asStr() == "0789")
        val x9 = DecimalFormatter.new().padding(4).format(-789)
        check(x9.asStr() == "-0789")
        val x10 = DecimalFormatter.new().forceSign(true).padding(4).format(789)
        check(x10.asStr() == "+0789")
    }

    @kotlin.test.Test
    public fun fractionalAuto() {
        val f = { n -> FractionalFormatter.new().format(n).asStr().toString() }
        check(f(0) == "")
        check(f(123000000) == "123")
        check(f(123456000) == "123456")
        check(f(123456789) == "123456789")
        check(f(456789) == "000456789")
        check(f(789) == "000000789")
    }

    @kotlin.test.Test
    public fun fractionalPrecision() {
        val f =
            { precision, n ->
                FractionalFormatter.new().precision(precision).format(n).asStr().toString()
            }
        check(f(0, 0) == "")
        check(f(1, 0) == "0")
        check(f(9, 0) == "000000000")
        check(f(3, 123000000) == "123")
        check(f(6, 123000000) == "123000")
        check(f(9, 123000000) == "123000000")
        check(f(3, 123456000) == "123")
        check(f(6, 123456000) == "123456")
        check(f(9, 123456000) == "123456000")
        check(f(3, 123456789) == "123")
        check(f(6, 123456789) == "123456")
        check(f(9, 123456789) == "123456789")
        // We use truncation, no rounding.
        check(f(2, 889000000) == "88")
        check(f(2, 999000000) == "99")
    }
}
