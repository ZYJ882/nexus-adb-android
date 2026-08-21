# 通知栏无线调试配对服务查找

## 结论

Nexus ADB 可以在使用者主动启动后，以**可停止的前台服务**运行一次局域网 mDNS/NSD 配对服务发现。前台服务在任务运行期间必须展示状态栏通知，使使用者清楚应用正在消耗资源；这适合“正在查找配对服务”“已发现配对服务”“正在提交配对码”和“已停止”的可见状态。[1]

Android 的 Network Service Discovery（NSD）使用异步发现回调，发现服务后还须解析服务以取得主机地址和端口。官方文档同时指出，发现是资源开销较高的操作，应在不再需要时停止。因此实现必须提供通知内“停止搜索”操作，并在配对成功、失败、超时或服务终止时调用停止发现。[2]

AOSP 无线调试文档确认，Android 11+ 的配对服务类型是 `_adb-tls-pairing._tcp.`，成功配对后应查找 `_adb-tls-connect._tcp.` 以获得 TLS ADB 连接端点；传统 TCP ADB 则使用 `_adb._tcp`，不进入这个通知式配对流程。[4]

通知栏可通过 `RemoteInput` 的 Direct Reply 接收文本。该输入仅用于本次服务已解析端点的一次性 6 位配对码；不写入持久存储、日志或通知内容。收到输入后，服务在内存中校验六码格式、调用现有 `pair(host, port, code)`，并在成功后建立连接。[3]

## 安全与产品边界

| 范围 | 实现决定 |
| --- | --- |
| 启动方式 | 必须由用户在应用内主动点击“查找配对服务”启动；不在开机、后台或定时任务中自动启动。 |
| 发现范围 | 仅查找 Android 无线调试配对 mDNS 服务类型 `_adb-tls-pairing._tcp.`；不执行 IP 扫描、端口枚举或任意服务发现。 |
| 通知输入 | 仅在已成功解析到单一配对服务后展示“输入配对码”；代码只驻留在当前服务内存。 |
| 停止与超时 | 具有通知内停止操作；服务在完成、失败、用户停止或 90 秒超时后关闭。 |
| 权限 | Android 13+ 会请求通知运行时权限；未授予时仍可由用户在应用内完成配对，但不启动通知式发现。 |
| 不等同 | 已发现配对服务不等于已获设备所有者授权；配对仍需设备端显示当前一码并由使用者确认设备所有权。 |

## 参考资料

[1] [Android Developers — Foreground services overview](https://developer.android.com/develop/background-work/services/fgs)

[2] [Android Developers — Use network service discovery](https://developer.android.com/develop/connectivity/wifi/use-nsd)

[3] [Android Developers Blog — Notifications in Android N: Direct Reply](https://android-developers.googleblog.com/2016/06/notifications-in-android-n.html)

[4] [AOSP/LineageOS — Architecture of ADB WiFi](https://github.com/LineageOS/android_packages_modules_adb/blob/lineage-23.2/docs/dev/adb_wifi.md)
