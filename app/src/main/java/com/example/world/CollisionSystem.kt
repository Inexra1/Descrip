package com.example.world

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object CollisionSystem {

    /**
     * Resolves a moving circle on XZ plane against all AABB obstacles with smooth wall sliding.
     */
    fun resolveCircleXZ(
        x: Float,
        z: Float,
        radius: Float,
        obstacles: List<Aabb>
    ): Pair<Float, Float> {
        var rx = x
        var rz = z
        for (pass in 0..2) {
            for (b in obstacles) {
                val closestX = rx.coerceIn(b.minX, b.maxX)
                val closestZ = rz.coerceIn(b.minZ, b.maxZ)
                val dx = rx - closestX
                val dz = rz - closestZ
                val distSq = dx * dx + dz * dz
                if (distSq < radius * radius) {
                    if (distSq > 0.00001f) {
                        val dist = sqrt(distSq)
                        val push = radius - dist
                        rx += (dx / dist) * push
                        rz += (dz / dist) * push
                    } else {
                        // Inside box fallback: push to nearest edge
                        val left = abs(rx - b.minX)
                        val right = abs(b.maxX - rx)
                        val back = abs(rz - b.minZ)
                        val front = abs(b.maxZ - rz)
                        val minPen = min(min(left, right), min(back, front))
                        when (minPen) {
                            left -> rx = b.minX - radius
                            right -> rx = b.maxX + radius
                            back -> rz = b.minZ - radius
                            else -> rz = b.maxZ + radius
                        }
                    }
                }
            }
        }
        return rx.coerceIn(-23.5f, 23.5f) to rz.coerceIn(-19.5f, 19.5f)
    }

    /**
     * Returns hit distance along ray (origin + t * dir) against an AABB, or Float.MAX_VALUE on miss.
     */
    fun rayAabbDistance(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        box: Aabb
    ): Float {
        var tMin = 0f
        var tMax = 1000f

        if (abs(dx) < 1e-6f) {
            if (ox < box.minX || ox > box.maxX) return Float.MAX_VALUE
        } else {
            val inv = 1f / dx
            var t1 = (box.minX - ox) * inv
            var t2 = (box.maxX - ox) * inv
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            tMin = max(tMin, t1)
            tMax = min(tMax, t2)
            if (tMin > tMax) return Float.MAX_VALUE
        }

        if (abs(dy) < 1e-6f) {
            if (oy < 0f || oy > box.height) return Float.MAX_VALUE
        } else {
            val inv = 1f / dy
            var t1 = (0f - oy) * inv
            var t2 = (box.height - oy) * inv
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            tMin = max(tMin, t1)
            tMax = min(tMax, t2)
            if (tMin > tMax) return Float.MAX_VALUE
        }

        if (abs(dz) < 1e-6f) {
            if (oz < box.minZ || oz > box.maxZ) return Float.MAX_VALUE
        } else {
            val inv = 1f / dz
            var t1 = (box.minZ - oz) * inv
            var t2 = (box.maxZ - oz) * inv
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            tMin = max(tMin, t1)
            tMax = min(tMax, t2)
            if (tMin > tMax) return Float.MAX_VALUE
        }

        return if (tMin >= 0f) tMin else Float.MAX_VALUE
    }

    /**
     * Checks nearest wall distance along a 3D ray.
     */
    fun nearestWallDistance(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        maxDist: Float,
        obstacles: List<Aabb>
    ): Float {
        var best = maxDist
        for (b in obstacles) {
            val d = rayAabbDistance(ox, oy, oz, dx, dy, dz, b)
            if (d < best) best = d
        }
        return best
    }

    /**
     * Shortest horizontal distance from point (x, z) to an AABB's footprint (0 if inside).
     */
    fun pointToAabbDistanceXZ(x: Float, z: Float, box: Aabb): Float {
        val closestX = x.coerceIn(box.minX, box.maxX)
        val closestZ = z.coerceIn(box.minZ, box.maxZ)
        val dx = x - closestX
        val dz = z - closestZ
        return sqrt(dx * dx + dz * dz)
    }

    /**
     * Returns true if no solid obstacle in [obstacles] blocks the segment between two 3D points.
     */
    fun hasLineOfSight(
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        obstacles: List<Aabb>
    ): Boolean {
        val dx = x2 - x1
        val dy = y2 - y1
        val dz = z2 - z1
        val dist = sqrt(dx * dx + dy * dy + dz * dz)
        if (dist < 0.05f) return true
        val inv = 1f / dist
        val hitDist = nearestWallDistance(x1, y1, z1, dx * inv, dy * inv, dz * inv, dist, obstacles)
        return hitDist >= dist - 0.12f
    }

    /**
     * Returns hit distance against an upright cylinder (enemy or boss), or Float.MAX_VALUE on miss.
     * Properly handles point-blank shots where the ray origin lies inside the cylinder.
     */
    fun rayCylinderDistance(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        cx: Float, cz: Float,
        radius: Float, height: Float
    ): Float {
        val rx = ox - cx
        val rz = oz - cz
        val a = dx * dx + dz * dz
        if (a < 1e-6f) {
            return if (rx * rx + rz * rz <= radius * radius && oy in -0.2f..(height + 0.25f)) 0f else Float.MAX_VALUE
        }
        val b = 2f * (rx * dx + rz * dz)
        val c = rx * rx + rz * rz - radius * radius
        val disc = b * b - 4f * a * c
        if (disc < 0f) return Float.MAX_VALUE
        val sqrtD = sqrt(disc)
        val t1 = (-b - sqrtD) / (2f * a)
        val t2 = (-b + sqrtD) / (2f * a)
        val t = when {
            t1 >= 0f -> t1
            t2 >= 0f -> 0f // Point-blank: ray starts inside target cylinder
            else -> return Float.MAX_VALUE
        }
        val hitY = oy + dy * t
        return if (hitY in -0.2f..(height + 0.25f)) t else Float.MAX_VALUE
    }
}
