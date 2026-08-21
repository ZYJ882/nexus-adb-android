package app.nexus.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbModelsTest {
    @Test
    fun `endpoint includes connection port only when it exists`() {
        assertEquals("192.168.1.24:37895", SavedDevice(alias = "测试机", host = "192.168.1.24", pairingPort = 37123, connectionPort = 37895).endpoint)
        assertEquals("pixel.local", SavedDevice(alias = "测试机", host = "pixel.local", pairingPort = 37123, connectionPort = null).endpoint)
    }

    @Test
    fun `legacy tcp device keeps its explicit endpoint and mode`() {
        val television = SavedDevice(
            alias = "客厅电视",
            host = "192.168.187.23",
            connectionPort = 5555,
            connectionMode = AdbConnectionMode.LegacyTcp
        )

        assertEquals("192.168.187.23:5555", television.endpoint)
        assertEquals(AdbConnectionMode.LegacyTcp, television.connectionMode)
        assertEquals("TCP 直连", television.connectionMode.shortLabel)
    }

    @Test
    fun `ui state keeps endpoint probe per saved device`() {
        val television = SavedDevice(alias = "客厅电视", host = "192.168.187.23", connectionPort = 5555)
        val state = AdbUiState(
            devices = listOf(television),
            endpointProbes = mapOf(
                television.id to EndpointProbe(
                    reachability = EndpointReachability.Reachable,
                    detail = "TCP 连接已建立",
                    checkedAt = 1_000L,
                    latencyMillis = 24L
                )
            )
        )

        assertEquals(EndpointReachability.Reachable, state.probeFor(television.id).reachability)
        assertEquals(24L, state.probeFor(television.id).latencyMillis)
        assertEquals(EndpointReachability.Unknown, state.probeFor("unknown-device").reachability)
    }

    @Test
    fun `ui state counts only connected sessions`() {
        val first = SavedDevice(alias = "A", host = "192.168.1.10", pairingPort = 40000, connectionPort = 40001)
        val second = SavedDevice(alias = "B", host = "192.168.1.11", pairingPort = 40002, connectionPort = 40003)
        val state = AdbUiState(
            devices = listOf(first, second),
            sessions = mapOf(
                first.id to DeviceSession(DeviceConnectionState.Connected),
                second.id to DeviceSession(DeviceConnectionState.Connecting)
            )
        )

        assertEquals(1, state.connectedCount)
        assertTrue(state.sessionFor(first.id).state.isConnected())
        assertFalse(state.sessionFor(second.id).state.isConnected())
    }

    @Test
    fun `notification pairing code accepts exactly six digits`() {
        assertEquals("914827", PairingCodePolicy.normalise("91 48-27"))
        assertEquals("123456", PairingCodePolicy.normalise("123456789"))
        assertTrue(PairingCodePolicy.isValid("914827"))
        assertFalse(PairingCodePolicy.isValid("91482"))
        assertFalse(PairingCodePolicy.isValid("91482A"))
    }

    @Test
    fun `preconfigured queries do not contain common mutating adb shell actions`() {
        val prohibited = listOf(" rm ", " pm install", " pm uninstall", "settings put", "am force-stop", "reboot")
        ReadOnlyCommand.entries.forEach { query ->
            val normalized = " ${query.command.lowercase()} "
            prohibited.forEach { token -> assertFalse("${query.name} should remain read-only", normalized.contains(token)) }
        }
    }
}
