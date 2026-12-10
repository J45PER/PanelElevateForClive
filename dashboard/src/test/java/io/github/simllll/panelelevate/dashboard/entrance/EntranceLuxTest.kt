package io.github.simllll.panelelevate.dashboard.entrance

import io.github.simllll.panelelevate.dashboard.json.jsonOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntranceLuxTest {
    private fun obj(s: String) = Json.parseToJsonElement(s) as JsonObject

    @Test fun luxScaleStretchesTheDarkEnd() {
        assertEquals(0f, LuxScale.position(0f), 0f)
        assertEquals(1f, LuxScale.position(900f), 0f)
        assertEquals(30, LuxScale.level(LuxScale.position(30f)))
        assertEquals(5, LuxScale.level(0f))
        assertEquals(500, LuxScale.level(1f))
    }

    @Test fun darkIsBelowTheLevel() {
        assertEquals(true, LuxScale.isDark(3f, 30))
        assertEquals(false, LuxScale.isDark(30f, 30))
    }

    @Test fun parsesLuxHistory() {
        val h = parseLuxHistory(obj("""{"levels":[null,3.0,12],"on":[[0.1,0.2]]}"""))!!
        assertEquals(listOf(null, 3f, 12f), h.levels)
        assertEquals(listOf(0.1f to 0.2f), h.on)
        assertNull(parseLuxHistory(obj("""{"nope":1}""")))
    }

    @Test fun parsesPresence() {
        val m = parsePresence(
            obj("""{"lights":{"light.entrance":{"present":false,"off_in":12,"delay":30,"motion":true,"then":"dim","lux":["sensor.l"],"dark_lux":20,"sensors":["binary_sensor.m"]}}}"""),
            1000L,
        )!!
        val p = m.getValue("light.entrance")
        assertEquals(12, p.offIn); assertEquals(30, p.delay); assertEquals("dim", p.then); assertEquals(listOf("sensor.l"), p.lux); assertEquals(20, p.darkLux)
        assertNull(parsePresence(jsonOf("x" to 1), 0L))
    }

    @Test fun presenceWording() {
        val still = Presence(present = false, offIn = null, delay = 30, receivedAt = 0L)
        assertEquals("Nobody in", presenceLine(still, null))
        assertEquals("No motion", presenceLine(still.copy(motion = true), null))
        assertEquals("Someone's in", presenceLine(still.copy(present = true), null))
        assertEquals("Motion detected", presenceLine(still.copy(present = true, motion = true), null))
        assertEquals("Off in 12 s", presenceLine(still, 12))
        assertEquals("Dimming in 5 s", presenceLine(still.copy(then = "dim"), 5))
        assertEquals("Returning in 5 s", presenceLine(still.copy(then = "restore"), 5))
    }

    @Test fun countdownBarDrains() {
        val p = Presence(present = false, offIn = 30, delay = 30, receivedAt = 0L)
        assertEquals(1f, presenceFraction(p.copy(present = true), null), 0f)
        assertEquals(0.5f, presenceFraction(p, 15), 0f)
        assertEquals(0f, presenceFraction(p, null), 0f)
        assertEquals(20, p.remaining(10_000L))
        assertEquals(0, p.remaining(99_000L))
    }

    @Test fun liveSensorOverridesTheLastAnswer() {
        val p = Presence(present = false, offIn = null, delay = 30, receivedAt = 0L)
        assertEquals(true, withLive(p, true, null, 5_000L)!!.present)
        val gone = withLive(p.copy(present = true), false, 4_000L, 10_000L)!!
        assertEquals(false, gone.present); assertEquals(30, gone.offIn); assertEquals(4_000L, gone.receivedAt)
        // Long since cleared: the house's answer stands.
        assertEquals(p, withLive(p, false, 0L, 999_000L))
        assertNull(withLive(null, true, null, 0L))
    }
}
