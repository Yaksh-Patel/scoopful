package com.yaksh.thali.backup

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.core.content.FileProvider
import com.yaksh.thali.AppGraph
import com.yaksh.thali.log.LogRestore
import com.yaksh.thali.log.LogSchema
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Backup, restore and CSV export (chunk 33), on the files the user picks (the system file picker:
 * no storage permission). A restore is checked before anything is touched, and asked about.
 */
class BackupService(private val context: Context) {
    private val graph = AppGraph.get(context)

    /** What a picked backup holds, checked and ready to restore once the user says so. */
    data class Checked(val created: LocalDateTime, val entries: Int, val first: LocalDate?, val last: LocalDate?, internal val db: File, internal val prefs: Map<String, Map<String, Any?>>)

    /** Writes a backup to [uri]; returns how many entries it holds. */
    suspend fun backup(uri: Uri): Int = withContext(Dispatchers.IO) {
        val snap = File(context.cacheDir, "backup-${System.nanoTime()}.db")
        try {
            val entries = graph.log.snapshot(snap)
            val prefs = Backup.PREFS.associateWith { name -> context.getSharedPreferences(name, Context.MODE_PRIVATE).all.toMap() }
            val manifest = Backup.Manifest(Backup.FORMAT, LocalDateTime.now().withNano(0), LogSchema.VERSION, entries, versionName())
            val out = context.contentResolver.openOutputStream(uri, "wt") ?: error("can't write there")
            out.use { o -> snap.inputStream().use { Backup.write(o, manifest, it, prefs) } }
            entries
        } finally {
            snap.delete()
        }
    }

    /** Reads and checks [uri] without changing anything. Throws [Backup.BadBackup] with a sentence to show. */
    suspend fun check(uri: Uri): Checked = withContext(Dispatchers.IO) {
        val input = context.contentResolver.openInputStream(uri) ?: throw Backup.BadBackup("Couldn't open that file.")
        val contents = input.use { Backup.read(it, LogSchema.VERSION) }
        val db = File(context.cacheDir, "restore.db").apply { delete(); writeBytes(contents.db) }
        try {
            SQLiteDatabase.openDatabase(db.path, null, SQLiteDatabase.OPEN_READONLY).use { d ->
                if (d.version > LogSchema.VERSION) throw Backup.BadBackup("That backup is from a newer Scoopful. Update the app first.")
                d.rawQuery("SELECT count(*), min(day), max(day) FROM ${LogSchema.ENTRIES}", null).use { c ->
                    c.moveToFirst()
                    Checked(
                        contents.manifest.created, c.getInt(0),
                        c.getString(1)?.let(LocalDate::parse), c.getString(2)?.let(LocalDate::parse), db, contents.prefs,
                    )
                }
            }
        } catch (e: Backup.BadBackup) {
            db.delete(); throw e
        } catch (e: Exception) {
            db.delete(); throw Backup.BadBackup("That backup's log is damaged.")
        }
    }

    /**
     * Replaces this phone's log and settings with [checked]. API keys stay as they are. A log that
     * can't be swapped in throws [Backup.BadBackup] with the log unchanged and settings untouched.
     */
    suspend fun restore(checked: Checked) = withContext(Dispatchers.IO) {
        try {
            graph.log.replaceWith(checked.db)
        } catch (e: LogRestore.Failed) {
            throw Backup.BadBackup(e.message ?: "That backup couldn't be restored. Your log is unchanged.")
        }
        checked.db.delete()
        for ((name, values) in checked.prefs) {
            val edit = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
            for ((k, v) in values) when (v) {
                is String -> edit.putString(k, v)
                is Int -> edit.putInt(k, v)
                is Long -> edit.putLong(k, v)
                is Float -> edit.putFloat(k, v)
                is Boolean -> edit.putBoolean(k, v)
                is Set<*> -> edit.putStringSet(k, v.map { it.toString() }.toSet())
            }
            edit.commit()
        }
        graph.settings.load()
    }

    /** The log, weigh-ins and water as three CSV files, ready for the share sheet. */
    suspend fun exportIntent(): Intent = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "exports").apply { deleteRecursively(); mkdirs() }
        val today = LocalDate.now()
        val files = listOf(
            File(dir, "scoopful-log-$today.csv").apply { writeText(LogCsv.entries(graph.log.allEntries())) },
            File(dir, "scoopful-weights-$today.csv").apply { writeText(LogCsv.weights(graph.log.weights().first())) },
            File(dir, "scoopful-water-$today.csv").apply { writeText(LogCsv.water(graph.log.allWater())) },
        )
        val uris = ArrayList(files.map { FileProvider.getUriForFile(context, "${context.packageName}.files", it) })
        Intent.createChooser(
            Intent(Intent.ACTION_SEND_MULTIPLE).setType("text/csv")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                .putExtra(Intent.EXTRA_SUBJECT, "Scoopful log, $today")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            "Export the log",
        )
    }

    private fun versionName() = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    companion object {
        fun fileName(today: LocalDate = LocalDate.now()) = "scoopful-backup-$today.zip"
        const val MIME = "application/zip"
    }
}

/** Its own class, so it doesn't merge with the debug build's eval FileProvider. */
class ExportFileProvider : FileProvider()
