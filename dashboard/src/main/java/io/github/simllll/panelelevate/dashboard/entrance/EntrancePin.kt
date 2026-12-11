package io.github.simllll.panelelevate.dashboard.entrance

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * The house PIN (6 digits) is never stored as plain text. The Clive Admin app writes a salted
 * PBKDF2 hash to a Home Assistant text helper (`pin_hash_entity`); the panel reads that string and
 * checks what was typed against it, on the panel. The format is
 *
 *     pbkdf2-sha256$<iterations>$<salt hex>$<hash hex>
 *
 * Reference implementations for the admin app (same result):
 * - Python: `hashlib.pbkdf2_hmac("sha256", pin.encode(), salt, iterations).hex()`
 * - Kotlin: [PinHash.create]
 *
 * A 6-digit PIN has only a million values, so a hash cannot make it strong against someone who
 * can read the helper: keep that helper visible to admins only, and treat the PBKDF2 cost as a
 * speed bump, not a guarantee. The panel also locks out after repeated wrong codes ([PinThrottle]).
 */
object PinHash {
    const val SCHEME = "pbkdf2-sha256"
    const val PIN_LENGTH = 6
    const val DEFAULT_ITERATIONS = 250_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16

    fun create(pin: String, salt: ByteArray = randomSalt(), iterations: Int = DEFAULT_ITERATIONS): String {
        require(isValidPin(pin)) { "PIN must be $PIN_LENGTH digits" }
        return listOf(SCHEME, iterations.toString(), salt.toHex(), derive(pin, salt, iterations).toHex()).joinToString("$")
    }

    /** True if [pin] matches [stored]; false for a malformed or empty [stored] (no PIN set). Constant-time compare. */
    fun verify(pin: String, stored: String?): Boolean {
        val parts = stored?.trim()?.split('$') ?: return false
        if (parts.size != 4 || parts[0] != SCHEME) return false
        val iterations = parts[1].toIntOrNull()?.takeIf { it in 1..5_000_000 } ?: return false
        val salt = parts[2].fromHex() ?: return false
        val expected = parts[3].fromHex() ?: return false
        if (!isValidPin(pin) || expected.isEmpty()) return false
        return MessageDigest.isEqual(derive(pin, salt, iterations), expected)
    }

    /** True while [stored] looks like a hash this panel can check. */
    fun isSet(stored: String?): Boolean = stored?.trim()?.startsWith("$SCHEME$") == true

    fun isValidPin(pin: String): Boolean = pin.length == PIN_LENGTH && pin.all { it in '0'..'9' }

    fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, iterations, KEY_BITS)).encoded

    private fun randomSalt(): ByteArray = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun String.fromHex(): ByteArray? {
        if (length % 2 != 0) return null
        return try {
            ByteArray(length / 2) { i -> substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        } catch (_: NumberFormatException) {
            null
        }
    }
}

/** After [maxFailures] wrong codes in a row the keypad locks for [lockMs]; a right code resets the count. */
class PinThrottle(private val maxFailures: Int = 5, private val lockMs: Long = 60_000L) {
    private var failures = 0
    private var lockedUntil = 0L

    /** Milliseconds left of the lockout, 0 if the keypad may be used. */
    fun lockedFor(now: Long): Long = (lockedUntil - now).coerceAtLeast(0L)

    fun record(ok: Boolean, now: Long) {
        if (ok) {
            failures = 0
            lockedUntil = 0L
        } else if (++failures >= maxFailures) {
            failures = 0
            lockedUntil = now + lockMs
        }
    }
}
