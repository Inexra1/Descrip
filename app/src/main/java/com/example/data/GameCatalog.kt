package com.example.data

import kotlin.math.pow
import kotlin.math.roundToInt

object GameCatalog {
    val weapons: List<WeaponDef> = listOf(
        WeaponDef(
            id = "p226",
            name = "SIG-P9 SIDEARM",
            category = WeaponCategory.PISTOLS,
            rarity = "STANDARD ISSUE",
            caliberLabel = "9x19MM KINETIC",
            baseDamage = 28f,
            rpm = 420,
            magSize = 15,
            maxReserve = 120,
            reloadSec = 1.25f,
            range = 22f,
            spreadRad = 0.025f,
            price = 0,
            unlockWave = 1,
            upgradeBaseCost = 600,
            colorHex = 0xFF7D858CL,
            description = "Reliable suppressed facility sidearm with rapid handling."
        ),
        WeaponDef(
            id = "mk18",
            name = "MK-18 CARBINE",
            category = WeaponCategory.ASSAULT_RIFLES,
            rarity = "MILITARY RARE",
            caliberLabel = "5.56x45MM NATO",
            baseDamage = 42f,
            rpm = 650,
            magSize = 30,
            maxReserve = 180,
            reloadSec = 1.65f,
            range = 32f,
            spreadRad = 0.022f,
            price = 1400,
            unlockWave = 1,
            upgradeBaseCost = 1000,
            colorHex = 0xFF5D6A73L,
            description = "Balanced containment rifle built for sustained corridor defense."
        ),
        WeaponDef(
            id = "p90",
            name = "P90 TACTICAL SMG",
            category = WeaponCategory.SMGS,
            rarity = "PROTOTYPE",
            caliberLabel = "5.7x28MM PULSE",
            baseDamage = 26f,
            rpm = 880,
            magSize = 50,
            maxReserve = 250,
            reloadSec = 1.75f,
            range = 24f,
            spreadRad = 0.038f,
            price = 1850,
            unlockWave = 2,
            upgradeBaseCost = 1100,
            colorHex = 0xFF4B6B5BL,
            description = "High-capacity submachine unit ideal for Runner and Horde waves."
        ),
        WeaponDef(
            id = "m870",
            name = "M870 BREACHER",
            category = WeaponCategory.SHOTGUNS,
            rarity = "STANDARD ISSUE",
            caliberLabel = "12G SHOCK PELLET",
            baseDamage = 22f,
            rpm = 85,
            magSize = 8,
            maxReserve = 40,
            reloadSec = 1.95f,
            range = 14f,
            pellets = 6,
            spreadRad = 0.095f,
            price = 1100,
            unlockWave = 1,
            upgradeBaseCost = 950,
            colorHex = 0xFF8C6239L,
            description = "Heavy scatter pulse emitter delivering high stagger at close range."
        ),
        WeaponDef(
            id = "ax50",
            name = "AX-50 ANTI-MATERIEL",
            category = WeaponCategory.SNIPER_RIFLES,
            rarity = "MILITARY SPEC",
            caliberLabel = ".50 CAL KINETIC",
            baseDamage = 185f,
            rpm = 55,
            magSize = 5,
            maxReserve = 30,
            reloadSec = 2.25f,
            range = 48f,
            spreadRad = 0.005f,
            price = 3200,
            unlockWave = 3,
            upgradeBaseCost = 1500,
            colorHex = 0xFF6B705CL,
            description = "High-caliber armor-piercing precision rifle for Brutes and Boss weakpoints."
        ),
        WeaponDef(
            id = "xr9",
            name = "XR-9 RAILGUN",
            category = WeaponCategory.SPECIAL,
            rarity = "EXPERIMENTAL",
            caliberLabel = "MAG-COIL ARC",
            baseDamage = 260f,
            rpm = 72,
            magSize = 6,
            maxReserve = 36,
            reloadSec = 2.1f,
            range = 52f,
            spreadRad = 0.004f,
            price = 4200,
            unlockWave = 5,
            upgradeBaseCost = 1800,
            colorHex = 0xFF56A3A6L,
            description = "Sector-04 prototype accelerator discharging non-graphic arc pulses."
        )
    )

    val weaponById: Map<String, WeaponDef> = weapons.associateBy { it.id }

    fun getWeapon(id: String): WeaponDef = weaponById[id] ?: weapons.first()

    fun bossForWave(wave: Int): BossType? {
        if (wave <= 0 || wave % 5 != 0) return null
        val order = BossType.entries
        return order[((wave / 5) - 1) % order.size]
    }

    fun nextBossInfo(wave: Int): Pair<Int, BossType> {
        val nextBossWave = ((wave / 5) + 1) * 5
        val rem = (nextBossWave - wave).coerceAtLeast(1)
        return rem to (bossForWave(nextBossWave) ?: BossType.THE_BRUTE)
    }

    fun bossProximityPct(wave: Int): Int {
        val mod = wave % 5
        return if (mod == 0) 100 else (mod * 20).coerceIn(0, 95)
    }

    /**
     * Escalating medical economy: every repeat purchase increases price exponentially
     * per the Stitch Medical Dispensary (+25% to +50% per tier).
     */
    fun medicalPrice(item: MedicalItemType, purchasedCount: Int): Int {
        val mult = (1f + item.escalationStep).pow(purchasedCount)
        return ((item.basePrice * mult) / 5f).roundToInt() * 5
    }

    fun weaponUpgradeCost(def: WeaponDef, currentLevel: Int): Int {
        return ((def.upgradeBaseCost * (1.0 + (currentLevel - 1) * 0.45)) / 10.0).roundToInt() * 10
    }

    fun effectiveDamage(def: WeaponDef, weaponLevel: Int, globalDamageLevel: Int): Float {
        val weapMult = 1f + (weaponLevel - 1) * 0.16f
        val globalMult = 1f + (globalDamageLevel - 1) * 0.12f
        return def.baseDamage * weapMult * globalMult
    }

    fun effectiveReloadSec(def: WeaponDef, globalReloadLevel: Int): Float {
        val factor = (1f - (globalReloadLevel - 1) * 0.10f).coerceAtLeast(0.55f)
        return def.reloadSec * factor
    }
}
