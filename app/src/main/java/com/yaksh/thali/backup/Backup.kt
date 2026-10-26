package com.yaksh.thali.backup

import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDateTime
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * A backup file (chunk 33): a zip of the log DB (every meal, weigh-in, glass of water and food of
 * the user's own), the settings and the remembered food picks, and a small manifest. API keys are
 * never in it: they live in their own prefs file ([com.yaksh.thali.CloudKey]), which isn't read.
 *
 * Pure (streams and maps), so a round trip is JVM-tested on real SQLite.
 */
object Backup {
    const val FORMAT = 1
    const val DB = "thali-log.db"
    private const val MANIFEST = "backup.json"
    private const val PREFS_DIR = "prefs/"

    /** The SharedPreferences files a backup carries. Never "cloud" (the keys). */
    val PREFS = listOf("settings", "food-choices")

    data class Manifest(val format: Int, val created: LocalDateTime, val logSchema: Int, val entries: Int, val appVersion: String)

    data class Contents(val manifest: Manifest, val db: ByteArray, val prefs: Map<String, Map<String, Any?>>)

    fun write(out: OutputStream, manifest: Manifest, db: InputStream, prefs: Map<String, Map<String, Any?>>) {
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST))
            zip.write(manifestJson(manifest).toString(2).toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(DB))
            db.copyTo(zip)
            zip.closeEntry()
            for ((name, values) in prefs) {
                require(name in PREFS) { "not a backed-up prefs file: $name" }
                zip.putNextEntry(ZipEntry("$PREFS_DIR$name.json"))
                zip.write(encodePrefs(values).toString(2).toByteArray())
                zip.closeEntry()
            }
        }
    }

    /** Throws [BadBackup] with a sentence to show when the file isn't one of ours, or is from a newer app. */
    fun read(input: InputStream, maxLogSchema: Int): Contents {
        var manifest: Manifest? = null
        var db: ByteArray? = null
        val prefs = mutableMapOf<String, Map<String, Any?>>()
        try {
            ZipInputStream(input).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    val bytes = zip.readBytes()
                    when {
                        e.name == MANIFEST -> manifest = parseManifest(JSONObject(String(bytes)))
                        e.name == DB -> db = bytes
                        e.name.startsWith(PREFS_DIR) && e.name.endsWith(".json") -> {
                            val name = e.name.removePrefix(PREFS_DIR).removeSuffix(".json")
                            if (name in PREFS) prefs[name] = decodePrefs(JSONObject(String(bytes)))
                        }
                    }
                }
            }
        } catch (e: BadBackup) {
            throw e
        } catch (e: Exception) {
            throw BadBackup("That file isn't a Scoopful backup.")
        }
        val m = manifest ?: throw BadBackup("That file isn't a Scoopful backup.")
        if (m.format > FORMAT || m.logSchema > maxLogSchema) throw BadBackup("That backup is from a newer Scoopful. Update the app first.")
        return Contents(m, db ?: throw BadBackup("That backup has no log in it."), prefs)
    }

    class BadBackup(message: String) : Exception(message)

    private fun manifestJson(m: Manifest) = JSONObject()
        .put("app", "Scoopful").put("format", m.format).put("created", m.created.toString())
        .put("logSchema", m.logSchema).put("entries", m.entries).put("appVersion", m.appVersion)

    private fun parseManifest(j: JSONObject): Manifest {
        if (j.optString("app") != "Scoopful") throw BadBackup("That file isn't a Scoopful backup.")
        return Manifest(j.getInt("format"), LocalDateTime.parse(j.getString("created")), j.getInt("logSchema"), j.getInt("entries"), j.optString("appVersion"))
    }

    /** SharedPreferences values with their types, so a restore writes back exactly what was there. */
    fun encodePrefs(values: Map<String, Any?>): JSONObject = JSONObject().apply {
        for ((k, v) in values.toSortedMap()) {
            val typed = when (v) {
                is String -> JSONObject().put("t", "s").put("v", v)
                is Int -> JSONObject().put("t", "i").put("v", v)
                is Long -> JSONObject().put("t", "l").put("v", v)
                is Float -> JSONObject().put("t", "f").put("v", v.toDouble())
                is Boolean -> JSONObject().put("t", "b").put("v", v)
                is Set<*> -> JSONObject().put("t", "set").put("v", JSONArray(v.map { it.toString() }.sorted()))
                else -> continue
            }
            put(k, typed)
        }
    }

    fun decodePrefs(j: JSONObject): Map<String, Any?> = j.keys().asSequence().associateWith { k ->
        val o = j.getJSONObject(k)
        when (o.getString("t")) {
            "s" -> o.getString("v")
            "i" -> o.getInt("v")
            "l" -> o.getLong("v")
            "f" -> o.getDouble("v").toFloat()
            "b" -> o.getBoolean("v")
            "set" -> o.getJSONArray("v").let { a -> (0 until a.length()).map(a::getString).toSet() }
            else -> throw BadBackup("That backup's settings are unreadable.")
        }
    }
}
