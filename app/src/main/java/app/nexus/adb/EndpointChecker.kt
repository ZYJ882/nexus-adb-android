package app.nexus.adb

import java.net.InetSocketAddress
import java.net.Socket

/**
 * Verifies exactly one owner-provided endpoint. This is not a port scanner: it never generates
 * hosts, changes ports, retries in the background, sends ADB commands, or identifies services.
 */
class EndpointChecker(
    private val connectTimeoutMillis: Int = CONNECT_TIMEOUT_MILLIS
) {
    fun probe(host: String, port: Int): EndpointProbe {
        require(host.isNotBlank()) { "请输入已保存设备的 IP 地址或主机名。" }
        require(port in 1..65535) { "端口必须介于 1 和 65535 之间。" }

        val startedAt = System.nanoTime()
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host.trim(), port), connectTimeoutMillis)
            }
            EndpointProbe(
                reachability = EndpointReachability.Reachable,
                detail = "已建立 TCP 连接；这只表示保存端点可达，不表示 ADB 已授权。",
                checkedAt = System.currentTimeMillis(),
                latencyMillis = elapsedMillis(startedAt)
            )
        } catch (error: Exception) {
            EndpointProbe(
                reachability = EndpointReachability.Unreachable,
                detail = "未能连接保存端点：${error.userMessage()}",
                checkedAt = System.currentTimeMillis(),
                latencyMillis = elapsedMillis(startedAt)
            )
        }
    }

    private fun elapsedMillis(startedAt: Long): Long = (System.nanoTime() - startedAt) / NANOS_PER_MILLISECOND

    private fun Exception.userMessage(): String = when (this) {
        is java.net.UnknownHostException -> "无法解析主机名"
        is java.net.SocketTimeoutException -> "连接超时"
        is java.net.ConnectException -> "目标拒绝连接或端口未开放"
        else -> message?.takeIf { it.isNotBlank() } ?: "网络不可达"
    }

    private companion object {
        const val CONNECT_TIMEOUT_MILLIS = 2_500
        const val NANOS_PER_MILLISECOND = 1_000_000L
    }
}
