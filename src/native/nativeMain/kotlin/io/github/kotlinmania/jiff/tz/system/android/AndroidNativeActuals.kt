@file:OptIn(ExperimentalForeignApi::class, ExperimentalUnsignedTypes::class)

package io.github.kotlinmania.jiff.tz.system.android

import io.github.kotlinmania.jiff.tz.system.android.cinterop.jiffTzSystemAndroidDlclose
import io.github.kotlinmania.jiff.tz.system.android.cinterop.jiffTzSystemAndroidDlerror
import io.github.kotlinmania.jiff.tz.system.android.cinterop.jiffTzSystemAndroidDlopen
import io.github.kotlinmania.jiff.tz.system.android.cinterop.jiffTzSystemAndroidDlsym
import io.github.kotlinmania.rustlang.core.ptr.ConstPtr
import io.github.kotlinmania.rustlang.core.ptr.MutPtr
import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toCPointer
import kotlinx.cinterop.toLong

public actual fun dlopen(filename: ConstPtr, flag: Int): MutPtr =
    MutPtr(jiffTzSystemAndroidDlopen(filename.rawAddress.toCPointer<ByteVar>(), flag)?.toLong() ?: 0L)

public actual fun dlclose(handle: MutPtr): Int =
    jiffTzSystemAndroidDlclose(handle.rawAddress.toCPointer<ByteVar>())

public actual fun dlerror(): MutPtr =
    MutPtr(jiffTzSystemAndroidDlerror()?.toLong() ?: 0L)

public actual fun dlsym(handle: MutPtr, symbol: ConstPtr): MutPtr =
    MutPtr(jiffTzSystemAndroidDlsym(handle.rawAddress.toCPointer<ByteVar>(), symbol.rawAddress.toCPointer<ByteVar>())?.toLong() ?: 0L)
