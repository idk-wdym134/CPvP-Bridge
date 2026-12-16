# CraftRelay — Minecraft Rich Presence 1.19.2 Alpha 4 OAuth

Experimental authenticated Android Rich Presence branch for Quilt Loader 0.29.1+ / QFAPI and Java 17+. Standalone client mod. Based on Alpha 3.2; it preserves per-profile custom presence, Mod Menu controls, saved startup preference, pairing, and manual retry. Desktop IPC is unchanged.

## Important: configure the Discord application first

Use the existing application ID `1582398046057140328` **only if you control that Discord application**. In Discord Developer Portal > OAuth2, enable Public Client for this private test and register exactly:

```
discord-1582398046057140328:/authorize/callback
```

Enable Social SDK for the application. No client secret is needed or permitted in the app. This APK's ID and redirect are fixed at build time; a different application ID requires changing the shared protocol ID, C++ application ID and manifest redirect together and rebuilding. Do not use another developer's application ID.

## Install and test

1. Download matching Alpha 4 JAR and ARM64 Companion APK from the private CraftRelay build workflow. Keep Alpha 3.2 as a backup. Remove the old JAR from mods. Android may require uninstalling the old debug APK if its signing certificate differs; re-pair in that case.
2. Open the Companion and select Link Discord / Start bridge. Authorize only in the official Discord app/browser. The notification should say Discord authorized; waiting for Minecraft. If authorization is denied, fails or expires, stop the bridge and try again.
3. Start Minecraft. Use /rpc appid 1582398046057140328 if the saved application ID differs; /rpc pair CODE if the key changed, then /rpc on and /rpc status. The code is a local pairing key, not a Discord token. Never share it.
4. Check presence from another Discord account/device. Run /rpc off; record time until presence disappears. Test /rpc on again, then Stop bridge / disconnect. Test normal quit and abrupt game death with Companion still alive.

## OAuth and cleanup changes

- SDK-managed OAuth2 Authorization Code + PKCE via mobile deep link, public client token exchange, UpdateToken and Connect. Only the official presence scopes are requested.
- No password, raw Discord user token, client secret, or persistent OAuth token storage. Tokens stay in SDK memory for the service session; authorize again after stopping or token expiry. No automatic refresh in this experimental branch. Do not log credentials.
- The Companion requires SDK Ready before UpdateRichPresence or ClearRichPresence, and never falls back to unauthenticated Android RPC. Protocol magic is changed so Alpha 3.x and 4 cannot silently mix. Android app ID mismatch is rejected.
- RPC OFF clears while authenticated and preserves the connection for another /rpc on. The heartbeat expires after 20 seconds of inactivity. Clear attempts are bounded and canceled before a new activity. Explicit Stop bridge allows the clear to dispatch, disconnects asynchronously and pumps until Disconnected or a bounded timeout.
- Local clear success is not remote verification. Abrupt process death may still leave stale activity. OAuth has not yet been proven to solve Discord headless-session symptoms. The authenticated SDK may consume additional memory/network resources.

## Build

JAR: Java 17 / Gradle 8.6, `gradle --no-daemon build`. Output `build/libs/Minecraft-RichPresence-1.19.2-0.1.0-alpha.4.jar`.

APK: official Discord Social SDK AAR (private approved input), Java 17 / Gradle 8.7, SDK 35, NDK 27.0.12077973, CMake 3.22.1, `:app:assembleDebug`. ARM64 only. The private CraftRelay workflow reconstructs and checks the AAR; no SDK binaries or credentials are in this source branch. Never publish restricted SDK files.

Official documentation:
- https://docs.discord.com/developers/discord-social-sdk/development-guides/account-linking-on-mobile
- https://docs.discord.com/developers/discord-social-sdk/development-guides/setting-rich-presence
- https://github.com/discord/discord-api-docs/issues/8576

CI and device verification are required. No claim of successful OAuth or stale-presence resolution before actual runtime test.
