package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.GameUiSnapshot
import com.example.ui.theme.BioColor
import com.example.ui.theme.MonoSmall
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OnBgDark
import com.example.ui.theme.OutlineVariant
import com.example.ui.theme.Primary
import com.example.ui.theme.PrimaryContainer
import com.example.ui.theme.Secondary
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.SurfaceLowest
import com.example.ui.theme.Tertiary
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

private const val WORLD_MIN_X = -25.5f
private const val WORLD_MAX_X = 25.5f
private const val WORLD_MIN_Z = -21.5f
private const val WORLD_MAX_Z = 21.5f
private const val WORLD_SPAN_X = WORLD_MAX_X - WORLD_MIN_X
private const val WORLD_SPAN_Z = WORLD_MAX_Z - WORLD_MIN_Z

private val WallFillColor = Color(0xFF4F5961)
private val CrateFillColor = Color(0xFF6B7062)
private val ResupplyPipColor = Color(0xFF5BC0DE)
private val DoorLockedColor = Color(0xFFE5484D)
private val DoorOpenColor = Color(0xFF5EB87A)

/**
 * Compact corner radar minimap showing Sector-04 structural walls, doors,
 * objective nodes, resupply crates, toxic hazards, active threats, boss,
 * and the player's live FOV cone. Purely snapshot-driven so it freezes
 * cleanly whenever the simulation is paused.
 */
@Composable
fun TacticalRadarMinimap(
    state: GameUiSnapshot,
    modifier: Modifier = Modifier
) {
    val activeBoss = state.activeBoss
    val borderColor = when {
        activeBoss != null -> Color(activeBoss.type.accentHex).copy(alpha = 0.85f)
        state.isHordeEvent -> Primary.copy(alpha = 0.85f)
        else -> OutlineVariant
    }
    val statusDotColor = when {
        state.isPaused -> Secondary
        activeBoss != null -> Color(activeBoss.type.accentHex)
        state.isHordeEvent -> Primary
        else -> Tertiary
    }
    val headerTag = when {
        state.isPaused -> "HOLD"
        activeBoss != null -> "BOSS"
        state.isHordeEvent -> "SWARM"
        else -> "S-04"
    }

    Column(
        modifier = modifier
            .width(138.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(SurfaceLowest.copy(alpha = 0.88f))
            .border(1.dp, borderColor, RoundedCornerShape(4.dp))
            .testTag("hud_radar_minimap")
    ) {
        // Slim telemetry header strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceHigh.copy(alpha = 0.6f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(statusDotColor)
                )
                Text(
                    text = "RADAR",
                    style = MonoSmall.copy(fontSize = 8.sp, letterSpacing = 0.8.sp),
                    color = OnBgDark
                )
            }
            Text(
                text = headerTag,
                style = MonoSmall.copy(fontSize = 8.sp, letterSpacing = 0.6.sp),
                color = if (activeBoss != null || state.isHordeEvent || state.isPaused) statusDotColor else MutedSteel
            )
        }

        // Map viewport canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .padding(3.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize().clipToBounds()) {
                val scale = min(size.width / WORLD_SPAN_X, size.height / WORLD_SPAN_Z)
                val mapW = WORLD_SPAN_X * scale
                val mapH = WORLD_SPAN_Z * scale
                val offsetX = (size.width - mapW) * 0.5f
                val offsetY = (size.height - mapH) * 0.5f

                fun toX(wx: Float): Float = offsetX + (wx - WORLD_MIN_X) * scale
                fun toY(wz: Float): Float = offsetY + (wz - WORLD_MIN_Z) * scale

                // Subtle background floor sheen + tactical crosshair grid
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF1A2226), Color(0xFF0B0F12)),
                        center = Offset(size.width * 0.5f, size.height * 0.5f),
                        radius = size.maxDimension * 0.72f
                    )
                )

                val gridColor = MutedSteel.copy(alpha = 0.14f)
                val gxStep = 10f
                var gx = -20f
                while (gx <= 20f) {
                    val sx = toX(gx)
                    drawLine(gridColor, Offset(sx, offsetY), Offset(sx, offsetY + mapH), strokeWidth = 0.75f)
                    gx += gxStep
                }
                var gz = -10f
                while (gz <= 10f) {
                    val sy = toY(gz)
                    drawLine(gridColor, Offset(offsetX, sy), Offset(offsetX + mapW, sy), strokeWidth = 0.75f)
                    gz += 10f
                }

                // Toxic hazard pools underneath structures' outlines
                for (hazard in state.minimapHazards) {
                    val hx = toX(hazard.first)
                    val hy = toY(hazard.second)
                    val hr = (hazard.third * scale).coerceAtLeast(3f)
                    drawCircle(
                        color = BioColor.copy(alpha = 0.28f),
                        radius = hr,
                        center = Offset(hx, hy)
                    )
                    drawCircle(
                        color = BioColor.copy(alpha = 0.7f),
                        radius = hr,
                        center = Offset(hx, hy),
                        style = Stroke(width = 1f)
                    )
                }

                // Walls, pillars, and industrial crates
                for (rect in state.minimapWalls) {
                    val left = toX(rect.minX)
                    val top = toY(rect.minZ)
                    val right = toX(rect.maxX)
                    val bottom = toY(rect.maxZ)
                    drawRect(
                        color = if (rect.isCrate) CrateFillColor else WallFillColor,
                        topLeft = Offset(left, top),
                        size = Size((right - left).coerceAtLeast(1.2f), (bottom - top).coerceAtLeast(1.2f))
                    )
                }

                // Interactive blast doors
                for (door in state.minimapDoors) {
                    val left = toX(door.minX)
                    val top = toY(door.minZ)
                    val right = toX(door.maxX)
                    val bottom = toY(door.maxZ)
                    val w = (right - left).coerceAtLeast(2.2f)
                    val h = (bottom - top).coerceAtLeast(2.2f)
                    drawRect(
                        color = if (door.isOpen) DoorOpenColor.copy(alpha = 0.65f) else DoorLockedColor,
                        topLeft = Offset(left, top),
                        size = Size(w, h)
                    )
                }

                // Resupply crates (ready pips)
                for (sup in state.minimapResupply) {
                    if (!sup.third) continue
                    val sx = toX(sup.first)
                    val sy = toY(sup.second)
                    val half = 2.6f
                    drawRect(
                        color = ResupplyPipColor,
                        topLeft = Offset(sx - half, sy - half),
                        size = Size(half * 2f, half * 2f)
                    )
                }

                // Volatile cryo-plasma barrels (chain-blast targets)
                for ((bx, bz) in state.minimapBarrels) {
                    val sx = toX(bx)
                    val sy = toY(bz)
                    drawDiamond(Offset(sx, sy), radius = 3.2f, color = Color(0xFFF59E0B).copy(alpha = 0.88f))
                    drawCircle(color = Color(0xFF42E6FF), radius = 1.6f, center = Offset(sx, sy))
                }

                // Deployed automated turrets (teal = loaded, amber = empty/needs refill)
                for ((tx, tz, hasAmmo) in state.minimapTurrets) {
                    val sx = toX(tx)
                    val sy = toY(tz)
                    val tCol = if (hasAmmo) Color(0xFF4ADE80) else Color(0xFFF59E0B)
                    drawRect(
                        color = tCol,
                        topLeft = Offset(sx - 3.2f, sy - 3.2f),
                        size = Size(6.4f, 6.4f)
                    )
                    drawRect(
                        color = Color.Black.copy(alpha = 0.6f),
                        topLeft = Offset(sx - 3.2f, sy - 3.2f),
                        size = Size(6.4f, 6.4f),
                        style = Stroke(width = 0.9f)
                    )
                }

                // Objective relay markers
                for (obj in state.minimapObjectives) {
                    val ox = toX(obj.x)
                    val oy = toY(obj.z)
                    if (obj.completed) {
                        drawCircle(color = Tertiary.copy(alpha = 0.85f), radius = 2.6f, center = Offset(ox, oy))
                    } else {
                        drawDiamond(Offset(ox, oy), radius = 5.4f, color = Secondary.copy(alpha = 0.25f))
                        drawDiamond(Offset(ox, oy), radius = 3.8f, color = Secondary)
                    }
                }

                // Player FOV cone (drawn beneath threats so dots remain crisp)
                val px = toX(state.minimapPlayerX)
                val py = toY(state.minimapPlayerZ)
                val yaw = state.minimapPlayerYaw
                val activeWeapId = if (state.activeSlotIndex == 1) state.secondaryWeapon?.defId ?: state.primaryWeapon.defId else state.primaryWeapon.defId
                val adsZoomMult = when (activeWeapId) {
                    "ax50" -> 0.44f
                    "mk18", "xr9" -> 0.68f
                    else -> 0.78f
                }
                val effFovDeg = (state.settings.fovDeg * (1f - state.adsBlend * (1f - adsZoomMult))).coerceIn(28f, 120f)
                val vHalfRad = (effFovDeg * 0.5f) * (PI.toFloat() / 180f)
                val halfFovRad = atan(tan(vHalfRad) * state.viewportAspect.coerceIn(1.0f, 2.5f)).coerceAtMost(1.22f)
                val coneLen = 11f * scale
                val leftAngle = yaw - halfFovRad
                val rightAngle = yaw + halfFovRad
                val conePath = Path().apply {
                    moveTo(px, py)
                    lineTo(px + sin(leftAngle) * coneLen, py - cos(leftAngle) * coneLen)
                    lineTo(px + sin(rightAngle) * coneLen, py - cos(rightAngle) * coneLen)
                    close()
                }
                drawPath(
                    path = conePath,
                    brush = Brush.radialGradient(
                        colors = listOf(Tertiary.copy(alpha = 0.34f), Tertiary.copy(alpha = 0.02f)),
                        center = Offset(px, py),
                        radius = coneLen
                    )
                )

                // Subtle local proximity ring around player
                drawCircle(
                    color = Tertiary.copy(alpha = 0.22f),
                    radius = 7f * scale,
                    center = Offset(px, py),
                    style = Stroke(width = 0.8f)
                )

                // Regular enemy threat pips
                for ((ex, ez) in state.minimapEnemies) {
                    val sx = toX(ex)
                    val sy = toY(ez)
                    drawCircle(color = PrimaryContainer, radius = 3.2f, center = Offset(sx, sy))
                    drawCircle(color = Primary, radius = 1.9f, center = Offset(sx, sy))
                }

                // Active boss emblem
                state.minimapBossPos?.let { (bx, bz) ->
                    val bossAccent = activeBoss?.let { Color(it.type.accentHex) } ?: Primary
                    val sx = toX(bx)
                    val sy = toY(bz)
                    drawCircle(
                        color = bossAccent.copy(alpha = 0.3f),
                        radius = 8.5f,
                        center = Offset(sx, sy)
                    )
                    drawCircle(
                        color = bossAccent,
                        radius = 6.2f,
                        center = Offset(sx, sy),
                        style = Stroke(width = 1.4f)
                    )
                    drawDiamond(Offset(sx, sy), radius = 4.2f, color = bossAccent)
                }

                // Player directional chevron arrow
                val fwdX = sin(yaw)
                val fwdY = -cos(yaw)
                val rightX = cos(yaw)
                val rightY = sin(yaw)
                val arrowPath = Path().apply {
                    moveTo(px + fwdX * 5.8f, py + fwdY * 5.8f)
                    lineTo(px - fwdX * 3.8f + rightX * 3.6f, py - fwdY * 3.8f + rightY * 3.6f)
                    lineTo(px - fwdX * 1.6f, py - fwdY * 1.6f)
                    lineTo(px - fwdX * 3.8f - rightX * 3.6f, py - fwdY * 3.8f - rightY * 3.6f)
                    close()
                }
                drawPath(path = arrowPath, color = OnBgDark)
                drawPath(path = arrowPath, color = Tertiary, style = Stroke(width = 1f))

                // Subtle corner reticles inside map viewport
                drawCornerTicks(size.width, size.height, MutedSteel.copy(alpha = 0.55f))
            }

            // North compass tag
            Text(
                text = "N",
                style = MonoSmall.copy(fontSize = 7.sp),
                color = MutedSteel.copy(alpha = 0.8f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 1.dp)
            )
        }
    }
}

private fun DrawScope.drawDiamond(center: Offset, radius: Float, color: Color) {
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + radius, center.y)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - radius, center.y)
        close()
    }
    drawPath(path = path, color = color)
}

private fun DrawScope.drawCornerTicks(w: Float, h: Float, color: Color) {
    val len = 7f
    val stroke = 1.1f
    // Top-left
    drawLine(color, Offset(0f, 0f), Offset(len, 0f), stroke)
    drawLine(color, Offset(0f, 0f), Offset(0f, len), stroke)
    // Top-right
    drawLine(color, Offset(w, 0f), Offset(w - len, 0f), stroke)
    drawLine(color, Offset(w, 0f), Offset(w, len), stroke)
    // Bottom-left
    drawLine(color, Offset(0f, h), Offset(len, h), stroke)
    drawLine(color, Offset(0f, h), Offset(0f, h - len), stroke)
    // Bottom-right
    drawLine(color, Offset(w, h), Offset(w - len, h), stroke)
    drawLine(color, Offset(w, h), Offset(w, h - len), stroke)
}
