# duolinks v0.90.1 — Android
Windows companion required for remote operations. Android 8.0/API 26 and later. Release package app.lanpocket.remote.v3, versionName 0.90.1, versionCode 64. v0.90.1 freezes the V50 lamp and behavior.
## Interface language
The first launch follows Android’s display language. Chinese locales use Simplified Chinese; other locales use English. In **Settings → Language**, choose **System default**, **简体中文** or **English**. A manual choice survives restarts and is local to this phone. The picker does not change PC language, dictation output, custom app names, the workbench layout or pairing.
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
Portable path outputs build-portable/duolinks-Android-v0.90.1-unsigned.apk. Signing is separate and must use YOUR authorized private signing identity. No signing key is distributed. A different signing identity cannot install over an existing release.
## Tests
Pure Java protocol checks can run with JDK 21 and an independently obtained org.json:json:20250107 jar (test-only): `JSON_JAR=/path/to/json.jar bash tools/test-protocol.sh`. tests/*.java includes original integration/native regression fixtures for maintenance, not packaged into the app. Native fixture sources target Robolectric 4.14.1/API 35 and JUnit 4.13.2; tests exercise synthetic events, not a real phone. 
## Privacy and security
Pair only with a trusted PC on a private local Wi-Fi/LAN. LAN HTTP uses a bearer credential; it is NOT encrypted against a hostile LAN peer. Do not forward the service port to the internet or use untrusted Wi-Fi. Pairing secrets are protected by Android Keystore and never stored in this repository. Phone sensor and phone activity estimates require user-controlled permissions/opt-in; voice capture needs microphone permission and is user-initiated. Do not commit exported statistics, tokens, screenshots or audio recordings. NFC tags open the app only and do not contain tokens. 
## Third-party notice
See THIRD_PARTY_NOTICES.md. No open-source license is assigned for the project's original source/assets here; repository owner decides release licensing before public distribution.
