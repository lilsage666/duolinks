<p align="center"><img src="docs/media/duolinks-icon.png" width="96" alt="duolinks" /></p>

# duolinks

[English](README.md) · Windows 0.91.6 / Android 0.91.5 · [下载](https://github.com/lilsage666/duolinks/releases)

**让 Android 手机成为 Windows 的光照传感器和桌面快捷控制台。**

把手机放在显示器旁边，duolinks 可以随房间光线调节屏幕。需要操作电脑时，手机也能作为工作台，一键打开应用、截图、控制媒体播放或进行语音输入。日常使用通过局域网连接，不需要 ADB 或 USB 数据线。

[查看五款台灯皮肤](#主题皮肤)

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

截图来自较早版本的实际界面，使用演示数据；新版已优化排版与控制菜单。Windows 在隔离 Chromium 中渲染，Android 在 API 35 模拟环境中运行原生界面（非实体手机，息屏预览使用备用图像）。

## 小台灯

### 入场动画

![普通台灯入场](docs/media/lamp-launch.gif)

### 互动动画

![点击、双击和长按互动](docs/media/lamp-interactions.gif)

此外，启动时有 1% 的概率触发隐藏彩蛋。

## 主题皮肤

在手机或电脑上打开 **设置 → 应用外观 → 皮肤**。两端分别记住自己的选择：电脑可以保留「经典」，手机则换成另一款。皮肤会改变台灯材质、页面背景和控件配色，不会改动亮度设置或配对。

| 实渲预览 | 皮肤 |
| :---: | :--- |
| <img src="docs/media/skins/porcelain.png" width="144" alt="云瓷台灯" /> | **云瓷**<br>白瓷在阴天的窗边泛出一点青灰。灯沿的三道水纹和银灰铰链留住了这层颜色。 |
| <img src="docs/media/skins/lunar.png" width="144" alt="羊年新春台灯" /> | **羊年新春**<br>转一转朱漆灯罩，两道金线卷成一对羊角，把「三阳开泰」的祝福藏在灯上。 |
| <img src="docs/media/skins/forest.png" width="144" alt="松雾台灯" /> | **松雾**<br>鼠尾草绿配哑光黄铜。转动灯头，灯罩侧面的松针细纹才显出来。 |
| <img src="docs/media/skins/midnight.png" width="144" alt="暮蓝台灯" /> | **暮蓝**<br>灯罩取天黑前最后一层蓝，边沿散着几颗星点，衬出灯泡的柔白。 |
| <img src="docs/media/skins/obsidian.png" width="144" alt="黑曜台灯" /> | **黑曜**<br>炭黑缎面收住反光，只让支架和铰链露出几处暖铜色。 |

<details>
<summary>在 Android 上查看皮肤入口</summary>

<img src="docs/media/android-appearance-zh.png" width="250" alt="Android 应用外观设置" />

</details>

[设计参考与渲染说明](docs/FINISHES.md)

## 功能

- **光照：** 实时环境光、推荐与实际亮度。支持自动或手动、校准、偏移、定时锁定和每晚锁定。单部手机的双光感模式使用较高的有效读数。
- **暖光：** 支持手动、日夜及环境光自动模式，可选联网同步当地日出日落。暖光百分比是应用调节值，并非实测色温。
- **双手机：** 最多分别配对两部手机，各自独立授权；在 Windows 选择主手机作为自动光照和离席模式的数据来源，两部手机都可使用各自获准的工作台功能。
- **工作台：** 手机默认布局包含导航、语音、截图、Win 键、媒体播放与音量控制。支持自行添加、删除、拖动、调整单个按键占位、一键启动应用或应用组，也可启用摇一摇快捷操作。已有自定义布局不会被默认模板覆盖。
- **语音：** 可选在电脑本地进行语音转写，将文字输入选中的前台应用，但不自动提交；独立的「应用语音」按键可触发受支持应用的原生语音入口。
- **桌面常亮：** 可互动的 3D 台灯、柔和体积光、实录机械键盘与弹簧、关节、旋钮拟音。低亮度常亮界面保留工作台，亮度可跟随环境光，像素偏移有助于降低烧屏风险，但无法保证完全不烧屏。
- **统计：** 可选记录每日光照、电脑使用时长与每部手机的重叠使用时间；多手机同时使用的区间只在总计中计一次。电脑无操作时间仅作附加估计，不代表实际工作表现。缺失数据不计为零。
- **界面：** 紧凑的光照页和统一的玻璃质感选择器、弹窗。Windows 可改为跟随系统，高对比度设置优先；Android 12 及以上且支持时使用背景模糊，否则采用清晰的回退材质。系统弹窗保留原有样式。
- **语言：** 简体中文与英文，默认跟随各端系统语言，也可在设置里手动切换，界面语言不影响语音转写。

### 离席模式

在已配对设备上启用后，主手机保持解锁、duolinks 在后台运行，且电脑空闲满一分钟时，电脑可显示半透明氛围背景并降低亮度。操作电脑或手机退出上述状态即可恢复。此功能依赖状态心跳，不记录手机具体使用的应用，也不需要拿起手机触发。

### 设备兼容性

电脑端设置新增「设备兼容性」。只读检测当前显示器、图形驱动、WMI/DDC/CI 亮度方式、SDR/HDR 色彩模式、网络状态及授权。可在本机生成脱敏诊断日志，预览后自行复制或保存。诊断不进行亮度或 Gamma 写入测试，也不会自动上传日志。

## 快速开始

1. 让 Windows 电脑和 Android 手机接入同一**可信私人局域网**，在电脑端启动服务。
2. 在电脑端连接页面选择「配对新手机」，使用手机扫描二维码或粘贴完整邀请，确认电脑身份和手机名称。邀请短时有效且只能使用一次。
3. 在电脑端分别为每部手机开启所需权限。可独立配对第二部手机，再选择主手机。
4. 打开光照页，按需校准受支持的显示器，或直接使用工作台。

新配对使用 TLS（默认 TCP **8766**），手机验证配对时保存的电脑公钥。电脑局域网地址变化时，可尝试本地发现（UDP **48765**）或手动输入可达的私网地址，仍保持身份验证。连接尽量复用当前网络；状态区分同步延迟与真正断开，诊断仅提供固定原因。能否恢复仍取决于网络可达性及手机后台运行策略。没有公网中继。旧版非加密 HTTP 配对（TCP **8765**）需要明确迁移至安全配对，不会自动继承新设备授权。

仅配对不会自动授权远程控制；请勿转发邀请或将服务端口映射到公网。

## 工作流程

![duolinks 架构：双手机独立配对、可信局域网和电脑本地控制](docs/media/how-it-works-zh.png)

主手机提供光照与离席状态，两部已配对手机均可使用各自获准的快捷操作和可选统计。Windows 验证设备身份与操作授权，在本机执行受支持的功能。

## 构建

- Windows：Windows 10/11 x64、Go 1.23 或更高版本、Microsoft Edge WebView2 Runtime。在 `windows/` 下运行 `build-windows.cmd`，源码包含固定版本的 SDK 加载器及 Go 依赖。
- Android：Android 8.0（API 26）及以上。安装构建指南指定的 Android SDK 和 Java 工具后，在 `android/` 下运行 `gradle :app:assembleDebug`。

具体依赖和步骤见[构建说明](docs/BUILD.zh-CN.md)、[Windows 源码](windows/README.md)和 [Android 源码](android/README.md)。仓库不含签名私钥，Android 覆盖安装需相同签名，Windows 程序尚无公开信任的 Authenticode 签名。

## 兼容性与注意事项

- 内置屏幕优先使用身份明确的活动 WMI 实例；满足条件的外接显示器采用 DDC/CI，需要确认可读亮度能力及范围，部分设备还需开启 DDC/CI。多活动屏幕、虚拟显示器或拓扑不明确时会暂停硬件写入。只读诊断不保证后续一定能写入；写入失败或回读无法确认时可能暂停调节。
- 暖光需要适合的单屏 SDR/GDI Gamma 配置，HDR 或其他不匹配的色彩模式可能不可用。暖光不是医学功能，也非校准色温仪。
- 手机光感、热点或 VPN 发现、后台服务和常亮行为受硬件及厂商系统策略影响。只有 Android 对应用公开的后置光感才能使用。自动化测试不代表所有实体设备均已验证。
- 仅在可信私人局域网使用；旧版 HTTP 不加密。详见[安全说明](SECURITY.zh-CN.md)及[双手机配对与重连说明](windows/MULTIDEVICE.md)。

[局域网协议](docs/PROTOCOL.zh-CN.md) · [更新日志](CHANGELOG.md) · [源码校验清单](SOURCE-SHA256.txt)

## 许可

各组件保留第三方许可证及 CC0 实录音效来源声明。duolinks 原创代码目前未指定项目级开源许可证。
