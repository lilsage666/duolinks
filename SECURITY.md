# Security and privacy

[简体中文](SECURITY.zh-CN.md)

## Network trust

Use duolinks only on a trusted private LAN. Modern pairing uses a short-lived, single-use invitation from the PC (built-in local QR scan or pasted JSON). The phone verifies the PC's TLS public-key fingerprint before sending the invitation or a saved device credential. Separate phones have separate credentials and independently granted capabilities. The PC listens on a selected private IPv4 interface (secure TCP port 8766 by default); address changes do not change the trusted public-key fingerprint. Discovery is limited to the local network. Manually selected reachable private/virtual routes are supported; never expose a service to the public internet or enable port forwarding.

The legacy pairing path on TCP 8765 uses **unencrypted HTTP** for compatibility only. Prefer modern TLS pairing, migrate legacy devices explicitly, and use neither mode on an untrusted network. Do not send a pairing invitation, bearer token or public-key fingerprint obtained from an untrusted source without verifying the PC identity. On suspected exposure, revoke the affected device and pair it again. A local network attacker can still disrupt availability.

The apps store pairing credentials using operating-system protection (Windows DPAPI and the Android Keystore). Authorization is per device and feature; the PC remains the authority. Never commit actual credentials, private application settings, release signing keys or system secrets.

## Data and permissions

- Ambient readings distinguish missing or stale data from a true zero. Only the selected primary phone provides the PC's controlling light signal; local manual brightness remains independent.
- Remote input, app launches, screenshots, dictation, and statistics are separately authorized. Confirm the foreground app before sending input. Screenshots are kept on the PC; dictation writes a draft without automatically submitting it.
- Optional local speech recognition requires a separately obtained model and environment. Modern voice transport uses pinned TLS; the legacy HTTP path does not encrypt audio.
- The QR scanner requests camera access only when opened, decodes frames locally, and requires explicit pairing confirmation. It neither uploads nor saves camera images. NFC launch tags store only a public app-launch marker, never credentials or remote commands.
- Statistics and phone-presence estimates are optional and local aggregates. Overlapping use time is not an exact measure of productivity. Background connection is optional and visibly indicated; system/vendor restrictions can interrupt it.
- The compatibility-diagnostic report is generated locally, uses read-only probes, and omits sensitive identifiers and credentials. Review before sharing. A read-only capability check does not prove a physical display accepts every requested change.
- Optional sunrise/sunset synchronization uses an external weather/geocoding service with regional information when enabled.
- Software brightness, warmth and always-on display settings do not guarantee display health, prevent burn-in, or constitute visual-health advice.

## Reporting a vulnerability

Use the repository maintainer's private security advisory channel, if available. Otherwise arrange a private submission with the repository owner. Do not post actual tokens, device configuration, screenshots, audio or personal information in a public issue. Include the app version, affected OS, reproducible steps, impact and minimal redacted logs. No response-time SLA is specified.