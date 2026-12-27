<p align="center"><img src="docs/media/duolinks-icon.png" width="96" alt="duolinks" /></p>

# duolinks

[简体中文](README.zh-CN.md) · v0.90.1

duolinks uses your phone’s light sensor to adjust Windows display brightness over a local network. It also turns your phone into a customizable shortcut pad. No ADB or USB cable is needed for everyday use.

## Screenshots

![Lighting on Windows](docs/media/windows-lighting.png)

<p align="center">
  <img src="docs/media/windows-workbench.png" width="49%" alt="Windows Workbench" />
  <img src="docs/media/windows-statistics.png" width="49%" alt="Windows Statistics" />
</p>

<p align="center">
  <img src="docs/media/android-workbench.png" width="225" alt="Android Workbench" />
  <img src="docs/media/android-statistics.png" width="225" alt="Android Statistics" />
  <img src="docs/media/android-ambient.png" width="225" alt="Android always-on display" />
</p>

Screenshots use the actual app interface with example data: isolated Chromium for Windows and an API 35 Android native UI simulation (not a physical phone; the always-on preview uses its fallback image).

## The desk lamp

### Startup

![Ordinary lamp startup](docs/media/lamp-launch.gif)

### Interactions

![Tap, double-tap and long-press interactions](docs/media/lamp-interactions.gif)

There is also a 1% chance of a hidden startup easter egg.

## Features

- **Brightness:** Automatic or manual adjustment, calibration, timed locks and nightly rules. When two sensors are available and enabled, the higher valid reading is used.
- **Warmth:** Manual, day/night or automatic ambient-light adjustment. Warmth is an application setting, not a measured color temperature.
- **Workbench:** Arrange shortcut tiles for the active window, apps, screenshots, volume and keyboard controls. Optional PC-local voice transcription can enter text into the active window without submitting it.
- **Always-on display:** Interactive 3D lamp and shortcuts. Dimming and pixel shifting help reduce burn-in risk but cannot guarantee prevention.
- **Statistics:** Opt-in daily light and PC activity history, plus estimated phone-use overlap. Missing data is not counted as zero.
- **Language:** English and Simplified Chinese. Each app follows its own system language by default, with a manual override in Settings. This does not change the voice transcription language.

### Away mode

Enable this separately on the paired phone and PC. If the phone stays unlocked with duolinks in the background and the PC is idle for one minute, Windows shows a translucent background and can dim the display. Moving the mouse, using the keyboard, or leaving that phone state brings the desktop back. The feature uses presence heartbeats; it does not monitor which app is open or require a motion gesture.

## Getting started

1. Connect both devices to a **trusted private network** and start the Windows LAN service.
2. Enter the PC address and pairing token on Android (default port **8765**).
3. Grant just the controls you want on Windows, then calibrate brightness or add Workbench shortcuts.

Pairing alone does not grant remote-control permissions.

## How it works

```mermaid
flowchart TD
  A["Android light sensor"] --> B["Lux over authenticated LAN HTTP"]
  B --> C{"Windows brightness mode"}
  C -->|"Automatic"| D["Map fresh lux through calibration profile"]
  C -->|"Manual or locked"| E["Keep chosen level"]
  D --> F["Adjust supported display"]
  F --> G["Return actual brightness to Android"]
  E --> G
  H["Android Workbench"] --> I["Check action and permission"]
  I -->|"Allowed"| J["Run on Windows"]
```

## Build

- Windows: 64-bit Windows, Go and Microsoft Edge WebView2 Runtime. From `windows/`, run `build-windows.cmd`.
- Android: Android 8.0 (API 26) or later. From `android/`, run `gradle :app:assembleDebug` with the required Android SDK and Java tools.

See the [build guide](docs/BUILD.md), [Windows source](windows/) and [Android source](android/README.md) for the exact prerequisites and commands. No signing keys are included. Android updates require the same signing identity as the installed app; Windows binaries do not have a publicly trusted Authenticode signature.

## Notes

- Brightness, warmth, sensor availability, hotspot connectivity and background behavior depend on hardware, drivers and Android vendor policies. DDC/CI may need to be enabled for external monitors. Physical device compatibility still needs testing.
- The LAN connection is **HTTP, not encrypted**. Keep the pairing token private. Never forward the service port or expose it to the internet. [Security](SECURITY.md)

[Protocol](docs/PROTOCOL.md) · [Changelog](CHANGELOG.md) · [Source checksums](SOURCE-SHA256.txt)

## Licensing

Third-party licenses are included with their respective components. No project-wide open-source license has been selected for the original duolinks code.
