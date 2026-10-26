package com.yaksh.thali.label

import org.json.JSONArray
import org.junit.Test
import java.io.File

/** Not a check: writes how each label was taken apart to build/reports/labels-trace.txt, for tuning. */
class LabelTraceTest {
    @Test fun trace() {
        val out = StringBuilder()
        LabelParser.trace = { out.append("  ").append(it).append('\n') }
        File("src/test/resources/labels").listFiles()!!.sortedBy { it.name }.forEach { f ->
            val a = JSONArray(f.readText())
            val lines = (0 until a.length()).map { i -> a.getJSONObject(i).let { OcrLine(it.getString("text"), it.getInt("left"), it.getInt("top"), it.getInt("right"), it.getInt("bottom")) } }
            out.append("== ${f.nameWithoutExtension}\n")
            val r = LabelParser.parse(lines)
            out.append("  -> basis=${r.basis} serving=${r.serving} values=${r.values} doubts=${r.doubts}\n")
        }
        LabelParser.trace = null
        File("build/reports").mkdirs()
        File("build/reports/labels-trace.txt").writeText(out.toString())
    }
}
