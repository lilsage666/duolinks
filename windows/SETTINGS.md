# Settings / 设置 · v0.91.5

On Windows and Android, open **Settings → Appearance → Skin** (fourth category, first control). Choose Original or any of the five skins. Each device keeps its own choice.

两端均在 **设置 → 应用外观 → 皮肤**，第 4 个一级分类的第 1 项。可选原版、云瓷、羊年新春、松雾、暮蓝和黑曜。两端采用相同入口，皮肤按设备保存。

| # | 中文 | English | Windows |
|---|---|---|---|
| 1 | 连接与权限 | Connection & permissions | LAN server, pairing and grants / 局域网服务、配对与授权 |
| 2 | 光照与暖光 | Light & warmth | Brightness, calibration, warmth and schedule / 亮度、校准、暖光及其日程 |
| 3 | 工作台与手势 | Workbench & gestures | Remote, local voice, workbench settings / 工作台和本地语音 |
| 4 | 应用外观 | Appearance | Skin, app background and motion, glass material, language / 皮肤、背景与动画、玻璃材质、语言 |
| 5 | 常亮与离席 | Always-on & away | Away overlay and its background / 离席氛围屏及其壁纸 |
| 6 | 台灯与音效 | Lamp & feedback | Lamp interaction, motion and sound / 台灯交互、动画及音效 |
| 7 | 设备兼容性 | Device compatibility | Read-only diagnostics and user-initiated reports / 设备检测及手动导出报告 |
| 8 | 高级与关于 | Advanced & about | Login startup, dependent LAN startup and app version / 登录启动、随登录启动服务及版本 |

Skin, app wallpaper and the away overlay's wallpaper are separate. The appearance of a selector never changes device authorization. Secure grants belong to each paired device; legacy connections retain their existing controls. Mobile-only features such as phone always-on-display and haptic feedback are not offered on Windows.

皮肤、软件壁纸与离席壁纸分别设置。设备授权不受外观影响。已配对手机各自授权，旧版连接保留原有授权入口。手机常亮和触感仅在支持的平台显示。

On Android, System / Light / Dark sets the interface tone for the selected skin. Windows keeps each skin’s designed palette. / Android 的跟随系统、浅色和深色决定所选皮肤的界面明暗；Windows 保留各皮肤的原有配色。

## 0.91.6 本地语音 / Local speech
工作台与手势 → 本地语音 → 检查本地语音模型：离线加载模型，不启用麦克风。识别脚本内置于 Windows EXE。优先使用程序旁完整的 model，其次使用原有 Documents/DeskLink-V2-ASR/model。
Workbench & gestures → Local speech: the check loads the model offline, without using the microphone. The worker is embedded; an incomplete portable model no longer hides an installed model.
