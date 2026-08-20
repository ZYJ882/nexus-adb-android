# Nexus ADB：原生无线 ADB 管理器架构

作者：Manus AI  
日期：2026-08-20

## 产品定位

Nexus ADB 是一个独立实现的 Kotlin + Jetpack Compose 原生 Android 应用。它将本机作为 **ADB 客户端**，通过 Android 11 及以上系统的无线调试配对流程，管理用户拥有或已获得明确授权的 Android 设备；也支持保存和同时管理多个已配对设备。应用不依赖 Root，也不以 Shizuku/Stellar 的名称、代码或二进制为组成部分。

> 目标设备必须由其所有者在系统开发者选项中主动开启“无线调试”，并在设备侧展示配对地址、端口和一次性配对码。Nexus ADB 不扫描局域网、不猜测配对码、不绕过认证，也不提供静默后台连接。

## 版本 1 功能范围

| 区域 | 功能 | 默认安全策略 |
| --- | --- | --- |
| 概览 | 展示已保存设备数、当前连接数、最近会话和配对前置条件 | 不自动发现或连接任何设备。 |
| 配对 | 手动录入设备别名、IP/主机、配对端口、6 位配对码与连接端口；配对后立即建立验证连接 | 强制勾选“我拥有设备或已获授权”；配对码仅用于当前操作，不写入持久存储。 |
| 设备 | 管理多个设备、重连、断开、删除与查看只读设备快照 | 删除只清除应用本地的地址元数据与连接状态；目标设备端的受信任主机仍由设备所有者在系统设置中撤销。 |
| 受控命令 | 查询设备标识、SDK 版本、设备型号、ABI、电量和网络摘要；提供显式确认后的单行 Shell 指令 | 默认仅运行预置只读查询；自定义命令必须由用户在目标设备详情页手动输入并二次确认。 |
| 安全 | 为 ADB 客户端身份生成持久 RSA 密钥；保存设备别名、主机和端口；操作状态可见 | 私钥采用 Android Keystore 与加密偏好存储的组合保护；不记录配对码、Shell 输出之外的机密数据或远端凭据。 |

## 不在范围内的能力

下列能力不会实现：局域网 IP/端口扫描、配对码猜测、绕过 RSA/TLS 认证、静默或开机自动连接、隐藏式命令执行、远端持久化控制、未经同意的应用安装/卸载/数据导出、绕过锁屏或安全设置、利用漏洞接入设备。对于 Android 10 及以下设备，仅可提示“需要 USB 初始授权后由设备所有者开启 TCP 调试”；本版本不会自行打开设备的 TCP 5555 端口。

## 结构设计

```text
app.nexus.adb/
├── AdbModels.kt                 设备、状态、操作日志、UI 状态数据模型
├── AdbKeyStore.kt               应用身份密钥和 X.509 证书的生成及加密持久化
├── AdbConnectionManager.kt      对 libadb-android 的单一封装、配对、连接、断开、命令与快照
├── DeviceRepository.kt          DataStore 设备目录与纯 UI 状态协调
├── AdbViewModel.kt              ViewModel、协程、超时与错误映射
└── MainActivity.kt              Compose 概览、配对、设备详情、命令和安全说明页面
```

| 层 | 职责 | 关键约束 |
| --- | --- | --- |
| Compose UI | 显示设备列表、配对表单和带风险提示的操作按钮 | 不直接持有 socket、私钥、配对码或网络线程。 |
| ViewModel | 将用户动作变成状态机转换，序列化同一设备的连接与命令任务 | 所有阻塞网络操作都在 `Dispatchers.IO` 上执行。 |
| Repository | 使用 Preferences DataStore 保存非敏感设备目录和最近操作摘要 | 配对码永不写入 DataStore；私钥材料不出现在日志。 |
| ADB Adapter | 使用 Apache-2.0 许可的 `libadb-android` 完成 SPAKE2 配对、TLS/ADB 连接和流读写 | 连接超时、流关闭和异常分类必须显式处理。 |
| Key Store | 生成 App 专属 ADB RSA 身份，保护连续配对后的可信客户端身份 | 不导出私钥；“重置客户端身份”会断开会话并要求用户在目标设备端重新授权。 |

## 无线调试工作流

1. 用户在目标设备解锁后开启开发者选项和无线调试，并选择“使用配对码配对设备”。
2. 用户手动输入目标设备显示的 IP、配对端口、一次性六码和 TLS 连接端口，确认已获授权。
3. 应用以自身的 ADB 客户端密钥调用 SPAKE2/TLS 配对；配对完成后立即连接目标 `adbd`。
4. 应用运行固定的只读查询以建立设备快照，并将用户选择的别名、地址、连接端口和最后状态写入本地设备目录。
5. 多设备状态互不覆盖；每项操作必须携带设备 ID，并在 UI 中显示执行目标。
6. 用户可随时从设备详情页断开或删除记录；若要在目标端撤销信任，设备所有者须在系统“无线调试”页面选择忘记该客户端或撤销 ADB 调试授权。

## 参考与许可证

应用将引入 `com.github.MuntashirAkon:libadb-android:3.1.1`，其项目说明声明可在 GPL-3.0-or-later 或 Apache-2.0 之间选择；本项目选择并保留 **Apache-2.0** 路径，并在 NOTICE 中记录第三方许可证。该库 README 标明支持 `pair(host, port, pairingCode)`、随后 `connect(host, port)` 与 `openStream("shell:…")`，适合本应用的受权配对工作流。[1]

Android 官方文档说明，Android 11（API 30）及以上提供无线调试，须由设备侧使用配对码或二维码显式配对，并可在设备端忘记客户端或撤销 ADB 授权；这构成本应用的许可与撤销边界。[2]

## 参考资料

[1] [MuntashirAkon/libadb-android](https://github.com/MuntashirAkon/libadb-android)

[2] [Android Debug Bridge（官方无线调试文档）](https://developer.android.com/tools/adb)

[3] [RikkaApps/Shizuku](https://github.com/RikkaApps/Shizuku)

[4] [roro2239/Stellar](https://github.com/roro2239/Stellar)
