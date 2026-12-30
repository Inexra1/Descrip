package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ControlMode
import com.example.data.GameSettings
import com.example.data.GameUiSnapshot
import com.example.data.GraphicsQuality
import com.example.data.ResolutionPreset
import com.example.ui.components.ScreenHeaderBar
import com.example.ui.components.StatusBadge
import com.example.ui.components.TacticalButton
import com.example.ui.components.TacticalButtonStyle
import com.example.ui.components.TacticalPanel
import com.example.ui.theme.ArchivoFamily
import com.example.ui.theme.BgDark
import com.example.ui.theme.MonoMedium
import com.example.ui.theme.MonoSmall
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OnBgDark
import com.example.ui.theme.OnPrimaryContainer
import com.example.ui.theme.OutlineVariant
import com.example.ui.theme.Primary
import com.example.ui.theme.PrimaryContainer
import com.example.ui.theme.Secondary
import com.example.ui.theme.SecondaryContainer
import com.example.ui.theme.SubtleBorder
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.SurfaceLow
import com.example.ui.theme.SurfaceLowest
import com.example.ui.theme.Tertiary
import com.example.ui.theme.TertiaryContainer
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full Stitch Screen 13: System Settings.
 * Configure 3D rendering, audio mix, camera/FOV, and Desktop KB+M / Android Landscape controls.
 */
@Composable
fun SettingsScreen(
    state: GameUiSnapshot,
    onApply: (GameSettings) -> Unit,
    onPreviewAudio: (Float, Float) -> Unit,
    onTestSfx: (Float) -> Unit,
    onOpenControls: () -> Unit,
    onBack: () -> Unit
) {
    val initial = state.settings
    var quality by remember { mutableStateOf(initial.graphicsQuality) }
    var resolution by remember { mutableStateOf(initial.resolutionPreset) }
    var fps by remember { mutableIntStateOf(initial.targetFps) }
    var sfx by remember { mutableFloatStateOf(initial.sfxVolume) }
    var music by remember { mutableFloatStateOf(initial.musicVolume) }
    var sens by remember { mutableFloatStateOf(initial.aimSensitivity) }
    var fov by remember { mutableFloatStateOf(initial.fovDeg) }
    var invertY by remember { mutableStateOf(initial.invertY) }
    var controlMode by remember { mutableStateOf(initial.controlMode) }
    var showTouch by remember { mutableStateOf(initial.showTouchHud) }
    var touchOpacity by remember { mutableFloatStateOf(initial.touchOpacity) }
    var haptics by remember { mutableStateOf(initial.hapticsEnabled) }

    val draft = GameSettings(
        graphicsQuality = quality,
        resolutionPreset = resolution,
        targetFps = fps,
        sfxVolume = sfx,
        musicVolume = music,
        aimSensitivity = sens,
        fovDeg = fov,
        invertY = invertY,
        controlMode = controlMode,
        showTouchHud = showTouch,
        touchOpacity = touchOpacity,
        difficulty = initial.difficulty,
        hapticsEnabled = haptics
    )
    val hasUnsaved = draft != initial

    val revertAndBack = {
        onPreviewAudio(initial.sfxVolume, initial.musicVolume)
        onBack()
    }
    BackHandler { revertAndBack() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        ScreenHeaderBar(
            title = "SYSTEM SETTINGS",
            subtitle = "Configure 3D rendering, audio mix, camera, and Desktop / Android Landscape controls.",
            onBack = revertAndBack,
            trailing = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasUnsaved) {
                        StatusBadge("UNSAVED", Secondary, showDot = true)
                    }
                    TacticalButton(
                        text = "DEFAULTS",
                        onClick = {
                            val d = GameSettings()
                            quality = d.graphicsQuality
                            resolution = d.resolutionPreset
                            fps = d.targetFps
                            sfx = d.sfxVolume
                            music = d.musicVolume
                            sens = d.aimSensitivity
                            fov = d.fovDeg
                            invertY = d.invertY
                            controlMode = d.controlMode
                            showTouch = d.showTouchHud
                            touchOpacity = d.touchOpacity
                            haptics = d.hapticsEnabled
                            onPreviewAudio(d.sfxVolume, d.musicVolume)
                        },
                        style = TacticalButtonStyle.GHOST,
                        icon = Icons.Filled.Refresh,
                        tag = "settings_reset_button"
                    )
                    TacticalButton(
                        text = "APPLY CHANGES",
                        onClick = {
                            onApply(draft)
                            onBack()
                        },
                        style = if (hasUnsaved) TacticalButtonStyle.PRIMARY else TacticalButtonStyle.TERTIARY,
                        icon = Icons.Filled.Check,
                        tag = "settings_apply_button"
                    )
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top row: Graphics & Display | Audio Mix
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // === PANEL 1: GRAPHICS & DISPLAY ===
                TacticalPanel(
                    modifier = Modifier.weight(1f),
                    containerColor = SurfaceLow.copy(alpha = 0.96f),
                    borderColor = OutlineVariant,
                    padding = PaddingValues(14.dp)
                ) {
                    SectionTitle("GRAPHICS & DISPLAY", Icons.Filled.DisplaySettings, Primary)
                    Spacer(modifier = Modifier.height(10.dp))

                    Text("GRAPHICS QUALITY", style = MonoSmall, color = MutedSteel)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GraphicsQuality.entries.forEach { q ->
                            SegmentedChoiceChip(
                                label = q.label,
                                selected = quality == q,
                                accentColor = PrimaryContainer,
                                activeTextColor = OnPrimaryContainer,
                                modifier = Modifier.weight(1f),
                                tag = "settings_quality_${q.name.lowercase()}",
                                onClick = { quality = q }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "ACTIVE PROFILE: ${quality.label}  //  ${quality.detailHint}",
                        style = MonoSmall.copy(fontSize = 10.sp),
                        color = Tertiary
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Text("RESOLUTION", style = MonoSmall, color = MutedSteel)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ResolutionPreset.entries.forEach { preset ->
                            SegmentedChoiceChip(
                                label = preset.shortLabel,
                                selected = resolution == preset,
                                accentColor = SecondaryContainer,
                                activeTextColor = Color(0xFFFFF3E0),
                                modifier = Modifier.weight(1f),
                                tag = "settings_res_${preset.shortLabel.lowercase()}",
                                onClick = { resolution = preset }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = resolution.label,
                        style = MonoSmall.copy(fontSize = 10.sp),
                        color = Secondary
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Text("FRAME RATE LIMIT", style = MonoSmall, color = MutedSteel)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(60, 120).forEach { target ->
                            SegmentedChoiceChip(
                                label = "$target FPS",
                                selected = fps == target,
                                accentColor = TertiaryContainer,
                                activeTextColor = OnBgDark,
                                modifier = Modifier.weight(1f),
                                tag = "settings_fps_$target",
                                onClick = { fps = target }
                            )
                        }
                    }
                }

                // === PANEL 2: AUDIO MIX ===
                TacticalPanel(
                    modifier = Modifier.weight(1f),
                    containerColor = SurfaceLow.copy(alpha = 0.96f),
                    borderColor = OutlineVariant,
                    padding = PaddingValues(14.dp)
                ) {
                    SectionTitle("AUDIO MIX", Icons.Filled.GraphicEq, Secondary)
                    Spacer(modifier = Modifier.height(10.dp))

                    AudioMixControl(
                        label = "SOUND EFFECTS (WEAPONS & INFECTED)",
                        value = sfx,
                        icon = Icons.Filled.GraphicEq,
                        accent = Secondary,
                        onChange = {
                            sfx = it
                            onPreviewAudio(sfx, music)
                        },
                        onToggleMute = {
                            sfx = if (sfx > 0.01f) 0f else 0.85f
                            onPreviewAudio(sfx, music)
                        },
                        tag = "settings_sfx_slider"
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("TEST ACTIVE AUDIO OUTPUT", style = MonoSmall.copy(fontSize = 10.sp), color = MutedSteel)
                        TacticalButton(
                            text = "TEST SFX",
                            onClick = { onTestSfx(sfx) },
                            style = TacticalButtonStyle.GHOST,
                            tag = "settings_test_sfx_button"
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    AudioMixControl(
                        label = "MUSIC VOLUME (FACILITY AMBIENCE)",
                        value = music,
                        icon = Icons.Filled.MusicNote,
                        accent = Tertiary,
                        onChange = {
                            music = it
                            onPreviewAudio(sfx, music)
                        },
                        onToggleMute = {
                            music = if (music > 0.01f) 0f else 0.60f
                            onPreviewAudio(sfx, music)
                        },
                        tag = "settings_music_slider"
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(3.dp))
                            .background(SurfaceLowest)
                            .border(1.dp, SubtleBorder, RoundedCornerShape(3.dp))
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "AUDIO STATUS: " + when {
                                sfx <= 0.01f && music <= 0.01f -> "MUTED"
                                sfx <= 0.01f -> "AMBIENCE ONLY"
                                music <= 0.01f -> "SFX ONLY"
                                else -> "LIVE STEREO MIX (${(sfx * 100).toInt()}% / ${(music * 100).toInt()}%)"
                            },
                            style = MonoSmall.copy(fontSize = 10.sp),
                            color = Tertiary
                        )
                    }
                }
            }

            // Bottom row: Camera & Sensitivity | Control Layout (PC & Mobile)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // === PANEL 3: CAMERA & SENSITIVITY ===
                TacticalPanel(
                    modifier = Modifier.weight(1f),
                    containerColor = SurfaceLow.copy(alpha = 0.96f),
                    borderColor = OutlineVariant,
                    padding = PaddingValues(14.dp)
                ) {
                    SectionTitle("CAMERA & SENSITIVITY", Icons.Filled.CenterFocusStrong, Tertiary)
                    Spacer(modifier = Modifier.height(10.dp))

                    val sensDisplay = "%.1f".format(sens * 4.0f)
                    SliderSettingBlock(
                        label = "AIM SENSITIVITY",
                        valueLabel = "$sensDisplay  (${"%.1fx".format(sens)})",
                        value = sens,
                        range = 0.4f..2.2f,
                        accent = Secondary,
                        onChange = { sens = it }
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    SliderSettingBlock(
                        label = "FIELD OF VIEW (FOV)",
                        valueLabel = "${fov.toInt()} DEG",
                        value = fov,
                        range = 60f..95f,
                        accent = Tertiary,
                        onChange = { fov = it }
                    )

                    // Compact FOV cone preview diagram
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(SurfaceLowest)
                            .border(1.dp, SubtleBorder, RoundedCornerShape(3.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val origin = Offset(size.width * 0.5f, size.height * 0.88f)
                            val radius = size.height * 0.78f
                            val halfRad = Math.toRadians((fov / 2f).toDouble()).toFloat()
                            val leftEnd = Offset(origin.x - sin(halfRad) * radius * 2.2f, origin.y - cos(halfRad) * radius)
                            val rightEnd = Offset(origin.x + sin(halfRad) * radius * 2.2f, origin.y - cos(halfRad) * radius)
                            val path = Path().apply {
                                moveTo(origin.x, origin.y)
                                lineTo(leftEnd.x, leftEnd.y)
                                lineTo(rightEnd.x, rightEnd.y)
                                close()
                            }
                            drawPath(path, Tertiary.copy(alpha = 0.16f))
                            drawPath(path, Tertiary.copy(alpha = 0.75f), style = Stroke(2f))
                            drawCircle(Secondary, radius = 4f, center = origin)
                        }
                        Text(
                            text = if (fov < 72f) "TACTICAL NARROW" else if (fov > 86f) "WIDE PERIPHERAL" else "STANDARD",
                            style = MonoSmall.copy(fontSize = 9.sp),
                            color = MutedSteel,
                            modifier = Modifier.align(Alignment.TopEnd).padding(2.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("INVERT VERTICAL LOOK (Y-AXIS)", style = MonoSmall, color = OnBgDark)
                            Text("Flips vertical camera pitch drag direction.", style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                        }
                        Switch(
                            checked = invertY,
                            onCheckedChange = { invertY = it },
                            modifier = Modifier.testTag("settings_invert_y_switch"),
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = PrimaryContainer,
                                checkedThumbColor = OnPrimaryContainer
                            )
                        )
                    }
                }

                // === PANEL 4: CONTROL LAYOUT (PC & MOBILE) ===
                TacticalPanel(
                    modifier = Modifier.weight(1f),
                    containerColor = SurfaceLow.copy(alpha = 0.96f),
                    borderColor = OutlineVariant,
                    padding = PaddingValues(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionTitle(
                            title = "CONTROL LAYOUT (PC & MOBILE)",
                            icon = Icons.Filled.Gamepad,
                            color = Secondary,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        TacticalButton(
                            text = "BINDINGS",
                            onClick = onOpenControls,
                            style = TacticalButtonStyle.GHOST,
                            tag = "settings_controls_ref_button"
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ControlLayoutCard(
                            title = "DESKTOP KB+M",
                            line1 = "WASD Move / LMB Fire",
                            line2 = "R Reload / Q Swap / ESC Pause",
                            icon = Icons.Filled.DesktopWindows,
                            selected = controlMode == ControlMode.DESKTOP_KBM,
                            modifier = Modifier.weight(1f),
                            tag = "settings_mode_desktop",
                            onClick = {
                                controlMode = ControlMode.DESKTOP_KBM
                                showTouch = false
                            }
                        )
                        ControlLayoutCard(
                            title = "MOBILE LANDSCAPE",
                            line1 = "Left Virtual Joystick",
                            line2 = "Right Aim + Fire / Reload / Swap",
                            icon = Icons.Filled.Smartphone,
                            selected = controlMode == ControlMode.MOBILE_LANDSCAPE,
                            modifier = Modifier.weight(1f),
                            tag = "settings_mode_mobile",
                            onClick = {
                                controlMode = ControlMode.MOBILE_LANDSCAPE
                                showTouch = true
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("ON-SCREEN TOUCH HUD OVERLAY", style = MonoSmall, color = OnBgDark)
                            Text("Show virtual joystick, sprint toggle, and fire pad.", style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                        }
                        Switch(
                            checked = showTouch,
                            onCheckedChange = {
                                showTouch = it
                                controlMode = if (it) ControlMode.MOBILE_LANDSCAPE else ControlMode.DESKTOP_KBM
                            },
                            modifier = Modifier.testTag("settings_touch_hud_switch"),
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = TertiaryContainer,
                                checkedThumbColor = Tertiary
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("HAPTIC FEEDBACK", style = MonoSmall, color = OnBgDark)
                            Text("Subtle vibration on fire, damage, impacts and boss cues.", style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                        }
                        Switch(
                            checked = haptics,
                            onCheckedChange = { haptics = it },
                            modifier = Modifier.testTag("settings_haptics_switch"),
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = TertiaryContainer,
                                checkedThumbColor = Tertiary
                            )
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    SliderSettingBlock(
                        label = "TOUCH CONTROL OPACITY",
                        valueLabel = "${(touchOpacity * 100).toInt()}%",
                        value = touchOpacity,
                        range = 0.45f..1.0f,
                        accent = Tertiary,
                        enabled = showTouch,
                        onChange = { touchOpacity = it }
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(
    title: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(17.dp))
        Text(
            text = title,
            fontFamily = ArchivoFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            letterSpacing = 0.8.sp,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SegmentedChoiceChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    activeTextColor: Color,
    modifier: Modifier = Modifier,
    tag: String = "",
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(if (selected) accentColor else SurfaceLowest)
            .border(1.dp, if (selected) activeTextColor.copy(alpha = 0.65f) else SubtleBorder, shape)
            .clickable(onClick = onClick)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = ArchivoFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            letterSpacing = 0.6.sp,
            color = if (selected) activeTextColor else MutedSteel,
            maxLines = 1
        )
    }
}

@Composable
private fun AudioMixControl(
    label: String,
    value: Float,
    icon: ImageVector,
    accent: Color,
    onChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    tag: String
) {
    val muted = value <= 0.01f
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = if (muted) MutedSteel else accent, modifier = Modifier.size(16.dp))
                Text(label, style = MonoSmall.copy(fontSize = 10.sp), color = if (muted) MutedSteel else OnBgDark)
            }
            Text(
                text = if (muted) "MUTED" else "${(value * 100).toInt()}%",
                style = MonoMedium,
                color = if (muted) Primary else accent
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier.testTag("${tag}_mute")
            ) {
                Icon(
                    imageVector = if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (muted) "Unmute" else "Mute",
                    tint = if (muted) Primary else accent
                )
            }
            Slider(
                value = value,
                onValueChange = onChange,
                valueRange = 0f..1f,
                modifier = Modifier.weight(1f).testTag(tag),
                colors = SliderDefaults.colors(
                    thumbColor = if (muted) MutedSteel else accent,
                    activeTrackColor = if (muted) MutedSteel else accent,
                    inactiveTrackColor = SurfaceHigh
                )
            )
        }
    }
}

@Composable
private fun SliderSettingBlock(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    enabled: Boolean = true,
    onChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MonoSmall.copy(fontSize = 10.sp), color = if (enabled) MutedSteel else MutedSteel.copy(alpha = 0.45f))
            Text(valueLabel, style = MonoMedium, color = if (enabled) OnBgDark else MutedSteel.copy(alpha = 0.5f))
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = SurfaceHigh
            )
        )
    }
}

@Composable
private fun ControlLayoutCard(
    title: String,
    line1: String,
    line2: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    tag: String = "",
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(4.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) SecondaryContainer.copy(alpha = 0.22f) else SurfaceLowest)
            .border(1.5.dp, if (selected) Secondary else SubtleBorder, shape)
            .clickable(onClick = onClick)
            .padding(10.dp)
            .testTag(tag),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = if (selected) Secondary else MutedSteel, modifier = Modifier.size(18.dp))
            if (selected) {
                StatusBadge("ACTIVE", Secondary)
            }
        }
        Text(
            text = title,
            fontFamily = ArchivoFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = if (selected) OnBgDark else MutedSteel
        )
        Text(line1, style = MonoSmall.copy(fontSize = 10.sp), color = if (selected) Tertiary else MutedSteel)
        Text(line2, style = MonoSmall.copy(fontSize = 10.sp), color = MutedSteel)
    }
}
