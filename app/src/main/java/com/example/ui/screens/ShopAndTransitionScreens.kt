package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Upgrade
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DefenseItemType
import com.example.data.GameCatalog
import com.example.data.GameUiSnapshot
import com.example.data.MedicalItemType
import com.example.ui.components.CreditsChip
import com.example.ui.components.ScreenHeaderBar
import com.example.ui.components.StatusBadge
import com.example.ui.components.TacticalButton
import com.example.ui.components.TacticalButtonStyle
import com.example.ui.components.TacticalPanel
import com.example.ui.theme.ArchivoFamily
import com.example.ui.theme.BgDark
import com.example.ui.theme.MonoLarge
import com.example.ui.theme.MonoMedium
import com.example.ui.theme.MonoSmall
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.OnBgDark
import com.example.ui.theme.Primary
import com.example.ui.theme.Secondary
import com.example.ui.theme.SurfaceLow
import com.example.ui.theme.SurfaceLowest
import com.example.ui.theme.Tertiary

@Composable
fun WaveTransitionScreen(
    state: GameUiSnapshot,
    onOpenShop: () -> Unit,
    onStartNextWave: () -> Unit
) {
    BackHandler { onOpenShop() }
    val summary = state.waveSummary

    Box(modifier = Modifier.fillMaxSize().background(BgDark)) {
        Image(
            painter = painterResource(R.drawable.bg_wave_bay),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(modifier = Modifier.fillMaxSize().background(SurfaceLowest.copy(alpha = 0.84f)))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    StatusBadge("SECTOR-04 PERIMETER SECURED", Tertiary, showDot = true)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "WAVE %02d CLEARED".format(summary?.waveCleared ?: state.wave),
                        style = MaterialTheme.typography.displayMedium,
                        color = OnBgDark
                    )
                }
                CreditsChip(state.credits)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryBox("DEFEATED", "${summary?.zombiesDefeated ?: 0}", OnBgDark, Modifier.weight(1f))
                SummaryBox("CREDITS EARNED", "+%,d CR".format(summary?.creditsEarned ?: 0), Secondary, Modifier.weight(1f))
                SummaryBox("ACCURACY", "%.1f%%".format(summary?.accuracyPct ?: 100f), Tertiary, Modifier.weight(1f))
                SummaryBox("GRADE", summary?.grade ?: "S-RANK", Primary, Modifier.weight(1f))
            }

            TacticalPanel(borderColor = Secondary.copy(alpha = 0.6f), padding = PaddingValues(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "INCOMING: WAVE %02d".format(summary?.nextWave ?: (state.wave + 1)),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    StatusBadge(
                        text = "BOSS IN ${summary?.wavesUntilBoss ?: 1} WAVE(S): ${summary?.nextBossName ?: "THE BRUTE"}",
                        accentColor = Primary,
                        icon = Icons.Filled.Flag
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(summary?.nextThreatNote ?: "Threat scaling increasing.", style = MaterialTheme.typography.bodyMedium, color = MutedSteel)
                summary?.bonusNote?.let {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(it, style = MonoSmall, color = Tertiary)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                TacticalButton(
                    text = "OPEN PREPARATION SHOP",
                    onClick = onOpenShop,
                    style = TacticalButtonStyle.SECONDARY,
                    icon = Icons.Filled.Storefront,
                    tag = "transition_open_shop_button",
                    modifier = Modifier.weight(1f)
                )
                TacticalButton(
                    text = "START WAVE %02d".format(summary?.nextWave ?: (state.wave + 1)),
                    onClick = onStartNextWave,
                    style = TacticalButtonStyle.PRIMARY,
                    icon = Icons.Filled.PlayArrow,
                    tag = "transition_next_wave_button",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SummaryBox(label: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    TacticalPanel(modifier = modifier, padding = PaddingValues(12.dp)) {
        Text(label, style = MonoSmall, color = MutedSteel)
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, style = MonoLarge.copy(fontSize = 20.sp), color = color)
    }
}

@Composable
fun PreparationShopScreen(
    state: GameUiSnapshot,
    onOpenArmory: () -> Unit,
    onOpenMedical: () -> Unit,
    onOpenDefense: () -> Unit,
    onRefillAmmo: () -> Unit,
    onUpgradeDamage: () -> Unit,
    onUpgradeReload: () -> Unit,
    onReadyNextWave: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val nextWave = (state.waveSummary?.nextWave) ?: (state.wave + 1)
    val dmgCost = 900 + (state.damageUpgradeLevel - 1) * 450
    val rldCost = 750 + (state.reloadUpgradeLevel - 1) * 400

    Box(modifier = Modifier.fillMaxSize().background(BgDark)) {
        Image(
            painter = painterResource(R.drawable.bg_prep_shop),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(modifier = Modifier.fillMaxSize().background(SurfaceLowest.copy(alpha = 0.87f)))

        Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            ScreenHeaderBar(
                title = "FIELD SUPPLY TERMINAL",
                subtitle = "Prepare loadout, ammo, escalating medical stock, defenses, and upgrades before Wave %02d.".format(nextWave),
                onBack = onBack,
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CreditsChip(state.credits)
                        TacticalButton(
                            text = "READY: WAVE %02d".format(nextWave),
                            onClick = onReadyNextWave,
                            style = TacticalButtonStyle.PRIMARY,
                            icon = Icons.Filled.PlayArrow,
                            tag = "shop_ready_wave_button"
                        )
                    }
                }
            )

            Row(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Main terminal tiles
                Column(
                    modifier = Modifier
                        .weight(1.4f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TacticalPanel(modifier = Modifier.weight(1f)) {
                            StatusBadge("ARMORY & LOADOUT", Tertiary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Buy, swap, and upgrade primary/secondary firearms.", style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                            Spacer(modifier = Modifier.height(8.dp))
                            TacticalButton("OPEN ARMORY", onOpenArmory, style = TacticalButtonStyle.TERTIARY, modifier = Modifier.fillMaxWidth(), tag = "shop_armory_button")
                        }
                        TacticalPanel(modifier = Modifier.weight(1f)) {
                            val pd = GameCatalog.getWeapon(state.primaryWeapon.defId)
                            val priNeedsAmmo = state.primaryWeapon.ammoInMag < pd.magSize || state.primaryWeapon.reserveAmmo < pd.maxReserve
                            val secNeedsAmmo = state.secondaryWeapon?.let {
                                val sd = GameCatalog.getWeapon(it.defId)
                                it.ammoInMag < sd.magSize || it.reserveAmmo < sd.maxReserve
                            } ?: false
                            val needsAmmo = priNeedsAmmo || secNeedsAmmo
                            StatusBadge("AMMUNITION", Secondary, icon = Icons.Filled.Bolt)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Refills both equipped magazines and full reserve ammo.", style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                            Spacer(modifier = Modifier.height(8.dp))
                            TacticalButton(
                                text = if (needsAmmo) "REFILL ALL — 240 CR" else "AMMO FULL",
                                onClick = onRefillAmmo,
                                style = TacticalButtonStyle.SECONDARY,
                                enabled = needsAmmo && state.credits >= 240,
                                modifier = Modifier.fillMaxWidth(),
                                tag = "shop_refill_ammo_button"
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TacticalPanel(modifier = Modifier.weight(1f)) {
                            StatusBadge("MEDICAL // ESCALATING", Primary, icon = Icons.Filled.MedicalServices)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Medkits, over-heal shield, Max HP & passive regen.", style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                            Spacer(modifier = Modifier.height(8.dp))
                            TacticalButton("MEDICAL SHOP", onOpenMedical, style = TacticalButtonStyle.PRIMARY, modifier = Modifier.fillMaxWidth(), tag = "shop_medical_button")
                        }
                        TacticalPanel(modifier = Modifier.weight(1f)) {
                            StatusBadge("DEFENSE EQUIPMENT", Tertiary, icon = Icons.Filled.Security)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Turrets (${state.activeTurrets}/${state.maxTurrets}), Traps, Barricades, Drone, Shield.", style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                            Spacer(modifier = Modifier.height(8.dp))
                            TacticalButton("DEFENSE SHOP", onOpenDefense, style = TacticalButtonStyle.GHOST, modifier = Modifier.fillMaxWidth(), tag = "shop_defense_button")
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TacticalButton(
                            text = if (state.damageUpgradeLevel >= 5) "DAMAGE MAXED" else "DAMAGE LVL ${state.damageUpgradeLevel + 1} — %,d CR".format(dmgCost),
                            onClick = onUpgradeDamage,
                            style = TacticalButtonStyle.GHOST,
                            icon = Icons.Filled.Upgrade,
                            enabled = state.damageUpgradeLevel < 5 && state.credits >= dmgCost,
                            modifier = Modifier.weight(1f)
                        )
                        TacticalButton(
                            text = if (state.reloadUpgradeLevel >= 4) "RELOAD MAXED" else "RELOAD LVL ${state.reloadUpgradeLevel + 1} — %,d CR".format(rldCost),
                            onClick = onUpgradeReload,
                            style = TacticalButtonStyle.GHOST,
                            icon = Icons.Filled.Upgrade,
                            enabled = state.reloadUpgradeLevel < 4 && state.credits >= rldCost,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Right loadout sidebar + Escalation Rule
                TacticalPanel(
                    modifier = Modifier
                        .weight(0.7f)
                        .verticalScroll(rememberScrollState()),
                    containerColor = SurfaceLow.copy(alpha = 0.96f)
                ) {
                    Text("EQUIPPED LOADOUT", style = MaterialTheme.typography.headlineSmall, color = OnBgDark)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("PRIMARY [1]", style = MonoSmall, color = Tertiary)
                    Text(GameCatalog.getWeapon(state.primaryWeapon.defId).name, fontFamily = ArchivoFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = OnBgDark)
                    Text("${state.primaryWeapon.ammoInMag}/${state.primaryWeapon.reserveAmmo}", style = MonoSmall, color = MutedSteel)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("SECONDARY [2]", style = MonoSmall, color = Secondary)
                    Text(state.secondaryWeapon?.let { GameCatalog.getWeapon(it.defId).name } ?: "EMPTY", fontFamily = ArchivoFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = OnBgDark)
                    Spacer(modifier = Modifier.height(12.dp))
                    StatusBadge("SUPPLY ESCALATION RULE", Secondary, icon = Icons.AutoMirrored.Filled.TrendingUp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(stringResource(R.string.escalation_rule), style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                }
            }
        }
    }
}

@Composable
fun MedicalShopScreen(
    state: GameUiSnapshot,
    onBuy: (MedicalItemType) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    Column(
        modifier = Modifier.fillMaxSize().background(BgDark).windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        ScreenHeaderBar(
            title = "MEDICAL DISPENSARY",
            subtitle = "Every repeat purchase of the same medical item escalates cost (+25% to +50%).",
            onBack = onBack,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge("${state.hp} / ${state.maxHp} HP", Primary, icon = Icons.Filled.Favorite)
                    CreditsChip(state.credits)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(MedicalItemType.entries) { item ->
                val bought = state.medicalPurchases[item] ?: 0
                val currPrice = GameCatalog.medicalPrice(item, bought)
                val nextPrice = GameCatalog.medicalPrice(item, bought + 1)
                val maxed = bought >= item.maxPurchases
                val pctEscalated = if (bought == 0) 0 else ((currPrice - item.basePrice) * 100 / item.basePrice)

                TacticalPanel(
                    borderColor = if (bought > 0) Secondary.copy(alpha = 0.6f) else com.example.ui.theme.OutlineVariant,
                    padding = PaddingValues(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                StatusBadge(item.badge, Tertiary)
                                StatusBadge(
                                    text = if (bought == 0) "BASE PRICE" else "BOUGHT ${bought}x (+$pctEscalated%)",
                                    accentColor = if (bought == 0) MutedSteel else Secondary
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(item.title, style = MaterialTheme.typography.headlineSmall, color = OnBgDark)
                            Text(item.description, style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = if (maxed) "MAX LEVEL REACHED (${item.maxPurchases}/${item.maxPurchases})" else "BASE: %,d CR   //   NEXT: %,d CR".format(item.basePrice, nextPrice),
                                style = MonoSmall,
                                color = if (maxed) Tertiary else Secondary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        val medDisabledLabel = when {
                            maxed -> "MAXED"
                            item == MedicalItemType.ADVANCED_MEDKIT && state.hp >= state.maxHp && !state.toxicExposure -> "FULL HP"
                            item == MedicalItemType.HEALTH_BOOSTER && state.shield >= state.maxShield -> "FULL SHIELD"
                            else -> null
                        }
                        TacticalButton(
                            text = medDisabledLabel ?: "BUY — %,d CR".format(currPrice),
                            onClick = { onBuy(item) },
                            style = TacticalButtonStyle.PRIMARY,
                            enabled = medDisabledLabel == null && state.credits >= currPrice,
                            tag = "med_buy_${item.name.lowercase()}"
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DefenseShopScreen(
    state: GameUiSnapshot,
    onBuy: (DefenseItemType) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    Column(
        modifier = Modifier.fillMaxSize().background(BgDark).windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        ScreenHeaderBar(
            title = "DEFENSIVE EQUIPMENT",
            subtitle = "Deploy perimeter fortifications and automated support units in Sector-04.",
            onBack = onBack,
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge("TURRETS ${state.activeTurrets}/${state.maxTurrets}", Tertiary)
                    CreditsChip(state.credits)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(DefenseItemType.entries) { item ->
                val disabledReason = when (item) {
                    DefenseItemType.AUTOMATED_TURRET -> if (state.activeTurrets >= state.maxTurrets) "LIMIT REACHED" else null
                    DefenseItemType.SUPPORT_DRONE -> if (state.droneActive) "ACTIVE" else null
                    DefenseItemType.PORTABLE_SHIELD -> if (state.shield >= state.maxShield) "FULL SHIELD" else null
                    DefenseItemType.REINFORCED_BARRICADE -> if (state.allBarricadesFull) "FULL INTEGRITY" else null
                    else -> null
                }
                TacticalPanel(padding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            StatusBadge(item.badge, Tertiary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(item.title, style = MaterialTheme.typography.headlineSmall, color = OnBgDark)
                            Text(item.description, style = MaterialTheme.typography.bodySmall, color = MutedSteel)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        TacticalButton(
                            text = disabledReason ?: "DEPLOY — %,d CR".format(item.price),
                            onClick = { onBuy(item) },
                            style = TacticalButtonStyle.SECONDARY,
                            enabled = disabledReason == null && state.credits >= item.price,
                            tag = "def_buy_${item.name.lowercase()}"
                        )
                    }
                }
            }
        }
    }
}
