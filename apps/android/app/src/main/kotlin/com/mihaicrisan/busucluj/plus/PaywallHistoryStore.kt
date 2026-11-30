package com.mihaicrisan.busucluj.plus

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.serialization.json.Json

/** Where [PaywallScheduler]'s history lives between launches: one JSON blob in SharedPreferences "busu.paywall". */
object PaywallHistoryStore {
    private const val PREFS = "busu.paywall"
    private const val KEY = "history"
    private val json = Json { ignoreUnknownKeys = true }

    private var prefs: SharedPreferences? = null

    fun install(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    /** The saved history; nothing saved, or a blob that doesn't decode, reads as a fresh one. */
    fun load(): PaywallHistory = prefs?.getString(KEY, null)
        ?.let { runCatching { json.decodeFromString<PaywallHistory>(it) }.getOrNull() }
        ?: PaywallHistory()

    fun update(transform: (PaywallHistory) -> PaywallHistory) {
        val next = transform(load())
        prefs?.edit { putString(KEY, json.encodeToString(next)) }
    }
}
