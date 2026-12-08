// port-lint: source tz/system/android.rs
package io.github.kotlinmania.jiff.tz.system.android

import io.github.kotlinmania.jiff.error.err
import io.github.kotlinmania.jiff.shared.util.escape.Bytes
import io.github.kotlinmania.jiff.tz.db.TimeZoneDatabase
import io.github.kotlinmania.jiff.tz.system.readUnnamedTzifFile
import io.github.kotlinmania.jiff.tz.timezone.TimeZone
import io.github.kotlinmania.rustlang.core.ffi.CVoid
import io.github.kotlinmania.rustlang.core.ffi.cstr.CStr
import io.github.kotlinmania.rustlang.core.mem.transmuteCopy
import io.github.kotlinmania.rustlang.core.ptr.ConstPtr
import io.github.kotlinmania.rustlang.core.ptr.MutPtr
import io.github.kotlinmania.rustlang.core.ptr.constptr.cast
import io.github.kotlinmania.rustlang.core.ptr.constptr.isNull
import io.github.kotlinmania.rustlang.core.ptr.mutptr.cast
import io.github.kotlinmania.rustlang.core.ptr.mutptr.isNull
import io.github.kotlinmania.rustlang.core.ptr.nonnull.NonNull
import io.github.kotlinmania.rustlang.core.result.Result
import io.github.kotlinmania.rustlang.std.sync.oncelock.OnceLock

public fun interface FnCallback {
    public operator fun invoke(arg0: ConstPtr): ConstPtr
}

public fun interface FnCallback1 {
    public operator fun invoke(arg0: ConstPtr, arg1: SystemPropertyReadCallback, arg2: MutPtr)
}

/**
 * Attempts to find the default "system" time zone.
 */
public fun get(db: TimeZoneDatabase): TimeZone? {
    val PROPERTY_NAME: String = "persist.sys.timezone\u0000"
    val GETTER: OnceLock<PropertyGetter?> = OnceLock.new()
    val getter = GETTER.getOrInit({ PropertyGetter.new() }) ?: // We don't emit any messages here because `PropertyGetter.new()` will
// have already done so.
return null
    val tzname = (getter.get(cstr(PROPERTY_NAME)) ?: return null)
    val tzname1 = String.fromUtf8(tzname).ok() ?: run {
        warn("found `{PROPERTY_NAME}` name `{name}` on Android, but it's not valid UTF-8", name = Bytes(tzname))
        return null
    }
    val tz1 =
        run {
            val matchVal = db.get(tzname1)
            when (matchVal) { is Result.Ok<*, *> -> {
                val tz = matchVal.okValue()
                tz
            }; is Result.Err<*, *> -> {
                val err = matchVal.errValue()
                warn("found `{PROPERTY_NAME}` name `{tzname}` on Android, but could not find it in time zone database {db:?}")
                return null
            } }
        }
    debug("found system time zone `{tzname}` from Android property `{PROPERTY_NAME}` and found entry for it in time zone database {db:?}")
    return tz1
}

/**
 * Given a path to a system default TZif file, return its corresponding
 * time zone.
 *
 * This doesn't do any symlink shenanigans like in other Unix environments,
 * although we could consider doing that. I think probably this is very
 * unlikely to be used on Android, although it can be by setting `TZ`.
 */
public fun read(db: TimeZoneDatabase, path: String): TimeZone? =
    run {
        val matchVal = readUnnamedTzifFile(path)
        when (matchVal) { is Result.Ok<*, *> -> {
            val tz = matchVal.okValue()
            tz
        }; is Result.Err<*, *> -> {
            val err = matchVal.errValue()
            trace("failed to read {path} as unnamed time zone: {_err}")
            null
        } }
    }

/**
 * An abstraction for safely reading Android system properties.
 *
 * Initialization of this should only be done once. Initialization
 * dynamically loads `libc`. But it does not read any properties. Instead,
 * we permit the time zone property to be looked up repeatedly, in case it
 * changes. So, our `libc` library handle remains invariant, but the values
 * of properties can change over the scope of the process.
 *
 * This copies the technique used by the `android - system - properties` crate.
 * Namely, we use `dlopen` instead of hard-coding our linking requirements
 * since this is apparently more flexible. I guess in the past, the hard-coded
 * extern functions broke, but this technique doesn't. Or at least, it "fails
 * gracefully" since this won't result in build errors but just runtime
 * errors that result in no time zone being found (and thus will result in an
 * automatic fallback to UTC).
 *
 * Our implementation of this idea is perhaps a bit simpler than what
 * `android - system - properties` does though. We don't bother supporting >10
 * year old versions of Android. (Although support for that could be added
 * if there was a real need.) Also, when this fails, we give better error
 * messages via `dlerror()` in the logs.
 */
public open class PropertyGetter internal constructor(
    libcCtorArg: NonNull,
    public var systemPropertyFind: SystemPropertyFind,
    public var systemPropertyRead: SystemPropertyRead,
) {
    /**
     * A `dlopen` handle to `libc.so`.
     *
     * Note that since this is a bespoke property getter and we only ever
     * create a single instance in a process global static, this never gets
     * dropped. So we don't bother writing a `Drop` impl that calls `dlclose`.
     * Because it never gets dropped and because we load the symbols right
     * away at construction time, we never actually end up using it after
     * construction. We keep it around in case we want to refactor to this
     * to actually drop it for some reason.
     */
    public var libc: NonNull = libcCtorArg
        internal set

    // SAFETY: It is presumably safe to call functions derived from `dlsym`
    // symbols from multiple threads simultaneously. And it is presumably safe
    // to call Android's property getter APIs from multiple threads simultaneously.
    // This isn't technically documented (as far as I can see), but it would be
    // crazytown if this weren't true.

    // SAFETY: It is presumably safe to call functions derived from `dlsym`
    // symbols from multiple threads simultaneously. And it is presumably safe
    // to call Android's property getter APIs from multiple threads simultaneously.
    // This isn't technically documented (as far as I can see), but it would be
    // crazytown if this weren't true.

    /**
     * Reads the given property name into the `List<UByte>` returned.
     *
     * If the property doesn't exist, then `None` is returned and a WARN-level
     * log message is emitted explaining why.
     */
    public open fun get(name: CStr): List<UByte>? {
        fun callback(buf: MutPtr, name: ConstPtr, value: ConstPtr, serial: UInt) {
            val buf1 = buf.cast()
            // SAFETY: The implied contract of `__system_property_read_callback`
            // is that `value` is a valid NUL terminated C string.
            val value1 = CStr.fromPtr(value)
            // SAFETY: We passed a valid `* List<UByte>` to the callback, so
            // casting it back to it is safe.
            run {
                buf1.extendFromSlice(value1.toBytes())
            }
        }
        // SAFETY: `name` is a valid NUL terminated string and
        // `systemPropertyFind` is a valid function read from `dlsym`
        // according to the declaration in `include / sys / systemProperties.h`.
        val propInfo = (this.systemPropertyFind)(name.asPtr())
        if (propInfo.isNull()) {
            warn("Android property name `{name}` not found", name = Bytes(name.toBytes()))
            return null
        }
        // N.B. A `propInfo` is an opaque pointer[1]... which means the
        // implementation is probably allocating something in order to create
        // it... right? But there's no API to free the pointer returned. And
        // no other indication as to its scope. Once again, C is awful.
        //
        // [1]: https://android.googlesource.com/platform/bionic/+/master/libc/include/sys/systemProperties.h#44
        val buf = mutableListOf()
        // SAFETY: `name` is a valid NUL terminated string and
        // `systemPropertyFind` is a valid function read from `dlsym`
        // according to the declaration in `include / sys / systemProperties.h`.
        run {
            val buf1: MutPtr = buf
            (this.systemPropertyRead)(propInfo, ::callback, buf1.cast())
        }
        if (buf.isEmpty()) {
            warn("reading Android property `{name}` resulted in empty value", name = Bytes(name.toBytes()))
            return null
        }
        return buf
    }

    public companion object {
        public operator fun invoke(
            libc: NonNull,
            systemPropertyFind: SystemPropertyFind,
            systemPropertyRead: SystemPropertyRead,
        ): PropertyGetter = PropertyGetter(
            libcCtorArg = libc,
            systemPropertyFind = systemPropertyFind,
            systemPropertyRead = systemPropertyRead,
        )

        /**
         * Creates a new property getter by `dlopen`ing `libc.so`.
         *
         * If this fails for whatever reason, `None` is returned and WARN-level
         * log messages are emitted stating the reason for failure if it is known.
         */
        public fun new(): PropertyGetter? {
            // SAFETY: OK because we provide a valid NUL terminated string.
            val handle = dlopen(cstr("libc.so\u0000").asPtr(), 0)
            val libc = NonNull.new(handle) ?: run {
                val msg = dlerrorMessage()
                warn("could not open libc.so via `dlopen`: {err}", err = Bytes(msg))
                return null
            }
            // SAFETY: Our `SystemPropertyFind` type definition matches what is
            // declared in `include / sys / systemProperties.h` on Android.
            val systemPropertyFind: SystemPropertyFind = (loadSymbol(libc, cstr("__system_property_find\u0000")) ?: return null)
            // SAFETY: Our `SystemPropertyRead` type definition matches what is
            // declared in `include / sys / systemProperties.h` on Android.
            val systemPropertyRead: SystemPropertyRead = (loadSymbol(libc, cstr("__system_property_read_callback\u0000")) ?: return null)
            return PropertyGetter(libc = libc, systemPropertyFind = systemPropertyFind, systemPropertyRead = systemPropertyRead)
        }
    }
}

/**
 * Loads a function symbol, of type `F`, from the given `dlopen` handle.
 *
 * If this fails, then `handle` is closed and `None` is returned and a
 * WARN-level log message is emitted with an error message if possible.
 *
 * # Safety
 *
 * Callers must ensure that `F` is a function type that matches the ABI of
 * the `symbol` in `handle`.
 */
public inline fun <reified F> loadSymbol(handle: NonNull, symbol: CStr): F? {
    val sym = dlsym(handle.asPtr(), symbol.asPtr())
    if (sym.isNull()) {
        // SAFETY: We know `handle` is non-null.
        dlclose(handle.asPtr())
        val msg = dlerrorMessage()
        warn("could not load `{symbol}` symbol from `libc.so: {err}", symbol = Bytes(symbol.toBytes()), err = Bytes(msg))
        return null
    }
    // SAFETY: The safety obligation here is forwarded to the caller. They
    // must guarantee that `F` is an appropriate type.
    // declared in `include / sys / systemProperties.h` on Android.
    val function = transmuteCopy<MutPtr, F>(sym)
    return function
}

/**
 * Returns the error message given by `dlerror`.
 *
 * Callers should only use this when they expect an error to have occurred
 * with one of the `dl *` APIs. If `dlerror` returns a null pointer, then a
 * generic "unknwon error" message is returned.
 */
public fun dlerrorMessage(): List<UByte> {
    // SAFETY: I believe `dlerror()` is always safe to call.
    val msg = dlerror()
    if (msg.isNull()) {
        return "unknown error".encodeToByteArray().toVec()
    }
    // SAFETY: We've verified that `msg` is not null and the contract of
    // `dlerror` says that it returns a NUL terminated C string. Moreover,
    // we do not hold on to this string and instead copy it to the heap
    // immediately.
    //
    // One wonders if `dlerror()` is actually sound in this context. While
    // Jiff can guarantee that itself will call `dlerror()` in only one
    // thread, Jiff can't prevent other parts of the process from calling
    // `dlerror()`. In particular, `dlerror(3)` says:
    //
    // > The message returned by dlerror() may reside in a statically allocated
    // > buffer that is overwritten by subsequent dlerror() calls.
    //
    // But no mention is made about whether this statically allocated buffer
    // is written to in a thread safe way. Or whether the string returned to
    // the caller can be unceremoniously overwritten by a simultaneously
    // executing thread.
    //
    // However, in practice, this could be sound if the libc in use is doing
    // something sensible like using a thread local. Then I believe this is
    // fine.
    //
    // My goodness C is awful. If this turns out to be unsound, then since
    // `dlerror()` isn't essential, we'll probably just have to stop using it.
    // So dumb.
    //
    // Note that in theory the error path should never be exercised.
    val cstr = CStr.fromPtr(msg)
    return cstr.toBytes().toMutableList()
}

/**
 * Creates a C string "literal" and returns it as a raw pointer.
 *
 * This panics if the string given contains a NUL byte.
 */
public fun cstr(string: String): CStr = CStr.fromBytesWithNul(string.encodeToByteArray().map { it.toUByte() }).unwrap()

// We just define the FFI bindings ourselves instead of bringing in libc for
// this. We're only doing it for one platform, so it doesn't seem like a huge
// deal. But if this turns out to be a problem in practice, I'm fine accepting
// a target specific dependency on `libc` for Android.
public expect fun dlopen(filename: ConstPtr, flag: Int): MutPtr

public expect fun dlclose(handle: MutPtr): Int

public expect fun dlerror(): MutPtr

public expect fun dlsym(handle: MutPtr, symbol: ConstPtr): MutPtr

// These types come from:
// https://android.googlesource.com/platform/bionic/+/master/libc/include/sys/systemProperties.h
public typealias PropInfo = CVoid

public fun interface SystemPropertyFind {
    public operator fun invoke(arg0: ConstPtr): ConstPtr
}

public fun interface SystemPropertyRead {
    public operator fun invoke(arg0: ConstPtr, arg1: SystemPropertyReadCallback, arg2: MutPtr)
}

public fun interface SystemPropertyReadCallback {
    public operator fun invoke(arg0: MutPtr, arg1: ConstPtr, arg2: ConstPtr, arg3: UInt)
}
