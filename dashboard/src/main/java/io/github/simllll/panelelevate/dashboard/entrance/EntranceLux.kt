package io.github.simllll.panelelevate.dashboard.entrance

import android.os.SystemClock
import io.github.simllll.panelelevate.dashboard.cards.CardContext
import io.github.simllll.panelelevate.dashboard.hass.EntityState
import io.github.simllll.panelelevate.dashboard.json.jsonOf
import com.churchdrive.app.ha.CallService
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

/** This dashboard's entity as the kit's one (the kit's is built on org.json, which Android provides). */
internal fun toKitEntity(e: EntityState): com.churchdrive.app.ha.EntityState =
    com.churchdrive.app.ha.EntityState(e.entityId, e.state, JSONObject(e.attributes.toString()))

/**
 * The kit's service-call callback, sent through this dashboard's actions. In night mode a light that is turned on is never brighter than [nightMax]: the
 * pill's own slider levels are capped, and a plain turn-on (which would restore the last, maybe full, brightness) is turned on at [nightMax].
 */
internal fun kitCall(ctx: CardContext, night: Boolean, nightMax: Int): CallService = { domain, service, entityId, data ->
    if (night && domain == "light" && service == "turn_on") {
        val asked = data.optInt("brightness_pct", -1)
        data.put("brightness_pct", if (asked > 0) nightCap(asked, true, nightMax) else nightMax)
    }
    val extra = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(data.toString()) as? kotlinx.serialization.json.JsonObject }.getOrNull()
    ctx.actions.callService(domain, service, extra?.takeIf { it.isNotEmpty() }, jsonOf("entity_id" to entityId))
}
