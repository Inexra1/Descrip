package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.zombieSiegeStore by preferencesDataStore(name = "zombie_siege_prefs")

class SaveRepository(private val context: Context) {

    private object Keys {
        val BEST_WAVE = intPreferencesKey("best_wave")
        val TOTAL_KILLS = intPreferencesKey("total_kills")
        val TOTAL_BOSSES = intPreferencesKey("total_bosses")
        val TOTAL_CREDITS = intPreferencesKey("total_credits")
        val TOTAL_PLAY_SEC = intPreferencesKey("total_play_sec")
        val RUNS_PLAYED = intPreferencesKey("runs_played")
        val TOTAL_HEADSHOTS = intPreferencesKey("total_headshots")
        val BEST_COMBO = intPreferencesKey("best_combo")
        val BARREL_KILLS = intPreferencesKey("barrel_kills")
        val EXTRACTIONS = intPreferencesKey("extractions")
        val BEST_NIGHTMARE_WAVE = intPreferencesKey("best_nightmare_wave")
        val UNLOCKED_MEDALS = stringPreferencesKey("unlocked_medals")

        val QUALITY = stringPreferencesKey("settings_quality")
        val RESOLUTION = stringPreferencesKey("settings_resolution")
        val TARGET_FPS = intPreferencesKey("settings_fps")
        val SFX_VOL = floatPreferencesKey("settings_sfx")
        val MUSIC_VOL = floatPreferencesKey("settings_music")
        val SENSITIVITY = floatPreferencesKey("settings_sens")
        val FOV = floatPreferencesKey("settings_fov")
        val INVERT_Y = booleanPreferencesKey("settings_invert_y")
        val CONTROL_MODE = stringPreferencesKey("settings_control_mode")
        val SHOW_TOUCH = booleanPreferencesKey("settings_touch")
        val TOUCH_OPACITY = floatPreferencesKey("settings_touch_opacity")
        val DIFFICULTY = stringPreferencesKey("settings_difficulty")
        val HAPTICS = booleanPreferencesKey("settings_haptics")
    }

    // Checkpoints are wave-start restarts, never live combat snapshots. v1 = core fields only;
    // v2 adds wing/loadout progress keys (all optional on read for backward compatibility).
    private fun slotVersionKey(slot: Int) = intPreferencesKey("save_${slot}_version")

    private fun slotExistsKey(slot: Int) = booleanPreferencesKey(if (slot == 1) "save_exists" else "save_${slot}_exists")
    private fun slotWaveKey(slot: Int) = intPreferencesKey(if (slot == 1) "save_wave" else "save_${slot}_wave")
    private fun slotCreditsKey(slot: Int) = intPreferencesKey(if (slot == 1) "save_credits" else "save_${slot}_credits")
    private fun slotHpKey(slot: Int) = intPreferencesKey(if (slot == 1) "save_hp" else "save_${slot}_hp")
    private fun slotMaxHpKey(slot: Int) = intPreferencesKey(if (slot == 1) "save_max_hp" else "save_${slot}_max_hp")
    private fun slotPrimaryKey(slot: Int) = stringPreferencesKey(if (slot == 1) "save_primary_id" else "save_${slot}_primary_id")
    private fun slotSecondaryKey(slot: Int) = stringPreferencesKey(if (slot == 1) "save_secondary_id" else "save_${slot}_secondary_id")
    private fun slotMedkitsKey(slot: Int) = intPreferencesKey(if (slot == 1) "save_medkits" else "save_${slot}_medkits")
    private fun slotTrapsKey(slot: Int) = intPreferencesKey(if (slot == 1) "save_traps" else "save_${slot}_traps")
    private fun slotScoreKey(slot: Int) = intPreferencesKey(if (slot == 1) "save_score" else "save_${slot}_score")
    private fun slotTimeKey(slot: Int) = stringPreferencesKey(if (slot == 1) "save_timestamp" else "save_${slot}_timestamp")
    private fun slotDiffKey(slot: Int) = stringPreferencesKey("save_${slot}_difficulty")
    private fun slotKillsKey(slot: Int) = intPreferencesKey("save_${slot}_kills")

    // --- Schema v2 progress keys (absent in legacy v1 saves; every reader defaults safely) ---
    private fun slotGrenadesKey(slot: Int) = intPreferencesKey("save_${slot}_grenades")
    private fun slotShieldKey(slot: Int) = intPreferencesKey("save_${slot}_shield")
    private fun slotActiveSlotKey(slot: Int) = intPreferencesKey("save_${slot}_active_slot")
    private fun slotPrimaryLevelKey(slot: Int) = intPreferencesKey("save_${slot}_primary_level")
    private fun slotPrimaryMagKey(slot: Int) = intPreferencesKey("save_${slot}_primary_mag")
    private fun slotPrimaryReserveKey(slot: Int) = intPreferencesKey("save_${slot}_primary_reserve")
    private fun slotSecondaryLevelKey(slot: Int) = intPreferencesKey("save_${slot}_secondary_level")
    private fun slotSecondaryMagKey(slot: Int) = intPreferencesKey("save_${slot}_secondary_mag")
    private fun slotSecondaryReserveKey(slot: Int) = intPreferencesKey("save_${slot}_secondary_reserve")
    private fun slotOwnedWeaponsKey(slot: Int) = stringPreferencesKey("save_${slot}_owned_weapons")
    private fun slotDamageUpgradeKey(slot: Int) = intPreferencesKey("save_${slot}_damage_upgrade")
    private fun slotReloadUpgradeKey(slot: Int) = intPreferencesKey("save_${slot}_reload_upgrade")
    private fun slotMedicalKey(slot: Int) = stringPreferencesKey("save_${slot}_medical_purchases")
    private fun slotOpenDoorsKey(slot: Int) = stringPreferencesKey("save_${slot}_open_doors")
    private fun slotObjectivesKey(slot: Int) = stringPreferencesKey("save_${slot}_completed_objectives")
    private fun slotBarricadesKey(slot: Int) = stringPreferencesKey("save_${slot}_barricade_hp")
    private fun slotPendingAmbushKey(slot: Int) = booleanPreferencesKey("save_${slot}_pending_ambush")
    private fun slotAmbushActiveKey(slot: Int) = booleanPreferencesKey("save_${slot}_ambush_active")

    suspend fun loadSettings(): GameSettings {
        val p = context.zombieSiegeStore.data.first()
        val q = GraphicsQuality.entries.firstOrNull { it.name == p[Keys.QUALITY] } ?: GraphicsQuality.HIGH
        val r = ResolutionPreset.entries.firstOrNull { it.name == p[Keys.RESOLUTION] } ?: ResolutionPreset.NATIVE_1080
        val cm = ControlMode.entries.firstOrNull { it.name == p[Keys.CONTROL_MODE] } ?: ControlMode.MOBILE_LANDSCAPE
        val diff = DifficultyLevel.entries.firstOrNull { it.name == p[Keys.DIFFICULTY] } ?: DifficultyLevel.OPERATIVE
        return GameSettings(
            graphicsQuality = q,
            resolutionPreset = r,
            targetFps = p[Keys.TARGET_FPS] ?: 60,
            sfxVolume = p[Keys.SFX_VOL] ?: 0.85f,
            musicVolume = p[Keys.MUSIC_VOL] ?: 0.60f,
            aimSensitivity = p[Keys.SENSITIVITY] ?: 1.05f,
            fovDeg = p[Keys.FOV] ?: 90f,
            invertY = p[Keys.INVERT_Y] ?: false,
            controlMode = cm,
            showTouchHud = p[Keys.SHOW_TOUCH] ?: (cm == ControlMode.MOBILE_LANDSCAPE),
            touchOpacity = p[Keys.TOUCH_OPACITY] ?: 0.90f,
            difficulty = diff,
            hapticsEnabled = p[Keys.HAPTICS] ?: true
        )
    }

    suspend fun saveSettings(s: GameSettings) {
        context.zombieSiegeStore.edit { p ->
            p[Keys.QUALITY] = s.graphicsQuality.name
            p[Keys.RESOLUTION] = s.resolutionPreset.name
            p[Keys.TARGET_FPS] = s.targetFps
            p[Keys.SFX_VOL] = s.sfxVolume
            p[Keys.MUSIC_VOL] = s.musicVolume
            p[Keys.SENSITIVITY] = s.aimSensitivity
            p[Keys.FOV] = s.fovDeg
            p[Keys.INVERT_Y] = s.invertY
            p[Keys.CONTROL_MODE] = s.controlMode.name
            p[Keys.SHOW_TOUCH] = s.showTouchHud
            p[Keys.TOUCH_OPACITY] = s.touchOpacity
            p[Keys.DIFFICULTY] = s.difficulty.name
            p[Keys.HAPTICS] = s.hapticsEnabled
        }
    }

    suspend fun loadCareerStats(): CareerStats {
        val p = context.zombieSiegeStore.data.first()
        return buildCareerStats(p)
    }

    private fun buildCareerStats(p: Preferences): CareerStats {
        val medalsRaw = p[Keys.UNLOCKED_MEDALS] ?: ""
        val medals = medalsRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        return CareerStats(
            bestWave = p[Keys.BEST_WAVE] ?: 0,
            totalKills = p[Keys.TOTAL_KILLS] ?: 0,
            totalBossesDefeated = p[Keys.TOTAL_BOSSES] ?: 0,
            totalCreditsEarned = p[Keys.TOTAL_CREDITS] ?: 0,
            totalPlayTimeSec = p[Keys.TOTAL_PLAY_SEC] ?: 0,
            runsPlayed = p[Keys.RUNS_PLAYED] ?: 0,
            totalHeadshots = p[Keys.TOTAL_HEADSHOTS] ?: 0,
            bestCombo = p[Keys.BEST_COMBO] ?: 0,
            barrelKills = p[Keys.BARREL_KILLS] ?: 0,
            extractions = p[Keys.EXTRACTIONS] ?: 0,
            bestNightmareWave = p[Keys.BEST_NIGHTMARE_WAVE] ?: 0,
            unlockedMedals = medals
        )
    }

    suspend fun recordRunEnd(
        stats: GameOverStats,
        barrelKillsRun: Int,
        difficulty: DifficultyLevel
    ): Pair<CareerStats, List<String>> {
        var updated = CareerStats()
        val newlyUnlocked = mutableListOf<String>()
        context.zombieSiegeStore.edit { p ->
            val prev = buildCareerStats(p)
            val best = maxOf(prev.bestWave, stats.finalWave)
            val kills = prev.totalKills + stats.zombiesDefeated
            val bosses = prev.totalBossesDefeated + stats.bossesDefeated
            val cr = prev.totalCreditsEarned + stats.totalCreditsEarned
            val time = prev.totalPlayTimeSec + stats.survivalTimeSec
            val runs = prev.runsPlayed + 1
            val headshots = prev.totalHeadshots + stats.headshots
            val bestCombo = maxOf(prev.bestCombo, stats.bestCombo)
            val totalBarrelKills = prev.barrelKills + barrelKillsRun
            val extractions = prev.extractions + if (stats.isVictory) 1 else 0
            val bestNightmare = if (difficulty == DifficultyLevel.NIGHTMARE) maxOf(prev.bestNightmareWave, stats.finalWave) else prev.bestNightmareWave

            val medals = prev.unlockedMedals.toMutableSet()
            fun check(medal: CareerMedal, condition: Boolean) {
                if (condition && medals.add(medal.id)) newlyUnlocked.add(medal.id)
            }
            check(CareerMedal.FIRST_BLOOD, kills >= 10)
            check(CareerMedal.SHARPSHOOTER, headshots >= 25)
            check(CareerMedal.OVERLORD_SLAYER, bosses >= 3)
            check(CareerMedal.COMBO_MASTER, bestCombo >= 10)
            check(CareerMedal.PLASMA_TACTICIAN, totalBarrelKills >= 10)
            check(CareerMedal.HOLD_THE_LINE, best >= 10)
            check(CareerMedal.NIGHTMARE_SURVIVOR, bestNightmare >= 5)
            check(CareerMedal.EXTRACTION_COMPLETE, extractions >= 1)

            p[Keys.BEST_WAVE] = best
            p[Keys.TOTAL_KILLS] = kills
            p[Keys.TOTAL_BOSSES] = bosses
            p[Keys.TOTAL_CREDITS] = cr
            p[Keys.TOTAL_PLAY_SEC] = time
            p[Keys.RUNS_PLAYED] = runs
            p[Keys.TOTAL_HEADSHOTS] = headshots
            p[Keys.BEST_COMBO] = bestCombo
            p[Keys.BARREL_KILLS] = totalBarrelKills
            p[Keys.EXTRACTIONS] = extractions
            p[Keys.BEST_NIGHTMARE_WAVE] = bestNightmare
            p[Keys.UNLOCKED_MEDALS] = medals.joinToString(",")
            updated = CareerStats(best, kills, bosses, cr, time, runs, headshots, bestCombo, totalBarrelKills, extractions, bestNightmare, medals)
        }
        return updated to newlyUnlocked
    }

    suspend fun saveRunCheckpoint(
        slotId: Int,
        snapshot: CheckpointSnapshot,
        timestampLabel: String
    ): List<SavedRunSummary> {
        val safeSlot = slotId.coerceIn(1, 3)
        val wave = snapshot.wave
        val credits = snapshot.credits
        val hp = snapshot.hp
        val maxHp = snapshot.maxHp
        val medkits = snapshot.medkits
        val traps = snapshot.traps
        val kills = snapshot.kills
        require(wave in 1..100_000 && credits >= 0 && maxHp in 1..100_000 && hp in 1..maxHp)
        require(medkits >= 0 && traps >= 0 && kills >= 0 && snapshot.grenades >= 0)
        require(snapshot.primaryWeapon.defId in GameCatalog.weaponById)
        require(snapshot.secondaryWeapon == null || snapshot.secondaryWeapon.defId in GameCatalog.weaponById)
        val score = wave * 1000 + kills * 25 + credits
        context.zombieSiegeStore.edit { p ->
            p[slotVersionKey(safeSlot)] = 2
            p[slotExistsKey(safeSlot)] = true
            p[slotWaveKey(safeSlot)] = wave
            p[slotCreditsKey(safeSlot)] = credits
            p[slotHpKey(safeSlot)] = hp
            p[slotMaxHpKey(safeSlot)] = maxHp
            p[slotPrimaryKey(safeSlot)] = snapshot.primaryWeapon.defId
            p[slotSecondaryKey(safeSlot)] = snapshot.secondaryWeapon?.defId ?: ""
            p[slotMedkitsKey(safeSlot)] = medkits
            p[slotTrapsKey(safeSlot)] = traps
            p[slotScoreKey(safeSlot)] = score
            p[slotTimeKey(safeSlot)] = timestampLabel
            p[slotDiffKey(safeSlot)] = snapshot.difficulty.name
            p[slotKillsKey(safeSlot)] = kills
            // --- v2 wing/loadout progress ---
            p[slotGrenadesKey(safeSlot)] = snapshot.grenades
            p[slotShieldKey(safeSlot)] = snapshot.shield.coerceAtLeast(0)
            p[slotActiveSlotKey(safeSlot)] = if (snapshot.activeSlotIndex == 1) 1 else 0
            p[slotPrimaryLevelKey(safeSlot)] = snapshot.primaryWeapon.level
            p[slotPrimaryMagKey(safeSlot)] = snapshot.primaryWeapon.ammoInMag
            p[slotPrimaryReserveKey(safeSlot)] = snapshot.primaryWeapon.reserveAmmo
            snapshot.secondaryWeapon?.let { sec ->
                p[slotSecondaryLevelKey(safeSlot)] = sec.level
                p[slotSecondaryMagKey(safeSlot)] = sec.ammoInMag
                p[slotSecondaryReserveKey(safeSlot)] = sec.reserveAmmo
            }
            p[slotOwnedWeaponsKey(safeSlot)] = snapshot.ownedWeapons
                .filter { it.defId in GameCatalog.weaponById }
                .joinToString(";") { "${it.defId}:${it.level}:${it.ammoInMag}:${it.reserveAmmo}" }
            p[slotDamageUpgradeKey(safeSlot)] = snapshot.damageUpgradeLevel
            p[slotReloadUpgradeKey(safeSlot)] = snapshot.reloadUpgradeLevel
            p[slotMedicalKey(safeSlot)] = snapshot.medicalPurchases.entries
                .filter { it.value > 0 }
                .joinToString(",") { "${it.key.name}:${it.value}" }
            p[slotOpenDoorsKey(safeSlot)] = snapshot.openDoorIds.joinToString(",")
            p[slotObjectivesKey(safeSlot)] = snapshot.completedObjectiveIds.joinToString(",")
            p[slotBarricadesKey(safeSlot)] = snapshot.barricadeHp.entries
                .joinToString(",") { "${it.key}:${it.value.toInt().coerceAtLeast(0)}" }
            p[slotPendingAmbushKey(safeSlot)] = snapshot.pendingExtractionAmbush
            p[slotAmbushActiveKey(safeSlot)] = snapshot.extractionAmbushActive
        }
        return loadAllSavedRuns()
    }

    private fun isValidSlot(p: Preferences, slot: Int): Boolean {
        if (p[slotExistsKey(slot)] != true || (p[slotVersionKey(slot)] ?: 0) !in 0..2) return false
        val wave = p[slotWaveKey(slot)] ?: return false
        val hp = p[slotHpKey(slot)] ?: return false
        val maxHp = p[slotMaxHpKey(slot)] ?: return false
        val primary = p[slotPrimaryKey(slot)] ?: return false
        val secondary = p[slotSecondaryKey(slot)]?.takeIf { it.isNotBlank() }
        return wave in 1..100_000 && hp in 1..maxHp && maxHp in 1..100_000 &&
            (p[slotCreditsKey(slot)] ?: -1) >= 0 && primary in GameCatalog.weaponById &&
            (secondary == null || secondary in GameCatalog.weaponById) &&
            (p[slotMedkitsKey(slot)] ?: 2) >= 0 && (p[slotTrapsKey(slot)] ?: 1) >= 0 &&
            (p[slotKillsKey(slot)] ?: 0) >= 0 &&
            (p[slotDiffKey(slot)] == null || DifficultyLevel.entries.any { it.name == p[slotDiffKey(slot)] })
    }

    suspend fun loadAllSavedRuns(): List<SavedRunSummary> {
        val p = context.zombieSiegeStore.data.first()
        val list = mutableListOf<SavedRunSummary>()
        for (slot in 1..3) {
            if (isValidSlot(p, slot)) {
                val pid = p[slotPrimaryKey(slot)] ?: "mk18"
                list.add(
                    SavedRunSummary(
                        slotId = slot,
                        wave = p[slotWaveKey(slot)] ?: 1,
                        credits = p[slotCreditsKey(slot)] ?: 450,
                        hp = p[slotHpKey(slot)] ?: 100,
                        maxHp = p[slotMaxHpKey(slot)] ?: 100,
                        primaryWeaponName = GameCatalog.getWeapon(pid).name,
                        timestampLabel = p[slotTimeKey(slot)] ?: "RECENT",
                        score = p[slotScoreKey(slot)] ?: 0
                    )
                )
            }
        }
        return list
    }

    /**
     * All v2 fields carry legacy-safe defaults: a v1 save (no v2 keys present)
     * deserializes to fresh wing state, level-1 full-ammo weapons and 2 grenades.
     * Ammo fields use -1 = "not saved, use full magazine/reserve".
     */
    data class SavedCheckpointData(
        val primaryId: String,
        val secondaryId: String?,
        val medkits: Int,
        val traps: Int,
        val kills: Int,
        val difficulty: DifficultyLevel,
        val grenades: Int = 2,
        val shield: Int = 0,
        val activeSlotIndex: Int = 0,
        val primaryLevel: Int = 1,
        val primaryAmmoInMag: Int = -1,
        val primaryReserveAmmo: Int = -1,
        val secondaryLevel: Int = 1,
        val secondaryAmmoInMag: Int = -1,
        val secondaryReserveAmmo: Int = -1,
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

    private fun parseIdSet(raw: String?): Set<String> =
        raw?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() && it.length <= 48 }?.toSet() ?: emptySet()

    private fun parseOwnedWeapons(raw: String?): List<WeaponState> {
        if (raw.isNullOrBlank()) return emptyList()
        val out = mutableListOf<WeaponState>()
        for (entry in raw.split(";")) {
            val parts = entry.split(":")
            if (parts.size != 4) continue
            val def = GameCatalog.weaponById[parts[0].trim()] ?: continue
            val level = parts[1].trim().toIntOrNull()?.coerceIn(1, 5) ?: continue
            val mag = parts[2].trim().toIntOrNull()?.coerceIn(0, def.magSize) ?: continue
            val reserve = parts[3].trim().toIntOrNull()?.coerceIn(0, def.maxReserve) ?: continue
            if (out.none { it.defId == def.id }) out.add(WeaponState(def.id, level, mag, reserve))
        }
        return out
    }

    suspend fun loadCheckpointData(slotId: Int): SavedCheckpointData? {
        val s = slotId.coerceIn(1, 3)
        val p = context.zombieSiegeStore.data.first()
        if (!isValidSlot(p, s)) return null
        val pri = p[slotPrimaryKey(s)] ?: "mk18"
        val sec = p[slotSecondaryKey(s)]?.takeIf { it.isNotBlank() }
        val meds = p[slotMedkitsKey(s)] ?: 2
        val traps = p[slotTrapsKey(s)] ?: 1
        val wave = p[slotWaveKey(s)] ?: 1
        val credits = p[slotCreditsKey(s)] ?: 450
        val score = p[slotScoreKey(s)] ?: 0
        val kills = p[slotKillsKey(s)] ?: ((score - wave * 1000 - credits) / 25).coerceAtLeast(0)
        val diff = DifficultyLevel.entries.firstOrNull { it.name == p[slotDiffKey(s)] } ?: DifficultyLevel.OPERATIVE
        val medical = mutableMapOf<MedicalItemType, Int>()
        p[slotMedicalKey(s)]?.split(",")?.forEach { entry ->
            val parts = entry.split(":")
            if (parts.size == 2) {
                val type = MedicalItemType.entries.firstOrNull { it.name == parts[0].trim() }
                val count = parts[1].trim().toIntOrNull()
                if (type != null && count != null && count > 0) {
                    medical[type] = count.coerceAtMost(type.maxPurchases)
                }
            }
        }
        val barricades = mutableMapOf<String, Float>()
        p[slotBarricadesKey(s)]?.split(",")?.forEach { entry ->
            val parts = entry.split(":")
            if (parts.size == 2) {
                val id = parts[0].trim()
                val hp = parts[1].trim().toFloatOrNull()
                if (id.isNotEmpty() && id.length <= 48 && hp != null && hp >= 0f) {
                    barricades[id] = hp.coerceAtMost(1500f)
                }
            }
        }
        return SavedCheckpointData(
            primaryId = pri,
            secondaryId = sec,
            medkits = meds,
            traps = traps,
            kills = kills,
            difficulty = diff,
            grenades = (p[slotGrenadesKey(s)] ?: 2).coerceAtLeast(0),
            shield = (p[slotShieldKey(s)] ?: 0).coerceAtLeast(0),
            activeSlotIndex = if ((p[slotActiveSlotKey(s)] ?: 0) == 1) 1 else 0,
            primaryLevel = (p[slotPrimaryLevelKey(s)] ?: 1).coerceIn(1, 5),
            primaryAmmoInMag = p[slotPrimaryMagKey(s)] ?: -1,
            primaryReserveAmmo = p[slotPrimaryReserveKey(s)] ?: -1,
            secondaryLevel = (p[slotSecondaryLevelKey(s)] ?: 1).coerceIn(1, 5),
            secondaryAmmoInMag = p[slotSecondaryMagKey(s)] ?: -1,
            secondaryReserveAmmo = p[slotSecondaryReserveKey(s)] ?: -1,
            ownedWeapons = parseOwnedWeapons(p[slotOwnedWeaponsKey(s)]),
            damageUpgradeLevel = (p[slotDamageUpgradeKey(s)] ?: 1).coerceIn(1, 5),
            reloadUpgradeLevel = (p[slotReloadUpgradeKey(s)] ?: 1).coerceIn(1, 4),
            medicalPurchases = medical,
            openDoorIds = parseIdSet(p[slotOpenDoorsKey(s)]),
            completedObjectiveIds = parseIdSet(p[slotObjectivesKey(s)]),
            barricadeHp = barricades,
            pendingExtractionAmbush = p[slotPendingAmbushKey(s)] ?: false,
            extractionAmbushActive = p[slotAmbushActiveKey(s)] ?: false
        )
    }

    suspend fun loadSavedWeaponIds(slotId: Int): Pair<String, String?> {
        val s = slotId.coerceIn(1, 3)
        val p = context.zombieSiegeStore.data.first()
        val pri = p[slotPrimaryKey(s)] ?: "mk18"
        val sec = p[slotSecondaryKey(s)]?.takeIf { it.isNotBlank() }
        return pri to sec
    }

    suspend fun loadSavedSupplies(slotId: Int): Pair<Int, Int> {
        val s = slotId.coerceIn(1, 3)
        val p = context.zombieSiegeStore.data.first()
        return (p[slotMedkitsKey(s)] ?: 2) to (p[slotTrapsKey(s)] ?: 1)
    }

    suspend fun loadSavedDifficulty(slotId: Int): DifficultyLevel {
        val s = slotId.coerceIn(1, 3)
        val p = context.zombieSiegeStore.data.first()
        return DifficultyLevel.entries.firstOrNull { it.name == p[slotDiffKey(s)] } ?: DifficultyLevel.OPERATIVE
    }

    suspend fun deleteSaveSlot(slotId: Int): List<SavedRunSummary> {
        val s = slotId.coerceIn(1, 3)
        context.zombieSiegeStore.edit { p ->
            p.remove(slotVersionKey(s))
            p.remove(slotExistsKey(s))
            p.remove(slotWaveKey(s))
            p.remove(slotCreditsKey(s))
            p.remove(slotHpKey(s))
            p.remove(slotMaxHpKey(s))
            p.remove(slotPrimaryKey(s))
            p.remove(slotSecondaryKey(s))
            p.remove(slotMedkitsKey(s))
            p.remove(slotTrapsKey(s))
            p.remove(slotScoreKey(s))
            p.remove(slotTimeKey(s))
            p.remove(slotDiffKey(s))
            p.remove(slotKillsKey(s))
            p.remove(slotGrenadesKey(s))
            p.remove(slotShieldKey(s))
            p.remove(slotActiveSlotKey(s))
            p.remove(slotPrimaryLevelKey(s))
            p.remove(slotPrimaryMagKey(s))
            p.remove(slotPrimaryReserveKey(s))
            p.remove(slotSecondaryLevelKey(s))
            p.remove(slotSecondaryMagKey(s))
            p.remove(slotSecondaryReserveKey(s))
            p.remove(slotOwnedWeaponsKey(s))
            p.remove(slotDamageUpgradeKey(s))
            p.remove(slotReloadUpgradeKey(s))
            p.remove(slotMedicalKey(s))
            p.remove(slotOpenDoorsKey(s))
            p.remove(slotObjectivesKey(s))
            p.remove(slotBarricadesKey(s))
            p.remove(slotPendingAmbushKey(s))
            p.remove(slotAmbushActiveKey(s))
        }
        return loadAllSavedRuns()
    }
}
