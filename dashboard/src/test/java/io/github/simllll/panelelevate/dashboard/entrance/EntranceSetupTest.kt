package io.github.simllll.panelelevate.dashboard.entrance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EntranceSetupTest {
    @Test fun stepsFollowWhatThePanelCanDo() {
        assertEquals(listOf(SetupStep.WELCOME, SetupStep.DONE), setupSteps(SetupCaps(false, false, false)))
        assertEquals(
            listOf(SetupStep.WELCOME, SetupStep.PAIR, SetupStep.PIN, SetupStep.AUDIO, SetupStep.DONE),
            setupSteps(SetupCaps(true, true, true)),
        )
        assertEquals(listOf(SetupStep.WELCOME, SetupStep.PIN, SetupStep.DONE), setupSteps(SetupCaps(false, true, false)))
    }

    @Test fun setupRunsOnlyUntilDone() {
        assertTrue(needsSetup(false))
        assertFalse(needsSetup(true))
    }

    @Test fun navigationStaysInRange() {
        assertEquals(1, stepAfter(0, 4, true))
        assertEquals(3, stepAfter(3, 4, true))
        assertEquals(0, stepAfter(0, 4, false))
        assertEquals(0, stepAfter(0, 0, true))
    }

    @Test fun statusLines() {
        assertEquals("Paired as Entrance", pairStatus("Entrance", "123456"))
        assertEquals("Waiting to be paired", pairStatus(null, "123456"))
        assertEquals("Not paired yet", pairStatus(null, null))
        assertEquals("House PIN is set", pinStatus(true))
        assertTrue(pinStatus(false).contains("Clive Admin"))
    }
}
