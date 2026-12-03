package org.patchcart.core

import org.cartridgeui.Cart
import org.cartridgeui.Px
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Bespoke Cartridge pixel-art faceplates for all 12 Wave 5 modules (fixed 3U height = 228 px):
 * - 6 All-in-One Synth Voices: PLUK·1, ACID·3, BELL·2, DRON·3, FORM·1, CHIP·4
 * - 6 Esoteric Vintage Drum Voices: POP·K, MTL·78, MINI·P, ZAP·1, CLNG·1, BONG·2
 */
internal object ModulePaintersV5 {

    fun drawBody(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        when (m.kind) {
            ModuleKind.VOX_PLUK  -> drawVoxPluk(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.VOX_ACID  -> drawVoxAcid(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.VOX_BELL  -> drawVoxBell(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.VOX_DRON  -> drawVoxDron(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.VOX_FORM  -> drawVoxForm(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.VOX_CHIP  -> drawVoxChip(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.DRM_POPK  -> drawDrmPopK(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.DRM_MTL78 -> drawDrmMtl78(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.DRM_MINIP -> drawDrmMiniP(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.DRM_ZAP   -> drawDrmZap(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.DRM_CLNG  -> drawDrmClng(rp, px, vp, m, x, y, w, h, nowMs)
            ModuleKind.DRM_BONG  -> drawDrmBong(rp, px, vp, m, x, y, w, h, nowMs)
            else -> ModulePaintersV6.drawBody(rp, px, vp, m, x, y, w, h, nowMs)
        }
    }

    // ---- 53. PLUK·1 — Physical Plucked / Bowed String Voice ----
    private fun drawVoxPluk(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(0)
        // Mini animated vibrating string strip!
        val sx = x + 6; val sy = y + 16; val sw = w - 12; val sh = 18
        px.frame(sx, sy, sw, sh, Cart.INK, Cart.SLATE)
        val env = (abs(rp.session.telemetry.outPeak(m.id, 1)) / 10f).coerceIn(0f, 1f)
        val midY = sy + sh / 2
        val posX = sx + 4 + (rp.session.doc.param(m.id, 3) * (sw - 8)).roundToInt()
        px.rect(posX, sy + 2, 1, sh - 4, Cart.FOG)
        var py = midY
        val ph = if (px.full) (nowMs % 4000L) * 0.03f else 0f
        for (i in 0 until sw - 6) {
            val u = i.toFloat() / (sw - 6)
            val disp = sin(u * PI.toFloat()) * sin(ph + u * 6f) * (1.2f + env * 5.5f)
            val ny = (midY - disp).roundToInt()
            if (i > 0) px.line(sx + 2 + i, py, sx + 3 + i, ny, if (env > 0.1f) Cart.GOLD else acc, 1)
            py = ny
        }

        val exc = rp.session.doc.param(m.id, 5).roundToInt().coerceIn(0, 3)
        val excLabels = arrayOf("EXC: PICK", "EXC: MALLET", "EXC: BOW", "EXC: NOISE")
        rp.drawBtn(px, vp, m.id, 0, x + 8, y + 38, w - 16, 13, excLabels[exc], true, acc)

        rp.drawDial(px, vp, m.id, 0, "TUNE", x + 24,     y + 72, 9, acc, nowMs)
        rp.drawDial(px, vp, m.id, 1, "DAMP", x + w / 2,  y + 72, 9, acc, nowMs)
        rp.drawDial(px, vp, m.id, 2, "BRGT", x + w - 24, y + 72, 9, acc, nowMs)
        rp.drawDial(px, vp, m.id, 3, "POS",  x + 34,     y + 114, 8, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 4, "BODY", x + w - 34, y + 114, 8, Cart.GOLD, nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "V/O", x + 18, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "TRG", x + 44, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "ACC", x + 70, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "DMP", x + 96, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT", x + 36, jy2, acc)
        rp.drawJack(px, vp, m.id, 1, true,  "ENV", x + 78, jy2, Cart.lane(2))
    }

    // ---- 54. ACID·3 — Squelchy Acid Bassline Voice ----
    private fun drawVoxAcid(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(4)
        val sqr = rp.session.doc.param(m.id, 6) >= 0.5f
        rp.drawBtn(px, vp, m.id, 0, x + 8, y + 17, w - 16, 13, if (sqr) "WAVE: SQUARE" else "WAVE: SAWTOOTH", true, acc)

        rp.drawDial(px, vp, m.id, 0, "TUNE", x + 24,     y + 52, 9, acc, nowMs)
        rp.drawDial(px, vp, m.id, 1, "CUT",  x + w / 2,  y + 52, 10, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "RESO", x + w - 24, y + 52, 9, Cart.ERROR, nowMs)

        rp.drawDial(px, vp, m.id, 3, "ENV",  x + 24,     y + 104, 8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 4, "DEC",  x + w / 2,  y + 104, 8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 5, "DRV",  x + w - 24, y + 104, 8, Cart.lane(3), nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "V/O", x + 18, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "GAT", x + 46, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "ACC", x + 74, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "SLD", x + 102, jy1, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT", x + 38, jy2, acc)
        rp.drawJack(px, vp, m.id, 1, true,  "ENV", x + 82, jy2, Cart.lane(2))
    }

    // ---- 55. BELL·2 — 2-Op Thru-Zero FM & West Coast Bell Voice ----
    private fun drawVoxBell(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(6)
        val rIdx = rp.session.doc.param(m.id, 1).roundToInt().coerceIn(0, 7)
        val rNames = arrayOf("RAT 0.5×", "RAT 1:1", "RAT 3:2", "RAT 2:1", "2.76 BELL", "RAT 3:1", "RAT 4:1", "5.4 CLNG")
        rp.drawBtn(px, vp, m.id, 0, x + 8, y + 17, w - 16, 13, rNames[rIdx], true, acc)

        rp.drawDial(px, vp, m.id, 0, "TUNE", x + 23,     y + 52, 9, acc, nowMs)
        rp.drawDial(px, vp, m.id, 2, "IDX",  x + w / 2,  y + 52, 10, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 6, "FDBK", x + w - 23, y + 52, 8, Cart.lane(2), nowMs)

        rp.drawDial(px, vp, m.id, 3, "IDEC", x + 23,     y + 104, 8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 4, "ADEC", x + w / 2,  y + 104, 8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 5, "FOLD", x + w - 23, y + 104, 8, Cart.lane(3), nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "V/O", x + 18, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "TRG", x + 44, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "IDX", x + 72, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "FLD", x + 98, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT", x + 36, jy2, acc)
        rp.drawJack(px, vp, m.id, 1, true,  "ENV", x + 80, jy2, Cart.lane(2))
    }

    // ---- 56. DRON·3 — Paraphonic 4-Osc Chord / Drone Swarm Voice ----
    private fun drawVoxDron(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(5)
        val cIdx = rp.session.doc.param(m.id, 1).roundToInt().coerceIn(0, 7)
        val cNames = arrayOf("CHORD: OCT", "CHORD: 5TH", "CHORD: MIN", "CHORD: MAJ", "CHORD: MIN7", "CHORD: MAJ9", "CHORD: SUS4", "CHORD: CLST")
        rp.drawBtn(px, vp, m.id, 0, x + 8, y + 17, w - 16, 13, cNames[cIdx], true, acc)

        rp.drawDial(px, vp, m.id, 0, "TUNE", x + 25,     y + 52, 9, acc, nowMs)
        rp.drawDial(px, vp, m.id, 3, "CUT",  x + w / 2,  y + 52, 10, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "DET",  x + w - 25, y + 52, 9, acc, nowMs)

        rp.drawDial(px, vp, m.id, 4, "DRFT", x + 36,     y + 104, 8, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 5, "CHOR", x + w - 36, y + 104, 8, Cart.lane(1), nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "V/O", x + 19, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "CRD", x + 47, jy1, acc)
        rp.drawJack(px, vp, m.id, 2, false, "CUT", x + 75, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "GAT", x + 103, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT L", x + 38, jy2, acc)
        rp.drawJack(px, vp, m.id, 1, true,  "OUT R", x + 84, jy2, acc)
    }

    // ---- 57. FORM·1 — Vocal Formant & Phase-Distortion Voice ----
    private fun drawVoxForm(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(2)
        // Vowel indicator strip: A · E · I · O · U
        val vx = x + 6; val vy = y + 16; val vw = w - 12
        px.frame(vx, vy, vw, 15, Cart.INK, Cart.SLATE)
        val vPos = rp.session.doc.param(m.id, 1).coerceIn(0f, 1f)
        val vowels = arrayOf("A", "E", "I", "O", "U")
        val nearest = (vPos * 4f).roundToInt().coerceIn(0, 4)
        for (i in 0..4) {
            val tx = vx + 10 + i * ((vw - 20) / 4)
            px.textCenter(vowels[i], tx, vy + 4, if (i == nearest) Cart.GOLD else Cart.FOG)
        }
        val dotX = vx + 8 + (vPos * (vw - 16)).roundToInt()
        px.rect(dotX - 1, vy + 12, 3, 2, acc)

        rp.drawDial(px, vp, m.id, 0, "TUNE", x + 23,     y + 52, 9, acc, nowMs)
        rp.drawDial(px, vp, m.id, 1, "VOWL", x + w / 2,  y + 52, 10, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "SHFT", x + w - 23, y + 52, 9, acc, nowMs)

        rp.drawDial(px, vp, m.id, 3, "RESO", x + 23,     y + 104, 8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 4, "BRTH", x + w / 2,  y + 104, 8, Cart.BONE, nowMs)
        rp.drawDial(px, vp, m.id, 5, "DEC",  x + w - 23, y + 104, 8, acc, nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "V/O", x + 18, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "GAT", x + 45, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "VWL", x + 73, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "SHF", x + 100, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT", x + 38, jy2, acc)
        rp.drawJack(px, vp, m.id, 1, true,  "ENV", x + 80, jy2, Cart.lane(2))
    }

    // ---- 58. CHIP·4 — Lo-Fi Game-Chip & Hardware Fast-Arp Voice ----
    private fun drawVoxChip(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(1)
        val wv = rp.session.doc.param(m.id, 1).roundToInt().coerceIn(0, 3)
        val arp = rp.session.doc.param(m.id, 2).roundToInt().coerceIn(0, 5)
        val wNames = arrayOf("12.5%", "25% P", "50% S", "4B TRI")
        val aNames = arrayOf("ARP OFF", "MIN", "MAJ", "OCT", "5TH", "DIM")
        rp.drawBtn(px, vp, m.id, 0, x + 7,      y + 17, 49, 13, wNames[wv], true, acc)
        rp.drawBtn(px, vp, m.id, 1, x + w - 56, y + 17, 49, 13, aNames[arp], arp > 0, Cart.GOLD)

        rp.drawDial(px, vp, m.id, 0, "TUNE", x + 32,     y + 56, 10, acc, nowMs)
        rp.drawDial(px, vp, m.id, 3, "ASPD", x + w - 32, y + 56, 10, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 4, "VIB",  x + 32,     y + 106, 8, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 5, "DEC",  x + w - 32, y + 106, 8, acc, nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "V/O", x + 18, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 1, false, "GAT", x + 44, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 2, false, "ARP", x + 72, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "PW",  x + 98, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT", x + 36, jy2, acc)
        rp.drawJack(px, vp, m.id, 1, true,  "ENV", x + 80, jy2, Cart.lane(2))
    }

    // ---- 59. POP·K — Vintage Compu-Box Woody Kick, Bongo & Clave ----
    private fun drawDrmPopK(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(3)
        px.rect(x + 6, y + 16, w - 12, 10, Cart.BAND)
        px.textCenter("KIK · BNG · CLV", x + w / 2, y + 18, Cart.GOLD)

        rp.drawDial(px, vp, m.id, 0, "KTUN", x + 23,     y + 48, 8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 1, "KDEC", x + w / 2,  y + 48, 8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 5, "PNCH", x + w - 23, y + 48, 8, Cart.GOLD, nowMs)

        rp.drawDial(px, vp, m.id, 2, "BTUN", x + 23,     y + 98, 8, Cart.lane(0), nowMs)
        rp.drawDial(px, vp, m.id, 3, "BDEC", x + w / 2,  y + 98, 8, Cart.lane(0), nowMs)
        rp.drawDial(px, vp, m.id, 4, "CLV",  x + w - 23, y + 98, 8, Cart.lane(7), nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "KIK", x + 18, jy1, acc)
        rp.drawJack(px, vp, m.id, 1, false, "BNG", x + 45, jy1, Cart.lane(0))
        rp.drawJack(px, vp, m.id, 2, false, "CLV", x + 73, jy1, Cart.lane(7))
        rp.drawJack(px, vp, m.id, 3, false, "TUN", x + 100, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 0, true,  "MIX", x + 24, jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true,  "KIK", x + w / 2, jy2, acc)
        rp.drawJack(px, vp, m.id, 2, true,  "PRC", x + w - 24, jy2, Cart.lane(0))
    }

    // ---- 60. MTL·78 — Compu-Box Metallic Hat, Tambourine & Guiro ----
    private fun drawDrmMtl78(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(7)
        // Iconic Guiro ridge graphic bar!
        px.rect(x + 6, y + 16, w - 12, 10, Cart.INK)
        for (rx in x + 10 until x + w - 10 step 5) {
            px.rect(rx, y + 18, 2, 6, Cart.GOLD)
        }

        rp.drawDial(px, vp, m.id, 0, "MTL",  x + 24,     y + 48, 8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 1, "HDEC", x + w / 2,  y + 48, 8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 2, "TAMB", x + w - 24, y + 48, 8, Cart.GOLD, nowMs)

        rp.drawDial(px, vp, m.id, 3, "GSPD", x + 24,     y + 98, 8, Cart.lane(3), nowMs)
        rp.drawDial(px, vp, m.id, 4, "GLEN", x + w / 2,  y + 98, 8, Cart.lane(3), nowMs)
        rp.drawDial(px, vp, m.id, 5, "TONE", x + w - 24, y + 98, 8, Cart.BONE, nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "HAT", x + 19, jy1, acc)
        rp.drawJack(px, vp, m.id, 1, false, "TMB", x + 47, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 2, false, "GUI", x + 75, jy1, Cart.lane(3))
        rp.drawJack(px, vp, m.id, 3, false, "DEC", x + 103, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  "MIX", x + 24, jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true,  "HAT", x + w / 2, jy2, acc)
        rp.drawJack(px, vp, m.id, 2, true,  "GUI", x + w - 24, jy2, Cart.lane(3))
    }

    // ---- 61. MINI·P — Pop-Box Lounge Percussion (BD/SD/Quijada/Cym) ----
    private fun drawDrmMiniP(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(3)
        px.rect(x + 6, y + 16, w - 12, 10, Cart.BAND)
        px.textCenter("BD · SD · QUJ · CYM", x + w / 2, y + 18, Cart.BONE)

        rp.drawDial(px, vp, m.id, 0, "TUNE", x + 24,     y + 48, 8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 1, "SNAR", x + w / 2,  y + 48, 8, Cart.BONE, nowMs)
        rp.drawDial(px, vp, m.id, 2, "QUIJ", x + w - 24, y + 48, 8, Cart.GOLD, nowMs)

        rp.drawDial(px, vp, m.id, 3, "BRSH", x + 24,     y + 98, 8, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 4, "DEC",  x + w / 2,  y + 98, 8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 5, "AGE",  x + w - 24, y + 98, 8, Cart.lane(7), nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "BD",  x + 19, jy1, acc)
        rp.drawJack(px, vp, m.id, 1, false, "SD",  x + 47, jy1, Cart.BONE)
        rp.drawJack(px, vp, m.id, 2, false, "QUJ", x + 75, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "CYM", x + 103, jy1, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 0, true,  "MIX", x + 38, jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true,  "AUX", x + 84, jy2, Cart.lane(6))
    }

    // ---- 62. ZAP·1 — Disco Syndrum Analog Pitch-Sweep Drum ----
    private fun drawDrmZap(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(2)
        val cv = rp.session.doc.param(m.id, 5).roundToInt().coerceIn(0, 2)
        val cLabels = arrayOf("CURVE: EXP", "CURVE: LIN", "CURVE: BOUNCE")
        rp.drawBtn(px, vp, m.id, 0, x + 8, y + 17, w - 16, 13, cLabels[cv], true, acc)

        rp.drawDial(px, vp, m.id, 0, "PTCH", x + 24,     y + 54, 9, acc, nowMs)
        rp.drawDial(px, vp, m.id, 1, "SWP",  x + w / 2,  y + 54, 10, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "STIM", x + w - 24, y + 54, 9, acc, nowMs)

        rp.drawDial(px, vp, m.id, 3, "DEC",  x + 34,     y + 106, 8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 4, "SNAP", x + w - 34, y + 106, 8, Cart.BONE, nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "TRG", x + 18, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 1, false, "V/O", x + 44, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 2, false, "SWP", x + 70, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "DEC", x + 96, jy1, Cart.lane(4))
        rp.drawJack(px, vp, m.id, 0, true,  "OUT", x + 36, jy2, acc)
        rp.drawJack(px, vp, m.id, 1, true,  "ENV", x + 78, jy2, Cart.lane(2))
    }

    // ---- 63. CLNG·1 — Industrial Metallic FM Clang & Anvil Perc ----
    private fun drawDrmClng(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(7)
        px.rect(x + 6, y + 16, w - 12, 10, Cart.BAND)
        px.textCenter("3-OP RING CLANG", x + w / 2, y + 18, acc)

        rp.drawDial(px, vp, m.id, 0, "PTCH", x + 23,     y + 48, 8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 1, "MTL",  x + w / 2,  y + 48, 9, Cart.GOLD, nowMs)
        rp.drawDial(px, vp, m.id, 2, "CHOS", x + w - 23, y + 48, 8, Cart.ERROR, nowMs)

        rp.drawDial(px, vp, m.id, 3, "DEC",  x + 23,     y + 98, 8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 4, "GRIT", x + w / 2,  y + 98, 8, Cart.lane(3), nowMs)
        rp.drawDial(px, vp, m.id, 5, "SNAP", x + w - 23, y + 98, 8, Cart.BONE, nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "TRG", x + 18, jy1, Cart.lane(2))
        rp.drawJack(px, vp, m.id, 1, false, "V/O", x + 44, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 2, false, "MTL", x + 70, jy1, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 3, false, "CHS", x + 96, jy1, Cart.ERROR)
        rp.drawJack(px, vp, m.id, 0, true,  "OUT", x + 36, jy2, acc)
        rp.drawJack(px, vp, m.id, 1, true,  "ENV", x + 78, jy2, Cart.lane(2))
    }

    // ---- 64. BONG·2 — Dual West Coast Vactrol Bongo / Timbale ----
    private fun drawDrmBong(rp: RackPainter, px: Px, vp: RackViewport, m: ModuleInstance, x: Int, y: Int, w: Int, h: Int, nowMs: Long) {
        val acc = Cart.lane(0)
        px.rect(x + 6, y + 16, w - 12, 10, Cart.BAND)
        px.textCenter("LO ↔ HI VACTROL", x + w / 2, y + 18, Cart.GOLD)

        rp.drawDial(px, vp, m.id, 0, "LO.P", x + 23,     y + 48, 8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 1, "LO.D", x + w / 2,  y + 48, 8, acc, nowMs)
        rp.drawDial(px, vp, m.id, 4, "FM",   x + w - 23, y + 48, 8, Cart.GOLD, nowMs)

        rp.drawDial(px, vp, m.id, 2, "HI.P", x + 23,     y + 98, 8, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 3, "HI.D", x + w / 2,  y + 98, 8, Cart.lane(6), nowMs)
        rp.drawDial(px, vp, m.id, 5, "VACT", x + w - 23, y + 98, 8, Cart.lane(2), nowMs)

        val jy1 = y + h - 50; val jy2 = y + h - 22
        rp.drawJack(px, vp, m.id, 0, false, "TR1", x + 18, jy1, acc)
        rp.drawJack(px, vp, m.id, 1, false, "TR2", x + 45, jy1, Cart.lane(6))
        rp.drawJack(px, vp, m.id, 2, false, "VO1", x + 73, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 3, false, "VO2", x + 100, jy1, Cart.lane(1))
        rp.drawJack(px, vp, m.id, 0, true,  "MIX", x + 24, jy2, Cart.GOLD)
        rp.drawJack(px, vp, m.id, 1, true,  "LO",  x + w / 2, jy2, acc)
        rp.drawJack(px, vp, m.id, 2, true,  "HI",  x + w - 24, jy2, Cart.lane(6))
    }
}
