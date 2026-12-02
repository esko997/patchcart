package org.patchcart.android

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import org.patchcart.cartridge.CartSurface

/**
 * Single-draw unfiltered ARGB bitmap blit matching Thor Tracker's measured ~1 ms RenderThread fast path.
 */
class AndroidCartSurface : CartSurface {
    var canvas: Canvas? = null
    private var bitmap: Bitmap? = null
    private val nearest = Paint().apply { isFilterBitmap = false }
    private val dst = RectF()

    override fun blitPixels(argb: IntArray, width: Int, height: Int, left: Float, top: Float, scale: Int) {
        val c = canvas ?: return
        val bmp = bitmap?.takeIf { it.width == width && it.height == height }
            ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                bitmap?.recycle()
                bitmap = it
            }
        bmp.setPixels(argb, 0, width, 0, 0, width, height)
        dst.set(left, top, left + width * scale, top + height * scale)
        c.drawBitmap(bmp, null, dst, nearest)
    }

    fun release() {
        bitmap?.recycle()
        bitmap = null
    }
}
