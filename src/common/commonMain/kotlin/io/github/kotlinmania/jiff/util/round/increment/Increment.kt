// port-lint: source util/round/increment.rs
package io.github.kotlinmania.jiff.util.round.increment

import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.util.t.C
import io.github.kotlinmania.jiff.util.t.Constant
import io.github.kotlinmania.jiff.util.t.HOURS_PER_CIVIL_DAY
import io.github.kotlinmania.jiff.util.t.MICROS_PER_CIVIL_DAY
import io.github.kotlinmania.jiff.util.t.MICROS_PER_MILLI
import io.github.kotlinmania.jiff.util.t.MILLIS_PER_CIVIL_DAY
import io.github.kotlinmania.jiff.util.t.MILLIS_PER_SECOND
import io.github.kotlinmania.jiff.util.t.MINUTES_PER_CIVIL_DAY
import io.github.kotlinmania.jiff.util.t.MINUTES_PER_HOUR
import io.github.kotlinmania.jiff.util.t.NANOS_PER_CIVIL_DAY
import io.github.kotlinmania.jiff.util.t.NANOS_PER_MICRO
import io.github.kotlinmania.jiff.util.t.NoUnits
import io.github.kotlinmania.jiff.util.t.NoUnits128
import io.github.kotlinmania.jiff.util.t.SECONDS_PER_CIVIL_DAY
import io.github.kotlinmania.jiff.util.t.SECONDS_PER_MINUTE
import io.github.kotlinmania.rustlang.core.cmp.max
import io.github.kotlinmania.rustlang.core.result.Result

// This module provides logic for validating rounding increments.
//
// Each of the types we support rounding for have their own logic for how the
// rounding increment is validated. For example, when rounding timestamps, only
// rounding increments up to hours are supported. But when rounding datetimes,
// rounding increments up to days are supported. Similarly, rounding increments
// for time units must divide evenly into 1 unit of the next highest unit.

/**
 * Validates the given rounding increment for the given unit.
 *
 * This validation ensures the rounding increment is valid for rounding spans.
 */
public fun forSpan(unit: Unit, increment: Long): Result<NoUnits128, Error> {
    // Indexed by `Unit`.
    val LIMIT: List<Constant> = listOf(NANOS_PER_MICRO, MICROS_PER_MILLI, MILLIS_PER_SECOND, SECONDS_PER_MINUTE, MINUTES_PER_HOUR, HOURS_PER_CIVIL_DAY)
    // We allow any kind of increment for calendar units, but for time units,
    // they have to divide evenly into the next highest unit (and also be less
    // than that). The reason for this is that calendar units vary, where as
    // for time units, given a balanced span, you know that time units will
    // always spill over into days so that hours/minutes/... will never exceed
    // 24/60/...
    return if (unit >= Unit.Day) {
        // We specifically go from NoUnits to NoUnits128 here instead of
        // directly to NoUnits128 to ensure our increment bounds match the
        // bounds of i64 and not i128.
        Result.Ok<NoUnits128, Error>(NoUnits128.rfrom(NoUnits.newUnchecked(increment)))
    } else {
        getWithLimit(unit, increment, "span", LIMIT)
    }
}

/**
 * Validates the given rounding increment for the given unit.
 *
 * This validation ensures the rounding increment is valid for rounding
 * datetimes (both civil and time zone aware).
 */
public fun forDatetime(unit: Unit, increment: Long): Result<NoUnits128, Error> {
    // Indexed by `Unit`.
    val LIMIT: List<Constant> = listOf(NANOS_PER_MICRO, MICROS_PER_MILLI, MILLIS_PER_SECOND, SECONDS_PER_MINUTE, MINUTES_PER_HOUR, HOURS_PER_CIVIL_DAY, Constant(2))
    return getWithLimit(unit, increment, "datetime", LIMIT)
}

/**
 * Validates the given rounding increment for the given unit.
 *
 * This validation ensures the rounding increment is valid for rounding
 * civil times.
 */
public fun forTime(unit: Unit, increment: Long): Result<NoUnits128, Error> {
    // Indexed by `Unit`.
    val LIMIT: List<Constant> = listOf(NANOS_PER_MICRO, MICROS_PER_MILLI, MILLIS_PER_SECOND, SECONDS_PER_MINUTE, MINUTES_PER_HOUR, HOURS_PER_CIVIL_DAY)
    return getWithLimit(unit, increment, "time", LIMIT)
}

/**
 * Validates the given rounding increment for the given unit.
 *
 * This validation ensures the rounding increment is valid for rounding
 * timestamps.
 */
public fun forTimestamp(unit: Unit, increment: Long): Result<NoUnits128, Error> {
    // Indexed by `Unit`.
    val MAX: List<Constant> = listOf(NANOS_PER_CIVIL_DAY, MICROS_PER_CIVIL_DAY, MILLIS_PER_CIVIL_DAY, SECONDS_PER_CIVIL_DAY, MINUTES_PER_CIVIL_DAY, HOURS_PER_CIVIL_DAY)
    return getWithMax(unit, increment, "timestamp", MAX)
}

public fun getWithLimit(unit: Unit, increment: Long, what: String, limit: List<Constant>): Result<NoUnits128, Error> {
    // OK because `NoUnits` specifically allows any `Long` value.
    val increment1 = NoUnits.newUnchecked(increment)
    if (increment1 <= 0) {
        return Result.Err<NoUnits128, Error>(err("rounding increment {increment} for {unit} must be greater than zero", unit = unit.plural()))
    }
    val mustDivide = limit.getOrNull(unit.toInt()) ?: return Result.Err<NoUnits128, Error>(err("{what} rounding does not support {unit}", unit = unit.plural()))
    val mustDivide1 = NoUnits.rfrom(mustDivide)
    return if (increment1 >= mustDivide1 || mustDivide1 % increment1 != C(0)) {
        Result.Err<NoUnits128, Error>(err("increment {increment} for rounding {what} to {unit} must be 1) less than {must_divide}, 2) divide into it evenly and 3) greater than zero", unit = unit.plural()))
    } else {
        Result.Ok<NoUnits128, Error>(NoUnits128.rfrom(increment1))
    }
}

public fun getWithMax(unit: Unit, increment: Long, what: String, max: List<Constant>): Result<NoUnits128, Error> {
    // OK because `NoUnits` specifically allows any `Long` value.
    val increment1 = NoUnits.newUnchecked(increment)
    if (increment1 <= 0) {
        return Result.Err<NoUnits128, Error>(err("rounding increment {increment} for {unit} must be greater than zero", unit = unit.plural()))
    }
    val mustDivide = max.getOrNull(unit.toInt()) ?: return Result.Err<NoUnits128, Error>(err("{what} rounding does not support {unit}", unit = unit.plural()))
    val mustDivide1 = NoUnits.rfrom(mustDivide)
    return if (increment1 > mustDivide1 || mustDivide1 % increment1 != C(0)) {
        Result.Err<NoUnits128, Error>(err("increment {increment} for rounding {what} to {unit} must be 1) less than or equal to {must_divide}, 2) divide into it evenly and 3) greater than zero", unit = unit.plural()))
    } else {
        Result.Ok<NoUnits128, Error>(NoUnits128.rfrom(increment1))
    }
}
