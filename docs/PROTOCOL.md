# LAN protocol

[简体中文](PROTOCOL.zh-CN.md)

v0.90.1 is the application release. The historical route versions v1–v11 are protocol identifiers; do not replace them with the application version. Refer to the actual Windows handlers and Android client for verbs, request fields, validation, and errors.

- Windows listens on the selected private IPv4 interface over HTTP, TCP port 8765 by default.
- A pairing token is passed in `Authorization: Bearer <token>`, not in a URL query.
- The Windows host is authoritative for brightness, timed locks, permissions, allowed shortcuts and statistics. Do not bypass authorization.

| Endpoint family | Purpose |
| --- | --- |
| `/v1/status` | Status and capabilities |
| `/v1/lux`, `/v3/light` | Ambient readings and sensor sources |
| `/v4/brightness`, `/v4/brightness/resume`, `/v4/brightness/profile` | Brightness and calibration profile |
| `/v9/brightness/hold` | Brightness lock, schedule and nightly rule |
| `/v7/warmth`, `/v8/solar` | Display warmth and sunrise/sunset |
| `/v2/actions`, `/v2/action`, `/v5/workbench`, `/v5/workbench/run` | Authorized Workbench actions |
| `/v10/apps/catalog`, `/v10/apps/add` | App catalog and adding apps |
| `/v2/voice`, `/v5/voice-target` | Voice input and target preparation |
| `/v6/presence` | Optional presence data |
| `/v11/stats`, `/v11/stats/presence` | Optional aggregate statistics |

Compatibility depends on supported capabilities and valid grants. Stop or resynchronize when stale; do not replay side-effecting commands. Never use a real pairing token in public fixtures. Language preferences are local to the respective device and do not change protocol fields.

No TLS is supplied. See [Security](../SECURITY.md).
