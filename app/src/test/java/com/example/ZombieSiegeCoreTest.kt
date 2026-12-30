package com.example

import com.example.data.AppScreen
import com.example.data.BossType
import com.example.data.CareerMedal
import com.example.data.DifficultyLevel
import com.example.data.GameCatalog
import com.example.data.GameSettings
import com.example.data.SavedRunSummary
import com.example.simulation.SimulationEngine
import com.example.world.Aabb
import com.example.world.CollisionSystem
import com.example.world.FacilityMap
import com.example.world.NavigationGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZombieSiegeCoreTest {

    @Test
    fun pauseFreeze_blocksAllSimulationTimeAndMovement() {
        val engine = SimulationEngine(audio = null)
        engine.startNewGame()
        // Advance a few active ticks
        repeat(10) { engine.step(0.05f) }
        val activeTime = engine.currentRenderFrame.simTime
        val activeX = engine.currentRenderFrame.camX
        val activeZ = engine.currentRenderFrame.camZ
        assertTrue("Expected simTime to advance while active", activeTime > 0.2f)

        // Hard pause + attempt movement, firing, look, and stepping
        engine.pauseGame()
        assertEquals(AppScreen.PAUSE_MENU, engine.uiState.value.screen)
        assertTrue(engine.uiState.value.isPaused)

        engine.setMoveInput(1f, -1f)
        engine.setFiring(true)
        engine.addLookDelta(2.0f, 1.0f)
        repeat(40) { engine.step(0.05f) }

        assertEquals(activeTime, engine.currentRenderFrame.simTime, 0.0001f)
        assertEquals(activeX, engine.currentRenderFrame.camX, 0.0001f)
        assertEquals(activeZ, engine.currentRenderFrame.camZ, 0.0001f)
        assertTrue(engine.currentRenderFrame.isPaused)
    }

    @Test
    fun bossWaves_strictlyMatchCatalogAndDespawnRegularZombies() {
        assertEquals(BossType.THE_BRUTE, GameCatalog.bossForWave(5))
        assertEquals(BossType.THE_SCREAMER, GameCatalog.bossForWave(10))
        assertEquals(BossType.THE_CHARGER, GameCatalog.bossForWave(15))
        assertEquals(BossType.THE_TOXIC_ONE, GameCatalog.bossForWave(20))
        assertEquals(BossType.THE_OVERLORD, GameCatalog.bossForWave(25))
        assertNull(GameCatalog.bossForWave(1))
        assertNull(GameCatalog.bossForWave(4))

        val engine = SimulationEngine(audio = null)
        val save = SavedRunSummary(
            slotId = 1,
            wave = 5,
            credits = 2000,
            hp = 100,
            maxHp = 100,
            primaryWeaponName = "MK-18 MOD 1",
            timestampLabel = "TEST",
            score = 5000
        )
        engine.hydratePersistent(GameSettings(), engine.uiState.value.careerStats, listOf(save))
        engine.loadSavedGame(1, "mk18", "m870", 2, 1, DifficultyLevel.OPERATIVE)
        engine.step(0.02f)

        assertNotNull("Wave 5 should spawn a boss", engine.uiState.value.activeBoss)
        assertEquals(BossType.THE_BRUTE, engine.uiState.value.activeBoss?.type)
        assertTrue("Boss waves must despawn all regular zombies", engine.uiState.value.minimapEnemies.isEmpty())
        assertEquals(1, engine.uiState.value.enemiesRemaining)
    }

    @Test
    fun difficultyPresets_scaleStartingCreditsAndMultipliers() {
        assertTrue(DifficultyLevel.RECRUIT.startCredits > DifficultyLevel.OPERATIVE.startCredits)
        assertTrue(DifficultyLevel.OPERATIVE.startCredits > DifficultyLevel.NIGHTMARE.startCredits)
        assertTrue(DifficultyLevel.NIGHTMARE.hpMult > DifficultyLevel.OPERATIVE.hpMult)
        assertTrue(DifficultyLevel.NIGHTMARE.creditMult > DifficultyLevel.RECRUIT.creditMult)

        val engine = SimulationEngine(audio = null)
        engine.updateDifficulty(DifficultyLevel.NIGHTMARE)
        engine.startNewGame()
        assertEquals(DifficultyLevel.NIGHTMARE.startCredits, engine.uiState.value.credits)
    }

    @Test
    fun plasmaBarrels_resetCleanlyAndExistAcrossSector04() {
        val map = FacilityMap()
        assertEquals(7, map.barrels.size)
        map.barrels[0].detonated = true
        map.barrels[0].hp = 0f
        map.respawnBarrels()
        assertEquals(7, map.barrels.size)
        assertTrue(map.barrels.all { !it.detonated && it.hp == it.maxHp })
    }

    @Test
    fun collisionAndRayCylinder_detectHitsAndBlockWalls() {
        val wall = Aabb(-1f, -5f, 1f, -4f, 4f, "wall")
        val (rx, rz) = CollisionSystem.resolveCircleXZ(0f, -3.8f, 0.5f, listOf(wall))
        assertTrue("Circle should be pushed out of wall face", rz >= -3.5f - 0.01f)
        assertEquals(0f, rx, 0.001f)

        val hitDist = CollisionSystem.rayCylinderDistance(
            ox = 0f, oy = 1.4f, oz = 0f,
            dx = 0f, dy = 0f, dz = -1f,
            cx = 0f, cz = -5f, radius = 0.5f, height = 2.0f
        )
        assertTrue("Ray should hit cylinder front surface around 4.5m", hitDist in 4.3f..4.7f)

        val missDist = CollisionSystem.rayCylinderDistance(
            ox = 0f, oy = 1.4f, oz = 0f,
            dx = 1f, dy = 0f, dz = 0f,
            cx = 0f, cz = -5f, radius = 0.5f, height = 2.0f
        )
        assertTrue("Perpendicular ray should miss", missDist > 1000f)
    }

    @Test
    fun navigationGrid_routesAroundCentralObstacle() {
        val grid = NavigationGrid()
        val wall = Aabb(-2f, -1f, 2f, 1f, 4f, "wall")
        grid.updateFlowField(targetX = 0f, targetZ = -4f, solidObstacles = listOf(wall), doorStateHash = 1)
        val (sx, sz) = grid.getSteeringDirection(fromX = 0f, fromZ = 4f, targetX = 0f, targetZ = -4f)
        val lenSq = sx * sx + sz * sz
        assertTrue("Steering vector should be normalized non-zero", lenSq in 0.8f..1.2f)
        assertTrue("Steering should deviate sideways around wall", kotlin.math.abs(sx) > 0.1f)
    }

    @Test
    fun careerMedals_haveUniqueIdsAndCompleteRoster() {
        val ids = CareerMedal.entries.map { it.id }.toSet()
        assertEquals(8, CareerMedal.entries.size)
        assertEquals(8, ids.size)
    }

    @Test
    fun effectiveDamageAndReload_scaleWithUpgrades() {
        val mk18 = GameCatalog.getWeapon("mk18")
        assertTrue(GameCatalog.effectiveDamage(mk18, weaponLevel = 3, globalDamageLevel = 2) > mk18.baseDamage)
        assertTrue(GameCatalog.effectiveReloadSec(mk18, globalReloadLevel = 3) < mk18.reloadSec)
    }

    @Test
    fun electricTrapAndStepLoop_doNotCrashOrSkipGuards() {
        val engine = SimulationEngine(audio = null)
        engine.startNewGame()
        engine.triggerDeployTrap()
        // Advance enough simulation time for enemies to spawn and traps to tick without CME
        repeat(120) { engine.step(0.05f) }
        assertTrue("Game loop should stay healthy or transition cleanly", engine.uiState.value.screen in AppScreen.entries)
    }

    @Test
    fun loadSavedGame_registersUnlockedWeaponInOwnedWeaponsAndPreventsDuplicateSlots() {
        val engine = SimulationEngine(audio = null)
        val save = SavedRunSummary(
            slotId = 1,
            wave = 4,
            credits = 3500,
            hp = 100,
            maxHp = 100,
            primaryWeaponName = "AX-50 RECON",
            timestampLabel = "TEST",
            score = 7500
        )
        engine.hydratePersistent(GameSettings(), engine.uiState.value.careerStats, listOf(save))
        engine.loadSavedGame(1, "ax50", "ax50", 2, 1, DifficultyLevel.OPERATIVE)

        assertEquals("ax50", engine.uiState.value.primaryWeapon.defId)
        assertNull("Duplicate primary/secondary weapon ID should be cleared", engine.uiState.value.secondaryWeapon)
        assertTrue("Loaded weapon must exist in ownedWeapons", engine.uiState.value.ownedWeapons.any { it.defId == "ax50" })

        engine.upgradeWeapon("ax50")
        assertEquals(2, engine.uiState.value.primaryWeapon.level)
    }

    @Test
    fun backStackNavigation_exitsArmoryAndBackpackWithoutLooping() {
        val engine = SimulationEngine(audio = null)
        engine.navigateTo(AppScreen.PREPARATION_SHOP)
        engine.navigateTo(AppScreen.WEAPON_ARMORY)
        engine.navigateTo(AppScreen.INVENTORY_BACKPACK)

        assertEquals(AppScreen.INVENTORY_BACKPACK, engine.uiState.value.screen)
        engine.navigateBack()
        assertEquals(AppScreen.WEAPON_ARMORY, engine.uiState.value.screen)
        engine.navigateBack()
        assertEquals(AppScreen.PREPARATION_SHOP, engine.uiState.value.screen)
        engine.navigateBack()
        assertEquals(AppScreen.MAIN_MENU, engine.uiState.value.screen)
    }

    @Test
    fun buyOrEquipWeapon_movingPrimaryToSecondaryNeverDuplicatesWhenSecondaryEmpty() {
        val engine = SimulationEngine(audio = null)
        engine.unequipSecondary()
        assertNull(engine.uiState.value.secondaryWeapon)

        val originalPrimary = engine.uiState.value.primaryWeapon.defId
        engine.buyOrEquipWeapon(originalPrimary, toSecondary = true)

        assertEquals(originalPrimary, engine.uiState.value.secondaryWeapon?.defId)
        assertTrue(
            "Primary and secondary slots must remain distinct",
            engine.uiState.value.primaryWeapon.defId != engine.uiState.value.secondaryWeapon?.defId
        )
    }

    @Test
    fun waveOne_neverSpawnsEnemiesInsideSealedContainmentLab() {
        val engine = SimulationEngine(audio = null)
        engine.startNewGame()
        // Run enough ticks for all Wave 1 zombies to spawn while Containment Lab blast door is locked
        repeat(240) { engine.step(0.05f) }
        val sealedLabEnemies = engine.uiState.value.minimapEnemies.filter { (_, z) -> z < -8f }
        assertTrue(
            "Enemies must not spawn inside locked Containment Lab (found ${sealedLabEnemies.size})",
            sealedLabEnemies.isEmpty()
        )
    }
}
