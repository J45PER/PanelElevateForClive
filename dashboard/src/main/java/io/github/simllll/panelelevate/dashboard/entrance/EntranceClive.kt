package io.github.simllll.panelelevate.dashboard.entrance

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.simllll.panelelevate.dashboard.cards.CardContext
import io.github.simllll.panelelevate.dashboard.cards.entity
import io.github.simllll.panelelevate.dashboard.cards.now
import io.github.simllll.panelelevate.dashboard.json.jsonOf
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What Clive is doing, drawn as the mark in the dock. */
internal enum class CliveMood(val label: String) { IDLE("Ask Clive"), LISTENING("Listening"), THINKING("Thinking"), SPEAKING("Speaking") }

/**
 * Mood from the Assist satellite's state (`idle`, `listening`, `processing`, `responding`).
 * [asking] is true while a typed question (a suggestion pill) is being answered.
 */
internal fun cliveMood(satelliteState: String?, asking: Boolean): CliveMood = when {
    satelliteState == "listening" -> CliveMood.LISTENING
    satelliteState == "processing" || asking -> CliveMood.THINKING
    satelliteState == "responding" -> CliveMood.SPEAKING
    else -> CliveMood.IDLE
}

/** A result card Clive can show. Nothing he says is written on screen; only structured facts are. */
internal enum class CliveCard { NONE, WEATHER, DOORS }

internal data class ClivePill(val text: String, val card: CliveCard)

internal fun parsePills(raw: List<JsonObject>): List<ClivePill> = raw.mapNotNull { o ->
    val text = (o["text"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@mapNotNull null
    val card = when ((o["card"] as? kotlinx.serialization.json.JsonPrimitive)?.content) { "weather" -> CliveCard.WEATHER; "doors" -> CliveCard.DOORS; else -> CliveCard.NONE }
    ClivePill(text, card)
}

internal val DEFAULT_PILLS = listOf(
    ClivePill("What's the weather?", CliveCard.WEATHER),
    ClivePill("Any doors open?", CliveCard.DOORS),
    ClivePill("Is the house safe?", CliveCard.NONE),
    ClivePill("How's the air quality?", CliveCard.NONE),
    ClivePill("Anything need attention?", CliveCard.NONE),
    ClivePill("Turn off all the lights", CliveCard.NONE),
    ClivePill("Good night", CliveCard.NONE),
)

internal class CliveEnv(
    val ctx: CardContext,
    /** Assist satellite entity of this panel (optional). */
    val satellite: String?,
    /** Conversation agent for typed questions (optional, default agent). */
    val agent: String?,
    val pills: List<ClivePill>,
    val weather: String?,
    val alarmState: String?,
    val doorOpen: Boolean,
    val unlocked: Boolean,
    val notificationCount: Int,
    /** Run once when the sheet opens: puts him in listening, e.g. `assist_satellite.start_conversation`. */
    val onOpen: () -> Unit,
)

private val Ground = Color(0xFF090A14)
private val Indigo = Color(0xFF5C6BC0)
private val Purple = Color(0xFFAB47BC)
private val Green = Color(0xFF4FD08A)

/** Clive full screen (covers the header, stops above the footer): fixed clock, a result card, suggestions, the mark. */
@Composable
internal fun CliveSheet(env: CliveEnv, onClose: () -> Unit) {
    val ctx = env.ctx
    val scope = rememberCoroutineScope()
    val satState = ctx.entity(env.satellite)?.state
    var asking by remember { mutableStateOf(false) }
    var card by remember { mutableStateOf(CliveCard.NONE) }
    val mood = cliveMood(satState, asking)
    val now = ctx.now()

    LaunchedEffect(Unit) { env.onOpen() }
    LaunchedEffect(card) { if (card != CliveCard.NONE) { delay(25_000); card = CliveCard.NONE } }

    val glow = when (mood) { CliveMood.LISTENING -> Green; CliveMood.THINKING -> Purple; else -> Indigo }
    Box(
        Modifier.fillMaxSize().background(Ground).drawBehind {
            drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = .30f), Color.Transparent), center = Offset(size.width * .2f, size.height * .15f), radius = size.width * .9f), radius = size.width * .9f, center = Offset(size.width * .2f, size.height * .15f))
            drawCircle(Brush.radialGradient(listOf(Purple.copy(alpha = .18f), Color.Transparent), center = Offset(size.width * .9f, size.height * .85f), radius = size.width * .8f), radius = size.width * .8f, center = Offset(size.width * .9f, size.height * .85f))
        },
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.padding(top = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                ET(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(now)), 124, FontWeight.Light)
                ET(SimpleDateFormat("EEEE d MMMM", Locale.getDefault()).format(Date(now)), 24, color = E.soft)
                ET(summary(env), 22, color = Color(0xFF81D4FA), modifier = Modifier.padding(top = 8.dp), textAlign = TextAlign.Center)
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.TopCenter) {
                when (card) {
                    CliveCard.WEATHER -> WeatherCard(env)
                    CliveCard.DOORS -> DoorsCard(env)
                    CliveCard.NONE -> {}
                }
            }
            env.pills.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { p ->
                        Box(
                            Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(28.dp)).background(Color(0x22FFFFFF)).clickable {
                                card = p.card
                                asking = true
                                scope.launch {
                                    runCatching {
                                        env.ctx.hass.callService("conversation", "process", jsonOf("text" to p.text, "agent_id" to env.agent), null, returnResponse = true)
                                    }
                                    asking = false
                                }
                            },
                            contentAlignment = Alignment.Center,
                        ) { ET(p.text, 17, maxLines = 1) }
                    }
                    if (row.size == 1) Box(Modifier.weight(1f))
                }
            }
            Box(Modifier.fillMaxWidth().height(200.dp).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Mark(mood, Modifier.size(132.dp))
                    ET(mood.label, 20, color = E.soft)
                }
            }
        }
    }
}

private fun summary(env: CliveEnv): String {
    val head = houseHeadline(env.alarmState, env.doorOpen, env.unlocked)
    return if (env.notificationCount > 0) "$head · ${env.notificationCount} to look at" else head
}

@Composable
private fun CardBox(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Color(0x1FFFFFFF)).padding(26.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ET(title, 18, color = E.soft)
        content()
    }
}

@Composable
private fun WeatherCard(env: CliveEnv) {
    val w = env.ctx.entity(env.weather)
    CardBox("Weather") {
        if (w == null) { ET("Not available", 24, color = E.soft); return@CardBox }
        val temp = w.attrDouble("temperature")?.let { Math.round(it).toString() + "°" } ?: "—"
        ET(temp, 72, FontWeight.Light)
        ET(w.state.replace('-', ' ').replaceFirstChar { it.uppercase() }, 26)
        w.attrDouble("humidity")?.let { ET("Humidity ${Math.round(it)}%", 18, color = E.soft) }
        w.attrDouble("wind_speed")?.let { ET("Wind ${Math.round(it)} ${w.attrString("wind_speed_unit") ?: ""}".trim(), 18, color = E.soft) }
    }
}

@Composable
private fun DoorsCard(env: CliveEnv) {
    CardBox("Doors") {
        ET("Front door: " + doorLabel(env.doorOpen, env.unlocked), 28, color = if (env.doorOpen) E.lights else E.text)
        ET("Alarm: " + (env.alarmState ?: "unknown").replace('_', ' '), 20, color = E.soft)
    }
}

/** The Clive mark: a stop square while listening, a turning arc while thinking, bars while speaking. */
@Composable
private fun Mark(mood: CliveMood, modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "clive")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "spin")
    val beat by t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse), label = "beat")
    val color = when (mood) { CliveMood.LISTENING -> Green; CliveMood.THINKING -> Purple; CliveMood.SPEAKING -> Indigo; CliveMood.IDLE -> E.soft }
    Canvas(modifier) {
        val s = size.minDimension
        drawCircle(color.copy(alpha = .18f), radius = s / 2f)
        drawCircle(color, radius = s / 2f - 3f, style = Stroke(width = 6f))
        when (mood) {
            CliveMood.LISTENING -> drawRoundRect(color, Offset(s * .34f, s * .34f), Size(s * .32f, s * .32f), androidx.compose.ui.geometry.CornerRadius(8f, 8f))
            CliveMood.THINKING -> drawArc(color, spin, 100f, false, Offset(s * .26f, s * .26f), Size(s * .48f, s * .48f), style = Stroke(width = 9f, cap = StrokeCap.Round))
            CliveMood.SPEAKING -> listOf(.5f, .9f, .65f, 1f, .45f).forEachIndexed { i, base ->
                val h = s * .4f * (if (i % 2 == 0) beat else 1.25f - beat).coerceIn(.2f, 1f) * base
                drawLine(color, Offset(s * (.30f + i * .1f), s / 2f - h / 2f), Offset(s * (.30f + i * .1f), s / 2f + h / 2f), strokeWidth = 9f, cap = StrokeCap.Round)
            }
            CliveMood.IDLE -> drawCircle(color, radius = s * .07f)
        }
    }
}
