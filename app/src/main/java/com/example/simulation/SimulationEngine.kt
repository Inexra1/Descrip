package com.example.simulation

import com.example.core.AudioEngine
import com.example.data.ActiveBossUi
import com.example.data.AppScreen
import com.example.data.BackpackEntry
import com.example.data.BossDefeatBanner
import com.example.data.BossIntroBanner
import com.example.data.BossType
import com.example.data.CareerStats
import com.example.data.CheckpointSnapshot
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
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
    private var velX = 0f
    private var velZ = 0f
    private var yaw = 0f // 0 = looking north (-Z)
    private var pitch = 0f
    private var recoilPitchOffset = 0f
    private var hp = 100f
    private var maxHp = 100f
    private var shield = 0f
    private var maxShield = 60f
    private var stamina = 1f
    private var walkPhase = 0f
    private var lastDamageTime = -10f
    private var toxicExposed = false
    private var regenTier = 0
    private var isSprintingActive = false

    // Tactical dash & melee shove
    private var dashTimer = 0f
    private var dashCooldown = 0f
    private val dashDuration = 0.20f
    private val dashCooldownMax = 1.65f
    private var dashDirX = 0f
    private var dashDirZ = -1f
    private var invulnTimer = 0f
    private var meleeCooldown = 0f
    private val meleeCooldownMax = 0.85f
    private var meleeSwingTimer = 0f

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
    private var primaryWeapon = WeaponState("mk18", 1, 30, 180)
    private var secondaryWeapon: WeaponState? = WeaponState("m870", 1, 8, 40)
    private val ownedWeapons = mutableListOf<WeaponState>()
    private val medicalPurchases = mutableMapOf<MedicalItemType, Int>()
    private var medkitCount = 2
    private var trapCount = 1
    private var grenadeCount = 2
    private var damageUpgradeLevel = 1
    private var reloadUpgradeLevel = 1

    // Gunfeel
    private var fireCooldown = 0f
    private var isReloading = false
    private var reloadTimer = 0f
    private var reloadTotalSec = 1.5f
    private var activeReloadAttempted = false
    private var isMagOverclocked = false
    private var swapAnimTimer = 0f
    private var overchargeTimer = 0f
    private var recoilKick = 0f
    private var muzzleFlash = 0f
    private var hitMarkerAlpha = 0f
    private var lastHitWasCrit = false
    private var damageFlashAlpha = 0f
    private var screenShake = 0f
    @Volatile private var adsInput = false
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
    private var pendingExtractionAmbush = false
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
        var telegraphTargetX: Float = x,
        var telegraphTargetZ: Float = z,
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
        var x: Float,
        var z: Float,
        val kind: Int, // 0=credits, 1=ammo, 2=medkit, 3=overcharge
        var timer: Float = 22f,
        var animPhase: Float = 0f
    )

    private class ThrownGrenade(
        var x: Float,
        var y: Float,
        var z: Float,
        var vx: Float,
        var vy: Float,
        var vz: Float,
        var timer: Float = 0.85f,
        val maxTimer: Float = 0.85f,
        var spin: Float = 0f
    )

    private val enemies = mutableListOf<EnemyEntity>()
    private var activeBoss: BossEntity? = null
    private val hazards = mutableListOf<HazardZone>()
    private val defenses = mutableListOf<DefenseUnit>()
    private val grenades = mutableListOf<ThrownGrenade>()
    private val tracers = mutableListOf<TracerFx>()
    private val particles = mutableListOf<ParticleFx>()
    private val lootDrops = mutableListOf<LootDrop>()
    private val damageArcs = mutableListOf<DamageArc>()
    private val floatingDamages = mutableListOf<FloatingDamageFx>()
    private var nextDamageId = 1
    @Volatile private var viewportAspect = 16f / 9f

    // Fixed-timestep accumulator (see step()/stepFixed()): frame deltas are consumed
    // in identical FIXED_DT substeps regardless of display refresh rate.
    private var accumulator = 0f

    fun setViewportAspect(aspect: Float) {
        viewportAspect = aspect.coerceIn(0.5f, 4.0f)
    }

    companion object {
        // Haptic feedback kinds passed to hapticFeedback (see emitHaptic)
        const val HAPTIC_FIRE = 0
        const val HAPTIC_DAMAGE = 1
        const val HAPTIC_IMPACT = 2
        const val HAPTIC_BOSS = 3

        /** Movement stick deadzone: inputs with magnitude below this are treated as centered. */
        const val MOVE_DEADZONE = 0.08f

        /** Fixed simulation quantum: every gameplay update runs in identical 1/60s steps. */
        const val FIXED_DT = 1f / 60f
        /** Largest frame delta fed into the accumulator per rendered frame (hitch guard). */
        const val MAX_FRAME_DT = 0.1f
        /** Spiral-of-death guard: at most this many fixed substeps per rendered frame. */
        const val MAX_SUBSTEPS = 5
    }

    // Published immutable flows
    private val _uiState = MutableStateFlow(GameUiSnapshot())
    val uiState: StateFlow<GameUiSnapshot> = _uiState.asStateFlow()

    @Volatile var currentRenderFrame: RenderFrame = RenderFrame(staticWalls = map.staticWalls)
        private set

    var onRunFinished: ((GameOverStats, Int, DifficultyLevel) -> Unit)? = null
    var onSaveRequested: ((Int, CheckpointSnapshot) -> Unit)? = null

    /**
     * Optional device haptics sink (kind = HAPTIC_*), owned by MainActivity.
     * Null in headless unit tests; emitHaptic is then a no-op. Also gated by
     * settings.hapticsEnabled and rate-limited on the simulation clock.
     */
    var hapticFeedback: ((Int) -> Unit)? = null
    private var lastHapticSimTime = -1f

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
        difficulty: DifficultyLevel,
        kills: Int = 0,
        // Schema v2 progress (all defaulted: legacy v1 saves load with fresh wing/loadout state)
        grenades: Int = 2,
        primaryLevel: Int = 1,
        primaryAmmoInMag: Int = -1,
        primaryReserveAmmo: Int = -1,
        secondaryLevel: Int = 1,
        secondaryAmmoInMag: Int = -1,
        secondaryReserveAmmo: Int = -1,
        ownedWeaponsSaved: List<WeaponState> = emptyList(),
        openDoorIds: Set<String> = emptySet(),
        completedObjectiveIds: Set<String> = emptySet(),
        barricadeHp: Map<String, Float> = emptyMap(),
        damageUpgradeLevelSaved: Int = 1,
        reloadUpgradeLevelSaved: Int = 1,
        medicalPurchasesSaved: Map<MedicalItemType, Int> = emptyMap(),
        shieldSaved: Int = 0,
        activeSlotIndexSaved: Int = 0,
        pendingAmbushSaved: Boolean = false,
        ambushActiveSaved: Boolean = false
    ) {
        synchronized(lock) {
            val save = savedRuns.firstOrNull { it.slotId == slotId } ?: return
            audio?.playUiClick()
            clearInputs()
            backStack.clear()
            settings = settings.copy(difficulty = difficulty)
            resetRunData(initialCredits = save.credits, startWave = save.wave)
            totalKills = kills.coerceAtLeast(0)
            maxHp = save.maxHp.toFloat().coerceAtLeast(100f)
            hp = save.hp.toFloat().coerceIn(25f, maxHp)
            if (medicalPurchasesSaved.isNotEmpty()) {
                medicalPurchasesSaved.forEach { (type, count) ->
                    val clamped = count.coerceIn(0, type.maxPurchases)
                    if (clamped > 0) medicalPurchases[type] = clamped
                }
                regenTier = medicalPurchases[MedicalItemType.REGEN_BOOSTER] ?: 0
            } else {
                // Legacy v1 fallback: infer only the max-HP upgrades from saved maxHp
                val inferredHpUpgrades = ((maxHp - 100f) / 25f).toInt().coerceIn(0, MedicalItemType.MAX_HP_UPGRADE.maxPurchases)
                if (inferredHpUpgrades > 0) {
                    medicalPurchases[MedicalItemType.MAX_HP_UPGRADE] = inferredHpUpgrades
                }
            }
            shield = shieldSaved.toFloat().coerceIn(0f, maxShield)
            damageUpgradeLevel = damageUpgradeLevelSaved.coerceIn(1, 5)
            reloadUpgradeLevel = reloadUpgradeLevelSaved.coerceIn(1, 4)

            fun restoredState(defId: String, level: Int, ammoInMag: Int, reserveAmmo: Int): WeaponState {
                val def = GameCatalog.getWeapon(defId)
                return WeaponState(
                    defId = def.id,
                    level = level.coerceIn(1, 5),
                    ammoInMag = (if (ammoInMag < 0) def.magSize else ammoInMag).coerceIn(0, def.magSize),
                    reserveAmmo = (if (reserveAmmo < 0) def.maxReserve else reserveAmmo).coerceIn(0, def.maxReserve)
                )
            }

            val pDef = GameCatalog.getWeapon(primaryId)
            val pState = restoredState(pDef.id, primaryLevel, primaryAmmoInMag, primaryReserveAmmo)
            val sState = secondaryId
                ?.takeIf { it.isNotBlank() && it != pDef.id }
                ?.let { restoredState(it, secondaryLevel, secondaryAmmoInMag, secondaryReserveAmmo) }

            if (ownedWeaponsSaved.isNotEmpty()) {
                // Restore the full arsenal (levels + ammo) exactly as saved, de-duplicated by id
                ownedWeapons.clear()
                ownedWeaponsSaved.forEach { savedState ->
                    if (GameCatalog.weaponById.containsKey(savedState.defId) &&
                        ownedWeapons.none { it.defId == savedState.defId }
                    ) {
                        ownedWeapons.add(
                            restoredState(savedState.defId, savedState.level, savedState.ammoInMag, savedState.reserveAmmo)
                        )
                    }
                }
                if (ownedWeapons.none { it.defId == pState.defId }) ownedWeapons.add(pState)
                if (sState != null && ownedWeapons.none { it.defId == sState.defId }) ownedWeapons.add(sState)
                primaryWeapon = ownedWeapons.first { it.defId == pState.defId }
                secondaryWeapon = sState?.let { ss -> ownedWeapons.first { it.defId == ss.defId } }
            } else {
                primaryWeapon = pState
                if (ownedWeapons.none { it.defId == pState.defId }) {
                    ownedWeapons.add(pState)
                } else {
                    val idx = ownedWeapons.indexOfFirst { it.defId == pState.defId }
                    ownedWeapons[idx] = pState
                }
                secondaryWeapon = sState
                if (sState != null && ownedWeapons.none { it.defId == sState.defId }) {
                    ownedWeapons.add(sState)
                }
            }
            activeSlotIndex = if (secondaryWeapon != null && activeSlotIndexSaved == 1) 1 else 0
            medkitCount = medkits.coerceAtLeast(0)
            trapCount = traps.coerceAtLeast(0)
            grenadeCount = grenades.coerceAtLeast(0)

            // Restore wing progress wiped by resetRunData()/map.reset() above
            for (d in map.doors) {
                if (d.id in openDoorIds) d.isOpen = true
            }
            for (o in map.objectives) {
                if (o.id in completedObjectiveIds) {
                    o.completed = true
                    o.progress = 1f
                }
            }
            if ("obj_relay_a" in completedObjectiveIds) {
                map.doors.firstOrNull { it.id == "door_lab" }?.isOpen = true
            }
            for (b in map.barricades) {
                barricadeHp[b.id]?.let { b.hp = it.coerceIn(0f, b.maxHp) }
            }

            hasActiveRun = true
            screen = AppScreen.GAMEPLAY
            isPaused = false
            audio?.isPaused = false
            startWave(save.wave, forceHorde = false)
            // Ambush continuity: re-arm a deferred ambush, or respawn the ambush Overlord directly
            if (ambushActiveSaved) {
                triggerExtractionAmbush()
            } else if (pendingAmbushSaved && GameCatalog.bossForWave(save.wave) != null) {
                pendingExtractionAmbush = true
            }
            showAlert("SLOT %02d LOADED // WAVE %02d".format(slotId, save.wave))
            emitSnapshot()
            rebuildRenderFrame()
        }
    }

    /** Builds the full v2 checkpoint payload for [saveWave] from live engine state. */
    private fun buildCheckpointSnapshot(saveWave: Int): CheckpointSnapshot =
        CheckpointSnapshot(
            wave = saveWave,
            credits = credits,
            hp = hp.toInt().coerceAtLeast(1),
            maxHp = maxHp.toInt().coerceAtLeast(1),
            primaryWeapon = primaryWeapon,
            secondaryWeapon = secondaryWeapon,
            medkits = medkitCount,
            traps = trapCount,
            kills = totalKills,
            difficulty = settings.difficulty,
            grenades = grenadeCount,
            shield = shield.toInt().coerceAtLeast(0),
            activeSlotIndex = activeSlotIndex,
            ownedWeapons = ownedWeapons.toList(),
            damageUpgradeLevel = damageUpgradeLevel,
            reloadUpgradeLevel = reloadUpgradeLevel,
            medicalPurchases = medicalPurchases.toMap(),
            openDoorIds = map.doors.filter { it.isOpen }.map { it.id }.toSet(),
            completedObjectiveIds = map.objectives.filter { it.completed }.map { it.id }.toSet(),
            barricadeHp = map.barricades.associate { it.id to it.hp },
            pendingExtractionAmbush = pendingExtractionAmbush,
            extractionAmbushActive = isExtractionAmbush
        )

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
            // A checkpoint resumes at the START of a wave, not mid-combat: live enemies,
            // boss HP and player position are never persisted. Wing/loadout progress is.
            // Pause menu saves the CURRENT wave; wave-transition saves the NEXT wave,
            // matching the auto-checkpoint written by checkWaveCompletion().
            val saveWave = when {
                !hasActiveRun -> {
                    showToast("NO ACTIVE RUN TO SAVE")
                    emitSnapshot()
                    return
                }
                screen == AppScreen.PAUSE_MENU -> wave
                screen == AppScreen.WAVE_TRANSITION -> wave + 1
                else -> {
                    showToast("CHECKPOINT AVAILABLE WHEN PAUSED OR BETWEEN WAVES")
                    emitSnapshot()
                    return
                }
            }
            val safeSlot = slotId.coerceIn(1, 3)
            onSaveRequested?.invoke(safeSlot, buildCheckpointSnapshot(saveWave))
            showToast("SLOT %02d SAVED // WAVE %02d".format(safeSlot, saveWave))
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
        if (x == 0f && z == 0f) {
            moveX = 0f
            moveZ = 0f
            return
        }
        synchronized(lock) {
            if (isPaused || screen != AppScreen.GAMEPLAY) return
            // Vector clamp + deadzone: magnitude > 1 (e.g. full diagonal) is normalized
            // so diagonals are never faster than straight movement, and sub-deadzone
            // stick noise is treated as centered (no drift/jitter at rest).
            val len = sqrt(x * x + z * z)
            if (len < MOVE_DEADZONE) {
                moveX = 0f
                moveZ = 0f
                return
            }
            val scale = if (len > 1f) 1f / len else 1f
            moveX = x * scale
            moveZ = z * scale
        }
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
        synchronized(lock) {
            if (isPaused || screen != AppScreen.GAMEPLAY) return
            sprintInput = active
            if (active) adsInput = false
        }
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
            if (isPaused || screen != AppScreen.GAMEPLAY) return
            val weap = activeWeaponState() ?: return
            val def = GameCatalog.getWeapon(weap.defId)
            // Active Tactical Reload sweet-spot check!
            if (isReloading) {
                if (activeReloadAttempted) return
                val prog = (1f - (reloadTimer / reloadTotalSec.coerceAtLeast(0.1f))).coerceIn(0f, 1f)
                activeReloadAttempted = true
                if (prog in 0.42f..0.72f) {
                    isReloading = false
                    reloadTimer = 0f
                    val needed = def.magSize - weap.ammoInMag
                    val take = needed.coerceAtMost(weap.reserveAmmo)
                    setActiveWeaponState(weap.copy(ammoInMag = weap.ammoInMag + take, reserveAmmo = weap.reserveAmmo - take))
                    isMagOverclocked = true
                    audio?.playActiveReloadSuccess()
                    showToast("PERFECT RELOAD // +20% DMG MAG")
                    rebuildRenderFrame()
                    emitSnapshot()
                } else {
                    audio?.playUiClick()
                    showToast("RELOAD SYNC MISSED")
                    emitSnapshot()
                }
                return
            }
            if (weap.ammoInMag >= def.magSize || weap.reserveAmmo <= 0) return
            isReloading = true
            activeReloadAttempted = false
            isMagOverclocked = false
            adsInput = false
            reloadTotalSec = GameCatalog.effectiveReloadSec(def, reloadUpgradeLevel)
            reloadTimer = reloadTotalSec
            audio?.playReload()
            emitSnapshot()
        }
    }

    fun triggerSwapWeapon() {
        synchronized(lock) {
            if (isPaused || screen != AppScreen.GAMEPLAY) return
            if (secondaryWeapon == null) return
            selectWeaponSlot(if (activeSlotIndex == 0) 1 else 0)
        }
    }

    fun selectWeaponSlot(slotIndex: Int) {
        synchronized(lock) {
            if (isPaused || screen != AppScreen.GAMEPLAY) return
            val clamped = if (slotIndex == 1 && secondaryWeapon != null) 1 else 0
            if (activeSlotIndex == clamped) return
            activeSlotIndex = clamped
            isReloading = false
            activeReloadAttempted = false
            isMagOverclocked = false
            adsInput = false
            reloadTimer = 0f
            swapAnimTimer = 0.24f
            audio?.playUiClick()
            rebuildRenderFrame()
            emitSnapshot()
        }
    }

    fun triggerDash() {
        synchronized(lock) {
            if (isPaused || screen != AppScreen.GAMEPLAY) return
            if (dashCooldown > 0f || dashTimer > 0f || stamina < 0.30f) return
            stamina = (stamina - 0.35f).coerceAtLeast(0f)
            val fwdX = sin(yaw)
            val fwdZ = -cos(yaw)
            val rightX = cos(yaw)
            val rightZ = sin(yaw)
            val len = sqrt(moveX * moveX + moveZ * moveZ)
            if (len > 0.15f) {
                val nx = moveX / len
                val nz = moveZ / len
                val dx = rightX * nx + fwdX * (-nz)
                val dz = rightZ * nx + fwdZ * (-nz)
                val dLen = sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
                dashDirX = dx / dLen
                dashDirZ = dz / dLen
            } else {
                dashDirX = fwdX
                dashDirZ = fwdZ
            }
            dashTimer = dashDuration
            dashCooldown = dashCooldownMax
            invulnTimer = 0.26f
            adsInput = false
            screenShake = maxOf(screenShake, 0.14f)
            audio?.playDash()
            rebuildRenderFrame()
            emitSnapshot()
        }
    }

    fun triggerMeleeShove() {
        synchronized(lock) {
            if (isPaused || screen != AppScreen.GAMEPLAY || meleeCooldown > 0f) return
            meleeCooldown = meleeCooldownMax
            meleeSwingTimer = 0.28f
            audio?.playMeleeShove()
            screenShake = maxOf(screenShake, 0.20f)
            val walls = map.activeSolidObstacles(includeBarricades = false)
            val fwdX = sin(yaw)
            val fwdZ = -cos(yaw)
            var hitAny = false
            for (e in enemies.toList()) {
                val dx = e.x - px
                val dz = e.z - pz
                val d = sqrt(dx * dx + dz * dz)
                if (d <= 2.95f && CollisionSystem.hasLineOfSight(px, 1.2f, pz, e.x, 1.1f, e.z, walls)) {
                    val dot = if (d > 0.05f) (dx * fwdX + dz * fwdZ) / d else 1f
                    if (dot > 0.20f || d < 1.3f) {
                        hitAny = true
                        val nx = if (d > 0.05f) dx / d else fwdX
                        val nz = if (d > 0.05f) dz / d else fwdZ
                        val (kx, kz) = CollisionSystem.resolveCircleXZ(
                            e.x + nx * 1.45f,
                            e.z + nz * 1.45f,
                            e.type.radius,
                            walls
                        )
                        e.x = kx
                        e.z = kz
                        val dmg = 42f
                        e.hp -= dmg
                        e.stunTimer = maxOf(e.stunTimer, 0.95f)
                        e.hitFlash = 1f
                        spawnSparks(e.x, 1.15f, e.z, 0.45f, 0.92f, 1.0f, 5)
                        spawnFloatingDamage(e.x, e.type.height * 0.8f, e.z, dmg.toInt(), isCrit = false, isSupport = true, label = "SHOVE")
                        if (e.hp <= 0f) handleEnemyDefeated(e, method = "MELEE")
                    }
                }
            }
            val boss = activeBoss
            if (boss != null && dist2(px, pz, boss.x, boss.z) <= boss.type.radius + 2.5f &&
                CollisionSystem.hasLineOfSight(px, 1.2f, pz, boss.x, 1.4f, boss.z, walls)
            ) {
                hitAny = true
                boss.hp -= 35f
                boss.hitFlash = 0.85f
                spawnSparks(boss.x, 1.4f, boss.z, 0.45f, 0.92f, 1.0f, 6)
                spawnFloatingDamage(boss.x, boss.type.height * 0.65f, boss.z, 35, isCrit = false, isSupport = true, label = "SHOVE")
                if (boss.hp <= 0f) handleBossDefeated(boss)
            }
            if (hitAny) {
                hitMarkerAlpha = 0.9f
                emitHaptic(HAPTIC_IMPACT)
            }
            rebuildRenderFrame()
            emitSnapshot()
        }
    }

    fun triggerThrowGrenade() {
        synchronized(lock) {
            if (isPaused || screen != AppScreen.GAMEPLAY || grenadeCount <= 0) return
            grenadeCount--
            val cosP = cos(pitch)
            val vx = sin(yaw) * cosP * 11.5f + velX * 0.35f
            val vy = (sin(pitch) * 7.5f + 4.2f).coerceIn(2.0f, 8.5f)
            val vz = -cos(yaw) * cosP * 11.5f + velZ * 0.35f
            val (gx, gz) = resolveForwardPlacement(0.6f, 0.18f, includeBarricades = false)
            grenades.add(
                ThrownGrenade(
                    x = gx,
                    y = 1.45f,
                    z = gz,
                    vx = vx,
                    vy = vy,
                    vz = vz,
                    timer = 0.85f,
                    maxTimer = 0.85f
                )
            )
            audio?.playGrenadeThrow()
            showToast("CRYO-EMP THROWN")
            rebuildRenderFrame()
            emitSnapshot()
        }
    }

    fun triggerUseMedkit() {
        synchronized(lock) {
            if (isPaused || screen != AppScreen.GAMEPLAY) return
            if (medkitCount <= 0 || (hp >= maxHp && !toxicExposed)) return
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
            val (rx, rz) = resolveForwardPlacement(2.2f, 0.6f, includeBarricades = false)
            hazards.add(HazardZone(rx, rz, 2.3f, kind = 3, timer = 22f, maxTimer = 22f))
            audio?.playDoorOpen()
            showToast("ELECTRIC TRAP DEPLOYED")
            emitSnapshot()
        }
    }

    private fun resolveOffsetPlacement(ox: Float, oz: Float, radius: Float, includeBarricades: Boolean): Pair<Float, Float> {
        val obstacles = map.activeSolidObstacles(includeBarricades = includeBarricades)
        val dist = sqrt(ox * ox + oz * oz)
        val safeDist = if (dist > 0.01f) {
            val wallDist = CollisionSystem.nearestWallDistance(
                px, 1.0f, pz,
                ox / dist, 0f, oz / dist,
                dist,
                obstacles
            )
            if (wallDist < dist) (wallDist - radius - 0.12f).coerceAtLeast(0f) else dist
        } else {
            0f
        }
        val tx = if (dist > 0.01f) px + (ox / dist) * safeDist else px
        val tz = if (dist > 0.01f) pz + (oz / dist) * safeDist else pz
        return CollisionSystem.resolveCircleXZ(tx, tz, radius, obstacles)
    }

    private fun resolveForwardPlacement(dist: Float, radius: Float, includeBarricades: Boolean): Pair<Float, Float> {
        return resolveOffsetPlacement(sin(yaw) * dist, -cos(yaw) * dist, radius, includeBarricades)
    }

    private sealed class InteractTarget {
        data class Door(val door: com.example.world.InteractiveDoor) : InteractTarget()
        data class Objective(val obj: com.example.world.ObjectiveNode) : InteractTarget()
        data class Barricade(val bar: com.example.world.BarricadeSlot) : InteractTarget()
        data class Resupply(val station: com.example.world.ResupplyStation) : InteractTarget()
        data class AmmoStation(val unit: DefenseUnit) : InteractTarget()
        data class TurretRefill(val unit: DefenseUnit) : InteractTarget()
    }

    private fun findNearestInteractable(): InteractTarget? {
        for (d in map.doors) {
            if (!d.isOpen && dist2(px, pz, d.box.centerX, d.box.centerZ) < 3.8f) {
                return InteractTarget.Door(d)
            }
        }
        for (obj in map.objectives) {
            if (!obj.completed && dist2(px, pz, obj.x, obj.z) < 3.4f) {
                return InteractTarget.Objective(obj)
            }
        }
        for (b in map.barricades) {
            if (b.hp < b.maxHp && CollisionSystem.pointToAabbDistanceXZ(px, pz, b.box) < 2.6f) {
                return InteractTarget.Barricade(b)
            }
        }
        for (s in map.resupplyStations) {
            if (s.usesLeft > 0 && s.cooldownSec <= 0f && dist2(px, pz, s.x, s.z) < 3.0f) {
                return InteractTarget.Resupply(s)
            }
        }
        for (u in defenses) {
            if (u.kind == 2 && u.usesLeft > 0 && dist2(px, pz, u.x, u.z) < 3.0f) {
                return InteractTarget.AmmoStation(u)
            }
        }
        for (u in defenses) {
            if (u.kind == 0 && u.ammo < 120 && dist2(px, pz, u.x, u.z) < 3.0f) {
                return InteractTarget.TurretRefill(u)
            }
        }
        return null
    }

    fun triggerInteract() {
        synchronized(lock) {
            if (isPaused || screen != AppScreen.GAMEPLAY) return
            when (val target = findNearestInteractable() ?: return) {
                is InteractTarget.Door -> {
                    val d = target.door
                    if (credits >= d.unlockCost) {
                        credits -= d.unlockCost
                        d.isOpen = true
                        audio?.playDoorOpen()
                        showToast("UNLOCKED: ${d.label}")
                    } else {
                        showToast("NEED ${d.unlockCost} CR TO UNLOCK")
                    }
                }
                is InteractTarget.Objective -> {
                    val obj = target.obj
                    obj.completed = true
                    obj.progress = 1f
                    credits += obj.rewardCredits
                    totalCreditsEarned += obj.rewardCredits
                    waveCreditsEarned += obj.rewardCredits
                    if (obj.id == "obj_relay_a") {
                        map.doors.firstOrNull { it.id == "door_lab" }?.isOpen = true
                    }
                    audio?.playPickup()
                    if (map.objectives.all { it.completed } && !isExtractionAmbush && !pendingExtractionAmbush) {
                        val bossNow = activeBoss
                        if (bossNow != null) {
                            // Defer: defeating the active boss first (bounty intact), then ambush fires
                            pendingExtractionAmbush = true
                            showAlert("OBJECTIVE COMPLETE: ${obj.label} (+${obj.rewardCredits} CR) // EXTRACTION AMBUSH ARMED — DEFEAT ${bossNow.type.displayName}")
                        } else {
                            triggerExtractionAmbush()
                        }
                    } else if (!pendingExtractionAmbush) {
                        showAlert("OBJECTIVE COMPLETE: ${obj.label} (+${obj.rewardCredits} CR)")
                    }
                }
                is InteractTarget.Barricade -> {
                    val b = target.bar
                    val cost = if (b.isActive) 150 else 250
                    if (credits >= cost) {
                        credits -= cost
                        b.hp = b.maxHp
                        // Barricades are enemy-only colliders: fortifying can never seal the player in
                        val (rx, rz) = CollisionSystem.resolveCircleXZ(px, pz, 0.45f, map.activeSolidObstacles(includeBarricades = false))
                        px = rx
                        pz = rz
                        audio?.playDoorOpen()
                        showToast("REINFORCED: ${b.label}")
                    } else {
                        showToast("NEED $cost CR TO FORTIFY")
                    }
                }
                is InteractTarget.Resupply -> {
                    if (!needsAmmoRefill()) {
                        showToast("AMMO ALREADY FULL")
                    } else {
                        val s = target.station
                        s.usesLeft--
                        s.cooldownSec = 10f
                        refillAmmoAll()
                        audio?.playPickup()
                        showToast("RESUPPLIED // RESERVE AMMO FULL")
                    }
                }
                is InteractTarget.AmmoStation -> {
                    if (!needsAmmoRefill()) {
                        showToast("AMMO ALREADY FULL")
                    } else {
                        val u = target.unit
                        u.usesLeft--
                        refillAmmoAll()
                        audio?.playPickup()
                        showToast("FIELD CRATE // AMMO REFILLED")
                    }
                }
                is InteractTarget.TurretRefill -> {
                    val cost = 250
                    if (credits >= cost) {
                        credits -= cost
                        target.unit.ammo = 240
                        audio?.playPickup()
                        showToast("TURRET RELOADED (240 RDS)")
                    } else {
                        showToast("NEED $cost CR TO RELOAD TURRET")
                    }
                }
            }
            emitSnapshot()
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
            reloadTimer = 0f
            activeReloadAttempted = false
            isMagOverclocked = false
            adsInput = false
            adsBlend = 0f
            rebuildRenderFrame()
            emitSnapshot()
        }
    }

    fun swapPrimarySecondarySlots() {
        synchronized(lock) {
            val sec = secondaryWeapon ?: return
            val tmp = primaryWeapon
            primaryWeapon = sec
            secondaryWeapon = tmp
            isReloading = false
            reloadTimer = 0f
            activeReloadAttempted = false
            isMagOverclocked = false
            audio?.playUiClick()
            rebuildRenderFrame()
            emitSnapshot()
        }
    }

    fun unequipSecondary() {
        synchronized(lock) {
            secondaryWeapon = null
            activeSlotIndex = 0
            isReloading = false
            reloadTimer = 0f
            activeReloadAttempted = false
            isMagOverclocked = false
            audio?.playUiClick()
            rebuildRenderFrame()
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
            if (!needsAmmoRefill()) {
                showToast("AMMO ALREADY FULL")
                emitSnapshot()
                return
            }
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
            when (item) {
                MedicalItemType.ADVANCED_MEDKIT -> if (hp >= maxHp && !toxicExposed) {
                    showToast("HP ALREADY FULL")
                    emitSnapshot()
                    return
                }
                MedicalItemType.HEALTH_BOOSTER -> if (shield >= maxShield) {
                    showToast("SHIELD ALREADY FULL")
                    emitSnapshot()
                    return
                }
                else -> {}
            }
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
                    val (rx, rz) = resolveForwardPlacement(2.0f, 0.5f, includeBarricades = false)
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
                    val (rx, rz) = CollisionSystem.resolveCircleXZ(px, pz, 0.45f, map.activeSolidObstacles(includeBarricades = false))
                    px = rx
                    pz = rz
                    showToast("${target.label} FORTIFIED")
                }
                DefenseItemType.SUPPORT_DRONE -> {
                    if (defenses.any { it.kind == 1 }) {
                        showToast("DRONE ALREADY ACTIVE")
                        emitSnapshot()
                        return
                    }
                    credits -= item.price
                    val (rx, rz) = resolveOffsetPlacement(1.1f, 0.5f, 0.35f, includeBarricades = false)
                    defenses.add(DefenseUnit(rx, rz, yaw, kind = 1))
                    showToast("SUPPORT DRONE ACTIVATED")
                }
                DefenseItemType.PORTABLE_SHIELD -> {
                    if (shield >= maxShield) {
                        showToast("ENERGY SHIELD ALREADY FULL")
                        emitSnapshot()
                        return
                    }
                    credits -= item.price
                    shield = maxShield
                    showToast("ENERGY SHIELD CHARGED")
                }
                DefenseItemType.AMMO_STATION -> {
                    credits -= item.price
                    val (rx, rz) = resolveForwardPlacement(1.8f, 0.5f, includeBarricades = false)
                    defenses.add(DefenseUnit(rx, rz, yaw, kind = 2, usesLeft = 4))
                    showToast("AMMO STATION DEPLOYED")
                }
                DefenseItemType.CRYO_EMP_CHARGE -> {
                    credits -= item.price
                    grenadeCount++
                    showToast("CRYO-EMP CHARGE ADDED TO [G]")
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

    // --- Core Fixed-Timestep Simulation ---
    /**
     * Feeds a variable rendered-frame delta into the fixed-step accumulator.
     * Gameplay always advances in identical [FIXED_DT] substeps (max [MAX_SUBSTEPS]
     * per frame, frame delta clamped to [MAX_FRAME_DT] so hitches drop backlog
     * instead of spiralling), making movement/recoil/telegraph timing identical
     * on 30 / 60 / 120 Hz displays.
     * When paused or outside active gameplay, ZERO time is accumulated and ZERO
     * timers, positions, AI, or FX advance.
     */
    fun step(rawDtSec: Float) {
        synchronized(lock) {
            // HARD PAUSE FREEZE GATE (also discards backlog so resume never bursts)
            if (isPaused || screen != AppScreen.GAMEPLAY || !hasActiveRun) {
                accumulator = 0f
                return
            }

            val frameDt = rawDtSec.coerceIn(0f, MAX_FRAME_DT)
            if (frameDt <= 0f || frameDt.isNaN()) return
            accumulator += frameDt

            var substeps = 0
            while (accumulator >= FIXED_DT && substeps < MAX_SUBSTEPS) {
                accumulator -= FIXED_DT
                stepFixed(FIXED_DT)
                substeps++
                if (!hasActiveRun || screen != AppScreen.GAMEPLAY || isPaused) {
                    accumulator = 0f
                    return
                }
            }
            if (substeps >= MAX_SUBSTEPS && accumulator >= FIXED_DT) {
                accumulator = 0f // Drop un-simulated backlog instead of spiralling
            }
        }
    }

    /** One fixed [FIXED_DT] quantum of gameplay. Caller must hold [lock] (via [step]). */
    private fun stepFixed(dt: Float) {
        run {
            // HARD PAUSE FREEZE GATE
            if (isPaused || screen != AppScreen.GAMEPLAY || !hasActiveRun) {
                return
            }

            simTime += dt
            survivalTimeSec += dt

            // Decay transient UI FX & combat timers
            hitMarkerAlpha = (hitMarkerAlpha - dt * 4.5f).coerceAtLeast(0f)
            damageFlashAlpha = (damageFlashAlpha - dt * 3.0f).coerceAtLeast(0f)
            recoilKick = (recoilKick - dt * 5.6f).coerceAtLeast(0f)
            recoilPitchOffset *= (1f - dt * 11f).coerceAtLeast(0f)
            muzzleFlash = (muzzleFlash - dt * 16f).coerceAtLeast(0f)
            screenShake = (screenShake - dt * 2.8f).coerceAtLeast(0f)
            if (dashCooldown > 0f) dashCooldown = (dashCooldown - dt).coerceAtLeast(0f)
            if (invulnTimer > 0f) invulnTimer = (invulnTimer - dt).coerceAtLeast(0f)
            if (meleeCooldown > 0f) meleeCooldown = (meleeCooldown - dt).coerceAtLeast(0f)
            if (meleeSwingTimer > 0f) meleeSwingTimer = (meleeSwingTimer - dt).coerceAtLeast(0f)
            if (swapAnimTimer > 0f) swapAnimTimer = (swapAnimTimer - dt).coerceAtLeast(0f)
            if (overchargeTimer > 0f) overchargeTimer = (overchargeTimer - dt).coerceAtLeast(0f)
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

            // 7. Update hazard zones & thrown cryo-EMP grenades
            updateHazards(dt)
            if (!hasActiveRun || screen != AppScreen.GAMEPLAY) return
            updateGrenades(dt)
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

        val adsTarget = if (adsInput && !isReloading && dashTimer <= 0f) 1f else 0f
        adsBlend += (adsTarget - adsBlend) * (dt * 12f).coerceAtMost(1f)

        val len = sqrt(moveX * moveX + moveZ * moveZ)
        val nx = if (len > 1f) moveX / len else moveX
        val nz = if (len > 1f) moveZ / len else moveZ

        val canSprint = sprintInput && !adsInput && dashTimer <= 0f && stamina > 0.08f && len > 0.1f
        isSprintingActive = canSprint
        val overchargeMult = if (overchargeTimer > 0f) 1.24f else 1f
        val baseSpeed = (if (canSprint) 6.6f else 4.65f) * overchargeMult
        val speed = baseSpeed * (1f - adsBlend * 0.30f)
        if (canSprint) {
            stamina = (stamina - dt * 0.28f).coerceAtLeast(0f)
        } else if (dashTimer <= 0f) {
            stamina = (stamina + dt * 0.24f).coerceAtMost(1f)
        }

        // Camera forward on XZ plane is (sin(yaw), -cos(yaw)), right is (cos(yaw), sin(yaw))
        val fwdX = sin(yaw)
        val fwdZ = -cos(yaw)
        val rightX = cos(yaw)
        val rightZ = sin(yaw)

        // Barricades block enemies only; the player always passes through them
        val obstacles = map.activeSolidObstacles(includeBarricades = false)
        if (dashTimer > 0f) {
            dashTimer = (dashTimer - dt).coerceAtLeast(0f)
            val dashSpeed = 13.5f
            velX = dashDirX * dashSpeed
            velZ = dashDirZ * dashSpeed
        } else {
            val targetVx = (rightX * nx + fwdX * (-nz)) * speed
            val targetVz = (rightZ * nx + fwdZ * (-nz)) * speed
            // Smooth acceleration & crisp deceleration for weighty, fluid FPS locomotion:
            // exponential approach at 16/s while driving, stronger 20/s braking to a
            // full stop (within the deadzone the target velocity is zero).
            val accel = if (len > MOVE_DEADZONE) 16f else 20f
            val blend = (dt * accel).coerceAtMost(1f)
            velX += (targetVx - velX) * blend
            velZ += (targetVz - velZ) * blend
        }

        val (rx, rz) = CollisionSystem.resolveCircleXZ(px + velX * dt, pz + velZ * dt, 0.42f, obstacles)
        px = rx
        pz = rz

        val horizSpeed = sqrt(velX * velX + velZ * velZ)
        if (horizSpeed > 0.35f && dashTimer <= 0f) {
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
                activeReloadAttempted = false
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

        if (swapAnimTimer > 0.08f) return

        if (firingInput && fireCooldown <= 0f) {
            val ws = activeWeaponState() ?: return
            val def = GameCatalog.getWeapon(ws.defId)
            val isOvercharged = overchargeTimer > 0f
            if (!isOvercharged && ws.ammoInMag <= 0) {
                if (ws.reserveAmmo > 0) triggerReload()
                return
            }

            // Fire! (Overcharge grants infinite ammo + 35% higher fire rate!)
            val nextMag = if (isOvercharged) ws.ammoInMag else (ws.ammoInMag - 1)
            setActiveWeaponState(ws.copy(ammoInMag = nextMag))
            val rpmMult = if (isOvercharged) 1.35f else 1f
            fireCooldown = 60f / (def.rpm * rpmMult)
            recoilKick = 1f
            muzzleFlash = 1f
            shotsFiredWave++

            val isArc = def.id == "xr9"
            val isHeavy = def.id == "ax50" || def.id == "m870"
            audio?.playShot(heavy = isHeavy, arc = isArc, weaponId = def.id)
            emitHaptic(HAPTIC_FIRE)

            // Forward unit ray matches rendered camera aimPitch BEFORE this shot's recoil kicks upward
            val aimPitch = (pitch + recoilPitchOffset).coerceIn(-0.68f, 0.64f)
            val cosP = cos(aimPitch)
            val sinP = sin(aimPitch)
            val baseDx = sin(yaw) * cosP
            val baseDy = sinP
            val baseDz = -cos(yaw) * cosP
            val rightX = cos(yaw)
            val rightZ = sin(yaw)
            val upX = -sin(yaw) * sinP
            val upY = cosP
            val upZ = cos(yaw) * sinP

            recoilPitchOffset = (recoilPitchOffset + when (def.id) {
                "ax50" -> 0.055f
                "m870" -> 0.042f
                "xr9" -> 0.032f
                "p226" -> 0.010f
                else -> 0.014f
            } * (1f - adsBlend * 0.4f)).coerceAtMost(0.09f)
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

            val overclockMult = if (isMagOverclocked) 1.20f else 1.0f
            val dmgPerPellet = GameCatalog.effectiveDamage(def, ws.level, damageUpgradeLevel) * overclockMult
            val obstacles = map.activeSolidObstacles(includeBarricades = false)

            val effSpread = def.spreadRad * (1f - adsBlend * 0.72f)
            val trWidth = when (def.id) {
                "ax50" -> 0.092f
                "xr9" -> 0.085f
                "m870" -> 0.040f
                else -> 0.052f
            }
            val (trR, trG, trB) = when {
                isOvercharged -> Triple(1.0f, 0.90f, 0.26f)
                isMagOverclocked -> Triple(0.32f, 0.96f, 0.92f)
                def.id == "xr9" -> Triple(0.28f, 0.96f, 1.0f)
                def.id == "ax50" -> Triple(1.0f, 0.86f, 0.52f)
                def.id == "p226" -> Triple(0.88f, 0.84f, 0.65f)
                else -> Triple(1.0f, 0.74f, 0.34f)
            }

            var anyHit = false
            var anyCrit = false
            var anyBossWeakpoint = false
            for (p in 0 until def.pellets) {
                val spreadX = (Random.nextFloat() * 2f - 1f) * effSpread
                val spreadY = (Random.nextFloat() * 2f - 1f) * effSpread
                val dx = baseDx + rightX * spreadX + upX * spreadY
                val dy = baseDy + upY * spreadY
                val dz = baseDz + rightZ * spreadX + upZ * spreadY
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
                    // Subtle hit-reaction knockback on heavy/headshot impacts
                    if (def.id == "m870" || def.id == "ax50" || isHeadshot) {
                        val kb = if (def.id == "m870") 0.35f else 0.24f
                        val (kx, kz) = CollisionSystem.resolveCircleXZ(
                            hitEnemy.x + rdx * kb,
                            hitEnemy.z + rdz * kb,
                            hitEnemy.type.radius,
                            obstacles
                        )
                        hitEnemy.x = kx
                        hitEnemy.z = kz
                    }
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

        // Compute nearest interactable prompt using exact same priority as triggerInteract()
        interactionPrompt = when (val target = findNearestInteractable()) {
            is InteractTarget.Door -> "UNLOCK ${target.door.label} (${target.door.unlockCost} CR)"
            is InteractTarget.Objective -> "${target.obj.label} (+${target.obj.rewardCredits} CR)"
            is InteractTarget.Barricade -> {
                val cost = if (target.bar.isActive) 150 else 250
                "FORTIFY ${target.bar.label} ($cost CR)"
            }
            is InteractTarget.Resupply -> "RESUPPLY AMMO (${target.station.usesLeft} LEFT)"
            is InteractTarget.AmmoStation -> "FIELD CRATE AMMO (${target.unit.usesLeft} LEFT)"
            is InteractTarget.TurretRefill -> "RELOAD TURRET (${target.unit.ammo}/240 RDS · 250 CR)"
            null -> null
        }
    }

    private fun startWave(waveNum: Int, forceHorde: Boolean) {
        wave = waveNum
        waveKills = 0
        waveCreditsEarned = 0
        shotsFiredWave = 0
        shotsHitWave = 0
        isReloading = false
        reloadTimer = 0f
        activeReloadAttempted = false
        swapAnimTimer = 0f
        dashTimer = 0f
        sprintInput = false
        isSprintingActive = false
        adsInput = false
        adsBlend = 0f
        recoilPitchOffset = 0f
        recoilKick = 0f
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
            val labOpen = map.doors.firstOrNull { it.id == "door_lab" }?.isOpen == true
            val spawnX = if (labOpen) 0f else (if (px > 0f) -7.2f else 7.2f)
            val spawnZ = if (labOpen) -14f else -5.2f
            val (rx, rz) = CollisionSystem.resolveCircleXZ(spawnX, spawnZ, bossType.radius, map.activeSolidObstacles(includeBarricades = false))
            activeBoss = BossEntity(
                type = bossType,
                x = rx,
                z = rz,
                yaw = 0f,
                hp = bossType.baseHp * hpScale,
                maxHp = bossType.baseHp * hpScale
            )
            bossIntroType = bossType
            bossIntroTimer = 2.8f
            screenShake = 0.45f
            audio?.musicState = 3
            audio?.playBossRoar()
            emitHaptic(HAPTIC_BOSS)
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
        val rawX = sp.x + (Random.nextFloat() - 0.5f) * 1.4f
        val rawZ = sp.z + (Random.nextFloat() - 0.5f) * 1.4f
        val (sx, sz) = CollisionSystem.resolveCircleXZ(rawX, rawZ, type.radius, map.activeSolidObstacles(includeBarricades = false))
        enemies.add(
            EnemyEntity(
                x = sx,
                z = sz,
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

            // Check accurate AABB barricade blocking using opposite-side axis test
            var blockedByBarricade = false
            for (b in map.barricades) {
                if (b.isActive && CollisionSystem.pointToAabbDistanceXZ(e.x, e.z, b.box) < e.type.radius + 0.55f) {
                    val bar = b.box
                    val oppositeSide = if (bar.width < bar.depth) {
                        (e.x - bar.centerX) * (px - bar.centerX) < 0f
                    } else {
                        (e.z - bar.centerZ) * (pz - bar.centerZ) < 0f
                    }
                    if (oppositeSide) {
                        blockedByBarricade = true
                        if (e.attackCooldown <= 0f) {
                            b.hp = (b.hp - e.type.damage * 4.5f).coerceAtLeast(0f)
                            e.attackCooldown = 1.0f
                        }
                        break
                    }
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
                    if (hazards.count { it.kind == 0 } >= 8) {
                        val oldestIdx = hazards.indexOfFirst { it.kind == 0 }
                        if (oldestIdx >= 0) hazards.removeAt(oldestIdx)
                    }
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
        var doorHash = 17
        for (d in map.doors) {
            doorHash = doorHash * 31 + if (d.isOpen) 1 else 0
        }
        navGrid.updateFlowField(px, pz, walls, doorHash)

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
            if (dist2(boss.x, boss.z, px, pz) < boss.type.radius + 0.8f && boss.attackCooldown <= 0f && invulnTimer <= 0f) {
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
            if (boss.pendingAbility == 2 && boss.telegraphTimer > boss.telegraphMax * 0.45f) {
                boss.chargeDirX = dirX
                boss.chargeDirZ = dirZ
            }
            if (boss.telegraphTimer <= 0f) {
                executeBossAbility(boss, dirX, dirZ)
            }
            return
        }

        // Advance toward player using BFS flow-field pathfinding so bosses never stick behind pillars/walls
        val steer = navGrid.getSteeringDirection(boss.x, boss.z, px, pz)
        val moveXDir = steer.first
        val moveZDir = steer.second
        boss.yaw = atan2(moveXDir, moveZDir)
        val speed = boss.type.speed * (1f + (boss.phase - 1) * 0.14f)
        if (dist > boss.type.radius + 1.0f) {
            val (rx, rz) = CollisionSystem.resolveCircleXZ(
                boss.x + moveXDir * speed * dt,
                boss.z + moveZDir * speed * dt,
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
            } else if (boss.pendingAbility == 3) {
                // Lock toxic hazard warning onto the player's current spot so dodging feels fair
                boss.telegraphTargetX = px
                boss.telegraphTargetZ = pz
            } else {
                boss.telegraphTargetX = boss.x
                boss.telegraphTargetZ = boss.z
            }
            boss.abilityTimer = (4.8f - boss.phase * 0.6f).coerceAtLeast(2.6f)
            audio?.playTelegraphCue(boss.pendingAbility)
            emitHaptic(HAPTIC_BOSS)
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
                if (dist2(boss.x, boss.z, px, pz) < 7.2f && invulnTimer <= 0f) {
                    applyDamageToPlayer(14f * settings.difficulty.dmgMult, boss.x, boss.z)
                    val dx = px - boss.x
                    val dz = pz - boss.z
                    val d = sqrt(dx * dx + dz * dz).coerceAtLeast(0.1f)
                    val (rx, rz) = CollisionSystem.resolveCircleXZ(
                        px + (dx / d) * 1.4f,
                        pz + (dz / d) * 1.4f,
                        0.42f,
                        map.activeSolidObstacles(includeBarricades = false)
                    )
                    px = rx
                    pz = rz
                }
            }
            2 -> { // Bull Rush charge follows direction locked during telegraph windup
                if (boss.chargeDirX == 0f && boss.chargeDirZ == 0f) {
                    boss.chargeDirX = dirX
                    boss.chargeDirZ = dirZ
                }
                boss.chargeTimer = 1.15f
            }
            3 -> { // Toxic hazard pools at the telegraphed spot + near boss, kept clear of walls & capped at 8
                val walls = map.activeSolidObstacles(includeBarricades = false)
                val (tx1, tz1) = CollisionSystem.resolveCircleXZ(boss.telegraphTargetX, boss.telegraphTargetZ, 0.6f, walls)
                val (tx2, tz2) = CollisionSystem.resolveCircleXZ(boss.x + dirX * 2.5f, boss.z + dirZ * 2.5f, 0.6f, walls)
                val poolSpecs = listOf(Triple(tx1, tz1, 2.8f to 9.0f), Triple(tx2, tz2, 2.4f to 8.0f))
                for ((hx, hz, shape) in poolSpecs) {
                    val toxicCount = hazards.count { it.kind == 0 }
                    if (toxicCount >= 8) {
                        val oldestIdx = hazards.indexOfFirst { it.kind == 0 }
                        if (oldestIdx >= 0) hazards.removeAt(oldestIdx)
                    }
                    hazards.add(HazardZone(hx, hz, shape.first, kind = 0, timer = shape.second, maxTimer = shape.second))
                }
            }
        }
    }

    private fun updateDefenses(dt: Float) {
        val losWalls = map.activeSolidObstacles(includeBarricades = false)
        for (u in defenses) {
            u.animPhase += dt * 4f
            if (u.kind == 2) continue // Ammo station is passive
            if (u.kind == 1) {
                // Support drone orbits player while staying clear of solid walls
                val targetX = px + cos(simTime * 1.1f) * 1.8f
                val targetZ = pz + sin(simTime * 1.1f) * 1.8f
                val nx = u.x + (targetX - u.x) * (dt * 4f).coerceAtMost(1f)
                val nz = u.z + (targetZ - u.z) * (dt * 4f).coerceAtMost(1f)
                val (rx, rz) = CollisionSystem.resolveCircleXZ(nx, nz, 0.35f, losWalls)
                u.x = rx
                u.z = rz
            }
            if (u.fireCooldown > 0f) {
                u.fireCooldown -= dt
                continue
            }
            if (u.kind == 0 && u.ammo <= 0) continue

            val fireY = if (u.kind == 1) 2.0f else 1.25f
            val boss = activeBoss
            if (boss != null && dist2(u.x, u.z, boss.x, boss.z) < 16f &&
                CollisionSystem.hasLineOfSight(u.x, fireY, u.z, boss.x, 1.4f, boss.z, losWalls)
            ) {
                u.yaw = atan2(boss.x - u.x, boss.z - u.z)
                val dmg = if (u.kind == 0) 20f else 14f
                boss.hp -= dmg
                boss.hitFlash = 0.7f
                u.fireCooldown = if (u.kind == 0) 0.28f else 0.42f
                if (u.kind == 0) {
                    u.ammo--
                    if (u.ammo == 0) showToast("TURRET EMPTY — [E] TO RELOAD")
                }
                spawnFloatingDamage(boss.x, boss.type.height * 0.72f, boss.z, dmg.toInt(), isCrit = false, isSupport = true, label = null)
                tracers.add(TracerFx(u.x, fireY, u.z, boss.x, 1.4f, boss.z, 0.4f, 0.9f, 0.55f, 0.08f, 0.08f))
                if (boss.hp <= 0f) {
                    handleBossDefeated(boss)
                    if (!hasActiveRun || screen != AppScreen.GAMEPLAY) return
                }
            } else {
                val target = enemies
                    .filter {
                        dist2(u.x, u.z, it.x, it.z) < 15f &&
                            CollisionSystem.hasLineOfSight(u.x, fireY, u.z, it.x, 1.1f, it.z, losWalls)
                    }
                    .minByOrNull { dist2(u.x, u.z, it.x, it.z) }
                if (target != null) {
                    u.yaw = atan2(target.x - u.x, target.z - u.z)
                    val dmg = if (u.kind == 0) 22f else 16f
                    target.hp -= dmg
                    target.hitFlash = 0.7f
                    u.fireCooldown = if (u.kind == 0) 0.26f else 0.4f
                    if (u.kind == 0) {
                        u.ammo--
                        if (u.ammo == 0) showToast("TURRET EMPTY — [E] TO RELOAD")
                    }
                    spawnFloatingDamage(target.x, target.type.height * 0.78f, target.z, dmg.toInt(), isCrit = false, isSupport = true, label = null)
                    tracers.add(TracerFx(u.x, fireY, u.z, target.x, 1.1f, target.z, 0.4f, 0.9f, 0.55f, 0.08f, 0.08f))
                    if (target.hp <= 0f) handleEnemyDefeated(target, method = if (u.kind == 0) "TURRET" else "DRONE")
                }
            }
        }
    }

    private fun updateGrenades(dt: Float) {
        val walls = map.activeSolidObstacles(includeBarricades = false)
        val iter = grenades.iterator()
        while (iter.hasNext()) {
            val g = iter.next()
            g.timer -= dt
            g.spin += dt * 10f
            g.vy -= 14.5f * dt
            val nextX = g.x + g.vx * dt
            val nextZ = g.z + g.vz * dt
            val (rx, rz) = CollisionSystem.resolveCircleXZ(nextX, nextZ, 0.16f, walls)
            if (kotlin.math.abs(rx - nextX) > 0.02f) g.vx = -g.vx * 0.45f
            if (kotlin.math.abs(rz - nextZ) > 0.02f) g.vz = -g.vz * 0.45f
            g.x = rx
            g.z = rz
            g.y += g.vy * dt
            if (g.y < 0.16f) {
                g.y = 0.16f
                if (kotlin.math.abs(g.vy) > 1.2f) {
                    g.vy = -g.vy * 0.40f
                    g.vx *= 0.65f
                    g.vz *= 0.65f
                } else {
                    g.vy = 0f
                    g.vx *= 0.78f
                    g.vz *= 0.78f
                }
            }
            if (g.timer <= 0f) {
                iter.remove()
                detonateGrenade(g.x, g.z)
                if (!hasActiveRun || screen != AppScreen.GAMEPLAY) return
            }
        }
    }

    private fun detonateGrenade(gx: Float, gz: Float) {
        val radius = 5.0f
        hazards.add(HazardZone(gx, gz, radius, kind = 4, timer = 0.62f, maxTimer = 0.62f))
        screenShake = maxOf(screenShake, 0.46f)
        audio?.playPlasmaExplosion()
        emitHaptic(HAPTIC_IMPACT)
        spawnSparks(gx, 0.6f, gz, 0.28f, 0.94f, 1.0f, 16)

        val walls = map.activeSolidObstacles(includeBarricades = false)
        val dmg = 125f + wave * 10f
        val hitList = enemies.filter {
            dist2(it.x, it.z, gx, gz) <= radius &&
                CollisionSystem.hasLineOfSight(gx, 0.6f, gz, it.x, 1.0f, it.z, walls)
        }
        for (e in hitList) {
            e.hp -= dmg
            e.stunTimer = maxOf(e.stunTimer, 2.2f)
            e.hitFlash = 1f
            val dx = e.x - gx
            val dz = e.z - gz
            val d = sqrt(dx * dx + dz * dz).coerceAtLeast(0.1f)
            val (kx, kz) = CollisionSystem.resolveCircleXZ(
                e.x + (dx / d) * 1.1f,
                e.z + (dz / d) * 1.1f,
                e.type.radius,
                walls
            )
            e.x = kx
            e.z = kz
            spawnFloatingDamage(e.x, e.type.height * 0.8f, e.z, dmg.toInt(), isCrit = true, isSupport = true, label = "EMP")
            if (e.hp <= 0f) handleEnemyDefeated(e, method = "EMP", isCrit = true)
        }
        val boss = activeBoss
        if (boss != null && dist2(boss.x, boss.z, gx, gz) <= radius + boss.type.radius &&
            CollisionSystem.hasLineOfSight(gx, 0.6f, gz, boss.x, 1.4f, boss.z, walls)
        ) {
            val bDmg = 105f + wave * 8f
            boss.hp -= bDmg
            boss.hitFlash = 1f
            spawnFloatingDamage(boss.x, boss.type.height * 0.72f, boss.z, bDmg.toInt(), isCrit = true, isSupport = true, label = "EMP")
            if (boss.hp <= 0f) {
                handleBossDefeated(boss)
                if (!hasActiveRun || screen != AppScreen.GAMEPLAY) return
            }
        }
        // Trigger nearby cryo-plasma barrels with unobstructed line of sight for chain reactions
        val barrelsInBlast = map.barrels.filter {
            !it.detonated && dist2(it.x, it.z, gx, gz) <= radius &&
                CollisionSystem.hasLineOfSight(gx, 0.6f, gz, it.x, 0.9f, it.z, walls)
        }
        for (b in barrelsInBlast) {
            if (!hasActiveRun || screen != AppScreen.GAMEPLAY) return
            detonateBarrel(b)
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
                            applyDamageToPlayer(8f * settings.difficulty.dmgMult, h.x, h.z)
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

        val walls = map.activeSolidObstacles(includeBarricades = false)
        // AoE damage + cryo-freeze stun to regular enemies with clear line of sight
        val blastDmg = 145f + wave * 12f
        val hitList = enemies.filter {
            dist2(it.x, it.z, barrel.x, barrel.z) <= radius &&
                CollisionSystem.hasLineOfSight(barrel.x, 0.9f, barrel.z, it.x, 1.0f, it.z, walls)
        }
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

        // Boss takes heavy plasma blast damage when unshielded by solid walls
        val boss = activeBoss
        if (boss != null && dist2(boss.x, boss.z, barrel.x, barrel.z) <= radius + boss.type.radius &&
            CollisionSystem.hasLineOfSight(barrel.x, 0.9f, barrel.z, boss.x, 1.4f, boss.z, walls)
        ) {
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

        // Chain-detonate nearby cryo-plasma barrels with clear line of sight
        val chainTargets = map.barrels.filter {
            !it.detonated && dist2(it.x, it.z, barrel.x, barrel.z) <= 5.2f &&
                CollisionSystem.hasLineOfSight(barrel.x, 0.9f, barrel.z, it.x, 0.9f, it.z, walls)
        }
        for (other in chainTargets) {
            if (!hasActiveRun || screen != AppScreen.GAMEPLAY) return
            detonateBarrel(other)
        }
    }

    private fun triggerExtractionAmbush() {
        pendingExtractionAmbush = false
        isExtractionAmbush = true
        intermissionTimer = 0f
        enemies.clear()
        enemiesToSpawn = 0
        totalWaveEnemies = 1
        bossDefeatBanner = null
        bossDefeatTimer = 0f
        isHordeEvent = false
        hordeTimeRemaining = 0f
        map.respawnBarrels()
        val bossType = BossType.THE_OVERLORD
        val hpScale = (1f + (wave / 5) * 0.25f) * settings.difficulty.hpMult
        val labOpen = map.doors.firstOrNull { it.id == "door_lab" }?.isOpen == true
        val spawnZ = if (labOpen) -13.5f else -5.0f
        val (rx, rz) = CollisionSystem.resolveCircleXZ(0f, spawnZ, bossType.radius, map.activeSolidObstacles(includeBarricades = false))
        activeBoss = BossEntity(
            type = bossType,
            x = rx,
            z = rz,
            yaw = 0f,
            hp = bossType.baseHp * hpScale,
            maxHp = bossType.baseHp * hpScale
        )
        bossIntroType = bossType
        bossIntroTimer = 3.0f
        screenShake = 0.62f
        audio?.musicState = 3
        audio?.playBossRoar()
        emitHaptic(HAPTIC_BOSS)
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
        if (Random.nextFloat() < 0.26f) {
            val roll = Random.nextFloat()
            val kind = when {
                (e.type == EnemyType.BRUTE || e.type == EnemyType.MUTANT || comboCount >= 6) && roll < 0.14f -> 3 // Overcharge!
                roll < 0.55f -> 0 // credits
                roll < 0.85f -> 1 // ammo
                else -> 2 // medkit
            }
            lootDrops.add(LootDrop(e.x, e.z, kind))
        }
    }

    private fun handleBossDefeated(boss: BossEntity) {
        activeBoss = null
        bossesDefeated++
        grenadeCount++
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

        // Deferred extraction ambush (3rd objective landed mid-boss-fight): bounty above
        // is already banked, so launch the Overlord ambush cleanly instead of the banner.
        if (pendingExtractionAmbush) {
            triggerExtractionAmbush()
            return
        }

        audio?.playPickup()
        bossDefeatBanner = BossDefeatBanner(
            bossName = boss.type.displayName,
            bountyCredits = bounty,
            unlockNote = "ARMORY ACCESS EXPANDED // +1 CRYO-EMP CHARGE"
        )
        bossDefeatTimer = 4.5f
        showAlert("${boss.type.displayName} NEUTRALIZED // +$bounty CR")
    }

    private fun updateLoot(dt: Float) {
        val walls = map.activeSolidObstacles(includeBarricades = false)
        val iter = lootDrops.iterator()
        while (iter.hasNext()) {
            val l = iter.next()
            l.timer -= dt
            l.animPhase += dt * 4f
            if (l.timer <= 0f) {
                iter.remove()
                continue
            }
            val d = dist2(px, pz, l.x, l.z)
            if (d > 3.6f) continue
            if (!CollisionSystem.hasLineOfSight(l.x, 0.4f, l.z, px, 0.8f, pz, walls)) continue
            // Magnetic vacuum drift when player moves nearby with clear line of sight
            if (d in 0.4f..3.6f) {
                val pull = ((3.6f - d) / 3.6f) * 6.5f * dt
                val dx = (px - l.x) / d
                val dz = (pz - l.z) / d
                l.x += dx * pull
                l.z += dz * pull
            }
            if (d < 1.75f) {
                when (l.kind) {
                    0 -> {
                        val cr = 120
                        credits += cr
                        totalCreditsEarned += cr
                        waveCreditsEarned += cr
                        showToast("+$cr CR SALVAGED")
                        audio?.playPickup()
                    }
                    1 -> {
                        val activeWs = activeWeaponState()
                        val otherSlot = if (activeSlotIndex == 0) 1 else 0
                        val otherWs = if (otherSlot == 0) primaryWeapon else secondaryWeapon
                        val activeDef = activeWs?.let { GameCatalog.getWeapon(it.defId) }
                        val otherDef = otherWs?.let { GameCatalog.getWeapon(it.defId) }
                        when {
                            activeWs != null && activeDef != null && activeWs.reserveAmmo < activeDef.maxReserve -> {
                                setActiveWeaponState(activeWs.copy(reserveAmmo = (activeWs.reserveAmmo + activeDef.magSize).coerceAtMost(activeDef.maxReserve)))
                                showToast("+${activeDef.magSize} AMMO (${activeDef.name})")
                            }
                            otherWs != null && otherDef != null && otherWs.reserveAmmo < otherDef.maxReserve -> {
                                val updated = otherWs.copy(reserveAmmo = (otherWs.reserveAmmo + otherDef.magSize).coerceAtMost(otherDef.maxReserve))
                                if (otherSlot == 0) primaryWeapon = updated else secondaryWeapon = updated
                                val idx = ownedWeapons.indexOfFirst { it.defId == updated.defId }
                                if (idx >= 0) ownedWeapons[idx] = updated
                                showToast("+${otherDef.magSize} AMMO (${otherDef.name})")
                            }
                            activeDef != null -> showToast("RESERVE FULL (${activeDef.name})")
                        }
                        audio?.playPickup()
                    }
                    2 -> {
                        medkitCount++
                        showToast("+1 FIELD MEDKIT")
                        audio?.playPickup()
                    }
                    3 -> {
                        overchargeTimer = 10f
                        isReloading = false
                        reloadTimer = 0f
                        activeReloadAttempted = false
                        val ws = activeWeaponState()
                        if (ws != null) {
                            val def = GameCatalog.getWeapon(ws.defId)
                            if (ws.ammoInMag < def.magSize) {
                                setActiveWeaponState(ws.copy(ammoInMag = def.magSize))
                            }
                        }
                        screenShake = maxOf(screenShake, 0.22f)
                        showAlert("OVERCHARGE ACTIVE // 10s INFINITE MAG & SPEED")
                        audio?.playOverchargePickup()
                    }
                }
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
            grenadeCount++
            isHordeEvent = false
            bonusNote = "HORDE SURVIVED: +2,500 CR, FULL AMMO, MEDKIT & +1 EMP"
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

        // Auto-checkpoint to Slot 1 between waves (next wave, same numbering as manual saves)
        onSaveRequested?.invoke(1, buildCheckpointSnapshot(wave + 1))

        screen = AppScreen.WAVE_TRANSITION
        isPaused = true
        firingInput = false
        moveX = 0f
        moveZ = 0f
        isReloading = false
        reloadTimer = 0f
        activeReloadAttempted = false
        swapAnimTimer = 0f
        dashTimer = 0f
        sprintInput = false
        isSprintingActive = false
        adsInput = false
        adsBlend = 0f
        recoilPitchOffset = 0f
        recoilKick = 0f
        audio?.isPaused = true
        audio?.musicState = 0
        audio?.playPickup()
        emitSnapshot()
        rebuildRenderFrame()
    }

    private fun applyDamageToPlayer(amount: Float, srcX: Float? = null, srcZ: Float? = null) {
        if (amount <= 0f || invulnTimer > 0f) return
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
        emitHaptic(HAPTIC_DAMAGE)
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
        velX = 0f
        velZ = 0f
        yaw = 0f
        pitch = 0f
        recoilPitchOffset = 0f
        hp = 100f
        maxHp = 100f
        shield = 0f
        stamina = 1f
        isSprintingActive = false
        dashTimer = 0f
        dashCooldown = 0f
        invulnTimer = 0f
        meleeCooldown = 0f
        meleeSwingTimer = 0f
        regenTier = 0
        credits = initialCredits
        totalCreditsEarned = initialCredits
        wave = startWave
        waveKills = 0
        waveCreditsEarned = 0
        shotsFiredWave = 0
        shotsHitWave = 0
        totalKills = 0
        bossesDefeated = 0
        damageUpgradeLevel = 1
        reloadUpgradeLevel = 1
        medkitCount = 2
        trapCount = 1
        grenadeCount = 2
        isReloading = false
        reloadTimer = 0f
        reloadTotalSec = 1.5f
        activeReloadAttempted = false
        isMagOverclocked = false
        swapAnimTimer = 0f
        overchargeTimer = 0f
        activeSlotIndex = 0
        toxicExposed = false
        interactionPrompt = null
        medicalPurchases.clear()
        ownedWeapons.clear()
        val p226Def = GameCatalog.getWeapon("p226")
        val mk18Def = GameCatalog.getWeapon("mk18")
        val m870Def = GameCatalog.getWeapon("m870")
        val p226 = WeaponState(p226Def.id, 1, p226Def.magSize, p226Def.maxReserve)
        val mk18 = WeaponState(mk18Def.id, 1, mk18Def.magSize, mk18Def.maxReserve)
        val m870 = WeaponState(m870Def.id, 1, m870Def.magSize, m870Def.maxReserve)
        ownedWeapons.addAll(listOf(p226, mk18, m870))
        primaryWeapon = mk18
        secondaryWeapon = m870
        enemies.clear()
        activeBoss = null
        hazards.clear()
        defenses.clear()
        grenades.clear()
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
        pendingExtractionAmbush = false
        accumulator = 0f
        isHordeEvent = false
        hordeTimeRemaining = 0f
        intermissionTimer = 0f
        enemiesToSpawn = 0
        totalWaveEnemies = 0
        fireCooldown = 0f
        recoilKick = 0f
        muzzleFlash = 0f
        hitMarkerAlpha = 0f
        damageFlashAlpha = 0f
        lastDamageTime = -10f
        walkPhase = 0f
        snapshotTimer = 0f
        heartbeatTimer = 0.8f
        lowHpPulse = 0f
        lootToast = null
        lootToastTimer = 0f
        alertBanner = null
        alertBannerTimer = 0f
    }

    private fun bossIntroBannerReset() {
        bossIntroTimer = 0f
        bossIntroType = null
    }

    private fun needsAmmoRefill(): Boolean {
        val pd = GameCatalog.getWeapon(primaryWeapon.defId)
        val priNeeds = primaryWeapon.ammoInMag < pd.magSize || primaryWeapon.reserveAmmo < pd.maxReserve
        val secNeeds = secondaryWeapon?.let {
            val sd = GameCatalog.getWeapon(it.defId)
            it.ammoInMag < sd.magSize || it.reserveAmmo < sd.maxReserve
        } ?: false
        return priNeeds || secNeeds
    }

    private fun refillAmmoAll() {
        val pd = GameCatalog.getWeapon(primaryWeapon.defId)
        val pFull = primaryWeapon.copy(reserveAmmo = pd.maxReserve, ammoInMag = pd.magSize)
        primaryWeapon = pFull
        val pIdx = ownedWeapons.indexOfFirst { it.defId == pFull.defId }
        if (pIdx >= 0) ownedWeapons[pIdx] = pFull
        secondaryWeapon?.let {
            val sd = GameCatalog.getWeapon(it.defId)
            val sFull = it.copy(reserveAmmo = sd.maxReserve, ammoInMag = sd.magSize)
            secondaryWeapon = sFull
            val sIdx = ownedWeapons.indexOfFirst { w -> w.defId == sFull.defId }
            if (sIdx >= 0) ownedWeapons[sIdx] = sFull
        }
    }

    private fun activeWeaponState(): WeaponState? = if (activeSlotIndex == 0) primaryWeapon else secondaryWeapon

    private fun setActiveWeaponState(state: WeaponState) {
        if (activeSlotIndex == 0) primaryWeapon = state else secondaryWeapon = state
        val idx = ownedWeapons.indexOfFirst { it.defId == state.defId }
        if (idx >= 0) ownedWeapons[idx] = state
    }

    private fun emitHaptic(kind: Int) {
        if (!settings.hapticsEnabled) return
        val callback = hapticFeedback ?: return
        val minGap = if (kind == HAPTIC_FIRE) 0.05f else 0.12f
        if (simTime - lastHapticSimTime < minGap) return
        lastHapticSimTime = simTime
        runCatching { callback(kind) }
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
        if (grenadeCount > 0) {
            list.add(
                BackpackEntry(
                    id = "def_cryo_emp",
                    title = "CRYO-EMP CHARGE",
                    kind = "ORDNANCE // TACTICAL",
                    quantityLabel = "x$grenadeCount",
                    description = "Throwable bouncing arc charge that stuns swarms via [G].",
                    defenseType = DefenseItemType.CRYO_EMP_CHARGE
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
        val totalReload = reloadTotalSec.coerceAtLeast(0.1f)
        val reloadProg = if (isReloading) (1f - (reloadTimer / totalReload)).coerceIn(0f, 1f) else 0f
        val turrets = defenses.filter { it.kind == 0 }
        val turretAmmoText = if (turrets.isNotEmpty()) turrets.joinToString("/") { "${it.ammo}" } else null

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
            grenadeCount = grenadeCount,
            dashReady = dashCooldown <= 0f && stamina >= 0.30f,
            dashCooldownFraction = (1f - dashCooldown / dashCooldownMax).coerceIn(0f, 1f),
            isDashing = dashTimer > 0f,
            meleeReady = meleeCooldown <= 0f,
            meleeCooldownFraction = (1f - meleeCooldown / meleeCooldownMax).coerceIn(0f, 1f),
            overchargeTimeRemaining = overchargeTimer,
            activeTurrets = turrets.size,
            maxTurrets = 2,
            turretAmmoSummary = turretAmmoText,
            droneActive = defenses.any { it.kind == 1 },
            barricadeCount = map.barricades.count { it.isActive },
            allBarricadesFull = map.barricades.all { it.hp >= it.maxHp },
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
            activeReloadAttempted = activeReloadAttempted,
            isMagOverclocked = isMagOverclocked,
            isSprinting = isSprintingActive,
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
            minimapBarrels = map.barrels.filter { !it.detonated }.map { it.x to it.z },
            minimapTurrets = turrets.map { Triple(it.x, it.z, it.ammo > 0) },
            viewportAspect = viewportAspect
        )
    }

    private fun rebuildRenderFrame() {
        val activeWeap = activeWeaponState() ?: primaryWeapon
        val def = GameCatalog.getWeapon(activeWeap.defId)
        val cHex = def.colorHex
        val wR = ((cHex shr 16) and 0xFF) / 255f
        val wG = ((cHex shr 8) and 0xFF) / 255f
        val wB = (cHex and 0xFF) / 255f
        val totalRel = reloadTotalSec.coerceAtLeast(0.1f)
        val reloadDip = if (isReloading) sin((1f - reloadTimer / totalRel) * PI).toFloat() else 0f
        val swapDip = if (swapAnimTimer > 0f) sin((swapAnimTimer / 0.24f) * PI).toFloat() else 0f
        val meleeSwing = if (meleeSwingTimer > 0f) sin((meleeSwingTimer / 0.28f) * PI).toFloat() else 0f

        val adsZoomMult = when (activeWeap.defId) {
            "ax50" -> 0.44f
            "mk18", "xr9" -> 0.68f
            else -> 0.78f
        }
        val fovKick = (if (isSprintingActive) 5.5f else 0f) + (if (dashTimer > 0f) 10f else 0f) + recoilKick * 1.1f
        val effectiveFov = (settings.fovDeg * (1f - adsBlend * (1f - adsZoomMult)) + fovKick * (1f - adsBlend)).coerceIn(28f, 108f)
        val shakeX = sin(simTime * 57f) * screenShake * 0.06f
        val shakeY = cos(simTime * 63f) * screenShake * 0.045f

        currentRenderFrame = RenderFrame(
            camX = px + shakeX,
            camY = 1.62f + sin(walkPhase) * (0.045f * (1f - adsBlend * 0.7f)) + shakeY,
            camZ = pz,
            yaw = yaw + sin(simTime * 49f) * screenShake * 0.012f,
            pitch = (pitch + recoilPitchOffset + cos(simTime * 43f) * screenShake * 0.010f).coerceIn(-0.68f, 0.64f),
            fovDeg = effectiveFov,
            fogEnd = settings.graphicsQuality.fogEnd,
            simTime = simTime,
            isHorde = isHordeEvent,
            isBoss = activeBoss != null,
            isPaused = isPaused,
            recoilKick = recoilKick,
            reloadDip = reloadDip,
            swapDip = swapDip,
            meleeSwing = meleeSwing,
            muzzleFlash = muzzleFlash,
            adsBlend = adsBlend,
            screenShake = screenShake,
            isOvercharged = overchargeTimer > 0f,
            isMagOverclocked = isMagOverclocked,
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
                    telegraphTargetX = it.telegraphTargetX,
                    telegraphTargetZ = it.telegraphTargetZ,
                    charging = it.chargeTimer > 0f,
                    chargeDirX = it.chargeDirX,
                    chargeDirZ = it.chargeDirZ,
                    phase = it.phase
                )
            },
            hazards = hazards.map {
                RenderHazard(it.x, it.z, it.radius, it.kind, (it.timer / it.maxTimer).coerceIn(0f, 1f))
            },
            defenses = defenses.map {
                RenderDefense(it.x, it.z, it.yaw, it.kind, it.animPhase, if (it.kind == 0) (it.ammo / 240f).coerceIn(0f, 1f) else 1f)
            },
            grenades = grenades.map {
                RenderGrenade(it.x, it.y, it.z, it.spin, (it.timer / it.maxTimer).coerceIn(0f, 1f))
            },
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
        // Project through the SAME camera the renderer uses for this frame (position,
        // shake-offset yaw/pitch, walk bob and effective FOV all come from RenderFrame),
        // so damage numbers stay pinned to their targets while ADS/sprint/shake move.
        // Manual basis math is used instead of android.opengl.Matrix: the simulation
        // must stay runnable in plain JVM unit tests (Android stubs throw "not mocked").
        val frame = currentRenderFrame
        val cosP = cos(frame.pitch)
        val sinP = sin(frame.pitch)
        val sinY = sin(frame.yaw)
        val cosY = cos(frame.yaw)
        // Camera basis matching Matrix.setLookAtM(cam, cam+forward, +Y up):
        // forward into the screen, right, and true up (right x forward)
        val fwdX = sinY * cosP
        val fwdY = sinP
        val fwdZ = -cosY * cosP
        val rightLen = sqrt(fwdX * fwdX + fwdZ * fwdZ).coerceAtLeast(1e-5f)
        val rightX = -fwdZ / rightLen
        val rightZ = fwdX / rightLen
        val upX = -rightZ * fwdY
        val upY = rightZ * fwdX - rightX * fwdZ
        val upZ = rightX * fwdY
        val tanHalfFov = tan(frame.fovDeg.coerceIn(28f, 108f) * (Math.PI / 360.0).toFloat())

        val out = ArrayList<FloatingDamageUi>(floatingDamages.size)
        for (d in floatingDamages) {
            val dx = d.x - frame.camX
            val dy = d.y - frame.camY
            val dz = d.z - frame.camZ
            val depth = dx * fwdX + dy * fwdY + dz * fwdZ
            if (depth <= 0.1f) continue
            val viewX = dx * rightX + dz * rightZ
            val viewY = dx * upX + dy * upY + dz * upZ
            val ndcX = (viewX / depth) / (tanHalfFov * viewportAspect)
            val ndcY = (viewY / depth) / tanHalfFov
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
