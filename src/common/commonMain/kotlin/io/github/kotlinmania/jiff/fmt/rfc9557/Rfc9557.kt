// port-lint: source fmt/rfc9557.rs
package io.github.kotlinmania.jiff.fmt.rfc9557

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.fmt.Parsed
import io.github.kotlinmania.jiff.fmt.offset.ParsedOffset
import io.github.kotlinmania.jiff.fmt.temporal.pieces.TimeZoneAnnotation
import io.github.kotlinmania.jiff.fmt.temporal.pieces.TimeZoneAnnotationKind
import io.github.kotlinmania.jiff.util.escape.Bytes
import io.github.kotlinmania.jiff.util.parse.slicer
import io.github.kotlinmania.rustlang.core.result.Result

// This module provides parsing facilities for [RFC 9557] extensions to
// [RFC 3339].
//
// This only provides internal helper routines that can be used in other parsers.
// Namely, RFC 9557 is just a backward compatible expansion to RFC 3339.
//
// The parser in this module checks for full syntactic validity of the annotation
// syntax defined in RFC 9557. However, Jiff doesn't make use of any of these
// annotations except for time zone annotations. So for example,
// `2024 - 05 - 25T13: 33: 00 - 05[America / NewYork][foo = bar]` is valid, but the parser
// will only expose the `America / NewYork` annotation.
//
// Note though that even for things that are ignored, validity
// and criticality are still respected. So for example,
// `2024 - 05 - 25T13: 33: 00 - 05[America / NewYork][!foo = bar]` will fail to parse because
// of the `!` indicating that consumers must take action on the annotation,
// including by returning an error if it isn't supported.
//
// [RFC 3339]: https://www.rfc-editor.org/rfc/rfc3339
// [RFC 9557]: https://www.rfc-editor.org/rfc/rfc9557.html

/**
 * The result of parsing RFC 9557 annotations.
 *
 * Currently, this only provides access to a parsed time zone annotation, if
 * present. While the parser does validate all other key/value annotations,
 * Jiff doesn't make use of them and thus does not expose them here. They are
 * only validated at a syntax level.
 */
public open class ParsedAnnotations(
    /**
     * The original input that all of the annotations were parsed from.
     *
     * N.B. This is currently unused, but potentially useful, so we leave it.
     */
    public var input: Bytes,
    /**
     * An optional time zone annotation that was extracted from the input.
     */
    public var timeZone: ParsedTimeZone?,
) {
    /**
     * Turns this parsed time zone into a structured time zone annotation,
     * if an annotation was found. Otherwise, returns `Ok(None)`.
     *
     * This can return an error if the parsed offset could not be converted
     * to a `tz.Offset`.
     */
    public open fun toTimeZoneAnnotation(): Result<TimeZoneAnnotation?, Error> {
        val parsed = this.timeZone ?: return Result.Ok<TimeZoneAnnotation?, Error>(null)
        return Result.Ok<TimeZoneAnnotation?, Error>(when (val tryResult = parsed.toTimeZoneAnnotation()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<TimeZoneAnnotation?, Error>(tryResult.errValue()) })
    }

    public companion object {
        /**
         * Return an empty parsed annotations.
         */
        public fun none(): ParsedAnnotations = ParsedAnnotations(input = Bytes(listOf()), timeZone = null)
    }
}

/**
 * The result of parsing a time zone annotation.
 */
public sealed class ParsedTimeZone {
    /**
     * The name of an IANA time zone was found.
     */
    public data class Named(public var critical: Boolean, public var name: String) : ParsedTimeZone()
    /**
     * A specific UTC numeric offset was found.
     */
    public data class Offset(public var critical: Boolean, public var offset: ParsedOffset) : ParsedTimeZone()

    /**
     * Turns this parsed time zone into a structured time zone annotation.
     *
     * This can return an error if the parsed offset could not be converted
     * to a `tz.Offset`.
     *
     * This also includes a flag of whether the annotation is "critical" or
     * not.
     */
    public open fun toTimeZoneAnnotation(): Result<TimeZoneAnnotation, Error> {
        val (kind2, critical2) =
            when (this) {
                is ParsedTimeZone.Named -> {
                    val name = (this as ParsedTimeZone.Named).name
                    val critical = (this as ParsedTimeZone.Named).critical
                    val kind = TimeZoneAnnotationKind.from(name)
                    Pair(kind, critical)
                }
                is ParsedTimeZone.Offset -> {
                    val offset = (this as ParsedTimeZone.Offset).offset
                    val critical1 = (this as ParsedTimeZone.Offset).critical
                    val kind1 = TimeZoneAnnotationKind.Offset(when (val tryResult = offset.toOffset()) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<TimeZoneAnnotation, Error>(tryResult.errValue()) })
                    Pair(kind1, critical1)
                }
            }
        return Result.Ok<TimeZoneAnnotation, Error>(TimeZoneAnnotation(kind = kind2, critical = critical2))
    }
}

/**
 * A parser for RFC 9557 annotations.
 */
public open class Parser(
    /**
     * There are currently no configuration options for this parser.
     */
    public var priv: Unit,
) {
    /**
     * Parse RFC 9557 annotations from the start of `input`.
     *
     * This only parses annotations when `input` starts with an `[`.
     *
     * Note that the result returned only provides access to the time zone
     * annotation (if it was present). All other annotations are parsed and
     * checked for validity, but are not accessible from `ParsedAnnotations`
     * since Jiff does not make use of them.
     */
    public open fun parse(input: List<UByte>): Result<Parsed<ParsedAnnotations>, Error> {
        val input1 = input
        val mkslice = slicer(input1)
        val structVal = when (val tryResult = this.parseTimeZoneAnnotation(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedAnnotations>, Error>(tryResult.errValue()) }
        val timeZone = structVal.value
        var input2 = structVal.input
        while (true) {
            // We don't actually do anything with any annotation that isn't
            // a time zone, but we do parse them to ensure validity and to
            // be able to fail when a critical flag is set. Otherwise, we know
            // we're done if parsing an annotation doesn't consume any input.
            val structVal1 = when (val tryResult = this.parseAnnotation(input2)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedAnnotations>, Error>(tryResult.errValue()) }
            val didConsume = structVal1.value
            val unconsumed = structVal1.input
            if (!didConsume) {
                break
            }
            input2 = unconsumed
        }
        val value = ParsedAnnotations(input = Bytes(mkslice(input2)), timeZone = timeZone)
        return Result.Ok<Parsed<ParsedAnnotations>, Error>(Parsed(value = value, input = input2))
    }

    public open fun parseTimeZoneAnnotation(input: List<UByte>): Result<Parsed<ParsedTimeZone?>, Error> {
        var input1 = input
        val unconsumed = input1
        if (input1.isEmpty() || input1[0] != 91u.toUByte()) {
            return Result.Ok<Parsed<ParsedTimeZone?>, Error>(Parsed(value = null, input = unconsumed))
        }
        input1 = ((input1).subList(1, (input1).size))
        val critical = input1.startsWith("!".encodeToByteArray())
        if (critical) {
            input1 = ((input1).subList(1, (input1).size))
        }
        // If we're starting with a `+` or `-`, then we know we MUST have a
        // time zone offset annotation. It can't be anything else since neither
        // an IANA annotation nor a generic key/value annotation can begin with
        // a `+` or a `-`.
        if (input1.startsWith("+".encodeToByteArray()) || input1.startsWith("-".encodeToByteArray())) {
            val P: io.github.kotlinmania.jiff.fmt.offset.Parser = io.github.kotlinmania.jiff.fmt.offset.Parser.new().zulu(false).subminute(false)
            val structVal = when (val tryResult = P.parse(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedTimeZone?>, Error>(tryResult.errValue()) }
            val offset = structVal.value
            val input2 = structVal.input
            val structVal1 = when (val tryResult = this.parseTzAnnotationClose(input2)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedTimeZone?>, Error>(tryResult.errValue()) }
            val input3 = structVal1.input
            val value: Offset? = ParsedTimeZone.Offset(critical = critical, offset = offset)
            return Result.Ok<Parsed<ParsedTimeZone?>, Error>(Parsed(value = value, input = input3))
        }
        // At this point, we know it's impossible to see an offset. But we
        // could still see *either* an IANA time zone annotation or a more
        // generic key-value annotation. We don't know yet. In the latter case,
        // we'll eventually see an `=` sign. But since IANA time zone names
        // represent a superset of generic keys, we just parse what we can.
        // Once we stop, we can check for an `=`.
        val mkiana = slicer(input1)
        val structVal2 = when (val tryResult = this.parseTzAnnotationIanaName(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedTimeZone?>, Error>(tryResult.errValue()) }
        var input4 = structVal2.input
        // Now that we've parsed the first IANA name component, if this were
        // actually a generic key/value annotation, the `=` *must* appear here.
        // Otherwise, we assume we are trying to parse an IANA annotation as it
        // is the only other possibility and likely the most common case.
        if (input4.startsWith("=".encodeToByteArray())) {
            // Pretend like we parsed nothing and let the caller try to parse
            // a generic key/value annotation.
            return Result.Ok<Parsed<ParsedTimeZone?>, Error>(Parsed(value = null, input = unconsumed))
        }
        while (input4.startsWith("/".encodeToByteArray())) {
            input4 = input4[1 until input4.size]
            val structVal3 = when (val tryResult = this.parseTzAnnotationIanaName(input4)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedTimeZone?>, Error>(tryResult.errValue()) }
            val unconsumed1 = structVal3.input
            input4 = unconsumed1
        }
        // This is OK because all bytes in a IANA TZ annotation are guaranteed
        // to be ASCII, or else we wouldn't be here. If this turns out to be
        // a perf issue, we can do an unchecked conversion here. But I figured
        // it would be better to start conservative.
        val ianaName = String.fromUtf8(mkiana(input4)).expect("ASCII")
        val timeZone: Named? = ParsedTimeZone.Named(critical = critical, name = ianaName)
        // And finally, parse the closing bracket.
        val structVal4 = when (val tryResult = this.parseTzAnnotationClose(input4)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<ParsedTimeZone?>, Error>(tryResult.errValue()) }
        val input5 = structVal4.input
        return Result.Ok<Parsed<ParsedTimeZone?>, Error>(Parsed(value = timeZone, input = input5))
    }

    public open fun parseAnnotation(input: List<UByte>): Result<Parsed<Boolean>, Error> {
        var input1 = input
        if (input1.isEmpty() || input1[0] != 91u.toUByte()) {
            return Result.Ok<Parsed<Boolean>, Error>(Parsed(value = false, input = input1))
        }
        input1 = ((input1).subList(1, (input1).size))
        val critical = input1.startsWith("!".encodeToByteArray())
        if (critical) {
            input1 = ((input1).subList(1, (input1).size))
        }
        val structVal = when (val tryResult = this.parseAnnotationKey(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Boolean>, Error>(tryResult.errValue()) }
        val key = structVal.value
        val input2 = structVal.input
        val structVal1 = when (val tryResult = this.parseAnnotationSeparator(input2)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Boolean>, Error>(tryResult.errValue()) }
        val input3 = structVal1.input
        val structVal2 = when (val tryResult = this.parseAnnotationValues(input3)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Boolean>, Error>(tryResult.errValue()) }
        val input4 = structVal2.input
        val structVal3 = when (val tryResult = this.parseAnnotationClose(input4)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Boolean>, Error>(tryResult.errValue()) }
        val input5 = structVal3.input
        // If the critical flag is set, then we automatically return an error
        // because we don't support any non-time-zone annotations. When the
        // critical flag isn't set, we're "permissive" and just validate that
        // the syntax is correct (as we've already done at this point).
        if (critical) {
            return Result.Err<Parsed<Boolean>, Error>(err("found unsupported RFC 9557 annotation with key {key:?} with the critical flag ('!') set", key = Bytes(key)))
        }
        return Result.Ok<Parsed<Boolean>, Error>(Parsed(value = true, input = input5))
    }

    public open fun parseTzAnnotationIanaName(input: List<UByte>): Result<Parsed<List<UByte>>, Error> {
        val input1 = input
        val mkname = slicer(input1)
        val structVal = when (val tryResult = this.parseTzAnnotationLeadingChar(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<List<UByte>>, Error>(tryResult.errValue()) }
        var input2 = structVal.input
        while (true) {
            val structVal1 = this.parseTzAnnotationChar(input2)
            val didConsume = structVal1.value
            val unconsumed = structVal1.input
            if (!didConsume) {
                break
            }
            input2 = unconsumed
        }
        return Result.Ok<Parsed<List<UByte>>, Error>(Parsed(value = mkname(input2), input = input2))
    }

    public open fun parseAnnotationKey(input: List<UByte>): Result<Parsed<List<UByte>>, Error> {
        val input1 = input
        val mkkey = slicer(input1)
        val structVal = when (val tryResult = this.parseAnnotationKeyLeadingChar(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<List<UByte>>, Error>(tryResult.errValue()) }
        var input2 = structVal.input
        while (true) {
            val structVal1 = this.parseAnnotationKeyChar(input2)
            val didConsume = structVal1.value
            val unconsumed = structVal1.input
            if (!didConsume) {
                break
            }
            input2 = unconsumed
        }
        return Result.Ok<Parsed<List<UByte>>, Error>(Parsed(value = mkkey(input2), input = input2))
    }

    // N.B. If we ever actually need the values, this should probably return a
    // `List<[UByte]>`. (Well, no, because that wouldn't be good for core-only
    // configurations. So it will probably need to be something else. But,
    // probably Jiff will never care about other values.)
    public open fun parseAnnotationValues(input: List<UByte>): Result<Parsed<Unit>, Error> {
        val input1 = input
        val structVal = when (val tryResult = this.parseAnnotationValue(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Unit>, Error>(tryResult.errValue()) }
        var input2 = structVal.input
        while (input2.startsWith("-".encodeToByteArray())) {
            input2 = input2[1 until input2.size]
            val structVal1 = when (val tryResult = this.parseAnnotationValue(input2)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<Unit>, Error>(tryResult.errValue()) }
            val unconsumed = structVal1.input
            input2 = unconsumed
        }
        return Result.Ok<Parsed<Unit>, Error>(Parsed(value = Unit, input = input2))
    }

    public open fun parseAnnotationValue(input: List<UByte>): Result<Parsed<List<UByte>>, Error> {
        val input1 = input
        val mkvalue = slicer(input1)
        val structVal = when (val tryResult = this.parseAnnotationValueLeadingChar(input1)) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Parsed<List<UByte>>, Error>(tryResult.errValue()) }
        var input2 = structVal.input
        while (true) {
            val structVal1 = this.parseAnnotationValueChar(input2)
            val didConsume = structVal1.value
            val unconsumed = structVal1.input
            if (!didConsume) {
                break
            }
            input2 = unconsumed
        }
        val value = mkvalue(input2)
        return Result.Ok<Parsed<List<UByte>>, Error>(Parsed(value = value, input = input2))
    }

    public open fun parseTzAnnotationLeadingChar(input: List<UByte>): Result<Parsed<Unit>, Error> {
        if (input.isEmpty()) {
            return Result.Err<Parsed<Unit>, Error>(err("expected the start of an RFC 9557 annotation or IANA time zone component name, but found end of input instead"))
        }
        if (!when (input[0]) {
            95u.toUByte(), 46u.toUByte(), in 65u.toUByte()..90u.toUByte(), in 97u.toUByte()..122u.toUByte() -> true
            else -> false
        }) {
            return Result.Err<Parsed<Unit>, Error>(err("expected ASCII alphabetic byte (or underscore or period) at the start of an RFC 9557 annotation or time zone component name, but found {:?} instead", io.github.kotlinmania.jiff.util.escape.Byte(input[0])))
        }
        return Result.Ok<Parsed<Unit>, Error>(Parsed(value = Unit, input = ((input).subList(1, (input).size))))
    }

    public open fun parseTzAnnotationChar(input: List<UByte>): Parsed<Boolean> {
        val isTzAnnotationChar =
            { byte ->
                when (byte) {
                    95u.toUByte(), 46u.toUByte(), 43u.toUByte(), 45u.toUByte(), in 48u.toUByte()..57u.toUByte(), in 65u.toUByte()..90u.toUByte(), in 97u.toUByte()..122u.toUByte() -> true
                    else -> false
                }
            }
        if (input.isEmpty() || !isTzAnnotationChar(input[0])) {
            return Parsed(value = false, input = input)
        }
        return Parsed(value = true, input = ((input).subList(1, (input).size)))
    }

    public open fun parseAnnotationKeyLeadingChar(input: List<UByte>): Result<Parsed<Unit>, Error> {
        if (input.isEmpty()) {
            return Result.Err<Parsed<Unit>, Error>(err("expected the start of an RFC 9557 annotation key, but found end of input instead"))
        }
        if (!when (input[0]) {
            95u.toUByte(), in 97u.toUByte()..122u.toUByte() -> true
            else -> false
        }) {
            return Result.Err<Parsed<Unit>, Error>(err("expected lowercase alphabetic byte (or underscore) at the start of an RFC 9557 annotation key, but found {:?} instead", io.github.kotlinmania.jiff.util.escape.Byte(input[0])))
        }
        return Result.Ok<Parsed<Unit>, Error>(Parsed(value = Unit, input = ((input).subList(1, (input).size))))
    }

    public open fun parseAnnotationKeyChar(input: List<UByte>): Parsed<Boolean> {
        val isAnnotationKeyChar =
            { byte -> when (byte) {
                95u.toUByte(), 45u.toUByte(), in 48u.toUByte()..57u.toUByte(), in 97u.toUByte()..122u.toUByte() -> true
                else -> false
            } }
        if (input.isEmpty() || !isAnnotationKeyChar(input[0])) {
            return Parsed(value = false, input = input)
        }
        return Parsed(value = true, input = ((input).subList(1, (input).size)))
    }

    public open fun parseAnnotationValueLeadingChar(input: List<UByte>): Result<Parsed<Unit>, Error> {
        if (input.isEmpty()) {
            return Result.Err<Parsed<Unit>, Error>(err("expected the start of an RFC 9557 annotation value, but found end of input instead"))
        }
        if (!when (input[0]) {
            in 48u.toUByte()..57u.toUByte(), in 65u.toUByte()..90u.toUByte(), in 97u.toUByte()..122u.toUByte() -> true
            else -> false
        }) {
            return Result.Err<Parsed<Unit>, Error>(err("expected alphanumeric ASCII byte at the start of an RFC 9557 annotation value, but found {:?} instead", io.github.kotlinmania.jiff.util.escape.Byte(input[0])))
        }
        return Result.Ok<Parsed<Unit>, Error>(Parsed(value = Unit, input = ((input).subList(1, (input).size))))
    }

    public open fun parseAnnotationValueChar(input: List<UByte>): Parsed<Boolean> {
        val isAnnotationValueChar =
            { byte -> when (byte) {
                in 48u.toUByte()..57u.toUByte(), in 65u.toUByte()..90u.toUByte(), in 97u.toUByte()..122u.toUByte() -> true
                else -> false
            } }
        if (input.isEmpty() || !isAnnotationValueChar(input[0])) {
            return Parsed(value = false, input = input)
        }
        return Parsed(value = true, input = ((input).subList(1, (input).size)))
    }

    public open fun parseAnnotationSeparator(input: List<UByte>): Result<Parsed<Unit>, Error> {
        if (input.isEmpty()) {
            return Result.Err<Parsed<Unit>, Error>(err("expected an '=' after parsing an RFC 9557 annotation key, but found end of input instead"))
        }
        if (input[0] != 61u.toUByte()) {
            // If we see a /, then it's likely the user was trying to insert a
            // time zone annotation in the wrong place.
            return Result.Err<Parsed<Unit>, Error>(if (input[0] == 47u.toUByte()) {
                err("expected an '=' after parsing an RFC 9557 annotation key, but found / instead (time zone annotations must come first)")
            } else {
                err("expected an '=' after parsing an RFC 9557 annotation key, but found {:?} instead", io.github.kotlinmania.jiff.util.escape.Byte(input[0]))
            })
        }
        return Result.Ok<Parsed<Unit>, Error>(Parsed(value = Unit, input = ((input).subList(1, (input).size))))
    }

    public open fun parseAnnotationClose(input: List<UByte>): Result<Parsed<Unit>, Error> {
        if (input.isEmpty()) {
            return Result.Err<Parsed<Unit>, Error>(err("expected an ']' after parsing an RFC 9557 annotation key and value, but found end of input instead"))
        }
        if (input[0] != 93u.toUByte()) {
            return Result.Err<Parsed<Unit>, Error>(err("expected an ']' after parsing an RFC 9557 annotation key and value, but found {:?} instead", io.github.kotlinmania.jiff.util.escape.Byte(input[0])))
        }
        return Result.Ok<Parsed<Unit>, Error>(Parsed(value = Unit, input = ((input).subList(1, (input).size))))
    }

    public open fun parseTzAnnotationClose(input: List<UByte>): Result<Parsed<Unit>, Error> {
        if (input.isEmpty()) {
            return Result.Err<Parsed<Unit>, Error>(err("expected an ']' after parsing an RFC 9557 time zone annotation, but found end of input instead"))
        }
        if (input[0] != 93u.toUByte()) {
            return Result.Err<Parsed<Unit>, Error>(err("expected an ']' after parsing an RFC 9557 time zone annotation, but found {:?} instead", io.github.kotlinmania.jiff.util.escape.Byte(input[0])))
        }
        return Result.Ok<Parsed<Unit>, Error>(Parsed(value = Unit, input = ((input).subList(1, (input).size))))
    }

    public companion object {
        /**
         * Create a new RFC 9557 annotation parser with the default configuration.
         */
        public fun new(): Parser = Parser(priv = Unit)
    }
}
