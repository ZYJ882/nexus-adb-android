package app.nexus.adb

import java.util.UUID

enum class DeviceConnectionState(val label: String) {
    Disconnected("未连接"),
    Pairing("配对中"),
    Connecting("连接中"),
    Connected("已连接"),
    Error("需处理")
}

enum class AdbConnectionMode(val label: String, val shortLabel: String) {
    WirelessPairing("无线调试配对", "配对"),
    LegacyTcp("旧设备 TCP ADB", "TCP 直连")
}

data class DeviceSnapshot(
    val manufacturer: String = "",
    val model: String = "",
    val sdk: String = "",
    val abi: String = "",
    val serial: String = "",
    val battery: String = "",
    val network: String = "",
    val capturedAt: Long = 0L
) {
    val displayName: String
        get() = listOf(manufacturer, model).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Android 设备" }
}

data class SavedDevice(
    val id: String = UUID.randomUUID().toString(),
    val alias: String,
    val host: String,
    val pairingPort: Int = 0,
    val connectionPort: Int?,
    val connectionMode: AdbConnectionMode = AdbConnectionMode.WirelessPairing,
    val createdAt: Long = System.currentTimeMillis(),
    val lastConnectedAt: Long? = null,
    val lastError: String? = null,
    val snapshot: DeviceSnapshot? = null
) {
    val endpoint: String
        get() = if (connectionPort == null) host else "$host:$connectionPort"
}

data class DeviceSession(
    val state: DeviceConnectionState = DeviceConnectionState.Disconnected,
    val message: String = "尚未建立连接",
    val updatedAt: Long = System.currentTimeMillis()
)

enum class EndpointReachability(val label: String) {
    Unknown("未检测"),
    Checking("检测中"),
    Reachable("端点可达"),
    Unreachable("端点不可达")
}

data class EndpointProbe(
    val reachability: EndpointReachability = EndpointReachability.Unknown,
    val detail: String = "尚未检测保存的端点",
    val checkedAt: Long? = null,
    val latencyMillis: Long? = null
)

data class OperationLog(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val deviceId: String? = null,
    val title: String,
    val detail: String,
    val isError: Boolean = false
)

data class CommandResult(
    val command: String,
    val output: String,
    val executedAt: Long = System.currentTimeMillis()
)

data class AdbUiState(
    val devices: List<SavedDevice> = emptyList(),
    val sessions: Map<String, DeviceSession> = emptyMap(),
    val endpointProbes: Map<String, EndpointProbe> = emptyMap(),
    val selectedDeviceId: String? = null,
    val isBusy: Boolean = false,
    val busyLabel: String = "",
    val latestCommand: CommandResult? = null,
    val logs: List<OperationLog> = emptyList(),
    val identityReady: Boolean = false
) {
    val selectedDevice: SavedDevice?
        get() = devices.firstOrNull { it.id == selectedDeviceId }

    fun sessionFor(deviceId: String): DeviceSession = sessions[deviceId] ?: DeviceSession()

    fun probeFor(deviceId: String): EndpointProbe = endpointProbes[deviceId] ?: EndpointProbe()

    val connectedCount: Int
        get() = sessions.values.count { it.state == DeviceConnectionState.Connected }
}

enum class ReadOnlyCommand(val label: String, val command: String, val description: String) {
    DeviceIdentity(
        "设备标识",
        "getprop ro.product.manufacturer; getprop ro.product.model; getprop ro.build.version.sdk; getprop ro.serialno",
        "读取厂商、型号、系统 API 级别与序列号。"
    ),
    Battery(
        "电量状态",
        "dumpsys battery | head -n 24",
        "读取当前电量、供电与充电状态。"
    ),
    Network(
        "网络摘要",
        "ip route | head -n 12; getprop dhcp.wlan0.ipaddress",
        "读取路由与 WLAN 地址摘要。"
    ),
    Storage(
        "存储摘要",
        "df -h /data /sdcard 2>/dev/null",
        "读取数据分区与共享存储的容量摘要。"
    )
}

fun DeviceConnectionState.isConnected(): Boolean = this == DeviceConnectionState.Connected
