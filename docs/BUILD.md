# Build guide

[简体中文](BUILD.zh-CN.md)

Release: v0.91.2 (Android versionCode 80). No maintainer signing credentials are required to build from source.

## Windows

Install Windows 10/11 x64, Go 1.23 or a compatible newer version, and Microsoft Edge WebView2 Runtime.

```bat
cd windows
build-windows.cmd
```

Alternatively, from the Windows directory run `powershell -NoProfile -File scripts/build-windows.ps1 -Test`. The three original, SHA-256-checked redistributable WebView2Loader DLLs are included in the vendored dependency tree so a configured toolchain can build offline. Retain this exact dependency and its notices. Run `go test -mod=vendor ./...`; use `-race` with a suitable C toolchain. See the [Windows README](../windows/README.md) for platform-specific steps.

Optional local speech transcription requires Python, faster-whisper, and a compatible model obtained separately. The model and machine-specific settings are not included.

## Android

Install Android Studio or Gradle 8.9, Android Gradle Plugin 8.7.3, JDK 17 and Android SDK platform 35 with Build Tools 35.0.0. A standalone Bash/SDK build is also available (JDK 21). The local QR scanner's Apache-2.0 ZXing Core 3.5.3 JAR is included with its checksum and license; the portable build uses it directly. See [Android README](../android/README.md) for commands.

Use a debug key for local testing or your own securely stored release signing key. An APK signed by another identity cannot update an existing installation signed with the maintained identity.

## Test on your devices

Pair inside a trusted private network using the PC's invitation and check its fingerprint. Grant only the required capabilities. Test with known readings before trying display settings on real hardware. Read-only diagnostics and isolated mock tests do not guarantee physical brightness, warmth or vendor-specific background behavior. Verify audio, screenshots, always-on mode, sensors, camera scan and background behavior on each target device. Never expose LAN listeners via internet-facing port forwarding.