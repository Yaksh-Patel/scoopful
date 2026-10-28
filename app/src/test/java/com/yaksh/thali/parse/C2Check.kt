package com.yaksh.thali.parse

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Not a test: the targeted C1-vs-C2 check behind switching to C2 (2026-10-28). Every "not food" row of the
 * golden set plus protein sentences, on the seats that failed. Spends ~2×18 calls a model; only on request:
 *     ./gradlew :app:testDebugUnitTest --tests '*C2Check*' -PphotoEval
 */
class C2Check {
    @Test fun check() {
        assumeTrue(System.getProperty("thali.photoEval") != null)
        assertNotEquals(CloudVariants.C1.instructions, CloudVariants.C2.instructions)   // both replacements landed
        check("Leave out plain water and medicines" in CloudVariants.C2.instructions && "even alongside" in CloudVariants.C2.instructions)
        val home = System.getProperty("user.home")
        val gkey = File("$home/.thali/gemini-key").readText().trim()
        val notFood = listOf("no breakfast today", "didn't eat dinner", "hello", "1 glass water", "test", "asdfgh", "walked 5 km",
            "took my vitamin D tablet", "slept at 11", "aaj kuch nahi khaya", "good morning", "2 tablet crocin", "1 bottle water")
        val food = listOf("I had 30 g of leanfit company protien powder and 1 cup of 2% fat milk", "1 scoop whey protein with water",
            "post workout: 1 banana and a protein shake", "took my vitamin D tablet and 2 roti", "1 protein bar")
        for (model in listOf("gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "groq")) {
            for (v in listOf(CloudVariants.C1, CloudVariants.C2)) {
                val parser: MealParser = if (model == "groq") GroqMealParser({ File("$home/.thali/groq-key").readText().trim() }, variant = v)
                else GeminiCloudMealParser({ gkey }, variant = v, model = model, readTimeoutMs = 60_000, busyRetries = 2)
                var nfOk = 0; var fOk = 0
                val lines = mutableListOf<String>()
                for (t in notFood) { val r = runBlocking { parser.parse(t) }.getOrNull(); if (r != null && r.isEmpty()) nfOk++ else lines += "  NOT-FOOD '$t' -> $r"; Thread.sleep(if (model == "groq") 8000 else 4500) }
                for (t in food) { val r = runBlocking { parser.parse(t) }.getOrNull(); lines += "  FOOD '$t' -> ${r?.map { "${it.quantity} ${it.unit} ${it.name}" }}"; if (!r.isNullOrEmpty()) fOk++; Thread.sleep(if (model == "groq") 8000 else 4500) }
                println("RESULT $model ${v.id}: not-food $nfOk/${notFood.size}, food non-empty $fOk/${food.size}")
                lines.forEach { println("RESULT$it") }
            }
        }
    }
}
