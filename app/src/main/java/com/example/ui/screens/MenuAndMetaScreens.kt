package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.foundation.clickable
import androidx.compose.material3.minimumInteractiveComponentSize
import com.example.data.AppScreen
import com.example.data.CareerMedal
import com.example.data.DifficultyLevel
import com.example.data.GameCatalog
import com.example.data.GameSettings
import com.example.data.GameUiSnapshot
import com.example.data.GraphicsQuality
import com.example.ui.components.CreditsChip
import com.example.ui.components.ScreenHeaderBar
import com.example.ui.components.StatusBadge
import com.example.ui.components.TacticalButton
import com.example.ui.components.TacticalButtonStyle
import com.example.ui.components.TacticalPanel
import com.example.ui.components.TacticalTabPill
import com.example.ui.theme.ArchivoFamily
import com.example.ui.theme.BgDark
import com.example.ui.theme.MonoLarge
import com.example.ui.theme.MonoMedium
import com.example.ui.theme.MonoSmall
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OnBgDark
import com.example.ui.theme.OutlineVariant
import com.example.ui.theme.Primary
import com.example.ui.theme.PrimaryContainer
import com.example.ui.theme.ScrimColor
import com.example.ui.theme.Secondary
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.SurfaceLow
import com.example.ui.theme.SurfaceLowest
import com.example.ui.theme.Tertiary

@Composable
fun MainMenuScreen(
    state: GameUiSnapshot,
    onPlay: () -> Unit,
    onLoadGame: () -> Unit,
    onArmory: () -> Unit,
    onSettings: () -> Unit,
    onStats: () -> Unit,
    onSelectDifficulty: (DifficultyLevel) -> Unit,
    onExit: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize().background(BgDark)) {
        Image(
            painter = painterResource(id = R.drawable.bg_main_menu),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to SurfaceLowest.copy(alpha = 0.94f),
                        0.55f to BgDark.copy(alpha = 0.80f),
                        1.0f to BgDark.copy(alpha = 0.38f)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top sector telemetry bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.sector_header),
                    style = MonoSmall,
                    color = MutedSteel
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusBadge("BEST WAVE: %02d".format(state.careerStats.bestWave), Secondary)
                    StatusBadge(stringResource(R.string.build_version), Tertiary)
                }
            }

            // Main content split: Hero left, Tactical command stack right
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1.15f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatusBadge(
                        text = stringResource(R.string.protocol_badge),
                        accentColor = Primary,
                        containerColor = PrimaryContainer.copy(alpha = 0.25f),
                        icon = Icons.Filled.Warning
                    )
                    Text(
                        text = "ZOMBIE SIEGE",
                        fontFamily = ArchivoFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 46.sp,
                        lineHeight = 48.sp,
                        letterSpacing = 2.5.sp,
                        color = OnBgDark
                    )
                    Text(
                        text = stringResource(R.string.main_menu_subtitle),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MutedSteel
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    // Difficulty selector strip (RECRUIT / OPERATIVE / NIGHTMARE)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DifficultyLevel.entries.forEach { diff ->
                            val selected = state.settings.difficulty == diff
                            val accent = Color(diff.accentHex)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (selected) accent.copy(alpha = 0.20f) else SurfaceLowest.copy(alpha = 0.80f))
                                    .border(1.dp, if (selected) accent else OutlineVariant.copy(alpha = 0.55f), RoundedCornerShape(3.dp))
                                    .clickable { onSelectDifficulty(diff) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = diff.label,
                                    style = MonoSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                    color = if (selected) accent else MutedSteel
                                )
                            }
                        }
                    }
                    Text(
                        text = state.settings.difficulty.hint,
                        style = MonoSmall.copy(fontSize = 9.sp),
                        color = Color(state.settings.difficulty.accentHex)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    TacticalButton(
                        text = stringResource(R.string.action_play),
                        onClick = onPlay,
                        style = TacticalButtonStyle.PRIMARY,
                        icon = Icons.Filled.PlayArrow,
                        badge = state.settings.difficulty.shortLabel,
                        tag = "main_play_button",
                        modifier = Modifier.width(240.dp)
                    )
                }

                // Right command list
                TacticalPanel(
                    modifier = Modifier.weight(0.85f),
                    containerColor = SurfaceLowest.copy(alpha = 0.88f),
                    padding = PaddingValues(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TacticalButton(
                            text = stringResource(R.string.action_load_game),
                            onClick = onLoadGame,
                            style = TacticalButtonStyle.GHOST,
                            icon = Icons.Filled.Save,
                            badge = if (state.savedRuns.isEmpty()) "EMPTY" else "${state.savedRuns.size}/3 SLOTS",
                            tag = "main_load_button",
                            modifier = Modifier.fillMaxWidth()
                        )
                        TacticalButton(
                            text = stringResource(R.string.action_armory),
                            onClick = onArmory,
                            style = TacticalButtonStyle.GHOST,
                            icon = Icons.Filled.VerifiedUser,
                            badge = "2 SLOTS",
                            tag = "main_armory_button",
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TacticalButton(
                                text = stringResource(R.string.action_settings),
                                onClick = onSettings,
                                style = TacticalButtonStyle.GHOST,
                                icon = Icons.Filled.Tune,
                                tag = "main_settings_button",
                                modifier = Modifier.weight(1f)
                            )
                            TacticalButton(
                                text = "STATS",
                                onClick = onStats,
                                style = TacticalButtonStyle.GHOST,
                                icon = Icons.Filled.Analytics,
                                tag = "main_stats_button",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        TacticalButton(
                            text = stringResource(R.string.action_exit),
                            onClick = onExit,
                            style = TacticalButtonStyle.GHOST,
                            icon = Icons.Filled.PowerSettingsNew,
                            tag = "main_exit_button",
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Bottom operator bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, tint = Tertiary, modifier = Modifier.size(16.dp))
                    Text(
                        text = "${stringResource(R.string.operator_footer)}  //  ${GameCatalog.getWeapon(state.primaryWeapon.defId).name}",
                        style = MonoSmall,
                        color = MutedSteel
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.Devices, contentDescription = null, tint = Secondary, modifier = Modifier.size(15.dp))
                    Text("ANDROID LANDSCAPE + KB/M READY", style = MonoSmall, color = MutedSteel)
                }
            }
        }
    }
}

@Composable
fun PauseMenuScreen(
    state: GameUiSnapshot,
    onResume: () -> Unit,
    onSaveCheckpoint: (Int) -> Unit,
    onSettings: () -> Unit,
    onControls: () -> Unit,
    onRestart: () -> Unit,
    onMainMenu: () -> Unit
) {
    BackHandler { onResume() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ScrimColor.copy(alpha = 0.78f))
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center
    ) {
        TacticalPanel(
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(0.92f),
            containerColor = SurfaceLow.copy(alpha = 0.96f),
            borderColor = Secondary.copy(alpha = 0.65f),
            padding = PaddingValues(18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatusBadge(
                    text = stringResource(R.string.pause_badge),
                    accentColor = Secondary,
                    icon = Icons.Filled.PauseCircle,
                    showDot = true
                )
                Text(
                    text = stringResource(R.string.pause_title),
                    style = MaterialTheme.typography.displayMedium,
                    color = OnBgDark
                )
                // Frozen snapshot strip
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(3.dp))
                        .background(SurfaceLowest)
                        .border(1.dp, OutlineVariant.copy(alpha = 0.55f), RoundedCornerShape(3.dp))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "WAVE %02d  //  %d HOSTILES  //  %,d CR  //  HP %d/%d".format(
                            state.wave, state.enemiesRemaining, state.credits, state.hp, state.maxHp
                        ),
                        style = MonoSmall,
                        color = Tertiary
                    )
                }

                TacticalButton(
                    text = stringResource(R.string.action_resume),
                    onClick = onResume,
                    style = TacticalButtonStyle.PRIMARY,
                    icon = Icons.Filled.PlayArrow,
                    badge = "ESC",
                    tag = "pause_resume_button",
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    TacticalButton(
                        text = stringResource(R.string.action_settings),
                        onClick = onSettings,
                        style = TacticalButtonStyle.GHOST,
                        icon = Icons.Filled.Settings,
                        tag = "pause_settings_button",
                        modifier = Modifier.weight(1f)
                    )
                    TacticalButton(
                        text = stringResource(R.string.action_controls),
                        onClick = onControls,
                        style = TacticalButtonStyle.GHOST,
                        icon = Icons.Filled.Gamepad,
                        tag = "pause_controls_button",
                        modifier = Modifier.weight(1f)
                    )
                }
                // 3 Save Slot buttons
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    for (slot in 1..3) {
                        val existing = state.savedRuns.firstOrNull { it.slotId == slot }
                        TacticalButton(
                            text = existing?.let { "S$slot: W%02d".format(it.wave) } ?: "SAVE S$slot",
                            onClick = { onSaveCheckpoint(slot) },
                            style = TacticalButtonStyle.TERTIARY,
                            icon = Icons.Filled.Save,
                            tag = "pause_save_slot_$slot",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    TacticalButton(
                        text = stringResource(R.string.action_restart),
                        onClick = onRestart,
                        style = TacticalButtonStyle.SECONDARY,
                        icon = Icons.Filled.Refresh,
                        tag = "pause_restart_button",
                        modifier = Modifier.weight(1f)
                    )
                    TacticalButton(
                        text = stringResource(R.string.action_main_menu),
                        onClick = onMainMenu,
                        style = TacticalButtonStyle.GHOST,
                        tag = "pause_main_menu_button",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun GameOverScreen(
    state: GameUiSnapshot,
    onRestart: () -> Unit,
    onMainMenu: () -> Unit
) {
    BackHandler { onMainMenu() }
    val s = state.gameOverStats

    Box(modifier = Modifier.fillMaxSize().background(BgDark)) {
        Image(
            painter = painterResource(id = R.drawable.bg_main_menu),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(modifier = Modifier.fillMaxSize().background(SurfaceLowest.copy(alpha = 0.88f)))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(24.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val isVictory = s?.isVictory == true
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusBadge(
                    text = when {
                        isVictory -> "EXTRACTION SUCCESS // ${s?.difficultyLabel ?: "OPERATIVE"}"
                        s?.isNewRecord == true -> "NEW BEST WAVE RECORD"
                        else -> stringResource(R.string.game_over_badge)
                    },
                    accentColor = if (isVictory) Tertiary else if (s?.isNewRecord == true) Secondary else Primary
                )
                Text(
                    text = if (isVictory) "EXTRACTION COMPLETE" else stringResource(R.string.game_over_title),
                    style = MaterialTheme.typography.displayLarge,
                    color = if (isVictory) Tertiary else OnBgDark
                )
                Text(
                    text = if (isVictory) "The Final Overlord has been neutralized. Sector-04 airlock secured." else stringResource(R.string.game_over_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedSteel
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile("FINAL WAVE", "W%02d · %s".format(s?.finalWave ?: state.wave, s?.difficultyLabel ?: "OPR"), if (isVictory) Tertiary else Primary, Modifier.weight(1f))
                    MetricTile("ELIMINATIONS", "${s?.zombiesDefeated ?: state.totalKills}", OnBgDark, Modifier.weight(1f))
                    MetricTile("HEADSHOTS", "${s?.headshots ?: 0}", Color(0xFFFFD54F), Modifier.weight(1f))
                    MetricTile("BEST COMBO", "${s?.bestCombo ?: 0}x", Secondary, Modifier.weight(1f))
                    MetricTile("TOTAL EARNED", "%,d CR".format(s?.totalCreditsEarned ?: state.totalCreditsEarned), Secondary, Modifier.weight(1f))
                    MetricTile("TIME", formatDuration(s?.survivalTimeSec ?: state.survivalTimeSec), Tertiary, Modifier.weight(1f))
                }
                if (!s?.newMedals.isNullOrEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = Color(0xFFFFD54F), modifier = Modifier.size(16.dp))
                        Text("NEW MEDALS:", style = MonoSmall, color = Color(0xFFFFD54F))
                        s?.newMedals?.forEach { medalKey ->
                            val medal = CareerMedal.entries.firstOrNull { it.id == medalKey || it.title == medalKey }
                            if (medal != null) {
                                StatusBadge(medal.title, Color(medal.accentHex), containerColor = SurfaceLow)
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TacticalButton(
                    text = stringResource(R.string.action_restart),
                    onClick = onRestart,
                    style = TacticalButtonStyle.PRIMARY,
                    icon = Icons.Filled.Refresh,
                    tag = "gameover_restart_button",
                    modifier = Modifier.width(200.dp)
                )
                TacticalButton(
                    text = "MAIN MENU",
                    onClick = onMainMenu,
                    style = TacticalButtonStyle.GHOST,
                    tag = "gameover_menu_button",
                    modifier = Modifier.width(200.dp)
                )
            }
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    TacticalPanel(
        modifier = modifier,
        containerColor = SurfaceLow.copy(alpha = 0.94f),
        padding = PaddingValues(12.dp)
    ) {
        Text(label, style = MonoSmall, color = MutedSteel)
        Spacer(modifier = Modifier.height(6.dp))
        Text(value, style = MonoLarge.copy(fontSize = 18.sp), color = color)
    }
}

@Composable
fun ControlsScreen(onBack: () -> Unit) {
    BackHandler { onBack() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        ScreenHeaderBar("CONTROLS REFERENCE", "Landscape touch HUD and optional hardware keyboard/mouse bindings.", onBack)
        Row(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TacticalPanel(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Text("MOBILE LANDSCAPE TOUCH", style = MaterialTheme.typography.headlineSmall, color = Tertiary)
                Spacer(modifier = Modifier.height(10.dp))
                ControlLine("LEFT THUMBSTICK", "Move & strafe across Sector-04")
                ControlLine("RIGHT SCREEN / FIRE DRAG", "Look & aim (even while firing)")
                ControlLine("DASH / SHOVE BUTTONS", "Evade w/ i-frames or stun/push back")
                ControlLine("ADS / SCOPE", "Toggle precision zoom (AX-50 scope)")
                ControlLine("RELOAD [SYNC ZONE]", "Tap R again inside glowing zone (+20%)")
                ControlLine("[4] MED / [5] TRP / [G] EMP", "Heal, shock trap, or cryo-EMP charge")
                ControlLine("INTERACT BUTTON", "Doors, relays, resupply, turret refill")
            }
            TacticalPanel(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Text("DESKTOP / HARDWARE KB+M", style = MaterialTheme.typography.headlineSmall, color = Secondary)
                Spacer(modifier = Modifier.height(10.dp))
                ControlLine("W / A / S / D · SHIFT", "Move · Sprint (drains stamina)")
                ControlLine("X / V", "Tactical Dash / Melee Shove stun")
                ControlLine("SPACE / F · C / Z", "Fire weapon · Toggle ADS zoom")
                ControlLine("1 / 2 · Q", "Direct weapon slot · Swap slots")
                ControlLine("R (2x IN ZONE)", "Reload & Active Reload overclock")
                ControlLine("G / 3 · 4 · 5", "Throw EMP · Medkit · Shock Trap")
                ControlLine("E · ESC / P", "Interact / Refill Turret · Pause")
            }
        }
    }
}

@Composable
private fun ControlLine(binding: String, action: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = binding,
            style = MonoMedium,
            color = Secondary,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Text(
            text = action,
            style = MaterialTheme.typography.bodyMedium,
            color = OnBgDark,
            modifier = Modifier.weight(1.1f)
        )
    }
}

@Composable
fun StatisticsScreen(state: GameUiSnapshot, onBack: () -> Unit) {
    BackHandler { onBack() }
    val c = state.careerStats
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        ScreenHeaderBar("GAME STATISTICS", "Career telemetry & unlockable medals for Operator Vance-07.", onBack, { StatusBadge("RUNS: ${c.runsPlayed}", Tertiary) })
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricTile("BEST WAVE", "W%02d".format(c.bestWave), Primary, Modifier.weight(1f))
                MetricTile("ELIMINATIONS", "%,d".format(c.totalKills), OnBgDark, Modifier.weight(1f))
                MetricTile("HEADSHOTS", "%,d".format(c.totalHeadshots), Color(0xFFFFD54F), Modifier.weight(1f))
                MetricTile("BEST COMBO", "${c.bestCombo}x", Secondary, Modifier.weight(1f))
                MetricTile("BOSSES", "${c.totalBossesDefeated}", Secondary, Modifier.weight(1f))
                MetricTile("EXTRACTIONS", "${c.extractions}", Tertiary, Modifier.weight(1f))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "CAREER MEDALS (${c.unlockedMedals.size}/${CareerMedal.entries.size})",
                    style = MonoMedium,
                    color = Secondary
                )
                Text(
                    "PLASMA KILLS: ${c.barrelKills}  //  NIGHTMARE BEST: W%02d  //  PLAY TIME: %s".format(
                        c.bestNightmareWave, formatDuration(c.totalPlayTimeSec)
                    ),
                    style = MonoSmall,
                    color = MutedSteel
                )
            }

            // 2 rows of 4 medals
            val medals = CareerMedal.entries
            for (rowStart in 0 until medals.size step 4) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (idx in rowStart until (rowStart + 4).coerceAtMost(medals.size)) {
                        val medal = medals[idx]
                        val unlocked = medal.id in c.unlockedMedals
                        val accent = if (unlocked) Color(medal.accentHex) else MutedSteel
                        TacticalPanel(
                            modifier = Modifier.weight(1f),
                            containerColor = if (unlocked) SurfaceLow else SurfaceLowest.copy(alpha = 0.65f),
                            borderColor = if (unlocked) accent.copy(alpha = 0.85f) else OutlineVariant.copy(alpha = 0.35f),
                            padding = PaddingValues(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Filled.EmojiEvents,
                                    contentDescription = null,
                                    tint = if (unlocked) accent else MutedSteel.copy(alpha = 0.4f),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = medal.title,
                                    style = MonoSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                    color = if (unlocked) accent else MutedSteel.copy(alpha = 0.65f),
                                    maxLines = 1
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = medal.requirement,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (unlocked) OnBgDark.copy(alpha = 0.85f) else MutedSteel.copy(alpha = 0.55f),
                                maxLines = 2
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = if (unlocked) "UNLOCKED" else "LOCKED",
                                style = MonoSmall.copy(fontSize = 8.sp, letterSpacing = 1.sp),
                                color = if (unlocked) Tertiary else MutedSteel.copy(alpha = 0.45f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LoadGameScreen(
    state: GameUiSnapshot,
    onLoadCheckpoint: (Int) -> Unit,
    onDeleteSlot: (Int) -> Unit,
    onStartFresh: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        ScreenHeaderBar("LOAD CHECKPOINT", "Choose one of 3 independent Sector-04 save slots.", onBack)
        Row(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (slot in 1..3) {
                val save = state.savedRuns.firstOrNull { it.slotId == slot }
                TacticalPanel(
                    modifier = Modifier.weight(1f),
                    borderColor = if (save != null) Tertiary.copy(alpha = 0.65f) else OutlineVariant.copy(alpha = 0.4f),
                    containerColor = if (save != null) SurfaceLow else SurfaceLowest.copy(alpha = 0.72f),
                    padding = PaddingValues(14.dp)
                ) {
                    StatusBadge(
                        text = if (save != null) "SLOT 0$slot // READY" else "SLOT 0$slot // EMPTY",
                        accentColor = if (save != null) Tertiary else MutedSteel,
                        showDot = save != null
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (save != null) {
                        Text(
                            "WAVE %02d".format(save.wave),
                            style = MaterialTheme.typography.headlineLarge,
                            color = OnBgDark
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("CREDITS: %,d CR".format(save.credits), style = MonoMedium, color = Secondary)
                        Text("HP: %d/%d".format(save.hp, save.maxHp), style = MonoSmall, color = OnBgDark)
                        Text("LOADOUT: ${save.primaryWeaponName}", style = MonoSmall, color = Tertiary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("SAVED: ${save.timestampLabel}", style = MonoSmall.copy(fontSize = 9.sp), color = MutedSteel)
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            TacticalButton(
                                text = "RESUME",
                                onClick = { onLoadCheckpoint(slot) },
                                style = TacticalButtonStyle.PRIMARY,
                                icon = Icons.Filled.PlayArrow,
                                modifier = Modifier.weight(1.3f),
                                tag = "load_slot_${slot}_button"
                            )
                            TacticalButton(
                                text = "DEL",
                                onClick = { onDeleteSlot(slot) },
                                style = TacticalButtonStyle.SECONDARY,
                                modifier = Modifier.weight(0.7f),
                                tag = "delete_slot_${slot}_button"
                            )
                        }
                    } else {
                        Text(
                            "NO DATA",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MutedSteel
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "Save from the Pause menu to store a run checkpoint in Slot 0$slot.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MutedSteel.copy(alpha = 0.75f)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        TacticalButton(
                            text = "NEW RUN",
                            onClick = onStartFresh,
                            style = TacticalButtonStyle.GHOST,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

fun formatDuration(totalSec: Int): String {
    val m = totalSec / 60
    val s = totalSec % 60
    return "%02d:%02d".format(m, s)
}
