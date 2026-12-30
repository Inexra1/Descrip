package com.example.simulation

import com.example.core.AudioEngine
import com.example.data.ActiveBossUi
import com.example.data.AppScreen
import com.example.data.BackpackEntry
import com.example.data.BossDefeatBanner
import com.example.data.BossIntroBanner
import com.example.data.BossType
import com.example.data.CareerStats
import com.example.data.DamageIndicatorUi
import com.example.data.DefenseItemType
import com.example.data.DifficultyLevel
import com.example.data.EnemyType
import com.example.data.FloatingDamageUi
import com.example.data.GameCatalog
import com.example.data.GameOverStats
import com.example.data.GameSettings
import com.example.data.GameUiSnapshot
import com.example.data.KillFeedEntry
import com.example.data.MedicalItemType
import com.example.data.MinimapDoor
import com.example.data.MinimapObjective
import com.example.data.MinimapRect
import com.example.data.ObjectiveStatusUi
import com.example.data.SavedRunSummary
import com.example.data.WaveSummaryUi
import com.example.data.WeaponState
import com.example.world.CollisionSystem
import com.example.world.FacilityMap
import com.example.world.NavigationGrid
import com.example.world.PlasmaBarrel
import android.opengl.Matrix
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class SimulationEngine(
    private val audio: AudioEngine? = null
) {
    private val lock = Any()
    private val map = FacilityMap()
    private val navGrid = NavigationGrid()

    // Core simulation clock — strictly frozen whenever isPaused || screen != GAMEPLAY
    private var simTime = 0f
    private var survivalTimeSec = 0f
    private var snapshotTimer = 0f

    // Screen & pause state
    private var screen: AppScreen = AppScreen.MAIN_MENU
    private val backStack = ArrayDeque<AppScreen>()
    private var isPaused = false
    private var hasActiveRun = false

    // Persistent data mirrored in engine
    private var settings = GameSettings()
    private var careerStats = CareerStats()
    private var savedRuns: List<SavedRunSummary> = emptyList()

    // Player state
    private var px = 0f
    private var pz = 2.5f
    private var yaw = 0f // 0 = looking north (-Z)
    private var pitch = 0f
    private var hp = 100f
    private var maxHp = 100f
    private var shield = 0f
    private var maxShield = 60f
    private var stamina = 1f
    private var walkPhase = 0f
    private var lastDamageTime = -10f
    private var toxicExposed = false
    private var regenTier = 0

    // Input state (normalized)
    @Volatile private var moveX = 0f
    @Volatile private var moveZ = 0f
    @Volatile private var firingInput = false
    @Volatile private var sprintInput = false
    @Volatile private var pendingLookYaw = 0f
    @Volatile private var pendingLookPitch = 0f

    // Weapons & economy
    private var credits = 450
    private var totalCreditsEarned = 450
    private var activeSlotIndex = 0
    private var primaryWeapon = WeaponState("mk18", 1, 30, 150)
    private var secondaryWeapon: WeaponState? = WeaponState("m870", 1, 8, 32)
    private val ownedWeapons = mutableListOf<WeaponState>()
    private val medicalPurchases = mutableMapOf<MedicalItemType, Int>()
    private var medkitCount = 2
    private var trapCount = 1
    private var damageUpgradeLevel = 1
    private var reloadUpgradeLevel = 1

    // Gunfeel
    private var fireCooldown = 0f
    private var isReloading = false
    private var reloadTimer = 0f
    private var recoilKick = 0f
    private var muzzleFlash = 0f
    private var hitMarkerAlpha = 0f
    private var lastHitWasCrit = false
    private var damageFlashAlpha = 0f
    private var screenShake = 0f
    private var adsInput = false
    private var adsBlend = 0f
    private var footstepAccum = 0f
    private var shotsFiredWave = 0
    private var shotsHitWave = 0

    // Wave / Horde / Boss progression
    private var wave = 1
    private var waveKills = 0
    private var waveCreditsEarned = 0
    private var totalKills = 0
    private var bossesDefeated = 0
    private var enemiesToSpawn = 0
    private var totalWaveEnemies = 0
    private var spawnTimer = 0f
    private var isHordeEvent = false
    private var hordeTimeRemaining = 0f
    private var intermissionTimer = 0f

    // Feedback banners
    private var lootToast: String? = null
    private var lootToastTimer = 0f
    private var alertBanner: String? = null
    private var alertBannerTimer = 0f
    private var bossDefeatBanner: BossDefeatBanner? = null
    private var bossDefeatTimer = 0f
    private var bossIntroTimer = 0f
    private var bossIntroType: BossType? = null
    private var waveSummary: WaveSummaryUi? = null
    private var gameOverStats: GameOverStats? = null
    private var interactionPrompt: String? = null

    // Kill streaks, combo multiplier, killfeed, run medals & extraction ambush
    private var comboCount = 0
    private var comboTimer = 0f
    private val comboWindowSec = 4.5f
    private var bestComboRun = 0
    private var headshotStreak = 0
    private var headshotsRun = 0
    private var barrelKillsRun = 0
    private var isExtractionAmbush = false
    private var heartbeatTimer = 0.8f
    private var lowHpPulse = 0f
    private var nextKillFeedId = 1

    private class KillFeedFx(
        val id: Int,
        val label: String,
        val method: String,
        val isCrit: Boolean,
        val isBoss: Boolean,
        var life: Float,
        val maxLife: Float
    )
    private val killFeedItems = mutableListOf<KillFeedFx>()

    // Mutable entity classes
    private class EnemyEntity(
        var x: Float,
        var z: Float,
        var yaw: Float,
        val type: EnemyType,
        var hp: Float,
        val maxHp: Float,
        var attackCooldown: Float = 0f,
        var hitFlash: Float = 0f,
        var animPhase: Float = Random.nextFloat() * 6.28f,
        var stunTimer: Float = 0f,
        var toxicDropTimer: Float = 4f
    )

    private class BossEntity(
        val type: BossType,
        var x: Float,
        var z: Float,
        var yaw: Float,
        var hp: Float,
        val maxHp: Float,
        var abilityTimer: Float = 3.2f,
        var telegraphTimer: Float = 0f,
        var telegraphMax: Float = 0.95f,
        var chargeTimer: Float = 0f,
        var chargeDirX: Float = 0f,
        var chargeDirZ: Float = -1f,
        var hitFlash: Float = 0f,
        var animPhase: Float = 0f,
        var attackCooldown: Float = 0f,
        var pendingAbility: Int = 0, // 0=slam, 1=sonic, 2=charge, 3=toxic
        var phase: Int = 1
    )

    private class HazardZone(
        var x: Float,
        var z: Float,
        var radius: Float,
        val kind: Int, // 0=toxic, 1=seismic, 2=sonic, 3=electric_trap, 4=cryo_plasma_blast
        var timer: Float,
        val maxTimer: Float,
        var tickCooldown: Float = 0f
    )

    private class DefenseUnit(
        var x: Float,
        var z: Float,
        var yaw: Float,
        val kind: Int, // 0=turret, 1=drone, 2=ammo_station
        var ammo: Int = 240,
        var fireCooldown: Float = 0f,
        var usesLeft: Int = 4,
        var animPhase: Float = 0f
    )

    private class TracerFx(
        val x1: Float, val y1: Float, val z1: Float,
        val x2: Float, val y2: Float, val z2: Float,
        val r: Float, val g: Float, val b: Float,
        var life: Float,
        val maxLife: Float,
        val width: Float = 0.05f
    )

    private class DamageArc(
        val srcX: Float,
        val srcZ: Float,
        var alpha: Float
    )

    private class FloatingDamageFx(
        val id: Int,
        var x: Float,
        var y: Float,
        var z: Float,
        val vx: Float,
        var vy: Float,
        val vz: Float,
        val amount: Int,
        val isCrit: Boolean,
        val isSupport: Boolean,
        val label: String?,
        var life: Float,
        val maxLife: Float
    )

    private class ParticleFx(
        var x: Float, var y: Float, var z: Float,
        var vx: Float, var vy: Float, var vz: Float,
        val size: Float,
        val r: Float, val g: Float, val b: Float,
        var life: Float,
        val maxLife: Float
    )

    private class LootDrop(
        val x: Float,
        val z: Float,
        val kind: Int, // 0=credits, 1=ammo, 2=medkit
        var timer: Float = 22f,
        var animPhase: Float = 0f
    )

    private val enemies = mutableListOf<EnemyEntity>()
    private var activeBoss: BossEntity? = null
    private val hazards = mutableListOf<HazardZone>()
    private val defenses = mutableListOf<DefenseUnit>()
    private val tracers = mutableListOf<TracerFx>()
    private val particles = mutableListOf<ParticleFx>()
    private val lootDrops = mutableListOf<LootDrop>()
    private val damageArcs = mutableListOf<DamageArc>()
    private val floatingDamages = mutableListOf<FloatingDamageFx>()
    private var nextDamageId = 1
    @Volatile private var viewportAspect = 16f / 9f
    private val projM = FloatArray(16)
    private val viewM = FloatArray(16)
    private val vpM = FloatArray(16)
    private val worldVec = FloatArray(4)
    private val clipVec = FloatArray(4)

    fun setViewportAspect(aspect: Float) {
        viewportAspect = aspect.coerceIn(0.5f, 4.0f)
    }

    // Published immutable flows
    private val _uiState = MutableStateFlow(GameUiSnapshot())
    val uiState: StateFlow<GameUiSnapshot> = _uiState.asStateFlow()

    @Volatile var currentRenderFrame: RenderFrame = RenderFrame(staticWalls = map.staticWalls)
        private set

    var onRunFinished: ((GameOverStats, Int, DifficultyLevel) -> Unit)? = null
    var onSaveRequested: ((Int, Int, Int, Int, Int, String, String?, Int, Int, Int, DifficultyLevel) -> Unit)? = null

    init {
        resetRunData(initialCredits = 450, startWave = 1)
        emitSnapshot()
        rebuildRenderFrame()
    }

    // --- External hydration ---
    fun hydratePersistent(settings: GameSettings, career: CareerStats, saved: List<SavedRunSummary>) {
        synchronized(lock) {
            this.settings = settings
            this.careerStats = career
            this.savedRuns = saved
            audio?.sfxVolume = settings.sfxVolume
            audio?.musicVolume = settings.musicVolume
            emitSnapshot()
        }
    }

    fun updateDifficulty(difficulty: DifficultyLevel) {
        synchronized(lock) {
            audio?.playUiClick()
            settings = settings.copy(difficulty = difficulty)
            emitSnapshot()
        }
    }

    fun applyNewMedals(updatedCareer: CareerStats, newMedals: List<String>) {
        synchronized(lock) {
            this.careerStats = updatedCareer
            this.gameOverStats = this.gameOverStats?.copy(newMedals = newMedals)
            emitSnapshot()
        }
    }

    // --- Navigation & lifecycle ---
    fun startNewGame() {
        synchronized(lock) {
            audio?.playUiClick()
            clearInputs()
            backStack.clear()
            resetRunData(initialCredits = settings.difficulty.startCredits, startWave = 1)
            hasActiveRun = true
            screen = AppScreen.GAMEPLAY
            isPaused = false
            audio?.isPaused = false
            startWave(1, forceHorde = false)
            emitSnapshot()
            rebuildRenderFrame()
        }
    }

    fun loadSavedGame(
        slotId: Int,
        primaryId: String,
        secondaryId: String?,
        medkits: Int,
        traps: Int,
        difficulty: DifficultyLevel
    ) {
        synchronized(lock) {
            val save = savedRuns.firstOrNull { it.slotId == slotId } ?: return
            audio?.playUiClick()
            clearInputs()
            backStack.clear()
            settings = settings.copy(difficulty = difficulty)
            resetRunData(initialCredits = save.credits, startWave = save.wave)
            maxHp = save.maxHp.toFloat().coerceAtLeast(100f)
            hp = save.hp.toFloat().coerceIn(25f, maxHp)
            val pDef = GameCatalog.getWeapon(primaryId)
            val pState = WeaponState(pDef.id, 1, pDef.magSize, pDef.maxReserve)
            primaryWeapon = pState
            if (ownedWeapons.none { it.defId == pState.defId }) {
                ownedWeapons.add(pState)
            }
            val sState = secondaryId
                ?.takeIf { it.isNotBlank() && it != pDef.id }
                ?.let {
                    val sd = GameCatalog.getWeapon(it)
                    WeaponState(sd.id, 1, sd.magSize, sd.maxReserve)
                }
            secondaryWeapon = sState
            if (sState != null && ownedWeapons.none { it.defId == sState.defId }) {
                ownedWeapons.add(sState)
            }
            medkitCount = medkits.coerceAtLeast(0)
            trapCount = traps.coerceAtLeast(0)
            hasActiveRun = true
            screen = AppScreen.GAMEPLAY
            isPaused = false
            audio?.isPaused = false
            startWave(save.wave, forceHorde = false)
            showAlert("SLOT %02d LOADED // WAVE %02d".format(slotId, save.wave))
            emitSnapshot()
            rebuildRenderFrame()
        }
    }

    fun navigateTo(target: AppScreen) {
        synchronized(lock) {
            audio?.playUiClick()
            if (screen != target) {
                if (target == AppScreen.MAIN_MENU || target == AppScreen.GAMEPLAY) {
                    backStack.clear()
                } else {
                    backStack.addLast(screen)
                }
            }
            screen = target
            if (target != AppScreen.GAMEPLAY) {
                isPaused = hasActiveRun
                clearInputs()
            } else {
                isPaused = false
            }
            audio?.isPaused = isPaused
            emitSnapshot()
            rebuildRenderFrame()
        }
    }

    fun navigateBack() {
        synchronized(lock) {
            audio?.playUiClick()
            val next = if (screen == AppScreen.GAMEPLAY) {
                AppScreen.PAUSE_MENU
            } else if (screen == AppScreen.PAUSE_MENU) {
                backStack.clear()
                AppScreen.GAMEPLAY
            } else {
                val popped = backStack.removeLastOrNull()
                popped ?: when (screen) {
                    AppScreen.MEDICAL_SHOP, AppScreen.DEFENSE_SHOP -> AppScreen.PREPARATION_SHOP
                    AppScreen.PREPARATION_SHOP -> AppScreen.WAVE_TRANSITION
                    else -> AppScreen.MAIN_MENU
                }
            }
            screen = next
            isPaused = (next != AppScreen.GAMEPLAY && hasActiveRun)
            if (isPaused) {
                clearInputs()
            }
            audio?.isPaused = isPaused
            emitSnapshot()
            rebuildRenderFrame()
        }
    }

    fun pauseGame() {
        synchronized(lock) {
            if (screen == AppScreen.GAMEPLAY && hasActiveRun) {
                isPaused = true
                screen = AppScreen.PAUSE_MENU
                firingInput = false
                moveX = 0f
                moveZ = 0f
                sprintInput = false
                pendingLookYaw = 0f
                pendingLookPitch = 0f
                audio?.isPaused = true
                audio?.playUiClick()
                emitSnapshot()
                rebuildRenderFrame()
            }
        }
    }

    fun resumeGame() {
        synchronized(lock) {
            if (hasActiveRun) {
                isPaused = false
                screen = AppScreen.GAMEPLAY
                audio?.isPaused = false
                audio?.playUiClick()
                emitSnapshot()
                rebuildRenderFrame()
            }
        }
    }

    fun restartRun() {
        startNewGame()
    }

    fun saveCheckpointNow(slotId: Int = 1) {
        synchronized(lock) {
            val safeSlot = slotId.coerceIn(1, 3)
            onSaveRequested?.invoke(
                safeSlot, wave, credits, hp.toInt(), maxHp.toInt(),
                primaryWeapon.defId, secondaryWeapon?.defId,
                medkitCount, trapCount, totalKills, settings.difficulty
            )
            showToast("SLOT %02d SAVED // WAVE %02d".format(safeSlot, wave))
            emitSnapshot()
        }
    }

    fun returnToMainMenu() {
        synchronized(lock) {
            hasActiveRun = false
            isPaused = false
            backStack.clear()
            screen = AppScreen.MAIN_MENU
            clearInputs()
            adsInput = false
            audio?.musicState = 0
            audio?.isPaused = false
            audio?.playUiClick()
            emitSnapshot()
            rebuildRenderFrame()
        }
    }

    fun proceedToNextWave() {
        synchronized(lock) {
            audio?.playUiClick()
            clearInputs()
            backStack.clear()
            val nextW = wave + 1
            waveSummary = null
            screen = AppScreen.GAMEPLAY
            isPaused = false
            audio?.isPaused = false
            startWave(nextW, forceHorde = false)
            emitSnapshot()
            rebuildRenderFrame()
        }
    }

    private fun clearInputs() {
        firingInput = false
        sprintInput = false
        moveX = 0f
        moveZ = 0f
        pendingLookYaw = 0f
        pendingLookPitch = 0f
    }

    // --- Real-time Input ---
    fun setMoveInput(x: Float, z: Float) {
        moveX = x.coerceIn(-1f, 1f)
        moveZ = z.coerceIn(-1f, 1f)
    }

    fun addLookDelta(deltaYawRad: Float, deltaPitchRad: Float) {
        synchronized(lock) {
            if (isPaused || screen != AppScreen.GAMEPLAY) return
            val sens = settings.aimSensitivity
            val pitchSign = if (settings.invertY) -1f else 1f
            pendingLookYaw += deltaYawRad * sens
            pendingLookPitch += deltaPitchRad * sens * pitchSign
        }
    }

    fun setFiring(active: Boolean) {
        firingInput = active
    }

    fun setSprinting(active: Boolean) {
        sprintInput = active
        if (active) adsInput = false
    }

    fun setAds(active: Boolean) {
        synchronized(lock) {
            if (isPaused || screen != AppScreen.GAMEPLAY) return
            if (adsInput != active) {
                adsInput = active
                if (active) sprintInput = false
                audio?.playAdsClick(active)
                emitSnapshot()
            }
        }
    }

    fun toggleAds() {
        setAds(!adsInput)
    }

    fun triggerReload() {
        synchronized(lock) {
            if (isPaused || screen != AppScreen.GAMEPLAY || isReloading) return
            val weap = activeWeaponState() ?: return
            val def = GameCatalog.getWeapon(weap.defId)
            if (weap.ammoInMag >= def.magSize || weap.reserveAmmo <= 0) return
            isReloading = true
            adsInput = false
            reloadTimer = GameCatalog.effectiveReloadSec(def, reloadUpgradeLevel)
            audio?.playReload()
            emitSnapshot()
        }
    }

    fun triggerSwapWeapon() {
        synchronized(lock) {
            if (isPaused || screen != AppScreen.GAMEPLAY) return
            if (secondaryWeapon == null) return
            activeSlotIndex = if (activeSlotIndex == 0) 1 else 0
            isReloading = false
            adsInput = false
            reloadTimer = 0f
            audio?.playUiClick()
            emitSnapshot()
        }
    }

    fun triggerUseMedkit() {
        synchronized(lock) {
            if (isPaused || screen != AppScreen.GAMEPLAY) return
            if (medkitCount <= 0 || hp >= maxHp) return
            medkitCount--
            hp = (hp + 50f).coerceAtMost(maxHp)
            toxicExposed = false
            audio?.playPickup()
            showToast("+50 HP // FIRST AID KIT")
            emitSnapshot()
        }
    }

    fun triggerDeployTrap() {
        synchronized(lock) {
            if (isPaused || screen != AppScreen.GAMEPLAY) return
            if (trapCount <= 0) return
            trapCount--
            val tx = px + sin(yaw) * 2.2f
            val tz = pz - cos(yaw) * 2.2f
            val (rx, rz) = CollisionSystem.resolveCircleXZ(tx, tz, 0.6f, map.activeSolidObstacles())
            hazards.add(HazardZone(rx, rz, 2.3f, kind = 3, timer = 22f, maxTimer = 22f))
            audio?.playDoorOpen()
            showToast("ELECTRIC TRAP DEPLOYED")
            emitSnapshot()
        }
    }

    fun triggerInteract() {
        synchronized(lock) {
            if (isPaused || screen != AppScreen.GAMEPLAY) return

            // 1. Check locked doors
            for (d in map.doors) {
                if (!d.isOpen && dist2(px, pz, d.box.centerX, d.box.centerZ) < 3.8f) {
                    if (credits >= d.unlockCost) {
                        credits -= d.unlockCost
                        d.isOpen = true
                        audio?.playDoorOpen()
                        showToast("UNLOCKED: ${d.label}")
                        emitSnapshot()
                        return
                    } else {
                        showToast("NEED ${d.unlockCost} CR TO UNLOCK")
                        emitSnapshot()
                        return
                    }
                }
            }

            // 2. Check barricades (build or repair)
            for (b in map.barricades) {
                if (b.hp < b.maxHp && dist2(px, pz, b.box.centerX, b.box.centerZ) < 3.4f) {
                    val cost = if (b.isActive) 150 else 250
                    if (credits >= cost) {
                        credits -= cost
                        b.hp = b.maxHp
                        audio?.playDoorOpen()
                        showToast("REINFORCED: ${b.label}")
                        emitSnapshot()
                        return
                    }
                }
            }

            // 3. Check facility resupply crates
            for (s in map.resupplyStations) {
                if (s.usesLeft > 0 && s.cooldownSec <= 0f && dist2(px, pz, s.x, s.z) < 3.0f) {
                    s.usesLeft--
                    s.cooldownSec = 10f
                    refillAmmoAll()
                    audio?.playPickup()
                    showToast("RESUPPLIED // RESERVE AMMO FULL")
                    emitSnapshot()
                    return
                }
            }

            // 4. Check deployed ammo stations
            for (u in defenses) {
                if (u.kind == 2 && u.usesLeft > 0 && dist2(px, pz, u.x, u.z) < 3.0f) {
                    u.usesLeft--
                    refillAmmoAll()
                    audio?.playPickup()
                    showToast("FIELD CRATE // AMMO REFILLED")
                    emitSnapshot()
                    return
                }
            }

            // 5. Check environmental objectives
            for (obj in map.objectives) {
                if (!obj.completed && dist2(px, pz, obj.x, obj.z) < 3.4f) {
                    obj.completed = true
                    obj.progress = 1f
                    credits += obj.rewardCredits
                    totalCreditsEarned += obj.rewardCredits
                    // Completing relay A auto-unlocks Lab Blast Door!
                    if (obj.id == "obj_relay_a") {
                        map.doors.firstOrNull { it.id == "door_lab" }?.isOpen = true
                    }
                    audio?.playPickup()
                    if (map.objectives.all { it.completed } && !isExtractionAmbush) {
                        triggerExtractionAmbush()
                    } else {
                        showAlert("OBJECTIVE COMPLETE: ${obj.label} (+${obj.rewardCredits} CR)")
                    }
                    emitSnapshot()
                    return
                }
            }
        }
    }

    // --- Armory, Shop & Settings Actions ---
    fun buyOrEquipWeapon(weaponId: String, toSecondary: Boolean = false) {
        synchronized(lock) {
            val def = GameCatalog.getWeapon(weaponId)
            val existing = ownedWeapons.firstOrNull { it.defId == weaponId }
            val chosen = if (existing == null) {
                if (wave < def.unlockWave) {
                    showToast("UNLOCKS AT WAVE ${def.unlockWave}")
                    emitSnapshot()
                    return
                }
                if (credits < def.price) {
                    showToast("INSUFFICIENT CREDITS")
                    emitSnapshot()
                    return
                }
                credits -= def.price
                val fresh = WeaponState(def.id, 1, def.magSize, def.maxReserve)
                ownedWeapons.add(fresh)
                audio?.playPickup()
                showToast("PURCHASED ${def.name}")
                fresh
            } else {
                audio?.playUiClick()
                existing
            }

            if (toSecondary) {
                if (primaryWeapon.defId == chosen.defId) {
                    val replacement = secondaryWeapon
                        ?: ownedWeapons.firstOrNull { it.defId != chosen.defId }
                        ?: return
                    primaryWeapon = replacement
                }
                secondaryWeapon = chosen
            } else {
                if (secondaryWeapon?.defId == chosen.defId) {
                    secondaryWeapon = primaryWeapon
                }
                primaryWeapon = chosen
            }
            isReloading = false
            emitSnapshot()
        }
    }

    fun swapPrimarySecondarySlots() {
        synchronized(lock) {
            val sec = secondaryWeapon ?: return
            val tmp = primaryWeapon
            primaryWeapon = sec
            secondaryWeapon = tmp
            audio?.playUiClick()
            emitSnapshot()
        }
    }

    fun unequipSecondary() {
        synchronized(lock) {
            secondaryWeapon = null
            activeSlotIndex = 0
            audio?.playUiClick()
            emitSnapshot()
        }
    }

    fun upgradeWeapon(weaponId: String) {
        synchronized(lock) {
            val idx = ownedWeapons.indexOfFirst { it.defId == weaponId }
            if (idx < 0) return
            val ws = ownedWeapons[idx]
            if (ws.level >= 5) return
            val def = GameCatalog.getWeapon(weaponId)
            val cost = GameCatalog.weaponUpgradeCost(def, ws.level)
            if (credits < cost) {
                showToast("NEED $cost CR TO UPGRADE")
                emitSnapshot()
                return
            }
            credits -= cost
            val upgraded = ws.copy(level = ws.level + 1)
            ownedWeapons[idx] = upgraded
            if (primaryWeapon.defId == weaponId) primaryWeapon = upgraded
            if (secondaryWeapon?.defId == weaponId) secondaryWeapon = upgraded
            audio?.playPickup()
            showToast("${def.name} → LVL 0${upgraded.level}")
            emitSnapshot()
        }
    }

    fun buyAmmoRefillAll() {
        synchronized(lock) {
            val cost = 240
            if (credits < cost) {
                showToast("NEED $cost CR FOR AMMO")
                emitSnapshot()
                return
            }
            credits -= cost
            refillAmmoAll()
            audio?.playPickup()
            showToast("ALL MAGAZINES & RESERVES REFILLED")
            emitSnapshot()
        }
    }

    fun buyGlobalDamageUpgrade() {
        synchronized(lock) {
            if (damageUpgradeLevel >= 5) return
            val cost = 900 + (damageUpgradeLevel - 1) * 450
            if (credits < cost) {
                showToast("NEED $cost CR")
                emitSnapshot()
                return
            }
            credits -= cost
            damageUpgradeLevel++
            audio?.playPickup()
            showToast("WEAPON DAMAGE LVL 0$damageUpgradeLevel")
            emitSnapshot()
        }
    }

    fun buyGlobalReloadUpgrade() {
        synchronized(lock) {
            if (reloadUpgradeLevel >= 4) return
            val cost = 750 + (reloadUpgradeLevel - 1) * 400
            if (credits < cost) {
                showToast("NEED $cost CR")
                emitSnapshot()
                return
            }
            credits -= cost
            reloadUpgradeLevel++
            audio?.playPickup()
            showToast("RELOAD SPEED LVL 0$reloadUpgradeLevel")
            emitSnapshot()
        }
    }

    fun buyMedicalItem(item: MedicalItemType) {
        synchronized(lock) {
            val bought = medicalPurchases[item] ?: 0
            if (bought >= item.maxPurchases) return
            val price = GameCatalog.medicalPrice(item, bought)
            if (credits < price) {
                showToast("NEED $price CR")
                emitSnapshot()
                return
            }
            credits -= price
            medicalPurchases[item] = bought + 1
            when (item) {
                MedicalItemType.FIRST_AID_KIT -> medkitCount++
                MedicalItemType.ADVANCED_MEDKIT -> {
                    hp = (hp + maxHp * 0.85f).coerceAtMost(maxHp)
                    toxicExposed = false
                }
                MedicalItemType.HEALTH_BOOSTER -> {
                    shield = (shield + 35f).coerceAtMost(maxShield)
                }
                MedicalItemType.MAX_HP_UPGRADE -> {
                    maxHp += 25f
                    hp += 25f
                }
                MedicalItemType.REGEN_BOOSTER -> {
                    regenTier++
                }
            }
            audio?.playPickup()
            showToast("${item.title} ACQUIRED")
            emitSnapshot()
        }
    }

    fun buyDefenseItem(item: DefenseItemType) {
        synchronized(lock) {
            if (credits < item.price) {
                showToast("NEED ${item.price} CR")
                emitSnapshot()
                return
            }
            when (item) {
                DefenseItemType.AUTOMATED_TURRET -> {
                    val activeTurrets = defenses.count { it.kind == 0 }
                    if (activeTurrets >= 2) {
                        showToast("MAX 2 TURRETS ACTIVE")
                        emitSnapshot()
                        return
                    }
                    credits -= item.price
                    val tx = px + sin(yaw) * 2.0f
                    val tz = pz - cos(yaw) * 2.0f
                    val (rx, rz) = CollisionSystem.resolveCircleXZ(tx, tz, 0.5f, map.activeSolidObstacles())
                    defenses.add(DefenseUnit(rx, rz, yaw, kind = 0, ammo = 240))
                    showToast("AUTOMATED TURRET DEPLOYED")
                }
                DefenseItemType.ELECTRIC_TRAP -> {
                    credits -= item.price
                    trapCount++
                    showToast("ELECTRIC TRAP ADDED TO [5]")
                }
                DefenseItemType.REINFORCED_BARRICADE -> {
                    val target = map.barricades.filter { it.hp < it.maxHp }.minByOrNull { it.hp }
                    if (target == null) {
                        showToast("ALL BARRICADES AT FULL INTEGRITY")
                        emitSnapshot()
                        return
                    }
                    credits -= item.price
                    target.hp = target.maxHp
                    showToast("${target.label} FORTIFIED")
                }
                DefenseItemType.SUPPORT_DRONE -> {
                    if (defenses.any { it.kind == 1 }) {
                        showToast("DRONE ALREADY ACTIVE")
                        emitSnapshot()
                        return
                    }
                    credits -= item.price
                    defenses.add(DefenseUnit(px + 1.1f, pz + 0.5f, yaw, kind = 1))
                    showToast("SUPPORT DRONE ACTIVATED")
                }
                DefenseItemType.PORTABLE_SHIELD -> {
                    credits -= item.price
                    shield = maxShield
                    showToast("ENERGY SHIELD CHARGED")
                }
                DefenseItemType.AMMO_STATION -> {
                    credits -= item.price
                    val sx = px + sin(yaw) * 1.8f
                    val sz = pz - cos(yaw) * 1.8f
                    val (rx, rz) = CollisionSystem.resolveCircleXZ(sx, sz, 0.5f, map.activeSolidObstacles())
                    defenses.add(DefenseUnit(rx, rz, yaw, kind = 2, usesLeft = 4))
                    showToast("AMMO STATION DEPLOYED")
                }
            }
            audio?.playDoorOpen()
            emitSnapshot()
        }
    }

    fun updateSettings(newSettings: GameSettings) {
        synchronized(lock) {
            settings = newSettings
            audio?.sfxVolume = newSettings.sfxVolume
            audio?.musicVolume = newSettings.musicVolume
            emitSnapshot()
            rebuildRenderFrame()
        }
    }

    // --- Core Fixed-Timestep Simulation Step ---
    /**
     * Advances the simulation strictly by dtSec.
     * When paused or outside active gameplay, ZERO timers, positions, AI, or FX advance.
     */
    fun step(rawDtSec: Float) {
        synchronized(lock) {
            // HARD PAUSE FREEZE GATE
            if (isPaused || screen != AppScreen.GAMEPLAY || !hasActiveRun) {
                return
            }

            val dt = rawDtSec.coerceIn(0f, 0.05f)
            if (dt <= 0f) return

            simTime += dt
            survivalTimeSec += dt

            // Decay transient UI FX
            hitMarkerAlpha = (hitMarkerAlpha - dt * 4.5f).coerceAtLeast(0f)
            damageFlashAlpha = (damageFlashAlpha - dt * 3.0f).coerceAtLeast(0f)
            recoilKick = (recoilKick - dt * 5.2f).coerceAtLeast(0f)
            muzzleFlash = (muzzleFlash - dt * 16f).coerceAtLeast(0f)
            screenShake = (screenShake - dt * 2.8f).coerceAtLeast(0f)
            val arcIter = damageArcs.iterator()
            while (arcIter.hasNext()) {
                val arc = arcIter.next()
                arc.alpha -= dt * 1.1f
                if (arc.alpha <= 0f) arcIter.remove()
            }
            if (lootToastTimer > 0f) {
                lootToastTimer -= dt
                if (lootToastTimer <= 0f) lootToast = null
            }
            if (alertBannerTimer > 0f) {
                alertBannerTimer -= dt
                if (alertBannerTimer <= 0f) alertBanner = null
            }
            if (bossDefeatTimer > 0f) {
                bossDefeatTimer -= dt
                if (bossDefeatTimer <= 0f) bossDefeatBanner = null
            }
            if (bossIntroTimer > 0f) {
                bossIntroTimer -= dt
                if (bossIntroTimer <= 0f) bossIntroType = null
            }

            // Decay cryo-plasma barrel hit flashes (strictly frozen on pause)
            for (b in map.barrels) {
                if (b.hitFlash > 0f) b.hitFlash = (b.hitFlash - dt * 6f).coerceAtLeast(0f)
            }

            // Rolling kill combo window
            if (comboTimer > 0f) {
                comboTimer -= dt
                if (comboTimer <= 0f) {
                    comboTimer = 0f
                    comboCount = 0
                    headshotStreak = 0
                }
            }

            // Decay compact killfeed entries
            val kfi = killFeedItems.iterator()
            while (kfi.hasNext()) {
                val entry = kfi.next()
                entry.life -= dt
                if (entry.life <= 0f) kfi.remove()
            }

            // Dynamic low-HP heartbeat audio & pulsing crimson vignette (single-clock)
            val hpFracNow = (hp / maxHp.coerceAtLeast(1f)).coerceIn(0f, 1f)
            if (hpFracNow <= 0.30f && hp > 0f) {
                val intensity = ((0.30f - hpFracNow) / 0.30f).coerceIn(0.25f, 1f)
                val beatPeriod = 1.05f - intensity * 0.50f
                lowHpPulse = ((0.5f + 0.5f * sin(simTime * (6.28f / beatPeriod))) * intensity).coerceIn(0f, 1f)
                heartbeatTimer -= dt
                if (heartbeatTimer <= 0f) {
                    heartbeatTimer = beatPeriod
                    audio?.playHeartbeat()
                }
            } else {
                lowHpPulse = 0f
                heartbeatTimer = 0.65f
            }

            // Passive health regen booster
            if (regenTier > 0 && simTime - lastDamageTime > 4f && hp < maxHp) {
                hp = (hp + regenTier * 2f * dt).coerceAtMost(maxHp)
            }

            // 1. Update player movement & camera
            updatePlayer(dt)

            // 2. Update weapon reload & firing
            updateWeapon(dt)
            if (!hasActiveRun || screen != AppScreen.GAMEPLAY) return

            // 3. Update resupply cooldowns & interaction prompt
            updateEnvironmentAndPrompt(dt)

            // 4. Spawning & wave logic
            updateWaveSpawning(dt)

            // 5. Update enemies OR boss (boss waves despawn all regular zombies!)
            val currBoss = activeBoss
            if (currBoss != null) {
                updateBoss(dt, currBoss)
            } else {
                updateEnemies(dt)
            }
            if (!hasActiveRun || screen != AppScreen.GAMEPLAY) return

            // 6. Update defensive units (turrets, drone)
            updateDefenses(dt)
            if (!hasActiveRun || screen != AppScreen.GAMEPLAY) return

            // 7. Update hazard zones (toxic, slam, sonic, electric traps)
            updateHazards(dt)
            if (!hasActiveRun || screen != AppScreen.GAMEPLAY) return

            // 8. Update loot pickups & FX particles/tracers
            updateLoot(dt)
            updateFx(dt)

            // 9. Check wave / event completion
            checkWaveCompletion()
            if (!hasActiveRun || screen != AppScreen.GAMEPLAY) return

            // 10. Check player defeat
            if (hp <= 0f) {
                handleGameOver()
                return
            }

            // Rebuild GL render frame every tick
            rebuildRenderFrame()

            // Throttle Compose UI snapshot emissions to ~16 Hz
            snapshotTimer += dt
            if (snapshotTimer >= 0.06f) {
                snapshotTimer = 0f
                emitSnapshot()
            }
        }
    }

    private fun updatePlayer(dt: Float) {
        yaw += pendingLookYaw
        pitch = (pitch + pendingLookPitch).coerceIn(-0.62f, 0.58f)
        pendingLookYaw = 0f
        pendingLookPitch = 0f

        val adsTarget = if (adsInput && !isReloading) 1f else 0f
        adsBlend += (adsTarget - adsBlend) * (dt * 12f).coerceAtMost(1f)

        val len = sqrt(moveX * moveX + moveZ * moveZ)
        val nx = if (len > 1f) moveX / len else moveX
        val nz = if (len > 1f) moveZ / len else moveZ

        val canSprint = sprintInput && !adsInput && stamina > 0.1f && len > 0.1f
        val baseSpeed = if (canSprint) 6.6f else 4.6f
        val speed = baseSpeed * (1f - adsBlend * 0.30f)
        if (canSprint) {
            stamina = (stamina - dt * 0.28f).coerceAtLeast(0f)
        } else {
            stamina = (stamina + dt * 0.2f).coerceAtMost(1f)
        }

        // Camera forward on XZ plane is (sin(yaw), -cos(yaw)), right is (cos(yaw), sin(yaw))
        val fwdX = sin(yaw)
        val fwdZ = -cos(yaw)
        val rightX = cos(yaw)
        val rightZ = sin(yaw)

        val vx = (rightX * nx + fwdX * (-nz)) * speed
        val vz = (rightZ * nx + fwdZ * (-nz)) * speed

        val obstacles = map.activeSolidObstacles(includeBarricades = true)
        val (rx, rz) = CollisionSystem.resolveCircleXZ(px + vx * dt, pz + vz * dt, 0.42f, obstacles)
        px = rx
        pz = rz

        if (len > 0.12f) {
            val stepRate = if (canSprint) 12.5f else (if (adsBlend > 0.5f) 6.2f else 8.8f)
            walkPhase += dt * stepRate
            footstepAccum += dt * (if (canSprint) 2.85f else (if (adsBlend > 0.5f) 1.35f else 1.95f))
            if (footstepAccum >= 1f) {
                footstepAccum -= 1f
                audio?.playFootstep(sprinting = canSprint)
            }
        } else {
            footstepAccum = 0.65f
        }
    }

    private fun updateWeapon(dt: Float) {
        if (fireCooldown > 0f) fireCooldown -= dt

        if (isReloading) {
            reloadTimer -= dt
            if (reloadTimer <= 0f) {
                isReloading = false
                val ws = activeWeaponState()
                if (ws != null) {
                    val def = GameCatalog.getWeapon(ws.defId)
                    val needed = def.magSize - ws.ammoInMag
                    val take = needed.coerceAtMost(ws.reserveAmmo)
                    setActiveWeaponState(ws.copy(ammoInMag = ws.ammoInMag + take, reserveAmmo = ws.reserveAmmo - take))
                }
            }
            return
        }

        if (firingInput && fireCooldown <= 0f) {
            val ws = activeWeaponState() ?: return
            val def = GameCatalog.getWeapon(ws.defId)
            if (ws.ammoInMag <= 0) {
                if (ws.reserveAmmo > 0) triggerReload()
                return
            }

            // Fire!
            setActiveWeaponState(ws.copy(ammoInMag = ws.ammoInMag - 1))
            fireCooldown = 60f / def.rpm
            recoilKick = 1f
            muzzleFlash = 1f
            shotsFiredWave++

            val isArc = def.id == "xr9"
            val isHeavy = def.id == "ax50" || def.id == "m870"
            audio?.playShot(heavy = isHeavy, arc = isArc, weaponId = def.id)
            screenShake = maxOf(
                screenShake,
                when (def.id) {
                    "ax50" -> 0.36f
                    "m870" -> 0.28f
                    "xr9" -> 0.22f
                    "p226" -> 0.06f
                    else -> 0.10f
                }
            )

            val dmgPerPellet = GameCatalog.effectiveDamage(def, ws.level, damageUpgradeLevel)
            val obstacles = map.activeSolidObstacles(includeBarricades = false)

            // Forward unit ray
            val cosP = cos(pitch)
            val baseDx = sin(yaw) * cosP
            val baseDy = sin(pitch)
            val baseDz = -cos(yaw) * cosP
            val effSpread = def.spreadRad * (1f - adsBlend * 0.72f)
            val trWidth = when (def.id) {
                "ax50" -> 0.092f
                "xr9" -> 0.085f
                "m870" -> 0.040f
                else -> 0.052f
            }
            val (trR, trG, trB) = when (def.id) {
                "xr9" -> Triple(0.28f, 0.96f, 1.0f)
                "ax50" -> Triple(1.0f, 0.86f, 0.52f)
                "p226" -> Triple(0.88f, 0.84f, 0.65f)
                else -> Triple(1.0f, 0.74f, 0.34f)
            }

            var anyHit = false
            var anyCrit = false
            var anyBossWeakpoint = false
            val rightX = cos(yaw)
            val rightZ = sin(yaw)
            for (p in 0 until def.pellets) {
                val spreadX = (Random.nextFloat() * 2f - 1f) * effSpread
                val spreadY = (Random.nextFloat() * 2f - 1f) * effSpread
                val dx = baseDx + rightX * spreadX
                val dy = baseDy + spreadY
                val dz = baseDz + rightZ * spreadX
                val dLen = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f)
                val rdx = dx / dLen
                val rdy = dy / dLen
                val rdz = dz / dLen

                val wallDist = CollisionSystem.nearestWallDistance(px, 1.55f, pz, rdx, rdy, rdz, def.range, obstacles)
                var hitDist = wallDist
                var hitEnemy: EnemyEntity? = null
                var hitBarrel: PlasmaBarrel? = null
                var hitBoss = false

                // Check boss cylinder first
                val boss = activeBoss
                if (boss != null) {
                    val bd = CollisionSystem.rayCylinderDistance(
                        px, 1.55f, pz, rdx, rdy, rdz,
                        boss.x, boss.z, boss.type.radius + 0.14f, boss.type.height
                    )
                    if (bd < hitDist) {
                        hitDist = bd
                        hitBoss = true
                    }
                } else {
                    for (e in enemies) {
                        val ed = CollisionSystem.rayCylinderDistance(
                            px, 1.55f, pz, rdx, rdy, rdz,
                            e.x, e.z, e.type.radius + 0.14f, e.type.height
                        )
                        if (ed < hitDist) {
                            hitDist = ed
                            hitEnemy = e
                            hitBoss = false
                        }
                    }
                }

                // Check shootable cryo-plasma barrels
                for (b in map.barrels) {
                    if (b.detonated) continue
                    val bDist = CollisionSystem.rayCylinderDistance(
                        px, 1.55f, pz, rdx, rdy, rdz,
                        b.x, b.z, 0.48f, 1.20f
                    )
                    if (bDist < hitDist) {
                        hitDist = bDist
                        hitBarrel = b
                        hitEnemy = null
                        hitBoss = false
                    }
                }

                val hx = px + rdx * hitDist
                val hy = (1.55f + rdy * hitDist).coerceAtLeast(0.1f)
                val hz = pz + rdz * hitDist

                val muzzleSide = (1f - adsBlend) * 0.25f
                val muzzleY = 1.38f + adsBlend * 0.10f
                tracers.add(
                    TracerFx(
                        px + cos(yaw) * muzzleSide, muzzleY, pz + sin(yaw) * muzzleSide,
                        hx, hy, hz,
                        trR, trG, trB,
                        if (def.id == "ax50") 0.13f else 0.09f,
                        if (def.id == "ax50") 0.13f else 0.09f,
                        trWidth
                    )
                )

                if (hitBarrel != null) {
                    anyHit = true
                    hitBarrel.hp -= dmgPerPellet
                    hitBarrel.hitFlash = 1f
                    spawnSparks(hx, hy, hz, 0.25f, 0.92f, 1.0f, 6)
                    spawnFloatingDamage(
                        x = hx, y = hy + 0.16f, z = hz,
                        amount = dmgPerPellet.toInt().coerceAtLeast(1),
                        isCrit = false,
                        isSupport = true,
                        label = "CRYO"
                    )
                    if (hitBarrel.hp <= 0f) {
                        detonateBarrel(hitBarrel)
                        if (!hasActiveRun || screen != AppScreen.GAMEPLAY) return
                    }
                } else if (hitBoss && boss != null) {
                    anyHit = true
                    val armorMult = 1f - (boss.type.armorPct / 220f)
                    val isWeakpoint = hy > boss.type.height * 0.62f
                    val weakBonus = when {
                        isWeakpoint && def.id == "ax50" -> 1.85f
                        isWeakpoint -> 1.50f
                        else -> 1.0f
                    }
                    val dealt = dmgPerPellet * armorMult * weakBonus
                    if (isWeakpoint) {
                        anyCrit = true
                        anyBossWeakpoint = true
                    }
                    boss.hp -= dealt
                    boss.hitFlash = 1f
                    spawnFloatingDamage(
                        x = hx, y = hy + 0.18f, z = hz,
                        amount = dealt.toInt().coerceAtLeast(1),
                        isCrit = isWeakpoint,
                        isSupport = false,
                        label = if (isWeakpoint) (if (def.id == "ax50") "CRIT 1.85x" else "CRIT 1.5x") else null
                    )
                    if (isWeakpoint) {
                        spawnSparks(hx, hy, hz, 1.0f, 0.92f, 0.35f, 8)
                    } else {
                        spawnSparks(hx, hy, hz, 0.98f, 0.62f, 0.22f, 5)
                    }
                    if (boss.hp <= 0f) {
                        handleBossDefeated(boss)
                        if (!hasActiveRun || screen != AppScreen.GAMEPLAY) return
                    }
                } else if (hitEnemy != null) {
                    anyHit = true
                    val isHeadshot = hy > hitEnemy.type.height * 0.72f
                    val mult = when {
                        isHeadshot && def.id == "ax50" -> 2.5f
                        isHeadshot -> 2.0f
                        else -> 1.0f
                    }
                    val dealt = dmgPerPellet * mult
                    if (isHeadshot) anyCrit = true
                    hitEnemy.hp -= dealt
                    hitEnemy.hitFlash = 1f
                    hitEnemy.stunTimer = maxOf(hitEnemy.stunTimer, if (def.id == "m870" || isHeadshot) 0.28f else 0.07f)
                    spawnFloatingDamage(
                        x = hx, y = hy + 0.16f, z = hz,
                        amount = dealt.toInt().coerceAtLeast(1),
                        isCrit = isHeadshot,
                        isSupport = false,
                        label = if (isHeadshot) (if (def.id == "ax50") "HEADSHOT 2.5x" else "HEADSHOT 2x") else null
                    )
                    if (isHeadshot) {
                        spawnSparks(hx, hy, hz, 1.0f, 0.90f, 0.32f, 8)
                    } else {
                        spawnSparks(hx, hy, hz, 0.62f, 0.92f, 0.68f, 4)
                    }
                    if (hitEnemy.hp <= 0f) {
                        handleEnemyDefeated(hitEnemy, method = if (isHeadshot) "HEADSHOT" else "KILL", isCrit = isHeadshot)
                    }
                } else if (hitDist < def.range) {
                    spawnSparks(hx, hy, hz, 0.88f, 0.92f, 0.98f, 4)
                }
            }

            if (anyBossWeakpoint) {
                headshotsRun++
                headshotStreak++
            }
            if (anyHit) {
                shotsHitWave++
                hitMarkerAlpha = 1f
                lastHitWasCrit = anyCrit
                if (anyCrit) {
                    audio?.playHeadshot()
                } else {
                    audio?.playHitMarker()
                }
            }
        }
    }

    private fun updateEnvironmentAndPrompt(dt: Float) {
        for (s in map.resupplyStations) {
            if (s.cooldownSec > 0f) s.cooldownSec = (s.cooldownSec - dt).coerceAtLeast(0f)
        }

        // Compute nearest interactable prompt
        var prompt: String? = null
        for (d in map.doors) {
            if (!d.isOpen && dist2(px, pz, d.box.centerX, d.box.centerZ) < 3.8f) {
                prompt = "UNLOCK ${d.label} (${d.unlockCost} CR)"
                break
            }
        }
        if (prompt == null) {
            for (obj in map.objectives) {
                if (!obj.completed && dist2(px, pz, obj.x, obj.z) < 3.4f) {
                    prompt = "${obj.label} (+${obj.rewardCredits} CR)"
                    break
                }
            }
        }
        if (prompt == null) {
            for (b in map.barricades) {
                if (b.hp < b.maxHp && dist2(px, pz, b.box.centerX, b.box.centerZ) < 3.4f) {
                    val cost = if (b.isActive) 150 else 250
                    prompt = "FORTIFY ${b.label} ($cost CR)"
                    break
                }
            }
        }
        if (prompt == null) {
            for (s in map.resupplyStations) {
                if (s.usesLeft > 0 && s.cooldownSec <= 0f && dist2(px, pz, s.x, s.z) < 3.0f) {
                    prompt = "RESUPPLY AMMO (${s.usesLeft} LEFT)"
                    break
                }
            }
        }
        if (prompt == null) {
            for (u in defenses) {
                if (u.kind == 2 && u.usesLeft > 0 && dist2(px, pz, u.x, u.z) < 3.0f) {
                    prompt = "FIELD CRATE AMMO (${u.usesLeft} LEFT)"
                    break
                }
            }
        }
        interactionPrompt = prompt
    }

    private fun startWave(waveNum: Int, forceHorde: Boolean) {
        wave = waveNum
        waveKills = 0
        waveCreditsEarned = 0
        shotsFiredWave = 0
        shotsHitWave = 0
        enemies.clear()
        hazards.removeAll { it.kind != 3 } // Keep player electric traps
        map.respawnBarrels()

        val bossType = GameCatalog.bossForWave(waveNum)
        if (bossType != null) {
            // Boss Encounter: strictly despawn ALL regular zombies!
            enemies.clear()
            enemiesToSpawn = 0
            totalWaveEnemies = 1
            isHordeEvent = false
            hordeTimeRemaining = 0f

            val hpScale = (1f + (waveNum / 5 - 1) * 0.35f) * settings.difficulty.hpMult
            val spawnX = 0f
            val labOpen = map.doors.firstOrNull { it.id == "door_lab" }?.isOpen == true
            val spawnZ = if (labOpen) -14f else -5.2f
            activeBoss = BossEntity(
                type = bossType,
                x = spawnX,
                z = spawnZ,
                yaw = 0f,
                hp = bossType.baseHp * hpScale,
                maxHp = bossType.baseHp * hpScale
            )
            bossIntroType = bossType
            bossIntroTimer = 2.8f
            screenShake = 0.45f
            audio?.musicState = 3
            audio?.playBossRoar()
            showAlert("APEX DETECTED: ${bossType.displayName} // REGULAR INFECTED DESPAWNED")
            return
        }

        activeBoss = null
        bossIntroType = null
        bossIntroTimer = 0f
        // Rare 5% Horde Event on waves >= 2
        isHordeEvent = forceHorde || (waveNum >= 2 && Random.nextFloat() < 0.05f)
        if (isHordeEvent) {
            enemiesToSpawn = 34 + waveNum * 6
            totalWaveEnemies = enemiesToSpawn
            hordeTimeRemaining = 55f
            audio?.musicState = 2
            audio?.playAlertSiren()
            showAlert("RARE HORDE EVENT (5%) // SURVIVE THE BREACH")
        } else {
            enemiesToSpawn = 6 + waveNum * 3
            totalWaveEnemies = enemiesToSpawn
            hordeTimeRemaining = 0f
            audio?.musicState = 1
            showAlert("WAVE %02d ENGAGED".format(waveNum))
        }
        spawnTimer = 0.6f
    }

    private fun updateWaveSpawning(dt: Float) {
        if (activeBoss != null) return

        if (isHordeEvent) {
            hordeTimeRemaining = (hordeTimeRemaining - dt).coerceAtLeast(0f)
        }

        val maxSimultaneous = if (isHordeEvent) 24 else (10 + wave).coerceAtMost(20)
        if (enemiesToSpawn > 0 && enemies.size < maxSimultaneous) {
            spawnTimer -= dt
            if (spawnTimer <= 0f) {
                spawnEnemy()
                enemiesToSpawn--
                spawnTimer = if (isHordeEvent) 0.55f else (1.35f - wave * 0.06f).coerceAtLeast(0.45f)
            }
        }
    }

    private fun spawnEnemy() {
        val labOpen = map.doors.firstOrNull { it.id == "door_lab" }?.isOpen == true
        val sp = map.spawnPoints.filter {
            // Avoid spawning right on top of player or inside the sealed Containment Lab
            (labOpen || it.roomId != "CONTAINMENT LAB") && dist2(it.x, it.z, px, pz) > 6.0f
        }.randomOrNull() ?: map.spawnPoints.first { it.roomId == "MAIN ATRIUM" }

        val roll = Random.nextFloat()
        val type = when {
            wave >= 4 && roll < 0.14f -> EnemyType.MUTANT
            wave >= 3 && roll < 0.28f -> EnemyType.BRUTE
            wave >= 2 && roll < 0.56f -> EnemyType.RUNNER
            else -> EnemyType.WALKER
        }

        val hpScale = (1f + (wave - 1) * 0.15f) * settings.difficulty.hpMult
        val maxH = type.baseHp * hpScale
        enemies.add(
            EnemyEntity(
                x = sp.x + (Random.nextFloat() - 0.5f) * 1.4f,
                z = sp.z + (Random.nextFloat() - 0.5f) * 1.4f,
                yaw = 0f,
                type = type,
                hp = maxH,
                maxHp = maxH
            )
        )
    }

    private fun updateEnemies(dt: Float) {
        val wallsOnly = map.activeSolidObstacles(includeBarricades = false)
        var doorHash = 17
        for (d in map.doors) {
            doorHash = doorHash * 31 + if (d.isOpen) 1 else 0
        }
        navGrid.updateFlowField(px, pz, wallsOnly, doorHash)

        val iter = enemies.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            if (e.hp <= 0f) {
                iter.remove()
                continue
            }
            if (e.hitFlash > 0f) e.hitFlash = (e.hitFlash - dt * 6f).coerceAtLeast(0f)
            if (e.attackCooldown > 0f) e.attackCooldown -= dt
            if (e.stunTimer > 0f) {
                e.stunTimer -= dt
                continue
            }

            // Grid pathfinding steering around walls, pillars, crates, and locked doors
            val dx = px - e.x
            val dz = pz - e.z
            val d = sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
            val steer = navGrid.getSteeringDirection(e.x, e.z, px, pz)
            var dirX = steer.first
            var dirZ = steer.second

            // Separation from nearby enemies
            for (other in enemies) {
                if (other === e) continue
                val ox = e.x - other.x
                val oz = e.z - other.z
                val od2 = ox * ox + oz * oz
                val minSep = e.type.radius + other.type.radius + 0.15f
                if (od2 in 0.0001f..(minSep * minSep)) {
                    val od = sqrt(od2)
                    dirX += (ox / od) * 0.8f
                    dirZ += (oz / od) * 0.8f
                }
            }
            val nLen = sqrt(dirX * dirX + dirZ * dirZ).coerceAtLeast(0.01f)
            dirX /= nLen
            dirZ /= nLen

            e.yaw = atan2(dirX, dirZ)
            val spdScale = (1f + (wave - 1) * 0.03f) * settings.difficulty.speedMult
            val moveStep = e.type.baseSpeed * spdScale * dt

            // Check barricade blocking
            var blockedByBarricade = false
            for (b in map.barricades) {
                if (b.isActive && dist2(e.x, e.z, b.box.centerX, b.box.centerZ) < 1.9f) {
                    blockedByBarricade = true
                    if (e.attackCooldown <= 0f) {
                        b.hp = (b.hp - e.type.damage * 4.5f).coerceAtLeast(0f)
                        e.attackCooldown = 1.0f
                    }
                    break
                }
            }

            if (!blockedByBarricade && d > e.type.radius + 0.72f) {
                val (rx, rz) = CollisionSystem.resolveCircleXZ(
                    e.x + dirX * moveStep,
                    e.z + dirZ * moveStep,
                    e.type.radius,
                    wallsOnly
                )
                e.x = rx
                e.z = rz
                e.animPhase += dt * (e.type.baseSpeed * 3.2f)
            } else if (!blockedByBarricade && e.attackCooldown <= 0f) {
                applyDamageToPlayer(e.type.damage * settings.difficulty.dmgMult, e.x, e.z)
                e.attackCooldown = if (e.type == EnemyType.RUNNER) 0.75f else 1.15f
            }

            // Mutant periodically vents temporary hazard pool
            if (e.type == EnemyType.MUTANT) {
                e.toxicDropTimer -= dt
                if (e.toxicDropTimer <= 0f) {
                    e.toxicDropTimer = 7.5f
                    hazards.add(HazardZone(e.x, e.z, 1.8f, kind = 0, timer = 6.5f, maxTimer = 6.5f))
                }
            }
        }
    }

    private fun updateBoss(dt: Float, boss: BossEntity) {
        if (boss.hitFlash > 0f) boss.hitFlash = (boss.hitFlash - dt * 5f).coerceAtLeast(0f)
        if (boss.attackCooldown > 0f) boss.attackCooldown -= dt
        boss.animPhase += dt * 3.5f

        // Multi-phase escalation for Overlord (and phase tracking for all bosses)
        val hpFrac = (boss.hp / boss.maxHp).coerceIn(0f, 1f)
        boss.phase = when {
            hpFrac < 0.35f -> 3
            hpFrac < 0.70f -> 2
            else -> 1
        }

        val dx = px - boss.x
        val dz = pz - boss.z
        val dist = sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
        val dirX = dx / dist
        val dirZ = dz / dist
        val walls = map.activeSolidObstacles(includeBarricades = false)

        // Active bull-rush charge movement (Charger / Overlord)
        if (boss.chargeTimer > 0f) {
            boss.chargeTimer -= dt
            val rushSpd = 10.5f + boss.phase * 1.2f
            val (rx, rz) = CollisionSystem.resolveCircleXZ(
                boss.x + boss.chargeDirX * rushSpd * dt,
                boss.z + boss.chargeDirZ * rushSpd * dt,
                boss.type.radius,
                walls
            )
            boss.x = rx
            boss.z = rz
            if (dist2(boss.x, boss.z, px, pz) < boss.type.radius + 0.8f && boss.attackCooldown <= 0f) {
                applyDamageToPlayer(28f * settings.difficulty.dmgMult, boss.x, boss.z)
                screenShake = 0.68f
                boss.attackCooldown = 1.0f
                boss.chargeTimer = 0f
            }
            return
        }

        // Telegraph windup before firing signature ability
        if (boss.telegraphTimer > 0f) {
            boss.telegraphTimer -= dt
            boss.yaw = atan2(dirX, dirZ)
            if (boss.pendingAbility == 2) {
                boss.chargeDirX = dirX
                boss.chargeDirZ = dirZ
            }
            if (boss.telegraphTimer <= 0f) {
                executeBossAbility(boss, dirX, dirZ)
            }
            return
        }

        // Advance toward player
        boss.yaw = atan2(dirX, dirZ)
        val speed = boss.type.speed * (1f + (boss.phase - 1) * 0.14f)
        if (dist > boss.type.radius + 1.0f) {
            val (rx, rz) = CollisionSystem.resolveCircleXZ(
                boss.x + dirX * speed * dt,
                boss.z + dirZ * speed * dt,
                boss.type.radius,
                walls
            )
            boss.x = rx
            boss.z = rz
        } else if (boss.attackCooldown <= 0f) {
            applyDamageToPlayer((20f + boss.phase * 4f) * settings.difficulty.dmgMult, boss.x, boss.z)
            boss.attackCooldown = 1.2f
        }

        // Trigger signature ability timer
        boss.abilityTimer -= dt
        if (boss.abilityTimer <= 0f) {
            boss.pendingAbility = when (boss.type) {
                BossType.THE_BRUTE -> 0
                BossType.THE_SCREAMER -> 1
                BossType.THE_CHARGER -> 2
                BossType.THE_TOXIC_ONE -> 3
                BossType.THE_OVERLORD -> (boss.pendingAbility + 1) % 4
            }
            boss.telegraphMax = 0.95f
            boss.telegraphTimer = boss.telegraphMax
            if (boss.pendingAbility == 2) {
                boss.chargeDirX = dirX
                boss.chargeDirZ = dirZ
            }
            boss.abilityTimer = (4.8f - boss.phase * 0.6f).coerceAtLeast(2.6f)
            audio?.playTelegraphCue(boss.pendingAbility)
        }
    }

    private fun executeBossAbility(boss: BossEntity, dirX: Float, dirZ: Float) {
        when (boss.pendingAbility) {
            0 -> { // Seismic Slam
                screenShake = maxOf(screenShake, 0.58f)
                hazards.add(HazardZone(boss.x, boss.z, 5.2f, kind = 1, timer = 0.65f, maxTimer = 0.65f))
                if (dist2(boss.x, boss.z, px, pz) < 5.2f) {
                    applyDamageToPlayer(24f * settings.difficulty.dmgMult, boss.x, boss.z)
                }
            }
            1 -> { // Sonic Pulse (alert/push wave)
                screenShake = maxOf(screenShake, 0.42f)
                hazards.add(HazardZone(boss.x, boss.z, 7.2f, kind = 2, timer = 0.75f, maxTimer = 0.75f))
                if (dist2(boss.x, boss.z, px, pz) < 7.2f) {
                    applyDamageToPlayer(14f * settings.difficulty.dmgMult, boss.x, boss.z)
                    // Push player slightly away
                    val dx = px - boss.x
                    val dz = pz - boss.z
                    val d = sqrt(dx * dx + dz * dz).coerceAtLeast(0.1f)
                    val (rx, rz) = CollisionSystem.resolveCircleXZ(
                        px + (dx / d) * 1.4f,
                        pz + (dz / d) * 1.4f,
                        0.42f,
                        map.activeSolidObstacles()
                    )
                    px = rx
                    pz = rz
                }
            }
            2 -> { // Bull Rush charge
                boss.chargeDirX = dirX
                boss.chargeDirZ = dirZ
                boss.chargeTimer = 1.15f
            }
            3 -> { // Toxic hazard pools
                hazards.add(HazardZone(px, pz, 2.8f, kind = 0, timer = 9.0f, maxTimer = 9.0f))
                hazards.add(HazardZone(boss.x + dirX * 2.5f, boss.z + dirZ * 2.5f, 2.4f, kind = 0, timer = 8.0f, maxTimer = 8.0f))
            }
        }
    }

    private fun updateDefenses(dt: Float) {
        for (u in defenses) {
            u.animPhase += dt * 4f
            if (u.kind == 2) continue // Ammo station is passive
            if (u.kind == 1) {
                // Support drone orbits player
                val targetX = px + cos(simTime * 1.1f) * 1.8f
                val targetZ = pz + sin(simTime * 1.1f) * 1.8f
                u.x += (targetX - u.x) * (dt * 4f).coerceAtMost(1f)
                u.z += (targetZ - u.z) * (dt * 4f).coerceAtMost(1f)
            }
            if (u.fireCooldown > 0f) {
                u.fireCooldown -= dt
                continue
            }
            if (u.kind == 0 && u.ammo <= 0) continue

            // Find closest threat (boss or enemy)
            val boss = activeBoss
            if (boss != null && dist2(u.x, u.z, boss.x, boss.z) < 16f) {
                u.yaw = atan2(boss.x - u.x, boss.z - u.z)
                val dmg = if (u.kind == 0) 20f else 14f
                boss.hp -= dmg
                boss.hitFlash = 0.7f
                u.fireCooldown = if (u.kind == 0) 0.28f else 0.42f
                if (u.kind == 0) u.ammo--
                spawnFloatingDamage(boss.x, boss.type.height * 0.72f, boss.z, dmg.toInt(), isCrit = false, isSupport = true, label = null)
                tracers.add(TracerFx(u.x, 1.4f, u.z, boss.x, 1.4f, boss.z, 0.4f, 0.9f, 0.55f, 0.08f, 0.08f))
                if (boss.hp <= 0f) {
                    handleBossDefeated(boss)
                    if (!hasActiveRun || screen != AppScreen.GAMEPLAY) return
                }
            } else {
                val target = enemies.minByOrNull { dist2(u.x, u.z, it.x, it.z) }
                if (target != null && dist2(u.x, u.z, target.x, target.z) < 15f) {
                    u.yaw = atan2(target.x - u.x, target.z - u.z)
                    val dmg = if (u.kind == 0) 22f else 16f
                    target.hp -= dmg
                    target.hitFlash = 0.7f
                    u.fireCooldown = if (u.kind == 0) 0.26f else 0.4f
                    if (u.kind == 0) u.ammo--
                    spawnFloatingDamage(target.x, target.type.height * 0.78f, target.z, dmg.toInt(), isCrit = false, isSupport = true, label = null)
                    tracers.add(TracerFx(u.x, 1.2f, u.z, target.x, 1.1f, target.z, 0.4f, 0.9f, 0.55f, 0.08f, 0.08f))
                    if (target.hp <= 0f) handleEnemyDefeated(target, method = if (u.kind == 0) "TURRET" else "DRONE")
                }
            }
        }
    }

    private fun updateHazards(dt: Float) {
        toxicExposed = false
        val iter = hazards.iterator()
        while (iter.hasNext()) {
            val h = iter.next()
            h.timer -= dt
            if (h.timer <= 0f) {
                iter.remove()
                continue
            }
            if (h.tickCooldown > 0f) h.tickCooldown -= dt

            when (h.kind) {
                0 -> { // Toxic pool damages player
                    if (dist2(px, pz, h.x, h.z) < h.radius) {
                        toxicExposed = true
                        if (h.tickCooldown <= 0f) {
                            applyDamageToPlayer(8f, h.x, h.z)
                            h.tickCooldown = 0.7f
                        }
                    }
                }
                3 -> { // Electric trap arcs across enemies & slows boss
                    if (h.tickCooldown <= 0f) {
                        var triggered = false
                        // Snapshot list so handleEnemyDefeated removing from enemies never throws ConcurrentModificationException
                        for (e in enemies.toList()) {
                            if (dist2(e.x, e.z, h.x, h.z) < h.radius) {
                                e.hp -= 28f
                                e.stunTimer = 0.45f
                                e.hitFlash = 0.8f
                                spawnFloatingDamage(e.x, e.type.height * 0.75f, e.z, 28, isCrit = false, isSupport = true, label = "ARC")
                                triggered = true
                                if (e.hp <= 0f) handleEnemyDefeated(e, method = "ARC")
                            }
                        }
                        val b = activeBoss
                        if (b != null && dist2(b.x, b.z, h.x, h.z) < h.radius + 0.6f) {
                            b.hp -= 22f
                            b.hitFlash = 0.5f
                            spawnFloatingDamage(b.x, b.type.height * 0.68f, b.z, 22, isCrit = false, isSupport = true, label = "ARC")
                            triggered = true
                            if (b.hp <= 0f) {
                                handleBossDefeated(b)
                                if (!hasActiveRun || screen != AppScreen.GAMEPLAY) return
                            }
                        }
                        if (triggered) {
                            h.tickCooldown = 0.65f
                            spawnSparks(h.x, 0.35f, h.z, 0.4f, 0.85f, 1.0f, 5)
                        }
                    }
                }
            }
        }
    }

    private fun currentComboMultiplier(): Float = when {
        comboCount >= 10 -> 3.0f
        comboCount >= 8 -> 2.5f
        comboCount >= 5 -> 2.0f
        comboCount >= 3 -> 1.5f
        comboCount >= 2 -> 1.25f
        else -> 1.0f
    }

    private fun pushKillFeed(label: String, tag: String, isCrit: Boolean, isBoss: Boolean) {
        if (killFeedItems.size >= 3) killFeedItems.removeAt(0)
        killFeedItems.add(
            KillFeedFx(
                id = nextKillFeedId++,
                label = label,
                method = tag,
                isCrit = isCrit,
                isBoss = isBoss,
                life = 4.2f,
                maxLife = 4.2f
            )
        )
    }

    private fun detonateBarrel(barrel: PlasmaBarrel) {
        if (barrel.detonated) return
        barrel.detonated = true
        barrel.hp = 0f
        barrel.hitFlash = 0f
        val radius = 5.4f
        hazards.add(HazardZone(barrel.x, barrel.z, radius, kind = 4, timer = 0.68f, maxTimer = 0.68f))
        screenShake = maxOf(screenShake, 0.56f)
        audio?.playPlasmaExplosion()
        spawnSparks(barrel.x, 0.9f, barrel.z, 0.25f, 0.96f, 1.0f, 18)
        spawnSparks(barrel.x, 1.1f, barrel.z, 0.90f, 0.98f, 1.0f, 10)

        // AoE damage + cryo-freeze stun to regular enemies
        val blastDmg = 145f + wave * 12f
        val hitList = enemies.filter { dist2(it.x, it.z, barrel.x, barrel.z) <= radius }
        for (e in hitList) {
            e.hp -= blastDmg
            e.stunTimer = maxOf(e.stunTimer, 1.8f)
            e.hitFlash = 1f
            spawnFloatingDamage(
                x = e.x, y = e.type.height * 0.8f, z = e.z,
                amount = blastDmg.toInt(),
                isCrit = true,
                isSupport = true,
                label = "CRYO"
            )
            if (e.hp <= 0f) {
                handleEnemyDefeated(e, method = "PLASMA", isCrit = true)
            }
        }

        // Boss takes heavy plasma blast damage
        val boss = activeBoss
        if (boss != null && dist2(boss.x, boss.z, barrel.x, barrel.z) <= radius + boss.type.radius) {
            val bossDmg = 120f + wave * 8f
            boss.hp -= bossDmg
            boss.hitFlash = 1f
            spawnFloatingDamage(
                x = boss.x, y = boss.type.height * 0.72f, z = boss.z,
                amount = bossDmg.toInt(),
                isCrit = true,
                isSupport = true,
                label = "CRYO"
            )
            if (boss.hp <= 0f) {
                handleBossDefeated(boss)
                if (!hasActiveRun || screen != AppScreen.GAMEPLAY) return
            }
        }

        // Chain-detonate nearby cryo-plasma barrels
        val chainTargets = map.barrels.filter { !it.detonated && dist2(it.x, it.z, barrel.x, barrel.z) <= 5.2f }
        for (other in chainTargets) {
            if (!hasActiveRun || screen != AppScreen.GAMEPLAY) return
            detonateBarrel(other)
        }
    }

    private fun triggerExtractionAmbush() {
        isExtractionAmbush = true
        enemies.clear()
        enemiesToSpawn = 0
        isHordeEvent = false
        hordeTimeRemaining = 0f
        map.respawnBarrels()
        val bossType = BossType.THE_OVERLORD
        val hpScale = (1f + (wave / 5) * 0.25f) * settings.difficulty.hpMult
        val labOpen = map.doors.firstOrNull { it.id == "door_lab" }?.isOpen == true
        val spawnZ = if (labOpen) -13.5f else -5.0f
        activeBoss = BossEntity(
            type = bossType,
            x = 0f,
            z = spawnZ,
            yaw = 0f,
            hp = bossType.baseHp * hpScale,
            maxHp = bossType.baseHp * hpScale
        )
        bossIntroType = bossType
        bossIntroTimer = 3.0f
        screenShake = 0.62f
        audio?.musicState = 3
        audio?.playBossRoar()
        showAlert("FINAL OVERLORD AMBUSH // DEFEAT TO EXTRACT")
    }

    private fun handleEnemyDefeated(e: EnemyEntity, method: String = "KILL", isCrit: Boolean = false) {
        if (!enemies.remove(e)) return
        waveKills++
        totalKills++
        if (method == "HEADSHOT") {
            headshotsRun++
            headshotStreak++
        } else if (method == "PLASMA") {
            barrelKillsRun++
        }
        comboCount++
        comboTimer = comboWindowSec
        if (comboCount > bestComboRun) bestComboRun = comboCount
        when (comboCount) {
            3 -> audio?.playComboChime(1)
            5 -> audio?.playComboChime(2)
            8 -> audio?.playComboChime(3)
            10, 15, 20 -> audio?.playComboChime(4)
        }

        val mult = currentComboMultiplier() * settings.difficulty.creditMult
        val reward = (e.type.creditReward * mult).toInt().coerceAtLeast(10)
        credits += reward
        totalCreditsEarned += reward
        waveCreditsEarned += reward
        pushKillFeed(e.type.label, method, isCrit, isBoss = false)

        // Non-graphic containment dissolve cubes!
        spawnSparks(e.x, 1.0f, e.z, if (method == "PLASMA") 0.3f else 0.6f, 0.92f, if (method == "PLASMA") 1.0f else 0.65f, 8)
        if (Random.nextFloat() < 0.24f) {
            val kind = when {
                Random.nextFloat() < 0.55f -> 0 // credits
                Random.nextFloat() < 0.85f -> 1 // ammo
                else -> 2 // medkit
            }
            lootDrops.add(LootDrop(e.x, e.z, kind))
        }
    }

    private fun handleBossDefeated(boss: BossEntity) {
        activeBoss = null
        bossesDefeated++
        val bounty = (boss.type.bounty * settings.difficulty.creditMult).toInt()
        credits += bounty
        totalCreditsEarned += bounty
        waveCreditsEarned += bounty
        waveKills++
        totalKills++
        comboCount++
        comboTimer = comboWindowSec
        if (comboCount > bestComboRun) bestComboRun = comboCount
        pushKillFeed(boss.type.displayName, "BOUNTY", true, isBoss = true)
        spawnSparks(boss.x, 1.6f, boss.z, 1.0f, 0.72f, 0.25f, 18)

        // Final Extraction Ambush cleared -> Victory!
        if (isExtractionAmbush && boss.type == BossType.THE_OVERLORD) {
            audio?.playVictoryFanfare()
            handleRunEnd(isVictory = true)
            return
        }

        audio?.playPickup()
        bossDefeatBanner = BossDefeatBanner(
            bossName = boss.type.displayName,
            bountyCredits = bounty,
            unlockNote = "ARMORY ACCESS EXPANDED // WAVE PROGRESSION RESTORED"
        )
        bossDefeatTimer = 4.5f
        showAlert("${boss.type.displayName} NEUTRALIZED // +$bounty CR")
    }

    private fun updateLoot(dt: Float) {
        val iter = lootDrops.iterator()
        while (iter.hasNext()) {
            val l = iter.next()
            l.timer -= dt
            l.animPhase += dt * 4f
            if (l.timer <= 0f) {
                iter.remove()
                continue
            }
            if (dist2(px, pz, l.x, l.z) < 1.8f) {
                when (l.kind) {
                    0 -> {
                        val cr = 120
                        credits += cr
                        totalCreditsEarned += cr
                        waveCreditsEarned += cr
                        showToast("+$cr CR SALVAGED")
                    }
                    1 -> {
                        val ws = activeWeaponState()
                        if (ws != null) {
                            val def = GameCatalog.getWeapon(ws.defId)
                            setActiveWeaponState(ws.copy(reserveAmmo = (ws.reserveAmmo + def.magSize).coerceAtMost(def.maxReserve)))
                            showToast("+${def.magSize} AMMO (${def.name})")
                        }
                    }
                    2 -> {
                        medkitCount++
                        showToast("+1 FIELD MEDKIT")
                    }
                }
                audio?.playPickup()
                iter.remove()
            }
        }
    }

    private fun updateFx(dt: Float) {
        val ti = tracers.iterator()
        while (ti.hasNext()) {
            val t = ti.next()
            t.life -= dt
            if (t.life <= 0f) ti.remove()
        }
        val pi = particles.iterator()
        while (pi.hasNext()) {
            val p = pi.next()
            p.life -= dt
            if (p.life <= 0f) {
                pi.remove()
                continue
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt
            p.vy -= 4.5f * dt
        }
        val di = floatingDamages.iterator()
        while (di.hasNext()) {
            val d = di.next()
            d.life -= dt
            if (d.life <= 0f) {
                di.remove()
                continue
            }
            d.x += d.vx * dt
            d.y += d.vy * dt
            d.z += d.vz * dt
            d.vy *= (1f - dt * 2.2f).coerceAtLeast(0.2f)
        }
    }

    private fun spawnFloatingDamage(
        x: Float, y: Float, z: Float,
        amount: Int,
        isCrit: Boolean,
        isSupport: Boolean,
        label: String?
    ) {
        if (floatingDamages.size >= 24) {
            floatingDamages.removeAt(0)
        }
        val maxLife = if (isCrit) 1.05f else 0.78f
        floatingDamages.add(
            FloatingDamageFx(
                id = nextDamageId++,
                x = x + (Random.nextFloat() - 0.5f) * 0.28f,
                y = y,
                z = z + (Random.nextFloat() - 0.5f) * 0.28f,
                vx = (Random.nextFloat() - 0.5f) * 0.45f,
                vy = if (isCrit) 1.55f else 1.15f,
                vz = (Random.nextFloat() - 0.5f) * 0.45f,
                amount = amount,
                isCrit = isCrit,
                isSupport = isSupport,
                label = label,
                life = maxLife,
                maxLife = maxLife
            )
        )
    }

    private fun checkWaveCompletion() {
        if (!hasActiveRun || screen != AppScreen.GAMEPLAY) return
        val hordeSurvived = isHordeEvent && hordeTimeRemaining <= 0f
        val allCleared = activeBoss == null && enemiesToSpawn <= 0 && enemies.isEmpty()
        if (!hordeSurvived && !allCleared) return

        var bonusNote = "STANDARD WAVE CLEAR"
        if (hordeSurvived) {
            enemies.clear()
            enemiesToSpawn = 0
            credits += 2500
            totalCreditsEarned += 2500
            waveCreditsEarned += 2500
            refillAmmoAll()
            medkitCount++
            isHordeEvent = false
            bonusNote = "HORDE SURVIVED: +2,500 CR, FULL AMMO & MEDKIT"
        }

        val acc = if (shotsFiredWave > 0) (shotsHitWave * 100f / shotsFiredWave).coerceIn(0f, 100f) else 100f
        val grade = when {
            acc >= 72f -> "S-RANK"
            acc >= 52f -> "A-RANK"
            acc >= 35f -> "B-RANK"
            else -> "C-RANK"
        }
        val (wavesUntilBoss, nextBoss) = GameCatalog.nextBossInfo(wave)
        waveSummary = WaveSummaryUi(
            waveCleared = wave,
            nextWave = wave + 1,
            zombiesDefeated = waveKills,
            creditsEarned = waveCreditsEarned,
            accuracyPct = acc,
            grade = grade,
            bonusNote = bonusNote,
            nextThreatNote = "Hostile count +15%, infected HP +15%, faster flankers inbound.",
            wavesUntilBoss = wavesUntilBoss,
            nextBossName = nextBoss.displayName
        )

        // Auto-checkpoint to Slot 1 between waves
        onSaveRequested?.invoke(
            1, wave + 1, credits, hp.toInt(), maxHp.toInt(),
            primaryWeapon.defId, secondaryWeapon?.defId,
            medkitCount, trapCount, totalKills, settings.difficulty
        )

        screen = AppScreen.WAVE_TRANSITION
        isPaused = true
        firingInput = false
        moveX = 0f
        moveZ = 0f
        audio?.isPaused = true
        audio?.musicState = 0
        audio?.playPickup()
        emitSnapshot()
        rebuildRenderFrame()
    }

    private fun applyDamageToPlayer(amount: Float, srcX: Float? = null, srcZ: Float? = null) {
        if (amount <= 0f) return
        lastDamageTime = simTime
        var rem = amount
        if (shield > 0f) {
            val absorbed = rem.coerceAtMost(shield)
            shield -= absorbed
            rem -= absorbed
        }
        hp = (hp - rem).coerceAtLeast(0f)
        damageFlashAlpha = 0.85f
        screenShake = maxOf(screenShake, 0.34f)
        if (srcX != null && srcZ != null) {
            if (damageArcs.size >= 4) damageArcs.removeAt(0)
            damageArcs.add(DamageArc(srcX, srcZ, 1f))
        }
        audio?.playPlayerHurt()
    }

    private fun handleGameOver() = handleRunEnd(isVictory = false)

    private fun handleRunEnd(isVictory: Boolean) {
        val isRecord = wave > careerStats.bestWave
        val stats = GameOverStats(
            finalWave = wave,
            zombiesDefeated = totalKills,
            bossesDefeated = bossesDefeated,
            totalCreditsEarned = totalCreditsEarned,
            survivalTimeSec = survivalTimeSec.toInt(),
            bestWave = maxOf(careerStats.bestWave, wave),
            isNewRecord = isRecord,
            isVictory = isVictory,
            difficultyLabel = settings.difficulty.label,
            bestCombo = bestComboRun,
            headshots = headshotsRun,
            newMedals = emptyList()
        )
        gameOverStats = stats
        hasActiveRun = false
        isPaused = true
        backStack.clear()
        clearInputs()
        adsInput = false
        screen = AppScreen.GAME_OVER
        audio?.isPaused = true
        audio?.musicState = 0
        if (!isVictory) audio?.playAlertSiren()
        onRunFinished?.invoke(stats, barrelKillsRun, settings.difficulty)
        emitSnapshot()
        rebuildRenderFrame()
    }

    private fun spawnSparks(x: Float, y: Float, z: Float, r: Float, g: Float, b: Float, count: Int) {
        val cap = settings.graphicsQuality.drawParticles
        for (i in 0 until count) {
            if (particles.size >= cap) break
            particles.add(
                ParticleFx(
                    x = x, y = y, z = z,
                    vx = (Random.nextFloat() - 0.5f) * 3.8f,
                    vy = Random.nextFloat() * 3.2f + 0.6f,
                    vz = (Random.nextFloat() - 0.5f) * 3.8f,
                    size = 0.08f + Random.nextFloat() * 0.08f,
                    r = r, g = g, b = b,
                    life = 0.35f + Random.nextFloat() * 0.2f,
                    maxLife = 0.55f
                )
            )
        }
    }

    private fun resetRunData(initialCredits: Int, startWave: Int) {
        map.reset()
        simTime = 0f
        survivalTimeSec = 0f
        px = 0f
        pz = 2.5f
        yaw = 0f
        pitch = 0f
        hp = 100f
        maxHp = 100f
        shield = 0f
        stamina = 1f
        regenTier = 0
        credits = initialCredits
        totalCreditsEarned = initialCredits
        wave = startWave
        totalKills = 0
        bossesDefeated = 0
        damageUpgradeLevel = 1
        reloadUpgradeLevel = 1
        medkitCount = 2
        trapCount = 1
        isReloading = false
        reloadTimer = 0f
        activeSlotIndex = 0
        toxicExposed = false
        medicalPurchases.clear()
        ownedWeapons.clear()
        val p226 = WeaponState("p226", 1, 15, 120)
        val mk18 = WeaponState("mk18", 1, 30, 150)
        val m870 = WeaponState("m870", 1, 8, 32)
        ownedWeapons.addAll(listOf(p226, mk18, m870))
        primaryWeapon = mk18
        secondaryWeapon = m870
        enemies.clear()
        activeBoss = null
        hazards.clear()
        defenses.clear()
        tracers.clear()
        particles.clear()
        lootDrops.clear()
        waveSummary = null
        gameOverStats = null
        bossDefeatBanner = null
        bossDefeatTimer = 0f
        bossIntroBannerReset()
        adsInput = false
        adsBlend = 0f
        screenShake = 0f
        footstepAccum = 0f
        lastHitWasCrit = false
        damageArcs.clear()
        floatingDamages.clear()
        killFeedItems.clear()
        comboCount = 0
        comboTimer = 0f
        bestComboRun = 0
        headshotStreak = 0
        headshotsRun = 0
        barrelKillsRun = 0
        isExtractionAmbush = false
        heartbeatTimer = 0.8f
        lowHpPulse = 0f
        lootToast = null
        alertBanner = null
    }

    private fun bossIntroBannerReset() {
        bossIntroTimer = 0f
        bossIntroType = null
    }

    private fun refillAmmoAll() {
        val pd = GameCatalog.getWeapon(primaryWeapon.defId)
        primaryWeapon = primaryWeapon.copy(reserveAmmo = pd.maxReserve, ammoInMag = pd.magSize)
        secondaryWeapon?.let {
            val sd = GameCatalog.getWeapon(it.defId)
            secondaryWeapon = it.copy(reserveAmmo = sd.maxReserve, ammoInMag = sd.magSize)
        }
    }

    private fun activeWeaponState(): WeaponState? = if (activeSlotIndex == 0) primaryWeapon else secondaryWeapon

    private fun setActiveWeaponState(state: WeaponState) {
        if (activeSlotIndex == 0) primaryWeapon = state else secondaryWeapon = state
        val idx = ownedWeapons.indexOfFirst { it.defId == state.defId }
        if (idx >= 0) ownedWeapons[idx] = state
    }

    private fun showToast(msg: String) {
        lootToast = msg
        lootToastTimer = 2.4f
    }

    private fun showAlert(msg: String) {
        alertBanner = msg
        alertBannerTimer = 3.2f
    }

    private fun dist2(ax: Float, az: Float, bx: Float, bz: Float): Float {
        val dx = ax - bx
        val dz = az - bz
        return sqrt(dx * dx + dz * dz)
    }

    private fun buildBackpackList(): List<BackpackEntry> {
        val list = mutableListOf<BackpackEntry>()
        for (w in ownedWeapons) {
            if (w.defId != primaryWeapon.defId && w.defId != secondaryWeapon?.defId) {
                val def = GameCatalog.getWeapon(w.defId)
                list.add(
                    BackpackEntry(
                        id = "weap_${w.defId}",
                        title = def.name,
                        kind = "WEAPON // ${def.rarity}",
                        quantityLabel = "${w.ammoInMag}/${w.reserveAmmo}",
                        description = def.description,
                        weaponDefId = w.defId
                    )
                )
            }
        }
        if (medkitCount > 0) {
            list.add(
                BackpackEntry(
                    id = "med_first_aid",
                    title = "FIRST AID KIT",
                    kind = "MEDICAL // UNCOMMON",
                    quantityLabel = "x$medkitCount",
                    description = "Restores 50 HP via quick-slot [4].",
                    medicalType = MedicalItemType.FIRST_AID_KIT
                )
            )
        }
        if (trapCount > 0) {
            list.add(
                BackpackEntry(
                    id = "def_electric_trap",
                    title = "ELECTRIC SHOCK TRAP",
                    kind = "DEFENSE // RARE",
                    quantityLabel = "x$trapCount",
                    description = "Deployable high-voltage grid for choke points via [5].",
                    defenseType = DefenseItemType.ELECTRIC_TRAP
                )
            )
        }
        list.add(
            BackpackEntry(
                id = "ammo_reserve",
                title = "ACTIVE RESERVE PACK",
                kind = "AMMUNITION // COMMON",
                quantityLabel = "${primaryWeapon.reserveAmmo + (secondaryWeapon?.reserveAmmo ?: 0)} RDS",
                description = "Total spare kinetic rounds carried for equipped loadout."
            )
        )
        return list
    }

    private fun emitSnapshot() {
        val activeObj = map.objectives.firstOrNull { !it.completed }?.label ?: "ALL OBJECTIVES SECURED"
        val objDone = map.objectives.count { it.completed }
        val activeWeap = activeWeaponState() ?: primaryWeapon
        val activeDef = GameCatalog.getWeapon(activeWeap.defId)
        val totalReload = GameCatalog.effectiveReloadSec(activeDef, reloadUpgradeLevel)
        val reloadProg = if (isReloading) (1f - (reloadTimer / totalReload)).coerceIn(0f, 1f) else 0f

        val bossUi = activeBoss?.let {
            ActiveBossUi(
                type = it.type,
                hp = it.hp.coerceAtLeast(0f),
                maxHp = it.maxHp,
                phase = it.phase,
                activeAbilityLabel = if (it.chargeTimer > 0f) "BULL RUSH" else it.type.primaryAbility,
                isTelegraphing = it.telegraphTimer > 0f,
                distanceMeters = dist2(px, pz, it.x, it.z)
            )
        }

        val (_, nextBoss) = GameCatalog.nextBossInfo(wave)

        _uiState.value = GameUiSnapshot(
            screen = screen,
            hasActiveRun = hasActiveRun,
            isPaused = isPaused,
            wave = wave,
            enemiesRemaining = if (activeBoss != null) 1 else enemies.size + enemiesToSpawn,
            totalWaveEnemies = totalWaveEnemies.coerceAtLeast(1),
            intermissionSec = intermissionTimer.toInt(),
            isHordeEvent = isHordeEvent,
            hordeTimeRemainingSec = hordeTimeRemaining.toInt(),
            hordeSwarmCount = enemies.size + enemiesToSpawn,
            hp = hp.toInt(),
            maxHp = maxHp.toInt(),
            shield = shield.toInt(),
            maxShield = maxShield.toInt(),
            stamina = stamina,
            credits = credits,
            totalCreditsEarned = totalCreditsEarned,
            totalKills = totalKills,
            bossesDefeated = bossesDefeated,
            survivalTimeSec = survivalTimeSec.toInt(),
            medkitCount = medkitCount,
            trapCount = trapCount,
            activeTurrets = defenses.count { it.kind == 0 },
            maxTurrets = 2,
            droneActive = defenses.any { it.kind == 1 },
            barricadeCount = map.barricades.count { it.isActive },
            ammoStationCount = defenses.count { it.kind == 2 },
            activeSlotIndex = activeSlotIndex,
            primaryWeapon = primaryWeapon,
            secondaryWeapon = secondaryWeapon,
            ownedWeapons = ownedWeapons.toList(),
            backpack = buildBackpackList(),
            medicalPurchases = medicalPurchases.toMap(),
            damageUpgradeLevel = damageUpgradeLevel,
            reloadUpgradeLevel = reloadUpgradeLevel,
            isReloading = isReloading,
            reloadProgress = reloadProg,
            isAds = adsInput,
            adsBlend = adsBlend,
            hitMarkerAlpha = hitMarkerAlpha,
            lastHitWasCrit = lastHitWasCrit,
            damageFlashAlpha = damageFlashAlpha,
            damageIndicators = damageArcs.map { arc ->
                val toX = arc.srcX - px
                val toZ = arc.srcZ - pz
                val fwdX = sin(yaw)
                val fwdZ = -cos(yaw)
                val rightX = cos(yaw)
                val rightZ = sin(yaw)
                val dotFwd = toX * fwdX + toZ * fwdZ
                val dotRight = toX * rightX + toZ * rightZ
                DamageIndicatorUi(atan2(dotRight, dotFwd), arc.alpha.coerceIn(0f, 1f))
            },
            floatingDamages = projectFloatingDamages(),
            toxicExposure = toxicExposed,
            currentRoomName = map.roomNameAt(px, pz),
            interactionPrompt = interactionPrompt,
            lootToast = lootToast,
            alertBanner = alertBanner,
            bossProximityPct = GameCatalog.bossProximityPct(wave),
            upcomingBossName = nextBoss.displayName,
            activeBoss = bossUi,
            bossIntroBanner = bossIntroType?.let { bt ->
                val alpha = when {
                    bossIntroTimer > 2.3f -> ((2.9f - bossIntroTimer) / 0.6f).coerceIn(0f, 1f)
                    bossIntroTimer < 0.6f -> (bossIntroTimer / 0.6f).coerceIn(0f, 1f)
                    else -> 1f
                }
                BossIntroBanner(bt, alpha)
            },
            bossDefeatBanner = bossDefeatBanner,
            waveSummary = waveSummary,
            gameOverStats = gameOverStats,
            objective = ObjectiveStatusUi(
                completed = objDone,
                total = map.objectives.size,
                activeLabel = activeObj,
                lockedRoomsRemaining = map.lockedDoorCount()
            ),
            settings = settings,
            careerStats = careerStats,
            savedRuns = savedRuns,
            comboCount = comboCount,
            comboMultiplier = currentComboMultiplier(),
            comboTimeFraction = (comboTimer / comboWindowSec).coerceIn(0f, 1f),
            headshotStreak = headshotStreak,
            killFeed = killFeedItems.map {
                KillFeedEntry(
                    id = it.id,
                    label = it.label,
                    tag = it.method,
                    isCrit = it.isCrit,
                    isBoss = it.isBoss,
                    alpha = (it.life / it.maxLife).coerceIn(0f, 1f).let { frac -> if (frac < 0.3f) frac / 0.3f else 1f }
                )
            },
            isExtractionAmbush = isExtractionAmbush,
            lowHpPulse = lowHpPulse,
            minimapPlayerX = px,
            minimapPlayerZ = pz,
            minimapPlayerYaw = yaw,
            minimapEnemies = enemies.map { it.x to it.z },
            minimapBossPos = activeBoss?.let { it.x to it.z },
            minimapWalls = map.staticWalls.map { MinimapRect(it.minX, it.minZ, it.maxX, it.maxZ, it.tag == "crate") },
            minimapDoors = map.doors.map { MinimapDoor(it.box.minX, it.box.minZ, it.box.maxX, it.box.maxZ, it.isOpen) },
            minimapObjectives = map.objectives.map { MinimapObjective(it.x, it.z, it.completed) },
            minimapResupply = map.resupplyStations.map { Triple(it.x, it.z, it.usesLeft > 0) },
            minimapHazards = hazards.filter { it.kind == 0 }.map { Triple(it.x, it.z, it.radius) },
            minimapBarrels = map.barrels.filter { !it.detonated }.map { it.x to it.z }
        )
    }

    private fun rebuildRenderFrame() {
        val activeWeap = activeWeaponState() ?: primaryWeapon
        val def = GameCatalog.getWeapon(activeWeap.defId)
        val cHex = def.colorHex
        val wR = ((cHex shr 16) and 0xFF) / 255f
        val wG = ((cHex shr 8) and 0xFF) / 255f
        val wB = (cHex and 0xFF) / 255f
        val totalRel = GameCatalog.effectiveReloadSec(def, reloadUpgradeLevel)
        val reloadDip = if (isReloading) sin((1f - reloadTimer / totalRel) * PI).toFloat() else 0f

        val adsZoomMult = when (activeWeap.defId) {
            "ax50" -> 0.44f
            "mk18", "xr9" -> 0.68f
            else -> 0.78f
        }
        val effectiveFov = settings.fovDeg * (1f - adsBlend * (1f - adsZoomMult))
        val shakeX = sin(simTime * 57f) * screenShake * 0.06f
        val shakeY = cos(simTime * 63f) * screenShake * 0.045f

        currentRenderFrame = RenderFrame(
            camX = px + shakeX,
            camY = 1.62f + sin(walkPhase) * (0.045f * (1f - adsBlend * 0.7f)) + shakeY,
            camZ = pz,
            yaw = yaw + sin(simTime * 49f) * screenShake * 0.012f,
            pitch = pitch + cos(simTime * 43f) * screenShake * 0.010f,
            fovDeg = effectiveFov,
            fogEnd = settings.graphicsQuality.fogEnd,
            simTime = simTime,
            isHorde = isHordeEvent,
            isBoss = activeBoss != null,
            isPaused = isPaused,
            recoilKick = recoilKick,
            reloadDip = reloadDip,
            muzzleFlash = muzzleFlash,
            adsBlend = adsBlend,
            screenShake = screenShake,
            activeWeaponId = activeWeap.defId,
            weaponColorR = wR,
            weaponColorG = wG,
            weaponColorB = wB,
            walkBob = sin(walkPhase * 0.5f) * 0.018f * (1f - adsBlend * 0.75f),
            staticWalls = map.staticWalls,
            doors = map.doors.map { RenderDoor(it.box, it.isOpen) },
            barricades = map.barricades.filter { it.isActive }.map { RenderBarricade(it.box, it.hp / it.maxHp) },
            enemies = enemies.map {
                RenderEnemy(
                    x = it.x, z = it.z, yaw = it.yaw,
                    type = it.type,
                    hpFraction = (it.hp / it.maxHp).coerceIn(0f, 1f),
                    hitFlash = it.hitFlash,
                    animPhase = it.animPhase,
                    stunned = it.stunTimer > 0f
                )
            },
            boss = activeBoss?.let {
                RenderBoss(
                    x = it.x, z = it.z, yaw = it.yaw,
                    type = it.type,
                    hpFraction = (it.hp / it.maxHp).coerceIn(0f, 1f),
                    hitFlash = it.hitFlash,
                    animPhase = it.animPhase,
                    telegraphing = it.telegraphTimer > 0f,
                    telegraphProgress = if (it.telegraphTimer > 0f && it.telegraphMax > 0f) {
                        (1f - it.telegraphTimer / it.telegraphMax).coerceIn(0f, 1f)
                    } else 0f,
                    pendingAbility = it.pendingAbility,
                    charging = it.chargeTimer > 0f,
                    chargeDirX = it.chargeDirX,
                    chargeDirZ = it.chargeDirZ,
                    phase = it.phase
                )
            },
            hazards = hazards.map {
                RenderHazard(it.x, it.z, it.radius, it.kind, (it.timer / it.maxTimer).coerceIn(0f, 1f))
            },
            defenses = defenses.map { RenderDefense(it.x, it.z, it.yaw, it.kind, it.animPhase) },
            tracers = tracers.map {
                RenderTracer(it.x1, it.y1, it.z1, it.x2, it.y2, it.z2, it.r, it.g, it.b, (it.life / it.maxLife).coerceIn(0f, 1f), it.width)
            },
            particles = particles.map {
                RenderParticle(it.x, it.y, it.z, it.size, it.r, it.g, it.b, (pLifeAlpha(it)))
            },
            loot = lootDrops.map { RenderLoot(it.x, it.z, it.kind, it.animPhase) },
            objectives = map.objectives.map { RenderObjective(it.x, it.z, it.completed, it.progress) },
            resupplyPositions = map.resupplyStations.map { Triple(it.x, it.z, it.usesLeft > 0 && it.cooldownSec <= 0f) },
            barrels = map.barrels.filter { !it.detonated }.map { RenderBarrel(it.x, it.z, (it.hp / it.maxHp).coerceIn(0f, 1f), it.hitFlash) }
        )
    }

    private fun projectFloatingDamages(): List<FloatingDamageUi> {
        if (floatingDamages.isEmpty()) return emptyList()
        val activeWeap = activeWeaponState() ?: primaryWeapon
        val adsZoomMult = when (activeWeap.defId) {
            "ax50" -> 0.44f
            "mk18", "xr9" -> 0.68f
            else -> 0.78f
        }
        val effectiveFov = (settings.fovDeg * (1f - adsBlend * (1f - adsZoomMult))).coerceIn(28f, 100f)
        val camY = 1.62f + sin(walkPhase) * (0.045f * (1f - adsBlend * 0.7f))
        val cosP = cos(pitch)
        val lookX = px + sin(yaw) * cosP
        val lookY = camY + sin(pitch)
        val lookZ = pz - cos(yaw) * cosP

        Matrix.perspectiveM(projM, 0, effectiveFov, viewportAspect, 0.1f, 80f)
        Matrix.setLookAtM(viewM, 0, px, camY, pz, lookX, lookY, lookZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpM, 0, projM, 0, viewM, 0)

        val out = ArrayList<FloatingDamageUi>(floatingDamages.size)
        for (d in floatingDamages) {
            worldVec[0] = d.x
            worldVec[1] = d.y
            worldVec[2] = d.z
            worldVec[3] = 1f
            Matrix.multiplyMV(clipVec, 0, vpM, 0, worldVec, 0)
            val w = clipVec[3]
            if (w <= 0.1f) continue
            val ndcX = clipVec[0] / w
            val ndcY = clipVec[1] / w
            val sx = ndcX * 0.5f + 0.5f
            val sy = 0.5f - ndcY * 0.5f
            if (sx !in -0.05f..1.05f || sy !in -0.05f..1.05f) continue

            val progress = (1f - d.life / d.maxLife).coerceIn(0f, 1f)
            val popScale = if (progress < 0.16f) {
                (1.42f - progress * 2.5f) * (if (d.isCrit) 1.18f else 1f)
            } else {
                if (d.isCrit) 1.12f else 1.0f
            }
            val alpha = if (progress > 0.62f) {
                ((1f - progress) / 0.38f).coerceIn(0f, 1f)
            } else 1f
            out.add(
                FloatingDamageUi(
                    id = d.id,
                    screenX = sx,
                    screenY = sy,
                    amount = d.amount,
                    isCrit = d.isCrit,
                    isSupport = d.isSupport,
                    label = d.label,
                    alpha = alpha,
                    scale = popScale
                )
            )
        }
        return out
    }

    private fun pLifeAlpha(p: ParticleFx): Float = (p.life / p.maxLife).coerceIn(0f, 1f)
}
