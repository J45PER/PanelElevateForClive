package io.github.simllll.panelelevate.dashboard.entrance

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.simllll.panelelevate.dashboard.cards.CardContext
import io.github.simllll.panelelevate.dashboard.cards.entity
import io.github.simllll.panelelevate.dashboard.icons.MdiIcon
import io.github.simllll.panelelevate.dashboard.json.asBoolean
import io.github.simllll.panelelevate.dashboard.json.asInt
import io.github.simllll.panelelevate.dashboard.json.asString
import io.github.simllll.panelelevate.dashboard.json.jsonOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The ids of the settings pages. `hub` is the menu. */
internal object SettingsPages {
    const val HUB = "hub"
    const val DISPLAY = "display"
    const val SOUND = "sound"
    const val DASHBOARD = "dash"
    const val HARDWARE = "hw"
    const val CONNECTION = "conn"
    const val PANEL = "panel"

    /** Pages that need the house PIN once per visit to Settings. */
    val admin = setOf(DASHBOARD, HARDWARE, CONNECTION)
    val order = listOf(DISPLAY, SOUND, DASHBOARD, HARDWARE, CONNECTION, PANEL)

    fun title(page: String) = when (page) {
        DISPLAY -> "Display and sleep"
        SOUND -> "Sound and Clive"
        DASHBOARD -> "Dashboard"
        HARDWARE -> "Hardware"
        CONNECTION -> "Connection"
        PANEL -> "This panel"
        else -> "Settings"
    }

    fun icon(page: String) = when (page) {
        DISPLAY -> "mdi:brightness-6"
        SOUND -> "mdi:speaker"
        DASHBOARD -> "mdi:tablet-dashboard"
        HARDWARE -> "mdi:thermometer"
        CONNECTION -> "mdi:wifi"
        else -> "mdi:cog"
    }
}

/** What the Settings screen needs from the card. */
internal class SettingsEnv(
    val ctx: CardContext,
    val client: PanelSettingsClient,
    val admin: Boolean,
    val name: String,
    val room: String,
    /** Switch/input_boolean entities of Clive (microphone, spoken answers, …): label to entity. */
    val cliveSwitches: List<Pair<String, String>>,
    /** Read-only facts about the native dashboard (URL, dashboard, browser id, …). */
    val dashboardFacts: List<Pair<String, String>>,
    val onTestAudio: (() -> Unit)?,
    val onPair: () -> Unit,
    val onNeedAdmin: (String) -> Unit,
    val onSetup: (() -> Unit)? = null,
)

private sealed interface Item {
    data class Head(val text: String) : Item
    data class Note(val text: String) : Item
    data class Info(val label: String, val value: String, val note: String? = null) : Item
    data class Switch(val key: String, val label: String, val note: String? = null) : Item
    /** [raw255]: the setting is 0..255 (brightness) and shown as percent. [enabled] false greys it out. */
    data class Bar(val key: String, val label: String, val raw255: Boolean, val min: Int, val enabled: Boolean = true) : Item
    data class Step(val key: String, val label: String, val unit: String, val min: Int, val max: Int, val inc: Int) : Item
    data class Action(val label: String, val sub: String, val run: suspend () -> Boolean) : Item
    data class Entity(val entity: String, val label: String) : Item
}

/** Full-screen Settings: a menu of pages, each with PanelElevate's real settings. */
@Composable
internal fun SettingsScreen(env: SettingsEnv, page: String, onPage: (String) -> Unit, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var values by remember { mutableStateOf<JsonObject?>(null) }
    var offline by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        values = env.client.load()
        offline = values == null
    }
    fun put(key: String, v: Any) {
        val p: JsonPrimitive = when (v) { is Boolean -> JsonPrimitive(v); is Number -> JsonPrimitive(v); else -> JsonPrimitive(v.toString()) }
        values = JsonObject((values ?: JsonObject(emptyMap())) + (key to p))
        scope.launch { env.client.set(key, v) }
    }
    val readings = if (page == SettingsPages.HARDWARE) HardwareReadings(env.client) else ""
    fun bool(key: String) = values?.get(key).asBoolean() ?: false
    fun int(key: String) = values?.get(key).asInt() ?: 0

    Column(Modifier.fillMaxSize().background(Color(0xFF121413)).padding(horizontal = 24.dp)) {
        Row(Modifier.fillMaxWidth().height(96.dp).padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (page != SettingsPages.HUB) EKey("‹", Modifier.size(56.dp)) { onPage(SettingsPages.HUB) }
            ET(SettingsPages.title(page), 34, FontWeight.Medium, modifier = Modifier.weight(1f))
            EKey("Close", Modifier.width(104.dp).height(52.dp), onClose)
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (page == SettingsPages.HUB) {
                SettingsPages.order.forEach { p ->
                    HubRow(p, summary(p, values, env), locked = p in SettingsPages.admin && !env.admin) {
                        if (p in SettingsPages.admin && !env.admin) env.onNeedAdmin(p) else onPage(p)
                    }
                }
            } else {
                if (offline && page != SettingsPages.PANEL) Note("The panel's own settings are not reachable. Turn on the HTTP API (httpServer) on this panel.")
                items(page, env, values, readings).forEach { item ->
                    when (item) {
                        is Item.Head -> ET(item.text.uppercase(), 14, color = E.soft, modifier = Modifier.padding(top = 14.dp, start = 6.dp))
                        is Item.Note -> Note(item.text)
                        is Item.Info -> InfoRow(item.label, item.value, item.note)
                        is Item.Switch -> SwitchRow(item.label, item.note, bool(item.key), true) { put(item.key, !bool(item.key)) }
                        is Item.Bar -> {
                            val pct = if (item.raw255) brightnessToPercent(int(item.key)) else int(item.key)
                            BarRow(item.label, pct, item.enabled, item.min) { p -> put(item.key, if (item.raw255) Math.round(p * 255f / 100f) else p) }
                        }
                        is Item.Step -> StepRow(item.label, int(item.key), item.unit) { d -> put(item.key, (int(item.key) + d * item.inc).coerceIn(item.min, item.max)) }
                        is Item.Action -> ActionRow(item, scope)
                        is Item.Entity -> {
                            val on = env.ctx.entity(item.entity)?.state == "on"
                            SwitchRow(item.label, null, on, true) { env.ctx.actions.callService("homeassistant", "toggle", null, jsonOf("entity_id" to item.entity)) }
                        }
                    }
                }
            }
            Box(Modifier.height(24.dp))
        }
    }
}

private fun summary(page: String, v: JsonObject?, env: SettingsEnv): String = when (page) {
    SettingsPages.DISPLAY -> if (v == null) "Brightness, screen saver" else (if (v["automaticBrightness"].asBoolean() == true) "Auto brightness" else "Brightness " + brightnessToPercent(v["brightness"].asInt()) + "%") +
        (if (v["screenSaver"].asBoolean() == true) " · dims after " + (v["screenSaverDelay"].asInt() ?: 0) + " s" else "")
    SettingsPages.SOUND -> "Hey Clive · microphone, answers"
    SettingsPages.DASHBOARD -> "Native dashboard · watchdog"
    SettingsPages.HARDWARE -> "Sensors, buttons, relay"
    SettingsPages.CONNECTION -> if (v == null) "MQTT, HTTP API" else "MQTT " + (if (v["mqttEnabled"].asBoolean() == true) "on" else "off") + " · API " + (if (v["httpServer"].asBoolean() == true) "on" else "off")
    else -> env.name + " · pair or reset"
}

private fun items(page: String, env: SettingsEnv, v: JsonObject?, readings: String): List<Item> {
    val auto = v?.get("automaticBrightness").asBoolean() == true
    val saver = v?.get("screenSaver").asBoolean() == true
    val bell = v?.get("doorbellDetectEnabled").asBoolean() == true
    return when (page) {
        SettingsPages.DISPLAY -> listOf(
            Item.Bar("brightness", "Screen brightness", true, 5, enabled = !auto),
            Item.Switch("automaticBrightness", "Automatic brightness", "Follows the light sensor"),
            Item.Bar("minBrightness", "Lowest automatic brightness", true, 5, enabled = auto),
            Item.Head("Screen saver"),
            Item.Switch("screenSaver", "Dim when idle"),
            Item.Step("screenSaverDelay", "Dim after", "s", 15, 600, 15),
            Item.Bar("screenSaverMinBrightness", "Dimmed brightness", true, 0, enabled = saver),
            Item.Switch("wakeOnProximity", "Wake when someone is near", "Uses the presence sensor"),
        )
        SettingsPages.SOUND -> buildList {
            add(Item.Switch("mediaEnabled", "Media and doorbell sounds"))
            add(Item.Head("Clive"))
            env.cliveSwitches.forEach { (label, entity) -> add(Item.Entity(entity, label)) }
            add(Item.Info("Wake word", "Hey Clive"))
            add(Item.Info("Assistant", "Clive"))
            env.onTestAudio?.let { run -> add(Item.Action("Test microphone and speaker", "Start") { run(); true }) }
        }
        SettingsPages.DASHBOARD -> buildList {
            env.dashboardFacts.forEach { (l, value) -> add(Item.Info(l, value)) }
            add(Item.Head("Keep it running"))
            add(Item.Switch("watchdogEnabled", "Keep the dashboard in front", "Watchdog"))
            add(Item.Step("watchdogInterval", "Check every", "s", 5, 120, 5))
            add(Item.Action("Restart the dashboard", "Now") { env.client.device("restart_app") })
        }
        SettingsPages.HARDWARE -> listOf(
            Item.Head("Sensors"),
            Item.Info("Temperature · humidity · light", readings),
            Item.Switch("wakeOnProximity", "Wake on presence"),
            Item.Head("The four buttons"),
            Item.Info("Button 1", "Live view · Close · Answer · Hang up"),
            Item.Info("Button 2", "Unlock · Lock"),
            Item.Info("Button 3", "Notifications"),
            Item.Info("Button 4", "Clive"),
            Item.Note("Single, double and long presses are also sent to Home Assistant as events."),
            Item.Head("Extras"),
            Item.Switch("bleProxyEnabled", "Bluetooth proxy", "For ESPHome devices nearby"),
            Item.Switch("doorbellDetectEnabled", "Doorbell sound detection", "Listens for the chime"),
            Item.Step("doorbellMinRatio", "Detection ratio", "", 1, 30, 1).takeIf { bell } ?: Item.Note("Turn detection on to tune it."),
        )
        SettingsPages.CONNECTION -> listOf(
            Item.Switch("mqttEnabled", "MQTT", "Home Assistant discovery"),
            Item.Info("Broker", v?.get("mqttBroker").asString() ?: "—"),
            Item.Info("Port", (v?.get("mqttPort").asInt() ?: 1883).toString()),
            Item.Info("User", v?.get("mqttUsername").asString() ?: "—"),
            Item.Info("Device ID", v?.get("mqttDeviceId").asString() ?: "—"),
            Item.Head("HTTP API"),
            Item.Switch("httpServer", "HTTP API", "Port 8080"),
            Item.Info("API token", if (v?.get("httpApiToken").asString().isNullOrEmpty()) "Not set" else "Set", "Hidden"),
            Item.Head("Model"),
            Item.Info("Device model", v?.get("deviceModel").asString() ?: "—"),
            Item.Note("The broker, device ID and model are changed with the API token or over adb, then a restart."),
        )
        else -> listOf(
            Item.Info("Name", env.name),
            Item.Info("Room", env.room),
            Item.Info("Model", "Shelly Wall Display XL"),
            Item.Note("Linked and managed in the Clive Admin app."),
            Item.Action("Pair or reset", "Asks for the house PIN") { env.onPair(); true },
            Item.Action("Run setup again", "Walks through the checks") { env.onSetup?.invoke(); true },
            Item.Action("Restart the panel", "Reboots") { env.client.device("reboot") },
        )
    }
}

// ------------------------------------------------------------------ rows

@Composable
private fun HubRow(page: String, summary: String, locked: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(22.dp)).background(E.card).clickable(onClick = onClick).padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        MdiIcon(SettingsPages.icon(page), E.brass, size = 38.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ET(SettingsPages.title(page), 22, FontWeight.Medium)
                if (locked) ET("PIN", 12, color = E.brass)
            }
            ET(summary, 15, color = E.soft, maxLines = 1)
        }
        MdiIcon("mdi:chevron-right", E.soft, size = 26.dp)
    }
}

@Composable
private fun Note(text: String) = ET(text, 15, color = E.soft, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))

@Composable
private fun InfoRow(label: String, value: String, note: String?) {
    Row(Modifier.fillMaxWidth().heightMin().clip(RoundedCornerShape(16.dp)).background(E.card).padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            ET(label, 18)
            if (note != null) ET(note, 13, color = E.soft)
        }
        ET(value, 16, color = E.soft, textAlign = TextAlign.End, modifier = Modifier.padding(start = 14.dp))
    }
}

@Composable
private fun SwitchRow(label: String, note: String?, on: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightMin().clip(RoundedCornerShape(16.dp)).background(E.card).clickable(enabled = enabled, onClick = onToggle).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            ET(label, 18)
            if (note != null) ET(note, 13, color = E.soft)
        }
        Box(Modifier.size(width = 56.dp, height = 32.dp).clip(RoundedCornerShape(16.dp)).background(if (on) E.green else E.key), contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.padding(3.dp).size(26.dp).clip(CircleShape).background(Color.White))
        }
    }
}

/** Church Drive BarSlider: label left, value right, white handle, steps of 5 %. */
@Composable
private fun BarRow(label: String, percent: Int, enabled: Boolean, min: Int, onSet: (Int) -> Unit) {
    var drag by remember { mutableStateOf<Int?>(null) }
    val shown = drag ?: percent
    Box(
        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(16.dp)).background(E.card)
            .pointerInput(enabled) { if (enabled) detectTapGestures { o -> onSet(snapPercent(o.x / size.width, min)) } }
            .pointerInput(enabled) {
                if (enabled) detectHorizontalDragGestures(
                    onDragStart = { o -> drag = snapPercent(o.x / size.width, min) },
                    onHorizontalDrag = { c, _ -> drag = snapPercent(c.position.x / size.width, min) },
                    onDragEnd = { drag?.let(onSet); drag = null },
                    onDragCancel = { drag = null },
                )
            },
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(shown / 100f).background(E.brass.copy(alpha = if (enabled) .5f else .15f)))
        if (enabled) Box(Modifier.fillMaxWidth(shown / 100f).fillMaxHeight(), contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.width(5.dp).height(36.dp).clip(RoundedCornerShape(3.dp)).background(Color.White))
        }
        Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            ET(label, 18, color = if (enabled) E.text else E.soft, modifier = Modifier.weight(1f), maxLines = 1)
            ET(if (shown == 0 && min == 0) "Off" else "$shown%", 18, color = if (enabled) E.text else E.soft)
        }
    }
}

@Composable
private fun StepRow(label: String, value: Int, unit: String, onStep: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().heightMin().clip(RoundedCornerShape(16.dp)).background(E.card).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        ET(label, 18, modifier = Modifier.weight(1f))
        EKey("−", Modifier.size(48.dp)) { onStep(-1) }
        ET((if (unit.isEmpty()) "$value" else "$value $unit"), 18, textAlign = TextAlign.Center, modifier = Modifier.width(92.dp))
        EKey("+", Modifier.size(48.dp)) { onStep(1) }
    }
}

@Composable
private fun ActionRow(item: Item.Action, scope: kotlinx.coroutines.CoroutineScope) {
    var result by remember { mutableStateOf<String?>(null) }
    Row(
        Modifier.fillMaxWidth().heightMin().clip(RoundedCornerShape(16.dp)).background(E.card).clickable {
            scope.launch {
                val ok = item.run()
                result = if (ok) "Done" else "Failed"
                delay(1_800)
                result = null
            }
        }.padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ET(item.label, 18, color = E.brass, modifier = Modifier.weight(1f))
        ET(result ?: item.sub, 15, color = if (result == "Failed") E.red else E.soft)
    }
}

private fun Modifier.heightMin(): Modifier = this.then(Modifier.height(64.dp))

/** Live sensor readings for the Hardware page; polls the local API every 10 s. */
@Composable
internal fun HardwareReadings(client: PanelSettingsClient): String {
    var text by remember { mutableStateOf("—") }
    LaunchedEffect(Unit) {
        while (true) {
            val t = client.reading("getTemperature", "temperature")
            val h = client.reading("getHumidity", "humidity")
            val l = client.reading("getLux", "lux")
            text = listOfNotNull(t?.let { "%.1f°".format(it) }, h?.let { "${Math.round(it)}%" }, l?.let { "${Math.round(it)} lx" }).joinToString(" · ").ifEmpty { "—" }
            delay(10_000)
        }
    }
    return text
}
