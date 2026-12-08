// port-lint: tests tz/zic.rs
package io.github.kotlinmania.jiff.tz.zic

import io.github.kotlinmania.btree.BTreeMap
import io.github.kotlinmania.insta.assertDebugSnapshot
import io.github.kotlinmania.jiff.civil.date
import io.github.kotlinmania.jiff.civil.date.Date
import io.github.kotlinmania.jiff.civil.datetime.DateTime
import io.github.kotlinmania.jiff.civil.time.Time
import io.github.kotlinmania.jiff.civil.weekday.Weekday
import io.github.kotlinmania.jiff.error.Error
import io.github.kotlinmania.jiff.error.context
import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.error.withContext
import io.github.kotlinmania.jiff.span.Span
import io.github.kotlinmania.jiff.span.SpanFieldwise
import io.github.kotlinmania.jiff.span.Unit
import io.github.kotlinmania.jiff.span.day
import io.github.kotlinmania.jiff.timestamp.Timestamp
import io.github.kotlinmania.jiff.tz.offset.Dst
import io.github.kotlinmania.jiff.tz.offset.Offset
import io.github.kotlinmania.jiff.util.parse.fraction
import io.github.kotlinmania.jiff.util.parse.i64
import io.github.kotlinmania.jiff.util.rangeint.Ri16
import io.github.kotlinmania.jiff.util.rangeint.Ri32
import io.github.kotlinmania.jiff.util.t.FractionalNanosecond
import io.github.kotlinmania.jiff.util.t.Month
import io.github.kotlinmania.jiff.util.t.c
import io.github.kotlinmania.rustlang.alloc.alloc.Global
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.alloc.vec.Vec
import io.github.kotlinmania.rustlang.alloc.vec.new
import io.github.kotlinmania.rustlang.core.char.methods.isAsciiAlphabetic
import io.github.kotlinmania.rustlang.core.char.methods.isAsciiDigit
import io.github.kotlinmania.rustlang.core.clone.clone
import io.github.kotlinmania.rustlang.core.convert.num.tryFrom
import io.github.kotlinmania.rustlang.core.mem.get
import io.github.kotlinmania.rustlang.core.num.checkedAdd
import io.github.kotlinmania.rustlang.core.num.checkedSub
import io.github.kotlinmania.rustlang.core.num.saturatingMul
import io.github.kotlinmania.rustlang.core.ops.range.RangeInclusive
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.core.slice.getMut
import io.github.kotlinmania.rustlang.core.slice.len
import io.github.kotlinmania.rustlang.core.slice.splitAt
import io.github.kotlinmania.rustlang.core.str.Lines
import io.github.kotlinmania.rustlang.core.str.fromStr
import io.github.kotlinmania.rustlang.core.str.fromUtf8
import io.github.kotlinmania.rustlang.core.str.len
import io.github.kotlinmania.rustlang.core.str.rustChars

// !!!!! THIS FILE IS NOT CURRENTLY INCLUDED IN JIFF !!!!!
//
// WIP: I have dreams of providing a time zone database that could be backed by
// tzdb's plain text files (which are the input to the `zic` TZif compiler).
// But while I got as far as writing a complete parser for the format, actually
// turning the data into something that can be used as a `TimeZone` has proven
// quite difficult. I've read the code in `zic.c` quite a bit, but it's
// essentially inscrutable. I think I could probably port it, but the problem is
// that it's designed to convert these data types into a TZif file, where as I'd
// more like to use them directly to implement the `TimeZone` methods. Howard
// Hinnant's `tz` C++ library does this, but its implementation is quite tortured
// as well.
//
// The main complexity here is that in order to interpret any given AT field
// (including a Zone's UNTIL field), you need to resolve any previous rules
// in order to compute the correct SAVE offset. That's because AT (and UNTIL)
// fields can be in "wall," "standard" or "universal" time, with "wall" being the
// default and most common. In "wall" time, you need to know the right offset to
// apply.
//
// This seems also especially precarious for dealing with ambiguous (gaps & folds)
// times. What happens when they straddle a Zone boundary for example?
//
// My thinking here is that the right way to move forward is the following:
//
// * A zic-backed time zone database would be a `ZicP` internally.
// * When a specific time zone is requested, an in-memory TZif data type is
// generated for just that time zone. We don't need to generate the TZif binary
// data, but rather, use the `tz.iana.binary.Tzif` data type directly.
// * This includes generating POSIX TZ strings for future datetimes (which is
// apparently not always possible since zic data is more expressive than what
// POSIX TZ strings can represent).
//
// If we can do that, then we're home free because `Tzif` does everything we want.
// I think this is probably the right approach for the following reasons:
//
// 1. The zic format is clearly designed for this particular usage scenario.
// So we'd be doing something for which there is known working (albeit in
// inscrubtable C) code that accomplishes the same goal.
// 2. Time zone lookups would be much faster. That is, even if we figured out how
// to adapt the zic data types below to do time zone lookups, they are likely
// going to involve more overhead than what Tzif does. And if we were to try
// and speed them up, it's likely we'd just wind up converging to the Tzif data
// type anyway.
//
// Basically, we need to write our own zic compiler to make this work. I decided
// this was beyond the scope of what I wanted to do for the initial Jiff release,
// so I abandoned this approach.
//
// Also, why even bother with the plain text zic files in the first place? Well,
// it's nice for a couple reasons:
//
// 1. It's a fair bit smaller than the full collection of binary files. Somewhere
// around half the size.
// 2. They can be concatenated into one giant text file. And indeed, on some Unix
// systems, `/ usr / share / zoneinfo / tzdata.zi` is the complete database in plain
// text format.
// 3. The plain text version has "links," which lets one determine the aliases for
// various time zones. Although it seems like `backward` would help, it isn't
// always included in `/ usr / share / zoneinfo`. And, well, `tzdata.zi` isn't either,
// for example, on macOS.
//
// -----
//
// This module provides support for zic plain text files from the [Time Zone
// Database].
//
// These text files are used by tzdb's `zic` compiler to produce the binary
// TZif files commonly found in the `/ usr / share / zoneinfo` directory of Unix
// systems. The text files are sometimes found in the same directory. For example,
// `/ usr / share / zoneinfo / tzdata.zi` is a single file on my Archlinux system that
// contains the entire set of time zones from tzdb. But my macOS system does not
// have this file.
//
// Generally speaking, the main benefit of the text file is that it is much
// smaller. The entirety of tzdb can fit into a single 100KB zic file, where as
// the corresponding binary data is at least 10 times as big. Moreover, the zic
// files contain symbolic links between time zones such that it's possible to
// determine whether two time zones are distinct or not.
//
// The main down side of the zic formatted files is that they don't contain
// pre-computed instants and are generally more complex to deal with. This in turn
// means that offset lookups for both instants and civil datetimes are typically
// slower than for a TZif backed time zone.
//
// Note that the format parsed here is described in `man zic`.
//
// # Organization
//
// Types ending with `P` (for "parsed") are meant to be a structured
// representation of the data from the zic file. The data at this point is
// validated as much as possible, but it does not include all validation. For
// example, a `ZoneFirstP` with a named reference to a set of rules that does not
// exist is perfectly fine. But conversion to higher level non-`P` types will fail
// in such cases.
//
// [Time Zone Database]: https://www.iana.org/time-zones

public open class Zic internal constructor(
    zonesCtorArg: BTreeMap<RustAllocString, Zone>,
    linksCtorArg: BTreeMap<RustAllocString, Zone>,
) {
    public var zones: BTreeMap<RustAllocString, Zone> = zonesCtorArg
        internal set

    public var links: BTreeMap<RustAllocString, Zone> = linksCtorArg
        internal set

    public companion object {
        public operator fun invoke(
            zones: BTreeMap<RustAllocString, Zone>,
            links: BTreeMap<RustAllocString, Zone>,
        ): Zic = Zic(
            zonesCtorArg = zones,
            linksCtorArg = links,
        )

        public fun default(): Zic = Zic(null as BTreeMap<RustAllocString, Zone>, null as BTreeMap<RustAllocString, Zone>)

        public fun new(zicp: ZicP): Result<Zic, Error> {
            error("unsupported")
        }
    }
}

public open class TimeZone(
    public var inner: TimeZoneInner,
) {
    public companion object
}

public open class TimeZoneInner internal constructor(
    /**
     * The canonical name for a time zone, according to tzdb. There can only
     * be one of these, and it is the name with which the `Zone` line used.
     */
    public var name: RustAllocString,
    aliasesCtorArg: Vec<RustAllocString, Global>,
    zonesCtorArg: Vec<Zone, Global>,
) {
    /**
     * A list of zero or more aliases for this time zone created via `Link`
     * lines.
     */
    public var aliases: Vec<RustAllocString, Global> = aliasesCtorArg
        internal set

    /**
     * A sequence of one or more "zones" that make up this time zone. Each
     * zone is active until a certain point in time, at which some other zone
     * takes over. Each zone can reference a distinct set of rules, and thus
     * the specific zone to use for any given time dictates how DST is
     * computed for that time.
     */
    public var zones: Vec<Zone, Global> = zonesCtorArg
        internal set

    public companion object {
        public operator fun invoke(
            name: RustAllocString,
            aliases: Vec<RustAllocString, Global>,
            zones: Vec<Zone, Global>,
        ): TimeZoneInner = TimeZoneInner(
            name = name,
            aliasesCtorArg = aliases,
            zonesCtorArg = zones,
        )
    }
}

public open class Zone(
    /**
     * The offset to add to UTC to get standard time for this time zone.
     */
    public var offset: Offset,
    /**
     * The rules for determining the offset from standard time to use for this
     * time zone.
     */
    public var rules: Rules,
    /**
     * The format to use when rendering a time zone abbreviation.
     */
    public var format: ZoneFormatP,
    /**
     * The timestamp until which this zone is active (exclusive).
     */
    public var untilTimestamp: Timestamp,
    /**
     * The wall clock time until which this zone is active (exclusive).
     */
    public var untilWall: DateTime,
) {
    public companion object
}

public open class Rules(
    public var inner: RulesInner,
) {
    public companion object {
        /**
         * Create a single rule group from a set of parsed rules.
         *
         * This can also return an error if converting from the more flexible
         * parsed type to the more structured `Rule` fails in some way. For
         * example, if the SAVE field has an offset bigger (or smaller) than what
         * Jiff supports.
         *
         * # Panics
         *
         * Callers must ensure that the given group is non-empty and that every
         * rule in the group has the same name.
         */
        public fun new(rulesp: Vec<RuleP, Global>): Result<Rules, Error> {
            check(!rulesp.isEmpty()) { "rule group must be non-empty" }
            var inner = RulesInner(name = rulesp.get(0).name.name.clone(), rules = Vec.new<Rule>())
            for (r in rulesp) {
                check(inner.name == r.name.name)
                val dst = Dst.from(r.save.suffix() == RuleSaveSuffixP.Dst)
                val offset =
                    when (val tryResult = r.save.toOffset().mapErr({ e ->
                        err("SAVE value in rule {:?} is too big: {e}", inner.name)
                    })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Rules, Error>(tryResult.errValue()) }
                val years = when (val tryResult = r.years().mapErr({ e -> e.context(err("rule {:?}", inner.name)) })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Rules, Error>(tryResult.errValue()) }
                val month = r.inn.month
                val letters = r.letters.part
                val day = r.on
                val at = r.at
                val rule = Rule(dst = dst, offset = offset, letters = letters, years = years, month = month, day = day, at = at)
                inner.rules.push(rule)
            }
            return Result.Ok<Rules, Error>(Rules(inner = inner))
        }
    }
}

public open class RulesInner internal constructor(
    public var name: RustAllocString,
    rulesCtorArg: Vec<Rule, Global>,
) {
    public var rules: Vec<Rule, Global> = rulesCtorArg
        internal set

    public companion object {
        public operator fun invoke(
            name: RustAllocString,
            rules: Vec<Rule, Global>,
        ): RulesInner = RulesInner(
            name = name,
            rulesCtorArg = rules,
        )
    }
}

public open class Rule internal constructor(
    public var dst: Dst,
    public var offset: Offset,
    public var letters: RustAllocString,
    yearsCtorArg: RangeInclusive<io.github.kotlinmania.jiff.util.t.Year>,
    public var month: io.github.kotlinmania.jiff.util.t.Month,
    public var day: RuleOnP,
    public var at: RuleAtP,
) {
    public var years: RangeInclusive<io.github.kotlinmania.jiff.util.t.Year> = yearsCtorArg
        internal set

    public companion object {
        public operator fun invoke(
            dst: Dst,
            offset: Offset,
            letters: RustAllocString,
            years: RangeInclusive<io.github.kotlinmania.jiff.util.t.Year>,
            month: io.github.kotlinmania.jiff.util.t.Month,
            day: RuleOnP,
            at: RuleAtP,
        ): Rule = Rule(
            dst = dst,
            offset = offset,
            letters = letters,
            yearsCtorArg = years,
            month = month,
            day = day,
            at = at,
        )
    }
}

/**
 * A collection of parsed lines from zero or more zic input files.
 */
public open class ZicP internal constructor(
    rulesCtorArg: BTreeMap<RustAllocString, Vec<RuleP, Global>>,
    zonesCtorArg: BTreeMap<RustAllocString, ZoneP>,
    linksCtorArg: BTreeMap<RustAllocString, LinkP>,
) {
    public var rules: BTreeMap<RustAllocString, Vec<RuleP, Global>> = rulesCtorArg
        internal set

    public var zones: BTreeMap<RustAllocString, ZoneP> = zonesCtorArg
        internal set

    public var links: BTreeMap<RustAllocString, LinkP> = linksCtorArg
        internal set

    /**
     * Parse the zic data given into this zic value.
     */
    public open fun parse(src: String): Result<Unit, Error> = this.parseWithFields(FieldParser.new(src))

    /**
     * Parse the zic data given into this zic value. If the data given isn't
     * valid UTF-8, then this returns an error.
     */
    public open fun parseBytes(src: List<UByte>): Result<Unit, Error> {
        return this.parseWithFields(when (val tryResult = FieldParser.fromBytes(src)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) })
    }

    /**
     * Parse the zic data from the given field parser.
     */
    public open fun parseWithFields(parser: FieldParser): Result<Unit, Error> {
        while (when (val tryResult = parser.readNextFields()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }) {
            when (val tryResult = this.parseOne(parser).mapErr({ e -> e.context(err("line {}", parser.lineNumber)) })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
        }
        when (val matchVal = parser.continuationZoneFor) {
            null -> {}
            else -> {
                return err(err("expected continuation zone line for {name:?}, but found end of data instead"))
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    /**
     * Parse a single line as a sequence of fields into this zic data.
     */
    public open fun parseOne(p: FieldParser): Result<Unit, Error> {
        // Guaranteed by `readNextFields`
        check(!p.fields.isEmpty())
        when (val matchVal = p.continuationZoneFor.also { p.continuationZoneFor = null }) {
            null -> {}
            else -> {
                val name = matchVal
                val zone =
                    when (val tryResult = ZoneContinuationP.parse(p.fields).mapErr({ e ->
                        e.context("failed to parse continuation 'Zone' line")
                    })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
                val moreContinuations = zone.until != null
                // OK because `p.continuationZoneFor` is only set when we have
                // seen a first zone with the corresponding name.
                this.zones.getMut(name)!!.continuations.push(zone)
                // Update our parser state if we expect another continuation line.
                if (moreContinuations) {
                    p.continuationZoneFor = name
                }
                return Result.Ok<Unit, Error>(Unit)
            }
        }
        val (first, rest) = Pair(p.fields.get(0), ((p.fields).asSlice().subList(1, (p.fields).len())))
        if (first.startsWith("R") && "Rule".startsWith(first)) {
            val rule = when (val tryResult = RuleP.parse(rest).mapErr({ e -> e.context("failed to parse 'Rule' line") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            val name1 = rule.name.name.clone()
            this.rules.entry(name1).orDefault().push(rule)
        } else if (first.startsWith("Z") && "Zone".startsWith(first)) {
            val first1 = when (val tryResult = ZoneFirstP.parse(rest).mapErr({ e -> e.context("failed to parse first 'Zone' line") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            val name2 = first1.name.name.clone()
            if (first1.until != null) {
                p.continuationZoneFor = name2.clone()
            }
            val zone1 = ZoneP(first = first1, continuations = Vec.new<ZoneContinuationP>())
            if (this.links.containsKey(name2)) {
                return err(err("found zone with name {name:?} that conflicts with a link of the same name"))
            }
            when (val matchVal1 = this.zones.insert(name2, zone1)) {
                null -> {}
                else -> {
                    val previousZone = matchVal1
                    return err(err("found duplicate zone for {:?}", previousZone.first.name.name))
                }
            }
        } else if (first.startsWith("L") && "Link".startsWith(first)) {
            val link = when (val tryResult = LinkP.parse(rest).mapErr({ e -> e.context("failed to parse 'Link' line") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Unit, Error>(tryResult.errValue()) }
            val name3 = link.name.name.clone()
            if (this.zones.containsKey(name3)) {
                return err(err("found link with name {name:?} that conflicts with a zone of the same name"))
            }
            when (val matchVal2 = this.links.insert(name3, link)) {
                null -> {}
                else -> {
                    val previousLink = matchVal2
                    return err(err("found duplicate link for {:?}", previousLink.name.name))
                }
            }
            // N.B. We don't check that the link's target name refers to some
            // other zone/link here, because the corresponding zone/link might
            // be defined later.
        } else {
            return err(err("unrecognized zic line: {first:?}"))
        }
        return Result.Ok<Unit, Error>(Unit)
    }

    public companion object {
        public operator fun invoke(
            rules: BTreeMap<RustAllocString, Vec<RuleP, Global>>,
            zones: BTreeMap<RustAllocString, ZoneP>,
            links: BTreeMap<RustAllocString, LinkP>,
        ): ZicP = ZicP(
            rulesCtorArg = rules,
            zonesCtorArg = zones,
            linksCtorArg = links,
        )

        public fun default(): ZicP = ZicP(null as BTreeMap<RustAllocString, Vec<RuleP, Global>>, null as BTreeMap<RustAllocString, ZoneP>, null as BTreeMap<RustAllocString, LinkP>)
    }
}

/**
 * A rule that determines when a particular amount of time should be added to
 * a zone's standard time.
 */
public open class RuleP(
    /**
     * The name of this rule. The name can be referenced by zero or more
     * zones in their RULES field. It is guaranteed to be non-empty.
     */
    public var name: RuleNameP,
    /**
     * The year at which this rule begins, inclusive.
     */
    public var from: RuleFromP,
    /**
     * The year at which this rule ends, inclusive.
     */
    public var to: RuleToP,
    /**
     * The month at which this rule becomes active.
     */
    public var inn: RuleInP,
    /**
     * The day of the month at which this rule becomes active.
     */
    public var on: RuleOnP,
    /**
     * The time of day at which this rule becomes active.
     */
    public var at: RuleAtP,
    /**
     * The amount of time to add to standard time when this rule is active.
     */
    public var save: RuleSaveP,
    /**
     * The latters that make up the variable part of a zone's abbreviation.
     */
    public var letters: RuleLettersP,
) {
    public open fun clone(): RuleP = RuleP(name, from, to, inn, on, at, save, letters)

    public open fun years(): Result<RangeInclusive<io.github.kotlinmania.jiff.util.t.Year>, Error> {
        val start = this.from.year
        val end =
            when (val matchVal = this.to) {
                RuleToP.Max -> io.github.kotlinmania.jiff.util.t.Year.MAX_SELF
                RuleToP.Only -> start
                is RuleToP.Year -> {
                    val year = matchVal.year
                    year
                }
            }
        if (start > end) {
            return err(err("found start year {start} to be greater than end year {end}"))
        }
        return Result.Ok<RangeInclusive<io.github.kotlinmania.jiff.util.t.Year>, Error>(RangeInclusive(start, end, false))
    }

    public companion object {
        public fun parse(fields: List<String>): Result<RuleP, Error> {
            if (fields.size != 9) {
                return err(err("expected exactly 9 fields for rule, but found {} fields", fields.size))
            }
            val (nameField, fields1) = Pair(fields[0], ((fields).subList(1, (fields).size)))
            val (fromField, fields2) = Pair(fields1[0], fields1[1 until fields1.size])
            val (toField, fields3) = Pair(fields2[0], fields2[1 until fields2.size])
            val (reservedField, fields4) = Pair(fields3[0], fields3[1 until fields3.size])
            val (inField, fields5) = Pair(fields4[0], fields4[1 until fields4.size])
            val (onField, fields6) = Pair(fields5[0], fields5[1 until fields5.size])
            val (atField, fields7) = Pair(fields6[0], fields6[1 until fields6.size])
            val (saveField, fields8) = Pair(fields7[0], fields7[1 until fields7.size])
            val (lettersField, fields9) = Pair(fields8[0], fields8[1 until fields8.size])
            val name = when (val tryResult = nameField.parse<RuleNameP>().mapErr({ e -> e.context("failed to parse NAME field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleP, Error>(tryResult.errValue()) }
            val from = when (val tryResult = fromField.parse<RuleFromP>().mapErr({ e -> e.context("failed to parse FROM field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleP, Error>(tryResult.errValue()) }
            val to = when (val tryResult = toField.parse<RuleToP>().mapErr({ e -> e.context("failed to parse TO field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleP, Error>(tryResult.errValue()) }
            val inn = when (val tryResult = inField.parse<RuleInP>().mapErr({ e -> e.context("failed to parse IN field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleP, Error>(tryResult.errValue()) }
            val on = when (val tryResult = onField.parse<RuleOnP>().mapErr({ e -> e.context("failed to parse ON field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleP, Error>(tryResult.errValue()) }
            val at = when (val tryResult = atField.parse<RuleAtP>().mapErr({ e -> e.context("failed to parse AT field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleP, Error>(tryResult.errValue()) }
            val save = when (val tryResult = saveField.parse<RuleSaveP>().mapErr({ e -> e.context("failed to parse SAVE field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleP, Error>(tryResult.errValue()) }
            val letters = when (val tryResult = lettersField.parse<RuleLettersP>().mapErr({ e -> e.context("failed to parse LETTERS field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleP, Error>(tryResult.errValue()) }
            return Result.Ok<RuleP, Error>(RuleP(name = name, from = from, to = to, inn = inn, on = on, at = at, save = save, letters = letters))
        }
    }
}

/**
 * A group of one or more `Zone` lines.
 *
 * A group of zones alwasys starts with a `Zone` line that has a name, and is
 * followed by zero or more continuation `Zone` lines.
 */
public open class ZoneP internal constructor(
    /**
     * The first zone line, alwasys present.
     */
    public var first: ZoneFirstP,
    continuationsCtorArg: Vec<ZoneContinuationP, Global>,
) {
    /**
     * All continuation lines, may be empty.
     */
    public var continuations: Vec<ZoneContinuationP, Global> = continuationsCtorArg
        internal set

    public open fun clone(): ZoneP = ZoneP(first, continuations)

    public companion object {
        public operator fun invoke(
            first: ZoneFirstP,
            continuations: Vec<ZoneContinuationP, Global>,
        ): ZoneP = ZoneP(
            first = first,
            continuationsCtorArg = continuations,
        )
    }
}

/**
 * The parser representation of a `Zone` line.
 */
public open class ZoneFirstP(
    /**
     * The name of the zone.
     */
    public var name: ZoneNameP,
    /**
     * The offset to add to UTC to get "standard" time for this zone.
     */
    public var stdoff: ZoneStdoffP,
    /**
     * The rules to apply for this zone. When `None`, standard time always
     * applies.
     */
    public var rules: ZoneRulesP,
    /**
     * The format to use when rendering a time zone abbreviation.
     */
    public var format: ZoneFormatP,
    /**
     * The zone is active until this time.
     *
     * When present, it implies the existence of a continuation zone following
     * this one. When absent, it is the last zone for the given name.
     */
    public var until: ZoneUntilP?,
) {
    public open fun clone(): ZoneFirstP = ZoneFirstP(name, stdoff, rules, format, until)

    public companion object {
        public fun parse(fields: List<String>): Result<ZoneFirstP, Error> {
            if (fields.size < 4) {
                return err(err("first ZONE line must have at least 4 fields"))
            }
            val (nameField, fields1) = Pair(fields[0], ((fields).subList(1, (fields).size)))
            val (stdoffField, fields2) = Pair(fields1[0], fields1[1 until fields1.size])
            val (rulesField, fields3) = Pair(fields2[0], fields2[1 until fields2.size])
            val (formatField, fields4) = Pair(fields3[0], fields3[1 until fields3.size])
            val name = when (val tryResult = nameField.parse<ZoneNameP>().mapErr({ e -> e.context("failed to parse NAME field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneFirstP, Error>(tryResult.errValue()) }
            val stdoff = when (val tryResult = stdoffField.parse<ZoneStdoffP>().mapErr({ e -> e.context("failed to parse STDOFF field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneFirstP, Error>(tryResult.errValue()) }
            val rules = when (val tryResult = rulesField.parse<ZoneRulesP>().mapErr({ e -> e.context("failed to parse RULES field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneFirstP, Error>(tryResult.errValue()) }
            val format = when (val tryResult = formatField.parse<ZoneFormatP>().mapErr({ e -> e.context("failed to parse FORMAT field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneFirstP, Error>(tryResult.errValue()) }
            val until =
                if (fields4.isEmpty()) {
                    null
                } else {
                    when (val tryResult = ZoneUntilP.parse(fields4).mapErr({ e -> e.context("failed to parse UNTIL field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneFirstP, Error>(tryResult.errValue()) }
                }
            return Result.Ok<ZoneFirstP, Error>(ZoneFirstP(name = name, stdoff = stdoff, rules = rules, format = format, until = until))
        }
    }
}

/**
 * The parser representation of a `Zone` line.
 */
public open class ZoneContinuationP(
    /**
     * The offset to add to UTC to get "standard" time for this zone.
     */
    public var stdoff: ZoneStdoffP,
    /**
     * The rules to apply for this zone. When `None`, standard time always
     * applies.
     */
    public var rules: ZoneRulesP,
    /**
     * The format to use when rendering a time zone abbreviation.
     */
    public var format: ZoneFormatP,
    /**
     * The zone is active until this time.
     *
     * When present, it implies the existence of a continuation zone following
     * this one. When absent, it is the last zone line for a particular name.
     */
    public var until: ZoneUntilP?,
) {
    public open fun clone(): ZoneContinuationP = ZoneContinuationP(stdoff, rules, format, until)

    public companion object {
        public fun parse(fields: List<String>): Result<ZoneContinuationP, Error> {
            if (fields.size < 3) {
                return err(err("continuation ZONE line must have at least 3 fields"))
            }
            val (stdoffField, fields1) = Pair(fields[0], ((fields).subList(1, (fields).size)))
            val (rulesField, fields2) = Pair(fields1[0], fields1[1 until fields1.size])
            val (formatField, fields3) = Pair(fields2[0], fields2[1 until fields2.size])
            val stdoff = when (val tryResult = stdoffField.parse<ZoneStdoffP>().mapErr({ e -> e.context("failed to parse STDOFF field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneContinuationP, Error>(tryResult.errValue()) }
            val rules = when (val tryResult = rulesField.parse<ZoneRulesP>().mapErr({ e -> e.context("failed to parse RULES field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneContinuationP, Error>(tryResult.errValue()) }
            val format = when (val tryResult = formatField.parse<ZoneFormatP>().mapErr({ e -> e.context("failed to parse FORMAT field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneContinuationP, Error>(tryResult.errValue()) }
            val until =
                if (fields3.isEmpty()) {
                    null
                } else {
                    when (val tryResult = ZoneUntilP.parse(fields3).mapErr({ e -> e.context("failed to parse UNTIL field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneContinuationP, Error>(tryResult.errValue()) }
                }
            return Result.Ok<ZoneContinuationP, Error>(ZoneContinuationP(stdoff = stdoff, rules = rules, format = format, until = until))
        }
    }
}

/**
 * The parsed representation of a `Link` line.
 */
public open class LinkP(
    /**
     * The time zone being linked. This must be the name of some other `Zone`
     * or `Link`.
     */
    public var target: ZoneNameP,
    /**
     * The name of the link.
     */
    public var name: ZoneNameP,
) {
    public open fun clone(): LinkP = LinkP(target, name)

    public companion object {
        public fun parse(fields: List<String>): Result<LinkP, Error> {
            if (fields.size != 2) {
                return err(err("expected exactly 2 fields after LINK, but found {}", fields.size))
            }
            val target = when (val tryResult = fields[0].parse<ZoneNameP>().mapErr({ e -> e.context("failed to parse LINK target") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<LinkP, Error>(tryResult.errValue()) }
            val name = when (val tryResult = fields[1].parse<ZoneNameP>().mapErr({ e -> e.context("failed to parse LINK name") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<LinkP, Error>(tryResult.errValue()) }
            return Result.Ok<LinkP, Error>(LinkP(target = target, name = name))
        }
    }
}

/**
 * The name of a rule.
 */
public open class RuleNameP(
    public var name: RustAllocString,
) {
    public open fun clone(): RuleNameP = RuleNameP(name)

    public companion object {
        public fun fromStr(name: String): Result<RuleNameP, Error> {
            // The `man zic` docs say:
            //
            // > The name must start with a character that is neither an ASCII
            // > digit nor "-" nor "+". To allow for future extensions, an
            // > unquoted name should not contain characters from the set
            // > "!$%&'()*,/:;<=>?@[\]^`(|)~".
            //
            // We check that it doesn't start with [0-9+-] but don't bother
            // checking whether the name contains any of the other special
            // characters anywhere. It seems fine to skip that for now, and because
            // we don't actually know at this point whether the field was quoted
            // or not. We erase that information. We could rejigger things to keep
            // that information around, but... Meh.
            return if (name.isEmpty()) {
                err(err("NAME field for rule cannot be empty"))
            } else if (name.startsWith({ ch -> when (ch) {
                in '0'..'9', '+', '-' -> true
                else -> false
            } })) {
                err(err("NAME field cannot begin with a digit, + or -, but {name:?} begins with one of those"))
            } else {
                Result.Ok<RuleNameP, Error>(RuleNameP(name = RustAllocString.from(name)))
            }
        }
    }
}

/**
 * The year at which this rule begins (inclusive).
 */
public open class RuleFromP(
    public var year: io.github.kotlinmania.jiff.util.t.Year,
) {
    public open fun clone(): RuleFromP = RuleFromP(year)

    public companion object {
        public fun fromStr(from: String): Result<RuleFromP, Error> {
            val year = when (val tryResult = parseYear(from).mapErr({ e -> e.context("failed to parse FROM field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleFromP, Error>(tryResult.errValue()) }
            return Result.Ok<RuleFromP, Error>(RuleFromP(year = year))
        }
    }
}

/**
 * The year at which this rule ends (inclusive).
 */
public sealed class RuleToP {
    /**
     * The indefinite future.
     */
    public data object Max : RuleToP()
    /**
     * Repeat the year given in the FROM field.
     */
    public data object Only : RuleToP()
    /**
     * A specific year at which the rules ends. The year is an inclusive
     * bound, but must be greater than or equal to the year in the FROM
     * field of the rule.
     */
    public data class Year(public var year: io.github.kotlinmania.jiff.util.t.Year) : RuleToP()

    public fun rustEquals(other: RuleToP): Boolean = this == other

    public companion object {
        public fun fromStr(to: String): Result<RuleToP, Error> {
            return if (to.startsWith("m") && "maximum".startsWith(to)) {
                Result.Ok<RuleToP, Error>(RuleToP.Max)
            } else if (to.startsWith("o") && "only".startsWith(to)) {
                Result.Ok<RuleToP, Error>(RuleToP.Only)
            } else {
                val year = when (val tryResult = parseYear(to).mapErr({ e -> e.context("failed to parse TO field") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleToP, Error>(tryResult.errValue()) }
                Result.Ok<RuleToP, Error>(RuleToP.Year(year = year))
            }
        }
    }
}

/**
 * The month in which a rule becomes active.
 */
public open class RuleInP(
    public var month: io.github.kotlinmania.jiff.util.t.Month,
) {
    public open fun clone(): RuleInP = RuleInP(month)

    public companion object {
        public fun fromStr(field: String): Result<RuleInP, Error> {
            val MONTH_PREFIXES: List<Triple<UByte, String, String>> = listOf(Triple(1u.toUByte(), "January", "Ja"), Triple(2u.toUByte(), "February", "F"), Triple(3u.toUByte(), "March", "Mar"), Triple(4u.toUByte(), "April", "Ap"), Triple(5u.toUByte(), "May", "May"), Triple(6u.toUByte(), "June", "Jun"), Triple(7u.toUByte(), "July", "Jul"), Triple(8u.toUByte(), "August", "Au"), Triple(9u.toUByte(), "September", "S"), Triple(10u.toUByte(), "October", "O"), Triple(11u.toUByte(), "November", "N"), Triple(12u.toUByte(), "December", "D"))
            for ((number, name, prefix) in MONTH_PREFIXES) {
                if (field.startsWith(prefix) && name.startsWith(field)) {
                    val month = io.github.kotlinmania.jiff.util.t.Month.new(number)!!
                    return Result.Ok<RuleInP, Error>(RuleInP(month = month))
                }
            }
            return err(err("unrecognized month name: {field:?}"))
        }
    }
}

/**
 * The day of the month in which a rule becomes active.
 */
public sealed class RuleOnP {
    /**
     * A specific fixed day of a month.
     */
    public data class Day(public var day: io.github.kotlinmania.jiff.util.t.Day) : RuleOnP()
    /**
     * The last weekday of a month.
     */
    public data class Last(public var weekday: Weekday) : RuleOnP()
    /**
     * The weekday on or before a particular day of the month.
     */
    public data class OnOrBefore(public var weekday: Weekday, public var day: io.github.kotlinmania.jiff.util.t.Day) : RuleOnP()
    /**
     * The weekday on or after a particular day of the month.
     */
    public data class OnOrAfter(public var weekday: Weekday, public var day: io.github.kotlinmania.jiff.util.t.Day) : RuleOnP()

    public fun rustEquals(other: RuleOnP): Boolean = this == other

    /**
     * Given a year and a month, return the specific date for this "day of the
     * month" specification.
     */
    public open fun date(year: io.github.kotlinmania.jiff.util.t.Year, month: io.github.kotlinmania.jiff.util.t.Month): Result<Date, Error> {
        return when (this) {
            is RuleOnP.Day -> {
                val day = this.day
                Date.newRanged(year, month, day)
            }
            is RuleOnP.Last -> {
                val weekday = this.weekday
                // Always a valid month given that year/month are valid.
                val date = Date.newRanged(year, month, c(1L)).unwrap()
                date.nthWeekdayOfMonth(-1, weekday)
            }
            is RuleOnP.OnOrBefore -> {
                val weekday1 = this.weekday
                val day1 = this.day
                val start = when (val tryResult = when (val tryResult = Date.newRanged(year, month, day1)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }.checkedAdd(1.day())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
                // nthWeekday returns "before" instead of "on or before," so
                // offset the date by a day to get "on or before" semantics.
                start.nthWeekday(-1, weekday1)
            }
            is RuleOnP.OnOrAfter -> {
                val weekday2 = this.weekday
                val day2 = this.day
                val start1 = when (val tryResult = when (val tryResult = Date.newRanged(year, month, day2)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }.checkedSub(1.day())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Date, Error>(tryResult.errValue()) }
                // nthWeekday returns "after" instead of "on or after," so
                // offset the date by a day to get "on or after" semantics.
                start1.nthWeekday(1, weekday2)
            }
        }
    }

    public companion object {
        public fun fromStr(field: String): Result<RuleOnP, Error> {
            return if (field.startsWith("last")) {
                val weekday = when (val tryResult = parseWeekday(field.substring(4))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleOnP, Error>(tryResult.errValue()) }
                Result.Ok<Last, Error>(RuleOnP.Last(weekday = weekday))
            } else when (val matchVal1 = field.indexOf("<=").takeIf { it >= 0 }) {
                null -> {
                    when (val matchVal = field.indexOf(">=").takeIf { it >= 0 }) {
                        null -> {
                            if (field.rustChars().all({ ch -> ch.isAsciiDigit() })) {
                                val day = when (val tryResult = parseDay(field)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleOnP, Error>(tryResult.errValue()) }
                                // We don't check that `day` is valid for the month given in the IN
                                // field. That gets checked at a higher level.
                                Result.Ok<Last, Error>(RuleOnP.Day(day = day))
                            } else {
                                err(err("unrecognized format for day-of-month: {field:?}"))
                            }
                        }
                        else -> {
                            val i = matchVal
                            val weekday1 = when (val tryResult = parseWeekday(field.substring(0 until i))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleOnP, Error>(tryResult.errValue()) }
                            val day1 = when (val tryResult = parseDay(field.substring(i + 2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleOnP, Error>(tryResult.errValue()) }
                            Result.Ok<Last, Error>(RuleOnP.OnOrAfter(weekday = weekday1, day = day1))
                        }
                    }
                }
                else -> {
                    val i1 = matchVal1
                    val weekday2 = when (val tryResult = parseWeekday(field.substring(0 until i1))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleOnP, Error>(tryResult.errValue()) }
                    val day2 = when (val tryResult = parseDay(field.substring(i1 + 2))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleOnP, Error>(tryResult.errValue()) }
                    Result.Ok<Last, Error>(RuleOnP.OnOrBefore(weekday = weekday2, day = day2))
                }
            }
        }
    }
}

/**
 * The time of day at which a rule becomes active.
 */
public open class RuleAtP(
    /**
     * The amount of time to add to the start of the day specified by
     * `RuleOnP`. This may be negative.
     */
    public var span: SpanFieldwise,
    /**
     * An optional suffix indicating how to interpret the overall time at
     * which a rule takes effect. As I understand it, this applies to the
     * entire datetime that is specified by IN, ON and AT and not just the
     * AT portion. (Because the suffix may cause the datetime to have an
     * offset applied to it, and that offset can change the day!)
     *
     * When not present, wall clock time is assumed.
     */
    internal var suffix: RuleAtSuffixP?,
) {
    public open fun clone(): RuleAtP = RuleAtP(span, suffix)

    /**
     * Returns the suffix for this AT field.
     *
     * When the suffix is absent, a default is selected.
     */
    public open fun suffix(): RuleAtSuffixP = (this.suffix ?: RuleAtSuffixP.default())

    public companion object {
        public fun fromStr(at: String): Result<RuleAtP, Error> {
            if (at.isEmpty()) {
                return err(err("empty field is not a valid AT value"))
            }
            val (spanString, suffixString) = run { val s = at; val i = at.length - 1; Pair(s.substring(0, i), s.substring(i)) }
            return if (suffixString.chars().all({ ch -> ch.isAsciiAlphabetic() })) {
                val span = when (val tryResult = parseSpan(spanString)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleAtP, Error>(tryResult.errValue()) }.fieldwise()
                val suffix = when (val tryResult = suffixString.parse()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleAtP, Error>(tryResult.errValue()) }
                Result.Ok<RuleAtP, Error>(RuleAtP(span = span, suffix = suffix))
            } else {
                val span1 = when (val tryResult = parseSpan(at)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleAtP, Error>(tryResult.errValue()) }.fieldwise()
                Result.Ok<RuleAtP, Error>(RuleAtP(span = span1, suffix = null))
            }
        }
    }
}

/**
 * The optional suffix that may be applied to the AT field of a rule.
 */
public sealed class RuleAtSuffixP {
    public data object Wall : RuleAtSuffixP()
    public data object Standard : RuleAtSuffixP()
    public data object Universal : RuleAtSuffixP()

    public fun rustEquals(other: RuleAtSuffixP): Boolean = this == other

    private fun kmDiscriminant(): Int =
        when (this) {
        Wall -> 0
        Standard -> 1
        Universal -> 2
        }

    public fun toByte(): Byte = kmDiscriminant().toByte()

    public fun toUByte(): UByte = kmDiscriminant().toUByte()

    public fun toShort(): Short = kmDiscriminant().toShort()

    public fun toUShort(): UShort = kmDiscriminant().toUShort()

    public fun toInt(): Int = kmDiscriminant()

    public fun toUInt(): UInt = kmDiscriminant().toUInt()

    public fun toLong(): Long = kmDiscriminant().toLong()

    public fun toULong(): ULong = kmDiscriminant().toULong()

    public companion object {
        public fun fromStr(suffix: String): Result<RuleAtSuffixP, Error> =
            when (suffix) {
                "w" -> Result.Ok<RuleAtSuffixP, Error>(RuleAtSuffixP.Wall)
                "s" -> Result.Ok<RuleAtSuffixP, Error>(RuleAtSuffixP.Standard)
                "u", "g", "z" -> Result.Ok<RuleAtSuffixP, Error>(RuleAtSuffixP.Universal)
                else -> err(err("unrecognized AT time suffix {suffix:?}"))
            }
    }
}

/**
 * The amount of time to add to standard time when the corresponding rule is
 * in effect.
 */
public open class RuleSaveP(
    /**
     * The amount of time to add. This may be negative.
     */
    public var span: SpanFieldwise,
    /**
     * An optional suffix indicating how the resulting time after applying
     * this rule should be interpreted. When absent, this defaults to DST.
     */
    internal var suffix: RuleSaveSuffixP?,
) {
    public open fun clone(): RuleSaveP = RuleSaveP(span, suffix)

    /**
     * Returns this "save" time as an offset.
     *
     * If the span is too long to fit in an offset, then an error is returned.
     */
    public open fun toOffset(): Result<Offset, Error> {
        // Note: I think `zic` rounds to the nearest second, breaking ties to
        // the nearest even second?
        val seconds = when (val tryResult = Span.fromInvariantNanoseconds(Unit.Second, this.span.value.toInvariantNanoseconds())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Offset, Error>(tryResult.errValue()) }.getSeconds()
        val seconds1 =
            when (val tryResult = Int.tryFrom(seconds).mapErr({
                Error.range("SAVE seconds", seconds, Int.MIN_VALUE, Int.MAX_VALUE)
            })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Offset, Error>(tryResult.errValue()) }
        return Offset.fromSeconds(seconds1)
    }

    /**
     * Returns the suffix for this SAVE field.
     *
     * When the suffix is absent, a default is selected based on the time
     * span in the field.
     */
    public open fun suffix(): RuleSaveSuffixP =
        (this.suffix ?: run {
            if (this.span.value.isZero()) {
                RuleSaveSuffixP.Standard
            } else {
                RuleSaveSuffixP.Dst
            }
        })

    public companion object {
        public fun fromStr(at: String): Result<RuleSaveP, Error> {
            if (at.isEmpty()) {
                return err(err("empty field is not a valid SAVE value"))
            }
            val (spanString, suffixString) = run { val s = at; val i = at.length - 1; Pair(s.substring(0, i), s.substring(i)) }
            return if (suffixString.chars().all({ ch -> ch.isAsciiAlphabetic() })) {
                val span = when (val tryResult = parseSpan(spanString)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleSaveP, Error>(tryResult.errValue()) }.fieldwise()
                val suffix = when (val tryResult = suffixString.parse()) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleSaveP, Error>(tryResult.errValue()) }
                Result.Ok<RuleSaveP, Error>(RuleSaveP(span = span, suffix = suffix))
            } else {
                val span1 = when (val tryResult = parseSpan(at)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<RuleSaveP, Error>(tryResult.errValue()) }.fieldwise()
                Result.Ok<RuleSaveP, Error>(RuleSaveP(span = span1, suffix = null))
            }
        }
    }
}

/**
 * The optional suffix for the `SAVE` field of a `Rule` line.
 *
 * The default for this depends on the time duration. When it's `0`, the
 * default suffix is `Standard`. Otherwise, it's `Dst`.
 */
public sealed class RuleSaveSuffixP {
    /**
     * The resulting time after applying the corresponding rule should be
     * treated as standard time.
     */
    public data object Standard : RuleSaveSuffixP()
    /**
     * The resulting time after applying the corresponding rule should be
     * treated as DST time.
     */
    public data object Dst : RuleSaveSuffixP()

    public fun rustEquals(other: RuleSaveSuffixP): Boolean = this == other

    private fun kmDiscriminant(): Int =
        when (this) {
        Standard -> 0
        Dst -> 1
        }

    public fun toByte(): Byte = kmDiscriminant().toByte()

    public fun toUByte(): UByte = kmDiscriminant().toUByte()

    public fun toShort(): Short = kmDiscriminant().toShort()

    public fun toUShort(): UShort = kmDiscriminant().toUShort()

    public fun toInt(): Int = kmDiscriminant()

    public fun toUInt(): UInt = kmDiscriminant().toUInt()

    public fun toLong(): Long = kmDiscriminant().toLong()

    public fun toULong(): ULong = kmDiscriminant().toULong()

    public companion object {
        public fun fromStr(suffix: String): Result<RuleSaveSuffixP, Error> =
            when (suffix) {
                "s" -> Result.Ok<RuleSaveSuffixP, Error>(RuleSaveSuffixP.Standard)
                "d" -> Result.Ok<RuleSaveSuffixP, Error>(RuleSaveSuffixP.Dst)
                else -> err(err("unrecognized SAVE time suffix {suffix:?}"))
            }
    }
}

/**
 * The latters that make up the variable part of a zone's abbreviation.
 *
 * For example, if a zone's format is `E % sT`, then the letters might be
 * `S` or `D` for standard time and DST, respectively.
 */
public open class RuleLettersP(
    /**
     * The actual value that should be interpolated. It may be absent, in
     * which case, the empty string should be substituted.
     */
    public var part: RustAllocString,
) {
    public open fun clone(): RuleLettersP = RuleLettersP(part)

    public companion object {
        public fun fromStr(letters: String): Result<RuleLettersP, Error> {
            val part =
                if (letters == "-") {
                    RustAllocString.new()
                } else {
                    RustAllocString.from(letters)
                }
            return Result.Ok<RuleLettersP, Error>(RuleLettersP(part = part))
        }
    }
}

/**
 * The name of a zone.
 */
public open class ZoneNameP(
    public var name: RustAllocString,
) {
    public open fun clone(): ZoneNameP = ZoneNameP(name)

    public companion object {
        public fun fromStr(name: String): Result<ZoneNameP, Error> {
            if (name.isEmpty()) {
                return err(err("zone names cannot be empty"))
            }
            for (component in name.split('/')) {
                if (component == "." || component == "..") {
                    return err(err("component {component:?} in zone name {name:?} cannot be \".\" or \"..\""))
                }
            }
            return Result.Ok<ZoneNameP, Error>(ZoneNameP(name = RustAllocString.from(name)))
        }
    }
}

/**
 * The offset to add to UTC to get "standard" time for a zone.
 */
public open class ZoneStdoffP(
    /**
     * The duration. This only uses units of hours or lower.
     */
    public var span: SpanFieldwise,
) {
    public open fun clone(): ZoneStdoffP = ZoneStdoffP(span)

    public companion object {
        public fun fromStr(stdoff: String): Result<ZoneStdoffP, Error> {
            val span = when (val tryResult = parseSpan(stdoff)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneStdoffP, Error>(tryResult.errValue()) }.fieldwise()
            return Result.Ok<ZoneStdoffP, Error>(ZoneStdoffP(span = span))
        }
    }
}

/**
 * The rule specification for a zone.
 */
public sealed class ZoneRulesP {
    /**
     * No rules are used. Standard time always applies.
     */
    public data object None : ZoneRulesP()
    /**
     * This zone uses a set of rules with the given name.
     */
    public data class Named(public var value: RuleNameP) : ZoneRulesP()
    /**
     * An inline rule corresponding to a fixed offset from standard time for
     * this zone.
     */
    public data class Save(public var value: RuleSaveP) : ZoneRulesP()

    public fun rustEquals(other: ZoneRulesP): Boolean = this == other

    public companion object {
        public fun fromStr(rules: String): Result<ZoneRulesP, Error> {
            return if (rules.startsWith({ ch: Char -> ch == '-' || ch.isAsciiDigit() })) {
                // RuleSaveP actually accounts for the lone '-' case, so this is
                // technically redundant case analysis. But it is called out
                // specifically in the docs, so we parse it separately anyway.
                if (rules == "-") {
                    Result.Ok<ZoneRulesP, Error>(ZoneRulesP.None)
                } else {
                    Result.Ok<ZoneRulesP, Error>(ZoneRulesP.Save(when (val tryResult = rules.parse(RuleSaveP::parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneRulesP, Error>(tryResult.errValue()) }))
                }
            } else {
                Result.Ok<ZoneRulesP, Error>(ZoneRulesP.Named(when (val tryResult = rules.parse(RuleNameP::parse)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneRulesP, Error>(tryResult.errValue()) }))
            }
        }
    }
}

/**
 * The format of the abbreviation for this zone, including when it's in DST.
 */
public sealed class ZoneFormatP {
    /**
     * This corresponds to a format that contains a `% s`, where the `% s` is
     * meant to be interpolated with the letters specified in a matching rule.
     */
    public data class Variable(public var before: RustAllocString, public var after: RustAllocString) : ZoneFormatP()
    /**
     * This corresponds to the `% z` format, where the abbreviation should
     * be a human readable rendering of the offset applied.
     */
    public data object Offset : ZoneFormatP()
    /**
     * This corresponds to the `STD / DST` format, where `STD` is the abbreviation
     * for standard time, and `DST` is the abbreviation for DST.
     */
    public data class Pair(public var std: RustAllocString, public var dst: RustAllocString) : ZoneFormatP()
    /**
     * A static string that never changes.
     */
    public data class Static(public var format: RustAllocString) : ZoneFormatP()

    public fun rustEquals(other: ZoneFormatP): Boolean = this == other

    public companion object {
        public fun fromStr(format: String): Result<ZoneFormatP, Error> {
            fun checkAbbrev(abbrev: String): Result<RustAllocString, Error> {
                if (abbrev.isEmpty()) {
                    return err(err("empty abbreviations are not allowed"))
                }
                val isOk =
                    { ch -> when (ch) {
                        '+', '-', in '0'..'9', in 'A'..'Z', in 'a'..'z' -> true
                        else -> false
                    } }
                if (!abbrev.rustChars().all(isOk)) {
                    return err(err("abbreviation {abbrev:?} contains invalid character; only \"+\", \"-\" and ASCII alpha-numeric characters are allowed"))
                }
                return Result.Ok<RustAllocString, Error>(RustAllocString.from(abbrev))
            }
            return if (format == "%z") {
                Result.Ok<ZoneFormatP, Error>(ZoneFormatP.Offset)
            } else when (val matchVal1 = format.let { s -> val d = "%s"; val idx = s.indexOf(d); if (idx < 0) null else Pair(s.substring(0, idx), s.substring(idx + d.length)) }) {
                null -> {
                    when (val matchVal = format.let { s -> val d = "/"; val idx = s.indexOf(d); if (idx < 0) null else Pair(s.substring(0, idx), s.substring(idx + d.length)) }) {
                        null -> {
                            Result.Ok<ZoneFormatP, Error>(ZoneFormatP.Static(format = when (val tryResult = checkAbbrev(format)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneFormatP, Error>(tryResult.errValue()) }))
                        }
                        else -> {
                            val std = matchVal.first
                            val dst = matchVal.second
                            Result.Ok<ZoneFormatP, Error>(ZoneFormatP.Pair(std = when (val tryResult = checkAbbrev(std)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneFormatP, Error>(tryResult.errValue()) }, dst = when (val tryResult = checkAbbrev(dst)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneFormatP, Error>(tryResult.errValue()) }))
                        }
                    }
                }
                else -> {
                    val before = matchVal1.first
                    val after = matchVal1.second
                    Result.Ok<ZoneFormatP, Error>(ZoneFormatP.Variable(before = when (val tryResult = checkAbbrev(before)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneFormatP, Error>(tryResult.errValue()) }, after = when (val tryResult = checkAbbrev(after)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneFormatP, Error>(tryResult.errValue()) }))
                }
            }
        }
    }
}

/**
 * The time until a particular zone is active.
 *
 * This time is treated as an exclusive boundary. That is, times at precisely
 * this point are not governed by its corresponding zone.
 */
public sealed class ZoneUntilP {
    public data class Year(public var year: io.github.kotlinmania.jiff.util.t.Year) : ZoneUntilP()
    public data class YearMonth(public var year: io.github.kotlinmania.jiff.util.t.Year, public var month: RuleInP) : ZoneUntilP()
    public data class YearMonthDay(public var year: io.github.kotlinmania.jiff.util.t.Year, public var month: RuleInP, public var day: RuleOnP) : ZoneUntilP()
    public data class YearMonthDayTime(public var year: io.github.kotlinmania.jiff.util.t.Year, public var month: RuleInP, public var day: RuleOnP, public var duration: RuleAtP) : ZoneUntilP()

    public fun rustEquals(other: ZoneUntilP): Boolean = this == other

    public open fun toDatetime(): Result<DateTime, Error> {
        val date = when (val tryResult = this.on().date(this.year(), this.month())) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
        val dt = when (val tryResult = date.toDatetime(Time.midnight()).checkedAdd(this.at().span.value)) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<DateTime, Error>(tryResult.errValue()) }
        return Result.Ok<DateTime, Error>(dt)
    }

    public open fun year(): io.github.kotlinmania.jiff.util.t.Year =
        when (this) {
            is io.github.kotlinmania.jiff.util.t.Year -> {
                val year = this.year
                year
            }
            is ZoneUntilP.YearMonth -> {
                val year1 = this.year
                year1
            }
            is ZoneUntilP.YearMonthDay -> {
                val year2 = this.year
                year2
            }
            is ZoneUntilP.YearMonthDayTime -> {
                val year3 = this.year
                year3
            }
        }

    public open fun month(): io.github.kotlinmania.jiff.util.t.Month =
        when (this) {
            is io.github.kotlinmania.jiff.util.t.Year -> io.github.kotlinmania.jiff.util.t.Month.N(1)
            is ZoneUntilP.YearMonth -> {
                val month = this.month
                month.month
            }
            is ZoneUntilP.YearMonthDay -> {
                val month1 = this.month
                month1.month
            }
            is ZoneUntilP.YearMonthDayTime -> {
                val month2 = this.month
                month2.month
            }
        }

    public open fun on(): RuleOnP =
        when (this) {
            is io.github.kotlinmania.jiff.util.t.Year, is ZoneUntilP.YearMonth -> {
                RuleOnP.Day(day = io.github.kotlinmania.jiff.util.t.Day.N(1))
            }
            is ZoneUntilP.YearMonthDay -> {
                val day = this.day
                day
            }
            is ZoneUntilP.YearMonthDayTime -> {
                val day1 = this.day
                day1
            }
        }

    public open fun at(): RuleAtP =
        when (this) {
            is io.github.kotlinmania.jiff.util.t.Year, is ZoneUntilP.YearMonth, is ZoneUntilP.YearMonthDay -> {
                RuleAtP(span = Span.new().fieldwise(), suffix = null)
            }
            is ZoneUntilP.YearMonthDayTime -> {
                val duration = this.duration
                duration
            }
        }

    public companion object {
        public fun parse(fields: List<String>): Result<ZoneUntilP, Error> {
            if (fields.isEmpty()) {
                return err(err("expected at least a year"))
            }
            val (yearField, fields1) = Pair(fields[0], ((fields).subList(1, (fields).size)))
            val year = when (val tryResult = parseYear(yearField).mapErr({ e -> e.context("failed to parse year") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneUntilP, Error>(tryResult.errValue()) }
            if (fields1.isEmpty()) {
                return Result.Ok<ZoneUntilP, Error>(ZoneUntilP.Year(year = year))
            }
            val (monthField, fields2) = Pair(fields1[0], fields1[1 until fields1.size])
            val month = when (val tryResult = monthField.parse<RuleInP>().mapErr({ e -> e.context("failed to parse month") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneUntilP, Error>(tryResult.errValue()) }
            if (fields2.isEmpty()) {
                return Result.Ok<ZoneUntilP, Error>(ZoneUntilP.YearMonth(year = year, month = month))
            }
            val (dayField, fields3) = Pair(fields2[0], fields2[1 until fields2.size])
            val day = when (val tryResult = dayField.parse<RuleOnP>().mapErr({ e -> e.context("failed to parse day") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneUntilP, Error>(tryResult.errValue()) }
            if (fields3.isEmpty()) {
                return Result.Ok<ZoneUntilP, Error>(ZoneUntilP.YearMonthDay(year = year, month = month, day = day))
            }
            val (durationField, fields4) = Pair(fields3[0], fields3[1 until fields3.size])
            val duration = when (val tryResult = durationField.parse<RuleAtP>().mapErr({ e -> e.context("failed to parse time duration") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<ZoneUntilP, Error>(tryResult.errValue()) }
            if (!fields4.isEmpty()) {
                return err(err("expected no more fields after time of day, but found: {fields:?}", fields4 = fields4.join(" ")))
            }
            return Result.Ok<ZoneUntilP, Error>(ZoneUntilP.YearMonthDayTime(year = year, month = month, day = day, duration = duration))
        }
    }
}

/**
 * Parse a signed year value.
 *
 * This ensures the year is within the range supported by Jiff.
 */
internal fun parseYear(year: String): Result<io.github.kotlinmania.jiff.util.t.Year, Error> {
    val (sign, rest) =
        if (year.startsWith("-")) {
            Pair(io.github.kotlinmania.jiff.util.t.Sign.N(-1), year.substring(1))
        } else {
            Pair(io.github.kotlinmania.jiff.util.t.Sign.N(1), year)
        }
    val number = when (val tryResult = i64(rest.encodeToByteArray().map { it.toUByte() }).mapErr({ e -> e.context("failed to parse year") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<io.github.kotlinmania.jiff.util.t.Year, Error>(tryResult.errValue()) }
    val year1 = when (val tryResult = (io.github.kotlinmania.jiff.util.t.Year.new(number)?.let { Result.Ok<Ri16, Error>(it) } ?: Result.Err<Ri16, Error>(err("year is out of range: {number}")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<io.github.kotlinmania.jiff.util.t.Year, Error>(tryResult.errValue()) }
    return Result.Ok<io.github.kotlinmania.jiff.util.t.Year, Error>(year1 * sign)
}

/**
 * Parse a duration of time expressed in hours, minutes and seconds.
 *
 * The format is something like: `[-] H + [: M + [: S + [.N +]]]`, where `H` is any
 * ASCII digit. Minutes and seconds are limited to the values `0 - 59`,
 * inclusive. Nanoseconds are limited to a fraction of a second. (And the
 * format doesn't actually specify a maximum precision, but we don't support
 * anything beyond nanoseconds, and in practice, the value will get rounded to
 * the nearest second at a higher level.) Hours can seemingly be any number we
 * can reasonably represent. The leading `-` sign means it can be negative.
 * And as a special case, a `-` all on its own is equivalent to `0`.
 */
internal fun parseSpan(span: String): Result<Span, Error> {
    val span1 = span
    // This function is just brutal. I feel like I'm over-complicating it. I
    // suppoose we could probably do a little better here with a better set of
    // parser combinator helpers. But it's all inter-woven with parsing numbers
    // too.
    val rest = span1
    var (span2, sign, rest1) =
        if (rest.startsWith("-")) {
            // Special case where if the duration is just `-`, then it's equivalent
            // to zero.
            if (span1.length == 1) {
                return Result.Ok<Span, Error>(Span.new())
            }
            Triple(Span.new(), io.github.kotlinmania.jiff.util.t.Sign.N(-1), rest.substring(1))
        } else {
            Triple(Span.new(), io.github.kotlinmania.jiff.util.t.Sign.N(1), rest)
        }
    // Pluck out the hour component.
    val hourLen = rest1.rustChars().takeWhile({ c -> c.isAsciiDigit() }).count()
    val (hourDigits, rest2) = run { val s = rest1; val i = hourLen; Pair(s.substring(0, i), s.substring(i)) }
    if (hourDigits.isEmpty()) {
        return err(err("expected time duration to contain at least one hour digit"))
    }
    val hours = when (val tryResult = i64(hourDigits.encodeToByteArray().map { it.toUByte() }).mapErr({ e -> e.context("failed to parse hours in time duration") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
    span2 = when (val tryResult = span2.tryHours(hours.saturatingMul(sign.get().toLong())).mapErr({ err("duration hours '{hours:?}' is out of range") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
    if (rest2.isEmpty()) {
        return Result.Ok<Span, Error>(span2)
    }
    // Now pluck out the minute component.
    if (!rest2.startsWith(":")) {
        return err(err("expected ':' after hours, but found {rest:?}"))
    }
    val rest3 = rest2[1 until rest2.size]
    val minuteLen = rest3.chars().takeWhile({ c -> c.isAsciiDigit() }).count()
    val (minuteDigits, rest4) = rest3.splitAt(minuteLen)
    if (minuteDigits.isEmpty()) {
        return err(err("expected minute digits after 'HH:', but found {rest:?} instead"))
    }
    val minutes = when (val tryResult = i64(minuteDigits.encodeToByteArray().map { it.toUByte() }).mapErr({ e -> e.context("failed to parse minutes in time duration") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
    val minutesRanged = when (val tryResult = (io.github.kotlinmania.jiff.util.t.Minute.new(minutes)?.let { Result.Ok<Ri8, Error>(it) } ?: Result.Err<Ri8, Error>(err("duration minutes '{minutes:?}' is out of range")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
    span2 = span2.minutesRanged(minutesRanged * sign)
    if (rest4.isEmpty()) {
        return Result.Ok<Span, Error>(span2)
    }
    // Now pluck out the second component.
    if (!rest4.startsWith(":")) {
        return err(err("expected ':' after minutes, but found {rest:?}"))
    }
    val rest5 = rest4[1 until rest4.size]
    val secondLen = rest5.chars().takeWhile({ c -> c.isAsciiDigit() }).count()
    val (secondDigits, rest6) = rest5.splitAt(secondLen)
    if (secondDigits.isEmpty()) {
        return err(err("expected second digits after 'MM:', but found {rest:?} instead"))
    }
    val seconds = when (val tryResult = i64(secondDigits.encodeToByteArray().map { it.toUByte() }).mapErr({ e -> e.context("failed to parse seconds in time duration") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
    val secondsRanged = when (val tryResult = (io.github.kotlinmania.jiff.util.t.Second.new(seconds)?.let { Result.Ok<Ri8, Error>(it) } ?: Result.Err<Ri8, Error>(err("duration seconds '{seconds:?}' is out of range")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
    span2 = span2.secondsRanged(secondsRanged * sign)
    if (rest6.isEmpty()) {
        return Result.Ok<Span, Error>(span2)
    }
    // Now look for the fractional nanosecond component.
    if (!rest6.startsWith(".")) {
        return err(err("expected '.' after seconds, but found {rest:?}"))
    }
    val rest7 = rest6[1 until rest6.size]
    val nanosecondLen = rest7.chars().takeWhile({ c -> c.isAsciiDigit() }).count()
    val (nanosecondDigits, rest8) = rest7.splitAt(nanosecondLen)
    if (nanosecondDigits.isEmpty()) {
        return err(err("expected nanosecond digits after 'SS.', but found {rest:?} instead"))
    }
    val nanoseconds =
        when (val tryResult = fraction(nanosecondDigits.encodeToByteArray().map { it.toUByte() }, 9).mapErr({ e ->
            e.context("failed to parse nanoseconds in time duration")
        })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
    val nanosecondsRanged = when (val tryResult = (FractionalNanosecond.new(nanoseconds)?.let { Result.Ok<Ri32, Error>(it) } ?: Result.Err<Ri32, Error>(err("duration nanoseconds '{nanoseconds:?}' is out of range")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Span, Error>(tryResult.errValue()) }
    span2 = span2.nanosecondsRanged(nanosecondsRanged * sign)
    // We should have consumed everything at this point.
    if (!rest8.isEmpty()) {
        return err(err("found unrecognized trailing {rest:?} in time duration"))
    }
    return span2.rebalance(Unit.Hour)
}

/**
 * Parses a day of the month.
 *
 * This checks that the day is in the range 1-31, but otherwise doesn't
 * check that it is valid for a particular month.
 */
internal fun parseDay(string: String): Result<io.github.kotlinmania.jiff.util.t.Day, Error> {
    val number = when (val tryResult = i64(string.encodeToByteArray().map { it.toUByte() }).mapErr({ e -> e.context("failed to parse number for day") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<io.github.kotlinmania.jiff.util.t.Day, Error>(tryResult.errValue()) }
    val day = when (val tryResult = (io.github.kotlinmania.jiff.util.t.Day.new(number)?.let { Result.Ok<Ri8, Error>(it) } ?: Result.Err<Ri8, Error>(err("{number} is not a valid day")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<io.github.kotlinmania.jiff.util.t.Day, Error>(tryResult.errValue()) }
    return Result.Ok<io.github.kotlinmania.jiff.util.t.Day, Error>(day)
}

/**
 * Parses a possibly abbreviated weekday from the given string.
 */
internal fun parseWeekday(string: String): Result<Weekday, Error> {
    val WEEKDAY_PREFIXES: List<Triple<Weekday, String, String>> = listOf(Triple(Weekday.Monday, "Monday", "M"), Triple(Weekday.Tuesday, "Tuesday", "Tu"), Triple(Weekday.Wednesday, "Wednesday", "W"), Triple(Weekday.Thursday, "Thursday", "Th"), Triple(Weekday.Friday, "Friday", "F"), Triple(Weekday.Saturday, "Saturday", "Sa"), Triple(Weekday.Sunday, "Sunday", "Su"))
    for ((weekday, name, prefix) in WEEKDAY_PREFIXES) {
        if (string.startsWith(prefix) && name.startsWith(string)) {
            return Result.Ok<Weekday, Error>(weekday)
        }
    }
    return err(err("unrecognized day of the week: {string:?}"))
}

/**
 * A parser that emits lines as sequences of fields.
 *
 * It is responsible for managing the state regarding whether to expect a
 * zone continuation line or not. It also knows to skip empty or commented
 * out lines.
 */
public open class FieldParser internal constructor(
    /**
     * The full underlying source data as an iterator of lines.
     */
    public var lines: Lines,
    /**
     * The current line number, starting at 1.
     */
    public var lineNumber: Int,
    fieldsCtorArg: Vec<String, Global>,
    /**
     * Set to the name of the zone when a continuation line for that zone is
     * expected.
     */
    public var continuationZoneFor: RustAllocString?,
) {
    /**
     * The fields from the current line, initially empty.
     */
    public var fields: Vec<String, Global> = fieldsCtorArg
        internal set

    /**
     * Advances the parser's line iterator and splits it into `self.fields`.
     *
     * If there are no more lines, then this returns `Ok(false)`. Otherwise,
     * if the next line exists and was successfully parsed into a sequence of
     * fields, then `Ok(true)` is returned.
     *
     * This guarantees that when `true` is returned, `self.fields` is
     * non-empty.
     */
    public open fun readNextFields(): Result<Boolean, Error> {
        this.fields.clear()
        while (true) {
            val line = this.lines.next() ?: return Result.Ok<Boolean, Error>(false)
            this.lineNumber = when (val tryResult = (this.lineNumber.checkedAdd(1)?.let { Result.Ok<Int, Error>(it) } ?: Result.Err<Int, Error>(err("line count overflowed")))) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Boolean, Error>(tryResult.errValue()) }
            when (val tryResult = parseFields(line, this.fields).withContext({ err("line {}", this.lineNumber) })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<Boolean, Error>(tryResult.errValue()) }
            if (this.fields.isEmpty()) {
                continue
            }
            return Result.Ok<Boolean, Error>(true)
        }
    }

    public companion object {
        public operator fun invoke(
            lines: Lines,
            lineNumber: Int,
            fields: Vec<String, Global>,
            continuationZoneFor: RustAllocString?,
        ): FieldParser = FieldParser(
            lines = lines,
            lineNumber = lineNumber,
            fieldsCtorArg = fields,
            continuationZoneFor = continuationZoneFor,
        )

        /**
         * Create a new parser from a UTF-8 encoded sequence of bytes.
         */
        public fun new(src: String): FieldParser = FieldParser(lines = src.lines(), lineNumber = 0, fields = Vec.new<String>(), continuationZoneFor = null)

        /**
         * Create a new parser from a sequence of bytes.
         *
         * This returns an error if the given bytes are not valid UTF-8.
         */
        public fun fromBytes(src: List<UByte>): Result<FieldParser, Error> {
            val src1 = when (val tryResult = fromUtf8(src).mapErr({ e -> err("invalid UTF-8: {e}") })) { is Result.Ok -> tryResult.okValue(); is Result.Err -> return Result.Err<FieldParser, Error>(tryResult.errValue()) }
            return Result.Ok<FieldParser, Error>(FieldParser.new(src1))
        }
    }
}

/**
 * Splits the line given into fields.
 *
 * This returns an error if there is an unclosed quoted field.
 *
 * It is possible for this to return successfully without having written any
 * fields. Indeed, when an unquoted `#` appears, it and everything after it is
 * ignored.
 *
 * Note that the specification in `man zic` for this is a little ambiguous.
 * For example, it doesn't quite say how data like `foo "bar baz"quux` should
 * be parsed. That is, it doesn't say that quoted fields must begin and end
 * with a quote. This parse will treat such things as two distinct unquoted
 * fields: `foo"bar` and `baz"quux`.
 *
 * This always clears the `fields` given.
 *
 * # Panics
 *
 * This panics if a `\n` is seen while parsing the `line`.
 */
internal fun parseFields(line: String, fields: Vec<String, Global>): Result<Unit, Error> {
    return ParseFieldsScope.run(line, fields)
}

internal fun td(seconds: Long, nanoseconds: Int): SpanFieldwise = Span.new().seconds(seconds).nanoseconds(nanoseconds).rebalance(Unit.Hour).unwrap().fieldwise()

public class ZicTests {
    @kotlin.test.Test
    public fun zoneUntilToDatetime() {
        val until = ZoneUntilP.parse(listOf("2024")).unwrap()
        val wall = until.toDatetime().unwrap()
        check(wall == date(2024, 1, 1).at(0, 0, 0, 0))
        val until1 = ZoneUntilP.parse(listOf("2024", "Mar")).unwrap()
        val wall1 = until1.toDatetime().unwrap()
        check(wall1 == date(2024, 3, 1).at(0, 0, 0, 0))
        val until2 = ZoneUntilP.parse(listOf("2024", "Mar", "Sun>=8")).unwrap()
        val wall2 = until2.toDatetime().unwrap()
        check(wall2 == date(2024, 3, 10).at(0, 0, 0, 0))
        val until3 = ZoneUntilP.parse(listOf("2024", "Mar", "Sun>=8", "2:00")).unwrap()
        val wall3 = until3.toDatetime().unwrap()
        check(wall3 == date(2024, 3, 10).at(2, 0, 0, 0))
        val until4 = ZoneUntilP.parse(listOf("2024", "Mar", "Sun>=10", "2:00")).unwrap()
        val wall4 = until4.toDatetime().unwrap()
        check(wall4 == date(2024, 3, 10).at(2, 0, 0, 0))
        val until5 = ZoneUntilP.parse(listOf("2024", "Mar", "Sun<=10", "2:00")).unwrap()
        val wall5 = until5.toDatetime().unwrap()
        check(wall5 == date(2024, 3, 10).at(2, 0, 0, 0))
        val until6 = ZoneUntilP.parse(listOf("2024", "Mar", "Sun<=10", "2:00u")).unwrap()
        val wall6 = until6.toDatetime().unwrap()
        check(wall6 == date(2024, 3, 10).at(2, 0, 0, 0))
    }

    @kotlin.test.Test
    public fun parseZicMan1() {
        // An example from `man zic`.
        val data = "\n         # Rule  NAME  FROM  TO    -  IN   ON       AT    SAVE  LETTER/S\n         Rule    US    1967  2006  -  Oct  lastSun  2:00  0     S\n         Rule    US    1967  1973  -  Apr  lastSun  2:00  1:00  D\n         # Zone  NAME               STDOFF  RULES  FORMAT  [UNTIL]\n         Zone    America/Menominee  -5:00   -      EST     1973 Apr 29 2:00\n                 -6:00              US      C%sT\n        "
        val zic = ZicP.default()
        zic.parse(data).unwrap()
        assertDebugSnapshot(zic)
    }

    @kotlin.test.Test
    public fun parseZicMan2() {
        // An example from `man zic`.
        val data = "\n         # Rule  NAME  FROM  TO    -  IN   ON       AT    SAVE  LETTER/S\n         Rule    Swiss 1941  1942  -  May  Mon>=1   1:00  1:00  S\n         Rule    Swiss 1941  1942  -  Oct  Mon>=1   2:00  0     -\n         Rule    EU    1977  1980  -  Apr  Sun>=1   1:00u 1:00  S\n         Rule    EU    1977  only  -  Sep  lastSun  1:00u 0     -\n         Rule    EU    1978  only  -  Oct   1       1:00u 0     -\n         Rule    EU    1979  1995  -  Sep  lastSun  1:00u 0     -\n         Rule    EU    1981  max   -  Mar  lastSun  1:00u 1:00  S\n         Rule    EU    1996  max   -  Oct  lastSun  1:00u 0     -\n\n         # Zone  NAME           STDOFF      RULES  FORMAT  [UNTIL]\n         Zone    Europe/Zurich  0:34:08     -      LMT     1853 Jul 16\n                                0:29:45.50  -      BMT     1894 Jun\n                                1:00        Swiss  CE%sT   1981\n                                1:00        EU     CE%sT\n\n         Link    Europe/Zurich  Europe/Vaduz\n        "
        val zic = ZicP.default()
        zic.parse(data).unwrap()
        assertDebugSnapshot(zic)
    }

    @kotlin.test.Test
    public fun parseZicErr() {
        // A continuation zone line where one wasn't expected.
        val data = "\n         Zone    America/Menominee  -5:00   -      EST\n                 -6:00              US      C%sT\n        "
        check(ZicP.default().parse(data).isErr())
        // No continuation line where one was expected but got Link instead.
        val data1 = "\n         Zone    America/Menominee  -5:00   -      EST     1973 Apr 29 2:00\n         Link    America/Menominee  Foo\n        "
        check(ZicP.default().parse(data1).isErr())
        // No continuation line where one was expected but got EOF instead.
        val data2 = "\n         Zone    America/Menominee  -5:00   -      EST     1973 Apr 29 2:00\n        "
        check(ZicP.default().parse(data2).isErr())
        // Link conflicts with zone.
        val data3 = "\n         Zone    America/New_York  -5:00   -      EST     1973 Apr 29 2:00\n         Zone    America/Menominee  -5:00   -      EST     1973 Apr 29 2:00\n         Link    America/New_York America/Menominee\n        "
        check(ZicP.default().parse(data3).isErr())
        // Zone conflicts with link.
        val data4 = "\n         Link    America/New_York America/Menominee\n         Zone    America/New_York  -5:00   -      EST     1973 Apr 29 2:00\n         Zone    America/Menominee  -5:00   -      EST     1973 Apr 29 2:00\n        "
        check(ZicP.default().parse(data4).isErr())
        // Zone conflicts with zone.
        val data5 = "\n         Zone    America/New_York  -5:00   -      EST     1973 Apr 29 2:00\n         Zone    America/New_York  -5:00   -      EST     1973 Apr 29 2:00\n        "
        check(ZicP.default().parse(data5).isErr())
        // Link conflicts with link.
        val data6 = "\n         Zone    America/New_York  -5:00   -      EST     1973 Apr 29 2:00\n         Zone    America/Menominee  -5:00   -      EST     1973 Apr 29 2:00\n         Link    America/New_York  Foo\n         Link    America/Menominee Foo\n        "
        check(ZicP.default().parse(data6).isErr())
    }

    @kotlin.test.Test
    public fun parseRuleOk() {
        val rule: RuleP = RuleP.parse(listOf("US", "1967", "1973", "-", "Apr", "lastSun", "2:00w", "1:00d", "D")).unwrap()
        assertDebugSnapshot(rule, "\n        RuleP {\n            name: RuleNameP {\n                name: \"US\",\n            },\n            from: RuleFromP {\n                year: 1967,\n            },\n            to: Year {\n                year: 1973,\n            },\n            inn: RuleInP {\n                month: 4,\n            },\n            on: Last {\n                weekday: Sunday,\n            },\n            at: RuleAtP {\n                span: SpanFieldwise(\n                    2h,\n                ),\n                suffix: Some(\n                    Wall,\n                ),\n            },\n            save: RuleSaveP {\n                span: SpanFieldwise(\n                    1h,\n                ),\n                suffix: Some(\n                    Dst,\n                ),\n            },\n            letters: RuleLettersP {\n                part: \"D\",\n            },\n        }\n        ")
    }

    @kotlin.test.Test
    public fun parseRuleErr() {
        check(RuleP.parse(listOf("US", "1967", "1973", "-", "Apr", "lastSun", "2:00w", "1:00d", "D", "E")).isErr())
        check(RuleP.parse(listOf("US", "1967", "1973", "-", "Apr", "lastSun", "2:00w", "1:00d")).isErr())
    }

    @kotlin.test.Test
    public fun parseZoneFirstOk() {
        val zone: ZoneFirstP = ZoneFirstP.parse(listOf("America/Menominee", "-5:00", "-", "EST")).unwrap()
        assertDebugSnapshot(zone, "\n        ZoneFirstP {\n            name: ZoneNameP {\n                name: \"America/Menominee\",\n            },\n            stdoff: ZoneStdoffP {\n                span: SpanFieldwise(\n                    5h ago,\n                ),\n            },\n            rules: None,\n            format: Static {\n                format: \"EST\",\n            },\n            until: None,\n        }\n        ")
        val zone1: ZoneFirstP = ZoneFirstP.parse(listOf("America/Menominee", "-5:00", "-", "EST", "1973", "Apr", "29", "2:00")).unwrap()
        assertDebugSnapshot(zone1, "\n        ZoneFirstP {\n            name: ZoneNameP {\n                name: \"America/Menominee\",\n            },\n            stdoff: ZoneStdoffP {\n                span: SpanFieldwise(\n                    5h ago,\n                ),\n            },\n            rules: None,\n            format: Static {\n                format: \"EST\",\n            },\n            until: Some(\n                YearMonthDayTime {\n                    year: 1973,\n                    month: RuleInP {\n                        month: 4,\n                    },\n                    day: Day {\n                        day: 29,\n                    },\n                    duration: RuleAtP {\n                        span: SpanFieldwise(\n                            2h,\n                        ),\n                        suffix: None,\n                    },\n                },\n            ),\n        }\n        ")
    }

    @kotlin.test.Test
    public fun parseZoneFirstErr() {
        check(ZoneFirstP.parse(listOf()).isErr())
        check(ZoneFirstP.parse(listOf("foo")).isErr())
        check(ZoneFirstP.parse(listOf("foo", "-5")).isErr())
        check(ZoneFirstP.parse(listOf("foo", "-5", "-")).isErr())
        check(ZoneFirstP.parse(listOf("foo", "-5", "-", "EST", "1973", "Apr", "29", "2:00", "w")).isErr())
    }

    @kotlin.test.Test
    public fun parseZoneContinuationOk() {
        val zone: ZoneContinuationP = ZoneContinuationP.parse(listOf("-5:00", "-", "EST")).unwrap()
        assertDebugSnapshot(zone, "\n        ZoneContinuationP {\n            stdoff: ZoneStdoffP {\n                span: SpanFieldwise(\n                    5h ago,\n                ),\n            },\n            rules: None,\n            format: Static {\n                format: \"EST\",\n            },\n            until: None,\n        }\n        ")
        val zone1: ZoneContinuationP = ZoneContinuationP.parse(listOf("-5:00", "-", "EST", "1973", "Apr", "29", "2:00")).unwrap()
        assertDebugSnapshot(zone1, "\n        ZoneContinuationP {\n            stdoff: ZoneStdoffP {\n                span: SpanFieldwise(\n                    5h ago,\n                ),\n            },\n            rules: None,\n            format: Static {\n                format: \"EST\",\n            },\n            until: Some(\n                YearMonthDayTime {\n                    year: 1973,\n                    month: RuleInP {\n                        month: 4,\n                    },\n                    day: Day {\n                        day: 29,\n                    },\n                    duration: RuleAtP {\n                        span: SpanFieldwise(\n                            2h,\n                        ),\n                        suffix: None,\n                    },\n                },\n            ),\n        }\n        ")
    }

    @kotlin.test.Test
    public fun parseZoneContinuationErr() {
        check(ZoneContinuationP.parse(listOf()).isErr())
        check(ZoneContinuationP.parse(listOf("-5")).isErr())
        check(ZoneContinuationP.parse(listOf("-5", "-")).isErr())
        check(ZoneContinuationP.parse(listOf("-5", "-", "EST", "1973", "Apr", "29", "2:00", "w")).isErr())
    }

    @kotlin.test.Test
    public fun parseLinkOk() {
        val link: LinkP = LinkP.parse(listOf("Greenwich", "G_M_T")).unwrap()
        check(link == LinkP(target = ZoneNameP(name = RustAllocString.from("Greenwich")), name = ZoneNameP(name = RustAllocString.from("G_M_T"))))
    }

    @kotlin.test.Test
    public fun parseLinkErr() {
        check(LinkP.parse(listOf("Greenwich")).isErr())
        check(LinkP.parse(listOf("Greenwich", "G_M_T", "foo")).isErr())
        check(LinkP.parse(listOf("", "G_M_T")).isErr())
        check(LinkP.parse(listOf("Greenwich", "")).isErr())
    }

    @kotlin.test.Test
    public fun parseRuleNameOk() {
        val name: RuleNameP = "US".parse().unwrap()
        check(name == RuleNameP(name = RustAllocString.from("US")))
        val name1: RuleNameP = "U571".parse().unwrap()
        check(name1 == RuleNameP(name = RustAllocString.from("U571")))
        val name2: RuleNameP = "U+-1".parse().unwrap()
        check(name2 == RuleNameP(name = RustAllocString.from("U+-1")))
        // We allow this because it's a little tricky to forbid them in
        // unquoted name fields only, and because it doesn't seem too
        // horrible to do so. Although if these characters are given special
        // significance in the future, we could wind up misinterpreting them.
        val name3: RuleNameP = "U!\$%&'()*,/:;<=>?@[\\]^`{|}~S".parse().unwrap()
        check(name3 == RuleNameP(name = RustAllocString.from("U!\$%&'()*,/:;<=>?@[\\]^`{|}~S")))
    }

    @kotlin.test.Test
    public fun parseRuleNameErr() {
        check("".parse<RuleNameP>().isErr())
        check("+U".parse<RuleNameP>().isErr())
        check("-U".parse<RuleNameP>().isErr())
        check("0U".parse<RuleNameP>().isErr())
        check("9U".parse<RuleNameP>().isErr())
    }

    @kotlin.test.Test
    public fun parseRuleFromOk() {
        val to: RuleFromP = "2025".parse().unwrap()
        check(to == RuleFromP(year = io.github.kotlinmania.jiff.util.t.Year.new(2025)!!))
        val to1: RuleFromP = "9999".parse().unwrap()
        check(to1 == RuleFromP(year = io.github.kotlinmania.jiff.util.t.Year.new(9999)!!))
        val to2: RuleFromP = "-9999".parse().unwrap()
        check(to2 == RuleFromP(year = io.github.kotlinmania.jiff.util.t.Year.new(-9999)!!))
    }

    @kotlin.test.Test
    public fun parseRuleFromErr() {
        check("10000".parse<RuleFromP>().isErr())
        check("-10000".parse<RuleFromP>().isErr())
    }

    @kotlin.test.Test
    public fun parseRuleToOk() {
        val to: RuleToP = "2025".parse().unwrap()
        check(to == RuleToP.Year(year = io.github.kotlinmania.jiff.util.t.Year.new(2025)!!))
        val to1: RuleToP = "9999".parse().unwrap()
        check(to1 == RuleToP.Year(year = io.github.kotlinmania.jiff.util.t.Year.new(9999)!!))
        val to2: RuleToP = "-9999".parse().unwrap()
        check(to2 == RuleToP.Year(year = io.github.kotlinmania.jiff.util.t.Year.new(-9999)!!))
        val to3: RuleToP = "o".parse().unwrap()
        check(to3 == RuleToP.Only)
        val to4: RuleToP = "only".parse().unwrap()
        check(to4 == RuleToP.Only)
        val to5: RuleToP = "m".parse().unwrap()
        check(to5 == RuleToP.Max)
        val to6: RuleToP = "max".parse().unwrap()
        check(to6 == RuleToP.Max)
        val to7: RuleToP = "maximum".parse().unwrap()
        check(to7 == RuleToP.Max)
    }

    @kotlin.test.Test
    public fun parseRuleToErr() {
        check("10000".parse<RuleToP>().isErr())
        check("-10000".parse<RuleToP>().isErr())
        check("oonly".parse<RuleToP>().isErr())
        check("ononly".parse<RuleToP>().isErr())
        check("onlyy".parse<RuleToP>().isErr())
        check("only ".parse<RuleToP>().isErr())
        check("mmaximum".parse<RuleToP>().isErr())
        check("mamaximum".parse<RuleToP>().isErr())
        check("maxmaximum".parse<RuleToP>().isErr())
        check("maximumm".parse<RuleToP>().isErr())
        check("maximum ".parse<RuleToP>().isErr())
    }

    @kotlin.test.Test
    public fun parseRuleInOk() {
        val inn: RuleInP = "Ja".parse().unwrap()
        check(inn.month == 1)
        val inn1: RuleInP = "January".parse().unwrap()
        check(inn1.month == 1)
        val inn2: RuleInP = "F".parse().unwrap()
        check(inn2.month == 2)
        val inn3: RuleInP = "February".parse().unwrap()
        check(inn3.month == 2)
        val inn4: RuleInP = "Mar".parse().unwrap()
        check(inn4.month == 3)
        val inn5: RuleInP = "March".parse().unwrap()
        check(inn5.month == 3)
        val inn6: RuleInP = "Ap".parse().unwrap()
        check(inn6.month == 4)
        val inn7: RuleInP = "April".parse().unwrap()
        check(inn7.month == 4)
        val inn8: RuleInP = "May".parse().unwrap()
        check(inn8.month == 5)
        val inn9: RuleInP = "Jun".parse().unwrap()
        check(inn9.month == 6)
        val inn10: RuleInP = "June".parse().unwrap()
        check(inn10.month == 6)
        val inn11: RuleInP = "Jul".parse().unwrap()
        check(inn11.month == 7)
        val inn12: RuleInP = "July".parse().unwrap()
        check(inn12.month == 7)
        val inn13: RuleInP = "Au".parse().unwrap()
        check(inn13.month == 8)
        val inn14: RuleInP = "August".parse().unwrap()
        check(inn14.month == 8)
        val inn15: RuleInP = "S".parse().unwrap()
        check(inn15.month == 9)
        val inn16: RuleInP = "September".parse().unwrap()
        check(inn16.month == 9)
        val inn17: RuleInP = "O".parse().unwrap()
        check(inn17.month == 10)
        val inn18: RuleInP = "October".parse().unwrap()
        check(inn18.month == 10)
        val inn19: RuleInP = "N".parse().unwrap()
        check(inn19.month == 11)
        val inn20: RuleInP = "November".parse().unwrap()
        check(inn20.month == 11)
        val inn21: RuleInP = "D".parse().unwrap()
        check(inn21.month == 12)
        val inn22: RuleInP = "December".parse().unwrap()
        check(inn22.month == 12)
    }

    @kotlin.test.Test
    public fun parseRuleInErr() {
        check("J".parse<RuleInP>().isErr())
        check("Januaryy".parse<RuleInP>().isErr())
        check("JJanuary".parse<RuleInP>().isErr())
        check("JaJanuary".parse<RuleInP>().isErr())
    }

    @kotlin.test.Test
    public fun parseRuleOnOk() {
        // Specific day.
        val on: RuleOnP = "5".parse().unwrap()
        check(on == RuleOnP.Day(day = io.github.kotlinmania.jiff.util.t.Day.new(5)!!))
        val on1: RuleOnP = "05".parse().unwrap()
        check(on1 == RuleOnP.Day(day = io.github.kotlinmania.jiff.util.t.Day.new(5)!!))
        val on2: RuleOnP = "31".parse().unwrap()
        check(on2 == RuleOnP.Day(day = io.github.kotlinmania.jiff.util.t.Day.new(31)!!))
        // Last weekday of month.
        val on3: RuleOnP = "lastSu".parse().unwrap()
        check(on3 == RuleOnP.Last(weekday = Weekday.Sunday))
        val on4: RuleOnP = "lastSun".parse().unwrap()
        check(on4 == RuleOnP.Last(weekday = Weekday.Sunday))
        val on5: RuleOnP = "lastSund".parse().unwrap()
        check(on5 == RuleOnP.Last(weekday = Weekday.Sunday))
        val on6: RuleOnP = "lastSunda".parse().unwrap()
        check(on6 == RuleOnP.Last(weekday = Weekday.Sunday))
        val on7: RuleOnP = "lastSunday".parse().unwrap()
        check(on7 == RuleOnP.Last(weekday = Weekday.Sunday))
        // Weekday on or before a day of the month.
        val on8: RuleOnP = "Sun<=25".parse().unwrap()
        check(on8 == RuleOnP.OnOrBefore(weekday = Weekday.Sunday, day = io.github.kotlinmania.jiff.util.t.Day.new(25)!!))
        val on9: RuleOnP = "Sunday<=25".parse().unwrap()
        check(on9 == RuleOnP.OnOrBefore(weekday = Weekday.Sunday, day = io.github.kotlinmania.jiff.util.t.Day.new(25)!!))
        // Weekday on or after a day of the month.
        val on10: RuleOnP = "Sun>=8".parse().unwrap()
        check(on10 == RuleOnP.OnOrAfter(weekday = Weekday.Sunday, day = io.github.kotlinmania.jiff.util.t.Day.new(8)!!))
        val on11: RuleOnP = "Sunday>=8".parse().unwrap()
        check(on11 == RuleOnP.OnOrAfter(weekday = Weekday.Sunday, day = io.github.kotlinmania.jiff.util.t.Day.new(8)!!))
    }

    @kotlin.test.Test
    public fun parseRuleOnErr() {
        // Invalid specific day.
        check("0".parse<RuleOnP>().isErr())
        check("00000".parse<RuleOnP>().isErr())
        check("00000000000000000000000000".parse<RuleOnP>().isErr())
        check("32".parse<RuleOnP>().isErr())
        // Invalid last weekday of month.
        check("lastS".parse<RuleOnP>().isErr())
        check("lastSSunday".parse<RuleOnP>().isErr())
        check("lastSuSunday".parse<RuleOnP>().isErr())
        check("lastSundayy".parse<RuleOnP>().isErr())
        check("lastZ".parse<RuleOnP>().isErr())
        check("last".parse<RuleOnP>().isErr())
        // Invalid weekday on or before a day of the month.
        check("S<=25".parse<RuleOnP>().isErr())
        check("Sun<=0".parse<RuleOnP>().isErr())
        check("Sun<=32".parse<RuleOnP>().isErr())
        // Invalid weekday on or after a day of the month.
        check("S>=25".parse<RuleOnP>().isErr())
        check("Sun>=0".parse<RuleOnP>().isErr())
        check("Sun>=32".parse<RuleOnP>().isErr())
        // Unrecognized format.
        check("abc".parse<RuleOnP>().isErr())
        check("Sun<25".parse<RuleOnP>().isErr())
        check("Sun>25".parse<RuleOnP>().isErr())
        check("Sun < 25".parse<RuleOnP>().isErr())
        check("Sun > 25".parse<RuleOnP>().isErr())
        check("Sun <= 25".parse<RuleOnP>().isErr())
        check("Sun >= 25".parse<RuleOnP>().isErr())
    }

    @kotlin.test.Test
    public fun parseRuleAtOk() {
        val at: RuleAtP = "5".parse().unwrap()
        check(at == RuleAtP(span = td(5 * 60 * 60, 0), suffix = null))
        val at1: RuleAtP = "5w".parse().unwrap()
        check(at1 == RuleAtP(span = td(5 * 60 * 60, 0), suffix = RuleAtSuffixP.Wall))
        val at2: RuleAtP = "-5w".parse().unwrap()
        check(at2 == RuleAtP(span = td(-5 * 60 * 60, 0), suffix = RuleAtSuffixP.Wall))
        val at3: RuleAtP = "-".parse().unwrap()
        check(at3 == RuleAtP(span = td(0, 0), suffix = null))
        val at4: RuleAtP = "-s".parse().unwrap()
        check(at4 == RuleAtP(span = td(0, 0), suffix = RuleAtSuffixP.Standard))
    }

    @kotlin.test.Test
    public fun parseRuleAtErr() {
        check("".parse<RuleAtP>().isErr())
        check("w".parse<RuleAtP>().isErr())
    }

    @kotlin.test.Test
    public fun parseRuleAtSuffixOk() {
        val suffix: RuleAtSuffixP = "w".parse().unwrap()
        check(suffix == RuleAtSuffixP.Wall)
        val suffix1: RuleAtSuffixP = "s".parse().unwrap()
        check(suffix1 == RuleAtSuffixP.Standard)
        val suffix2: RuleAtSuffixP = "u".parse().unwrap()
        check(suffix2 == RuleAtSuffixP.Universal)
        val suffix3: RuleAtSuffixP = "g".parse().unwrap()
        check(suffix3 == RuleAtSuffixP.Universal)
        val suffix4: RuleAtSuffixP = "z".parse().unwrap()
        check(suffix4 == RuleAtSuffixP.Universal)
    }

    @kotlin.test.Test
    public fun parseRuleAtSuffixErr() {
        check("W".parse<RuleAtSuffixP>().isErr())
        check("w ".parse<RuleAtSuffixP>().isErr())
        check(" w".parse<RuleAtSuffixP>().isErr())
        check("ww".parse<RuleAtSuffixP>().isErr())
        check("".parse<RuleAtSuffixP>().isErr())
    }

    @kotlin.test.Test
    public fun parseRuleSaveOk() {
        val at: RuleSaveP = "5".parse().unwrap()
        check(at == RuleSaveP(span = td(5 * 60 * 60, 0), suffix = null))
        val at1: RuleSaveP = "5s".parse().unwrap()
        check(at1 == RuleSaveP(span = td(5 * 60 * 60, 0), suffix = RuleSaveSuffixP.Standard))
        val at2: RuleSaveP = "-5s".parse().unwrap()
        check(at2 == RuleSaveP(span = td(-5 * 60 * 60, 0), suffix = RuleSaveSuffixP.Standard))
        val at3: RuleSaveP = "-".parse().unwrap()
        check(at3 == RuleSaveP(span = td(0, 0), suffix = null))
        val at4: RuleSaveP = "-s".parse().unwrap()
        check(at4 == RuleSaveP(span = td(0, 0), suffix = RuleSaveSuffixP.Standard))
    }

    @kotlin.test.Test
    public fun parseRuleSaveErr() {
        check("".parse<RuleSaveP>().isErr())
        check("s".parse<RuleSaveP>().isErr())
    }

    @kotlin.test.Test
    public fun parseRuleSaveSuffixOk() {
        val suffix: RuleSaveSuffixP = "s".parse().unwrap()
        check(suffix == RuleSaveSuffixP.Standard)
        val suffix1: RuleSaveSuffixP = "d".parse().unwrap()
        check(suffix1 == RuleSaveSuffixP.Dst)
    }

    @kotlin.test.Test
    public fun parseRuleSaveSuffixErr() {
        check("S".parse<RuleSaveSuffixP>().isErr())
        check("s ".parse<RuleSaveSuffixP>().isErr())
        check(" s".parse<RuleSaveSuffixP>().isErr())
        check("ss".parse<RuleSaveSuffixP>().isErr())
        check("".parse<RuleSaveSuffixP>().isErr())
    }

    @kotlin.test.Test
    public fun parseRuleLettersOk() {
        val letters: RuleLettersP = "-".parse().unwrap()
        check(letters == RuleLettersP(part = RustAllocString.from("")))
        val letters1: RuleLettersP = "S".parse().unwrap()
        check(letters1 == RuleLettersP(part = RustAllocString.from("S")))
        val letters2: RuleLettersP = "D".parse().unwrap()
        check(letters2 == RuleLettersP(part = RustAllocString.from("D")))
    }

    @kotlin.test.Test
    public fun parseZoneNameOk() {
        val name: ZoneNameP = "foo".parse().unwrap()
        check(name == ZoneNameP(name = RustAllocString.from("foo")))
        val name1: ZoneNameP = "foo/.../bar".parse().unwrap()
        check(name1 == ZoneNameP(name = RustAllocString.from("foo/.../bar")))
        val name2: ZoneNameP = "foo bar".parse().unwrap()
        check(name2 == ZoneNameP(name = RustAllocString.from("foo bar")))
    }

    @kotlin.test.Test
    public fun parseZoneNameErr() {
        check("".parse<ZoneNameP>().isErr())
        check("foo/./bar".parse<ZoneNameP>().isErr())
        check("foo/../bar".parse<ZoneNameP>().isErr())
    }

    @kotlin.test.Test
    public fun parseZoneStdoffOk() {
        val stdoff: ZoneStdoffP = "5".parse().unwrap()
        check(stdoff == ZoneStdoffP(span = td(5 * 60 * 60, 0)))
        val stdoff1: ZoneStdoffP = "-5".parse().unwrap()
        check(stdoff1 == ZoneStdoffP(span = td(-5 * 60 * 60, 0)))
    }

    @kotlin.test.Test
    public fun parseZoneStdoffErr() {
        check("".parse<ZoneStdoffP>().isErr())
        check("a".parse<ZoneStdoffP>().isErr())
        check("999999999999999999".parse<ZoneStdoffP>().isErr())
    }

    @kotlin.test.Test
    public fun parseZoneRulesOk() {
        val rules: ZoneRulesP = "-".parse().unwrap()
        check(rules == ZoneRulesP.None)
        val rules1: ZoneRulesP = "foo".parse().unwrap()
        check(rules1 == ZoneRulesP.Named(RuleNameP(name = RustAllocString.from("foo"))))
        val rules2: ZoneRulesP = "5".parse().unwrap()
        check(rules2 == ZoneRulesP.Save(RuleSaveP(span = td(5 * 60 * 60, 0), suffix = null)))
        val rules3: ZoneRulesP = "-5".parse().unwrap()
        check(rules3 == ZoneRulesP.Save(RuleSaveP(span = td(-5 * 60 * 60, 0), suffix = null)))
        val rules4: ZoneRulesP = "-1d".parse().unwrap()
        check(rules4 == ZoneRulesP.Save(RuleSaveP(span = td(-1 * 60 * 60, 0), suffix = RuleSaveSuffixP.Dst)))
    }

    @kotlin.test.Test
    public fun parseZoneRulesErr() {
        check("".parse<ZoneRulesP>().isErr())
        check("-foo".parse<ZoneRulesP>().isErr())
        check("+foo".parse<ZoneRulesP>().isErr())
        check("+5".parse<ZoneRulesP>().isErr())
    }

    @kotlin.test.Test
    public fun parseZoneFormatOk() {
        val format: ZoneFormatP = "E%sT".parse().unwrap()
        check(format == ZoneFormatP.Variable(before = RustAllocString.from("E"), after = RustAllocString.from("T")))
        val format1: ZoneFormatP = "AB%sXYZ".parse().unwrap()
        check(format1 == ZoneFormatP.Variable(before = RustAllocString.from("AB"), after = RustAllocString.from("XYZ")))
        val format2: ZoneFormatP = "%z".parse().unwrap()
        check(format2 == ZoneFormatP.Offset)
        val format3: ZoneFormatP = "EST/EDT".parse().unwrap()
        check(format3 == ZoneFormatP.Pair(std = RustAllocString.from("EST"), dst = RustAllocString.from("EDT")))
        val format4: ZoneFormatP = "+EST/-EDT".parse().unwrap()
        check(format4 == ZoneFormatP.Pair(std = RustAllocString.from("+EST"), dst = RustAllocString.from("-EDT")))
        val format5: ZoneFormatP = "GMT".parse().unwrap()
        check(format5 == ZoneFormatP.Static(format = RustAllocString.from("GMT")))
    }

    @kotlin.test.Test
    public fun parseZoneFormatErr() {
        check("".parse<ZoneFormatP>().isErr())
        check("%s".parse<ZoneFormatP>().isErr())
        check("A%s".parse<ZoneFormatP>().isErr())
        check("%sZ".parse<ZoneFormatP>().isErr())
        check("A/B/C".parse<ZoneFormatP>().isErr())
        check("A&Z".parse<ZoneFormatP>().isErr())
        check("A&B/YZ".parse<ZoneFormatP>().isErr())
        check("AB/Y&Z".parse<ZoneFormatP>().isErr())
        check("A&%sZ".parse<ZoneFormatP>().isErr())
        check("A%s&Z".parse<ZoneFormatP>().isErr())
        check("AB%zYZ".parse<ZoneFormatP>().isErr())
    }

    @kotlin.test.Test
    public fun parseZoneUntilOk() {
        val until = ZoneUntilP.parse(listOf("2025")).unwrap()
        check(until == ZoneUntilP.Year(year = io.github.kotlinmania.jiff.util.t.Year.new(2025)!!))
        val until1 = ZoneUntilP.parse(listOf("9999")).unwrap()
        check(until1 == ZoneUntilP.Year(year = io.github.kotlinmania.jiff.util.t.Year.new(9999)!!))
        val until2 = ZoneUntilP.parse(listOf("-9999")).unwrap()
        check(until2 == ZoneUntilP.Year(year = io.github.kotlinmania.jiff.util.t.Year.new(-9999)!!))
        val until3 = ZoneUntilP.parse(listOf("2025", "Jan")).unwrap()
        check(until3 == ZoneUntilP.YearMonth(year = io.github.kotlinmania.jiff.util.t.Year.new(2025)!!, month = RuleInP(month = io.github.kotlinmania.jiff.util.t.Month.new(1)!!)))
        val until4 = ZoneUntilP.parse(listOf("2025", "Jan", "5")).unwrap()
        check(until4 == ZoneUntilP.YearMonthDay(year = io.github.kotlinmania.jiff.util.t.Year.new(2025)!!, month = RuleInP(month = io.github.kotlinmania.jiff.util.t.Month.new(1)!!), day = RuleOnP.Day(day = io.github.kotlinmania.jiff.util.t.Day.new(5)!!)))
        val until5 = ZoneUntilP.parse(listOf("2025", "Jan", "lastSun")).unwrap()
        check(until5 == ZoneUntilP.YearMonthDay(year = io.github.kotlinmania.jiff.util.t.Year.new(2025)!!, month = RuleInP(month = io.github.kotlinmania.jiff.util.t.Month.new(1)!!), day = RuleOnP.Last(weekday = Weekday.Sunday)))
        val until6 = ZoneUntilP.parse(listOf("2025", "Jan", "lastSun", "-")).unwrap()
        check(until6 == ZoneUntilP.YearMonthDayTime(year = io.github.kotlinmania.jiff.util.t.Year.new(2025)!!, month = RuleInP(month = io.github.kotlinmania.jiff.util.t.Month.new(1)!!), day = RuleOnP.Last(weekday = Weekday.Sunday), duration = RuleAtP(span = td(0, 0), suffix = null)))
        val until7 = ZoneUntilP.parse(listOf("2025", "Jan", "lastSun", "5")).unwrap()
        check(until7 == ZoneUntilP.YearMonthDayTime(year = io.github.kotlinmania.jiff.util.t.Year.new(2025)!!, month = RuleInP(month = io.github.kotlinmania.jiff.util.t.Month.new(1)!!), day = RuleOnP.Last(weekday = Weekday.Sunday), duration = RuleAtP(span = td(5 * 60 * 60, 0), suffix = null)))
        val until8 = ZoneUntilP.parse(listOf("2025", "Jan", "lastSun", "-5")).unwrap()
        check(until8 == ZoneUntilP.YearMonthDayTime(year = io.github.kotlinmania.jiff.util.t.Year.new(2025)!!, month = RuleInP(month = io.github.kotlinmania.jiff.util.t.Month.new(1)!!), day = RuleOnP.Last(weekday = Weekday.Sunday), duration = RuleAtP(span = td(-5 * 60 * 60, 0), suffix = null)))
        val until9 = ZoneUntilP.parse(listOf("2025", "Jan", "lastSun", "1:1:1.000000001")).unwrap()
        check(until9 == ZoneUntilP.YearMonthDayTime(year = io.github.kotlinmania.jiff.util.t.Year.new(2025)!!, month = RuleInP(month = io.github.kotlinmania.jiff.util.t.Month.new(1)!!), day = RuleOnP.Last(weekday = Weekday.Sunday), duration = RuleAtP(span = td(3661, 1), suffix = null)))
        val until10 = ZoneUntilP.parse(listOf("2025", "Jan", "lastSun", "5u")).unwrap()
        check(until10 == ZoneUntilP.YearMonthDayTime(year = io.github.kotlinmania.jiff.util.t.Year.new(2025)!!, month = RuleInP(month = io.github.kotlinmania.jiff.util.t.Month.new(1)!!), day = RuleOnP.Last(weekday = Weekday.Sunday), duration = RuleAtP(span = td(5 * 60 * 60, 0), suffix = RuleAtSuffixP.Universal)))
    }

    @kotlin.test.Test
    public fun parseZoneUntilErr() {
        check(ZoneUntilP.parse(listOf()).isErr())
        check(ZoneUntilP.parse(listOf("10000")).isErr())
        check(ZoneUntilP.parse(listOf("-10000")).isErr())
        check(ZoneUntilP.parse(listOf("2025", "J")).isErr())
        check(ZoneUntilP.parse(listOf("2025", "Z")).isErr())
        check(ZoneUntilP.parse(listOf("2025", "Jan", "lastS")).isErr())
        check(ZoneUntilP.parse(listOf("2025", "Jan", "0")).isErr())
        check(ZoneUntilP.parse(listOf("2025", "Jan", "32")).isErr())
        check(ZoneUntilP.parse(listOf("2025", "Jan", "lastSun", "w")).isErr())
        check(ZoneUntilP.parse(listOf("2025", "Jan", "lastSun", "1:1:1.0000000001")).isErr())
    }

    @kotlin.test.Test
    public fun parseYearOk() {
        check(parseYear("0").unwrap() == 0)
        check(parseYear("1").unwrap() == 1)
        check(parseYear("-1").unwrap() == -1)
        check(parseYear("2025").unwrap() == 2025)
        check(parseYear("9999").unwrap() == 9999)
        check(parseYear("-9999").unwrap() == -9999)
    }

    @kotlin.test.Test
    public fun parseYearErr() {
        check(parseYear("-10000").isErr())
        check(parseYear("10000").isErr())
        check(parseYear("+2025").isErr())
        check(parseYear(" 2025").isErr())
        check(parseYear("2025 ").isErr())
        check(parseYear("9999999999999999999999999999").isErr())
    }

    @kotlin.test.Test
    public fun parseDurationOk() {
        check(parseSpan("-").unwrap() == td(0, 0))
        check(parseSpan("0").unwrap() == td(0, 0))
        check(parseSpan("-0").unwrap() == td(0, 0))
        check(parseSpan("1").unwrap() == td(3600, 0))
        check(parseSpan("1:1").unwrap() == td(3660, 0))
        check(parseSpan("1:1:1").unwrap() == td(3661, 0))
        check(parseSpan("1:1:1.1").unwrap() == td(3661, 100000000))
        check(parseSpan("1:1:1.123456789").unwrap() == td(3661, 123456789))
        check(parseSpan("0:1:0").unwrap() == td(60, 0))
        check(parseSpan("0:0:1").unwrap() == td(1, 0))
        check(parseSpan("0:0:0.000000001").unwrap() == td(0, 1))
        check(parseSpan("0:0:0.000000000").unwrap() == td(0, 0))
        check(parseSpan("-1").unwrap() == td(-3600, 0))
        check(parseSpan("-1:1").unwrap() == td(-3660, 0))
        check(parseSpan("-1:1:1").unwrap() == td(-3661, 0))
        check(parseSpan("-1:1:1.1").unwrap() == td(-3661, -100000000))
        check(parseSpan("-1:1:1.123456789").unwrap() == td(-3661, -123456789))
        check(parseSpan("-0:1:0").unwrap() == td(-60, 0))
        check(parseSpan("-0:0:1").unwrap() == td(-1, 0))
        check(parseSpan("-0:0:0.000000001").unwrap() == td(0, -1))
    }

    @kotlin.test.Test
    public fun parseDurationErr() {
        check(parseSpan("").isErr())
        check(parseSpan(" ").isErr())
        check(parseSpan("a").isErr())
        check(parseSpan("999999999999999").isErr())
        check(parseSpan("1:").isErr())
        check(parseSpan("1:a").isErr())
        check(parseSpan("1:60").isErr())
        check(parseSpan("1:01:").isErr())
        check(parseSpan("1:01:60").isErr())
        check(parseSpan("1:01:59.").isErr())
        check(parseSpan("1:01:59.0000000001").isErr())
        check(parseSpan("1:01:59.0000000000").isErr())
        check(parseSpan("1:01:59.000000001a").isErr())
        check(parseSpan("1:01:59.000000001 ").isErr())
        check(parseSpan("1::59").isErr())
        check(parseSpan("1::.1").isErr())
        check(parseSpan("::").isErr())
        // Maybe we should support this?
        check(parseSpan("+1").isErr())
        // Tricky cases where the number of hours is at the limit, but there
        // are other units present.
        check(parseSpan("175307616").isOk())
        check(parseSpan("175307617").isErr())
        check(parseSpan("175307616:01").isOk())
        check(parseSpan("175307616:00:01").isOk())
        check(parseSpan("175307616:00:00.999999999").isOk())
        // Same as above, but for negative hours.
        check(parseSpan("-175307616").isOk())
        check(parseSpan("-175307617").isErr())
        check(parseSpan("-175307616:01").isOk())
        check(parseSpan("-175307616:00:01").isOk())
        check(parseSpan("-175307616:00:00.999999999").isOk())
    }

    @kotlin.test.Test
    public fun parseDayOk() {
        check(parseDay("1").unwrap() == 1)
        check(parseDay("2").unwrap() == 2)
        check(parseDay("20").unwrap() == 20)
        check(parseDay("30").unwrap() == 30)
        check(parseDay("31").unwrap() == 31)
        check(parseDay("01").unwrap() == 1)
        check(parseDay("00000001").unwrap() == 1)
        check(parseDay("0000000000000000000001").unwrap() == 1)
    }

    @kotlin.test.Test
    public fun parseDayErr() {
        check(parseDay("").isErr())
        check(parseDay("0").isErr())
        check(parseDay("00").isErr())
        check(parseDay("32").isErr())
        check(parseDay("032").isErr())
    }

    @kotlin.test.Test
    public fun parseWeekdayOk() {
        check(parseWeekday("M").unwrap() == Weekday.Monday)
        check(parseWeekday("Monday").unwrap() == Weekday.Monday)
        check(parseWeekday("Tu").unwrap() == Weekday.Tuesday)
        check(parseWeekday("Tuesday").unwrap() == Weekday.Tuesday)
        check(parseWeekday("W").unwrap() == Weekday.Wednesday)
        check(parseWeekday("Wednesday").unwrap() == Weekday.Wednesday)
        check(parseWeekday("Th").unwrap() == Weekday.Thursday)
        check(parseWeekday("Thursday").unwrap() == Weekday.Thursday)
        check(parseWeekday("F").unwrap() == Weekday.Friday)
        check(parseWeekday("Friday").unwrap() == Weekday.Friday)
        check(parseWeekday("Sa").unwrap() == Weekday.Saturday)
        check(parseWeekday("Saturday").unwrap() == Weekday.Saturday)
        check(parseWeekday("Su").unwrap() == Weekday.Sunday)
        check(parseWeekday("Sunday").unwrap() == Weekday.Sunday)
    }

    @kotlin.test.Test
    public fun parseWeekdayErr() {
        check(parseWeekday("S").isErr())
        check(parseWeekday("Sundayy").isErr())
        check(parseWeekday("SSunday").isErr())
        check(parseWeekday("SuSunday").isErr())
    }

    @kotlin.test.Test
    public fun parseFieldsOk() {
        val fields: Vec<String, Global> = Vec.new<String>()
        parseFields("", fields).unwrap()
        check(fields == Vec.new())
        parseFields("# foo bar baz", fields).unwrap()
        check(fields == Vec.new())
        parseFields("a", fields).unwrap()
        check(fields == Vec.from(listOf("a")))
        parseFields("foo", fields).unwrap()
        check(fields == Vec.from(listOf("foo")))
        parseFields("foo#foo", fields).unwrap()
        check(fields == Vec.from(listOf("foo")))
        parseFields("\"foo\"", fields).unwrap()
        check(fields == Vec.from(listOf("foo")))
        parseFields("fo\"o", fields).unwrap()
        check(fields == Vec.from(listOf("fo\"o")))
        parseFields("foo bar", fields).unwrap()
        check(fields == Vec.from(listOf("foo", "bar")))
        parseFields(" \u000c\t\u000b     foo  \t   bar   ", fields).unwrap()
        check(fields == Vec.from(listOf("foo", "bar")))
        parseFields("foo \"bar\" baz", fields).unwrap()
        check(fields == Vec.from(listOf("foo", "bar", "baz")))
        parseFields("foo\"bar baz\"quux", fields).unwrap()
        check(fields == Vec.from(listOf("foo\"bar", "baz\"quux")))
        // I believe this is the only way to encode an empty field. It's
        // unclear whether this is allowed or not, but it seems fine to allow
        // it.
        parseFields("\"\"", fields).unwrap()
        check(fields == Vec.from(listOf("")))
    }

    @kotlin.test.Test
    public fun parseFieldsErr() {
        val fields: Vec<String, Global> = Vec.new<String>()
        check(parseFields("\"foo\"bar", fields).isErr())
        check(parseFields("\"foo", fields).isErr())
        check(parseFields("foo\u0000", fields).isErr())
        // Test the line length check.
        val fits = "a".repeat(2047)
        check(parseFields(fits, fields).isOk())
        val toobig = "a".repeat(2048)
        check(parseFields(toobig, fields).isErr())
    }
}

private object ParseFieldsScope {
    /**
     * Returns true if the given character corresponds to whitespace as
     * defined in `man zic`.
     */
    internal fun isSpace(ch: Char): Boolean =
        when (ch) {
            ' ', '\u000c', '\n', '\r', '\t', '\u000b' -> true
            else -> false
        }

    // `man zic` says that the max line length including the line
    // terminator is 2048. The `core.String.Lines` iterator doesn't include
    // the terminator, so we subtract 1 to account for that. Note that this
    // could potentially allow one extra byte in the case of a \r\n line
    // terminator, but this seems fine.
    public val MAX_LINE_LEN: Int = 2047

    // The different possible states of the field parser below.
    public sealed class State {
        public data object Whitespace : State()
        public data object InUnquote : State()
        public data object InQuote : State()
        public data object AfterQuote : State()

        private fun kmDiscriminant(): Int =
            when (this) {
            Whitespace -> 0
            InUnquote -> 1
            InQuote -> 2
            AfterQuote -> 3
            }

        public fun toByte(): Byte = kmDiscriminant().toByte()

        public fun toUByte(): UByte = kmDiscriminant().toUByte()

        public fun toShort(): Short = kmDiscriminant().toShort()

        public fun toUShort(): UShort = kmDiscriminant().toUShort()

        public fun toInt(): Int = kmDiscriminant()

        public fun toUInt(): UInt = kmDiscriminant().toUInt()

        public fun toLong(): Long = kmDiscriminant().toLong()

        public fun toULong(): ULong = kmDiscriminant().toULong()
    }

    internal fun run(line: String, fields: Vec<String, Global>): Result<Unit, Error> {
        fields.clear()
        if (line.length > MAX_LINE_LEN) {
            return err(err("line with length {} exceeds max length of {MAX_LINE_LEN}", line.length))
        }
        // Do a quick scan for a NUL terminator. They are illegal in all cases.
        if (line.contains('\u0000')) {
            return err(err("found line with NUL byte, which isn't allowed"))
        }
        // The current state of the parser. We start at whitespace, since it also
        // means "before a field."
        var state: State = State.Whitespace
        // The start of the current field. This is reset whenever we enter a state
        // corresponding to the beginning of a field's content.
        var start = 0
        for ((i, ch) in run { val ciStr0 = line; val ciOut1 = ArrayDeque<Pair<Int, Char>>(ciStr0.length); var ciIdx2 = 0; var ciByte3 = 0; while (ciIdx2 < ciStr0.length) { val ciCh5 = ciStr0[ciIdx2]; ciOut1.addLast(Pair(ciByte3, ciCh5)); val cCode = ciCh5.code; ciByte3 += if (cCode < 0x80) 1 else if (cCode < 0x800) 2 else 3; ciIdx2 += 1 }; ciOut1 }) {
            check(ch != '\n')
            state = when (state) {
                State.Whitespace -> {
                    if (isSpace(ch)) {
                        State.Whitespace
                    } else if (ch == '#') {
                        return Result.Ok<Unit, Error>(Unit)
                    } else if (ch == '"') {
                        start = i + ch.lenUtf8()
                        State.InQuote
                    } else {
                        start = i
                        State.InUnquote
                    }
                }
                State.InUnquote -> {
                    if (isSpace(ch)) {
                        fields.push(line.substring(start until i))
                        State.Whitespace
                    } else if (ch == '#') {
                        fields.push(line.substring(start until i))
                        return Result.Ok<Unit, Error>(Unit)
                    } else {
                        State.InUnquote
                    }
                }
                State.InQuote -> {
                    if (ch == '"') {
                        fields.push(line.substring(start until i))
                        State.AfterQuote
                    } else {
                        State.InQuote
                    }
                }
                State.AfterQuote -> {
                    if (!isSpace(ch)) {
                        return err(err("expected whitespace after quoted field, but found {ch:?} instead"))
                    }
                    State.Whitespace
                }
            }
        }
        when (state) {
            State.Whitespace, State.AfterQuote -> {}
            State.InUnquote -> {
                fields.push(line.substring(start))
            }
            State.InQuote -> {
                return err(err("found unclosed quote"))
            }
        }
        return Result.Ok<Unit, Error>(Unit)
    }
}
