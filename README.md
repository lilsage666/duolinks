<p align="center"><img src="docs/media/duolinks-icon.png" width="96" alt="duolinks" /></p>

# duolinks

[简体中文](README.zh-CN.md) · Windows 0.91.6 / Android 0.91.5 · [Downloads](https://github.com/lilsage666/duolinks/releases)

**An Android light sensor and a shortcut pad for your Windows desk.**

Place your phone next to your monitor. duolinks can follow the light in the room, while the same phone gives you quick access to apps, media controls, screenshots, shortcuts and voice input. Everyday control runs over a local network, without ADB or a USB cable.

[See the five lamp finishes](#skins)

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

Screenshots are from earlier builds of the actual interfaces and use example data; newer releases refine the layout and control menus. They were captured in isolated Chromium for Windows and an API 35 Android native UI simulation (not a physical phone; the always-on preview uses its fallback image).

## The desk lamp

### Startup

![Ordinary lamp startup](docs/media/lamp-launch.gif)

### Interactions

![Tap, double-tap and long-press interactions](docs/media/lamp-interactions.gif)

There is also a 1% chance of a hidden startup easter egg.

## Skins

Open **Settings → Appearance → Skin** on Android or Windows. Each device remembers its own choice, so you can keep **Original** on the PC and try a different finish on the phone. Skins change the lamp, background and controls, not your brightness settings or pairing.

| Lamp preview | Finish |
| :---: | :--- |
| <img src="docs/media/skins/porcelain.png" width="144" alt="Cloud Porcelain lamp" /> | **Cloud Porcelain**<br>The shade takes its blue tint from white porcelain beside an overcast window. Three fine ripples circle the rim. |
| <img src="docs/media/skins/lunar.png" width="144" alt="Year of the Goat lamp" /> | **Year of the Goat**<br>Turn the vermilion shade to see two gold lines curl into ram’s horns, a Lunar New Year wish for good fortune. |
| <img src="docs/media/skins/forest.png" width="144" alt="Pine Mist lamp" /> | **Pine Mist**<br>Sage green meets aged brass. Turn the shade and fine pine-needle markings come into view. |
| <img src="docs/media/skins/midnight.png" width="144" alt="Midnight Blue lamp" /> | **Midnight Blue**<br>A deep blue shade recalls the last light before nightfall. A few stars mark the rim around the soft white bulb. |
| <img src="docs/media/skins/obsidian.png" width="144" alt="Obsidian lamp" /> | **Obsidian**<br>The charcoal satin shade keeps reflections soft. Warm copper catches the light on the arm and hinges. |

<details>
<summary>Where to find skins on Android</summary>

<img src="docs/media/android-appearance-en.png" width="250" alt="Android Appearance settings" />

</details>

[Design references and rendering notes](docs/FINISHES.md)

## What you can do

- **Lighting:** See live ambient light, recommended and actual display brightness. Use automatic or manual control, calibration, offsets, timed locks or a nightly lock. With two valid enabled light sensors on one phone, duolinks uses the higher reading.
- **Warmth:** Choose manual, day/night, or automatic ambient-light adjustment. Regional sunrise/sunset can be synchronized if you enable it. Warmth is an application percentage, not a measured color temperature.
- **Two phones:** Pair up to two phones independently. Choose the primary phone on Windows for lighting and Away mode. Both phones can use the Workbench according to their own permissions.
- **Workbench:** A ready-to-use phone layout for navigation, voice, screenshots, Windows key, media and volume. Add or remove tiles, rearrange them, change individual sizes, launch apps or groups of apps, and optionally bind shake gestures. Existing customized layouts are preserved.
- **Voice:** Optional PC-local speech recognition enters text into the selected foreground app without automatically submitting it. The separate app-voice shortcut can invoke a supported foreground app's native voice input.
- **Desk display:** An interactive 3D lamp with a soft volumetric light beam, physical click/spring/hinge Foley and a low-light always-on interface that retains shortcuts. Brightness can follow room light; pixel shifting helps reduce burn-in risk but cannot guarantee prevention.
- **Statistics:** Opt-in daily light and PC usage charts. Each phone's activity is counted separately, and overlapping phone time is counted once in the combined total. PC idle time is an additional estimate, not a productivity measurement. Missing data is not zero.
- **Interface:** A compact lighting page and a consistent glass material for app-owned selectors and dialogs. Windows can follow the system instead; high-contrast accessibility takes precedence. Android uses background blur on supported Android 12+ devices and a readable fallback otherwise. System prompts keep their own appearance.
- **Language:** English and Simplified Chinese. Each device follows its own system language by default, with a manual override in Settings. Interface language does not change transcription output.

### Away mode

Enable it on the paired devices. If the selected primary phone stays unlocked with duolinks in the background and the PC is idle for a minute, Windows can display a translucent background and lower brightness. PC input or the phone leaving that state restores the desktop. This uses presence signals rather than recording which apps are open or requiring a pickup gesture.

### Compatibility diagnostics

On Windows, open Settings → Device compatibility. The read-only check reports active display routes, monitor/driver information, WMI/DDC/CI brightness availability, SDR/HDR and color capability, connection state and permissions. Generate a locally redacted report, then review, copy or save it yourself. Diagnostics do not perform brightness or gamma write tests and do not upload the report automatically.

## Getting started

1. Connect the Windows PC and Android phone to the same **trusted private network**. Start the Windows LAN service.
2. On Windows select **Connection → Pair a new phone** to create an invitation. Scan the QR code or paste the invitation in the Android connection page, then confirm the PC identity and phone name. The invitation is short-lived and single-use.
3. On Windows enable only the permissions you want each phone to have. Pair a second phone separately and choose which one supplies the desktop's light readings.
4. Open Lighting, calibrate a supported display if needed, or start using the Workbench.

New pairings verify the PC's saved public key over TLS (default TCP **8766**). If its private LAN address changes, the app can attempt local rediscovery (UDP **48765**) or reconnect using a manually entered reachable address without giving up identity verification. Connections reuse the active network where possible. The status distinguishes a delayed synchronization from an actual disconnect, and diagnostics offer a fixed reason rather than raw network data. Reconnection still depends on the phone's background policy and reachability. Local discovery is not internet relay. Older HTTP pairings (TCP **8765**) need explicit migration to secure pairing; they do not automatically share new device grants.

Pairing alone does not grant remote-control permissions. Do not share invitations or forward service ports to the internet.

## How it works

![duolinks architecture: two independently paired Android phones, trusted LAN and local Windows controls](docs/media/how-it-works.png)

The primary phone supplies light and Away-state inputs. Both paired phones can use authorized shortcuts and opt-in statistics. Windows verifies their identities and requested permissions, then performs supported actions locally.

## Build

- Windows: Windows 10/11 x64, Go 1.23 or newer and Microsoft Edge WebView2 Runtime. From `windows/`, run `build-windows.cmd`. The source includes pinned SDK loader binaries and vendored Go dependencies.
- Android: Android 8.0 (API 26) or later. From `android/`, run `gradle :app:assembleDebug` with the SDK and Java tools specified in the guide.

See the [build guide](docs/BUILD.md), [Windows source](windows/README.md) and [Android source](android/README.md). No signing keys are included. Android updates require the same signing identity as the installed app. Windows executables do not carry a publicly trusted Authenticode signature.

## Compatibility and safety

- Brightness uses WMI for a confirmed active internal display or DDC/CI for an eligible external monitor with readable capabilities and range. Some monitors require enabling DDC/CI. Multiple active outputs, virtual or ambiguous displays pause hardware writes; read-only diagnostics do not prove future write support. Failed or unconfirmed writes may pause control for safety.
- Warmth requires a suitable confirmed single-display SDR/GDI gamma configuration. HDR and other unsupported color configurations can restrict it. This is not a medical feature or a calibrated color-temperature meter.
- Sensor availability, hotspots/VPN discovery, Android background service behavior and always-on display depend on hardware and vendor policies. A rear sensor is useful only if Android exposes it. Automated tests are not evidence of universal physical-device compatibility.
- Use only trusted private networks; legacy HTTP is unencrypted. See [Security](SECURITY.md) and [multi-device pairing details](windows/MULTIDEVICE.md).

[Protocol](docs/PROTOCOL.md) · [Changelog](CHANGELOG.md) · [Source checksums](SOURCE-SHA256.txt)

## Licensing

Third-party licenses and CC0 recordings' source notices accompany their components. No project-wide open-source license has been selected for the original duolinks code.
