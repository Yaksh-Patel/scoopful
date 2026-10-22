package com.yaksh.thali.parse

import com.google.mlkit.genai.schema.annotations.Generable
import com.google.mlkit.genai.schema.annotations.Guide

/**
 * The structured-output schema handed to Gemini Nano. These types exist only to shape the
 * model's response and are mapped to [ParsedItem] immediately — treat them as private to this
 * package even though they must be public, because KSP generates public provider classes that
 * reference them.
 *
 * Must stay in step with evals/CONVENTIONS.md. Descriptions are prompt text the model reads, so
 * they carry the conventions it most often got wrong in the p0 baseline (default units, keeping
 * named dishes whole, empty output for non-food). Every field name is output tokens, and output
 * tokens are the latency budget (~1 s per item measured in p0) — keep the shape lean.
 */
@Generable(description = "The food and drink a person says they ate or drank")
data class NanoMeal(
    @param:Guide(
        description = "One entry per distinct food or drink actually eaten. EMPTY when the text " +
            "is not a description of food eaten: greetings, questions, plans, plain water, " +
            "medicine or supplements, or meals the person says they skipped.",
        maxItems = 20,
    )
    val items: List<NanoItem>,
)

@Generable(description = "One food or drink, with how much of it was eaten")
data class NanoItem(
    @param:Guide(
        description = "Dish name as people write it in English letters, lowercase, singular, " +
            "no quantity or unit words. Keep named dishes whole: chole bhature, pav bhaji, " +
            "masala dosa, curd rice, haldi doodh. Split dishes eaten together: dal chawal is " +
            "dal and rice.",
    )
    val name: String,

    @param:Guide(
        description = "How many units. 1 when no amount is given. Half is 0.5. aadha 0.5, " +
            "paune 0.75, sawa 1.25, dedh 1.5, dhai 2.5. For a range like teen-chaar use the " +
            "middle, 3.5. Grams and millilitres as stated.",
        minimum = 0.0,
        maximum = 5000.0,
    )
    val quantity: Double,

    @param:Guide(
        description = "Unit for the quantity. An explicit unit always wins. Otherwise: piece " +
            "for roti, paratha, puri, idli, dosa, eggs, samosa, sweets, whole fruit, biscuits; " +
            "katori for dal, sabzi, curries, rajma, chole, sambar, raita, curd, kheer; plate for " +
            "rice, biryani, pulao, khichdi, poha, upma, pav bhaji, chole bhature; bowl for soup, " +
            "salad, maggi, oats; glass for milk, lassi, juice, shakes; cup for chai and coffee; " +
            "slice for bread, toast, pizza; tablespoon for ghee, butter, honey; teaspoon for " +
            "sugar and pickle; egg for an omelette, counting its eggs (2 if not said); handful " +
            "for a handful; packet for packets. chammach means tablespoon.",
        enumValues = [
            "piece", "katori", "bowl", "plate", "glass", "cup", "slice", "tablespoon",
            "teaspoon", "gram", "millilitre", "handful", "packet", "egg",
        ],
    )
    val unit: String,

    @param:Guide(
        description = "stated if the person gave the amount (2 roti, a bowl of dal, ek glass); " +
            "assumed if they gave no amount (dal, chai); vague if the amount was imprecise " +
            "(some, few, a handful, with milk).",
        enumValues = ["stated", "assumed", "vague"],
    )
    val basis: String,

    @param:Guide(
        description = "Only for a drink whose sugar is mentioned: none (no sugar, without sugar), " +
            "less, or extra. Null otherwise.",
        enumValues = ["none", "less", "extra"],
    )
    val sugar: String?,
)

internal fun NanoItem.toDomain(): ParsedItem = repairedItem(name, quantity, unit, basis, sugar)

/**
 * Maps a model's answer into the domain, repairing rather than trusting it. The model has the
 * last word on *what* was eaten; it does not get to produce nonsense numbers. Anything doubtful
 * becomes ASSUMED, so the UI asks instead of logging it silently. Shared by every schema variant.
 */
internal fun repairedItem(name: String, quantity: Double, unit: String, basis: String?, sugar: String?): ParsedItem {
    val saneQuantity = quantity.isFinite() && quantity > 0
    val parsedBasis = when (basis?.trim()?.lowercase()) {
        "stated" -> PortionBasis.STATED
        "vague" -> PortionBasis.VAGUE
        else -> PortionBasis.ASSUMED
    }
    return ParsedItem(
        name = name.trim().lowercase(),
        quantity = if (saneQuantity) quantity else 1.0,
        unit = unit.trim().lowercase(),
        basis = if (saneQuantity) parsedBasis else PortionBasis.ASSUMED,
        sugar = when (sugar?.trim()?.lowercase()) {
            "none" -> Sugar.NONE
            "less" -> Sugar.LESS
            "extra" -> Sugar.EXTRA
            else -> null
        },
    )
}
