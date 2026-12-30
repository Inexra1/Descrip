# Zombie Siege — Android 3D Survival Game

A landscape tactical 3D zombie-survival game built natively with **Kotlin, Jetpack Compose, Material 3, and OpenGL ES 2.0**, styled faithfully after the *ZOMBIE SIEGE* Stitch tactical UI system (`Archivo`, `Recursive`, and `Source Code Pro` bundled locally).

## Features
- **Live 3D Sector-04 Research Facility** with 6 connected wings (Main Atrium, Containment Lab, Armory Bay, Medical Corridor, Reactor Wing, Extraction Airlock), locked blast doors, destructible/repairable barricades, resupply crates, and 3 interactive environmental objectives.
- **4 Enemy Classes:** Walker, Runner, Brute, and Mutant (with temporary hazard pools).
- **5 Unique Boss Encounters** (every 5th wave — regular infected despawn immediately): *The Brute*, *The Screamer*, *The Charger*, *The Toxic One*, and multi-phase *The Overlord*.
- **Rare 5% Horde Event** with survival countdown timer and bonus rewards.
- **Hard Simulation Pause Freeze:** Pausing halts player movement, enemy AI, boss abilities, wave/spawn/horde timers, hazard/loot/reload timers, and animations completely.
- **Complete Tactical UI:** Main Menu, Live Gameplay/Boss/Horde HUD, Weapon Armory (6 categories), Inventory & Backpack (2 active slots), Preparation Shop, Escalating Medical Dispensary, Defensive Equipment Shop (Turrets, Electric Traps, Barricades, Support Drone, Shield, Ammo Station), Wave Transition, Pause Menu, Game Over, Settings, Controls, Statistics, and Load Checkpoint.
- **Procedural Audio Engine** (`AudioTrack`) and **DataStore Persistence** for settings, career stats, best wave, and checkpoints.
- **Non-Graphic FX:** Energy tracers, hit flashes, stagger pulses, and containment dissolve cubes (no blood/gore).

## Controls
- **Touch (Landscape):** Left virtual thumbstick to move, drag right side to aim, circular FIRE button, Reload, Swap, Sprint, Medkit `[4]`, Shock Trap `[5]`, Interact `[E]`.
- **Keyboard (optional):** `WASD`/Arrows, `Shift` sprint, `Space`/`F` fire, `R` reload, `Q` swap, `E` interact, `4` medkit, `5` trap, `ESC`/`P` pause.

## Builds and checkpoint limitations
Debug uses the Android Gradle Plugin default debug key. Release is unsigned unless all four
`ZOMBIE_RELEASE_STORE_FILE`, `ZOMBIE_RELEASE_STORE_PASSWORD`,
`ZOMBIE_RELEASE_KEY_ALIAS`, and `ZOMBIE_RELEASE_KEY_PASSWORD` are supplied
(or the equivalent `releaseStoreFile`, `releaseStorePassword`, `releaseKeyAlias`,
`releaseKeyPassword` in untracked local Gradle properties). Sign an artifact before distribution.
Never check signing material into Git.

Checkpoints restart at the beginning of the saved wave. They preserve wave, HP,
credits, equipped weapons, supplies, kills and difficulty, **not** live enemies,
opened doors, objectives, deployed defenses, ammo, boss HP or position.
Do not use them as exact mid-combat snapshots. The FPS setting currently affects
simulation delta clamping, not display refresh rate; GLSurfaceView follows display pacing.
