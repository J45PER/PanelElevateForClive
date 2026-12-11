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
