# Security and privacy

[简体中文](SECURITY.zh-CN.md)

## Network trust

duolinks is designed for a trusted private LAN. Its default protocol is plain HTTP on TCP port 8765. It does **not** provide TLS encryption or certificate-based identity verification. A network attacker may observe or modify traffic. Do not use the service on public Wi-Fi, untrusted corporate or guest networks, or expose it to the internet.

Pairing uses an `Authorization: Bearer <token>` header. Long-term pairing is not equivalent to secure transport. Exchange the token privately, revoke and regenerate it if exposure is suspected, and grant only the remote capabilities you need. Both platforms protect pairing information using local operating-system credentials facilities. Never commit real tokens, private application settings, release signing keys or system secrets.

## Data and permissions

- Valid ambient readings are distinct from missing or stale data.
- Remote input, screenshots, dictation and app launches are separately authorized by the PC. Check the focused application before sending input.
- Statistics and phone-presence estimates are optional. Overlapping use time is not an exact measure of productivity.
- Local dictation requires a separately installed speech recognition environment and model. Audio sent over the LAN uses unencrypted HTTP.
- Optional sunrise/sunset synchronization uses an external weather/geocoding service with regional information when enabled.
- The always-on display and warmth features are software controls, not guarantees against display degradation or advice about visual health.

## Reporting a vulnerability

Use the repository maintainer’s private security advisory channel, if available. Otherwise arrange a private submission with the repository owner. Do not post actual tokens, device configuration, screenshots, audio or personal information in a public issue. Include the app version, affected OS, reproducible steps, impact and minimal redacted logs. No response-time SLA is specified.
