package com.yaksh.thali.parse

import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.LocalDateTime

/**
 * Not a test: photo logging's eval (chunk 30) against the real Gemini API. Skipped unless asked for
 * (it spends the free quota, one call a photo):
 *
 *     ./gradlew :app:testDebugUnitTest --tests '*PhotoEvalRun*' -PphotoEval
 *
 * Scores every photo in `evals/photos/` against `evals/photos/key.tsv` (dishes found, extras named) and writes
 * `evals/runs/photos-<variant>-<time>.md`. Key: `~/.thali/gemini-key`, outside the repo.
 */
class PhotoEvalRun {

    private val root = File("..").canonicalFile

    @Test
    fun run() {
        assumeTrue("photo eval not requested", System.getProperty("thali.photoEval") != null)
        val key = File("${System.getProperty("user.home")}/.thali/gemini-key").readText().trim()
        val models = CloudModel.entries.filter { it.provider == CloudProvider.GEMINI }.map { it.id }
        val parser = GeminiPhotoMealParser({ key }, { models })
        val keys = File(root, "evals/photos/key.tsv").readLines().filter { it.isNotBlank() && !it.startsWith("#") }.drop(1).map { it.split('\t') }
        val out = StringBuilder("# Photo eval: ${PhotoVariants.DEFAULT.id}, ${LocalDateTime.now().withNano(0)}\n\n")
        out.append("| photo | model | named | required found | extras |\n|---|---|---|---|---|\n")
        var found = 0; var required = 0; var extras = 0; var named = 0
        for (row in keys) {
            val photo = row[0]
            val req = row[1].split(';').map { it.trim() }.filter { it.isNotEmpty() }.map { it.split('|') }
            val opt = row.getOrElse(2) { "" }.split(';').map { it.trim() }.filter { it.isNotEmpty() }.map { it.split('|') }
            val result = runBlocking { parser.parse(File(root, "evals/photos/$photo.jpg").readBytes()) }
            val items = result.getOrElse { e -> out.append("| $photo | – | **failed: ${e.javaClass.simpleName}** | 0/${req.size} | |\n"); required += req.size; continue }
            fun hits(name: String, alts: List<String>) = alts.any { a -> Regex("""\b${Regex.escape(a)}""").containsMatchIn(name) }
            val got = req.count { alts -> items.any { hits(it.name, alts) } }
            val extra = items.filter { i -> (req + opt).none { hits(i.name, it) } }
            found += got; required += req.size; extras += extra.size; named += items.size
            out.append("| $photo | ${parser.answeredBy} | ${items.joinToString(", ") { "${LabelFmt.q(it.quantity)} ${it.unit} ${it.name}" }} | $got/${req.size} | ${extra.joinToString(", ") { it.name }} |\n")
            Thread.sleep(4_000)
        }
        out.append("\n**$found of $required required dishes found · $extras extras among $named named**\n")
        File(root, "evals/runs").mkdirs()
        val file = File(root, "evals/runs/photos-${PhotoVariants.DEFAULT.id}-${LocalDateTime.now().withNano(0).toString().replace(':', '-')}.md")
        file.writeText(out.toString())
        println(out)
    }
}

private object LabelFmt {
    fun q(d: Double) = if (d == Math.floor(d)) d.toLong().toString() else d.toString()
}
