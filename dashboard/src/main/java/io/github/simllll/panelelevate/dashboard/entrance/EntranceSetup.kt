package io.github.simllll.panelelevate.dashboard.entrance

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** The steps of first-run setup. Only the ones this panel can act on are shown (see [setupSteps]). */
internal enum class SetupStep { WELCOME, PAIR, PIN, AUDIO, DONE }

/** What this panel's config makes possible, so the flow never asks for something it cannot check. */
internal data class SetupCaps(val canPair: Boolean, val checksPin: Boolean, val canTestAudio: Boolean)

/** Welcome and done always; the steps between only where the panel has something to show or test. */
internal fun setupSteps(caps: SetupCaps): List<SetupStep> = buildList {
    add(SetupStep.WELCOME)
    if (caps.canPair) add(SetupStep.PAIR)
    if (caps.checksPin) add(SetupStep.PIN)
    if (caps.canTestAudio) add(SetupStep.AUDIO)
    add(SetupStep.DONE)
}

/** Setup runs by itself once, on the first start; it is never forced again after it has been finished or skipped. */
internal fun needsSetup(done: Boolean): Boolean = !done

/** Index after pressing Next or Back, kept inside the list. */
internal fun stepAfter(index: Int, count: Int, forward: Boolean): Int = (if (forward) index + 1 else index - 1).coerceIn(0, (count - 1).coerceAtLeast(0))

/** The status line of a step: what the panel can see for itself. */
internal fun pairStatus(satelliteName: String?, code: String?): String = when {
    satelliteName != null -> "Paired as $satelliteName"
    code != null -> "Waiting to be paired"
    else -> "Not paired yet"
}

internal fun pinStatus(pinSet: Boolean): String =
    if (pinSet) "House PIN is set" else "No house PIN yet. Set it in the Clive Admin app."

internal const val KEY_SETUP_DONE = "entrance_setup_done"

/** What the setup screen shows about this panel. */
internal class SetupEnv(
    val name: String,
    val room: String,
    val caps: SetupCaps,
    val pairingCode: String?,
    val satelliteName: String?,
    val pinSet: Boolean,
    val onTestAudio: (() -> Unit)?,
    /** Called when the person finishes or skips, once. */
    val onFinish: () -> Unit,
)

@Composable
internal fun SetupScreen(env: SetupEnv) {
    val steps = remember(env.caps) { setupSteps(env.caps) }
    var index by remember { mutableIntStateOf(0) }
    val step = steps[index]
    Column(Modifier.fillMaxSize().background(E.ground).padding(32.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            steps.forEachIndexed { i, _ -> Box(Modifier.size(12.dp).clip(CircleShape).background(if (i <= index) E.brass else E.key)) }
        }
        Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
            when (step) {
                SetupStep.WELCOME -> {
                    ET("Hello", 56, FontWeight.Light)
                    ET("This is the ${env.name}.", 24, textAlign = TextAlign.Center)
                    ET("Room: ${env.room}", 20, color = E.soft)
                    ET("A few quick checks before you start.", 20, color = E.soft, textAlign = TextAlign.Center)
                }
                SetupStep.PAIR -> {
                    ET("Pair with Clive", 36, FontWeight.Light)
                    ET("Open the Clive Admin app, choose Add panel, then enter this code.", 20, textAlign = TextAlign.Center)
                    ET(env.pairingCode?.chunked(3)?.joinToString(" ") ?: "No code yet", 64, FontWeight.Light, E.brass, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    ET(pairStatus(env.satelliteName, env.pairingCode), 20, color = if (env.satelliteName != null) E.green else E.soft)
                }
                SetupStep.PIN -> {
                    ET("House PIN", 36, FontWeight.Light)
                    ET("Six digits, set and changed in the Clive Admin app. The panel only keeps a scrambled copy.", 20, textAlign = TextAlign.Center)
                    ET(pinStatus(env.pinSet), 22, color = if (env.pinSet) E.green else E.soft, textAlign = TextAlign.Center)
                }
                SetupStep.AUDIO -> {
                    ET("Microphone and speaker", 36, FontWeight.Light)
                    ET("Press the button, then say something. You should hear it back.", 20, textAlign = TextAlign.Center)
                    env.onTestAudio?.let { run -> EKey("Test now", Modifier.width(240.dp).height(72.dp), run) }
                }
                SetupStep.DONE -> {
                    ET("All set", 56, FontWeight.Light)
                    ET("You can run this again from Settings.", 20, color = E.soft, textAlign = TextAlign.Center)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (index > 0) EKey("Back", Modifier.weight(1f).height(72.dp)) { index = stepAfter(index, steps.size, false) }
            else EKey("Skip setup", Modifier.weight(1f).height(72.dp), env.onFinish)
            val last = step == SetupStep.DONE
            Box(Modifier.weight(1f).height(72.dp).clip(RoundedCornerShape(16.dp)).background(E.brass).clickable { if (last) env.onFinish() else index = stepAfter(index, steps.size, true) }, contentAlignment = Alignment.Center) {
                ET(if (last) "Finish" else "Next", 20, color = E.ground)
            }
        }
    }
}
