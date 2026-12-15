# CraftRelay — Minecraft Rich Presence 1.19.2 Alpha 3.2

Standalone client-side mod for Minecraft 1.19.2, Quilt Loader 0.29.1+, QFAPI 4.0.0-beta.30 / Fabric API compatibility, Java 17+. No Carpet or CPvP dependency. This branch is independent of CPvP Bridge. Alpha 2 retains the Linux/macOS desktop IPC path and adds an experimental Android ARM64 companion transport.

## Alpha 3.2: cleanup experiment (replace both JAR and APK)

- RPC OFF reports local clear submission or failure; failed Android clear sends retry twice without reconnecting or republishing presence.
- Companion keeps the SDK alive for 3.5 seconds on Stop bridge / Force clear and attempts clear at 0, 1 and 2.5 seconds. Watchdog expires after 20 seconds without a heartbeat. A new update cancels outstanding clear retries.
- Store only the last public application ID locally for best-effort recovery when the bridge is restarted; no account tokens are stored. An older headless session may not be recoverable.
- Discord Social SDK ClearRichPresence() has no remote acknowledgement. The Android no-auth headless session has a known stale-presence timeout limitation (https://github.com/discord/discord-api-docs/issues/8576). Force killing Discord or the companion can leave stale activity despite these changes. No guaranteed five-second cleanup.
- Install matching Alpha 3.2 JAR and ARM64 companion. Keep existing pairing/config; if debug signing differs, uninstall the old APK and re-pair. Test normal RPC OFF, Stop bridge, game kill with companion alive, and reconnect. Check another Discord account to distinguish cached UI from actual presence.
- Private APK build uses the existing SDK in CraftRelay. Public source does not include SDK binaries. No device-test result is claimed.

## Alpha 3.1: auto-start and manual fallback (historical)

- After client startup, attempt RPC once using the saved application ID and existing pairing code. No periodic reconnect loop on failure. The worker latches a failure, reports OFF and requires explicit enable via Mod Menu, /rpc on or /rpc reconnect.
- Optional Mod Menu 4.2.0-beta.2 integration: Mods > Minecraft Rich Presence > Configure. Enable/stop the current session, toggle Auto-start next launch (saved separately; defaults ON), edit the original per-profile presence screen, and view live status. Mod Menu is not mandatory: /rpc control opens the same screen in-game and /rpc config still opens the profile editor.
- /rpc off disables RPC for the current session. Turn Auto-start OFF in the control screen to prevent future launch attempts. Old saved enabled values are intentionally ignored; pairing, app ID and templates are preserved.
- Disable sends a best-effort clear on the worker promptly. Game shutdown allows up to 1.2 seconds for worker cleanup. Existing Android companion heartbeat is retained. Companion Alpha 2 APK is unchanged; its stale-presence/Stop Bridge behavior still needs device verification and a separate companion fix.
- The new JAR and Mod Menu configuration screen need CI and runtime validation on 1.19.2 Quilt Loader 0.29.1 / MJLauncher.

## Alpha 3: custom presence editor

- Open `/rpc config` in a world. Edit Details and State separately for Menu, Singleplayer and Multiplayer. Sample preview, timer toggle, reset per profile, Save & Apply or Cancel. No new GUI dependencies.
- Supported placeholders: `{activity}`, `{context}`, `{version}`, `{loader}`, `{dimension}`, `{mode}`, `{player}`, `{server}`. The last two opt into sharing a public player name or server-list display name; defaults do not include them. No address or coordinates are sent by default. Unknown placeholders remain literal. Empty text hides the corresponding field where supported.
- `{activity}` and `{context}` preserve the optional CPvP hook and Alpha 2 defaults. Changes save to the existing config and apply without restarting; the existing worker sends the next update. A disabled timer may be rejected/ignored by some Discord clients, so verify on device.
- Existing Android Companion Alpha 2 APK is intentionally unchanged: same wire protocol, SDK, pairing code, heartbeat and foreground service. No need to rebuild or reinstall the APK.
- Discord application title/icon are controlled by the registered application ID in Discord's developer portal. Custom large/small image fields and buttons are not implemented in this version.
- The editor and updated JAR need CI and runtime testing on Quilt 0.29.1 / MJLauncher.

## Alpha 2 changes

- Detect Android/OpenJDK launchers including MJLauncher and MojoLauncher; use a local Android companion instead of desktop Unix sockets.
- Authenticated loopback protocol (127.0.0.1:42719), random per-install 128-bit pairing key, HMAC-SHA256 challenge and authenticated replies, bounded messages and timeouts. No LAN listener, no Discord account tokens, no remote server.
- One Minecraft background worker; 10-second Android heartbeat (Alpha 3.1 replaces the old 30-second retry with manual enable), companion refresh of unchanged activity after 25 seconds, and 35-second inactivity clear for abrupt game exit. Timings are best-effort under Android scheduling.
- Report connected only after the companion receives an SDK success callback. This does not prove presence is visible to other users. /rpc on no longer immediately shows stale Disabled status; log transitions for diagnostics.
- Commands: /rpc appid ID, /rpc pair CODE, /rpc on, /rpc off, /rpc status, /rpc reconnect, /rpc unpair. Alpha 3.1 auto-start is enabled by default; manual fallback on failure. Existing config is migrated. Public Application ID default is 1582398046057140328.

## Minecraft mod build

GitHub Actions builds/tests the mod on pushes to this branch; download the artifact Minecraft-RichPresence-1.19.2-alpha3.2. Or use Java 17 and Gradle 8.6: gradle --no-daemon build. Output: build/libs/Minecraft-RichPresence-1.19.2-0.1.0-alpha.3.2.jar.

Replace the old JAR in mods. Do not install both. Install Companion Alpha 3.2. Keep existing config/hafiz-rich-presence.json. Use /rpc off to disable. Desktop users do not need the companion. Windows IPC remains unsupported.

## Android companion (source; requires official SDK)

The SDK's unauthenticated Rich Presence RPC works with a signed-in Discord Android client starting with Discord Social SDK 1.10. The companion is a separate Android application with a user-started foreground service and a JNI wrapper around the official SDK. Its source is in android-companion/. It is not a launcher modification and does not access a Discord user token.

1. Download the C++ Discord Social SDK 1.10 or newer from the official Discord developer portal. Extract the Android AAR named discord_partner_sdk.aar and place it at android-companion/app/libs/discord_partner_sdk.aar locally. Do not commit the AAR or credentials to GitHub.
2. Open android-companion in Android Studio with JDK 17, Gradle 8.7, Android SDK 35, NDK 27.0.12077973 and CMake 3.22.1. Build :app:assembleDebug. The APK is android-companion/app/build/outputs/apk/debug/app-debug.apk. ARM64 only. The regular Minecraft CI does not build this APK because the SDK is not bundled.
3. Install the APK on the Android device. Install/open Discord, sign in, enable activity sharing and avoid invisible status. Open Minecraft RPC Companion, allow notifications if requested, press Start bridge and copy its local pairing code.
4. Launch MJLauncher/MojoLauncher with Alpha 3.2 and enter a world. Run /rpc pair CODE, /rpc on, then /rpc status. Default Application ID may be changed with /rpc appid ID. Do not share the pairing code or upload the config.
5. Check the companion notification and Discord profile from another account/device. Stop bridge or /rpc off when finished. If the phone kills the game, heartbeat expiry is intended to clear activity. If the companion is killed, reopen it, start bridge and enable in Mod Menu or use /rpc reconnect. Android battery management may interfere.

The companion is experimental: SDK AAR and phone runtime must be tested. Minecraft CI passing is not evidence of a working APK or visible Discord status. No claim of successful Android SDK integration until the native build and device test pass. The Android foreground service adds a process and official SDK memory usage; benchmark before claiming low overhead. SDK docs:
- https://discord.com/developers/docs/social-sdk/release_notes.html
- https://docs.discord.com/developers/discord-social-sdk/development-guides/setting-rich-presence
- https://docs.discord.com/developers/discord-social-sdk/development-guides/account-linking-on-mobile

## Optional CPvP hook

Existing read-only contract unchanged: dev.hafiz.cpvp.PresenceHook, public static final int API_VERSION=1, public static Map<String,String> snapshot() on the client thread. No dependency on CPvP Bridge; vanilla state is used if absent. Provider needs separate CPvP work. No private coordinates, username, server address or world name in vanilla activity. Do not include any secrets in hook text.

## Verification

CI compiles the 1.19.2 mod and runs the presence/protocol tests. Android APK compilation, SDK callback behavior, Discord display, ColorOS lifecycle, force-close cleanup, and RAM impact require the real SDK and device test. No Android binary or SDK has been committed.
