package org.patchcart.cartridge

/**
 * The shared Cartridge visual language palette (identical to Thor Tracker's Cartridge theme):
 * [GOLD] is focus/cursor, [WHITE] is what just changed/held, [BONE] is readable text, [FOG] is quiet text,
 * and [LANES] identify signal/module families cleanly on dark recessed faceplates.
 */
object Cart {
    const val INK = 0xFF0F0F1B.toInt()
    const val NIGHT = 0xFF1A1A33.toInt()
    const val BAND = 0xFF212244.toInt()
    const val BAR = 0xFF2A2C58.toInt()
    const val DUSK = 0xFF2C2F5E.toInt()
    const val DEEP = 0xFF34376F.toInt()
    const val SLATE = 0xFF4B5192.toInt()
    const val FOG = 0xFF8F94C9.toInt()
    const val BONE = 0xFFF2EFDC.toInt()
    const val GOLD = 0xFFFFC53D.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
    const val ERROR = 0xFFFF7A6B.toInt()

    private val LANES = intArrayOf(
        0xFF5FE0B7.toInt(), // 0 mint (audio / VCO)
        0xFF5AB6FF.toInt(), // 1 blue (filter / pitch)
        0xFFFF6FA8.toInt(), // 2 pink (envelope / gate)
        0xFFFF9A4D.toInt(), // 3 orange (sequencer / clock)
        0xFFB6E05F.toInt(), // 4 lime (LFO / mod)
        0xFFB08CFF.toInt(), // 5 purple (delay / FX)
        0xFF5FD6E6.toInt(), // 6 cyan (bus link)
        0xFFE0C890.toInt(), // 7 sand (shaper / util)
    )

    fun lane(i: Int): Int = LANES[i.mod(LANES.size)]

    fun mix(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val aA = (a ushr 24) and 0xFF; val aR = (a ushr 16) and 0xFF; val aG = (a ushr 8) and 0xFF; val aB = a and 0xFF
        val bA = (b ushr 24) and 0xFF; val bR = (b ushr 16) and 0xFF; val bG = (b ushr 8) and 0xFF; val bB = b and 0xFF
        val oA = (aA + (bA - aA) * f).toInt()
        val oR = (aR + (bR - aR) * f).toInt()
        val oG = (aG + (bG - aG) * f).toInt()
        val oB = (aB + (bB - aB) * f).toInt()
        return (oA shl 24) or (oR shl 16) or (oG shl 8) or oB
    }

    fun withAlpha(argb: Int, alpha: Int): Int = ((alpha.coerceIn(0, 255)) shl 24) or (argb and 0x00FFFFFF)

    const val HEADER = 18
    const val FOOTER = 14
    const val MIN_WIDTH = 320
    const val MIN_HEIGHT = 240
}
