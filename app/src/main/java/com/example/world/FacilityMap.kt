package com.example.world

data class Aabb(
    val minX: Float,
    val minZ: Float,
    val maxX: Float,
    val maxZ: Float,
    val height: Float = 4.0f,
    val tag: String = "wall"
) {
    val centerX: Float get() = (minX + maxX) * 0.5f
    val centerZ: Float get() = (minZ + maxZ) * 0.5f
    val width: Float get() = maxX - minX
    val depth: Float get() = maxZ - minZ
}

data class RoomZone(
    val name: String,
    val minX: Float,
    val minZ: Float,
    val maxX: Float,
    val maxZ: Float
) {
    fun contains(x: Float, z: Float): Boolean = x in minX..maxX && z in minZ..maxZ
}

data class InteractiveDoor(
    val id: String,
    val label: String,
    val box: Aabb,
    val unlockCost: Int,
    var isOpen: Boolean = false
)

data class BarricadeSlot(
    val id: String,
    val label: String,
    val box: Aabb,
    var hp: Float = 0f,
    val maxHp: Float = 1500f
) {
    val isActive: Boolean get() = hp > 0f
}

data class ResupplyStation(
    val id: String,
    val label: String,
    val x: Float,
    val z: Float,
    var usesLeft: Int = 4,
    var cooldownSec: Float = 0f
)

data class ObjectiveNode(
    val id: String,
    val label: String,
    val x: Float,
    val z: Float,
    var progress: Float = 0f,
    var completed: Boolean = false,
    val rewardCredits: Int = 600
)

data class PlasmaBarrel(
    val id: String,
    val x: Float,
    val z: Float,
    var hp: Float = 45f,
    val maxHp: Float = 45f,
    var detonated: Boolean = false,
    var hitFlash: Float = 0f
)

data class SpawnPoint(val x: Float, val z: Float, val roomId: String)

class FacilityMap {
    val rooms: List<RoomZone> = listOf(
        RoomZone("MAIN ATRIUM", -10f, -8f, 10f, 8f),
        RoomZone("CONTAINMENT LAB", -10f, -20f, 10f, -8f),
        RoomZone("ARMORY BAY", -24f, -8f, -10f, 8f),
        RoomZone("MEDICAL CORRIDOR", 10f, -8f, 24f, 8f),
        RoomZone("REACTOR WING", -24f, 8f, 0f, 20f),
        RoomZone("EXTRACTION AIRLOCK", 0f, 8f, 24f, 20f)
    )

    // Static outer perimeter and dividing structural walls with wide doorways
    val staticWalls: List<Aabb> = listOf(
        // Outer perimeter
        Aabb(-25f, -21f, 25f, -20f, 4.4f, "wall"),   // North outer
        Aabb(-25f, 20f, 25f, 21f, 4.4f, "wall"),     // South outer
        Aabb(-25f, -20f, -24f, 20f, 4.4f, "wall"),   // West outer
        Aabb(24f, -20f, 25f, 20f, 4.4f, "wall"),     // East outer
        // Containment Lab corners / fill sides
        Aabb(-24f, -20f, -10f, -8f, 4.2f, "wall"),
        Aabb(10f, -20f, 24f, -8f, 4.2f, "wall"),
        // Atrium <-> Containment Lab divider (4m doorway at x in [-2, 2])
        Aabb(-10f, -8.4f, -2.2f, -7.6f, 4.2f, "wall"),
        Aabb(2.2f, -8.4f, 10f, -7.6f, 4.2f, "wall"),
        // Atrium <-> Armory Bay divider (doorway z in [-2, 2])
        Aabb(-10.4f, -8f, -9.6f, -2.2f, 4.2f, "wall"),
        Aabb(-10.4f, 2.2f, -9.6f, 8f, 4.2f, "wall"),
        // Atrium <-> Medical Corridor divider (doorway z in [-2, 2])
        Aabb(9.6f, -8f, 10.4f, -2.2f, 4.2f, "wall"),
        Aabb(9.6f, 2.2f, 10.4f, 8f, 4.2f, "wall"),
        // South divider between Atrium/Side wings and Reactor/Airlock
        // Doorway West: x in [-18, -14], Center-West: x in [-6, -2], Center-East: x in [14, 18]
        Aabb(-24f, 7.6f, -18.2f, 8.4f, 4.2f, "wall"),
        Aabb(-13.8f, 7.6f, -6.2f, 8.4f, 4.2f, "wall"),
        Aabb(-1.8f, 7.6f, 13.8f, 8.4f, 4.2f, "wall"),
        Aabb(18.2f, 7.6f, 24f, 8.4f, 4.2f, "wall"),
        // Reactor <-> Extraction divider (doorway z in [12, 16])
        Aabb(-0.4f, 8.4f, 0.4f, 12.2f, 4.2f, "wall"),
        Aabb(-0.4f, 16.0f, 0.4f, 20f, 4.2f, "wall"),
        // Tactical cover pillars & industrial crates
        Aabb(-5.4f, -4.4f, -3.8f, -2.8f, 3.8f, "pillar"),
        Aabb(3.8f, -4.4f, 5.4f, -2.8f, 3.8f, "pillar"),
        Aabb(-5.4f, 2.8f, -3.8f, 4.4f, 3.8f, "pillar"),
        Aabb(3.8f, 2.8f, 5.4f, 4.4f, 3.8f, "pillar"),
        Aabb(-1.2f, -15.4f, 1.2f, -13.0f, 2.6f, "crate"),
        Aabb(-18.5f, -5.0f, -16.5f, -3.0f, 1.5f, "crate"),
        Aabb(16.0f, 2.5f, 18.2f, 4.5f, 1.5f, "crate"),
        Aabb(-11.0f, 13.0f, -8.5f, 15.5f, 2.4f, "crate"),
        Aabb(10.0f, 13.0f, 12.5f, 15.5f, 2.4f, "crate"),
        // Facility prop colliders (specimen tanks & consoles drawn by GlGameRenderer.drawFacilityProps;
        // tag "prop" = solid for player/enemies/navigation, skipped by the static-wall draw loop)
        // Containment tanks: 1.3m square footprint, ~3.6m tall
        Aabb(-8.25f, -17.45f, -6.95f, -16.15f, 3.6f, "prop"),
        Aabb(6.95f, -17.45f, 8.25f, -16.15f, 3.6f, "prop"),
        Aabb(-8.85f, -6.85f, -7.55f, -5.55f, 3.6f, "prop"),
        Aabb(7.55f, 5.55f, 8.85f, 6.85f, 3.6f, "prop"),
        Aabb(12.55f, -6.65f, 13.85f, -5.35f, 3.6f, "prop"),
        // Research consoles: 1.6m x 0.65m footprint, ~1.6m tall (yaw 0/PI -> axis-aligned)
        Aabb(-15.0f, -7.225f, -13.4f, -6.575f, 1.6f, "prop"),
        Aabb(13.4f, 6.575f, 15.0f, 7.225f, 1.6f, "prop"),
        Aabb(-19.6f, 18.375f, -18.0f, 19.025f, 1.6f, "prop")
    )

    val doors: MutableList<InteractiveDoor> = mutableListOf()
    val barricades: MutableList<BarricadeSlot> = mutableListOf()
    val resupplyStations: MutableList<ResupplyStation> = mutableListOf()
    val objectives: MutableList<ObjectiveNode> = mutableListOf()
    val barrels: MutableList<PlasmaBarrel> = mutableListOf()

    val spawnPoints: List<SpawnPoint> = listOf(
        SpawnPoint(-8f, -18f, "CONTAINMENT LAB"),
        SpawnPoint(8f, -18f, "CONTAINMENT LAB"),
        SpawnPoint(-22f, 0f, "ARMORY BAY"),
        SpawnPoint(-21f, 5f, "ARMORY BAY"),
        SpawnPoint(22f, 0f, "MEDICAL CORRIDOR"),
        SpawnPoint(21f, -5f, "MEDICAL CORRIDOR"),
        SpawnPoint(-20f, 16f, "REACTOR WING"),
        SpawnPoint(-8f, 18f, "REACTOR WING"),
        SpawnPoint(18f, 17f, "EXTRACTION AIRLOCK"),
        SpawnPoint(7f, 18f, "EXTRACTION AIRLOCK"),
        // Atrium backup flanking vents
        // Offset clear of the specimen-tank colliders flanking the atrium vents
        SpawnPoint(-8.5f, -4.6f, "MAIN ATRIUM"),
        SpawnPoint(8.5f, 4.6f, "MAIN ATRIUM")
    )

    init {
        reset()
    }

    fun reset() {
        doors.clear()
        doors.addAll(
            listOf(
                InteractiveDoor(
                    id = "door_lab",
                    label = "CONTAINMENT LAB BLAST DOOR",
                    box = Aabb(-2.2f, -8.35f, 2.2f, -7.65f, 3.8f, "door"),
                    unlockCost = 650,
                    isOpen = false
                ),
                InteractiveDoor(
                    id = "door_airlock",
                    label = "EXTRACTION AIRLOCK GATE",
                    box = Aabb(13.8f, 7.65f, 18.2f, 8.35f, 3.8f, "door"),
                    unlockCost = 900,
                    isOpen = false
                )
            )
        )

        barricades.clear()
        barricades.addAll(
            listOf(
                BarricadeSlot(
                    id = "bar_armory",
                    label = "ARMORY DOOR BARRICADE",
                    box = Aabb(-10.2f, -2.0f, -9.8f, 2.0f, 1.35f, "barricade"),
                    hp = 900f
                ),
                BarricadeSlot(
                    id = "bar_med",
                    label = "MEDICAL DOOR BARRICADE",
                    box = Aabb(9.8f, -2.0f, 10.2f, 2.0f, 1.35f, "barricade"),
                    hp = 900f
                ),
                BarricadeSlot(
                    id = "bar_reactor",
                    label = "REACTOR BREACH BARRICADE",
                    box = Aabb(-6.0f, 7.8f, -2.0f, 8.2f, 1.35f, "barricade"),
                    hp = 0f
                )
            )
        )

        resupplyStations.clear()
        resupplyStations.addAll(
            listOf(
                ResupplyStation("sup_atrium", "ATRIUM AMMO CRATE", 7.2f, -5.8f, usesLeft = 4),
                ResupplyStation("sup_armory", "ARMORY RESUPPLY", -20.0f, 4.5f, usesLeft = 6),
                ResupplyStation("sup_med", "MEDICAL SUPPLY LOCKER", 19.5f, -4.5f, usesLeft = 5)
            )
        )

        objectives.clear()
        objectives.addAll(
            listOf(
                ObjectiveNode("obj_relay_a", "ACTIVATE POWER RELAY A", -16.0f, -1.0f, rewardCredits = 550),
                ObjectiveNode("obj_coolant", "PURGE LAB CONTAINMENT", 0.0f, -17.5f, rewardCredits = 750),
                ObjectiveNode("obj_seal", "SEAL EXTRACTION AIRLOCK", 16.5f, 16.5f, rewardCredits = 1000)
            )
        )
        respawnBarrels()
    }

    fun respawnBarrels() {
        barrels.clear()
        barrels.addAll(
            listOf(
                PlasmaBarrel("bar_atrium_nw", -2.2f, -3.5f),
                PlasmaBarrel("bar_atrium_ne", 2.4f, -3.2f),
                PlasmaBarrel("bar_atrium_s", 0.2f, 5.2f),
                PlasmaBarrel("bar_lab_center", -4.4f, -13.2f),
                PlasmaBarrel("bar_armory_lane", -13.6f, 2.2f),
                PlasmaBarrel("bar_med_lane", 13.8f, -1.8f),
                PlasmaBarrel("bar_airlock_hold", 7.8f, 13.2f)
            )
        )
    }

    /**
     * Barricades are ENEMY-ONLY colliders: they physically block/siege enemies
     * (callers pass includeBarricades = true for enemy siege checks), while the
     * player always passes through them (includeBarricades = false) so active
     * barricades can never soft-lock wing/objective access or trap the operator.
     */
    fun activeSolidObstacles(includeBarricades: Boolean = true): List<Aabb> {
        val list = ArrayList<Aabb>(staticWalls.size + doors.size + barricades.size)
        list.addAll(staticWalls)
        for (d in doors) {
            if (!d.isOpen) list.add(d.box)
        }
        if (includeBarricades) {
            for (b in barricades) {
                if (b.isActive) list.add(b.box)
            }
        }
        return list
    }

    fun roomNameAt(x: Float, z: Float): String {
        for (r in rooms) {
            if (r.contains(x, z)) return r.name
        }
        return "SECTOR-04"
    }

    fun lockedDoorCount(): Int = doors.count { !it.isOpen }

    /** Solid facility props (tanks/consoles) — collision + navigation only, drawn separately. */
    fun propColliders(): List<Aabb> = staticWalls.filter { it.tag == "prop" }
}
