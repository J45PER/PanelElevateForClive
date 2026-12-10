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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Church Drive entrance look: black ground, brass accents, colour used sparingly. */
private object E {
    val ground = Color(0xFF000000)
    val card = Color(0xFF151515)
    val key = Color(0xFF242424)
    val text = Color(0xFFF2F0EA)
    val soft = Color(0xFF9A978F)
    val brass = Color(0xFFB8975A)
    val green = Color(0xFF4FD08A)
    val red = Color(0xFFE5534B)
    val lights = Color(0xFFF2C464)
    val scrim = Color(0xB8000000)
}

private data class LightCfg(val entity: String, val name: String?)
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
    private val pinEntity = config.string("pin_entity")
    private val lights = config.array("lights")?.mapNotNull { it.asObject() ?: it.asString()?.let { s -> jsonOf("entity" to s) } }
        ?.mapNotNull { o -> o.string("entity")?.let { LightCfg(it, o.string("name")) } } ?: emptyList()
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

    private enum class Sheet { NONE, PIN, ALARM, NOTIFICATIONS }

    @Composable
    private fun Screen(ctx: CardContext) {
        val alarmState = ctx.entity(alarm)?.state
        val dingState = ctx.entity(ding)?.state
        val doorOpen = ctx.entity(doorContact)?.state == "on"
        val lockState = ctx.entity(lockEntity)?.state

        var sheet by remember { mutableStateOf(Sheet.NONE) }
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
            if (shouldCloseSheets(wasHot, hot, wasRinging, ringing)) sheet = Sheet.NONE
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
                FooterAction.LIVE_VIEW -> { sheet = Sheet.NONE; expanded = true }
                FooterAction.CLOSE_VIEW -> expanded = false
                FooterAction.ANSWER -> { onCall = true; expanded = true; config.obj("answer_action")?.let { ctx.actions.perform(it, config) } }
                FooterAction.HANG_UP -> { onCall = false; expanded = false; config.obj("hangup_action")?.let { ctx.actions.perform(it, config) } }
                FooterAction.UNLOCK -> if (!hot) {
                    if (config.obj("unlock_action") == null && lockEntity == null) ctx.popups.toast("No door lock is set up for this panel")
                    else if (pinEntity == null) unlockNow(ctx) { localUnlockedAt = System.currentTimeMillis() } else sheet = Sheet.PIN
                }
                FooterAction.LOCK -> { config.obj("lock_action")?.let { ctx.actions.perform(it, config) }; localUnlockedAt = 0L }
                FooterAction.NOTIFICATIONS -> if (!hot) sheet = if (sheet == Sheet.NOTIFICATIONS) Sheet.NONE else Sheet.NOTIFICATIONS
                FooterAction.CLIVE -> if (!hot) config.obj("clive_action")?.let { ctx.actions.perform(it, config) }
            }
        }
        val latestDo by rememberUpdatedState(doAction)
        val latestFooter by rememberUpdatedState(footer)
        HardwareKeys { n -> latestFooter.getOrNull(n - 1)?.let { latestDo(it) } }

        Box(Modifier.fillMaxSize().background(E.ground)) {
            Column(Modifier.fillMaxSize()) {
                Header(ctx, alarmState, doorOpen, unlocked)
                Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    AlarmCard(ctx, alarmState) { if (!hot) sheet = Sheet.ALARM }
                    Security(ctx, expanded, ringing, onCall, doorOpen, unlocked, Modifier.weight(1f))
                    if (!expanded && lights.isNotEmpty()) Lights(ctx)
                    if (!expanded && todos.isNotEmpty()) Todos(ctx)
                }
                Footer(footer, ringing, doAction)
            }
            if (sheet != Sheet.NONE && !hot) {
                Box(Modifier.fillMaxSize().background(E.scrim).clickable { sheet = Sheet.NONE })
                Box(Modifier.fillMaxSize().padding(bottom = FOOTER_H), contentAlignment = Alignment.BottomCenter) {
                    when (sheet) {
                        Sheet.PIN -> PinSheet(ctx, "Unlock front door", onClose = { sheet = Sheet.NONE }) {
                            sheet = Sheet.NONE
                            unlockNow(ctx) { localUnlockedAt = System.currentTimeMillis() }
                        }
                        Sheet.ALARM -> AlarmSheet(ctx, alarmState, onClose = { sheet = Sheet.NONE })
                        Sheet.NOTIFICATIONS -> NotificationsSheet(ctx, alarmState, doorOpen, onClose = { sheet = Sheet.NONE })
                        Sheet.NONE -> {}
                    }
                }
            }
        }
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
    private fun Header(ctx: CardContext, alarmState: String?, doorOpen: Boolean, unlocked: Boolean) {
        val now = ctx.now()
        val w = ctx.entity(weather)
        val temp = w?.attrDouble("temperature")?.let { Math.round(it).toString() + "°" }
        Column(Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 28.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                T(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now)), 84, FontWeight.Light)
                Box(Modifier.weight(1f))
                if (temp != null) T(temp + (w.state.let { " · " + it.replace('-', ' ').replaceFirstChar { c -> c.uppercase() } }), 22, color = E.soft)
            }
            T(SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(Date(now)), 22, color = E.soft)
            T(houseHeadline(alarmState, doorOpen, unlocked), 20, color = E.brass, modifier = Modifier.padding(top = 4.dp))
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
        val pin = remember { PinEntry(4) }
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
                Keypad(dots) { k ->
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
    private fun Security(ctx: CardContext, expanded: Boolean, ringing: Boolean, onCall: Boolean, doorOpen: Boolean, unlocked: Boolean, modifier: Modifier) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (camera != null) {
                Box(Modifier.fillMaxWidth().then(if (expanded) Modifier.weight(1f) else Modifier.height(260.dp)).clip(RoundedCornerShape(22.dp)).background(E.card)) {
                    CameraPicture(ctx, camera, Modifier.fillMaxSize(), live = expanded || ringing, fillHeight = true)
                    if (ringing || onCall) {
                        Box(Modifier.align(Alignment.TopStart).padding(16.dp).clip(RoundedCornerShape(12.dp)).background(E.scrim).padding(horizontal = 14.dp, vertical = 8.dp)) {
                            T(if (onCall) "On call · front door" else "Someone is at the front door", 18, color = E.text)
                        }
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
    private fun Lights(ctx: CardContext) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            lights.forEach { l ->
                val e = ctx.entity(l.entity)
                val on = e?.state == "on"
                val pct = if (on) brightnessToPercent(e?.attrDouble("brightness")?.toInt()) else 0
                BarSlider(l.name ?: e?.friendlyName ?: l.entity, pct, on, E.lights,
                    onTap = { ctx.actions.callService("light", "toggle", null, jsonOf("entity_id" to l.entity)) },
                    onSet = { p -> ctx.actions.callService("light", "turn_on", jsonOf("brightness_pct" to p), jsonOf("entity_id" to l.entity)) })
            }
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
        val expected = ctx.entity(pinEntity)?.state
        val pin = remember { PinEntry(expected?.length?.coerceIn(4, 8) ?: 4) }
        var dots by remember { mutableStateOf(0) }
        var wrong by remember { mutableStateOf(false) }
        LaunchedEffect(dots, wrong) { delay(20_000); onClose() }
        SheetFrame(title, onClose) {
            Keypad(dots, if (wrong) "Wrong PIN. Try again." else null) { k ->
                wrong = false
                if (k == '<') { pin.backspace(); dots = pin.digits.length; return@Keypad }
                val full = pin.press(k)
                dots = pin.digits.length
                if (full != null) {
                    if (expected == null || expected == full) onOk() else { wrong = true; pin.clear(); dots = 0 }
                }
            }
        }
    }

    @Composable
    private fun NotificationsSheet(ctx: CardContext, alarmState: String?, doorOpen: Boolean, onClose: () -> Unit) {
        SheetFrame("Notifications", onClose) {
            val items = buildList {
                if (doorOpen) add("Front door is open")
                if (alarmState != null && alarmState != "disarmed") add("Alarm: " + alarmLabel(alarmState))
            }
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
            Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(18.dp)).background(E.card)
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
    private fun Keypad(dots: Int, hint: String? = null, onKey: (Char) -> Unit) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.height(28.dp)) {
                repeat(4) { i -> Box(Modifier.size(18.dp).clip(CircleShape).background(if (i < dots) E.brass else E.key)) }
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
