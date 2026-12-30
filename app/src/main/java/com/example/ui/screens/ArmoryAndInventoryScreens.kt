package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backpack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Upgrade
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.GameCatalog
import com.example.data.GameUiSnapshot
import com.example.data.WeaponCategory
import com.example.ui.components.CreditsChip
import com.example.ui.components.ScreenHeaderBar
import com.example.ui.components.StatRow
import com.example.ui.components.StatusBadge
import com.example.ui.components.TacticalButton
import com.example.ui.components.TacticalButtonStyle
import com.example.ui.components.TacticalPanel
import com.example.ui.components.TacticalTabPill
import com.example.ui.theme.ArchivoFamily
import com.example.ui.theme.BgDark
import com.example.ui.theme.MonoMedium
import com.example.ui.theme.MonoSmall
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OnBgDark
import com.example.ui.theme.OutlineVariant
import com.example.ui.theme.Primary
import com.example.ui.theme.Secondary
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.SurfaceLow
import com.example.ui.theme.SurfaceLowest
import com.example.ui.theme.Tertiary

@Composable
fun WeaponArmoryScreen(
    state: GameUiSnapshot,
    onBuyOrEquip: (String, Boolean) -> Unit,
    onUpgrade: (String) -> Unit,
    onOpenBackpack: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    var selectedCategory by remember { mutableStateOf<WeaponCategory?>(null) }
    var selectedWeaponId by remember { mutableStateOf(state.primaryWeapon.defId) }

    val filtered = remember(selectedCategory) {
        if (selectedCategory == null) GameCatalog.weapons else GameCatalog.weapons.filter { it.category == selectedCategory }
    }
    val selectedDef = GameCatalog.getWeapon(selectedWeaponId)
    val ownedState = state.ownedWeapons.firstOrNull { it.defId == selectedWeaponId }
    val isPrimary = state.primaryWeapon.defId == selectedWeaponId
    val isSecondary = state.secondaryWeapon?.defId == selectedWeaponId
    val isLocked = ownedState == null && state.wave < selectedDef.unlockWave
    val effDamage = GameCatalog.effectiveDamage(selectedDef, ownedState?.level ?: 1, state.damageUpgradeLevel)
    val effReload = GameCatalog.effectiveReloadSec(selectedDef, state.reloadUpgradeLevel)
    val upgradeCost = ownedState?.let { GameCatalog.weaponUpgradeCost(selectedDef, it.level) } ?: 0

    Box(modifier = Modifier.fillMaxSize().background(BgDark)) {
        Image(
            painter = painterResource(R.drawable.bg_armory),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(modifier = Modifier.fillMaxSize().background(SurfaceLowest.copy(alpha = 0.86f)))

        Column(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            ScreenHeaderBar(
                title = "WEAPON ARMORY",
                subtitle = "Equip 2 active weapons. Additional owned firearms store in your backpack.",
                onBack = onBack,
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CreditsChip(state.credits)
                        TacticalButton(
                            text = "BACKPACK (${state.backpack.size})",
                            onClick = onOpenBackpack,
                            style = TacticalButtonStyle.GHOST,
                            icon = Icons.Filled.Backpack,
                            tag = "armory_backpack_button"
                        )
                    }
                }
            )

            // Category filter tabs (6 Stitch categories + ALL)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TacticalTabPill("ALL", selectedCategory == null, { selectedCategory = null })
                WeaponCategory.entries.forEach { cat ->
                    TacticalTabPill(
                        label = cat.label,
                        selected = selectedCategory == cat,
                        onClick = {
                            selectedCategory = cat
                            val nextList = GameCatalog.weapons.filter { it.category == cat }
                            if (nextList.none { it.id == selectedWeaponId }) {
                                nextList.firstOrNull()?.let { selectedWeaponId = it.id }
                            }
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Left: Weapon list
                LazyColumn(
                    modifier = Modifier.weight(0.95f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(filtered, key = { it.id }) { def ->
                        val owned = state.ownedWeapons.firstOrNull { it.defId == def.id }
                        val sel = def.id == selectedWeaponId
                        val pri = state.primaryWeapon.defId == def.id
                        val sec = state.secondaryWeapon?.defId == def.id
                        val locked = owned == null && state.wave < def.unlockWave

                        TacticalPanel(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedWeaponId = def.id },
                            containerColor = if (sel) SurfaceHigh.copy(alpha = 0.96f) else SurfaceLow.copy(alpha = 0.9f),
                            borderColor = if (sel) Primary else if (pri || sec) Tertiary.copy(alpha = 0.55f) else OutlineVariant,
                            padding = PaddingValues(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = def.name,
                                        fontFamily = ArchivoFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = if (locked) MutedSteel else OnBgDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = def.caliberLabel,
                                        style = MonoSmall.copy(fontSize = 10.sp),
                                        color = MutedSteel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                when {
                                    pri -> StatusBadge("PRIMARY [1]", Tertiary)
                                    sec -> StatusBadge("SECONDARY [2]", Secondary)
                                    owned != null -> StatusBadge("LVL 0${owned.level}", OnBgDark)
                                    locked -> StatusBadge("W${def.unlockWave}", MutedSteel, icon = Icons.Filled.Lock)
                                    else -> Text("%,d CR".format(def.price), style = MonoMedium, color = Secondary)
                                }
                            }
                        }
                    }
                }

                // Right: Inspection & Upgrade panel
                TacticalPanel(
                    modifier = Modifier.weight(1.15f).fillMaxHeight().padding(bottom = 12.dp),
                    containerColor = SurfaceLow.copy(alpha = 0.95f),
                    padding = PaddingValues(14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = selectedDef.name,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = OnBgDark,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${selectedDef.category.label} // ${selectedDef.caliberLabel}",
                                    style = MonoSmall,
                                    color = Secondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (ownedState != null) {
                                StatusBadge("LVL 0${ownedState.level} / 05", Tertiary)
                            } else if (isLocked) {
                                StatusBadge("UNLOCKS WAVE ${selectedDef.unlockWave}", Primary, icon = Icons.Filled.Lock)
                            } else {
                                StatusBadge("AVAILABLE", Secondary)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(selectedDef.description, style = MaterialTheme.typography.bodyMedium, color = MutedSteel)
                        Spacer(modifier = Modifier.height(10.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatRow(
                                "DAMAGE",
                                "${effDamage.toInt()}" + if (selectedDef.pellets > 1) " x${selectedDef.pellets}" else "",
                                (effDamage / 280f).coerceIn(0.1f, 1f),
                                Primary,
                                deltaText = if (ownedState != null && ownedState.level > 1) "+${(ownedState.level - 1) * 16}%" else null
                            )
                            StatRow("FIRING RATE", "${selectedDef.rpm} RPM", (selectedDef.rpm / 950f).coerceIn(0.1f, 1f), Secondary)
                            StatRow("MAGAZINE CAPACITY", "${selectedDef.magSize} RDS", (selectedDef.magSize / 50f).coerceIn(0.1f, 1f), Tertiary)
                            StatRow("RELOAD SPEED", "%.2f SEC".format(effReload), (1f - (effReload / 3.0f)).coerceIn(0.1f, 1f), Color(0xFF64B5F6))
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        when {
                            isLocked -> {
                                TacticalButton("LOCKED UNTIL WAVE ${selectedDef.unlockWave}", {}, enabled = false, modifier = Modifier.fillMaxWidth())
                            }
                            ownedState == null -> {
                                TacticalButton(
                                    text = "BUY & EQUIP — %,d CR".format(selectedDef.price),
                                    onClick = { onBuyOrEquip(selectedDef.id, state.secondaryWeapon == null) },
                                    style = TacticalButtonStyle.PRIMARY,
                                    enabled = state.credits >= selectedDef.price,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            else -> {
                                TacticalButton(
                                    text = if (isPrimary) "EQUIPPED [1]" else "EQUIP PRIMARY",
                                    onClick = { onBuyOrEquip(selectedDef.id, false) },
                                    style = if (isPrimary) TacticalButtonStyle.TERTIARY else TacticalButtonStyle.GHOST,
                                    enabled = !isPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                TacticalButton(
                                    text = if (isSecondary) "EQUIPPED [2]" else "EQUIP SECONDARY",
                                    onClick = { onBuyOrEquip(selectedDef.id, true) },
                                    style = if (isSecondary) TacticalButtonStyle.SECONDARY else TacticalButtonStyle.GHOST,
                                    enabled = !isSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    if (ownedState != null && ownedState.level < 5) {
                        Spacer(modifier = Modifier.height(6.dp))
                        TacticalButton(
                            text = "UPGRADE LVL 0${ownedState.level + 1} — %,d CR".format(upgradeCost),
                            onClick = { onUpgrade(selectedDef.id) },
                            style = TacticalButtonStyle.SECONDARY,
                            icon = Icons.Filled.Upgrade,
                            enabled = state.credits >= upgradeCost,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InventoryBackpackScreen(
    state: GameUiSnapshot,
    onSwapSlots: () -> Unit,
    onUnequipSecondary: () -> Unit,
    onEquipWeapon: (String, Boolean) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val priDef = GameCatalog.getWeapon(state.primaryWeapon.defId)
    val secDef = state.secondaryWeapon?.let { GameCatalog.getWeapon(it.defId) }

    Box(modifier = Modifier.fillMaxSize().background(BgDark)) {
        Image(
            painter = painterResource(R.drawable.bg_armory),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(modifier = Modifier.fillMaxSize().background(SurfaceLowest.copy(alpha = 0.88f)))

        Column(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            ScreenHeaderBar(
                title = "FIELD INVENTORY & BACKPACK",
                subtitle = "Two active combat slots. Exchange or unequip weapons from backpack storage.",
                onBack = onBack,
                trailing = { CreditsChip(state.credits) }
            )

            Row(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Active equipped slots
                Column(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("ACTIVE EQUIPPED SLOTS (${if (secDef != null) 2 else 1} / 2)", style = MonoSmall, color = MutedSteel)
                    TacticalPanel(borderColor = Tertiary) {
                        StatusBadge("PRIMARY SLOT [1] // ${priDef.rarity}", Tertiary)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(priDef.name, style = MaterialTheme.typography.headlineSmall, color = OnBgDark)
                        Text(
                            "AMMO: ${state.primaryWeapon.ammoInMag}/${state.primaryWeapon.reserveAmmo}  //  LVL 0${state.primaryWeapon.level}",
                            style = MonoSmall,
                            color = Secondary
                        )
                    }
                    TacticalPanel(borderColor = if (secDef != null) Secondary else OutlineVariant) {
                        StatusBadge("SECONDARY SLOT [2]", if (secDef != null) Secondary else MutedSteel)
                        Spacer(modifier = Modifier.height(6.dp))
                        val secState = state.secondaryWeapon
                        if (secState != null) {
                            val activeSecDef = GameCatalog.getWeapon(secState.defId)
                            Text(activeSecDef.name, style = MaterialTheme.typography.headlineSmall, color = OnBgDark)
                            Text(
                                "AMMO: ${secState.ammoInMag}/${secState.reserveAmmo}  //  LVL 0${secState.level}",
                                style = MonoSmall,
                                color = Secondary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TacticalButton("EXCHANGE", onSwapSlots, style = TacticalButtonStyle.GHOST, icon = Icons.Filled.SwapHoriz, modifier = Modifier.weight(1f))
                                TacticalButton("UNEQUIP", onUnequipSecondary, style = TacticalButtonStyle.GHOST, modifier = Modifier.weight(1f))
                            }
                        } else {
                            Text("EMPTY SLOT", style = MaterialTheme.typography.headlineSmall, color = MutedSteel)
                            Text("Select a stored weapon from your backpack to equip.", style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                        }
                    }
                }

                // Backpack storage list
                Column(modifier = Modifier.weight(1.15f)) {
                    Text("BACKPACK STORAGE (${state.backpack.size} / 12 SLOTS)", style = MonoSmall, color = MutedSteel)
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.backpack, key = { it.id }) { item ->
                            TacticalPanel(padding = PaddingValues(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.kind, style = MonoSmall.copy(fontSize = 10.sp), color = Secondary)
                                        Text(item.title, fontFamily = ArchivoFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = OnBgDark)
                                        Text(item.description, style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusBadge(item.quantityLabel, Tertiary)
                                        if (item.weaponDefId != null) {
                                            TacticalButton(
                                                text = "EQUIP",
                                                onClick = { onEquipWeapon(item.weaponDefId, secDef == null) },
                                                style = TacticalButtonStyle.PRIMARY
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
