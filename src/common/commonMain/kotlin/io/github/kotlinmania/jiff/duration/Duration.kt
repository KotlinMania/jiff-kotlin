// port-lint: source duration.rs
package io.github.kotlinmania.jiff.duration

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.signedduration.SignedDuration
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.time.Duration as UnsignedDuration

/**
 * An internal type for abstracting over different duration types.
 */
public sealed class Duration {
    public data class Span(public var value: io.github.kotlinmania.jiff.span.Span) : Duration()
    public data class Signed(public var value: SignedDuration) : Duration()
    public data class Unsigned(public var value: UnsignedDuration) : Duration()

    /**
     * Convert this to a signed duration.
     *
     * This returns an error only in the case where this is an unsigned
     * duration with a number of whole seconds that exceeds `| Long.MIN |`.
     */
    public open fun toSigned(): Result<SDuration, Error> {
        return when (this) {
            is Duration.Span -> {
                val (span) = this as Duration.Span
                Result.Ok<SDuration, Error>(SDuration.Span(span))
            }
            is Duration.Signed -> {
                val (sdur) = this as Duration.Signed
                Result.Ok<SDuration, Error>(SDuration.Absolute(sdur))
            }
            is Duration.Unsigned -> {
                val (udur) = this as Duration.Unsigned
                val sdur1 =
                    when (val tryResult = SignedDuration.tryFrom(udur).withContext({
                        err("unsigned duration {udur:?} exceeds Jiff's limits")
                    })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<SDuration, Error>(tryResult.errValue()) }
                Result.Ok<SDuration, Error>(SDuration.Absolute(sdur1))
            }
        }
    }

    /**
     * Negates this duration.
     *
     * When the duration is a span, this can never fail because a span defines
     * its min and max values such that negation is always possible.
     *
     * When the duration is signed, then this attempts to return a signed
     * duration and only falling back to an unsigned duration when the number
     * of seconds corresponds to `Long.MIN`.
     *
     * When the duration is unsigned, then this fails when the whole seconds
     * exceed the absolute value of `Long.MIN`. Otherwise, a signed duration
     * is returned.
     *
     * The failures for large unsigned durations here are okay because the
     * point at which absolute durations overflow on negation, they would also
     * cause overflow when adding or subtracting to *any* valid datetime value
     * for *any* datetime type in this crate. So while the error message may
     * be different, the actual end result is the same (failure).
     *
     * Note: Write unit tests for this.
     */
    public open fun checkedNeg(): Result<Duration, Error> {
        return when (this) {
            is Duration.Span -> {
                val (span) = this as Duration.Span
                Result.Ok<Duration, Error>(Duration.Span(span.negate()))
            }
            is Duration.Signed -> {
                val (sdur) = this as Duration.Signed
                // We try to stick with signed durations, but in the case
                // where negation fails, we can represent its negation using
                // an unsigned duration.
                when (val matchVal = sdur.checkedNeg()) {
                    null -> {
                        val udur = UnsignedDuration.new(Long.MIN_VALUE.unsignedAbs(), sdur.subsecNanos().unsignedAbs())
                        Result.Ok<Duration, Error>(Duration.Unsigned(udur))
                    }
                    else -> {
                        val sdur1 = matchVal
                        Result.Ok<Duration, Error>(Duration.Signed(sdur1))
                    }
                }
            }
            is Duration.Unsigned -> {
                val (udur1) = this as Duration.Unsigned
                // We can permit negating i64.Min.unsignedAbs() to
                // i64.Min, but we need to handle it specially since
                // i64.Min.unsignedAbs() exceeds i64.Max.
                val sdur2 =
                    if (udur1.asSecs() == Long.MIN_VALUE.unsignedAbs()) {
                        SignedDuration.newWithoutNanoOverflow(Long.MIN_VALUE, -Int.tryFrom(udur1.subsecNanos()).unwrap())
                    } else {
                        // The negation here is always correct because it can only
                        // panic with `sdur.asSecs() == Long.MIN`, which is
                        // impossible because it must be positive.
                        //
                        // Otherwise, this is the only failure point in this entire
                        // routine. And specifically, we fail here in precisely
                        // the cases where `udur.asSecs()> | Long.MIN |`.
                        -when (val tryResult = SignedDuration.tryFrom(udur1).withContext({
                            err("failed to negate unsigned duration {udur:?}")
                        })) { is Result.Ok<*, *> -> tryResult.okValue(); is Result.Err<*, *> -> return Result.Err<Duration, Error>(tryResult.errValue()) }
                    }
                Result.Ok<Duration, Error>(Duration.Signed(sdur2))
            }
        }
    }

    /**
     * Returns true if and only if this duration is negative.
     */
    public open fun isNegative(): Boolean =
        when (this) {
            is Duration.Span -> {
                val (span) = this as Duration.Span
                span.isNegative()
            }
            is Duration.Signed -> {
                val (sdur) = this as Duration.Signed
                sdur.isNegative()
            }
            is Duration.Unsigned -> false
        }

    public companion object {
        public fun from(span: io.github.kotlinmania.jiff.span.Span): Duration = Duration.Span(span)

        public fun from(sdur: SignedDuration): Duration = Duration.Signed(sdur)

        public fun from(udur: UnsignedDuration): Duration = Duration.Unsigned(udur)
    }
}

/**
 * An internal type for abstracting over signed durations.
 *
 * This is typically converted to from a `Duration`. It enables callers
 * downstream to implement datetime arithmetic on only two duration types
 * instead of doing it for three duration types (including
 * `std.time.Duration`).
 *
 * The main thing making this idea work is that if an unsigned duration cannot
 * fit into a signed duration, then it would overflow any calculation on any
 * datetime type in Jiff anyway. If this weren't true, then we'd need to
 * support doing actual arithmetic with unsigned durations separately from
 * signed durations.
 */
public sealed class SDuration {
    public data class Span(public var value: io.github.kotlinmania.jiff.span.Span) : SDuration()
    public data class Absolute(public var value: SignedDuration) : SDuration()
}
