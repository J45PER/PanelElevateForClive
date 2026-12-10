package io.github.simllll.panelelevate.dashboard.entrance

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.churchdrive.uikit.CdTheme
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** Church Drive entrance look: black ground, brass accents, colour used sparingly. */
internal object E {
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


/** Entrance text: size in sp, Church Drive colours. */
@Composable
internal fun ET(
    text: String,
    size: Int,
    weight: FontWeight = FontWeight.Normal,
    color: Color = E.text,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
) = BasicText(text, modifier, TextStyle(color = color, fontSize = size.sp, fontWeight = weight, textAlign = textAlign ?: TextAlign.Unspecified), maxLines = maxLines, overflow = TextOverflow.Ellipsis)

/** A key-style button: dark rounded rectangle with a centred label. */
@Composable
internal fun EKey(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(16.dp)).background(E.key).clickable(onClick = onClick), contentAlignment = Alignment.Center) { ET(label, 20) }
}

/** The shared kit's tokens (cd-ui-kit) in the panel's black and brass: the bar track, the label and value colours, the text sizes and the taller bar a wall touch needs. */
internal val ENTRANCE_CD_THEME = CdTheme(
    track = E.key, label = E.soft, value = E.text,
    body = TextStyle(fontSize = 20.sp), pill = TextStyle(fontSize = 16.sp), barHeight = 72.dp,
)

/** A JSON value as plain Kotlin (objects as Map, arrays as List, null as null): what the kit's `parsePresence` reads. */
internal fun JsonElement?.toPlain(): Any? = when (this) {
    null, is JsonNull -> null
    is JsonObject -> mapValues { (_, v) -> v.toPlain() }
    is JsonArray -> map { it.toPlain() }
    is JsonPrimitive -> if (isString) content else booleanOrNull ?: longOrNull ?: doubleOrNull ?: content
}
