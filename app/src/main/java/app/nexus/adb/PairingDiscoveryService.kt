package app.nexus.adb

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A short-lived, user-started foreground service for Android 11+ Wireless Debugging pairing.
 * It discovers only the standard pairing/connect mDNS services and never performs IP or port scans.
 */
class PairingDiscoveryService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var nsdManager: NsdManager
    private lateinit var notifications: NotificationManager
    private lateinit var gateway: AdbGateway
    private lateinit var repository: DeviceRepository

    private var activeListener: NsdManager.DiscoveryListener? = null
    private var currentMode: DiscoveryMode? = null
    private var pairingEndpoint: ResolvedEndpoint? = null
    private var timeoutJob: Job? = null
    private var stopJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        nsdManager = getSystemService(Context.NSD_SERVICE) as NsdManager
        notifications = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        gateway = AdbGateway(applicationContext, AdbIdentityStore(applicationContext))
        repository = DeviceRepository(applicationContext)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startPairingSearch()
            ACTION_STOP -> finishService()
            ACTION_SUBMIT_CODE -> submitPairingCode(intent.getStringExtra(EXTRA_PAIRING_CODE).orEmpty())
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        finishDiscoveryOnly()
        timeoutJob?.cancel()
        stopJob?.cancel()
        super.onDestroy()
    }

    private fun startPairingSearch() {
        if (currentMode != null) return
        startForeground(NOTIFICATION_ID, searchingNotification())
        startDiscovery(DiscoveryMode.Pairing)
        timeoutJob = scope.launch {
            delay(SEARCH_TIMEOUT_MILLIS)
            if (pairingEndpoint == null) showTerminalState("未找到配对服务", "请在你的目标设备上打开“无线调试 → 使用配对码配对设备”后重试。")
        }
    }

    private fun startDiscovery(mode: DiscoveryMode) {
        finishDiscoveryOnly()
        currentMode = mode
        val serviceType = when (mode) {
            DiscoveryMode.Pairing -> PAIRING_SERVICE_TYPE
            DiscoveryMode.Connect -> CONNECT_SERVICE_TYPE
        }
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit

            override fun onServiceFound(service: NsdServiceInfo) {
                if (mode == DiscoveryMode.Pairing && pairingEndpoint != null) return
                runCatching { nsdManager.resolveService(service, resolveListener(mode)) }
            }

            override fun onServiceLost(service: NsdServiceInfo) = Unit

            override fun onDiscoveryStopped(serviceType: String) = Unit

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                showTerminalState("无法启动搜索", "系统未能启动无线调试配对服务发现（错误码 $errorCode）。")
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }
        activeListener = listener
        runCatching { nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onFailure { showTerminalState("无法启动搜索", it.message ?: "系统未能启动配对服务发现。") }
    }

    private fun resolveListener(mode: DiscoveryMode) = object : NsdManager.ResolveListener {
        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit

        override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
            val host = serviceInfo.host?.hostAddress ?: return
            val port = serviceInfo.port.takeIf { it in 1..65535 } ?: return
            when (mode) {
                DiscoveryMode.Pairing -> onPairingServiceResolved(ResolvedEndpoint(host, port, serviceInfo.serviceName))
                DiscoveryMode.Connect -> onConnectServiceResolved(ResolvedEndpoint(host, port, serviceInfo.serviceName))
            }
        }
    }

    private fun onPairingServiceResolved(endpoint: ResolvedEndpoint) {
        if (pairingEndpoint != null) return
        pairingEndpoint = endpoint
        timeoutJob?.cancel()
        notifications.notify(NOTIFICATION_ID, pairingCodeNotification(endpoint))
    }

    private fun submitPairingCode(rawCode: String) {
        val endpoint = pairingEndpoint
        val pairingCode = PairingCodePolicy.normalise(rawCode)
        when {
            endpoint == null -> showTerminalState("尚未找到配对服务", "请先等待通知显示“已找到配对服务”，再输入目标设备当前显示的 6 位配对码。")
            !PairingCodePolicy.isValid(pairingCode) -> {
                notifications.notify(NOTIFICATION_ID, pairingCodeNotification(endpoint, "配对码必须是 6 位数字，请重新输入。"))
            }
            else -> {
                notifications.notify(NOTIFICATION_ID, statusNotification("正在提交配对码", "正在与 ${endpoint.displayName} 建立受权关系。"))
                scope.launch {
                    runCatching {
                        gateway.prepareIdentity()
                        gateway.pair(endpoint.host, endpoint.port, pairingCode)
                    }.onSuccess {
                        startDiscovery(DiscoveryMode.Connect)
                        timeoutJob = scope.launch {
                            delay(CONNECT_DISCOVERY_TIMEOUT_MILLIS)
                            showTerminalState("配对已完成", "未找到连接服务。请在应用内手动填写设备显示的连接端口。")
                        }
                        notifications.notify(NOTIFICATION_ID, statusNotification("配对成功", "正在查找此设备的安全连接服务。"))
                    }.onFailure { error ->
                        showTerminalState("配对未完成", error.message ?: "目标设备拒绝了配对请求，请确认当前配对码和设备端设置。")
                    }
                }
            }
        }
    }

    private fun onConnectServiceResolved(endpoint: ResolvedEndpoint) {
        val paired = pairingEndpoint ?: return
        if (endpoint.host != paired.host) return
        timeoutJob?.cancel()
        finishDiscoveryOnly()
        scope.launch {
            val alias = endpoint.displayName.ifBlank { "无线调试设备" }.take(MAX_ALIAS_LENGTH)
            repository.upsert(
                SavedDevice(
                    alias = alias,
                    host = endpoint.host,
                    pairingPort = paired.port,
                    connectionPort = endpoint.port,
                    connectionMode = AdbConnectionMode.WirelessPairing
                )
            )
            showTerminalState("配对完成", "已保存 ${endpoint.host}:${endpoint.port}；打开 Nexus ADB 即可建立 ADB 会话。")
        }
    }

    private fun showTerminalState(title: String, body: String) {
        finishDiscoveryOnly()
        timeoutJob?.cancel()
        notifications.notify(NOTIFICATION_ID, terminalNotification(title, body))
        stopJob?.cancel()
        stopJob = scope.launch {
            delay(TERMINAL_NOTIFICATION_MILLIS)
            finishService()
        }
    }

    private fun finishDiscoveryOnly() {
        activeListener?.let { listener -> runCatching { nsdManager.stopServiceDiscovery(listener) } }
        activeListener = null
        currentMode = null
    }

    private fun finishService() {
        finishDiscoveryOnly()
        timeoutJob?.cancel()
        stopJob?.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun searchingNotification(): Notification = statusNotification(
        title = "正在搜索配对服务",
        body = "仅查找你的网络中已开启的 Android 无线调试配对服务。"
    )

    private fun pairingCodeNotification(endpoint: ResolvedEndpoint, validationMessage: String? = null): Notification {
        val remoteInput = androidx.core.app.RemoteInput.Builder(REMOTE_INPUT_PAIRING_CODE)
            .setLabel("输入 6 位配对码")
            .build()
        val submitIntent = Intent(this, PairingNotificationReceiver::class.java).setAction(ACTION_SUBMIT_CODE)
        val submitPendingIntent = PendingIntent.getBroadcast(
            this,
            REQUEST_SUBMIT_CODE,
            submitIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        val action = NotificationCompat.Action.Builder(android.R.drawable.ic_menu_send, "输入配对码", submitPendingIntent)
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(false)
            .build()
        return baseNotification("已找到配对服务", validationMessage ?: "${endpoint.displayName} · ${endpoint.host}:${endpoint.port}")
            .addAction(action)
            .build()
    }

    private fun statusNotification(title: String, body: String): Notification = baseNotification(title, body).build()

    private fun terminalNotification(title: String, body: String): Notification = baseNotification(title, body)
        .setOngoing(false)
        .setAutoCancel(true)
        .setTimeoutAfter(TERMINAL_NOTIFICATION_MILLIS)
        .build()

    private fun baseNotification(title: String, body: String): NotificationCompat.Builder {
        val openAppIntent = PendingIntent.getActivity(
            this,
            REQUEST_OPEN_APP,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = Intent(this, PairingNotificationReceiver::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getBroadcast(
            this,
            REQUEST_STOP,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nexus_adb)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "停止搜索", stopPendingIntent)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "无线调试配对", NotificationManager.IMPORTANCE_LOW).apply {
                description = "显示无线调试配对服务查找和配对码输入状态。"
            }
        )
    }

    private enum class DiscoveryMode { Pairing, Connect }

    private data class ResolvedEndpoint(val host: String, val port: Int, val displayName: String)

    companion object {
        const val ACTION_START = "app.nexus.adb.action.START_PAIRING_DISCOVERY"
        const val ACTION_STOP = "app.nexus.adb.action.STOP_PAIRING_DISCOVERY"
        const val ACTION_SUBMIT_CODE = "app.nexus.adb.action.SUBMIT_PAIRING_CODE"
        const val EXTRA_PAIRING_CODE = "app.nexus.adb.extra.PAIRING_CODE"
        const val REMOTE_INPUT_PAIRING_CODE = "app.nexus.adb.remoteinput.PAIRING_CODE"

        private const val CHANNEL_ID = "pairing_discovery"
        private const val NOTIFICATION_ID = 1_801
        private const val REQUEST_OPEN_APP = 1_802
        private const val REQUEST_STOP = 1_803
        private const val REQUEST_SUBMIT_CODE = 1_804
        private const val PAIRING_SERVICE_TYPE = "_adb-tls-pairing._tcp."
        private const val CONNECT_SERVICE_TYPE = "_adb-tls-connect._tcp."
        private const val SEARCH_TIMEOUT_MILLIS = 90_000L
        private const val CONNECT_DISCOVERY_TIMEOUT_MILLIS = 20_000L
        private const val TERMINAL_NOTIFICATION_MILLIS = 10_000L
        private const val MAX_ALIAS_LENGTH = 42

        fun start(context: Context) {
            val intent = Intent(context, PairingDiscoveryService::class.java).setAction(ACTION_START)
            androidx.core.content.ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, PairingDiscoveryService::class.java).setAction(ACTION_STOP))
        }

        fun submitCode(context: Context, rawCode: String) {
            context.startService(
                Intent(context, PairingDiscoveryService::class.java)
                    .setAction(ACTION_SUBMIT_CODE)
                    .putExtra(EXTRA_PAIRING_CODE, rawCode)
            )
        }
    }
}

object PairingCodePolicy {
    fun normalise(raw: String): String = raw.filter(Char::isDigit).take(6)

    fun isValid(code: String): Boolean = code.matches(Regex("\\d{6}"))
}
