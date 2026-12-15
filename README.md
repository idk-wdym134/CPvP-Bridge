# Minecraft Rich Presence — 1.19.2 Alpha 1

Standalone client-side Rich Presence experiment for Minecraft 1.19.2 Quilt, Java 17, Quilt Loader 0.29.1+ and QFAPI 4.0.0-beta.30 / Fabric API compatibility. This branch is independent of the CPvP Bridge build. No Carpet or Content SMP dependencies. Minecraft 26.3 is a later separate branch/build.

## First implementation

- Main menu, singleplayer/multiplayer and vanilla dimension state, with session timestamps.
- Disabled by default. No server address, username, world name, credentials or Discord user tokens sent by the vanilla adapter.
- Shared pure Java presence model and transport abstraction; a single background worker sends changed state at most every five seconds and retries on failure after 30 seconds.
- Experimental local Discord IPC transport on Linux/macOS desktop only. No Android or Windows transport in this alpha; on unsupported platforms the status command reports that limitation.
- Optional read-only CPvP hook consumer. Provider must be implemented separately in CPvP Bridge Alpha 4. Falls back to vanilla presence if unavailable.

## Build and test

Use Actions on this branch or Java 17 + Gradle 8.6: gradle --no-daemon build. The artifact is Minecraft-RichPresence-1.19.2-alpha1. Initial CI/gameplay results must be checked before calling this stable.

Create a Discord application at https://discord.com/developers/applications and use its public Application ID (not a secret or user token). Install the standalone JAR and QFAPI. Configure config/hafiz-rich-presence.json: applicationId, enabled, cpvpHook. Default is disabled. In a world, use /rpc appid ID, /rpc on, /rpc off and /rpc status. A supported desktop with Discord running and activity sharing enabled is required to see the presence. The name displayed comes from the Discord application.

## Android roadmap (priority after the foundation)

Discord Social SDK 1.10+ supports RPC on signed-in Android Discord clients. MJLauncher uses a separate Java runtime; an ordinary desktop IPC mod is insufficient. Evaluate the official SDK's Android AAR/native runtime, Java/JNI integration or an explicit companion APK using Android application context. No SDK binaries bundled, no Android integration yet, and no APK requested. The public Application ID and on-device testing are needed before claiming Android support. See https://discord.com/developers/docs/social-sdk/release_notes.html and https://docs.discord.com/developers/discord-social-sdk/development-guides/setting-rich-presence .

## CPvP optional hook contract v1

CPvP Bridge can expose public class dev.hafiz.cpvp.PresenceHook, public static final int API_VERSION = 1 and public static Map<String,String> snapshot() on the client thread. Return only explicitly shareable details/state (e.g. Fighting Diansu / Hard mode); no private coordinates or addresses. The hook must be inexpensive, read-only and return an empty map outside combat. No reverse dependency on RPC. The standalone consumer is present; the provider and combat-specific fields are not implemented yet.

## Next milestones

1. Validate 1.19.2 compilation and desktop transport with Discord.
2. Implement and test Android ARM64 RPC on MJLauncher; Windows transport may follow.
3. Integrate CPvP provider, mode, difficulty, opponents, Invictus status and optional assets/buttons.
4. Port to Minecraft 26.3 Fabric using the common core.

All features are experimental. No third-party JARs or Discord SDK are included.
