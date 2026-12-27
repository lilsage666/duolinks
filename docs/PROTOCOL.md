# LAN protocol

[简体中文](PROTOCOL.zh-CN.md)

The release version is v0.91.0. Route versions v1–v11 and v91 are protocol identifiers, independent of the application release. Refer to the Windows handlers and Android client for exact verbs, schemas, validation, and errors.

- Modern pairing: HTTPS `POST /v91/pair` (default TCP 8766) with a short-lived one-time invitation, verified against the PC's SPKI pin. Each authenticated device sends `X-Duolinks-Device` and `Authorization: Bearer <token>`. Never put real credentials in a URL or a fixture.
- Discovery: bounded local UDP query `DUOLINKS_DISCOVER_91` on port 48765 with non-secret `{v, serverId, port}` response. Discovered or manually entered endpoints are only candidates until the pinned TLS identity is verified; do not send credentials to unverified endpoints or scan public networks.
- The PC binds a selected private IPv4 interface; permitted private/virtual routes must actually be reachable. A device's trusted PC identity is independent of its IPv4 address.
- Legacy HTTP on TCP 8765 is compatibility-only and is unencrypted. Its permissions stay isolated from modern devices. Migrate explicitly.
- The computer is authoritative for brightness, locks, per-device permissions, allowed shortcuts, and statistics. The selected primary device supplies the controlling light reading. Do not bypass authorization or replay side-effecting commands during recovery.

| Endpoint family | Purpose |
| --- | --- |
| `/v91/pair` | Modern invitation-based registration |
| `/v1/status` | Status, capabilities and the requesting device's grants |
| `/v1/lux`, `/v3/light` | Ambient readings and sensor sources |
| `/v4/brightness`, `/v4/brightness/resume`, `/v4/brightness/profile` | Brightness and calibration profile |
| `/v9/brightness/hold` | Brightness lock, schedule and nightly rule |
| `/v7/warmth`, `/v8/solar` | Display warmth and sunrise/sunset |
| `/v2/actions`, `/v2/action`, `/v5/workbench`, `/v5/workbench/run` | Authorized Workbench actions |
| `/v10/apps/catalog`, `/v10/apps/add` | App catalog and adding apps |
| `/v2/voice`, `/v5/voice-target` | Voice input and target preparation |
| `/v6/presence` | Optional presence data |
| `/v11/stats`, `/v11/stats/presence` | Optional aggregate statistics |

When a status or authorization becomes stale, stop side effects and resynchronize. Local language preferences do not change protocol fields. See [Multi-device operation](../windows/MULTIDEVICE.md) and [Security](../SECURITY.md).