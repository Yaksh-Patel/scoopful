package com.yaksh.thali.parse

import org.json.JSONArray
import org.json.JSONObject

/**
 * One way of asking the Gemini API to parse a meal: instructions + response schema. Same rule as
 * [NanoVariants]: never change one in place, add a new id, compare it with the eval, then switch
 * [CloudVariants.DEFAULT]. The model id is separate ([GeminiCloudMealParser.model]), so the same
 * prompt can be scored on two models.
 *
 * The schema is p5's (isFoodLog + name/quantity/unit): basis, sugar, default units and the rest are
 * decided in code by [MealRules], exactly as for Nano.
 */
class CloudVariant internal constructor(
    /** Recorded as `prompt_version` in eval runs. Never reuse an id for a different variant. */
    val id: String,
    val summary: String,
    val instructions: String,
    /** Gemini `thinkingLevel`. Parsing is extraction: the lowest level the model accepts. */
    val thinking: String = "minimal",
) {
    /** Fields this variant reports, for the scorer: basis and sugar come from [MealRules]. */
    val fields = listOf("name", "quantity", "unit", "basis", "sugar")

    override fun toString() = id
}

object CloudVariants {

    val C1 = CloudVariant(
        "c1-conventions",
        "Instructions written from evals/CONVENTIONS.md; p5 schema; code rules as p6",
        """
        You turn what a person says they ate into items for a diet log. The text may be English,
        Hindi or Hinglish (Hindi written in English letters), typed or spoken, often without
        punctuation. Some Hindi numbers may already have been turned into digits.

        isFoodLog: true only if the text says what the person ate or drank. false for greetings,
        questions, plans ("I will have"), plain water, medicines and supplements, gibberish, or a
        meal they say they skipped. When false, items is empty.

        items: every food and drink actually eaten, in the order mentioned.
        - Leave out what they say they didn't eat ("no rice", "roti nahi khayi").
        - When they correct themselves ("3 roti, sorry 2 roti") keep only the corrected version.
          Keep additions ("oh and 2 biscuits").
        - Leave out plain water, medicines and supplements.
        - A stated amount of sugar is its own item: "chai with 2 teaspoon sugar" is chai and sugar.

        name: the dish as people write it in English letters. Lowercase, singular, no amounts or
        unit words ("2 rotis" is roti). Don't translate Indian dishes into English descriptions:
        dal tadka, rajma, poha, sabzi stay as they are. Keep the dish as specific as they said it:
        aloo paratha is not paratha, masala dosa is not dosa, cold coffee is not coffee. Drop Hindi
        filler words (wala, wali, ka, ki, ke). Split things cooked separately and eaten together:
        dal chawal is dal and rice, rajma chawal is rajma and rice, puri sabzi is puri and sabzi.
        Keep named single dishes whole: curd rice, chole bhature, pav bhaji, masala dosa, egg fried
        rice, khichdi.

        quantity: how many of the unit; 1 when no amount is given, and 1 for imprecise amounts
        (some, few). Hindi: ek 1, do 2, teen 3, char 4, paanch 5, chhe 6; aadha 0.5; paune 0.75 and
        as a prefix one quarter less (paune do 1.75); sawa 1.25 and as a prefix one quarter more
        (sawa do 2.25); dedh 1.5; dhai 2.5; teen chauthai 0.75. English: a couple 2, a pair 2, a
        dozen 12, half 0.5, quarter 0.25. A range is its middle: teen-chaar 3.5, ek-do 1.5. Grams
        and millilitres as stated: half kg is 500 gram, 1 litre is 1000 millilitre.

        unit: the unit they said always wins. chammach, chamach and spoon mean tablespoon; a small
        bowl is a katori; a handful is handful. With no unit said:
        piece for roti, paratha, puri, naan, bhatura, dosa, idli, vada, eggs, samosa, tikki, sweets
        (ladoo, gulab jamun, jalebi), whole fruit, biscuit, rusk, papad, sandwich, coconut water;
        katori for dal, sabzi, every curry (paneer dishes, chicken curry, rajma, chole, kadhi),
        sambar, rasam, raita, curd, kheer, halwa, chutney with idli or dosa;
        plate for rice, biryani, pulao, khichdi, poha, upma, pav bhaji, chole bhature, momos, bhel
        puri, fried rice, curd rice, french fries;
        bowl for soup, salad, sprouts, maggi and noodles, oats, cornflakes;
        glass for milk, lassi, chaas, juice, shakes, cold coffee;
        cup for chai, coffee, green tea;
        slice for bread, toast, pizza, cake, watermelon;
        tablespoon for ghee, butter, honey, peanut butter, green chutney; teaspoon for sugar and
        pickle. An omelette is counted in eggs: unit egg, quantity its eggs (2 if not said).

        Never report calories or nutrition.
        """.trimIndent(),
    )

    /**
     * C1 with "supplements" made unambiguous (2026-10-28): Gemini's Flash-Lite models read "30 g protein
     * powder and 1 cup milk" as a supplement and declared the whole sentence not food, and Groq dropped
     * the powder. Pills, tablets and capsules stay out; protein powder, whey, shakes and bars are food
     * (they have calories, and evals/CONVENTIONS.md already logged "a protein shake"). Nothing else changed.
     */
    val C2 = CloudVariant(
        "c2-supplements",
        "C1, with supplements = pills only; protein powder/shakes/bars are food; any food eaten makes it a log",
        C1.instructions
            .replace(
                "isFoodLog: true only if the text says what the person ate or drank. false for greetings,\n" +
                    "questions, plans (\"I will have\"), plain water, medicines and supplements, gibberish, or a\n" +
                    "meal they say they skipped. When false, items is empty.",
                "isFoodLog: true if the text says the person ate or drank anything, even alongside things that\n" +
                    "aren't logged. false only when nothing was eaten: greetings, questions, plans (\"I will have\"),\n" +
                    "only plain water or only pills, gibberish, or a meal they say they skipped. When false, items is empty.",
            )
            .replace(
                "- Leave out plain water, medicines and supplements.",
                "- Leave out plain water and medicines: tablets, capsules, pills, vitamin and mineral supplements.\n" +
                    "  Protein powder, whey, mass gainer, protein shakes and protein bars ARE food: keep them, with\n" +
                    "  their brand if given (\"leanfit protein powder\").",
            ),
    )

    /** What the app uses. Switched only after the eval gate (PLAN chunk 14). */
    val DEFAULT = C2

    val ALL = listOf(C1, C2)

    fun byId(id: String) = ALL.firstOrNull { it.id == id }

    val UNITS = listOf(
        "piece", "katori", "bowl", "plate", "glass", "cup", "slice", "tablespoon",
        "teaspoon", "gram", "millilitre", "handful", "packet", "egg",
    )

    /** JSON Schema for `responseJsonSchema`, mirroring [NanoMealP5]. */
    val SCHEMA: JSONObject = JSONObject()
        .put("type", "object")
        .put(
            "properties",
            JSONObject()
                .put("isFoodLog", JSONObject().put("type", "boolean"))
                .put(
                    "items",
                    JSONObject()
                        .put("type", "array")
                        .put("maxItems", 20)
                        .put(
                            "items",
                            JSONObject()
                                .put("type", "object")
                                .put(
                                    "properties",
                                    JSONObject()
                                        .put("name", JSONObject().put("type", "string"))
                                        .put("quantity", JSONObject().put("type", "number").put("minimum", 0).put("maximum", 5000))
                                        .put("unit", JSONObject().put("type", "string").put("enum", JSONArray(UNITS))),
                                )
                                .put("required", JSONArray(listOf("name", "quantity", "unit"))),
                        ),
                ),
        )
        .put("required", JSONArray(listOf("isFoodLog", "items")))
}
