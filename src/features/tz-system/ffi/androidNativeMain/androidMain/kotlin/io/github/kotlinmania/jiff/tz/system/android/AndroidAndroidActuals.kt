@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.kotlinmania.jiff.tz.system.android

import io.github.kotlinmania.rustlang.core.ptr.ConstPtr
import io.github.kotlinmania.rustlang.core.ptr.MutPtr

private object TzSystemAndroidJniBridge {
    init {
        System.loadLibrary("jiff_jni")
    }

    @JvmStatic
    external fun jiffTzSystemAndroidDlopen(filename: Long, flag: Int): Long

    @JvmStatic
    external fun jiffTzSystemAndroidDlclose(handle: Long): Int

    @JvmStatic
    external fun jiffTzSystemAndroidDlerror(): Long

    @JvmStatic
    external fun jiffTzSystemAndroidDlsym(handle: Long, symbol: Long): Long
}

public actual fun dlopen(filename: ConstPtr, flag: Int): MutPtr =
    MutPtr(TzSystemAndroidJniBridge.jiffTzSystemAndroidDlopen(filename.rawAddress, flag))

public actual fun dlclose(handle: MutPtr): Int =
    TzSystemAndroidJniBridge.jiffTzSystemAndroidDlclose(handle.rawAddress)

public actual fun dlerror(): MutPtr =
    MutPtr(TzSystemAndroidJniBridge.jiffTzSystemAndroidDlerror())

public actual fun dlsym(handle: MutPtr, symbol: ConstPtr): MutPtr =
    MutPtr(TzSystemAndroidJniBridge.jiffTzSystemAndroidDlsym(handle.rawAddress, symbol.rawAddress))
