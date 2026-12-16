# CraftRelay — Alpha 4.4 Standalone Presence Engine

APK-only, versionCode 8; use the Alpha 4 JAR. Official SDK and encrypted OAuth unchanged. User-started foreground service stays active after closing UI, requests Android sticky recreation only with a saved login and user intent, and offers Stop bridge in the notification. No boot receiver or wake lock. Offline reconnect watchdog uses capped backoff; initial interactive authorization still times out. Clear is retried and deferred to authenticated reconnect; remote removal remains unverified. SDK numeric status/error diagnostics contain no credentials. Force stop and OEM restrictions can prevent recovery. CI and device testing required.

# CraftRelay — Alpha 4.3 Persistent Authentication (Alpha 4 JAR)

- APK-only, versionCode 7; same app ID, OAuth scopes, Android ARM64 ABI and wire protocol.
- Persist official SDK access/refresh tokens and expiry using app-private AES-256-GCM and Android Keystore; backup disabled. No raw tokens or secrets in logs.
- Restore saved access tokens; use official public-client RefreshToken when nearing expiry, when the SDK signals expiration, or when a stored token is rejected. Persist rotated tokens before updating SDK credentials.
- Retry disconnected SDK sessions up to three times without launching an authorization screen. SDK handles its own transient reconnects. Restart bridge if retries fail; forget saved login if authorization was revoked.
- Stop bridge and /rpc off keep the saved login. Explicit Forget saved Discord login deletes local credentials and stops bridge; remote OAuth revocation is via Discord Authorized Apps.
- Preserve the existing pairing code on an in-place signed APK upgrade. Debug signing may still require reinstall if certificates differ. No change to Alpha 4 JAR; it may require /rpc on again if it times out while SDK reconnects.
- Test first authorization, stop/start, /rpc off/on, process restart, reboot, network loss, refresh and explicit forget. On-device OAuth and stale-activity behavior are not yet verified. Timer behavior is still controlled by the existing mod.

# CraftRelay — Alpha 4.2 Companion OAuth crash fix (Alpha 4 JAR)

- Confirmed the official SDK input's SHA-256 matches the Alpha 4.1 build. Bytecode maps AuthenticationActivity.java:49 to WindowCompat.setDecorFitsSystemWindows(Window, boolean), introduced in AndroidX Core 1.5.0. Browser 1.8.0 alone declares Core 1.1.0; the local SDK AAR has no Maven transitive dependency metadata.
- Explicitly declare AndroidX Core 1.13.1; keep Browser 1.8.0, ARM64, minSdk 26, compileSdk 35, targetSdk 34 and the original SDK input.
- Preflight the authentication method signatures before starting the foreground service. On a linkage failure, the app stays on the main screen and records the error. Diagnostics include strictly filtered JVM missing-method signatures, not raw OAuth messages.
- APK version 0.1.0-alpha.4.2, versionCode 6. No changes to the Minecraft Alpha 4 JAR, wire protocol, app ID, scopes, PKCE flow or clear/disconnect logic. Direct RPC is deliberately not substituted, so we can test the OAuth stale-presence hypothesis.
- Install the APK, keep the existing Alpha 4 JAR, tap Link Discord / Start bridge, authorize, and test /rpc off, Stop bridge, heartbeat expiry and normal game exit. Export latestlog.txt if any step fails. Debug signing may require reinstall and re-pairing; export the log first.
- Build and on-device OAuth verification are required. This patch targets the diagnosed linkage error, not a proven fix for all crashes or stale presence.

# CraftRelay — Alpha 4.1 Companion Diagnostics (Alpha 4 JAR)

## APK-only diagnostics update

Use the existing Alpha 4 Minecraft JAR. Android protocol, application ID, OAuth scopes and flow remain unchanged to reproduce the crash with instrumentation.

- Companion writes bounded private `latestlog.txt` (256 KiB), appending across restarts and syncing checkpoints to storage. No storage permission or crash report shortcut is required.
- View, Copy or Export latestlog.txt in the app. Export uses Android's document picker; choose Downloads.
- If Link Discord crashes, reopen the app without pressing Link Discord again and export the log. Java uncaught exceptions include class and stack frames, not raw exception messages. Android 11+ previous-process exit reason/status is recorded when available. Native crashes may lack a symbolized stack.
- JNI checkpoints bracket SDK construction, PKCE, Authorize, first callback pump, token exchange and Connect. Browser resolver and Custom Tabs provider count are logged. No raw OAuth credentials, pairing key, callback URI or presence text is intentionally written.
- No new signing keystore is configured. Reinstall may still be required if debug signing differs; export any log before uninstalling. Re-pair after reinstall.
- This update diagnoses, rather than claiming to fix, the authorization crash. CI and device tests are required.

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
