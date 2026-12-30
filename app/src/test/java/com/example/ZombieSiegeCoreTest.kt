package com.example

import com.example.data.AppScreen
import com.example.data.BossType
import com.example.data.CareerMedal
import com.example.data.CheckpointSnapshot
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

    @Test
    fun collisionSystem_pointBlankRayAndLineOfSightWork() {
        val pbDist = CollisionSystem.rayCylinderDistance(
            ox = 0f, oy = 1.4f, oz = 0f,
            dx = 0f, dy = 0f, dz = -1f,
            cx = 0f, cz = -0.2f, radius = 0.5f, height = 2.0f
        )
        assertEquals("Point-blank shot inside target cylinder should register distance 0", 0f, pbDist, 0.001f)

        val wall = Aabb(-2f, -4f, 2f, -3f, 4f, "wall")
        assertFalse(
            "Wall between points must block LOS",
            CollisionSystem.hasLineOfSight(0f, 1.5f, 0f, 0f, 1.5f, -6f, listOf(wall))
        )
        assertTrue(
            "Clear path without wall must allow LOS",
            CollisionSystem.hasLineOfSight(0f, 1.5f, 0f, 5f, 1.5f, -6f, listOf(wall))
        )
    }

    @Test
    fun dash_consumesStaminaFreezesOnPauseAndEntersCooldown() {
        val engine = SimulationEngine(audio = null)
        engine.startNewGame()
        engine.setMoveInput(0f, -1f)
        val startZ = engine.currentRenderFrame.camZ
        engine.triggerDash()
        assertTrue("Dash should set isDashing", engine.uiState.value.isDashing)
        assertFalse("Dash should enter cooldown immediately", engine.uiState.value.dashReady)
        assertTrue("Dash should consume stamina", engine.uiState.value.stamina < 1f)

        repeat(4) { engine.step(0.05f) }
        val dashedZ = engine.currentRenderFrame.camZ
        assertTrue("Dash should move player forward rapidly", dashedZ < startZ - 0.8f)

        // Verify pause freezes dash cooldown
        engine.pauseGame()
        val pausedCd = engine.uiState.value.dashCooldownFraction
        repeat(20) { engine.step(0.05f) }
        assertEquals(pausedCd, engine.uiState.value.dashCooldownFraction, 0.0001f)
    }

    @Test
    fun cryoEmpGrenade_throwsBouncesAndDetonates() {
        val engine = SimulationEngine(audio = null)
        engine.startNewGame()
        val initialGrenades = engine.uiState.value.grenadeCount
        assertTrue("Player should start with Cryo-EMP charges", initialGrenades > 0)

        engine.triggerThrowGrenade()
        assertEquals(initialGrenades - 1, engine.uiState.value.grenadeCount)
        assertTrue("Thrown grenade should appear in render frame", engine.currentRenderFrame.grenades.isNotEmpty())

        repeat(45) { engine.step(0.05f) }
        assertTrue("Grenade should detonate after fuse time", engine.currentRenderFrame.grenades.isEmpty())
    }

    @Test
    fun activeReloadSweetSpot_instantCompletesAndOverclocksMagazine() {
        val engine = SimulationEngine(audio = null)
        engine.startNewGame()
        // Spend a few shots so reload is allowed
        engine.setFiring(true)
        repeat(8) { engine.step(0.05f) }
        engine.setFiring(false)
        assertTrue(engine.uiState.value.primaryWeapon.ammoInMag < GameCatalog.getWeapon("mk18").magSize)

        engine.triggerReload()
        assertTrue("Reload should begin", engine.uiState.value.isReloading)

        // Advance until reloadProgress sits comfortably inside sweet spot (0.42..0.72)
        var safety = 0
        while (engine.uiState.value.reloadProgress < 0.50f && safety < 80) {
            engine.step(0.02f)
            safety++
        }
        assertTrue("Should reach sweet-spot reload window", engine.uiState.value.reloadProgress in 0.42f..0.72f)

        engine.triggerReload()
        assertFalse("Active reload should finish immediately", engine.uiState.value.isReloading)
        assertTrue("Successful active reload should overclock magazine", engine.uiState.value.isMagOverclocked)
        assertEquals(GameCatalog.getWeapon("mk18").magSize, engine.uiState.value.primaryWeapon.ammoInMag)
    }

    @Test
    fun meleeShove_triggersSwingAndCooldown() {
        val engine = SimulationEngine(audio = null)
        engine.startNewGame()
        assertTrue(engine.uiState.value.meleeReady)
        engine.triggerMeleeShove()
        assertFalse("Melee shove should enter cooldown", engine.uiState.value.meleeReady)
        assertTrue("Melee swing animation should be active", engine.currentRenderFrame.meleeSwing > 0f)
    }

    @Test
    fun shopGuards_preventWastingCreditsAtFullHpOrFullShield() {
        val engine = SimulationEngine(audio = null)
        engine.startNewGame()
        val startCredits = engine.uiState.value.credits
        // Full HP & not toxic -> buying ADVANCED_MEDKIT must be blocked
        engine.buyMedicalItem(com.example.data.MedicalItemType.ADVANCED_MEDKIT)
        assertEquals(startCredits, engine.uiState.value.credits)
    }

    @Test
    fun navigationGrid_escapesBlockedPaddedCellToNearestOpenSide() {
        val grid = NavigationGrid()
        // Thin horizontal wall blocking row around z=0; target is north of the wall at z=-4
        val wall = Aabb(-4f, -0.4f, 4f, 0.4f, 4f, "thin_wall")
        grid.updateFlowField(targetX = 0f, targetZ = -4f, solidObstacles = listOf(wall), doorStateHash = 7)
        // Place entity inside the wall's south padding side (z=+0.35 -> still inside padded blocked cell)
        val (sx, sz) = grid.getSteeringDirection(fromX = 0f, fromZ = 0.35f, targetX = 0f, targetZ = -4f)
        val lenSq = sx * sx + sz * sz
        assertTrue("Escape steering vector should be normalized", lenSq in 0.8f..1.2f)
        assertTrue("Should step outward to the nearest open south cell (sz > 0) rather than through the wall", sz > 0.2f)
    }

    @Test
    fun setSprinting_ignoredWhilePausedAndPreservesAds() {
        val engine = SimulationEngine(audio = null)
        engine.startNewGame()
        engine.setAds(true)
        assertTrue(engine.uiState.value.isAds)

        engine.pauseGame()
        engine.setSprinting(true)
        engine.resumeGame()

        assertTrue("ADS should stay enabled when sprint input arrived while paused", engine.uiState.value.isAds)
        assertFalse("Sprint must remain false after ignored paused input", engine.uiState.value.isSprinting)
    }

    @Test
    fun weaponSlotEdits_clearStaleReloadAndOverclockState() {
        val engine = SimulationEngine(audio = null)
        engine.startNewGame()
        engine.setFiring(true)
        repeat(8) { engine.step(0.05f) }
        engine.setFiring(false)

        engine.triggerReload()
        var safety = 0
        while (engine.uiState.value.reloadProgress < 0.50f && safety < 80) {
            engine.step(0.02f)
            safety++
        }
        engine.triggerReload()
        assertTrue("Active reload should overclock mag", engine.uiState.value.isMagOverclocked)

        engine.swapPrimarySecondarySlots()
        assertFalse("Swapping primary/secondary must clear overclock", engine.uiState.value.isMagOverclocked)
        assertFalse("Swapping primary/secondary must clear reloading", engine.uiState.value.isReloading)

        engine.setFiring(true)
        repeat(8) { engine.step(0.05f) }
        engine.setFiring(false)
        engine.triggerReload()
        assertTrue(engine.uiState.value.isReloading)
        engine.unequipSecondary()
        assertFalse("Unequipping secondary must clear reloading", engine.uiState.value.isReloading)
    }

    @Test
    fun activeReloadMiss_showsFeedbackAndContinuesReload() {
        val engine = SimulationEngine(audio = null)
        engine.startNewGame()
        engine.setFiring(true)
        repeat(8) { engine.step(0.05f) }
        engine.setFiring(false)

        engine.triggerReload()
        assertTrue(engine.uiState.value.isReloading)
        // Immediately press reload outside the 0.42..0.72 sweet spot
        engine.triggerReload()
        assertTrue("Missed active reload should keep reloading", engine.uiState.value.isReloading)
        assertFalse("Missed active reload must not overclock mag", engine.uiState.value.isMagOverclocked)
        assertEquals("RELOAD SYNC MISSED", engine.uiState.value.lootToast)
    }

    @Test
    fun grenadeSpawn_resolvesOutsideSolidWall() {
        val engine = SimulationEngine(audio = null)
        engine.startNewGame()
        // Walk north toward containment wall/pillars until blocked or close
        engine.setMoveInput(0f, -1f)
        repeat(120) { engine.step(0.05f) }
        engine.setMoveInput(0f, 0f)
        engine.triggerThrowGrenade()
        assertEquals(1, engine.currentRenderFrame.grenades.size)
        val g = engine.currentRenderFrame.grenades.first()
        val walls = FacilityMap().activeSolidObstacles(includeBarricades = false)
        for (w in walls) {
            val insideX = g.x > w.minX && g.x < w.maxX
            val insideZ = g.z > w.minZ && g.z < w.maxZ
            assertFalse("Grenade spawned inside obstacle ${w.tag}", insideX && insideZ)
        }
    }

    @Test
    fun buyAmmoRefillAll_blockedWhenFullAndSyncsOwnedWeapons() {
        val engine = SimulationEngine(audio = null)
        engine.startNewGame()
        val startCredits = engine.uiState.value.credits

        // Both weapons start full -> must not charge 240 CR
        engine.buyAmmoRefillAll()
        assertEquals(startCredits, engine.uiState.value.credits)
        assertEquals("AMMO ALREADY FULL", engine.uiState.value.lootToast)

        // Spend ammo, then refill and confirm ownedWeapons stays synced
        engine.setFiring(true)
        repeat(8) { engine.step(0.05f) }
        engine.setFiring(false)
        val mk18Def = GameCatalog.getWeapon("mk18")
        assertTrue(engine.uiState.value.primaryWeapon.ammoInMag < mk18Def.magSize)

        engine.buyAmmoRefillAll()
        assertEquals(startCredits - 240, engine.uiState.value.credits)
        assertEquals(mk18Def.magSize, engine.uiState.value.primaryWeapon.ammoInMag)
        val ownedMk18 = engine.uiState.value.ownedWeapons.first { it.defId == "mk18" }
        assertEquals(mk18Def.magSize, ownedMk18.ammoInMag)
        assertEquals(mk18Def.maxReserve, ownedMk18.reserveAmmo)
    }

    @Test
    fun setMoveInput_ignoresNonZeroWhilePausedButAllowsZeroing() {
        val engine = SimulationEngine(audio = null)
        engine.startNewGame()
        val startZ = engine.currentRenderFrame.camZ

        engine.pauseGame()
        engine.setMoveInput(0f, -1f)
        engine.resumeGame()
        repeat(6) { engine.step(0.05f) }

        assertEquals("Paused move input must not drift player after resume", startZ, engine.currentRenderFrame.camZ, 0.001f)
    }

    @Test
    fun restartRun_clearsTransientGunplayAndFeedbackState() {
        val engine = SimulationEngine(audio = null)
        engine.startNewGame()
        engine.setFiring(true)
        engine.step(0.05f)
        assertTrue(engine.currentRenderFrame.muzzleFlash > 0f || engine.currentRenderFrame.recoilKick > 0f)

        engine.restartRun()
        assertEquals(0f, engine.currentRenderFrame.muzzleFlash, 0.0001f)
        assertEquals(0f, engine.currentRenderFrame.recoilKick, 0.0001f)
        assertEquals(0f, engine.uiState.value.damageFlashAlpha, 0.0001f)
        assertNull(engine.uiState.value.lootToast)
    }

    @Test
    fun droneSpawnResolution_clearsSolidWallFootprint() {
        val walls = FacilityMap().activeSolidObstacles(includeBarricades = false)
        val wall = walls.first { it.tag == "wall" && it.width > 0.3f }
        // Attempt spawning a support drone overlapping the center of a solid wall
        val (rx, rz) = CollisionSystem.resolveCircleXZ(wall.centerX, wall.centerZ, 0.35f, walls)
        val insideX = rx > wall.minX && rx < wall.maxX
        val insideZ = rz > wall.minZ && rz < wall.maxZ
        assertFalse("Resolved drone spawn must sit outside wall ${wall.tag}", insideX && insideZ)
    }

    @Test
    fun explosionLineOfSight_blockedBySolidWall() {
        val wall = com.example.world.Aabb(
            minX = -0.5f, minZ = -4f,
            maxX = 0.5f, maxZ = 4f,
            height = 3.6f,
            tag = "wall"
        )
        assertFalse(
            "Solid wall must block blast line of sight",
            CollisionSystem.hasLineOfSight(-1.5f, 0.9f, 0f, 1.5f, 1.0f, 0f, listOf(wall))
        )
        assertTrue(
            "Open corridor must allow blast line of sight",
            CollisionSystem.hasLineOfSight(-1.5f, 0.9f, 5.5f, 1.5f, 1.0f, 5.5f, listOf(wall))
        )
    }

    @Test
    fun medkitAndReload_respectFullStateGuards() {
        val engine = SimulationEngine(audio = null)
        engine.startNewGame()
        val startMeds = engine.uiState.value.medkitCount
        assertEquals(engine.uiState.value.maxHp, engine.uiState.value.hp)

        engine.triggerUseMedkit()
        assertEquals("Medkit must not be consumed at full HP without toxic exposure", startMeds, engine.uiState.value.medkitCount)

        engine.triggerReload()
        assertFalse("Reload must not start when magazine is already full", engine.uiState.value.isReloading)
    }

    @Test
    fun loadSavedGame_restoresTotalKillsAndSupplies() {
        val engine = SimulationEngine(audio = null)
        val saved = listOf(
            com.example.data.SavedRunSummary(
                slotId = 2,
                wave = 4,
                credits = 1200,
                hp = 75,
                maxHp = 125,
                primaryWeaponName = "MK-18 CARBINE",
                timestampLabel = "12/29 21:00",
                score = 4 * 1000 + 87 * 25 + 1200
            )
        )
        engine.hydratePersistent(engine.uiState.value.settings, engine.uiState.value.careerStats, saved)
        engine.loadSavedGame(
            slotId = 2,
            primaryId = "mk18",
            secondaryId = "p226",
            medkits = 4,
            traps = 3,
            difficulty = DifficultyLevel.OPERATIVE,
            kills = 87
        )
        val state = engine.uiState.value
        assertEquals(87, state.totalKills)
        assertEquals(4, state.wave)
        assertEquals(1200, state.credits)
        assertEquals(75, state.hp)
        assertEquals(125, state.maxHp)
        assertEquals(1, state.medicalPurchases[com.example.data.MedicalItemType.MAX_HP_UPGRADE])
        assertEquals(4, state.medkitCount)
        assertEquals(3, state.trapCount)
    }

    @Test
    fun buyOrEquipWeapon_clearsAdsState() {
        val engine = SimulationEngine(audio = null)
        engine.startNewGame()
        engine.setAds(true)
        repeat(10) { engine.step(0.05f) }
        assertTrue(engine.uiState.value.isAds)
        assertTrue(engine.uiState.value.adsBlend > 0f)

        engine.buyOrEquipWeapon("p226", toSecondary = false)
        assertFalse("Equipping a weapon must clear ADS input", engine.uiState.value.isAds)
        assertEquals(0f, engine.uiState.value.adsBlend, 0.0001f)
    }

    @Test
    fun ammoStation_doesNotWasteChargeWhenAmmoFull() {
        val engine = SimulationEngine(audio = null)
        val saved = listOf(
            com.example.data.SavedRunSummary(
                slotId = 1,
                wave = 1,
                credits = 2000,
                hp = 100,
                maxHp = 100,
                primaryWeaponName = "MK-18 CARBINE",
                timestampLabel = "12/29 21:30",
                score = 3000
            )
        )
        engine.hydratePersistent(engine.uiState.value.settings, engine.uiState.value.careerStats, saved)
        engine.loadSavedGame(1, "mk18", "m870", 2, 1, DifficultyLevel.OPERATIVE)
        engine.buyDefenseItem(com.example.data.DefenseItemType.AMMO_STATION)
        repeat(3) { engine.step(0.05f) }
        assertTrue(engine.uiState.value.interactionPrompt?.contains("4 LEFT") == true)

        engine.triggerInteract()
        repeat(3) { engine.step(0.05f) }
        assertEquals("AMMO ALREADY FULL", engine.uiState.value.lootToast)
        assertTrue("Resupply charge must not be wasted at full ammo", engine.uiState.value.interactionPrompt?.contains("4 LEFT") == true)
    }

    @Test
    fun firstShot_firesBeforeRecoilKickIsAdded() {
        val engine = SimulationEngine(audio = null)
        engine.startNewGame()
        // Equip high-recoil AX-50 via save checkpoint with full ADS so spread is tiny (0.0014 rad)
        val saved = listOf(
            com.example.data.SavedRunSummary(
                slotId = 1,
                wave = 3,
                credits = 5000,
                hp = 100,
                maxHp = 100,
                primaryWeaponName = "AX-50 ANTI-MATERIEL",
                timestampLabel = "12/29 21:30",
                score = 8000
            )
        )
        engine.hydratePersistent(engine.uiState.value.settings, engine.uiState.value.careerStats, saved)
        engine.loadSavedGame(1, "ax50", "p226", 2, 1, DifficultyLevel.OPERATIVE)
        engine.setAds(true)
        repeat(15) { engine.step(0.05f) }
        engine.setFiring(true)
        engine.step(0.02f)
        engine.setFiring(false)

        val tracer = engine.currentRenderFrame.tracers.firstOrNull()
        assertNotNull("Firing AX-50 should emit a tracer", tracer)
        // Before fix, ax50 jumped +0.055 rad (~3.15 deg) upward before computing ray -> y2 > 1.9 at 10m;
        // after fix, eye height is 1.55m with pitch=0 so y2 stays right near 1.55m.
        val distXZ = kotlin.math.hypot((tracer!!.x2 - tracer.x1).toDouble(), (tracer.z2 - tracer.z1).toDouble()).toFloat()
        val slopeY = (tracer.y2 - 1.55f) / distXZ.coerceAtLeast(0.1f)
        assertTrue("First shot vertical slope ($slopeY) must match reticle pitch (0) rather than pre-applied recoil (0.055)", kotlin.math.abs(slopeY) < 0.02f)
    }

    @Test
    fun forwardPlacement_againstLockedDoorStaysOnPlayerSide() {
        val engine = SimulationEngine(audio = null)
        val saved = listOf(
            com.example.data.SavedRunSummary(
                slotId = 1,
                wave = 1,
                credits = 4000,
                hp = 100,
                maxHp = 100,
                primaryWeaponName = "MK-18 CARBINE",
                timestampLabel = "12/29 21:45",
                score = 5000
            )
        )
        engine.hydratePersistent(engine.uiState.value.settings, engine.uiState.value.careerStats, saved)
        engine.loadSavedGame(1, "mk18", "m870", 2, 2, DifficultyLevel.OPERATIVE)

        // Walk straight north (yaw = 0) up against the locked Containment Lab blast door (z = -7.65)
        engine.setMoveInput(0f, -1f)
        repeat(80) { engine.step(0.05f) }
        engine.setMoveInput(0f, 0f)
        assertTrue("Player must remain south of locked blast door", engine.currentRenderFrame.camZ > -7.65f)

        engine.buyDefenseItem(com.example.data.DefenseItemType.AUTOMATED_TURRET)
        engine.triggerDeployTrap()
        engine.step(0.05f)

        val turret = engine.currentRenderFrame.defenses.firstOrNull { it.kind == 0 }
        assertNotNull("Turret should be deployed", turret)
        assertTrue("Turret must stay on player's side of locked door (got z=${turret!!.z})", turret.z > -7.65f)

        val trap = engine.currentRenderFrame.hazards.firstOrNull { it.kind == 3 }
        assertNotNull("Electric trap should be deployed", trap)
        assertTrue("Electric trap must stay on player's side of locked door (got z=${trap!!.z})", trap.z > -7.65f)
    }

    @Test
    fun allBarricadesFull_updatesAfterFortifyingEveryBarrier() {
        val engine = SimulationEngine(audio = null)
        val saved = listOf(
            com.example.data.SavedRunSummary(
                slotId = 1,
                wave = 1,
                credits = 2000,
                hp = 100,
                maxHp = 100,
                primaryWeaponName = "MK-18 CARBINE",
                timestampLabel = "12/29 21:45",
                score = 3000
            )
        )
        engine.hydratePersistent(engine.uiState.value.settings, engine.uiState.value.careerStats, saved)
        engine.loadSavedGame(1, "mk18", "m870", 2, 1, DifficultyLevel.OPERATIVE)

        assertFalse("Fresh run should have repairable/buildable barricades", engine.uiState.value.allBarricadesFull)
        repeat(3) { engine.buyDefenseItem(com.example.data.DefenseItemType.REINFORCED_BARRICADE) }
        assertTrue("allBarricadesFull must be true once all 3 barricades reach max HP", engine.uiState.value.allBarricadesFull)
    }
    // --- Helpers for the fix-verification tests below (yaw stays 0 unless aimed) ---

    private fun savedEngine(wave: Int, credits: Int, difficulty: DifficultyLevel): SimulationEngine {
        val engine = SimulationEngine(audio = null)
        val saved = listOf(
            SavedRunSummary(
                slotId = 1,
                wave = wave,
                credits = credits,
                hp = 100,
                maxHp = 100,
                primaryWeaponName = "MK-18 CARBINE",
                timestampLabel = "test",
                score = 0
            )
        )
        engine.hydratePersistent(engine.uiState.value.settings, engine.uiState.value.careerStats, saved)
        engine.loadSavedGame(1, "mk18", "m870", 2, 1, difficulty)
        return engine
    }

    /** Drives the player (yaw = 0) to a world waypoint at fixed timestep. */
    private fun moveTo(engine: SimulationEngine, targetX: Float, targetZ: Float, maxSteps: Int = 3000) {
        var steps = 0
        while (steps < maxSteps) {
            val f = engine.currentRenderFrame
            val dx = targetX - f.camX
            val dz = targetZ - f.camZ
            if (kotlin.math.hypot(dx.toDouble(), dz.toDouble()) < 0.6) break
            // With yaw = 0, move input (x, z) maps 1:1 to world (x, z) velocity.
            engine.setMoveInput(dx.coerceIn(-1f, 1f), dz.coerceIn(-1f, 1f))
            engine.step(SimulationEngine.FIXED_DT)
            steps++
        }
        engine.setMoveInput(0f, 0f)
        repeat(3) { engine.step(SimulationEngine.FIXED_DT) }
    }

    private fun interactAt(engine: SimulationEngine) {
        repeat(2) { engine.step(SimulationEngine.FIXED_DT) }
        engine.triggerInteract()
        repeat(2) { engine.step(SimulationEngine.FIXED_DT) }
    }

    @Test
    fun playerPassesActiveBarricadesWhileEnemiesStillSiegeThem() {
        // Enemy-only collider contract at the map level
        val map = FacilityMap()
        assertTrue(
            "Enemy siege obstacle list must include active barricades",
            map.activeSolidObstacles(includeBarricades = true).any { it.tag == "barricade" }
        )
        assertTrue(
            "Player obstacle list must exclude barricades (enemy-only colliders)",
            map.activeSolidObstacles(includeBarricades = false).none { it.tag == "barricade" }
        )

        val engine = savedEngine(wave = 1, credits = 2000, difficulty = DifficultyLevel.RECRUIT)
        assertEquals("Armory + Medical barricades start active", 2, engine.uiState.value.barricadeCount)

        // Walk straight through the ACTIVE Armory barricade doorway (x = -10, z = 0)
        moveTo(engine, -14f, 0f)
        assertTrue(
            "Player must pass through the active barricade into the Armory (camX=${engine.currentRenderFrame.camX})",
            engine.currentRenderFrame.camX < -10.6f
        )

        // Enemies spawned outside the Armory must still stop and damage the barricade
        // instead of walking through it: watch its rendered HP fraction drop while kiting.
        fun armoryBarricadeHp(): Float? =
            engine.currentRenderFrame.barricades.firstOrNull { kotlin.math.abs(it.box.centerX - (-10f)) < 0.01f }?.hpFraction

        var sieged = false
        var steps = 0
        while (steps < 2400 && !sieged) {
            val f = engine.currentRenderFrame
            val nearest = f.enemies.minByOrNull { kotlin.math.hypot((it.x - f.camX).toDouble(), (it.z - f.camZ).toDouble()) }
            if (nearest != null) {
                val dx = nearest.x - f.camX
                val dz = nearest.z - f.camZ
                val dist = kotlin.math.hypot(dx.toDouble(), dz.toDouble())
                if (dist < 2.5) {
                    engine.setMoveInput((-dx).coerceIn(-1f, 1f), (-dz).coerceIn(-1f, 1f))
                } else {
                    engine.setMoveInput(0f, 0f)
                }
            }
            engine.step(SimulationEngine.FIXED_DT)
            val hp = armoryBarricadeHp()
            if (hp != null && hp < 0.999f) sieged = true
            steps++
        }
        assertTrue("Enemies must siege (damage) the active Armory barricade", sieged)
    }

    @Test
    fun pauseMenuCheckpointSaveAndReload_restoresWingAndLoadoutProgress() {
        val engine = savedEngine(wave = 1, credits = 8000, difficulty = DifficultyLevel.OPERATIVE)
        var captured: CheckpointSnapshot? = null
        engine.onSaveRequested = { _, snap -> captured = snap }

        // Open the Extraction Airlock blast door (900 CR)
        moveTo(engine, 12f, 0f)
        moveTo(engine, 16f, 6.2f)
        interactAt(engine)
        assertTrue(
            "Airlock door should be open after purchase",
            engine.uiState.value.minimapDoors.any { it.isOpen && kotlin.math.abs((it.minX + it.maxX) * 0.5f - 16f) < 0.01f }
        )

        // Complete Power Relay A inside the Armory (also opens Containment Lab for free)
        moveTo(engine, 12f, 0f)
        moveTo(engine, 0f, 0f)
        moveTo(engine, -10f, 0f)
        moveTo(engine, -16f, -1f)
        interactAt(engine)
        assertEquals(1, engine.uiState.value.objective.completed)

        // Fortify the (initially 0 HP) Reactor barricade + loadout upgrades
        engine.buyDefenseItem(com.example.data.DefenseItemType.REINFORCED_BARRICADE)
        engine.upgradeWeapon("mk18")
        engine.buyGlobalDamageUpgrade()
        engine.buyDefenseItem(com.example.data.DefenseItemType.CRYO_EMP_CHARGE)
        engine.setFiring(true)
        repeat(30) { engine.step(SimulationEngine.FIXED_DT) }
        engine.setFiring(false)

        // Pause-menu save must actually work and checkpoint the CURRENT wave
        engine.pauseGame()
        assertEquals(AppScreen.PAUSE_MENU, engine.uiState.value.screen)
        engine.saveCheckpointNow(2)
        assertNotNull("Pause-menu save must emit a checkpoint snapshot", captured)
        val snap = captured!!
        assertEquals(1, snap.wave)
        assertTrue("door_airlock" in snap.openDoorIds)
        assertTrue("obj_relay_a" in snap.completedObjectiveIds)
        // Fortified to full 1500 on purchase; allow small siege damage before the save lands
        assertTrue(
            "Reactor barricade must be fortified in snapshot (hp=${snap.barricadeHp["bar_reactor"]})",
            (snap.barricadeHp["bar_reactor"] ?: 0f) > 1000f
        )
        assertEquals(2, snap.primaryWeapon.level)
        assertTrue("Ammo spent before saving must be captured (mag=${snap.primaryWeapon.ammoInMag})", snap.primaryWeapon.ammoInMag < 30)
        assertEquals(3, snap.grenades)
        assertEquals(2, snap.damageUpgradeLevel)

        // Reload the captured snapshot into a fresh engine and verify restoration
        val engine2 = SimulationEngine(audio = null)
        engine2.hydratePersistent(
            engine2.uiState.value.settings,
            engine2.uiState.value.careerStats,
            listOf(SavedRunSummary(2, snap.wave, snap.credits, snap.hp, snap.maxHp, "MK-18 CARBINE", "test", 0))
        )
        engine2.loadSavedGame(
            slotId = 2,
            primaryId = snap.primaryWeapon.defId,
            secondaryId = snap.secondaryWeapon?.defId,
            medkits = snap.medkits,
            traps = snap.traps,
            kills = snap.kills,
            difficulty = snap.difficulty,
            grenades = snap.grenades,
            primaryLevel = snap.primaryWeapon.level,
            primaryAmmoInMag = snap.primaryWeapon.ammoInMag,
            primaryReserveAmmo = snap.primaryWeapon.reserveAmmo,
            secondaryLevel = snap.secondaryWeapon?.level ?: 1,
            secondaryAmmoInMag = snap.secondaryWeapon?.ammoInMag ?: -1,
            secondaryReserveAmmo = snap.secondaryWeapon?.reserveAmmo ?: -1,
            ownedWeaponsSaved = snap.ownedWeapons,
            openDoorIds = snap.openDoorIds,
            completedObjectiveIds = snap.completedObjectiveIds,
            barricadeHp = snap.barricadeHp,
            damageUpgradeLevelSaved = snap.damageUpgradeLevel,
            reloadUpgradeLevelSaved = snap.reloadUpgradeLevel,
            medicalPurchasesSaved = snap.medicalPurchases,
            shieldSaved = snap.shield,
            activeSlotIndexSaved = snap.activeSlotIndex
        )
        val restored = engine2.uiState.value
        assertEquals(1, restored.wave)
        assertEquals(2, restored.primaryWeapon.level)
        assertEquals(snap.primaryWeapon.ammoInMag, restored.primaryWeapon.ammoInMag)
        assertEquals(3, restored.grenadeCount)
        assertEquals(2, restored.damageUpgradeLevel)
        assertEquals(1, restored.objective.completed)
        assertTrue(
            "Airlock door open-state must survive reload",
            restored.minimapDoors.any { it.isOpen && kotlin.math.abs((it.minX + it.maxX) * 0.5f - 16f) < 0.01f }
        )
        assertTrue(
            "Reactor barricade must restore snapshot HP after reload",
            engine2.currentRenderFrame.barricades.any {
                kotlin.math.abs(it.box.centerX - (-4f)) < 0.01f &&
                    kotlin.math.abs(it.box.centerZ - 8f) < 0.01f &&
                    kotlin.math.abs(it.hpFraction - (snap.barricadeHp["bar_reactor"] ?: 1500f) / 1500f) < 0.001f
            }
        )
    }

    @Test
    fun fixedTimestep_parityAcrossFrameDtsAndHitchClamp() {
        fun driven(frameDt: Float, calls: Int): SimulationEngine {
            val engine = SimulationEngine(audio = null)
            engine.startNewGame()
            engine.setMoveInput(0f, -1f)
            repeat(calls) { engine.step(frameDt) }
            return engine
        }

        // Same 1.0s of gameplay sliced at 120 Hz / 60 Hz / 30 Hz -> identical simulation
        val at120Hz = driven(SimulationEngine.FIXED_DT / 2f, 120)
        val at60Hz = driven(SimulationEngine.FIXED_DT, 60)
        val at30Hz = driven(SimulationEngine.FIXED_DT * 2f, 30)

        assertEquals(at60Hz.currentRenderFrame.simTime, at120Hz.currentRenderFrame.simTime, 0.001f)
        assertEquals(at60Hz.currentRenderFrame.simTime, at30Hz.currentRenderFrame.simTime, 0.001f)
        assertTrue("Fixed-step sim time should be ~1s (was ${at60Hz.currentRenderFrame.simTime})", at60Hz.currentRenderFrame.simTime > 0.99f)
        assertEquals(at60Hz.currentRenderFrame.camZ, at120Hz.currentRenderFrame.camZ, 0.01f)
        assertEquals(at60Hz.currentRenderFrame.camZ, at30Hz.currentRenderFrame.camZ, 0.01f)
        assertEquals(at60Hz.currentRenderFrame.camX, at120Hz.currentRenderFrame.camX, 0.01f)
        assertEquals(at60Hz.currentRenderFrame.camX, at30Hz.currentRenderFrame.camX, 0.01f)

        // A huge hitch delta is clamped: at most MAX_SUBSTEPS fixed steps run in one frame
        val hitched = SimulationEngine(audio = null)
        hitched.startNewGame()
        hitched.step(10f)
        val expectedMax = SimulationEngine.MAX_SUBSTEPS * SimulationEngine.FIXED_DT
        assertTrue(
            "Hitch clamp: simTime ${hitched.currentRenderFrame.simTime} must not exceed $expectedMax",
            hitched.currentRenderFrame.simTime <= expectedMax + 0.001f
        )
        assertTrue("Hitch clamp should still run the capped substeps", hitched.currentRenderFrame.simTime > 0.08f)
    }

    @Test
    fun deferredExtractionAmbush_preservesBossBountyWhenThirdObjectiveCompletesMidBossFight() {
        val engine = savedEngine(wave = 5, credits = 10000, difficulty = DifficultyLevel.RECRUIT)
        assertEquals("Wave 5 must spawn THE BRUTE", BossType.THE_BRUTE, engine.uiState.value.activeBoss?.type)

        // Objective 1: Power Relay A (Armory) — also opens the Containment Lab door
        moveTo(engine, -10f, 0f)
        moveTo(engine, -16f, -1f)
        interactAt(engine)
        assertEquals(1, engine.uiState.value.objective.completed)
        assertEquals(BossType.THE_BRUTE, engine.uiState.value.activeBoss?.type)

        // Objective 2: Purge Lab Containment (inside the now-open lab)
        moveTo(engine, -10f, 0f)
        moveTo(engine, 0f, -6f)
        moveTo(engine, 2.5f, -14f)
        moveTo(engine, 0f, -17.5f)
        interactAt(engine)
        assertEquals(2, engine.uiState.value.objective.completed)
        assertEquals(BossType.THE_BRUTE, engine.uiState.value.activeBoss?.type)

        // Objective 3: Seal Extraction Airlock — completes while THE BRUTE lives.
        // Open the airlock blast door first so the seal node is reachable.
        moveTo(engine, 2.5f, -14f)
        moveTo(engine, 0f, -6f)
        moveTo(engine, 0f, 0f)
        moveTo(engine, 12f, 0f)
        moveTo(engine, 16f, 6f)
        interactAt(engine)
        moveTo(engine, 16.5f, 16.5f)
        interactAt(engine)

        val afterThird = engine.uiState.value
        assertEquals(3, afterThird.objective.completed)
        assertEquals(
            "Ambush must be DEFERRED: active boss must not be silently replaced",
            BossType.THE_BRUTE,
            afterThird.activeBoss?.type
        )
        assertFalse("Extraction ambush must not be active while the wave boss lives", afterThird.isExtractionAmbush)
        val creditsBeforeBossKill = afterThird.credits

        // Fight THE BRUTE at range (RECRUIT: 675 HP, BRUTE bounty 1500 x 0.9 = 1350 CR)
        engine.setFiring(true)
        var ambushTriggered = false
        var steps = 0
        while (steps < 3600 && !ambushTriggered) {
            val f = engine.currentRenderFrame
            val boss = f.boss
            if (boss != null && boss.type == BossType.THE_OVERLORD) {
                ambushTriggered = true
                break
            }
            if (boss != null) {
                val dx = (boss.x - f.camX).toDouble()
                val dz = (boss.z - f.camZ).toDouble()
                val dist = kotlin.math.hypot(dx, dz)
                val targetYaw = kotlin.math.atan2(dx, -dz)
                var delta = targetYaw - f.yaw.toDouble()
                while (delta > kotlin.math.PI) delta -= 2 * kotlin.math.PI
                while (delta < -kotlin.math.PI) delta += 2 * kotlin.math.PI
                engine.addLookDelta((delta / 1.05).toFloat(), 0f)
                engine.setMoveInput(0f, if (dist < 4.0) 1f else 0f) // backpedal to stay out of slam range
            }
            engine.step(SimulationEngine.FIXED_DT)
            steps++
        }
        engine.setFiring(false)
        engine.setMoveInput(0f, 0f)
        // Let the UI snapshot settle past the ambush trigger step before asserting on it
        repeat(3) { engine.step(SimulationEngine.FIXED_DT) }

        assertTrue("Defeating THE BRUTE must now trigger the deferred ambush", ambushTriggered)
        val afterKill = engine.uiState.value
        assertTrue(afterKill.isExtractionAmbush)
        assertEquals(
            "Ambush boss in UI snapshot (isAmbush=${afterKill.isExtractionAmbush}, frameBoss=${engine.currentRenderFrame.boss?.type})",
            BossType.THE_OVERLORD,
            afterKill.activeBoss?.type
        )
        assertTrue(
            "Boss bounty must be banked before the ambush (before=$creditsBeforeBossKill now=${afterKill.credits})",
            afterKill.credits >= creditsBeforeBossKill + 1350
        )
    }

    @Test
    fun propColliders_clearAllFacilityPoints_andReachable() {
        val map = FacilityMap()
        val colliders = map.propColliders()
        assertTrue("expected specimen tank + console colliders", colliders.size >= 8)

        fun insideAnyProp(x: Float, z: Float): Boolean = colliders.any { c ->
            x >= c.minX && x <= c.maxX && z >= c.minZ && z <= c.maxZ
        }
        val namedPoints = linkedMapOf(
            "playerSpawn" to (0f to 0f),
            "relay_a" to (-16f to -1f),
            "coolant" to (0f to -17.5f),
            "seal" to (16.5f to 16.5f),
            "resupply_atrium" to (7.2f to -5.8f),
            "resupply_armory" to (-20f to 4.5f),
            "resupply_med" to (19.5f to -4.5f)
        )
        for ((name, point) in namedPoints) {
            val (x, z) = point
            assertFalse("$name inside a prop collider", insideAnyProp(x, z))
        }
        for (sp in map.spawnPoints) {
            assertFalse("spawn $sp inside a prop collider", insideAnyProp(sp.x, sp.z))
        }

        // Navigation: every spawn point, objective and resupply station must be
        // reachable from player spawn with doors open and all props solid.
        val grid = NavigationGrid()
        for (door in map.doors) door.isOpen = true
        val solids = map.activeSolidObstacles(includeBarricades = false)
        grid.updateFlowField(0f, 0f, solids, doorStateHash = 1)
        for ((name, point) in namedPoints) {
            val (x, z) = point
            assertTrue("$name unreachable from player spawn", grid.isReachable(x, z))
        }
        for (sp in map.spawnPoints) {
            assertTrue("spawn $sp unreachable from player spawn", grid.isReachable(sp.x, sp.z))
        }
        // The new colliders themselves must block flow (not decorative data)
        val tankCentre = colliders.first()
        assertFalse("tank collider cell should be blocked", grid.isReachable((tankCentre.minX + tankCentre.maxX) / 2f, (tankCentre.minZ + tankCentre.maxZ) / 2f))
    }

    @Test
    fun haptics_defaultsOn_andHeadlessEngineRunsClean() {
        assertTrue("haptics must default on", GameSettings().hapticsEnabled)

        val calls = mutableListOf<Int>()
        val engine = SimulationEngine(audio = null)
        engine.hapticFeedback = { calls.add(it) }
        engine.startNewGame()
        engine.setFiring(true)
        repeat(20) { engine.step(0.05f) } // ~1s of sustained fire
        engine.setFiring(false)
        // Default hapticsEnabled=true: fire -> rate-limited HAPTIC_FIRE callback, no crash headless
        assertTrue("expected haptic callback(s) on fire", calls.isNotEmpty())
        assertTrue("fire haptic kind", calls.all { it == SimulationEngine.HAPTIC_FIRE })

        // Disabled setting silences the callback entirely
        engine.updateSettings(engine.uiState.value.settings.copy(hapticsEnabled = false))
        calls.clear()
        engine.setFiring(true)
        repeat(10) { engine.step(0.05f) }
        engine.setFiring(false)
        assertTrue("haptics disabled must emit nothing", calls.isEmpty())
    }

    @Test
    fun holdToFire_firesContinuouslyAtWeaponRateUntilReleased() {
        val engine = SimulationEngine(audio = null)
        engine.updateSettings(GameSettings(difficulty = DifficultyLevel.RECRUIT))
        engine.startNewGame()
        // Default primary is the MK-18 carbine (650 RPM, 30-round magazine)
        assertEquals("mk18", engine.uiState.value.primaryWeapon.defId)
        assertEquals(30, engine.uiState.value.primaryWeapon.ammoInMag)

        engine.setFiring(true)
        var steps = 0
        // ~0.5s of hold: multiple rounds, but paced by RPM (not an instant mag dump).
        // 650 RPM = one shot per ~5.5 fixed steps -> ~5 shots in 30 steps.
        repeat(30) {
            engine.step(SimulationEngine.FIXED_DT)
            steps++
        }
        val ammoAfterShortHold = engine.uiState.value.primaryWeapon.ammoInMag
        assertTrue("hold must fire repeatedly (ammo=$ammoAfterShortHold)", ammoAfterShortHold <= 26)
        assertTrue("hold must be paced by weapon RPM, not instant (ammo=$ammoAfterShortHold)", ammoAfterShortHold >= 24)

        // Keep holding: the magazine must empty near 650 RPM pacing (~175 steps total).
        while (engine.uiState.value.primaryWeapon.ammoInMag > 0 && steps < 600) {
            engine.step(SimulationEngine.FIXED_DT)
            steps++
        }
        assertEquals("magazine must empty under sustained hold", 0, engine.uiState.value.primaryWeapon.ammoInMag)
        assertTrue("mag should empty near 650 RPM pacing (steps=$steps is too fast)", steps >= 120)
        assertTrue("mag should empty near 650 RPM pacing (steps=$steps is too slow)", steps <= 260)

        // Still holding: auto-reload must complete and firing resume without re-pressing.
        var resumed = false
        var guard = 0
        while (!resumed && guard < 300) {
            engine.step(SimulationEngine.FIXED_DT)
            guard++
            val ammo = engine.uiState.value.primaryWeapon.ammoInMag
            if (ammo in 1 until 30) resumed = true
        }
        assertTrue("hold must resume firing after auto-reload", resumed)

        // Release: the gun must stop immediately and stay stopped.
        engine.setFiring(false)
        val ammoAtRelease = engine.uiState.value.primaryWeapon.ammoInMag
        repeat(120) { engine.step(SimulationEngine.FIXED_DT) }
        assertEquals("released trigger must not fire", ammoAtRelease, engine.uiState.value.primaryWeapon.ammoInMag)
    }

    @Test
    fun moveInput_diagonalClampedNoFasterThanStraight() {
        fun drivenDistance(inputX: Float, inputZ: Float, steps: Int = 30): Double {
            val engine = SimulationEngine(audio = null)
            engine.updateSettings(GameSettings(difficulty = DifficultyLevel.RECRUIT))
            engine.startNewGame()
            val startFrame = engine.currentRenderFrame // player spawns at (0, 2.5)
            engine.setMoveInput(inputX, inputZ)
            repeat(steps) { engine.step(SimulationEngine.FIXED_DT) }
            val f = engine.currentRenderFrame
            return kotlin.math.hypot(
                (f.camX - startFrame.camX).toDouble(),
                (f.camZ - startFrame.camZ).toDouble()
            )
        }
        val straight = drivenDistance(0f, -1f)
        val diagonal = drivenDistance(1f, -1f) // raw magnitude sqrt(2) — must clamp to 1
        assertTrue("straight movement should cover ground (d=$straight)", straight > 1.0)
        assertTrue("diagonal ($diagonal) must not exceed straight ($straight) by >5%", diagonal <= straight * 1.05)
        assertTrue("diagonal ($diagonal) should be comparable to straight ($straight)", diagonal >= straight * 0.9)
    }

    @Test
    fun moveInput_deadzoneSuppressesDriftButAllowsIntentionalMove() {
        val engine = SimulationEngine(audio = null)
        engine.updateSettings(GameSettings(difficulty = DifficultyLevel.RECRUIT))
        engine.startNewGame()
        val spawn = engine.currentRenderFrame
        // Sub-deadzone stick noise (magnitude ~0.071 < 0.08) must not move the player
        engine.setMoveInput(0.05f, -0.05f)
        repeat(60) { engine.step(SimulationEngine.FIXED_DT) }
        val idle = engine.currentRenderFrame
        assertTrue(
            "deadzone input must not drift (camX=${idle.camX}, camZ=${idle.camZ})",
            kotlin.math.abs(idle.camX - spawn.camX) < 0.001f && kotlin.math.abs(idle.camZ - spawn.camZ) < 0.001f
        )
        // Clearly intentional input still moves at proportional speed
        engine.setMoveInput(0.5f, 0f)
        repeat(60) { engine.step(SimulationEngine.FIXED_DT) }
        assertTrue(
            "above-deadzone input must move (camX=${engine.currentRenderFrame.camX})",
            engine.currentRenderFrame.camX - spawn.camX > 0.3f
        )
    }

    @Test
    fun moveInput_cameraRelativeDirectionSigns() {
        fun driven(inputX: Float, inputZ: Float, targetYawRad: Float = 0f, steps: Int = 30): Pair<Float, Float> {
            val engine = SimulationEngine(audio = null)
            engine.updateSettings(GameSettings(difficulty = DifficultyLevel.RECRUIT))
            engine.startNewGame()
            val spawn = engine.currentRenderFrame
            if (targetYawRad != 0f) {
                // addLookDelta scales by aimSensitivity — compensate so the yaw lands on target
                engine.addLookDelta(targetYawRad / engine.uiState.value.settings.aimSensitivity, 0f)
            }
            engine.setMoveInput(inputX, inputZ)
            repeat(steps) { engine.step(SimulationEngine.FIXED_DT) }
            val f = engine.currentRenderFrame
            return (f.camX - spawn.camX) to (f.camZ - spawn.camZ)
        }
        // yaw = 0: forward is -Z (north), right is +X (east); values are spawn-relative
        val (fwdX, fwdZ) = driven(0f, -1f)
        assertTrue("forward (0,-1) must go -Z (dz=$fwdZ)", fwdZ < -0.5f)
        assertTrue("forward must not strafe (dx=$fwdX)", kotlin.math.abs(fwdX) < 0.05f)
        val (rightX, rightZ) = driven(1f, 0f)
        assertTrue("strafe right (1,0) must go +X (dx=$rightX)", rightX > 0.5f)
        assertTrue("strafe right must not drift Z (dz=$rightZ)", kotlin.math.abs(rightZ) < 0.05f)
        val (backX, backZ) = driven(0f, 1f)
        assertTrue("backward (0,1) must go +Z (dz=$backZ)", backZ > 0.5f)
        val (leftX, leftZ) = driven(-1f, 0f)
        assertTrue("strafe left (-1,0) must go -X (dx=$leftX)", leftX < -0.5f)

        // yaw ~ +90deg (turned east): forward input must now travel +X dominantly
        val (rotX, rotZ) = driven(0f, -1f, targetYawRad = 1.5708f)
        assertTrue(
            "after +90deg yaw, forward must go +X (dx=$rotX, dz=$rotZ)",
            rotX > 0.5f && kotlin.math.abs(rotX) > kotlin.math.abs(rotZ)
        )
    }
}
