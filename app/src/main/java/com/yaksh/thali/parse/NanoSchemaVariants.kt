package com.yaksh.thali.parse

import com.google.mlkit.genai.schema.annotations.Generable
import com.google.mlkit.genai.schema.annotations.Guide

// Alternative schemas for chunk 7 experiments. Each pair exists only to be compared on device
// through NanoVariants; the winner becomes the default and the losers get deleted.

// --- p0: the original spike schema, kept as a latency reference --------------------------------

@Generable(description = "Food items identified in a description of a meal")
data class NanoMealP0(
    @param:Guide(description = "One entry per distinct food item mentioned", minItems = 1, maxItems = 20)
    val items: List<NanoItemP0>,
)

@Generable(description = "A single food item with how much of it was eaten")
data class NanoItemP0(
    @param:Guide(description = "Name of the dish or ingredient in English, singular. For example: roti, dal tadka, curd, poha")
    val name: String,
    @param:Guide(description = "How many units were eaten. Half is 0.5, one and a half is 1.5", minimum = 0.0, maximum = 100.0)
    val quantity: Double,
    @param:Guide(
        description = "Unit the quantity is counted in. Use piece for countable items like roti or idli, katori for a small bowl of dal or sabzi",
        enumValues = ["piece", "katori", "bowl", "glass", "plate", "tablespoon", "teaspoon", "gram", "millilitre"],
    )
    val unit: String,
)

// --- p2-lean: no sugar field, terse descriptions; guidance lives in the cacheable prefix ------

@Generable(description = "Food and drink eaten")
data class NanoMealLean(
    @param:Guide(description = "Items eaten; empty if none", maxItems = 20)
    val items: List<NanoItemLean>,
)

@Generable(description = "One food or drink")
data class NanoItemLean(
    @param:Guide(description = "Dish name")
    val name: String,
    @param:Guide(description = "Amount", minimum = 0.0, maximum = 5000.0)
    val quantity: Double,
    @param:Guide(
        description = "Unit",
        enumValues = [
            "piece", "katori", "bowl", "plate", "glass", "cup", "slice", "tablespoon",
            "teaspoon", "gram", "millilitre", "handful", "packet", "egg",
        ],
    )
    val unit: String,
    @param:Guide(description = "Was the amount stated, assumed or vague", enumValues = ["stated", "assumed", "vague"])
    val basis: String,
)

// --- p3-rules: p1's field descriptions for name/quantity/unit, a leading food-log decision; ---
// --- basis and sugar come from code (BasisRules, SugarRules), so the model writes less ----------

@Generable(description = "Whether the text describes food or drink a person ate, and what")
data class NanoMealP3(
    @param:Guide(
        description = "true if the text says what the person ate or drank. false for greetings, " +
            "questions, plans, plain water, medicine, gibberish, or meals they say they skipped.",
    )
    val isFoodLog: Boolean,
    @param:Guide(description = "One entry per distinct food or drink actually eaten. Empty when isFoodLog is false.", maxItems = 20)
    val items: List<NanoItemP3>,
)

@Generable(description = "One food or drink, with how much of it was eaten")
data class NanoItemP3(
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
)

// --- p5: code now owns default units and number words, so the field descriptions shrink to ----
// --- what needs understanding. Less to read on every call. --------------------------------------

@Generable(description = "Whether the text describes food or drink a person ate, and what")
data class NanoMealP5(
    @param:Guide(
        description = "true if the text says what the person ate or drank. false for greetings, " +
            "questions, plans, plain water, medicine, gibberish, or meals they say they skipped.",
    )
    val isFoodLog: Boolean,
    @param:Guide(description = "Each distinct food or drink actually eaten. Empty when isFoodLog is false.", maxItems = 20)
    val items: List<NanoItemP5>,
)

@Generable(description = "One food or drink")
data class NanoItemP5(
    @param:Guide(
        description = "Dish name in English letters, lowercase, singular, no amounts. Keep named " +
            "dishes whole (chole bhature, pav bhaji, masala dosa, haldi doodh); split dishes eaten " +
            "together (dal chawal is dal and rice).",
    )
    val name: String,
    @param:Guide(description = "The amount as a number; 1 if none given", minimum = 0.0, maximum = 5000.0)
    val quantity: Double,
    @param:Guide(
        description = "The unit the person said; piece if they said none",
        enumValues = [
            "piece", "katori", "bowl", "plate", "glass", "cup", "slice", "tablespoon",
            "teaspoon", "gram", "millilitre", "handful", "packet", "egg",
        ],
    )
    val unit: String,
)
