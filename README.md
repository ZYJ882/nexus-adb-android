# Nexus ADB

> **Nexus ADB** 是一款 Kotlin + Jetpack Compose 原生 Android 应用。它让这台设备作为 ADB 客户端，经目标设备所有者主动开启的 Android 11+ 无线调试配对流程，或已启用的传统 TCP ADB 端点，管理多个 Android 设备。

Nexus ADB 面向**自己拥有的设备**或**已获得设备所有者明确授权**的维护、测试和开发场景。它不是远程控制、设备发现或绕过认证工具；不会扫描局域网、猜测配对码、静默连接或绕过设备端的 RSA/TLS 认证。

## 已实现功能

| 模块 | 实现内容 |
| --- | --- |
| Android 11+ 受权配对 | 手动录入目标设备显示的 IP/主机名、配对端口、连接端口及 6 位一次性配对码，并要求使用者确认设备所有权或授权。 |
| 通知栏配对服务 | 用户主动启动短时前台 mDNS 配对服务查找；找到标准无线调试配对服务后，可在通知栏直接输入一次性 6 位码并停止搜索。 |
| 旧电视 TCP 直连 | 对设备所有者已启用 TCP ADB 监听的旧 Android TV，手动填写 IP/主机与实际端口（常见为 5555）直接连接；不扫描、不开启端口、不绕过 RSA 授权。 |
| 多设备目录 | 保存多个设备的别名、端点、上次连接状态与只读快照；每个会话由唯一设备 ID 隔离。 |
| 会话管理 | 连接、断开、刷新设备标识、移除本地记录，以及显示配对、连接或错误状态。 |
| 手动端点检测 | 在设备目录中按需验证已保存 IP/主机与已保存端口是否可建立 TCP 连接，并显示可达性、耗时和检测时间。 |
| 只读查询 | 提供设备标识、电量、网络和存储摘要等预置查询，并限制输出长度。 |
| 受控 Shell | 允许在当前选中的已连接设备上执行一条手动输入的 Shell 指令，但要求应用内再次确认授权。 |
| 本机身份 | 为本安装创建独立 RSA ADB 客户端身份；私钥与证书使用 Android 加密存储保护，配对码只存在于当前操作内存中。 |
| 安全说明 | 在应用内解释目标设备端的撤销路径，并明确本地删除记录不会撤销目标设备上的信任。 |

## 使用条件

Android 官方文档说明，手机端无线调试要求目标设备运行 Android 11（API 30）或以上，并由设备端通过 QR 码或一次性配对码显式配对。设备和客户端通常需要位于同一可访问网络；配对关系可由设备所有者在系统“无线调试”页面忘记，或通过“撤销 USB 调试授权”清除。[1]

| 条件 | 要求 |
| --- | --- |
| 客户端设备 | Android 8.0（API 26）或更高；本项目的最低 SDK 为 26。 |
| 目标设备 | Android 11（API 30）或更高可使用无线调试配对；旧版电视必须已由所有者启用 ADB TCP 监听。 |
| 授权 | 目标设备必须由所有者开启调试；首次 TCP 连接仍可能需在设备端确认本机 ADB RSA 指纹。 |
| 网络 | 客户端与目标端须在可相互访问的网络；企业、访客 Wi‑Fi 或 AP 隔离可能阻断连接。 |
| Android 11+ 配对信息 | 设备别名、主机/IP、配对端口、连接端口与当前的 6 位配对码。配对端口与连接端口并不相同。 |
| 旧电视 TCP 直连信息 | 设备别名、主机/IP 与设备所有者已启用的 TCP ADB 端口；常见端口是 5555，但不可假设固定。 |

## 快速开始

在目标设备中依次打开 **设置 → 开发者选项 → 无线调试**。设备所有者应允许当前网络上的无线调试，然后选择“使用配对码配对设备”，记录该页面显示的 IP 地址、配对端口和 6 位代码。随后回到无线调试主页面，记录“IP 地址和端口”中的连接端口。[1]

在 Nexus ADB 中，先在“概览”或“安全”页创建本机 ADB 身份，再进入“配对”页填写上述内容。勾选所有权或明确授权确认后，选择“配对并建立会话”。成功后，设备会出现在“设备”目录中，可在其中断开、重连、刷新快照或打开“命令”页。

对于旧电视，在“配对”页选择 **旧电视 TCP**，填写电视的别名、局域网 IP 和已启用的 TCP ADB 端口。应用会直接调用标准 ADB `connect(host, port)` 连接；若电视显示 RSA 授权提示，必须由设备所有者在电视端确认。Nexus ADB 不会开启电视的网络调试、扫描网段或尝试未知端口。[1] [2]

> **重要提示：** 配对端口只用于 Android 11+ 的一次性配对，连接端口用于后续 ADB 会话。旧电视 TCP 直连没有配对码；它只在目标设备已由所有者启用 `adbd` TCP 监听时可用，常见端口是 5555。[1]

在“设备”页点击 **检测已保存端点**，应用只对该设备当前保存的 `IP/主机:端口` 发起一次 TCP 连接尝试并显示结果。端点可达不代表该服务一定是 ADB，也不代表本机已经获得 ADB 授权；检测不会生成主机、修改端口、扫描网段、枚举端口或在后台重复执行。

也可以在确认授权后点击 **在通知栏中查找并输入配对码**。Android 13+ 会先请求通知权限；同意后，应用显示一条可停止的前台通知，并仅通过 mDNS 查找 `_adb-tls-pairing._tcp.`。目标设备所有者在无线调试页选择“使用配对码配对设备”后，通知会显示“输入配对码”；输入当前 6 位代码即可提交。成功后应用短暂查找 `_adb-tls-connect._tcp.` 以保存安全连接端点。该服务在成功、失败、90 秒未发现、连接服务超时或点“停止搜索”时结束。[5] [6] [7]

## 安全与隐私边界

| 数据或能力 | Nexus ADB 的处理方式 |
| --- | --- |
| 配对码 | 手动或通知栏直接回复的 6 位码都仅用于当前配对调用；不写入 DataStore、操作日志、设备目录或通知正文。 |
| TCP 直连端点 | 仅保存用户手动确认的别名、IP/主机和端口；不扫描局域网、枚举端口或尝试打开目标端口。 |
| ADB 客户端私钥 | 使用 Android 加密存储保护；不在 UI、日志、备份文件或网络请求中显示或导出。 |
| 已保存设备目录 | 仅保存别名、主机/IP、端口、时间戳、最近错误和只读设备快照。 |
| 设备端授权 | 只能由设备所有者在系统设置中撤销；删除本地记录不会代替设备端“忘记”或“撤销”操作。 |
| 网络行为 | 手动检测仅针对单一已保存端点；通知栏配对服务仅在用户主动启动的短时前台会话中查找 `_adb-tls-pairing._tcp.` 与 `_adb-tls-connect._tcp.`，不进行 LAN 扫描、端口枚举、后台轮询、后台自动重连或任意服务发现。 |
| Shell 指令 | 预置按钮是只读查询；自定义单行指令须在已连接的选中设备上进行额外确认。 |

## 技术架构

```text
Compose UI ─── PairingDiscoveryService（用户主动启动）
   │                       │
AdbViewModel ─── DeviceRepository (Preferences DataStore)
   │                       │
AdbGateway ─── libadb-android  ◀── NsdManager + 通知栏 RemoteInput
   │
EndpointChecker ─── 单一已保存端点的 TCP 连接验证
   │
AdbIdentityStore (EncryptedSharedPreferences + Android Keystore master key)
```

`AdbGateway` 将 ADB 配对、连接、断开与命令流处理集中封装；UI 不直接接触 socket、私钥或配对码。依赖的 `libadb-android` 提供 `pair(host, port, pairingCode)`、`connect(host, port)` 和 ADB 流 API；其项目声明可采用 Apache-2.0 路径，本仓库据此使用并在第三方声明中记录。[2]

Nexus ADB 的产品与模块边界参考 Shizuku/Stellar 的“特权会话需显式启动、可见授权、会话隔离”的架构理念，但它是独立实现，并不包含其源码、名称、图标、二进制或 Binder API。[3] [4]

## 构建

构建环境需要 **Java 17**、**Android SDK Platform 35** 与 **Build Tools 35.0.0**。配置 SDK 后执行：

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug
```

Debug APK 输出路径：

```text
app/build/outputs/apk/debug/app-debug.apk
```

执行单元测试：

```bash
./gradlew :app:testDebugUnitTest
```

## 许可证与致谢

Nexus ADB 的自主代码采用 [MIT License](LICENSE)。`libadb-android` 以 GPL-3.0-or-later 或 Apache-2.0 双重许可发布；本项目选择 Apache-2.0 路径。完整第三方材料与义务见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。

## 参考资料

[1] [Android Developers: Android Debug Bridge — Connect to a device over Wi‑Fi](https://developer.android.com/tools/adb)

[2] [MuntashirAkon/libadb-android](https://github.com/MuntashirAkon/libadb-android)

[3] [RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku)

[4] [roro2239/Stellar](https://github.com/roro2239/Stellar)

[5] [Android Developers — Foreground services overview](https://developer.android.com/develop/background-work/services/fgs)

[6] [Android Developers — Use network service discovery](https://developer.android.com/develop/connectivity/wifi/use-nsd)

[7] [Android Developers Blog — Notifications in Android N: Direct Reply](https://android-developers.googleblog.com/2016/06/notifications-in-android-n.html)

[8] [AOSP/LineageOS — Architecture of ADB WiFi](https://github.com/LineageOS/android_packages_modules_adb/blob/lineage-23.2/docs/dev/adb_wifi.md)
