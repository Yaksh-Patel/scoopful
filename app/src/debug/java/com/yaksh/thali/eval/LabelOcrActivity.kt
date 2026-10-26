package com.yaksh.thali.eval

import android.app.Activity
import android.net.Uri
import android.os.Bundle
import android.widget.TextView
import com.yaksh.thali.label.MlKitLabelReader
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Debug only (chunk 29): reads every photo in the app's private `files/labels/` folder with the app's
 * own [MlKitLabelReader] and writes the lines to `files/labels-ocr/<name>.json`, so the label parser
 * is tested on the JVM against what the phone really reads. Run `tools/label_ocr.sh` (pushes the
 * photos, starts this, pulls the results into the test resources). Photos pushed into Android/data
 * by adb aren't visible to the app on Android 11+, hence the private folder and `run-as`.
 */
class LabelOcrActivity : Activity() {
    private val scope = MainScope()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val status = TextView(this).apply { setPadding(48, 160, 48, 48); textSize = 16f }
        setContentView(status)
        val input = File(filesDir, "labels")
        val output = File(filesDir, "labels-ocr").apply { mkdirs() }
        val reader = MlKitLabelReader(this)
        scope.launch {
            val photos = input.listFiles { f -> f.extension.lowercase() in setOf("jpg", "jpeg", "png") }.orEmpty().sortedBy { it.name }
            photos.forEachIndexed { i, f ->
                status.text = "Reading ${i + 1} of ${photos.size}: ${f.name}"
                val lines = reader.read(Uri.fromFile(f))
                val json = JSONArray(lines.map { l ->
                    JSONObject().put("text", l.text).put("left", l.left).put("top", l.top).put("right", l.right).put("bottom", l.bottom)
                })
                File(output, f.nameWithoutExtension + ".json").writeText(json.toString(1))
            }
            status.text = "Done: ${photos.size} photos → ${output.path}"
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
