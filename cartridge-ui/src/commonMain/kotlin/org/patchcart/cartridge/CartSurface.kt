package org.patchcart.cartridge

/**
 * Minimal platform host surface for Cartridge rendering: blits the whole-pixel ARGB IntArray once per frame
 * at integer scale [scale] without filtering. Keeps Android RenderThread cost ~1 ms and works identically on
 * headless JVM tests and SDL3 Linux/Steam Deck.
 */
interface CartSurface {
    fun blitPixels(argb: IntArray, width: Int, height: Int, left: Float, top: Float, scale: Int)
}
