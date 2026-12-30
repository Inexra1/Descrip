package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BossType
import com.example.data.GameCatalog
import com.example.data.GameUiSnapshot
import com.example.ui.components.CreditsChip
import com.example.ui.components.SegmentedBar
import com.example.ui.components.StatusBadge
import com.example.ui.components.TacticalButton
import com.example.ui.components.TacticalButtonStyle
import com.example.ui.components.TacticalPanel
import com.example.ui.components.TacticalRadarMinimap
import com.example.ui.theme.ArchivoFamily
import com.example.ui.theme.BioColor
import com.example.ui.theme.MonoLarge
import com.example.ui.theme.MonoMedium
import com.example.ui.theme.MonoSmall
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OnBgDark
import com.example.ui.theme.OutlineVariant
import com.example.ui.theme.Primary
import com.example.ui.theme.PrimaryContainer
import com.example.ui.theme.Secondary
import com.example.ui.theme.SecondaryContainer
import com.example.ui.theme.SurfaceLow
import com.example.ui.theme.SurfaceLowest
import com.example.ui.theme.Tertiary
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Combines Stitch Screen 02 (Gameplay HUD), Screen 09 (Boss Encounter HUD),
 * and Screen 10 (Rare Horde Event HUD) over the live 3D OpenGL ES viewport.
 */
@Composable
fun GameplayHudScreen(
    state: GameUiSnapshot,
    onMove: (Float, Float) -> Unit,
    onLookDelta: (Float, Float) -> Unit,
    onFireChanged: (Boolean) -> Unit,
    onAdsToggle: () -> Unit,
    onSprintChanged: (Boolean) -> Unit,
    onReload: () -> Unit,
    onSwap: () -> Unit,
    onUseMedkit: () -> Unit,
    onDeployTrap: () -> Unit,
    onInteract: () -> Unit,
    onPause: () -> Unit,
    onToggleTouchHud: () -> Unit
) {
    BackHandler { onPause() }

    val activeWeapon = if (state.activeSlotIndex == 0) state.primaryWeapon else (state.secondaryWeapon ?: state.primaryWeapon)
    val weaponDef = GameCatalog.getWeapon(activeWeapon.defId)

    Box(modifier = Modifier.fillMaxSize()) {
        // Right-side full-area touch look pad (behind HUD buttons)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onLookDelta(dragAmount.x * 0.0042f, -dragAmount.y * 0.0032f)
                    }
                }
        )

        // Damage vignette flash
        if (state.damageFlashAlpha > 0.02f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(14.dp, Color(0xFFB91C1C).copy(alpha = state.damageFlashAlpha * 0.55f))
            )
        }
        // Low-HP pulsing crimson border vignette (driven strictly by simTime so it freezes on pause)
        if (state.lowHpPulse > 0.02f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(
                        width = (8f + state.lowHpPulse * 10f).dp,
                        color = Color(0xFFDC2626).copy(alpha = state.lowHpPulse * 0.58f)
                    )
                    .background(Color(0xFF7F1D1D).copy(alpha = state.lowHpPulse * 0.14f))
            )
        }
        // Toxic exposure rim indicator
        if (state.toxicExposure) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(10.dp, BioColor.copy(alpha = 0.45f))
            )
        }

        // AX-50 tactical sniper scope overlay when fully ADS zoomed
        if (weaponDef.id == "ax50" && state.adsBlend > 0.55f) {
            val scopeAlpha = ((state.adsBlend - 0.55f) / 0.45f).coerceIn(0f, 1f)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val c = Offset(size.width * 0.5f, size.height * 0.5f)
                val radius = size.minDimension * 0.42f
                // Peripheral blackout ring
                drawCircle(
                    color = Color.Black.copy(alpha = 0.88f * scopeAlpha),
                    radius = size.maxDimension * 0.72f,
                    center = c,
                    style = Stroke(width = (size.maxDimension * 1.44f - radius * 2f).coerceAtLeast(10f))
                )
                // Crisp outer optic rim
                drawCircle(
                    color = Color(0xFF1F272B).copy(alpha = scopeAlpha),
                    radius = radius,
                    center = c,
                    style = Stroke(width = 6f)
                )
                drawCircle(
                    color = Tertiary.copy(alpha = 0.45f * scopeAlpha),
                    radius = radius - 3f,
                    center = c,
                    style = Stroke(width = 1.5f)
                )
                // Mil-dot range crosshairs
                val lineCol = OnBgDark.copy(alpha = 0.85f * scopeAlpha)
                drawLine(lineCol, Offset(c.x - radius, c.y), Offset(c.x + radius, c.y), strokeWidth = 1.6f)
                drawLine(lineCol, Offset(c.x, c.y - radius), Offset(c.x, c.y + radius), strokeWidth = 1.6f)
                for (m in -3..3) {
                    if (m == 0) continue
                    val off = m * (radius * 0.14f)
                    drawLine(lineCol, Offset(c.x + off, c.y - 6f), Offset(c.x + off, c.y + 6f), strokeWidth = 1.5f)
                    drawLine(lineCol, Offset(c.x - 6f, c.y + off), Offset(c.x + 6f, c.y + off), strokeWidth = 1.5f)
                }
                drawCircle(color = Primary.copy(alpha = scopeAlpha), radius = 3.2f, center = c)
            }
        }

        // Projected 3D-to-2D floating damage numbers (strictly frozen when paused)
        if (state.floatingDamages.isNotEmpty()) {
            val density = LocalDensity.current
            val halfW = with(density) { 54.dp.roundToPx() }
            val halfH = with(density) { 22.dp.roundToPx() }
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val widthPx = constraints.maxWidth.toFloat()
                val heightPx = constraints.maxHeight.toFloat()
                for (dmg in state.floatingDamages) {
                    val tx = (dmg.screenX * widthPx).roundToInt()
                    val ty = (dmg.screenY * heightPx).roundToInt()
                    val textColor = when {
                        dmg.isCrit -> Color(0xFFFFD54F)
                        dmg.isSupport -> Tertiary
                        else -> OnBgDark
                    }
                    val fontSize = when {
                        dmg.isCrit -> 19.sp
                        dmg.isSupport -> 12.sp
                        else -> 14.sp
                    }
                    Column(
                        modifier = Modifier
                            .offset { IntOffset(tx - halfW, ty - halfH) }
                            .width(108.dp)
                            .graphicsLayer {
                                alpha = dmg.alpha
                                scaleX = dmg.scale
                                scaleY = dmg.scale
                            },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        dmg.label?.let { tag ->
                            Text(
                                text = tag,
                                style = MonoSmall.copy(
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.6.sp,
                                    shadow = Shadow(
                                        color = Color.Black.copy(alpha = 0.9f),
                                        offset = Offset(1f, 1.5f),
                                        blurRadius = 3f
                                    )
                                ),
                                color = if (dmg.isCrit) Secondary else Color(0xFF7CE8FF),
                                maxLines = 1
                            )
                        }
                        Text(
                            text = if (dmg.isCrit) "${dmg.amount}!" else "${dmg.amount}",
                            style = MonoLarge.copy(
                                fontSize = fontSize,
                                fontWeight = FontWeight.ExtraBold,
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.95f),
                                    offset = Offset(1.5f, 2f),
                                    blurRadius = 4f
                                )
                            ),
                            color = textColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Center tactical reticle + crit/headshot hit marker + directional damage arcs
        Box(modifier = Modifier.align(Alignment.Center), contentAlignment = Alignment.Center) {
            // Directional damage indicator arcs with outward threat chevrons
            if (state.damageIndicators.isNotEmpty()) {
                Canvas(modifier = Modifier.size(164.dp)) {
                    val arcSize = androidx.compose.ui.geometry.Size(size.width, size.height)
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.5f
                    val r = size.minDimension * 0.5f
                    for (ind in state.damageIndicators) {
                        val deg = Math.toDegrees(ind.angleOffsetRad.toDouble()).toFloat()
                        val rad = Math.toRadians((-90f + deg).toDouble()).toFloat()
                        val startAngle = -90f + deg - 24f
                        drawArc(
                            color = PrimaryContainer.copy(alpha = 0.9f * ind.alpha),
                            startAngle = startAngle,
                            sweepAngle = 48f,
                            useCenter = false,
                            topLeft = Offset.Zero,
                            size = arcSize,
                            style = Stroke(width = 9f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        )
                        drawArc(
                            color = Primary.copy(alpha = 0.96f * ind.alpha),
                            startAngle = startAngle + 6f,
                            sweepAngle = 36f,
                            useCenter = false,
                            topLeft = Offset.Zero,
                            size = arcSize,
                            style = Stroke(width = 3.2f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                        )
                        // Outward directional chevron tip pointing toward attacker
                        val dirX = cos(rad)
                        val dirY = sin(rad)
                        val perpX = -dirY
                        val perpY = dirX
                        val tip = Offset(cx + dirX * (r + 11f), cy + dirY * (r + 11f))
                        val baseL = Offset(cx + dirX * (r + 2f) + perpX * 6.5f, cy + dirY * (r + 2f) + perpY * 6.5f)
                        val baseR = Offset(cx + dirX * (r + 2f) - perpX * 6.5f, cy + dirY * (r + 2f) - perpY * 6.5f)
                        val chev = Path().apply {
                            moveTo(tip.x, tip.y)
                            lineTo(baseL.x, baseL.y)
                            lineTo(baseR.x, baseR.y)
                            close()
                        }
                        drawPath(chev, color = Primary.copy(alpha = ind.alpha))
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (state.hitMarkerAlpha > 0.25f && state.lastHitWasCrit) {
                    Text(
                        text = "CRIT",
                        style = MonoSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
                        color = Secondary.copy(alpha = state.hitMarkerAlpha)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
                Canvas(modifier = Modifier.size(36.dp)) {
                    val c = Offset(size.width / 2f, size.height / 2f)
                    val gap = 7f - state.adsBlend * 3.8f
                    val arm = 13f - state.adsBlend * 3.0f
                    val col = when {
                        state.hitMarkerAlpha > 0.1f && state.lastHitWasCrit -> Color(0xFFFFD54F)
                        state.hitMarkerAlpha > 0.1f -> Primary
                        state.adsBlend > 0.5f -> Tertiary.copy(alpha = 0.92f)
                        else -> OnBgDark.copy(alpha = 0.85f)
                    }
                    if (!(weaponDef.id == "ax50" && state.adsBlend > 0.65f)) {
                        drawLine(col, Offset(c.x - arm, c.y), Offset(c.x - gap, c.y), strokeWidth = 2f)
                        drawLine(col, Offset(c.x + gap, c.y), Offset(c.x + arm, c.y), strokeWidth = 2f)
                        drawLine(col, Offset(c.x, c.y - arm), Offset(c.x, c.y - gap), strokeWidth = 2f)
                        drawLine(col, Offset(c.x, c.y + gap), Offset(c.x, c.y + arm), strokeWidth = 2f)
                        if (state.adsBlend > 0.4f) {
                            drawCircle(color = Tertiary.copy(alpha = state.adsBlend), radius = 1.8f, center = c)
                        }
                    }
                    if (state.hitMarkerAlpha > 0.05f) {
                        val hmCol = if (state.lastHitWasCrit) Color(0xFFFFD54F).copy(alpha = state.hitMarkerAlpha) else Secondary.copy(alpha = state.hitMarkerAlpha)
                        val hmOuter = if (state.lastHitWasCrit) 13.5f else 10f
                        val hmInner = 4f
                        val hmStroke = if (state.lastHitWasCrit) 3.4f else 2.5f
                        drawLine(hmCol, Offset(c.x - hmOuter, c.y - hmOuter), Offset(c.x - hmInner, c.y - hmInner), hmStroke)
                        drawLine(hmCol, Offset(c.x + hmOuter, c.y - hmOuter), Offset(c.x + hmInner, c.y - hmInner), hmStroke)
                        drawLine(hmCol, Offset(c.x - hmOuter, c.y + hmOuter), Offset(c.x - hmInner, c.y + hmInner), hmStroke)
                        drawLine(hmCol, Offset(c.x + hmOuter, c.y + hmOuter), Offset(c.x + hmInner, c.y + hmInner), hmStroke)
                    }
                }
            }
        }

        // Dramatic Boss Intro Breach Banner (freezes cleanly on pause)
        state.bossIntroBanner?.let { intro ->
            val accent = Color(intro.bossType.accentHex)
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = (-68).dp)
                    .graphicsLayer { alpha = intro.alpha }
                    .fillMaxWidth(0.68f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(SurfaceLowest.copy(alpha = 0.94f))
                    .border(2.dp, accent, RoundedCornerShape(4.dp))
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "WARNING // CONTAINMENT BREACH",
                        style = MonoSmall.copy(fontSize = 10.sp, letterSpacing = 2.sp),
                        color = Primary
                    )
                    Text(
                        text = intro.bossType.displayName,
                        fontFamily = ArchivoFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 24.sp,
                        letterSpacing = 2.sp,
                        color = accent
                    )
                    Text(
                        text = "${intro.bossType.subtitle}  •  WEAKPOINT: ${intro.bossType.weakpoint}",
                        style = MonoSmall.copy(fontSize = 9.sp, letterSpacing = 0.8.sp),
                        color = OnBgDark.copy(alpha = 0.86f)
                    )
                }
            }
        }

        // Main safe-area HUD layer
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // === TOP ROW: Wave Counter (L), Boss / Horde Banner (C), Credits & Pause (R) ===
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                // Top-left wave + enemies + room telemetry
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TacticalPanel(
                            containerColor = SurfaceLowest.copy(alpha = 0.85f),
                            padding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("WAVE", style = MonoSmall, color = MutedSteel)
                            Text("%02d".format(state.wave), style = MonoLarge.copy(fontSize = 20.sp), color = OnBgDark)
                        }
                        TacticalPanel(
                            containerColor = SurfaceLowest.copy(alpha = 0.85f),
                            borderColor = if (state.isHordeEvent) Primary else OutlineVariant,
                            padding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(if (state.isHordeEvent) "SWARM" else "HOSTILES", style = MonoSmall, color = MutedSteel)
                            Text("%02d".format(state.enemiesRemaining), style = MonoLarge.copy(fontSize = 20.sp), color = Primary)
                        }
                    }
                    StatusBadge(
                        text = "${state.currentRoomName} // OBJ ${state.objective.completed}/${state.objective.total}",
                        accentColor = Tertiary,
                        containerColor = SurfaceLowest.copy(alpha = 0.82f)
                    )
                    state.lootToast?.let { toast ->
                        StatusBadge(
                            text = toast,
                            accentColor = Secondary,
                            containerColor = SurfaceLowest.copy(alpha = 0.9f)
                        )
                    }
                    // Rolling kill combo & headshot streak pill
                    if (state.comboCount >= 2 || state.headshotStreak >= 2) {
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(SurfaceLowest.copy(alpha = 0.88f))
                                .border(1.dp, if (state.comboCount >= 5) Secondary else Primary.copy(alpha = 0.7f), RoundedCornerShape(3.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("hud_combo_pill"),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (state.comboCount >= 2) {
                                    Text(
                                        text = "${state.comboCount}x COMBO",
                                        style = MonoSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.ExtraBold),
                                        color = Secondary
                                    )
                                    Text(
                                        text = "%.2fx CR".format(state.comboMultiplier).replace(".00", "").replace(".50", ".5"),
                                        style = MonoSmall.copy(fontSize = 9.sp),
                                        color = Tertiary
                                    )
                                }
                                if (state.headshotStreak >= 2) {
                                    Text(
                                        text = "HS×${state.headshotStreak}",
                                        style = MonoSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                        color = Color(0xFFFFD54F)
                                    )
                                }
                            }
                            if (state.comboCount >= 2) {
                                Box(
                                    modifier = Modifier
                                        .width(120.dp)
                                        .height(3.dp)
                                        .background(OutlineVariant.copy(alpha = 0.5f))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(state.comboTimeFraction.coerceIn(0f, 1f))
                                            .height(3.dp)
                                            .background(if (state.comboCount >= 5) Secondary else Primary)
                                    )
                                }
                            }
                        }
                    }
                    // Compact live killfeed (max 3 entries, non-blocking)
                    if (state.killFeed.isNotEmpty()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.testTag("hud_killfeed")
                        ) {
                            state.killFeed.forEach { entry ->
                                val tagCol = when {
                                    entry.isBoss -> Color(0xFFFFD54F)
                                    entry.tag == "PLASMA" -> Color(0xFF42E6FF)
                                    entry.tag == "HEADSHOT" || entry.isCrit -> Secondary
                                    else -> Tertiary
                                }
                                Row(
                                    modifier = Modifier
                                        .graphicsLayer { alpha = entry.alpha }
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(SurfaceLowest.copy(alpha = 0.78f))
                                        .border(1.dp, tagCol.copy(alpha = 0.45f), RoundedCornerShape(2.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = entry.tag,
                                        style = MonoSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.ExtraBold),
                                        color = tagCol
                                    )
                                    Text(
                                        text = entry.label,
                                        style = MonoSmall.copy(fontSize = 8.sp),
                                        color = OnBgDark
                                    )
                                }
                            }
                        }
                    }
                }

                // Top-center: Boss Encounter Bar (Screen 09) OR Horde Event Banner (Screen 10) OR Boss Proximity bar
                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val activeBoss = state.activeBoss
                    when {
                        activeBoss != null -> {
                            TacticalPanel(
                                containerColor = SurfaceLowest.copy(alpha = 0.92f),
                                borderColor = Color(activeBoss.type.accentHex),
                                padding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                                modifier = Modifier.fillMaxWidth(0.92f)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = (if (state.isExtractionAmbush) "EXTRACTION AMBUSH // " else "") +
                                            "${activeBoss.type.displayName} // P${activeBoss.phase}",
                                        fontFamily = ArchivoFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp,
                                        color = Color(activeBoss.type.accentHex)
                                    )
                                    Text(
                                        text = "%,.0f / %,.0f HP".format(activeBoss.hp, activeBoss.maxHp),
                                        style = MonoSmall,
                                        color = OnBgDark
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                SegmentedBar(
                                    fraction = activeBoss.hp / activeBoss.maxHp.coerceAtLeast(1f),
                                    color = Color(activeBoss.type.accentHex),
                                    height = 9.dp
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = (if (activeBoss.isTelegraphing) "WARNING: " else "ABILITY: ") + activeBoss.activeAbilityLabel,
                                        style = MonoSmall.copy(fontSize = 10.sp),
                                        color = if (activeBoss.isTelegraphing) Primary else Secondary
                                    )
                                    Text(
                                        text = "WEAKPOINT: ${activeBoss.type.weakpoint}",
                                        style = MonoSmall.copy(fontSize = 10.sp),
                                        color = MutedSteel
                                    )
                                }
                            }
                            // 5-Boss roster strip from Stitch Screen 09
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                BossType.entries.forEach { b ->
                                    val isCurr = b == activeBoss.type
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(if (isCurr) Color(b.accentHex).copy(alpha = 0.25f) else SurfaceLowest.copy(alpha = 0.7f))
                                            .border(1.dp, if (isCurr) Color(b.accentHex) else OutlineVariant.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = b.displayName.removePrefix("THE "),
                                            style = MonoSmall.copy(fontSize = 9.sp),
                                            color = if (isCurr) OnBgDark else MutedSteel
                                        )
                                    }
                                }
                            }
                        }
                        state.isHordeEvent -> {
                            TacticalPanel(
                                containerColor = PrimaryContainer.copy(alpha = 0.35f),
                                borderColor = Primary,
                                padding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.Warning, contentDescription = null, tint = Primary, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "HORDE INCOMING // %02d:%02d".format(
                                            state.hordeTimeRemainingSec / 60,
                                            state.hordeTimeRemainingSec % 60
                                        ),
                                        fontFamily = ArchivoFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp,
                                        color = Primary
                                    )
                                }
                                Text(
                                    text = "RARE 5% EVENT // SURVIVE FOR +2,500 CR BONUS",
                                    style = MonoSmall.copy(fontSize = 10.sp),
                                    color = OnBgDark
                                )
                            }
                        }
                        else -> {
                            // Subtle Boss Proximity indicator (Stitch Screen 02)
                            TacticalPanel(
                                containerColor = SurfaceLowest.copy(alpha = 0.78f),
                                padding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("BOSS PROXIMITY: ${state.upcomingBossName}", style = MonoSmall.copy(fontSize = 10.sp), color = MutedSteel)
                                    Text("${state.bossProximityPct}%", style = MonoSmall.copy(fontSize = 10.sp), color = Secondary)
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Box(modifier = Modifier.width(190.dp)) {
                                    SegmentedBar(state.bossProximityPct / 100f, SecondaryContainer, height = 4.dp)
                                }
                            }
                        }
                    }

                    state.bossDefeatBanner?.let { banner ->
                        StatusBadge(
                            text = "${banner.bossName} DEFEATED  +${banner.bountyCredits} CR",
                            accentColor = Tertiary,
                            containerColor = SurfaceLowest.copy(alpha = 0.94f),
                            icon = Icons.Filled.CheckCircle
                        )
                    }
                    state.alertBanner?.let { alert ->
                        StatusBadge(
                            text = alert,
                            accentColor = Primary,
                            containerColor = SurfaceLowest.copy(alpha = 0.9f)
                        )
                    }
                }

                // Top-right: Credits, Touch toggle, Pause button, compact minimap
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CreditsChip(state.credits)
                        IconButton(
                            onClick = onToggleTouchHud,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(SurfaceLowest.copy(alpha = 0.85f))
                                .border(1.dp, OutlineVariant, RoundedCornerShape(4.dp))
                                .testTag("hud_toggle_touch")
                        ) {
                            Icon(Icons.Filled.Smartphone, contentDescription = "Toggle Touch HUD", tint = MutedSteel)
                        }
                        IconButton(
                            onClick = onPause,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(SurfaceLowest.copy(alpha = 0.9f))
                                .border(1.dp, Secondary.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                .testTag("hud_pause_button")
                        ) {
                            Icon(Icons.Filled.Pause, contentDescription = "Pause", tint = Secondary)
                        }
                    }
                    if (state.activeTurrets > 0 || state.droneActive) {
                        StatusBadge(
                            text = "TURRET ${state.activeTurrets}/${state.maxTurrets}" + if (state.droneActive) " • DRONE" else "",
                            accentColor = Tertiary,
                            containerColor = SurfaceLowest.copy(alpha = 0.85f),
                            icon = Icons.Filled.CheckCircle
                        )
                    }
                    TacticalRadarMinimap(state = state)
                }
            }

            // === MIDDLE: Contextual Interaction Prompt ===
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                state.interactionPrompt?.let { prompt ->
                    TacticalButton(
                        text = "[E] $prompt",
                        onClick = onInteract,
                        style = TacticalButtonStyle.SECONDARY,
                        tag = "hud_interact_button"
                    )
                }
            }

            // === BOTTOM ROW: Virtual Joystick + Vitals (L), Active Weapon & Action Pad (R) ===
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                // Bottom-left: Joystick + Vitals & Quick Slots
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.settings.showTouchHud) {
                        Box(modifier = Modifier.graphicsLayer { alpha = state.settings.touchOpacity }) {
                            VirtualMoveJoystick(onMove = onMove)
                        }
                    }

                    TacticalPanel(
                        containerColor = SurfaceLowest.copy(alpha = 0.86f),
                        padding = PaddingValues(10.dp),
                        modifier = Modifier.width(208.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Favorite, contentDescription = null, tint = Primary, modifier = Modifier.size(14.dp))
                                Text("VITALS", style = MonoSmall, color = MutedSteel)
                            }
                            Text(
                                text = "${state.hp} / ${state.maxHp}",
                                style = MonoMedium,
                                color = if (state.hp < 35) Primary else OnBgDark
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        SegmentedBar(
                            fraction = state.hp.toFloat() / state.maxHp.coerceAtLeast(1),
                            color = if (state.hp < 35) PrimaryContainer else Tertiary,
                            height = 7.dp
                        )
                        if (state.shield > 0) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Icon(Icons.Filled.Shield, contentDescription = null, tint = Color(0xFF64B5F6), modifier = Modifier.size(12.dp))
                                    Text("SHIELD", style = MonoSmall.copy(fontSize = 10.sp), color = Color(0xFF64B5F6))
                                }
                                Text("${state.shield}", style = MonoSmall.copy(fontSize = 10.sp), color = Color(0xFF64B5F6))
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            QuickSlotButton("[4] MED", "x${state.medkitCount}", Icons.Filled.MedicalServices, state.medkitCount > 0, onUseMedkit, Modifier.weight(1f), "hud_medkit_button")
                            QuickSlotButton("[5] TRAP", "x${state.trapCount}", Icons.Filled.Bolt, state.trapCount > 0, onDeployTrap, Modifier.weight(1f), "hud_trap_button")
                        }
                    }
                }

                // Bottom-right: Weapon readout + Action buttons (Reload, Swap, Sprint, Fire)
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TacticalPanel(
                        containerColor = SurfaceLowest.copy(alpha = 0.88f),
                        padding = PaddingValues(10.dp),
                        modifier = Modifier.width(205.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = weaponDef.name,
                                fontFamily = ArchivoFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = OnBgDark
                            )
                            Text(
                                text = "S${state.activeSlotIndex + 1}",
                                style = MonoSmall,
                                color = Secondary
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (state.isReloading) "RLD" else "%02d".format(activeWeapon.ammoInMag),
                                style = MonoLarge.copy(fontSize = 26.sp),
                                color = if (activeWeapon.ammoInMag <= 4) Primary else OnBgDark
                            )
                            Text(
                                text = "/ ${activeWeapon.reserveAmmo}",
                                style = MonoMedium,
                                color = MutedSteel,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                        if (state.isReloading) {
                            SegmentedBar(state.reloadProgress, Secondary, height = 4.dp)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            QuickSlotButton("RELOAD", "R", Icons.Filled.Refresh, true, onReload, Modifier.weight(1f), "hud_reload_button")
                            QuickSlotButton("SWAP", "Q", Icons.Filled.SwapHoriz, state.secondaryWeapon != null, onSwap, Modifier.weight(1f), "hud_swap_button")
                        }
                    }

                    if (state.settings.showTouchHud) {
                        Column(
                            modifier = Modifier.graphicsLayer { alpha = state.settings.touchOpacity },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Compact ADS & Sprint toggle row above Fire trigger
                            var sprinting by remember { mutableStateOf(false) }
                            LaunchedEffect(state.isAds, state.isPaused) {
                                if (state.isAds || state.isPaused) sprinting = false
                            }
                            DisposableEffect(Unit) {
                                onDispose { onFireChanged(false) }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // ADS Aim-Down-Sights toggle
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(if (state.isAds) SecondaryContainer.copy(alpha = 0.45f) else SurfaceLow.copy(alpha = 0.85f))
                                        .border(1.5.dp, if (state.isAds) Secondary else OutlineVariant, CircleShape)
                                        .clickable {
                                            if (!state.isAds) sprinting = false
                                            onAdsToggle()
                                        }
                                        .testTag("hud_ads_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "ADS",
                                        style = MonoSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                        color = if (state.isAds) Secondary else OnBgDark
                                    )
                                }

                                // Sprint toggle pill
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(if (sprinting && !state.isAds) Tertiary.copy(alpha = 0.35f) else SurfaceLow.copy(alpha = 0.85f))
                                        .border(1.dp, if (sprinting && !state.isAds) Tertiary else OutlineVariant, CircleShape)
                                        .clickable {
                                            sprinting = !sprinting
                                            onSprintChanged(sprinting)
                                        }
                                        .testTag("hud_sprint_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.DirectionsRun, contentDescription = "Sprint", tint = if (sprinting && !state.isAds) Tertiary else OnBgDark, modifier = Modifier.size(22.dp))
                                }
                            }

                            // Circular Fire Trigger
                            Box(
                                modifier = Modifier
                                    .size(78.dp)
                                    .clip(CircleShape)
                                    .background(PrimaryContainer.copy(alpha = 0.88f))
                                    .border(2.dp, Primary.copy(alpha = 0.85f), CircleShape)
                                    .pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val pressed = event.changes.any { it.pressed }
                                                onFireChanged(pressed)
                                            }
                                        }
                                    }
                                    .testTag("hud_fire_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(Icons.Filled.MyLocation, contentDescription = "Fire", tint = OnBgDark, modifier = Modifier.size(26.dp))
                                    Text("FIRE", fontFamily = ArchivoFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = OnBgDark)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VirtualMoveJoystick(onMove: (Float, Float) -> Unit) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    val maxRadius = 46f

    Box(
        modifier = Modifier
            .size(110.dp)
            .clip(CircleShape)
            .background(SurfaceLowest.copy(alpha = 0.62f))
            .border(1.5.dp, OutlineVariant.copy(alpha = 0.85f), CircleShape)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = {
                        knobOffset = Offset.Zero
                        onMove(0f, 0f)
                    },
                    onDragCancel = {
                        knobOffset = Offset.Zero
                        onMove(0f, 0f)
                    }
                ) { change, dragAmount ->
                    change.consume()
                    val next = knobOffset + dragAmount
                    val dist = next.getDistance()
                    knobOffset = if (dist > maxRadius) next * (maxRadius / dist) else next
                    onMove(knobOffset.x / maxRadius, knobOffset.y / maxRadius)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(color = Tertiary.copy(alpha = 0.25f), radius = size.minDimension * 0.34f, style = Stroke(2f))
        }
        Box(
            modifier = Modifier
                .offset { IntOffset(knobOffset.x.roundToInt(), knobOffset.y.roundToInt()) }
                .size(44.dp)
                .clip(CircleShape)
                .background(SurfaceLow.copy(alpha = 0.94f))
                .border(2.dp, Tertiary.copy(alpha = 0.8f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text("MOVE", fontFamily = ArchivoFamily, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = Tertiary)
        }
    }
}

@Composable
private fun QuickSlotButton(
    label: String,
    count: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String = ""
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(if (enabled) SurfaceLow else SurfaceLowest.copy(alpha = 0.5f))
            .border(1.dp, if (enabled) OutlineVariant else OutlineVariant.copy(alpha = 0.25f), RoundedCornerShape(3.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = if (enabled) Secondary else MutedSteel, modifier = Modifier.size(15.dp))
        Column {
            Text(label, style = MonoSmall.copy(fontSize = 9.sp), color = if (enabled) OnBgDark else MutedSteel, maxLines = 1)
            Text(count, style = MonoSmall.copy(fontSize = 9.sp), color = if (enabled) Tertiary else MutedSteel, maxLines = 1)
        }
    }
}
