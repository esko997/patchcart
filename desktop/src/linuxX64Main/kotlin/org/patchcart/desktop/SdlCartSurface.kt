@file:OptIn(ExperimentalForeignApi::class)

package org.patchcart.desktop

import cnames.structs.SDL_Renderer
import kotlinx.cinterop.*
import org.cartridgeui.CartSurface
import pcnative.pc_blit_argb

/**
 * Nearest-neighbor SDL3 [CartSurface] blitting whole-pixel Cartridge frames in one texture draw.
 * Supports an explicit [offsetY] and texture [slot] so optional F3 Split-Screen Dual Viewport
 * renders both displays cleanly with zero texture churn.
 */
class SdlCartSurface(
    private val renderer: CPointer<SDL_Renderer>,
    private val slot: Int,
) : CartSurface {
    var offsetY: Float = 0f

    override fun blitPixels(argb: IntArray, width: Int, height: Int, left: Float, top: Float, scale: Int) {
        if (argb.isEmpty() || width <= 0 || height <= 0) return
        argb.usePinned { pinned ->
            pc_blit_argb(renderer, slot, pinned.addressOf(0), width, height, left, top + offsetY, scale)
        }
    }
}
