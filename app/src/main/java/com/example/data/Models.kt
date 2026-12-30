package com.example.data

enum class AppScreen {
    MAIN_MENU,
    GAMEPLAY,
    WEAPON_ARMORY,
    INVENTORY_BACKPACK,
    PREPARATION_SHOP,
    MEDICAL_SHOP,
    DEFENSE_SHOP,
    WAVE_TRANSITION,
    PAUSE_MENU,
    GAME_OVER,
    SETTINGS,
    CONTROLS,
    STATISTICS,
    LOAD_GAME
}

enum class WeaponCategory(val label: String) {
    PISTOLS("PISTOLS"),
    ASSAULT_RIFLES("ASSAULT RIFLES"),
    SMGS("SMGS"),
    SHOTGUNS("SHOTGUNS"),
    SNIPER_RIFLES("SNIPERS"),
    SPECIAL("SPECIAL")
}

data class WeaponDef(
    val id: String,
    val name: String,
    val category: WeaponCategory,
    val rarity: String,
    val caliberLabel: String,
    val baseDamage: Float,
    val rpm: Int,
    val magSize: Int,
    val maxReserve: Int,
    val reloadSec: Float,
    val range: Float,
    val pellets: Int = 1,
    val spreadRad: Float = 0.02f,
    val price: Int,
    val unlockWave: Int = 1,
    val upgradeBaseCost: Int = 800,
    val colorHex: Long = 0xFF6B7780L,
    val description: String
)

data class WeaponState(
    val defId: String,
    val level: Int = 1,
    val ammoInMag: Int,
    val reserveAmmo: Int
)

enum class EnemyType(
    val label: String,
    val baseHp: Float,
    val baseSpeed: Float,
    val radius: Float,
    val height: Float,
    val damage: Float,
    val creditReward: Int,
    val colorHex: Long
) {
    WALKER("WALKER", 70f, 1.85f, 0.42f, 1.8f, 10f, 35, 0xFF5A7360L),
    RUNNER("RUNNER", 45f, 3.55f, 0.36f, 1.65f, 8f, 45, 0xFFB85B43L),
    BRUTE("BRUTE", 210f, 1.35f, 0.62f, 2.25f, 22f, 90, 0xFF4A5058L),
    MUTANT("MUTANT", 125f, 2.65f, 0.46f, 1.9f, 15f, 75, 0xFF77B83CL)
}

enum class BossType(
    val displayName: String,
    val subtitle: String,
    val roleTag: String,
    val baseHp: Float,
    val speed: Float,
    val radius: Float,
    val height: Float,
    val bounty: Int,
    val primaryAbility: String,
    val armorPct: Int,
    val weakpoint: String,
    val accentHex: Long
) {
    THE_BRUTE(
        "THE BRUTE",
        "ARMORED JUGGERNAUT // SEISMIC UNIT",
        "ACTIVE",
        900f,
        1.45f,
        0.95f,
        2.9f,
        1500,
        "SEISMIC SLAM",
        45,
        "EXPOSED SPINE CORE",
        0xFFD97707L
    ),
    THE_SCREAMER(
        "THE SCREAMER",
        "ACOUSTIC AMPLIFIER // ALERT UNIT",
        "SONIC",
        820f,
        2.15f,
        0.72f,
        2.35f,
        1750,
        "SONIC PULSE",
        25,
        "RESONATOR THROAT",
        0xFFAB8985L
    ),
    THE_CHARGER(
        "THE CHARGER",
        "KINETIC BREACHER // RUSH UNIT",
        "RUSH",
        1050f,
        2.3f,
        0.85f,
        2.45f,
        2000,
        "BULL RUSH",
        40,
        "REAR ACTUATOR",
        0xFFB91C1CL
    ),
    THE_TOXIC_ONE(
        "THE TOXIC ONE",
        "BIO-HAZARD EMITTER // ZONE UNIT",
        "ACID",
        1200f,
        1.65f,
        0.88f,
        2.65f,
        2400,
        "HAZARD VENT",
        30,
        "DORSAL CANISTER",
        0xFF96D947L
    ),
    THE_OVERLORD(
        "THE OVERLORD",
        "APEX CONTAINMENT ANOMALY // MULTI-PHASE",
        "APEX",
        1950f,
        2.05f,
        1.12f,
        3.25f,
        3500,
        "PHASE OVERDRIVE",
        50,
        "CHEST REACTOR",
        0xFFFF5252L
    )
}

enum class MedicalItemType(
    val title: String,
    val badge: String,
    val description: String,
    val basePrice: Int,
    val escalationStep: Float,
    val maxPurchases: Int = 99
) {
    FIRST_AID_KIT(
        "FIRST AID KIT",
        "FIELD TRAUMA",
        "Restores 50 HP over time when triggered via quick-slot [4].",
        150,
        0.25f
    ),
    ADVANCED_MEDKIT(
        "ADVANCED MEDKIT",
        "SURGICAL PACK",
        "Restores 85% max HP instantly and clears toxic exposure.",
        350,
        0.35f
    ),
    HEALTH_BOOSTER(
        "HEALTH BOOSTER",
        "OVER-HEAL SHIELD",
        "Grants +35 temporary tactical over-heal shield buffer.",
        300,
        0.33f
    ),
    MAX_HP_UPGRADE(
        "MAXIMUM HEALTH UPGRADE",
        "PERMANENT",
        "Permanently raises max HP capacity by +25 HP for this run.",
        850,
        0.45f,
        maxPurchases = 5
    ),
    REGEN_BOOSTER(
        "HEALTH REGEN BOOSTER",
        "PASSIVE",
        "Passive nanite infusion regenerating +2 HP/sec after 4s out of combat.",
        900,
        0.50f,
        maxPurchases = 3
    )
}

enum class DefenseItemType(
    val title: String,
    val badge: String,
    val description: String,
    val price: Int
) {
    AUTOMATED_TURRET(
        "AUTOMATED TURRET",
        "MAX 2 ACTIVE",
        "360° sentry pulse unit with 240 rounds. Targets closest threat automatically.",
        1200
    ),
    ELECTRIC_TRAP(
        "ELECTRIC TRAP",
        "CHOKE GRID",
        "High-voltage floor grid that arcs across nearby hostiles and slows rushers.",
        550
    ),
    REINFORCED_BARRICADE(
        "REINFORCED BARRICADE",
        "STACKABLE",
        "Steel-plate corridor barrier (1,500 HP) that funnels waves and blocks breaches.",
        400
    ),
    SUPPORT_DRONE(
        "SUPPORT DRONE",
        "COMPANION",
        "Autonomous hovering escort firing suppressed kinetic bursts at special threats.",
        1800
    ),
    PORTABLE_SHIELD(
        "PORTABLE SHIELD",
        "BARRIER",
        "Deployable ballistic energy buffer absorbing 60 incoming impact damage.",
        750
    ),
    AMMO_STATION(
        "AMMO RESUPPLY STATION",
        "FIELD CRATE",
        "Field crate providing 4 full reserve refills mid-wave when interacted with.",
        950
    ),
    CRYO_EMP_CHARGE(
        "CRYO-EMP CHARGE",
        "QUICK-SLOT [G]",
        "Throwable arc charge that bounces off walls, blasts hostiles, and stuns swarms.",
        260
    )
}

enum class GraphicsQuality(
    val label: String,
    val detailHint: String,
    val fogEnd: Float,
    val drawParticles: Int
) {
    LOW("LOW", "Fog 24m · 40 FX", 24f, 40),
    HIGH("HIGH", "Fog 34m · 90 FX", 34f, 90),
    ULTRA("ULTRA", "Fog 44m · 150 FX", 44f, 150)
}

enum class ResolutionPreset(
    val label: String,
    val shortLabel: String,
    val scaleFactor: Float
) {
    PERF_720("1280 x 720 (PERF)", "720P", 0.67f),
    BALANCED_900("1600 x 900 (BALANCED)", "900P", 0.85f),
    NATIVE_1080("1920 x 1080 (NATIVE)", "NATIVE", 1.0f)
}

enum class ControlMode(val label: String) {
    DESKTOP_KBM("DESKTOP KB+M"),
    MOBILE_LANDSCAPE("MOBILE LANDSCAPE")
}

enum class DifficultyLevel(
    val label: String,
    val shortLabel: String,
    val hpMult: Float,
    val speedMult: Float,
    val dmgMult: Float,
    val creditMult: Float,
    val startCredits: Int,
    val accentHex: Long,
    val hint: String
) {
    RECRUIT("RECRUIT", "REC", 0.75f, 0.90f, 0.80f, 0.90f, 650, 0xFFA0D2ACL, "-25% HP · +200 CR"),
    OPERATIVE("OPERATIVE", "OPR", 1.00f, 1.00f, 1.00f, 1.00f, 450, 0xFFFFB77DL, "STANDARD SECTOR-04"),
    NIGHTMARE("NIGHTMARE", "NGT", 1.45f, 1.18f, 1.45f, 1.50f, 300, 0xFFFFB4ABL, "+45% HP/DMG · 1.5x CR")
}

enum class CareerMedal(
    val id: String,
    val title: String,
    val requirement: String,
    val accentHex: Long
) {
    FIRST_BLOOD("first_blood", "FIRST BLOOD", "Eliminate 10 infected", 0xFFA0D2ACL),
    SHARPSHOOTER("sharpshooter", "SHARPSHOOTER", "Score 25 headshot crits", 0xFFFFD54FL),
    OVERLORD_SLAYER("overlord_slayer", "APEX SLAYER", "Neutralize 3 bosses", 0xFFFFB77DL),
    COMBO_MASTER("combo_master", "COMBO MASTER", "Reach a 10x kill streak", 0xFFFF8A65L),
    PLASMA_TACTICIAN("plasma_tactician", "CRYO TACTICIAN", "Defeat 10 with plasma barrels", 0xFF64D8FFL),
    HOLD_THE_LINE("hold_the_line", "HOLD THE LINE", "Reach Wave 10", 0xFFA0D2ACL),
    NIGHTMARE_SURVIVOR("nightmare_survivor", "NIGHTMARE BREAKER", "Reach Wave 5 on Nightmare", 0xFFFFB4ABL),
    EXTRACTION_COMPLETE("extraction_complete", "EXTRACTION HERO", "Defeat the Final Overlord", 0xFFFFD54FL)
}

data class KillFeedEntry(
    val id: Int,
    val label: String,
    val tag: String,
    val isCrit: Boolean,
    val isBoss: Boolean,
    val alpha: Float
)

data class GameSettings(
    val graphicsQuality: GraphicsQuality = GraphicsQuality.HIGH,
    val resolutionPreset: ResolutionPreset = ResolutionPreset.NATIVE_1080,
    val targetFps: Int = 60,
    val sfxVolume: Float = 0.85f,
    val musicVolume: Float = 0.60f,
    val aimSensitivity: Float = 1.05f,
    val fovDeg: Float = 90f,
    val invertY: Boolean = false,
    val controlMode: ControlMode = ControlMode.MOBILE_LANDSCAPE,
    val showTouchHud: Boolean = true,
    val touchOpacity: Float = 0.90f,
    val difficulty: DifficultyLevel = DifficultyLevel.OPERATIVE,
    val hapticsEnabled: Boolean = true
)

data class CareerStats(
    val bestWave: Int = 0,
    val totalKills: Int = 0,
    val totalBossesDefeated: Int = 0,
    val totalCreditsEarned: Int = 0,
    val totalPlayTimeSec: Int = 0,
    val runsPlayed: Int = 0,
    val totalHeadshots: Int = 0,
    val bestCombo: Int = 0,
    val barrelKills: Int = 0,
    val extractions: Int = 0,
    val bestNightmareWave: Int = 0,
    val unlockedMedals: Set<String> = emptySet()
)

data class SavedRunSummary(
    val slotId: Int,
    val wave: Int,
    val credits: Int,
    val hp: Int,
    val maxHp: Int,
    val primaryWeaponName: String,
    val timestampLabel: String,
    val score: Int
)

/**
 * Full wave-start checkpoint payload (SaveRepository schema v2).
 * Every progress field has a backward-compatible default so legacy v1
 * saves (which only stored wave/credits/hp/weapons/supplies) still load.
 */
data class CheckpointSnapshot(
    val wave: Int,
    val credits: Int,
    val hp: Int,
    val maxHp: Int,
    val primaryWeapon: WeaponState,
    val secondaryWeapon: WeaponState?,
    val medkits: Int,
    val traps: Int,
    val kills: Int,
    val difficulty: DifficultyLevel,
    val grenades: Int = 2,
    val shield: Int = 0,
    val activeSlotIndex: Int = 0,
    val ownedWeapons: List<WeaponState> = emptyList(),
    val damageUpgradeLevel: Int = 1,
    val reloadUpgradeLevel: Int = 1,
    val medicalPurchases: Map<MedicalItemType, Int> = emptyMap(),
    val openDoorIds: Set<String> = emptySet(),
    val completedObjectiveIds: Set<String> = emptySet(),
    val barricadeHp: Map<String, Float> = emptyMap(),
    val pendingExtractionAmbush: Boolean = false,
    val extractionAmbushActive: Boolean = false
)

data class BackpackEntry(
    val id: String,
    val title: String,
    val kind: String,
    val quantityLabel: String,
    val description: String,
    val weaponDefId: String? = null,
    val medicalType: MedicalItemType? = null,
    val defenseType: DefenseItemType? = null
)

data class ActiveBossUi(
    val type: BossType,
    val hp: Float,
    val maxHp: Float,
    val phase: Int,
    val activeAbilityLabel: String,
    val isTelegraphing: Boolean,
    val distanceMeters: Float
)

data class WaveSummaryUi(
    val waveCleared: Int,
    val nextWave: Int,
    val zombiesDefeated: Int,
    val creditsEarned: Int,
    val accuracyPct: Float,
    val grade: String,
    val bonusNote: String,
    val nextThreatNote: String,
    val wavesUntilBoss: Int,
    val nextBossName: String
)

data class BossDefeatBanner(
    val bossName: String,
    val bountyCredits: Int,
    val unlockNote: String
)

data class BossIntroBanner(
    val bossType: BossType,
    val alpha: Float
)

data class DamageIndicatorUi(
    /** Relative angle in radians from player forward (0 = front, PI = behind, +PI/2 = right) */
    val angleOffsetRad: Float,
    val alpha: Float
)

data class FloatingDamageUi(
    val id: Int,
    /** Normalized screen X in 0f..1f */
    val screenX: Float,
    /** Normalized screen Y in 0f..1f */
    val screenY: Float,
    val amount: Int,
    val isCrit: Boolean,
    val isSupport: Boolean = false,
    val label: String? = null,
    val alpha: Float,
    val scale: Float
)

data class GameOverStats(
    val finalWave: Int,
    val zombiesDefeated: Int,
    val bossesDefeated: Int,
    val totalCreditsEarned: Int,
    val survivalTimeSec: Int,
    val bestWave: Int,
    val isNewRecord: Boolean,
    val isVictory: Boolean = false,
    val difficultyLabel: String = "OPERATIVE",
    val bestCombo: Int = 0,
    val headshots: Int = 0,
    val newMedals: List<String> = emptyList()
)

data class ObjectiveStatusUi(
    val completed: Int,
    val total: Int,
    val activeLabel: String,
    val lockedRoomsRemaining: Int
)

data class GameUiSnapshot(
    val screen: AppScreen = AppScreen.MAIN_MENU,
    val hasActiveRun: Boolean = false,
    val isPaused: Boolean = false,
    val wave: Int = 1,
    val enemiesRemaining: Int = 0,
    val totalWaveEnemies: Int = 0,
    val intermissionSec: Int = 0,
    val isHordeEvent: Boolean = false,
    val hordeTimeRemainingSec: Int = 0,
    val hordeSwarmCount: Int = 0,
    val hp: Int = 100,
    val maxHp: Int = 100,
    val shield: Int = 0,
    val maxShield: Int = 60,
    val stamina: Float = 1f,
    val credits: Int = 450,
    val totalCreditsEarned: Int = 450,
    val totalKills: Int = 0,
    val bossesDefeated: Int = 0,
    val survivalTimeSec: Int = 0,
    val medkitCount: Int = 2,
    val trapCount: Int = 1,
    val grenadeCount: Int = 2,
    val dashReady: Boolean = true,
    val dashCooldownFraction: Float = 1f,
    val isDashing: Boolean = false,
    val meleeReady: Boolean = true,
    val meleeCooldownFraction: Float = 1f,
    val overchargeTimeRemaining: Float = 0f,
    val activeTurrets: Int = 0,
    val maxTurrets: Int = 2,
    val turretAmmoSummary: String? = null,
    val droneActive: Boolean = false,
    val barricadeCount: Int = 0,
    val allBarricadesFull: Boolean = false,
    val ammoStationCount: Int = 0,
    val activeSlotIndex: Int = 0,
    val primaryWeapon: WeaponState = WeaponState("mk18", 1, 30, 150),
    val secondaryWeapon: WeaponState? = WeaponState("m870", 1, 8, 32),
    val ownedWeapons: List<WeaponState> = emptyList(),
    val backpack: List<BackpackEntry> = emptyList(),
    val medicalPurchases: Map<MedicalItemType, Int> = emptyMap(),
    val damageUpgradeLevel: Int = 1,
    val reloadUpgradeLevel: Int = 1,
    val isReloading: Boolean = false,
    val reloadProgress: Float = 0f,
    val activeReloadAttempted: Boolean = false,
    val isMagOverclocked: Boolean = false,
    val isSprinting: Boolean = false,
    val isAds: Boolean = false,
    val adsBlend: Float = 0f,
    val hitMarkerAlpha: Float = 0f,
    val lastHitWasCrit: Boolean = false,
    val damageFlashAlpha: Float = 0f,
    val damageIndicators: List<DamageIndicatorUi> = emptyList(),
    val floatingDamages: List<FloatingDamageUi> = emptyList(),
    val toxicExposure: Boolean = false,
    val currentRoomName: String = "MAIN ATRIUM",
    val interactionPrompt: String? = null,
    val lootToast: String? = null,
    val alertBanner: String? = null,
    val bossProximityPct: Int = 0,
    val upcomingBossName: String = "THE BRUTE",
    val activeBoss: ActiveBossUi? = null,
    val bossIntroBanner: BossIntroBanner? = null,
    val bossDefeatBanner: BossDefeatBanner? = null,
    val waveSummary: WaveSummaryUi? = null,
    val gameOverStats: GameOverStats? = null,
    val objective: ObjectiveStatusUi = ObjectiveStatusUi(0, 3, "RESTORE POWER RELAY A", 2),
    val settings: GameSettings = GameSettings(),
    val careerStats: CareerStats = CareerStats(),
    val savedRuns: List<SavedRunSummary> = emptyList(),
    val comboCount: Int = 0,
    val comboMultiplier: Float = 1f,
    val comboTimeFraction: Float = 0f,
    val headshotStreak: Int = 0,
    val killFeed: List<KillFeedEntry> = emptyList(),
    val isExtractionAmbush: Boolean = false,
    val lowHpPulse: Float = 0f,
    val minimapPlayerX: Float = 0f,
    val minimapPlayerZ: Float = 0f,
    val minimapPlayerYaw: Float = 0f,
    val minimapEnemies: List<Pair<Float, Float>> = emptyList(),
    val minimapBossPos: Pair<Float, Float>? = null,
    val minimapWalls: List<MinimapRect> = emptyList(),
    val minimapDoors: List<MinimapDoor> = emptyList(),
    val minimapObjectives: List<MinimapObjective> = emptyList(),
    val minimapResupply: List<Triple<Float, Float, Boolean>> = emptyList(),
    val minimapHazards: List<Triple<Float, Float, Float>> = emptyList(),
    val minimapBarrels: List<Pair<Float, Float>> = emptyList(),
    val minimapTurrets: List<Triple<Float, Float, Boolean>> = emptyList(),
    val viewportAspect: Float = 16f / 9f
)

data class MinimapRect(val minX: Float, val minZ: Float, val maxX: Float, val maxZ: Float, val isCrate: Boolean = false)
data class MinimapDoor(val minX: Float, val minZ: Float, val maxX: Float, val maxZ: Float, val isOpen: Boolean)
data class MinimapObjective(val x: Float, val z: Float, val completed: Boolean)
