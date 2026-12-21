package com.dannx.walls.ui.editor

internal object NativeBlur {
    val loaded: Boolean = runCatching { System.loadLibrary("dannx_core") }.isSuccess

    @JvmStatic
    external fun boxBlur(
        pixels: IntArray,
        width: Int,
        height: Int,
        radius: Int,
        passes: Int,
    ): Boolean
}
