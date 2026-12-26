# 构建说明

发布版本：v0.90.1。构建源码不需要维护者私有签名凭证。发布者需自行创建并保管 Android 签名密钥；第三方重新签名的 APK 无法覆盖安装原签名版本。

## Windows

准备 64 位 Windows、Go 1.23 或兼容版本，以及 Microsoft Edge WebView2 Runtime。进入 `windows/` 使用项目提供的构建脚本：

```bat
cd windows
build-windows.cmd
```

测试建议：`go test -mod=vendor ./...`；具备 C 工具链时可使用 `-race`。Windows 源码内保留经加固的 vendored 依赖；构建脚本按 go.mod 锁定模块下载三个上游 loader DLL 并校验 SHA-256，因此首次构建需可达依赖来源。亦可运行 `powershell -NoProfile -File scripts/build-windows.ps1 -Test`。

语音转写是独立的可选组件；使用者需要 Python、faster-whisper 及自己取得的兼容本地模型。按项目的安装说明设置，模型与用户机器上的配置均不在源码仓库内。

## Android

标准构建使用 Android Studio / Gradle 8.9、Android Gradle Plugin 8.7.3、JDK 17、Android SDK 35。也附带直接使用 Android SDK 的离线 Bash 构建方式（JDK 21）。具体命令和 SDK 工具版本见 [Android 构建指引](../android/README.md)。本项目不分发签名密钥；本地测试 APK 可用开发者自己的调试签名，公开发布需自行使用长期、安全存储的发布签名。

## 构建后

在可信私有网络内启动 Windows 端服务，安装 Android 构建，完成配对及必要授权。先以测试值验证同步，再进行显示器、语音、截图、常亮、后台及厂商传感器等实机测试。请勿在联网公开设备上启用局域网端口映射。
