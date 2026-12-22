package com.yaksh.thali.food

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * A food as the app computes with it. Numbers are per 100 g; [Nutrition.estimate] turns a logged
 * amount into grams ([Portions]) and then into numbers.
 *
 * A composite (chole bhature, chaas) is built from its [parts] when loaded: its serving is the sum
 * of the parts and [per100g] their combined numbers, so everything else treats it as one food.
 */
data class Food(
    val code: String,
    val name: String,
    /** The source's own unit for [servingGrams] ("poori", "tea cup", "plate"); see [Portions.canonicalUnit]. */
    val servingUnit: String?,
    val servingGrams: Double?,
    /** Null only for a composite whose parts couldn't be resolved (FoodDataTest guards against it). */
    val per100g: Nutrients?,
    /** Per-food unit overrides: grams in one unit (tools/portions.csv). */
    val unitGrams: Map<String, Double> = emptyMap(),
    val parts: List<Part> = emptyList(),
    /** "salty", "fried" (food_tags, chunk 44): what the health conditions mark. A composite has its parts' too. */
    val tags: Set<String> = emptySet(),
) {
    data class Part(val food: Food, val quantity: Double, val unit: String)

    val isComposite get() = parts.isNotEmpty()
}

/** The SQL reads the food database needs, behind a seam so JVM tests run [FoodLoader] on sqlite-jdbc. */
fun interface SqlReader {
    fun rows(sql: String, args: Array<String>): List<List<Any?>>
}

/** Rows → [Food]. Shared by the app ([FoodDatabase]) and the JVM tests, so both load identically. */
class FoodLoader(private val sql: SqlReader) {

    /**
     * Foods already loaded, by code; a code the database doesn't have is remembered as [Missing]. The bundled database
     * is read-only, so an entry never goes stale for this loader's life: a new database means a new loader. Bounded
     * (least recently used goes first). A composite's parts are cached too, since [food] recurses through here.
     */
    private val cache = object : LinkedHashMap<String, Any>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Any>?) = size > CACHE_SIZE
    }

    private object Missing

    /** Null when the code is unknown. Cached: each uncached lookup is 3+ queries, more for a composite. */
    fun food(code: String): Food? {
        synchronized(cache) { cache[code] }?.let { return it as? Food }
        val food = load(code)
        synchronized(cache) { cache[code] = food ?: Missing }
        return food
    }

    /** Drops every cached food: only needed if the database under [sql] is ever replaced. */
    fun clearCache() = synchronized(cache) { cache.clear() }

    private fun load(code: String): Food? {
        val r = sql.rows(FOOD_SQL, arrayOf(code)).firstOrNull() ?: return null
        val units = sql.rows("SELECT unit, grams FROM food_portions WHERE food_code = ?", arrayOf(code))
            .associate { it[0] as String to (it[1] as Number).toDouble() }
        val food = Food(
            code = r[0] as String,
            name = r[1] as String,
            servingUnit = r[3] as String?,
            servingGrams = (r[4] as Number?)?.toDouble(),
            per100g = (r[5] as Number?)?.let {
                Nutrients(
                    it.toDouble(), r[6].dbl(), r[7].dbl(), r[8].dbl(), r[9].orNull(), r[10].orNull(), r[11].orNull(),
                    r[12].orNull()?.div(Nutrients.MG_PER_G),
                )
            },
            unitGrams = units,
            tags = sql.rows("SELECT tag FROM food_tags WHERE food_code = ?", arrayOf(code)).map { it[0] as String }.toSet(),
        )
        if (r[2] != "composite") return food
        val parts = sql.rows(
            "SELECT part_code, quantity, unit FROM composite_parts WHERE composite_code = ? ORDER BY seq", arrayOf(code),
        ).map { p ->
            Food.Part(food(p[0] as String) ?: error("composite $code: missing part ${p[0]}"), p[1].dbl(), p[2] as String)
        }
        return composite(food, parts)
    }

    private fun composite(shell: Food, parts: List<Food.Part>): Food {
        val withTags = shell.copy(tags = shell.tags + parts.flatMap { it.food.tags })
        val estimates = parts.map { Nutrition.estimate(it.food, it.quantity, it.unit) }
        if (estimates.any { it == null }) return withTags.copy(parts = parts)
        val total = Nutrition.whole(estimates.map { it!! })
        return withTags.copy(servingGrams = total.grams, per100g = total.nutrients * (100 / total.grams), parts = parts)
    }

    private fun Any?.dbl() = (this as Number?)?.toDouble() ?: 0.0

    private fun Any?.orNull() = (this as Number?)?.toDouble()

    companion object {
        /** Well above the foods a month of logging touches (usuals, suggestions, tags), well below the ~2k bundled. */
        const val CACHE_SIZE = 512

        private const val FOOD_SQL =
            "SELECT food_code, name, dataset, serving_unit, serving_grams, " +
                "energy_kcal, protein_g, carb_g, fat_g, freesugar_g, fibre_g, cholesterol_mg, " +
                "(SELECT per_100g FROM food_nutrients n WHERE n.food_code = foods.food_code AND n.nutrient = 'sfa_mg') " +
                "FROM foods WHERE food_code = ?"
    }
}

/**
 * Read-only access to the bundled food database (built by `tools/build_db.py`).
 *
 * The asset is copied out once because SQLite can't open a file inside the APK. The file name
 * carries [VERSION]: bump it whenever the asset is rebuilt and the next launch copies the new
 * one, with no migration logic needed for data we never write to.
 *
 * The user's own foods ([mine], `MY:` codes) are merged in by [FoodCatalog], rebuilt whenever
 * [MyFoodSource.myFoodsVersion] has moved since the last lookup.
 *
 * **Main-safe:** construction is free; the copy, open and matcher index happen lazily on first
 * lookup, on [io].
 */
class FoodDatabase(
    private val context: Context,
    private val mine: MyFoodSource? = null,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {

    private val db: SQLiteDatabase by lazy {
        val file = File(context.noBackupFilesDir, "thali-foods-v$VERSION.db")
        if (!file.exists()) {
            context.noBackupFilesDir.listFiles { f -> f.name.startsWith("thali-foods-") }
                ?.forEach { it.delete() }
            context.assets.open(ASSET).use { input -> file.outputStream().use { input.copyTo(it) } }
        }
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY)
    }

    private val loader by lazy {
        FoodLoader { sql, args -> db.rawQuery(sql, args).use { c -> buildList { while (c.moveToNext()) add(c.values()) } } }
    }

    /** Every bundled dish with its synonyms (~2k), read once. */
    private val baseNames: List<FoodNames> by lazy {
        db.rawQuery(FoodMatcher.NAMES_SQL, null).use { c ->
            val rows = buildList { while (c.moveToNext()) add(Triple(c.getString(0), c.getString(1), c.getStringOrNull(2))) }
            rows.groupBy { it.first }.map { (code, rs) -> FoodNames(code, rs.first().second, rs.mapNotNull { it.third }) }
        }
    }

    private val catalogLock = Mutex()
    private var catalog: Pair<Long, FoodCatalog>? = null

    /** Matching is then pure in-memory work; rebuilt only after the user's foods change. Call on [io]. */
    private suspend fun catalog(): FoodCatalog = catalogLock.withLock {
        // Version read first: a write landing mid-rebuild leaves a stale version, so the next
        // lookup rebuilds again rather than missing it.
        val version = mine?.myFoodsVersion ?: 0
        catalog?.takeIf { it.first == version }?.second
            ?: FoodCatalog(loader, baseNames, mine?.myFoods().orEmpty()).also { catalog = version to it }
    }

    /** Parsed name → food, or candidates to ask about. See [FoodMatcher] for the rules. */
    suspend fun match(name: String, memory: ChoiceMemory? = null): MatchResult = withContext(io) {
        catalog().match(name, memory)
    }

    /** Null when the code is unknown, or a food of the user's they've since deleted. */
    suspend fun food(code: String): Food? = withContext(io) { catalog().food(code) }

    /** The search box: see [FoodMatcher.search]. */
    suspend fun search(query: String): List<Candidate> = withContext(io) { catalog().search(query) }

    companion object {
        private const val ASSET = "thali-foods.db"
        private const val VERSION = 6

        /** Must stay identical to `norm()` in tools/build_db.py, or lookups silently miss. */
        fun normalise(term: String) = term.lowercase().replace(NOT_ALNUM, "")

        private val NOT_ALNUM = Regex("[^a-z0-9]")
    }
}

private fun Cursor.getStringOrNull(i: Int) = if (isNull(i)) null else getString(i)

private fun Cursor.values(): List<Any?> = (0 until columnCount).map { i ->
    when (getType(i)) {
        Cursor.FIELD_TYPE_NULL -> null
        Cursor.FIELD_TYPE_INTEGER -> getLong(i)
        Cursor.FIELD_TYPE_FLOAT -> getDouble(i)
        else -> getString(i)
    }
}
