package io.github.simllll.panelelevate.dashboard.entrance

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.simllll.panelelevate.dashboard.json.asBoolean
import io.github.simllll.panelelevate.dashboard.json.asInt
import io.github.simllll.panelelevate.dashboard.json.asObject
import io.github.simllll.panelelevate.dashboard.json.asString
import io.github.simllll.panelelevate.dashboard.json.asStringList
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull

/*
 * Ported from the Church Drive Android app (church-drive-cards: companion/android, app/.../ui/LuxBar.kt and Presence.kt) so the entrance panel's light
 * cards read exactly like the main app's. The pure logic is a line-for-line copy (its tests are in EntranceLuxTest); the drawing is the same bars, redrawn
 * without Material 3, which this module does not use. The house answers the `church_drive/presence` websocket command of the
 * church_drive custom integration. Keep the two in step by hand until the logic lives in a shared library.
 */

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

/** The presence pill: a thick track that is always there (so the card never changes size), filled by [fraction], with [text] inside it. */
@Composable
internal fun PresencePill(fraction: Float, text: String, colour: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colour.copy(alpha = 0.12f)), contentAlignment = Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(colour.copy(alpha = 0.32f)))
        BasicText(text, Modifier.padding(horizontal = 16.dp), TextStyle(color = colour, fontSize = 16.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
