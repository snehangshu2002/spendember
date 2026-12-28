package com.spendember.app.backup

import java.math.BigInteger
import java.security.SecureRandom
import java.text.Normalizer
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

// Plain Kotlin, so the JVM tests cover it.

const val PASSPHRASE_LENGTH = 10
const val PBKDF2_ROUNDS = 600_000
val ROUNDS_ALLOWED = 100_000..5_000_000

internal const val SALT_BYTES = 16
internal const val KEY_BYTES = 32

internal fun hmac(key: ByteArray): Mac =
    Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }

internal fun hmacOf(key: ByteArray, data: ByteArray): ByteArray = hmac(key).doFinal(data)

internal fun randomBytes(count: Int) = ByteArray(count).also { SecureRandom().nextBytes(it) }

/** Separate keys from the one data key, so that no key serves two purposes. */
internal fun payloadKey(dataKey: ByteArray) = hmacOf(dataKey, "spendember backup database".toByteArray())

internal fun checksumKey(dataKey: ByteArray) = hmacOf(dataKey, "spendember backup checksum".toByteArray())

/** The same characters typed two ways must give the same key. */
fun normalisedPassphrase(passphrase: String): String = Normalizer.normalize(passphrase, Normalizer.Form.NFC)

fun passphraseLength(passphrase: String): Int =
    normalisedPassphrase(passphrase).let { it.codePointCount(0, it.length) }

internal fun passphraseKey(passphrase: String, salt: ByteArray, rounds: Int): ByteArray {
    val spec = PBEKeySpec(normalisedPassphrase(passphrase).toCharArray(), salt, rounds, KEY_BYTES * 8)
    return try {
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    } finally {
        spec.clearPassword()
    }
}

/** The code is random, so it needs no slow stretching. */
internal fun codeKey(code: ByteArray, salt: ByteArray): ByteArray = hmacOf(salt, code)

/**
 * 128 random bits as 26 letters and digits in Crockford's base32, then two check characters, in groups of four.
 * The check characters are the number modulo 1021, a prime, which catches any one wrong character and any swap.
 */
object SpareCode {
    const val BYTES = 16
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private const val DATA = 26
    private const val LENGTH = 28
    private val PRIME = BigInteger.valueOf(1021)

    fun create(): ByteArray = randomBytes(BYTES)

    fun format(code: ByteArray): String {
        require(code.size == BYTES)
        val number = BigInteger(1, code)
        val check = number.mod(PRIME).toInt()
        val text = buildString {
            for (i in DATA - 1 downTo 0) append(ALPHABET[number.shiftRight(i * 5).toInt() and 31])
            append(ALPHABET[check shr 5])
            append(ALPHABET[check and 31])
        }
        return text.chunked(4).joinToString("-")
    }

    /** As typed: any case, with or without spaces and dashes, and with O, I or L for the digits they look like. */
    fun clean(typed: String): String = typed.uppercase()
        .filterNot { it.isWhitespace() || it == '-' }
        .replace('O', '0').replace('I', '1').replace('L', '1')

    /** Null when this is not a whole, correctly typed code. */
    fun parse(typed: String): ByteArray? {
        val text = clean(typed)
        if (text.length != LENGTH) return null
        val digits = text.map { ALPHABET.indexOf(it) }
        if (digits.any { it < 0 }) return null
        val number = digits.take(DATA).fold(BigInteger.ZERO) { sum, digit -> sum.shiftLeft(5).or(digit.toBigInteger()) }
        if (number.bitLength() > BYTES * 8) return null
        if (number.mod(PRIME).toInt() != digits[DATA] * 32 + digits[DATA + 1]) return null
        val bytes = number.toByteArray()
        val code = ByteArray(BYTES)
        val length = minOf(bytes.size, BYTES)
        bytes.copyInto(code, BYTES - length, bytes.size - length)
        return code
    }
}

/**
 * The two keys that lock a backup's data key, with the salts that made them. They are kept on the phone, so
 * that a later backup needs no typing. The passphrase and the code themselves are never kept.
 */
class LockKeys(
    val rounds: Int,
    val passphraseSalt: ByteArray,
    val passphraseKey: ByteArray,
    val codeSalt: ByteArray,
    val codeKey: ByteArray,
) {
    fun serialize(): String = (listOf(rounds.toString()) +
        listOf(passphraseSalt, passphraseKey, codeSalt, codeKey).map { Base64.getEncoder().encodeToString(it) })
        .joinToString("\n")

    companion object {
        fun create(passphrase: String, code: ByteArray, rounds: Int = PBKDF2_ROUNDS): LockKeys {
            require(passphraseLength(passphrase) >= PASSPHRASE_LENGTH)
            val passphraseSalt = randomBytes(SALT_BYTES)
            val codeSalt = randomBytes(SALT_BYTES)
            return LockKeys(
                rounds, passphraseSalt, passphraseKey(passphrase, passphraseSalt, rounds), codeSalt, codeKey(code, codeSalt),
            )
        }

        fun parse(saved: String): LockKeys? = runCatching {
            val lines = saved.split("\n")
            val bytes = lines.drop(1).map { Base64.getDecoder().decode(it) }
            require(bytes.map { it.size } == listOf(SALT_BYTES, KEY_BYTES, SALT_BYTES, KEY_BYTES))
            LockKeys(lines[0].toInt(), bytes[0], bytes[1], bytes[2], bytes[3])
        }.getOrNull()
    }
}
