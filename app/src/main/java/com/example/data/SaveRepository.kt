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
    }

    // Version 1 is a wave-start checkpoint, not a live combat snapshot.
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
            difficulty = diff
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
        wave: Int,
        credits: Int,
        hp: Int,
        maxHp: Int,
        primaryId: String,
        secondaryId: String?,
        medkits: Int,
        traps: Int,
        kills: Int,
        difficulty: DifficultyLevel,
        timestampLabel: String
    ): List<SavedRunSummary> {
        val safeSlot = slotId.coerceIn(1, 3)
        require(wave in 1..100_000 && credits >= 0 && maxHp in 1..100_000 && hp in 1..maxHp)
        require(medkits >= 0 && traps >= 0 && kills >= 0)
        require(primaryId in GameCatalog.weaponById && (secondaryId == null || secondaryId in GameCatalog.weaponById))
        val score = wave * 1000 + kills * 25 + credits
        context.zombieSiegeStore.edit { p ->
            p[slotVersionKey(safeSlot)] = 1
            p[slotExistsKey(safeSlot)] = true
            p[slotWaveKey(safeSlot)] = wave
            p[slotCreditsKey(safeSlot)] = credits
            p[slotHpKey(safeSlot)] = hp
            p[slotMaxHpKey(safeSlot)] = maxHp
            p[slotPrimaryKey(safeSlot)] = primaryId
            p[slotSecondaryKey(safeSlot)] = secondaryId ?: ""
            p[slotMedkitsKey(safeSlot)] = medkits
            p[slotTrapsKey(safeSlot)] = traps
            p[slotScoreKey(safeSlot)] = score
            p[slotTimeKey(safeSlot)] = timestampLabel
            p[slotDiffKey(safeSlot)] = difficulty.name
            p[slotKillsKey(safeSlot)] = kills
        }
        return loadAllSavedRuns()
    }

    private fun isValidSlot(p: Preferences, slot: Int): Boolean {
        if (p[slotExistsKey(slot)] != true || (p[slotVersionKey(slot)] ?: 0) !in 0..1) return false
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

    data class SavedCheckpointData(
        val primaryId: String,
        val secondaryId: String?,
        val medkits: Int,
        val traps: Int,
        val kills: Int,
        val difficulty: DifficultyLevel
    )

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
        return SavedCheckpointData(pri, sec, meds, traps, kills, diff)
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
        }
        return loadAllSavedRuns()
    }
}
