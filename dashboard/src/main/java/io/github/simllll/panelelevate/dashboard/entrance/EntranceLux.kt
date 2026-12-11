package io.github.simllll.panelelevate.dashboard.entrance

import android.os.SystemClock
import com.churchdrive.app.ui.Presence
import com.churchdrive.app.ui.parsePresence
import kotlinx.serialization.json.JsonElement
import org.json.JSONObject

/*
 * The light cards' presence pill, wording, countdown and slider are the Church Drive apps' own code, not copies written here: they come from the :uikit module,
 * a verbatim copy of church-drive-cards' uikit (see uikit/KIT-README.md and scripts/sync-uikit.sh). This file only adapts this dashboard's JSON type to it.
 */

/** The house's answer to `church_drive/presence`, light by light (null if it didn't answer). Times are [SystemClock.elapsedRealtime] readings, as the kit expects. */
internal fun presenceAnswer(answer: JsonElement?): Map<String, Presence>? {
    if (answer == null) return null
    val json = runCatching { JSONObject(answer.toString()) }.getOrNull() ?: return null
    return parsePresence(json, SystemClock.elapsedRealtime())
}
