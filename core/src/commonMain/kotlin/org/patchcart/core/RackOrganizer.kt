package org.patchcart.core

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Deterministic sub-millisecond Eurorack layout optimizer (`ORGN`):
 * reorders modules within the active skiff's rows to minimize total cable length,
 * horizontal crossings, and cross-row diagonal slashes while preserving natural
 * left-to-right signal flow (SEQ/CLK -> CV -> OSC/VOX/DRUM -> FILTER -> ENV/MOD -> FX -> MIX/OUT).
 */
object RackOrganizer {

    data class OrganizeResult(
        val changed: Boolean,
        val beforeWirePx: Int,
        val afterWirePx: Int,
        val beforeCrossings: Int,
        val afterCrossings: Int,
        val newRows: List<List<Int>>,
    )

    private data class Edge(val fromIdx: Int, val toIdx: Int)

    private fun signalFlowRank(kind: ModuleKind): Int = when {
        kind == ModuleKind.OUT_MASTER -> 70
        kind == ModuleKind.REC_WAV -> 68
        kind == ModuleKind.PLAY_DSK4 -> 66
        kind == ModuleKind.MIX_4 || kind == ModuleKind.MOD_CP3 -> 62
        kind == ModuleKind.BUS_6 -> 60
        kind.category == ModuleCategory.SEQ -> 10
        kind == ModuleKind.KEYS_PAD || kind == ModuleKind.JOY_AXIS || kind == ModuleKind.PLAY_ESP1 -> 12
        kind.category == ModuleCategory.CV -> 20
        kind.category == ModuleCategory.OSC -> 30
        kind.category == ModuleCategory.VOX || kind.category == ModuleCategory.DRUM -> 32
        kind.category == ModuleCategory.FILTER -> 40
        kind.category == ModuleCategory.ENV -> 44
        kind.category == ModuleCategory.MOD -> 48
        kind.category == ModuleCategory.FX -> 54
        else -> 58
    }

    fun computeOptimalLayout(doc: PatchDocument, caseIndex: Int): OrganizeResult {
        val c = doc.cases.getOrNull(caseIndex)
            ?: return OrganizeResult(false, 0, 0, 0, 0, emptyList())

        val origRows = c.rows.map { it.moduleIds.toList() }
        val nonEmptyRowIndices = origRows.indices.filter { origRows[it].isNotEmpty() }
        val allIds = origRows.flatten()
        val n = allIds.size
        if (n < 2 || nonEmptyRowIndices.isEmpty()) {
            return OrganizeResult(false, 0, 0, 0, 0, origRows)
        }

        val numRows = nonEmptyRowIndices.size
        val idToIdx = HashMap<Int, Int>(n * 2)
        val widths = IntArray(n)
        val ranks = IntArray(n)
        for (i in 0 until n) {
            val id = allIds[i]
            idToIdx[id] = i
            val m = doc.moduleById(id)
            widths[i] = (m?.displayWidthPx() ?: 96) + RackPainter.MOD_GAP
            ranks[i] = if (m != null) signalFlowRank(m.kind) else 50
        }

        val edgesList = ArrayList<Edge>(doc.cables.size)
        for (cb in doc.cables) {
            val u = idToIdx[cb.fromModule] ?: continue
            val v = idToIdx[cb.toModule] ?: continue
            if (u != v) edgesList += Edge(u, v)
        }
        val edges = edgesList.toTypedArray()

        // Scratch coordinate arrays reused across every candidate evaluation (zero hot allocations!)
        val posX = FloatArray(n)
        val posRow = IntArray(n)
        val rowWidths = FloatArray(numRows)
        val rowSpan = (RackPainter.ROW_HEIGHT_3U + RackPainter.ROW_GAP).toFloat()
        val totalWidth = widths.sum().toFloat()
        val targetRowW = totalWidth / numRows.toFloat()

        fun computeCoords(rows: Array<IntArray>) {
            for (r in 0 until numRows) {
                var x = 0f
                val row = rows[r]
                for (k in row.indices) {
                    val idx = row[k]
                    val w = widths[idx].toFloat()
                    posX[idx] = x + w * 0.5f
                    posRow[idx] = r
                    x += w
                }
                rowWidths[r] = x
            }
        }

        fun wirePxAndCrossings(rows: Array<IntArray>): Pair<Int, Int> {
            computeCoords(rows)
            var wire = 0.0
            var crossings = 0
            for (e in edges) {
                val dx = (posX[e.toIdx] - posX[e.fromIdx]).toDouble()
                val dy = ((posRow[e.toIdx] - posRow[e.fromIdx]) * rowSpan).toDouble()
                wire += hypot(dx, dy)
            }
            for (i in edges.indices) {
                val e1 = edges[i]
                val r1 = posRow[e1.fromIdx]
                if (r1 != posRow[e1.toIdx]) continue
                val a1 = minOf(posX[e1.fromIdx], posX[e1.toIdx])
                val a2 = maxOf(posX[e1.fromIdx], posX[e1.toIdx])
                for (j in (i + 1) until edges.size) {
                    val e2 = edges[j]
                    if (posRow[e2.fromIdx] != r1 || posRow[e2.toIdx] != r1) continue
                    val b1 = minOf(posX[e2.fromIdx], posX[e2.toIdx])
                    val b2 = maxOf(posX[e2.fromIdx], posX[e2.toIdx])
                    if ((a1 < b1 && b1 < a2 && a2 < b2) || (b1 < a1 && a1 < b2 && b2 < a2)) {
                        crossings++
                    }
                }
            }
            return wire.roundToInt() to crossings
        }

        fun objective(rows: Array<IntArray>): Double {
            computeCoords(rows)
            var cost = 0.0

            // 1. Cable Euclidean length + left-to-right flow + cross-row vertical alignment
            for (e in edges) {
                val x1 = posX[e.fromIdx]
                val x2 = posX[e.toIdx]
                val r1 = posRow[e.fromIdx]
                val r2 = posRow[e.toIdx]
                val dx = (x2 - x1).toDouble()
                val dy = ((r2 - r1) * rowSpan).toDouble()
                cost += hypot(dx, dy)
                if (r1 == r2 && dx < 0.0) {
                    cost += abs(dx) * 0.16 // prefer left -> right signal flow
                } else if (r1 != r2) {
                    cost += abs(dx) * 0.35 // prefer vertical alignment across rows
                    if (r1 > r2) cost += abs(dy) * 0.12 // prefer top -> bottom flow
                }
            }

            // 2. Same-row cable crossing penalty (nested arcs beat spaghetti crossings)
            for (i in edges.indices) {
                val e1 = edges[i]
                val r1 = posRow[e1.fromIdx]
                if (r1 != posRow[e1.toIdx]) continue
                val a1 = minOf(posX[e1.fromIdx], posX[e1.toIdx])
                val a2 = maxOf(posX[e1.fromIdx], posX[e1.toIdx])
                for (j in (i + 1) until edges.size) {
                    val e2 = edges[j]
                    if (posRow[e2.fromIdx] != r1 || posRow[e2.toIdx] != r1) continue
                    val b1 = minOf(posX[e2.fromIdx], posX[e2.toIdx])
                    val b2 = maxOf(posX[e2.fromIdx], posX[e2.toIdx])
                    if ((a1 < b1 && b1 < a2 && a2 < b2) || (b1 < a1 && a1 < b2 && b2 < a2)) {
                        cost += 38.0
                    }
                }
            }

            // 3. Row width balance across active rows
            if (numRows > 1) {
                for (r in 0 until numRows) {
                    val diff = rowWidths[r] - targetRowW
                    cost += (diff * diff) / (targetRowW + 120.0) * 0.24
                }
            }

            // 4. Gentle Eurorack signal-flow rank order tie-breaker (also sorts unpatched modules cleanly!)
            val flowWeight = if (edges.isEmpty()) 2.0 else 0.10
            for (r in 0 until numRows) {
                val row = rows[r]
                val rw = rowWidths[r].coerceAtLeast(1f)
                for (k in row.indices) {
                    val idx = row[k]
                    val normPos = (posX[idx] / rw).toDouble() // 0..1 across row
                    val idealPos = ((ranks[idx] - 10).coerceIn(0, 60)) / 60.0
                    cost += abs(normPos - idealPos) * 40.0 * flowWeight
                }
            }
            return cost
        }

        fun cloneRows(rows: Array<IntArray>): Array<IntArray> = Array(rows.size) { rows[it].copyOf() }

        fun insertAt(arr: IntArray, pos: Int, value: Int): IntArray {
            val out = IntArray(arr.size + 1)
            for (i in 0 until pos) out[i] = arr[i]
            out[pos] = value
            for (i in pos until arr.size) out[i + 1] = arr[i]
            return out
        }

        fun removeAt(arr: IntArray, pos: Int): IntArray {
            val out = IntArray(arr.size - 1)
            for (i in 0 until pos) out[i] = arr[i]
            for (i in (pos + 1) until arr.size) out[i - 1] = arr[i]
            return out
        }

        fun optimizeLocal(startRows: Array<IntArray>): Pair<Array<IntArray>, Double> {
            var cur = cloneRows(startRows)
            var bestCost = objective(cur)
            val maxPasses = if (n <= 24) 10 else 4

            for (pass in 0 until maxPasses) {
                var improved = false

                // A. Pairwise swaps (same-row AND cross-row)
                for (r1 in 0 until numRows) {
                    val row1 = cur[r1]
                    for (i1 in row1.indices) {
                        for (r2 in r1 until numRows) {
                            val row2 = cur[r2]
                            val start2 = if (r1 == r2) i1 + 1 else 0
                            for (i2 in start2 until row2.size) {
                                val a = row1[i1]
                                val b = row2[i2]
                                row1[i1] = b
                                row2[i2] = a
                                val candCost = objective(cur)
                                if (candCost + 0.5 < bestCost) {
                                    bestCost = candCost
                                    improved = true
                                } else {
                                    row1[i1] = a
                                    row2[i2] = b
                                }
                            }
                        }
                    }
                }

                // B. Single-module re-insertions (within row AND across rows)
                var r1 = 0
                while (r1 < numRows) {
                    var i1 = 0
                    while (i1 < cur[r1].size) {
                        val modIdx = cur[r1][i1]
                        val srcCanLose = cur[r1].size > 1
                        var bestMoveCost = bestCost
                        var bestR2 = -1
                        var bestPos = -1

                        val shrunk = removeAt(cur[r1], i1)
                        val oldSrc = cur[r1]
                        cur[r1] = shrunk

                        for (r2 in 0 until numRows) {
                            if (r2 != r1 && !srcCanLose) continue
                            val oldDst = cur[r2]
                            for (pos in 0..oldDst.size) {
                                if (r2 == r1 && pos == i1) continue
                                cur[r2] = insertAt(oldDst, pos, modIdx)
                                val candCost = objective(cur)
                                if (candCost + 0.5 < bestMoveCost) {
                                    bestMoveCost = candCost
                                    bestR2 = r2
                                    bestPos = pos
                                }
                            }
                            cur[r2] = oldDst
                        }

                        if (bestR2 >= 0) {
                            cur[bestR2] = insertAt(cur[bestR2], bestPos, modIdx)
                            bestCost = bestMoveCost
                            improved = true
                            // Don't increment i1 when element shifted out of cur[r1]
                            if (bestR2 == r1) i1++
                        } else {
                            cur[r1] = oldSrc
                            i1++
                        }
                    }
                    r1++
                }

                if (!improved) break
            }
            return cur to bestCost
        }

        // Candidate 1: Start from current layout
        val currentCompact = Array(numRows) { ri ->
            val src = origRows[nonEmptyRowIndices[ri]]
            IntArray(src.size) { k -> idToIdx[src[k]]!! }
        }
        val (beforeWire, beforeCross) = wirePxAndCrossings(currentCompact)
        val origCost = objective(currentCompact)
        val (optFromCur, costFromCur) = optimizeLocal(currentCompact)

        // Candidate 2: Signal-flow + barycenter sorted balanced initialization
        val order = (0 until n).sortedWith(compareBy<Int>({ ranks[it] }, { allIds[it] })).toIntArray()
        val seededRows = Array(numRows) { ArrayList<Int>() }
        var curR = 0
        var accW = 0f
        for (idx in order) {
            if (curR < numRows - 1 && seededRows[curR].isNotEmpty() && accW + widths[idx] * 0.5f > targetRowW) {
                curR++
                accW = 0f
            }
            seededRows[curR] += idx
            accW += widths[idx]
        }
        // Ensure no row is empty if n >= numRows
        for (r in 0 until numRows) {
            if (seededRows[r].isEmpty()) {
                val donor = (0 until numRows).maxByOrNull { seededRows[it].size } ?: 0
                if (seededRows[donor].size > 1) {
                    seededRows[r] += seededRows[donor].removeAt(seededRows[donor].lastIndex)
                }
            }
        }
        val seededCompact = Array(numRows) { r -> seededRows[r].toIntArray() }
        val (optFromSeed, costFromSeed) = optimizeLocal(seededCompact)

        val winner = if (costFromSeed + 0.5 < costFromCur) optFromSeed else optFromCur
        val winCost = minOf(costFromSeed, costFromCur)
        val finalCompact = if (winCost + 0.5 < origCost) winner else currentCompact
        val (afterWire, afterCross) = wirePxAndCrossings(finalCompact)

        val outRows = MutableList(origRows.size) { emptyList<Int>() }
        for (ri in 0 until numRows) {
            outRows[nonEmptyRowIndices[ri]] = finalCompact[ri].map { allIds[it] }
        }
        val changed = outRows != origRows
        return OrganizeResult(
            changed = changed,
            beforeWirePx = beforeWire,
            afterWirePx = afterWire,
            beforeCrossings = beforeCross,
            afterCrossings = afterCross,
            newRows = outRows,
        )
    }
}
