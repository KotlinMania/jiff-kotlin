@file:OptIn(ExperimentalUnsignedTypes::class, ExperimentalWasmJsInterop::class)

package io.github.kotlinmania.jiff.tz.system.android

import io.github.kotlinmania.rustlang.core.ptr.ConstPtr
import io.github.kotlinmania.rustlang.core.ptr.MutPtr

@JsFun("() => { if (typeof globalThis.__km_napi_jiff !== 'undefined') return globalThis.__km_napi_jiff !== null; if (typeof process === 'undefined' || !process.versions || !process.versions.node) { globalThis.__km_napi_jiff = null; return false; } var mod = process.getBuiltinModule ? process.getBuiltinModule('module') : (process.mainModule && process.mainModule.constructor); var req = (mod && mod.createRequire) ? mod.createRequire((process.cwd ? process.cwd() : '.') + '/package.json') : (process.mainModule ? process.mainModule.require : null); if (!req) { globalThis.__km_napi_jiff = null; return false; } try { globalThis.__km_napi_jiff = req('@kotlinmania/jiff-native-bindings'); return true; } catch (_) {} var fs = req('fs'); var path = req('path'); var dir = process.cwd ? process.cwd() : '.'; var rels = ['jiff_native.node', 'build/node-ffi/jiff_native.node', 'build/node-ffi/release/jiff_native.node', 'build/node-ffi/debug/jiff_native.node', 'src/js/node-jiff/build/Release/jiff_native.node', 'src/js/node-jiff/build/Debug/jiff_native.node', 'src/js/node-jiff/dist/build/Release/jiff_native.node', 'src/js/node-jiff/dist/build/Debug/jiff_native.node']; for (var d = 0; d < 8; d++) { for (var i = 0; i < rels.length; i++) { var c = path.resolve(dir, rels[i]); if (fs.existsSync(c)) { globalThis.__km_napi_jiff = req(c); return true; } } var parent = path.dirname(dir); if (parent === dir) break; dir = parent; } globalThis.__km_napi_jiff = null; return false; }")
private external fun initTzSystemAndroidNapiAddon(): Boolean

private val tzSystemAndroidNapiAvailable: Boolean = initTzSystemAndroidNapiAddon()

@JsFun("(p0, p1) => globalThis.__km_napi_jiff.jiffTzSystemAndroidDlopen(p0, p1)")
private external fun wasmJiffTzSystemAndroidDlopen(p0: String, p1: Int): String

@JsFun("(p0) => globalThis.__km_napi_jiff.jiffTzSystemAndroidDlclose(p0)")
private external fun wasmJiffTzSystemAndroidDlclose(p0: String): Int

@JsFun("() => globalThis.__km_napi_jiff.jiffTzSystemAndroidDlerror()")
private external fun wasmJiffTzSystemAndroidDlerror(): String

@JsFun("(p0, p1) => globalThis.__km_napi_jiff.jiffTzSystemAndroidDlsym(p0, p1)")
private external fun wasmJiffTzSystemAndroidDlsym(p0: String, p1: String): String

public actual fun dlopen(filename: ConstPtr, flag: Int): MutPtr =
    if (tzSystemAndroidNapiAvailable) MutPtr(wasmJiffTzSystemAndroidDlopen(filename.rawAddress.toString(), flag).toLong()) else throw UnsupportedOperationException("Native FFI addon is not available")

public actual fun dlclose(handle: MutPtr): Int =
    if (tzSystemAndroidNapiAvailable) wasmJiffTzSystemAndroidDlclose(handle.rawAddress.toString()) else throw UnsupportedOperationException("Native FFI addon is not available")

public actual fun dlerror(): MutPtr =
    if (tzSystemAndroidNapiAvailable) MutPtr(wasmJiffTzSystemAndroidDlerror().toLong()) else throw UnsupportedOperationException("Native FFI addon is not available")

public actual fun dlsym(handle: MutPtr, symbol: ConstPtr): MutPtr =
    if (tzSystemAndroidNapiAvailable) MutPtr(wasmJiffTzSystemAndroidDlsym(handle.rawAddress.toString(), symbol.rawAddress.toString()).toLong()) else throw UnsupportedOperationException("Native FFI addon is not available")
