# 局域网协议概览

[English](PROTOCOL.md)

应用发布版本为 v0.91.0；接口中的 v1–v11、v91 都是协议标识，并不随应用版本整体变更。具体动词、数据字段、校验及错误响应以 Windows handler 和 Android 客户端源码为准。

- 新版配对：使用 HTTPS `POST /v91/pair`（默认 TCP 8766），电脑生成短期一次性邀请，手机需要核验电脑 SPKI 公钥指纹。设备请求携带 `X-Duolinks-Device` 及 `Authorization: Bearer <token>`；不得把真实凭证写在 URL 或测试样例内。
- 设备发现：限本地 UDP 48765 的 `DUOLINKS_DISCOVER_91` 查询，回复不含秘密的 `{v, serverId, port}`。发现或手填地址仅作为候选，必须核验固定 TLS 身份后才发送凭证；不扫描公网。
- Windows 监听用户选定的私网 IPv4 网卡；允许的私网/虚拟网络路由必须实际可达。受信任的电脑身份不依赖具体 IP 地址。
- TCP 8765 普通 HTTP 仅用于旧版兼容，未加密。旧版权限和新版设备分别管理，迁移须明确进行。
- 电脑端是亮度、锁定定时、设备授权、允许动作与统计的最终决策方；只有选定主设备提供控制用照度。不要绕过授权或在重连时重放有副作用的指令。

| 接口 | 用途 |
| --- | --- |
| `/v91/pair` | 新版邀请配对 |
| `/v1/status` | 状态、能力和请求设备的授权 |
| `/v1/lux`、`/v3/light` | 环境光及传感器来源 |
| `/v4/brightness`、`/v4/brightness/resume`、`/v4/brightness/profile` | 亮度设置与校准配置 |
| `/v9/brightness/hold` | 锁定、定时与夜间规则 |
| `/v7/warmth`、`/v8/solar` | 暖光和日出日落设置 |
| `/v2/actions`、`/v2/action`、`/v5/workbench`、`/v5/workbench/run` | 经授权的工作台 |
| `/v10/apps/catalog`、`/v10/apps/add` | 应用目录及添加 |
| `/v2/voice`、`/v5/voice-target` | 语音及前台目标准备 |
| `/v6/presence` | 可选离席信号 |
| `/v11/stats`、`/v11/stats/presence` | 可选聚合统计 |

状态或授权过期时应停止有副作用的请求、重新同步；本地语言设置不改变协议字段。参阅[多设备说明](../windows/MULTIDEVICE.md)及[安全说明](../SECURITY.zh-CN.md)。