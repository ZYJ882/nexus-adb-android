package app.nexus.adb

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DevicesOther
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SettingsEthernet
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.DateFormat
import java.util.Date

private val Ink = Color(0xFF121827)
private val Muted = Color(0xFF64748B)
private val Canvas = Color(0xFFF6F8FC)
private val Navy = Color(0xFF1E3A8A)
private val Blue = Color(0xFF2563EB)
private val Cyan = Color(0xFF0891B2)
private val Mint = Color(0xFF0F766E)
private val Danger = Color(0xFFB42318)
private val SoftBlue = Color(0xFFEAF1FF)
private val SoftMint = Color(0xFFE6F6F1)
private val SoftAmber = Color(0xFFFFF5E6)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NexusAdbApp() }
    }
}

private enum class AppTab(val label: String, val icon: ImageVector) {
    Overview("概览", Icons.Outlined.Hub),
    Pair("配对", Icons.Outlined.AddLink),
    Devices("设备", Icons.Outlined.DevicesOther),
    Console("命令", Icons.Outlined.Terminal),
    Security("安全", Icons.Outlined.Security)
}

@Composable
private fun NexusAdbApp(viewModel: AdbViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableStateOf(AppTab.Overview) }

    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme.copy(
            primary = Blue,
            secondary = Cyan,
            tertiary = Mint,
            background = Canvas,
            surface = Color.White,
            onSurface = Ink
        )
    ) {
        Scaffold(
            containerColor = Canvas,
            bottomBar = {
                NavigationBar(containerColor = Color.White) {
                    AppTab.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = { Text(tab.label, fontSize = 11.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Blue,
                                selectedTextColor = Blue,
                                indicatorColor = SoftBlue
                            )
                        )
                    }
                }
            }
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                when (selectedTab) {
                    AppTab.Overview -> OverviewScreen(state, viewModel, onOpenPair = { selectedTab = AppTab.Pair })
                    AppTab.Pair -> PairScreen(state, viewModel)
                    AppTab.Devices -> DevicesScreen(state, viewModel, onOpenPair = { selectedTab = AppTab.Pair }, onOpenConsole = { selectedTab = AppTab.Console })
                    AppTab.Console -> ConsoleScreen(state, viewModel, onOpenDevices = { selectedTab = AppTab.Devices })
                    AppTab.Security -> SecurityScreen(state, viewModel)
                }
                if (state.isBusy) BusyOverlay(state.busyLabel)
            }
        }
    }
}

@Composable
private fun OverviewScreen(state: AdbUiState, viewModel: AdbViewModel, onOpenPair: () -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Nexus ADB", color = Navy, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("受权的无线设备管理", color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("将这台设备作为 ADB 客户端，配对并管理你拥有或已获明确授权的 Android 设备。", color = Muted, fontSize = 14.sp, lineHeight = 20.sp)
        }
        item { ConnectionHero(state, viewModel, onOpenPair) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                MetricCard("已保存", state.devices.size.toString(), "台设备", SoftBlue, Blue, Modifier.weight(1f))
                MetricCard("已连接", state.connectedCount.toString(), "个会话", SoftMint, Mint, Modifier.weight(1f))
                MetricCard("本机身份", if (state.identityReady) "已就绪" else "未创建", "ADB 密钥", SoftAmber, Color(0xFFB45309), Modifier.weight(1f))
            }
        }
        item { SectionHeader("连接前确认", "无线调试不是远程控制权限") }
        item {
            InfoCard(
                title = "仅连接受权设备",
                body = "Android 11+ 设备须由所有者开启无线调试并提供配对信息；旧电视则必须已由所有者开启 TCP ADB 监听，首次连接可能需确认 RSA 授权。",
                accent = Mint,
                icon = Icons.Outlined.VerifiedUser
            )
        }
        item {
            InfoCard(
                title = "不会搜索或猜测设备",
                body = "Nexus ADB 不扫描局域网、不保存配对码、不绕过认证，也不会在后台自动重连。删除本地记录不等于撤销设备端授权。",
                accent = Navy,
                icon = Icons.Outlined.Lock
            )
        }
        item { SectionHeader("最近操作", "仅保留本次应用会话中的摘要") }
        if (state.logs.isEmpty()) {
            item { EmptyCard("尚无操作记录", "创建本机 ADB 身份或完成第一台设备配对后，状态摘要会显示在这里。") }
        } else {
            items(state.logs.take(5), key = { it.id }) { log -> OperationLogCard(log, state.devices.firstOrNull { it.id == log.deviceId }?.alias) }
        }
    }
}

@Composable
private fun ConnectionHero(state: AdbUiState, viewModel: AdbViewModel, onOpenPair: () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Navy),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.SettingsEthernet, contentDescription = null, tint = Color.White)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (state.connectedCount > 0) "会话运行中" else "等待受权配对", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(if (state.connectedCount > 0) "${state.connectedCount} 个设备会话已建立" else "先准备客户端身份，再输入设备端显示的配对信息", color = Color(0xFFC9D7FF), fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = { if (state.identityReady) onOpenPair() else viewModel.prepareIdentity() },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Navy),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(if (state.identityReady) Icons.Outlined.AddLink else Icons.Outlined.Key, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (state.identityReady) "配对一台设备" else "创建本机 ADB 身份", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun MetricCard(title: String, value: String, caption: String, background: Color, accent: Color, modifier: Modifier = Modifier) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = background), modifier = modifier) {
        Column(Modifier.padding(13.dp)) {
            Text(title, color = Muted, fontSize = 11.sp)
            Spacer(Modifier.height(6.dp))
            Text(value, color = accent, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(caption, color = Muted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun PairScreen(state: AdbUiState, viewModel: AdbViewModel) {
    var connectionMode by rememberSaveable { mutableStateOf(AdbConnectionMode.WirelessPairing.name) }
    var alias by rememberSaveable { mutableStateOf("") }
    var host by rememberSaveable { mutableStateOf("") }
    var pairingPort by rememberSaveable { mutableStateOf("") }
    var connectionPort by rememberSaveable { mutableStateOf("") }
    var pairingCode by rememberSaveable { mutableStateOf("") }
    var legacyPort by rememberSaveable { mutableStateOf("5555") }
    var acknowledged by rememberSaveable { mutableStateOf(false) }
    val isLegacyTcp = connectionMode == AdbConnectionMode.LegacyTcp.name
    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) PairingDiscoveryService.start(context)
    }
    fun startNotificationPairing() {
        val needsPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        else PairingDiscoveryService.start(context)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("添加受权设备", color = Ink, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text("选择目标设备实际启用的 ADB 方式。应用只连接你手动填写的端点，不扫描局域网或尝试开启设备端调试。", color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            AssistChip(
                onClick = { connectionMode = AdbConnectionMode.WirelessPairing.name },
                label = { Text("Android 11+ 配对") },
                leadingIcon = { Icon(Icons.Outlined.AddLink, null, Modifier.size(17.dp)) },
                colors = androidx.compose.material3.AssistChipDefaults.assistChipColors(containerColor = if (!isLegacyTcp) SoftBlue else Color.White)
            )
            AssistChip(
                onClick = { connectionMode = AdbConnectionMode.LegacyTcp.name },
                label = { Text("旧电视 TCP") },
                leadingIcon = { Icon(Icons.Outlined.SettingsEthernet, null, Modifier.size(17.dp)) },
                colors = androidx.compose.material3.AssistChipDefaults.assistChipColors(containerColor = if (isLegacyTcp) SoftBlue else Color.White)
            )
        }
        if (!state.identityReady) {
            InfoCard("先创建本机身份", "所有连接都使用此安装独有的 ADB 客户端密钥；电视端仍可要求所有者确认 RSA 授权。", Blue, Icons.Outlined.Key)
            Button(onClick = viewModel::prepareIdentity, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) { Text("创建客户端身份") }
        }
        OutlinedTextField(value = alias, onValueChange = { alias = it }, label = { Text("设备别名") }, placeholder = { Text(if (isLegacyTcp) "例如：客厅电视" else "例如：办公室测试机") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("IP 地址或主机名") }, placeholder = { Text("例如：192.168.1.24") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        if (isLegacyTcp) {
            InfoCard(
                "旧设备 TCP ADB 直连",
                "仅适用于设备所有者已在电视开发者选项、USB 初始授权流程或厂商维护设置中开启 ADB TCP 监听的设备。常见端口是 5555，但请以设备实际设置为准。",
                Cyan,
                Icons.Outlined.SettingsEthernet
            )
            PairStep(number = "1", text = "在电视端由所有者开启 USB 调试 / 网络 ADB，并确认电视与本机在可访问网络。")
            PairStep(number = "2", text = "填写电视的局域网 IP 与已启用的 ADB TCP 端口；不会搜索或猜测端口。")
            PairStep(number = "3", text = "首次使用本机身份连接时，若电视显示 RSA 授权提示，请由设备所有者确认。")
            NumberField("TCP ADB 端口（常见 5555）", legacyPort, { legacyPort = it }, Modifier.fillMaxWidth())
        } else {
            Text("在目标设备的“开发者选项 → 无线调试 → 使用配对码配对设备”中查看下列信息。连接端口在无线调试主页面显示。", color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
            PairStep(number = "1", text = "目标设备已解锁、已开启无线调试，并处于可访问的网络。")
            PairStep(number = "2", text = "选择“使用配对码配对设备”，记录 IP、配对端口和当前显示的 6 位代码。")
            PairStep(number = "3", text = "返回无线调试主页面，记录“IP 地址和端口”中的连接端口。")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                NumberField("配对端口", pairingPort, { pairingPort = it }, Modifier.weight(1f))
                NumberField("连接端口", connectionPort, { connectionPort = it }, Modifier.weight(1f))
            }
            OutlinedTextField(
                value = pairingCode,
                onValueChange = { pairingCode = it.filter(Char::isDigit).take(6) },
                label = { Text("一次性 6 位配对码") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                visualTransformation = if (pairingCode.isBlank()) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(SoftAmber).clickable { acknowledged = !acknowledged }.padding(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Checkbox(checked = acknowledged, onCheckedChange = { acknowledged = it })
            Spacer(Modifier.width(7.dp))
            Text("我确认拥有目标设备，或已获得设备所有者明确授权；我不会将本工具用于未获许可的设备。", color = Ink, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 6.dp))
        }
        if (!isLegacyTcp) {
            InfoCard(
                "通知栏配对服务",
                "可主动开始短时搜索已开启的无线调试配对服务。找到后会在通知栏显示“输入配对码”；完成、失败、超时或点击停止搜索后服务会结束。",
                Cyan,
                Icons.Outlined.AddLink
            )
            OutlinedButton(
                onClick = ::startNotificationPairing,
                enabled = acknowledged && !state.isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.SettingsEthernet, null, Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text("在通知栏中查找并输入配对码")
            }
        }
        Button(
            onClick = {
                if (isLegacyTcp) viewModel.connectLegacyTcp(alias, host, legacyPort, acknowledged)
                else viewModel.pairAndConnect(alias, host, pairingPort, connectionPort, pairingCode, acknowledged)
            },
            enabled = state.identityReady && !state.isBusy,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(15.dp)
        ) {
            Icon(if (isLegacyTcp) Icons.Outlined.SettingsEthernet else Icons.Outlined.Link, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (isLegacyTcp) "直接连接 TCP ADB" else "配对并建立会话", fontWeight = FontWeight.Bold)
        }
        Text(
            if (isLegacyTcp) "TCP 直连不会在目标设备上开启调试、绕过 RSA 授权或保存任何密码。连接失败时请由设备所有者核对电视端配置。"
            else "配对码只用于本次传输，不会保存。也可在确认授权后选择“在通知栏中查找并输入配对码”；该方式只发现标准无线调试配对服务，不扫描 IP 或端口。",
            color = Muted,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )
    }
}

@Composable
private fun NumberField(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit).take(5)) },
        label = { Text(label) },
        modifier = modifier,
        singleLine = true,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number)
    )
}

@Composable
private fun PairStep(number: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(SoftBlue), contentAlignment = Alignment.Center) {
            Text(number, color = Blue, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        Spacer(Modifier.width(10.dp))
        Text(text, color = Ink, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun DevicesScreen(state: AdbUiState, viewModel: AdbViewModel, onOpenPair: () -> Unit, onOpenConsole: () -> Unit) {
    var pendingRemoval by remember { mutableStateOf<SavedDevice?>(null) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("设备目录", color = Ink, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                    Text("每一项都需指定连接目标，不会自动寻找设备。", color = Muted, fontSize = 13.sp)
                }
                TextButton(onClick = onOpenPair) { Text("添加设备") }
            }
        }
        if (state.devices.isEmpty()) {
            item { EmptyCard("还没有设备", "在“配对”页选择 Android 11+ 无线调试配对，或选择已开启 TCP ADB 的旧电视直连。") }
        } else {
            items(state.devices, key = { it.id }) { device ->
                DeviceCard(
                    device = device,
                    session = state.sessionFor(device.id),
                    probe = state.probeFor(device.id),
                    selected = state.selectedDeviceId == device.id,
                    onSelect = { viewModel.selectDevice(device.id) },
                    onProbe = { viewModel.probeSavedEndpoint(device) },
                    onConnect = { viewModel.connect(device) },
                    onDisconnect = { viewModel.disconnect(device) },
                    onRefresh = { viewModel.refreshSnapshot(device) },
                    onOpenConsole = { viewModel.selectDevice(device.id); onOpenConsole() },
                    onDelete = { pendingRemoval = device }
                )
            }
        }
    }
    pendingRemoval?.let { device ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { Text("删除本地记录？") },
            text = { Text("这只会删除本应用保存的别名和端点，并关闭本地会话。目标设备上的 ADB 信任必须由设备所有者在系统设置中撤销。") },
            confirmButton = { TextButton(onClick = { viewModel.remove(device); pendingRemoval = null }) { Text("删除", color = Danger) } },
            dismissButton = { TextButton(onClick = { pendingRemoval = null }) { Text("取消") } }
        )
    }
}

@Composable
private fun DeviceCard(
    device: SavedDevice,
    session: DeviceSession,
    probe: EndpointProbe,
    selected: Boolean,
    onSelect: () -> Unit,
    onProbe: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onRefresh: () -> Unit,
    onOpenConsole: () -> Unit,
    onDelete: () -> Unit
) {
    val statusColor = when (session.state) {
        DeviceConnectionState.Connected -> Mint
        DeviceConnectionState.Error -> Danger
        DeviceConnectionState.Pairing, DeviceConnectionState.Connecting -> Color(0xFFD97706)
        DeviceConnectionState.Disconnected -> Muted
    }
    ElevatedCard(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = if (selected) SoftBlue else Color.White),
        modifier = Modifier.fillMaxWidth().clickable { onSelect() }
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(statusColor.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.DevicesOther, contentDescription = null, tint = statusColor)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(device.alias, color = Ink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text("${device.connectionMode.shortLabel} · ${device.snapshot?.displayName ?: device.endpoint}", color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                StatusBadge(session.state.label, statusColor)
            }
            Text(session.message, color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
            EndpointProbeStatus(probe)
            if (device.connectionPort != null) {
                OutlinedButton(
                    onClick = onProbe,
                    enabled = probe.reachability != EndpointReachability.Checking,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.SettingsEthernet, null, Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (probe.reachability == EndpointReachability.Checking) "正在检测端点" else "检测已保存端点")
                }
            }
            device.snapshot?.let { snapshot ->
                Surface(color = Color.White.copy(alpha = 0.74f), shape = RoundedCornerShape(12.dp)) {
                    Column(Modifier.padding(10.dp)) {
                        Text("${snapshot.displayName} · API ${snapshot.sdk.ifBlank { "—" }} · ${snapshot.abi.ifBlank { "ABI 未知" }}", color = Ink, fontSize = 12.sp)
                        if (snapshot.battery.isNotBlank()) Text(snapshot.battery, color = Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (session.state.isConnected()) {
                    OutlinedButton(onClick = onRefresh, modifier = Modifier.weight(1f)) { Icon(Icons.Outlined.Refresh, null, Modifier.size(17.dp)); Spacer(Modifier.width(5.dp)); Text("刷新") }
                    Button(onClick = onOpenConsole, modifier = Modifier.weight(1f)) { Icon(Icons.Outlined.Code, null, Modifier.size(17.dp)); Spacer(Modifier.width(5.dp)); Text("命令") }
                    IconButton(onClick = onDisconnect) { Icon(Icons.Outlined.Link, contentDescription = "断开", tint = Muted) }
                } else {
                    Button(onClick = onConnect, modifier = Modifier.weight(1f), enabled = device.connectionPort != null) { Icon(Icons.Outlined.Link, null, Modifier.size(17.dp)); Spacer(Modifier.width(5.dp)); Text("连接") }
                    IconButton(onClick = onDelete) { Icon(Icons.Outlined.DeleteOutline, contentDescription = "删除", tint = Muted) }
                }
            }
        }
    }
}

@Composable
private fun EndpointProbeStatus(probe: EndpointProbe) {
    val color = when (probe.reachability) {
        EndpointReachability.Reachable -> Mint
        EndpointReachability.Unreachable -> Danger
        EndpointReachability.Checking -> Color(0xFFD97706)
        EndpointReachability.Unknown -> Muted
    }
    val checkedAt = probe.checkedAt?.let { " · ${formatTime(it)}" }.orEmpty()
    val latency = probe.latencyMillis?.let { " · ${it}ms" }.orEmpty()
    Surface(color = color.copy(alpha = 0.10f), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (probe.reachability == EndpointReachability.Checking) {
                CircularProgressIndicator(Modifier.size(15.dp), color = color, strokeWidth = 2.dp)
            } else {
                Icon(Icons.Outlined.SettingsEthernet, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(probe.reachability.label, color = color, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Text("${probe.detail}$latency$checkedAt", color = Muted, fontSize = 11.sp, lineHeight = 16.sp)
            }
        }
    }
}

@Composable
private fun ConsoleScreen(state: AdbUiState, viewModel: AdbViewModel, onOpenDevices: () -> Unit) {
    val device = state.selectedDevice
    var customCommand by rememberSaveable { mutableStateOf("") }
    var acknowledged by rememberSaveable { mutableStateOf(false) }
    var confirmCustom by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("命令中心", color = Ink, fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Text("默认提供只读查询；自定义 Shell 指令必须明确确认并仅在当前选中设备上执行。", color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
        }
        if (device == null) {
            item { EmptyCard("请选择一台设备", "先在“设备”页完成配对与连接，再在这里运行只读查询或经确认的自定义指令。", actionLabel = "打开设备目录", onAction = onOpenDevices) }
        } else {
            val session = state.sessionFor(device.id)
            item {
                DeviceTargetCard(device, session, onOpenDevices)
            }
            item { SectionHeader("预置只读查询", "目标：${device.alias}") }
            items(ReadOnlyCommand.entries, key = { it.name }) { command ->
                ElevatedCard(shape = RoundedCornerShape(16.dp), colors = CardDefaults.elevatedCardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(command.label, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            Text(command.description, color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
                        }
                        TextButton(onClick = { viewModel.runReadOnly(device, command) }, enabled = session.state.isConnected()) { Text("运行") }
                    }
                }
            }
            item { SectionHeader("自定义 Shell", "仅限你有权管理的设备") }
            item {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = customCommand,
                            onValueChange = { customCommand = it.replace("\n", "") },
                            label = { Text("单行 Shell 指令") },
                            placeholder = { Text("例如：getprop ro.build.version.release") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                        )
                        Row(verticalAlignment = Alignment.Top, modifier = Modifier.clickable { acknowledged = !acknowledged }) {
                            Checkbox(checked = acknowledged, onCheckedChange = { acknowledged = it })
                            Spacer(Modifier.width(7.dp))
                            Text("我理解该指令可能更改目标设备；我拥有设备或已获明确授权，并愿意承担命令后果。", color = Muted, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 6.dp))
                        }
                        Button(
                            onClick = { confirmCustom = true },
                            enabled = session.state.isConnected() && customCommand.isNotBlank() && acknowledged,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(13.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Ink)
                        ) { Icon(Icons.Outlined.Terminal, null); Spacer(Modifier.width(7.dp)); Text("确认后执行") }
                    }
                }
            }
            state.latestCommand?.let { result ->
                item { CommandOutputCard(result) }
            }
        }
    }
    if (confirmCustom && device != null) {
        AlertDialog(
            onDismissRequest = { confirmCustom = false },
            title = { Text("确认在 ${device.alias} 上执行？") },
            text = { Text("将执行：\n${customCommand}\n\n请仅对你拥有或已获明确授权的设备执行命令。") },
            confirmButton = { TextButton(onClick = { viewModel.runCustom(device, customCommand, acknowledged); confirmCustom = false }) { Text("执行") } },
            dismissButton = { TextButton(onClick = { confirmCustom = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun DeviceTargetCard(device: SavedDevice, session: DeviceSession, onOpenDevices: () -> Unit) {
    Surface(color = if (session.state.isConnected()) SoftMint else SoftAmber, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.DevicesOther, contentDescription = null, tint = if (session.state.isConnected()) Mint else Color(0xFFB45309))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(device.alias, color = Ink, fontWeight = FontWeight.Bold)
                Text("${device.endpoint} · ${session.state.label}", color = Muted, fontSize = 12.sp)
            }
            TextButton(onClick = onOpenDevices) { Text("切换") }
        }
    }
}

@Composable
private fun CommandOutputCard(result: CommandResult) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Ink), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("最近输出 · ${formatTime(result.executedAt)}", color = Color(0xFFBFD2FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(result.command, color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            HorizontalDivider(color = Color.White.copy(alpha = 0.16f))
            SelectionContainer {
                Text(result.output.ifBlank { "命令已完成，但目标未返回文本输出。" }, color = Color(0xFFE6EDF9), fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
private fun SecurityScreen(state: AdbUiState, viewModel: AdbViewModel) {
    var confirmReset by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("安全与身份", color = Ink, fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Text("无线 ADB 的可信关系由设备端授权和这台设备的客户端密钥共同建立。", color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
        }
        item {
            InfoCard(
                title = if (state.identityReady) "客户端身份已创建" else "尚未创建客户端身份",
                body = if (state.identityReady) "此安装的 ADB RSA 私钥和证书经 Android 加密存储保护。私钥不会显示、导出或写入操作日志。" else "开始配对前需要创建本机 ADB 客户端身份。",
                accent = if (state.identityReady) Mint else Color(0xFFB45309),
                icon = Icons.Outlined.Key
            )
        }
        item {
            if (state.identityReady) {
                OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.fillMaxWidth(), enabled = state.connectedCount == 0) {
                    Icon(Icons.Outlined.Refresh, null); Spacer(Modifier.width(8.dp)); Text("重置客户端身份")
                }
            } else {
                Button(onClick = viewModel::prepareIdentity, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Key, null); Spacer(Modifier.width(8.dp)); Text("创建客户端身份") }
            }
        }
        item { SectionHeader("设备端撤销", "本应用无法替代所有者操作") }
        item {
            InfoCard(
                title = "如何在目标设备撤销信任",
                body = "由设备所有者打开“开发者选项 → 无线调试”，在已配对设备中忘记此客户端，或使用“撤销 USB 调试授权”。删除本地记录只会清除本应用数据。",
                accent = Blue,
                icon = Icons.Outlined.VerifiedUser
            )
        }
        item { SectionHeader("操作摘要", "不包含配对码、私钥或远端账户凭据") }
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("当前会话记录 ${state.logs.size} 条", color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = viewModel::clearLogs, enabled = state.logs.isNotEmpty()) { Text("清除摘要") }
            }
        }
        if (state.logs.isEmpty()) {
            item { EmptyCard("暂无记录", "后续配对、连接、断开和命令执行会在此显示为本地会话摘要。") }
        } else {
            items(state.logs, key = { it.id }) { log -> OperationLogCard(log, state.devices.firstOrNull { it.id == log.deviceId }?.alias) }
        }
    }
    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("重置客户端身份？") },
            text = { Text("这会删除本安装使用的 ADB 客户端密钥。后续连接可能要求你在目标设备上重新配对或重新授权。请先确保没有已连接设备。") },
            confirmButton = { TextButton(onClick = { viewModel.resetIdentity(); confirmReset = false }) { Text("重置", color = Danger) } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun InfoCard(title: String, body: String, accent: Color, icon: ImageVector) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(15.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(accent.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.height(4.dp))
                Text(body, color = Muted, fontSize = 12.sp, lineHeight = 18.sp)
            }
        }
    }
}

@Composable
private fun EmptyCard(title: String, body: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp)) {
            Text(title, color = Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(Modifier.height(5.dp))
            Text(body, color = Muted, fontSize = 13.sp, lineHeight = 19.sp)
            if (actionLabel != null && onAction != null) {
                TextButton(onClick = onAction, modifier = Modifier.padding(top = 5.dp)) { Text(actionLabel) }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String) {
    Column {
        Text(title, color = Ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(subtitle, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun StatusBadge(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.12f), shape = RoundedCornerShape(50)) {
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
    }
}

@Composable
private fun OperationLogCard(log: OperationLog, deviceAlias: String?) {
    Card(shape = RoundedCornerShape(15.dp), colors = CardDefaults.cardColors(containerColor = if (log.isError) Color(0xFFFFF0EE) else Color.White), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(if (log.isError) Danger else Mint))
                Spacer(Modifier.width(8.dp))
                Text(log.title, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(formatTime(log.timestamp), color = Muted, fontSize = 10.sp)
            }
            Spacer(Modifier.height(5.dp))
            Text(listOfNotNull(deviceAlias, log.detail).joinToString(" · "), color = Muted, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun BusyOverlay(label: String) {
    Box(Modifier.fillMaxSize().background(Color(0x990F172A)), contentAlignment = Alignment.Center) {
        Surface(color = Color.White, shape = RoundedCornerShape(18.dp), shadowElevation = 8.dp) {
            Row(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), color = Blue, strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text(label.ifBlank { "正在处理…" }, color = Ink, fontSize = 13.sp)
            }
        }
    }
}

private fun formatTime(timestamp: Long): String = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(timestamp))
