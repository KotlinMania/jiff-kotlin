// port-lint: source tz/system/wasm_js.rs
package io.github.kotlinmania.jiff.tz.system.wasmjs

import io.github.kotlinmania.jiff.tz.db.TimeZoneDatabase
import io.github.kotlinmania.jiff.tz.system.readUnnamedTzifFile
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.jssys.Array
import io.github.kotlinmania.jssys.Intl
import io.github.kotlinmania.jssys.Object
import io.github.kotlinmania.jssys.Reflect
import io.github.kotlinmania.rustlang.alloc.string.RustAllocString
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.wasmbindgen.JsValue

public fun get(db: TimeZoneDatabase): TimeZone? {
    val fmt = Intl.DateTimeFormat.new(Array.new(), Object.new())
    val options = fmt.resolvedOptions()
    // Documented to be an IANA tz ID:
    // https://developer.mozilla.org/en-US/docs/Web/JavaScript/Reference/GlobalObjects/Intl/DateTimeFormat/resolvedOptions#timezone
    val key = JsValue.from("timeZone")
    val value1 =
        run {
            val matchVal = Reflect.get(options, key)
            when (matchVal) { is Result.Ok -> {
                val value = matchVal.okValue()
                value
            }; is Result.Err -> {
                val err = matchVal.errValue()
                trace("failed to get `timeZone` key on Intl.DateTimeFormat options: {_err:?}")
                return null
            } }
        }
    val name =
        run {
            val matchVal1 = RustAllocString.tryFrom(value1)
            when (matchVal1) { is Result.Ok -> {
                val string = matchVal1.okValue()
                string
            }; is Result.Err -> {
                val err1 = matchVal1.errValue()
                trace("failed to convert `timeZone` on Intl.DateTimeFormat to string")
                return null
            } }
        }
    val tz1 =
        run {
            val matchVal2 = db.get(name)
            when (matchVal2) { is Result.Ok -> {
                val tz = matchVal2.okValue()
                tz
            }; is Result.Err -> {
                val err2 = matchVal2.errValue()
                trace("got {name:?} as time zone name, but failed to find time zone with that name in zoneinfo database {db:?}")
                return null
            } }
        }
    return tz1
}

public fun read(db: TimeZoneDatabase, path: String): TimeZone? =
    run {
        val matchVal = readUnnamedTzifFile(path)
        when (matchVal) { is Result.Ok -> {
            val tz = matchVal.okValue()
            tz
        }; is Result.Err -> {
            val err = matchVal.errValue()
            trace("failed to read {path} as unnamed time zone: {_err}")
            null
        } }
    }
