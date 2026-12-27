<p align="center"><img src="docs/media/duolinks-icon.png" width="96" alt="duolinks" /></p>

# duolinks

[English](README.md) · v0.90.1

duolinks 利用手机的环境光传感器，通过局域网自动调节 Windows 显示器亮度。手机还可以作为自定义快捷控制面板。日常使用不需要 ADB 或 USB 数据线。

## 界面截图

![Windows 光照页](docs/media/windows-lighting-zh.png)

<p align="center">
  <img src="docs/media/windows-workbench-zh.png" width="49%" alt="Windows 工作台" />
  <img src="docs/media/windows-statistics-zh.png" width="49%" alt="Windows 统计" />
</p>

<p align="center">
  <img src="docs/media/android-workbench-zh.png" width="225" alt="Android 工作台" />
  <img src="docs/media/android-statistics-zh.png" width="225" alt="Android 统计" />
  <img src="docs/media/android-ambient-zh.png" width="225" alt="Android 息屏显示" />
</p>

截图来自实际软件界面，使用演示数据：Windows 在隔离 Chromium 中渲染，Android 在 API 35 模拟环境中运行原生界面（非实体手机，息屏预览使用备用图像）。

## 小台灯

### 入场动画

![普通台灯入场](docs/media/lamp-launch.gif)

### 互动动画

![点击、双击和长按互动](docs/media/lamp-interactions.gif)

此外，启动时有 1% 的概率触发隐藏彩蛋。

## 功能

- **光照：** 自动或手动调光，支持校准、定时锁定和夜间规则。双光感模式使用较高的有效读数。
- **暖光：** 支持手动、日夜和环境光自动调节。暖光比例是应用设置值，并非实际测量的色温。
- **工作台：** 自定义前台软件快捷键、应用启动、截图及音量控制。可选的电脑本地语音转写能直接输入文字，但不会自动提交。
- **息屏显示：** 保留可互动的 3D 台灯和快捷按键。降低亮度与像素偏移有助于减少烧屏风险，但不能保证完全防止烧屏。
- **统计：** 可选记录每日光照、电脑使用时长和估算的摸鱼时间。未记录的时段不按零值处理。
- **语言：** 支持简体中文与英文，默认跟随各端系统语言，也可手动设置。此设置不影响语音转写语言。

### 离席模式

手机和电脑配对后，可独立启用此功能。当手机保持解锁、duolinks 在后台运行且电脑连续空闲一分钟时，电脑显示半透明背景，并可适当降低亮度。移动鼠标、使用键盘或手机退出上述状态即可恢复。功能仅依赖状态心跳，不监控手机具体使用了哪个应用，也不需要拿起手机的动作触发。

## 快速开始

1. 手机和电脑接入同一可信的私人局域网，在电脑端启动局域网服务。
2. 在手机端输入电脑地址与配对令牌（默认端口 **8765**）。
3. 在电脑端启用所需权限，然后校准亮度或添加工作台快捷操作。

仅配对不会自动授权各项远程控制权限。

## 工作流程

```mermaid
flowchart TD
  A["Android 环境光传感器"] --> B["通过已认证的局域网 HTTP 发送照度"]
  B --> C{"Windows 亮度模式"}
  C -->|"自动"| D["根据有效照度与校准配置计算亮度"]
  C -->|"手动或锁定"| E["保留选定亮度"]
  D --> F["调整受支持的显示器"]
  F --> G["回传实际亮度"]
  E --> G
  H["手机工作台"] --> I["检查操作和对应权限"]
  I -->|"已允许"| J["在电脑上执行"]
```

## 构建

- Windows：64 位 Windows、Go 和 Microsoft Edge WebView2 Runtime，在 `windows/` 下运行 `build-windows.cmd`。
- Android：Android 8.0（API 26）及以上，安装所需 Android SDK 和 Java 工具后，在 `android/` 下运行 `gradle :app:assembleDebug`。

具体依赖与步骤见[构建说明](docs/BUILD.zh-CN.md)、[Windows 源码](windows/)和 [Android 源码](android/README.md)。仓库不含签名私钥。Android 覆盖安装需使用相同签名，Windows 程序尚无公开信任的 Authenticode 签名。

## 注意事项

- 显示器亮度、暖光、手机传感器、热点连接和后台运行受硬件、驱动及厂商系统策略影响；部分外屏需开启 DDC/CI。实体设备兼容性仍需验证。
- 局域网使用 **HTTP，未加密**。请妥善保管配对令牌，勿将服务端口转发至互联网。详见[安全说明](SECURITY.zh-CN.md)。

[局域网协议](docs/PROTOCOL.zh-CN.md) · [更新日志](CHANGELOG.md) · [源码校验清单](SOURCE-SHA256.txt)

## 许可

各组件保留适用的第三方许可证。duolinks 原创代码目前未选择项目级开源许可证。
