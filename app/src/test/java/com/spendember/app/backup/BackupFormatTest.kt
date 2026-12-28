package com.spendember.app.backup

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val PASSPHRASE = "a long passphrase é"
private const val ROUNDS = 100_000

class BackupFormatTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val payload = ByteArray(200_000) { (it * 31).toByte() }

    companion object {
        private val code = ByteArray(SpareCode.BYTES) { (it * 17 + 3).toByte() }
        private val dataKey = ByteArray(32) { (it + 1).toByte() }
        private lateinit var keys: LockKeys

        @BeforeClass
        @JvmStatic
        fun makeKeys() {
            keys = LockKeys.create(PASSPHRASE, code, ROUNDS)
        }
    }

    private fun backup(): ByteArray {
        val file: File = folder.newFile().apply { writeBytes(payload) }
        return ByteArrayOutputStream().also { BackupFormat.write(it, file, 3, 1234L, keys, dataKey) }.toByteArray()
    }

    private fun header(bytes: ByteArray) = BackupFormat.readHeader(bytes.inputStream())

    private fun problem(block: () -> Unit) = assertThrows(BackupException::class.java) { block() }.problem

    private fun verify(bytes: ByteArray) = BackupFormat.verify(bytes.inputStream(), dataKey)

    @Test
    fun roundTripsThroughBothLocks() {
        val bytes = backup()
        val header = header(bytes)

        assertEquals(3, header.schemaVersion)
        assertEquals(1234L, header.createdAt)
        assertEquals(payload.size.toLong(), header.payloadLength)
        assertArrayEquals(dataKey, header.unlockWithPassphrase(PASSPHRASE))
        assertArrayEquals(dataKey, header.unlockWithCode(SpareCode.format(code)))
        // The same letter typed as two characters.
        assertArrayEquals(dataKey, header.unlockWithPassphrase("a long passphrase é"))
        val copied = ByteArrayOutputStream()
        BackupFormat.verify(bytes.inputStream(), dataKey, copied)
        assertArrayEquals(payload, copied.toByteArray())
    }

    @Test
    fun wrongPassphraseOrCodeIsRefused() {
        val header = header(backup())

        assertEquals(BackupException.Problem.WRONG_SECRET, problem { header.unlockWithPassphrase("another passphrase") })
        assertEquals(
            BackupException.Problem.WRONG_SECRET,
            problem { header.unlockWithCode(SpareCode.format(ByteArray(SpareCode.BYTES))) },
        )
        assertEquals(BackupException.Problem.WRONG_SECRET, problem { header.unlockWithCode("not a code") })
    }

    @Test
    fun savedKeysComeBack() {
        val parsed = LockKeys.parse(keys.serialize())!!

        assertEquals(ROUNDS, parsed.rounds)
        assertArrayEquals(keys.passphraseKey, parsed.passphraseKey)
        assertArrayEquals(keys.codeKey, parsed.codeKey)
        assertNull(LockKeys.parse("nonsense"))
    }

    @Test
    fun eachBackupUsesNewNonces() {
        assertNotEquals(backup().toList(), backup().toList())
    }

    @Test
    fun aCodeMayBeTypedInManyWays() {
        val text = SpareCode.format(code)

        assertEquals(List(7) { 4 }, text.split("-").map { it.length })
        for (typed in listOf(text, text.lowercase(), text.replace("-", ""), text.replace("-", " "), "  $text ")) {
            assertArrayEquals(typed, code, SpareCode.parse(typed))
        }
        val zero = SpareCode.format(ByteArray(SpareCode.BYTES))
        assertArrayEquals(ByteArray(SpareCode.BYTES), SpareCode.parse(zero.replace('0', 'O')))
        val one = ByteArray(SpareCode.BYTES).also { it[15] = 1 }
        val ones = SpareCode.format(one)
        assertArrayEquals(one, SpareCode.parse(ones.replace('1', 'l')))
        assertArrayEquals(one, SpareCode.parse(ones.replace('1', 'I')))
        repeat(200) {
            val random = SpareCode.create()
            assertArrayEquals(random, SpareCode.parse(SpareCode.format(random)))
        }
    }

    @Test
    fun theCheckCharactersCatchEverySlipOfOneCharacterOrTwoSwapped() {
        val text = SpareCode.format(code).replace("-", "")
        for (i in text.indices) {
            for (other in "0123456789ABCDEFGHJKMNPQRSTVWXYZ") {
                if (other != text[i]) assertNull(SpareCode.parse(text.replaceRange(i, i + 1, other.toString())))
            }
        }
        for (i in 0 until 25) {
            if (text[i] != text[i + 1]) assertNull(SpareCode.parse(text.replaceRange(i, i + 2, "${text[i + 1]}${text[i]}")))
        }
        assertNull(SpareCode.parse(text.dropLast(1)))
        assertNull(SpareCode.parse(text + "0"))
        assertNull(SpareCode.parse(text.replaceRange(0, 1, "U")))
    }

    @Test
    fun aCutFileIsSaidToBeCut() {
        val bytes = backup()

        for (length in listOf(20, BackupFormat.HEADER - 1, BackupFormat.HEADER, bytes.size - 33, bytes.size - 1)) {
            assertEquals("$length", BackupException.Problem.CUT_OFF, problem { verify(bytes.copyOf(length)) })
        }
        assertEquals(BackupException.Problem.NOT_A_BACKUP, problem { verify(ByteArray(0)) })
        assertEquals(BackupException.Problem.NOT_A_BACKUP, problem { verify("a shopping list".toByteArray()) })
    }

    @Test
    fun aChangedByteAnywhereIsRefused() {
        val bytes = backup()
        val places = (0 until BackupFormat.HEADER) + listOf(BackupFormat.HEADER, bytes.size / 2, bytes.size - 1)

        for (place in places) {
            val changed = bytes.clone().also { it[place] = (it[place].toInt() xor 1).toByte() }
            val found = problem { verify(changed) }
            val expected = when (place) {
                in 0..7 -> BackupException.Problem.NOT_A_BACKUP
                // The format version: 1 becomes 0, which is not newer.
                in 8..11 -> if (place == 11) BackupException.Problem.DAMAGED else BackupException.Problem.NEWER
                else -> BackupException.Problem.DAMAGED
            }
            assertEquals("byte $place", expected, found)
        }
        assertEquals(BackupException.Problem.DAMAGED, problem { verify(bytes + 0) })
    }

    /** The header's numbers are changed and its hash made to match, as someone could on purpose. */
    private fun forged(change: ByteBuffer.() -> Unit): ByteArray {
        val bytes = backup()
        ByteBuffer.wrap(bytes).change()
        val end = BackupFormat.HEADER - 32
        MessageDigest.getInstance("SHA-256").digest(bytes.copyOf(end)).copyInto(bytes, end)
        return bytes
    }

    @Test
    fun numbersOutOfBoundsAreNeverUsed() {
        val damaged = BackupException.Problem.DAMAGED
        assertEquals(damaged, problem { header(forged { putInt(32, 99_999) }) })
        assertEquals(damaged, problem { header(forged { putInt(32, 5_000_001) }) })
        assertEquals(damaged, problem { header(forged { putInt(32, -1) }) })
        assertEquals(damaged, problem { header(forged { putLong(24, 0) }) })
        assertEquals(damaged, problem { header(forged { putLong(24, -5) }) })
        assertEquals(damaged, problem { header(forged { putLong(24, Long.MAX_VALUE) }) })
        assertEquals(damaged, problem { header(forged { putInt(12, 0) }) })
        assertEquals(damaged, problem { header(forged { putInt(8, 0) }) })
        assertEquals(BackupException.Problem.NEWER, problem { header(forged { putInt(8, 2) }) })
        // A header that was rewritten passes its own hash, but not the checksum at the end.
        assertEquals(damaged, problem { verify(forged { putLong(16, 99) }) })
    }

    @Test
    fun aPassphraseIsCountedByCharacters() {
        assertEquals(10, passphraseLength("abcdefghié"))
    }
}
