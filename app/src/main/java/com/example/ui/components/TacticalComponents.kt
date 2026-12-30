package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.ArchivoFamily
import com.example.ui.theme.MonoMedium
import com.example.ui.theme.MonoSmall
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OnBgDark
import com.example.ui.theme.OnPrimaryContainer
import com.example.ui.theme.OnTertiaryContainer
import com.example.ui.theme.OutlineVariant
import com.example.ui.theme.PrimaryContainer
import com.example.ui.theme.Secondary
import com.example.ui.theme.SecondaryContainer
import com.example.ui.theme.SubtleBorder
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.SurfaceHighest
import com.example.ui.theme.SurfaceLow
import com.example.ui.theme.SurfaceLowest
import com.example.ui.theme.SurfaceMid
import com.example.ui.theme.Tertiary
import com.example.ui.theme.TertiaryContainer

enum class TacticalButtonStyle { PRIMARY, SECONDARY, TERTIARY, GHOST }

@Composable
fun TacticalPanel(
    modifier: Modifier = Modifier,
    containerColor: Color = SurfaceLow.copy(alpha = 0.94f),
    borderColor: Color = OutlineVariant,
    borderWidth: Dp = 1.dp,
    padding: PaddingValues = PaddingValues(12.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(4.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(containerColor)
            .border(borderWidth, borderColor, shape)
            .padding(padding),
        content = content
    )
}

@Composable
fun TacticalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: TacticalButtonStyle = TacticalButtonStyle.PRIMARY,
    icon: ImageVector? = null,
    badge: String? = null,
    enabled: Boolean = true,
    tag: String = ""
) {
    val shape = RoundedCornerShape(4.dp)
    val bg = when {
        !enabled -> SurfaceHigh.copy(alpha = 0.5f)
        style == TacticalButtonStyle.PRIMARY -> PrimaryContainer
        style == TacticalButtonStyle.SECONDARY -> SecondaryContainer
        style == TacticalButtonStyle.TERTIARY -> TertiaryContainer
        else -> SurfaceMid.copy(alpha = 0.9f)
    }
    val borderCol = when {
        !enabled -> SubtleBorder
        style == TacticalButtonStyle.PRIMARY -> Color(0xFFEF5350).copy(alpha = 0.7f)
        style == TacticalButtonStyle.SECONDARY -> Secondary.copy(alpha = 0.6f)
        style == TacticalButtonStyle.TERTIARY -> Tertiary.copy(alpha = 0.5f)
        else -> OutlineVariant
    }
    val fg = when {
        !enabled -> MutedSteel.copy(alpha = 0.6f)
        style == TacticalButtonStyle.PRIMARY -> OnPrimaryContainer
        style == TacticalButtonStyle.SECONDARY -> Color(0xFFFFF3E0)
        style == TacticalButtonStyle.TERTIARY -> OnTertiaryContainer
        else -> OnBgDark
    }

    val taggedMod = if (tag.isNotEmpty()) modifier.testTag(tag) else modifier
    Box(
        modifier = taggedMod
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, borderCol, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = text.uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (badge != null) {
                Spacer(modifier = Modifier.width(2.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(2.dp))
                        .background(SurfaceLowest.copy(alpha = 0.55f))
                        .border(1.dp, fg.copy(alpha = 0.25f), RoundedCornerShape(2.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badge.uppercase(),
                        style = MonoSmall.copy(fontSize = 10.sp),
                        color = fg.copy(alpha = 0.9f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun StatusBadge(
    text: String,
    accentColor: Color,
    containerColor: Color = accentColor.copy(alpha = 0.16f),
    icon: ImageVector? = null,
    showDot: Boolean = false,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(2.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(containerColor)
            .border(1.dp, accentColor.copy(alpha = 0.55f), shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
        }
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            text = text.uppercase(),
            style = MonoSmall.copy(fontWeight = FontWeight.Bold),
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun CreditsChip(
    credits: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(SurfaceLowest.copy(alpha = 0.9f))
            .border(1.dp, Secondary.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Payments,
            contentDescription = "Credits",
            tint = Secondary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = "%,d CR".format(credits),
            style = MonoMedium.copy(fontWeight = FontWeight.Bold),
            color = Secondary,
            maxLines = 1
        )
    }
}

@Composable
fun ScreenHeaderBar(
    title: String,
    subtitle: String? = null,
    onBack: () -> Unit,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceLowest.copy(alpha = 0.94f))
            .border(1.dp, OutlineVariant.copy(alpha = 0.6f))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("header_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = OnBgDark
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.headlineMedium,
                color = OnBgDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedSteel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        trailing()
    }
}

@Composable
fun SegmentedBar(
    fraction: Float,
    color: Color,
    trackColor: Color = SurfaceHighest,
    height: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(2.dp))
            .background(trackColor)
            .border(1.dp, OutlineVariant.copy(alpha = 0.35f), RoundedCornerShape(2.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(clamped)
                .height(height)
                .background(color)
        )
    }
}

@Composable
fun TacticalTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    tag: String = ""
) {
    val bg = if (selected) PrimaryContainer else SurfaceHigh
    val border = if (selected) Color(0xFFEF5350).copy(alpha = 0.7f) else SubtleBorder
    val fg = if (selected) OnPrimaryContainer else MutedSteel
    val mod = if (tag.isNotEmpty()) Modifier.testTag(tag) else Modifier
    Surface(
        onClick = onClick,
        color = bg,
        shape = RoundedCornerShape(4.dp),
        modifier = mod
            .heightIn(min = 48.dp)
            .border(1.dp, border, RoundedCornerShape(4.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            }
            Text(
                text = label.uppercase(),
                fontFamily = ArchivoFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                letterSpacing = 0.7.sp,
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
fun StatRow(
    label: String,
    valueText: String,
    fraction: Float,
    color: Color = Tertiary,
    deltaText: String? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label.uppercase(), style = MonoSmall, color = MutedSteel)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(valueText, style = MonoMedium, color = OnBgDark)
                if (deltaText != null) {
                    Text(deltaText, style = MonoSmall, color = Tertiary)
                }
            }
        }
        SegmentedBar(fraction = fraction, color = color, height = 6.dp)
    }
}
