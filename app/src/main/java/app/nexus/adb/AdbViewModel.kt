package app.nexus.adb

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.ConnectException
import java.net.SocketTimeoutException

class AdbViewModel(application: Application) : AndroidViewModel(application) {
    private val identityStore = AdbIdentityStore(application)
    private val gateway = AdbGateway(application, identityStore)
    private val endpointChecker = EndpointChecker()
    private val repository = DeviceRepository(application)
    private val _uiState = MutableStateFlow(AdbUiState(identityReady = identityStore.hasIdentity()))
    val uiState: StateFlow<AdbUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.devices.collectLatest { devices ->
                _uiState.update { current ->
                    val validSessions = current.sessions.filterKeys { id -> devices.any { it.id == id } }
                    val validProbes = current.endpointProbes.filterKeys { id -> devices.any { it.id == id } }
                    current.copy(
                        devices = devices,
                        sessions = validSessions,
                        endpointProbes = validProbes,
                        selectedDeviceId = current.selectedDeviceId?.takeIf { selected -> devices.any { it.id == selected } }
                            ?: devices.firstOrNull()?.id,
                        identityReady = identityStore.hasIdentity()
                    )
                }
            }
        }
    }

    fun selectDevice(deviceId: String) {
        _uiState.update { it.copy(selectedDeviceId = deviceId, latestCommand = null) }
    }

    fun prepareIdentity() = launchTask("正在创建本机 ADB 身份…") {
        withContext(Dispatchers.IO) { gateway.prepareIdentity() }
        _uiState.update { it.copy(identityReady = true) }
        addLog(title = "客户端身份已就绪", detail = "已创建仅在此安装内使用的 ADB 客户端密钥。")
    }

    fun pairAndConnect(
        alias: String,
        host: String,
        pairingPortText: String,
        connectionPortText: String,
        pairingCode: String,
        ownerAcknowledged: Boolean
    ) {
        val pairingPort = pairingPortText.toIntOrNull()
        val connectionPort = connectionPortText.toIntOrNull()
        when {
            !ownerAcknowledged -> {
                addFailure("需要授权确认", "请先确认你拥有目标设备或已获得设备所有者的明确授权。")
                return
            }
            alias.trim().isBlank() || host.trim().isBlank() -> {
                addFailure("信息不完整", "请填写设备别名和 IP 地址或主机名。")
                return
            }
            pairingPort == null || pairingPort !in 1..65535 -> {
                addFailure("配对端口无效", "请输入目标设备无线调试页显示的配对端口。")
                return
            }
            connectionPort == null || connectionPort !in 1..65535 -> {
                addFailure("连接端口无效", "请输入目标设备无线调试页显示的连接端口。")
                return
            }
            !pairingCode.trim().matches(Regex("\\d{6}")) -> {
                addFailure("配对码无效", "无线调试配对码必须是目标设备当前显示的 6 位数字。")
                return
            }
        }
        val device = SavedDevice(
            alias = alias.trim(),
            host = host.trim(),
            pairingPort = pairingPort,
            connectionPort = connectionPort,
            connectionMode = AdbConnectionMode.WirelessPairing
        )
        launchTask("正在与 ${device.alias} 配对…") {
            try {
                updateSession(device.id, DeviceConnectionState.Pairing, "正在验证设备端一次性配对码")
                withContext(Dispatchers.IO) { gateway.pair(device.host, device.pairingPort, pairingCode.trim()) }
                repository.upsert(device)
                addLog(device.id, "配对成功", "已保存 ${device.alias} 的连接端点；配对码未保存在本机。")
                updateSession(device.id, DeviceConnectionState.Connecting, "配对完成，正在建立 ADB 会话")
                connectInternal(device)
            } catch (error: Throwable) {
                updateSession(device.id, DeviceConnectionState.Error, error.toUserMessage())
                throw error
            }
        }
    }

    fun connectLegacyTcp(alias: String, host: String, portText: String, ownerAcknowledged: Boolean) {
        val port = portText.toIntOrNull()
        when {
            !identityStore.hasIdentity() -> {
                addFailure("需要客户端身份", "请先创建本机 ADB 身份，再连接已开启 TCP ADB 的旧设备。")
                return
            }
            !ownerAcknowledged -> {
                addFailure("需要授权确认", "请先确认你拥有目标设备或已获得设备所有者的明确授权。")
                return
            }
            alias.trim().isBlank() || host.trim().isBlank() -> {
                addFailure("信息不完整", "请填写设备别名和 IP 地址或主机名。")
                return
            }
            port == null || port !in 1..65535 -> {
                addFailure("TCP 端口无效", "请输入设备所有者已启用的 TCP ADB 端口；旧电视常见为 5555。")
                return
            }
        }
        val device = SavedDevice(
            alias = alias.trim(),
            host = host.trim(),
            connectionPort = port,
            connectionMode = AdbConnectionMode.LegacyTcp
        )
        launchTask("正在直连 ${device.alias}…") {
            try {
                updateSession(device.id, DeviceConnectionState.Connecting, "正在直接连接 ${device.endpoint}")
                connectInternal(device)
                addLog(device.id, "TCP ADB 直连成功", "已连接 ${device.alias}；目标设备的 RSA 授权仍由设备所有者控制。")
            } catch (error: Throwable) {
                updateSession(device.id, DeviceConnectionState.Error, error.toUserMessage())
                throw error
            }
        }
    }

    fun connect(device: SavedDevice) = launchTask("正在连接 ${device.alias}…") {
        try {
            if (device.connectionPort == null) error("缺少连接端口。请删除此记录后使用完整信息重新配对。")
            updateSession(device.id, DeviceConnectionState.Connecting, "正在连接 ${device.endpoint}")
            connectInternal(device)
        } catch (error: Throwable) {
            updateSession(device.id, DeviceConnectionState.Error, error.toUserMessage())
            throw error
        }
    }

    fun disconnect(device: SavedDevice) {
        viewModelScope.launch(Dispatchers.IO) { gateway.disconnect(device.id) }
        updateSession(device.id, DeviceConnectionState.Disconnected, "已由用户断开")
        addLog(device.id, "已断开", "已关闭本地与 ${device.alias} 的 ADB 会话。")
    }

    fun remove(device: SavedDevice) = launchTask("正在移除 ${device.alias}…") {
        withContext(Dispatchers.IO) { gateway.disconnect(device.id) }
        repository.remove(device.id)
        addLog(device.id, "已删除本地记录", "已移除 ${device.alias} 的别名和端点；目标设备上的信任需由设备所有者在系统设置中撤销。")
    }

    fun probeSavedEndpoint(device: SavedDevice) {
        val port = device.connectionPort
        if (port == null) {
            addFailure("缺少保存端口", "${device.alias} 没有可检测的连接端口。请在设备目录中删除后重新添加。")
            return
        }
        _uiState.update { current ->
            current.copy(
                endpointProbes = current.endpointProbes + (
                    device.id to EndpointProbe(
                        reachability = EndpointReachability.Checking,
                        detail = "正在验证 ${device.endpoint}",
                        checkedAt = null,
                        latencyMillis = null
                    )
                )
            )
        }
        launchTask("正在检测 ${device.alias} 端点…") {
            val result = withContext(Dispatchers.IO) { endpointChecker.probe(device.host, port) }
            _uiState.update { current ->
                current.copy(endpointProbes = current.endpointProbes + (device.id to result))
            }
            val title = if (result.reachability == EndpointReachability.Reachable) "端点可达" else "端点不可达"
            val detail = "${device.endpoint} · ${result.detail}"
            addLog(device.id, title, detail, isError = result.reachability != EndpointReachability.Reachable)
        }
    }

    fun refreshSnapshot(device: SavedDevice) = launchTask("正在刷新 ${device.alias}…") {
        ensureConnected(device)
        val snapshot = withContext(Dispatchers.IO) { gateway.refreshSnapshot(device.id) }
        repository.upsert(device.copy(snapshot = snapshot, lastConnectedAt = System.currentTimeMillis(), lastError = null))
        addLog(device.id, "设备快照已更新", "已重新读取设备标识、系统版本与基础状态。")
    }

    fun runReadOnly(device: SavedDevice, command: ReadOnlyCommand) = launchTask("正在执行 ${command.label}…") {
        ensureConnected(device)
        val result = withContext(Dispatchers.IO) { gateway.executeReadOnly(device.id, command) }
        _uiState.update { it.copy(latestCommand = result) }
        addLog(device.id, command.label, "已在 ${device.alias} 执行预置只读查询。")
    }

    fun runCustom(device: SavedDevice, command: String, acknowledged: Boolean) {
        if (!acknowledged) {
            addFailure("需要二次确认", "自定义 Shell 指令可能改变目标设备；请确认你有权执行该操作。")
            return
        }
        launchTask("正在执行自定义命令…") {
            ensureConnected(device)
            val result = withContext(Dispatchers.IO) { gateway.executeCustom(device.id, command.trim()) }
            _uiState.update { it.copy(latestCommand = result) }
            addLog(device.id, "自定义命令已执行", "目标：${device.alias}。命令内容未写入持久设备目录。")
        }
    }

    fun resetIdentity() = launchTask("正在重置客户端身份…") {
        if (_uiState.value.connectedCount > 0) error("请先在设备页断开所有已连接设备。")
        withContext(Dispatchers.IO) { gateway.resetIdentity() }
        _uiState.update { it.copy(identityReady = false) }
        addLog(title = "客户端身份已重置", detail = "下次连接会生成新密钥；设备端可能需要重新配对或授权。")
    }

    fun clearLogs() {
        _uiState.update { it.copy(logs = emptyList(), latestCommand = null) }
    }

    private suspend fun connectInternal(device: SavedDevice) {
        val snapshot = withContext(Dispatchers.IO) { gateway.connect(device.id, device.host, requireNotNull(device.connectionPort)) }
        repository.upsert(device.copy(snapshot = snapshot, lastConnectedAt = System.currentTimeMillis(), lastError = null))
        updateSession(device.id, DeviceConnectionState.Connected, "已连接 ${device.endpoint}")
        addLog(device.id, "连接成功", "已建立到 ${device.alias} 的受权 ADB 会话。")
    }

    private fun ensureConnected(device: SavedDevice) {
        if (!gateway.isConnected(device.id)) error("${device.alias} 当前未连接。请先在设备页建立会话。")
    }

    private fun updateSession(deviceId: String, state: DeviceConnectionState, message: String) {
        _uiState.update { current ->
            current.copy(sessions = current.sessions + (deviceId to DeviceSession(state, message)))
        }
    }

    private fun launchTask(label: String, block: suspend () -> Unit) = viewModelScope.launch {
        _uiState.update { it.copy(isBusy = true, busyLabel = label) }
        runCatching { block() }
            .onFailure { error -> addFailure("操作未完成", error.toUserMessage()) }
        _uiState.update { it.copy(isBusy = false, busyLabel = "") }
    }

    private fun addFailure(title: String, detail: String) = addLog(title = title, detail = detail, isError = true)

    private fun addLog(deviceId: String? = null, title: String, detail: String, isError: Boolean = false) {
        _uiState.update { current ->
            current.copy(logs = (listOf(OperationLog(deviceId = deviceId, title = title, detail = detail, isError = isError)) + current.logs).take(LOG_LIMIT))
        }
    }

    override fun onCleared() {
        gateway.disconnectAll()
        super.onCleared()
    }

    private fun Throwable.toUserMessage(): String = when (this) {
        is SocketTimeoutException -> "连接超时。请确认目标设备已解锁、无线调试已开启且两台设备处于可访问网络。"
        is ConnectException -> "无法连接目标端点。请核对 IP 地址、连接端口和网络隔离设置。"
        else -> message?.takeIf { it.isNotBlank() } ?: "发生未说明的连接错误，请检查设备端无线调试状态。"
    }

    private companion object {
        const val LOG_LIMIT = 80
    }
}
