# 局域网协议概览

v0.90 是应用的发布版本；现有接口路径中的 v1–v11 为历史协议版本，**不应整体替换为 v0.90**。实际请求字段、校验及错误响应以 Windows handler 和 Android 客户端源码为准。

- Windows 端在选定的局域网 IPv4 地址监听 TCP 8765，通过 HTTP 传输。
- 配对令牌位于 `Authorization: Bearer <token>`，不是 URL 参数。这里的值只是占位符。
- 电脑端是亮度、锁定定时、授权、允许的快捷动作及统计的最终决策方；客户端不应绕过授权。
- 常见接口族（具体 verb、字段见代码）：

| 接口 | 用途 |
| --- | --- |
| `/v1/status` | 状态与能力 |
| `/v1/lux`、`/v3/light` | 环境光及传感器来源 |
| `/v4/brightness`、`/v4/brightness/resume`、`/v4/brightness/profile` | 亮度设置与校准配置 |
| `/v9/brightness/hold` | 锁定、定时与夜间规则 |
| `/v7/warmth`、`/v8/solar` | 暖光和日出日落设置 |
| `/v2/actions`、`/v2/action`、`/v5/workbench`、`/v5/workbench/run` | 经授权的工作台 |
| `/v10/apps/catalog`、`/v10/apps/add` | 应用目录及添加 |
| `/v2/voice`、`/v5/voice-target` | 语音及前台目标准备 |
| `/v6/presence` | 可选离席信号 |
| `/v11/stats`、`/v11/stats/presence` | 可选聚合统计 |

实际版本兼容性以双方能力字段及授权条件为准。不得假定历史客户端支持 v0.90 的所有功能。状态或授权过期时应停止请求或重新同步，不重放有副作用的动作。不要用真实设备令牌做公开测试 fixture。

该协议并没有 TLS；部署边界见 [安全说明](../SECURITY.md)。
