package app.nexus.adb

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.PrivateKey
import java.security.cert.Certificate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * A narrow adapter around libadb. It intentionally does not discover, scan or reconnect in the
 * background: every target host and port comes from the device owner through the visible UI.
 */
class AdbGateway(context: Context, private val identityStore: AdbIdentityStore) {
    private val appContext = context.applicationContext
    private val managers = ConcurrentHashMap<String, NexusConnectionManager>()

    fun prepareIdentity() {
        identityStore.getOrCreate()
    }

    fun pair(host: String, pairingPort: Int, pairingCode: String) {
        requireValidEndpoint(host, pairingPort)
        require(pairingCode.matches(Regex("\\d{6}"))) { "配对码必须为 6 位数字。" }
        val manager = newManager()
        manager.pair(host, pairingPort, pairingCode)
    }

    fun connect(deviceId: String, host: String, connectionPort: Int): DeviceSnapshot {
        requireValidEndpoint(host, connectionPort)
        disconnect(deviceId)
        val manager = newManager()
        val connected = manager.connect(host, connectionPort)
        if (!connected && !manager.isConnected) {
            manager.disconnect()
            throw IOException("目标设备未建立 ADB 会话。请检查无线调试状态、连接端口和授权状态。")
        }
        managers[deviceId] = manager
        return collectSnapshot(manager)
    }

    fun isConnected(deviceId: String): Boolean = managers[deviceId]?.isConnected == true

    fun disconnect(deviceId: String) {
        managers.remove(deviceId)?.let { manager ->
            runCatching { manager.disconnect() }
        }
    }

    fun disconnectAll() {
        managers.keys.toList().forEach(::disconnect)
    }

    fun executeReadOnly(deviceId: String, command: ReadOnlyCommand): CommandResult =
        CommandResult(command.command, execute(deviceId, command.command))

    fun executeCustom(deviceId: String, command: String): CommandResult {
        require(command.isNotBlank()) { "请输入要执行的单行命令。" }
        require(command.none { it == '\u0000' || it == '\n' || it == '\r' }) { "命令只能包含单行文本。" }
        return CommandResult(command, execute(deviceId, command))
    }

    fun refreshSnapshot(deviceId: String): DeviceSnapshot {
        val manager = managers[deviceId] ?: throw IOException("设备尚未连接。")
        return collectSnapshot(manager)
    }

    fun resetIdentity() {
        check(managers.values.none { it.isConnected }) { "请先断开所有设备，再重置客户端身份。" }
        identityStore.reset()
    }

    private fun newManager(): NexusConnectionManager {
        val identity = identityStore.getOrCreate()
        return NexusConnectionManager(identity).apply {
            // API 30 is the baseline for the Wireless Debugging pairing workflow.
            setApi(Build.VERSION_CODES.R)
            setTimeout(CONNECTION_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            setThrowOnUnauthorised(true)
        }
    }

    private fun collectSnapshot(manager: NexusConnectionManager): DeviceSnapshot {
        val identity = shell(manager, "getprop ro.product.manufacturer; getprop ro.product.model; getprop ro.build.version.sdk; getprop ro.product.cpu.abi; getprop ro.serialno")
            .lineSequence().map(String::trim).toList()
        val battery = shell(manager, "dumpsys battery | grep -E 'level:|status:' | tr '\\n' ' '").trim()
        val network = shell(manager, "ip route | head -n 1").trim()
        return DeviceSnapshot(
            manufacturer = identity.getOrNull(0).orEmpty(),
            model = identity.getOrNull(1).orEmpty(),
            sdk = identity.getOrNull(2).orEmpty(),
            abi = identity.getOrNull(3).orEmpty(),
            serial = identity.getOrNull(4).orEmpty(),
            battery = battery,
            network = network,
            capturedAt = System.currentTimeMillis()
        )
    }

    private fun execute(deviceId: String, command: String): String {
        val manager = managers[deviceId] ?: throw IOException("设备尚未连接。")
        if (!manager.isConnected) throw IOException("ADB 会话已断开，请重新连接。")
        return shell(manager, command)
    }

    private fun shell(manager: NexusConnectionManager, command: String): String {
        val stream = manager.openStream("shell:$command")
        return stream.readTextSafely()
    }

    private fun AdbStream.readTextSafely(): String {
        return try {
            openInputStream().use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (output.size() < MAX_OUTPUT_BYTES) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    val remaining = MAX_OUTPUT_BYTES - output.size()
                    output.write(buffer, 0, minOf(read, remaining))
                }
                val suffix = if (output.size() >= MAX_OUTPUT_BYTES) "\n[输出已截断为 64 KB]" else ""
                output.toString(Charsets.UTF_8.name()) + suffix
            }
        } finally {
            runCatching { close() }
        }
    }

    private fun requireValidEndpoint(host: String, port: Int) {
        require(host.isNotBlank()) { "请输入目标设备的 IP 地址或主机名。" }
        require(port in 1..65535) { "端口必须介于 1 和 65535 之间。" }
    }

    private class NexusConnectionManager(private val identity: AdbIdentity) : AbsAdbConnectionManager() {
        override fun getPrivateKey(): PrivateKey = identity.privateKey
        override fun getCertificate(): Certificate = identity.certificate
        override fun getDeviceName(): String = "Nexus ADB"
    }

    private companion object {
        const val CONNECTION_TIMEOUT_SECONDS = 15L
        const val MAX_OUTPUT_BYTES = 64 * 1024
    }
}
