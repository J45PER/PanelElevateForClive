package io.github.simllll.panelelevate.dashboard.entrance

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.github.simllll.panelelevate.dashboard.DashboardSettings
import io.github.simllll.panelelevate.dashboard.camera.CameraPicture
import io.github.simllll.panelelevate.dashboard.cards.CardContext
import io.github.simllll.panelelevate.dashboard.cards.CardRenderer
import io.github.simllll.panelelevate.dashboard.cards.entity
import io.github.simllll.panelelevate.dashboard.cards.now
import io.github.simllll.panelelevate.dashboard.icons.MdiIcon
import io.github.simllll.panelelevate.dashboard.json.asObject
import io.github.simllll.panelelevate.dashboard.json.asString
import io.github.simllll.panelelevate.dashboard.json.array
import io.github.simllll.panelelevate.dashboard.json.int
import io.github.simllll.panelelevate.dashboard.json.jsonOf
import io.github.simllll.panelelevate.dashboard.json.obj
import io.github.simllll.panelelevate.dashboard.json.string
import io.github.simllll.panelelevate.dashboard.popup.ButtonFeedbackContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class LightCfg(val entity: String, val name: String?, val motion: String?)
private data class TodoCfg(val entity: String, val name: String?, val color: Color)

/**
 * `custom:church-entrance-card`: the Entrance Wall Display XL (800x1280, portrait) as one native
 * screen. It draws full screen in the floating layer (like `custom:fab-card`), so the view that
 * holds it needs no layout of its own.
 *
 * Config (all entities optional, a missing one hides its part):
 * ```
 * type: custom:church-entrance-card
 * alarm: alarm_control_panel.church_drive_alarm
 * camera: camera.front_door_live_view
 * driveway_camera: camera.driveway_live_view
 * ding: binary_sensor.front_door_ding        # on while the doorbell rings
 * door_contact: binary_sensor.front_door     # on = open
 * lock_entity: lock.front_door               # when set, the unlock state follows it
 * weather: weather.forecast_home
 * lights: [{entity: light.entrance, name: Entrance}]
 * todos: [{entity: todo.cleaning, name: Cleaning, color: "#5991F2"}]
 * pin_entity: input_text.house_pin           # compared on the panel, never sent anywhere
 * unlock_action / lock_action / clive_action / notifications_action: <any Lovelace action>
 * answer_action / hangup_action: <any Lovelace action>   # two-way audio, e.g. a go2rtc script
 * ```
 * The four hardware keys (single press) trigger the four footer buttons.
 */
class EntranceCard(private val config: JsonObject) : CardRenderer {
    private val alarm = config.string("alarm")
    private val camera = config.string("camera")
    private val drivewayCamera = config.string("driveway_camera")
    private val ding = config.string("ding")
    private val doorContact = config.string("door_contact")
    private val lockEntity = config.string("lock_entity")
    private val weather = config.string("weather")
    private val pinHashEntity = config.string("pin_hash_entity")
    private val satellite = config.string("clive")
    private val agent = config.string("clive_agent")
    private val pills = config.array("clive_pills")?.mapNotNull { it.asObject() }?.let { parsePills(it) }?.takeIf { it.isNotEmpty() } ?: DEFAULT_PILLS
    private val cliveSwitches = config.array("clive_switches")?.mapNotNull { it.asObject() }
        ?.mapNotNull { o -> o.string("entity")?.let { e -> (o.string("name") ?: e.substringAfter('.')) to e } } ?: emptyList()
    /** The night mode switch (an input_boolean). `dnd_entity` is the old name and still works. */
    private val nightEntity = config.string("night_entity") ?: config.string("dnd_entity")
    private val nightMax = config.int("night_max_brightness") ?: 30
    private val drivewayMotion = config.string("driveway_motion")
    private val panelName = config.string("name") ?: "Entrance panel"
    private val roomName = config.string("room") ?: "Entrance"
    private val pairingCodeEntity = config.string("pairing_code_entity")
    private val alarmCodeLength = config.int("alarm_code_length") ?: 4
    private val lights = config.array("lights")?.mapNotNull { it.asObject() ?: it.asString()?.let { s -> jsonOf("entity" to s) } }
        ?.mapNotNull { o -> o.string("entity")?.let { LightCfg(it, o.string("name"), o.string("motion")) } } ?: emptyList()
    private val todos = config.array("todos")?.mapNotNull { it.asObject() }
        ?.mapNotNull { o -> o.string("entity")?.let { TodoCfg(it, o.string("name"), parseColor(o.string("color")) ?: E.brass) } } ?: emptyList()
    private val unlockAfterMs = (config.int("relock_seconds") ?: 30) * 1000L

    @Composable
    override fun isVisible(ctx: CardContext): Boolean = false

    @Composable
    override fun Content(ctx: CardContext, modifier: Modifier) {}

    @Composable
    override fun Effects(ctx: CardContext) {
        ctx.popups.Floating { Screen(ctx) }
    }

    // ---------------------------------------------------------------- screen

    private enum class Sheet { NONE, ALARM, NOTIFICATIONS, SETTINGS, CLIVE, PAIR, SETUP }

    /** Why the house PIN keypad is open. */
    private enum class PinFor { DOOR, ADMIN, PAIR }

    @Composable
    private fun Screen(ctx: CardContext) {
        val alarmState = ctx.entity(alarm)?.state
        val dingState = ctx.entity(ding)?.state
        val doorOpen = ctx.entity(doorContact)?.state == "on"
        val lockState = ctx.entity(lockEntity)?.state

        val night = ctx.entity(nightEntity)?.state == "on"
        val drivewayOn = ctx.entity(drivewayMotion)?.state == "on"
        val context = LocalContext.current
        // First start: the setup flow opens by itself, once (finished or skipped, it is remembered).
        var sheet by remember { mutableStateOf(if (needsSetup(DashboardSettings(context).prefs.getBoolean(KEY_SETUP_DONE, false))) Sheet.SETUP else Sheet.NONE) }
        var pinFor by remember { mutableStateOf<PinFor?>(null) }
        var settingsPage by remember { mutableStateOf(SettingsPages.HUB) }
        var adminOk by remember { mutableStateOf(false) }
        var pendingPage by remember { mutableStateOf<String?>(null) }
        var micOn by remember { mutableStateOf(false) }
        var spkOn by remember { mutableStateOf(false) }
        val settingsClient = remember { PanelSettingsClient(DashboardSettings(context).prefs.getString(DashboardSettings.KEY_PANEL_API_TOKEN, null)) }
        LaunchedEffect(sheet) {
            if (sheet != Sheet.SETTINGS) { adminOk = false; settingsPage = SettingsPages.HUB }
        }
        var expanded by remember { mutableStateOf(false) }
        var onCall by remember { mutableStateOf(false) }
        var localUnlockedAt by remember { mutableStateOf(0L) }
        val unlocked = if (lockEntity != null) lockState == "unlocked" else localUnlockedAt > 0L
        val ringing = isRinging(dingState, onCall)
        val hot = alarmHot(alarmState)

        // Minimise every overlay when the alarm turns hot or the doorbell starts to ring.
        var wasHot by remember { mutableStateOf(false) }
        var wasRinging by remember { mutableStateOf(false) }
        LaunchedEffect(hot, ringing) {
            if (shouldCloseSheets(wasHot, hot, wasRinging, ringing)) { sheet = Sheet.NONE; pinFor = null }
            if (wasRinging && !ringing && !onCall) expanded = false
            wasHot = hot
            wasRinging = ringing
        }

        // The unlock relocks by itself when the panel opened it (no lock entity to follow).
        LaunchedEffect(localUnlockedAt) {
            if (localUnlockedAt > 0L && lockEntity == null) {
                delay(unlockAfterMs)
                localUnlockedAt = 0L
            }
        }

        val footer = footerActions(FooterState(ringing, onCall, expanded, unlocked))
        val doAction: (FooterAction) -> Unit = { a ->
            when (a) {
                FooterAction.LIVE_VIEW -> { sheet = Sheet.NONE; pinFor = null; expanded = true }
                FooterAction.CLOSE_VIEW -> { expanded = false; micOn = false; spkOn = false }
                FooterAction.ANSWER -> { onCall = true; expanded = true; micOn = true; spkOn = true; config.obj("answer_action")?.let { ctx.actions.perform(it, config) } }
                FooterAction.HANG_UP -> { onCall = false; expanded = false; micOn = false; spkOn = false; config.obj("hangup_action")?.let { ctx.actions.perform(it, config) } }
                FooterAction.UNLOCK -> if (!hot) {
                    if (config.obj("unlock_action") == null && lockEntity == null) ctx.popups.toast("No door lock is set up for this panel")
                    else if (pinHashEntity == null) unlockNow(ctx) { localUnlockedAt = System.currentTimeMillis() } else pinFor = PinFor.DOOR
                }
                FooterAction.LOCK -> { config.obj("lock_action")?.let { ctx.actions.perform(it, config) }; localUnlockedAt = 0L }
                FooterAction.NOTIFICATIONS -> if (!hot) sheet = if (sheet == Sheet.NOTIFICATIONS) Sheet.NONE else Sheet.NOTIFICATIONS
                FooterAction.CLIVE -> if (!hot) sheet = if (sheet == Sheet.CLIVE) Sheet.NONE else Sheet.CLIVE
            }
        }
        val latestDo by rememberUpdatedState(doAction)
        val latestFooter by rememberUpdatedState(footer)
        HardwareKeys { n -> latestFooter.getOrNull(n - 1)?.let { latestDo(it) } }

        Box(Modifier.fillMaxSize().background(E.ground)) {
            Column(Modifier.fillMaxSize().alpha(if (night) 0.6f else 1f)) {
                Header(ctx, alarmState, doorOpen, unlocked, night) { if (!hot) sheet = Sheet.SETTINGS }
                Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    AlarmCard(ctx, alarmState) { if (!hot) sheet = Sheet.ALARM }
                    Security(
                        ctx, expanded, ringing, onCall, doorOpen, unlocked, Modifier.weight(1f), micOn, spkOn,
                        onMic = { micOn = !micOn; config.obj("mic_action")?.let { ctx.actions.perform(it, config) } },
                        onSpk = { spkOn = !spkOn; config.obj("speaker_action")?.let { ctx.actions.perform(it, config) } },
                    )
                    if (!expanded && lights.isNotEmpty()) Lights(ctx, night)
                    if (!expanded && !night && todos.isNotEmpty()) Todos(ctx)
                }
                Footer(footer, ringing, doAction)
            }
            if (!hot) {
                if (sheet == Sheet.CLIVE) Box(Modifier.fillMaxSize().padding(bottom = FOOTER_H)) {
                    CliveSheet(
                        CliveEnv(
                            ctx, satellite, agent, pills, weather, alarmState, doorOpen, unlocked, notificationItems(alarmState, doorOpen, unlocked, drivewayOn, night).size,
                            onOpen = { config.obj("clive_action")?.let { ctx.actions.perform(it, config) } },
                        ),
                        onClose = { sheet = Sheet.NONE },
                    )
                }
                if (sheet == Sheet.SETUP) Box(Modifier.fillMaxSize()) {
                    val pairCode = ctx.entity(pairingCodeEntity)?.state?.takeIf { it != "unknown" && it != "unavailable" }
                    SetupScreen(
                        SetupEnv(
                            panelName, roomName,
                            SetupCaps(canPair = pairingCodeEntity != null || satellite != null, checksPin = pinHashEntity != null, canTestAudio = config.obj("test_audio_action") != null),
                            pairCode, ctx.entity(satellite)?.friendlyName,
                            PinHash.isSet(ctx.entity(pinHashEntity)?.state),
                            onTestAudio = config.obj("test_audio_action")?.let { a -> { ctx.actions.perform(a, config) } },
                            onFinish = { DashboardSettings(context).prefs.edit().putBoolean(KEY_SETUP_DONE, true).apply(); sheet = Sheet.NONE },
                        ),
                    )
                }
                if (sheet == Sheet.SETTINGS) Box(Modifier.fillMaxSize().padding(bottom = FOOTER_H)) {
                    SettingsScreen(
                        SettingsEnv(
                            ctx, settingsClient, adminOk, panelName, roomName, cliveSwitches, dashboardFacts(context),
                            onTestAudio = config.obj("test_audio_action")?.let { a -> { ctx.actions.perform(a, config) } },
                            onPair = { pinFor = PinFor.PAIR },
                            onSetup = { sheet = Sheet.SETUP },
                            onNeedAdmin = { p -> pendingPage = p; pinFor = PinFor.ADMIN },
                        ),
                        page = settingsPage, onPage = { settingsPage = it }, onClose = { sheet = Sheet.NONE },
                    )
                }
                if (sheet == Sheet.ALARM || sheet == Sheet.NOTIFICATIONS || sheet == Sheet.PAIR || pinFor != null) {
                    Box(Modifier.fillMaxSize().background(E.scrim).clickable { sheet = if (sheet == Sheet.SETTINGS) sheet else Sheet.NONE; pinFor = null })
                    Box(Modifier.fillMaxSize().padding(bottom = FOOTER_H), contentAlignment = Alignment.BottomCenter) {
                        val pf = pinFor
                        when {
                            pf != null -> PinSheet(
                                ctx, when (pf) { PinFor.DOOR -> "Unlock front door"; PinFor.ADMIN -> "Administrator settings"; PinFor.PAIR -> "Pair or reset this panel" },
                                onClose = { pinFor = null },
                            ) {
                                pinFor = null
                                when (pf) {
                                    PinFor.DOOR -> unlockNow(ctx) { localUnlockedAt = System.currentTimeMillis() }
                                    PinFor.ADMIN -> { adminOk = true; pendingPage?.let { settingsPage = it }; pendingPage = null }
                                    PinFor.PAIR -> sheet = Sheet.PAIR
                                }
                            }
                            sheet == Sheet.ALARM -> AlarmSheet(ctx, alarmState, onClose = { sheet = Sheet.NONE })
                            sheet == Sheet.NOTIFICATIONS -> NotificationsSheet(ctx, notificationItems(alarmState, doorOpen, unlocked, drivewayOn, night), night, onClose = { sheet = Sheet.NONE })
                            sheet == Sheet.PAIR -> PairSheet(ctx, onClose = { sheet = Sheet.SETTINGS })
                        }
                    }
                }
            }
        }
    }

    /** Read-only facts of the native dashboard shown on the Dashboard page. */
    private fun dashboardFacts(context: Context): List<Pair<String, String>> {
        val d = DashboardSettings(context)
        return listOf(
            "Dashboard" to (d.dashboard ?: "Default"),
            "Home Assistant" to (d.url ?: "Not set"),
            "Browser ID" to (d.browserId ?: "Off"),
            "Return to the first view" to (if (d.returnHomeAfterS > 0) "after ${d.returnHomeAfterS} s" else "Off"),
            "Guest lock" to (d.guestLock.entity ?: "Off"),
        )
    }

    private fun unlockNow(ctx: CardContext, markUnlocked: () -> Unit) {
        config.obj("unlock_action")?.let { ctx.actions.perform(it, config) }
        markUnlocked()
    }

    /** The four hardware keys (single press) arrive as the existing button feedback broadcast. */
    @Composable
    private fun HardwareKeys(onKey: (Int) -> Unit) {
        val context = LocalContext.current
        val latest by rememberUpdatedState(onKey)
        DisposableEffect(context) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) {
                    if (intent?.getStringExtra(ButtonFeedbackContract.EXTRA_EVENT) != "single") return
                    val b = intent.getIntExtra(ButtonFeedbackContract.EXTRA_BUTTON, 0)
                    if (b in 1..4) latest(b)
                }
            }
            ContextCompat.registerReceiver(context, receiver, IntentFilter(ButtonFeedbackContract.ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
            onDispose { runCatching { context.unregisterReceiver(receiver) } }
        }
    }

    // ---------------------------------------------------------------- header

    @Composable
    private fun Header(ctx: CardContext, alarmState: String?, doorOpen: Boolean, unlocked: Boolean, night: Boolean, onSettings: () -> Unit) {
        val now = ctx.now()
        val w = ctx.entity(weather)
        val temp = w?.attrDouble("temperature")?.let { Math.round(it).toString() + "°" }
        Column(Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 28.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                T(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now)), 84, FontWeight.Light)
                Box(Modifier.weight(1f))
                if (nightEntity != null) RoundBtn(if (night) "mdi:weather-night" else "mdi:weather-night-partly-cloudy", night) { ctx.actions.callService("homeassistant", "toggle", null, jsonOf("entity_id" to nightEntity)) }
                Box(Modifier.width(10.dp))
                RoundBtn("mdi:tune-vertical", false, onSettings)
                Box(Modifier.width(18.dp))
                if (temp != null) T(temp + (w.state.let { " · " + it.replace('-', ' ').replaceFirstChar { c -> c.uppercase() } }), 22, color = E.soft)
            }
            T(SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(Date(now)), 22, color = E.soft)
            T(houseHeadline(alarmState, doorOpen, unlocked) + if (night) " · Night mode" else "", 20, color = E.brass, modifier = Modifier.padding(top = 4.dp))
        }
    }

    // ---------------------------------------------------------------- alarm

    @Composable
    private fun AlarmCard(ctx: CardContext, state: String?, onTap: () -> Unit) {
        if (alarm == null) return
        val label = alarmLabel(state)
        val tint = when {
            alarmHot(state) || state == "arming" -> E.red
            state == "disarmed" -> E.soft
            else -> E.green
        }
        Row(
            Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(22.dp)).background(E.card).clickable(onClick = onTap).padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            MdiIcon(if (state == "disarmed") "mdi:shield-off-outline" else "mdi:shield-home", tint, size = 40.dp)
            Column(Modifier.weight(1f)) {
                T("Alarm", 18, color = E.soft)
                T(label, 28, FontWeight.Medium, tint)
            }
            MdiIcon("mdi:chevron-right", E.soft, size = 28.dp)
        }
    }

    @Composable
    private fun AlarmSheet(ctx: CardContext, state: String?, onClose: () -> Unit) {
        var pending by remember { mutableStateOf<String?>(null) }
        val pin = remember { PinEntry(alarmCodeLength) }
        var dots by remember { mutableStateOf(0) }
        SheetFrame("Alarm · " + alarmLabel(state), onClose) {
            if (pending == null) {
                val modes = if (state == "disarmed") listOf("Home", "Away", "Night") else listOf("Disarm")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    modes.forEach { m ->
                        Key(m, Modifier.weight(1f).height(72.dp)) {
                            if (m == "Disarm") { pending = m } else {
                                alarm?.let { ctx.actions.callService("alarm_control_panel", alarmService(m), null, jsonOf("entity_id" to it)) }
                                onClose()
                            }
                        }
                    }
                }
            } else {
                Keypad(dots, null, alarmCodeLength) { k ->
                    if (k == '<') { pin.backspace(); dots = pin.digits.length; return@Keypad }
                    val full = pin.press(k)
                    dots = pin.digits.length
                    if (full != null) {
                        alarm?.let { ctx.actions.callService("alarm_control_panel", alarmService(pending ?: "Disarm"), jsonOf("code" to full), jsonOf("entity_id" to it)) }
                        pin.clear(); onClose()
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- security

    @Composable
    private fun Security(
        ctx: CardContext, expanded: Boolean, ringing: Boolean, onCall: Boolean, doorOpen: Boolean, unlocked: Boolean, modifier: Modifier,
        micOn: Boolean, spkOn: Boolean, onMic: () -> Unit, onSpk: () -> Unit,
    ) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (camera != null) {
                Box(Modifier.fillMaxWidth().then(if (expanded) Modifier.weight(1f) else Modifier.height(200.dp)).clip(RoundedCornerShape(22.dp)).background(E.card)) {
                    CameraPicture(ctx, camera, Modifier.fillMaxSize(), live = expanded || ringing, fillHeight = true)
                    if (ringing || onCall) {
                        Box(Modifier.align(Alignment.TopStart).padding(16.dp).clip(RoundedCornerShape(12.dp)).background(E.scrim).padding(horizontal = 14.dp, vertical = 8.dp)) {
                            T(if (onCall) "On call · front door" else "Someone is at the front door", 18, color = E.text)
                        }
                    }
                    if (expanded || ringing || onCall) Row(Modifier.align(Alignment.BottomEnd).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        RoundBtn(if (micOn) "mdi:microphone" else "mdi:microphone-off", micOn, onMic)
                        RoundBtn(if (spkOn) "mdi:volume-high" else "mdi:volume-off", spkOn, onSpk)
                    }
                }
            }
            if (!expanded) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                StatusTile("mdi:door", "Front door", doorLabel(doorOpen.takeIf { doorContact != null }, unlocked), if (doorOpen || unlocked) E.lights else E.soft, Modifier.weight(1f))
                if (drivewayCamera != null) StatusTile("mdi:car", "Driveway", if (ctx.entity(config.string("driveway_motion"))?.state == "on") "Motion" else "Clear", E.soft, Modifier.weight(1f))
            }
        }
    }

    // ---------------------------------------------------------------- lights and tasks

    @Composable
    private fun Lights(ctx: CardContext, night: Boolean) {
        // What the house says about each light's presence sensors (the church_drive integration), asked every few seconds; without it the configured motion sensor is used.
        var presence by remember { mutableStateOf<Map<String, Presence>>(emptyMap()) }
        LaunchedEffect(Unit) {
            while (true) {
                val answer = runCatching { ctx.hass.command(jsonOf("type" to "church_drive/presence")) }.getOrNull()
                parsePresence(answer, System.currentTimeMillis())?.let { presence = it }
                delay(if (presence.values.any { it.present || it.offIn != null }) 1000L else 3000L)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            lights.forEach { l -> LightCard(ctx, l, night, presence[l.entity]) }
        }
    }

    /**
     * One light, as on the main app's collapsed cards: the brightness bar (steps of 5 %) with a power button, a presence pill that drains while the light counts
     * down to off. Night mode caps the brightness.
     */
    @Composable
    private fun LightCard(ctx: CardContext, l: LightCfg, night: Boolean, answer: Presence?) {
        val e = ctx.entity(l.entity)
        val on = e?.state == "on"
        val pct = if (on) brightnessToPercent(e?.attrDouble("brightness")?.toInt()) else 0
        val now = ctx.now()
        // The sensors that look after the light, followed live: their state is pushed at once, the house's answer only when asked.
        val sensorIds = answer?.sensors?.takeIf { it.isNotEmpty() } ?: listOfNotNull(l.motion)
        val sensorOn = sensorIds.takeIf { it.isNotEmpty() }?.let { ids -> ids.any { ctx.entity(it)?.state == "on" } }
        var was by remember { mutableStateOf<Boolean?>(null) }
        var clearedAt by remember { mutableStateOf<Long?>(null) }
        if (sensorOn != was) {
            if (was == true && sensorOn == false) clearedAt = now else if (sensorOn == true) clearedAt = null
            was = sensorOn
        }
        val base = answer ?: sensorOn?.let { Presence(present = it, offIn = null, delay = 0, receivedAt = now, motion = true, sensors = sensorIds) }
        val presence = withLive(base, sensorOn, clearedAt, now)
        val remaining = presence?.remaining(now)
        val tint = if (on) E.lights else E.soft
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(E.card).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) {
                    BarSlider(l.name ?: e?.friendlyName ?: l.entity, pct, on, E.lights,
                        onTap = {},
                        onSet = { p -> ctx.actions.callService("light", "turn_on", jsonOf("brightness_pct" to nightCap(p, night, nightMax)), jsonOf("entity_id" to l.entity)) })
                }
                Box(
                    Modifier.size(72.dp).clip(CircleShape).background(if (on) E.lights.copy(alpha = .22f) else E.key).clickable {
                        if (!on && night) ctx.actions.callService("light", "turn_on", jsonOf("brightness_pct" to nightMax), jsonOf("entity_id" to l.entity))
                        else ctx.actions.callService("light", "toggle", null, jsonOf("entity_id" to l.entity))
                    },
                    contentAlignment = Alignment.Center,
                ) { MdiIcon("mdi:power", tint, size = 28.dp) }
            }
            if (presence != null) PresencePill(presenceFraction(presence, remaining), presenceLine(presence, remaining), tint, Modifier.height(44.dp))
        }
    }

    @Composable
    private fun Todos(ctx: CardContext) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            todos.forEach { t ->
                val n = ctx.entity(t.entity)?.state?.toIntOrNull() ?: 0
                Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(E.card).padding(16.dp)) {
                    T(t.name ?: t.entity.substringAfter('.'), 16, color = E.soft, maxLines = 1)
                    T(if (n == 0) "Nothing due" else "$n to do", 22, FontWeight.Medium, if (n == 0) E.soft else t.color)
                }
            }
        }
    }

    // ---------------------------------------------------------------- pin, notifications

    @Composable
    private fun PinSheet(ctx: CardContext, title: String, onClose: () -> Unit, onOk: () -> Unit) {
        val stored = ctx.entity(pinHashEntity)?.state
        val isSet = PinHash.isSet(stored)
        val pin = remember { PinEntry(PinHash.PIN_LENGTH) }
        val throttle = remember { PinThrottle() }
        val scope = rememberCoroutineScope()
        var dots by remember { mutableStateOf(0) }
        var hint by remember { mutableStateOf<String?>(null) }
        var checking by remember { mutableStateOf(false) }
        LaunchedEffect(dots, hint) { delay(20_000); onClose() }
        SheetFrame(title, onClose) {
            if (!isSet) ET("No house PIN is set. Set one in the Clive Admin app.", 20, color = E.soft)
            else Keypad(dots, hint ?: if (checking) "Checking…" else null, PinHash.PIN_LENGTH) { k ->
                if (checking) return@Keypad
                val locked = throttle.lockedFor(System.currentTimeMillis())
                if (locked > 0) { hint = "Too many tries. Wait ${(locked + 999) / 1000} s."; return@Keypad }
                hint = null
                if (k == '<') { pin.backspace(); dots = pin.digits.length; return@Keypad }
                val full = pin.press(k)
                dots = pin.digits.length
                if (full != null) {
                    checking = true
                    scope.launch {
                        val ok = withContext(Dispatchers.Default) { PinHash.verify(full, stored) }
                        throttle.record(ok, System.currentTimeMillis())
                        checking = false
                        pin.clear(); dots = 0
                        if (ok) onOk() else hint = if (throttle.lockedFor(System.currentTimeMillis()) > 0) "Too many tries. Wait a minute." else "Wrong PIN. Try again."
                    }
                }
            }
        }
    }

    @Composable
    private fun PairSheet(ctx: CardContext, onClose: () -> Unit) {
        val code = ctx.entity(pairingCodeEntity)?.state?.takeIf { it != "unknown" && it != "unavailable" }
        val sat = ctx.entity(satellite)
        SheetFrame("Pair or reset", onClose) {
            ET("Only an administrator can pair a panel.", 18, color = E.soft)
            ET("Open the Clive Admin app, choose Add panel, then enter this code.", 20)
            ET(code?.chunked(3)?.joinToString(" ") ?: "No code yet", 56, FontWeight.Light, E.brass, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            ET(if (sat == null) "Not paired" else "Paired as ${sat.friendlyName}", 18, color = E.soft)
            config.obj("reset_action")?.let { a -> Key("Reset this panel", Modifier.fillMaxWidth().height(64.dp)) { ctx.actions.perform(a, config); onClose() } }
        }
    }

    @Composable
    private fun RoundBtn(icon: String, active: Boolean, onClick: () -> Unit) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(if (active) E.brass.copy(alpha = .35f) else E.key).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            MdiIcon(icon, if (active) E.brass else E.text, size = 26.dp)
        }
    }

    @Composable
    private fun NotificationsSheet(ctx: CardContext, items: List<String>, night: Boolean, onClose: () -> Unit) {
        SheetFrame("Notifications", onClose) {
            if (night) T("Night mode: only urgent things show.", 16, color = E.soft)
            if (items.isEmpty()) T("Nothing needs you", 22, color = E.soft)
            items.forEach { T(it, 22, modifier = Modifier.padding(vertical = 8.dp)) }
            config.obj("notifications_action")?.let { a -> Key("Open all", Modifier.fillMaxWidth().height(64.dp)) { onClose(); ctx.actions.perform(a, config) } }
        }
    }

    // ---------------------------------------------------------------- building blocks

    @Composable
    private fun Footer(actions: List<FooterAction>, ringing: Boolean, onAction: (FooterAction) -> Unit) {
        Row(Modifier.fillMaxWidth().height(FOOTER_H).padding(horizontal = 24.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            actions.forEach { a ->
                val (icon, label, tint) = footerLook(a)
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(if (a == FooterAction.ANSWER) E.green.copy(alpha = .22f) else E.key)
                        .clickable { onAction(a) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    MdiIcon(icon, tint, size = 30.dp)
                    T(label, 15, color = E.text, textAlign = TextAlign.Center)
                }
            }
        }
    }

    private fun footerLook(a: FooterAction): Triple<String, String, Color> = when (a) {
        FooterAction.LIVE_VIEW -> Triple("mdi:video", "Live view", E.text)
        FooterAction.ANSWER -> Triple("mdi:phone", "Answer", E.green)
        FooterAction.CLOSE_VIEW -> Triple("mdi:close", "Close", E.red)
        FooterAction.HANG_UP -> Triple("mdi:phone-hangup", "Hang up", E.red)
        FooterAction.UNLOCK -> Triple("mdi:lock-open-variant", "Unlock", E.text)
        FooterAction.LOCK -> Triple("mdi:lock", "Lock", E.brass)
        FooterAction.NOTIFICATIONS -> Triple("mdi:chat-processing", "Notifications", E.text)
        FooterAction.CLIVE -> Triple("mdi:microphone", "Clive", E.text)
    }

    @Composable
    private fun StatusTile(icon: String, title: String, value: String, tint: Color, modifier: Modifier) {
        Row(modifier.height(80.dp).clip(RoundedCornerShape(18.dp)).background(E.card).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            MdiIcon(icon, tint, size = 32.dp)
            Column { T(title, 15, color = E.soft); T(value, 22, FontWeight.Medium, tint) }
        }
    }

    /** Church Drive BarSlider: label left, value right, white handle, steps of 5 %. */
    @Composable
    private fun BarSlider(label: String, percent: Int, on: Boolean, color: Color, onTap: () -> Unit, onSet: (Int) -> Unit) {
        var drag by remember { mutableStateOf<Int?>(null) }
        val shown = drag ?: percent
        Box(
            Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(18.dp)).background(E.key)
                .pointerInput(Unit) { detectTapGestures { onTap() } }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> drag = snapPercent(o.x / size.width) },
                        onHorizontalDrag = { c, _ -> drag = snapPercent(c.position.x / size.width) },
                        onDragEnd = { drag?.let(onSet); drag = null },
                        onDragCancel = { drag = null },
                    )
                },
        ) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(shown / 100f).background(color.copy(alpha = if (on || drag != null) .55f else 0f)))
            if (on || drag != null) Box(Modifier.align(Alignment.CenterStart).padding(start = 0.dp).fillMaxWidth(shown / 100f), contentAlignment = Alignment.CenterEnd) {
                Box(Modifier.width(5.dp).height(40.dp).clip(RoundedCornerShape(3.dp)).background(Color.White))
            }
            Row(Modifier.fillMaxSize().padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                T(label, 20, color = if (on) E.text else E.soft, modifier = Modifier.weight(1f), maxLines = 1)
                T(if (on || drag != null) "$shown%" else "Off", 20, color = if (on) E.text else E.soft)
            }
        }
    }

    @Composable
    private fun SheetFrame(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Color(0xFF121413)).clickable(enabled = false) {}.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T(title, 30, FontWeight.Medium, modifier = Modifier.weight(1f))
                Key("Close", Modifier.width(104.dp).height(52.dp), onClose)
            }
            content()
        }
    }

    @Composable
    private fun Key(label: String, modifier: Modifier, onClick: () -> Unit) {
        Box(modifier.clip(RoundedCornerShape(16.dp)).background(E.key).clickable(onClick = onClick), contentAlignment = Alignment.Center) { T(label, 20) }
    }

    /** 4-digit keypad with dots; [onKey] gets a digit or '<' for backspace. */
    @Composable
    private fun Keypad(dots: Int, hint: String? = null, count: Int = 4, onKey: (Char) -> Unit) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.height(28.dp)) {
                repeat(count) { i -> Box(Modifier.size(18.dp).clip(CircleShape).background(if (i < dots) E.brass else E.key)) }
            }
            T(hint ?: " ", 16, color = E.red)
            listOf("123", "456", "789", " 0<").forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { k ->
                        if (k == ' ') Box(Modifier.size(width = 120.dp, height = 72.dp))
                        else Key(if (k == '<') "⌫" else k.toString(), Modifier.size(width = 120.dp, height = 72.dp)) { onKey(k) }
                    }
                }
            }
        }
    }

    @Composable
    private fun T(
        text: String,
        size: Int,
        weight: FontWeight = FontWeight.Normal,
        color: Color = E.text,
        modifier: Modifier = Modifier,
        textAlign: TextAlign? = null,
        maxLines: Int = Int.MAX_VALUE,
    ) = BasicText(text, modifier, TextStyle(color = color, fontSize = size.sp, fontWeight = weight, textAlign = textAlign ?: TextAlign.Unspecified), maxLines = maxLines, overflow = TextOverflow.Ellipsis)

    private fun alarmLabel(state: String?): String = when (state) {
        "disarmed" -> "Disarmed"
        "armed_home" -> "Armed · Home"
        "armed_away" -> "Armed · Away"
        "armed_night" -> "Armed · Night"
        "arming" -> "Arming…"
        "pending" -> "Entry delay"
        "triggered" -> "Triggered"
        null -> "Unknown"
        else -> state.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }

    private fun parseColor(hex: String?): Color? = runCatching {
        hex?.trim()?.removePrefix("#")?.let { Color(0xFF000000 or it.toLong(16)) }
    }.getOrNull()

    private companion object {
        val FOOTER_H = 100.dp
    }
}
