package com.yaksh.thali.log

import java.io.File
import java.io.IOException

/**
 * Swaps the live log DB for a backup's copy so the user is never left without a log: the copy is
 * checked beside the live file first, the live file is set aside (not overwritten) until the copy
 * has opened, and any failure puts it back as it was.
 *
 * Plain files and two seams, so JVM tests run it on sqlite-jdbc (LogRestoreTest): `inspect` reads
 * a candidate DB read-only, `open` opens the live DB (upgrading it through [LogSchema]) and returns
 * how many entries it holds. [MealLog] passes Android's SQLite and holds every reader and writer off
 * while [swap] runs.
 */
object LogRestore {

    /** What `inspect` reads from a DB file. [entries] is -1 without an entries table; [intact]: quick_check said ok. */
    class Info(val version: Int, val tables: Set<String>, val entries: Long, val intact: Boolean)

    /** A restore that didn't happen, with a sentence to show. The live log is as it was. */
    class Failed(message: String, cause: Throwable? = null) : Exception(message, cause)

    /** Files SQLite keeps beside a DB. They travel with it: a stale WAL must never meet another DB. */
    private val SIDECARS = listOf("-journal", "-wal", "-shm")

    /** Tables a log of [version] must hold: each arrived with its schema step, and none is ever dropped. */
    fun requiredTables(version: Int): Set<String> = buildSet {
        add(LogSchema.ENTRIES)
        if (version >= 2) add(LogSchema.MY_FOODS)
        if (version >= 3) add(LogSchema.WEIGHTS)
        if (version >= 5) add(LogSchema.WATER)
    }

    /** Throws [Failed] unless [info] is a log this app can take. */
    fun validate(info: Info) {
        when {
            info.version > LogSchema.VERSION -> throw Failed("That backup is from a newer Scoopful. Update the app first.")
            info.version < 1 -> throw Failed("That file isn't a Scoopful log.")
            !info.intact -> throw Failed("That backup's log is damaged.")
        }
        val missing = requiredTables(info.version) - info.tables
        if (missing.isNotEmpty()) throw Failed("That backup's log is damaged (no ${missing.sorted().joinToString()}).")
    }

    /**
     * Replaces [live] with a copy of [incoming] (left where it is). [close] closes the live DB;
     * [open] reopens it afterwards. Throws [Failed] with the live log unchanged on any failure.
     */
    fun swap(incoming: File, live: File, inspect: (File) -> Info, open: () -> Long, close: () -> Unit) {
        val temp = sibling(live, ".restore")
        val bak = sibling(live, ".bak")
        deleteWithSidecars(temp)

        // 1. A copy beside the live file (same directory, so the renames below are atomic), checked.
        try {
            incoming.copyTo(temp, overwrite = true)
        } catch (e: IOException) {
            deleteWithSidecars(temp)
            throw Failed("Couldn't copy that backup. Your log is unchanged.", e)
        }
        val info = try {
            inspect(temp).also { validate(it) }
        } catch (e: Exception) {
            deleteWithSidecars(temp)
            throw e as? Failed ?: Failed("That backup's log is damaged.", e)
        }
        SIDECARS.forEach { File(temp.path + it).delete() }   // a read-only look may leave an empty -shm

        // 2. The live log is set aside, never overwritten, until the copy has opened.
        close()
        deleteWithSidecars(bak)
        val hadLive = live.exists()
        if (hadLive && !move(live, bak)) {
            deleteWithSidecars(temp)
            throw Failed("Couldn't set your log aside to restore. It's unchanged.")
        }
        if (!move(temp, live)) {
            if (hadLive) move(bak, live)
            deleteWithSidecars(temp)
            throw Failed("Couldn't put the backup in place. Your log is unchanged.")
        }

        // 3. Open (and upgrade) it. Fewer entries than checked means SQLite started an empty DB instead.
        val opened = try {
            open()
        } catch (e: Exception) {
            rollBack(live, bak, hadLive, close)
            throw Failed("Couldn't open that backup's log. Your log is unchanged.", e)
        }
        if (opened != info.entries) {
            rollBack(live, bak, hadLive, close)
            throw Failed("That backup's log is damaged. Your log is unchanged.")
        }
        deleteWithSidecars(bak)
    }

    /** A restore cut off between its two renames left the log only in the .bak: put it back. */
    fun recover(live: File) {
        val bak = sibling(live, ".bak")
        if (!live.exists() && bak.exists()) move(bak, live)
    }

    private fun rollBack(live: File, bak: File, hadLive: Boolean, close: () -> Unit) {
        runCatching(close)
        deleteWithSidecars(live)
        if (hadLive) move(bak, live)
    }

    private fun sibling(live: File, suffix: String) = File(live.absoluteFile.parentFile, live.name + suffix)

    private fun deleteWithSidecars(f: File) {
        f.delete()
        SIDECARS.forEach { File(f.path + it).delete() }
    }

    /** Renames [from] and its sidecars to [to]'s names, all or none. Sidecars first, so none is left behind. */
    private fun move(from: File, to: File): Boolean {
        val pairs = (SIDECARS.map { File(from.path + it) to File(to.path + it) } + (from to to)).filter { it.first.exists() }
        val done = mutableListOf<Pair<File, File>>()
        for (p in pairs) {
            if (p.first.renameTo(p.second)) {
                done += p
            } else {
                done.asReversed().forEach { (a, b) -> b.renameTo(a) }
                return false
            }
        }
        return true
    }
}
