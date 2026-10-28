package com.yaksh.thali.online

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Every [OnlineFoods] at once (2026-10-28): a search asks Open Food Facts (packets) and USDA
 * (general foods and dishes) together and shows both; one failing still shows the other. A barcode
 * asks Open Food Facts first, then USDA's branded packets when Open Food Facts has no numbers.
 */
class OnlineSources(private val off: OnlineFoods, private val usda: OnlineFoods) : OnlineFoods {

    override suspend fun search(query: String): OnlineSearch = coroutineScope {
        val a = async { off.search(query) }
        val b = async { usda.search(query) }
        merge(a.await(), b.await())
    }

    override suspend fun product(code: String): BarcodeLookup {
        val first = off.product(code)
        if (first is BarcodeLookup.Found || first is BarcodeLookup.Mine) return first
        return when (val second = usda.product(code)) {
            is BarcodeLookup.Found -> second
            // OFF's name, if it had one, beats nothing; its failure message beats USDA's "not found".
            else -> if (first is BarcodeLookup.NotFound && second is BarcodeLookup.NoNumbers) second else first
        }
    }

    companion object {
        /** USDA's general foods first (the plain food someone usually means), then packets. */
        internal fun merge(off: OnlineSearch, usda: OnlineSearch): OnlineSearch = when {
            off is OnlineSearch.Failed && usda is OnlineSearch.Failed -> off
            off is OnlineSearch.Failed -> (usda as OnlineSearch.Found).copy(unavailable = listOf(off.message))
            usda is OnlineSearch.Failed -> (off as OnlineSearch.Found).copy(unavailable = listOf(usda.message))
            else -> {
                off as OnlineSearch.Found
                usda as OnlineSearch.Found
                OnlineSearch.Found(usda.foods + off.foods, off.skipped + usda.skipped)
            }
        }
    }
}
