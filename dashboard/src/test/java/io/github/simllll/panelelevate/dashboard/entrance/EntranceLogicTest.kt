package io.github.simllll.panelelevate.dashboard.entrance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntranceLogicTest {
    @Test
    fun footerFollowsCameraAndDoor() {
        assertEquals(
            listOf(FooterAction.LIVE_VIEW, FooterAction.UNLOCK, FooterAction.NOTIFICATIONS, FooterAction.CLIVE),
            footerActions(FooterState()),
        )
        assertEquals(FooterAction.CLOSE_VIEW, footerActions(FooterState(cameraExpanded = true))[0])
        assertEquals(FooterAction.ANSWER, footerActions(FooterState(ringing = true))[0])
        assertEquals(FooterAction.HANG_UP, footerActions(FooterState(ringing = true, onCall = true))[0])
        assertEquals(FooterAction.LOCK, footerActions(FooterState(doorUnlocked = true))[1])
    }

    @Test
    fun alarmAndDoorbellCloseSheets() {
        assertTrue(alarmHot("pending"))
        assertTrue(alarmHot("triggered"))
        assertFalse(alarmHot("armed_home"))
        assertTrue(shouldCloseSheets(false, true, false, false))
        assertFalse(shouldCloseSheets(true, true, false, false))
        assertTrue(shouldCloseSheets(false, false, false, true))
        assertFalse(shouldCloseSheets(false, false, true, true))
        assertFalse(shouldCloseSheets(false, false, false, false))
    }

    @Test
    fun ringingEndsWhenAnswered() {
        assertTrue(isRinging("on", false))
        assertFalse(isRinging("on", true))
        assertFalse(isRinging("off", false))
        assertFalse(isRinging(null, false))
    }

    @Test
    fun sliderSnapsToFivePercent() {
        assertEquals(5, snapPercent(0f))
        assertEquals(50, snapPercent(0.52f))
        assertEquals(55, snapPercent(0.53f))
        assertEquals(100, snapPercent(2f))
        assertEquals(0, snapPercent(0f, min = 0))
    }

    @Test
    fun brightnessConverts() {
        assertEquals(0, brightnessToPercent(null))
        assertEquals(100, brightnessToPercent(255))
        assertEquals(50, brightnessToPercent(128))
    }

    @Test
    fun pinEntry() {
        val p = PinEntry(4)
        assertNull(p.press('1'))
        assertNull(p.press('2'))
        assertNull(p.press('x'))
        assertNull(p.press('3'))
        assertEquals("1234", p.press('4'))
        assertNull(p.press('5'))
        p.backspace()
        assertEquals("123", p.digits)
        p.clear()
        assertEquals("", p.digits)
    }

    @Test
    fun labelsAndServices() {
        assertEquals("Open", doorLabel(true, false))
        assertEquals("Unlocked", doorLabel(false, true))
        assertEquals("Closed", doorLabel(null, false))
        assertEquals("alarm_arm_home", alarmService("Home"))
        assertEquals("alarm_disarm", alarmService("Disarm"))
        assertEquals("All quiet", houseHeadline("armed_home", false, false))
        assertEquals("Alarm", houseHeadline("triggered", false, false))
        assertEquals("Front door open", houseHeadline("disarmed", true, false))
    }

    @Test
    fun cliveMoodFollowsSatellite() {
        assertEquals(CliveMood.IDLE, cliveMood(null, false))
        assertEquals(CliveMood.IDLE, cliveMood("idle", false))
        assertEquals(CliveMood.LISTENING, cliveMood("listening", false))
        assertEquals(CliveMood.THINKING, cliveMood("processing", false))
        assertEquals(CliveMood.THINKING, cliveMood("idle", true))
        assertEquals(CliveMood.SPEAKING, cliveMood("responding", false))
    }
}
