@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.kotlinmania.jiff.tz.system.android

import io.github.kotlinmania.rustlang.core.ptr.ConstPtr
import io.github.kotlinmania.rustlang.core.ptr.MutPtr

private val tzSystemAndroidNapiAddon: dynamic =
    js("(function() { if (typeof globalThis !== 'undefined' && typeof globalThis.__km_napi_jiff !== 'undefined') return globalThis.__km_napi_jiff; if (typeof process === 'undefined' || !process.versions || !process.versions.node) return null; var mod = process.getBuiltinModule ? process.getBuiltinModule('module') : (process.mainModule && process.mainModule.constructor); var req = (mod && mod.createRequire) ? mod.createRequire((process.cwd ? process.cwd() : '.') + '/package.json') : (process.mainModule ? process.mainModule.require : null); if (!req) return null; try { var pkg = req('@kotlinmania/jiff-native-bindings'); if (typeof globalThis !== 'undefined') globalThis.__km_napi_jiff = pkg; return pkg; } catch (_) {} var fs = req('fs'); var path = req('path'); var dir = process.cwd ? process.cwd() : '.'; var rels = ['jiff_native.node', 'build/node-ffi/jiff_native.node', 'build/node-ffi/release/jiff_native.node', 'build/node-ffi/debug/jiff_native.node', 'src/js/node-jiff/build/Release/jiff_native.node', 'src/js/node-jiff/build/Debug/jiff_native.node', 'src/js/node-jiff/dist/build/Release/jiff_native.node', 'src/js/node-jiff/dist/build/Debug/jiff_native.node']; for (var d = 0; d < 8; d++) { for (var i = 0; i < rels.length; i++) { var c = path.resolve(dir, rels[i]); if (fs.existsSync(c)) { var loaded = req(c); if (typeof globalThis !== 'undefined') globalThis.__km_napi_jiff = loaded; return loaded; } } var parent = path.dirname(dir); if (parent === dir) break; dir = parent; } if (typeof globalThis !== 'undefined') globalThis.__km_napi_jiff = null; return null; })()")

public actual fun dlopen(filename: ConstPtr, flag: Int): MutPtr =
    if (tzSystemAndroidNapiAddon != null) MutPtr((tzSystemAndroidNapiAddon.jiffTzSystemAndroidDlopen(filename.rawAddress.toString(), flag) as String).toLong()) else throw UnsupportedOperationException("Native FFI addon is not available")

public actual fun dlclose(handle: MutPtr): Int =
    if (tzSystemAndroidNapiAddon != null) (tzSystemAndroidNapiAddon.jiffTzSystemAndroidDlclose(handle.rawAddress.toString()) as Int) else throw UnsupportedOperationException("Native FFI addon is not available")

public actual fun dlerror(): MutPtr =
    if (tzSystemAndroidNapiAddon != null) MutPtr((tzSystemAndroidNapiAddon.jiffTzSystemAndroidDlerror() as String).toLong()) else throw UnsupportedOperationException("Native FFI addon is not available")

public actual fun dlsym(handle: MutPtr, symbol: ConstPtr): MutPtr =
    if (tzSystemAndroidNapiAddon != null) MutPtr((tzSystemAndroidNapiAddon.jiffTzSystemAndroidDlsym(handle.rawAddress.toString(), symbol.rawAddress.toString()) as String).toLong()) else throw UnsupportedOperationException("Native FFI addon is not available")
