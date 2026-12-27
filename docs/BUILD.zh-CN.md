# 构建说明

[English](BUILD.md)

发布版本 v0.91.2（Android versionCode 80）。构建源码不需要维护者的私有签名凭证。

## Windows

准备 64 位 Windows 10/11、Go 1.23 或兼容版本，以及 Microsoft Edge WebView2 Runtime。进入 `windows/` 运行脚本：

```bat
cd windows
build-windows.cmd
```

亦可运行 `powershell -NoProfile -File scripts/build-windows.ps1 -Test`。vendored 依赖已包含三种架构的原始、可再分发且经过 SHA-256 校验的 WebView2Loader DLL，配置好构建工具链后可离线构建。保留依赖以及第三方许可证。测试建议使用 `go test -mod=vendor ./...`；具备 C 工具链时可使用 `-race`。详细步骤参阅 [Windows README](../windows/README.md)。

语音转写是可选组件，需要另行取得 Python、faster-whisper 及兼容本地模型。仓库不包含语音模型或用户机器配置。

## Android

标准构建使用 Android Studio / Gradle 8.9、Android Gradle Plugin 8.7.3、JDK 17、Android SDK 35 与 Build Tools 35.0.0；也提供直接使用 Android SDK 的独立 Bash 构建方式（JDK 21）。本地扫码使用附带的 Apache-2.0 ZXing Core 3.5.3，并保留校验值与许可证，离线构建直接使用该 JAR。详情参阅 [Android 构建指引](../android/README.md)。

测试可使用自行创建的调试签名，发布时使用安全存储的长期发布签名。不同签名身份的 APK 无法覆盖更新原签名的既有安装。

## 构建后验证

在可信私人局域网，核验电脑身份并通过邀请配对，只启用必要的功能权限。先以已知测试值检查同步，再验证实际显示器。只读诊断及隔离模拟测试不保证实际亮度和色温写入，也不保证所有厂商后台策略相同。请使用目标设备验证音效、截图、常亮、传感器、摄像头扫码与后台行为。禁止在互联网上公开映射局域网服务端口。