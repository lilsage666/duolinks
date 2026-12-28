# duolinks Windows v0.91.6
Windows 10/11 x64, Microsoft Edge WebView2 Runtime, Go 1.23 or newer (release built with Go 1.27.5). Build from this directory with `build-windows.cmd` or `powershell -NoProfile -File scripts/build-windows.ps1 -Test`. The complete source includes the three pinned Microsoft WebView2 SDK loader DLLs under their original BSD-3-Clause license; the build script verifies their SHA256 hashes before building offline. All modified Go dependencies are vendored for reproducibility. Do not run go mod vendor over this tree without reapplying local navigation hardening. Output: dist/duolinks-Windows-v0.91.6.exe and companion files. Exit an existing tray instance before launching. No Authenticode signature is supplied.
Optional local-only speech recognition: run setup-local-voice.ps1 manually to install pinned faster-whisper 1.2.1 and a base model. Setup is optional and requires internet; actual recognition uses local CPU model. No package credentials or model weights are included. Dependency version hashes are recorded in go.sum. Protocol and original settings paths deliberately unchanged to support upgrades; LAN pairing, privacy permissions and local data remain on the user's device.
The project author has not yet selected a public source license; consult repository owner before publication or redistribution. Third-party notices below apply separately.

Display language: Settings → Appearance → Display language. System default uses the Windows display language; Chinese-language systems display Simplified Chinese, and other systems display English. A manual selection is saved on this computer.

## v0.91.6
- Appearance is the fourth Settings category on both Windows and Android. Choose a skin, wallpaper, motion, or language here. Windows also offers app material controls. Lamp & feedback keeps interaction and sound controls; device permissions remain scoped to the selected phone.
- Clearer Workbench editing and removal controls; removing a shortcut never uninstalls the application. Existing authorization and save behavior remain unchanged.
- Unified selection menus with translucent glass surfaces, accessible contrast and keyboard controls. Settings → Appearance → Selector material: Glass (default) explicitly enables app-owned translucent menus; System default follows Windows reduced-transparency preferences, while high-contrast and reduced-motion remain respected. System-native dialogs remain unchanged.
This is the public version selected for the complete, latest development build. It includes all changes described below; the prior 0.92.x/0.91.x internal development labels are historical and do not imply a rollback of features. Protocol v91, configuration schemas, existing pairing identities and permissions remain unchanged.
- Stable LAN connection: secure listener retains its 32-connection limit, expires unused keepalive connections after 8 seconds, and records a bounded capacity diagnostic event. Foreground and voice-readiness status observations no longer block authenticated heartbeats; actual actions still revalidate permissions and target state.

## Development history: v0.92.5
- Refined lighting page top whitespace and display-control spacing. Hardware, networking, permissions and lamp rendering are unchanged.

## v0.92.4
- Fixes real internal display WMI providers which return no ReturnValue on successful writes: absent/null goes through exact same-monitor readback, not a false failure; explicit refusal remains protected.
- Slow warmth-driver operations no longer block status and sensor heartbeats; current remote grants are always rechecked. Local ambient warmth uses trusted selected-phone lux independently of remote manual control authorization.
- Refined lighting page proportions and grouped less-used workbench permission toggles.

## v0.92.3
- Internal-display WMI waits for exact delayed readback without repeating a hardware write; a preflight failure no longer permanently disables the route. An acknowledged but unconfirmed write may recover only once a fresh read verifies the exact same target/level, while explicit refusal or unknown dispatch stays safely paused.
- Adjusted lamp air glow and opacity for visible but softer volumetric light.

## v0.92.2
- Larger native-input-backed permission toggles in the paired-device settings. Confirmation, dependency checks and per-device authorization semantics are unchanged; immediate rejected requests now reliably recover the controls. The connection shortcut sits beside the selected phone, leaving calibration and warmth in the bottom row.

## v0.92.1
- Fixes blank startup: the private embedded WebView document is served directly from process memory via one reserved virtual HTTPS URI, with no data-URL length expansion, network listener or temporary HTML file. Exact navigation/source allowlist, nonce CSP and token-bound bridge are retained. Failed initialization is reported explicitly.

## v0.92
- Active-display hardware control is capability-based: internal panels use an exact active WMI instance with a verified method; external displays require DDC/CI brightness capability, a readable range and a unique physical handle bound to the active DisplayConfig target. Multi-output, virtual or ambiguous topologies pause hardware writes. Unsupported values are not synthesized; automatic/hold/calibration respect attainable levels and confirmed readback. Explicit restoration never guesses another display. A failed write/readback pauses routine control until service restart.
- Local device compatibility diagnostics show Windows/graphics driver family and version, manufacturer/model codes, physical vs virtual connector, brightness route/read status, SDR/HDR and GDI gamma read capability, network service and authorization/feature states. They do not probe writes. Generate, copy or save a bounded, sanitized text report only with the user's explicit local actions; no upload. The report excludes raw monitor identifiers, addresses, credentials, user data and detailed usage/sensor history.
- Older collision-prone DDC identities are not reused for calibration or recovery. A clearly confirmed discard action can remove an incompatible old recovery marker without changing brightness or deleting the saved calibration. Existing exact WMI identity/preferences retain their scope.
- No universal monitor/driver guarantee or multi-screen group control. Display diagnostics are read-only and cannot guarantee writable firmware support. The current Windows QA verified one Sharp internal panel via WMI + SDR/GDI readback, no hardware writes. External display, HDR, physical hot-plug and unusual drivers were covered by policy/fixture tests rather than physical samples.
- Windows APIs: [WmiMonitorBrightness](https://learn.microsoft.com/windows/win32/wmicoreprov/wmimonitorbrightness), [WmiMonitorBrightnessMethods](https://learn.microsoft.com/windows/win32/wmicoreprov/wmimonitorbrightnessmethods), [DisplayConfig target name](https://learn.microsoft.com/windows/win32/api/wingdi/ns-wingdi-displayconfig_target_device_name), [GetMonitorBrightness](https://learn.microsoft.com/windows/win32/api/highlevelmonitorconfigurationapi/nf-highlevelmonitorconfigurationapi-getmonitorbrightness).

## v0.91.7
- Lighting controls use an open plane with subtle top/bottom dividers instead of a nested card. Settings, workbench, statistics and dialogs share consistent spacing, typography, icon sizing, focus indication and responsive controls. All service, authorization and sound behavior is unchanged.

## v0.91.6
- Real CC0 Topre (default) and Hako mechanical keyboard recordings with five geometry-dependent key variants, plus actual spring/wood/hinge/rotary/switch Foley. Existing tactile, clicky and mute choices remain. Sound level and foreground/recording safety are unchanged. See ui-sfx/CC0-NOTICES.md and FOLEY manifests for provenance and file hashes.

## v0.91.6
- Device grants are individually scoped and updated atomically; switching or upgrading a secondary phone no longer resets the primary phone's light or away state. Service stop cancels admitted requests and drains authority before restart.
- TLS stays available when local UDP discovery is unavailable; the same discovery socket is retried without changing the server identity or device authorization. Manual address entry still verifies the saved PC public key.
- Slow small bodies and large JSON responses cannot hold desktop authorization while waiting on the network; complete responses are bounded, with explicit errors instead of truncation.
- Concurrent phone voice sessions cannot silently replace another phone's active ticket. Mouse input checks the native result. Scheduled brightness lock preserves a bounded deadline across driver failures; untrustworthy lux cannot drive measured holds or ambient warmth. Sleep intervals are not backfilled in usage statistics.
- The Silk choice has a separate animation switch; prior static/dynamic and photo-wallpaper settings are preserved. The lamp stops rendering while inactive and safely attempts WebGL recovery.
- See MULTIDEVICE.md for device pairing and network limits. The app does not scan a subnet or enable public listeners.

## v0.90.5
The opening animation waits for the first visible, active Lighting view. If Windows briefly hides the window during startup, the lamp resumes instead of skipping its entrance. Reduced motion and the entrance preference are respected.

## v0.90.4
- Lighting readouts use short vertical number-only transitions and fixed-size numeric lanes. A missing value is shown as a dash; a measured zero remains zero. Reduced-motion mode shows the latest value immediately. This is a display-only change; the brightness controller and network synchronization are unchanged.
- Statistics retain the v0.90.3 PC-idle estimate. Only observed intervals in an awake, unlocked, active session after five minutes without input qualify. Phone overlap plus PC idle are disjoint categories; the sum is an estimate, not a measurement of actual slacking. Missing historic idle data are not retroactively reconstructed. Existing statistics and remote permissions remain required.
- Retains the v0.90.2 high-contrast warmth selection fix.

### Appearance / 外观
[Studio finishes · 台灯与界面皮肤](SKINS.md)
