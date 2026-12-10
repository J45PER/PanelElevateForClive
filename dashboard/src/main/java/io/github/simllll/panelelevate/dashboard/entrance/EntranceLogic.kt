package io.github.simllll.panelelevate.dashboard.entrance

/**
 * Pure logic of the entrance panel (no Compose, no Android) so it can be unit tested.
 * Mirrors the behaviour of the web mockup for the Shelly Wall Display XL.
 */

/** Which of the four footer buttons does what; the on-screen footer and the hardware keys share this. */
enum class FooterAction { LIVE_VIEW, ANSWER, CLOSE_VIEW, HANG_UP, UNLOCK, LOCK, NOTIFICATIONS, CLIVE }

/** What the footer needs to know to label its four buttons. */
data class FooterState(
    val ringing: Boolean = false,
    val onCall: Boolean = false,
    val cameraExpanded: Boolean = false,
    val doorUnlocked: Boolean = false,
)

/**
 * Button 1 follows the camera: Live view, then Close (X); while the doorbell rings Answer; on a call
 * Hang up. Button 2 is always the front door (Unlock, or Lock once unlocked). 3 is the notifications
 * (the Clive bubble), 4 is Clive.
 */
fun footerActions(s: FooterState): List<FooterAction> = listOf(
    when {
        s.onCall -> FooterAction.HANG_UP
        s.ringing -> FooterAction.ANSWER
        s.cameraExpanded -> FooterAction.CLOSE_VIEW
        else -> FooterAction.LIVE_VIEW
    },
    if (s.doorUnlocked) FooterAction.LOCK else FooterAction.UNLOCK,
    FooterAction.NOTIFICATIONS,
    FooterAction.CLIVE,
)

/** The alarm is "hot" while the entry delay runs or the siren is on; every overlay then gets out of the way. */
fun alarmHot(state: String?): Boolean = state == "pending" || state == "triggered"

/** Sheets are minimised (not just blocked) when the alarm turns hot or the doorbell starts to ring. */
fun shouldCloseSheets(alarmWasHot: Boolean, alarmHotNow: Boolean, wasRinging: Boolean, ringingNow: Boolean): Boolean =
    (alarmHotNow && !alarmWasHot) || (ringingNow && !wasRinging)

/** Ringing = the doorbell binary sensor went on. A call (answered) ends the ring. */
fun isRinging(dingState: String?, onCall: Boolean): Boolean = dingState == "on" && !onCall

/** Steps of 5 % for the BarSlider rule of Church Drive: fraction 0..1 of the bar → 0..100 in steps of 5. */
fun snapPercent(fraction: Float, min: Int = 5): Int {
    val f = fraction.coerceIn(0f, 1f)
    return (Math.round(f * 20) * 5).coerceIn(min, 100)
}

/** Brightness 0..255 (Home Assistant attribute) to percent, and back. */
fun brightnessToPercent(brightness: Int?): Int = if (brightness == null) 0 else Math.round(brightness * 100f / 255f)

/** Keypad entry for the house PIN: digits only, a fixed length, wrong code clears. */
class PinEntry(private val length: Int = 4) {
    var digits: String = ""
        private set

    /** Adds a digit. Returns the full code once [length] digits are in, otherwise null. */
    fun press(d: Char): String? {
        if (!d.isDigit() || digits.length >= length) return null
        digits += d
        return if (digits.length == length) digits else null
    }

    fun backspace() {
        digits = digits.dropLast(1)
    }

    fun clear() {
        digits = ""
    }
}

/** Short headline of the front door tile. */
fun doorLabel(contactOn: Boolean?, unlocked: Boolean): String = when {
    contactOn == true -> "Open"
    unlocked -> "Unlocked"
    else -> "Closed"
}

/** The alarm service for a state button label ("Home", "Away", "Night", "Disarm"). */
fun alarmService(action: String): String = when (action.lowercase()) {
    "home" -> "alarm_arm_home"
    "away" -> "alarm_arm_away"
    "night" -> "alarm_arm_night"
    else -> "alarm_disarm"
}

/** "All quiet" style headline used by Clive's summary and the header. */
fun houseHeadline(alarmState: String?, doorOpen: Boolean, unlocked: Boolean): String = when {
    alarmHot(alarmState) -> "Alarm"
    doorOpen -> "Front door open"
    unlocked -> "Front door unlocked"
    else -> "All quiet"
}

// ---------------------------------------------------------------- night mode

/** Night mode caps what the panel can turn lights up to (default 30 %). */
fun nightCap(percent: Int, night: Boolean, cap: Int = 30): Int = if (night) minOf(percent, cap) else percent

/**
 * What the notifications sheet lists. Night mode keeps only what is critical (the alarm going off,
 * the front door standing open); the rest waits until morning.
 */
fun notificationItems(alarmState: String?, doorOpen: Boolean, unlocked: Boolean, drivewayMotion: Boolean, night: Boolean): List<String> = buildList {
    if (alarmHot(alarmState)) add("Alarm: " + if (alarmState == "pending") "entry delay" else "triggered")
    if (doorOpen) add("Front door is open")
    if (!night) {
        if (alarmState != null && alarmState != "disarmed" && !alarmHot(alarmState)) add("Alarm: " + alarmState.replace('_', ' '))
        if (unlocked) add("Front door is unlocked")
        if (drivewayMotion) add("Motion on the driveway")
    }
}

/** "Motion now", or how long it has been clear ("Clear · 12 min", "Clear · 2 h"). Null state = no sensor. */
fun motionLabel(motionOn: Boolean?, changedMs: Long, nowMs: Long): String? {
    if (motionOn == null) return null
    if (motionOn) return "Motion now"
    val min = ((nowMs - changedMs) / 60_000L).coerceAtLeast(0L)
    return when {
        min < 1 -> "Clear · just now"
        min < 60 -> "Clear · $min min"
        min < 24 * 60 -> "Clear · ${min / 60} h"
        else -> "Clear · ${min / (24 * 60)} d"
    }
}
