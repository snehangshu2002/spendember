package com.spendember.app.backup

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private class Died : Exception()

/** The process is stopped after every step in turn, and the next start must still find one whole ledger. */
class DatabaseSwapTest {
    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var live: File

    private fun file(suffix: String) = File(live.path + suffix)

    private fun text(file: File) = if (file.exists()) file.readText() else null

    private fun start() {
        live = File(folder.newFolder(), "ledger.db")
        live.writeText("old")
        file("-wal").writeText("old wal")
        file("-shm").writeText("old shm")
    }

    /** Runs [action] so that it dies after its [at]th step. False when it has fewer steps. */
    private fun dies(at: Int, action: (DatabaseSwap) -> Unit): Boolean {
        var steps = 0
        return try {
            action(DatabaseSwap(live) { if (++steps == at) throw Died() })
            false
        } catch (e: Died) {
            true
        }
    }

    private fun everyStep(prepare: () -> Unit, action: (DatabaseSwap) -> Unit, check: (Int) -> Unit) {
        var at = 1
        while (true) {
            start()
            prepare()
            val died = dies(at, action)
            // The next start.
            DatabaseSwap(live).run(newKeys())
            check(at)
            if (!died) break
            at++
        }
        assertTrue("Nothing was stopped", at > 1)
    }

    private fun pendingKey() = File(live.parentFile, "key.2.pending")

    private fun finalKey() = File(live.parentFile, "key.2")

    private fun newKeys() = if (pendingKey().exists()) listOf(pendingKey() to finalKey()) else emptyList()

    private fun restore(swap: DatabaseSwap, lostKey: Int = 0) {
        swap.prepare(lostKey > 0)
        if (lostKey > 0) pendingKey().writeText("new key")
        swap.stagedTemporary.writeText("new")
        swap.stage(RestoreNote(42, lostKey))
        swap.run(newKeys())
    }

    private fun assertOld(at: Int) {
        assertEquals("step $at", "old", text(live))
        assertEquals("step $at", "old wal", text(file("-wal")))
    }

    private fun assertNewWithoutSideFiles(at: Int) {
        assertEquals("step $at", "new", text(live))
        assertFalse("step $at", file("-wal").exists())
        assertFalse("step $at", file("-shm").exists())
        assertFalse("step $at", file(".restore").exists())
    }

    @Test
    fun aRestoreStoppedAnywhereLeavesOneWholeLedger() = everyStep({}, { restore(it) }) { at ->
        val swap = DatabaseSwap(live)
        if (text(live) == "old") {
            assertOld(at)
            assertEquals("step $at", null, swap.restored())
        } else {
            assertNewWithoutSideFiles(at)
            assertEquals("step $at", "old", text(swap.before))
            assertEquals("step $at", "old wal", text(File(swap.before.path + "-wal")))
            assertEquals("step $at", RestoreNote(42, 0), swap.restored())
            assertTrue("step $at", swap.canGoBack)
        }
    }

    @Test
    fun onceStagedARestoreIsAlwaysFinished() {
        val staged = {
            DatabaseSwap(live).run {
                prepare(false)
                stagedTemporary.writeText("new")
                stage(RestoreNote(42, 0))
            }
        }
        everyStep(staged, { it.run() }) { at ->
            assertNewWithoutSideFiles(at)
            assertEquals("step $at", "old", text(DatabaseSwap(live).before))
            assertEquals("step $at", "old wal", text(File(DatabaseSwap(live).before.path + "-wal")))
        }
    }

    @Test
    fun theNewKeyArrivesTogetherWithItsDatabase() = everyStep({}, { restore(it, lostKey = 2) }) { at ->
        val swap = DatabaseSwap(live)
        if (text(live) == "old") {
            assertOld(at)
            assertFalse("step $at", finalKey().exists())
        } else {
            assertNewWithoutSideFiles(at)
            assertEquals("step $at", "new key", text(finalKey()))
            assertEquals("step $at", "old", text(swap.lost(2)))
            assertEquals("step $at", "old wal", text(File(swap.lost(2).path + "-wal")))
            assertFalse("step $at", swap.canGoBack)
            swap.keep()
            assertEquals("step $at", "old", text(swap.lost(2)))
        }
    }

    @Test
    fun goingBackStoppedAnywhereLeavesOneWholeLedger() {
        val restored = {
            restore(DatabaseSwap(live))
            // What the app writes while it is in use.
            file("-wal").writeText("new wal")
            file("-shm").writeText("new shm")
        }
        everyStep(restored, {
            it.requestGoBack()
            it.run()
        }) { at ->
            val swap = DatabaseSwap(live)
            if (text(live) == "new") {
                assertEquals("step $at", "new wal", text(file("-wal")))
                assertTrue("step $at", swap.canGoBack)
            } else {
                assertOld(at)
                assertFalse("step $at", file("-shm").exists())
                assertFalse("step $at", swap.before.exists())
                assertEquals("step $at", null, swap.restored())
            }
        }
    }

    @Test
    fun keepingStoppedAnywhereLeavesTheRestoredLedger() {
        var at = 1
        while (true) {
            start()
            restore(DatabaseSwap(live))
            val died = dies(at) { it.keep() }
            DatabaseSwap(live).run()
            assertEquals("new", text(live))
            // Tapped again, if the card is still there.
            DatabaseSwap(live).keep()
            assertEquals(null, DatabaseSwap(live).restored())
            assertFalse(DatabaseSwap(live).before.exists())
            assertFalse(File(DatabaseSwap(live).before.path + "-wal").exists())
            if (!died) break
            at++
        }
    }

    @Test
    fun anAbandonedRestoreIsClearedAway() {
        start()
        val swap = DatabaseSwap(live)
        swap.stagedTemporary.writeText("half")
        File(swap.before.path + "-wal").writeText("stray")

        assertFalse(swap.run())
        swap.prepare(false)

        assertFalse(swap.stagedTemporary.exists())
        assertFalse(File(swap.before.path + "-wal").exists())
        assertEquals("old", text(live))
    }
}
