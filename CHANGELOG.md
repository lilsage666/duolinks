# Changelog

## v0.91.6 (Windows) / v0.91.5 (Android, build 83)

- Windows now carries the local transcription worker in the portable executable and can find an existing model when the portable model directory is incomplete. Model weights are not bundled.
- Five lamp and interface finishes join Original. Appearance has its own Settings section on both platforms; finishes are saved separately on each device.
- Includes corrections to high-light statistics, offline solar transitions at midnight, and settings layout on narrow windows.
- **中文：** Windows 便携版内置本地语音工作程序；随身模型目录不完整时，会继续查找已有模型，不附带模型权重。双端新增五套皮肤，入口统一为「设置 → 应用外观 → 皮肤」，各自保存选择。本次发布还包含强光统计、离线日夜过渡及窄窗口设置布局修正。

## v0.91.3

- Fixed clipped tiles on the right edge of the Android Workbench. Wide or tall keys keep their shape when the window changes size.
- On Android, enter Edit and tap a tile to resize or remove it; hold and drag to reorder. On Windows, Edit Layout now shows a larger delete control. Removing the last tile leaves the layout empty after restart.
- **中文：** 修复 Android 工作台右侧裁切，跨格按键可随窗口宽度正确排布。编辑时短按组件可调整或删除，长按拖动排序。Windows 的删除入口更明显；删掉最后一个按键后，重启仍会保留空布局。

## v0.91.2

- Unified app-owned dropdowns, selection menus and dialogs with a translucent glass style, including brightness lock, warmth, settings, connection and workbench controls.
- Windows defaults to the app's own glass material, with a persisted option to follow the system. High-contrast accessibility remains authoritative. Native select semantics, keyboard navigation and Escape behavior are retained.
- Android uses cross-window blur on API 31+ when supported and enabled; readable fallback surfaces cover older or unsupported devices and system blur restrictions. System file pickers and permission prompts are unchanged.
- **中文：** 双端统一选择器及弹窗玻璃质感；Windows 可选择始终玻璃或跟随系统，高对比度优先；Android 在支持时使用系统窗口模糊，否则使用可读回退。保留系统文件选择和权限弹窗原样。

## v0.91.1

- Android: fixed positioning, sizing and readability of the settings selector and related native menus, including language, theme, brightness lock and workbench controls.
- **中文：** 修复 Android 原生选项菜单的位置与尺寸问题，改善文字可读性和点按体验。

## v0.91.0

This public release consolidates Windows development build **0.92.5** and Android development build **0.92.4** with the final release UI refinements. The public version number is unified; prior version history and user settings are retained.

- Secure QR/manual-invitation pairing and TLS identity verification, with separate authorization for up to two phones and bounded LAN rediscovery or manual address fallback after an address change. Legacy migration is explicit.
- Improved connection stability: Android reuses connections on the same network; synchronization delay is distinguished from disconnection. Windows releases idle TLS sessions sooner while retaining identity verification and connection limits, and slow system metadata no longer blocks heartbeats. Recovery still depends on network reachability and Android background policies.
- Primary-phone selection for lighting, automatic warmth and Away mode; either authorized device can use the Workbench. Opt-in per-device statistics, union counts without double-counting and an observed PC-idle estimate.
- Capability-based Windows brightness routing (exact active internal WMI or eligible external DDC/CI), confirmed readback and safer driver-failure recovery. Multi-output/ambiguous display configurations pause writes; HDR/unsupported color configurations restrict warmth.
- Read-only compatibility diagnostics, a redacted local log preview and explicit copy/save. Incompatible legacy display-recovery records may be discarded by explicit local confirmation without changing physical brightness.
- Refined Lighting layout and mode selectors, grouped per-device permissions, a new default Android Workbench layout, configurable tiles, local Simplified Chinese transcription and a separate native app-voice shortcut.
- Silk wallpaper with optional animation, adaptive always-on display, more natural lamp movement and volumetric light. Real CC0 keyboard and physical Foley recordings, with sound level and haptics controls.

**中文摘要：** 本次公开版本统一为 v0.91.0，纳入 Windows 内部迭代 0.92.5、Android 内部迭代 0.92.4 及最终界面细节。主要更新为 TLS 二维码安全配对、双手机独立授权与主设备光照/离席、后台重连、独立兼容性只读诊断和脱敏日志、WMI/DDC/CI 调光安全修复、暖光与亮度管理、工作台默认模板、实录音效、台灯体积光及常亮显示优化。既有配置与旧历史保留。未承诺所有物理显示器、HDR、多屏、手机光感或厂商后台策略均兼容。

## v0.90.1

- English and Simplified Chinese interfaces. Windows and Android follow their respective system display languages by default. Each device can override this in Settings.
- English and Simplified Chinese project introductions.


## v0.90

首次整理为统一 Windows + Android GitHub 源码项目，继承前期 V50 功能。

- 一次配对、按功能分别授权、连接状态与授权持久化。
- 手机环境光驱动电脑亮度，支持校准、手动/自动、偏移、定时与每晚锁定；自动暖光及日夜过渡。
- 工作台快捷操作、应用目录、语音输入、动态台灯、双页常亮界面与可选统计。
- 动画彩蛋约 1% 启动概率：灯头探近直至铺满画面，非机械式过渡、观察、缩回和跳回；独立睡眠动作及 10–30 分钟截断正态随机等待。
- 统一品牌资源、版本标识、可重现构建说明与第三方版权文本；不包含发布签名私钥、用户运行数据及语音模型权重。

本版本源码整理和自动化验证不代表已完成全部物理设备或生产部署测试。
