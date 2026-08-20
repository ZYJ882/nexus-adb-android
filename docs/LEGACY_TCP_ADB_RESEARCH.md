# 旧版 Android TV 的 TCP ADB 直连机制

## 结论

旧版 Android TV / Android 10 及以下设备常见的“输入 IP 后直接连接”并不是跳过 ADB 认证，而是目标设备的 `adbd` 已被设备所有者或厂商设置为监听 TCP 端口（通常为 `5555`）。在这种情况下，客户端已经知道端点 `IP:端口`，可直接对该 `adbd` 发起标准 ADB transport 连接，无须走 Android 11 无线调试的 SPAKE2 一次性配对步骤。[1] [2]

Android 官方将此路径描述为：先以 USB 将设备接入可信 ADB 主机，执行 `adb tcpip 5555`，再断开 USB 并执行 `adb connect device_ip_address:5555`。Android 10（API 29）及更低版本只能使用该“先有物理 USB 初始连接”的无线方式；Android 11 及更高版本还提供了独立的“无线调试”配对工作流。[1]

> “Set the target device to listen for a TCP/IP connection on port 5555: `adb tcpip 5555` … Connect to the device by its IP address: `adb connect device_ip_address:5555`.” — Android Developers [1]

## 与 Android 11 无线调试的区别

| 维度 | 传统 TCP ADB 直连 | Android 11+ 无线调试 |
| --- | --- | --- |
| 目标端前提 | `adbd` 已监听可访问 TCP 端口，常见为 5555。 | 设备所有者在系统中启用无线调试并显示配对页面。 |
| 首次连接 | 直接 `connect(host, port)`。 | 先 `pair(host, pairingPort, code)`，再 `connect(host, connectionPort)`。 |
| 端口 | 常见默认值 5555，但应允许用户输入厂商指定端口。 | 配对端口和连接端口由设备当次显示，通常不同。 |
| 探测行为 | 不需要，也不应扫描局域网。用户明确填写端点。 | 不需要，也不应扫描局域网。用户明确填写配对/连接信息。 |
| ADB 身份 | 标准 ADB host RSA 身份仍参与认证。首连时设备可能展示“允许 USB 调试”RSA 指纹确认；已受信客户端可以直接重新连接。 | 配对流程为 host 建立无线调试凭据，之后照常连接。 |

`libadb-android` 的 API 与这一划分一致：`connect(host, port)` 是对指定 ADB daemon 的直接连接，`pair(host, port, code)` 专用于带配对码的无线调试。该库明确说明传统 ADB over TCP 与 Wireless Debugging 很相似，但无线调试额外需要配对步骤。[2]

## Nexus ADB 的实现边界

Nexus ADB 将新增“旧设备 / 电视 TCP ADB”入口。使用者须手动填写 IP 或主机名与端口（默认显示 5555），确认自己拥有目标设备或已获得明确授权，然后调用现有 `connect(host, port)`。应用不会搜索内网、枚举端口、猜测 IP、尝试默认凭据、绕过 RSA 授权或在目标设备上开启 TCP ADB。

若电视未开启 `adbd` 的 TCP 监听，或设备端显示 RSA 授权提示但未由所有者确认，直接连接会失败；这属于正确的安全结果。用户应在设备厂商提供的开发者选项、USB 调试设置或受权维护流程中完成目标端配置，而不是依赖 Nexus ADB 绕过该配置。

## 参考资料

[1] [Android Developers — Android Debug Bridge: Connect wirelessly with a device after an initial USB connection](https://developer.android.com/tools/adb)

[2] [MuntashirAkon/libadb-android — Connection methods and pairing notes](https://github.com/MuntashirAkon/libadb-android)
