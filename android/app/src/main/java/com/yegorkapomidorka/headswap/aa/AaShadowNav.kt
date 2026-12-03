package com.yegorkapomidorka.headswap.aa

import android.content.Context
import android.view.Surface

/** Transitional inert adapter. Original implementation is retained in v1.0.0-lab history. */
object AaShadowNav {
    const val PROJ_W = 1280
    const val PROJ_H = 720
    var projection: Boolean
        get() = false
        set(value) {}
    fun start(ctx: Context, withVideo: Boolean = false) {}
    fun stop() {}
    fun awaitStopped(timeoutMs: Long = 10_000L): Boolean = true
    fun dump() {}
    fun setSurface(s: Surface?) {}
    fun touch(action: Int, index: Int, points: List<TouchPoint>) {}
    fun tap(x: Int, y: Int) {}
}
