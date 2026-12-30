package com.example.simulation

import com.example.data.BossType
import com.example.data.EnemyType
import com.example.world.Aabb

data class RenderEnemy(
    val x: Float,
    val z: Float,
    val yaw: Float,
    val type: EnemyType,
    val hpFraction: Float,
    val hitFlash: Float,
    val animPhase: Float,
    val stunned: Boolean
)

data class RenderBoss(
    val x: Float,
    val z: Float,
    val yaw: Float,
    val type: BossType,
    val hpFraction: Float,
    val hitFlash: Float,
    val animPhase: Float,
    val telegraphing: Boolean,
    val telegraphProgress: Float = 0f,
    val pendingAbility: Int = 0,
    val telegraphTargetX: Float = x,
    val telegraphTargetZ: Float = z,
    val charging: Boolean,
    val chargeDirX: Float,
    val chargeDirZ: Float,
    val phase: Int
)

data class RenderHazard(
    val x: Float,
    val z: Float,
    val radius: Float,
    val kind: Int, // 0=toxic, 1=seismic ring, 2=sonic ring, 3=electric trap, 4=cryo-plasma blast
    val lifeFraction: Float
)

data class RenderBarrel(
    val x: Float,
    val z: Float,
    val hpFraction: Float,
    val hitFlash: Float
)

data class RenderDefense(
    val x: Float,
    val z: Float,
    val yaw: Float,
    val kind: Int, // 0=turret, 1=drone, 2=ammo_station
    val bob: Float,
    val ammoFraction: Float = 1f
)

data class RenderGrenade(
    val x: Float,
    val y: Float,
    val z: Float,
    val spin: Float,
    val lifeFraction: Float
)

data class RenderTracer(
    val x1: Float, val y1: Float, val z1: Float,
    val x2: Float, val y2: Float, val z2: Float,
    val colorR: Float, val colorG: Float, val colorB: Float,
    val alpha: Float,
    val width: Float = 0.05f
)

data class RenderParticle(
    val x: Float, val y: Float, val z: Float,
    val size: Float,
    val r: Float, val g: Float, val b: Float,
    val alpha: Float
)

data class RenderLoot(
    val x: Float,
    val z: Float,
    val kind: Int, // 0=credits, 1=ammo, 2=medkit
    val bob: Float
)

data class RenderObjective(
    val x: Float,
    val z: Float,
    val completed: Boolean,
    val progress: Float
)

data class RenderDoor(
    val box: Aabb,
    val isOpen: Boolean
)

data class RenderBarricade(
    val box: Aabb,
    val hpFraction: Float
)

data class RenderFrame(
    val camX: Float = 0f,
    val camY: Float = 1.65f,
    val camZ: Float = 0f,
    val yaw: Float = 0f,
    val pitch: Float = 0f,
    val fovDeg: Float = 74f,
    val fogEnd: Float = 34f,
    val simTime: Float = 0f,
    val isHorde: Boolean = false,
    val isBoss: Boolean = false,
    val isPaused: Boolean = false,
    val recoilKick: Float = 0f,
    val reloadDip: Float = 0f,
    val swapDip: Float = 0f,
    val meleeSwing: Float = 0f,
    val muzzleFlash: Float = 0f,
    val adsBlend: Float = 0f,
    val screenShake: Float = 0f,
    val isOvercharged: Boolean = false,
    val isMagOverclocked: Boolean = false,
    val activeWeaponId: String = "mk18",
    val weaponColorR: Float = 0.36f,
    val weaponColorG: Float = 0.42f,
    val weaponColorB: Float = 0.46f,
    val walkBob: Float = 0f,
    val staticWalls: List<Aabb> = emptyList(),
    val doors: List<RenderDoor> = emptyList(),
    val barricades: List<RenderBarricade> = emptyList(),
    val enemies: List<RenderEnemy> = emptyList(),
    val boss: RenderBoss? = null,
    val hazards: List<RenderHazard> = emptyList(),
    val defenses: List<RenderDefense> = emptyList(),
    val grenades: List<RenderGrenade> = emptyList(),
    val tracers: List<RenderTracer> = emptyList(),
    val particles: List<RenderParticle> = emptyList(),
    val loot: List<RenderLoot> = emptyList(),
    val objectives: List<RenderObjective> = emptyList(),
    val resupplyPositions: List<Triple<Float, Float, Boolean>> = emptyList(),
    val barrels: List<RenderBarrel> = emptyList()
)
