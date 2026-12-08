@file:OptIn(ExperimentalUnsignedTypes::class)

package io.github.kotlinmania.jiff.tz.system.android

import io.github.kotlinmania.rustlang.core.ptr.ConstPtr
import io.github.kotlinmania.rustlang.core.ptr.MutPtr

private object TzSystemAndroidJniBridge {
    init {
        loadNativeLibrary()
    }

    private fun loadNativeLibrary() {
        val osRaw = System.getProperty("os.name", "").lowercase()
        val archRaw = System.getProperty("os.arch", "").lowercase()
        val hostPlatform =
            when {
                osRaw.contains("win") -> "windows"
                osRaw.contains("mac") || osRaw.contains("darwin") -> "macos"
                else -> "linux"
            }
        val hostArch =
            when {
                archRaw == "aarch64" || archRaw == "arm64" -> "aarch64"
                archRaw == "amd64" || archRaw == "x86_64" -> "x86_64"
                else -> archRaw
            }
        val libFileName =
            when (hostPlatform) {
                "windows" -> "jiff_jni.dll"
                "macos" -> "libjiff_jni.dylib"
                else -> "libjiff_jni.so"
            }
        val pathSep = System.getProperty("path.separator", ":")
        val libPathProp = System.getProperty("java.library.path", "")
        for (dirEntry in libPathProp.split(pathSep)) {
            if (dirEntry.isEmpty()) continue
            val candidate = java.io.File(dirEntry, libFileName)
            if (candidate.isFile) {
                System.load(candidate.absolutePath)
                return
            }
        }
        val resourcePath = "io/github/kotlinmania/jiff/native/$hostPlatform-$hostArch/$libFileName"
        val stream = TzSystemAndroidJniBridge::class.java.classLoader?.getResourceAsStream(resourcePath)
        if (stream != null) {
            val suffix = "." + libFileName.substringAfterLast('.')
            val extracted = java.nio.file.Files.createTempFile("jiff_jni-", suffix).toFile()
            extracted.deleteOnExit()
            stream.use { input ->
                extracted.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            System.load(extracted.absolutePath)
            return
        }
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
