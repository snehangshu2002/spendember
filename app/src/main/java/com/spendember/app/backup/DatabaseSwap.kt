package com.spendember.app.backup

import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardOpenOption

/** A restore the user has not yet said is right. [lostKey] is 0, or the number of the key made for it. */
data class RestoreNote(val backupAt: Long, val lostKey: Int)

/**
 * Puts a restored database in place of the live one, using file renames only.
 *
 * [run] is called before the database or its key is touched. The process may die between any two steps:
 * what is on disk always says how far it got, and running again finishes it. A -wal file only ever moves
 * with its own database, and no database is opened while a swap is unfinished.
 *
 * [step] is called after each change to a file, so that tests can stop there.
 */
class DatabaseSwap(private val live: File, private val step: () -> Unit = {}) {
    /** The restored database. Its appearance is the moment the restore is decided. */
    private val staged = beside(".restore")

    /** Where the restored database is written before it is complete. */
    val stagedTemporary = beside(".restore.tmp")

    /** The database from before the last restore. */
    val before = beside(".before")

    /** The database whose key was lost, one for each such restore. Nothing ever deletes it. */
    fun lost(key: Int) = beside(".lost$key")

    private val note = beside(".restored")
    private val pendingNote = beside(".restored.pending")
    private val goBackMarker = beside(".goback")

    private fun beside(suffix: String) = File(live.path + suffix)

    val canGoBack: Boolean get() = before.exists() && read(note)?.lostKey == 0

    /** Null when there is nothing to ask about. */
    fun restored(): RestoreNote? = if (staged.exists()) null else read(note)

    /** Clears what an abandoned restore left behind. Call before writing [stagedTemporary]. */
    fun prepare(lostKey: Boolean) {
        check(!staged.exists() && !goBackMarker.exists())
        listOf("", "-wal", "-shm", "-journal").forEach { delete(File(stagedTemporary.path + it)) }
        delete(pendingNote)
        // An unreadable database may have an older one beside it, which is left alone.
        if (!lostKey) deleteBefore()
    }

    /** Decides the restore. From here on, [run] finishes it, now or at the next start. */
    fun stage(restore: RestoreNote) {
        sync(stagedTemporary)
        FileOutputStream(pendingNote).use {
            it.write("${restore.backupAt}\n${restore.lostKey}".toByteArray())
            it.fd.sync()
        }
        step()
        move(stagedTemporary, staged)
    }

    /**
     * Finishes what was decided. [newKeys] are a new key's files, each with the name it gets together with the
     * restored database. Returns true when the live database is a different one now.
     */
    @Synchronized
    fun run(newKeys: List<Pair<File, File>> = emptyList()): Boolean = synchronized(LOCK) {
        if (goBackMarker.exists()) {
            finishGoingBack()
            return true
        }
        if (!staged.exists()) return false
        newKeys.forEach { (pending, final) -> move(pending, final) }
        move(pendingNote, note)
        val lostKey = read(note)?.lostKey ?: 0
        val old = if (lostKey > 0) lost(lostKey) else before
        // The side files go first. While [staged] exists, [live] can only be the old database.
        move(side(live, "-wal"), side(old, "-wal"))
        move(side(live, "-journal"), side(old, "-journal"))
        move(live, old)
        delete(side(live, "-shm"))
        move(staged, live)
        true
    }

    /** Decides to have the database from before the restore back. [run] does it. */
    fun requestGoBack() {
        check(canGoBack)
        FileOutputStream(goBackMarker).use { it.fd.sync() }
        step()
    }

    private fun finishGoingBack() {
        if (before.exists()) {
            // Both exist only while the restored one is still in place.
            if (live.exists()) {
                listOf("-wal", "-shm", "-journal").forEach { delete(side(live, it)) }
                delete(live)
            }
            move(side(before, "-wal"), side(live, "-wal"))
            move(side(before, "-journal"), side(live, "-journal"))
            delete(side(before, "-shm"))
            move(before, live)
        }
        delete(note)
        delete(goBackMarker)
    }

    /** The user is happy with the restore. */
    fun keep() {
        // After a lost key, whatever lies beside the database is left alone.
        if (read(note)?.lostKey == 0) deleteBefore()
        delete(note)
    }

    private fun deleteBefore() {
        // The database first: without it going back is no longer offered.
        delete(before)
        listOf("-wal", "-shm", "-journal").forEach { delete(side(before, it)) }
    }

    private fun side(database: File, suffix: String) = File(database.path + suffix)

    private fun read(file: File): RestoreNote? = runCatching {
        val (at, key) = file.readText().split("\n")
        RestoreNote(at.toLong(), key.toInt())
    }.getOrNull()

    private fun move(from: File, to: File) {
        if (!from.exists()) return
        Files.move(from.toPath(), to.toPath(), ATOMIC_MOVE)
        syncDirectory(to)
        step()
    }

    private fun delete(file: File) {
        if (Files.deleteIfExists(file.toPath())) step()
    }

    private fun sync(file: File) = RandomAccessFile(file, "rw").use { it.fd.sync() }

    /** Makes a rename last through a power cut. Not every system allows it. */
    private fun syncDirectory(of: File) {
        val directory = of.absoluteFile.parentFile ?: return
        runCatching { FileChannel.open(directory.toPath(), StandardOpenOption.READ).use { it.force(true) } }
    }

    private companion object {
        val LOCK = Any()
    }
}
