package com.example.world

import kotlin.math.floor
import kotlin.math.sqrt

/**
 * Lightweight 2D BFS flow-field grid pathfinder over Sector-04 (-24..24 x -20..20).
 * Routes enemies smoothly around walls, pillars, crates, and closed blast doors.
 * Rebuilt only when the player changes grid cell or a blast door opens/closes.
 */
class NavigationGrid(
    private val minX: Float = -24f,
    private val maxX: Float = 24f,
    private val minZ: Float = -20f,
    private val maxZ: Float = 20f,
    private val cellSize: Float = 1.25f
) {
    private val cols = ((maxX - minX) / cellSize).toInt().coerceAtLeast(1)
    private val rows = ((maxZ - minZ) / cellSize).toInt().coerceAtLeast(1)
    private val blocked = BooleanArray(cols * rows)
    private val distField = IntArray(cols * rows) { Int.MAX_VALUE }
    private val queue = IntArray(cols * rows)

    private var lastTargetCell = -1
    private var lastDoorMask = -1

    private fun toCol(x: Float): Int = floor((x - minX) / cellSize).toInt().coerceIn(0, cols - 1)
    private fun toRow(z: Float): Int = floor((z - minZ) / cellSize).toInt().coerceIn(0, rows - 1)
    private fun idx(c: Int, r: Int): Int = r * cols + c

    fun updateFlowField(
        targetX: Float,
        targetZ: Float,
        solidObstacles: List<Aabb>,
        doorStateHash: Int
    ) {
        val tc = toCol(targetX)
        val tr = toRow(targetZ)
        val tIdx = idx(tc, tr)

        // Rebuild obstacle mask when doors change
        if (doorStateHash != lastDoorMask) {
            lastDoorMask = doorStateHash
            lastTargetCell = -1
            val pad = 0.42f
            for (r in 0 until rows) {
                val cz = minZ + (r + 0.5f) * cellSize
                for (c in 0 until cols) {
                    val cx = minX + (c + 0.5f) * cellSize
                    var isBlk = false
                    for (b in solidObstacles) {
                        if (cx in (b.minX - pad)..(b.maxX + pad) && cz in (b.minZ - pad)..(b.maxZ + pad)) {
                            isBlk = true
                            break
                        }
                    }
                    blocked[idx(c, r)] = isBlk
                }
            }
        }

        // Only rerun BFS when player moves to a different cell
        if (tIdx == lastTargetCell) return
        lastTargetCell = tIdx

        distField.fill(Int.MAX_VALUE)
        var head = 0
        var tail = 0
        distField[tIdx] = 0
        queue[tail++] = tIdx

        val dCols = intArrayOf(1, -1, 0, 0)
        val dRows = intArrayOf(0, 0, 1, -1)

        while (head < tail) {
            val cur = queue[head++]
            val cc = cur % cols
            val cr = cur / cols
            val nextDist = distField[cur] + 1
            for (i in 0 until 4) {
                val nc = cc + dCols[i]
                val nr = cr + dRows[i]
                if (nc in 0 until cols && nr in 0 until rows) {
                    val nIdx = idx(nc, nr)
                    if (!blocked[nIdx] && distField[nIdx] > nextDist) {
                        distField[nIdx] = nextDist
                        queue[tail++] = nIdx
                    }
                }
            }
        }
    }

    /** True when the flow field has a finite BFS distance for the cell containing (x, z). */
    fun isReachable(x: Float, z: Float): Boolean =
        distField[idx(toCol(x), toRow(z))] != Int.MAX_VALUE

    /**
     * Returns a normalized XZ direction vector leading around obstacles toward the target.
     * Falls back to direct line when already adjacent or unreachable behind a locked door.
     */
    fun getSteeringDirection(fromX: Float, fromZ: Float, targetX: Float, targetZ: Float): Pair<Float, Float> {
        val c = toCol(fromX)
        val r = toRow(fromZ)
        val curDist = distField[idx(c, r)]

        if (curDist > 0 && curDist < Int.MAX_VALUE) {
            var bestDist = curDist
            var bestC = c
            var bestR = r
            for (dr in -1..1) {
                for (dc in -1..1) {
                    if (dc == 0 && dr == 0) continue
                    val nc = c + dc
                    val nr = r + dr
                    if (nc !in 0 until cols || nr !in 0 until rows) continue
                    // Prevent diagonal corner clipping through walls
                    if (dc != 0 && dr != 0) {
                        if (blocked[idx(c + dc, r)] || blocked[idx(c, r + dr)]) continue
                    }
                    val nd = distField[idx(nc, nr)]
                    if (nd < bestDist) {
                        bestDist = nd
                        bestC = nc
                        bestR = nr
                    }
                }
            }
            if (bestC != c || bestR != r) {
                val wx = minX + (bestC + 0.5f) * cellSize
                val wz = minZ + (bestR + 0.5f) * cellSize
                val dx = wx - fromX
                val dz = wz - fromZ
                val len = sqrt(dx * dx + dz * dz).coerceAtLeast(0.001f)
                return (dx / len) to (dz / len)
            }
        } else if (curDist == Int.MAX_VALUE) {
            // Entity got shoved inside a wall-padding cell: step out to nearest reachable open cell
            var bestScore = Float.MAX_VALUE
            var bestDist = Int.MAX_VALUE
            var bestC = c
            var bestR = r
            for (dr in -1..1) {
                for (dc in -1..1) {
                    if (dc == 0 && dr == 0) continue
                    val nc = c + dc
                    val nr = r + dr
                    if (nc !in 0 until cols || nr !in 0 until rows) continue
                    val nd = distField[idx(nc, nr)]
                    if (nd >= Int.MAX_VALUE) continue
                    val wx = minX + (nc + 0.5f) * cellSize
                    val wz = minZ + (nr + 0.5f) * cellSize
                    val ddx = wx - fromX
                    val ddz = wz - fromZ
                    val dSq = ddx * ddx + ddz * ddz
                    if (dSq < bestScore - 0.01f || (kotlin.math.abs(dSq - bestScore) <= 0.01f && nd < bestDist)) {
                        bestScore = dSq
                        bestDist = nd
                        bestC = nc
                        bestR = nr
                    }
                }
            }
            if (bestDist < Int.MAX_VALUE) {
                val wx = minX + (bestC + 0.5f) * cellSize
                val wz = minZ + (bestR + 0.5f) * cellSize
                val dx = wx - fromX
                val dz = wz - fromZ
                val len = sqrt(dx * dx + dz * dz).coerceAtLeast(0.001f)
                return (dx / len) to (dz / len)
            }
        }

        // Direct fallback (e.g. same cell or locked room awaiting breach)
        val dx = targetX - fromX
        val dz = targetZ - fromZ
        val len = sqrt(dx * dx + dz * dz).coerceAtLeast(0.001f)
        return (dx / len) to (dz / len)
    }
}
