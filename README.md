# CPvP Bridge

![Minecraft](https://img.shields.io/badge/Minecraft-1.19.2-62A744)
![Mod Loader](https://img.shields.io/badge/Loader-Quilt%200.29.1%2B-8B5CF6)
![Java](https://img.shields.io/badge/Java-17-ED8B00)
![Status](https://img.shields.io/badge/Status-In%20Development-orange)

CPvP Bridge is a modular integration mod for the **Carpet PvP Training** project, targeting Minecraft Java Edition 1.19.2 on Quilt. Its goal is to let training bots interact with modded weapons and abilities through a single, extensible bridge.

## Development status

**Early alpha development — not yet gameplay-validated.** Alpha 1 is available on the [`dev/alpha-1`](../../tree/dev/alpha-1) development branch as a unified packaging build for the existing Amarite and Invictus bridge modules. The unified build has not been confirmed working in-game. Alpha 2 features are planned, not released.

## AI-assisted development

CPvP Bridge is being developed with the assistance of AI (ChatGPT), including code generation, debugging, and documentation. AI-assisted code may contain bugs and must be tested in Minecraft before it is considered stable.

AI is used as a development tool; the mod is not intended to require an AI service during gameplay.

## Planned integrations

| Module | Purpose | Status |
| --- | --- | --- |
| Carpet Bridge | Coordinate fake-player actions and training bot behavior. | Planned |
| Amarite Bridge | Support Amarite weapons and their special mechanics. | Alpha 1 packaged; runtime validation pending |
| Diansu Prime Bridge | Support Invictus Engine abilities for training opponents. | Alpha 1 packaged; runtime validation pending |
| Enchancement Bridge | Support modded enchantments and combat abilities. | Planned |
| LiveBridge | Explore live training datapack updates without restarting Minecraft. | Planned (Alpha 4) |
| Rich Presence Hook | Optional session-data integration for a separate Minecraft Rich Presence mod. | Planned (Alpha 4) |

## Design goals

- One mod JAR with independent integration modules.
- Detect optional mods and enable only the relevant integrations.
- Keep bot behavior configurable and extensible.
- Preserve compatibility with the Carpet PvP Training datapack.
- Build and package the mod through GitHub Actions using Java 17.

## Alpha 2 roadmap

The following features are planned; they are not implemented or verified in Alpha 1.

- Bundle the updated Carpet PvP Training datapack (Alpha 7) inside the bridge JAR, with legacy function compatibility where practical.
- Add native `/cpvp` commands and a `/cpvp:menu` alias for a 27-slot chest GUI. Use player heads for doctor4t, Luxintrus, EightSidedSquare, ClownPierce, WinSweep, MoriyaShiine, SyuSpikee and Diansu, with spawn/despawn controls and difficulty settings.
- Add Solo Duel, Team Battle (player and selected bots vs Diansu), Boss Raid, All Bots vs Player and Free For All, including team-aware targeting.
- Improve bot lifecycle handling, including SyuSpikee spawn/despawn, and diagnose Invictus Engine ability usage.
- Add an optional CPvP Locator Bar with bot direction, distance, team colours and cached player heads; support tracking beyond client render distance without forcing extra chunks to load. Plan locate and recall commands.
- Support the compact **CPvP Void Training Arena** world (separate world save), with a 39 × 39 combat arena, hub, spectator area and arena reset functions.
- Keep Android performance in mind, especially at a two-chunk render distance.

Later roadmap: smarter targeting, configurable loadouts and abilities, bot personalities, boss health bars, combat statistics and wave survival.

## Alpha 4 roadmap — LiveBridge & optional Rich Presence hook

Planned features, not yet implemented or gameplay-tested. Stabilize Alpha 3 combat fixes before adding optional presence integration.

### LiveBridge
- Check, apply, report status and roll back training datapack updates from the existing GitHub repository using `/cpvp update check|apply|status|rollback`.
- Verify version compatibility and SHA-256, preserve a backup, require operator approval and stop active bots before reloading.
- No restart for compatible datapack-only updates; Java mod updates still require a restart.

### Standalone Minecraft Rich Presence — optional CPvP hook

- Develop Rich Presence as a separate client-side project, not bundled into the CPvP Bridge JAR. Target Minecraft 1.19.2 (Quilt) and 26.3 (Fabric) with independent version-specific builds and a shared, Minecraft-independent presence core.
- The standalone mod works without Carpet, CPvP Bridge, or Content SMP mods. Default presence includes game version, loader, menu/singleplayer/multiplayer activity and elapsed session time. Do not publish private server addresses by default.
- For 1.19.2 only, detect CPvP Bridge at runtime and use an optional, versioned integration hook for opponent, difficulty, mode, active bot count, Invictus status, kill/death statistics and datapack version. Expose read-only session data; fall back gracefully to standard presence if the bridge or hook is absent. CPvP Bridge must also work without the Rich Presence mod.
- Keep Discord communication, application ID, assets, settings and RPC commands in the standalone mod. Use optional GitHub project button subject to platform support. No Discord user tokens.
- Share Android ARM64 (MJLauncher) and desktop transport logic where practical. Evaluate the official Discord Social SDK/native integration or a companion app. Android support remains experimental; verify on-device before claiming compatibility.
- Rate-limit updates on meaningful state changes, keep RPC disabled by default, and clear presence on disconnect or exit. No blocking calls on the game thread.
- Alpha 4 of CPvP Bridge contains only the optional data hook and LiveBridge work; standalone RPC development and builds are separate. This architecture is planned, not yet implemented or tested.

## Target environment

- Minecraft Java Edition: **1.19.2**
- Mod loader: **Quilt Loader 0.29.1 or newer** (minimum target for Alpha 2)
- Java: **17 or newer** (build target: Java 17)
- Core integration target: Carpet **1.4.84**
- Library baseline: Quilted Fabric API **4.0.0-beta.30** / QSL **3.0.0-beta.29**
- Optional integration targets: Amarite, Diansu Prime, Elysium and Enchancement

Quilt Loader 0.29.1 is the intended minimum for Alpha 2. Compatibility with newer loader versions and the full mod combination still requires runtime testing; Alpha 1 metadata has not been changed by this documentation update.

## Mod dependencies & download links

These are the intended dependencies and integration targets for Minecraft 1.19.2. This list is provisional until the first build is tested.

### Core setup

| Mod | Download | Notes |
| --- | --- | --- |
| Quilt Loader | [Quilt installer](https://quiltmc.org/en/install/) | 0.29.1 minimum for Alpha 2. |
| Carpet | [Modrinth — 1.4.84](https://modrinth.com/mod/carpet/version/1.4.84) | Core fake-player integration target; Fabric build, Quilt compatibility to be tested. |
| Quilted Fabric API / Quilt Standard Libraries | [Modrinth — 1.19.2 versions](https://modrinth.com/mod/qsl/versions?g=1.19.2) | Baseline: QFAPI 4.0.0-beta.30 / QSL 3.0.0-beta.29. |

### Optional mods and related content

| Mod | Download / source | Notes |
| --- | --- | --- |
| Amarite | [Modrinth — 1.6.5-public](https://modrinth.com/mod/amarite/version/1.6.5-public) | Quilt 1.19.2; requires Trinkets and the Lodestone JAR listed under Additional Files. |
| Enchancement | [Modrinth — 1.19-19](https://modrinth.com/mod/enchancement/version/1.19-19) | Minecraft 1.19.2; see the version page for required libraries. |
| Diansu Prime | [Diansu's corrected download thread on X](https://x.com/Diansu16/status/2127885212147171806) | `1.0.1+1.19.2`; planned Invictus Engine integration. |
| Elysium | [Same corrected download thread](https://x.com/Diansu16/status/2127885212147171806) | `1.0.23+1.19.2`; related mod; integration scope not yet determined. |

Diansu Prime and Elysium are distributed through the same [creator download thread](https://x.com/Diansu16/status/2127885212147171806). Diansu's correction post dated December 2, 2026, links to `DIANSU INVICTUS FIXED.zip` on Google Drive and explains that the earlier upload was incorrect.

### Corrected Diansu archive — supplied file inventory

The maintainer supplied the following eight JARs from the corrected archive. Their embedded mod metadata was inspected to identify the versions and loaders.

| Mod | Version / packaged build | Loader |
| --- | --- | --- |
| Diansu Prime | `1.0.1+1.19.2` | Quilt |
| Elysium | `1.0.23+1.19.2` | Quilt |
| Enchancement | `1.19-19` | Fabric |
| GeckoLib | `3.1.40` | Fabric |
| LodestoneLib | `0.0.5+1.19.2` | Quilt |
| MidnightLib | `1.0.0` (Quilt patch1 JAR) | Quilt |
| Quilted Fabric API / QSL | QFAPI `4.0.0-beta.30`, QSL `3.0.0-beta.29`, Fabric API `0.76.0` | Quilt |
| ToolTip Fix | `1.1.1-1.19` | Fabric |

Diansu Prime and Elysium declare Quilt Loader, Quilted Fabric API and Minecraft dependencies. Enchancement explicitly requires ToolTip Fix and Fabric API. The supplied QFAPI build provides the Fabric API compatibility IDs and declares Quilt Loader 0.17.7 or newer and Java 17 or newer.

Carpet and Amarite are not among these eight supplied files and must be obtained separately if needed. The inventory is a record of the supplied files, not a claim that all eight are required by CPvP Bridge or that the complete combination has passed runtime testing. Several libraries are also bundled internally by the mods; use the supplied set as the initial testing baseline rather than adding duplicate libraries indiscriminately.

No third-party JARs are hosted in this repository.

## Builds

Alpha 1 packaging code and build instructions are on [`dev/alpha-1`](../../tree/dev/alpha-1). See [GitHub Actions](../../actions) for build runs and artifacts, and [Releases](../../releases) for future stable versions. Alpha 2 is not released.

## Third-party mods

CPvP Bridge is an independent integration project. The original mods are not bundled and remain the property of their respective creators. Install compatible versions separately when an integration requires them.

## Feedback

Bug reports and feature suggestions can be submitted through [GitHub Issues](../../issues). For bug reports, include the Minecraft version, loader version, installed mods and relevant logs.

---

Built for modded PvP training.
