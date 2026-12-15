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

## Builds

Source code, build instructions and the GitHub Actions workflow will be added as development progresses. Once available, development builds will be published through [GitHub Actions](../../actions) and stable versions through [Releases](../../releases).

## Third-party mods

CPvP Bridge is an independent integration project. The original mods are not bundled and remain the property of their respective creators. Install compatible versions separately when an integration requires them.

## Feedback

Bug reports and feature suggestions can be submitted through [GitHub Issues](../../issues). For bug reports, include the Minecraft version, loader version, installed mods and relevant logs.

---

Built for modded PvP training.
