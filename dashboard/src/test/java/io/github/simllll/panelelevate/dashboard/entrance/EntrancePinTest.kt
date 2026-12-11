package io.github.simllll.panelelevate.dashboard.entrance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EntrancePinTest {
    @Test
    fun pbkdf2MatchesKnownVector() {
        // RFC 7914 / widely published PBKDF2-HMAC-SHA256 vector: "password", "salt", 1 iteration, 32 bytes.
        val key = PinHash.derive("password", "salt".toByteArray(), 1)
        assertEquals("120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b", key.joinToString("") { "%02x".format(it) })
    }

    @Test
    fun createdHashVerifies() {
        val stored = PinHash.create("123456", ByteArray(16) { it.toByte() }, iterations = 1_000)
        assertTrue(stored.startsWith("pbkdf2-sha256\$1000\$"))
        assertFalse(stored.contains("123456"))
        assertTrue(PinHash.verify("123456", stored))
        assertFalse(PinHash.verify("123457", stored))
        assertFalse(PinHash.verify("12345", stored))
    }

    @Test
    fun saltsDiffer() {
        assertFalse(PinHash.create("123456", iterations = 1_000) == PinHash.create("123456", iterations = 1_000))
    }

    @Test
    fun malformedOrMissingNeverMatches() {
        assertFalse(PinHash.verify("123456", null))
        assertFalse(PinHash.verify("123456", ""))
        assertFalse(PinHash.verify("123456", "unknown"))
        assertFalse(PinHash.verify("123456", "pbkdf2-sha256\$x\$00\$00"))
        assertFalse(PinHash.verify("123456", "pbkdf2-sha256\$1000\$zz\$00"))
        assertFalse(PinHash.isSet("unavailable"))
        assertTrue(PinHash.isSet(PinHash.create("000000", iterations = 10)))
    }

    @Test
    fun onlySixDigitsAreValid() {
        assertTrue(PinHash.isValidPin("000000"))
        assertFalse(PinHash.isValidPin("1234"))
        assertFalse(PinHash.isValidPin("12345a"))
    }

    @Test
    fun throttleLocksAfterFiveWrongCodes() {
        val t = PinThrottle(maxFailures = 5, lockMs = 60_000)
        repeat(4) { t.record(false, 1_000) }
        assertEquals(0L, t.lockedFor(1_000))
        t.record(false, 1_000)
        assertEquals(60_000L, t.lockedFor(1_000))
        assertEquals(10_000L, t.lockedFor(51_000))
        assertEquals(0L, t.lockedFor(70_000))
        t.record(true, 70_000)
        repeat(4) { t.record(false, 70_000) }
        assertEquals(0L, t.lockedFor(70_000))
    }
}
