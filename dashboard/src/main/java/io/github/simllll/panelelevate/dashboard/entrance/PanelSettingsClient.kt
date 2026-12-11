package io.github.simllll.panelelevate.dashboard.entrance

import io.github.simllll.panelelevate.dashboard.json.asObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Reads and writes PanelElevate's own settings (brightness, screen saver, watchdog, MQTT, …)
 * through the panel's local HTTP API (`GET/POST /settings`, `POST /device/reboot`). The service
 * runs in another process than the dashboard, so this is the supported way across. [token] is the
 * API token when `httpApiToken` is set (the dashboard setting `panel_api_token`).
 */
class PanelSettingsClient(private val token: String?, private val baseUrl: String = "http://127.0.0.1:8080") {
    private val http = OkHttpClient.Builder().callTimeout(5, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true }

    private fun request(path: String): Request.Builder =
        Request.Builder().url(baseUrl + path).apply { token?.takeIf { it.isNotBlank() }?.let { header("Authorization", "Bearer $it") } }

    /** All settings, or null when the API is off or unreachable. */
    suspend fun load(): JsonObject? = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(request("/settings").get().build()).execute().use { r ->
                if (!r.isSuccessful) return@use null
                json.parseToJsonElement(r.body?.string().orEmpty()).asObject()?.get("settings").asObject()
            }
        }.getOrNull()
    }

    /** Stores one setting; true if the panel accepted it. */
    suspend fun set(key: String, value: Any): Boolean = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put(key, when (value) {
                is Boolean -> JsonPrimitive(value)
                is Number -> JsonPrimitive(value)
                else -> JsonPrimitive(value.toString())
            })
        }.toString().toRequestBody(JSON)
        runCatching { http.newCall(request("/settings").post(body).build()).execute().use { it.isSuccessful } }.getOrDefault(false)
    }

    /** A plain device command such as `reboot`, `wake` or `sleep`. */
    suspend fun device(command: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { http.newCall(request("/device/$command").post("{}".toRequestBody(JSON)).build()).execute().use { it.isSuccessful } }.getOrDefault(false)
    }

    /** A sensor reading such as `getTemperature`; null when unavailable. */
    suspend fun reading(endpoint: String, field: String): Double? = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(request("/device/$endpoint").get().build()).execute().use { r ->
                if (!r.isSuccessful) return@use null
                (json.parseToJsonElement(r.body?.string().orEmpty()).asObject()?.get(field) as? JsonPrimitive)?.content?.toDoubleOrNull()
            }
        }.getOrNull()
    }

    private companion object {
        val JSON = "application/json".toMediaType()
    }
}
