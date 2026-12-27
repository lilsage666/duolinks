<p align="center">
  <img src="docs/media/duolinks-icon.png" width="96" height="96" alt="duolinks" />
</p>

# duolinks

[简体中文](README.zh-CN.md) · v0.90.1

**Use your Android phone as a light sensor and a shortcut pad for Windows.**

Place your phone beside your monitor and duolinks can adjust your display brightness as the room gets brighter or darker. Switch to the Workbench to launch an app, take a screenshot, adjust the volume, or dictate into the active window. The phone and PC communicate over your local network. You don’t need ADB or a USB cable for everyday use.

## See it in action

![The Windows Lighting page: the desk lamp, ambient light reading and display controls](docs/media/windows-lighting.png)

*Windows Lighting shows ambient light and display brightness. Captured from the actual application interface in isolated Chromium with example readings.*

<p align="center">
  <img src="docs/media/windows-workbench.png" width="49%" alt="Windows Workbench with foreground-app shortcuts" />
  <img src="docs/media/windows-statistics.png" width="49%" alt="Windows daily statistics charts" />
</p>

*Windows Workbench and Statistics, captured in the same isolated preview environment.*

<p align="center">
  <img src="docs/media/android-workbench.png" width="225" alt="Android Workbench with large shortcut tiles" />
  &nbsp;
  <img src="docs/media/android-statistics-zh.png" width="225" alt="Android Statistics with daily light and activity charts in Chinese" />
  &nbsp;
  <img src="docs/media/android-ambient.png" width="225" alt="Android always-on desk display with interactive shortcuts" />
</p>

*Android Workbench (English), Statistics (Chinese), and the always-on display. Captured from the app’s native Android interface in an API 35 simulation with example data, not from a physical phone.*

### Meet the desk lamp

![The lamp leans in, fills the frame, then steps back into place](docs/media/lamp-peek.gif)

*The actual 3D lamp’s rare startup animation. The preview deliberately selects the 1% branch; normal launches are unchanged.*

## How the phone and PC work together

```mermaid
flowchart TD
  A["Android light sensor"] --> B["Send lux over the trusted LAN"]
  B --> C["Windows validates the pairing token"]
  C --> D{"Brightness mode"}
  D -->|"Automatic"| E["Map fresh lux through the brightness profile"]
  E --> F["Set a supported display's brightness"]
  D -->|"Manual or locked"| G["Keep the chosen setting"]
  F --> H["Report actual brightness to Android"]
  G --> H
  I["Android Workbench shortcut"] --> J["Windows checks the action and its permission"]
  J -->|"Allowed"| K["Run the shortcut on the PC"]
```

Pairing identifies the phone; Windows still controls which remote actions it can perform. The LAN transport is HTTP, not TLS.

## Pair your devices

1. Connect the PC and phone to the same **trusted private network**. Start the Windows app and enable its LAN service.
2. Open the Android app and enter the address and pairing token shown on the PC. The default port is **8765**.
3. On the PC, grant the phone only the controls you want to use. Pairing alone does not authorize remote keyboard input, display changes, or access to usage statistics.
4. Open the lighting page to check the current lux reading, or add your first shortcut to the Workbench.

**Interface language:** Each app follows its own device’s display language by default. For example, a Chinese phone can control an English Windows desktop without changing either interface. In Settings, select English or 简体中文 to override the system preference. Select the system option again to resume automatic language selection. Chinese-language devices use Simplified Chinese; other languages currently fall back to English. This setting changes the interface, not the voice transcription language.

## What you can do

| Feature | How it works |
| --- | --- |
| Adaptive brightness | Use ambient light from the phone, calibrate for your display, or lock the current level until a chosen time. If two independent sensors are available and enabled, use the higher valid reading. |
| Display warmth | Adjust warmth manually, by day and night, or in response to ambient light. The percentage is an app setting, not a measured color temperature. |
| Workbench | Arrange shortcut tiles for your active window, application launchers, screenshots, volume, and keyboard controls. Optional dictation uses a locally configured speech recognizer on the PC. |
| Desk display | An animated 3D lamp responds to touch and light. The low-light display can remain interactive; dimming and pixel shifting cannot guarantee protection against OLED burn-in. |
| Daily statistics | Opt in to track ambient light and active PC time. An optional estimate shows how much active PC time overlaps with phone use. Missing readings are not treated as zero. |

## Requirements and limits

- **Windows:** 64-bit Windows with Microsoft Edge WebView2 Runtime. Brightness control depends on the display and its driver; external displays may need DDC/CI enabled. Display warmth can be unavailable on unsupported output configurations.
- **Android:** Android 8.0 (API 26) or later. Sensor availability, background updates, and hotspot connectivity vary by device. A phone may have a rear light sensor without exposing it to third-party apps.
- **Local network:** The LAN protocol uses HTTP and does **not** encrypt traffic. Treat the pairing token as a secret. Do not expose the service to the internet or forward its port. See [Security](SECURITY.md) before enabling remote controls.
- Device testing remains important: automated checks do not establish compatibility with every physical display, phone sensor, or vendor’s background power policy.

## Build from source

See the [build guide](docs/BUILD.md), [Windows project](windows/), and [Android project](android/README.md). Windows uses Go and WebView2; Android uses the Android SDK. For a quick development build, run `build-windows.cmd` from `windows/` and `gradle :app:assembleDebug` from `android/` with the tools specified in the guides installed.

The maintained Android release uses the project’s existing signing identity. A build signed with a different key cannot update it in place. No signing keys are included here. The Windows executable does not carry a publicly trusted Authenticode signature.

[Protocol overview](docs/PROTOCOL.md) · [Changelog](CHANGELOG.md) · [Source checksums](SOURCE-SHA256.txt)

## Licensing

Third-party notices and licenses are included with their respective components. No project-wide open-source license has been selected for the original duolinks code.
