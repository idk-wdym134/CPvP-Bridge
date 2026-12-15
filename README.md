# CPvP Bridge

![Minecraft](https://img.shields.io/badge/Minecraft-1.19.2-62A744)
![Mod Loader](https://img.shields.io/badge/Loader-Quilt-8B5CF6)
![Java](https://img.shields.io/badge/Java-17-ED8B00)
![Status](https://img.shields.io/badge/Status-In%20Development-orange)

CPvP Bridge is a modular integration mod for the **Carpet PvP Training** project, targeting Minecraft Java Edition 1.19.2 on Quilt. Its goal is to let training bots interact with modded weapons and abilities through a single, extensible bridge.

## Development status

**Early development — not ready for gameplay.** The features below are planned, not confirmed working. No playable build is available yet.

## AI-assisted development

CPvP Bridge is being developed with the assistance of AI (ChatGPT), including code generation, debugging, and documentation. AI-assisted code may contain bugs and must be tested in Minecraft before it is considered stable.

AI is used as a development tool; the mod is not intended to require an AI service during gameplay.

## Planned integrations

| Module | Purpose | Status |
| --- | --- | --- |
| Carpet Bridge | Coordinate fake-player actions and training bot behavior. | Planned |
| Amarite Bridge | Support Amarite weapons and their special mechanics. | Planned |
| Diansu Prime Bridge | Support Invictus Engine abilities for training opponents. | Planned |
| Enchancement Bridge | Support modded enchantments and combat abilities. | Planned |
| LiveBridge | Explore live training datapack updates without restarting Minecraft. | Planned |

## Design goals

- One mod JAR with independent integration modules.
- Detect optional mods and enable only the relevant integrations.
- Keep bot behavior configurable and extensible.
- Preserve compatibility with the Carpet PvP Training datapack.
- Build and package the mod through GitHub Actions using Java 17.

## Target environment

- Minecraft Java Edition: **1.19.2**
- Mod loader: **Quilt**
- Java: **17**
- Core integration target: Carpet (a compatible 1.19.2 build)
- Optional integration targets: Amarite, Diansu Prime and Enchancement

Exact dependency versions and compatibility requirements will be documented after implementation and testing.

## Mod dependencies & download links

These are the intended dependencies and integration targets for Minecraft 1.19.2. This list is provisional until the first build is tested.

### Core setup

| Mod | Download | Notes |
| --- | --- | --- |
| Carpet | [Modrinth — 1.4.84](https://modrinth.com/mod/carpet/version/1.4.84) | Core fake-player integration target; Fabric build, Quilt compatibility to be tested. |
| Quilted Fabric API / Quilt Standard Libraries | [Modrinth — 1.19.2 versions](https://modrinth.com/mod/qsl/versions?g=1.19.2) | Quilt libraries; select a version compatible with the installed mods. |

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

Source code, build instructions and the GitHub Actions workflow will be added as development progresses. Once available, development builds will be published through [GitHub Actions](../../actions) and stable versions through [Releases](../../releases).

## Third-party mods

CPvP Bridge is an independent integration project. The original mods are not bundled and remain the property of their respective creators. Install compatible versions separately when an integration requires them.

## Feedback

Bug reports and feature suggestions can be submitted through [GitHub Issues](../../issues). For bug reports, include the Minecraft version, loader version, installed mods and relevant logs.

---

Built for modded PvP training.
