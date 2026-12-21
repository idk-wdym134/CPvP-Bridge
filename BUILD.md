# CPvP Bridge Alpha 4.1 — test build

Minecraft Java 1.19.2, Quilt Loader 0.29.1+, Java 17+, Carpet 1.4.84,
QFAPI 4.0.0-beta.30 / QSL 3.0.0-beta.29. Install compatible gameplay mods separately.

## Build
GitHub Actions: select the dev/alpha-4 branch, Build CPvP Bridge.
Use the successful CPvP-Bridge-alpha4.1 artifact, which must contain
CPvP-Bridge-0.4.0-alpha.4.1.jar. Local: install Java 17, Python 3, Gradle 8.6;
run gradle --no-daemon build. Loom compiles against real Minecraft/Yarn/Fabric API.
The project-owned legacy class files are merged only after remapping.
Old compile-api stubs are not used.

## Install and test
1. Back up the private training world. Despawn existing bots using Alpha 6 first.
2. Remove the legacy Amarite/Invictus bridge JARs and any earlier unified CPvP Bridge JAR.
3. Remove the standalone CPvP Alpha 6 training datapack from world/datapacks.
   Keep the separate cpvp_arena datapack in Void Training Arena v2.
4. Install Alpha 4.1 and dependencies, enter the world and run /reload if needed.
5. Stand on flat arena ground (e.g. /cpvp arena center), switch to Survival.
6. /cpvp:menu opens a vanilla chest UI. Left-click head spawns a solo bot;
   right-click despawns. Choose a mode, teammates if applicable, and Start.
7. /cpvp stop before changing modes; wait for native cleanup.
8. /cpvp locator on/off, /cpvp locate diansu, /cpvp recall all.
9. /cpvp arena enchant and /cpvp arena repair work with arena world pack.
10. Report latest.log, exact mods, and the mode tested.

## Known limits
- Experimental; no in-game validation yet. Real Quilt runtime compatibility
  must be tested even if CI compiles.
- The existing legacy native bridges still select a human target. The Alpha 7
  datapack uses per-bot enemy tags and teams for melee targeting; initiation
  of legacy native abilities is suppressed for allies and in FFA, so those
  modes do not yet provide full modded-ability parity. Native AoE may still
  affect allies. Existing player scoreboard teams are not overwritten.
- Solo and All Bots vs Player retain the original ability path; SyuSpikee
  case correction is static-validated, not runtime-tested.
- Locator uses current server-player positions, same dimension only, maximum
  eight markers, every 10 ticks, with cached vanilla skin lookup and fallback.
  It never force-loads extra chunks. Overlapping markers can share a lane.
- Real accounts must not be present under reserved bot names. Private fresh
  training world only; existing fake-player data may share account UUIDs.
- This build does not implement later LiveBridge, Expert/Nightmare,
  full ability-aware team combat, or persistent loadout editor.

Alpha 3: test Solo Diansu/SyuSpikee on Normal or Hard. Energy Cell is native food and supports natural regeneration. Cheirosiphon uses native use and Ghastly callback; native ammo, overheating and cooldowns remain. Check /cpvp debug invictus and latest.log. Flight AI is not included.

## Alpha 4 performance pass — validation required
- The locator snapshots active bots once per dimension per update only if an eligible human needs it; empty packets are suppressed after the first clear. Update cadence remains 10 ticks.
- `/cpvp skins off` disables named profile lookup in the CPvP menu and locator, using default heads. Reopen the menu; the locator updates on its next active packet. `/cpvp skins on` restores the original behavior. This per-player option is session-only. It does not disable the game's own entity skin requests.
- Menu refresh scans active bots once, and the Ghastly tick hook iterates the existing server player list. Combat timing, cooldowns and boss balance are unchanged.
- Test an idle world, Solo Diansu, Raid and all eight bots; toggle locator/skins, stop a match, and check latest.log for errors. Compare server MSPT with Alpha 3 under the same conditions. No performance gain or runtime compatibility is claimed until measured.
- LiveBridge, Diansu flight/balance and full team-ability support remain future work.

## Alpha 4.1 combat movement
- All eight melee roles now close distance first. No fixed 40-tick left/right movement cycle in melee. Attack and critical routines, shield use, native abilities and cooldown values are retained.
- Assassin, swordsman, ClownPierce and SyuSpikee have short cooldown-gated dodges (3–5 ticks) on selected attacks. Guardian and WinSweep emphasize shield/critical and spacing respectively; Diansu favors forward pressure. Nearby-bot avoidance is also short and only in reach. Healing uses straight retreat; sniper holds a firing band and backs off if rushed.
- Test on the flat training arena: walk away from a bot, stop about 3 blocks away, observe whether it closes and swings; then test movement during healing/ability phases. Try each role on Normal and Hard, then Raid and FFA. Compare to Alpha 4.0. Check latest.log for datapack or command errors.
- This is a scripted range-first controller, not pathfinding, adaptive learning, or verified human-like combat. It does not add obstacle or void-edge navigation. Legacy ability restrictions in team/FFA remain. In-game tuning is required.
