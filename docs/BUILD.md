# Build guide

[简体中文](BUILD.zh-CN.md)

Release: v0.90.1. No maintainer signing credentials are required to build from source.

## Windows

Install Windows 10/11 x64, Go 1.23 or a compatible newer version, and Microsoft Edge WebView2 Runtime.

```bat
cd windows
build-windows.cmd
```

Alternatively, from the Windows directory run `powershell -NoProfile -File scripts/build-windows.ps1 -Test`. The script downloads pinned upstream WebView2 loader files on the first build and verifies their SHA-256 hashes. Retain the included hardened vendored dependencies. Run `go test -mod=vendor ./...` and use `-race` with a suitable C toolchain.

Optional local speech transcription requires Python, faster-whisper, and a compatible model obtained separately. See [Windows README](../windows/README.md) for installation. The model and machine-specific configuration are not included.

## Android

Install Android Studio or Gradle 8.9, Android Gradle Plugin 8.7.3, JDK 17 and Android SDK platform 35 with Build Tools 35.0.0. A standalone Bash/SDK build is also provided (JDK 21). See [Android README](../android/README.md) for commands.

Use a debug key for local testing or your own securely stored signing key for releases. APKs signed by another identity cannot update an existing installation signed with the maintained identity.

## Test on your devices

Pair inside a trusted private network and grant only the required permissions. Verify synchronization with known test inputs, then test the actual display hardware, audio, screenshots, always-on mode, sensors, and vendor-specific background behavior. Do not set up internet-facing port forwarding.
