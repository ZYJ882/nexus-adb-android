package app.nexus.adb

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

private val Context.nexusAdbDataStore by preferencesDataStore(name = "nexus_adb_devices")

class DeviceRepository(private val context: Context) {
    private val appContext = context.applicationContext

    val devices: Flow<List<SavedDevice>> = appContext.nexusAdbDataStore.data
        .catch { error ->
            if (error is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw error
        }
        .map { preferences -> decode(preferences[DEVICES_KEY]) }

    suspend fun upsert(device: SavedDevice) {
        val current = devices.first().toMutableList()
        val index = current.indexOfFirst { it.id == device.id }
        if (index >= 0) current[index] = device else current.add(0, device)
        persist(current)
    }

    suspend fun remove(deviceId: String) {
        persist(devices.first().filterNot { it.id == deviceId })
    }

    private suspend fun persist(devices: List<SavedDevice>) {
        appContext.nexusAdbDataStore.edit { preferences ->
            preferences[DEVICES_KEY] = JSONArray(devices.map(::encode)).toString()
        }
    }

    private fun decode(raw: String?): List<SavedDevice> = runCatching {
        if (raw.isNullOrBlank()) return emptyList()
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val value = array.optJSONObject(index) ?: continue
                val id = value.optString("id")
                val alias = value.optString("alias")
                val host = value.optString("host")
                if (id.isBlank() || alias.isBlank() || host.isBlank()) continue
                val mode = runCatching {
                    AdbConnectionMode.valueOf(value.optString("connectionMode", AdbConnectionMode.WirelessPairing.name))
                }.getOrDefault(AdbConnectionMode.WirelessPairing)
                add(
                    SavedDevice(
                        id = id,
                        alias = alias,
                        host = host,
                        pairingPort = value.optInt("pairingPort", 0),
                        connectionPort = value.optInt("connectionPort", -1).takeIf { it > 0 },
                        connectionMode = mode,
                        createdAt = value.optLong("createdAt", System.currentTimeMillis()),
                        lastConnectedAt = value.optLong("lastConnectedAt", -1).takeIf { it > 0 },
                        lastError = value.optString("lastError").takeIf { it.isNotBlank() },
                        snapshot = value.optJSONObject("snapshot")?.let(::decodeSnapshot)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun encode(device: SavedDevice): JSONObject = JSONObject()
        .put("id", device.id)
        .put("alias", device.alias)
        .put("host", device.host)
        .put("pairingPort", device.pairingPort)
        .put("connectionPort", device.connectionPort ?: -1)
        .put("connectionMode", device.connectionMode.name)
        .put("createdAt", device.createdAt)
        .put("lastConnectedAt", device.lastConnectedAt ?: -1)
        .put("lastError", device.lastError.orEmpty())
        .put("snapshot", device.snapshot?.let(::encodeSnapshot))

    private fun encodeSnapshot(snapshot: DeviceSnapshot): JSONObject = JSONObject()
        .put("manufacturer", snapshot.manufacturer)
        .put("model", snapshot.model)
        .put("sdk", snapshot.sdk)
        .put("abi", snapshot.abi)
        .put("serial", snapshot.serial)
        .put("battery", snapshot.battery)
        .put("network", snapshot.network)
        .put("capturedAt", snapshot.capturedAt)

    private fun decodeSnapshot(value: JSONObject): DeviceSnapshot = DeviceSnapshot(
        manufacturer = value.optString("manufacturer"),
        model = value.optString("model"),
        sdk = value.optString("sdk"),
        abi = value.optString("abi"),
        serial = value.optString("serial"),
        battery = value.optString("battery"),
        network = value.optString("network"),
        capturedAt = value.optLong("capturedAt")
    )

    private companion object {
        val DEVICES_KEY = stringPreferencesKey("saved_devices_json")
    }
}
