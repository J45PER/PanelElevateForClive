package io.github.simllll.panelelevate.dashboard.entrance

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.simllll.panelelevate.dashboard.icons.MdiIcon
import io.github.simllll.panelelevate.dashboard.json.array
import io.github.simllll.panelelevate.dashboard.json.asArray
import io.github.simllll.panelelevate.dashboard.json.asBoolean
import io.github.simllll.panelelevate.dashboard.json.asDouble
import io.github.simllll.panelelevate.dashboard.json.asInt
import io.github.simllll.panelelevate.dashboard.json.asObject
import io.github.simllll.panelelevate.dashboard.json.asString
import io.github.simllll.panelelevate.dashboard.json.asStringList
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * Ported from the Church Drive Android app (church-drive-cards: companion/android, app/.../ui/LuxBar.kt and Presence.kt) so the entrance panel's light
 * cards read exactly like the main app's. The pure logic is a line-for-line copy (its tests are in EntranceLuxTest); the drawing is the same bars, redrawn
 * without Material 3, which this module does not use. The house answers the `church_drive/presence` and `church_drive/lux_history` websocket commands of the
 * church_drive custom integration. Keep the two in step by hand until the logic lives in a shared library.
 */

/** Room brightness: the 0 to 500 lx scale the main app uses, with the dark end stretched by a square root so 30 lx is easy to see. */
internal object LuxScale {
    const val MAX = 500f
    const val STEP = 5
    val Daylight = Color(0xFFF2C464)
    val Dark = Color(0xFF9AA5F0)

    fun position(lux: Float): Float = sqrt((lux / MAX).coerceIn(0f, 1f))
    fun level(position: Float): Int = ((position * position * MAX / STEP).roundToInt() * STEP).coerceIn(STEP, MAX.toInt())
    fun isDark(lux: Float, level: Int): Boolean = lux < level
}

/** The last 24 hours: 48 half-hour readings (null where there is none) and the stretches the light was on, as fractions of the 24 hours. */
internal data class LuxHistory(val levels: List<Float?>, val on: List<Pair<Float, Float>>)

internal fun parseLuxHistory(result: JsonElement?): LuxHistory? {
    val o = result.asObject() ?: return null
    val a = o.array("levels") ?: return null
    val levels = a.map { if (it is JsonNull) null else it.asDouble()?.toFloat() }
    val on = o.array("on")?.mapNotNull { s ->
        val p = s.asArray() ?: return@mapNotNull null
        val x = p.getOrNull(0).asDouble() ?: return@mapNotNull null
        val y = p.getOrNull(1).asDouble() ?: return@mapNotNull null
        x.toFloat() to y.toFloat()
    }.orEmpty()
    return LuxHistory(levels, on)
}

/**
 * What a presence sensor says about a light it looks after: whether someone is there and, once the room has emptied, how long until the light goes off
 * ([offIn] seconds when the house answered, at [receivedAt], a wall-clock millisecond reading).
 */
internal data class Presence(
    val present: Boolean, val offIn: Int?, val delay: Int, val receivedAt: Long, val motion: Boolean = false, val then: String = "off",
    val lux: List<String> = emptyList(), val darkLux: Int = 30, val sensors: List<String> = emptyList(),
) {
    /** Seconds left until the light goes off at [now], or null when nobody has left. */
    fun remaining(now: Long): Int? = offIn?.let { (it - (now - receivedAt) / 1000).toInt().coerceAtLeast(0) }
}

/** The house's answer to `church_drive/presence`, light by light, or null if it didn't answer. */
internal fun parsePresence(result: JsonElement?, receivedAt: Long): Map<String, Presence>? {
    val lights = result.asObject()?.get("lights").asObject() ?: return null
    return lights.mapNotNull { (k, v) ->
        val o = v.asObject() ?: return@mapNotNull null
        k to Presence(
            present = o["present"].asBoolean() ?: false,
            offIn = o["off_in"].let { if (it == null || it is JsonNull) null else it.asInt() },
            delay = o["delay"].asInt() ?: 0,
            receivedAt = receivedAt,
            motion = o["motion"].asBoolean() ?: false,
            then = o["then"].asString()?.ifBlank { null } ?: "off",
            lux = o["lux"].asStringList().filter { it.isNotBlank() },
            darkLux = o["dark_lux"].asInt() ?: 30,
            sensors = o["sensors"].asStringList().filter { it.isNotBlank() },
        )
    }.toMap()
}

/** The line for a light's card: "Someone's in", "Off in 12 s" or "Nobody in", and for a motion detector (which only sees movement) "Motion detected" and "No motion". */
internal fun presenceLine(p: Presence, remaining: Int?): String = when {
    p.present -> if (p.motion) "Motion detected" else "Someone's in"
    remaining != null -> when (p.then) { "restore" -> "Returning in $remaining s"; "dim" -> "Dimming in $remaining s"; else -> "Off in $remaining s" }
    else -> if (p.motion) "No motion" else "Nobody in"
}

/** How full the countdown bar is: full while someone is in, draining over the delay once they have gone, empty otherwise. */
internal fun presenceFraction(p: Presence, remaining: Int?): Float = when {
    p.present -> 1f
    remaining != null && p.delay > 0 -> (remaining.toFloat() / p.delay).coerceIn(0f, 1f)
    else -> 0f
}

/**
 * [p] as the sensors say it is now: the house's answer only comes when asked, but a sensor's state is pushed at once, so while a sensor says someone is in it
 * reads "in", and when the last one clears (at [clearedAt]) the countdown runs from that moment.
 */
internal fun withLive(p: Presence?, sensorOn: Boolean?, clearedAt: Long?, now: Long): Presence? {
    if (p == null || sensorOn == null) return p
    if (sensorOn) return if (p.present) p else p.copy(present = true, offIn = null)
    val at = clearedAt ?: return p
    if (p.delay <= 0 || now - at > (p.delay + 2) * 1000L) return p
    return p.copy(present = false, offIn = p.delay, receivedAt = at)
}

/** The half-hour bars: amber at or above the dark level, indigo below it. A missing reading is left empty. */
internal fun DrawScope.drawLuxBars(levels: List<Float?>, now: Float, level: Int) {
    val all = (levels.dropLast(1) + now).takeLast(48)
    val bw = size.width / 48f
    all.forEachIndexed { i, v ->
        if (v == null) return@forEachIndexed
        val h = (size.height * LuxScale.position(v)).coerceAtLeast(2.dp.toPx())
        drawRoundRect(
            if (v >= level) LuxScale.Daylight else LuxScale.Dark, Offset(i * bw + bw * 0.12f, size.height - h), Size(bw * 0.76f, h), CornerRadius(bw * 0.3f),
            alpha = if (i == all.lastIndex) 1f else 0.85f,
        )
    }
}

/** The presence pill: a thick track that is always there (so the card never changes size), filled by [fraction], with [text] inside it. */
@Composable
internal fun PresencePill(fraction: Float, text: String, colour: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colour.copy(alpha = 0.12f)), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(colour.copy(alpha = 0.32f)))
        BasicText(text, Modifier.padding(horizontal = 16.dp), TextStyle(color = colour, fontSize = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The folded brightness strip: the moon or sun, the 24 h mini histogram and the reading ("3 lx"). */
@Composable
internal fun LuxStrip(now: Float, level: Int, history: LuxHistory?, ink: Color, modifier: Modifier = Modifier) {
    val dark = LuxScale.isDark(now, level)
    val levels = history?.levels ?: List(48) { null }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ink.copy(alpha = 0.12f)).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MdiIcon(if (dark) "mdi:weather-night" else "mdi:white-balance-sunny", ink, size = 20.dp)
        Canvas(Modifier.weight(1f).height(26.dp)) { drawLuxBars(levels, now, level) }
        BasicText("${now.roundToInt()} lx", style = TextStyle(color = ink, fontSize = 16.sp), maxLines = 1)
    }
}
