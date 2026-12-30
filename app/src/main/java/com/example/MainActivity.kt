package com.example

import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.core.AudioEngine
import com.example.data.AppScreen
import com.example.data.ControlMode
import com.example.data.ResolutionPreset
import com.example.data.SaveRepository
import com.example.engine.GlGameRenderer
import com.example.simulation.SimulationEngine
import com.example.ui.screens.ControlsScreen
import com.example.ui.screens.DefenseShopScreen
import com.example.ui.screens.GameOverScreen
import com.example.ui.screens.GameplayHudScreen
import com.example.ui.screens.InventoryBackpackScreen
import com.example.ui.screens.LoadGameScreen
import com.example.ui.screens.MainMenuScreen
import com.example.ui.screens.MedicalShopScreen
import com.example.ui.screens.PauseMenuScreen
import com.example.ui.screens.PreparationShopScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StatisticsScreen
import com.example.ui.screens.WeaponArmoryScreen
import com.example.ui.screens.WaveTransitionScreen
import com.example.ui.theme.BgDark
import com.example.ui.theme.ZombieSiegeTheme
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private lateinit var audioEngine: AudioEngine
    private lateinit var simulation: SimulationEngine
    private lateinit var saveRepo: SaveRepository
    private lateinit var glView: GLSurfaceView

    private val rendererErrorState = mutableStateOf<String?>(null)

    private val pressedKeys = mutableSetOf<Int>()
    private var lastAppliedResolution: ResolutionPreset = ResolutionPreset.NATIVE_1080
    private var settingsModifiedByUser = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.post { hideSystemBars() }

        audioEngine = AudioEngine()
        saveRepo = SaveRepository(applicationContext)
        simulation = SimulationEngine(audio = audioEngine)
        simulation.hapticFeedback = { kind -> performHaptic(kind) }

        simulation.onRunFinished = { stats, barrelKillsRun, difficulty ->
            lifecycleScope.launch {
                val (updatedCareer, newMedals) = saveRepo.recordRunEnd(stats, barrelKillsRun, difficulty)
                simulation.applyNewMedals(updatedCareer, newMedals)
            }
        }

        simulation.onSaveRequested = { slotId, snapshot ->
            lifecycleScope.launch {
                val ts = SimpleDateFormat("MM/dd HH:mm", Locale.US).format(Date())
                saveRepo.saveRunCheckpoint(slotId, snapshot, ts)
                val allSaves = saveRepo.loadAllSavedRuns()
                simulation.hydratePersistent(
                    simulation.uiState.value.settings,
                    simulation.uiState.value.careerStats,
                    allSaves
                )
            }
        }

        lifecycleScope.launch {
            val s = saveRepo.loadSettings()
            val c = saveRepo.loadCareerStats()
            val savedList = saveRepo.loadAllSavedRuns()
            val effectiveSettings = if (settingsModifiedByUser) simulation.uiState.value.settings else s
            simulation.hydratePersistent(effectiveSettings, c, savedList)
            applyResolutionPreset(effectiveSettings.resolutionPreset)
            audioEngine.startAmbience()
        }

        glView = GLSurfaceView(this).apply {
            setEGLContextClientVersion(2)
            preserveEGLContextOnPause = true
            setZOrderMediaOverlay(false)
            setRenderer(
                GlGameRenderer(simulation) { message ->
                    // Invoked on the GL thread; hop to the UI thread before touching Compose state
                    runOnUiThread { rendererErrorState.value = message.takeIf { it.isNotBlank() } }
                }
            )
            renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
        }

        setContent {
            ZombieSiegeTheme {
                ZombieSiegeRoot(
                    glView = glView,
                    simulation = simulation,
                    rendererError = rendererErrorState.value,
                    onSaveSettings = { newSettings ->
                        settingsModifiedByUser = true
                        simulation.updateSettings(newSettings)
                        applyResolutionPreset(newSettings.resolutionPreset)
                        lifecycleScope.launch { saveRepo.saveSettings(newSettings) }
                    },
                    onPreviewAudio = { sfxVol, musicVol ->
                        audioEngine.sfxVolume = sfxVol
                        audioEngine.musicVolume = musicVol
                    },
                    onTestSfx = { sfxVol ->
                        audioEngine.playShot(heavy = false, arc = true, volumeOverride = sfxVol)
                    },
                    onLoadCheckpoint = { slotId ->
                        lifecycleScope.launch {
                            val data = saveRepo.loadCheckpointData(slotId) ?: return@launch
                            simulation.loadSavedGame(
                                slotId = slotId,
                                primaryId = data.primaryId,
                                secondaryId = data.secondaryId,
                                medkits = data.medkits,
                                traps = data.traps,
                                kills = data.kills,
                                difficulty = data.difficulty,
                                grenades = data.grenades,
                                primaryLevel = data.primaryLevel,
                                primaryAmmoInMag = data.primaryAmmoInMag,
                                primaryReserveAmmo = data.primaryReserveAmmo,
                                secondaryLevel = data.secondaryLevel,
                                secondaryAmmoInMag = data.secondaryAmmoInMag,
                                secondaryReserveAmmo = data.secondaryReserveAmmo,
                                ownedWeaponsSaved = data.ownedWeapons,
                                openDoorIds = data.openDoorIds,
                                completedObjectiveIds = data.completedObjectiveIds,
                                barricadeHp = data.barricadeHp,
                                damageUpgradeLevelSaved = data.damageUpgradeLevel,
                                reloadUpgradeLevelSaved = data.reloadUpgradeLevel,
                                medicalPurchasesSaved = data.medicalPurchases,
                                shieldSaved = data.shield,
                                activeSlotIndexSaved = data.activeSlotIndex,
                                pendingAmbushSaved = data.pendingExtractionAmbush,
                                ambushActiveSaved = data.extractionAmbushActive
                            )
                        }
                    },
                    onDeleteSlot = { slotId ->
                        lifecycleScope.launch {
                            val remaining = saveRepo.deleteSaveSlot(slotId)
                            simulation.hydratePersistent(
                                simulation.uiState.value.settings,
                                simulation.uiState.value.careerStats,
                                remaining
                            )
                        }
                    },
                    onExitApp = { finish() },
                    onPauseGame = {
                        pressedKeys.clear()
                        simulation.pauseGame()
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        if (::audioEngine.isInitialized) audioEngine.isAppForeground = true
        if (::glView.isInitialized) glView.onResume()
    }

    override fun onPause() {
        pressedKeys.clear()
        if (::audioEngine.isInitialized) audioEngine.isAppForeground = false
        // Hard-pause active gameplay when app loses focus
        if (::simulation.isInitialized) {
            simulation.setMoveInput(0f, 0f)
            simulation.setFiring(false)
            simulation.setSprinting(false)
            simulation.pauseGame()
        }
        if (::glView.isInitialized) glView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        if (::audioEngine.isInitialized) audioEngine.release()
        super.onDestroy()
    }

    // Hardware keyboard support for desktop/emulator KB+M
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (!::simulation.isInitialized) return super.onKeyDown(keyCode, event)
        val isFirstPress = (event?.repeatCount ?: 0) == 0
        val currentScreen = simulation.uiState.value.screen

        if (keyCode == KeyEvent.KEYCODE_ESCAPE || keyCode == KeyEvent.KEYCODE_P) {
            if (isFirstPress) {
                if (currentScreen == AppScreen.GAMEPLAY) {
                    pressedKeys.clear()
                    simulation.pauseGame()
                } else if (currentScreen == AppScreen.PAUSE_MENU) {
                    simulation.resumeGame()
                }
            }
            return true
        }

        if (currentScreen != AppScreen.GAMEPLAY) return super.onKeyDown(keyCode, event)

        pressedKeys.add(keyCode)
        syncMoveFromKeys()
        return when (keyCode) {
            KeyEvent.KEYCODE_1 -> { if (isFirstPress) simulation.selectWeaponSlot(0); true }
            KeyEvent.KEYCODE_2 -> { if (isFirstPress) simulation.selectWeaponSlot(1); true }
            KeyEvent.KEYCODE_G, KeyEvent.KEYCODE_3 -> { if (isFirstPress) simulation.triggerThrowGrenade(); true }
            KeyEvent.KEYCODE_V -> { if (isFirstPress) simulation.triggerMeleeShove(); true }
            KeyEvent.KEYCODE_X -> { if (isFirstPress) simulation.triggerDash(); true }
            KeyEvent.KEYCODE_R -> { if (isFirstPress) simulation.triggerReload(); true }
            KeyEvent.KEYCODE_Q -> { if (isFirstPress) simulation.triggerSwapWeapon(); true }
            KeyEvent.KEYCODE_E -> { if (isFirstPress) simulation.triggerInteract(); true }
            KeyEvent.KEYCODE_4 -> { if (isFirstPress) simulation.triggerUseMedkit(); true }
            KeyEvent.KEYCODE_5 -> { if (isFirstPress) simulation.triggerDeployTrap(); true }
            KeyEvent.KEYCODE_C, KeyEvent.KEYCODE_Z -> { if (isFirstPress) simulation.toggleAds(); true }
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_F -> { simulation.setFiring(true); true }
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> { simulation.setSprinting(true); true }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (!::simulation.isInitialized) return super.onKeyUp(keyCode, event)
        pressedKeys.remove(keyCode)
        if (simulation.uiState.value.screen == AppScreen.GAMEPLAY) {
            syncMoveFromKeys()
        }
        return when (keyCode) {
            KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_F -> { simulation.setFiring(false); true }
            KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT -> { simulation.setSprinting(false); true }
            else -> super.onKeyUp(keyCode, event)
        }
    }

    private fun syncMoveFromKeys() {
        var mx = 0f
        var mz = 0f
        if (KeyEvent.KEYCODE_A in pressedKeys || KeyEvent.KEYCODE_DPAD_LEFT in pressedKeys) mx -= 1f
        if (KeyEvent.KEYCODE_D in pressedKeys || KeyEvent.KEYCODE_DPAD_RIGHT in pressedKeys) mx += 1f
        if (KeyEvent.KEYCODE_W in pressedKeys || KeyEvent.KEYCODE_DPAD_UP in pressedKeys) mz -= 1f
        if (KeyEvent.KEYCODE_S in pressedKeys || KeyEvent.KEYCODE_DPAD_DOWN in pressedKeys) mz += 1f
        simulation.setMoveInput(mx, mz)
    }

    private fun applyResolutionPreset(preset: ResolutionPreset) {
        if (!::glView.isInitialized || preset == lastAppliedResolution) return
        lastAppliedResolution = preset
        glView.post {
            val viewW = glView.width
            val viewH = glView.height
            val screenAspect = if (viewW > 0 && viewH > 0) {
                (viewW.toFloat() / viewH.toFloat()).coerceIn(1.2f, 2.6f)
            } else {
                val dm = resources.displayMetrics
                val maxD = maxOf(dm.widthPixels, dm.heightPixels).coerceAtLeast(1)
                val minD = minOf(dm.widthPixels, dm.heightPixels).coerceAtLeast(1)
                (maxD.toFloat() / minD.toFloat()).coerceIn(1.2f, 2.6f)
            }
            when (preset) {
                ResolutionPreset.NATIVE_1080 -> glView.holder.setSizeFromLayout()
                ResolutionPreset.BALANCED_900 -> {
                    val h = 900
                    val w = (h * screenAspect).toInt()
                    glView.holder.setFixedSize(w, h)
                }
                ResolutionPreset.PERF_720 -> {
                    val h = 720
                    val w = (h * screenAspect).toInt()
                    glView.holder.setFixedSize(w, h)
                }
            }
        }
    }

    /** Subtle, null-safe device haptics (engine already rate-limits + honours the setting). */
    private fun performHaptic(kind: Int) {
        val vibrator = getSystemService(Vibrator::class.java) ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val (durationMs, amplitude) = when (kind) {
                    SimulationEngine.HAPTIC_FIRE -> 12L to 70
                    SimulationEngine.HAPTIC_DAMAGE -> 35L to 180
                    SimulationEngine.HAPTIC_IMPACT -> 25L to 140
                    else -> 90L to 220 // HAPTIC_BOSS
                }
                vibrator.vibrate(VibrationEffect.createOneShot(durationMs, amplitude))
            } else {
                val ms = when (kind) {
                    SimulationEngine.HAPTIC_FIRE -> 12L
                    SimulationEngine.HAPTIC_DAMAGE -> 35L
                    SimulationEngine.HAPTIC_IMPACT -> 25L
                    else -> 90L
                }
                @Suppress("DEPRECATION")
                vibrator.vibrate(longArrayOf(0L, ms), -1)
            }
        } catch (_: Exception) {
            // No vibrator hardware / permission quirk: haptics are best-effort only
        }
    }

    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}

@Composable
private fun ZombieSiegeRoot(
    glView: GLSurfaceView,
    simulation: SimulationEngine,
    rendererError: String? = null,
    onSaveSettings: (com.example.data.GameSettings) -> Unit,
    onPreviewAudio: (Float, Float) -> Unit,
    onTestSfx: (Float) -> Unit,
    onLoadCheckpoint: (Int) -> Unit,
    onDeleteSlot: (Int) -> Unit,
    onExitApp: () -> Unit,
    onPauseGame: () -> Unit
) {
    val state by simulation.uiState.collectAsStateWithLifecycle()

    val showGlViewport = state.screen == AppScreen.GAMEPLAY || state.screen == AppScreen.PAUSE_MENU
    LaunchedEffect(showGlViewport, state.screen) {
        if (showGlViewport) {
            if (state.screen == AppScreen.GAMEPLAY) {
                glView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                glView.requestRender()
            } else {
                // Keep exact frozen frame visible behind Pause Menu without burning GPU cycles
                glView.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                glView.requestRender()
            }
        } else {
            glView.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(BgDark)) {
        // Mount the 3D GLSurfaceView only during active combat / pause so menu launch never stalls SurfaceSyncGroup
        if (showGlViewport) {
            AndroidView(
                factory = {
                    (glView.parent as? android.view.ViewGroup)?.removeView(glView)
                    glView
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Clean fallback notice if the GL program failed to compile/link (no silent black screen)
        if (rendererError != null) {
            Box(
                modifier = Modifier.fillMaxSize().background(BgDark.copy(alpha = 0.88f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "3D RENDERER UNAVAILABLE",
                        color = Color(0xFFFFB77D),
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Graphics initialization failed on this device.\n$rendererError",
                        color = Color(0xFFA0AEB8),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }
        }

        when (state.screen) {
            AppScreen.MAIN_MENU -> MainMenuScreen(
                state = state,
                onPlay = { simulation.startNewGame() },
                onLoadGame = { simulation.navigateTo(AppScreen.LOAD_GAME) },
                onArmory = { simulation.navigateTo(AppScreen.WEAPON_ARMORY) },
                onSettings = { simulation.navigateTo(AppScreen.SETTINGS) },
                onStats = { simulation.navigateTo(AppScreen.STATISTICS) },
                onSelectDifficulty = { diff ->
                    simulation.updateDifficulty(diff)
                    onSaveSettings(simulation.uiState.value.settings.copy(difficulty = diff))
                },
                onExit = onExitApp
            )

            AppScreen.GAMEPLAY -> GameplayHudScreen(
                state = state,
                onMove = { x, z -> simulation.setMoveInput(x, z) },
                onLookDelta = { dy, dp -> simulation.addLookDelta(dy, dp) },
                onFireChanged = { simulation.setFiring(it) },
                onAdsToggle = { simulation.toggleAds() },
                onSprintChanged = { simulation.setSprinting(it) },
                onReload = { simulation.triggerReload() },
                onSwap = { simulation.triggerSwapWeapon() },
                onSelectSlot = { simulation.selectWeaponSlot(it) },
                onDash = { simulation.triggerDash() },
                onMelee = { simulation.triggerMeleeShove() },
                onThrowGrenade = { simulation.triggerThrowGrenade() },
                onUseMedkit = { simulation.triggerUseMedkit() },
                onDeployTrap = { simulation.triggerDeployTrap() },
                onInteract = { simulation.triggerInteract() },
                onPause = onPauseGame,
                onToggleTouchHud = {
                    val latest = simulation.uiState.value.settings
                    val nextTouch = !latest.showTouchHud
                    val s = latest.copy(
                        showTouchHud = nextTouch,
                        controlMode = if (nextTouch) ControlMode.MOBILE_LANDSCAPE else ControlMode.DESKTOP_KBM
                    )
                    onSaveSettings(s)
                }
            )

            AppScreen.PAUSE_MENU -> PauseMenuScreen(
                state = state,
                onResume = { simulation.resumeGame() },
                onSaveCheckpoint = { slotId -> simulation.saveCheckpointNow(slotId) },
                onSettings = { simulation.navigateTo(AppScreen.SETTINGS) },
                onControls = { simulation.navigateTo(AppScreen.CONTROLS) },
                onRestart = { simulation.restartRun() },
                onMainMenu = { simulation.returnToMainMenu() }
            )

            AppScreen.WEAPON_ARMORY -> WeaponArmoryScreen(
                state = state,
                onBuyOrEquip = { id, toSec -> simulation.buyOrEquipWeapon(id, toSec) },
                onUpgrade = { id -> simulation.upgradeWeapon(id) },
                onOpenBackpack = { simulation.navigateTo(AppScreen.INVENTORY_BACKPACK) },
                onBack = { simulation.navigateBack() }
            )

            AppScreen.INVENTORY_BACKPACK -> InventoryBackpackScreen(
                state = state,
                onSwapSlots = { simulation.swapPrimarySecondarySlots() },
                onUnequipSecondary = { simulation.unequipSecondary() },
                onEquipWeapon = { id, toSec -> simulation.buyOrEquipWeapon(id, toSec) },
                onBack = { simulation.navigateBack() }
            )

            AppScreen.WAVE_TRANSITION -> WaveTransitionScreen(
                state = state,
                onOpenShop = { simulation.navigateTo(AppScreen.PREPARATION_SHOP) },
                onStartNextWave = { simulation.proceedToNextWave() }
            )

            AppScreen.PREPARATION_SHOP -> PreparationShopScreen(
                state = state,
                onOpenArmory = { simulation.navigateTo(AppScreen.WEAPON_ARMORY) },
                onOpenMedical = { simulation.navigateTo(AppScreen.MEDICAL_SHOP) },
                onOpenDefense = { simulation.navigateTo(AppScreen.DEFENSE_SHOP) },
                onRefillAmmo = { simulation.buyAmmoRefillAll() },
                onUpgradeDamage = { simulation.buyGlobalDamageUpgrade() },
                onUpgradeReload = { simulation.buyGlobalReloadUpgrade() },
                onReadyNextWave = { simulation.proceedToNextWave() },
                onBack = { simulation.navigateBack() }
            )

            AppScreen.MEDICAL_SHOP -> MedicalShopScreen(
                state = state,
                onBuy = { simulation.buyMedicalItem(it) },
                onBack = { simulation.navigateBack() }
            )

            AppScreen.DEFENSE_SHOP -> DefenseShopScreen(
                state = state,
                onBuy = { simulation.buyDefenseItem(it) },
                onBack = { simulation.navigateBack() }
            )

            AppScreen.GAME_OVER -> GameOverScreen(
                state = state,
                onRestart = { simulation.restartRun() },
                onMainMenu = { simulation.returnToMainMenu() }
            )

            AppScreen.SETTINGS -> SettingsScreen(
                state = state,
                onApply = onSaveSettings,
                onPreviewAudio = onPreviewAudio,
                onTestSfx = onTestSfx,
                onOpenControls = { simulation.navigateTo(AppScreen.CONTROLS) },
                onBack = { simulation.navigateBack() }
            )

            AppScreen.CONTROLS -> ControlsScreen(
                onBack = { simulation.navigateBack() }
            )

            AppScreen.STATISTICS -> StatisticsScreen(
                state = state,
                onBack = { simulation.navigateBack() }
            )

            AppScreen.LOAD_GAME -> LoadGameScreen(
                state = state,
                onLoadCheckpoint = onLoadCheckpoint,
                onDeleteSlot = onDeleteSlot,
                onStartFresh = { simulation.startNewGame() },
                onBack = { simulation.navigateBack() }
            )
        }
    }
}
