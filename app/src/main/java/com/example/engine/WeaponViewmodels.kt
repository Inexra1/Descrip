package com.example.engine

import android.opengl.GLES20
import android.opengl.Matrix
import com.example.simulation.RenderFrame
import kotlin.math.sin

/**
 * Multi-part procedural 3D first-person weapon viewmodels for all 6 Zombie Siege weapons.
 * All animation terms (recoilKick, reloadDip, walkBob, simTime) are driven solely by RenderFrame,
 * guaranteeing a 100% freeze when the simulation is paused.
 */
object WeaponViewmodels {

    fun draw(
        f: RenderFrame,
        projMatrix: FloatArray,
        viewMatrix: FloatArray,
        vpMatrix: FloatArray,
        modelMatrix: FloatArray,
        mvpMatrix: FloatArray,
        drawCube: (Int, Float, Float, Float, Float, Float) -> Unit
    ) {
        GLES20.glClear(GLES20.GL_DEPTH_BUFFER_BIT)
        Matrix.setIdentityM(viewMatrix, 0)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        val ads = f.adsBlend.coerceIn(0f, 1f)
        // Full sniper scope overlay hides the physical rifle body when fully zoomed in
        if (f.activeWeaponId == "ax50" && ads > 0.72f) {
            return
        }

        val kickZ = f.recoilKick * (1f - ads * 0.35f) * when (f.activeWeaponId) {
            "ax50", "xr9" -> 0.19f
            "m870" -> 0.17f
            else -> 0.11f
        }
        val kickPitch = f.recoilKick * (1f - ads * 0.4f) * when (f.activeWeaponId) {
            "ax50" -> 12f
            "m870" -> 11f
            "xr9" -> 8.5f
            else -> 6.5f
        }
        val dropY = f.reloadDip * 0.28f + f.swapDip * 0.34f
        val rollZ = f.reloadDip * -16f + f.swapDip * -24f - f.meleeSwing * 28f
        val shoveX = -f.meleeSwing * 0.22f
        val shoveY = f.meleeSwing * 0.05f
        val shoveZ = -f.meleeSwing * 0.24f
        val swayScale = 1f - ads * 0.80f
        val swayX = f.walkBob * 0.65f * swayScale
        val swayY = kotlin.math.abs(f.walkBob) * 0.45f * swayScale

        val adsY = when (f.activeWeaponId) {
            "p226" -> -0.095f
            "p90" -> -0.115f
            "m870" -> -0.095f
            "xr9" -> -0.085f
            else -> -0.105f
        }
        val baseX = 0.34f * (1f - ads) + swayX + shoveX
        val baseY = -0.27f + (adsY - (-0.27f)) * ads - dropY - swayY + shoveY
        val baseZ = -0.58f + ads * 0.11f + kickZ + shoveZ
        val yawTilt = -4f * (1f - ads) + f.meleeSwing * 32f

        val ocBoost = if (f.isOvercharged) 0.22f else if (f.isMagOverclocked) 0.11f else 0f
        val metalR = (f.weaponColorR + ocBoost * 0.85f).coerceAtMost(1f)
        val metalG = (f.weaponColorG + ocBoost * 0.92f).coerceAtMost(1f)
        val metalB = (f.weaponColorB + ocBoost * 0.45f).coerceAtMost(1f)

        fun part(
            ox: Float, oy: Float, oz: Float,
            sx: Float, sy: Float, sz: Float,
            r: Float, g: Float, b: Float,
            emissive: Float = 0.16f,
            alpha: Float = 1f
        ) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, baseX, baseY, baseZ)
            Matrix.rotateM(modelMatrix, 0, kickPitch, 1f, 0f, 0f)
            Matrix.rotateM(modelMatrix, 0, yawTilt, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, rollZ, 0f, 0f, 1f)
            Matrix.translateM(modelMatrix, 0, ox, oy, oz)
            Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
            Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
            val finalEm = (emissive + if (f.isOvercharged) 0.18f else if (f.isMagOverclocked) 0.08f else 0f).coerceAtMost(1f)
            drawCube(0, r, g, b, alpha, finalEm)
        }

        val muzzleZ: Float
        val flashColor: Triple<Float, Float, Float>

        when (f.activeWeaponId) {
            "p226" -> {
                // Compact suppressed sidearm
                part(0f, -0.02f, 0.04f, 0.065f, 0.06f, 0.26f, metalR * 0.85f, metalG * 0.85f, metalB * 0.85f)
                part(0f, 0.025f, 0.03f, 0.058f, 0.045f, 0.25f, 0.28f, 0.31f, 0.34f, 0.22f) // Slide
                part(0f, -0.08f, 0.12f, 0.05f, 0.12f, 0.075f, 0.14f, 0.16f, 0.18f) // Grip
                part(0f, 0.015f, -0.18f, 0.042f, 0.042f, 0.22f, 0.18f, 0.20f, 0.22f) // Suppressor
                part(0f, 0.055f, -0.06f, 0.016f, 0.016f, 0.02f, 0.63f, 0.82f, 0.67f, 1f) // Front night sight
                part(0f, 0.055f, 0.12f, 0.034f, 0.016f, 0.02f, 0.63f, 0.82f, 0.67f, 0.9f) // Rear sight
                muzzleZ = -0.34f
                flashColor = Triple(1f, 0.78f, 0.35f)
            }

            "p90" -> {
                // Bullpup polymer SMG with top horizontal magazine
                part(0f, -0.02f, 0.04f, 0.095f, 0.115f, 0.44f, 0.22f, 0.26f, 0.25f) // Polymer frame
                part(0f, 0.048f, -0.02f, 0.072f, 0.035f, 0.34f, 0.32f, 0.42f, 0.37f, 0.25f) // Top mag
                part(0f, 0.088f, -0.09f, 0.044f, 0.044f, 0.11f, 0.16f, 0.18f, 0.20f) // Optic bridge
                part(0f, 0.088f, -0.11f, 0.026f, 0.024f, 0.02f, 0.35f, 0.92f, 0.62f, 0.95f) // Reflex glass
                part(0f, 0.005f, -0.22f, 0.035f, 0.035f, 0.14f, 0.32f, 0.35f, 0.38f) // Stub barrel
                part(0f, -0.09f, 0.08f, 0.05f, 0.08f, 0.18f, 0.14f, 0.16f, 0.18f) // Thumbhole lower
                muzzleZ = -0.34f
                flashColor = Triple(0.95f, 0.85f, 0.4f)
            }

            "m870" -> {
                // Heavy tactical breacher shotgun with pump & heat shield
                part(0f, 0.0f, 0.06f, 0.09f, 0.095f, 0.34f, 0.25f, 0.27f, 0.30f) // Receiver
                part(0f, 0.025f, -0.26f, 0.052f, 0.052f, 0.42f, 0.30f, 0.33f, 0.36f) // Barrel
                part(0f, 0.048f, -0.22f, 0.064f, 0.022f, 0.30f, 0.45f, 0.34f, 0.22f) // Heat shield
                part(0f, -0.032f, -0.24f, 0.042f, 0.042f, 0.36f, 0.20f, 0.22f, 0.25f) // Tube mag
                val pumpOffset = f.recoilKick * 0.09f
                part(0f, -0.04f, -0.18f + pumpOffset, 0.072f, 0.06f, 0.18f, 0.52f, 0.36f, 0.21f) // Pump grip
                part(-0.052f, 0.0f, 0.04f, 0.018f, 0.05f, 0.14f, 0.72f, 0.18f, 0.15f, 0.35f) // Side shell rack
                part(0f, 0.06f, 0.02f, 0.03f, 0.018f, 0.12f, 0.95f, 0.62f, 0.22f, 0.85f) // Breacher bead rail
                muzzleZ = -0.52f
                flashColor = Triple(1.0f, 0.62f, 0.22f)
            }

            "ax50" -> {
                // Heavy anti-materiel sniper rifle with long scope & muzzle brake
                part(0f, 0.0f, 0.04f, 0.095f, 0.105f, 0.38f, metalR, metalG, metalB) // Heavy chassis
                part(0f, 0.018f, -0.34f, 0.046f, 0.046f, 0.52f, 0.26f, 0.29f, 0.31f) // Fluted barrel
                part(0f, 0.018f, -0.62f, 0.078f, 0.058f, 0.09f, 0.18f, 0.20f, 0.22f) // Muzzle brake
                part(0f, -0.09f, -0.06f, 0.062f, 0.11f, 0.12f, 0.16f, 0.18f, 0.20f) // Box mag
                // Scope mount + long optic tube + glowing lens ring
                part(0f, 0.072f, 0.01f, 0.044f, 0.044f, 0.22f, 0.16f, 0.18f, 0.20f)
                part(0f, 0.112f, -0.04f, 0.062f, 0.062f, 0.34f, 0.24f, 0.27f, 0.29f)
                part(0f, 0.112f, -0.21f, 0.052f, 0.052f, 0.018f, 0.85f, 0.55f, 0.18f, 0.95f)
                muzzleZ = -0.69f
                flashColor = Triple(1.0f, 0.72f, 0.28f)
            }

            "xr9" -> {
                // Prototype mag-coil railgun with glowing twin rails
                val pulse = 0.78f + 0.22f * sin(f.simTime * 9f)
                part(0f, -0.01f, 0.08f, 0.11f, 0.12f, 0.36f, 0.22f, 0.28f, 0.32f) // Main body
                part(-0.042f, 0.01f, -0.28f, 0.028f, 0.058f, 0.48f, 0.36f, 0.46f, 0.50f) // Left rail
                part(0.042f, 0.01f, -0.28f, 0.028f, 0.058f, 0.48f, 0.36f, 0.46f, 0.50f) // Right rail
                // Glowing accelerator arc core between rails
                part(0f, 0.01f, -0.27f, 0.032f, 0.026f, 0.44f, 0.22f * pulse, 0.92f * pulse, 0.98f * pulse, 1f)
                // Side cooling fins
                part(0f, 0.07f, -0.06f, 0.135f, 0.026f, 0.08f, 0.18f, 0.22f, 0.26f)
                part(0f, 0.07f, -0.18f, 0.135f, 0.026f, 0.08f, 0.18f, 0.22f, 0.26f)
                part(0f, -0.085f, -0.04f, 0.08f, 0.06f, 0.18f, 0.18f, 0.85f, 0.92f, 0.85f) // Battery cell
                muzzleZ = -0.58f
                flashColor = Triple(0.28f, 0.95f, 1.0f)
            }

            else -> {
                // MK-18 Carbine (default) — crisp tactical rifle
                part(0f, 0.0f, 0.04f, 0.088f, 0.095f, 0.34f, metalR, metalG, metalB) // Upper receiver
                part(0f, -0.005f, -0.22f, 0.074f, 0.072f, 0.26f, 0.22f, 0.25f, 0.28f) // Rail handguard
                part(0f, 0.008f, -0.40f, 0.034f, 0.034f, 0.18f, 0.18f, 0.20f, 0.22f) // Barrel
                part(0f, 0.008f, -0.50f, 0.048f, 0.048f, 0.06f, 0.14f, 0.16f, 0.18f) // Flash hider
                part(0f, -0.11f, -0.02f, 0.048f, 0.14f, 0.09f, 0.16f, 0.18f, 0.20f) // Curved mag
                // Holographic optic housing + reticle glass
                part(0f, 0.072f, 0.01f, 0.058f, 0.048f, 0.095f, 0.16f, 0.18f, 0.20f)
                part(0f, 0.072f, 0.01f, 0.042f, 0.032f, 0.02f, 0.63f, 0.85f, 0.67f, 0.85f, 0.55f)
                // Glowing tactical side laser / status strip
                part(0.048f, 0.01f, -0.18f, 0.014f, 0.016f, 0.16f, 0.92f, 0.58f, 0.18f, 0.95f)
                muzzleZ = -0.56f
                flashColor = Triple(1.0f, 0.76f, 0.30f)
            }
        }

        // Non-graphic muzzle energy flash burst
        if (f.muzzleFlash > 0.05f) {
            val s = 0.075f + f.muzzleFlash * 0.14f
            part(0f, 0.01f, muzzleZ, s, s, s * 1.45f, flashColor.first, flashColor.second, flashColor.third, 1f, f.muzzleFlash * 0.92f)
            part(0f, 0.01f, muzzleZ, s * 1.9f, s * 0.3f, s * 0.3f, 1f, 0.95f, 0.85f, 1f, f.muzzleFlash * 0.7f)
            part(0f, 0.01f, muzzleZ, s * 0.3f, s * 1.9f, s * 0.3f, 1f, 0.95f, 0.85f, 1f, f.muzzleFlash * 0.7f)
        }
    }
}
