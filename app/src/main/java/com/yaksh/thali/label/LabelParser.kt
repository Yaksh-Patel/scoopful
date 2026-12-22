package com.yaksh.thali.label

import com.yaksh.thali.food.LabelForm
import kotlin.math.abs

/** The label figures the app keeps. Units are the form's: kcal, g, cholesterol in mg. */
enum class LabelField(val unit: Unit, val max: Double) {
    KCAL(Unit.KCAL, 900.0),
    PROTEIN(Unit.G, 100.0),
    CARBS(Unit.G, 100.0),
    ADDED_SUGAR(Unit.G, 100.0),
    FAT(Unit.G, 100.0),
    FIBRE(Unit.G, 100.0),
    CHOLESTEROL(Unit.MG, 3000.0),
}

enum class Unit { KCAL, KJ, G, MG, MCG, ML }

/** What the numbers on a label are for. */
enum class Basis { PER_100G, PER_100ML, PER_SERVING, UNKNOWN }

/**
 * A label as read (chunk 29). [values] are figures the checks agree with; [doubts] were read but
 * aren't trusted, and the form leaves them empty for the user to type. A doubt's text is what the
 * photo said on that row, for a hint; empty when the row itself is uncertain (its number may be a
 * neighbour's, so showing it would mislead).
 * Every number in either is a number in the photo's text: nothing is estimated or corrected.
 */
data class LabelReading(
    val basis: Basis,
    /** Grams (or ml) in one serving, when the label says. */
    val serving: Double?,
    val values: Map<LabelField, Double>,
    val doubts: Map<LabelField, String>,
    val notes: List<String>,
) {
    /** The add-a-food form, filled with what's trusted; [doubts] become hints, not values. */
    fun toForm(name: String, source: String): LabelForm {
        fun v(f: LabelField) = values[f]?.let(LabelForm::plain).orEmpty()
        return LabelForm(
            name = name,
            perServing = basis == Basis.PER_SERVING,
            servingGrams = serving?.let(LabelForm::plain).orEmpty(),
            kcal = v(LabelField.KCAL),
            protein = v(LabelField.PROTEIN),
            carbs = v(LabelField.CARBS),
            fat = v(LabelField.FAT),
            sugar = v(LabelField.ADDED_SUGAR),
            fibre = v(LabelField.FIBRE),
            cholesterol = v(LabelField.CHOLESTEROL),
            source = source,
        )
    }

    val isEmpty get() = values.isEmpty() && doubts.isEmpty()
}

/**
 * OCR lines of a nutrition label → its figures. Pure, so it's JVM-tested on real phone readings
 * (`evals/labels/`, `LabelParserTest`). Two layouts:
 *
 * - **Table**: a column of names, figures in columns beside them. The kcal figure is tied to Energy
 *   and mg figures to the mg rows (anchors); between anchors, names and figures pair in order when
 *   their counts match. That copes with packs that print every figure half a row above its name, and
 *   a row the OCR missed makes its stretch doubtful instead of shifting every figure after it.
 * - **Inline**: "Total Fat 11g", "Protein-4.7g", "4.2g of Protein", "includes 0g Added Sugars".
 *
 * Then checks, each turning a figure into a doubt rather than a value: its range, a leading zero
 * ("079" for "0.7g"), a trailing 9 where a g should be, parts against the whole, energy against
 * 4P + 4C + 9F, and, when there's a per-serve column, per 100 g × serving against it.
 */
object LabelParser {

    /** Debug only: how a label was taken apart (LabelTraceTest prints it). */
    var trace: ((String) -> kotlin.Unit)? = null

    /** A doubt about which row a figure belongs to, not about the figure. */
    private const val ROWS = "rows didn't all read"

    /** Same as the form's (and build_db.py's) Atwater tolerance. */
    private const val ATWATER = 0.25

    fun parse(lines: List<OcrLine>): LabelReading {
        if (lines.isEmpty()) return LabelReading(Basis.UNKNOWN, null, emptyMap(), emptyMap(), listOf("No text found in the photo."))
        val rows = rows(lines)
        val lower = rows.joinToString("\n") { r -> r.joinToString(" ") { it.text } }.lowercase()
        val basis = basis(lower)
        val serving = serving(lower)

        val names = nameColumn(lines)
        val inlineCount = lines.count { l ->
            keyword(l.text)?.let { (k, _, end) -> k is Kind.Field && numbers(l.text.substring(end)).isNotEmpty() } == true
        }
        val table = names.size >= 3 && names.size >= inlineCount
        val read = if (table) table(lines, names, serving.takeIf { basis != Basis.PER_SERVING }) else inline(rows, lines)
        trace?.invoke("mode=${if (table) "table" else "inline"} names=${names.map { it.text }} read=$read")

        val notes = mutableListOf<String>()
        val values = mutableMapOf<LabelField, Double>()
        val doubts = mutableMapOf<LabelField, String>()
        val corroborated = mutableSetOf<LabelField>()
        for ((field, r) in read) {
            val v = r.value
            when {
                r.doubt == ROWS -> doubts[field] = ""
                r.doubt != null || v == null || v < 0 || v > field.max -> doubts[field] = r.text
                r.unit != null && !compatible(field, r.unit) -> doubts[field] = r.text
                else -> {
                    // "<1 mg": under the figure, so 0 (a note says so).
                    values[field] = when {
                        r.lessThan -> 0.0
                        field == LabelField.KCAL && r.unit == Unit.KJ -> Math.round(v / 4.184 * 10) / 10.0
                        else -> v
                    }
                    if (r.corroborated) corroborated += field
                    if (r.lessThan) notes += "${name(field)} reads \"${r.text}\": saved as 0."
                }
            }
        }
        check(values, doubts, basis, corroborated)
        if (basis == Basis.UNKNOWN) notes += "Couldn't tell whether these are per 100 g or per serving. Check the top of the table."
        if (basis == Basis.PER_100ML) notes += "Per 100 ml, saved as per 100 g (close enough for drinks)."
        return LabelReading(basis, serving, values, doubts, notes)
    }

    // ---- Checks ----

    private fun check(values: MutableMap<LabelField, Double>, doubts: MutableMap<LabelField, String>, basis: Basis, sure: Set<LabelField>) {
        fun doubt(f: LabelField) {
            if (f in sure) return
            values.remove(f)?.let { doubts[f] = LabelForm.plain(it) }
        }
        val parts = listOf(LabelField.PROTEIN, LabelField.CARBS, LabelField.FAT)
        values[LabelField.ADDED_SUGAR]?.let { s -> values[LabelField.CARBS]?.let { c -> if (s > c + 0.5) doubt(LabelField.ADDED_SUGAR) } }
        if (basis != Basis.PER_SERVING && parts.all { it in values } && parts.sumOf { values.getValue(it) } > 100.5) parts.forEach(::doubt)
        val e = values[LabelField.KCAL] ?: return
        if (e < 10) return
        val p = values[LabelField.PROTEIN]
        val c = values[LabelField.CARBS]
        val f = values[LabelField.FAT]
        val known = 4 * (p ?: 0.0) + 4 * (c ?: 0.0) + 9 * (f ?: 0.0)
        // All three: energy must agree. Some missing: those read still can't add up to more than it.
        val off = if (p != null && c != null && f != null) abs(known / e - 1) > ATWATER else known > e * (1 + ATWATER)
        if (off) (listOf(LabelField.KCAL) + parts).forEach(::doubt)
    }

    private fun compatible(field: LabelField, unit: Unit) = when (field.unit) {
        Unit.KCAL -> unit == Unit.KCAL || unit == Unit.KJ
        Unit.G -> unit == Unit.G
        Unit.MG -> unit == Unit.MG
        else -> false
    }

    private fun name(f: LabelField) = when (f) {
        LabelField.KCAL -> "Energy"
        LabelField.PROTEIN -> "Protein"
        LabelField.CARBS -> "Carbohydrate"
        LabelField.ADDED_SUGAR -> "Added sugar"
        LabelField.FAT -> "Fat"
        LabelField.FIBRE -> "Fibre"
        LabelField.CHOLESTEROL -> "Cholesterol"
    }

    // ---- Words ----

    private sealed interface Kind {
        data class Field(val field: LabelField) : Kind
        /** A row that isn't kept (sodium, saturated fat...); [unit] is what its figure is in. */
        data class Other(val unit: Unit?) : Kind
    }

    /** Names on labels, OCR slips included ("Catbohydrate", "10TAL FAT", "HOLESTEROL", "PROTEN"). First match wins. */
    private val KEYWORDS: List<Pair<Regex, Kind>> = listOf(
        Regex("""add[ea]?d\s*sug""") to Kind.Field(LabelField.ADDED_SUGAR),
        Regex("""(t[o0]ta[l1]|of\s*wh\w*)\s*sug|^\W*sugars?\b""") to Kind.Other(Unit.G),
        Regex("""saturat|sat\.?\s*fat""") to Kind.Other(Unit.G),
        Regex("""\btr?ans\b|tr?ans\s*fat""") to Kind.Other(Unit.G),
        Regex("""mono\s*un|poly\s*un|unsaturat""") to Kind.Other(Unit.G),
        Regex("""fib(re|er)|dietary\s*fi""") to Kind.Field(LabelField.FIBRE),
        Regex("""ch?[o0]l[e3]st|h[o0]l[e3]ster""") to Kind.Field(LabelField.CHOLESTEROL),
        Regex("""energ|calorie""") to Kind.Field(LabelField.KCAL),
        Regex("""pr[o0]te[i1l]?n|pr[o0]t[e3][i1l]n""") to Kind.Field(LabelField.PROTEIN),
        Regex("""carb\w*|c\w{1,4}ydrat|c\w{1,3}[o0]hy\w{0,2}rat|arb[o0]hyd""") to Kind.Field(LabelField.CARBS),
        Regex("""[t1l]?[o0]?ta[l1]\s*fat|^\W*fat\b""") to Kind.Field(LabelField.FAT),
        Regex("""s[o0]d[i1l]u|\bsalt\b|\biron\b|calcium|potass""") to Kind.Other(Unit.MG),
        Regex("""vitamin|iodine|folic|pantoth|zinc""") to Kind.Other(null),
    )

    private fun keyword(text: String): Triple<Kind, Int, Int>? = keywords(text).firstOrNull()

    private fun keywords(text: String): List<Triple<Kind, Int, Int>> {
        val t = text.lowercase()
        val found = KEYWORDS.flatMap { (re, kind) -> re.findAll(t).map { Triple(kind, it.range.first, it.range.last + 1) } }
            .sortedBy { it.second }
        // Overlaps ("total sugars" also holds "sugars"): the earlier one wins.
        val out = mutableListOf<Triple<Kind, Int, Int>>()
        for (k in found) if (out.none { k.second < it.third && it.second < k.third }) out += k
        return out
    }

    private fun expectedUnit(kind: Kind): Unit? = when (kind) {
        is Kind.Field -> kind.field.unit
        is Kind.Other -> kind.unit
    }

    // ---- Numbers ----

    /** A figure as read: [value] null when the text isn't a usable number ("4.Tg"). [x] is across, for columns. */
    private data class Num(
        val value: Double?, val unit: Unit?, val text: String,
        val x: Double = 0.0, val lessThan: Boolean = false, val doubt: String? = null,
    )

    private val NUMBER = Regex("""(<\s*)?(\d+(?:\.\d+)?)(\s?)([a-zA-Zµ%]*)""")
    private val ZERO = Regex("""(?<![\w.])[Oo](g|mg)\b""")
    private val SPACED_NINE = Regex("""^9\b""")

    /**
     * Numbers in [s], in order, skipping per cent figures and [bracketed] RDA ones. A number glued to
     * ".letter" ("4.Tg") is unreadable; a leading zero ("079") is a doubt: likely "0.7g" with its
     * point lost. A lone "O" before g or mg is a zero (US panels: "Protein Og").
     */
    private fun numbers(s: String): List<Num> {
        val zeros = ZERO.findAll(s).map { m -> m.range.first to Num(0.0, if (m.groupValues[1] == "g") Unit.G else Unit.MG, m.value) }
        val nums = NUMBER.findAll(s).mapNotNull { m ->
            val start = m.range.first
            val digits = m.groupValues[2]
            val word = m.groupValues[4]
            if (s.getOrNull(start - 1) == '[' || word.startsWith("%") || (m.groupValues[3].isEmpty() && s.getOrNull(m.range.last + 1) == '%')) {
                return@mapNotNull null
            }
            val tail = s.substring(m.range.last + 1).take(2)
            val text = m.value.trim()
            if (word.isEmpty() && tail.startsWith(".") && tail.getOrNull(1)?.isLetter() == true) {
                return@mapNotNull start to Num(null, null, text + tail)
            }
            // "2.0 9": a spaced 9 after a number is a g. (The 9 itself then matches as a number; dropped below.)
            val spacedNine = word.isEmpty() && m.groupValues[3].isNotEmpty() && SPACED_NINE.containsMatchIn(s.substring(m.range.last + 1))
            val u = if (spacedNine) Unit.G else unit(word)
            val glued = m.groupValues[3].isEmpty()
            val doubt = when {
                digits.length > 1 && digits.startsWith("0") && !digits.startsWith("0.") -> "leading zero"
                // "8Ag" for "8.4g": letters glued to a number that aren't a unit. ("20 Ribonuc..." is just the next word.)
                glued && word.isNotEmpty() && u == null -> "unreadable"
                else -> null
            }
            val shown = if (!glued && u == null && !spacedNine) m.groupValues[1] + digits else text
            start to Num(digits.toDouble(), u, shown.trim(), lessThan = m.groupValues[1].isNotEmpty(), doubt = doubt)
        }.toList()
        // Drop a lone "9" that is the unit of the number before it.
        val kept = nums.filterIndexed { i, (start, n) ->
            val prev = nums.getOrNull(i - 1)
            !(n.text == "9" && prev != null && prev.second.unit == Unit.G && start - (prev.first + prev.second.text.length) <= 1)
        }
        return (kept + zeros).sortedBy { it.first }.map { it.second }
    }

    private fun unit(word: String): Unit? {
        val w = word.lowercase()
        return when {
            w.startsWith("kcal") || w.startsWith("kcai") || w.startsWith("kal") || w.startsWith("keal") || w.startsWith("kca") -> Unit.KCAL
            w.startsWith("kj") -> Unit.KJ
            w.startsWith("mg") || w == "ng" || w == "m9" -> Unit.MG
            w.startsWith("mcg") || w.startsWith("µg") || w.startsWith("ug") -> Unit.MCG
            w.startsWith("ml") -> Unit.ML
            w.startsWith("g") || w == "q" -> Unit.G
            else -> null
        }
    }

    /** A 9 where a g should be ("7.69" for "7.6g"), when most figures around it do show units. */
    private fun gluedNine(n: Num, unitsShown: Boolean) = unitsShown && n.unit == null && n.text.length >= 2 && n.text.last() == '9'

    // ---- Basis and serving ----

    private val BASIS_100ML = Regex("""(per|every)\s*100\s*m[l1i]?\b""")
    private val BASIS_100G = Regex("""(per|every)\s*100\s*(g|gm|grams?|9)\b|100\s*g\s*(product|of)""")
    private val BASIS_SERVING = Regex("""amount\s*per\s*(serving|pack)|per\s*pack\b|nutrition\s*facts""")
    private val BASIS_BARE_100G = Regex("""(^|[\s|(])100\s*(g|gm)\b""")

    private fun basis(t: String): Basis = when {
        BASIS_100ML.containsMatchIn(t) -> Basis.PER_100ML
        BASIS_100G.containsMatchIn(t) -> Basis.PER_100G
        BASIS_SERVING.containsMatchIn(t) -> Basis.PER_SERVING
        BASIS_BARE_100G.containsMatchIn(t) -> Basis.PER_100G
        else -> Basis.UNKNOWN
    }

    private val SERVING = listOf(
        Regex("""serving\s*size[^\n(]{0,20}\((\d+(?:\.\d+)?)\s*(g|ml)\)"""),
        Regex("""if\s*a\s*serve\s*is\s*(\d+(?:\.\d+)?)\s*(g|ml)"""),
        Regex("""serv\w*\s*(?:size)?\s*[:=\-]?\s*(?:ap+r?ox\.?\s*)?(\d+(?:\.\d+)?)\s*(g|ml)"""),
        Regex("""per\s*serve\s*:?\s*(\d+(?:\.\d+)?)\s*(g|ml)\b"""),
        Regex("""1\s*serve\s*=\s*(\d+(?:\.\d+)?)\s*(g|ml)"""),
    )

    private fun serving(t: String): Double? = SERVING.firstNotNullOfOrNull { re ->
        re.find(t)?.groupValues?.get(1)?.toDoubleOrNull()?.takeIf { it > 0 && it <= 1000 }
    }

    // ---- Layout ----

    /** Lines grouped into rows by height, each row left to right, rows top to bottom. */
    private fun rows(lines: List<OcrLine>): List<List<OcrLine>> {
        val out = mutableListOf<MutableList<OcrLine>>()
        for (l in lines.sortedBy { it.centerY }) {
            val row = out.lastOrNull()
            val ref = row?.let { r -> r.sumOf { it.centerY } / r.size }
            val h = row?.let { r -> minOf(r.minOf { it.height }, l.height) }
            if (row != null && ref != null && h != null && abs(l.centerY - ref) < 0.5 * h) row += l else out += mutableListOf(l)
        }
        return out.map { r -> r.sortedBy { it.left } }
    }

    private data class Read(
        val value: Double?, val unit: Unit?, val text: String,
        val lessThan: Boolean = false, val doubt: String? = null, val corroborated: Boolean = false,
    )

    private fun Num.read(doubt: String? = this.doubt, unit: Unit? = this.unit, corroborated: Boolean = false) =
        Read(value, unit, text, lessThan, doubt, corroborated)

    private val REVERSE = Regex(
        """(?:(\d+(?:\.\d+)?)\s*(kcal|g|mg)?\W{0,2}\s*(?:of|ot|o[fł]|is)|includes\s+(\d+(?:\.\d+)?|[Oo])\s*(g|mg)?)\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val BRACKET_UNIT = Regex("""\((kcal|kj|g|mg)\)?""", RegexOption.IGNORE_CASE)

    /** "Total Fat 11g", "Energy-492kcal", "4.2g of Protein", "includes 0g Added Sugars". */
    private fun inline(rows: List<List<OcrLine>>, lines: List<OcrLine>): Map<LabelField, Read> {
        val texts = rows.map { r -> r.joinToString(" ") { it.text } }
        val found = mutableMapOf<LabelField, Num>()
        texts.forEachIndexed { i, row ->
            val ks = keywords(row)
            ks.forEachIndexed { j, (kind, start, end) ->
                val field = (kind as? Kind.Field)?.field ?: return@forEachIndexed
                if (field in found) return@forEachIndexed
                // Before the name, back to the previous name (or into the row above): "4.2g of Protein".
                val before = (if (j == 0) texts.getOrNull(i - 1)?.let { "$it " }.orEmpty() else "") +
                    row.substring(if (j == 0) 0 else ks[j - 1].third, start)
                REVERSE.find(before)?.let { m ->
                    val num = m.groupValues[1].ifEmpty { m.groupValues[3] }
                    val v = if (num == "O" || num == "o") 0.0 else num.toDoubleOrNull()
                    val doubt = if (num.length > 1 && num.startsWith("0") && !num.startsWith("0.")) "leading zero" else null
                    found[field] = Num(v, unit(m.groupValues[2].ifEmpty { m.groupValues[4] }), num, doubt = doubt)
                    return@forEachIndexed
                }
                // After the name, up to the next name in the same row; a unit in brackets after the name counts.
                val after = row.substring(end, ks.getOrNull(j + 1)?.second ?: row.length)
                val named = BRACKET_UNIT.find(after)?.groupValues?.get(1)?.let(::unit)
                numbers(after).firstOrNull()?.let { n -> found[field] = n.copy(unit = n.unit ?: named) }
            }
        }
        // A name alone on its line with its figure just off the row ("CALORIES" and "100" a few pixels apart).
        for (l in lines) {
            val (kind, _, end) = keyword(l.text) ?: continue
            val field = (kind as? Kind.Field)?.field ?: continue
            if (field in found || numbers(l.text.substring(end)).isNotEmpty()) continue
            lines.filter { o -> o !== l && isFigures(o.text) && o.left > l.right && abs(o.centerY - l.centerY) <= 0.8 * l.height }
                .minByOrNull { abs(it.centerY - l.centerY) }
                ?.let { numbers(it.text).firstOrNull() }
                ?.let { found[field] = it }
        }
        val unitsShown = found.values.count { it.unit != null } * 2 >= found.size
        return found.mapValues { (_, n) -> n.read(doubt = n.doubt ?: if (gluedNine(n, unitsShown)) "a g may have read as 9" else null) }
    }

    /**
     * The table's column of names: lines that are only a name (figures elsewhere), short, sharing a left
     * edge, in one run down the page. Ingredient lists and footnotes that mention "sugar" or "iron"
     * fall outside it.
     */
    private val BRACKETED = Regex("""\([^)]*\)?""")

    private fun nameColumn(lines: List<OcrLine>): List<OcrLine> {
        val candidates = lines.filter { l ->
            val k = keyword(l.text) ?: return@filter false
            val rest = (l.text.substring(0, k.second) + " " + l.text.substring(k.third)).replace(BRACKETED, " ")
            l.text.length <= 40 && k.second <= 12 && numbers(rest).isEmpty()
        }
        if (candidates.size < 3) return candidates
        val width = candidates.map { it.right - it.left }.sorted()[candidates.size / 2]
        // The densest left edge: most names within 0.6 of a name's width of it.
        val anchor = candidates.maxBy { c -> candidates.count { abs(it.left - c.left) <= 0.6 * width } }
        val column = candidates.filter { abs(it.left - anchor.left) <= 0.6 * width }.sortedBy { it.centerY }
        // One run: split where the gap is far more than the usual row spacing.
        val gaps = column.zipWithNext { a, b -> b.centerY - a.centerY }
        val pitch = gaps.sorted().getOrNull(gaps.size / 2) ?: return column
        val runs = mutableListOf(mutableListOf(column.first()))
        column.zipWithNext().forEach { (a, b) -> if (b.centerY - a.centerY > 3 * pitch) runs += mutableListOf(b) else runs.last() += b }
        return runs.maxBy { it.size }
    }

    /** A line of figures: numbers, units, per cents and rules, hardly any other letters ("PER 100 g" isn't). */
    private fun isFigures(text: String): Boolean {
        val rest = text.replace(FIGURE_BITS, "")
        return DIGIT.containsMatchIn(text) && rest.count { it.isLetter() } <= 2
    }

    private val DIGIT = Regex("""\d""")
    private val FIGURE_BITS = Regex("""(?i)(\d+(\.\d+)?\s?(kcal|kcai|kal|keal|kj|mcg|mg|ml|m9|g|q)?)|\b[Oo](g|mg)\b|[%|<>.,:;()\[\]\s-]""")

    /** A figure placed on the page: across by its position in its line's text, down by its line. */
    private data class Token(val num: Num, val y: Int)

    private val FIGURE_START = Regex("""(<\s*)?\d+(\.\d+)?|(?<![\w.])[Oo](?=(g|mg)\b)""")

    /** Every number in a figure line ("384 |269| 13%" holds three columns), each placed across. */
    private fun tokens(l: OcrLine): List<Token> {
        val len = l.text.length.coerceAtLeast(1)
        val perChar = (l.right - l.left).toDouble() / len
        val found = mutableListOf<Token>()
        var from = 0
        while (from < l.text.length) {
            val m = FIGURE_START.find(l.text, from) ?: break
            val n = numbers(l.text.substring(m.range.first)).firstOrNull()
            if (n != null && !(n.text == "9" && found.lastOrNull()?.num?.unit == Unit.G)) {
                found += Token(n.copy(x = l.left + perChar * (m.range.first + n.text.length / 2.0)), l.centerY)
                from = m.range.first + n.text.length.coerceAtLeast(1)
            } else {
                from = m.range.last + 1
            }
        }
        return found
    }

    private val HEADER = Regex("""(?i)per\s*100|amount\s*per|\b100\s*[gm9]""")
    private val NAME_UNIT = Regex("""(?i)\((kcal|kj|g|mg)""")

    private fun table(lines: List<OcrLine>, names: List<OcrLine>, serving: Double?): Map<LabelField, Read> {
        val pitch = names.zipWithNext { a, b -> b.centerY - a.centerY }.sorted().let { if (it.isEmpty()) names[0].height else it[it.size / 2] }
        val top = names.first().centerY - 1.5 * pitch
        val bottom = names.last().centerY + 1.0 * pitch
        val nameLeft = names.map { it.left }.sorted()[names.size / 2]
        val nameWidth = names.map { it.right - it.left }.sorted()[names.size / 2]
        val figureLines = lines.filter { l -> l !in names && l.centerY.toDouble() in top..bottom && keyword(l.text) == null && isFigures(l.text) }
        val tokens = figureLines.flatMap(::tokens).filter { it.num.x > nameLeft + 0.7 * nameWidth }
        if (tokens.isEmpty()) return emptyMap()
        val charWidth = figureLines.map { (it.right - it.left).toDouble() / it.text.length.coerceAtLeast(1) }.sorted().let { it[it.size / 2] }
        val columns = columns(tokens, 3.5 * charWidth)
        val headerRe = HEADER
        val header = lines.firstOrNull { headerRe.containsMatchIn(it.text) && it.centerY < names.first().centerY + pitch }
        val chosen = header?.let { h ->
            val idx = headerRe.find(h.text)!!.range.first
            val x = h.left + (h.right - h.left) * (idx + 4.0) / h.text.length.coerceAtLeast(1)
            columns.minBy { c -> abs(c.map { it.num.x }.average() - x) }
        } ?: columns.first()
        val second = columns.getOrNull(columns.indexOf(chosen) + 1)
        val values = chosen.sortedBy { it.y }
        trace?.invoke("table: columns=${columns.map { c -> c.map { it.num.text } }} chosen=${values.map { it.num.text }}")

        val kinds = names.map { keyword(it.text)!!.first }
        val pairs = align(kinds, values.map { it.num }, names.map { it.centerY }, values.map { it.y }, pitch)
        val unitsShown = values.count { it.num.unit != null } > values.size / 2
        val out = mutableMapOf<LabelField, Read>()
        names.forEachIndexed { i, name ->
            val field = (kinds[i] as? Kind.Field)?.field ?: return@forEachIndexed
            val (vi, sure) = pairs[i] ?: return@forEachIndexed
            val (n, y) = values[vi]
            val named = NAME_UNIT.find(name.text)?.groupValues?.get(1)?.let(::unit)
            // Per 100 g × serving against the per-serve figure on the same row.
            val perServe = second?.filter { abs(it.y - y) < 0.45 * pitch }?.minByOrNull { abs(it.y - y) }?.num?.value
            val agrees = serving != null && n.value != null && perServe != null &&
                abs(n.value * serving / 100 - perServe) <= maxOf(0.06 * perServe, 0.15)
            val doubt = when {
                !sure -> ROWS
                n.doubt != null -> n.doubt
                gluedNine(n, unitsShown) -> "a g may have read as 9"
                else -> null
            }
            if (field !in out) out[field] = n.read(doubt = doubt, unit = n.unit ?: named, corroborated = agrees && doubt == null)
        }
        return out
    }

    /**
     * Names (in order down the table) → figure index, and whether that pairing is sure. The kcal figure
     * anchors Energy; mg figures anchor the mg rows in order when their counts match. Between anchors,
     * equal counts pair in order (sure); unequal ones pair by position, unsure, and so does everything
     * after them, since a lost row may have shifted it.
     */
    private fun align(kinds: List<Kind>, values: List<Num>, nameY: List<Int>, valueY: List<Int>, pitch: Int): Map<Int, Pair<Int, Boolean>> {
        val anchors = mutableListOf<Pair<Int, Int>>()
        val energy = kinds.indexOfFirst { (it as? Kind.Field)?.field == LabelField.KCAL }
        val kcal = values.indices.filter { values[it].unit == Unit.KCAL || values[it].unit == Unit.KJ }
        if (energy >= 0 && kcal.size == 1) anchors += energy to kcal.single()
        val mgNames = kinds.indices.filter { expectedUnit(kinds[it]) == Unit.MG }
        val mgValues = values.indices.filter { values[it].unit == Unit.MG }
        if (mgNames.isNotEmpty() && mgNames.size == mgValues.size) anchors += mgNames.zip(mgValues)
        // Anchors must run in the same order down both lists.
        val ordered = mutableListOf<Pair<Int, Int>>()
        for (a in anchors.sortedBy { it.first }) {
            if (ordered.isEmpty() || (a.first > ordered.last().first && a.second > ordered.last().second)) ordered += a
        }
        val out = mutableMapOf<Int, Pair<Int, Boolean>>()
        var prev = -1 to -1
        var clean = true
        for (a in ordered + (kinds.size to values.size)) {
            val ns = (prev.first + 1 until a.first).toList()
            val vs = (prev.second + 1 until a.second).toList()
            // Equal counts can be luck (a name and a figure both lost): the offset down the page must hold steady too.
            val steady = ns.size == vs.size && (ns + listOfNotNull(a.first.takeIf { it < kinds.size }))
                .zip(vs + listOfNotNull(a.second.takeIf { it < values.size }))
                .map { (n, v) -> valueY[v] - nameY[n] }
                .let { d -> d.isEmpty() || d.max() - d.min() <= 0.6 * pitch }
            val even = ns.size == vs.size && steady
            clean = clean && even
            ns.forEachIndexed { j, n ->
                val v = if (even) vs[j] else vs.getOrNull(j * vs.size / ns.size)
                if (v != null) out[n] = v to clean
            }
            if (a.first < kinds.size) out[a.first] = a.second to clean
            prev = a
        }
        // One stretch that didn't read cleanly casts doubt on the whole table: a dropped digit ("45kcal"
        // for "445kcal") looks fine on its own, and only a clean table has nothing else wrong nearby.
        return if (clean) out else out.mapValues { (_, p) -> p.first to false }
    }

    /** Figures grouped into columns by where they sit across, left to right. */
    private fun columns(tokens: List<Token>, gap: Double): List<List<Token>> {
        val sorted = tokens.sortedBy { it.num.x }
        val out = mutableListOf(mutableListOf(sorted.first()))
        for (t in sorted.drop(1)) {
            if (t.num.x - out.last().last().num.x > gap) out += mutableListOf(t) else out.last() += t
        }
        return out
    }
}
