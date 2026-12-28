# duolinks v0.91.5 — Android

# Settings navigation / 设置导航

设置 → **应用外观**（第四项）→ **皮肤**。不需要配对电脑。明暗模式、壁纸、丝绸动态和界面语言也在这里。常亮屏和离席状态位于单独的「常亮与离席」。

Settings → **Appearance** (fourth category) → **Skin**. No PC pairing is required. Color mode, wallpaper, silk animation and language are local preferences. Always-on and away state remain separate.


Windows companion required for remote operations. Android 8.0/API 26 and later. Release package app.lanpocket.remote.v3, versionName 0.91.5, versionCode 83.
## Interface language
The first launch follows Android’s display language. Chinese locales use Simplified Chinese; other locales use English. In **Settings → Appearance → Language**, choose **System default**, **简体中文** or **English**. A manual choice survives restarts and is local to this phone. The picker does not change PC language, dictation output, custom app names, the workbench layout or pairing.
## Build
Install Android Studio or JDK 17, Gradle 8.9, Android SDK Platform 35 and SDK Build Tools 35.0.0. AGP is pinned to 8.7.3. Gradle can fetch the pinned build plugin from Google's Maven repository; no third-party runtime dependency beyond standard Android APIs and the embedded Three.js library. From this directory:
```sh
gradle :app:assembleDebug
gradle :app:assembleRelease
```
The latter creates an unsigned release. Set ANDROID_HOME or local.properties sdk.dir for your own SDK. Do not commit local.properties or signing credentials. For a fully offline standalone build with SDK installed, use Java 21 (compiler + jar module) and Bash:
```sh
export ANDROID_JAR="$ANDROID_HOME/platforms/android-35/android.jar"
export BT="$ANDROID_HOME/build-tools/35.0.0"
bash tools/build-linux.sh
```
Portable path outputs build-portable/duolinks-Android-v0.91.5-unsigned.apk. Signing is separate and must use YOUR authorized private signing identity. No signing key is distributed. A different signing identity cannot install over an existing release.
## Tests
Pure Java protocol checks can run with JDK 21 and an independently obtained org.json:json:20250107 jar (test-only): `JSON_JAR=/path/to/json.jar bash tools/test-protocol.sh`. tests/*.java includes original integration/native regression fixtures for maintenance, not packaged into the app. Native fixture sources target Robolectric 4.14.1/API 35 and JUnit 4.13.2; tests exercise synthetic events, not a real phone. 
## Privacy and security
Pair only with a trusted PC on a private local Wi-Fi/LAN. Legacy pairing uses LAN HTTP with a bearer credential; it is NOT encrypted against a hostile LAN peer. Do not forward the service port to the internet or use untrusted Wi-Fi. Pairing secrets are protected by Android Keystore and never stored in this repository. Phone sensor and phone activity estimates require user-controlled permissions/opt-in; voice capture needs microphone permission and is user-initiated. Do not commit exported statistics, tokens, screenshots or audio recordings. NFC tags open the app only and do not contain tokens. 
## Third-party notice
See THIRD_PARTY_NOTICES.md. No open-source license is assigned for the project's original source/assets here; repository owner decides release licensing before public distribution.

## v0.90.4 statistics
Authorized Windows daily totals and hourly series retain active PC time and phone overlap. On updated PCs the new optional `pcIdleSeconds`, `idleObservedSeconds`, and `estimatedSlackingSeconds` fields describe only observed unlocked/awake session intervals without keyboard or mouse input for at least five minutes. Phone overlap is part of active time; idle is separate, and the server supplies the non-overlapping total estimate. Older/missing values are marked not recorded, never fabricated as zero. Idle does not establish that a person was actually slacking. No Android permissions or data collection were added.

## v0.90.4 display metrics and sync presentation
Lighting, recommended/actual brightness and warmth use fixed-height one-line tabular metrics with a 180 ms display-only numeric interpolation. New readings cancel and retarget the previous animation; unavailable values and direct manual drag feedback are immediate. The current target is available to accessibility without waiting. Reduced motion, power saving, AOD and background activity disable numeric animation, so brightness control and sensor traffic are unchanged. The ambient-light title is stable; local estimates are distinguished by an approximation mark and accessible source description. Transient confirmation waits stay quiet; a persistent wait of four seconds receives a subdued orange indicator and a fixed-height notice; disconnection, unpairing and calibration remain explicit.

## Pairing two phones
On the PC create an invitation for each phone. On Android open **Settings → Connection and permissions → Pair with PC invitation**, enter a display name and paste the complete invitation shown on the trusted PC. Do not share it. Each phone has its own revocable token. Capabilities are granted separately by the PC. Selecting a primary phone on the PC selects the light/away source, not permission to use the workbench. Authorized statistics show this phone’s observed time and the all-phone union, not the other phone’s identity.
A trusted PC may be rediscovered after a LAN address change by bounded, credential-free multicast/broadcast queries. Identity is verified using the pinned TLS public key; unverified machines receive no token. The TLS endpoint defaults to 8766 and discovery to UDP 48765. A reachable private VPN address (including IPv4 CGNAT) may be entered manually with the existing pinned pairing. VPNs that do not carry multicast require a known reachable address. Isolated guest networks, public port forwarding and internet relay are not supported. Legacy pairings remain at their saved address and do not gain multi-phone grants automatically.


## Local QR pairing
The built-in scanner uses the device camera only while the scan screen is visible and decodes locally with the vendored, checksum-verified ZXing Core 3.5.3. No camera frames are retained or uploaded. It accepts only current duolinks v91 invitations; the user must confirm the PC identity and phone name before pairing. Manual paste remains available. Android Camera permission is optional and requested only when opening the scanner. Gradle and tools/build-linux.sh both consume the same pinned offline JAR.

### Release regression checks

`tools/test-release.sh` runs the portable build (Android SDK 35, JDK 21 or compatible), historical JVM protocol tests, a real loopback TLS interruption/recovery test using a temporary generated certificate, and optionally the SDK35 native Robolectric tests. Supply the build variables documented above. For native testing supply `ROBOLECTRIC_CP` (Robolectric and its resolved JUnit/AndroidX runtime dependencies) and `ROBOLECTRIC_DEP_DIR` (offline Android SDK35 framework JAR cache). No production device, PIN, token, certificate or signing key is used. Actual phone Wi-Fi radio, OEM background behavior, physical sensors, camera and display require device testing.

App-owned selection surfaces share the same translucent glass treatment: mode popovers, single/multiple choice dialogs (appearance, background, language, keyboard sound, workbench grid/actions/app combinations, shake binding, brightness lock/deadline/nightly schedule), installed-app selection, sensor source/position and legacy lock source/deadline dropdowns, and time pickers. App-owned forms and confirmation dialogs use the same rounded native window surface. Text remains opaque; Android's cross-window compositor blur is used only when API 31+ reports support. Otherwise the tinted translucent surface remains. System file, NFC, permissions and external chooser UI are not restyled.

To delete an individual workbench tile: open Workbench → Edit, tap the tile (long press is for reordering), choose the dedicated Delete tile button and confirm. The change affects only the local layout. An intentionally empty layout is saved as such; Restore default layout remains a separate action.

Workbench widths are fitted to the measured parent content area in physical pixels; the three-column template remains unchanged at supported phone widths. The grid uses whole-pixel tile widths/gaps and centers any leftover pixel; all horizontal/vertical spans, drag hit testing and AOD placement use the same geometry. Extremely narrow floating windows repack in order without modifying saved tiles. The AOD group clips its available width to the actual display insets before its pixel-shift offset.

## Appearance / 外观

Settings → Appearance → Skin offers Original, Cloud Porcelain, Year of the Goat, Pine Mist, Midnight Blue and Obsidian. Each phone stores its own choice. The background and the light/dark settings remain separate; selecting a skin does not remove a custom wallpaper. Screen-off controls stay black and the lamp keeps its selected finish. The native skin selector contains each design's story in Chinese and English.

设置中的「皮肤」可选择原版、云瓷、羊年新春、松雾、暮蓝、黑曜。选择仅保存在本机；自定义壁纸、动态丝绸、明暗模式和工作台布局不变。熄屏继续使用黑底，台灯保留皮肤材质。
