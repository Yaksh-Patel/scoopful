package com.yaksh.thali.food

import android.content.Context

/**
 * The user's food picks, kept across launches. Small and append-mostly, so SharedPreferences is
 * enough until the user's log database exists (chunk 9); then this can move into it.
 *
 * [recall] runs inside [FoodDatabase.match] on IO. [remember] writes with `apply()` (async), but
 * the very first access loads the file, so call it from a coroutine on IO, not from composition.
 */
class PrefsChoiceMemory(context: Context) : ChoiceMemory {
    private val prefs by lazy { context.applicationContext.getSharedPreferences("food-choices", Context.MODE_PRIVATE) }

    override fun recall(key: String): String? = prefs.getString(key, null)

    override fun remember(key: String, code: String) {
        prefs.edit().putString(key, code).apply()
    }
}
