package com.dannx.walls.data

internal object NativeMetadata {
    val loaded: Boolean = runCatching { System.loadLibrary("dannx_core") }.isSuccess

    @JvmStatic
    external fun sanitizeFile(sourcePath: String, destinationPath: String): Boolean
}
